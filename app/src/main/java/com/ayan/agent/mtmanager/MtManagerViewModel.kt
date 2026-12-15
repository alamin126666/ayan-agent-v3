package com.ayan.agent.mtmanager

import android.app.Application
import android.content.Context
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ayan.agent.data.FileSearchAndCreationHelper
import com.ayan.agent.data.SettingsStore
import com.ayan.agent.data.TermuxBootstrap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MtManagerUiState(
    val leftPane: MtPaneState,
    val rightPane: MtPaneState,
    val activePane: MtPaneId = MtPaneId.LEFT,
    val dualPaneMode: Boolean = true,
    val sortBy: MtSortBy = MtSortBy.NAME,
    val sortAscending: Boolean = true,
    val showHidden: Boolean = false,
    val compareActive: Boolean = false,
    val searchVisible: Boolean = false,
    val busy: Boolean = false,
    val statusBanner: String? = null,
    val hasStorageAccess: Boolean = false,
    val bookmarks: List<String> = emptyList(),
    val viewer: MtViewerState? = null
)

class MtManagerViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefs = appContext.getSharedPreferences("mt_manager_prefs", Context.MODE_PRIVATE)
    private val settingsStore = SettingsStore(appContext)

    val sdcardDir: File = Environment.getExternalStorageDirectory()
    val downloadDir: File = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    val termuxHomeDir: File = TermuxBootstrap.homeDir(appContext.filesDir).apply { mkdirs() }
    val appFilesDir: File = appContext.filesDir

    private fun initialDir(preferSdcard: Boolean): File {
        val hasPerm = FileSearchAndCreationHelper.hasExternalStorageManagerPermission()
        return when {
            preferSdcard && hasPerm && sdcardDir.exists() && sdcardDir.canRead() -> sdcardDir
            !preferSdcard && hasPerm && downloadDir.exists() && downloadDir.canRead() -> downloadDir
            termuxHomeDir.exists() -> termuxHomeDir
            else -> appFilesDir
        }
    }

    private val _uiState = MutableStateFlow(
        MtManagerUiState(
            leftPane = MtPaneState(
                paneId = MtPaneId.LEFT,
                location = MtPaneLocation.Directory(initialDir(preferSdcard = true))
            ),
            rightPane = MtPaneState(
                paneId = MtPaneId.RIGHT,
                location = MtPaneLocation.Directory(initialDir(preferSdcard = false))
            ),
            hasStorageAccess = FileSearchAndCreationHelper.hasExternalStorageManagerPermission(),
            bookmarks = loadBookmarks()
        )
    )
    val uiState: StateFlow<MtManagerUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        refreshAll()
    }

    private fun loadBookmarks(): List<String> {
        val raw = prefs.getString("bookmarks", "").orEmpty()
        return raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    private fun saveBookmarks(list: List<String>) {
        prefs.edit().putString("bookmarks", list.joinToString("\n")).apply()
    }

    fun activePaneState(): MtPaneState {
        val st = _uiState.value
        return if (st.activePane == MtPaneId.LEFT) st.leftPane else st.rightPane
    }

    fun otherPaneState(): MtPaneState {
        val st = _uiState.value
        return if (st.activePane == MtPaneId.LEFT) st.rightPane else st.leftPane
    }

    fun setActivePane(paneId: MtPaneId) {
        _uiState.update { it.copy(activePane = paneId) }
    }

    fun toggleDualPaneMode() {
        _uiState.update { it.copy(dualPaneMode = !it.dualPaneMode) }
    }

    fun toggleSearchBar() {
        _uiState.update { st ->
            val next = !st.searchVisible
            if (!next) {
                st.copy(
                    searchVisible = false,
                    leftPane = st.leftPane.copy(searchQuery = "", searchResults = emptyList(), searching = false),
                    rightPane = st.rightPane.copy(searchQuery = "", searchResults = emptyList(), searching = false)
                )
            } else {
                st.copy(searchVisible = true)
            }
        }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun showStatus(msg: String) {
        _uiState.update { it.copy(statusBanner = msg) }
    }

    fun onStoragePermissionUpdated() {
        val granted = FileSearchAndCreationHelper.hasExternalStorageManagerPermission()
        _uiState.update { it.copy(hasStorageAccess = granted) }
        if (granted && sdcardDir.exists()) {
            val leftLoc = _uiState.value.leftPane.location
            if (leftLoc is MtPaneLocation.Directory && leftLoc.dir.absolutePath == termuxHomeDir.absolutePath) {
                navigateToDir(MtPaneId.LEFT, sdcardDir)
            }
        }
        refreshAll()
    }

    fun refreshAll() {
        refreshPane(MtPaneId.LEFT)
        refreshPane(MtPaneId.RIGHT)
    }

    fun refreshPane(paneId: MtPaneId) {
        viewModelScope.launch {
            val snapshot = _uiState.value
            val pane = if (paneId == MtPaneId.LEFT) snapshot.leftPane else snapshot.rightPane
            val listing = withContext(Dispatchers.IO) {
                MtManagerEngine.listPaneItems(
                    location = pane.location,
                    sortBy = snapshot.sortBy,
                    ascending = snapshot.sortAscending,
                    showHidden = snapshot.showHidden
                )
            }
            val granted = FileSearchAndCreationHelper.hasExternalStorageManagerPermission()
            updatePane(paneId) { p ->
                val validIds = listing.items.mapTo(HashSet()) { it.id }
                p.copy(
                    items = listing.items,
                    folderCount = listing.folderCount,
                    fileCount = listing.fileCount,
                    errorMessage = listing.error,
                    selectedIds = p.selectedIds.intersect(validIds),
                    selectionMode = p.selectionMode && p.selectedIds.any { it in validIds }
                )
            }
            _uiState.update { it.copy(hasStorageAccess = granted) }
            if (_uiState.value.compareActive) {
                recomputeCompareHighlights()
            }
        }
    }

    fun navigateToDir(paneId: MtPaneId, dir: File) {
        updatePane(paneId) {
            it.copy(
                location = MtPaneLocation.Directory(dir),
                selectedIds = emptySet(),
                selectionMode = false,
                searchQuery = "",
                searchResults = emptyList()
            )
        }
        setActivePane(paneId)
        refreshPane(paneId)
    }

    fun navigateUp(paneId: MtPaneId): Boolean {
        val pane = if (paneId == MtPaneId.LEFT) _uiState.value.leftPane else _uiState.value.rightPane
        return when (val loc = pane.location) {
            is MtPaneLocation.Directory -> {
                val parent = loc.dir.parentFile ?: return false
                if (!parent.canRead()) return false
                navigateToDir(paneId, parent)
                true
            }
            is MtPaneLocation.Archive -> {
                val cleanInner = loc.innerPath.trim('/')
                if (cleanInner.isEmpty()) {
                    navigateToDir(paneId, loc.returnDir)
                } else {
                    val parentInner = cleanInner.substringBeforeLast('/', "")
                    updatePane(paneId) {
                        it.copy(
                            location = loc.copy(innerPath = parentInner),
                            selectedIds = emptySet(),
                            selectionMode = false
                        )
                    }
                    refreshPane(paneId)
                }
                true
            }
        }
    }

    fun openItem(paneId: MtPaneId, item: MtFileItem) {
        setActivePane(paneId)
        if (item.isUpEntry) {
            navigateUp(paneId)
            return
        }
        val pane = if (paneId == MtPaneId.LEFT) _uiState.value.leftPane else _uiState.value.rightPane
        if (pane.selectionMode) {
            toggleSelectItem(paneId, item)
            return
        }
        if (item.isDirectory) {
            if (item.isArchiveEntry && pane.location is MtPaneLocation.Archive) {
                updatePane(paneId) {
                    it.copy(
                        location = pane.location.copy(innerPath = item.archiveEntryPath.trim('/')),
                        selectedIds = emptySet(),
                        selectionMode = false
                    )
                }
                refreshPane(paneId)
            } else {
                navigateToDir(paneId, File(item.fullPath))
            }
            return
        }
        if (item.isArchiveEntry) {
            openTextEditor(item)
            return
        }
        val file = File(item.fullPath)
        when {
            item.isApk -> openApkInspector(file)
            item.isArchive -> browseArchive(paneId, file)
            item.isImage -> _uiState.update { it.copy(viewer = MtViewerState.ImageViewer(item.name, file)) }
            else -> openTextEditor(item)
        }
    }

    fun browseArchive(paneId: MtPaneId, archiveFile: File) {
        val currentLoc = (if (paneId == MtPaneId.LEFT) _uiState.value.leftPane else _uiState.value.rightPane).location
        val retDir = (currentLoc as? MtPaneLocation.Directory)?.dir ?: archiveFile.parentFile ?: sdcardDir
        updatePane(paneId) {
            it.copy(
                location = MtPaneLocation.Archive(archiveFile = archiveFile, innerPath = "", returnDir = retDir),
                selectedIds = emptySet(),
                selectionMode = false
            )
        }
        refreshPane(paneId)
    }

    fun toggleSelectItem(paneId: MtPaneId, item: MtFileItem) {
        if (item.isUpEntry) return
        setActivePane(paneId)
        updatePane(paneId) { p ->
            val next = if (item.id in p.selectedIds) p.selectedIds - item.id else p.selectedIds + item.id
            p.copy(selectedIds = next, selectionMode = next.isNotEmpty())
        }
    }

    fun selectAll(paneId: MtPaneId) {
        updatePane(paneId) { p ->
            val all = p.items.filter { !it.isUpEntry }.mapTo(HashSet()) { it.id }
            p.copy(selectedIds = all, selectionMode = all.isNotEmpty())
        }
    }

    fun clearSelection(paneId: MtPaneId) {
        updatePane(paneId) { it.copy(selectedIds = emptySet(), selectionMode = false) }
    }

    fun updateSearchQuery(query: String) {
        val paneId = _uiState.value.activePane
        updatePane(paneId) { it.copy(searchQuery = query) }
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            updatePane(paneId) { it.copy(searchResults = emptyList(), searching = false) }
            return
        }
        val loc = activePaneState().location as? MtPaneLocation.Directory ?: return
        searchJob = viewModelScope.launch {
            updatePane(paneId) { it.copy(searching = true) }
            delay(180L)
            val hits = withContext(Dispatchers.IO) {
                FileSearchAndCreationHelper.searchRecursiveCaseInsensitive(
                    rootDir = loc.dir,
                    query = trimmed,
                    includeFiles = true,
                    includeDirs = true,
                    maxDepth = 5,
                    maxResults = 120
                )
            }
            updatePane(paneId) { it.copy(searchResults = hits, searching = false) }
        }
    }

    fun setSort(sortBy: MtSortBy, ascending: Boolean) {
        _uiState.update { it.copy(sortBy = sortBy, sortAscending = ascending) }
        refreshAll()
    }

    fun toggleShowHidden() {
        _uiState.update { it.copy(showHidden = !it.showHidden) }
        refreshAll()
    }

    fun toggleComparePanes() {
        val next = !_uiState.value.compareActive
        _uiState.update { it.copy(compareActive = next) }
        if (next) {
            recomputeCompareHighlights()
        } else {
            updatePane(MtPaneId.LEFT) { it.copy(compareMap = emptyMap()) }
            updatePane(MtPaneId.RIGHT) { it.copy(compareMap = emptyMap()) }
        }
    }

    private fun recomputeCompareHighlights() {
        val st = _uiState.value
        val leftLoc = st.leftPane.location as? MtPaneLocation.Directory
        val rightLoc = st.rightPane.location as? MtPaneLocation.Directory
        if (leftLoc == null || rightLoc == null) {
            _uiState.update {
                it.copy(
                    compareActive = false,
                    statusBanner = "ফোল্ডার তুলনা করতে উভয় প্যানেই ডিরেক্টরি খোলা থাকতে হবে"
                )
            }
            return
        }
        viewModelScope.launch {
            val (lMap, rMap) = withContext(Dispatchers.IO) {
                MtManagerEngine.compareDirectories(leftLoc.dir, rightLoc.dir)
            }
            updatePane(MtPaneId.LEFT) { it.copy(compareMap = lMap) }
            updatePane(MtPaneId.RIGHT) { it.copy(compareMap = rMap) }
            val diffCount = lMap.values.count { it != MtCompareStatus.SAME } +
                rMap.values.count { it == MtCompareStatus.ONLY_RIGHT }
            showStatus(
                if (diffCount == 0) "দুই প্যানের সব ফাইল একই"
                else "তুলনা সম্পন্ন: $diffCount টি ভিন্নতা পাওয়া গেছে"
            )
        }
    }

    fun copySelectedToOtherPane() {
        val sourcePane = activePaneState()
        val destPane = otherPaneState()
        val destDir = (destPane.location as? MtPaneLocation.Directory)?.dir ?: run {
            showStatus("অন্য প্যানে একটি সাধারণ ফোল্ডার খুলুন (Archive নয়)")
            return
        }
        val selected = sourcePane.items.filter { it.id in sourcePane.selectedIds && !it.isUpEntry }
        if (selected.isEmpty()) {
            showStatus("কপি করার জন্য ফাইল/ফোল্ডার সিলেক্ট করুন")
            return
        }
        runBackgroundOp {
            val res = withContext(Dispatchers.IO) { MtManagerEngine.copyItems(selected, destDir) }
            clearSelection(sourcePane.paneId)
            refreshAll()
            showStatus(res.message)
        }
    }

    fun moveSelectedToOtherPane() {
        val sourcePane = activePaneState()
        val destPane = otherPaneState()
        val destDir = (destPane.location as? MtPaneLocation.Directory)?.dir ?: run {
            showStatus("অন্য প্যানে একটি সাধারণ ফোল্ডার খুলুন")
            return
        }
        val selected = sourcePane.items.filter { it.id in sourcePane.selectedIds && !it.isUpEntry }
        if (selected.isEmpty()) {
            showStatus("Move করার জন্য ফাইল/ফোল্ডার সিলেক্ট করুন")
            return
        }
        runBackgroundOp {
            val res = withContext(Dispatchers.IO) { MtManagerEngine.moveItems(selected, destDir) }
            clearSelection(sourcePane.paneId)
            refreshAll()
            showStatus(res.message)
        }
    }

    fun createFolderInActivePane(name: String, onOutcome: (Boolean, String, Boolean) -> Unit) {
        val dir = (activePaneState().location as? MtPaneLocation.Directory)?.dir ?: run {
            onOutcome(false, "Archive-এর ভেতরে ফোল্ডার তৈরি করা যাবে না", false)
            return
        }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                MtManagerEngine.createFolder(dir, name)
            }
            if (outcome.success) {
                refreshPane(_uiState.value.activePane)
                showStatus("ফোল্ডার তৈরি হয়েছে: ${outcome.folder?.name ?: name}")
                onOutcome(true, "", false)
            } else {
                onOutcome(false, outcome.errorMessage, outcome.needsStoragePermission)
            }
        }
    }

    fun createFileInActivePane(name: String, onDone: (Boolean, String) -> Unit) {
        val dir = (activePaneState().location as? MtPaneLocation.Directory)?.dir ?: run {
            onDone(false, "Archive-এর ভেতরে ফাইল তৈরি করা যাবে না")
            return
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { MtManagerEngine.createFile(dir, name) }
            if (res.success) {
                refreshPane(_uiState.value.activePane)
                showStatus(res.message)
                onDone(true, "")
            } else {
                onDone(false, res.message)
            }
        }
    }

    fun renameItem(item: MtFileItem, newName: String) {
        runBackgroundOp {
            val res = withContext(Dispatchers.IO) { MtManagerEngine.renameItem(item, newName) }
            refreshAll()
            showStatus(res.message)
        }
    }

    fun applyBatchRename(previews: List<MtBatchRenamePreview>) {
        runBackgroundOp {
            val res = withContext(Dispatchers.IO) { MtManagerEngine.applyBatchRename(previews) }
            clearSelection(_uiState.value.activePane)
            refreshAll()
            showStatus(res.message)
        }
    }

    fun deleteItems(items: List<MtFileItem>) {
        if (items.isEmpty()) return
        runBackgroundOp {
            val res = withContext(Dispatchers.IO) { MtManagerEngine.deleteItems(items) }
            clearSelection(_uiState.value.activePane)
            refreshAll()
            showStatus(res.message)
        }
    }

    fun compressSelectedToZip(zipFileName: String) {
        val pane = activePaneState()
        val dir = (pane.location as? MtPaneLocation.Directory)?.dir ?: run {
            showStatus("কেবল সাধারণ ফোল্ডার থেকে ZIP তৈরি করা যায়")
            return
        }
        val selected = pane.items.filter { it.id in pane.selectedIds && !it.isUpEntry }
            .map { File(it.fullPath) }
        if (selected.isEmpty()) {
            showStatus("ZIP করার জন্য আইটেম সিলেক্ট করুন")
            return
        }
        val finalName = if (zipFileName.trim().endsWith(".zip", ignoreCase = true)) {
            zipFileName.trim()
        } else "${zipFileName.trim()}.zip"
        runBackgroundOp {
            val res = withContext(Dispatchers.IO) {
                MtManagerEngine.createZip(selected, File(dir, finalName))
            }
            clearSelection(pane.paneId)
            refreshPane(pane.paneId)
            showStatus(res.message)
        }
    }

    fun extractArchive(archiveFile: File, targetDir: File) {
        runBackgroundOp {
            val res = withContext(Dispatchers.IO) {
                MtManagerEngine.extractArchive(archiveFile, targetDir)
            }
            refreshAll()
            showStatus(res.message)
        }
    }

    fun openTextEditor(item: MtFileItem) {
        viewModelScope.launch {
            val state = withContext(Dispatchers.IO) {
                if (item.isArchiveEntry && item.archiveFilePath != null) {
                    val arch = File(item.archiveFilePath)
                    val txt = MtManagerEngine.readArchiveEntryText(arch, item.archiveEntryPath)
                    txt.map { content ->
                        MtViewerState.TextEditor(
                            title = item.name,
                            file = null,
                            archiveFile = arch,
                            archiveEntryPath = item.archiveEntryPath,
                            initialContent = content
                        )
                    }
                } else {
                    val file = File(item.fullPath)
                    runCatching {
                        if (file.length() > 1_500_000L) {
                            error("ফাইলটি ${MtManagerEngine.formatSize(file.length())} — টেক্সট এডিটরের জন্য ১.৫ MB সীমার বড়; Hex Editor ব্যবহার করুন")
                        }
                        val content = file.readText(Charsets.UTF_8)
                        MtViewerState.TextEditor(title = item.name, file = file, initialContent = content)
                    }
                }
            }
            state.onSuccess { editor ->
                _uiState.update { it.copy(viewer = editor) }
            }.onFailure { err ->
                showStatus(err.message ?: "ফাইল খোলা যায়নি")
            }
        }
    }

    fun saveTextEditor(editor: MtViewerState.TextEditor, newContent: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                when {
                    editor.file != null -> runCatching {
                        editor.file.writeText(newContent, Charsets.UTF_8)
                        MtOpResult(true, "${editor.title} সেভ হয়েছে", 1)
                    }.getOrElse { MtOpResult(false, "সেভ ব্যর্থ: ${it.message}") }
                    editor.archiveFile != null && editor.archiveEntryPath != null -> {
                        MtManagerEngine.updateArchiveTextEntry(editor.archiveFile, editor.archiveEntryPath, newContent)
                    }
                    else -> MtOpResult(false, "সেভ টার্গেট নেই")
                }
            }
            refreshAll()
            showStatus(result.message)
        }
    }

    fun openHexEditor(item: MtFileItem, offset: Long = 0L) {
        if (item.isDirectory || item.isArchiveEntry) {
            showStatus("Hex Editor কেবল লোকাল ফাইলের জন্য প্রযোজ্য")
            return
        }
        val file = File(item.fullPath)
        viewModelScope.launch {
            val win = withContext(Dispatchers.IO) { MtManagerEngine.loadHexWindow(file, offset, 512) }
            win.onSuccess { hw ->
                _uiState.update { it.copy(viewer = MtViewerState.HexEditor(hw)) }
            }.onFailure { err ->
                showStatus("Hex লোড ব্যর্থ: ${err.message}")
            }
        }
    }

    fun navigateHexOffset(file: File, offset: Long, highlightIndex: Int? = null) {
        viewModelScope.launch {
            val win = withContext(Dispatchers.IO) { MtManagerEngine.loadHexWindow(file, offset, 512) }
            win.onSuccess { hw ->
                _uiState.update { it.copy(viewer = MtViewerState.HexEditor(hw, highlightIndex)) }
            }
        }
    }

    fun patchHexByte(file: File, offset: Long, byteVal: Byte, windowOffset: Long) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                MtManagerEngine.patchHexBytes(file, offset, byteArrayOf(byteVal))
            }
            showStatus(res.message)
            navigateHexOffset(file, windowOffset)
        }
    }

    fun searchHexOrAscii(file: File, query: String, isHex: Boolean, fromOffset: Long) {
        val pattern = if (isHex) {
            MtManagerEngine.parseHexBytes(query)
        } else {
            query.toByteArray(Charsets.UTF_8).takeIf { it.isNotEmpty() }
        }
        if (pattern == null) {
            showStatus(if (isHex) "সঠিক Hex বাইট লিখুন (যেমন FF D8 বা 41 42)" else "খোঁজার টেক্সট লিখুন")
            return
        }
        viewModelScope.launch {
            val hit = withContext(Dispatchers.IO) {
                MtManagerEngine.searchBytesInFile(file, pattern, fromOffset)
            }
            if (hit != null) {
                val aligned = (hit / 16L) * 16L
                navigateHexOffset(file, aligned, (hit - aligned).toInt())
                showStatus("Offset 0x${hit.toString(16).uppercase()}-এ পাওয়া গেছে")
            } else {
                showStatus("আর কোনো ম্যাচ পাওয়া যায়নি")
            }
        }
    }

    fun compareSelectedTextFiles() {
        val st = _uiState.value
        val leftSelected = st.leftPane.items.filter { it.id in st.leftPane.selectedIds && !it.isDirectory }
        val rightSelected = st.rightPane.items.filter { it.id in st.rightPane.selectedIds && !it.isDirectory }
        val activeSelected = activePaneState().items.filter { it.id in activePaneState().selectedIds && !it.isDirectory }

        val pair: Pair<MtFileItem, MtFileItem>? = when {
            activeSelected.size == 2 -> activeSelected[0] to activeSelected[1]
            leftSelected.isNotEmpty() && rightSelected.isNotEmpty() -> leftSelected.first() to rightSelected.first()
            else -> null
        }
        if (pair == null) {
            showStatus("তুলনা করতে একই প্যানে ২টি ফাইল অথবা বাম+ডান প্যানে ১টি করে ফাইল সিলেক্ট করুন")
            return
        }
        viewModelScope.launch {
            val diffRes = withContext(Dispatchers.IO) {
                runCatching {
                    val leftTxt = if (pair.first.isArchiveEntry && pair.first.archiveFilePath != null) {
                        MtManagerEngine.readArchiveEntryText(File(pair.first.archiveFilePath!!), pair.first.archiveEntryPath).getOrThrow()
                    } else File(pair.first.fullPath).readText(Charsets.UTF_8)

                    val rightTxt = if (pair.second.isArchiveEntry && pair.second.archiveFilePath != null) {
                        MtManagerEngine.readArchiveEntryText(File(pair.second.archiveFilePath!!), pair.second.archiveEntryPath).getOrThrow()
                    } else File(pair.second.fullPath).readText(Charsets.UTF_8)

                    MtManagerEngine.computeTextDiff(leftTxt, rightTxt)
                }
            }
            diffRes.onSuccess { lines ->
                _uiState.update {
                    it.copy(
                        viewer = MtViewerState.TextDiff(
                            leftTitle = pair.first.name,
                            rightTitle = pair.second.name,
                            lines = lines
                        )
                    )
                }
            }.onFailure { err ->
                showStatus("Diff তুলনা ব্যর্থ: ${err.message}")
            }
        }
    }

    fun openApkInspector(apkFile: File) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { MtManagerEngine.inspectApkStatic(appContext, apkFile) }
            res.onSuccess { info ->
                _uiState.update { it.copy(viewer = MtViewerState.ApkInspector(info)) }
            }.onFailure { err ->
                showStatus("APK বিশ্লেষণ ব্যর্থ: ${err.message}")
            }
        }
    }

    fun openProperties(item: MtFileItem) {
        if (item.isArchiveEntry) {
            showStatus("${item.name} • ${MtManagerEngine.formatSize(item.size)}")
            return
        }
        viewModelScope.launch {
            val props = withContext(Dispatchers.IO) { MtManagerEngine.computeFileProperties(item) }
            _uiState.update { it.copy(viewer = MtViewerState.PropertiesModal(props)) }
        }
    }

    fun applyChmod(item: MtFileItem, octal: String) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                MtManagerEngine.applyPermissionsOctal(File(item.fullPath), octal)
            }
            showStatus(res.message)
            refreshAll()
            openProperties(item)
        }
    }

    fun addCurrentFolderBookmark() {
        val dir = (activePaneState().location as? MtPaneLocation.Directory)?.dir ?: return
        val updated = (_uiState.value.bookmarks + dir.absolutePath).distinct()
        saveBookmarks(updated)
        _uiState.update { it.copy(bookmarks = updated, statusBanner = "Bookmark যুক্ত হয়েছে: ${dir.name}") }
    }

    fun removeBookmark(path: String) {
        val updated = _uiState.value.bookmarks.filterNot { it == path }
        saveBookmarks(updated)
        _uiState.update { it.copy(bookmarks = updated) }
    }

    fun useActiveFolderAsWorkspace() {
        val dir = (activePaneState().location as? MtPaneLocation.Directory)?.dir ?: return
        viewModelScope.launch {
            settingsStore.setWorkFolderPath(dir.absolutePath, dir.name.ifBlank { dir.absolutePath })
            showStatus("Agent Workspace হিসেবে সেট হয়েছে: ${dir.name}")
        }
    }

    fun closeViewer() {
        _uiState.update { it.copy(viewer = null) }
    }

    private fun runBackgroundOp(block: suspend () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            try {
                block()
            } finally {
                _uiState.update { it.copy(busy = false) }
            }
        }
    }

    private fun updatePane(paneId: MtPaneId, transform: (MtPaneState) -> MtPaneState) {
        _uiState.update { st ->
            if (paneId == MtPaneId.LEFT) st.copy(leftPane = transform(st.leftPane))
            else st.copy(rightPane = transform(st.rightPane))
        }
    }
}
