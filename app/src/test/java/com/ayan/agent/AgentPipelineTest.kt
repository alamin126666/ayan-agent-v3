package com.ayan.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.ayan.agent.data.AgentIntent
import com.ayan.agent.data.AgentPipelineSnapshot
import com.ayan.agent.data.AgentStage
import com.ayan.agent.data.AgentVerificationHelper
import com.ayan.agent.data.ClaudeCodeSkills
import com.ayan.agent.data.StageStatus
import com.ayan.agent.data.WorkspaceTools
import java.io.File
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
class AgentPipelineTest {

    @Test
    fun understandIntentDistinguishesCasualChatAgentInfoAndCodingTasks() = runBlocking {
        // 1. Casual greetings -> CASUAL_CHAT (fast direct reply, no tools/skills)
        assertEquals(AgentIntent.CASUAL_CHAT, ClaudeCodeSkills.classifyPromptIntent("হ্যালো"))
        assertEquals(AgentIntent.CASUAL_CHAT, ClaudeCodeSkills.classifyPromptIntent("হাই, কেমন আছো?"))
        assertEquals(AgentIntent.CASUAL_CHAT, ClaudeCodeSkills.classifyPromptIntent("hi there, how are you?"))
        assertEquals(AgentIntent.CASUAL_CHAT, ClaudeCodeSkills.classifyPromptIntent("ধন্যবাদ"))

        // 2. Agent info / architecture questions -> AGENT_INFO (fast direct reply, no heavy thinking)
        assertEquals(AgentIntent.AGENT_INFO, ClaudeCodeSkills.classifyPromptIntent("তোমার এআই এজেন্ট সম্পর্কে বলো"))
        assertEquals(AgentIntent.AGENT_INFO, ClaudeCodeSkills.classifyPromptIntent("আমাদের এআই এজেন্টের বিষয়ে জানতে চাই"))
        assertEquals(AgentIntent.AGENT_INFO, ClaudeCodeSkills.classifyPromptIntent("এই অ্যাপ কীভাবে কাজ করে?"))
        assertEquals(AgentIntent.AGENT_INFO, ClaudeCodeSkills.classifyPromptIntent("what can you do?"))

        // 3. Coding / engineering tasks -> CODING_TASK (full 10-step autonomous pipeline)
        assertEquals(
            AgentIntent.CODING_TASK,
            ClaudeCodeSkills.classifyPromptIntent("একটা Python script লিখে রান করে দেখাও")
        )
        assertEquals(
            AgentIntent.CODING_TASK,
            ClaudeCodeSkills.classifyPromptIntent("fix bug in AgentExecutionManager.kt")
        )
        assertEquals(
            AgentIntent.CODING_TASK,
            ClaudeCodeSkills.classifyPromptIntent("একটা নতুন dashboard screen তৈরি করো")
        )

        // Verify prompt bundles branch cleanly per intent
        val app = ApplicationProvider.getApplicationContext<Application>()

        val casualBundle = WorkspaceTools.resolvePromptContext(
            context = app,
            folderPath = null,
            folderUri = null,
            folderName = null,
            latestUserPrompt = "হাই, কেমন আছো?"
        )
        assertEquals(AgentIntent.CASUAL_CHAT, casualBundle.intent)
        assertFalse(casualBundle.isSubstantiveTask)
        assertTrue(casualBundle.systemPrompt.contains("DIRECT CASUAL CHAT MODE"))

        val infoBundle = WorkspaceTools.resolvePromptContext(
            context = app,
            folderPath = null,
            folderUri = null,
            folderName = null,
            latestUserPrompt = "আমাদের এআই এজেন্ট কীভাবে কাজ করে?"
        )
        assertEquals(AgentIntent.AGENT_INFO, infoBundle.intent)
        assertFalse(infoBundle.isSubstantiveTask)
        assertTrue(infoBundle.systemPrompt.contains("DIRECT AGENT INFO MODE"))

        val codingBundle = WorkspaceTools.resolvePromptContext(
            context = app,
            folderPath = null,
            folderUri = null,
            folderName = null,
            latestUserPrompt = "একটা ক্যালকুলেটর অ্যাপ তৈরি করে টেস্ট করো"
        )
        assertEquals(AgentIntent.CODING_TASK, codingBundle.intent)
        assertTrue(codingBundle.isSubstantiveTask)
        assertTrue(codingBundle.systemPrompt.contains("10-STEP PIPELINE"))
    }

    @Test
    fun termuxSkillRepoSyncAndReadFromDiskWorks() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val tempRoot = File(app.cacheDir, "termux_skills_repo_${System.nanoTime()}").apply { mkdirs() }
        try {
            val skills = ClaudeCodeSkills.builtInSkills.take(3)
            skills.forEach { sk ->
                val dir = File(tempRoot, sk.id).apply { mkdirs() }
                File(dir, "SKILL.md").writeText(
                    """
                    ---
                    name: ${sk.name}
                    description: ${sk.summary}
                    ---
                    ${sk.instructions}
                    """.trimIndent()
                )
            }

            val result = ClaudeCodeSkills.readSkillsFromTermuxRepo(
                skillsRoot = tempRoot,
                matchedSkills = listOf(skills.first()),
                fallbackSkills = skills
            )
            assertEquals(1, result.size)
            assertEquals(skills.first().id, result.first().first.id)
            assertTrue(result.first().second.contains(skills.first().name))
            assertTrue(result.first().second.contains(skills.first().instructions.take(24)))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun verificationHelperAndPipelineSnapshotTrackTestsAndSelfCorrection() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = File(app.cacheDir, "verify_ws_${System.nanoTime()}").apply { mkdirs() }
        try {
            File(root, "package.json").writeText("""{"name":"demo","version":"1.0.0"}""")
            val suggestions = AgentVerificationHelper.suggestVerificationCommands(
                folderPath = root.absolutePath,
                mutatedFiles = listOf("app.py", "index.js", "config.json")
            )
            assertTrue(suggestions.any { it.contains("py_compile") })
            assertTrue(suggestions.any { it.contains("node --check") })
            assertTrue(suggestions.any { it.contains("json.tool") })
        } finally {
            root.deleteRecursively()
        }

        assertTrue(AgentVerificationHelper.isVerificationCommand("python3 -m pytest -q"))
        assertTrue(AgentVerificationHelper.isVerificationCommand("gradle :app:testDebugUnitTest"))
        assertTrue(AgentVerificationHelper.isVerificationCommand("node --check index.js"))
        assertFalse(AgentVerificationHelper.isVerificationCommand("ls -la"))

        // Snapshot status progression during self-correction
        val retryingSnap = AgentPipelineSnapshot(
            intent = AgentIntent.CODING_TASK,
            activeStage = AgentStage.SELF_CORRECTION,
            completedStages = setOf(
                AgentStage.RECEIVE_REQUEST,
                AgentStage.UNDERSTAND_INTENT,
                AgentStage.DISCOVER_SKILLS,
                AgentStage.INSPECT_PROJECT,
                AgentStage.CREATE_PLAN,
                AgentStage.EXECUTE_PLAN,
                AgentStage.RUN_TESTS
            ),
            selfCorrectionCount = 1
        )
        assertEquals(StageStatus.COMPLETED, retryingSnap.statusFor(AgentStage.EXECUTE_PLAN))
        assertEquals(StageStatus.RETRYING, retryingSnap.statusFor(AgentStage.SELF_CORRECTION))
        assertEquals(StageStatus.PENDING, retryingSnap.statusFor(AgentStage.FINAL_RESPONSE))
        assertEquals(0.8f, retryingSnap.progressFraction(), 0.01f)

        // Casual chat snapshot marks steps 3..9 as SKIPPED
        val casualSnap = AgentPipelineSnapshot(
            intent = AgentIntent.CASUAL_CHAT,
            activeStage = AgentStage.FINAL_RESPONSE,
            completedStages = setOf(
                AgentStage.RECEIVE_REQUEST,
                AgentStage.UNDERSTAND_INTENT,
                AgentStage.FINAL_RESPONSE
            )
        )
        assertEquals(StageStatus.SKIPPED, casualSnap.statusFor(AgentStage.DISCOVER_SKILLS))
        assertEquals(StageStatus.SKIPPED, casualSnap.statusFor(AgentStage.RUN_TESTS))
        assertEquals(StageStatus.ACTIVE, casualSnap.statusFor(AgentStage.FINAL_RESPONSE))
        assertEquals(1.0f, casualSnap.progressFraction(), 0.01f)
    }
}
