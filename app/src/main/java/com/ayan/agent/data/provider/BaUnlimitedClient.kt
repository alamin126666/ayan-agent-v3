package com.ayan.agent.data.provider

import com.ayan.agent.data.AgentEffort
import com.ayan.agent.data.AgentToolSpec
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.EOFException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSource

/**
 * Native Kotlin implementation of the DeepSeek Web SSE + Proof-of-Work protocol
 * used by the BA UNLIMITED provider.
 */
object BaUnlimitedClient {

    private const val DS_BASE_URL = "https://chat.deepseek.com/api/v0"
    private const val DEFAULT_BEARER_TOKEN =
        "ZQQqQ4lsAVWw2sGETK2x683B+pdYaEC1joa+aobJjjPh2sGIvwsOdsAZrCL/BmzM"
    private const val DEFAULT_DEVICE_ID = "82593fa2-74f6-486d-b674-a20344aa3cd1"
    private const val DEFAULT_HIF_LEIM =
        "i0O4ukpAfp4/H4/H+W0DSjR3q6VwjfPr0RlJle+PKZjjdE2JNhE6fAc=.F9iG87UMLU67LbcV"
    private const val DEFAULT_SHUMEI_ID =
        "BmpLM5Bl6hjvo25cm77Vi8pPerOjgT5d3SSNJefu4FGm24NEj/2Ba9ySsmh0FKSzcFTdPEiBqsZjX4WEIA1Pd4g=="

    private val defaultCookies = mapOf(
        "smidV2" to "202611061116432b6edf2811fe903997a1530d483dfad5009b2b209d7c46b20",
        "ds_session_id" to "cc021f8515c24ca68095aa83ffbb00fe",
        ".thumbcache_6b2e5483f9d858d7c661c5e276b6a6ae" to
            "mpLM5Bl6hjvo25cm77Vi8pPerOjgT5d3SSNJefu4FGm24NEj/2Ba9ySsmh0FKSzcFTdPEiBqsZjX4WEIA1Pd4g%3D%3D"
    )

    private val cookieJarMap = ConcurrentHashMap<String, String>(defaultCookies)

    private data class DsSessionCursor(
        val dsSessionId: String,
        val parentMessageId: Long?,
        val syncedSignatures: List<String>
    )

    private val sessionCursors = ConcurrentHashMap<String, DsSessionCursor>()

    private val gson = Gson()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val refRegex = Regex("""[ \t]?\[(?:reference|citation):\s*\d+]""")
    private val fragPathRegex = Regex("""^response/fragments/(-?\d+)/(\w+)$""")

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .readTimeout(300, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .connectionPool(ConnectionPool(4, 60, TimeUnit.SECONDS))
            .build()
    }

    fun clearSessionCursor(sessionKey: String) {
        sessionCursors.remove(sessionKey)
    }

    private fun resolveFlags(modelId: String, effort: AgentEffort = AgentEffort.MEDIUM): Pair<Boolean, Boolean> {
        val low = modelId.lowercase()
        val thinking = when (effort) {
            AgentEffort.LOW -> low.contains("reasoner") || low.contains("-r1")
            AgentEffort.MEDIUM -> low.contains("reasoner") || low.contains("-r1") || low.contains("think")
            AgentEffort.HIGH, AgentEffort.MAX -> true
        }
        val search = low.contains("search")
        return thinking to search
    }

    fun extractUserToken(raw: String): String {
        val trimmed = raw.trim().removePrefix("Bearer ").removePrefix("bearer ").trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("{")) {
            val obj = runCatching { JsonParser.parseString(trimmed) }
                .getOrNull()
                ?.takeIf { it.isJsonObject }
                ?.asJsonObject
            val inner = obj?.get("value")?.takeIf { it.isJsonPrimitive }?.asString
                ?: obj?.get("token")?.takeIf { it.isJsonPrimitive }?.asString
            if (!inner.isNullOrBlank()) return inner.trim()
        }
        return trimmed.trim('"')
    }

    fun syncCookiesFromString(rawCookieHeader: String?) {
        val header = rawCookieHeader?.trim().orEmpty()
        if (header.isEmpty()) return
        for (part in header.split(';')) {
            val trimmed = part.trim()
            val eq = trimmed.indexOf('=')
            if (eq > 0) {
                val name = trimmed.substring(0, eq).trim()
                val value = trimmed.substring(eq + 1).trim()
                if (name.isNotBlank() && value.isNotBlank()) {
                    cookieJarMap[name] = value
                }
            }
        }
    }

    private fun buildHeaders(
        bearerOverride: String,
        extra: Map<String, String> = emptyMap()
    ): Map<String, String> {
        val token = extractUserToken(bearerOverride).ifBlank { DEFAULT_BEARER_TOKEN }
        val cookieHeader = cookieJarMap.entries.joinToString("; ") { "${it.key}=${it.value}" }
        val h = linkedMapOf(
            "x-client-version" to "2.7.1",
            "x-client-platform" to "web",
            "x-client-bundle-id" to "com.deepseek.chat",
            "x-client-locale" to "en_US",
            "x-client-timezone-offset" to "21600",
            "x-device-model" to "",
            "accept" to "*/*",
            "content-type" to "application/json",
            "origin" to "https://chat.deepseek.com",
            "sec-fetch-site" to "same-origin",
            "sec-fetch-mode" to "cors",
            "sec-fetch-dest" to "empty",
            "accept-language" to "en-US,en;q=0.9",
            "user-agent" to "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/154.0.0.0 Mobile Safari/537.36",
            "authorization" to "Bearer $token",
            "x-device-id" to DEFAULT_DEVICE_ID,
            "x-hif-leim" to DEFAULT_HIF_LEIM,
            "cookie" to cookieHeader
        )
        h.putAll(extra)
        return h
    }

    private fun mergeSetCookies(response: Response) {
        val setCookies = response.headers("Set-Cookie")
        for (raw in setCookies) {
            val pair = raw.substringBefore(';').trim()
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val name = pair.substring(0, eq).trim()
                val value = pair.substring(eq + 1).trim()
                if (name.isNotBlank() && value.isNotBlank()) {
                    cookieJarMap[name] = value
                }
            }
        }
    }

    private fun JsonObject?.objOrNull(key: String): JsonObject? {
        val el = this?.get(key) ?: return null
        return if (el.isJsonObject) el.asJsonObject else null
    }

    private fun JsonObject?.arrOrNull(key: String): JsonArray? {
        val el = this?.get(key) ?: return null
        return if (el.isJsonArray) el.asJsonArray else null
    }

    private fun JsonObject?.strOrNull(key: String): String? {
        val el = this?.get(key) ?: return null
        return if (el.isJsonPrimitive) el.asString else null
    }

    private fun JsonObject?.longOrNull(key: String): Long? {
        val el = this?.get(key) ?: return null
        return if (el.isJsonPrimitive) runCatching { el.asLong }.getOrNull() else null
    }

    private fun JsonObject?.intOrNull(key: String): Int? {
        val el = this?.get(key) ?: return null
        return if (el.isJsonPrimitive) runCatching { el.asInt }.getOrNull() else null
    }

    internal fun parseCreateSessionResponse(bodyText: String): String {
        val parsed = runCatching { JsonParser.parseString(bodyText) }.getOrNull()
        val root = parsed?.takeIf { it.isJsonObject }?.asJsonObject
        val dataObj = root.objOrNull("data")
        val biz = dataObj.objOrNull("biz_data")
        val sid = biz.objOrNull("chat_session").strOrNull("id")
            ?: biz.strOrNull("id")
            ?: biz.strOrNull("chat_session_id")
        if (sid.isNullOrBlank()) {
            val apiCode = root.intOrNull("code")
            val bizCode = dataObj.intOrNull("biz_code")
            val msg = dataObj.strOrNull("biz_msg")
                ?: root.strOrNull("msg")
                ?: bodyText.take(240)
            if (apiCode == 40003 || apiCode == 40001 || msg.contains("token", ignoreCase = true) || msg.contains("auth", ignoreCase = true)) {
                throw ApiLimitException(
                    401,
                    """{"error":{"code":"BA_UNLIMITED_EXPIRED","message":"BA UNLIMITED DeepSeek Web সেশন টোকেন মেয়াদোত্তীর্ণ ($apiCode: $msg)"}}"""
                )
            }
            throw IllegalStateException("BA UNLIMITED session create failed: $msg")
        }
        return sid
    }

    internal fun parsePowChallengeResponse(bodyText: String): JsonObject {
        val parsed = runCatching { JsonParser.parseString(bodyText) }.getOrNull()
        val root = parsed?.takeIf { it.isJsonObject }?.asJsonObject
        val dataObj = root.objOrNull("data")
        val challengeData = dataObj
            .objOrNull("biz_data")
            .objOrNull("challenge")
        if (challengeData != null) return challengeData

        val apiCode = root.intOrNull("code")
        val bizCode = dataObj.intOrNull("biz_code")
        val msg = dataObj.strOrNull("biz_msg")
            ?: root.strOrNull("msg")
            ?: bodyText.take(240)
        if (apiCode == 40003 || apiCode == 40001 || msg.contains("token", ignoreCase = true) || msg.contains("auth", ignoreCase = true)) {
            throw ApiLimitException(
                401,
                """{"error":{"code":"BA_UNLIMITED_EXPIRED","message":"BA UNLIMITED DeepSeek PoW টোকেন মেয়াদোত্তীর্ণ ($apiCode: $msg)"}}"""
            )
        }
        throw IllegalStateException("BA UNLIMITED PoW challenge invalid: $msg")
    }

    private fun createDsSession(bearerOverride: String): String {
        val reqBuilder = Request.Builder()
            .url("$DS_BASE_URL/chat_session/create")
            .post("{}".toRequestBody(jsonMediaType))
        buildHeaders(bearerOverride).forEach { (k, v) -> reqBuilder.header(k, v) }
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            mergeSetCookies(resp)
            val bodyText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw ApiLimitException(resp.code, bodyText)
            }
            return parseCreateSessionResponse(bodyText)
        }
    }

    private fun fetchAndSolvePow(bearerOverride: String, targetPath: String): String {
        val reqBody = JsonObject().apply { addProperty("target_path", targetPath) }.toString()
        val reqBuilder = Request.Builder()
            .url("$DS_BASE_URL/chat/create_pow_challenge")
            .post(reqBody.toRequestBody(jsonMediaType))
        buildHeaders(bearerOverride).forEach { (k, v) -> reqBuilder.header(k, v) }
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            mergeSetCookies(resp)
            val bodyText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw ApiLimitException(resp.code, bodyText)
            }
            val challengeData = parsePowChallengeResponse(bodyText)
            val challenge = challengeData.strOrNull("challenge").orEmpty()
            val salt = challengeData.strOrNull("salt").orEmpty()
            val expireEl = challengeData.get("expire_at")
            val expirePrim = expireEl?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive
            val expireAtRaw = when {
                expirePrim == null -> ""
                expirePrim.isString -> expirePrim.asString
                else -> runCatching { expirePrim.asLong.toString() }.getOrElse { expirePrim.asString }
            }
            val difficulty = challengeData.intOrNull("difficulty") ?: 144_000
            val answer = BaPowSolver.solvePow(challenge, salt, expireAtRaw, difficulty)
            return BaPowSolver.buildPowResponse(challengeData, answer)
        }
    }

    suspend fun chatAgentTurnStream(
        apiKeyOverride: String,
        model: String,
        messages: List<ChatMessage>,
        tools: List<AgentToolSpec>,
        onDelta: (String) -> Unit,
        onThinkingDelta: ((String) -> Unit)? = null,
        sessionKey: String = "default",
        effort: AgentEffort = AgentEffort.MEDIUM
    ): ChatTurnResult = withContext(Dispatchers.IO) {
        val signatures = messages.map { messageSignature(it) }
        val existingCursor = sessionCursors[sessionKey]

        val canContinueCursor = existingCursor != null &&
            existingCursor.parentMessageId != null &&
            signatures.size > existingCursor.syncedSignatures.size &&
            signatures.subList(0, existingCursor.syncedSignatures.size) == existingCursor.syncedSignatures

        if (canContinueCursor && existingCursor != null) {
            val tail = messages.subList(existingCursor.syncedSignatures.size, messages.size)
            val effectiveTail = if (tail.firstOrNull()?.role == "assistant") tail.drop(1) else tail
            if (effectiveTail.isNotEmpty()) {
                val deltaPrompt = formatDeltaPrompt(effectiveTail)
                try {
                    return@withContext executeCompletionAttempt(
                        apiKeyOverride = apiKeyOverride,
                        model = model,
                        prompt = deltaPrompt,
                        dsSessionId = existingCursor.dsSessionId,
                        parentMessageId = existingCursor.parentMessageId,
                        signatures = signatures,
                        sessionKey = sessionKey,
                        onDelta = onDelta,
                        onThinkingDelta = onThinkingDelta,
                        effort = effort
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiLimitException) {
                    // Retry once in a clean session if the cached session/parent became stale
                    if (e.code !in listOf(400, 404, 410, 422)) throw e
                    sessionCursors.remove(sessionKey)
                }
            }
        }

        sessionCursors.remove(sessionKey)
        val freshSessionId = createDsSession(apiKeyOverride)
        val fullPrompt = formatFullConversationPrompt(messages, tools)
        executeCompletionAttempt(
            apiKeyOverride = apiKeyOverride,
            model = model,
            prompt = fullPrompt,
            dsSessionId = freshSessionId,
            parentMessageId = null,
            signatures = signatures,
            sessionKey = sessionKey,
            onDelta = onDelta,
            onThinkingDelta = onThinkingDelta,
            effort = effort
        )
    }

    private suspend fun executeCompletionAttempt(
        apiKeyOverride: String,
        model: String,
        prompt: String,
        dsSessionId: String,
        parentMessageId: Long?,
        signatures: List<String>,
        sessionKey: String,
        onDelta: (String) -> Unit,
        onThinkingDelta: ((String) -> Unit)?,
        effort: AgentEffort = AgentEffort.MEDIUM
    ): ChatTurnResult {
        val (thinkingEnabled, searchEnabled) = resolveFlags(model, effort)
        val powHeader = fetchAndSolvePow(apiKeyOverride, "/api/v0/chat/completion")

        val payload = JsonObject().apply {
            addProperty("chat_session_id", dsSessionId)
            if (parentMessageId != null) addProperty("parent_message_id", parentMessageId)
            else add("parent_message_id", com.google.gson.JsonNull.INSTANCE)
            addProperty("model_type", "default")
            addProperty("prompt", prompt)
            add("ref_file_ids", JsonArray())
            addProperty("thinking_enabled", thinkingEnabled)
            addProperty("search_enabled", searchEnabled)
            add("action", com.google.gson.JsonNull.INSTANCE)
            addProperty("preempt", false)
            addProperty("shumei_device_id", DEFAULT_SHUMEI_ID)
        }

        val reqBuilder = Request.Builder()
            .url("$DS_BASE_URL/chat/completion")
            .post(payload.toString().toRequestBody(jsonMediaType))
        buildHeaders(
            bearerOverride = apiKeyOverride,
            extra = mapOf(
                "x-ds-pow-response" to powHeader,
                "referer" to "https://chat.deepseek.com/a/chat/s/$dsSessionId",
                "accept" to "text/event-stream"
            )
        ).forEach { (k, v) -> reqBuilder.header(k, v) }

        val call = httpClient.newCall(reqBuilder.build())
        val completionHandle = coroutineContext[Job]?.invokeOnCompletion { call.cancel() }

        return try {
            call.execute().use { resp ->
                currentCoroutineContext().ensureActive()
                mergeSetCookies(resp)
                val body = resp.body
                if (!resp.isSuccessful) {
                    throw ApiLimitException(resp.code, body?.string().orEmpty())
                }
                if (body == null) throw EOFException("Empty response body from BA UNLIMITED")

                val parser = SseStreamAccumulator(
                    onThinkingDelta = { d -> onThinkingDelta?.invoke(d) },
                    onAnswerDelta = { d -> onDelta(d) },
                    onRepetitionTriggered = { runCatching { call.cancel() } }
                )
                readSseStream(body.source(), parser)
                val finalState = parser.finalizeResult()
                if (finalState.responseMessageId != null) {
                    sessionCursors[sessionKey] = DsSessionCursor(
                        dsSessionId = dsSessionId,
                        parentMessageId = finalState.responseMessageId,
                        syncedSignatures = signatures
                    )
                }
                if (finalState.answerText.isBlank() && finalState.thinkingText.isBlank()) {
                    val errDetail = finalState.streamError.trim()
                    if (errDetail.isNotBlank()) {
                        val lower = errDetail.lowercase()
                        val code = if ("401" in lower || "40001" in lower || "40003" in lower || "token" in lower || "auth" in lower || "expired" in lower) 401 else 502
                        throw ApiLimitException(code, errDetail)
                    }
                    throw EOFException("Empty stream response from BA UNLIMITED")
                }
                ChatTurnResult(
                    text = finalState.answerText,
                    toolCalls = emptyList(),
                    thinkingText = finalState.thinkingText
                )
            }
        } catch (e: CancellationException) {
            call.cancel()
            throw e
        } finally {
            completionHandle?.dispose()
        }
    }

    private suspend fun readSseStream(
        source: BufferedSource,
        accumulator: SseStreamAccumulator
    ) {
        while (!source.exhausted()) {
            currentCoroutineContext().ensureActive()
            val rawLine = source.readUtf8Line() ?: break
            if (accumulator.feedLine(rawLine)) break
        }
        accumulator.flushEvent()
    }

    private fun messageSignature(msg: ChatMessage): String =
        "${msg.role}|${msg.toolCallId.orEmpty()}|${msg.toolCalls.size}|${msg.content.hashCode()}"

    internal fun formatFullConversationPrompt(
        messages: List<ChatMessage>,
        tools: List<AgentToolSpec>
    ): String {
        val sb = StringBuilder()
        val systemParts = messages.filter { it.role == "system" && it.content.isNotBlank() }
        if (systemParts.isNotEmpty()) {
            sb.appendLine("[SYSTEM INSTRUCTIONS]")
            systemParts.forEach { sb.appendLine(it.content.trim()) }
            sb.appendLine()
        }
        if (tools.isNotEmpty()) {
            sb.appendLine("[AVAILABLE WORKSPACE TOOLS & TOOL CALL PROTOCOL]")
            sb.appendLine("Whenever you need to inspect files, create folders, edit/write files, search, run commands, manage todos, or control the browser, emit a tool call block in this EXACT format:")
            sb.appendLine("<tool_call>{\"name\":\"TOOL_NAME\",\"arguments\":{...}}</tool_call>")
            sb.appendLine("Do not wrap <tool_call> in markdown code fences. You may emit multiple <tool_call> blocks in sequence if needed, then stop so the runtime returns `<tool_result>` to you.")
            sb.appendLine("Tools:")
            tools.forEach { t ->
                val shortDesc = t.description.replace('\n', ' ').trim().take(240)
                sb.appendLine("- `${t.name}`: $shortDesc | schema=${t.parametersJsonSchema}")
            }
            sb.appendLine()
        }

        val dialogue = messages.filter { it.role != "system" }
        if (dialogue.size == 1 && dialogue[0].role == "user" && tools.isEmpty() && systemParts.isEmpty()) {
            return formatMessageTextWithFiles(dialogue[0])
        }

        sb.appendLine("[CONVERSATION HISTORY]")
        for (msg in dialogue) {
            when (msg.role) {
                "user" -> {
                    sb.appendLine("[USER]")
                    sb.appendLine(formatMessageTextWithFiles(msg))
                }
                "assistant" -> {
                    sb.appendLine("[ASSISTANT]")
                    if (msg.content.isNotBlank()) sb.appendLine(msg.content.trim())
                    msg.toolCalls.forEach { tc ->
                        sb.appendLine("<tool_call>{\"name\":\"${tc.name}\",\"arguments\":${tc.argumentsJson.ifBlank { "{}" }}}</tool_call>")
                    }
                }
                "tool" -> {
                    sb.appendLine("<tool_result>")
                    sb.appendLine(msg.content.trim())
                    sb.appendLine("</tool_result>")
                }
                else -> {
                    sb.appendLine("[${msg.role.uppercase()}]")
                    sb.appendLine(msg.content.trim())
                }
            }
            sb.appendLine()
        }
        return sb.toString().trim()
    }

    internal fun formatDeltaPrompt(tail: List<ChatMessage>): String {
        if (tail.size == 1 && tail[0].role == "user") {
            return formatMessageTextWithFiles(tail[0])
        }
        val sb = StringBuilder()
        for (msg in tail) {
            when (msg.role) {
                "tool" -> {
                    sb.appendLine("<tool_result>")
                    sb.appendLine(msg.content.trim())
                    sb.appendLine("</tool_result>")
                }
                "user" -> sb.appendLine(formatMessageTextWithFiles(msg))
                "assistant" -> {
                    if (msg.content.isNotBlank()) sb.appendLine("[ASSISTANT] ${msg.content.trim()}")
                }
                else -> sb.appendLine(msg.content.trim())
            }
            sb.appendLine()
        }
        return sb.toString().trim()
    }

    /** Internal SSE state machine mirroring `deepseek.py` flush/patch logic for deterministic testing. */
    internal class SseStreamAccumulator(
        private val onThinkingDelta: (String) -> Unit = {},
        private val onAnswerDelta: (String) -> Unit = {},
        private val onRepetitionTriggered: () -> Unit = {}
    ) {
        data class Fragment(
            var type: String = "",
            val content: StringBuilder = StringBuilder(),
            val searchQueries: MutableList<String> = mutableListOf(),
            val searchResults: MutableList<Pair<String, String>> = mutableListOf()
        )

        data class FinalizedStream(
            val answerText: String,
            val thinkingText: String,
            val responseMessageId: Long?,
            val searchSummary: String,
            val streamError: String = ""
        )

        private val fragments = mutableListOf<Fragment>()
        private var currentEventType: String? = null
        private val dataLines = mutableListOf<String>()

        private var lastPath: String? = null
        private var lastOp: String = "APPEND"
        private var responseMsgId: Long? = null
        private var capturedError: String = ""

        private val thinkingGuard = StreamRepetitionGuard(maxChars = 24_000)
        private val answerGuard = StreamRepetitionGuard(maxChars = 65_000)

        private var emittedThinkLen = 0
        private var emittedAnswerLen = 0
        private val emittedThinkSb = StringBuilder()
        private val emittedAnswerSb = StringBuilder()

        /** Processes a single SSE line. Returns true if stream reached `event: close`. */
        fun feedLine(rawLine: String): Boolean {
            val line = rawLine.trimEnd('\r')
            if (line.isEmpty()) {
                flushEvent()
                currentEventType = null
                return false
            }
            if (line.startsWith("event:")) {
                flushEvent()
                currentEventType = line.substring(6).trim()
                return currentEventType == "close"
            }
            if (line.startsWith("data:")) {
                var d = line.substring(5)
                if (d.startsWith(" ")) d = d.substring(1)
                dataLines.add(d)
            }
            return false
        }

        fun flushEvent() {
            if (dataLines.isEmpty()) return
            val raw = dataLines.joinToString("\n")
            dataLines.clear()
            when (currentEventType) {
                "ready" -> {
                    val parsed = runCatching { JsonParser.parseString(raw) }.getOrNull()
                    val obj = parsed?.takeIf { it.isJsonObject }?.asJsonObject
                    val rId = obj.longOrNull("response_message_id")
                    if (rId != null) responseMsgId = rId
                }
                null, "message" -> {
                    handleDataJson(raw)
                    emitDeltas()
                }
            }
        }

        private fun handleDataJson(raw: String) {
            val el = runCatching { JsonParser.parseString(raw) }.getOrNull() ?: return
            if (!el.isJsonObject) return
            val obj = el.asJsonObject

            val apiCode = obj.intOrNull("code")
            if (apiCode != null && apiCode != 0 && !obj.has("v") && !obj.has("p")) {
                val msg = obj.strOrNull("msg") ?: obj.strOrNull("message") ?: raw.take(200)
                if (capturedError.isBlank()) capturedError = "BA UNLIMITED ($apiCode): $msg"
                return
            }

            val p = obj.strOrNull("p")
            val vEl = obj.get("v")

            // Full response object (null-safe if response is JsonNull)
            if (p == null && vEl != null && vEl.isJsonObject) {
                val vObj = vEl.asJsonObject
                val respObj = vObj.objOrNull("response")
                if (respObj != null) {
                    respObj.longOrNull("message_id")?.let { responseMsgId = it }
                    respObj.arrOrNull("fragments")?.forEach { frEl ->
                        if (frEl.isJsonObject) {
                            fragments.add(parseFragment(frEl.asJsonObject))
                        }
                    }
                    return
                }
            }

            if (p != null) {
                val explicitOp = obj.strOrNull("o")
                val op = explicitOp ?: if (p.endsWith("/content") && vEl != null && vEl.isJsonPrimitive && vEl.asJsonPrimitive.isString) {
                    "APPEND"
                } else {
                    "SET"
                }
                lastPath = p
                lastOp = op
                applyPatch(p, op, vEl)
                return
            }

            if (!obj.has("v") || vEl == null || vEl.isJsonNull) return
            if (vEl.isJsonPrimitive && vEl.asJsonPrimitive.isString && fragments.isNotEmpty()) {
                val last = fragments.last()
                last.content.append(vEl.asString)
            } else if (lastPath != null) {
                applyPatch(lastPath!!, lastOp, vEl)
            }
        }

        private fun parseFragment(obj: JsonObject): Fragment {
            val frag = Fragment(
                type = obj.strOrNull("type").orEmpty()
            )
            val contentStr = obj.strOrNull("content").orEmpty()
            if (contentStr.isNotEmpty()) frag.content.append(contentStr)
            populateSearchData(frag, obj)
            return frag
        }

        private fun populateSearchData(frag: Fragment, obj: JsonObject) {
            obj.arrOrNull("queries")?.forEach { qEl ->
                val q = when {
                    qEl.isJsonPrimitive -> qEl.asString
                    qEl.isJsonObject -> qEl.asJsonObject.strOrNull("query").orEmpty()
                    else -> ""
                }
                if (q.isNotBlank()) frag.searchQueries.add(q)
            }
            obj.arrOrNull("results")?.forEach { rEl ->
                if (rEl.isJsonObject) {
                    val rObj = rEl.asJsonObject
                    val title = rObj.strOrNull("title").orEmpty()
                    val url = rObj.strOrNull("url").orEmpty()
                    if (title.isNotBlank() || url.isNotBlank()) {
                        frag.searchResults.add(title to url)
                    }
                }
            }
        }

        private fun applyPatch(path: String, opRaw: String, valEl: JsonElement?) {
            val op = opRaw.ifBlank { "APPEND" }
            if (op == "BATCH" && valEl != null && valEl.isJsonArray) {
                for (subEl in valEl.asJsonArray) {
                    if (!subEl.isJsonObject) continue
                    val sub = subEl.asJsonObject
                    val sp = sub.strOrNull("p")
                    val full = if (!sp.isNullOrBlank()) "$path/$sp" else path
                    val subOp = sub.strOrNull("o") ?: "SET"
                    applyPatch(full, subOp, sub.get("v"))
                }
                return
            }

            if (path == "response/fragments" && valEl != null && valEl.isJsonArray) {
                if (op == "SET") fragments.clear()
                if (op == "APPEND" || op == "SET") {
                    for (frEl in valEl.asJsonArray) {
                        if (frEl.isJsonObject) {
                            fragments.add(parseFragment(frEl.asJsonObject))
                        }
                    }
                }
                return
            }

            val m = fragPathRegex.matchEntire(path) ?: return
            var idx = m.groupValues[1].toIntOrNull() ?: return
            val field = m.groupValues[2]
            if (idx < 0) idx += fragments.size
            if (idx < 0) return
            while (fragments.size <= idx) fragments.add(Fragment())
            val frag = fragments[idx]

            when (field) {
                "content" -> {
                    val text = valEl?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                    if (op == "APPEND") {
                        frag.content.append(text)
                    } else {
                        frag.content.clear()
                        frag.content.append(text)
                    }
                }
                "type" -> {
                    val newType = valEl?.takeIf { it.isJsonPrimitive }?.asString
                    if (newType != null) frag.type = newType
                }
                "queries" -> {
                    if (op != "APPEND") frag.searchQueries.clear()
                    if (valEl != null && valEl.isJsonArray) {
                        val tmp = JsonObject().apply { add("queries", valEl) }
                        populateSearchData(frag, tmp)
                    }
                }
                "results" -> {
                    if (op != "APPEND") frag.searchResults.clear()
                    if (valEl != null && valEl.isJsonArray) {
                        val tmp = JsonObject().apply { add("results", valEl) }
                        populateSearchData(frag, tmp)
                    }
                }
            }
        }

        private fun emitDeltas() {
            val thinkCombined = fragments
                .filter { it.type == "THINK" && it.content.isNotEmpty() }
                .joinToString("\n\n") { it.content.toString() }
            if (thinkCombined.length > emittedThinkLen && !thinkingGuard.triggered) {
                val delta = thinkCombined.substring(emittedThinkLen)
                emittedThinkLen = thinkCombined.length
                emittedThinkSb.append(delta)
                if (thinkingGuard.feed(delta)) {
                    onRepetitionTriggered()
                } else {
                    onThinkingDelta(delta)
                }
            }

            val answerCombined = buildString {
                for (f in fragments) {
                    if (f.type == "RESPONSE" && f.content.isNotEmpty()) {
                        append(f.content)
                    }
                }
            }
            if (answerCombined.length > emittedAnswerLen && !answerGuard.triggered) {
                val rawDelta = answerCombined.substring(emittedAnswerLen)
                emittedAnswerLen = answerCombined.length
                val cleanedDelta = refRegex.replace(rawDelta, "")
                if (cleanedDelta.isNotEmpty()) {
                    emittedAnswerSb.append(cleanedDelta)
                    if (answerGuard.feed(cleanedDelta)) {
                        onRepetitionTriggered()
                    } else {
                        onAnswerDelta(cleanedDelta)
                    }
                }
            }
        }

        fun finalizeResult(): FinalizedStream {
            emitDeltas()
            val rawThink = fragments
                .filter { it.type == "THINK" && it.content.isNotEmpty() }
                .joinToString("\n\n") { it.content.toString().trim() }
                .trim()
            val rawAnswer = fragments
                .filter { it.type == "RESPONSE" && it.content.isNotEmpty() }
                .joinToString("") { it.content.toString() }
                .let { refRegex.replace(it, "") }
                .trim()

            val searchSummary = buildString {
                fragments.filter { it.type == "TOOL_SEARCH" }.forEach { f ->
                    if (f.searchQueries.isNotEmpty()) {
                        appendLine("Search: ${f.searchQueries.joinToString(" | ")}")
                    }
                    f.searchResults.take(5).forEach { (title, url) ->
                        if (url.isNotBlank()) appendLine("- [$title]($url)")
                    }
                }
            }.trim()

            return FinalizedStream(
                answerText = answerGuard.finalizeText(rawAnswer),
                thinkingText = thinkingGuard.finalizeText(rawThink),
                responseMessageId = responseMsgId,
                searchSummary = searchSummary,
                streamError = capturedError
            )
        }
    }
}
