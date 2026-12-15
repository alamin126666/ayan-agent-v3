package com.ayan.agent.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.ayan.agent.data.FileSearchAndCreationHelper
import com.ayan.agent.data.FolderSearchMatch
import com.ayan.agent.data.TermuxBootstrap
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

enum class CustomPickerMode { FILE, FOLDER }

private fun hasStorageReadAccess(context: Context): Boolean = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }
} catch (_: Exception) {
    false
}

private fun formatFileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
}

private fun isImageFileName(name: String): Boolean {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
}

private fun resolvePathCaseInsensitive(rawPath: String): File? {
    val clean = rawPath.trim()
    if (!clean.startsWith("/")) return null
    val exact = File(clean)
    if (exact.exists()) return exact
    val segments = clean.split('/').filter { it.isNotEmpty() }
    var cur = File("/")
    for (seg in segments) {
        val direct = File(cur, seg)
        if (direct.exists()) {
            cur = direct
            continue
        }
        val match = runCatching { cur.listFiles() }.getOrNull()
            ?.firstOrNull { it.name.equals(seg, ignoreCase = true) }
            ?: return null
        cur = match
    }
    return cur.takeIf { it.exists() }
}

@Composable
fun CustomFilePickerDialog(
    mode: CustomPickerMode,
    initialPath: String? = null,
    onPickFolder: (File) -> Unit = {},
    onPickFile: (File) -> Unit = {},
    onOpenSystemPicker: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sdcardDir = remember { Environment.getExternalStorageDirectory() }
    val termuxHome = remember {
        TermuxBootstrap.homeDir(context.filesDir).apply { mkdirs() }
    }
    val appFilesDir = remember { context.filesDir }

    var refreshTick by remember { mutableIntStateOf(0) }
    var storageAccessGranted by remember(refreshTick) { mutableStateOf(hasStorageReadAccess(context)) }

    val startDir = remember(initialPath) {
        val candidate = initialPath?.let { File(it) }
        when {
            candidate != null && candidate.exists() && candidate.isDirectory -> candidate
            hasStorageReadAccess(context) && sdcardDir.exists() -> sdcardDir
            else -> termuxHome
        }
    }

    var currentDir by remember { mutableStateOf(startDir) }
    var filterText by remember { mutableStateOf("") }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var newFolderError by remember { mutableStateOf<String?>(null) }
    var newFolderNeedsPermission by remember { mutableStateOf(false) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    var recursiveMatches by remember { mutableStateOf<List<FolderSearchMatch>>(emptyList()) }
    var searchingRecursive by remember { mutableStateOf(false) }

    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshTick++
        storageAccessGranted = hasStorageReadAccess(context)
        newFolderError = null
        newFolderNeedsPermission = false
    }
    val legacyPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshTick++
        storageAccessGranted = hasStorageReadAccess(context)
        newFolderError = null
        newFolderNeedsPermission = false
    }

    fun requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            settingsLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
            )
        } else {
            legacyPermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    val directEntries = remember(currentDir, filterText, refreshTick) {
        val raw = runCatching { currentDir.listFiles()?.toList() }.getOrNull().orEmpty()
        val query = filterText.trim()
        raw
            .filter { item ->
                val matchesMode = mode == CustomPickerMode.FILE || item.isDirectory
                val matchesSearch = query.isEmpty() ||
                    FileSearchAndCreationHelper.scoreNameMatch(item.name, query) > 0
                matchesMode && matchesSearch
            }
            .sortedWith(
                compareByDescending<File> { it.isDirectory }
                    .thenByDescending {
                        if (query.isEmpty()) 0
                        else FileSearchAndCreationHelper.scoreNameMatch(it.name, query)
                    }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
            )
    }

    val directJumpTarget = remember(filterText, refreshTick) {
        val q = filterText.trim()
        if (q.startsWith("/")) resolvePathCaseInsensitive(q) else null
    }

    LaunchedEffect(currentDir, filterText, refreshTick, storageAccessGranted) {
        val query = filterText.trim()
        if (query.length < 2 || query.startsWith("/")) {
            recursiveMatches = emptyList()
            searchingRecursive = false
            return@LaunchedEffect
        }
        searchingRecursive = true
        delay(160L)
        val matches = withContext(Dispatchers.IO) {
            val includeFiles = mode == CustomPickerMode.FILE
            val primary = FileSearchAndCreationHelper.searchRecursiveCaseInsensitive(
                rootDir = currentDir,
                query = query,
                includeFiles = includeFiles,
                includeDirs = true,
                maxDepth = 5,
                maxResults = 100
            ).filter { it.file.parentFile?.absolutePath != currentDir.absolutePath }

            val combined = primary.toMutableList()
            val seen = combined.mapTo(HashSet()) { it.file.absolutePath }

            // Also scan Internal Storage (/sdcard) and Termux Home when searching from another folder
            // so users find matching folders like WINGO / wingo immediately regardless of starting dir.
            val extraRoots = buildList {
                if (storageAccessGranted && sdcardDir.exists() &&
                    !currentDir.absolutePath.startsWith(sdcardDir.absolutePath)
                ) {
                    add("Internal Storage" to sdcardDir)
                }
                if (termuxHome.exists() && !currentDir.absolutePath.startsWith(termuxHome.absolutePath)) {
                    add("Termux Home" to termuxHome)
                }
            }
            for ((label, root) in extraRoots) {
                if (combined.size >= 100) break
                val extra = FileSearchAndCreationHelper.searchRecursiveCaseInsensitive(
                    rootDir = root,
                    query = query,
                    includeFiles = includeFiles,
                    includeDirs = true,
                    maxDepth = 4,
                    maxResults = 40
                )
                for (m in extra) {
                    if (seen.add(m.file.absolutePath)) {
                        combined.add(m.copy(relativePath = "$label/${m.relativePath}"))
                        if (combined.size >= 100) break
                    }
                }
            }
            combined
        }
        recursiveMatches = matches
        searchingRecursive = false
    }

    val canReadCurrent = remember(currentDir, refreshTick) {
        runCatching { currentDir.exists() && currentDir.canRead() }.getOrDefault(false)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .heightIn(max = 700.dp)
                .padding(vertical = 16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (mode == CustomPickerMode.FOLDER) Icons.Default.FolderOpen
                        else Icons.AutoMirrored.Filled.InsertDriveFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (mode == CustomPickerMode.FOLDER) "ফোল্ডার সিলেক্ট করুন" else "ফাইল আপলোড করুন",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            newFolderName = ""
                            newFolderError = null
                            newFolderNeedsPermission = false
                            showNewFolderDialog = true
                        },
                        modifier = Modifier.testTag("picker_new_folder_button")
                    ) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = "নতুন ফোল্ডার")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                // Quick locations
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = currentDir.absolutePath.startsWith(sdcardDir.absolutePath),
                        onClick = { currentDir = sdcardDir; filterText = ""; statusNotice = null },
                        label = { Text("Internal Storage") }
                    )
                    FilterChip(
                        selected = currentDir.absolutePath.startsWith(termuxHome.absolutePath),
                        onClick = { currentDir = termuxHome; filterText = ""; statusNotice = null },
                        label = { Text("Termux Home") }
                    )
                    FilterChip(
                        selected = currentDir.absolutePath == appFilesDir.absolutePath,
                        onClick = { currentDir = appFilesDir; filterText = ""; statusNotice = null },
                        label = { Text("App Files") }
                    )
                    if (onOpenSystemPicker != null) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                onDismiss()
                                onOpenSystemPicker()
                            },
                            label = { Text("System Picker") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Path breadcrumb + Up button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val parent = currentDir.parentFile
                    IconButton(
                        onClick = {
                            if (parent != null && parent.canRead()) {
                                currentDir = parent
                                filterText = ""
                                statusNotice = null
                            }
                        },
                        enabled = parent != null && parent.canRead(),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "উপরে যান")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = currentDir.absolutePath,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = filterText,
                    onValueChange = { filterText = it },
                    placeholder = { Text("ফোল্ডার/ফাইল খুঁজুন (বড়/ছোট হাতের যেকোনো অক্ষরে)…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        when {
                            searchingRecursive -> CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            filterText.isNotEmpty() -> IconButton(onClick = { filterText = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("picker_search_input")
                )

                AnimatedVisibility(visible = !statusNotice.isNullOrBlank()) {
                    Text(
                        text = statusNotice.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                // Storage permission prompt when trying to browse /sdcard without access
                AnimatedVisibility(
                    visible = !storageAccessGranted && currentDir.absolutePath.startsWith(sdcardDir.absolutePath)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Internal Storage দেখতে ও ফোল্ডার তৈরি করতে 'All Files Access' অনুমতি দিন অথবা Termux Home ব্যবহার করুন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(onClick = { requestStorageAccess() }) {
                            Text("অনুমতি")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()

                val hasAnyResult = directJumpTarget != null ||
                    directEntries.isNotEmpty() ||
                    recursiveMatches.isNotEmpty()

                // Entries
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 180.dp, max = 330.dp)
                ) {
                    if (!canReadCurrent && recursiveMatches.isEmpty() && directJumpTarget == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "এই ফোল্ডারটি পড়া যাচ্ছে না",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (!hasAnyResult) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (searchingRecursive) {
                                    "সাবফোল্ডারগুলোতে খোঁজা হচ্ছে…"
                                } else if (filterText.isNotBlank()) {
                                    "'${filterText.trim()}' নামে কোনো ফোল্ডার বা ফাইল পাওয়া যায়নি"
                                } else {
                                    "এখানে কোনো ${if (mode == CustomPickerMode.FOLDER) "ফোল্ডার" else "ফাইল/ফোল্ডার"} নেই"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (filterText.isBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        newFolderName = ""
                                        newFolderError = null
                                        newFolderNeedsPermission = false
                                        showNewFolderDialog = true
                                    }
                                ) {
                                    Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("নতুন ফোল্ডার তৈরি করুন")
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            item { Spacer(modifier = Modifier.height(4.dp)) }

                            if (directJumpTarget != null) {
                                item(key = "jump_${directJumpTarget.absolutePath}") {
                                    PickerEntryRow(
                                        file = directJumpTarget,
                                        subtitle = "ডাইরেক্ট পাথ: ${directJumpTarget.absolutePath}",
                                        mode = mode,
                                        onOpen = {
                                            if (directJumpTarget.isDirectory) {
                                                currentDir = directJumpTarget
                                                filterText = ""
                                            } else if (mode == CustomPickerMode.FILE) {
                                                onPickFile(directJumpTarget)
                                                onDismiss()
                                            }
                                        },
                                        onSelectFolder = {
                                            onPickFolder(directJumpTarget)
                                            onDismiss()
                                        }
                                    )
                                }
                            }

                            items(directEntries, key = { "direct_${it.absolutePath}" }) { entry ->
                                PickerEntryRow(
                                    file = entry,
                                    subtitle = if (entry.isDirectory) null else formatFileSize(entry.length()),
                                    mode = mode,
                                    onOpen = {
                                        if (entry.isDirectory) {
                                            currentDir = entry
                                            filterText = ""
                                        } else if (mode == CustomPickerMode.FILE) {
                                            onPickFile(entry)
                                            onDismiss()
                                        }
                                    },
                                    onSelectFolder = {
                                        onPickFolder(entry)
                                        onDismiss()
                                    }
                                )
                            }

                            if (recursiveMatches.isNotEmpty()) {
                                item(key = "recursive_header") {
                                    Text(
                                        text = "সাবফোল্ডার সার্চ রেজাল্ট (${recursiveMatches.size})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                items(recursiveMatches, key = { "rec_${it.file.absolutePath}" }) { hit ->
                                    PickerEntryRow(
                                        file = hit.file,
                                        subtitle = hit.relativePath,
                                        mode = mode,
                                        onOpen = {
                                            if (hit.file.isDirectory) {
                                                currentDir = hit.file
                                                filterText = ""
                                            } else if (mode == CustomPickerMode.FILE) {
                                                onPickFile(hit.file)
                                                onDismiss()
                                            }
                                        },
                                        onSelectFolder = {
                                            onPickFolder(hit.file)
                                            onDismiss()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(10.dp))

                // Footer action
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("বাতিল")
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (mode == CustomPickerMode.FOLDER) {
                        Button(
                            onClick = {
                                onPickFolder(currentDir)
                                onDismiss()
                            },
                            modifier = Modifier.testTag("picker_select_folder_button")
                        ) {
                            Text(
                                text = "সিলেক্ট: ${currentDir.name.ifBlank { currentDir.absolutePath }}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("নতুন ফোল্ডার তৈরি") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "অবস্থান: ${currentDir.absolutePath}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = {
                            newFolderName = it
                            newFolderError = null
                        },
                        label = { Text("ফোল্ডারের নাম (যেমন: my_project)") },
                        singleLine = true,
                        isError = newFolderError != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_folder_name_input")
                    )
                    if (!newFolderError.isNullOrBlank()) {
                        Text(
                            text = newFolderError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (newFolderNeedsPermission) {
                        OutlinedButton(onClick = { requestStorageAccess() }) {
                            Text("All Files Access অনুমতি দিন")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val outcome = FileSearchAndCreationHelper.createFolderSafe(
                            parentDir = currentDir,
                            rawName = newFolderName,
                            hasStorageAccess = storageAccessGranted
                        )
                        if (outcome.success && outcome.folder != null) {
                            currentDir = outcome.folder
                            filterText = ""
                            refreshTick++
                            statusNotice = if (outcome.alreadyExisted) {
                                "ফোল্ডারটি আগেই ছিল — খোলা হয়েছে: ${outcome.folder.name}"
                            } else {
                                "নতুন ফোল্ডার তৈরি হয়েছে: ${outcome.folder.name}"
                            }
                            newFolderName = ""
                            newFolderError = null
                            newFolderNeedsPermission = false
                            showNewFolderDialog = false
                        } else {
                            newFolderError = outcome.errorMessage.ifBlank { "ফোল্ডার তৈরি করা যায়নি।" }
                            newFolderNeedsPermission = outcome.needsStoragePermission
                        }
                    },
                    modifier = Modifier.testTag("confirm_new_folder_button")
                ) {
                    Text("তৈরি করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    newFolderName = ""
                    newFolderError = null
                    newFolderNeedsPermission = false
                    showNewFolderDialog = false
                }) {
                    Text("বাতিল")
                }
            }
        )
    }
}

@Composable
private fun PickerEntryRow(
    file: File,
    subtitle: String?,
    mode: CustomPickerMode,
    onOpen: () -> Unit,
    onSelectFolder: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = when {
                file.isDirectory -> Icons.Default.Folder
                isImageFileName(file.name) -> Icons.Default.Image
                else -> Icons.AutoMirrored.Filled.InsertDriveFile
            },
            contentDescription = null,
            tint = if (file.isDirectory) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (file.isDirectory) FontWeight.SemiBold else FontWeight.Normal
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (mode == CustomPickerMode.FOLDER && file.isDirectory) {
            IconButton(onClick = onSelectFolder) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "Select ${file.name}",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
