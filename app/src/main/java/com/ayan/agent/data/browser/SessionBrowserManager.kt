package com.ayan.agent.data.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import com.google.gson.Gson
import com.google.gson.JsonObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class BrowserTabInfo(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Tab",
    val url: String = DEFAULT_HOME_URL,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val desktopMode: Boolean = false,
    val isSecure: Boolean = true
)

data class DevToolsConsoleEntry(
    val id: String = UUID.randomUUID().toString(),
    val level: String, // LOG, WARN, ERROR, INFO
    val message: String,
    val source: String = "",
    val line: Int = 0,
    val timestamp: Long = System.currentTimeMillis()
)

data class DevToolsNetworkEntry(
    val id: String = UUID.randomUUID().toString(),
    val method: String,
    val url: String,
    val status: Int,
    val durationMs: Long,
    val resourceType: String,
    val sizeBytes: Long = 0L,
    val requestHeaders: String = "",
    val initiator: String = "browser",
    val timestamp: Long = System.currentTimeMillis()
)

data class DevToolsSourceItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val url: String,
    val kind: String, // document, script, stylesheet
    val content: String,
    val sizeBytes: Int = content.toByteArray().size
)

data class AgentBrowserActionLog(
    val id: String = UUID.randomUUID().toString(),
    val toolName: String,
    val summary: String,
    val detail: String,
    val success: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

data class BrowserHistoryItem(
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

data class BrowserBookmarkItem(
    val title: String,
    val url: String,
    val addedAt: Long = System.currentTimeMillis()
)

data class SessionBrowserUiState(
    val tabs: List<BrowserTabInfo> = listOf(BrowserTabInfo()),
    val activeTabId: String = "",
    val consoleLogs: List<DevToolsConsoleEntry> = emptyList(),
    val networkLogs: List<DevToolsNetworkEntry> = emptyList(),
    val sources: List<DevToolsSourceItem> = emptyList(),
    val agentActions: List<AgentBrowserActionLog> = emptyList(),
    val history: List<BrowserHistoryItem> = emptyList(),
    val bookmarks: List<BrowserBookmarkItem> = emptyList(),
    val isAgentControlling: Boolean = false,
    val agentStatusMessage: String = "",
    val lastElementsHtml: String = "",
    val lastStorageDump: String = "",
    val findActiveMatch: Int = 0,
    val findTotalMatches: Int = 0
) {
    val activeTab: BrowserTabInfo
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
}

data class BrowserToolResult(
    val success: Boolean,
    val summary: String,
    val output: String
)

private const val DEFAULT_HOME_URL = "https://www.google.com"
private const val MOBILE_UA = ""
private const val DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

private const val DEVTOOLS_INJECT_JS = """
(function() {
  if (window.__ayanDevToolsInstalled) return;
  window.__ayanDevToolsInstalled = true;
  function sendConsole(lvl, args) {
    try {
      var msg = Array.prototype.slice.call(args).map(function(a) {
        if (typeof a === 'object') { try { return JSON.stringify(a); } catch(e) { return String(a); } }
        return String(a);
      }).join(' ');
      if (window.AyanDevTools) window.AyanDevTools.onConsole(lvl, msg.slice(0, 1500), '', 0);
    } catch(e) {}
  }
  var origError = console.error;
  console.error = function() { sendConsole('ERROR', arguments); return origError.apply(console, arguments); };
  var origWarn = console.warn;
  console.warn = function() { sendConsole('WARN', arguments); return origWarn.apply(console, arguments); };
  window.addEventListener('error', function(ev) {
    try {
      if (window.AyanDevTools) window.AyanDevTools.onConsole('ERROR', ev.message || 'Script error', ev.filename || '', ev.lineno || 0);
    } catch(e) {}
  });
  window.addEventListener('unhandledrejection', function(ev) {
    try {
      if (window.AyanDevTools) window.AyanDevTools.onConsole('ERROR', 'Unhandled Promise: ' + String(ev.reason), '', 0);
    } catch(e) {}
  });
  if (window.fetch) {
    var origFetch = window.fetch;
    window.fetch = function(input, init) {
      var url = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
      var method = (init && init.method) ? init.method.toUpperCase() : 'GET';
      var t0 = Date.now();
      return origFetch.apply(this, arguments).then(function(resp) {
        try {
          if (window.AyanDevTools) window.AyanDevTools.onNetwork(method, String(url), resp.status || 0, Date.now() - t0, 'fetch');
        } catch(e) {}
        return resp;
      }).catch(function(err) {
        try {
          if (window.AyanDevTools) window.AyanDevTools.onNetwork(method, String(url), 0, Date.now() - t0, 'fetch');
        } catch(e) {}
        throw err;
      });
    };
  }
  if (window.XMLHttpRequest) {
    var origOpen = XMLHttpRequest.prototype.open;
    var origSend = XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.open = function(m, u) {
      this.__ayanM = (m || 'GET').toUpperCase();
      this.__ayanU = String(u || '');
      return origOpen.apply(this, arguments);
    };
    XMLHttpRequest.prototype.send = function() {
      var self = this;
      var t0 = Date.now();
      this.addEventListener('loadend', function() {
        try {
          if (window.AyanDevTools) window.AyanDevTools.onNetwork(self.__ayanM || 'GET', self.__ayanU || '', self.status || 0, Date.now() - t0, 'xhr');
        } catch(e) {}
      });
      return origSend.apply(this, arguments);
    };
  }
})();
"""

/**
 * Per-session Chrome-style WebView & DevTools manager.
 * Keeps WebView tabs alive across Chat <-> Browser tab switches and lets the agent
 * drive real navigation, DOM clicks, input typing, scrolling, JS eval, and DevTools inspection.
 */
class SessionBrowserController(val sessionId: String) {
    private val gson = Gson()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val initialTab = BrowserTabInfo(id = UUID.randomUUID().toString(), title = "Google", url = DEFAULT_HOME_URL)
    private val _state = MutableStateFlow(
        SessionBrowserUiState(
            tabs = listOf(initialTab),
            activeTabId = initialTab.id
        )
    )
    val state: StateFlow<SessionBrowserUiState> = _state.asStateFlow()

    private val tabWebViews = ConcurrentHashMap<String, WebView>()
    private val tabContextWrappers = ConcurrentHashMap<String, MutableContextWrapper>()
    private val tabNavWaiters = ConcurrentHashMap<String, CopyOnWriteArrayList<CompletableDeferred<Boolean>>>()

    @Volatile
    private var lastBoundContext: Context? = null

    fun bindHostContext(context: Context) {
        lastBoundContext = context.applicationContext
        tabContextWrappers.values.forEach { wrapper ->
            wrapper.baseContext = context
        }
    }

    fun releaseHostUiContext(appContext: Context) {
        tabContextWrappers.values.forEach { wrapper ->
            wrapper.baseContext = appContext.applicationContext
        }
    }

    fun hasLiveWebView(tabId: String = _state.value.activeTabId): Boolean =
        tabWebViews.containsKey(tabId)

    fun hasAnyLiveWebView(): Boolean = tabWebViews.isNotEmpty()

    fun getOrCreateWebView(context: Context, tabId: String = _state.value.activeTabId): WebView? {
        if (Looper.myLooper() != Looper.getMainLooper()) return tabWebViews[tabId]
        lastBoundContext = context.applicationContext
        tabWebViews[tabId]?.let { existing ->
            tabContextWrappers[tabId]?.baseContext = context
            return existing
        }
        val created = runCatching {
            val wrapper = MutableContextWrapper(context)
            tabContextWrappers[tabId] = wrapper
            createConfiguredWebView(wrapper, tabId).also { wv ->
                tabWebViews[tabId] = wv
                val tab = _state.value.tabs.firstOrNull { it.id == tabId }
                val targetUrl = tab?.url ?: DEFAULT_HOME_URL
                if (targetUrl.isNotBlank()) {
                    wv.loadUrl(targetUrl)
                }
            }
        }.getOrNull()
        return created
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(context: Context, tabId: String): WebView {
        val wv = WebView(context)
        val tab = _state.value.tabs.firstOrNull { it.id == tabId }
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            if (tab?.desktopMode == true) {
                userAgentString = DESKTOP_UA
            }
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)

        wv.addJavascriptInterface(DevToolsJsBridge(), "AyanDevTools")
        wv.setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
            _state.update {
                it.copy(
                    findActiveMatch = if (numberOfMatches > 0) activeMatchOrdinal + 1 else 0,
                    findTotalMatches = numberOfMatches
                )
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                updateTab(tabId) {
                    it.copy(
                        progress = newProgress,
                        isLoading = newProgress in 1..99,
                        canGoBack = view?.canGoBack() ?: it.canGoBack,
                        canGoForward = view?.canGoForward() ?: it.canGoForward
                    )
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    updateTab(tabId) { it.copy(title = title.take(80)) }
                }
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                if (consoleMessage != null) {
                    val lvl = when (consoleMessage.messageLevel()) {
                        ConsoleMessage.MessageLevel.ERROR -> "ERROR"
                        ConsoleMessage.MessageLevel.WARNING -> "WARN"
                        ConsoleMessage.MessageLevel.DEBUG, ConsoleMessage.MessageLevel.TIP -> "INFO"
                        else -> "LOG"
                    }
                    appendConsole(
                        DevToolsConsoleEntry(
                            level = lvl,
                            message = consoleMessage.message().orEmpty().take(1500),
                            source = consoleMessage.sourceId().orEmpty().substringAfterLast('/'),
                            line = consoleMessage.lineNumber()
                        )
                    )
                }
                return true
            }
        }

        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString().orEmpty()
                val scheme = request?.url?.scheme?.lowercase().orEmpty()
                if (scheme !in setOf("http", "https")) {
                    appendConsole(
                        DevToolsConsoleEntry(
                            level = "WARN",
                            message = "Blocked non-HTTP scheme navigation: $url"
                        )
                    )
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                val safeUrl = url.orEmpty()
                updateTab(tabId) {
                    it.copy(
                        url = safeUrl.ifBlank { it.url },
                        isLoading = true,
                        progress = 12,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false,
                        isSecure = safeUrl.startsWith("https://", ignoreCase = true) ||
                            safeUrl.startsWith("http://127.0.0.1") ||
                            safeUrl.startsWith("http://localhost")
                    )
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val safeUrl = url.orEmpty()
                val pageTitle = view?.title?.takeIf { it.isNotBlank() }
                updateTab(tabId) {
                    it.copy(
                        url = safeUrl.ifBlank { it.url },
                        title = pageTitle ?: it.title,
                        isLoading = false,
                        progress = 100,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false,
                        isSecure = safeUrl.startsWith("https://", ignoreCase = true) ||
                            safeUrl.startsWith("http://127.0.0.1") ||
                            safeUrl.startsWith("http://localhost")
                    )
                }
                if (safeUrl.startsWith("http://") || safeUrl.startsWith("https://")) {
                    recordHistory(pageTitle ?: safeUrl, safeUrl)
                }
                view?.evaluateJavascript(DEVTOOLS_INJECT_JS, null)
                completeNavWaiters(tabId, true)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    appendConsole(
                        DevToolsConsoleEntry(
                            level = "ERROR",
                            message = "Page load failed (${error?.errorCode}): ${error?.description} — ${request.url}"
                        )
                    )
                    updateTab(tabId) { it.copy(isLoading = false, progress = 100) }
                    completeNavWaiters(tabId, false)
                }
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                if (request != null) {
                    val u = request.url?.toString().orEmpty()
                    if (u.startsWith("http")) {
                        val type = if (request.isForMainFrame) "document" else guessResourceType(u)
                        val hdrs = runCatching {
                            request.requestHeaders.entries
                                .take(8)
                                .joinToString("\n") { "${it.key}: ${it.value}" }
                        }.getOrDefault("")
                        appendNetwork(
                            DevToolsNetworkEntry(
                                method = request.method ?: "GET",
                                url = u.take(400),
                                status = 200,
                                durationMs = 0L,
                                resourceType = type,
                                requestHeaders = hdrs,
                                initiator = if (request.isForMainFrame) "navigation" else "resource"
                            )
                        )
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                val crashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    detail?.didCrash() == true
                } else {
                    false
                }
                appendConsole(
                    DevToolsConsoleEntry(
                        level = "WARN",
                        message = if (crashed) {
                            "WebView renderer crashed; resetting tab WebView instance."
                        } else {
                            "WebView renderer terminated by system; resetting tab WebView instance."
                        }
                    )
                )
                tabWebViews.remove(tabId)?.let { dead ->
                    runCatching { (dead.parent as? android.view.ViewGroup)?.removeView(dead) }
                    runCatching { dead.destroy() }
                }
                tabContextWrappers.remove(tabId)
                updateTab(tabId) { it.copy(isLoading = false, progress = 100) }
                completeNavWaiters(tabId, false)
                return true
            }
        }
        return wv
    }

    private fun guessResourceType(url: String): String {
        val clean = url.substringBefore('?').lowercase()
        return when {
            clean.endsWith(".js") || clean.endsWith(".mjs") -> "script"
            clean.endsWith(".css") -> "stylesheet"
            clean.endsWith(".png") || clean.endsWith(".jpg") || clean.endsWith(".jpeg") ||
                clean.endsWith(".webp") || clean.endsWith(".svg") || clean.endsWith(".gif") -> "image"
            clean.endsWith(".woff2") || clean.endsWith(".ttf") -> "font"
            clean.contains("/api/") || clean.endsWith(".json") -> "fetch"
            else -> "other"
        }
    }

    inner class DevToolsJsBridge {
        @JavascriptInterface
        fun onConsole(level: String, msg: String, source: String, line: Int) {
            appendConsole(
                DevToolsConsoleEntry(
                    level = level.uppercase().take(8),
                    message = msg.take(1500),
                    source = source.take(80),
                    line = line
                )
            )
        }

        @JavascriptInterface
        fun onNetwork(method: String, url: String, status: Int, durationMs: Long, type: String) {
            appendNetwork(
                DevToolsNetworkEntry(
                    method = method.uppercase().take(10),
                    url = url.take(400),
                    status = status,
                    durationMs = durationMs.coerceAtLeast(0L),
                    resourceType = type.take(20),
                    initiator = type.take(20)
                )
            )
        }
    }

    private fun updateTab(tabId: String, transform: (BrowserTabInfo) -> BrowserTabInfo) {
        _state.update { cur ->
            cur.copy(tabs = cur.tabs.map { if (it.id == tabId) transform(it) else it })
        }
    }

    private fun appendConsole(entry: DevToolsConsoleEntry) {
        _state.update { cur ->
            val next = (cur.consoleLogs + entry).takeLast(180)
            cur.copy(consoleLogs = next)
        }
    }

    private fun appendNetwork(entry: DevToolsNetworkEntry) {
        _state.update { cur ->
            val next = (cur.networkLogs + entry).takeLast(160)
            cur.copy(networkLogs = next)
        }
    }

    private fun appendAgentLog(toolName: String, summary: String, detail: String, success: Boolean) {
        _state.update { cur ->
            val entry = AgentBrowserActionLog(
                toolName = toolName,
                summary = summary,
                detail = detail.take(400),
                success = success
            )
            cur.copy(agentActions = (cur.agentActions + entry).takeLast(80))
        }
    }

    private fun recordHistory(title: String, url: String) {
        _state.update { cur ->
            val last = cur.history.firstOrNull()
            if (last?.url == url) return@update cur
            val next = (listOf(BrowserHistoryItem(title = title.take(80), url = url)) + cur.history).take(60)
            cur.copy(history = next)
        }
    }

    private fun completeNavWaiters(tabId: String, success: Boolean) {
        tabNavWaiters[tabId]?.let { list ->
            list.forEach { d -> if (!d.isCompleted) d.complete(success) }
            list.clear()
        }
    }

    // ── User Browser Controls ──

    fun normalizeUserInputToUrl(input: String): String {
        val raw = input.trim()
        if (raw.isEmpty()) return DEFAULT_HOME_URL
        if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            return raw
        }
        val looksLikeHost = !raw.contains(' ') &&
            (raw.contains('.') || raw.startsWith("localhost", ignoreCase = true) || raw.startsWith("127.0.0.1"))
        return if (looksLikeHost) {
            if (raw.startsWith("localhost", ignoreCase = true) || raw.startsWith("127.0.0.1")) {
                "http://$raw"
            } else {
                "https://$raw"
            }
        } else {
            "https://www.google.com/search?q=${Uri.encode(raw)}"
        }
    }

    fun loadUrlInActiveTab(context: Context, rawInput: String) {
        val url = normalizeUserInputToUrl(rawInput)
        val tabId = _state.value.activeTabId
        mainHandler.post {
            val wv = getOrCreateWebView(context, tabId)
            wv?.loadUrl(url)
        }
    }

    fun reloadOrStop(context: Context) {
        val tab = _state.value.activeTab
        mainHandler.post {
            val wv = getOrCreateWebView(context, tab.id) ?: return@post
            if (tab.isLoading) wv.stopLoading() else wv.reload()
        }
    }

    fun goBack(): Boolean {
        val tabId = _state.value.activeTabId
        val wv = tabWebViews[tabId] ?: return false
        return if (wv.canGoBack()) {
            mainHandler.post { wv.goBack() }
            true
        } else {
            false
        }
    }

    fun goForward(): Boolean {
        val tabId = _state.value.activeTabId
        val wv = tabWebViews[tabId] ?: return false
        return if (wv.canGoForward()) {
            mainHandler.post { wv.goForward() }
            true
        } else {
            false
        }
    }

    fun createNewTab(context: Context, url: String = DEFAULT_HOME_URL): String {
        val tab = BrowserTabInfo(id = UUID.randomUUID().toString(), title = "New Tab", url = url)
        _state.update { cur ->
            cur.copy(tabs = cur.tabs + tab, activeTabId = tab.id)
        }
        mainHandler.post {
            getOrCreateWebView(context, tab.id)?.loadUrl(url)
        }
        return tab.id
    }

    fun switchTab(tabId: String) {
        if (_state.value.tabs.any { it.id == tabId }) {
            _state.update { it.copy(activeTabId = tabId) }
        }
    }

    fun closeTab(context: Context, tabId: String) {
        val cur = _state.value
        if (cur.tabs.size <= 1) {
            loadUrlInActiveTab(context, DEFAULT_HOME_URL)
            return
        }
        val idx = cur.tabs.indexOfFirst { it.id == tabId }
        val remaining = cur.tabs.filterNot { it.id == tabId }
        val nextActive = if (cur.activeTabId == tabId) {
            remaining[idx.coerceIn(0, remaining.lastIndex)].id
        } else {
            cur.activeTabId
        }
        _state.update { it.copy(tabs = remaining, activeTabId = nextActive) }
        mainHandler.post {
            tabWebViews.remove(tabId)?.destroy()
            tabContextWrappers.remove(tabId)
        }
    }

    fun toggleDesktopMode(context: Context) {
        val tab = _state.value.activeTab
        val nextDesktop = !tab.desktopMode
        updateTab(tab.id) { it.copy(desktopMode = nextDesktop) }
        mainHandler.post {
            val wv = getOrCreateWebView(context, tab.id) ?: return@post
            wv.settings.userAgentString = if (nextDesktop) DESKTOP_UA else MOBILE_UA
            wv.reload()
        }
    }

    fun toggleBookmarkCurrentPage() {
        val tab = _state.value.activeTab
        if (tab.url.isBlank()) return
        _state.update { cur ->
            val exists = cur.bookmarks.any { it.url == tab.url }
            val next = if (exists) {
                cur.bookmarks.filterNot { it.url == tab.url }
            } else {
                listOf(BrowserBookmarkItem(title = tab.title.ifBlank { tab.url }, url = tab.url)) + cur.bookmarks
            }
            cur.copy(bookmarks = next)
        }
    }

    fun isCurrentPageBookmarked(): Boolean {
        val u = _state.value.activeTab.url
        return _state.value.bookmarks.any { it.url == u }
    }

    fun clearBrowsingData(context: Context) {
        mainHandler.post {
            runCatching { CookieManager.getInstance().removeAllCookies(null) }
            runCatching { CookieManager.getInstance().flush() }
            runCatching { WebStorage.getInstance().deleteAllData() }
            tabWebViews.values.forEach { wv ->
                runCatching {
                    wv.clearCache(true)
                    wv.clearFormData()
                    wv.clearHistory()
                }
            }
        }
        _state.update {
            it.copy(
                consoleLogs = emptyList(),
                networkLogs = emptyList(),
                sources = emptyList(),
                history = emptyList(),
                lastElementsHtml = "",
                lastStorageDump = ""
            )
        }
    }

    fun clearConsole() {
        _state.update { it.copy(consoleLogs = emptyList()) }
    }

    fun clearNetwork() {
        _state.update { it.copy(networkLogs = emptyList()) }
    }

    fun findInPage(query: String) {
        val wv = tabWebViews[_state.value.activeTabId] ?: return
        mainHandler.post {
            if (query.isBlank()) {
                wv.clearMatches()
                _state.update { it.copy(findActiveMatch = 0, findTotalMatches = 0) }
            } else {
                wv.findAllAsync(query)
            }
        }
    }

    fun findNext(forward: Boolean) {
        val wv = tabWebViews[_state.value.activeTabId] ?: return
        mainHandler.post { wv.findNext(forward) }
    }

    fun clearFindMatches() {
        val wv = tabWebViews[_state.value.activeTabId] ?: return
        mainHandler.post { wv.clearMatches() }
        _state.update { it.copy(findActiveMatch = 0, findTotalMatches = 0) }
    }

    suspend fun runDevToolsConsoleEval(context: Context, js: String): String {
        val res = evalJsInternal(context, js)
        appendConsole(
            DevToolsConsoleEntry(
                level = if (res.first) "LOG" else "ERROR",
                message = "> $js\n${res.second}",
                source = "REPL"
            )
        )
        return res.second
    }

    suspend fun refreshDevToolsElements(context: Context): String {
        val js = """
            (function(){
              var root = document.documentElement;
              if(!root) return '(empty DOM)';
              var html = root.outerHTML || '';
              return html.slice(0, 18000);
            })()
        """.trimIndent()
        val (_, out) = evalJsInternal(context, js)
        val clean = decodeJsStringResult(out)
        _state.update { it.copy(lastElementsHtml = clean) }
        return clean
    }

    suspend fun refreshDevToolsStorage(context: Context): String {
        val js = """
            (function(){
              var ls = {};
              try { for(var i=0;i<localStorage.length;i++){ var k=localStorage.key(i); ls[k]=String(localStorage.getItem(k)).slice(0,250); } } catch(e){}
              var ss = {};
              try { for(var j=0;j<sessionStorage.length;j++){ var k2=sessionStorage.key(j); ss[k2]=String(sessionStorage.getItem(k2)).slice(0,250); } } catch(e){}
              return JSON.stringify({cookies: document.cookie || '', localStorage: ls, sessionStorage: ss}, null, 2);
            })()
        """.trimIndent()
        val (_, out) = evalJsInternal(context, js)
        val clean = decodeJsStringResult(out)
        _state.update { it.copy(lastStorageDump = clean) }
        return clean
    }

    suspend fun refreshDevToolsSources(context: Context): List<DevToolsSourceItem> {
        val js = """
            (function(){
              var items = [];
              var html = (document.documentElement && document.documentElement.outerHTML) ? document.documentElement.outerHTML : '';
              items.push({name: (location.pathname.split('/').pop() || 'index.html'), url: location.href, kind: 'document', content: html.slice(0, 28000)});
              var scripts = Array.prototype.slice.call(document.querySelectorAll('script')).slice(0, 14);
              scripts.forEach(function(s, idx){
                if (s.src) {
                  var n = s.src.split('?')[0].split('/').pop() || ('script_' + (idx+1) + '.js');
                  items.push({name: n, url: s.src, kind: 'script', content: ''});
                } else if (s.textContent && s.textContent.trim()) {
                  items.push({name: 'inline-script-' + (idx+1) + '.js', url: location.href + '#inline-js-' + (idx+1), kind: 'script', content: s.textContent.trim().slice(0, 12000)});
                }
              });
              var styles = Array.prototype.slice.call(document.querySelectorAll('link[rel="stylesheet"], style')).slice(0, 12);
              styles.forEach(function(st, idx){
                if (st.tagName === 'LINK' && st.href) {
                  var n = st.href.split('?')[0].split('/').pop() || ('style_' + (idx+1) + '.css');
                  items.push({name: n, url: st.href, kind: 'stylesheet', content: ''});
                } else if (st.tagName === 'STYLE' && st.textContent && st.textContent.trim()) {
                  items.push({name: 'inline-style-' + (idx+1) + '.css', url: location.href + '#inline-css-' + (idx+1), kind: 'stylesheet', content: st.textContent.trim().slice(0, 12000)});
                }
              });
              return JSON.stringify(items);
            })()
        """.trimIndent()
        val (_, raw) = evalJsInternal(context, js)
        val decoded = decodeJsStringResult(raw)
        val parsed = runCatching {
            val arr = gson.fromJson(decoded, com.google.gson.JsonArray::class.java)
            arr?.mapNotNull { el ->
                val obj = el.asJsonObject
                val url = obj.get("url")?.asString.orEmpty()
                val name = obj.get("name")?.asString.orEmpty().ifBlank { "source" }
                val kind = obj.get("kind")?.asString.orEmpty().ifBlank { "other" }
                val inlineContent = obj.get("content")?.asString.orEmpty()
                DevToolsSourceItem(
                    name = name,
                    url = url,
                    kind = kind,
                    content = inlineContent
                )
            }
        }.getOrNull().orEmpty()

        val hydrated = withContext(Dispatchers.IO) {
            parsed.map { item ->
                if (item.content.isNotBlank() || !item.url.startsWith("http")) {
                    item
                } else {
                    val fetched = runCatching {
                        val conn = java.net.URL(item.url).openConnection() as java.net.HttpURLConnection
                        conn.connectTimeout = 3500
                        conn.readTimeout = 3500
                        conn.setRequestProperty("User-Agent", DESKTOP_UA)
                        conn.inputStream.bufferedReader().use { r ->
                            val buf = CharArray(24_000)
                            val read = r.read(buf)
                            if (read > 0) String(buf, 0, read) else ""
                        }
                    }.getOrDefault("")
                    item.copy(
                        content = fetched.ifBlank { "// Source file URL: ${item.url}\n// (Unable to fetch remote text preview)" },
                        sizeBytes = fetched.toByteArray().size
                    )
                }
            }
        }
        _state.update { it.copy(sources = hydrated) }
        return hydrated
    }

    // ── Agent Browser Automation Bridge ──

    suspend fun agentNavigate(context: Context, rawUrl: String): BrowserToolResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return BrowserToolResult(false, "browser_navigate: missing url", "Error: 'url' is required.")
        }
        val url = normalizeUserInputToUrl(trimmed)
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return BrowserToolResult(false, "Blocked URL scheme", "Error: Only http:// and https:// URLs are allowed.")
        }
        setAgentControlling(true, "খুলছে: $url")
        return try {
            val tabId = _state.value.activeTabId
            val waiter = CompletableDeferred<Boolean>()
            tabNavWaiters.getOrPut(tabId) { CopyOnWriteArrayList() }.add(waiter)

            val wv = withContext(Dispatchers.Main) {
                getOrCreateWebView(lastBoundContext ?: context, tabId)?.also { it.loadUrl(url) }
            } ?: return BrowserToolResult(false, "WebView unavailable", "Error: Could not initialize browser WebView.").also {
                appendAgentLog("browser_navigate", "WebView ব্যর্থ", url, false)
            }

            withTimeoutOrNull(14_000L) { waiter.await() }
            delay(350L)

            val snapshot = readPageSnapshot(wv, maxChars = 4000)
            val title = _state.value.activeTab.title
            val finalUrl = _state.value.activeTab.url
            appendAgentLog("browser_navigate", "লোড সম্পন্ন: ${title.take(40)}", finalUrl, true)
            BrowserToolResult(
                success = true,
                summary = "Browser opened: ${title.ifBlank { finalUrl }.take(56)}",
                output = "Loaded URL: $finalUrl\nPage Title: $title\n\n$snapshot"
            )
        } finally {
            setAgentControlling(false, "")
        }
    }

    suspend fun agentReadPage(context: Context, maxChars: Int = 6000): BrowserToolResult {
        setAgentControlling(true, "পেজ ও এলিমেন্ট পড়ছে…")
        return try {
            val tabId = _state.value.activeTabId
            val wv = withContext(Dispatchers.Main) {
                getOrCreateWebView(lastBoundContext ?: context, tabId)
            } ?: return BrowserToolResult(false, "Browser not ready", "Error: Browser WebView unavailable.")

            val snapshot = readPageSnapshot(wv, maxChars = maxChars.coerceIn(500, 14_000))
            val tab = _state.value.activeTab
            appendAgentLog("browser_read_page", "পেজ রিড সম্পন্ন", tab.url, true)
            BrowserToolResult(
                success = true,
                summary = "Read page: ${tab.title.ifBlank { tab.url }.take(52)}",
                output = snapshot
            )
        } finally {
            setAgentControlling(false, "")
        }
    }

    suspend fun agentClick(context: Context, target: String): BrowserToolResult {
        val clean = target.trim()
        if (clean.isEmpty()) {
            return BrowserToolResult(false, "browser_click: missing target", "Error: 'target' CSS selector or visible text is required.")
        }
        setAgentControlling(true, "ক্লিক করছে: $clean")
        return try {
            val qJson = gson.toJson(clean)
            val js = """
                (function(){
                  var target = $qJson;
                  var el = null;
                  try { el = document.querySelector(target); } catch(e) {}
                  if (!el) {
                    var low = target.toLowerCase();
                    var cand = Array.prototype.slice.call(document.querySelectorAll('a,button,input[type=submit],input[type=button],[role=button]'));
                    el = cand.find(function(n){
                      var txt = (n.innerText || n.value || n.getAttribute('aria-label') || '').trim().toLowerCase();
                      return txt === low || txt.indexOf(low) !== -1;
                    });
                  }
                  if (!el) return JSON.stringify({ok:false, msg:'Element not found: ' + target});
                  el.scrollIntoView({behavior:'instant', block:'center'});
                  el.focus && el.focus();
                  el.click();
                  return JSON.stringify({ok:true, tag: el.tagName, text: (el.innerText || el.value || '').trim().slice(0, 80)});
                })()
            """.trimIndent()
            val (ok, raw) = evalJsInternal(context, js)
            val decoded = decodeJsStringResult(raw)
            val obj = runCatching { gson.fromJson(decoded, JsonObject::class.java) }.getOrNull()
            val clicked = ok && obj?.get("ok")?.asBoolean == true
            if (clicked) {
                delay(700L)
                val tab = _state.value.activeTab
                appendAgentLog("browser_click", "ক্লিক: $clean", tab.url, true)
                BrowserToolResult(true, "Clicked: $clean", "Clicked element successfully: $decoded\nCurrent URL: ${tab.url} | Title: ${tab.title}")
            } else {
                appendAgentLog("browser_click", "ক্লিক ব্যর্থ: $clean", decoded, false)
                BrowserToolResult(false, "Click failed: $clean", "Could not click '$clean': $decoded")
            }
        } finally {
            setAgentControlling(false, "")
        }
    }

    suspend fun agentType(context: Context, selector: String, text: String, submit: Boolean): BrowserToolResult {
        val cleanSel = selector.trim()
        if (cleanSel.isEmpty()) {
            return BrowserToolResult(false, "browser_type: missing selector", "Error: 'selector' is required.")
        }
        setAgentControlling(true, "টাইপ করছে ($cleanSel)…")
        return try {
            val selJson = gson.toJson(cleanSel)
            val txtJson = gson.toJson(text)
            val js = """
                (function(){
                  var sel = $selJson;
                  var val = $txtJson;
                  var doSubmit = $submit;
                  var el = null;
                  try { el = document.querySelector(sel); } catch(e) {}
                  if (!el) {
                    var low = sel.toLowerCase();
                    var inputs = Array.prototype.slice.call(document.querySelectorAll('input,textarea,[contenteditable=true]'));
                    el = inputs.find(function(n){
                      var ph = (n.placeholder || n.name || n.id || n.getAttribute('aria-label') || '').toLowerCase();
                      return ph.indexOf(low) !== -1;
                    });
                  }
                  if (!el) return JSON.stringify({ok:false, msg:'Input not found: ' + sel});
                  el.scrollIntoView({behavior:'instant', block:'center'});
                  el.focus();
                  var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                  if (el.tagName === 'TEXTAREA') {
                    setter = Object.getOwnPropertyDescriptor(window.HTMLTextAreaElement.prototype, 'value');
                  }
                  if (setter && setter.set && ('value' in el)) {
                    setter.set.call(el, val);
                  } else if ('value' in el) {
                    el.value = val;
                  } else {
                    el.innerText = val;
                  }
                  el.dispatchEvent(new Event('input', {bubbles:true}));
                  el.dispatchEvent(new Event('change', {bubbles:true}));
                  if (doSubmit) {
                    if (el.form && el.form.requestSubmit) el.form.requestSubmit();
                    else if (el.form) el.form.submit();
                    else {
                      el.dispatchEvent(new KeyboardEvent('keydown', {key:'Enter', code:'Enter', keyCode:13, which:13, bubbles:true}));
                      el.dispatchEvent(new KeyboardEvent('keyup', {key:'Enter', code:'Enter', keyCode:13, which:13, bubbles:true}));
                    }
                  }
                  return JSON.stringify({ok:true, tag: el.tagName, submitted: doSubmit});
                })()
            """.trimIndent()
            val (ok, raw) = evalJsInternal(context, js)
            val decoded = decodeJsStringResult(raw)
            val obj = runCatching { gson.fromJson(decoded, JsonObject::class.java) }.getOrNull()
            val typed = ok && obj?.get("ok")?.asBoolean == true
            if (typed) {
                if (submit) delay(800L) else delay(200L)
                appendAgentLog("browser_type", "টাইপ: $cleanSel", text.take(60), true)
                BrowserToolResult(true, "Typed into $cleanSel", "Typed text into '$cleanSel' (submit=$submit). Current URL: ${_state.value.activeTab.url}")
            } else {
                appendAgentLog("browser_type", "টাইপ ব্যর্থ: $cleanSel", decoded, false)
                BrowserToolResult(false, "Type failed: $cleanSel", "Could not type into '$cleanSel': $decoded")
            }
        } finally {
            setAgentControlling(false, "")
        }
    }

    suspend fun agentScroll(context: Context, direction: String, amountPx: Int): BrowserToolResult {
        val dir = direction.trim().lowercase().ifBlank { "down" }
        val px = amountPx.coerceIn(100, 4000)
        setAgentControlling(true, "স্ক্রল করছে ($dir)…")
        return try {
            val js = when (dir) {
                "up" -> "window.scrollBy(0, -$px); JSON.stringify({y: window.scrollY, maxY: document.documentElement.scrollHeight});"
                "top" -> "window.scrollTo(0, 0); JSON.stringify({y: window.scrollY, maxY: document.documentElement.scrollHeight});"
                "bottom" -> "window.scrollTo(0, document.documentElement.scrollHeight); JSON.stringify({y: window.scrollY, maxY: document.documentElement.scrollHeight});"
                else -> "window.scrollBy(0, $px); JSON.stringify({y: window.scrollY, maxY: document.documentElement.scrollHeight});"
            }
            val (ok, raw) = evalJsInternal(context, js)
            val decoded = decodeJsStringResult(raw)
            appendAgentLog("browser_scroll", "স্ক্রল: $dir", decoded, ok)
            BrowserToolResult(ok, "Scrolled $dir", "Scroll position: $decoded")
        } finally {
            setAgentControlling(false, "")
        }
    }

    suspend fun agentEvalJs(context: Context, script: String): BrowserToolResult {
        if (script.isBlank()) {
            return BrowserToolResult(false, "browser_eval_js: empty script", "Error: 'script' is required.")
        }
        setAgentControlling(true, "JavaScript চালাচ্ছে…")
        return try {
            val (ok, raw) = evalJsInternal(context, script)
            val decoded = decodeJsStringResult(raw).take(10_000)
            appendAgentLog("browser_eval_js", "JS রান হয়েছে", script.take(80), ok)
            BrowserToolResult(
                success = ok,
                summary = if (ok) "Executed JS in browser" else "JS execution error",
                output = decoded
            )
        } finally {
            setAgentControlling(false, "")
        }
    }

    suspend fun agentInspectDevTools(context: Context, section: String): BrowserToolResult {
        val sec = section.trim().lowercase().ifBlank { "all" }
        setAgentControlling(true, "DevTools ($sec) পরীক্ষা করছে…")
        return try {
            val cur = _state.value
            val out = buildString {
                appendLine("=== CHROME DEVTOOLS REPORT (${cur.activeTab.url}) ===")
                if (sec == "all" || sec == "console") {
                    appendLine("\n[Console Logs (${cur.consoleLogs.size})]")
                    if (cur.consoleLogs.isEmpty()) appendLine("  (no console messages)")
                    cur.consoleLogs.takeLast(35).forEach { c ->
                        val loc = if (c.source.isNotBlank()) " (${c.source}:${c.line})" else ""
                        appendLine("  [${c.level}]$loc ${c.message}")
                    }
                }
                if (sec == "all" || sec == "network") {
                    appendLine("\n[Network Requests (${cur.networkLogs.size})]")
                    if (cur.networkLogs.isEmpty()) appendLine("  (no network requests logged)")
                    cur.networkLogs.takeLast(35).forEach { n ->
                        appendLine("  ${n.method} ${n.status} [${n.resourceType}] ${n.durationMs}ms ${n.url}")
                    }
                }
                if (sec == "all" || sec == "storage") {
                    val dump = refreshDevToolsStorage(context)
                    appendLine("\n[Storage (Cookies / localStorage / sessionStorage)]")
                    appendLine(dump.take(3500))
                }
                if (sec == "all" || sec == "elements") {
                    val dom = refreshDevToolsElements(context)
                    appendLine("\n[DOM Elements Snippet]")
                    appendLine(dom.take(4000))
                }
                if (sec == "all" || sec == "sources") {
                    val srcs = refreshDevToolsSources(context)
                    appendLine("\n[Page Sources (${srcs.size})]")
                    srcs.take(15).forEach { s ->
                        appendLine("  [${s.kind}] ${s.name} (${s.sizeBytes}B) — ${s.url}")
                    }
                }
            }.trim()
            appendAgentLog("browser_devtools", "DevTools রিপোর্ট ($sec)", cur.activeTab.url, true)
            BrowserToolResult(
                success = true,
                summary = "DevTools ($sec): ${cur.consoleLogs.size} console, ${cur.networkLogs.size} network",
                output = out
            )
        } finally {
            setAgentControlling(false, "")
        }
    }

    private fun setAgentControlling(active: Boolean, status: String) {
        _state.update {
            it.copy(isAgentControlling = active, agentStatusMessage = status)
        }
    }

    private suspend fun readPageSnapshot(wv: WebView, maxChars: Int): String {
        val js = """
            (function(){
              var text = (document.body && document.body.innerText) ? document.body.innerText.replace(/\n{3,}/g, '\n\n') : '';
              var links = Array.prototype.slice.call(document.querySelectorAll('a[href]')).slice(0, 25).map(function(a){
                return {text: (a.innerText || '').trim().slice(0, 60), href: a.href};
              }).filter(function(l){ return l.text || l.href; });
              var inputs = Array.prototype.slice.call(document.querySelectorAll('input,textarea,select')).slice(0, 20).map(function(el, idx){
                var sel = el.id ? ('#' + el.id) : (el.name ? (el.tagName.toLowerCase() + '[name="' + el.name + '"]') : el.tagName.toLowerCase());
                return {selector: sel, type: el.type || el.tagName.toLowerCase(), placeholder: el.placeholder || '', value: (el.value || '').slice(0, 40)};
              });
              var buttons = Array.prototype.slice.call(document.querySelectorAll('button,input[type=submit],input[type=button],[role=button]')).slice(0, 20).map(function(b){
                var sel = b.id ? ('#' + b.id) : (b.className && typeof b.className === 'string' && b.className.trim() ? (b.tagName.toLowerCase() + '.' + b.className.trim().split(/\s+/)[0]) : b.tagName.toLowerCase());
                return {selector: sel, text: (b.innerText || b.value || b.getAttribute('aria-label') || '').trim().slice(0, 60)};
              }).filter(function(b){ return b.text; });
              return JSON.stringify({
                title: document.title || '',
                url: location.href,
                text: text.slice(0, $maxChars),
                links: links,
                inputs: inputs,
                buttons: buttons
              }, null, 2);
            })()
        """.trimIndent()
        val (_, raw) = evalJsOnWebView(wv, js)
        return decodeJsStringResult(raw)
    }

    private suspend fun evalJsInternal(context: Context, script: String): Pair<Boolean, String> {
        val tabId = _state.value.activeTabId
        val wv = withContext(Dispatchers.Main) {
            getOrCreateWebView(lastBoundContext ?: context, tabId)
        } ?: return false to "Error: Browser WebView unavailable."
        return evalJsOnWebView(wv, script)
    }

    private suspend fun evalJsOnWebView(wv: WebView, script: String): Pair<Boolean, String> {
        val deferred = CompletableDeferred<String?>()
        mainHandler.post {
            runCatching {
                wv.evaluateJavascript(script) { res ->
                    if (!deferred.isCompleted) deferred.complete(res)
                }
            }.onFailure { err ->
                if (!deferred.isCompleted) deferred.complete("JS_ERROR: ${err.message}")
            }
        }
        val res = withTimeoutOrNull(8_000L) { deferred.await() }
            ?: return false to "Error: JavaScript evaluation timed out."
        return (!res.startsWith("JS_ERROR:")) to res
    }

    private fun decodeJsStringResult(raw: String?): String {
        if (raw == null || raw == "null") return ""
        return runCatching {
            if (raw.startsWith("\"") && raw.endsWith("\"")) {
                gson.fromJson(raw, String::class.java) ?: raw
            } else {
                raw
            }
        }.getOrDefault(raw)
    }

    fun destroySession() {
        mainHandler.post {
            tabWebViews.values.forEach { runCatching { it.destroy() } }
            tabWebViews.clear()
            tabContextWrappers.clear()
        }
    }
}

object SessionBrowserManager {
    private val controllers = ConcurrentHashMap<String, SessionBrowserController>()

    fun forSession(sessionId: String): SessionBrowserController {
        val key = sessionId.ifBlank { "default" }
        return controllers.getOrPut(key) { SessionBrowserController(key) }
    }

    fun clearSession(sessionId: String) {
        controllers.remove(sessionId)?.destroySession()
    }
}
