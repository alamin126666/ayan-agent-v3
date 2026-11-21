package com.ayan.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.ayan.agent.data.ChatSessionStore
import com.ayan.agent.data.FeedItem
import com.ayan.agent.data.FeedKind
import com.ayan.agent.data.SettingsStore
import com.ayan.agent.data.provider.ModelInfo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChatSessionStoreTest {

    @Test
    fun createResumeUpdateAndDeleteSession() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = ChatSessionStore(app)

        val created = store.createSession(
            title = "Portfolio App",
            folderName = "my-app",
            folderPath = "/tmp/my-app",
            providerId = "openrouter",
            modelId = "meta-llama/llama-3.1-8b-instruct:free"
        )
        assertEquals("Portfolio App", created.title)
        assertEquals("my-app", created.folderName)

        val all = store.loadAll()
        assertTrue(all.any { it.id == created.id })

        val updated = created.copy(
            title = "Build Flask API",
            items = created.items + FeedItem(FeedKind.USER, "Create main.py")
        )
        store.saveSession(updated)

        val reloaded = store.getById(created.id)
        assertNotNull(reloaded)
        assertEquals("Build Flask API", reloaded?.title)
        assertEquals(2, reloaded?.items?.size)

        store.deleteSession(created.id)
        assertNull(store.getById(created.id))
    }

    @Test
    fun settingsStorePersistsFolderNameThemeAndFetchedModels() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val settings = SettingsStore(app)

        settings.setWorkFolderPath("/storage/emulated/0/DemoProject", "DemoProject")
        assertEquals("DemoProject", settings.workFolderName.first())
        assertEquals("/storage/emulated/0/DemoProject", settings.workFolderPath.first())
        assertNull(settings.workFolderUri.first())

        assertEquals("system", settings.themeMode.first())
        assertEquals("dynamic", settings.accentTheme.first())
        settings.setThemeMode("light")
        settings.setAccentTheme("teal")
        assertEquals("light", settings.themeMode.first())
        assertEquals("teal", settings.accentTheme.first())

        val models = listOf(
            ModelInfo("deepseek/deepseek-r1:free", "DeepSeek R1 (Free)", isFree = true),
            ModelInfo("openai/gpt-4o", "GPT-4o", isFree = false)
        )
        settings.saveFetchedModels("openrouter", models)
        val cached = settings.fetchedModelsMap.first()["openrouter"].orEmpty()
        assertEquals(2, cached.size)
        assertTrue(cached.first().isFree)

        org.junit.Assert.assertFalse(settings.autoApprove.first())
        settings.setAutoApprove(true)
        assertTrue(settings.autoApprove.first())

        assertEquals(com.ayan.agent.data.provider.DEFAULT_OLLAMA_BASE_URL, settings.ollamaBaseUrl.first())
        settings.setOllamaBaseUrl("http://192.168.1.50:11434/")
        assertEquals("http://192.168.1.50:11434", settings.ollamaBaseUrl.first())

        val ollama = com.ayan.agent.data.provider.BuiltInProviders.byId(
            "ollama",
            ollamaBaseUrl = settings.ollamaBaseUrl.first()
        )
        assertNotNull(ollama)
        org.junit.Assert.assertFalse(ollama!!.requiresApiKey)
        assertEquals("http://192.168.1.50:11434/v1", ollama.chatBaseUrl())
        assertEquals("http://192.168.1.50:11434", ollama.ollamaRootUrl())

        org.junit.Assert.assertFalse(settings.ollamaConnected.first())
        settings.setOllamaConnectionState(true, "user@ollama.com")
        assertTrue(settings.ollamaConnected.first())
        assertEquals("user@ollama.com", settings.ollamaAccountLabel.first())
        settings.setOllamaConnectionState(false, null)
        org.junit.Assert.assertFalse(settings.ollamaConnected.first())
        assertEquals("", settings.ollamaAccountLabel.first())
    }
}
