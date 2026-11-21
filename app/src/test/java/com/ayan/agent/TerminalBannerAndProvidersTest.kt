package com.ayan.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.ayan.agent.data.AyanTerminalBanner
import com.ayan.agent.data.TermuxBootstrap
import com.ayan.agent.data.provider.BuiltInProviders
import com.ayan.agent.data.provider.popularModelsForProvider
import com.ayan.agent.ui.screens.TerminalViewModel
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TerminalBannerAndProvidersTest {

    @Test
    fun terminalBannerSuppressesStockMotdAndPersistsAcrossClearInGuestAndFallback() {
        val fakeFilesDir = Files.createTempDirectory("termux-banner-test").toFile()
        val etcDir = File(TermuxBootstrap.prefixDir(fakeFilesDir), "etc").apply { mkdirs() }
        File(etcDir, "motd").writeText("Welcome to Termux!\nhttps://termux.dev")
        File(etcDir, "motd.sh").writeText("echo Welcome to Termux!")

        AyanTerminalBanner.installIntoGuest(fakeFilesDir)

        // Stock MOTD removed & hushlogin created
        assertEquals("", File(etcDir, "motd").readText())
        assertTrue(File(TermuxBootstrap.homeDir(fakeFilesDir), ".hushlogin").exists())

        // Banner script defines ayan_banner, clear() override, cls alias, and Ctrl+L binding
        val script = File(etcDir, "ayan_banner.sh").readText()
        assertTrue(script.contains("ayan_banner()"))
        assertTrue(script.contains("AYAN AGENT TERMINAL"))
        assertTrue(script.contains("MD ALAMIN ISLAM"))
        assertTrue(script.contains("TG   : @BDALAMINHACKER"))
        assertTrue(script.contains("clear()"))
        assertTrue(script.contains("alias cls='clear'"))
        assertTrue(script.contains("bind -x"))
        assertTrue(AyanTerminalBanner.fallbackBannerLines().any { it.contains("MD ALAMIN ISLAM") })
        assertTrue(AyanTerminalBanner.fallbackBannerLines().any { it.contains("TG   : @BDALAMINHACKER") })

        // Idempotent sourcing in .bashrc (does not duplicate on re-run)
        AyanTerminalBanner.installIntoGuest(fakeFilesDir)
        val bashrc = File(TermuxBootstrap.homeDir(fakeFilesDir), ".bashrc").readText()
        assertEquals(1, bashrc.split("# ayan-agent-custom-banner").size - 1)

        // Fallback TerminalViewModel shows ONLY custom banner on start and after clear/cls
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TerminalViewModel(app)
        assertEquals(AyanTerminalBanner.fallbackBannerLines(), vm.lines.toList())
        assertFalse(vm.lines.any { it.contains("work dir") || it.contains("Termux-এর মতো") })

        vm.lines.add("$ echo test")
        vm.lines.add("test")
        vm.runCommand("clear")
        assertEquals(AyanTerminalBanner.fallbackBannerLines(), vm.lines.toList())

        vm.lines.add("more output")
        vm.runCommand("cls")
        assertEquals(AyanTerminalBanner.fallbackBannerLines(), vm.lines.toList())
    }

    @Test
    fun huggingFaceAndFreeBuiltInProvidersAreRegisteredWithCuratedModels() {
        val ids = BuiltInProviders.list.map { it.id }.toSet()
        assertTrue(ids.contains("huggingface"))
        assertTrue(ids.contains("groq"))
        assertTrue(ids.contains("cerebras"))
        assertTrue(ids.contains("sambanova"))
        assertTrue(ids.contains("nvidia"))
        assertTrue(ids.contains("github"))
        assertTrue(ids.contains("mistral"))
        assertTrue(ids.contains("pollinations"))
        assertTrue(ids.contains("gemini"))
        assertTrue(ids.contains("openrouter"))
        assertTrue(ids.contains("ollama"))

        val hf = BuiltInProviders.byId("huggingface")
        assertNotNull(hf)
        assertEquals("https://router.huggingface.co/v1", hf?.baseUrl)
        assertTrue(popularModelsForProvider("huggingface").any { it.isFree })

        val pollinations = BuiltInProviders.byId("pollinations")
        assertNotNull(pollinations)
        assertFalse(pollinations!!.requiresApiKey)
        assertTrue(popularModelsForProvider("pollinations").any { it.isFree })
    }

    @Test
    fun allProvidersHaveValidApiKeyUrlsAndCustomOriginFallback() {
        BuiltInProviders.list.forEach { p ->
            val url = p.resolvedApiKeyUrl()
            assertTrue("Missing API key URL for ${p.id}: $url", url.startsWith("https://"))
        }
        val custom = com.ayan.agent.data.provider.ProviderConfig(
            id = "custom_1",
            name = "My Proxy",
            baseUrl = "https://api.example.com/v1",
            defaultModel = "gpt-4o-mini"
        )
        assertEquals("https://api.example.com", custom.resolvedApiKeyUrl())
    }
}
