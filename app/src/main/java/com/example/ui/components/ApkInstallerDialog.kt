package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CaramelLight
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.OnAccentDark
import com.example.ui.theme.SurfaceSlateHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WaffleBorder

@Composable
fun ApkInstallerDialog(
    isInstalling: Boolean,
    progressText: String?,
    onInstallFromUris: (List<Uri>, Boolean, Boolean) -> Unit,
    onInstallFromUrl: (String, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var apkUrl by remember { mutableStateOf("") }
    var stopAndRescan by remember { mutableStateOf(true) }
    var uninstallFirst by remember { mutableStateOf(false) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onInstallFromUris(uris, stopAndRescan, uninstallFirst)
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isInstalling) onDismiss() },
        containerColor = BgObsidian,
        shape = RoundedCornerShape(20.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudDownload,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "โหลด / ติดตั้ง APK",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "เลือกไฟล์ .apk ในเครื่อง (เลือกพร้อมกันหลายไฟล์ได้) หรือวางลิงก์ดาวน์โหลดตรง ติดตั้งผ่าน Root (pm install -r -d)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                OutlinedButton(
                    onClick = {
                        pickerLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                    },
                    enabled = !isInstalling,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("apk_pick_files_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("เลือกไฟล์ APK (ติดตั้งทั้งหมด)", color = EmeraldPrimary, fontWeight = FontWeight.SemiBold)
                }

                OutlinedTextField(
                    value = apkUrl,
                    onValueChange = { apkUrl = it },
                    enabled = !isInstalling,
                    singleLine = true,
                    label = { Text("หรือวางลิงก์ APK (https://...)") },
                    placeholder = { Text("https://example.com/app.apk", color = TextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CaramelLight,
                        unfocusedBorderColor = WaffleBorder.copy(alpha = 0.45f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = SurfaceSlateHigh,
                        unfocusedContainerColor = SurfaceSlateHigh
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("apk_url_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = stopAndRescan,
                        onCheckedChange = { if (!isInstalling) stopAndRescan = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = EmeraldPrimary,
                            uncheckedColor = TextMuted
                        )
                    )
                    Text(
                        text = "ปิดตัวโคลนก่อนติดตั้ง + สแกนหาตัวโคลนหลังติดตั้ง",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = uninstallFirst,
                            onCheckedChange = { if (!isInstalling) uninstallFirst = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = CaramelLight,
                                uncheckedColor = TextMuted
                            ),
                            modifier = Modifier.testTag("apk_uninstall_first_checkbox")
                        )
                        Text(
                            text = "ลบตัวเก่าออกก่อน แล้วค่อยลงตัวใหม่",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (uninstallFirst) CaramelLight else TextPrimary
                        )
                    }
                    if (uninstallFirst) {
                        Text(
                            text = "ใช้เวลาอัปเดตแล้วลายเซ็น/เวอร์ชันชน (คุกกี้และข้อมูลล็อกอินเดิมของแพ็กเกจนั้นจะถูกลบ)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(start = 48.dp)
                        )
                    }
                }

                if (isInstalling || !progressText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isInstalling) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = EmeraldPrimary
                                )
                            }
                            Text(
                                text = progressText.orEmpty().ifBlank { "กำลังดำเนินการ..." },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onInstallFromUrl(apkUrl.trim(), stopAndRescan, uninstallFirst) },
                enabled = !isInstalling && apkUrl.trim().isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CaramelLight,
                    contentColor = OnAccentDark
                ),
                modifier = Modifier.testTag("apk_download_install_button")
            ) {
                Text("โหลดและติดตั้ง", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isInstalling
            ) {
                Text("ปิด", color = TextSecondary)
            }
        }
    )
}
