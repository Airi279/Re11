package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Monitor
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CloneAccount
import com.example.data.CloneResourceMetrics
import com.example.data.CloneRuntimeState
import com.example.data.CloneStatus
import com.example.data.RejoinEventLog
import com.example.data.SystemStatsSnapshot
import com.example.data.WatchdogSettings
import com.example.ui.components.CaramelPillButton
import com.example.ui.components.MeltingChocolateDripHeader
import com.example.ui.components.SundaeCard
import com.example.ui.components.ApkInstallerDialog
import com.example.ui.components.VirtualScreenViewerDialog
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CaramelDeep
import com.example.ui.theme.CaramelLight
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.OnAccentDark
import com.example.ui.theme.SurfaceSlate
import com.example.ui.theme.SurfaceSlateHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WaffleBorder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RejoinMonitorScreen(
    accounts: List<CloneAccount>,
    runtimeStates: Map<String, CloneRuntimeState>,
    systemStats: SystemStatsSnapshot,
    cloneMetrics: Map<String, CloneResourceMetrics>,
    manuallyStoppedPackages: Set<String>,
    screenThumbnails: Map<String, Bitmap>,
    thumbnailTimestamps: Map<String, Long>,
    virtualDisplayIds: Map<String, Int>,
    virtualDisplayStatus: String = "",
    settings: WatchdogSettings,
    isWatchdogRunning: Boolean,
    isOpenOnlyRunning: Boolean = false,
    isServerRunning: Boolean,
    isRooted: Boolean?,
    isLaunchingAll: Boolean,
    activeCheckLabel: String,
    activeCheckTimeMs: Long,
    isOverlayShowing: Boolean,
    logs: List<RejoinEventLog>,
    nowMs: Long,
    onToggleWatchdog: () -> Unit,
    onToggleOpenAllNoRejoin: () -> Unit = {},
    onToggleVirtualDisplays: (Boolean) -> Unit = {},
    onRejoinSingle: (String) -> Unit,
    onStopSingle: (String) -> Unit,
    onTileWindows: () -> Unit = {},
    onRefreshRoot: () -> Unit,
    onCaptureThumbnails: () -> Unit = {},
    onAutoScanAddClones: () -> Unit = {},
    isInstallingApk: Boolean = false,
    apkInstallProgress: String? = null,
    onInstallApkUris: (List<Uri>, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onInstallApkUrl: (String, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onFetchVirtualFrame: suspend (String) -> Bitmap? = { null },
    onSendVirtualTap: (String, Float, Float) -> Unit = { _, _, _ -> },
    onSendVirtualSwipe: (String, Float, Float, Float, Float) -> Unit = { _, _, _, _, _ -> },
    onSendVirtualKey: (String, Int) -> Unit = { _, _ -> },
    onSendVirtualText: (String, String) -> Unit = { _, _ -> },
    onBringCloneToMainScreen: (String) -> Unit = {},
    onClearLogs: () -> Unit,
    onGoToAccounts: () -> Unit,
    onGoToSettings: () -> Unit = {},
    modeSwitcher: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val enabledAccounts = remember(accounts) { accounts.filter { it.enabled } }
    val runningCount = remember(enabledAccounts, runtimeStates, manuallyStoppedPackages) {
        enabledAccounts.count { acc ->
            val st = runtimeStates[acc.packageName]?.status
            !manuallyStoppedPackages.contains(acc.packageName) &&
                (st == CloneStatus.IN_GAME || st == CloneStatus.WAITING)
        }
    }
    val stoppedCount = remember(enabledAccounts, runningCount) {
        (enabledAccounts.size - runningCount).coerceAtLeast(0)
    }
    var logsExpanded by remember { mutableStateOf(false) }
    var viewingPackage by remember { mutableStateOf<String?>(null) }
    var showApkInstaller by remember { mutableStateOf(false) }
    var showSamplePreview by remember { mutableStateOf(true) }
    val isSamplePreviewActive = enabledAccounts.isEmpty() && showSamplePreview
    val demoRuntimeStates = remember(isSamplePreviewActive, nowMs / 1000L) {
        if (isSamplePreviewActive) DemoPreviewClones.runtimeStates(nowMs) else emptyMap()
    }
    val demoThumbnails = if (isSamplePreviewActive) rememberDemoThumbnails() else emptyMap()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        val columns = when {
            maxWidth >= 960.dp -> 4
            maxWidth >= 620.dp -> 3
            else -> 2
        }
        val displayAccounts = if (isSamplePreviewActive) DemoPreviewClones.accounts else enabledAccounts
        val indexedAccounts = remember(displayAccounts) {
            displayAccounts.mapIndexed { idx, acc -> idx to acc }
        }
        val rows = remember(indexedAccounts, columns) {
            indexedAccounts.chunked(columns)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 108.dp)
        ) {
            item(key = "header") {
                MeltingChocolateDripHeader(
                    title = "Ice Cream",
                    subtitle = if (isSamplePreviewActive) {
                        "โหมดตัวอย่าง • 4 จอ (ไม่ใช่จอจริง)"
                    } else {
                        "ทั้งหมด ${enabledAccounts.size} • ทำงาน $runningCount • หยุด $stoppedCount"
                    },
                    trailing = modeSwitcher
                )
            }

            // Compact System Summary Banner (matches reference top stats panel)
            item(key = "system_summary") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    SundaeCard {
                        val cpuText = systemStats.cpuPercent?.let { "$it%" } ?: "--%"
                        val ramPctText = systemStats.ramPercent?.let { "$it%" } ?: "--%"
                        val ramFreeText = systemStats.ramFreeMb?.let { "$it MB" } ?: "-- MB"
                        val tempText = systemStats.tempCelsius?.let {
                            String.format(Locale.US, "%.1f °C", it)
                        } ?: "-- °C"
                        val coresRange = "0-${(systemStats.cpuCores - 1).coerceAtLeast(0)}"

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SummaryMetricText("ทั้งหมด", "${enabledAccounts.size}", TextPrimary)
                                SummaryMetricText("ทำงาน", "$runningCount", EmeraldPrimary)
                                SummaryMetricText("หยุด", "$stoppedCount", if (stoppedCount > 0) CrimsonError else TextSecondary)
                                SummaryMetricText("CPU", cpuText, CaramelLight)
                                SummaryMetricText("Cores", coresRange, TextSecondary)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SummaryMetricText("RAM", ramPctText, CaramelLight)
                                SummaryMetricText("ว่าง", ramFreeText, TextPrimary)
                                SummaryMetricText("อุณหภูมิ", tempText, TextSecondary)
                                SummaryMetricText(
                                    "Overlay",
                                    if (isOverlayShowing) "เปิด" else "พร้อม",
                                    if (isOverlayShowing) EmeraldPrimary else TextSecondary
                                )
                            }
                        }

                        // Compact Server & Root chips + Refresh
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MiniStatusChip(
                                icon = Icons.Rounded.Dns,
                                label = stringResource(if (isServerRunning) R.string.server_online else R.string.server_offline),
                                accentColor = if (isServerRunning) EmeraldPrimary else CrimsonError,
                                containerColor = if (isServerRunning) EmeraldContainer else CrimsonContainer,
                                modifier = Modifier.weight(1f)
                            )
                            MiniStatusChip(
                                icon = Icons.Rounded.Security,
                                label = when (isRooted) {
                                    true -> stringResource(R.string.root_granted)
                                    false -> stringResource(R.string.root_denied)
                                    null -> "กำลังตรวจ..."
                                },
                                accentColor = when (isRooted) {
                                    true -> EmeraldPrimary
                                    false -> AmberWarning
                                    null -> TextSecondary
                                },
                                containerColor = when (isRooted) {
                                    true -> EmeraldContainer
                                    false -> AmberContainer
                                    null -> SurfaceSlateHigh
                                },
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onRefreshRoot,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("refresh_root_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "รีเฟรชสถานะ",
                                    tint = CaramelLight,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Active watchdog check banner when running
                        if (isWatchdogRunning || isLaunchingAll) {
                            val clockStr = remember(activeCheckTimeMs) {
                                if (activeCheckTimeMs > 0L) {
                                    SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                                        .format(Date(activeCheckTimeMs))
                                } else {
                                    "--:--:--"
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = BgObsidian.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WifiTethering,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = activeCheckLabel.ifBlank { "กำลังเฝ้าดูตัวโคลน..." },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = clockStr,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = EmeraldPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Compact Pill Toolbar Row (Start/Stop, ตั้งค่ารวม, จัดเรียง, เพิ่มจอ, จับภาพ)
            item(key = "toolbar_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ToolbarPillButton(
                        text = if (isWatchdogRunning) "Stop เฝ้าดู" else stringResource(R.string.action_start_short),
                        icon = if (isWatchdogRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        containerColor = if (isWatchdogRunning) CrimsonError else CaramelLight,
                        contentColor = if (isWatchdogRunning) Color.White else OnAccentDark,
                        borderColor = Color.Transparent,
                        onClick = onToggleWatchdog,
                        modifier = Modifier.testTag("toggle_watchdog_button")
                    )
                    ToolbarPillButton(
                        text = if (isOpenOnlyRunning) "ปิดทุกจอ" else "เปิดจอ (ไม่รีจอย)",
                        icon = if (isOpenOnlyRunning) Icons.Rounded.Stop else Icons.Rounded.Visibility,
                        containerColor = if (isOpenOnlyRunning) CrimsonError else SurfaceSlateHigh,
                        contentColor = if (isOpenOnlyRunning) Color.White else EmeraldPrimary,
                        borderColor = if (isOpenOnlyRunning) Color.Transparent else EmeraldPrimary.copy(alpha = 0.5f),
                        onClick = onToggleOpenAllNoRejoin,
                        modifier = Modifier.testTag("toggle_open_only_button")
                    )
                    ToolbarPillButton(
                        text = if (settings.useVirtualDisplays) "Virtual: ON" else "Virtual: OFF",
                        icon = Icons.Rounded.Monitor,
                        containerColor = if (settings.useVirtualDisplays) EmeraldContainer else SurfaceSlateHigh,
                        contentColor = if (settings.useVirtualDisplays) EmeraldPrimary else TextSecondary,
                        borderColor = if (settings.useVirtualDisplays) EmeraldPrimary.copy(alpha = 0.5f) else WaffleBorder.copy(alpha = 0.35f),
                        onClick = { onToggleVirtualDisplays(!settings.useVirtualDisplays) }
                    )
                    ToolbarPillButton(
                        text = "ตั้งค่ารวม",
                        icon = Icons.Outlined.Settings,
                        containerColor = SurfaceSlateHigh,
                        contentColor = TextPrimary,
                        borderColor = WaffleBorder.copy(alpha = 0.35f),
                        onClick = onGoToSettings
                    )
                    if (enabledAccounts.isNotEmpty() && isRooted != false && !settings.useVirtualDisplays) {
                        ToolbarPillButton(
                            text = "จัดเรียงจอ",
                            icon = Icons.Rounded.GridView,
                            containerColor = SurfaceSlateHigh,
                            contentColor = CaramelLight,
                            borderColor = WaffleBorder.copy(alpha = 0.35f),
                            onClick = onTileWindows,
                            modifier = Modifier.testTag("tile_windows_now_button")
                        )
                    }
                    ToolbarPillButton(
                        text = "สแกนเพิ่มจอ",
                        icon = Icons.Rounded.Add,
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldPrimary,
                        borderColor = EmeraldPrimary.copy(alpha = 0.45f),
                        onClick = onAutoScanAddClones,
                        modifier = Modifier.testTag("go_to_accounts_button")
                    )
                    ToolbarPillButton(
                        text = if (isInstallingApk) "กำลังติดตั้ง..." else "ติดตั้งตัวโคลน",
                        icon = Icons.Outlined.CloudDownload,
                        containerColor = SurfaceSlateHigh,
                        contentColor = EmeraldPrimary,
                        borderColor = EmeraldPrimary.copy(alpha = 0.45f),
                        onClick = { showApkInstaller = true },
                        modifier = Modifier.testTag("open_apk_installer_button")
                    )
                }
            }

            if (settings.useVirtualDisplays && virtualDisplayStatus.isNotBlank()) {
                val isVdOk = virtualDisplayStatus.contains("พร้อมใช้งาน")
                val accent = if (isVdOk) EmeraldPrimary else CrimsonError
                val bg = if (isVdOk) EmeraldContainer else CrimsonContainer
                item(key = "vd_status_banner") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = bg,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.48f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Monitor,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = virtualDisplayStatus,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                ),
                                color = if (isVdOk) accent else TextPrimary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (!isVdOk) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = BgObsidian.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { onToggleVirtualDisplays(false) }
                                        .testTag("switch_virtual_off_button")
                                ) {
                                    Text(
                                        text = "ปิด Virtual",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (enabledAccounts.isEmpty() && !isSamplePreviewActive) {
                item(key = "empty_clones") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        SundaeCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ManageAccounts,
                                    contentDescription = null,
                                    tint = CaramelLight,
                                    modifier = Modifier.size(38.dp)
                                )
                                Text(
                                    text = stringResource(R.string.monitor_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = stringResource(R.string.monitor_empty_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                CaramelPillButton(
                                    text = stringResource(R.string.tab_accounts),
                                    onClick = onGoToAccounts,
                                    icon = Icons.Outlined.ManageAccounts,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = SurfaceSlateHigh,
                                    border = BorderStroke(1.dp, WaffleBorder.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clickable { showSamplePreview = true }
                                        .testTag("show_demo_preview_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Visibility,
                                            contentDescription = null,
                                            tint = CaramelLight,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "ดูตัวอย่างจอโคลน",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = CaramelLight
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (isSamplePreviewActive) {
                    item(key = "demo_preview_banner") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AmberContainer,
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Visibility,
                                    contentDescription = null,
                                    tint = AmberWarning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "โหมดตัวอย่าง (ไม่ใช่จอจริง)",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = AmberWarning,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "แตะที่การ์ดเพื่อดูหน้าต่างจอลอยจำลอง • ไม่มีผลกับบัญชีจริง",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = TextPrimary.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = BgObsidian.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable {
                                            showSamplePreview = false
                                            if (viewingPackage?.let { DemoPreviewClones.isDemoPackage(it) } == true) {
                                                viewingPackage = null
                                            }
                                        }
                                        .testTag("hide_demo_preview_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VisibilityOff,
                                            contentDescription = "ปิดตัวอย่าง",
                                            tint = AmberWarning,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "ปิดตัวอย่าง",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = AmberWarning,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Multi-session grid rows
                items(
                    items = rows,
                    key = { row -> row.joinToString("_") { it.second.packageName } }
                ) { rowItems ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { (idx, account) ->
                            val isDemo = isSamplePreviewActive && DemoPreviewClones.isDemoPackage(account.packageName)
                            SessionGridCard(
                                slotIndex = idx,
                                account = account,
                                state = if (isDemo) demoRuntimeStates[account.packageName] else runtimeStates[account.packageName],
                                metrics = if (isDemo) DemoPreviewClones.metrics[account.packageName] else cloneMetrics[account.packageName],
                                virtualDisplayId = if (isDemo) DemoPreviewClones.virtualDisplayIds[account.packageName] else virtualDisplayIds[account.packageName],
                                isManuallyStopped = if (isDemo) false else manuallyStoppedPackages.contains(account.packageName),
                                thumbnail = if (isDemo) demoThumbnails[account.packageName] else screenThumbnails[account.packageName],
                                thumbnailCapturedMs = if (isDemo) nowMs - 2_000L else (thumbnailTimestamps[account.packageName] ?: 0L),
                                nowMs = nowMs,
                                onOpenViewer = { viewingPackage = account.packageName },
                                onStop = { if (!isDemo) onStopSingle(account.packageName) },
                                onRejoin = { if (!isDemo) onRejoinSingle(account.packageName) },
                                onTileWindows = { if (!isDemo) onTileWindows() },
                                onGoToAccounts = onGoToAccounts,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(columns - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Compact meta info line
            item(key = "meta_line") {
                Text(
                    text = "เช็กทุก ${settings.checkIntervalSec}วิ • หลุดเกิน ${settings.disconnectTimeoutSec}วิ • หน่วงเปิด ${settings.launchDelaySec}วิ",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // Collapsible Recent Event Logs Card
            item(key = "logs_card") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    SundaeCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { logsExpanded = !logsExpanded },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "บันทึกการทำงานล่าสุด (${logs.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onClearLogs,
                                enabled = logs.isNotEmpty(),
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("clear_logs_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteSweep,
                                    contentDescription = "ล้างบันทึก",
                                    tint = if (logs.isNotEmpty()) CaramelLight else TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Icon(
                                imageVector = if (logsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = TextSecondary
                            )
                        }

                        if (logsExpanded) {
                            if (logs.isEmpty()) {
                                Text(
                                    text = "ยังไม่มีประวัติเหตุการณ์",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            } else {
                                val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    logs.take(15).forEach { log ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(BgObsidian.copy(alpha = 0.55f))
                                                .padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = fmt.format(Date(log.timestampMs)),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                color = if (log.isError) CrimsonError else CaramelLight
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = log.packageName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = log.message,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (log.isError) CrimsonError else TextPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val activeViewingAccount = viewingPackage?.let { pkg ->
        enabledAccounts.firstOrNull { it.packageName == pkg }
            ?: if (isSamplePreviewActive) DemoPreviewClones.accounts.firstOrNull { it.packageName == pkg } else null
    }
    if (activeViewingAccount != null) {
        val pkg = activeViewingAccount.packageName
        val isDemo = DemoPreviewClones.isDemoPackage(pkg)
        val rt = if (isDemo) demoRuntimeStates[pkg] else runtimeStates[pkg]
        val baseTitle = rt?.onlineUsername?.takeIf { it.isNotBlank() }
            ?: activeViewingAccount.robloxUsername.takeIf { it.isNotBlank() }
            ?: activeViewingAccount.displayLabel
        val title = if (isDemo) "[ตัวอย่าง] $baseTitle" else baseTitle
        VirtualScreenViewerDialog(
            account = activeViewingAccount,
            displayTitle = title,
            // Pass null for demo slots so VirtualDisplayManager.activeViewerPackage and TCP polling stay untouched.
            virtualDisplayId = if (isDemo) null else virtualDisplayIds[pkg],
            allVirtualDisplayPackages = if (isDemo) emptyList() else virtualDisplayIds.filterValues { it > 0 }.keys.toList(),
            fallbackThumbnail = if (isDemo) demoThumbnails[pkg] else screenThumbnails[pkg],
            metrics = if (isDemo) DemoPreviewClones.metrics[pkg] else cloneMetrics[pkg],
            onFetchFrame = if (isDemo) ({ null }) else onFetchVirtualFrame,
            onTap = { nx, ny -> if (!isDemo) onSendVirtualTap(pkg, nx, ny) },
            onSwipe = { x1, y1, x2, y2 -> if (!isDemo) onSendVirtualSwipe(pkg, x1, y1, x2, y2) },
            onSendKey = { kc -> if (!isDemo) onSendVirtualKey(pkg, kc) },
            onSendText = { txt -> if (!isDemo) onSendVirtualText(pkg, txt) },
            onBringToMainScreen = { if (!isDemo) onBringCloneToMainScreen(pkg) },
            onStop = { if (!isDemo) onStopSingle(pkg) },
            onRejoin = { if (!isDemo) onRejoinSingle(pkg) },
            onDismiss = { viewingPackage = null }
        )
    }

    if (showApkInstaller) {
        ApkInstallerDialog(
            isInstalling = isInstallingApk,
            progressText = apkInstallProgress,
            onInstallFromUris = onInstallApkUris,
            onInstallFromUrl = onInstallApkUrl,
            onDismiss = { showApkInstaller = false }
        )
    }
}

@Composable
private fun SummaryMetricText(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            ),
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
private fun MiniStatusChip(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ToolbarPillButton(
    text: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(38.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = if (borderColor.alpha > 0f) BorderStroke(1.dp, borderColor) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SessionGridCard(
    slotIndex: Int,
    account: CloneAccount,
    state: CloneRuntimeState?,
    metrics: CloneResourceMetrics?,
    virtualDisplayId: Int?,
    isManuallyStopped: Boolean,
    thumbnail: Bitmap?,
    thumbnailCapturedMs: Long,
    nowMs: Long,
    onOpenViewer: () -> Unit,
    onStop: () -> Unit,
    onRejoin: () -> Unit,
    onTileWindows: () -> Unit,
    onGoToAccounts: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rawStatus = state?.status ?: CloneStatus.DISCONNECTED
    val isActive = !isManuallyStopped && (rawStatus == CloneStatus.IN_GAME || rawStatus == CloneStatus.WAITING)

    val (shortTag, bannerText, accentColor, bannerBg) = when {
        isManuallyStopped -> Quad("STOPPED", "หยุดชั่วคราว (Manual Stop)", TextSecondary, BgObsidian.copy(alpha = 0.7f))
        rawStatus == CloneStatus.IN_GAME -> Quad("RUNNING", "อยู่ในเกม • จอ Session พร้อม", EmeraldPrimary, EmeraldContainer)
        rawStatus == CloneStatus.WAITING -> Quad("WAITING", "กำลังเปิด • รอสัญญาณเกม", AmberWarning, AmberContainer)
        rawStatus == CloneStatus.NEED_VERIFY -> Quad("VERIFY", "ติดยืนยันตัวตน • รอสลับไอดี", CrimsonError, CrimsonContainer)
        else -> Quad("STOPPED", "หลุดจากเกม / หยุดทำงาน", CrimsonError, CrimsonContainer)
    }

    val titleName = state?.onlineUsername?.takeIf { it.isNotBlank() }
        ?: account.robloxUsername.takeIf { it.isNotBlank() }
        ?: account.displayLabel

    val idLine = state?.onlineUserId?.takeIf { it.isNotBlank() }
        ?: account.robloxUserId.takeIf { it.isNotBlank() }
        ?: state?.activePlaceId?.takeIf { it.isNotBlank() }?.let { "Place $it" }
        ?: account.placeId.takeIf { it.isNotBlank() }?.let { "Place $it" }
        ?: account.packageName.substringAfterLast('.')

    val refMs = when {
        (state?.lastHeartbeatMs ?: 0L) > 0L -> state!!.lastHeartbeatMs
        (state?.lastLaunchMs ?: 0L) > 0L -> state!!.lastLaunchMs
        else -> 0L
    }
    val elapsedSec = if (refMs > 0L) ((nowMs - refMs).coerceAtLeast(0L) / 1000L) else null
    val slotLabel = if (virtualDisplayId != null && virtualDisplayId > 0) "D$virtualDisplayId" else "S${slotIndex + 1}"
    val slotMeta = "$slotLabel • ${elapsedSec?.let { "${it}s" } ?: "-"}"
    val cpuLine = "CPU ${metrics?.cpuPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--%"}"
    val ramLine = "RAM ${metrics?.ramMb?.let { "$it MB" } ?: "-- MB"}"

    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = SurfaceSlate,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.42f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // 1) Top Row: Clone name • STATUS + overflow menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Text(
                        text = "$titleName • $shortTag",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp
                        ),
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceSlateHigh,
                        modifier = Modifier
                            .size(28.dp)
                            .clickable { menuExpanded = true }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "เมนูจอนี้",
                                tint = TextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = SurfaceSlateHigh
                    ) {
                        DropdownMenuItem(
                            text = { Text("Rejoin / เปิดจอนี้", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Refresh, null, tint = CaramelLight) },
                            onClick = {
                                menuExpanded = false
                                onRejoin()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("หยุดจอนี้ (Stop)", color = CrimsonError) },
                            leadingIcon = { Icon(Icons.Rounded.Stop, null, tint = CrimsonError) },
                            onClick = {
                                menuExpanded = false
                                onStop()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("จัดเรียงหน้าต่าง (Tile)", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.GridView, null, tint = CaramelLight) },
                            onClick = {
                                menuExpanded = false
                                onTileWindows()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("จัดการบัญชี", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Outlined.ManageAccounts, null, tint = TextSecondary) },
                            onClick = {
                                menuExpanded = false
                                onGoToAccounts()
                            }
                        )
                    }
                }
            }

            // 2) Inner status strip pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = bannerBg,
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = bannerText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // 3) 16:9 Screen preview area (tap to open interactive Virtual Display viewer!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0A0604))
                    .clickable(onClick = onOpenViewer),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnail != null && !thumbnail.isRecycled) {
                    Image(
                        bitmap = thumbnail.asImageBitmap(),
                        contentDescription = titleName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (thumbnailCapturedMs > 0L) {
                        val ageSec = ((nowMs - thumbnailCapturedMs).coerceAtLeast(0L) / 1000L)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${ageSec}s",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp
                                ),
                                color = Color.White
                            )
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Monitor,
                            contentDescription = null,
                            tint = accentColor.copy(alpha = 0.55f),
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = account.packageName.substringAfterLast('.'),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.5.sp
                            ),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isActive) "รอจับภาพจอลอย..." else "ไม่ได้เปิดจอ",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = TextMuted,
                            maxLines = 1
                        )
                    }
                }
            }

            // 4) Compact 4-line metrics block
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = idLine,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = slotMeta,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    ),
                    color = TextSecondary,
                    maxLines = 1
                )
                Text(
                    text = cpuLine,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    ),
                    color = CaramelLight,
                    maxLines = 1
                )
                Text(
                    text = ramLine,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    ),
                    color = TextSecondary,
                    maxLines = 1
                )
            }

            // 5) Bottom action row: Stop (or Start) + Rejoin
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isActive) SurfaceSlateHigh else EmeraldContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isActive) WaffleBorder.copy(alpha = 0.4f) else EmeraldPrimary.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .height(34.dp)
                        .weight(1f)
                        .clickable { if (isActive) onStop() else onRejoin() }
                        .testTag("stop_single_${account.packageName}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isActive) "Stop" else "Start",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = if (isActive) TextPrimary else EmeraldPrimary,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CaramelDeep,
                    modifier = Modifier
                        .height(34.dp)
                        .weight(1f)
                        .clickable(onClick = onRejoin)
                        .testTag("rejoin_single_${account.packageName}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Rejoin",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = OnAccentDark,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
