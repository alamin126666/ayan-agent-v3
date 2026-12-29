package com.ayan.agent.ui.screens

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import com.ayan.agent.voice.AndroidVoiceInputController
import com.ayan.agent.voice.VoiceLanguageMode
import com.ayan.agent.voice.VoiceSpeechHelper
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ayan.agent.AgentRunService
import com.ayan.agent.R
import com.ayan.agent.data.ActivityStepStatus
import com.ayan.agent.data.AgentActivityStep
import com.ayan.agent.data.AgentExecutionManager
import com.ayan.agent.data.AgentIntent
import com.ayan.agent.data.AgentMemory
import com.ayan.agent.data.AgentPipelineSnapshot
import com.ayan.agent.data.AgentStage
import com.ayan.agent.data.ApiLimitWarningState
import com.ayan.agent.data.ApprovalDecision
import com.ayan.agent.data.ChatSession
import com.ayan.agent.data.ChatSessionStore
import com.ayan.agent.data.ClaudeCodeSkills
import com.ayan.agent.data.ClaudeSkill
import com.ayan.agent.data.ClaudeTodoItem
import com.ayan.agent.data.StageStatus
import com.ayan.agent.data.FeedAttachment
import com.ayan.agent.data.FeedItem
import com.ayan.agent.data.FeedKind
import com.ayan.agent.data.PendingToolApproval
import com.ayan.agent.data.PendingUserQuestion
import com.ayan.agent.data.QueuedAgentRun
import com.ayan.agent.data.AgentEffort
import com.ayan.agent.data.SettingsStore
import com.ayan.agent.data.StreamingAnswerPreview
import com.ayan.agent.data.TransientNotice
import com.ayan.agent.data.WorkspaceAccessStatus
import com.ayan.agent.data.WorkspaceTools
import com.ayan.agent.data.formatCompactTokens
import com.ayan.agent.data.formatExactTokens
import com.ayan.agent.data.browser.SessionBrowserManager
import com.ayan.agent.data.github.GitHubClient
import com.ayan.agent.data.github.GitHubConnector
import com.ayan.agent.data.github.GitHubRepo
import com.ayan.agent.data.provider.ApiLimitException
import com.ayan.agent.data.provider.BuiltInProviders
import com.ayan.agent.data.provider.ChatAttachment
import com.ayan.agent.data.provider.DEFAULT_OLLAMA_BASE_URL
import com.ayan.agent.data.provider.ModelFetcher
import com.ayan.agent.data.provider.ModelInfo
import com.ayan.agent.data.provider.OllamaConnector
import com.ayan.agent.data.provider.ProviderConfig
import com.ayan.agent.data.provider.parseProviderErrorMessage
import com.ayan.agent.data.provider.popularModelsForProvider
import com.ayan.agent.ui.components.AgentThinkingShellCard
import com.ayan.agent.ui.components.AnimatedCommandIcon
import com.ayan.agent.ui.components.CommandVisualStatus
import com.ayan.agent.ui.components.CustomFilePickerDialog
import com.ayan.agent.ui.components.CustomPickerMode
import com.ayan.agent.ui.components.FormattedMessageContent
import com.ayan.agent.ui.components.GitHubConnectDialog
import com.ayan.agent.ui.components.GitHubRepoPickerDialog
import com.ayan.agent.ui.components.ModelPickerDialog
import com.ayan.agent.ui.components.ProviderPickerDialog
import com.ayan.agent.ui.components.StreamingFastMessageContent
import com.ayan.agent.ui.components.ThinkingWaveDots
import com.ayan.agent.ui.components.extractChatActionLinks
import com.ayan.agent.ui.theme.JetBrainsMonoFontFamily
import com.ayan.agent.ui.theme.SuccessGreen
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PendingAttachment(
    val name: String,
    val isImage: Boolean,
    val pathOrUri: String,
    val mimeType: String,
    val isContentUri: Boolean
)

class ChatDetailViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext get() = getApplication<Application>()
    private val sessionStore = ChatSessionStore(application)
    private val settingsStore = SettingsStore(application)

    val providerIdFlow: Flow<String> = settingsStore.providerId
    val modelIdFlow: Flow<String> = settingsStore.modelId
    val customProvidersFlow: Flow<List<ProviderConfig>> = settingsStore.customProviders
    val ollamaBaseUrlFlow: Flow<String> = settingsStore.ollamaBaseUrl
    val ollamaConnectedFlow: Flow<Boolean> = settingsStore.ollamaConnected
    val fetchedModelsMapFlow: Flow<Map<String, List<ModelInfo>>> = settingsStore.fetchedModelsMap
    val apiKeysMapFlow: Flow<Map<String, List<String>>> = settingsStore.apiKeysMap
    val autoApproveFlow: Flow<Boolean> = settingsStore.autoApprove
    val voiceLanguageModeFlow: Flow<String> = settingsStore.voiceLanguageMode
    val githubConnectedFlow: Flow<Boolean> = settingsStore.githubConnected
    val githubUsernameFlow: Flow<String> = settingsStore.githubUsername
    val githubSelectedRepoFlow: Flow<String> = settingsStore.githubSelectedRepo
    val githubSelectedBranchFlow: Flow<String> = settingsStore.githubSelectedBranch
    val githubReposFlow: Flow<List<GitHubRepo>> = settingsStore.githubRepos
    val baUnlimitedUnlockedFlow: Flow<Boolean> = settingsStore.baUnlimitedUnlocked
    val agentEffortFlow: Flow<AgentEffort> = settingsStore.agentEffort

    var currentSession by mutableStateOf<ChatSession?>(null)
        private set
    val feed = mutableStateListOf<FeedItem>()
    val pendingAttachments = mutableStateListOf<PendingAttachment>()

    var folderName by mutableStateOf<String?>(null)
        private set
    var folderPath by mutableStateOf<String?>(null)
        private set
    var folderUri by mutableStateOf<String?>(null)
        private set

    var busy by mutableStateOf(false)
        private set
    var agentStatusText by mutableStateOf("")
        private set
    var pendingApproval by mutableStateOf<PendingToolApproval?>(null)
        private set
    var pendingQuestion by mutableStateOf<PendingUserQuestion?>(null)
        private set
    var streamingPreview by mutableStateOf<StreamingAnswerPreview?>(null)
        private set
    var agentMemory by mutableStateOf<AgentMemory?>(null)
        private set
    var fetchingModels by mutableStateOf(false)
        private set
    var fetchModelsError by mutableStateOf<String?>(null)
        private set
    var githubBusy by mutableStateOf(false)
        private set
    var githubError by mutableStateOf<String?>(null)
        private set
    var apiKeysMap by mutableStateOf<Map<String, List<String>>>(emptyMap())
        private set
    var workspaceStatus by mutableStateOf<WorkspaceAccessStatus?>(null)
        private set
    var transientNotice by mutableStateOf<TransientNotice?>(null)
        private set
    var apiLimitWarning by mutableStateOf<ApiLimitWarningState?>(null)
        private set
    var todos by mutableStateOf<List<ClaudeTodoItem>>(emptyList())
        private set
    var activeSkills by mutableStateOf<List<String>>(emptyList())
        private set
    var hasClaudeMd by mutableStateOf(false)
        private set
    var claudeMdSource by mutableStateOf<String?>(null)
        private set
    var availableSkills by mutableStateOf<List<ClaudeSkill>>(ClaudeCodeSkills.builtInSkills)
        private set
    var skillsLoadedInMemory by mutableStateOf(false)
        private set
    var pipelineSnapshot by mutableStateOf<AgentPipelineSnapshot?>(null)
        private set

    private var stateObserverJob: Job? = null

    fun clearGitHubError() {
        githubError = null
    }

    fun connectGitHubToken(token: String, onConnected: () -> Unit = {}) {
        val clean = token.trim()
        if (clean.isEmpty() || githubBusy) return
        githubBusy = true
        githubError = null
        viewModelScope.launch {
            try {
                val account = GitHubClient.verifyTokenAndFetchUser(clean)
                settingsStore.setGitHubConnected(account, clean)
                val repos = runCatching { GitHubClient.fetchUserRepos(clean) }.getOrDefault(emptyList())
                settingsStore.saveGitHubRepos(repos)
                appendSystemMessage("GitHub সংযুক্ত হয়েছে: @${account.login} (${repos.size}টি রিপোজিটরি লোড হয়েছে)")
                onConnected()
            } catch (e: Exception) {
                githubError = e.message ?: "GitHub কানেক্ট করা যায়নি।"
            } finally {
                githubBusy = false
            }
        }
    }

    fun refreshGitHubRepos() {
        if (githubBusy) return
        githubBusy = true
        githubError = null
        viewModelScope.launch {
            try {
                val token = settingsStore.githubToken.first().trim()
                if (token.isEmpty()) {
                    githubError = "আগে GitHub কানেক্ট করুন।"
                } else {
                    val repos = GitHubClient.fetchUserRepos(token)
                    settingsStore.saveGitHubRepos(repos)
                }
            } catch (e: Exception) {
                githubError = e.message ?: "রিপোজিটরি লোড করা যায়নি।"
            } finally {
                githubBusy = false
            }
        }
    }

    fun selectGitHubRepo(repo: GitHubRepo) {
        viewModelScope.launch {
            settingsStore.setGitHubSelectedRepo(repo.fullName, repo.defaultBranch)
            appendSystemMessage("GitHub রিপোজিটরি সিলেক্ট হয়েছে: ${repo.fullName} (branch: ${repo.defaultBranch}) — এজেন্ট এখন এটি অ্যাক্সেস করতে পারবে।")
        }
    }

    fun clearGitHubRepo() {
        viewModelScope.launch {
            settingsStore.clearGitHubSelectedRepo()
            appendSystemMessage("সক্রিয় GitHub রিপোজিটরি সিলেকশন সরানো হয়েছে।")
        }
    }

    fun disconnectGitHub() {
        GitHubConnector.resetStage()
        viewModelScope.launch {
            settingsStore.disconnectGitHub()
            githubError = null
            appendSystemMessage("GitHub ডিসকানেক্ট করা হয়েছে। এজেন্টের GitHub অ্যাক্সেস এখন বন্ধ।")
        }
    }

    fun setAutoApprove(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoApprove(enabled)
        }
    }

    fun setVoiceLanguageMode(mode: VoiceLanguageMode) {
        viewModelScope.launch {
            settingsStore.setVoiceLanguageMode(mode.id)
        }
    }

    fun submitApproval(decision: ApprovalDecision) {
        val sid = currentSession?.id ?: return
        AgentExecutionManager.submitApproval(sid, decision)
    }

    fun submitQuestionAnswer(answer: String) {
        val sid = currentSession?.id ?: return
        AgentExecutionManager.submitUserQuestionAnswer(sid, answer)
    }

    fun dismissTransientNotice(noticeId: String) {
        val sid = currentSession?.id ?: return
        AgentExecutionManager.clearTransientNotice(sid, noticeId)
    }

    fun dismissApiLimitWarning() {
        val sid = currentSession?.id ?: return
        AgentExecutionManager.dismissApiLimitWarning(sid)
    }

    fun stopAgent() {
        val sid = currentSession?.id ?: return
        AgentExecutionManager.stopTask(appContext, sid)
    }

    fun clearAgentMemory() {
        val sess = currentSession ?: return
        if (busy) return
        viewModelScope.launch {
            val updated = sess.copy(agentMemory = null)
            currentSession = updated
            agentMemory = null
            skillsLoadedInMemory = false
            pipelineSnapshot = null
            sessionStore.saveSession(updated)
            appendSystemMessage("এজেন্ট মেমোরি ও পূর্বের চেকপয়েন্ট পরিষ্কার করা হয়েছে।")
        }
    }

    fun refreshWorkspaceStatus() {
        viewModelScope.launch {
            workspaceStatus = WorkspaceTools.diagnoseWorkspace(appContext, folderPath, folderUri, folderName)
            refreshClaudeContext()
        }
    }

    private suspend fun refreshClaudeContext() {
        val ctx = withContext(Dispatchers.IO) {
            ClaudeCodeSkills.ensureCatalogLoaded(appContext)
            ClaudeCodeSkills.loadWorkspaceContext(appContext, folderPath, folderUri)
        }
        claudeMdSource = ctx.claudeMdSource
        hasClaudeMd = !ctx.claudeMd.isNullOrBlank()
        availableSkills = ClaudeCodeSkills.allAvailableSkills(ctx.workspaceSkills, appContext)
    }

    fun loadSession(sessionId: String) {
        viewModelScope.launch {
            apiKeysMap = settingsStore.apiKeysMap.first()
            val existing = sessionStore.getById(sessionId)
            val session = existing ?: sessionStore.createSession(
                folderName = settingsStore.workFolderName.first(),
                folderPath = settingsStore.workFolderPath.first(),
                folderUri = settingsStore.workFolderUri.first(),
                providerId = settingsStore.providerId.first(),
                modelId = settingsStore.modelId.first().ifBlank { null }
            )
            currentSession = session
            feed.clear()
            feed.addAll(session.items)
            agentMemory = session.agentMemory
            skillsLoadedInMemory = session.agentMemory?.skillsLoaded == true
            pipelineSnapshot = null
            folderName = session.folderName ?: settingsStore.workFolderName.first()
            folderPath = session.folderPath ?: settingsStore.workFolderPath.first()
            folderUri = session.folderUri ?: settingsStore.workFolderUri.first()
            workspaceStatus = WorkspaceTools.diagnoseWorkspace(appContext, folderPath, folderUri, folderName)
            refreshClaudeContext()
            syncWorkspaceToSettings()
            observeLiveAgentState(session.id)
        }
    }

    private fun observeLiveAgentState(sessionId: String) {
        stateObserverJob?.cancel()
        stateObserverJob = viewModelScope.launch {
            AgentExecutionManager.stateFor(sessionId).collect { st ->
                busy = st.busy
                agentStatusText = st.statusText
                pendingApproval = st.pendingApproval
                pendingQuestion = st.pendingQuestion
                streamingPreview = st.streamingPreview
                transientNotice = st.transientNotice
                apiLimitWarning = st.apiLimitWarning
                todos = st.todos
                pipelineSnapshot = st.pipeline
                if (st.activeSkills.isNotEmpty()) {
                    activeSkills = st.activeSkills
                }
                if (st.hasClaudeMd) {
                    hasClaudeMd = true
                }
                if (st.skillsLoaded) {
                    skillsLoadedInMemory = true
                }
                if (st.agentMemory != null) {
                    agentMemory = st.agentMemory
                    if (st.agentMemory.skillsLoaded) {
                        skillsLoadedInMemory = true
                    }
                }
                if (st.workspaceStatus != null) {
                    workspaceStatus = st.workspaceStatus
                }
                val liveFeed = st.feedItems
                if (liveFeed != null) {
                    syncFeedInPlace(feed, liveFeed)
                }
            }
        }
    }

    private fun syncFeedInPlace(target: SnapshotStateList<FeedItem>, source: List<FeedItem>) {
        val shared = minOf(target.size, source.size)
        for (i in 0 until shared) {
            if (target[i] != source[i]) {
                target[i] = source[i]
            }
        }
        while (target.size > source.size) {
            target.removeAt(target.lastIndex)
        }
        if (source.size > target.size) {
            target.addAll(source.subList(target.size, source.size))
        }
    }

    fun refreshKeys() {
        viewModelScope.launch {
            apiKeysMap = settingsStore.apiKeysMap.first()
        }
    }

    fun selectLocalFolder(dir: File) {
        val name = dir.name.ifBlank { dir.absolutePath }
        folderName = name
        folderPath = dir.absolutePath
        folderUri = null
        viewModelScope.launch {
            settingsStore.setWorkFolderPath(dir.absolutePath, name)
            val status = WorkspaceTools.diagnoseWorkspace(appContext, folderPath, folderUri, folderName)
            workspaceStatus = status
            refreshClaudeContext()
            val msg = if (status.isReadable) {
                "ফোল্ডার সিলেক্ট হয়েছে: $name (${status.fileCount} files, ${status.dirCount} folders)"
            } else {
                "ফোল্ডার সিলেক্ট হয়েছে: $name — ফাইল পড়তে উপরের 'অনুমতি দিন' বাটনে ট্যাপ করুন।"
            }
            appendSystemMessage(msg)
        }
    }

    fun selectTreeUriFolder(uri: Uri) {
        val name = SettingsStore.resolveFolderDisplayName(appContext, uri.toString(), null)
        folderName = name
        folderPath = null
        folderUri = uri.toString()
        viewModelScope.launch {
            settingsStore.setWorkFolderUri(uri.toString())
            val status = WorkspaceTools.diagnoseWorkspace(appContext, folderPath, folderUri, folderName)
            workspaceStatus = status
            refreshClaudeContext()
            val msg = if (status.isReadable) {
                "ফোল্ডার সিলেক্ট হয়েছে: $name (${status.fileCount} files)"
            } else {
                "ফোল্ডার সিলেক্ট হয়েছে: $name"
            }
            appendSystemMessage(msg)
        }
    }

    fun syncWorkspaceToSettings() {
        viewModelScope.launch {
            when {
                !folderPath.isNullOrBlank() -> settingsStore.setWorkFolderPath(folderPath!!, folderName)
                !folderUri.isNullOrBlank() -> settingsStore.setWorkFolderUri(folderUri!!)
            }
        }
    }

    fun addLocalFileAttachment(file: File) {
        val ext = file.extension.lowercase()
        val isImg = ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
        val mime = when (ext) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "jpg", "jpeg" -> "image/jpeg"
            else -> "text/plain"
        }
        viewModelScope.launch {
            val cached = WorkspaceTools.cacheAttachmentLocally(
                context = appContext,
                displayName = file.name,
                isImage = isImg,
                sourcePathOrUri = file.absolutePath,
                mimeType = mime,
                isContentUri = false
            )
            if (!cached.readable) {
                appendSystemMessage("ফাইলটি পড়া যাচ্ছে না: ${file.name} — Storage অনুমতি দিন অথবা System Picker ব্যবহার করুন।")
                return@launch
            }
            pendingAttachments.add(
                PendingAttachment(
                    name = file.name,
                    isImage = cached.isImage,
                    pathOrUri = cached.cachedPath,
                    mimeType = cached.mimeType,
                    isContentUri = false
                )
            )
        }
    }

    fun addUriAttachment(uri: Uri, forceImage: Boolean) {
        viewModelScope.launch {
            val (mime, displayName) = withContext(Dispatchers.IO) {
                val resolver = appContext.contentResolver
                val m = resolver.getType(uri)
                    ?: if (forceImage) "image/jpeg" else "application/octet-stream"
                var name = uri.lastPathSegment ?: "attachment"
                runCatching {
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && c.moveToFirst()) {
                            name = c.getString(idx) ?: name
                        }
                    }
                }
                m to name
            }
            val isImg = forceImage || mime.startsWith("image/")
            val cached = WorkspaceTools.cacheAttachmentLocally(
                context = appContext,
                displayName = displayName,
                isImage = isImg,
                sourcePathOrUri = uri.toString(),
                mimeType = mime,
                isContentUri = true
            )
            if (!cached.readable) {
                appendSystemMessage("অ্যাটাচমেন্টটি পড়া যাচ্ছে না: $displayName — অনুগ্রহ করে ফাইলটি আবার সিলেক্ট করুন।")
                return@launch
            }
            pendingAttachments.add(
                PendingAttachment(
                    name = displayName,
                    isImage = cached.isImage,
                    pathOrUri = cached.cachedPath,
                    mimeType = cached.mimeType,
                    isContentUri = false
                )
            )
        }
    }

    fun removePendingAttachment(att: PendingAttachment) {
        pendingAttachments.remove(att)
    }

    fun selectProvider(id: String) {
        viewModelScope.launch {
            val prev = settingsStore.providerId.first()
            settingsStore.setProviderId(id)
            if (prev != id) {
                val curModel = settingsStore.modelId.first()
                val fetchedForNew = settingsStore.fetchedModelsMap.first()[id].orEmpty().map { it.id }
                val curatedForNew = popularModelsForProvider(id).map { it.id }
                val custom = settingsStore.customProviders.first()
                val newDefault = BuiltInProviders.byId(id, custom)?.defaultModel
                val isValidForNew = curModel.isNotBlank() &&
                    (curModel == newDefault || curModel in curatedForNew || curModel in fetchedForNew)
                if (!isValidForNew) {
                    settingsStore.setModelId("")
                }
            }
            fetchModelsError = null
            persistSession()
        }
    }

    fun selectModel(modelId: String) {
        viewModelScope.launch {
            settingsStore.setModelId(modelId)
            persistSession()
        }
    }

    fun selectModelWithFeedback(modelId: String, modelName: String) {
        viewModelScope.launch {
            settingsStore.setModelId(modelId)
            appendSystemMessage("মডেল পরিবর্তিত হয়েছে: $modelName\nএখন নিচের বক্সে প্রম্পট লিখে আবার চেষ্টা করুন।")
        }
    }

    fun switchProviderAndModelWithFeedback(providerId: String, modelId: String, label: String) {
        viewModelScope.launch {
            settingsStore.setProviderId(providerId)
            settingsStore.setModelId(modelId)
            fetchModelsError = null
            persistSession()
            appendSystemMessage("ফ্রি প্রোভাইডার ও মডেল পরিবর্তন হয়েছে: $label\nএখন আবার মেসেজ পাঠান বা কথা বলুন।")
        }
    }

    suspend fun unlockBaUnlimited(password: String): Boolean {
        return settingsStore.unlockBaUnlimited(password)
    }

    fun setAgentEffort(effort: AgentEffort) {
        viewModelScope.launch {
            settingsStore.setAgentEffort(effort)
        }
    }

    fun connectOllama() {
        OllamaConnector.startConnect(appContext)
    }

    fun fetchModels(providerId: String, customProviders: List<ProviderConfig>) {
        viewModelScope.launch {
            val ollamaUrl = settingsStore.ollamaBaseUrl.first()
            val provider = BuiltInProviders.byId(providerId, customProviders, ollamaUrl) ?: return@launch
            val key = apiKeysMap[providerId]?.firstOrNull().orEmpty()
            if (provider.requiresApiKey && key.isBlank()) {
                val fallback = popularModelsForProvider(provider.id)
                if (fallback.isNotEmpty() && settingsStore.fetchedModelsMap.first()[provider.id].isNullOrEmpty()) {
                    settingsStore.saveFetchedModels(provider.id, fallback)
                }
                fetchModelsError = "আগে Settings-এ ${provider.name}-এর API key যোগ করুন।"
                return@launch
            }
            fetchingModels = true
            fetchModelsError = null
            try {
                val list = ModelFetcher.fetchModels(provider, key)
                settingsStore.saveFetchedModels(provider.id, list)
            } catch (e: Exception) {
                val fallback = popularModelsForProvider(provider.id)
                if (fallback.isNotEmpty() && settingsStore.fetchedModelsMap.first()[provider.id].isNullOrEmpty()) {
                    settingsStore.saveFetchedModels(provider.id, fallback)
                }
                fetchModelsError = when (e) {
                    is ApiLimitException -> parseProviderErrorMessage(e.code, e.body)
                    else -> "Model fetch ব্যর্থ: ${e.message ?: "Unknown error"}"
                }
            } finally {
                fetchingModels = false
            }
        }
    }

    fun sendPrompt(prompt: String) {
        val rawClean = prompt.trim()
        val sess = currentSession ?: return
        if (busy || (rawClean.isBlank() && pendingAttachments.isEmpty())) return

        busy = true
        agentStatusText = "নির্দেশ প্রস্তুত করছে…"

        val attachedSnapshot = pendingAttachments.toList()
        pendingAttachments.clear()

        val feedAtts = attachedSnapshot.map {
            FeedAttachment(it.name, it.isImage, it.pathOrUri, it.mimeType)
        }
        val userDisplay = rawClean.ifBlank {
            attachedSnapshot.joinToString(", ") { it.name }
        }
        val agentPrompt = rawClean.ifBlank { userDisplay }
        feed.add(FeedItem(FeedKind.USER, userDisplay, feedAtts))

        viewModelScope.launch {
            if (sess.title.startsWith("Session ")) {
                val autoTitle = userDisplay.lineSequence().firstOrNull()?.take(36)?.trim().orEmpty()
                if (autoTitle.isNotEmpty()) {
                    currentSession = sess.copy(title = autoTitle)
                }
            }
            persistSession()
            val resolvedAttachments = resolveAttachments(attachedSnapshot)
            AgentRunService.startAgentTask(
                appContext,
                QueuedAgentRun(
                    sessionId = sess.id,
                    userPrompt = agentPrompt,
                    latestAttachments = resolvedAttachments,
                    isResume = false
                )
            )
        }
    }

    fun resumeCheckpoint() {
        val sess = currentSession ?: return
        if (busy) return
        busy = true
        agentStatusText = "পূর্বের মেমোরি থেকে কাজ শুরু হচ্ছে…"
        viewModelScope.launch {
            persistSession()
            AgentRunService.startAgentTask(
                appContext,
                QueuedAgentRun(
                    sessionId = sess.id,
                    userPrompt = agentMemory?.lastTaskGoal.orEmpty(),
                    latestAttachments = emptyList(),
                    isResume = true
                )
            )
        }
    }

    private suspend fun resolveAttachments(list: List<PendingAttachment>): List<ChatAttachment> =
        withContext(Dispatchers.IO) {
            list.map { att ->
                if (att.isImage) {
                    val (b64, effectiveMime) = WorkspaceTools.readImageAsVisionData(
                        appContext, att.pathOrUri, att.mimeType
                    )
                    ChatAttachment(
                        name = att.name,
                        mimeType = effectiveMime,
                        isImage = true,
                        base64Data = b64
                    )
                } else {
                    val bytes = runCatching {
                        if (att.isContentUri) {
                            appContext.contentResolver.openInputStream(Uri.parse(att.pathOrUri))?.use { it.readBytes() }
                        } else {
                            File(att.pathOrUri).takeIf { it.exists() && it.canRead() }?.readBytes()
                        }
                    }.getOrNull()
                    val text = bytes?.let {
                        val slice = if (it.size > 40_000) it.copyOf(40_000) else it
                        String(slice, Charsets.UTF_8)
                    }
                    ChatAttachment(
                        name = att.name,
                        mimeType = att.mimeType,
                        isImage = false,
                        textContent = text
                    )
                }
            }
        }

    private suspend fun appendSystemMessage(msg: String) {
        feed.add(FeedItem(FeedKind.SYSTEM, msg))
        persistSession()
    }

    private suspend fun persistSession() {
        val sess = currentSession ?: return
        val updated = sess.copy(
            folderName = folderName,
            folderPath = folderPath,
            folderUri = folderUri,
            providerId = settingsStore.providerId.first(),
            modelId = settingsStore.modelId.first().ifBlank { null },
            items = feed.filter { it.kind != FeedKind.THINKING },
            agentMemory = agentMemory ?: sess.agentMemory
        )
        currentSession = updated
        sessionStore.saveSession(updated)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatDetailScreen(
    sessionId: String,
    onBack: () -> Unit,
    onOpenEditor: () -> Unit
) {
    val vm: ChatDetailViewModel = viewModel()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val providerId by vm.providerIdFlow.collectAsState(initial = "openrouter")
    val modelId by vm.modelIdFlow.collectAsState(initial = "")
    val customProviders by vm.customProvidersFlow.collectAsState(initial = emptyList())
    val ollamaBaseUrl by vm.ollamaBaseUrlFlow.collectAsState(initial = DEFAULT_OLLAMA_BASE_URL)
    val ollamaConnected by vm.ollamaConnectedFlow.collectAsState(initial = false)
    val ollamaStage by OllamaConnector.stage.collectAsState()
    val autoApprove by vm.autoApproveFlow.collectAsState(initial = false)
    val savedVoiceModeId by vm.voiceLanguageModeFlow.collectAsState(initial = "auto")
    val githubConnected by vm.githubConnectedFlow.collectAsState(initial = false)
    val githubUsername by vm.githubUsernameFlow.collectAsState(initial = "")
    val githubSelectedRepo by vm.githubSelectedRepoFlow.collectAsState(initial = "")
    val githubSelectedBranch by vm.githubSelectedBranchFlow.collectAsState(initial = "main")
    val githubRepos by vm.githubReposFlow.collectAsState(initial = emptyList())
    val baUnlimitedUnlocked by vm.baUnlimitedUnlockedFlow.collectAsState(initial = false)
    val agentEffort by vm.agentEffortFlow.collectAsState(initial = AgentEffort.MEDIUM)

    val allProviders = remember(customProviders, ollamaBaseUrl) {
        BuiltInProviders.allProviders(customProviders, ollamaBaseUrl)
    }
    val activeProvider = remember(allProviders, providerId) {
        allProviders.find { it.id == providerId } ?: BuiltInProviders.list.first()
    }
    val displayModel = modelId.ifBlank { activeProvider.defaultModel }

    var showFolderDialog by remember { mutableStateOf(false) }
    var showFileDialog by remember { mutableStateOf(false) }
    var showProviderDialog by remember { mutableStateOf(false) }
    var showModelDialog by remember { mutableStateOf(false) }
    var showSkillsDialog by remember { mutableStateOf(false) }
    var showGitHubConnectDialog by remember { mutableStateOf(false) }
    var showGitHubRepoDialog by remember { mutableStateOf(false) }
    var showChatOptionsMenu by remember { mutableStateOf(false) }
    var showTodosBottomSheet by remember { mutableStateOf(false) }
    var askedNotifPerm by remember { mutableStateOf(false) }
    var inspectedActivityTimestamp by remember { mutableStateOf<Long?>(null) }
    var inspectedStepId by remember { mutableStateOf<String?>(null) }
    var pendingLinkToOpen by remember { mutableStateOf<String?>(null) }
    var selectedBottomTab by rememberSaveable { mutableIntStateOf(0) }
    var scrolledInitialSessionId by remember(sessionId) { mutableStateOf<String?>(null) }
    var autoScrollLockedOn by remember(sessionId) { mutableStateOf(true) }

    val activeSessionId = vm.currentSession?.id ?: sessionId
    val browserController = remember(activeSessionId) {
        SessionBrowserManager.forSession(activeSessionId)
    }
    val browserState by browserController.state.collectAsState()

    BackHandler(enabled = selectedBottomTab == 1) {
        if (!browserController.goBack()) {
            selectedBottomTab = 0
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) vm.addUriAttachment(uri, forceImage = true)
    }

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
            vm.selectTreeUriFolder(uri)
        }
    }

    val safFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) vm.addUriAttachment(uri, forceImage = false)
    }

    val allFilesPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        vm.refreshWorkspaceStatus()
    }
    val legacyPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        vm.refreshWorkspaceStatus()
    }
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    fun ensureNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotifPerm) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotifPerm = true
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshWorkspaceStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(sessionId) {
        vm.loadSession(sessionId)
    }
    var programmaticScrollActive by remember { mutableStateOf(false) }

    val isAtBottomLevel by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            if (total == 0) true
            else {
                val lastItem = info.visibleItemsInfo.lastOrNull()
                if (lastItem == null) false
                else lastItem.index == total - 1 &&
                    (lastItem.offset + lastItem.size - info.viewportEndOffset) <= 150
            }
        }
    }
    val showScrollToBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            total > 0 && !isAtBottomLevel
        }
    }
    val chatScrollNestedConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (available.y > 4f) {
                        // User swiped down to read older messages above -> unlock auto-scroll immediately
                        autoScrollLockedOn = false
                    } else if (available.y < -4f && isAtBottomLevel) {
                        // User scrolled down into the bottom level -> re-engage auto-scroll
                        autoScrollLockedOn = true
                    }
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { Triple(listState.isScrollInProgress, isAtBottomLevel, programmaticScrollActive) }
            .collect { (scrolling, atBottom, programmatic) ->
                if (scrolling && !programmatic && !atBottom) {
                    autoScrollLockedOn = false
                } else if (!scrolling && atBottom) {
                    autoScrollLockedOn = true
                }
            }
    }

    suspend fun scrollFeedToBottom(animateFirst: Boolean = false) {
        val total = vm.feed.size + (if (vm.streamingPreview != null) 1 else 0)
        if (total <= 0) return
        programmaticScrollActive = true
        try {
            if (animateFirst) {
                listState.animateScrollToItem(total - 1)
            } else {
                listState.scrollToItem(total - 1)
            }
            listState.scrollBy(100_000f)
            withFrameNanos { }
            delay(32)
            if (autoScrollLockedOn) {
                val latestTotal = vm.feed.size + (if (vm.streamingPreview != null) 1 else 0)
                if (latestTotal > 0) {
                    listState.scrollToItem(latestTotal - 1)
                    listState.scrollBy(100_000f)
                }
            }
        } finally {
            programmaticScrollActive = false
        }
    }

    LaunchedEffect(vm.currentSession?.id, vm.feed.size) {
        val loadedId = vm.currentSession?.id ?: return@LaunchedEffect
        val total = vm.feed.size + (if (vm.streamingPreview != null) 1 else 0)
        if (loadedId == sessionId && total > 0 && scrolledInitialSessionId != loadedId) {
            scrolledInitialSessionId = loadedId
            autoScrollLockedOn = true
            scrollFeedToBottom()
        }
    }
    LaunchedEffect(selectedBottomTab) {
        if (selectedBottomTab == 0 && autoScrollLockedOn) {
            scrollFeedToBottom()
        }
    }

    val lastFeedItem = vm.feed.lastOrNull()
    val lastActivityOutputLen = lastFeedItem?.safeActivities()?.lastOrNull()?.output?.length ?: 0
    val streamPreview = vm.streamingPreview
    LaunchedEffect(
        vm.feed.size,
        streamPreview?.timestamp,
        streamPreview?.thinkingText?.length?.div(32),
        streamPreview?.answerText?.length?.div(32),
        streamPreview?.liveCodePreview?.length?.div(40),
        streamPreview?.activeToolName,
        lastFeedItem?.timestamp,
        lastFeedItem?.text?.length?.div(40),
        lastActivityOutputLen / 60,
        vm.pendingQuestion?.id,
        vm.pendingApproval?.id,
        vm.busy
    ) {
        val total = vm.feed.size + (if (vm.streamingPreview != null) 1 else 0)
        if (total <= 0) return@LaunchedEffect
        val userJustSent = vm.feed.lastOrNull()?.kind == FeedKind.USER
        if (userJustSent) {
            autoScrollLockedOn = true
            scrollFeedToBottom()
        } else if (autoScrollLockedOn) {
            scrollFeedToBottom()
        }
    }

    val agentBrowserActive = browserState.isAgentControlling || (vm.busy && browserState.agentActions.isNotEmpty())

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 2.dp,
                modifier = Modifier.testTag("session_bottom_navigation")
            ) {
                NavigationBarItem(
                    selected = selectedBottomTab == 0,
                    onClick = { selectedBottomTab = 0 },
                    icon = {
                        Icon(
                            imageVector = if (selectedBottomTab == 0) Icons.Filled.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                            contentDescription = "Chat"
                        )
                    },
                    label = { Text("Chat") },
                    modifier = Modifier.testTag("session_tab_chat")
                )
                NavigationBarItem(
                    selected = selectedBottomTab == 1,
                    onClick = { selectedBottomTab = 1 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (agentBrowserActive) {
                                    Badge()
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (selectedBottomTab == 1) Icons.Filled.Public else Icons.Outlined.Public,
                                contentDescription = "Browser"
                            )
                        }
                    },
                    label = { Text("Browser") },
                    modifier = Modifier.testTag("session_tab_browser")
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
        ) {
            // Keep Chrome WebView & DevTools bridge mounted once opened or used by Agent
            val shouldMountBrowser = selectedBottomTab == 1 ||
                browserState.isAgentControlling ||
                browserState.agentActions.isNotEmpty() ||
                browserController.hasAnyLiveWebView()
            if (shouldMountBrowser) {
                BrowserTabScreen(
                    controller = browserController,
                    isVisibleToUser = selectedBottomTab == 1,
                    onBackToChat = { selectedBottomTab = 0 },
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(if (selectedBottomTab == 1) 1f else 0f)
                )
            }

            if (selectedBottomTab == 0) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(1f)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            navigationIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                    }
                                    Image(
                                        painter = painterResource(id = R.drawable.app_icon),
                                        contentDescription = "Ayan Agent",
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(
                                                1.dp,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                                RoundedCornerShape(8.dp)
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                            },
                            title = {
                                val ws = vm.workspaceStatus
                                val sessionTitle = vm.currentSession?.title?.ifBlank { null } ?: "Ayan Agent"
                                val cleanSubtitle = remember(
                                    vm.folderName,
                                    ws?.isReadable,
                                    ws?.fileCount,
                                    ws?.needsStoragePermission,
                                    displayModel,
                                    githubConnected,
                                    githubSelectedRepo
                                ) {
                                    val base = when {
                                        vm.folderName.isNullOrBlank() -> displayModel
                                        ws?.needsStoragePermission == true -> "${vm.folderName} • অনুমতি প্রয়োজন"
                                        ws?.isReadable == true -> "${vm.folderName} • ${ws.fileCount} files"
                                        else -> vm.folderName!!
                                    }
                                    if (githubConnected && githubSelectedRepo.isNotBlank()) {
                                        "$base • ${githubSelectedRepo.substringAfter('/')}"
                                    } else {
                                        base
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = sessionTitle,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = cleanSubtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ws?.needsStoragePermission == true) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = {
                                        vm.syncWorkspaceToSettings()
                                        onOpenEditor()
                                    },
                                    modifier = Modifier.testTag("chat_open_editor_button")
                                ) {
                                    Icon(Icons.Default.Code, contentDescription = "Open Code Editor")
                                }

                                Box {
                                    IconButton(
                                        onClick = { showChatOptionsMenu = true },
                                        modifier = Modifier.testTag("chat_options_menu_button")
                                    ) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "Chat Options")
                                    }
                                    DropdownMenu(
                                        expanded = showChatOptionsMenu,
                                        onDismissRequest = { showChatOptionsMenu = false }
                                    ) {
                                        val ws = vm.workspaceStatus
                                        DropdownMenuItem(
                                            text = {
                                                Column(modifier = Modifier.widthIn(max = 220.dp)) {
                                                    Text(
                                                        text = "Folder সিলেক্ট / পরিবর্তন",
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                                    )
                                                    Text(
                                                        text = when {
                                                            vm.folderName.isNullOrBlank() -> "কোনো ফোল্ডার সিলেক্ট করা নেই"
                                                            ws?.isReadable == true -> "${vm.folderName} • ${ws.fileCount} files"
                                                            ws?.needsStoragePermission == true -> "${vm.folderName} • অনুমতি প্রয়োজন"
                                                            else -> vm.folderName!!
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (ws?.needsStoragePermission == true) MaterialTheme.colorScheme.error
                                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (!vm.folderName.isNullOrBlank()) Icons.Default.Folder else Icons.Default.FolderOpen,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            },
                                            modifier = Modifier.testTag("chat_folder_button"),
                                            onClick = {
                                                showChatOptionsMenu = false
                                                showFolderDialog = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                Column(modifier = Modifier.widthIn(max = 220.dp)) {
                                                    Text(
                                                        text = "GitHub ও রিপোজিটরি",
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                                    )
                                                    Text(
                                                        text = when {
                                                            !githubConnected -> "সংযুক্ত নয় — কানেক্ট করতে ট্যাপ করুন"
                                                            githubSelectedRepo.isNotBlank() -> "@$githubUsername • $githubSelectedRepo ($githubSelectedBranch)"
                                                            else -> "@$githubUsername • রিপোজিটরি সিলেক্ট করুন"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (githubConnected) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.Code,
                                                    contentDescription = null,
                                                    tint = if (githubConnected) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            },
                                            modifier = Modifier.testTag("chat_github_button"),
                                            onClick = {
                                                showChatOptionsMenu = false
                                                vm.clearGitHubError()
                                                if (githubConnected) {
                                                    showGitHubRepoDialog = true
                                                    if (githubRepos.isEmpty()) vm.refreshGitHubRepos()
                                                } else {
                                                    showGitHubConnectDialog = true
                                                }
                                            }
                                        )
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = {
                                                Column(modifier = Modifier.widthIn(max = 200.dp)) {
                                                    Text(
                                                        text = "অটো অ্যাপ্রুভ (Auto-Approve)",
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                                    )
                                                    Text(
                                                        text = if (autoApprove) "চালু: অনুমতি ছাড়াই কাজ করবে"
                                                        else "বন্ধ: প্রতিটি এডিটে অনুমতি চাইবে",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            },
                                            trailingIcon = {
                                                Switch(
                                                    checked = autoApprove,
                                                    onCheckedChange = { vm.setAutoApprove(it) }
                                                )
                                            },
                                            modifier = Modifier.testTag("chat_auto_approve_toggle"),
                                            onClick = { vm.setAutoApprove(!autoApprove) }
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                Column(modifier = Modifier.widthIn(max = 220.dp)) {
                                                    Text(
                                                        text = "Agent Skills (${vm.availableSkills.size}+)",
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                                    )
                                                    Text(
                                                        text = if (vm.skillsLoadedInMemory) "মেমোরিতে অটো-রেডি আছে"
                                                        else "GitHub ও Claude Code স্কিল ইঞ্জিন",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.AutoAwesome,
                                                    contentDescription = null,
                                                    tint = ClaudeTerracotta
                                                )
                                            },
                                            onClick = {
                                                showChatOptionsMenu = false
                                                showSkillsDialog = true
                                            }
                                        )
                                        val mem = vm.agentMemory
                                        if (mem != null && (mem.completedSteps.isNotEmpty() || mem.modifiedFiles.isNotEmpty())) {
                                            HorizontalDivider()
                                            DropdownMenuItem(
                                                text = {
                                                    Column {
                                                        Text(
                                                            text = "মেমোরি রিসেট করুন",
                                                            style = MaterialTheme.typography.bodyMedium
                                                        )
                                                        Text(
                                                            text = "${mem.completedSteps.size} ধাপ • ${mem.modifiedFiles.size} ফাইল সংরক্ষিত",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                },
                                                enabled = !vm.busy,
                                                onClick = {
                                                    showChatOptionsMenu = false
                                                    vm.clearAgentMemory()
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        val memForTokens = vm.agentMemory
                        val promptTokens = memForTokens?.promptTokensUsed ?: 0L
                        val completionTokens = memForTokens?.completionTokensUsed ?: 0L
                        val totalTokens = (memForTokens?.totalTokensUsed ?: 0L).let {
                            if (it > 0L) it else (promptTokens + completionTokens)
                        }
                        SessionTokenUsageBar(
                            promptTokens = promptTokens,
                            completionTokens = completionTokens,
                            totalTokens = totalTokens,
                            modelLabel = displayModel
                        )

                        AnimatedVisibility(
                            visible = vm.todos.isNotEmpty(),
                            enter = fadeIn(tween(180)) + expandVertically(),
                            exit = fadeOut(tween(160)) + shrinkVertically()
                        ) {
                            TopTodoProgressBar(
                                todos = vm.todos,
                                onClick = { showTodosBottomSheet = true }
                            )
                        }

                        AnimatedVisibility(visible = vm.workspaceStatus?.needsStoragePermission == true) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .testTag("chat_storage_permission_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "ফোল্ডারের ফাইল দেখতে Storage অ্যাক্সেস অনুমতি দিন (অথবা SAF ব্যবহার করুন)।",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = { safFolderPicker.launch(null) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text("SAF", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Button(
                                        onClick = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                                allFilesPermLauncher.launch(
                                                    Intent(
                                                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                                        Uri.parse("package:${context.packageName}")
                                                    )
                                                )
                                            } else {
                                                legacyPermLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("chat_grant_storage_button")
                                    ) {
                                        Text("অনুমতি দিন", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .nestedScroll(chatScrollNestedConnection)
                                    .padding(horizontal = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(vertical = 12.dp)
                            ) {
                                itemsIndexed(
                                    items = vm.feed,
                                    key = { idx, item -> "${idx}_${item.timestamp}" }
                                ) { _, item ->
                                    FeedMessageRow(
                                        item = item,
                                        activeProviderId = activeProvider.id,
                                        onSelectQuickModel = { id, name -> vm.selectModelWithFeedback(id, name) },
                                        onSwitchQuickProvider = { provId, modId, label ->
                                            vm.switchProviderAndModelWithFeedback(provId, modId, label)
                                        },
                                        onOpenProviderPicker = { showProviderDialog = true },
                                        onInspectActivity = { ts ->
                                            inspectedActivityTimestamp = ts
                                            inspectedStepId = null
                                        },
                                        onOpenLinkRequest = { url -> pendingLinkToOpen = url }
                                    )
                                }
                                val livePreview = vm.streamingPreview
                                if (livePreview != null) {
                                    item(key = "streaming_live_bubble") {
                                        StreamingBubbleRow(preview = livePreview)
                                    }
                                }
                            }

                            androidx.compose.animation.AnimatedVisibility(
                                visible = showScrollToBottom,
                                enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                                exit = fadeOut(tween(180)) + slideOutVertically { it / 2 },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 14.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    tonalElevation = 6.dp,
                                    shadowElevation = 6.dp,
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            autoScrollLockedOn = true
                                            coroutineScope.launch {
                                                scrollFeedToBottom(animateFirst = true)
                                            }
                                        }
                                        .testTag("chat_scroll_to_bottom_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowDownward,
                                            contentDescription = "Scroll to bottom",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "নিচে যান",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }

                        // One-shot auto-dismissing API limit / fallback notice (never saved in chat history)
                        val currentTransient = vm.transientNotice
                        AnimatedVisibility(
                            visible = currentTransient != null,
                            enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                            exit = fadeOut(tween(180)) + slideOutVertically { it / 2 }
                        ) {
                            if (currentTransient != null) {
                                TransientNoticeBanner(
                                    notice = currentTransient,
                                    onDismiss = { vm.dismissTransientNotice(currentTransient.id) }
                                )
                            }
                        }

                        // Interactive Approval Card (shown whenever Auto-Approve is OFF and a mutating/shell tool awaits approval)
                        val approval = vm.pendingApproval
                        AnimatedVisibility(visible = approval != null) {
                            if (approval != null) {
                                ToolApprovalCard(
                                    approval = approval,
                                    onApproveOnce = { vm.submitApproval(ApprovalDecision.APPROVE_ONCE) },
                                    onApproveAll = { vm.submitApproval(ApprovalDecision.APPROVE_ALL) },
                                    onReject = { vm.submitApproval(ApprovalDecision.REJECT) }
                                )
                            }
                        }

                        // Interactive Clarifying Question Card (shown when the agent uses ask_user)
                        val question = vm.pendingQuestion
                        AnimatedVisibility(visible = question != null) {
                            if (question != null) {
                                UserQuestionCard(
                                    question = question,
                                    onSubmitAnswer = { answer -> vm.submitQuestionAnswer(answer) },
                                    onSkip = { vm.submitQuestionAnswer("নিজের বিবেচনায় সেরা সিদ্ধান্ত নিয়ে এগিয়ে যাও।") }
                                )
                            }
                        }

                        // Persistent Checkpoint Resume Banner (when stopped by user or interrupted by model/limit error)
                        val mem = vm.agentMemory
                        val canResumeCheckpoint = !vm.busy &&
                            approval == null &&
                            question == null &&
                            mem != null &&
                            mem.status in listOf("PAUSED_BY_USER", "INTERRUPTED_ERROR") &&
                            (mem.lastTaskGoal.isNotBlank() || mem.completedSteps.isNotEmpty())
                        AnimatedVisibility(visible = canResumeCheckpoint) {
                            if (mem != null) {
                                CheckpointResumeBanner(
                                    memory = mem,
                                    currentModel = displayModel,
                                    onResume = {
                                        ensureNotificationPermissionIfNeeded()
                                        vm.resumeCheckpoint()
                                    }
                                )
                            }
                        }

                        val elapsedSecondsFlow = remember(activeSessionId) {
                            AgentExecutionManager.elapsedSecondsFor(activeSessionId)
                        }
                        // Isolated Composer Dock — typing & 1s timer ticks never recompose the message LazyColumn above
                        ChatComposerDock(
                            busy = vm.busy,
                            agentStatusText = vm.agentStatusText,
                            elapsedSecondsFlow = elapsedSecondsFlow,
                            pendingAttachments = vm.pendingAttachments,
                            activeProviderName = activeProvider.name,
                            displayModel = displayModel,
                            agentEffort = agentEffort,
                            skillsCount = vm.availableSkills.size,
                            onRemoveAttachment = { vm.removePendingAttachment(it) },
                            onPickImage = {
                                imagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onPickFile = { showFileDialog = true },
                            onOpenSkills = { showSkillsDialog = true },
                            onSendPrompt = { text ->
                                ensureNotificationPermissionIfNeeded()
                                vm.sendPrompt(text)
                            },
                            onStopAgent = { vm.stopAgent() },
                            onOpenProviderPicker = {
                                vm.refreshKeys()
                                showProviderDialog = true
                            },
                            onOpenModelPicker = {
                                vm.refreshKeys()
                                showModelDialog = true
                            },
                            onSelectEffort = { vm.setAgentEffort(it) },
                            savedVoiceMode = VoiceLanguageMode.fromId(savedVoiceModeId),
                            onPersistVoiceMode = { vm.setVoiceLanguageMode(it) }
                        )
                    }
                }
            }
        }
    }

    if (showFolderDialog) {
        CustomFilePickerDialog(
            mode = CustomPickerMode.FOLDER,
            initialPath = vm.folderPath,
            onPickFolder = { vm.selectLocalFolder(it) },
            onOpenSystemPicker = { safFolderPicker.launch(null) },
            onDismiss = { showFolderDialog = false }
        )
    }

    if (showFileDialog) {
        CustomFilePickerDialog(
            mode = CustomPickerMode.FILE,
            initialPath = vm.folderPath,
            onPickFile = { vm.addLocalFileAttachment(it) },
            onOpenSystemPicker = { safFilePicker.launch(arrayOf("*/*")) },
            onDismiss = { showFileDialog = false }
        )
    }

    if (showProviderDialog) {
        ProviderPickerDialog(
            providers = allProviders,
            selectedProviderId = activeProvider.id,
            keyCounts = vm.apiKeysMap.mapValues { it.value.size },
            ollamaConnected = ollamaConnected,
            baUnlimitedUnlocked = baUnlimitedUnlocked,
            onUnlockBaUnlimited = { pass -> vm.unlockBaUnlimited(pass) },
            onConnectOllama = {
                vm.connectOllama()
                showModelDialog = true
            },
            onSelectProvider = { chosenId -> vm.selectProvider(chosenId) },
            onDismiss = { showProviderDialog = false }
        )
    }

    if (showModelDialog) {
        val fetchedModelsMap by vm.fetchedModelsMapFlow.collectAsState(initial = emptyMap())
        val activeModels = fetchedModelsMap[activeProvider.id].orEmpty()
        val hasActiveKey = vm.apiKeysMap[activeProvider.id]?.isNotEmpty() == true
        var autoFetchedForId by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(activeProvider.id, activeModels.isEmpty(), hasActiveKey) {
            if (activeModels.isEmpty() &&
                autoFetchedForId != activeProvider.id &&
                !vm.fetchingModels &&
                (!activeProvider.requiresApiKey || hasActiveKey)
            ) {
                autoFetchedForId = activeProvider.id
                vm.fetchModels(activeProvider.id, customProviders)
            }
        }
        ModelPickerDialog(
            providerId = activeProvider.id,
            providerName = activeProvider.name,
            models = activeModels,
            selectedModelId = displayModel,
            isFetching = vm.fetchingModels,
            fetchError = vm.fetchModelsError,
            hasApiKey = hasActiveKey,
            requiresApiKey = activeProvider.requiresApiKey,
            providerApiKeyUrl = activeProvider.resolvedApiKeyUrl(),
            isOllama = activeProvider.id == "ollama",
            ollamaConnected = ollamaConnected,
            ollamaConnectStage = ollamaStage,
            onConnectOllama = { vm.connectOllama() },
            onFetchModels = { vm.fetchModels(activeProvider.id, customProviders) },
            onSelectModel = { chosenModel -> vm.selectModel(chosenModel) },
            onDismiss = { showModelDialog = false }
        )
    }

    if (showTodosBottomSheet && vm.todos.isNotEmpty()) {
        TodosModalBottomSheet(
            todos = vm.todos,
            onDismiss = { showTodosBottomSheet = false }
        )
    }

    val inspectedFeedItem = inspectedActivityTimestamp?.let { ts ->
        vm.feed.firstOrNull { it.kind == FeedKind.ACTIVITY && it.timestamp == ts }
    }
    if (inspectedFeedItem != null) {
        ActivityInspectorDialog(
            item = inspectedFeedItem,
            selectedStepId = inspectedStepId,
            onSelectStep = { id -> inspectedStepId = id },
            onDismiss = {
                inspectedActivityTimestamp = null
                inspectedStepId = null
            }
        )
    }

    if (showSkillsDialog) {
        ClaudeSkillsInspectorDialog(
            skills = vm.availableSkills,
            activeSkillNames = vm.activeSkills,
            hasClaudeMd = vm.hasClaudeMd,
            claudeMdSource = vm.claudeMdSource,
            skillsLoadedInMemory = vm.skillsLoadedInMemory,
            onDismiss = { showSkillsDialog = false }
        )
    }

    if (showGitHubConnectDialog) {
        GitHubConnectDialog(
            connected = githubConnected,
            username = githubUsername,
            selectedRepo = githubSelectedRepo,
            busy = vm.githubBusy,
            errorMessage = vm.githubError,
            onConnectToken = { token ->
                vm.connectGitHubToken(token) {
                    showGitHubConnectDialog = false
                    showGitHubRepoDialog = true
                }
            },
            onDisconnect = {
                vm.disconnectGitHub()
                showGitHubConnectDialog = false
            },
            onOpenRepoPicker = {
                showGitHubRepoDialog = true
                if (githubRepos.isEmpty()) vm.refreshGitHubRepos()
            },
            onDismiss = { showGitHubConnectDialog = false }
        )
    }

    if (showGitHubRepoDialog) {
        GitHubRepoPickerDialog(
            username = githubUsername,
            repos = githubRepos,
            selectedRepoFullName = githubSelectedRepo,
            loading = vm.githubBusy,
            errorMessage = vm.githubError,
            onRefresh = { vm.refreshGitHubRepos() },
            onSelectRepo = { repo -> vm.selectGitHubRepo(repo) },
            onClearSelection = { vm.clearGitHubRepo() },
            onOpenConnectionSettings = { showGitHubConnectDialog = true },
            onDismiss = { showGitHubRepoDialog = false }
        )
    }

    val activeApiWarning = vm.apiLimitWarning
    if (activeApiWarning != null) {
        var showRawErrorDetails by remember(activeApiWarning.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { vm.dismissApiLimitWarning() },
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "API Limit or Connection Warning",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = activeApiWarning.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = activeApiWarning.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (activeApiWarning.providerName.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = activeApiWarning.providerName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (activeApiWarning.modelId.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = activeApiWarning.modelId,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (activeApiWarning.httpCode != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)
                            ) {
                                Text(
                                    text = "HTTP ${activeApiWarning.httpCode}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (activeApiWarning.rotatedKeysCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "${activeApiWarning.rotatedKeysCount + 1}টি Key পরীক্ষিত",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (activeApiWarning.rawServerResponse.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showRawErrorDetails = !showRawErrorDetails }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (showRawErrorDetails) "সার্ভার রেসপন্স লুকান" else "সার্ভার রেসপন্স দেখুন",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = if (showRawErrorDetails) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = "Toggle raw error details",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        AnimatedVisibility(visible = showRawErrorDetails) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = activeApiWarning.rawServerResponse,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 160.dp)
                                            .verticalScroll(rememberScrollState())
                                            .padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            vm.dismissApiLimitWarning()
                            vm.refreshKeys()
                            showProviderDialog = true
                        },
                        modifier = Modifier.testTag("api_warning_switch_provider_button")
                    ) {
                        Text("প্রোভাইডার")
                    }
                    Button(
                        onClick = {
                            vm.dismissApiLimitWarning()
                            vm.refreshKeys()
                            showModelDialog = true
                        },
                        modifier = Modifier.testTag("api_warning_switch_model_button")
                    ) {
                        Text("মডেল পরিবর্তন")
                    }
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { vm.dismissApiLimitWarning() },
                    modifier = Modifier.testTag("api_warning_dismiss_button")
                ) {
                    Text("ঠিক আছে")
                }
            }
        )
    }

    val linkPromptUrl = pendingLinkToOpen
    if (linkPromptUrl != null) {
        AlertDialog(
            onDismissRequest = { pendingLinkToOpen = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.OpenInBrowser,
                    contentDescription = "Open link permission",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = "লিংক ওপেন পারমিশন",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "আপনি কি এই লিংকটি অ্যাপের ব্রাউজারে ওপেন করতে চান?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = linkPromptUrl,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = linkPromptUrl.trim()
                        pendingLinkToOpen = null
                        browserController.loadUrlInActiveTab(context, target)
                        selectedBottomTab = 1
                    },
                    modifier = Modifier.testTag("link_confirm_ok_button")
                ) {
                    Text("ইন-অ্যাপ ব্রাউজার")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val target = linkPromptUrl.trim()
                            pendingLinkToOpen = null
                            val openedChrome = runCatching {
                                val chromeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                                    setPackage("com.android.chrome")
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(chromeIntent)
                                true
                            }.getOrDefault(false)
                            if (!openedChrome) {
                                runCatching {
                                    val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(fallbackIntent)
                                }
                            }
                        }
                    ) {
                        Text("Chrome")
                    }
                    OutlinedButton(
                        onClick = { pendingLinkToOpen = null },
                        modifier = Modifier.testTag("link_confirm_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedMessageRow(
    item: FeedItem,
    activeProviderId: String,
    onSelectQuickModel: (String, String) -> Unit,
    onSwitchQuickProvider: (String, String, String) -> Unit,
    onOpenProviderPicker: () -> Unit,
    onInspectActivity: (Long) -> Unit,
    onOpenLinkRequest: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isUser = item.kind == FeedKind.USER
    var copiedAnswer by remember(item.timestamp) { mutableStateOf(false) }

    LaunchedEffect(copiedAnswer) {
        if (copiedAnswer) {
            delay(1500)
            copiedAnswer = false
        }
    }

    if (item.kind == FeedKind.ACTIVITY) {
        val steps = item.safeActivities()
        if (steps.size <= 1) {
            AgentSingleCommandCard(
                item = item,
                step = steps.firstOrNull(),
                modifier = modifier
            )
        } else {
            AgentActivityGroupCard(
                item = item,
                onClick = { onInspectActivity(item.timestamp) },
                modifier = modifier
            )
        }
    } else if (item.kind == FeedKind.FILE || item.kind == FeedKind.COMMAND) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp)
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (item.kind == FeedKind.COMMAND) Icons.Default.Terminal else Icons.Default.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = item.text,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    } else if (isUser) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Card(
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 5.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.widthIn(max = 310.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    AttachmentBadges(attachments = item.attachments, isUser = true)
                    SelectionContainer {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.app_icon),
                    contentDescription = "Ayan Agent",
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (item.kind == FeedKind.SYSTEM) "System" else "Ayan Agent",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (item.kind == FeedKind.SYSTEM) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                if (item.kind == FeedKind.ANSWER && item.text.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Ayan Agent", item.text))
                                copiedAnswer = true
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = if (copiedAnswer) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = "Copy response",
                            tint = if (copiedAnswer) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (copiedAnswer) "Copied" else "Copy",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (copiedAnswer) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = when (item.kind) {
                        FeedKind.THINKING -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        FeedKind.ANSWER -> MaterialTheme.colorScheme.surfaceContainerLow
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    AttachmentBadges(attachments = item.attachments, isUser = false)
                    if (item.kind == FeedKind.THINKING) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ThinkingWaveDots()
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (item.kind == FeedKind.ANSWER) {
                        val thinkingText = item.safeThinkingText()
                        if (thinkingText.isNotBlank()) {
                            AgentThinkingShellCard(
                                thinkingText = thinkingText,
                                isStreaming = false,
                                isThinkingActive = false,
                                initiallyExpanded = false,
                                keyHint = item.timestamp,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                        }
                        SelectionContainer {
                            FormattedMessageContent(
                                text = item.text,
                                textColor = MaterialTheme.colorScheme.onSurface,
                                onOpenLinkRequest = onOpenLinkRequest
                            )
                        }
                        val actionLinks = remember(item.text) { extractChatActionLinks(item.text) }
                        if (actionLinks.isNotEmpty()) {
                            DisableSelection {
                                Spacer(modifier = Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    actionLinks.forEach { link ->
                                        OutlinedButton(
                                            onClick = { onOpenLinkRequest(link.url) },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                            ),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                                contentColor = MaterialTheme.colorScheme.primary
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("chat_action_link_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.OpenInBrowser,
                                                contentDescription = "Open link",
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = link.label,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.widthIn(max = 220.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val isErrorSys = item.text.startsWith("Rate Limit") ||
                            item.text.startsWith("Provider Error") ||
                            item.text.startsWith("Authentication Error") ||
                            item.text.startsWith("Insufficient Balance") ||
                            item.text.startsWith("অ্যাক্সেস অনুমতি নেই") ||
                            item.text.startsWith("রেট লিমিট") ||
                            item.text.startsWith("মডেল সীমাবদ্ধতা") ||
                            item.text.startsWith("সার্ভার থেকে উত্তর") ||
                            item.text.startsWith("API Key") ||
                            item.text.startsWith("Settings-এ") ||
                            item.text.startsWith("BA UNLIMITED লক") ||
                            item.text.startsWith("অনুরোধ প্রসেস") ||
                            item.text.startsWith("Ollama সার্ভার") ||
                            item.text.startsWith("অনুমোদন দেওয়া হয়নি") ||
                            item.text.startsWith("উত্তর পাওয়া যায়নি") ||
                            item.text.startsWith("এজেন্ট টুল স্টেপ")
                        val isStoppedSys = item.text.startsWith("ব্যবহারকারীর অনুরোধে")
                        val isQuestionSys = item.text.startsWith("প্রশ্ন:")
                        val isSuccessSys = item.text.startsWith("Auto-Approve")
                        val sysIcon = when {
                            isStoppedSys -> R.drawable.ic_svg_stop_circle to MaterialTheme.colorScheme.onSurfaceVariant
                            isQuestionSys -> R.drawable.ic_svg_question to MaterialTheme.colorScheme.primary
                            isSuccessSys -> R.drawable.ic_svg_check_circle to Color(0xFF16A34A)
                            isErrorSys -> R.drawable.ic_svg_warning to MaterialTheme.colorScheme.error
                            else -> null
                        }
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (sysIcon != null) {
                                Icon(
                                    painter = painterResource(id = sysIcon.first),
                                    contentDescription = null,
                                    tint = sysIcon.second,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(17.dp)
                                )
                            }
                            SelectionContainer(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    val showQuickRecovery = item.kind == FeedKind.SYSTEM && (
                        item.text.contains("সমাধান:") ||
                            item.text.contains("Key ছাড়াই ফ্রি") ||
                            item.text.contains("(401)") ||
                            item.text.contains("(402)") ||
                            item.text.contains("(403)") ||
                            item.text.contains("(429)") ||
                            item.text.contains("API Key")
                        )
                    if (showQuickRecovery) {
                        val isAuthOrBalanceOrOllama = activeProviderId == "ollama" ||
                            item.text.contains("401") ||
                            item.text.contains("402") ||
                            item.text.contains("403") ||
                            item.text.contains("API Key")
                        val quickFixModels = remember(activeProviderId, isAuthOrBalanceOrOllama) {
                            if (isAuthOrBalanceOrOllama) emptyList()
                            else popularModelsForProvider(activeProviderId).take(3)
                        }
                        DisableSelection {
                            Column {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_svg_lightbulb),
                                        contentDescription = "Quick Fix",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "এক ট্যাপে চালু ফ্রি প্রোভাইডার বা মডেল বেছে নিন:",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier
                                            .heightIn(min = 36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onOpenProviderPicker() }
                                            .testTag("feed_quick_switch_provider_chip")
                                    ) {
                                        Text(
                                            text = "সব প্রোভাইডার",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                                        )
                                    }
                                    listOf(
                                        Triple("free_ai", "auto-coding", "Free.ai (Auto Coding)"),
                                        Triple("kilo", "nvidia/nemotron-3.5-lightning:free", "Kilo (Nemotron Free)"),
                                        Triple("ovhcloud", "gemma-4-26b-a4b", "OVHcloud (Gemma 4 Free)"),
                                        Triple("llm7", "gpt-oss:20b", "LLM7 (GPT-OSS Free)")
                                    ).filter { it.first != activeProviderId }.forEach { (pId, mId, chipLabel) ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.tertiaryContainer,
                                            modifier = Modifier
                                                .heightIn(min = 36.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { onSwitchQuickProvider(pId, mId, chipLabel) }
                                                .testTag("feed_quick_switch_${pId}_chip")
                                        ) {
                                            Text(
                                                text = chipLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                    quickFixModels.forEach { pop ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier
                                                .heightIn(min = 36.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { onSelectQuickModel(pop.id, pop.name) }
                                        ) {
                                            Text(
                                                text = pop.name,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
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

@Composable
private fun AgentSingleCommandCard(
    item: FeedItem,
    step: AgentActivityStep?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val stepKey = step?.id ?: "${item.timestamp}"
    var expanded by remember(item.timestamp, stepKey) { mutableStateOf(false) }
    var copiedOutput by remember(item.timestamp, stepKey) { mutableStateOf(false) }

    LaunchedEffect(copiedOutput) {
        if (copiedOutput) {
            delay(1500)
            copiedOutput = false
        }
    }

    val status = step?.status ?: ActivityStepStatus.DONE
    val isRunning = status == ActivityStepStatus.RUNNING
    val isFailed = status == ActivityStepStatus.FAILED

    val borderColor by animateColorAsState(
        targetValue = when {
            isRunning -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            isFailed -> MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            expanded -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        },
        animationSpec = tween(220),
        label = "cmdCardBorder"
    )
    val containerBg by animateColorAsState(
        targetValue = when {
            isRunning -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
            isFailed -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.16f)
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(220),
        label = "cmdCardBg"
    )

    val titleText = (step?.title?.takeIf { it.isNotBlank() } ?: item.text).ifBlank { "কমান্ড চালানো হয়েছে" }
    val purposeText = step?.purpose?.takeIf { it.isNotBlank() }
        ?: "কাজের প্রয়োজনে এই টুল/কমান্ডটি চালানো হয়েছে।"
    val inputSummary = buildString {
        if (!step?.commandOrDetail.isNullOrBlank()) {
            append(step!!.commandOrDetail)
        }
        if (!step?.folderPath.isNullOrBlank()) {
            if (isNotEmpty()) append("\n")
            append("Folder: ${step!!.folderPath}")
        }
        if (!step?.targetFile.isNullOrBlank()) {
            if (isNotEmpty()) append("\n")
            append("File: ${step!!.targetFile}")
        }
    }.ifBlank { titleText }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.85f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .testTag("chat_command_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("chat_command_expand_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedCommandIcon(
                    toolName = step?.toolName.orEmpty(),
                    title = titleText,
                    status = when {
                        isRunning -> CommandVisualStatus.RUNNING
                        isFailed -> CommandVisualStatus.FAILED
                        else -> CommandVisualStatus.SUCCESS
                    },
                    containerSize = 36.dp
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = when {
                                isRunning -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                isFailed -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                                else -> Color(0xFF16A34A).copy(alpha = 0.14f)
                            }
                        ) {
                            Text(
                                text = when {
                                    isRunning -> "চলছে…"
                                    isFailed -> "ব্যর্থ"
                                    else -> "সম্পন্ন"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = when {
                                    isRunning -> MaterialTheme.colorScheme.primary
                                    isFailed -> MaterialTheme.colorScheme.error
                                    else -> Color(0xFF16A34A)
                                },
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = step?.purpose?.takeIf { it.isNotBlank() }
                            ?: step?.commandOrDetail?.takeIf { it.isNotBlank() }
                            ?: purposeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse command details" else "Expand command details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(160)) + expandVertically(),
                exit = fadeOut(tween(130)) + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    // 1. Purpose
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Purpose",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "উদ্দেশ্য (কিসের জন্য চালানো হয়েছে)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = purposeText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // 2. Input / Command
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Terminal,
                                    contentDescription = "Command input",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "ইনপুট / কমান্ড",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SelectionContainer {
                                Text(
                                    text = inputSummary,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.5.sp,
                                    lineHeight = 17.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // 3. Output
                    val rawOutput = step?.output.orEmpty()
                    val displayOut = when {
                        rawOutput.isNotBlank() -> rawOutput
                        isRunning -> "আউটপুট আসছে…"
                        else -> "(কোনো আউটপুট নেই)"
                    }
                    val consoleScroll = rememberScrollState()
                    LaunchedEffect(rawOutput) {
                        if (isRunning) {
                            consoleScroll.scrollTo(consoleScroll.maxValue)
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "আউটপুট",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (rawOutput.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("Command Output", rawOutput))
                                            copiedOutput = true
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .testTag("chat_command_copy_output")
                                ) {
                                    Icon(
                                        imageVector = if (copiedOutput) Icons.Default.Check else Icons.Default.ContentCopy,
                                        contentDescription = "Copy output",
                                        tint = if (copiedOutput) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (copiedOutput) "Copied" else "Copy",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (copiedOutput) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF0A0F1A),
                            border = BorderStroke(1.dp, Color(0xFF263449)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp, max = 250.dp)
                                .testTag("chat_command_output_console")
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(consoleScroll)
                                    .horizontalScroll(rememberScrollState())
                                    .padding(10.dp)
                            ) {
                                SelectionContainer {
                                    val isDiffOut = step?.toolName == "edit_file" ||
                                        displayOut.contains("@@ diff @@") ||
                                        (displayOut.contains("--- a/") && displayOut.contains("+++ b/"))
                                    if (isDiffOut) {
                                        SyntaxTintedDiffText(text = displayOut)
                                    } else {
                                        Text(
                                            text = displayOut,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.5.sp,
                                            lineHeight = 17.sp,
                                            color = Color(0xFFE2E8F0)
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
private fun AgentActivityGroupCard(
    item: FeedItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val steps = item.safeActivities()
    val runningStep = steps.lastOrNull { it.status == ActivityStepStatus.RUNNING }
    val latestStep = runningStep ?: steps.lastOrNull()
    val hasFailure = steps.any { it.status == ActivityStepStatus.FAILED }
    val isRunning = runningStep != null

    val borderColor = when {
        isRunning -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        hasFailure -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    }
    val containerBg = when {
        isRunning -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("chat_activity_group_card")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedCommandIcon(
                toolName = latestStep?.toolName.orEmpty(),
                title = latestStep?.title ?: item.text,
                status = when {
                    isRunning -> CommandVisualStatus.RUNNING
                    hasFailure -> CommandVisualStatus.FAILED
                    else -> CommandVisualStatus.SUCCESS
                },
                containerSize = 34.dp
            )

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.text.ifBlank { "${steps.size}টি কাজ সম্পন্ন হয়েছে" },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (latestStep != null) {
                    val folderMeta = latestStep.folderPath.takeIf { it.isNotBlank() }
                    val targetFileMeta = latestStep.targetFile.takeIf { it.isNotBlank() }
                    val commandMeta = latestStep.commandOrDetail.takeIf { it.isNotBlank() }
                    val detailText = targetFileMeta ?: commandMeta
                    if (folderMeta != null || detailText != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (folderMeta != null) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = folderMeta,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            if (folderMeta != null && detailText != null) {
                                Text(
                                    text = "•",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (detailText != null) {
                                Icon(
                                    imageVector = if (targetFileMeta != null) {
                                        Icons.AutoMirrored.Filled.InsertDriveFile
                                    } else {
                                        Icons.Default.Terminal
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = detailText,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (steps.size > 1) "${steps.size} ধাপ" else "বিস্তারিত",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Inspect activity",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityInspectorDialog(
    item: FeedItem,
    selectedStepId: String?,
    onSelectStep: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val steps = item.safeActivities()
    val selectedStep = selectedStepId?.let { id -> steps.firstOrNull { it.id == id } }
    var copiedOutput by remember(selectedStepId) { mutableStateOf(false) }

    LaunchedEffect(copiedOutput) {
        if (copiedOutput) {
            delay(1500)
            copiedOutput = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 8.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 580.dp)
                .padding(vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedStep != null) {
                        IconButton(
                            onClick = { onSelectStep(null) },
                            modifier = Modifier.testTag("inspector_step_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to step list"
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedStep?.title ?: "এজেন্ট লাইভ অ্যাক্টিভিটি (${steps.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (selectedStep != null) {
                                "লাইভ রানটাইম আউটপুট ও ডিটেইলস"
                            } else {
                                "যেকোনো ধাপে ট্যাপ করে কমান্ড, ফাইল ও লাইভ আউটপুট দেখুন"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (selectedStep != null && selectedStep.output.isNotBlank()) {
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("output", selectedStep.output))
                                copiedOutput = true
                            },
                            modifier = Modifier.testTag("inspector_copy_output_button")
                        ) {
                            Icon(
                                imageVector = if (copiedOutput) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = "Copy output",
                                tint = if (copiedOutput) Color(0xFF16A34A) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("inspector_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close inspector")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                if (selectedStep == null) {
                    // Level 1: All steps list
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp)
                    ) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(steps, key = { idx, s -> "${idx}_${s.id}" }) { _, step ->
                                val icon = when (step.toolName) {
                                    "run_command" -> Icons.Default.Terminal
                                    "search_files" -> Icons.Default.Search
                                    "write_file" -> Icons.Default.Code
                                    else -> Icons.Default.FolderOpen
                                }
                                val (statusLabel, statusTint) = when (step.status) {
                                    ActivityStepStatus.RUNNING -> "চলছে…" to MaterialTheme.colorScheme.primary
                                    ActivityStepStatus.DONE -> "সম্পন্ন" to Color(0xFF16A34A)
                                    ActivityStepStatus.FAILED -> "ব্যর্থ" to MaterialTheme.colorScheme.error
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(
                                        1.dp,
                                        if (step.status == ActivityStepStatus.RUNNING) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onSelectStep(step.id) }
                                        .testTag("activity_step_row_${step.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = step.toolName,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = step.title,
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = statusTint.copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        text = statusLabel,
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = statusTint,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            val locParts = listOfNotNull(
                                                step.folderPath.takeIf { it.isNotBlank() }?.let { "Folder: $it" },
                                                step.targetFile.takeIf { it.isNotBlank() }?.let { "File: $it" }
                                            )
                                            if (locParts.isNotEmpty()) {
                                                Text(
                                                    text = locParts.joinToString(" • "),
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "View runtime output",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Level 2: Single step Live Runtime Inspector
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (selectedStep.commandOrDetail.isNotBlank()) {
                                    Text(
                                        text = "Command / Action: ${selectedStep.commandOrDetail}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (selectedStep.folderPath.isNotBlank()) {
                                    Text(
                                        text = "Folder: ${selectedStep.folderPath}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (selectedStep.targetFile.isNotBlank()) {
                                    Text(
                                        text = "File: ${selectedStep.targetFile}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        val consoleVerticalScroll = rememberScrollState()
                        LaunchedEffect(selectedStep.output) {
                            if (selectedStep.status == ActivityStepStatus.RUNNING) {
                                consoleVerticalScroll.scrollTo(consoleVerticalScroll.maxValue)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF0A0F1A),
                            border = BorderStroke(1.dp, Color(0xFF263449)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(310.dp)
                                .testTag("inspector_live_console")
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(consoleVerticalScroll)
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp)
                            ) {
                                SelectionContainer {
                                    val displayOut = when {
                                        selectedStep.output.isNotBlank() -> selectedStep.output
                                        selectedStep.status == ActivityStepStatus.RUNNING -> "লাইভ রানটাইম আউটপুটের জন্য অপেক্ষা করছে…"
                                        else -> "(কোনো আউটপুট নেই)"
                                    }
                                    val isDiffOut = selectedStep.toolName == "edit_file" ||
                                        displayOut.contains("@@ diff @@") ||
                                        (displayOut.contains("--- a/") && displayOut.contains("+++ b/"))
                                    if (isDiffOut) {
                                        SyntaxTintedDiffText(text = displayOut)
                                    } else {
                                        Text(
                                            text = displayOut,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 12.sp,
                                            lineHeight = 18.sp,
                                            color = Color(0xFFE2E8F0)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttachmentBadges(
    attachments: List<FeedAttachment>,
    isUser: Boolean
) {
    if (attachments.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(bottom = 6.dp)
    ) {
        attachments.forEach { att ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isUser) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surface
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = if (att.isImage) Icons.Default.Image
                    else Icons.AutoMirrored.Filled.InsertDriveFile,
                    contentDescription = null,
                    tint = if (isUser) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = att.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUser) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun ChatComposerDock(
    busy: Boolean,
    agentStatusText: String,
    elapsedSecondsFlow: StateFlow<Int>,
    pendingAttachments: List<PendingAttachment>,
    activeProviderName: String,
    displayModel: String,
    agentEffort: AgentEffort = AgentEffort.MEDIUM,
    skillsCount: Int = 286,
    onRemoveAttachment: (PendingAttachment) -> Unit,
    onPickImage: () -> Unit,
    onPickFile: () -> Unit,
    onOpenSkills: () -> Unit = {},
    onSendPrompt: (String) -> Unit,
    onStopAgent: () -> Unit,
    onOpenProviderPicker: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onSelectEffort: (AgentEffort) -> Unit = {},
    savedVoiceMode: VoiceLanguageMode = VoiceLanguageMode.AUTO,
    onPersistVoiceMode: (VoiceLanguageMode) -> Unit = {}
) {
    val context = LocalContext.current
    val hostView = LocalView.current

    var prompt by rememberSaveable { mutableStateOf("") }
    var showPlusMenu by remember { mutableStateOf(false) }
    var showEffortMenu by remember { mutableStateOf(false) }

    var isVoiceListening by remember { mutableStateOf(false) }
    var voiceRmsDb by remember { mutableFloatStateOf(0f) }
    var voiceSilenceProgress by remember { mutableFloatStateOf(0f) }
    var voiceLanguageMode by remember(savedVoiceMode) { mutableStateOf(savedVoiceMode) }
    var voiceStatusHint by remember { mutableStateOf<String?>(null) }
    var promptPrefixBeforeSpeech by remember { mutableStateOf("") }

    LaunchedEffect(voiceStatusHint) {
        if (voiceStatusHint != null) {
            kotlinx.coroutines.delay(2800)
            voiceStatusHint = null
        }
    }

    val systemSpeechFallbackLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isVoiceListening = false
        voiceSilenceProgress = 0f
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val conf = result.data?.getFloatArrayExtra(RecognizerIntent.EXTRA_CONFIDENCE_SCORES)
            val best = VoiceSpeechHelper.selectBestTranscript(matches, conf)
            if (best.isNotEmpty()) {
                prompt = VoiceSpeechHelper.mergeSpeechIntoPrompt(promptPrefixBeforeSpeech, best)
                voiceStatusHint = null
            } else {
                voiceStatusHint = "কথা স্পষ্টভাবে বোঝা যায়নি — আবার বলুন।"
            }
        }
    }

    val voiceController = remember(context) {
        AndroidVoiceInputController(
            context = context,
            onListeningChanged = { active -> isVoiceListening = active },
            onRmsChangedDb = { db -> voiceRmsDb = db },
            onSilenceProgress = { frac -> voiceSilenceProgress = frac },
            onPartialText = { partial ->
                prompt = VoiceSpeechHelper.mergeSpeechIntoPrompt(promptPrefixBeforeSpeech, partial)
            },
            onFinalText = { finalText ->
                prompt = VoiceSpeechHelper.mergeSpeechIntoPrompt(promptPrefixBeforeSpeech, finalText)
                promptPrefixBeforeSpeech = prompt
                voiceStatusHint = null
            },
            onError = { message, useSystemUi ->
                if (useSystemUi) {
                    val intent = VoiceSpeechHelper.buildRecognizerIntent(voiceLanguageMode)
                    runCatching { systemSpeechFallbackLauncher.launch(intent) }
                        .onFailure { voiceStatusHint = message }
                } else {
                    voiceStatusHint = message
                }
            }
        )
    }

    DisposableEffect(voiceController) {
        onDispose { voiceController.destroy() }
    }

    fun startVoiceCapture(overrideMode: VoiceLanguageMode = voiceLanguageMode) {
        promptPrefixBeforeSpeech = prompt
        voiceStatusHint = null
        voiceSilenceProgress = 0f
        voiceController.start(overrideMode)
    }

    val recordAudioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceCapture()
        } else {
            voiceStatusHint = "ভয়েস ইনপুট ব্যবহার করতে মাইক্রোফোন অনুমতি দিন।"
        }
    }

    fun triggerVoiceStartOrToggle(toggleIfAlreadyListening: Boolean) {
        if (busy) return
        if (isVoiceListening && toggleIfAlreadyListening) {
            voiceController.stop()
            return
        }
        if (isVoiceListening) return
        val hasMicPerm = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMicPerm) {
            startVoiceCapture()
        } else {
            recordAudioPermLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }

    val canSend = !busy && (prompt.isNotBlank() || pendingAttachments.isNotEmpty())
    val actionBg by animateColorAsState(
        targetValue = when {
            busy -> MaterialTheme.colorScheme.errorContainer
            canSend -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(180),
        label = "actionBg"
    )
    val actionFg by animateColorAsState(
        targetValue = when {
            busy -> MaterialTheme.colorScheme.error
            canSend -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(180),
        label = "actionFg"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        AnimatedVisibility(
            visible = isVoiceListening || voiceStatusHint != null,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(140))
        ) {
            VoiceListeningBar(
                listening = isVoiceListening,
                rmsDb = voiceRmsDb,
                silenceProgress = voiceSilenceProgress,
                selectedMode = voiceLanguageMode,
                errorHint = voiceStatusHint,
                onSelectMode = { chosen ->
                    voiceLanguageMode = chosen
                    onPersistVoiceMode(chosen)
                    if (isVoiceListening) {
                        voiceController.cancel()
                        startVoiceCapture(chosen)
                    }
                },
                onStop = { voiceController.stop() }
            )
        }
        AnimatedVisibility(
            visible = busy,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150))
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .testTag("chat_agent_working_banner")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ThinkingWaveDots()
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = agentStatusText.ifBlank { "এজেন্ট কাজ করছে…" },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ElapsedTimerLabel(elapsedSecondsFlow = elapsedSecondsFlow)
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onStopAgent)
                                .testTag("chat_stop_banner_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = "Stop agent",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "থামুন",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = pendingAttachments.isNotEmpty(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                pendingAttachments.forEach { att ->
                    InputChip(
                        selected = true,
                        onClick = { onRemoveAttachment(att) },
                        label = {
                            Text(
                                att.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 150.dp)
                            )
                        },
                        leadingIcon = {
                            Icon(
                                if (att.isImage) Icons.Default.Image
                                else Icons.AutoMirrored.Filled.InsertDriveFile,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Remove attachment",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }
        }

        // Sleek Pill Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(24.dp)
                )
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                IconButton(
                    onClick = { showPlusMenu = true },
                    modifier = Modifier.testTag("chat_attach_plus_button")
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "Attach image or file",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                DropdownMenu(
                    expanded = showPlusMenu,
                    onDismissRequest = { showPlusMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Image সিলেক্ট করুন") },
                        leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                        onClick = {
                            showPlusMenu = false
                            onPickImage()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("File আপলোড করুন") },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.InsertDriveFile, contentDescription = null)
                        },
                        onClick = {
                            showPlusMenu = false
                            onPickFile()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Agent Skills ($skillsCount+)") },
                        leadingIcon = {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFFD97757))
                        },
                        onClick = {
                            showPlusMenu = false
                            onOpenSkills()
                        }
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (prompt.isEmpty()) {
                    Text(
                        text = if (busy) "কাজ চলছে — থামাতে Stop চাপুন…" else "প্রম্পট লিখুন…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    maxLines = 5,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_prompt_input")
                )
            }

            Box(
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (isVoiceListening) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                    )
                    .border(
                        width = if (isVoiceListening) 1.5.dp else 1.dp,
                        color = if (isVoiceListening) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        shape = CircleShape
                    )
                    .combinedClickable(
                        enabled = !busy,
                        onClick = {
                            hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            triggerVoiceStartOrToggle(toggleIfAlreadyListening = true)
                        },
                        onLongClick = {
                            hostView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            triggerVoiceStartOrToggle(toggleIfAlreadyListening = false)
                        }
                    )
                    .testTag("chat_voice_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isVoiceListening) Icons.Default.GraphicEq else Icons.Default.Mic,
                    contentDescription = if (isVoiceListening) "Stop voice input" else "Voice input (tap or hold)",
                    tint = if (isVoiceListening) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
            }

            Box(
                modifier = Modifier
                    .padding(end = 2.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(actionBg)
                    .clickable(enabled = busy || canSend) {
                        if (busy) {
                            onStopAgent()
                        } else {
                            if (isVoiceListening) voiceController.stop()
                            val toSend = prompt
                            prompt = ""
                            promptPrefixBeforeSpeech = ""
                            onSendPrompt(toSend)
                        }
                    }
                    .testTag(if (busy) "chat_stop_button" else "chat_send_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (busy) Icons.Default.Stop else Icons.AutoMirrored.Filled.Send,
                    contentDescription = if (busy) "Stop" else "Send",
                    tint = actionFg,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Provider, Model & Reasoning Effort selector pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        RoundedCornerShape(999.dp)
                    )
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenProviderPicker)
                    .testTag("chat_provider_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = activeProviderName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = "Select provider",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenModelPicker)
                    .testTag("chat_model_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = displayModel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = "Select model",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Box {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            RoundedCornerShape(999.dp)
                        )
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { showEffortMenu = true }
                        .testTag("chat_effort_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = "Reasoning effort",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = agentEffort.shortLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Select reasoning effort",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = showEffortMenu,
                    onDismissRequest = { showEffortMenu = false }
                ) {
                    AgentEffort.entries.forEach { option ->
                        val selected = option == agentEffort
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    )
                                    Text(
                                        text = option.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else null,
                            onClick = {
                                showEffortMenu = false
                                onSelectEffort(option)
                            },
                            modifier = Modifier.testTag("chat_effort_option_${option.id}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ElapsedTimerLabel(elapsedSecondsFlow: StateFlow<Int>) {
    val elapsed by elapsedSecondsFlow.collectAsState()
    Text(
        text = "চলমান • ${elapsed}s",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolApprovalCard(
    approval: PendingToolApproval,
    onApproveOnce: () -> Unit,
    onApproveAll: () -> Unit,
    onReject: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                shape = RoundedCornerShape(16.dp)
            )
            .testTag("chat_approval_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "অ্যাপ্রুভাল প্রয়োজন",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "${approval.details.actionLabel} • ${approval.details.targetLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (approval.details.previewText.isNotBlank()) {
                val isDiffPreview = approval.details.toolName == "edit_file" ||
                    approval.details.previewText.contains("@@ diff @@")
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDiffPreview) Color(0xFF0A0F1A)
                    else MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isDiffPreview) {
                        Box(modifier = Modifier.padding(8.dp)) {
                            SyntaxTintedDiffText(text = approval.details.previewText)
                        }
                    } else {
                        Text(
                            text = approval.details.previewText,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onApproveOnce,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("chat_approve_once_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("অনুমোদন দিন", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                }
                OutlinedButton(
                    onClick = onApproveAll,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("chat_approve_all_button")
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("সব অটো করুন", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold))
                }
                OutlinedButton(
                    onClick = onReject,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("chat_reject_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("বাতিল", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold))
                }
            }
        }
    }
}

@Composable
private fun StreamingBubbleRow(
    preview: StreamingAnswerPreview
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_streaming_bubble")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 6.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.app_icon),
                contentDescription = "Ayan Agent",
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), CircleShape)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Ayan Agent",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Card(
            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
                )
        ) {
            Box(modifier = Modifier.padding(14.dp)) {
                StreamingFastMessageContent(
                    answerText = preview.answerText,
                    thinkingText = preview.thinkingText,
                    stepLabel = preview.stepLabel,
                    textColor = MaterialTheme.colorScheme.onSurface,
                    activeToolName = preview.activeToolName,
                    liveToolTarget = preview.liveToolTarget,
                    liveCodePreview = preview.liveCodePreview,
                    isWritingCode = preview.isWritingCode
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserQuestionCard(
    question: PendingUserQuestion,
    onSubmitAnswer: (String) -> Unit,
    onSkip: () -> Unit
) {
    var selectedOption by remember(question.id) { mutableStateOf("") }
    var customInput by remember(question.id) { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
                shape = RoundedCornerShape(16.dp)
            )
            .testTag("chat_user_question_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = "Agent question",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "এজেন্টের প্রশ্ন",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = question.question,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            if (question.contextNote.isNotBlank()) {
                Text(
                    text = question.contextNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (question.options.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    question.options.forEachIndexed { idx, opt ->
                        val active = selectedOption == opt
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedOption = opt
                                    if (!question.allowCustom) {
                                        onSubmitAnswer(opt)
                                    }
                                }
                                .testTag("chat_question_option_$idx")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = opt,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (active) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            if (question.allowCustom) {
                OutlinedTextField(
                    value = customInput,
                    onValueChange = {
                        customInput = it
                        if (it.isNotBlank()) selectedOption = ""
                    },
                    placeholder = {
                        Text(
                            text = if (question.options.isNotEmpty()) "অথবা নিজের উত্তর লিখুন…" else "আপনার উত্তর লিখুন…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    singleLine = false,
                    maxLines = 3,
                    textStyle = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_question_custom_input")
                )
            }

            val finalAnswer = customInput.trim().ifBlank { selectedOption.trim() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { if (finalAnswer.isNotBlank()) onSubmitAnswer(finalAnswer) },
                    enabled = finalAnswer.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("chat_question_submit_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("উত্তর পাঠান", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                }
                OutlinedButton(
                    onClick = onSkip,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("chat_question_skip_button")
                ) {
                    Text("এড়িয়ে যান", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun CheckpointResumeBanner(
    memory: AgentMemory,
    currentModel: String,
    onResume: () -> Unit
) {
    val isError = memory.status == "INTERRUPTED_ERROR"
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isError) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp)
            )
            .testTag("chat_resume_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isError) "কাজ বাধাপ্রাপ্ত হয়েছিল — মেমোরি সংরক্ষিত"
                    else "পূর্বের কাজের মেমোরি সংরক্ষিত আছে",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = buildString {
                        append("${memory.completedSteps.size} ধাপ সম্পন্ন")
                        if (memory.modifiedFiles.isNotEmpty()) {
                            append(" • ${memory.modifiedFiles.size} ফাইল")
                        }
                        append(" • বর্তমান মডেল: ${currentModel.substringAfterLast('/')}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onResume,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("chat_resume_button")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("চালিয়ে যান", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}

@Composable
private fun VoiceListeningBar(
    listening: Boolean,
    rmsDb: Float,
    silenceProgress: Float,
    selectedMode: VoiceLanguageMode,
    errorHint: String?,
    onSelectMode: (VoiceLanguageMode) -> Unit,
    onStop: () -> Unit
) {
    val pulse by rememberInfiniteTransition(label = "voicePulse").animateFloat(
        initialValue = 0.65f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "voicePulseScale"
    )
    val level = ((rmsDb + 2f) / 10f).coerceIn(0.18f, 1f)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (listening) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)
        else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .border(
                width = 1.dp,
                color = if (listening) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                else MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                shape = RoundedCornerShape(14.dp)
            )
            .testTag("chat_voice_listening_bar")
    ) {
        if (!listening && errorHint != null) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = errorHint,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                        modifier = Modifier.height(18.dp)
                    ) {
                        val factors = listOf(0.55f, 0.95f, 0.72f, 1.0f, 0.6f)
                        factors.forEachIndexed { idx, factor ->
                            val barScale = (level * factor * (if (idx % 2 == 0) pulse else 1f)).coerceIn(0.25f, 1f)
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(16.dp)
                                    .graphicsLayer { scaleY = barScale }
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (selectedMode) {
                                VoiceLanguageMode.AUTO -> "শুনছি… বাংলা, English, हिन्दी বা যেকোনো ভাষায় বলুন"
                                VoiceLanguageMode.BANGLA, VoiceLanguageMode.BANGLA_IN -> "শুনছি… বাংলায় কথা বলুন"
                                VoiceLanguageMode.ENGLISH -> "Listening… Speak in English"
                                VoiceLanguageMode.HINDI -> "सुन रहा हूँ… हिन्दी में बोलें"
                                VoiceLanguageMode.URDU -> "سن رہا ہوں… اردو میں بولیں"
                                VoiceLanguageMode.ARABIC -> "جاري الاستماع… تحدث بالعربية"
                                VoiceLanguageMode.DEVICE -> "Listening… System language"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (silenceProgress > 0.35f) {
                                "নীরব — ৩.৫ সেকেন্ড চুপ থাকলে অটো বন্ধ হবে"
                            } else {
                                "যতক্ষণ কথা বলবেন চলতে থাকবে • ৩.৫ সেকেন্ড চুপ থাকলে বন্ধ"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onStop)
                            .testTag("chat_voice_stop_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = "Stop voice",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "থামান",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
                if (silenceProgress > 0.25f) {
                    LinearProgressIndicator(
                        progress = { (1f - silenceProgress).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VoiceLanguageMode.entries.forEach { mode ->
                        val active = selectedMode == mode
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelectMode(mode) }
                                .testTag("chat_voice_lang_${mode.id}")
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (active) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private val ClaudeTerracotta = Color(0xFFD97757)

@Composable
private fun TransientNoticeBanner(
    notice: TransientNotice,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ClaudeTerracotta.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, ClaudeTerracotta.copy(alpha = 0.58f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("chat_transient_notice")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Key,
                contentDescription = "API Key Fallback Notice",
                tint = ClaudeTerracotta,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = notice.message,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss notice",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun TopTodoProgressBar(
    todos: List<ClaudeTodoItem>,
    onClick: () -> Unit
) {
    val doneCount = remember(todos) { todos.count { it.status == "completed" } }
    val activeTodo = remember(todos) {
        todos.firstOrNull { it.status == "in_progress" }
            ?: todos.firstOrNull { it.status != "completed" }
    }
    val progress = remember(todos, doneCount) {
        if (todos.isEmpty()) 0f else (doneCount.toFloat() / todos.size.toFloat()).coerceIn(0f, 1f)
    }
    val allCompleted = todos.isNotEmpty() && doneCount == todos.size

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        border = BorderStroke(
            1.dp,
            if (allCompleted) Color(0xFF16A34A).copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("chat_top_todo_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (allCompleted) Color(0xFF16A34A).copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (allCompleted) Icons.Default.TaskAlt else Icons.Default.Checklist,
                            contentDescription = "Tasks list",
                            tint = if (allCompleted) Color(0xFF16A34A) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = if (allCompleted) "সব টাস্ক সম্পন্ন হয়েছে"
                        else activeTodo?.content?.takeIf { it.isNotBlank() }
                            ?: "চলমান টাস্ক তালিকা",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "ট্যাপ করে সম্পূর্ণ টাস্ক লিস্ট দেখুন",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (allCompleted) Color(0xFF16A34A).copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (activeTodo?.status == "in_progress") {
                            Icon(
                                imageVector = Icons.Default.Autorenew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = "$doneCount/${todos.size}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (allCompleted) Color(0xFF16A34A)
                            else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Icon(
                            imageVector = Icons.Default.ExpandMore,
                            contentDescription = "Open tasks dialog",
                            tint = if (allCompleted) Color(0xFF16A34A)
                            else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = if (allCompleted) Color(0xFF16A34A) else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionTokenUsageBar(
    promptTokens: Long,
    completionTokens: Long,
    totalTokens: Long,
    modelLabel: String
) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 5.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { expanded = !expanded }
            .animateContentSize()
            .testTag("chat_token_usage_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.DataUsage,
                            contentDescription = "Session Token Usage",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = "প্রজেক্ট টোকেন: ${formatCompactTokens(totalTokens)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = modelLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = "Toggle token breakdown",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    TokenStatPill(label = "Input", value = formatExactTokens(promptTokens))
                    TokenStatPill(label = "Output", value = formatExactTokens(completionTokens))
                    TokenStatPill(label = "Total", value = formatExactTokens(totalTokens), highlight = true)
                }
            }
        }
    }
}

@Composable
private fun TokenStatPill(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = "$label: $value",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodosModalBottomSheet(
    todos: List<ClaudeTodoItem>,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val doneCount = remember(todos) { todos.count { it.status == "completed" } }
    val inProgressCount = remember(todos) { todos.count { it.status == "in_progress" } }
    val pendingCount = remember(todos) { (todos.size - doneCount - inProgressCount).coerceAtLeast(0) }
    val progress = remember(todos, doneCount) {
        if (todos.isEmpty()) 0f else (doneCount.toFloat() / todos.size.toFloat()).coerceIn(0f, 1f)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("chat_todos_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Checklist,
                            contentDescription = "Task List",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "টাস্ক তালিকা (Task Progress)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$doneCount সম্পন্ন • $inProgressCount চলমান • $pendingCount বাকি",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chat_todos_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close tasks sheet"
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = if (doneCount == todos.size && todos.isNotEmpty()) Color(0xFF16A34A)
                else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(todos, key = { idx, item -> "${idx}_${item.content}" }) { idx, todo ->
                    val isDone = todo.status == "completed"
                    val isActive = todo.status == "in_progress"
                    val icon = when {
                        isDone -> Icons.Default.CheckCircle
                        isActive -> Icons.Default.Autorenew
                        else -> Icons.Default.RadioButtonUnchecked
                    }
                    val tint = when {
                        isDone -> Color(0xFF16A34A)
                        isActive -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            isDone -> MaterialTheme.colorScheme.surfaceContainerLow
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = todo.status,
                                tint = tint,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${idx + 1}. ${todo.content}",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = tint.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = when {
                                        isDone -> "সম্পন্ন"
                                        isActive -> "চলছে"
                                        else -> "অপেক্ষায়"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = tint,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyntaxTintedDiffText(text: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        text.lines().forEach { line ->
            val (bgColor, textColor) = when {
                line.startsWith("+") && !line.startsWith("+++") ->
                    Color(0xFF0E3222) to Color(0xFF6EE7B7)
                line.startsWith("-") && !line.startsWith("---") ->
                    Color(0xFF3F161D) to Color(0xFFFCA5A5)
                line.startsWith("@@") || line.startsWith("---") || line.startsWith("+++") ->
                    Color(0xFF132238) to Color(0xFF7DD3FC)
                else -> Color.Transparent to Color(0xFFE2E8F0)
            }
            Text(
                text = line,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = textColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bgColor)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun ClaudeSkillsInspectorDialog(
    skills: List<ClaudeSkill>,
    activeSkillNames: List<String>,
    hasClaudeMd: Boolean,
    claudeMdSource: String?,
    skillsLoadedInMemory: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedSkill by remember { mutableStateOf<ClaudeSkill?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }
    var loadedDetailBody by remember { mutableStateOf<String?>(null) }
    var companionFiles by remember { mutableStateOf<List<String>>(emptyList()) }
    var activeCompanionFile by remember { mutableStateOf<String?>(null) }

    val filterOptions = remember(skills) {
        val cats = skills.map { it.category.substringBefore(" (").trim() }.distinct()
        listOf("All", "anthropics/skills") + cats
    }

    val filteredSkills = remember(skills, searchQuery, selectedFilter) {
        val q = searchQuery.trim().lowercase()
        skills.filter { sk ->
            val matchesFilter = when (selectedFilter) {
                "All" -> true
                "anthropics/skills" -> sk.source == "anthropics/skills"
                else -> sk.category.substringBefore(" (").trim().equals(selectedFilter, ignoreCase = true)
            }
            val matchesSearch = q.isEmpty() ||
                sk.name.lowercase().contains(q) ||
                sk.id.lowercase().contains(q) ||
                sk.summary.lowercase().contains(q) ||
                sk.category.lowercase().contains(q)
            matchesFilter && matchesSearch
        }
    }

    LaunchedEffect(selectedSkill?.id, activeCompanionFile) {
        val detail = selectedSkill
        if (detail == null) {
            loadedDetailBody = null
            companionFiles = emptyList()
        } else {
            val (body, extras) = withContext(Dispatchers.IO) {
                val md = ClaudeCodeSkills.loadBundledSkillMarkdown(
                    context = context,
                    skillId = detail.id,
                    subFile = activeCompanionFile ?: "SKILL.md"
                )
                val files = ClaudeCodeSkills.listBundledSkillExtraFiles(context, detail.id)
                md to files
            }
            loadedDetailBody = body ?: detail.instructions
            companionFiles = extras
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 580.dp)
                .heightIn(max = 680.dp)
                .padding(vertical = 16.dp)
                .testTag("claude_skills_dialog")
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedSkill != null) {
                        IconButton(
                            onClick = {
                                selectedSkill = null
                                activeCompanionFile = null
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = ClaudeTerracotta,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedSkill?.name ?: "Claude Code & Anthropic Skills (${skills.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = if (selectedSkill != null) {
                                "${selectedSkill!!.category} • ${selectedSkill!!.source}"
                            } else {
                                val claudeNote = if (hasClaudeMd) "${claudeMdSource ?: "CLAUDE.md"} সেভড"
                                else if (skillsLoadedInMemory) "মেমোরিতে সংরক্ষিত"
                                else "অটোমেটিক স্কিল ইঞ্জিন"
                                "$claudeNote — সব স্কিল অ্যাপের ভেতরে বান্ডেল করা আছে"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close skills")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(10.dp))

                val detail = selectedSkill
                if (detail != null) {
                    if (companionFiles.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val skillMdSelected = activeCompanionFile == null
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (skillMdSelected) ClaudeTerracotta.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (skillMdSelected) BorderStroke(1.dp, ClaudeTerracotta) else null,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { activeCompanionFile = null }
                            ) {
                                Text(
                                    text = "SKILL.md",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (skillMdSelected) ClaudeTerracotta else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            companionFiles.take(8).forEach { file ->
                                val isSel = activeCompanionFile == file
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isSel) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { activeCompanionFile = file }
                                ) {
                                    Text(
                                        text = file,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSel) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = detail.summary,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = (loadedDetailBody ?: detail.instructions).let {
                                    if (it.length > 14_000) it.take(14_000) + "\n\n... [truncated preview]" else it
                                },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            selectedSkill = null
                            activeCompanionFile = null
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("সব স্কিলে ফিরে যান (অটো-সক্রিয়)")
                    }
                } else {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("স্কিল খুঁজুন (যেমন pdf, claude-api, mcp, design)…") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("claude_skills_search_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        filterOptions.forEach { opt ->
                            val isSelected = selectedFilter == opt
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isSelected) ClaudeTerracotta.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (isSelected) BorderStroke(1.dp, ClaudeTerracotta) else null,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { selectedFilter = opt }
                            ) {
                                Text(
                                    text = opt,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) ClaudeTerracotta else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredSkills, key = { it.id }) { sk ->
                            val isActive = sk.name in activeSkillNames
                            val isAnthropicBundled = sk.source == "anthropics/skills"
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isActive) ClaudeTerracotta.copy(alpha = 0.12f)
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    1.dp,
                                    if (isActive) ClaudeTerracotta.copy(alpha = 0.6f)
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        activeCompanionFile = null
                                        selectedSkill = sk
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = sk.name,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = when {
                                                    sk.source == "built-in" -> MaterialTheme.colorScheme.primaryContainer
                                                    isAnthropicBundled -> ClaudeTerracotta.copy(alpha = 0.16f)
                                                    else -> Color(0xFF16A34A).copy(alpha = 0.16f)
                                                }
                                            ) {
                                                Text(
                                                    text = when {
                                                        sk.source == "built-in" -> sk.category
                                                        isAnthropicBundled -> sk.category.substringBefore(" (").trim()
                                                        else -> "Workspace"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = when {
                                                        sk.source == "built-in" -> MaterialTheme.colorScheme.onPrimaryContainer
                                                        isAnthropicBundled -> ClaudeTerracotta
                                                        else -> Color(0xFF16A34A)
                                                    },
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = sk.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Inspect skill",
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
}
