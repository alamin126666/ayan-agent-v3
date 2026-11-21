package com.ayan.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.ayan.agent.data.InstallResult
import com.ayan.agent.data.RuntimeInstaller
import com.ayan.agent.data.Runtimes
import com.ayan.agent.data.SettingsStore
import com.ayan.agent.ui.screens.SetupViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Setup fix (2026-11-15): on a normal phone there is no Termux, so `pkg`
 * does not exist and every runtime install failed with a generic error.
 * The installer must report NO_PKG_MANAGER, and the user must be able to
 * skip setup — the Chat agent works without local runtimes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SetupFixTest {

    @Test
    fun installerReportsNoPkgManagerWhenPkgIsMissing() = runBlocking {
        val installer = RuntimeInstaller()
        if (!installer.hasPkgManager()) {
            val result = installer.install(Runtimes.all[0], onOutput = {}, onProgress = {})
            assertEquals(InstallResult.NO_PKG_MANAGER, result)
        }
    }

    @Test
    fun storageAccessStartsUngrantedAndSettingsIntentTargetsApp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = SetupViewModel(app)
        // No file access granted under Robolectric by default.
        assertEquals(false, vm.storageGranted)
        assertEquals(false, SetupViewModel.hasStorageAccess(app))
        val intent = vm.openStorageSettings(app)
        assertEquals(
            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            intent.action
        )
        assertTrue(intent.dataString?.contains(app.packageName) == true)
    }

    @Test
    fun skipSetupMarksSetupDoneAndRuntimeBypassed() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = SetupViewModel(app)
        vm.skipSetup()

        val deadline = System.currentTimeMillis() + 5_000L
        while (!vm.allDone.value && System.currentTimeMillis() < deadline) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            kotlinx.coroutines.delay(50)
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        val store = SettingsStore(app)
        assertTrue("skipSetup must mark setup done", store.setupDone.first())
        assertTrue("skipSetup must mark runtime bypassed", store.runtimeBypassed.first())
    }

    @Test
    fun guestInstallCommandRepairsInterruptedDpkgBeforePkgInstall() {
        val cmd = RuntimeInstaller.buildGuestInstallCommand("pkg install -y python")
        assertTrue(cmd.contains("dpkg --configure -a --force-confdef --force-confold"))
        assertTrue(cmd.contains("apt-get update -y"))
        assertTrue(cmd.contains("apt-get install -f -y"))
        assertTrue(cmd.contains("apt-get upgrade -y"))
        assertTrue(cmd.endsWith("pkg install -y python"))
    }
}
