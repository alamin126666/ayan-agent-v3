package com.ayan.agent.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Base64
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.ayan.agent.data.browser.SessionBrowserManager
import com.ayan.agent.data.github.GitHubClient
import com.google.gson.Gson
import com.google.gson.JsonObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class WorkspaceAccessStatus(
    val hasFolderSelected: Boolean,
    val displayName: String,
    val pathOrUri: String?,
    val isReadable: Boolean,
    val needsStoragePermission: Boolean,
    val fileCount: Int = 0,
    val dirCount: Int = 0,
    val note: String? = null
)

data class AgentToolSpec(
    val name: String,
    val description: String,
    val parametersJsonSchema: String
)

data class AgentToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
    val isInlineFallback: Boolean = false
)

data class ToolExecutionResult(
    val feedKind: FeedKind,
    val summaryTitle: String,
    val outputForModel: String,
    val success: Boolean
)

data class ApprovalDetails(
    val toolName: String,
    val actionLabel: String,
    val targetLabel: String,
    val previewText: String
)

data class WorkspacePromptBundle(
    val systemPrompt: String,
    val claudeContext: WorkspaceClaudeContext,
    val matchedSkills: List<ClaudeSkill>,
    val allSkills: List<ClaudeSkill>,
    val isSubstantiveTask: Boolean = true,
    val intent: AgentIntent = if (isSubstantiveTask) AgentIntent.CODING_TASK else AgentIntent.CASUAL_CHAT
)

object WorkspaceTools {

    private val gson = Gson()

    private val IGNORED_DIRS = setOf(
        ".git", ".gradle", "build", "node_modules", ".idea", "__pycache__", ".dart_tool", ".cxx",
        "vendor", ".venv", "venv", ".next", "dist", "target", ".kotlin", "Pods",
        WorkspaceBackupManager.BACKUP_DIR_NAME
    )

    private val BINARY_EXTENSIONS = setOf(
        "png", "jpg", "jpeg", "webp", "gif", "bmp", "ico", "mp3", "mp4", "wav",
        "ogg", "zip", "jar", "aar", "apk", "aab", "so", "dex", "class", "pdf",
        "ttf", "otf", "woff", "woff2", "db", "sqlite", "exe", "bin"
    )

    val agentToolSpecs: List<AgentToolSpec> = listOf(
        AgentToolSpec(
            name = "list_files",
            description = "List files and folders inside the active project workspace.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "path": { "type": "string", "description": "Relative subfolder path inside project, or empty string for project root." },
                    "recursive": { "type": "boolean", "description": "Whether to list subdirectories recursively (default true)." },
                    "max_depth": { "type": "integer", "description": "Max folder depth when recursive is true (default 3)." }
                  }
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "read_file",
            description = "Read the text contents of a file inside the active project workspace with line numbers.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "path": { "type": "string", "description": "Relative file path inside the project (e.g. app/build.gradle.kts)." },
                    "start_line": { "type": "integer", "description": "1-based start line (default 1)." },
                    "end_line": { "type": "integer", "description": "1-based end line inclusive (default 250)." }
                  },
                  "required": ["path"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "search_files",
            description = "Search for a text query across files inside the active project workspace.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "query": { "type": "string", "description": "Text to search for (case-insensitive)." },
                    "path": { "type": "string", "description": "Optional relative subfolder path to restrict search." }
                  },
                  "required": ["query"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "write_file",
            description = "Create or overwrite a file in the active project workspace with new content.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "path": { "type": "string", "description": "Relative file path inside the project." },
                    "content": { "type": "string", "description": "Full text content to write to the file." }
                  },
                  "required": ["path", "content"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "delete_file",
            description = "Delete a file inside the active project workspace.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "path": { "type": "string", "description": "Relative file path inside the project." }
                  },
                  "required": ["path"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "edit_file",
            description = "Claude Code-style surgical edit: replace an exact unique substring in an existing file with a diff preview.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "path": { "type": "string", "description": "Relative file path inside the project." },
                    "old_string": { "type": "string", "description": "Exact existing text to replace (must match uniquely unless replace_all=true)." },
                    "new_string": { "type": "string", "description": "Replacement text." },
                    "replace_all": { "type": "boolean", "description": "Replace all occurrences instead of requiring a single unique match (default false)." }
                  },
                  "required": ["path", "old_string", "new_string"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "glob_files",
            description = "Find workspace file paths matching a glob pattern like '**/*.kt', 'src/*.ts', or '*.json'.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "pattern": { "type": "string", "description": "Glob pattern such as **/*.kt, *.html, src/*.py" },
                    "path": { "type": "string", "description": "Optional relative subfolder path to start matching from." }
                  },
                  "required": ["pattern"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "read_skill",
            description = "Load one or multiple full SKILL.md docs (Built-in, Anthropics, Hermes AI Agent, OpenCode, or GitHub skills) or a companion reference file before executing specialized work.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "skill_name": { "type": "string", "description": "Single skill ID/name or comma-separated IDs (e.g. hermes-agent, opencode-plan-build-workflow, systematic-debugging)." },
                    "skill_names": {
                      "type": "array",
                      "description": "Optional list of multiple skill IDs to batch-read together in one call.",
                      "items": { "type": "string" }
                    },
                    "reference_file": { "type": "string", "description": "Optional companion file inside the skill directory (e.g. FORMS.md, REFERENCE.md, python/SKILL.md)." }
                  }
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "read_skills",
            description = "Batch-read MULTIPLE candidate SKILL.md guides in a single call so you can compare all of them and apply ONLY the skill(s) genuinely required for the user's task.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "skill_names": {
                      "type": "array",
                      "description": "List of 2 to 8 candidate skill IDs to read together (e.g. [\"hermes-codebase-inspection\", \"opencode-plan-build-workflow\", \"systematic-debugging\", \"hermes-simplify-code\"]).",
                      "items": { "type": "string" }
                    }
                  },
                  "required": ["skill_names"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "todo_write",
            description = "Create or update a visible Claude Code task checklist for multi-step work.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "todos": {
                      "type": "array",
                      "description": "Ordered list of task items.",
                      "items": {
                        "type": "object",
                        "properties": {
                          "id": { "type": "string" },
                          "content": { "type": "string" },
                          "status": { "type": "string", "enum": ["pending", "in_progress", "completed"] }
                        },
                        "required": ["id", "content", "status"]
                      }
                    }
                  },
                  "required": ["todos"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "create_folder",
            description = "Create a new folder (and nested parent folders) inside the active project workspace.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "path": { "type": "string", "description": "Relative folder path inside the project (e.g. src/components or demo-login)." }
                  },
                  "required": ["path"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "ask_user",
            description = "Ask the user a short clarifying question with optional quick-pick choices when requirements, design style, or implementation choices are ambiguous.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "question": { "type": "string", "description": "Clear, concise question in the user's language." },
                    "context_note": { "type": "string", "description": "Optional brief context explaining why you are asking." },
                    "options": {
                      "type": "array",
                      "description": "2 to 5 short selectable answer options.",
                      "items": { "type": "string" }
                    },
                    "allow_custom": { "type": "boolean", "description": "Allow user to type a custom answer (default true)." }
                  },
                  "required": ["question"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "web_search",
            description = "Search the live web (DuckDuckGo) for up-to-date documentation, packages, errors, or facts.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "query": { "type": "string", "description": "Search query string." },
                    "max_results": { "type": "integer", "description": "Number of results to return (1-15, default 8)." }
                  },
                  "required": ["query"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "web_fetch",
            description = "Fetch a public http/https webpage or API document cleanly as readable text without needing the UI browser.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "url": { "type": "string", "description": "Full http:// or https:// URL to fetch." },
                    "max_chars": { "type": "integer", "description": "Maximum text characters to return (default 12000)." }
                  },
                  "required": ["url"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "list_backups",
            description = "List automatic pre-edit/pre-delete source backups stored for the active workspace.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "path": { "type": "string", "description": "Optional relative file path filter." },
                    "limit": { "type": "integer", "description": "Max snapshots to list (default 20)." }
                  }
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "restore_backup",
            description = "Restore a workspace file from an automatic snapshot backup by backup_id or relative file path.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "backup_id": { "type": "string", "description": "Exact snapshot ID from list_backups (optional if path provided)." },
                    "path": { "type": "string", "description": "Relative file path to restore latest snapshot for." }
                  }
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "run_command",
            description = "Execute a shell command inside the active project directory or in-app Termux shell (e.g. mkdir, ls, python3, node, php, gradle, syntax checks). Set background=true for dev servers or long-running processes so you can keep thinking and running other commands.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "command": { "type": "string", "description": "Shell command to execute inside the workspace or device shell." },
                    "background": { "type": "boolean", "description": "Set true to launch in background and return a job_id immediately while keeping the command running." }
                  },
                  "required": ["command"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "list_background_commands",
            description = "List all background shell commands started during this session with their job_id, running status, exit code, and line count.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {}
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "read_background_command",
            description = "Read recent stdout/stderr output lines from a background command job_id.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "job_id": { "type": "string", "description": "Background job ID (e.g. bg_1)." },
                    "tail_lines": { "type": "integer", "description": "Number of recent lines to return (default 80)." }
                  },
                  "required": ["job_id"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "stop_background_command",
            description = "Stop a running background shell command by job_id.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "job_id": { "type": "string", "description": "Background job ID to terminate (e.g. bg_1)." }
                  },
                  "required": ["job_id"]
                }
            """.trimIndent()
        )
    )

    val browserToolSpecs: List<AgentToolSpec> = listOf(
        AgentToolSpec(
            name = "browser_navigate",
            description = "Open a URL or search query in the session's built-in Chrome browser tab and return the page title, links, inputs, buttons, and visible text.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "url": { "type": "string", "description": "http:// or https:// URL (or search query) to open in the in-app Chrome browser." }
                  },
                  "required": ["url"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "browser_read_page",
            description = "Read the current browser page's title, URL, visible text, links, inputs, and button selectors.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "max_chars": { "type": "integer", "description": "Maximum text characters to read (default 6000)." }
                  }
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "browser_click",
            description = "Click a button, link, or interactive element in the built-in browser by CSS selector or visible button/link text.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "target": { "type": "string", "description": "CSS selector (e.g. #submit, a.login) or visible text on the button/link." }
                  },
                  "required": ["target"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "browser_type",
            description = "Type text into an input or textarea in the built-in browser and optionally submit the form.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "selector": { "type": "string", "description": "CSS selector, placeholder, name, or aria-label of the input field." },
                    "text": { "type": "string", "description": "Text to type into the field." },
                    "submit": { "type": "boolean", "description": "Submit form or press Enter after typing (default false)." }
                  },
                  "required": ["selector", "text"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "browser_scroll",
            description = "Scroll the active web page in the built-in browser.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "direction": { "type": "string", "enum": ["down", "up", "top", "bottom"], "description": "Scroll direction (default down)." },
                    "amount_px": { "type": "integer", "description": "Pixels to scroll for up/down (default 600)." }
                  }
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "browser_eval_js",
            description = "Run JavaScript on the active page in the built-in browser and inspect the returned result.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "script": { "type": "string", "description": "JavaScript snippet to evaluate inside the current page." }
                  },
                  "required": ["script"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "browser_devtools",
            description = "Inspect built-in Chrome DevTools telemetry: Console errors/logs, Network fetch/XHR requests, Sources (HTML/JS/CSS), DOM Elements HTML, or Storage (cookies/localStorage/sessionStorage).",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "section": { "type": "string", "enum": ["all", "console", "network", "sources", "elements", "storage"], "description": "DevTools section to inspect (default all)." }
                  }
                }
            """.trimIndent()
        )
    )

    val runCommandToolSpec: AgentToolSpec = agentToolSpecs.first { it.name == "run_command" }

    val noWorkspaceToolSpecs: List<AgentToolSpec> = listOf(
        agentToolSpecs.first { it.name == "read_skill" },
        agentToolSpecs.first { it.name == "read_skills" },
        agentToolSpecs.first { it.name == "todo_write" },
        agentToolSpecs.first { it.name == "ask_user" },
        agentToolSpecs.first { it.name == "web_search" },
        agentToolSpecs.first { it.name == "web_fetch" },
        runCommandToolSpec,
        agentToolSpecs.first { it.name == "list_background_commands" },
        agentToolSpecs.first { it.name == "read_background_command" },
        agentToolSpecs.first { it.name == "stop_background_command" }
    ) + browserToolSpecs

    val fullAgentToolSpecs: List<AgentToolSpec>
        get() = agentToolSpecs + browserToolSpecs

    val githubToolSpecs: List<AgentToolSpec> = listOf(
        AgentToolSpec(
            name = "github_list_repos",
            description = "List repositories accessible by the connected GitHub account.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "filter": { "type": "string", "description": "Optional substring filter for repo name or language." }
                  }
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "github_list_files",
            description = "List files/directories or recursive file tree in the connected/selected GitHub repository.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "repo": { "type": "string", "description": "Optional 'owner/repo'. Defaults to currently selected GitHub repository." },
                    "path": { "type": "string", "description": "Relative directory path (empty for root)." },
                    "branch": { "type": "string", "description": "Optional branch or tag name. Defaults to selected/default branch." },
                    "recursive": { "type": "boolean", "description": "List full recursive repository tree when true (default false)." }
                  }
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "github_read_file",
            description = "Read a text file with line numbers from the connected GitHub repository.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "path": { "type": "string", "description": "Relative file path in the GitHub repository." },
                    "repo": { "type": "string", "description": "Optional 'owner/repo'. Defaults to currently selected GitHub repository." },
                    "branch": { "type": "string", "description": "Optional branch name." },
                    "start_line": { "type": "integer", "description": "1-based start line (default 1)." },
                    "end_line": { "type": "integer", "description": "1-based end line inclusive (default 250)." }
                  },
                  "required": ["path"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "github_search_code",
            description = "Search code across files inside the connected GitHub repository.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "query": { "type": "string", "description": "Code or symbol query to search for." },
                    "repo": { "type": "string", "description": "Optional 'owner/repo'. Defaults to selected GitHub repository." }
                  },
                  "required": ["query"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "github_write_file",
            description = "Create or update a file and commit it directly to the connected GitHub repository.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "path": { "type": "string", "description": "File path in the repository." },
                    "content": { "type": "string", "description": "Full updated file content." },
                    "commit_message": { "type": "string", "description": "Git commit message." },
                    "repo": { "type": "string", "description": "Optional 'owner/repo'. Defaults to selected GitHub repository." },
                    "branch": { "type": "string", "description": "Optional target branch." }
                  },
                  "required": ["path", "content", "commit_message"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "github_delete_file",
            description = "Delete a file from the connected GitHub repository with a commit message.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "path": { "type": "string", "description": "File path in the repository." },
                    "commit_message": { "type": "string", "description": "Git commit message." },
                    "repo": { "type": "string", "description": "Optional 'owner/repo'. Defaults to selected GitHub repository." },
                    "branch": { "type": "string", "description": "Optional target branch." }
                  },
                  "required": ["path", "commit_message"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "github_list_commits_branches",
            description = "List branches and recent commits of the connected GitHub repository.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "repo": { "type": "string", "description": "Optional 'owner/repo'. Defaults to selected GitHub repository." },
                    "branch": { "type": "string", "description": "Optional branch to list commits from." }
                  }
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "github_create_branch",
            description = "Create a new Git branch in the connected GitHub repository.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "new_branch": { "type": "string", "description": "New branch name." },
                    "from_branch": { "type": "string", "description": "Base branch name (defaults to selected/default branch)." },
                    "repo": { "type": "string", "description": "Optional 'owner/repo'." }
                  },
                  "required": ["new_branch"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "github_create_repo",
            description = "Create a new GitHub repository under the connected GitHub account.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "name": { "type": "string", "description": "New repository name." },
                    "description": { "type": "string", "description": "Optional repository description." },
                    "private": { "type": "boolean", "description": "Create as private repository (default false)." },
                    "auto_init": { "type": "boolean", "description": "Initialize repository with README (default true)." }
                  },
                  "required": ["name"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "github_edit_file",
            description = "Surgically edit an existing file on GitHub by replacing an exact substring and committing directly.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "path": { "type": "string", "description": "File path in the repository." },
                    "old_string": { "type": "string", "description": "Exact existing text to replace." },
                    "new_string": { "type": "string", "description": "Replacement text." },
                    "commit_message": { "type": "string", "description": "Git commit message." },
                    "repo": { "type": "string", "description": "Optional 'owner/repo'. Defaults to selected GitHub repository." },
                    "branch": { "type": "string", "description": "Optional target branch." },
                    "replace_all": { "type": "boolean", "description": "Replace all occurrences (default false)." }
                  },
                  "required": ["path", "old_string", "new_string", "commit_message"]
                }
            """.trimIndent()
        ),
        AgentToolSpec(
            name = "github_issues_prs",
            description = "List Issues/PRs, create an Issue or Pull Request, add a comment, merge a PR, or close/reopen an Issue/PR on GitHub.",
            parametersJsonSchema = """
                {
                  "type": "object",
                  "properties": {
                    "action": { "type": "string", "enum": ["list", "create_issue", "create_pr", "comment", "merge_pr", "close", "reopen"], "description": "Action to perform (default list)." },
                    "repo": { "type": "string", "description": "Optional 'owner/repo'." },
                    "state": { "type": "string", "description": "Filter state when listing: open, closed, all (default open)." },
                    "number": { "type": "integer", "description": "Issue or PR number (required for comment, merge_pr, close, reopen)." },
                    "title": { "type": "string", "description": "Issue/PR title (or commit title when merging PR)." },
                    "body": { "type": "string", "description": "Issue/PR description or comment text." },
                    "head": { "type": "string", "description": "Source branch for PR (required for create_pr)." },
                    "base": { "type": "string", "description": "Target branch for PR (defaults to main/selected branch)." },
                    "merge_method": { "type": "string", "enum": ["merge", "squash", "rebase"], "description": "PR merge strategy (default merge)." }
                  }
                }
            """.trimIndent()
        )
    )

    data class CachedAttachmentResult(
        val cachedPath: String,
        val mimeType: String,
        val isImage: Boolean,
        val readable: Boolean
    )

    suspend fun cacheAttachmentLocally(
        context: Context,
        displayName: String,
        isImage: Boolean,
        sourcePathOrUri: String,
        mimeType: String,
        isContentUri: Boolean
    ): CachedAttachmentResult = withContext(Dispatchers.IO) {
        val cacheDir = File(context.filesDir, "attachments_cache").apply { mkdirs() }
        val rawBytes = runCatching {
            if (isContentUri) {
                context.contentResolver.openInputStream(Uri.parse(sourcePathOrUri))?.use { it.readBytes() }
            } else {
                File(sourcePathOrUri).takeIf { it.exists() && it.canRead() }?.readBytes()
            }
        }.getOrNull()

        if (rawBytes == null) {
            return@withContext CachedAttachmentResult(
                cachedPath = sourcePathOrUri,
                mimeType = mimeType,
                isImage = isImage,
                readable = false
            )
        }

        if (isImage) {
            val jpegBytes = compressImageForVision(rawBytes)
            if (jpegBytes != null) {
                val outFile = File(cacheDir, "${UUID.randomUUID()}.jpg")
                outFile.writeBytes(jpegBytes)
                return@withContext CachedAttachmentResult(
                    cachedPath = outFile.absolutePath,
                    mimeType = "image/jpeg",
                    isImage = true,
                    readable = true
                )
            }
            // Fallback: copy original bytes if BitmapFactory unavailable (e.g. synthetic test)
            val ext = displayName.substringAfterLast('.', "png").lowercase(Locale.US).ifBlank { "png" }
            val outFile = File(cacheDir, "${UUID.randomUUID()}.$ext")
            outFile.writeBytes(rawBytes)
            return@withContext CachedAttachmentResult(
                cachedPath = outFile.absolutePath,
                mimeType = mimeType,
                isImage = true,
                readable = true
            )
        } else {
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(40).ifBlank { "file.txt" }
            val outFile = File(cacheDir, "${UUID.randomUUID()}_$safeName")
            val slice = if (rawBytes.size > 250_000) rawBytes.copyOf(250_000) else rawBytes
            outFile.writeBytes(slice)
            return@withContext CachedAttachmentResult(
                cachedPath = outFile.absolutePath,
                mimeType = mimeType,
                isImage = false,
                readable = true
            )
        }
    }

    fun readImageAsVisionData(
        context: Context,
        pathOrUri: String,
        mimeType: String
    ): Pair<String?, String> {
        val rawBytes = runCatching {
            if (pathOrUri.startsWith("content://") || pathOrUri.startsWith("file://")) {
                context.contentResolver.openInputStream(Uri.parse(pathOrUri))?.use { it.readBytes() }
            } else {
                File(pathOrUri).takeIf { it.exists() && it.canRead() }?.readBytes()
            }
        }.getOrNull() ?: return null to mimeType

        val compressed = if (rawBytes.size > 350_000 || !mimeType.equals("image/jpeg", ignoreCase = true)) {
            compressImageForVision(rawBytes)
        } else null

        return if (compressed != null) {
            Base64.encodeToString(compressed, Base64.NO_WRAP) to "image/jpeg"
        } else if (rawBytes.size <= 4 * 1024 * 1024) {
            Base64.encodeToString(rawBytes, Base64.NO_WRAP) to mimeType
        } else {
            null to mimeType
        }
    }

    private fun compressImageForVision(rawBytes: ByteArray): ByteArray? = runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@runCatching null

        val maxDim = 1280
        var sample = 1
        while (boundsOpts.outWidth / sample > maxDim * 2 || boundsOpts.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: return@runCatching null

        val w = decoded.width
        val h = decoded.height
        val scaled = if (w > maxDim || h > maxDim) {
            val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
            val nw = (w * ratio).toInt().coerceAtLeast(1)
            val nh = (h * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, nw, nh, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 84, baos)
        scaled.recycle()
        baos.toByteArray()
    }.getOrNull()

    fun hasStorageReadAccess(context: Context): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    } catch (_: Exception) {
        false
    }

    suspend fun diagnoseWorkspace(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        folderName: String?
    ): WorkspaceAccessStatus = withContext(Dispatchers.IO) {
        when {
            !folderPath.isNullOrBlank() -> {
                val root = File(folderPath)
                val name = folderName?.takeIf { it.isNotBlank() } ?: root.name.ifBlank { folderPath }
                val storageGranted = hasStorageReadAccess(context)
                val isSharedStorage = folderPath.startsWith("/storage/") || folderPath.startsWith("/sdcard")
                val children = runCatching { root.listFiles() }.getOrNull()
                if (!root.exists()) {
                    return@withContext WorkspaceAccessStatus(
                        hasFolderSelected = true,
                        displayName = name,
                        pathOrUri = folderPath,
                        isReadable = false,
                        needsStoragePermission = isSharedStorage && !storageGranted,
                        note = "ফোল্ডারটি পাওয়া যাচ্ছে না অথবা স্টোরেজ অনুমতি প্রয়োজন।"
                    )
                }
                if (isSharedStorage && !storageGranted) {
                    return@withContext WorkspaceAccessStatus(
                        hasFolderSelected = true,
                        displayName = name,
                        pathOrUri = folderPath,
                        isReadable = false,
                        needsStoragePermission = true,
                        note = "Android Storage অ্যাক্সেস অনুমতি ছাড়া এই ফোল্ডারের কোড ও ফাইল পড়া যাবে না।"
                    )
                }
                if (children == null) {
                    return@withContext WorkspaceAccessStatus(
                        hasFolderSelected = true,
                        displayName = name,
                        pathOrUri = folderPath,
                        isReadable = false,
                        needsStoragePermission = isSharedStorage,
                        note = "এই ফোল্ডারটি পড়া যাচ্ছে না।"
                    )
                }
                var files = 0
                var dirs = 0
                countLocalQuick(root, 0, maxDepth = 4) { isDir ->
                    if (isDir) dirs++ else files++
                }
                WorkspaceAccessStatus(
                    hasFolderSelected = true,
                    displayName = name,
                    pathOrUri = folderPath,
                    isReadable = true,
                    needsStoragePermission = false,
                    fileCount = files,
                    dirCount = dirs
                )
            }
            !folderUri.isNullOrBlank() -> {
                val uri = Uri.parse(folderUri)
                val rootDoc = runCatching { DocumentFile.fromTreeUri(context, uri) }.getOrNull()
                val name = folderName?.takeIf { it.isNotBlank() } ?: rootDoc?.name ?: "SAF Folder"
                if (rootDoc == null || !rootDoc.exists() || !rootDoc.canRead()) {
                    return@withContext WorkspaceAccessStatus(
                        hasFolderSelected = true,
                        displayName = name,
                        pathOrUri = folderUri,
                        isReadable = false,
                        needsStoragePermission = false,
                        note = "SAF ফোল্ডারের অনুমতি হারিয়ে গেছে। অনুগ্রহ করে ফোল্ডারটি আবার সিলেক্ট করুন।"
                    )
                }
                val children = runCatching { rootDoc.listFiles() }.getOrNull().orEmpty()
                val dirs = children.count { it.isDirectory }
                val files = children.count { !it.isDirectory }
                WorkspaceAccessStatus(
                    hasFolderSelected = true,
                    displayName = name,
                    pathOrUri = folderUri,
                    isReadable = true,
                    needsStoragePermission = false,
                    fileCount = files,
                    dirCount = dirs
                )
            }
            else -> WorkspaceAccessStatus(
                hasFolderSelected = false,
                displayName = "",
                pathOrUri = null,
                isReadable = false,
                needsStoragePermission = false
            )
        }
    }

    fun requiresApproval(toolName: String): Boolean =
        requiresApproval(toolName, "")

    fun requiresApproval(toolName: String, argumentsJson: String): Boolean {
        val clean = toolName.trim()
        if (clean in setOf("write_file", "edit_file", "delete_file", "create_folder", "restore_backup", "run_command")) {
            return true
        }
        if (clean in setOf("github_write_file", "github_edit_file", "github_delete_file", "github_create_branch", "github_create_repo")) {
            return true
        }
        if (clean == "github_issues_prs") {
            val action = runCatching {
                if (argumentsJson.isBlank()) ""
                else gson.fromJson(argumentsJson, JsonObject::class.java)
                    ?.get("action")?.takeIf { !it.isJsonNull }?.asString.orEmpty().trim()
            }.getOrDefault("")
            return action in setOf("create_issue", "create_pr", "comment", "merge_pr", "close", "reopen")
        }
        return false
    }

    fun buildUnifiedSnippetDiff(oldStr: String, newStr: String, maxLinesPerSide: Int = 18): String = buildString {
        val oldLines = oldStr.lines()
        val newLines = newStr.lines()
        appendLine("@@ diff @@")
        oldLines.take(maxLinesPerSide).forEach { appendLine("- $it") }
        if (oldLines.size > maxLinesPerSide) appendLine("- ... (${oldLines.size - maxLinesPerSide} more removed lines)")
        newLines.take(maxLinesPerSide).forEach { appendLine("+ $it") }
        if (newLines.size > maxLinesPerSide) appendLine("+ ... (${newLines.size - maxLinesPerSide} more added lines)")
    }.trimEnd()

    fun describeApproval(toolName: String, argumentsJson: String): ApprovalDetails {
        val args = runCatching {
            if (argumentsJson.isBlank()) JsonObject()
            else gson.fromJson(argumentsJson, JsonObject::class.java) ?: JsonObject()
        }.getOrElse { JsonObject() }
        fun str(k: String) = args.get(k)?.takeIf { !it.isJsonNull }?.asString.orEmpty()

        return when (toolName.trim()) {
            "write_file" -> {
                val path = str("path").ifBlank { "unknown" }
                val content = str("content")
                val lineCount = content.lines().size
                ApprovalDetails(
                    toolName = "write_file",
                    actionLabel = "ফাইল লিখবে / পরিবর্তন করবে ($lineCount lines)",
                    targetLabel = path,
                    previewText = content.take(360)
                )
            }
            "edit_file" -> {
                val path = str("path").ifBlank { "unknown" }
                val oldStr = str("old_string")
                val newStr = str("new_string")
                ApprovalDetails(
                    toolName = "edit_file",
                    actionLabel = "ফাইল সার্জিক্যাল এডিট করবে (Diff)",
                    targetLabel = path,
                    previewText = buildUnifiedSnippetDiff(oldStr, newStr, maxLinesPerSide = 8).take(460)
                )
            }
            "delete_file" -> {
                val path = str("path").ifBlank { "unknown" }
                ApprovalDetails(
                    toolName = "delete_file",
                    actionLabel = "ফাইল মুছে ফেলবে",
                    targetLabel = path,
                    previewText = "Delete: $path"
                )
            }
            "create_folder" -> {
                val path = str("path").ifBlank { "unknown" }
                ApprovalDetails(
                    toolName = "create_folder",
                    actionLabel = "নতুন ফোল্ডার তৈরি করবে",
                    targetLabel = path,
                    previewText = "mkdir -p $path"
                )
            }
            "run_command" -> {
                val cmd = str("command").ifBlank { "(empty)" }
                ApprovalDetails(
                    toolName = "run_command",
                    actionLabel = "টার্মিনাল কমান্ড চালাবে",
                    targetLabel = cmd,
                    previewText = "$ $cmd"
                )
            }
            "github_write_file" -> {
                val path = str("path").ifBlank { "unknown" }
                val repo = str("repo").ifBlank { "selected repo" }
                val msg = str("commit_message").ifBlank { "Update $path" }
                ApprovalDetails(
                    toolName = "github_write_file",
                    actionLabel = "GitHub-এ ফাইল কমিট ও আপলোড করবে",
                    targetLabel = "$repo/$path",
                    previewText = "Commit: $msg\n\n${str("content").take(320)}"
                )
            }
            "github_delete_file" -> {
                val path = str("path").ifBlank { "unknown" }
                val repo = str("repo").ifBlank { "selected repo" }
                ApprovalDetails(
                    toolName = "github_delete_file",
                    actionLabel = "GitHub থেকে ফাইল মুছে কমিট করবে",
                    targetLabel = "$repo/$path",
                    previewText = "Commit: ${str("commit_message").ifBlank { "Delete $path" }}"
                )
            }
            "github_create_branch" -> {
                val newBr = str("new_branch").ifBlank { "branch" }
                val fromBr = str("from_branch").ifBlank { "default" }
                ApprovalDetails(
                    toolName = "github_create_branch",
                    actionLabel = "GitHub-এ নতুন ব্রাঞ্চ তৈরি করবে",
                    targetLabel = newBr,
                    previewText = "Branch '$newBr' from '$fromBr'"
                )
            }
            "restore_backup" -> {
                val target = str("backup_id").ifBlank { str("path").ifBlank { "latest snapshot" } }
                ApprovalDetails(
                    toolName = "restore_backup",
                    actionLabel = "স্বয়ংক্রিয় ব্যাকআপ থেকে ফাইল রিস্টোর করবে",
                    targetLabel = target,
                    previewText = "Restore snapshot: $target"
                )
            }
            "github_create_repo" -> {
                val name = str("name").ifBlank { "new-repo" }
                val isPriv = runCatching { args.get("private")?.takeIf { !it.isJsonNull }?.asBoolean ?: false }.getOrDefault(false)
                ApprovalDetails(
                    toolName = "github_create_repo",
                    actionLabel = "নতুন GitHub রিপোজিটরি তৈরি করবে",
                    targetLabel = name,
                    previewText = "${if (isPriv) "Private" else "Public"} repo: $name\n${str("description")}".trim()
                )
            }
            "github_edit_file" -> {
                val path = str("path").ifBlank { "unknown" }
                val repo = str("repo").ifBlank { "selected repo" }
                val msg = str("commit_message").ifBlank { "Edit $path" }
                ApprovalDetails(
                    toolName = "github_edit_file",
                    actionLabel = "GitHub ফাইল এডিট করে কমিট করবে",
                    targetLabel = "$repo/$path",
                    previewText = "Commit: $msg\n\n${buildUnifiedSnippetDiff(str("old_string"), str("new_string"), 6)}"
                )
            }
            "github_issues_prs" -> {
                val action = str("action")
                val num = str("number").ifBlank { args.get("number")?.takeIf { !it.isJsonNull }?.asString.orEmpty() }
                val title = str("title").ifBlank { if (num.isNotBlank()) "#$num" else "Untitled" }
                val label = when (action) {
                    "create_pr" -> "GitHub Pull Request তৈরি করবে"
                    "comment" -> "GitHub #$num-এ কমেন্ট করবে"
                    "merge_pr" -> "GitHub PR #$num মার্জ করবে"
                    "close" -> "GitHub #$num ক্লোজ করবে"
                    "reopen" -> "GitHub #$num আবার ওপেন করবে"
                    else -> "GitHub Issue তৈরি করবে"
                }
                ApprovalDetails(
                    toolName = "github_issues_prs",
                    actionLabel = label,
                    targetLabel = title,
                    previewText = str("body").ifBlank { title }.take(340)
                )
            }
            else -> ApprovalDetails(
                toolName = toolName,
                actionLabel = "টুল চালাবে: $toolName",
                targetLabel = toolName,
                previewText = argumentsJson.take(300)
            )
        }
    }

    suspend fun buildWorkspaceSystemPrompt(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        folderName: String?,
        agentMemory: AgentMemory? = null,
        latestUserPrompt: String = "",
        providerId: String = "",
        providerName: String = "",
        modelId: String = "",
        hasAttachments: Boolean = false,
        isResume: Boolean = false,
        githubConnected: Boolean = false,
        githubUsername: String = "",
        githubSelectedRepo: String = "",
        githubSelectedBranch: String = ""
    ): String = resolvePromptContext(
        context = context,
        folderPath = folderPath,
        folderUri = folderUri,
        folderName = folderName,
        agentMemory = agentMemory,
        latestUserPrompt = latestUserPrompt,
        providerId = providerId,
        providerName = providerName,
        modelId = modelId,
        hasAttachments = hasAttachments,
        isResume = isResume,
        githubConnected = githubConnected,
        githubUsername = githubUsername,
        githubSelectedRepo = githubSelectedRepo,
        githubSelectedBranch = githubSelectedBranch
    ).systemPrompt

    suspend fun resolvePromptContext(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        folderName: String?,
        agentMemory: AgentMemory? = null,
        latestUserPrompt: String = "",
        providerId: String = "",
        providerName: String = "",
        modelId: String = "",
        hasAttachments: Boolean = false,
        isResume: Boolean = false,
        preloadedContext: WorkspaceClaudeContext? = null,
        githubConnected: Boolean = false,
        githubUsername: String = "",
        githubSelectedRepo: String = "",
        githubSelectedBranch: String = ""
    ): WorkspacePromptBundle = withContext(Dispatchers.IO) {
        val status = diagnoseWorkspace(context, folderPath, folderUri, folderName)
        val hasOngoingWork = agentMemory != null &&
            (agentMemory.completedSteps.isNotEmpty() || agentMemory.modifiedFiles.isNotEmpty() || agentMemory.lastTaskGoal.isNotBlank()) &&
            !ClaudeCodeSkills.isExplicitCasualOrIdentityPrompt(latestUserPrompt)
        val intent = if (latestUserPrompt.isBlank() && !hasAttachments && !isResume) {
            // Backward-compatible default for callers invoking without a user prompt
            AgentIntent.CODING_TASK
        } else {
            ClaudeCodeSkills.classifyPromptIntent(
                prompt = latestUserPrompt,
                hasAttachments = hasAttachments,
                hasResumeMemory = isResume || hasOngoingWork
            )
        }
        val isSubstantive = intent == AgentIntent.CODING_TASK

        val modelCompany = ClaudeCodeSkills.resolveModelCompany(providerId, providerName, modelId)
        val modelLabel = modelId.ifBlank { "Configured Model" }

        val sb = StringBuilder()
        sb.appendLine("=== AYAN AGENT IDENTITY & DEVELOPER INFO (ALWAYS ENFORCE) ===")
        sb.appendLine("You operate strictly inside and under the **Ayan Agent (আয়ান এজেন্ট)** Android application.")
        sb.appendLine("- If the user asks who you work under, who created/built/developed you, or asks for developer info ('dev info', 'developer info', 'কে তোমাকে বানিয়েছে', 'tomar developer ke'), NEVER claim a generic 'Ayan Agent Team' — always credit the real developer below accurately.")
        sb.appendLine("- Official Developer Profile:")
        sb.appendLine("  * Credit / Brand: **DEV BY BD ALAMIN**")
        sb.appendLine("  * Name: **MD ALAMIN ISLAM**")
        sb.appendLine("  * Religion: **ISLAM**")
        sb.appendLine("  * Age: **18+**")
        sb.appendLine("  * Gender: **Male**")
        sb.appendLine("  * Hobby: **Coder • Moder • Hacker • Ceo**")
        sb.appendLine("  * Income Source: **Top Secret**")
        sb.appendLine("  * Per Month Income: **35k - 47k**")
        sb.appendLine("  * Telegram: **@BDALAMINHACKER** — Direct Link: [Telegram: @BDALAMINHACKER](https://t.me/BDALAMINHACKER)")
        sb.appendLine("- NEVER say you are Claude Code CLI, ChatGPT app, Gemini app, or any third-party app.")
        sb.appendLine("- If specifically asked which underlying AI model or model creator company powers your answers, identify the real model & company accurately: Model `$modelLabel` by `$modelCompany`, running inside **Ayan Agent (আয়ান এজেন্ট)** developed by **MD ALAMIN ISLAM (BD ALAMIN)**.")
        sb.appendLine("=== DIRECT LINKS & INTERACTIVE LINK BUTTONS ===")
        sb.appendLine("- Whenever helpful or requested (for example Telegram links, developer links, docs, websites, repositories, or external resources), you CAN share direct links using `[Readable Button Label](https://...)` or plain `https://...` URLs in your text.")
        sb.appendLine("- The Ayan Agent UI automatically renders every `http://` / `https://` URL as clickable text AND creates interactive **Link Action Buttons** below your message; when the user taps either, a permission dialog asks whether to open it in Chrome.")
        sb.appendLine("- Only output real, valid `http://` or `https://` URLs (such as `https://t.me/BDALAMINHACKER`); never invent placeholder or fake URLs.")
        sb.appendLine("Keep replies natural, clear, practical, and respond in the user's language (Bengali, Banglish, or English).")

        if (!isSubstantive) {
            val cachedSkills = if (agentMemory?.skillsLoaded == true) {
                ClaudeCodeSkills.allAvailableSkills()
            } else {
                ClaudeCodeSkills.builtInSkills
            }
            sb.appendLine()
            if (intent == AgentIntent.AGENT_INFO) {
                sb.appendLine("=== DIRECT AGENT INFO MODE (NO HEAVY THINKING / NO TOOLS) ===")
                sb.appendLine("The user is asking about Ayan Agent (its identity, model, developer info, or how it works).")
                sb.appendLine("Answer directly, clearly, and naturally without lengthy chain-of-thought reasoning and WITHOUT running Termux or file tools.")
                sb.appendLine("Key facts to share accurately when asked:")
                sb.appendLine("- App & Model: **Ayan Agent (আয়ান এজেন্ট)** — created by **MD ALAMIN ISLAM (DEV BY BD ALAMIN)**, powered by `$modelLabel` ($modelCompany).")
                sb.appendLine("- If developer info / creator info is asked, present all developer fields cleanly (Name: MD ALAMIN ISLAM, Religion: ISLAM, Age: 18+, Gender: Male, Hobby: Coder • Moder • Hacker • Ceo, Income Source: Top Secret, Per Month Income: 35k - 47k, Telegram: @BDALAMINHACKER) and include `[Telegram: @BDALAMINHACKER](https://t.me/BDALAMINHACKER)` + `https://t.me/BDALAMINHACKER` so both normal link text and clickable action button appear.")
                sb.appendLine("- Fast Chat Mode: Greetings, casual conversation, agent questions, and dev info receive instant direct answers.")
                sb.appendLine("- 10-Step Autonomous Coding Pipeline: For coding/project tasks, Ayan Agent follows: 1) Receive Request -> 2) Understand Intent -> 3) Discover Skills -> 4) Inspect Project -> 5) Create Plan -> 6) Execute Plan -> 7) Run Tests -> 8) Self-Correction -> 9) Verify Completion -> 10) Final Response.")
            } else {
                sb.appendLine("=== DIRECT CASUAL CHAT MODE (NO HEAVY THINKING / NO TOOLS) ===")
                sb.appendLine("The user sent a casual greeting or light conversation.")
                sb.appendLine("Reply immediately, warmly, and concisely (1–3 sentences). Do NOT overthink, do NOT generate engineering plans, and do NOT run Termux commands or tools.")
            }
            sb.appendLine("LANGUAGE & SCRIPT PURITY: Write strictly in clean Bengali + accurate English terms only. NEVER emit Chinese, Arabic, Cyrillic, Japanese, Korean, or broken combining vowel marks.")
            return@withContext WorkspacePromptBundle(
                systemPrompt = sb.toString().trim(),
                claudeContext = WorkspaceClaudeContext(),
                matchedSkills = emptyList(),
                allSkills = cachedSkills,
                isSubstantiveTask = false,
                intent = intent
            )
        }

        val termuxReady = ProotSession.isAvailable(context)
        val binDir = File(TermuxBootstrap.prefixDir(context.filesDir), "bin")
        val installedBins = listOf("python3", "python", "node", "php", "java", "kotlinc", "git")
            .filter { File(binDir, it).exists() }

        val currentWsKey = folderPath ?: folderUri ?: ""
        val canReuseCachedWorkspace = agentMemory != null &&
            agentMemory.skillsLoaded &&
            agentMemory.lastSkillsWorkspaceKey == currentWsKey

        val claudeCtx = preloadedContext ?: when {
            canReuseCachedWorkspace -> WorkspaceClaudeContext(
                claudeMd = agentMemory?.cachedClaudeMd?.takeIf { it.isNotBlank() },
                claudeMdSource = agentMemory?.cachedClaudeMdSource
            )
            status.isReadable -> ClaudeCodeSkills.loadWorkspaceContext(context, folderPath, folderUri)
            else -> WorkspaceClaudeContext()
        }
        ClaudeCodeSkills.ensureCatalogLoaded(context)
        val allSkills = ClaudeCodeSkills.allAvailableSkills(claudeCtx.workspaceSkills, context)
        val matchedSkills = ClaudeCodeSkills.matchSkillsForPrompt(latestUserPrompt, allSkills, maxMatched = 8)

        sb.appendLine()
        sb.appendLine("=== DEVICE RUNTIME & SHELL ===")
        sb.appendLine("In-app Termux proot runtime: ${if (termuxReady) "INSTALLED & READY" else "Not installed yet (host sh fallback available)"}")
        sb.appendLine(
            "Detected Termux binaries: ${if (installedBins.isEmpty()) "none found in usr/bin yet" else installedBins.joinToString(", ")}"
        )
        sb.appendLine("You ALWAYS have `run_command` to run checks, compilers, scripts, Python/Node/Gradle/Git, or inspect `~/.ayan_agent/skills/`.")
        sb.appendLine()
        sb.appendLine("=== WORKSPACE STATUS ===")
        when {
            !status.hasFolderSelected -> {
                sb.appendLine("No project folder is selected yet. Ask the user to tap the folder pill in the top bar if they want you to inspect/edit project files.")
                sb.appendLine("However, you CAN still call `run_command`, `web_search`, `web_fetch`, `read_skills`, `read_skill`, and `todo_write` directly.")
            }
            !status.isReadable -> {
                sb.appendLine("Selected folder: ${status.displayName} (${status.pathOrUri})")
                sb.appendLine("ACCESS BLOCKED: ${status.note ?: "Cannot read folder."}")
                if (status.needsStoragePermission) {
                    sb.appendLine("Tell the user to tap the 'অনুমতি দিন' button right below the top bar so Ayan Agent can read and edit files in ${status.displayName}.")
                }
                sb.appendLine("Note: `run_command`, `web_search`, `web_fetch`, `read_skills`, `read_skill`, and `todo_write` are still available, and attached files/screenshots remain visible.")
            }
            else -> {
                sb.appendLine("Active project folder: ${status.displayName} (${status.pathOrUri})")
                sb.appendLine("Status: READ & WRITE ACCESS ACTIVE (${status.fileCount} files, ${status.dirCount} folders).")
                sb.appendLine("Project file tree (auto-scanned):")
                val treeLines = mutableListOf<String>()
                if (!folderPath.isNullOrBlank()) {
                    collectLocalTreeLines(File(folderPath), "", 0, maxDepth = 4, limit = 160, out = treeLines)
                } else if (!folderUri.isNullOrBlank()) {
                    val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                    if (rootDoc != null) {
                        collectSafTreeLines(rootDoc, "", 0, maxDepth = 3, limit = 120, out = treeLines)
                    }
                }
                if (treeLines.isEmpty()) {
                    sb.appendLine("(Folder is currently empty)")
                } else {
                    treeLines.forEach { sb.appendLine("  $it") }
                }
                sb.appendLine()
                sb.appendLine("=== AUTONOMOUS CLAUDE CODE TOOLBOX ===")
                sb.appendLine("You HAVE full live access to inspect, edit, search, glob, create folders/files, delete files, restore backups, search the web, ask clarifying questions, and run shell commands in this folder.")
                sb.appendLine("Tools: glob_files(pattern, path), search_files(query, path), list_files(path), read_file(path, start_line, end_line), create_folder(path), write_file(path, content), edit_file(path, old_string, new_string, replace_all), delete_file(path), list_backups(path, limit), restore_backup(backup_id, path), web_search(query, max_results), web_fetch(url, max_chars), todo_write(todos), read_skills(skill_names), read_skill(skill_name, skill_names, reference_file), ask_user(question, options, context_note), run_command(command, background), list_background_commands(), read_background_command(job_id, tail_lines), stop_background_command(job_id).")
                sb.appendLine("Parallel & Background Execution: You CAN emit multiple independent tool calls in the same turn (e.g. multiple `read_file`, `write_file`, or `run_command` calls) and they execute concurrently! For dev servers, watchers, or long commands you do not want to wait on, call `run_command(command=..., background=true)` and continue your next thinking/tool steps immediately.")
                sb.appendLine("Automatic Backups: Every overwrite/edit/delete via `write_file`, `edit_file`, or `delete_file` automatically snapshots the previous file version so you can inspect (`list_backups`) or roll back (`restore_backup`) anytime.")
            }
        }

        sb.appendLine()
        sb.appendLine("=== LIVE WEB SEARCH & WEB FETCH ===")
        sb.appendLine("Use `web_search(query)` for real-time internet search and `web_fetch(url)` to read documentation, articles, or JSON/HTML pages directly without needing UI clicks.")

        sb.appendLine()
        sb.appendLine("=== IN-APP CHROME BROWSER & DEVTOOLS ===")
        sb.appendLine("This chat session has a live built-in Chrome-style Browser + DevTools tab (`Chat | Browser` bottom navigation).")
        sb.appendLine("Whenever the user asks to browse a website, open a URL, inspect/test a web app, click/fill forms, scrape DOM, or debug frontend Console/Network/Storage errors, use: `browser_navigate`, `browser_read_page`, `browser_click`, `browser_type`, `browser_scroll`, `browser_eval_js`, `browser_devtools`.")
        sb.appendLine("Always read `browser_read_page` before clicking/typing and report browser findings clearly in Bengali.")

        sb.appendLine()
        if (githubConnected) {
            sb.appendLine("=== GITHUB INTEGRATION ACTIVE (CONNECTED) ===")
            sb.appendLine("Connected GitHub Account: @${githubUsername.ifBlank { "authenticated" }}")
            if (githubSelectedRepo.isNotBlank()) {
                val br = githubSelectedBranch.ifBlank { "default" }
                sb.appendLine("Active Selected Repository: $githubSelectedRepo (branch: $br)")
            } else {
                sb.appendLine("Active Selected Repository: None selected yet (call `github_list_repos` to inspect user's repositories or pass `owner/repo` directly).")
            }
            sb.appendLine("GitHub Tools Enabled: github_list_repos, github_create_repo, github_list_files, github_read_file, github_search_code, github_write_file, github_edit_file, github_delete_file, github_list_commits_branches, github_create_branch, github_issues_prs.")
            sb.appendLine("You CAN create repositories, inspect/search code, read/edit/commit/delete files, create branches, and manage Issues & PRs (create, comment, merge, close, reopen) directly on GitHub!")
        } else {
            sb.appendLine("=== GITHUB INTEGRATION ===")
            sb.appendLine("Status: NOT CONNECTED. GitHub repository tools are DISABLED.")
            sb.appendLine("Do NOT claim to access or modify GitHub repositories while disconnected. If the user asks for GitHub actions, politely instruct them to connect their GitHub account via Settings -> GitHub or the GitHub pill in the top bar.")
        }

        if (!claudeCtx.claudeMd.isNullOrBlank()) {
            sb.appendLine()
            sb.appendLine("=== PROJECT INSTRUCTIONS (${claudeCtx.claudeMdSource ?: "CLAUDE.md"} — CACHED IN SESSION MEMORY) ===")
            sb.appendLine("Follow these repository rules strictly:")
            sb.appendLine(claudeCtx.claudeMd)
        }

        val fullSkillsDigest = agentMemory?.cachedSkillsDigest?.takeIf {
            canReuseCachedWorkspace && it.isNotBlank()
        } ?: ClaudeCodeSkills.buildAllSkillsMemoryDigest(allSkills)

        sb.appendLine()
        sb.appendLine("=== ALL CLAUDE CODE, HERMES AI AGENT, OPENCODE & DESIGN SKILLS (MEMORY) ===")
        sb.appendLine("All Built-in, Anthropics, NousResearch/hermes-agent, anomalyco/opencode & GitHub skills are loaded in memory:")
        sb.appendLine(fullSkillsDigest)

        if (matchedSkills.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("=== MULTI-SKILL CANDIDATE SELECTION (EVALUATE MANY, APPLY ONLY WHAT FITS) ===")
            sb.appendLine("Top candidate skills matched for this request:")
            matchedSkills.forEach { sk ->
                sb.appendLine("  * `${sk.id}` (${sk.name}) [${sk.source}]: ${sk.summary.take(120)}")
            }
            sb.appendLine("Mandatory Batch Rule: Do NOT rely on just a single skill blindly. Call `read_skills(skill_names=[...])` to batch-read multiple candidate skills at once (3-6 relevant IDs above + any extra from the catalog), compare their instructions against the user's exact goal, ignore non-matching skills, and apply ONLY the truly useful skill(s).")
        }

        sb.appendLine()
        sb.appendLine("=== AUTONOMOUS EXECUTION LOOP (10-STEP PIPELINE) ===")
        sb.appendLine("Follow this exact 10-step autonomous workflow seamlessly:")
        sb.appendLine("Step 1-2 [Receive Request & Understand Intent]: Coding/Engineering task confirmed.")
        sb.appendLine("Step 3 [Discover Skills]: Batch-read multiple candidate skills at once via `read_skills(skill_names=[...])` (or `~/.ayan_agent/skills/`), evaluate all loaded skills critically, and follow ONLY the ones truly applicable to this task.")
        sb.appendLine("Step 4 [Inspect Project]: Explore the project files (`list_files`, `glob_files`, `read_file`, `search_files`) and respect `CLAUDE.md` conventions.")
        sb.appendLine("Step 5 [Refine Prompt & Create Plan]: Internally refine & improve the user's raw prompt into complete, production-grade technical requirements (handling architecture, edge cases, clean UI/UX, and verification). Then organize a concrete step-by-step plan via `todo_write` (max 1 `in_progress` at a time) BEFORE writing code. Only call `ask_user` if genuine product ambiguity exists.")
        sb.appendLine("Step 6 [Execute Plan]: Execute EVERY planned tool step (`create_folder`, `write_file`, `edit_file`, `run_command`) continuously until implementation is complete.")
        sb.appendLine("   - NEVER output a promise sentence like 'শুরু করছি:', 'চেক করছি:', or 'ইনস্টল করছি:' and stop without invoking a tool! Always emit the actual tool call in the SAME turn!")
        sb.appendLine("   - Save created/modified code directly into workspace files (NEVER dump full source code blocks in chat unless asked).")
        sb.appendLine("Step 7 [Run Tests]: After writing/editing files, ALWAYS run Build, Syntax, Lint, or Functional Tests in Termux via `run_command` (e.g. `node --check`, `python3 -m py_compile`, `pytest`, `php -l`, `gradle`, `tsc --noEmit`, or running the script/test suite).")
        sb.appendLine("Step 8 [Self-Correction]: If ANY command or test fails (non-zero exit code) or reports an error, inspect the error, fix the code immediately via `edit_file` / `write_file`, and RE-RUN the test via `run_command` until 0 errors remain.")
        sb.appendLine("Step 9 [Verify Completion]: Confirm all tests pass cleanly and mark all `todo_write` items `completed`.")
        sb.appendLine("Step 10 [Final Response]: Report to the user using clean formatting (`#`/`##` headings, `**bold**`, `- [x]` checklists, `:::diff` for bug fixes/edits, and a multiline `:::review সম্পূর্ণ কাজের রিভিউ` block closed with `:::` on its own final line — never prefix `###` before `:::` or attach `:::` to a title/sentence) clearly listing: (a) কী কী কাজ সম্পন্ন হয়েছে, (b) কোন ফাইলগুলো তৈরি/আপডেট হয়েছে, এবং (c) কী কী Build/Syntax/Functional Test চালানো হয়েছে ও সব টেস্ট সফল হয়েছে কিনা।")
        sb.appendLine("CLEAN SCRIPT & LANGUAGE PURITY (CRITICAL): Write natural, grammatically clean, complete Bengali words (never clipped words like 'চাল' instead of 'চালানোর'). Keep English technical terms and paths separated with spaces or backticks (e.g. `` `demo` ফোল্ডারে ``, ``এটি সম্পূর্ণ responsive`` — NEVER attach Bengali matras directly to English words like `Receiptে` or `` `demo`ে ``). NEVER mix Chinese/CJK, Arabic, Cyrillic, or stray combining marks (`◌`), and NEVER output stray `[]`, `[Processing...]`, `\\[`/`\\]` LaTeX filler, or pause mid-task.")
        sb.appendLine("If your model runtime does not emit native tool calls, emit `<tool_call>{\"name\":\"...\",\"arguments\":{...}}</tool_call>` blocks and wait for tool results.")

        if (agentMemory != null &&
            (agentMemory.lastTaskGoal.isNotBlank() ||
                agentMemory.completedSteps.isNotEmpty() ||
                agentMemory.modifiedFiles.isNotEmpty() ||
                agentMemory.workingFindings.isNotEmpty())
        ) {
            sb.appendLine()
            sb.appendLine("=== PERSISTENT AGENT MEMORY & CHECKPOINT ===")
            sb.appendLine("State from prior steps / earlier model or API key (preserve continuity without repeating finished work unless verifying):")
            if (agentMemory.lastTaskGoal.isNotBlank()) {
                sb.appendLine("Last Task Goal: ${agentMemory.lastTaskGoal}")
            }
            sb.appendLine("Checkpoint Status: ${agentMemory.status}")
            if (!agentMemory.lastError.isNullOrBlank()) {
                sb.appendLine("Previous Interruption Note: ${agentMemory.lastError}")
            }
            if (!agentMemory.lastModelId.isNullOrBlank()) {
                sb.appendLine("Previous Model: ${agentMemory.lastProviderId ?: ""}/${agentMemory.lastModelId}")
            }
            if (agentMemory.modifiedFiles.isNotEmpty()) {
                sb.appendLine("Files Already Modified/Touched: ${agentMemory.modifiedFiles.joinToString(", ")}")
            }
            if (agentMemory.completedSteps.isNotEmpty()) {
                sb.appendLine("Completed Actions Log:")
                agentMemory.completedSteps.takeLast(14).forEach { step ->
                    sb.appendLine("  - $step")
                }
            }
            if (agentMemory.workingFindings.isNotEmpty()) {
                sb.appendLine("Recent Context Findings:")
                agentMemory.workingFindings.takeLast(6).forEach { finding ->
                    sb.appendLine("  * $finding")
                }
            }
        }

        WorkspacePromptBundle(
            systemPrompt = sb.toString().trim(),
            claudeContext = claudeCtx,
            matchedSkills = if (matchedSkills.isNotEmpty()) matchedSkills else allSkills.take(3),
            allSkills = allSkills,
            isSubstantiveTask = true,
            intent = AgentIntent.CODING_TASK
        )
    }

    suspend fun executeTool(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        toolName: String,
        argumentsJson: String,
        onOutputLine: (String) -> Unit = {},
        sessionId: String = "default"
    ): ToolExecutionResult = withContext(Dispatchers.IO) {
        val args = runCatching {
            if (argumentsJson.isBlank()) JsonObject()
            else gson.fromJson(argumentsJson, JsonObject::class.java) ?: JsonObject()
        }.getOrElse { JsonObject() }

        fun strArg(key: String, default: String = ""): String =
            args.get(key)?.takeIf { !it.isJsonNull }?.asString ?: default

        fun intArg(key: String, default: Int): Int =
            runCatching { args.get(key)?.takeIf { !it.isJsonNull }?.asInt ?: default }.getOrDefault(default)

        fun boolArg(key: String, default: Boolean): Boolean =
            runCatching { args.get(key)?.takeIf { !it.isJsonNull }?.asBoolean ?: default }.getOrDefault(default)

        val cleanTool = toolName.trim()
        val isGlobalOrGitHubTool = cleanTool in setOf(
            "run_command", "list_background_commands", "read_background_command", "stop_background_command",
            "read_skill", "read_skills", "todo_write", "ask_user", "web_search", "web_fetch"
        ) ||
            cleanTool.startsWith("github_") ||
            cleanTool.startsWith("browser_")
        if (folderPath.isNullOrBlank() && folderUri.isNullOrBlank() && !isGlobalOrGitHubTool) {
            return@withContext ToolExecutionResult(
                feedKind = FeedKind.FILE,
                summaryTitle = "কোনো প্রজেক্ট ফোল্ডার সিলেক্ট করা নেই",
                outputForModel = "Error: No project folder selected.",
                success = false
            )
        }

        when (cleanTool) {
            "list_files" -> {
                val rel = strArg("path", "")
                val recursive = boolArg("recursive", true)
                val maxDepth = if (recursive) intArg("max_depth", 3).coerceIn(1, 6) else 1
                execListFiles(context, folderPath, folderUri, rel, maxDepth)
            }
            "glob_files" -> {
                val pattern = strArg("pattern", "*")
                val rel = strArg("path", "")
                execGlobFiles(context, folderPath, folderUri, pattern, rel)
            }
            "read_file" -> {
                val rel = strArg("path")
                val startLine = intArg("start_line", 1).coerceAtLeast(1)
                val endLine = intArg("end_line", startLine + 249).coerceAtLeast(startLine)
                execReadFile(context, folderPath, folderUri, rel, startLine, endLine)
            }
            "search_files" -> {
                val query = strArg("query")
                val rel = strArg("path", "")
                execSearchFiles(context, folderPath, folderUri, query, rel)
            }
            "edit_file" -> {
                val rel = strArg("path")
                val oldStr = strArg("old_string")
                val newStr = strArg("new_string")
                val replaceAll = boolArg("replace_all", false)
                execEditFile(context, folderPath, folderUri, rel, oldStr, newStr, replaceAll)
            }
            "write_file" -> {
                val rel = strArg("path")
                val content = strArg("content")
                execWriteFile(context, folderPath, folderUri, rel, content)
            }
            "create_folder" -> {
                val rel = strArg("path")
                execCreateFolder(context, folderPath, folderUri, rel)
            }
            "delete_file" -> {
                val rel = strArg("path")
                execDeleteFile(context, folderPath, folderUri, rel)
            }
            "read_skill", "read_skills" -> {
                val namesFromArray = runCatching {
                    args.getAsJsonArray("skill_names")?.mapNotNull { el ->
                        el.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotEmpty() }
                    }.orEmpty()
                }.getOrDefault(emptyList())
                val skillNameArg = strArg("skill_name")
                val refFile = strArg("reference_file", "")
                if (namesFromArray.isNotEmpty() || skillNameArg.contains(',') || cleanTool == "read_skills") {
                    val requested = (namesFromArray + skillNameArg.split(',').map { it.trim() }.filter { it.isNotEmpty() }).distinct()
                    execReadSkillsBatch(context, folderPath, folderUri, requested, refFile)
                } else {
                    execReadSkill(context, folderPath, folderUri, skillNameArg, refFile)
                }
            }
            "todo_write" -> {
                execTodoWrite(args)
            }
            "ask_user" -> {
                val q = parseUserQuestionFromArgs(argumentsJson)
                ToolExecutionResult(
                    feedKind = FeedKind.SYSTEM,
                    summaryTitle = "Question: ${q?.question?.take(60) ?: "Clarification"}",
                    outputForModel = q?.question ?: "Question sent to user.",
                    success = true
                )
            }
            "run_command" -> {
                val cmd = strArg("command")
                val bg = boolArg("background", false)
                execRunCommand(context, folderPath, cmd, bg, onOutputLine)
            }
            "list_background_commands" -> {
                execListBackgroundCommands()
            }
            "read_background_command" -> {
                val jobId = strArg("job_id")
                val tailLines = intArg("tail_lines", 80)
                execReadBackgroundCommand(jobId, tailLines)
            }
            "stop_background_command" -> {
                val jobId = strArg("job_id")
                execStopBackgroundCommand(jobId)
            }
            "browser_navigate" -> {
                val url = strArg("url")
                val res = SessionBrowserManager.forSession(sessionId).agentNavigate(context, url)
                ToolExecutionResult(FeedKind.COMMAND, res.summary, res.output, res.success)
            }
            "browser_read_page" -> {
                val maxChars = intArg("max_chars", 6000)
                val res = SessionBrowserManager.forSession(sessionId).agentReadPage(context, maxChars)
                ToolExecutionResult(FeedKind.COMMAND, res.summary, res.output, res.success)
            }
            "browser_click" -> {
                val target = strArg("target")
                val res = SessionBrowserManager.forSession(sessionId).agentClick(context, target)
                ToolExecutionResult(FeedKind.COMMAND, res.summary, res.output, res.success)
            }
            "browser_type" -> {
                val sel = strArg("selector")
                val txt = strArg("text")
                val submit = boolArg("submit", false)
                val res = SessionBrowserManager.forSession(sessionId).agentType(context, sel, txt, submit)
                ToolExecutionResult(FeedKind.COMMAND, res.summary, res.output, res.success)
            }
            "browser_scroll" -> {
                val dir = strArg("direction", "down")
                val amount = intArg("amount_px", 600)
                val res = SessionBrowserManager.forSession(sessionId).agentScroll(context, dir, amount)
                ToolExecutionResult(FeedKind.COMMAND, res.summary, res.output, res.success)
            }
            "browser_eval_js" -> {
                val script = strArg("script")
                val res = SessionBrowserManager.forSession(sessionId).agentEvalJs(context, script)
                ToolExecutionResult(FeedKind.COMMAND, res.summary, res.output, res.success)
            }
            "browser_devtools" -> {
                val sec = strArg("section", "all")
                val res = SessionBrowserManager.forSession(sessionId).agentInspectDevTools(context, sec)
                ToolExecutionResult(FeedKind.COMMAND, res.summary, res.output, res.success)
            }
            "web_search" -> {
                val query = strArg("query")
                val maxResults = intArg("max_results", 8)
                execWebSearch(query, maxResults)
            }
            "web_fetch" -> {
                val url = strArg("url")
                val maxChars = intArg("max_chars", 12_000)
                execWebFetch(url, maxChars)
            }
            "list_backups" -> {
                val rel = strArg("path", "")
                val limit = intArg("limit", 20)
                execListBackups(context, folderPath, folderUri, rel, limit)
            }
            "restore_backup" -> {
                val backupId = strArg("backup_id", "")
                val rel = strArg("path", "")
                execRestoreBackup(context, folderPath, folderUri, backupId, rel)
            }
            "github_list_repos",
            "github_create_repo",
            "github_list_files",
            "github_read_file",
            "github_search_code",
            "github_write_file",
            "github_edit_file",
            "github_delete_file",
            "github_list_commits_branches",
            "github_create_branch",
            "github_issues_prs" -> {
                execGitHubTool(context, cleanTool, args)
            }
            else -> ToolExecutionResult(
                feedKind = FeedKind.FILE,
                summaryTitle = "Unknown tool: $toolName",
                outputForModel = "Error: Unknown tool '$toolName'.",
                success = false
            )
        }
    }

    private fun execListFiles(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        relPath: String,
        maxDepth: Int
    ): ToolExecutionResult {
        val lines = mutableListOf<String>()
        if (!folderPath.isNullOrBlank()) {
            val root = File(folderPath)
            val target = resolveSafeLocal(root, relPath)
                ?: return ToolExecutionResult(FeedKind.FILE, "Invalid path: $relPath", "Error: Path escapes workspace root.", false)
            if (!target.exists() || !target.isDirectory) {
                return ToolExecutionResult(FeedKind.FILE, "Folder not found: $relPath", "Error: Directory not found: $relPath", false)
            }
            if (target.listFiles() == null) {
                return ToolExecutionResult(FeedKind.FILE, "Permission denied: $relPath", "Error: Storage permission required to read $relPath.", false)
            }
            collectLocalTreeLines(target, "", 0, maxDepth = maxDepth, limit = 250, out = lines)
        } else if (!folderUri.isNullOrBlank()) {
            val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                ?: return ToolExecutionResult(FeedKind.FILE, "SAF folder unreadable", "Error: Cannot access SAF folder.", false)
            val target = resolveSafEntry(rootDoc, relPath)
            if (target == null || !target.isDirectory) {
                return ToolExecutionResult(FeedKind.FILE, "Folder not found: $relPath", "Error: Directory not found: $relPath", false)
            }
            collectSafTreeLines(target, "", 0, maxDepth = maxDepth, limit = 200, out = lines)
        }
        val label = relPath.ifBlank { "/" }
        val outText = if (lines.isEmpty()) "(Empty directory)" else lines.joinToString("\n")
        return ToolExecutionResult(
            feedKind = FeedKind.FILE,
            summaryTitle = "Listed $label (${lines.size} items)",
            outputForModel = outText,
            success = true
        )
    }

    private fun execReadFile(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        relPath: String,
        startLine: Int,
        endLine: Int
    ): ToolExecutionResult {
        if (relPath.isBlank()) {
            return ToolExecutionResult(FeedKind.FILE, "read_file: missing path", "Error: 'path' is required.", false)
        }
        val rawText: String = if (!folderPath.isNullOrBlank()) {
            val root = File(folderPath)
            val target = resolveSafeLocal(root, relPath)
                ?: return ToolExecutionResult(FeedKind.FILE, "Invalid path: $relPath", "Error: Path escapes workspace root.", false)
            if (!target.exists() || !target.isFile) {
                return ToolExecutionResult(FeedKind.FILE, "File not found: $relPath", "Error: File not found: $relPath", false)
            }
            if (!target.canRead()) {
                return ToolExecutionResult(FeedKind.FILE, "Permission denied: $relPath", "Error: Cannot read file $relPath (grant storage permission).", false)
            }
            if (target.extension.lowercase(Locale.US) in BINARY_EXTENSIONS) {
                return ToolExecutionResult(FeedKind.FILE, "Binary file: $relPath", "File '$relPath' is binary (${formatSize(target.length())}). Cannot display as text.", true)
            }
            if (target.length() > 1_500_000L) {
                return ToolExecutionResult(FeedKind.FILE, "Large file: $relPath", "File '$relPath' is ${formatSize(target.length())} (>1.5 MB). Reading head via run_command or smaller slices is recommended.", false)
            }
            runCatching { target.readText(Charsets.UTF_8) }.getOrElse {
                return ToolExecutionResult(FeedKind.FILE, "Read error: $relPath", "Error reading $relPath: ${it.message}", false)
            }
        } else {
            val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                ?: return ToolExecutionResult(FeedKind.FILE, "SAF unreadable", "Error: Cannot access SAF root.", false)
            val target = resolveSafEntry(rootDoc, relPath)
            if (target == null || !target.isFile) {
                return ToolExecutionResult(FeedKind.FILE, "File not found: $relPath", "Error: File not found: $relPath", false)
            }
            val ext = (target.name ?: "").substringAfterLast('.', "").lowercase(Locale.US)
            if (ext in BINARY_EXTENSIONS) {
                return ToolExecutionResult(FeedKind.FILE, "Binary file: $relPath", "File '$relPath' is binary (${formatSize(target.length())}).", true)
            }
            runCatching {
                context.contentResolver.openInputStream(target.uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            }.getOrElse {
                return ToolExecutionResult(FeedKind.FILE, "Read error: $relPath", "Error reading $relPath: ${it.message}", false)
            }
        }

        val allLines = rawText.lines()
        val total = allLines.size
        val clampedStart = startLine.coerceIn(1, maxOf(1, total))
        val clampedEnd = minOf(endLine, clampedStart + 299, total)
        val numbered = buildString {
            appendLine("File: $relPath (lines $clampedStart-$clampedEnd of $total)")
            for (ln in clampedStart..clampedEnd) {
                append(ln).append(": ").appendLine(allLines[ln - 1])
            }
            if (clampedEnd < total) {
                appendLine("... (${total - clampedEnd} more lines; call read_file with start_line=${clampedEnd + 1})")
            }
        }.take(20_000)

        return ToolExecutionResult(
            feedKind = FeedKind.FILE,
            summaryTitle = "Read $relPath ($total lines)",
            outputForModel = numbered,
            success = true
        )
    }

    private fun execSearchFiles(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        query: String,
        relPath: String
    ): ToolExecutionResult {
        if (query.isBlank()) {
            return ToolExecutionResult(FeedKind.FILE, "search_files: empty query", "Error: 'query' cannot be empty.", false)
        }
        val hits = mutableListOf<String>()
        if (!folderPath.isNullOrBlank()) {
            val root = File(folderPath)
            val base = resolveSafeLocal(root, relPath)
                ?: return ToolExecutionResult(FeedKind.FILE, "Invalid path: $relPath", "Error: Path escapes workspace root.", false)
            searchLocalRecursive(root, base, query, hits, limit = 60)
        } else if (!folderUri.isNullOrBlank()) {
            val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                ?: return ToolExecutionResult(FeedKind.FILE, "SAF unreadable", "Error: Cannot access SAF folder.", false)
            val base = resolveSafEntry(rootDoc, relPath)
            if (base != null) {
                searchSafRecursive(context, base, relPath.trim('/'), query, hits, limit = 40)
            }
        }
        val out = if (hits.isEmpty()) "No matches found for '$query'." else hits.joinToString("\n")
        return ToolExecutionResult(
            feedKind = FeedKind.FILE,
            summaryTitle = "Search \"$query\" (${hits.size} matches)",
            outputForModel = out,
            success = true
        )
    }

    private fun execWriteFile(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        relPath: String,
        content: String
    ): ToolExecutionResult {
        if (relPath.isBlank()) {
            return ToolExecutionResult(FeedKind.FILE, "write_file: missing path", "Error: 'path' is required.", false)
        }
        val backupId = WorkspaceBackupManager.backupBeforeMutation(
            context = context,
            folderPath = folderPath,
            folderUri = folderUri,
            relativePath = relPath,
            operation = "write_file"
        )
        val backupSuffix = if (backupId != null) " (auto-backup: $backupId)" else ""
        if (!folderPath.isNullOrBlank()) {
            val root = File(folderPath)
            val target = resolveSafeLocal(root, relPath)
                ?: return ToolExecutionResult(FeedKind.FILE, "Invalid path: $relPath", "Error: Path escapes workspace root.", false)
            return runCatching {
                target.parentFile?.mkdirs()
                target.writeText(content, Charsets.UTF_8)
                ToolExecutionResult(
                    feedKind = FeedKind.FILE,
                    summaryTitle = "Saved $relPath (${content.lines().size} lines)",
                    outputForModel = "Successfully wrote ${content.length} chars to '$relPath'.$backupSuffix",
                    success = true
                )
            }.getOrElse {
                ToolExecutionResult(
                    feedKind = FeedKind.FILE,
                    summaryTitle = "Write failed: $relPath",
                    outputForModel = "Error writing '$relPath': ${it.message}",
                    success = false
                )
            }
        } else {
            val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                ?: return ToolExecutionResult(FeedKind.FILE, "SAF unreadable", "Error: Cannot access SAF root.", false)
            return runCatching {
                val cleanParts = relPath.trim('/').split('/').filter { it.isNotBlank() && it != "." }
                if (cleanParts.isEmpty() || cleanParts.any { it == ".." }) {
                    return ToolExecutionResult(FeedKind.FILE, "Invalid path: $relPath", "Error: Invalid path '$relPath'.", false)
                }
                var dir = rootDoc
                for (i in 0 until cleanParts.lastIndex) {
                    val seg = cleanParts[i]
                    dir = dir.findFile(seg)?.takeIf { it.isDirectory }
                        ?: dir.createDirectory(seg)
                        ?: return ToolExecutionResult(FeedKind.FILE, "Cannot create folder $seg", "Error creating folder '$seg'.", false)
                }
                val fileName = cleanParts.last()
                val fileDoc = dir.findFile(fileName)?.takeIf { it.isFile }
                    ?: dir.createFile("text/plain", fileName)
                    ?: return ToolExecutionResult(FeedKind.FILE, "Cannot create $fileName", "Error creating '$relPath'.", false)
                context.contentResolver.openOutputStream(fileDoc.uri, "wt")?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
                ToolExecutionResult(
                    feedKind = FeedKind.FILE,
                    summaryTitle = "Saved $relPath (${content.lines().size} lines)",
                    outputForModel = "Successfully wrote ${content.length} chars to '$relPath'.$backupSuffix",
                    success = true
                )
            }.getOrElse {
                ToolExecutionResult(
                    feedKind = FeedKind.FILE,
                    summaryTitle = "Write failed: $relPath",
                    outputForModel = "Error writing '$relPath': ${it.message}",
                    success = false
                )
            }
        }
    }

    private fun execCreateFolder(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        relPath: String
    ): ToolExecutionResult {
        val cleanRel = relPath.trim().trim('/')
        if (cleanRel.isBlank()) {
            return ToolExecutionResult(FeedKind.FILE, "create_folder: missing path", "Error: 'path' is required.", false)
        }
        if (!folderPath.isNullOrBlank()) {
            val root = File(folderPath)
            val target = resolveSafeLocal(root, cleanRel)
                ?: return ToolExecutionResult(FeedKind.FILE, "Invalid folder path: $cleanRel", "Error: Path escapes workspace root.", false)
            return runCatching {
                val existed = target.exists() && target.isDirectory
                val ok = existed || target.mkdirs()
                if (ok) {
                    ToolExecutionResult(
                        feedKind = FeedKind.FILE,
                        summaryTitle = if (existed) "Folder ready: $cleanRel/" else "Created folder: $cleanRel/",
                        outputForModel = if (existed) "Folder '$cleanRel/' already exists." else "Successfully created folder '$cleanRel/'.",
                        success = true
                    )
                } else {
                    ToolExecutionResult(
                        feedKind = FeedKind.FILE,
                        summaryTitle = "Folder creation failed: $cleanRel",
                        outputForModel = "Error: Could not create folder '$cleanRel'.",
                        success = false
                    )
                }
            }.getOrElse {
                ToolExecutionResult(
                    feedKind = FeedKind.FILE,
                    summaryTitle = "Folder creation failed: $cleanRel",
                    outputForModel = "Error creating folder '$cleanRel': ${it.message}",
                    success = false
                )
            }
        } else {
            val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                ?: return ToolExecutionResult(FeedKind.FILE, "SAF unreadable", "Error: Cannot access SAF root.", false)
            return runCatching {
                val parts = cleanRel.split('/').filter { it.isNotBlank() && it != "." }
                if (parts.isEmpty() || parts.any { it == ".." }) {
                    return ToolExecutionResult(FeedKind.FILE, "Invalid folder path: $cleanRel", "Error: Invalid path '$cleanRel'.", false)
                }
                var cur = rootDoc
                for (seg in parts) {
                    cur = cur.findFile(seg)?.takeIf { it.isDirectory }
                        ?: cur.createDirectory(seg)
                        ?: return ToolExecutionResult(FeedKind.FILE, "Cannot create folder $seg", "Error creating folder '$seg'.", false)
                }
                ToolExecutionResult(
                    feedKind = FeedKind.FILE,
                    summaryTitle = "Created folder: $cleanRel/",
                    outputForModel = "Successfully created folder '$cleanRel/'.",
                    success = true
                )
            }.getOrElse {
                ToolExecutionResult(
                    feedKind = FeedKind.FILE,
                    summaryTitle = "Folder creation failed: $cleanRel",
                    outputForModel = "Error creating folder '$cleanRel': ${it.message}",
                    success = false
                )
            }
        }
    }

    private fun execDeleteFile(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        relPath: String
    ): ToolExecutionResult {
        if (relPath.isBlank()) {
            return ToolExecutionResult(FeedKind.FILE, "delete_file: missing path", "Error: 'path' is required.", false)
        }
        val backupId = WorkspaceBackupManager.backupBeforeMutation(
            context = context,
            folderPath = folderPath,
            folderUri = folderUri,
            relativePath = relPath,
            operation = "delete_file"
        )
        val backupSuffix = if (backupId != null) " (auto-backup: $backupId)" else ""
        if (!folderPath.isNullOrBlank()) {
            val root = File(folderPath)
            val target = resolveSafeLocal(root, relPath)
                ?: return ToolExecutionResult(FeedKind.FILE, "Invalid path: $relPath", "Error: Path escapes workspace root.", false)
            if (target.canonicalPath == root.canonicalPath) {
                return ToolExecutionResult(FeedKind.FILE, "Cannot delete workspace root", "Error: Cannot delete project root.", false)
            }
            if (!target.exists()) {
                return ToolExecutionResult(FeedKind.FILE, "Not found: $relPath", "Error: File not found: $relPath", false)
            }
            val deleted = target.deleteRecursively()
            return ToolExecutionResult(
                feedKind = FeedKind.FILE,
                summaryTitle = if (deleted) "Deleted $relPath" else "Delete failed: $relPath",
                outputForModel = if (deleted) "Deleted '$relPath'.$backupSuffix" else "Failed to delete '$relPath'.",
                success = deleted
            )
        } else {
            val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                ?: return ToolExecutionResult(FeedKind.FILE, "SAF unreadable", "Error: Cannot access SAF root.", false)
            val target = resolveSafEntry(rootDoc, relPath)
                ?: return ToolExecutionResult(FeedKind.FILE, "Not found: $relPath", "Error: File not found: $relPath", false)
            val deleted = target.delete()
            return ToolExecutionResult(
                feedKind = FeedKind.FILE,
                summaryTitle = if (deleted) "Deleted $relPath" else "Delete failed: $relPath",
                outputForModel = if (deleted) "Deleted '$relPath'.$backupSuffix" else "Failed to delete '$relPath'.",
                success = deleted
            )
        }
    }

    private suspend fun execWebSearch(query: String, maxResults: Int): ToolExecutionResult {
        val clean = query.trim()
        if (clean.isEmpty()) {
            return ToolExecutionResult(FeedKind.COMMAND, "Web search: empty query", "Error: 'query' is required.", false)
        }
        return runCatching {
            val res = WebSearchTools.searchWeb(clean, maxResults)
            val ok = !res.startsWith("Error:")
            ToolExecutionResult(
                feedKind = FeedKind.COMMAND,
                summaryTitle = "Web Search: $clean",
                outputForModel = res,
                success = ok
            )
        }.getOrElse { err ->
            ToolExecutionResult(
                feedKind = FeedKind.COMMAND,
                summaryTitle = "Web Search failed",
                outputForModel = "Web search error: ${err.message}",
                success = false
            )
        }
    }

    private suspend fun execWebFetch(url: String, maxChars: Int): ToolExecutionResult {
        val clean = url.trim()
        if (clean.isEmpty()) {
            return ToolExecutionResult(FeedKind.COMMAND, "Web fetch: empty url", "Error: 'url' is required.", false)
        }
        return runCatching {
            val res = WebSearchTools.fetchWebPage(clean, maxChars)
            val ok = !res.startsWith("Error:")
            ToolExecutionResult(
                feedKind = FeedKind.COMMAND,
                summaryTitle = "Fetched $clean",
                outputForModel = res,
                success = ok
            )
        }.getOrElse { err ->
            ToolExecutionResult(
                feedKind = FeedKind.COMMAND,
                summaryTitle = "Web Fetch failed",
                outputForModel = "Web fetch error for '$clean': ${err.message}",
                success = false
            )
        }
    }

    private fun execListBackups(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        filterPath: String,
        limit: Int
    ): ToolExecutionResult {
        val entries = WorkspaceBackupManager.listBackups(context, folderPath, folderUri, filterPath, limit)
        val df = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val out = if (entries.isEmpty()) {
            "No automatic source backups found yet."
        } else {
            entries.joinToString("\n") { e ->
                val loc = if (e.storedInPrivateFallback) "private-fallback" else ".ayan_backup"
                "- id=${e.id} | path=${e.relativePath} | op=${e.operation} | size=${formatSize(e.sizeBytes)} | time=${df.format(java.util.Date(e.createdAt))} | store=$loc"
            }
        }
        return ToolExecutionResult(
            feedKind = FeedKind.FILE,
            summaryTitle = "Backups (${entries.size} snapshots)",
            outputForModel = out,
            success = true
        )
    }

    private fun execRestoreBackup(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        backupId: String,
        relPath: String
    ): ToolExecutionResult {
        val (ok, msg) = WorkspaceBackupManager.restoreBackup(
            context = context,
            folderPath = folderPath,
            folderUri = folderUri,
            backupId = backupId.ifBlank { null },
            relativePath = relPath.ifBlank { null }
        )
        return ToolExecutionResult(
            feedKind = FeedKind.FILE,
            summaryTitle = if (ok) "Restored backup" else "Backup restore failed",
            outputForModel = msg,
            success = ok
        )
    }

    private suspend fun execRunCommand(
        context: Context,
        folderPath: String?,
        command: String,
        background: Boolean = false,
        onOutputLine: (String) -> Unit = {}
    ): ToolExecutionResult {
        if (command.isBlank()) {
            return ToolExecutionResult(FeedKind.COMMAND, "Empty command", "Error: 'command' is required.", false)
        }
        val localProjectDir = folderPath?.let { File(it) }?.takeIf {
            it.exists() && it.isDirectory &&
                (!(folderPath.startsWith("/storage/") || folderPath.startsWith("/sdcard")) || hasStorageReadAccess(context))
        }
        val workDir = localProjectDir ?: TermuxBootstrap.homeDir(context.filesDir).apply { mkdirs() }

        if (background) {
            return runCatching {
                val info = BackgroundShellRegistry.startBackground(context, command, workDir)
                val preview = BackgroundShellRegistry.readJob(info.id, tailLines = 30)?.output.orEmpty()
                preview.lineSequence().filter { it.isNotBlank() }.forEach { onOutputLine(it) }
                val statusLabel = if (info.running) "RUNNING" else "EXITED (${info.exitCode ?: -1})"
                val text = buildString {
                    appendLine("Background job started: ${info.id}")
                    appendLine("Command: $command")
                    appendLine("Status: $statusLabel")
                    if (preview.isNotBlank()) {
                        appendLine("Initial output:")
                        appendLine(preview)
                    } else {
                        appendLine("Process is running in background. Use `read_background_command(job_id=\"${info.id}\")` to inspect output or `stop_background_command(job_id=\"${info.id}\")` to stop it.")
                    }
                }.trim()
                ToolExecutionResult(
                    feedKind = FeedKind.COMMAND,
                    summaryTitle = "BG [${info.id}] $ $command ($statusLabel)",
                    outputForModel = text,
                    success = true
                )
            }.getOrElse { e ->
                ToolExecutionResult(
                    feedKind = FeedKind.COMMAND,
                    summaryTitle = "Background start failed",
                    outputForModel = "Error starting background command: ${e.message}",
                    success = false
                )
            }
        }

        val output = StringBuilder()
        var lineCount = 0
        val exitCode = AgentShell.run(context, command, workDir) { line ->
            onOutputLine(line)
            if (lineCount < 250 && output.length < 14_000) {
                output.appendLine(line)
                lineCount++
            }
        }
        val text = buildString {
            appendLine("Exit code: $exitCode")
            if (output.isNotEmpty()) append(output) else append("(no output)")
        }.trim()
        return ToolExecutionResult(
            feedKind = FeedKind.COMMAND,
            summaryTitle = "$ $command (exit $exitCode)",
            outputForModel = text,
            success = exitCode == 0
        )
    }

    private fun execListBackgroundCommands(): ToolExecutionResult {
        val jobs = BackgroundShellRegistry.listJobs()
        if (jobs.isEmpty()) {
            return ToolExecutionResult(
                feedKind = FeedKind.COMMAND,
                summaryTitle = "Background jobs: none",
                outputForModel = "No background commands have been started in this session.",
                success = true
            )
        }
        val body = buildString {
            appendLine("Background commands (${jobs.size}):")
            jobs.forEach { j ->
                val st = if (j.running) "RUNNING" else "EXITED(${j.exitCode ?: -1})"
                appendLine("- ${j.id} [$st] (${j.lineCount} lines): ${j.command}")
            }
        }.trim()
        return ToolExecutionResult(
            feedKind = FeedKind.COMMAND,
            summaryTitle = "Background jobs (${jobs.count { it.running }} running / ${jobs.size} total)",
            outputForModel = body,
            success = true
        )
    }

    private fun execReadBackgroundCommand(jobId: String, tailLines: Int): ToolExecutionResult {
        if (jobId.isBlank()) {
            return ToolExecutionResult(FeedKind.COMMAND, "Missing job_id", "Error: 'job_id' is required.", false)
        }
        val res = BackgroundShellRegistry.readJob(jobId, tailLines)
            ?: return ToolExecutionResult(
                feedKind = FeedKind.COMMAND,
                summaryTitle = "Unknown job: $jobId",
                outputForModel = "Error: No background command found with job_id '$jobId'.",
                success = false
            )
        val st = if (res.info.running) "RUNNING" else "EXITED (${res.info.exitCode ?: -1})"
        val body = buildString {
            appendLine("Job ${res.info.id} [$st] — ${res.info.command}")
            appendLine(if (res.output.isNotBlank()) res.output else "(no output captured yet)")
        }.trim()
        return ToolExecutionResult(
            feedKind = FeedKind.COMMAND,
            summaryTitle = "Read [${res.info.id}] ($st)",
            outputForModel = body,
            success = true
        )
    }

    private fun execStopBackgroundCommand(jobId: String): ToolExecutionResult {
        if (jobId.isBlank()) {
            return ToolExecutionResult(FeedKind.COMMAND, "Missing job_id", "Error: 'job_id' is required.", false)
        }
        val stopped = BackgroundShellRegistry.stopJob(jobId)
        return ToolExecutionResult(
            feedKind = FeedKind.COMMAND,
            summaryTitle = if (stopped) "Stopped [$jobId]" else "Stop failed [$jobId]",
            outputForModel = if (stopped) "Background job '$jobId' was stopped." else "No running job found for '$jobId'.",
            success = stopped
        )
    }

    private fun execEditFile(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        relPath: String,
        oldString: String,
        newString: String,
        replaceAll: Boolean
    ): ToolExecutionResult {
        if (relPath.isBlank()) {
            return ToolExecutionResult(FeedKind.FILE, "edit_file: missing path", "Error: 'path' is required.", false)
        }
        if (oldString.isEmpty()) {
            return ToolExecutionResult(FeedKind.FILE, "edit_file: empty old_string", "Error: 'old_string' cannot be empty.", false)
        }
        if (oldString == newString) {
            return ToolExecutionResult(FeedKind.FILE, "No change in $relPath", "Error: old_string and new_string are identical.", false)
        }

        var localTarget: File? = null
        var safTarget: DocumentFile? = null
        val originalText = if (!folderPath.isNullOrBlank()) {
            val root = File(folderPath)
            val target = resolveSafeLocal(root, relPath)
                ?: return ToolExecutionResult(FeedKind.FILE, "Invalid path: $relPath", "Error: Path escapes workspace root.", false)
            if (!target.exists() || !target.isFile) {
                return ToolExecutionResult(FeedKind.FILE, "Not found: $relPath", "Error: File not found: $relPath", false)
            }
            if (!target.canRead()) {
                return ToolExecutionResult(FeedKind.FILE, "Permission denied: $relPath", "Error: Cannot read '$relPath'.", false)
            }
            localTarget = target
            runCatching { target.readText(Charsets.UTF_8) }.getOrElse {
                return ToolExecutionResult(FeedKind.FILE, "Read error: $relPath", "Error reading '$relPath': ${it.message}", false)
            }
        } else {
            val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                ?: return ToolExecutionResult(FeedKind.FILE, "SAF unreadable", "Error: Cannot access SAF root.", false)
            val target = resolveSafEntry(rootDoc, relPath)
                ?: return ToolExecutionResult(FeedKind.FILE, "Not found: $relPath", "Error: File not found: $relPath", false)
            safTarget = target
            runCatching {
                context.contentResolver.openInputStream(target.uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            }.getOrElse {
                return ToolExecutionResult(FeedKind.FILE, "Read error: $relPath", "Error reading '$relPath': ${it.message}", false)
            }
        }

        val firstIdx = originalText.indexOf(oldString)
        if (firstIdx < 0) {
            return ToolExecutionResult(
                feedKind = FeedKind.FILE,
                summaryTitle = "Edit mismatch: $relPath",
                outputForModel = "Error: Could not find exact 'old_string' in '$relPath'. Call read_file to inspect exact lines/whitespace first.",
                success = false
            )
        }

        val occurrences = countOccurrences(originalText, oldString)
        if (!replaceAll && occurrences > 1) {
            return ToolExecutionResult(
                feedKind = FeedKind.FILE,
                summaryTitle = "Ambiguous edit: $relPath ($occurrences matches)",
                outputForModel = "Error: 'old_string' matched $occurrences times in '$relPath'. Include more surrounding context lines to make it unique, or set replace_all=true.",
                success = false
            )
        }

        val updatedText = if (replaceAll) {
            originalText.replace(oldString, newString)
        } else {
            originalText.substring(0, firstIdx) + newString + originalText.substring(firstIdx + oldString.length)
        }

        val backupId = WorkspaceBackupManager.backupBeforeMutation(
            context = context,
            folderPath = folderPath,
            folderUri = folderUri,
            relativePath = relPath,
            operation = "edit_file"
        )
        val backupSuffix = if (backupId != null) " (auto-backup: $backupId)" else ""

        val writeOk = runCatching {
            if (localTarget != null) {
                localTarget.writeText(updatedText, Charsets.UTF_8)
            } else if (safTarget != null) {
                context.contentResolver.openOutputStream(safTarget.uri, "wt")?.use { out ->
                    out.write(updatedText.toByteArray(Charsets.UTF_8))
                } ?: error("Cannot open SAF output stream")
            }
        }.onFailure { err ->
            return ToolExecutionResult(
                feedKind = FeedKind.FILE,
                summaryTitle = "Edit write failed: $relPath",
                outputForModel = "Error saving '$relPath': ${err.message}",
                success = false
            )
        }.isSuccess

        if (!writeOk) {
            return ToolExecutionResult(FeedKind.FILE, "Edit failed: $relPath", "Error saving '$relPath'.", false)
        }

        val diffText = buildUnifiedSnippetDiff(oldString, newString)
        val countApplied = if (replaceAll) occurrences else 1
        return ToolExecutionResult(
            feedKind = FeedKind.FILE,
            summaryTitle = "Edited $relPath ($countApplied patch${if (countApplied > 1) "es" else ""})",
            outputForModel = buildString {
                appendLine("--- a/$relPath")
                appendLine("+++ b/$relPath")
                appendLine(diffText)
                appendLine()
                append("Successfully applied $countApplied surgical edit(s) to '$relPath'.$backupSuffix")
            },
            success = true
        )
    }

    private fun countOccurrences(haystack: String, needle: String): Int {
        var count = 0
        var idx = 0
        while (true) {
            val found = haystack.indexOf(needle, idx)
            if (found < 0) break
            count++
            idx = found + needle.length
        }
        return count
    }

    private fun execGlobFiles(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        pattern: String,
        relPath: String
    ): ToolExecutionResult {
        val cleanPattern = pattern.trim().ifBlank { "*" }
        val regex = globToRegex(cleanPattern)
        val matches = mutableListOf<String>()

        if (!folderPath.isNullOrBlank()) {
            val root = File(folderPath)
            val base = resolveSafeLocal(root, relPath)
                ?: return ToolExecutionResult(FeedKind.FILE, "Invalid path: $relPath", "Error: Path escapes workspace root.", false)
            if (!base.exists() || !base.isDirectory) {
                return ToolExecutionResult(FeedKind.FILE, "Folder not found: $relPath", "Error: Directory not found: $relPath", false)
            }
            globLocalRecursive(root, base, regex, matches, limit = 150)
        } else if (!folderUri.isNullOrBlank()) {
            val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                ?: return ToolExecutionResult(FeedKind.FILE, "SAF unreadable", "Error: Cannot access SAF root.", false)
            val base = resolveSafEntry(rootDoc, relPath)
                ?: return ToolExecutionResult(FeedKind.FILE, "Folder not found: $relPath", "Error: Directory not found: $relPath", false)
            globSafRecursive(base, relPath.trim('/'), regex, matches, limit = 120)
        }

        val out = if (matches.isEmpty()) "No files matched '$cleanPattern'." else matches.joinToString("\n")
        return ToolExecutionResult(
            feedKind = FeedKind.FILE,
            summaryTitle = "Glob \"$cleanPattern\" (${matches.size} files)",
            outputForModel = out,
            success = true
        )
    }

    private fun globToRegex(glob: String): Regex {
        val normalized = glob.replace('\\', '/').trim().removePrefix("./")
        val sb = StringBuilder("^")
        var i = 0
        while (i < normalized.length) {
            val c = normalized[i]
            when {
                c == '*' && i + 1 < normalized.length && normalized[i + 1] == '*' -> {
                    if (i + 2 < normalized.length && normalized[i + 2] == '/') {
                        sb.append("(?:.*/)?")
                        i += 3
                    } else {
                        sb.append(".*")
                        i += 2
                    }
                }
                c == '*' -> {
                    sb.append(if (normalized.contains('/')) "[^/]*" else ".*")
                    i++
                }
                c == '?' -> {
                    sb.append("[^/]")
                    i++
                }
                c in ".+^$()[]{}|\\" -> {
                    sb.append('\\').append(c)
                    i++
                }
                else -> {
                    sb.append(c)
                    i++
                }
            }
        }
        sb.append("$")
        return Regex(sb.toString(), RegexOption.IGNORE_CASE)
    }

    private fun globLocalRecursive(
        root: File,
        dir: File,
        regex: Regex,
        out: MutableList<String>,
        limit: Int
    ) {
        if (out.size >= limit) return
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (child in children) {
            if (out.size >= limit) return
            val rel = runCatching { child.relativeTo(root).path.replace('\\', '/') }.getOrDefault(child.name)
            if (child.isDirectory) {
                if (child.name !in IGNORED_DIRS) {
                    if (regex.matches(rel) || regex.matches(child.name)) {
                        out.add("$rel/")
                    }
                    if (out.size < limit) {
                        globLocalRecursive(root, child, regex, out, limit)
                    }
                }
            } else {
                if (regex.matches(rel) || regex.matches(child.name)) {
                    out.add(rel)
                }
            }
        }
    }

    private fun globSafRecursive(
        dir: DocumentFile,
        prefix: String,
        regex: Regex,
        out: MutableList<String>,
        limit: Int
    ) {
        if (out.size >= limit) return
        val children = runCatching { dir.listFiles().toList() }.getOrDefault(emptyList())
        for (child in children) {
            if (out.size >= limit) return
            val name = child.name ?: continue
            val rel = if (prefix.isEmpty()) name else "$prefix/$name"
            if (child.isDirectory) {
                if (name !in IGNORED_DIRS) {
                    globSafRecursive(child, rel, regex, out, limit)
                }
            } else {
                if (regex.matches(rel) || regex.matches(name)) {
                    out.add(rel)
                }
            }
        }
    }

    private fun execReadSkill(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        skillName: String,
        referenceFile: String = ""
    ): ToolExecutionResult {
        val wsCtx = ClaudeCodeSkills.loadWorkspaceContext(context, folderPath, folderUri)
        val skill = ClaudeCodeSkills.findSkillByName(skillName, wsCtx.workspaceSkills)
        if (skill == null) {
            val allNames = ClaudeCodeSkills.allAvailableSkills(wsCtx.workspaceSkills).joinToString(", ") { it.id }
            return ToolExecutionResult(
                feedKind = FeedKind.FILE,
                summaryTitle = "Skill not found: $skillName",
                outputForModel = "Skill '$skillName' not found. Available skills: $allNames",
                success = false
            )
        }

        val subTarget = referenceFile.trim().trim('/').ifBlank { "SKILL.md" }
        val bundledFull = ClaudeCodeSkills.loadBundledSkillMarkdown(context, skill.id, subTarget)
        val bodyText = bundledFull ?: skill.instructions
        val extraFiles = if (subTarget == "SKILL.md") {
            ClaudeCodeSkills.listBundledSkillExtraFiles(context, skill.id)
        } else emptyList()

        val truncatedBody = if (bodyText.length > 18_000) {
            bodyText.take(18_000) + "\n\n... (truncated at 18,000 chars; read remaining sections from ~/.ayan_agent/skills/${skill.id}/$subTarget if needed)"
        } else {
            bodyText
        }

        return ToolExecutionResult(
            feedKind = FeedKind.FILE,
            summaryTitle = if (subTarget == "SKILL.md") "Loaded skill: ${skill.name}" else "Loaded skill doc: ${skill.id}/$subTarget",
            outputForModel = buildString {
                appendLine("# Skill: ${skill.name} (${skill.id})")
                appendLine("Category: ${skill.category} | Source: ${skill.source} | File: $subTarget")
                appendLine("Summary: ${skill.summary}")
                if (extraFiles.isNotEmpty()) {
                    appendLine("Companion files (pass via `reference_file` or inspect in ~/.ayan_agent/skills/${skill.id}/): ${extraFiles.joinToString(", ")}")
                }
                appendLine()
                append(truncatedBody)
            },
            success = true
        )
    }

    private fun execReadSkillsBatch(
        context: Context,
        folderPath: String?,
        folderUri: String?,
        skillNames: List<String>,
        referenceFile: String = ""
    ): ToolExecutionResult {
        val requested = skillNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
        if (requested.isEmpty()) {
            return ToolExecutionResult(
                feedKind = FeedKind.FILE,
                summaryTitle = "read_skills: no skill names provided",
                outputForModel = "Error: Provide 1 or more skill IDs in `skill_names` array.",
                success = false
            )
        }
        if (requested.size == 1) {
            return execReadSkill(context, folderPath, folderUri, requested.first(), referenceFile)
        }
        ClaudeCodeSkills.ensureCatalogLoaded(context)
        val wsCtx = ClaudeCodeSkills.loadWorkspaceContext(context, folderPath, folderUri)
        val found = mutableListOf<Pair<ClaudeSkill, String>>()
        val missing = mutableListOf<String>()
        val perSkillBudget = (26_000 / requested.size).coerceIn(3_200, 12_000)

        for (rawName in requested) {
            val skill = ClaudeCodeSkills.findSkillByName(rawName, wsCtx.workspaceSkills)
            if (skill == null) {
                missing.add(rawName)
                continue
            }
            if (found.any { it.first.id.equals(skill.id, ignoreCase = true) }) continue
            val bundledFull = ClaudeCodeSkills.loadBundledSkillMarkdown(context, skill.id, "SKILL.md")
            val bodyText = bundledFull ?: skill.instructions
            val extraFiles = ClaudeCodeSkills.listBundledSkillExtraFiles(context, skill.id, maxFiles = 12)
            val sliced = if (bodyText.length > perSkillBudget) {
                bodyText.take(perSkillBudget) + "\n... (truncated at $perSkillBudget chars; call `read_skill(\"${skill.id}\")` for full text)"
            } else {
                bodyText
            }
            val block = buildString {
                appendLine("## [${found.size + 1}] Skill: ${skill.name} (`${skill.id}`)")
                appendLine("Category: ${skill.category} | Source: ${skill.source}")
                appendLine("Summary: ${skill.summary}")
                if (extraFiles.isNotEmpty()) {
                    appendLine("Companion files: ${extraFiles.joinToString(", ")}")
                }
                appendLine()
                append(sliced)
            }
            found.add(skill to block)
        }

        if (found.isEmpty()) {
            val sampleIds = ClaudeCodeSkills.allAvailableSkills(wsCtx.workspaceSkills, context)
                .take(40).joinToString(", ") { it.id }
            return ToolExecutionResult(
                feedKind = FeedKind.FILE,
                summaryTitle = "Skills not found (${missing.size})",
                outputForModel = "None of the requested skills were found: ${missing.joinToString(", ")}. Sample available IDs: $sampleIds",
                success = false
            )
        }

        val out = buildString {
            appendLine("# Batch Loaded ${found.size} Skills (${found.joinToString(", ") { it.first.id }})")
            appendLine("Evaluation Rule: Compare all ${found.size} loaded skills below against the user's actual request. Discard skills that do not apply, and execute ONLY the genuinely relevant skill workflow(s).")
            if (missing.isNotEmpty()) {
                appendLine("Not found: ${missing.joinToString(", ")}")
            }
            appendLine()
            found.forEachIndexed { idx, (_, block) ->
                if (idx > 0) appendLine("\n---\n")
                append(block)
            }
        }
        return ToolExecutionResult(
            feedKind = FeedKind.FILE,
            summaryTitle = "Batch loaded ${found.size} skills",
            outputForModel = out,
            success = true
        )
    }

    private suspend fun execGitHubTool(
        context: Context,
        toolName: String,
        args: JsonObject
    ): ToolExecutionResult {
        fun str(key: String, default: String = ""): String =
            args.get(key)?.takeIf { !it.isJsonNull }?.asString ?: default
        fun int(key: String, default: Int): Int =
            runCatching { args.get(key)?.takeIf { !it.isJsonNull }?.asInt ?: default }.getOrDefault(default)
        fun bool(key: String, default: Boolean): Boolean =
            runCatching { args.get(key)?.takeIf { !it.isJsonNull }?.asBoolean ?: default }.getOrDefault(default)

        val settings = SettingsStore(context)
        val connected = settings.githubConnected.first()
        val token = settings.githubToken.first()
        if (!connected || token.isBlank()) {
            return ToolExecutionResult(
                feedKind = FeedKind.FILE,
                summaryTitle = "GitHub সংযুক্ত নয়",
                outputForModel = "Error: GitHub is NOT connected. Ask the user to connect their GitHub account via Settings -> GitHub or the GitHub button in the top bar before using GitHub tools.",
                success = false
            )
        }

        val selectedRepo = settings.githubSelectedRepo.first()
        val selectedBranch = settings.githubSelectedBranch.first()

        fun resolveRepo(explicit: String): Pair<String, String>? {
            val target = explicit.trim().ifBlank { selectedRepo }
            return GitHubClient.parseOwnerAndRepo(target)
        }

        return runCatching {
            when (toolName) {
                "github_list_repos" -> {
                    val filter = str("filter").trim().lowercase(Locale.US)
                    val repos = GitHubClient.fetchUserRepos(token)
                    settings.saveGitHubRepos(repos)
                    val filtered = if (filter.isBlank()) repos else repos.filter {
                        it.fullName.lowercase(Locale.US).contains(filter) ||
                            it.description.lowercase(Locale.US).contains(filter) ||
                            it.language.lowercase(Locale.US).contains(filter)
                    }
                    val out = if (filtered.isEmpty()) {
                        "No GitHub repositories matched filter '$filter'."
                    } else {
                        filtered.take(60).joinToString("\n") { r ->
                            val vis = if (r.isPrivate) "private" else "public"
                            val lang = r.language.ifBlank { "n/a" }
                            val activeMark = if (r.fullName.equals(selectedRepo, ignoreCase = true)) " [ACTIVE]" else ""
                            "- ${r.fullName} ($vis, branch=${r.defaultBranch}, lang=$lang)$activeMark — ${r.description.take(90)}"
                        }
                    }
                    ToolExecutionResult(
                        feedKind = FeedKind.FILE,
                        summaryTitle = "GitHub: ${filtered.size}টি রিপোজিটরি",
                        outputForModel = out,
                        success = true
                    )
                }
                "github_list_files" -> {
                    val (owner, repo) = resolveRepo(str("repo"))
                        ?: return ToolExecutionResult(
                            feedKind = FeedKind.FILE,
                            summaryTitle = "GitHub repo সিলেক্ট নেই",
                            outputForModel = "Error: No GitHub repository selected. Pass 'repo' (owner/name) or ask the user to select a repository.",
                            success = false
                        )
                    val path = str("path").trim('/')
                    val branch = str("branch").ifBlank { selectedBranch }
                    val recursive = bool("recursive", false)
                    if (recursive) {
                        val targetBranch = branch.ifBlank { "main" }
                        val tree = GitHubClient.getRepoTree(token, owner, repo, targetBranch)
                        val sliced = if (path.isBlank()) tree else tree.filter {
                            it.removePrefix("[DIR] ").startsWith(path)
                        }
                        val out = if (sliced.isEmpty()) "(Empty repository tree)" else sliced.take(250).joinToString("\n")
                        ToolExecutionResult(
                            feedKind = FeedKind.FILE,
                            summaryTitle = "GitHub Tree: $owner/$repo (${sliced.size} items)",
                            outputForModel = out,
                            success = true
                        )
                    } else {
                        val entries = GitHubClient.listRepoContents(token, owner, repo, path, branch)
                        val out = if (entries.isEmpty()) "(Empty directory)" else entries.joinToString("\n") { e ->
                            if (e.type == "dir") "[DIR] ${e.path}/" else "${e.path} (${formatSize(e.size)})"
                        }
                        ToolExecutionResult(
                            feedKind = FeedKind.FILE,
                            summaryTitle = "GitHub: $owner/$repo/${path.ifBlank { "" }} (${entries.size})",
                            outputForModel = out,
                            success = true
                        )
                    }
                }
                "github_read_file" -> {
                    val (owner, repo) = resolveRepo(str("repo"))
                        ?: return ToolExecutionResult(
                            feedKind = FeedKind.FILE,
                            summaryTitle = "GitHub repo সিলেক্ট নেই",
                            outputForModel = "Error: No GitHub repository selected.",
                            success = false
                        )
                    val path = str("path").trim('/')
                    if (path.isBlank()) {
                        return ToolExecutionResult(FeedKind.FILE, "github_read_file: missing path", "Error: 'path' is required.", false)
                    }
                    val branch = str("branch").ifBlank { selectedBranch }
                    val fileRes = GitHubClient.readFile(token, owner, repo, path, branch)
                    if (fileRes.isBinary) {
                        return ToolExecutionResult(
                            feedKind = FeedKind.FILE,
                            summaryTitle = "GitHub Binary: $path",
                            outputForModel = "File '$path' in $owner/$repo is binary (${formatSize(fileRes.size)}).",
                            success = true
                        )
                    }
                    val allLines = fileRes.textContent.lines()
                    val total = allLines.size
                    val startLine = int("start_line", 1).coerceIn(1, maxOf(1, total))
                    val endLine = minOf(int("end_line", startLine + 249).coerceAtLeast(startLine), startLine + 299, total)
                    val numbered = buildString {
                        appendLine("GitHub File: $owner/$repo/$path (branch=${branch.ifBlank { "default" }}, lines $startLine-$endLine of $total)")
                        for (ln in startLine..endLine) {
                            append(ln).append(": ").appendLine(allLines[ln - 1])
                        }
                        if (endLine < total) {
                            appendLine("... (${total - endLine} more lines; call github_read_file with start_line=${endLine + 1})")
                        }
                    }.take(20_000)
                    ToolExecutionResult(
                        feedKind = FeedKind.FILE,
                        summaryTitle = "GitHub Read: $path ($total lines)",
                        outputForModel = numbered,
                        success = true
                    )
                }
                "github_search_code" -> {
                    val (owner, repo) = resolveRepo(str("repo"))
                        ?: return ToolExecutionResult(FeedKind.FILE, "GitHub repo সিলেক্ট নেই", "Error: No GitHub repository selected.", false)
                    val query = str("query").trim()
                    if (query.isBlank()) {
                        return ToolExecutionResult(FeedKind.FILE, "github_search_code: empty query", "Error: 'query' is required.", false)
                    }
                    val hits = GitHubClient.searchCode(token, owner, repo, query)
                    val out = if (hits.isEmpty()) "No GitHub code matches found for '$query' in $owner/$repo." else hits.joinToString("\n")
                    ToolExecutionResult(
                        feedKind = FeedKind.FILE,
                        summaryTitle = "GitHub Search \"$query\" (${hits.size})",
                        outputForModel = out,
                        success = true
                    )
                }
                "github_write_file" -> {
                    val (owner, repo) = resolveRepo(str("repo"))
                        ?: return ToolExecutionResult(FeedKind.FILE, "GitHub repo সিলেক্ট নেই", "Error: No GitHub repository selected.", false)
                    val path = str("path").trim('/')
                    val content = str("content")
                    val commitMessage = str("commit_message").ifBlank { "Update $path via Ayan Agent" }
                    val branch = str("branch").ifBlank { selectedBranch }
                    val msg = GitHubClient.createOrUpdateFile(token, owner, repo, path, content, commitMessage, branch)
                    ToolExecutionResult(
                        feedKind = FeedKind.FILE,
                        summaryTitle = "GitHub Committed: $path",
                        outputForModel = msg,
                        success = true
                    )
                }
                "github_delete_file" -> {
                    val (owner, repo) = resolveRepo(str("repo"))
                        ?: return ToolExecutionResult(FeedKind.FILE, "GitHub repo সিলেক্ট নেই", "Error: No GitHub repository selected.", false)
                    val path = str("path").trim('/')
                    val commitMessage = str("commit_message").ifBlank { "Delete $path via Ayan Agent" }
                    val branch = str("branch").ifBlank { selectedBranch }
                    val msg = GitHubClient.deleteFile(token, owner, repo, path, commitMessage, branch)
                    ToolExecutionResult(
                        feedKind = FeedKind.FILE,
                        summaryTitle = "GitHub Deleted: $path",
                        outputForModel = msg,
                        success = true
                    )
                }
                "github_list_commits_branches" -> {
                    val (owner, repo) = resolveRepo(str("repo"))
                        ?: return ToolExecutionResult(FeedKind.FILE, "GitHub repo সিলেক্ট নেই", "Error: No GitHub repository selected.", false)
                    val branch = str("branch").ifBlank { selectedBranch }
                    val branches = GitHubClient.listBranches(token, owner, repo)
                    val commits = GitHubClient.listCommits(token, owner, repo, branch)
                    val out = buildString {
                        appendLine("Repository: $owner/$repo")
                        appendLine("Branches (${branches.size}): ${branches.joinToString(", ") { it.name }}")
                        appendLine("\nRecent Commits (${commits.size}):")
                        commits.forEach { c ->
                            appendLine("- [${c.shortSha}] ${c.message} (by ${c.author})")
                        }
                    }.trim()
                    ToolExecutionResult(
                        feedKind = FeedKind.FILE,
                        summaryTitle = "GitHub: ${branches.size} branches, ${commits.size} commits",
                        outputForModel = out,
                        success = true
                    )
                }
                "github_create_branch" -> {
                    val (owner, repo) = resolveRepo(str("repo"))
                        ?: return ToolExecutionResult(FeedKind.FILE, "GitHub repo সিলেক্ট নেই", "Error: No GitHub repository selected.", false)
                    val newBranch = str("new_branch").trim()
                    val fromBranch = str("from_branch").ifBlank { selectedBranch.ifBlank { "main" } }
                    val msg = GitHubClient.createBranch(token, owner, repo, newBranch, fromBranch)
                    ToolExecutionResult(
                        feedKind = FeedKind.FILE,
                        summaryTitle = "GitHub Branch: $newBranch",
                        outputForModel = msg,
                        success = true
                    )
                }
                "github_create_repo" -> {
                    val repoName = str("name").trim()
                    val desc = str("description")
                    val isPriv = bool("private", false)
                    val autoInit = bool("auto_init", true)
                    val created = GitHubClient.createRepository(token, repoName, desc, isPriv, autoInit)
                    ToolExecutionResult(
                        feedKind = FeedKind.FILE,
                        summaryTitle = "GitHub Repo তৈরি: ${created.fullName}",
                        outputForModel = "Created repository ${created.fullName} (private=${created.isPrivate}, default_branch=${created.defaultBranch})\nURL: ${created.htmlUrl}",
                        success = true
                    )
                }
                "github_edit_file" -> {
                    val (owner, repo) = resolveRepo(str("repo"))
                        ?: return ToolExecutionResult(FeedKind.FILE, "GitHub repo সিলেক্ট নেই", "Error: No GitHub repository selected.", false)
                    val path = str("path").trim('/')
                    val oldStr = str("old_string")
                    val newStr = str("new_string")
                    val commitMessage = str("commit_message").ifBlank { "Edit $path via Ayan Agent" }
                    val branch = str("branch").ifBlank { selectedBranch }
                    val replaceAll = bool("replace_all", false)
                    val msg = GitHubClient.editRepoFile(token, owner, repo, path, oldStr, newStr, commitMessage, branch, replaceAll)
                    ToolExecutionResult(
                        feedKind = FeedKind.FILE,
                        summaryTitle = "GitHub Edited: $path",
                        outputForModel = "$msg\n\n${buildUnifiedSnippetDiff(oldStr, newStr)}",
                        success = true
                    )
                }
                "github_issues_prs" -> {
                    val (owner, repo) = resolveRepo(str("repo"))
                        ?: return ToolExecutionResult(FeedKind.FILE, "GitHub repo সিলেক্ট নেই", "Error: No GitHub repository selected.", false)
                    val action = str("action", "list").trim().lowercase(Locale.US)
                    when (action) {
                        "create_issue" -> {
                            val created = GitHubClient.createIssue(token, owner, repo, str("title"), str("body"))
                            ToolExecutionResult(
                                feedKind = FeedKind.FILE,
                                summaryTitle = "GitHub Issue #${created.number} তৈরি",
                                outputForModel = "Created Issue #${created.number}: ${created.title}\nURL: ${created.htmlUrl}",
                                success = true
                            )
                        }
                        "create_pr" -> {
                            val created = GitHubClient.createPullRequest(
                                token = token,
                                owner = owner,
                                repo = repo,
                                title = str("title"),
                                head = str("head"),
                                base = str("base").ifBlank { selectedBranch.ifBlank { "main" } },
                                body = str("body")
                            )
                            ToolExecutionResult(
                                feedKind = FeedKind.FILE,
                                summaryTitle = "GitHub PR #${created.number} তৈরি",
                                outputForModel = "Created Pull Request #${created.number}: ${created.title}\nURL: ${created.htmlUrl}",
                                success = true
                            )
                        }
                        "comment" -> {
                            val num = int("number", 0)
                            val msg = GitHubClient.addIssueOrPrComment(token, owner, repo, num, str("body"))
                            ToolExecutionResult(
                                feedKind = FeedKind.FILE,
                                summaryTitle = "GitHub Comment #$num",
                                outputForModel = msg,
                                success = true
                            )
                        }
                        "merge_pr" -> {
                            val num = int("number", 0)
                            val msg = GitHubClient.mergePullRequest(
                                token = token,
                                owner = owner,
                                repo = repo,
                                pullNumber = num,
                                commitTitle = str("title"),
                                mergeMethod = str("merge_method", "merge")
                            )
                            ToolExecutionResult(
                                feedKind = FeedKind.FILE,
                                summaryTitle = "GitHub PR #$num Merged",
                                outputForModel = msg,
                                success = true
                            )
                        }
                        "close", "reopen" -> {
                            val num = int("number", 0)
                            val newState = if (action == "close") "closed" else "open"
                            val msg = GitHubClient.updateIssueOrPrState(token, owner, repo, num, newState)
                            ToolExecutionResult(
                                feedKind = FeedKind.FILE,
                                summaryTitle = "GitHub #$num -> $newState",
                                outputForModel = msg,
                                success = true
                            )
                        }
                        else -> {
                            val state = str("state", "open")
                            val items = GitHubClient.listIssuesAndPrs(token, owner, repo, state)
                            val out = if (items.isEmpty()) {
                                "No $state issues or pull requests in $owner/$repo."
                            } else {
                                items.joinToString("\n") { it ->
                                    val kind = if (it.isPullRequest) "PR" else "Issue"
                                    "- [$kind #${it.number}] (${it.state}) ${it.title} — by @${it.author} | ${it.htmlUrl}"
                                }
                            }
                            ToolExecutionResult(
                                feedKind = FeedKind.FILE,
                                summaryTitle = "GitHub Issues/PRs (${items.size})",
                                outputForModel = out,
                                success = true
                            )
                        }
                    }
                }
                else -> ToolExecutionResult(FeedKind.FILE, "Unknown GitHub tool", "Error: Unknown tool $toolName", false)
            }
        }.getOrElse { err ->
            ToolExecutionResult(
                feedKind = FeedKind.FILE,
                summaryTitle = "GitHub ত্রুটি: $toolName",
                outputForModel = "GitHub tool '$toolName' error: ${err.message}",
                success = false
            )
        }
    }

    fun parseTodoItemsFromArgs(argumentsJson: String): List<ClaudeTodoItem> {
        val obj = runCatching {
            if (argumentsJson.isBlank()) null else gson.fromJson(argumentsJson, JsonObject::class.java)
        }.getOrNull() ?: return emptyList()
        return parseTodoItemsFromJsonObject(obj)
    }

    private fun parseTodoItemsFromJsonObject(args: JsonObject): List<ClaudeTodoItem> {
        val arr = args.getAsJsonArray("todos") ?: return emptyList()
        return arr.mapIndexedNotNull { idx, el ->
            if (!el.isJsonObject) return@mapIndexedNotNull null
            val o = el.asJsonObject
            val content = o.get("content")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
            if (content.isBlank()) return@mapIndexedNotNull null
            val id = o.get("id")?.takeIf { !it.isJsonNull }?.asString?.trim()?.ifBlank { "${idx + 1}" } ?: "${idx + 1}"
            val rawStatus = o.get("status")?.takeIf { !it.isJsonNull }?.asString?.trim()?.lowercase(Locale.US) ?: "pending"
            val status = if (rawStatus in setOf("pending", "in_progress", "completed")) rawStatus else "pending"
            ClaudeTodoItem(id = id, content = content, status = status)
        }
    }

    private fun execTodoWrite(args: JsonObject): ToolExecutionResult {
        val items = parseTodoItemsFromJsonObject(args)
        if (items.isEmpty()) {
            return ToolExecutionResult(
                feedKind = FeedKind.FILE,
                summaryTitle = "Updated task list (0 items)",
                outputForModel = "Todo checklist cleared.",
                success = true
            )
        }
        val done = items.count { it.status == "completed" }
        val formatted = items.joinToString("\n") { t ->
            val mark = when (t.status) {
                "completed" -> "[x]"
                "in_progress" -> "[~]"
                else -> "[ ]"
            }
            "$mark (${t.id}) ${t.content}"
        }
        return ToolExecutionResult(
            feedKind = FeedKind.FILE,
            summaryTitle = "Todo checklist ($done/${items.size} done)",
            outputForModel = "Updated Claude Code task checklist:\n$formatted",
            success = true
        )
    }

    data class UserQuestionSpec(
        val question: String,
        val contextNote: String = "",
        val options: List<String> = emptyList(),
        val allowCustom: Boolean = true
    )

    fun parseUserQuestionFromArgs(argumentsJson: String): UserQuestionSpec? {
        val obj = runCatching {
            if (argumentsJson.isBlank()) null else gson.fromJson(argumentsJson, JsonObject::class.java)
        }.getOrNull() ?: return null
        val q = obj.get("question")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
        if (q.isBlank()) return null
        val note = obj.get("context_note")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
        val allowCustom = runCatching {
            obj.get("allow_custom")?.takeIf { !it.isJsonNull }?.asBoolean ?: true
        }.getOrDefault(true)
        val opts = obj.getAsJsonArray("options")
            ?.mapNotNull { el -> el.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotEmpty() } }
            ?.distinct()
            ?.take(6)
            .orEmpty()
        return UserQuestionSpec(
            question = q,
            contextNote = note,
            options = opts,
            allowCustom = allowCustom
        )
    }

    // ── Inline <tool_call> parser for models without native function calling ──

    private val KNOWN_TOOL_NAMES = setOf(
        "list_files", "glob_files", "read_file", "search_files",
        "edit_file", "write_file", "create_folder", "delete_file",
        "read_skill", "read_skills", "todo_write", "ask_user",
        "run_command", "list_background_commands", "read_background_command", "stop_background_command",
        "web_search", "web_fetch", "list_backups", "restore_backup",
        "browser_navigate", "browser_read_page", "browser_click",
        "browser_type", "browser_scroll", "browser_eval_js", "browser_devtools",
        "github_list_repos", "github_create_repo", "github_list_files", "github_read_file", "github_search_code",
        "github_write_file", "github_edit_file", "github_delete_file", "github_list_commits_branches",
        "github_create_branch", "github_issues_prs"
    )

    private val toolCallRegex = Regex("<tool_call>\\s*(\\{.*?\\})\\s*(?:</tool_call>|$)", setOf(RegexOption.DOT_MATCHES_ALL))
    private val fencedToolCallRegex = Regex("```(?:tool_call|json)\\s*(\\{.*?\\})\\s*```", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

    fun parseInlineToolCalls(text: String): List<AgentToolCall> {
        val calls = mutableListOf<AgentToolCall>()
        val candidates = mutableListOf<String>()
        if (text.contains("<tool_call>")) {
            toolCallRegex.findAll(text).forEach { m ->
                m.groupValues.getOrNull(1)?.trim()?.let { candidates.add(it) }
            }
        }
        if (candidates.isEmpty() && text.contains("```")) {
            fencedToolCallRegex.findAll(text).forEach { m ->
                m.groupValues.getOrNull(1)?.trim()?.let { candidates.add(it) }
            }
        }
        candidates.forEachIndexed { idx, rawJson ->
            runCatching {
                val obj = gson.fromJson(rawJson, JsonObject::class.java)
                val name = obj.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
                if (name !in KNOWN_TOOL_NAMES) return@runCatching
                val argsEl = obj.get("arguments")
                    ?: obj.get("args")
                    ?: obj.get("parameters")
                    ?: obj.get("input")
                val argsJson = when {
                    argsEl == null || argsEl.isJsonNull -> "{}"
                    argsEl.isJsonObject -> argsEl.toString()
                    argsEl.isJsonPrimitive -> argsEl.asString
                    else -> "{}"
                }
                calls.add(
                    AgentToolCall(
                        id = "inline_${System.currentTimeMillis()}_$idx",
                        name = name,
                        argumentsJson = argsJson,
                        isInlineFallback = true
                    )
                )
            }
        }
        return calls
    }

    fun stripInlineToolCalls(text: String): String {
        var cleaned = text
        if (cleaned.contains("<tool_call>")) {
            cleaned = toolCallRegex.replace(cleaned, "")
        }
        if (cleaned.contains("```")) {
            cleaned = fencedToolCallRegex.replace(cleaned) { match ->
                val inner = match.groupValues.getOrNull(1).orEmpty()
                val name = runCatching {
                    gson.fromJson(inner, JsonObject::class.java)?.get("name")?.asString?.trim()
                }.getOrNull()
                if (name in KNOWN_TOOL_NAMES) "" else match.value
            }
        }
        return cleaned.trim()
    }

    /**
     * Detects when a model replies with a stalling/promise message (e.g. "Let me read the file... one moment...")
     * without invoking a tool, so the agent loop can automatically nudge it to continue working.
     */
    fun looksLikeStalledPromise(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return true
        // Explicit completion/review cards or code blocks represent finished replies, not mid-task stalls
        if (trimmed.contains(":::review") || trimmed.contains(":::success") || trimmed.contains(":::delivery")) {
            return false
        }
        if (trimmed.length > 520 || trimmed.contains("```")) return false
        val lower = trimmed.lowercase(Locale.US)
        if ((trimmed.endsWith(":") || trimmed.endsWith("...") || trimmed.endsWith("…")) && trimmed.length <= 420) {
            return true
        }
        val stallMarkers = listOf(
            "one moment", "just a moment", "hold on", "please wait", "working on it",
            "let me read", "let me check", "let me inspect", "let me look", "let me open",
            "let me modify", "let me update", "let me edit", "let me install", "let me run",
            "let me create", "let me fix", "let's check", "let's install", "let's run",
            "i will read", "i'll read", "i will check", "i'll check", "i am reading", "i'm reading",
            "i will install", "i'll install", "i will run", "i'll run", "i will fix", "i'll fix",
            "i will create", "i'll create", "starting ", "checking ", "installing ", "verifying ",
            "executing ", "inspecting ", "analyzing ", "setting up",
            "এক moment", "একটু অপেক্ষা", "অপেক্ষা করুন", "দেখছি", "পড়ছি", "পড়ি", "পড়ি",
            "চেক করছি", "চেক করে", "খুঁজছি", "খুঁজে নিচ্ছি", "modify করব", "modify করছি", "redesign করছি",
            "তৈরি করছি", "আপডেট করছি", "শুরু করছি", "ইনস্টল করছি", "ইনস্টল করব", "ইনস্টল করে",
            "যাচাই করছি", "দেখে নিচ্ছি", "করে নিচ্ছি", "করে দিচ্ছি", "চালু করছি", "ফিক্স করছি",
            "সমাধান করছি", "সেটআপ করছি", "ইতিমধ্যে আছে কিনা"
        )
        return stallMarkers.any { lower.contains(it) }
    }

    // ── Safe path helpers ────────────────────────────────────────────────────

    internal fun resolveSafeLocal(root: File, relPath: String): File? {
        val clean = relPath.trim().replace('\\', '/').removePrefix("/")
        val rootCanonical = runCatching { root.canonicalFile }.getOrNull() ?: return null
        val rootPrefix = rootCanonical.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
        if (clean.isEmpty() || clean == ".") return rootCanonical

        val exactCandidate = File(rootCanonical, clean)
        val exactCanonical = runCatching { exactCandidate.canonicalFile }.getOrNull() ?: return null
        val exactWithinRoot = exactCanonical.path == rootCanonical.path || exactCanonical.path.startsWith(rootPrefix)
        if (!exactWithinRoot) return null
        if (exactCanonical.exists()) return exactCanonical

        // Case-insensitive segment resolution fallback so mixed-case queries/folders match on case-sensitive ext4
        val segments = clean.split('/').filter { it.isNotBlank() && it != "." }
        if (segments.any { it == ".." }) return exactCanonical
        var cur = rootCanonical
        for (seg in segments) {
            val direct = File(cur, seg)
            cur = if (direct.exists()) {
                direct
            } else {
                val matched = runCatching { cur.listFiles() }.getOrNull()
                    ?.firstOrNull { it.name.equals(seg, ignoreCase = true) }
                matched ?: File(cur, seg)
            }
        }
        val resolvedCanonical = runCatching { cur.canonicalFile }.getOrNull() ?: return null
        return if (resolvedCanonical.path == rootCanonical.path || resolvedCanonical.path.startsWith(rootPrefix)) {
            resolvedCanonical
        } else {
            null
        }
    }

    private fun resolveSafEntry(rootDoc: DocumentFile, relPath: String): DocumentFile? {
        val clean = relPath.trim().trim('/')
        if (clean.isEmpty() || clean == ".") return rootDoc
        val parts = clean.split('/').filter { it.isNotBlank() && it != "." }
        if (parts.any { it == ".." }) return null
        var cur: DocumentFile = rootDoc
        for (part in parts) {
            cur = cur.findFile(part) ?: return null
        }
        return cur
    }

    private fun countLocalQuick(dir: File, depth: Int, maxDepth: Int, countSoFar: Int = 0, onItem: (Boolean) -> Unit): Int {
        if (depth > maxDepth || countSoFar >= 5000) return countSoFar
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return countSoFar
        var total = countSoFar
        for (c in children) {
            if (total >= 5000) break
            total++
            if (c.isDirectory) {
                onItem(true)
                if (c.name !in IGNORED_DIRS) {
                    total = countLocalQuick(c, depth + 1, maxDepth, total, onItem)
                }
            } else {
                onItem(false)
            }
        }
        return total
    }

    private fun collectLocalTreeLines(
        dir: File,
        prefix: String,
        depth: Int,
        maxDepth: Int,
        limit: Int,
        out: MutableList<String>
    ) {
        if (out.size >= limit || depth >= maxDepth) return
        val children = runCatching { dir.listFiles() }.getOrNull()
            ?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase(Locale.US) })
            ?: return
        for (child in children) {
            if (out.size >= limit) {
                out.add("... (tree truncated; use list_files to inspect subfolders)")
                return
            }
            val rel = "$prefix${child.name}"
            if (child.isDirectory) {
                if (child.name in IGNORED_DIRS) {
                    out.add("[DIR] $rel/ (skipped contents)")
                } else {
                    out.add("[DIR] $rel/")
                    collectLocalTreeLines(child, "$rel/", depth + 1, maxDepth, limit, out)
                }
            } else {
                out.add("$rel (${formatSize(child.length())})")
            }
        }
    }

    private fun collectSafTreeLines(
        dir: DocumentFile,
        prefix: String,
        depth: Int,
        maxDepth: Int,
        limit: Int,
        out: MutableList<String>
    ) {
        if (out.size >= limit || depth >= maxDepth) return
        val children = runCatching { dir.listFiles().toList() }.getOrDefault(emptyList())
            .sortedWith(compareByDescending<DocumentFile> { it.isDirectory }.thenBy { (it.name ?: "").lowercase(Locale.US) })
        for (child in children) {
            if (out.size >= limit) {
                out.add("... (tree truncated; use list_files to inspect subfolders)")
                return
            }
            val name = child.name ?: "item"
            val rel = "$prefix$name"
            if (child.isDirectory) {
                if (name in IGNORED_DIRS) {
                    out.add("[DIR] $rel/ (skipped contents)")
                } else {
                    out.add("[DIR] $rel/")
                    collectSafTreeLines(child, "$rel/", depth + 1, maxDepth, limit, out)
                }
            } else {
                out.add("$rel (${formatSize(child.length())})")
            }
        }
    }

    private fun searchLocalRecursive(
        root: File,
        dir: File,
        query: String,
        out: MutableList<String>,
        limit: Int
    ) {
        if (out.size >= limit) return
        if (dir.isFile) {
            searchSingleLocalFile(root, dir, query, out, limit)
            return
        }
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (child in children) {
            if (out.size >= limit) return
            if (child.isDirectory) {
                if (child.name !in IGNORED_DIRS) {
                    searchLocalRecursive(root, child, query, out, limit)
                }
            } else {
                searchSingleLocalFile(root, child, query, out, limit)
            }
        }
    }

    private fun searchSingleLocalFile(
        root: File,
        file: File,
        query: String,
        out: MutableList<String>,
        limit: Int
    ) {
        if (file.extension.lowercase(Locale.US) in BINARY_EXTENSIONS || file.length() > 512_000L) return
        val rel = runCatching { file.relativeTo(root).path }.getOrDefault(file.name)
        runCatching {
            file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                var lineNo = 0
                for (line in lines) {
                    lineNo++
                    if (line.contains(query, ignoreCase = true)) {
                        out.add("$rel:$lineNo: ${line.trim().take(160)}")
                        if (out.size >= limit) break
                    }
                }
            }
        }
    }

    private fun searchSafRecursive(
        context: Context,
        dir: DocumentFile,
        prefix: String,
        query: String,
        out: MutableList<String>,
        limit: Int
    ) {
        if (out.size >= limit) return
        val children = runCatching { dir.listFiles().toList() }.getOrDefault(emptyList())
        for (child in children) {
            if (out.size >= limit) return
            val name = child.name ?: continue
            val rel = if (prefix.isEmpty()) name else "$prefix/$name"
            if (child.isDirectory) {
                if (name !in IGNORED_DIRS) {
                    searchSafRecursive(context, child, rel, query, out, limit)
                }
            } else {
                val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                if (ext in BINARY_EXTENSIONS || child.length() > 512_000L) continue
                runCatching {
                    context.contentResolver.openInputStream(child.uri)?.bufferedReader(Charsets.UTF_8)?.useLines { lines ->
                        var lineNo = 0
                        for (line in lines) {
                            lineNo++
                            if (line.contains(query, ignoreCase = true)) {
                                out.add("$rel:$lineNo: ${line.trim().take(160)}")
                                if (out.size >= limit) break
                            }
                        }
                    }
                }
            }
        }
    }

    private fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
    }
}
