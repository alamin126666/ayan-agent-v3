package com.ayan.agent.ui.screens

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ayan.agent.data.AgentShell
import com.ayan.agent.data.SettingsStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class EditorFile(
    val id: String,
    val name: String,
    val path: String,
    val parentPath: String = "",
    val isDirectory: Boolean = false,
    val depth: Int = 0,
    val uri: Uri? = null,
    val localPath: String? = null
)

data class SearchHit(val file: EditorFile, val lineNo: Int, val line: String)

enum class EditorSidebarTab { EXPLORER, SEARCH }

enum class EditorPage { CODE, SEARCH, TERMINAL }

private val LAZY_HEAVY_DIRS = hashSetOf(
    ".git", "node_modules", "vendor", ".gradle", "build", ".dart_tool",
    ".idea", "__pycache__", ".venv", "venv", ".next", "dist", "target", ".cxx", ".kotlin"
)

private const val MAX_TREE_ENTRIES = 6000
private const val MAX_EDITOR_FILE_CHARS = 300_000
private const val MAX_SEARCH_FILE_BYTES = 512_000L
private const val MAX_SEARCH_HITS = 250

private val EDITOR_ENTRY_COMPARATOR = compareBy<EditorFile>(
    { !it.isDirectory },
    { it.name.lowercase() }
)

class EditorViewModel(application: Application) : AndroidViewModel(application) {
    private val context get() = getApplication<Application>()
    private val store = SettingsStore(application)

    val entries = mutableStateListOf<EditorFile>()
    val files = mutableStateListOf<EditorFile>()
    val openTabs = mutableStateListOf<EditorFile>()
    val searchHits = mutableStateListOf<SearchHit>()
    val contextSearchHits = mutableStateListOf<ContextSearchHit>()

    val expandedFolders = mutableStateMapOf<String, Boolean>()
    val dirtyFileIds = mutableStateMapOf<String, Boolean>()
    private val unloadedLazyPaths = mutableSetOf<String>()
    private val textBuffers = mutableMapOf<String, String>()
    private val savedSnapshots = mutableMapOf<String, String>()
    private val undoStacks = mutableMapOf<String, ArrayDeque<String>>()
    private val redoStacks = mutableMapOf<String, ArrayDeque<String>>()
    private val lastUndoPushMs = mutableMapOf<String, Long>()

    var folderTitle by mutableStateOf("No folder")
    var currentFile by mutableStateOf<EditorFile?>(null)
    var codeValue by mutableStateOf(TextFieldValue(""))
    var status by mutableStateOf("ফোল্ডার লোড হচ্ছে…")
    var gitStatus by mutableStateOf("local")
    var treeLoading by mutableStateOf(false)
    var treeVersion by mutableStateOf(0)

    val themeModeFlow: Flow<String> = store.themeMode
    var wordWrap by mutableStateOf(false)
    var fontSizeSp by mutableFloatStateOf(13.5f)
    var smartIndent by mutableStateOf(true)
    val tabSize: Int = 4
    val encoding: String = "UTF-8"
    val eol: String = "LF"

    // VS Code IDE layout & panel states
    var activePage by mutableStateOf(EditorPage.CODE)
    var activeSidebarTab by mutableStateOf(EditorSidebarTab.EXPLORER)
    var showSidebar by mutableStateOf(true)
    var showTerminal by mutableStateOf(false)
    var showCommandPalette by mutableStateOf(false)
    var showFindBar by mutableStateOf(false)
    var replaceExpanded by mutableStateOf(true)

    // Unified Context Search & Replace state
    var findQuery by mutableStateOf("")
    var replaceQuery by mutableStateOf("")
    var matchCase by mutableStateOf(false)
    var wholeWord by mutableStateOf(false)
    var useRegex by mutableStateOf(false)
    var preserveCase by mutableStateOf(false)
    var includeGlob by mutableStateOf("")
    var excludeGlob by mutableStateOf("")
    var lastSearchError by mutableStateOf<String?>(null)
    var searchingWorkspace by mutableStateOf(false)
    var activeMatchIndex by mutableStateOf(-1)

    // Auto-scroll request token: (1-based lineNo to monotonic sequence id)
    private var scrollSeq = 0
    var scrollToLineRequest by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    val terminalLines = mutableStateListOf<String>()
    var terminalBusy by mutableStateOf(false)

    var activeRootPath: String? = null
        private set
    private var activeRootUri: Uri? = null

    val currentText: String get() = codeValue.text

    val isCurrentDirty: Boolean
        get() = currentFile?.let { isFileDirty(it.id) } == true

    val selectionLength: Int by derivedStateOf {
        val sel = codeValue.selection
        kotlin.math.abs(sel.end - sel.start)
    }

    val selectedText: String
        get() {
            val text = codeValue.text
            val s = codeValue.selection.min.coerceIn(0, text.length)
            val e = codeValue.selection.max.coerceIn(s, text.length)
            return if (e > s) text.substring(s, e) else ""
        }

    fun currentSearchOptions(
        query: String = findQuery,
        mCase: Boolean = matchCase,
        wWord: Boolean = wholeWord,
        regex: Boolean = useRegex,
        pCase: Boolean = preserveCase,
        inc: String = includeGlob,
        exc: String = excludeGlob
    ): SearchOptions = SearchOptions(
        query = query,
        matchCase = mCase,
        wholeWord = wWord,
        useRegex = regex,
        preserveCase = pCase,
        includeGlob = inc,
        excludeGlob = exc
    )

    val currentMatches: List<TextMatch> by derivedStateOf {
        val q = findQuery
        if (q.isEmpty() || currentFile == null) emptyList()
        else CodeSearchEngine.findMatchesInText(
            codeValue.text,
            SearchOptions(
                query = q,
                matchCase = matchCase,
                wholeWord = wholeWord,
                useRegex = useRegex,
                preserveCase = preserveCase
            )
        )
    }

    val activeMatchRange: IntRange? by derivedStateOf {
        val matches = currentMatches
        if (matches.isEmpty()) return@derivedStateOf null
        val selMin = codeValue.selection.min
        val selMax = codeValue.selection.max
        matches.firstOrNull { it.start == selMin && it.endExclusive == selMax }?.range
            ?: matches.getOrNull(activeMatchIndex)?.range
    }

    fun requestScrollToLine(lineNo: Int) {
        scrollSeq++
        scrollToLineRequest = lineNo.coerceAtLeast(1) to scrollSeq
    }

    fun isFileDirty(fileId: String): Boolean = dirtyFileIds[fileId] == true

    private fun updateDirtyFlag(fileId: String) {
        val buf = textBuffers[fileId]
        val saved = savedSnapshots[fileId]
        val dirty = buf != null && saved != null && buf != saved
        if (dirty) {
            dirtyFileIds[fileId] = true
        } else {
            dirtyFileIds.remove(fileId)
        }
    }

    val cursorLineCol: Pair<Int, Int> by derivedStateOf {
        val text = codeValue.text
        val pos = codeValue.selection.start.coerceIn(0, text.length)
        var line = 1
        var lastNl = -1
        for (i in 0 until pos) {
            if (text[i] == '\n') {
                line++
                lastNl = i
            }
        }
        line to (pos - lastNl)
    }

    val currentLineCount: Int by derivedStateOf {
        val text = codeValue.text
        var count = 1
        for (i in text.indices) {
            if (text[i] == '\n') count++
        }
        count
    }

    fun loadTree() {
        viewModelScope.launch {
            treeLoading = true
            try {
                val localPath = store.workFolderPath.first()
                val uriStr = store.workFolderUri.first()
                val savedFolderName = store.workFolderName.first()?.takeIf { it.isNotBlank() }
                val loadedEntries = mutableListOf<EditorFile>()
                val lazyPaths = mutableSetOf<String>()

                when {
                    !localPath.isNullOrBlank() -> {
                        val rootDir = File(localPath)
                        activeRootPath = rootDir.absolutePath
                        activeRootUri = null
                        folderTitle = savedFolderName ?: rootDir.name.ifBlank { rootDir.absolutePath }
                        withContext(Dispatchers.IO) {
                            if (rootDir.exists() && rootDir.isDirectory) {
                                walkLocalBreadthFirst(rootDir, loadedEntries, lazyPaths)
                            }
                        }
                    }
                    !uriStr.isNullOrBlank() -> {
                        val uri = Uri.parse(uriStr)
                        activeRootUri = uri
                        activeRootPath = null
                        val rootDoc = DocumentFile.fromTreeUri(context, uri)
                        folderTitle = savedFolderName ?: rootDoc?.name ?: SettingsStore.resolveFolderDisplayName(context, uriStr, null)
                        if (rootDoc != null) {
                            withContext(Dispatchers.IO) {
                                walkSafBreadthFirst(rootDoc, loadedEntries, lazyPaths)
                            }
                        }
                    }
                    else -> {
                        activeRootPath = null
                        activeRootUri = null
                        folderTitle = "No folder"
                        status = "আগে Chat থেকে একটি ফোল্ডার সিলেক্ট করুন"
                        entries.clear()
                        files.clear()
                        unloadedLazyPaths.clear()
                        treeVersion++
                        return@launch
                    }
                }

                val (onlyFiles, rootDirPaths, isGitRepo) = withContext(Dispatchers.Default) {
                    Triple(
                        loadedEntries.filter { !it.isDirectory },
                        loadedEntries.filter { it.isDirectory && it.depth == 0 }.map { it.path },
                        activeRootPath != null && File(activeRootPath!!, ".git").exists()
                    )
                }

                entries.clear()
                entries.addAll(loadedEntries)
                files.clear()
                files.addAll(onlyFiles)
                unloadedLazyPaths.clear()
                unloadedLazyPaths.addAll(lazyPaths)

                rootDirPaths.forEach { dirPath ->
                    if (!expandedFolders.containsKey(dirPath)) {
                        expandedFolders[dirPath] = false
                    }
                }
                gitStatus = if (isGitRepo) "git repo" else "workspace"
                status = "${files.size} files"
                treeVersion++
            } finally {
                treeLoading = false
            }
        }
    }

    /**
     * Walks local workspace breadth-first so depth 0 (all root folders + all root files)
     * and shallow directories are NEVER crowded out by deep dependency folders like `vendor/`.
     * Emits the result flattened in pre-order DFS with folders strictly above files A-Z.
     */
    private fun walkLocalBreadthFirst(
        rootDir: File,
        out: MutableList<EditorFile>,
        lazyOut: MutableSet<String>
    ) {
        val nodesByParent = linkedMapOf<String, List<EditorFile>>()
        val queue = ArrayDeque<Triple<File, String, Int>>()
        queue.add(Triple(rootDir, "", 0))
        var totalCollected = 0

        while (queue.isNotEmpty()) {
            val (dir, prefix, depth) = queue.removeFirst()
            // Always load root (depth == 0) completely; enforce cap for deeper folders
            if (depth > 0 && totalCollected >= MAX_TREE_ENTRIES) {
                lazyOut.add(prefix)
                continue
            }

            val rawChildren = dir.listFiles()?.toList().orEmpty()
            val mapped = rawChildren.mapNotNull { child ->
                val relPath = "$prefix${child.name}"
                when {
                    child.isDirectory -> EditorFile(
                        id = child.absolutePath,
                        name = child.name,
                        path = "$relPath/",
                        parentPath = prefix,
                        isDirectory = true,
                        depth = depth,
                        localPath = child.absolutePath
                    ) to child
                    child.isFile -> EditorFile(
                        id = child.absolutePath,
                        name = child.name,
                        path = relPath,
                        parentPath = prefix,
                        isDirectory = false,
                        depth = depth,
                        localPath = child.absolutePath
                    ) to child
                    else -> null
                }
            }.sortedWith { a, b -> EDITOR_ENTRY_COMPARATOR.compare(a.first, b.first) }

            nodesByParent[prefix] = mapped.map { it.first }
            totalCollected += mapped.size

            for ((entry, rawFile) in mapped) {
                if (!entry.isDirectory) continue
                if (entry.name in LAZY_HEAVY_DIRS || totalCollected >= MAX_TREE_ENTRIES) {
                    lazyOut.add(entry.path)
                } else {
                    queue.add(Triple(rawFile, entry.path, depth + 1))
                }
            }
        }

        flattenHierarchy("", nodesByParent, out)
    }

    private fun walkSafBreadthFirst(
        rootDoc: DocumentFile,
        out: MutableList<EditorFile>,
        lazyOut: MutableSet<String>
    ) {
        val nodesByParent = linkedMapOf<String, List<EditorFile>>()
        val queue = ArrayDeque<Triple<DocumentFile, String, Int>>()
        queue.add(Triple(rootDoc, "", 0))
        var totalCollected = 0

        while (queue.isNotEmpty()) {
            val (dir, prefix, depth) = queue.removeFirst()
            if (depth > 0 && totalCollected >= MAX_TREE_ENTRIES) {
                lazyOut.add(prefix)
                continue
            }

            val rawChildren = dir.listFiles().toList()
            val mapped = rawChildren.mapNotNull { child ->
                val name = child.name ?: return@mapNotNull null
                val relPath = "$prefix$name"
                when {
                    child.isDirectory -> EditorFile(
                        id = child.uri.toString(),
                        name = name,
                        path = "$relPath/",
                        parentPath = prefix,
                        isDirectory = true,
                        depth = depth,
                        uri = child.uri
                    ) to child
                    child.isFile -> EditorFile(
                        id = child.uri.toString(),
                        name = name,
                        path = relPath,
                        parentPath = prefix,
                        isDirectory = false,
                        depth = depth,
                        uri = child.uri
                    ) to child
                    else -> null
                }
            }.sortedWith { a, b -> EDITOR_ENTRY_COMPARATOR.compare(a.first, b.first) }

            nodesByParent[prefix] = mapped.map { it.first }
            totalCollected += mapped.size

            for ((entry, rawDoc) in mapped) {
                if (!entry.isDirectory) continue
                if (entry.name in LAZY_HEAVY_DIRS || totalCollected >= MAX_TREE_ENTRIES) {
                    lazyOut.add(entry.path)
                } else {
                    queue.add(Triple(rawDoc, entry.path, depth + 1))
                }
            }
        }

        flattenHierarchy("", nodesByParent, out)
    }

    private fun flattenHierarchy(
        parentPath: String,
        nodesByParent: Map<String, List<EditorFile>>,
        out: MutableList<EditorFile>
    ) {
        val children = nodesByParent[parentPath] ?: return
        for (child in children) {
            out.add(child)
            if (child.isDirectory) {
                flattenHierarchy(child.path, nodesByParent, out)
            }
        }
    }

    fun toggleFolder(folder: EditorFile) {
        if (!folder.isDirectory) return
        val nextExpanded = !(expandedFolders[folder.path] ?: false)
        expandedFolders[folder.path] = nextExpanded
        treeVersion++
        if (nextExpanded && folder.path in unloadedLazyPaths) {
            loadChildrenLazily(folder)
        }
    }

    private fun loadChildrenLazily(folder: EditorFile) {
        unloadedLazyPaths.remove(folder.path)
        viewModelScope.launch {
            val children = withContext(Dispatchers.IO) {
                when {
                    folder.localPath != null -> {
                        val dir = File(folder.localPath)
                        dir.listFiles()
                            ?.mapNotNull { child ->
                                val relPath = "${folder.path}${child.name}"
                                when {
                                    child.isDirectory -> EditorFile(
                                        id = child.absolutePath,
                                        name = child.name,
                                        path = "$relPath/",
                                        parentPath = folder.path,
                                        isDirectory = true,
                                        depth = folder.depth + 1,
                                        localPath = child.absolutePath
                                    )
                                    child.isFile -> EditorFile(
                                        id = child.absolutePath,
                                        name = child.name,
                                        path = relPath,
                                        parentPath = folder.path,
                                        isDirectory = false,
                                        depth = folder.depth + 1,
                                        localPath = child.absolutePath
                                    )
                                    else -> null
                                }
                            }
                            ?.sortedWith(EDITOR_ENTRY_COMPARATOR)
                            .orEmpty()
                    }
                    folder.uri != null -> {
                        val dir = DocumentFile.fromTreeUri(context, folder.uri) ?: return@withContext emptyList()
                        dir.listFiles()
                            .mapNotNull { child ->
                                val name = child.name ?: return@mapNotNull null
                                val relPath = "${folder.path}$name"
                                when {
                                    child.isDirectory -> EditorFile(
                                        id = child.uri.toString(),
                                        name = name,
                                        path = "$relPath/",
                                        parentPath = folder.path,
                                        isDirectory = true,
                                        depth = folder.depth + 1,
                                        uri = child.uri
                                    )
                                    child.isFile -> EditorFile(
                                        id = child.uri.toString(),
                                        name = name,
                                        path = relPath,
                                        parentPath = folder.path,
                                        isDirectory = false,
                                        depth = folder.depth + 1,
                                        uri = child.uri
                                    )
                                    else -> null
                                }
                            }
                            .sortedWith(EDITOR_ENTRY_COMPARATOR)
                    }
                    else -> emptyList()
                }
            }
            if (children.isEmpty()) return@launch
            val existingIds = entries.asSequence().map { it.id }.toHashSet()
            val toInsert = children.filter { it.id !in existingIds }
            if (toInsert.isEmpty()) return@launch
            toInsert.filter { it.isDirectory }.forEach { subDir ->
                unloadedLazyPaths.add(subDir.path)
            }
            val anchorIndex = entries.indexOfFirst { it.id == folder.id }
            if (anchorIndex >= 0) {
                entries.addAll(anchorIndex + 1, toInsert)
            } else {
                entries.addAll(toInsert)
            }
            files.clear()
            files.addAll(entries.filter { !it.isDirectory })
            status = "${files.size} files"
            treeVersion++
        }
    }

    fun visibleTreeEntries(query: String): List<EditorFile> {
        val q = query.trim()
        if (q.isNotEmpty()) {
            return entries
                .filter {
                    it.name.contains(q, ignoreCase = true) || it.path.contains(q, ignoreCase = true)
                }
                .sortedWith(
                    compareBy<EditorFile>(
                        { !it.isDirectory },
                        { it.name.lowercase() },
                        { it.path.lowercase() }
                    )
                )
        }
        return entries.filter { entry ->
            if (entry.depth == 0) return@filter true
            var p = entry.parentPath
            while (p.isNotEmpty()) {
                if (expandedFolders[p] != true) return@filter false
                val trimmed = p.removeSuffix("/")
                val slash = trimmed.lastIndexOf('/')
                p = if (slash >= 0) trimmed.substring(0, slash + 1) else ""
            }
            true
        }
    }

    fun openFile(file: EditorFile) {
        if (file.isDirectory) return
        viewModelScope.launch {
            val loadedPair = ensureFileLoaded(file)
            currentFile = file
            codeValue = TextFieldValue(text = loadedPair.first, selection = TextRange(0))
            if (openTabs.none { it.id == file.id }) openTabs.add(file)
            activeMatchIndex = -1
            status = if (loadedPair.second) "${file.path} (large file clipped to 300KB)" else file.path
        }
    }

    /**
     * Race-free open + jump to exact line/column/selection range after the buffer finishes loading.
     */
    fun openFileAtLine(file: EditorFile, lineNo: Int, colNo: Int = 1, matchLength: Int = 0) {
        if (file.isDirectory) return
        viewModelScope.launch {
            val loadedPair = ensureFileLoaded(file)
            val text = loadedPair.first
            currentFile = file
            if (openTabs.none { it.id == file.id }) openTabs.add(file)
            val targetLine = lineNo.coerceAtLeast(1)
            var curLine = 1
            var lineStart = 0
            while (curLine < targetLine && lineStart < text.length) {
                if (text[lineStart] == '\n') curLine++
                lineStart++
            }
            val start = (lineStart + (colNo - 1).coerceAtLeast(0)).coerceIn(0, text.length)
            val end = (start + matchLength.coerceAtLeast(0)).coerceIn(start, text.length)
            codeValue = TextFieldValue(text = text, selection = TextRange(start, end))
            activePage = EditorPage.CODE
            requestScrollToLine(curLine)
            status = "${file.name}:$curLine"
        }
    }

    /**
     * Race-free jump to a context search hit using exact document offsets when valid.
     */
    fun openFileAtMatch(hit: ContextSearchHit) {
        if (hit.file.isDirectory) return
        viewModelScope.launch {
            val loadedPair = ensureFileLoaded(hit.file)
            val text = loadedPair.first
            currentFile = hit.file
            if (openTabs.none { it.id == hit.file.id }) openTabs.add(hit.file)
            val validOffsets = hit.docStartOffset in 0..text.length &&
                hit.docEndOffset in hit.docStartOffset..text.length
            val sel = if (validOffsets) {
                TextRange(hit.docStartOffset, hit.docEndOffset)
            } else {
                var curLine = 1
                var lineStart = 0
                while (curLine < hit.lineNo && lineStart < text.length) {
                    if (text[lineStart] == '\n') curLine++
                    lineStart++
                }
                val start = (lineStart + (hit.colNo - 1).coerceAtLeast(0)).coerceIn(0, text.length)
                val end = (start + hit.matchLength.coerceAtLeast(0)).coerceIn(start, text.length)
                TextRange(start, end)
            }
            codeValue = TextFieldValue(text = text, selection = sel)
            activeMatchIndex = currentMatches.indexOfFirst { it.start == sel.start }
            activePage = EditorPage.CODE
            requestScrollToLine(hit.lineNo)
            status = "${hit.file.name}:${hit.lineNo}:${hit.colNo}"
        }
    }

    private suspend fun ensureFileLoaded(file: EditorFile): Pair<String, Boolean> {
        val existingBuf = textBuffers[file.id]
        return if (existingBuf != null) {
            existingBuf to false
        } else {
            val raw = readText(file)
            val truncated = raw.length > MAX_EDITOR_FILE_CHARS
            val text = if (truncated) raw.substring(0, MAX_EDITOR_FILE_CHARS) else raw
            textBuffers[file.id] = text
            savedSnapshots[file.id] = text
            updateDirtyFlag(file.id)
            text to truncated
        }
    }

    fun closeTab(file: EditorFile) {
        openTabs.removeAll { it.id == file.id }
        textBuffers.remove(file.id)
        savedSnapshots.remove(file.id)
        undoStacks.remove(file.id)
        redoStacks.remove(file.id)
        dirtyFileIds.remove(file.id)
        lastUndoPushMs.remove(file.id)
        if (currentFile?.id == file.id) {
            val next = openTabs.lastOrNull()
            if (next != null) openFile(next)
            else {
                currentFile = null
                codeValue = TextFieldValue("")
            }
        }
    }

    fun closeOtherTabs(keepFile: EditorFile) {
        val toClose = openTabs.filter { it.id != keepFile.id }
        toClose.forEach { file ->
            openTabs.removeAll { it.id == file.id }
            textBuffers.remove(file.id)
            savedSnapshots.remove(file.id)
            undoStacks.remove(file.id)
            redoStacks.remove(file.id)
            dirtyFileIds.remove(file.id)
            lastUndoPushMs.remove(file.id)
        }
        if (currentFile?.id != keepFile.id) openFile(keepFile)
        status = "Closed ${toClose.size} tabs"
    }

    fun closeAllTabs() {
        openTabs.clear()
        textBuffers.clear()
        savedSnapshots.clear()
        undoStacks.clear()
        redoStacks.clear()
        dirtyFileIds.clear()
        lastUndoPushMs.clear()
        currentFile = null
        codeValue = TextFieldValue("")
        status = "All tabs closed"
    }

    fun onCodeChange(newValue: TextFieldValue, forceUndoSnapshot: Boolean = false) {
        val file = currentFile ?: return
        val oldText = codeValue.text
        var effectiveValue = newValue
        if (smartIndent && !forceUndoSnapshot && newValue.text != oldText) {
            val smart = CodeSearchEngine.applySmartNewline(
                oldText = oldText,
                newText = newValue.text,
                newCursorPos = newValue.selection.start,
                indentUnit = "    "
            )
            if (smart != null) {
                effectiveValue = TextFieldValue(
                    text = smart.first,
                    selection = TextRange(smart.second)
                )
            }
        }
        val newText = effectiveValue.text
        if (newText != oldText) {
            val stack = undoStacks.getOrPut(file.id) { ArrayDeque() }
            val now = System.currentTimeMillis()
            val lastPush = lastUndoPushMs[file.id] ?: 0L
            val lengthDelta = kotlin.math.abs(newText.length - oldText.length)
            val shouldPush = forceUndoSnapshot ||
                stack.isEmpty() ||
                (now - lastPush) >= 550L ||
                lengthDelta >= 2 ||
                newText.count { it == '\n' } != oldText.count { it == '\n' }
            if (shouldPush && stack.lastOrNull() != oldText) {
                stack.addLast(oldText)
                if (stack.size > 80) stack.removeFirst()
                lastUndoPushMs[file.id] = now
            }
            redoStacks[file.id]?.clear()
            textBuffers[file.id] = newText
            updateDirtyFlag(file.id)
        }
        codeValue = effectiveValue
    }

    fun insertSnippet(snippet: String, cursorOffsetBack: Int = 0) {
        currentFile ?: return
        val text = codeValue.text
        val start = codeValue.selection.min.coerceIn(0, text.length)
        val end = codeValue.selection.max.coerceIn(start, text.length)
        val updated = text.substring(0, start) + snippet + text.substring(end)
        val newCursor = (start + snippet.length - cursorOffsetBack).coerceIn(0, updated.length)
        onCodeChange(TextFieldValue(updated, TextRange(newCursor)), forceUndoSnapshot = true)
    }

    // ---- Custom Copy / Cut / Paste / Select All / Editing Actions ----

    /** Returns selected text, or the entire current line (with newline) if nothing is selected. */
    fun getCopyOrLineText(): String {
        val text = codeValue.text
        if (text.isEmpty()) return ""
        val sel = codeValue.selection
        return if (!sel.collapsed) {
            val s = sel.min.coerceIn(0, text.length)
            val e = sel.max.coerceIn(s, text.length)
            status = "Copied ${e - s} chars"
            text.substring(s, e)
        } else {
            val bounds = CodeSearchEngine.currentLineBounds(text, sel.start)
            val lineEnd = if (bounds.isEmpty()) bounds.first else bounds.last + 1
            val line = text.substring(bounds.first, lineEnd)
            status = "Copied line"
            line + "\n"
        }
    }

    /** Cuts selected text (or current line when collapsed) and pushes an undo snapshot. */
    fun cutSelectionOrLine(): String {
        currentFile ?: return ""
        val text = codeValue.text
        if (text.isEmpty()) return ""
        val sel = codeValue.selection
        return if (!sel.collapsed) {
            val s = sel.min.coerceIn(0, text.length)
            val e = sel.max.coerceIn(s, text.length)
            val cut = text.substring(s, e)
            val updated = text.substring(0, s) + text.substring(e)
            onCodeChange(TextFieldValue(updated, TextRange(s)), forceUndoSnapshot = true)
            status = "Cut ${cut.length} chars"
            cut
        } else {
            val bounds = CodeSearchEngine.currentLineBounds(text, sel.start)
            val lineEnd = if (bounds.isEmpty()) bounds.first else bounds.last + 1
            val cut = text.substring(bounds.first, lineEnd) + "\n"
            val removeEnd = if (lineEnd < text.length && text[lineEnd] == '\n') lineEnd + 1 else lineEnd
            val removeStart = if (removeEnd == text.length && bounds.first > 0 && text[bounds.first - 1] == '\n') {
                bounds.first - 1
            } else bounds.first
            val updated = text.substring(0, removeStart) + text.substring(removeEnd)
            val newCursor = removeStart.coerceIn(0, updated.length)
            onCodeChange(TextFieldValue(updated, TextRange(newCursor)), forceUndoSnapshot = true)
            status = "Cut line"
            cut
        }
    }

    fun pasteText(clipText: String) {
        currentFile ?: return
        if (clipText.isEmpty()) {
            status = "Clipboard is empty"
            return
        }
        val text = codeValue.text
        val s = codeValue.selection.min.coerceIn(0, text.length)
        val e = codeValue.selection.max.coerceIn(s, text.length)
        val updated = text.substring(0, s) + clipText + text.substring(e)
        onCodeChange(TextFieldValue(updated, TextRange(s + clipText.length)), forceUndoSnapshot = true)
        status = "Pasted ${clipText.length} chars"
    }

    fun selectAll() {
        val len = codeValue.text.length
        codeValue = codeValue.copy(selection = TextRange(0, len))
        status = "Selected all ($len chars)"
    }

    fun duplicateSelectionOrLine() {
        currentFile ?: return
        val sel = codeValue.selection
        val (updated, newSel) = CodeSearchEngine.duplicateSelectionOrLine(codeValue.text, sel.min, sel.max)
        onCodeChange(TextFieldValue(updated, newSel), forceUndoSnapshot = true)
        status = if (sel.collapsed) "Duplicated line" else "Duplicated selection"
    }

    fun toggleLineComment() {
        val file = currentFile ?: return
        val sel = codeValue.selection
        val (updated, newSel) = CodeSearchEngine.toggleLineComment(codeValue.text, sel.min, sel.max, file.name)
        onCodeChange(TextFieldValue(updated, newSel), forceUndoSnapshot = true)
        status = "Toggled comment"
    }

    fun indentSelection(outdent: Boolean) {
        currentFile ?: return
        val sel = codeValue.selection
        val (updated, newSel) = CodeSearchEngine.indentOrOutdentSelection(
            text = codeValue.text,
            selStart = sel.min,
            selEnd = sel.max,
            outdent = outdent,
            indentUnit = "    "
        )
        onCodeChange(TextFieldValue(updated, newSel), forceUndoSnapshot = true)
        status = if (outdent) "Outdented" else "Indented"
    }

    fun prefillFindFromSelection(openReplace: Boolean = false) {
        val sel = selectedText
        if (sel.isNotEmpty() && !sel.contains('\n')) {
            findQuery = sel
            activeMatchIndex = -1
        }
        replaceExpanded = openReplace || replaceExpanded
        showFindBar = true
    }

    fun openWorkspaceSearchFromSelection() {
        val sel = selectedText
        if (sel.isNotEmpty() && !sel.contains('\n')) {
            findQuery = sel
        }
        activeSidebarTab = EditorSidebarTab.SEARCH
        activePage = EditorPage.SEARCH
        if (findQuery.isNotBlank()) {
            searchWorkspace()
        }
    }

    fun copyCurrentPath(): String {
        val path = currentFile?.localPath ?: currentFile?.path.orEmpty()
        if (path.isNotEmpty()) status = "Copied path"
        return path
    }

    fun goToLine(lineNumber: Int) {
        val text = codeValue.text
        val target = lineNumber.coerceAtLeast(1)
        var currentLine = 1
        var index = 0
        while (currentLine < target && index < text.length) {
            if (text[index] == '\n') currentLine++
            index++
        }
        codeValue = codeValue.copy(selection = TextRange(index))
        requestScrollToLine(currentLine)
        status = "Line $currentLine"
    }

    fun undo() {
        val file = currentFile ?: return
        val stack = undoStacks[file.id]
        val previous = stack?.removeLastOrNull() ?: run {
            status = "Undo করার মতো কিছু নেই"
            return
        }
        redoStacks.getOrPut(file.id) { ArrayDeque() }.addLast(codeValue.text)
        textBuffers[file.id] = previous
        updateDirtyFlag(file.id)
        codeValue = TextFieldValue(previous, TextRange(previous.length.coerceAtMost(codeValue.selection.start)))
        status = "Undo"
    }

    fun redo() {
        val file = currentFile ?: return
        val next = redoStacks[file.id]?.removeLastOrNull() ?: run {
            status = "Redo করার মতো কিছু নেই"
            return
        }
        undoStacks.getOrPut(file.id) { ArrayDeque() }.addLast(codeValue.text)
        textBuffers[file.id] = next
        updateDirtyFlag(file.id)
        codeValue = TextFieldValue(next, TextRange(next.length.coerceAtMost(codeValue.selection.start)))
        status = "Redo"
    }

    fun saveCurrent() {
        val file = currentFile ?: return
        val textToSave = codeValue.text
        viewModelScope.launch {
            writeText(file, textToSave)
            textBuffers[file.id] = textToSave
            savedSnapshots[file.id] = textToSave
            updateDirtyFlag(file.id)
            status = "${file.name} Saved"
        }
    }

    fun saveAll() {
        viewModelScope.launch {
            var count = 0
            for (tab in openTabs) {
                if (isFileDirty(tab.id)) {
                    val txt = textBuffers[tab.id] ?: continue
                    writeText(tab, txt)
                    savedSnapshots[tab.id] = txt
                    updateDirtyFlag(tab.id)
                    count++
                }
            }
            status = if (count > 0) "$count files saved" else "All saved"
        }
    }

    fun formatCurrent() {
        if (currentFile == null) return
        val formatted = codeValue.text.lines().joinToString("\n") { it.trimEnd() }
        onCodeChange(TextFieldValue(formatted, codeValue.selection), forceUndoSnapshot = true)
        status = "Formatted"
    }

    fun adjustFontSize(delta: Float) {
        fontSizeSp = (fontSizeSp + delta).coerceIn(10f, 24f)
    }

    fun cycleThemeMode() {
        viewModelScope.launch {
            val next = when (store.themeMode.first()) {
                "system" -> "light"
                "light" -> "dark"
                else -> "system"
            }
            store.setThemeMode(next)
            status = when (next) {
                "light" -> "Theme: Light"
                "dark" -> "Theme: Dark"
                else -> "Theme: System (Phone)"
            }
        }
    }

    fun createNewEntry(name: String, isDir: Boolean, parentEntry: EditorFile? = null) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            var errorMsg: String? = null
            val created: EditorFile? = withContext(Dispatchers.IO) {
                if (activeRootPath != null) {
                    val parentDir = parentEntry?.localPath?.let { File(it) } ?: File(activeRootPath!!)
                    if (isDir) {
                        val outcome = com.ayan.agent.data.FileSearchAndCreationHelper.createFolderSafe(parentDir, clean)
                        if (!outcome.success || outcome.folder == null) {
                            errorMsg = outcome.errorMessage.ifBlank { "ফোল্ডার তৈরি হয়নি" }
                            null
                        } else {
                            val target = outcome.folder
                            val rel = target.relativeTo(File(activeRootPath!!)).path
                            EditorFile(
                                id = target.absolutePath,
                                name = target.name,
                                path = "$rel/",
                                parentPath = parentEntry?.path ?: "",
                                isDirectory = true,
                                depth = parentEntry?.let { it.depth + 1 } ?: 0,
                                localPath = target.absolutePath
                            )
                        }
                    } else {
                        val target = File(parentDir, clean)
                        val ok = runCatching {
                            target.parentFile?.mkdirs()
                            target.createNewFile() || target.exists()
                        }.getOrDefault(false)
                        if (ok) {
                            val rel = target.relativeTo(File(activeRootPath!!)).path
                            EditorFile(
                                id = target.absolutePath,
                                name = target.name,
                                path = rel,
                                parentPath = parentEntry?.path ?: "",
                                isDirectory = false,
                                depth = parentEntry?.let { it.depth + 1 } ?: 0,
                                localPath = target.absolutePath
                            )
                        } else {
                            errorMsg = "ফাইল তৈরি হয়নি (অনুমতি বা নাম যাচাই করুন)"
                            null
                        }
                    }
                } else if (activeRootUri != null) {
                    val parentDoc = parentEntry?.uri?.let { DocumentFile.fromTreeUri(context, it) }
                        ?: DocumentFile.fromTreeUri(context, activeRootUri!!)
                    val doc = if (isDir) parentDoc?.createDirectory(clean)
                    else parentDoc?.createFile("text/plain", clean)
                    if (doc == null) {
                        errorMsg = "SAF স্টোরেজে তৈরি করা যায়নি"
                    }
                    doc?.let {
                        EditorFile(
                            id = it.uri.toString(),
                            name = it.name ?: clean,
                            path = if (isDir) "$clean/" else clean,
                            parentPath = parentEntry?.path ?: "",
                            isDirectory = isDir,
                            depth = parentEntry?.let { p -> p.depth + 1 } ?: 0,
                            uri = it.uri
                        )
                    }
                } else null
            }
            if (parentEntry != null) expandedFolders[parentEntry.path] = true
            loadTree()
            if (created != null) {
                status = "${created.name} তৈরি হয়েছে"
                if (!isDir) openFile(created)
            } else {
                status = errorMsg ?: "তৈরি করা যায়নি"
            }
        }
    }

    fun duplicateFile(entry: EditorFile) {
        if (entry.isDirectory) return
        viewModelScope.launch {
            val base = entry.name.substringBeforeLast('.', entry.name)
            val ext = entry.name.substringAfterLast('.', "")
            val copyName = if (ext.isNotEmpty() && entry.name.contains('.')) "${base}_copy.$ext" else "${entry.name}_copy"
            val content = readText(entry)
            val ok = withContext(Dispatchers.IO) {
                when {
                    entry.localPath != null -> {
                        val src = File(entry.localPath)
                        val dst = File(src.parentFile, copyName)
                        dst.writeText(content)
                        true
                    }
                    else -> false
                }
            }
            if (ok) {
                loadTree()
                status = "$copyName তৈরি হয়েছে"
            } else {
                status = "Duplicate শুধু local folder-এ সাপোর্ট করে"
            }
        }
    }

    fun renameEntry(entry: EditorFile, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty() || clean == entry.name) return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                when {
                    entry.localPath != null -> {
                        val src = File(entry.localPath)
                        val dst = File(src.parentFile, clean)
                        src.renameTo(dst)
                    }
                    entry.uri != null -> {
                        DocumentFile.fromSingleUri(context, entry.uri)?.renameTo(clean) == true
                    }
                    else -> false
                }
            }
            if (ok) {
                closeTab(entry)
                loadTree()
                status = "$clean নামে আপডেট হয়েছে"
            } else {
                status = "Rename ব্যর্থ হয়েছে"
            }
        }
    }

    fun deleteEntry(entry: EditorFile) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                when {
                    entry.localPath != null -> {
                        val target = File(entry.localPath)
                        if (target.isDirectory) target.deleteRecursively() else target.delete()
                    }
                    entry.uri != null -> {
                        DocumentFile.fromSingleUri(context, entry.uri)?.delete() == true
                    }
                    else -> false
                }
            }
            if (ok) {
                closeTab(entry)
                loadTree()
                status = "${entry.name} ডিলিট হয়েছে"
            } else {
                status = "Delete ব্যর্থ হয়েছে"
            }
        }
    }

    fun findMatchesInCurrent(
        query: String = findQuery,
        matchCase: Boolean = this.matchCase,
        useRegex: Boolean = this.useRegex,
        wholeWord: Boolean = this.wholeWord
    ): List<IntRange> {
        if (query.isEmpty() || currentFile == null) return emptyList()
        val opts = SearchOptions(query = query, matchCase = matchCase, wholeWord = wholeWord, useRegex = useRegex)
        val regexCheck = CodeSearchEngine.buildRegex(opts)
        if (regexCheck.isFailure) {
            lastSearchError = regexCheck.exceptionOrNull()?.message ?: "Invalid regex"
            return emptyList()
        }
        lastSearchError = null
        return CodeSearchEngine.findMatchesInText(codeValue.text, opts, maxMatches = 1000).map { it.range }
    }

    fun stepMatchInCurrent(
        query: String = findQuery,
        matchCase: Boolean = this.matchCase,
        useRegex: Boolean = this.useRegex,
        forward: Boolean,
        wholeWord: Boolean = this.wholeWord
    ): Pair<Int, Int> {
        val opts = SearchOptions(query = query, matchCase = matchCase, wholeWord = wholeWord, useRegex = useRegex)
        val check = CodeSearchEngine.buildRegex(opts)
        if (check.isFailure) {
            lastSearchError = check.exceptionOrNull()?.message ?: "Invalid regex"
            status = "Invalid regex"
            return 0 to 0
        }
        lastSearchError = null
        val matches = CodeSearchEngine.findMatchesInText(codeValue.text, opts, maxMatches = 1000)
        if (matches.isEmpty()) {
            activeMatchIndex = -1
            status = "No match in ${currentFile?.name ?: "file"}"
            return 0 to 0
        }
        val curPos = codeValue.selection.min
        val chosenIdx = if (forward) {
            val next = matches.indexOfFirst { it.start > curPos }
            if (next >= 0) next else 0
        } else {
            val prev = matches.indexOfLast { it.start < curPos }
            if (prev >= 0) prev else matches.lastIndex
        }
        val chosen = matches[chosenIdx]
        activeMatchIndex = chosenIdx
        codeValue = codeValue.copy(selection = TextRange(chosen.start, chosen.endExclusive))
        requestScrollToLine(chosen.lineNo)
        status = "Match ${chosenIdx + 1}/${matches.size} (Ln ${chosen.lineNo})"
        return (chosenIdx + 1) to matches.size
    }

    fun replaceNextInCurrent(
        find: String = findQuery,
        replace: String = replaceQuery,
        matchCase: Boolean = this.matchCase,
        useRegex: Boolean = this.useRegex,
        wholeWord: Boolean = this.wholeWord,
        preserveCase: Boolean = this.preserveCase
    ): Boolean {
        if (find.isEmpty() || currentFile == null) return false
        val opts = SearchOptions(
            query = find,
            matchCase = matchCase,
            wholeWord = wholeWord,
            useRegex = useRegex,
            preserveCase = preserveCase
        )
        val check = CodeSearchEngine.buildRegex(opts)
        if (check.isFailure) {
            lastSearchError = check.exceptionOrNull()?.message ?: "Invalid regex"
            status = "Invalid regex"
            return false
        }
        lastSearchError = null
        val matches = CodeSearchEngine.findMatchesInText(codeValue.text, opts, maxMatches = 1000)
        if (matches.isEmpty()) {
            status = "No match to replace"
            return false
        }
        val curStart = codeValue.selection.min
        val curEnd = codeValue.selection.max
        val exactSelected = matches.firstOrNull { it.start == curStart && it.endExclusive == curEnd }
        val target = exactSelected ?: matches.firstOrNull { it.start >= curStart } ?: matches.first()
        val (updated, insertedRange) = CodeSearchEngine.replaceSingle(
            text = codeValue.text,
            targetStart = target.start,
            targetEndExclusive = target.endExclusive,
            replacement = replace,
            options = opts
        )
        onCodeChange(TextFieldValue(updated, TextRange(insertedRange.end)), forceUndoSnapshot = true)
        requestScrollToLine(target.lineNo)
        status = "Replaced 1 occurrence"
        return true
    }

    fun searchWorkspace() {
        searchText(
            query = findQuery,
            matchCase = matchCase,
            useRegex = useRegex,
            wholeWord = wholeWord,
            includeGlob = includeGlob,
            excludeGlob = excludeGlob
        )
    }

    fun searchText(
        query: String,
        matchCase: Boolean,
        useRegex: Boolean,
        wholeWord: Boolean = this.wholeWord,
        includeGlob: String = this.includeGlob,
        excludeGlob: String = this.excludeGlob
    ) {
        if (query.isEmpty()) {
            searchHits.clear()
            contextSearchHits.clear()
            lastSearchError = null
            return
        }
        val opts = SearchOptions(
            query = query,
            matchCase = matchCase,
            wholeWord = wholeWord,
            useRegex = useRegex,
            preserveCase = preserveCase,
            includeGlob = includeGlob,
            excludeGlob = excludeGlob
        )
        val regexCheck = CodeSearchEngine.buildRegex(opts)
        if (regexCheck.isFailure) {
            lastSearchError = regexCheck.exceptionOrNull()?.message ?: "Invalid regex"
            status = "Invalid regex"
            return
        }
        lastSearchError = null
        searchingWorkspace = true
        val filesSnapshot = files.toList()
        val bufferSnapshot = textBuffers.toMap()
        viewModelScope.launch {
            try {
                val hits = withContext(Dispatchers.Default) {
                    val collected = mutableListOf<ContextSearchHit>()
                    for (file in filesSnapshot) {
                        if (collected.size >= MAX_SEARCH_HITS) break
                        if (!CodeSearchEngine.matchesGlobFilter(file.path, includeGlob, excludeGlob)) continue
                        if (file.localPath != null && File(file.localPath).length() > MAX_SEARCH_FILE_BYTES) continue
                        val text = bufferSnapshot[file.id] ?: readText(file)
                        if (text.isEmpty() || text.indexOf('\u0000') >= 0) continue
                        val remaining = MAX_SEARCH_HITS - collected.size
                        collected.addAll(
                            CodeSearchEngine.searchFileWithContext(file, text, opts, remaining)
                        )
                    }
                    collected
                }
                contextSearchHits.clear()
                contextSearchHits.addAll(hits)
                searchHits.clear()
                searchHits.addAll(hits.map { SearchHit(it.file, it.lineNo, it.line) })
                val fileCount = hits.map { it.file.id }.toSet().size
                status = "${hits.size} matches in $fileCount files"
            } finally {
                searchingWorkspace = false
            }
        }
    }

    fun clearWorkspaceSearch() {
        contextSearchHits.clear()
        searchHits.clear()
        lastSearchError = null
    }

    fun replaceSingleHit(hit: ContextSearchHit, replacement: String = replaceQuery) {
        val opts = currentSearchOptions()
        val regexCheck = CodeSearchEngine.buildRegex(opts)
        if (regexCheck.isFailure) {
            lastSearchError = regexCheck.exceptionOrNull()?.message ?: "Invalid regex"
            status = "Invalid regex"
            return
        }
        lastSearchError = null
        viewModelScope.launch {
            val file = hit.file
            val oldText = textBuffers[file.id] ?: readText(file)
            if (oldText.isEmpty()) return@launch
            if (hit.docStartOffset !in 0..oldText.length || hit.docEndOffset !in hit.docStartOffset..oldText.length) {
                searchWorkspace()
                return@launch
            }
            val (updated, newRange) = CodeSearchEngine.replaceSingle(
                text = oldText,
                targetStart = hit.docStartOffset,
                targetEndExclusive = hit.docEndOffset,
                replacement = replacement,
                options = opts
            )
            if (updated != oldText) {
                writeText(file, updated)
                undoStacks.getOrPut(file.id) { ArrayDeque() }.addLast(oldText)
                textBuffers[file.id] = updated
                savedSnapshots[file.id] = updated
                updateDirtyFlag(file.id)
                if (currentFile?.id == file.id) {
                    codeValue = TextFieldValue(updated, newRange)
                    requestScrollToLine(hit.lineNo)
                }
                status = "Replaced 1 in ${file.name}:${hit.lineNo}"
            }
            searchWorkspace()
        }
    }

    fun replaceInCurrent(
        find: String = findQuery,
        replace: String = replaceQuery,
        matchCase: Boolean = this.matchCase,
        useRegex: Boolean = this.useRegex,
        wholeWord: Boolean = this.wholeWord,
        preserveCase: Boolean = this.preserveCase
    ) {
        if (find.isEmpty() || currentFile == null) return
        val opts = SearchOptions(
            query = find,
            matchCase = matchCase,
            wholeWord = wholeWord,
            useRegex = useRegex,
            preserveCase = preserveCase
        )
        val regexCheck = CodeSearchEngine.buildRegex(opts)
        if (regexCheck.isFailure) {
            lastSearchError = regexCheck.exceptionOrNull()?.message ?: "Invalid regex"
            status = "Invalid regex"
            return
        }
        lastSearchError = null
        val (updated, count) = CodeSearchEngine.replaceAllInText(codeValue.text, replace, opts)
        if (count > 0 && updated != codeValue.text) {
            onCodeChange(
                TextFieldValue(updated, TextRange(codeValue.selection.start.coerceIn(0, updated.length))),
                forceUndoSnapshot = true
            )
            status = "Replaced $count in ${currentFile?.name}"
        } else {
            status = "No match to replace"
        }
    }

    fun replaceAll(
        find: String = findQuery,
        replace: String = replaceQuery,
        matchCase: Boolean = this.matchCase,
        useRegex: Boolean = this.useRegex,
        wholeWord: Boolean = this.wholeWord,
        preserveCase: Boolean = this.preserveCase,
        includeGlob: String = this.includeGlob,
        excludeGlob: String = this.excludeGlob
    ) {
        if (find.isEmpty()) return
        val opts = SearchOptions(
            query = find,
            matchCase = matchCase,
            wholeWord = wholeWord,
            useRegex = useRegex,
            preserveCase = preserveCase,
            includeGlob = includeGlob,
            excludeGlob = excludeGlob
        )
        val regexCheck = CodeSearchEngine.buildRegex(opts)
        if (regexCheck.isFailure) {
            lastSearchError = regexCheck.exceptionOrNull()?.message ?: "Invalid regex"
            status = "Invalid regex"
            return
        }
        lastSearchError = null
        val filesSnapshot = files.toList()
        val bufferSnapshot = textBuffers.toMap()
        searchingWorkspace = true
        viewModelScope.launch {
            try {
                val (changedList, totalReplacements) = withContext(Dispatchers.Default) {
                    val results = mutableListOf<Pair<EditorFile, Pair<String, String>>>()
                    var totalCount = 0
                    for (file in filesSnapshot) {
                        if (!CodeSearchEngine.matchesGlobFilter(file.path, includeGlob, excludeGlob)) continue
                        if (file.localPath != null && File(file.localPath).length() > MAX_SEARCH_FILE_BYTES) continue
                        val text = bufferSnapshot[file.id] ?: readText(file)
                        if (text.isEmpty() || text.indexOf('\u0000') >= 0) continue
                        val (updated, count) = CodeSearchEngine.replaceAllInText(text, replace, opts)
                        if (count > 0 && updated != text) {
                            writeText(file, updated)
                            results.add(file to (text to updated))
                            totalCount += count
                        }
                    }
                    results to totalCount
                }
                for ((file, pair) in changedList) {
                    val (oldText, newText) = pair
                    undoStacks.getOrPut(file.id) { ArrayDeque() }.addLast(oldText)
                    textBuffers[file.id] = newText
                    savedSnapshots[file.id] = newText
                    updateDirtyFlag(file.id)
                    if (currentFile?.id == file.id) {
                        val safeCursor = codeValue.selection.start.coerceIn(0, newText.length)
                        codeValue = TextFieldValue(newText, TextRange(safeCursor))
                    }
                }
                status = if (totalReplacements > 0) {
                    "Replaced $totalReplacements across ${changedList.size} files"
                } else {
                    "No matches replaced"
                }
                if (contextSearchHits.isNotEmpty() || activeSidebarTab == EditorSidebarTab.SEARCH) {
                    searchWorkspace()
                }
            } finally {
                searchingWorkspace = false
            }
        }
    }

    fun runShellCommand(command: String) {
        val clean = command.trim()
        if (clean.isEmpty() || terminalBusy) return
        terminalBusy = true
        terminalLines.add("$ $clean")
        val projDir = activeRootPath?.let { File(it) }?.takeIf { it.exists() && it.isDirectory }
        viewModelScope.launch {
            val bufferLock = Any()
            val pendingLines = ArrayList<String>(32)
            fun flushBufferedLines() {
                val batch: List<String> = synchronized(bufferLock) {
                    if (pendingLines.isEmpty()) emptyList()
                    else {
                        val copy = pendingLines.toList()
                        pendingLines.clear()
                        copy
                    }
                }
                if (batch.isNotEmpty()) {
                    terminalLines.addAll(batch)
                    val overflow = terminalLines.size - 250
                    if (overflow > 0) {
                        repeat(overflow) {
                            if (terminalLines.isNotEmpty()) terminalLines.removeAt(0)
                        }
                    }
                }
            }
            val flusher = launch {
                while (isActive) {
                    delay(120L)
                    flushBufferedLines()
                }
            }
            try {
                val code = AgentShell.run(context, clean, projectDir = projDir) { line ->
                    synchronized(bufferLock) {
                        pendingLines.add(line)
                    }
                }
                flusher.cancel()
                flushBufferedLines()
                terminalLines.add("[exit $code]")
                if (terminalLines.size > 250) terminalLines.removeAt(0)
            } finally {
                flusher.cancel()
                flushBufferedLines()
                terminalBusy = false
            }
        }
    }

    fun suggestedRunCommand(): String? {
        val file = currentFile ?: return null
        val path = file.path
        return when (file.name.substringAfterLast('.', "").lowercase()) {
            "py" -> "python3 \"$path\""
            "js", "mjs" -> "node \"$path\""
            "sh" -> "bash \"$path\""
            "php" -> "php \"$path\""
            "kt" -> "kotlinc \"$path\""
            "java" -> "javac \"$path\""
            else -> null
        }
    }

    fun clearTerminal() = terminalLines.clear()

    private suspend fun readText(file: EditorFile): String = withContext(Dispatchers.IO) {
        runCatching {
            when {
                file.localPath != null -> File(file.localPath).readText()
                file.uri != null -> context.contentResolver.openInputStream(file.uri)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                else -> ""
            }
        }.getOrDefault("")
    }

    private suspend fun writeText(file: EditorFile, text: String) = withContext(Dispatchers.IO) {
        runCatching {
            when {
                file.localPath != null -> File(file.localPath).writeText(text)
                file.uri != null -> context.contentResolver.openOutputStream(file.uri, "wt")
                    ?.bufferedWriter()?.use { it.write(text) }
            }
        }
    }
}
