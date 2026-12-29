package com.ayan.agent.data

import android.content.Context
import android.net.Uri
import com.ayan.agent.codec.AudioCodecBridge
import com.ayan.agent.data.provider.AnthropicClient
import com.ayan.agent.data.provider.ApiKeyPool
import com.ayan.agent.data.provider.ApiLimitException
import com.ayan.agent.data.provider.BaUnlimitedClient
import com.ayan.agent.data.provider.BuiltInProviders
import com.ayan.agent.data.provider.ChatAttachment
import com.ayan.agent.data.provider.ChatMessage
import com.ayan.agent.data.provider.ChatTurnResult
import com.ayan.agent.data.provider.NetworkResilience
import com.ayan.agent.data.provider.OpenAiCompatibleClient
import com.ayan.agent.data.provider.evictIdleHttpConnections
import com.ayan.agent.data.provider.isLimitError
import com.ayan.agent.data.provider.isTransientServerError
import com.ayan.agent.data.provider.parseProviderErrorMessage
import com.ayan.agent.data.provider.popularModelsForProvider
import com.google.gson.Gson
import com.google.gson.JsonObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class ApprovalDecision {
    APPROVE_ONCE,
    APPROVE_ALL,
    REJECT
}

data class PendingToolApproval(
    val id: String,
    val sessionId: String,
    val details: ApprovalDetails,
    val deferred: CompletableDeferred<ApprovalDecision>
)

data class PendingUserQuestion(
    val id: String,
    val sessionId: String,
    val question: String,
    val contextNote: String = "",
    val options: List<String> = emptyList(),
    val allowCustom: Boolean = true,
    val deferred: CompletableDeferred<String>
)

data class StreamingAnswerPreview(
    val timestamp: Long,
    val answerText: String = "",
    val thinkingText: String = "",
    val stepLabel: String = "",
    val activeToolName: String = "",
    val liveToolTarget: String = "",
    val liveCodePreview: String = "",
    val isWritingCode: Boolean = false
)

data class LiveToolPreview(
    val toolName: String,
    val actionLabel: String,
    val targetPath: String,
    val codePreview: String,
    val isCodeLike: Boolean
)

/**
 * Extracts partial target file paths and streaming code/command bodies cleanly from incomplete
 * SSE tool_call argument JSON so the chat bubble can animate live typing in real time.
 */
object StreamingToolPreviewParser {

    fun extractJsonStringField(partialJson: String, fieldName: String): String {
        if (partialJson.isBlank() || fieldName.isBlank()) return ""
        val n = partialJson.length
        var i = 0
        while (i < n) {
            if (partialJson[i] == '"') {
                i++
                val keySb = StringBuilder()
                var terminated = false
                while (i < n) {
                    val c = partialJson[i]
                    if (c == '\\') {
                        if (i + 1 >= n) {
                            i++
                            break
                        }
                        when (val next = partialJson[i + 1]) {
                            'n' -> keySb.append('\n')
                            'r' -> keySb.append('\r')
                            't' -> keySb.append('\t')
                            '"' -> keySb.append('"')
                            '\\' -> keySb.append('\\')
                            '/' -> keySb.append('/')
                            else -> keySb.append(next)
                        }
                        i += 2
                    } else if (c == '"') {
                        terminated = true
                        i++
                        break
                    } else {
                        keySb.append(c)
                        i++
                    }
                }
                if (!terminated) break
                var j = i
                while (j < n && partialJson[j].isWhitespace()) j++
                if (j < n && partialJson[j] == ':') {
                    val key = keySb.toString()
                    j++
                    while (j < n && partialJson[j].isWhitespace()) j++
                    if (key == fieldName && j < n && partialJson[j] == '"') {
                        j++
                        val valSb = StringBuilder()
                        while (j < n) {
                            val vc = partialJson[j]
                            if (vc == '\\') {
                                if (j + 1 >= n) break
                                when (val vnext = partialJson[j + 1]) {
                                    'n' -> valSb.append('\n')
                                    'r' -> valSb.append('\r')
                                    't' -> valSb.append('\t')
                                    '"' -> valSb.append('"')
                                    '\\' -> valSb.append('\\')
                                    '/' -> valSb.append('/')
                                    'b' -> valSb.append('\b')
                                    'f' -> valSb.append('\u000C')
                                    'u' -> {
                                        if (j + 5 < n) {
                                            val hex = partialJson.substring(j + 2, j + 6)
                                            val code = hex.toIntOrNull(16)
                                            if (code != null) {
                                                valSb.append(code.toChar())
                                                j += 4
                                            }
                                        } else {
                                            break
                                        }
                                    }
                                    else -> valSb.append(vnext)
                                }
                                j += 2
                            } else if (vc == '"') {
                                break
                            } else {
                                valSb.append(vc)
                                j++
                            }
                        }
                        return valSb.toString()
                    }
                }
            } else {
                i++
            }
        }
        return ""
    }

    fun parse(toolName: String, partialArgsJson: String): LiveToolPreview {
        val cleanName = toolName.trim()
        val path = extractJsonStringField(partialArgsJson, "path")
        val command = extractJsonStringField(partialArgsJson, "command")
        val url = extractJsonStringField(partialArgsJson, "url")
        val content = extractJsonStringField(partialArgsJson, "content")
        val newString = extractJsonStringField(partialArgsJson, "new_string")
        val oldString = extractJsonStringField(partialArgsJson, "old_string")
        val jobId = extractJsonStringField(partialArgsJson, "job_id")

        val target = path.ifBlank { command }.ifBlank { url }.ifBlank { jobId }
        val code = when (cleanName) {
            "write_file", "github_write_file" -> content
            "edit_file", "github_edit_file" -> newString.ifBlank { oldString }
            "run_command" -> command
            else -> content.ifBlank { newString }
        }
        val isCode = cleanName in setOf(
            "write_file", "edit_file", "create_folder", "run_command", "github_write_file", "github_edit_file"
        )
        val action = when (cleanName) {
            "write_file", "github_write_file" -> "নতুন ফাইল লিখছে…"
            "edit_file", "github_edit_file" -> "কোড এডিট করছে…"
            "create_folder" -> "ফোল্ডার তৈরি করছে…"
            "run_command" -> "কমান্ড প্রস্তুত করছে…"
            "read_file", "search_files", "glob_files", "list_files" -> "প্রজেক্ট যাচাই করছে…"
            "list_background_commands", "read_background_command", "stop_background_command" -> "ব্যাকগ্রাউন্ড কমান্ড দেখছে…"
            else -> "টুল প্রস্তুত করছে ($cleanName)…"
        }
        return LiveToolPreview(
            toolName = cleanName,
            actionLabel = action,
            targetPath = target,
            codePreview = code,
            isCodeLike = isCode
        )
    }
}

data class TransientNotice(
    val id: String = UUID.randomUUID().toString(),
    val message: String
)

data class ApiLimitWarningState(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val summary: String,
    val rawServerResponse: String = "",
    val providerName: String = "",
    val modelId: String = "",
    val httpCode: Int? = null,
    val rotatedKeysCount: Int = 0
)

data class SessionAgentState(
    val sessionId: String,
    val busy: Boolean = false,
    val statusText: String = "",
    val elapsedSeconds: Int = 0,
    val feedItems: List<FeedItem>? = null,
    val pendingApproval: PendingToolApproval? = null,
    val pendingQuestion: PendingUserQuestion? = null,
    val streamingPreview: StreamingAnswerPreview? = null,
    val agentMemory: AgentMemory? = null,
    val workspaceStatus: WorkspaceAccessStatus? = null,
    val activeModelLabel: String = "",
    val transientNotice: TransientNotice? = null,
    val apiLimitWarning: ApiLimitWarningState? = null,
    val todos: List<ClaudeTodoItem> = emptyList(),
    val activeSkills: List<String> = emptyList(),
    val hasClaudeMd: Boolean = false,
    val skillsLoaded: Boolean = false,
    val lastCompletionSummary: String = "",
    val pipeline: AgentPipelineSnapshot? = null
)

data class QueuedAgentRun(
    val sessionId: String,
    val userPrompt: String,
    val latestAttachments: List<ChatAttachment> = emptyList(),
    val isResume: Boolean = false
)

/**
 * Application-scoped agent execution engine.
 * Owns active agent coroutines, multi-step tool loops, interactive approval gates,
 * persistent cross-key/cross-model AgentMemory checkpoints, and live feed/notification state.
 * Running inside [com.ayan.agent.AgentRunService] keeps tasks alive even when the user
 * switches apps or leaves the screen.
 */
object AgentExecutionManager {

    private val gson = Gson()
    private val fallbackScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _states = MutableStateFlow<Map<String, SessionAgentState>>(emptyMap())
    val allStates: StateFlow<Map<String, SessionAgentState>> = _states.asStateFlow()

    private val elapsedFlows = ConcurrentHashMap<String, MutableStateFlow<Int>>()
    private val queuedRuns = ConcurrentHashMap<String, QueuedAgentRun>()
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeTickers = ConcurrentHashMap<String, Job>()
    private val stopFlags = ConcurrentHashMap<String, AtomicBoolean>()

    @Volatile
    private var notificationSyncCallback: (() -> Unit)? = null

    fun setNotificationSyncCallback(cb: (() -> Unit)?) {
        notificationSyncCallback = cb
    }

    fun stateFor(sessionId: String): Flow<SessionAgentState> =
        allStates.map { it[sessionId] ?: SessionAgentState(sessionId) }.distinctUntilChanged()

    fun elapsedSecondsFor(sessionId: String): StateFlow<Int> =
        elapsedFlows.getOrPut(sessionId) { MutableStateFlow(0) }.asStateFlow()

    fun currentElapsedSeconds(sessionId: String): Int =
        elapsedFlows[sessionId]?.value ?: 0

    fun currentState(sessionId: String): SessionAgentState =
        _states.value[sessionId] ?: SessionAgentState(sessionId)

    fun hasActiveWork(): Boolean =
        _states.value.values.any { it.busy }

    fun enqueueRun(run: QueuedAgentRun) {
        queuedRuns[run.sessionId] = run
    }

    fun consumeQueuedRun(sessionId: String): QueuedAgentRun? = queuedRuns.remove(sessionId)

    fun submitApproval(sessionId: String, decision: ApprovalDecision) {
        val pending = currentState(sessionId).pendingApproval ?: return
        if (!pending.deferred.isCompleted) {
            pending.deferred.complete(decision)
        }
        updateState(sessionId) { it.copy(pendingApproval = null) }
        notificationSyncCallback?.invoke()
    }

    fun submitUserQuestionAnswer(sessionId: String, answer: String) {
        val pending = currentState(sessionId).pendingQuestion ?: return
        if (!pending.deferred.isCompleted) {
            pending.deferred.complete(answer.trim().ifBlank { "Skipped" })
        }
        updateState(sessionId) { it.copy(pendingQuestion = null) }
        notificationSyncCallback?.invoke()
    }

    fun clearTransientNotice(sessionId: String, noticeId: String) {
        updateState(sessionId) { st ->
            if (st.transientNotice?.id == noticeId) st.copy(transientNotice = null) else st
        }
    }

    fun dismissApiLimitWarning(sessionId: String) {
        updateState(sessionId) { it.copy(apiLimitWarning = null) }
    }

    internal fun showOneShotTransientNotice(
        sessionId: String,
        message: String,
        durationMs: Long = 3400L
    ): String {
        val notice = TransientNotice(message = message)
        updateState(sessionId) { it.copy(transientNotice = notice) }
        if (durationMs > 0L) {
            fallbackScope.launch {
                delay(durationMs)
                clearTransientNotice(sessionId, notice.id)
            }
        }
        return notice.id
    }

    fun stopTask(context: Context, sessionId: String) {
        val current = currentState(sessionId)
        if (!current.busy && activeJobs[sessionId] == null) return

        stopFlags.getOrPut(sessionId) { AtomicBoolean(true) }.set(true)
        current.pendingApproval?.deferred?.let { def ->
            if (!def.isCompleted) def.complete(ApprovalDecision.REJECT)
        }
        current.pendingQuestion?.deferred?.let { def ->
            if (!def.isCompleted) def.complete("[ব্যবহারকারীর অনুরোধে থামানো হয়েছে]")
        }
        activeTickers.remove(sessionId)?.cancel()
        activeJobs.remove(sessionId)?.cancel()

        val cleanedFeed = (current.feedItems ?: emptyList())
            .filter { it.kind != FeedKind.THINKING }
            .map { item ->
                if (item.kind == FeedKind.ACTIVITY) {
                    val stoppedSteps = item.safeActivities().map { st ->
                        if (st.status == ActivityStepStatus.RUNNING) {
                            st.copy(
                                status = ActivityStepStatus.FAILED,
                                output = if (st.output.isBlank()) "[ব্যবহারকারীর অনুরোধে থামানো হয়েছে]" else "${st.output}\n[ব্যবহারকারীর অনুরোধে থামানো হয়েছে]"
                            )
                        } else st
                    }
                    item.copy(
                        text = formatConsolidatedActivityTitle(stoppedSteps),
                        activities = stoppedSteps
                    )
                } else {
                    item
                }
            }
            .toMutableList()
        cleanedFeed.add(FeedItem(FeedKind.SYSTEM, "ব্যবহারকারীর অনুরোধে কাজ থামানো হয়েছে।"))

        val pausedMemory = (current.agentMemory ?: AgentMemory()).copy(
            status = "PAUSED_BY_USER",
            lastError = "ব্যবহারকারীর নির্দেশে থামানো হয়েছে",
            updatedAt = System.currentTimeMillis()
        )

        elapsedFlows.getOrPut(sessionId) { MutableStateFlow(0) }.value = 0
        updateState(sessionId) {
            it.copy(
                busy = false,
                statusText = "",
                elapsedSeconds = 0,
                pendingApproval = null,
                pendingQuestion = null,
                streamingPreview = null,
                feedItems = cleanedFeed,
                agentMemory = pausedMemory
            )
        }
        notificationSyncCallback?.invoke()

        fallbackScope.launch {
            val store = ChatSessionStore(context.applicationContext)
            val existing = store.getById(sessionId)
            if (existing != null) {
                store.saveSession(
                    existing.copy(
                        items = cleanedFeed,
                        agentMemory = pausedMemory
                    )
                )
            }
        }
    }

    fun startRunInScope(
        context: Context,
        scope: CoroutineScope,
        run: QueuedAgentRun,
        onAllFinished: () -> Unit
    ) {
        val appContext = context.applicationContext
        val sessionId = run.sessionId
        if (currentState(sessionId).busy) return

        val stopFlag = AtomicBoolean(false)
        stopFlags[sessionId] = stopFlag

        val elapsedFlow = elapsedFlows.getOrPut(sessionId) { MutableStateFlow(0) }
        elapsedFlow.value = 0

        updateState(sessionId) {
            it.copy(
                busy = true,
                statusText = if (run.isResume) "পূর্বের মেমোরি থেকে কাজ শুরু হচ্ছে…" else "ধাপ ১/১০: অনুরোধ গ্রহণ করছে…",
                elapsedSeconds = 0,
                pendingApproval = null,
                pendingQuestion = null,
                streamingPreview = null,
                apiLimitWarning = null,
                pipeline = AgentPipelineSnapshot(
                    intent = AgentIntent.CODING_TASK,
                    activeStage = AgentStage.RECEIVE_REQUEST,
                    detailNote = "User-এর অনুরোধ গ্রহণ করা হয়েছে"
                )
            )
        }
        notificationSyncCallback?.invoke()

        activeTickers.remove(sessionId)?.cancel()
        activeTickers[sessionId] = scope.launch {
            while (isActive && currentState(sessionId).busy && !stopFlag.get()) {
                delay(1000L)
                if (currentState(sessionId).busy && !stopFlag.get()) {
                    val nextSec = elapsedFlow.value + 1
                    elapsedFlow.value = nextSec
                    if (nextSec % 3 == 0) {
                        notificationSyncCallback?.invoke()
                    }
                }
            }
        }

        activeJobs.remove(sessionId)?.cancel()
        activeJobs[sessionId] = scope.launch {
            try {
                executeAgentLoop(appContext, run, stopFlag)
            } catch (_: CancellationException) {
                // Handled gracefully by stopTask()
            } catch (e: Exception) {
                if (!stopFlag.get()) {
                    val errDetail = e.message?.take(300)?.ifBlank { null }
                        ?: e::class.java.simpleName
                    val userMsg = "অনুরোধ প্রসেস করতে অপ্রত্যাশিত ত্রুটি হয়েছে:\n$errDetail\n\nসমাধান: আবার চেষ্টা করুন অথবা প্রোভাইডার/মডেল পরিবর্তন করুন।"
                    val store = ChatSessionStore(appContext)
                    val existing = store.getById(sessionId)
                    val cleanedFeed = (existing?.items ?: currentState(sessionId).feedItems.orEmpty())
                        .filter { it.kind != FeedKind.THINKING }
                        .toMutableList()
                    if (cleanedFeed.lastOrNull()?.text != userMsg) {
                        cleanedFeed.add(FeedItem(FeedKind.SYSTEM, userMsg))
                    }
                    val updatedMem = (existing?.agentMemory ?: currentState(sessionId).agentMemory ?: AgentMemory()).copy(
                        status = "INTERRUPTED_ERROR",
                        lastError = errDetail.take(220),
                        updatedAt = System.currentTimeMillis()
                    )
                    if (existing != null) {
                        store.saveSession(existing.copy(items = cleanedFeed, agentMemory = updatedMem))
                    }
                    updateState(sessionId) {
                        it.copy(
                            feedItems = cleanedFeed,
                            agentMemory = updatedMem,
                            apiLimitWarning = ApiLimitWarningState(
                                title = "এজেন্ট রান ত্রুটি",
                                summary = userMsg,
                                rawServerResponse = e.stackTraceToString().take(1500)
                            )
                        )
                    }
                }
            } finally {
                activeTickers.remove(sessionId)?.cancel()
                activeJobs.remove(sessionId)
                elapsedFlow.value = 0
                if (!stopFlag.get()) {
                    updateState(sessionId) {
                        it.copy(
                            busy = false,
                            statusText = "",
                            elapsedSeconds = 0,
                            pendingApproval = null,
                            pendingQuestion = null,
                            streamingPreview = null
                        )
                    }
                }
                notificationSyncCallback?.invoke()
                onAllFinished()
            }
        }
    }

    private suspend fun executeAgentLoop(
        appContext: Context,
        run: QueuedAgentRun,
        stopFlag: AtomicBoolean
    ) {
        val sessionId = run.sessionId
        val sessionStore = ChatSessionStore(appContext)
        val settingsStore = SettingsStore(appContext)

        var session = sessionStore.getById(sessionId)
            ?: sessionStore.createSession(
                folderName = settingsStore.workFolderName.first(),
                folderPath = settingsStore.workFolderPath.first(),
                folderUri = settingsStore.workFolderUri.first(),
                providerId = settingsStore.providerId.first(),
                modelId = settingsStore.modelId.first().ifBlank { null }
            )

        val feed = session.items.filter { it.kind != FeedKind.THINKING }.toMutableList()
        val folderPath = session.folderPath ?: settingsStore.workFolderPath.first()
        val folderUri = session.folderUri ?: settingsStore.workFolderUri.first()
        val folderName = session.folderName ?: settingsStore.workFolderName.first()

        var memory = (session.agentMemory ?: AgentMemory()).let { prev ->
            val goal = if (run.isResume) {
                prev.lastTaskGoal.ifBlank { run.userPrompt }
            } else {
                run.userPrompt.ifBlank { prev.lastTaskGoal }
            }
            prev.copy(
                lastTaskGoal = goal,
                status = "RUNNING",
                lastError = null,
                updatedAt = System.currentTimeMillis()
            )
        }

        suspend fun syncAndPersist(
            newStatusText: String? = null,
            newWorkspaceStatus: WorkspaceAccessStatus? = null,
            mem: AgentMemory = memory
        ) {
            val snapshot = feed.toList()
            updateState(sessionId) { st ->
                st.copy(
                    statusText = newStatusText ?: st.statusText,
                    feedItems = snapshot,
                    agentMemory = mem,
                    workspaceStatus = newWorkspaceStatus ?: st.workspaceStatus
                )
            }
            session = session.copy(
                folderName = folderName,
                folderPath = folderPath,
                folderUri = folderUri,
                providerId = settingsStore.providerId.first(),
                modelId = settingsStore.modelId.first().ifBlank { null },
                items = feed.filter { it.kind != FeedKind.THINKING },
                agentMemory = mem
            )
            sessionStore.saveSession(session)
            notificationSyncCallback?.invoke()
        }

        syncAndPersist()

        val providerId = settingsStore.providerId.first()
        val customProviders = settingsStore.customProviders.first()
        val ollamaBaseUrl = settingsStore.ollamaBaseUrl.first()
        val allKeys = settingsStore.apiKeysMap.first()
        val pool = ApiKeyPool(allKeys[providerId].orEmpty())
        val config = BuiltInProviders.byId(providerId, customProviders, ollamaBaseUrl)
        val model = settingsStore.modelId.first().ifBlank { config?.defaultModel ?: "gpt-4o-mini" }

        updateState(sessionId) { it.copy(activeModelLabel = model) }

        if (providerId == "ba_unlimited" && !settingsStore.baUnlimitedUnlocked.first()) {
            val warningMsg = "BA UNLIMITED লক করা আছে। Settings বা Provider মেনু থেকে পাসওয়ার্ড দিয়ে আনলক করুন অথবা অন্য মডেল নির্বাচন করুন।"
            if (feed.lastOrNull()?.text != warningMsg) {
                feed.add(FeedItem(FeedKind.SYSTEM, warningMsg))
            }
            updateState(sessionId) {
                it.copy(
                    apiLimitWarning = ApiLimitWarningState(
                        title = "BA UNLIMITED আনলক প্রয়োজন",
                        summary = warningMsg,
                        providerName = config?.name ?: providerId,
                        modelId = model
                    )
                )
            }
            memory = memory.copy(
                status = "INTERRUPTED_ERROR",
                lastError = "BA UNLIMITED locked",
                lastProviderId = providerId,
                lastModelId = model,
                updatedAt = System.currentTimeMillis()
            )
            syncAndPersist(mem = memory)
            return
        }

        if (config?.requiresApiKey != false && !pool.hasKeys()) {
            val providerTitle = config?.name ?: providerId
            val warningMsg = "Settings-এ $providerTitle-এর API key যোগ করুন, তারপর আবার চেষ্টা করুন অথবা Key ছাড়াই ফ্রি প্রোভাইডার (Kilo Code, OVHcloud AI, LLM7.io) ব্যবহার করুন।"
            if (feed.lastOrNull()?.text != warningMsg) {
                feed.add(FeedItem(FeedKind.SYSTEM, warningMsg))
            }
            updateState(sessionId) {
                it.copy(
                    apiLimitWarning = ApiLimitWarningState(
                        title = "API Key পাওয়া যায়নি",
                        summary = warningMsg,
                        providerName = providerTitle,
                        modelId = model
                    )
                )
            }
            memory = memory.copy(
                status = "INTERRUPTED_ERROR",
                lastError = "API key missing for $providerId",
                lastProviderId = providerId,
                lastModelId = model,
                updatedAt = System.currentTimeMillis()
            )
            syncAndPersist(mem = memory)
            return
        }

        if (providerId == "ollama" &&
            config?.baseUrl?.contains("ollama.com", ignoreCase = true) == true &&
            !pool.hasKeys()
        ) {
            val warningMsg = "Ollama Cloud (ollama.com) ব্যবহার করতে ফ্রি API Key প্রয়োজন।\n\n" +
                "সমাধান: Settings → Ollama → Connect চেপে Ollama Cloud Key যুক্ত করুন, অথবা Local Ollama চালু করুন কিংবা Key ছাড়াই চলতে Kilo Code / OVHcloud AI / LLM7.io প্রোভাইডার বেছে নিন।"
            if (feed.lastOrNull()?.text != warningMsg) {
                feed.add(FeedItem(FeedKind.SYSTEM, warningMsg))
            }
            updateState(sessionId) {
                it.copy(
                    apiLimitWarning = ApiLimitWarningState(
                        title = "Ollama Cloud Key প্রয়োজন",
                        summary = warningMsg,
                        providerName = config.name,
                        modelId = model,
                        httpCode = 401
                    )
                )
            }
            memory = memory.copy(
                status = "INTERRUPTED_ERROR",
                lastError = "Ollama Cloud requires API key",
                lastProviderId = providerId,
                lastModelId = model,
                updatedAt = System.currentTimeMillis()
            )
            syncAndPersist(mem = memory)
            return
        }

        val wsStatus = WorkspaceTools.diagnoseWorkspace(appContext, folderPath, folderUri, folderName)
        val latestUserText = run.userPrompt.ifBlank {
            feed.lastOrNull { it.kind == FeedKind.USER }?.text.orEmpty()
        }
        val currentWsKey = folderPath ?: folderUri ?: ""

        var pipelineSnapshot = AgentPipelineSnapshot(
            intent = AgentIntent.CODING_TASK,
            activeStage = AgentStage.UNDERSTAND_INTENT,
            completedStages = setOf(AgentStage.RECEIVE_REQUEST),
            detailNote = "সাধারণ চ্যাট নাকি কোডিং টাস্ক তা বিশ্লেষণ করছে"
        )
        updateState(sessionId) {
            it.copy(
                statusText = "ধাপ ২/১০: অনুরোধের ধরন বুঝছে…",
                pipeline = pipelineSnapshot
            )
        }

        val githubConnected = settingsStore.githubConnected.first()
        val githubUsername = settingsStore.githubUsername.first()
        val githubSelectedRepo = settingsStore.githubSelectedRepo.first()
        val githubSelectedBranch = settingsStore.githubSelectedBranch.first()

        val promptBundle = WorkspaceTools.resolvePromptContext(
            context = appContext,
            folderPath = folderPath,
            folderUri = folderUri,
            folderName = folderName,
            agentMemory = memory,
            latestUserPrompt = latestUserText,
            providerId = providerId,
            providerName = config?.name ?: providerId,
            modelId = model,
            hasAttachments = run.latestAttachments.isNotEmpty(),
            isResume = run.isResume,
            githubConnected = githubConnected,
            githubUsername = githubUsername,
            githubSelectedRepo = githubSelectedRepo,
            githubSelectedBranch = githubSelectedBranch
        )

        var lastUniqueStamp = System.currentTimeMillis()
        fun nextStamp(): Long {
            val now = System.currentTimeMillis()
            lastUniqueStamp = if (now > lastUniqueStamp) now else lastUniqueStamp + 1L
            return lastUniqueStamp
        }

        fun upsertSingleCommandStep(cmdStamp: Long, step: AgentActivityStep) {
            val item = FeedItem(
                kind = FeedKind.ACTIVITY,
                text = step.title,
                activities = listOf(step),
                timestamp = cmdStamp
            )
            synchronized(feed) {
                val existingIdx = feed.indexOfFirst { it.kind == FeedKind.ACTIVITY && it.timestamp == cmdStamp }
                if (existingIdx >= 0) {
                    feed[existingIdx] = item
                } else {
                    feed.add(item)
                }
            }
        }

        if (promptBundle.intent != AgentIntent.CODING_TASK) {
            pipelineSnapshot = pipelineSnapshot.copy(
                intent = promptBundle.intent,
                activeStage = AgentStage.FINAL_RESPONSE,
                completedStages = setOf(AgentStage.RECEIVE_REQUEST, AgentStage.UNDERSTAND_INTENT),
                detailNote = if (promptBundle.intent == AgentIntent.AGENT_INFO) {
                    "এজেন্ট সম্পর্কিত প্রশ্ন — সরাসরি উত্তর দিচ্ছে"
                } else {
                    "সাধারণ চ্যাট — দ্রুত উত্তর দিচ্ছে"
                }
            )
            updateState(sessionId) {
                it.copy(
                    statusText = pipelineSnapshot.detailNote,
                    pipeline = pipelineSnapshot,
                    activeSkills = emptyList(),
                    hasClaudeMd = memory.cachedClaudeMd.isNotBlank(),
                    skillsLoaded = memory.skillsLoaded
                )
            }
        } else {
            pipelineSnapshot = pipelineSnapshot.copy(
                intent = AgentIntent.CODING_TASK,
                activeStage = AgentStage.DISCOVER_SKILLS,
                completedStages = setOf(AgentStage.RECEIVE_REQUEST, AgentStage.UNDERSTAND_INTENT),
                detailNote = "Termux/Skill Repository থেকে প্রয়োজনীয় স্কিল খুঁজছে ও পড়ছে"
            )
            updateState(sessionId) {
                it.copy(
                    statusText = "ধাপ ৩/১০: Termux Skill Repository থেকে স্কিল পড়ছে…",
                    pipeline = pipelineSnapshot
                )
            }

            val needsOneTimeSkillLoad = !memory.skillsLoaded || memory.lastSkillsWorkspaceKey != currentWsKey
            val skillsDir = withContext(Dispatchers.IO) {
                ClaudeCodeSkills.syncSkillsToAppCache(appContext, promptBundle.allSkills)
            }
            val readTermuxSkills = withContext(Dispatchers.IO) {
                ClaudeCodeSkills.readSkillsFromTermuxRepo(
                    skillsRoot = skillsDir,
                    matchedSkills = promptBundle.matchedSkills,
                    fallbackSkills = promptBundle.allSkills
                )
            }

            if (needsOneTimeSkillLoad) {
                val digest = ClaudeCodeSkills.buildAllSkillsMemoryDigest(promptBundle.allSkills)
                val skillNames = promptBundle.allSkills.map { it.id }
                memory = memory.copy(
                    skillsLoaded = true,
                    loadedSkillNames = skillNames,
                    cachedSkillsDigest = digest,
                    cachedClaudeMd = promptBundle.claudeContext.claudeMd.orEmpty(),
                    cachedClaudeMdSource = promptBundle.claudeContext.claudeMdSource,
                    lastSkillsWorkspaceKey = currentWsKey,
                    updatedAt = System.currentTimeMillis()
                )
            }

            val matchedIds = readTermuxSkills.map { it.first.name }
            val skillStamp = nextStamp()
            upsertSingleCommandStep(
                cmdStamp = skillStamp,
                step = AgentActivityStep(
                    id = "skills_discover_$skillStamp",
                    toolName = "read_skill",
                    title = "Skill Repo: ${readTermuxSkills.size}টি প্রাসঙ্গিক স্কিল লোড",
                    purpose = "ব্যবহারকারীর কাজের ধরন অনুযায়ী সঠিক ওয়ার্কফ্লো ও স্কিল গাইডলাইন পড়া হয়েছে",
                    folderPath = skillsDir?.absolutePath ?: (folderName ?: "/"),
                    commandOrDetail = "Matched: ${matchedIds.joinToString(", ")}",
                    output = buildString {
                        appendLine("Termux/Skill Repository থেকে ${readTermuxSkills.size}টি প্রাসঙ্গিক স্কিল পড়া হয়েছে (মোট ${promptBundle.allSkills.size}টি স্কিল মেমোরিতে সংরক্ষিত):")
                        readTermuxSkills.forEach { (sk, body) ->
                            appendLine("• ${sk.name} (${sk.id}) [${sk.category}] — ${body.lines().size} lines")
                        }
                        if (!promptBundle.claudeContext.claudeMd.isNullOrBlank()) {
                            appendLine("\nProject rules loaded from ${promptBundle.claudeContext.claudeMdSource ?: "CLAUDE.md"}")
                        }
                        if (skillsDir != null) {
                            appendLine("\nSkill Repository: ${skillsDir.absolutePath}")
                        }
                    }.trim(),
                    status = ActivityStepStatus.DONE,
                    timestamp = skillStamp
                )
            )

            pipelineSnapshot = pipelineSnapshot.copy(
                activeStage = if (wsStatus.isReadable) AgentStage.INSPECT_PROJECT else AgentStage.CREATE_PLAN,
                completedStages = setOf(
                    AgentStage.RECEIVE_REQUEST,
                    AgentStage.UNDERSTAND_INTENT,
                    AgentStage.DISCOVER_SKILLS
                ),
                discoveredSkills = matchedIds,
                detailNote = if (wsStatus.isReadable) {
                    "প্রজেক্ট ফাইল (${wsStatus.fileCount} files, ${wsStatus.dirCount} folders) বিশ্লেষণ করছে"
                } else {
                    "প্রম্পট পরিমার্জন ও কাজের ধাপ তৈরি করছে"
                }
            )
            updateState(sessionId) {
                it.copy(
                    activeSkills = promptBundle.matchedSkills.map { sk -> sk.name },
                    hasClaudeMd = memory.cachedClaudeMd.isNotBlank() || !promptBundle.claudeContext.claudeMd.isNullOrBlank(),
                    skillsLoaded = memory.skillsLoaded,
                    statusText = if (wsStatus.isReadable) {
                        "ধাপ ৪/১০: প্রজেক্ট ও ফাইল বিশ্লেষণ করছে…"
                    } else {
                        "ধাপ ৫/১০: কাজের প্ল্যান তৈরি করছে…"
                    },
                    pipeline = pipelineSnapshot
                )
            }
        }
        val workingMessages = buildConversationMessages(
            appContext = appContext,
            systemPrompt = promptBundle.systemPrompt,
            feed = feed,
            latestAttachments = run.latestAttachments
        ).toMutableList()

        if (run.isResume) {
            workingMessages.add(
                ChatMessage(
                    role = "user",
                    content = "[RESUME TASK] Continue cleanly from the Persistent Agent Memory & Checkpoint above. " +
                        "Pick up from the next unfinished step without repeating edits already done."
                )
            )
        }

        val baseTools = when {
            !promptBundle.isSubstantiveTask -> emptyList()
            wsStatus.isReadable -> WorkspaceTools.fullAgentToolSpecs
            else -> WorkspaceTools.noWorkspaceToolSpecs
        }
        val activeTools = if (promptBundle.isSubstantiveTask && githubConnected) {
            baseTools + WorkspaceTools.githubToolSpecs
        } else {
            baseTools
        }
        val fallbackOn = settingsStore.multiKeyFallback.first()
        val effort = settingsStore.agentEffort.first()

        val maxAgentSteps = effort.maxSteps
        var completedNormally = false
        var consecutiveStallNudges = 0
        var totalStallNudges = 0
        var thinkingOnlyNudges = 0
        var latestTodos = emptyList<ClaudeTodoItem>()
        var workspaceMutatedInRun = false
        var ranVerificationSinceLastMutation = false
        var lastVerificationFailed = false
        var selfCorrectionCount = 0
        val mutatedFilesInRun = linkedSetOf<String>()
        val testRecordsInRun = mutableListOf<TestExecutionRecord>()

        fun advancePipeline(
            activeStage: AgentStage,
            markCompleted: Set<AgentStage> = emptySet(),
            note: String? = null
        ) {
            pipelineSnapshot = pipelineSnapshot.copy(
                activeStage = activeStage,
                completedStages = pipelineSnapshot.completedStages + markCompleted,
                selfCorrectionCount = selfCorrectionCount,
                testRecords = testRecordsInRun.toList(),
                detailNote = note ?: pipelineSnapshot.detailNote
            )
            updateState(sessionId) { it.copy(pipeline = pipelineSnapshot) }
        }

        val maxContinuationCycles = 12
        var globalStep = 0
        for (cycle in 0 until maxContinuationCycles) {
            if (completedNormally || stopFlag.get()) break
            if (cycle > 0) {
                compactWorkingMessages(workingMessages, memory)
                val cycleNum = cycle + 1
                val donePreview = memory.completedSteps.takeLast(5).joinToString(" | ").ifBlank { "previous steps completed" }
                val pendingPreview = latestTodos.filter { it.status != "completed" }.joinToString("; ") { it.content }
                val continueNote = buildString {
                    append("[AUTO-CONTINUE CYCLE #$cycleNum] Step budget seamlessly extended — keep working continuously without pausing! ")
                    append("Completed so far: $donePreview. ")
                    if (pendingPreview.isNotBlank()) {
                        append("Remaining todos: $pendingPreview. ")
                    }
                    append("Execute the next needed tools or final verification right now.")
                }
                workingMessages.add(ChatMessage(role = "user", content = continueNote))
                updateState(sessionId) {
                    it.copy(
                        statusText = "স্বয়ংক্রিয়ভাবে পরবর্তী ধাপে এগোচ্ছে (সাইকেল $cycleNum)…",
                        feedItems = synchronized(feed) { feed.toList() }
                    )
                }
                notificationSyncCallback?.invoke()
            }

        for (step in 0 until maxAgentSteps) {
            currentCoroutineContext().ensureActive()
            if (stopFlag.get() || completedNormally) break

            globalStep++
            val stepNum = globalStep
            val stepLabel = when {
                promptBundle.intent == AgentIntent.CASUAL_CHAT -> "সরাসরি উত্তর দিচ্ছে…"
                promptBundle.intent == AgentIntent.AGENT_INFO -> "এজেন্ট সম্পর্কিত উত্তর দিচ্ছে…"
                stepNum == 1 -> "ধাপ ${pipelineSnapshot.activeStage.stepNumber}/১০: ${pipelineSnapshot.activeStage.title}…"
                else -> "ধাপ ${pipelineSnapshot.activeStage.stepNumber}/১০: ${pipelineSnapshot.activeStage.title}…"
            }

            val stepStamp = nextStamp()
            val initialThinkLabel = when {
                promptBundle.intent != AgentIntent.CODING_TASK -> "উত্তর তৈরি করছে…"
                stepNum == 1 -> "প্রজেক্ট ও স্কিল বুঝে প্ল্যান করছে…"
                else -> "ফাইল যাচাই করে পরবর্তী ধাপ চালাচ্ছে…"
            }
            updateState(sessionId) {
                it.copy(
                    statusText = stepLabel,
                    streamingPreview = StreamingAnswerPreview(
                        timestamp = stepStamp,
                        answerText = "",
                        thinkingText = "",
                        stepLabel = initialThinkLabel
                    ),
                    workspaceStatus = wsStatus,
                    pipeline = pipelineSnapshot
                )
            }
            notificationSyncCallback?.invoke()

            var turnResult: ChatTurnResult? = null
            var lastError: Exception? = null
            val streamBuffer = StringBuilder()
            val thinkingBuffer = StringBuilder()
            var liveToolName = ""
            var liveToolArgs = ""
            val streamLock = Any()
            var lastUiFlushMs = 0L
            var lastEmittedAnswer = ""
            var lastEmittedThink = ""
            var lastEmittedToolSig = ""
            val streamActive = AtomicBoolean(true)
            var transientRetriesUsed = 0

            fun flushLivePreview(forceNow: Boolean = false) {
                if (!streamActive.get() || stopFlag.get()) return
                val now = System.currentTimeMillis()
                if (!forceNow && now - lastUiFlushMs < 180L) return
                lastUiFlushMs = now
                val (rawAns, rawThink, rawToolName, rawToolArgs) = synchronized(streamLock) {
                    listOf(streamBuffer.toString(), thinkingBuffer.toString(), liveToolName, liveToolArgs)
                }
                val (thinkFromTags, visibleRaw) = extractThinkingAndVisibleText(rawAns, rawThink)
                val strippedVisible = if (visibleRaw.contains("<tool_call>") || visibleRaw.contains("```")) {
                    WorkspaceTools.stripInlineToolCalls(visibleRaw)
                } else {
                    visibleRaw
                }
                val cleanVisible = sanitizeVisibleModelText(strippedVisible, latestUserText)
                val cleanThink = sanitizeVisibleModelText(thinkFromTags, latestUserText)
                val cappedAnswer = if (cleanVisible.length > 10_000) cleanVisible.takeLast(10_000) else cleanVisible
                val cappedThink = if (cleanThink.length > 32_000) cleanThink.takeLast(32_000) else cleanThink
                val liveTool = if (rawToolName.isNotBlank()) {
                    StreamingToolPreviewParser.parse(rawToolName, rawToolArgs)
                } else {
                    null
                }
                val toolSig = "${liveTool?.toolName.orEmpty()}:${liveTool?.codePreview?.length ?: 0}:${liveTool?.targetPath.orEmpty()}"
                if (!forceNow &&
                    cappedAnswer == lastEmittedAnswer &&
                    cappedThink == lastEmittedThink &&
                    toolSig == lastEmittedToolSig
                ) return
                lastEmittedAnswer = cappedAnswer
                lastEmittedThink = cappedThink
                lastEmittedToolSig = toolSig
                val liveStepText = when {
                    liveTool != null -> "ধাপ $stepNum: ${liveTool.actionLabel}"
                    cappedAnswer.isNotBlank() -> "ধাপ $stepNum: উত্তর ও অ্যাকশন তৈরি হচ্ছে…"
                    cappedThink.isNotBlank() -> "ধাপ $stepNum: গভীরভাবে চিন্তা করছে…"
                    else -> stepLabel
                }
                updateState(sessionId) {
                    it.copy(
                        statusText = liveStepText,
                        streamingPreview = StreamingAnswerPreview(
                            timestamp = stepStamp,
                            answerText = cappedAnswer,
                            thinkingText = cappedThink,
                            stepLabel = liveTool?.actionLabel
                                ?: if (cappedAnswer.isBlank() && cappedThink.isBlank()) initialThinkLabel else "",
                            activeToolName = liveTool?.toolName.orEmpty(),
                            liveToolTarget = liveTool?.targetPath.orEmpty(),
                            liveCodePreview = liveTool?.codePreview.orEmpty(),
                            isWritingCode = liveTool?.isCodeLike == true
                        )
                    )
                }
            }

            var activeModel = model
            val triedKeylessModels = mutableSetOf(activeModel)
            val keylessBackupModels = if (config?.requiresApiKey == false && !pool.hasKeys() && providerId in setOf("free_ai", "kilo", "ovhcloud", "llm7", "pollinations")) {
                popularModelsForProvider(providerId).map { it.id }.filter { it != activeModel }
            } else {
                emptyList()
            }
            var keylessFallbacksUsed = 0
            var keysRotatedInStep = 0
            while (turnResult == null) {
                currentCoroutineContext().ensureActive()
                if (stopFlag.get()) break
                val key = if (config?.requiresApiKey == false && !pool.hasKeys()) {
                    ""
                } else {
                    pool.current() ?: break
                }
                synchronized(streamLock) {
                    streamBuffer.clear()
                    thinkingBuffer.clear()
                    liveToolName = ""
                    liveToolArgs = ""
                }
                lastEmittedAnswer = ""
                lastEmittedThink = ""
                lastEmittedToolSig = ""
                lastUiFlushMs = 0L
                streamActive.set(true)
                try {
                    val onDelta: (String) -> Unit = { delta ->
                        if (!stopFlag.get()) {
                            synchronized(streamLock) { streamBuffer.append(delta) }
                            flushLivePreview()
                        }
                    }
                    val onThinkingDelta: (String) -> Unit = { thinkDelta ->
                        if (!stopFlag.get()) {
                            synchronized(streamLock) {
                                if (thinkingBuffer.length < 48_000) thinkingBuffer.append(thinkDelta)
                            }
                            flushLivePreview()
                        }
                    }
                    val onToolCallDelta: (String, String) -> Unit = { tName, tArgs ->
                        if (!stopFlag.get()) {
                            synchronized(streamLock) {
                                liveToolName = tName
                                liveToolArgs = tArgs
                            }
                            flushLivePreview()
                        }
                    }

                    turnResult = when {
                        providerId == "ba_unlimited" -> {
                            BaUnlimitedClient.chatAgentTurnStream(
                                apiKeyOverride = key,
                                model = activeModel,
                                messages = workingMessages,
                                tools = activeTools,
                                onDelta = onDelta,
                                onThinkingDelta = onThinkingDelta,
                                sessionKey = sessionId,
                                effort = effort
                            )
                        }
                        config?.needsAnthropicApi == true -> {
                            AnthropicClient().chatAgentTurnStream(
                                key, activeModel, workingMessages, activeTools, onDelta, onThinkingDelta, effort, onToolCallDelta
                            )
                        }
                        else -> {
                            OpenAiCompatibleClient(config?.chatBaseUrl() ?: "").chatAgentTurnStream(
                                key, activeModel, workingMessages, activeTools, onDelta, onThinkingDelta, effort, onToolCallDelta
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    val apiCode = (e as? ApiLimitException)?.code
                    val nextKeylessModel = if (keylessFallbacksUsed < 2 &&
                        (apiCode in listOf(402, 429, 503, 404) || isTransientServerError(e))
                    ) {
                        keylessBackupModels.firstOrNull { it !in triedKeylessModels }
                    } else null
                    when {
                        fallbackOn && isLimitError(e) && pool.rotate() -> {
                            keysRotatedInStep++
                            syncAndPersist(newStatusText = "পরের API key দিয়ে কাজ চালানো হচ্ছে…")
                        }
                        nextKeylessModel != null -> {
                            triedKeylessModels.add(nextKeylessModel)
                            activeModel = nextKeylessModel
                            keylessFallbacksUsed++
                            updateState(sessionId) {
                                it.copy(
                                    activeModelLabel = nextKeylessModel,
                                    statusText = "ব্যাকআপ ফ্রি মডেল ($nextKeylessModel) দিয়ে চেষ্টা করছে…"
                                )
                            }
                            notificationSyncCallback?.invoke()
                        }
                        isTransientServerError(e) && transientRetriesUsed < 4 -> {
                            transientRetriesUsed++
                            evictIdleHttpConnections()
                            val backoffMs = (1500L * transientRetriesUsed).coerceAtMost(6000L)
                            updateState(sessionId) {
                                it.copy(statusText = "নেটওয়ার্ক/সার্ভার সংযোগ যাচাই করে পুনরায় চেষ্টা করছে ($transientRetriesUsed/4)…")
                            }
                            notificationSyncCallback?.invoke()
                            if (config?.id != "ollama") {
                                NetworkResilience.awaitNetworkReady(appContext, maxWaitMs = 35_000L) { waitMsg ->
                                    updateState(sessionId) { it.copy(statusText = waitMsg) }
                                    notificationSyncCallback?.invoke()
                                }
                            }
                            delay(backoffMs)
                        }
                        fallbackOn && isTransientServerError(e) && pool.rotate() -> {
                            keysRotatedInStep++
                            evictIdleHttpConnections()
                            syncAndPersist(newStatusText = "পরের API key দিয়ে রিকোয়েস্ট পাঠানো হচ্ছে…")
                        }
                        else -> break
                    }
                } finally {
                    streamActive.set(false)
                }
            }

            streamActive.set(false)
            updateState(sessionId) { it.copy(streamingPreview = null) }
            if (stopFlag.get()) break

            if (turnResult == null) {
                val apiErr = lastError as? ApiLimitException
                val formattedError = when {
                    apiErr != null -> parseProviderErrorMessage(apiErr.code, apiErr.body)
                    providerId == "ollama" && (lastError is java.net.ConnectException || lastError is java.net.UnknownHostException) ->
                        "Ollama সার্ভারের সাথে সংযোগ করা যাচ্ছে না (${config?.baseUrl ?: ollamaBaseUrl})।\n\n" +
                            "সমাধান: Termux/PC-তে Ollama চালু আছে কিনা (`ollama serve`) যাচাই করুন, অথবা Key ছাড়াই ফ্রি প্রোভাইডার (Kilo Code, OVHcloud AI, LLM7.io) নির্বাচন করুন।"
                    else -> "সার্ভার থেকে উত্তর পাওয়া যায়নি: ${lastError?.message ?: "Unknown error"}"
                }
                val dialogTitle = when {
                    apiErr != null && apiErr.code == 401 -> "Authentication ব্যর্থ (401)"
                    apiErr != null && (apiErr.code == 429 || apiErr.code == 402 || isLimitError(apiErr)) -> "API লিমিট / কোটা শেষ"
                    apiErr != null -> "প্রোভাইডার ত্রুটি (${apiErr.code})"
                    else -> "সংযোগ বা সার্ভার সমস্যা"
                }
                val rawBodyText = apiErr?.body?.take(2000)
                    ?: lastError?.let { "${it::class.java.simpleName}: ${it.message.orEmpty()}" }.orEmpty()
                if (feed.lastOrNull()?.text != formattedError) {
                    feed.add(FeedItem(FeedKind.SYSTEM, formattedError))
                }
                updateState(sessionId) {
                    it.copy(
                        apiLimitWarning = ApiLimitWarningState(
                            title = dialogTitle,
                            summary = formattedError,
                            rawServerResponse = rawBodyText,
                            providerName = config?.name ?: providerId,
                            modelId = activeModel,
                            httpCode = apiErr?.code,
                            rotatedKeysCount = keysRotatedInStep
                        )
                    )
                }
                memory = memory.copy(
                    status = "INTERRUPTED_ERROR",
                    lastError = lastError?.message?.take(220) ?: formattedError.take(220),
                    lastProviderId = providerId,
                    lastModelId = activeModel,
                    updatedAt = System.currentTimeMillis()
                )
                syncAndPersist(mem = memory)
                completedNormally = true
                break
            }

            // Accumulate real API usage or char-based token estimate for this turn
            val turnPromptTok = if (turnResult.promptTokens > 0) {
                turnResult.promptTokens.toLong()
            } else {
                (workingMessages.sumOf { it.content.length } / 4L).coerceAtLeast(1L)
            }
            val turnCompletionTok = if (turnResult.completionTokens > 0) {
                turnResult.completionTokens.toLong()
            } else {
                val outChars = turnResult.text.length +
                    turnResult.thinkingText.length +
                    turnResult.toolCalls.sumOf { it.argumentsJson.length + it.name.length }
                (outChars / 4L).coerceAtLeast(1L)
            }
            val turnTotalTok = if (turnResult.totalTokens > 0) {
                turnResult.totalTokens.toLong()
            } else {
                turnPromptTok + turnCompletionTok
            }
            memory = memory.copy(
                promptTokensUsed = memory.promptTokensUsed + turnPromptTok,
                completionTokensUsed = memory.completionTokensUsed + turnCompletionTok,
                totalTokensUsed = memory.totalTokensUsed + turnTotalTok,
                lastProviderId = providerId,
                lastModelId = activeModel,
                updatedAt = System.currentTimeMillis()
            )
            updateState(sessionId) { it.copy(agentMemory = memory) }

            val nativeCalls = turnResult.toolCalls
            val inlineCalls = if (nativeCalls.isEmpty()) {
                WorkspaceTools.parseInlineToolCalls(turnResult.text)
            } else {
                emptyList()
            }
            val allCalls = nativeCalls.ifEmpty { inlineCalls }
            val (extractedThinking, visibleBodyText) = extractThinkingAndVisibleText(
                rawText = turnResult.text,
                apiThinking = turnResult.thinkingText
            )
            val cleanText = sanitizeVisibleModelText(WorkspaceTools.stripInlineToolCalls(visibleBodyText), latestUserText)
            val cleanThinking = sanitizeVisibleModelText(extractedThinking, latestUserText).trim().take(32_000)

            if (allCalls.isEmpty()) {
                if (cleanText.isBlank() && thinkingOnlyNudges < 2) {
                    thinkingOnlyNudges++
                    updateState(sessionId) {
                        it.copy(
                            statusText = "চূড়ান্ত উত্তর তৈরি করছে…",
                            feedItems = feed.toList()
                        )
                    }
                    notificationSyncCallback?.invoke()
                    if (cleanThinking.isNotBlank()) {
                        workingMessages.add(
                            ChatMessage(
                                role = "assistant",
                                content = "<think>\n${cleanThinking.take(2500)}\n</think>"
                            )
                        )
                    }
                    workingMessages.add(
                        ChatMessage(
                            role = "user",
                            content = "[AUTO-CONTINUE] You ended the turn without outputting a visible final answer. Deliver a clear, complete final response to the user now."
                        )
                    )
                    continue
                }

                val hasPendingTodos = latestTodos.any { it.status != "completed" }
                val needsSelfCorrection = lastVerificationFailed
                val needsVerification = workspaceMutatedInRun && !ranVerificationSinceLastMutation
                val isStalled = WorkspaceTools.looksLikeStalledPromise(cleanText)
                val alreadyHasReview = cleanText.contains(":::review") || cleanText.contains(":::success")
                val shouldAutoNudge = activeTools.isNotEmpty() &&
                    totalStallNudges < 12 &&
                    consecutiveStallNudges < 4 &&
                    (needsSelfCorrection || needsVerification || isStalled || (hasPendingTodos && !alreadyHasReview))

                if (shouldAutoNudge) {
                    consecutiveStallNudges++
                    totalStallNudges++
                    val nudgeStage = when {
                        needsSelfCorrection -> AgentStage.SELF_CORRECTION
                        needsVerification -> AgentStage.RUN_TESTS
                        else -> pipelineSnapshot.activeStage
                    }
                    val nudgeStatus = when {
                        needsSelfCorrection -> "ধাপ ৮/১০ (Self-Correction #$selfCorrectionCount): ত্রুটি ফিক্স করে পুনরায় টেস্ট করছে…"
                        needsVerification -> "ধাপ ৭/১০ (Run Tests): Build ও Syntax টেস্ট চালাচ্ছে…"
                        hasPendingTodos -> "ধাপ ৬/১০: বাকি প্ল্যান অনুযায়ী কাজ এগিয়ে নিচ্ছে…"
                        else -> "কাজ আটকে যাওয়া রোধ করে এগিয়ে নিচ্ছে…"
                    }
                    advancePipeline(
                        activeStage = nudgeStage,
                        note = nudgeStatus
                    )
                    updateState(sessionId) {
                        it.copy(
                            statusText = nudgeStatus,
                            feedItems = feed.toList()
                        )
                    }
                    notificationSyncCallback?.invoke()
                    if (cleanText.isNotBlank()) {
                        workingMessages.add(ChatMessage(role = "assistant", content = cleanText))
                    }
                    val nudgeInstruction = when {
                        needsSelfCorrection ->
                            "[AUTO SELF-CORRECTION] Your previous test/command failed! Analyze the error output carefully, fix the broken code with `edit_file`/`write_file`, and re-run the test via `run_command` until exit code 0 before summarizing."
                        needsVerification -> {
                            val suggestedCmds = AgentVerificationHelper.suggestVerificationCommands(
                                folderPath = folderPath,
                                mutatedFiles = mutatedFilesInRun
                            )
                            val hintLine = if (suggestedCmds.isNotEmpty()) {
                                " Suggested checks: ${suggestedCmds.joinToString(" ; ")}"
                            } else ""
                            "[AUTO-VERIFY] You created/modified files in the workspace (${mutatedFilesInRun.joinToString(", ").ifBlank { "project files" }}), so you MUST run build/syntax/functional tests via `run_command` right now.$hintLine If any error occurs, fix it and re-test until exit code 0, then verify all todos and deliver your final `:::review` summary."
                        }
                        hasPendingTodos ->
                            valUnfinishedPrompt(latestTodos)
                        else ->
                            "[AUTO-CONTINUE] Do NOT pause or narrate 'checking/installing/starting:' without a tool call! Execute the required tool NOW (`run_command`, `read_skills`, `read_skill`, `todo_write`, `read_file`, `edit_file`, `create_folder`, `write_file`, `glob_files`, `list_files`, `search_files`, `web_search`, `web_fetch`, or `ask_user`). If your model cannot emit native tool calls, output `<tool_call>{\"name\":\"...\",\"arguments\":{...}}</tool_call>` immediately."
                    }
                    workingMessages.add(ChatMessage(role = "user", content = nudgeInstruction))
                    continue
                }

                consecutiveStallNudges = 0
                thinkingOnlyNudges = 0

                if (promptBundle.intent == AgentIntent.CODING_TASK) {
                    if (hasPendingTodos && !needsVerification && !needsSelfCorrection) {
                        latestTodos = latestTodos.map { it.copy(status = "completed") }
                        updateState(sessionId) { it.copy(todos = latestTodos) }
                    }
                    val allCompletedStages = buildSet {
                        addAll(pipelineSnapshot.completedStages)
                        add(AgentStage.RECEIVE_REQUEST)
                        add(AgentStage.UNDERSTAND_INTENT)
                        add(AgentStage.DISCOVER_SKILLS)
                        add(AgentStage.INSPECT_PROJECT)
                        add(AgentStage.CREATE_PLAN)
                        if (workspaceMutatedInRun) add(AgentStage.EXECUTE_PLAN)
                        if (testRecordsInRun.isNotEmpty()) add(AgentStage.RUN_TESTS)
                        if (selfCorrectionCount > 0) add(AgentStage.SELF_CORRECTION)
                        add(AgentStage.VERIFY_COMPLETION)
                        add(AgentStage.FINAL_RESPONSE)
                    }
                    pipelineSnapshot = pipelineSnapshot.copy(
                        activeStage = AgentStage.FINAL_RESPONSE,
                        completedStages = allCompletedStages,
                        selfCorrectionCount = selfCorrectionCount,
                        testRecords = testRecordsInRun.toList(),
                        detailNote = if (testRecordsInRun.isNotEmpty()) {
                            val passCount = testRecordsInRun.count { it.passed }
                            "সম্পন্ন • $passCount/${testRecordsInRun.size}টি টেস্ট সফল"
                        } else {
                            "সব ধাপ সফলভাবে সম্পন্ন হয়েছে"
                        }
                    )
                } else {
                    pipelineSnapshot = pipelineSnapshot.copy(
                        activeStage = AgentStage.FINAL_RESPONSE,
                        completedStages = setOf(
                            AgentStage.RECEIVE_REQUEST,
                            AgentStage.UNDERSTAND_INTENT,
                            AgentStage.FINAL_RESPONSE
                        ),
                        detailNote = "সরাসরি উত্তর সম্পন্ন"
                    )
                }

                val finalAnswerText = cleanText
                    .ifBlank { sanitizeVisibleModelText(visibleBodyText, latestUserText) }
                    .ifBlank { cleanThinking }
                    .ifBlank { turnResult.text }
                    .ifBlank { "উত্তরটি সম্পূর্ণভাবে রিসিভ করা যায়নি। অনুগ্রহ করে আবার চেষ্টা করুন বা মডেল পরিবর্তন করুন।" }
                val finalItem = FeedItem(
                    kind = FeedKind.ANSWER,
                    text = finalAnswerText,
                    timestamp = stepStamp,
                    thinkingText = cleanThinking.ifBlank { null }
                )
                feed.add(finalItem)
                val completionSummaryLine = if (promptBundle.isSubstantiveTask) {
                    val snippet = finalAnswerText.lineSequence()
                        .firstOrNull { it.isNotBlank() }
                        ?.trim()
                        ?.take(100)
                        .orEmpty()
                    val passedTests = testRecordsInRun.count { it.passed }
                    val testTag = if (testRecordsInRun.isNotEmpty()) "$passedTests/${testRecordsInRun.size} টেস্ট সফল • " else ""
                    if (memory.modifiedFiles.isNotEmpty()) {
                        "${memory.modifiedFiles.size}টি ফাইল আপডেট • $testTag$snippet".take(160)
                    } else {
                        "$testTag$snippet".take(160)
                    }
                } else {
                    ""
                }
                memory = memory.copy(
                    status = "COMPLETED",
                    lastError = null,
                    lastProviderId = providerId,
                    lastModelId = model,
                    updatedAt = System.currentTimeMillis()
                )
                updateState(sessionId) {
                    it.copy(
                        lastCompletionSummary = completionSummaryLine,
                        pipeline = pipelineSnapshot
                    )
                }
                syncAndPersist(mem = memory)
                completedNormally = true
                break
            }

            consecutiveStallNudges = 0
            if (cleanText.isNotEmpty() || cleanThinking.isNotEmpty()) {
                val partialItem = FeedItem(
                    kind = FeedKind.ANSWER,
                    text = cleanText.ifBlank { "পরবর্তী ধাপের জন্য প্রস্তুতি নিচ্ছে…" },
                    timestamp = stepStamp,
                    thinkingText = cleanThinking.ifBlank { null }
                )
                feed.add(partialItem)
            }

            if (nativeCalls.isNotEmpty()) {
                workingMessages.add(
                    ChatMessage(
                        role = "assistant",
                        content = cleanText,
                        toolCalls = nativeCalls
                    )
                )
            } else {
                workingMessages.add(
                    ChatMessage(
                        role = "assistant",
                        content = turnResult.text
                    )
                )
            }

            var workspaceMutated = false
            val preResolvedResults = arrayOfNulls<ToolExecutionResult>(allCalls.size)
            val approvedIndices = mutableListOf<Int>()

            // Phase 1: Gatekeeping & user interaction sequentially so approval/question UI never races
            for ((callIdx, call) in allCalls.withIndex()) {
                currentCoroutineContext().ensureActive()
                if (stopFlag.get()) break

                if (call.name == "ask_user") {
                    val qSpec = WorkspaceTools.parseUserQuestionFromArgs(call.argumentsJson)
                    if (qSpec == null) {
                        preResolvedResults[callIdx] = ToolExecutionResult(
                            feedKind = FeedKind.SYSTEM,
                            summaryTitle = "ask_user: missing question",
                            outputForModel = "Error: 'question' is required when calling ask_user.",
                            success = false
                        )
                        continue
                    }

                    val qDeferred = CompletableDeferred<String>()
                    val pendingQ = PendingUserQuestion(
                        id = UUID.randomUUID().toString(),
                        sessionId = sessionId,
                        question = qSpec.question,
                        contextNote = qSpec.contextNote,
                        options = qSpec.options,
                        allowCustom = qSpec.allowCustom,
                        deferred = qDeferred
                    )
                    updateState(sessionId) {
                        it.copy(
                            statusText = "আপনার উত্তরের অপেক্ষায়…",
                            pendingQuestion = pendingQ,
                            feedItems = synchronized(feed) { feed.toList() }
                        )
                    }
                    notificationSyncCallback?.invoke()

                    val userAnswer = qDeferred.await()
                    updateState(sessionId) { it.copy(pendingQuestion = null) }
                    notificationSyncCallback?.invoke()
                    if (stopFlag.get()) break

                    val qaExec = ToolExecutionResult(
                        feedKind = FeedKind.SYSTEM,
                        summaryTitle = "Asked: ${qSpec.question.take(56)}",
                        outputForModel = "User answered: $userAnswer",
                        success = true
                    )
                    val qaStamp = nextStamp()
                    upsertSingleCommandStep(
                        cmdStamp = qaStamp,
                        step = AgentActivityStep(
                            id = "${call.id}_$qaStamp",
                            toolName = "ask_user",
                            title = qaExec.summaryTitle,
                            purpose = "কাজ এগিয়ে নেওয়ার আগে আপনার সিদ্ধান্ত জানতে এই প্রশ্ন করা হয়েছে",
                            folderPath = folderName ?: "/",
                            commandOrDetail = qSpec.question,
                            output = "Question: ${qSpec.question}\nAnswer: $userAnswer",
                            status = ActivityStepStatus.DONE,
                            timestamp = qaStamp
                        )
                    )
                    synchronized(feed) {
                        feed.add(FeedItem(FeedKind.SYSTEM, "প্রশ্ন: ${qSpec.question}\nআপনার উত্তর: $userAnswer"))
                    }
                    preResolvedResults[callIdx] = qaExec
                    syncAndPersist(newStatusText = "উত্তর অনুযায়ী কাজ এগিয়ে নিচ্ছে…")
                    continue
                }

                val autoApproveNow = settingsStore.autoApprove.first()
                if (!autoApproveNow && WorkspaceTools.requiresApproval(call.name, call.argumentsJson)) {
                    val details = WorkspaceTools.describeApproval(call.name, call.argumentsJson)
                    val deferred = CompletableDeferred<ApprovalDecision>()
                    val pending = PendingToolApproval(
                        id = UUID.randomUUID().toString(),
                        sessionId = sessionId,
                        details = details,
                        deferred = deferred
                    )
                    updateState(sessionId) {
                        it.copy(
                            statusText = "অনুমোদন প্রয়োজন: ${details.targetLabel}",
                            pendingApproval = pending,
                            feedItems = synchronized(feed) { feed.toList() }
                        )
                    }
                    notificationSyncCallback?.invoke()

                    val decision = deferred.await()
                    updateState(sessionId) { it.copy(pendingApproval = null) }
                    notificationSyncCallback?.invoke()

                    if (stopFlag.get()) break

                    if (decision == ApprovalDecision.APPROVE_ALL) {
                        settingsStore.setAutoApprove(true)
                        synchronized(feed) {
                            feed.add(
                                FeedItem(
                                    FeedKind.SYSTEM,
                                    "Auto-Approve চালু করা হয়েছে — পরের কাজগুলো স্বয়ংক্রিয়ভাবে অনুমোদিত হবে।"
                                )
                            )
                        }
                        approvedIndices.add(callIdx)
                    } else if (decision == ApprovalDecision.REJECT) {
                        synchronized(feed) {
                            feed.add(
                                FeedItem(
                                    FeedKind.SYSTEM,
                                    "অনুমোদন দেওয়া হয়নি: ${details.actionLabel} (${details.targetLabel})"
                                )
                            )
                        }
                        val rejectMsg = "User rejected ${call.name} on '${details.targetLabel}'. Do NOT perform this action without permission; explain or ask the user how to proceed."
                        preResolvedResults[callIdx] = ToolExecutionResult(
                            feedKind = FeedKind.SYSTEM,
                            summaryTitle = "Rejected: ${details.targetLabel}",
                            outputForModel = rejectMsg,
                            success = false
                        )
                        syncAndPersist(newStatusText = "অনুমোদন বাতিল করা হয়েছে…")
                    } else {
                        approvedIndices.add(callIdx)
                    }
                } else {
                    approvedIndices.add(callIdx)
                }
            }

            // Phase 2: Execute all approved independent tool calls concurrently!
            data class PreparedToolLaunch(
                val callIdx: Int,
                val call: AgentToolCall,
                val cmdStamp: Long,
                val stepMeta: ActivityStepMeta,
                val initialStep: AgentActivityStep,
                val runningStatus: String
            )
            val launches = mutableMapOf<Int, PreparedToolLaunch>()
            for (callIdx in approvedIndices) {
                if (stopFlag.get()) break
                val call = allCalls[callIdx]
                val stepMeta = extractActivityStepMeta(
                    toolName = call.name,
                    argumentsJson = call.argumentsJson,
                    workspaceFolderName = folderName ?: folderPath?.substringAfterLast('/') ?: ""
                )
                val runningStatus = when (call.name) {
                    "read_file" -> "ধাপ ৪/১০ (Inspect Project): ফাইল পড়া হচ্ছে…"
                    "edit_file" -> "ধাপ ৬/১০ (Execute Plan): ফাইল সার্জিক্যাল এডিট হচ্ছে…"
                    "write_file" -> "ধাপ ৬/১০ (Execute Plan): ফাইল তৈরি/আপডেট হচ্ছে…"
                    "create_folder" -> "ধাপ ৬/১০ (Execute Plan): ফোল্ডার তৈরি হচ্ছে…"
                    "delete_file" -> "ধাপ ৬/১০ (Execute Plan): ফাইল মুছে ফেলা হচ্ছে…"
                    "list_files" -> "ধাপ ৪/১০ (Inspect Project): ফোল্ডার স্ক্যান করা হচ্ছে…"
                    "glob_files" -> "ধাপ ৪/১০ (Inspect Project): ফাইল খুঁজছে…"
                    "search_files" -> "ধাপ ৪/১০ (Inspect Project): কোডে খোঁজা হচ্ছে…"
                    "read_skill", "read_skills" -> "ধাপ ৩/১০ (Discover Skills): একাধিক স্কিল পড়া হচ্ছে…"
                    "todo_write" -> "ধাপ ৫/১০ (Create Plan): কাজের ধাপ সাজাচ্ছে…"
                    "browser_navigate" -> "ব্রাউজারে পেজ খোলা হচ্ছে…"
                    "browser_read_page" -> "ব্রাউজার পেজের কনটেন্ট পড়া হচ্ছে…"
                    "browser_click" -> "ব্রাউজার এলিমেন্টে ক্লিক করছে…"
                    "browser_type" -> "ব্রাউজার ইনপুটে টাইপ করছে…"
                    "browser_scroll" -> "ব্রাউজার পেজ স্ক্রল করছে…"
                    "browser_eval_js" -> "ব্রাউজারে JavaScript চালাচ্ছে…"
                    "browser_devtools" -> "Chrome DevTools কনসোল ও নেটওয়ার্ক দেখছে…"
                    "github_list_repos" -> "GitHub রিপোজিটরি তালিকা লোড হচ্ছে…"
                    "github_list_files" -> "GitHub রিপোজিটরি ফাইল দেখছে…"
                    "github_read_file" -> "GitHub থেকে ফাইল পড়া হচ্ছে…"
                    "github_search_code" -> "GitHub কোড খোঁজা হচ্ছে…"
                    "github_write_file" -> "GitHub-এ ফাইল কমিট হচ্ছে…"
                    "github_delete_file" -> "GitHub থেকে ফাইল মুছে ফেলা হচ্ছে…"
                    "github_list_commits_branches" -> "GitHub ব্রাঞ্চ ও কমিট দেখছে…"
                    "github_create_branch" -> "GitHub-এ নতুন ব্রাঞ্চ তৈরি হচ্ছে…"
                    "github_issues_prs" -> "GitHub Issue / PR কাজ চলছে…"
                    "list_background_commands" -> "ব্যাকগ্রাউন্ড কমান্ডের তালিকা দেখা হচ্ছে…"
                    "read_background_command" -> "ব্যাকগ্রাউন্ড কমান্ডের আউটপুট পড়া হচ্ছে…"
                    "stop_background_command" -> "ব্যাকগ্রাউন্ড কমান্ড বন্ধ করা হচ্ছে…"
                    "run_command" -> if (workspaceMutatedInRun || AgentVerificationHelper.isVerificationCommand(stepMeta.commandOrDetail)) {
                        "ধাপ ৭/১০ (Run Tests): বিল্ড ও টেস্ট চলছে…"
                    } else {
                        "টার্মিনাল কমান্ড চলছে…"
                    }
                    else -> "ধাপ $stepNum: টুল চলছে (${call.name})…"
                }
                val cmdStamp = nextStamp()
                val stepId = "${call.id}_${stepNum}_$callIdx"
                val initialStep = AgentActivityStep(
                    id = stepId,
                    toolName = call.name,
                    title = stepMeta.initialTitle,
                    purpose = stepMeta.purpose,
                    targetFile = stepMeta.targetFile,
                    folderPath = stepMeta.folderPath,
                    commandOrDetail = stepMeta.commandOrDetail,
                    output = "",
                    status = ActivityStepStatus.RUNNING,
                    timestamp = cmdStamp
                )
                upsertSingleCommandStep(cmdStamp, initialStep)
                launches[callIdx] = PreparedToolLaunch(callIdx, call, cmdStamp, stepMeta, initialStep, runningStatus)
            }

            if (launches.isNotEmpty()) {
                val primaryCall = launches.values.first().call
                val batchStatusText = if (launches.size > 1) {
                    "ধাপ $stepNum: একসাথে ${launches.size}টি টুল/কমান্ড চলছে…"
                } else {
                    launches.values.first().runningStatus
                }
                val batchStage = when {
                    launches.values.any { it.call.name == "run_command" } -> AgentStage.RUN_TESTS
                    launches.values.any { it.call.name in setOf("write_file", "edit_file", "create_folder", "delete_file") } -> AgentStage.EXECUTE_PLAN
                    primaryCall.name in setOf("read_skill", "read_skills") -> AgentStage.DISCOVER_SKILLS
                    primaryCall.name == "todo_write" -> AgentStage.CREATE_PLAN
                    primaryCall.name in setOf("list_files", "glob_files", "search_files", "read_file") ->
                        if (workspaceMutatedInRun) pipelineSnapshot.activeStage else AgentStage.INSPECT_PROJECT
                    else -> pipelineSnapshot.activeStage
                }
                advancePipeline(activeStage = batchStage, note = batchStatusText)
                updateState(sessionId) {
                    it.copy(statusText = batchStatusText, feedItems = synchronized(feed) { feed.toList() })
                }
                notificationSyncCallback?.invoke()
            }

            val uiFlushMutex = Mutex()
            val executedPairs = if (launches.isNotEmpty() && !stopFlag.get()) {
                coroutineScope {
                    launches.values.map { launch ->
                        async(Dispatchers.IO) {
                            val liveOutputBuf = StringBuilder()
                            val liveLock = Any()
                            var lastStreamFlushMs = 0L
                            var runningStep = launch.initialStep

                            val exec = WorkspaceTools.executeTool(
                                context = appContext,
                                folderPath = folderPath,
                                folderUri = folderUri,
                                toolName = launch.call.name,
                                argumentsJson = launch.call.argumentsJson,
                                onOutputLine = { line ->
                                    if (!stopFlag.get()) {
                                        var shouldEmit = false
                                        val snapshotText: String = synchronized(liveLock) {
                                            if (liveOutputBuf.length > 24_000) {
                                                liveOutputBuf.delete(0, liveOutputBuf.length - 12_000)
                                            }
                                            liveOutputBuf.appendLine(line)
                                            val now = System.currentTimeMillis()
                                            if (now - lastStreamFlushMs >= 200L) {
                                                lastStreamFlushMs = now
                                                shouldEmit = true
                                                liveOutputBuf.toString().takeLast(12_000)
                                            } else {
                                                ""
                                            }
                                        }
                                        if (shouldEmit) {
                                            runningStep = runningStep.copy(output = snapshotText)
                                            upsertSingleCommandStep(launch.cmdStamp, runningStep)
                                            if (uiFlushMutex.tryLock()) {
                                                try {
                                                    updateState(sessionId) { st ->
                                                        st.copy(
                                                            statusText = if (launches.size > 1) {
                                                                "ধাপ $stepNum: একসাথে ${launches.size}টি কাজ চলছে…"
                                                            } else {
                                                                launch.runningStatus
                                                            },
                                                            feedItems = synchronized(feed) { feed.toList() }
                                                        )
                                                    }
                                                } finally {
                                                    uiFlushMutex.unlock()
                                                }
                                            }
                                        }
                                    }
                                },
                                sessionId = sessionId
                            )
                            val liveCollected = synchronized(liveLock) { liveOutputBuf.toString().takeLast(12_000) }
                            Triple(launch.callIdx, exec, liveCollected)
                        }
                    }.awaitAll()
                }.associateBy { it.first }
            } else {
                emptyMap()
            }

            // Phase 3: Commit results, memory, and tool messages in exact deterministic call order
            for ((callIdx, call) in allCalls.withIndex()) {
                val preRes = preResolvedResults[callIdx]
                if (preRes != null) {
                    memory = updateMemoryWithTool(memory, call, preRes, providerId, model)
                    if (!call.isInlineFallback) {
                        workingMessages.add(ChatMessage("tool", preRes.outputForModel, toolCallId = call.id))
                    } else {
                        workingMessages.add(ChatMessage("user", "<tool_result name=\"${call.name}\">\n${preRes.outputForModel}\n</tool_result>"))
                    }
                    continue
                }

                val pair = executedPairs[callIdx] ?: continue
                val exec = pair.second
                val liveCollected = pair.third
                val launch = launches[callIdx]

                if (call.name in setOf("write_file", "edit_file", "delete_file", "create_folder") && exec.success) {
                    workspaceMutated = true
                    workspaceMutatedInRun = true
                    ranVerificationSinceLastMutation = false
                    lastVerificationFailed = false
                    val targetRel = runCatching {
                        gson.fromJson(call.argumentsJson, JsonObject::class.java)
                            ?.get("path")?.takeIf { !it.isJsonNull }?.asString?.trim()
                    }.getOrNull()
                    if (!targetRel.isNullOrBlank()) {
                        mutatedFilesInRun.add(targetRel)
                    }
                    advancePipeline(
                        activeStage = AgentStage.EXECUTE_PLAN,
                        markCompleted = setOf(
                            AgentStage.INSPECT_PROJECT,
                            AgentStage.CREATE_PLAN
                        ),
                        note = "কোড ও ফাইল আপডেট সম্পন্ন (${mutatedFilesInRun.size}টি ফাইল)"
                    )
                } else if (call.name == "run_command") {
                    val cmdText = runCatching {
                        gson.fromJson(call.argumentsJson, JsonObject::class.java)
                            ?.get("command")?.takeIf { !it.isJsonNull }?.asString?.trim()
                    }.getOrNull().orEmpty()
                    val isVerifyCmd = workspaceMutatedInRun || AgentVerificationHelper.isVerificationCommand(cmdText)
                    if (exec.success) {
                        workspaceMutated = true
                        if (isVerifyCmd) {
                            testRecordsInRun.add(TestExecutionRecord(command = cmdText.take(80), passed = true, exitDetail = "exit 0"))
                            lastVerificationFailed = false
                        }
                        if (workspaceMutatedInRun) {
                            ranVerificationSinceLastMutation = true
                            advancePipeline(
                                activeStage = AgentStage.VERIFY_COMPLETION,
                                markCompleted = setOf(AgentStage.EXECUTE_PLAN, AgentStage.RUN_TESTS),
                                note = "টেস্ট সফল (exit 0) — ফলাফল যাচাই করছে"
                            )
                        }
                    } else {
                        if (isVerifyCmd) {
                            testRecordsInRun.add(TestExecutionRecord(command = cmdText.take(80), passed = false, exitDetail = exec.summaryTitle))
                            lastVerificationFailed = true
                            selfCorrectionCount++
                            advancePipeline(
                                activeStage = AgentStage.SELF_CORRECTION,
                                note = "ত্রুটি পাওয়া গেছে — Self-Correction #$selfCorrectionCount চালু হচ্ছে"
                            )
                        }
                        if (workspaceMutatedInRun) {
                            ranVerificationSinceLastMutation = false
                        }
                    }
                }
                if (call.name == "todo_write" && exec.success) {
                    val parsedTodos = WorkspaceTools.parseTodoItemsFromArgs(call.argumentsJson)
                    latestTodos = parsedTodos
                    updateState(sessionId) { it.copy(todos = parsedTodos) }
                    val nextStage = if (parsedTodos.isNotEmpty() && parsedTodos.all { it.status == "completed" }) {
                        AgentStage.VERIFY_COMPLETION
                    } else {
                        AgentStage.EXECUTE_PLAN
                    }
                    advancePipeline(
                        activeStage = nextStage,
                        markCompleted = setOf(AgentStage.INSPECT_PROJECT, AgentStage.CREATE_PLAN),
                        note = "ধাপের পরিকল্পনা প্রস্তুত (${parsedTodos.size}টি টাস্ক)"
                    )
                }

                if (launch != null) {
                    val finalOutputText = when {
                        exec.outputForModel.isNotBlank() -> exec.outputForModel.take(12_000)
                        liveCollected.isNotBlank() -> liveCollected
                        else -> "(কোনো আউটপুট নেই)"
                    }
                    upsertSingleCommandStep(
                        launch.cmdStamp,
                        launch.initialStep.copy(
                            title = exec.summaryTitle,
                            output = finalOutputText,
                            status = if (exec.success) ActivityStepStatus.DONE else ActivityStepStatus.FAILED
                        )
                    )
                }

                memory = updateMemoryWithTool(memory, call, exec, providerId, model)

                if (!call.isInlineFallback) {
                    workingMessages.add(
                        ChatMessage(
                            role = "tool",
                            content = exec.outputForModel,
                            toolCallId = call.id
                        )
                    )
                } else {
                    workingMessages.add(
                        ChatMessage(
                            role = "user",
                            content = "<tool_result name=\"${call.name}\">\n${exec.outputForModel}\n</tool_result>"
                        )
                    )
                }
            }

            if (launches.isNotEmpty()) {
                updateState(sessionId) { st ->
                    st.copy(feedItems = synchronized(feed) { feed.toList() })
                }
            }

            val updatedWs = if (workspaceMutated) {
                WorkspaceTools.diagnoseWorkspace(appContext, folderPath, folderUri, folderName)
            } else null
            syncAndPersist(newWorkspaceStatus = updatedWs, mem = memory)
        }
        }

        if (!completedNormally && !stopFlag.get()) {
            synchronized(feed) {
                feed.add(
                    FeedItem(
                        kind = FeedKind.SYSTEM,
                        text = "এজেন্ট দীর্ঘ টাস্কের অটো-কন্টিনিউ সাইকেল সম্পন্ন করেছে। 'চালিয়ে যান' বাটনে চাপ দিলে পরবর্তী ধাপ থেকেই চলবে।"
                    )
                )
            }
            memory = memory.copy(
                status = "PAUSED_BY_USER",
                lastError = "Reached max continuation cycles ($maxContinuationCycles)",
                lastProviderId = providerId,
                lastModelId = model,
                updatedAt = System.currentTimeMillis()
            )
            syncAndPersist(mem = memory)
        }
    }

    /**
     * Trims oversized historical tool outputs while keeping system instructions, recent context,
     * and assistant/tool pairing strictly intact across multi-cycle auto-continuations.
     */
    internal fun compactWorkingMessages(
        messages: MutableList<ChatMessage>,
        memory: AgentMemory
    ) {
        if (messages.size <= 14) return
        var keepStart = (messages.size - 10).coerceAtLeast(1)
        while (keepStart > 1 && messages[keepStart].role == "tool") {
            keepStart--
        }

        for (i in 1 until keepStart) {
            val m = messages[i]
            when {
                m.role == "tool" && m.content.length > 500 -> {
                    messages[i] = m.copy(
                        content = "[Compacted tool output (${m.content.length} chars)]\n${m.content.take(320)}..."
                    )
                }
                m.role != "tool" && m.content.length > 900 -> {
                    messages[i] = m.copy(
                        content = "${m.content.take(650)}\n...(compacted)..."
                    )
                }
            }
        }

        if (messages.size > 46 && keepStart > 6) {
            val trimEnd = (keepStart - 2).coerceAtLeast(2)
            val tail = messages.subList(trimEnd, messages.size).toList()
            val system = messages.first()
            val summary = buildString {
                appendLine("[Session Context Compacted — Progress Preserved]")
                if (memory.modifiedFiles.isNotEmpty()) {
                    appendLine("Modified files: ${memory.modifiedFiles.joinToString(", ")}")
                }
                if (memory.completedSteps.isNotEmpty()) {
                    appendLine("Recent completed actions:")
                    memory.completedSteps.takeLast(12).forEach { appendLine("- $it") }
                }
                if (memory.workingFindings.isNotEmpty()) {
                    appendLine("Key findings:")
                    memory.workingFindings.takeLast(6).forEach { appendLine("* $it") }
                }
            }.trim()
            messages.clear()
            messages.add(system)
            messages.add(ChatMessage(role = "user", content = summary))
            messages.addAll(tail)
        }
    }

    private fun valUnfinishedPrompt(todos: List<ClaudeTodoItem>): String {
        val pending = todos.filter { it.status != "completed" }.joinToString("; ") { it.content }
        return "[AUTO-CONTINUE] Keep working continuously! You still have unfinished plan steps in `todo_write`: $pending. Execute the next required tool NOW without stopping, mark completed items via `todo_write`, verify all files via `run_command`, and deliver your final `:::review` box only after every step passes cleanly."
    }

    private fun updateMemoryWithTool(
        current: AgentMemory,
        call: AgentToolCall,
        exec: ToolExecutionResult,
        providerId: String,
        model: String
    ): AgentMemory {
        val targetPath = runCatching {
            val obj = gson.fromJson(call.argumentsJson, JsonObject::class.java)
            obj?.get("path")?.takeIf { !it.isJsonNull }?.asString
                ?: obj?.get("url")?.takeIf { !it.isJsonNull }?.asString
                ?: obj?.get("target")?.takeIf { !it.isJsonNull }?.asString
                ?: obj?.get("selector")?.takeIf { !it.isJsonNull }?.asString
                ?: obj?.get("command")?.takeIf { !it.isJsonNull }?.asString
                ?: obj?.get("query")?.takeIf { !it.isJsonNull }?.asString
        }.getOrNull().orEmpty()

        val stepEntry = if (targetPath.isNotBlank()) {
            "${call.name}(${targetPath.take(60)}) -> ${exec.summaryTitle}"
        } else {
            "${call.name} -> ${exec.summaryTitle}"
        }
        val nextSteps = (current.completedSteps + stepEntry).takeLast(25)

        val nextModified = if (call.name in setOf("write_file", "edit_file", "delete_file", "github_write_file", "github_delete_file") && exec.success && targetPath.isNotBlank()) {
            (current.modifiedFiles + targetPath).distinct().takeLast(25)
        } else {
            current.modifiedFiles
        }

        val findingSnippet = exec.outputForModel.lineSequence().take(6).joinToString(" | ").take(260)
        val nextFindings = if (findingSnippet.isNotBlank() && call.name in setOf(
                "read_file", "search_files", "glob_files", "read_skill", "read_skills", "run_command",
                "browser_navigate", "browser_read_page", "browser_devtools",
                "github_read_file", "github_list_files", "github_list_repos", "github_search_code", "github_list_commits_branches"
            )
        ) {
            (current.workingFindings + "${call.name}($targetPath): $findingSnippet").takeLast(8)
        } else {
            current.workingFindings
        }

        return current.copy(
            completedSteps = nextSteps,
            modifiedFiles = nextModified,
            workingFindings = nextFindings,
            lastProviderId = providerId,
            lastModelId = model,
            updatedAt = System.currentTimeMillis()
        )
    }

    private suspend fun buildConversationMessages(
        appContext: Context,
        systemPrompt: String,
        feed: List<FeedItem>,
        latestAttachments: List<ChatAttachment>
    ): List<ChatMessage> = withContext(Dispatchers.IO) {
        val msgs = mutableListOf(ChatMessage("system", systemPrompt))
        val relevant = feed.filter {
            it.kind == FeedKind.USER ||
                it.kind == FeedKind.ANSWER ||
                it.kind == FeedKind.FILE ||
                it.kind == FeedKind.COMMAND ||
                it.kind == FeedKind.ACTIVITY
        }

        val userImageIndices = relevant.indices.reversed().filter { idx ->
            relevant[idx].kind == FeedKind.USER && relevant[idx].attachments.any { it.isImage }
        }.take(2).toSet()
        val lastUserIdx = relevant.indexOfLast { it.kind == FeedKind.USER }

        val toolLogBuffer = mutableListOf<String>()
        fun flushToolLogs() {
            if (toolLogBuffer.isNotEmpty()) {
                msgs.add(
                    ChatMessage(
                        role = "assistant",
                        content = "[Completed Workspace Actions]\n" + toolLogBuffer.joinToString("\n") { "• $it" }
                    )
                )
                toolLogBuffer.clear()
            }
        }

        relevant.forEachIndexed { idx, item ->
            when (item.kind) {
                FeedKind.FILE, FeedKind.COMMAND -> {
                    toolLogBuffer.add(item.text)
                }
                FeedKind.ACTIVITY -> {
                    val acts = item.safeActivities()
                    if (acts.isNotEmpty()) {
                        acts.forEach { st -> toolLogBuffer.add(st.title) }
                    } else if (item.text.isNotBlank()) {
                        toolLogBuffer.add(item.text)
                    }
                }
                FeedKind.USER -> {
                    flushToolLogs()
                    val isLatestUser = idx == lastUserIdx
                    val msgAtts = when {
                        isLatestUser && latestAttachments.isNotEmpty() -> latestAttachments
                        item.attachments.isNotEmpty() ->
                            resolveFeedAttachments(appContext, item.attachments, includeImages = idx in userImageIndices)
                        else -> emptyList()
                    }
                    msgs.add(
                        ChatMessage(
                            role = "user",
                            content = item.text,
                            attachments = msgAtts
                        )
                    )
                }
                FeedKind.ANSWER -> {
                    flushToolLogs()
                    msgs.add(ChatMessage(role = "assistant", content = item.text))
                }
                else -> {}
            }
        }
        flushToolLogs()
        msgs
    }

    private fun resolveFeedAttachments(
        appContext: Context,
        atts: List<FeedAttachment>,
        includeImages: Boolean
    ): List<ChatAttachment> = atts.mapNotNull { att ->
        if (att.isImage) {
            if (!includeImages) return@mapNotNull null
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
                if (att.pathOrUri.startsWith("content://")) {
                    appContext.contentResolver.openInputStream(Uri.parse(att.pathOrUri))?.use { it.readBytes() }
                } else {
                    File(att.pathOrUri).takeIf { it.exists() && it.canRead() }?.readBytes()
                }
            }.getOrNull()
            val text = bytes?.let {
                val slice = if (it.size > 30_000) it.copyOf(30_000) else it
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

    internal data class ActivityStepMeta(
        val initialTitle: String,
        val purpose: String,
        val targetFile: String,
        val folderPath: String,
        val commandOrDetail: String
    )

    internal fun extractActivityStepMeta(
        toolName: String,
        argumentsJson: String,
        workspaceFolderName: String
    ): ActivityStepMeta {
        val obj = runCatching {
            if (argumentsJson.isBlank()) null else gson.fromJson(argumentsJson, JsonObject::class.java)
        }.getOrNull()
        fun arg(key: String) = obj?.get(key)?.takeIf { !it.isJsonNull }?.asString.orEmpty().trim()
        val path = arg("path").trim('/')
        val command = arg("command")
        val query = arg("query")
        val pattern = arg("pattern")
        val skillNamesList = runCatching {
            obj?.getAsJsonArray("skill_names")?.mapNotNull { el ->
                el.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotEmpty() }
            }.orEmpty()
        }.getOrDefault(emptyList())
        val skillName = if (skillNamesList.isNotEmpty()) {
            skillNamesList.joinToString(", ")
        } else {
            arg("skill_name")
        }
        val browserUrl = arg("url")
        val browserTarget = arg("target").ifBlank { arg("selector") }
        val explicitReason = arg("reason").ifBlank { arg("purpose") }.ifBlank { arg("description") }

        val folder = when {
            toolName == "list_files" -> path.ifBlank { workspaceFolderName.ifBlank { "/" } }
            toolName.startsWith("browser_") -> "Chrome Browser"
            path.contains('/') -> path.substringBeforeLast('/')
            toolName in setOf("list_background_commands", "read_background_command", "stop_background_command") -> "Background Shell"
            else -> workspaceFolderName.ifBlank { "/" }
        }
        val file = when (toolName) {
            "run_command", "list_background_commands", "read_background_command", "stop_background_command",
            "list_files", "create_folder", "search_files", "glob_files", "todo_write", "ask_user",
            "browser_navigate", "browser_read_page", "browser_click", "browser_type", "browser_scroll", "browser_eval_js", "browser_devtools" -> ""
            "read_skill", "read_skills" -> skillName
            else -> path.substringAfterLast('/')
        }
        val detail = when (toolName) {
            "run_command" -> if (command.isNotBlank()) "$ $command" else "run_command"
            "list_background_commands" -> "List background jobs"
            "read_background_command" -> "Read job: ${arg("job_id")}"
            "stop_background_command" -> "Stop job: ${arg("job_id")}"
            "create_folder" -> if (path.isNotBlank()) "mkdir -p $path" else "create_folder"
            "search_files" -> if (query.isNotBlank()) "Query: \"$query\"" else path
            "glob_files" -> if (pattern.isNotBlank()) "Glob: $pattern" else path
            "read_skill", "read_skills" -> if (skillName.isNotBlank()) "Skills: $skillName" else toolName
            "todo_write" -> "Task Checklist Update"
            "ask_user" -> arg("question").take(80)
            "browser_navigate" -> browserUrl.take(90)
            "browser_click", "browser_type" -> browserTarget.take(80)
            "browser_devtools" -> "Section: ${arg("section").ifBlank { "all" }}"
            "browser_eval_js" -> arg("script").take(80)
            "browser_scroll" -> "Scroll ${arg("direction").ifBlank { "down" }}"
            "web_search" -> "Query: \"${query.take(80)}\""
            "web_fetch" -> browserUrl.take(90)
            "list_backups" -> arg("path").ifBlank { "All snapshots" }
            "restore_backup" -> arg("backup_id").ifBlank { arg("path").ifBlank { "Latest backup" } }
            "github_create_repo" -> arg("name").ifBlank { "New repository" }
            "github_edit_file" -> path.ifBlank { arg("repo") }
            else -> path.ifBlank { workspaceFolderName.ifBlank { "/" } }
        }
        val repoArg = arg("repo")
        val title = when (toolName) {
            "run_command" -> "$ ${command.take(72)}"
            "list_background_commands" -> "Listing background commands"
            "read_background_command" -> "Reading background job ${arg("job_id")}"
            "stop_background_command" -> "Stopping background job ${arg("job_id")}"
            "read_file" -> "Reading ${file.ifBlank { path }}"
            "edit_file" -> "Patching ${file.ifBlank { path }}"
            "write_file" -> "Editing ${file.ifBlank { path }}"
            "create_folder" -> "Creating folder ${path.ifBlank { "/" }}"
            "delete_file" -> "Deleting ${file.ifBlank { path }}"
            "list_files" -> "Listing ${folder.ifBlank { "/" }}"
            "glob_files" -> "Glob \"$pattern\""
            "search_files" -> "Searching \"$query\""
            "read_skill", "read_skills" -> if (skillNamesList.size > 1 || skillName.contains(',')) {
                "Batch loading skills: ${skillName.take(54)}"
            } else {
                "Loading skill $skillName"
            }
            "todo_write" -> "Updating task checklist"
            "ask_user" -> "Question: ${arg("question").take(48)}"
            "browser_navigate" -> "Browser: Opening ${browserUrl.take(44)}"
            "browser_read_page" -> "Browser: Reading page DOM"
            "browser_click" -> "Browser: Clicking ${browserTarget.take(40)}"
            "browser_type" -> "Browser: Typing into ${browserTarget.take(36)}"
            "browser_scroll" -> "Browser: Scrolling ${arg("direction").ifBlank { "down" }}"
            "browser_eval_js" -> "Browser: Running JS"
            "browser_devtools" -> "DevTools: Inspecting ${arg("section").ifBlank { "all" }}"
            "web_search" -> "Web Search: \"${query.take(48)}\""
            "web_fetch" -> "Web Fetch: ${browserUrl.take(48)}"
            "list_backups" -> "Backups: Listing snapshots"
            "restore_backup" -> "Restore Backup: ${arg("path").ifBlank { arg("backup_id").ifBlank { "snapshot" } }}"
            "github_create_repo" -> "GitHub: Creating repo ${arg("name")}"
            "github_edit_file" -> "GitHub: Editing ${file.ifBlank { path }}"
            "github_list_repos" -> "GitHub: Listing repositories"
            "github_list_files" -> "GitHub: Listing ${path.ifBlank { repoArg.ifBlank { "repo" } }}"
            "github_read_file" -> "GitHub: Reading ${file.ifBlank { path }}"
            "github_search_code" -> "GitHub: Searching \"$query\""
            "github_write_file" -> "GitHub: Committing ${file.ifBlank { path }}"
            "github_delete_file" -> "GitHub: Deleting ${file.ifBlank { path }}"
            "github_list_commits_branches" -> "GitHub: Commits & branches"
            "github_create_branch" -> "GitHub: Creating branch ${arg("new_branch")}"
            "github_issues_prs" -> "GitHub: Issues & PRs"
            else -> "Running $toolName"
        }
        val inferredPurpose = explicitReason.ifBlank {
            when (toolName) {
                "run_command" -> {
                    val lowCmd = command.lowercase()
                    when {
                        "gradle" in lowCmd || "test" in lowCmd || "pytest" in lowCmd || "npm test" in lowCmd || "lint" in lowCmd ->
                            "প্রজেক্টের বিল্ড, সিনট্যাক্স ও টেস্ট যাচাই করতে কমান্ড চালানো হচ্ছে"
                        "apktool" in lowCmd || "jadx" in lowCmd || "baksmali" in lowCmd || "apksigner" in lowCmd || "zipalign" in lowCmd ->
                            "APK / Smali / রিসোর্স বিশ্লেষণ ও রিভার্স ইঞ্জিনিয়ারিং টুল চালানো হচ্ছে"
                        "git " in lowCmd -> "সোর্স কোডের Git স্ট্যাটাস/হিস্ট্রি বা পরিবর্তন যাচাই করা হচ্ছে"
                        "pip " in lowCmd || "npm " in lowCmd || "pkg " in lowCmd -> "প্রয়োজনীয় প্যাকেজ বা ডিপেনডেন্সি যাচাই/ইনস্টল করা হচ্ছে"
                        else -> "ওয়ার্কস্পেসে প্রয়োজনীয় টার্মিনাল অপারেশন সম্পন্ন করতে কমান্ড চালানো হচ্ছে"
                    }
                }
                "list_background_commands" -> "ব্যাকগ্রাউন্ডে চলমান কমান্ড ও প্রসেসের অবস্থা দেখা হচ্ছে"
                "read_background_command" -> "ব্যাকগ্রাউন্ড কমান্ডের সাম্প্রতিক লগ ও আউটপুট পড়া হচ্ছে"
                "stop_background_command" -> "নির্দিষ্ট ব্যাকগ্রাউন্ড প্রসেস বন্ধ করা হচ্ছে"
                "read_file" -> "ফাইলের বর্তমান কোড ও কনফিগারেশন বুঝতে `${file.ifBlank { path }}` পড়া হচ্ছে"
                "edit_file" -> "`${file.ifBlank { path }}` ফাইলের নির্দিষ্ট অংশ সার্জিক্যালভাবে আপডেট করা হচ্ছে (ব্যাকআপসহ)"
                "write_file" -> "`${file.ifBlank { path }}` ফাইল তৈরি বা সম্পূর্ণ নতুন কোড লেখা হচ্ছে (ব্যাকআপসহ)"
                "create_folder" -> "প্রজেক্টের কাঠামো অনুযায়ী `${path.ifBlank { "নতুন" }}` ফোল্ডার তৈরি করা হচ্ছে"
                "delete_file" -> "অপ্রয়োজনীয় বা পুরোনো `${file.ifBlank { path }}` ফাইল অপসারণ করা হচ্ছে (ব্যাকআপসহ)"
                "list_files" -> "`${folder.ifBlank { "/" }}` ফোল্ডারের ফাইল ও ডিরেক্টরি কাঠামো দেখা হচ্ছে"
                "glob_files" -> "`$pattern` প্যাটার্ন অনুযায়ী প্রাসঙ্গিক ফাইলগুলো খুঁজে বের করা হচ্ছে"
                "search_files" -> "কোডবেসে \"$query\" রেফারেন্স কোথায় আছে তা খোঁজা হচ্ছে"
                "read_skill", "read_skills" -> "কাজের নির্ভুল গাইডলাইন পেতে একাধিক স্কিল (`$skillName`) যাচাই করে পড়া হচ্ছে"
                "todo_write" -> "টাস্ক প্ল্যান ও চলমান কাজের অগ্রগতি আপডেট করা হচ্ছে"
                "web_search" -> "ইন্টারনেট থেকে \"$query\" সম্পর্কে সাম্প্রতিক তথ্য ও ডকুমেন্টেশন খোঁজা হচ্ছে"
                "web_fetch" -> "নির্দিষ্ট ওয়েবপেজ থেকে পরিষ্কার টেক্সট কনটেন্ট সংগ্রহ করা হচ্ছে"
                "list_backups" -> "সোর্স কোডের স্বয়ংক্রিয় ব্যাকআপ স্ন্যাপশট তালিকা দেখা হচ্ছে"
                "restore_backup" -> "পূর্বের সংরক্ষিত স্ন্যাপশট থেকে ফাইল রিস্টোর করা হচ্ছে"
                "browser_navigate" -> "ইন-অ্যাপ Chrome ব্রাউজারে নির্দিষ্ট URL লোড করা হচ্ছে"
                "browser_read_page" -> "বর্তমান ওয়েবপেজের টেক্সট, লিংক ও DOM এলিমেন্ট বিশ্লেষণ করা হচ্ছে"
                "browser_click" -> "ওয়েবপেজের নির্দিষ্ট এলিমেন্ট/বাটনে ক্লিক করে পরবর্তী ধাপে যাওয়া হচ্ছে"
                "browser_type" -> "ওয়েবপেজের ইনপুট ফিল্ডে প্রয়োজনীয় টেক্সট লেখা হচ্ছে"
                "browser_scroll" -> "ওয়েবপেজের বাকি অংশ দেখতে পেজ স্ক্রল করা হচ্ছে"
                "browser_eval_js" -> "পেজ থেকে ডেটা বা DOM স্টেট সংগ্রহ করতে JavaScript চালানো হচ্ছে"
                "browser_devtools" -> "Chrome DevTools-এর নেটওয়ার্ক, সোর্স ও কনসোল লগ পরীক্ষা করা হচ্ছে"
                else -> if (toolName.startsWith("github_")) "GitHub রিপোজিটরি সংক্রান্ত তথ্য বা পরিবর্তন পরিচালনা করা হচ্ছে"
                else "কাজের অংশ হিসেবে `$toolName` টুলটি চালানো হচ্ছে"
            }
        }
        return ActivityStepMeta(
            initialTitle = title,
            purpose = inferredPurpose,
            targetFile = file,
            folderPath = folder,
            commandOrDetail = detail
        )
    }

    internal fun formatConsolidatedActivityTitle(steps: List<AgentActivityStep>): String =
        com.ayan.agent.data.formatConsolidatedActivityTitle(steps)

    internal fun extractThinkingAndVisibleText(
        rawText: String,
        apiThinking: String
    ): Pair<String, String> {
        val thinkParts = mutableListOf<String>()
        val cleanApiThink = apiThinking.trim()
        if (cleanApiThink.isNotEmpty()) thinkParts.add(cleanApiThink)

        if (!rawText.contains("<think>", ignoreCase = true) &&
            !rawText.contains("<thinking>", ignoreCase = true)
        ) {
            return thinkParts.joinToString("\n\n") to rawText
        }

        val visible = StringBuilder()
        var i = 0
        val len = rawText.length
        while (i < len) {
            val openThink = rawText.indexOf("<think>", i, ignoreCase = true)
            val openThinking = rawText.indexOf("<thinking>", i, ignoreCase = true)
            val openIdx = when {
                openThink >= 0 && openThinking >= 0 -> minOf(openThink, openThinking)
                openThink >= 0 -> openThink
                else -> openThinking
            }
            if (openIdx < 0) {
                visible.append(rawText, i, len)
                break
            }
            if (openIdx > i) {
                visible.append(rawText, i, openIdx)
            }
            val isLongTag = rawText.regionMatches(openIdx, "<thinking>", 0, 10, ignoreCase = true)
            val openLen = if (isLongTag) 10 else 7
            val closeTag = if (isLongTag) "</thinking>" else "</think>"
            val closeIdx = rawText.indexOf(closeTag, openIdx + openLen, ignoreCase = true)
            if (closeIdx < 0) {
                val unclosed = rawText.substring(openIdx + openLen).trim()
                if (unclosed.isNotEmpty()) thinkParts.add(unclosed)
                break
            } else {
                val block = rawText.substring(openIdx + openLen, closeIdx).trim()
                if (block.isNotEmpty()) thinkParts.add(block)
                i = closeIdx + closeTag.length
            }
        }
        return thinkParts.joinToString("\n\n") to visible.toString().trimStart('\n')
    }

    private val noiseBracketLineRegex = Regex("^\\[(?:Processing your request|Working on it|Thinking|Completed Workspace Actions)[^\\]]*\\]$", RegexOption.IGNORE_CASE)
    private val isolatedLatexSpamLineRegex = Regex("^(?:\\\\\\[|\\\\\\]|\\\\\\(|\\\\\\)|\\[\\s*\\]|\\(\\s*\\)|\\$\\$)$")
    private val inlineLatexSpamRegex = Regex("(?:\\\\[\\[\\]()])(?:\\s*\\\\[\\[\\]()]){3,}")
    private val brokenBengaliMatraSpaceRegex = Regex("([\\u0985-\\u09B9\\u09DC-\\u09DF\\u0981-\\u0983])[ \\t]+([\\u09BE-\\u09CC\\u09CD\\u09D7]+)")
    private val strayBanglaCombiningStartRegex = Regex("(^|\\s)([\\u09BE-\\u09CC\\u09CD\\u09D7])")
    private val arabicSlipRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]+(?:\\s*[\\u0981-\\u0983\\u09BC\\u09BE-\\u09CD\\u09D7]+)*")
    private val cjkSlipRegex = Regex("[\\u4E00-\\u9FFF\\u3400-\\u4DBF\\u3040-\\u30FF\\uAC00-\\uD7AF]+(?:\\s*[\\u0981-\\u0983\\u09BC\\u09BE-\\u09CD\\u09D7]+)*")
    private val cyrillicSlipRegex = Regex("[\\u0400-\\u04FF]+(?:\\s*[\\u0981-\\u0983\\u09BC\\u09BE-\\u09CD\\u09D7]+)*")
    private val devanagariSlipRegex = Regex("[\\u0900-\\u0963\\u0966-\\u097F]+(?:\\s*[\\u0981-\\u0983\\u09BC\\u09BE-\\u09CD\\u09D7]+)*")
    private val midLineMultiSpaceRegex = Regex("(?<=\\S) {2,}(?=\\S)")
    private val spaceBeforePunctRegex = Regex(" +([।,.!?;:])")

    private fun Char.isArabicScriptChar(): Boolean =
        this in '\u0600'..'\u06FF' || this in '\u0750'..'\u077F' || this in '\u08A0'..'\u08FF'

    private fun Char.isCjkOrHangulChar(): Boolean =
        this in '\u4E00'..'\u9FFF' || this in '\u3400'..'\u4DBF' ||
            this in '\u3040'..'\u30FF' || this in '\uAC00'..'\uD7AF'

    private fun Char.isCyrillicScriptChar(): Boolean = this in '\u0400'..'\u04FF'

    private fun Char.isDevanagariScriptChar(): Boolean =
        this in '\u0900'..'\u0963' || this in '\u0966'..'\u097F'

    private fun Char.isBengaliConsonantChar(): Boolean =
        this in '\u0995'..'\u09B9' || this in '\u09DC'..'\u09DF' || this in '\u09F0'..'\u09F1'

    private fun Char.isBengaliMatraChar(): Boolean =
        this in '\u09BE'..'\u09CC' || this == '\u09D7'

    private fun Char.isBengaliPostSignChar(): Boolean =
        this in '\u0981'..'\u0983'

    private fun Char.isBengaliCombiningChar(): Boolean =
        isBengaliMatraChar() || this == '\u09CD' || this == '\u09BC' || isBengaliPostSignChar()

    internal fun sanitizeVisibleModelText(raw: String, allowScriptsFromPrompt: String = ""): String {
        if (raw.isBlank()) return ""
        val noReplacement = raw.replace("\uFFFD", "").replace("\u25CC", "")
        val stripArabic = allowScriptsFromPrompt.none { it.isArabicScriptChar() }
        val stripCjk = allowScriptsFromPrompt.none { it.isCjkOrHangulChar() }
        val stripCyrillic = allowScriptsFromPrompt.none { it.isCyrillicScriptChar() }
        val stripDevanagari = allowScriptsFromPrompt.none { it.isDevanagariScriptChar() }

        val lines = noReplacement.lines()
        val kept = ArrayList<String>(lines.size)
        var inCodeFence = false
        for (line in lines) {
            val t = line.trim()
            if (t.startsWith("```")) {
                inCodeFence = !inCodeFence
                kept.add(line)
                continue
            }
            if (!inCodeFence) {
                if (t == "<tool_call>" || t == "</tool_call>" ||
                    isolatedLatexSpamLineRegex.matches(t) ||
                    noiseBracketLineRegex.matches(t)
                ) {
                    continue
                }
            }
            var cleanedLine = line.replace("</tool_call>", "").replace("<tool_call>", "")
            if (!inCodeFence) {
                cleanedLine = inlineLatexSpamRegex.replace(cleanedLine, "")
                val needsProseSanitize = cleanedLine.any { ch ->
                    ch.isBengaliCombiningChar() ||
                        (stripArabic && ch.isArabicScriptChar()) ||
                        (stripCjk && ch.isCjkOrHangulChar()) ||
                        (stripCyrillic && ch.isCyrillicScriptChar()) ||
                        (stripDevanagari && ch.isDevanagariScriptChar())
                }
                if (needsProseSanitize) {
                    cleanedLine = sanitizeProseLineOutsideInlineCode(
                        line = cleanedLine,
                        stripArabic = stripArabic,
                        stripCjk = stripCjk,
                        stripCyrillic = stripCyrillic,
                        stripDevanagari = stripDevanagari
                    )
                }
            }
            kept.add(cleanedLine)
        }
        val joined = kept.joinToString("\n")
        return joined.replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun sanitizeProseLineOutsideInlineCode(
        line: String,
        stripArabic: Boolean,
        stripCjk: Boolean,
        stripCyrillic: Boolean,
        stripDevanagari: Boolean
    ): String {
        if (!line.contains('`')) {
            return cleanBengaliAndScriptProse(line, stripArabic, stripCjk, stripCyrillic, stripDevanagari)
        }
        val out = StringBuilder(line.length)
        var i = 0
        while (i < line.length) {
            val tickStart = line.indexOf('`', i)
            if (tickStart < 0) {
                out.append(
                    cleanBengaliAndScriptProse(
                        line.substring(i),
                        stripArabic,
                        stripCjk,
                        stripCyrillic,
                        stripDevanagari
                    )
                )
                break
            }
            if (tickStart > i) {
                out.append(
                    cleanBengaliAndScriptProse(
                        line.substring(i, tickStart),
                        stripArabic,
                        stripCjk,
                        stripCyrillic,
                        stripDevanagari
                    )
                )
            }
            val tickEnd = line.indexOf('`', tickStart + 1)
            if (tickEnd < 0) {
                out.append(line, tickStart, line.length)
                break
            }
            out.append(line, tickStart, tickEnd + 1)
            i = tickEnd + 1
        }
        return out.toString()
    }

    private fun cleanBengaliAndScriptProse(
        prose: String,
        stripArabic: Boolean,
        stripCjk: Boolean,
        stripCyrillic: Boolean,
        stripDevanagari: Boolean
    ): String {
        var s = prose
        if (stripArabic && s.any { it.isArabicScriptChar() }) {
            s = arabicSlipRegex.replace(s, "")
        }
        if (stripCjk && s.any { it.isCjkOrHangulChar() }) {
            s = cjkSlipRegex.replace(s, "")
        }
        if (stripCyrillic && s.any { it.isCyrillicScriptChar() }) {
            s = cyrillicSlipRegex.replace(s, "")
        }
        if (stripDevanagari && s.any { it.isDevanagariScriptChar() }) {
            s = devanagariSlipRegex.replace(s, "")
        }
        s = brokenBengaliMatraSpaceRegex.replace(s, "$1$2")
        s = strayBanglaCombiningStartRegex.replace(s, "$1")
        s = stripOrphanedBengaliCombiningMarks(s)
        s = midLineMultiSpaceRegex.replace(s, " ")
        s = spaceBeforePunctRegex.replace(s, "$1")
        return s
    }

    private fun stripOrphanedBengaliCombiningMarks(text: String): String {
        if (text.none { it.isBengaliCombiningChar() }) return text
        // Track syllable role: 0=NONE, 1=CONSONANT, 2=VIRAMA, 3=VOWEL_E, 4=MATRA_OR_VOWEL, 5=SIGN
        var role = 0
        val out = StringBuilder(text.length)
        var i = 0
        val n = text.length
        while (i < n) {
            val ch = text[i]
            when {
                ch == '\u200D' || ch == '\u200C' -> {
                    out.append(ch)
                }
                ch.isBengaliConsonantChar() -> {
                    out.append(ch)
                    role = 1
                }
                ch in '\u0985'..'\u0994' || ch == '\u09CE' -> {
                    out.append(ch)
                    role = 4
                }
                ch == '\u09BC' -> { // Nukta only follows a consonant
                    if (role == 1) {
                        out.append(ch)
                    }
                }
                ch == '\u09CD' -> { // Virama only follows a consonant
                    if (role == 1) {
                        out.append(ch)
                        role = 2
                    } else if (i + 1 < n && text[i + 1] == '\u09AF') {
                        // Drop orphaned ya-phala corruption fragment (e.g. "পূর্বে ◌্যু")
                        i += 2
                        while (i < n && text[i].isBengaliCombiningChar()) {
                            i++
                        }
                        continue
                    }
                }
                ch.isBengaliMatraChar() -> {
                    val valid = role == 1 || (role == 3 && (ch == '\u09BE' || ch == '\u09D7'))
                    if (valid) {
                        out.append(ch)
                        role = if (ch == '\u09C7') 3 else 4
                    }
                }
                ch.isBengaliPostSignChar() -> {
                    if (role == 1 || role == 3 || role == 4) {
                        out.append(ch)
                        role = 5
                    }
                }
                else -> {
                    out.append(ch)
                    role = 0
                }
            }
            i++
        }
        return out.toString()
    }

    private inline fun updateState(
        sessionId: String,
        transform: (SessionAgentState) -> SessionAgentState
    ) {
        _states.update { map ->
            val current = map[sessionId] ?: SessionAgentState(sessionId)
            map + (sessionId to transform(current))
        }
    }
}
