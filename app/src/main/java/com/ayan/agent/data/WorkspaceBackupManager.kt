package com.ayan.agent.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WorkspaceBackupEntry(
    val id: String,
    val relativePath: String,
    val snapshotName: String,
    val createdAt: Long,
    val operation: String,
    val sizeBytes: Long,
    val storedInPrivateFallback: Boolean = false
)

/**
 * Automatic source-code backup & restore manager.
 * Before write_file / edit_file / delete_file mutates an existing file, its exact bytes
 * are snapshotted into `.ayan_backup/snapshots/` inside the active workspace (or an
 * app-private fallback directory when the workspace isn't directly writable), tracked
 * in `backups_index.json` so any file can be inspected and restored cleanly.
 */
object WorkspaceBackupManager {

    const val BACKUP_DIR_NAME = ".ayan_backup"
    private const val SNAPSHOTS_DIR_NAME = "snapshots"
    private const val INDEX_FILE_NAME = "backups_index.json"
    private const val MAX_SNAPSHOT_BYTES = 8 * 1024 * 1024 // 8 MB safety cap
    private const val MAX_BACKUPS_TO_KEEP = 60

    private val gson = Gson()
    private val indexType = object : TypeToken<List<WorkspaceBackupEntry>>() {}.type

    fun isBackupInternalPath(relativePath: String): Boolean {
        val norm = relativePath.trim().replace('\\', '/').trimStart('/')
        return norm == BACKUP_DIR_NAME || norm.startsWith("$BACKUP_DIR_NAME/")
    }

    /**
     * Captures a pre-mutation snapshot if [relativePath] currently exists in the workspace.
     * Returns the created snapshot ID, or null if the file did not exist (new file creation)
     * or exceeded the size cap.
     */
    fun backupBeforeMutation(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        relativePath: String,
        operation: String
    ): String? {
        val cleanRel = relativePath.trim().replace('\\', '/').trimStart('/')
        if (cleanRel.isBlank() || isBackupInternalPath(cleanRel)) return null

        val existingBytes = readExistingFileBytes(context, folderPath, folderUri, cleanRel)
            ?: return null
        if (existingBytes.size > MAX_SNAPSHOT_BYTES) return null

        val now = System.currentTimeMillis()
        val id = buildString {
            append(SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now)))
            append("_")
            append((now % 1000L).toString().padStart(3, '0'))
        }
        val safeLeaf = cleanRel.replace('/', '_').replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(64)
        val snapshotName = "${id}__${safeLeaf}"

        // Try saving inside the workspace `.ayan_backup/` first (local FS or SAF)
        val savedInWorkspace = saveSnapshotToWorkspace(
            context = context,
            folderPath = folderPath,
            folderUri = folderUri,
            snapshotName = snapshotName,
            bytes = existingBytes,
            entry = WorkspaceBackupEntry(
                id = id,
                relativePath = cleanRel,
                snapshotName = snapshotName,
                createdAt = now,
                operation = operation,
                sizeBytes = existingBytes.size.toLong(),
                storedInPrivateFallback = false
            )
        )
        if (savedInWorkspace) return id

        // Fallback to app-private directory so backups still succeed even on restricted URIs
        val fallbackDir = privateFallbackDir(context, folderPath, folderUri)
        val savedInPrivate = saveSnapshotToLocalDir(
            backupRoot = fallbackDir,
            snapshotName = snapshotName,
            bytes = existingBytes,
            entry = WorkspaceBackupEntry(
                id = id,
                relativePath = cleanRel,
                snapshotName = snapshotName,
                createdAt = now,
                operation = operation,
                sizeBytes = existingBytes.size.toLong(),
                storedInPrivateFallback = true
            )
        )
        return if (savedInPrivate) id else null
    }

    fun listBackups(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        filterPath: String? = null,
        limit: Int = 25
    ): List<WorkspaceBackupEntry> {
        val combined = mutableListOf<WorkspaceBackupEntry>()
        combined.addAll(readWorkspaceIndex(context, folderPath, folderUri))
        combined.addAll(readLocalIndex(privateFallbackDir(context, folderPath, folderUri)))

        val filter = filterPath?.trim()?.replace('\\', '/')?.trimStart('/')?.takeIf { it.isNotBlank() }
        return combined
            .distinctBy { it.id }
            .filter { entry ->
                filter == null || entry.relativePath.equals(filter, ignoreCase = true) ||
                    entry.relativePath.contains(filter, ignoreCase = true)
            }
            .sortedByDescending { it.createdAt }
            .take(limit.coerceIn(1, 60))
    }

    fun restoreBackup(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        backupId: String? = null,
        relativePath: String? = null
    ): Pair<Boolean, String> {
        val cleanId = backupId?.trim()?.takeIf { it.isNotBlank() }
        val cleanTarget = relativePath?.trim()?.replace('\\', '/')?.trimStart('/')?.takeIf { it.isNotBlank() }
        val all = listBackups(context, folderPath, folderUri, filterPath = null, limit = MAX_BACKUPS_TO_KEEP)

        val chosen = when {
            cleanId != null -> all.firstOrNull { it.id == cleanId }
            cleanTarget != null -> all.firstOrNull { it.relativePath.equals(cleanTarget, ignoreCase = true) }
                ?: all.firstOrNull { it.relativePath.endsWith("/$cleanTarget", ignoreCase = true) }
            else -> all.firstOrNull()
        } ?: return false to "No matching backup snapshot found (backup_id=${cleanId ?: "-"}, path=${cleanTarget ?: "-"})."

        val snapshotBytes = readSnapshotBytes(context, folderPath, folderUri, chosen)
            ?: return false to "Backup snapshot file '${chosen.snapshotName}' is missing or unreadable."

        // Safety snapshot of current state right before restoring
        backupBeforeMutation(
            context = context,
            folderPath = folderPath,
            folderUri = folderUri,
            relativePath = chosen.relativePath,
            operation = "pre_restore"
        )

        val written = writeRestoredBytes(context, folderPath, folderUri, chosen.relativePath, snapshotBytes)
        if (!written) {
            return false to "Failed to write restored content to '${chosen.relativePath}'."
        }
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(chosen.createdAt))
        return true to "Restored '${chosen.relativePath}' from backup ${chosen.id} (taken before '${chosen.operation}' at $ts, ${chosen.sizeBytes} bytes)."
    }

    private fun readExistingFileBytes(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        cleanRel: String
    ): ByteArray? {
        if (!folderPath.isNullOrBlank()) {
            val root = File(folderPath)
            val target = File(root, cleanRel)
            if (target.exists() && target.isFile) {
                return runCatching {
                    if (target.length() > MAX_SNAPSHOT_BYTES) null else target.readBytes()
                }.getOrNull()
            }
        }
        if (!folderUri.isNullOrBlank()) {
            val rootDoc = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(folderUri)) }.getOrNull()
                ?: return null
            val targetDoc = findDocByRelPath(rootDoc, cleanRel) ?: return null
            if (!targetDoc.isFile || targetDoc.length() > MAX_SNAPSHOT_BYTES) return null
            return runCatching {
                context.contentResolver.openInputStream(targetDoc.uri)?.use { it.readBytes() }
            }.getOrNull()
        }
        return null
    }

    private fun saveSnapshotToWorkspace(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        snapshotName: String,
        bytes: ByteArray,
        entry: WorkspaceBackupEntry
    ): Boolean {
        if (!folderPath.isNullOrBlank()) {
            val root = File(folderPath)
            if (root.exists() && root.isDirectory) {
                return saveSnapshotToLocalDir(File(root, BACKUP_DIR_NAME), snapshotName, bytes, entry)
            }
        }
        if (!folderUri.isNullOrBlank()) {
            return runCatching {
                val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(folderUri)) ?: return false
                val backupDoc = rootDoc.findFile(BACKUP_DIR_NAME)?.takeIf { it.isDirectory }
                    ?: rootDoc.createDirectory(BACKUP_DIR_NAME)
                    ?: return false
                val snapshotsDoc = backupDoc.findFile(SNAPSHOTS_DIR_NAME)?.takeIf { it.isDirectory }
                    ?: backupDoc.createDirectory(SNAPSHOTS_DIR_NAME)
                    ?: return false
                snapshotsDoc.findFile(snapshotName)?.delete()
                val snapFile = snapshotsDoc.createFile("application/octet-stream", snapshotName) ?: return false
                context.contentResolver.openOutputStream(snapFile.uri, "wt")?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: return false

                val currentIndex = readSafIndex(context, backupDoc).toMutableList()
                currentIndex.add(0, entry)
                val pruned = pruneEntries(currentIndex) { removed ->
                    snapshotsDoc.findFile(removed.snapshotName)?.delete()
                }
                val existingIdx = backupDoc.findFile(INDEX_FILE_NAME)
                val idxDoc = existingIdx?.takeIf { it.isFile }
                    ?: backupDoc.createFile("application/json", INDEX_FILE_NAME)
                    ?: return false
                context.contentResolver.openOutputStream(idxDoc.uri, "wt")?.use { out ->
                    out.write(gson.toJson(pruned).toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: return false
                true
            }.getOrDefault(false)
        }
        return false
    }

    private fun saveSnapshotToLocalDir(
        backupRoot: File,
        snapshotName: String,
        bytes: ByteArray,
        entry: WorkspaceBackupEntry
    ): Boolean = runCatching {
        val snapshotsDir = File(backupRoot, SNAPSHOTS_DIR_NAME)
        if (!snapshotsDir.exists()) snapshotsDir.mkdirs()
        if (!snapshotsDir.isDirectory) return false

        File(snapshotsDir, snapshotName).writeBytes(bytes)
        val currentIndex = readLocalIndex(backupRoot).toMutableList()
        currentIndex.add(0, entry)
        val pruned = pruneEntries(currentIndex) { removed ->
            runCatching { File(snapshotsDir, removed.snapshotName).delete() }
        }
        File(backupRoot, INDEX_FILE_NAME).writeText(gson.toJson(pruned), Charsets.UTF_8)
        true
    }.getOrDefault(false)

    private fun pruneEntries(
        entries: List<WorkspaceBackupEntry>,
        onDelete: (WorkspaceBackupEntry) -> Unit
    ): List<WorkspaceBackupEntry> {
        val sorted = entries.distinctBy { it.id }.sortedByDescending { it.createdAt }
        if (sorted.size <= MAX_BACKUPS_TO_KEEP) return sorted
        val kept = sorted.take(MAX_BACKUPS_TO_KEEP)
        sorted.drop(MAX_BACKUPS_TO_KEEP).forEach(onDelete)
        return kept
    }

    private fun readWorkspaceIndex(
        context: Context,
        folderPath: String?,
        folderUri: String?
    ): List<WorkspaceBackupEntry> {
        if (!folderPath.isNullOrBlank()) {
            val local = readLocalIndex(File(folderPath, BACKUP_DIR_NAME))
            if (local.isNotEmpty()) return local
        }
        if (!folderUri.isNullOrBlank()) {
            val rootDoc = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(folderUri)) }.getOrNull()
                ?: return emptyList()
            val backupDoc = rootDoc.findFile(BACKUP_DIR_NAME)?.takeIf { it.isDirectory } ?: return emptyList()
            return readSafIndex(context, backupDoc)
        }
        return emptyList()
    }

    private fun readLocalIndex(backupRoot: File): List<WorkspaceBackupEntry> {
        val file = File(backupRoot, INDEX_FILE_NAME)
        if (!file.exists() || !file.isFile) return emptyList()
        return runCatching {
            gson.fromJson<List<WorkspaceBackupEntry>>(file.readText(Charsets.UTF_8), indexType).orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun readSafIndex(context: Context, backupDoc: DocumentFile): List<WorkspaceBackupEntry> {
        val idxFile = backupDoc.findFile(INDEX_FILE_NAME)?.takeIf { it.isFile } ?: return emptyList()
        return runCatching {
            val txt = context.contentResolver.openInputStream(idxFile.uri)
                ?.use { it.readBytes().toString(Charsets.UTF_8) }
                .orEmpty()
            if (txt.isBlank()) emptyList()
            else gson.fromJson<List<WorkspaceBackupEntry>>(txt, indexType).orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun readSnapshotBytes(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        entry: WorkspaceBackupEntry
    ): ByteArray? {
        if (entry.storedInPrivateFallback) {
            val f = File(File(privateFallbackDir(context, folderPath, folderUri), SNAPSHOTS_DIR_NAME), entry.snapshotName)
            if (f.exists() && f.isFile) return runCatching { f.readBytes() }.getOrNull()
        }
        if (!folderPath.isNullOrBlank()) {
            val f = File(File(File(folderPath, BACKUP_DIR_NAME), SNAPSHOTS_DIR_NAME), entry.snapshotName)
            if (f.exists() && f.isFile) return runCatching { f.readBytes() }.getOrNull()
        }
        if (!folderUri.isNullOrBlank()) {
            val rootDoc = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(folderUri)) }.getOrNull()
            val snap = rootDoc?.findFile(BACKUP_DIR_NAME)
                ?.findFile(SNAPSHOTS_DIR_NAME)
                ?.findFile(entry.snapshotName)
            if (snap != null && snap.isFile) {
                return runCatching {
                    context.contentResolver.openInputStream(snap.uri)?.use { it.readBytes() }
                }.getOrNull()
            }
        }
        val privateFile = File(File(privateFallbackDir(context, folderPath, folderUri), SNAPSHOTS_DIR_NAME), entry.snapshotName)
        return if (privateFile.exists() && privateFile.isFile) runCatching { privateFile.readBytes() }.getOrNull() else null
    }

    private fun writeRestoredBytes(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        cleanRel: String,
        bytes: ByteArray
    ): Boolean {
        if (!folderPath.isNullOrBlank()) {
            return runCatching {
                val target = File(folderPath, cleanRel)
                target.parentFile?.mkdirs()
                target.writeBytes(bytes)
                true
            }.getOrDefault(false)
        }
        if (!folderUri.isNullOrBlank()) {
            return runCatching {
                val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(folderUri)) ?: return false
                val parts = cleanRel.split('/').filter { it.isNotBlank() }
                if (parts.isEmpty()) return false
                var currentDir = rootDoc
                for (dirName in parts.dropLast(1)) {
                    currentDir = currentDir.findFile(dirName)?.takeIf { it.isDirectory }
                        ?: currentDir.createDirectory(dirName)
                        ?: return false
                }
                val fileName = parts.last()
                val existing = currentDir.findFile(fileName)
                val targetDoc = existing?.takeIf { it.isFile }
                    ?: currentDir.createFile("application/octet-stream", fileName)
                    ?: return false
                context.contentResolver.openOutputStream(targetDoc.uri, "wt")?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: return false
                true
            }.getOrDefault(false)
        }
        return false
    }

    private fun findDocByRelPath(root: DocumentFile, cleanRel: String): DocumentFile? {
        val parts = cleanRel.split('/').filter { it.isNotBlank() }
        var cur: DocumentFile = root
        for (segment in parts) {
            cur = cur.findFile(segment) ?: return null
        }
        return cur
    }

    private fun privateFallbackDir(context: Context, folderPath: String?, folderUri: String?): File {
        val key = (folderPath ?: folderUri ?: "default").hashCode().toUInt().toString(16)
        return File(File(context.filesDir, "ayan_backups"), key)
    }
}
