package com.ayan.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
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
class WorkspaceToolsTest {

    @Test
    fun workspaceDiagnosisPromptAndToolsWorkEndToEnd(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = File(app.cacheDir, "ws_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            File(root, "src").mkdirs()
            File(root, "src/MainActivity.kt").writeText("package com.demo\nfun main() = println(\"hello\")\n")
            File(root, "README.md").writeText("# AF Money Safer\nDemo project")

            val status = WorkspaceTools.diagnoseWorkspace(app, root.absolutePath, null, "AF Money Safer")
            assertTrue(status.hasFolderSelected)
            assertTrue(status.isReadable)
            assertFalse(status.needsStoragePermission)
            assertEquals(2, status.fileCount)

            val prompt = WorkspaceTools.buildWorkspaceSystemPrompt(app, root.absolutePath, null, "AF Money Safer")
            assertTrue(prompt.contains("src/MainActivity.kt"))
            assertTrue(prompt.contains("README.md"))
            assertTrue(prompt.contains("READ & WRITE ACCESS ACTIVE"))

            val listRes = WorkspaceTools.executeTool(app, root.absolutePath, null, "list_files", "{}")
            assertTrue(listRes.success)
            assertTrue(listRes.outputForModel.contains("MainActivity.kt"))

            val readRes = WorkspaceTools.executeTool(
                app, root.absolutePath, null, "read_file", """{"path":"src/MainActivity.kt"}"""
            )
            assertTrue(readRes.success)
            assertTrue(readRes.outputForModel.contains("1: package com.demo"))

            val searchRes = WorkspaceTools.executeTool(
                app, root.absolutePath, null, "search_files", """{"query":"println"}"""
            )
            assertTrue(searchRes.success)
            assertTrue(searchRes.outputForModel.contains("src/MainActivity.kt:2"))

            val writeRes = WorkspaceTools.executeTool(
                app, root.absolutePath, null, "write_file",
                """{"path":"notes/todo.txt","content":"line1\nline2"}"""
            )
            assertTrue(writeRes.success)
            assertTrue(File(root, "notes/todo.txt").exists())

            val traversalRes = WorkspaceTools.executeTool(
                app, root.absolutePath, null, "read_file", """{"path":"../../etc/passwd"}"""
            )
            assertFalse(traversalRes.success)
            assertTrue(traversalRes.outputForModel.contains("escapes workspace root"))

            val delRes = WorkspaceTools.executeTool(
                app, root.absolutePath, null, "delete_file", """{"path":"notes/todo.txt"}"""
            )
            assertTrue(delRes.success)
            assertFalse(File(root, "notes/todo.txt").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun inlineToolCallParserAndStripperWork() {
        val raw = """
            Let me check that file.
            <tool_call>{"name":"read_file","arguments":{"path":"app/build.gradle.kts"}}</tool_call>
        """.trimIndent()
        val parsed = WorkspaceTools.parseInlineToolCalls(raw)
        assertEquals(1, parsed.size)
        assertEquals("read_file", parsed[0].name)
        assertTrue(parsed[0].isInlineFallback)
        assertTrue(parsed[0].argumentsJson.contains("app/build.gradle.kts"))

        val stripped = WorkspaceTools.stripInlineToolCalls(raw)
        assertEquals("Let me check that file.", stripped)
    }

    @Test
    fun runCommandWorksWithoutSelectedFolderAndAttachmentsCacheCleanly(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()

        val cmdRes = WorkspaceTools.executeTool(
            app, null, null, "run_command", """{"command":"echo ok_runtime"}"""
        )
        assertTrue(cmdRes.success)
        assertTrue(cmdRes.outputForModel.contains("ok_runtime"))

        val sysPrompt = WorkspaceTools.buildWorkspaceSystemPrompt(app, null, null, null)
        assertTrue(sysPrompt.contains("DEVICE RUNTIME & SHELL"))
        assertTrue(sysPrompt.contains("run_command"))

        val srcFile = File(app.cacheDir, "sample_${System.nanoTime()}.kt").apply {
            writeText("fun greet() = \"hi\"")
        }
        try {
            val cached = WorkspaceTools.cacheAttachmentLocally(
                context = app,
                displayName = srcFile.name,
                isImage = false,
                sourcePathOrUri = srcFile.absolutePath,
                mimeType = "text/plain",
                isContentUri = false
            )
            assertTrue(cached.readable)
            assertTrue(File(cached.cachedPath).exists())
            assertEquals("fun greet() = \"hi\"", File(cached.cachedPath).readText())
            File(cached.cachedPath).delete()
        } finally {
            srcFile.delete()
        }
    }

    @Test
    fun stalledPromiseDetectionAndFencedToolCallsWork() {
        assertTrue(WorkspaceTools.looksLikeStalledPromise("হ্যাঁ, আমি বর্তমান ফাইলটি পড়ে তারপর redesign করছি। এক moment..."))
        assertTrue(WorkspaceTools.looksLikeStalledPromise("Let me read demo-login.html first..."))
        assertTrue(WorkspaceTools.looksLikeStalledPromise(""))
        assertFalse(
            WorkspaceTools.looksLikeStalledPromise(
                "ফাইলটি সফলভাবে আপডেট করা হয়েছে:\n```html\n<!doctype html><html><body>Updated</body></html>\n```"
            )
        )

        val fenced = """
            ```tool_call
            {"name":"write_file","args":{"path":"demo-login.html","content":"<h1>Hi</h1>"}}
            ```
        """.trimIndent()
        val parsedFenced = WorkspaceTools.parseInlineToolCalls(fenced)
        assertEquals(1, parsedFenced.size)
        assertEquals("write_file", parsedFenced[0].name)
        assertTrue(parsedFenced[0].argumentsJson.contains("demo-login.html"))
        assertEquals("", WorkspaceTools.stripInlineToolCalls(fenced))

        val unclosed = """<tool_call>{"name":"list_files","arguments":{"path":""}}"""
        val parsedUnclosed = WorkspaceTools.parseInlineToolCalls(unclosed)
        assertEquals(1, parsedUnclosed.size)
        assertEquals("list_files", parsedUnclosed[0].name)
    }

    @Test
    fun persistentMemoryAndApprovalHelpersWork(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertTrue(WorkspaceTools.requiresApproval("write_file"))
        assertTrue(WorkspaceTools.requiresApproval("delete_file"))
        assertTrue(WorkspaceTools.requiresApproval("run_command"))
        assertFalse(WorkspaceTools.requiresApproval("read_file"))
        assertFalse(WorkspaceTools.requiresApproval("list_files"))

        val preview = WorkspaceTools.describeApproval(
            "write_file",
            """{"path":"demo-login.html","content":"<h1>Login</h1>"}"""
        )
        assertEquals("demo-login.html", preview.targetLabel)
        assertTrue(preview.previewText.contains("<h1>Login</h1>"))

        val memory = com.ayan.agent.data.AgentMemory(
            lastTaskGoal = "Redesign demo-login.html",
            completedSteps = listOf("read_file(demo-login.html) -> Read 80 lines"),
            modifiedFiles = listOf("demo-login.html"),
            workingFindings = listOf("read_file(demo-login.html): Uses basic CSS"),
            status = "INTERRUPTED_ERROR",
            lastError = "Rate limit 429",
            lastProviderId = "openrouter",
            lastModelId = "openrouter/free"
        )
        val promptWithMemory = WorkspaceTools.buildWorkspaceSystemPrompt(
            context = app,
            folderPath = null,
            folderUri = null,
            folderName = null,
            agentMemory = memory
        )
        assertTrue(promptWithMemory.contains("PERSISTENT AGENT MEMORY & CHECKPOINT"))
        assertTrue(promptWithMemory.contains("Redesign demo-login.html"))
        assertTrue(promptWithMemory.contains("demo-login.html"))
        assertTrue(promptWithMemory.contains("Rate limit 429"))

        assertTrue(com.ayan.agent.data.provider.isLimitError(com.ayan.agent.data.provider.ApiLimitException(429, "rate limit")))
        assertTrue(com.ayan.agent.data.provider.isTransientServerError(com.ayan.agent.data.provider.ApiLimitException(502, "Bad Gateway")))
    }

    @Test
    fun createFolderAndAskUserToolsWorkWithSecurityAndOptions(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = File(app.cacheDir, "ws_folder_ask_${System.nanoTime()}").apply { mkdirs() }
        try {
            assertTrue(WorkspaceTools.requiresApproval("create_folder"))
            assertFalse(WorkspaceTools.requiresApproval("ask_user"))

            val folderPreview = WorkspaceTools.describeApproval(
                "create_folder",
                """{"path":"src/components/auth"}"""
            )
            assertEquals("src/components/auth", folderPreview.targetLabel)

            val created = WorkspaceTools.executeTool(
                app, root.absolutePath, null, "create_folder", """{"path":"src/components/auth"}"""
            )
            assertTrue(created.success)
            assertTrue(File(root, "src/components/auth").isDirectory)

            val traversal = WorkspaceTools.executeTool(
                app, root.absolutePath, null, "create_folder", """{"path":"../../outside_dir"}"""
            )
            assertFalse(traversal.success)
            assertTrue(traversal.outputForModel.contains("escapes workspace root"))

            val qArgs = """{"question":"কোন কালার থিম চাও?","context_note":"ডিজাইনের আগে জানা দরকার","options":["Dark Glass","Clean Light"],"allow_custom":true}"""
            val parsedQ = WorkspaceTools.parseUserQuestionFromArgs(qArgs)
            assertEquals("কোন কালার থিম চাও?", parsedQ?.question)
            assertEquals("ডিজাইনের আগে জানা দরকার", parsedQ?.contextNote)
            assertEquals(listOf("Dark Glass", "Clean Light"), parsedQ?.options)
            assertEquals(true, parsedQ?.allowCustom)

            assertTrue(WorkspaceTools.agentToolSpecs.any { it.name == "create_folder" })
            assertTrue(WorkspaceTools.agentToolSpecs.any { it.name == "ask_user" })
            assertTrue(WorkspaceTools.noWorkspaceToolSpecs.any { it.name == "ask_user" })
        } finally {
            root.deleteRecursively()
        }
    }
}
