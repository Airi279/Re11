package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CloneAccount
import com.example.data.CloneRuntimeState
import com.example.data.CloneStatus
import com.example.data.RejoinEventLog
import com.example.data.WatchdogSettings
import com.example.ui.components.CaramelPillButton
import com.example.ui.components.MeltingChocolateDripHeader
import com.example.ui.components.SundaeCard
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
    settings: WatchdogSettings,
    isWatchdogRunning: Boolean,
    isServerRunning: Boolean,
    isRooted: Boolean?,
    isLaunchingAll: Boolean,
    activeCheckLabel: String,
    activeCheckTimeMs: Long,
    isOverlayShowing: Boolean,
    logs: List<RejoinEventLog>,
    nowMs: Long,
    onToggleWatchdog: () -> Unit,
    onRejoinSingle: (String) -> Unit,
    onSendKeyLink: (String) -> Unit = {},
    onCopyKeyLink: (String) -> Unit = {},
    onTileWindows: () -> Unit = {},
    onRefreshRoot: () -> Unit,
    onClearLogs: () -> Unit,
    onGoToAccounts: () -> Unit,
    modeSwitcher: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val enabledAccounts = remember(accounts) { accounts.filter { it.enabled } }
    val inGameCount = remember(enabledAccounts, runtimeStates) {
        enabledAccounts.count { runtimeStates[it.packageName]?.status == CloneStatus.IN_GAME }
    }
    val waitingCount = remember(enabledAccounts, runtimeStates) {
        enabledAccounts.count {
            val st = runtimeStates[it.packageName]?.status
            st == CloneStatus.WAITING || st == CloneStatus.KEY_REQUIRED
        }
    }
    val disconnectedCount = remember(enabledAccounts, runtimeStates) {
        enabledAccounts.count {
            val st = runtimeStates[it.packageName]?.status ?: CloneStatus.DISCONNECTED
            st == CloneStatus.DISCONNECTED || st == CloneStatus.NEED_VERIFY
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 104.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "header") {
            MeltingChocolateDripHeader(
                title = stringResource(R.string.app_name),
                subtitle = "Cloud Worker • เฝ้าดูจอเครื่องนี้",
                trailing = modeSwitcher
            )
        }

        item(key = "top_status_card") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                SundaeCard {
                    // Server & Root status chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatusChip(
                            icon = Icons.Rounded.Dns,
                            label = stringResource(R.string.server_label),
                            value = stringResource(
                                if (isServerRunning) R.string.server_online else R.string.server_offline
                            ),
                            accentColor = if (isServerRunning) EmeraldPrimary else CrimsonError,
                            containerColor = if (isServerRunning) EmeraldContainer else CrimsonContainer,
                            modifier = Modifier.weight(1f)
                        )
                        StatusChip(
                            icon = Icons.Rounded.Security,
                            label = stringResource(R.string.root_label),
                            value = when (isRooted) {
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
                            modifier = Modifier.testTag("refresh_root_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "รีเฟรชสถานะ Root",
                                tint = CaramelLight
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
                            shape = RoundedCornerShape(14.dp),
                            color = SurfaceSlateHigh,
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiTethering,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(18.dp)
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
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldPrimary
                                )
                            }
                        }
                    }

                    // Quick count badges
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CountPill(
                            count = inGameCount,
                            label = stringResource(R.string.status_in_game),
                            dotColor = EmeraldPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        CountPill(
                            count = waitingCount,
                            label = "Launching",
                            dotColor = AmberWarning,
                            modifier = Modifier.weight(1f)
                        )
                        CountPill(
                            count = disconnectedCount,
                            label = stringResource(R.string.status_disconnected),
                            dotColor = CrimsonError,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Primary Start / Stop Pill Button (auto-launch + auto-tile happen on Start)
                    CaramelPillButton(
                        text = if (isWatchdogRunning) {
                            stringResource(R.string.btn_stop_watchdog)
                        } else {
                            stringResource(R.string.action_start_short)
                        },
                        onClick = onToggleWatchdog,
                        icon = if (isWatchdogRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        gradientColors = if (isWatchdogRunning) {
                            listOf(CrimsonError, Color(0xFFD94662))
                        } else {
                            listOf(CaramelLight, CaramelDeep)
                        },
                        contentColor = if (isWatchdogRunning) Color.White else OnAccentDark,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("toggle_watchdog_button")
                    )

                    // Compact action row for manual window tiling
                    if (enabledAccounts.isNotEmpty() && isRooted != false) {
                        FilledTonalButton(
                            onClick = onTileWindows,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = SurfaceSlateHigh,
                                contentColor = CaramelLight
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .testTag("tile_windows_now_button")
                        ) {
                            Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("จัดเรียงหน้าต่างใหม่ (Tile)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    // Compact meta info line
                    Text(
                        text = "เช็กทุก ${settings.checkIntervalSec}วิ • หลุดเกิน ${settings.disconnectTimeoutSec}วิ • หน่วงเปิด ${settings.launchDelaySec}วิ • Overlay ${if (isOverlayShowing) "เปิด" else "พร้อม"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Section title for live clones
        item(key = "clones_header") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
            ) {
                Text(
                    text = "สถานะตัวโคลน (${enabledAccounts.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            }
        }

        if (enabledAccounts.isEmpty()) {
            item(key = "empty_clones") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    SundaeCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ManageAccounts,
                                contentDescription = null,
                                tint = CaramelLight,
                                modifier = Modifier.size(36.dp)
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("go_to_accounts_button")
                            )
                        }
                    }
                }
            }
        } else {
            items(enabledAccounts, key = { it.packageName }) { account ->
                val state = runtimeStates[account.packageName]
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                ) {
                    CloneLiveStatusCard(
                        account = account,
                        state = state,
                        nowMs = nowMs,
                        onRejoin = { onRejoinSingle(account.packageName) },
                        onSendKeyLink = { onSendKeyLink(account.packageName) },
                        onCopyKeyLink = { onCopyKeyLink(account.packageName) }
                    )
                }
            }
        }

        // Recent Event Logs Card
        item(key = "logs_card") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                SundaeCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "บันทึกการทำงานล่าสุด (${logs.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        IconButton(
                            onClick = onClearLogs,
                            enabled = logs.isNotEmpty(),
                            modifier = Modifier.testTag("clear_logs_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = "ล้างบันทึก",
                                tint = if (logs.isNotEmpty()) CaramelLight else TextMuted
                            )
                        }
                    }

                    if (logs.isEmpty()) {
                        Text(
                            text = "ยังไม่มีประวัติเหตุการณ์",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    } else {
                        val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            logs.take(12).forEach { log ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(BgObsidian.copy(alpha = 0.55f))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = fmt.format(Date(log.timestampMs)),
                                        style = MaterialTheme.typography.labelSmall,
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

@Composable
private fun StatusChip(
    icon: ImageVector,
    label: String,
    value: String,
    accentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = accentColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun CountPill(
    count: Int,
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = BgObsidian.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, WaffleBorder.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "$count $label",
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CloneLiveStatusCard(
    account: CloneAccount,
    state: CloneRuntimeState?,
    nowMs: Long,
    onRejoin: () -> Unit,
    onSendKeyLink: () -> Unit,
    onCopyKeyLink: () -> Unit
) {
    val status = state?.status ?: CloneStatus.DISCONNECTED
    val (statusLabel, statusColor, badgeBg) = when (status) {
        CloneStatus.IN_GAME -> Triple(
            stringResource(R.string.status_in_game),
            EmeraldPrimary,
            EmeraldContainer
        )
        CloneStatus.WAITING -> Triple(
            stringResource(R.string.status_waiting),
            AmberWarning,
            AmberContainer
        )
        CloneStatus.KEY_REQUIRED -> Triple(
            "ติดคีย์ตัวรัน (รอใส่คีย์)",
            AmberWarning,
            AmberContainer
        )
        CloneStatus.NEED_VERIFY -> Triple(
            "ติดยืนยันตัวตน",
            CrimsonError,
            CrimsonContainer
        )
        CloneStatus.DISCONNECTED -> Triple(
            stringResource(R.string.status_disconnected),
            CrimsonError,
            CrimsonContainer
        )
    }

    val onlineName = state?.onlineUsername?.takeIf { it.isNotBlank() }
        ?: account.robloxUsername.takeIf { it.isNotBlank() }
        ?: account.displayLabel
    val placeId = state?.activePlaceId?.takeIf { it.isNotBlank() }
        ?: account.placeId.takeIf { it.isNotBlank() }
        ?: "-"
    val lastSignalText = formatLastSignal(state?.lastHeartbeatMs ?: 0L, state?.lastLaunchMs ?: 0L, nowMs)

    SundaeCard(
        borderColor = statusColor.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = onlineName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = account.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = badgeBg,
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Place ID: $placeId",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "สัญญาณล่าสุด: $lastSignalText" +
                        if ((state?.rejoinCount ?: 0) > 0) " • รีจอย ${state?.rejoinCount} ครั้ง" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            CaramelPillButton(
                text = stringResource(R.string.btn_rejoin_now),
                onClick = onRejoin,
                icon = Icons.Rounded.Refresh,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("rejoin_single_${account.packageName}")
            )
        }

        if (status == CloneStatus.KEY_REQUIRED) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onCopyKeyLink,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = SurfaceSlateHigh,
                        contentColor = CaramelLight
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("copy_key_link_${account.packageName}")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("คัดลอกลิงก์คีย์", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = onSendKeyLink,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = AmberContainer,
                        contentColor = AmberWarning
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("send_key_link_${account.packageName}")
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ส่งให้ Master", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private fun formatLastSignal(lastHeartbeatMs: Long, lastLaunchMs: Long, nowMs: Long): String {
    val refMs = if (lastHeartbeatMs > 0L) lastHeartbeatMs else lastLaunchMs
    if (refMs <= 0L) return "ยังไม่มีสัญญาณ"
    val diffSec = ((nowMs - refMs).coerceAtLeast(0L)) / 1000L
    return when {
        diffSec < 60L -> "${diffSec} วินาทีที่แล้ว"
        diffSec < 3600L -> "${diffSec / 60L} นาทีที่แล้ว"
        else -> "${diffSec / 3600L} ชั่วโมงที่แล้ว"
    }
}
