package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CloneAccount
import com.example.data.CookieCopyFormat
import com.example.data.VaultAccountEntry
import com.example.data.VaultCategory
import com.example.system.ParsedCookieEntry
import com.example.ui.components.CaramelPillButton
import com.example.ui.components.MeltingChocolateDripHeader
import com.example.ui.components.SundaeCard
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CaramelDeep
import com.example.ui.theme.CaramelLight
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnAccentDark
import com.example.ui.theme.SurfaceSlate
import com.example.ui.theme.SurfaceSlateHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WaffleBorder

private enum class AccountsSection(val label: String, val tag: String) {
    CLONES("เลือกจอโคลน", "accounts_tab_clones"),
    COOKIE_LOGIN("ล็อกอินคุกกี้", "accounts_tab_cookie"),
    VAULT("คลัง 4 หมวด", "accounts_tab_vault")
}

@Composable
fun AccountsScreen(
    accounts: List<CloneAccount>,
    vaultEntries: List<VaultAccountEntry>,
    isSyncConfigured: Boolean,
    hasFreeWorkerSlot: Boolean,
    copyFormat: CookieCopyFormat,
    isBusy: Boolean,
    onScanClones: () -> Unit,
    onToggleSelectAll: (Boolean) -> Unit,
    onToggleSelection: (String) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onCopyFormatChange: (CookieCopyFormat) -> Unit,
    onExtractSelectedCookies: () -> Unit,
    onExtractSingleCookie: (String) -> Unit,
    onInjectCookieAndSave: (String, String, Boolean) -> Unit,
    onBatchInjectCookies: (List<String>, List<ParsedCookieEntry>, Boolean) -> Unit,
    onCopyCleanCookies: (List<ParsedCookieEntry>, Boolean) -> Unit,
    onClearSavedCookie: (String) -> Unit,
    onCopySingleCookie: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onAddVaultBulk: (String, VaultCategory) -> Unit,
    onCopyVaultCategoryAll: (VaultCategory) -> Unit,
    onCopyVaultIdPass: (VaultAccountEntry) -> Unit,
    onMoveVaultCategory: (VaultAccountEntry, VaultCategory) -> Unit,
    onDeleteVaultEntry: (VaultAccountEntry) -> Unit,
    onDeployVaultEntry: (VaultAccountEntry) -> Unit,
    onRemoteLogoutVaultEntry: (VaultAccountEntry) -> Unit,
    onSyncVaultNow: () -> Unit,
    modeSwitcher: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSection by rememberSaveable { mutableStateOf(AccountsSection.CLONES) }

    // Independent selection state for Cookie Login
    var cookieSelectedPackages by remember { mutableStateOf(setOf<String>()) }

    // Clean up deleted packages from selection set
    val allPkgSet = remember(accounts) { accounts.map { it.packageName }.toSet() }
    LaunchedEffect(allPkgSet) {
        cookieSelectedPackages = cookieSelectedPackages.intersect(allPkgSet)
    }

    val selectedCount = remember(accounts) { accounts.count { it.selectedForBatch } }
    val allSelected = accounts.isNotEmpty() && selectedCount == accounts.size

    var injectTarget by remember { mutableStateOf<CloneAccount?>(null) }
    var deleteTarget by remember { mutableStateOf<CloneAccount?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        MeltingChocolateDripHeader(
            title = "จัดการบัญชี",
            subtitle = "Cloud Worker • แอปโคลน & คุกกี้",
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Scan Clones Button ALWAYS AT THE VERY TOP
                item(key = "top_scan_button") {
                    CaramelPillButton(
                        text = "สแกนหาแอปโคลน + ใส่สคริปต์ออโต้",
                        icon = Icons.Rounded.Radar,
                        loading = isBusy,
                        onClick = onScanClones,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("scan_clones_button")
                    )
                }

                // 2. Clean 3-Part Section Switcher (Clones / Cookie Login / Map Target)
                item(key = "section_selector") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(50),
                        color = SurfaceSlate,
                        border = BorderStroke(1.dp, WaffleBorder.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AccountsSection.entries.forEach { section ->
                                val selected = activeSection == section
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (selected) {
                                                Brush.horizontalGradient(listOf(CaramelLight, CaramelDeep))
                                            } else {
                                                Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                            }
                                        )
                                        .clickable { activeSection = section }
                                        .testTag(section.tag),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = section.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) OnAccentDark else TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Active Section Body
                when (activeSection) {
                    AccountsSection.CLONES -> {
                        item(key = "clone_batch_tools") {
                            BatchExtractToolsCard(
                                totalCount = accounts.size,
                                selectedCount = selectedCount,
                                allSelected = allSelected,
                                copyFormat = copyFormat,
                                isBusy = isBusy,
                                onToggleSelectAll = { onToggleSelectAll(!allSelected) },
                                onCopyFormatChange = onCopyFormatChange,
                                onExtractSelected = onExtractSelectedCookies
                            )
                        }

                        if (accounts.isNotEmpty()) {
                            item(key = "clones_count_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "รายการจอโคลน (${accounts.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "เปิดใช้งาน ${accounts.count { it.enabled }} จอ • มีคุกกี้ ${accounts.count { it.savedCookie.isNotBlank() }} จอ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldPrimary
                                    )
                                }
                            }
                        }

                        if (accounts.isEmpty()) {
                            item(key = "empty_clones") { EmptyAccountsCard(onScanClones = onScanClones) }
                        } else {
                            items(items = accounts, key = { it.packageName }) { account ->
                                CloneSelectionCard(
                                    account = account,
                                    onToggleSelection = { onToggleSelection(account.packageName) },
                                    onToggleEnabled = { onToggleEnabled(account.packageName, it) },
                                    onPullCookie = { onExtractSingleCookie(account.packageName) },
                                    onCopyCookie = { onCopySingleCookie(account.savedCookie) },
                                    onClearCookie = { onClearSavedCookie(account.packageName) },
                                    onOpenDeleteDialog = { deleteTarget = account }
                                )
                            }
                        }
                    }

                    AccountsSection.COOKIE_LOGIN -> {
                        item(key = "cookie_login_batch") {
                            CookieLoginSectionCard(
                                accounts = accounts,
                                selectedPackages = cookieSelectedPackages,
                                isBusy = isBusy,
                                copyFormat = copyFormat,
                                onTogglePackage = { pkg ->
                                    cookieSelectedPackages = if (pkg in cookieSelectedPackages) {
                                        cookieSelectedPackages - pkg
                                    } else cookieSelectedPackages + pkg
                                },
                                onToggleSelectAll = {
                                    cookieSelectedPackages = if (cookieSelectedPackages.size == accounts.size) {
                                        emptySet()
                                    } else allPkgSet
                                },
                                onBatchLogin = onBatchInjectCookies,
                                onCopyCleanCookies = onCopyCleanCookies
                            )
                        }

                        if (accounts.isNotEmpty()) {
                            item(key = "cookie_single_header") {
                                Text(
                                    text = "ใส่หรือเปลี่ยนคุกกี้รายจอ (${accounts.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            items(items = accounts, key = { "cookie_${it.packageName}" }) { account ->
                                SingleCookieActionCard(
                                    account = account,
                                    onOpenInjectDialog = { injectTarget = account },
                                    onReInjectSaved = {
                                        onInjectCookieAndSave(account.packageName, account.savedCookie, false)
                                    }
                                )
                            }
                        }
                    }

                    AccountsSection.VAULT -> {
                        item(key = "vault_4_categories") {
                            VaultCookieCard(
                                entries = vaultEntries,
                                isSyncConfigured = isSyncConfigured,
                                hasFreeWorkerSlot = hasFreeWorkerSlot,
                                isBusy = isBusy,
                                onAddBulkEntries = onAddVaultBulk,
                                onCopyCategoryAll = onCopyVaultCategoryAll,
                                onCopyIdPass = onCopyVaultIdPass,
                                onMoveCategory = onMoveVaultCategory,
                                onDeleteEntry = onDeleteVaultEntry,
                                onDeployToFreeSlot = onDeployVaultEntry,
                                onRemoteLogout = onRemoteLogoutVaultEntry,
                                onSyncNow = onSyncVaultNow
                            )
                        }
                    }
                }
            }
        }
    }

    injectTarget?.let { target ->
        CookieLoginAndSaveDialog(
            account = target,
            onDismiss = { injectTarget = null },
            onInject = { cookie, launchAfter ->
                onInjectCookieAndSave(target.packageName, cookie, launchAfter)
                injectTarget = null
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = SurfaceSlate,
            title = { Text("ลบรายการตัวโคลน?", style = MaterialTheme.typography.titleLarge, color = TextPrimary) },
            text = {
                Text(
                    text = "ต้องการลบ ${target.packageName} ออกจากรายการติดตามหรือไม่ (ไม่ลบตัวแอปในเครื่อง)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveAccount(target.packageName)
                        deleteTarget = null
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonError,
                        contentColor = OnAccentDark
                    )
                ) {
                    Text("ลบรายการ")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("ยกเลิก", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun BatchExtractToolsCard(
    totalCount: Int,
    selectedCount: Int,
    allSelected: Boolean,
    copyFormat: CookieCopyFormat,
    isBusy: Boolean,
    onToggleSelectAll: () -> Unit,
    onCopyFormatChange: (CookieCopyFormat) -> Unit,
    onExtractSelected: () -> Unit
) {
    SundaeCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onToggleSelectAll,
                enabled = totalCount > 0,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("select_all_button"),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, WaffleBorder.copy(alpha = 0.45f)),
                contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                Icon(
                    imageVector = if (allSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (allSelected) stringResource(R.string.btn_deselect_all)
                    else stringResource(R.string.btn_select_all),
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "เลือกดึง $selectedCount/$totalCount",
                style = MaterialTheme.typography.labelSmall,
                color = if (selectedCount > 0) EmeraldPrimary else TextMuted
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "รูปแบบ:", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            FilterChip(
                selected = copyFormat == CookieCopyFormat.COOKIE_ONLY,
                onClick = { onCopyFormatChange(CookieCopyFormat.COOKIE_ONLY) },
                label = { Text(stringResource(R.string.copy_format_cookie)) },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = EmeraldContainer,
                    selectedLabelColor = EmeraldPrimary
                ),
                modifier = Modifier.testTag("format_cookie_only_chip")
            )
            FilterChip(
                selected = copyFormat == CookieCopyFormat.USER_AND_COOKIE,
                onClick = { onCopyFormatChange(CookieCopyFormat.USER_AND_COOKIE) },
                label = { Text(stringResource(R.string.copy_format_user_cookie)) },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = EmeraldContainer,
                    selectedLabelColor = EmeraldPrimary
                ),
                modifier = Modifier.testTag("format_user_cookie_chip")
            )
        }

        FilledTonalButton(
            onClick = onExtractSelected,
            enabled = !isBusy && selectedCount > 0,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("extract_copy_cookies_button"),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = EmeraldContainer,
                contentColor = EmeraldPrimary
            )
        ) {
            Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("ดึง บันทึก & คัดลอกคุกกี้ ($selectedCount)", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun CloneSelectionCard(
    account: CloneAccount,
    onToggleSelection: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onPullCookie: () -> Unit,
    onCopyCookie: () -> Unit,
    onClearCookie: () -> Unit,
    onOpenDeleteDialog: () -> Unit
) {
    var revealCookie by remember(account.packageName) { mutableStateOf(false) }
    val hasSavedCookie = account.savedCookie.isNotBlank()

    SundaeCard(
        modifier = Modifier.testTag("account_card_${account.packageName}"),
        borderColor = when {
            account.selectedForBatch -> EmeraldPrimary.copy(alpha = 0.65f)
            account.enabled -> WaffleBorder.copy(alpha = 0.35f)
            else -> WaffleBorder.copy(alpha = 0.16f)
        },
        elevation = 4.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = account.selectedForBatch,
                onCheckedChange = { onToggleSelection() },
                colors = CheckboxDefaults.colors(
                    checkedColor = EmeraldPrimary,
                    checkmarkColor = OnAccentDark,
                    uncheckedColor = TextMuted
                ),
                modifier = Modifier.testTag("account_checkbox_${account.packageName}")
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.packageName,
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                    color = if (account.enabled) TextPrimary else TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val userText = if (account.robloxUsername.isNotBlank()) "@${account.robloxUsername}"
                else account.displayLabel.ifBlank { "ยังไม่ทราบชื่อไอดี" }
                val mapText = if (account.placeId.isNotBlank()) " • แมพ ${account.placeId}" else ""
                Text(
                    text = userText + mapText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (account.robloxUsername.isNotBlank()) CaramelLight else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = account.enabled,
                onCheckedChange = onToggleEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = OnAccentDark,
                    checkedTrackColor = EmeraldPrimary,
                    uncheckedThumbColor = TextMuted,
                    uncheckedTrackColor = SurfaceSlateHigh
                ),
                modifier = Modifier.testTag("account_switch_${account.packageName}")
            )
            IconButton(
                onClick = onOpenDeleteDialog,
                modifier = Modifier.testTag("delete_account_${account.packageName}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "ลบรายการ ${account.packageName}",
                    tint = CrimsonError,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Compact Saved Cookie Row
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = BgObsidian.copy(alpha = 0.45f),
            border = BorderStroke(
                1.dp,
                if (hasSavedCookie) EmeraldPrimary.copy(alpha = 0.35f) else WaffleBorder.copy(alpha = 0.2f)
            )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (hasSavedCookie) "คุกกี้ที่บันทึกไว้ (Local)" else "ยังไม่มีคุกกี้บันทึก",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hasSavedCookie) EmeraldPrimary else TextMuted
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onPullCookie,
                            modifier = Modifier.testTag("pull_cookie_${account.packageName}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudDownload,
                                contentDescription = "ดึงคุกกี้จากตัวโคลนมาเก็บ",
                                tint = CaramelLight,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (hasSavedCookie) {
                            IconButton(onClick = { revealCookie = !revealCookie }) {
                                Icon(
                                    imageVector = if (revealCookie) Icons.Outlined.VisibilityOff
                                    else Icons.Outlined.Visibility,
                                    contentDescription = if (revealCookie) "ซ่อนคุกกี้" else "แสดงคุกกี้",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = onCopyCookie) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "คัดลอกคุกกี้บัญชีนี้",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = onClearCookie) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "ล้างคุกกี้ที่บันทึกไว้",
                                    tint = CrimsonError,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                if (hasSavedCookie) {
                    Text(
                        text = if (revealCookie) account.savedCookie
                        else "${account.savedCookie.take(28)}••••••••••••••••••••",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp
                        ),
                        color = TextSecondary,
                        maxLines = if (revealCookie) 3 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CookieLoginAndSaveDialog(
    account: CloneAccount,
    onDismiss: () -> Unit,
    onInject: (String, Boolean) -> Unit
) {
    var cookieInput by remember { mutableStateOf("") }
    var maskText by remember { mutableStateOf(true) }
    var launchAfter by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceSlate,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Rounded.Security, contentDescription = null, tint = CaramelLight)
                Text("ล็อกอิน & บันทึกคุกกี้", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(account.packageName, style = MaterialTheme.typography.labelSmall, color = CaramelLight)
                OutlinedTextField(
                    value = cookieInput,
                    onValueChange = { cookieInput = it },
                    shape = RoundedCornerShape(14.dp),
                    label = { Text("วางค่า .ROBLOSECURITY") },
                    placeholder = { Text("_|WARNING:-DO-NOT-SHARE-THIS...") },
                    visualTransformation = if (maskText) PasswordVisualTransformation() else VisualTransformation.None,
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inject_cookie_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("รี 1 ครั้งแล้วเข้าเกมใหม่ (เฉพาะคุกกี้ใหม่)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Switch(
                        checked = launchAfter,
                        onCheckedChange = { launchAfter = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = OnAccentDark,
                            checkedTrackColor = EmeraldPrimary
                        )
                    )
                }
                TextButton(
                    onClick = { maskText = !maskText },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(if (maskText) "แสดงข้อความคุกกี้" else "ซ่อนข้อความคุกกี้", color = CaramelLight)
                }
            }
        },
        confirmButton = {
            CaramelPillButton(
                text = "Inject & บันทึก",
                enabled = cookieInput.trim().length >= 20,
                onClick = {
                    val temp = cookieInput
                    cookieInput = ""
                    onInject(temp, launchAfter)
                },
                modifier = Modifier.testTag("confirm_inject_button")
            )
        },
        dismissButton = {
            TextButton(onClick = {
                cookieInput = ""
                onDismiss()
            }) {
                Text("ยกเลิก", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun EmptyAccountsCard(onScanClones: () -> Unit) {
    SundaeCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(EmeraldContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ManageAccounts,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(stringResource(R.string.accounts_empty_title), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(stringResource(R.string.accounts_empty_desc), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Spacer(modifier = Modifier.height(4.dp))
            CaramelPillButton(text = "สแกนหาตัวโคลนทันที", icon = Icons.Rounded.Radar, onClick = onScanClones)
        }
    }
}
