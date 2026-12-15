package com.ayan.agent

import android.Manifest
import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.ayan.agent.data.InstallResult
import com.ayan.agent.data.RuntimeInstaller
import com.ayan.agent.data.Runtimes
import com.ayan.agent.data.SettingsStore
import com.ayan.agent.ui.screens.SetupViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * Setup & Permissions tests:
 * - New users start with setupDone = false (must stay on SetupScreen unless skipped/completed)
 * - All Manifest permissions (Storage, Media, Mic, Notifications, Battery) are tracked & requested
 * - Explicit skipSetup marks setupDone = true and runtimeBypassed = true
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SetupFixTest {

    @Test
    fun newUsersStartWithSetupDoneFalse() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = SettingsStore(app)
        assertFalse("Fresh install must route new users to SetupScreen", store.setupDone.first())
    }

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
    fun allPermissionsTrackedAndRuntimeListCoversAllSdk34Permissions() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = SetupViewModel(app)

        assertFalse(vm.allPermissionsGranted)
        assertEquals(5, vm.totalPermissionsCount)
        assertEquals(0, vm.grantedPermissionsCount)

        val pending = vm.pendingRuntimePermissions(app)
        assertTrue(pending.contains(Manifest.permission.RECORD_AUDIO))
        assertTrue(pending.contains(Manifest.permission.POST_NOTIFICATIONS))
        assertTrue(pending.contains(Manifest.permission.READ_MEDIA_IMAGES))
        assertTrue(pending.contains(Manifest.permission.READ_MEDIA_VIDEO))
        assertTrue(pending.contains(Manifest.permission.READ_MEDIA_AUDIO))

        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO
        )
        vm.refreshAllPermissions()

        assertTrue(vm.micGranted)
        assertTrue(vm.notifGranted)
        assertTrue(vm.mediaGranted)
        assertTrue(vm.pendingRuntimePermissions(app).isEmpty())
        // Special permissions (Storage & Battery) still gate full completion.
        assertFalse(vm.allPermissionsGranted)
        assertEquals(3, vm.grantedPermissionsCount)
    }

    @Test
    fun legacyRemovedProviderFallsBackToOpenRouter() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = SettingsStore(app)
        store.setProviderId("in_agent_unlimited")
        store.setModelId("default")
        assertEquals("openrouter", store.providerId.first())
        assertEquals("", store.modelId.first())
        store.setProviderId("openrouter")
    }

    @Test
    fun skipSetupMarksSetupDoneAndRuntimeBypassed() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = SetupViewModel(app)
        vm.skipSetup()

        val deadline = System.currentTimeMillis() + 5_000L
        while (!vm.allDone.value && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            kotlinx.coroutines.delay(50)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val store = SettingsStore(app)
        assertTrue("skipSetup must mark setup done", store.setupDone.first())
        assertTrue("skipSetup must mark runtime bypassed", store.runtimeBypassed.first())
        store.setSetupDone(false)
        store.setRuntimeBypassed(false)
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
