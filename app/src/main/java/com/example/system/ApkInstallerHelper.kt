package com.example.system

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ApkInstallBatchResult(
    val succeeded: Int,
    val total: Int,
    val message: String,
    val details: List<String> = emptyList()
)

object ApkInstallerHelper {

    private const val MAX_APK_BYTES = 700L * 1024L * 1024L
    private const val MAX_REDIRECTS = 5

    private fun isValidApkZipHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val b0 = fis.read()
                val b1 = fis.read()
                b0 == 0x50 && b1 == 0x4B // 'P', 'K'
            }
        }.getOrDefault(false)
    }

    private fun isHttpOrHttpsUrl(raw: String): Boolean {
        val url = runCatching { URL(raw) }.getOrNull() ?: return false
        val scheme = url.protocol.lowercase()
        return (scheme == "https" || scheme == "http") && url.host.isNotBlank()
    }

    private fun queryDisplayName(context: Context, uri: Uri, fallback: String): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
                }
        }.getOrNull() ?: fallback
    }

    private fun shQuote(value: String): String = "'" + value.replace("'", "'\"'\"'") + "'"

    private fun resolvePackageNameFromApk(context: Context, apkFile: File): String? = runCatching {
        val pm = context.packageManager
        val info = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                android.content.pm.PackageManager.PackageInfoFlags.of(0L)
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
        }
        info?.packageName?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private suspend fun installLocalApkViaRoot(
        context: Context,
        apkFile: File,
        label: String,
        uninstallBeforeInstall: Boolean,
        onProgress: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!isValidApkZipHeader(apkFile)) {
            return@withContext Result.failure(IllegalStateException("$label: ไฟล์ไม่ใช่ APK ที่สมบูรณ์"))
        }
        val pkgName = resolvePackageNameFromApk(context, apkFile)
        if (pkgName != null && pkgName == context.packageName) {
            return@withContext Result.failure(IllegalStateException("$label: ข้ามการติดตั้งทับแอปหลัก Ice Cream"))
        }
        var uninstalledOld = false
        if (uninstallBeforeInstall && pkgName != null && RootHelper.isValidPackageName(pkgName)) {
            onProgress("กำลังลบตัวเก่า: $pkgName")
            val rmRes = RootHelper.runSuCommand("pm uninstall ${shQuote(pkgName)} 2>&1 || true", timeoutSec = 45L)
            uninstalledOld = rmRes.output.contains("Success", ignoreCase = true)
        }
        val remotePath = "/data/local/tmp/ice_install_${System.currentTimeMillis()}_${apkFile.name.hashCode() and 0x7FFF}.apk"
        val qLocal = shQuote(apkFile.absolutePath)
        val qRemote = shQuote(remotePath)
        try {
            val cmd = "cp $qLocal $qRemote && chmod 644 $qRemote && pm install -r -d $qRemote 2>&1"
            val res = RootHelper.runSuCommand(cmd, timeoutSec = 180L)
            val out = res.output.trim()
            if (res.exitCode == 0 && out.contains("Success", ignoreCase = true)) {
                val note = if (uninstalledOld) " (ลบตัวเก่าแล้วลงใหม่สำเร็จ)" else " (ติดตั้งสำเร็จ)"
                Result.success("$label$note")
            } else {
                val signatureMismatch = out.contains("INSTALL_FAILED_UPDATE_INCOMPATIBLE", ignoreCase = true) ||
                    out.contains("INSTALL_FAILED_VERSION_DOWNGRADE", ignoreCase = true) ||
                    out.contains("INSTALL_FAILED_SHARED_USER_INCOMPATIBLE", ignoreCase = true)
                val shortErr = if (signatureMismatch && !uninstallBeforeInstall) {
                    "ลายเซ็น/เวอร์ชันชนกับตัวเดิม — เปิดตัวเลือก 'ลบตัวเก่าออกก่อน' แล้วลองใหม่"
                } else {
                    out.lineSequence()
                        .firstOrNull {
                            it.contains("Failure", ignoreCase = true) ||
                                it.contains("INSTALL_FAILED", ignoreCase = true) ||
                                it.contains("Error", ignoreCase = true)
                        }
                        ?.trim()
                        ?.take(120)
                        ?: out.take(120).ifBlank { "ติดตั้งไม่สำเร็จ (exit ${res.exitCode})" }
                }
                Result.failure(IllegalStateException("$label: $shortErr"))
            }
        } finally {
            RootHelper.runSuCommand("rm -f $qRemote", timeoutSec = 6L)
        }
    }

    suspend fun installFromUris(
        context: Context,
        uris: List<Uri>,
        uninstallBeforeInstall: Boolean = false,
        onProgress: (String) -> Unit
    ): ApkInstallBatchResult = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            return@withContext ApkInstallBatchResult(0, 0, "ยังไม่ได้เลือกไฟล์ APK")
        }
        val details = mutableListOf<String>()
        var okCount = 0
        val tempDir = File(context.cacheDir, "apk_install_tmp").apply { mkdirs() }
        try {
            uris.forEachIndexed { idx, uri ->
                val label = queryDisplayName(context, uri, "app_${idx + 1}.apk")
                onProgress("กำลังเตรียมไฟล์ ${idx + 1}/${uris.size}: $label")
                val localFile = File(tempDir, "pkg_${System.currentTimeMillis()}_$idx.apk")
                try {
                    val copied = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(localFile).use { output ->
                                val buf = ByteArray(64 * 1024)
                                var total = 0L
                                while (true) {
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    total += n
                                    if (total > MAX_APK_BYTES) {
                                        error("ไฟล์ใหญ่เกิน 700 MB")
                                    }
                                    output.write(buf, 0, n)
                                }
                            }
                        } ?: error("เปิดอ่านไฟล์ไม่ได้")
                    }
                    if (copied.isFailure) {
                        details.add("$label: ${copied.exceptionOrNull()?.message ?: "อ่านไฟล์ไม่สำเร็จ"}")
                        return@forEachIndexed
                    }
                    onProgress("กำลังติดตั้ง ${idx + 1}/${uris.size}: $label")
                    installLocalApkViaRoot(
                        context = context,
                        apkFile = localFile,
                        label = label,
                        uninstallBeforeInstall = uninstallBeforeInstall,
                        onProgress = onProgress
                    ).onSuccess {
                        okCount++
                        details.add(it)
                    }.onFailure { err ->
                        details.add(err.message ?: "$label: ติดตั้งไม่สำเร็จ")
                    }
                } finally {
                    runCatching { localFile.delete() }
                }
            }
        } finally {
            runCatching { tempDir.deleteRecursively() }
        }
        val summary = if (okCount == uris.size) {
            "ติดตั้ง APK สำเร็จ $okCount/${uris.size} ไฟล์"
        } else {
            val firstErr = details.firstOrNull { !it.contains("สำเร็จ") }.orEmpty()
            "ติดตั้งสำเร็จ $okCount/${uris.size} ไฟล์" + if (firstErr.isNotBlank()) " ($firstErr)" else ""
        }
        ApkInstallBatchResult(okCount, uris.size, summary, details)
    }

    suspend fun downloadAndInstallFromUrl(
        context: Context,
        rawUrl: String,
        uninstallBeforeInstall: Boolean = false,
        onProgress: (String) -> Unit
    ): ApkInstallBatchResult = withContext(Dispatchers.IO) {
        val startUrl = rawUrl.trim()
        if (!isHttpOrHttpsUrl(startUrl)) {
            return@withContext ApkInstallBatchResult(0, 1, "ลิงก์ไม่ถูกต้อง (รองรับเฉพาะ http:// หรือ https://)")
        }
        val tempDir = File(context.cacheDir, "apk_install_tmp").apply { mkdirs() }
        val localFile = File(tempDir, "dl_${System.currentTimeMillis()}.apk")
        try {
            var currentUrl = startUrl
            var conn: HttpURLConnection? = null
            var redirects = 0
            while (true) {
                if (!isHttpOrHttpsUrl(currentUrl)) {
                    return@withContext ApkInstallBatchResult(0, 1, "ลิงก์ปลายทางไม่ปลอดภัย/ไม่ถูกต้อง")
                }
                val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
                }
                val code = c.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = c.getHeaderField("Location").orEmpty().trim()
                    c.disconnect()
                    if (loc.isEmpty() || ++redirects > MAX_REDIRECTS) {
                        return@withContext ApkInstallBatchResult(0, 1, "ลิงก์เปลี่ยนเส้นทางมากเกินไปหรือว่าง")
                    }
                    currentUrl = runCatching { URL(URL(currentUrl), loc).toString() }.getOrDefault(loc)
                    continue
                }
                conn = c
                break
            }

            val activeConn = conn ?: return@withContext ApkInstallBatchResult(0, 1, "เชื่อมต่อดาวน์โหลดไม่สำเร็จ")
            try {
                val code = activeConn.responseCode
                if (code !in 200..299) {
                    return@withContext ApkInstallBatchResult(0, 1, "ดาวน์โหลดไม่สำเร็จ (HTTP $code)")
                }
                val totalBytes = activeConn.contentLengthLong
                if (totalBytes > MAX_APK_BYTES) {
                    return@withContext ApkInstallBatchResult(0, 1, "ไฟล์ APK ใหญ่เกิน 700 MB")
                }
                activeConn.inputStream.use { input ->
                    FileOutputStream(localFile).use { output ->
                        val buf = ByteArray(64 * 1024)
                        var downloaded = 0L
                        var lastReportMs = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            downloaded += n
                            if (downloaded > MAX_APK_BYTES) {
                                return@withContext ApkInstallBatchResult(0, 1, "ไฟล์ APK ใหญ่เกิน 700 MB")
                            }
                            output.write(buf, 0, n)
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 250L) {
                                lastReportMs = now
                                val mb = downloaded / (1024 * 1024)
                                val msg = if (totalBytes > 0L) {
                                    val pct = ((downloaded * 100L) / totalBytes).coerceIn(0L, 100L)
                                    val totalMb = totalBytes / (1024 * 1024)
                                    "กำลังดาวน์โหลด $pct% ($mb/$totalMb MB)"
                                } else {
                                    "กำลังดาวน์โหลด $mb MB"
                                }
                                onProgress(msg)
                            }
                        }
                    }
                }
            } finally {
                activeConn.disconnect()
            }

            val label = currentUrl.substringAfterLast('/').substringBefore('?').ifBlank { "downloaded.apk" }
            onProgress("ดาวน์โหลดเสร็จแล้ว กำลังติดตั้ง $label...")
            val res = installLocalApkViaRoot(
                context = context,
                apkFile = localFile,
                label = label,
                uninstallBeforeInstall = uninstallBeforeInstall,
                onProgress = onProgress
            )
            res.fold(
                onSuccess = { ApkInstallBatchResult(1, 1, it, listOf(it)) },
                onFailure = { err ->
                    val msg = err.message ?: "ติดตั้งไม่สำเร็จ"
                    ApkInstallBatchResult(0, 1, msg, listOf(msg))
                }
            )
        } catch (e: Exception) {
            ApkInstallBatchResult(0, 1, "ดาวน์โหลดไม่สำเร็จ: ${e.message ?: "เกิดข้อผิดพลาด"}")
        } finally {
            runCatching { localFile.delete() }
            runCatching { tempDir.deleteRecursively() }
        }
    }
}
