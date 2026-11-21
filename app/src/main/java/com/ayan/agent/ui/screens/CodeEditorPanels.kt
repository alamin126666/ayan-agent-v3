package com.ayan.agent.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun fileExtensionBadgeColor(fileName: String): Color =
    when (fileName.substringAfterLast('.', "").lowercase()) {
        "kt", "kts" -> Color(0xFFA855F7)
        "py" -> Color(0xFF3B82F6)
        "js", "mjs" -> Color(0xFFEAB308)
        "ts", "tsx" -> Color(0xFF0EA5E9)
        "html", "htm" -> Color(0xFFF97316)
        "css", "scss" -> Color(0xFF06B6D4)
        "json" -> Color(0xFF22C55E)
        "java" -> Color(0xFFEF4444)
        "sh", "bash" -> Color(0xFF10B981)
        "md" -> Color(0xFF94A3B8)
        else -> Color(0xFF8B5CF6)
    }

@Composable
fun LeftFileTreePanel(
    vm: EditorViewModel,
    palette: CodePalette,
    width: Dp,
    nameQuery: String,
    onNameQueryChange: (String) -> Unit,
    onNewFile: (EditorFile?) -> Unit,
    onNewFolder: (EditorFile?) -> Unit,
    onRename: (EditorFile) -> Unit,
    onDelete: (EditorFile) -> Unit
) {
    Column(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .background(palette.sidebarBg)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag("editor_left_file_tree")
    ) {
        // Explorer Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "EXPLORER",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                ),
                color = palette.mutedText,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { onNewFile(null) },
                modifier = Modifier
                    .size(28.dp)
                    .testTag("editor_new_file_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.NoteAdd,
                    contentDescription = "New File",
                    tint = palette.text,
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = { onNewFolder(null) },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    Icons.Default.CreateNewFolder,
                    contentDescription = "New Folder",
                    tint = palette.text,
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = { vm.loadTree() },
                modifier = Modifier
                    .size(28.dp)
                    .testTag("editor_refresh_tree_button")
            ) {
                val refreshRot = if (vm.treeLoading) {
                    val inf = rememberInfiniteTransition(label = "treeRefreshSpin")
                    val rot by inf.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
                        label = "treeRefreshRot"
                    )
                    rot
                } else 0f
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Refresh",
                    tint = if (vm.treeLoading) palette.statusBarBg else palette.text,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = refreshRot }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Compact search filter inside Explorer
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(palette.editorBg)
                .border(1.dp, palette.divider, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (nameQuery.isEmpty()) {
                    Text(
                        text = "Filter files…",
                        fontSize = 11.sp,
                        color = palette.gutterText
                    )
                }
                BasicTextField(
                    value = nameQuery,
                    onValueChange = onNameQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 12.sp, color = palette.text),
                    cursorBrush = SolidColor(palette.statusBarBg),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (nameQuery.isNotEmpty()) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Clear filter",
                    tint = palette.gutterText,
                    modifier = Modifier
                        .size(14.dp)
                        .clickable { onNameQueryChange("") }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        val visibleTree by remember(nameQuery, vm.treeVersion) {
            derivedStateOf { vm.visibleTreeEntries(nameQuery) }
        }
        var activeMenuEntryId by remember { mutableStateOf<String?>(null) }

        val sidebarState = when {
            vm.treeLoading && visibleTree.isEmpty() -> 0
            visibleTree.isEmpty() -> 1
            else -> 2
        }

        AnimatedContent(
            targetState = sidebarState,
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(110)) },
            label = "sidebarTreeReveal",
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { state ->
            when (state) {
                0 -> SidebarTreeLoadingView(palette = palette)
                1 -> Box(
                    modifier = Modifier.fillMaxHeight().fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(
                            Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = palette.gutterText.copy(alpha = 0.65f),
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = if (nameQuery.isNotBlank()) "কোনো মিল পাওয়া যায়নি" else "কোনো ফাইল নেই",
                            fontSize = 11.5.sp,
                            color = palette.gutterText
                        )
                    }
                }
                else -> Column(modifier = Modifier.fillMaxHeight().fillMaxWidth()) {
                    AnimatedVisibility(visible = vm.treeLoading) {
                        LinearProgressIndicator(
                            color = palette.statusBarBg,
                            trackColor = palette.divider.copy(alpha = 0.4f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .padding(bottom = 2.dp)
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                items(
                    items = visibleTree,
                    key = { it.id },
                    contentType = { if (it.isDirectory) 0 else 1 }
                ) { entry ->
                    val isSelected = vm.currentFile?.id == entry.id
                    val isExpanded = vm.expandedFolders[entry.path] == true
                    val isDirty = vm.isFileDirty(entry.id)
                    val rowBg = if (isSelected) palette.selectedItemBg else Color.Transparent

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(rowBg)
                            .clickable {
                                if (entry.isDirectory) vm.toggleFolder(entry)
                                else vm.openFile(entry)
                            }
                            .padding(
                                start = (4 + entry.depth.coerceAtMost(5) * 10).dp,
                                end = 2.dp,
                                top = 6.dp,
                                bottom = 6.dp
                            )
                    ) {
                        if (entry.isDirectory) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = palette.gutterText,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.FolderOpen else Icons.Default.Folder,
                                contentDescription = null,
                                tint = Color(0xFFEAB308),
                                modifier = Modifier.size(15.dp)
                            )
                        } else {
                            FileIconBadge(
                                fileName = entry.name,
                                isDirectory = false,
                                size = 15.dp
                            )
                        }
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isDirty) "• ${entry.name}" else entry.name,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected || entry.isDirectory) FontWeight.Medium else FontWeight.Normal,
                            color = if (isSelected) palette.selectedItemText else palette.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box {
                            IconButton(
                                onClick = { activeMenuEntryId = entry.id },
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(
                                    Icons.Default.MoreVert,
                                    contentDescription = "File options",
                                    tint = palette.gutterText,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            if (activeMenuEntryId == entry.id) {
                                DropdownMenu(
                                    expanded = true,
                                    onDismissRequest = { activeMenuEntryId = null }
                                ) {
                                    if (entry.isDirectory) {
                                        DropdownMenuItem(
                                            text = { Text("New File Here") },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.NoteAdd, null) },
                                            onClick = {
                                                activeMenuEntryId = null
                                                onNewFile(entry)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("New Subfolder") },
                                            leadingIcon = { Icon(Icons.Default.CreateNewFolder, null) },
                                            onClick = {
                                                activeMenuEntryId = null
                                                onNewFolder(entry)
                                            }
                                        )
                                    } else {
                                        DropdownMenuItem(
                                            text = { Text("Duplicate") },
                                            leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                            onClick = {
                                                activeMenuEntryId = null
                                                vm.duplicateFile(entry)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Rename / Modify") },
                                        leadingIcon = { Icon(Icons.Default.Edit, null) },
                                        onClick = {
                                            activeMenuEntryId = null
                                            onRename(entry)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Delete,
                                                null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            activeMenuEntryId = null
                                            onDelete(entry)
                                        }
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
}

private val SIDEBAR_SKELETON_ROWS = listOf(
    Triple(0, true, 0.56f),
    Triple(1, true, 0.48f),
    Triple(2, false, 0.68f),
    Triple(2, false, 0.54f),
    Triple(1, false, 0.62f),
    Triple(0, true, 0.50f),
    Triple(1, false, 0.72f),
    Triple(0, false, 0.44f)
)

@Composable
private fun SidebarTreeLoadingView(palette: CodePalette) {
    val infinite = rememberInfiniteTransition(label = "sidebarLoader")
    val ringRot by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "sidebarRingRot"
    )
    val pulseAlpha by infinite.animateFloat(
        initialValue = 0.48f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(tween(680), RepeatMode.Reverse),
        label = "sidebarPulseAlpha"
    )
    val primary = palette.statusBarBg

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .padding(top = 6.dp)
            .testTag("editor_sidebar_loading"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(primary.copy(alpha = 0.12f))
                .padding(horizontal = 8.dp, vertical = 7.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer { rotationZ = ringRot }
            ) {
                val stroke = 2.2.dp.toPx()
                drawArc(
                    color = primary.copy(alpha = 0.22f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = stroke)
                )
                drawArc(
                    color = primary,
                    startAngle = 0f,
                    sweepAngle = 140f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Text(
                text = "ফাইল স্ক্যান হচ্ছে…",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = pulseAlpha }
        ) {
            SIDEBAR_SKELETON_ROWS.forEach { (depth, isFolder, widthFraction) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = (4 + depth * 10).dp, top = 2.dp, bottom = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isFolder) 12.dp else 9.dp)
                            .clip(RoundedCornerShape(if (isFolder) 3.dp else 5.dp))
                            .background(
                                if (isFolder) Color(0xFFEAB308).copy(alpha = 0.55f)
                                else primary.copy(alpha = 0.45f)
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(widthFraction)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(palette.gutterText.copy(alpha = 0.22f))
                    )
                }
            }
        }
    }
}

@Composable
fun IntegratedTerminalPanel(
    visible: Boolean,
    vm: EditorViewModel,
    palette: CodePalette,
    onClose: () -> Unit
) {
    var cmdInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(vm.terminalLines.size) {
        if (vm.terminalLines.isNotEmpty()) {
            listState.animateScrollToItem(vm.terminalLines.lastIndex)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(spring()) + fadeIn(),
        exit = shrinkVertically(spring()) + fadeOut()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .background(palette.sidebarBg)
        ) {
            HorizontalDivider(color = palette.divider)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.tabBarBg)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Terminal,
                    contentDescription = null,
                    tint = palette.mutedText,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "TERMINAL",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.text,
                    modifier = Modifier.weight(1f)
                )
                if (vm.terminalBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = palette.statusBarBg
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                TextButton(
                    onClick = { vm.clearTerminal() },
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("Clear", fontSize = 11.sp, color = palette.mutedText)
                }
                IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close terminal", tint = palette.text, modifier = Modifier.size(15.dp))
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(palette.editorBg)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                if (vm.terminalLines.isEmpty()) {
                    item {
                        Text(
                            text = "টার্মিনাল প্রস্তুত — নিচে কমান্ড লিখুন অথবা ওপরের Run বাটন চাপুন।",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = palette.gutterText
                        )
                    }
                } else {
                    items(vm.terminalLines) { line ->
                        Text(
                            text = line,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = if (line.startsWith("$ ")) palette.typeColor else palette.text
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.tabBarBg)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "$ ",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = palette.typeColor
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (cmdInput.isEmpty()) {
                        Text(
                            text = "command (e.g. python3 main.py, git status)…",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = palette.gutterText
                        )
                    }
                    BasicTextField(
                        value = cmdInput,
                        onValueChange = { cmdInput = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = palette.text
                        ),
                        cursorBrush = SolidColor(palette.statusBarBg),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                IconButton(
                    onClick = {
                        vm.runShellCommand(cmdInput)
                        cmdInput = ""
                    },
                    enabled = !vm.terminalBusy && cmdInput.isNotBlank(),
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Run command",
                        tint = palette.statusBarBg,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun CodeEditorDialogs(
    createIsDir: Boolean?,
    createInput: String,
    onCreateInputChange: (String) -> Unit,
    onConfirmCreate: () -> Unit,
    onDismissCreate: () -> Unit,
    renameTarget: EditorFile?,
    renameInput: String,
    onRenameInputChange: (String) -> Unit,
    onConfirmRename: () -> Unit,
    onDismissRename: () -> Unit,
    deleteTarget: EditorFile?,
    onConfirmDelete: () -> Unit,
    onDismissDelete: () -> Unit,
    showGoToLine: Boolean,
    goToLineInput: String,
    onGoToLineInputChange: (String) -> Unit,
    onConfirmGoToLine: () -> Unit,
    onDismissGoToLine: () -> Unit
) {
    if (createIsDir != null) {
        val isDir = createIsDir == true
        AlertDialog(
            onDismissRequest = onDismissCreate,
            title = { Text(if (isDir) "নতুন ফোল্ডার" else "নতুন ফাইল") },
            text = {
                OutlinedTextField(
                    value = createInput,
                    onValueChange = onCreateInputChange,
                    label = { Text(if (isDir) "Folder name" else "File name (e.g. app.py)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = { Button(onClick = onConfirmCreate) { Text("Create") } },
            dismissButton = { TextButton(onClick = onDismissCreate) { Text("Cancel") } }
        )
    }

    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = onDismissRename,
            title = { Text("Modify / Rename") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = onRenameInputChange,
                    label = { Text("নতুন নাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = { Button(onClick = onConfirmRename) { Text("Save") } },
            dismissButton = { TextButton(onClick = onDismissRename) { Text("Cancel") } }
        )
    }

    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = onDismissDelete,
            title = { Text("ডিলিট করবেন?") },
            text = { Text("“${deleteTarget.name}” স্থায়ীভাবে মুছে ফেলা হবে।") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = onConfirmDelete
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = onDismissDelete) { Text("Cancel") } }
        )
    }

    if (showGoToLine) {
        AlertDialog(
            onDismissRequest = onDismissGoToLine,
            title = { Text("Go to Line") },
            text = {
                OutlinedTextField(
                    value = goToLineInput,
                    onValueChange = { ch -> onGoToLineInputChange(ch.filter { it.isDigit() }) },
                    label = { Text("Line number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = { Button(onClick = onConfirmGoToLine) { Text("Go") } },
            dismissButton = { TextButton(onClick = onDismissGoToLine) { Text("Cancel") } }
        )
    }
}
