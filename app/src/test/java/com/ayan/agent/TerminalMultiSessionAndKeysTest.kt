package com.ayan.agent

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import com.termux.terminal.KeyHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TerminalMultiSessionAndKeysTest {

    @Test
    fun arrowAndNavKeysProduceCorrectSequencesInNormalAndAppModes() {
        assertEquals("\u001b[A", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_UP, 0, false, false))
        assertEquals("\u001b[B", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_DOWN, 0, false, false))
        assertEquals("\u001b[C", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_RIGHT, 0, false, false))
        assertEquals("\u001b[D", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_LEFT, 0, false, false))

        // Application cursor mode (DECCKM) used by vim, nano, less, htop
        assertEquals("\u001bOA", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_UP, 0, true, false))
        assertEquals("\u001bOB", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_DOWN, 0, true, false))
        assertEquals("\u001bOC", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_RIGHT, 0, true, false))
        assertEquals("\u001bOD", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_LEFT, 0, true, false))

        // Ctrl + Left/Right word navigation
        assertEquals(
            "\u001b[1;5D",
            KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_LEFT, KeyHandler.KEYMOD_CTRL, false, false)
        )
        assertEquals(
            "\u001b[1;5C",
            KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_RIGHT, KeyHandler.KEYMOD_CTRL, false, false)
        )

        // Navigation & control keys on extra-keys bar
        assertEquals("\u001b[H", KeyHandler.getCode(KeyEvent.KEYCODE_MOVE_HOME, 0, false, false))
        assertEquals("\u001b[F", KeyHandler.getCode(KeyEvent.KEYCODE_MOVE_END, 0, false, false))
        assertEquals("\u001b[5~", KeyHandler.getCode(KeyEvent.KEYCODE_PAGE_UP, 0, false, false))
        assertEquals("\u001b[6~", KeyHandler.getCode(KeyEvent.KEYCODE_PAGE_DOWN, 0, false, false))
        assertEquals("\u001b", KeyHandler.getCode(KeyEvent.KEYCODE_ESCAPE, 0, false, false))
        assertEquals("\t", KeyHandler.getCode(KeyEvent.KEYCODE_TAB, 0, false, false))
    }

    @Test
    fun termuxServiceBuildsOngoingNotificationWithExitActionAndHandlesExitAll() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val controller = Robolectric.buildService(TermuxSessionService::class.java).create()
        val service = controller.get()

        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)
        val notification = shadowNm.getNotification(1)
        assertNotNull("Foreground notification should be posted", notification)
        assertTrue(
            "Notification should expose Exit action",
            notification.actions?.any { it.title.toString().startsWith("Exit") } == true
        )

        val exitIntent = Intent(app, TermuxSessionService::class.java).apply {
            action = TermuxSessionService.ACTION_EXIT_ALL
        }
        service.onStartCommand(exitIntent, 0, 1)

        assertTrue(service.sessions.value.isEmpty())
        assertNull(service.activeSessionId.value)
        assertFalse(service.sessionAlive.value)
        assertNull("Exit All must remove notification", shadowNm.getNotification(1))
    }
}
