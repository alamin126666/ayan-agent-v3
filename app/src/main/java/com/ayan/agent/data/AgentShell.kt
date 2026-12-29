package com.ayan.agent.data

import android.content.Context
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext

/**
 * The one shared way anything in the app runs a shell command — the Setup
 * installer, the Terminal tab's fallback, and the Chat agent's tool calls.
 * Supports both foreground blocking commands (`AgentShell.run`) and persistent
 * background commands (`BackgroundShellRegistry`) so long builds or dev servers
 * can keep running while the agent continues thinking and executing other tools.
 */
object AgentShell {

    const val GUEST_PROJECT_DIR = "/mnt/project"

    suspend fun run(
        context: Context,
        command: String,
        projectDir: File? = null,
        onOutput: (String) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        try {
            runUnchecked(context, command, projectDir, onOutput)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onOutput("Error: ${e.message}")
            1
        }
    }

    private suspend fun runUnchecked(
        context: Context,
        command: String,
        projectDir: File?,
        onOutput: (String) -> Unit
    ): Int {
        if (ProotSession.isAvailable(context)) {
            val binds = projectDir?.let {
                listOf(it.absolutePath to GUEST_PROJECT_DIR)
            } ?: emptyList()
            val guestCommand = if (projectDir != null) {
                "cd $GUEST_PROJECT_DIR && $command"
            } else {
                command
            }
            return ProotSession.runCommand(context, guestCommand, onOutput, binds)
        }
        var process: Process? = null
        val completionHandle = coroutineContext[Job]?.invokeOnCompletion {
            process?.destroyForcibly()
        }
        return try {
            onOutput("$ $command  (host shell — Termux runtime not installed)")
            process = ProcessBuilder("sh", "-c", command)
                .apply { projectDir?.let { directory(it) } }
                .redirectErrorStream(true)
                .start()
            process.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { onOutput(it) }
            }
            process.waitFor()
        } catch (e: CancellationException) {
            process?.destroyForcibly()
            throw e
        } catch (e: Exception) {
            onOutput("Error: ${e.message}")
            1
        } finally {
            completionHandle?.dispose()
        }
    }
}

data class BackgroundJobInfo(
    val id: String,
    val command: String,
    val workDir: String,
    val startedAtMs: Long,
    val running: Boolean,
    val exitCode: Int?,
    val lineCount: Int
)

data class BackgroundJobReadResult(
    val info: BackgroundJobInfo,
    val output: String
)

/**
 * Process registry for persistent background shell commands (`bg_1`, `bg_2`, ...).
 * Allows the AI agent to launch servers, watchers, or parallel builds, inspect logs
 * incrementally, or stop them without blocking tool execution turns.
 */
object BackgroundShellRegistry {
    private const val MAX_RETAINED_LINES = 400
    private val counter = AtomicInteger(0)
    private val jobs = ConcurrentHashMap<String, JobEntry>()

    private class JobEntry(
        val id: String,
        val command: String,
        val workDir: String,
        val startedAtMs: Long,
        val process: Process
    ) {
        val lock = Any()
        val lines = ArrayDeque<String>(64)
        @Volatile var running: Boolean = true
        @Volatile var exitCode: Int? = null
        @Volatile var totalLines: Int = 0

        fun appendLine(line: String) {
            synchronized(lock) {
                if (lines.size >= MAX_RETAINED_LINES) {
                    lines.removeFirst()
                }
                lines.addLast(line)
                totalLines++
            }
        }

        fun tail(n: Int): String = synchronized(lock) {
            if (lines.isEmpty()) return ""
            val takeN = n.coerceIn(1, MAX_RETAINED_LINES)
            lines.takeLast(takeN).joinToString("\n")
        }

        fun snapshotInfo(): BackgroundJobInfo {
            val alive = runCatching { process.isAlive }.getOrDefault(false)
            if (!alive && running) {
                running = false
                if (exitCode == null) {
                    exitCode = runCatching { process.exitValue() }.getOrNull()
                }
            }
            return BackgroundJobInfo(
                id = id,
                command = command,
                workDir = workDir,
                startedAtMs = startedAtMs,
                running = running,
                exitCode = exitCode,
                lineCount = totalLines
            )
        }
    }

    fun startBackground(
        context: Context?,
        command: String,
        projectDir: File? = null
    ): BackgroundJobInfo {
        val jobId = "bg_${counter.incrementAndGet()}"
        val startedAt = System.currentTimeMillis()
        val useProot = context != null && runCatching { ProotSession.isAvailable(context) }.getOrDefault(false)
        val process = if (useProot) {
            ProotSession.prepareGuestFiles(context)
            val proot = ProotSession.installedBinary(context)
            if (proot != null) {
                val binds = projectDir?.let { listOf(it.absolutePath to AgentShell.GUEST_PROJECT_DIR) } ?: emptyList()
                val guestCmd = if (projectDir != null) "cd ${AgentShell.GUEST_PROJECT_DIR} && $command" else command
                ProcessBuilder(ProotSession.buildArgv(context.filesDir, proot, guestCmd, binds))
                    .apply {
                        environment().clear()
                        environment().putAll(ProotSession.guestEnv(context.filesDir, ProotSession.loaderPath(context)))
                    }
                    .redirectErrorStream(true)
                    .start()
            } else {
                ProcessBuilder("sh", "-c", command)
                    .apply { projectDir?.let { directory(it) } }
                    .redirectErrorStream(true)
                    .start()
            }
        } else {
            ProcessBuilder("sh", "-c", command)
                .apply { projectDir?.let { directory(it) } }
                .redirectErrorStream(true)
                .start()
        }

        val entry = JobEntry(
            id = jobId,
            command = command,
            workDir = projectDir?.absolutePath ?: "/",
            startedAtMs = startedAt,
            process = process
        )
        jobs[jobId] = entry

        val readerThread = Thread({
            try {
                process.inputStream.bufferedReader().useLines { seq ->
                    seq.forEach { line -> entry.appendLine(line) }
                }
            } catch (_: Exception) {
            } finally {
                val code = runCatching { process.waitFor() }.getOrElse {
                    runCatching { process.exitValue() }.getOrElse { -1 }
                }
                entry.exitCode = code
                entry.running = false
            }
        }, "ayan-$jobId-reader")
        readerThread.isDaemon = true
        readerThread.start()

        // Allow very fast commands to emit initial lines/exit before first snapshot
        runCatching { Thread.sleep(250) }
        return entry.snapshotInfo()
    }

    fun listJobs(): List<BackgroundJobInfo> =
        jobs.values.map { it.snapshotInfo() }.sortedBy { it.startedAtMs }

    fun readJob(jobId: String, tailLines: Int = 80): BackgroundJobReadResult? {
        val entry = jobs[jobId.trim()] ?: return null
        return BackgroundJobReadResult(
            info = entry.snapshotInfo(),
            output = entry.tail(tailLines)
        )
    }

    fun stopJob(jobId: String): Boolean {
        val entry = jobs[jobId.trim()] ?: return false
        return runCatching {
            entry.process.destroyForcibly()
            entry.running = false
            entry.exitCode = runCatching { entry.process.exitValue() }.getOrElse { -1 }
            true
        }.getOrDefault(false)
    }

    fun clearAllForTests() {
        jobs.values.forEach { runCatching { it.process.destroyForcibly() } }
        jobs.clear()
    }
}
