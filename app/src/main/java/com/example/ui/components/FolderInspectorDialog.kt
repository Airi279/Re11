package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Lock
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AutoexecFolderInfo
import com.example.system.FolderEntry
import com.example.system.FolderInspector
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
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
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun FolderInspectorDialog(
    initialFolders: List<AutoexecFolderInfo>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val quickJumpPaths = remember(initialFolders) {
        val list = linkedSetOf<String>()
        initialFolders.filter { it.safUri == null && it.path.startsWith("/storage/emulated/0/") }
            .forEach { info ->
                File(info.path).parent?.let { list.add(it) }
                list.add(info.path)
            }
        list.add("/storage/emulated/0/Android/data")
        list.toList().take(6)
    }

    var pathInput by remember {
        mutableStateOf(
            quickJumpPaths.firstOrNull() ?: "/storage/emulated/0/Android/data"
        )
    }
    var currentPath by remember { mutableStateOf(pathInput) }
    var entries by remember { mutableStateOf<List<FolderEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var previewTitle by remember { mutableStateOf<String?>(null) }
    var previewContent by remember { mutableStateOf<String?>(null) }

    fun loadDirectory(targetPath: String) {
        val trimmed = targetPath.trim()
        pathInput = trimmed
        isLoading = true
        errorText = null
        statusText = null
        scope.launch {
            val res = FolderInspector.listDirectory(trimmed)
            currentPath = res.path
            pathInput = res.path
            entries = res.entries
            errorText = res.error
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        loadDirectory(currentPath)
    }

    if (previewTitle != null && previewContent != null) {
        AlertDialog(
            onDismissRequest = {
                previewTitle = null
                previewContent = null
            },
            containerColor = SurfaceSlate,
            title = {
                Text(
                    text = previewTitle.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SurfaceSlateHigh,
                    border = BorderStroke(1.dp, WaffleBorder.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    Text(
                        text = previewContent.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp
                        ),
                        color = TextPrimary,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    )
                }
            },
            confirmButton = {
                FilledTonalButton(
                    onClick = {
                        copyTextToClipboard(context, previewTitle ?: "file_preview", previewContent.orEmpty())
                        statusText = "คัดลอกเนื้อหาไฟล์แล้ว"
                        previewTitle = null
                        previewContent = null
                    },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = CyanContainer,
                        contentColor = CyanSecondary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("คัดลอก")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        previewTitle = null
                        previewContent = null
                    }
                ) {
                    Text("ปิด")
                }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceSlate,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                    tint = AmberWarning
                )
                Column {
                    Text(
                        text = "ส่องโครงสร้างโฟลเดอร์",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "ดูรายชื่อไฟล์/ข้อความ และคัดลอกรายงานมาวางในแชทได้",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Path input + Scan + Up
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            FolderInspector.parentPathOf(currentPath)?.let { loadDirectory(it) }
                        },
                        enabled = FolderInspector.parentPathOf(currentPath) != null,
                        modifier = Modifier.testTag("folder_inspector_up_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "ขึ้น 1 ชั้น",
                            tint = CyanSecondary
                        )
                    }
                    OutlinedTextField(
                        value = pathInput,
                        onValueChange = { pathInput = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp
                        ),
                        placeholder = { Text("/storage/emulated/0/...") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("folder_inspector_path_input")
                    )
                    FilledTonalButton(
                        onClick = { loadDirectory(pathInput) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("folder_inspector_scan_button"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = CyanContainer,
                            contentColor = CyanSecondary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "เปิดโฟลเดอร์",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Quick jump chips
                if (quickJumpPaths.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickJumpPaths.forEach { jumpPath ->
                            val chipLabel = jumpPath.substringAfterLast('/').ifBlank { jumpPath }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (currentPath == jumpPath) AmberWarning.copy(alpha = 0.22f)
                                else SurfaceSlateHigh,
                                border = BorderStroke(
                                    1.dp,
                                    if (currentPath == jumpPath) AmberWarning else WaffleBorder.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clickable { loadDirectory(jumpPath) }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = chipLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (currentPath == jumpPath) AmberWarning else TextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                if (statusText != null) {
                    Text(
                        text = statusText.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldPrimary
                    )
                }

                HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.5f))

                // Directory listing
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                ) {
                    when {
                        isLoading -> {
                            CircularProgressIndicator(
                                modifier = Modifier.align(Alignment.Center),
                                color = AmberWarning
                            )
                        }
                        errorText != null -> {
                            Text(
                                text = errorText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberWarning,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(12.dp)
                            )
                        }
                        entries.isEmpty() -> {
                            Text(
                                text = "โฟลเดอร์นี้ว่างเปล่า",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        else -> {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(entries, key = { it.path }) { entry ->
                                    InspectorEntryRow(
                                        entry = entry,
                                        onClick = {
                                            if (entry.isDirectory) {
                                                loadDirectory(entry.path)
                                            } else if (entry.isTextPreviewable) {
                                                scope.launch {
                                                    val res = FolderInspector.readTextPreview(entry.path)
                                                    res.onSuccess { text ->
                                                        previewTitle = entry.name
                                                        previewContent = text
                                                    }.onFailure { err ->
                                                        statusText = err.message ?: "เปิดดูไฟล์ไม่ได้"
                                                    }
                                                }
                                            } else {
                                                statusText = "ไฟล์ไบนารี/รูปภาพ ไม่รองรับเปิดข้อความ (${FolderInspector.formatSize(entry.sizeBytes)})"
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    scope.launch {
                        statusText = "กำลังสร้างรายงาน..."
                        val report = FolderInspector.buildTreeReport(currentPath)
                        copyTextToClipboard(context, "folder_report", report)
                        statusText = "คัดลอกรายงานแล้ว — นำไปวางในแชทได้เลย"
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = OnAccentDark
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("folder_inspector_copy_report_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("คัดลอกรายงาน")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp),
                border = BorderStroke(1.dp, OutlineSubtle)
            ) {
                Text("ปิด", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun InspectorEntryRow(
    entry: FolderEntry,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SurfaceSlateHigh.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, WaffleBorder.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = when {
                    entry.isDirectory -> Icons.Outlined.Folder
                    entry.isTextPreviewable -> Icons.Outlined.Description
                    else -> Icons.Rounded.Lock
                },
                contentDescription = null,
                tint = when {
                    entry.isDirectory -> AmberWarning
                    entry.isTextPreviewable -> CyanSecondary
                    else -> TextMuted
                },
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = if (entry.isDirectory) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (entry.isDirectory) "โฟลเดอร์" else FolderInspector.formatSize(entry.sizeBytes),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = TextMuted
            )
        }
    }
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
