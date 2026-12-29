package com.ayan.agent.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayan.agent.ui.theme.JetBrainsMonoFontFamily

/**
 * Compact, spacious 2-tab Bottom Navigation bar for mobile developers:
 * Code | Search.
 */
@Composable
fun EditorBottomNavBar(
    activePage: EditorPage,
    dirtyCount: Int,
    searchHitCount: Int,
    palette: CodePalette,
    onSelectPage: (EditorPage) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.tabBarBg)
            .testTag("editor_bottom_nav")
    ) {
        HorizontalDivider(color = palette.divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomNavItem(
                label = "Code",
                icon = Icons.Default.Code,
                selected = activePage == EditorPage.CODE,
                badgeText = if (dirtyCount > 0) "●" else null,
                badgeColor = Color(0xFFF59E0B),
                palette = palette,
                testTag = "bottom_nav_code",
                modifier = Modifier.weight(1f),
                onClick = { onSelectPage(EditorPage.CODE) }
            )
            BottomNavItem(
                label = "Search",
                icon = Icons.AutoMirrored.Filled.ManageSearch,
                selected = activePage == EditorPage.SEARCH,
                badgeText = if (searchHitCount > 0) searchHitCount.coerceAtMost(99).toString() else null,
                badgeColor = palette.statusBarBg,
                palette = palette,
                testTag = "bottom_nav_search",
                modifier = Modifier.weight(1f),
                onClick = { onSelectPage(EditorPage.SEARCH) }
            )
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badgeText: String?,
    badgeColor: Color,
    palette: CodePalette,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val pillBg by animateColorAsState(
        targetValue = if (selected) palette.statusBarBg.copy(alpha = 0.22f) else Color.Transparent,
        animationSpec = tween(160),
        label = "navPillBg"
    )
    val contentTint by animateColorAsState(
        targetValue = if (selected) palette.statusBarBg else palette.mutedText,
        animationSpec = tween(160),
        label = "navTint"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(pillBg)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 1.dp)
                    .size(21.dp)
            )
            if (!badgeText.isNullOrEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeColor)
                        .padding(horizontal = if (badgeText == "●") 3.dp else 4.dp, vertical = 0.5.dp)
                ) {
                    Text(
                        text = if (badgeText == "●") "" else badgeText,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = if (badgeText == "●") Modifier.size(6.dp) else Modifier
                    )
                }
            }
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = contentTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Full-screen spacious Context Search & Replace page for mobile developers.
 */
@Composable
fun SearchReplaceFullPage(
    vm: EditorViewModel,
    palette: CodePalette,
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
            .fillMaxSize()
            .background(palette.editorBg)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("search_replace_full_page"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ManageSearch,
                contentDescription = null,
                tint = palette.statusBarBg,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Search & Replace",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.text
                )
                Text(
                    text = "${vm.files.size} workspace files indexed",
                    fontSize = 11.sp,
                    color = palette.mutedText
                )
            }
            IconButton(
                onClick = { showFilters = !showFilters },
                modifier = Modifier.testTag("search_page_filters_toggle")
            ) {
                Icon(
                    Icons.Default.Tune,
                    contentDescription = "Include / Exclude Filters",
                    tint = if (showFilters || vm.includeGlob.isNotBlank() || vm.excludeGlob.isNotBlank()) {
                        palette.statusBarBg
                    } else palette.mutedText
                )
            }
        }

        // Inputs Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.sidebarBg,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FullPageSearchField(
                    value = vm.findQuery,
                    onValueChange = {
                        vm.findQuery = it
                        vm.lastSearchError = null
                    },
                    placeholder = "Search text or regex…",
                    leadingIcon = Icons.Default.Search,
                    palette = palette,
                    imeAction = ImeAction.Search,
                    onImeAction = { if (vm.findQuery.isNotEmpty()) vm.searchWorkspace() },
                    onClear = {
                        vm.findQuery = ""
                        vm.clearWorkspaceSearch()
                    },
                    testTag = "search_page_query_input"
                )

                FullPageSearchField(
                    value = vm.replaceQuery,
                    onValueChange = { vm.replaceQuery = it },
                    placeholder = "Replace with… (supports \$1, \$2)",
                    leadingIcon = Icons.Default.FindReplace,
                    palette = palette,
                    imeAction = ImeAction.Done,
                    onImeAction = { if (vm.findQuery.isNotEmpty()) vm.searchWorkspace() },
                    onClear = { vm.replaceQuery = "" },
                    testTag = "search_page_replace_input"
                )

                // Toggle chips: Aa / ab / .* / AB
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PageFlagChip("Aa  Case", vm.matchCase, palette) { vm.matchCase = !vm.matchCase }
                    PageFlagChip("ab  Word", vm.wholeWord, palette) { vm.wholeWord = !vm.wholeWord }
                    PageFlagChip(".*  Regex", vm.useRegex, palette) { vm.useRegex = !vm.useRegex }
                    PageFlagChip("AB  Keep Case", vm.preserveCase, palette) { vm.preserveCase = !vm.preserveCase }
                }

                // Expandable Glob filters
                AnimatedVisibility(
                    visible = showFilters,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FullPageSearchField(
                            value = vm.includeGlob,
                            onValueChange = { vm.includeGlob = it },
                            placeholder = "Include files (e.g. *.kt, *.py)",
                            leadingIcon = Icons.Default.Code,
                            palette = palette,
                            onClear = { vm.includeGlob = "" },
                            testTag = "search_page_include_input"
                        )
                        FullPageSearchField(
                            value = vm.excludeGlob,
                            onValueChange = { vm.excludeGlob = it },
                            placeholder = "Exclude paths (e.g. build/*, *.min.js)",
                            leadingIcon = Icons.Default.Close,
                            palette = palette,
                            onClear = { vm.excludeGlob = "" },
                            testTag = "search_page_exclude_input"
                        )
                    }
                }

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.statusBarBg,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = vm.findQuery.isNotEmpty() && !vm.searchingWorkspace) {
                                vm.searchWorkspace()
                            }
                            .testTag("search_page_scan_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = palette.statusBarText,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (vm.searchingWorkspace) "Searching…" else "Search All",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.statusBarText
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.editorBg,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .border(1.dp, palette.divider, RoundedCornerShape(10.dp))
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = vm.findQuery.isNotEmpty() && !vm.searchingWorkspace) {
                                onRequestReplaceAllConfirm()
                            }
                            .testTag("search_page_replace_all_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.FindReplace,
                                contentDescription = null,
                                tint = palette.text,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Replace All",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.text
                            )
                        }
                    }
                }

                vm.lastSearchError?.let { err ->
                    Text(
                        text = err,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        if (vm.searchingWorkspace) {
            LinearProgressIndicator(
                color = palette.statusBarBg,
                trackColor = palette.divider.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth().height(3.dp)
            )
        }

        // Summary bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val summary = if (vm.contextSearchHits.isEmpty()) {
                if (vm.findQuery.isBlank()) "সার্চ করতে ওপরের ঘরে কিছু লিখুন" else "কোনো ফলাফল পাওয়া যায়নি"
            } else {
                "${vm.contextSearchHits.size} matches in ${groupedHits.size} files"
            }
            Text(
                text = summary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = palette.mutedText,
                modifier = Modifier.weight(1f)
            )
            if (vm.contextSearchHits.isNotEmpty()) {
                Text(
                    text = "Clear",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.statusBarBg,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { vm.clearWorkspaceSearch() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Results list
        if (groupedHits.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.AutoMirrored.Filled.ManageSearch,
                        contentDescription = null,
                        tint = palette.gutterText.copy(alpha = 0.45f),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Context Search & Replace",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.mutedText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "যেকোনো রেজাল্টে ট্যাপ করলে সরাসরি Code পেজে ওই লাইনে চলে যাবে।",
                        fontSize = 12.sp,
                        color = palette.gutterText
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                groupedHits.forEach { (file, fileHits) ->
                    val isCollapsed = collapsedFiles[file.id] == true
                    item(key = "page_hdr_${file.id}") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.tabBarBg)
                                .clickable { collapsedFiles[file.id] = !isCollapsed }
                                .padding(horizontal = 10.dp, vertical = 9.dp)
                        ) {
                            Icon(
                                imageVector = if (isCollapsed) Icons.Default.ChevronRight else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = palette.gutterText,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            FileIconBadge(fileName = file.name, isDirectory = false, size = 16.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = file.path,
                                    fontSize = 10.5.sp,
                                    color = palette.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(palette.statusBarBg.copy(alpha = 0.2f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "${fileHits.size}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.statusBarBg
                                )
                            }
                        }
                    }

                    if (!isCollapsed) {
                        items(
                            items = fileHits,
                            key = { "page_${it.file.id}_${it.docStartOffset}_${it.lineNo}" }
                        ) { hit ->
                            FullPageHitCard(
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
}

@Composable
private fun FullPageHitCard(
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
            .clip(RoundedCornerShape(10.dp))
            .background(palette.sidebarBg)
            .border(1.dp, palette.divider, RoundedCornerShape(10.dp))
            .clickable(onClick = onJump)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Line ${hit.lineNo}, Col ${hit.colNo}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.statusBarBg,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.statusBarBg.copy(alpha = 0.16f))
                    .clickable(onClick = onReplaceOne)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Replace",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.statusBarBg
                )
            }
        }
        hit.beforeLine?.let { before ->
            Text(
                text = before,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.5.sp,
                color = palette.gutterText.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = highlightedLine,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            color = palette.text,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        hit.afterLine?.let { after ->
            Text(
                text = after,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.5.sp,
                color = palette.gutterText.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FullPageSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: ImageVector,
    palette: CodePalette,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: () -> Unit = {},
    onClear: () -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.editorBg)
            .border(1.dp, palette.divider, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp)
    ) {
        Icon(
            leadingIcon,
            contentDescription = null,
            tint = palette.mutedText,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    fontSize = 12.5.sp,
                    color = palette.gutterText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = imeAction),
                keyboardActions = KeyboardActions(onAny = { onImeAction() }),
                textStyle = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 13.sp,
                    color = palette.text
                ),
                cursorBrush = SolidColor(palette.statusBarBg),
                modifier = Modifier.fillMaxWidth().testTag(testTag)
            )
        }
        if (value.isNotEmpty()) {
            IconButton(onClick = onClear) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Clear",
                    tint = palette.gutterText,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PageFlagChip(
    label: String,
    active: Boolean,
    palette: CodePalette,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) palette.statusBarBg.copy(alpha = 0.24f) else palette.editorBg)
            .border(
                1.dp,
                if (active) palette.statusBarBg else palette.divider,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) palette.statusBarBg else palette.mutedText
        )
    }
}

/**
 * Full-screen spacious Integrated Terminal page for mobile developers.
 */
@Composable
fun TerminalFullPage(
    vm: EditorViewModel,
    palette: CodePalette,
    onRunActiveFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    var cmdInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val suggested = vm.suggestedRunCommand()

    LaunchedEffect(vm.terminalLines.size) {
        if (vm.terminalLines.isNotEmpty()) {
            listState.animateScrollToItem(vm.terminalLines.lastIndex)
        }
    }

    val quickCommands = remember(suggested) {
        buildList {
            if (suggested != null) add("Run File" to suggested)
            add("ls -la" to "ls -la")
            add("pwd" to "pwd")
            add("git status" to "git status")
            add("python3 -V" to "python3 --version")
            add("node -v" to "node -v")
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.editorBg)
            .testTag("terminal_full_page")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.tabBarBg)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Terminal,
                contentDescription = null,
                tint = Color(0xFF22C55E),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Terminal",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.text
                )
                Text(
                    text = vm.folderTitle,
                    fontSize = 11.sp,
                    color = palette.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (vm.terminalBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = palette.statusBarBg
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            if (suggested != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF22C55E).copy(alpha = 0.18f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !vm.terminalBusy, onClick = onRunActiveFile)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = "Run active file",
                            tint = Color(0xFF22C55E),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "Run",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF22C55E)
                        )
                    }
                }
            }
            IconButton(
                onClick = { vm.clearTerminal() },
                modifier = Modifier.testTag("terminal_clear_button")
            ) {
                Icon(
                    Icons.Default.DeleteSweep,
                    contentDescription = "Clear terminal",
                    tint = palette.mutedText
                )
            }
        }

        // Quick command chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.sidebarBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            quickCommands.forEach { (label, cmd) ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.editorBg,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .border(1.dp, palette.divider, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !vm.terminalBusy) { vm.runShellCommand(cmd) }
                ) {
                    Text(
                        text = label,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        color = if (label == "Run File") Color(0xFF22C55E) else palette.text,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = palette.divider)

        // Output log
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(palette.editorBg)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (vm.terminalLines.isEmpty()) {
                item {
                    Text(
                        text = "টার্মিনাল প্রস্তুত — নিচে কমান্ড লিখুন অথবা ওপরের Run / Quick Chip চাপুন।",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = palette.gutterText
                    )
                }
            } else {
                items(vm.terminalLines) { line ->
                    val lineColor = when {
                        line.startsWith("$ ") -> palette.typeColor
                        line == "[exit 0]" -> Color(0xFF22C55E)
                        line.startsWith("[exit ") -> MaterialTheme.colorScheme.error
                        line.contains("error:", ignoreCase = true) ||
                            line.contains("exception", ignoreCase = true) -> MaterialTheme.colorScheme.error
                        else -> palette.text
                    }
                    Text(
                        text = line,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = lineColor
                    )
                }
            }
        }

        HorizontalDivider(color = palette.divider)

        // Command Input bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.tabBarBg)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = "$ ",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF22C55E)
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (cmdInput.isEmpty()) {
                    Text(
                        text = "Enter shell command…",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        color = palette.gutterText
                    )
                }
                BasicTextField(
                    value = cmdInput,
                    onValueChange = { cmdInput = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (!vm.terminalBusy && cmdInput.isNotBlank()) {
                            vm.runShellCommand(cmdInput)
                            cmdInput = ""
                        }
                    }),
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.5.sp,
                        color = palette.text
                    ),
                    cursorBrush = SolidColor(palette.statusBarBg),
                    modifier = Modifier.fillMaxWidth().testTag("terminal_command_input")
                )
            }
            IconButton(
                onClick = {
                    vm.runShellCommand(cmdInput)
                    cmdInput = ""
                },
                enabled = !vm.terminalBusy && cmdInput.isNotBlank(),
                modifier = Modifier.testTag("terminal_send_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Run command",
                    tint = if (!vm.terminalBusy && cmdInput.isNotBlank()) palette.statusBarBg else palette.gutterText
                )
            }
        }
    }
}
