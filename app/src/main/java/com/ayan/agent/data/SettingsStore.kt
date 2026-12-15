package com.ayan.agent.data

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.documentfile.provider.DocumentFile
import com.ayan.agent.data.github.GitHubAccount
import com.ayan.agent.data.github.GitHubRepo
import com.ayan.agent.data.provider.DEFAULT_OLLAMA_BASE_URL
import com.ayan.agent.data.provider.ModelInfo
import com.ayan.agent.data.provider.ProviderConfig
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ayan_agent")

private val sharedSettingsGson = Gson()

object PrefKeys {
    val SETUP_DONE = booleanPreferencesKey("setup_done")
    val PROVIDER_ID = stringPreferencesKey("provider_id")
    val API_KEYS_JSON = stringPreferencesKey("api_keys_json")
    val MODEL_ID = stringPreferencesKey("model_id")
    val WORK_FOLDER_URI = stringPreferencesKey("work_folder_uri")
    val WORK_FOLDER_PATH = stringPreferencesKey("work_folder_path")
    val WORK_FOLDER_NAME = stringPreferencesKey("work_folder_name")
    val MULTI_KEY_FALLBACK = booleanPreferencesKey("multi_key_fallback")
    val CUSTOM_PROVIDERS_JSON = stringPreferencesKey("custom_providers_json")
    val FETCHED_MODELS_JSON = stringPreferencesKey("fetched_models_json")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val ACCENT_THEME = stringPreferencesKey("accent_theme")
    val AUTO_APPROVE = booleanPreferencesKey("auto_approve")
    val OLLAMA_BASE_URL = stringPreferencesKey("ollama_base_url")
    val OLLAMA_CONNECTED = booleanPreferencesKey("ollama_connected")
    val OLLAMA_ACCOUNT_LABEL = stringPreferencesKey("ollama_account_label")
    val RUNTIME_BYPASSED = booleanPreferencesKey("runtime_bypassed")
    val VOICE_LANGUAGE_MODE = stringPreferencesKey("voice_language_mode")
    val GITHUB_CONNECTED = booleanPreferencesKey("github_connected")
    val GITHUB_TOKEN = stringPreferencesKey("github_token")
    val GITHUB_USERNAME = stringPreferencesKey("github_username")
    val GITHUB_DISPLAY_NAME = stringPreferencesKey("github_display_name")
    val GITHUB_AVATAR_URL = stringPreferencesKey("github_avatar_url")
    val GITHUB_SELECTED_REPO = stringPreferencesKey("github_selected_repo")
    val GITHUB_SELECTED_BRANCH = stringPreferencesKey("github_selected_branch")
    val GITHUB_REPOS_JSON = stringPreferencesKey("github_repos_json")
    val GITHUB_OAUTH_CLIENT_ID = stringPreferencesKey("github_oauth_client_id")
    val GITHUB_OAUTH_CLIENT_SECRET = stringPreferencesKey("github_oauth_client_secret")
    val BA_UNLIMITED_UNLOCKED = booleanPreferencesKey("ba_unlimited_unlocked")
    val AGENT_EFFORT = stringPreferencesKey("agent_effort")
}

enum class AgentEffort(
    val id: String,
    val label: String,
    val shortLabel: String,
    val subtitle: String,
    val maxSteps: Int,
    val reasoningEffortParam: String,
    val anthropicThinkingBudget: Int,
    val anthropicMaxTokens: Int,
    val openAiMaxTokens: Int
) {
    LOW(
        id = "low",
        label = "Low",
        shortLabel = "Low",
        subtitle = "দ্রুত উত্তর ও কম টুল স্টেপ",
        maxSteps = 20,
        reasoningEffortParam = "low",
        anthropicThinkingBudget = 0,
        anthropicMaxTokens = 4096,
        openAiMaxTokens = 4096
    ),
    MEDIUM(
        id = "medium",
        label = "Medium",
        shortLabel = "Med",
        subtitle = "গতি ও গভীরতার ভারসাম্য (ডিফল্ট)",
        maxSteps = 35,
        reasoningEffortParam = "medium",
        anthropicThinkingBudget = 2048,
        anthropicMaxTokens = 8192,
        openAiMaxTokens = 8192
    ),
    HIGH(
        id = "high",
        label = "High",
        shortLabel = "High",
        subtitle = "গভীর বিশ্লেষণ ও জটিল কোডিং",
        maxSteps = 50,
        reasoningEffortParam = "high",
        anthropicThinkingBudget = 6000,
        anthropicMaxTokens = 16384,
        openAiMaxTokens = 16384
    ),
    MAX(
        id = "max",
        label = "Max",
        shortLabel = "Max",
        subtitle = "সর্বোচ্চ থিংকিং ও ডিপ অটোমেশন",
        maxSteps = 75,
        reasoningEffortParam = "high",
        anthropicThinkingBudget = 12000,
        anthropicMaxTokens = 32768,
        openAiMaxTokens = 24576
    );

    companion object {
        fun fromId(raw: String?): AgentEffort =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: MEDIUM
    }
}

/**
 * Optimized DataStore wrapper:
 * - Every flow is distinctUntilChanged() so unrelated key writes never trigger UI recompositions.
 * - Heavy JSON parsing (fetched models, custom providers, API keys) runs on Dispatchers.Default.
 */
class SettingsStore(private val context: Context) {

    val setupDone: Flow<Boolean> =
        context.dataStore.data.map { it[PrefKeys.SETUP_DONE] ?: false }.distinctUntilChanged()

    val providerId: Flow<String> =
        context.dataStore.data.map {
            val raw = it[PrefKeys.PROVIDER_ID] ?: "openrouter"
            if (raw == "in_agent_unlimited") "openrouter" else raw
        }.distinctUntilChanged()

    val apiKeysJson: Flow<String> =
        context.dataStore.data.map { it[PrefKeys.API_KEYS_JSON] ?: "{}" }.distinctUntilChanged()

    val apiKeysMap: Flow<Map<String, List<String>>> =
        apiKeysJson
            .map { raw ->
                val listType = TypeToken.getParameterized(List::class.java, String::class.java).type
                val type = TypeToken.getParameterized(Map::class.java, String::class.java, listType).type
                runCatching { sharedSettingsGson.fromJson<Map<String, List<String>>>(raw, type) }
                    .getOrNull() ?: emptyMap()
            }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    val modelId: Flow<String> =
        context.dataStore.data.map {
            if (it[PrefKeys.PROVIDER_ID] == "in_agent_unlimited" && it[PrefKeys.MODEL_ID] == "default") {
                ""
            } else {
                it[PrefKeys.MODEL_ID] ?: ""
            }
        }.distinctUntilChanged()

    val workFolderUri: Flow<String?> =
        context.dataStore.data.map { it[PrefKeys.WORK_FOLDER_URI] }.distinctUntilChanged()

    val workFolderPath: Flow<String?> =
        context.dataStore.data.map { it[PrefKeys.WORK_FOLDER_PATH] }.distinctUntilChanged()

    val workFolderName: Flow<String?> =
        context.dataStore.data.map { it[PrefKeys.WORK_FOLDER_NAME] }.distinctUntilChanged()

    val multiKeyFallback: Flow<Boolean> =
        context.dataStore.data.map { it[PrefKeys.MULTI_KEY_FALLBACK] ?: true }.distinctUntilChanged()

    /** When true, file writes/deletes and shell commands run without prompting; when false, always asks approval. */
    val autoApprove: Flow<Boolean> =
        context.dataStore.data.map { it[PrefKeys.AUTO_APPROVE] ?: false }.distinctUntilChanged()

    /** Base URL for local, LAN, or cloud Ollama server. */
    val ollamaBaseUrl: Flow<String> =
        context.dataStore.data
            .map { it[PrefKeys.OLLAMA_BASE_URL]?.takeIf { url -> url.isNotBlank() } ?: DEFAULT_OLLAMA_BASE_URL }
            .distinctUntilChanged()

    val ollamaConnected: Flow<Boolean> =
        context.dataStore.data.map { it[PrefKeys.OLLAMA_CONNECTED] ?: false }.distinctUntilChanged()

    val ollamaAccountLabel: Flow<String> =
        context.dataStore.data.map { it[PrefKeys.OLLAMA_ACCOUNT_LABEL] ?: "" }.distinctUntilChanged()

    /** When true, the user opted to bypass Termux bootstrap/runtime install and use the app without them. */
    val runtimeBypassed: Flow<Boolean> =
        context.dataStore.data.map { it[PrefKeys.RUNTIME_BYPASSED] ?: false }.distinctUntilChanged()

    val voiceLanguageMode: Flow<String> =
        context.dataStore.data.map { it[PrefKeys.VOICE_LANGUAGE_MODE] ?: "auto" }.distinctUntilChanged()

    /** "system" (follow phone), "light", or "dark" */
    val themeMode: Flow<String> =
        context.dataStore.data.map { it[PrefKeys.THEME_MODE] ?: "system" }.distinctUntilChanged()

    /** "dynamic" (phone Material You color), "purple", "blue", "teal", "rose", or "amber" */
    val accentTheme: Flow<String> =
        context.dataStore.data.map { it[PrefKeys.ACCENT_THEME] ?: "dynamic" }.distinctUntilChanged()

    val customProviders: Flow<List<ProviderConfig>> =
        context.dataStore.data
            .map { it[PrefKeys.CUSTOM_PROVIDERS_JSON] ?: "[]" }
            .distinctUntilChanged()
            .map { raw ->
                val type = TypeToken.getParameterized(List::class.java, ProviderConfig::class.java).type
                runCatching { sharedSettingsGson.fromJson<List<ProviderConfig>>(raw, type) }
                    .getOrNull() ?: emptyList()
            }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    val fetchedModelsMap: Flow<Map<String, List<ModelInfo>>> =
        context.dataStore.data
            .map { it[PrefKeys.FETCHED_MODELS_JSON] ?: "{}" }
            .distinctUntilChanged()
            .map { raw ->
                val listType = TypeToken.getParameterized(List::class.java, ModelInfo::class.java).type
                val type = TypeToken.getParameterized(Map::class.java, String::class.java, listType).type
                runCatching { sharedSettingsGson.fromJson<Map<String, List<ModelInfo>>>(raw, type) }
                    .getOrNull() ?: emptyMap()
            }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    val githubConnected: Flow<Boolean> =
        context.dataStore.data.map { it[PrefKeys.GITHUB_CONNECTED] ?: false }.distinctUntilChanged()

    val githubToken: Flow<String> =
        context.dataStore.data.map { it[PrefKeys.GITHUB_TOKEN] ?: "" }.distinctUntilChanged()

    val githubUsername: Flow<String> =
        context.dataStore.data.map { it[PrefKeys.GITHUB_USERNAME] ?: "" }.distinctUntilChanged()

    val githubDisplayName: Flow<String> =
        context.dataStore.data.map { it[PrefKeys.GITHUB_DISPLAY_NAME] ?: "" }.distinctUntilChanged()

    val githubAvatarUrl: Flow<String> =
        context.dataStore.data.map { it[PrefKeys.GITHUB_AVATAR_URL] ?: "" }.distinctUntilChanged()

    val githubSelectedRepo: Flow<String> =
        context.dataStore.data.map { it[PrefKeys.GITHUB_SELECTED_REPO] ?: "" }.distinctUntilChanged()

    val githubSelectedBranch: Flow<String> =
        context.dataStore.data.map { it[PrefKeys.GITHUB_SELECTED_BRANCH] ?: "" }.distinctUntilChanged()

    val githubRepos: Flow<List<GitHubRepo>> =
        context.dataStore.data
            .map { it[PrefKeys.GITHUB_REPOS_JSON] ?: "[]" }
            .distinctUntilChanged()
            .map { raw ->
                val type = TypeToken.getParameterized(List::class.java, GitHubRepo::class.java).type
                runCatching { sharedSettingsGson.fromJson<List<GitHubRepo>>(raw, type) }
                    .getOrNull() ?: emptyList()
            }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    val githubOauthClientId: Flow<String> =
        context.dataStore.data.map { it[PrefKeys.GITHUB_OAUTH_CLIENT_ID] ?: "" }.distinctUntilChanged()

    val githubOauthClientSecret: Flow<String> =
        context.dataStore.data.map { it[PrefKeys.GITHUB_OAUTH_CLIENT_SECRET] ?: "" }.distinctUntilChanged()

    val baUnlimitedUnlocked: Flow<Boolean> =
        context.dataStore.data.map { it[PrefKeys.BA_UNLIMITED_UNLOCKED] ?: false }.distinctUntilChanged()

    val agentEffort: Flow<AgentEffort> =
        context.dataStore.data.map { AgentEffort.fromId(it[PrefKeys.AGENT_EFFORT]) }.distinctUntilChanged()

    suspend fun setSetupDone(done: Boolean) {
        context.dataStore.edit { it[PrefKeys.SETUP_DONE] = done }
    }

    suspend fun setProviderId(id: String) {
        context.dataStore.edit { it[PrefKeys.PROVIDER_ID] = id }
    }

    suspend fun setApiKeysJson(json: String) {
        context.dataStore.edit { it[PrefKeys.API_KEYS_JSON] = json }
    }

    suspend fun setModelId(model: String) {
        context.dataStore.edit { it[PrefKeys.MODEL_ID] = model }
    }

    suspend fun setWorkFolderUri(uri: String) {
        val display = withContext(Dispatchers.IO) {
            resolveFolderDisplayName(context, uri = uri, path = null)
        }
        context.dataStore.edit {
            it[PrefKeys.WORK_FOLDER_URI] = uri
            it.remove(PrefKeys.WORK_FOLDER_PATH)
            it[PrefKeys.WORK_FOLDER_NAME] = display
        }
    }

    suspend fun setWorkFolderPath(path: String, displayName: String? = null) {
        val name = displayName ?: File(path).name.ifBlank { path }
        context.dataStore.edit {
            it[PrefKeys.WORK_FOLDER_PATH] = path
            it[PrefKeys.WORK_FOLDER_NAME] = name
            it.remove(PrefKeys.WORK_FOLDER_URI)
        }
    }

    suspend fun clearWorkFolder() {
        context.dataStore.edit {
            it.remove(PrefKeys.WORK_FOLDER_URI)
            it.remove(PrefKeys.WORK_FOLDER_PATH)
            it.remove(PrefKeys.WORK_FOLDER_NAME)
        }
    }

    suspend fun setMultiKeyFallback(enabled: Boolean) {
        context.dataStore.edit { it[PrefKeys.MULTI_KEY_FALLBACK] = enabled }
    }

    suspend fun setAutoApprove(enabled: Boolean) {
        context.dataStore.edit { it[PrefKeys.AUTO_APPROVE] = enabled }
    }

    suspend fun setOllamaBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/').ifBlank { DEFAULT_OLLAMA_BASE_URL }
        context.dataStore.edit { it[PrefKeys.OLLAMA_BASE_URL] = clean }
    }

    suspend fun setOllamaConnectionState(connected: Boolean, accountLabel: String?) {
        context.dataStore.edit { prefs ->
            prefs[PrefKeys.OLLAMA_CONNECTED] = connected
            if (accountLabel.isNullOrBlank()) {
                prefs.remove(PrefKeys.OLLAMA_ACCOUNT_LABEL)
            } else {
                prefs[PrefKeys.OLLAMA_ACCOUNT_LABEL] = accountLabel.trim()
            }
        }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[PrefKeys.THEME_MODE] = mode }
    }

    suspend fun setAccentTheme(accent: String) {
        context.dataStore.edit { it[PrefKeys.ACCENT_THEME] = accent }
    }

    suspend fun setCustomProviders(providers: List<ProviderConfig>) {
        val json = withContext(Dispatchers.Default) { sharedSettingsGson.toJson(providers) }
        context.dataStore.edit { it[PrefKeys.CUSTOM_PROVIDERS_JSON] = json }
    }

    suspend fun saveFetchedModels(providerId: String, models: List<ModelInfo>) {
        context.dataStore.edit { prefs ->
            val raw = prefs[PrefKeys.FETCHED_MODELS_JSON] ?: "{}"
            val listType = TypeToken.getParameterized(List::class.java, ModelInfo::class.java).type
            val type = TypeToken.getParameterized(MutableMap::class.java, String::class.java, listType).type
            val map: MutableMap<String, List<ModelInfo>> =
                runCatching { sharedSettingsGson.fromJson<MutableMap<String, List<ModelInfo>>>(raw, type) }
                    .getOrNull() ?: mutableMapOf()
            map[providerId] = models
            prefs[PrefKeys.FETCHED_MODELS_JSON] = sharedSettingsGson.toJson(map)
        }
    }

    suspend fun setRuntimeBypassed(bypassed: Boolean) {
        context.dataStore.edit { it[PrefKeys.RUNTIME_BYPASSED] = bypassed }
    }

    suspend fun setVoiceLanguageMode(modeId: String) {
        context.dataStore.edit { it[PrefKeys.VOICE_LANGUAGE_MODE] = modeId }
    }

    suspend fun setAgentEffort(effort: AgentEffort) {
        context.dataStore.edit { it[PrefKeys.AGENT_EFFORT] = effort.id }
    }

    suspend fun setGitHubConnected(account: GitHubAccount, token: String) {
        context.dataStore.edit { prefs ->
            prefs[PrefKeys.GITHUB_CONNECTED] = true
            prefs[PrefKeys.GITHUB_TOKEN] = token.trim()
            prefs[PrefKeys.GITHUB_USERNAME] = account.login
            prefs[PrefKeys.GITHUB_DISPLAY_NAME] = account.name.ifBlank { account.login }
            prefs[PrefKeys.GITHUB_AVATAR_URL] = account.avatarUrl
        }
    }

    suspend fun saveGitHubRepos(repos: List<GitHubRepo>) {
        val json = withContext(Dispatchers.Default) { sharedSettingsGson.toJson(repos) }
        context.dataStore.edit { prefs ->
            prefs[PrefKeys.GITHUB_REPOS_JSON] = json
        }
    }

    suspend fun setGitHubSelectedRepo(fullName: String, branch: String = "") {
        context.dataStore.edit { prefs ->
            val cleanRepo = fullName.trim()
            if (cleanRepo.isBlank()) {
                prefs.remove(PrefKeys.GITHUB_SELECTED_REPO)
                prefs.remove(PrefKeys.GITHUB_SELECTED_BRANCH)
            } else {
                prefs[PrefKeys.GITHUB_SELECTED_REPO] = cleanRepo
                if (branch.isBlank()) {
                    prefs.remove(PrefKeys.GITHUB_SELECTED_BRANCH)
                } else {
                    prefs[PrefKeys.GITHUB_SELECTED_BRANCH] = branch.trim()
                }
            }
        }
    }

    suspend fun clearGitHubSelectedRepo() {
        context.dataStore.edit { prefs ->
            prefs.remove(PrefKeys.GITHUB_SELECTED_REPO)
            prefs.remove(PrefKeys.GITHUB_SELECTED_BRANCH)
        }
    }

    suspend fun disconnectGitHub() {
        context.dataStore.edit { prefs ->
            prefs[PrefKeys.GITHUB_CONNECTED] = false
            prefs.remove(PrefKeys.GITHUB_TOKEN)
            prefs.remove(PrefKeys.GITHUB_USERNAME)
            prefs.remove(PrefKeys.GITHUB_DISPLAY_NAME)
            prefs.remove(PrefKeys.GITHUB_AVATAR_URL)
            prefs.remove(PrefKeys.GITHUB_SELECTED_REPO)
            prefs.remove(PrefKeys.GITHUB_SELECTED_BRANCH)
            prefs.remove(PrefKeys.GITHUB_REPOS_JSON)
        }
    }

    suspend fun setGitHubOauthClientId(clientId: String) {
        context.dataStore.edit { prefs ->
            val clean = clientId.trim()
            if (clean.isBlank()) {
                prefs.remove(PrefKeys.GITHUB_OAUTH_CLIENT_ID)
            } else {
                prefs[PrefKeys.GITHUB_OAUTH_CLIENT_ID] = clean
            }
        }
    }

    suspend fun setGitHubOauthClientSecret(clientSecret: String) {
        context.dataStore.edit { prefs ->
            val clean = clientSecret.trim()
            if (clean.isBlank()) {
                prefs.remove(PrefKeys.GITHUB_OAUTH_CLIENT_SECRET)
            } else {
                prefs[PrefKeys.GITHUB_OAUTH_CLIENT_SECRET] = clean
            }
        }
    }

    suspend fun unlockBaUnlimited(password: String): Boolean {
        val ok = verifyBaUnlimitedPassword(password)
        if (ok) {
            context.dataStore.edit { it[PrefKeys.BA_UNLIMITED_UNLOCKED] = true }
        }
        return ok
    }

    suspend fun lockBaUnlimited() {
        context.dataStore.edit { prefs ->
            prefs[PrefKeys.BA_UNLIMITED_UNLOCKED] = false
            if (prefs[PrefKeys.PROVIDER_ID] == "ba_unlimited") {
                prefs[PrefKeys.PROVIDER_ID] = "openrouter"
            }
        }
    }

    suspend fun exportApiKeyBackup(asJson: Boolean): String {
        val keys = apiKeysMap.first()
        val custom = customProviders.first()
        val activeProv = providerId.first()
        val activeModel = modelId.first()
        val fallback = multiKeyFallback.first()
        val ollamaUrl = ollamaBaseUrl.first()
        return withContext(Dispatchers.Default) {
            if (asJson) {
                ApiKeyBackupManager.exportToJson(
                    apiKeys = keys,
                    customProviders = custom,
                    activeProviderId = activeProv,
                    activeModelId = activeModel,
                    multiKeyFallback = fallback,
                    ollamaBaseUrl = ollamaUrl
                )
            } else {
                ApiKeyBackupManager.exportToTxt(
                    apiKeys = keys,
                    customProviders = custom,
                    activeProviderId = activeProv,
                    activeModelId = activeModel,
                    multiKeyFallback = fallback
                )
            }
        }
    }

    suspend fun importApiKeyBackup(
        rawContent: String,
        fallbackProviderId: String? = null
    ): ApiKeyImportResult {
        val activeProv = fallbackProviderId ?: providerId.first()
        val parsed = withContext(Dispatchers.Default) {
            ApiKeyBackupManager.parseBackup(rawContent, activeProv)
        }
        if (parsed.totalKeysCount == 0 && parsed.customProviders.isEmpty()) {
            return ApiKeyImportResult(
                success = false,
                importedKeyCount = 0,
                providerCount = 0,
                addedNewKeyCount = 0,
                message = "ফাইল থেকে কোনো বৈধ API key পাওয়া যায়নি।"
            )
        }

        val existingKeys = apiKeysMap.first()
        val (mergedKeys, addedNewCount) = withContext(Dispatchers.Default) {
            ApiKeyBackupManager.mergeKeysMaps(existingKeys, parsed.apiKeys)
        }
        val existingCustom = customProviders.first()
        val mergedCustom = if (parsed.customProviders.isEmpty()) {
            existingCustom
        } else {
            val byId = linkedMapOf<String, ProviderConfig>()
            existingCustom.forEach { byId[it.id] = it }
            parsed.customProviders.forEach { byId.putIfAbsent(it.id, it) }
            byId.values.toList()
        }

        val keysJson = withContext(Dispatchers.Default) { sharedSettingsGson.toJson(mergedKeys) }
        val customJson = withContext(Dispatchers.Default) { sharedSettingsGson.toJson(mergedCustom) }

        context.dataStore.edit { prefs ->
            prefs[PrefKeys.API_KEYS_JSON] = keysJson
            if (parsed.customProviders.isNotEmpty()) {
                prefs[PrefKeys.CUSTOM_PROVIDERS_JSON] = customJson
            }
            parsed.multiKeyFallback?.let { prefs[PrefKeys.MULTI_KEY_FALLBACK] = it }
            if (!parsed.ollamaBaseUrl.isNullOrBlank()) {
                prefs[PrefKeys.OLLAMA_BASE_URL] = parsed.ollamaBaseUrl
            }
        }

        val provCount = parsed.providerCount
        val totalImported = parsed.totalKeysCount
        val msg = if (addedNewCount > 0) {
            "${totalImported}টি API key লোড হয়েছে ($provCount টি প্রোভাইডার, $addedNewCount টি নতুন যোগ হয়েছে)!"
        } else {
            "ফাইল যাচাই সম্পন্ন — ${totalImported}টি API key আগে থেকেই সংরক্ষিত আছে।"
        }
        return ApiKeyImportResult(
            success = true,
            importedKeyCount = totalImported,
            providerCount = provCount,
            addedNewKeyCount = addedNewCount,
            message = msg
        )
    }

    suspend fun getString(key: Preferences.Key<String>, default: String = ""): String =
        context.dataStore.data.map { it[key] ?: default }.first()

    companion object {
        fun resolveFolderDisplayName(context: Context, uri: String?, path: String?): String {
            if (!path.isNullOrBlank()) {
                return File(path).name.ifBlank { path }
            }
            if (!uri.isNullOrBlank()) {
                runCatching {
                    val doc = DocumentFile.fromTreeUri(context, Uri.parse(uri))
                    if (!doc?.name.isNullOrBlank()) return doc!!.name!!
                }
                val decoded = Uri.decode(uri)
                return decoded.substringAfterLast(':').substringAfterLast('/').ifBlank { "Folder" }
            }
            return "Folder"
        }

        private const val BA_PASS_B64 = "QkEtMDc0NTQ0"

        fun verifyBaUnlimitedPassword(input: String): Boolean {
            val expected = String(
                java.util.Base64.getDecoder().decode(BA_PASS_B64),
                Charsets.UTF_8
            )
            val actual = input.trim()
            return java.security.MessageDigest.isEqual(
                actual.toByteArray(Charsets.UTF_8),
                expected.toByteArray(Charsets.UTF_8)
            )
        }
    }
}
