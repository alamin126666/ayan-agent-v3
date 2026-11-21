package com.ayan.agent

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InstallServiceTest {

    @Test
    fun startServicePostsImmediateForegroundNotificationAndCreatesDefaultChannel() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        // Mark bootstrap installed so runInstall does not attempt network I/O.
        val binDir = File(app.filesDir, "data/data/com.termux/files/usr/bin")
        binDir.mkdirs()
        File(binDir, "bash").writeText("#!/bin/sh\n")

        val intent = Intent(app, InstallService::class.java).apply {
            putStringArrayListExtra(InstallService.EXTRA_IDS, arrayListOf())
        }
        val controller = Robolectric.buildService(InstallService::class.java, intent)
        val service = controller.create().startCommand(0, 1).get()

        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = nm.getNotificationChannel("install_progress_live")
        assertNotNull("Live install notification channel must be created", channel)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.importance)

        val fgNotif = shadowOf(service).lastForegroundNotification
        assertNotNull("Foreground notification must be posted immediately on start", fgNotif)
        assertEquals(InstallService.NOTIF_ID, shadowOf(service).lastForegroundNotificationId)
        assertTrue(
            "Notification must be ongoing while starting",
            (fgNotif.flags and Notification.FLAG_ONGOING_EVENT) != 0
        )
        assertTrue(
            "Notification should carry live title",
            fgNotif.extras.getCharSequence(Notification.EXTRA_TITLE)?.isNotBlank() == true
        )
        assertTrue(
            "Notification should carry live BigText content",
            fgNotif.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.isNotBlank() == true
        )

        controller.destroy()
    }
}
