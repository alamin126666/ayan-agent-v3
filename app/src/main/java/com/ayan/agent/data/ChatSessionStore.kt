package com.ayan.agent.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class FeedKind { USER, THINKING, COMMAND, CODE, FILE, ACTIVITY, ANSWER, SYSTEM }

enum class ActivityStepStatus { RUNNING, DONE, FAILED }

data class AgentActivityStep(
    val id: String,
    val toolName: String,
    val title: String,
    val purpose: String = "",
    val targetFile: String = "",
    val folderPath: String = "",
    val commandOrDetail: String = "",
    val output: String = "",
    val status: ActivityStepStatus = ActivityStepStatus.RUNNING,
    val timestamp: Long = System.currentTimeMillis()
) {
    @Suppress("USELESS_CAST")
    fun safePurpose(): String = (purpose as String?).orEmpty()
}

data class FeedAttachment(
    val name: String,
    val isImage: Boolean,
    val pathOrUri: String,
    val mimeType: String
)

data class FeedItem(
    val kind: FeedKind,
    val text: String,
    val attachments: List<FeedAttachment> = emptyList(),
    val activities: List<AgentActivityStep>? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val thinkingText: String? = null
) {
    @Suppress("USELESS_CAST")
    fun safeActivities(): List<AgentActivityStep> = activities.orEmpty().map { s ->
        if ((s.purpose as String?) == null ||
            (s.targetFile as String?) == null ||
            (s.folderPath as String?) == null ||
            (s.commandOrDetail as String?) == null ||
            (s.output as String?) == null
        ) {
            s.copy(
                purpose = (s.purpose as String?).orEmpty(),
                targetFile = (s.targetFile as String?).orEmpty(),
                folderPath = (s.folderPath as String?).orEmpty(),
                commandOrDetail = (s.commandOrDetail as String?).orEmpty(),
                output = (s.output as String?).orEmpty()
            )
        } else {
            s
        }
    }
    fun safeThinkingText(): String = thinkingText.orEmpty()
}

fun formatConsolidatedActivityTitle(steps: List<AgentActivityStep>): String {
    if (steps.isEmpty()) return "অ্যাক্টিভিটি সম্পন্ন"
    val running = steps.lastOrNull { it.status == ActivityStepStatus.RUNNING }
    val doneCount = steps.count { it.status == ActivityStepStatus.DONE }
    val failedCount = steps.count { it.status == ActivityStepStatus.FAILED }
    return when {
        running != null -> "${running.title} (${steps.size}টি ধাপ)"
        failedCount > 0 && doneCount == 0 -> "${steps.size}টি ধাপ ব্যর্থ হয়েছে"
        else -> "$doneCount/${steps.size}টি কাজ সম্পন্ন হয়েছে"
    }
}

data class AgentMemory(
    val lastTaskGoal: String = "",
    val completedSteps: List<String> = emptyList(),
    val modifiedFiles: List<String> = emptyList(),
    val workingFindings: List<String> = emptyList(),
    val status: String = "IDLE", // IDLE, RUNNING, PAUSED_BY_USER, INTERRUPTED_ERROR, COMPLETED
    val lastError: String? = null,
    val lastProviderId: String? = null,
    val lastModelId: String? = null,
    val skillsLoaded: Boolean = false,
    val loadedSkillNames: List<String> = emptyList(),
    val cachedSkillsDigest: String = "",
    val cachedClaudeMd: String = "",
    val cachedClaudeMdSource: String? = null,
    val lastSkillsWorkspaceKey: String? = null,
    val promptTokensUsed: Long = 0L,
    val completionTokensUsed: Long = 0L,
    val totalTokensUsed: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

fun formatCompactTokens(count: Long): String = when {
    count <= 0L -> "0"
    count < 1_000L -> count.toString()
    count < 1_000_000L -> {
        val tenths = (count / 100L).toInt()
        val whole = tenths / 10
        val frac = tenths % 10
        if (frac == 0) "${whole}K" else "${whole}.${frac}K"
    }
    else -> {
        val tenths = (count / 100_000L).toInt()
        val whole = tenths / 10
        val frac = tenths % 10
        if (frac == 0) "${whole}M" else "${whole}.${frac}M"
    }
}

fun formatExactTokens(count: Long): String {
    if (count <= 0L) return "0"
    return java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(count)
}

data class ChatSession(
    val id: String,
    val title: String,
    val folderName: String? = null,
    val folderPath: String? = null,
    val folderUri: String? = null,
    val providerId: String? = null,
    val modelId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val items: List<FeedItem> = emptyList(),
    val agentMemory: AgentMemory? = null
)

/**
 * In-memory cached + Mutex-protected file-backed persistence for chat sessions.
 * Eliminates repeated full-JSON disk reads and trims oversized transient digests on disk
 * so serialization stays fast even on budget phones.
 */
class ChatSessionStore(private val context: Context) {

    private val file: File get() = File(context.filesDir, "chat_sessions.json")
    private val cacheKey: String get() = file.absolutePath

    suspend fun loadAll(): List<ChatSession> = withContext(Dispatchers.IO) {
        val lock = lockFor(cacheKey)
        lock.withLock {
            readLocked()
        }
    }

    suspend fun getById(id: String): ChatSession? = loadAll().find { it.id == id }

    suspend fun createSession(
        title: String? = null,
        folderName: String? = null,
        folderPath: String? = null,
        folderUri: String? = null,
        providerId: String? = null,
        modelId: String? = null
    ): ChatSession = withContext(Dispatchers.IO) {
        val lock = lockFor(cacheKey)
        lock.withLock {
            val existing = readLocked()
            val num = existing.size + 1
            val now = System.currentTimeMillis()
            val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: "Session $num"
            val session = ChatSession(
                id = UUID.randomUUID().toString(),
                title = cleanTitle,
                folderName = folderName,
                folderPath = folderPath,
                folderUri = folderUri,
                providerId = providerId,
                modelId = modelId,
                createdAt = now,
                updatedAt = now,
                items = listOf(
                    FeedItem(
                        kind = FeedKind.SYSTEM,
                        text = "নতুন সেশন তৈরি হয়েছে। ফোল্ডার বা ফাইল যুক্ত করে কাজ শুরু করুন।"
                    )
                )
            )
            val updated = listOf(session) + existing
            writeLocked(updated)
            session
        }
    }

    suspend fun saveSession(updated: ChatSession) = withContext(Dispatchers.IO) {
        val lock = lockFor(cacheKey)
        lock.withLock {
            val current = readLocked().toMutableList()
            val idx = current.indexOfFirst { it.id == updated.id }
            val stamped = compactForStorage(updated.copy(updatedAt = System.currentTimeMillis()))
            if (idx >= 0) {
                current[idx] = stamped
            } else {
                current.add(0, stamped)
            }
            val sorted = current.sortedByDescending { it.updatedAt }
            writeLocked(sorted)
        }
    }

    suspend fun deleteSession(id: String) = withContext(Dispatchers.IO) {
        val lock = lockFor(cacheKey)
        lock.withLock {
            val current = readLocked().filterNot { it.id == id }
            writeLocked(current)
        }
    }

    private fun compactForStorage(session: ChatSession): ChatSession {
        val compactItems = session.items.map { item ->
            val acts = item.activities
            if (acts.isNullOrEmpty()) {
                item
            } else {
                val trimmedActs = acts.map { st ->
                    if (st.output.length > 4_000) st.copy(output = st.output.takeLast(4_000)) else st
                }
                item.copy(activities = trimmedActs)
            }
        }
        val compactMemory = session.agentMemory?.let { mem ->
            if (mem.skillsLoaded && mem.cachedSkillsDigest.length > 1500) {
                // Built-in skill digest can be reconstructed instantaneously from ClaudeCodeSkills;
                // avoid re-writing ~25KB of static prompt text per session on every tool step.
                mem.copy(cachedSkillsDigest = "")
            } else {
                mem
            }
        }
        return session.copy(items = compactItems, agentMemory = compactMemory)
    }

    private fun readLocked(): List<ChatSession> {
        if (!file.exists()) {
            sessionCache.remove(cacheKey)
            return emptyList()
        }
        val stamp = file.lastModified() to file.length()
        val cached = sessionCache[cacheKey]
        if (cached != null && cached.stamp == stamp) {
            return cached.sessions
        }
        val type = TypeToken.getParameterized(List::class.java, ChatSession::class.java).type
        val loaded = runCatching {
            val list = sharedGson.fromJson<List<ChatSession>>(file.readText(), type).orEmpty()
            list.sortedByDescending { it.updatedAt }
        }.getOrNull() ?: emptyList()
        sessionCache[cacheKey] = CachedSessions(stamp, loaded)
        return loaded
    }

    private fun writeLocked(sessions: List<ChatSession>) {
        runCatching {
            val tmp = File(file.parentFile, "chat_sessions.json.tmp")
            tmp.writeText(sharedGson.toJson(sessions))
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
            val stamp = file.lastModified() to file.length()
            sessionCache[cacheKey] = CachedSessions(stamp, sessions)
        }
    }

    companion object {
        private data class CachedSessions(
            val stamp: Pair<Long, Long>,
            val sessions: List<ChatSession>
        )

        private val sharedGson = Gson()
        private val sessionCache = ConcurrentHashMap<String, CachedSessions>()
        private val fileLocks = ConcurrentHashMap<String, Mutex>()

        private fun lockFor(key: String): Mutex =
            fileLocks.getOrPut(key) { Mutex() }
    }
}
