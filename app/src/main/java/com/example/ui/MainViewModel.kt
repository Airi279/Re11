package com.example.ui

import android.Manifest
import android.app.ActivityManager
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppPreferencesRepository
import com.example.data.AutoexecFolderInfo
import com.example.data.CheckMethod
import com.example.data.CloneAccount
import com.example.data.CloneResourceMetrics
import com.example.data.CloneStatus
import com.example.data.CookieCopyFormat
import com.example.data.DeviceMode
import com.example.data.RemoteCloudConfig
import com.example.data.RemoteCommand
import com.example.data.SystemStatsSnapshot
import com.example.data.VaultAccountEntry
import com.example.data.VaultCategory
import com.example.data.VirtualDisplayResolution
import com.example.data.WatchdogSettings
import com.example.data.WorkerSlotState
import com.example.data.WorkerStatusSnapshot
import com.example.service.WatchdogForegroundService
import com.example.service.WatchdogRuntimeHub
import com.example.system.ApkInstallerHelper
import com.example.system.AutoexecInstaller
import com.example.system.CookieParser
import com.example.system.CookieValidator
import com.example.system.FirebaseVaultClient
import com.example.system.RobloxLauncher
import com.example.system.RootHelper
import com.example.system.VirtualDisplayManager
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = AppPreferencesRepository(appContext)

    val settings: StateFlow<WatchdogSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WatchdogSettings())

    val accounts: StateFlow<List<CloneAccount>> = repository.accountsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val vaultEntries: StateFlow<List<VaultAccountEntry>> = repository.vaultEntriesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val workerSnapshots = WatchdogRuntimeHub.workerSnapshots
    val syncStatusText = WatchdogRuntimeHub.syncStatusText

    val isWatchdogRunning = WatchdogRuntimeHub.isWatchdogRunning
    val isOpenOnlyRunning = WatchdogRuntimeHub.isOpenOnlyRunning
    val isServerRunning = WatchdogRuntimeHub.isServerRunning
    val isRooted = WatchdogRuntimeHub.isRooted
    val isLaunchingAll = WatchdogRuntimeHub.isLaunchingAll
    val runtimeStates = WatchdogRuntimeHub.runtimeStates
    val logs = WatchdogRuntimeHub.logs
    val activeCheckLabel = WatchdogRuntimeHub.activeCheckLabel
    val activeCheckTimeMs = WatchdogRuntimeHub.activeCheckTimeMs
    val isOverlayShowing = WatchdogRuntimeHub.isOverlayShowing
    val systemStats = WatchdogRuntimeHub.systemStats
    val cloneMetrics = WatchdogRuntimeHub.cloneMetrics
    val manuallyStoppedPackages = WatchdogRuntimeHub.manuallyStoppedPackages
    val screenThumbnails = WatchdogRuntimeHub.screenThumbnails
    val thumbnailTimestamps = WatchdogRuntimeHub.thumbnailTimestamps
    val virtualDisplayIds = WatchdogRuntimeHub.virtualDisplayIds
    val virtualDisplayStatus = WatchdogRuntimeHub.virtualDisplayStatus

    private val _nowMs = MutableStateFlow(System.currentTimeMillis())
    val nowMs: StateFlow<Long> = _nowMs.asStateFlow()

    private val _autoexecFolders = MutableStateFlow<List<AutoexecFolderInfo>>(emptyList())
    val autoexecFolders: StateFlow<List<AutoexecFolderInfo>> = _autoexecFolders.asStateFlow()

    private val _hasAllFilesAccess = MutableStateFlow(AutoexecInstaller.hasAllFilesAccess())
    val hasAllFilesAccess: StateFlow<Boolean> = _hasAllFilesAccess.asStateFlow()

    private val _isInstallingApk = MutableStateFlow(false)
    val isInstallingApk: StateFlow<Boolean> = _isInstallingApk.asStateFlow()

    private val _apkInstallProgress = MutableStateFlow<String?>(null)
    val apkInstallProgress: StateFlow<String?> = _apkInstallProgress.asStateFlow()

    // Per-device cooldown so Master won't double-send while Worker is booting/consuming deliveries
    private val lastAutoFulfillByDevice = mutableMapOf<String, Long>()
    private val autoFulfillCooldownMs = 35_000L
    private val idleLogoutMutex = Mutex()
    private val pendingLogoutTtlMs = 90_000L
    private val pendingLogoutSlotExpiry = mutableMapOf<String, Long>()
    private val pendingLogoutEntryExpiry = mutableMapOf<String, Long>()

    private val _hasOverlayPermission = MutableStateFlow(checkOverlayPermission())
    val hasOverlayPermission: StateFlow<Boolean> = _hasOverlayPermission.asStateFlow()

    private val _hasNotificationPermission = MutableStateFlow(checkNotificationPermission())
    val hasNotificationPermission: StateFlow<Boolean> = _hasNotificationPermission.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    init {
        viewModelScope.launch {
            runCatching { repository.ensureSecretsEncrypted() }
            val initialSettings = repository.settingsFlow.first()
            if (initialSettings.deviceMode == DeviceMode.WORKER) {
                refreshRootStatus()
                scanRobloxClones(autoTriggered = true)
                if (initialSettings.followMaster && initialSettings.isSyncConfigured) {
                    pullRemoteConfigFromCloud(showFeedback = false)
                }
            } else if (initialSettings.isSyncConfigured) {
                syncVaultAndWorkersInternal(initialSettings, showFeedback = false, includeVault = true)
            }
        }
        viewModelScope.launch {
            while (isActive) {
                _nowMs.value = System.currentTimeMillis()
                delay(1000L)
            }
        }
        // Lightweight 30s poll in Master Mode: check workers only;
        // fetch full cookie vault ONLY when a worker actually requests cookies.
        viewModelScope.launch {
            while (isActive) {
                val s = repository.settingsFlow.first()
                if (s.deviceMode == DeviceMode.MASTER && s.isSyncConfigured) {
                    syncVaultAndWorkersInternal(s, showFeedback = false, includeVault = false)
                }
                delay(30_000L)
            }
        }
        // Lightweight 30s poll in Worker Mode while Rejoin/Watchdog is OFF:
        // handles Master REMOTE_LOGOUT / REMOTE_LOGOUT_ALL / START_ALL commands;
        // other commands (STOP_ALL / DEPLOY) stay queued until Watchdog starts.
        viewModelScope.launch {
            while (isActive) {
                val s = repository.settingsFlow.first()
                if (s.deviceMode == DeviceMode.WORKER && s.isSyncConfigured && !isWatchdogRunning.value) {
                    pollWorkerLogoutCommandsWhenIdle(s)
                }
                delay(30_000L)
            }
        }
        // Lightweight 6s stats poll in Worker mode when Watchdog is idle so system summary stays live.
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val s = repository.settingsFlow.first()
                if (s.deviceMode == DeviceMode.WORKER && !isWatchdogRunning.value) {
                    sampleIdleSystemStats()
                }
                delay(6_000L)
            }
        }
    }

    private suspend fun sampleIdleSystemStats() {
        var ramPct: Int? = null
        var ramFreeMb: Long? = null
        var ramTotalMb: Long? = null
        runCatching {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am.getMemoryInfo(memInfo)
            if (memInfo.totalMem > 0L) {
                val used = (memInfo.totalMem - memInfo.availMem).coerceAtLeast(0L)
                ramPct = ((used * 100L) / memInfo.totalMem).toInt().coerceIn(0, 100)
                ramFreeMb = memInfo.availMem / (1024L * 1024L)
                ramTotalMb = memInfo.totalMem / (1024L * 1024L)
            }
        }
        val tempC = RootHelper.readDeviceTempCelsius() ?: runCatching {
            val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val tenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
            if (tenths == Int.MIN_VALUE || tenths <= 0) null else (tenths / 10f).takeIf { it in 0f..90f }
        }.getOrNull()
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val cpuPct = runCatching {
            val load = java.io.File("/proc/loadavg").bufferedReader().use { it.readLine() }
                ?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.toDoubleOrNull()
            if (load != null) ((load / cores) * 100.0).toInt().coerceIn(0, 100) else null
        }.getOrNull()
        WatchdogRuntimeHub.setSystemStats(
            SystemStatsSnapshot(
                cpuPercent = cpuPct ?: WatchdogRuntimeHub.systemStats.value.cpuPercent,
                cpuCores = cores,
                ramPercent = ramPct,
                ramFreeMb = ramFreeMb,
                ramTotalMb = ramTotalMb,
                tempCelsius = tempC,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        val rooted = WatchdogRuntimeHub.isRooted.value == true
        if (rooted) {
            val enabled = accounts.value.filter { it.enabled }
            if (enabled.isNotEmpty()) {
                val samples = RootHelper.sampleProcessStats(enabled.map { it.packageName })
                val now = System.currentTimeMillis()
                val metrics = enabled.associate { acc ->
                    val smp = samples[acc.packageName]
                    acc.packageName to CloneResourceMetrics(
                        packageName = acc.packageName,
                        pid = smp?.pid,
                        cpuPercent = WatchdogRuntimeHub.cloneMetrics.value[acc.packageName]?.cpuPercent,
                        ramMb = smp?.let { (it.rssKb / 1024L).toInt().coerceAtLeast(0) },
                        updatedAtMs = now
                    )
                }
                WatchdogRuntimeHub.setCloneMetrics(metrics)
            }
        }
    }

    private fun checkOverlayPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(appContext)

    private fun checkNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    fun refreshRootStatus() {
        viewModelScope.launch {
            val rooted = RootHelper.isRooted()
            WatchdogRuntimeHub.setRooted(rooted)
        }
    }

    fun refreshPermissionStates() {
        _hasAllFilesAccess.value = AutoexecInstaller.hasAllFilesAccess()
        _hasOverlayPermission.value = checkOverlayPermission()
        _hasNotificationPermission.value = checkNotificationPermission()
        refreshAutoexecFolders()
        if (isWatchdogRunning.value) {
            WatchdogForegroundService.refreshOverlay(appContext)
        }
    }

    fun refreshAutoexecFolders() {
        viewModelScope.launch {
            val s = repository.settingsFlow.first()
            _autoexecFolders.value = AutoexecInstaller.scanFolders(
                appContext,
                s.customAutoexecPaths,
                s.safTreeUris
            )
        }
    }

    // --- Watchdog Service & Window Tiling Actions ---

    fun toggleWatchdog() {
        if (isWatchdogRunning.value) {
            WatchdogForegroundService.stopWatchdog(appContext)
            emitMessage("สั่งหยุดระบบเฝ้าดู Ice Cream แล้ว")
        } else {
            WatchdogForegroundService.startWatchdog(appContext)
            emitMessage("เริ่มระบบ Local Server :8080, Overlay และ Watchdog แล้ว")
        }
    }

    fun toggleOpenAllNoRejoin(): Boolean {
        return if (isOpenOnlyRunning.value) {
            WatchdogForegroundService.stopWatchdog(appContext)
            emitMessage("สั่งปิดทุกจอแล้ว")
            false
        } else {
            val enabledList = accounts.value.filter { it.enabled }
            if (enabledList.isEmpty()) {
                emitMessage("ยังไม่มีตัวโคลนที่เปิดใช้งาน กรุณาไปเพิ่มในแท็บจัดการบัญชี")
                return false
            }
            WatchdogForegroundService.openAllNoRejoin(appContext, enabledList.map { it.packageName })
            emitMessage("กำลังเปิด ${enabledList.size} จอ (ไม่รีจอยอัตโนมัติ)...")
            true
        }
    }

    fun startAndLaunchAll(selectedPackages: List<String>? = null): Boolean {
        val enabledList = accounts.value.filter { it.enabled }
        if (enabledList.isEmpty()) {
            emitMessage("ยังไม่มีตัวโคลนที่เปิดใช้งาน กรุณาไปเพิ่มในแท็บจัดการบัญชี")
            return false
        }
        val targets = if (selectedPackages != null) {
            val allowed = selectedPackages.toSet()
            enabledList.filter { allowed.contains(it.packageName) }.map { it.packageName }
        } else {
            null
        }
        if (targets != null && targets.isEmpty()) {
            emitMessage("กรุณาเลือกอย่างน้อย 1 จอที่จะเปิด")
            return false
        }
        WatchdogForegroundService.startAndLaunchAll(appContext, targets)
        return true
    }

    fun launchAllEnabled() {
        val enabledCount = accounts.value.count { it.enabled }
        if (enabledCount == 0) {
            emitMessage("ยังไม่มีตัวโคลนที่เปิดใช้งาน กรุณาเพิ่มหรือเปิดสวิตช์ในแท็บจัดการบัญชี")
            return
        }
        WatchdogForegroundService.launchAll(appContext)
        emitMessage("กำลังทยอยเปิดเกมทั้งหมด $enabledCount จอ (พร้อมจัดเรียง & ปรับภาพ/เสียง)...")
    }

    fun tileAllWindowsNow() {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val enabled = accounts.value.filter { it.enabled }
                val res = RootHelper.tileCloneWindows(
                    appContext,
                    enabled.map { it.packageName }
                )
                emitMessage(res.message)
                WatchdogRuntimeHub.addLog("TILE", res.message, isError = !res.success)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun rejoinSingle(packageName: String) {
        WatchdogRuntimeHub.clearManuallyStopped(packageName)
        WatchdogForegroundService.rejoinSingle(appContext, packageName)
        emitMessage("กำลังดึง $packageName เข้าเกมใหม่...")
    }

    fun stopSingle(packageName: String) {
        if (isWatchdogRunning.value || isOpenOnlyRunning.value) {
            WatchdogForegroundService.stopSingle(appContext, packageName)
            emitMessage("กำลังสั่งหยุด $packageName...")
        } else {
            viewModelScope.launch {
                WatchdogRuntimeHub.markManuallyStopped(packageName)
                val rooted = WatchdogRuntimeHub.isRooted.value ?: RootHelper.isRooted().also {
                    WatchdogRuntimeHub.setRooted(it)
                }
                if (rooted) {
                    RootHelper.forceStopPackage(packageName)
                }
                WatchdogRuntimeHub.updateRuntimeState(
                    packageName = packageName,
                    status = CloneStatus.DISCONNECTED,
                    processRunning = false
                )
                WatchdogRuntimeHub.addLog(packageName, "สั่งหยุดจอนี้แล้ว")
                emitMessage("หยุด $packageName แล้ว")
            }
        }
    }

    fun refreshSessionStatsNow() {
        viewModelScope.launch(Dispatchers.IO) {
            sampleIdleSystemStats()
            emitMessage("อัปเดตสถานะ CPU / RAM / อุณหภูมิแล้ว")
        }
    }

    fun captureThumbnailsNow() {
        if (isWatchdogRunning.value) {
            WatchdogForegroundService.captureThumbnailsNow(appContext)
            emitMessage("จะจับภาพจอทันทีที่สลับไปหน้าจอลอยของตัวโคลน")
        } else {
            emitMessage("กรุณากด Start เพื่อให้ระบบจับภาพจออัตโนมัติระหว่างเปิดตัวโคลน")
        }
    }

    fun setUseVirtualDisplays(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(useVirtualDisplays = enabled) }
            if (!enabled) {
                if (WatchdogRuntimeHub.virtualDisplayIds.value.isNotEmpty()) {
                    WatchdogRuntimeHub.clearVirtualDisplayIds()
                    withContext(Dispatchers.IO) {
                        VirtualDisplayManager.destroyAllDisplays()
                    }
                }
                withContext(Dispatchers.IO) {
                    RootHelper.restoreOverlayAfterVirtual(appContext)
                }
            }
            emitMessage(
                if (enabled) "เปิดโหมด Virtual Display แล้ว (กด Start / เปิดจอ เพื่อเปิดลงจอเสมือน)"
                else "สลับกลับโหมดหน้าต่างลอย (App Cloner) และคืนสิทธิ์หน้าต่างลอยแล้ว"
            )
        }
    }

    fun updateVirtualDisplayResolution(resolution: VirtualDisplayResolution) {
        viewModelScope.launch {
            val prev = settings.value.virtualDisplayResolution
            if (prev == resolution) return@launch
            repository.updateSettings { it.copy(virtualDisplayResolution = resolution) }
            emitMessage("ตั้งความละเอียดจอเสมือนเป็น ${resolution.label} แล้ว (กด Start / Rejoin เพื่อใช้ขนาดใหม่)")
        }
    }

    fun sendVirtualTap(packageName: String, normX: Float, normY: Float) {
        val (w, h, _) = RootHelper.resolveVirtualDisplaySize(
            appContext,
            settings.value.virtualDisplayResolution,
            accounts.value.count { it.enabled }.coerceAtLeast(1)
        )
        viewModelScope.launch(Dispatchers.IO) {
            VirtualDisplayManager.sendTap(packageName, normX, normY, w, h)
        }
    }

    fun sendVirtualSwipe(
        packageName: String,
        normX1: Float,
        normY1: Float,
        normX2: Float,
        normY2: Float,
        durationMs: Int = 220
    ) {
        val (w, h, _) = RootHelper.resolveVirtualDisplaySize(
            appContext,
            settings.value.virtualDisplayResolution,
            accounts.value.count { it.enabled }.coerceAtLeast(1)
        )
        viewModelScope.launch(Dispatchers.IO) {
            VirtualDisplayManager.sendSwipe(packageName, normX1, normY1, normX2, normY2, durationMs, w, h)
        }
    }

    fun sendVirtualKey(packageName: String, keyCode: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            VirtualDisplayManager.sendKey(packageName, keyCode)
        }
    }

    fun sendVirtualText(packageName: String, text: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = VirtualDisplayManager.sendText(packageName, text)
            if (ok) emitMessage("ส่งข้อความไปยังจอนี้แล้ว")
        }
    }

    suspend fun fetchVirtualFrame(packageName: String, quality: Int = 72) =
        VirtualDisplayManager.fetchFrame(packageName, quality)

    fun bringCloneToMainScreen(packageName: String) {
        viewModelScope.launch {
            val target = accounts.value.firstOrNull { it.packageName == packageName }
                ?: CloneAccount(packageName = packageName)
            val res = withContext(Dispatchers.IO) {
                RobloxLauncher.launchClone(appContext, target, displayId = 0)
            }
            res.onSuccess {
                emitMessage("ย้าย $packageName ขึ้นหน้าจอหลักแล้ว")
            }.onFailure { err ->
                emitMessage("ย้ายขึ้นจอหลักไม่สำเร็จ: ${err.message}")
            }
        }
    }

    fun clearLogs() {
        WatchdogRuntimeHub.clearLogs()
    }

    // --- Settings Actions ---

    fun updateCheckInterval(seconds: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(checkIntervalSec = seconds.coerceIn(3, 120)) }
        }
    }

    fun updateDisconnectTimeout(seconds: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(disconnectTimeoutSec = seconds.coerceIn(10, 300)) }
        }
    }

    fun updateLaunchDelay(seconds: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(launchDelaySec = seconds.coerceIn(1, 60)) }
        }
    }

    fun updateCheckMethod(method: CheckMethod) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(checkMethod = method) }
            emitMessage("เปลี่ยนรูปแบบการเช็กสถานะเรียบร้อยแล้ว")
        }
    }

    fun updateEnableOverlay(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(enableOverlay = enabled) }
            if (isWatchdogRunning.value) {
                WatchdogForegroundService.refreshOverlay(appContext)
            }
            if (enabled && !checkOverlayPermission()) {
                emitMessage("กรุณากดอนุญาตสิทธิ์แสดงทับแอปอื่น (Overlay) ก่อนใช้งานแถบลอย")
            }
        }
    }

    fun updateUltraLowMode(enabled: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.updateSettings {
                    it.copy(
                        ultraLowMode = enabled,
                        optDisable3dRender = enabled,
                        optFpsCapEnabled = enabled,
                        optPotatoMode = enabled,
                        optPeriodicGc = enabled,
                        optClearCache = enabled,
                        optDisableAnimations = enabled,
                        optScaleDisplay = enabled,
                        optLightWatchdog = enabled,
                        optStripTexturesAndClothing = enabled,
                        optStripWorldLighting = enabled,
                        optDisableOverlayPulse = enabled,
                        optSlowOverlayStats = enabled,
                        optSlowHeartbeat = enabled,
                        optLockRefreshRate = enabled,
                        optHideCoreGuiAndReassert3d = enabled
                    )
                }
                val s = repository.settingsFlow.first()
                val rooted = withContext(Dispatchers.IO) { RootHelper.isRooted() }
                if (rooted) {
                    if (enabled) {
                        val pkgs = accounts.value.map { it.packageName }
                        RootHelper.clearCloneCaches(pkgs)
                        RootHelper.applySystemTweaks(
                            disableAnimations = true,
                            scaleDisplay = true,
                            displayDpi = s.optDisplayDpi
                        )
                        RootHelper.applyRefreshRate60()
                    } else {
                        RootHelper.restoreSystemTweaks()
                    }
                }
                if (isWatchdogRunning.value) {
                    WatchdogForegroundService.refreshOverlay(appContext)
                }
                reinstallAutoexecWithSettings(s)
                emitMessage(
                    if (enabled) {
                        if (rooted) "เปิดรายการประหยัดเครื่องทั้งหมดแล้ว (FPS ${s.optFpsCapValue})"
                        else "เปิดรายการประหยัดเครื่องในสคริปต์ทั้งหมดแล้ว (ไม่พบ Root จึงข้ามการปรับระบบ)"
                    } else {
                        if (rooted) "ปิดรายการประหยัดเครื่องทั้งหมด และคืนค่าหน้าจอ/สคริปต์เดิมแล้ว"
                        else "ปิดรายการประหยัดเครื่องทั้งหมด และอัปเดตสคริปต์กลับเป็นปกติแล้ว"
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateResourceOption(key: String, enabled: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.updateSettings { current ->
                    val next = when (key) {
                        "disable3d" -> current.copy(optDisable3dRender = enabled)
                        "fpsCap" -> current.copy(optFpsCapEnabled = enabled)
                        "potato" -> current.copy(optPotatoMode = enabled)
                        "gc" -> current.copy(optPeriodicGc = enabled)
                        "stripTextures" -> current.copy(optStripTexturesAndClothing = enabled)
                        "stripWorld" -> current.copy(optStripWorldLighting = enabled)
                        "clearCache" -> current.copy(optClearCache = enabled)
                        "animations" -> current.copy(optDisableAnimations = enabled)
                        "scaleDisplay" -> current.copy(optScaleDisplay = enabled)
                        "disableOverlayPulse" -> current.copy(optDisableOverlayPulse = enabled)
                        "slowOverlayStats" -> current.copy(optSlowOverlayStats = enabled)
                        "slowHeartbeat" -> current.copy(optSlowHeartbeat = enabled)
                        "lockRefreshRate" -> current.copy(optLockRefreshRate = enabled)
                        "hideCoreGuiAndReassert3d" -> current.copy(optHideCoreGuiAndReassert3d = enabled)
                        "lightWatchdog" -> current.copy(optLightWatchdog = enabled)
                        else -> current
                    }
                    val allOn = next.optDisable3dRender &&
                        next.optFpsCapEnabled &&
                        next.optPotatoMode &&
                        next.optPeriodicGc &&
                        next.optStripTexturesAndClothing &&
                        next.optStripWorldLighting &&
                        next.optClearCache &&
                        next.optDisableAnimations &&
                        next.optScaleDisplay &&
                        next.optDisableOverlayPulse &&
                        next.optSlowOverlayStats &&
                        next.optSlowHeartbeat &&
                        next.optLockRefreshRate &&
                        next.optHideCoreGuiAndReassert3d &&
                        next.optLightWatchdog
                    next.copy(ultraLowMode = allOn)
                }
                val s = repository.settingsFlow.first()
                when (key) {
                    "disable3d", "fpsCap", "potato", "gc", "stripTextures", "stripWorld", "slowHeartbeat", "hideCoreGuiAndReassert3d" -> reinstallAutoexecWithSettings(s)
                    "clearCache" -> if (enabled) {
                        val cleared = withContext(Dispatchers.IO) {
                            if (RootHelper.isRooted()) RootHelper.clearCloneCaches(accounts.value.map { it.packageName }) else 0
                        }
                        emitMessage(if (cleared > 0) "ล้างแคชชั่วคราว/log/http แล้ว $cleared จอ" else "ต้องใช้สิทธิ์ Root (su) เพื่อล้างแคช")
                    }
                    "animations" -> {
                        val ok = withContext(Dispatchers.IO) {
                            if (!RootHelper.isRooted()) false
                            else if (enabled) RootHelper.applySystemTweaks(disableAnimations = true, scaleDisplay = false)
                            else RootHelper.restoreAnimations()
                        }
                        if (!ok) emitMessage("ต้องใช้สิทธิ์ Root (su) เพื่อปรับอนิเมชันระบบ")
                    }
                    "scaleDisplay" -> {
                        val ok = withContext(Dispatchers.IO) {
                            if (!RootHelper.isRooted()) false
                            else if (enabled) RootHelper.applySystemTweaks(
                                disableAnimations = false,
                                scaleDisplay = true,
                                displayDpi = s.optDisplayDpi
                            )
                            else RootHelper.restoreDisplaySize()
                        }
                        if (!ok) emitMessage("ต้องใช้สิทธิ์ Root (su) เพื่อปรับ DPI หน้าจอ")
                    }
                    "disableOverlayPulse", "slowOverlayStats" -> {
                        if (isWatchdogRunning.value) {
                            WatchdogForegroundService.refreshOverlay(appContext)
                        }
                    }
                    "lockRefreshRate" -> {
                        val ok = withContext(Dispatchers.IO) {
                            if (!RootHelper.isRooted()) false
                            else if (enabled) RootHelper.applyRefreshRate60()
                            else RootHelper.restoreRefreshRate()
                        }
                        if (!ok) emitMessage("ต้องใช้สิทธิ์ Root (su) เพื่อปรับ Refresh Rate หน้าจอ")
                    }
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateDisplayDpi(dpi: Int) {
        val safe = dpi.coerceIn(240, 1000)
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.updateSettings { it.copy(optDisplayDpi = safe) }
                val s = repository.settingsFlow.first()
                if (s.optScaleDisplay) {
                    val ok = withContext(Dispatchers.IO) {
                        if (!RootHelper.isRooted()) false
                        else RootHelper.applySystemTweaks(
                            disableAnimations = false,
                            scaleDisplay = true,
                            displayDpi = safe
                        )
                    }
                    emitMessage(
                        if (ok) "ปรับ DPI หน้าจอเป็น $safe แล้ว"
                        else "บันทึกค่า DPI $safe แล้ว (ต้องใช้ Root เพื่อปรับจริง)"
                    )
                } else {
                    emitMessage("เลือก DPI $safe แล้ว (เปิดสวิตช์ปรับ DPI หน้าจอเพื่อใช้งาน)")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateFpsCapValue(fps: Int) {
        val safeFps = fps.coerceIn(1, 240)
        viewModelScope.launch {
            repository.updateSettings { it.copy(optFpsCapValue = safeFps) }
            val s = repository.settingsFlow.first()
            if (s.optFpsCapEnabled) {
                reinstallAutoexecWithSettings(s)
                emitMessage("บันทึกค่าล็อก FPS = $safeFps และอัปเดตสคริปต์แล้ว")
            } else {
                emitMessage("บันทึกค่า FPS = $safeFps แล้ว (เปิดสวิตช์ล็อก FPS เพื่อใช้งาน)")
            }
        }
    }

    private suspend fun reinstallAutoexecWithSettings(s: com.example.data.WatchdogSettings) {
        AutoexecInstaller.installToAllTargets(
            context = appContext,
            customPaths = s.customAutoexecPaths,
            safTreeUris = s.safTreeUris,
            autoLowGraphics = s.autoLowGraphics,
            autoMuteAudio = s.autoMuteAudio,
            customUserScript = s.customUserScript,
            ultraLowMode = false,
            disable3dRender = s.optDisable3dRender,
            fpsCapEnabled = s.optFpsCapEnabled,
            fpsCapValue = s.optFpsCapValue,
            potatoMode = s.optPotatoMode,
            periodicGc = s.optPeriodicGc,
            stripTexturesAndClothing = s.optStripTexturesAndClothing,
            stripWorldLighting = s.optStripWorldLighting,
            slowHeartbeat = s.optSlowHeartbeat,
            hideCoreGuiAndReassert3d = s.optHideCoreGuiAndReassert3d
        )
    }

    fun resetDisplaySizeNow() {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val ok = withContext(Dispatchers.IO) {
                    if (RootHelper.isRooted()) RootHelper.restoreSystemTweaks() else false
                }
                emitMessage(
                    if (ok) "คืนค่าขนาดหน้าจอและความเร็วอนิเมชันเดิมแล้ว"
                    else "ต้องใช้สิทธิ์ Root (su) เพื่อคืนค่าขนาดหน้าจอ"
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateAutoTileWindows(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(autoTileWindows = enabled) }
            if (enabled) {
                emitMessage("เปิดจัดขนาดและเรียงหน้าต่างทุกจออัตโนมัติแล้ว")
            }
        }
    }

    fun updateAutoLowGraphics(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(autoLowGraphics = enabled) }
        }
    }

    fun updateAutoMuteAudio(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(autoMuteAudio = enabled) }
        }
    }

    fun updateCustomUserScript(script: String) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(customUserScript = script) }
        }
    }

    fun applyRobloxOptimizerNow() {
        viewModelScope.launch {
            val s = repository.settingsFlow.first()
            val list = accounts.value
            if (list.isEmpty()) {
                emitMessage("ยังไม่มีตัวโคลนในรายการ")
                return@launch
            }
            _isBusy.value = true
            try {
                val rooted = RootHelper.isRooted()
                WatchdogRuntimeHub.setRooted(rooted)
                if (!rooted) {
                    emitMessage("ไม่พบสิทธิ์ Root — สคริปต์ Lua จะปรับกราฟิก/เสียงให้อัตโนมัติตอนเข้าเกมแทน")
                    return@launch
                }
                var updated = 0
                list.forEach { acc ->
                    if (RootHelper.applyRobloxLowGraphicsAndMute(acc.packageName, s.autoLowGraphics, s.autoMuteAudio)) {
                        updated++
                    }
                }
                emitMessage("ปรับกราฟิกต่ำสุด/ปิดเสียงผ่านไฟล์ระบบสำเร็จ $updated/${list.size} จอ")
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateCopyFormat(format: CookieCopyFormat) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(copyFormat = format) }
        }
    }

    fun addCustomAutoexecPath(rawPath: String) {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(customAutoexecPaths = (it.customAutoexecPaths + trimmed).distinct())
            }
            refreshAutoexecFolders()
            emitMessage("เพิ่มโฟลเดอร์ Autoexec กำหนดเองแล้ว")
        }
    }

    fun removeCustomAutoexecPath(path: String) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(customAutoexecPaths = it.customAutoexecPaths.filterNot { p -> p == path })
            }
            refreshAutoexecFolders()
        }
    }

    fun addSafTreeUri(uri: Uri) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(safTreeUris = (it.safTreeUris + uri.toString()).distinct())
            }
            refreshAutoexecFolders()
            emitMessage("เพิ่มโฟลเดอร์ผ่าน SAF แล้ว")
        }
    }

    fun removeSafTreeUri(uriStr: String) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(safTreeUris = it.safTreeUris.filterNot { u -> u == uriStr })
            }
            refreshAutoexecFolders()
        }
    }

    fun installAutoexecScript() {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val s = repository.settingsFlow.first()
                val res = AutoexecInstaller.installToAllTargets(
                    context = appContext,
                    customPaths = s.customAutoexecPaths,
                    safTreeUris = s.safTreeUris,
                    autoLowGraphics = s.autoLowGraphics,
                    autoMuteAudio = s.autoMuteAudio,
                    customUserScript = s.customUserScript,
                    ultraLowMode = false,
                    disable3dRender = s.optDisable3dRender,
                    fpsCapEnabled = s.optFpsCapEnabled,
                    fpsCapValue = s.optFpsCapValue,
                    potatoMode = s.optPotatoMode,
                    periodicGc = s.optPeriodicGc,
                    stripTexturesAndClothing = s.optStripTexturesAndClothing,
                    stripWorldLighting = s.optStripWorldLighting
                )
                _autoexecFolders.value = res.updatedFolders
                if (res.successCount > 0) {
                    val customNote = if (s.customUserScript.isNotBlank()) " + สคริปต์ของคุณ" else ""
                    emitMessage("ติดตั้ง ${AutoexecInstaller.SCRIPT_FILE_NAME}$customNote สำเร็จ ${res.successCount} โฟลเดอร์")
                } else {
                    emitMessage("ติดตั้งไม่สำเร็จ กรุณาอนุญาตสิทธิ์พื้นที่จัดเก็บหรือเลือกโฟลเดอร์ผ่าน SAF")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    // --- Account & Cookie Manager Actions ---

    /**
     * Scans Roblox & renamed clone apps AND automatically installs Autoexec scripts into detected executor folders.
     */
    fun scanRobloxClones(autoTriggered: Boolean = false) {
        viewModelScope.launch {
            if (!autoTriggered) _isBusy.value = true
            try {
                val scanned = withContext(Dispatchers.IO) {
                    RobloxLauncher.scanInstalledClones(appContext)
                }
                var addedCount = 0
                val s = repository.settingsFlow.first()
                if (scanned.isNotEmpty()) {
                    repository.updateAccounts { current ->
                        val existingMap = current.associateBy { it.packageName }
                        val merged = current.toMutableList()
                        for (item in scanned) {
                            if (!existingMap.containsKey(item.packageName)) {
                                merged.add(
                                    item.copy(
                                        placeId = item.placeId.ifBlank { s.defaultPlaceId },
                                        vipLink = item.vipLink.ifBlank { s.defaultVipLink }
                                    )
                                )
                                addedCount++
                            }
                        }
                        merged.sortedBy { it.packageName.lowercase() }
                    }
                }

                // Auto-install Autoexec scripts automatically when scanning clones / launching app
                val installRes = AutoexecInstaller.installToAllTargets(
                    context = appContext,
                    customPaths = s.customAutoexecPaths,
                    safTreeUris = s.safTreeUris,
                    autoLowGraphics = s.autoLowGraphics,
                    autoMuteAudio = s.autoMuteAudio,
                    customUserScript = s.customUserScript,
                    ultraLowMode = false,
                    disable3dRender = s.optDisable3dRender,
                    fpsCapEnabled = s.optFpsCapEnabled,
                    fpsCapValue = s.optFpsCapValue,
                    potatoMode = s.optPotatoMode,
                    periodicGc = s.optPeriodicGc,
                    stripTexturesAndClothing = s.optStripTexturesAndClothing,
                    stripWorldLighting = s.optStripWorldLighting
                )
                _autoexecFolders.value = installRes.updatedFolders

                val cloneSummary = if (scanned.isEmpty()) {
                    "ไม่พบแอป Roblox หรือตัวโคลนในเครื่อง"
                } else if (addedCount > 0) {
                    "พบแอปโคลน ${scanned.size} ตัว (เพิ่มใหม่ $addedCount)"
                } else {
                    "พบแอปโคลน ${scanned.size} ตัว (มีครบแล้ว)"
                }
                val scriptSummary = if (installRes.successCount > 0) {
                    " • ใส่สคริปต์ออโต้ ${installRes.successCount} โฟลเดอร์"
                } else ""

                if (!autoTriggered) {
                    emitMessage(cloneSummary + scriptSummary)
                }
                WatchdogRuntimeHub.addLog(
                    if (autoTriggered) "AUTO" else "SCAN",
                    cloneSummary + scriptSummary
                )
            } finally {
                if (!autoTriggered) _isBusy.value = false
            }
        }
    }

    fun toggleSelectAll(selectAll: Boolean) {
        viewModelScope.launch {
            repository.updateAccounts { list ->
                list.map { it.copy(selectedForBatch = selectAll) }
            }
        }
    }

    fun toggleAccountSelection(packageName: String) {
        viewModelScope.launch {
            repository.updateAccounts { list ->
                list.map {
                    if (it.packageName == packageName) {
                        it.copy(selectedForBatch = !it.selectedForBatch)
                    } else it
                }
            }
        }
    }

    fun toggleAccountEnabled(packageName: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.updateAccounts { list ->
                list.map {
                    if (it.packageName == packageName) it.copy(enabled = enabled) else it
                }
            }
        }
    }

    fun updateAccountTarget(packageName: String, placeId: String, vipLink: String) {
        viewModelScope.launch {
            repository.updateAccounts { list ->
                list.map {
                    if (it.packageName == packageName) {
                        it.copy(placeId = placeId.trim(), vipLink = vipLink.trim())
                    } else it
                }
            }
            emitMessage("บันทึก Place ID / ลิงก์ VIP ของ $packageName แล้ว")
        }
    }

    fun batchUpdateTarget(
        packageNames: List<String>,
        placeId: String,
        vipLink: String,
        clearVip: Boolean = false
    ) {
        val cleanPlace = placeId.filter { it.isDigit() }.take(32)
        val cleanVip = vipLink.trim().take(512)
        if (cleanPlace.isEmpty() && cleanVip.isEmpty() && !clearVip) {
            emitMessage("กรุณากรอก Place ID หรือลิงก์ VIP Server ก่อนบันทึก")
            return
        }
        val targetSet = packageNames.toSet()
        viewModelScope.launch {
            var savedPlace = ""
            repository.updateSettings { current ->
                savedPlace = cleanPlace.ifBlank { current.defaultPlaceId }
                current.copy(
                    defaultPlaceId = savedPlace,
                    defaultVipLink = when {
                        clearVip -> ""
                        cleanVip.isNotEmpty() -> cleanVip
                        else -> current.defaultVipLink
                    }
                )
            }
            if (targetSet.isNotEmpty()) {
                repository.updateAccounts { list ->
                    list.map { acc ->
                        if (acc.packageName in targetSet) {
                            acc.copy(
                                placeId = if (cleanPlace.isNotEmpty()) cleanPlace else acc.placeId,
                                vipLink = when {
                                    clearVip -> ""
                                    cleanVip.isNotEmpty() -> cleanVip
                                    else -> acc.vipLink
                                }
                            )
                        } else acc
                    }
                }
            }
            val placeLabel = if (savedPlace.isNotBlank()) "แมพ $savedPlace" else "ลิงก์ VIP"
            val scopeLabel = if (targetSet.isNotEmpty()) " (${targetSet.size} จอ)" else " (ค่าเริ่มต้น)"
            emitMessage("บันทึก${placeLabel}ถาวรแล้ว$scopeLabel")
        }
    }

    fun removeAccount(packageName: String) {
        viewModelScope.launch {
            repository.updateAccounts { list ->
                list.filterNot { it.packageName == packageName }
            }
            WatchdogRuntimeHub.removePackage(packageName)
            emitMessage("ลบรายการ $packageName แล้ว")
        }
    }

    fun extractAndCopySelectedCookies() {
        viewModelScope.launch {
            val currentAccounts = accounts.value
            val selectedCount = currentAccounts.count { it.selectedForBatch }
            if (selectedCount == 0) {
                emitMessage("กรุณาติ๊กเลือกตัวโคลนอย่างน้อย 1 รายการก่อนดึงคุกกี้")
                return@launch
            }
            _isBusy.value = true
            try {
                val rooted = RootHelper.isRooted()
                WatchdogRuntimeHub.setRooted(rooted)
                if (!rooted) {
                    emitMessage("ไม่พบสิทธิ์ Root (su) ไม่สามารถดึงไฟล์ Cookies จาก /data/data ได้")
                    return@launch
                }

                val format = settings.value.copyFormat
                val result = RootHelper.extractSelectedCookies(appContext, currentAccounts, format)

                if (result.extractedCount > 0) {
                    // Save extracted cookies inside each account card locally
                    repository.updateSavedCookiesBatch(result.extractedByPackage)

                    val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText("roblox_cookies", result.clipboardText)
                    clipboard.setPrimaryClip(clip)
                    val extra = if (result.failedPackages.isNotEmpty()) {
                        " (ไม่สำเร็จ ${result.failedPackages.size} จอ)"
                    } else ""
                    emitMessage("ดึง บันทึก และคัดลอกคุกกี้สำเร็จ ${result.extractedCount}/$selectedCount ไอดีแล้ว$extra")
                    WatchdogRuntimeHub.addLog(
                        "COOKIES",
                        "ดึงและบันทึกคุกกี้สำเร็จ ${result.extractedCount} ไอดี และลบไฟล์ชั่วคราวแล้ว"
                    )
                } else {
                    emitMessage("ไม่พบค่า .ROBLOSECURITY ในตัวโคลนที่เลือก")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun extractSingleCookieToAccount(packageName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val rooted = RootHelper.isRooted()
                WatchdogRuntimeHub.setRooted(rooted)
                if (!rooted) {
                    emitMessage("ไม่พบสิทธิ์ Root (su)")
                    return@launch
                }
                val cookie = RootHelper.extractRobloSecurityCookie(appContext, packageName)
                if (!cookie.isNullOrBlank()) {
                    repository.updateSavedCookie(packageName, cookie)
                    emitMessage("ดึงและบันทึกคุกกี้ของ $packageName ไว้ในช่องบัญชีแล้ว")
                } else {
                    emitMessage("ไม่พบค่า .ROBLOSECURITY ใน $packageName")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun injectCookieAndSave(
        packageName: String,
        rawCookie: String,
        launchAfter: Boolean = false
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val report = com.example.system.CookieParser.parseBulkText(rawCookie)
                val parsedEntry = report.entries.firstOrNull()
                val cleaned = (parsedEntry?.cookie
                    ?: rawCookie.trim().removePrefix(".ROBLOSECURITY=").trim()).trim()
                val previousCookie = repository.accountsFlow.first()
                    .firstOrNull { it.packageName == packageName }
                    ?.savedCookie
                    ?.trim()
                    .orEmpty()
                val isNewCookie = cleaned.isNotBlank() && cleaned != previousCookie

                // Avoid force-stopping a running clone if the cookie is identical both locally and in the clone DB.
                if (!isNewCookie && RootHelper.extractRobloSecurityCookie(appContext, packageName)?.trim() == cleaned) {
                    val sameMsg = "เป็นคุกกี้เดิมที่ใช้อยู่แล้ว ไม่รีจอนะครับ"
                    emitMessage(sameMsg)
                    WatchdogRuntimeHub.addLog(packageName, sameMsg, isError = false)
                    return@launch
                }

                val result = RootHelper.injectRobloSecurityCookie(appContext, packageName, cleaned)
                if (result.success) {
                    CookieValidator.invalidate(packageName)
                    if (isNewCookie) {
                        WatchdogRuntimeHub.clearRuntimeForCookieSwap(packageName)
                    }
                    repository.updateSavedCookie(packageName, cleaned)
                    if (!parsedEntry?.username.isNullOrBlank()) {
                        repository.updateKnownUsername(packageName, parsedEntry!!.username, "")
                    }
                    if (launchAfter && isNewCookie) {
                        WatchdogForegroundService.rejoinSingleAfterCookieInject(appContext, packageName)
                    }
                }
                val finalMessage = when {
                    result.success && launchAfter && isNewCookie ->
                        "${result.message} • คุกกี้ใหม่ รี 1 ครั้งแล้วเข้าเกมใหม่"
                    result.success && !isNewCookie ->
                        "${result.message} • คุกกี้เดิม ไม่รีจอนะครับ"
                    else -> result.message
                }
                emitMessage(finalMessage)
                WatchdogRuntimeHub.addLog(
                    packageName,
                    finalMessage,
                    isError = !result.success
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    /**
     * Batch logs in all ticked clones in order using parsed cookie entries,
     * saving both .ROBLOSECURITY and detected username (never password!) locally per clone.
     */
    fun batchInjectCookiesAndSave(
        targetPackages: List<String>,
        entries: List<com.example.system.ParsedCookieEntry>,
        launchAfter: Boolean
    ) {
        if (targetPackages.isEmpty() || entries.isEmpty()) {
            emitMessage("กรุณาติ๊กเลือกตัวโคลนและวางคุกกี้อย่างน้อย 1 รายการ")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val rooted = RootHelper.isRooted()
                WatchdogRuntimeHub.setRooted(rooted)
                if (!rooted) {
                    emitMessage("ไม่พบสิทธิ์ Root (su) ไม่สามารถ Inject คุกกี้ได้")
                    return@launch
                }

                val pairCount = minOf(targetPackages.size, entries.size)
                var successCount = 0
                var restartedCount = 0
                var skippedSameCount = 0
                val accountsByPkg = repository.accountsFlow.first().associateBy { it.packageName }
                val delayMs = repository.settingsFlow.first().launchDelaySec * 1000L

                for (i in 0 until pairCount) {
                    val pkg = targetPackages[i]
                    val entry = entries[i]
                    val cleanedCookie = entry.cookie.trim()
                    val previousCookie = accountsByPkg[pkg]?.savedCookie?.trim().orEmpty()
                    val isNewCookie = cleanedCookie.isNotBlank() && cleanedCookie != previousCookie

                    if (!isNewCookie && RootHelper.extractRobloSecurityCookie(appContext, pkg)?.trim() == cleanedCookie) {
                        successCount++
                        skippedSameCount++
                        WatchdogRuntimeHub.addLog(pkg, "เป็นคุกกี้เดิมที่ใช้อยู่แล้ว ข้ามการรีจอ", isError = false)
                        continue
                    }

                    val result = RootHelper.injectRobloSecurityCookie(appContext, pkg, cleanedCookie)
                    if (result.success) {
                        successCount++
                        CookieValidator.invalidate(pkg)
                        if (isNewCookie) {
                            WatchdogRuntimeHub.clearRuntimeForCookieSwap(pkg)
                        }
                        repository.updateSavedCookie(pkg, cleanedCookie)
                        if (entry.username.isNotBlank()) {
                            repository.updateKnownUsername(pkg, entry.username, "")
                        }
                        if (launchAfter && isNewCookie) {
                            restartedCount++
                            WatchdogForegroundService.rejoinSingleAfterCookieInject(appContext, pkg)
                            if (i < pairCount - 1) delay(delayMs)
                        }
                    }
                    WatchdogRuntimeHub.addLog(pkg, result.message, isError = !result.success)
                }

                val summary = when {
                    launchAfter && restartedCount > 0 ->
                        "ใส่คุกกี้สำเร็จ $successCount/$pairCount จอ • รีเข้าเกมใหม่ $restartedCount จอ (เฉพาะคุกกี้ใหม่)"
                    launchAfter && skippedSameCount == pairCount ->
                        "เป็นคุกกี้เดิมทั้งหมด $pairCount จอ ไม่ได้รีจอครับ"
                    else ->
                        "ใส่และบันทึกคุกกี้สำเร็จ $successCount/$pairCount จอ"
                }
                emitMessage(summary)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun copyCleanCookies(entries: List<com.example.system.ParsedCookieEntry>, includeUsername: Boolean) {
        if (entries.isEmpty()) {
            emitMessage("ยังไม่พบคุกกี้ที่คัดแยกได้")
            return
        }
        val text = com.example.system.CookieParser.formatCleanCookies(entries, includeUsername)
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("clean_roblox_cookies", text))
        emitMessage("คัดลอกคุกกี้ที่คัดแยกแล้วจำนวน ${entries.size} อันลง Clipboard")
    }

    fun clearSavedCookie(packageName: String) {
        viewModelScope.launch {
            repository.updateSavedCookie(packageName, "")
            emitMessage("ล้างคุกกี้ที่บันทึกไว้ของ $packageName แล้ว")
        }
    }

    fun copySingleCookie(cookie: String) {
        if (cookie.isBlank()) return
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("roblox_cookie", cookie))
        emitMessage("คัดลอกคุกกี้ลง Clipboard แล้ว")
    }

    fun copyLuaScriptToClipboard() {
        val s = settings.value
        val script = AutoexecInstaller.buildHeartbeatLuaScript(
            s.autoLowGraphics,
            s.autoMuteAudio,
            ultraLowMode = false,
            disable3dRender = s.optDisable3dRender,
            fpsCapEnabled = s.optFpsCapEnabled,
            fpsCapValue = s.optFpsCapValue,
            potatoMode = s.optPotatoMode,
            periodicGc = s.optPeriodicGc,
            stripTexturesAndClothing = s.optStripTexturesAndClothing,
            stripWorldLighting = s.optStripWorldLighting
        )
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("rejoin_heartbeat_txt", script))
        emitMessage("คัดลอกโค้ด ${AutoexecInstaller.SCRIPT_FILE_NAME} ลง Clipboard แล้ว")
    }

    // --- Master / Worker Sync & 4-Category Cookie Vault ---

    fun updateDeviceMode(mode: DeviceMode) {
        viewModelScope.launch {
            repository.ensureDeviceId()
            repository.updateSettings { it.copy(deviceMode = mode) }
            val s = repository.settingsFlow.first()
            if (mode == DeviceMode.MASTER) {
                // Stop local Root watchdog, HTTP 8080 server, and floating overlay completely on Master Phone
                if (isWatchdogRunning.value || isServerRunning.value || isOverlayShowing.value) {
                    WatchdogForegroundService.stopWatchdog(appContext)
                }
                emitMessage("สลับเป็นโหมดเครื่องหลัก (Master) แล้ว")
                if (s.isSyncConfigured) {
                    syncVaultAndWorkersInternal(s, showFeedback = false)
                }
            } else {
                emitMessage("สลับเป็นโหมดเครื่องฟาร์ม (Cloud Worker) แล้ว")
                refreshRootStatus()
                scanRobloxClones(autoTriggered = true)
            }
        }
    }

    fun setFollowMaster(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(followMaster = enabled) }
            emitMessage(
                if (enabled) "เปิดตามเครื่องหลัก (Master) แล้ว — กดปุ่มดึงตั้งค่าเพื่อซิงก์ล่าสุด"
                else "ปิดการล็อกตามเครื่องหลัก — สามารถปรับตั้งค่าเองในเครื่องนี้ได้"
            )
            if (enabled) {
                pullRemoteConfigFromCloud(showFeedback = false)
            }
        }
    }

    fun pullRemoteConfigFromCloud(showFeedback: Boolean = true) {
        viewModelScope.launch {
            val s = repository.settingsFlow.first()
            if (!s.isSyncConfigured) {
                if (showFeedback) emitMessage("กรุณาใส่รหัสห้องซิงก์ส่วนตัวก่อนดึงตั้งค่า")
                return@launch
            }
            if (showFeedback) _isBusy.value = true
            try {
                FirebaseVaultClient.fetchRemoteConfig(s.firebaseDbUrl, s.syncPasscode)
                    .onSuccess { remoteCfg ->
                        if (remoteCfg == null) {
                            if (showFeedback) emitMessage("ยังไม่พบการตั้งค่าที่บันทึกจากเครื่องหลัก (Master)")
                            return@onSuccess
                        }
                        val scriptChanged = remoteCfg.customUserScript != s.customUserScript
                        val optChanged = remoteCfg.autoLowGraphics != s.autoLowGraphics ||
                            remoteCfg.autoMuteAudio != s.autoMuteAudio ||
                            remoteCfg.ultraLowMode != s.ultraLowMode ||
                            remoteCfg.optDisable3dRender != s.optDisable3dRender ||
                            remoteCfg.optFpsCapEnabled != s.optFpsCapEnabled ||
                            remoteCfg.optFpsCapValue != s.optFpsCapValue ||
                            remoteCfg.optPotatoMode != s.optPotatoMode ||
                            remoteCfg.optPeriodicGc != s.optPeriodicGc ||
                            remoteCfg.optStripTexturesAndClothing != s.optStripTexturesAndClothing ||
                            remoteCfg.optStripWorldLighting != s.optStripWorldLighting
                        val incomingPlaceId = remoteCfg.defaultPlaceId.filter { it.isDigit() }.take(32)
                        val incomingVipLink = remoteCfg.defaultVipLink.trim().take(512)
                        repository.updateSettings { current ->
                            current.copy(
                                checkIntervalSec = remoteCfg.checkIntervalSec.coerceIn(3, 120),
                                disconnectTimeoutSec = remoteCfg.disconnectTimeoutSec.coerceIn(10, 300),
                                launchDelaySec = remoteCfg.launchDelaySec.coerceIn(1, 60),
                                autoTileWindows = remoteCfg.autoTileWindows,
                                autoLowGraphics = remoteCfg.autoLowGraphics,
                                autoMuteAudio = remoteCfg.autoMuteAudio,
                                ultraLowMode = remoteCfg.ultraLowMode,
                                optDisable3dRender = remoteCfg.optDisable3dRender,
                                optFpsCapEnabled = remoteCfg.optFpsCapEnabled,
                                optFpsCapValue = remoteCfg.optFpsCapValue.coerceIn(1, 240),
                                optPotatoMode = remoteCfg.optPotatoMode,
                                optPeriodicGc = remoteCfg.optPeriodicGc,
                                optClearCache = remoteCfg.optClearCache,
                                optDisableAnimations = remoteCfg.optDisableAnimations,
                                optScaleDisplay = remoteCfg.optScaleDisplay,
                                optDisplayDpi = remoteCfg.optDisplayDpi.coerceIn(240, 1000),
                                optLightWatchdog = remoteCfg.optLightWatchdog,
                                optStripTexturesAndClothing = remoteCfg.optStripTexturesAndClothing,
                                optStripWorldLighting = remoteCfg.optStripWorldLighting,
                                optDisableOverlayPulse = remoteCfg.optDisableOverlayPulse,
                                optSlowOverlayStats = remoteCfg.optSlowOverlayStats,
                                optSlowHeartbeat = remoteCfg.optSlowHeartbeat,
                                optLockRefreshRate = remoteCfg.optLockRefreshRate,
                                optHideCoreGuiAndReassert3d = remoteCfg.optHideCoreGuiAndReassert3d,
                                customUserScript = remoteCfg.customUserScript,
                                defaultPlaceId = incomingPlaceId.ifBlank { current.defaultPlaceId },
                                defaultVipLink = incomingVipLink.ifBlank { current.defaultVipLink },
                                lastAppliedRemoteConfigMs = remoteCfg.updatedAtMs
                            )
                        }
                        if (incomingPlaceId.isNotBlank() || incomingVipLink.isNotBlank()) {
                            repository.updateAccounts { list ->
                                list.map { acc ->
                                    acc.copy(
                                        placeId = incomingPlaceId.ifBlank { acc.placeId },
                                        vipLink = incomingVipLink.ifBlank { acc.vipLink }
                                    )
                                }
                            }
                        }
                        if (scriptChanged || optChanged) {
                            AutoexecInstaller.installToAllTargets(
                                context = appContext,
                                customPaths = s.customAutoexecPaths,
                                safTreeUris = s.safTreeUris,
                                autoLowGraphics = remoteCfg.autoLowGraphics,
                                autoMuteAudio = remoteCfg.autoMuteAudio,
                                customUserScript = remoteCfg.customUserScript,
                                ultraLowMode = false,
                                disable3dRender = remoteCfg.optDisable3dRender,
                                fpsCapEnabled = remoteCfg.optFpsCapEnabled,
                                fpsCapValue = remoteCfg.optFpsCapValue,
                                potatoMode = remoteCfg.optPotatoMode,
                                periodicGc = remoteCfg.optPeriodicGc,
                                stripTexturesAndClothing = remoteCfg.optStripTexturesAndClothing,
                                stripWorldLighting = remoteCfg.optStripWorldLighting,
                                slowHeartbeat = remoteCfg.optSlowHeartbeat,
                                hideCoreGuiAndReassert3d = remoteCfg.optHideCoreGuiAndReassert3d
                            )
                        }
                        val mapNote = if (incomingPlaceId.isNotBlank()) " (เลขแมพ $incomingPlaceId)" else ""
                        WatchdogRuntimeHub.addLog("CONFIG", "บันทึกการตั้งค่าตาม Master$mapNote เรียบร้อยแล้ว")
                        if (showFeedback) emitMessage("ดึงและบันทึกการตั้งค่าตาม Master$mapNote แล้ว")
                    }
                    .onFailure { err ->
                        if (showFeedback) emitMessage("ดึงการตั้งค่าจาก Master ไม่สำเร็จ: ${err.message}")
                    }
            } finally {
                if (showFeedback) _isBusy.value = false
            }
        }
    }

    fun setAutoSendOnRequest(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(autoSendOnRequest = enabled) }
            emitMessage(
                if (enabled) "เปิดส่งคุกกี้อัตโนมัติเมื่อเครื่องรองขอมาแล้ว"
                else "ปิดส่งอัตโนมัติ — กดส่งเองเมื่อพร้อม"
            )
        }
    }

    fun saveSyncConfig(passcode: String, firebaseDbUrl: String, deviceName: String) {
        viewModelScope.launch {
            val id = repository.ensureDeviceId()
            val resolvedUrl = firebaseDbUrl.trim().trimEnd('/').ifBlank {
                WatchdogSettings.DEFAULT_FIREBASE_DB_URL
            }
            repository.updateSettings {
                it.copy(
                    syncPasscode = passcode.trim(),
                    firebaseDbUrl = resolvedUrl,
                    deviceName = deviceName.trim().ifEmpty { "Cloud-01" },
                    deviceId = id
                )
            }
            emitMessage("บันทึกการตั้งค่าห้องซิงก์ถาวรแล้ว")
        }
    }

    fun testFirebaseConnection(firebaseDbUrl: String, passcode: String) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val resolvedUrl = firebaseDbUrl.trim().trimEnd('/').ifBlank {
                    WatchdogSettings.DEFAULT_FIREBASE_DB_URL
                }
                val res = FirebaseVaultClient.testConnection(resolvedUrl, passcode)
                res.onSuccess { msg ->
                    emitMessage(msg)
                    WatchdogRuntimeHub.setSyncStatusText("เชื่อมต่อ Firebase พร้อมใช้งาน")
                }.onFailure { err ->
                    emitMessage("เชื่อมต่อไม่สำเร็จ: ${err.message}")
                    WatchdogRuntimeHub.setSyncStatusText("เชื่อมต่อไม่สำเร็จ")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun syncMasterNow() {
        viewModelScope.launch {
            val s = repository.settingsFlow.first()
            if (!s.isSyncConfigured) {
                emitMessage("กรุณาใส่รหัสห้องซิงก์ส่วนตัวก่อน")
                return@launch
            }
            _isBusy.value = true
            try {
                syncVaultAndWorkersInternal(s, showFeedback = true)
            } finally {
                _isBusy.value = false
            }
        }
    }

    private suspend fun syncVaultAndWorkersInternal(
        s: WatchdogSettings,
        showFeedback: Boolean,
        includeVault: Boolean = true
    ) {
        val workersRes = FirebaseVaultClient.fetchWorkers(s.firebaseDbUrl, s.syncPasscode)
        workersRes.onSuccess { WatchdogRuntimeHub.setWorkerSnapshots(applyPendingLogoutToWorkers(it)) }

        val workers = workersRes.getOrNull()?.let { applyPendingLogoutToWorkers(it) }.orEmpty()
        val hasCookieRequest = workers.any { it.requestedSlots > 0 }
        val shouldFetchVault = includeVault || (s.deviceMode == DeviceMode.MASTER && s.autoSendOnRequest && hasCookieRequest)

        val accountsRes = if (shouldFetchVault) {
            FirebaseVaultClient.fetchAllAccounts(s.firebaseDbUrl, s.syncPasscode).also { res ->
                res.onSuccess { remoteList ->
                    val filtered = applyPendingLogoutToVault(remoteList)
                    repository.replaceVaultEntries(filtered)
                    WatchdogRuntimeHub.setVaultEntries(filtered)
                }
            }
        } else null

        if (workersRes.isSuccess && (accountsRes == null || accountsRes.isSuccess)) {
            val nowMs = System.currentTimeMillis()
            val onlineCount = workers.count { (nowMs - it.updatedAtMs) < 5 * 60_000L }
            val offlineCount = (workers.size - onlineCount).coerceAtLeast(0)
            val countLabel = if (offlineCount > 0) {
                "ออนไลน์ $onlineCount เครื่อง (เก่า/ออฟไลน์ $offlineCount)"
            } else {
                "ออนไลน์ $onlineCount เครื่องคลาวด์"
            }
            WatchdogRuntimeHub.setSyncStatusText("ซิงก์ล่าสุดแล้ว • $countLabel")
            if (showFeedback) emitMessage("ซิงก์ข้อมูลสำเร็จ ($countLabel)")
            if (s.deviceMode == DeviceMode.MASTER && s.autoSendOnRequest && hasCookieRequest) {
                autoFulfillRequestedWorkers(s, workers)
            }
        } else if (showFeedback) {
            val err = workersRes.exceptionOrNull()?.message
                ?: accountsRes?.exceptionOrNull()?.message
                ?: "unknown"
            emitMessage("ซิงก์ไม่สำเร็จ: $err")
        }
    }

    fun removeWorkerSnapshot(deviceId: String, deviceName: String) {
        viewModelScope.launch {
            val s = repository.settingsFlow.first()
            if (!s.isSyncConfigured) {
                emitMessage("กรุณาตั้งค่าห้องซิงก์ Firebase ก่อนลบเครื่องคลาวด์")
                return@launch
            }
            _isBusy.value = true
            try {
                FirebaseVaultClient.deleteWorkerSnapshot(s.firebaseDbUrl, s.syncPasscode, deviceId)
                    .onSuccess {
                        val updated = workerSnapshots.value.filterNot { it.deviceId == deviceId }
                        WatchdogRuntimeHub.setWorkerSnapshots(updated)
                        emitMessage("ลบรายการเก่า $deviceName ออกแล้ว")
                    }
                    .onFailure { err ->
                        emitMessage("ลบไม่สำเร็จ: ${err.message}")
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    private suspend fun autoFulfillRequestedWorkers(
        s: WatchdogSettings,
        workers: List<WorkerStatusSnapshot>
    ) {
        val now = System.currentTimeMillis()
        val eligible = workers.filter { w ->
            val isOnline = (now - w.updatedAtMs) < 5 * 60_000L
            val lastSent = lastAutoFulfillByDevice[w.deviceId] ?: 0L
            isOnline && w.requestedSlots > 0 && (now - lastSent) >= autoFulfillCooldownMs
        }
        if (eligible.isEmpty()) return

        val currentEntries = repository.vaultEntriesFlow.first()
        val readyPool = currentEntries.filter { it.category == VaultCategory.READY }.toMutableList()
        if (readyPool.isEmpty()) return

        val defaultPlace = s.defaultPlaceId.ifBlank {
            accounts.value.firstOrNull { it.placeId.isNotBlank() }?.placeId.orEmpty()
        }
        val assignedUpdates = mutableMapOf<String, Pair<String, String>>() // entryId -> (deviceName, placeId)

        for (worker in eligible) {
            if (readyPool.isEmpty()) break
            val takeCount = minOf(worker.requestedSlots, readyPool.size)
            val batch = readyPool.take(takeCount).toList()
            batch.forEach { readyPool.remove(it) }

            var sent = 0
            for (entry in batch) {
                val effectivePlace = entry.placeId.ifBlank { defaultPlace }
                val payload = entry.copy(
                    placeId = effectivePlace,
                    updatedAtMs = System.currentTimeMillis()
                )
                if (FirebaseVaultClient.pushDeliveryEntry(s.firebaseDbUrl, s.syncPasscode, worker.deviceId, payload).isSuccess) {
                    assignedUpdates[entry.id] = worker.deviceName to effectivePlace
                    sent++
                }
            }
            if (sent > 0) {
                lastAutoFulfillByDevice[worker.deviceId] = now
                WatchdogRuntimeHub.addLog("AUTO-SEND", "ส่งคุกกี้อัตโนมัติ $sent/${worker.requestedSlots} ใบ -> ${worker.deviceName}")
                emitMessage("ส่งคุกกี้อัตโนมัติ $sent ใบ -> ${worker.deviceName} แล้ว")
            }
        }

        if (assignedUpdates.isNotEmpty()) {
            val stamp = System.currentTimeMillis()
            val updatedEntries = currentEntries.map { item ->
                val assign = assignedUpdates[item.id]
                if (assign != null) {
                    item.copy(
                        category = VaultCategory.FARMING,
                        assignedDevice = assign.first,
                        placeId = assign.second.ifBlank { item.placeId },
                        updatedAtMs = stamp
                    )
                } else item
            }
            repository.replaceVaultEntries(updatedEntries)
            WatchdogRuntimeHub.setVaultEntries(updatedEntries)
            updatedEntries.filter { it.id in assignedUpdates.keys }.forEach { moved ->
                FirebaseVaultClient.upsertAccount(s.firebaseDbUrl, s.syncPasscode, moved)
            }
        }
    }

    fun addVaultBulk(rawText: String, targetCategory: VaultCategory) {
        val parsed = CookieParser.parseVaultEntries(rawText, targetCategory)
        if (parsed.isEmpty()) {
            emitMessage("ไม่พบคุกกี้ที่ถูกต้องในข้อความที่วาง (รองรับ id:pass:cookie หรือ cookie ล้วน)")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val existingCookies = repository.vaultEntriesFlow.first().map { it.cookie }.toSet()
                val newEntries = parsed.filterNot { it.cookie in existingCookies }
                if (newEntries.isEmpty()) {
                    emitMessage("รายการคุกกี้ทั้งหมดมีอยู่ในคลังแล้ว")
                    return@launch
                }
                repository.updateVaultEntries { current -> newEntries + current }
                val updated = repository.vaultEntriesFlow.first()
                WatchdogRuntimeHub.setVaultEntries(updated)

                val s = repository.settingsFlow.first()
                if (s.isSyncConfigured) {
                    FirebaseVaultClient.upsertAccountsBatch(s.firebaseDbUrl, s.syncPasscode, newEntries)
                }
                emitMessage("เพิ่ม ${newEntries.size} ไอดีเข้าหมวด '${targetCategory.label}' เรียบร้อยแล้ว")
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun moveVaultCategory(entry: VaultAccountEntry, targetCategory: VaultCategory) {
        viewModelScope.launch {
            val updatedEntry = entry.copy(
                category = targetCategory,
                assignedDevice = if (targetCategory == VaultCategory.READY || targetCategory == VaultCategory.INVALID) "" else entry.assignedDevice,
                assignedPackage = if (targetCategory == VaultCategory.READY || targetCategory == VaultCategory.INVALID) "" else entry.assignedPackage,
                updatedAtMs = System.currentTimeMillis()
            )
            repository.updateVaultEntries { list ->
                list.map { if (it.id == entry.id) updatedEntry else it }
            }
            val s = repository.settingsFlow.first()
            if (s.isSyncConfigured) {
                FirebaseVaultClient.upsertAccount(s.firebaseDbUrl, s.syncPasscode, updatedEntry)
            }
            emitMessage("ย้าย ${entry.displayName()} ไปหมวด '${targetCategory.label}' แล้ว")
        }
    }

    fun deleteVaultEntry(entry: VaultAccountEntry) {
        viewModelScope.launch {
            repository.updateVaultEntries { list -> list.filterNot { it.id == entry.id } }
            val s = repository.settingsFlow.first()
            if (s.isSyncConfigured) {
                FirebaseVaultClient.deleteAccount(s.firebaseDbUrl, s.syncPasscode, entry.id)
            }
            emitMessage("ลบ ${entry.displayName()} ออกจากคลังแล้ว")
        }
    }

    fun copyVaultCategoryAll(category: VaultCategory) {
        val list = vaultEntries.value.filter { it.category == category }
        if (list.isEmpty()) {
            emitMessage("ไม่มีรายการให้คัดลอกในหมวด '${category.label}'")
            return
        }
        val text = list.joinToString("\n") { it.toRawLine() }
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("vault_${category.key}", text))
        emitMessage("คัดลอกทั้งหมด ${list.size} ไอดีจากหมวด '${category.label}' แล้ว")
    }

    fun copyVaultIdPass(entry: VaultAccountEntry) {
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("vault_idpass", entry.toIdPassLine()))
        emitMessage("คัดลอก id:pass ของ ${entry.displayName()} แล้ว")
    }

    fun deployEntryToFreeSlot(entry: VaultAccountEntry, preferredDeviceId: String? = null) {
        viewModelScope.launch {
            val s = repository.settingsFlow.first()
            if (!s.isSyncConfigured) {
                emitMessage("กรุณาใส่รหัสห้องซิงก์ส่วนตัวในหน้าตั้งค่าก่อนส่งเข้าคลาวด์")
                return@launch
            }
            val nowMs = System.currentTimeMillis()
            val workers = workerSnapshots.value
            val onlineWorkers = workers.filter { (nowMs - it.updatedAtMs) < 5 * 60_000L }
            val chosenWorker = when {
                !preferredDeviceId.isNullOrBlank() -> workers.firstOrNull { it.deviceId == preferredDeviceId }
                else -> onlineWorkers.filter { it.freeSlots > 0 }.maxByOrNull { it.freeSlots }
                    ?: onlineWorkers.maxByOrNull { it.updatedAtMs }
            }
            val targetId = chosenWorker?.deviceId ?: "ANY"
            val targetLabel = chosenWorker?.deviceName ?: "คลาวด์ที่มีจอว่าง"
            val defaultPlace = s.defaultPlaceId.ifBlank {
                accounts.value.firstOrNull { it.placeId.isNotBlank() }?.placeId.orEmpty()
            }
            val cmd = RemoteCommand(
                id = "cmd_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                action = RemoteCommand.ACTION_DEPLOY_ENTRY,
                targetDeviceId = targetId,
                entryId = entry.id,
                placeId = entry.placeId.ifBlank { defaultPlace },
                vipLink = s.defaultVipLink,
                createdAtMs = System.currentTimeMillis()
            )
            _isBusy.value = true
            try {
                if (targetId != "ANY") {
                    FirebaseVaultClient.pushDeliveryEntry(s.firebaseDbUrl, s.syncPasscode, targetId, entry)
                } else {
                    FirebaseVaultClient.upsertAccount(s.firebaseDbUrl, s.syncPasscode, entry)
                }
                val res = FirebaseVaultClient.enqueueCommand(s.firebaseDbUrl, s.syncPasscode, cmd)
                res.onSuccess {
                    emitMessage("ส่งคำสั่ง Deploy ${entry.displayName()} -> $targetLabel แล้ว")
                }.onFailure { err ->
                    emitMessage("ส่งคำสั่ง Deploy ไม่สำเร็จ: ${err.message}")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun remoteLogoutSlot(targetDeviceId: String, targetPackage: String, entryId: String) {
        viewModelScope.launch {
            val s = repository.settingsFlow.first()
            if (!s.isSyncConfigured) {
                emitMessage("ยังไม่ได้ตั้งค่าการซิงก์ Firebase")
                return@launch
            }
            val tapAtMs = System.currentTimeMillis()
            val cmd = RemoteCommand(
                id = "cmd_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                action = RemoteCommand.ACTION_REMOTE_LOGOUT,
                targetDeviceId = targetDeviceId.ifBlank { "ANY" },
                targetPackage = targetPackage,
                entryId = entryId,
                createdAtMs = tapAtMs
            )
            // Keep UI unlocked so the operator can rapidly tap logout down the list
            FirebaseVaultClient.enqueueCommand(s.firebaseDbUrl, s.syncPasscode, cmd)
                .onSuccess {
                    val expiry = System.currentTimeMillis() + pendingLogoutTtlMs
                    if (targetPackage.isNotBlank()) {
                        if (targetDeviceId.isNotBlank() && targetDeviceId != "ANY") {
                            pendingLogoutSlotExpiry["$targetDeviceId|$targetPackage"] = expiry
                        } else {
                            workerSnapshots.value.forEach { w ->
                                if (w.slotStatuses.any { it.packageName == targetPackage }) {
                                    pendingLogoutSlotExpiry["${w.deviceId}|$targetPackage"] = expiry
                                }
                            }
                        }
                    }
                    if (entryId.isNotBlank()) {
                        pendingLogoutEntryExpiry[entryId] = expiry
                    }
                    val remaining = (1_000L - (System.currentTimeMillis() - tapAtMs)).coerceAtLeast(0L)
                    if (remaining > 0L) delay(remaining)
                    removeLoggedOutFromLocalUi()
                    emitMessage("สั่งออกแล้ว — รอเครื่องรองล้างคุกกี้ตามรอบ 30 วิ")
                }
                .onFailure { err ->
                    emitMessage("ส่งคำสั่งล็อกเอาต์ไม่สำเร็จ: ${err.message}")
                }
        }
    }

    fun remoteLogoutVaultEntry(entry: VaultAccountEntry) {
        val matchedWorker = workerSnapshots.value.firstOrNull { w ->
            w.deviceName.equals(entry.assignedDevice, ignoreCase = true) ||
                w.deviceId == entry.assignedDevice ||
                w.slotStatuses.any { it.entryId == entry.id }
        }
        remoteLogoutSlot(
            targetDeviceId = matchedWorker?.deviceId ?: entry.assignedDevice.ifBlank { "ANY" },
            targetPackage = entry.assignedPackage,
            entryId = entry.id
        )
    }

    fun remoteLogoutAll(targetDeviceId: String = "ANY", targetLabel: String = "ทุกเครื่องคลาวด์") {
        viewModelScope.launch {
            val s = repository.settingsFlow.first()
            if (!s.isSyncConfigured) {
                emitMessage("ยังไม่ได้ตั้งค่าการซิงก์ Firebase")
                return@launch
            }
            val tapAtMs = System.currentTimeMillis()
            val cmd = RemoteCommand(
                id = "cmd_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                action = RemoteCommand.ACTION_REMOTE_LOGOUT_ALL,
                targetDeviceId = targetDeviceId.ifBlank { "ANY" },
                createdAtMs = tapAtMs
            )
            _isBusy.value = true
            try {
                FirebaseVaultClient.enqueueCommand(s.firebaseDbUrl, s.syncPasscode, cmd)
                    .onSuccess {
                        val expiry = System.currentTimeMillis() + pendingLogoutTtlMs
                        workerSnapshots.value
                            .filter { targetDeviceId.isBlank() || targetDeviceId == "ANY" || it.deviceId == targetDeviceId }
                            .forEach { w ->
                                w.slotStatuses.forEach { slot ->
                                    pendingLogoutSlotExpiry["${w.deviceId}|${slot.packageName}"] = expiry
                                    if (slot.entryId.isNotBlank()) {
                                        pendingLogoutEntryExpiry[slot.entryId] = expiry
                                    }
                                }
                            }
                        val remaining = (1_000L - (System.currentTimeMillis() - tapAtMs)).coerceAtLeast(0L)
                        if (remaining > 0L) delay(remaining)
                        removeLoggedOutFromLocalUi()
                        emitMessage("ส่งคำสั่งออกจากระบบทั้งหมด -> $targetLabel แล้ว")
                    }
                    .onFailure { err ->
                        emitMessage("ส่งคำสั่งออกจากระบบทั้งหมดไม่สำเร็จ: ${err.message}")
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    private fun prunePendingLogouts(nowMs: Long) {
        pendingLogoutSlotExpiry.entries.removeAll { it.value <= nowMs }
        pendingLogoutEntryExpiry.entries.removeAll { it.value <= nowMs }
    }

    private fun isSlotStatusActive(status: String): Boolean =
        status == CloneStatus.IN_GAME.name ||
            status == CloneStatus.WAITING.name

    private fun applyPendingLogoutToWorkers(workers: List<WorkerStatusSnapshot>): List<WorkerStatusSnapshot> {
        val nowMs = System.currentTimeMillis()
        prunePendingLogouts(nowMs)
        if (pendingLogoutSlotExpiry.isEmpty() && pendingLogoutEntryExpiry.isEmpty()) return workers
        return workers.map { w ->
            var changed = false
            val nextSlots = w.slotStatuses.map { slot ->
                val slotKey = "${w.deviceId}|${slot.packageName}"
                val pendingSlot = slotKey in pendingLogoutSlotExpiry
                val pendingEntry = slot.entryId.isNotBlank() && slot.entryId in pendingLogoutEntryExpiry
                if (!pendingSlot && !pendingEntry) return@map slot
                if (!isSlotStatusActive(slot.status)) {
                    // Remote confirmed logged out — drop TTL entry early
                    pendingLogoutSlotExpiry.remove(slotKey)
                    if (slot.entryId.isNotBlank()) pendingLogoutEntryExpiry.remove(slot.entryId)
                    return@map slot
                }
                changed = true
                slot.copy(
                    status = CloneStatus.DISCONNECTED.name,
                    username = "",
                    entryId = ""
                )
            }
            if (!changed) w
            else {
                val activeCount = nextSlots.count { isSlotStatusActive(it.status) }
                val freeCount = (w.totalSlots - activeCount).coerceAtLeast(0)
                w.copy(
                    activeSlots = activeCount,
                    freeSlots = freeCount,
                    slotStatuses = nextSlots
                )
            }
        }
    }

    private fun applyPendingLogoutToVault(entries: List<VaultAccountEntry>): List<VaultAccountEntry> {
        val nowMs = System.currentTimeMillis()
        prunePendingLogouts(nowMs)
        if (pendingLogoutEntryExpiry.isEmpty()) return entries
        return entries.map { item ->
            if (item.id !in pendingLogoutEntryExpiry) return@map item
            if (item.category != VaultCategory.FARMING) {
                pendingLogoutEntryExpiry.remove(item.id)
                return@map item
            }
            item.copy(
                category = VaultCategory.READY,
                assignedDevice = "",
                assignedPackage = "",
                updatedAtMs = nowMs
            )
        }
    }

    private suspend fun removeLoggedOutFromLocalUi() {
        val nextWorkers = applyPendingLogoutToWorkers(workerSnapshots.value)
        WatchdogRuntimeHub.setWorkerSnapshots(nextWorkers)
        if (pendingLogoutEntryExpiry.isNotEmpty()) {
            val currentVault = repository.vaultEntriesFlow.first()
            val nextVault = applyPendingLogoutToVault(currentVault)
            repository.replaceVaultEntries(nextVault)
            WatchdogRuntimeHub.setVaultEntries(nextVault)
        }
    }

    fun clearVaultCategory(category: VaultCategory) {
        viewModelScope.launch {
            val toDelete = vaultEntries.value.filter { it.category == category }
            if (toDelete.isEmpty()) return@launch
            _isBusy.value = true
            try {
                repository.updateVaultEntries { list -> list.filterNot { it.category == category } }
                val s = repository.settingsFlow.first()
                if (s.isSyncConfigured) {
                    toDelete.forEach { entry ->
                        FirebaseVaultClient.deleteAccount(s.firebaseDbUrl, s.syncPasscode, entry.id)
                    }
                }
                emitMessage("ล้างรายการทั้งหมด ${toDelete.size} ไอดีในหมวด '${category.label}' แล้ว")
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deployAllFreeSlots() {
        viewModelScope.launch {
            val s = repository.settingsFlow.first()
            if (!s.isSyncConfigured) {
                emitMessage("กรุณาใส่รหัสห้องซิงก์ส่วนตัวในหน้าตั้งค่ารีโมตก่อน")
                return@launch
            }
            val ready = vaultEntries.value.filter { it.category == VaultCategory.READY }
            if (ready.isEmpty()) {
                emitMessage("ไม่มีคุกกี้ในหมวด 'พร้อมใช้งาน' สำหรับส่งเข้าจอว่าง")
                return@launch
            }
            val nowMs = System.currentTimeMillis()
            val freeWorkers = workerSnapshots.value.filter {
                (nowMs - it.updatedAtMs) < 5 * 60_000L && it.freeSlots > 0
            }
            if (freeWorkers.isEmpty()) {
                emitMessage("ยังไม่พบจอว่างบนคลาวด์ที่ออนไลน์อยู่")
                return@launch
            }

            // Build ordered queue of target deviceIds matching every available free slot
            val slotQueue = buildList {
                freeWorkers.forEach { worker ->
                    repeat(worker.freeSlots) { add(worker.deviceId) }
                }
            }
            val count = minOf(ready.size, slotQueue.size)
            val defaultPlace = s.defaultPlaceId.ifBlank {
                accounts.value.firstOrNull { it.placeId.isNotBlank() }?.placeId.orEmpty()
            }

            _isBusy.value = true
            try {
                var sent = 0
                for (i in 0 until count) {
                    val entry = ready[i]
                    val targetDeviceId = slotQueue[i]
                    val cmd = RemoteCommand(
                        id = "cmd_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        action = RemoteCommand.ACTION_DEPLOY_ENTRY,
                        targetDeviceId = targetDeviceId,
                        entryId = entry.id,
                        placeId = entry.placeId.ifBlank { defaultPlace },
                        vipLink = s.defaultVipLink,
                        createdAtMs = System.currentTimeMillis() + i
                    )
                    FirebaseVaultClient.pushDeliveryEntry(s.firebaseDbUrl, s.syncPasscode, targetDeviceId, entry)
                    if (FirebaseVaultClient.enqueueCommand(s.firebaseDbUrl, s.syncPasscode, cmd).isSuccess) {
                        sent++
                    }
                }
                emitMessage("ส่งคุกกี้ผ่านคิวชั่วคราวเข้าทุกจอว่างสำเร็จ $sent/$count จอแล้ว")
            } finally {
                _isBusy.value = false
            }
        }
    }

    /**
     * Fulfills a Worker's on-demand cookie request (e.g., Worker requested 5 cookies -> sends ONLY 5)
     * through the transient delivery queue so Firebase storage stays minimal.
     */
    fun fulfillWorkerRequest(worker: WorkerStatusSnapshot) {
        viewModelScope.launch {
            val s = repository.settingsFlow.first()
            if (!s.isSyncConfigured) {
                emitMessage("กรุณาใส่รหัสห้องซิงก์ส่วนตัวก่อนส่งคุกกี้")
                return@launch
            }
            val need = worker.requestedSlots.coerceAtLeast(worker.freeSlots)
            if (need <= 0) {
                emitMessage("${worker.deviceName} ไม่มีจอว่างที่ต้องการคุกกี้เพิ่มเติม")
                return@launch
            }
            val ready = vaultEntries.value.filter { it.category == VaultCategory.READY }
            if (ready.isEmpty()) {
                emitMessage("ไม่มีคุกกี้ในหมวด 'พร้อมใช้งาน'")
                return@launch
            }
            val batch = ready.take(need)
            val defaultPlace = s.defaultPlaceId.ifBlank {
                accounts.value.firstOrNull { it.placeId.isNotBlank() }?.placeId.orEmpty()
            }
            _isBusy.value = true
            try {
                var sent = 0
                batch.forEach { entry ->
                    val payload = entry.copy(
                        placeId = entry.placeId.ifBlank { defaultPlace },
                        updatedAtMs = System.currentTimeMillis()
                    )
                    if (FirebaseVaultClient.pushDeliveryEntry(s.firebaseDbUrl, s.syncPasscode, worker.deviceId, payload).isSuccess) {
                        sent++
                    }
                }
                emitMessage("ส่งคุกกี้ตามคำขอ ${worker.deviceName} จำนวน $sent/$need ใบแล้ว (ลบอัตโนมัติหลังเครื่องรองรับ)")
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun remoteStartAll(targetDeviceId: String = "ANY", targetLabel: String = "ทุกเครื่องคลาวด์") {
        viewModelScope.launch {
            val s = repository.settingsFlow.first()
            if (!s.isSyncConfigured) {
                emitMessage("กรุณาใส่รหัสห้องซิงก์ส่วนตัวก่อนสั่งงาน")
                return@launch
            }
            val cmd = RemoteCommand(
                id = "cmd_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                action = RemoteCommand.ACTION_START_ALL,
                targetDeviceId = targetDeviceId,
                createdAtMs = System.currentTimeMillis()
            )
            _isBusy.value = true
            try {
                FirebaseVaultClient.enqueueCommand(s.firebaseDbUrl, s.syncPasscode, cmd)
                    .onSuccess { emitMessage("ส่งคำสั่ง Start ทุกจอ -> $targetLabel แล้ว") }
                    .onFailure { err -> emitMessage("ส่งคำสั่ง Start ไม่สำเร็จ: ${err.message}") }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun remoteStopAll(targetDeviceId: String = "ANY", targetLabel: String = "ทุกเครื่องคลาวด์") {
        viewModelScope.launch {
            val s = repository.settingsFlow.first()
            if (!s.isSyncConfigured) {
                emitMessage("กรุณาใส่รหัสห้องซิงก์ส่วนตัวก่อนสั่งงาน")
                return@launch
            }
            val cmd = RemoteCommand(
                id = "cmd_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                action = RemoteCommand.ACTION_STOP_ALL,
                targetDeviceId = targetDeviceId,
                createdAtMs = System.currentTimeMillis()
            )
            _isBusy.value = true
            try {
                FirebaseVaultClient.enqueueCommand(s.firebaseDbUrl, s.syncPasscode, cmd)
                    .onSuccess { emitMessage("ส่งคำสั่งปิดทุกจอ (Stop) -> $targetLabel แล้ว") }
                    .onFailure { err -> emitMessage("ส่งคำสั่งปิดไม่สำเร็จ: ${err.message}") }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun pushRemoteConfigToCloud(config: RemoteCloudConfig) {
        viewModelScope.launch {
            val s = repository.settingsFlow.first()
            if (!s.isSyncConfigured) {
                emitMessage("กรุณาใส่รหัสห้องซิงก์ส่วนตัวก่อนส่งการตั้งค่า")
                return@launch
            }
            val cleanPlace = config.defaultPlaceId.filter { it.isDigit() }.take(32)
            val cleanVip = config.defaultVipLink.trim().take(512)
            val stamped = config.copy(
                checkIntervalSec = config.checkIntervalSec.coerceIn(3, 120),
                disconnectTimeoutSec = config.disconnectTimeoutSec.coerceIn(10, 300),
                launchDelaySec = config.launchDelaySec.coerceIn(1, 60),
                defaultPlaceId = cleanPlace,
                defaultVipLink = cleanVip,
                updatedAtMs = System.currentTimeMillis()
            )
            // Persist locally on Master too so reopening Master shows the last pushed values
            repository.updateSettings { current ->
                current.copy(
                    checkIntervalSec = stamped.checkIntervalSec,
                    disconnectTimeoutSec = stamped.disconnectTimeoutSec,
                    launchDelaySec = stamped.launchDelaySec,
                    autoTileWindows = stamped.autoTileWindows,
                    autoLowGraphics = stamped.autoLowGraphics,
                    autoMuteAudio = stamped.autoMuteAudio,
                    ultraLowMode = stamped.ultraLowMode,
                    optDisable3dRender = stamped.optDisable3dRender,
                    optFpsCapEnabled = stamped.optFpsCapEnabled,
                    optFpsCapValue = stamped.optFpsCapValue.coerceIn(1, 240),
                    optPotatoMode = stamped.optPotatoMode,
                    optPeriodicGc = stamped.optPeriodicGc,
                    optClearCache = stamped.optClearCache,
                    optDisableAnimations = stamped.optDisableAnimations,
                    optScaleDisplay = stamped.optScaleDisplay,
                    optDisplayDpi = stamped.optDisplayDpi.coerceIn(240, 1000),
                    optLightWatchdog = stamped.optLightWatchdog,
                    optStripTexturesAndClothing = stamped.optStripTexturesAndClothing,
                    optStripWorldLighting = stamped.optStripWorldLighting,
                    optDisableOverlayPulse = stamped.optDisableOverlayPulse,
                    optSlowOverlayStats = stamped.optSlowOverlayStats,
                    optSlowHeartbeat = stamped.optSlowHeartbeat,
                    optLockRefreshRate = stamped.optLockRefreshRate,
                    optHideCoreGuiAndReassert3d = stamped.optHideCoreGuiAndReassert3d,
                    customUserScript = stamped.customUserScript,
                    defaultPlaceId = stamped.defaultPlaceId.ifBlank { current.defaultPlaceId },
                    defaultVipLink = stamped.defaultVipLink.ifBlank { current.defaultVipLink }
                )
            }
            _isBusy.value = true
            try {
                FirebaseVaultClient.pushRemoteConfig(s.firebaseDbUrl, s.syncPasscode, stamped)
                    .onSuccess {
                        val mapPart = if (stamped.defaultPlaceId.isNotBlank()) {
                            "เลขแมพ ${stamped.defaultPlaceId} "
                        } else ""
                        emitMessage("บันทึก${mapPart}ถาวร และส่งการตั้งค่าไปเครื่องรองทุกเครื่องแล้ว!")
                        WatchdogRuntimeHub.setSyncStatusText("Push Config ล่าสุดแล้ว")
                    }
                    .onFailure { err ->
                        emitMessage("ส่งการตั้งค่าไปคลาวด์ไม่สำเร็จ: ${err.message}")
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    private suspend fun pollWorkerLogoutCommandsWhenIdle(settings: WatchdogSettings) {
        idleLogoutMutex.withLock {
            if (isWatchdogRunning.value || settings.deviceMode != DeviceMode.WORKER || !settings.isSyncConfigured) {
                return@withLock
            }
            val deviceId = repository.ensureDeviceId()
            val deviceName = settings.deviceName.ifBlank { "Cloud-01" }
            val commands = FirebaseVaultClient.fetchCommandsForDevice(
                baseUrl = settings.firebaseDbUrl,
                passcode = settings.syncPasscode,
                deviceId = deviceId,
                deviceName = deviceName
            ).getOrNull() ?: return@withLock

            val idleCommands = commands.filter {
                it.action == RemoteCommand.ACTION_REMOTE_LOGOUT ||
                    it.action == RemoteCommand.ACTION_REMOTE_LOGOUT_ALL ||
                    it.action == RemoteCommand.ACTION_START_ALL
            }
            if (idleCommands.isEmpty()) return@withLock

            val rooted = WatchdogRuntimeHub.isRooted.value ?: RootHelper.isRooted().also {
                WatchdogRuntimeHub.setRooted(it)
            }
            var didLogout = false

            for (cmd in idleCommands) {
                if (isWatchdogRunning.value) return@withLock
                when (cmd.action) {
                    RemoteCommand.ACTION_START_ALL -> {
                        if (didLogout) {
                            pushWorkerSnapshotWhenIdle(settings)
                            didLogout = false
                        }
                        FirebaseVaultClient.deleteCommand(settings.firebaseDbUrl, settings.syncPasscode, cmd.id)
                        WatchdogRuntimeHub.addLog(
                            "REMOTE",
                            "ได้รับคำสั่งเริ่มทำงานจากเครื่องหลักขณะปิดรีจอย -> เปิดรีจอยและทุกจอแล้ว"
                        )
                        WatchdogForegroundService.startAndLaunchAll(appContext)
                        return@withLock
                    }

                    RemoteCommand.ACTION_REMOTE_LOGOUT -> {
                        val currentAccounts = repository.accountsFlow.first()
                        val targetAcc = when {
                            cmd.targetPackage.isNotBlank() -> currentAccounts.firstOrNull { it.packageName == cmd.targetPackage }
                            cmd.entryId.isNotBlank() -> currentAccounts.firstOrNull { it.activeVaultEntryId == cmd.entryId }
                            else -> null
                        }
                        if (targetAcc == null) {
                            // Keep broadcast commands untouched if the slot belongs to another Worker
                            val isExplicitTarget = cmd.targetDeviceId == deviceId ||
                                cmd.targetDeviceId.equals(deviceName, ignoreCase = true)
                            if (isExplicitTarget) {
                                if (cmd.entryId.isNotBlank()) {
                                    releaseVaultEntryToReadyWhenIdle(cmd.entryId, settings)
                                }
                                FirebaseVaultClient.deleteCommand(settings.firebaseDbUrl, settings.syncPasscode, cmd.id)
                            }
                            continue
                        }
                        val pkg = targetAcc.packageName
                        val entryIdToRelease = cmd.entryId.ifBlank { targetAcc.activeVaultEntryId }
                        val cleared = if (rooted) {
                            RootHelper.forceStopAndClearCookie(appContext, pkg)
                        } else {
                            false
                        }
                        CookieValidator.invalidate(pkg)
                        repository.updateActiveVaultBinding(pkg, "", "")
                        WatchdogRuntimeHub.clearRuntimeAfterLogout(pkg)
                        if (entryIdToRelease.isNotBlank()) {
                            releaseVaultEntryToReadyWhenIdle(entryIdToRelease, settings)
                        }
                        FirebaseVaultClient.deleteCommand(settings.firebaseDbUrl, settings.syncPasscode, cmd.id)
                        val note = when {
                            !rooted -> " (ไม่มีสิทธิ์ Root: ล้างแค่สถานะผูกบัญชี)"
                            !cleared -> " (ล้างไฟล์คุกกี้ไม่สำเร็จบางส่วน)"
                            else -> ""
                        }
                        WatchdogRuntimeHub.addLog(
                            "REMOTE",
                            "ล็อกเอาต์ ${targetAcc.displayLabel} ขณะปิดรีจอยแล้ว$note"
                        )
                        didLogout = true
                    }

                    RemoteCommand.ACTION_REMOTE_LOGOUT_ALL -> {
                        val currentAccounts = repository.accountsFlow.first()
                        var clearedCount = 0
                        for (acc in currentAccounts) {
                            val pkg = acc.packageName
                            val entryIdToRelease = acc.activeVaultEntryId
                            if (rooted && RootHelper.forceStopAndClearCookie(appContext, pkg)) {
                                clearedCount++
                            }
                            CookieValidator.invalidate(pkg)
                            repository.updateActiveVaultBinding(pkg, "", "")
                            WatchdogRuntimeHub.clearRuntimeAfterLogout(pkg)
                            if (entryIdToRelease.isNotBlank()) {
                                releaseVaultEntryToReadyWhenIdle(entryIdToRelease, settings)
                            }
                        }
                        FirebaseVaultClient.deleteCommand(settings.firebaseDbUrl, settings.syncPasscode, cmd.id)
                        val note = if (rooted) {
                            "ล้างคุกกี้ $clearedCount/${currentAccounts.size} จอ"
                        } else {
                            "ไม่มีสิทธิ์ Root: ล้างสถานะผูกบัญชี ${currentAccounts.size} จอ"
                        }
                        WatchdogRuntimeHub.addLog(
                            "REMOTE",
                            "ได้รับคำสั่งออกจากระบบทั้งหมดจากเครื่องหลักขณะปิดรีจอย ($note)"
                        )
                        didLogout = true
                    }
                }
            }

            if (didLogout) {
                pushWorkerSnapshotWhenIdle(settings)
            }
        }
    }

    private suspend fun releaseVaultEntryToReadyWhenIdle(
        entryId: String,
        settings: WatchdogSettings
    ) {
        val now = System.currentTimeMillis()
        var updatedEntry: VaultAccountEntry? = null
        repository.updateVaultEntries { list ->
            list.map { item ->
                if (item.id == entryId) {
                    val next = item.copy(
                        category = VaultCategory.READY,
                        assignedDevice = "",
                        assignedPackage = "",
                        updatedAtMs = now
                    )
                    updatedEntry = next
                    next
                } else item
            }
        }
        val currentList = repository.vaultEntriesFlow.first()
        WatchdogRuntimeHub.setVaultEntries(currentList)

        val entryToPush = updatedEntry ?: if (settings.isSyncConfigured) {
            FirebaseVaultClient.fetchAllAccounts(settings.firebaseDbUrl, settings.syncPasscode)
                .getOrNull()
                ?.firstOrNull { it.id == entryId }
                ?.copy(
                    category = VaultCategory.READY,
                    assignedDevice = "",
                    assignedPackage = "",
                    updatedAtMs = now
                )
        } else null

        if (entryToPush != null && settings.isSyncConfigured) {
            FirebaseVaultClient.upsertAccount(settings.firebaseDbUrl, settings.syncPasscode, entryToPush)
        }
    }

    private suspend fun pushWorkerSnapshotWhenIdle(settings: WatchdogSettings) {
        if (settings.deviceMode != DeviceMode.WORKER || !settings.isSyncConfigured) return
        val deviceId = repository.ensureDeviceId()
        val deviceName = settings.deviceName.ifBlank { "Cloud-01" }
        val enabledAccounts = repository.accountsFlow.first().filter { it.enabled }
        val runtimeMap = WatchdogRuntimeHub.runtimeStates.value
        val slotStates = enabledAccounts.map { acc ->
            val rt = runtimeMap[acc.packageName]
            val status = rt?.status ?: CloneStatus.DISCONNECTED
            WorkerSlotState(
                packageName = acc.packageName,
                status = status.name,
                username = rt?.onlineUsername?.ifBlank { null } ?: acc.robloxUsername,
                entryId = acc.activeVaultEntryId,
                placeId = rt?.activePlaceId?.ifBlank { null } ?: acc.placeId,
                lastSeenMs = maxOf(rt?.lastHeartbeatMs ?: 0L, rt?.lastLaunchMs ?: 0L)
            )
        }
        val activeSlots = slotStates.count {
            it.status == CloneStatus.IN_GAME.name ||
                it.status == CloneStatus.WAITING.name
        }
        val freeSlots = (enabledAccounts.size - activeSlots).coerceAtLeast(0)
        // Report requestedSlots = 0 while Watchdog is off so Master won't auto-push new cookies
        val snapshot = WorkerStatusSnapshot(
            deviceId = deviceId,
            deviceName = deviceName,
            totalSlots = enabledAccounts.size,
            activeSlots = activeSlots,
            freeSlots = freeSlots,
            requestedSlots = 0,
            updatedAtMs = System.currentTimeMillis(),
            slotStatuses = slotStates
        )
        FirebaseVaultClient.pushWorkerStatus(
            baseUrl = settings.firebaseDbUrl,
            passcode = settings.syncPasscode,
            snapshot = snapshot
        ).onSuccess {
            WatchdogRuntimeHub.setSyncStatusText("ซิงก์หลังล็อกเอาต์แล้ว ($deviceName • ว่าง $freeSlots/${enabledAccounts.size})")
        }
    }

    fun installApksFromUris(uris: List<Uri>, stopAndRescan: Boolean, uninstallFirst: Boolean = false) {
        if (_isInstallingApk.value || uris.isEmpty()) return
        viewModelScope.launch {
            _isInstallingApk.value = true
            _apkInstallProgress.value = "กำลังตรวจสอบสิทธิ์ Root..."
            try {
                val rooted = isRooted.value ?: RootHelper.isRooted().also { WatchdogRuntimeHub.setRooted(it) }
                if (!rooted) {
                    val msg = "ต้องใช้สิทธิ์ Root (su) เพื่อติดตั้ง APK แบบเงียบเข้ากับระบบรีจอย"
                    _apkInstallProgress.value = msg
                    emitMessage(msg)
                    return@launch
                }
                if (stopAndRescan) {
                    _apkInstallProgress.value = "กำลังปิดตัวโคลนก่อนติดตั้ง..."
                    if (isWatchdogRunning.value) {
                        WatchdogForegroundService.stopWatchdog(appContext)
                    } else {
                        val existingPkgs = accounts.value.map { it.packageName }
                        if (existingPkgs.isNotEmpty()) {
                            RootHelper.forceStopPackages(existingPkgs)
                        }
                    }
                }
                val result = ApkInstallerHelper.installFromUris(
                    context = appContext,
                    uris = uris,
                    uninstallBeforeInstall = uninstallFirst
                ) { status ->
                    _apkInstallProgress.value = status
                }
                _apkInstallProgress.value = result.message
                WatchdogRuntimeHub.addLog("APK", result.message, isError = result.succeeded == 0)
                emitMessage(result.message)
                if (stopAndRescan && result.succeeded > 0) {
                    scanRobloxClones(autoTriggered = false)
                }
            } finally {
                _isInstallingApk.value = false
            }
        }
    }

    fun downloadAndInstallApkFromUrl(url: String, stopAndRescan: Boolean, uninstallFirst: Boolean = false) {
        if (_isInstallingApk.value || url.isBlank()) return
        viewModelScope.launch {
            _isInstallingApk.value = true
            _apkInstallProgress.value = "กำลังตรวจสอบสิทธิ์ Root..."
            try {
                val rooted = isRooted.value ?: RootHelper.isRooted().also { WatchdogRuntimeHub.setRooted(it) }
                if (!rooted) {
                    val msg = "ต้องใช้สิทธิ์ Root (su) เพื่อดาวน์โหลดและติดตั้ง APK"
                    _apkInstallProgress.value = msg
                    emitMessage(msg)
                    return@launch
                }
                if (stopAndRescan) {
                    _apkInstallProgress.value = "กำลังปิดตัวโคลนก่อนติดตั้ง..."
                    if (isWatchdogRunning.value) {
                        WatchdogForegroundService.stopWatchdog(appContext)
                    } else {
                        val existingPkgs = accounts.value.map { it.packageName }
                        if (existingPkgs.isNotEmpty()) {
                            RootHelper.forceStopPackages(existingPkgs)
                        }
                    }
                }
                val result = ApkInstallerHelper.downloadAndInstallFromUrl(
                    context = appContext,
                    rawUrl = url,
                    uninstallBeforeInstall = uninstallFirst
                ) { status ->
                    _apkInstallProgress.value = status
                }
                _apkInstallProgress.value = result.message
                WatchdogRuntimeHub.addLog("APK", result.message, isError = result.succeeded == 0)
                emitMessage(result.message)
                if (stopAndRescan && result.succeeded > 0) {
                    scanRobloxClones(autoTriggered = false)
                }
            } finally {
                _isInstallingApk.value = false
            }
        }
    }

    private fun emitMessage(message: String) {
        _snackbarMessage.tryEmit(message)
    }
}
