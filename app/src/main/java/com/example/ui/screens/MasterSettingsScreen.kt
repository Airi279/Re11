package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RemoteCloudConfig
import com.example.data.WatchdogSettings
import com.example.ui.components.CaramelPillButton
import com.example.ui.components.MeltingChocolateDripHeader
import com.example.ui.components.SundaeCard
import com.example.ui.theme.CaramelLight
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnAccentDark
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceSlateHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

/**
 * Dedicated Settings tab for Master Mode:
 * 1) Master Firebase Realtime DB & Personal Sync Passcode setup
 * 2) Remote Cloud Config editor with one-tap Push Config to Cloud
 */
@Composable
fun MasterSettingsScreen(
    settings: WatchdogSettings,
    isBusy: Boolean,
    modeSwitcher: @Composable () -> Unit,
    onSaveSyncConfig: (String, String, String) -> Unit,
    onTestFirebaseConnection: (String, String) -> Unit,
    onPushRemoteConfig: (RemoteCloudConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    var passcodeDraft by remember(settings.syncPasscode) { mutableStateOf(settings.syncPasscode) }
    var deviceNameDraft by remember(settings.deviceName) { mutableStateOf(settings.deviceName) }
    val resolvedFirebaseUrl = WatchdogSettings.DEFAULT_FIREBASE_DB_URL
    val hasSyncChanges = passcodeDraft != settings.syncPasscode ||
        deviceNameDraft != settings.deviceName

    // Remote Cloud Config draft pushed to ALL Cloud Workers
    var checkIntervalDraft by remember(settings.checkIntervalSec) { mutableIntStateOf(settings.checkIntervalSec) }
    var disconnectTimeoutDraft by remember(settings.disconnectTimeoutSec) { mutableIntStateOf(settings.disconnectTimeoutSec) }
    var launchDelayDraft by remember(settings.launchDelaySec) { mutableIntStateOf(settings.launchDelaySec) }
    var autoTileDraft by remember(settings.autoTileWindows) { mutableStateOf(settings.autoTileWindows) }
    var lowGraphicsDraft by remember(settings.autoLowGraphics) { mutableStateOf(settings.autoLowGraphics) }
    var muteAudioDraft by remember(settings.autoMuteAudio) { mutableStateOf(settings.autoMuteAudio) }
    var customScriptDraft by remember(settings.customUserScript) { mutableStateOf(settings.customUserScript) }
    var defaultPlaceIdDraft by remember(settings.defaultPlaceId) { mutableStateOf(settings.defaultPlaceId) }
    var defaultVipLinkDraft by remember(settings.defaultVipLink) { mutableStateOf(settings.defaultVipLink) }

    Column(modifier = modifier.fillMaxSize()) {
        MeltingChocolateDripHeader(
            title = "ตั้งค่ารีโมต",
            subtitle = "ซิงก์ห้องส่วนตัว • ส่งการตั้งค่าไปคลาวด์",
            trailing = modeSwitcher
        )

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = 112.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Master Sync Connection Card
                item(key = "master_sync_card") {
                    SundaeCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.CloudSync, contentDescription = null, tint = CaramelLight)
                            Text(
                                text = "ตั้งค่าซิงก์เครื่องหลัก (Firebase)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = "ใส่แค่รหัสห้องซิงก์ส่วนตัว • ข้อมูลทั้งหมดถูกซิงก์ภายใต้ /vault/{passcode}/ แยกเฉพาะของคุณเอง",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                        OutlinedTextField(
                            value = passcodeDraft,
                            onValueChange = { passcodeDraft = it },
                            singleLine = true,
                            label = { Text("รหัสห้องซิงก์ส่วนตัว (Personal Sync Passcode)") },
                            placeholder = { Text("เช่น myfarm_2026") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("master_sync_passcode_input")
                        )
                        OutlinedTextField(
                            value = deviceNameDraft,
                            onValueChange = { deviceNameDraft = it },
                            singleLine = true,
                            label = { Text("ชื่อเครื่องหลัก (Device Name)") },
                            placeholder = { Text("เช่น Master-01") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("master_device_name_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CaramelPillButton(
                                text = if (hasSyncChanges) "บันทึกค่าซิงก์" else "บันทึกแล้ว",
                                icon = Icons.Rounded.Save,
                                enabled = hasSyncChanges,
                                onClick = {
                                    onSaveSyncConfig(passcodeDraft, resolvedFirebaseUrl, deviceNameDraft)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("master_save_sync_button")
                            )
                            OutlinedButton(
                                onClick = {
                                    onSaveSyncConfig(passcodeDraft, resolvedFirebaseUrl, deviceNameDraft)
                                    onTestFirebaseConnection(resolvedFirebaseUrl, passcodeDraft)
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("master_test_firebase_button")
                            ) {
                                Text("ทดสอบเชื่อมต่อ", color = CyanSecondary, maxLines = 1)
                            }
                        }
                    }
                }

                // 2. Remote Cloud Config Card
                item(key = "remote_cloud_config_card") {
                    SundaeCard(borderColor = CyanSecondary.copy(alpha = 0.35f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = CyanSecondary)
                            Text(
                                text = "ควบคุมการตั้งค่าคลาวด์จากระยะไกล",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = "ปรับค่าครั้งเดียวแล้วส่งไปยังเครื่องฟาร์ม (Cloud Worker) ทุกเครื่องอัตโนมัติ",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )

                        // Permanent Map / Place ID & VIP Link badge + fields
                        androidx.compose.material3.Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (settings.defaultPlaceId.isNotBlank() || settings.defaultVipLink.isNotBlank()) {
                                com.example.ui.theme.EmeraldContainer
                            } else {
                                SurfaceSlateHigh
                            },
                            border = BorderStroke(
                                1.dp,
                                if (settings.defaultPlaceId.isNotBlank() || settings.defaultVipLink.isNotBlank()) {
                                    EmeraldPrimary.copy(alpha = 0.5f)
                                } else {
                                    com.example.ui.theme.WaffleBorder.copy(alpha = 0.25f)
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (settings.defaultPlaceId.isNotBlank() || settings.defaultVipLink.isNotBlank()) {
                                    "✓ เลขแมพที่บันทึกถาวร: ${settings.defaultPlaceId.ifBlank { "-" }}" +
                                        if (settings.defaultVipLink.isNotBlank()) " • มีลิงก์ VIP" else ""
                                } else {
                                    "ยังไม่ได้บันทึกเลขแมพสำหรับส่งให้เครื่องรอง"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (settings.defaultPlaceId.isNotBlank() || settings.defaultVipLink.isNotBlank()) {
                                    EmeraldPrimary
                                } else {
                                    TextMuted
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }

                        OutlinedTextField(
                            value = defaultPlaceIdDraft,
                            onValueChange = { defaultPlaceIdDraft = it.filter { ch -> ch.isDigit() } },
                            singleLine = true,
                            label = { Text("เลขแมพ (Place ID) ส่งให้เครื่องรองทุกเครื่อง") },
                            placeholder = { Text("เช่น 2753915549") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("remote_place_id_input")
                        )

                        OutlinedTextField(
                            value = defaultVipLinkDraft,
                            onValueChange = { defaultVipLinkDraft = it },
                            singleLine = true,
                            label = { Text("ลิงก์ VIP Server (ไม่บังคับ)") },
                            placeholder = { Text("https://www.roblox.com/games/...") },
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("remote_vip_link_input")
                        )

                        HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.45f))

                        RemoteSliderRow(
                            label = "รอบการเช็กสถานะ",
                            value = checkIntervalDraft,
                            range = 3..120,
                            tag = "remote_check_interval",
                            onChange = { checkIntervalDraft = it }
                        )
                        HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.45f))
                        RemoteSliderRow(
                            label = "เวลาตัดหลุด (Timeout)",
                            value = disconnectTimeoutDraft,
                            range = 10..300,
                            tag = "remote_disconnect_timeout",
                            onChange = { disconnectTimeoutDraft = it }
                        )
                        HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.45f))
                        RemoteSliderRow(
                            label = "หน่วงเวลาเปิดทีละจอ",
                            value = launchDelayDraft,
                            range = 1..60,
                            tag = "remote_launch_delay",
                            onChange = { launchDelayDraft = it }
                        )

                        HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.45f))

                        RemoteSwitchRow(
                            title = "เปิด/ปิดระบบจัดเรียงจอ (Auto-Tile)",
                            checked = autoTileDraft,
                            onChange = { autoTileDraft = it },
                            tag = "remote_auto_tile_switch"
                        )
                        RemoteSwitchRow(
                            title = "กราฟิกต่ำสุดอัตโนมัติ (Quality 1)",
                            checked = lowGraphicsDraft,
                            onChange = { lowGraphicsDraft = it },
                            tag = "remote_low_graphics_switch"
                        )
                        RemoteSwitchRow(
                            title = "ปิดเสียงเกมอัตโนมัติ (Mute Audio)",
                            checked = muteAudioDraft,
                            onChange = { muteAudioDraft = it },
                            tag = "remote_mute_audio_switch"
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "สคริปต์ฟาร์ม (Custom Lua Script)",
                                style = MaterialTheme.typography.labelLarge,
                                color = CyanSecondary
                            )
                            OutlinedTextField(
                                value = customScriptDraft,
                                onValueChange = { customScriptDraft = it },
                                placeholder = {
                                    Text(
                                        "-- วางสคริปต์ที่ต้องการส่งให้เครื่องคลาวด์ทุกเครื่อง",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
                                    )
                                },
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp
                                ),
                                minLines = 5,
                                maxLines = 10,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("remote_custom_script_input")
                            )
                        }

                        CaramelPillButton(
                            text = "อัปเดตการตั้งค่าไปยังคลาวด์ทุกเครื่อง",
                            icon = Icons.Rounded.CloudUpload,
                            loading = isBusy,
                            enabled = !isBusy,
                            onClick = {
                                onSaveSyncConfig(passcodeDraft, resolvedFirebaseUrl, deviceNameDraft)
                                onPushRemoteConfig(
                                    RemoteCloudConfig(
                                        checkIntervalSec = checkIntervalDraft.coerceIn(3, 120),
                                        disconnectTimeoutSec = disconnectTimeoutDraft.coerceIn(10, 300),
                                        launchDelaySec = launchDelayDraft.coerceIn(1, 60),
                                        autoTileWindows = autoTileDraft,
                                        autoLowGraphics = lowGraphicsDraft,
                                        autoMuteAudio = muteAudioDraft,
                                        customUserScript = customScriptDraft,
                                        defaultPlaceId = defaultPlaceIdDraft.filter { it.isDigit() },
                                        defaultVipLink = defaultVipLinkDraft.trim(),
                                        updatedAtMs = System.currentTimeMillis()
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("push_config_to_cloud_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteSliderRow(
    label: String,
    value: Int,
    range: IntRange,
    tag: String,
    onChange: (Int) -> Unit
) {
    var input by remember(value) { mutableStateOf(value.toString()) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedTextField(
                value = input,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() }.take(3)
                    input = filtered
                    filtered.toIntOrNull()?.let { n ->
                        if (n in range) onChange(n)
                    }
                },
                singleLine = true,
                suffix = { Text("วิ", style = MaterialTheme.typography.labelSmall, color = TextMuted) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = MonoFontFamily,
                    color = EmeraldPrimary
                ),
                modifier = Modifier
                    .width(96.dp)
                    .testTag("${tag}_input")
            )
        }
        Slider(
            value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = EmeraldPrimary,
                activeTrackColor = EmeraldPrimary,
                inactiveTrackColor = SurfaceSlateHigh
            ),
            modifier = Modifier.testTag("${tag}_slider")
        )
    }
}

@Composable
private fun RemoteSwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = TextPrimary,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnAccentDark,
                checkedTrackColor = EmeraldPrimary,
                uncheckedThumbColor = TextMuted,
                uncheckedTrackColor = SurfaceSlateHigh
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}
