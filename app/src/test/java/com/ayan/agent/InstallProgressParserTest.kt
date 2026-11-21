package com.ayan.agent

import com.ayan.agent.data.InstallProgressTracker
import com.ayan.agent.data.ParsedProgress
import com.ayan.agent.data.RuntimeInstaller
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallProgressParserTest {

    @Test
    fun trackerParsesNeedToGetMbAndDlStatusAndPmStatus() {
        val tracker = InstallProgressTracker(minLogPercentStep = 5, minLogIntervalMs = 1000L)

        val need = tracker.processLine("Need to get 30.4 MB of archives.", nowMs = 1000L)
        assertEquals("Need to get 30.4 MB of archives.", need.formattedLogLine)

        val dl = tracker.processLine("dlstatus:1:45.0:Retrieving file 1 of 2", nowMs = 1500L)
        assertNotNull(dl.progress)
        assertEquals(45, dl.progress!!.percent)
        assertEquals("30.4 MB", dl.progress!!.sizeLabel)
        assertEquals(ParsedProgress.Phase.DOWNLOAD, dl.progress!!.phase)
        assertTrue(dl.formattedLogLine!!.contains("45%"))
        assertTrue(dl.formattedLogLine!!.contains("30.4 MB"))

        val pm = tracker.processLine("pmstatus:python:80.0:Configuring python", nowMs = 2000L)
        assertNotNull(pm.progress)
        assertEquals(80, pm.progress!!.percent)
        assertEquals(ParsedProgress.Phase.INSTALL, pm.progress!!.phase)
        assertTrue(pm.formattedLogLine!!.contains("80%"))
    }

    @Test
    fun terminalTailExtractsMbAndPercentAndClearsAtPrompt() {
        val activeOutput = """
            Need to get 30.4 MB of archives.
            45% [2 python 13.5 MB/30.4 MB 44%]
        """.trimIndent()
        val active = InstallProgressTracker.extractFromTerminalTail(activeOutput)
        assertNotNull(active)
        assertEquals(44, active!!.percent)
        assertEquals("13.5 MB/30.4 MB", active.sizeLabel)

        val finishedOutput = """
            Setting up python (3.12.1) ...
            ╭─[ayan]─[~]
            ╰─❯
        """.trimIndent()
        assertNull(InstallProgressTracker.extractFromTerminalTail(finishedOutput))
    }

    @Test
    fun withAptStatusFdInjectsOptionOnlyForPkgAndAptInstalls() {
        assertEquals(
            "pkg install -o APT::Status-Fd=1 -y python",
            RuntimeInstaller.withAptStatusFd("pkg install -y python")
        )
        assertEquals(
            "apt-get install -o APT::Status-Fd=1 -y nodejs",
            RuntimeInstaller.withAptStatusFd("apt-get install -y nodejs")
        )
    }
}
