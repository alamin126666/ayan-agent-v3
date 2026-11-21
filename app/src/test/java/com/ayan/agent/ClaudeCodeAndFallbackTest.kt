package com.ayan.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.ayan.agent.data.AgentExecutionManager
import com.ayan.agent.data.AgentMemory
import com.ayan.agent.data.ClaudeCodeSkills
import com.ayan.agent.data.WorkspaceTools
import com.ayan.agent.data.provider.StreamRepetitionGuard
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClaudeCodeAndFallbackTest {

    @Test
    fun builtInSkillsAndDesignSkillsAreBundledWithoutImport() {
        assertTrue(ClaudeCodeSkills.builtInSkills.size >= 14)
        val ids = ClaudeCodeSkills.builtInSkills.map { it.id }.toSet()
        assertTrue("claude-design-system" in ids)
        assertTrue("frontend-ui-craft" in ids)
        assertTrue("systematic-debugging" in ids)
        assertTrue("feature-architect" in ids)

        val parsed = ClaudeCodeSkills.parseSkillMarkdown(
            skillId = "custom-deploy",
            rawMarkdown = """
                ---
                name: Custom Deploy
                description: Deploy safely to Firebase Hosting
                ---
                1. Build bundle cleanly.
                2. Verify rules before deploy.
            """.trimIndent(),
            source = ".claude/skills/custom-deploy"
        )
        assertEquals("custom-deploy", parsed.id)
        assertEquals("Custom Deploy", parsed.name)
        assertEquals("Deploy safely to Firebase Hosting", parsed.summary)
        assertTrue(parsed.instructions.contains("Verify rules before deploy."))
    }

    @Test
    fun casualVsSubstantiveIntentIdentityAndOneTimeMemoryCacheWork() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()

        // Casual greetings & identity queries stay lightweight (no forced skills/Termux)
        assertFalse(ClaudeCodeSkills.isSubstantiveTaskPrompt("হ্যালো"))
        assertFalse(ClaudeCodeSkills.isSubstantiveTaskPrompt("hi"))
        assertFalse(ClaudeCodeSkills.isSubstantiveTaskPrompt("কেমন আছো?"))
        assertFalse(ClaudeCodeSkills.isSubstantiveTaskPrompt("তুমি কার আন্ডারে কাজ করছো?"))
        assertFalse(ClaudeCodeSkills.isSubstantiveTaskPrompt("your dev info/your developer info deo ke tumake baniyase"))
        assertFalse(ClaudeCodeSkills.isSubstantiveTaskPrompt("তোমার ডেভেলপার কে? dev info দাও"))

        // Professional engineering & design tasks activate autonomous loop + full skills
        assertTrue(ClaudeCodeSkills.isSubstantiveTaskPrompt("একটা সুন্দর ওয়েবসাইট ডিজাইন করে দাও"))
        assertTrue(ClaudeCodeSkills.isSubstantiveTaskPrompt("fix login crash in MainActivity.kt"))
        assertTrue(ClaudeCodeSkills.isSubstantiveTaskPrompt("Termux এ python script রান করে চেক করো"))

        // Model company resolution preserves real model company under Ayan Agent
        assertEquals("Anthropic", ClaudeCodeSkills.resolveModelCompany("openrouter", "OpenRouter", "anthropic/claude-sonnet-4"))
        assertEquals("Google", ClaudeCodeSkills.resolveModelCompany("openrouter", "OpenRouter", "google/gemini-2.0-flash-exp:free"))
        assertEquals("OpenAI", ClaudeCodeSkills.resolveModelCompany("openai", "OpenAI", "gpt-4o"))

        val devInfoBundle = WorkspaceTools.resolvePromptContext(
            context = app,
            folderPath = null,
            folderUri = null,
            folderName = null,
            latestUserPrompt = "your dev info/your developer info deo ke tumake baniyase",
            providerId = "openrouter",
            providerName = "OpenRouter",
            modelId = "nvidia/nemotron-3-5-super-vl:free"
        )
        assertFalse(devInfoBundle.isSubstantiveTask)
        assertEquals(com.ayan.agent.data.AgentIntent.AGENT_INFO, devInfoBundle.intent)
        assertTrue(devInfoBundle.systemPrompt.contains("MD ALAMIN ISLAM"))
        assertTrue(devInfoBundle.systemPrompt.contains("DEV BY BD ALAMIN"))
        assertTrue(devInfoBundle.systemPrompt.contains("Top Secret"))
        assertTrue(devInfoBundle.systemPrompt.contains("35k - 47k"))
        assertTrue(devInfoBundle.systemPrompt.contains("https://t.me/BDALAMINHACKER"))

        val casualBundle = WorkspaceTools.resolvePromptContext(
            context = app,
            folderPath = null,
            folderUri = null,
            folderName = null,
            latestUserPrompt = "হ্যালো, তুমি কার আন্ডারে কাজ করছো?",
            providerId = "openrouter",
            providerName = "OpenRouter",
            modelId = "google/gemini-2.0-flash-exp:free"
        )
        assertFalse(casualBundle.isSubstantiveTask)
        assertTrue(casualBundle.systemPrompt.contains("Ayan Agent (আয়ান এজেন্ট)"))
        assertTrue(casualBundle.systemPrompt.contains("Google"))
        assertFalse(casualBundle.systemPrompt.contains("AUTONOMOUS EXECUTION LOOP"))

        // One-time skill sync to Termux/app storage + cached AgentMemory reuse
        val cachedDir = ClaudeCodeSkills.syncSkillsToAppCache(app, ClaudeCodeSkills.builtInSkills)
        assertNotNull(cachedDir)
        assertTrue(File(cachedDir, "claude-design-system/SKILL.md").exists())

        val persistedMem = AgentMemory(
            skillsLoaded = true,
            loadedSkillNames = listOf("claude-design-system", "systematic-debugging"),
            cachedSkillsDigest = "CACHED_SKILLS_MEMORY_TOKEN",
            cachedClaudeMd = "Always follow modular architecture",
            cachedClaudeMdSource = "CLAUDE.md",
            lastSkillsWorkspaceKey = ""
        )
        val cachedBundle = WorkspaceTools.resolvePromptContext(
            context = app,
            folderPath = null,
            folderUri = null,
            folderName = null,
            agentMemory = persistedMem,
            latestUserPrompt = "একটা নতুন ড্যাশবোর্ড UI ডিজাইন করে দাও",
            providerId = "openrouter",
            providerName = "OpenRouter",
            modelId = "anthropic/claude-3.7-sonnet"
        )
        assertTrue(cachedBundle.isSubstantiveTask)
        assertTrue(cachedBundle.systemPrompt.contains("CACHED_SKILLS_MEMORY_TOKEN"))
        assertTrue(cachedBundle.systemPrompt.contains("Always follow modular architecture"))
        assertTrue(cachedBundle.systemPrompt.contains("AUTONOMOUS EXECUTION LOOP"))
        assertTrue(cachedBundle.systemPrompt.contains("Ayan Agent (আয়ান এজেন্ট)"))
    }

    @Test
    fun workspaceContextAutoLoadsClaudeMdAndSkills() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = File(app.cacheDir, "claude_ws_${System.nanoTime()}").apply { mkdirs() }
        try {
            File(root, "CLAUDE.md").writeText("# Project Rules\nAlways write idiomatic Kotlin.")
            val skillDir = File(root, ".claude/skills/payment-audit").apply { mkdirs() }
            File(skillDir, "SKILL.md").writeText(
                """
                ---
                name: Payment Audit
                description: Inspect payment transaction signing and webhook verification
                ---
                1. Verify HMAC signatures on webhooks.
                2. Ensure idempotency keys are enforced.
                """.trimIndent()
            )
            File(root, "src").mkdirs()
            File(root, "src/App.kt").writeText("fun app() {}\n")

            val wsCtx = ClaudeCodeSkills.loadWorkspaceContext(app, root.absolutePath, null)
            assertEquals("CLAUDE.md", wsCtx.claudeMdSource)
            assertTrue(wsCtx.claudeMd.orEmpty().contains("Always write idiomatic Kotlin."))
            assertEquals(1, wsCtx.workspaceSkills.size)
            assertEquals("Payment Audit", wsCtx.workspaceSkills.first().name)

            val allSkills = ClaudeCodeSkills.allAvailableSkills(wsCtx.workspaceSkills)
            val matched = ClaudeCodeSkills.matchSkillsForPrompt(
                prompt = "Audit payment webhook signing and debug bug",
                allSkills = allSkills
            )
            assertTrue(matched.any { it.id == "payment-audit" })

            val bundle = WorkspaceTools.resolvePromptContext(
                context = app,
                folderPath = root.absolutePath,
                folderUri = null,
                folderName = "DemoRepo",
                latestUserPrompt = "Fix payment webhook signature bug"
            )
            assertTrue(bundle.claudeContext.claudeMd != null)
            assertTrue(bundle.matchedSkills.any { it.id == "payment-audit" })
            assertTrue(bundle.systemPrompt.contains("CLAUDE.md"))
            assertTrue(bundle.systemPrompt.contains("Verify HMAC signatures on webhooks."))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun claudeCodeToolsEditGlobReadSkillAndTodoWork() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = File(app.cacheDir, "claude_tools_${System.nanoTime()}").apply { mkdirs() }
        try {
            File(root, "src/ui").mkdirs()
            val sample = File(root, "src/ui/Home.kt")
            sample.writeText(
                """
                package com.demo

                fun greeting(): String {
                    val label = "Hello"
                    return label
                }

                fun duplicateHelper() {
                    val tag = "dup"
                    val tag2 = "dup"
                }
                """.trimIndent() + "\n"
            )

            assertTrue(WorkspaceTools.requiresApproval("edit_file"))
            assertFalse(WorkspaceTools.requiresApproval("glob_files"))
            assertFalse(WorkspaceTools.requiresApproval("read_skill"))
            assertFalse(WorkspaceTools.requiresApproval("todo_write"))

            val approval = WorkspaceTools.describeApproval(
                "edit_file",
                """{"path":"src/ui/Home.kt","old_string":"val label = \"Hello\"","new_string":"val label = \"Welcome\""}"""
            )
            assertEquals("src/ui/Home.kt", approval.targetLabel)
            assertTrue(approval.previewText.contains("- val label = \"Hello\""))
            assertTrue(approval.previewText.contains("+ val label = \"Welcome\""))

            val editOk = WorkspaceTools.executeTool(
                app,
                root.absolutePath,
                null,
                "edit_file",
                """{"path":"src/ui/Home.kt","old_string":"val label = \"Hello\"","new_string":"val label = \"Welcome\""}"""
            )
            assertTrue(editOk.success)
            assertTrue(editOk.outputForModel.contains("- val label = \"Hello\""))
            assertTrue(editOk.outputForModel.contains("+ val label = \"Welcome\""))
            assertTrue(sample.readText().contains("val label = \"Welcome\""))

            val ambiguousEdit = WorkspaceTools.executeTool(
                app,
                root.absolutePath,
                null,
                "edit_file",
                """{"path":"src/ui/Home.kt","old_string":"\"dup\"","new_string":"\"unique\""}"""
            )
            assertFalse(ambiguousEdit.success)
            assertTrue(ambiguousEdit.outputForModel.contains("replace_all=true"))

            val replaceAllEdit = WorkspaceTools.executeTool(
                app,
                root.absolutePath,
                null,
                "edit_file",
                """{"path":"src/ui/Home.kt","old_string":"\"dup\"","new_string":"\"unique\"","replace_all":true}"""
            )
            assertTrue(replaceAllEdit.success)
            assertFalse(sample.readText().contains("\"dup\""))

            val globRes = WorkspaceTools.executeTool(
                app,
                root.absolutePath,
                null,
                "glob_files",
                """{"pattern":"**/*.kt"}"""
            )
            assertTrue(globRes.success)
            assertTrue(globRes.outputForModel.contains("src/ui/Home.kt"))

            val skillRes = WorkspaceTools.executeTool(
                app,
                null,
                null,
                "read_skill",
                """{"skill_name":"systematic-debugging"}"""
            )
            assertTrue(skillRes.success)
            assertTrue(skillRes.outputForModel.contains("Systematic Debugging"))

            val todoArgs = """{"todos":[{"id":"1","content":"Inspect files","status":"completed"},{"id":"2","content":"Apply edit","status":"in_progress"}]}"""
            val parsedTodos = WorkspaceTools.parseTodoItemsFromArgs(todoArgs)
            assertEquals(2, parsedTodos.size)
            assertEquals("completed", parsedTodos[0].status)
            assertEquals("in_progress", parsedTodos[1].status)

            val todoRes = WorkspaceTools.executeTool(app, null, null, "todo_write", todoArgs)
            assertTrue(todoRes.success)
            assertTrue(todoRes.outputForModel.contains("[x] (1) Inspect files"))
            assertTrue(todoRes.outputForModel.contains("[~] (2) Apply edit"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun transientApiKeyLimitNoticeDoesNotPersistInFeed() {
        val sid = "transient_notice_test_${System.nanoTime()}"
        val msg = "এপিআই কি লিমিট হয়েছে। পূর্বের সব মেমোরি ও কাজের ধারাবাহিকতা বজায় রেখে পরের এপিআই কি কাজ চালু রাখা হয়েছে।"
        val noticeId = AgentExecutionManager.showOneShotTransientNotice(
            sessionId = sid,
            message = msg,
            durationMs = 0L
        )
        val state = AgentExecutionManager.currentState(sid)
        assertNotNull(state.transientNotice)
        assertEquals(msg, state.transientNotice?.message)
        assertNull(state.feedItems)

        AgentExecutionManager.clearTransientNotice(sid, noticeId)
        assertNull(AgentExecutionManager.currentState(sid).transientNotice)
    }

    @Test
    fun thinkingExtractionAndStreamRepetitionGuardWork() {
        val (think1, vis1) = AgentExecutionManager.extractThinkingAndVisibleText(
            rawText = "<think>Step 1: check files\nStep 2: patch UI</think>\nসব কাজ শেষ হয়েছে।",
            apiThinking = "Reasoning token"
        )
        assertTrue(think1.contains("Reasoning token"))
        assertTrue(think1.contains("Step 1: check files"))
        assertEquals("সব কাজ শেষ হয়েছে।", vis1)

        val (think2, vis2) = AgentExecutionManager.extractThinkingAndVisibleText(
            rawText = "শুরু <thinking>Working through options...",
            apiThinking = ""
        )
        assertEquals("Working through options...", think2)
        assertEquals("শুরু ", vis2)

        // Normal output passes safely
        val normalGuard = StreamRepetitionGuard()
        assertFalse(normalGuard.feed("Line 1 normal prose\nLine 2 more prose\nLine 3 finished\n"))
        assertFalse(normalGuard.triggered)

        // Alternating \[ / \] runaway loop triggers guard quickly and strips trailing garbage
        val altGuard = StreamRepetitionGuard()
        val loopPayload = buildString {
            append("আপনার জন্য লগইন পেজ তৈরি করা হয়েছে এবং ফোল্ডারে সেভ করা হয়েছে।\n")
            repeat(20) {
                append("\\[\n\\]\n")
            }
        }
        assertTrue(altGuard.feed(loopPayload))
        assertTrue(altGuard.triggered)
        val finalized = altGuard.finalizeText(loopPayload)
        assertTrue(finalized.contains("লগইন পেজ তৈরি করা হয়েছে"))
        assertFalse(finalized.contains("\\[\n\\]"))
        assertTrue(finalized.contains("স্বয়ংক্রিয়ভাবে থামানো হয়েছে"))

        val dirty = """
            [Processing your request — checking your full project for errors and bugs]
            আপনার প্রজেক্ট চেক করছি।
            পল িথড ও গReceiptে এবং `code ি` ঠিক রাখো।
            \[
            \]
            []
            ```kotlin
            val emptyList = "[]"
            ```
        """.trimIndent()
        val cleaned = AgentExecutionManager.sanitizeVisibleModelText(dirty)
        assertFalse(cleaned.contains("Processing your request"))
        assertTrue(cleaned.contains("আপনার প্রজেক্ট চেক করছি।"))
        assertTrue(cleaned.contains("পলিথড"))
        assertTrue(cleaned.contains("`code ি`"))
        assertTrue(cleaned.contains("""val emptyList = "[]""""))
        assertFalse(cleaned.lines().any { it.trim() in setOf("[]", "\\[", "\\]") })

        // Single-line inline LaTeX bracket loop also triggers repetition guard quickly
        val inlineGuard = StreamRepetitionGuard()
        val inlineLoop = "সব ফাইল দেখা হয়েছে।\n" + "\\[ \\] ".repeat(14)
        assertTrue(inlineGuard.feed(inlineLoop))
        assertTrue(inlineGuard.triggered)
        val cleanedInline = inlineGuard.finalizeText(inlineLoop)
        assertTrue(cleanedInline.contains("সব ফাইল দেখা হয়েছে।"))
        assertFalse(cleanedInline.contains("\\[ \\] \\[ \\]"))
    }

    @Test
    fun foreignScriptSlipsAndBrokenBengaliCombiningMarksAreSanitizedSafely() {
        val arabicSlip = AgentExecutionManager.sanitizeVisibleModelText(
            raw = "সেটি আমি النظر ে রাখব।",
            allowScriptsFromPrompt = "তুমি কি চাইলে কোন কমান্ড ইনস্টল করতে পারবে"
        )
        assertEquals("সেটি আমি রাখব।", arabicSlip)

        val stackedMatraGarble = AgentExecutionManager.sanitizeVisibleModelText(
            raw = "php (পূর্বে \u09BF\u09CD\u09AF\u09C1 preserved) এবং গReceiptে ও র\u200D্যাপিড 代码 ঠিক।",
            allowScriptsFromPrompt = "চেক করো"
        )
        assertTrue(stackedMatraGarble.contains("পূর্বে preserved"))
        assertTrue(stackedMatraGarble.contains("র\u200D্যাপিড"))
        assertFalse(stackedMatraGarble.contains("Receiptে"))
        assertFalse(stackedMatraGarble.contains("代码"))
        assertFalse(stackedMatraGarble.contains("\u09BF\u09CD"))

        // If user explicitly asked about Arabic/CJK in their prompt, keep it intact
        val allowedForeign = AgentExecutionManager.sanitizeVisibleModelText(
            raw = "আরবি শব্দ: النظر এবং চাইনিজ: 代码",
            allowScriptsFromPrompt = "النظر এবং 代码 এর অর্থ বলো"
        )
        assertTrue(allowedForeign.contains("النظر"))
        assertTrue(allowedForeign.contains("代码"))
    }

    @Test
    fun stalledPromiseDetectionAndOngoingFollowUpKeepAgentContinuouslyActive() = runBlocking {
        // Screenshot repro: model promises to check/install with trailing colon without invoking a tool
        assertTrue(
            WorkspaceTools.looksLikeStalledPromise(
                "নোড জেএস ইনস্টল করা শুরু করছি। প্রথমে যাচাই করছি ইতিমধ্যে আছে কিনা:"
            )
        )
        assertTrue(WorkspaceTools.looksLikeStalledPromise("এখনই চেক করে ইনস্টল করছি:"))
        assertTrue(WorkspaceTools.looksLikeStalledPromise("Let me check the package manager first..."))

        // Real completion with review/success box is NOT treated as a stall
        assertFalse(
            WorkspaceTools.looksLikeStalledPromise(
                """
                :::review সম্পূর্ণ কাজের রিভিউ
                - [x] Node.js ইনস্টল ও যাচাই সম্পন্ন
                :::
                """.trimIndent()
            )
        )

        // Banglish package/follow-up commands stay substantive so tools remain enabled
        assertTrue(ClaudeCodeSkills.isSubstantiveTaskPrompt("node js install koro"))
        assertTrue(ClaudeCodeSkills.isSubstantiveTaskPrompt("ki hoilo?"))

        // Ongoing task memory keeps follow-ups substantive while pure greetings still stay conversational
        val app = ApplicationProvider.getApplicationContext<Application>()
        val ongoingMem = AgentMemory(
            lastTaskGoal = "Install Node.js in Termux",
            completedSteps = listOf("read_skill(feature-architect) -> Loaded Feature Architect")
        )
        val followUpBundle = WorkspaceTools.resolvePromptContext(
            context = app,
            folderPath = null,
            folderUri = null,
            folderName = null,
            agentMemory = ongoingMem,
            latestUserPrompt = "তারপর কী অবস্থা?"
        )
        assertTrue(followUpBundle.isSubstantiveTask)

        val greetingBundle = WorkspaceTools.resolvePromptContext(
            context = app,
            folderPath = null,
            folderUri = null,
            folderName = null,
            agentMemory = ongoingMem,
            latestUserPrompt = "হ্যালো"
        )
        assertFalse(greetingBundle.isSubstantiveTask)
    }
}
