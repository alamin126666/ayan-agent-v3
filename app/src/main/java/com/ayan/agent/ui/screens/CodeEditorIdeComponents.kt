package com.ayan.agent.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ControlPointDuplicate
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatAlignLeft
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ayan.agent.ui.theme.JetBrainsMonoFontFamily

/**
 * Compact VS Code-style vertical Activity Bar on the far left of the editor.
 */
@Composable
fun EditorActivityBar(
    activeTab: EditorSidebarTab,
    sidebarVisible: Boolean,
    terminalVisible: Boolean,
    canRunFile: Boolean,
    searchHitCount: Int,
    palette: CodePalette,
    onSelectExplorer: () -> Unit,
    onSelectSearch: () -> Unit,
    onToggleTerminal: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    onRunActiveFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(48.dp)
            .fillMaxHeight()
            .background(palette.tabBarBg)
            .border(width = 0.5.dp, color = palette.divider)
            .padding(vertical = 4.dp)
            .testTag("editor_activity_bar"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        ActivityBarIconItem(
            icon = Icons.Default.FolderOpen,
            contentDescription = "Explorer",
            active = sidebarVisible && activeTab == EditorSidebarTab.EXPLORER,
            palette = palette,
            badgeText = null,
            testTag = "activity_explorer",
            onClick = onSelectExplorer
        )
        ActivityBarIconItem(
            icon = Icons.Default.Search,
            contentDescription = "Context Search & Replace",
            active = sidebarVisible && activeTab == EditorSidebarTab.SEARCH,
            palette = palette,
            badgeText = if (searchHitCount > 0) searchHitCount.coerceAtMost(99).toString() else null,
            testTag = "activity_search",
            onClick = onSelectSearch
        )
        ActivityBarIconItem(
            icon = Icons.Default.Terminal,
            contentDescription = "Toggle Terminal",
            active = terminalVisible,
            palette = palette,
            badgeText = null,
            testTag = "activity_terminal",
            onClick = onToggleTerminal
        )
        if (canRunFile) {
            ActivityBarIconItem(
                icon = Icons.Default.PlayArrow,
                contentDescription = "Run Active File",
                active = false,
                tintOverride = Color(0xFF22C55E),
                palette = palette,
                badgeText = null,
                testTag = "activity_run_file",
                onClick = onRunActiveFile
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        ActivityBarIconItem(
            icon = Icons.Default.Tune,
            contentDescription = "Command Palette",
            active = false,
            palette = palette,
            badgeText = null,
            testTag = "activity_command_palette",
            onClick = onOpenCommandPalette
        )
    }
}

@Composable
private fun ActivityBarIconItem(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    palette: CodePalette,
    badgeText: String?,
    testTag: String,
    tintOverride: Color? = null,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        if (active) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(2.5.dp)
                    .height(26.dp)
                    .background(palette.activeLineAccent, RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp))
            )
        }
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tintOverride ?: if (active) palette.text else palette.gutterText,
            modifier = Modifier.size(22.dp)
        )
        if (!badgeText.isNullOrEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 6.dp)
                    .clip(CircleShape)
                    .background(palette.statusBarBg)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = badgeText,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.statusBarText
                )
            }
        }
    }
}

/**
 * Custom Copy, Cut, Paste, Select All, Find, Replace, Comment, Duplicate, Indent/Outdent, Undo/Redo Toolbar.
 * Designed to stay docked right above the coding keys for fast one-tap mobile IDE editing.
 */
@Composable
fun EditorCustomActionToolbar(
    selectionLength: Int,
    hasFile: Boolean,
    findOpen: Boolean,
    palette: CodePalette,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onPaste: () -> Unit,
    onSelectAll: () -> Unit,
    onFind: () -> Unit,
    onReplace: () -> Unit,
    onToggleComment: () -> Unit,
    onDuplicate: () -> Unit,
    onIndent: () -> Unit,
    onOutdent: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.sidebarBg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag("editor_custom_toolbar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (selectionLength > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.statusBarBg.copy(alpha = 0.22f))
                    .border(1.dp, palette.statusBarBg.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "$selectionLength sel",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.statusBarBg
                )
            }
        }
        ToolbarActionChip(
            icon = Icons.Default.ContentCopy,
            label = "Copy",
            highlighted = selectionLength > 0,
            enabled = hasFile,
            palette = palette,
            testTag = "editor_action_copy",
            onClick = onCopy
        )
        ToolbarActionChip(
            icon = Icons.Default.ContentCut,
            label = "Cut",
            highlighted = selectionLength > 0,
            enabled = hasFile,
            palette = palette,
            testTag = "editor_action_cut",
            onClick = onCut
        )
        ToolbarActionChip(
            icon = Icons.Default.ContentPaste,
            label = "Paste",
            highlighted = false,
            enabled = hasFile,
            palette = palette,
            testTag = "editor_action_paste",
            onClick = onPaste
        )
        ToolbarActionChip(
            icon = Icons.Default.SelectAll,
            label = "All",
            highlighted = false,
            enabled = hasFile,
            palette = palette,
            testTag = "editor_action_select_all",
            onClick = onSelectAll
        )
        ToolbarDivider(palette)
        ToolbarActionChip(
            icon = Icons.Default.Search,
            label = "Find",
            highlighted = findOpen,
            enabled = true,
            palette = palette,
            testTag = "editor_action_find",
            onClick = onFind
        )
        ToolbarActionChip(
            icon = Icons.Default.FindReplace,
            label = "Replace",
            highlighted = false,
            enabled = true,
            palette = palette,
            testTag = "editor_action_replace",
            onClick = onReplace
        )
        ToolbarDivider(palette)
        ToolbarActionChip(
            icon = Icons.Default.Code,
            label = "//",
            highlighted = false,
            enabled = hasFile,
            palette = palette,
            testTag = "editor_action_comment",
            onClick = onToggleComment
        )
        ToolbarActionChip(
            icon = Icons.Default.ControlPointDuplicate,
            label = "Dup",
            highlighted = false,
            enabled = hasFile,
            palette = palette,
            testTag = "editor_action_duplicate",
            onClick = onDuplicate
        )
        ToolbarActionChip(
            icon = Icons.AutoMirrored.Filled.FormatIndentDecrease,
            label = "Out",
            highlighted = false,
            enabled = hasFile,
            palette = palette,
            testTag = "editor_action_outdent",
            onClick = onOutdent
        )
        ToolbarActionChip(
            icon = Icons.AutoMirrored.Filled.FormatIndentIncrease,
            label = "In",
            highlighted = false,
            enabled = hasFile,
            palette = palette,
            testTag = "editor_action_indent",
            onClick = onIndent
        )
        ToolbarDivider(palette)
        ToolbarActionChip(
            icon = Icons.AutoMirrored.Filled.Undo,
            label = "Undo",
            highlighted = false,
            enabled = hasFile,
            palette = palette,
            testTag = "editor_action_undo",
            onClick = onUndo
        )
        ToolbarActionChip(
            icon = Icons.AutoMirrored.Filled.Redo,
            label = "Redo",
            highlighted = false,
            enabled = hasFile,
            palette = palette,
            testTag = "editor_action_redo",
            onClick = onRedo
        )
    }
}

@Composable
private fun ToolbarDivider(palette: CodePalette) {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(22.dp)
            .background(palette.divider)
    )
}

@Composable
private fun ToolbarActionChip(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    enabled: Boolean,
    palette: CodePalette,
    testTag: String,
    onClick: () -> Unit
) {
    val bg = when {
        !enabled -> palette.editorBg.copy(alpha = 0.35f)
        highlighted -> palette.statusBarBg.copy(alpha = 0.22f)
        else -> palette.editorBg
    }
    val fg = when {
        !enabled -> palette.gutterText.copy(alpha = 0.45f)
        highlighted -> palette.statusBarBg
        else -> palette.text
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .border(
                width = 1.dp,
                color = if (highlighted && enabled) palette.statusBarBg else palette.divider,
                shape = RoundedCornerShape(7.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1
        )
    }
}

/**
 * VS Code-grade Sidebar Context Search & Replace panel with:
 * - Match Case (Aa), Whole Word (ab), Regex (.*), Preserve Case (AB)
 * - Expandable Include/Exclude Glob filters (*.kt, build/...)
 * - Grouped hits by file showing beforeLine, highlighted match substring, afterLine
 * - Tap-to-open at exact line/column & one-tap Replace 1 per hit
 */
@Composable
fun WorkspaceSearchPanel(
    vm: EditorViewModel,
    palette: CodePalette,
    width: Dp,
    onRequestReplaceAllConfirm: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showFilters by remember { mutableStateOf(false) }
    val collapsedFiles = remember { mutableStateMapOf<String, Boolean>() }

    val hitsSnapshot = vm.contextSearchHits.toList()
    val groupedHits = remember(hitsSnapshot) {
        hitsSnapshot.groupBy { it.file }
    }

    Column(
        modifier = modifier
            .width(width)
            .fillMaxHeight()
            .background(palette.sidebarBg)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag("editor_workspace_search_panel"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SEARCH",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                ),
                color = palette.mutedText,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { showFilters = !showFilters },
                modifier = Modifier.testTag("workspace_search_filters_toggle")
            ) {
                Icon(
                    Icons.Default.Tune,
                    contentDescription = "Toggle Include/Exclude Filters",
                    tint = if (showFilters || vm.includeGlob.isNotBlank() || vm.excludeGlob.isNotBlank()) {
                        palette.statusBarBg
                    } else palette.mutedText,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Find input
        SidebarSearchInput(
            value = vm.findQuery,
            onValueChange = { vm.findQuery = it },
            placeholder = "Search context…",
            palette = palette,
            onClear = {
                vm.findQuery = ""
                vm.clearWorkspaceSearch()
            },
            testTag = "workspace_search_query_input"
        )

        // Replace input
        SidebarSearchInput(
            value = vm.replaceQuery,
            onValueChange = { vm.replaceQuery = it },
            placeholder = "Replace with… ($1)",
            palette = palette,
            onClear = { vm.replaceQuery = "" },
            testTag = "workspace_search_replace_input"
        )

        // Option toggles: Aa / ab / .* / AB
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SmallSearchFlagChip("Aa", "Match Case", vm.matchCase, palette) { vm.matchCase = !vm.matchCase }
            SmallSearchFlagChip("ab", "Whole Word", vm.wholeWord, palette) { vm.wholeWord = !vm.wholeWord }
            SmallSearchFlagChip(".*", "Regex", vm.useRegex, palette) { vm.useRegex = !vm.useRegex }
            SmallSearchFlagChip("AB", "Preserve Case", vm.preserveCase, palette) { vm.preserveCase = !vm.preserveCase }
        }

        // Expandable Glob Filters
        AnimatedVisibility(
            visible = showFilters,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SidebarSearchInput(
                    value = vm.includeGlob,
                    onValueChange = { vm.includeGlob = it },
                    placeholder = "files to include (e.g. *.kt,*.py)",
                    palette = palette,
                    onClear = { vm.includeGlob = "" },
                    testTag = "workspace_search_include_input"
                )
                SidebarSearchInput(
                    value = vm.excludeGlob,
                    onValueChange = { vm.excludeGlob = it },
                    placeholder = "files to exclude (e.g. build/**)",
                    palette = palette,
                    onClear = { vm.excludeGlob = "" },
                    testTag = "workspace_search_exclude_input"
                )
            }
        }

        // Action Buttons: Scan / Replace All / Clear
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = palette.statusBarBg,
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = vm.findQuery.isNotEmpty() && !vm.searchingWorkspace) {
                        vm.searchWorkspace()
                    }
                    .testTag("workspace_search_scan_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (vm.searchingWorkspace) "…" else "Search",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.statusBarText
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = palette.editorBg,
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .border(1.dp, palette.divider, RoundedCornerShape(6.dp))
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = vm.findQuery.isNotEmpty() && !vm.searchingWorkspace) {
                        onRequestReplaceAllConfirm()
                    }
                    .testTag("workspace_search_replace_all_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "Repl All",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.text
                    )
                }
            }
        }

        vm.lastSearchError?.let { err ->
            Text(
                text = err,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (vm.searchingWorkspace) {
            LinearProgressIndicator(
                color = palette.statusBarBg,
                trackColor = palette.divider.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth().height(2.dp)
            )
        }

        // Results summary
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val summary = if (vm.contextSearchHits.isEmpty()) {
                "No results"
            } else {
                "${vm.contextSearchHits.size} hits in ${groupedHits.size} files"
            }
            Text(
                text = summary,
                fontSize = 10.5.sp,
                color = palette.mutedText,
                modifier = Modifier.weight(1f)
            )
            if (vm.contextSearchHits.isNotEmpty()) {
                Text(
                    text = "Clear",
                    fontSize = 10.5.sp,
                    color = palette.statusBarBg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { vm.clearWorkspaceSearch() }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }

        HorizontalDivider(color = palette.divider)

        // Grouped Context Results List
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            groupedHits.forEach { (file, fileHits) ->
                val isCollapsed = collapsedFiles[file.id] == true
                item(key = "hdr_${file.id}") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .background(palette.tabBarBg)
                            .clickable { collapsedFiles[file.id] = !isCollapsed }
                            .padding(horizontal = 4.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = if (isCollapsed) Icons.Default.ChevronRight else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = palette.gutterText,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        FileIconBadge(fileName = file.name, isDirectory = false, size = 13.dp)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = file.name,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.statusBarBg.copy(alpha = 0.2f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "${fileHits.size}",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.statusBarBg
                            )
                        }
                    }
                }
                if (!isCollapsed) {
                    items(
                        items = fileHits,
                        key = { "${it.file.id}_${it.docStartOffset}_${it.lineNo}" }
                    ) { hit ->
                        ContextSearchHitCard(
                            hit = hit,
                            palette = palette,
                            onJump = { vm.openFileAtMatch(hit) },
                            onReplaceOne = { vm.replaceSingleHit(hit) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextSearchHitCard(
    hit: ContextSearchHit,
    palette: CodePalette,
    onJump: () -> Unit,
    onReplaceOne: () -> Unit
) {
    val highlightedLine = remember(hit.line, hit.matchStartInLine, hit.matchLength, palette.activeFindBg) {
        buildAnnotatedString {
            append(hit.line)
            val s = hit.matchStartInLine.coerceIn(0, hit.line.length)
            val e = (s + hit.matchLength).coerceIn(s, hit.line.length)
            if (e > s) {
                addStyle(
                    SpanStyle(
                        background = palette.activeFindBg,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    ),
                    s,
                    e
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(palette.editorBg)
            .border(0.5.dp, palette.divider, RoundedCornerShape(6.dp))
            .clickable(onClick = onJump)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "L${hit.lineNo}:${hit.colNo}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.statusBarBg,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.statusBarBg.copy(alpha = 0.16f))
                    .clickable(onClick = onReplaceOne)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "Replace",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.statusBarBg
                )
            }
        }
        hit.beforeLine?.let { before ->
            Text(
                text = before,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.5.sp,
                color = palette.gutterText.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = highlightedLine,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.5.sp,
            color = palette.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        hit.afterLine?.let { after ->
            Text(
                text = after,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.5.sp,
                color = palette.gutterText.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SidebarSearchInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: CodePalette,
    onClear: () -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.editorBg)
            .border(1.dp, palette.divider, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp)
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    fontSize = 10.5.sp,
                    color = palette.gutterText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.5.sp,
                    color = palette.text
                ),
                cursorBrush = SolidColor(palette.statusBarBg),
                modifier = Modifier.fillMaxWidth().testTag(testTag)
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Default.Close,
                contentDescription = "Clear",
                tint = palette.gutterText,
                modifier = Modifier
                    .size(14.dp)
                    .clickable(onClick = onClear)
            )
        }
    }
}

@Composable
private fun SmallSearchFlagChip(
    label: String,
    desc: String,
    active: Boolean,
    palette: CodePalette,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) palette.statusBarBg.copy(alpha = 0.25f) else palette.editorBg)
            .border(
                1.dp,
                if (active) palette.statusBarBg else palette.divider,
                RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) palette.statusBarBg else palette.mutedText
        )
    }
}

/**
 * Classic VS Code bottom Status Bar showing workspace/git state, search matches,
 * cursor Ln/Col (tap -> Go to Line), selection count, indentation, encoding, EOL, language, wrap, and terminal toggle.
 */
@Composable
fun EditorStatusBar(
    vm: EditorViewModel,
    palette: CodePalette,
    onClickLineCol: () -> Unit,
    onToggleTerminal: () -> Unit,
    onToggleWrap: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (line, col) = vm.cursorLineCol
    val selLen = vm.selectionLength
    val lang = remember(vm.currentFile?.name) {
        vm.currentFile?.let { detectLanguageLabel(it.name) } ?: "No File"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .background(palette.statusBarBg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp)
            .testTag("editor_status_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                Icons.Default.AccountTree,
                contentDescription = "Workspace",
                tint = palette.statusBarText,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = vm.gitStatus,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = palette.statusBarText
            )
        }

        if (vm.contextSearchHits.isNotEmpty()) {
            Text(
                text = "${vm.contextSearchHits.size} hits",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.statusBarText,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onOpenSearch)
                    .padding(horizontal = 3.dp)
            )
        }

        Text(
            text = "Ln $line, Col $col" + if (selLen > 0) " ($selLen sel)" else "",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            color = palette.statusBarText,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable(onClick = onClickLineCol)
                .padding(horizontal = 4.dp, vertical = 2.dp)
        )

        Text(
            text = "Spaces: ${vm.tabSize}",
            fontSize = 10.5.sp,
            color = palette.statusBarText.copy(alpha = 0.92f)
        )
        Text(
            text = vm.encoding,
            fontSize = 10.5.sp,
            color = palette.statusBarText.copy(alpha = 0.92f)
        )
        Text(
            text = vm.eol,
            fontSize = 10.5.sp,
            color = palette.statusBarText.copy(alpha = 0.92f)
        )
        Text(
            text = lang,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.statusBarText
        )
        Text(
            text = if (vm.wordWrap) "Wrap: ON" else "Wrap: OFF",
            fontSize = 10.5.sp,
            color = palette.statusBarText,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable(onClick = onToggleWrap)
                .padding(horizontal = 3.dp, vertical = 2.dp)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable(onClick = onToggleTerminal)
                .padding(horizontal = 3.dp, vertical = 2.dp)
        ) {
            Icon(
                Icons.Default.Terminal,
                contentDescription = "Toggle Terminal",
                tint = palette.statusBarText,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = if (vm.showTerminal) "Hide Term" else "Term",
                fontSize = 10.5.sp,
                color = palette.statusBarText
            )
        }
    }
}

data class PaletteCommand(
    val id: String,
    val title: String,
    val category: String,
    val icon: ImageVector,
    val action: () -> Unit
)

/**
 * VS Code-style searchable Command Palette modal.
 */
@Composable
fun CommandPaletteDialog(
    commands: List<PaletteCommand>,
    palette: CodePalette,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, commands) {
        val q = query.trim()
        if (q.isEmpty()) commands
        else commands.filter {
            it.title.contains(q, ignoreCase = true) || it.category.contains(q, ignoreCase = true)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.sidebarBg,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
                .testTag("editor_command_palette")
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.editorBg)
                        .border(1.dp, palette.statusBarBg, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp)
                ) {
                    Text(
                        text = "> ",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = palette.statusBarBg
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Type a command…",
                                fontSize = 13.sp,
                                color = palette.gutterText
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp,
                                color = palette.text
                            ),
                            cursorBrush = SolidColor(palette.statusBarBg),
                            modifier = Modifier.fillMaxWidth().testTag("command_palette_input")
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close palette", tint = palette.mutedText)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(filtered, key = { it.id }) { cmd ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onDismiss()
                                    cmd.action()
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = cmd.icon,
                                contentDescription = cmd.title,
                                tint = palette.statusBarBg,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = cmd.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.text,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = cmd.category,
                                fontSize = 10.sp,
                                color = palette.mutedText,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(palette.tabBarBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                text = "No matching commands",
                                fontSize = 12.sp,
                                color = palette.gutterText,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReplaceAllConfirmDialog(
    findQuery: String,
    replaceQuery: String,
    hitCount: Int,
    fileCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val details = if (hitCount > 0) {
        "Replace \"$findQuery\" with \"$replaceQuery\" ($hitCount matches across $fileCount files)?"
    } else {
        "Replace all occurrences of \"$findQuery\" with \"$replaceQuery\" across the workspace?"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Replace All in Workspace?") },
        text = { Text(details) },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                onClick = onConfirm
            ) {
                Text("Replace All")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
