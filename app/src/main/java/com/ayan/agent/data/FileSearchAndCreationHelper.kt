package com.ayan.agent.data

import android.os.Build
import android.os.Environment
import java.io.File
import java.util.Locale

data class FolderCreationOutcome(
    val success: Boolean,
    val folder: File? = null,
    val alreadyExisted: Boolean = false,
    val needsStoragePermission: Boolean = false,
    val errorMessage: String = ""
)

data class FolderSearchMatch(
    val file: File,
    val relativePath: String,
    val matchScore: Int
)

/**
 * Shared file/folder search & safe folder creation helper used by the folder picker,
 * code editor, and MT Manager. Guarantees strictly case-insensitive (Locale.ROOT)
 * recursive search and explicit failure reasons for folder creation.
 */
object FileSearchAndCreationHelper {

    private val SEARCH_SKIP_DIRS = setOf(
        ".git", ".gradle", "build", "node_modules", ".idea", "__pycache__",
        ".dart_tool", ".cxx", ".kotlin", ".venv", "venv"
    )

    private val INVALID_SEGMENT_CHARS = setOf('\u0000', ':', '*', '?', '"', '<', '>', '|', '\\')

    fun hasExternalStorageManagerPermission(): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    } catch (_: Exception) {
        false
    }

    fun isPathInsideExternalStorage(dir: File): Boolean {
        val sdPath = runCatching { Environment.getExternalStorageDirectory().absolutePath }
            .getOrNull()
            ?: return false
        val targetPath = dir.absolutePath
        return targetPath == sdPath || targetPath.startsWith("$sdPath/") ||
            targetPath.startsWith("/sdcard") || targetPath.startsWith("/storage/emulated/")
    }

    /**
     * Creates a single or nested folder inside [parentDir] with explicit validation and
     * actionable diagnostics when Android scoped-storage permission is missing or parent is read-only.
     */
    fun createFolderSafe(
        parentDir: File,
        rawName: String,
        hasStorageAccess: Boolean = hasExternalStorageManagerPermission()
    ): FolderCreationOutcome {
        val normalizedInput = rawName.trim().replace('\\', '/').trim('/')
        if (normalizedInput.isEmpty()) {
            return FolderCreationOutcome(
                success = false,
                errorMessage = "ফোল্ডারের নাম খালি রাখা যাবে না।"
            )
        }
        if (normalizedInput.any { it in INVALID_SEGMENT_CHARS }) {
            return FolderCreationOutcome(
                success = false,
                errorMessage = "ফোল্ডারের নামে অবৈধ চিহ্ন (: * ? \" < > | \\) ব্যবহার করা যাবে না।"
            )
        }

        val segments = normalizedInput.split('/').filter { it.isNotBlank() }
        if (segments.isEmpty() || segments.any { it == "." || it == ".." }) {
            return FolderCreationOutcome(
                success = false,
                errorMessage = "সঠিক ফোল্ডারের নাম লিখুন ('.' বা '..' গ্রহণযোগ্য নয়)।"
            )
        }

        if (!parentDir.exists() || !parentDir.isDirectory) {
            return FolderCreationOutcome(
                success = false,
                errorMessage = "মূল ফোল্ডারটি খুঁজে পাওয়া যায়নি: ${parentDir.absolutePath}"
            )
        }

        val needsPerm = !hasStorageAccess && isPathInsideExternalStorage(parentDir)
        if (needsPerm) {
            return FolderCreationOutcome(
                success = false,
                needsStoragePermission = true,
                errorMessage = "Internal Storage-এ ফোল্ডার তৈরি করতে 'All Files Access' অনুমতি দিন।"
            )
        }

        // Walk segments to ensure no segment collides with an existing regular file.
        var cursor = parentDir
        for (seg in segments) {
            val next = File(cursor, seg)
            if (next.exists() && !next.isDirectory) {
                return FolderCreationOutcome(
                    success = false,
                    errorMessage = "'${next.name}' নামে ইতিমধ্যেই একটি ফাইল রয়েছে।"
                )
            }
            cursor = next
        }

        if (cursor.exists() && cursor.isDirectory) {
            return FolderCreationOutcome(
                success = true,
                folder = cursor,
                alreadyExisted = true
            )
        }

        val created = runCatching { cursor.mkdirs() }.getOrDefault(false)
        if (created || (cursor.exists() && cursor.isDirectory)) {
            return FolderCreationOutcome(
                success = true,
                folder = cursor,
                alreadyExisted = false
            )
        }

        val permissionLikely = isPathInsideExternalStorage(parentDir) && !parentDir.canWrite()
        return FolderCreationOutcome(
            success = false,
            needsStoragePermission = permissionLikely,
            errorMessage = if (permissionLikely) {
                "এই ফোল্ডারে লেখার অনুমতি নেই — Storage অনুমতি দিন অথবা Termux Home ব্যবহার করুন।"
            } else {
                "ফোল্ডার তৈরি করা যায়নি (${cursor.name}): এই ডিরেক্টরিটি read-only হতে পারে।"
            }
        )
    }

    /**
     * Case-insensitive (`Locale.ROOT`) matching supporting exact substrings and multi-word
     * token matching (e.g. "wingo" matches "bd-alamin-WINGO-firebase", "af money" matches "AF_MONEY_SAFER").
     */
    fun scoreNameMatch(candidateName: String, rawQuery: String): Int {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return 1
        val name = candidateName.lowercase(Locale.ROOT)
        if (name == q) return 100
        if (name.startsWith(q)) return 85
        if (name.contains(q)) return 70

        val normalizedName = name.replace('-', ' ').replace('_', ' ')
        val normalizedQuery = q.replace('-', ' ').replace('_', ' ')
        if (normalizedName.contains(normalizedQuery)) return 60

        val tokens = normalizedQuery.split(' ').filter { it.isNotEmpty() }
        if (tokens.size > 1 && tokens.all { normalizedName.contains(it) }) {
            return 50
        }
        return 0
    }

    /**
     * Breadth-first recursive case-insensitive search inside [rootDir].
     * Finds BOTH folders and files across subdirectories cleanly, capped by [maxDepth] and [maxResults].
     */
    fun searchRecursiveCaseInsensitive(
        rootDir: File,
        query: String,
        includeFiles: Boolean,
        includeDirs: Boolean = true,
        maxDepth: Int = 5,
        maxResults: Int = 120,
        skipAndroidDataNoise: Boolean = true
    ): List<FolderSearchMatch> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty() || !rootDir.exists() || !rootDir.isDirectory) return emptyList()

        val results = mutableListOf<FolderSearchMatch>()
        val seenPaths = HashSet<String>(256)
        val queue = ArrayDeque<Pair<File, Int>>()
        queue.addLast(rootDir to 0)
        var visitedDirs = 0
        val maxDirsToScan = 2500

        while (queue.isNotEmpty() && results.size < maxResults && visitedDirs < maxDirsToScan) {
            val (dir, depth) = queue.removeFirst()
            visitedDirs++
            val children = runCatching { dir.listFiles() }.getOrNull() ?: continue

            for (child in children) {
                val isDir = child.isDirectory
                val childName = child.name
                val rel = runCatching { child.relativeTo(rootDir).path.replace('\\', '/') }
                    .getOrDefault(childName)

                val shouldCheckMatch = (isDir && includeDirs) || (!isDir && includeFiles)
                if (shouldCheckMatch) {
                    val nameScore = scoreNameMatch(childName, cleanQuery)
                    val pathScore = if (nameScore == 0 && cleanQuery.contains('/')) {
                        scoreNameMatch(rel, cleanQuery)
                    } else 0
                    val bestScore = maxOf(nameScore, pathScore)
                    if (bestScore > 0 && seenPaths.add(child.absolutePath)) {
                        // Slightly prioritize shallower matches and directories
                        val depthBonus = (maxDepth - depth).coerceAtLeast(0) * 2
                        val dirBonus = if (isDir) 3 else 0
                        results.add(
                            FolderSearchMatch(
                                file = child,
                                relativePath = rel,
                                matchScore = bestScore + depthBonus + dirBonus
                            )
                        )
                        if (results.size >= maxResults) break
                    }
                }

                if (isDir && depth < maxDepth) {
                    val lowerName = childName.lowercase(Locale.ROOT)
                    val skipNoise = childName in SEARCH_SKIP_DIRS ||
                        (skipAndroidDataNoise && (rel.equals("Android/data", ignoreCase = true) ||
                            rel.equals("Android/obb", ignoreCase = true)))
                    if (!skipNoise && lowerName != "." && lowerName != "..") {
                        queue.addLast(child to (depth + 1))
                    }
                }
            }
        }

        return results.sortedWith(
            compareByDescending<FolderSearchMatch> { it.matchScore }
                .thenByDescending { it.file.isDirectory }
                .thenBy { it.relativePath.lowercase(Locale.ROOT) }
        )
    }
}
