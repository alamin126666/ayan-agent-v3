package com.ayan.agent.mtmanager

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.ayan.agent.data.FileSearchAndCreationHelper
import com.ayan.agent.data.FolderCreationOutcome
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class MtPaneListing(
    val items: List<MtFileItem>,
    val folderCount: Int,
    val fileCount: Int,
    val error: String? = null
)

data class MtOpResult(
    val success: Boolean,
    val message: String,
    val affectedCount: Int = 0
)

/**
 * Pure file, archive, APK, diff, hash, chmod, and hex engine for MT Manager.
 * All APK/archive inspection runs statically using standard ZipFile and PackageManager APIs
 * with zero dynamic code loading.
 */
object MtManagerEngine {

    val ARCHIVE_EXTENSIONS = setOf("zip", "apk", "jar", "aab", "xapk", "apkm", "war")
    val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "ico")
    private val dateFmt = ThreadLocal.withInitial { SimpleDateFormat("yy-MM-dd HH:mm", Locale.US) }

    fun formatTimestamp(ms: Long): String = if (ms <= 0L) "" else dateFmt.get()?.format(Date(ms)).orEmpty()

    fun formatSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${"%.1f".format(Locale.US, bytes / 1024.0)} KB"
        bytes < 1024L * 1024L * 1024L -> "${"%.2f".format(Locale.US, bytes / (1024.0 * 1024.0))} MB"
        else -> "${"%.2f".format(Locale.US, bytes / (1024.0 * 1024.0 * 1024.0))} GB"
    }

    fun isArchiveName(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase(Locale.ROOT) in ARCHIVE_EXTENSIONS

    fun isApkName(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase(Locale.ROOT) == "apk"

    fun isImageName(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase(Locale.ROOT) in IMAGE_EXTENSIONS

    fun listPaneItems(
        location: MtPaneLocation,
        sortBy: MtSortBy,
        ascending: Boolean,
        showHidden: Boolean
    ): MtPaneListing = when (location) {
        is MtPaneLocation.Directory -> listDirectory(location.dir, sortBy, ascending, showHidden)
        is MtPaneLocation.Archive -> listArchive(location, sortBy, ascending, showHidden)
    }

    private fun listDirectory(
        dir: File,
        sortBy: MtSortBy,
        ascending: Boolean,
        showHidden: Boolean
    ): MtPaneListing {
        if (!dir.exists() || !dir.isDirectory) {
            return MtPaneListing(emptyList(), 0, 0, "ফোল্ডারটি খুঁজে পাওয়া যায়নি")
        }
        val raw = runCatching { dir.listFiles() }.getOrNull()
            ?: return MtPaneListing(emptyList(), 0, 0, "এই ফোল্ডার পড়ার অনুমতি নেই")

        val filtered = raw.filter { showHidden || !it.name.startsWith(".") }
        val sorted = sortItems(
            filtered.map { f ->
                val isDir = f.isDirectory
                val perms = buildQuickPermLabel(f)
                MtFileItem(
                    id = f.absolutePath,
                    name = f.name,
                    fullPath = f.absolutePath,
                    isDirectory = isDir,
                    size = if (isDir) 0L else f.length(),
                    lastModified = f.lastModified(),
                    permissionsLabel = perms,
                    isArchive = !isDir && isArchiveName(f.name),
                    isApk = !isDir && isApkName(f.name),
                    isImage = !isDir && isImageName(f.name)
                )
            },
            sortBy = sortBy,
            ascending = ascending
        )

        val folderCount = sorted.count { it.isDirectory }
        val fileCount = sorted.size - folderCount
        val withUp = if (dir.parentFile != null) {
            listOf(
                MtFileItem(
                    id = "__up__${dir.absolutePath}",
                    name = "..",
                    fullPath = dir.parentFile!!.absolutePath,
                    isDirectory = true,
                    isUpEntry = true
                )
            ) + sorted
        } else sorted

        return MtPaneListing(withUp, folderCount, fileCount)
    }

    private fun listArchive(
        loc: MtPaneLocation.Archive,
        sortBy: MtSortBy,
        ascending: Boolean,
        showHidden: Boolean
    ): MtPaneListing {
        if (!loc.archiveFile.exists() || !loc.archiveFile.isFile) {
            return MtPaneListing(emptyList(), 0, 0, "Archive ফাইলটি পাওয়া যায়নি")
        }
        val prefix = loc.innerPath.trim('/').let { if (it.isEmpty()) "" else "$it/" }
        val seenDirs = HashSet<String>()
        val collected = mutableListOf<MtFileItem>()

        return runCatching {
            ZipFile(loc.archiveFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val entryName = entry.name.replace('\\', '/').trimStart('/')
                    if (prefix.isNotEmpty() && !entryName.startsWith(prefix)) continue
                    val remainder = entryName.removePrefix(prefix).trimEnd('/')
                    if (remainder.isEmpty()) continue
                    val slashIdx = remainder.indexOf('/')
                    if (slashIdx >= 0) {
                        val subDirName = remainder.substring(0, slashIdx)
                        if (!showHidden && subDirName.startsWith(".")) continue
                        if (seenDirs.add(subDirName)) {
                            val subPath = "$prefix$subDirName"
                            collected.add(
                                MtFileItem(
                                    id = "zipdir:${loc.archiveFile.absolutePath}:$subPath",
                                    name = subDirName,
                                    fullPath = "${loc.archiveFile.absolutePath}!/$subPath",
                                    isDirectory = true,
                                    isArchiveEntry = true,
                                    archiveFilePath = loc.archiveFile.absolutePath,
                                    archiveEntryPath = "$subPath/",
                                    lastModified = entry.time
                                )
                            )
                        }
                    } else if (entry.isDirectory) {
                        if (!showHidden && remainder.startsWith(".")) continue
                        if (seenDirs.add(remainder)) {
                            val subPath = "$prefix$remainder"
                            collected.add(
                                MtFileItem(
                                    id = "zipdir:${loc.archiveFile.absolutePath}:$subPath",
                                    name = remainder,
                                    fullPath = "${loc.archiveFile.absolutePath}!/$subPath",
                                    isDirectory = true,
                                    isArchiveEntry = true,
                                    archiveFilePath = loc.archiveFile.absolutePath,
                                    archiveEntryPath = "$subPath/",
                                    lastModified = entry.time
                                )
                            )
                        }
                    } else {
                        if (!showHidden && remainder.startsWith(".")) continue
                        collected.add(
                            MtFileItem(
                                id = "zipfile:${loc.archiveFile.absolutePath}:$entryName",
                                name = remainder,
                                fullPath = "${loc.archiveFile.absolutePath}!/$entryName",
                                isDirectory = false,
                                isArchiveEntry = true,
                                archiveFilePath = loc.archiveFile.absolutePath,
                                archiveEntryPath = entryName,
                                size = entry.size.coerceAtLeast(0L),
                                lastModified = entry.time,
                                isArchive = isArchiveName(remainder),
                                isApk = isApkName(remainder),
                                isImage = isImageName(remainder)
                            )
                        )
                    }
                }
            }
            val sorted = sortItems(collected, sortBy, ascending)
            val folderCount = sorted.count { it.isDirectory }
            val fileCount = sorted.size - folderCount
            val withUp = listOf(
                MtFileItem(
                    id = "__up_archive__${loc.archiveFile.absolutePath}__${loc.innerPath}",
                    name = "..",
                    fullPath = loc.archiveFile.absolutePath,
                    isDirectory = true,
                    isUpEntry = true,
                    isArchiveEntry = true
                )
            ) + sorted
            MtPaneListing(withUp, folderCount, fileCount)
        }.getOrElse { err ->
            MtPaneListing(emptyList(), 0, 0, "Archive খোলা যায়নি: ${err.message}")
        }
    }

    private fun sortItems(
        items: List<MtFileItem>,
        sortBy: MtSortBy,
        ascending: Boolean
    ): List<MtFileItem> {
        val comparator = when (sortBy) {
            MtSortBy.NAME -> compareBy<MtFileItem> { it.name.lowercase(Locale.ROOT) }
            MtSortBy.SIZE -> compareBy<MtFileItem> { it.size }.thenBy { it.name.lowercase(Locale.ROOT) }
            MtSortBy.DATE -> compareBy<MtFileItem> { it.lastModified }.thenBy { it.name.lowercase(Locale.ROOT) }
            MtSortBy.TYPE -> compareBy<MtFileItem> {
                it.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            }.thenBy { it.name.lowercase(Locale.ROOT) }
        }
        val directed = if (ascending) comparator else comparator.reversed()
        return items.sortedWith(compareByDescending<MtFileItem> { it.isDirectory }.then(directed))
    }

    private fun buildQuickPermLabel(file: File): String {
        val r = if (file.canRead()) 'r' else '-'
        val w = if (file.canWrite()) 'w' else '-'
        val x = if (file.canExecute()) 'x' else '-'
        return "$r$w$x"
    }

    fun createFolder(parentDir: File, name: String): FolderCreationOutcome =
        FileSearchAndCreationHelper.createFolderSafe(parentDir, name)

    fun createFile(parentDir: File, rawName: String): MtOpResult {
        val clean = rawName.trim().replace('\\', '/').trim('/')
        if (clean.isEmpty() || clean.contains("..")) {
            return MtOpResult(false, "সঠিক ফাইলের নাম লিখুন")
        }
        val target = File(parentDir, clean)
        if (target.exists()) {
            return MtOpResult(false, "'${target.name}' আগে থেকেই রয়েছে")
        }
        return runCatching {
            target.parentFile?.mkdirs()
            if (target.createNewFile()) {
                MtOpResult(true, "ফাইল তৈরি হয়েছে: ${target.name}", 1)
            } else {
                MtOpResult(false, "ফাইল তৈরি করা যায়নি")
            }
        }.getOrElse { MtOpResult(false, "ফাইল তৈরি ব্যর্থ: ${it.message}") }
    }

    fun copyItems(sources: List<MtFileItem>, targetDir: File, overwrite: Boolean = true): MtOpResult {
        if (!targetDir.exists() || !targetDir.isDirectory) {
            return MtOpResult(false, "গন্তব্য ফোল্ডারটি পাওয়া যায়নি")
        }
        var count = 0
        for (item in sources) {
            if (item.isUpEntry) continue
            if (item.isArchiveEntry && item.archiveFilePath != null) {
                val res = extractArchive(
                    archiveFile = File(item.archiveFilePath),
                    destDir = targetDir,
                    selectedPrefixes = listOf(item.archiveEntryPath)
                )
                if (!res.success) return res
                count += res.affectedCount.coerceAtLeast(1)
            } else {
                val src = File(item.fullPath)
                if (!src.exists()) continue
                val dest = File(targetDir, src.name)
                if (src.canonicalPath == dest.canonicalPath) continue
                if (src.isDirectory && isDescendant(src, dest)) {
                    return MtOpResult(false, "'${src.name}' নিজের সাবফোল্ডারের ভেতরে কপি করা যাবে না")
                }
                val ok = runCatching {
                    copyRecursivelySafe(src, dest, overwrite)
                }.getOrDefault(false)
                if (!ok) return MtOpResult(false, "'${src.name}' কপি করতে সমস্যা হয়েছে")
                count++
            }
        }
        return MtOpResult(true, "$count টি আইটেম কপি সম্পন্ন", count)
    }

    fun moveItems(sources: List<MtFileItem>, targetDir: File, overwrite: Boolean = true): MtOpResult {
        if (!targetDir.exists() || !targetDir.isDirectory) {
            return MtOpResult(false, "গন্তব্য ফোল্ডারটি পাওয়া যায়নি")
        }
        var count = 0
        for (item in sources) {
            if (item.isUpEntry || item.isArchiveEntry) continue
            val src = File(item.fullPath)
            if (!src.exists()) continue
            val dest = File(targetDir, src.name)
            if (src.canonicalPath == dest.canonicalPath) continue
            if (src.isDirectory && isDescendant(src, dest)) {
                return MtOpResult(false, "'${src.name}' নিজের সাবফোল্ডারে সরানো যাবে না")
            }
            val fastRenamed = (!dest.exists() || overwrite) && runCatching {
                if (dest.exists() && overwrite) dest.deleteRecursively()
                src.renameTo(dest)
            }.getOrDefault(false)
            if (!fastRenamed) {
                val copied = runCatching { copyRecursivelySafe(src, dest, overwrite) }.getOrDefault(false)
                if (!copied) return MtOpResult(false, "'${src.name}' সরানো যায়নি")
                src.deleteRecursively()
            }
            count++
        }
        return MtOpResult(true, "$count টি আইটেম Move সম্পন্ন", count)
    }

    private fun isDescendant(parent: File, candidate: File): Boolean {
        val p = runCatching { parent.canonicalPath }.getOrNull() ?: return false
        val c = runCatching { candidate.canonicalPath }.getOrNull() ?: return false
        return c == p || c.startsWith("$p${File.separator}")
    }

    private fun copyRecursivelySafe(src: File, dest: File, overwrite: Boolean): Boolean {
        if (src.isDirectory) {
            if (!dest.exists() && !dest.mkdirs()) return false
            val children = src.listFiles() ?: return true
            for (c in children) {
                if (!copyRecursivelySafe(c, File(dest, c.name), overwrite)) return false
            }
            return true
        } else {
            if (dest.exists() && !overwrite) return true
            dest.parentFile?.mkdirs()
            src.inputStream().use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
            return true
        }
    }

    fun deleteItems(items: List<MtFileItem>): MtOpResult {
        var count = 0
        val archiveGroups = items.filter { it.isArchiveEntry && it.archiveFilePath != null }
            .groupBy { it.archiveFilePath!! }
        for ((archivePath, group) in archiveGroups) {
            val res = deleteArchiveEntries(File(archivePath), group.map { it.archiveEntryPath })
            if (!res.success) return res
            count += group.size
        }
        for (item in items.filter { !it.isArchiveEntry && !it.isUpEntry }) {
            val f = File(item.fullPath)
            if (f.exists() && f.deleteRecursively()) count++
        }
        return MtOpResult(true, "$count টি আইটেম ডিলিট হয়েছে", count)
    }

    fun renameItem(item: MtFileItem, newName: String): MtOpResult {
        val clean = newName.trim()
        if (clean.isEmpty() || clean.contains('/') || clean.contains('\\')) {
            return MtOpResult(false, "সঠিক নাম দিন")
        }
        val src = File(item.fullPath)
        val dest = File(src.parentFile ?: return MtOpResult(false, "Parent folder নেই"), clean)
        if (dest.exists()) return MtOpResult(false, "'$clean' নামে আগেই ফাইল/ফোল্ডার রয়েছে")
        return if (src.renameTo(dest)) {
            MtOpResult(true, "'$clean' নামে রিনেম হয়েছে", 1)
        } else {
            MtOpResult(false, "রিনেম করা যায়নি")
        }
    }

    fun previewBatchRename(
        items: List<MtFileItem>,
        findPattern: String,
        replaceWith: String,
        prefix: String,
        suffix: String,
        useRegex: Boolean,
        ignoreCase: Boolean
    ): List<MtBatchRenamePreview> {
        val regex = if (useRegex && findPattern.isNotEmpty()) {
            runCatching {
                Regex(findPattern, if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet())
            }.getOrNull()
        } else null

        val seenNewNames = HashSet<String>()
        return items.filter { !it.isUpEntry && !it.isArchiveEntry }.map { item ->
            val oldName = item.name
            val dotIdx = if (!item.isDirectory) oldName.lastIndexOf('.') else -1
            val base = if (dotIdx > 0) oldName.substring(0, dotIdx) else oldName
            val ext = if (dotIdx > 0) oldName.substring(dotIdx) else ""

            val replacedBase = when {
                findPattern.isEmpty() -> base
                regex != null -> regex.replace(base, replaceWith)
                else -> base.replace(findPattern, replaceWith, ignoreCase = ignoreCase)
            }
            val candidate = "$prefix$replacedBase$suffix$ext"
            val parent = File(item.fullPath).parentFile
            val diskConflict = candidate != oldName && parent != null && File(parent, candidate).exists()
            val batchConflict = !seenNewNames.add(candidate.lowercase(Locale.ROOT))
            MtBatchRenamePreview(
                item = item,
                oldName = oldName,
                newName = candidate,
                changed = candidate != oldName && candidate.isNotBlank(),
                conflict = diskConflict || batchConflict
            )
        }
    }

    fun applyBatchRename(previews: List<MtBatchRenamePreview>): MtOpResult {
        val runnable = previews.filter { it.changed && !it.conflict && !it.newName.contains('/') }
        if (runnable.isEmpty()) return MtOpResult(false, "রিনেম করার মতো কোনো বৈধ পরিবর্তন নেই")
        var count = 0
        for (p in runnable) {
            val src = File(p.item.fullPath)
            val dest = File(src.parentFile ?: continue, p.newName)
            if (src.exists() && !dest.exists() && src.renameTo(dest)) {
                count++
            }
        }
        return MtOpResult(true, "$count টি আইটেম Batch Rename সম্পন্ন", count)
    }

    fun compareDirectories(
        leftDir: File,
        rightDir: File
    ): Pair<Map<String, MtCompareStatus>, Map<String, MtCompareStatus>> {
        val leftFiles = runCatching { leftDir.listFiles() }.getOrNull().orEmpty().associateBy { it.name }
        val rightFiles = runCatching { rightDir.listFiles() }.getOrNull().orEmpty().associateBy { it.name }

        val leftMap = HashMap<String, MtCompareStatus>()
        val rightMap = HashMap<String, MtCompareStatus>()

        for ((name, lf) in leftFiles) {
            val rf = rightFiles[name]
            val status = when {
                rf == null -> MtCompareStatus.ONLY_LEFT
                lf.isDirectory != rf.isDirectory -> MtCompareStatus.DIFFERENT
                !lf.isDirectory && lf.length() != rf.length() -> MtCompareStatus.DIFFERENT
                else -> MtCompareStatus.SAME
            }
            leftMap[lf.absolutePath] = status
        }
        for ((name, rf) in rightFiles) {
            val lf = leftFiles[name]
            val status = when {
                lf == null -> MtCompareStatus.ONLY_RIGHT
                lf.isDirectory != rf.isDirectory -> MtCompareStatus.DIFFERENT
                !rf.isDirectory && lf.length() != rf.length() -> MtCompareStatus.DIFFERENT
                else -> MtCompareStatus.SAME
            }
            rightMap[rf.absolutePath] = status
        }
        return leftMap to rightMap
    }

    fun createZip(sources: List<File>, destZip: File): MtOpResult {
        if (sources.isEmpty()) return MtOpResult(false, "ZIP করার জন্য অন্তত ১টি ফাইল সিলেক্ট করুন")
        return runCatching {
            destZip.parentFile?.mkdirs()
            ZipOutputStream(BufferedOutputStream(FileOutputStream(destZip))).use { zos ->
                for (src in sources) {
                    if (!src.exists()) continue
                    addFileToZip(zos, src, src.name)
                }
            }
            MtOpResult(true, "ZIP তৈরি হয়েছে: ${destZip.name}", sources.size)
        }.getOrElse { err ->
            MtOpResult(false, "ZIP তৈরি ব্যর্থ: ${err.message}")
        }
    }

    private fun addFileToZip(zos: ZipOutputStream, file: File, entryName: String) {
        val cleanEntry = entryName.replace('\\', '/')
        if (file.isDirectory) {
            val dirEntry = if (cleanEntry.endsWith("/")) cleanEntry else "$cleanEntry/"
            zos.putNextEntry(ZipEntry(dirEntry))
            zos.closeEntry()
            val children = file.listFiles() ?: return
            for (c in children) {
                addFileToZip(zos, c, "$dirEntry${c.name}")
            }
        } else {
            zos.putNextEntry(ZipEntry(cleanEntry).apply { time = file.lastModified() })
            BufferedInputStream(FileInputStream(file)).use { bis ->
                bis.copyTo(zos, 32 * 1024)
            }
            zos.closeEntry()
        }
    }

    fun extractArchive(
        archiveFile: File,
        destDir: File,
        selectedPrefixes: List<String>? = null
    ): MtOpResult {
        if (!archiveFile.exists()) return MtOpResult(false, "Archive পাওয়া যায়নি")
        val canonicalDest = runCatching { destDir.canonicalPath }.getOrNull()
            ?: return MtOpResult(false, "গন্তব্য ফোল্ডার অকার্যকর")
        destDir.mkdirs()

        var extracted = 0
        return runCatching {
            ZipFile(archiveFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val name = entry.name.replace('\\', '/').trimStart('/')
                    if (name.isEmpty()) continue
                    if (selectedPrefixes != null) {
                        val matched = selectedPrefixes.any { pref ->
                            val cleanPref = pref.trimStart('/')
                            name == cleanPref || name.startsWith(cleanPref.trimEnd('/') + "/")
                        }
                        if (!matched) continue
                    }
                    val outFile = File(destDir, name)
                    val outCanon = outFile.canonicalPath
                    if (outCanon != canonicalDest && !outCanon.startsWith("$canonicalDest${File.separator}")) {
                        continue // Zip Slip protection
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        zip.getInputStream(entry).use { input ->
                            FileOutputStream(outFile).use { output ->
                                input.copyTo(output, 32 * 1024)
                            }
                        }
                        extracted++
                    }
                }
            }
            MtOpResult(true, "$extracted টি ফাইল Extract সম্পন্ন", extracted)
        }.getOrElse { err ->
            MtOpResult(false, "Extract ব্যর্থ: ${err.message}")
        }
    }

    fun deleteArchiveEntries(archiveFile: File, entryPaths: List<String>): MtOpResult {
        if (!archiveFile.exists()) return MtOpResult(false, "Archive পাওয়া যায়নি")
        val prefixes = entryPaths.map { it.trimStart('/') }
        val tmp = File(archiveFile.parentFile, "${archiveFile.name}.tmp_${System.nanoTime()}")
        var removed = 0
        return runCatching {
            ZipFile(archiveFile).use { zip ->
                ZipOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { zos ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        val name = entry.name.replace('\\', '/').trimStart('/')
                        val drop = prefixes.any { pref ->
                            name == pref || (pref.endsWith("/") && name.startsWith(pref))
                        }
                        if (drop) {
                            removed++
                            continue
                        }
                        val copy = ZipEntry(entry.name).apply { time = entry.time }
                        zos.putNextEntry(copy)
                        if (!entry.isDirectory) {
                            zip.getInputStream(entry).use { it.copyTo(zos, 32 * 1024) }
                        }
                        zos.closeEntry()
                    }
                }
            }
            if (!archiveFile.delete() || !tmp.renameTo(archiveFile)) {
                tmp.delete()
                return MtOpResult(false, "Archive আপডেট করা যায়নি")
            }
            MtOpResult(true, "Archive থেকে $removed টি এন্ট্রি মুছে ফেলা হয়েছে", removed)
        }.getOrElse { err ->
            tmp.delete()
            MtOpResult(false, "Archive আপডেট ব্যর্থ: ${err.message}")
        }
    }

    fun readArchiveEntryText(archiveFile: File, entryPath: String, maxBytes: Int = 512 * 1024): Result<String> =
        runCatching {
            ZipFile(archiveFile).use { zip ->
                val entry = zip.getEntry(entryPath) ?: error("Entry '$entryPath' not found")
                if (entry.size > maxBytes) error("ফাইলটি ${formatSize(entry.size)} — সরাসরি টেক্সট প্রিভিউর জন্য বড়")
                zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
        }

    fun updateArchiveTextEntry(archiveFile: File, entryPath: String, updatedText: String): MtOpResult {
        val tmp = File(archiveFile.parentFile, "${archiveFile.name}.tmp_${System.nanoTime()}")
        return runCatching {
            var replaced = false
            ZipFile(archiveFile).use { zip ->
                ZipOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { zos ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        if (entry.name == entryPath) {
                            zos.putNextEntry(ZipEntry(entryPath).apply { time = System.currentTimeMillis() })
                            zos.write(updatedText.toByteArray(Charsets.UTF_8))
                            zos.closeEntry()
                            replaced = true
                        } else {
                            zos.putNextEntry(ZipEntry(entry.name).apply { time = entry.time })
                            if (!entry.isDirectory) {
                                zip.getInputStream(entry).use { it.copyTo(zos, 32 * 1024) }
                            }
                            zos.closeEntry()
                        }
                    }
                    if (!replaced) {
                        zos.putNextEntry(ZipEntry(entryPath).apply { time = System.currentTimeMillis() })
                        zos.write(updatedText.toByteArray(Charsets.UTF_8))
                        zos.closeEntry()
                    }
                }
            }
            if (!archiveFile.delete() || !tmp.renameTo(archiveFile)) {
                tmp.delete()
                return MtOpResult(false, "Archive সেভ করা যায়নি")
            }
            MtOpResult(true, "Archive-এ সংরক্ষণ সম্পন্ন", 1)
        }.getOrElse { err ->
            tmp.delete()
            MtOpResult(false, "Archive সেভ ব্যর্থ: ${err.message}")
        }
    }

    @Suppress("DEPRECATION")
    fun inspectApkStatic(context: Context, apkFile: File): Result<MtApkInfo> = runCatching {
        val pm = context.packageManager
        val flags = PackageManager.GET_PERMISSIONS or
            PackageManager.GET_ACTIVITIES or
            PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or
            PackageManager.GET_SIGNING_CERTIFICATES
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        }
        pkgInfo?.applicationInfo?.sourceDir = apkFile.absolutePath
        pkgInfo?.applicationInfo?.publicSourceDir = apkFile.absolutePath

        val appLabel = pkgInfo?.applicationInfo?.let {
            runCatching { pm.getApplicationLabel(it).toString() }.getOrNull()
        }.orEmpty().ifBlank { apkFile.nameWithoutExtension }

        val versionCode = if (pkgInfo != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            pkgInfo?.versionCode?.toLong() ?: 0L
        }

        var certSha256 = "Unknown"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signers = pkgInfo?.signingInfo?.apkContentsSigners
            val firstCert = signers?.firstOrNull()?.toByteArray()
            if (firstCert != null) {
                certSha256 = MessageDigest.getInstance("SHA-256").digest(firstCert)
                    .joinToString(":") { "%02X".format(it) }
            }
        }

        var dexCount = 0
        var totalEntries = 0
        var hasV1 = false
        val abis = LinkedHashSet<String>()
        ZipFile(apkFile).use { zip ->
            val en = zip.entries()
            while (en.hasMoreElements()) {
                val e = en.nextElement()
                totalEntries++
                val n = e.name
                if (n.endsWith(".dex")) dexCount++
                if (n.startsWith("META-INF/") && (n.endsWith(".RSA") || n.endsWith(".DSA") || n.endsWith(".EC"))) {
                    hasV1 = true
                }
                if (n.startsWith("lib/") && !e.isDirectory) {
                    val parts = n.split('/')
                    if (parts.size >= 3) abis.add(parts[1])
                }
            }
        }
        val scheme = when {
            certSha256 != "Unknown" && hasV1 -> "V1 + V2/V3"
            certSha256 != "Unknown" -> "V2 / V3"
            hasV1 -> "V1 (JAR)"
            else -> "Unsigned / Unknown"
        }

        MtApkInfo(
            apkFile = apkFile,
            appLabel = appLabel,
            packageName = pkgInfo?.packageName ?: "(Unavailable)",
            versionName = pkgInfo?.versionName ?: "?",
            versionCode = versionCode,
            fileSize = apkFile.length(),
            minSdk = pkgInfo?.applicationInfo?.minSdkVersion ?: 0,
            targetSdk = pkgInfo?.applicationInfo?.targetSdkVersion ?: 0,
            signatureScheme = scheme,
            certSha256 = certSha256,
            permissions = pkgInfo?.requestedPermissions?.toList().orEmpty(),
            activitiesCount = pkgInfo?.activities?.size ?: 0,
            servicesCount = pkgInfo?.services?.size ?: 0,
            receiversCount = pkgInfo?.receivers?.size ?: 0,
            dexCount = dexCount,
            nativeAbis = abis.toList().sorted(),
            totalEntries = totalEntries
        )
    }

    fun computeFileProperties(item: MtFileItem): MtFileProperties {
        val f = File(item.fullPath)
        val r = f.canRead()
        val w = f.canWrite()
        val x = f.canExecute()
        val posix = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Files.getPosixFilePermissions(f.toPath())
            } else null
        }.getOrNull()

        val (octal, rwx) = if (posix != null) {
            posixToStrings(posix)
        } else {
            val u = (if (r) 4 else 0) + (if (w) 2 else 0) + (if (x) 1 else 0)
            "$u${u}0" to "${if (r) 'r' else '-'}${if (w) 'w' else '-'}${if (x) 'x' else '-'}${'-'.toString().repeat(6)}"
        }

        if (f.isDirectory) {
            return MtFileProperties(
                item = item,
                readable = r,
                writable = w,
                executable = x,
                octalPermissions = octal,
                rwxPermissions = rwx,
                md5 = "-",
                sha1 = "-",
                sha256 = "-",
                crc32 = "-",
                childItemsCount = f.listFiles()?.size ?: 0
            )
        }

        val md5 = MessageDigest.getInstance("MD5")
        val sha1 = MessageDigest.getInstance("SHA-1")
        val sha256 = MessageDigest.getInstance("SHA-256")
        val crc = CRC32()
        runCatching {
            FileInputStream(f).use { fis ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = fis.read(buf)
                    if (read <= 0) break
                    md5.update(buf, 0, read)
                    sha1.update(buf, 0, read)
                    sha256.update(buf, 0, read)
                    crc.update(buf, 0, read)
                }
            }
        }
        return MtFileProperties(
            item = item,
            readable = r,
            writable = w,
            executable = x,
            octalPermissions = octal,
            rwxPermissions = rwx,
            md5 = md5.digest().toHexString(),
            sha1 = sha1.digest().toHexString(),
            sha256 = sha256.digest().toHexString(),
            crc32 = "%08X".format(crc.value)
        )
    }

    private fun ByteArray.toHexString(): String = joinToString("") { "%02x".format(it) }

    private fun posixToStrings(perms: Set<PosixFilePermission>): Pair<String, String> {
        fun bit(r: PosixFilePermission, w: PosixFilePermission, x: PosixFilePermission): Pair<Int, String> {
            val rv = if (r in perms) 4 else 0
            val wv = if (w in perms) 2 else 0
            val xv = if (x in perms) 1 else 0
            val str = "${if (rv > 0) 'r' else '-'}${if (wv > 0) 'w' else '-'}${if (xv > 0) 'x' else '-'}"
            return (rv + wv + xv) to str
        }
        val (uOct, uStr) = bit(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE)
        val (gOct, gStr) = bit(PosixFilePermission.GROUP_READ, PosixFilePermission.GROUP_WRITE, PosixFilePermission.GROUP_EXECUTE)
        val (oOct, oStr) = bit(PosixFilePermission.OTHERS_READ, PosixFilePermission.OTHERS_WRITE, PosixFilePermission.OTHERS_EXECUTE)
        return "$uOct$gOct$oOct" to "$uStr$gStr$oStr"
    }

    fun applyPermissionsOctal(file: File, octal: String): MtOpResult {
        val clean = octal.trim()
        if (clean.length != 3 || clean.any { it !in '0'..'7' }) {
            return MtOpResult(false, "সঠিক ৩-ডিজিটের অক্টাল মোড দিন (যেমন 755 বা 644)")
        }
        val u = clean[0] - '0'
        val g = clean[1] - '0'
        val o = clean[2] - '0'
        val posixSet = HashSet<PosixFilePermission>()
        if ((u and 4) != 0) posixSet.add(PosixFilePermission.OWNER_READ)
        if ((u and 2) != 0) posixSet.add(PosixFilePermission.OWNER_WRITE)
        if ((u and 1) != 0) posixSet.add(PosixFilePermission.OWNER_EXECUTE)
        if ((g and 4) != 0) posixSet.add(PosixFilePermission.GROUP_READ)
        if ((g and 2) != 0) posixSet.add(PosixFilePermission.GROUP_WRITE)
        if ((g and 1) != 0) posixSet.add(PosixFilePermission.GROUP_EXECUTE)
        if ((o and 4) != 0) posixSet.add(PosixFilePermission.OTHERS_READ)
        if ((o and 2) != 0) posixSet.add(PosixFilePermission.OTHERS_WRITE)
        if ((o and 1) != 0) posixSet.add(PosixFilePermission.OTHERS_EXECUTE)

        val nioOk = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Files.setPosixFilePermissions(file.toPath(), posixSet)
                true
            } else false
        }.getOrDefault(false)

        if (nioOk) return MtOpResult(true, "Permissions ($clean) আপডেট হয়েছে", 1)

        val rOk = file.setReadable((u and 4) != 0, (g and 4) == 0 && (o and 4) == 0)
        val wOk = file.setWritable((u and 2) != 0, (g and 2) == 0 && (o and 2) == 0)
        val xOk = file.setExecutable((u and 1) != 0, (g and 1) == 0 && (o and 1) == 0)
        return if (rOk || wOk || xOk) {
            MtOpResult(true, "Permissions ($clean) আপডেট হয়েছে", 1)
        } else {
            MtOpResult(false, "Android ফাইল সিস্টেমে অনুমতি পরিবর্তন করা যায়নি")
        }
    }

    fun loadHexWindow(file: File, offset: Long, length: Int = 512): Result<MtHexWindow> = runCatching {
        val total = file.length()
        val clampedOffset = offset.coerceIn(0L, total)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(clampedOffset)
            val toRead = minOf(length.toLong(), (total - clampedOffset).coerceAtLeast(0L)).toInt()
            val buf = ByteArray(toRead)
            val actuallyRead = if (toRead > 0) raf.read(buf) else 0
            val finalBytes = if (actuallyRead in 0 until toRead) buf.copyOf(actuallyRead) else buf
            MtHexWindow(file = file, totalLength = total, offset = clampedOffset, bytes = finalBytes)
        }
    }

    fun patchHexBytes(file: File, offset: Long, newBytes: ByteArray): MtOpResult {
        if (newBytes.isEmpty()) return MtOpResult(false, "পরিবর্তন করার জন্য কোনো বাইট নেই")
        return runCatching {
            RandomAccessFile(file, "rw").use { raf ->
                if (offset < 0 || offset > raf.length()) error("Invalid file offset")
                raf.seek(offset)
                raf.write(newBytes)
            }
            MtOpResult(true, "Offset 0x${offset.toString(16).uppercase(Locale.US)}-এ ${newBytes.size} বাইট সেভ হয়েছে", 1)
        }.getOrElse { err ->
            MtOpResult(false, "Hex সেভ ব্যর্থ: ${err.message}")
        }
    }

    fun parseHexBytes(raw: String): ByteArray? {
        val clean = raw.replace(" ", "").replace("\n", "").replace(",", "").trim()
        if (clean.isEmpty() || clean.length % 2 != 0) return null
        return runCatching {
            ByteArray(clean.length / 2) { idx ->
                clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }

    fun searchBytesInFile(file: File, pattern: ByteArray, fromOffset: Long): Long? {
        if (pattern.isEmpty() || !file.isFile) return null
        val total = file.length()
        if (fromOffset >= total) return null
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                var pos = fromOffset.coerceAtLeast(0L)
                val overlap = (pattern.size - 1).coerceAtLeast(0)
                val chunkBuf = ByteArray(64 * 1024 + overlap)
                while (pos < total) {
                    raf.seek(pos)
                    val read = raf.read(chunkBuf)
                    if (read < pattern.size) break
                    for (i in 0..(read - pattern.size)) {
                        var match = true
                        for (j in pattern.indices) {
                            if (chunkBuf[i + j] != pattern[j]) {
                                match = false
                                break
                            }
                        }
                        if (match) return@use pos + i
                    }
                    val step = (read - overlap).coerceAtLeast(1)
                    pos += step
                }
                null
            }
        }.getOrNull()
    }

    /** Line-by-line LCS diff for MT Manager Text Compare. */
    fun computeTextDiff(leftText: String, rightText: String, maxLinesPerSide: Int = 600): List<MtDiffLine> {
        val a = leftText.lines().take(maxLinesPerSide)
        val b = rightText.lines().take(maxLinesPerSide)
        val m = a.size
        val n = b.size
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }
        val out = mutableListOf<MtDiffLine>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            when {
                a[i] == b[j] -> {
                    out.add(MtDiffLine(MtDiffOp.SAME, i + 1, j + 1, a[i]))
                    i++; j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    out.add(MtDiffLine(MtDiffOp.REMOVED, i + 1, null, a[i]))
                    i++
                }
                else -> {
                    out.add(MtDiffLine(MtDiffOp.ADDED, null, j + 1, b[j]))
                    j++
                }
            }
        }
        while (i < m) {
            out.add(MtDiffLine(MtDiffOp.REMOVED, i + 1, null, a[i]))
            i++
        }
        while (j < n) {
            out.add(MtDiffLine(MtDiffOp.ADDED, null, j + 1, b[j]))
            j++
        }
        return out
    }
}
