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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CloneAccount
import com.example.data.CookieCopyFormat
import com.example.system.CookieParser
import com.example.system.ParsedCookieEntry
import com.example.ui.components.CaramelPillButton
import com.example.ui.components.SundaeCard
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CaramelLight
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnAccentDark
import com.example.ui.theme.SurfaceSlateHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WaffleBorder

/**
 * Independent Cookie Login section: pick WHICH clone(s) should receive cookies
 * without changing active clones or map target selection.
 */
@Composable
internal fun CookieLoginSectionCard(
    accounts: List<CloneAccount>,
    selectedPackages: Set<String>,
    isBusy: Boolean,
    copyFormat: CookieCopyFormat,
    onTogglePackage: (String) -> Unit,
    onToggleSelectAll: () -> Unit,
    onBatchLogin: (List<String>, List<ParsedCookieEntry>, Boolean) -> Unit,
    onCopyCleanCookies: (List<ParsedCookieEntry>, Boolean) -> Unit
) {
    var bulkInput by remember { mutableStateOf("") }
    var launchAfter by remember { mutableStateOf(true) }

    val parseReport = remember(bulkInput) { CookieParser.parseBulkText(bulkInput) }
    val selectedAccounts = remember(accounts, selectedPackages) {
        accounts.filter { it.packageName in selectedPackages }
    }
    val allSelected = accounts.isNotEmpty() && selectedAccounts.size == accounts.size
    val pairCount = minOf(selectedAccounts.size, parseReport.validCount)

    SundaeCard(
        borderColor = CaramelLight.copy(alpha = 0.55f),
        elevation = 8.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(CyanContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Login,
                    contentDescription = null,
                    tint = CaramelLight,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ล็อกอินด้วยคุกกี้แบบหลายจอ",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
                Text(
                    text = "เลือกจอสำหรับใส่คุกกี้แยกต่างหาก • รองรับ user:pass:cookie",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        OutlinedTextField(
            value = bulkInput,
            onValueChange = { bulkInput = it },
            label = { Text("วางคุกกี้ได้หลายบรรทัด (1 บรรทัด / 1 ไอดี)") },
            placeholder = {
                Text(
                    "user1:pass1:_|WARNING:-DO-NOT-SHARE-THIS...\n_|WARNING:-DO-NOT-SHARE-THIS...",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp)
                )
            },
            shape = RoundedCornerShape(16.dp),
            minLines = 3,
            maxLines = 6,
            textStyle = MaterialTheme.typography.bodySmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                lineHeight = 14.sp
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_cookie_login_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = if (parseReport.validCount > 0) EmeraldContainer else SurfaceSlateHigh,
                border = BorderStroke(
                    1.dp,
                    if (parseReport.validCount > 0) EmeraldPrimary.copy(alpha = 0.5f)
                    else WaffleBorder.copy(alpha = 0.25f)
                )
            ) {
                Text(
                    text = "พบ ${parseReport.validCount} คุกกี้",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (parseReport.validCount > 0) EmeraldPrimary else TextMuted,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = if (selectedAccounts.isNotEmpty()) CyanContainer else SurfaceSlateHigh,
                border = BorderStroke(
                    1.dp,
                    if (selectedAccounts.isNotEmpty()) CaramelLight.copy(alpha = 0.5f)
                    else WaffleBorder.copy(alpha = 0.25f)
                )
            ) {
                Text(
                    text = "เลือกใส่ ${selectedAccounts.size} จอ",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selectedAccounts.isNotEmpty()) CaramelLight else TextMuted,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            if (parseReport.invalidLinesCount > 0) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF401A21)
                ) {
                    Text(
                        text = "ข้าม ${parseReport.invalidLinesCount}",
                        style = MaterialTheme.typography.labelMedium,
                        color = CrimsonError,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (parseReport.validCount > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        bulkInput = CookieParser.formatCleanCookies(
                            parseReport.entries,
                            includeUsername = false
                        )
                    },
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, WaffleBorder.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("clean_cookies_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Text("คัดเฉพาะคุกกี้", style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = {
                        onCopyCleanCookies(
                            parseReport.entries,
                            copyFormat == CookieCopyFormat.USER_AND_COOKIE
                        )
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("copy_parsed_cookies_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("คัดลอก (${parseReport.validCount})", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }

        if (accounts.isEmpty()) {
            Text(
                text = "ยังไม่มีตัวโคลน — กดปุ่มสแกนหาแอปโคลนด้านบนสุดก่อนครับ",
                style = MaterialTheme.typography.bodySmall,
                color = AmberWarning
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ติ๊กเลือกจอที่จะล็อกอินด้วยคุกกี้:",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary
                )
                TextButton(
                    onClick = onToggleSelectAll,
                    modifier = Modifier.testTag("login_select_all_button")
                ) {
                    Text(if (allSelected) "ยกเลิกทั้งหมด" else "ติ๊กทั้งหมด", color = CaramelLight)
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SurfaceSlateHigh.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, WaffleBorder.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    accounts.forEach { acc ->
                        val isChecked = acc.packageName in selectedPackages
                        val selectedIdx = selectedAccounts.indexOfFirst { it.packageName == acc.packageName }
                        val matchedEntry = if (selectedIdx >= 0) parseReport.entries.getOrNull(selectedIdx) else null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTogglePackage(acc.packageName) }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { onTogglePackage(acc.packageName) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = CaramelLight,
                                    checkmarkColor = OnAccentDark,
                                    uncheckedColor = TextMuted
                                ),
                                modifier = Modifier.testTag("cookie_pick_${acc.packageName}")
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = acc.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isChecked) TextPrimary else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (matchedEntry != null) {
                                    val userTag = if (matchedEntry.username.isNotBlank()) "@${matchedEntry.username}"
                                    else "คุกกี้ #${selectedIdx + 1}"
                                    Text("จับคู่: $userTag", style = MaterialTheme.typography.labelMedium, color = EmeraldPrimary)
                                } else if (isChecked) {
                                    Text("รอคุกกี้ลำดับ #${selectedIdx + 1}", style = MaterialTheme.typography.labelMedium, color = AmberWarning)
                                }
                            }
                            if (acc.savedCookie.isNotBlank()) {
                                Text(
                                    text = "มีคุกกี้แล้ว",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextMuted,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { launchAfter = !launchAfter },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "รี 1 ครั้งแล้วเข้าเกมใหม่ (เฉพาะจอที่ใส่คุกกี้ใหม่)",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Switch(
                checked = launchAfter,
                onCheckedChange = { launchAfter = it },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = OnAccentDark,
                    checkedTrackColor = EmeraldPrimary,
                    uncheckedThumbColor = TextMuted,
                    uncheckedTrackColor = SurfaceSlateHigh
                )
            )
        }

        CaramelPillButton(
            text = if (pairCount > 0) "ล็อกอิน & บันทึกที่ติ๊ก ($pairCount จอ)" else "ล็อกอินด้วย Cookie",
            icon = Icons.Rounded.Login,
            loading = isBusy,
            enabled = pairCount > 0,
            onClick = {
                val pkgs = selectedAccounts.map { it.packageName }
                val entries = parseReport.entries
                bulkInput = ""
                onBatchLogin(pkgs, entries, launchAfter)
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_cookie_login_button")
        )
    }
}

/**
 * Independent Map / Place ID & VIP Link section: tick WHICH clone(s) to update
 * in bulk without affecting active watchdog clones or cookie login selection.
 */
@Composable
internal fun BatchMapTargetCard(
    accounts: List<CloneAccount>,
    selectedPackages: Set<String>,
    savedPlaceId: String = "",
    savedVipLink: String = "",
    onTogglePackage: (String) -> Unit,
    onToggleSelectAll: () -> Unit,
    onApplyBatchTarget: (List<String>, String, String, Boolean) -> Unit
) {
    var placeInput by remember(savedPlaceId) { mutableStateOf(savedPlaceId) }
    var vipInput by remember(savedVipLink) { mutableStateOf(savedVipLink) }
    var clearVip by remember { mutableStateOf(false) }

    val selectedAccounts = remember(accounts, selectedPackages) {
        accounts.filter { it.packageName in selectedPackages }
    }
    val allSelected = accounts.isNotEmpty() && selectedAccounts.size == accounts.size
    val canApply = placeInput.isNotBlank() || vipInput.isNotBlank() || clearVip

    SundaeCard(
        borderColor = EmeraldPrimary.copy(alpha = 0.45f),
        elevation = 6.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(EmeraldContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Map,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ตั้งค่ารหัสแมพหลายจอ (Place ID / VIP)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
                Text(
                    text = "บันทึกถาวรในเครื่อง • เลือกใส่เฉพาะจอหรือทั้งหมดได้",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Permanent saved status banner
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (savedPlaceId.isNotBlank() || savedVipLink.isNotBlank()) EmeraldContainer else SurfaceSlateHigh,
            border = BorderStroke(
                1.dp,
                if (savedPlaceId.isNotBlank() || savedVipLink.isNotBlank()) EmeraldPrimary.copy(alpha = 0.5f)
                else WaffleBorder.copy(alpha = 0.25f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (savedPlaceId.isNotBlank() || savedVipLink.isNotBlank()) {
                    "✓ บันทึกถาวรแล้ว: แมพ ${savedPlaceId.ifBlank { "-" }}" +
                        if (savedVipLink.isNotBlank()) " • มีลิงก์ VIP" else ""
                } else {
                    "ยังไม่ได้บันทึกเลขแมพถาวร"
                },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (savedPlaceId.isNotBlank() || savedVipLink.isNotBlank()) EmeraldPrimary else TextMuted,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        OutlinedTextField(
            value = placeInput,
            onValueChange = { placeInput = it.filter { ch -> ch.isDigit() } },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            label = { Text("Place ID (เลขแมพ)") },
            placeholder = { Text("เช่น 2753915549") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("batch_place_input")
        )

        OutlinedTextField(
            value = vipInput,
            onValueChange = {
                vipInput = it
                if (it.isNotBlank()) clearVip = false
            },
            enabled = !clearVip,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            label = { Text("ลิงก์ VIP Server (ไม่บังคับ)") },
            placeholder = { Text("https://www.roblox.com/games/...") },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("batch_vip_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { clearVip = !clearVip },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Checkbox(
                checked = clearVip,
                onCheckedChange = {
                    clearVip = it
                    if (it) vipInput = ""
                },
                colors = CheckboxDefaults.colors(
                    checkedColor = CrimsonError,
                    checkmarkColor = OnAccentDark,
                    uncheckedColor = TextMuted
                )
            )
            Text(
                text = "ล้างลิงก์ VIP ของจอที่เลือก",
                style = MaterialTheme.typography.bodySmall,
                color = if (clearVip) CrimsonError else TextSecondary
            )
        }

        if (accounts.isEmpty()) {
            Text(
                text = "ยังไม่มีตัวโคลน — กดปุ่มสแกนหาแอปโคลนด้านบนสุดก่อนครับ",
                style = MaterialTheme.typography.bodySmall,
                color = AmberWarning
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ติ๊กเลือกจอที่จะตั้งค่ารหัสแมพ (${selectedAccounts.size}/${accounts.size}):",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary
                )
                TextButton(
                    onClick = onToggleSelectAll,
                    modifier = Modifier.testTag("map_select_all_button")
                ) {
                    Text(if (allSelected) "ยกเลิกทั้งหมด" else "ติ๊กทั้งหมด", color = EmeraldPrimary)
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SurfaceSlateHigh.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, WaffleBorder.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    accounts.forEach { acc ->
                        val isChecked = acc.packageName in selectedPackages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTogglePackage(acc.packageName) }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { onTogglePackage(acc.packageName) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = EmeraldPrimary,
                                    checkmarkColor = OnAccentDark,
                                    uncheckedColor = TextMuted
                                ),
                                modifier = Modifier.testTag("map_pick_${acc.packageName}")
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = acc.robloxUsername.ifBlank { acc.packageName },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isChecked) TextPrimary else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "แมพปัจจุบัน: ${acc.placeId.ifBlank { "ยังไม่ตั้ง" }}" +
                                        if (acc.vipLink.isNotBlank()) " • มี VIP" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (acc.placeId.isNotBlank()) EmeraldPrimary else TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        CaramelPillButton(
            text = if (selectedAccounts.isNotEmpty()) {
                "บันทึกรหัสแมพให้จอที่เลือก (${selectedAccounts.size} จอ)"
            } else {
                "บันทึกเลขแมพถาวร"
            },
            icon = Icons.Rounded.Save,
            enabled = canApply,
            onClick = {
                onApplyBatchTarget(
                    selectedAccounts.map { it.packageName },
                    placeInput,
                    vipInput,
                    clearVip
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("apply_batch_map_button")
        )
    }
}

/**
 * Compact per-clone row in Cookie Login tab for single-clone login dialog or quick re-inject.
 */
@Composable
internal fun SingleCookieActionCard(
    account: CloneAccount,
    onOpenInjectDialog: () -> Unit,
    onReInjectSaved: () -> Unit
) {
    val hasSavedCookie = account.savedCookie.isNotBlank()
    SundaeCard(
        borderColor = if (hasSavedCookie) EmeraldPrimary.copy(alpha = 0.35f) else WaffleBorder.copy(alpha = 0.25f),
        elevation = 3.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = account.packageName,
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (account.robloxUsername.isNotBlank()) "@${account.robloxUsername}"
                    else if (hasSavedCookie) "มีคุกกี้บันทึกไว้แล้ว" else "ยังไม่มีคุกกี้",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasSavedCookie) EmeraldPrimary else TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (hasSavedCookie) {
                FilledTonalButton(
                    onClick = onReInjectSaved,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldPrimary
                    ),
                    modifier = Modifier.height(48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text("Inject ซ้ำ", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
                Spacer(modifier = Modifier.width(6.dp))
            }
            FilledTonalButton(
                onClick = onOpenInjectDialog,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = SurfaceSlateHigh,
                    contentColor = CaramelLight
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("inject_cookie_${account.packageName}"),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(imageVector = Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (hasSavedCookie) "เปลี่ยน" else "ใส่คุกกี้",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
        }
    }
}
