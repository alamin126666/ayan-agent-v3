package com.ayan.agent.ui.screens

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ayan.agent.R
import com.ayan.agent.data.ChatSession
import com.ayan.agent.data.ChatSessionStore
import com.ayan.agent.data.FeedKind
import com.ayan.agent.data.SettingsStore
import androidx.compose.foundation.BorderStroke
import com.ayan.agent.ui.components.CustomFilePickerDialog
import com.ayan.agent.ui.components.CustomPickerMode
import com.ayan.agent.ui.components.M3StatusPill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ChatSessionSummary(
    val id: String,
    val title: String,
    val folderName: String?,
    val lastPreview: String,
    val formattedTime: String,
    val updatedAt: Long
)

class ChatListViewModel(application: Application) : AndroidViewModel(application) {
    private val sessionStore = ChatSessionStore(application)
    private val settingsStore = SettingsStore(application)

    val sessions = mutableStateListOf<ChatSessionSummary>()

    var defaultFolderName by mutableStateOf<String?>(null)
        private set
    var defaultFolderPath by mutableStateOf<String?>(null)
        private set
    var defaultFolderUri by mutableStateOf<String?>(null)
        private set

    fun refreshSessions() {
        viewModelScope.launch {
            val summaries = withContext(Dispatchers.Default) {
                sessionStore.loadAll().map { s ->
                    val preview = s.items
                        .lastOrNull { it.kind == FeedKind.USER || it.kind == FeedKind.ANSWER }
                        ?.text
                        ?: s.items.lastOrNull()?.text
                        ?: "সেশন শুরু করতে ট্যাপ করুন"
                    ChatSessionSummary(
                        id = s.id,
                        title = s.title,
                        folderName = s.folderName,
                        lastPreview = preview.take(180),
                        formattedTime = formatSessionTime(s.updatedAt),
                        updatedAt = s.updatedAt
                    )
                }
            }
            val shared = minOf(sessions.size, summaries.size)
            for (i in 0 until shared) {
                if (sessions[i] != summaries[i]) sessions[i] = summaries[i]
            }
            while (sessions.size > summaries.size) {
                sessions.removeAt(sessions.lastIndex)
            }
            if (summaries.size > shared) {
                sessions.addAll(summaries.subList(shared, summaries.size))
            }
            defaultFolderName = settingsStore.workFolderName.first()
            defaultFolderPath = settingsStore.workFolderPath.first()
            defaultFolderUri = settingsStore.workFolderUri.first()
        }
    }

    fun createNewSession(
        title: String?,
        folderName: String?,
        folderPath: String?,
        folderUri: String?,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val providerId = settingsStore.providerId.first()
            val modelId = settingsStore.modelId.first()
            if (!folderPath.isNullOrBlank()) {
                settingsStore.setWorkFolderPath(folderPath, folderName)
            } else if (!folderUri.isNullOrBlank()) {
                settingsStore.setWorkFolderUri(folderUri)
            } else {
                settingsStore.clearWorkFolder()
            }
            val session = sessionStore.createSession(
                title = title,
                folderName = folderName,
                folderPath = folderPath,
                folderUri = folderUri,
                providerId = providerId,
                modelId = modelId.ifBlank { null }
            )
            refreshSessions()
            onCreated(session.id)
        }
    }

    fun deleteSession(id: String) {
        sessions.removeAll { it.id == id }
        viewModelScope.launch {
            sessionStore.deleteSession(id)
        }
    }
}

private val sessionTimeFormatter = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
        SimpleDateFormat("hh:mm a · dd MMM", Locale.getDefault())
}

private fun formatSessionTime(ts: Long): String =
    runCatching { sessionTimeFormatter.get()?.format(Date(ts)).orEmpty() }.getOrDefault("")

/**
 * Home -> Chats tab: Saved session list + streamlined New Session modal.
 */
@Composable
fun ChatScreen(
    modifier: Modifier = Modifier,
    onOpenSession: (String) -> Unit
) {
    val vm: ChatListViewModel = viewModel()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showCreateDialog by remember { mutableStateOf(false) }
    var showFolderPicker by remember { mutableStateOf(false) }
    var draftSessionName by remember { mutableStateOf("") }
    var draftFolderName by remember { mutableStateOf<String?>(null) }
    var draftFolderPath by remember { mutableStateOf<String?>(null) }
    var draftFolderUri by remember { mutableStateOf<String?>(null) }

    val safFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            draftFolderName = SettingsStore.resolveFolderDisplayName(context, uri.toString(), null)
            draftFolderUri = uri.toString()
            draftFolderPath = null
        }
    }

    fun openCreateDialog() {
        draftSessionName = ""
        draftFolderName = vm.defaultFolderName
        draftFolderPath = vm.defaultFolderPath
        draftFolderUri = vm.defaultFolderUri
        showCreateDialog = true
    }

    LaunchedEffect(Unit) { vm.refreshSessions() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshSessions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { openCreateDialog() },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("new_session_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "New Session")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            // Expressive Material 3 Studio Header Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                ),
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                                    MaterialTheme.colorScheme.surfaceContainerLow,
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.16f)
                                )
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.app_icon),
                        contentDescription = "Ayan Agent Logo",
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                1.2.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
                                RoundedCornerShape(14.dp)
                            )
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ayan Agent",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        M3StatusPill(
                            label = if (vm.sessions.isEmpty()) "AI Coding Studio"
                            else "${vm.sessions.size}টি সক্রিয় সেশন",
                            icon = Icons.Default.AutoAwesome
                        )
                    }
                    Button(
                        onClick = { openCreateDialog() },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("new_session_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Chat", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            AnimatedVisibility(
                visible = vm.sessions.isEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(116.dp)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                            Color.Transparent
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.app_icon),
                                contentDescription = "Ayan Agent Logo",
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .border(
                                        1.5.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                        RoundedCornerShape(22.dp)
                                    )
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "নতুন চ্যাট সেশন শুরু করুন",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "যেকোনো প্রজেক্ট ফোল্ডার যুক্ত করে কোডিং, ডিবাগিং বা টার্মিনাল অটোমেশন শুরু করুন।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = { openCreateDialog() },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("empty_new_session_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("নতুন সেশন তৈরি করুন")
                        }
                    }
                }
            }

            if (vm.sessions.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("session_list"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(vm.sessions, key = { it.id }) { session ->
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f),
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { onOpenSession(session.id) }
                                .testTag("session_card_${session.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Chat,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = session.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = session.lastPreview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (!session.folderName.isNullOrBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Folder,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = session.folderName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Text(
                                            text = session.formattedTime,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { vm.deleteSession(session.id) },
                                    modifier = Modifier.testTag("delete_session_${session.id}")
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete session",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("নতুন সেশন তৈরি করুন", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = draftSessionName,
                        onValueChange = { draftSessionName = it },
                        label = { Text("সেশনের নাম") },
                        placeholder = { Text("যেমন: Flask API Project") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_session_name_input")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "প্রজেক্ট ফোল্ডার",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (!draftFolderName.isNullOrBlank()) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(12.dp)
                                )
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showFolderPicker = true }
                                .testTag("new_session_folder_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (!draftFolderName.isNullOrBlank()) Icons.Default.Folder
                                    else Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = if (!draftFolderName.isNullOrBlank()) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = draftFolderName?.takeIf { it.isNotBlank() } ?: "ফোল্ডার সিলেক্ট করুন",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = draftFolderPath ?: draftFolderUri
                                    if (!sub.isNullOrBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (!draftFolderName.isNullOrBlank()) {
                                    IconButton(
                                        onClick = {
                                            draftFolderName = null
                                            draftFolderPath = null
                                            draftFolderUri = null
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Clear folder",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCreateDialog = false
                        vm.createNewSession(
                            title = draftSessionName,
                            folderName = draftFolderName,
                            folderPath = draftFolderPath,
                            folderUri = draftFolderUri,
                            onCreated = onOpenSession
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("confirm_create_session_button")
                ) {
                    Text("শুরু করুন")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showCreateDialog = false },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("বাতিল")
                }
            }
        )
    }

    if (showFolderPicker) {
        CustomFilePickerDialog(
            mode = CustomPickerMode.FOLDER,
            initialPath = draftFolderPath,
            onPickFolder = { dir ->
                draftFolderName = dir.name.ifBlank { dir.absolutePath }
                draftFolderPath = dir.absolutePath
                draftFolderUri = null
            },
            onOpenSystemPicker = { safFolderPicker.launch(null) },
            onDismiss = { showFolderPicker = false }
        )
    }
}
