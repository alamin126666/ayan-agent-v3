package com.ayan.agent.ui.screens

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

data class CodePalette(
    val editorBg: Color,
    val sidebarBg: Color,
    val tabBarBg: Color,
    val activeTabBg: Color,
    val gutterBg: Color,
    val gutterText: Color,
    val activeLineBg: Color,
    val divider: Color,
    val text: Color,
    val mutedText: Color,
    val statusBarBg: Color,
    val statusBarText: Color,
    val selectedItemBg: Color,
    val selectedItemText: Color,
    val keyword: Color,
    val typeColor: Color,
    val functionColor: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val annotation: Color,
    val findHighlightBg: Color = Color(0x66FBBF24),
    val activeFindBg: Color = Color(0xCCF97316),
    val activeLineAccent: Color = Color(0xFF007ACC)
)

/** Builds the editor palette directly from the Phone & Settings MaterialTheme colorScheme. */
fun codePaletteFromTheme(colorScheme: ColorScheme, isDark: Boolean): CodePalette {
    val editorBg = colorScheme.surface
    val sidebarBg = lerp(colorScheme.surface, colorScheme.surfaceVariant, 0.42f)
    val tabBarBg = lerp(colorScheme.surface, colorScheme.surfaceVariant, 0.65f)
    val gutterBg = lerp(colorScheme.surface, colorScheme.surfaceVariant, 0.22f)
    return if (isDark) {
        CodePalette(
            editorBg = editorBg,
            sidebarBg = sidebarBg,
            tabBarBg = tabBarBg,
            activeTabBg = editorBg,
            gutterBg = gutterBg,
            gutterText = colorScheme.onSurfaceVariant,
            activeLineBg = colorScheme.primaryContainer.copy(alpha = 0.28f),
            divider = colorScheme.outlineVariant,
            text = colorScheme.onSurface,
            mutedText = colorScheme.onSurfaceVariant,
            statusBarBg = colorScheme.primary,
            statusBarText = colorScheme.onPrimary,
            selectedItemBg = colorScheme.primaryContainer,
            selectedItemText = colorScheme.onPrimaryContainer,
            keyword = Color(0xFFD2A8FF),
            typeColor = Color(0xFF4EC9B0),
            functionColor = Color(0xFFE5C07B),
            string = Color(0xFFCE9178),
            number = Color(0xFFB5CEA8),
            comment = Color(0xFF6A9955),
            annotation = colorScheme.primary,
            findHighlightBg = Color(0x55FBBF24),
            activeFindBg = Color(0xBBF97316),
            activeLineAccent = colorScheme.primary
        )
    } else {
        CodePalette(
            editorBg = editorBg,
            sidebarBg = sidebarBg,
            tabBarBg = tabBarBg,
            activeTabBg = editorBg,
            gutterBg = gutterBg,
            gutterText = colorScheme.onSurfaceVariant,
            activeLineBg = colorScheme.primaryContainer.copy(alpha = 0.40f),
            divider = colorScheme.outlineVariant,
            text = colorScheme.onSurface,
            mutedText = colorScheme.onSurfaceVariant,
            statusBarBg = colorScheme.primary,
            statusBarText = colorScheme.onPrimary,
            selectedItemBg = colorScheme.primaryContainer,
            selectedItemText = colorScheme.onPrimaryContainer,
            keyword = Color(0xFF9333EA),
            typeColor = Color(0xFF0F766E),
            functionColor = Color(0xFF9A3412),
            string = Color(0xFFB91C1C),
            number = Color(0xFF047857),
            comment = Color(0xFF15803D),
            annotation = colorScheme.primary,
            findHighlightBg = Color(0x55FDE047),
            activeFindBg = Color(0xBBFB923C),
            activeLineAccent = colorScheme.primary
        )
    }
}

val VsCodeDarkPalette = CodePalette(
    editorBg = Color(0xFF1E1E1E),
    sidebarBg = Color(0xFF252526),
    tabBarBg = Color(0xFF2D2D2D),
    activeTabBg = Color(0xFF1E1E1E),
    gutterBg = Color(0xFF1E1E1E),
    gutterText = Color(0xFF858585),
    activeLineBg = Color(0xFF2A2D2E),
    divider = Color(0xFF3C3C3C),
    text = Color(0xFFD4D4D4),
    mutedText = Color(0xFF9CDCFE),
    statusBarBg = Color(0xFF007ACC),
    statusBarText = Color(0xFFFFFFFF),
    selectedItemBg = Color(0xFF094771),
    selectedItemText = Color(0xFFFFFFFF),
    keyword = Color(0xFFC586C0),
    typeColor = Color(0xFF4EC9B0),
    functionColor = Color(0xFFDCDCAA),
    string = Color(0xFFCE9178),
    number = Color(0xFFB5CEA8),
    comment = Color(0xFF6A9955),
    annotation = Color(0xFF569CD6)
)

val VsCodeLightPalette = CodePalette(
    editorBg = Color(0xFFFFFFFF),
    sidebarBg = Color(0xFFF3F3F3),
    tabBarBg = Color(0xFFECECEC),
    activeTabBg = Color(0xFFFFFFFF),
    gutterBg = Color(0xFFFAFAFA),
    gutterText = Color(0xFF6E7681),
    activeLineBg = Color(0xFFF2F4F8),
    divider = Color(0xFFDADCE0),
    text = Color(0xFF1F2328),
    mutedText = Color(0xFF57606A),
    statusBarBg = Color(0xFF6D28D9),
    statusBarText = Color(0xFFFFFFFF),
    selectedItemBg = Color(0xFFEDE9FE),
    selectedItemText = Color(0xFF4C1D95),
    keyword = Color(0xFFAF00DB),
    typeColor = Color(0xFF267F99),
    functionColor = Color(0xFF795E26),
    string = Color(0xFFA31515),
    number = Color(0xFF098658),
    comment = Color(0xFF008000),
    annotation = Color(0xFF0000FF)
)

private val COMMON_KEYWORDS_BY_LEN: Array<Array<String>> = run {
    val all = listOf(
        "fun", "val", "var", "class", "object", "interface", "enum", "sealed", "data",
        "if", "else", "for", "while", "do", "when", "switch", "case", "default", "break",
        "continue", "return", "throw", "try", "catch", "finally", "import", "package",
        "from", "as", "is", "in", "private", "public", "protected", "internal", "open",
        "override", "suspend", "companion", "init", "this", "super", "it", "true", "false",
        "null", "None", "True", "False", "def", "async", "await", "lambda", "with", "yield",
        "pass", "raise", "global", "nonlocal", "function", "const", "let", "export", "extends",
        "implements", "new", "void", "static", "final", "abstract", "echo", "fi", "then",
        "elif", "esac", "done", "local"
    )
    val maxLen = all.maxOf { it.length }
    Array(maxLen + 1) { len ->
        all.filter { it.length == len }.toTypedArray()
    }
}

private fun isCommonKeyword(source: String, start: Int, len: Int): Boolean {
    if (len < 2 || len >= COMMON_KEYWORDS_BY_LEN.size) return false
    val bucket = COMMON_KEYWORDS_BY_LEN[len]
    for (kw in bucket) {
        if (source.regionMatches(start, kw, 0, len, ignoreCase = false)) {
            return true
        }
    }
    return false
}

private class SyntaxStyleSet(palette: CodePalette) {
    val commentStyle = SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)
    val stringStyle = SpanStyle(color = palette.string)
    val annotationStyle = SpanStyle(color = palette.annotation)
    val numberStyle = SpanStyle(color = palette.number)
    val keywordStyle = SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium)
    val functionStyle = SpanStyle(color = palette.functionColor)
    val typeStyle = SpanStyle(color = palette.typeColor)
}

@Volatile
private var cachedPaletteRef: CodePalette? = null

@Volatile
private var cachedStyleSet: SyntaxStyleSet? = null

private fun styleSetFor(palette: CodePalette): SyntaxStyleSet {
    val existing = cachedStyleSet
    if (existing != null && cachedPaletteRef == palette) return existing
    val created = SyntaxStyleSet(palette)
    cachedPaletteRef = palette
    cachedStyleSet = created
    return created
}

private val HASH_COMMENT_EXTS = hashSetOf(
    "py", "sh", "bash", "zsh", "yml", "yaml", "toml", "conf", "php"
)

private val MARKUP_EXTS = hashSetOf("html", "htm", "xml", "svg")

private const val LIVE_TRANSFORM_CHAR_CAP = 16_000

fun detectLanguageLabel(fileName: String): String =
    when (fileName.substringAfterLast('.', "").lowercase()) {
        "kt", "kts" -> "Kotlin"
        "java" -> "Java"
        "py" -> "Python"
        "js", "mjs", "cjs" -> "JavaScript"
        "ts", "tsx" -> "TypeScript"
        "jsx" -> "JSX"
        "html", "htm" -> "HTML"
        "css", "scss", "sass" -> "CSS"
        "json", "jsonc" -> "JSON"
        "xml", "svg" -> "XML"
        "md", "markdown" -> "Markdown"
        "sh", "bash", "zsh" -> "Shell"
        "php" -> "PHP"
        "yml", "yaml" -> "YAML"
        "toml", "ini", "env", "properties" -> "Config"
        "gradle" -> "Gradle"
        "c", "h" -> "C"
        "cpp", "cc", "cxx", "hpp" -> "C++"
        "go" -> "Go"
        "rs" -> "Rust"
        "sql" -> "SQL"
        "dart" -> "Dart"
        "swift" -> "Swift"
        "rb" -> "Ruby"
        "lua" -> "Lua"
        "smali" -> "Smali"
        else -> "Plain Text"
    }

/**
 * Live VS Code-style VisualTransformation with in-memory result caching,
 * pre-allocated SpanStyles, live Find match highlights, and strict budget-phone char cap.
 */
class CodeSyntaxVisualTransformation(
    private val palette: CodePalette,
    private val fileExtension: String,
    private val highlightRanges: List<IntRange> = emptyList(),
    private val activeHighlightRange: IntRange? = null
) : VisualTransformation {

    private var cachedRaw: String? = null
    private var cachedTransformed: AnnotatedString? = null
    private val styleSet = styleSetFor(palette)

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val cached = cachedTransformed
        if (cached != null && cachedRaw == raw) {
            return TransformedText(cached, OffsetMapping.Identity)
        }
        val base = if (raw.length > LIVE_TRANSFORM_CHAR_CAP) {
            AnnotatedString(raw)
        } else {
            highlightCodeAnnotatedWithStyles(raw, styleSet, fileExtension)
        }
        val highlighted = if (highlightRanges.isEmpty() && activeHighlightRange == null) {
            base
        } else {
            applySearchHighlights(base, raw.length, highlightRanges, activeHighlightRange, palette)
        }
        cachedRaw = raw
        cachedTransformed = highlighted
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}

private fun applySearchHighlights(
    base: AnnotatedString,
    len: Int,
    ranges: List<IntRange>,
    activeRange: IntRange?,
    palette: CodePalette
): AnnotatedString = buildAnnotatedString {
    append(base)
    val matchStyle = SpanStyle(background = palette.findHighlightBg)
    val activeStyle = SpanStyle(
        background = palette.activeFindBg,
        color = Color(0xFFFFFFFF),
        fontWeight = FontWeight.SemiBold
    )
    var applied = 0
    for (r in ranges) {
        if (applied >= 400) break
        val s = r.first.coerceIn(0, len)
        val e = (r.last + 1).coerceIn(s, len)
        if (e > s) {
            val isActive = activeRange != null && activeRange.first == r.first && activeRange.last == r.last
            addStyle(if (isActive) activeStyle else matchStyle, s, e)
            applied++
        }
    }
    if (activeRange != null) {
        val s = activeRange.first.coerceIn(0, len)
        val e = (activeRange.last + 1).coerceIn(s, len)
        if (e > s && ranges.none { it.first == activeRange.first && it.last == activeRange.last }) {
            addStyle(activeStyle, s, e)
        }
    }
}

fun highlightCodeAnnotated(
    source: String,
    palette: CodePalette,
    fileExtension: String = ""
): AnnotatedString = highlightCodeAnnotatedWithStyles(source, styleSetFor(palette), fileExtension)

private fun highlightCodeAnnotatedWithStyles(
    source: String,
    styles: SyntaxStyleSet,
    fileExtension: String = ""
): AnnotatedString {
    if (source.length > 45_000) {
        return AnnotatedString(source)
    }

    return buildAnnotatedString {
        val len = source.length
        var i = 0
        val ext = fileExtension.lowercase()
        val isHashCommentLang = ext.isEmpty() || ext in HASH_COMMENT_EXTS
        val isMarkup = ext in MARKUP_EXTS

        while (i < len) {
            val ch = source[i]
            when {
                ch == '/' && i + 1 < len && source[i + 1] == '/' -> {
                    val end = source.indexOf('\n', i).let { if (it == -1) len else it }
                    pushStyle(styles.commentStyle)
                    append(source, i, end)
                    pop()
                    i = end
                }
                ch == '/' && i + 1 < len && source[i + 1] == '*' -> {
                    val end = source.indexOf("*/", i + 2).let { if (it == -1) len else it + 2 }
                    pushStyle(styles.commentStyle)
                    append(source, i, end)
                    pop()
                    i = end
                }
                ch == '#' && isHashCommentLang -> {
                    val end = source.indexOf('\n', i).let { if (it == -1) len else it }
                    pushStyle(styles.commentStyle)
                    append(source, i, end)
                    pop()
                    i = end
                }
                isMarkup && ch == '<' && source.startsWith("<!--", i) -> {
                    val end = source.indexOf("-->", i + 4).let { if (it == -1) len else it + 3 }
                    pushStyle(styles.commentStyle)
                    append(source, i, end)
                    pop()
                    i = end
                }
                ch == '"' || ch == '\'' || ch == '`' -> {
                    var j = i + 1
                    while (j < len) {
                        if (source[j] == '\\' && j + 1 < len) {
                            j += 2
                            continue
                        }
                        if (source[j] == ch) {
                            j++
                            break
                        }
                        if (source[j] == '\n' && ch != '`') break
                        j++
                    }
                    pushStyle(styles.stringStyle)
                    append(source, i, j)
                    pop()
                    i = j
                }
                ch == '@' && i + 1 < len && (source[i + 1].isLetter() || source[i + 1] == '_') -> {
                    var j = i + 1
                    while (j < len && (source[j].isLetterOrDigit() || source[j] == '_' || source[j] == '.')) j++
                    pushStyle(styles.annotationStyle)
                    append(source, i, j)
                    pop()
                    i = j
                }
                isMarkup && ch == '<' && i + 1 < len && (source[i + 1].isLetter() || source[i + 1] == '/') -> {
                    var j = i + 1
                    if (j < len && source[j] == '/') j++
                    while (j < len && (source[j].isLetterOrDigit() || source[j] == '-' || source[j] == ':')) j++
                    pushStyle(styles.annotationStyle)
                    append(source, i, j)
                    pop()
                    i = j
                }
                ch.isDigit() -> {
                    var j = i
                    while (j < len && (source[j].isLetterOrDigit() || source[j] == '.' || source[j] == '_')) j++
                    pushStyle(styles.numberStyle)
                    append(source, i, j)
                    pop()
                    i = j
                }
                ch.isLetter() || ch == '_' -> {
                    var j = i + 1
                    while (j < len && (source[j].isLetterOrDigit() || source[j] == '_')) j++
                    val wordLen = j - i
                    val isFunc = j < len && source[j] == '('
                    val style = when {
                        isCommonKeyword(source, i, wordLen) -> styles.keywordStyle
                        isFunc -> styles.functionStyle
                        ch.isUpperCase() -> styles.typeStyle
                        else -> null
                    }
                    if (style != null) {
                        pushStyle(style)
                        append(source, i, j)
                        pop()
                    } else {
                        append(source, i, j)
                    }
                    i = j
                }
                else -> {
                    var j = i + 1
                    while (j < len) {
                        val c = source[j]
                        if (c == '/' || c == '#' || c == '"' || c == '\'' || c == '`' ||
                            c == '@' || (isMarkup && c == '<') || c.isDigit() || c.isLetter() || c == '_'
                        ) {
                            break
                        }
                        j++
                    }
                    append(source, i, j)
                    i = j
                }
            }
        }
    }
}
