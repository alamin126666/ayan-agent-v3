package com.ayan.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.ayan.agent.data.AgentIntent
import com.ayan.agent.data.ClaudeCodeSkills
import com.ayan.agent.data.SettingsStore
import com.ayan.agent.data.WorkspaceTools
import com.ayan.agent.data.browser.SessionBrowserManager
import com.ayan.agent.data.github.GitHubClient
import com.ayan.agent.data.github.GitHubConnector
import com.ayan.agent.data.github.GitHubTokenPollResult
import java.io.File
import kotlinx.coroutines.flow.first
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
class GitHubAndSkillsTest {

    private val expectedAnthropicSkillIds = listOf(
        "academy-guide",
        "algorithmic-art",
        "brand-guidelines",
        "canvas-design",
        "claude-api",
        "discernment-nudge",
        "doc-coauthoring",
        "docx",
        "frontend-design",
        "internal-comms",
        "mcp-builder",
        "pdf",
        "pptx",
        "skill-creator",
        "slack-gif-creator",
        "theme-factory",
        "web-artifacts-builder",
        "webapp-testing",
        "xlsx",
        "browser-automation"
    )

    private val expectedApkSkillIds = listOf(
        "apk-reverse-engineering",
        "smali-elf-analysis",
        "apk-build-sign"
    )

    @Test
    fun all32SkillsAnd20AnthropicAssetsAreBundledAndReadable() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()

        assertEquals(32, ClaudeCodeSkills.builtInSkills.size)
        val builtInIds = ClaudeCodeSkills.builtInSkills.map { it.id }.toSet()

        (expectedAnthropicSkillIds + expectedApkSkillIds).forEach { id ->
            assertTrue("Missing skill id: $id", id in builtInIds)
            val md = ClaudeCodeSkills.loadBundledSkillMarkdown(app, id)
            assertNotNull("Missing SKILL.md asset for $id", md)
            assertTrue("Empty SKILL.md asset for $id", md!!.trim().length > 50)
        }

        // Legacy aliases resolve cleanly
        assertEquals("pdf", ClaudeCodeSkills.findSkillByName("pdf-processor", ClaudeCodeSkills.builtInSkills)?.id)
        assertEquals("xlsx", ClaudeCodeSkills.findSkillByName("xlsx-spreadsheet", ClaudeCodeSkills.builtInSkills)?.id)
        assertEquals("docx", ClaudeCodeSkills.findSkillByName("docx-document", ClaudeCodeSkills.builtInSkills)?.id)
        assertEquals("pptx", ClaudeCodeSkills.findSkillByName("pptx-presentation", ClaudeCodeSkills.builtInSkills)?.id)

        // Sync creates all skill directories in app storage
        val cachedDir = ClaudeCodeSkills.syncSkillsToAppCache(app, ClaudeCodeSkills.builtInSkills)
        assertNotNull(cachedDir)
        (expectedAnthropicSkillIds + expectedApkSkillIds).forEach { id ->
            assertTrue("Synced SKILL.md missing for $id", File(cachedDir, "$id/SKILL.md").exists())
        }
    }

    @Test
    fun readSkillToolLoadsBundledSkillsAndCompanionDocs() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()

        val claudeApiRes = WorkspaceTools.executeTool(
            app, null, null, "read_skill", """{"skill_name":"claude-api"}"""
        )
        assertTrue(claudeApiRes.success)
        assertTrue(claudeApiRes.outputForModel.contains("Claude API"))

        val mcpRes = WorkspaceTools.executeTool(
            app, null, null, "read_skill", """{"skill_name":"mcp-builder"}"""
        )
        assertTrue(mcpRes.success)
        assertTrue(mcpRes.outputForModel.contains("MCP Server Builder"))

        val pdfRes = WorkspaceTools.executeTool(
            app, null, null, "read_skill", """{"skill_name":"pdf"}"""
        )
        assertTrue(pdfRes.success)
        assertTrue(pdfRes.outputForModel.contains("FORMS.md"))

        val pdfFormsRes = WorkspaceTools.executeTool(
            app, null, null, "read_skill", """{"skill_name":"pdf","reference_file":"FORMS.md"}"""
        )
        assertTrue(pdfFormsRes.success)
        assertTrue(pdfFormsRes.outputForModel.contains("FORMS.md"))

        val browserSkillRes = WorkspaceTools.executeTool(
            app, null, null, "read_skill", """{"skill_name":"browser-automation"}"""
        )
        assertTrue(browserSkillRes.success)
        assertTrue(browserSkillRes.outputForModel.contains("browser_navigate"))
    }

    @Test
    fun openSourceGitHubSkillsCatalogHasOver100ReadableSkillsAndBrowserToolsAreRegistered() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val loadedCatalog = ClaudeCodeSkills.ensureCatalogLoaded(app)
        assertTrue("Expected 100+ catalog skills, got ${loadedCatalog.size}", loadedCatalog.size >= 100)

        val allSkills = ClaudeCodeSkills.allAvailableSkills(context = app)
        assertTrue("Expected 129+ total skills, got ${allSkills.size}", allSkills.size >= 129)

        val firstCatalog = loadedCatalog.first()
        val catalogSkillRes = WorkspaceTools.executeTool(
            app, null, null, "read_skill", """{"skill_name":"${firstCatalog.id}"}"""
        )
        assertTrue("Failed reading catalog skill ${firstCatalog.id}", catalogSkillRes.success)
        assertTrue(catalogSkillRes.outputForModel.trim().length > 40)

        val expectedBrowserTools = setOf(
            "browser_navigate",
            "browser_read_page",
            "browser_click",
            "browser_type",
            "browser_scroll",
            "browser_eval_js",
            "browser_devtools"
        )
        val noWsToolNames = WorkspaceTools.noWorkspaceToolSpecs.map { it.name }.toSet()
        val fullToolNames = WorkspaceTools.fullAgentToolSpecs.map { it.name }.toSet()
        expectedBrowserTools.forEach { toolName ->
            assertTrue("Missing $toolName in noWorkspaceToolSpecs", toolName in noWsToolNames)
            assertTrue("Missing $toolName in fullAgentToolSpecs", toolName in fullToolNames)
        }

        assertEquals(
            AgentIntent.CODING_TASK,
            ClaudeCodeSkills.classifyPromptIntent("browser diye example.com kholo")
        )

        val browserCtrl = SessionBrowserManager.forSession("unit-test-browser-session")
        assertEquals("https://example.com", browserCtrl.normalizeUserInputToUrl("example.com"))
        assertTrue(
            browserCtrl.normalizeUserInputToUrl("android compose tutorial")
                .startsWith("https://www.google.com/search?q=")
        )
    }

    @Test
    fun githubGatingAndApprovalRulesWorkProperly() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = SettingsStore(app)
        store.disconnectGitHub()
        assertFalse(store.githubConnected.first())

        // Disconnected prompt context explicitly disables GitHub access
        val disconnectedPrompt = WorkspaceTools.resolvePromptContext(
            context = app,
            folderPath = null,
            folderUri = null,
            folderName = null,
            latestUserPrompt = "আমার github repo তে README চেক করো",
            githubConnected = false,
            githubUsername = "",
            githubSelectedRepo = "",
            githubSelectedBranch = ""
        )
        assertTrue(disconnectedPrompt.isSubstantiveTask)
        assertFalse(disconnectedPrompt.systemPrompt.contains("GITHUB INTEGRATION ACTIVE"))
        assertTrue(disconnectedPrompt.systemPrompt.contains("NOT CONNECTED"))

        // Disconnected execution must reject github_* tools
        val blockedExec = WorkspaceTools.executeTool(
            app,
            null,
            null,
            "github_list_repos",
            "{}"
        )
        assertFalse(blockedExec.success)
        assertTrue(blockedExec.outputForModel.contains("NOT connected"))

        // Connected prompt context exposes selected repo and instructions
        val connectedPrompt = WorkspaceTools.resolvePromptContext(
            context = app,
            folderPath = null,
            folderUri = null,
            folderName = null,
            latestUserPrompt = "আমার github repo তে README চেক করো",
            githubConnected = true,
            githubUsername = "alamin126666",
            githubSelectedRepo = "alamin126666/demo-repo",
            githubSelectedBranch = "main"
        )
        assertTrue(connectedPrompt.isSubstantiveTask)
        assertTrue(connectedPrompt.systemPrompt.contains("GITHUB INTEGRATION ACTIVE"))
        assertTrue(connectedPrompt.systemPrompt.contains("@alamin126666"))
        assertTrue(connectedPrompt.systemPrompt.contains("alamin126666/demo-repo"))

        // Approval checks: reads need no approval; writes/creates/deletes require approval
        assertFalse(WorkspaceTools.requiresApproval("github_list_repos", "{}"))
        assertFalse(WorkspaceTools.requiresApproval("github_list_files", "{}"))
        assertFalse(WorkspaceTools.requiresApproval("github_read_file", """{"path":"README.md"}"""))
        assertFalse(WorkspaceTools.requiresApproval("github_search_code", """{"query":"MainActivity"}"""))
        assertFalse(WorkspaceTools.requiresApproval("github_list_commits_branches", "{}"))
        assertFalse(WorkspaceTools.requiresApproval("github_issues_prs", """{"action":"list"}"""))

        assertTrue(WorkspaceTools.requiresApproval("github_write_file", """{"path":"README.md","content":"hi"}"""))
        assertTrue(WorkspaceTools.requiresApproval("github_delete_file", """{"path":"old.txt"}"""))
        assertTrue(WorkspaceTools.requiresApproval("github_create_branch", """{"branch_name":"feat/test"}"""))
        assertTrue(WorkspaceTools.requiresApproval("github_issues_prs", """{"action":"create_issue","title":"Bug"}"""))
        assertTrue(WorkspaceTools.requiresApproval("github_issues_prs", """{"action":"create_pr","title":"PR","head":"feat"}"""))
    }

    @Test
    fun githubClientParsesAccountsReposAndOwnerNames() {
        assertEquals("owner" to "repo", GitHubClient.parseOwnerAndRepo("owner/repo"))
        assertEquals("owner" to "repo", GitHubClient.parseOwnerAndRepo("https://github.com/owner/repo.git"))
        assertNull(GitHubClient.parseOwnerAndRepo("invalid"))

        val acc = GitHubClient.parseAccountJson(
            """{"login":"alamin126666","name":"Alamin","avatar_url":"https://example.com/a.png","public_repos":12}"""
        )
        assertEquals("alamin126666", acc.login)
        assertEquals("Alamin", acc.name)
        assertEquals(12, acc.publicRepos)

        val repos = GitHubClient.parseReposJson(
            """
            [
              {
                "id": 101,
                "name": "ayan-agent",
                "full_name": "alamin126666/ayan-agent",
                "owner": {"login": "alamin126666"},
                "private": true,
                "default_branch": "main",
                "description": "AI agent app",
                "language": "Kotlin",
                "stargazers_count": 42
              }
            ]
            """.trimIndent()
        )
        assertEquals(1, repos.size)
        assertEquals("alamin126666/ayan-agent", repos[0].fullName)
        assertTrue(repos[0].isPrivate)
        assertEquals("Kotlin", repos[0].language)
        assertEquals(42, repos[0].stargazersCount)
    }

    @Test
    fun githubConnectorParsesDeviceFlowAndTokenHeuristics() = runBlocking {
        val device = GitHubConnector.parseDeviceCodeResponse(
            """
            {
              "device_code": "3584d83530557fdd1f46af8289938c8ef79f9dc5",
              "user_code": "WDJB-MJHT",
              "verification_uri": "https://github.com/login/device",
              "verification_uri_complete": "https://github.com/login/device?user_code=WDJB-MJHT",
              "expires_in": 900,
              "interval": 5
            }
            """.trimIndent()
        )
        assertEquals("WDJB-MJHT", device.userCode)
        assertEquals("https://github.com/login/device", device.verificationUri)
        assertEquals(900, device.expiresIn)
        assertEquals(5, device.interval)

        assertTrue(
            GitHubConnector.parseAccessTokenResponse("""{"error":"authorization_pending"}""")
                is GitHubTokenPollResult.Pending
        )
        val slow = GitHubConnector.parseAccessTokenResponse("""{"error":"slow_down","interval":12}""")
        assertTrue(slow is GitHubTokenPollResult.SlowDown)
        assertEquals(12, (slow as GitHubTokenPollResult.SlowDown).newIntervalSec)

        val denied = GitHubConnector.parseAccessTokenResponse(
            """{"error":"access_denied","error_description":"User cancelled"}"""
        )
        assertTrue(denied is GitHubTokenPollResult.Error)
        assertEquals("access_denied", (denied as GitHubTokenPollResult.Error).code)

        val ok = GitHubConnector.parseAccessTokenResponse(
            """{"access_token":"gho_16C7e42F292c6912E7710c838347Ae178B4a","token_type":"bearer"}"""
        )
        assertTrue(ok is GitHubTokenPollResult.Success)
        assertEquals(
            "gho_16C7e42F292c6912E7710c838347Ae178B4a",
            (ok as GitHubTokenPollResult.Success).accessToken
        )

        assertTrue(GitHubConnector.isLikelyGitHubToken("ghp_1234567890abcdefghij1234567890"))
        assertTrue(GitHubConnector.isLikelyGitHubToken("github_pat_11ABC_1234567890abcdefghij"))
        assertTrue(GitHubConnector.isLikelyGitHubToken("gho_16C7e42F292c6912E7710c838347Ae178B4a"))
        assertFalse(GitHubConnector.isLikelyGitHubToken("short"))
        assertFalse(GitHubConnector.isLikelyGitHubToken("not a valid github token with spaces"))

        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = SettingsStore(app)
        store.setGitHubOauthClientId("Ov23liTestClientId123")
        store.setGitHubOauthClientSecret("sec_test_987654321")
        assertEquals("Ov23liTestClientId123", store.githubOauthClientId.first())
        assertEquals("sec_test_987654321", store.githubOauthClientSecret.first())
        store.setGitHubOauthClientId("")
        store.setGitHubOauthClientSecret("")
        assertEquals("", store.githubOauthClientId.first())
        assertEquals("", store.githubOauthClientSecret.first())
    }

    @Test
    fun githubDirectAuthorizeUsesOAuthNeverPatFallback() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = SettingsStore(app)
        store.setGitHubOauthClientId("")
        store.setGitHubOauthClientSecret("")
        GitHubConnector.resetStage()

        val webUrl = GitHubConnector.buildWebAuthorizeUrl("Ov23liDemo123", "csrf-state-xyz")
        assertTrue(webUrl.startsWith("https://github.com/login/oauth/authorize?"))
        assertTrue(webUrl.contains("client_id=Ov23liDemo123"))
        assertTrue(webUrl.contains("redirect_uri=ayanagent%3A%2F%2Fgithub-callback"))
        assertTrue(webUrl.contains("state=csrf-state-xyz"))
        assertFalse(webUrl.contains("/settings/tokens"))

        if (!GitHubConnector.hasBundledOAuthClient()) {
            GitHubConnector.startDirectAuthorize(app)
            val deadline = System.currentTimeMillis() + 3_000L
            while (GitHubConnector.stage.value is com.ayan.agent.data.github.GitHubConnectStage.Idle &&
                System.currentTimeMillis() < deadline
            ) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(50L)
            }
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            val st = GitHubConnector.stage.value
            assertTrue("Expected NeedsOAuthSetup instead of WaitingBrowserToken, was $st", st is com.ayan.agent.data.github.GitHubConnectStage.NeedsOAuthSetup)
            assertFalse(st is com.ayan.agent.data.github.GitHubConnectStage.WaitingBrowserToken)
        }
        GitHubConnector.resetStage()
    }

    @Test
    fun hermesAndOpenCodeSkillsSupportMultiSkillBatchReading() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val catalog = ClaudeCodeSkills.ensureCatalogLoaded(app)
        assertTrue(catalog.any { it.source == "NousResearch/hermes-agent" })
        assertTrue(catalog.any { it.source == "anomalyco/opencode" })
        assertTrue(catalog.any { it.id == "hermes-agent" })
        assertTrue(catalog.any { it.id == "opencode-plan-build-workflow" })

        assertFalse(WorkspaceTools.requiresApproval("read_skills", "{}"))
        assertTrue(WorkspaceTools.noWorkspaceToolSpecs.any { it.name == "read_skills" })
        assertTrue(WorkspaceTools.fullAgentToolSpecs.any { it.name == "read_skills" })

        val batchRes = WorkspaceTools.executeTool(
            context = app,
            folderPath = null,
            folderUri = null,
            toolName = "read_skills",
            argumentsJson = """{"skill_names":["hermes-agent","opencode-plan-build-workflow","hermes-simplify-code","opencode-unit-tests"]}"""
        )
        assertTrue("Batch read_skills failed: ${batchRes.outputForModel}", batchRes.success)
        assertTrue(batchRes.outputForModel.contains("Batch Loaded 4 Skills"))
        assertTrue(batchRes.outputForModel.contains("Hermes Agent"))
        assertTrue(batchRes.outputForModel.contains("OpenCode Plan -> Build Workflow"))
        assertTrue(batchRes.outputForModel.contains("Evaluation Rule:"))

        val inlineBatchRes = WorkspaceTools.executeTool(
            context = app,
            folderPath = null,
            folderUri = null,
            toolName = "read_skill",
            argumentsJson = """{"skill_name":"hermes-dogfood, opencode-patch-precision"}"""
        )
        assertTrue(inlineBatchRes.success)
        assertTrue(inlineBatchRes.outputForModel.contains("Batch Loaded 2 Skills"))
    }
}
