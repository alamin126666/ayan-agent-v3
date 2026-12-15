package com.ayan.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.ayan.agent.data.ActivityStepStatus
import com.ayan.agent.data.AgentActivityStep
import com.ayan.agent.data.AgentExecutionManager
import com.ayan.agent.data.AgentIntent
import com.ayan.agent.data.ClaudeCodeSkills
import com.ayan.agent.data.FeedItem
import com.ayan.agent.data.FeedKind
import com.ayan.agent.data.SettingsStore
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AgentFlowAndLockTest {

    @Test
    fun baUnlimitedPasswordVerificationChecksExactSecret() {
        assertTrue(SettingsStore.verifyBaUnlimitedPassword("BA-074544"))
        assertTrue(SettingsStore.verifyBaUnlimitedPassword("  BA-074544  "))
        assertFalse(SettingsStore.verifyBaUnlimitedPassword("ba-074544"))
        assertFalse(SettingsStore.verifyBaUnlimitedPassword("BA-000000"))
        assertFalse(SettingsStore.verifyBaUnlimitedPassword(""))
    }

    @Test
    fun extractActivityStepMetaGeneratesMeaningfulPurposePerCommand() {
        val gradleMeta = AgentExecutionManager.extractActivityStepMeta(
            toolName = "run_command",
            argumentsJson = """{"command":"gradle :app:testDebugUnitTest"}""",
            workspaceFolderName = "my-app"
        )
        assertTrue(gradleMeta.purpose.isNotBlank())
        assertTrue(gradleMeta.initialTitle.contains("gradle"))

        val explicitMeta = AgentExecutionManager.extractActivityStepMeta(
            toolName = "run_command",
            argumentsJson = """{"command":"apktool d demo.apk -o out","purpose":"APK ম্যানিফেস্ট বিশ্লেষণ"}""",
            workspaceFolderName = "apk-work"
        )
        assertEquals("APK ম্যানিফেস্ট বিশ্লেষণ", explicitMeta.purpose)

        val browserMeta = AgentExecutionManager.extractActivityStepMeta(
            toolName = "browser_devtools",
            argumentsJson = """{"section":"sources"}""",
            workspaceFolderName = ""
        )
        assertTrue(browserMeta.purpose.isNotBlank())
        assertEquals("Chrome Browser", browserMeta.folderPath)
    }

    @Test
    fun agentActivityStepPurposeRoundTripsWithLegacyJsonFallback() {
        val gson = Gson()
        val modern = FeedItem(
            kind = FeedKind.ACTIVITY,
            text = "Running gradle",
            activities = listOf(
                AgentActivityStep(
                    id = "s1",
                    toolName = "run_command",
                    title = "$ gradle test",
                    purpose = "ইউনিট টেস্ট চালানো হচ্ছে",
                    commandOrDetail = "$ gradle test",
                    output = "BUILD SUCCESSFUL",
                    status = ActivityStepStatus.DONE
                )
            )
        )
        val json = gson.toJson(modern)
        val restored = gson.fromJson(json, FeedItem::class.java)
        assertEquals("ইউনিট টেস্ট চালানো হচ্ছে", restored.safeActivities().first().purpose)

        // Legacy FeedItem JSON without 'purpose' key
        val legacyJson = """{"kind":"ACTIVITY","text":"Legacy step","activities":[{"id":"old","toolName":"read_file","title":"Reading a.txt","status":"DONE"}]}"""
        val legacyRestored = gson.fromJson(legacyJson, FeedItem::class.java)
        assertEquals("", legacyRestored.safeActivities().first().purpose)
    }

    @Test
    fun apkAndChromeSkillsMatchCodingIntentAndLoadMarkdown() {
        val app = ApplicationProvider.getApplicationContext<Application>()

        assertEquals(AgentIntent.CODING_TASK, ClaudeCodeSkills.classifyPromptIntent("এই APK টা apktool দিয়ে decompile করে manifest দেখাও"))
        assertEquals(AgentIntent.CODING_TASK, ClaudeCodeSkills.classifyPromptIntent("chrome browser devtools sources check করো"))

        val apkGuide = ClaudeCodeSkills.loadBundledSkillMarkdown(app, "apk-reverse-engineering")
        val smaliGuide = ClaudeCodeSkills.loadBundledSkillMarkdown(app, "smali-elf-analysis")
        val signGuide = ClaudeCodeSkills.loadBundledSkillMarkdown(app, "apk-build-sign")
        val browserGuide = ClaudeCodeSkills.loadBundledSkillMarkdown(app, "browser-automation")

        assertTrue(apkGuide?.contains("apktool") == true)
        assertTrue(smaliGuide?.contains("baksmali") == true)
        assertTrue(signGuide?.contains("apksigner") == true)
        assertTrue(browserGuide?.contains("sources") == true)
    }
}
