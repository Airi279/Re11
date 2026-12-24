package com.example.system

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import com.example.data.CloneAccount
import com.example.data.CookieBatchResult
import com.example.data.CookieCopyFormat
import com.example.data.CookieInjectResult
import com.example.data.WindowTileResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.ceil
import kotlin.math.sqrt

object RootHelper {

    private const val TEMP_DB_PATH = "/data/local/tmp/temp_cookies.db"
    private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z0-9._]+$")
    private val TASK_ID_REGEX = Regex("""(?:#|taskId=)(\d+)""")
    private val STRICT_TASK_ID_REGEX = Regex("""(?:Task\{[0-9a-fA-F]+\s+#|\btaskId=)(\d+)""")

    private fun cookieDbCandidates(packageName: String): List<String> = listOf(
        "/data/data/$packageName/app_webview/Default/Cookies",
        "/data/data/$packageName/WebView/Default/Cookies"
    )

    private fun isValidPackageName(pkg: String): Boolean =
        pkg.length in 3..150 && PACKAGE_NAME_REGEX.matches(pkg)

    private fun shQuote(value: String): String =
        "'" + value.replace("'", "'\"'\"'") + "'"

    data class ShellResult(val exitCode: Int, val output: String)

    fun runSuCommand(command: String, timeoutSec: Long = 10L): ShellResult {
        return try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return ShellResult(-1, "timeout")
            }
            val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
            ShellResult(process.exitValue(), output)
        } catch (e: Exception) {
            ShellResult(-1, e.message ?: "su failed")
        }
    }

    suspend fun isRooted(): Boolean = withContext(Dispatchers.IO) {
        val result = runSuCommand("id", timeoutSec = 5L)
        result.exitCode == 0 && result.output.contains("uid=0")
    }

    suspend fun isProcessRunning(packageName: String): Boolean = withContext(Dispatchers.IO) {
        if (!isValidPackageName(packageName)) return@withContext false
        val qPkg = shQuote(packageName)
        val pidofRes = runSuCommand("pidof $qPkg", timeoutSec = 4L)
        if (pidofRes.exitCode == 0 && pidofRes.output.isNotBlank()) return@withContext true
        val psRes = runSuCommand("ps -A -o NAME | grep -Fx $qPkg", timeoutSec = 4L)
        psRes.exitCode == 0 && psRes.output.isNotBlank()
    }

    suspend fun forceStopPackage(packageName: String): Boolean = withContext(Dispatchers.IO) {
        if (!isValidPackageName(packageName)) return@withContext false
        val res = runSuCommand("am force-stop ${shQuote(packageName)}", timeoutSec = 6L)
        res.exitCode == 0
    }

    /**
     * Enables Android Freeform Multi-Window flags via Root so all clones can be resized & tiled.
     */
    fun enableFreeformWindowSupport(): Boolean {
        val cmd = listOf(
            "settings put global enable_freeform_support 1",
            "settings put global force_resizable_activities 1",
            "settings put global enable_non_resizable_multi_window 1"
        ).joinToString("; ")
        return runSuCommand(cmd, timeoutSec = 6L).exitCode == 0
    }

    /**
     * Calculates evenly distributed grid Rect bounds matching the real device display dimensions.
     */
    fun computeGridBounds(context: Context, count: Int): List<Rect> {
        if (count <= 0) return emptyList()
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val (screenW, screenH) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            val w = if (bounds.width() > 0) bounds.width() else 1080
            val h = if (bounds.height() > 0) bounds.height() else 1920
            w to h
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay?.getRealMetrics(dm)
            val w = if (dm.widthPixels > 0) dm.widthPixels else 1080
            val h = if (dm.heightPixels > 0) dm.heightPixels else 1920
            w to h
        }

        // Safe vertical margins for status bar / floating bar / nav bar
        val topMargin = (screenH * 0.04f).toInt()
        val bottomMargin = (screenH * 0.06f).toInt()
        val usableH = (screenH - topMargin - bottomMargin).coerceAtLeast(400)

        val isLandscape = screenW > screenH
        val cols: Int
        val rows: Int
        when {
            count == 1 -> {
                cols = 1; rows = 1
            }
            count == 2 -> {
                if (isLandscape) { cols = 2; rows = 1 } else { cols = 1; rows = 2 }
            }
            count <= 4 -> {
                cols = 2; rows = 2
            }
            else -> {
                val base = ceil(sqrt(count.toDouble())).toInt()
                if (isLandscape) {
                    cols = base
                    rows = ceil(count.toDouble() / cols).toInt()
                } else {
                    rows = base
                    cols = ceil(count.toDouble() / rows).toInt()
                }
            }
        }

        val gap = 6
        val cellW = ((screenW - gap * (cols + 1)) / cols).coerceAtLeast(240)
        val cellH = ((usableH - gap * (rows + 1)) / rows).coerceAtLeast(240)

        return List(count) { index ->
            val r = index / cols
            val c = index % cols
            val left = (gap + c * (cellW + gap)).coerceAtMost((screenW - cellW).coerceAtLeast(0))
            val top = (topMargin + gap + r * (cellH + gap)).coerceAtMost((screenH - cellH).coerceAtLeast(0))
            val right = (left + cellW).coerceAtMost(screenW)
            val bottom = (top + cellH).coerceAtMost(screenH)
            Rect(left, top, right, bottom)
        }
    }

    /**
     * Forces a known Android Task ID into resizable Freeform windowingMode (5)
     * and resizes it to the target Rect bounds without masking failures.
     */
    fun resizeTaskBounds(taskId: Int, bounds: Rect): Boolean {
        if (taskId <= 0) return false
        val l = bounds.left
        val t = bounds.top
        val r = bounds.right
        val b = bounds.bottom

        // Single su invocation for speed: enable resizeable, enter Freeform mode (5), then resize
        val batchCmd = buildString {
            append("am task resizeable ").append(taskId).append(" 2 >/dev/null 2>&1 || ")
            append("cmd activity task resizeable ").append(taskId).append(" 2 >/dev/null 2>&1 || true; ")
            append("am task set-windowing-mode ").append(taskId).append(" 5 >/dev/null 2>&1 || ")
            append("cmd activity task set-windowing-mode ").append(taskId).append(" 5 >/dev/null 2>&1 || true; ")
            append("am task resize ").append(taskId).append(" $l $t $r $b 2>&1 || ")
            append("cmd activity task resize ").append(taskId).append(" $l $t $r $b 2>&1")
        }
        val batchRes = runSuCommand(batchCmd, timeoutSec = 7L)
        if (isResizeSuccess(batchRes)) return true

        // Fallback for older Android 10/11 builds requiring an explicit freeform stack move
        val fallbackCmd = buildString {
            append("FF_STACK=$(am stack list 2>/dev/null | grep -m1 'windowingMode=5' | sed -n 's/.*Stack id=\\([0-9]*\\).*/\\1/p'); ")
            append("if [ -n \"${'$'}FF_STACK\" ]; then am stack move-task ").append(taskId).append(" \"${'$'}FF_STACK\" true >/dev/null 2>&1 || true; fi; ")
            append("am task set-windowing-mode ").append(taskId).append(" 5 >/dev/null 2>&1 || true; ")
            append("cmd activity task resize ").append(taskId).append(" $l $t $r $b 2>&1")
        }
        return isResizeSuccess(runSuCommand(fallbackCmd, timeoutSec = 7L))
    }

    /**
     * Finds the Android Task ID for a package name, forces Freeform windowingMode (5),
     * and resizes it to the target Rect bounds without masking failures.
     */
    fun resizePackageTaskBounds(packageName: String, bounds: Rect): Boolean {
        if (!isValidPackageName(packageName)) return false
        val taskId = findTaskIdForPackage(packageName) ?: return false
        return resizeTaskBounds(taskId, bounds)
    }

    private fun isResizeSuccess(res: ShellResult): Boolean {
        if (res.exitCode != 0) return false
        val out = res.output.lowercase()
        return !out.contains("unknown command") &&
            !out.contains("error") &&
            !out.contains("exception") &&
            !out.contains("failed")
    }

    private fun buildPackageBoundaryRegex(packageName: String): Regex =
        Regex("(?<![A-Za-z0-9._])${Regex.escape(packageName)}(?![A-Za-z0-9._])")

    private fun parseTaskIdsFromDump(
        dumpOutput: String,
        targets: Map<String, Regex>
    ): Map<String, Int> {
        val found = mutableMapOf<String, Int>()
        if (dumpOutput.isBlank() || targets.isEmpty()) return found

        val lines = dumpOutput.lineSequence()
        var currentTaskId: Int? = null
        var isHomeTask = false
        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.contains("Task{") || trimmed.startsWith("* Task") || trimmed.contains("taskId=")) {
                val id = STRICT_TASK_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: TASK_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (id != null && id > 0) {
                    currentTaskId = id
                    isHomeTask = trimmed.contains("type=home", ignoreCase = true)
                }
            }
            val tid = currentTaskId ?: continue
            if (isHomeTask) continue

            val looksLikeTaskMatch = trimmed.contains("Task{") ||
                trimmed.contains("A=") ||
                trimmed.contains("topActivity=") ||
                trimmed.contains("origActivity=") ||
                trimmed.contains("realActivity=") ||
                trimmed.contains("baseIntent=") ||
                trimmed.contains("Affinity=") ||
                trimmed.contains("taskId=") ||
                trimmed.contains("cmp=")
            if (!looksLikeTaskMatch) continue

            for ((pkg, regex) in targets) {
                if (!found.containsKey(pkg) && regex.containsMatchIn(trimmed)) {
                    found[pkg] = tid
                }
            }
            if (found.size == targets.size) break
        }
        return found
    }

    private fun extractTaskIdsByPackage(packageNames: List<String>): Map<String, Int> {
        val valid = packageNames.filter { isValidPackageName(it) }.distinct()
        if (valid.isEmpty()) return emptyMap()
        val targets = valid.associateWith { buildPackageBoundaryRegex(it) }

        val activitiesDump = runSuCommand("dumpsys activity activities", timeoutSec = 8L)
        val result = mutableMapOf<String, Int>()
        if (activitiesDump.exitCode == 0 && activitiesDump.output.isNotBlank()) {
            result.putAll(parseTaskIdsFromDump(activitiesDump.output, targets))
        }

        // Fallback for ROMs where recently spawned tasks appear in stack list or recents first
        if (result.size < targets.size) {
            val remaining = targets.filterKeys { !result.containsKey(it) }
            val fallbackDump = runSuCommand(
                "am stack list 2>/dev/null || cmd activity stack list 2>/dev/null; dumpsys activity recents 2>/dev/null",
                timeoutSec = 8L
            )
            if (fallbackDump.exitCode == 0 && fallbackDump.output.isNotBlank()) {
                result.putAll(parseTaskIdsFromDump(fallbackDump.output, remaining))
            }
        }
        return result
    }

    private fun findTaskIdForPackage(packageName: String): Int? =
        extractTaskIdsByPackage(listOf(packageName))[packageName]

    /**
     * Automatically tiles & resizes every running/enabled clone window into a clean screen grid.
     */
    suspend fun tileCloneWindows(
        context: Context,
        packageNames: List<String>
    ): WindowTileResult = withContext(Dispatchers.IO) {
        if (packageNames.isEmpty()) {
            return@withContext WindowTileResult(false, 0, "ยังไม่มีตัวโคลนที่เปิดใช้งาน")
        }
        if (!isRooted()) {
            return@withContext WindowTileResult(
                false,
                0,
                "ต้องใช้สิทธิ์ Root (su) เพื่อจัดขนาดและเรียงหน้าต่าง Freeform อัตโนมัติ"
            )
        }

        enableFreeformWindowSupport()
        val gridBounds = computeGridBounds(context, packageNames.size)
        val taskIds = extractTaskIdsByPackage(packageNames)
        var tiled = 0
        var foundTasks = 0
        packageNames.forEachIndexed { idx, pkg ->
            val bounds = gridBounds[idx]
            val taskId = taskIds[pkg]
            if (taskId != null) {
                foundTasks++
                if (resizeTaskBounds(taskId, bounds)) {
                    tiled++
                }
            }
        }
        when {
            tiled > 0 -> WindowTileResult(
                true,
                tiled,
                "จัดขนาดและเรียงหน้าต่างพอดีจอแล้ว $tiled/${packageNames.size} จอ"
            )
            foundTasks == 0 -> WindowTileResult(
                false,
                0,
                "ยังไม่พบหน้าต่างเกมที่เปิดอยู่ (กรุณาเปิดเกมก่อนแล้วลองจัดจออีกครั้ง)"
            )
            else -> WindowTileResult(
                false,
                0,
                "พบ $foundTasks จอ แต่ ROM/Cloud Phone ไม่ยอมย่อหน้าต่าง (ลองรีบูตเครื่อง 1 ครั้งหลังเปิดโหมด Freeform)"
            )
        }
    }

    /**
     * Patches Roblox GlobalBasicSettings_13.xml via Root to enforce lowest graphics & muted audio automatically.
     */
    suspend fun applyRobloxLowGraphicsAndMute(
        packageName: String,
        lowGraphics: Boolean,
        muteAudio: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isValidPackageName(packageName)) return@withContext false
        if (!lowGraphics && !muteAudio) return@withContext true

        val settingsPaths = listOf(
            "/data/data/$packageName/files/appData/GlobalBasicSettings_13.xml",
            "/data/data/$packageName/files/GlobalBasicSettings_13.xml"
        )
        val sedCommands = buildList {
            if (lowGraphics) {
                add("""sed -i 's/<token name="SavedQualityLevel">[0-9]*<\/token>/<token name="SavedQualityLevel">1<\/token>/g' "${'$'}F"""")
                add("""sed -i 's/<int name="GraphicsQualityLevel">[0-9]*<\/int>/<int name="GraphicsQualityLevel">1<\/int>/g' "${'$'}F"""")
                add("""sed -i 's/<int name="PerformanceStats">[a-z]*<\/int>/<int name="PerformanceStats">false<\/int>/g' "${'$'}F"""")
                add("""sed -i 's/<bool name="ReducedMotion">false<\/bool>/<bool name="ReducedMotion">true<\/bool>/g' "${'$'}F"""")
            }
            if (muteAudio) {
                add("""sed -i 's/<float name="MasterVolume">[0-9.]*<\/float>/<float name="MasterVolume">0<\/float>/g' "${'$'}F"""")
                add("""sed -i 's/<bool name="MasterVolumeMuted">false<\/bool>/<bool name="MasterVolumeMuted">true<\/bool>/g' "${'$'}F"""")
            }
        }.joinToString(" && ")

        var applied = false
        for (path in settingsPaths) {
            val cmd = """
                F=${shQuote(path)}
                if [ -f "${'$'}F" ]; then
                    $sedCommands
                    echo UPDATED
                fi
            """.trimIndent()
            val res = runSuCommand(cmd, timeoutSec = 5L)
            if (res.output.contains("UPDATED")) {
                applied = true
            }
        }
        applied
    }

    /**
     * Copies target clone's Cookies DB -> /data/local/tmp/temp_cookies.db via su
     * (prevents SQLite Database Locked while the game is running), reads .ROBLOSECURITY,
     * and deletes temporary files unconditionally.
     */
    suspend fun extractRobloSecurityCookie(
        context: Context,
        packageName: String
    ): String? = withContext(Dispatchers.IO) {
        if (!isValidPackageName(packageName)) return@withContext null
        val localCacheDb = File(context.cacheDir, "cookie_read_${System.nanoTime()}.db")
        try {
            val existingDbPath = findExistingCookieDb(packageName) ?: return@withContext null
            val qSrc = shQuote(existingDbPath)
            val qTmp = shQuote(TEMP_DB_PATH)

            val copyCmd = """
                rm -f $qTmp ${qTmp}-wal ${qTmp}-shm &&
                cp -f $qSrc $qTmp &&
                ( [ -f ${qSrc}-wal ] && cp -f ${qSrc}-wal ${qTmp}-wal || true ) &&
                ( [ -f ${qSrc}-shm ] && cp -f ${qSrc}-shm ${qTmp}-shm || true ) &&
                chmod 644 $qTmp ${qTmp}-wal ${qTmp}-shm 2>/dev/null || true
            """.trimIndent()
            val copyRes = runSuCommand(copyCmd, timeoutSec = 8L)
            if (copyRes.exitCode != 0) return@withContext null

            val directRead = readCookieFromSqliteFile(File(TEMP_DB_PATH))
            if (!directRead.isNullOrBlank()) return@withContext directRead

            val qLocal = shQuote(localCacheDb.absolutePath)
            val uid = android.os.Process.myUid()
            val mirrorCmd = """
                cp -f $qTmp $qLocal &&
                ( [ -f ${qTmp}-wal ] && cp -f ${qTmp}-wal ${qLocal}-wal || true ) &&
                ( [ -f ${qTmp}-shm ] && cp -f ${qTmp}-shm ${qLocal}-shm || true ) &&
                chown $uid:$uid $qLocal ${qLocal}-wal ${qLocal}-shm 2>/dev/null || true &&
                chmod 600 $qLocal ${qLocal}-wal ${qLocal}-shm 2>/dev/null || true
            """.trimIndent()
            val mirrorRes = runSuCommand(mirrorCmd, timeoutSec = 8L)
            if (mirrorRes.exitCode == 0 && localCacheDb.exists()) {
                return@withContext readCookieFromSqliteFile(localCacheDb)
            }
            null
        } finally {
            cleanupTempCookies(localCacheDb)
        }
    }

    suspend fun extractSelectedCookies(
        context: Context,
        accounts: List<CloneAccount>,
        format: CookieCopyFormat
    ): CookieBatchResult = withContext(Dispatchers.IO) {
        val selected = accounts.filter { it.selectedForBatch }
        val lines = mutableListOf<String>()
        val failed = mutableListOf<String>()
        val byPackage = mutableMapOf<String, String>()

        for (account in selected) {
            val cookie = extractRobloSecurityCookie(context, account.packageName)
            if (!cookie.isNullOrBlank()) {
                byPackage[account.packageName] = cookie
                val formatted = when (format) {
                    CookieCopyFormat.COOKIE_ONLY -> cookie
                    CookieCopyFormat.USER_AND_COOKIE -> {
                        val label = account.robloxUsername.ifBlank { account.packageName }
                        "$label:$cookie"
                    }
                }
                lines.add(formatted)
            } else {
                failed.add(account.packageName)
            }
        }

        CookieBatchResult(
            extractedCount = lines.size,
            failedPackages = failed,
            clipboardText = lines.joinToString("\n"),
            extractedByPackage = byPackage
        )
    }

    /**
     * Injects .ROBLOSECURITY into the specified clone's Cookies DB.
     */
    suspend fun injectRobloSecurityCookie(
        context: Context,
        packageName: String,
        rawCookie: String
    ): CookieInjectResult = withContext(Dispatchers.IO) {
        if (!isValidPackageName(packageName)) {
            return@withContext CookieInjectResult(false, "ชื่อ Package Name ไม่ถูกต้อง")
        }
        val cookie = rawCookie.trim()
            .removePrefix(".ROBLOSECURITY=")
            .trim()
        if (cookie.length < 20) {
            return@withContext CookieInjectResult(false, "รูปแบบคุกกี้ .ROBLOSECURITY สั้นเกินไปหรือไม่ถูกต้อง")
        }
        if (!isRooted()) {
            return@withContext CookieInjectResult(false, "ไม่พบสิทธิ์ Root (su) สำหรับเขียนฐานข้อมูล Cookies")
        }

        val stagedFile = File(context.cacheDir, "cookie_inject_${System.nanoTime()}.db")
        try {
            // Freshly installed Roblox clones have no WebView Cookies DB until opened once.
            val existingDb = findExistingCookieDb(packageName)
            if (existingDb == null) {
                ensureAppInitialized(context, packageName)
            }
            val targetDbPath = findExistingCookieDb(packageName)
                ?: "/data/data/$packageName/app_webview/Default/Cookies"

            runSuCommand("am force-stop ${shQuote(packageName)}", timeoutSec = 6L)

            val qTarget = shQuote(targetDbPath)
            val qStaged = shQuote(stagedFile.absolutePath)
            val appUid = android.os.Process.myUid()

            val existsRes = runSuCommand("[ -f $qTarget ] && echo OK || echo MISSING", timeoutSec = 4L)
            if (existsRes.output.contains("OK")) {
                val pullCmd = """
                    cp -f $qTarget $qStaged &&
                    ( [ -f ${qTarget}-wal ] && cp -f ${qTarget}-wal ${qStaged}-wal || true ) &&
                    ( [ -f ${qTarget}-shm ] && cp -f ${qTarget}-shm ${qStaged}-shm || true ) &&
                    chown $appUid:$appUid $qStaged ${qStaged}-wal ${qStaged}-shm 2>/dev/null || true &&
                    chmod 600 $qStaged ${qStaged}-wal ${qStaged}-shm 2>/dev/null || true
                """.trimIndent()
                runSuCommand(pullCmd, timeoutSec = 8L)
            }

            val db = SQLiteDatabase.openOrCreateDatabase(stagedFile, null)
            db.use { sqlite ->
                val cols = getTableColumns(sqlite, "cookies")
                if (cols.isEmpty()) {
                    sqlite.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS cookies (
                            creation_utc INTEGER NOT NULL,
                            host_key TEXT NOT NULL,
                            name TEXT NOT NULL,
                            value TEXT NOT NULL,
                            path TEXT NOT NULL,
                            expires_utc INTEGER NOT NULL,
                            is_secure INTEGER NOT NULL,
                            is_httponly INTEGER NOT NULL,
                            last_access_utc INTEGER NOT NULL,
                            has_expires INTEGER NOT NULL DEFAULT 1,
                            is_persistent INTEGER NOT NULL DEFAULT 1,
                            priority INTEGER NOT NULL DEFAULT 1,
                            encrypted_value BLOB DEFAULT '',
                            samesite INTEGER NOT NULL DEFAULT -1,
                            source_scheme INTEGER NOT NULL DEFAULT 2,
                            source_port INTEGER NOT NULL DEFAULT 443,
                            last_update_utc INTEGER NOT NULL DEFAULT 0,
                            top_frame_site_key TEXT NOT NULL DEFAULT ''
                        )
                        """.trimIndent()
                    )
                }

                val updatedCols = getTableColumns(sqlite, "cookies")
                val nowWebKit = (System.currentTimeMillis() / 1000L + 11644473600L) * 1_000_000L
                val expiresWebKit = nowWebKit + (365L * 24L * 3600L * 1_000_000L)

                sqlite.beginTransaction()
                try {
                    sqlite.delete(
                        "cookies",
                        "name = ? AND (host_key LIKE ? OR host_key = ?)",
                        arrayOf(".ROBLOSECURITY", "%.roblox.com", "roblox.com")
                    )

                    val values = ContentValues()
                    fun putIfExists(col: String, action: () -> Unit) {
                        if (updatedCols.contains(col)) action()
                    }
                    putIfExists("creation_utc") { values.put("creation_utc", nowWebKit) }
                    putIfExists("host_key") { values.put("host_key", ".roblox.com") }
                    putIfExists("name") { values.put("name", ".ROBLOSECURITY") }
                    putIfExists("value") { values.put("value", cookie) }
                    putIfExists("path") { values.put("path", "/") }
                    putIfExists("expires_utc") { values.put("expires_utc", expiresWebKit) }
                    putIfExists("is_secure") { values.put("is_secure", 1) }
                    putIfExists("is_httponly") { values.put("is_httponly", 1) }
                    putIfExists("last_access_utc") { values.put("last_access_utc", nowWebKit) }
                    putIfExists("has_expires") { values.put("has_expires", 1) }
                    putIfExists("is_persistent") { values.put("is_persistent", 1) }
                    putIfExists("priority") { values.put("priority", 1) }
                    putIfExists("encrypted_value") { values.put("encrypted_value", ByteArray(0)) }
                    putIfExists("samesite") { values.put("samesite", 0) }
                    putIfExists("source_scheme") { values.put("source_scheme", 2) }
                    putIfExists("source_port") { values.put("source_port", 443) }
                    putIfExists("last_update_utc") { values.put("last_update_utc", nowWebKit) }
                    putIfExists("top_frame_site_key") { values.put("top_frame_site_key", "") }
                    putIfExists("source_type") { values.put("source_type", 1) }
                    putIfExists("has_cross_site_ancestor") { values.put("has_cross_site_ancestor", 0) }

                    sqlite.insertOrThrow("cookies", null, values)
                    sqlite.setTransactionSuccessful()
                } finally {
                    sqlite.endTransaction()
                }
            }

            val parentDir = File(targetDbPath).parent ?: "/data/data/$packageName/app_webview/Default"
            val qParent = shQuote(parentDir)
            val qTmp = shQuote(TEMP_DB_PATH)
            val pushCmd = """
                mkdir -p $qParent &&
                OWNER=${'$'}(stat -c '%u:%g' /data/data/${shQuote(packageName)} 2>/dev/null || echo '0:0') &&
                cp -f $qStaged $qTmp &&
                cp -f $qTmp $qTarget &&
                rm -f ${qTarget}-wal ${qTarget}-shm &&
                chown ${'$'}OWNER $qTarget &&
                chmod 660 $qTarget &&
                restorecon $qTarget 2>/dev/null || true
            """.trimIndent()
            val pushRes = runSuCommand(pushCmd, timeoutSec = 10L)
            if (pushRes.exitCode != 0) {
                return@withContext CookieInjectResult(false, "เขียนไฟล์กลับไม่สำเร็จ: ${pushRes.output}")
            }

            // Double-check the cookie DB actually contains .ROBLOSECURITY after writing
            val verified = hasRobloSecurityCookie(context, packageName)
            if (!verified) {
                return@withContext CookieInjectResult(false, "เขียนคุกกี้ลง $packageName แล้วแต่ตรวจสอบไม่พบค่า (อาจต้องเปิดแอปเอง 1 ครั้งก่อน)")
            }

            CookieInjectResult(
                success = true,
                message = "Inject คุกกี้ลง $packageName สำเร็จและตรวจสอบผ่านแล้ว"
            )
        } catch (e: Exception) {
            CookieInjectResult(false, "เกิดข้อผิดพลาด: ${e.message ?: "unknown"}")
        } finally {
            cleanupTempCookies(stagedFile)
        }
    }

    /**
     * Fast Root check confirming whether a non-empty .ROBLOSECURITY cookie still exists
     * in the clone's WebView Cookies SQLite DB. Used to distinguish Executor Key prompts
     * (cookie intact) from session-logout / verification walls (cookie missing/cleared).
     */
    suspend fun hasRobloSecurityCookie(
        context: Context,
        packageName: String
    ): Boolean = withContext(Dispatchers.IO) {
        !extractRobloSecurityCookie(context, packageName).isNullOrBlank()
    }

    /**
     * Stops the clone package via `am force-stop`, removes `.ROBLOSECURITY` rows from its
     * Cookies SQLite database using parameterized SQLite deletion, restores ownership/permissions,
     * and cleans up all temporary files.
     */
    suspend fun forceStopAndClearCookie(
        context: Context,
        packageName: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isValidPackageName(packageName)) return@withContext false
        if (!isRooted()) return@withContext false

        val stagedFile = File(context.cacheDir, "cookie_clear_${System.nanoTime()}.db")
        try {
            runSuCommand("am force-stop ${shQuote(packageName)}", timeoutSec = 6L)

            val targetDbPath = findExistingCookieDb(packageName) ?: return@withContext true
            val qTarget = shQuote(targetDbPath)
            val qStaged = shQuote(stagedFile.absolutePath)
            val appUid = android.os.Process.myUid()

            val pullCmd = """
                cp -f $qTarget $qStaged &&
                ( [ -f ${qTarget}-wal ] && cp -f ${qTarget}-wal ${qStaged}-wal || true ) &&
                ( [ -f ${qTarget}-shm ] && cp -f ${qTarget}-shm ${qStaged}-shm || true ) &&
                chown $appUid:$appUid $qStaged ${qStaged}-wal ${qStaged}-shm 2>/dev/null || true &&
                chmod 600 $qStaged ${qStaged}-wal ${qStaged}-shm 2>/dev/null || true
            """.trimIndent()
            if (runSuCommand(pullCmd, timeoutSec = 8L).exitCode != 0 || !stagedFile.exists()) {
                return@withContext false
            }

            SQLiteDatabase.openDatabase(stagedFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { sqlite ->
                val cols = getTableColumns(sqlite, "cookies")
                if (cols.isNotEmpty()) {
                    sqlite.beginTransaction()
                    try {
                        sqlite.delete(
                            "cookies",
                            "name = ? AND (host_key LIKE ? OR host_key = ?)",
                            arrayOf(".ROBLOSECURITY", "%.roblox.com", "roblox.com")
                        )
                        sqlite.setTransactionSuccessful()
                    } finally {
                        sqlite.endTransaction()
                    }
                }
            }

            val qTmp = shQuote(TEMP_DB_PATH)
            val pushCmd = """
                OWNER=${'$'}(stat -c '%u:%g' /data/data/${shQuote(packageName)} 2>/dev/null || echo '0:0') &&
                cp -f $qStaged $qTmp &&
                cp -f $qTmp $qTarget &&
                rm -f ${qTarget}-wal ${qTarget}-shm &&
                chown ${'$'}OWNER $qTarget &&
                chmod 660 $qTarget &&
                restorecon $qTarget 2>/dev/null || true
            """.trimIndent()
            runSuCommand(pushCmd, timeoutSec = 10L).exitCode == 0
        } catch (_: Exception) {
            false
        } finally {
            cleanupTempCookies(stagedFile)
        }
    }

    private fun findExistingCookieDb(packageName: String): String? {
        for (path in cookieDbCandidates(packageName)) {
            val res = runSuCommand("[ -f ${shQuote(path)} ] && echo FOUND || echo NO", timeoutSec = 4L)
            if (res.output.contains("FOUND")) return path
        }
        return null
    }

    /**
     * Launches a freshly installed clone app once so Android/Chromium creates its real
     * WebView Cookies DB and SELinux context, polls until present (up to ~8s), then stops it.
     */
    private fun ensureAppInitialized(context: Context, packageName: String) {
        runCatching {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
            } else {
                runSuCommand(
                    "monkey -p ${shQuote(packageName)} -c android.intent.category.LAUNCHER 1",
                    timeoutSec = 6L
                )
            }
            repeat(16) {
                Thread.sleep(500L)
                if (findExistingCookieDb(packageName) != null) {
                    runSuCommand("am force-stop ${shQuote(packageName)}", timeoutSec = 5L)
                    return
                }
            }
            runSuCommand("am force-stop ${shQuote(packageName)}", timeoutSec = 5L)
        }
    }

    private fun readCookieFromSqliteFile(file: File): String? {
        if (!file.exists() || !file.canRead()) return null
        return runCatching {
            val db = SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            )
            db.use { sqlite ->
                sqlite.rawQuery(
                    "SELECT value FROM cookies WHERE name = ? AND (host_key LIKE ? OR host_key = ?) ORDER BY last_access_utc DESC LIMIT 1",
                    arrayOf(".ROBLOSECURITY", "%.roblox.com", "roblox.com")
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0)?.takeIf { it.isNotBlank() }
                    } else null
                }
            }
        }.getOrNull()
    }

    private fun getTableColumns(db: SQLiteDatabase, tableName: String): Set<String> {
        val cols = mutableSetOf<String>()
        runCatching {
            db.rawQuery("PRAGMA table_info($tableName)", null).use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) cols.add(cursor.getString(nameIdx))
                }
            }
        }
        return cols
    }

    private fun cleanupTempCookies(localFile: File) {
        runCatching {
            localFile.delete()
            File(localFile.absolutePath + "-wal").delete()
            File(localFile.absolutePath + "-shm").delete()
            File(localFile.absolutePath + "-journal").delete()
        }
        runSuCommand(
            "rm -f ${shQuote(TEMP_DB_PATH)} ${shQuote(TEMP_DB_PATH + "-wal")} ${shQuote(TEMP_DB_PATH + "-shm")} ${shQuote(TEMP_DB_PATH + "-journal")}",
            timeoutSec = 4L
        )
    }
}
