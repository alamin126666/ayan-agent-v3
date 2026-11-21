package com.ayan.agent.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.util.Locale

data class ClaudeSkill(
    val id: String,
    val name: String,
    val category: String,
    val summary: String,
    val triggers: List<String>,
    val instructions: String,
    val source: String = "built-in"
)

data class ClaudeTodoItem(
    val id: String,
    val content: String,
    val status: String = "pending" // pending, in_progress, completed
)

data class WorkspaceClaudeContext(
    val claudeMd: String? = null,
    val claudeMdSource: String? = null,
    val workspaceSkills: List<ClaudeSkill> = emptyList()
)

object ClaudeCodeSkills {

    /**
     * Built-in open-source Claude Code & anthropics/skills workflows bundled directly in the app.
     * Supports progressive disclosure: compact index always present, matched skills auto-expanded,
     * and any skill readable on demand via `read_skill`.
     */
    val builtInSkills: List<ClaudeSkill> = listOf(
        ClaudeSkill(
            id = "systematic-debugging",
            name = "Systematic Debugging",
            category = "Engineering",
            summary = "Root-cause investigation -> reproduce -> minimal surgical fix -> regression test.",
            triggers = listOf(
                "bug", "error", "crash", "fix", "fail", "exception", "stacktrace", "broken",
                "কাজ করছে না", "এরর", "ফিক্স", "ক্র্যাশ", "সমস্যা", "বাগ", "ল্যাগ"
            ),
            instructions = """
                1. NEVER guess fixes before reading the actual failing file and stacktrace.
                2. Reproduce or inspect via `read_file` / `search_files` / `run_command`.
                3. Trace the data flow backward to find the root cause (not just the symptom).
                4. Apply the smallest targeted fix via `edit_file` (preferred over rewriting entire files).
                5. Re-run tests or build command via `run_command` to prove the fix works with zero regressions.
            """.trimIndent()
        ),
        ClaudeSkill(
            id = "feature-architect",
            name = "Feature Architect",
            category = "Engineering",
            summary = "Explore codebase via glob/grep, track tasks with todo_write, implement cleanly, verify.",
            triggers = listOf(
                "build", "create", "implement", "feature", "add", "develop", "app", "screen", "api",
                "বানাও", "তৈরি", "অ্যাড", "ফিচার", "নতুন", "ডিজাইন"
            ),
            instructions = """
                1. Start with `glob_files` / `list_files` and `search_files` to understand existing architecture & conventions.
                2. For multi-file tasks, call `todo_write` to create a concrete checklist (max 1 `in_progress` at a time).
                3. Read target files completely before modifying; prefer `edit_file` for existing files and `write_file` for new files.
                4. Keep code modular, typed, and aligned with existing project conventions (or `CLAUDE.md` if present).
                5. Mark each todo completed as you finish and run verification (build/lint/test) before summarizing.
            """.trimIndent()
        ),
        ClaudeSkill(
            id = "code-review-security",
            name = "Code Review & Security",
            category = "Quality",
            summary = "Audits files for injection, leaked secrets, logic flaws, performance & concurrency bugs.",
            triggers = listOf(
                "review", "audit", "security", "vulnerability", "secret", "leak", "check code",
                "রিভিউ", "সিকিউরিটি", "অডিট", "চেক"
            ),
            instructions = """
                1. Read every file under review before commenting—never invent line numbers or symbols.
                2. Check OWASP issues: SQL/command injection, XSS, path traversal, hardcoded API keys/tokens, insecure CORS.
                3. Check correctness & performance: null-safety, race conditions, main-thread I/O, O(N^2) loops, unclosed streams.
                4. Report findings grouped by Severity (Critical / High / Medium / Low) with exact `file:line` references and concrete fixes.
            """.trimIndent()
        ),
        ClaudeSkill(
            id = "tdd-test-runner",
            name = "TDD & Test Runner",
            category = "Testing",
            summary = "Detects test runner (pytest/npm/gradle/phpunit), runs tests, and iterates until green.",
            triggers = listOf(
                "test", "pytest", "jest", "vitest", "junit", "gradle", "phpunit", "unit test",
                "টেস্ট", "যাচাই"
            ),
            instructions = """
                1. Detect the project's test framework from config files (`package.json`, `build.gradle*`, `pyproject.toml`, `composer.json`).
                2. Run existing tests first via `run_command` to establish a baseline.
                3. Write focused tests covering edge cases and failure modes alongside implementation.
                4. Fix failures one by one with `edit_file` and re-run until the suite passes cleanly.
            """.trimIndent()
        ),
        ClaudeSkill(
            id = "refactor-clean",
            name = "Clean Refactoring",
            category = "Engineering",
            summary = "Safe symbol search, modular extraction, dead-code removal via surgical edit_file.",
            triggers = listOf(
                "refactor", "clean", "rename", "split", "modular", "optimize", "lag", "smooth",
                "রিফ্যাক্টর", "অপটিমাইজ", "ল্যাগ", "ক্লিন"
            ),
            instructions = """
                1. Use `search_files` to find ALL references to a symbol before renaming or moving it.
                2. Break oversized modules into cohesive helper functions/files without changing external contracts unless asked.
                3. Apply surgical `edit_file` patches cleanly across call sites.
                4. Verify compilation/tests after refactoring.
            """.trimIndent()
        ),
        ClaudeSkill(
            id = "git-workflow",
            name = "Git Workflow",
            category = "DevOps",
            summary = "Inspect git status, diffs, history, branches and stage/commit safely.",
            triggers = listOf(
                "git", "commit", "diff", "branch", "merge", "status", "pr", "changelog",
                "গিট", "কমিট"
            ),
            instructions = """
                1. Inspect repository state first with `git status --short` and `git diff` via `run_command`.
                2. Never run destructive git commands (`reset --hard`, `push --force`, `clean -fd`) unless explicitly instructed.
                3. Write clear conventional commit messages explaining *why* changes were made.
            """.trimIndent()
        ),
        ClaudeSkill(
            id = "claude-design-system",
            name = "Claude Design & Visual Polish",
            category = "Design",
            summary = "Distinctive editorial/studio UI architecture, warm cohesive palettes, micro-interactions & zero AI-slop.",
            triggers = listOf(
                "design", "theme", "color", "palette", "typography", "animation", "redesign", "aesthetic",
                "claude", "ডিজাইন", "থিম", "কালার", "সুন্দর", "মডার্ন", "অ্যানিমেশন"
            ),
            instructions = """
                1. Establish an intentional design direction (distinct typography, coherent surface hierarchy, warm/crisp accent discipline, balanced whitespace) rather than generic boilerplate cards.
                2. Craft responsive layouts across mobile, tablet, and desktop breakpoints with accessible touch targets (>=48dp / 44px) and clean dark/light theme tokens.
                3. Keep animations lightweight and hardware-accelerated; avoid heavy shadow/blur layers that cause scroll lag on mid-range phones.
                4. Verify rendered HTML/CSS/Compose UI files for syntax errors, responsive overflow, and contrast before finishing.
            """.trimIndent()
        ),
        ClaudeSkill(
            id = "frontend-ui-craft",
            name = "Frontend & UI Craft",
            category = "Design",
            summary = "Modern responsive HTML/CSS/React/Compose UI with clean spacing, states, and accessibility.",
            triggers = listOf(
                "ui", "ux", "html", "css", "react", "tailwind", "compose", "page", "dashboard", "responsive",
                "ডিজাইন", "পেজ", "ওয়েবসাইট", "বাটন", "কার্ড", "লেআউট"
            ),
            instructions = """
                1. Inspect existing design tokens, CSS/theme files, and typography before editing.
                2. Maintain balanced 8dp/4px spacing, readable contrast, clear visual hierarchy, and mobile-first responsiveness.
                3. Include hover/focus/active states, empty/loading states, and clean dark/light theme support.
                4. Avoid bloated nested wrappers or heavy shadows that cause mobile scroll jank.
            """.trimIndent()
        ),
        ClaudeSkill(
            id = "backend-api-builder",
            name = "Backend & API Builder",
            category = "Backend",
            summary = "REST/JSON API endpoints, input validation, auth middleware, DB queries & .env hygiene.",
            triggers = listOf(
                "server", "backend", "endpoint", "route", "express", "fastapi", "flask", "laravel", "sql", "database",
                "সার্ভার", "ব্যাকএন্ড", "ডাটাবেজ", "এপিআই"
            ),
            instructions = """
                1. Validate all request inputs, return consistent JSON structures, and use proper HTTP status codes (400/401/403/404/500).
                2. Never hardcode secrets or API keys; read from environment variables and document placeholders in `.env.example`.
                3. Use parameterized DB queries and proper error logging without leaking stacktraces in production responses.
            """.trimIndent()
        ),
        ClaudeSkill(
            id = "academy-guide",
            name = "Claude Academy Guide",
            category = "Learning (anthropics/skills)",
            summary = "Recommends official Claude Academy courses, tutorials & guides for Claude features, MCP, skills & connectors.",
            triggers = listOf("academy", "how do i use claude", "claude course", "tutorial", "onboarding", "learn claude", "টিউটোরিয়াল"),
            instructions = """
                1. Use when user asks how to use Claude features (Projects, Artifacts, Skills, MCP, Connectors) or asks for training/tutorials.
                2. Call `read_skill` on `academy-guide` before recommending courses so recommendations strictly match documented Academy content.
                3. Never invent course titles or URLs; compose with docs-grounded explanations.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "algorithmic-art",
            name = "Algorithmic Art (p5.js)",
            category = "Design (anthropics/skills)",
            summary = "Creates generative/algorithmic p5.js art with seeded randomness, flow fields, particle systems & interactive params.",
            triggers = listOf("algorithmic art", "generative art", "p5.js", "p5js", "flow field", "particle", "fractal", "জেনারেটিভ আর্ট"),
            instructions = """
                1. Call `read_skill` on `algorithmic-art` for the complete algorithmic philosophy & seeded p5.js viewer template (`templates/viewer.html`).
                2. Author an algorithmic philosophy first, then express it in self-contained seeded p5.js HTML/JS with interactive parameter controls.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "brand-guidelines",
            name = "Anthropic Brand Guidelines",
            category = "Design (anthropics/skills)",
            summary = "Applies Anthropic official brand colors (#141413, #faf9f5, #d97757, #6a9bcc, #788c5d) and Poppins/Lora typography.",
            triggers = listOf("anthropic brand", "brand guidelines", "brand color", "corporate palette", "ব্র্যান্ড কালার"),
            instructions = """
                1. Primary colors: Dark #141413, Light #faf9f5, Mid Gray #b0aea5, Light Gray #e8e6dc.
                2. Accents: Orange #d97757, Blue #6a9bcc, Green #788c5d. Typography: Poppins headings + Lora body.
                3. Call `read_skill("brand-guidelines")` for exact styling rules across slides, docs, and HTML artifacts.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "canvas-design",
            name = "Canvas Design (PNG / PDF)",
            category = "Design (anthropics/skills)",
            summary = "Creates museum-grade visual posters, infographics & PDF/PNG artworks using visual design philosophy.",
            triggers = listOf("poster", "artwork", "visual design", "canvas", "infographic", "flyer", "পোস্টার"),
            instructions = """
                1. Call `read_skill("canvas-design")` to follow the 2-step Visual Philosophy + Canvas execution workflow.
                2. Output crisp high-resolution `.png` or `.pdf` using Python PIL/ReportLab with minimal text, generous negative space, and cohesive visual hierarchy.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "claude-api",
            name = "Claude API & Anthropic SDK",
            category = "AI & MCP (anthropics/skills)",
            summary = "Official reference for Anthropic Claude SDKs, model IDs, streaming, tool use, MCP, prompt caching & token counting.",
            triggers = listOf("claude api", "anthropic sdk", "opus", "sonnet", "haiku", "prompt caching", "tool use", "claude-"),
            instructions = """
                1. Before editing LLM code mentioning Claude/Anthropic, call `read_skill("claude-api")` and read the language-specific guide (e.g., `python/SKILL.md`, `typescript/SKILL.md`, `java/SKILL.md`).
                2. Always inspect target files first for non-Anthropic provider markers; use official Anthropic SDKs rather than generic shims.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "discernment-nudge",
            name = "Discernment Nudge",
            category = "Quality (anthropics/skills)",
            summary = "Appends 2-3 targeted verification questions after high-stakes advice, projections, proposals, or estimates.",
            triggers = listOf("proposal", "projection", "estimate", "recommendation", "strategy", "pitch", "পরামর্শ", "প্রজেকশন"),
            instructions = """
                1. For high-stakes advice, estimates, or decision drafts (not code/casual chat), call `read_skill("discernment-nudge")` for boundaries.
                2. Append 2-3 brief, specific follow-up questions to probe assumptions and surface missing context.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "doc-coauthoring",
            name = "Doc Co-Authoring Workflow",
            category = "Documents (anthropics/skills)",
            summary = "3-stage structured co-authoring workflow (Context Gathering -> Refinement -> Reader Testing) for specs, PRDs & docs.",
            triggers = listOf("coauthor", "prd", "rfc", "tech spec", "technical spec", "decision doc", "documentation", "ডকুমেন্টেশন"),
            instructions = """
                1. Call `read_skill("doc-coauthoring")` when helping draft substantial specs, PRDs, RFCs, or proposals.
                2. Follow Stage 1 (Context Gathering), Stage 2 (Section-by-section refinement), and Stage 3 (Reader Testing).
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "docx",
            name = "Word Document (DOCX)",
            category = "Documents (anthropics/skills)",
            summary = "Create, inspect, edit, or format .docx / .dotx files via python-docx and bundled XML office tools.",
            triggers = listOf("docx", "dotx", "word doc", "word document", "ডকুমেন্ট", "ওয়ার্ড"),
            instructions = """
                1. Call `read_skill("docx")` for OOXML/python-docx creation, tracked changes, tables, headers, and bundled validation scripts.
                2. Verify generated `.docx` output programmatically via `run_command`.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "frontend-design",
            name = "Frontend Design (anthropics/skills)",
            category = "Design (anthropics/skills)",
            summary = "Distinctive, production-grade frontend design avoiding generic AI templates — bold typography, intentional color & motion.",
            triggers = listOf("frontend", "landing page", "web design", "hero section", "website design", "পোর্টফোলিও"),
            instructions = """
                1. Call `read_skill("frontend-design")` before authoring web UIs to establish a clear aesthetic direction, memorable typography, and cohesive CSS variables.
                2. Avoid generic purple-on-white boilerplate; prioritize responsive craft and crisp visual details.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "internal-comms",
            name = "Internal Communications",
            category = "Documents (anthropics/skills)",
            summary = "Drafts 3P status updates, leadership newsletters, FAQ docs & incident reports using structured templates.",
            triggers = listOf("3p update", "status report", "newsletter", "incident report", "internal comms", "faq", "রিপোর্ট"),
            instructions = """
                1. Call `read_skill("internal-comms")` and match the request against `examples/` (3P updates, company newsletter, FAQ answers, general comms).
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "mcp-builder",
            name = "MCP Server Builder",
            category = "AI & MCP (anthropics/skills)",
            summary = "Design & build high-quality Model Context Protocol (MCP) servers in TypeScript/FastMCP or Python with tool schemas & evals.",
            triggers = listOf("mcp", "model context protocol", "fastmcp", "mcp server", "mcp tool"),
            instructions = """
                1. Call `read_skill("mcp-builder")` and read companion references (`reference/mcp_best_practices.md`, `node_mcp_server.md`, `python_mcp_server.md`).
                2. Design clean tool schemas, pagination, actionable errors, and automated evaluation suites.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "pdf",
            name = "PDF Processor",
            category = "Documents (anthropics/skills)",
            summary = "Read, extract text/tables, fill forms, merge, split, rotate, OCR, or generate PDFs using pypdf/pdfplumber/reportlab.",
            triggers = listOf("pdf", "pdf-processor", "পিডিএফ"),
            instructions = """
                1. Call `read_skill("pdf")` (plus `FORMS.md` for fillable forms or `REFERENCE.md` for advanced pypdfium2/qpdf commands).
                2. Verify generated PDF page count, text extraction, and non-zero file size via `run_command`.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "pptx",
            name = "Presentation (PPTX)",
            category = "Documents (anthropics/skills)",
            summary = "Create, edit, or extract .pptx / .potx slide decks with crisp 16:9 layouts, charts, tables & visual checks.",
            triggers = listOf("pptx", "potx", "pptx-presentation", "powerpoint", "slides", "presentation", "স্লাইড", "প্রেজেন্টেশন"),
            instructions = """
                1. Call `read_skill("pptx")` (and `editing.md` / `pptxgenjs.md` as needed) for bundled slide thumbnail/XML scripts and layout rules.
                2. Keep slides crisp (max 4-5 concise bullets, generous margins, strong visual hierarchy) and verify slide counts programmatically.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "skill-creator",
            name = "Claude Skill Creator",
            category = "Meta (anthropics/skills)",
            summary = "Create, improve, benchmark & evaluate `.claude/skills/<name>/SKILL.md` files and bundled scripts/references.",
            triggers = listOf("skill", "SKILL.md", ".claude/skills", "CLAUDE.md", "স্কেল", "স্কিল"),
            instructions = """
                1. Call `read_skill("skill-creator")` for full skill authoring, progressive disclosure, eval prompts, and grading workflows.
                2. Create workspace skills under `.claude/skills/<kebab-case-name>/SKILL.md` with clean YAML frontmatter (`name`, `description`).
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "slack-gif-creator",
            name = "Slack GIF Creator",
            category = "Design (anthropics/skills)",
            summary = "Creates optimized animated GIFs for Slack (<=128x128 emoji or 480x480 message, <2MB) with Pillow helpers.",
            triggers = listOf("gif", "slack gif", "animated gif", "emoji animation", "জিআইএফ"),
            instructions = """
                1. Call `read_skill("slack-gif-creator")` to access `core/gif_builder.py`, `core/validators.py`, and easing/frame optimization utilities.
                2. Validate final GIF size and dimensions cleanly.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "theme-factory",
            name = "Theme Factory (10 Themes)",
            category = "Design (anthropics/skills)",
            summary = "10 curated color + font themes (Ocean Depths, Sunset Boulevard, Midnight Galaxy, Tech Innovation, etc.) for artifacts.",
            triggers = listOf("theme factory", "color theme", "apply theme", "slide theme", "থিম"),
            instructions = """
                1. Call `read_skill("theme-factory")` to pick from the 10 curated themes under `themes/*.md` (colors, hex codes, fonts, mood) and apply consistently.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "web-artifacts-builder",
            name = "Web Artifacts Builder",
            category = "Engineering (anthropics/skills)",
            summary = "Builds rich multi-component React + Tailwind + shadcn/ui web artifacts bundled into a single standalone HTML file.",
            triggers = listOf("web artifact", "shadcn", "single html", "vite bundle", "parcel", "ওয়েব আর্টিফ্যাক্ট"),
            instructions = """
                1. Call `read_skill("web-artifacts-builder")` to use `scripts/init-artifact.sh` and `scripts/bundle-artifact.sh` for React + Tailwind + shadcn/ui single-file bundling.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "webapp-testing",
            name = "Webapp Testing (Playwright)",
            category = "Testing (anthropics/skills)",
            summary = "Automated local web app verification using Playwright — server lifecycle, DOM inspection, screenshots & console logs.",
            triggers = listOf("playwright", "webapp test", "browser test", "e2e", "screenshot test", "ব্রাউজার টেস্ট"),
            instructions = """
                1. Call `read_skill("webapp-testing")` for `scripts/with_server.py` and reconnaissance-then-action Playwright testing patterns.
            """.trimIndent(),
            source = "anthropics/skills"
        ),
        ClaudeSkill(
            id = "xlsx",
            name = "Spreadsheet (XLSX / CSV)",
            category = "Documents (anthropics/skills)",
            summary = "Create, analyze, format & recalculate Excel (.xlsx/.xlsm/.csv/.tsv) workbooks with live formulas via openpyxl/pandas.",
            triggers = listOf("xlsx", "xlsx-spreadsheet", "excel", "csv", "tsv", "spreadsheet", "sheet", "এক্সেল"),
            instructions = """
                1. Call `read_skill("xlsx")` for formula preservation, financial modeling color/format standards, and `scripts/recalc.py`.
                2. Always use dynamic Excel formulas (`=SUM(...)`) instead of hardcoded calculated totals, then re-read to verify zero formula errors.
            """.trimIndent(),
            source = "anthropics/skills"
        )
    )

    private val LEGACY_SKILL_ALIASES = mapOf(
        "pdf-processor" to "pdf",
        "xlsx-spreadsheet" to "xlsx",
        "docx-document" to "docx",
        "pptx-presentation" to "pptx"
    )

    fun canonicalSkillId(nameOrId: String): String {
        val clean = nameOrId.trim().lowercase(Locale.US)
        return LEGACY_SKILL_ALIASES[clean] ?: clean
    }

    fun allAvailableSkills(workspaceSkills: List<ClaudeSkill> = emptyList()): List<ClaudeSkill> {
        if (workspaceSkills.isEmpty()) return builtInSkills
        val wsById = workspaceSkills.associateBy { it.id.lowercase(Locale.US) }
        val merged = builtInSkills.map { builtIn ->
            wsById[builtIn.id.lowercase(Locale.US)] ?: builtIn
        }.toMutableList()
        val existingIds = merged.map { it.id.lowercase(Locale.US) }.toSet()
        workspaceSkills.forEach { ws ->
            if (ws.id.lowercase(Locale.US) !in existingIds) {
                merged.add(ws)
            }
        }
        return merged
    }

    fun findSkillByName(name: String, workspaceSkills: List<ClaudeSkill> = emptyList()): ClaudeSkill? {
        val rawClean = name.trim().lowercase(Locale.US)
        if (rawClean.isEmpty()) return null
        val clean = canonicalSkillId(rawClean)
        val all = allAvailableSkills(workspaceSkills)
        return all.firstOrNull {
            it.id.lowercase(Locale.US) == clean ||
                it.id.lowercase(Locale.US) == rawClean ||
                it.name.lowercase(Locale.US) == rawClean
        } ?: all.firstOrNull {
            it.id.lowercase(Locale.US).contains(clean) || it.name.lowercase(Locale.US).contains(rawClean)
        }
    }

    /**
     * Progressive disclosure matcher: picks up to [maxMatched] skills whose triggers match
     * the latest user prompt (plus always includes workspace custom skills if prompt touches project work).
     */
    fun matchSkillsForPrompt(
        prompt: String,
        allSkills: List<ClaudeSkill>,
        maxMatched: Int = 3
    ): List<ClaudeSkill> {
        val clean = prompt.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return emptyList()

        val scored = allSkills.mapNotNull { skill ->
            var score = 0
            if (clean.contains(skill.id.lowercase(Locale.US)) || clean.contains(skill.name.lowercase(Locale.US))) {
                score += 10
            }
            if (skill.source != "built-in") {
                score += 3
            }
            for (trig in skill.triggers) {
                val t = trig.lowercase(Locale.US)
                if (t.isNotBlank() && clean.contains(t)) {
                    score += if (t.length >= 5) 4 else 2
                }
            }
            if (score > 0) skill to score else null
        }.sortedByDescending { it.second }

        return scored.take(maxMatched).map { it.first }
    }

    /**
     * Parses YAML frontmatter (`name`, `description`) and markdown body from a standard `SKILL.md`.
     */
    fun parseSkillMarkdown(skillId: String, rawMarkdown: String, source: String = "workspace"): ClaudeSkill {
        val trimmed = rawMarkdown.trim()
        var parsedName = skillId
        var parsedDesc = ""
        var body = trimmed

        if (trimmed.startsWith("---")) {
            val endMarker = trimmed.indexOf("\n---", startIndex = 3)
            if (endMarker > 3) {
                val frontmatter = trimmed.substring(3, endMarker)
                body = trimmed.substring(endMarker + 4).trim()
                frontmatter.lines().forEach { rawLine ->
                    val colon = rawLine.indexOf(':')
                    if (colon > 0) {
                        val key = rawLine.substring(0, colon).trim().lowercase(Locale.US)
                        val value = rawLine.substring(colon + 1).trim().trim('"', '\'')
                        when (key) {
                            "name" -> if (value.isNotBlank()) parsedName = value
                            "description" -> if (value.isNotBlank()) parsedDesc = value
                        }
                    }
                }
            }
        }

        val summaryText = parsedDesc.ifBlank {
            body.lineSequence().firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.take(120)
                ?: "Workspace skill instructions"
        }
        val triggers = (parsedName.split('-', '_', ' ') + parsedDesc.split(' '))
            .map { it.trim(',', '.', ':', ';', '"', '\'').lowercase(Locale.US) }
            .filter { it.length >= 3 }
            .distinct()
            .take(12)

        return ClaudeSkill(
            id = skillId,
            name = parsedName,
            category = "Workspace Skill",
            summary = summaryText,
            triggers = triggers,
            instructions = body.take(2800),
            source = source
        )
    }

    /**
     * Automatically loads `CLAUDE.md` / `.claude/CLAUDE.md` / `AGENTS.md` and any
     * `.claude/skills/<name>/SKILL.md` files from the active project workspace (zero manual import).
     */
    fun loadWorkspaceContext(
        context: Context,
        folderPath: String?,
        folderUri: String?
    ): WorkspaceClaudeContext {
        if (!folderPath.isNullOrBlank()) {
            val root = File(folderPath)
            if (!root.exists() || !root.isDirectory) return WorkspaceClaudeContext()

            val claudeMdFile = listOf(
                File(root, "CLAUDE.md"),
                File(root, ".claude/CLAUDE.md"),
                File(root, "AGENTS.md")
            ).firstOrNull { it.exists() && it.isFile && it.canRead() }

            val claudeMd = claudeMdFile?.let {
                runCatching { it.readText(Charsets.UTF_8).take(4500) }.getOrNull()
            }
            val claudeSource = claudeMdFile?.let {
                runCatching { it.relativeTo(root).path }.getOrNull() ?: it.name
            }

            val wsSkills = mutableListOf<ClaudeSkill>()
            val skillRoots = listOf(
                File(root, ".claude/skills"),
                File(root, ".agents/skills")
            )
            for (skillRoot in skillRoots) {
                if (!skillRoot.exists() || !skillRoot.isDirectory) continue
                val subDirs = runCatching { skillRoot.listFiles() }.getOrNull().orEmpty()
                for (dir in subDirs) {
                    if (!dir.isDirectory) continue
                    val skillMd = File(dir, "SKILL.md")
                    if (skillMd.exists() && skillMd.isFile && skillMd.canRead()) {
                        val content = runCatching { skillMd.readText(Charsets.UTF_8) }.getOrNull()
                        if (!content.isNullOrBlank()) {
                            wsSkills.add(
                                parseSkillMarkdown(
                                    skillId = dir.name,
                                    rawMarkdown = content,
                                    source = "${skillRoot.parentFile?.name}/${skillRoot.name}/${dir.name}"
                                )
                            )
                        }
                    }
                    if (wsSkills.size >= 20) break
                }
            }

            return WorkspaceClaudeContext(
                claudeMd = claudeMd,
                claudeMdSource = claudeSource,
                workspaceSkills = wsSkills
            )
        } else if (!folderUri.isNullOrBlank()) {
            val rootDoc = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(folderUri)) }.getOrNull()
                ?: return WorkspaceClaudeContext()
            val claudeDoc = rootDoc.findFile("CLAUDE.md")?.takeIf { it.isFile }
                ?: rootDoc.findFile(".claude")?.findFile("CLAUDE.md")?.takeIf { it.isFile }
                ?: rootDoc.findFile("AGENTS.md")?.takeIf { it.isFile }
            val claudeMd = claudeDoc?.let { doc ->
                runCatching {
                    context.contentResolver.openInputStream(doc.uri)?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText().take(4500) }
                }.getOrNull()
            }
            val wsSkills = mutableListOf<ClaudeSkill>()
            val skillsDir = rootDoc.findFile(".claude")?.findFile("skills")
            if (skillsDir != null && skillsDir.isDirectory) {
                skillsDir.listFiles().filter { it.isDirectory }.take(15).forEach { dir ->
                    val skillDoc = dir.findFile("SKILL.md")?.takeIf { it.isFile }
                    if (skillDoc != null) {
                        val raw = runCatching {
                            context.contentResolver.openInputStream(skillDoc.uri)?.bufferedReader(Charsets.UTF_8)
                                ?.use { it.readText() }
                        }.getOrNull()
                        if (!raw.isNullOrBlank()) {
                            wsSkills.add(
                                parseSkillMarkdown(
                                    skillId = dir.name ?: "skill",
                                    rawMarkdown = raw,
                                    source = ".claude/skills/${dir.name}"
                                )
                            )
                        }
                    }
                }
            }
            return WorkspaceClaudeContext(
                claudeMd = claudeMd,
                claudeMdSource = claudeDoc?.name,
                workspaceSkills = wsSkills
            )
        }
        return WorkspaceClaudeContext()
    }

    fun isExplicitCasualOrIdentityPrompt(prompt: String): Boolean {
        val lower = prompt.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return false
        val casualPatterns = setOf(
            "hi", "hii", "hello", "hey", "helo", "yo", "hola", "salam", "assalamualaikum",
            "assalamu alaikum", "good morning", "good afternoon", "good evening", "good night",
            "how are you", "who are you", "what are you", "thanks", "thank you", "ok", "okay",
            "cool", "nice", "bye", "goodbye",
            "হাই", "হ্যালো", "হ্যালো!", "সালাম", "আসসালামু আলাইকুম", "কেমন আছো", "কেমন আছেন",
            "কি অবস্থা", "কী অবস্থা", "ধন্যবাদ", "থ্যাংকস", "ওকে", "ঠিক আছে", "ভালো", "গুড মর্নিং",
            "গুড নাইট", "তুমি কে", "আপনি কে"
        )
        val strippedPunct = lower.trimEnd('?', '!', '.', ',', '।')
        if (strippedPunct in casualPatterns) return true

        val greetingPrefixes = listOf(
            "hi ", "hi,", "hi!", "hello ", "hello,", "hello!", "hey ", "hey,", "hey!",
            "হাই ", "হাই,", "হ্যালো ", "হ্যালো,", "সালাম ", "আসসালামু আলাইকুম "
        )
        val casualBodyMarkers = listOf(
            "how are you", "how r u", "what's up", "whats up", "good morning", "good night",
            "কেমন আছো", "কেমন আছেন", "কি অবস্থা", "কী অবস্থা", "ভালো আছো", "ভালো আছেন"
        )
        if (greetingPrefixes.any { lower.startsWith(it) } &&
            casualBodyMarkers.any { lower.contains(it) } &&
            lower.split(Regex("\\s+")).size <= 9
        ) {
            return true
        }

        return isAgentInfoPrompt(lower)
    }

    fun isAgentInfoPrompt(prompt: String): Boolean {
        val lower = prompt.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return false
        val identityAndAgentInfoKeywords = listOf(
            "কার আন্ডারে", "কোন অ্যাপ", "কার অধীনে", "who do you work", "which app", "under whom",
            "your name", "তোমার নাম", "আপনার নাম", "which model", "কোন মডেল", "কোন কোম্পানি",
            "about you", "about your", "about ayan", "about this agent", "about the agent",
            "what can you do", "how do you work", "how does ayan", "how does this app", "your capabilities", "your features",
            "তোমার সম্পর্কে", "আপনার সম্পর্কে", "এজেন্ট সম্পর্কে", "এজেন্টের বিষয়ে", "এজেন্টের বিষয়ে",
            "এআই এজেন্ট সম্পর্কে", "এআই এজেন্টের বিষয়ে", "এআই এজেন্টের বিষয়ে", "এআই এজেন্ট কী",
            "আয়ান এজেন্ট কী", "আয়ান এজেন্ট কী", "এই অ্যাপ কী", "এই অ্যাপের কাজ", "এই অ্যাপ সম্পর্কে",
            "কী কী করতে পারো", "কি কি করতে পারো", "কীভাবে কাজ করো", "কিভাবে কাজ করো",
            "কীভাবে কাজ করে", "কিভাবে কাজ করে", "কীভাবে চলে", "কিভাবে চলে",
            "তুমি কে", "আপনি কে", "who are you", "what are you",
            "dev info", "developer info", "dev credit", "developer credit", "your dev", "your developer",
            "about developer", "about the developer", "about creator", "your creator", "your owner", "your maker",
            "who made you", "who built you", "who created you", "who developed you", "who owns you",
            "developer", "dev by", "bd alamin", "bdalamin", "alamin", "bdalaminhacker",
            "ke baniyase", "ke baniase", "ke baniyeche", "ke banaiyeche", "ke banayeche",
            "ke banaisilo", "ke banailo", "ke toiri", "kar toiri", "tomake ke", "tumake ke", "apnake ke",
            "owner ke", "malik ke", "developer ke", "dev ke",
            "কে বানিয়েছে", "কে বানিয়েছে", "কে তৈরি করেছে", "কে বানালো", "তোমাকে কে", "আপনাকে কে",
            "ডেভেলপার", "মালিক", "কার তৈরি", "কার বানানো"
        )
        return identityAndAgentInfoKeywords.any { lower.contains(it) }
    }

    /**
     * Step 2 (Understand Intent): classifies user prompt into CASUAL_CHAT, AGENT_INFO, or CODING_TASK.
     * Casual greetings and agent-capability or developer-info questions are routed to fast direct reply
     * without heavy thinking or Termux/skill overhead; engineering/coding/file/command tasks run the full 10-step loop.
     */
    fun classifyPromptIntent(
        prompt: String,
        hasAttachments: Boolean = false,
        hasResumeMemory: Boolean = false
    ): AgentIntent {
        val trimmed = prompt.trim()
        val lower = trimmed.lowercase(Locale.US)

        if (hasAttachments || hasResumeMemory) {
            return if (trimmed.isNotEmpty() && isExplicitCasualOrIdentityPrompt(trimmed) && !hasAttachments) {
                if (isAgentInfoPrompt(lower)) AgentIntent.AGENT_INFO else AgentIntent.CASUAL_CHAT
            } else {
                AgentIntent.CODING_TASK
            }
        }
        if (trimmed.isEmpty()) return AgentIntent.CASUAL_CHAT

        // Strong coding/engineering indicators always route to CODING_TASK
        val strongCodeIndicators = listOf(
            "code", "file", "folder", "project", "repo", "build", "create", "make", "write", "edit",
            "update", "fix", "debug", "bug", "error", "crash", "lag", "optimize", "refactor", "test",
            "compile", "gradle", "kotlin", "java", "python", "node", "npm", "pnpm", "yarn", "pip",
            "pkg", "apt", "composer", "cargo", "php", "html", "css", "react", "flutter", "android",
            "api", "endpoint", "database", "sql", "firebase", "git", "github", "repo", "repository", "pull request", "issue", "commit", "diff", "deploy",
            "server", "terminal", "termux", "shell", "command", "script", "install", "setup",
            "configure", "run", "execute", "start", "check", "scan", "search", "grep", "glob",
            "open", "read", "list", "show", "delete", "remove", "rename", "move", "copy", "clone",
            "design", "ui", "ux", "layout", "screen", "button", "card", "navbar", "website", "web",
            "app ", "feature", "plan", "todo", "audit", "review", "security", "pdf", "xlsx", "excel",
            "csv", "docx", "word", "pptx", "slide", "skill", "claude.md", "continue", "proceed",
            ".kt", ".java", ".py", ".js", ".ts", ".tsx", ".jsx", ".html", ".css", ".json", ".xml",
            ".md", ".sh", ".gradle", "```", "\\",
            "কোড", "ফাইল", "ফোল্ডার", "প্রজেক্ট", "গিটহাব", "রিপো", "রিপোজিটরি", "বানাও", "বানিয়ে", "তৈরি", "লিখো", "লেখো", "এডিট", "আপডেট",
            "ফিক্স", "ঠিক কর", "বাগ", "এরর", "সমস্যা", "ক্র্যাশ", "ল্যাগ", "অপটিমাইজ", "রিফ্যাক্টর",
            "টেস্ট", "চেক", "যাচাই", "রিভিউ", "অডিট", "ডিজাইন", "অ্যাপ", "ওয়েবসাইট", "ওয়েবসাইট",
            "সার্ভার", "ডাটাবেজ", "এপিআই", "টার্মিনাল", "টার্মাক্স", "কমান্ড", "ইনস্টল", "স্ক্রিপ্ট",
            "প্ল্যান", "পরিকল্পনা", "স্কিল", "স্কেল", "পিডিএফ", "এক্সেল", "স্লাইড", "ডকুমেন্ট",
            "বানিয়ে দাও", "করে দাও", "দেখো", "পড়ো", "পড়ো", "খোঁজো", "খুঁজে বের", "চালিয়ে",
            "চালাও", "চালু", "কী হলো", "কি হলো", "হলো না", "হচ্ছে না", "করো", "দাও", "খোলো",
            "bana", "banai", "banaw", "toiri", "kor", "koro", "dekho", "likho", "thak",
            "chalao", "chalu", "hoilo", "holo", "hocche", "keno", "tarpor", "lagao"
        )

        val hasRealSlashPath = Regex("""(?:^|\s)/[a-z0-9._-]+|[a-z0-9._-]+/[a-z0-9._-]+\.(?:kt|java|py|js|ts|tsx|jsx|html|css|json|xml|md|sh|php|gradle)""")
            .containsMatchIn(lower)
        val passiveTokensForInfoPrompt = setOf(
            "app ", "অ্যাপ", "android", "তৈরি", "toiri", "show", "open", "info", "দাও", "create", "make"
        )
        val hasExplicitMutationOrToolAction = hasRealSlashPath || strongCodeIndicators.any { indicator ->
            indicator !in passiveTokensForInfoPrompt && lower.contains(indicator)
        }
        val hasStrongCodeAction = hasRealSlashPath || strongCodeIndicators.any { lower.contains(it) }

        if (isAgentInfoPrompt(lower) && !hasExplicitMutationOrToolAction) {
            return AgentIntent.AGENT_INFO
        }
        if (isExplicitCasualOrIdentityPrompt(trimmed) && !hasStrongCodeAction) {
            return if (isAgentInfoPrompt(lower)) AgentIntent.AGENT_INFO else AgentIntent.CASUAL_CHAT
        }

        if (hasStrongCodeAction) return AgentIntent.CODING_TASK

        if (isAgentInfoPrompt(lower)) return AgentIntent.AGENT_INFO
        if (isExplicitCasualOrIdentityPrompt(trimmed)) return AgentIntent.CASUAL_CHAT

        // Longer multi-word requests that aren't greetings or agent-info questions are treated as real tasks
        val strippedPunct = lower.trimEnd('?', '!', '.', ',', '।')
        val wordCount = strippedPunct.split(Regex("\\s+")).count { it.isNotBlank() }
        return if (wordCount >= 5) AgentIntent.CODING_TASK else AgentIntent.CASUAL_CHAT
    }

    /**
     * Classifies whether a user prompt represents a substantive/professional task
     * (coding, file editing, Termux commands, design, debugging, planning, testing, documents)
     * vs. casual greeting, small-talk, or identity/agent-info question.
     */
    fun isSubstantiveTaskPrompt(
        prompt: String,
        hasAttachments: Boolean = false,
        hasResumeMemory: Boolean = false
    ): Boolean = classifyPromptIntent(prompt, hasAttachments, hasResumeMemory) == AgentIntent.CODING_TASK

    /**
     * Compiles a concise full-coverage digest of ALL bundled Claude Code, anthropics/skills,
     * and Workspace skills so they can be cached cleanly in session AgentMemory without overflowing context.
     * Full `SKILL.md` and companion scripts/docs are loaded on demand via `read_skill`.
     */
    fun buildAllSkillsMemoryDigest(allSkills: List<ClaudeSkill>): String = buildString {
        appendLine("Tip: Call `read_skill(skill_name)` before executing any specialized domain task to load the full SKILL.md & companion script paths.")
        allSkills.forEach { sk ->
            appendLine("- **${sk.name}** (`${sk.id}`) [${sk.category}]: ${sk.summary}")
            if (sk.source != "built-in" && sk.source != "anthropics/skills") {
                appendLine(sk.instructions.take(600))
            }
        }
    }.trim()

    fun loadBundledSkillMarkdown(
        context: Context,
        skillId: String,
        subFile: String = "SKILL.md"
    ): String? {
        val canonical = canonicalSkillId(skillId)
        val cleanSub = subFile.trim().trim('/').replace('\\', '/')
        if (cleanSub.isEmpty() || cleanSub.contains("..")) return null
        val assetPath = "anthropics_skills/$canonical/$cleanSub"
        return runCatching {
            context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
    }

    fun listBundledSkillExtraFiles(context: Context, skillId: String, maxFiles: Int = 35): List<String> {
        val canonical = canonicalSkillId(skillId)
        val base = "anthropics_skills/$canonical"
        val out = mutableListOf<String>()
        fun walkAssets(relPrefix: String) {
            if (out.size >= maxFiles) return
            val fullPath = if (relPrefix.isEmpty()) base else "$base/$relPrefix"
            val entries = runCatching { context.assets.list(fullPath) }.getOrNull() ?: return
            for (entry in entries.sorted()) {
                if (out.size >= maxFiles) break
                val childRel = if (relPrefix.isEmpty()) entry else "$relPrefix/$entry"
                val subEntries = runCatching { context.assets.list("$base/$childRel") }.getOrNull()
                if (!subEntries.isNullOrEmpty()) {
                    walkAssets(childRel)
                } else if (childRel != "SKILL.md") {
                    out.add(childRel)
                }
            }
        }
        walkAssets("")
        return out
    }

    private fun copyAssetTreeToDir(context: Context, assetDir: String, targetDir: File) {
        val entries = runCatching { context.assets.list(assetDir) }.getOrNull() ?: return
        if (entries.isEmpty()) return
        targetDir.mkdirs()
        for (entry in entries) {
            val childAsset = "$assetDir/$entry"
            val sub = runCatching { context.assets.list(childAsset) }.getOrNull()
            if (!sub.isNullOrEmpty()) {
                copyAssetTreeToDir(context, childAsset, File(targetDir, entry))
            } else {
                val outFile = File(targetDir, entry)
                val bytes = runCatching {
                    context.assets.open(childAsset).use { it.readBytes() }
                }.getOrNull() ?: continue
                if (!outFile.exists() || outFile.length() != bytes.size.toLong()) {
                    outFile.writeBytes(bytes)
                }
            }
        }
    }

    /**
     * Materializes all active Claude Code & anthropics/skills as readable SKILL.md (and companion
     * scripts/references) inside the in-app Termux/runtime skills directory.
     */
    fun syncSkillsToAppCache(context: Context, allSkills: List<ClaudeSkill>): File? {
        return runCatching {
            val baseHome = if (TermuxBootstrap.isInstalled(context.filesDir)) {
                TermuxBootstrap.homeDir(context.filesDir)
            } else {
                context.filesDir
            }
            val skillsRoot = File(baseHome, ".ayan_agent/skills").apply { mkdirs() }
            val bundledAssetDirs = runCatching { context.assets.list("anthropics_skills")?.toSet() }.getOrNull().orEmpty()
            allSkills.forEach { sk ->
                val dir = File(skillsRoot, sk.id).apply { mkdirs() }
                if (sk.id in bundledAssetDirs) {
                    copyAssetTreeToDir(context, "anthropics_skills/${sk.id}", dir)
                } else {
                    val mdFile = File(dir, "SKILL.md")
                    val body = buildString {
                        appendLine("---")
                        appendLine("name: ${sk.name}")
                        appendLine("description: ${sk.summary}")
                        appendLine("category: ${sk.category}")
                        appendLine("source: ${sk.source}")
                        appendLine("---")
                        appendLine()
                        appendLine(sk.instructions)
                    }
                    if (!mdFile.exists() || mdFile.readText(Charsets.UTF_8) != body) {
                        mdFile.writeText(body, Charsets.UTF_8)
                    }
                }
            }
            skillsRoot
        }.getOrNull()
    }

    /**
     * Step 3 (Discover Skills): Reads matching SKILL.md entries directly from the Termux/App
     * Skill Repository so the agent and UI get verified skill instructions from disk.
     */
    fun readSkillsFromTermuxRepo(
        skillsRoot: File?,
        matchedSkills: List<ClaudeSkill>,
        fallbackSkills: List<ClaudeSkill>
    ): List<Pair<ClaudeSkill, String>> {
        val targets = matchedSkills.ifEmpty { fallbackSkills.take(3) }
        return targets.map { sk ->
            val diskFile = skillsRoot?.let { File(it, "${sk.id}/SKILL.md") }
            val content = if (diskFile != null && diskFile.exists() && diskFile.canRead()) {
                runCatching { diskFile.readText(Charsets.UTF_8) }.getOrNull() ?: sk.instructions
            } else {
                sk.instructions
            }
            sk to content
        }
    }

    /**
     * Identifies the real underlying AI model company while keeping Ayan Agent as the operating app.
     */
    fun resolveModelCompany(providerId: String, providerName: String, modelId: String): String {
        val m = modelId.trim().lowercase(Locale.US)
        val p = providerId.trim().lowercase(Locale.US)
        return when {
            m.contains("claude") || p == "anthropic" -> "Anthropic"
            m.contains("gemini") || m.contains("gemma") || p == "google" -> "Google"
            m.contains("gpt") || m.contains("o1") || m.contains("o3") || m.contains("o4") || p == "openai" -> "OpenAI"
            m.contains("deepseek") || p == "deepseek" -> "DeepSeek"
            m.contains("qwen") -> "Alibaba Cloud (Qwen)"
            m.contains("llama") -> "Meta"
            m.contains("mistral") || m.contains("mixtral") || m.contains("codestral") || p == "mistral" -> "Mistral AI"
            m.contains("grok") -> "xAI"
            p == "ollama" -> "Local Ollama"
            providerName.isNotBlank() -> providerName
            else -> "Configured AI Provider"
        }
    }
}
