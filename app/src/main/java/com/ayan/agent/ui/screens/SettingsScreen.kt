package com.ayan.agent.ui.screens

import android.annotation.SuppressLint
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ayan.agent.InstallService
import com.ayan.agent.R
import com.ayan.agent.data.AgentShell
import com.ayan.agent.data.InstallProgressTracker
import com.ayan.agent.data.InstallResult
import com.ayan.agent.data.InstallState
import com.ayan.agent.data.ParsedProgress
import com.ayan.agent.data.PrefKeys
import com.ayan.agent.data.ProotSession
import com.ayan.agent.data.RuntimeInstaller
import com.ayan.agent.data.RuntimeItem
import com.ayan.agent.data.Runtimes
import com.ayan.agent.data.SettingsStore
import com.ayan.agent.data.TermuxBootstrap
import com.ayan.agent.data.github.GitHubClient
import com.ayan.agent.data.github.GitHubConnector
import com.ayan.agent.data.github.GitHubRepo
import com.ayan.agent.data.provider.ApiLimitException
import com.ayan.agent.data.provider.BaUnlimitedClient
import com.ayan.agent.data.provider.BuiltInProviders
import com.ayan.agent.data.provider.DEFAULT_OLLAMA_BASE_URL
import com.ayan.agent.data.provider.ModelFetcher
import com.ayan.agent.data.provider.ModelInfo
import com.ayan.agent.data.provider.OllamaConnectStage
import com.ayan.agent.data.provider.OllamaConnector
import com.ayan.agent.data.provider.ProviderConfig
import com.ayan.agent.data.provider.parseProviderErrorMessage
import com.ayan.agent.data.provider.popularModelsForProvider
import android.os.PowerManager
import android.provider.Settings
import com.ayan.agent.data.AgentEffort
import com.ayan.agent.ui.components.BaUnlimitedPasswordDialog
import com.ayan.agent.ui.components.GitHubConnectDialog
import com.ayan.agent.ui.components.GitHubConnectTab
import com.ayan.agent.ui.components.GitHubRepoPickerDialog
import com.ayan.agent.ui.components.M3SelectableOptionCard
import com.ayan.agent.ui.components.M3StatusPill
import com.ayan.agent.ui.components.ModelPickerDialog
import com.ayan.agent.ui.components.ProviderPickerDialog
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Psychology
import com.ayan.agent.ui.theme.AppAccentPresets
import com.ayan.agent.ui.theme.JetBrainsMonoFontFamily
import com.ayan.agent.ui.theme.SuccessGreen
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiSnapshot(
    val providerId: String = "openrouter",
    val modelId: String = "",
    val fallbackOn: Boolean = true,
    val themeMode: String = "system",
    val accentTheme: String = "dynamic",
    val customProviders: List<ProviderConfig> = emptyList(),
    val ollamaBaseUrl: String = DEFAULT_OLLAMA_BASE_URL,
    val ollamaConnected: Boolean = false,
    val ollamaAccountLabel: String = "",
    val modelCountsMap: Map<String, Int> = emptyMap(),
    val allKeys: Map<String, List<String>> = emptyMap(),
    val runtimeBypassed: Boolean = false
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SettingsStore(application)
    private val gson = Gson()

    private val coreUiFlow = combine(
        store.providerId,
        store.modelId,
        store.multiKeyFallback,
        store.themeMode,
        store.accentTheme
    ) { prov, model, fallback, theme, accent ->
        SettingsUiSnapshot(
            providerId = prov,
            modelId = model,
            fallbackOn = fallback,
            themeMode = theme,
            accentTheme = accent
        )
    }

    private val providerInfraFlow = combine(
        store.customProviders,
        store.ollamaBaseUrl,
        store.ollamaConnected,
        store.ollamaAccountLabel,
        store.runtimeBypassed
    ) { custom, ollamaUrl, ollamaConn, ollamaLabel, bypassed ->
        SettingsUiSnapshot(
            customProviders = custom,
            ollamaBaseUrl = ollamaUrl,
            ollamaConnected = ollamaConn,
            ollamaAccountLabel = ollamaLabel,
            runtimeBypassed = bypassed
        )
    }

    val uiSnapshot: StateFlow<SettingsUiSnapshot> = combine(
        coreUiFlow,
        providerInfraFlow,
        store.fetchedModelsMap,
        store.apiKeysMap
    ) { core, infra, models, keysMap ->
        SettingsUiSnapshot(
            providerId = core.providerId,
            modelId = core.modelId,
            fallbackOn = core.fallbackOn,
            themeMode = core.themeMode,
            accentTheme = core.accentTheme,
            customProviders = infra.customProviders,
            ollamaBaseUrl = infra.ollamaBaseUrl,
            ollamaConnected = infra.ollamaConnected,
            ollamaAccountLabel = infra.ollamaAccountLabel,
            modelCountsMap = models.mapValues { it.value.size },
            allKeys = keysMap,
            runtimeBypassed = infra.runtimeBypassed
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiSnapshot()
    )

    val providerId: Flow<String> = store.providerId
    val modelId: Flow<String> = store.modelId
    val fallbackOn: Flow<Boolean> = store.multiKeyFallback
    val themeMode: Flow<String> = store.themeMode
    val accentTheme: Flow<String> = store.accentTheme
    val customProviders: Flow<List<ProviderConfig>> = store.customProviders
    val ollamaBaseUrl: Flow<String> = store.ollamaBaseUrl
    val ollamaConnected: Flow<Boolean> = store.ollamaConnected
    val ollamaAccountLabel: Flow<String> = store.ollamaAccountLabel
    val fetchedModelsMap: Flow<Map<String, List<ModelInfo>>> = store.fetchedModelsMap
    val apiKeysMapFlow: Flow<Map<String, List<String>>> = store.apiKeysMap
    val runtimeBypassed: Flow<Boolean> = store.runtimeBypassed
    val githubConnected: Flow<Boolean> = store.githubConnected
    val githubUsername: Flow<String> = store.githubUsername
    val githubSelectedRepo: Flow<String> = store.githubSelectedRepo
    val githubSelectedBranch: Flow<String> = store.githubSelectedBranch
    val githubRepos: Flow<List<GitHubRepo>> = store.githubRepos
    val baUnlimitedUnlocked: Flow<Boolean> = store.baUnlimitedUnlocked
    val agentEffort: Flow<AgentEffort> = store.agentEffort

    var currentProviderId: String = "openrouter"
        private set

    var keys = mutableStateListOf<String>()
        private set

    var fetchingModels by mutableStateOf(false)
        private set
    var fetchModelsError by mutableStateOf<String?>(null)
        private set

    var githubBusy by mutableStateOf(false)
        private set
    var githubError by mutableStateOf<String?>(null)
        private set

    var backupBusy by mutableStateOf(false)
        private set
    var backupStatusMessage by mutableStateOf<String?>(null)
        private set
    var backupStatusSuccess by mutableStateOf(true)
        private set

    val runtimeStates = mutableStateMapOf<String, InstallState>()
    val runtimeProgress = mutableStateMapOf<String, Float>()
    val runtimeProgressDetails = mutableStateMapOf<String, String>()
    val runtimeLog = mutableStateListOf<String>()
    private var runtimeInstalling by mutableStateOf(false)
    private var runtimeCheckedOnce = false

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
                store.setGitHubConnected(account, clean)
                val repos = runCatching { GitHubClient.fetchUserRepos(clean) }.getOrDefault(emptyList())
                store.saveGitHubRepos(repos)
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
                val token = store.githubToken.first().trim()
                if (token.isEmpty()) {
                    githubError = "আগে GitHub কানেক্ট করুন।"
                } else {
                    val repos = GitHubClient.fetchUserRepos(token)
                    store.saveGitHubRepos(repos)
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
            store.setGitHubSelectedRepo(repo.fullName, repo.defaultBranch)
        }
    }

    fun clearGitHubRepo() {
        viewModelScope.launch {
            store.clearGitHubSelectedRepo()
        }
    }

    fun disconnectGitHub() {
        GitHubConnector.resetStage()
        viewModelScope.launch {
            store.disconnectGitHub()
            githubError = null
        }
    }

    fun setRuntimeBypassed(bypassed: Boolean) {
        viewModelScope.launch {
            store.setRuntimeBypassed(bypassed)
            if (bypassed) {
                store.setSetupDone(true)
            }
        }
    }

    fun exportBackupToUri(uri: Uri, asJson: Boolean) {
        if (backupBusy) return
        backupBusy = true
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            try {
                val content = store.exportApiKeyBackup(asJson = asJson)
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                        writer.write(content)
                    } ?: error("ফাইল লেখা যাচ্ছে না")
                }
                val totalKeys = store.apiKeysMap.first().values.sumOf { it.size }
                val extLabel = if (asJson) "JSON" else "TXT"
                backupStatusSuccess = true
                backupStatusMessage = "$extLabel ব্যাকআপ সেভ হয়েছে (${totalKeys}টি key)।"
            } catch (e: Exception) {
                backupStatusSuccess = false
                backupStatusMessage = "Export ব্যর্থ: ${e.message}"
            } finally {
                backupBusy = false
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        if (backupBusy) return
        backupBusy = true
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("ফাইল পড়া যাচ্ছে না")
                }
                val result = store.importApiKeyBackup(raw, currentProviderId)
                backupStatusSuccess = result.success
                backupStatusMessage = result.message
                if (result.success) {
                    val refreshed = store.apiKeysMap.first()
                    loadKeys(refreshed, currentProviderId)
                }
            } catch (e: Exception) {
                backupStatusSuccess = false
                backupStatusMessage = "Import ব্যর্থ: ${e.message}"
            } finally {
                backupBusy = false
            }
        }
    }

    fun refreshRuntimeStatesIfNeeded() {
        if (runtimeCheckedOnce) return
        runtimeCheckedOnce = true
        refreshRuntimeStates()
    }

    fun refreshRuntimeStates() {
        runtimeCheckedOnce = true
        viewModelScope.launch {
            val filesDir = getApplication<Application>().filesDir
            val computed = withContext(Dispatchers.IO) {
                val binDir = File(TermuxBootstrap.prefixDir(filesDir), "bin")
                val binaryById = mapOf(
                    "python" to listOf("python3", "python"),
                    "php" to listOf("php"),
                    "web" to listOf("node"),
                    "java" to listOf("java"),
                    "kotlin" to listOf("kotlinc")
                )
                Runtimes.all.associate { item ->
                    val bins = binaryById[item.id].orEmpty()
                    val installed = bins.any { File(binDir, it).exists() }
                    item.id to installed
                }
            }
            computed.forEach { (id, installed) ->
                if (installed) {
                    runtimeStates[id] = InstallState.DONE
                } else if (runtimeStates[id] == null) {
                    runtimeStates[id] = InstallState.NOT_INSTALLED
                }
            }
        }
    }

    fun installRuntime(item: RuntimeItem) {
        if (runtimeInstalling) return
        runtimeInstalling = true
        runtimeStates[item.id] = InstallState.INSTALLING
        runtimeProgress[item.id] = 0f
        runtimeProgressDetails[item.id] = "প্রস্তুত হচ্ছে…"
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            if (!TermuxBootstrap.isInstalled(ctx.filesDir)) {
                val bsOk = TermuxBootstrap.ensurePreinstalled(
                    context = ctx,
                    onLog = { line ->
                        viewModelScope.launch {
                            runtimeLog.add(line)
                            if (runtimeLog.size > 80) runtimeLog.removeAt(0)
                        }
                    }
                )
                if (!bsOk) {
                    runtimeStates[item.id] = InstallState.FAILED
                    runtimeProgressDetails.remove(item.id)
                    runtimeInstalling = false
                    return@launch
                }
            }
            InstallService.postRuntimeProgressNotification(
                context = ctx,
                title = "${item.name} ইনস্টল হচ্ছে…",
                summary = item.installCommand,
                percent = 0,
                recentLogs = runtimeLog.toList(),
                force = true
            )
            val installer = RuntimeInstaller(ctx)
            val result = installer.install(
                item,
                onOutput = { line ->
                    viewModelScope.launch {
                        runtimeLog.add(line)
                        if (runtimeLog.size > 80) runtimeLog.removeAt(0)
                    }
                },
                onProgress = { p ->
                    viewModelScope.launch {
                        runtimeProgress[item.id] = p
                    }
                },
                onDetail = { detail ->
                    val sizePart = detail.sizeLabel?.let { " • $it" }.orEmpty()
                    viewModelScope.launch {
                        runtimeProgress[item.id] = detail.fraction
                        runtimeProgressDetails[item.id] = detail.summary
                    }
                    InstallService.postRuntimeProgressNotification(
                        context = ctx,
                        title = "${item.name}: ${detail.percent}%$sizePart",
                        summary = detail.summary,
                        percent = detail.percent,
                        recentLogs = runtimeLog.toList()
                    )
                }
            )
            val finalState = when (result) {
                InstallResult.OK -> {
                    store.setRuntimeBypassed(false)
                    store.setSetupDone(true)
                    runtimeProgress[item.id] = 1f
                    InstallState.DONE
                }
                InstallResult.NO_PKG_MANAGER -> {
                    runtimeLog.add("প্যাকেজ ম্যানেজার প্রস্তুত হয়নি — আবার চেষ্টা করুন।")
                    InstallState.FAILED
                }
                InstallResult.FAILED -> InstallState.FAILED
            }
            runtimeStates[item.id] = finalState
            runtimeProgressDetails.remove(item.id)
            InstallService.postRuntimeProgressNotification(
                context = ctx,
                title = if (finalState == InstallState.DONE) "${item.name} ইনস্টল সম্পন্ন!" else "${item.name} ইনস্টল ব্যর্থ",
                summary = if (finalState == InstallState.DONE) "টার্মিনাল ও এজেন্টে ব্যবহারের জন্য প্রস্তুত।" else "Runtime log দেখে আবার চেষ্টা করুন।",
                percent = if (finalState == InstallState.DONE) 100 else null,
                recentLogs = runtimeLog.toList(),
                ongoing = false,
                force = true
            )
            runtimeInstalling = false
        }
    }

    fun clearRuntimeLog() { runtimeLog.clear() }

    fun loadKeys(allKeys: Map<String, List<String>>, provider: String) {
        currentProviderId = provider
        val target = allKeys[provider].orEmpty()
        if (keys.size != target.size || keys.toList() != target) {
            keys.clear()
            keys.addAll(target)
        }
        fetchModelsError = null
    }

    fun selectProvider(id: String) {
        viewModelScope.launch {
            if (id == "ba_unlimited" && !store.baUnlimitedUnlocked.first()) {
                return@launch
            }
            val prev = store.providerId.first()
            store.setProviderId(id)
            if (prev != id) {
                val curModel = store.modelId.first()
                val fetchedForNew = store.fetchedModelsMap.first()[id].orEmpty().map { it.id }
                val curatedForNew = popularModelsForProvider(id).map { it.id }
                val custom = store.customProviders.first()
                val newDefault = BuiltInProviders.byId(id, custom)?.defaultModel
                val isValidForNew = curModel.isNotBlank() &&
                    (curModel == newDefault || curModel in curatedForNew || curModel in fetchedForNew)
                if (!isValidForNew) {
                    store.setModelId("")
                }
            }
            fetchModelsError = null
        }
    }

    suspend fun unlockBaUnlimited(password: String): Boolean =
        store.unlockBaUnlimited(password)

    fun lockBaUnlimited() {
        viewModelScope.launch { store.lockBaUnlimited() }
    }

    fun setOllamaBaseUrl(url: String) {
        viewModelScope.launch { store.setOllamaBaseUrl(url) }
    }

    fun connectOllama(configuredUrl: String) {
        viewModelScope.launch {
            store.setOllamaBaseUrl(configuredUrl)
            OllamaConnector.startConnect(getApplication(), configuredUrl)
        }
    }

    fun cancelOllamaConnect() = OllamaConnector.cancelConnect()

    fun disconnectOllama() {
        viewModelScope.launch { OllamaConnector.disconnect(getApplication()) }
    }

    fun verifyOllamaCloudKey(key: String) {
        viewModelScope.launch {
            OllamaConnector.verifyAndConnectCloudKey(getApplication(), key, bringBack = false)
        }
    }

    fun addCustomProvider(current: List<ProviderConfig>, name: String, url: String, defaultModel: String) {
        if (name.isBlank() || url.isBlank()) return
        val newProvider = ProviderConfig(
            id = "custom_${name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
            name = name.trim(),
            baseUrl = url.trim(),
            defaultModel = defaultModel.ifBlank { "default" }
        )
        val updated = current.filterNot { it.id == newProvider.id } + newProvider
        viewModelScope.launch {
            store.setCustomProviders(updated)
            store.setProviderId(newProvider.id)
        }
    }

    fun setModel(model: String) {
        viewModelScope.launch { store.setModelId(model) }
    }

    fun setFallback(enabled: Boolean) {
        viewModelScope.launch { store.setMultiKeyFallback(enabled) }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch { store.setThemeMode(mode) }
    }

    fun setAccentTheme(accent: String) {
        viewModelScope.launch { store.setAccentTheme(accent) }
    }

    fun setAgentEffort(effort: AgentEffort) {
        viewModelScope.launch { store.setAgentEffort(effort) }
    }

    fun fetchModelsForCurrentProvider(customList: List<ProviderConfig>, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val snap = uiSnapshot.value
            val provId = snap.providerId
            currentProviderId = provId
            val provider = BuiltInProviders.byId(provId, customList, snap.ollamaBaseUrl) ?: return@launch
            val key = snap.allKeys[provId]?.firstOrNull().orEmpty()
            if (provider.requiresApiKey && key.isBlank()) {
                val fallback = popularModelsForProvider(provider.id)
                if (fallback.isNotEmpty() && store.fetchedModelsMap.first()[provider.id].isNullOrEmpty()) {
                    store.saveFetchedModels(provider.id, fallback)
                }
                fetchModelsError = "আগে এই provider-এর অন্তত ১টি API key যোগ করুন।"
                return@launch
            }
            fetchingModels = true
            fetchModelsError = null
            try {
                val list = ModelFetcher.fetchModels(provider, key)
                store.saveFetchedModels(provider.id, list)
                onSuccess()
            } catch (e: Exception) {
                val fallback = popularModelsForProvider(provider.id)
                if (fallback.isNotEmpty() && store.fetchedModelsMap.first()[provider.id].isNullOrEmpty()) {
                    store.saveFetchedModels(provider.id, fallback)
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

    fun addKey(key: String) {
        val provId = uiSnapshot.value.providerId
        val clean = if (provId == "ba_unlimited") {
            BaUnlimitedClient.extractUserToken(key)
        } else {
            key.trim()
        }
        if (clean.isBlank()) return
        currentProviderId = provId
        viewModelScope.launch {
            val updatedList = updateKeysMapForProvider(provId) { list ->
                list.remove(clean)
                if (provId == "ba_unlimited") {
                    list.add(0, clean)
                } else {
                    list.add(clean)
                }
            }
            if (provId == "ba_unlimited") {
                BaUnlimitedClient.clearSessionCursor("default")
            }
            keys.clear()
            keys.addAll(updatedList)
        }
    }

    fun syncBaUnlimitedTokenFromWeb(token: String, cookieHeader: String?) {
        val clean = BaUnlimitedClient.extractUserToken(token)
        if (clean.isBlank()) return
        BaUnlimitedClient.syncCookiesFromString(cookieHeader)
        viewModelScope.launch {
            val updatedList = updateKeysMapForProvider("ba_unlimited") { list ->
                list.remove(clean)
                list.add(0, clean)
            }
            if (uiSnapshot.value.providerId == "ba_unlimited") {
                keys.clear()
                keys.addAll(updatedList)
            }
        }
    }

    fun removeKey(key: String) {
        val provId = uiSnapshot.value.providerId
        currentProviderId = provId
        viewModelScope.launch {
            val updatedList = updateKeysMapForProvider(provId) { list ->
                list.remove(key)
            }
            keys.clear()
            keys.addAll(updatedList)
        }
    }

    private suspend fun updateKeysMapForProvider(
        provId: String,
        mutate: (MutableList<String>) -> Unit
    ): List<String> {
        val json = store.getString(PrefKeys.API_KEYS_JSON, "{}")
        val (outJson, resultList) = withContext(Dispatchers.Default) {
            val listType = TypeToken.getParameterized(MutableList::class.java, String::class.java).type
            val type = TypeToken.getParameterized(MutableMap::class.java, String::class.java, listType).type
            val map: MutableMap<String, MutableList<String>> =
                runCatching { gson.fromJson<MutableMap<String, MutableList<String>>>(json, type) }
                    .getOrNull() ?: mutableMapOf()
            val list = map[provId]?.toMutableList() ?: mutableListOf()
            mutate(list)
            map[provId] = list
            gson.toJson(map) to list.toList()
        }
        store.setApiKeysJson(outJson)
        return resultList
    }
}

/**
 * Instant-entry virtualized Settings screen:
 * Directly mounts the virtualized LazyColumn while warming up runtime states once asynchronously.
 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onOpenSetup: () -> Unit = {},
    onOpenDeveloperInfo: () -> Unit = {}
) {
    val vm: SettingsViewModel = viewModel()
    var settingsReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.refreshRuntimeStatesIfNeeded()
        delay(240L)
        settingsReady = true
    }

    Crossfade(
        targetState = settingsReady,
        animationSpec = tween(durationMillis = 200),
        label = "settingsEntryCrossfade",
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) { ready ->
        if (!ready) {
            SettingsEntryLoadingPlaceholder()
        } else {
            SettingsLoadedSections(
                vm = vm,
                onOpenSetup = onOpenSetup,
                onOpenDeveloperInfo = onOpenDeveloperInfo,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            )
        }
    }
}

@Composable
private fun SettingsEntryLoadingPlaceholder() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("settings_loading_screen"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(34.dp),
                    strokeWidth = 3.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "সেটিংস লোড হচ্ছে…",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "প্রোভাইডার, থিম ও রানটাইম প্রস্তুত হচ্ছে",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsLoadedSections(
    vm: SettingsViewModel,
    onOpenSetup: () -> Unit,
    onOpenDeveloperInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snap by vm.uiSnapshot.collectAsState()
    val ollamaStage by OllamaConnector.stage.collectAsState()
    val context = LocalContext.current

    val providerId = snap.providerId
    val model = snap.modelId
    val fallbackOn = snap.fallbackOn
    val themeMode = snap.themeMode
    val accentTheme = snap.accentTheme
    val customProviders = snap.customProviders
    val ollamaBaseUrl = snap.ollamaBaseUrl
    val ollamaConnected = snap.ollamaConnected
    val ollamaAccountLabel = snap.ollamaAccountLabel
    val modelCountsMap = snap.modelCountsMap
    val allKeys = snap.allKeys
    val runtimeBypassed = snap.runtimeBypassed
    val githubConnected by vm.githubConnected.collectAsState(initial = false)
    val githubUsername by vm.githubUsername.collectAsState(initial = "")
    val githubSelectedRepo by vm.githubSelectedRepo.collectAsState(initial = "")
    val githubSelectedBranch by vm.githubSelectedBranch.collectAsState(initial = "main")
    val githubRepos by vm.githubRepos.collectAsState(initial = emptyList())
    val baUnlimitedUnlocked by vm.baUnlimitedUnlocked.collectAsState(initial = false)
    val agentEffort by vm.agentEffort.collectAsState(initial = AgentEffort.MEDIUM)

    var showModelPicker by remember { mutableStateOf(false) }
    var showProviderPicker by remember { mutableStateOf(false) }
    var showBaUnlockDialog by remember { mutableStateOf(false) }
    var showBaLoginSyncDialog by remember { mutableStateOf(false) }
    var showGitHubConnectDialog by remember { mutableStateOf(false) }
    var gitHubDialogInitialTab by remember { mutableStateOf(GitHubConnectTab.AUTHORIZE) }
    var showGitHubRepoDialog by remember { mutableStateOf(false) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) vm.exportBackupToUri(uri, asJson = true)
    }
    val exportTxtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) vm.exportBackupToUri(uri, asJson = false)
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) vm.importBackupFromUri(uri)
    }

    val allProviders = remember(customProviders, ollamaBaseUrl) {
        BuiltInProviders.allProviders(customProviders, ollamaBaseUrl)
    }
    val activeProvider = remember(allProviders, providerId) {
        allProviders.find { it.id == providerId } ?: BuiltInProviders.list.first()
    }
    val activeKeys = remember(allKeys, providerId) {
        allKeys[providerId].orEmpty()
    }
    val keyCounts = remember(allKeys) {
        allKeys.mapValues { it.value.size }
    }
    val currentModelCount = modelCountsMap[providerId] ?: 0
    val totalKeysCount = remember(allKeys) { allKeys.values.sumOf { it.size } }
    val providerWithKeysCount = remember(allKeys) { allKeys.count { it.value.isNotEmpty() } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "hero", contentType = "hero") {
            SettingsHeroBanner(
                activeProviderName = activeProvider.name,
                totalKeysCount = totalKeysCount
            )
        }

        item(key = "appearance", contentType = "appearance") {
            AppearanceSectionCard(
                themeMode = themeMode,
                accentTheme = accentTheme,
                onSelectTheme = vm::setThemeMode,
                onSelectAccent = vm::setAccentTheme
            )
        }

        item(key = "providers", contentType = "providers") {
            ProvidersAndKeysCard(
                allProviders = allProviders,
                activeProvider = activeProvider,
                keys = activeKeys,
                keyCounts = keyCounts,
                ollamaBaseUrl = ollamaBaseUrl,
                ollamaConnected = ollamaConnected,
                ollamaAccountLabel = ollamaAccountLabel,
                ollamaStage = ollamaStage,
                baUnlimitedUnlocked = baUnlimitedUnlocked,
                modelCount = currentModelCount,
                fetchingModels = vm.fetchingModels,
                fetchModelsError = vm.fetchModelsError,
                onSelectProvider = { chosenId ->
                    if (chosenId == "ba_unlimited" && !baUnlimitedUnlocked) {
                        showBaUnlockDialog = true
                    } else {
                        vm.selectProvider(chosenId)
                    }
                },
                onLockBaUnlimited = vm::lockBaUnlimited,
                onOpenBaLoginSync = { showBaLoginSyncDialog = true },
                onOpenAllProviders = { showProviderPicker = true },
                onConnectOllama = vm::connectOllama,
                onCancelOllama = vm::cancelOllamaConnect,
                onDisconnectOllama = vm::disconnectOllama,
                onVerifyOllamaCloudKey = vm::verifyOllamaCloudKey,
                onSaveOllamaBaseUrl = vm::setOllamaBaseUrl,
                onAddKey = vm::addKey,
                onRemoveKey = vm::removeKey,
                onFetchAndShowModels = {
                    vm.fetchModelsForCurrentProvider(customProviders) {
                        showModelPicker = true
                    }
                }
            )
        }

        item(key = "github_integration", contentType = "github_integration") {
            GitHubSectionCard(
                connected = githubConnected,
                username = githubUsername,
                selectedRepo = githubSelectedRepo,
                selectedBranch = githubSelectedBranch,
                repoCount = githubRepos.size,
                onDirectAuthorize = {
                    vm.clearGitHubError()
                    gitHubDialogInitialTab = GitHubConnectTab.AUTHORIZE
                    showGitHubConnectDialog = true
                    GitHubConnector.startDirectAuthorize(context)
                },
                onOpenConnect = {
                    vm.clearGitHubError()
                    gitHubDialogInitialTab = GitHubConnectTab.TOKEN
                    showGitHubConnectDialog = true
                },
                onOpenRepoPicker = {
                    vm.clearGitHubError()
                    showGitHubRepoDialog = true
                    if (githubRepos.isEmpty()) {
                        vm.refreshGitHubRepos()
                    }
                }
            )
        }

        item(key = "backup", contentType = "backup") {
            ApiKeyBackupSectionCard(
                totalKeysCount = totalKeysCount,
                providerWithKeysCount = providerWithKeysCount,
                busy = vm.backupBusy,
                statusMessage = vm.backupStatusMessage,
                statusSuccess = vm.backupStatusSuccess,
                onExportJson = { exportJsonLauncher.launch("ayan_agent_keys_backup.json") },
                onExportTxt = { exportTxtLauncher.launch("ayan_agent_keys_backup.txt") },
                onImportFile = {
                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            )
        }

        item(key = "model_fallback", contentType = "model_fallback") {
            ModelAndFallbackCard(
                model = model,
                defaultModel = activeProvider.defaultModel,
                fallbackOn = fallbackOn,
                onModelChange = vm::setModel,
                onBrowseModels = { showModelPicker = true },
                onFallbackChange = vm::setFallback
            )
        }

        item(key = "agent_effort", contentType = "agent_effort") {
            AgentEffortSectionCard(
                selectedEffort = agentEffort,
                onSelectEffort = vm::setAgentEffort
            )
        }

        item(key = "always_on_background", contentType = "always_on_background") {
            AlwaysOnBackgroundSectionCard()
        }

        item(key = "custom_provider", contentType = "custom_provider") {
            CustomProviderCard(
                onAddCustomProvider = { name, url, defModel ->
                    vm.addCustomProvider(customProviders, name, url, defModel)
                }
            )
        }

        item(key = "runtime_header", contentType = "runtime_header") {
            RuntimeHeaderCard(
                runtimeBypassed = runtimeBypassed,
                onToggleBypass = vm::setRuntimeBypassed
            )
        }

        items(
            items = Runtimes.all,
            key = { "rt_${it.id}" },
            contentType = { "runtime_row" }
        ) { runtime ->
            RuntimeRowCard(
                runtime = runtime,
                state = vm.runtimeStates[runtime.id] ?: InstallState.NOT_INSTALLED,
                progress = vm.runtimeProgress[runtime.id] ?: 0f,
                progressDetail = vm.runtimeProgressDetails[runtime.id],
                onInstallOrReinstall = { vm.installRuntime(runtime) }
            )
        }

        item(key = "runtime_footer", contentType = "runtime_footer") {
            RuntimeFooterSection(
                runtimeLog = vm.runtimeLog,
                onOpenSetup = onOpenSetup,
                onClearLog = vm::clearRuntimeLog
            )
        }

        item(key = "developer_section", contentType = "developer_section") {
            DeveloperSectionCard(onOpenDeveloperInfo = onOpenDeveloperInfo)
        }

        item(key = "bottom_spacer", contentType = "spacer") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showProviderPicker) {
        ProviderPickerDialog(
            providers = allProviders,
            selectedProviderId = activeProvider.id,
            keyCounts = keyCounts,
            ollamaConnected = ollamaConnected,
            baUnlimitedUnlocked = baUnlimitedUnlocked,
            onUnlockBaUnlimited = vm::unlockBaUnlimited,
            onConnectOllama = { vm.connectOllama(ollamaBaseUrl) },
            onSelectProvider = vm::selectProvider,
            onDismiss = { showProviderPicker = false }
        )
    }

    if (showBaUnlockDialog) {
        BaUnlimitedPasswordDialog(
            onVerifyAndUnlock = vm::unlockBaUnlimited,
            onUnlocked = {
                showBaUnlockDialog = false
                vm.selectProvider("ba_unlimited")
            },
            onDismiss = { showBaUnlockDialog = false }
        )
    }

    if (showBaLoginSyncDialog) {
        BaDeepSeekLoginDialog(
            onTokenSynced = { token, cookies ->
                vm.syncBaUnlimitedTokenFromWeb(token, cookies)
                showBaLoginSyncDialog = false
                Toast.makeText(context, "BA UNLIMITED টোকেন সফলভাবে সিঙ্ক হয়েছে!", Toast.LENGTH_LONG).show()
            },
            onDismiss = { showBaLoginSyncDialog = false }
        )
    }

    if (showModelPicker) {
        val fetchedModelsMap by vm.fetchedModelsMap.collectAsState(initial = emptyMap())
        val currentModels = fetchedModelsMap[activeProvider.id].orEmpty()
        val hasActiveKey = activeKeys.isNotEmpty()
        var autoFetchedForId by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(activeProvider.id, currentModels.isEmpty(), hasActiveKey) {
            if (currentModels.isEmpty() &&
                autoFetchedForId != activeProvider.id &&
                !vm.fetchingModels &&
                (!activeProvider.requiresApiKey || hasActiveKey)
            ) {
                autoFetchedForId = activeProvider.id
                vm.fetchModelsForCurrentProvider(customProviders)
            }
        }
        ModelPickerDialog(
            providerId = activeProvider.id,
            providerName = activeProvider.name,
            models = currentModels,
            selectedModelId = model.ifBlank { activeProvider.defaultModel },
            isFetching = vm.fetchingModels,
            fetchError = vm.fetchModelsError,
            hasApiKey = hasActiveKey,
            requiresApiKey = activeProvider.requiresApiKey,
            providerApiKeyUrl = activeProvider.resolvedApiKeyUrl(),
            isOllama = activeProvider.id == "ollama",
            ollamaConnected = ollamaConnected,
            ollamaConnectStage = ollamaStage,
            onConnectOllama = { vm.connectOllama(ollamaBaseUrl) },
            onFetchModels = { vm.fetchModelsForCurrentProvider(customProviders) },
            onSelectModel = { chosen -> vm.setModel(chosen) },
            onDismiss = { showModelPicker = false }
        )
    }

    if (showGitHubConnectDialog) {
        GitHubConnectDialog(
            connected = githubConnected,
            username = githubUsername,
            selectedRepo = githubSelectedRepo,
            busy = vm.githubBusy,
            errorMessage = vm.githubError,
            initialTab = gitHubDialogInitialTab,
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsHeroBanner(
    activeProviderName: String = "OpenRouter",
    totalKeysCount: Int = 0
) {
    val infiniteTransition = rememberInfiniteTransition(label = "settings_banner_anim")

    val borderRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "border_rotation"
    )
    val haloRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "halo_rotation"
    )
    val shimmerProgress by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_sweep"
    )
    val pulseFactor by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aurora_pulse"
    )
    val mascotFloatDp by infiniteTransition.animateFloat(
        initialValue = -3.5f,
        targetValue = 3.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mascot_float"
    )

    val neonCyan = Color(0xFF00D4FF)
    val electricBlue = Color(0xFF3B82F6)
    val neonViolet = Color(0xFFA855F7)
    val crownGold = Color(0xFFFBBF24)
    val bannerShape = RoundedCornerShape(22.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 176.dp)
            .clip(bannerShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF050914),
                        Color(0xFF0B142B),
                        Color(0xFF170D32)
                    )
                )
            )
            .testTag("settings_hero_banner")
    ) {
        // Animated cyber-circuit & aurora backdrop
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height

            // 1. Breathing aurora radial glows
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        neonCyan.copy(alpha = 0.20f + 0.12f * pulseFactor),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.22f + 0.08f * pulseFactor), h * 0.25f),
                    radius = w * 0.48f
                ),
                radius = w * 0.48f,
                center = Offset(w * (0.22f + 0.08f * pulseFactor), h * 0.25f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        neonViolet.copy(alpha = 0.24f + 0.12f * (1f - pulseFactor)),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.84f, h * (0.52f - 0.08f * pulseFactor)),
                    radius = w * 0.44f
                ),
                radius = w * 0.44f,
                center = Offset(w * 0.84f, h * (0.52f - 0.08f * pulseFactor))
            )

            // 2. Subtle circuit trace lines echoing the Ayan Agent logo
            val circuitColor = neonCyan.copy(alpha = 0.16f + 0.10f * pulseFactor)
            val trace1 = Path().apply {
                moveTo(0f, h * 0.24f)
                lineTo(w * 0.16f, h * 0.24f)
                lineTo(w * 0.22f, h * 0.38f)
                lineTo(w * 0.46f, h * 0.38f)
            }
            drawPath(trace1, color = circuitColor, style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round))

            val trace2 = Path().apply {
                moveTo(0f, h * 0.72f)
                lineTo(w * 0.12f, h * 0.72f)
                lineTo(w * 0.19f, h * 0.58f)
                lineTo(w * 0.38f, h * 0.58f)
            }
            drawPath(trace2, color = neonViolet.copy(alpha = 0.18f), style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round))

            // Traveling energy pulse dot along top trace
            val pulseX = (w * ((shimmerProgress + 0.35f) / 1.70f)).coerceIn(0f, w * 0.55f)
            val pulseY = if (pulseX < w * 0.16f) h * 0.24f else h * 0.38f
            drawCircle(
                color = neonCyan.copy(alpha = 0.85f),
                radius = 2.6.dp.toPx(),
                center = Offset(pulseX, pulseY)
            )

            // 3. Twinkling 4-point star sparkles
            val starAlpha = 0.35f + 0.55f * pulseFactor
            val stars = listOf(
                Offset(w * 0.54f, h * 0.18f) to 5.dp.toPx(),
                Offset(w * 0.62f, h * 0.78f) to 4.dp.toPx(),
                Offset(w * 0.46f, h * 0.24f) to 3.dp.toPx()
            )
            stars.forEachIndexed { idx, (pos, r) ->
                val a = if (idx % 2 == 0) starAlpha else (1.25f - starAlpha).coerceIn(0.2f, 0.9f)
                val starColor = if (idx == 1) neonViolet.copy(alpha = a) else neonCyan.copy(alpha = a)
                drawLine(starColor, Offset(pos.x - r, pos.y), Offset(pos.x + r, pos.y), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                drawLine(starColor, Offset(pos.x, pos.y - r), Offset(pos.x, pos.y + r), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
            }

            // 4. Sweeping diagonal glass light beam
            val beamX = w * shimmerProgress
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        neonCyan.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.11f),
                        neonViolet.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    start = Offset(beamX - w * 0.24f, 0f),
                    end = Offset(beamX + w * 0.24f, h)
                )
            )

            // 5. Rotating holographic neon card border
            rotate(degrees = borderRotation, pivot = center) {
                drawRoundRect(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            neonCyan.copy(alpha = 0.88f),
                            electricBlue.copy(alpha = 0.55f),
                            neonViolet.copy(alpha = 0.90f),
                            crownGold.copy(alpha = 0.45f),
                            neonCyan.copy(alpha = 0.88f)
                        )
                    ),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx(), 22.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Live status badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(neonCyan.copy(alpha = 0.14f))
                        .border(
                            width = 1.dp,
                            color = neonCyan.copy(alpha = 0.45f + 0.30f * pulseFactor),
                            shape = RoundedCornerShape(999.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .graphicsLayer {
                                val s = 0.85f + 0.35f * pulseFactor
                                scaleX = s
                                scaleY = s
                            }
                            .clip(CircleShape)
                            .background(SuccessGreen)
                    )
                    Text(
                        text = "$activeProviderName • 10-STEP AI",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        ),
                        color = Color(0xFFE0F7FF),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Ayan Agent Studio",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 21.sp
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Your Smart AI Assistant & Termux Coding IDE",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = Color(0xFFA5E8FF),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BannerFeaturePill(
                        label = "Fast",
                        iconRes = R.drawable.ic_svg_bolt,
                        accent = neonCyan
                    )
                    BannerFeaturePill(
                        label = "Secure",
                        iconRes = R.drawable.ic_svg_shield_check,
                        accent = electricBlue
                    )
                    BannerFeaturePill(
                        label = if (totalKeysCount > 0) "$totalKeysCount Keys" else "Always Ready",
                        iconRes = if (totalKeysCount > 0) R.drawable.ic_svg_key else R.drawable.ic_svg_sparkle,
                        accent = neonViolet
                    )
                }
            }

            // Right side: New Ayan Agent logo inside animated orbital halo ring
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .graphicsLayer {
                        translationY = mascotFloatDp.dp.toPx()
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    // Ambient halo glow behind logo
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                neonCyan.copy(alpha = 0.32f + 0.14f * pulseFactor),
                                neonViolet.copy(alpha = 0.18f),
                                Color.Transparent
                            )
                        )
                    )
                    // Counter-rotating orbital neon ring
                    rotate(degrees = haloRotation, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    neonCyan,
                                    neonViolet,
                                    crownGold,
                                    electricBlue,
                                    neonCyan
                                )
                            ),
                            radius = (size.minDimension / 2f) - 2.dp.toPx(),
                            style = Stroke(width = 2.4.dp.toPx())
                        )
                    }
                }
                Image(
                    painter = painterResource(id = R.drawable.app_icon),
                    contentDescription = "Ayan Agent New Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .testTag("settings_banner_logo")
                )
            }
        }
    }
}

@Composable
private fun BannerFeaturePill(
    label: String,
    @DrawableRes iconRes: Int,
    accent: Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.94f)
            )
        }
    }
}

@Composable
private fun SettingsSectionContainer(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f),
                shape = RoundedCornerShape(22.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsCompactField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null
) {
    Column(modifier = modifier) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
            )
        }
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f),
                    RoundedCornerShape(12.dp)
                )
                .padding(horizontal = 12.dp)
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    maxLines = 1
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SettingsChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingDotColor: Color? = null
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surface
    val borderColor = if (selected) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        if (leadingDotColor != null) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(leadingDotColor)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = fg
        )
    }
}

@Composable
private fun AppearanceSectionCard(
    themeMode: String,
    accentTheme: String,
    onSelectTheme: (String) -> Unit,
    onSelectAccent: (String) -> Unit
) {
    SettingsSectionContainer(
        title = "Appearance",
        subtitle = "থিম ও কালার অনুযায়ী অ্যাপ ও Code Editor সাজান",
        icon = Icons.Default.Palette
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "system" to "System (Phone)",
                "light" to "Light",
                "dark" to "Dark"
            ).forEach { (id, label) ->
                SettingsChoicePill(
                    label = label,
                    selected = themeMode == id,
                    onClick = { onSelectTheme(id) },
                    modifier = Modifier.testTag("theme_mode_$id")
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppAccentPresets.forEach { preset ->
                SettingsChoicePill(
                    label = preset.label,
                    selected = accentTheme == preset.id,
                    leadingDotColor = if (preset.id == "dynamic") MaterialTheme.colorScheme.primary
                    else preset.previewColor,
                    onClick = { onSelectAccent(preset.id) },
                    modifier = Modifier.testTag("accent_theme_${preset.id}")
                )
            }
        }
    }
}

@Composable
private fun ProvidersAndKeysCard(
    allProviders: List<ProviderConfig>,
    activeProvider: ProviderConfig,
    keys: List<String>,
    keyCounts: Map<String, Int>,
    ollamaBaseUrl: String,
    ollamaConnected: Boolean,
    ollamaAccountLabel: String,
    ollamaStage: OllamaConnectStage,
    baUnlimitedUnlocked: Boolean,
    modelCount: Int,
    fetchingModels: Boolean,
    fetchModelsError: String?,
    onSelectProvider: (String) -> Unit,
    onLockBaUnlimited: () -> Unit,
    onOpenBaLoginSync: () -> Unit,
    onOpenAllProviders: () -> Unit,
    onConnectOllama: (String) -> Unit,
    onCancelOllama: () -> Unit,
    onDisconnectOllama: () -> Unit,
    onVerifyOllamaCloudKey: (String) -> Unit,
    onSaveOllamaBaseUrl: (String) -> Unit,
    onAddKey: (String) -> Unit,
    onRemoveKey: (String) -> Unit,
    onFetchAndShowModels: () -> Unit
) {
    val providerSubtitle = when {
        activeProvider.id == "ollama" -> "${activeProvider.name} • Local / Self-hosted (Key ঐচ্ছিক)"
        !activeProvider.requiresApiKey -> "${activeProvider.name} • Key ছাড়াই ফ্রি ব্যবহারযোগ্য"
        else -> "${activeProvider.name} • ${keys.size}টি key যুক্ত"
    }

    SettingsSectionContainer(
        title = "AI Provider & API Keys",
        subtitle = providerSubtitle,
        icon = Icons.Default.Key
    ) {
        // Active Provider Summary Card (zero bloated vertical stack)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = activeProvider.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        if (!activeProvider.requiresApiKey || activeProvider.freeTierNote.isNotBlank()) {
                            Text(
                                text = if (!activeProvider.requiresApiKey) "No Key / Free" else "Free Tier",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = SuccessGreen,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(SuccessGreen.copy(alpha = 0.14f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (activeProvider.freeTierNote.isNotBlank()) {
                        Text(
                            text = activeProvider.freeTierNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedButton(
                    onClick = onOpenAllProviders,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("settings_all_providers_button")
                ) {
                    Text(
                        text = "সব (${allProviders.size})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Virtualized lightweight horizontal strip for 1-tap provider switching
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(allProviders, key = { it.id }, contentType = { "provider_pill" }) { p ->
                val count = keyCounts[p.id] ?: 0
                val isBaLocked = p.id == "ba_unlimited" && !baUnlimitedUnlocked
                val label = when {
                    isBaLocked -> "${p.name} (Locked)"
                    count > 0 -> "${p.name} ($count)"
                    else -> p.name
                }
                SettingsChoicePill(
                    label = label,
                    selected = p.id == activeProvider.id,
                    leadingDotColor = when {
                        isBaLocked -> MaterialTheme.colorScheme.error
                        !p.requiresApiKey || count > 0 -> SuccessGreen
                        else -> null
                    },
                    onClick = { onSelectProvider(p.id) }
                )
            }
        }
        if (activeProvider.id == "ba_unlimited" && baUnlimitedUnlocked) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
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
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = if (keys.isNotEmpty()) SuccessGreen else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (keys.isNotEmpty()) {
                                "নিজস্ব DeepSeek Web Token সংযুক্ত (${keys.size})"
                            } else {
                                "DeepSeek Web Session সিঙ্ক করুন"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onLockBaUnlimited,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("settings_lock_ba_unlimited_button")
                        ) {
                            Text("লক করুন", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Text(
                        text = "DeepSeek ওয়েব সেশন মেয়াদোত্তীর্ণ হলে নিচের বাটনে ট্যাপ করে chat.deepseek.com-এ সাইন-ইন করলে টোকেন অটো-সেভ হবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onOpenBaLoginSync,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp)
                            .testTag("settings_ba_login_sync_button")
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("DeepSeek Login ও Token Sync", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (activeProvider.id == "ollama") {
            Spacer(modifier = Modifier.height(12.dp))
            OllamaConnectBlock(
                ollamaBaseUrl = ollamaBaseUrl,
                ollamaConnected = ollamaConnected,
                ollamaAccountLabel = ollamaAccountLabel,
                ollamaStage = ollamaStage,
                modelCount = modelCount,
                fetchingModels = fetchingModels,
                onConnect = onConnectOllama,
                onCancelConnect = onCancelOllama,
                onDisconnect = onDisconnectOllama,
                onVerifyCloudKey = onVerifyOllamaCloudKey,
                onSaveBaseUrl = onSaveOllamaBaseUrl,
                onFetchAndShowModels = onFetchAndShowModels
            )
        }

            val settingsContext = LocalContext.current
            val providerKeyUrl = activeProvider.resolvedApiKeyUrl()

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = when {
                    activeProvider.id == "ba_unlimited" -> "DeepSeek Web Token — BA UNLIMITED"
                    activeProvider.requiresApiKey -> "API Keys — ${activeProvider.name}"
                    else -> "API Keys — ${activeProvider.name} (ঐচ্ছিক / Optional)"
                },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            )
        Text(
            text = when {
                activeProvider.id == "ba_unlimited" ->
                    "উপরের DeepSeek Login বাটন দিয়ে অটো-সিঙ্ক করুন অথবা userToken পেস্ট করে যোগ করুন।"
                activeProvider.id == "ollama" ->
                    "লোকাল Ollama-তে API key ছাড়াই চলবে। Ollama Cloud বা প্রোটেক্টেড সার্ভার হলে key দিন।"
                !activeProvider.requiresApiKey ->
                    "এই প্রোভাইডারে কোনো API key ছাড়াই ফ্রি ব্যবহার করতে পারবেন (চাইলে নিচে key যোগ করতে পারেন)।"
                else ->
                    "এক প্রোভাইডারের অনেকগুলো key রাখা যাবে (অটো fallback সহ)।"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
        )

        if (providerKeyUrl.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { OllamaConnector.openUrlInChrome(settingsContext, providerKeyUrl) }
                    .testTag("settings_open_provider_url_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInBrowser,
                        contentDescription = "Open ${activeProvider.name} in Chrome",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${activeProvider.name} সাইট খুলুন (Chrome) — API Key তৈরি করুন",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = providerKeyUrl,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Open ›",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        keys.forEach { key ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        RoundedCornerShape(10.dp)
                    )
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
            ) {
                Text(
                    text = if (key.length > 10) key.take(6) + "••••" + key.takeLast(4) else "••••",
                    modifier = Modifier.weight(1f),
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.bodySmall
                )
                IconButton(onClick = { onRemoveKey(key) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove key")
                }
            }
        }

        ApiKeyInputAndFetchBlock(
            requiresApiKey = activeProvider.requiresApiKey,
            hasKeys = keys.isNotEmpty(),
            fetchingModels = fetchingModels,
            fetchModelsError = fetchModelsError,
            modelCount = modelCount,
            onAddKey = onAddKey,
            onFetchModels = onFetchAndShowModels
        )
    }
}

@Composable
private fun OllamaConnectBlock(
    ollamaBaseUrl: String,
    ollamaConnected: Boolean,
    ollamaAccountLabel: String,
    ollamaStage: OllamaConnectStage,
    modelCount: Int,
    fetchingModels: Boolean,
    onConnect: (String) -> Unit,
    onCancelConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onVerifyCloudKey: (String) -> Unit,
    onSaveBaseUrl: (String) -> Unit,
    onFetchAndShowModels: () -> Unit
) {
    val context = LocalContext.current
    var ollamaUrlInput by remember(ollamaBaseUrl) { mutableStateOf(ollamaBaseUrl) }
    var cloudKeyPasteInput by remember { mutableStateOf("") }

    val isConnectedNow = ollamaConnected || ollamaStage is OllamaConnectStage.Connected
    val connectedLabel = (ollamaStage as? OllamaConnectStage.Connected)?.accountLabel
        ?: ollamaAccountLabel.ifBlank { "Ollama Connected" }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (isConnectedNow) SuccessGreen.copy(alpha = 0.10f)
                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                )
                .border(
                    width = 1.dp,
                    color = if (isConnectedNow) SuccessGreen.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Ollama Connect System",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                if (isConnectedNow) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_svg_check_circle),
                            contentDescription = "Connected",
                            tint = SuccessGreen,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Connected",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = SuccessGreen
                        )
                    }
                }
            }

            when (val st = ollamaStage) {
                is OllamaConnectStage.Probing -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Ollama সার্ভার যাচাই হচ্ছে (${st.targetUrl})…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                is OllamaConnectStage.WaitingInChrome -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = if (st.isCloudKeyFlow) {
                                "Chrome খোলা হয়েছে — লগইন করে API key তৈরি/কপি করে অ্যাপে ফিরলেই অটো কানেক্ট ও মডেল ফেচ হবে।"
                            } else {
                                "Chrome খোলা হয়েছে — Connect চাপলেই অটো অ্যাপে ফিরে এসে মডেল লোড হবে।"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (st.isCloudKeyFlow) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SettingsCompactField(
                                value = cloudKeyPasteInput,
                                onValueChange = { cloudKeyPasteInput = it },
                                placeholder = "Ollama Key Paste করুন",
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    onVerifyCloudKey(cloudKeyPasteInput)
                                    cloudKeyPasteInput = ""
                                },
                                enabled = cloudKeyPasteInput.isNotBlank()
                            ) {
                                Text("Verify")
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { OllamaConnector.openUrlInChrome(context, st.chromeUrl) }
                        ) {
                            Text("Chrome আবার খুলুন")
                        }
                        TextButton(onClick = onCancelConnect) {
                            Text("বাতিল")
                        }
                    }
                }
                else -> {
                    if (isConnectedNow) {
                        Text(
                            text = "$connectedLabel • ${modelCount}টি মডেল প্রস্তুত",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onFetchAndShowModels,
                                enabled = !fetchingModels,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Models দেখুন ($modelCount)")
                            }
                            OutlinedButton(
                                onClick = onDisconnect,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Disconnect")
                            }
                        }
                    } else {
                        Text(
                            text = "Connect চাপলে সাথে সাথে Chrome খুলবে, অনুমোদন শেষ হলে অটো অ্যাপে ফিরে মডেল লোড হয়ে যাবে।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (st is OllamaConnectStage.Failed) {
                            Text(
                                text = st.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Button(
                            onClick = { onConnect(ollamaUrlInput) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_connect_ollama_button")
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Connect Ollama (Chrome)")
                        }
                    }
                }
            }
        }

        Text(
            text = "Ollama Server URL",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SettingsCompactField(
                value = ollamaUrlInput,
                onValueChange = { ollamaUrlInput = it },
                placeholder = DEFAULT_OLLAMA_BASE_URL,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_ollama_url_input")
            )
            Button(
                onClick = { onSaveBaseUrl(ollamaUrlInput) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("settings_save_ollama_url_button")
            ) {
                Text("Save")
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "http://127.0.0.1:11434" to "Localhost",
                "http://10.0.2.2:11434" to "Emulator Host",
                "https://ollama.com" to "Ollama Cloud"
            ).forEach { (presetUrl, presetLabel) ->
                SettingsChoicePill(
                    label = presetLabel,
                    selected = ollamaBaseUrl.trimEnd('/') == presetUrl,
                    onClick = {
                        ollamaUrlInput = presetUrl
                        onSaveBaseUrl(presetUrl)
                    }
                )
            }
        }
    }
}

@Composable
private fun ApiKeyInputAndFetchBlock(
    requiresApiKey: Boolean,
    hasKeys: Boolean,
    fetchingModels: Boolean,
    fetchModelsError: String?,
    modelCount: Int,
    onAddKey: (String) -> Unit,
    onFetchModels: () -> Unit
) {
    var newKey by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingsCompactField(
                value = newKey,
                onValueChange = { newKey = it },
                placeholder = if (requiresApiKey) "নতুন API key লিখুন…" else "Optional API key…",
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_new_key_input")
            )
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(
                onClick = {
                    onAddKey(newKey)
                    newKey = ""
                },
                modifier = Modifier.testTag("settings_add_key_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add key")
            }
        }

        if (!requiresApiKey || hasKeys) {
            Button(
                onClick = onFetchModels,
                enabled = !fetchingModels,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fetch_all_models_button")
            ) {
                if (fetchingModels) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("মডেল লোড হচ্ছে…")
                } else {
                    Icon(Icons.Default.CloudDownload, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (modelCount == 0) "All Models Fetch করুন (Search + List)"
                        else "All Models দেখুন / Refresh (${modelCount}টি)"
                    )
                }
            }
            if (!fetchModelsError.isNullOrBlank()) {
                Text(
                    text = fetchModelsError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun ModelAndFallbackCard(
    model: String,
    defaultModel: String,
    fallbackOn: Boolean,
    onModelChange: (String) -> Unit,
    onBrowseModels: () -> Unit,
    onFallbackChange: (Boolean) -> Unit
) {
    SettingsSectionContainer(
        title = "Model & Multi-key Fallback",
        subtitle = "সক্রিয় মডেল ও রেট-লিমিট প্রোটেকশন",
        icon = Icons.Default.Memory
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            SettingsCompactField(
                value = model,
                onValueChange = onModelChange,
                placeholder = "Default: $defaultModel",
                label = "Active Model ID",
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onBrowseModels,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .padding(top = 18.dp)
                    .testTag("settings_browse_models_button")
            ) {
                Icon(Icons.Default.Search, contentDescription = "Select model", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Models")
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Multi-key fallback", style = MaterialTheme.typography.titleSmall)
                Text(
                    "লিমিট লাগলে অটো পরের key-তে যাবে, সেশন সেভ থাকবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = fallbackOn, onCheckedChange = onFallbackChange)
        }
    }
}

@Composable
private fun AgentEffortSectionCard(
    selectedEffort: AgentEffort,
    onSelectEffort: (AgentEffort) -> Unit
) {
    SettingsSectionContainer(
        title = "AI Reasoning Effort",
        subtitle = "চিন্তাভাবনার গভীরতা ও সর্বোচ্চ টুল স্টেপ নির্ধারণ করুন",
        icon = Icons.Default.Psychology
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AgentEffort.entries.forEach { effort ->
                M3SelectableOptionCard(
                    selected = effort == selectedEffort,
                    title = effort.label,
                    subtitle = effort.subtitle,
                    badge = "${effort.maxSteps} Steps",
                    icon = Icons.Default.Bolt,
                    onClick = { onSelectEffort(effort) },
                    modifier = Modifier.testTag("settings_effort_${effort.id}")
                )
            }
        }
    }
}

@Composable
private fun AlwaysOnBackgroundSectionCard() {
    val context = LocalContext.current
    var isIgnoringBattery by remember {
        mutableStateOf(
            runCatching {
                val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as? PowerManager
                pm?.isIgnoringBatteryOptimizations(context.packageName) == true
            }.getOrDefault(false)
        )
    }

    val batteryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        isIgnoringBattery = runCatching {
            val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        }.getOrDefault(false)
    }

    SettingsSectionContainer(
        title = "স্ক্রিন-অফ ও ব্যাকগ্রাউন্ড সচল রাখা",
        subtitle = "ফোন লক বা স্ক্রিন বন্ধ থাকলেও AI কাজ অব্যাহত থাকবে",
        icon = Icons.Default.BatteryChargingFull
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isIgnoringBattery) {
                    SuccessGreen.copy(alpha = 0.12f)
                } else {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                },
                border = BorderStroke(
                    1.dp,
                    if (isIgnoringBattery) SuccessGreen.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isIgnoringBattery) Icons.Default.CheckCircle else Icons.Default.BatteryChargingFull,
                        contentDescription = null,
                        tint = if (isIgnoringBattery) SuccessGreen else MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isIgnoringBattery) {
                                "Unrestricted Background সক্রিয়"
                            } else {
                                "Battery Optimization চালু আছে"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = if (isIgnoringBattery) {
                                "CPU ও Wi-Fi WakeLock চালু থাকায় স্ক্রিন বন্ধ থাকলেও উত্তর সম্পূর্ণ হবে।"
                            } else {
                                "স্ক্রিন-অফ অবস্থায় দীর্ঘ কাজ নির্বিঘ্নে চালাতে Battery Optimization থেকে ছাড় দিন।"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    M3StatusPill(
                        label = if (isIgnoringBattery) "সক্রিয়" else "সীমিত",
                        containerColor = if (isIgnoringBattery) SuccessGreen.copy(alpha = 0.18f)
                        else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        contentColor = if (isIgnoringBattery) SuccessGreen else MaterialTheme.colorScheme.error
                    )
                }
            }
            if (!isIgnoringBattery) {
                Button(
                    onClick = {
                        runCatching {
                            batteryLauncher.launch(
                                Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_battery_unrestricted_button")
                ) {
                    Icon(Icons.Default.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Battery Optimization ছাড় দিন")
                }
            }
        }
    }
}

@Composable
private fun CustomProviderCard(
    onAddCustomProvider: (String, String, String) -> Unit
) {
    var customName by remember { mutableStateOf("") }
    var customUrl by remember { mutableStateOf("") }
    var customModel by remember { mutableStateOf("") }

    SettingsSectionContainer(
        title = "Custom Provider যোগ করুন",
        subtitle = "যেকোনো OpenAI-compatible API endpoint",
        icon = Icons.Default.Extension
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsCompactField(
                value = customName,
                onValueChange = { customName = it },
                placeholder = "নাম (যেমন: My Provider)"
            )
            SettingsCompactField(
                value = customUrl,
                onValueChange = { customUrl = it },
                placeholder = "Base URL (OpenAI-compatible)"
            )
            SettingsCompactField(
                value = customModel,
                onValueChange = { customModel = it },
                placeholder = "Default model"
            )
            Button(
                onClick = {
                    if (customName.isNotBlank() && customUrl.isNotBlank()) {
                        onAddCustomProvider(customName, customUrl, customModel)
                        customName = ""
                        customUrl = ""
                        customModel = ""
                    }
                },
                shape = RoundedCornerShape(12.dp)
            ) { Text("Add custom provider") }
        }
    }
}

@Composable
private fun ApiKeyBackupSectionCard(
    totalKeysCount: Int,
    providerWithKeysCount: Int,
    busy: Boolean,
    statusMessage: String?,
    statusSuccess: Boolean,
    onExportJson: () -> Unit,
    onExportTxt: () -> Unit,
    onImportFile: () -> Unit
) {
    SettingsSectionContainer(
        title = "API Keys Backup (Import / Export)",
        subtitle = "অ্যাপ আনইনস্টল করলেও JSON বা TXT ফাইলে সব fallback key সেভ ও রিস্টোর করুন",
        icon = Icons.Default.UploadFile
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        RoundedCornerShape(12.dp)
                    )
            ) {
                Text(
                    text = if (totalKeysCount > 0) {
                        "মোট ${totalKeysCount}টি API key (${providerWithKeysCount}টি প্রোভাইডারে) ব্যাকআপের জন্য প্রস্তুত"
                    } else {
                        "এখনও কোনো API key যোগ করা হয়নি — আগে ইম্পোর্ট বা যোগ করুন"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onExportJson,
                    enabled = !busy && totalKeysCount > 0,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_export_json_button")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onExportTxt,
                    enabled = !busy && totalKeysCount > 0,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_export_txt_button")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export TXT", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Button(
                onClick = onImportFile,
                enabled = !busy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_import_keys_button")
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("প্রসেস হচ্ছে…")
                } else {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import Keys (.json / .txt)")
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (statusSuccess) SuccessGreen.copy(alpha = 0.12f)
                    else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_backup_status_banner")
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (statusSuccess) SuccessGreen else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RuntimeHeaderCard(
    runtimeBypassed: Boolean,
    onToggleBypass: (Boolean) -> Unit
) {
    SettingsSectionContainer(
        title = "প্রোগ্রামিং রানটাইম ম্যানেজমেন্ট",
        subtitle = "টার্মিনাল আগে থেকেই প্রস্তুত — প্রয়োজন অনুযায়ী Python, PHP, Node, Java ও Kotlin ইনস্টল করুন",
        icon = Icons.Default.Terminal
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (runtimeBypassed) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.surface
                )
                .border(
                    1.dp,
                    if (runtimeBypassed) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    RoundedCornerShape(12.dp)
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Runtime ছাড়াই চলুন (Skip Mode)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = if (runtimeBypassed) {
                        "চালু: Python/Node ইনস্টল ছাড়াই অ্যাপ চলবে — পরে চাইলে ইনস্টল করতে পারবেন"
                    } else {
                        "বন্ধ: প্রয়োজন হলে এটি চালু করে টুল ইনস্টল এড়িয়ে চলতে পারবেন"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = runtimeBypassed,
                onCheckedChange = onToggleBypass,
                modifier = Modifier.testTag("settings_runtime_bypass_switch")
            )
        }
    }
}

@Composable
private fun RuntimeRowCard(
    runtime: RuntimeItem,
    state: InstallState,
    progress: Float = 0f,
    progressDetail: String? = null,
    onInstallOrReinstall: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${runtime.name} ${runtime.version}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                val pct = (progress.coerceIn(0f, 1f) * 100).toInt()
                Text(
                    text = when (state) {
                        InstallState.DONE -> "ইনস্টল হয়েছে"
                        InstallState.INSTALLING -> progressDetail ?: if (pct > 0) "ইনস্টল হচ্ছে… $pct%" else "ইনস্টল হচ্ছে…"
                        InstallState.FAILED -> "ব্যর্থ — আবার চেষ্টা করুন"
                        InstallState.NOT_INSTALLED -> "ইনস্টল করা হয়নি"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when (state) {
                        InstallState.DONE -> MaterialTheme.colorScheme.primary
                        InstallState.FAILED -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            when (state) {
                InstallState.DONE -> IconButton(onClick = onInstallOrReinstall) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Reinstall",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                InstallState.INSTALLING -> CircularProgressIndicator(
                    modifier = Modifier
                        .size(32.dp)
                        .padding(4.dp),
                    strokeWidth = 2.dp
                )
                else -> OutlinedButton(
                    onClick = onInstallOrReinstall,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("Install", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (state == InstallState.INSTALLING) {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun RuntimeFooterSection(
    runtimeLog: List<String>,
    onOpenSetup: () -> Unit,
    onClearLog: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = onOpenSetup,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_open_setup_button")
        ) {
            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Setup Wizard খুলুন (সবগুলো একসাথে ইনস্টল / স্কিপ)")
        }

        if (runtimeLog.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0A0E16))
                    .border(1.dp, Color(0xFF283548), RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Runtime log (${runtimeLog.size} লাইন)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onClearLog) {
                        Text("Clear", color = MaterialTheme.colorScheme.primary)
                    }
                }
                runtimeLog.takeLast(10).forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = Color(0xFFCBD5E1),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DeveloperSectionCard(
    onOpenDeveloperInfo: () -> Unit
) {
    SettingsSectionContainer(
        title = "Developer",
        subtitle = "ডেভেলপার পরিচিতি ও প্রোফাইল",
        icon = Icons.Default.Person
    ) {
        Surface(
            onClick = onOpenDeveloperInfo,
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .testTag("settings_developer_info_item")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.dev_alamin_logo),
                    contentDescription = "Developer Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), CircleShape)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Developer Info",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "MD ALAMIN ISLAM • বিস্তারিত দেখতে ক্লিক করুন",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open Developer Info",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun GitHubSectionCard(
    connected: Boolean,
    username: String,
    selectedRepo: String,
    selectedBranch: String,
    repoCount: Int,
    onDirectAuthorize: () -> Unit,
    onOpenConnect: () -> Unit,
    onOpenRepoPicker: () -> Unit
) {
    SettingsSectionContainer(
        title = "GitHub কানেকশন ও রিপোজিটরি",
        subtitle = "সংযুক্ত থাকলে AI এজেন্ট সরাসরি গিটহাব কোড পড়তে, লিখতে ও ইস্যু/PR চালাতে পারবে",
        icon = Icons.Default.Code
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (connected) SuccessGreen.copy(alpha = 0.08f)
            else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
            border = BorderStroke(
                width = 1.dp,
                color = if (connected) SuccessGreen.copy(alpha = 0.42f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_github_status_card")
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
                        imageVector = if (connected) Icons.Default.CheckCircle else Icons.Default.LinkOff,
                        contentDescription = null,
                        tint = if (connected) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (connected) "সংযুক্ত: @$username" else "ডিসকানেক্টেড — GitHub অ্যাক্সেস বন্ধ",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (connected) SuccessGreen else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (connected && repoCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "$repoCount repos",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                if (connected) {
                    Text(
                        text = if (selectedRepo.isNotBlank()) {
                            "সক্রিয় রিপোজিটরি: $selectedRepo ($selectedBranch)"
                        } else {
                            "কোনো রিপোজিটরি সিলেক্ট করা হয়নি — নিচ থেকে সিলেক্ট করুন"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "GitHub কানেক্ট না থাকলে এজেন্ট কোনো GitHub টুল বা রিপোজিটরি অ্যাক্সেস করতে পারবে না।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (connected) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenRepoPicker,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("settings_github_select_repo_button")
                ) {
                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (selectedRepo.isNotBlank()) "Repo পরিবর্তন" else "Repo সিলেক্ট",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onOpenConnect,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_github_manage_button")
                ) {
                    Text("Account")
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onDirectAuthorize,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_github_authorize_button")
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Authorize দিয়ে কানেক্ট", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onOpenConnect,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_github_connect_button")
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Token দিয়ে কানেক্ট", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun BaDeepSeekLoginDialog(
    onTokenSynced: (token: String, cookieHeader: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var checkingStatus by remember { mutableStateOf("chat.deepseek.com-এ লগইন করুন — সাইন-ইন শেষ হলে টোকেন অটো-সিঙ্ক হবে") }
    var syncedAlready by remember { mutableStateOf(false) }

    fun probeToken(wv: WebView?, manualTrigger: Boolean) {
        if (wv == null || syncedAlready) return
        wv.evaluateJavascript("(function(){try{return localStorage.getItem('userToken')||'';}catch(e){return '';}})()") { raw ->
            val decoded = runCatching {
                Gson().fromJson(raw, String::class.java)
            }.getOrNull().orEmpty()
            val token = BaUnlimitedClient.extractUserToken(decoded)
            if (token.isNotBlank() && token.length >= 16) {
                syncedAlready = true
                val cookies = runCatching {
                    CookieManager.getInstance().getCookie("https://chat.deepseek.com")
                }.getOrNull()
                onTokenSynced(token, cookies)
            } else if (manualTrigger) {
                checkingStatus = "এখনও লগইন সম্পন্ন হয়নি। আগে chat.deepseek.com-এ লগইন করুন।"
            }
        }
    }

    LaunchedEffect(webViewRef) {
        while (!syncedAlready) {
            delay(1600L)
            probeToken(webViewRef, manualTrigger = false)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { webViewRef?.destroy() }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DeepSeek Login & Token Sync",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = checkingStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(onClick = { probeToken(webViewRef, manualTrigger = true) }) {
                            Text("Sync Now", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    probeToken(view, manualTrigger = false)
                                }
                            }
                            loadUrl("https://chat.deepseek.com/")
                            webViewRef = this
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }
    }
}
