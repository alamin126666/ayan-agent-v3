package com.ayan.agent.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayan.agent.ui.theme.JetBrainsMonoFontFamily
import com.ayan.agent.ui.theme.LocalAppDarkTheme
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class ChatActionLink(
    val label: String,
    val url: String
)

data class ChartBar(
    val label: String,
    val value: Float,
    val displayValue: String
)

data class ChecklistEntry(
    val checked: Boolean,
    val inProgress: Boolean = false,
    val text: String
)

enum class DiffLineKind { REMOVED, ADDED, HEADER, CONTEXT }

data class DiffLine(
    val kind: DiffLineKind,
    val text: String
)

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Prose(val text: String) : MarkdownBlock
    data class ListBlock(val items: List<Pair<String, String>>) : MarkdownBlock
    data class Checklist(val items: List<ChecklistEntry>) : MarkdownBlock
    data class Callout(val title: String, val lines: List<String>, val isWarning: Boolean = false) : MarkdownBlock
    data class BoxCard(val variant: String, val title: String, val blocks: List<MarkdownBlock>) : MarkdownBlock
    data class DiffCard(val title: String, val lines: List<DiffLine>) : MarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data class Chart(val title: String, val bars: List<ChartBar>) : MarkdownBlock
    data class Code(val language: String, val code: String) : MarkdownBlock
    data object Divider : MarkdownBlock
}

private val chartGson = Gson()

private class SimpleLruCache<K, V>(private val maxEntries: Int) {
    private val map = object : LinkedHashMap<K, V>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > maxEntries
    }

    fun get(key: K): V? = synchronized(map) { map[key] }

    fun put(key: K, value: V) {
        synchronized(map) { map[key] = value }
    }
}

private val markdownBlockCache = SimpleLruCache<String, List<MarkdownBlock>>(48)

private data class InlineCacheKey(
    val text: String,
    val inlineCodeBg: ULong,
    val inlineCodeFg: ULong,
    val linkColor: ULong,
    val highlightBg: ULong,
    val smallColor: ULong
)

private val inlineMarkdownCache = SimpleLruCache<InlineCacheKey, AnnotatedString>(256)

internal fun peekCachedMarkdownBlocks(raw: String): List<MarkdownBlock>? {
    if (raw.isBlank() || raw.length > 24_000) return null
    return markdownBlockCache.get(raw)
}

fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    if (raw.isBlank()) return emptyList()
    val safeRaw = if (raw.length > 40_000) raw.take(40_000) else raw
    if (safeRaw.length <= 24_000) {
        markdownBlockCache.get(safeRaw)?.let { return it }
    }
    val out = mutableListOf<MarkdownBlock>()
    var idx = 0
    val len = safeRaw.length
    while (idx < len && out.size < 180) {
        val open = safeRaw.indexOf("```", idx)
        if (open == -1) {
            val tail = safeRaw.substring(idx)
            if (tail.isNotBlank()) out.addAll(parseProseChunk(tail))
            break
        }
        if (open > idx) {
            val before = safeRaw.substring(idx, open)
            if (before.isNotBlank()) out.addAll(parseProseChunk(before))
        }
        val headerEnd = safeRaw.indexOf('\n', open + 3)
        if (headerEnd == -1) {
            val rest = safeRaw.substring(open + 3).trim()
            if (rest.isNotEmpty()) out.add(MarkdownBlock.Code("", rest))
            break
        }
        val lang = safeRaw.substring(open + 3, headerEnd).trim()
        val close = safeRaw.indexOf("```", headerEnd + 1)
        val code = if (close == -1) {
            safeRaw.substring(headerEnd + 1).trimEnd()
        } else {
            safeRaw.substring(headerEnd + 1, close).trimEnd()
        }
        val chartBlock = if (lang.lowercase() in setOf("chart", "graph", "bar", "bars", "barchart")) {
            parseChartBlock(code)
        } else null
        val diffBlock = if (chartBlock == null && lang.equals("diff", ignoreCase = true)) {
            parseDiffBlock("", code.lines())
        } else null
        out.add(chartBlock ?: diffBlock ?: MarkdownBlock.Code(lang, code))
        idx = if (close == -1) len else close + 3
    }
    val resolved = out.take(180).ifEmpty { listOf(MarkdownBlock.Prose(safeRaw.trim())) }
    if (safeRaw.length <= 24_000) {
        markdownBlockCache.put(safeRaw, resolved)
    }
    return resolved
}

private fun parseChartBlock(raw: String): MarkdownBlock.Chart? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.startsWith("{")) {
        val parsed = runCatching {
            val obj = chartGson.fromJson(trimmed, JsonObject::class.java)
            val title = obj?.get("title")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            val arr = obj?.getAsJsonArray("bars") ?: obj?.getAsJsonArray("data")
            val bars = arr?.mapNotNull { el ->
                val item = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val label = item.get("label")?.asString?.trim().orEmpty()
                val valNum = item.get("value")?.asFloat ?: return@mapNotNull null
                val disp = item.get("display")?.asString ?: formatChartValue(valNum)
                if (label.isNotEmpty()) ChartBar(label, valNum, disp) else null
            }.orEmpty()
            if (bars.isNotEmpty()) MarkdownBlock.Chart(title, bars) else null
        }.getOrNull()
        if (parsed != null) return parsed
    }

    var title = ""
    val bars = mutableListOf<ChartBar>()
    for (lineRaw in trimmed.lines()) {
        val line = lineRaw.trim()
        if (line.isEmpty()) continue
        if (line.startsWith("title:", ignoreCase = true)) {
            title = line.substringAfter(':').trim()
            continue
        }
        val match = chartValueRegex.matchEntire(line) ?: continue
        val label = match.groupValues[1].trim()
        val value = match.groupValues[2].toFloatOrNull() ?: continue
        val unit = match.groupValues.getOrElse(3) { "" }
        val disp = formatChartValue(value) + unit
        bars.add(ChartBar(label, value, disp))
    }
    return if (bars.isNotEmpty()) MarkdownBlock.Chart(title, bars) else null
}

private fun formatChartValue(v: Float): String {
    return if (v % 1f == 0f) v.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)
}

private val chartValueRegex = Regex("^(.+?)\\s*[:=|]\\s*([-+]?\\d+(?:\\.\\d+)?)\\s*(%|[a-zA-Z]+)?\\s*$")
private val headingRegex = Regex("^(#{1,6})\\s+(.+?)\\s*#*$")
private val checklistRegex = Regex("^[-*+]\\s+\\[([ xX~])\\]\\s+(.+)$")
private val numberedListRegex = Regex("^(\\d+\\.)\\s+(.+)$")
private val bulletListRegex = Regex("^[-*+]\\s+(.+)$")
private val dividerRegex = Regex("^(\\*\\s*\\*\\s*\\*|-{3,}|_{3,}|<hr\\s*/?>)\\s*$", RegexOption.IGNORE_CASE)
private val tableSeparatorRegex = Regex("^\\|?(\\s*:?-{2,}:?\\s*\\|)+(\\s*:?-{2,}:?\\s*\\|?)?\\s*$")
private val calloutHeaderRegex = Regex("^\\[!(NOTE|TIP|WARNING|IMPORTANT|CAUTION|SUCCESS|STEP|DELIVERY|SUMMARY|REVIEW|FIX)]\\s*(.*)$", RegexOption.IGNORE_CASE)
private val boxOpenRegex = Regex("^:::\\s*(box|success|step|info|warning|tip|summary|delivery|review|fix|diff|compare|before-after)(?:\\s+(.*))?$", RegexOption.IGNORE_CASE)
private val diffBeforeSectionRegex = Regex("^(?:before|আগে|আগে ছিল|পুরনো|old)\\s*:?\\s*(.*)$", RegexOption.IGNORE_CASE)
private val diffAfterSectionRegex = Regex("^(?:after|এখন|এখন আছে|এখন হয়েছে|নতুন|fixed|new)\\s*:?\\s*(.*)$", RegexOption.IGNORE_CASE)

private fun parseDiffBlock(rawTitle: String, rawLines: List<String>): MarkdownBlock.DiffCard? {
    val diffLines = mutableListOf<DiffLine>()
    var detectedFile = ""
    var activeSection: DiffLineKind? = null

    for (raw in rawLines) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) continue
        if (trimmed.startsWith("```")) continue

        val beforeMatch = diffBeforeSectionRegex.matchEntire(trimmed)
        if (beforeMatch != null) {
            activeSection = DiffLineKind.REMOVED
            val rest = beforeMatch.groupValues[1].trim()
            if (rest.isNotEmpty()) diffLines.add(DiffLine(DiffLineKind.REMOVED, rest))
            continue
        }
        val afterMatch = diffAfterSectionRegex.matchEntire(trimmed)
        if (afterMatch != null) {
            activeSection = DiffLineKind.ADDED
            val rest = afterMatch.groupValues[1].trim()
            if (rest.isNotEmpty()) diffLines.add(DiffLine(DiffLineKind.ADDED, rest))
            continue
        }

        when {
            trimmed.startsWith("--- ") || trimmed.startsWith("+++ ") -> {
                val pathCandidate = trimmed.drop(4).trim().removePrefix("a/").removePrefix("b/")
                if (detectedFile.isBlank() && pathCandidate.isNotBlank() && pathCandidate != "/dev/null") {
                    detectedFile = pathCandidate
                }
                diffLines.add(DiffLine(DiffLineKind.HEADER, trimmed))
            }
            trimmed.startsWith("@@") || trimmed.startsWith("diff --git") ||
                trimmed.startsWith("File:", ignoreCase = true) || trimmed.startsWith("ফাইল:", ignoreCase = true) -> {
                if (detectedFile.isBlank() && (trimmed.startsWith("File:", ignoreCase = true) || trimmed.startsWith("ফাইল:", ignoreCase = true))) {
                    detectedFile = trimmed.substringAfter(':').trim()
                }
                diffLines.add(DiffLine(DiffLineKind.HEADER, trimmed))
            }
            trimmed.startsWith("[-]") -> {
                diffLines.add(DiffLine(DiffLineKind.REMOVED, trimmed.removePrefix("[-]").trimStart()))
            }
            trimmed.startsWith("[+]") -> {
                diffLines.add(DiffLine(DiffLineKind.ADDED, trimmed.removePrefix("[+]").trimStart()))
            }
            trimmed.startsWith("-") && !trimmed.startsWith("---") -> {
                diffLines.add(DiffLine(DiffLineKind.REMOVED, raw.trimStart().removePrefix("-").trimStart()))
            }
            trimmed.startsWith("+") && !trimmed.startsWith("+++") -> {
                diffLines.add(DiffLine(DiffLineKind.ADDED, raw.trimStart().removePrefix("+").trimStart()))
            }
            activeSection != null -> {
                diffLines.add(DiffLine(activeSection, trimmed))
            }
            else -> {
                diffLines.add(DiffLine(DiffLineKind.CONTEXT, raw.trimEnd()))
            }
        }
    }

    val hasChanges = diffLines.any { it.kind == DiffLineKind.REMOVED || it.kind == DiffLineKind.ADDED }
    if (!hasChanges) return null
    val resolvedTitle = rawTitle.ifBlank {
        if (detectedFile.isNotBlank()) "পরিবর্তন: $detectedFile" else "আগে বনাম এখন (Before vs After)"
    }
    return MarkdownBlock.DiffCard(resolvedTitle, diffLines)
}
private val htmlBreakRegex = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val htmlWrapperTagRegex = Regex("</?(?:p|div|span|details|summary|section)(?:\\s[^>]*)?>", RegexOption.IGNORE_CASE)

private fun parseProseChunk(chunk: String, depth: Int = 0): List<MarkdownBlock> {
    val lines = chunk.lines()
    val blocks = mutableListOf<MarkdownBlock>()
    val proseBuf = mutableListOf<String>()
    var i = 0

    fun flushProse() {
        if (proseBuf.isNotEmpty()) {
            val joined = proseBuf.joinToString("\n").trim()
            if (joined.isNotEmpty()) blocks.add(MarkdownBlock.Prose(joined))
            proseBuf.clear()
        }
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            flushProse()
            i++
            continue
        }

        // Fenced container box (:::box / :::success / :::step / :::info / :::warning ...)
        val boxOpen = if (depth < 2) boxOpenRegex.matchEntire(trimmed) else null
        if (boxOpen != null) {
            flushProse()
            val variant = boxOpen.groupValues[1].lowercase()
            val rawTitle = boxOpen.groupValues[2].trim()
            i++
            val innerLines = mutableListOf<String>()
            while (i < lines.size) {
                if (lines[i].trim() == ":::") {
                    i++
                    break
                }
                innerLines.add(lines[i])
                i++
            }
            if (variant in setOf("diff", "compare", "before-after")) {
                val parsedDiff = parseDiffBlock(rawTitle, innerLines)
                if (parsedDiff != null) {
                    blocks.add(parsedDiff)
                    continue
                }
            }
            val innerBlocks = if (innerLines.isEmpty()) {
                emptyList()
            } else {
                parseProseChunk(innerLines.joinToString("\n"), depth + 1)
            }
            val title = rawTitle.ifBlank {
                when (variant) {
                    "success", "delivery" -> "সম্পন্ন হয়েছে"
                    "review" -> "সম্পূর্ণ কাজের রিভিউ"
                    "fix" -> "সমস্যা ও সমাধান"
                    "step" -> "কাজের ধাপ"
                    "warning" -> "সতর্কতা"
                    "tip" -> "টিপস"
                    "info", "summary" -> "সারসংক্ষেপ"
                    else -> ""
                }
            }
            blocks.add(MarkdownBlock.BoxCard(variant, title, innerBlocks))
            continue
        }

        // Heading
        val headingMatch = headingRegex.matchEntire(trimmed)
        if (headingMatch != null) {
            flushProse()
            blocks.add(MarkdownBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2].trim()))
            i++
            continue
        }

        // Horizontal rule
        if (dividerRegex.matches(trimmed)) {
            flushProse()
            blocks.add(MarkdownBlock.Divider)
            i++
            continue
        }

        // Table: header line with '|', followed by separator line '| --- | --- |'
        if (trimmed.contains('|') && i + 1 < lines.size && tableSeparatorRegex.matches(lines[i + 1].trim())) {
            flushProse()
            val headers = parseTableRow(trimmed)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size) {
                val rowTrimmed = lines[i].trim()
                if (rowTrimmed.isEmpty() || !rowTrimmed.contains('|')) break
                rows.add(parseTableRow(rowTrimmed))
                i++
            }
            if (headers.isNotEmpty()) {
                blocks.add(MarkdownBlock.Table(headers, rows))
            }
            continue
        }

        // Blockquote / Callout
        if (trimmed.startsWith(">")) {
            flushProse()
            val rawQuoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                rawQuoteLines.add(lines[i].trim().removePrefix(">").trim())
                i++
            }
            val first = rawQuoteLines.firstOrNull().orEmpty()
            val calloutMatch = calloutHeaderRegex.matchEntire(first)
            val title: String
            val isWarn: Boolean
            val bodyLines: List<String>
            if (calloutMatch != null) {
                val tag = calloutMatch.groupValues[1].uppercase()
                isWarn = tag == "WARNING" || tag == "CAUTION"
                title = calloutMatch.groupValues[2].ifBlank { tag }
                bodyLines = rawQuoteLines.drop(1)
            } else {
                isWarn = first.contains("⚠") || first.startsWith("warning", ignoreCase = true) || first.startsWith("সতর্কতা")
                title = ""
                bodyLines = rawQuoteLines
            }
            blocks.add(MarkdownBlock.Callout(title, bodyLines.filter { it.isNotEmpty() }, isWarn))
            continue
        }

        // Checklist (- [x] / - [ ] / - [~])
        if (checklistRegex.matches(trimmed)) {
            flushProse()
            val entries = mutableListOf<ChecklistEntry>()
            while (i < lines.size) {
                val lt = lines[i].trim()
                val cm = checklistRegex.matchEntire(lt) ?: break
                val markerChar = cm.groupValues[1].lowercase()
                entries.add(
                    ChecklistEntry(
                        checked = markerChar == "x",
                        inProgress = markerChar == "~",
                        text = cm.groupValues[2].trim()
                    )
                )
                i++
            }
            if (entries.isNotEmpty()) {
                blocks.add(MarkdownBlock.Checklist(entries))
            }
            continue
        }

        // Bullet or Numbered List
        if (bulletListRegex.matches(trimmed) || numberedListRegex.matches(trimmed)) {
            flushProse()
            val listItems = mutableListOf<Pair<String, String>>()
            while (i < lines.size) {
                val lt = lines[i].trim()
                if (checklistRegex.matches(lt)) break
                val bm = bulletListRegex.matchEntire(lt)
                val nm = numberedListRegex.matchEntire(lt)
                when {
                    bm != null -> {
                        listItems.add("•" to bm.groupValues[1].trim())
                        i++
                    }
                    nm != null -> {
                        listItems.add(nm.groupValues[1] to nm.groupValues[2].trim())
                        i++
                    }
                    else -> break
                }
            }
            if (listItems.isNotEmpty()) {
                blocks.add(MarkdownBlock.ListBlock(listItems))
            }
            continue
        }

        proseBuf.add(line)
        i++
    }
    flushProse()
    return blocks
}

private fun parseTableRow(line: String): List<String> {
    return line
        .trim()
        .removePrefix("|")
        .removeSuffix("|")
        .split('|')
        .map { it.trim() }
}

private fun normalizeInlineEntitiesAndBreaks(raw: String): String {
    if (!raw.contains('<') && !raw.contains('&')) return raw
    var s = htmlBreakRegex.replace(raw, "\n")
    s = htmlWrapperTagRegex.replace(s, "")
    return s
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
}

private fun Char.isMarkdownWordChar(): Boolean =
    isLetterOrDigit() ||
        category == CharCategory.NON_SPACING_MARK ||
        category == CharCategory.COMBINING_SPACING_MARK ||
        category == CharCategory.ENCLOSING_MARK

internal fun formatInlineMarkdown(
    rawInput: String,
    inlineCodeBg: Color,
    inlineCodeFg: Color,
    linkColor: Color,
    highlightBg: Color = inlineCodeBg,
    smallColor: Color = inlineCodeFg.copy(alpha = 0.78f)
): AnnotatedString {
    val text = normalizeInlineEntitiesAndBreaks(rawInput)
    if (!text.contains('*') && !text.contains('`') && !text.contains("~~") &&
        !text.contains("__") && !text.contains('[') && !text.contains('_') &&
        !text.contains("==") && !text.contains('<')
    ) {
        return AnnotatedString(text)
    }

    val cacheKey = if (text.length <= 6_000) {
        InlineCacheKey(
            text = text,
            inlineCodeBg = inlineCodeBg.value,
            inlineCodeFg = inlineCodeFg.value,
            linkColor = linkColor.value,
            highlightBg = highlightBg.value,
            smallColor = smallColor.value
        )
    } else null
    if (cacheKey != null) {
        inlineMarkdownCache.get(cacheKey)?.let { return it }
    }

    val boldStyle = SpanStyle(fontWeight = FontWeight.Bold)
    val italicStyle = SpanStyle(fontStyle = FontStyle.Italic)
    val boldItalicStyle = SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
    val strikeStyle = SpanStyle(textDecoration = TextDecoration.LineThrough)
    val underlineStyle = SpanStyle(textDecoration = TextDecoration.Underline)
    val highlightStyle = SpanStyle(background = highlightBg, fontWeight = FontWeight.SemiBold)
    val smallStyle = SpanStyle(fontSize = 12.sp, color = smallColor)
    val codeStyle = SpanStyle(
        fontFamily = JetBrainsMonoFontFamily,
        background = inlineCodeBg,
        color = inlineCodeFg,
        fontSize = 13.sp
    )
    val fileRefStyle = SpanStyle(
        color = linkColor,
        fontWeight = FontWeight.Medium,
        textDecoration = TextDecoration.Underline
    )
    val linkStyles = TextLinkStyles(style = fileRefStyle)

    fun AnnotatedString.Builder.appendFormatted(segment: String, depth: Int) {
        var i = 0
        val len = segment.length
        while (i < len) {
            when {
                segment.startsWith("***", i) -> {
                    val end = segment.indexOf("***", i + 3)
                    if (end != -1 && end > i + 3) {
                        pushStyle(boldItalicStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 3, end), depth + 1)
                        else append(segment, i + 3, end)
                        pop()
                        i = end + 3
                    } else {
                        append("***")
                        i += 3
                    }
                }
                segment.startsWith("**", i) -> {
                    val end = segment.indexOf("**", i + 2)
                    if (end != -1 && end > i + 2) {
                        pushStyle(boldStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 2, end), depth + 1)
                        else append(segment, i + 2, end)
                        pop()
                        i = end + 2
                    } else {
                        append("**")
                        i += 2
                    }
                }
                segment.startsWith("__", i) -> {
                    val end = segment.indexOf("__", i + 2)
                    if (end != -1 && end > i + 2) {
                        pushStyle(boldStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 2, end), depth + 1)
                        else append(segment, i + 2, end)
                        pop()
                        i = end + 2
                    } else {
                        append("__")
                        i += 2
                    }
                }
                segment.startsWith("~~", i) -> {
                    val end = segment.indexOf("~~", i + 2)
                    if (end != -1 && end > i + 2) {
                        pushStyle(strikeStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 2, end), depth + 1)
                        else append(segment, i + 2, end)
                        pop()
                        i = end + 2
                    } else {
                        append("~~")
                        i += 2
                    }
                }
                segment.startsWith("==", i) -> {
                    val end = segment.indexOf("==", i + 2)
                    if (end != -1 && end > i + 2) {
                        pushStyle(highlightStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 2, end), depth + 1)
                        else append(segment, i + 2, end)
                        pop()
                        i = end + 2
                    } else {
                        append("==")
                        i += 2
                    }
                }
                segment.regionMatches(i, "<small>", 0, 7, ignoreCase = true) -> {
                    val end = segment.indexOf("</small>", i + 7, ignoreCase = true)
                    if (end != -1 && end > i + 7) {
                        pushStyle(smallStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 7, end), depth + 1)
                        else append(segment, i + 7, end)
                        pop()
                        i = end + 8
                    } else {
                        append('<')
                        i++
                    }
                }
                segment.regionMatches(i, "<strong>", 0, 8, ignoreCase = true) -> {
                    val end = segment.indexOf("</strong>", i + 8, ignoreCase = true)
                    if (end != -1 && end > i + 8) {
                        pushStyle(boldStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 8, end), depth + 1)
                        else append(segment, i + 8, end)
                        pop()
                        i = end + 9
                    } else {
                        append('<')
                        i++
                    }
                }
                segment.regionMatches(i, "<b>", 0, 3, ignoreCase = true) -> {
                    val end = segment.indexOf("</b>", i + 3, ignoreCase = true)
                    if (end != -1 && end > i + 3) {
                        pushStyle(boldStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 3, end), depth + 1)
                        else append(segment, i + 3, end)
                        pop()
                        i = end + 4
                    } else {
                        append('<')
                        i++
                    }
                }
                segment.regionMatches(i, "<em>", 0, 4, ignoreCase = true) -> {
                    val end = segment.indexOf("</em>", i + 4, ignoreCase = true)
                    if (end != -1 && end > i + 4) {
                        pushStyle(italicStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 4, end), depth + 1)
                        else append(segment, i + 4, end)
                        pop()
                        i = end + 5
                    } else {
                        append('<')
                        i++
                    }
                }
                segment.regionMatches(i, "<i>", 0, 3, ignoreCase = true) -> {
                    val end = segment.indexOf("</i>", i + 3, ignoreCase = true)
                    if (end != -1 && end > i + 3) {
                        pushStyle(italicStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 3, end), depth + 1)
                        else append(segment, i + 3, end)
                        pop()
                        i = end + 4
                    } else {
                        append('<')
                        i++
                    }
                }
                segment.regionMatches(i, "<code>", 0, 6, ignoreCase = true) -> {
                    val end = segment.indexOf("</code>", i + 6, ignoreCase = true)
                    if (end != -1 && end > i + 6) {
                        pushStyle(codeStyle)
                        append(segment, i + 6, end)
                        pop()
                        i = end + 7
                    } else {
                        append('<')
                        i++
                    }
                }
                segment.regionMatches(i, "<mark>", 0, 6, ignoreCase = true) -> {
                    val end = segment.indexOf("</mark>", i + 6, ignoreCase = true)
                    if (end != -1 && end > i + 6) {
                        pushStyle(highlightStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 6, end), depth + 1)
                        else append(segment, i + 6, end)
                        pop()
                        i = end + 7
                    } else {
                        append('<')
                        i++
                    }
                }
                segment.regionMatches(i, "<del>", 0, 5, ignoreCase = true) -> {
                    val end = segment.indexOf("</del>", i + 5, ignoreCase = true)
                    if (end != -1 && end > i + 5) {
                        pushStyle(strikeStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 5, end), depth + 1)
                        else append(segment, i + 5, end)
                        pop()
                        i = end + 6
                    } else {
                        append('<')
                        i++
                    }
                }
                segment.regionMatches(i, "<s>", 0, 3, ignoreCase = true) -> {
                    val end = segment.indexOf("</s>", i + 3, ignoreCase = true)
                    if (end != -1 && end > i + 3) {
                        pushStyle(strikeStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 3, end), depth + 1)
                        else append(segment, i + 3, end)
                        pop()
                        i = end + 4
                    } else {
                        append('<')
                        i++
                    }
                }
                segment.regionMatches(i, "<u>", 0, 3, ignoreCase = true) -> {
                    val end = segment.indexOf("</u>", i + 3, ignoreCase = true)
                    if (end != -1 && end > i + 3) {
                        pushStyle(underlineStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 3, end), depth + 1)
                        else append(segment, i + 3, end)
                        pop()
                        i = end + 4
                    } else {
                        append('<')
                        i++
                    }
                }
                segment[i] == '`' -> {
                    val end = segment.indexOf('`', i + 1)
                    if (end != -1 && end > i + 1) {
                        pushStyle(codeStyle)
                        append(segment, i + 1, end)
                        pop()
                        i = end + 1
                    } else {
                        append('`')
                        i++
                    }
                }
                segment[i] == '[' -> {
                    val closeBracket = segment.indexOf(']', i + 1)
                    if (closeBracket > i + 1 && closeBracket + 1 < len && segment[closeBracket + 1] == '(') {
                        val closeParen = segment.indexOf(')', closeBracket + 2)
                        if (closeParen > closeBracket + 2) {
                            val labelText = segment.substring(i + 1, closeBracket)
                            val target = segment.substring(closeBracket + 2, closeParen).trim()
                            if (target.startsWith("http://") || target.startsWith("https://")) {
                                pushLink(LinkAnnotation.Url(target, linkStyles))
                                if (depth < 3) appendFormatted(labelText, depth + 1)
                                else append(labelText)
                                pop()
                            } else {
                                pushStyle(fileRefStyle)
                                if (depth < 3) appendFormatted(labelText, depth + 1)
                                else append(labelText)
                                pop()
                            }
                            i = closeParen + 1
                        } else {
                            append('[')
                            i++
                        }
                    } else {
                        append('[')
                        i++
                    }
                }
                segment[i] == '*' && (i + 1 < len && !segment[i + 1].isWhitespace()) -> {
                    val end = segment.indexOf('*', i + 1)
                    if (end != -1 && end > i + 1 && !segment[end - 1].isWhitespace() &&
                        !segment.substring(i + 1, end).contains('\n')
                    ) {
                        pushStyle(italicStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 1, end), depth + 1)
                        else append(segment, i + 1, end)
                        pop()
                        i = end + 1
                    } else {
                        append('*')
                        i++
                    }
                }
                segment[i] == '_' && (i == 0 || !segment[i - 1].isMarkdownWordChar()) -> {
                    val end = segment.indexOf('_', i + 1)
                    if (end != -1 && end > i + 1 && !segment[i + 1].isWhitespace() &&
                        !segment[end - 1].isWhitespace() &&
                        (end + 1 == len || !segment[end + 1].isMarkdownWordChar())
                    ) {
                        pushStyle(italicStyle)
                        if (depth < 3) appendFormatted(segment.substring(i + 1, end), depth + 1)
                        else append(segment, i + 1, end)
                        pop()
                        i = end + 1
                    } else {
                        append('_')
                        i++
                    }
                }
                (segment.startsWith("https://", i, ignoreCase = true) ||
                    segment.startsWith("http://", i, ignoreCase = true)) &&
                    (i == 0 || !segment[i - 1].isLetterOrDigit()) -> {
                    var end = i
                    while (end < len && !segment[end].isWhitespace() &&
                        segment[end] != '<' && segment[end] != '>' &&
                        segment[end] != '"' && segment[end] != '\'' &&
                        segment[end] != '`' && segment[end] != '\u0964'
                    ) {
                        end++
                    }
                    while (end > i) {
                        val tail = segment[end - 1]
                        if (tail in charArrayOf('.', ',', ';', ':', '!', '?', ']')) {
                            end--
                        } else if (tail == ')') {
                            val sub = segment.substring(i, end)
                            if (sub.count { it == '(' } < sub.count { it == ')' }) {
                                end--
                            } else {
                                break
                            }
                        } else {
                            break
                        }
                    }
                    val rawUrl = segment.substring(i, end)
                    if (rawUrl.length > 8 && (rawUrl.startsWith("http://", true) || rawUrl.startsWith("https://", true))) {
                        pushLink(LinkAnnotation.Url(rawUrl, linkStyles))
                        append(rawUrl)
                        pop()
                        i = end
                    } else {
                        append(segment[i])
                        i++
                    }
                }
                else -> {
                    var j = i + 1
                    while (j < len && segment[j] != '`' && segment[j] != '*' && segment[j] != '~' &&
                        segment[j] != '_' && segment[j] != '[' && segment[j] != '=' && segment[j] != '<' &&
                        !(segment[j].lowercaseChar() == 'h' &&
                            (segment.startsWith("https://", j, ignoreCase = true) ||
                                segment.startsWith("http://", j, ignoreCase = true)))
                    ) {
                        j++
                    }
                    append(segment, i, j)
                    i = j
                }
            }
        }
    }

    val built = buildAnnotatedString {
        appendFormatted(text, depth = 0)
    }
    if (cacheKey != null) {
        inlineMarkdownCache.put(cacheKey, built)
    }
    return built
}

@Composable
fun StreamingFastMessageContent(
    answerText: String,
    thinkingText: String,
    stepLabel: String,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (thinkingText.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ThinkingWaveDots()
                        Text(
                            text = "চিন্তাভাবনা চলছে…",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = if (thinkingText.length > 600) "…" + thinkingText.takeLast(600) else thinkingText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (answerText.isNotBlank()) {
            Text(
                text = answerText,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor
            )
        } else if (thinkingText.isBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ThinkingWaveDots()
                Text(
                    text = stepLabel.ifBlank { "উত্তর তৈরি হচ্ছে…" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun sanitizeUrlTail(raw: String): String {
    var s = raw.trim()
    while (s.isNotEmpty()) {
        val last = s.last()
        if (last in charArrayOf('.', ',', ';', ':', '!', '?', ']', '\u0964')) {
            s = s.dropLast(1)
        } else if (last == ')' && s.count { it == '(' } < s.count { it == ')' }) {
            s = s.dropLast(1)
        } else {
            break
        }
    }
    return s
}

private fun deriveReadableUrlLabel(url: String): String {
    val noScheme = url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')
    if (noScheme.isBlank()) return "Open Link"
    return if (noScheme.length <= 34) noScheme else noScheme.take(31) + "..."
}

fun extractChatActionLinks(rawText: String, maxLinks: Int = 6): List<ChatActionLink> {
    if (rawText.isBlank()) return emptyList()
    // Ignore URLs inside fenced code blocks so code examples don't flood link action buttons
    val strippedCode = Regex("""```[\s\S]*?```""").replace(rawText, " ")
    val foundByUrl = LinkedHashMap<String, ChatActionLink>()

    val mdRegex = Regex("""\[([^\]\n]{1,80})]\((https?://[^)\s]+)\)""", RegexOption.IGNORE_CASE)
    val coveredRanges = mutableListOf<IntRange>()
    mdRegex.findAll(strippedCode).forEach { m ->
        coveredRanges.add(m.range)
        val rawLabel = m.groupValues[1]
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .trim()
        val url = sanitizeUrlTail(m.groupValues[2])
        if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
            val label = rawLabel.ifBlank { deriveReadableUrlLabel(url) }
            foundByUrl.putIfAbsent(url, ChatActionLink(label = label, url = url))
        }
    }

    val bareUrlRegex = Regex("""https?://[^\s<>"'`\u0964]+""", RegexOption.IGNORE_CASE)
    bareUrlRegex.findAll(strippedCode).forEach { m ->
        val overlapsMd = coveredRanges.any { r -> m.range.first >= r.first && m.range.last <= r.last }
        if (!overlapsMd) {
            val url = sanitizeUrlTail(m.value)
            if ((url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) &&
                url.length > 8 &&
                !foundByUrl.containsKey(url)
            ) {
                foundByUrl[url] = ChatActionLink(label = deriveReadableUrlLabel(url), url = url)
            }
        }
    }

    return foundByUrl.values.take(maxLinks)
}

@Composable
fun FormattedMessageContent(
    text: String,
    textColor: Color,
    modifier: Modifier = Modifier,
    onOpenLinkRequest: ((String) -> Unit)? = null
) {
    val isDark = LocalAppDarkTheme.current
    val inlineCodeBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val inlineCodeFg = MaterialTheme.colorScheme.primary
    val linkColor = MaterialTheme.colorScheme.primary
    val highlightBg = Color(0xFFF59E0B).copy(alpha = if (isDark) 0.28f else 0.24f)
    val smallColor = MaterialTheme.colorScheme.onSurfaceVariant

    val baseUriHandler = LocalUriHandler.current
    val effectiveUriHandler = remember(onOpenLinkRequest, baseUriHandler) {
        if (onOpenLinkRequest == null) {
            baseUriHandler
        } else {
            object : UriHandler {
                override fun openUri(uri: String) {
                    onOpenLinkRequest(uri)
                }
            }
        }
    }

    val fastBlocks = remember(text) {
        if (text.length <= 1_200) parseMarkdownBlocks(text) else peekCachedMarkdownBlocks(text)
    }
    val asyncBlocks by produceState<List<MarkdownBlock>?>(
        initialValue = fastBlocks,
        key1 = text
    ) {
        if (fastBlocks != null) {
            value = fastBlocks
        } else {
            value = withContext(Dispatchers.Default) { parseMarkdownBlocks(text) }
        }
    }

    val blocks = fastBlocks ?: asyncBlocks
    CompositionLocalProvider(LocalUriHandler provides effectiveUriHandler) {
        if (blocks == null) {
            Text(
                text = if (text.length > 1_200) text.take(1_200) + "…" else text,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor,
                modifier = modifier
            )
        } else {
            MarkdownBlockList(
                blocks = blocks,
                textColor = textColor,
                isDark = isDark,
                inlineCodeBg = inlineCodeBg,
                inlineCodeFg = inlineCodeFg,
                linkColor = linkColor,
                highlightBg = highlightBg,
                smallColor = smallColor,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun MarkdownBlockList(
    blocks: List<MarkdownBlock>,
    textColor: Color,
    isDark: Boolean,
    inlineCodeBg: Color,
    inlineCodeFg: Color,
    linkColor: Color,
    highlightBg: Color,
    smallColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val styled = remember(block.text, inlineCodeBg, inlineCodeFg, linkColor, highlightBg, smallColor) {
                        formatInlineMarkdown(block.text, inlineCodeBg, inlineCodeFg, linkColor, highlightBg, smallColor)
                    }
                    when (block.level) {
                        1 -> {
                            Column(
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = styled,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                    color = textColor
                                )
                                Box(
                                    modifier = Modifier
                                        .width(42.dp)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                        2 -> {
                            Row(
                                modifier = Modifier
                                    .padding(top = 3.dp)
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                                )
                                Text(
                                    text = styled,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = textColor
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = styled,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = textColor,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }
                is MarkdownBlock.Prose -> {
                    val styled = remember(block.text, inlineCodeBg, inlineCodeFg, linkColor, highlightBg, smallColor) {
                        formatInlineMarkdown(block.text, inlineCodeBg, inlineCodeFg, linkColor, highlightBg, smallColor)
                    }
                    Text(
                        text = styled,
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor
                    )
                }
                is MarkdownBlock.ListBlock -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEach { (marker, itemText) ->
                            val styled = remember(itemText, inlineCodeBg, inlineCodeFg, linkColor, highlightBg, smallColor) {
                                formatInlineMarkdown(itemText, inlineCodeBg, inlineCodeFg, linkColor, highlightBg, smallColor)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = marker,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = styled,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = textColor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                is MarkdownBlock.Checklist -> {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        block.items.forEach { entry ->
                            val styled = remember(entry.text, inlineCodeBg, inlineCodeFg, linkColor, highlightBg, smallColor) {
                                formatInlineMarkdown(entry.text, inlineCodeBg, inlineCodeFg, linkColor, highlightBg, smallColor)
                            }
                            val (icon, tint) = when {
                                entry.checked -> Icons.Default.CheckCircle to Color(0xFF16A34A)
                                entry.inProgress -> Icons.Default.Sync to Color(0xFFD97757)
                                else -> Icons.Default.RadioButtonUnchecked to MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = if (entry.checked) "Done" else "Pending",
                                    tint = tint,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(16.dp)
                                )
                                Text(
                                    text = styled,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (entry.checked) textColor.copy(alpha = 0.85f) else textColor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                is MarkdownBlock.BoxCard -> {
                    RichContainerBoxCard(
                        variant = block.variant,
                        title = block.title,
                        blocks = block.blocks,
                        textColor = textColor,
                        isDark = isDark,
                        inlineCodeBg = inlineCodeBg,
                        inlineCodeFg = inlineCodeFg,
                        linkColor = linkColor,
                        highlightBg = highlightBg,
                        smallColor = smallColor
                    )
                }
                is MarkdownBlock.DiffCard -> {
                    DiffBoxCard(
                        title = block.title,
                        lines = block.lines,
                        textColor = textColor,
                        isDark = isDark
                    )
                }
                is MarkdownBlock.Callout -> {
                    CalloutBlockCard(
                        title = block.title,
                        lines = block.lines,
                        isWarning = block.isWarning,
                        inlineCodeBg = inlineCodeBg,
                        inlineCodeFg = inlineCodeFg,
                        linkColor = linkColor,
                        highlightBg = highlightBg,
                        smallColor = smallColor,
                        textColor = textColor
                    )
                }
                is MarkdownBlock.Table -> {
                    MarkdownTableCard(
                        headers = block.headers,
                        rows = block.rows,
                        inlineCodeBg = inlineCodeBg,
                        inlineCodeFg = inlineCodeFg,
                        linkColor = linkColor,
                        highlightBg = highlightBg,
                        smallColor = smallColor,
                        textColor = textColor
                    )
                }
                is MarkdownBlock.Chart -> {
                    VisualBarChartCard(
                        title = block.title,
                        bars = block.bars
                    )
                }
                is MarkdownBlock.Code -> {
                    CodeBlockCard(
                        language = block.language,
                        code = block.code,
                        isDark = isDark
                    )
                }
                is MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RichContainerBoxCard(
    variant: String,
    title: String,
    blocks: List<MarkdownBlock>,
    textColor: Color,
    isDark: Boolean,
    inlineCodeBg: Color,
    inlineCodeFg: Color,
    linkColor: Color,
    highlightBg: Color,
    smallColor: Color
) {
    val (accent, icon, badgeText) = when (variant) {
        "success", "delivery" -> Triple(Color(0xFF16A34A), Icons.Default.CheckCircle, "সম্পন্ন")
        "review" -> Triple(Color(0xFF0F766E), Icons.AutoMirrored.Filled.FactCheck, "রিভিউ")
        "fix" -> Triple(Color(0xFF7C3AED), Icons.Default.Build, "সমাধান")
        "step" -> Triple(Color(0xFFD97757), Icons.Default.AutoAwesome, "ধাপ")
        "warning" -> Triple(MaterialTheme.colorScheme.error, Icons.Default.Warning, "সতর্কতা")
        "tip", "info", "summary" -> Triple(MaterialTheme.colorScheme.primary, Icons.Default.Info, "নোট")
        else -> Triple(MaterialTheme.colorScheme.secondary, Icons.Default.Inventory2, "")
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = if (isDark) 0.12f else 0.07f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (title.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(accent.copy(alpha = if (isDark) 0.18f else 0.11f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        modifier = Modifier.weight(1f)
                    )
                    if (badgeText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(color = accent.copy(alpha = 0.22f))
            }
            if (blocks.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MarkdownBlockList(
                        blocks = blocks,
                        textColor = textColor,
                        isDark = isDark,
                        inlineCodeBg = inlineCodeBg,
                        inlineCodeFg = inlineCodeFg,
                        linkColor = linkColor,
                        highlightBg = highlightBg,
                        smallColor = smallColor
                    )
                }
            }
        }
    }
}

@Composable
private fun DiffBoxCard(
    title: String,
    lines: List<DiffLine>,
    textColor: Color,
    isDark: Boolean
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }

    val removedCount = remember(lines) { lines.count { it.kind == DiffLineKind.REMOVED } }
    val addedCount = remember(lines) { lines.count { it.kind == DiffLineKind.ADDED } }
    val copyPayload = remember(lines) {
        lines.joinToString("\n") { ln ->
            when (ln.kind) {
                DiffLineKind.REMOVED -> "- ${ln.text}"
                DiffLineKind.ADDED -> "+ ${ln.text}"
                else -> ln.text
            }
        }
    }

    val removedAccent = if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
    val removedBg = removedAccent.copy(alpha = if (isDark) 0.16f else 0.10f)
    val addedAccent = if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
    val addedBg = addedAccent.copy(alpha = if (isDark) 0.16f else 0.10f)
    val headerBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.45f else 0.6f)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DisableSelection {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBg)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = title.ifBlank { "আগে বনাম এখন" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (removedCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = removedBg
                        ) {
                            Text(
                                text = "-$removedCount",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = removedAccent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (addedCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = addedBg
                        ) {
                            Text(
                                text = "+$addedCount",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = addedAccent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("diff", copyPayload))
                                copied = true
                            }
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = "Copy diff",
                            tint = if (copied) addedAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                lines.forEachIndexed { idx, line ->
                    val prevKind = if (idx > 0) lines[idx - 1].kind else null
                    if (line.kind == DiffLineKind.REMOVED && prevKind != DiffLineKind.REMOVED) {
                        Text(
                            text = "আগে ছিল (Before)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = removedAccent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    } else if (line.kind == DiffLineKind.ADDED && prevKind != DiffLineKind.ADDED) {
                        Text(
                            text = "এখন হয়েছে (After)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = addedAccent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }

                    when (line.kind) {
                        DiffLineKind.REMOVED, DiffLineKind.ADDED -> {
                            val isAdded = line.kind == DiffLineKind.ADDED
                            val rowBg = if (isAdded) addedBg else removedBg
                            val rowAccent = if (isAdded) addedAccent else removedAccent
                            val marker = if (isAdded) "+" else "−"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowBg)
                                    .height(IntrinsicSize.Min)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .background(rowAccent)
                                )
                                Text(
                                    text = marker,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = rowAccent,
                                    modifier = Modifier.padding(start = 8.dp, end = 6.dp, top = 5.dp, bottom = 5.dp)
                                )
                                Text(
                                    text = line.text,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    color = textColor,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp, top = 5.dp, bottom = 5.dp)
                                )
                            }
                        }
                        DiffLineKind.HEADER -> {
                            Text(
                                text = line.text,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        DiffLineKind.CONTEXT -> {
                            Text(
                                text = line.text,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = textColor.copy(alpha = 0.78f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalloutBlockCard(
    title: String,
    lines: List<String>,
    isWarning: Boolean,
    inlineCodeBg: Color,
    inlineCodeFg: Color,
    linkColor: Color,
    highlightBg: Color,
    smallColor: Color,
    textColor: Color
) {
    val accent = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val bg = accent.copy(alpha = 0.09f)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accent)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (title.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isWarning) Icons.Default.Warning else Icons.Default.Info,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = accent
                        )
                    }
                }
                lines.forEach { ln ->
                    val styled = remember(ln, inlineCodeBg, inlineCodeFg, linkColor, highlightBg, smallColor) {
                        formatInlineMarkdown(ln, inlineCodeBg, inlineCodeFg, linkColor, highlightBg, smallColor)
                    }
                    Text(
                        text = styled,
                        style = MaterialTheme.typography.bodySmall,
                        color = textColor
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownTableCard(
    headers: List<String>,
    rows: List<List<String>>,
    inlineCodeBg: Color,
    inlineCodeFg: Color,
    linkColor: Color,
    highlightBg: Color,
    smallColor: Color,
    textColor: Color
) {
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val headerBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val stripeBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    val colCount = headers.size.coerceAtLeast(1)

    Surface(
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, borderColor),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        Column {
            // Header row
            Row(
                modifier = Modifier
                    .background(headerBg)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                headers.forEach { h ->
                    val styled = remember(h, inlineCodeBg, inlineCodeFg, linkColor, highlightBg, smallColor) {
                        formatInlineMarkdown(h, inlineCodeBg, inlineCodeFg, linkColor, highlightBg, smallColor)
                    }
                    Text(
                        text = styled,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(120.dp)
                    )
                }
            }
            rows.forEachIndexed { rowIdx, rowCells ->
                HorizontalDivider(color = borderColor.copy(alpha = 0.55f))
                Row(
                    modifier = Modifier
                        .background(if (rowIdx % 2 == 1) stripeBg else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for (c in 0 until colCount) {
                        val cell = rowCells.getOrElse(c) { "" }
                        val styled = remember(cell, inlineCodeBg, inlineCodeFg, linkColor, highlightBg, smallColor) {
                            formatInlineMarkdown(cell, inlineCodeBg, inlineCodeFg, linkColor, highlightBg, smallColor)
                        }
                        Text(
                            text = styled,
                            style = MaterialTheme.typography.bodySmall,
                            color = textColor,
                            modifier = Modifier.width(120.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VisualBarChartCard(
    title: String,
    bars: List<ChartBar>
) {
    val maxVal = remember(bars) {
        bars.maxOfOrNull { kotlin.math.abs(it.value) }?.takeIf { it > 0f } ?: 100f
    }
    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary,
        Color(0xFF10B981),
        Color(0xFFF59E0B)
    )
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.BarChart,
                    contentDescription = "Chart",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title.ifBlank { "Visual Chart" },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            bars.forEachIndexed { idx, bar ->
                val ratio = (kotlin.math.abs(bar.value) / maxVal).coerceIn(0.04f, 1f)
                val barColor = palette[idx % palette.size]
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = bar.label,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = bar.displayValue,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = barColor
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(ratio)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(barColor)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    isDark: Boolean
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }

    val isDiagram = remember(language, code) {
        val low = language.lowercase()
        low in setOf("mermaid", "diagram", "flowchart", "ascii") ||
            code.contains('┌') || code.contains('└') || code.contains("──►")
    }
    val headerLabel = if (isDiagram) "diagram / flowchart" else language.ifBlank { "code" }.lowercase()

    val cardBg = if (isDark) Color(0xFF0A0E16) else Color(0xFF0F172A)
    val headerBg = if (isDark) Color(0xFF141B29) else Color(0xFF1E293B)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .border(1.dp, Color(0xFF283548), RoundedCornerShape(12.dp))
    ) {
        DisableSelection {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = headerLabel,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDiagram) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("code", code))
                            copied = true
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = "Copy code",
                        tint = if (copied) Color(0xFF22C55E) else Color(0xFFCBD5E1),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (copied) "Copied" else "Copy",
                        fontSize = 11.sp,
                        color = if (copied) Color(0xFF22C55E) else Color(0xFFCBD5E1)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            Text(
                text = code,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
                color = Color(0xFFE2E8F0)
            )
        }
    }
}

@Composable
fun ThinkingWaveDots(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "thinkingDots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { idx ->
            val dist = kotlin.math.abs(phase - idx.toFloat()).coerceAtMost(1f)
            val scale = 0.72f + (1f - dist) * 0.42f
            val alpha = 0.35f + (1f - dist) * 0.65f
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                    }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}
