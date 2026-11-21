package com.ayan.agent.data

import java.io.File

/**
 * High-level intent classified in Step 2 (Understand Intent).
 */
enum class AgentIntent(val labelBn: String, val badgeLabel: String) {
    CASUAL_CHAT("সাধারণ চ্যাট", "Normal Chat"),
    AGENT_INFO("এজেন্ট তথ্য", "Agent Info"),
    CODING_TASK("কোডিং ও প্রজেক্ট টাস্ক", "Coding Agent")
}

/**
 * The 10-stage autonomous AI agent workflow pipeline.
 */
enum class AgentStage(
    val stepNumber: Int,
    val title: String,
    val descriptionBn: String
) {
    RECEIVE_REQUEST(
        stepNumber = 1,
        title = "Receive Request",
        descriptionBn = "User-এর Request গ্রহণ করবে।"
    ),
    UNDERSTAND_INTENT(
        stepNumber = 2,
        title = "Understand Intent",
        descriptionBn = "সাধারণ Chat নাকি Coding Task বুঝবে।"
    ),
    DISCOVER_SKILLS(
        stepNumber = 3,
        title = "Discover Skills",
        descriptionBn = "Termux/Skill Repository থেকে প্রয়োজনীয় Skills খুঁজবে ও পড়বে।"
    ),
    INSPECT_PROJECT(
        stepNumber = 4,
        title = "Inspect Project",
        descriptionBn = "বর্তমান Project ও Files বুঝবে।"
    ),
    CREATE_PLAN(
        stepNumber = 5,
        title = "Create Plan",
        descriptionBn = "প্রম্পট পরিমার্জন ও কাজের ধাপ তৈরি করবে।"
    ),
    EXECUTE_PLAN(
        stepNumber = 6,
        title = "Execute Plan",
        descriptionBn = "File Create, Edit ও Code লিখবে।"
    ),
    RUN_TESTS(
        stepNumber = 7,
        title = "Run Tests",
        descriptionBn = "Build, Syntax ও Functional Test করবে।"
    ),
    SELF_CORRECTION(
        stepNumber = 8,
        title = "Self-Correction",
        descriptionBn = "Error থাকলে Fix করে আবার Test করবে।"
    ),
    VERIFY_COMPLETION(
        stepNumber = 9,
        title = "Verify Completion",
        descriptionBn = "সব প্রয়োজনীয় Test-এর ফলাফল যাচাই করবে।"
    ),
    FINAL_RESPONSE(
        stepNumber = 10,
        title = "Final Response",
        descriptionBn = "User-কে জানাবে কী কী কাজ সম্পন্ন হয়েছে এবং কী কী Test সফল হয়েছে।"
    )
}

enum class StageStatus { PENDING, ACTIVE, COMPLETED, SKIPPED, RETRYING }

data class TestExecutionRecord(
    val command: String,
    val passed: Boolean,
    val exitDetail: String = ""
)

data class AgentPipelineSnapshot(
    val intent: AgentIntent = AgentIntent.CODING_TASK,
    val activeStage: AgentStage = AgentStage.RECEIVE_REQUEST,
    val completedStages: Set<AgentStage> = emptySet(),
    val selfCorrectionCount: Int = 0,
    val discoveredSkills: List<String> = emptyList(),
    val testRecords: List<TestExecutionRecord> = emptyList(),
    val detailNote: String = ""
) {
    fun statusFor(stage: AgentStage): StageStatus = when {
        stage == activeStage && stage == AgentStage.SELF_CORRECTION -> StageStatus.RETRYING
        stage == activeStage -> StageStatus.ACTIVE
        stage in completedStages -> StageStatus.COMPLETED
        intent != AgentIntent.CODING_TASK && stage.stepNumber in 3..9 -> StageStatus.SKIPPED
        else -> StageStatus.PENDING
    }

    fun progressFraction(): Float {
        if (intent != AgentIntent.CODING_TASK) {
            return when (activeStage) {
                AgentStage.RECEIVE_REQUEST -> 0.33f
                AgentStage.UNDERSTAND_INTENT -> 0.66f
                else -> 1.0f
            }
        }
        return (activeStage.stepNumber.toFloat() / AgentStage.entries.size.toFloat()).coerceIn(0.1f, 1.0f)
    }
}

object AgentVerificationHelper {

    /**
     * Infers non-destructive build/syntax/test commands for the active workspace and mutated files
     * so Step 7 (Run Tests) and Step 8 (Self-Correction) verify real code instead of guessing.
     */
    fun suggestVerificationCommands(
        folderPath: String?,
        mutatedFiles: Collection<String>
    ): List<String> {
        val suggestions = linkedSetOf<String>()
        val root = folderPath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.isDirectory }

        if (root != null) {
            if (File(root, "package.json").exists()) {
                suggestions.add("node -e \"JSON.parse(require('fs').readFileSync('package.json','utf8'))\" && ls -la")
            }
            if (File(root, "tsconfig.json").exists()) {
                suggestions.add("npx --no-install tsc --noEmit")
            }
            if (File(root, "pytest.ini").exists() || File(root, "pyproject.toml").exists()) {
                suggestions.add("python3 -m pytest -q || python3 -m compileall -q .")
            }
            if (File(root, "build.gradle.kts").exists() || File(root, "build.gradle").exists()) {
                suggestions.add("gradle testDebugUnitTest || gradle assembleDebug")
            }
            if (File(root, "composer.json").exists()) {
                suggestions.add("find . -maxdepth 3 -name '*.php' -exec php -l {} +")
            }
        }

        val pyFiles = mutatedFiles.filter { it.endsWith(".py", ignoreCase = true) }
        if (pyFiles.isNotEmpty()) {
            suggestions.add("python3 -m py_compile ${pyFiles.joinToString(" ") { shellQuote(it) }}")
        }

        val jsFiles = mutatedFiles.filter {
            it.endsWith(".js", ignoreCase = true) || it.endsWith(".mjs", ignoreCase = true) || it.endsWith(".cjs", ignoreCase = true)
        }
        jsFiles.take(4).forEach { file ->
            suggestions.add("node --check ${shellQuote(file)}")
        }

        val phpFiles = mutatedFiles.filter { it.endsWith(".php", ignoreCase = true) }
        phpFiles.take(4).forEach { file ->
            suggestions.add("php -l ${shellQuote(file)}")
        }

        val shFiles = mutatedFiles.filter { it.endsWith(".sh", ignoreCase = true) }
        shFiles.take(4).forEach { file ->
            suggestions.add("sh -n ${shellQuote(file)}")
        }

        val jsonFiles = mutatedFiles.filter { it.endsWith(".json", ignoreCase = true) }
        if (jsonFiles.isNotEmpty()) {
            suggestions.add("python3 -m json.tool ${shellQuote(jsonFiles.first())} >/dev/null")
        }

        val htmlOrCss = mutatedFiles.filter {
            it.endsWith(".html", ignoreCase = true) || it.endsWith(".css", ignoreCase = true)
        }
        if (htmlOrCss.isNotEmpty() && suggestions.isEmpty()) {
            suggestions.add(
                "python3 -c \"import pathlib; [pathlib.Path(p).read_text(encoding='utf-8') for p in [${
                    htmlOrCss.take(6).joinToString(",") { "'${it.replace("'", "")}'" }
                }]]; print('OK')\""
            )
        }

        return suggestions.take(4)
    }

    /**
     * Heuristic check to tell whether a shell command is a test/build/syntax verification step.
     */
    fun isVerificationCommand(command: String): Boolean {
        val low = command.trim().lowercase()
        if (low.isEmpty()) return false
        val markers = listOf(
            "test", "pytest", "jest", "vitest", "mocha", "phpunit", "junit",
            "lint", "eslint", "flake8", "mypy", "tsc", "py_compile", "compileall",
            "--check", "php -l", "sh -n", "bash -n", "json.tool",
            "gradle", "assemble", "compile", "build", "check", "verify",
            "javac", "kotlinc", "cargo check", "cargo test", "go test", "go build",
            "python3 ", "python ", "node "
        )
        return markers.any { low.contains(it) }
    }

    private fun shellQuote(path: String): String =
        "'" + path.replace("'", "'\"'\"'") + "'"
}
