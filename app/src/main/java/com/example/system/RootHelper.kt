package com.example.system

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.WindowManager
import com.example.data.CloneAccount
import com.example.data.CookieBatchResult
import com.example.data.CookieCopyFormat
import com.example.data.CookieInjectResult
import com.example.data.WindowTileResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.File
import java.io.StringReader
import java.io.StringWriter
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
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
     * Locks the device display rotation to landscape (90°) via Root so floating clones
     * and grid coordinates always match landscape orientation on Cloud Phones.
     */
    fun forceLandscapeOrientation(): Boolean {
        val cmd = listOf(
            "settings put system accelerometer_rotation 0",
            "settings put system user_rotation 1",
            "wm set-user-rotation lock 1 >/dev/null 2>&1 || true"
        ).joinToString("; ")
        return runSuCommand(cmd, timeoutSec = 6L).exitCode == 0
    }

    private const val LAYOUT_GAP_PX = 8
    private const val LAYOUT_TARGET_ASPECT = 1.25
    private const val LAYOUT_MIN_CELL_W = 80
    private const val LAYOUT_MIN_CELL_H = 45
    private const val MAX_LAYOUT_XML_BYTES = 131_072
    private val WM_SIZE_REGEX = Regex("""(?:Physical|Override) size:\s*(\d+)x(\d+)""")
    private val SURFACE_ORIENTATION_REGEX = Regex("""SurfaceOrientation:\s*([0-3])""")
    private val LAYOUT_XML_NAME_REGEX = Regex("""[A-Za-z0-9_.-]+\.xml""")
    private val LAYOUT_SIDES = arrayOf("left", "top", "right", "bottom")
    private val LAYOUT_SCOPES = arrayOf("current", "original")

    private fun dpToPx(context: Context, dp: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        dp.toFloat(),
        context.resources.displayMetrics
    ).toInt()

    /**
     * Reads real screen dimensions using WindowManager first, then falls back to `wm size`
     * + `dumpsys input` SurfaceOrientation (swapping W/H on 90°/270° rotation), matching RoyXer.
     */
    private fun readDisplaySize(context: Context, forceLandscape: Boolean = true): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        var width = 0
        var height = 0
        if (wm != null) {
            val (w, h) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val b = wm.maximumWindowMetrics.bounds
                b.width() to b.height()
            } else {
                val pt = Point()
                @Suppress("DEPRECATION")
                wm.defaultDisplay?.getRealSize(pt)
                if (pt.x >= 100 && pt.y >= 100) {
                    pt.x to pt.y
                } else {
                    val dm = DisplayMetrics()
                    @Suppress("DEPRECATION")
                    wm.defaultDisplay?.getRealMetrics(dm)
                    dm.widthPixels to dm.heightPixels
                }
            }
            if (w >= 100 && h >= 100) {
                width = w
                height = h
            }
        }

        if (width < 100 || height < 100) {
            val wmRes = runSuCommand("wm size", timeoutSec = 5L)
            var parsedW = 0
            var parsedH = 0
            if (wmRes.exitCode == 0 && wmRes.output.isNotBlank()) {
                WM_SIZE_REGEX.findAll(wmRes.output).forEach { m ->
                    parsedW = m.groupValues[1].toIntOrNull() ?: parsedW
                    parsedH = m.groupValues[2].toIntOrNull() ?: parsedH
                }
            }
            if (parsedW >= 100 && parsedH >= 100) {
                val inputRes = runSuCommand("dumpsys input", timeoutSec = 5L)
                val orientation = if (inputRes.exitCode == 0) {
                    SURFACE_ORIENTATION_REGEX.find(inputRes.output)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                } else 0
                if (orientation % 2 == 1) {
                    width = parsedH
                    height = parsedW
                } else {
                    width = parsedW
                    height = parsedH
                }
            } else {
                width = 1080
                height = 1920
            }
        }

        return if (forceLandscape && width < height) height to width else width to height
    }

    private fun readSafeVerticalInsets(context: Context): Pair<Int, Int> {
        val res = context.resources
        var safeTop = dpToPx(context, 24)
        var safeBottom = dpToPx(context, 24)

        val statusId = res.getIdentifier("status_bar_height", "dimen", "android")
        if (statusId > 0) {
            safeTop = res.getDimensionPixelSize(statusId)
        }
        val navId = res.getIdentifier("navigation_bar_height", "dimen", "android")
        if (navId > 0) {
            safeBottom = res.getDimensionPixelSize(navId)
        }
        return safeTop.coerceAtLeast(0) to safeBottom.coerceAtLeast(0)
    }

    /**
     * Computes grid Rect bounds using the exact RoyXer layout algorithm:
     * 8px gap, status/nav (+ overlay reserve when permitted), minimizing
     * `2.0 * emptySlotRatio + |ln((cellW / cellH) / 1.25)|`.
     */
    fun computeGridBounds(
        context: Context,
        count: Int,
        forceLandscape: Boolean = true
    ): List<Rect> {
        if (count <= 0) return emptyList()
        val safeCount = count.coerceAtMost(100)
        val (screenW, screenH) = readDisplaySize(context, forceLandscape = forceLandscape)
        val (safeTop, safeBottom) = readSafeVerticalInsets(context)
        return computeGridBoundsForDisplay(screenW, screenH, safeCount, safeTop, safeBottom)
    }

    private fun computeGridBoundsForDisplay(
        screenW: Int,
        screenH: Int,
        count: Int,
        safeTop: Int,
        safeBottom: Int
    ): List<Rect> {
        if (count <= 0) return emptyList()
        val gap = LAYOUT_GAP_PX
        val usableH = (screenH - safeTop - safeBottom).coerceAtLeast(100)

        var bestCols = 0
        var bestScore = Double.POSITIVE_INFINITY
        for (cols in 1..count) {
            val rows = (count + cols - 1) / cols
            val cellW = (screenW - (cols + 1) * gap) / cols
            val cellH = (usableH - (rows + 1) * gap) / rows
            if (cellW < LAYOUT_MIN_CELL_W || cellH < LAYOUT_MIN_CELL_H) continue

            val totalCells = rows * cols
            val emptyRatio = (totalCells - count).toDouble() / totalCells.toDouble()
            val aspectErr = abs(ln((cellW.toDouble() / cellH.toDouble()) / LAYOUT_TARGET_ASPECT))
            val score = 2.0 * emptyRatio + aspectErr
            if (score < bestScore) {
                bestScore = score
                bestCols = cols
            }
        }

        if (bestCols == 0) {
            bestCols = ceil(sqrt(count.toDouble())).toInt().coerceAtLeast(1)
        }
        val bestRows = (count + bestCols - 1) / bestCols
        val availW = (screenW - (bestCols + 1) * gap).coerceAtLeast(bestCols)
        val availH = (usableH - (bestRows + 1) * gap).coerceAtLeast(bestRows)

        return List(count) { index ->
            val col = index % bestCols
            val row = index / bestCols
            val cellLeftOffset = gap + col * gap
            val cellTopOffset = safeTop + gap + row * gap
            val left = cellLeftOffset + (col * availW) / bestCols
            val top = cellTopOffset + (row * availH) / bestRows
            val right = cellLeftOffset + ((col + 1) * availW) / bestCols
            val bottom = cellTopOffset + ((row + 1) * availH) / bestRows
            Rect(left, top, right, bottom)
        }
    }

    private fun parseXmlDocument(xml: String): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { isXIncludeAware = false }
            runCatching { isExpandEntityReferences = false }
        }
        return factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
    }

    private fun findNamedMapElement(doc: Document, keyName: String): Element? {
        val root = doc.documentElement ?: return null
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node is Element && node.getAttribute("name") == keyName) {
                return node
            }
        }
        return null
    }

    private fun hasAppClonerCurrentWindowKeys(xml: String): Boolean {
        return runCatching {
            val doc = parseXmlDocument(xml)
            LAYOUT_SIDES.all { side ->
                findNamedMapElement(doc, "app_cloner_current_window_$side") != null
            }
        }.getOrDefault(false)
    }

    private fun verifyAppClonerWindowBounds(xml: String, bounds: Rect): Boolean {
        val values = intArrayOf(bounds.left, bounds.top, bounds.right, bounds.bottom)
        return runCatching {
            val doc = parseXmlDocument(xml)
            LAYOUT_SCOPES.all { scope ->
                LAYOUT_SIDES.indices.all { idx ->
                    val key = "app_cloner_${scope}_window_${LAYOUT_SIDES[idx]}"
                    val el = findNamedMapElement(doc, key) ?: return@all false
                    el.tagName == "int" && el.getAttribute("value") == values[idx].toString()
                }
            }
        }.getOrDefault(false)
    }

    private fun readRootFileText(path: String): String? {
        val res = runSuCommand("cat ${shQuote(path)}", timeoutSec = 8L)
        return if (res.exitCode == 0 && res.output.isNotBlank()) res.output else null
    }

    /**
     * Locates the unique App Cloner floating-window shared_prefs XML for a clone package,
     * matching RoyXer's `app_cloner_current_window_` detection logic.
     */
    private fun findAppClonerLayoutXml(packageName: String, userId: Int = 0): Result<String> {
        if (!isValidPackageName(packageName)) {
            return Result.failure(IllegalArgumentException("ชื่อแพ็กเกจไม่ถูกต้อง"))
        }
        val prefsDir = "/data/user/$userId/$packageName/shared_prefs"
        val qDir = shQuote(prefsDir)
        val scanCmd =
            "for f in $qDir/*.xml; do " +
                "[ -f \"\$f\" ] || continue; " +
                "size=\$(stat -c '%s' \"\$f\" 2>/dev/null || echo 999999); " +
                "[ \"\$size\" -le $MAX_LAYOUT_XML_BYTES ] || continue; " +
                "grep -l 'app_cloner_current_window_' \"\$f\" 2>/dev/null; " +
                "done"
        val scanRes = runSuCommand(scanCmd, timeoutSec = 8L)
        val prefix = "$prefsDir/"
        val candidates = scanRes.output
            .lineSequence()
            .map { it.trim() }
            .filter { path ->
                path.startsWith(prefix) &&
                    !path.contains("layout-backup") &&
                    LAYOUT_XML_NAME_REGEX.matches(path.removePrefix(prefix))
            }
            .distinct()
            .toList()

        if (candidates.size > 100) {
            return Result.failure(IllegalStateException("พบไฟล์ตั้งค่ามากเกินไป"))
        }
        val validMatches = candidates.filter { path ->
            val xml = readRootFileText(path) ?: return@filter false
            hasAppClonerCurrentWindowKeys(xml)
        }
        return when {
            validMatches.isEmpty() -> Result.failure(
                IllegalStateException("ไม่พบไฟล์ Floating window ของ App Cloner")
            )
            validMatches.size > 1 -> Result.failure(
                IllegalStateException("พบไฟล์เลย์เอาต์หลายไฟล์ จึงไม่แก้ไขเพื่อความปลอดภัย")
            )
            else -> Result.success(validMatches.first())
        }
    }

    /**
     * Patches App Cloner's `app_cloner_{current,original}_window_{left,top,right,bottom}` XML keys
     * with atomic backup + SELinux restorecon + read-back verification (matching RoyXer).
     */
    fun applyAppClonerFloatingBounds(
        context: Context,
        packageName: String,
        bounds: Rect,
        stopFirst: Boolean = true,
        userId: Int = 0
    ): Result<String> {
        if (!isValidPackageName(packageName)) {
            return Result.failure(IllegalArgumentException("ชื่อแพ็กเกจไม่ถูกต้อง"))
        }
        if (bounds.left < 0 || bounds.top < 0 || bounds.right <= bounds.left || bounds.bottom <= bounds.top) {
            return Result.failure(IllegalArgumentException("ขอบเขตหน้าต่างไม่ถูกต้อง"))
        }

        val targetPath = findAppClonerLayoutXml(packageName, userId).getOrElse {
            return Result.failure(it)
        }
        if (stopFirst) {
            val stopCmd = if (userId > 0) {
                "am force-stop --user $userId ${shQuote(packageName)}"
            } else {
                "am force-stop ${shQuote(packageName)}"
            }
            runSuCommand(stopCmd, timeoutSec = 6L)
        }

        val originalXml = readRootFileText(targetPath)
            ?: return Result.failure(IllegalStateException("อ่านไฟล์เลย์เอาต์ไม่สำเร็จ"))
        if (!hasAppClonerCurrentWindowKeys(originalXml)) {
            return Result.failure(IllegalStateException("ไม่พบคีย์หน้าต่าง App Cloner"))
        }

        val values = intArrayOf(bounds.left, bounds.top, bounds.right, bounds.bottom)
        val doc = runCatching { parseXmlDocument(originalXml) }.getOrElse {
            return Result.failure(it)
        }
        val root = doc.documentElement
            ?: return Result.failure(IllegalStateException("โครงสร้าง XML ไม่สมบูรณ์"))

        for (scope in LAYOUT_SCOPES) {
            for (idx in LAYOUT_SIDES.indices) {
                val key = "app_cloner_${scope}_window_${LAYOUT_SIDES[idx]}"
                var el = findNamedMapElement(doc, key)
                if (el == null) {
                    el = doc.createElement("int")
                    el.setAttribute("name", key)
                    root.appendChild(el)
                } else if (el.tagName != "int") {
                    return Result.failure(IllegalStateException("ชนิดคีย์ $key ไม่ใช่ int"))
                }
                el.setAttribute("value", values[idx].toString())
            }
        }

        val patchedXml = runCatching {
            val transformer = TransformerFactory.newInstance().newTransformer().apply {
                setOutputProperty(OutputKeys.ENCODING, "UTF-8")
            }
            val writer = StringWriter()
            transformer.transform(DOMSource(doc), StreamResult(writer))
            writer.toString()
        }.getOrElse { return Result.failure(it) }

        val tempFile = File.createTempFile("layout-", ".xml", context.cacheDir)
        val remoteTmp = "$targetPath.tmp"
        val backupPath = "$targetPath.layout-backup"
        try {
            tempFile.writeText(patchedXml, Charsets.UTF_8)
            val qTarget = shQuote(targetPath)
            val qBackup = shQuote(backupPath)
            val qRemoteTmp = shQuote(remoteTmp)
            val qLocalTmp = shQuote(tempFile.absolutePath)

            val backupCmd = "if [ ! -f $qBackup ]; then cp -p $qTarget $qBackup; fi"
            runSuCommand(backupCmd, timeoutSec = 10L)

            val writeCmd = "cp -p $qTarget $qRemoteTmp && cat $qLocalTmp > $qRemoteTmp && " +
                "mv -f $qRemoteTmp $qTarget && rm -f $qLocalTmp"
            val writeRes = runSuCommand(writeCmd, timeoutSec = 15L)
            if (writeRes.exitCode != 0) {
                return Result.failure(IllegalStateException("เขียนไฟล์เลย์เอาต์ไม่สำเร็จ: ${writeRes.output}"))
            }

            runSuCommand("restorecon $qTarget >/dev/null 2>&1 || true", timeoutSec = 6L)

            val verifyXml = readRootFileText(targetPath).orEmpty()
            if (!verifyAppClonerWindowBounds(verifyXml, bounds)) {
                return Result.failure(IllegalStateException("ตรวจสอบไฟล์เลย์เอาต์ไม่ผ่าน (สำรองไว้ที่ $backupPath)"))
            }
            return Result.success(targetPath)
        } finally {
            runCatching { tempFile.delete() }
            runSuCommand("rm -f ${shQuote(remoteTmp)} ${shQuote(tempFile.absolutePath)}", timeoutSec = 5L)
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
     * Arranges clone windows using RoyXer's App Cloner floating-window XML layout first,
     * falling back to Android Freeform `am task resize` for non-App-Cloner clones.
     * Pass `arrangeAppClonerXml = false` for post-launch settle passes so running App Cloner
     * clones are never force-stopped.
     */
    suspend fun tileCloneWindows(
        context: Context,
        packageNames: List<String>,
        arrangeAppClonerXml: Boolean = true
    ): WindowTileResult = withContext(Dispatchers.IO) {
        if (packageNames.isEmpty()) {
            return@withContext WindowTileResult(false, 0, "ยังไม่มีตัวโคลนที่เปิดใช้งาน")
        }
        if (!isRooted()) {
            return@withContext WindowTileResult(
                false,
                0,
                "ต้องใช้สิทธิ์ Root (su) เพื่อจัดเรียงหน้าต่างอัตโนมัติ"
            )
        }

        forceLandscapeOrientation()
        kotlinx.coroutines.delay(250L)
        val (screenW, screenH) = readDisplaySize(context, forceLandscape = true)
        val (safeTop, safeBottom) = readSafeVerticalInsets(context)
        val gridBounds = computeGridBoundsForDisplay(
            screenW,
            screenH,
            packageNames.size.coerceAtMost(100),
            safeTop,
            safeBottom
        )
        var xmlArranged = 0
        var skippedXmlRunning = 0
        val freeformFallback = mutableListOf<Pair<String, Rect>>()

        packageNames.forEachIndexed { idx, pkg ->
            val bounds = gridBounds[idx]
            if (arrangeAppClonerXml) {
                val xmlRes = applyAppClonerFloatingBounds(
                    context = context,
                    packageName = pkg,
                    bounds = bounds,
                    stopFirst = true
                )
                if (xmlRes.isSuccess) {
                    xmlArranged++
                } else {
                    freeformFallback.add(pkg to bounds)
                }
            } else {
                if (findAppClonerLayoutXml(pkg).isSuccess) {
                    skippedXmlRunning++
                } else {
                    freeformFallback.add(pkg to bounds)
                }
            }
        }

        var freeformTiled = 0
        var foundTasks = 0
        if (freeformFallback.isNotEmpty()) {
            enableFreeformWindowSupport()
            val taskIds = extractTaskIdsByPackage(freeformFallback.map { it.first })
            for ((pkg, bounds) in freeformFallback) {
                val taskId = taskIds[pkg]
                if (taskId != null) {
                    foundTasks++
                    if (resizeTaskBounds(taskId, bounds)) {
                        freeformTiled++
                    }
                }
            }
        }

        val totalArranged = xmlArranged + freeformTiled
        when {
            !arrangeAppClonerXml && freeformFallback.isEmpty() && skippedXmlRunning > 0 -> WindowTileResult(
                true,
                skippedXmlRunning,
                "ทุกจอใช้เลย์เอาต์ App Cloner (RoyXer XML) ที่จัดพิกัดไว้แล้ว"
            )
            xmlArranged > 0 && freeformTiled == 0 -> WindowTileResult(
                true,
                xmlArranged,
                "จัดเรียงหน้าต่างแบบ RoyXer (App Cloner XML บน ${screenW}×${screenH}) แล้ว $xmlArranged/${packageNames.size} จอ • จะใช้งานตามพิกัดเมื่อเปิดเกมใหม่"
            )
            totalArranged > 0 -> WindowTileResult(
                true,
                totalArranged,
                "จัดเรียงหน้าต่างบน ${screenW}×${screenH} แล้ว $totalArranged/${packageNames.size} จอ (XML $xmlArranged • Freeform $freeformTiled)"
            )
            foundTasks == 0 -> WindowTileResult(
                false,
                0,
                "ไม่พบไฟล์ Floating ของ App Cloner และยังไม่พบหน้าต่างเกมที่เปิดอยู่"
            )
            else -> WindowTileResult(
                false,
                0,
                "พบ $foundTasks จอ แต่ ROM/Cloud Phone ไม่ยอมย่อหน้าต่าง (แนะนำเปิด Floating app ใน App Cloner)"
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
