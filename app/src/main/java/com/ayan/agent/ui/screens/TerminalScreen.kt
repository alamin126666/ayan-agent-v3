package com.ayan.agent.ui.screens

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.util.Log
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardHide
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ayan.agent.R
import com.ayan.agent.TerminalSessionEntry
import com.ayan.agent.TermuxSessionService
import com.ayan.agent.data.AyanTerminalBanner
import com.ayan.agent.data.ParsedProgress
import com.ayan.agent.data.ProotSession
import com.ayan.agent.mtmanager.TerminalNavigationBridge
import com.ayan.agent.ui.theme.JetBrainsMonoFontFamily
import com.ayan.agent.ui.theme.TerminalGreen
import com.termux.terminal.KeyHandler
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private object TerminalAvailabilityCache {
    @Volatile
    var cachedAvailable: Boolean? = null
}

private val AuroraObsidian = Color(0xFF06040F)
private val AuroraHeaderBg = Color(0xFF0D091D)
private val AuroraDockBg = Color(0xFF0A0717)
private val AuroraKeyBg = Color(0xFF15102E)
private val AuroraKeyBorder = Color(0xFF332663)
private val AuroraMint = Color(0xFF00F5D4)
private val AuroraCyan = Color(0xFF38BDF8)
private val AuroraViolet = Color(0xFFA855F7)

@Composable
private fun AuroraSweepDivider(
    phase: Float,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
    ) {
        drawRect(color = Color(0xFF1F1642))
        val beamWidth = size.width * 0.42f
        val startX = (size.width + beamWidth) * phase - beamWidth
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    AuroraViolet.copy(alpha = 0.85f),
                    AuroraMint.copy(alpha = 0.95f),
                    AuroraCyan.copy(alpha = 0.85f),
                    Color.Transparent
                ),
                startX = startX,
                endX = startX + beamWidth
            )
        )
    }
}

@Composable
private fun AuroraTerminalLogo(
    rotationDeg: Float,
    pulse: Float
) {
    Box(
        modifier = Modifier.size(30.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            rotate(degrees = rotationDeg, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            AuroraMint,
                            AuroraCyan,
                            AuroraViolet,
                            AuroraMint
                        )
                    ),
                    radius = (size.minDimension / 2f) - 1.dp.toPx(),
                    style = Stroke(width = (1.6f + 0.5f * pulse).dp.toPx())
                )
            }
        }
        Image(
            painter = painterResource(id = R.drawable.app_icon),
            contentDescription = "Ayan Agent",
            modifier = Modifier
                .size(23.dp)
                .clip(CircleShape)
        )
    }
}

class TerminalViewModel(application: Application) : AndroidViewModel(application) {
    val lines = mutableStateListOf<String>()
    var workDir by mutableStateOf(application.filesDir.absolutePath)
    var running by mutableStateOf(false)

    init {
        resetWithBanner()
    }

    fun resetWithBanner() {
        lines.clear()
        lines.addAll(AyanTerminalBanner.fallbackBannerLines())
    }

    fun clear() = resetWithBanner()

    private fun appendCappedLines(batch: List<String>) {
        if (batch.isEmpty()) return
        lines.addAll(batch)
        if (lines.size > 500) {
            lines.removeRange(0, lines.size - 500)
        }
    }

    fun runCommand(raw: String) {
        val cmd = raw.trim()
        if (cmd.isEmpty() || running) return
        if (cmd == "clear" || cmd == "cls") {
            resetWithBanner()
            return
        }
        appendCappedLines(listOf("$ $cmd"))
        if (cmd.startsWith("cd ")) {
            val target = cmd.removePrefix("cd ").trim()
            val next = if (target.startsWith("/")) File(target) else File(workDir, target)
            if (next.isDirectory) {
                workDir = next.absolutePath
                appendCappedLines(listOf("work dir: $workDir"))
            } else {
                appendCappedLines(listOf("cd: no such directory: $target"))
            }
            return
        }
        running = true
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    val process = ProcessBuilder("sh", "-c", cmd)
                        .directory(File(workDir))
                        .redirectErrorStream(true)
                        .start()
                    val pending = mutableListOf<String>()
                    var lastFlushMs = System.currentTimeMillis()
                    process.inputStream.bufferedReader().useLines { seq ->
                        seq.forEach { line ->
                            pending.add(line)
                            val now = System.currentTimeMillis()
                            if (pending.size >= 20 || now - lastFlushMs >= 40L) {
                                val batch = pending.toList()
                                pending.clear()
                                lastFlushMs = now
                                withContext(Dispatchers.Main) { appendCappedLines(batch) }
                            }
                        }
                    }
                    val tailBatch = pending.toList()
                    val code = process.waitFor()
                    withContext(Dispatchers.Main) {
                        appendCappedLines(tailBatch + "[exit $code]")
                        running = false
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        appendCappedLines(listOf("Error: ${e.message}"))
                        running = false
                    }
                }
            }
        }
    }
}

private data class ExtraKeySpec(
    val id: String,
    val label: String,
    val keyCode: Int? = null,
    val charCodePoint: Int? = null,
    val isModifier: Boolean = false
)

// Clean 2-row Termux extra-keys layout: arrows use real Android KeyCodes via TerminalView.handleKeyCode
private val EXTRA_KEYS_ROW_1 = listOf(
    ExtraKeySpec("esc", "ESC", keyCode = KeyEvent.KEYCODE_ESCAPE),
    ExtraKeySpec("slash", "/", charCodePoint = '/'.code),
    ExtraKeySpec("dash", "-", charCodePoint = '-'.code),
    ExtraKeySpec("home", "HOME", keyCode = KeyEvent.KEYCODE_MOVE_HOME),
    ExtraKeySpec("up", "↑", keyCode = KeyEvent.KEYCODE_DPAD_UP),
    ExtraKeySpec("end", "END", keyCode = KeyEvent.KEYCODE_MOVE_END),
    ExtraKeySpec("pgup", "PGUP", keyCode = KeyEvent.KEYCODE_PAGE_UP),
    ExtraKeySpec("pipe", "|", charCodePoint = '|'.code)
)

private val EXTRA_KEYS_ROW_2 = listOf(
    ExtraKeySpec("tab", "TAB", keyCode = KeyEvent.KEYCODE_TAB),
    ExtraKeySpec("ctrl", "CTRL", isModifier = true),
    ExtraKeySpec("alt", "ALT", isModifier = true),
    ExtraKeySpec("left", "←", keyCode = KeyEvent.KEYCODE_DPAD_LEFT),
    ExtraKeySpec("down", "↓", keyCode = KeyEvent.KEYCODE_DPAD_DOWN),
    ExtraKeySpec("right", "→", keyCode = KeyEvent.KEYCODE_DPAD_RIGHT),
    ExtraKeySpec("pgdn", "PGDN", keyCode = KeyEvent.KEYCODE_PAGE_DOWN),
    ExtraKeySpec("kbd", "KBD")
)

@Composable
fun TerminalScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var runtimeReady by remember { mutableStateOf(TerminalAvailabilityCache.cachedAvailable) }

    LaunchedEffect(Unit) {
        if (runtimeReady != true) {
            val available = withContext(Dispatchers.IO) {
                val appCtx = context.applicationContext
                if (!com.ayan.agent.data.TermuxBootstrap.isInstalled(appCtx.filesDir) &&
                    com.ayan.agent.data.TermuxBootstrap.hasBundledBootstrap(appCtx)
                ) {
                    com.ayan.agent.data.TermuxBootstrap.ensurePreinstalled(appCtx)
                }
                if (com.ayan.agent.data.TermuxBootstrap.isInstalled(appCtx.filesDir)) {
                    ProotSession.prepareGuestFiles(appCtx)
                }
                ProotSession.isAvailable(appCtx)
            }
            TerminalAvailabilityCache.cachedAvailable = available
            runtimeReady = available
        }
    }

    AnimatedContent(
        targetState = runtimeReady,
        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
        modifier = modifier.fillMaxSize(),
        label = "terminalMode"
    ) { ready ->
        when (ready) {
            null -> Box(
                modifier = Modifier.fillMaxSize().background(AuroraObsidian),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator(color = AuroraMint) }
            true -> RealTerminalScreen(Modifier.fillMaxSize())
            false -> FallbackTerminalScreen(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun RealTerminalScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val hostView = LocalView.current
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0

    var service by remember { mutableStateOf<TermuxSessionService?>(null) }
    var sessions by remember { mutableStateOf<List<TerminalSessionEntry>>(emptyList()) }
    var activeSessionId by remember { mutableStateOf<String?>(null) }
    var alive by remember { mutableStateOf(false) }
    var terminalProgress by remember { mutableStateOf<ParsedProgress?>(null) }
    var terminalViewRef by remember { mutableStateOf<TerminalView?>(null) }
    var ctrlActive by remember { mutableStateOf(false) }
    var altActive by remember { mutableStateOf(false) }
    var copyMode by remember { mutableStateOf(false) }

    val baseTextSizePx = remember(context) {
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            13.5f,
            context.resources.displayMetrics
        ).toInt().coerceAtLeast(22)
    }

    fun showKeyboard() {
        terminalViewRef?.let { view ->
            view.requestFocus()
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    fun hideKeyboard() {
        terminalViewRef?.let { view ->
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(view.windowToken, 0)
        }
    }

    fun writeBytes(bytes: ByteArray) {
        service?.activeSession()?.write(bytes, 0, bytes.size)
    }

    fun pasteFromClipboard() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val text = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        if (text.isNotEmpty()) {
            writeBytes(text.toByteArray())
        }
    }

    fun copySelectionFromTerminal() {
        val selected = terminalViewRef?.getSelectedText().orEmpty()
        if (selected.isNotEmpty()) {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Ayan Terminal", selected))
        }
        terminalViewRef?.stopTextSelectionMode()
        copyMode = false
    }

    fun createNewSessionWithForeground() {
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, TermuxSessionService::class.java)
            )
        }
        service?.createNewSession()
    }

    fun dispatchExtraKey(spec: ExtraKeySpec) {
        when (spec.id) {
            "ctrl" -> ctrlActive = !ctrlActive
            "alt" -> altActive = !altActive
            "kbd" -> if (imeVisible) hideKeyboard() else showKeyboard()
            else -> {
                val ctrlDown = ctrlActive
                val altDown = altActive
                var keyMod = 0
                if (ctrlDown) keyMod = keyMod or KeyHandler.KEYMOD_CTRL
                if (altDown) keyMod = keyMod or KeyHandler.KEYMOD_ALT

                val keyCode = spec.keyCode
                val charCp = spec.charCodePoint
                if (keyCode != null) {
                    val view = terminalViewRef
                    val handled = if (view != null && view.mTermSession != null && view.mTermSession.emulator != null) {
                        view.handleKeyCode(keyCode, keyMod)
                    } else {
                        false
                    }
                    if (!handled) {
                        val fallbackSeq = KeyHandler.getCode(keyCode, keyMod, false, false)
                        if (fallbackSeq != null) {
                            service?.activeSession()?.write(fallbackSeq)
                        }
                    }
                    view?.invalidate()
                } else if (charCp != null) {
                    val view = terminalViewRef
                    if (view != null && view.mTermSession != null) {
                        view.inputCodePoint(0, charCp, ctrlDown, altDown)
                        view.invalidate()
                    } else {
                        service?.activeSession()?.writeCodePoint(altDown, charCp)
                    }
                }

                if (ctrlActive) ctrlActive = false
                if (altActive) altActive = false
            }
        }
    }

    DisposableEffect(Unit) {
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, TermuxSessionService::class.java)
            )
        }
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val svc = (binder as TermuxSessionService.LocalBinder).service()
                service = svc
                svc.createSessionIfNeeded()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                service = null
            }
        }
        val bound = runCatching {
            context.bindService(
                Intent(context, TermuxSessionService::class.java),
                connection,
                Context.BIND_AUTO_CREATE
            )
        }.getOrDefault(false)
        onDispose {
            service?.attachView(null)
            if (bound) {
                runCatching { context.unbindService(connection) }
            }
        }
    }

    LaunchedEffect(service) {
        val svc = service ?: return@LaunchedEffect
        launch { svc.sessions.collect { sessions = it } }
        launch { svc.activeSessionId.collect { activeSessionId = it } }
        launch { svc.sessionAlive.collect { alive = it } }
        launch { svc.terminalProgress.collect { terminalProgress = it } }
    }

    val pendingCdPath by TerminalNavigationBridge.pendingCdPath.collectAsState()
    LaunchedEffect(pendingCdPath, service, sessions.size) {
        val targetPath = pendingCdPath ?: return@LaunchedEffect
        val svc = service ?: return@LaunchedEffect
        svc.createSessionIfNeeded()
        val session = svc.activeSession() ?: return@LaunchedEffect
        val escaped = targetPath.replace("'", "'\\''")
        session.write("cd '$escaped'\n")
        TerminalNavigationBridge.pendingCdPath.value = null
    }

    val viewClient = remember {
        object : TerminalViewClient {
            override fun onScale(scale: Float): Float {
                val clamped = scale.coerceIn(0.6f, 2.5f)
                terminalViewRef?.setTextSize((baseTextSizePx * clamped).toInt().coerceAtLeast(16))
                return clamped
            }

            override fun onSingleTapUp(e: MotionEvent) {
                if (copyMode) {
                    terminalViewRef?.stopTextSelectionMode()
                } else {
                    showKeyboard()
                }
            }

            override fun shouldBackButtonBeMappedToEscape() = false
            override fun shouldEnforceCharBasedInput() = true
            override fun shouldUseCtrlSpaceWorkaround() = false
            override fun isTerminalViewSelected() = true
            override fun copyModeChanged(isCopyMode: Boolean) {
                copyMode = isCopyMode
            }
            override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession) = false
            override fun onKeyUp(keyCode: Int, e: KeyEvent) = false
            override fun onLongPress(event: MotionEvent) = false
            override fun readControlKey() = ctrlActive
            override fun readAltKey() = altActive
            override fun readShiftKey() = false
            override fun readFnKey() = false
            override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession): Boolean {
                if (ctrlActive) ctrlActive = false
                if (altActive) altActive = false
                return false
            }

            override fun onEmulatorSet() = Unit
            override fun logError(tag: String, message: String) { Log.e(tag, message) }
            override fun logWarn(tag: String, message: String) { Log.w(tag, message) }
            override fun logInfo(tag: String, message: String) { Log.i(tag, message) }
            override fun logDebug(tag: String, message: String) { Log.d(tag, message) }
            override fun logVerbose(tag: String, message: String) { Log.v(tag, message) }
            override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {
                Log.e(tag, message, e)
            }
            override fun logStackTrace(tag: String, e: Exception) { Log.e(tag, "", e) }
        }
    }

    val auroraTransition = rememberInfiniteTransition(label = "terminal_aurora_anim")
    val auroraSweep by auroraTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aurora_sweep"
    )
    val auroraPulse by auroraTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aurora_pulse"
    )
    val logoOrbitDeg by auroraTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "logo_orbit"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AuroraObsidian)
            .statusBarsPadding()
            .imePadding()
    ) {
        // ── Animated Neon Aurora Top Chrome ─────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(AuroraHeaderBg, Color(0xFF140D2D), Color(0xFF0A1429))
                    )
                )
                .drawBehind {
                    val beamX = size.width * auroraSweep
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                AuroraViolet.copy(alpha = 0.22f + 0.10f * auroraPulse),
                                Color.Transparent
                            ),
                            center = Offset(beamX, size.height * 0.5f),
                            radius = size.width * 0.35f
                        ),
                        radius = size.width * 0.35f,
                        center = Offset(beamX, size.height * 0.5f)
                    )
                }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AuroraTerminalLogo(rotationDeg = logoOrbitDeg, pulse = auroraPulse)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Ayan Terminal",
                        color = Color.White,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = AuroraMint.copy(alpha = 0.14f + 0.08f * auroraPulse),
                        modifier = Modifier.border(
                            1.dp,
                            AuroraMint.copy(alpha = 0.45f + 0.30f * auroraPulse),
                            RoundedCornerShape(999.dp)
                        )
                    ) {
                        Text(
                            text = "AURORA",
                            color = AuroraMint,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .graphicsLayer {
                                val s = 0.85f + 0.35f * auroraPulse
                                scaleX = s
                                scaleY = s
                            }
                            .clip(CircleShape)
                            .background(if (alive) AuroraMint else Color(0xFFF59E0B))
                    )
                    Text(
                        text = if (alive) "${sessions.size} Session${if (sessions.size == 1) "" else "s"} Live" else "Idle",
                        color = Color(0xFFA5B4FC),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp
                    )
                    if (ctrlActive) {
                        ModifierArmedPill("CTRL")
                    }
                    if (altActive) {
                        ModifierArmedPill("ALT")
                    }
                }
            }

            IconButton(
                onClick = {
                    hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    pasteFromClipboard()
                },
                modifier = Modifier.size(34.dp).testTag("terminal_paste_button")
            ) {
                Icon(
                    imageVector = Icons.Default.ContentPaste,
                    contentDescription = "Paste",
                    tint = Color(0xFFC4B5FD),
                    modifier = Modifier.size(17.dp)
                )
            }
            IconButton(
                onClick = {
                    hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    writeBytes(byteArrayOf(0x0C)) // Ctrl+L clear
                },
                modifier = Modifier.size(34.dp).testTag("terminal_clear_button")
            ) {
                Icon(
                    imageVector = Icons.Default.CleaningServices,
                    contentDescription = "Clear Screen",
                    tint = Color(0xFFC4B5FD),
                    modifier = Modifier.size(17.dp)
                )
            }
            IconButton(
                onClick = {
                    if (imeVisible) hideKeyboard() else showKeyboard()
                },
                modifier = Modifier.size(34.dp).testTag("terminal_header_kbd_button")
            ) {
                Icon(
                    imageVector = if (imeVisible) Icons.Default.KeyboardHide else Icons.Default.Keyboard,
                    contentDescription = if (imeVisible) "Hide keyboard" else "Show keyboard",
                    tint = AuroraMint,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (sessions.isNotEmpty()) {
                IconButton(
                    onClick = {
                        hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        service?.exitAllSessions()
                    },
                    modifier = Modifier.size(34.dp).testTag("terminal_exit_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = "Exit all sessions",
                        tint = Color(0xFFF87171),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        AuroraSweepDivider(phase = auroraSweep)

        // ── Unlimited Multi-Session Tab Strip ───────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AuroraDockBg)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                sessions.forEach { entry ->
                    val isSelected = entry.id == activeSessionId
                    SessionTabChip(
                        entry = entry,
                        selected = isSelected,
                        onSelect = {
                            hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            service?.switchSession(entry.id)
                        },
                        onClose = {
                            hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            service?.closeSession(entry.id)
                        }
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = AuroraViolet.copy(alpha = 0.22f),
                modifier = Modifier
                    .border(
                        1.dp,
                        AuroraMint.copy(alpha = 0.55f + 0.30f * auroraPulse),
                        RoundedCornerShape(8.dp)
                    )
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        createNewSessionWithForeground()
                    }
                    .testTag("terminal_new_session_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "New session",
                        tint = AuroraMint,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "New",
                        color = Color.White,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        AuroraSweepDivider(phase = (auroraSweep + 0.35f) % 1f)

        // ── Long-Press Text Selection Banner ────────────────────────────────────
        AnimatedVisibility(
            visible = copyMode,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Text Selection চালু — হ্যান্ডেল টেনে Copy চাপুন",
                    color = Color(0xFFE2E8F0),
                    fontSize = 11.5.sp,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { copySelectionFromTerminal() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                        Text("Copy", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(
                    onClick = {
                        terminalViewRef?.stopTextSelectionMode()
                        copyMode = false
                    },
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close selection", tint = Color(0xFFCBD5E1), modifier = Modifier.size(15.dp))
                }
            }
        }

        // ── Interactive PTY Canvas with Always-On Aurora Edge Glow ──────────────
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(AuroraObsidian)
                .drawBehind {
                    // Subtle animated neon edge glow framing the PTY terminal
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                AuroraViolet.copy(alpha = 0.14f + 0.10f * auroraPulse),
                                Color.Transparent,
                                Color.Transparent,
                                AuroraMint.copy(alpha = 0.12f + 0.10f * (1f - auroraPulse))
                            )
                        )
                    )
                }
                .padding(2.dp)
        ) {
            val currentSession = remember(sessions, activeSessionId, service) {
                sessions.firstOrNull { it.id == activeSessionId }?.session ?: service?.activeSession()
            }

            AndroidView(
                factory = { ctx ->
                    TerminalView(ctx, null).apply {
                        setBackgroundColor(android.graphics.Color.parseColor("#06040F"))
                        setTerminalViewClient(viewClient)
                        setTextSize(baseTextSizePx)
                        isFocusableInTouchMode = true
                        requestFocus()
                        terminalViewRef = this
                    }
                },
                update = { view ->
                    terminalViewRef = view
                    service?.attachView(view)
                    if (currentSession != null && view.mTermSession !== currentSession) {
                        view.attachSession(currentSession)
                        view.onScreenUpdated()
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (service != null && !alive) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xE6111827))
                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(18.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "সব সেশন বন্ধ হয়েছে",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { createNewSessionWithForeground() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("terminal_restart_session_button")
                    ) {
                        Text("নতুন সেশন চালু করুন")
                    }
                }
            }
        }

        // ── Live Download / Install Progress Strip (MB/KB + %) ──────────────────
        AnimatedVisibility(
            visible = terminalProgress != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            terminalProgress?.let { prog ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("terminal_live_progress_strip"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = prog.summary,
                            color = TerminalGreen,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${prog.percent}%",
                            color = Color.White,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { prog.fraction.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
            }
        }

        // ── Clean 2-Row Extra-Keys Dock (no CTRL popup, moves flush above IME) ─
        AuroraSweepDivider(phase = (auroraSweep + 0.65f) % 1f)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AuroraDockBg)
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .testTag("terminal_extra_keys_dock"),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ExtraKeysGridRow(
                keys = EXTRA_KEYS_ROW_1,
                ctrlActive = ctrlActive,
                altActive = altActive,
                imeVisible = imeVisible,
                onKeyPress = { spec ->
                    hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    dispatchExtraKey(spec)
                }
            )
            ExtraKeysGridRow(
                keys = EXTRA_KEYS_ROW_2,
                ctrlActive = ctrlActive,
                altActive = altActive,
                imeVisible = imeVisible,
                onKeyPress = { spec ->
                    hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    dispatchExtraKey(spec)
                }
            )
        }
    }
}

@Composable
private fun SessionTabChip(
    entry: TerminalSessionEntry,
    selected: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    val bgColor = if (selected) AuroraViolet.copy(alpha = 0.24f) else AuroraKeyBg
    val borderColor = if (selected) AuroraMint.copy(alpha = 0.85f) else AuroraKeyBorder
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onSelect)
            .padding(start = 9.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .testTag("terminal_session_tab_${entry.number}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = "#${entry.number}",
            color = if (selected) Color.White else Color(0xFF94A3B8),
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .clickable(onClick = onClose)
                .testTag("terminal_close_session_${entry.number}"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close session ${entry.number}",
                tint = if (selected) Color(0xFFE2E8F0) else Color(0xFF64748B),
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
private fun ExtraKeysGridRow(
    keys: List<ExtraKeySpec>,
    ctrlActive: Boolean,
    altActive: Boolean,
    imeVisible: Boolean,
    onKeyPress: (ExtraKeySpec) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        keys.forEach { spec ->
            val active = (spec.id == "ctrl" && ctrlActive) || (spec.id == "alt" && altActive)
            ExtraKeyCapButton(
                spec = spec,
                active = active,
                imeVisible = imeVisible,
                onClick = { onKeyPress(spec) }
            )
        }
    }
}

@Composable
private fun RowScope.ExtraKeyCapButton(
    spec: ExtraKeySpec,
    active: Boolean,
    imeVisible: Boolean,
    onClick: () -> Unit
) {
    val bgColor = when {
        active -> AuroraViolet
        spec.isModifier -> Color(0xFF201645)
        else -> AuroraKeyBg
    }
    val borderColor = when {
        active -> AuroraMint
        spec.isModifier -> Color(0xFF533AA6)
        else -> AuroraKeyBorder
    }

    Box(
        modifier = Modifier
            .weight(1f)
            .height(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag("terminal_key_${spec.id}"),
        contentAlignment = Alignment.Center
    ) {
        if (spec.id == "kbd") {
            Icon(
                imageVector = if (imeVisible) Icons.Default.KeyboardHide else Icons.Default.Keyboard,
                contentDescription = if (imeVisible) "Hide keyboard" else "Show keyboard",
                tint = Color(0xFFE2E8F0),
                modifier = Modifier.size(16.dp)
            )
        } else {
            Text(
                text = spec.label,
                color = if (active) Color.White else Color(0xFFE2E8F0),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = if (spec.label.length >= 4) 10.5.sp else 14.sp,
                fontWeight = if (active || spec.isModifier) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ModifierArmedPill(label: String) {
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
        modifier = Modifier.border(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
            RoundedCornerShape(5.dp)
        )
    ) {
        Text(
            text = label,
            color = Color.White,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun FallbackTerminalScreen(modifier: Modifier = Modifier) {
    val vm: TerminalViewModel = viewModel()
    val hostView = LocalView.current
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val pendingCdPath by TerminalNavigationBridge.pendingCdPath.collectAsState()
    LaunchedEffect(pendingCdPath) {
        val targetPath = pendingCdPath ?: return@LaunchedEffect
        val dir = File(targetPath)
        if (dir.isDirectory) {
            vm.workDir = dir.absolutePath
            vm.runCommand("pwd")
        }
        TerminalNavigationBridge.pendingCdPath.value = null
    }

    LaunchedEffect(vm.lines.size) {
        if (vm.lines.isNotEmpty()) {
            listState.scrollToItem(vm.lines.lastIndex)
        }
    }

    val fallbackAurora = rememberInfiniteTransition(label = "fallback_aurora")
    val sweep by fallbackAurora.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fallback_sweep"
    )
    val pulse by fallbackAurora.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "fallback_pulse"
    )
    val logoOrbit by fallbackAurora.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fallback_orbit"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AuroraObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Custom Ayan Agent Aurora Terminal Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(AuroraHeaderBg, Color(0xFF140D2D), Color(0xFF0A1429))
                    )
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AuroraTerminalLogo(rotationDeg = logoOrbit, pulse = pulse)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Ayan Terminal",
                color = Color.White,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    vm.clear()
                },
                modifier = Modifier
                    .size(34.dp)
                    .testTag("fallback_terminal_clear_button")
            ) {
                Icon(
                    imageVector = Icons.Default.CleaningServices,
                    contentDescription = "Clear Screen",
                    tint = AuroraMint,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
        AuroraSweepDivider(phase = sweep)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                AuroraViolet.copy(alpha = 0.14f + 0.08f * pulse),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.25f, size.height * 0.25f),
                            radius = size.width * 0.65f
                        ),
                        radius = size.width * 0.65f,
                        center = Offset(size.width * 0.25f, size.height * 0.25f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                AuroraMint.copy(alpha = 0.10f + 0.08f * (1f - pulse)),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.80f, size.height * 0.72f),
                            radius = size.width * 0.55f
                        ),
                        radius = size.width * 0.55f,
                        center = Offset(size.width * 0.80f, size.height * 0.72f)
                    )
                }
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            items(vm.lines) { line ->
                val isBannerLine = line.startsWith("╔") || line.startsWith("╠") ||
                    line.startsWith("║") || line.startsWith("╚")
                Text(
                    text = line,
                    color = when {
                        line.contains("MD ALAMIN") -> Color(0xFFFBBF24)
                        line.contains("@BDALAMINHACKER") -> AuroraMint
                        isBannerLine -> AuroraCyan
                        else -> TerminalGreen
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = if (isBannerLine) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 13.sp
                )
            }
        }

        AuroraSweepDivider(phase = (sweep + 0.5f) % 1f)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AuroraDockBg)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "◈❯ ",
                color = AuroraMint,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(
                    color = Color.White,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 14.sp
                ),
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onDone = {
                        vm.runCommand(input)
                        input = ""
                    }
                )
            )
        }
    }
}
