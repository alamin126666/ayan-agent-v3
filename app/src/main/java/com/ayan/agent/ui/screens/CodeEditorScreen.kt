package com.ayan.agent.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

/**
 * High-performance VS Code-grade IDE screen:
 * - Isolated recomposition scopes so typing only recomposes the code canvas & Ln/Col readout
 * - Sleek animated VS Code-style Find & Replace panel with match counter, steppers & expandable Replace
 */
@Composable
fun CodeEditorScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {}
) {
    val vm: EditorViewModel = viewModel()
    val isDark = LocalAppDarkTheme.current
    val themeMode by vm.themeModeFlow.collectAsState(initial = "system")
    val colorScheme = MaterialTheme.colorScheme
    val palette = remember(colorScheme, isDark) { codePaletteFromTheme(colorScheme, isDark) }

    var nameQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var showRightTree by remember { mutableStateOf(true) }

    var createIsDir by remember { mutableStateOf<Boolean?>(null) }
    var createParent by remember { mutableStateOf<EditorFile?>(null) }
    var createInput by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<EditorFile?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<EditorFile?>(null) }
    var showGoToLine by remember { mutableStateOf(false) }
    var goToLineInput by remember { mutableStateOf("") }

    var minAnimationDone by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.loadTree()
    }
    LaunchedEffect(Unit) {
        delay(650L)
        minAnimationDone = true
    }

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
            showSearch = showSearch,
            showRightTree = showRightTree,
            onBack = onBack,
            onToggleSearch = { showSearch = !showSearch },
            onToggleTree = { showRightTree = !showRightTree }
        )
        HorizontalDivider(color = palette.divider)

        EditorFindReplacePanel(
            visible = showSearch,
            vm = vm,
            palette = palette,
            onClose = { showSearch = false }
        )

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            run {
                val availableWidth = maxWidth
            val density = LocalDensity.current
            val defaultTreeWidth = if (availableWidth >= 600.dp) 245.dp
            else (availableWidth * 0.39f).coerceIn(136.dp, 178.dp)
            var treeWidth by remember(availableWidth) { mutableStateOf(defaultTreeWidth) }
            val minTreeWidth = 120.dp
            val maxTreeWidth = (availableWidth * 0.72f).coerceAtLeast(160.dp)

            Row(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = showRightTree,
                    enter = expandHorizontally(spring(stiffness = Spring.StiffnessMedium)) + fadeIn(),
                    exit = shrinkHorizontally(spring(stiffness = Spring.StiffnessMedium)) + fadeOut()
                ) {
                    Row(modifier = Modifier.fillMaxHeight()) {
                        LeftFileTreePanel(
                            vm = vm,
                            palette = palette,
                            width = treeWidth,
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
                            onDelete = { entry -> deleteTarget = entry }
                        )

                        Box(
                            modifier = Modifier
                                .width(8.dp)
                                .fillMaxHeight()
                                .background(palette.divider.copy(alpha = 0.45f))
                                .pointerInput(availableWidth) {
                                    detectHorizontalDragGestures { change, dragAmount ->
                                        change.consume()
                                        val deltaDp = with(density) { dragAmount.toDp() }
                                        treeWidth = (treeWidth + deltaDp).coerceIn(minTreeWidth, maxTreeWidth)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(palette.gutterText.copy(alpha = 0.6f))
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(palette.editorBg)
                ) {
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

                        EditorCodeCanvas(
                            vm = vm,
                            activeFile = activeFile,
                            palette = palette,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )

                        HorizontalDivider(color = palette.divider)
                        EditorCodingKeysBar(vm = vm, palette = palette)
                    } else {
                        EditorEmptyWelcomeState(
                            palette = palette,
                            showExplorerButton = !showRightTree,
                            onShowExplorer = { showRightTree = true },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }
            }
        }
            }
        }
        }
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
    showSearch: Boolean,
    showRightTree: Boolean,
    onBack: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleTree: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(palette.tabBarBg)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("editor_back_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.text)
        }
        Image(
            painter = painterResource(id = R.drawable.app_icon),
            contentDescription = "Ayan Agent Logo",
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = vm.folderTitle,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = vm.status,
                fontSize = 10.sp,
                color = palette.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onToggleSearch,
            modifier = Modifier.size(36.dp).testTag("editor_search_toggle")
        ) {
            Icon(
                Icons.Default.Search,
                contentDescription = "Search & Replace",
                tint = if (showSearch) palette.statusBarBg else palette.text
            )
        }
        IconButton(
            onClick = { vm.undo() },
            modifier = Modifier.size(36.dp).testTag("editor_undo_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = palette.text)
        }
        IconButton(
            onClick = { vm.redo() },
            modifier = Modifier.size(36.dp).testTag("editor_redo_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", tint = palette.text)
        }
        val saveTint by animateColorAsState(
            targetValue = if (vm.isCurrentDirty) palette.statusBarBg else SuccessGreen,
            animationSpec = tween(180),
            label = "saveTint"
        )
        IconButton(
            onClick = { vm.saveCurrent() },
            enabled = vm.currentFile != null,
            modifier = Modifier.size(36.dp).testTag("editor_save_button")
        ) {
            AnimatedContent(
                targetState = vm.isCurrentDirty,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                label = "saveIconSwap"
            ) { dirty ->
                Icon(
                    if (dirty) Icons.Default.Save else Icons.Default.Check,
                    contentDescription = "Save",
                    tint = saveTint
                )
            }
        }
        IconButton(
            onClick = { vm.cycleThemeMode() },
            modifier = Modifier.size(36.dp).testTag("editor_theme_toggle")
        ) {
            Icon(
                imageVector = when (themeMode) {
                    "light" -> Icons.Default.LightMode
                    "dark" -> Icons.Default.DarkMode
                    else -> Icons.Default.BrightnessAuto
                },
                contentDescription = "Cycle Theme (System/Light/Dark)",
                tint = palette.text,
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(
            onClick = onToggleTree,
            modifier = Modifier.size(36.dp).testTag("editor_toggle_tree_button")
        ) {
            Icon(
                Icons.Default.AccountTree,
                contentDescription = "Toggle File Tree",
                tint = if (showRightTree) palette.statusBarBg else palette.text,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

/**
 * Sleek, compact VS Code-style animated Find & Replace dock.
 */
@Composable
private fun EditorFindReplacePanel(
    visible: Boolean,
    vm: EditorViewModel,
    palette: CodePalette,
    onClose: () -> Unit
) {
    var textQuery by remember { mutableStateOf("") }
    var replaceWith by remember { mutableStateOf("") }
    var matchCase by remember { mutableStateOf(false) }
    var useRegex by remember { mutableStateOf(false) }
    var replaceExpanded by remember { mutableStateOf(true) }
    var activeMatchLabel by remember { mutableStateOf("") }

    val currentMatchCount by remember(textQuery, matchCase, useRegex) {
        derivedStateOf {
            if (textQuery.isEmpty() || vm.currentFile == null) 0
            else vm.findMatchesInCurrent(textQuery, matchCase, useRegex).size
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = 420f)) + fadeIn(),
        exit = shrinkVertically(spring(stiffness = 450f)) + fadeOut()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.tabBarBg)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.sidebarBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Row 1: Find Input + Match Counter + Stepper + Toggles + Close
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        IconButton(
                            onClick = { replaceExpanded = !replaceExpanded },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = if (replaceExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                                contentDescription = "Toggle Replace",
                                tint = palette.mutedText,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        CompactEditorField(
                            value = textQuery,
                            onValueChange = {
                                textQuery = it
                                activeMatchLabel = ""
                            },
                            placeholder = "Find…",
                            palette = palette,
                            trailingBadge = when {
                                textQuery.isEmpty() -> null
                                activeMatchLabel.isNotEmpty() -> activeMatchLabel
                                currentMatchCount > 0 -> "$currentMatchCount"
                                else -> "0"
                            },
                            modifier = Modifier.weight(1f)
                        )

                        FindTogglePill(
                            label = "Aa",
                            active = matchCase,
                            palette = palette,
                            onClick = { matchCase = !matchCase }
                        )
                        FindTogglePill(
                            label = ".*",
                            active = useRegex,
                            palette = palette,
                            onClick = { useRegex = !useRegex }
                        )

                        IconButton(
                            onClick = {
                                val (idx, total) = vm.stepMatchInCurrent(textQuery, matchCase, useRegex, forward = false)
                                activeMatchLabel = if (total > 0) "$idx/$total" else "0"
                            },
                            enabled = textQuery.isNotEmpty() && vm.currentFile != null,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.ArrowUpward,
                                contentDescription = "Previous match",
                                tint = palette.text,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val (idx, total) = vm.stepMatchInCurrent(textQuery, matchCase, useRegex, forward = true)
                                activeMatchLabel = if (total > 0) "$idx/$total" else "0"
                            },
                            enabled = textQuery.isNotEmpty() && vm.currentFile != null,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.ArrowDownward,
                                contentDescription = "Next match",
                                tint = palette.text,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close find panel",
                                tint = palette.mutedText,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    // Row 2: Expandable Replace Input + 1x / File / All Actions
                    AnimatedVisibility(
                        visible = replaceExpanded,
                        enter = expandVertically(spring(stiffness = 420f)) + fadeIn(),
                        exit = shrinkVertically(spring(stiffness = 420f)) + fadeOut()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier.size(28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.FindReplace,
                                    contentDescription = null,
                                    tint = palette.statusBarBg,
                                    modifier = Modifier.size(15.dp)
                                )
                            }

                            CompactEditorField(
                                value = replaceWith,
                                onValueChange = { replaceWith = it },
                                placeholder = "Replace with…",
                                palette = palette,
                                modifier = Modifier.weight(1f)
                            )

                            FindActionPill(
                                label = "1×",
                                accented = false,
                                palette = palette,
                                enabled = textQuery.isNotEmpty() && vm.currentFile != null,
                                onClick = {
                                    vm.replaceNextInCurrent(textQuery, replaceWith, matchCase, useRegex)
                                    activeMatchLabel = ""
                                }
                            )
                            FindActionPill(
                                label = "File",
                                accented = false,
                                palette = palette,
                                enabled = textQuery.isNotEmpty() && vm.currentFile != null,
                                onClick = {
                                    vm.replaceInCurrent(textQuery, replaceWith, matchCase, useRegex)
                                    activeMatchLabel = ""
                                }
                            )
                            FindActionPill(
                                label = "All",
                                accented = true,
                                palette = palette,
                                enabled = textQuery.isNotEmpty(),
                                onClick = { vm.replaceAll(textQuery, replaceWith, matchCase, useRegex) }
                            )
                            FindActionPill(
                                label = "Scan",
                                accented = false,
                                palette = palette,
                                enabled = textQuery.isNotEmpty(),
                                onClick = { vm.searchText(textQuery, matchCase, useRegex) }
                            )
                        }
                    }

                    // Row 3: Workspace Search Hits
                    AnimatedVisibility(visible = vm.searchHits.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            HorizontalDivider(color = palette.divider.copy(alpha = 0.6f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${vm.searchHits.size} workspace matches",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.statusBarBg,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Clear",
                                    fontSize = 10.5.sp,
                                    color = palette.mutedText,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { vm.searchHits.clear() }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 108.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                items(vm.searchHits) { hit ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(palette.editorBg)
                                            .clickable {
                                                vm.openFile(hit.file)
                                                vm.goToLine(hit.lineNo)
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(fileExtensionBadgeColor(hit.file.name))
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "${hit.file.name}:${hit.lineNo}",
                                            fontSize = 10.5.sp,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.statusBarBg
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = hit.line,
                                            fontSize = 10.5.sp,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = palette.mutedText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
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
                Text(
                    text = placeholder,
                    fontSize = 11.5.sp,
                    color = palette.gutterText,
                    maxLines = 1
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = palette.text
                ),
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
            .height(30.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) palette.statusBarBg.copy(alpha = 0.24f) else palette.editorBg)
            .border(
                1.dp,
                if (active) palette.statusBarBg else palette.divider,
                RoundedCornerShape(7.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp)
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
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(
                1.dp,
                if (accented && enabled) palette.statusBarBg else palette.divider,
                RoundedCornerShape(8.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg
        )
    }
}

@Composable
private fun EditorTabsBar(vm: EditorViewModel, palette: CodePalette) {
    AnimatedVisibility(visible = vm.openTabs.isNotEmpty()) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.tabBarBg)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(vm.openTabs, key = { it.id }) { tab ->
                val isActive = vm.currentFile?.id == tab.id
                val isDirty = vm.isFileDirty(tab.id)
                val tabBg = if (isActive) palette.activeTabBg else palette.tabBarBg
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(tabBg)
                        .border(
                            width = if (isActive) 1.dp else 0.dp,
                            color = if (isActive) palette.statusBarBg else Color.Transparent,
                            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
                        )
                        .clickable { vm.openFile(tab) }
                        .padding(start = 8.dp, end = 2.dp, top = 5.dp, bottom = 5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(fileExtensionBadgeColor(tab.name))
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (isDirty) "• ${tab.name}" else tab.name,
                        fontSize = 12.sp,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isActive) palette.text else palette.gutterText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(84.dp)
                    )
                    IconButton(
                        onClick = { vm.closeTab(tab) },
                        modifier = Modifier.size(20.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close ${tab.name}",
                            tint = palette.gutterText,
                            modifier = Modifier.size(13.dp)
                        )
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.editorBg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "${vm.folderTitle} › ${activeFile.path.replace("/", " › ")}",
            fontSize = 11.sp,
            color = palette.mutedText,
            maxLines = 1
        )
        CursorPositionBadge(vm = vm, palette = palette, onClick = onClickLineCol)
        Spacer(modifier = Modifier.width(4.dp))
        MiniChipButton(
            label = "Wrap",
            active = vm.wordWrap,
            palette = palette,
            onClick = { vm.wordWrap = !vm.wordWrap }
        )
        MiniChipButton(
            label = "A-",
            active = false,
            palette = palette,
            onClick = { vm.adjustFontSize(-1.5f) }
        )
        MiniChipButton(
            label = "A+",
            active = false,
            palette = palette,
            onClick = { vm.adjustFontSize(1.5f) }
        )
        MiniChipButton(
            label = "Format",
            active = false,
            palette = palette,
            onClick = { vm.formatCurrent() }
        )
        val anyTabDirty = vm.openTabs.any { vm.isFileDirty(it.id) }
        MiniChipButton(
            label = if (anyTabDirty) "Save All" else "Saved",
            active = anyTabDirty,
            palette = palette,
            onClick = { vm.saveAll() }
        )
    }
}

@Composable
private fun CursorPositionBadge(
    vm: EditorViewModel,
    palette: CodePalette,
    onClick: () -> Unit
) {
    val (curLine, curCol) = vm.cursorLineCol
    Text(
        text = "Ln $curLine, Col $curCol",
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        color = palette.statusBarBg,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 1.dp)
    )
}

@Composable
private fun EditorCodeCanvas(
    vm: EditorViewModel,
    activeFile: EditorFile,
    palette: CodePalette,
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
    val syntaxTransform = remember(palette, ext) {
        CodeSyntaxVisualTransformation(palette, ext)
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
            else -> 30.dp
        }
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
                        drawRect(
                            color = palette.activeLineBg,
                            topLeft = Offset(0f, topY),
                            size = Size(size.width, lineHeightPx)
                        )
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
                Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = editorMinHeight)
                    .padding(horizontal = 8.dp)
            } else {
                Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = editorMinHeight)
                    .horizontalScroll(hScroll)
                    .padding(horizontal = 8.dp)
            }

            Box(modifier = textContainerModifier) {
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
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        CODING_SNIPPETS.forEach { (label, pair) ->
            val (snippet, backOffset) = pair
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = palette.sidebarBg,
                modifier = Modifier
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
    showExplorerButton: Boolean,
    onShowExplorer: () -> Unit,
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
                    .size(80.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(
                        1.5.dp,
                        palette.statusBarBg.copy(alpha = 0.5f),
                        RoundedCornerShape(20.dp)
                    )
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Ayan Code Studio",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = palette.text
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "বাম পাশের Explorer থেকে যেকোনো ফাইল সিলেক্ট করুন বা `+ File` দিয়ে নতুন ফাইল তৈরি করুন।",
                fontSize = 13.sp,
                color = palette.gutterText,
                textAlign = TextAlign.Center
            )
            if (showExplorerButton) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onShowExplorer,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.statusBarBg)
                ) {
                    Text("Explorer দেখান")
                }
            }
        }
    }
}
