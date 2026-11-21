package com.ayan.agent.data

import com.ayan.agent.data.provider.BuiltInProviders
import com.ayan.agent.data.provider.ProviderConfig
import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import java.time.Instant

data class ApiKeyBackupPayload(
    val format: String = BACKUP_FORMAT_ID,
    val version: Int = 1,
    val exportedAt: String = Instant.now().toString(),
    val activeProviderId: String? = null,
    val activeModelId: String? = null,
    val multiKeyFallback: Boolean? = null,
    val ollamaBaseUrl: String? = null,
    val apiKeys: Map<String, List<String>> = emptyMap(),
    val customProviders: List<ProviderConfig> = emptyList()
) {
    companion object {
        const val BACKUP_FORMAT_ID = "ayan-agent-keys-backup"
    }
}

data class ParsedApiKeyBackup(
    val apiKeys: Map<String, List<String>>,
    val customProviders: List<ProviderConfig> = emptyList(),
    val activeProviderId: String? = null,
    val activeModelId: String? = null,
    val multiKeyFallback: Boolean? = null,
    val ollamaBaseUrl: String? = null
) {
    val totalKeysCount: Int get() = apiKeys.values.sumOf { it.size }
    val providerCount: Int get() = apiKeys.count { it.value.isNotEmpty() }
}

data class ApiKeyImportResult(
    val success: Boolean,
    val importedKeyCount: Int,
    val providerCount: Int,
    val addedNewKeyCount: Int,
    val message: String
)

/**
 * Serializes and parses API key backups (including multi-key fallback lists and custom providers)
 * in both JSON (.json) and human-readable TXT (.txt) formats.
 */
object ApiKeyBackupManager {

    private val prettyGson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

    fun exportToJson(
        apiKeys: Map<String, List<String>>,
        customProviders: List<ProviderConfig> = emptyList(),
        activeProviderId: String? = null,
        activeModelId: String? = null,
        multiKeyFallback: Boolean? = null,
        ollamaBaseUrl: String? = null
    ): String {
        val cleanedKeys = cleanKeysMap(apiKeys)
        val payload = ApiKeyBackupPayload(
            format = ApiKeyBackupPayload.BACKUP_FORMAT_ID,
            version = 1,
            exportedAt = Instant.now().toString(),
            activeProviderId = activeProviderId?.takeIf { it.isNotBlank() },
            activeModelId = activeModelId?.takeIf { it.isNotBlank() },
            multiKeyFallback = multiKeyFallback,
            ollamaBaseUrl = ollamaBaseUrl?.takeIf { it.isNotBlank() },
            apiKeys = cleanedKeys,
            customProviders = customProviders
        )
        return prettyGson.toJson(payload)
    }

    fun exportToTxt(
        apiKeys: Map<String, List<String>>,
        customProviders: List<ProviderConfig> = emptyList(),
        activeProviderId: String? = null,
        activeModelId: String? = null,
        multiKeyFallback: Boolean? = null
    ): String {
        val cleanedKeys = cleanKeysMap(apiKeys)
        return buildString {
            appendLine("# Ayan Agent API Keys Backup")
            appendLine("# Version: 1")
            appendLine("# ExportedAt: ${Instant.now()}")
            if (!activeProviderId.isNullOrBlank()) {
                appendLine("# activeProviderId=$activeProviderId")
            }
            if (!activeModelId.isNullOrBlank()) {
                appendLine("# activeModelId=$activeModelId")
            }
            if (multiKeyFallback != null) {
                appendLine("# multiKeyFallback=$multiKeyFallback")
            }
            if (customProviders.isNotEmpty()) {
                val compactJson = GsonBuilder().disableHtmlEscaping().create().toJson(customProviders)
                appendLine("# customProvidersJson=$compactJson")
            }
            appendLine()
            cleanedKeys.forEach { (providerId, keyList) ->
                if (keyList.isNotEmpty()) {
                    appendLine("[$providerId]")
                    keyList.forEach { key ->
                        appendLine(key)
                    }
                    appendLine()
                }
            }
        }.trimEnd() + "\n"
    }

    fun parseBackup(
        rawContent: String,
        fallbackProviderId: String = "openrouter"
    ): ParsedApiKeyBackup {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) {
            return ParsedApiKeyBackup(emptyMap())
        }

        // Try JSON first when content looks like JSON object/array
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            parseJsonBackup(trimmed, fallbackProviderId)?.let { return it }
        }

        return parseTxtBackup(trimmed, fallbackProviderId)
    }

    private fun parseJsonBackup(
        trimmed: String,
        fallbackProviderId: String
    ): ParsedApiKeyBackup? {
        return runCatching {
            val element: JsonElement = JsonParser.parseString(trimmed)
            when {
                element.isJsonObject -> {
                    val obj = element.asJsonObject
                    if (obj.has("apiKeys") && obj.get("apiKeys").isJsonObject) {
                        val payload = prettyGson.fromJson(obj, ApiKeyBackupPayload::class.java)
                        ParsedApiKeyBackup(
                            apiKeys = cleanKeysMap(payload.apiKeys),
                            customProviders = payload.customProviders.orEmpty(),
                            activeProviderId = payload.activeProviderId?.takeIf { it.isNotBlank() },
                            activeModelId = payload.activeModelId?.takeIf { it.isNotBlank() },
                            multiKeyFallback = payload.multiKeyFallback,
                            ollamaBaseUrl = payload.ollamaBaseUrl?.takeIf { it.isNotBlank() }
                        )
                    } else {
                        // Plain JSON object: { "openrouter": ["k1", "k2"], "gemini": "k3" }
                        val parsedMap = linkedMapOf<String, MutableList<String>>()
                        for ((provider, value) in obj.entrySet()) {
                            val list = parsedMap.getOrPut(provider.trim()) { mutableListOf() }
                            when {
                                value.isJsonArray -> {
                                    value.asJsonArray.forEach { item ->
                                        if (item.isJsonPrimitive) {
                                            val k = item.asString.trim()
                                            if (k.isNotEmpty() && k !in list) list.add(k)
                                        }
                                    }
                                }
                                value.isJsonPrimitive -> {
                                    val k = value.asString.trim()
                                    if (k.isNotEmpty() && k !in list) list.add(k)
                                }
                            }
                        }
                        ParsedApiKeyBackup(apiKeys = cleanKeysMap(parsedMap))
                    }
                }
                element.isJsonArray -> {
                    val keys = mutableListOf<String>()
                    element.asJsonArray.forEach { item ->
                        if (item.isJsonPrimitive) {
                            val k = item.asString.trim()
                            if (k.isNotEmpty() && k !in keys) keys.add(k)
                        }
                    }
                    val target = fallbackProviderId.ifBlank { "openrouter" }
                    ParsedApiKeyBackup(
                        apiKeys = if (keys.isEmpty()) emptyMap() else mapOf(target to keys)
                    )
                }
                else -> null
            }
        }.getOrNull()
    }

    private fun parseTxtBackup(
        trimmed: String,
        fallbackProviderId: String
    ): ParsedApiKeyBackup {
        val knownIds = BuiltInProviders.list.map { it.id }.toSet()
        val parsedMap = linkedMapOf<String, MutableList<String>>()
        var currentSection: String? = null
        var activeProviderId: String? = null
        var activeModelId: String? = null
        var multiKeyFallback: Boolean? = null
        var customProviders: List<ProviderConfig> = emptyList()

        trimmed.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach

            if (line.startsWith("#") || line.startsWith("//")) {
                val meta = line.removePrefix("#").removePrefix("//").trim()
                when {
                    meta.startsWith("activeProviderId=") ->
                        activeProviderId = meta.substringAfter("activeProviderId=").trim().ifBlank { null }
                    meta.startsWith("activeModelId=") ->
                        activeModelId = meta.substringAfter("activeModelId=").trim().ifBlank { null }
                    meta.startsWith("multiKeyFallback=") ->
                        multiKeyFallback = meta.substringAfter("multiKeyFallback=").trim().toBooleanStrictOrNull()
                    meta.startsWith("customProvidersJson=") -> {
                        val json = meta.substringAfter("customProvidersJson=").trim()
                        val type = TypeToken.getParameterized(List::class.java, ProviderConfig::class.java).type
                        customProviders = runCatching {
                            prettyGson.fromJson<List<ProviderConfig>>(json, type)
                        }.getOrNull() ?: emptyList()
                    }
                }
                return@forEach
            }

            // Section header: [openrouter]
            if (line.startsWith("[") && line.endsWith("]") && line.length > 2) {
                val section = line.substring(1, line.length - 1).trim()
                if (section.isNotEmpty()) {
                    currentSection = section
                    parsedMap.getOrPut(section) { mutableListOf() }
                }
                return@forEach
            }

            // Key-value pair like "openrouter=sk-..." or "openrouter: sk-..."
            val separatorIdx = findProviderSeparatorIndex(line, knownIds)
            if (separatorIdx > 0) {
                val provider = line.substring(0, separatorIdx).trim()
                val key = line.substring(separatorIdx + 1).trim()
                if (provider.isNotEmpty() && key.isNotEmpty()) {
                    val list = parsedMap.getOrPut(provider) { mutableListOf() }
                    if (key !in list) list.add(key)
                }
                return@forEach
            }

            val targetProvider = currentSection ?: fallbackProviderId.ifBlank { "openrouter" }
            val list = parsedMap.getOrPut(targetProvider) { mutableListOf() }
            if (line !in list) list.add(line)
        }

        return ParsedApiKeyBackup(
            apiKeys = cleanKeysMap(parsedMap),
            customProviders = customProviders,
            activeProviderId = activeProviderId,
            activeModelId = activeModelId,
            multiKeyFallback = multiKeyFallback
        )
    }

    private fun findProviderSeparatorIndex(line: String, knownIds: Set<String>): Int {
        val eqIdx = line.indexOf('=')
        if (eqIdx > 0) {
            val candidate = line.substring(0, eqIdx).trim()
            if (isValidProviderHeader(candidate, knownIds)) return eqIdx
        }
        val colonIdx = line.indexOf(':')
        if (colonIdx > 0) {
            val candidate = line.substring(0, colonIdx).trim()
            if (isValidProviderHeader(candidate, knownIds)) return colonIdx
        }
        return -1
    }

    private fun isValidProviderHeader(candidate: String, knownIds: Set<String>): Boolean {
        if (candidate in knownIds || candidate.startsWith("custom_")) return true
        return candidate.matches(Regex("^[a-z][a-z0-9_]{1,32}$"))
    }

    fun cleanKeysMap(source: Map<String, List<String>>): Map<String, List<String>> {
        val out = linkedMapOf<String, List<String>>()
        source.forEach { (provider, rawList) ->
            val cleanProvider = provider.trim()
            if (cleanProvider.isNotEmpty()) {
                val cleaned = rawList.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                if (cleaned.isNotEmpty()) {
                    out[cleanProvider] = cleaned
                }
            }
        }
        return out
    }

    fun mergeKeysMaps(
        existing: Map<String, List<String>>,
        imported: Map<String, List<String>>
    ): Pair<Map<String, List<String>>, Int> {
        val merged = linkedMapOf<String, MutableList<String>>()
        existing.forEach { (provider, list) ->
            val cleaned = list.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (cleaned.isNotEmpty()) {
                merged[provider] = cleaned.toMutableList()
            }
        }
        var addedNew = 0
        imported.forEach { (provider, list) ->
            val target = merged.getOrPut(provider) { mutableListOf() }
            list.map { it.trim() }.filter { it.isNotEmpty() }.forEach { key ->
                if (key !in target) {
                    target.add(key)
                    addedNew++
                }
            }
        }
        return merged.mapValues { it.value.toList() } to addedNew
    }
}
