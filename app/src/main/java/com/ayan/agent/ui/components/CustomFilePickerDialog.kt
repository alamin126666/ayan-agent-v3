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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.ayan.agent.data.TermuxBootstrap
import java.io.File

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
    val ext = name.substringAfterLast('.', "").lowercase()
    return ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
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

    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshTick++
        storageAccessGranted = hasStorageReadAccess(context)
    }
    val legacyPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshTick++
        storageAccessGranted = hasStorageReadAccess(context)
    }

    val entries = remember(currentDir, filterText, refreshTick) {
        val raw = runCatching { currentDir.listFiles()?.toList() }.getOrNull().orEmpty()
        val sorted = raw
            .filter { item ->
                val matchesMode = mode == CustomPickerMode.FILE || item.isDirectory
                val matchesSearch = filterText.isBlank() ||
                    item.name.contains(filterText.trim(), ignoreCase = true)
                matchesMode && matchesSearch
            }
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
        sorted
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
                .heightIn(max = 680.dp)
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
                    if (mode == CustomPickerMode.FOLDER) {
                        IconButton(
                            onClick = { showNewFolderDialog = true },
                            modifier = Modifier.testTag("picker_new_folder_button")
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = "নতুন ফোল্ডার")
                        }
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
                        onClick = { currentDir = sdcardDir; filterText = "" },
                        label = { Text("Internal Storage") }
                    )
                    FilterChip(
                        selected = currentDir.absolutePath.startsWith(termuxHome.absolutePath),
                        onClick = { currentDir = termuxHome; filterText = "" },
                        label = { Text("Termux Home") }
                    )
                    FilterChip(
                        selected = currentDir.absolutePath == appFilesDir.absolutePath,
                        onClick = { currentDir = appFilesDir; filterText = "" },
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
                    placeholder = { Text("ফোল্ডার/ফাইল খুঁজুন…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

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
                            text = "Internal Storage দেখতে ফাইল অ্যাক্সেস অনুমতি দিন অথবা Termux Home ব্যবহার করুন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                settingsLauncher.launch(
                                    Intent(
                                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            } else {
                                legacyPermLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                            }
                        }) {
                            Text("অনুমতি")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()

                // Entries
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 180.dp, max = 320.dp)
                ) {
                    if (!canReadCurrent || entries.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (!canReadCurrent) "এই ফোল্ডারটি পড়া যাচ্ছে না"
                                else "এখানে কোনো ${if (mode == CustomPickerMode.FOLDER) "ফোল্ডার" else "ফাইল/ফোল্ডার"} নেই",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            item { Spacer(modifier = Modifier.height(4.dp)) }
                            items(entries, key = { it.absolutePath }) { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (entry.isDirectory) {
                                                currentDir = entry
                                                filterText = ""
                                            } else if (mode == CustomPickerMode.FILE) {
                                                onPickFile(entry)
                                                onDismiss()
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = when {
                                            entry.isDirectory -> Icons.Default.Folder
                                            isImageFileName(entry.name) -> Icons.Default.Image
                                            else -> Icons.AutoMirrored.Filled.InsertDriveFile
                                        },
                                        contentDescription = null,
                                        tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = if (entry.isDirectory) FontWeight.SemiBold else FontWeight.Normal
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!entry.isDirectory) {
                                            Text(
                                                text = formatFileSize(entry.length()),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (mode == CustomPickerMode.FOLDER && entry.isDirectory) {
                                        IconButton(
                                            onClick = {
                                                onPickFolder(entry)
                                                onDismiss()
                                            }
                                        ) {
                                            Icon(
                                                Icons.Default.CheckCircle,
                                                contentDescription = "Select ${entry.name}",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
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
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("ফোল্ডারের নাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val clean = newFolderName.trim()
                    if (clean.isNotEmpty()) {
                        val created = File(currentDir, clean)
                        if (created.mkdirs() || created.exists()) {
                            currentDir = created
                            refreshTick++
                        }
                    }
                    newFolderName = ""
                    showNewFolderDialog = false
                }) { Text("তৈরি করুন") }
            },
            dismissButton = {
                TextButton(onClick = {
                    newFolderName = ""
                    showNewFolderDialog = false
                }) { Text("বাতিল") }
            }
        )
    }
}
