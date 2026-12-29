package com.ayan.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.ayan.agent.data.AgentExecutionManager
import com.ayan.agent.data.AgentMemory
import com.ayan.agent.data.AyanTerminalBanner
import com.ayan.agent.data.BackgroundShellRegistry
import com.ayan.agent.data.StreamingToolPreviewParser
import com.ayan.agent.data.TermuxBootstrap
import com.ayan.agent.data.formatCompactTokens
import com.ayan.agent.data.provider.BuiltInProviders
import com.ayan.agent.data.provider.ChatMessage
import com.ayan.agent.data.provider.ProviderCategory
import com.ayan.agent.data.provider.ProviderConfig
import com.ayan.agent.data.provider.classifyProviderCategory
import com.ayan.agent.data.provider.parseProviderErrorMessage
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
        listOf(
            "free_ai", "naga", "voidai",
            "pollinations", "ovhcloud", "kilo", "llm7", "opencode_zen",
            "huggingface", "groq", "cerebras", "sambanova", "nvidia",
            "github", "mistral", "zai", "vaaya", "cohere", "chutes",
            "runcrate", "inpherio", "tokenrouter", "gemini", "openrouter", "ollama"
        ).forEach { expected ->
            assertTrue("Missing provider: $expected", ids.contains(expected))
        }

        // Completely free keyless providers appear AT THE TOP of the built-in provider list
        assertEquals("free_ai", BuiltInProviders.list.first().id)
        val topFive = BuiltInProviders.list.take(5)
        assertTrue(topFive.all { !it.requiresApiKey })

        // Keyless free providers work without API key and have curated free models
        listOf("free_ai", "kilo", "ovhcloud", "llm7", "pollinations").forEach { keylessId ->
            val p = BuiltInProviders.byId(keylessId)
            assertNotNull(p)
            assertFalse("$keylessId should not require an API key", p!!.requiresApiKey)
            assertTrue("$keylessId should have curated free models", popularModelsForProvider(keylessId).any { it.isFree })
            assertEquals(ProviderCategory.KEYLESS_FREE, classifyProviderCategory(p))
        }

        // OpenCode Zen requires API key externally (free models restricted inside OpenCode CLI)
        val zen = BuiltInProviders.byId("opencode_zen")
        assertNotNull(zen)
        assertTrue(zen!!.requiresApiKey)

        val hf = BuiltInProviders.byId("huggingface")
        assertNotNull(hf)
        assertEquals("https://router.huggingface.co/v1", hf?.baseUrl)
        assertTrue(popularModelsForProvider("huggingface").any { it.isFree })

        // Unknown/custom providers must NOT leak OpenRouter's :free list
        assertTrue(popularModelsForProvider("custom_unknown_proxy").isEmpty())
    }

    @Test
    fun allProvidersHaveValidApiKeyUrlsAndCustomOriginFallback() {
        BuiltInProviders.list.forEach { p ->
            val url = p.resolvedApiKeyUrl()
            assertTrue("Missing API key URL for ${p.id}: $url", url.startsWith("https://"))
        }
        val custom = ProviderConfig(
            id = "custom_1",
            name = "My Proxy",
            baseUrl = "https://api.example.com/v1",
            defaultModel = "gpt-4o-mini"
        )
        assertEquals("https://api.example.com", custom.resolvedApiKeyUrl())
        assertEquals(ProviderCategory.STANDARD, classifyProviderCategory(custom, isCustom = true))
    }

    @Test
    fun parseProviderErrorMessageFormatsCleanlyAndRecommendsKeylessProviders() {
        val msg403 = parseProviderErrorMessage(
            403,
            """{"error":{"code":"","message":"Forbidden.","type":"api_error"}}"""
        )
        assertTrue(msg403.contains("Forbidden 403"))
        assertTrue(msg403.contains("Kilo Code"))
        assertTrue(msg403.contains("OVHcloud AI"))
        assertFalse(msg403.contains(""""type":"api_error""""))

        val msg429 = parseProviderErrorMessage(429, """{"error":{"message":"Quota exceeded"}}""")
        assertTrue(msg429.contains("429"))
        assertTrue(msg429.contains("Quota exceeded"))
    }

    @Test
    fun tokenFormattingCalculatesCompactAndExactCountsAccurately() {
        val mem = AgentMemory()
        assertEquals(0L, mem.promptTokensUsed)
        assertEquals(0L, mem.completionTokensUsed)
        assertEquals(0L, mem.totalTokensUsed)

        assertEquals("0", formatCompactTokens(0L))
        assertEquals("842", formatCompactTokens(842L))
        assertEquals("1K", formatCompactTokens(1_000L))
        assertEquals("1.4K", formatCompactTokens(1_450L))
        assertEquals("1.2M", formatCompactTokens(1_250_000L))
    }

    @Test
    fun streamingToolPreviewParserExtractsPartialCodeAndTargetsSafely() {
        val partialWrite = """{"path":"src/App.kt","content":"fun main() {\n  println(\"hello\" """
        val parsedWrite = StreamingToolPreviewParser.parse("write_file", partialWrite)
        assertEquals("write_file", parsedWrite.toolName)
        assertEquals("src/App.kt", parsedWrite.targetPath)
        assertTrue(parsedWrite.isCodeLike)
        assertTrue(parsedWrite.codePreview.contains("fun main() {"))
        assertTrue(parsedWrite.codePreview.contains("println(\"hello\""))

        val partialEdit = """{"path":"index.html","old_string":"<h1>Old</h1>","new_string":"<h1>New Title\n"""
        val parsedEdit = StreamingToolPreviewParser.parse("edit_file", partialEdit)
        assertEquals("index.html", parsedEdit.targetPath)
        assertTrue(parsedEdit.codePreview.contains("<h1>New Title"))

        val partialCmd = """{"command":"npm run dev -- --port 3000","background":true}"""
        val parsedCmd = StreamingToolPreviewParser.parse("run_command", partialCmd)
        assertEquals("npm run dev -- --port 3000", parsedCmd.targetPath)
        assertEquals("npm run dev -- --port 3000", parsedCmd.codePreview)
    }

    @Test
    fun backgroundShellRegistrySupportsStartListReadAndStop() {
        BackgroundShellRegistry.clearAllForTests()
        try {
            val tmpDir = Files.createTempDirectory("ayan-bg-shell-test").toFile()
            val job = BackgroundShellRegistry.startBackground(
                context = null,
                command = "echo bg_started && sleep 3",
                projectDir = tmpDir
            )
            assertTrue(job.id.startsWith("bg_"))
            val jobs = BackgroundShellRegistry.listJobs()
            assertTrue(jobs.any { it.id == job.id })

            val read = BackgroundShellRegistry.readJob(job.id, tailLines = 20)
            assertNotNull(read)
            assertTrue(read!!.output.contains("bg_started"))

            val stopped = BackgroundShellRegistry.stopJob(job.id)
            assertTrue(stopped)
        } finally {
            BackgroundShellRegistry.clearAllForTests()
        }
    }

    @Test
    fun compactWorkingMessagesPreservesSystemAndRecentToolPairs() {
        val msgs = mutableListOf(ChatMessage("system", "SYS_PROMPT"))
        val bigOutput = "L".repeat(2_000)
        for (i in 1..14) {
            msgs.add(ChatMessage("user", "Task step $i " + "U".repeat(1200)))
            msgs.add(ChatMessage("tool", "Result $i: $bigOutput", toolCallId = "call_$i"))
        }
        val mem = AgentMemory(
            modifiedFiles = listOf("a.kt", "b.kt"),
            completedSteps = listOf("write_file(a.kt) -> OK")
        )
        AgentExecutionManager.compactWorkingMessages(msgs, mem)
        assertEquals("SYS_PROMPT", msgs.first().content)
        // Older tool outputs are compacted while latest messages stay untouched
        assertTrue(msgs.any { it.content.contains("[Compacted tool output") })
        assertTrue(msgs.last().content.contains("Result 14:"))
    }
}
