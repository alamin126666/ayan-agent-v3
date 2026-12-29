package com.ayan.agent.ui.screens

import androidx.compose.ui.text.TextRange

data class SearchOptions(
    val query: String,
    val matchCase: Boolean = false,
    val wholeWord: Boolean = false,
    val useRegex: Boolean = false,
    val preserveCase: Boolean = false,
    val includeGlob: String = "",
    val excludeGlob: String = ""
)

data class TextMatch(
    val start: Int,
    val endExclusive: Int,
    val lineNo: Int,
    val colNo: Int
) {
    val range: IntRange get() = start until endExclusive
    val length: Int get() = (endExclusive - start).coerceAtLeast(0)
}

data class ContextSearchHit(
    val file: EditorFile,
    val lineNo: Int,
    val colNo: Int,
    val matchStartInLine: Int,
    val matchLength: Int,
    val line: String,
    val beforeLine: String? = null,
    val afterLine: String? = null,
    val docStartOffset: Int = 0,
    val docEndOffset: Int = 0
)

/**
 * Pure Kotlin search, context extraction, replace (with capture groups & preserve case),
 * smart indentation, line duplication, and comment toggling engine for the code editor.
 */
object CodeSearchEngine {

    fun buildRegex(options: SearchOptions): Result<Regex?> {
        val raw = options.query
        if (raw.isEmpty()) return Result.success(null)
        val pattern = when {
            options.useRegex && options.wholeWord -> "\\b(?:$raw)\\b"
            options.useRegex -> raw
            options.wholeWord -> "\\b${Regex.escape(raw)}\\b"
            else -> Regex.escape(raw)
        }
        val regexOpts = if (options.matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
        return runCatching { Regex(pattern, regexOpts) }
    }

    fun findMatchesInText(
        text: String,
        options: SearchOptions,
        maxMatches: Int = 1000
    ): List<TextMatch> {
        if (options.query.isEmpty() || text.isEmpty()) return emptyList()
        val regex = buildRegex(options).getOrNull() ?: return emptyList()
        val out = mutableListOf<TextMatch>()
        var lineNo = 1
        var lineStart = 0
        var scanPos = 0

        fun advanceLineTo(pos: Int) {
            while (scanPos < pos && scanPos < text.length) {
                if (text[scanPos] == '\n') {
                    lineNo++
                    lineStart = scanPos + 1
                }
                scanPos++
            }
        }

        val iterator = regex.findAll(text).iterator()
        while (iterator.hasNext() && out.size < maxMatches) {
            val m = iterator.next()
            val start = m.range.first
            val endExclusive = (m.range.last + 1).coerceAtLeast(start)
            if (start == endExclusive) continue
            advanceLineTo(start)
            val colNo = (start - lineStart) + 1
            out.add(
                TextMatch(
                    start = start,
                    endExclusive = endExclusive,
                    lineNo = lineNo,
                    colNo = colNo
                )
            )
        }
        return out
    }

    fun applyPreserveCase(matched: String, replacement: String): String {
        if (matched.isEmpty() || replacement.isEmpty()) return replacement
        val letters = matched.filter { it.isLetter() }
        if (letters.isEmpty()) return replacement
        return when {
            letters.all { it.isUpperCase() } -> replacement.uppercase()
            letters.all { it.isLowerCase() } -> replacement.lowercase()
            matched.first().isUpperCase() && matched.drop(1).all { !it.isLetter() || it.isLowerCase() } ->
                replacement.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            else -> replacement
        }
    }

    private fun resolveReplacement(
        matchedText: String,
        matchResult: MatchResult?,
        replacement: String,
        options: SearchOptions
    ): String {
        val expanded = if (options.useRegex && matchResult != null) {
            runCatching {
                val sb = StringBuilder()
                var i = 0
                while (i < replacement.length) {
                    val ch = replacement[i]
                    if (ch == '\\' && i + 1 < replacement.length) {
                        val next = replacement[i + 1]
                        when (next) {
                            'n' -> sb.append('\n')
                            't' -> sb.append('\t')
                            'r' -> sb.append('\r')
                            '\\', '$' -> sb.append(next)
                            else -> sb.append(ch).append(next)
                        }
                        i += 2
                    } else if (ch == '$' && i + 1 < replacement.length && replacement[i + 1].isDigit()) {
                        val groupIdx = replacement[i + 1].digitToInt()
                        val groupVal = if (groupIdx < matchResult.groups.size) {
                            matchResult.groups[groupIdx]?.value
                        } else null
                        if (groupVal != null) sb.append(groupVal) else sb.append(ch).append(replacement[i + 1])
                        i += 2
                    } else {
                        sb.append(ch)
                        i++
                    }
                }
                sb.toString()
            }.getOrDefault(replacement)
        } else {
            replacement
        }
        return if (options.preserveCase) applyPreserveCase(matchedText, expanded) else expanded
    }

    fun replaceSingle(
        text: String,
        targetStart: Int,
        targetEndExclusive: Int,
        replacement: String,
        options: SearchOptions
    ): Pair<String, TextRange> {
        val safeStart = targetStart.coerceIn(0, text.length)
        val safeEnd = targetEndExclusive.coerceIn(safeStart, text.length)
        val matchedSlice = text.substring(safeStart, safeEnd)
        val matchResult = if (options.useRegex) {
            buildRegex(options).getOrNull()?.matchEntire(matchedSlice)
        } else null
        val resolved = resolveReplacement(matchedSlice, matchResult, replacement, options)
        val updated = text.substring(0, safeStart) + resolved + text.substring(safeEnd)
        return updated to TextRange(safeStart, safeStart + resolved.length)
    }

    fun replaceAllInText(
        text: String,
        replacement: String,
        options: SearchOptions
    ): Pair<String, Int> {
        if (options.query.isEmpty() || text.isEmpty()) return text to 0
        val regex = buildRegex(options).getOrNull() ?: return text to 0
        var count = 0
        val sb = StringBuilder(text.length)
        var lastEnd = 0
        for (m in regex.findAll(text)) {
            val start = m.range.first
            val endExclusive = (m.range.last + 1).coerceAtLeast(start)
            if (start == endExclusive) continue
            sb.append(text, lastEnd, start)
            val resolved = resolveReplacement(m.value, m, replacement, options)
            sb.append(resolved)
            lastEnd = endExclusive
            count++
        }
        if (count == 0) return text to 0
        sb.append(text, lastEnd, text.length)
        return sb.toString() to count
    }

    fun searchFileWithContext(
        file: EditorFile,
        text: String,
        options: SearchOptions,
        maxHitsRemaining: Int
    ): List<ContextSearchHit> {
        if (options.query.isEmpty() || text.isEmpty() || maxHitsRemaining <= 0) return emptyList()
        if (text.indexOf('\u0000') >= 0) return emptyList()
        val regex = buildRegex(options).getOrNull() ?: return emptyList()

        val lines = text.split('\n')
        val lineStartOffsets = IntArray(lines.size)
        var offset = 0
        for (idx in lines.indices) {
            lineStartOffsets[idx] = offset
            offset += lines[idx].length + 1
        }

        val hits = mutableListOf<ContextSearchHit>()
        for (idx in lines.indices) {
            if (hits.size >= maxHitsRemaining) break
            val rawLine = lines[idx]
            val lineMatches = regex.findAll(rawLine).toList()
            if (lineMatches.isEmpty()) continue
            val before = if (idx > 0) lines[idx - 1].trim().take(120) else null
            val after = if (idx + 1 < lines.size) lines[idx + 1].trim().take(120) else null
            val lineBaseOffset = lineStartOffsets[idx]
            for (m in lineMatches) {
                if (hits.size >= maxHitsRemaining) break
                val startInLine = m.range.first
                val len = (m.range.last - m.range.first + 1).coerceAtLeast(1)
                val trimmedLeading = rawLine.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) 0 else it }
                val displayLine = rawLine.trimEnd('\r').substring(trimmedLeading.coerceAtMost(rawLine.length))
                val adjustedStart = (startInLine - trimmedLeading).coerceIn(0, displayLine.length)
                val adjustedLen = len.coerceAtMost((displayLine.length - adjustedStart).coerceAtLeast(0))
                hits.add(
                    ContextSearchHit(
                        file = file,
                        lineNo = idx + 1,
                        colNo = startInLine + 1,
                        matchStartInLine = adjustedStart,
                        matchLength = adjustedLen,
                        line = displayLine,
                        beforeLine = before?.takeIf { it.isNotEmpty() },
                        afterLine = after?.takeIf { it.isNotEmpty() },
                        docStartOffset = lineBaseOffset + startInLine,
                        docEndOffset = (lineBaseOffset + startInLine + len).coerceAtMost(text.length)
                    )
                )
            }
        }
        return hits
    }

    fun matchesGlobFilter(
        path: String,
        includeGlob: String,
        excludeGlob: String
    ): Boolean {
        val normPath = path.replace('\\', '/').lowercase()
        val fileName = normPath.substringAfterLast('/')

        val includes = includeGlob.split(',', ';').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (includes.isNotEmpty()) {
            val matchedAny = includes.any { pat ->
                val rx = globToRegex(pat)
                rx.matches(normPath) || rx.matches(fileName)
            }
            if (!matchedAny) return false
        }

        val excludes = excludeGlob.split(',', ';').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (excludes.isNotEmpty()) {
            val excluded = excludes.any { pat ->
                val rx = globToRegex(pat)
                rx.matches(normPath) || rx.matches(fileName)
            }
            if (excluded) return false
        }
        return true
    }

    private fun globToRegex(glob: String): Regex {
        val sb = StringBuilder("^")
        var i = 0
        while (i < glob.length) {
            when (val ch = glob[i]) {
                '*' -> {
                    if (i + 1 < glob.length && glob[i + 1] == '*') {
                        sb.append(".*")
                        i++
                    } else {
                        sb.append("[^/]*")
                    }
                }
                '?' -> sb.append('.')
                '.', '(', ')', '+', '|', '^', '$', '@', '%', '{', '}', '[', ']' -> {
                    sb.append('\\').append(ch)
                }
                else -> sb.append(ch)
            }
            i++
        }
        sb.append('$')
        return Regex(sb.toString())
    }

    fun currentLineBounds(text: String, cursor: Int): IntRange {
        val safe = cursor.coerceIn(0, text.length)
        val start = text.lastIndexOf('\n', (safe - 1).coerceAtLeast(0)).let { if (safe == 0 || it < 0) 0 else it + 1 }
        val end = text.indexOf('\n', safe).let { if (it < 0) text.length else it }
        return start until end
    }

    private fun IntRange.endExclusive(): Int = if (isEmpty()) first else last + 1

    fun duplicateSelectionOrLine(text: String, selStart: Int, selEnd: Int): Pair<String, TextRange> {
        val start = selStart.coerceIn(0, text.length)
        val end = selEnd.coerceIn(start, text.length)
        if (start != end) {
            val selected = text.substring(start, end)
            val updated = text.substring(0, end) + selected + text.substring(end)
            return updated to TextRange(end, end + selected.length)
        }
        val bounds = currentLineBounds(text, start)
        val lineEnd = bounds.endExclusive()
        val lineText = text.substring(bounds.first, lineEnd)
        val insertPos = lineEnd
        val updated = text.substring(0, insertPos) + "\n" + lineText + text.substring(insertPos)
        val newCursor = (insertPos + 1 + (start - bounds.first)).coerceIn(0, updated.length)
        return updated to TextRange(newCursor)
    }

    fun commentPrefixForExtension(fileNameOrExt: String): String {
        val ext = fileNameOrExt.substringAfterLast('.', fileNameOrExt).lowercase()
        return when (ext) {
            "py", "sh", "bash", "zsh", "yml", "yaml", "toml", "conf", "rb", "r" -> "# "
            "sql", "lua" -> "-- "
            else -> "// "
        }
    }

    fun toggleLineComment(
        text: String,
        selStart: Int,
        selEnd: Int,
        fileName: String
    ): Pair<String, TextRange> {
        val prefix = commentPrefixForExtension(fileName)
        val barePrefix = prefix.trimEnd()
        val start = selStart.coerceIn(0, text.length)
        val end = selEnd.coerceIn(start, text.length)
        val blockStart = currentLineBounds(text, start).first
        val adjustedEnd = if (end > start && end > 0 && text[end - 1] == '\n') end - 1 else end
        val blockEnd = currentLineBounds(text, adjustedEnd).endExclusive()
        val block = text.substring(blockStart, blockEnd)
        val lines = block.split('\n')
        val nonBlank = lines.filter { it.isNotBlank() }
        val allCommented = nonBlank.isNotEmpty() && nonBlank.all { it.trimStart().startsWith(barePrefix) }

        val transformed = if (allCommented) {
            lines.map { line ->
                val indentLen = line.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) line.length else it }
                val indent = line.substring(0, indentLen)
                val rest = line.substring(indentLen)
                when {
                    rest.startsWith(prefix) -> indent + rest.removePrefix(prefix)
                    rest.startsWith(barePrefix) -> indent + rest.removePrefix(barePrefix)
                    else -> line
                }
            }
        } else {
            lines.map { line ->
                if (line.isBlank()) line else {
                    val indentLen = line.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) line.length else it }
                    val indent = line.substring(0, indentLen)
                    indent + prefix + line.substring(indentLen)
                }
            }
        }
        val newBlock = transformed.joinToString("\n")
        val updated = text.substring(0, blockStart) + newBlock + text.substring(blockEnd)
        return updated to TextRange(blockStart, blockStart + newBlock.length)
    }

    fun indentOrOutdentSelection(
        text: String,
        selStart: Int,
        selEnd: Int,
        outdent: Boolean,
        indentUnit: String = "    "
    ): Pair<String, TextRange> {
        val start = selStart.coerceIn(0, text.length)
        val end = selEnd.coerceIn(start, text.length)
        val blockStart = currentLineBounds(text, start).first
        val adjustedEnd = if (end > start && end > 0 && text[end - 1] == '\n') end - 1 else end
        val blockEnd = currentLineBounds(text, adjustedEnd).endExclusive()
        val lines = text.substring(blockStart, blockEnd).split('\n')
        val transformed = lines.map { line ->
            if (outdent) {
                when {
                    line.startsWith(indentUnit) -> line.removePrefix(indentUnit)
                    line.startsWith("\t") -> line.removePrefix("\t")
                    else -> {
                        val spaces = line.takeWhile { it == ' ' }.length.coerceAtMost(indentUnit.length)
                        line.substring(spaces)
                    }
                }
            } else {
                indentUnit + line
            }
        }
        val newBlock = transformed.joinToString("\n")
        val updated = text.substring(0, blockStart) + newBlock + text.substring(blockEnd)
        return updated to TextRange(blockStart, blockStart + newBlock.length)
    }

    /**
     * Detects a single inserted newline and returns smart auto-indented text & cursor position.
     * Supports extra indent after `{`, `:`, `(`, `[` and matching closing brace `}` dedent.
     */
    fun applySmartNewline(
        oldText: String,
        newText: String,
        newCursorPos: Int,
        indentUnit: String = "    "
    ): Pair<String, Int>? {
        if (newText.length != oldText.length + 1) return null
        val insertIdx = (newCursorPos - 1).coerceIn(0, newText.length - 1)
        if (newText[insertIdx] != '\n') return null
        val prevLineStart = newText.lastIndexOf('\n', (insertIdx - 1).coerceAtLeast(0))
            .let { if (insertIdx == 0 || it < 0) 0 else it + 1 }
        val prevLine = newText.substring(prevLineStart, insertIdx)
        val baseIndent = prevLine.takeWhile { it == ' ' || it == '\t' }
        val trimmedPrev = prevLine.trimEnd()
        val opensBlock = trimmedPrev.endsWith('{') ||
            trimmedPrev.endsWith(':') ||
            trimmedPrev.endsWith('(') ||
            trimmedPrev.endsWith('[')
        val nextChar = newText.getOrNull(insertIdx + 1)
        val closesBraceImmediately = (trimmedPrev.endsWith('{') && nextChar == '}') ||
            (trimmedPrev.endsWith('(') && nextChar == ')') ||
            (trimmedPrev.endsWith('[') && nextChar == ']')

        if (baseIndent.isEmpty() && !opensBlock) return null
        return if (closesBraceImmediately) {
            val inserted = baseIndent + indentUnit + "\n" + baseIndent
            val updated = newText.substring(0, insertIdx + 1) + inserted + newText.substring(insertIdx + 1)
            updated to (insertIdx + 1 + baseIndent.length + indentUnit.length)
        } else {
            val inserted = if (opensBlock) baseIndent + indentUnit else baseIndent
            val updated = newText.substring(0, insertIdx + 1) + inserted + newText.substring(insertIdx + 1)
            updated to (insertIdx + 1 + inserted.length)
        }
    }
}
