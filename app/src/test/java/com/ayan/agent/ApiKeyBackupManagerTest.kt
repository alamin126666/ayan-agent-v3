package com.ayan.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.ayan.agent.data.ApiKeyBackupManager
import com.ayan.agent.data.SettingsStore
import com.ayan.agent.data.provider.ProviderConfig
import com.google.gson.Gson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ApiKeyBackupManagerTest {

    @Test
    fun jsonExportAndImportPreservesAllProviderKeysAndCustomProviders() {
        val keys = mapOf(
            "openrouter" to listOf("sk-or-v1-first", "sk-or-v1-second"),
            "gemini" to listOf("AIzaSyFirstKey", "AIzaSySecondKey"),
            "custom_local" to listOf("my-custom-secret")
        )
        val custom = listOf(
            ProviderConfig(
                id = "custom_local",
                name = "My Proxy",
                baseUrl = "https://proxy.example.com/v1",
                defaultModel = "gpt-4o-mini"
            )
        )

        val exportedJson = ApiKeyBackupManager.exportToJson(
            apiKeys = keys,
            customProviders = custom,
            activeProviderId = "openrouter",
            activeModelId = "openai/gpt-4o-mini",
            multiKeyFallback = true,
            ollamaBaseUrl = "http://localhost:11434"
        )

        val parsed = ApiKeyBackupManager.parseBackup(exportedJson)
        assertEquals(listOf("sk-or-v1-first", "sk-or-v1-second"), parsed.apiKeys["openrouter"])
        assertEquals(listOf("AIzaSyFirstKey", "AIzaSySecondKey"), parsed.apiKeys["gemini"])
        assertEquals(listOf("my-custom-secret"), parsed.apiKeys["custom_local"])
        assertEquals(1, parsed.customProviders.size)
        assertEquals("My Proxy", parsed.customProviders[0].name)
        assertEquals("openrouter", parsed.activeProviderId)
        assertEquals(true, parsed.multiKeyFallback)
    }

    @Test
    fun txtExportAndImportRoundTripsSectionedKeysAndPlainKeyFallback() {
        val keys = mapOf(
            "openrouter" to listOf("sk-or-alpha", "sk-or-beta"),
            "groq" to listOf("gsk_gamma")
        )

        val exportedTxt = ApiKeyBackupManager.exportToTxt(
            apiKeys = keys,
            customProviders = emptyList(),
            activeProviderId = "openrouter",
            activeModelId = "openrouter/auto",
            multiKeyFallback = true
        )

        val parsed = ApiKeyBackupManager.parseBackup(exportedTxt)
        assertEquals(listOf("sk-or-alpha", "sk-or-beta"), parsed.apiKeys["openrouter"])
        assertEquals(listOf("gsk_gamma"), parsed.apiKeys["groq"])
        assertEquals("openrouter", parsed.activeProviderId)
        assertEquals(true, parsed.multiKeyFallback)

        // Plain list of keys without headers maps to fallbackProviderId
        val plainTxt = """
            # my saved keys
            sk-or-plain-1
            sk-or-plain-2
            sk-or-plain-1
        """.trimIndent()
        val plainParsed = ApiKeyBackupManager.parseBackup(plainTxt, fallbackProviderId = "openrouter")
        assertEquals(listOf("sk-or-plain-1", "sk-or-plain-2"), plainParsed.apiKeys["openrouter"])
    }

    @Test
    fun mergeKeysDeduplicatesAndCountsNewlyAddedKeys() {
        val existing = mapOf("openrouter" to listOf("k1", "k2"))
        val imported = mapOf(
            "openrouter" to listOf("k2", "k3"),
            "gemini" to listOf("g1", "g1")
        )
        val (merged, addedCount) = ApiKeyBackupManager.mergeKeysMaps(existing, imported)
        assertEquals(listOf("k1", "k2", "k3"), merged["openrouter"])
        assertEquals(listOf("g1"), merged["gemini"])
        assertEquals(2, addedCount)
    }

    @Test
    fun settingsStoreRestoresExportedJsonAndTxtAfterReinstall() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = SettingsStore(app)
        val initialKeys = mapOf(
            "openrouter" to listOf("sk-or-1", "sk-or-2"),
            "deepseek" to listOf("sk-ds-1")
        )
        store.setApiKeysJson(Gson().toJson(initialKeys))
        store.setMultiKeyFallback(true)

        val jsonBackup = store.exportApiKeyBackup(asJson = true)
        val txtBackup = store.exportApiKeyBackup(asJson = false)

        // Simulate wipe/reinstall by clearing keys
        store.setApiKeysJson("{}")
        store.setMultiKeyFallback(false)
        assertTrue(store.apiKeysMap.first().isEmpty())

        val jsonResult = store.importApiKeyBackup(jsonBackup)
        assertTrue(jsonResult.success)
        assertEquals(3, jsonResult.importedKeyCount)
        assertEquals(3, store.apiKeysMap.first().values.sumOf { it.size })
        assertTrue(store.multiKeyFallback.first())

        // Re-importing same backup as TXT finds 0 new keys (no duplicates added)
        val txtRepeat = store.importApiKeyBackup(txtBackup)
        assertTrue(txtRepeat.success)
        assertEquals(0, txtRepeat.addedNewKeyCount)
        assertEquals(3, txtRepeat.importedKeyCount)

        val emptyResult = store.importApiKeyBackup("   ")
        assertFalse(emptyResult.success)
    }
}
