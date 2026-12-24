package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CloneStatus
import com.example.data.KeyRequest
import com.example.data.VaultAccountEntry
import com.example.data.VaultCategory
import com.example.data.WatchdogSettings
import com.example.data.WorkerSlotState
import com.example.data.WorkerStatusSnapshot
import com.example.ui.components.CaramelPillButton
import com.example.ui.components.MeltingChocolateDripHeader
import com.example.ui.components.SundaeCard
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CaramelLight
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.OnAccentDark
import com.example.ui.theme.SurfaceSlateHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WaffleBorder

/**
 * Home dashboard shown when DeviceMode == MASTER.
 * Displays total live farming slots, per-cloud-worker Free/Active counts,
 * one-tap Deploy to Free Slot from READY stock, and Remote Logout on active slots.
 */
@Composable
fun MasterDashboardScreen(
    settings: WatchdogSettings,
    workers: List<WorkerStatusSnapshot>,
    vaultEntries: List<VaultAccountEntry>,
    keyRequests: List<KeyRequest> = emptyList(),
    syncStatusText: String,
    nowMs: Long,
    isBusy: Boolean,
    modeSwitcher: @Composable () -> Unit,
    onSyncNow: () -> Unit,
    onDeployAllFreeSlots: () -> Unit,
    onDeployEntry: (VaultAccountEntry, String?) -> Unit,
    onRemoteLogoutSlot: (String, String, String) -> Unit,
    onRemoteStartAll: (String, String) -> Unit,
    onRemoteStopAll: (String, String) -> Unit,
    onDeleteWorker: (String, String) -> Unit = { _, _ -> },
    onFulfillWorkerRequest: (WorkerStatusSnapshot) -> Unit,
    onSendKeyReply: (KeyRequest, String) -> Unit = { _, _ -> },
    onCopyKeyLink: (String) -> Unit = {},
    onKeyLinkOpenError: (String) -> Unit = {},
    onDismissKeyRequest: (KeyRequest) -> Unit = {},
    onAutoSendChange: (Boolean) -> Unit,
    onGoToSettings: () -> Unit,
    onGoToVault: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val farmingEntries = remember(vaultEntries) {
        vaultEntries.filter { it.category == VaultCategory.FARMING }
    }
    val readyEntries = remember(vaultEntries) {
        vaultEntries.filter { it.category == VaultCategory.READY }
    }
    val verifyEntries = remember(vaultEntries) {
        vaultEntries.filter { it.category == VaultCategory.NEED_VERIFY }
    }
    val invalidEntries = remember(vaultEntries) {
        vaultEntries.filter { it.category == VaultCategory.INVALID }
    }
    val onlineWorkers = remember(workers, nowMs) {
        workers.filter { (nowMs - it.updatedAtMs) < 5 * 60_000L }
    }
    val offlineWorkers = remember(workers, nowMs) {
        workers.filterNot { (nowMs - it.updatedAtMs) < 5 * 60_000L }
    }
    val totalActiveSlots = remember(onlineWorkers, farmingEntries) {
        val workerActive = onlineWorkers.sumOf { it.activeSlots }
        if (onlineWorkers.isNotEmpty()) workerActive else farmingEntries.size
    }
    val totalFreeSlots = remember(onlineWorkers) { onlineWorkers.sumOf { it.freeSlots } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 104.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "master_header") {
            MeltingChocolateDripHeader(
                title = "ภาพรวมคลาวด์",
                subtitle = "Master • คุมฟาร์มระยะไกล",
                trailing = modeSwitcher
            )
        }

        // Setup prompt if sync passcode or URL missing
        if (!settings.isSyncConfigured) {
            item(key = "sync_setup_banner") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    SundaeCard(borderColor = AmberWarning.copy(alpha = 0.5f)) {
                        Text(
                            text = "ยังไม่ได้ตั้งค่าห้องซิงก์ Firebase",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = AmberWarning
                        )
                        Text(
                            text = "กรุณาใส่รหัสห้องซิงก์ส่วนตัวในหน้าตั้งค่ารีโมต เพื่อดูจอว่างและสั่งงานเครื่องคลาวด์",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        CaramelPillButton(
                            text = "ไปหน้าตั้งค่ารีโมต",
                            icon = Icons.Outlined.Settings,
                            onClick = onGoToSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("master_go_settings_button")
                        )
                    }
                }
            }
        }

        // Hero Summary Card
        item(key = "master_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                SundaeCard(borderColor = EmeraldPrimary.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "กำลังฟาร์มอยู่ทั้งหมด $totalActiveSlots จอ",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = EmeraldPrimary
                            )
                            Text(
                                text = buildString {
                                    append("จอว่างออนไลน์ $totalFreeSlots จอ • ออนไลน์ ${onlineWorkers.size} เครื่อง")
                                    if (offlineWorkers.isNotEmpty()) {
                                        append(" (เก่า/ออฟไลน์ ${offlineWorkers.size})")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = CyanSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (syncStatusText.isNotBlank()) {
                                Text(
                                    text = syncStatusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = onSyncNow,
                            enabled = settings.isSyncConfigured && !isBusy,
                            modifier = Modifier.testTag("master_sync_now_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudSync,
                                contentDescription = "ซิงก์ข้อมูลล่าสุด",
                                tint = CaramelLight
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onGoToVault),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "สถานะคุกกี้ (รวม ${vaultEntries.size} ใบ)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MasterMetricPill(
                                label = "พร้อมส่ง",
                                value = "${readyEntries.size}",
                                accent = EmeraldPrimary,
                                bg = EmeraldContainer,
                                modifier = Modifier.weight(1f)
                            )
                            MasterMetricPill(
                                label = "ใช้อยู่",
                                value = "${farmingEntries.size}",
                                accent = CyanSecondary,
                                bg = CyanContainer,
                                modifier = Modifier.weight(1f)
                            )
                            MasterMetricPill(
                                label = "ติดยืนยัน",
                                value = "${verifyEntries.size}",
                                accent = AmberWarning,
                                bg = AmberContainer,
                                modifier = Modifier.weight(1f)
                            )
                            MasterMetricPill(
                                label = "เสีย",
                                value = "${invalidEntries.size}",
                                accent = CrimsonError,
                                bg = CrimsonContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Primary Action: Deploy All Free Slots
                    CaramelPillButton(
                        text = if (totalFreeSlots > 0 && readyEntries.isNotEmpty()) {
                            "ส่งคุกกี้เข้าทุกจอว่าง (${minOf(totalFreeSlots, readyEntries.size)} จอ)"
                        } else if (readyEntries.isEmpty()) {
                            "ไปเติมคุกกี้ในคลัง 4 หมวด"
                        } else {
                            "ส่งคุกกี้เข้าทุกจอว่าง (รอจอว่าง)"
                        },
                        icon = if (readyEntries.isNotEmpty()) Icons.Rounded.RocketLaunch else Icons.Rounded.Inventory2,
                        loading = isBusy,
                        enabled = !isBusy,
                        onClick = {
                            if (readyEntries.isEmpty()) onGoToVault()
                            else onDeployAllFreeSlots()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("master_deploy_all_free_button")
                    )

                    // Auto-Send toggle when Cloud Workers request cookies
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (settings.autoSendOnRequest) EmeraldContainer.copy(alpha = 0.55f) else BgObsidian.copy(alpha = 0.45f),
                        border = BorderStroke(
                            1.dp,
                            if (settings.autoSendOnRequest) EmeraldPrimary.copy(alpha = 0.5f) else WaffleBorder.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAutoSendChange(!settings.autoSendOnRequest) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = "ส่งคุกกี้อัตโนมัติตามคำขอเครื่องรอง",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (settings.autoSendOnRequest) EmeraldPrimary else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (settings.autoSendOnRequest) {
                                        "เปิดอยู่ • ขอ N ใบ ส่งให้ N ใบเองทันที (ลบคิวหลังรับ)"
                                    } else {
                                        "ปิดอยู่ • กดปุ่มส่งเองเมื่อต้องการ"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = settings.autoSendOnRequest,
                                onCheckedChange = onAutoSendChange,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = OnAccentDark,
                                    checkedTrackColor = EmeraldPrimary,
                                    uncheckedThumbColor = TextMuted,
                                    uncheckedTrackColor = SurfaceSlateHigh
                                ),
                                modifier = Modifier.testTag("master_auto_send_switch")
                            )
                        }
                    }

                    // Remote Start / Stop All Cloud Clones
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onRemoteStartAll("ANY", "ทุกเครื่องคลาวด์") },
                            enabled = settings.isSyncConfigured && !isBusy,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("master_start_all_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Start ทุกจอ", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = { onRemoteStopAll("ANY", "ทุกเครื่องคลาวด์") },
                            enabled = settings.isSyncConfigured && !isBusy,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = CrimsonContainer,
                                contentColor = CrimsonError
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("master_stop_all_button")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Stop ทุกจอ", maxLines = 1)
                        }
                    }

                    if (readyEntries.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = { onDeployEntry(readyEntries.first(), null) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = CyanContainer,
                                contentColor = CyanSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("master_deploy_one_button")
                        ) {
                            Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ส่งเข้าจอว่างทีละจอ (Deploy 1 จอ)", maxLines = 1)
                        }
                    }
                }
            }
        }

        // Incoming Delta Key Relay Requests from Cloud Workers
        if (keyRequests.isNotEmpty()) {
            item(key = "key_requests_section") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    SundaeCard(borderColor = AmberWarning.copy(alpha = 0.55f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = AmberWarning,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "คำขอคีย์ตัวรัน (${keyRequests.size})",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = AmberWarning
                            )
                        }
                        Text(
                            text = "เปิดลิงก์ไปรับคีย์จากเครื่องนี้ แล้ววางคีย์ส่งกลับให้เครื่องคลาวด์เขียนลงไฟล์ license / delta_key เองอัตโนมัติ",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        keyRequests.forEach { req ->
                            KeyRequestItemCard(
                                request = req,
                                isBusy = isBusy,
                                onCopyLink = { onCopyKeyLink(req.keyLink) },
                                onOpenLink = { url ->
                                    val cleanUrl = url.trim()
                                    val opened = runCatching {
                                        val uri = Uri.parse(cleanUrl)
                                        val scheme = uri.scheme?.lowercase()
                                        if (scheme == "http" || scheme == "https") {
                                            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(intent)
                                            true
                                        } else {
                                            false
                                        }
                                    }.getOrDefault(false)
                                    if (!opened) {
                                        onKeyLinkOpenError("เปิดลิงก์ไม่สำเร็จ — กดปุ่มคัดลอกลิงก์แล้วนำไปวางในเบราว์เซอร์แทน")
                                    }
                                },
                                onSendReply = { keyValue -> onSendKeyReply(req, keyValue) },
                                onDismiss = { onDismissKeyRequest(req) }
                            )
                        }
                    }
                }
            }
        }

        // Cloud Workers Section
        item(key = "workers_title") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 4.dp)
            ) {
                Text(
                    text = if (offlineWorkers.isNotEmpty()) {
                        "เครื่องคลาวด์โฟน (${onlineWorkers.size} ออนไลน์ • ${offlineWorkers.size} เก่า/ออฟไลน์)"
                    } else {
                        "เครื่องคลาวด์โฟน (${onlineWorkers.size} ออนไลน์)"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            }
        }

        if (workers.isEmpty()) {
            item(key = "workers_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    SundaeCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Devices, contentDescription = null, tint = CaramelLight)
                            Text(
                                text = "ยังไม่พบเครื่องคลาวด์รายงานเข้ามา ตั้งค่าเครื่องรองให้ใช้รหัสห้องเดียวกันแล้วกดเริ่มทำงาน",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        } else {
            items(workers, key = { it.deviceId }) { worker ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                ) {
                    CloudWorkerCard(
                        worker = worker,
                        nowMs = nowMs,
                        canDeploy = readyEntries.isNotEmpty(),
                        isBusy = isBusy,
                        onDeployHere = {
                            readyEntries.firstOrNull()?.let { onDeployEntry(it, worker.deviceId) }
                        },
                        onFulfillRequest = { onFulfillWorkerRequest(worker) },
                        onStartWorker = { onRemoteStartAll(worker.deviceId, worker.deviceName) },
                        onStopWorker = { onRemoteStopAll(worker.deviceId, worker.deviceName) },
                        onDeleteWorker = { onDeleteWorker(worker.deviceId, worker.deviceName) },
                        onRemoteLogoutSlot = { slot ->
                            onRemoteLogoutSlot(worker.deviceId, slot.packageName, slot.entryId)
                        }
                    )
                }
            }
        }

        // Ready Stock Quick Deploy list
        if (readyEntries.isNotEmpty()) {
            item(key = "ready_title") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
                ) {
                    Text(
                        text = "สต็อกพร้อมส่งเข้าฟาร์ม (${readyEntries.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                }
            }
            items(readyEntries.take(8), key = { "ready_${it.id}" }) { entry ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    SundaeCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.displayName(),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (entry.password.isNotBlank()) "พร้อมส่ง (id:pass:cookie)" else "พร้อมส่ง (cookie)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanSecondary
                                )
                            }
                            CaramelPillButton(
                                text = "Deploy",
                                icon = Icons.Rounded.RocketLaunch,
                                onClick = { onDeployEntry(entry, null) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("master_deploy_${entry.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MasterMetricPill(
    label: String,
    value: String,
    accent: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CloudWorkerCard(
    worker: WorkerStatusSnapshot,
    nowMs: Long,
    canDeploy: Boolean,
    isBusy: Boolean,
    onDeployHere: () -> Unit,
    onFulfillRequest: () -> Unit,
    onStartWorker: () -> Unit,
    onStopWorker: () -> Unit,
    onDeleteWorker: () -> Unit,
    onRemoteLogoutSlot: (WorkerSlotState) -> Unit
) {
    val isOnline = (nowMs - worker.updatedAtMs) < 5 * 60_000L
    val dotColor = if (isOnline) EmeraldPrimary else CrimsonError

    SundaeCard(borderColor = dotColor.copy(alpha = 0.35f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isOnline) worker.deviceName else "${worker.deviceName} • ออฟไลน์",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append("ว่าง ${worker.freeSlots} จอ • รัน ${worker.activeSlots}/${worker.totalSlots}")
                        if (worker.requestedSlots > 0) append(" • ขอคุกกี้ ${worker.requestedSlots} ใบ")
                        if (!isOnline) append(" • ID: ${worker.deviceId.takeLast(6)}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        !isOnline -> TextMuted
                        worker.requestedSlots > 0 -> AmberWarning
                        worker.freeSlots > 0 -> CyanSecondary
                        else -> TextSecondary
                    }
                )
            }
            if (!isOnline) {
                IconButton(
                    onClick = onDeleteWorker,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("master_delete_${worker.deviceId}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "ลบรายการเครื่องเก่า",
                        tint = CrimsonError
                    )
                }
            } else if (worker.freeSlots > 0 && canDeploy) {
                CaramelPillButton(
                    text = if (worker.requestedSlots > 0) "ส่ง ${worker.requestedSlots} ใบ" else "ส่งเข้า",
                    icon = Icons.Rounded.RocketLaunch,
                    onClick = if (worker.requestedSlots > 0) onFulfillRequest else onDeployHere,
                    modifier = Modifier.height(48.dp)
                )
            }
        }

        // Per-worker remote Start / Stop controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onStartWorker,
                enabled = !isBusy,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("master_start_${worker.deviceId}")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Start", maxLines = 1)
            }
            FilledTonalButton(
                onClick = onStopWorker,
                enabled = !isBusy,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = CrimsonContainer,
                    contentColor = CrimsonError
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("master_stop_${worker.deviceId}")
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Stop", maxLines = 1)
            }
        }

        if (worker.slotStatuses.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                worker.slotStatuses.forEach { slot ->
                    val (label, color, bg) = when (slot.status) {
                        CloneStatus.IN_GAME.name -> Triple("ฟาร์ม", EmeraldPrimary, EmeraldContainer)
                        CloneStatus.KEY_REQUIRED.name -> Triple("ติดคีย์", AmberWarning, AmberContainer)
                        CloneStatus.WAITING.name -> Triple("กำลังเปิด", AmberWarning, AmberContainer)
                        CloneStatus.NEED_VERIFY.name -> Triple("ติดยืนยัน", CrimsonError, CrimsonContainer)
                        else -> Triple("ว่าง", TextMuted, BgObsidian.copy(alpha = 0.55f))
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = bg,
                        border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = slot.username.ifBlank { slot.packageName.substringAfterLast('.') },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = color
                            )
                        }
                    }
                }
            }

            // Remote Logout buttons for active slots
            val activeSlots = worker.slotStatuses.filter {
                it.status == CloneStatus.IN_GAME.name ||
                    it.status == CloneStatus.KEY_REQUIRED.name ||
                    it.status == CloneStatus.WAITING.name
            }
            if (activeSlots.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    activeSlots.forEach { slot ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(BgObsidian.copy(alpha = 0.45f))
                                .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${slot.username.ifBlank { slot.packageName.substringAfterLast('.') }} • " +
                                    if (slot.status == CloneStatus.KEY_REQUIRED.name) "ติดคีย์ตัวรัน" else "กำลังรัน",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (slot.status == CloneStatus.KEY_REQUIRED.name) AmberWarning else TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            FilledTonalButton(
                                onClick = { onRemoteLogoutSlot(slot) },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = CrimsonContainer,
                                    contentColor = CrimsonError
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("master_logout_${worker.deviceId}_${slot.packageName}")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("สั่งออก", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyRequestItemCard(
    request: KeyRequest,
    isBusy: Boolean,
    onCopyLink: () -> Unit,
    onOpenLink: (String) -> Unit,
    onSendReply: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var keyDraft by remember(request.id) { mutableStateOf("") }
    val isSent = request.keyStatus == KeyRequest.STATUS_KEY_SENT
    val shortPath = request.keyFilePath.substringAfter("/files/", missingDelimiterValue = request.keyFilePath)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = BgObsidian.copy(alpha = 0.6f),
        border = BorderStroke(
            1.dp,
            if (isSent) EmeraldPrimary.copy(alpha = 0.45f) else AmberWarning.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${request.deviceName} • ${request.displayLabel.ifBlank { request.packageName }}",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (shortPath.isNotBlank()) "ไฟล์: $shortPath" else request.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "ปิดคำขอ",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (request.keyLink.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = BgObsidian,
                    border = BorderStroke(1.dp, WaffleBorder.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SelectionContainer {
                        Text(
                            text = request.keyLink,
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onCopyLink,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = AmberContainer,
                            contentColor = AmberWarning
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("master_copy_key_link_${request.id}")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("คัดลอกลิงก์", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = { onOpenLink(request.keyLink) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = CyanContainer,
                            contentColor = CyanSecondary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("master_open_key_link_${request.id}")
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("เปิดลิงก์", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else {
                Text(
                    text = "ยังไม่มีลิงก์ — กด 'ส่งลิงก์คีย์ให้ Master' บนจอเครื่องรอง หรือวางคีย์ที่ได้ด้านล่างเลย",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberWarning
                )
            }

            if (isSent) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldContainer,
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "✓ ส่งคีย์กลับไปแล้ว รอเครื่องคลาวด์เขียนลงไฟล์และเปิดจอใหม่",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = EmeraldPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            } else {
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    placeholder = { Text("วางคีย์ Delta ที่นี่...", color = TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CaramelLight,
                        unfocusedBorderColor = WaffleBorder.copy(alpha = 0.4f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = BgObsidian,
                        unfocusedContainerColor = BgObsidian
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                CaramelPillButton(
                    text = "ส่งคีย์กลับไปใส่ให้",
                    icon = Icons.AutoMirrored.Rounded.Send,
                    enabled = !isBusy && keyDraft.trim().length >= 4,
                    onClick = { onSendReply(keyDraft) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("master_send_key_${request.id}")
                )
            }
        }
    }
}
