package com.example.ui.screens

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.VaultAccountEntry
import com.example.data.VaultCategory
import com.example.ui.components.CaramelPillButton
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
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceSlate
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WaffleBorder

/**
 * 4-Category synced Cookie Vault supporting `id:password:cookie` (or raw `cookie`) format.
 * Layout:
 * 1) Compact "เพิ่มคุกกี้ไอดี" card at the top (always imports straight into พร้อมใช้งาน)
 * 2) 4 sleek square status boxes arranged side-by-side in 1 single row with live counts
 * 3) Clean detail panel below for the tapped status box + "คัดลอกคุกกี้ทั้งหมด (N)"
 */
@Composable
fun VaultCookieCard(
    entries: List<VaultAccountEntry>,
    isSyncConfigured: Boolean,
    hasFreeWorkerSlot: Boolean,
    isBusy: Boolean,
    onAddBulkEntries: (String, VaultCategory) -> Unit,
    onCopyCategoryAll: (VaultCategory) -> Unit,
    onCopyIdPass: (VaultAccountEntry) -> Unit,
    onMoveCategory: (VaultAccountEntry, VaultCategory) -> Unit,
    onDeleteEntry: (VaultAccountEntry) -> Unit,
    onDeployToFreeSlot: (VaultAccountEntry) -> Unit,
    onRemoteLogout: (VaultAccountEntry) -> Unit,
    onSyncNow: () -> Unit,
    onClearCategory: ((VaultCategory) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var selectedCategory by rememberSaveable { mutableStateOf(VaultCategory.READY) }
    var bulkInput by remember { mutableStateOf("") }
    var showBulkInput by rememberSaveable { mutableStateOf(false) }
    var confirmClearCategory by remember { mutableStateOf<VaultCategory?>(null) }

    val groupedEntries = remember(entries) {
        VaultCategory.entries.associateWith { cat -> entries.filter { it.category == cat } }
    }
    val selectedList = groupedEntries[selectedCategory].orEmpty()
    val (selectedAccent, selectedBg) = categoryColors(selectedCategory)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. TOP CARD: Compact "เพิ่มคุกกี้ไอดี" (always adds into พร้อมใช้งาน)
        SundaeCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Inventory2,
                    contentDescription = null,
                    tint = CaramelLight,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "เพิ่มคุกกี้ไอดี",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isSyncConfigured) "ทั้งหมด ${entries.size} ไอดี • ซิงก์กับห้องส่วนตัวแล้ว"
                        else "ทั้งหมด ${entries.size} ไอดี • เก็บในเครื่อง",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSyncConfigured) EmeraldPrimary else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isSyncConfigured) {
                    IconButton(
                        onClick = onSyncNow,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("vault_sync_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Sync,
                            contentDescription = "ซิงก์คลังคุกกี้",
                            tint = CaramelLight
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = { showBulkInput = !showBulkInput },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("vault_toggle_add_button"),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = CyanContainer,
                    contentColor = CyanSecondary
                ),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddCircleOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (showBulkInput) "ซ่อนช่องเพิ่มคุกกี้ไอดี" else "เพิ่มคุกกี้ไอดี",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (showBulkInput) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bulkInput,
                        onValueChange = { bulkInput = it },
                        label = { Text("วางคุกกี้ไอดี (id:pass:cookie) • ลงพร้อมใช้งานทันที") },
                        placeholder = {
                            Text(
                                "user1:pass1:_|WARNING:-DO-NOT-SHARE-THIS...\n_|WARNING:-DO-NOT-SHARE-THIS...",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
                            )
                        },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp
                        ),
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_bulk_input")
                    )

                    CaramelPillButton(
                        text = "เพิ่มคุกกี้ไอดีเข้า 'พร้อมใช้งาน'",
                        icon = Icons.Outlined.CloudUpload,
                        enabled = bulkInput.isNotBlank() && !isBusy,
                        loading = isBusy,
                        onClick = {
                            val payload = bulkInput
                            bulkInput = ""
                            showBulkInput = false
                            onAddBulkEntries(payload, VaultCategory.READY)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_bulk_submit_button")
                    )
                }
            }
        }

        // 2. SINGLE ROW OF 4 SQUARE STATUS BOXES
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VaultCategory.entries.forEach { category ->
                val count = groupedEntries[category]?.size ?: 0
                val isSelected = selectedCategory == category
                val (accent, bg) = categoryColors(category)

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (isSelected) bg else BgObsidian.copy(alpha = 0.72f),
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) accent else WaffleBorder.copy(alpha = 0.28f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(104.dp)
                        .clickable { selectedCategory = category }
                        .testTag("vault_box_${category.key}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Icon(
                            imageVector = categoryIcon(category),
                            contentDescription = category.label,
                            tint = if (isSelected) accent else accent.copy(alpha = 0.7f),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 24.sp
                            ),
                            color = if (isSelected) accent else TextPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = categoryShortLabel(category),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 11.sp
                            ),
                            color = if (isSelected) accent else TextSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. SELECTED CATEGORY DETAIL PANEL
        SundaeCard(
            borderColor = selectedAccent.copy(alpha = 0.4f),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("vault_section_${selectedCategory.key}")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = categoryIcon(selectedCategory),
                    contentDescription = null,
                    tint = selectedAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "${selectedCategory.label} (${selectedList.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = selectedAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = selectedBg,
                    border = BorderStroke(1.dp, selectedAccent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "${selectedList.size} ไอดี",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = selectedAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Copy All Cookies (always visible) + Clear Ready Stock
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onCopyCategoryAll(selectedCategory) },
                    enabled = selectedList.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("vault_copy_all_${selectedCategory.key}"),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(
                        1.dp,
                        if (selectedList.isNotEmpty()) WaffleBorder.copy(alpha = 0.45f)
                        else OutlineSubtle.copy(alpha = 0.3f)
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        tint = if (selectedList.isNotEmpty()) CaramelLight else TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "คัดลอกคุกกี้ทั้งหมด (${selectedList.size})",
                        color = if (selectedList.isNotEmpty()) TextPrimary else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onClearCategory != null && selectedCategory == VaultCategory.READY && selectedList.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { confirmClearCategory = VaultCategory.READY },
                        enabled = !isBusy,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("vault_clear_ready_button"),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = CrimsonError,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ล้าง", color = CrimsonError, maxLines = 1)
                    }
                }
            }

            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.35f))

            if (selectedList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(BgObsidian.copy(alpha = 0.45f))
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ยังไม่มีรายการในหมวด '${selectedCategory.label}'",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    selectedList.take(60).forEach { entry ->
                        VaultEntryRow(
                            entry = entry,
                            hasFreeWorkerSlot = hasFreeWorkerSlot,
                            onCopyIdPass = { onCopyIdPass(entry) },
                            onMoveToReady = { onMoveCategory(entry, VaultCategory.READY) },
                            onMoveToInvalid = { onMoveCategory(entry, VaultCategory.INVALID) },
                            onDeploy = { onDeployToFreeSlot(entry) },
                            onRemoteLogout = { onRemoteLogout(entry) },
                            onDelete = { onDeleteEntry(entry) }
                        )
                    }
                    if (selectedList.size > 60) {
                        Text(
                            text = "แสดง 60 จากทั้งหมด ${selectedList.size} รายการ (กดคัดลอกคุกกี้ทั้งหมดเพื่อนำออกครบ)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }
        }
    }

    confirmClearCategory?.let { cat ->
        AlertDialog(
            onDismissRequest = { confirmClearCategory = null },
            containerColor = SurfaceSlate,
            title = {
                Text(
                    text = "ล้างหมวด '${cat.label}'?",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = "ต้องการลบรายการทั้งหมดในหมวด '${cat.label}' ออกจากคลังและห้องซิงก์ Firebase หรือไม่",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                FilledTonalButton(
                    onClick = {
                        onClearCategory?.invoke(cat)
                        confirmClearCategory = null
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = CrimsonContainer,
                        contentColor = CrimsonError
                    )
                ) {
                    Text("ยืนยันล้างทั้งหมด")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCategory = null }) {
                    Text("ยกเลิก", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun VaultEntryRow(
    entry: VaultAccountEntry,
    hasFreeWorkerSlot: Boolean,
    onCopyIdPass: () -> Unit,
    onMoveToReady: () -> Unit,
    onMoveToInvalid: () -> Unit,
    onDeploy: () -> Unit,
    onRemoteLogout: () -> Unit,
    onDelete: () -> Unit
) {
    var reveal by remember(entry.id) { mutableStateOf(false) }
    val (accent, _) = categoryColors(entry.category)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = BgObsidian.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = entry.displayName(),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        if (entry.password.isNotBlank()) append("มี id:pass • ")
                        if (entry.assignedDevice.isNotBlank()) append("${entry.assignedDevice} ")
                        if (entry.assignedPackage.isNotBlank()) append("(${entry.assignedPackage.substringAfterLast('.')}) ")
                        if (entry.placeId.isNotBlank()) append("• แมพ ${entry.placeId}")
                    }.trim().trimEnd('•').trim()
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = { reveal = !reveal }) {
                    Icon(
                        imageVector = if (reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (reveal) "ซ่อนข้อมูล" else "แสดงข้อมูล",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "ลบรายการ",
                        tint = CrimsonError,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = if (reveal) entry.toRawLine() else "${entry.cookie.take(26)}••••••••••••",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp
                ),
                color = TextMuted,
                maxLines = if (reveal) 3 else 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (entry.category) {
                    VaultCategory.READY -> {
                        CaramelPillButton(
                            text = if (hasFreeWorkerSlot) "ส่งเข้าจอว่างบนคลาวด์" else "ส่งเข้าคลาวด์ (รอจอว่าง)",
                            icon = Icons.Rounded.RocketLaunch,
                            onClick = onDeploy,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("vault_deploy_${entry.id}")
                        )
                        OutlinedButton(
                            onClick = onMoveToInvalid,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, OutlineSubtle),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("ย้ายไปไอดีเสีย", color = CrimsonError, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    VaultCategory.FARMING -> {
                        var isSendingLogout by remember(entry.id) { mutableStateOf(false) }
                        LaunchedEffect(isSendingLogout) {
                            if (isSendingLogout) {
                                kotlinx.coroutines.delay(4_000L)
                                isSendingLogout = false
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                if (!isSendingLogout) {
                                    isSendingLogout = true
                                    onRemoteLogout()
                                }
                            },
                            enabled = !isSendingLogout,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = CrimsonContainer,
                                contentColor = CrimsonError
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("vault_logout_${entry.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isSendingLogout) "กำลังออก..." else "สั่งออก / ล็อกเอาต์", maxLines = 1)
                        }
                    }

                    VaultCategory.NEED_VERIFY -> {
                        FilledTonalButton(
                            onClick = onCopyIdPass,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = AmberContainer,
                                contentColor = AmberWarning
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("vault_copy_idpass_${entry.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("คัดลอก id:pass", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = onMoveToReady,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldPrimary
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("vault_move_ready_${entry.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ย้ายกลับพร้อมใช้", maxLines = 1)
                        }
                    }

                    VaultCategory.INVALID -> {
                        FilledTonalButton(
                            onClick = onMoveToReady,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldPrimary
                            ),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ย้ายกลับพร้อมใช้", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

private fun categoryColors(category: VaultCategory): Pair<Color, Color> = when (category) {
    VaultCategory.READY -> CyanSecondary to CyanContainer
    VaultCategory.FARMING -> EmeraldPrimary to EmeraldContainer
    VaultCategory.NEED_VERIFY -> AmberWarning to AmberContainer
    VaultCategory.INVALID -> CrimsonError to CrimsonContainer
}

private fun categoryIcon(category: VaultCategory): ImageVector = when (category) {
    VaultCategory.READY -> Icons.Rounded.CheckCircleOutline
    VaultCategory.FARMING -> Icons.Rounded.PlayCircleOutline
    VaultCategory.NEED_VERIFY -> Icons.Rounded.VerifiedUser
    VaultCategory.INVALID -> Icons.Outlined.ErrorOutline
}

private fun categoryShortLabel(category: VaultCategory): String = when (category) {
    VaultCategory.READY -> "พร้อมใช้"
    VaultCategory.FARMING -> "กำลังฟาร์ม"
    VaultCategory.NEED_VERIFY -> "ติดยืนยัน"
    VaultCategory.INVALID -> "ไอดีเสีย"
}
