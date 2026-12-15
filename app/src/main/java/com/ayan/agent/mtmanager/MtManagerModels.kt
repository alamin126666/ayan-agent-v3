package com.ayan.agent.mtmanager

import com.ayan.agent.data.FolderSearchMatch
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

enum class MtPaneId {
    LEFT, RIGHT;

    fun other(): MtPaneId = if (this == LEFT) RIGHT else LEFT
}

enum class MtSortBy(val label: String) {
    NAME("Name"),
    SIZE("Size"),
    DATE("Date"),
    TYPE("Type")
}

sealed interface MtPaneLocation {
    val displayPath: String

    data class Directory(val dir: File) : MtPaneLocation {
        override val displayPath: String get() = dir.absolutePath
    }

    data class Archive(
        val archiveFile: File,
        val innerPath: String = "",
        val returnDir: File = archiveFile.parentFile ?: archiveFile
    ) : MtPaneLocation {
        override val displayPath: String
            get() {
                val clean = innerPath.trim('/')
                return if (clean.isEmpty()) "${archiveFile.name}/" else "${archiveFile.name}/$clean/"
            }
    }
}

data class MtFileItem(
    val id: String,
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val isUpEntry: Boolean = false,
    val isArchiveEntry: Boolean = false,
    val archiveFilePath: String? = null,
    val archiveEntryPath: String = "",
    val size: Long = 0L,
    val lastModified: Long = 0L,
    val permissionsLabel: String = "",
    val isArchive: Boolean = false,
    val isApk: Boolean = false,
    val isImage: Boolean = false
)

enum class MtCompareStatus {
    ONLY_LEFT,
    ONLY_RIGHT,
    DIFFERENT,
    SAME
}

data class MtPaneState(
    val paneId: MtPaneId,
    val location: MtPaneLocation,
    val items: List<MtFileItem> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val selectionMode: Boolean = false,
    val folderCount: Int = 0,
    val fileCount: Int = 0,
    val errorMessage: String? = null,
    val searchQuery: String = "",
    val searchResults: List<FolderSearchMatch> = emptyList(),
    val searching: Boolean = false,
    val compareMap: Map<String, MtCompareStatus> = emptyMap()
)

enum class MtDiffOp { SAME, ADDED, REMOVED }

data class MtDiffLine(
    val op: MtDiffOp,
    val leftLineNum: Int?,
    val rightLineNum: Int?,
    val text: String
)

data class MtApkInfo(
    val apkFile: File,
    val appLabel: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val fileSize: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val signatureScheme: String,
    val certSha256: String,
    val permissions: List<String>,
    val activitiesCount: Int,
    val servicesCount: Int,
    val receiversCount: Int,
    val dexCount: Int,
    val nativeAbis: List<String>,
    val totalEntries: Int
)

data class MtFileProperties(
    val item: MtFileItem,
    val readable: Boolean,
    val writable: Boolean,
    val executable: Boolean,
    val octalPermissions: String,
    val rwxPermissions: String,
    val md5: String,
    val sha1: String,
    val sha256: String,
    val crc32: String,
    val childItemsCount: Int? = null
)

data class MtBatchRenamePreview(
    val item: MtFileItem,
    val oldName: String,
    val newName: String,
    val changed: Boolean,
    val conflict: Boolean = false
)

data class MtHexWindow(
    val file: File,
    val totalLength: Long,
    val offset: Long,
    val bytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MtHexWindow) return false
        return file == other.file && totalLength == other.totalLength &&
            offset == other.offset && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var res = file.hashCode()
        res = 31 * res + totalLength.hashCode()
        res = 31 * res + offset.hashCode()
        res = 31 * res + bytes.contentHashCode()
        return res
    }
}

sealed interface MtViewerState {
    data class TextEditor(
        val title: String,
        val file: File?,
        val archiveFile: File? = null,
        val archiveEntryPath: String? = null,
        val initialContent: String,
        val readOnly: Boolean = false
    ) : MtViewerState

    data class HexEditor(
        val window: MtHexWindow,
        val highlightedByteIndex: Int? = null
    ) : MtViewerState

    data class TextDiff(
        val leftTitle: String,
        val rightTitle: String,
        val lines: List<MtDiffLine>
    ) : MtViewerState

    data class ImageViewer(
        val title: String,
        val file: File
    ) : MtViewerState

    data class ApkInspector(
        val info: MtApkInfo
    ) : MtViewerState

    data class PropertiesModal(
        val props: MtFileProperties
    ) : MtViewerState
}

/**
 * Lightweight bridge allowing MT Manager to jump directly into the Terminal tab
 * and `cd` into the chosen directory cleanly.
 */
object TerminalNavigationBridge {
    val pendingCdPath = MutableStateFlow<String?>(null)
}
