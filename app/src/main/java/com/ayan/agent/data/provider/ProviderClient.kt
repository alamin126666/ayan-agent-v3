package com.ayan.agent.data.provider

import com.ayan.agent.data.AgentToolCall
import com.ayan.agent.data.AgentToolSpec
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class ChatAttachment(
    val name: String,
    val mimeType: String,
    val isImage: Boolean,
    val textContent: String? = null,
    val base64Data: String? = null
)

data class ChatMessage(
    val role: String,
    val content: String,
    val attachments: List<ChatAttachment> = emptyList(),
    val toolCallId: String? = null,
    val toolCalls: List<AgentToolCall> = emptyList()
)

data class ChatTurnResult(
    val text: String,
    val toolCalls: List<AgentToolCall> = emptyList(),
    val thinkingText: String = ""
)

/**
 * Guards against degenerate LLM token loops (e.g. endless `\[` / `\]` repetition or >65k runaway text)
 * so budget devices never freeze or hit ANRs during streaming.
 */
internal class StreamRepetitionGuard(
    private val maxChars: Int = 65_000
) {
    private val lineBuf = StringBuilder()
    private val recentShortLines = ArrayDeque<String>(32)
    private var totalChars = 0
    var triggered: Boolean = false
        private set

    fun feed(delta: String): Boolean {
        if (triggered) return true
        totalChars += delta.length
        if (totalChars >= maxChars) {
            triggered = true
            return true
        }
        for (ch in delta) {
            if (ch == '\n') {
                val trimmed = lineBuf.toString().trim()
                lineBuf.setLength(0)
                if (trimmed.isNotEmpty()) {
                    if (trimmed.length <= 24) {
                        recentShortLines.addLast(trimmed)
                        if (recentShortLines.size > 28) recentShortLines.removeFirst()
                        if (detectShortLoop()) {
                            triggered = true
                            return true
                        }
                    } else {
                        recentShortLines.clear()
                    }
                }
            } else {
                if (lineBuf.length < 256) {
                    lineBuf.append(ch)
                }
                if (lineBuf.length >= 40 && detectInlineNoiseLoop(lineBuf)) {
                    triggered = true
                    return true
                }
            }
        }
        return false
    }

    private fun detectInlineNoiseLoop(buf: CharSequence): Boolean {
        var latexBrackets = 0
        var i = 0
        val n = buf.length - 1
        while (i < n) {
            if (buf[i] == '\\' && (buf[i + 1] == '[' || buf[i + 1] == ']' || buf[i + 1] == '(' || buf[i + 1] == ')')) {
                latexBrackets++
                i += 2
                if (latexBrackets >= 8) return true
            } else {
                i++
            }
        }
        return false
    }

    private fun detectShortLoop(): Boolean {
        val list = recentShortLines.toList()
        val n = list.size
        if (n >= 8) {
            val last = list.last()
            var same = 0
            for (i in n - 1 downTo 0) {
                if (list[i] == last) same++ else break
            }
            if (same >= 8) return true
        }
        if (n >= 12) {
            val a = list[n - 2]
            val b = list[n - 1]
            if (a != b) {
                var pairs = 0
                var idx = n - 2
                while (idx >= 0) {
                    if (list[idx] == a && list[idx + 1] == b) {
                        pairs++
                        idx -= 2
                    } else break
                }
                if (pairs >= 6) return true
            }
        }
        return false
    }

    fun finalizeText(raw: String): String {
        if (!triggered) return raw
        val lines = raw.lines()
        var cut = lines.size
        while (cut > 0) {
            val t = lines[cut - 1].trim()
            if (detectInlineNoiseLoop(t) || (lines.size > 6 && (t.isEmpty() || t.length <= 24))) {
                cut--
            } else {
                break
            }
        }
        val kept = when {
            cut == lines.size -> raw.take(maxChars).trimEnd()
            cut > 0 -> lines.take(cut).joinToString("\n").trimEnd()
            else -> raw.take(2000).trimEnd()
        }
        return "$kept\n\nসতর্কতা: [মডেলের পুনরাবৃত্তিমূলক আউটপুট স্বয়ংক্রিয়ভাবে থামানো হয়েছে]"
    }
}

const val DEFAULT_OLLAMA_BASE_URL = "http://127.0.0.1:11434"

data class ProviderConfig(
    val id: String,
    val name: String,
    val baseUrl: String,
    val defaultModel: String,
    val needsAnthropicApi: Boolean = false,
    val requiresApiKey: Boolean = true,
    val freeTierNote: String = "",
    val apiKeyUrl: String = ""
) {
    /** Normalized OpenAI-compatible base URL for /chat/completions and /models. */
    fun chatBaseUrl(): String {
        val clean = baseUrl.trim().trimEnd('/')
        if (id != "ollama") return clean
        val withoutApi = clean.removeSuffix("/api").trimEnd('/')
        return if (withoutApi.endsWith("/v1")) withoutApi else "$withoutApi/v1"
    }

    /** Root Ollama server URL without /v1 or /api suffix for native /api/tags endpoint. */
    fun ollamaRootUrl(): String {
        val clean = baseUrl.trim().trimEnd('/')
        return clean.removeSuffix("/v1").removeSuffix("/api").trimEnd('/')
    }

    /** Direct dashboard URL where users can sign in and generate an API key in Chrome. */
    fun resolvedApiKeyUrl(): String {
        if (apiKeyUrl.isNotBlank()) return apiKeyUrl.trim()
        val clean = baseUrl.trim()
        if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            val schemeEnd = clean.indexOf("://") + 3
            val pathStart = clean.indexOf('/', schemeEnd)
            return if (pathStart > schemeEnd) clean.substring(0, pathStart) else clean
        }
        return ""
    }
}

enum class ModelTypeFilter(val label: String) {
    ALL("সব"),
    FREE("ফ্রি"),
    PAID("পেইড")
}

data class ModelInfo(
    val id: String,
    val name: String,
    val isFree: Boolean,
    val pricingLabel: String = if (isFree) "Free" else "Paid",
    val contextLength: Int? = null
)

val POPULAR_FREE_MODELS = listOf(
    ModelInfo("google/gemini-2.0-flash-exp:free", "Gemini 2.0 Flash (Free)", isFree = true, pricingLabel = "Free"),
    ModelInfo("meta-llama/llama-3.3-70b-instruct:free", "Llama 3.3 70B (Free)", isFree = true, pricingLabel = "Free"),
    ModelInfo("deepseek/deepseek-r1:free", "DeepSeek R1 (Free)", isFree = true, pricingLabel = "Free"),
    ModelInfo("deepseek/deepseek-chat:free", "DeepSeek V3 (Free)", isFree = true, pricingLabel = "Free"),
    ModelInfo("qwen/qwen-2.5-coder-32b-instruct:free", "Qwen 2.5 Coder 32B (Free)", isFree = true, pricingLabel = "Free"),
    ModelInfo("mistralai/mistral-small-24b-instruct-2501:free", "Mistral Small 24B (Free)", isFree = true, pricingLabel = "Free")
)

val POPULAR_OLLAMA_MODELS = listOf(
    ModelInfo("qwen2.5-coder:7b", "Qwen 2.5 Coder 7B", isFree = true, pricingLabel = "Local"),
    ModelInfo("llama3.2:latest", "Llama 3.2", isFree = true, pricingLabel = "Local"),
    ModelInfo("deepseek-r1:8b", "DeepSeek R1 8B", isFree = true, pricingLabel = "Local"),
    ModelInfo("gemma3:4b", "Gemma 3 4B", isFree = true, pricingLabel = "Local"),
    ModelInfo("codellama:7b", "CodeLlama 7B", isFree = true, pricingLabel = "Local"),
    ModelInfo("llava:7b", "LLaVA 7B (Vision)", isFree = true, pricingLabel = "Local")
)

val POPULAR_HUGGINGFACE_MODELS = listOf(
    ModelInfo("Qwen/Qwen2.5-Coder-32B-Instruct", "Qwen 2.5 Coder 32B", isFree = true, pricingLabel = "HF Free"),
    ModelInfo("meta-llama/Llama-3.3-70B-Instruct", "Llama 3.3 70B Instruct", isFree = true, pricingLabel = "HF Free"),
    ModelInfo("deepseek-ai/DeepSeek-R1", "DeepSeek R1", isFree = true, pricingLabel = "HF Free"),
    ModelInfo("Qwen/Qwen2.5-72B-Instruct", "Qwen 2.5 72B Instruct", isFree = true, pricingLabel = "HF Free"),
    ModelInfo("mistralai/Mistral-Small-24B-Instruct-2501", "Mistral Small 24B", isFree = true, pricingLabel = "HF Free"),
    ModelInfo("google/gemma-2-27b-it", "Gemma 2 27B IT", isFree = true, pricingLabel = "HF Free")
)

val POPULAR_GROQ_MODELS = listOf(
    ModelInfo("llama-3.3-70b-versatile", "Llama 3.3 70B Versatile", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("llama-3.1-8b-instant", "Llama 3.1 8B Instant", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("deepseek-r1-distill-llama-70b", "DeepSeek R1 Llama 70B", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("qwen-qwq-32b", "Qwen QwQ 32B", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("gemma2-9b-it", "Gemma 2 9B", isFree = true, pricingLabel = "Free Tier")
)

val POPULAR_CEREBRAS_MODELS = listOf(
    ModelInfo("llama-3.3-70b", "Llama 3.3 70B (Ultra Fast)", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("llama3.1-8b", "Llama 3.1 8B", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("qwen-3-32b", "Qwen 3 32B", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("deepseek-r1-distill-llama-70b", "DeepSeek R1 Llama 70B", isFree = true, pricingLabel = "Free Tier")
)

val POPULAR_SAMBANOVA_MODELS = listOf(
    ModelInfo("Meta-Llama-3.3-70B-Instruct", "Llama 3.3 70B Instruct", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("DeepSeek-R1", "DeepSeek R1", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("DeepSeek-V3-0324", "DeepSeek V3", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("Qwen2.5-Coder-32B-Instruct", "Qwen 2.5 Coder 32B", isFree = true, pricingLabel = "Free Tier")
)

val POPULAR_NVIDIA_MODELS = listOf(
    ModelInfo("meta/llama-3.3-70b-instruct", "Llama 3.3 70B Instruct", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("deepseek-ai/deepseek-r1", "DeepSeek R1", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("qwen/qwen2.5-coder-32b-instruct", "Qwen 2.5 Coder 32B", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("mistralai/mistral-large-2-instruct", "Mistral Large 2", isFree = true, pricingLabel = "Free Tier")
)

val POPULAR_GITHUB_MODELS = listOf(
    ModelInfo("gpt-4o-mini", "GPT-4o Mini", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("gpt-4o", "GPT-4o", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("DeepSeek-R1", "DeepSeek R1", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("Llama-3.3-70B-Instruct", "Llama 3.3 70B Instruct", isFree = true, pricingLabel = "Free Tier")
)

val POPULAR_MISTRAL_MODELS = listOf(
    ModelInfo("mistral-small-latest", "Mistral Small", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("codestral-latest", "Codestral (Code)", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("open-mistral-nemo", "Mistral Nemo", isFree = true, pricingLabel = "Free Tier")
)

val POPULAR_POLLINATIONS_MODELS = listOf(
    ModelInfo("openai", "GPT-4o Mini (Pollinations)", isFree = true, pricingLabel = "No Key Free"),
    ModelInfo("openai-large", "GPT-4o (Pollinations)", isFree = true, pricingLabel = "No Key Free"),
    ModelInfo("qwen-coder", "Qwen 2.5 Coder 32B", isFree = true, pricingLabel = "No Key Free"),
    ModelInfo("deepseek-reasoning", "DeepSeek R1", isFree = true, pricingLabel = "No Key Free"),
    ModelInfo("mistral", "Mistral Small", isFree = true, pricingLabel = "No Key Free"),
    ModelInfo("llama", "Llama 3.3 70B", isFree = true, pricingLabel = "No Key Free")
)

val POPULAR_GEMINI_MODELS = listOf(
    ModelInfo("gemini-2.5-flash", "Gemini 2.5 Flash", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("gemini-2.5-pro", "Gemini 2.5 Pro", isFree = true, pricingLabel = "Free Tier"),
    ModelInfo("gemini-2.0-flash", "Gemini 2.0 Flash", isFree = true, pricingLabel = "Free Tier")
)

fun popularModelsForProvider(providerId: String): List<ModelInfo> = when (providerId) {
    "huggingface" -> POPULAR_HUGGINGFACE_MODELS
    "groq" -> POPULAR_GROQ_MODELS
    "cerebras" -> POPULAR_CEREBRAS_MODELS
    "sambanova" -> POPULAR_SAMBANOVA_MODELS
    "nvidia" -> POPULAR_NVIDIA_MODELS
    "github" -> POPULAR_GITHUB_MODELS
    "mistral" -> POPULAR_MISTRAL_MODELS
    "pollinations" -> POPULAR_POLLINATIONS_MODELS
    "gemini" -> POPULAR_GEMINI_MODELS
    "ollama" -> POPULAR_OLLAMA_MODELS
    else -> POPULAR_FREE_MODELS
}

internal val FREE_TIER_PROVIDER_IDS = setOf(
    "huggingface", "groq", "gemini", "cerebras", "sambanova", "nvidia", "github", "mistral", "pollinations"
)

/** Built-in providers including Hugging Face and popular free-tier providers. */
object BuiltInProviders {
    val list = listOf(
        ProviderConfig(
            id = "openrouter",
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            defaultModel = "google/gemini-2.0-flash-exp:free",
            freeTierNote = "openrouter.ai/settings/keys • অনেকগুলো :free মডেল",
            apiKeyUrl = "https://openrouter.ai/settings/keys"
        ),
        ProviderConfig(
            id = "huggingface",
            name = "Hugging Face",
            baseUrl = "https://router.huggingface.co/v1",
            defaultModel = "Qwen/Qwen2.5-Coder-32B-Instruct",
            freeTierNote = "huggingface.co/settings/tokens • hf_ টোকেন ফ্রি",
            apiKeyUrl = "https://huggingface.co/settings/tokens"
        ),
        ProviderConfig(
            id = "groq",
            name = "Groq (Fast Free)",
            baseUrl = "https://api.groq.com/openai/v1",
            defaultModel = "llama-3.3-70b-versatile",
            freeTierNote = "console.groq.com/keys • সুপার-ফাস্ট ফ্রি API",
            apiKeyUrl = "https://console.groq.com/keys"
        ),
        ProviderConfig(
            id = "gemini",
            name = "Google Gemini",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
            defaultModel = "gemini-2.5-flash",
            freeTierNote = "aistudio.google.com/app/apikey • ফ্রি কোটা",
            apiKeyUrl = "https://aistudio.google.com/app/apikey"
        ),
        ProviderConfig(
            id = "pollinations",
            name = "Pollinations AI (Keyless)",
            baseUrl = "https://text.pollinations.ai/openai",
            defaultModel = "openai",
            requiresApiKey = false,
            freeTierNote = "API key ছাড়াই সরাসরি ফ্রি ব্যবহার করা যায়",
            apiKeyUrl = "https://enter.pollinations.ai/"
        ),
        ProviderConfig(
            id = "cerebras",
            name = "Cerebras (Free)",
            baseUrl = "https://api.cerebras.ai/v1",
            defaultModel = "llama-3.3-70b",
            freeTierNote = "cloud.cerebras.ai • ফ্রি হাই-স্পিড টোকেন",
            apiKeyUrl = "https://cloud.cerebras.ai/"
        ),
        ProviderConfig(
            id = "sambanova",
            name = "SambaNova Cloud (Free)",
            baseUrl = "https://api.sambanova.ai/v1",
            defaultModel = "Meta-Llama-3.3-70B-Instruct",
            freeTierNote = "cloud.sambanova.ai/apis • ফ্রি DeepSeek ও Llama",
            apiKeyUrl = "https://cloud.sambanova.ai/apis"
        ),
        ProviderConfig(
            id = "nvidia",
            name = "NVIDIA NIM (Free)",
            baseUrl = "https://integrate.api.nvidia.com/v1",
            defaultModel = "meta/llama-3.3-70b-instruct",
            freeTierNote = "build.nvidia.com • ফ্রি ডেভেলপার ক্রেডিট",
            apiKeyUrl = "https://build.nvidia.com/"
        ),
        ProviderConfig(
            id = "github",
            name = "GitHub Models (Free)",
            baseUrl = "https://models.inference.ai.azure.com",
            defaultModel = "gpt-4o-mini",
            freeTierNote = "github.com/settings/tokens • GitHub PAT দিয়ে ফ্রি",
            apiKeyUrl = "https://github.com/settings/tokens"
        ),
        ProviderConfig(
            id = "mistral",
            name = "Mistral AI (Free Tier)",
            baseUrl = "https://api.mistral.ai/v1",
            defaultModel = "mistral-small-latest",
            freeTierNote = "console.mistral.ai/api-keys • ফ্রি Experiment প্ল্যান",
            apiKeyUrl = "https://console.mistral.ai/api-keys"
        ),
        ProviderConfig(
            id = "deepseek",
            name = "DeepSeek",
            baseUrl = "https://api.deepseek.com/v1",
            defaultModel = "deepseek-chat",
            freeTierNote = "platform.deepseek.com/api_keys",
            apiKeyUrl = "https://platform.deepseek.com/api_keys"
        ),
        ProviderConfig(
            id = "openai",
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            defaultModel = "gpt-4o-mini",
            apiKeyUrl = "https://platform.openai.com/api-keys"
        ),
        ProviderConfig(
            id = "anthropic",
            name = "Anthropic",
            baseUrl = "https://api.anthropic.com",
            defaultModel = "claude-3-5-haiku-latest",
            needsAnthropicApi = true,
            apiKeyUrl = "https://console.anthropic.com/settings/keys"
        ),
        ProviderConfig(
            id = "ollama",
            name = "Ollama",
            baseUrl = DEFAULT_OLLAMA_BASE_URL,
            defaultModel = "qwen2.5-coder:7b",
            requiresApiKey = false,
            freeTierNote = "Local / LAN / Ollama Cloud • Key ঐচ্ছিক",
            apiKeyUrl = "https://ollama.com/settings/keys"
        )
    )

    fun allProviders(
        custom: List<ProviderConfig> = emptyList(),
        ollamaBaseUrl: String = DEFAULT_OLLAMA_BASE_URL
    ): List<ProviderConfig> {
        val cleanOllama = ollamaBaseUrl.trim().ifBlank { DEFAULT_OLLAMA_BASE_URL }.trimEnd('/')
        return (list + custom).map { p ->
            if (p.id == "ollama") p.copy(baseUrl = cleanOllama) else p
        }
    }

    fun byId(
        id: String,
        custom: List<ProviderConfig> = emptyList(),
        ollamaBaseUrl: String = DEFAULT_OLLAMA_BASE_URL
    ): ProviderConfig? = allProviders(custom, ollamaBaseUrl).find { it.id == id }
}

/**
 * Multi-key pool (PRD v0.3): many API keys for the same provider.
 * On a limit/rate-limit error the caller rotates to the next key.
 * Session/memory stays in the app, so the agent continues the same task.
 */
class ApiKeyPool(keys: List<String>) {
    private val cleanKeys = keys.filter { it.isNotBlank() }
    private var index = 0

    val size: Int get() = cleanKeys.size
    fun current(): String? = cleanKeys.getOrNull(index)
    fun hasKeys(): Boolean = cleanKeys.isNotEmpty()

    /** Move to the next key. Returns false when no more keys are left. */
    fun rotate(): Boolean {
        if (index + 1 < cleanKeys.size) {
            index++
            return true
        }
        return false
    }
}

private val gson = Gson()

private val sharedHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()
}

/** Fetches available models directly from the selected provider using the user's API key. */
object ModelFetcher {

    suspend fun fetchModels(provider: ProviderConfig, apiKey: String): List<ModelInfo> =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey.trim()
            val cleanBase = provider.baseUrl.trimEnd('/')
            when {
                provider.id == "ollama" -> fetchOllamaModels(provider, cleanKey)
                provider.id == "gemini" -> fetchGeminiModels(cleanKey)
                provider.needsAnthropicApi -> fetchAnthropicModels(cleanBase, cleanKey)
                else -> fetchOpenAiStyleModels(provider.id, cleanBase, cleanKey)
            }
        }

    private fun fetchOllamaModels(provider: ProviderConfig, apiKey: String): List<ModelInfo> {
        val rootBase = provider.ollamaRootUrl()
        val tagsReq = Request.Builder()
            .url("$rootBase/api/tags")
            .get()
        if (apiKey.isNotBlank()) {
            tagsReq.header("Authorization", "Bearer $apiKey")
        }
        val nativeResult = runCatching {
            sharedHttpClient.newCall(tagsReq.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw ApiLimitException(response.code, text)
                val root = gson.fromJson(text, JsonObject::class.java)
                val modelsArr = root?.getAsJsonArray("models") ?: return@use emptyList<ModelInfo>()
                val out = mutableListOf<ModelInfo>()
                for (el in modelsArr) {
                    if (!el.isJsonObject) continue
                    val obj = el.asJsonObject
                    val id = obj.get("name")?.takeIf { !it.isJsonNull }?.asString
                        ?: obj.get("model")?.takeIf { !it.isJsonNull }?.asString
                        ?: continue
                    val sizeBytes = obj.get("size")?.takeIf { !it.isJsonNull }?.asLong
                    val paramSize = obj.getAsJsonObject("details")
                        ?.get("parameter_size")
                        ?.takeIf { !it.isJsonNull }
                        ?.asString
                    val sizeText = sizeBytes?.let { bytes ->
                        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
                        if (gb >= 1.0) "${"%.1f".format(gb)} GB"
                        else "${(bytes / (1024L * 1024L)).coerceAtLeast(1)} MB"
                    }
                    val label = listOfNotNull(
                        "Local",
                        paramSize?.takeIf { it.isNotBlank() },
                        sizeText
                    ).joinToString(" • ")
                    out.add(
                        ModelInfo(
                            id = id,
                            name = id,
                            isFree = true,
                            pricingLabel = label
                        )
                    )
                }
                out.sortedBy { it.name.lowercase() }
            }
        }
        nativeResult.getOrNull()?.let { if (it.isNotEmpty()) return it }

        // Fallback to OpenAI-compatible /v1/models (also supports Ollama Cloud / reverse proxies)
        return fetchOpenAiStyleModels("ollama", provider.chatBaseUrl(), apiKey)
    }

    private fun fetchOpenAiStyleModels(
        providerId: String,
        baseUrl: String,
        apiKey: String
    ): List<ModelInfo> {
        val modelsUrl = if (providerId == "pollinations") {
            "https://text.pollinations.ai/models"
        } else {
            "$baseUrl/models"
        }
        val reqBuilder = Request.Builder()
            .url(modelsUrl)
            .get()
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $apiKey")
        }
        if (baseUrl.contains("openrouter", ignoreCase = true)) {
            reqBuilder.header("HTTP-Referer", "https://github.com/alamin126666/ayan-agent")
            reqBuilder.header("X-Title", "Ayan Agent")
        }
        sharedHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ApiLimitException(response.code, text)
            val parsedRoot = JsonParser.parseString(text)
            val data = when {
                parsedRoot.isJsonObject -> parsedRoot.asJsonObject.getAsJsonArray("data") ?: return popularModelsForProvider(providerId)
                parsedRoot.isJsonArray -> parsedRoot.asJsonArray
                else -> return popularModelsForProvider(providerId)
            }
            val out = mutableListOf<ModelInfo>()
            val isFreeTierProvider = providerId in FREE_TIER_PROVIDER_IDS
            for (el in data) {
                if (!el.isJsonObject) continue
                val obj = el.asJsonObject
                val id = obj.get("id")?.takeIf { !it.isJsonNull }?.asString
                    ?: obj.get("name")?.takeIf { !it.isJsonNull }?.asString
                    ?: continue
                val name = obj.get("friendly_name")?.takeIf { !it.isJsonNull }?.asString
                    ?: obj.get("name")?.takeIf { !it.isJsonNull }?.asString
                    ?: obj.get("description")?.takeIf { !it.isJsonNull }?.asString
                    ?: id
                val ctx = obj.get("context_length")?.takeIf { !it.isJsonNull }?.asInt

                // Exclude models known to have special agentic harness restrictions on OpenRouter
                if (id.contains("inkling-2-small", ignoreCase = true)) continue

                val pricingObj = obj.get("pricing")?.takeIf { it.isJsonObject }?.asJsonObject
                val promptPrice = pricingObj?.get("prompt")?.takeIf { !it.isJsonNull }?.asString?.toDoubleOrNull()
                val completionPrice = pricingObj?.get("completion")?.takeIf { !it.isJsonNull }?.asString?.toDoubleOrNull()

                val isFree = when {
                    providerId == "ollama" -> true
                    providerId == "pollinations" -> true
                    id.endsWith(":free", ignoreCase = true) || id.contains(":free") -> true
                    promptPrice != null && completionPrice != null ->
                        promptPrice == 0.0 && completionPrice == 0.0
                    isFreeTierProvider -> true
                    else -> false
                }
                val pricingLabel = when {
                    providerId == "ollama" -> "Local"
                    providerId == "pollinations" -> "No Key Free"
                    isFree && providerId == "huggingface" -> "HF Free"
                    isFree && isFreeTierProvider -> "Free Tier"
                    isFree -> "Free"
                    promptPrice != null && promptPrice > 0.0 -> {
                        val perM = promptPrice * 1_000_000.0
                        "$${"%.2f".format(perM)}/1M"
                    }
                    else -> "Paid"
                }
                out.add(ModelInfo(id = id, name = name, isFree = isFree, pricingLabel = pricingLabel, contextLength = ctx))
            }
            // Merge curated free recommendations for this provider if missing
            val existingIds = out.mapTo(HashSet()) { it.id }
            popularModelsForProvider(providerId).forEach { rec ->
                if (rec.id !in existingIds) {
                    out.add(rec)
                }
            }
            val popIds = popularModelsForProvider(providerId).mapTo(HashSet()) { it.id }
            return out.sortedWith(
                compareByDescending<ModelInfo> { it.id in popIds }
                    .thenByDescending { it.isFree }
                    .thenBy { it.name.lowercase() }
            )
        }
    }

    private fun fetchGeminiModels(apiKey: String): List<ModelInfo> {
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models?key=$encodedKey")
            .get()
            .build()
        sharedHttpClient.newCall(req).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ApiLimitException(response.code, text)
            val root = gson.fromJson(text, JsonObject::class.java)
            val models = root.getAsJsonArray("models") ?: return emptyList()
            val out = mutableListOf<ModelInfo>()
            for (el in models) {
                if (!el.isJsonObject) continue
                val obj = el.asJsonObject
                val methods = obj.getAsJsonArray("supportedGenerationMethods")
                    ?.mapNotNull { runCatching { it.asString }.getOrNull() }
                    .orEmpty()
                if (methods.isNotEmpty() && "generateContent" !in methods) continue
                val rawName = obj.get("name")?.takeIf { !it.isJsonNull }?.asString ?: continue
                val id = rawName.removePrefix("models/")
                val displayName = obj.get("displayName")?.takeIf { !it.isJsonNull }?.asString ?: id
                val ctx = obj.get("inputTokenLimit")?.takeIf { !it.isJsonNull }?.asInt
                // Gemini API offers a free tier for standard flash/pro models, while 2.5-pro / paid-tier quotas vary.
                val hasFreeTier = !id.contains("ultra", ignoreCase = true)
                out.add(
                    ModelInfo(
                        id = id,
                        name = displayName,
                        isFree = hasFreeTier,
                        pricingLabel = if (hasFreeTier) "Free tier" else "Paid",
                        contextLength = ctx
                    )
                )
            }
            return out.sortedBy { it.name.lowercase() }
        }
    }

    private fun fetchAnthropicModels(baseUrl: String, apiKey: String): List<ModelInfo> {
        val url = if (baseUrl.endsWith("/v1")) "$baseUrl/models" else "$baseUrl/v1/models"
        val req = Request.Builder()
            .url(url)
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .get()
            .build()
        sharedHttpClient.newCall(req).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ApiLimitException(response.code, text)
            val root = gson.fromJson(text, JsonObject::class.java)
            val data = root.getAsJsonArray("data") ?: return emptyList()
            val out = mutableListOf<ModelInfo>()
            for (el in data) {
                if (!el.isJsonObject) continue
                val obj = el.asJsonObject
                val id = obj.get("id")?.takeIf { !it.isJsonNull }?.asString ?: continue
                val name = obj.get("display_name")?.takeIf { !it.isJsonNull }?.asString ?: id
                out.add(ModelInfo(id = id, name = name, isFree = false, pricingLabel = "Paid"))
            }
            return out.sortedBy { it.name.lowercase() }
        }
    }
}

private fun formatMessageTextWithFiles(msg: ChatMessage): String {
    val fileParts = msg.attachments.filter { !it.isImage }
    val failedImages = msg.attachments.filter { it.isImage && it.base64Data.isNullOrBlank() }
    if (fileParts.isEmpty() && failedImages.isEmpty()) return msg.content
    return buildString {
        if (msg.content.isNotBlank()) {
            append(msg.content)
            append("\n\n")
        }
        fileParts.forEach { file ->
            append("[Attached file: ${file.name}]\n")
            val content = file.textContent
            if (!content.isNullOrEmpty()) {
                append("```\n")
                append(content)
                if (!content.endsWith("\n")) append("\n")
                append("```\n")
            } else {
                append("(Note: file content was empty or could not be decoded as UTF-8 text)\n")
            }
        }
        failedImages.forEach { img ->
            append("[Attached image: ${img.name} — failed to load image bytes]\n")
        }
    }.trim()
}

/** Minimal chat-completions client (OpenAI-compatible: OpenRouter, OpenAI, Gemini, custom). */
class OpenAiCompatibleClient(private val baseUrl: String) {

    private fun buildMessagesArray(messages: List<ChatMessage>): JsonArray {
        val msgArray = JsonArray()
        for (msg in messages) {
            val obj = JsonObject()
            obj.addProperty("role", msg.role)
            if (msg.role == "tool" && !msg.toolCallId.isNullOrBlank()) {
                obj.addProperty("tool_call_id", msg.toolCallId)
                obj.addProperty("content", msg.content)
                msgArray.add(obj)
                continue
            }
            if (msg.role == "assistant" && msg.toolCalls.isNotEmpty()) {
                if (msg.content.isNotBlank()) obj.addProperty("content", msg.content)
                else obj.add("content", com.google.gson.JsonNull.INSTANCE)
                val tcArr = JsonArray()
                for (tc in msg.toolCalls) {
                    tcArr.add(JsonObject().apply {
                        addProperty("id", tc.id)
                        addProperty("type", "function")
                        add("function", JsonObject().apply {
                            addProperty("name", tc.name)
                            addProperty("arguments", tc.argumentsJson.ifBlank { "{}" })
                        })
                    })
                }
                obj.add("tool_calls", tcArr)
                msgArray.add(obj)
                continue
            }
            val images = msg.attachments.filter { it.isImage && !it.base64Data.isNullOrBlank() }
            val textBody = formatMessageTextWithFiles(msg)
            if (images.isEmpty()) {
                obj.addProperty("content", textBody)
            } else {
                val parts = JsonArray()
                if (textBody.isNotBlank()) {
                    parts.add(JsonObject().apply {
                        addProperty("type", "text")
                        addProperty("text", textBody)
                    })
                }
                for (img in images) {
                    parts.add(JsonObject().apply {
                        addProperty("type", "image_url")
                        add("image_url", JsonObject().apply {
                            addProperty("url", "data:${img.mimeType};base64,${img.base64Data}")
                        })
                    })
                }
                obj.add("content", parts)
            }
            msgArray.add(obj)
        }
        return msgArray
    }

    private fun buildToolsArray(tools: List<AgentToolSpec>): JsonArray {
        val arr = JsonArray()
        for (tool in tools) {
            val schemaEl = runCatching { JsonParser.parseString(tool.parametersJsonSchema) }.getOrNull()
            arr.add(JsonObject().apply {
                addProperty("type", "function")
                add("function", JsonObject().apply {
                    addProperty("name", tool.name)
                    addProperty("description", tool.description)
                    if (schemaEl != null) add("parameters", schemaEl)
                })
            })
        }
        return arr
    }

    private fun buildRequest(
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        stream: Boolean,
        tools: List<AgentToolSpec> = emptyList()
    ): Request {
        val cleanBase = baseUrl.trimEnd('/')
        val lowModel = model.lowercase().substringAfterLast('/')
        val isReasoningModel = lowModel.startsWith("o1") ||
            lowModel.startsWith("o3") ||
            lowModel.startsWith("o4") ||
            lowModel.startsWith("gpt-5") ||
            lowModel.contains("-reasoner") ||
            lowModel.contains(":thinking")
        val bodyJson = JsonObject().apply {
            addProperty("model", model)
            add("messages", buildMessagesArray(messages))
            if (!isReasoningModel) {
                addProperty("temperature", 0.30)
            }
            if (stream) addProperty("stream", true)
            if (tools.isNotEmpty()) {
                add("tools", buildToolsArray(tools))
                addProperty("tool_choice", "auto")
            }
        }
        val reqBuilder = Request.Builder()
            .url("$cleanBase/chat/completions")
            .header("Content-Type", "application/json")
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $apiKey")
        }
        if (stream) reqBuilder.header("Accept", "text/event-stream")
        if (cleanBase.contains("openrouter", ignoreCase = true)) {
            reqBuilder.header("HTTP-Referer", "https://github.com/alamin126666/ayan-agent")
            reqBuilder.header("X-Title", "Ayan Agent")
        }
        return reqBuilder
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()
    }

    suspend fun chat(apiKey: String, model: String, messages: List<ChatMessage>): String =
        withContext(Dispatchers.IO) {
            val request = buildRequest(apiKey, model, messages, stream = false)
            sharedHttpClient.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw ApiLimitException(response.code, text)
                val obj = gson.fromJson(text, JsonObject::class.java)
                obj.getAsJsonArray("choices")
                    .get(0).asJsonObject
                    .getAsJsonObject("message")
                    .get("content").asString
            }
        }

    suspend fun chatStream(
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        onDelta: (String) -> Unit
    ): String = chatAgentTurnStream(apiKey, model, messages, emptyList(), onDelta).text

    suspend fun chatAgentTurnStream(
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        tools: List<AgentToolSpec>,
        onDelta: (String) -> Unit,
        onThinkingDelta: ((String) -> Unit)? = null
    ): ChatTurnResult = withContext(Dispatchers.IO) {
        try {
            executeOpenAiTurn(apiKey, model, messages, tools, onDelta, onThinkingDelta)
        } catch (e: ApiLimitException) {
            val toolUnsupported = tools.isNotEmpty() && e.code in listOf(400, 404, 422)
            if (toolUnsupported) {
                val stripped = messages.map { msg ->
                    when {
                        msg.role == "tool" -> ChatMessage("user", "<tool_result>\n${msg.content}\n</tool_result>")
                        msg.toolCalls.isNotEmpty() -> msg.copy(toolCalls = emptyList())
                        else -> msg
                    }
                }
                executeOpenAiTurn(apiKey, model, stripped, emptyList(), onDelta, onThinkingDelta)
            } else {
                throw e
            }
        }
    }

    private suspend fun executeOpenAiTurn(
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        tools: List<AgentToolSpec>,
        onDelta: (String) -> Unit,
        onThinkingDelta: ((String) -> Unit)? = null
    ): ChatTurnResult {
        val request = buildRequest(apiKey, model, messages, stream = true, tools = tools)
        val call = sharedHttpClient.newCall(request)
        val completionHandle = coroutineContext[Job]?.invokeOnCompletion {
            call.cancel()
        }
        return try {
            call.execute().use { response ->
                currentCoroutineContext().ensureActive()
                val body = response.body
                if (!response.isSuccessful) {
                    throw ApiLimitException(response.code, body?.string().orEmpty())
                }
                if (body == null) return@use ChatTurnResult("")
                val contentType = response.header("Content-Type").orEmpty()
                if (!contentType.contains("event-stream", ignoreCase = true)) {
                    val text = body.string()
                    val obj = gson.fromJson(text, JsonObject::class.java)
                    if (obj?.has("error") == true && !obj.get("error").isJsonNull) {
                        val errObj = obj.get("error")?.takeIf { it.isJsonObject }?.asJsonObject
                        val code = runCatching { errObj?.get("code")?.asInt }.getOrNull() ?: 502
                        throw ApiLimitException(code, text)
                    }
                    val msgObj = obj.getAsJsonArray("choices")?.get(0)?.asJsonObject?.getAsJsonObject("message")
                    val full = msgObj?.get("content")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                    val reasoning = (msgObj?.get("reasoning_content") ?: msgObj?.get("reasoning"))
                        ?.takeIf { !it.isJsonNull && it.isJsonPrimitive }
                        ?.asString.orEmpty()
                    if (reasoning.isNotEmpty()) onThinkingDelta?.invoke(reasoning)
                    if (full.isNotEmpty()) onDelta(full)
                    val parsedTools = parseToolCallsArray(msgObj?.getAsJsonArray("tool_calls"))
                    return@use ChatTurnResult(full, parsedTools, reasoning)
                }

                val acc = StringBuilder()
                val thinkingAcc = StringBuilder()
                val guard = StreamRepetitionGuard()
                val toolIds = mutableMapOf<Int, String>()
                val toolNames = mutableMapOf<Int, StringBuilder>()
                val toolArgs = mutableMapOf<Int, StringBuilder>()
                val source = body.source()

                while (!source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val payload = line.removePrefix("data:").trim()
                    if (payload.isEmpty() || payload == "[DONE]") {
                        if (payload == "[DONE]") break
                        continue
                    }
                    val chunkObj = runCatching { gson.fromJson(payload, JsonObject::class.java) }.getOrNull()
                        ?: continue
                    if (chunkObj.has("error") && !chunkObj.get("error").isJsonNull && acc.isEmpty()) {
                        val errObj = chunkObj.get("error")?.takeIf { it.isJsonObject }?.asJsonObject
                        val errCode = runCatching { errObj?.get("code")?.asInt }.getOrNull() ?: 502
                        throw ApiLimitException(errCode, payload)
                    }
                    val choices = chunkObj.getAsJsonArray("choices") ?: continue
                    if (choices.size() == 0) continue
                    val choice0 = choices.get(0).asJsonObject
                    val deltaObj = choice0.getAsJsonObject("delta")
                    val msgObj = choice0.getAsJsonObject("message")

                    val reasonDelta = (deltaObj?.get("reasoning_content")
                        ?: deltaObj?.get("reasoning")
                        ?: msgObj?.get("reasoning_content")
                        ?: msgObj?.get("reasoning"))
                        ?.takeIf { !it.isJsonNull && it.isJsonPrimitive }
                        ?.asString
                    if (!reasonDelta.isNullOrEmpty() && thinkingAcc.length < 24_000) {
                        thinkingAcc.append(reasonDelta)
                        onThinkingDelta?.invoke(reasonDelta)
                    }

                    val deltaText = deltaObj
                        ?.get("content")
                        ?.takeIf { !it.isJsonNull }
                        ?.asString
                        ?: msgObj
                            ?.get("content")
                            ?.takeIf { !it.isJsonNull }
                            ?.asString
                    if (!deltaText.isNullOrEmpty()) {
                        acc.append(deltaText)
                        if (guard.feed(deltaText)) {
                            runCatching { call.cancel() }
                            break
                        }
                        onDelta(deltaText)
                    }
                    val tcArray = deltaObj?.getAsJsonArray("tool_calls")
                        ?: msgObj?.getAsJsonArray("tool_calls")
                    if (tcArray != null) {
                        for (el in tcArray) {
                            if (!el.isJsonObject) continue
                            val tcObj = el.asJsonObject
                            val idx = runCatching { tcObj.get("index")?.asInt }.getOrNull() ?: 0
                            val id = tcObj.get("id")?.takeIf { !it.isJsonNull }?.asString
                            if (!id.isNullOrBlank()) toolIds[idx] = id
                            val fn = tcObj.getAsJsonObject("function")
                            val fnName = fn?.get("name")?.takeIf { !it.isJsonNull }?.asString
                            if (!fnName.isNullOrEmpty()) {
                                toolNames.getOrPut(idx) { StringBuilder() }.append(fnName)
                            }
                            val fnArgs = fn?.get("arguments")?.takeIf { !it.isJsonNull }?.asString
                            if (!fnArgs.isNullOrEmpty()) {
                                toolArgs.getOrPut(idx) { StringBuilder() }.append(fnArgs)
                            }
                        }
                    }
                }

                val assembledTools = toolNames.keys.sorted().mapNotNull { idx ->
                    val name = toolNames[idx]?.toString()?.trim().orEmpty()
                    if (name.isEmpty()) null
                    else AgentToolCall(
                        id = toolIds[idx] ?: "call_$idx",
                        name = name,
                        argumentsJson = toolArgs[idx]?.toString().orEmpty().ifBlank { "{}" }
                    )
                }
                ChatTurnResult(
                    text = guard.finalizeText(acc.toString()),
                    toolCalls = assembledTools,
                    thinkingText = thinkingAcc.toString()
                )
            }
        } catch (e: CancellationException) {
            call.cancel()
            throw e
        } finally {
            completionHandle?.dispose()
        }
    }

    private fun parseToolCallsArray(arr: JsonArray?): List<AgentToolCall> {
        if (arr == null) return emptyList()
        val out = mutableListOf<AgentToolCall>()
        arr.forEachIndexed { idx, el ->
            if (!el.isJsonObject) return@forEachIndexed
            val obj = el.asJsonObject
            val id = obj.get("id")?.takeIf { !it.isJsonNull }?.asString ?: "call_$idx"
            val fn = obj.getAsJsonObject("function")
            val name = fn?.get("name")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            val args = fn?.get("arguments")?.takeIf { !it.isJsonNull }?.asString ?: "{}"
            if (name.isNotBlank()) out.add(AgentToolCall(id, name, args))
        }
        return out
    }
}

/** Anthropic Messages API (different shape from OpenAI-compatible providers). */
class AnthropicClient {

    private fun buildRequest(
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        stream: Boolean,
        tools: List<AgentToolSpec> = emptyList()
    ): Request {
        val systemText = messages.filter { it.role == "system" }.joinToString("\n\n") { it.content }
        val nonSystem = messages.filter { it.role != "system" }
        val msgArray = JsonArray()
        for (msg in nonSystem) {
            val obj = JsonObject()
            when {
                msg.role == "tool" && !msg.toolCallId.isNullOrBlank() -> {
                    obj.addProperty("role", "user")
                    obj.add("content", JsonArray().apply {
                        add(JsonObject().apply {
                            addProperty("type", "tool_result")
                            addProperty("tool_use_id", msg.toolCallId)
                            addProperty("content", msg.content)
                        })
                    })
                }
                msg.role == "assistant" && msg.toolCalls.isNotEmpty() -> {
                    obj.addProperty("role", "assistant")
                    obj.add("content", JsonArray().apply {
                        if (msg.content.isNotBlank()) {
                            add(JsonObject().apply {
                                addProperty("type", "text")
                                addProperty("text", msg.content)
                            })
                        }
                        for (tc in msg.toolCalls) {
                            val inputObj = runCatching { JsonParser.parseString(tc.argumentsJson) }.getOrNull()
                                ?: JsonObject()
                            add(JsonObject().apply {
                                addProperty("type", "tool_use")
                                addProperty("id", tc.id)
                                addProperty("name", tc.name)
                                add("input", inputObj)
                            })
                        }
                    })
                }
                else -> {
                    obj.addProperty("role", if (msg.role == "assistant") "assistant" else "user")
                    val images = msg.attachments.filter { it.isImage && !it.base64Data.isNullOrBlank() }
                    val textBody = formatMessageTextWithFiles(msg)
                    if (images.isEmpty()) {
                        obj.addProperty("content", textBody)
                    } else {
                        val parts = JsonArray()
                        for (img in images) {
                            parts.add(JsonObject().apply {
                                addProperty("type", "image")
                                add("source", JsonObject().apply {
                                    addProperty("type", "base64")
                                    addProperty("media_type", img.mimeType)
                                    addProperty("data", img.base64Data)
                                })
                            })
                        }
                        if (textBody.isNotBlank()) {
                            parts.add(JsonObject().apply {
                                addProperty("type", "text")
                                addProperty("text", textBody)
                            })
                        }
                        obj.add("content", parts)
                    }
                }
            }
            msgArray.add(obj)
        }
        val bodyJson = JsonObject().apply {
            addProperty("model", model)
            addProperty("max_tokens", 4096)
            if (systemText.isNotBlank()) addProperty("system", systemText)
            add("messages", msgArray)
            if (stream) addProperty("stream", true)
            if (tools.isNotEmpty()) {
                val arr = JsonArray()
                for (tool in tools) {
                    val schemaEl = runCatching { JsonParser.parseString(tool.parametersJsonSchema) }.getOrNull()
                    arr.add(JsonObject().apply {
                        addProperty("name", tool.name)
                        addProperty("description", tool.description)
                        if (schemaEl != null) add("input_schema", schemaEl)
                    })
                }
                add("tools", arr)
            }
        }
        val reqBuilder = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("Content-Type", "application/json")
        if (stream) reqBuilder.header("Accept", "text/event-stream")
        return reqBuilder
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()
    }

    suspend fun chat(apiKey: String, model: String, messages: List<ChatMessage>): String =
        withContext(Dispatchers.IO) {
            val request = buildRequest(apiKey, model, messages, stream = false)
            sharedHttpClient.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw ApiLimitException(response.code, text)
                val obj = gson.fromJson(text, JsonObject::class.java)
                obj.getAsJsonArray("content")
                    .get(0).asJsonObject
                    .get("text").asString
            }
        }

    suspend fun chatStream(
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        onDelta: (String) -> Unit
    ): String = chatAgentTurnStream(apiKey, model, messages, emptyList(), onDelta).text

    suspend fun chatAgentTurnStream(
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        tools: List<AgentToolSpec>,
        onDelta: (String) -> Unit,
        onThinkingDelta: ((String) -> Unit)? = null
    ): ChatTurnResult = withContext(Dispatchers.IO) {
        val request = buildRequest(apiKey, model, messages, stream = true, tools = tools)
        val call = sharedHttpClient.newCall(request)
        val completionHandle = coroutineContext[Job]?.invokeOnCompletion {
            call.cancel()
        }
        try {
            call.execute().use { response ->
                currentCoroutineContext().ensureActive()
                val body = response.body
                if (!response.isSuccessful) {
                    throw ApiLimitException(response.code, body?.string().orEmpty())
                }
                if (body == null) return@withContext ChatTurnResult("")
                val contentType = response.header("Content-Type").orEmpty()
                if (!contentType.contains("event-stream", ignoreCase = true)) {
                    val text = body.string()
                    val obj = gson.fromJson(text, JsonObject::class.java)
                    val contentArr = obj.getAsJsonArray("content")
                    val sb = StringBuilder()
                    val thinkSb = StringBuilder()
                    val toolList = mutableListOf<AgentToolCall>()
                    contentArr?.forEachIndexed { idx, el ->
                        if (!el.isJsonObject) return@forEachIndexed
                        val block = el.asJsonObject
                        when (block.get("type")?.asString) {
                            "thinking" -> thinkSb.append(block.get("thinking")?.asString.orEmpty())
                            "text" -> sb.append(block.get("text")?.asString.orEmpty())
                            "tool_use" -> {
                                val id = block.get("id")?.asString ?: "tool_$idx"
                                val name = block.get("name")?.asString.orEmpty()
                                val input = block.get("input")?.toString() ?: "{}"
                                if (name.isNotBlank()) toolList.add(AgentToolCall(id, name, input))
                            }
                        }
                    }
                    val fullThink = thinkSb.toString()
                    if (fullThink.isNotEmpty()) onThinkingDelta?.invoke(fullThink)
                    val full = sb.toString()
                    if (full.isNotEmpty()) onDelta(full)
                    return@withContext ChatTurnResult(full, toolList, fullThink)
                }

                val acc = StringBuilder()
                val thinkingAcc = StringBuilder()
                val guard = StreamRepetitionGuard()
                val toolIds = mutableMapOf<Int, String>()
                val toolNames = mutableMapOf<Int, String>()
                val toolArgs = mutableMapOf<Int, StringBuilder>()
                val source = body.source()

                while (!source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val payload = line.removePrefix("data:").trim()
                    if (payload.isEmpty()) continue
                    val chunkObj = runCatching { gson.fromJson(payload, JsonObject::class.java) }.getOrNull()
                        ?: continue
                    val type = chunkObj.get("type")?.takeIf { !it.isJsonNull }?.asString
                    if (type == "message_stop") break
                    if (type == "content_block_start") {
                        val idx = runCatching { chunkObj.get("index")?.asInt }.getOrNull() ?: 0
                        val cb = chunkObj.getAsJsonObject("content_block")
                        if (cb?.get("type")?.asString == "tool_use") {
                            toolIds[idx] = cb.get("id")?.asString ?: "tool_$idx"
                            toolNames[idx] = cb.get("name")?.asString.orEmpty()
                            toolArgs.getOrPut(idx) { StringBuilder() }
                        }
                    } else if (type == "content_block_delta") {
                        val idx = runCatching { chunkObj.get("index")?.asInt }.getOrNull() ?: 0
                        val deltaObj = chunkObj.getAsJsonObject("delta")
                        val dType = deltaObj?.get("type")?.asString
                        when (dType) {
                            "input_json_delta" -> {
                                val partial = deltaObj.get("partial_json")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                                toolArgs.getOrPut(idx) { StringBuilder() }.append(partial)
                            }
                            "thinking_delta" -> {
                                val partialThink = deltaObj.get("thinking")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                                if (partialThink.isNotEmpty() && thinkingAcc.length < 24_000) {
                                    thinkingAcc.append(partialThink)
                                    onThinkingDelta?.invoke(partialThink)
                                }
                            }
                            else -> {
                                val deltaText = deltaObj
                                    ?.get("text")
                                    ?.takeIf { !it.isJsonNull }
                                    ?.asString
                                if (!deltaText.isNullOrEmpty()) {
                                    acc.append(deltaText)
                                    if (guard.feed(deltaText)) {
                                        runCatching { call.cancel() }
                                        break
                                    }
                                    onDelta(deltaText)
                                }
                            }
                        }
                    }
                }
                val toolList = toolNames.keys.sorted().mapNotNull { idx ->
                    val name = toolNames[idx].orEmpty()
                    if (name.isBlank()) null
                    else AgentToolCall(
                        id = toolIds[idx] ?: "tool_$idx",
                        name = name,
                        argumentsJson = toolArgs[idx]?.toString().orEmpty().ifBlank { "{}" }
                    )
                }
                ChatTurnResult(
                    text = guard.finalizeText(acc.toString()),
                    toolCalls = toolList,
                    thinkingText = thinkingAcc.toString()
                )
            }
        } catch (e: CancellationException) {
            call.cancel()
            throw e
        } finally {
            completionHandle?.dispose()
        }
    }
}

/** Thrown on HTTP errors; code 429 / 402 means "limit hit — rotate to next key". */
class ApiLimitException(val code: Int, val body: String) :
    Exception("Provider error $code: $body")

fun isLimitError(e: Exception): Boolean {
    val api = e as? ApiLimitException ?: return false
    if (api.code in listOf(429, 402, 403)) return true
    val lower = api.body.lowercase()
    return "rate limit" in lower || "too many requests" in lower || "quota" in lower || "insufficient credits" in lower
}

fun isTransientServerError(e: Exception): Boolean {
    if (e is kotlinx.coroutines.CancellationException) return false
    val api = e as? ApiLimitException
    if (api != null) return api.code in listOf(500, 502, 503, 504, 520, 522, 524)
    return e is java.net.SocketTimeoutException || e is java.io.InterruptedIOException
}

/**
 * Formats raw provider error payloads into clear, human-readable Bengali/English advice
 * so users aren't left staring at raw JSON brackets.
 */
fun parseProviderErrorMessage(code: Int, rawBody: String): String {
    var rawMsg: String? = null
    var metaRaw: String? = null
    runCatching {
        val root = gson.fromJson(rawBody, JsonObject::class.java)
        val errObj = root.getAsJsonObject("error")
        rawMsg = errObj?.get("message")?.takeIf { !it.isJsonNull }?.asString
        val meta = errObj?.getAsJsonObject("metadata")
        metaRaw = meta?.get("raw")?.takeIf { !it.isJsonNull }?.asString
    }

    val extracted = metaRaw ?: rawMsg ?: rawBody

    return when (code) {
        429 -> buildString {
            append("রেট লিমিট (Rate Limit 429):\n")
            append(extracted)
            append("\n\nসমাধান: এই মডেলটির আপস্ট্রিম রিকোয়েস্ট লিমিট সাময়িকভাবে শেষ হয়েছে। অনুগ্রহ করে নিচের ড্রপডাউন থেকে অন্য কোনো নির্ভরযোগ্য ফ্রি মডেল সিলেক্ট করুন:\n")
            append("• google/gemini-2.0-flash-exp:free\n")
            append("• meta-llama/llama-3.3-70b-instruct:free\n")
            append("• deepseek/deepseek-r1:free\n")
            append("• qwen/qwen-2.5-coder-32b-instruct:free")
        }
        403 -> buildString {
            if (extracted.contains("agentic harness", ignoreCase = true) || extracted.contains("not available", ignoreCase = true)) {
                append("মডেল সীমাবদ্ধতা (Restricted Endpoint 403):\n")
                append("এই মডেলটি OpenRouter-এর সাধারণ ফ্রি রিকোয়েস্টে সীমাবদ্ধ।\n\n")
                append("সমাধান: নিচের ড্রপডাউন থেকে যেকোনো ওপেন ও নির্ভরযোগ্য ফ্রি মডেল সিলেক্ট করুন:\n")
                append("• google/gemini-2.0-flash-exp:free\n")
                append("• meta-llama/llama-3.3-70b-instruct:free\n")
                append("• deepseek/deepseek-r1:free\n")
                append("• qwen/qwen-2.5-coder-32b-instruct:free")
            } else {
                append("অ্যাক্সেস অনুমতি নেই (Forbidden 403):\n")
                append(extracted)
                append("\n\nসমাধান: মডেলটি পরিবর্তন করুন বা সঠিক পারমিশনযুক্ত API Key ব্যবহার করুন।")
            }
        }
        401 -> "Authentication Error (401):\nAPI Key সঠিক নয় বা মেয়াদোত্তীর্ণ। অনুগ্রহ করে Settings থেকে সঠিক API Key যোগ করুন।"
        402 -> "Insufficient Balance (402):\nএকাউন্টে প্রয়োজনীয় ক্রেডিট বা ব্যালেন্স নেই। ফ্রি মডেল নির্বাচন করুন অথবা একাউন্ট টপ-আপ করুন।"
        else -> "Provider Error ($code):\n$extracted"
    }
}
