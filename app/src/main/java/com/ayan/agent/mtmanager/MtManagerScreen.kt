package com.ayan.agent.mtmanager

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ayan.agent.ui.screens.FileIconBadge
import java.io.File

@Composable
fun MtManagerScreen(
    onOpenInTerminal: (String) -> Unit = {},
    vm: MtManagerViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsState()

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showNewEntryDialog by remember { mutableStateOf(false) }
    var createFolderMode by remember { mutableStateOf(true) }
    var newEntryName by remember { mutableStateOf("") }
    var newEntryError by remember { mutableStateOf<String?>(null) }
    var newEntryNeedsPerm by remember { mutableStateOf(false) }

    var contextItem by remember { mutableStateOf<Pair<MtPaneId, MtFileItem>?>(null) }
    var renameTarget by remember { mutableStateOf<MtFileItem?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var showZipDialog by remember { mutableStateOf(false) }
    var zipNameInput by remember { mutableStateOf("archive.zip") }
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    var showBookmarksDialog by remember { mutableStateOf(false) }
    var deleteConfirmItems by remember { mutableStateOf<List<MtFileItem>?>(null) }

    val activePane = if (state.activePane == MtPaneId.LEFT) state.leftPane else state.rightPane
    val selectedItems = remember(activePane.items, activePane.selectedIds) {
        activePane.items.filter { it.id in activePane.selectedIds && !it.isUpEntry }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { vm.onStoragePermissionUpdated() }
    val legacyPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { vm.onStoragePermissionUpdated() }

    fun requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            permLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
            )
        } else {
            legacyPermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    BackHandler(
        enabled = state.viewer != null || activePane.selectionMode || state.searchVisible
    ) {
        when {
            state.viewer != null -> vm.closeViewer()
            activePane.selectionMode -> vm.clearSelection(activePane.paneId)
            state.searchVisible -> vm.toggleSearchBar()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("mt_manager_root")
    ) {
        // Top Material 3 MT Manager header bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MT Manager",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${if (state.activePane == MtPaneId.LEFT) "Left" else "Right"}: ${activePane.location.displayPath}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { vm.toggleSearchBar() },
                    modifier = Modifier.testTag("mt_search_toggle")
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Search")
                }
            IconButton(
                onClick = { vm.toggleComparePanes() },
                modifier = Modifier.testTag("mt_compare_panes_button")
            ) {
                Icon(
                    Icons.Default.Compare,
                    contentDescription = "Compare Directories",
                    tint = if (state.compareActive) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = { vm.toggleDualPaneMode() },
                modifier = Modifier.testTag("mt_dual_toggle")
            ) {
                Icon(
                    Icons.Default.ViewColumn,
                    contentDescription = "Toggle Dual/Single Pane",
                    tint = if (state.dualPaneMode) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { showOverflowMenu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Refresh") },
                        leadingIcon = { Icon(Icons.Default.Refresh, null) },
                        onClick = { showOverflowMenu = false; vm.refreshAll() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (state.showHidden) "Hide Dotfiles" else "Show Hidden Files") },
                        leadingIcon = { Icon(Icons.Default.Visibility, null) },
                        onClick = { showOverflowMenu = false; vm.toggleShowHidden() }
                    )
                    MtSortBy.entries.forEach { sb ->
                        DropdownMenuItem(
                            text = {
                                val mark = if (state.sortBy == sb) (if (state.sortAscending) " ↑" else " ↓") else ""
                                Text("Sort by ${sb.label}$mark")
                            },
                            onClick = {
                                showOverflowMenu = false
                                val asc = if (state.sortBy == sb) !state.sortAscending else true
                                vm.setSort(sb, asc)
                            }
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Bookmarks (${state.bookmarks.size})") },
                        leadingIcon = { Icon(Icons.Default.Bookmark, null) },
                        onClick = { showOverflowMenu = false; showBookmarksDialog = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Bookmark Current Folder") },
                        leadingIcon = { Icon(Icons.Default.BookmarkAdd, null) },
                        onClick = { showOverflowMenu = false; vm.addCurrentFolderBookmark() }
                    )
                    DropdownMenuItem(
                        text = { Text("Open Active Folder in Terminal") },
                        leadingIcon = { Icon(Icons.Default.Terminal, null) },
                        onClick = {
                            showOverflowMenu = false
                            val dir = (activePane.location as? MtPaneLocation.Directory)?.dir
                            if (dir != null) {
                                TerminalNavigationBridge.pendingCdPath.value = dir.absolutePath
                                onOpenInTerminal(dir.absolutePath)
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Use Folder as Agent Workspace") },
                        leadingIcon = { Icon(Icons.Default.FolderOpen, null) },
                        onClick = { showOverflowMenu = false; vm.useActiveFolderAsWorkspace() }
                    )
                }
            }
        }
        }

        // Quick root bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val activePath = activePane.location.displayPath
            FilterChip(
                selected = activePath.startsWith(vm.sdcardDir.absolutePath) && !activePath.startsWith(vm.downloadDir.absolutePath),
                onClick = { vm.navigateToDir(state.activePane, vm.sdcardDir) },
                label = { Text("/sdcard") }
            )
            FilterChip(
                selected = activePath.startsWith(vm.downloadDir.absolutePath),
                onClick = { vm.navigateToDir(state.activePane, vm.downloadDir) },
                label = { Text("Download") }
            )
            FilterChip(
                selected = activePath.startsWith(vm.termuxHomeDir.absolutePath),
                onClick = { vm.navigateToDir(state.activePane, vm.termuxHomeDir) },
                label = { Text("Termux Home") }
            )
            FilterChip(
                selected = activePath == vm.appFilesDir.absolutePath,
                onClick = { vm.navigateToDir(state.activePane, vm.appFilesDir) },
                label = { Text("App Files") }
            )
        }

        // Missing All Files Access alert
        AnimatedVisibility(visible = !state.hasStorageAccess) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ফোন স্টোরেজ সম্পূর্ণ ব্যবহার করতে 'All Files Access' অনুমতি দিন।",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { requestStoragePermission() }) {
                    Text("অনুমতি")
                }
            }
        }

        // Status banner
        AnimatedVisibility(visible = !state.statusBanner.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = state.statusBanner.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(
                    onClick = { vm.clearStatusBanner() },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                }
            }
        }

        // Recursive case-insensitive search box
        AnimatedVisibility(visible = state.searchVisible) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                OutlinedTextField(
                    value = activePane.searchQuery,
                    onValueChange = { vm.updateSearchQuery(it) },
                    placeholder = { Text("খুঁজুন (বড়/ছোট হাতের যেকোনো অক্ষরে)…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (activePane.searching) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else if (activePane.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { vm.updateSearchQuery("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mt_recursive_search_input")
                )
                if (activePane.searchResults.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .padding(top = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        items(activePane.searchResults, key = { it.file.absolutePath }) { hit ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (hit.file.isDirectory) {
                                            vm.navigateToDir(state.activePane, hit.file)
                                        } else {
                                            hit.file.parentFile?.let { vm.navigateToDir(state.activePane, it) }
                                        }
                                        vm.toggleSearchBar()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FileIconBadge(fileName = hit.file.name, isDirectory = hit.file.isDirectory)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(hit.file.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(hit.relativePath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        HorizontalDivider()

        // Main Dual-Pane OR Focused Single-Pane Explorer inside M3 framed cards
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (state.dualPaneMode) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        width = if (state.activePane == MtPaneId.LEFT) 1.4.dp else 1.dp,
                        color = if (state.activePane == MtPaneId.LEFT) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    MtPaneColumn(
                        pane = state.leftPane,
                        isActive = state.activePane == MtPaneId.LEFT,
                        onActivate = { vm.setActivePane(MtPaneId.LEFT) },
                        onItemClick = { item -> vm.openItem(MtPaneId.LEFT, item) },
                        onItemLongClick = { item ->
                            vm.setActivePane(MtPaneId.LEFT)
                            if (!item.isUpEntry) contextItem = MtPaneId.LEFT to item
                        },
                        onToggleCheck = { item -> vm.toggleSelectItem(MtPaneId.LEFT, item) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        width = if (state.activePane == MtPaneId.RIGHT) 1.4.dp else 1.dp,
                        color = if (state.activePane == MtPaneId.RIGHT) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    MtPaneColumn(
                        pane = state.rightPane,
                        isActive = state.activePane == MtPaneId.RIGHT,
                        onActivate = { vm.setActivePane(MtPaneId.RIGHT) },
                        onItemClick = { item -> vm.openItem(MtPaneId.RIGHT, item) },
                        onItemLongClick = { item ->
                            vm.setActivePane(MtPaneId.RIGHT)
                            if (!item.isUpEntry) contextItem = MtPaneId.RIGHT to item
                        },
                        onToggleCheck = { item -> vm.toggleSelectItem(MtPaneId.RIGHT, item) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    MtPaneColumn(
                        pane = activePane,
                        isActive = true,
                        onActivate = {},
                        onItemClick = { item -> vm.openItem(activePane.paneId, item) },
                        onItemLongClick = { item ->
                            if (!item.isUpEntry) contextItem = activePane.paneId to item
                        },
                        onToggleCheck = { item -> vm.toggleSelectItem(activePane.paneId, item) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        // Bottom MT Manager Action Bar
        val dirArrow = if (state.activePane == MtPaneId.LEFT) "→" else "←"
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MtBottomBarAction(
                    icon = Icons.Default.Add,
                    label = "New",
                    onClick = {
                        createFolderMode = true
                        newEntryName = ""
                        newEntryError = null
                        newEntryNeedsPerm = false
                        showNewEntryDialog = true
                    },
                modifier = Modifier.testTag("mt_action_new")
            )
            MtBottomBarAction(
                icon = Icons.Default.ContentCopy,
                label = "Copy $dirArrow",
                enabled = selectedItems.isNotEmpty(),
                onClick = { vm.copySelectedToOtherPane() },
                modifier = Modifier.testTag("mt_action_copy")
            )
            MtBottomBarAction(
                icon = Icons.AutoMirrored.Filled.DriveFileMove,
                label = "Move $dirArrow",
                enabled = selectedItems.isNotEmpty(),
                onClick = { vm.moveSelectedToOtherPane() },
                modifier = Modifier.testTag("mt_action_move")
            )
            MtBottomBarAction(
                icon = Icons.Default.SelectAll,
                label = if (activePane.selectionMode) "Clear (${selectedItems.size})" else "Select",
                onClick = {
                    if (activePane.selectionMode) vm.clearSelection(activePane.paneId)
                    else vm.selectAll(activePane.paneId)
                },
                modifier = Modifier.testTag("mt_action_select")
            )
            MtBottomBarAction(
                icon = Icons.Default.Delete,
                label = "Delete",
                enabled = selectedItems.isNotEmpty(),
                onClick = { deleteConfirmItems = selectedItems },
                modifier = Modifier.testTag("mt_action_delete")
            )
            var showMoreActions by remember { mutableStateOf(false) }
            Box {
                MtBottomBarAction(
                    icon = Icons.Default.MoreVert,
                    label = "Tools",
                    onClick = { showMoreActions = true }
                )
                DropdownMenu(expanded = showMoreActions, onDismissRequest = { showMoreActions = false }) {
                    DropdownMenuItem(
                        text = { Text("Compare Two Text Files") },
                        leadingIcon = { Icon(Icons.Default.Difference, null) },
                        onClick = { showMoreActions = false; vm.compareSelectedTextFiles() }
                    )
                    DropdownMenuItem(
                        text = { Text("Compress to ZIP") },
                        leadingIcon = { Icon(Icons.Default.FolderZip, null) },
                        enabled = selectedItems.isNotEmpty(),
                        onClick = {
                            showMoreActions = false
                            zipNameInput = "${selectedItems.firstOrNull()?.name ?: "archive"}.zip"
                            showZipDialog = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Batch Rename (${selectedItems.size})") },
                        leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null) },
                        enabled = selectedItems.isNotEmpty(),
                        onClick = { showMoreActions = false; showBatchRenameDialog = true }
                    )
                }
            }
        }
        }
    }

    // New Folder / File Dialog
    if (showNewEntryDialog) {
        AlertDialog(
            onDismissRequest = { showNewEntryDialog = false },
            title = { Text(if (createFolderMode) "নতুন ফোল্ডার তৈরি" else "নতুন ফাইল তৈরি") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = createFolderMode,
                            onClick = { createFolderMode = true; newEntryError = null },
                            label = { Text("Folder") },
                            leadingIcon = { Icon(Icons.Default.CreateNewFolder, null, modifier = Modifier.size(16.dp)) }
                        )
                        FilterChip(
                            selected = !createFolderMode,
                            onClick = { createFolderMode = false; newEntryError = null },
                            label = { Text("File") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.NoteAdd, null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    OutlinedTextField(
                        value = newEntryName,
                        onValueChange = { newEntryName = it; newEntryError = null },
                        label = { Text(if (createFolderMode) "ফোল্ডারের নাম" else "ফাইলের নাম") },
                        singleLine = true,
                        isError = newEntryError != null,
                        modifier = Modifier.fillMaxWidth().testTag("mt_new_entry_input")
                    )
                    if (!newEntryError.isNullOrBlank()) {
                        Text(newEntryError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    if (newEntryNeedsPerm) {
                        OutlinedButton(onClick = { requestStoragePermission() }) {
                            Text("All Files Access অনুমতি দিন")
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (createFolderMode) {
                        vm.createFolderInActivePane(newEntryName) { ok, err, perm ->
                            if (ok) showNewEntryDialog = false
                            else {
                                newEntryError = err
                                newEntryNeedsPerm = perm
                            }
                        }
                    } else {
                        vm.createFileInActivePane(newEntryName) { ok, err ->
                            if (ok) showNewEntryDialog = false else newEntryError = err
                        }
                    }
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewEntryDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Item Long-Press Context Dialog
    if (contextItem != null) {
        val (paneId, item) = contextItem!!
        val otherLoc = (if (paneId == MtPaneId.LEFT) state.rightPane.location else state.leftPane.location)
        AlertDialog(
            onDismissRequest = { contextItem = null },
            title = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!item.isDirectory && !item.isArchiveEntry) {
                        ContextMenuOption("Open in Text Editor", Icons.Default.Code) {
                            contextItem = null; vm.openTextEditor(item)
                        }
                        ContextMenuOption("Open in Hex Editor", Icons.Default.Memory) {
                            contextItem = null; vm.openHexEditor(item)
                        }
                    }
                    if (item.isApk && !item.isArchiveEntry) {
                        ContextMenuOption("APK Info & Inspector", Icons.Default.Android) {
                            contextItem = null; vm.openApkInspector(File(item.fullPath))
                        }
                    }
                    if (item.isArchive && !item.isArchiveEntry) {
                        ContextMenuOption("Browse Inside Archive", Icons.Default.Archive) {
                            contextItem = null; vm.browseArchive(paneId, File(item.fullPath))
                        }
                        if (otherLoc is MtPaneLocation.Directory) {
                            ContextMenuOption("Extract to Other Pane", Icons.Default.Unarchive) {
                                contextItem = null; vm.extractArchive(File(item.fullPath), otherLoc.dir)
                            }
                        }
                    }
                    if (otherLoc is MtPaneLocation.Directory) {
                        ContextMenuOption("Copy to Other Pane", Icons.Default.ContentCopy) {
                            contextItem = null
                            vm.clearSelection(paneId)
                            vm.toggleSelectItem(paneId, item)
                            vm.copySelectedToOtherPane()
                        }
                        if (!item.isArchiveEntry) {
                            ContextMenuOption("Move to Other Pane", Icons.AutoMirrored.Filled.DriveFileMove) {
                                contextItem = null
                                vm.clearSelection(paneId)
                                vm.toggleSelectItem(paneId, item)
                                vm.moveSelectedToOtherPane()
                            }
                        }
                    }
                    ContextMenuOption(
                        if (item.id in (if (paneId == MtPaneId.LEFT) state.leftPane.selectedIds else state.rightPane.selectedIds)) "Unselect"
                        else "Multi-Select",
                        Icons.Default.CheckBox
                    ) {
                        contextItem = null; vm.toggleSelectItem(paneId, item)
                    }
                    if (!item.isArchiveEntry) {
                        ContextMenuOption("Rename", Icons.Default.DriveFileRenameOutline) {
                            contextItem = null
                            renameTarget = item
                            renameInput = item.name
                        }
                        ContextMenuOption("Properties, Checksums & chmod", Icons.Default.Info) {
                            contextItem = null; vm.openProperties(item)
                        }
                    }
                    ContextMenuOption("Copy Path", Icons.Default.ContentCopy) {
                        contextItem = null
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Path", item.fullPath))
                        vm.showStatus("Path কপি হয়েছে: ${item.fullPath}")
                    }
                    if (item.isDirectory && !item.isArchiveEntry) {
                        ContextMenuOption("Open in Terminal", Icons.Default.Terminal) {
                            contextItem = null
                            TerminalNavigationBridge.pendingCdPath.value = item.fullPath
                            onOpenInTerminal(item.fullPath)
                        }
                    }
                    ContextMenuOption("Delete", Icons.Default.Delete) {
                        contextItem = null
                        deleteConfirmItems = listOf(item)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { contextItem = null }) { Text("Close") }
            }
        )
    }

    if (renameTarget != null) {
        val target = renameTarget!!
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    vm.renameItem(target, renameInput)
                    renameTarget = null
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showZipDialog) {
        AlertDialog(
            onDismissRequest = { showZipDialog = false },
            title = { Text("Compress to ZIP") },
            text = {
                OutlinedTextField(
                    value = zipNameInput,
                    onValueChange = { zipNameInput = it },
                    label = { Text("ZIP file name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    vm.compressSelectedToZip(zipNameInput)
                    showZipDialog = false
                }) { Text("Compress") }
            },
            dismissButton = {
                TextButton(onClick = { showZipDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (deleteConfirmItems != null) {
        val toDelete = deleteConfirmItems!!
        AlertDialog(
            onDismissRequest = { deleteConfirmItems = null },
            title = { Text("Delete ${toDelete.size} item(s)?") },
            text = { Text("আপনি কি নিশ্চিতভাবে ${toDelete.joinToString(", ") { it.name }.take(120)} মুছে ফেলতে চান?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        vm.deleteItems(toDelete)
                        deleteConfirmItems = null
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmItems = null }) { Text("Cancel") }
            }
        )
    }

    if (showBatchRenameDialog && selectedItems.isNotEmpty()) {
        MtBatchRenameDialog(
            items = selectedItems,
            onApply = { vm.applyBatchRename(it) },
            onDismiss = { showBatchRenameDialog = false }
        )
    }

    if (showBookmarksDialog) {
        AlertDialog(
            onDismissRequest = { showBookmarksDialog = false },
            title = { Text("Bookmarks") },
            text = {
                if (state.bookmarks.isEmpty()) {
                    Text("কোনো বুকমার্ক যোগ করা হয়নি। মেনু থেকে 'Bookmark Current Folder' চাপুন।")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        state.bookmarks.forEach { path ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        vm.navigateToDir(state.activePane, File(path))
                                        showBookmarksDialog = false
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(path, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                IconButton(onClick = { vm.removeBookmark(path) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBookmarksDialog = false }) { Text("Close") }
            }
        )
    }

    // Overlay Viewers
    when (val viewer = state.viewer) {
        is MtViewerState.TextEditor -> MtTextEditorDialog(
            state = viewer,
            onSave = { vm.saveTextEditor(viewer, it) },
            onClose = { vm.closeViewer() }
        )
        is MtViewerState.HexEditor -> MtHexEditorDialog(
            state = viewer,
            onNavigateOffset = { file, off -> vm.navigateHexOffset(file, off) },
            onPatchByte = { file, off, byte, winOff -> vm.patchHexByte(file, off, byte, winOff) },
            onSearch = { file, q, isHex, fromOff -> vm.searchHexOrAscii(file, q, isHex, fromOff) },
            onClose = { vm.closeViewer() }
        )
        is MtViewerState.TextDiff -> MtTextDiffDialog(
            state = viewer,
            onClose = { vm.closeViewer() }
        )
        is MtViewerState.ApkInspector -> MtApkInspectorDialog(
            info = viewer.info,
            onBrowseArchive = { apk -> vm.browseArchive(state.activePane, apk) },
            onExtractArchive = { apk ->
                val dest = (otherPaneTargetDir(state) ?: File(apk.parentFile, apk.nameWithoutExtension))
                vm.extractArchive(apk, dest)
            },
            onClose = { vm.closeViewer() }
        )
        is MtViewerState.PropertiesModal -> MtPropertiesAndChmodDialog(
            props = viewer.props,
            onApplyChmod = { item, octal -> vm.applyChmod(item, octal) },
            onClose = { vm.closeViewer() }
        )
        is MtViewerState.ImageViewer -> MtImagePreviewDialog(
            state = viewer,
            onClose = { vm.closeViewer() }
        )
        null -> Unit
    }
}

private fun otherPaneTargetDir(state: MtManagerUiState): File? {
    val otherPane = if (state.activePane == MtPaneId.LEFT) state.rightPane else state.leftPane
    return (otherPane.location as? MtPaneLocation.Directory)?.dir
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MtPaneColumn(
    pane: MtPaneState,
    isActive: Boolean,
    onActivate: () -> Unit,
    onItemClick: (MtFileItem) -> Unit,
    onItemLongClick: (MtFileItem) -> Unit,
    onToggleCheck: (MtFileItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else Color.Transparent
    val headerBg = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Column(
        modifier = modifier
            .border(width = if (isActive) 1.5.dp else 0.dp, color = borderColor)
            .clickable(onClick = onActivate)
    ) {
        // Pane path + stats header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBg)
                .padding(horizontal = 6.dp, vertical = 5.dp)
        ) {
            Text(
                text = pane.location.displayPath,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Folders: ${pane.folderCount}  File: ${pane.fileCount}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        if (!pane.errorMessage.isNullOrBlank()) {
            Box(modifier = Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
                Text(pane.errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("mt_pane_list_${pane.paneId.name.lowercase()}")
            ) {
                items(pane.items, key = { it.id }) { item ->
                    val selected = item.id in pane.selectedIds
                    val compareStatus = pane.compareMap[item.fullPath]
                    val rowBg = when {
                        selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        compareStatus == MtCompareStatus.ONLY_LEFT || compareStatus == MtCompareStatus.ONLY_RIGHT ->
                            Color(0xFF22C55E).copy(alpha = 0.14f)
                        compareStatus == MtCompareStatus.DIFFERENT ->
                            Color(0xFF3B82F6).copy(alpha = 0.16f)
                        else -> Color.Transparent
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(rowBg)
                            .combinedClickable(
                                onClick = { onItemClick(item) },
                                onLongClick = { onItemLongClick(item) }
                            )
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.isUpEntry) {
                            Icon(
                                Icons.Default.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        } else if (item.isApk) {
                            Icon(
                                Icons.Default.Android,
                                contentDescription = null,
                                tint = Color(0xFF22C55E),
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            FileIconBadge(
                                fileName = item.name,
                                isDirectory = item.isDirectory,
                                size = 20.dp
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = if (item.isDirectory) FontWeight.Medium else FontWeight.Normal,
                                    fontSize = 12.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!item.isUpEntry) {
                                val metaText = buildString {
                                    if (item.lastModified > 0) append(MtManagerEngine.formatTimestamp(item.lastModified))
                                    if (!item.isDirectory) {
                                        if (isNotEmpty()) append(" ")
                                        append(MtManagerEngine.formatSize(item.size))
                                    }
                                    if (item.permissionsLabel.isNotEmpty()) {
                                        if (isNotEmpty()) append(" ")
                                        append(item.permissionsLabel)
                                    }
                                }
                                Text(
                                    text = metaText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (pane.selectionMode && !item.isUpEntry) {
                            IconButton(
                                onClick = { onToggleCheck(item) },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    imageVector = if (selected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                    contentDescription = "Select ${item.name}",
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                }
            }
        }
    }
}

@Composable
private fun MtBottomBarAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (enabled) MaterialTheme.colorScheme.onSurface
    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = tint, maxLines = 1)
    }
}

@Composable
private fun ContextMenuOption(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
