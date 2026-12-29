package com.ayan.agent.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ControlPointDuplicate
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ayan.agent.R
import com.ayan.agent.ui.theme.JetBrainsMonoFontFamily
import com.ayan.agent.ui.theme.LocalAppDarkTheme
import com.ayan.agent.ui.theme.SuccessGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CODING_SNIPPETS = listOf(
    "TAB" to ("    " to 0),
    "{}" to ("{}" to 1),
    "()" to ("()" to 1),
    "[]" to ("[]" to 1),
    "<>" to ("<>" to 1),
    "=" to ("=" to 0),
    ":" to (":" to 0),
    ";" to (";" to 0),
    "\"" to ("\"\"" to 1),
    "'" to ("''" to 1),
    " => " to (" => " to 0),
    " -> " to (" -> " to 0),
    "_" to ("_" to 0),
    "/" to ("/" to 0)
)

@Composable
fun MiniChipButton(
    label: String,
    active: Boolean,
    palette: CodePalette,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (active) palette.statusBarBg.copy(alpha = 0.25f) else palette.sidebarBg,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .border(
                width = 1.dp,
                color = if (active) palette.statusBarBg else palette.divider,
                shape = RoundedCornerShape(6.dp)
            )
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (active) palette.statusBarBg else palette.text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun writeClipboard(context: Context, label: String, text: String) {
    if (text.isEmpty()) return
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun readClipboard(context: Context): String {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
    val clip = cm.primaryClip ?: return ""
    if (clip.itemCount <= 0) return ""
    return clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
}

/**
 * Mobile-first 3-Page VS Code Studio screen designed for all phone sizes & low-DPI screens:
 * - Bottom Navigation Bar: Code | Search | Terminal (each page gets full screen!)
 * - File Tree Explorer inside a sleek slide-out ModalNavigationDrawer (3-line Menu icon)
 * - Custom native-style floating selection toolbar (Copy, Cut, Paste, Select All, Find, Replace,
 *   Global Search, Comment, Duplicate, Indent/Outdent, Undo/Redo) shown directly on long-press / select!
 */
@Composable
fun CodeEditorScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {}
) {
    val vm: EditorViewModel = viewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalAppDarkTheme.current
    val themeMode by vm.themeModeFlow.collectAsState(initial = "system")
    val colorScheme = MaterialTheme.colorScheme
    val palette = remember(colorScheme, isDark) { codePaletteFromTheme(colorScheme, isDark) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val selectionMenuState = remember { CodeSelectionMenuState() }
    val customTextToolbar = remember(selectionMenuState) { CodeCustomTextToolbar(selectionMenuState) }

    var nameQuery by remember { mutableStateOf("") }
    var createIsDir by remember { mutableStateOf<Boolean?>(null) }
    var createParent by remember { mutableStateOf<EditorFile?>(null) }
    var createInput by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<EditorFile?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<EditorFile?>(null) }
    var showGoToLine by remember { mutableStateOf(false) }
    var goToLineInput by remember { mutableStateOf("") }
    var showReplaceAllConfirm by remember { mutableStateOf(false) }

    var minAnimationDone by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.loadTree()
    }
    LaunchedEffect(Unit) {
        delay(650L)
        minAnimationDone = true
    }

    // Hide floating selection bar when leaving Code page or opening drawer
    LaunchedEffect(vm.activePage, drawerState.isOpen) {
        if (vm.activePage != EditorPage.CODE || drawerState.isOpen) {
            selectionMenuState.hide()
        }
    }

    // Smart back handling: Drawer -> Code Page -> Exit Editor
    BackHandler(enabled = drawerState.isOpen || vm.activePage != EditorPage.CODE || selectionMenuState.visible) {
        when {
            selectionMenuState.visible -> selectionMenuState.hide()
            drawerState.isOpen -> scope.launch { drawerState.close() }
            vm.activePage != EditorPage.CODE -> vm.activePage = EditorPage.CODE
        }
    }

    val doCopy: () -> Unit = {
        writeClipboard(context, "Ayan Code", vm.getCopyOrLineText())
    }
    val doCut: () -> Unit = {
        writeClipboard(context, "Ayan Code", vm.cutSelectionOrLine())
    }
    val doPaste: () -> Unit = {
        vm.pasteText(readClipboard(context))
    }

    val dirtyCount = vm.dirtyFileIds.size
    val showEntryLoading = !minAnimationDone || (vm.treeLoading && vm.entries.isEmpty())

    Crossfade(
        targetState = showEntryLoading,
        animationSpec = tween(durationMillis = 220),
        label = "editorEntryCrossfade",
        modifier = modifier
            .fillMaxSize()
            .background(palette.editorBg)
    ) { loading ->
        if (loading) {
            EditorLoadingAnimationScreen(
                palette = palette,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            )
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = vm.activePage == EditorPage.CODE,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
                        drawerContainerColor = palette.sidebarBg,
                        drawerContentColor = palette.text,
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(304.dp)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .testTag("editor_file_drawer")
                    ) {
                        LeftFileTreePanel(
                            vm = vm,
                            palette = palette,
                            width = 304.dp,
                            nameQuery = nameQuery,
                            onNameQueryChange = { nameQuery = it },
                            onNewFile = { parent ->
                                createParent = parent
                                createIsDir = false
                            },
                            onNewFolder = { parent ->
                                createParent = parent
                                createIsDir = true
                            },
                            onRename = { entry ->
                                renameTarget = entry
                                renameInput = entry.name
                            },
                            onDelete = { entry -> deleteTarget = entry },
                            onFileOpened = {
                                vm.activePage = EditorPage.CODE
                                scope.launch { drawerState.close() }
                            },
                            onCloseDrawer = {
                                scope.launch { drawerState.close() }
                            }
                        )
                    }
                }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.editorBg)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    EditorTopActionBar(
                        vm = vm,
                        palette = palette,
                        themeMode = themeMode,
                        onBack = onBack,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onToggleFind = {
                            if (vm.activePage != EditorPage.CODE) {
                                vm.activePage = EditorPage.CODE
                                vm.prefillFindFromSelection(openReplace = false)
                            } else if (vm.showFindBar) {
                                vm.showFindBar = false
                            } else {
                                vm.prefillFindFromSelection(openReplace = false)
                            }
                        },
                        onOpenPalette = { vm.showCommandPalette = true },
                        onGoToLine = {
                            goToLineInput = vm.cursorLineCol.first.toString()
                            showGoToLine = true
                        }
                    )
                    HorizontalDivider(color = palette.divider)

                    // 2 Full-Screen Pages switched via Bottom Navigation Bar: Code | Search
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Crossfade(
                            targetState = if (vm.activePage == EditorPage.SEARCH) EditorPage.SEARCH else EditorPage.CODE,
                            animationSpec = tween(160),
                            label = "editorPageCrossfade",
                            modifier = Modifier.fillMaxSize()
                        ) { page ->
                            when (page) {
                                EditorPage.CODE -> {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        EditorFindReplacePanel(
                                            visible = vm.showFindBar,
                                            vm = vm,
                                            palette = palette,
                                            onRequestReplaceAllConfirm = { showReplaceAllConfirm = true },
                                            onOpenFullSearch = {
                                                vm.showFindBar = false
                                                vm.activePage = EditorPage.SEARCH
                                                if (vm.findQuery.isNotBlank()) vm.searchWorkspace()
                                            },
                                            onClose = { vm.showFindBar = false }
                                        )

                                        EditorTabsBar(vm = vm, palette = palette)

                                        val activeFile = vm.currentFile
                                        if (activeFile != null) {
                                            EditorBreadcrumbBar(
                                                vm = vm,
                                                activeFile = activeFile,
                                                palette = palette,
                                                onClickLineCol = {
                                                    goToLineInput = vm.cursorLineCol.first.toString()
                                                    showGoToLine = true
                                                }
                                            )
                                            HorizontalDivider(color = palette.divider)

                                            // Wrap code canvas with our custom TextToolbar for native-style long-press menu!
                                            CompositionLocalProvider(LocalTextToolbar provides customTextToolbar) {
                                                EditorCodeCanvas(
                                                    vm = vm,
                                                    activeFile = activeFile,
                                                    palette = palette,
                                                    highlightSearch = vm.showFindBar || vm.contextSearchHits.isNotEmpty(),
                                                    modifier = Modifier.weight(1f).fillMaxWidth()
                                                )
                                            }

                                            HorizontalDivider(color = palette.divider)
                                            EditorCodingKeysBar(vm = vm, palette = palette)
                                        } else {
                                            EditorEmptyWelcomeState(
                                                palette = palette,
                                                onOpenFilesDrawer = { scope.launch { drawerState.open() } },
                                                onOpenSearchPage = { vm.activePage = EditorPage.SEARCH },
                                                modifier = Modifier.weight(1f).fillMaxWidth()
                                            )
                                        }
                                    }
                                }

                                EditorPage.SEARCH, EditorPage.TERMINAL -> {
                                    SearchReplaceFullPage(
                                        vm = vm,
                                        palette = palette,
                                        onRequestReplaceAllConfirm = { showReplaceAllConfirm = true }
                                    )
                                }
                            }
                        }
                    }

                    // 2-Tab Bottom Navigation Bar: Code | Search
                    EditorBottomNavBar(
                        activePage = vm.activePage,
                        dirtyCount = dirtyCount,
                        searchHitCount = vm.contextSearchHits.size,
                        palette = palette,
                        onSelectPage = { vm.activePage = it }
                    )
                }
            }
        }
    }

    // Floating custom selection toolbar anchored directly to long-pressed / selected code!
    CodeFloatingSelectionToolbarHost(
        menuState = selectionMenuState,
        palette = palette,
        selectionLength = vm.selectionLength,
        onFallbackCopy = doCopy,
        onFallbackCut = doCut,
        onFallbackPaste = doPaste,
        onFallbackSelectAll = { vm.selectAll() },
        onFindSelected = { vm.prefillFindFromSelection(openReplace = false) },
        onReplaceSelected = { vm.prefillFindFromSelection(openReplace = true) },
        onWorkspaceSearchSelected = { vm.openWorkspaceSearchFromSelection() },
        onToggleComment = { vm.toggleLineComment() },
        onDuplicate = { vm.duplicateSelectionOrLine() },
        onIndent = { vm.indentSelection(outdent = false) },
        onOutdent = { vm.indentSelection(outdent = true) },
        onUndo = { vm.undo() },
        onRedo = { vm.redo() }
    )

    if (vm.showCommandPalette) {
        val commands = remember(vm.currentFile?.id, vm.wordWrap, vm.smartIndent, vm.activePage) {
            buildList {
                add(PaletteCommand("files", "View: Open File Explorer Drawer", "View", Icons.Default.FolderOpen) {
                    scope.launch { drawerState.open() }
                })
                add(PaletteCommand("page_code", "View: Go to Code Page", "Nav", Icons.Default.Code) {
                    vm.activePage = EditorPage.CODE
                })
                add(PaletteCommand("page_search", "View: Go to Search & Replace Page", "Nav", Icons.Default.Search) {
                    vm.activePage = EditorPage.SEARCH
                })
                add(PaletteCommand("save", "File: Save Active File", "File", Icons.Default.Save) { vm.saveCurrent() })
                add(PaletteCommand("save_all", "File: Save All Open Files", "File", Icons.Default.Save) { vm.saveAll() })
                add(PaletteCommand("new_file", "File: New File", "File", Icons.Default.FolderOpen) {
                    createParent = null; createIsDir = false
                })
                add(PaletteCommand("copy_path", "File: Copy Active Path", "File", Icons.Default.ContentCopy) {
                    writeClipboard(context, "File Path", vm.copyCurrentPath())
                })
                add(PaletteCommand("close_all", "View: Close All Tabs", "Tabs", Icons.Default.Close) { vm.closeAllTabs() })
                add(PaletteCommand("find", "Edit: Find in File", "Search", Icons.Default.Search) {
                    vm.activePage = EditorPage.CODE
                    vm.prefillFindFromSelection(openReplace = false)
                })
                add(PaletteCommand("replace", "Edit: Find & Replace in File", "Search", Icons.Default.FindReplace) {
                    vm.activePage = EditorPage.CODE
                    vm.prefillFindFromSelection(openReplace = true)
                })
                add(PaletteCommand("ws_search", "Search: Workspace Context Search", "Search", Icons.Default.Search) {
                    vm.openWorkspaceSearchFromSelection()
                })
                add(PaletteCommand("goto", "Go: Go to Line…", "Nav", Icons.Default.Tune) {
                    goToLineInput = vm.cursorLineCol.first.toString()
                    showGoToLine = true
                })
                add(PaletteCommand("copy", "Edit: Copy Selection / Line", "Edit", Icons.Default.ContentCopy, doCopy))
                add(PaletteCommand("cut", "Edit: Cut Selection / Line", "Edit", Icons.Default.ContentCut, doCut))
                add(PaletteCommand("paste", "Edit: Paste", "Edit", Icons.Default.ContentPaste, doPaste))
                add(PaletteCommand("sel_all", "Edit: Select All", "Edit", Icons.Default.SelectAll) { vm.selectAll() })
                add(PaletteCommand("comment", "Edit: Toggle Line Comment", "Edit", Icons.Default.Code) { vm.toggleLineComment() })
                add(PaletteCommand("dup", "Edit: Duplicate Line / Selection", "Edit", Icons.Default.ControlPointDuplicate) { vm.duplicateSelectionOrLine() })
                add(PaletteCommand("indent", "Edit: Indent Lines", "Edit", Icons.AutoMirrored.Filled.FormatIndentIncrease) { vm.indentSelection(false) })
                add(PaletteCommand("outdent", "Edit: Outdent Lines", "Edit", Icons.AutoMirrored.Filled.FormatIndentDecrease) { vm.indentSelection(true) })
                add(PaletteCommand("format", "Edit: Format Document (Trim)", "Edit", Icons.AutoMirrored.Filled.FormatAlignLeft) { vm.formatCurrent() })
                add(PaletteCommand("undo", "Edit: Undo", "Edit", Icons.AutoMirrored.Filled.Undo) { vm.undo() })
                add(PaletteCommand("redo", "Edit: Redo", "Edit", Icons.AutoMirrored.Filled.Redo) { vm.redo() })
                add(PaletteCommand("wrap", "View: Toggle Word Wrap (${if (vm.wordWrap) "ON" else "OFF"})", "View", Icons.AutoMirrored.Filled.WrapText) {
                    vm.wordWrap = !vm.wordWrap
                })
                add(PaletteCommand("smart_indent", "Editor: Toggle Smart Auto-Indent (${if (vm.smartIndent) "ON" else "OFF"})", "Editor", Icons.Default.Code) {
                    vm.smartIndent = !vm.smartIndent
                })
                add(PaletteCommand("font_up", "View: Zoom In (Font +)", "View", Icons.Default.FormatSize) { vm.adjustFontSize(1.5f) })
                add(PaletteCommand("font_down", "View: Zoom Out (Font -)", "View", Icons.Default.FormatSize) { vm.adjustFontSize(-1.5f) })
                add(PaletteCommand("theme", "Preferences: Cycle Theme Mode", "Theme", Icons.Default.BrightnessAuto) { vm.cycleThemeMode() })
            }
        }
        CommandPaletteDialog(
            commands = commands,
            palette = palette,
            onDismiss = { vm.showCommandPalette = false }
        )
    }

    if (showReplaceAllConfirm) {
        val fileCount = vm.contextSearchHits.map { it.file.id }.toSet().size
        ReplaceAllConfirmDialog(
            findQuery = vm.findQuery,
            replaceQuery = vm.replaceQuery,
            hitCount = vm.contextSearchHits.size,
            fileCount = fileCount,
            onConfirm = {
                showReplaceAllConfirm = false
                vm.replaceAll()
            },
            onDismiss = { showReplaceAllConfirm = false }
        )
    }

    CodeEditorDialogs(
        createIsDir = createIsDir,
        createInput = createInput,
        onCreateInputChange = { createInput = it },
        onConfirmCreate = {
            vm.createNewEntry(createInput, createIsDir == true, createParent)
            createIsDir = null
            createInput = ""
        },
        onDismissCreate = { createIsDir = null; createInput = "" },
        renameTarget = renameTarget,
        renameInput = renameInput,
        onRenameInputChange = { renameInput = it },
        onConfirmRename = {
            renameTarget?.let { vm.renameEntry(it, renameInput) }
            renameTarget = null
        },
        onDismissRename = { renameTarget = null },
        deleteTarget = deleteTarget,
        onConfirmDelete = {
            deleteTarget?.let { vm.deleteEntry(it) }
            deleteTarget = null
        },
        onDismissDelete = { deleteTarget = null },
        showGoToLine = showGoToLine,
        goToLineInput = goToLineInput,
        onGoToLineInputChange = { goToLineInput = it },
        onConfirmGoToLine = {
            goToLineInput.toIntOrNull()?.let { vm.goToLine(it) }
            showGoToLine = false
        },
        onDismissGoToLine = { showGoToLine = false }
    )
}

@Composable
private fun EditorTopActionBar(
    vm: EditorViewModel,
    palette: CodePalette,
    themeMode: String,
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onToggleFind: () -> Unit,
    onOpenPalette: () -> Unit,
    onGoToLine: () -> Unit
) {
    var overflowOpen by remember { mutableStateOf(false) }
    val activeFile = vm.currentFile
    val isDirty = vm.isCurrentDirty
    val langLabel = remember(activeFile?.name) {
        activeFile?.let { detectLanguageLabel(it.name) }
    }
    val saveBg by animateColorAsState(
        targetValue = if (isDirty) palette.statusBarBg else palette.sidebarBg,
        animationSpec = tween(200),
        label = "modernSaveBg"
    )
    val saveFg by animateColorAsState(
        targetValue = if (isDirty) palette.statusBarText else SuccessGreen,
        animationSpec = tween(200),
        label = "modernSaveFg"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.editorBg)
            .padding(horizontal = 8.dp, vertical = 7.dp)
            .testTag("editor_modern_top_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Back button inside soft tonal rounded chip
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.tabBarBg,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onBack)
                .testTag("editor_back_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = palette.text,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        // 3-line Hamburger File Drawer button inside tonal chip
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.statusBarBg.copy(alpha = 0.14f),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenDrawer)
                .testTag("editor_open_drawer_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Menu,
                    contentDescription = "Open File Explorer",
                    tint = palette.statusBarBg,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Center modern title pill with file badge, name, dirty dot & language chip
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (activeFile != null) {
                    FileIconBadge(fileName = activeFile.name, isDirectory = false, size = 15.dp)
                }
                Text(
                    text = activeFile?.name ?: vm.folderTitle,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isDirty) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF59E0B))
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (langLabel != null) {
                    Text(
                        text = langLabel,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.statusBarBg,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.statusBarBg.copy(alpha = 0.14f))
                            .padding(horizontal = 5.dp, vertical = 0.5.dp)
                    )
                }
                Text(
                    text = when {
                        activeFile == null -> "${vm.files.size} files"
                        isDirty -> "Unsaved"
                        else -> "Saved"
                    },
                    fontSize = 10.sp,
                    color = if (isDirty) Color(0xFFF59E0B) else palette.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Animated modern Save pill
        if (activeFile != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = saveBg,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(40.dp)
                    .border(
                        width = if (isDirty) 0.dp else 0.8.dp,
                        color = if (isDirty) Color.Transparent else palette.divider,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { vm.saveCurrent() }
                    .testTag("editor_save_button")
            ) {
                AnimatedContent(
                    targetState = isDirty,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                    label = "modernSaveContent"
                ) { dirty ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = if (dirty) Icons.Default.Save else Icons.Default.Check,
                            contentDescription = "Save",
                            tint = saveFg,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (dirty) "Save" else "OK",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = saveFg
                        )
                    }
                }
            }
        }

        // Clean overflow menu for Find, Palette, Format, Go to Line, Theme, Save All, Close All
        Box {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.tabBarBg,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { overflowOpen = true }
                    .testTag("editor_overflow_menu_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "More actions",
                        tint = palette.text,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            DropdownMenu(
                expanded = overflowOpen,
                onDismissRequest = { overflowOpen = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Find in File") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    onClick = { overflowOpen = false; onToggleFind() }
                )
                DropdownMenuItem(
                    text = { Text("Command Palette") },
                    leadingIcon = { Icon(Icons.Default.Tune, null) },
                    onClick = { overflowOpen = false; onOpenPalette() }
                )
                if (activeFile != null) {
                    DropdownMenuItem(
                        text = { Text("Format Document") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, null) },
                        onClick = { overflowOpen = false; vm.formatCurrent() }
                    )
                    DropdownMenuItem(
                        text = { Text("Go to Line…") },
                        leadingIcon = { Icon(Icons.Default.Code, null) },
                        onClick = { overflowOpen = false; onGoToLine() }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Save All Open Files") },
                    leadingIcon = { Icon(Icons.Default.Save, null) },
                    onClick = { overflowOpen = false; vm.saveAll() }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            when (themeMode) {
                                "light" -> "Theme: Light (Tap to switch)"
                                "dark" -> "Theme: Dark (Tap to switch)"
                                else -> "Theme: System (Tap to switch)"
                            }
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = when (themeMode) {
                                "light" -> Icons.Default.LightMode
                                "dark" -> Icons.Default.DarkMode
                                else -> Icons.Default.BrightnessAuto
                            },
                            null
                        )
                    },
                    onClick = { overflowOpen = false; vm.cycleThemeMode() }
                )
                if (vm.openTabs.isNotEmpty()) {
                    DropdownMenuItem(
                        text = { Text("Close All Tabs") },
                        leadingIcon = { Icon(Icons.Default.Close, null) },
                        onClick = { overflowOpen = false; vm.closeAllTabs() }
                    )
                }
            }
        }
    }
}

/**
 * Compact collapsible in-file Find & Replace bar inside the Code page.
 * For full workspace context search, tap "All Files" to open the dedicated Search page.
 */
@Composable
private fun EditorFindReplacePanel(
    visible: Boolean,
    vm: EditorViewModel,
    palette: CodePalette,
    onRequestReplaceAllConfirm: () -> Unit,
    onOpenFullSearch: () -> Unit,
    onClose: () -> Unit
) {
    val totalMatches = vm.currentMatches.size
    val activeIdxDisplay = if (vm.activeMatchIndex in vm.currentMatches.indices) {
        "${vm.activeMatchIndex + 1}/$totalMatches"
    } else if (totalMatches > 0) {
        "$totalMatches"
    } else {
        "0"
    }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = 420f)) + fadeIn(),
        exit = shrinkVertically(spring(stiffness = 450f)) + fadeOut()
    ) {
        Surface(
            color = palette.sidebarBg,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("editor_find_replace_panel")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = { vm.replaceExpanded = !vm.replaceExpanded }) {
                        Icon(
                            imageVector = if (vm.replaceExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                            contentDescription = "Toggle Replace",
                            tint = palette.mutedText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    CompactEditorField(
                        value = vm.findQuery,
                        onValueChange = {
                            vm.findQuery = it
                            vm.activeMatchIndex = -1
                            vm.lastSearchError = null
                        },
                        placeholder = "Find in file…",
                        palette = palette,
                        trailingBadge = if (vm.findQuery.isEmpty()) null else activeIdxDisplay,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { vm.stepMatchInCurrent(forward = false) },
                        enabled = vm.findQuery.isNotEmpty() && vm.currentFile != null
                    ) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "Previous match", tint = palette.text, modifier = Modifier.size(17.dp))
                    }
                    IconButton(
                        onClick = { vm.stepMatchInCurrent(forward = true) },
                        enabled = vm.findQuery.isNotEmpty() && vm.currentFile != null
                    ) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = "Next match", tint = palette.text, modifier = Modifier.size(17.dp))
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Close find bar", tint = palette.mutedText, modifier = Modifier.size(17.dp))
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    FindTogglePill("Aa", vm.matchCase, palette) { vm.matchCase = !vm.matchCase }
                    FindTogglePill("ab", vm.wholeWord, palette) { vm.wholeWord = !vm.wholeWord }
                    FindTogglePill(".*", vm.useRegex, palette) { vm.useRegex = !vm.useRegex }
                    FindTogglePill("AB", vm.preserveCase, palette) { vm.preserveCase = !vm.preserveCase }
                    Spacer(modifier = Modifier.width(4.dp))
                    FindActionPill("All Files", accented = false, palette = palette, enabled = true, onClick = onOpenFullSearch)
                }

                vm.lastSearchError?.let { err ->
                    Text(
                        text = err,
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                AnimatedVisibility(
                    visible = vm.replaceExpanded,
                    enter = expandVertically(spring(stiffness = 420f)) + fadeIn(),
                    exit = shrinkVertically(spring(stiffness = 420f)) + fadeOut()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Default.FindReplace,
                            contentDescription = null,
                            tint = palette.statusBarBg,
                            modifier = Modifier.padding(horizontal = 6.dp).size(16.dp)
                        )
                        CompactEditorField(
                            value = vm.replaceQuery,
                            onValueChange = { vm.replaceQuery = it },
                            placeholder = "Replace… (\$1)",
                            palette = palette,
                            modifier = Modifier.weight(1f)
                        )
                        FindActionPill("1×", accented = false, palette = palette, enabled = vm.findQuery.isNotEmpty() && vm.currentFile != null) {
                            vm.replaceNextInCurrent()
                        }
                        FindActionPill("File", accented = false, palette = palette, enabled = vm.findQuery.isNotEmpty() && vm.currentFile != null) {
                            vm.replaceInCurrent()
                        }
                        FindActionPill("All", accented = true, palette = palette, enabled = vm.findQuery.isNotEmpty()) {
                            onRequestReplaceAllConfirm()
                        }
                    }
                }
                HorizontalDivider(color = palette.divider)
            }
        }
    }
}

@Composable
private fun CompactEditorField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: CodePalette,
    modifier: Modifier = Modifier,
    trailingBadge: String? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(palette.editorBg)
            .border(1.dp, palette.divider, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp)
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(text = placeholder, fontSize = 11.5.sp, color = palette.gutterText, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = palette.text),
                cursorBrush = SolidColor(palette.statusBarBg),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (trailingBadge != null) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = trailingBadge,
                fontSize = 10.sp,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                color = if (trailingBadge == "0") MaterialTheme.colorScheme.error else palette.statusBarBg,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.sidebarBg)
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun FindTogglePill(
    label: String,
    active: Boolean,
    palette: CodePalette,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(30.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) palette.statusBarBg.copy(alpha = 0.24f) else palette.editorBg)
            .border(1.dp, if (active) palette.statusBarBg else palette.divider, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) palette.statusBarBg else palette.mutedText
        )
    }
}

@Composable
private fun FindActionPill(
    label: String,
    accented: Boolean,
    palette: CodePalette,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val bg = when {
        !enabled -> palette.editorBg.copy(alpha = 0.45f)
        accented -> palette.statusBarBg
        else -> palette.editorBg
    }
    val fg = when {
        !enabled -> palette.gutterText.copy(alpha = 0.55f)
        accented -> palette.statusBarText
        else -> palette.text
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, if (accented && enabled) palette.statusBarBg else palette.divider, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp)
    ) {
        Text(text = label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = fg)
    }
}

@Composable
private fun EditorTabsBar(vm: EditorViewModel, palette: CodePalette) {
    var menuTabId by remember { mutableStateOf<String?>(null) }

    AnimatedVisibility(visible = vm.openTabs.isNotEmpty()) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.tabBarBg)
                .padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(vm.openTabs, key = { it.id }) { tab ->
                val isActive = vm.currentFile?.id == tab.id
                val isDirty = vm.isFileDirty(tab.id)
                val tabBg = if (isActive) palette.activeTabBg else palette.tabBarBg

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(tabBg)
                        .clickable { vm.openFile(tab) }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(if (isActive) palette.activeLineAccent else Color.Transparent)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 8.dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
                    ) {
                        FileIconBadge(fileName = tab.name, isDirectory = false, size = 14.dp)
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isDirty) "● ${tab.name}" else tab.name,
                            fontSize = 11.5.sp,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isActive) palette.text else palette.gutterText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(86.dp)
                        )
                        Box {
                            IconButton(onClick = { menuTabId = tab.id }) {
                                Icon(
                                    Icons.Default.MoreVert,
                                    contentDescription = "Tab options for ${tab.name}",
                                    tint = palette.gutterText,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            DropdownMenu(expanded = menuTabId == tab.id, onDismissRequest = { menuTabId = null }) {
                                DropdownMenuItem(
                                    text = { Text("Save") },
                                    onClick = {
                                        menuTabId = null
                                        if (vm.currentFile?.id != tab.id) vm.openFile(tab)
                                        vm.saveCurrent()
                                    }
                                )
                                DropdownMenuItem(text = { Text("Close") }, onClick = { menuTabId = null; vm.closeTab(tab) })
                                DropdownMenuItem(text = { Text("Close Others") }, onClick = { menuTabId = null; vm.closeOtherTabs(tab) })
                                DropdownMenuItem(text = { Text("Close All") }, onClick = { menuTabId = null; vm.closeAllTabs() })
                            }
                        }
                        IconButton(onClick = { vm.closeTab(tab) }) {
                            Icon(Icons.Default.Close, contentDescription = "Close ${tab.name}", tint = palette.gutterText, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorBreadcrumbBar(
    vm: EditorViewModel,
    activeFile: EditorFile,
    palette: CodePalette,
    onClickLineCol: () -> Unit
) {
    val (curLine, curCol) = vm.cursorLineCol
    val selLen = vm.selectionLength
    val lang = remember(activeFile.name) { detectLanguageLabel(activeFile.name) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.editorBg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Ln $curLine, Col $curCol" + if (selLen > 0) " ($selLen sel)" else "",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.statusBarBg,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable(onClick = onClickLineCol)
                .padding(horizontal = 4.dp, vertical = 2.dp)
        )
        Text(text = lang, fontSize = 10.5.sp, color = palette.mutedText)
        Text(
            text = activeFile.path,
            fontSize = 10.5.sp,
            color = palette.gutterText,
            maxLines = 1
        )
        MiniChipButton("Wrap", vm.wordWrap, palette) { vm.wordWrap = !vm.wordWrap }
        MiniChipButton("Indent", vm.smartIndent, palette) { vm.smartIndent = !vm.smartIndent }
        MiniChipButton("A-", false, palette) { vm.adjustFontSize(-1.5f) }
        MiniChipButton("A+", false, palette) { vm.adjustFontSize(1.5f) }
        MiniChipButton("Format", false, palette) { vm.formatCurrent() }
        val anyTabDirty = vm.openTabs.any { vm.isFileDirty(it.id) }
        MiniChipButton(if (anyTabDirty) "Save All" else "Saved", anyTabDirty, palette) { vm.saveAll() }
    }
}

@Composable
private fun EditorCodeCanvas(
    vm: EditorViewModel,
    activeFile: EditorFile,
    palette: CodePalette,
    highlightSearch: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    val lineCount = vm.currentLineCount
    val gutterNumbersText = remember(lineCount) {
        buildString(lineCount * 4) {
            for (n in 1..lineCount) {
                if (n > 1) append('\n')
                append(n)
            }
        }
    }
    val ext = remember(activeFile) { activeFile.name.substringAfterLast('.', "") }
    val matchRanges = if (highlightSearch) vm.currentMatches.map { it.range } else emptyList()
    val activeRange = if (highlightSearch) vm.activeMatchRange else null
    val syntaxTransform = remember(
        palette,
        ext,
        highlightSearch,
        vm.findQuery,
        vm.matchCase,
        vm.wholeWord,
        vm.useRegex,
        activeRange,
        matchRanges
    ) {
        CodeSyntaxVisualTransformation(
            palette = palette,
            fileExtension = ext,
            highlightRanges = matchRanges,
            activeHighlightRange = activeRange
        )
    }
    val lineHeightSp = remember(vm.fontSizeSp) { (vm.fontSizeSp * 1.48f).sp }
    val lineHeightPx = remember(lineHeightSp, density) { with(density) { lineHeightSp.toPx() } }
    val codeTextStyle = remember(vm.fontSizeSp, lineHeightSp, palette.text) {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = vm.fontSizeSp.sp,
            lineHeight = lineHeightSp,
            color = palette.text
        )
    }
    val gutterWidth = remember(lineCount) {
        when {
            lineCount >= 1000 -> 46.dp
            lineCount >= 100 -> 38.dp
            else -> 32.dp
        }
    }

    LaunchedEffect(vm.scrollToLineRequest, lineHeightPx) {
        val req = vm.scrollToLineRequest ?: return@LaunchedEffect
        val targetLine = req.first
        val targetY = ((targetLine - 4).coerceAtLeast(0) * lineHeightPx).toInt()
        vScroll.animateScrollTo(targetY.coerceIn(0, vScroll.maxValue.coerceAtLeast(targetY)))
    }

    BoxWithConstraints(
        modifier = modifier.background(palette.editorBg)
    ) {
        val editorMinHeight = maxHeight
        Row(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(vScroll)
                .padding(vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(gutterWidth)
                    .defaultMinSize(minHeight = editorMinHeight)
                    .background(palette.gutterBg)
                    .drawBehind {
                        val activeLine = vm.cursorLineCol.first
                        val topY = (activeLine - 1).coerceAtLeast(0) * lineHeightPx
                        drawRect(color = palette.activeLineBg, topLeft = Offset(0f, topY), size = Size(size.width, lineHeightPx))
                        drawRect(color = palette.activeLineAccent, topLeft = Offset(0f, topY), size = Size(2.dp.toPx(), lineHeightPx))
                    }
                    .padding(end = 6.dp)
            ) {
                Text(
                    text = gutterNumbersText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = (vm.fontSizeSp - 1.5f).coerceAtLeast(9f).sp,
                    lineHeight = lineHeightSp,
                    color = palette.gutterText,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            val textContainerModifier = if (vm.wordWrap) {
                Modifier.weight(1f).defaultMinSize(minHeight = editorMinHeight)
            } else {
                Modifier.weight(1f).defaultMinSize(minHeight = editorMinHeight).horizontalScroll(hScroll)
            }

            Box(
                modifier = textContainerModifier
                    .drawBehind {
                        val activeLine = vm.cursorLineCol.first
                        val topY = (activeLine - 1).coerceAtLeast(0) * lineHeightPx
                        drawRect(color = palette.activeLineBg, topLeft = Offset(0f, topY), size = Size(size.width, lineHeightPx))
                    }
                    .padding(horizontal = 8.dp)
            ) {
                BasicTextField(
                    value = vm.codeValue,
                    onValueChange = { vm.onCodeChange(it) },
                    visualTransformation = syntaxTransform,
                    textStyle = codeTextStyle,
                    cursorBrush = SolidColor(palette.statusBarBg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = editorMinHeight)
                        .testTag("editor_code_input")
                )
            }
        }
    }
}

@Composable
private fun EditorCodingKeysBar(vm: EditorViewModel, palette: CodePalette) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.tabBarBg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        CODING_SNIPPETS.forEach { (label, pair) ->
            val (snippet, backOffset) = pair
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = palette.sidebarBg,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .border(1.dp, palette.divider, RoundedCornerShape(6.dp))
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { vm.insertSnippet(snippet, backOffset) }
            ) {
                Text(
                    text = label,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.text,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun EditorEmptyWelcomeState(
    palette: CodePalette,
    onOpenFilesDrawer: () -> Unit,
    onOpenSearchPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(id = R.drawable.app_icon),
                contentDescription = "Ayan Agent Logo",
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.5.dp, palette.statusBarBg.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Ayan Code Studio",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = palette.text
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "ওপরের ☰ মেনু বাটনে ক্লিক করে File Drawer খুলুন, অথবা নিচের Search ও Terminal ট্যাবে যান।",
                fontSize = 13.sp,
                color = palette.gutterText,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onOpenFilesDrawer,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.statusBarBg)
                ) {
                    Icon(Icons.Default.Menu, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Files")
                }
                Button(
                    onClick = onOpenSearchPage,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.tabBarBg, contentColor = palette.text)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Search")
                }
            }
        }
    }
}
