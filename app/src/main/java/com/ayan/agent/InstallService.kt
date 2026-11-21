package com.ayan.agent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.ayan.agent.data.InstallResult
import com.ayan.agent.data.InstallState
import com.ayan.agent.data.ParsedProgress
import com.ayan.agent.data.RuntimeInstaller
import com.ayan.agent.data.Runtimes
import com.ayan.agent.data.SettingsStore
import com.ayan.agent.data.TermuxBootstrap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Foreground service that owns the entire runtime-installation flow so it
 * keeps running when the user switches apps or the screen turns off.
 *
 * Notification format (example):
 *   "Python ইনস্টল হচ্ছে… (2/5)  ████░░ 42%"
 *
 * The Setup screen binds to this service and observes the same StateFlows
 * to show live progress inside the app while it is in the foreground.
 *
 * Usage:
 *   val intent = Intent(ctx, InstallService::class.java).apply {
 *       putStringArrayListExtra(EXTRA_IDS, ArrayList(selectedIds))
 *   }
 *   ctx.startForegroundService(intent)
 *   ctx.bindService(intent, connection, BIND_AUTO_CREATE)
 */
class InstallService : Service() {

    inner class LocalBinder : Binder() {
        fun service(): InstallService = this@InstallService
    }

    private val binder = LocalBinder()
    private val scope  = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // ── State the Setup screen observes ──────────────────────────────────────
    val bootstrapState    = MutableStateFlow(InstallState.NOT_INSTALLED)
    val bootstrapProgress = MutableStateFlow(0f)
    /** Install state per runtime id */
    val states    = MutableStateFlow(Runtimes.all.associate { it.id to InstallState.NOT_INSTALLED })
    /** Progress (0..1) per runtime id */
    val progressF = MutableStateFlow(Runtimes.all.associate { it.id to 0f })
    val log       = MutableStateFlow(emptyList<String>())
    val isInstalling = MutableStateFlow(false)
    val isDone       = MutableStateFlow(false)
    val pkgMissing   = MutableStateFlow(false)
    // ─────────────────────────────────────────────────────────────────────────

    private val nm by lazy { getSystemService(NOTIFICATION_SERVICE) as NotificationManager }
    private val notifLock = Any()
    private var currentTitle = "Ayan Agent সেটআপ"
    private var currentSummary = "ইনস্টলেশন শুরু হচ্ছে…"
    private var currentProgress = 0
    private var currentMax = 0
    private var currentIndeterminate = true
    private var lastNotifAtMs = 0L

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startInForegroundNow()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val ids = intent?.getStringArrayListExtra(EXTRA_IDS)
        if (ids == null) {
            if (!isInstalling.value) startInForegroundNow()
            return START_NOT_STICKY
        }
        // Always ensure foreground state on startForegroundService (including retries
        // after a previous failure where stopForeground(DETACH) was called).
        if (!isInstalling.value) {
            startInForegroundNow()
            scope.launch { runInstall(ids) }
        }
        return START_NOT_STICKY
    }

    private fun startInForegroundNow() {
        val notif = synchronized(notifLock) {
            currentTitle = "Ayan Agent সেটআপ"
            currentSummary = "ইনস্টলেশন শুরু হচ্ছে…"
            currentProgress = 0
            currentMax = 0
            currentIndeterminate = true
            lastNotifAtMs = android.os.SystemClock.elapsedRealtime()
            buildNotif(
                title = currentTitle,
                summary = currentSummary,
                progress = 0,
                max = 0,
                ind = true,
                ongoing = true
            )
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIF_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIF_ID, notif)
            }
        }
    }

    // ── Core install flow ─────────────────────────────────────────────────────

    private suspend fun runInstall(selectedIds: List<String>) {
        isInstalling.value = true
        isDone.value = false
        addLog("ইনস্টলেশন শুরু হচ্ছে…")

        // ── Step 1: Ensure pre-bundled Termux rootfs is ready silently ─────────
        if (!TermuxBootstrap.isInstalled(filesDir)) {
            bootstrapState.value = InstallState.INSTALLING
            bootstrapProgress.value = 0f
            val ok = TermuxBootstrap.ensurePreinstalled(
                context = applicationContext,
                onProgress = { p -> bootstrapProgress.value = p },
                onLog = { addLog(it) }
            )
            bootstrapState.value = if (ok) InstallState.DONE else InstallState.FAILED
            if (!ok) {
                isInstalling.value = false
                updateNotif(
                    title = "প্রস্তুত করতে সমস্যা হয়েছে",
                    summary = "অ্যাপে ফিরে Retry চাপুন।",
                    progress = 0,
                    max = 0,
                    ind = false,
                    ongoing = false,
                    force = true
                )
                stopForeground(STOP_FOREGROUND_DETACH)
                return
            }
            bootstrapProgress.value = 1f
        } else {
            bootstrapState.value = InstallState.DONE
            bootstrapProgress.value = 1f
        }

        // ── Step 2: selected runtimes ─────────────────────────────────────────
        val toInstall = Runtimes.all.filter { it.id in selectedIds }
        if (toInstall.isEmpty()) { finishInstall(); return }

        val installer = RuntimeInstaller(this)
        toInstall.forEachIndexed { idx, item ->
            setState(item.id, InstallState.INSTALLING)
            setProgress(item.id, 0f)
            updateNotif(
                title = "${item.name} ইনস্টল হচ্ছে… (${idx + 1}/${toInstall.size})",
                summary = item.installCommand,
                progress = idx * 100 / toInstall.size,
                max = 100,
                ind = true,
                force = true
            )

            val result = installer.install(
                item,
                onOutput = { line ->
                    val pctFloat = parseAptPct(line)
                    if (pctFloat != null) {
                        setProgress(item.id, pctFloat)
                        val pct = (pctFloat * 100).toInt()
                        appendLogOnly(line)
                        updateNotif(
                            title = "${item.name}: $pct% (${idx + 1}/${toInstall.size})",
                            summary = line.trim(),
                            progress = pct,
                            max = 100,
                            ind = false
                        )
                    } else {
                        addLog(line)
                    }
                },
                onProgress = { p -> setProgress(item.id, p) },
                onDetail = { detail ->
                    setProgress(item.id, detail.fraction)
                    val sizePart = detail.sizeLabel?.let { " • $it" }.orEmpty()
                    updateNotif(
                        title = "${item.name}: ${detail.percent}% (${idx + 1}/${toInstall.size})$sizePart",
                        summary = detail.summary,
                        progress = detail.percent,
                        max = 100,
                        ind = false
                    )
                }
            )

            when (result) {
                InstallResult.OK             -> { setState(item.id, InstallState.DONE); setProgress(item.id, 1f) }
                InstallResult.NO_PKG_MANAGER -> { pkgMissing.value = true; setState(item.id, InstallState.FAILED) }
                InstallResult.FAILED         -> setState(item.id, InstallState.FAILED)
            }
        }

        if (toInstall.all { states.value[it.id] == InstallState.DONE }) {
            finishInstall()
        } else {
            isInstalling.value = false
            updateNotif(
                title = "কিছু ইনস্টল ব্যর্থ হয়েছে",
                summary = "অ্যাপে ফিরে Retry চাপুন।",
                progress = 0,
                max = 0,
                ind = false,
                ongoing = false,
                force = true
            )
            stopForeground(STOP_FOREGROUND_DETACH)
        }
    }

    private suspend fun finishInstall() {
        val store = SettingsStore(this)
        store.setSetupDone(true)
        store.setRuntimeBypassed(false)
        isDone.value       = true
        isInstalling.value = false
        updateNotif(
            title = "সব ইনস্টল সম্পন্ন!",
            summary = "Ayan Agent ব্যবহারের জন্য প্রস্তুত।",
            progress = 100,
            max = 100,
            ind = false,
            ongoing = false,
            force = true
        )
        stopForeground(STOP_FOREGROUND_DETACH)
        delay(500)
        stopSelf()
    }

    // ── Notification helpers ──────────────────────────────────────────────────

    private fun updateNotif(
        title: String? = null,
        summary: String? = null,
        progress: Int? = null,
        max: Int? = null,
        ind: Boolean? = null,
        ongoing: Boolean = true,
        force: Boolean = false
    ) {
        val notif = synchronized(notifLock) {
            if (title != null) currentTitle = title
            if (summary != null) currentSummary = summary
            if (progress != null) currentProgress = progress
            if (max != null) currentMax = max
            if (ind != null) currentIndeterminate = ind
            val now = android.os.SystemClock.elapsedRealtime()
            if (!force && now - lastNotifAtMs < 250L) return
            lastNotifAtMs = now
            buildNotif(currentTitle, currentSummary, currentProgress, currentMax, currentIndeterminate, ongoing)
        }
        runCatching { nm.notify(NOTIF_ID, notif) }
    }

    private fun buildNotif(
        title: String,
        summary: String,
        progress: Int,
        max: Int,
        ind: Boolean,
        ongoing: Boolean
    ): Notification {
        val pi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE
        )
        val recentLogs = log.value.takeLast(6)
        val expandedText = if (recentLogs.isEmpty()) {
            summary
        } else {
            buildString {
                append(summary)
                append("\n\n")
                append(recentLogs.joinToString("\n"))
            }
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_svg_sparkle)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText(expandedText)
            )
            .setProgress(max, progress, ind || (ongoing && max == 0))
            .setContentIntent(pi)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .build()
    }

    private fun createChannel() {
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID, "ইনস্টলেশন অগ্রগতি",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "কোন runtime ইনস্টল হচ্ছে এবং লাইভ টার্মিনাল লগ"
                setSound(null, null)
                enableVibration(false)
            }
        )
    }

    // ── State helpers (synchronized so IO callbacks never race Main) ─────────

    private fun appendLogOnly(l: String) {
        synchronized(notifLock) {
            log.value = (log.value + l).takeLast(200)
        }
    }

    private fun addLog(l: String) {
        appendLogOnly(l)
        if (isInstalling.value) {
            updateNotif(summary = l.ifBlank { null })
        }
    }

    private fun setState(id: String, s: InstallState) {
        states.value = states.value + (id to s)
    }

    private fun setProgress(id: String, p: Float) {
        progressF.value = progressF.value + (id to p)
    }

    /** apt prints "45% [2 python …]" — extract the leading percentage as 0..1. */
    private fun parseAptPct(line: String): Float? =
        Regex("""^(\d+)%""").find(line.trim())
            ?.groupValues?.getOrNull(1)
            ?.toIntOrNull()
            ?.let { it / 100f }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** Intent extra: ArrayList<String> of selected runtime IDs to install. */
        const val EXTRA_IDS   = "selected_runtime_ids"
        private const val CHANNEL_ID = "install_progress_live"
        const val NOTIF_ID    = 2
        private const val SETTINGS_NOTIF_ID = 3
        @Volatile
        private var lastExternalNotifAtMs = 0L

        fun postRuntimeProgressNotification(
            context: Context,
            title: String,
            summary: String,
            percent: Int?,
            recentLogs: List<String> = emptyList(),
            ongoing: Boolean = true,
            force: Boolean = false
        ) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (!force && ongoing && now - lastExternalNotifAtMs < 300L) return
            lastExternalNotifAtMs = now
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID, "ইনস্টলেশন অগ্রগতি",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "কোন runtime ইনস্টল হচ্ছে এবং লাইভ টার্মিনাল লগ"
                        setSound(null, null)
                        enableVibration(false)
                    }
                )
                val pi = PendingIntent.getActivity(
                    context, 0,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                    },
                    PendingIntent.FLAG_IMMUTABLE
                )
                val expanded = if (recentLogs.isEmpty()) {
                    summary
                } else {
                    summary + "\n\n" + recentLogs.takeLast(5).joinToString("\n")
                }
                val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_svg_sparkle)
                    .setContentTitle(title)
                    .setContentText(summary)
                    .setStyle(
                        NotificationCompat.BigTextStyle()
                            .setBigContentTitle(title)
                            .bigText(expanded)
                    )
                    .setContentIntent(pi)
                    .setOnlyAlertOnce(true)
                    .setOngoing(ongoing)
                    .setAutoCancel(!ongoing)
                if (percent != null) {
                    builder.setProgress(100, percent.coerceIn(0, 100), false)
                } else if (ongoing) {
                    builder.setProgress(0, 0, true)
                } else {
                    builder.setProgress(0, 0, false)
                }
                nm.notify(SETTINGS_NOTIF_ID, builder.build())
            }
        }
    }
}
