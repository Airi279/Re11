package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CloneAccount
import com.example.data.DeviceMode
import com.example.service.WatchdogRuntimeHub
import com.example.system.AutoexecInstaller
import com.example.ui.MainViewModel
import com.example.ui.components.CaramelPillButton
import com.example.ui.components.FloatingSundaeNavBar
import com.example.ui.components.SundaeNavItem
import com.example.ui.components.TopRightModeSwitcherPill
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.MasterDashboardScreen
import com.example.ui.screens.MasterSettingsScreen
import com.example.ui.screens.MasterVaultScreen
import com.example.ui.screens.RejoinMonitorScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BgChocolateSoft
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CaramelLight
import com.example.ui.theme.CloneRejoinTheme
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.OnAccentDark
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceSlate
import com.example.ui.theme.SurfaceSlateHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private enum class WorkerTab(val labelRes: Int) {
    REJOIN(R.string.tab_rejoin),
    SETTINGS(R.string.tab_settings),
    ACCOUNTS(R.string.tab_accounts)
}

private enum class MasterTab(val label: String) {
    DASHBOARD("ภาพรวมคลาวด์"),
    VAULT("คลังคุกกี้"),
    SETTINGS("ตั้งค่ารีโมต")
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CloneRejoinTheme {
                IceCreamRootApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        WatchdogRuntimeHub.setAppInForeground(true)
        if (viewModel.settings.value.deviceMode == DeviceMode.WORKER) {
            viewModel.refreshPermissionStates()
        }
    }

    override fun onPause() {
        WatchdogRuntimeHub.setAppInForeground(false)
        super.onPause()
    }
}

@Composable
private fun IceCreamRootApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    var workerTab by rememberSaveable { mutableStateOf(WorkerTab.REJOIN) }
    var masterTab by rememberSaveable { mutableStateOf(MasterTab.DASHBOARD) }
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val vaultEntries by viewModel.vaultEntries.collectAsStateWithLifecycle()
    val workerSnapshots by viewModel.workerSnapshots.collectAsStateWithLifecycle()
    val syncStatusText by viewModel.syncStatusText.collectAsStateWithLifecycle()
    val isWatchdogRunning by viewModel.isWatchdogRunning.collectAsStateWithLifecycle()
    val isOpenOnlyRunning by viewModel.isOpenOnlyRunning.collectAsStateWithLifecycle()
    val isServerRunning by viewModel.isServerRunning.collectAsStateWithLifecycle()
    val isRooted by viewModel.isRooted.collectAsStateWithLifecycle()
    val isLaunchingAll by viewModel.isLaunchingAll.collectAsStateWithLifecycle()
    val runtimeStates by viewModel.runtimeStates.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val activeCheckLabel by viewModel.activeCheckLabel.collectAsStateWithLifecycle()
    val activeCheckTimeMs by viewModel.activeCheckTimeMs.collectAsStateWithLifecycle()
    val isOverlayShowing by viewModel.isOverlayShowing.collectAsStateWithLifecycle()
    val systemStats by viewModel.systemStats.collectAsStateWithLifecycle()
    val cloneMetrics by viewModel.cloneMetrics.collectAsStateWithLifecycle()
    val manuallyStoppedPackages by viewModel.manuallyStoppedPackages.collectAsStateWithLifecycle()
    val screenThumbnails by viewModel.screenThumbnails.collectAsStateWithLifecycle()
    val thumbnailTimestamps by viewModel.thumbnailTimestamps.collectAsStateWithLifecycle()
    val virtualDisplayIds by viewModel.virtualDisplayIds.collectAsStateWithLifecycle()
    val virtualDisplayStatus by viewModel.virtualDisplayStatus.collectAsStateWithLifecycle()
    val nowMs by viewModel.nowMs.collectAsStateWithLifecycle()
    val autoexecFolders by viewModel.autoexecFolders.collectAsStateWithLifecycle()
    val hasAllFilesAccess by viewModel.hasAllFilesAccess.collectAsStateWithLifecycle()
    val hasOverlayPermission by viewModel.hasOverlayPermission.collectAsStateWithLifecycle()
    val hasNotificationPermission by viewModel.hasNotificationPermission.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val isInstallingApk by viewModel.isInstallingApk.collectAsStateWithLifecycle()
    val apkInstallProgress by viewModel.apkInstallProgress.collectAsStateWithLifecycle()

    val isMasterMode = settings.deviceMode == DeviceMode.MASTER
    var permissionDialogDismissed by rememberSaveable { mutableStateOf(false) }

    val modeSwitcherPill: @Composable () -> Unit = {
        TopRightModeSwitcherPill(
            isMasterMode = isMasterMode,
            onSelectMode = { selectMaster ->
                viewModel.updateDeviceMode(if (selectMaster) DeviceMode.MASTER else DeviceMode.WORKER)
            }
        )
    }

    var showStartPickerDialog by remember { mutableStateOf(false) }
    var pendingStartPackages by remember { mutableStateOf<List<String>?>(null) }

    val runStartAndMinimize: (List<String>?) -> Unit = { selected ->
        val started = viewModel.startAndLaunchAll(selected)
        if (started && !viewModel.settings.value.useVirtualDisplays) {
            (context as? Activity)?.moveTaskToBack(true)
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshPermissionStates()
        runStartAndMinimize(pendingStartPackages)
        pendingStartPackages = null
    }

    val autoNotifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshPermissionStates()
    }

    val safTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.addSafTreeUri(uri)
        }
    }

    val allFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissionStates()
    }

    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissionStates()
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = if (isMasterMode) masterTab != MasterTab.DASHBOARD else workerTab != WorkerTab.REJOIN) {
        if (isMasterMode) masterTab = MasterTab.DASHBOARD else workerTab = WorkerTab.REJOIN
    }

    val proceedStartWithSelection: (List<String>) -> Unit = { selected ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingStartPackages = selected
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                runStartAndMinimize(selected)
            }
        } else {
            runStartAndMinimize(selected)
        }
    }

    val handleToggleWatchdog: () -> Unit = {
        if (isWatchdogRunning) {
            viewModel.toggleWatchdog()
        } else {
            val enabledList = accounts.filter { it.enabled }
            if (enabledList.isEmpty()) {
                viewModel.startAndLaunchAll(emptyList())
            } else {
                showStartPickerDialog = true
            }
        }
    }

    val handleToggleOpenAllNoRejoin: () -> Unit = {
        val opened = viewModel.toggleOpenAllNoRejoin()
        if (opened && !viewModel.settings.value.useVirtualDisplays) {
            (context as? Activity)?.moveTaskToBack(true)
        }
    }

    val masterNavItems = listOf(
        SundaeNavItem(
            label = MasterTab.DASHBOARD.label,
            selectedIcon = Icons.Rounded.Cloud,
            unselectedIcon = Icons.Outlined.Cloud,
            tag = "nav_master_dashboard"
        ),
        SundaeNavItem(
            label = MasterTab.VAULT.label,
            selectedIcon = Icons.Rounded.Inventory2,
            unselectedIcon = Icons.Outlined.Inventory2,
            tag = "nav_master_vault"
        ),
        SundaeNavItem(
            label = MasterTab.SETTINGS.label,
            selectedIcon = Icons.Rounded.Tune,
            unselectedIcon = Icons.Outlined.Tune,
            tag = "nav_master_settings"
        )
    )

    val workerNavItems = listOf(
        SundaeNavItem(
            label = stringResource(R.string.tab_rejoin),
            selectedIcon = Icons.Rounded.Refresh,
            unselectedIcon = Icons.Outlined.Refresh,
            tag = "nav_tab_rejoin"
        ),
        SundaeNavItem(
            label = stringResource(R.string.tab_settings),
            selectedIcon = Icons.Rounded.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            tag = "nav_tab_settings"
        ),
        SundaeNavItem(
            label = stringResource(R.string.tab_accounts),
            selectedIcon = Icons.Rounded.ManageAccounts,
            unselectedIcon = Icons.Outlined.ManageAccounts,
            tag = "nav_tab_accounts"
        )
    )

    // Full-bleed edge-to-edge Dark Chocolate Gradient Canvas (#160D09 -> #22130D -> #2A1811)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        BgObsidian,
                        BgChocolateSoft,
                        SurfaceSlate.copy(alpha = 0.85f)
                    )
                )
            )
    ) {
        Crossfade(
            targetState = isMasterMode,
            label = "device_mode_crossfade",
            modifier = Modifier.fillMaxSize()
        ) { master ->
            if (master) {
                Crossfade(
                    targetState = masterTab,
                    label = "master_tab_crossfade",
                    modifier = Modifier.fillMaxSize()
                ) { tab ->
                    when (tab) {
                        MasterTab.DASHBOARD -> MasterDashboardScreen(
                            settings = settings,
                            workers = workerSnapshots,
                            vaultEntries = vaultEntries,
                            syncStatusText = syncStatusText,
                            nowMs = nowMs,
                            isBusy = isBusy,
                            modeSwitcher = modeSwitcherPill,
                            onSyncNow = viewModel::syncMasterNow,
                            onDeployAllFreeSlots = viewModel::deployAllFreeSlots,
                            onDeployEntry = viewModel::deployEntryToFreeSlot,
                            onRemoteLogoutSlot = viewModel::remoteLogoutSlot,
                            onRemoteLogoutAll = viewModel::remoteLogoutAll,
                            onRemoteStartAll = viewModel::remoteStartAll,
                            onRemoteStopAll = viewModel::remoteStopAll,
                            onDeleteWorker = viewModel::removeWorkerSnapshot,
                            onFulfillWorkerRequest = viewModel::fulfillWorkerRequest,
                            onAutoSendChange = viewModel::setAutoSendOnRequest,
                            onGoToSettings = { masterTab = MasterTab.SETTINGS },
                            onGoToVault = { masterTab = MasterTab.VAULT }
                        )

                        MasterTab.VAULT -> MasterVaultScreen(
                            entries = vaultEntries,
                            isSyncConfigured = settings.isSyncConfigured,
                            hasFreeWorkerSlot = workerSnapshots.any { it.freeSlots > 0 },
                            isBusy = isBusy,
                            modeSwitcher = modeSwitcherPill,
                            onAddBulkEntries = viewModel::addVaultBulk,
                            onCopyCategoryAll = viewModel::copyVaultCategoryAll,
                            onCopyIdPass = viewModel::copyVaultIdPass,
                            onMoveCategory = viewModel::moveVaultCategory,
                            onDeleteEntry = viewModel::deleteVaultEntry,
                            onClearCategory = viewModel::clearVaultCategory,
                            onDeployToFreeSlot = { entry -> viewModel.deployEntryToFreeSlot(entry, null) },
                            onRemoteLogout = viewModel::remoteLogoutVaultEntry,
                            onSyncNow = viewModel::syncMasterNow
                        )

                        MasterTab.SETTINGS -> MasterSettingsScreen(
                            settings = settings,
                            isBusy = isBusy,
                            modeSwitcher = modeSwitcherPill,
                            onSaveSyncConfig = viewModel::saveSyncConfig,
                            onTestFirebaseConnection = viewModel::testFirebaseConnection,
                            onPushRemoteConfig = viewModel::pushRemoteConfigToCloud
                        )
                    }
                }
            } else {
                Crossfade(
                    targetState = workerTab,
                    label = "worker_tab_crossfade",
                    modifier = Modifier.fillMaxSize()
                ) { tab ->
                    when (tab) {
                        WorkerTab.REJOIN -> RejoinMonitorScreen(
                            accounts = accounts,
                            runtimeStates = runtimeStates,
                            systemStats = systemStats,
                            cloneMetrics = cloneMetrics,
                            manuallyStoppedPackages = manuallyStoppedPackages,
                            screenThumbnails = screenThumbnails,
                            thumbnailTimestamps = thumbnailTimestamps,
                            virtualDisplayIds = virtualDisplayIds,
                            virtualDisplayStatus = virtualDisplayStatus,
                            settings = settings,
                            isWatchdogRunning = isWatchdogRunning,
                            isOpenOnlyRunning = isOpenOnlyRunning,
                            isServerRunning = isServerRunning,
                            isRooted = isRooted,
                            isLaunchingAll = isLaunchingAll,
                            activeCheckLabel = activeCheckLabel,
                            activeCheckTimeMs = activeCheckTimeMs,
                            isOverlayShowing = isOverlayShowing,
                            logs = logs,
                            nowMs = nowMs,
                            onToggleWatchdog = handleToggleWatchdog,
                            onToggleOpenAllNoRejoin = handleToggleOpenAllNoRejoin,
                            onToggleVirtualDisplays = viewModel::setUseVirtualDisplays,
                            onRejoinSingle = viewModel::rejoinSingle,
                            onStopSingle = viewModel::stopSingle,
                            onTileWindows = viewModel::tileAllWindowsNow,
                            onRefreshRoot = {
                                viewModel.refreshRootStatus()
                                viewModel.refreshSessionStatsNow()
                            },
                            onCaptureThumbnails = viewModel::captureThumbnailsNow,
                            onAutoScanAddClones = { viewModel.scanRobloxClones(autoTriggered = false) },
                            isInstallingApk = isInstallingApk,
                            apkInstallProgress = apkInstallProgress,
                            onInstallApkUris = viewModel::installApksFromUris,
                            onInstallApkUrl = viewModel::downloadAndInstallApkFromUrl,
                            onFetchVirtualFrame = { pkg -> viewModel.fetchVirtualFrame(pkg, quality = 72) },
                            onSendVirtualTap = viewModel::sendVirtualTap,
                            onSendVirtualSwipe = viewModel::sendVirtualSwipe,
                            onSendVirtualKey = viewModel::sendVirtualKey,
                            onSendVirtualText = viewModel::sendVirtualText,
                            onBringCloneToMainScreen = viewModel::bringCloneToMainScreen,
                            onClearLogs = viewModel::clearLogs,
                            onGoToAccounts = { workerTab = WorkerTab.ACCOUNTS },
                            onGoToSettings = { workerTab = WorkerTab.SETTINGS },
                            modeSwitcher = modeSwitcherPill
                        )

                        WorkerTab.SETTINGS -> SettingsScreen(
                            accounts = accounts,
                            settings = settings,
                            autoexecFolders = autoexecFolders,
                            hasAllFilesAccess = hasAllFilesAccess,
                            hasOverlayPermission = hasOverlayPermission,
                            isBusy = isBusy,
                            onBatchUpdateTarget = viewModel::batchUpdateTarget,
                            onCheckIntervalChange = viewModel::updateCheckInterval,
                            onDisconnectTimeoutChange = viewModel::updateDisconnectTimeout,
                            onLaunchDelayChange = viewModel::updateLaunchDelay,
                            onCheckMethodChange = viewModel::updateCheckMethod,
                            onEnableOverlayChange = viewModel::updateEnableOverlay,
                            onUltraLowModeChange = viewModel::updateUltraLowMode,
                            onUpdateResourceOption = viewModel::updateResourceOption,
                            onFpsCapValueChange = viewModel::updateFpsCapValue,
                            onDisplayDpiChange = viewModel::updateDisplayDpi,
                            onResetDisplaySize = viewModel::resetDisplaySizeNow,
                            onAutoTileWindowsChange = viewModel::updateAutoTileWindows,
                            onVirtualDisplayResolutionChange = viewModel::updateVirtualDisplayResolution,
                            onAutoLowGraphicsChange = viewModel::updateAutoLowGraphics,
                            onAutoMuteAudioChange = viewModel::updateAutoMuteAudio,
                            onCustomScriptChange = viewModel::updateCustomUserScript,
                            onApplyOptimizerNow = viewModel::applyRobloxOptimizerNow,
                            onRequestOverlayPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                    overlaySettingsLauncher.launch(intent)
                                }
                            },
                            onRequestAllFilesAccess = {
                                allFilesLauncher.launch(AutoexecInstaller.buildAllFilesSettingsIntent(context))
                            },
                            onPickSafFolder = { safTreeLauncher.launch(null) },
                            onAddCustomPath = viewModel::addCustomAutoexecPath,
                            onRemoveCustomPath = viewModel::removeCustomAutoexecPath,
                            onRemoveSafUri = viewModel::removeSafTreeUri,
                            onRefreshFolders = viewModel::refreshAutoexecFolders,
                            onInstallAutoexec = viewModel::installAutoexecScript,
                            onCopyLuaScript = viewModel::copyLuaScriptToClipboard,
                            onDeviceModeChange = viewModel::updateDeviceMode,
                            onFollowMasterChange = viewModel::setFollowMaster,
                            onPullMasterConfig = { viewModel.pullRemoteConfigFromCloud(showFeedback = true) },
                            onSaveSyncConfig = viewModel::saveSyncConfig,
                            onTestFirebaseConnection = viewModel::testFirebaseConnection,
                            modeSwitcher = modeSwitcherPill
                        )

                        WorkerTab.ACCOUNTS -> AccountsScreen(
                            accounts = accounts,
                            vaultEntries = vaultEntries,
                            isSyncConfigured = settings.isSyncConfigured,
                            hasFreeWorkerSlot = workerSnapshots.any { it.freeSlots > 0 },
                            copyFormat = settings.copyFormat,
                            isBusy = isBusy,
                            onScanClones = { viewModel.scanRobloxClones(autoTriggered = false) },
                            onToggleSelectAll = viewModel::toggleSelectAll,
                            onToggleSelection = viewModel::toggleAccountSelection,
                            onToggleEnabled = viewModel::toggleAccountEnabled,
                            onCopyFormatChange = viewModel::updateCopyFormat,
                            onExtractSelectedCookies = viewModel::extractAndCopySelectedCookies,
                            onExtractSingleCookie = viewModel::extractSingleCookieToAccount,
                            onInjectCookieAndSave = viewModel::injectCookieAndSave,
                            onBatchInjectCookies = viewModel::batchInjectCookiesAndSave,
                            onCopyCleanCookies = viewModel::copyCleanCookies,
                            onClearSavedCookie = viewModel::clearSavedCookie,
                            onCopySingleCookie = viewModel::copySingleCookie,
                            onRemoveAccount = viewModel::removeAccount,
                            onAddVaultBulk = viewModel::addVaultBulk,
                            onCopyVaultCategoryAll = viewModel::copyVaultCategoryAll,
                            onCopyVaultIdPass = viewModel::copyVaultIdPass,
                            onMoveVaultCategory = viewModel::moveVaultCategory,
                            onDeleteVaultEntry = viewModel::deleteVaultEntry,
                            onDeployVaultEntry = { entry -> viewModel.deployEntryToFreeSlot(entry, null) },
                            onRemoteLogoutVaultEntry = viewModel::remoteLogoutVaultEntry,
                            onSyncVaultNow = viewModel::syncMasterNow,
                            modeSwitcher = modeSwitcherPill
                        )
                    }
                }
            }
        }

        // Floating Snackbar positioned above floating bottom nav bar
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp, start = 16.dp, end = 16.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(18.dp),
                containerColor = SurfaceSlateHigh,
                contentColor = TextPrimary
            )
        }

        // Floating Rounded Dark Chocolate Navigation Bar tailored to current mode
        FloatingSundaeNavBar(
            items = if (isMasterMode) masterNavItems else workerNavItems,
            selectedIndex = if (isMasterMode) masterTab.ordinal else workerTab.ordinal,
            onSelect = { index ->
                if (isMasterMode) masterTab = MasterTab.entries[index]
                else workerTab = WorkerTab.entries[index]
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // Only auto-prompt local device permissions in Cloud Worker Mode!
    val missingAnyPermission = !hasNotificationPermission || !hasOverlayPermission || !hasAllFilesAccess
    if (!isMasterMode && missingAnyPermission && !permissionDialogDismissed) {
        AutoPermissionDialog(
            needsNotification = !hasNotificationPermission,
            needsOverlay = !hasOverlayPermission,
            needsAllFiles = !hasAllFilesAccess,
            onRequestNotification = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    autoNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onRequestOverlay = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                    overlaySettingsLauncher.launch(intent)
                }
            },
            onRequestAllFiles = {
                allFilesLauncher.launch(AutoexecInstaller.buildAllFilesSettingsIntent(context))
            },
            onDismiss = { permissionDialogDismissed = true }
        )
    }

    if (showStartPickerDialog) {
        val enabledAccounts = remember(accounts) { accounts.filter { it.enabled } }
        StartClonePickerDialog(
            enabledAccounts = enabledAccounts,
            onDismiss = { showStartPickerDialog = false },
            onConfirm = { selected ->
                showStartPickerDialog = false
                proceedStartWithSelection(selected)
            }
        )
    }
}

@Composable
private fun StartClonePickerDialog(
    enabledAccounts: List<CloneAccount>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    var selectedSet by remember(enabledAccounts) {
        mutableStateOf(enabledAccounts.map { it.packageName }.toSet())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceSlate,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "เลือกจอที่จะเปิด (Start)",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "เลือกแล้ว ${selectedSet.size}/${enabledAccounts.size} จอ",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = { selectedSet = enabledAccounts.map { it.packageName }.toSet() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("เลือกทั้งหมด", color = EmeraldPrimary)
                    }
                    TextButton(
                        onClick = { selectedSet = emptySet() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("ล้างทั้งหมด", color = AmberWarning)
                    }
                }
                HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.5f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    enabledAccounts.forEach { acc ->
                        val checked = selectedSet.contains(acc.packageName)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedSet = if (checked) {
                                        selectedSet - acc.packageName
                                    } else {
                                        selectedSet + acc.packageName
                                    }
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = SurfaceSlateHigh,
                            border = BorderStroke(
                                1.dp,
                                if (checked) EmeraldPrimary.copy(alpha = 0.55f)
                                else OutlineSubtle.copy(alpha = 0.4f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        selectedSet = if (isChecked) {
                                            selectedSet + acc.packageName
                                        } else {
                                            selectedSet - acc.packageName
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = EmeraldPrimary,
                                        checkmarkColor = OnAccentDark
                                    )
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = acc.robloxUsername.ifBlank { acc.displayLabel },
                                        color = TextPrimary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = acc.packageName,
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val ordered = enabledAccounts
                        .map { it.packageName }
                        .filter { selectedSet.contains(it) }
                    onConfirm(ordered)
                },
                enabled = selectedSet.isNotEmpty()
            ) {
                Text(
                    text = "เริ่มเปิด (${selectedSet.size} จอ)",
                    color = if (selectedSet.isNotEmpty()) EmeraldPrimary else TextSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("ยกเลิก", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun AutoPermissionDialog(
    needsNotification: Boolean,
    needsOverlay: Boolean,
    needsAllFiles: Boolean,
    onRequestNotification: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestAllFiles: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceSlate,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = CaramelLight
                )
                Text(
                    text = "อนุญาตสิทธิ์ที่จำเป็น",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "กดอนุญาตด้านล่างเพื่อให้แอปทำงานอัตโนมัติได้ครบ พอให้สิทธิ์แล้วปุ่มจะหายไปเองครับ",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                if (needsNotification) {
                    PermissionActionRow(
                        icon = Icons.Outlined.Notifications,
                        title = "สิทธิ์แจ้งเตือน (Notifications)",
                        subtitle = "จำเป็นสำหรับระบบเฝ้าดูเบื้องหลัง",
                        buttonText = "อนุญาต",
                        tag = "auto_grant_notif_button",
                        onClick = onRequestNotification
                    )
                }
                if (needsOverlay) {
                    PermissionActionRow(
                        icon = Icons.Outlined.Layers,
                        title = "สิทธิ์หน้าต่างลอย (Overlay)",
                        subtitle = "แสดงแถบสถานะไอดีเล็กๆ บนจอเกม",
                        buttonText = "อนุญาต",
                        tag = "auto_grant_overlay_button",
                        onClick = onRequestOverlay
                    )
                }
                if (needsAllFiles) {
                    PermissionActionRow(
                        icon = Icons.Outlined.FolderOpen,
                        title = "สิทธิ์เข้าถึงไฟล์ทั้งหมด (All Files)",
                        subtitle = "วางสคริปต์ Autoexec ให้อัตโนมัติ",
                        buttonText = "อนุญาต",
                        tag = "auto_grant_storage_button",
                        onClick = onRequestAllFiles
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("auto_permission_later_button")) {
                Text("ไว้ทีหลัง", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun PermissionActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    buttonText: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AmberContainer,
        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = AmberWarning,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
            CaramelPillButton(
                text = buttonText,
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(tag)
            )
        }
    }
}
