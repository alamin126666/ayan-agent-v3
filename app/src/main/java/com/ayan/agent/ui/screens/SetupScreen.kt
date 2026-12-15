package com.ayan.agent.ui.screens

import android.Manifest
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ayan.agent.InstallService
import com.ayan.agent.R
import com.ayan.agent.data.InstallResult
import com.ayan.agent.data.InstallState
import com.ayan.agent.data.RuntimeInstaller
import com.ayan.agent.data.RuntimeItem
import com.ayan.agent.data.Runtimes
import com.ayan.agent.data.SettingsStore
import com.ayan.agent.data.TermuxBootstrap
import com.ayan.agent.ui.components.M3TonalBannerCard
import com.ayan.agent.ui.theme.JetBrainsMonoFontFamily
import com.ayan.agent.ui.theme.SuccessGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SetupViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SettingsStore(application)
    private val installer = RuntimeInstaller(application)

    val states = mutableStateMapOf<String, InstallState>()
    val progress = mutableStateMapOf<String, Float>()
    val log = mutableStateListOf<String>()

    /** কোন রানটাইম ইনস্টল করা হবে — default: সব চেক করা */
    val selectedRuntimes = mutableStateMapOf<String, Boolean>()

    // ── Permission states ─────────────────────────────────────────────────────
    /** All-files / legacy storage access. */
    var storageGranted by mutableStateOf(false)
        private set

    /** Media permissions (READ_MEDIA_* on Android 13+, READ_EXTERNAL_STORAGE below). */
    var mediaGranted by mutableStateOf(false)
        private set

    /** Microphone (RECORD_AUDIO) permission for voice input. */
    var micGranted by mutableStateOf(false)
        private set

    /** Notifications (POST_NOTIFICATIONS on Android 13+, auto-granted below). */
    var notifGranted by mutableStateOf(false)
        private set

    /** true = battery optimisation IS still enabled (needs exemption). */
    var batteryOptOn by mutableStateOf(false)
        private set

    val batteryExemptGranted: Boolean
        get() = !batteryOptOn

    val grantedPermissionsCount: Int
        get() = listOf(
            storageGranted,
            mediaGranted,
            micGranted,
            notifGranted,
            batteryExemptGranted
        ).count { it }

    val totalPermissionsCount: Int
        get() = 5

    val allPermissionsGranted: Boolean
        get() = storageGranted && mediaGranted && micGranted && notifGranted && batteryExemptGranted

    fun refreshBatteryOpt() {
        val app = getApplication<Application>()
        batteryOptOn = !hasBatteryOptimizationExemption(app)
    }

    fun refreshStorageState() {
        storageGranted = hasStorageAccess(getApplication())
    }

    fun refreshAllPermissions() {
        val app = getApplication<Application>()
        storageGranted = hasStorageAccess(app)
        mediaGranted = hasMediaAccess(app)
        micGranted = hasMicAccess(app)
        notifGranted = hasNotificationAccess(app)
        batteryOptOn = !hasBatteryOptimizationExemption(app)
    }

    fun pendingRuntimePermissions(context: Context = getApplication()): List<String> {
        val missing = mutableListOf<String>()
        if (!hasMicAccess(context)) {
            missing += Manifest.permission.RECORD_AUDIO
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(
                Manifest.permission.POST_NOTIFICATIONS,
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            ).forEach { perm ->
                if (!isPermGranted(context, perm)) missing += perm
            }
        } else {
            if (!isPermGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)) {
                missing += Manifest.permission.READ_EXTERNAL_STORAGE
            }
        }
        return missing
    }

    // ── InstallService binding ────────────────────────────────────────────────
    private var serviceBound = false

    private val svcConn = object : ServiceConnection {
        override fun onServiceConnected(n: ComponentName?, b: IBinder?) {
            val svc = (b as InstallService.LocalBinder).service()
            viewModelScope.launch { svc.states.collect { map -> map.forEach { (k, v) -> states[k] = v } } }
            viewModelScope.launch { svc.progressF.collect { map -> map.forEach { (k, v) -> progress[k] = v } } }
            viewModelScope.launch {
                svc.log.collect { lines ->
                    log.apply { clear(); addAll(lines.takeLast(80)) }
                }
            }
            viewModelScope.launch { svc.isInstalling.collect { installing = it } }
            viewModelScope.launch { svc.isDone.collect { if (it) _allDone.value = true } }
            viewModelScope.launch { svc.pkgMissing.collect { pkgMissing = it } }
        }

        override fun onServiceDisconnected(n: ComponentName?) {
            serviceBound = false
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (serviceBound) {
            runCatching { getApplication<Application>().unbindService(svcConn) }
            serviceBound = false
        }
    }
    // ─────────────────────────────────────────────────────────────────────────

    private val _allDone = MutableStateFlow(false)
    val allDone = _allDone.asStateFlow()

    /** True when this phone has no `pkg` (no Termux), so no runtime can install here. */
    var pkgMissing by mutableStateOf(false)
        private set

    var installing by mutableStateOf(false)
        private set

    init {
        Runtimes.all.forEach {
            states[it.id] = InstallState.NOT_INSTALLED
            selectedRuntimes[it.id] = true
        }
        refreshAllPermissions()
        viewModelScope.launch {
            TermuxBootstrap.ensurePreinstalled(getApplication())
        }
    }

    /** একটা runtime-এর checkbox toggle করো (DONE হলে toggle হবে না) */
    fun toggleRuntime(id: String) {
        if (states[id] == InstallState.DONE) return
        selectedRuntimes[id] = !(selectedRuntimes[id] ?: true)
    }

    /** সব রানটাইম সিলেক্ট করো */
    fun selectAll() {
        Runtimes.all.forEach { if (states[it.id] != InstallState.DONE) selectedRuntimes[it.id] = true }
    }

    /** সব রানটাইম ডিসিলেক্ট করো */
    fun deselectAll() {
        Runtimes.all.forEach { if (states[it.id] != InstallState.DONE) selectedRuntimes[it.id] = false }
    }

    /** Intent for the system screen where the user grants all-files access. */
    fun openStorageSettings(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        }
    }

    fun openBatterySettings(context: Context): Intent {
        return Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        )
    }

    fun openAppDetailsSettings(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
    }

    companion object {
        private fun isPermGranted(context: Context, permission: String): Boolean {
            return try {
                ContextCompat.checkSelfPermission(context, permission) ==
                    PackageManager.PERMISSION_GRANTED
            } catch (_: Exception) {
                false
            }
        }

        fun hasStorageAccess(context: Context): Boolean {
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Environment.isExternalStorageManager()
                } else {
                    isPermGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
                }
            } catch (_: Exception) {
                false
            }
        }

        fun hasMediaAccess(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                isPermGranted(context, Manifest.permission.READ_MEDIA_IMAGES) &&
                    isPermGranted(context, Manifest.permission.READ_MEDIA_VIDEO) &&
                    isPermGranted(context, Manifest.permission.READ_MEDIA_AUDIO)
            } else {
                isPermGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }

        fun hasMicAccess(context: Context): Boolean =
            isPermGranted(context, Manifest.permission.RECORD_AUDIO)

        fun hasNotificationAccess(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                isPermGranted(context, Manifest.permission.POST_NOTIFICATIONS)

        fun hasBatteryOptimizationExemption(context: Context): Boolean {
            return try {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.isIgnoringBatteryOptimizations(context.packageName) == true
            } catch (_: Exception) {
                false
            }
        }
    }

    /**
     * Starts InstallService (foreground) with the selected runtime IDs after
     * all required permissions are granted.
     */
    fun installAll() {
        if (installing || !allPermissionsGranted) return
        val app = getApplication<Application>()
        val ids = Runtimes.all.filter { selectedRuntimes[it.id] != false }.map { it.id }
        startInstallService(app, ids)
    }

    /** Retry a single failed runtime (also via the service, so it's background-safe). */
    fun retry(item: RuntimeItem) {
        if (installing || !allPermissionsGranted) return
        val app = getApplication<Application>()
        startInstallService(app, listOf(item.id))
    }

    /** Complete setup after all permissions are granted when no extra runtime is selected. */
    fun completeSetupWithoutRuntimes() {
        if (installing || !allPermissionsGranted) return
        viewModelScope.launch {
            store.setSetupDone(true)
            store.setRuntimeBypassed(true)
            _allDone.value = true
        }
    }

    private fun startInstallService(app: Application, ids: List<String>) {
        val intent = Intent(app, InstallService::class.java).apply {
            putStringArrayListExtra(InstallService.EXTRA_IDS, ArrayList(ids))
        }
        runCatching { ContextCompat.startForegroundService(app, intent) }
        if (!serviceBound) {
            serviceBound = runCatching {
                app.bindService(intent, svcConn, Context.BIND_AUTO_CREATE)
            }.getOrDefault(false)
        }
    }

    /**
     * Explicit user skip: marks setup done so returning launches open Chat directly.
     */
    fun skipSetup() {
        if (installing) return
        viewModelScope.launch {
            store.setSetupDone(true)
            store.setRuntimeBypassed(true)
            _allDone.value = true
        }
    }
}

private enum class GrantAllStep {
    IDLE,
    RUNTIME,
    STORAGE_SETTINGS,
    BATTERY_SETTINGS
}

/** Step 2 — Setup page: grant all required permissions + install runtimes, or explicitly skip. */
@Composable
fun SetupScreen(onSetupComplete: () -> Unit) {
    val vm: SetupViewModel = viewModel()
    val allDone by vm.allDone.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var activeGrantStep by remember { mutableStateOf(GrantAllStep.IDLE) }
    var showAppSettingsHint by remember { mutableStateOf(false) }

    // Keep permission states synced whenever the user returns from any system screen.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshAllPermissions()
                if (vm.pendingRuntimePermissions(context).isEmpty()) {
                    showAppSettingsHint = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    lateinit var launchStorageSettingsStep: () -> Unit
    lateinit var launchBatterySettingsStep: () -> Unit

    fun finishOrAdvanceAfter(completedStep: GrantAllStep) {
        vm.refreshAllPermissions()
        when (completedStep) {
            GrantAllStep.RUNTIME -> {
                if (vm.pendingRuntimePermissions(context).isNotEmpty()) {
                    showAppSettingsHint = true
                } else {
                    showAppSettingsHint = false
                }
                when {
                    !vm.storageGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                        activeGrantStep = GrantAllStep.STORAGE_SETTINGS
                        launchStorageSettingsStep()
                    }
                    vm.batteryOptOn -> {
                        activeGrantStep = GrantAllStep.BATTERY_SETTINGS
                        launchBatterySettingsStep()
                    }
                    else -> activeGrantStep = GrantAllStep.IDLE
                }
            }
            GrantAllStep.STORAGE_SETTINGS -> {
                if (vm.batteryOptOn) {
                    activeGrantStep = GrantAllStep.BATTERY_SETTINGS
                    launchBatterySettingsStep()
                } else {
                    activeGrantStep = GrantAllStep.IDLE
                }
            }
            GrantAllStep.BATTERY_SETTINGS, GrantAllStep.IDLE -> {
                activeGrantStep = GrantAllStep.IDLE
            }
        }
    }

    val runtimePermissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val step = activeGrantStep
        vm.refreshAllPermissions()
        if (step == GrantAllStep.RUNTIME) {
            finishOrAdvanceAfter(GrantAllStep.RUNTIME)
        } else if (vm.pendingRuntimePermissions(context).isNotEmpty()) {
            showAppSettingsHint = true
        } else {
            showAppSettingsHint = false
        }
    }

    val storageSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val step = activeGrantStep
        vm.refreshAllPermissions()
        if (step == GrantAllStep.STORAGE_SETTINGS) {
            finishOrAdvanceAfter(GrantAllStep.STORAGE_SETTINGS)
        }
    }

    val batteryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val step = activeGrantStep
        vm.refreshAllPermissions()
        if (step == GrantAllStep.BATTERY_SETTINGS) {
            finishOrAdvanceAfter(GrantAllStep.BATTERY_SETTINGS)
        }
    }

    val appInfoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        vm.refreshAllPermissions()
        if (vm.pendingRuntimePermissions(context).isEmpty()) {
            showAppSettingsHint = false
        }
    }

    launchStorageSettingsStep = {
        runCatching {
            storageSettingsLauncher.launch(vm.openStorageSettings(context))
        }.onFailure {
            runCatching {
                storageSettingsLauncher.launch(vm.openAppDetailsSettings(context))
            }.onFailure {
                finishOrAdvanceAfter(GrantAllStep.STORAGE_SETTINGS)
            }
        }
    }

    launchBatterySettingsStep = {
        runCatching {
            batteryLauncher.launch(vm.openBatterySettings(context))
        }.onFailure {
            runCatching {
                batteryLauncher.launch(vm.openAppDetailsSettings(context))
            }.onFailure {
                finishOrAdvanceAfter(GrantAllStep.BATTERY_SETTINGS)
            }
        }
    }

    fun startGrantAllPermissions() {
        vm.refreshAllPermissions()
        val missingRuntime = vm.pendingRuntimePermissions(context)
        when {
            missingRuntime.isNotEmpty() -> {
                activeGrantStep = GrantAllStep.RUNTIME
                runtimePermissionsLauncher.launch(missingRuntime.toTypedArray())
            }
            !vm.storageGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                activeGrantStep = GrantAllStep.STORAGE_SETTINGS
                launchStorageSettingsStep()
            }
            vm.batteryOptOn -> {
                activeGrantStep = GrantAllStep.BATTERY_SETTINGS
                launchBatterySettingsStep()
            }
            else -> {
                activeGrantStep = GrantAllStep.IDLE
            }
        }
    }

    fun requestStoragePermission() {
        activeGrantStep = GrantAllStep.IDLE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            launchStorageSettingsStep()
        } else {
            runtimePermissionsLauncher.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE))
        }
    }

    fun requestMediaPermission() {
        activeGrantStep = GrantAllStep.IDLE
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        runtimePermissionsLauncher.launch(perms)
    }

    fun requestMicPermission() {
        activeGrantStep = GrantAllStep.IDLE
        runtimePermissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
    }

    fun requestNotifPermission() {
        activeGrantStep = GrantAllStep.IDLE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runtimePermissionsLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    fun requestBatteryExemption() {
        activeGrantStep = GrantAllStep.IDLE
        launchBatterySettingsStep()
    }

    if (allDone) {
        LaunchedEffect(Unit) { onSetupComplete() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
    ) {
        M3TonalBannerCard(
            title = "Ayan Agent সেটআপ",
            subtitle = "সম্পূর্ণ অভিজ্ঞতার জন্য পারমিশন দিন এবং প্রয়োজনীয় টুল (Python, PHP, Node, Java, Kotlin) ইনস্টল করুন।",
            icon = Icons.Default.Security,
            accent = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ── All Permissions Overview Card ─────────────────────────────────
            item(key = "permissions_header") {
                val allOk = vm.allPermissionsGranted
                val progressFraction =
                    (vm.grantedPermissionsCount.toFloat() / vm.totalPermissionsCount.toFloat())
                        .coerceIn(0f, 1f)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (allOk) {
                        SuccessGreen.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (allOk) SuccessGreen.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_permissions_summary_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (allOk) Icons.Default.CheckCircle else Icons.Default.Security,
                                contentDescription = "Permissions status",
                                tint = if (allOk) SuccessGreen else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (allOk) {
                                        "সবগুলো পারমিশন দেওয়া হয়েছে (${vm.grantedPermissionsCount}/${vm.totalPermissionsCount})"
                                    } else {
                                        "সকল পারমিশন (${vm.grantedPermissionsCount}/${vm.totalPermissionsCount})"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (allOk) SuccessGreen else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (allOk) {
                                        "এখন টুল ইনস্টল করে বা Continue দিয়ে চ্যাটে যেতে পারবেন।"
                                    } else {
                                        "সেটআপ সম্পূর্ণ করতে নিচের সবগুলো পারমিশন অনুমোদন করুন।"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { progressFraction },
                            strokeCap = StrokeCap.Round,
                            color = if (allOk) SuccessGreen else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )

                        AnimatedVisibility(visible = !allOk) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { startGrantAllPermissions() },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("grant_all_permissions_header_button")
                                ) {
                                    Text("সব পারমিশন দিন")
                                }
                                if (showAppSettingsHint) {
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                appInfoLauncher.launch(vm.openAppDetailsSettings(context))
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("open_app_settings_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Settings,
                                            contentDescription = "App Settings",
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("সেটিংস")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 1. Storage / All Files Access
            item(key = "perm_storage") {
                PermissionRowCard(
                    icon = Icons.Default.Folder,
                    title = "সকল ফাইল অ্যাক্সেস (Storage)",
                    description = if (vm.storageGranted) {
                        "দেওয়া হয়েছে — প্রোজেক্ট ও /sdcard ফাইল পড়া-লেখা যাবে"
                    } else {
                        "প্রোজেক্ট ফোল্ডার ও Termux-এ কাজ করার জন্য জরুরি"
                    },
                    granted = vm.storageGranted,
                    testTagPrefix = "perm_storage",
                    onGrant = { requestStoragePermission() }
                )
            }

            // 2. Media (Photos, Videos, Audio)
            item(key = "perm_media") {
                PermissionRowCard(
                    icon = Icons.Default.PermMedia,
                    title = "মিডিয়া অ্যাক্সেস (ছবি, ভিডিও, অডিও)",
                    description = if (vm.mediaGranted) {
                        "দেওয়া হয়েছে — ফাইল ও ছবি চ্যাটে যুক্ত করা যাবে"
                    } else {
                        "ডকুমেন্ট, ছবি ও অডিও অ্যাটাচমেন্টের জন্য প্রয়োজন"
                    },
                    granted = vm.mediaGranted,
                    testTagPrefix = "perm_media",
                    onGrant = { requestMediaPermission() }
                )
            }

            // 3. Microphone (Voice Input)
            item(key = "perm_mic") {
                PermissionRowCard(
                    icon = Icons.Default.Mic,
                    title = "মাইক্রোফোন (ভয়েস ইনপুট)",
                    description = if (vm.micGranted) {
                        "দেওয়া হয়েছে — বাংলা ও ইংরেজি ভয়েস টাইপিং সক্রিয়"
                    } else {
                        "কথা বলে প্রম্পট লেখার জন্য মাইক্রোফোন অনুমতি দিন"
                    },
                    granted = vm.micGranted,
                    testTagPrefix = "perm_mic",
                    onGrant = { requestMicPermission() }
                )
            }

            // 4. Notifications
            item(key = "perm_notif") {
                PermissionRowCard(
                    icon = Icons.Default.Notifications,
                    title = "নোটিফিকেশন (Notifications)",
                    description = if (vm.notifGranted) {
                        "দেওয়া হয়েছে — ব্যাকগ্রাউন্ড এজেন্ট ও ইনস্টল অগ্রগতি দেখাবে"
                    } else {
                        "ব্যাকগ্রাউন্ড টাস্ক ও ইনস্টলেশন আপডেট পেতে প্রয়োজন"
                    },
                    granted = vm.notifGranted,
                    testTagPrefix = "perm_notif",
                    onGrant = { requestNotifPermission() }
                )
            }

            // 5. Battery Optimization Exemption
            item(key = "perm_battery") {
                PermissionRowCard(
                    icon = Icons.Default.BatteryChargingFull,
                    title = "ব্যাটারি অপ্টিমাইজেশন বন্ধ",
                    description = if (vm.batteryExemptGranted) {
                        "দেওয়া হয়েছে — ব্যাকগ্রাউন্ডে এজেন্ট ও টার্মিনাল সচল থাকবে"
                    } else {
                        "মিনিমাইজ করলে Android যেন এজেন্ট বন্ধ না করে সেজন্য বন্ধ করুন"
                    },
                    granted = vm.batteryExemptGranted,
                    grantLabel = "বন্ধ করুন",
                    testTagPrefix = "perm_battery",
                    onGrant = { requestBatteryExemption() }
                )
            }

            // ── Runtimes Header ──────────────────────────────────────────────
            item(key = "runtimes_header") {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "টার্মিনাল টুলস (${Runtimes.all.count { vm.selectedRuntimes[it.id] != false }}/${Runtimes.all.size} সিলেক্ট)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { vm.selectAll() },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("সব নিন") }
                        TextButton(
                            onClick = { vm.deselectAll() },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("সব বাদ") }
                    }
                    if (vm.pkgMissing) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "প্যাকেজ ম্যানেজার প্রস্তুত হচ্ছে না — পাশে retry চাপুন অথবা নিচে \"এড়িয়ে যান\" চাপলে পরে Settings থেকে ইনস্টল করা যাবে।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            items(Runtimes.all, key = { it.id }) { item ->
                RuntimeRow(
                    item = item,
                    state = vm.states[item.id] ?: InstallState.NOT_INSTALLED,
                    progress = vm.progress[item.id] ?: 0f,
                    selected = vm.selectedRuntimes[item.id] ?: true,
                    showCheckbox = true,
                    onToggle = { vm.toggleRuntime(item.id) },
                    onRetry = {
                        if (vm.allPermissionsGranted) {
                            vm.retry(item)
                        } else {
                            startGrantAllPermissions()
                        }
                    }
                )
            }

            item(key = "install_log") {
                if (vm.log.isNotEmpty()) {
                    LogCard(lines = vm.log)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        val selectedCount = Runtimes.all.count { vm.selectedRuntimes[it.id] != false }

        if (!vm.allPermissionsGranted) {
            Button(
                onClick = { startGrantAllPermissions() },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("setup_primary_grant_all_button")
            ) {
                Text("সব পারমিশন দিন (${vm.grantedPermissionsCount}/${vm.totalPermissionsCount})")
            }
        } else if (selectedCount > 0) {
            Button(
                onClick = { vm.installAll() },
                enabled = !vm.installing,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("setup_install_tools_button")
            ) {
                Text(
                    if (vm.installing) "ইনস্টল হচ্ছে…"
                    else "$selectedCount টি টুল ইনস্টল করুন"
                )
            }
        } else {
            Button(
                onClick = { vm.completeSetupWithoutRuntimes() },
                enabled = !vm.installing,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("setup_finish_button")
            ) {
                Text("সেটআপ সম্পন্ন করুন")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = { vm.skipSetup() },
            enabled = !vm.installing,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("setup_skip_button")
        ) {
            Text("এড়িয়ে যান — পরে করবো")
        }
    }
}

@Composable
private fun PermissionRowCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    grantLabel: String = "অনুমতি দিন",
    testTagPrefix: String,
    onGrant: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (granted) SuccessGreen.copy(alpha = 0.08f)
                else MaterialTheme.colorScheme.surfaceContainerLow
            )
            .border(
                1.dp,
                if (granted) SuccessGreen.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("${testTagPrefix}_card")
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    if (granted) SuccessGreen.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.primaryContainer
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (granted) SuccessGreen else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = if (granted) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (granted) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Granted",
                tint = SuccessGreen,
                modifier = Modifier
                    .size(24.dp)
                    .testTag("${testTagPrefix}_granted_icon")
            )
        } else {
            OutlinedButton(
                onClick = onGrant,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("${testTagPrefix}_grant_button")
            ) {
                Text(grantLabel)
            }
        }
    }
}

/**
 * Terminal-style log card: shows the FULL install log and a "copy all" button.
 */
@Composable
private fun LogCard(lines: List<String>) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    var copied by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(lines.size) {
        scrollState.scrollTo(scrollState.maxValue)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1E1E1E))
            .padding(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "টার্মিনাল লগ (${lines.size} লাইন)",
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = {
                    val clipboard =
                        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(
                        ClipData.newPlainText("Ayan Agent setup log", lines.joinToString("\n"))
                    )
                    copied = true
                    scope.launch {
                        delay(2000)
                        copied = false
                    }
                }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (copied) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_svg_check_circle),
                            contentDescription = "Copied",
                            tint = Color(0xFFBB86FC),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = if (copied) "কপি হয়েছে" else "সব কপি করুন",
                        color = Color(0xFFBB86FC)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .verticalScroll(scrollState)
        ) {
            Text(
                text = lines.joinToString("\n"),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = Color(0xFFD0D0D0)
            )
        }
    }
}

@Composable
private fun RuntimeRow(
    item: RuntimeItem,
    state: InstallState,
    progress: Float,
    selected: Boolean = true,
    showCheckbox: Boolean = true,
    onToggle: () -> Unit = {},
    onRetry: () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        label = "runtimeProgress"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showCheckbox) {
                Checkbox(
                    checked = selected || state == InstallState.DONE,
                    onCheckedChange = { onToggle() },
                    enabled = state != InstallState.DONE && state != InstallState.INSTALLING,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "${item.name} ${item.version}", style = MaterialTheme.typography.titleMedium)
                val pct = (progress.coerceIn(0f, 1f) * 100).toInt()
                Text(
                    text = when (state) {
                        InstallState.NOT_INSTALLED -> if (selected) "ইনস্টল হবে" else "বাদ দেওয়া হয়েছে"
                        InstallState.INSTALLING -> if (pct > 0) "ইনস্টল হচ্ছে… $pct%" else "ইনস্টল হচ্ছে…"
                        InstallState.DONE -> "ইনস্টল হয়েছে"
                        InstallState.FAILED -> "ব্যর্থ হয়েছে — আবার চেষ্টা করুন"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when (state) {
                        InstallState.DONE -> MaterialTheme.colorScheme.primary
                        InstallState.FAILED -> MaterialTheme.colorScheme.error
                        InstallState.NOT_INSTALLED -> if (selected)
                            MaterialTheme.colorScheme.onSurfaceVariant
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            when (state) {
                InstallState.DONE -> Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                InstallState.FAILED -> IconButton(onClick = onRetry) {
                    Icon(Icons.Default.Refresh, contentDescription = "Retry")
                }
                InstallState.INSTALLING -> CircularProgressIndicator(
                    modifier = Modifier.padding(8.dp),
                    strokeWidth = 2.dp
                )
                InstallState.NOT_INSTALLED -> if (!showCheckbox || selected) Icon(
                    Icons.Default.Error,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (state == InstallState.INSTALLING || state == InstallState.DONE) {
            LinearProgressIndicator(
                progress = { animatedProgress },
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            )
        }
    }
}
