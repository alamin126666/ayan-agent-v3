package com.ayan.agent.mtmanager

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ayan.agent.ui.screens.CodeSyntaxVisualTransformation
import com.ayan.agent.ui.screens.codePaletteFromTheme
import com.ayan.agent.ui.screens.detectLanguageLabel
import com.ayan.agent.ui.theme.JetBrainsMonoFontFamily
import com.ayan.agent.ui.theme.LocalAppDarkTheme
import java.io.File
import java.util.Locale

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
fun MtTextEditorDialog(
    state: MtViewerState.TextEditor,
    onSave: (String) -> Unit,
    onClose: () -> Unit
) {
    var content by remember(state) { mutableStateOf(state.initialContent) }
    var savedBaseline by remember(state) { mutableStateOf(state.initialContent) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var matchCase by remember { mutableStateOf(false) }

    val isDirty = content != savedBaseline
    val isDark = LocalAppDarkTheme.current
    val palette = codePaletteFromTheme(MaterialTheme.colorScheme, isDark)
    val ext = state.title.substringAfterLast('.', "")
    val lineCount = remember(content) { content.count { it == '\n' } + 1 }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Surface(
            color = palette.editorBg,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.tabBarBg)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("mt_editor_close")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.text)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isDirty) "${state.title} *" else state.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${detectLanguageLabel(state.title)} • $lineCount lines • UTF-8",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.mutedText,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = { showFindBar = !showFindBar }) {
                        Icon(Icons.Default.FindReplace, contentDescription = "Find & Replace", tint = palette.text)
                    }
                    if (!state.readOnly) {
                        IconButton(
                            onClick = {
                                onSave(content)
                                savedBaseline = content
                            },
                            modifier = Modifier.testTag("mt_editor_save")
                        ) {
                            Icon(
                                Icons.Default.Save,
                                contentDescription = "Save",
                                tint = if (isDirty) MaterialTheme.colorScheme.primary else palette.mutedText
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showFindBar) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.sidebarBg)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = findQuery,
                                onValueChange = { findQuery = it },
                                placeholder = { Text("খুঁজুন…") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = replaceQuery,
                                onValueChange = { replaceQuery = it },
                                placeholder = { Text("বদলে দিন…") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = matchCase,
                                onClick = { matchCase = !matchCase },
                                label = { Text("Aa") }
                            )
                            val hitCount = remember(content, findQuery, matchCase) {
                                if (findQuery.isEmpty()) 0 else {
                                    var c = 0
                                    var idx = 0
                                    while (true) {
                                        val f = content.indexOf(findQuery, idx, ignoreCase = !matchCase)
                                        if (f < 0) break
                                        c++
                                        idx = f + findQuery.length
                                    }
                                    c
                                }
                            }
                            Text(
                                text = "$hitCount matches",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.mutedText,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                enabled = findQuery.isNotEmpty() && hitCount > 0 && !state.readOnly,
                                onClick = {
                                    content = content.replace(findQuery, replaceQuery, ignoreCase = !matchCase)
                                }
                            ) {
                                Text("Replace All")
                            }
                        }
                    }
                }

                HorizontalDivider(color = palette.divider)

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp)
                ) {
                    val gutterText = remember(lineCount) {
                        (1..lineCount).joinToString("\n")
                    }
                    Text(
                        text = gutterText,
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 19.sp,
                            color = palette.gutterText
                        ),
                        modifier = Modifier
                            .background(palette.gutterBg)
                            .padding(horizontal = 8.dp)
                    )
                    BasicTextField(
                        value = content,
                        onValueChange = { if (!state.readOnly) content = it },
                        readOnly = state.readOnly,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 19.sp,
                            color = palette.text
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        visualTransformation = remember(palette, ext) {
                            CodeSyntaxVisualTransformation(palette, ext)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp)
                            .testTag("mt_editor_textfield")
                    )
                }
            }
        }
    }
}

@Composable
fun MtHexEditorDialog(
    state: MtViewerState.HexEditor,
    onNavigateOffset: (File, Long) -> Unit,
    onPatchByte: (File, Long, Byte, Long) -> Unit,
    onSearch: (File, String, Boolean, Long) -> Unit,
    onClose: () -> Unit
) {
    val window = state.window
    var jumpInput by remember { mutableStateOf("") }
    var searchInput by remember { mutableStateOf("") }
    var searchAsHex by remember { mutableStateOf(true) }
    var editingByteOffset by remember { mutableStateOf<Long?>(null) }
    var editingByteHex by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Hex")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hex Editor: ${window.file.name}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Offset 0x${window.offset.toString(16).uppercase(Locale.US)} / ${MtManagerEngine.formatSize(window.totalLength)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        enabled = window.offset > 0,
                        onClick = { onNavigateOffset(window.file, (window.offset - 512L).coerceAtLeast(0L)) }
                    ) { Text("Prev") }
                    Spacer(modifier = Modifier.width(6.dp))
                    OutlinedButton(
                        enabled = window.offset + 512L < window.totalLength,
                        onClick = { onNavigateOffset(window.file, window.offset + 512L) }
                    ) { Text("Next") }
                }

                // Jump + Search controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = jumpInput,
                        onValueChange = { jumpInput = it },
                        placeholder = { Text("Offset (hex e.g. 200)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        val off = jumpInput.trim().removePrefix("0x").toLongOrNull(16)
                            ?: jumpInput.trim().toLongOrNull()
                        if (off != null) onNavigateOffset(window.file, (off / 16L) * 16L)
                    }) { Text("Go") }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchInput,
                        onValueChange = { searchInput = it },
                        placeholder = { Text(if (searchAsHex) "Hex (e.g. 50 4B 03 04)" else "ASCII text") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = searchAsHex,
                        onClick = { searchAsHex = !searchAsHex },
                        label = { Text(if (searchAsHex) "HEX" else "TXT") }
                    )
                    IconButton(onClick = {
                        onSearch(window.file, searchInput, searchAsHex, window.offset + 1L)
                    }) {
                        Icon(Icons.Default.Search, contentDescription = "Search Hex")
                    }
                }

                HorizontalDivider()

                val rows = remember(window) {
                    val count = (window.bytes.size + 15) / 16
                    (0 until count).map { r -> r * 16 }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(rows) { startIdx ->
                        val rowOffset = window.offset + startIdx
                        val endIdx = minOf(startIdx + 16, window.bytes.size)
                        val rowBytes = window.bytes.slice(startIdx until endIdx)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "%08X:".format(rowOffset),
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.width(74.dp)
                            )
                            rowBytes.forEachIndexed { col, b ->
                                val byteIndex = startIdx + col
                                val highlighted = state.highlightedByteIndex == byteIndex
                                val hexStr = "%02X".format(b)
                                Text(
                                    text = hexStr,
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal,
                                        color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(
                                            if (highlighted) MaterialTheme.colorScheme.primaryContainer
                                            else Color.Transparent
                                        )
                                        .clickable {
                                            editingByteOffset = rowOffset + col
                                            editingByteHex = hexStr
                                        }
                                        .padding(horizontal = 3.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            val ascii = rowBytes.map { byte ->
                                val ch = byte.toInt() and 0xFF
                                if (ch in 32..126) ch.toChar() else '.'
                            }.joinToString("")
                            Text(
                                text = "|$ascii|",
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    if (editingByteOffset != null) {
        val targetOff = editingByteOffset!!
        AlertDialog(
            onDismissRequest = { editingByteOffset = null },
            title = { Text("Edit Byte @ 0x${targetOff.toString(16).uppercase(Locale.US)}") },
            text = {
                OutlinedTextField(
                    value = editingByteHex,
                    onValueChange = { editingByteHex = it.take(2).uppercase(Locale.US) },
                    label = { Text("Hex (00 - FF)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = editingByteHex.trim().toIntOrNull(16)
                    if (parsed != null && parsed in 0..255) {
                        onPatchByte(window.file, targetOff, parsed.toByte(), window.offset)
                        editingByteOffset = null
                    }
                }) { Text("Save Byte") }
            },
            dismissButton = {
                TextButton(onClick = { editingByteOffset = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun MtTextDiffDialog(
    state: MtViewerState.TextDiff,
    onClose: () -> Unit
) {
    val addedCount = remember(state) { state.lines.count { it.op == MtDiffOp.ADDED } }
    val removedCount = remember(state) { state.lines.count { it.op == MtDiffOp.REMOVED } }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Diff")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${state.leftTitle} ↔ ${state.rightTitle}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "+$addedCount added • -$removedCount removed",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                HorizontalDivider()
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    itemsIndexed(state.lines) { _, line ->
                        val bg = when (line.op) {
                            MtDiffOp.ADDED -> Color(0xFF16A34A).copy(alpha = 0.16f)
                            MtDiffOp.REMOVED -> Color(0xFFDC2626).copy(alpha = 0.16f)
                            MtDiffOp.SAME -> Color.Transparent
                        }
                        val prefix = when (line.op) {
                            MtDiffOp.ADDED -> "+"
                            MtDiffOp.REMOVED -> "-"
                            MtDiffOp.SAME -> " "
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${line.leftLineNum?.toString()?.padStart(3) ?: "   "} ${line.rightLineNum?.toString()?.padStart(3) ?: "   "} $prefix ",
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                            Text(
                                text = line.text,
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MtApkInspectorDialog(
    info: MtApkInfo,
    onBrowseArchive: (File) -> Unit,
    onExtractArchive: (File) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var showPermissions by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onClose,
        icon = {
            Icon(
                Icons.Default.Android,
                contentDescription = null,
                tint = Color(0xFF22C55E),
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Column {
                Text(info.appLabel, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = info.versionName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ApkMetaRow("Package name", info.packageName)
                ApkMetaRow("Version code", info.versionCode.toString())
                ApkMetaRow("File size", MtManagerEngine.formatSize(info.fileSize))
                ApkMetaRow("SDK (min/target)", "${info.minSdk} / ${info.targetSdk}")
                ApkMetaRow("Signature", info.signatureScheme)
                ApkMetaRow("DEX / Entries", "${info.dexCount} dex • ${info.totalEntries} files")
                if (info.nativeAbis.isNotEmpty()) {
                    ApkMetaRow("ABIs", info.nativeAbis.joinToString(", "))
                }
                ApkMetaRow(
                    "Components",
                    "${info.activitiesCount} act • ${info.servicesCount} svc • ${info.receiversCount} rcv"
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { copyToClipboard(context, "Cert SHA-256", info.certSha256) }
                ) {
                    Text(
                        text = "Cert SHA-256: ${info.certSha256.take(28)}…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy SHA-256", modifier = Modifier.size(14.dp))
                }
                if (info.permissions.isNotEmpty()) {
                    TextButton(onClick = { showPermissions = !showPermissions }) {
                        Text(if (showPermissions) "Hide Permissions (${info.permissions.size})" else "Show Permissions (${info.permissions.size})")
                    }
                    AnimatedVisibility(visible = showPermissions) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            info.permissions.take(40).forEach { perm ->
                                Text(
                                    text = "• ${perm.removePrefix("android.permission.")}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    onClose()
                    onExtractArchive(info.apkFile)
                }) {
                    Icon(Icons.Default.Unarchive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("EXTRACT")
                }
                Button(onClick = {
                    onClose()
                    onBrowseArchive(info.apkFile)
                }) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("VIEW")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text("Close") }
        }
    )
}

@Composable
private fun ApkMetaRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(108.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun MtPropertiesAndChmodDialog(
    props: MtFileProperties,
    onApplyChmod: (MtFileItem, String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var octal by remember(props) { mutableStateOf(props.octalPermissions) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(props.item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ApkMetaRow("Path", props.item.fullPath)
                ApkMetaRow(
                    "Size",
                    if (props.item.isDirectory) "${props.childItemsCount ?: 0} items"
                    else MtManagerEngine.formatSize(props.item.size)
                )
                ApkMetaRow("Modified", MtManagerEngine.formatTimestamp(props.item.lastModified))
                ApkMetaRow("Permissions", "${props.rwxPermissions} (${props.octalPermissions})")

                if (!props.item.isDirectory) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("Checksums (Tap to copy)", style = MaterialTheme.typography.labelMedium)
                    HashRow("CRC32", props.crc32) { copyToClipboard(context, "CRC32", props.crc32) }
                    HashRow("MD5", props.md5) { copyToClipboard(context, "MD5", props.md5) }
                    HashRow("SHA-1", props.sha1) { copyToClipboard(context, "SHA-1", props.sha1) }
                    HashRow("SHA-256", props.sha256) { copyToClipboard(context, "SHA-256", props.sha256) }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("chmod Permissions", style = MaterialTheme.typography.labelMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = octal,
                        onValueChange = { octal = it.filter { c -> c in '0'..'7' }.take(3) },
                        label = { Text("Mode (e.g. 755)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = octal.length == 3,
                        onClick = { onApplyChmod(props.item, octal) }
                    ) { Text("Apply") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text("Done") }
        }
    )
}

@Composable
private fun HashRow(label: String, hash: String, onCopy: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onCopy)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(62.dp))
        Text(
            text = hash,
            style = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(Icons.Default.ContentCopy, contentDescription = "Copy $label", modifier = Modifier.size(13.dp))
    }
}

@Composable
fun MtBatchRenameDialog(
    items: List<MtFileItem>,
    onApply: (List<MtBatchRenamePreview>) -> Unit,
    onDismiss: () -> Unit
) {
    var find by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf("") }
    var prefix by remember { mutableStateOf("") }
    var suffix by remember { mutableStateOf("") }
    var useRegex by remember { mutableStateOf(false) }
    var ignoreCase by remember { mutableStateOf(true) }

    val previews = remember(items, find, replace, prefix, suffix, useRegex, ignoreCase) {
        MtManagerEngine.previewBatchRename(items, find, replace, prefix, suffix, useRegex, ignoreCase)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Batch Rename (${items.size})") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 390.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = find, onValueChange = { find = it }, label = { Text("Find") }, singleLine = true)
                OutlinedTextField(value = replace, onValueChange = { replace = it }, label = { Text("Replace") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = prefix, onValueChange = { prefix = it }, label = { Text("Prefix") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = suffix, onValueChange = { suffix = it }, label = { Text("Suffix") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = useRegex, onCheckedChange = { useRegex = it })
                    Text("Regex", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.width(10.dp))
                    Checkbox(checked = ignoreCase, onCheckedChange = { ignoreCase = it })
                    Text("Ignore case", style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
                Text("Preview:", style = MaterialTheme.typography.labelSmall)
                previews.take(15).forEach { p ->
                    Text(
                        text = "${p.oldName} → ${p.newName}${if (p.conflict) " (Conflict!)" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            p.conflict -> MaterialTheme.colorScheme.error
                            p.changed -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = previews.any { it.changed && !it.conflict },
                onClick = { onApply(previews); onDismiss() }
            ) { Text("Rename All") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun MtImagePreviewDialog(
    state: MtViewerState.ImageViewer,
    onClose: () -> Unit
) {
    val bmp = remember(state.file) {
        runCatching { BitmapFactory.decodeFile(state.file.absolutePath) }.getOrNull()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(state.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = state.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Text(
                        text = "${bmp.width} × ${bmp.height} • ${MtManagerEngine.formatSize(state.file.length())}",
                        style = MaterialTheme.typography.labelSmall
                    )
                } else {
                    Text("ছবিটি ডিকোড করা যায়নি", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text("Close") }
        }
    )
}
