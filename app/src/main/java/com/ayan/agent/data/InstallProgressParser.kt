package com.ayan.agent.data

/**
 * Parsed progress snapshot for downloads and package installs across
 * Termux `apt`/`pkg`/`dpkg`, `pip`, `curl`, `wget`, and bootstrap fetch.
 */
data class ParsedProgress(
    val percent: Int,
    val fraction: Float,
    val sizeLabel: String? = null,
    val summary: String,
    val phase: Phase = Phase.DOWNLOAD
) {
    enum class Phase { DOWNLOAD, INSTALL }
}

/**
 * Parses and formats machine-readable (`APT::Status-Fd`) and terminal-style
 * progress lines containing percentages (`45%`) and data sizes (`MB` / `KB` / `B`).
 */
class InstallProgressTracker(
    private val minLogPercentStep: Int = 5,
    private val minLogIntervalMs: Long = 1200L
) {
    private var totalSizeLabel: String? = null
    private var lastPhase: ParsedProgress.Phase? = null
    private var lastLoggedPct: Int = -10
    private var lastLoggedAtMs: Long = 0L

    fun reset() {
        totalSizeLabel = null
        lastPhase = null
        lastLoggedPct = -10
        lastLoggedAtMs = 0L
    }

    /**
     * Inspects a single raw output line from a process or terminal.
     * Returns a [LineResult] with:
     * - [formattedLogLine]: line to append to UI/notification logs (or null if throttled raw noise)
     * - [progress]: parsed progress if the line carried percentage/size telemetry
     */
    fun processLine(rawLine: String, nowMs: Long = System.currentTimeMillis()): LineResult {
        val clean = stripAnsi(rawLine).trim()
        if (clean.isEmpty()) return LineResult(null, null)

        // Capture total download volume announced by apt:
        // "Need to get 30.4 MB of archives." or "Need to get 845 kB/30.4 MB of archives."
        NEED_TO_GET_REGEX.find(clean)?.let { m ->
            totalSizeLabel = normalizeSize(m.groupValues[1])
        }

        // 1. Machine-readable APT download progress: dlstatus:<idx>:<pct>:<desc>
        if (clean.startsWith("dlstatus:")) {
            val parts = clean.split(":", limit = 4)
            val pct = parts.getOrNull(2)?.toFloatOrNull()?.toInt()?.coerceIn(0, 100)
            if (pct != null) {
                val desc = parts.getOrNull(3).orEmpty().ifBlank { "ডাউনলোড হচ্ছে" }
                val sizeSuffix = totalSizeLabel?.let { " ($it)" }.orEmpty()
                val formatted = "⬇ ডাউনলোড: $pct%$sizeSuffix — $desc"
                val progress = ParsedProgress(
                    percent = pct,
                    fraction = (pct / 100f) * 0.70f,
                    sizeLabel = totalSizeLabel,
                    summary = formatted,
                    phase = ParsedProgress.Phase.DOWNLOAD
                )
                val emit = shouldEmitLog(ParsedProgress.Phase.DOWNLOAD, pct, nowMs)
                return LineResult(if (emit) formatted else null, progress)
            }
            return LineResult(null, null)
        }

        // 2. Machine-readable APT/dpkg install progress: pmstatus:<pkg>:<pct>:<desc>
        if (clean.startsWith("pmstatus:")) {
            val parts = clean.split(":", limit = 4)
            val pkg = parts.getOrNull(1).orEmpty()
            val pct = parts.getOrNull(2)?.toFloatOrNull()?.toInt()?.coerceIn(0, 100)
            if (pct != null) {
                val desc = parts.getOrNull(3).orEmpty()
                    .ifBlank { if (pkg.isNotBlank()) pkg else "প্যাকেজ ইনস্টল হচ্ছে" }
                val formatted = "⚙ ইনস্টল: $pct% — $desc"
                val progress = ParsedProgress(
                    percent = pct,
                    fraction = (0.70f + (pct / 100f) * 0.30f).coerceIn(0f, 1f),
                    sizeLabel = totalSizeLabel,
                    summary = formatted,
                    phase = ParsedProgress.Phase.INSTALL
                )
                val emit = shouldEmitLog(ParsedProgress.Phase.INSTALL, pct, nowMs)
                return LineResult(if (emit) formatted else null, progress)
            }
            return LineResult(null, null)
        }

        // Ignore secondary internal pmerror/pmconffile noise if prefixed cleanly, or format pmerror
        if (clean.startsWith("pmerror:")) {
            val parts = clean.split(":", limit = 4)
            return LineResult("⚠ ${parts.getOrNull(3) ?: clean}", null)
        }

        // 3. Fallback parsing for normal terminal/apt/pip/curl/wget progress lines
        val parsed = extractTerminalProgress(clean, totalSizeLabel)
        if (parsed != null) {
            // Keep explicit Get: lines (which show package name + [14.2 MB]) plus throttled % lines
            val isGetLine = clean.startsWith("Get:") || clean.startsWith("Need to get")
            val emit = isGetLine || shouldEmitLog(parsed.phase, parsed.percent, nowMs)
            val logOut = if (emit) {
                if (isGetLine) clean else parsed.summary
            } else {
                null
            }
            return LineResult(logOut, parsed)
        }

        return LineResult(clean, null)
    }

    private fun shouldEmitLog(phase: ParsedProgress.Phase, pct: Int, nowMs: Long): Boolean {
        val phaseChanged = lastPhase != phase
        val pctDelta = kotlin.math.abs(pct - lastLoggedPct)
        val timeDelta = nowMs - lastLoggedAtMs
        if (phaseChanged || pct == 100 || pct == 0 && lastLoggedPct < 0 ||
            pctDelta >= minLogPercentStep || (timeDelta >= minLogIntervalMs && pct != lastLoggedPct)
        ) {
            lastPhase = phase
            lastLoggedPct = pct
            lastLoggedAtMs = nowMs
            return true
        }
        return false
    }

    data class LineResult(
        val formattedLogLine: String?,
        val progress: ParsedProgress?
    )

    companion object {
        private val ANSI_REGEX = Regex("\u001B\\[[0-9;?]*[A-Za-z]")
        private val NEED_TO_GET_REGEX = Regex(
            """Need to get (?:[0-9.,]+\s*[kMG]?B/)?([0-9.,]+\s*(?:[kMG]i?B|B))""",
            RegexOption.IGNORE_CASE
        )
        private val PCT_REGEX = Regex("""(?<!\d)(\d{1,3})\s*%""")
        private val SIZE_PAIR_REGEX = Regex(
            """(\d+(?:[.,]\d+)?\s*(?:[kMG]i?B|MB|KB|GB|kB)\s*/\s*\d+(?:[.,]\d+)?\s*(?:[kMG]i?B|MB|KB|GB|kB))""",
            RegexOption.IGNORE_CASE
        )
        private val SINGLE_SIZE_REGEX = Regex(
            """(\d+(?:[.,]\d+)?\s*(?:[kMG]i?B|MB|KB|GB|kB))""",
            RegexOption.IGNORE_CASE
        )
        private val PROMPT_LINE_REGEX = Regex("""^(?:╰─❯|❯|\$|#)\s*$""")

        fun stripAnsi(text: String): String = ANSI_REGEX.replace(text, "")

        private fun normalizeSize(raw: String): String =
            raw.trim().replace(Regex("""\s+"""), " ")

        /**
         * Extracts the latest active download/install percentage & size from visible
         * interactive terminal lines. Returns null if the terminal is back at an idle prompt.
         */
        fun extractFromTerminalTail(tailText: String): ParsedProgress? {
            val lines = stripAnsi(tailText)
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (lines.isEmpty()) return null

            val lastLine = lines.last()
            if (PROMPT_LINE_REGEX.matches(lastLine) ||
                lastLine.endsWith("╰─❯") ||
                (lastLine.startsWith("╰─❯") && !PCT_REGEX.containsMatchIn(lastLine))
            ) {
                return null
            }

            var detectedTotalSize: String? = null
            for (line in lines) {
                NEED_TO_GET_REGEX.find(line)?.let {
                    detectedTotalSize = normalizeSize(it.groupValues[1])
                }
            }

            for (line in lines.asReversed()) {
                val parsed = extractTerminalProgress(line, detectedTotalSize)
                if (parsed != null) return parsed
            }
            return null
        }

        fun extractTerminalProgress(
            line: String,
            knownTotalSize: String? = null
        ): ParsedProgress? {
            val clean = stripAnsi(line).trim()
            if (clean.isEmpty()) return null
            val pctMatch = PCT_REGEX.findAll(clean).lastOrNull() ?: return null
            val pct = pctMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 100) ?: return null

            val sizeLabel = SIZE_PAIR_REGEX.find(clean)?.groupValues?.get(1)?.let(::normalizeSize)
                ?: SINGLE_SIZE_REGEX.find(clean)?.groupValues?.get(1)?.let(::normalizeSize)
                ?: knownTotalSize

            val isInstallPhase = clean.contains("Progress:", ignoreCase = true) ||
                clean.contains("Unpacking", ignoreCase = true) ||
                clean.contains("Setting up", ignoreCase = true) ||
                clean.contains("Preparing", ignoreCase = true) ||
                clean.contains("Installing", ignoreCase = true)

            val icon = if (isInstallPhase) "⚙" else "⬇"
            val verb = if (isInstallPhase) "ইনস্টল" else "ডাউনলোড"
            val sizePart = sizeLabel?.let { " ($it)" }.orEmpty()
            return ParsedProgress(
                percent = pct,
                fraction = pct / 100f,
                sizeLabel = sizeLabel,
                summary = "$icon $verb: $pct%$sizePart",
                phase = if (isInstallPhase) ParsedProgress.Phase.INSTALL else ParsedProgress.Phase.DOWNLOAD
            )
        }
    }
}
