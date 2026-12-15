package com.ayan.agent.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Javascript
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ayan.agent.data.browser.DevToolsNetworkEntry
import com.ayan.agent.data.browser.DevToolsSourceItem
import com.ayan.agent.data.browser.SessionBrowserController
import com.ayan.agent.data.browser.SessionBrowserUiState
import com.ayan.agent.ui.theme.JetBrainsMonoFontFamily
import com.ayan.agent.ui.theme.SuccessGreen
import kotlinx.coroutines.launch

@Composable
fun BrowserTabScreen(
    controller: SessionBrowserController,
    isVisibleToUser: Boolean,
    onBackToChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val state by controller.state.collectAsState()
    val activeTab = state.activeTab

    var urlInput by remember(activeTab.id) { mutableStateOf(activeTab.url) }
    var isEditingUrl by remember { mutableStateOf(false) }
    LaunchedEffect(activeTab.url, isEditingUrl) {
        if (!isEditingUrl) {
            urlInput = activeTab.url
        }
    }

    var showChromeMenu by remember { mutableStateOf(false) }
    var showTabSwitcher by remember { mutableStateOf(false) }
    var showBookmarksHistory by remember { mutableStateOf(false) }
    var showSiteInfo by remember { mutableStateOf(false) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var showDevTools by rememberSaveable { mutableStateOf(false) }
    var devToolsExpanded by rememberSaveable { mutableStateOf(false) }
    var inspectedNetworkEntry by remember { mutableStateOf<DevToolsNetworkEntry?>(null) }

    DisposableEffect(context, controller) {
        controller.bindHostContext(context)
        onDispose {
            controller.releaseHostUiContext(context.applicationContext)
        }
    }

    BackHandler(enabled = showTabSwitcher) {
        showTabSwitcher = false
    }
    BackHandler(enabled = !showTabSwitcher && showSiteInfo) {
        showSiteInfo = false
    }
    BackHandler(enabled = !showTabSwitcher && !showSiteInfo && showFindBar) {
        showFindBar = false
        findQuery = ""
        controller.clearFindMatches()
    }
    BackHandler(enabled = !showTabSwitcher && !showSiteInfo && !showFindBar && showDevTools) {
        showDevTools = false
    }

    val displayHost = remember(activeTab.url) {
        runCatching { Uri.parse(activeTab.url).host.orEmpty() }
            .getOrDefault("")
            .removePrefix("www.")
            .ifBlank { activeTab.url }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // Authentic Chrome Android Top Toolbar + Omnibox
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (!controller.goBack()) onBackToChat()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("browser_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Chrome Pill Omnibox
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isEditingUrl) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
                        },
                        border = BorderStroke(
                            width = if (isEditingUrl) 1.5.dp else 1.dp,
                            color = if (isEditingUrl) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Security / Site Info Lock Badge
                            Surface(
                                shape = CircleShape,
                                color = if (activeTab.isSecure) {
                                    SuccessGreen.copy(alpha = 0.14f)
                                } else {
                                    Color(0xFFD97706).copy(alpha = 0.16f)
                                },
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { showSiteInfo = true }
                                    .testTag("browser_site_info_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (activeTab.isSecure) Icons.Default.Lock else Icons.Default.Warning,
                                        contentDescription = if (activeTab.isSecure) "Connection is secure" else "Site info",
                                        tint = if (activeTab.isSecure) SuccessGreen else Color(0xFFD97706),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (!isEditingUrl && urlInput.isNotBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                isEditingUrl = true
                                                urlInput = activeTab.url
                                            },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = displayHost,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 14.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (activeTab.desktopMode) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = "PC",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 9.sp
                                                    ),
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    if (urlInput.isEmpty()) {
                                        Text(
                                            text = "Search or type web address",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    BasicTextField(
                                        value = urlInput,
                                        onValueChange = {
                                            isEditingUrl = true
                                            urlInput = it
                                        },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 13.5.sp
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                        keyboardActions = KeyboardActions(
                                            onGo = {
                                                isEditingUrl = false
                                                focusManager.clearFocus()
                                                controller.loadUrlInActiveTab(context, urlInput)
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { fs ->
                                                isEditingUrl = fs.isFocused
                                            }
                                            .testTag("browser_omnibox_input")
                                    )
                                }
                            }

                            if (isEditingUrl && urlInput.isNotEmpty()) {
                                IconButton(
                                    onClick = { urlInput = "" },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear address",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        isEditingUrl = false
                                        focusManager.clearFocus()
                                        controller.reloadOrStop(context)
                                    },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("browser_reload_button")
                                ) {
                                    Icon(
                                        imageVector = if (activeTab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                                        contentDescription = if (activeTab.isLoading) "Stop loading" else "Reload page",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Chrome Tab Switcher Box [N]
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showTabSwitcher = true }
                            .testTag("browser_tabs_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .border(
                                    width = 1.8.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = RoundedCornerShape(6.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (state.tabs.size > 99) ":D" else state.tabs.size.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Chrome 3-Dot Overflow Menu
                    Box {
                        IconButton(
                            onClick = { showChromeMenu = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("browser_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Chrome menu",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        DropdownMenu(
                            expanded = showChromeMenu,
                            onDismissRequest = { showChromeMenu = false },
                            modifier = Modifier.widthIn(min = 250.dp)
                        ) {
                            // Authentic Chrome 5-icon Top Action Strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        showChromeMenu = false
                                        controller.goForward()
                                    },
                                    enabled = activeTab.canGoForward
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
                                }
                                val bookmarked = controller.isCurrentPageBookmarked()
                                IconButton(
                                    onClick = {
                                        controller.toggleBookmarkCurrentPage()
                                        showChromeMenu = false
                                        Toast.makeText(
                                            context,
                                            if (bookmarked) "বুকমার্ক সরানো হয়েছে" else "বুকমার্ক সেভ করা হয়েছে",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (bookmarked) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = "Bookmark",
                                        tint = if (bookmarked) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        showChromeMenu = false
                                        controller.loadUrlInActiveTab(context, "https://www.google.com")
                                    }
                                ) {
                                    Icon(Icons.Default.Home, contentDescription = "Home")
                                }
                                IconButton(
                                    onClick = {
                                        showChromeMenu = false
                                        showSiteInfo = true
                                    }
                                ) {
                                    Icon(Icons.Default.VerifiedUser, contentDescription = "Site Info")
                                }
                                IconButton(
                                    onClick = {
                                        showChromeMenu = false
                                        controller.reloadOrStop(context)
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (activeTab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                                        contentDescription = "Reload"
                                    )
                                }
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("নতুন ট্যাব (New tab)") },
                                leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                onClick = {
                                    showChromeMenu = false
                                    controller.createNewTab(context)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Chrome DevTools / Inspect") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.BugReport,
                                        contentDescription = null,
                                        tint = if (showDevTools) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                trailingIcon = {
                                    if (showDevTools) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                },
                                onClick = {
                                    showChromeMenu = false
                                    showDevTools = !showDevTools
                                },
                                modifier = Modifier.testTag("browser_menu_devtools")
                            )
                            DropdownMenuItem(
                                text = { Text("ডেস্কটপ সাইট (Desktop site)") },
                                leadingIcon = { Icon(Icons.Default.DesktopWindows, contentDescription = null) },
                                trailingIcon = {
                                    Checkbox(
                                        checked = activeTab.desktopMode,
                                        onCheckedChange = {
                                            showChromeMenu = false
                                            controller.toggleDesktopMode(context)
                                        }
                                    )
                                },
                                onClick = {
                                    showChromeMenu = false
                                    controller.toggleDesktopMode(context)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("পেজে খুঁজুন (Find in page)") },
                                leadingIcon = { Icon(Icons.Default.FindInPage, contentDescription = null) },
                                onClick = {
                                    showChromeMenu = false
                                    showFindBar = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("বুকমার্ক ও হিস্টোরি") },
                                leadingIcon = { Icon(Icons.Default.Bookmarks, contentDescription = null) },
                                onClick = {
                                    showChromeMenu = false
                                    showBookmarksHistory = true
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("লিংক কপি করুন") },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                onClick = {
                                    showChromeMenu = false
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("URL", activeTab.url))
                                    Toast.makeText(context, "লিংক কপি করা হয়েছে", Toast.LENGTH_SHORT).show()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("শেয়ার করুন") },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                onClick = {
                                    showChromeMenu = false
                                    runCatching {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, activeTab.title)
                                            putExtra(Intent.EXTRA_TEXT, activeTab.url)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share link"))
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("External Chrome-এ খুলুন") },
                                leadingIcon = { Icon(Icons.Default.OpenInBrowser, contentDescription = null) },
                                onClick = {
                                    showChromeMenu = false
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(activeTab.url)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    }
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("সাইট ডেটা পরিষ্কার করুন", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showChromeMenu = false
                                    controller.clearBrowsingData(context)
                                    Toast.makeText(context, "কুকিজ, ক্যাশ ও হিস্টোরি পরিষ্কার হয়েছে", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }

                if (activeTab.isLoading) {
                    LinearProgressIndicator(
                        progress = { (activeTab.progress.coerceIn(5, 100)) / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }

        // Chrome Find-in-Page Bar with Live Match Count
        AnimatedVisibility(visible = showFindBar) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("browser_find_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Find in page", modifier = Modifier.size(18.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (findQuery.isEmpty()) {
                            Text(
                                text = "Find in page…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BasicTextField(
                            value = findQuery,
                            onValueChange = {
                                findQuery = it
                                controller.findInPage(it)
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("browser_find_input")
                        )
                    }
                    if (findQuery.isNotBlank()) {
                        Text(
                            text = "${state.findActiveMatch}/${state.findTotalMatches}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    IconButton(onClick = { controller.findNext(false) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.ExpandLess, contentDescription = "Previous match")
                    }
                    IconButton(onClick = { controller.findNext(true) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.ExpandMore, contentDescription = "Next match")
                    }
                    IconButton(
                        onClick = {
                            showFindBar = false
                            findQuery = ""
                            controller.clearFindMatches()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close find")
                    }
                }
            }
        }

        // Live Agent Control Banner
        AnimatedVisibility(visible = state.isAgentControlling) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "এজেন্ট ব্রাউজার নিয়ন্ত্রণ করছে: ${state.agentStatusMessage}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { showDevTools = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("DevTools", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Persistent WebView Viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { container ->
                    container.visibility = if (isVisibleToUser) android.view.View.VISIBLE else android.view.View.INVISIBLE
                    val wv = if (isVisibleToUser || state.isAgentControlling || controller.hasLiveWebView(activeTab.id)) {
                        controller.getOrCreateWebView(context, activeTab.id)
                    } else {
                        null
                    }
                    if (wv != null) {
                        wv.isFocusable = isVisibleToUser
                        wv.isFocusableInTouchMode = isVisibleToUser
                        wv.isClickable = isVisibleToUser
                        if (wv.parent !== container) {
                            (wv.parent as? ViewGroup)?.removeView(wv)
                            container.removeAllViews()
                            container.addView(
                                wv,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("browser_webview_container")
            )
        }

        // Complete 6-Tab Chrome DevTools Dock
        AnimatedVisibility(
            visible = showDevTools,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            ChromeDevToolsPanel(
                controller = controller,
                expanded = devToolsExpanded,
                onToggleExpand = { devToolsExpanded = !devToolsExpanded },
                onInspectNetwork = { entry -> inspectedNetworkEntry = entry },
                onClose = { showDevTools = false }
            )
        }
    }

    if (showTabSwitcher) {
        ChromeTabGridDialog(
            state = state,
            onSelectTab = { id ->
                controller.switchTab(id)
                showTabSwitcher = false
            },
            onCloseTab = { id -> controller.closeTab(context, id) },
            onNewTab = {
                controller.createNewTab(context)
                showTabSwitcher = false
            },
            onDismiss = { showTabSwitcher = false }
        )
    }

    if (showSiteInfo) {
        ChromeSiteInfoDialog(
            url = activeTab.url,
            host = displayHost,
            isSecure = activeTab.isSecure,
            desktopMode = activeTab.desktopMode,
            onToggleDesktop = { controller.toggleDesktopMode(context) },
            onOpenDevTools = {
                showSiteInfo = false
                showDevTools = true
            },
            onClearSiteData = {
                controller.clearBrowsingData(context)
                showSiteInfo = false
                Toast.makeText(context, "সাইট ডেটা পরিষ্কার হয়েছে", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showSiteInfo = false }
        )
    }

    if (showBookmarksHistory) {
        BookmarksAndHistoryDialog(
            state = state,
            onOpenUrl = { url ->
                controller.loadUrlInActiveTab(context, url)
                showBookmarksHistory = false
            },
            onDismiss = { showBookmarksHistory = false }
        )
    }

    inspectedNetworkEntry?.let { net ->
        NetworkEntryDetailDialog(
            entry = net,
            onDismiss = { inspectedNetworkEntry = null }
        )
    }
}

@Composable
private fun ChromeDevToolsPanel(
    controller: SessionBrowserController,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onInspectNetwork: (DevToolsNetworkEntry) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by controller.state.collectAsState()
    // 0=Elements, 1=Console, 2=Sources, 3=Network, 4=Storage, 5=Agent
    var selectedTab by rememberSaveable { mutableIntStateOf(1) }
    var consoleFilter by rememberSaveable { mutableStateOf("ALL") }
    var networkFilter by rememberSaveable { mutableStateOf("ALL") }
    var domSearchQuery by remember { mutableStateOf("") }
    var replInput by remember { mutableStateOf("") }
    var selectedSourceId by remember { mutableStateOf<String?>(null) }
    var loadingSources by remember { mutableStateOf(false) }

    val panelHeight = if (expanded) 430.dp else 255.dp

    Surface(
        color = Color(0xFF0B1120),
        contentColor = Color(0xFFE2E8F0),
        tonalElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(panelHeight)
            .border(1.dp, Color(0xFF334155))
            .animateContentSize()
            .testTag("browser_devtools_panel")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // DevTools Tab Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabs = listOf(
                        "Elements" to Icons.Default.Code,
                        "Console (${state.consoleLogs.size})" to Icons.Default.Terminal,
                        "Sources (${state.sources.size})" to Icons.Default.Javascript,
                        "Network (${state.networkLogs.size})" to Icons.Default.Http,
                        "Storage" to Icons.Default.Storage,
                        "Agent (${state.agentActions.size})" to Icons.Default.BugReport
                    )
                    tabs.forEachIndexed { idx, (label, icon) ->
                        val active = selectedTab == idx
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) Color(0xFF38BDF8).copy(alpha = 0.22f) else Color.Transparent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    selectedTab = idx
                                    when (idx) {
                                        0 -> scope.launch { controller.refreshDevToolsElements(context) }
                                        2 -> scope.launch {
                                            loadingSources = true
                                            controller.refreshDevToolsSources(context)
                                            loadingSources = false
                                        }
                                        4 -> scope.launch { controller.refreshDevToolsStorage(context) }
                                    }
                                }
                                .testTag("devtools_tab_$idx")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (active) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (active) Color(0xFF38BDF8) else Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = onToggleExpand, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                        contentDescription = "Resize DevTools",
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close DevTools",
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(color = Color(0xFF334155))

            when (selectedTab) {
                // 0: Elements DOM Inspector + Search
                0 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F172A))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF1E293B),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = "Filter DOM",
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(14.dp)
                                )
                                Box(modifier = Modifier.weight(1f)) {
                                    if (domSearchQuery.isEmpty()) {
                                        Text(
                                            text = "Filter DOM HTML…",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                    BasicTextField(
                                        value = domSearchQuery,
                                        onValueChange = { domSearchQuery = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = Color(0xFFE2E8F0)
                                        ),
                                        cursorBrush = SolidColor(Color(0xFF38BDF8)),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Copy",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFF86EFAC),
                            modifier = Modifier
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("DOM HTML", state.lastElementsHtml))
                                    Toast.makeText(context, "DOM কপি করা হয়েছে", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                        Text(
                            text = "Refresh",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFF38BDF8),
                            modifier = Modifier
                                .clickable { scope.launch { controller.refreshDevToolsElements(context) } }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    val displayedHtml = remember(state.lastElementsHtml, domSearchQuery) {
                        val raw = state.lastElementsHtml.ifBlank { "Tap 'Refresh' to inspect live <html> DOM elements." }
                        if (domSearchQuery.isBlank()) raw
                        else raw.lines()
                            .filter { it.contains(domSearchQuery, ignoreCase = true) }
                            .joinToString("\n")
                            .ifBlank { "No DOM lines matched \"$domSearchQuery\"" }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        SelectionContainer {
                            Text(
                                text = displayedHtml,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }
                }

                // 1: Console + Filter + JS REPL
                1 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F172A))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("ALL", "ERROR", "WARN", "INFO").forEach { lvl ->
                            val sel = consoleFilter == lvl
                            Text(
                                text = lvl,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = if (sel) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (sel) Color(0xFF1E293B) else Color.Transparent)
                                    .clickable { consoleFilter = lvl }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = "Clear",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFFFCA5A5),
                            modifier = Modifier
                                .clickable { controller.clearConsole() }
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    val logs = remember(state.consoleLogs, consoleFilter) {
                        if (consoleFilter == "ALL") state.consoleLogs
                        else state.consoleLogs.filter { it.level == consoleFilter }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        items(logs, key = { it.id }) { entry ->
                            val col = when (entry.level) {
                                "ERROR" -> Color(0xFFFCA5A5)
                                "WARN" -> Color(0xFFFDE68A)
                                "INFO" -> Color(0xFF93C5FD)
                                else -> Color(0xFFE2E8F0)
                            }
                            val srcSuffix = if (entry.source.isNotBlank()) " (${entry.source}:${entry.line})" else ""
                            SelectionContainer {
                                Text(
                                    text = "[${entry.level}]$srcSuffix ${entry.message}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = col,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = Color(0xFF334155))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1E293B))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = ">",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.Bold
                        )
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (replInput.isEmpty()) {
                                Text(
                                    text = "Run JavaScript in page console…",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                            BasicTextField(
                                value = replInput,
                                onValueChange = { replInput = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = Color(0xFFF8FAFC),
                                    fontSize = 12.sp
                                ),
                                cursorBrush = SolidColor(Color(0xFF38BDF8)),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        val code = replInput.trim()
                                        if (code.isNotEmpty()) {
                                            replInput = ""
                                            scope.launch { controller.runDevToolsConsoleEval(context, code) }
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("devtools_console_repl_input")
                            )
                        }
                        IconButton(
                            onClick = {
                                val code = replInput.trim()
                                if (code.isNotEmpty()) {
                                    replInput = ""
                                    scope.launch { controller.runDevToolsConsoleEval(context, code) }
                                }
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Execute JS",
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // 2: Sources (HTML, JS, CSS live resource & inline script inspector)
                2 -> {
                    val activeSrc: DevToolsSourceItem? = remember(state.sources, selectedSourceId) {
                        state.sources.firstOrNull { it.id == selectedSourceId } ?: state.sources.firstOrNull()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F172A))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (loadingSources) "Loading sources…" else "${state.sources.size} source files",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8),
                            modifier = Modifier.weight(1f)
                        )
                        if (activeSrc != null) {
                            Text(
                                text = "Copy Source",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = Color(0xFF86EFAC),
                                modifier = Modifier
                                    .clickable {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText(activeSrc.name, activeSrc.content))
                                        Toast.makeText(context, "${activeSrc.name} কপি হয়েছে", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "Reload",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFF38BDF8),
                            modifier = Modifier
                                .clickable {
                                    scope.launch {
                                        loadingSources = true
                                        controller.refreshDevToolsSources(context)
                                        loadingSources = false
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    if (state.sources.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (loadingSources) "পেজের HTML/JS/CSS সোর্স লোড হচ্ছে…" else "Tap 'Reload' to load page HTML, JS & CSS sources.",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.5.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    } else {
                        // Horizontal file selector chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.sources.forEach { src ->
                                val isSel = activeSrc?.id == src.id
                                val badgeColor = when (src.kind) {
                                    "script" -> Color(0xFFFACC15)
                                    "stylesheet" -> Color(0xFF38BDF8)
                                    else -> Color(0xFFFB923C)
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isSel) Color(0xFF1E293B) else Color(0xFF0F172A),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSel) Color(0xFF38BDF8) else Color(0xFF334155)
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { selectedSourceId = src.id }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = when (src.kind) {
                                                "script" -> Icons.Default.Javascript
                                                "stylesheet" -> Icons.Default.Style
                                                else -> Icons.Default.Code
                                            },
                                            contentDescription = src.kind,
                                            tint = badgeColor,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = src.name,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.5.sp,
                                            color = if (isSel) Color(0xFFF8FAFC) else Color(0xFF94A3B8),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        if (activeSrc != null) {
                            Text(
                                text = "${activeSrc.url} (${activeSrc.sizeBytes} bytes)",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .horizontalScroll(rememberScrollState())
                                    .padding(8.dp)
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = activeSrc.content,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                        color = Color(0xFFCBD5E1)
                                    )
                                }
                            }
                        }
                    }
                }

                // 3: Network Inspector with Filters + Click-to-Inspect Modal
                3 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F172A))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            listOf("ALL", "fetch", "xhr", "document", "script", "stylesheet", "image").forEach { f ->
                                val sel = networkFilter == f
                                Text(
                                    text = f.uppercase(),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.5.sp,
                                    color = if (sel) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (sel) Color(0xFF1E293B) else Color.Transparent)
                                        .clickable { networkFilter = f }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Clear",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFFFCA5A5),
                            modifier = Modifier
                                .clickable { controller.clearNetwork() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    val filteredNet = remember(state.networkLogs, networkFilter) {
                        val base = state.networkLogs.reversed()
                        if (networkFilter == "ALL") base
                        else base.filter { it.resourceType.equals(networkFilter, ignoreCase = true) }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredNet, key = { it.id }) { req ->
                            val statusColor = when {
                                req.status == 0 || req.status >= 400 -> Color(0xFFFCA5A5)
                                req.status in 300..399 -> Color(0xFFFDE68A)
                                else -> Color(0xFF86EFAC)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF1E293B).copy(alpha = 0.65f))
                                    .clickable { onInspectNetwork(req) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${req.method} ${req.status}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.5.sp,
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = req.resourceType,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = Color(0xFF94A3B8)
                                )
                                Text(
                                    text = req.url,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.5.sp,
                                    color = Color(0xFFE2E8F0),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (req.durationMs > 0) {
                                    Text(
                                        text = "${req.durationMs}ms",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                }
                            }
                        }
                    }
                }

                // 4: Storage (Cookies / localStorage / sessionStorage)
                4 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Cookies • localStorage • sessionStorage",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Clear All",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFFFCA5A5),
                            modifier = Modifier
                                .clickable { controller.clearBrowsingData(context) }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                        Text(
                            text = "Refresh",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFF38BDF8),
                            modifier = Modifier
                                .clickable { scope.launch { controller.refreshDevToolsStorage(context) } }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        SelectionContainer {
                            Text(
                                text = state.lastStorageDump.ifBlank { "Tap 'Refresh' to inspect cookies & browser storage." },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }
                }

                // 5: Agent Trace
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (state.agentActions.isEmpty()) {
                            item {
                                Text(
                                    text = "এজেন্ট যখন ব্রাউজারে কাজ করবে, তখন প্রতিটি অ্যাকশন এখানে লাইভ দেখা যাবে।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        } else {
                            items(state.agentActions.reversed(), key = { it.id }) { act ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF1E293B),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(
                                            text = "${act.toolName}: ${act.summary}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (act.success) Color(0xFF86EFAC) else Color(0xFFFCA5A5)
                                        )
                                        if (act.detail.isNotBlank()) {
                                            Text(
                                                text = act.detail,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.5.sp,
                                                color = Color(0xFF94A3B8),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChromeSiteInfoDialog(
    url: String,
    host: String,
    isSecure: Boolean,
    desktopMode: Boolean,
    onToggleDesktop: () -> Unit,
    onOpenDevTools: () -> Unit,
    onClearSiteData: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("browser_site_info_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isSecure) SuccessGreen.copy(alpha = 0.14f)
                        else Color(0xFFD97706).copy(alpha = 0.16f),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isSecure) Icons.Default.Lock else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (isSecure) SuccessGreen else Color(0xFFD97706),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = host.ifBlank { "Site Info" },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isSecure) "Connection is secure (HTTPS)" else "Connection is not secure (HTTP)",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSecure) SuccessGreen else Color(0xFFD97706)
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Text(
                    text = url,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                HorizontalDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggleDesktop() }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.DesktopWindows, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (desktopMode) "Desktop View সক্রিয়" else "Mobile View সক্রিয়",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Change",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenDevTools() }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.BugReport, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Open Chrome DevTools",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedButton(
                    onClick = onClearSiteData,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cookies ও Site Data মুছুন", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun NetworkEntryDetailDialog(
    entry: DevToolsNetworkEntry,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0F172A),
            contentColor = Color(0xFFE2E8F0),
            border = BorderStroke(1.dp, Color(0xFF334155)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("devtools_network_detail_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${entry.method} • HTTP ${entry.status}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (entry.status in 200..299) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF94A3B8))
                    }
                }
                Text(
                    text = "Type: ${entry.resourceType} • Initiator: ${entry.initiator} • Time: ${entry.durationMs}ms",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = Color(0xFF94A3B8)
                )
                SelectionContainer {
                    Text(
                        text = entry.url,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.5.sp,
                        color = Color(0xFF38BDF8)
                    )
                }
                if (entry.requestHeaders.isNotBlank()) {
                    HorizontalDivider(color = Color(0xFF334155))
                    Text(
                        text = "Request Headers",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFCBD5E1)
                    )
                    SelectionContainer {
                        Text(
                            text = entry.requestHeaders,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Request URL", entry.url))
                            Toast.makeText(context, "URL কপি হয়েছে", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("Copy URL", color = Color(0xFF38BDF8))
                    }
                }
            }
        }
    }
}

@Composable
private fun ChromeTabGridDialog(
    state: SessionBrowserUiState,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .testTag("chrome_tab_switcher_overlay")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Chrome Tab Switcher Top Bar
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onNewTab,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("chrome_new_tab_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New tab")
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = "${state.tabs.size} tabs",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close tab switcher")
                        }
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(state.tabs, key = { it.id }) { tab ->
                        val active = tab.id == state.activeTabId
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (active) 2.5.dp else 1.dp,
                                color = if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            ),
                            tonalElevation = if (active) 4.dp else 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectTab(tab.id) }
                                .testTag("chrome_tab_card_${tab.id}")
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Tab Card Title Header
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                            else MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                        .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (tab.isSecure) Icons.Default.Public else Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = if (active) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = tab.title.ifBlank { "New Tab" },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onCloseTab(tab.id) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Close tab",
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                // Tab Preview Body
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = tab.url,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (active) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.primary
                                            ) {
                                                Text(
                                                    text = "Active",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (tab.desktopMode) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer
                                            ) {
                                                Text(
                                                    text = "Desktop",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarksAndHistoryDialog(
    state: SessionBrowserUiState,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 540.dp)
                .heightIn(max = 580.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "বুকমার্ক ও হিস্টোরি",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Bookmarks (${state.bookmarks.size})" to Icons.Default.Star,
                        "History (${state.history.size})" to Icons.Default.History
                    ).forEachIndexed { idx, (label, icon) ->
                        val active = tabIndex == idx
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { tabIndex = idx }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp))
                                Text(label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    if (tabIndex == 0) {
                        if (state.bookmarks.isEmpty()) {
                            item {
                                Text(
                                    text = "কোনো বুকমার্ক সেভ করা নেই। ৩-ডট মেনুর Star আইকনে ট্যাপ করে বুকমার্ক যোগ করুন।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(state.bookmarks, key = { "${it.url}_${it.addedAt}" }) { bm ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onOpenUrl(bm.url) }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            bm.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            bm.url,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        if (state.history.isEmpty()) {
                            item {
                                Text(
                                    text = "এখনো কোনো ব্রাউজিং হিস্টোরি নেই।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(state.history, key = { "${it.url}_${it.visitedAt}" }) { h ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onOpenUrl(h.url) }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            h.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            h.url,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
