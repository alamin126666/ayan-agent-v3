package com.ayan.agent.data.provider

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ayan.agent.MainActivity
import com.ayan.agent.R
import com.ayan.agent.data.SettingsStore
import com.google.gson.Gson
import com.google.gson.JsonObject
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

sealed class OllamaConnectStage {
    data object Idle : OllamaConnectStage()
    data class Probing(val targetUrl: String) : OllamaConnectStage()
    data class WaitingInChrome(
        val chromeUrl: String,
        val isCloudKeyFlow: Boolean,
        val targetServerUrl: String
    ) : OllamaConnectStage()
    data class Connected(
        val accountLabel: String,
        val modelCount: Int,
        val serverUrl: String
    ) : OllamaConnectStage()
    data class Failed(val message: String) : OllamaConnectStage()
}

/**
 * Handles one-tap Ollama authentication & connection:
 * 1. Probes local/LAN Ollama `/api/me` and `/api/tags`.
 * 2. If Ollama daemon requires sign-in (`401` + `signin_url`), immediately opens Chrome to `signin_url`,
 *    polls `/api/me` in the background, brings the user straight back into the app on success,
 *    and automatically fetches all available models.
 * 3. If no local daemon is running (or Ollama Cloud `https://ollama.com` is selected), opens Chrome
 *    to `https://ollama.com/settings/keys` and verifies the copied/entered key on return, fetching
 *    Cloud models automatically.
 */
object OllamaConnector {

    private const val OLLAMA_CLOUD_BASE = "https://ollama.com"
    private const val OLLAMA_CLOUD_KEYS_URL = "https://ollama.com/settings/keys"
    private const val CHANNEL_ID = "ayan_ollama_connect"
    private const val NOTIF_ID = 4205

    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val _stage = MutableStateFlow<OllamaConnectStage>(OllamaConnectStage.Idle)
    val stage: StateFlow<OllamaConnectStage> = _stage.asStateFlow()

    private var activeConnectJob: Job? = null

    fun resetErrorOrIdle() {
        if (_stage.value is OllamaConnectStage.Failed) {
            _stage.value = OllamaConnectStage.Idle
        }
    }

    fun cancelConnect() {
        activeConnectJob?.cancel()
        activeConnectJob = null
        _stage.value = OllamaConnectStage.Idle
    }

    suspend fun disconnect(context: Context) {
        activeConnectJob?.cancel()
        activeConnectJob = null
        val store = SettingsStore(context.applicationContext)
        store.setOllamaConnectionState(connected = false, accountLabel = "")
        _stage.value = OllamaConnectStage.Idle
    }

    fun startConnect(context: Context, configuredUrl: String? = null) {
        val appContext = context.applicationContext
        activeConnectJob?.cancel()
        activeConnectJob = scope.launch {
            runConnectFlow(appContext, configuredUrl)
        }
    }

    /**
     * Called when the Activity resumes (e.g. returning from Chrome) to detect a newly copied
     * Ollama Cloud API key in the clipboard or re-check daemon `/api/me`.
     */
    fun onAppResumed(context: Context) {
        val cur = _stage.value
        if (cur !is OllamaConnectStage.WaitingInChrome) return
        val appContext = context.applicationContext
        scope.launch {
            if (cur.isCloudKeyFlow) {
                val clipText = readClipboardToken(context)
                if (!clipText.isNullOrBlank()) {
                    verifyAndConnectCloudKey(appContext, clipText, bringBack = false)
                }
            } else {
                // Re-probe daemon immediately upon returning from Chrome
                val store = SettingsStore(appContext)
                val existingKey = store.apiKeysMap.first()["ollama"]?.firstOrNull().orEmpty()
                val probe = withContext(Dispatchers.IO) { probeDaemonMe(cur.targetServerUrl, existingKey) }
                if (probe is DaemonMeResult.Authenticated) {
                    finalizeConnected(
                        appContext = appContext,
                        serverUrl = cur.targetServerUrl,
                        apiKey = existingKey,
                        accountLabel = probe.label,
                        bringBack = false
                    )
                }
            }
        }
    }

    suspend fun verifyAndConnectCloudKey(
        context: Context,
        rawKey: String,
        bringBack: Boolean = false
    ): Boolean {
        val cleanKey = rawKey.trim()
        if (cleanKey.isBlank()) return false
        val appContext = context.applicationContext
        val store = SettingsStore(appContext)

        _stage.value = OllamaConnectStage.Probing(OLLAMA_CLOUD_BASE)
        return try {
            val cloudProvider = ProviderConfig(
                id = "ollama",
                name = "Ollama",
                baseUrl = OLLAMA_CLOUD_BASE,
                defaultModel = "qwen2.5-coder:7b",
                requiresApiKey = false
            )
            val models = ModelFetcher.fetchModels(cloudProvider, cleanKey)
            saveOllamaApiKey(store, cleanKey)
            store.setOllamaBaseUrl(OLLAMA_CLOUD_BASE)
            store.setProviderId("ollama")
            store.saveFetchedModels("ollama", models)
            store.setOllamaConnectionState(connected = true, accountLabel = "Ollama Cloud")
            _stage.value = OllamaConnectStage.Connected(
                accountLabel = "Ollama Cloud",
                modelCount = models.size,
                serverUrl = OLLAMA_CLOUD_BASE
            )
            if (bringBack) {
                bringAppToForeground(appContext, "Ollama Cloud")
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _stage.value = OllamaConnectStage.Failed(
                "Ollama Cloud key যাচাই করা যায়নি: ${e.message ?: "Invalid key"}"
            )
            false
        }
    }

    private suspend fun runConnectFlow(appContext: Context, configuredUrl: String?) {
        val store = SettingsStore(appContext)
        val targetUrl = (configuredUrl ?: store.ollamaBaseUrl.first())
            .trim()
            .ifBlank { DEFAULT_OLLAMA_BASE_URL }
            .trimEnd('/')
        val existingKey = store.apiKeysMap.first()["ollama"]?.firstOrNull().orEmpty()

        _stage.value = OllamaConnectStage.Probing(targetUrl)

        val isExplicitCloud = targetUrl.contains("ollama.com", ignoreCase = true)
        if (isExplicitCloud) {
            if (existingKey.isNotBlank()) {
                val ok = verifyAndConnectCloudKey(appContext, existingKey, bringBack = false)
                if (ok) return
            }
            launchChromeAndAwaitCloudKey(appContext)
            return
        }

        // Probe local / LAN Ollama daemon
        val meResult = withContext(Dispatchers.IO) { probeDaemonMe(targetUrl, existingKey) }
        when (meResult) {
            is DaemonMeResult.Authenticated -> {
                finalizeConnected(
                    appContext = appContext,
                    serverUrl = targetUrl,
                    apiKey = existingKey,
                    accountLabel = meResult.label,
                    bringBack = false
                )
            }
            is DaemonMeResult.NeedsBrowserSignin -> {
                val signinUrl = meResult.signinUrl
                _stage.value = OllamaConnectStage.WaitingInChrome(
                    chromeUrl = signinUrl,
                    isCloudKeyFlow = false,
                    targetServerUrl = targetUrl
                )
                openUrlInChrome(appContext, signinUrl)
                pollDaemonUntilSignedIn(appContext, targetUrl, existingKey)
            }
            DaemonMeResult.NoMeEndpoint -> {
                // Older local Ollama without /api/me — verify /api/tags directly
                val ok = runCatching {
                    val provider = BuiltInProviders.byId("ollama", ollamaBaseUrl = targetUrl)!!
                    val models = ModelFetcher.fetchModels(provider, existingKey)
                    store.setOllamaBaseUrl(targetUrl)
                    store.setProviderId("ollama")
                    store.saveFetchedModels("ollama", models)
                    store.setOllamaConnectionState(connected = true, accountLabel = "Local Ollama")
                    _stage.value = OllamaConnectStage.Connected(
                        accountLabel = "Local Ollama",
                        modelCount = models.size,
                        serverUrl = targetUrl
                    )
                }.isSuccess
                if (!ok) {
                    _stage.value = OllamaConnectStage.Failed(
                        "Ollama সার্ভার ($targetUrl) সাড়া দিচ্ছে না।"
                    )
                }
            }
            is DaemonMeResult.Unreachable -> {
                // Local server isn't running on phone — check if existing cloud key works, else open Chrome for Ollama Cloud connect
                if (existingKey.isNotBlank()) {
                    val cloudOk = verifyAndConnectCloudKey(appContext, existingKey, bringBack = false)
                    if (cloudOk) return
                }
                launchChromeAndAwaitCloudKey(appContext)
            }
        }
    }

    private fun launchChromeAndAwaitCloudKey(appContext: Context) {
        _stage.value = OllamaConnectStage.WaitingInChrome(
            chromeUrl = OLLAMA_CLOUD_KEYS_URL,
            isCloudKeyFlow = true,
            targetServerUrl = OLLAMA_CLOUD_BASE
        )
        openUrlInChrome(appContext, OLLAMA_CLOUD_KEYS_URL)
    }

    private suspend fun pollDaemonUntilSignedIn(
        appContext: Context,
        serverUrl: String,
        apiKey: String
    ) {
        val maxAttempts = 150 // ~3 minutes
        for (attempt in 0 until maxAttempts) {
            if (!scope.isActive) return
            if (_stage.value !is OllamaConnectStage.WaitingInChrome) return
            delay(1200L)
            val probe = withContext(Dispatchers.IO) { probeDaemonMe(serverUrl, apiKey) }
            if (probe is DaemonMeResult.Authenticated) {
                finalizeConnected(
                    appContext = appContext,
                    serverUrl = serverUrl,
                    apiKey = apiKey,
                    accountLabel = probe.label,
                    bringBack = true
                )
                return
            }
        }
        if (_stage.value is OllamaConnectStage.WaitingInChrome) {
            _stage.value = OllamaConnectStage.Failed(
                "সময় শেষ হয়েছে। Chrome-এ অনুমোদন শেষ করে আবার Connect চাপুন।"
            )
        }
    }

    private suspend fun finalizeConnected(
        appContext: Context,
        serverUrl: String,
        apiKey: String,
        accountLabel: String,
        bringBack: Boolean
    ) {
        val store = SettingsStore(appContext)
        val provider = BuiltInProviders.byId("ollama", ollamaBaseUrl = serverUrl)
            ?: ProviderConfig("ollama", "Ollama", serverUrl, "qwen2.5-coder:7b", requiresApiKey = false)
        val models = runCatching { ModelFetcher.fetchModels(provider, apiKey) }.getOrDefault(emptyList())

        store.setOllamaBaseUrl(serverUrl)
        store.setProviderId("ollama")
        if (models.isNotEmpty()) {
            store.saveFetchedModels("ollama", models)
        }
        store.setOllamaConnectionState(connected = true, accountLabel = accountLabel)

        _stage.value = OllamaConnectStage.Connected(
            accountLabel = accountLabel,
            modelCount = models.size,
            serverUrl = serverUrl
        )
        if (bringBack) {
            bringAppToForeground(appContext, accountLabel)
        }
    }

    private sealed class DaemonMeResult {
        data class Authenticated(val label: String) : DaemonMeResult()
        data class NeedsBrowserSignin(val signinUrl: String) : DaemonMeResult()
        data object NoMeEndpoint : DaemonMeResult()
        data class Unreachable(val reason: String) : DaemonMeResult()
    }

    private fun probeDaemonMe(serverUrl: String, apiKey: String): DaemonMeResult {
        val root = serverUrl.trim().trimEnd('/').removeSuffix("/v1").removeSuffix("/api").trimEnd('/')
        val reqBuilder = Request.Builder()
            .url("$root/api/me")
            .post("{}".toRequestBody("application/json".toMediaType()))
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $apiKey")
        }
        return try {
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                when (resp.code) {
                    in 200..299 -> {
                        val obj = runCatching { gson.fromJson(body, JsonObject::class.java) }.getOrNull()
                        val email = obj?.get("email")?.takeIf { !it.isJsonNull }?.asString
                        val name = obj?.get("name")?.takeIf { !it.isJsonNull }?.asString
                        val label = listOfNotNull(name, email).firstOrNull()?.takeIf { it.isNotBlank() }
                            ?: "Ollama Connected"
                        DaemonMeResult.Authenticated(label)
                    }
                    401 -> {
                        val obj = runCatching { gson.fromJson(body, JsonObject::class.java) }.getOrNull()
                        val signinUrl = obj?.get("signin_url")?.takeIf { !it.isJsonNull }?.asString
                            ?: extractFirstUrl(body)
                        if (!signinUrl.isNullOrBlank()) {
                            DaemonMeResult.NeedsBrowserSignin(signinUrl)
                        } else {
                            DaemonMeResult.Unreachable("Unauthorized")
                        }
                    }
                    404, 405 -> DaemonMeResult.NoMeEndpoint
                    else -> DaemonMeResult.Unreachable("HTTP ${resp.code}")
                }
            }
        } catch (e: Exception) {
            DaemonMeResult.Unreachable(e.message ?: "Unreachable")
        }
    }

    private fun extractFirstUrl(raw: String): String? {
        val match = Regex("""https?://[^\s"'<>]+""").find(raw) ?: return null
        return match.value
    }

    /**
     * Opens the URL directly in Google Chrome when available, falling back to the default browser.
     */
    fun openUrlInChrome(context: Context, url: String) {
        val uri = Uri.parse(url)
        val chromeIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.android.chrome")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedChrome = runCatching {
            context.startActivity(chromeIntent)
            true
        }.getOrDefault(false)

        if (!launchedChrome) {
            val fallbackIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallbackIntent) }
        }
    }

    /**
     * Automatically returns the user to Ayan Agent from Chrome on auth completion and also posts
     * a quick-return notification in case the OS restricts background activity starts.
     */
    fun bringAppToForeground(context: Context, accountLabel: String) {
        val appContext = context.applicationContext
        val returnIntent = Intent(appContext, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OLLAMA_CONNECTED, true)
            putExtra(MainActivity.EXTRA_OLLAMA_ACCOUNT, accountLabel)
        }
        runCatching { appContext.startActivity(returnIntent) }

        postConnectedNotification(appContext, accountLabel, returnIntent)
    }

    private fun postConnectedNotification(
        appContext: Context,
        accountLabel: String,
        tapIntent: Intent
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Ollama Connection",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Ollama সংযোগ সম্পন্ন হলে অ্যাপে ফেরার নোটিফিকেশন"
            }
            nm.createNotificationChannel(ch)
        }
        val pi = PendingIntent.getActivity(
            appContext,
            NOTIF_ID,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.app_icon)
            .setContentTitle("Ollama সংযুক্ত হয়েছে ($accountLabel)")
            .setContentText("মডেল লোড হয়েছে — ব্যবহার করতে ট্যাপ করুন")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { nm.notify(NOTIF_ID, notif) }
    }

    private fun readClipboardToken(context: Context): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = runCatching { cm.primaryClip }.getOrNull() ?: return null
        if (clip.itemCount <= 0) return null
        val text = clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        // Only treat single-line API-key-like tokens as candidates (never URLs or prose)
        if (text.length !in 20..180) return null
        if (text.contains(' ') || text.contains('\n') || text.startsWith("http", ignoreCase = true)) {
            return null
        }
        return text
    }

    private suspend fun saveOllamaApiKey(store: SettingsStore, cleanKey: String) {
        val currentMap = store.apiKeysMap.first().toMutableMap()
        val existingList = currentMap["ollama"].orEmpty().toMutableList()
        if (cleanKey !in existingList) {
            existingList.add(0, cleanKey)
        }
        currentMap["ollama"] = existingList
        store.setApiKeysJson(gson.toJson(currentMap))
    }
}
