package com.ayan.agent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ayan.agent.data.AgentExecutionManager
import com.ayan.agent.data.ApprovalDecision
import com.ayan.agent.data.QueuedAgentRun
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service (dataSync) that keeps AI agent execution alive in the
 * background when the user switches apps or leaves the chat screen, while
 * displaying live step/tool status, approval prompts, and a Stop action
 * directly in the Android notification shade.
 */
class AgentRunService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val nm by lazy { getSystemService(NOTIFICATION_SERVICE) as NotificationManager }
    private val lock = Any()
    private var lastUpdateMs = 0L
    private var lastKnownSessionId: String? = null
    private var isForegroundStarted = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        ensureForeground(buildStatusNotification(sessionId = lastKnownSessionId, ongoing = true))
        AgentExecutionManager.setNotificationSyncCallback {
            syncNotification(force = false)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForeground(buildStatusNotification(sessionId = lastKnownSessionId, ongoing = true))

        when (intent?.action) {
            ACTION_STOP_TASK -> {
                val sid = intent.getStringExtra(EXTRA_SESSION_ID) ?: lastKnownSessionId
                if (!sid.isNullOrBlank()) {
                    AgentExecutionManager.stopTask(this, sid)
                }
                finishIfIdle()
                return START_NOT_STICKY
            }
            ACTION_APPROVE_TASK -> {
                val sid = intent.getStringExtra(EXTRA_SESSION_ID) ?: lastKnownSessionId
                if (!sid.isNullOrBlank()) {
                    AgentExecutionManager.submitApproval(sid, ApprovalDecision.APPROVE_ONCE)
                }
                syncNotification(force = true)
                return START_STICKY
            }
            ACTION_REJECT_TASK -> {
                val sid = intent.getStringExtra(EXTRA_SESSION_ID) ?: lastKnownSessionId
                if (!sid.isNullOrBlank()) {
                    AgentExecutionManager.submitApproval(sid, ApprovalDecision.REJECT)
                }
                syncNotification(force = true)
                return START_STICKY
            }
            else -> {
                val sid = intent?.getStringExtra(EXTRA_SESSION_ID)
                if (!sid.isNullOrBlank()) {
                    lastKnownSessionId = sid
                    val run = AgentExecutionManager.consumeQueuedRun(sid)
                        ?: QueuedAgentRun(sessionId = sid, userPrompt = "", isResume = true)
                    AgentExecutionManager.startRunInScope(
                        context = this,
                        scope = scope,
                        run = run,
                        onAllFinished = { finishIfIdle() }
                    )
                    syncNotification(force = true)
                } else {
                    finishIfIdle()
                }
                return START_STICKY
            }
        }
    }

    private fun ensureForeground(notif: Notification) {
        if (!isForegroundStarted) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } else {
                    startForeground(NOTIF_ID, notif)
                }
                isForegroundStarted = true
            }
        }
        acquirePowerAndWifiLocks()
    }

    private fun acquirePowerAndWifiLocks() {
        synchronized(lock) {
            runCatching {
                val wl = wakeLock ?: (getSystemService(Context.POWER_SERVICE) as? PowerManager)
                    ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AyanAgent:AgentRunWakeLock")
                    ?.apply { setReferenceCounted(false) }
                    ?.also { wakeLock = it }
                if (wl != null && !wl.isHeld) {
                    // Re-up up to 4 hours per run; released immediately on idle/destroy.
                    wl.acquire(4 * 60 * 60 * 1000L)
                }
            }
            runCatching {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                val wfl = wifiLock ?: wm?.createWifiLock(lockMode, "AyanAgent:AgentRunWifiLock")
                    ?.apply { setReferenceCounted(false) }
                    ?.also { wifiLock = it }
                if (wfl != null && !wfl.isHeld) {
                    wfl.acquire()
                }
            }
        }
    }

    private fun releasePowerAndWifiLocks() {
        synchronized(lock) {
            runCatching {
                if (wakeLock?.isHeld == true) wakeLock?.release()
            }
            wakeLock = null
            runCatching {
                if (wifiLock?.isHeld == true) wifiLock?.release()
            }
            wifiLock = null
        }
    }

    private fun syncNotification(force: Boolean) {
        val activeStates = AgentExecutionManager.allStates.value.values.filter { it.busy }
        if (activeStates.isEmpty()) {
            finishIfIdle()
            return
        }
        acquirePowerAndWifiLocks()
        val primary = activeStates.firstOrNull { it.sessionId == lastKnownSessionId } ?: activeStates.first()
        lastKnownSessionId = primary.sessionId
        val hasInteractivePrompt = primary.pendingApproval != null || primary.pendingQuestion != null

        synchronized(lock) {
            val now = SystemClock.elapsedRealtime()
            if (!force && !hasInteractivePrompt && now - lastUpdateMs < 1000L) return
            lastUpdateMs = now
        }

        val notif = buildStatusNotification(primary.sessionId, ongoing = true)
        runCatching { nm.notify(NOTIF_ID, notif) }
    }

    private fun finishIfIdle() {
        if (AgentExecutionManager.hasActiveWork()) {
            syncNotification(force = true)
            return
        }
        val sid = lastKnownSessionId
        val finalState = sid?.let { AgentExecutionManager.currentState(it) }
        val stopped = finalState?.agentMemory?.status == "PAUSED_BY_USER"
        val hadError = finalState?.agentMemory?.status == "INTERRUPTED_ERROR"

        val finalTitle = when {
            stopped -> "Ayan Agent থামানো হয়েছে"
            hadError -> "কাজ বাধাপ্রাপ্ত হয়েছে"
            else -> "Ayan Agent কাজ সম্পন্ন হয়েছে"
        }
        val customSummary = finalState?.lastCompletionSummary?.takeIf { it.isNotBlank() }
        val goalNote = finalState?.agentMemory?.lastTaskGoal?.takeIf { it.isNotBlank() }?.take(80)
        val finalBody = when {
            stopped -> "অ্যাপে ফিরে যেকোনো মডেল দিয়ে চালিয়ে নিতে পারবেন।"
            hadError -> "অ্যাপে ফিরে মডেল পরিবর্তন করে 'চালিয়ে যান' চাপুন।"
            customSummary != null -> customSummary
            goalNote != null -> "সম্পন্ন হয়েছে: $goalNote — বিস্তারিত দেখতে ট্যাপ করুন।"
            else -> "সব কাজ সম্পন্ন হয়েছে — বিস্তারিত দেখতে ট্যাপ করুন।"
        }

        val pi = openChatPendingIntent(sid)
        val doneNotif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_svg_sparkle)
            .setContentTitle(finalTitle)
            .setContentText(finalBody)
            .setContentIntent(pi)
            .setOnlyAlertOnce(true)
            .setOngoing(false)
            .setAutoCancel(true)
            .build()

        runCatching { nm.notify(NOTIF_ID, doneNotif) }
        releasePowerAndWifiLocks()
        stopForeground(STOP_FOREGROUND_DETACH)
        isForegroundStarted = false
        stopSelf()
    }

    private fun buildStatusNotification(sessionId: String?, ongoing: Boolean): Notification {
        val st = sessionId?.let { AgentExecutionManager.currentState(it) }
        val pendingApproval = st?.pendingApproval
        val pendingQuestion = st?.pendingQuestion
        val modelNote = st?.activeModelLabel?.takeIf { it.isNotBlank() }?.let { "মডেল: $it" }

        val title = when {
            pendingQuestion != null -> "এজেন্ট প্রশ্ন করেছেন"
            pendingApproval != null -> "অনুমোদন প্রয়োজন"
            !st?.statusText.isNullOrBlank() -> "Ayan Agent কাজ করছে"
            else -> "Ayan Agent প্রস্তুত হচ্ছে…"
        }

        val summary = when {
            pendingQuestion != null -> pendingQuestion.question
            pendingApproval != null -> "${pendingApproval.details.actionLabel}: ${pendingApproval.details.targetLabel}"
            !st?.statusText.isNullOrBlank() -> st!!.statusText
            else -> "কাজ শুরু হচ্ছে…"
        }

        val expanded = buildString {
            append(summary)
            val elapsedSec = sessionId?.let { AgentExecutionManager.currentElapsedSeconds(it) } ?: 0
            if (elapsedSec > 0) {
                append("\nসময়: ${elapsedSec}s")
            }
            if (!modelNote.isNullOrBlank()) {
                append(" • $modelNote")
            }
            if (pendingApproval != null && pendingApproval.details.previewText.isNotBlank()) {
                append("\n\n")
                append(pendingApproval.details.previewText.take(160))
            } else if (pendingQuestion != null && pendingQuestion.options.isNotEmpty()) {
                append("\n\nবিকল্প: ")
                append(pendingQuestion.options.joinToString(" • "))
            }
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_svg_sparkle)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText(expanded)
            )
            .setContentIntent(openChatPendingIntent(sessionId))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)

        if (pendingApproval == null && pendingQuestion == null && ongoing) {
            builder.setProgress(0, 0, true)
        }

        if (!sessionId.isNullOrBlank()) {
            if (pendingApproval != null) {
                builder.addAction(
                    0,
                    "Approve",
                    serviceActionPendingIntent(ACTION_APPROVE_TASK, sessionId, 101)
                )
                builder.addAction(
                    0,
                    "Reject",
                    serviceActionPendingIntent(ACTION_REJECT_TASK, sessionId, 102)
                )
            }
            builder.addAction(
                0,
                "Stop",
                serviceActionPendingIntent(ACTION_STOP_TASK, sessionId, 103)
            )
        }
        return builder.build()
    }

    private fun openChatPendingIntent(sessionId: String?): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!sessionId.isNullOrBlank()) {
                putExtra(MainActivity.EXTRA_OPEN_SESSION_ID, sessionId)
            }
        }
        return PendingIntent.getActivity(
            this,
            sessionId?.hashCode() ?: 0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun serviceActionPendingIntent(
        action: String,
        sessionId: String,
        reqCodeBase: Int
    ): PendingIntent {
        val intent = Intent(this, AgentRunService::class.java).apply {
            this.action = action
            putExtra(EXTRA_SESSION_ID, sessionId)
        }
        return PendingIntent.getService(
            this,
            reqCodeBase + (sessionId.hashCode() and 0xFFF),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createChannel() {
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "এজেন্ট ব্যাকগ্রাউন্ড কাজ",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "অ্যাপের বাইরে থাকলেও এজেন্ট কী কাজ করছে এবং অনুমোদনের নোটিফিকেশন"
                setSound(null, null)
                enableVibration(false)
            }
        )
    }

    override fun onDestroy() {
        AgentExecutionManager.setNotificationSyncCallback(null)
        releasePowerAndWifiLocks()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_SESSION_ID = "agent_session_id"
        private const val ACTION_START_TASK = "com.ayan.agent.action.START_TASK"
        private const val ACTION_STOP_TASK = "com.ayan.agent.action.STOP_TASK"
        private const val ACTION_APPROVE_TASK = "com.ayan.agent.action.APPROVE_TASK"
        private const val ACTION_REJECT_TASK = "com.ayan.agent.action.REJECT_TASK"
        private const val CHANNEL_ID = "agent_background_live"
        const val NOTIF_ID = 3

        fun startAgentTask(context: Context, run: QueuedAgentRun) {
            AgentExecutionManager.enqueueRun(run)
            val intent = Intent(context, AgentRunService::class.java).apply {
                action = ACTION_START_TASK
                putExtra(EXTRA_SESSION_ID, run.sessionId)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure {
                // Fallback for Robolectric/non-service environments: still execute cleanly
                AgentExecutionManager.consumeQueuedRun(run.sessionId)?.let { queued ->
                    AgentExecutionManager.startRunInScope(
                        context = context,
                        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
                        run = queued,
                        onAllFinished = {}
                    )
                }
            }
        }
    }
}
