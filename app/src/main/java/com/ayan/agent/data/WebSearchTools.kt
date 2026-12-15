package com.ayan.agent.data

import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class WebSearchResultItem(
    val title: String,
    val url: String,
    val snippet: String
)

/**
 * Real HTTP web search (DuckDuckGo HTML / Lite fallback) and clean HTML-to-text web fetcher.
 */
object WebSearchTools {

    private const val CHROME_ANDROID_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun searchWeb(query: String, maxResults: Int = 8): String = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext "Error: query parameter is required."
        val limit = maxResults.coerceIn(1, 15)

        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val primaryHtml = runCatching {
            fetchRawString("https://html.duckduckgo.com/html/?q=$encoded")
        }.getOrNull()

        var results = if (!primaryHtml.isNullOrBlank()) {
            parseDuckDuckGoHtml(primaryHtml, limit)
        } else {
            emptyList()
        }

        if (results.isEmpty()) {
            val liteHtml = runCatching {
                fetchRawString("https://lite.duckduckgo.com/lite/?q=$encoded")
            }.getOrNull()
            if (!liteHtml.isNullOrBlank()) {
                results = parseDuckDuckGoLite(liteHtml, limit)
            }
        }

        if (results.isEmpty()) {
            return@withContext "No search results found for \"$cleanQuery\" (or search endpoint temporarily rate-limited)."
        }

        buildString {
            appendLine("Web search results for: $cleanQuery (${results.size} results)")
            appendLine()
            results.forEachIndexed { idx, item ->
                appendLine("${idx + 1}. **${item.title}**")
                appendLine("   URL: ${item.url}")
                if (item.snippet.isNotBlank()) {
                    appendLine("   ${item.snippet}")
                }
                appendLine()
            }
        }.trim()
    }

    suspend fun fetchWebPage(url: String, maxChars: Int = 12_000): String = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
            !cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext "Error: URL must start with http:// or https://"
        }
        val limit = maxChars.coerceIn(500, 30_000)

        val req = Request.Builder()
            .url(cleanUrl)
            .header("User-Agent", CHROME_ANDROID_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/json,text/plain;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9,bn;q=0.8")
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val finalUrl = resp.request.url.toString()
            val code = resp.code
            val contentType = resp.header("Content-Type").orEmpty()
            val body = resp.body ?: return@use "HTTP $code from $finalUrl (empty body)"
            val rawBytes = body.source().use { src ->
                val maxRead = 1_500_000L
                val buffer = okio.Buffer()
                var total = 0L
                while (total < maxRead) {
                    val read = src.read(buffer, minOf(16_384L, maxRead - total))
                    if (read <= 0L) break
                    total += read
                }
                buffer.readUtf8()
            }
            if (!resp.isSuccessful) {
                val preview = extractCleanText(rawBytes).take(800)
                return@use "HTTP $code fetching $finalUrl\n$preview"
            }

            val isHtml = contentType.contains("html", ignoreCase = true) ||
                rawBytes.trimStart().startsWith("<!doctype", ignoreCase = true) ||
                rawBytes.trimStart().startsWith("<html", ignoreCase = true)

            if (!isHtml) {
                val truncated = if (rawBytes.length > limit) {
                    rawBytes.take(limit) + "\n\n...[truncated at $limit chars]"
                } else {
                    rawBytes
                }
                return@use buildString {
                    appendLine("URL: $finalUrl")
                    appendLine("HTTP: $code ($contentType)")
                    appendLine()
                    append(truncated)
                }.trim()
            }

            val title = extractHtmlTitle(rawBytes)
            val cleanText = extractCleanText(rawBytes)
            val finalBody = if (cleanText.length > limit) {
                cleanText.take(limit) + "\n\n...[truncated at $limit chars of ${cleanText.length}]"
            } else {
                cleanText
            }
            buildString {
                appendLine("URL: $finalUrl")
                if (title.isNotBlank()) appendLine("Title: $title")
                appendLine("HTTP: $code")
                appendLine()
                append(finalBody.ifBlank { "(No readable text extracted from HTML page)" })
            }.trim()
        }
    }

    private fun fetchRawString(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", CHROME_ANDROID_UA)
            .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9,bn;q=0.8")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return ""
            return resp.body?.string().orEmpty()
        }
    }

    internal fun parseDuckDuckGoHtml(html: String, limit: Int): List<WebSearchResultItem> {
        val anchorRegex = Regex(
            """<a[^>]*class="[^"]*result__a[^"]*"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val snippetRegex = Regex(
            """class="[^"]*result__snippet[^"]*"[^>]*>(.*?)</(?:a|div|span)>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        val anchors = anchorRegex.findAll(html).toList()
        if (anchors.isEmpty()) return emptyList()

        val out = mutableListOf<WebSearchResultItem>()
        val seenUrls = HashSet<String>()
        for (i in anchors.indices) {
            if (out.size >= limit) break
            val match = anchors[i]
            val decodedUrl = decodeDuckDuckGoRedirect(decodeHtmlEntities(match.groupValues[1]))
            if (!decodedUrl.startsWith("http", ignoreCase = true) || !seenUrls.add(decodedUrl)) continue

            val title = stripTagsAndDecode(match.groupValues[2]).ifBlank { decodedUrl }
            val startIdx = match.range.last + 1
            val endIdx = if (i + 1 < anchors.size) anchors[i + 1].range.first else minOf(html.length, startIdx + 2000)
            val block = html.substring(startIdx, endIdx.coerceAtLeast(startIdx))
            val snippet = snippetRegex.find(block)?.groupValues?.getOrNull(1)?.let { stripTagsAndDecode(it) }.orEmpty()

            out.add(WebSearchResultItem(title = title, url = decodedUrl, snippet = snippet))
        }
        return out
    }

    internal fun parseDuckDuckGoLite(html: String, limit: Int): List<WebSearchResultItem> {
        val linkRegex = Regex(
            """<a[^>]*class=['"]result-link['"][^>]*href=['"]([^'"]+)['"][^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val snippetRegex = Regex(
            """<td[^>]*class=['"]result-snippet['"][^>]*>(.*?)</td>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val links = linkRegex.findAll(html).toList()
        if (links.isEmpty()) return emptyList()

        val out = mutableListOf<WebSearchResultItem>()
        val seenUrls = HashSet<String>()
        for (i in links.indices) {
            if (out.size >= limit) break
            val match = links[i]
            val decodedUrl = decodeDuckDuckGoRedirect(decodeHtmlEntities(match.groupValues[1]))
            if (!decodedUrl.startsWith("http", ignoreCase = true) || !seenUrls.add(decodedUrl)) continue
            val title = stripTagsAndDecode(match.groupValues[2]).ifBlank { decodedUrl }
            val startIdx = match.range.last + 1
            val endIdx = if (i + 1 < links.size) links[i + 1].range.first else minOf(html.length, startIdx + 2000)
            val block = html.substring(startIdx, endIdx.coerceAtLeast(startIdx))
            val snippet = snippetRegex.find(block)?.groupValues?.getOrNull(1)?.let { stripTagsAndDecode(it) }.orEmpty()
            out.add(WebSearchResultItem(title = title, url = decodedUrl, snippet = snippet))
        }
        return out
    }

    internal fun decodeDuckDuckGoRedirect(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val fixedScheme = if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
        val uddgIndex = fixedScheme.indexOf("uddg=")
        if (uddgIndex >= 0) {
            val encodedTarget = fixedScheme.substring(uddgIndex + 5).substringBefore('&')
            val decoded = runCatching { URLDecoder.decode(encodedTarget, "UTF-8") }.getOrNull()
            if (!decoded.isNullOrBlank() && decoded.startsWith("http", ignoreCase = true)) {
                return decoded
            }
        }
        return fixedScheme
    }

    private fun extractHtmlTitle(html: String): String {
        val m = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)
        return m?.groupValues?.getOrNull(1)?.let { stripTagsAndDecode(it) }.orEmpty()
    }

    internal fun extractCleanText(html: String): String {
        var s = html
        // Strip non-content sections
        val stripBlocks = listOf("script", "style", "noscript", "svg", "template")
        for (tag in stripBlocks) {
            s = s.replace(
                Regex("""<$tag\b[^>]*>.*?</$tag>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
                " "
            )
        }
        // Remove HTML comments
        s = s.replace(Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), " ")
        // Preserve basic structure as line breaks
        s = s.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
        s = s.replace(
            Regex("""</?(?:p|div|li|tr|h[1-6]|section|article|blockquote|pre)\b[^>]*>""", RegexOption.IGNORE_CASE),
            "\n"
        )
        // Strip remaining tags
        s = s.replace(Regex("""<[^>]+>"""), " ")
        s = decodeHtmlEntities(s)
        val lines = s.lines()
            .map { it.replace(Regex("""[ \t\u00A0]+"""), " ").trim() }
            .filter { it.isNotEmpty() }
        return lines.joinToString("\n")
    }

    private fun stripTagsAndDecode(raw: String): String =
        decodeHtmlEntities(raw.replace(Regex("""<[^>]+>"""), " "))
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun decodeHtmlEntities(raw: String): String {
        var s = raw
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
        s = Regex("""&#(\d+);""").replace(s) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        s = Regex("""&#x([0-9a-fA-F]+);""").replace(s) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        return s
    }
}
