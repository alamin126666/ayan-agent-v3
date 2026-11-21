package com.ayan.agent.data.github

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ayan.agent.BuildConfig
import com.ayan.agent.MainActivity
import com.ayan.agent.R
import com.ayan.agent.data.SettingsStore
import com.google.gson.Gson
import com.google.gson.JsonObject
import java.net.URLEncoder
import java.util.UUID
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
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

sealed class GitHubConnectStage {
    data object Idle : GitHubConnectStage()
    data object NeedsOAuthSetup : GitHubConnectStage()
    data object RequestingCode : GitHubConnectStage()
    data class AuthorizingInBrowser(
        val authUrl: String
    ) : GitHubConnectStage()
    data class WaitingDeviceAuth(
        val userCode: String,
        val verificationUri: String,
        val expiresInSec: Int
    ) : GitHubConnectStage()
    data class WaitingBrowserToken(
        val authUrl: String
    ) : GitHubConnectStage()
    data object Verifying : GitHubConnectStage()
    data class Connected(
        val account: GitHubAccount,
        val repoCount: Int
    ) : GitHubConnectStage()
    data class Failed(val message: String) : GitHubConnectStage()
}

data class GitHubDeviceCodeResponse(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val verificationUriComplete: String?,
    val expiresIn: Int,
    val interval: Int
)

sealed class GitHubTokenPollResult {
    data class Success(val accessToken: String) : GitHubTokenPollResult()
    data object Pending : GitHubTokenPollResult()
    data class SlowDown(val newIntervalSec: Int?) : GitHubTokenPollResult()
    data class Error(val code: String, val description: String) : GitHubTokenPollResult()
}

/**
 * Handles direct GitHub OAuth authorization cleanly separated from manual PAT token generation:
 * - Web OAuth Authorization Code Flow (`github.com/login/oauth/authorize` -> `ayanagent://github-callback`)
 *   when both OAuth Client ID & Client Secret are configured (identical to Render/Railway 1-tap OAuth).
 * - OAuth Device Flow (`github.com/login/device`) when only Client ID is configured, auto-returning
 *   to the app on approval.
 * - Never opens `/settings/tokens/new` from [startDirectAuthorize]; manual PAT flow stays isolated
 *   under [launchQuickTokenAuthorize] & [connectWithManualToken].
 */
object GitHubConnector {

    const val OAUTH_REDIRECT_URI = "ayanagent://github-callback"
    const val OAUTH_AUTHORIZE_URL = "https://github.com/login/oauth/authorize"
    const val GITHUB_PAT_AUTHORIZE_URL =
        "https://github.com/settings/tokens/new?description=Ayan%20Agent&scopes=repo,read:user,workflow"
    const val GITHUB_CREATE_OAUTH_APP_URL =
        "https://github.com/settings/applications/new?oauth_application%5Bname%5D=Ayan%20Agent&oauth_application%5Burl%5D=https://github.com&oauth_application%5Bcallback_url%5D=ayanagent://github-callback"
    private const val DEVICE_CODE_URL = "https://github.com/login/device/code"
    private const val ACCESS_TOKEN_URL = "https://github.com/login/oauth/access_token"
    private const val OAUTH_SCOPES = "repo read:user workflow"
    private const val CHANNEL_ID = "ayan_github_connect"
    private const val NOTIF_ID = 4209

    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val _stage = MutableStateFlow<GitHubConnectStage>(GitHubConnectStage.Idle)
    val stage: StateFlow<GitHubConnectStage> = _stage.asStateFlow()

    private var activeConnectJob: Job? = null
    private var lastAutoTriedToken: String? = null
    private var pendingOAuthState: String? = null
    private var pendingOAuthClientId: String? = null
    private var pendingOAuthClientSecret: String? = null

    fun buildConfigOauthClientId(): String {
        val raw = BuildConfig.GITHUB_OAUTH_CLIENT_ID.trim().trim('"').trim()
        return if (raw.isBlank() || raw.startsWith("YOUR_GITHUB_OAUTH")) "" else raw
    }

    fun buildConfigOauthClientSecret(): String {
        val raw = BuildConfig.GITHUB_OAUTH_CLIENT_SECRET.trim().trim('"').trim()
        return if (raw.isBlank() || raw.startsWith("YOUR_GITHUB_OAUTH")) "" else raw
    }

    fun hasBundledOAuthClient(): Boolean = buildConfigOauthClientId().isNotBlank()

    fun hasBundledWebOAuth(): Boolean =
        buildConfigOauthClientId().isNotBlank() && buildConfigOauthClientSecret().isNotBlank()

    fun buildWebAuthorizeUrl(clientId: String, state: String): String {
        val enc = { value: String -> URLEncoder.encode(value, Charsets.UTF_8.name()) }
        return "$OAUTH_AUTHORIZE_URL" +
            "?client_id=${enc(clientId.trim())}" +
            "&redirect_uri=${enc(OAUTH_REDIRECT_URI)}" +
            "&scope=${enc(OAUTH_SCOPES)}" +
            "&state=${enc(state)}"
    }

    fun resetStage() {
        activeConnectJob?.cancel()
        activeConnectJob = null
        pendingOAuthState = null
        pendingOAuthClientId = null
        pendingOAuthClientSecret = null
        _stage.value = GitHubConnectStage.Idle
    }

    fun clearErrorOrConnected() {
        val cur = _stage.value
        if (cur is GitHubConnectStage.Failed || cur is GitHubConnectStage.Connected) {
            _stage.value = GitHubConnectStage.Idle
        }
    }

    /**
     * Initiates true GitHub OAuth Authorize (Render/Railway style) without ever opening
     * Personal Access Token generation.
     * - Client ID + Secret configured -> Direct browser OAuth redirect (`ayanagent://github-callback`)
     * - Client ID only -> Device OAuth Flow with automatic background polling & app return
     * - Neither configured -> Emits [GitHubConnectStage.NeedsOAuthSetup] cleanly inside UI
     */
    fun startDirectAuthorize(
        context: Context,
        oauthClientIdOverride: String? = null,
        oauthClientSecretOverride: String? = null
    ) {
        val appContext = context.applicationContext
        activeConnectJob?.cancel()
        lastAutoTriedToken = null
        activeConnectJob = scope.launch {
            val store = SettingsStore(appContext)
            val cleanedIdOverride = oauthClientIdOverride?.trim().orEmpty()
            val cleanedSecretOverride = oauthClientSecretOverride?.trim().orEmpty()
            if (cleanedIdOverride.isNotBlank()) {
                store.setGitHubOauthClientId(cleanedIdOverride)
            }
            if (cleanedSecretOverride.isNotBlank()) {
                store.setGitHubOauthClientSecret(cleanedSecretOverride)
            }

            val clientId = cleanedIdOverride
                .ifBlank { store.githubOauthClientId.first().trim() }
                .ifBlank { buildConfigOauthClientId() }
            val clientSecret = cleanedSecretOverride
                .ifBlank { store.githubOauthClientSecret.first().trim() }
                .ifBlank { buildConfigOauthClientSecret() }

            when {
                clientId.isNotBlank() && clientSecret.isNotBlank() -> {
                    val state = UUID.randomUUID().toString()
                    pendingOAuthState = state
                    pendingOAuthClientId = clientId
                    pendingOAuthClientSecret = clientSecret
                    val authUrl = buildWebAuthorizeUrl(clientId, state)
                    _stage.value = GitHubConnectStage.AuthorizingInBrowser(authUrl)
                    openUrlInChrome(appContext, authUrl)
                }
                clientId.isNotBlank() -> {
                    runDeviceFlow(appContext, clientId)
                }
                else -> {
                    pendingOAuthState = null
                    pendingOAuthClientId = null
                    pendingOAuthClientSecret = null
                    _stage.value = GitHubConnectStage.NeedsOAuthSetup
                }
            }
        }
    }

    /**
     * Separate PAT Token generation helper — strictly triggered only from the manual Token tab.
     */
    fun launchQuickTokenAuthorize(context: Context) {
        val appContext = context.applicationContext
        activeConnectJob?.cancel()
        lastAutoTriedToken = null
        _stage.value = GitHubConnectStage.WaitingBrowserToken(GITHUB_PAT_AUTHORIZE_URL)
        openUrlInChrome(appContext, GITHUB_PAT_AUTHORIZE_URL)
    }

    fun connectWithManualToken(
        context: Context,
        token: String,
        onSuccess: (GitHubAccount, Int) -> Unit = { _, _ -> }
    ) {
        val clean = token.trim()
        if (clean.isBlank()) {
            _stage.value = GitHubConnectStage.Failed("GitHub Token খালি রাখা যাবে না।")
            return
        }
        val appContext = context.applicationContext
        activeConnectJob?.cancel()
        activeConnectJob = scope.launch {
            val res = finalizeConnectedToken(appContext, clean, bringBack = false)
            if (res != null) {
                onSuccess(res.first, res.second)
            }
        }
    }

    /**
     * Called from MainActivity.onResume() when returning from Chrome in the manual Token helper.
     * Picks up copied PAT tokens when the user explicitly used the Token tab helper.
     */
    fun onAppResumed(context: Context) {
        val cur = _stage.value
        if (cur !is GitHubConnectStage.WaitingBrowserToken) return
        val appContext = context.applicationContext
        val clipToken = readClipboardGitHubToken(appContext) ?: return
        if (clipToken == lastAutoTriedToken) return
        lastAutoTriedToken = clipToken
        activeConnectJob?.cancel()
        activeConnectJob = scope.launch {
            finalizeConnectedToken(appContext, clipToken, bringBack = false)
        }
    }

    /**
     * Handles deep-link callbacks such as `ayanagent://github-callback?code=...&state=...`
     * (from GitHub Web OAuth Authorize redirect) or `?error=...` or `?token=...`.
     */
    fun handleCallbackUri(context: Context, uri: Uri) {
        if (!uri.scheme.equals("ayanagent", ignoreCase = true)) return
        if (!uri.host.equals("github-callback", ignoreCase = true)) return

        val oauthError = uri.getQueryParameter("error")?.trim().orEmpty()
        if (oauthError.isNotBlank()) {
            val desc = uri.getQueryParameter("error_description")?.trim().orEmpty()
            pendingOAuthState = null
            _stage.value = GitHubConnectStage.Failed(
                when (oauthError) {
                    "access_denied" -> "GitHub Authorize বাতিল করা হয়েছে।"
                    else -> desc.ifBlank { "GitHub OAuth ব্যর্থ ($oauthError)" }
                }
            )
            return
        }

        val codeParam = uri.getQueryParameter("code")?.trim().orEmpty()
        if (codeParam.isNotBlank()) {
            val returnedState = uri.getQueryParameter("state")?.trim().orEmpty()
            val expectedState = pendingOAuthState
            if (!expectedState.isNullOrBlank() && returnedState != expectedState) {
                pendingOAuthState = null
                _stage.value = GitHubConnectStage.Failed("OAuth state যাচাই ব্যর্থ হয়েছে — আবার Authorize করুন।")
                return
            }
            val appContext = context.applicationContext
            activeConnectJob?.cancel()
            activeConnectJob = scope.launch {
                _stage.value = GitHubConnectStage.Verifying
                try {
                    val store = SettingsStore(appContext)
                    val clientId = pendingOAuthClientId?.takeIf { it.isNotBlank() }
                        ?: store.githubOauthClientId.first().trim()
                        .ifBlank { buildConfigOauthClientId() }
                    val clientSecret = pendingOAuthClientSecret?.takeIf { it.isNotBlank() }
                        ?: store.githubOauthClientSecret.first().trim()
                        .ifBlank { buildConfigOauthClientSecret() }
                    if (clientId.isBlank() || clientSecret.isBlank()) {
                        _stage.value = GitHubConnectStage.Failed(
                            "OAuth Client ID ও Client Secret পাওয়া যায়নি।"
                        )
                        return@launch
                    }
                    val tokenRes = withContext(Dispatchers.IO) {
                        exchangeAuthorizationCode(clientId, clientSecret, codeParam)
                    }
                    pendingOAuthState = null
                    when (tokenRes) {
                        is GitHubTokenPollResult.Success -> {
                            finalizeConnectedToken(appContext, tokenRes.accessToken, bringBack = false)
                        }
                        is GitHubTokenPollResult.Error -> {
                            _stage.value = GitHubConnectStage.Failed(
                                tokenRes.description.ifBlank { "GitHub কোড বিনিময় ব্যর্থ (${tokenRes.code})" }
                            )
                        }
                        else -> {
                            _stage.value = GitHubConnectStage.Failed("GitHub থেকে access token পাওয়া যায়নি।")
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _stage.value = GitHubConnectStage.Failed(
                        e.message ?: "GitHub OAuth কোড যাচাই করা যায়নি।"
                    )
                }
            }
            return
        }

        val tokenParam = uri.getQueryParameter("token")
            ?: uri.getQueryParameter("access_token")
            ?: extractFragmentParam(uri.fragment, "token")
            ?: extractFragmentParam(uri.fragment, "access_token")
        val cleanToken = tokenParam?.trim().orEmpty()
        if (cleanToken.isNotBlank()) {
            val appContext = context.applicationContext
            activeConnectJob?.cancel()
            activeConnectJob = scope.launch {
                finalizeConnectedToken(appContext, cleanToken, bringBack = false)
            }
        }
    }

    private suspend fun runDeviceFlow(appContext: Context, clientId: String) {
        _stage.value = GitHubConnectStage.RequestingCode
        try {
            val deviceResp = withContext(Dispatchers.IO) {
                requestDeviceCode(clientId)
            }
            copyToClipboard(appContext, "GitHub Device Code", deviceResp.userCode)
            val targetUrl = deviceResp.verificationUriComplete?.takeIf { it.isNotBlank() }
                ?: "${deviceResp.verificationUri}?user_code=${Uri.encode(deviceResp.userCode)}"

            _stage.value = GitHubConnectStage.WaitingDeviceAuth(
                userCode = deviceResp.userCode,
                verificationUri = deviceResp.verificationUri,
                expiresInSec = deviceResp.expiresIn
            )
            openUrlInChrome(appContext, targetUrl)

            var pollIntervalMs = (deviceResp.interval.coerceAtLeast(5)) * 1000L
            val deadlineMs = System.currentTimeMillis() + (deviceResp.expiresIn.coerceAtLeast(60) * 1000L)

            while (scope.isActive && System.currentTimeMillis() < deadlineMs) {
                if (_stage.value !is GitHubConnectStage.WaitingDeviceAuth) return
                delay(pollIntervalMs)
                if (_stage.value !is GitHubConnectStage.WaitingDeviceAuth) return

                val pollRes = withContext(Dispatchers.IO) {
                    pollDeviceAccessToken(clientId, deviceResp.deviceCode)
                }
                when (pollRes) {
                    is GitHubTokenPollResult.Success -> {
                        finalizeConnectedToken(appContext, pollRes.accessToken, bringBack = true)
                        return
                    }
                    GitHubTokenPollResult.Pending -> Unit
                    is GitHubTokenPollResult.SlowDown -> {
                        pollIntervalMs = ((pollRes.newIntervalSec ?: ((pollIntervalMs / 1000L).toInt() + 5))
                            .coerceAtLeast(6)) * 1000L
                    }
                    is GitHubTokenPollResult.Error -> {
                        _stage.value = GitHubConnectStage.Failed(
                            when (pollRes.code) {
                                "access_denied" -> "GitHub অনুমোদন বাতিল করা হয়েছে।"
                                "expired_token" -> "Authorization কোডের মেয়াদ শেষ হয়েছে — আবার চেষ্টা করুন।"
                                else -> pollRes.description.ifBlank { "GitHub OAuth ব্যর্থ (${pollRes.code})" }
                            }
                        )
                        return
                    }
                }
            }
            if (_stage.value is GitHubConnectStage.WaitingDeviceAuth) {
                _stage.value = GitHubConnectStage.Failed("সময় শেষ হয়েছে — আবার Authorize বাটনে চাপুন।")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _stage.value = GitHubConnectStage.Failed(
                e.message ?: "GitHub OAuth শুরু করা যায়নি।"
            )
        }
    }

    private suspend fun finalizeConnectedToken(
        appContext: Context,
        token: String,
        bringBack: Boolean
    ): Pair<GitHubAccount, Int>? {
        _stage.value = GitHubConnectStage.Verifying
        return try {
            val account = GitHubClient.verifyTokenAndFetchUser(token)
            val repos = runCatching { GitHubClient.fetchUserRepos(token) }.getOrDefault(emptyList())
            val store = SettingsStore(appContext)
            store.setGitHubConnected(account, token)
            store.saveGitHubRepos(repos)
            _stage.value = GitHubConnectStage.Connected(account, repos.size)
            if (bringBack) {
                bringAppToForeground(appContext, account.login)
            }
            account to repos.size
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _stage.value = GitHubConnectStage.Failed(
                e.message ?: "GitHub টোকেন যাচাই করা যায়নি।"
            )
            null
        }
    }

    private fun requestDeviceCode(clientId: String): GitHubDeviceCodeResponse {
        val body = FormBody.Builder()
            .add("client_id", clientId)
            .add("scope", OAUTH_SCOPES)
            .build()
        val req = Request.Builder()
            .url(DEVICE_CODE_URL)
            .header("Accept", "application/json")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(
                    "GitHub Device Flow ব্যর্থ (HTTP ${resp.code}): Client ID ও 'Enable Device Flow' সেটিংস যাচাই করুন।"
                )
            }
            return parseDeviceCodeResponse(raw)
        }
    }

    private fun exchangeAuthorizationCode(
        clientId: String,
        clientSecret: String,
        code: String
    ): GitHubTokenPollResult {
        val body = FormBody.Builder()
            .add("client_id", clientId)
            .add("client_secret", clientSecret)
            .add("code", code)
            .add("redirect_uri", OAUTH_REDIRECT_URI)
            .build()
        val req = Request.Builder()
            .url(ACCESS_TOKEN_URL)
            .header("Accept", "application/json")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful && raw.isBlank()) {
                return GitHubTokenPollResult.Error("http_${resp.code}", "HTTP ${resp.code}")
            }
            return parseAccessTokenResponse(raw)
        }
    }

    private fun pollDeviceAccessToken(clientId: String, deviceCode: String): GitHubTokenPollResult {
        val body = FormBody.Builder()
            .add("client_id", clientId)
            .add("device_code", deviceCode)
            .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
            .build()
        val req = Request.Builder()
            .url(ACCESS_TOKEN_URL)
            .header("Accept", "application/json")
            .post(body)
            .build()
        return try {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                parseAccessTokenResponse(raw)
            }
        } catch (_: Exception) {
            GitHubTokenPollResult.Pending
        }
    }

    fun parseDeviceCodeResponse(rawJson: String): GitHubDeviceCodeResponse {
        val obj = gson.fromJson(rawJson, JsonObject::class.java)
            ?: throw IllegalStateException("Invalid device code response")
        val error = obj.str("error")
        if (error.isNotBlank()) {
            val desc = obj.str("error_description").ifBlank { error }
            throw IllegalStateException("GitHub OAuth ত্রুটি: $desc")
        }
        val deviceCode = obj.str("device_code")
        val userCode = obj.str("user_code")
        val verificationUri = obj.str("verification_uri").ifBlank { "https://github.com/login/device" }
        if (deviceCode.isBlank() || userCode.isBlank()) {
            throw IllegalStateException("GitHub থেকে device code পাওয়া যায়নি।")
        }
        return GitHubDeviceCodeResponse(
            deviceCode = deviceCode,
            userCode = userCode,
            verificationUri = verificationUri,
            verificationUriComplete = obj.str("verification_uri_complete").takeIf { it.isNotBlank() },
            expiresIn = obj.int("expires_in", 900),
            interval = obj.int("interval", 5)
        )
    }

    fun parseAccessTokenResponse(rawJson: String): GitHubTokenPollResult {
        val obj = runCatching { gson.fromJson(rawJson, JsonObject::class.java) }.getOrNull()
            ?: return GitHubTokenPollResult.Pending
        val token = obj.str("access_token")
        if (token.isNotBlank()) {
            return GitHubTokenPollResult.Success(token)
        }
        val error = obj.str("error")
        val desc = obj.str("error_description")
        return when (error) {
            "", "authorization_pending" -> GitHubTokenPollResult.Pending
            "slow_down" -> GitHubTokenPollResult.SlowDown(
                newIntervalSec = obj.int("interval", 10).takeIf { it > 0 }
            )
            else -> GitHubTokenPollResult.Error(error, desc)
        }
    }

    fun isLikelyGitHubToken(raw: String): Boolean {
        val text = raw.trim()
        if (text.length !in 20..260) return false
        if (text.any { it.isWhitespace() }) return false
        return text.startsWith("ghp_") ||
            text.startsWith("github_pat_") ||
            text.startsWith("gho_") ||
            text.startsWith("ghu_") ||
            text.startsWith("ghs_") ||
            text.startsWith("ghr_")
    }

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

    fun bringAppToForeground(context: Context, username: String) {
        val appContext = context.applicationContext
        val returnIntent = Intent(appContext, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_GITHUB_CONNECTED, true)
            putExtra(MainActivity.EXTRA_GITHUB_USERNAME, username)
        }
        runCatching { appContext.startActivity(returnIntent) }
        postConnectedNotification(appContext, username, returnIntent)
    }

    private fun postConnectedNotification(
        appContext: Context,
        username: String,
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
                "GitHub Connection",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "GitHub অনুমোদন সম্পন্ন হলে অ্যাপে ফেরার নোটিফিকেশন"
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
            .setContentTitle("GitHub সংযুক্ত হয়েছে (@$username)")
            .setContentText("রিপোজিটরি লোড হয়েছে — অ্যাপে ফিরে যেতে ট্যাপ করুন")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { nm.notify(NOTIF_ID, notif) }
    }

    private fun readClipboardGitHubToken(context: Context): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = runCatching { cm.primaryClip }.getOrNull() ?: return null
        if (clip.itemCount <= 0) return null
        val text = clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        return text.takeIf { isLikelyGitHubToken(it) }
    }

    private fun copyToClipboard(context: Context, label: String, text: String) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
        }
    }

    private fun extractFragmentParam(fragment: String?, key: String): String? {
        if (fragment.isNullOrBlank()) return null
        return fragment.split('&')
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) null else pair.substring(0, idx) to Uri.decode(pair.substring(idx + 1))
            }
            .firstOrNull { it.first == key }
            ?.second
    }

    private fun JsonObject.str(key: String): String =
        get(key)?.takeIf { !it.isJsonNull }?.asString ?: ""

    private fun JsonObject.int(key: String, default: Int = 0): Int =
        runCatching { get(key)?.takeIf { !it.isJsonNull }?.asInt ?: default }.getOrDefault(default)
}
