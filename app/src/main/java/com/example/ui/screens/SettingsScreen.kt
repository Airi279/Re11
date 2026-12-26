package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AutoexecFolderInfo
import com.example.data.CheckMethod
import kotlin.math.abs
import com.example.data.CloneAccount
import com.example.data.DeviceMode
import com.example.data.VirtualDisplayResolution
import com.example.data.WatchdogSettings
import com.example.system.AutoexecInstaller
import com.example.ui.components.CaramelPillButton
import com.example.ui.components.MeltingChocolateDripHeader
import com.example.ui.components.SundaeCard
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CaramelLight
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnAccentDark
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceSlate
import com.example.ui.theme.SurfaceSlateHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WaffleBorder
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    accounts: List<CloneAccount>,
    settings: WatchdogSettings,
    autoexecFolders: List<AutoexecFolderInfo>,
    hasAllFilesAccess: Boolean,
    hasOverlayPermission: Boolean,
    isBusy: Boolean,
    onBatchUpdateTarget: (List<String>, String, String, Boolean) -> Unit,
    onCheckIntervalChange: (Int) -> Unit,
    onDisconnectTimeoutChange: (Int) -> Unit,
    onLaunchDelayChange: (Int) -> Unit,
    onCheckMethodChange: (CheckMethod) -> Unit,
    onEnableOverlayChange: (Boolean) -> Unit,
    onUltraLowModeChange: (Boolean) -> Unit = {},
    onUpdateResourceOption: (String, Boolean) -> Unit = { _, _ -> },
    onFpsCapValueChange: (Int) -> Unit = {},
    onDisplayDpiChange: (Int) -> Unit = {},
    onResetDisplaySize: () -> Unit = {},
    onAutoTileWindowsChange: (Boolean) -> Unit,
    onVirtualDisplayResolutionChange: (VirtualDisplayResolution) -> Unit = {},
    onAutoLowGraphicsChange: (Boolean) -> Unit,
    onAutoMuteAudioChange: (Boolean) -> Unit,
    onCustomScriptChange: (String) -> Unit,
    onApplyOptimizerNow: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onPickSafFolder: () -> Unit,
    onAddCustomPath: (String) -> Unit,
    onRemoveCustomPath: (String) -> Unit,
    onRemoveSafUri: (String) -> Unit,
    onRefreshFolders: () -> Unit,
    onInstallAutoexec: () -> Unit,
    onCopyLuaScript: () -> Unit,
    onDeviceModeChange: (DeviceMode) -> Unit,
    onFollowMasterChange: (Boolean) -> Unit,
    onPullMasterConfig: () -> Unit = {},
    onSaveSyncConfig: (String, String, String) -> Unit,
    onTestFirebaseConnection: (String, String) -> Unit,
    modeSwitcher: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddPathDialog by remember { mutableStateOf(false) }
    var showLuaPreviewDialog by remember { mutableStateOf(false) }
    var customScriptDraft by remember(settings.customUserScript) {
        mutableStateOf(settings.customUserScript)
    }
    var fpsDraft by remember(settings.optFpsCapValue) {
        mutableStateOf(settings.optFpsCapValue.toString())
    }
    var mapSelectedPackages by remember { mutableStateOf(setOf<String>()) }
    val allPkgSet = remember(accounts) { accounts.map { it.packageName }.toSet() }
    val activeFolders = remember(autoexecFolders) {
        autoexecFolders.filter { it.exists || it.scriptInstalled || it.isCustom || it.safUri != null }
    }
    val hasUnsavedCustomScript = customScriptDraft != settings.customUserScript

    Column(modifier = modifier.fillMaxSize()) {
        MeltingChocolateDripHeader(
            title = "ตั้งค่า & Autoexec",
            subtitle = "Cloud Worker • เลขแมพ & สคริปต์",
            trailing = modeSwitcher
        )

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = 112.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {

            // Section 0: Cloud Worker Sync & Follow Master Toggle (no duplicate Master radio!)
            item(key = "section_device_mode") {
                DeviceModeAndSyncCard(
                    settings = settings,
                    isBusy = isBusy,
                    onFollowMasterChange = onFollowMasterChange,
                    onPullMasterConfig = onPullMasterConfig,
                    onSaveSyncConfig = onSaveSyncConfig,
                    onTestConnection = onTestFirebaseConnection
                )
            }

            if (settings.followMaster) {
                item(key = "follow_master_notice") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceSlateHigh.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, WaffleBorder.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudSync,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "การตั้งค่าด้านล่างถูกปิดชั่วคราว (สีเทา) เพราะดึงจากเครื่องหลักอัตโนมัติ — ปิดสวิตช์ด้านบนหากต้องการแก้เอง",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }

            // Section 1: Map / Place ID & VIP Server Setup (Top #1)
            item(key = "section_map_target") {
                DimmedWhenLocked(locked = settings.followMaster) {
                BatchMapTargetCard(
                    accounts = accounts,
                    selectedPackages = mapSelectedPackages.intersect(allPkgSet),
                    savedPlaceId = settings.defaultPlaceId,
                    savedVipLink = settings.defaultVipLink,
                    onTogglePackage = { pkg ->
                        val current = mapSelectedPackages.intersect(allPkgSet)
                        mapSelectedPackages = if (pkg in current) current - pkg else current + pkg
                    },
                    onToggleSelectAll = {
                        val current = mapSelectedPackages.intersect(allPkgSet)
                        mapSelectedPackages = if (current.size == allPkgSet.size) emptySet() else allPkgSet
                    },
                    onApplyBatchTarget = onBatchUpdateTarget
                )
                }
            }

            // Section 2: Custom User Lua Script + Autoexec Installer (#2)
            item(key = "section_autoexec") {
                DimmedWhenLocked(locked = settings.followMaster) {
                SectionCard(
                    icon = Icons.Rounded.FolderSpecial,
                    title = stringResource(R.string.settings_autoexec_title),
                    accent = EmeraldPrimary
                ) {
                    // Storage Permission Banner & Button (auto-hide once granted)
                    if (!hasAllFilesAccess) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = AmberContainer,
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOpen,
                                    contentDescription = null,
                                    tint = AmberWarning,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ยังไม่ได้อนุญาตสิทธิ์เข้าถึงไฟล์ทั้งหมด",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = AmberWarning
                                    )
                                    Text(
                                        text = "ติดตั้งสคริปต์ Autoexec อัตโนมัติทันทีตอนกดสแกน",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onRequestAllFilesAccess,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("grant_storage_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = stringResource(R.string.btn_grant_storage),
                                color = AmberWarning
                            )
                        }
                    }

                    // Custom User Lua Script Input
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "ช่องใส่สคริปต์ Lua ของคุณเอง (${AutoexecInstaller.CUSTOM_SCRIPT_FILE_NAME})",
                            style = MaterialTheme.typography.labelLarge,
                            color = CyanSecondary
                        )
                        Text(
                            text = "วางสคริปต์ฟาร์ม/รันหลักของคุณที่นี่ ระบบจะเขียนลงโฟลเดอร์ Autoexec แยกจากไฟล์ heartbeat",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                        OutlinedTextField(
                            value = customScriptDraft,
                            onValueChange = { customScriptDraft = it },
                            placeholder = {
                                Text(
                                    "-- วางโค้ด Lua ของคุณที่นี่ เช่น\n-- loadstring(game:HttpGet(\"...\"))()",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
                                )
                            },
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            ),
                            minLines = 4,
                            maxLines = 8,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_user_script_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { onCustomScriptChange(customScriptDraft) },
                                enabled = hasUnsavedCustomScript,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_custom_script_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = CyanContainer,
                                    contentColor = CyanSecondary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (hasUnsavedCustomScript) "บันทึกสคริปต์" else "บันทึกแล้ว")
                            }
                            if (customScriptDraft.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        customScriptDraft = ""
                                        onCustomScriptChange("")
                                    },
                                    modifier = Modifier.height(48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, OutlineSubtle)
                                ) {
                                    Text("ล้าง", color = TextSecondary)
                                }
                            }
                        }
                    }

                    // Primary Auto-Install Pill Button
                    CaramelPillButton(
                        text = stringResource(R.string.btn_install_autoexec),
                        icon = Icons.Rounded.Download,
                        loading = isBusy,
                        onClick = {
                            if (hasUnsavedCustomScript) {
                                onCustomScriptChange(customScriptDraft)
                            }
                            onInstallAutoexec()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("install_autoexec_button")
                    )

                    // Secondary Buttons: SAF + Custom Path
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onPickSafFolder,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_saf_folder_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = CyanContainer,
                                contentColor = CyanSecondary
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "เพิ่มผ่าน SAF",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                        FilledTonalButton(
                            onClick = { showAddPathDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("add_custom_folder_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = SurfaceSlateHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CreateNewFolder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "เพิ่มโฟลเดอร์เอง",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { showLuaPreviewDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("preview_lua_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OutlineSubtle)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Code,
                            contentDescription = null,
                            tint = CyanSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${stringResource(R.string.btn_preview_script)} (${AutoexecInstaller.SCRIPT_FILE_NAME})",
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Active Executor Folder List ONLY (hide unused executors)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "โฟลเดอร์ตัวรันที่ใช้งาน (${activeFolders.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextSecondary
                        )
                        IconButton(
                            onClick = onRefreshFolders,
                            modifier = Modifier.testTag("refresh_folders_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "รีเฟรชรายการโฟลเดอร์",
                                tint = CyanSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (activeFolders.isEmpty()) {
                        Text(
                            text = "ยังไม่พบโฟลเดอร์ตัวรันในเครื่อง (กดเพิ่มเองหรือเพิ่มผ่าน SAF ได้)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    } else {
                        activeFolders.forEach { folder ->
                            AutoexecFolderRow(
                                folder = folder,
                                onRemove = if (folder.isCustom) {
                                    {
                                        if (folder.safUri != null) onRemoveSafUri(folder.safUri)
                                        else onRemoveCustomPath(folder.path)
                                    }
                                } else null
                            )
                        }
                    }
                }
                }
            }

            // Section 3: Watchdog Timers (#3)
            item(key = "section_timers") {
                DimmedWhenLocked(locked = settings.followMaster) {
                SectionCard(
                    icon = Icons.Rounded.Timer,
                    title = stringResource(R.string.settings_watchdog_title),
                    accent = EmeraldPrimary
                ) {
                    TimerSliderControl(
                        label = stringResource(R.string.settings_check_interval),
                        value = settings.checkIntervalSec,
                        range = 3..120,
                        hint = "ค่าเริ่มต้น 10 วินาที",
                        testTagPrefix = "check_interval",
                        onValueChange = onCheckIntervalChange
                    )
                    HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.5f))
                    TimerSliderControl(
                        label = stringResource(R.string.settings_disconnect_timeout),
                        value = settings.disconnectTimeoutSec,
                        range = 10..300,
                        hint = "ค่าเริ่มต้น 90 วินาที",
                        testTagPrefix = "disconnect_timeout",
                        onValueChange = onDisconnectTimeoutChange
                    )
                    HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.5f))
                    TimerSliderControl(
                        label = stringResource(R.string.settings_launch_delay),
                        value = settings.launchDelaySec,
                        range = 1..60,
                        hint = "ค่าเริ่มต้น 5 วินาทีต่อจอ",
                        testTagPrefix = "launch_delay",
                        onValueChange = onLaunchDelayChange
                    )
                }
                }
            }

            // Section 4: Check Method Radio Group
            item(key = "section_method") {
                DimmedWhenLocked(locked = settings.followMaster) {
                SectionCard(
                    icon = Icons.Rounded.RadioButtonChecked,
                    title = stringResource(R.string.settings_method_title),
                    accent = CyanSecondary
                ) {
                    CheckMethodOptionRow(
                        selected = settings.checkMethod == CheckMethod.HEARTBEAT,
                        title = stringResource(R.string.method_heartbeat),
                        subtitle = "รับสัญญาณ POST จากสคริปต์ในเกมเข้า 127.0.0.1:8080",
                        tag = "method_heartbeat",
                        onClick = { onCheckMethodChange(CheckMethod.HEARTBEAT) }
                    )
                    CheckMethodOptionRow(
                        selected = settings.checkMethod == CheckMethod.PROCESS,
                        title = stringResource(R.string.method_process),
                        subtitle = "ใช้คำสั่ง su pidof เช็กว่าตัวแอปโคลนยังรันอยู่หรือไม่",
                        tag = "method_process",
                        onClick = { onCheckMethodChange(CheckMethod.PROCESS) }
                    )
                    CheckMethodOptionRow(
                        selected = settings.checkMethod == CheckMethod.HYBRID,
                        title = stringResource(R.string.method_hybrid),
                        subtitle = "ยืนยันทั้งสัญญาณ Heartbeat และ Process ป้องกันค้างหน้าโหลด",
                        tag = "method_hybrid",
                        recommended = true,
                        onClick = { onCheckMethodChange(CheckMethod.HYBRID) }
                    )
                }
                }
            }

            // Section 5: Floating Overlay & Auto-Tile Windows
            item(key = "section_overlay") {
                DimmedWhenLocked(locked = settings.followMaster) {
                SectionCard(
                    icon = Icons.Outlined.Layers,
                    title = "แถบสถานะลอย & จัดเรียงหน้าต่าง",
                    accent = EmeraldPrimary
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceSlateHigh.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, OutlineSubtle.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ToggleOptionRow(
                                title = "แสดงแถบสถานะลอยล่างจอ (ลากหลบได้)",
                                subtitle = "โชว์แถบ CPU/RAM % ด้านบน พร้อมจุดสีเขียว สถานะที่กำลังเช็ก และเวลาแบบเรียลไทม์บนทุกจอเกม",
                                checked = settings.enableOverlay,
                                onCheckedChange = onEnableOverlayChange,
                                testTag = "toggle_overlay_switch"
                            )
                            if (!hasOverlayPermission) {
                                OutlinedButton(
                                    onClick = onRequestOverlayPermission,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("grant_overlay_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.7f))
                                ) {
                                    Text(
                                        text = stringResource(R.string.btn_grant_overlay),
                                        color = AmberWarning
                                    )
                                }
                            }
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "จัดขนาด & เรียงหน้าต่างทุกจออัตโนมัติ",
                                subtitle = "เปิดโหมด Freeform ผ่าน Root และจัดเรียงจอเกมเป็นตารางพอดีจอเมื่อกดเปิด",
                                checked = settings.autoTileWindows,
                                onCheckedChange = onAutoTileWindowsChange,
                                testTag = "toggle_auto_tile_switch"
                            )
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "ความละเอียดจอเสมือน (Virtual Display)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary
                                )
                                Text(
                                    text = "เลือกขนาดจอเสมือน — เท่าเรียงจอ (พอดี 1 ช่องเหมือนตอนเรียงจอปกติ) หรือเลือกขนาดคงที่ (กด Start หรือ Rejoin เพื่อเริ่มใช้)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    VirtualDisplayResolution.entries.chunked(2).forEach { rowPresets ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowPresets.forEach { preset ->
                                                val selected = settings.virtualDisplayResolution == preset
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = if (selected) EmeraldContainer else SurfaceSlateHigh,
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (selected) EmeraldPrimary.copy(alpha = 0.7f) else WaffleBorder.copy(alpha = 0.4f)
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                        .clickable { onVirtualDisplayResolutionChange(preset) }
                                                        .testTag("vd_res_${preset.key}")
                                                ) {
                                                    Column(
                                                        modifier = Modifier.fillMaxSize(),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.Center
                                                    ) {
                                                        Text(
                                                            text = preset.label,
                                                            style = MaterialTheme.typography.labelMedium.copy(
                                                                fontFamily = MonoFontFamily,
                                                                fontWeight = FontWeight.Bold
                                                            ),
                                                            color = if (selected) EmeraldPrimary else TextPrimary,
                                                            maxLines = 1
                                                        )
                                                        Text(
                                                            text = preset.hint,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (selected) EmeraldPrimary.copy(alpha = 0.9f) else TextMuted,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                            if (rowPresets.size == 1) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "กราฟิกต่ำสุดอัตโนมัติ (Quality Level 1)",
                                subtitle = "ปรับค่าใน GlobalBasicSettings_13.xml และปิดเงา/เอฟเฟกต์ผ่านสคริปต์ Lua",
                                checked = settings.autoLowGraphics,
                                onCheckedChange = onAutoLowGraphicsChange,
                                testTag = "toggle_low_graphics_switch"
                            )
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ปิดเสียงเกมอัตโนมัติ (Mute Audio)",
                                subtitle = "ตั้ง MasterVolume = 0 และ MasterVolumeMuted = true ให้ทุกตัวโคลน",
                                checked = settings.autoMuteAudio,
                                onCheckedChange = onAutoMuteAudioChange,
                                testTag = "toggle_mute_audio_switch"
                            )
                            FilledTonalButton(
                                onClick = onApplyOptimizerNow,
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("apply_optimizer_now_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = CyanContainer,
                                    contentColor = CyanSecondary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.GridView,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("ปรับกราฟิกต่ำสุด & ปิดเสียงทุกตัวโคลนทันที")
                            }
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ปิดเรนเดอร์ภาพ 3D (Set3dRenderingEnabled)",
                                subtitle = "ลดภาระ GPU และแบตสูงสุด สคริปต์ยังทำงานปกติ",
                                checked = settings.optDisable3dRender,
                                onCheckedChange = { onUpdateResourceOption("disable3d", it) },
                                testTag = "toggle_opt_disable_3d"
                            )
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ล็อก FPS เอง (setfpscap)",
                                subtitle = "ตั้งค่า FPS สูงสุดได้เอง 1–240 เพื่อประหยัดเครื่อง",
                                checked = settings.optFpsCapEnabled,
                                onCheckedChange = { onUpdateResourceOption("fpsCap", it) },
                                testTag = "toggle_opt_fps_cap"
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = fpsDraft,
                                    onValueChange = { raw ->
                                        fpsDraft = raw.filter { it.isDigit() }.take(3)
                                    },
                                    label = { Text("จำนวน FPS (1–240)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("input_fps_cap_value"),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                FilledTonalButton(
                                    onClick = {
                                        val parsed = fpsDraft.toIntOrNull()?.coerceIn(1, 240) ?: settings.optFpsCapValue
                                        fpsDraft = parsed.toString()
                                        onFpsCapValueChange(parsed)
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("save_fps_cap_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = EmeraldContainer,
                                        contentColor = EmeraldPrimary
                                    )
                                ) {
                                    Text("บันทึก")
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(3, 5, 10, 15, 20, 30, 60).forEach { preset ->
                                    val selected = settings.optFpsCapValue == preset
                                    OutlinedButton(
                                        onClick = {
                                            fpsDraft = preset.toString()
                                            onFpsCapValueChange(preset)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(34.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) EmeraldPrimary else OutlineSubtle.copy(alpha = 0.7f)
                                        )
                                    ) {
                                        Text(
                                            text = "$preset FPS",
                                            fontSize = 11.sp,
                                            color = if (selected) EmeraldPrimary else TextSecondary
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "Potato Mode (ลดวัสดุ/ปิดเงา/เอฟเฟกต์)",
                                subtitle = "ปรับ SmoothPlastic และปิด Decal/Texture/Particle",
                                checked = settings.optPotatoMode,
                                onCheckedChange = { onUpdateResourceOption("potato", it) },
                                testTag = "toggle_opt_potato"
                            )
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ล้างแรม Lua อัตโนมัติ (collectgarbage)",
                                subtitle = "คืนหน่วยความจำที่ไม่ได้ใช้ทุก 30 วินาที",
                                checked = settings.optPeriodicGc,
                                onCheckedChange = { onUpdateResourceOption("gc", it) },
                                testTag = "toggle_opt_gc"
                            )
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ล้างเทกซ์เจอร์ & เสื้อผ้า/ของประดับ + ปิดเสียงในแมพ (Lua)",
                                subtitle = "ล้าง MeshPart/SpecialMesh TextureID, ลบ Shirt/Pants/Accessory และหยุดเสียง Sound",
                                checked = settings.optStripTexturesAndClothing,
                                onCheckedChange = { onUpdateResourceOption("stripTextures", it) },
                                testTag = "toggle_opt_strip_textures"
                            )
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ลบ Sky/Atmosphere/Clouds + ปิดหญ้า/น้ำ (Lua)",
                                subtitle = "บังคับ Compatibility, Brightness 0 และลดเอฟเฟกต์ Lighting/Terrain (วนลูปแบบหน่วงจังหวะกันค้าง)",
                                checked = settings.optStripWorldLighting,
                                onCheckedChange = { onUpdateResourceOption("stripWorld", it) },
                                testTag = "toggle_opt_strip_world"
                            )
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ล้างแคชตัวโคลนอัตโนมัติ (Root)",
                                subtitle = "ลบเฉพาะ cache/code_cache/logs/http ไม่แตะคุกกี้หรือสคริปต์",
                                checked = settings.optClearCache,
                                onCheckedChange = { onUpdateResourceOption("clearCache", it) },
                                testTag = "toggle_opt_clear_cache"
                            )
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ปิดอนิเมชันระบบ Android (Root)",
                                subtitle = "ตั้งค่า scale อนิเมชันหน้าต่างเป็น 0",
                                checked = settings.optDisableAnimations,
                                onCheckedChange = { onUpdateResourceOption("animations", it) },
                                testTag = "toggle_opt_animations"
                            )
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ปรับ DPI หน้าจอ (${settings.optDisplayDpi} dp) (Root)",
                                subtitle = "คำนวณ wm density จากขนาดจอจริง (เหมือนตัวเลือกนักพัฒนา • คืนค่าเมื่อปิด)",
                                checked = settings.optScaleDisplay,
                                onCheckedChange = { onUpdateResourceOption("scaleDisplay", it) },
                                testTag = "toggle_opt_scale_display"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(400, 500, 600, 700).forEach { dpi ->
                                    val selected = settings.optDisplayDpi == dpi
                                    OutlinedButton(
                                        onClick = { onDisplayDpiChange(dpi) },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("display_dpi_$dpi"),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) EmeraldPrimary else OutlineSubtle.copy(alpha = 0.7f)
                                        )
                                    ) {
                                        Text(
                                            text = "$dpi",
                                            fontSize = 11.sp,
                                            color = if (selected) EmeraldPrimary else TextSecondary
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ปิดอนิเมชันกระพริบจุดบนแถบลอย",
                                subtitle = "ลดการใช้ CPU วาด UI ต่อเนื่องของแถบสถานะ Ice Cream",
                                checked = settings.optDisableOverlayPulse,
                                onCheckedChange = { onUpdateResourceOption("disableOverlayPulse", it) },
                                testTag = "toggle_opt_disable_overlay_pulse"
                            )
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ลดความถี่อ่านค่า CPU & แถบลอย (10 วิ / 3 วิ)",
                                subtitle = "ลดการเรียกคำสั่ง su เพื่ออ่าน /proc/stat ถี่เกินไป",
                                checked = settings.optSlowOverlayStats,
                                onCheckedChange = { onUpdateResourceOption("slowOverlayStats", it) },
                                testTag = "toggle_opt_slow_overlay_stats"
                            )
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ลดความถี่ Heartbeat ในเกม (15 วิ)",
                                subtitle = "ลดโหลด HTTP :8080 และ Lua ลง 3 เท่า (ยังต่ำกว่าตัดหลุด 90 วิ)",
                                checked = settings.optSlowHeartbeat,
                                onCheckedChange = { onUpdateResourceOption("slowHeartbeat", it) },
                                testTag = "toggle_opt_slow_heartbeat"
                            )
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ล็อก Refresh Rate จอเหลือ 60Hz (Root)",
                                subtitle = "ลดความร้อน/GPU บนแท็บเล็ต 90Hz/120Hz (คืนค่าเดิมตอนกด Stop)",
                                checked = settings.optLockRefreshRate,
                                onCheckedChange = { onUpdateResourceOption("lockRefreshRate", it) },
                                testTag = "toggle_opt_lock_refresh_rate"
                            )
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ซ่อน UI เกมทั้งหมด/CoreGui + ย้ำปิด 3D (Lua)",
                                subtitle = "ปิดแสดงผล PlayerGui ทุกอัน (Enabled=false) + Topbar + CoreGui และย้ำทุก 15 วิ",
                                checked = settings.optHideCoreGuiAndReassert3d,
                                onCheckedChange = { onUpdateResourceOption("hideCoreGuiAndReassert3d", it) },
                                testTag = "toggle_opt_hide_coregui_reassert_3d"
                            )
                            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))
                            ToggleOptionRow(
                                title = "ลดความถี่เช็ก Watchdog (≥ 15 วิ)",
                                subtitle = "ช่วยลดการใช้ CPU เบื้องหลังเมื่อเปิดหลายจอ",
                                checked = settings.optLightWatchdog,
                                onCheckedChange = { onUpdateResourceOption("lightWatchdog", it) },
                                testTag = "toggle_opt_light_watchdog"
                            )
                        }
                    }
                    if (settings.optScaleDisplay || settings.optDisableAnimations || settings.optLockRefreshRate || settings.ultraLowMode) {
                        OutlinedButton(
                            onClick = onResetDisplaySize,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("reset_display_size_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = "คืนค่าขนาดหน้าจอและอนิเมชันเดิม",
                                color = CyanSecondary
                            )
                        }
                    }
                }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
        }
    }

    if (showAddPathDialog) {
        AddCustomFolderDialog(
            onDismiss = { showAddPathDialog = false },
            onConfirm = { path ->
                onAddCustomPath(path)
                showAddPathDialog = false
            }
        )
    }

    if (showLuaPreviewDialog) {
        val previewCode = remember(
            settings.autoLowGraphics,
            settings.autoMuteAudio,
            settings.optDisable3dRender,
            settings.optFpsCapEnabled,
            settings.optFpsCapValue,
            settings.optPotatoMode,
            settings.optPeriodicGc,
            settings.optStripTexturesAndClothing,
            settings.optStripWorldLighting
        ) {
            AutoexecInstaller.buildHeartbeatLuaScript(
                autoLowGraphics = settings.autoLowGraphics,
                autoMuteAudio = settings.autoMuteAudio,
                ultraLowMode = false,
                disable3dRender = settings.optDisable3dRender,
                fpsCapEnabled = settings.optFpsCapEnabled,
                fpsCapValue = settings.optFpsCapValue,
                potatoMode = settings.optPotatoMode,
                periodicGc = settings.optPeriodicGc,
                stripTexturesAndClothing = settings.optStripTexturesAndClothing,
                stripWorldLighting = settings.optStripWorldLighting
            )
        }
        LuaPreviewDialog(
            code = previewCode,
            onDismiss = { showLuaPreviewDialog = false },
            onCopy = onCopyLuaScript
        )
    }
}

@Composable
private fun DimmedWhenLocked(
    locked: Boolean,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (locked) 0.42f else 1f)
    ) {
        content()
        if (locked) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                val dx = change.position.x - down.position.x
                                val dy = change.position.y - down.position.y
                                if (abs(dy) > touchSlop && abs(dy) >= abs(dx)) {
                                    // Let parent LazyColumn handle vertical scrolling undisturbed
                                    break
                                }
                                if (!change.pressed || abs(dx) > touchSlop) {
                                    // Absorb taps and horizontal drags so locked controls/sliders cannot be edited
                                    event.changes.forEach { it.consume() }
                                }
                                if (event.changes.none { it.pressed }) {
                                    break
                                }
                            }
                        }
                    }
            )
        }
    }
}

@Composable
private fun DeviceModeAndSyncCard(
    settings: WatchdogSettings,
    isBusy: Boolean,
    onFollowMasterChange: (Boolean) -> Unit,
    onPullMasterConfig: () -> Unit,
    onSaveSyncConfig: (String, String, String) -> Unit,
    onTestConnection: (String, String) -> Unit
) {
    var passcodeDraft by remember(settings.syncPasscode) { mutableStateOf(settings.syncPasscode) }
    var deviceNameDraft by remember(settings.deviceName) { mutableStateOf(settings.deviceName) }
    val resolvedFirebaseUrl = WatchdogSettings.DEFAULT_FIREBASE_DB_URL
    val hasChanges = passcodeDraft != settings.syncPasscode ||
        deviceNameDraft != settings.deviceName

    SectionCard(
        icon = Icons.Rounded.CloudSync,
        title = "ซิงก์เครื่องฟาร์ม (Cloud Worker)",
        accent = CaramelLight
    ) {
        Text(
            text = "สลับโหมด Master / Cloud ได้ที่ปุ่มมุมขวาบน • ใส่แค่รหัสห้องซิงก์ส่วนตัว",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted
        )

        // Follow Master toggle replaces the redundant Master radio button
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (settings.followMaster) EmeraldContainer.copy(alpha = 0.55f) else SurfaceSlateHigh,
            border = BorderStroke(
                1.dp,
                if (settings.followMaster) EmeraldPrimary.copy(alpha = 0.55f) else OutlineSubtle
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            ToggleOptionRow(
                title = "ตั้งค่าตามเครื่องหลัก (Master)",
                subtitle = if (settings.followMaster) {
                    "โหลดครั้งเดียวตอนเริ่มแอป หรือกดปุ่มดึงด้านล่าง (ประหยัดโควต้า)"
                } else {
                    "ปิดอยู่ • แก้เลขแมพ สคริปต์ และเวลาเองในเครื่องนี้ได้"
                },
                checked = settings.followMaster,
                onCheckedChange = onFollowMasterChange,
                testTag = "follow_master_switch"
            )
        }

        if (settings.followMaster) {
            OutlinedButton(
                onClick = onPullMasterConfig,
                enabled = settings.isSyncConfigured && !isBusy,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("pull_master_config_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudSync,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "บันทึกตั้งค่าตาม Master (ดึง 1 ครั้ง)",
                    color = EmeraldPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        OutlinedTextField(
            value = passcodeDraft,
            onValueChange = { passcodeDraft = it },
            singleLine = true,
            label = { Text("รหัสห้องซิงก์ส่วนตัว (Personal Sync Passcode)") },
            placeholder = { Text("เช่น myfarm_2026") },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sync_passcode_input")
        )

        OutlinedTextField(
            value = deviceNameDraft,
            onValueChange = { deviceNameDraft = it },
            singleLine = true,
            label = { Text("ชื่อเครื่อง (Device Name)") },
            placeholder = { Text("เช่น Cloud-01 หรือ Master-01") },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("device_name_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CaramelPillButton(
                text = if (hasChanges) "บันทึกการตั้งค่า" else "บันทึกแล้ว",
                icon = Icons.Rounded.Save,
                enabled = hasChanges,
                onClick = {
                    onSaveSyncConfig(passcodeDraft, resolvedFirebaseUrl, deviceNameDraft)
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("save_sync_config_button")
            )
            OutlinedButton(
                onClick = {
                    onSaveSyncConfig(passcodeDraft, resolvedFirebaseUrl, deviceNameDraft)
                    onTestConnection(resolvedFirebaseUrl, passcodeDraft)
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.6f)),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("test_firebase_button")
            ) {
                Text(
                    text = "ทดสอบเชื่อมต่อ",
                    color = CyanSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ToggleOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnAccentDark,
                checkedTrackColor = EmeraldPrimary,
                uncheckedThumbColor = TextMuted,
                uncheckedTrackColor = SurfaceSlateHigh
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    accent: Color,
    content: @Composable () -> Unit
) {
    SundaeCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
        }
        content()
    }
}

@Composable
private fun TimerSliderControl(
    label: String,
    value: Int,
    range: IntRange,
    hint: String,
    testTagPrefix: String,
    onValueChange: (Int) -> Unit
) {
    var textInput by remember(value) { mutableStateOf(value.toString()) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            OutlinedTextField(
                value = textInput,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() }.take(3)
                    textInput = filtered
                    filtered.toIntOrNull()?.let { parsed ->
                        if (parsed in range) onValueChange(parsed)
                    }
                },
                singleLine = true,
                suffix = {
                    Text("วิ", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = MonoFontFamily,
                    color = EmeraldPrimary
                ),
                modifier = Modifier
                    .width(96.dp)
                    .testTag("${testTagPrefix}_input")
            )
        }
        Slider(
            value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = EmeraldPrimary,
                activeTrackColor = EmeraldPrimary,
                inactiveTrackColor = SurfaceSlateHigh
            ),
            modifier = Modifier.testTag("${testTagPrefix}_slider")
        )
    }
}

@Composable
private fun CheckMethodOptionRow(
    selected: Boolean,
    title: String,
    subtitle: String,
    tag: String,
    recommended: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) CyanContainer.copy(alpha = 0.75f) else SurfaceSlateHigh.copy(alpha = 0.65f),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) CyanSecondary.copy(alpha = 0.75f) else OutlineSubtle.copy(alpha = 0.4f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(
                    selectedColor = CyanSecondary,
                    unselectedColor = TextMuted
                )
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else TextSecondary
                )
                if (recommended) {
                    Text(
                        text = "แนะนำ • แม่นยำสูงสุด",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldPrimary
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
private fun AutoexecFolderRow(
    folder: AutoexecFolderInfo,
    onRemove: (() -> Unit)?
) {
    val badgeText = when {
        folder.scriptInstalled && folder.customScriptInstalled -> "ครบ + สคริปต์"
        folder.scriptInstalled -> "ติดตั้งแล้ว"
        folder.exists -> "พบโฟลเดอร์"
        else -> "ยังไม่พบ"
    }
    val badgeColor = when {
        folder.scriptInstalled -> EmeraldPrimary
        folder.exists -> CyanSecondary
        else -> TextMuted
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = SurfaceSlateHigh.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, OutlineSubtle.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.executorName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = folder.path,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = badgeColor.copy(alpha = 0.16f)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "ลบโฟลเดอร์",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddCustomFolderDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var path by remember { mutableStateOf("/storage/emulated/0/") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceSlate,
        title = {
            Text(
                text = "เพิ่มโฟลเดอร์ Autoexec เอง",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ระบุ Path เต็มของโฟลเดอร์ Autoexec เช่น /storage/emulated/0/MyExec/Autoexec",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    singleLine = true,
                    label = { Text("Folder Path") },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_folder_path_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(path) },
                enabled = path.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = OnAccentDark
                )
            ) {
                Text("เพิ่มโฟลเดอร์")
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
private fun LuaPreviewDialog(
    code: String,
    onDismiss: () -> Unit,
    onCopy: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceSlate,
        title = {
            Text(
                text = AutoexecInstaller.SCRIPT_FILE_NAME,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily)
            )
        },
        text = {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SurfaceSlateHigh,
                border = BorderStroke(1.dp, OutlineSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
            ) {
                Text(
                    text = code,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    ),
                    color = CyanSecondary,
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onCopy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanSecondary,
                    contentColor = OnAccentDark
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("คัดลอกโค้ด")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("ปิด", color = TextSecondary)
            }
        }
    )
}
