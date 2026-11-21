package com.ayan.agent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import com.ayan.agent.data.InstallProgressTracker
import com.ayan.agent.data.ParsedProgress
import com.ayan.agent.data.ProotSession
import com.ayan.agent.data.TermuxBootstrap
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TerminalSessionEntry(
    val id: String,
    val number: Int,
    val title: String,
    val session: TerminalSession
)

/**
 * Owns unlimited interactive Termux terminal sessions and keeps them alive
 * as a foreground service with a Termux-style ongoing notification and Exit button.
 */
class TermuxSessionService : Service() {

    inner class LocalBinder : Binder() {
        fun service(): TermuxSessionService = this@TermuxSessionService
    }

    private val binder = LocalBinder()
    private val sessionSeq = AtomicInteger(0)

    private var viewRef = WeakReference<TerminalView>(null)
    fun attachView(view: TerminalView?) {
        viewRef = WeakReference(view)
    }

    private val _sessions = MutableStateFlow<List<TerminalSessionEntry>>(emptyList())
    val sessions = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId = _activeSessionId.asStateFlow()

    private val _sessionAlive = MutableStateFlow(false)
    val sessionAlive = _sessionAlive.asStateFlow()

    private val _terminalProgress = MutableStateFlow<ParsedProgress?>(null)
    val terminalProgress = _terminalProgress.asStateFlow()

    @Volatile
    private var lastProgressScanMs = 0L

    val session: TerminalSession?
        get() = activeSession()

    fun activeSession(): TerminalSession? {
        val id = _activeSessionId.value
        val list = _sessions.value
        return (list.firstOrNull { it.id == id } ?: list.lastOrNull())?.session
    }

    private fun scanTerminalProgress(changedSession: TerminalSession) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastProgressScanMs < 350L) return
        lastProgressScanMs = now
        val parsed = runCatching {
            val em = changedSession.emulator ?: return@runCatching null
            val rows = em.rows
            val cols = em.columns
            val screen = em.screen ?: return@runCatching null
            val startY = (rows - 7).coerceAtLeast(0)
            val tail = screen.getSelectedText(0, startY, cols, rows)
            InstallProgressTracker.extractFromTerminalTail(tail)
        }.getOrNull()
        val prev = _terminalProgress.value
        if (parsed != prev) {
            _terminalProgress.value = parsed
            updateNotification()
        }
    }

    private val sessionClient = object : TerminalSessionClient {
        override fun onTextChanged(changedSession: TerminalSession) {
            if (activeSession() === changedSession) {
                viewRef.get()?.onScreenUpdated()
                scanTerminalProgress(changedSession)
            }
        }

        override fun onTitleChanged(changedSession: TerminalSession) {
            val newTitle = changedSession.title?.takeIf { it.isNotBlank() } ?: return
            _sessions.value = _sessions.value.map { entry ->
                if (entry.session === changedSession) entry.copy(title = newTitle) else entry
            }
        }

        override fun onSessionFinished(finishedSession: TerminalSession) {
            val remaining = _sessions.value.filterNot { it.session === finishedSession }
            _sessions.value = remaining
            if (remaining.isEmpty()) {
                _activeSessionId.value = null
                _sessionAlive.value = false
                stopForegroundAndSelf()
            } else {
                if (_activeSessionId.value !in remaining.map { it.id }) {
                    _activeSessionId.value = remaining.last().id
                }
                _sessionAlive.value = true
                updateNotification()
                viewRef.get()?.let { v ->
                    activeSession()?.let { s ->
                        v.attachSession(s)
                        v.onScreenUpdated()
                    }
                }
            }
        }

        override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("terminal", text))
        }

        override fun onPasteTextFromClipboard(session: TerminalSession?) {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val text = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: return
            session?.write(text.toByteArray(), 0, text.toByteArray().size)
        }

        override fun onBell(session: TerminalSession) = Unit

        override fun onColorsChanged(session: TerminalSession) {
            if (activeSession() === session) {
                viewRef.get()?.onScreenUpdated()
            }
        }

        override fun onTerminalCursorStateChange(state: Boolean) = Unit

        override fun setTerminalShellPid(session: TerminalSession, pid: Int) = Unit

        override fun getTerminalCursorStyle(): Int =
            TerminalEmulator.DEFAULT_TERMINAL_CURSOR_STYLE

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

    override fun onCreate() {
        super.onCreate()
        createChannel()
        ensureForegroundStarted()
    }

    private fun ensureForegroundStarted() {
        runCatching {
            val notif = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notif)
            }
        }
    }

    /** Creates an interactive login-shell session only if no sessions currently exist. */
    fun createSessionIfNeeded(): TerminalSession? {
        activeSession()?.let { return it }
        return createNewSession()
    }

    /** Creates a brand new independent terminal session (supports unlimited sessions). */
    fun createNewSession(): TerminalSession? {
        ensureForegroundStarted()
        TermuxBootstrap.ensurePreinstalledSync(applicationContext)
        ProotSession.prepareGuestFiles(this)
        val proot = ProotSession.installedBinary(this) ?: return null
        val config = ProotSession.terminalSessionConfig(
            filesDir, proot, ProotSession.loaderPath(this)
        ) ?: return null

        val created = TerminalSession(
            config.shellPath,
            TermuxBootstrap.homeDir(filesDir).absolutePath,
            config.args,
            config.env,
            TRANSCRIPT_ROWS,
            sessionClient
        )
        val num = sessionSeq.incrementAndGet()
        val entry = TerminalSessionEntry(
            id = UUID.randomUUID().toString(),
            number = num,
            title = "Session $num",
            session = created
        )
        _sessions.value = _sessions.value + entry
        _activeSessionId.value = entry.id
        _sessionAlive.value = true
        updateNotification()
        return created
    }

    fun switchSession(sessionId: String) {
        val target = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        _activeSessionId.value = target.id
        viewRef.get()?.let { v ->
            if (v.mTermSession !== target.session) {
                v.attachSession(target.session)
            }
            v.onScreenUpdated()
        }
    }

    fun closeSession(sessionId: String) {
        val entry = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        val remaining = _sessions.value.filterNot { it.id == sessionId }
        _sessions.value = remaining
        runCatching { entry.session.finishIfRunning() }

        if (remaining.isEmpty()) {
            _activeSessionId.value = null
            _sessionAlive.value = false
            stopForegroundAndSelf()
        } else {
            if (_activeSessionId.value == sessionId || _activeSessionId.value !in remaining.map { it.id }) {
                _activeSessionId.value = remaining.last().id
            }
            _sessionAlive.value = true
            updateNotification()
            viewRef.get()?.let { v ->
                activeSession()?.let { s ->
                    v.attachSession(s)
                    v.onScreenUpdated()
                }
            }
        }
    }

    /** Terminates ALL active terminal sessions and closes the notification, like Termux Exit. */
    fun exitAllSessions() {
        val all = _sessions.value
        _sessions.value = emptyList()
        _activeSessionId.value = null
        _sessionAlive.value = false
        _terminalProgress.value = null
        all.forEach { entry ->
            runCatching { entry.session.finishIfRunning() }
        }
        stopForegroundAndSelf()
    }

    @Deprecated("Use exitAllSessions() or closeSession(id)")
    fun stopSession() = exitAllSessions()

    private fun stopForegroundAndSelf() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIFICATION_ID)
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_EXIT_ALL) {
            exitAllSessions()
            return START_NOT_STICKY
        }
        ensureForegroundStarted()
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        exitAllSessions()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        val all = _sessions.value
        _sessions.value = emptyList()
        _activeSessionId.value = null
        _sessionAlive.value = false
        all.forEach { runCatching { it.session.finishIfRunning() } }
        super.onDestroy()
    }

    private fun createChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Terminal session",
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Keeps Ayan Agent terminal sessions running" }
        manager.createNotificationChannel(channel)
    }

    private fun updateNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val count = _sessions.value.size
        val prog = _terminalProgress.value
        val title = if (prog != null) {
            "Ayan Agent Terminal • ${prog.percent}%"
        } else {
            "Ayan Agent Terminal"
        }
        val contentText = prog?.summary ?: when {
            count <= 0 -> "Terminal প্রস্তুত"
            count == 1 -> "1টি সেশন চালু আছে"
            else -> "${count}টি সেশন চালু আছে"
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val exitIntent = Intent(this, TermuxSessionService::class.java).apply {
            action = ACTION_EXIT_ALL
        }
        val exitPending = PendingIntent.getService(
            this,
            1,
            exitIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_svg_sparkle)
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Exit ($count)", exitPending)
        if (prog != null) {
            builder.setProgress(100, prog.percent.coerceIn(0, 100), false)
        }
        return builder.build()
    }

    companion object {
        const val ACTION_EXIT_ALL = "com.ayan.agent.action.TERMUX_EXIT_ALL"
        private const val CHANNEL_ID = "termux_session"
        private const val NOTIFICATION_ID = 1
        private const val TRANSCRIPT_ROWS = 1000
    }
}
