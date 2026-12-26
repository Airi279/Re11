package com.example.system

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import com.example.data.VirtualDisplayResolution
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
import kotlin.math.roundToInt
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

    internal fun isValidPackageName(pkg: String): Boolean =
        pkg.length in 3..150 && PACKAGE_NAME_REGEX.matches(pkg)

    private fun shQuote(value: String): String =
        "'" + value.replace("'", "'\"'\"'") + "'"

    data class ShellResult(val exitCode: Int, val output: String)

    private const val MAX_SU_OUTPUT_CHARS = 512 * 1024

    fun runSuCommand(command: String, timeoutSec: Long = 10L): ShellResult {
        return try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val outBuilder = StringBuilder()
            val readerThread = Thread {
                runCatching {
                    val buf = CharArray(4096)
                    process.inputStream.bufferedReader().use { reader ->
                        while (true) {
                            val n = reader.read(buf)
                            if (n < 0) break
                            val remaining = MAX_SU_OUTPUT_CHARS - outBuilder.length
                            if (remaining > 0) {
                                outBuilder.append(buf, 0, minOf(n, remaining))
                            }
                        }
                    }
                }
            }.apply {
                isDaemon = true
                start()
            }
            val finished = process.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                runCatching { readerThread.join(250L) }
                return ShellResult(-1, "timeout")
            }
            runCatching { readerThread.join(500L) }
            ShellResult(process.exitValue(), outBuilder.toString().trim())
        } catch (e: Exception) {
            ShellResult(-1, e.message ?: "su failed")
        }
    }

    suspend fun isRooted(): Boolean = withContext(Dispatchers.IO) {
        val result = runSuCommand("id", timeoutSec = 5L)
        result.exitCode == 0 && result.output.contains("uid=0")
    }

    /**
     * Checks all given package names in a single `su` call to avoid spawning one shell per clone.
     * Returns null if the batch command failed so callers can fall back cleanly.
     */
    suspend fun getRunningPackages(packages: List<String>): Set<String>? = withContext(Dispatchers.IO) {
        val valid = packages.filter { isValidPackageName(it) }.toSet()
        if (valid.isEmpty()) return@withContext emptySet()
        val res = runSuCommand("ps -A -o NAME", timeoutSec = 6L)
        if (res.exitCode != 0 || res.output.isBlank()) return@withContext null
        val running = HashSet<String>()
        res.output.lineSequence().forEach { raw ->
            val name = raw.trim()
            if (name in valid) running.add(name)
        }
        running
    }

    /**
     * Returns the package name of the currently resumed/focused activity (via `dumpsys activity`).
     * Used to attribute clipboard key links to the exact clone the user just interacted with.
     */
    suspend fun getForegroundPackage(allowedPackages: Set<String> = emptySet()): String? = withContext(Dispatchers.IO) {
        val cmd = "dumpsys activity activities 2>/dev/null | grep -E 'topResumedActivity|mResumedActivity|mFocusedActivity|mFocusedApp' | head -n 8"
        val res = runSuCommand(cmd, timeoutSec = 4L)
        if (res.exitCode != 0 || res.output.isBlank()) return@withContext null
        val pkgRegex = Regex("""([a-zA-Z0-9._]+)/[a-zA-Z0-9._$]+""")
        for (line in res.output.lineSequence()) {
            val match = pkgRegex.find(line) ?: continue
            val pkg = match.groupValues[1]
            if (!isValidPackageName(pkg)) continue
            if (allowedPackages.isEmpty() || pkg in allowedPackages) return@withContext pkg
        }
        null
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
     * Force-stops multiple packages in a single batched `su` command so stopping
     * all clones is fast and avoids spawning one root shell per clone.
     */
    suspend fun forceStopPackages(packageNames: List<String>): Int = withContext(Dispatchers.IO) {
        val valid = packageNames.filter { isValidPackageName(it) }.distinct()
        if (valid.isEmpty()) return@withContext 0
        val cmd = valid.joinToString("; ") { "am force-stop ${shQuote(it)}" }
        val res = runSuCommand(cmd, timeoutSec = 10L)
        if (res.exitCode == 0) valid.size else 0
    }

    /**
     * Force-stops a package and polls `pidof` until it exits (or [maxWaitMs] elapses),
     * avoiding premature relaunches under heavy multi-clone CPU/Zygote load.
     */
    fun forceStopAndWaitBlocking(packageName: String, userId: Int = 0, maxWaitMs: Long = 2000L): Boolean {
        if (!isValidPackageName(packageName)) return false
        waitForProcessExit(packageName, userId = userId, maxWaitMs = maxWaitMs)
        return true
    }

    suspend fun forceStopAndWait(packageName: String, userId: Int = 0, maxWaitMs: Long = 2000L): Boolean =
        withContext(Dispatchers.IO) {
            forceStopAndWaitBlocking(packageName, userId = userId, maxWaitMs = maxWaitMs)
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
     * Disables Android Freeform Multi-Window global flags via Root so Android stops
     * drawing the white Freeform caption bar (`[] ×`) over App Cloner floating windows.
     */
    fun disableFreeformWindowSupport(): Boolean {
        val cmd = listOf(
            "settings put global enable_freeform_support 0",
            "settings put global force_resizable_activities 0",
            "settings put global enable_non_resizable_multi_window 0",
            "settings put global force_desktop_mode_on_external_displays 0"
        ).joinToString("; ")
        return runSuCommand(cmd, timeoutSec = 6L).exitCode == 0
    }

    private const val VIRTUAL_OVERLAY_PREFS = "ice_virtual_overlay_prefs"
    private val APPOPS_MODE_REGEX = Regex("""\b(allow|ignore|deny|default|foreground)\b""", RegexOption.IGNORE_CASE)

    /**
     * Temporarily denies SYSTEM_ALERT_WINDOW for a clone launched onto a Virtual Display
     * so App Cloner's built-in Floating App overlay cannot draw over Display 0.
     * Persists the prior mode in SharedPreferences so it can always be restored safely.
     * Returns true if the mode was changed right now.
     */
    @Synchronized
    fun suppressOverlayForVirtual(context: Context, packageName: String): Boolean {
        if (!isValidPackageName(packageName)) return false
        val qPkg = shQuote(packageName)
        val getRes = runSuCommand(
            "appops get $qPkg SYSTEM_ALERT_WINDOW 2>/dev/null || cmd appops get $qPkg SYSTEM_ALERT_WINDOW 2>/dev/null",
            timeoutSec = 4L
        )
        val currentMode = APPOPS_MODE_REGEX.find(getRes.output)?.groupValues?.getOrNull(1)?.lowercase()
        if (currentMode == "ignore" || currentMode == "deny") {
            return false
        }
        val prefs = context.getSharedPreferences(VIRTUAL_OVERLAY_PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(packageName)) {
            val modeToRestore = when (currentMode) {
                "allow", "default", "foreground" -> currentMode
                else -> "allow"
            }
            prefs.edit().putString(packageName, modeToRestore).apply()
        }
        val setRes = runSuCommand(
            "appops set $qPkg SYSTEM_ALERT_WINDOW ignore 2>/dev/null || cmd appops set $qPkg SYSTEM_ALERT_WINDOW ignore 2>/dev/null",
            timeoutSec = 4L
        )
        return setRes.exitCode == 0
    }

    /**
     * Restores SYSTEM_ALERT_WINDOW modes previously suppressed for Virtual Display mode.
     */
    @Synchronized
    fun restoreOverlayAfterVirtual(context: Context, packageNames: List<String>? = null): Int {
        val prefs = context.getSharedPreferences(VIRTUAL_OVERLAY_PREFS, Context.MODE_PRIVATE)
        val savedAll = prefs.all
        if (savedAll.isEmpty()) return 0
        val targets = if (packageNames != null) {
            val allowed = packageNames.toSet()
            savedAll.entries.filter { allowed.contains(it.key) }
        } else {
            savedAll.entries.toList()
        }
        if (targets.isEmpty()) return 0
        val editor = prefs.edit()
        val cmds = mutableListOf<String>()
        var count = 0
        for ((pkg, rawMode) in targets) {
            if (!isValidPackageName(pkg)) {
                editor.remove(pkg)
                continue
            }
            val mode = (rawMode as? String)?.takeIf {
                it == "allow" || it == "default" || it == "foreground"
            } ?: "allow"
            val qPkg = shQuote(pkg)
            cmds.add("(appops set $qPkg SYSTEM_ALERT_WINDOW $mode 2>/dev/null || cmd appops set $qPkg SYSTEM_ALERT_WINDOW $mode 2>/dev/null || true)")
            editor.remove(pkg)
            count++
        }
        if (cmds.isNotEmpty()) {
            runSuCommand(cmds.joinToString("; "), timeoutSec = 8L)
        }
        editor.apply()
        return count
    }

    private var savedAccelRotation: String? = null
    private var savedUserRotation: String? = null
    private var landscapeLocked = false
    private val ROTATION_VALUE_REGEX = Regex("^[0-3]$")
    private val PHYS_SIZE_REGEX = Regex("""Physical size:\s*(\d+)x(\d+)""")

    private fun detectLandscapeUserRotation(): Int {
        val sizeRes = runSuCommand("wm size", timeoutSec = 4L)
        val physSizeMatch = PHYS_SIZE_REGEX.find(sizeRes.output)
        if (physSizeMatch != null) {
            val w = physSizeMatch.groupValues[1].toIntOrNull() ?: 0
            val h = physSizeMatch.groupValues[2].toIntOrNull() ?: 0
            // Landscape-native tablets already use rotation 0 for landscape; portrait-native panels use rotation 1 (90°)
            if (w > 0 && h > 0 && w >= h) return 0
        }
        return 1
    }

    /**
     * Locks display rotation to landscape (auto-detecting portrait-native vs landscape-native panels)
     * and saves previous rotation settings once so they can be restored when Watchdog stops.
     */
    @Synchronized
    fun lockLandscapeOnce(): Boolean {
        if (!landscapeLocked) {
            savedAccelRotation = runSuCommand("settings get system accelerometer_rotation", timeoutSec = 3L)
                .output.trim().takeIf { it == "0" || it == "1" }
            savedUserRotation = runSuCommand("settings get system user_rotation", timeoutSec = 3L)
                .output.trim().takeIf { ROTATION_VALUE_REGEX.matches(it) }
        }
        val landscapeRot = detectLandscapeUserRotation()
        val cmd = listOf(
            "settings put system accelerometer_rotation 0",
            "settings put system user_rotation $landscapeRot",
            "wm set-user-rotation lock $landscapeRot >/dev/null 2>&1 || true"
        ).joinToString("; ")
        val ok = runSuCommand(cmd, timeoutSec = 6L).exitCode == 0
        if (ok) landscapeLocked = true
        return ok
    }

    /**
     * Restores the user's previous auto-rotate & user_rotation settings and unlocks WindowManager rotation.
     */
    @Synchronized
    fun restoreRotation(): Boolean {
        fun restoreKey(key: String, saved: String?): String =
            if (saved != null) "settings put system $key $saved 2>/dev/null || true"
            else "settings delete system $key 2>/dev/null || true"

        val cmd = listOf(
            restoreKey("accelerometer_rotation", savedAccelRotation),
            restoreKey("user_rotation", savedUserRotation),
            "wm set-user-rotation free >/dev/null 2>&1 || true"
        ).joinToString("; ")
        savedAccelRotation = null
        savedUserRotation = null
        landscapeLocked = false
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
    private fun readDisplaySize(context: Context, forceLandscape: Boolean = false): Pair<Int, Int> {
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
     * 8px gap, status/nav insets, minimizing
     * `2.0 * emptySlotRatio + |ln((cellW / cellH) / 1.25)|`.
     */
    fun computeGridBounds(
        context: Context,
        count: Int,
        forceLandscape: Boolean = false
    ): List<Rect> {
        if (count <= 0) return emptyList()
        val safeCount = count.coerceAtMost(100)
        val (screenW, screenH) = readDisplaySize(context, forceLandscape = forceLandscape)
        val (safeTop, safeBottom) = readSafeVerticalInsets(context)
        return computeGridBoundsForDisplay(screenW, screenH, safeCount, safeTop, safeBottom)
    }

    /**
     * Resolves concrete (width, height, dpi) for a Virtual Display.
     * When [resolution] is [VirtualDisplayResolution.MATCH_TILE], uses the exact dimensions
     * of a single cell from [computeGridBounds] in landscape mode (clamped to daemon limits).
     */
    fun resolveVirtualDisplaySize(
        context: Context,
        resolution: VirtualDisplayResolution,
        enabledCloneCount: Int
    ): Triple<Int, Int, Int> {
        if (resolution != VirtualDisplayResolution.MATCH_TILE) {
            return Triple(resolution.width, resolution.height, resolution.dpi)
        }
        val tile = computeGridBounds(
            context = context,
            count = enabledCloneCount.coerceAtLeast(1),
            forceLandscape = true
        ).firstOrNull() ?: return Triple(640, 360, 160)
        val w = tile.width().coerceIn(320, 1920)
        val h = tile.height().coerceIn(180, 1080)
        // Scale DPI proportionally to height so in-game UI stays crisp and matches normal phone proportions
        val dpi = (h * 160 / 360).coerceIn(120, 320)
        return Triple(w, h, dpi)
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
        val minW = LAYOUT_MIN_CELL_W
        val minH = LAYOUT_MIN_CELL_H
        val usableH = (screenH - safeTop - safeBottom).coerceAtLeast(100)

        var bestCols = 0
        var bestScore = Double.POSITIVE_INFINITY
        for (cols in 1..count) {
            val rows = (count + cols - 1) / cols
            val cellW = (screenW - (cols + 1) * gap) / cols
            val cellH = (usableH - (rows + 1) * gap) / rows
            if (cellW < minW || cellH < minH) continue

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

    private const val LAYOUT_CACHE_PREFS = "layout_xml_cache"
    private const val LAYOUT_CACHE_PREFIX = "xml_path_"
    private const val LAYOUT_NONE_TS_PREFIX = "xml_none_ts_"
    private const val LAYOUT_NONE_SENTINEL = "__NONE__"
    private const val LAYOUT_NONE_TTL_MS = 30 * 60_000L
    private val LAYOUT_USER_ID_REGEX = Regex("""^/data/(?:user|user_de)/(\d+)/""")
    private val DUMPSYS_DATA_DIR_REGEX = Regex("""\bdataDir=(/[^\s]+)""")

    private data class LayoutXmlTarget(val path: String, val userId: Int, val fromCache: Boolean = false)

    private fun extractUserIdFromPath(path: String, fallbackUserId: Int): Int =
        LAYOUT_USER_ID_REGEX.find(path)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: fallbackUserId

    private fun getCachedLayoutXmlPath(context: Context, packageName: String): String? =
        runCatching {
            context.getSharedPreferences(LAYOUT_CACHE_PREFS, Context.MODE_PRIVATE)
                .getString(LAYOUT_CACHE_PREFIX + packageName, null)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        }.getOrNull()

    private fun isNegativeLayoutCacheValid(context: Context, packageName: String): Boolean =
        runCatching {
            val prefs = context.getSharedPreferences(LAYOUT_CACHE_PREFS, Context.MODE_PRIVATE)
            if (prefs.getString(LAYOUT_CACHE_PREFIX + packageName, null) != LAYOUT_NONE_SENTINEL) {
                return@runCatching false
            }
            val savedAt = prefs.getLong(LAYOUT_NONE_TS_PREFIX + packageName, 0L)
            savedAt > 0L && (System.currentTimeMillis() - savedAt) < LAYOUT_NONE_TTL_MS
        }.getOrDefault(false)

    private fun saveCachedLayoutXmlPath(context: Context, packageName: String, path: String) {
        runCatching {
            context.getSharedPreferences(LAYOUT_CACHE_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(LAYOUT_CACHE_PREFIX + packageName, path)
                .remove(LAYOUT_NONE_TS_PREFIX + packageName)
                .apply()
        }
    }

    private fun saveNegativeLayoutCache(context: Context, packageName: String) {
        runCatching {
            context.getSharedPreferences(LAYOUT_CACHE_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(LAYOUT_CACHE_PREFIX + packageName, LAYOUT_NONE_SENTINEL)
                .putLong(LAYOUT_NONE_TS_PREFIX + packageName, System.currentTimeMillis())
                .apply()
        }
    }

    private fun clearCachedLayoutXmlPath(context: Context, packageName: String) {
        runCatching {
            context.getSharedPreferences(LAYOUT_CACHE_PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(LAYOUT_CACHE_PREFIX + packageName)
                .remove(LAYOUT_NONE_TS_PREFIX + packageName)
                .apply()
        }
    }

    private fun isValidLayoutXmlFile(path: String, userId: Int): LayoutXmlTarget? {
        if (!path.startsWith("/") || path.contains("..") || path.contains("backup", ignoreCase = true)) {
            return null
        }
        val fileName = path.substringAfterLast('/')
        if (!LAYOUT_XML_NAME_REGEX.matches(fileName)) return null
        val qPath = shQuote(path)
        val checkCmd =
            "if [ -f $qPath ]; then " +
                "size=\$(wc -c < $qPath 2>/dev/null | tr -d ' ' || stat -c '%s' $qPath 2>/dev/null || echo 0); " +
                "if [ -n \"\$size\" ] && [ \"\$size\" -le $MAX_LAYOUT_XML_BYTES ]; then echo OK; fi; " +
                "fi"
        if (runSuCommand(checkCmd, timeoutSec = 5L).output.trim() != "OK") return null
        val xml = readRootFileText(path) ?: return null
        if (!hasAppClonerCurrentWindowKeys(xml)) return null
        return LayoutXmlTarget(path = path, userId = extractUserIdFromPath(path, userId), fromCache = true)
    }

    private fun discoverPackageDataDirs(context: Context, packageName: String, userId: Int): List<String> {
        val rawCandidates = linkedSetOf<String>()

        // 1. Real dataDir directly from Android PackageManager
        runCatching {
            context.packageManager.getApplicationInfo(packageName, 0).dataDir
        }.getOrNull()?.trim()?.trimEnd('/')?.takeIf { it.startsWith("/") }?.let {
            rawCandidates.add(it)
        }

        // 2. Real dataDir(s) from dumpsys package (covers secondary users / work profiles / ROM paths)
        val qPkg = shQuote(packageName)
        val dumpRes = runSuCommand("dumpsys package $qPkg 2>/dev/null | grep 'dataDir='", timeoutSec = 6L)
        if (dumpRes.exitCode == 0 && dumpRes.output.isNotBlank()) {
            DUMPSYS_DATA_DIR_REGEX.findAll(dumpRes.output).forEach { m ->
                val dir = m.groupValues[1].trim().trimEnd('/')
                if (dir.startsWith("/") && dir.endsWith("/$packageName")) {
                    rawCandidates.add(dir)
                }
            }
        }

        // 3. Standard Android user/data/DE paths + wildcard fallback across user profiles
        val discoverCmd = buildString {
            append("for d in ")
            rawCandidates.forEach { append(shQuote(it)).append(' ') }
            append("/data/user/").append(userId).append('/').append(qPkg).append(' ')
            if (userId == 0) append("/data/data/").append(qPkg).append(' ')
            append("/data/user/*/").append(qPkg).append(' ')
            append("/data/user_de/*/").append(qPkg)
            append("; do ")
            append("[ -d \"\$d\" ] || continue; ")
            append("real=\$(readlink -f \"\$d\" 2>/dev/null || echo \"\$d\"); ")
            append("echo \"\$real|\$d\"; ")
            append("done")
        }

        val dirsByCanonical = linkedMapOf<String, String>()
        runSuCommand(discoverCmd, timeoutSec = 6L).output
            .lineSequence()
            .map { it.trim() }
            .filter { it.contains('|') }
            .forEach { line ->
                val sep = line.indexOf('|')
                val canonical = line.substring(0, sep).trim().trimEnd('/')
                val dir = line.substring(sep + 1).trim().trimEnd('/')
                if (dir.startsWith("/") && dir.endsWith("/$packageName")) {
                    val key = canonical.ifBlank { dir }
                    dirsByCanonical.putIfAbsent(key, dir)
                }
            }
        return dirsByCanonical.values.toList()
    }

    private fun scanXmlCandidates(
        searchRoot: String,
        maxDepth: Int,
        pruneHeavyDirs: Boolean,
        fallbackUserId: Int,
        candidatesByCanonical: LinkedHashMap<String, LayoutXmlTarget>
    ) {
        val qRoot = shQuote(searchRoot)
        val pruneClause = if (pruneHeavyDirs) {
            "\\( -name 'cache' -o -name 'code_cache' -o -name 'lib' -o -name 'app_webview' -o -name 'WebView' -o -name 'no_backup' -o -name 'oat' -o -name 'shared_prefs' \\) -prune -o "
        } else {
            ""
        }
        val scanCmd =
            "find $qRoot -maxdepth $maxDepth $pruneClause -type f -name '*.xml' 2>/dev/null | while IFS= read -r f; do " +
                "case \"\$f\" in *layout-backup*|*noka-layout-backup*) continue ;; esac; " +
                "size=\$(wc -c < \"\$f\" 2>/dev/null | tr -d ' ' || stat -c '%s' \"\$f\" 2>/dev/null || echo 0); " +
                "[ -n \"\$size\" ] && [ \"\$size\" -le $MAX_LAYOUT_XML_BYTES ] || continue; " +
                "if grep -q 'app_cloner_current_window_' \"\$f\" 2>/dev/null; then " +
                "real=\$(readlink -f \"\$f\" 2>/dev/null || echo \"\$f\"); " +
                "echo \"\$real|\$f\"; " +
                "fi; " +
                "done"
        val scanRes = runSuCommand(scanCmd, timeoutSec = 10L)
        val prefix = "$searchRoot/"
        scanRes.output
            .lineSequence()
            .map { it.trim() }
            .filter { it.contains('|') }
            .forEach { line ->
                val sep = line.indexOf('|')
                val canonical = line.substring(0, sep).trim()
                val path = line.substring(sep + 1).trim()
                if (!path.startsWith(prefix)) return@forEach
                val rel = path.removePrefix(prefix)
                if (rel.contains("..") || rel.contains("backup", ignoreCase = true)) return@forEach
                val fileName = rel.substringAfterLast('/')
                if (!LAYOUT_XML_NAME_REGEX.matches(fileName)) return@forEach
                val key = canonical.ifBlank { path }
                if (!candidatesByCanonical.containsKey(key)) {
                    val detectedUid = extractUserIdFromPath(canonical.ifBlank { path }, fallbackUserId)
                    candidatesByCanonical[key] = LayoutXmlTarget(path = path, userId = detectedUid)
                }
            }
    }

    private fun waitForProcessExit(packageName: String, userId: Int = 0, maxWaitMs: Long = 1000L) {
        val stopCmd = if (userId > 0) {
            "am force-stop --user $userId ${shQuote(packageName)}"
        } else {
            "am force-stop ${shQuote(packageName)}"
        }
        val qPkg = shQuote(packageName)
        val steps = (maxWaitMs / 150L).coerceAtLeast(1L)
        val cmd = "$stopCmd; " +
            "i=0; while [ \"\$i\" -lt $steps ]; do " +
            "if ! pidof $qPkg >/dev/null 2>&1; then break; fi; " +
            "sleep 0.15; i=\$((i+1)); " +
            "done; sleep 0.15"
        runSuCommand(cmd, timeoutSec = 8L)
    }

    /**
     * Locates the unique App Cloner floating-window XML for a clone package using:
     * 1. Cached path fast-path (zero scanning when file hasn't moved)
     * 2. Real Android `dataDir` discovery (`PackageManager` + `dumpsys package` + user/DE wildcards)
     * 3. Two-tier scan: fast `shared_prefs` scan, then full `dataDir` fallback (excluding heavy dirs)
     */
    private fun findAppClonerLayoutXml(
        context: Context,
        packageName: String,
        userId: Int = 0,
        allowNegativeCache: Boolean = true
    ): Result<LayoutXmlTarget> {
        if (!isValidPackageName(packageName)) {
            return Result.failure(IllegalArgumentException("ชื่อแพ็กเกจไม่ถูกต้อง"))
        }

        // Fast path: reuse last known valid XML path OR recent negative lookup (avoids repeated dumpsys/find)
        val cachedPath = getCachedLayoutXmlPath(context, packageName)
        if (cachedPath == LAYOUT_NONE_SENTINEL) {
            if (allowNegativeCache && isNegativeLayoutCacheValid(context, packageName)) {
                return Result.failure(
                    IllegalStateException("ข้ามการค้นหาชั่วคราว (ไม่พบไฟล์ Floating window ของ App Cloner ใน $packageName)")
                )
            }
            clearCachedLayoutXmlPath(context, packageName)
        } else if (cachedPath != null) {
            val cachedTarget = isValidLayoutXmlFile(cachedPath, userId)
            if (cachedTarget != null) {
                return Result.success(cachedTarget)
            }
            clearCachedLayoutXmlPath(context, packageName)
        }

        val dataDirs = discoverPackageDataDirs(context, packageName, userId)
        if (dataDirs.isEmpty()) {
            saveNegativeLayoutCache(context, packageName)
            return Result.failure(
                IllegalStateException("ไม่พบโฟลเดอร์ข้อมูลของ $packageName ในเครื่อง (ลองเปิดโคลน 1 ครั้ง)")
            )
        }

        val candidatesByCanonical = linkedMapOf<String, LayoutXmlTarget>()

        // Pass 1 (fast): scan shared_prefs inside every discovered dataDir
        for (dataDir in dataDirs) {
            val prefsDir = "$dataDir/shared_prefs"
            scanXmlCandidates(
                searchRoot = prefsDir,
                maxDepth = 2,
                pruneHeavyDirs = false,
                fallbackUserId = userId,
                candidatesByCanonical = candidatesByCanonical
            )
        }

        // Pass 2 (fallback): only if not found in shared_prefs, scan the rest of dataDir
        if (candidatesByCanonical.isEmpty()) {
            for (dataDir in dataDirs) {
                scanXmlCandidates(
                    searchRoot = dataDir,
                    maxDepth = 4,
                    pruneHeavyDirs = true,
                    fallbackUserId = userId,
                    candidatesByCanonical = candidatesByCanonical
                )
            }
        }

        val candidates = candidatesByCanonical.values.toList()
        if (candidates.size > 100) {
            return Result.failure(IllegalStateException("พบไฟล์ตั้งค่ามากเกินไป"))
        }
        val validMatches = candidates.filter { target ->
            val xml = readRootFileText(target.path) ?: return@filter false
            hasAppClonerCurrentWindowKeys(xml)
        }
        return when {
            validMatches.isEmpty() -> {
                saveNegativeLayoutCache(context, packageName)
                Result.failure(
                    IllegalStateException("ไม่พบไฟล์ Floating window ของ App Cloner (ต้องเปิด Floating app และเคยเข้าโคลน 1 ครั้ง)")
                )
            }
            validMatches.size > 1 -> Result.failure(
                IllegalStateException("พบไฟล์เลย์เอาต์หลายไฟล์ จึงไม่แก้ไขเพื่อความปลอดภัย")
            )
            else -> {
                val found = validMatches.first()
                saveCachedLayoutXmlPath(context, packageName, found.path)
                Result.success(found)
            }
        }
    }

    /**
     * Patches App Cloner's `app_cloner_{current,original}_window_{left,top,right,bottom}` XML keys
     * with cached/real-dataDir lookup + force-stop wait + atomic backup + SELinux restorecon + read-back verification.
     */
    fun applyAppClonerFloatingBounds(
        context: Context,
        packageName: String,
        bounds: Rect,
        stopFirst: Boolean = true,
        userId: Int = 0,
        allowNegativeCache: Boolean = true,
        disableFloatingIfPossible: Boolean = false
    ): Result<String> {
        if (!isValidPackageName(packageName)) {
            return Result.failure(IllegalArgumentException("ชื่อแพ็กเกจไม่ถูกต้อง"))
        }
        if (bounds.left < 0 || bounds.top < 0 || bounds.right <= bounds.left || bounds.bottom <= bounds.top) {
            return Result.failure(IllegalArgumentException("ขอบเขตหน้าต่างไม่ถูกต้อง"))
        }

        val target = findAppClonerLayoutXml(
            context = context,
            packageName = packageName,
            userId = userId,
            allowNegativeCache = allowNegativeCache
        ).getOrElse {
            return Result.failure(it)
        }
        val targetPath = target.path
        if (stopFirst) {
            waitForProcessExit(packageName, target.userId)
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

        if (disableFloatingIfPossible) {
            val floatingBoolRegex = Regex(
                """^app_cloner_.*floating.*(enabled|active|mode|minimized)$""",
                RegexOption.IGNORE_CASE
            )
            val children = root.childNodes
            for (i in 0 until children.length) {
                val node = children.item(i)
                if (node is Element && node.tagName == "boolean") {
                    val keyName = node.getAttribute("name")
                    when {
                        floatingBoolRegex.matches(keyName) -> node.setAttribute("value", "false")
                        keyName.equals("app_cloner_window_maximized", ignoreCase = true) -> node.setAttribute("value", "true")
                        keyName.equals("app_cloner_window_minimized", ignoreCase = true) -> node.setAttribute("value", "false")
                    }
                }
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

    /**
     * Forces a clone task running on a Virtual Display into fullscreen mode (windowingMode 1)
     * and resizes it to fill the full virtual display dimensions (0,0,width,height).
     * When [displayId] > 0, also attempts to move the task into a fullscreen stack on THAT
     * exact display (critical for Android 10 where `am task set-windowing-mode` may not exist).
     */
    suspend fun ensureTaskFullscreenOnDisplay(
        packageName: String,
        width: Int,
        height: Int,
        displayId: Int = -1
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isValidPackageName(packageName) || width <= 0 || height <= 0) return@withContext false
        val taskId = findTaskIdForPackage(packageName) ?: return@withContext false
        if (displayId > 0) {
            runCatching { VirtualDisplayManager.forceFullscreen(packageName, taskId) }
        }
        val sameDisplayFsStack = if (displayId > 0) {
            findFullscreenStackIdOnDisplay(displayId)
        } else null
        val cmd = buildString {
            if (sameDisplayFsStack != null) {
                append("am stack move-task ").append(taskId).append(' ').append(sameDisplayFsStack).append(" true >/dev/null 2>&1 || ")
                append("cmd activity stack move-task ").append(taskId).append(' ').append(sameDisplayFsStack).append(" true >/dev/null 2>&1 || true; ")
            }
            append("am task set-windowing-mode ").append(taskId).append(" 1 >/dev/null 2>&1 || ")
            append("cmd activity task set-windowing-mode ").append(taskId).append(" 1 >/dev/null 2>&1 || true; ")
            append("am task resize ").append(taskId).append(" 0 0 ").append(width).append(' ').append(height).append(" 2>&1 || ")
            append("cmd activity task resize ").append(taskId).append(" 0 0 ").append(width).append(' ').append(height).append(" 2>&1 || true")
        }
        val res = runSuCommand(cmd, timeoutSec = 6L)
        res.exitCode == 0
    }

    private fun findFullscreenStackIdOnDisplay(displayId: Int): Int? {
        if (displayId <= 0) return null
        val dump = runSuCommand("dumpsys activity activities", timeoutSec = 6L)
        if (dump.exitCode != 0 || dump.output.isBlank()) return null
        var inTargetDisplay = false
        var currentStackId: Int? = null
        var isHomeStack = false
        var isFullscreenStack = false
        val dispHeaderRegex = Regex("""^Display #(\d+)\b""")
        for (rawLine in dump.output.lineSequence()) {
            val trimmed = rawLine.trim()
            val dispMatch = dispHeaderRegex.find(trimmed)
            if (dispMatch != null) {
                inTargetDisplay = dispMatch.groupValues[1].toIntOrNull() == displayId
                currentStackId = null
                continue
            }
            if (!inTargetDisplay) continue
            val stackMatch = STACK_HEADER_REGEX.find(trimmed)
            if (stackMatch != null) {
                currentStackId = stackMatch.groupValues[1].toIntOrNull()
                isHomeStack = trimmed.contains("type=home", ignoreCase = true)
                isFullscreenStack = trimmed.contains("mode=fullscreen", ignoreCase = true) &&
                    !trimmed.contains("mode=freeform", ignoreCase = true)
                if (currentStackId != null && currentStackId > 0 && !isHomeStack && isFullscreenStack) {
                    return currentStackId
                }
            }
        }
        return null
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
            if (trimmed.contains("Task{") ||
                trimmed.startsWith("* Task") ||
                trimmed.contains("Task id #") ||
                trimmed.contains("taskId=")
            ) {
                val id = ANDROID10_TASK_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: STRICT_TASK_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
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

    private val WINDOWING_MODE_REGEX = Regex("""\bwindowingMode=(\d+)""")
    private val STACK_HEADER_REGEX = Regex("""^Stack #(\d+):""")
    private val ANDROID10_TASK_ID_REGEX = Regex("""\bTask id #(\d+)""")

    /**
     * Clears clone tasks/stacks stuck in Android Freeform (`mode=freeform`, `mWindowingMode=freeform`,
     * or `windowingMode=5`) so Android removes the white caption bar (`[] ×`).
     * When [removeStacks] is true (use before launch/re-tile), stale freeform stacks belonging to
     * target clone packages are removed via `am stack remove` so Android cannot recycle old bounds.
     */
    fun clearStuckFreeformTasks(packageNames: List<String>, removeStacks: Boolean = false): Int {
        val valid = packageNames.filter { isValidPackageName(it) }.distinct()
        if (valid.isEmpty()) return 0
        val dump = runSuCommand("dumpsys activity activities", timeoutSec = 8L)
        if (dump.exitCode != 0 || dump.output.isBlank()) return 0

        val targets = valid.associateWith { buildPackageBoundaryRegex(it) }
        val freeformTaskIds = linkedSetOf<Int>()
        val freeformStackIds = linkedSetOf<Int>()
        var fullscreenStackId: Int? = null

        var currentStackId: Int? = null
        var isHomeStack = false
        var isFreeformStack = false
        var stackMatchesTarget = false

        var currentTaskId: Int? = null
        var isHomeTask = false
        var isFreeformTask = false
        var taskMatchesTarget = false

        fun flushCurrentTask() {
            val tid = currentTaskId ?: return
            if (!isHomeTask && !isHomeStack && (isFreeformTask || isFreeformStack) && taskMatchesTarget) {
                freeformTaskIds.add(tid)
            }
        }

        fun flushCurrentStack() {
            val sid = currentStackId ?: return
            if (!isHomeStack && isFreeformStack && stackMatchesTarget) {
                freeformStackIds.add(sid)
            }
        }

        for (rawLine in dump.output.lineSequence()) {
            val trimmed = rawLine.trim()
            val stackMatch = STACK_HEADER_REGEX.find(trimmed)
            if (stackMatch != null) {
                flushCurrentTask()
                flushCurrentStack()
                val sid = stackMatch.groupValues[1].toIntOrNull()
                currentStackId = sid
                isHomeStack = trimmed.contains("type=home", ignoreCase = true)
                isFreeformStack = trimmed.contains("mode=freeform", ignoreCase = true)
                stackMatchesTarget = false
                if (!isHomeStack &&
                    trimmed.contains("type=standard", ignoreCase = true) &&
                    trimmed.contains("mode=fullscreen", ignoreCase = true) &&
                    sid != null && sid > 0 && fullscreenStackId == null
                ) {
                    fullscreenStackId = sid
                }
                currentTaskId = null
                isHomeTask = false
                isFreeformTask = false
                taskMatchesTarget = false
                continue
            }

            val isTaskHeader = trimmed.contains("Task{") ||
                trimmed.startsWith("* Task") ||
                trimmed.contains("Task id #") ||
                trimmed.contains("taskId=")
            if (isTaskHeader) {
                val id = ANDROID10_TASK_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: STRICT_TASK_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: TASK_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (id != null && id > 0 && id != currentTaskId) {
                    flushCurrentTask()
                    currentTaskId = id
                    isHomeTask = trimmed.contains("type=home", ignoreCase = true)
                    isFreeformTask = isFreeformStack
                    taskMatchesTarget = false
                }
            }

            val modeNum = WINDOWING_MODE_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val hasFreeformFlag = modeNum == 5 ||
                trimmed.contains("mode=freeform", ignoreCase = true) ||
                trimmed.contains("mWindowingMode=freeform", ignoreCase = true)
            if (hasFreeformFlag) {
                if (currentTaskId == null) isFreeformStack = true else isFreeformTask = true
            }

            if (targets.values.any { it.containsMatchIn(trimmed) }) {
                if (currentStackId != null) stackMatchesTarget = true
                if (currentTaskId != null) taskMatchesTarget = true
            }
        }
        flushCurrentTask()
        flushCurrentStack()

        if (freeformTaskIds.isEmpty() && freeformStackIds.isEmpty()) return 0
        val cmds = mutableListOf<String>()
        if (removeStacks) {
            freeformStackIds.forEach { sid ->
                cmds.add("(am stack remove $sid >/dev/null 2>&1 || cmd activity stack remove $sid >/dev/null 2>&1 || true)")
            }
        } else {
            val fsId = fullscreenStackId
            freeformTaskIds.forEach { tid ->
                val movePart = if (fsId != null) {
                    "am stack move-task $tid $fsId true >/dev/null 2>&1 || "
                } else ""
                cmds.add("(${movePart}am task set-windowing-mode $tid 1 >/dev/null 2>&1 || cmd activity task set-windowing-mode $tid 1 >/dev/null 2>&1 || true)")
            }
        }
        if (cmds.isNotEmpty()) {
            runSuCommand(cmds.joinToString("; "), timeoutSec = 8L)
        }
        return if (removeStacks) freeformStackIds.size + freeformTaskIds.size else freeformTaskIds.size
    }

    /**
     * Arranges clone windows strictly using RoyXer's App Cloner floating-window XML layout
     * (never forcing Android Freeform mode or leaving the white caption bar).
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

        // Always turn off Android Freeform global flags and remove stale freeform stacks before re-tiling
        disableFreeformWindowSupport()
        clearStuckFreeformTasks(packageNames, removeStacks = arrangeAppClonerXml)
        if (arrangeAppClonerXml) {
            lockLandscapeOnce()
            kotlinx.coroutines.delay(350L)
        }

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
        var lastError = ""
        packageNames.forEachIndexed { idx, pkg ->
            val bounds = gridBounds[idx]
            if (arrangeAppClonerXml) {
                val xmlRes = applyAppClonerFloatingBounds(
                    context = context,
                    packageName = pkg,
                    bounds = bounds,
                    stopFirst = true,
                    allowNegativeCache = false
                )
                if (xmlRes.isSuccess) {
                    xmlArranged++
                } else {
                    lastError = xmlRes.exceptionOrNull()?.message.orEmpty()
                }
            } else if (findAppClonerLayoutXml(context, pkg, allowNegativeCache = false).isSuccess) {
                xmlArranged++
            }
        }

        when {
            !arrangeAppClonerXml && xmlArranged > 0 -> WindowTileResult(
                true,
                xmlArranged,
                "ทุกจอใช้เลย์เอาต์ App Cloner XML (${screenW}×${screenH}) อยู่แล้ว"
            )
            xmlArranged > 0 -> WindowTileResult(
                true,
                xmlArranged,
                "จัดเรียงหน้าต่าง App Cloner (${screenW}×${screenH}) แล้ว $xmlArranged/${packageNames.size} จอ • ปิดโหมด Freeform แล้ว (รีบูตเครื่อง 1 ครั้งถ้าแถบขาวยังค้าง)"
            )
            else -> WindowTileResult(
                false,
                0,
                lastError.ifBlank { "ไม่พบไฟล์ Floating window ของ App Cloner (กรุณาเปิด Floating app ใน App Cloner และเคยเข้าโคลน 1 ครั้ง)" }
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

    /**
     * Safely clears only temporary cache/code_cache directories for clone packages
     * without touching cookies, SQLite databases, files, or autoexec scripts.
     */
    suspend fun clearCloneCaches(packages: List<String>): Int = withContext(Dispatchers.IO) {
        val valid = packages.filter { isValidPackageName(it) }.distinct()
        if (valid.isEmpty()) return@withContext 0
        val script = valid.joinToString("\n") { pkg ->
            "rm -rf /data/data/$pkg/cache/* /data/data/$pkg/code_cache/* /data/data/$pkg/files/logs/* /data/data/$pkg/files/http/* /storage/emulated/0/Android/data/$pkg/cache/* /storage/emulated/0/Android/data/$pkg/files/logs/* /storage/emulated/0/Android/data/$pkg/files/http/* 2>/dev/null || true"
        }
        val res = runSuCommand(script, timeoutSec = 10L)
        if (res.exitCode == 0) valid.size else 0
    }

    /**
     * Applies reversible system optimizations via Root:
     * disables system animations and/or sets Android smallest-width DPI (`wm density`)
     * using `density = round(min(physicalW, physicalH) * 160 / displayDpi)` so presets
     * like 400 / 500 / 600 / 700 work identically to Developer Options → Smallest width.
     */
    suspend fun applySystemTweaks(
        disableAnimations: Boolean,
        scaleDisplay: Boolean,
        displayDpi: Int = 400
    ): Boolean = withContext(Dispatchers.IO) {
        val cmds = mutableListOf<String>()
        if (disableAnimations) {
            cmds.add("settings put global window_animation_scale 0 2>/dev/null || true")
            cmds.add("settings put global transition_animation_scale 0 2>/dev/null || true")
            cmds.add("settings put global animator_duration_scale 0 2>/dev/null || true")
        }
        if (scaleDisplay) {
            val sizeRes = runSuCommand("wm size", timeoutSec = 4L)
            val physSizeMatch = Regex("""Physical size:\s*(\d+)x(\d+)""").find(sizeRes.output)
            val w = physSizeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val h = physSizeMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
            val minSide = minOf(w, h)
            if (minSide >= 320) {
                val safeDp = displayDpi.coerceIn(240, 1000)
                val targetDensity = ((minSide * 160.0) / safeDp.toDouble()).roundToInt().coerceIn(72, 640)
                cmds.add("wm size reset 2>/dev/null || true")
                cmds.add("wm density $targetDensity 2>/dev/null || true")
            }
        }
        if (cmds.isEmpty()) return@withContext true
        runSuCommand(cmds.joinToString("; "), timeoutSec = 6L).exitCode == 0
    }

    suspend fun restoreAnimations(): Boolean = withContext(Dispatchers.IO) {
        val cmd = listOf(
            "settings put global window_animation_scale 1 2>/dev/null || true",
            "settings put global transition_animation_scale 1 2>/dev/null || true",
            "settings put global animator_duration_scale 1 2>/dev/null || true"
        ).joinToString("; ")
        runSuCommand(cmd, timeoutSec = 6L).exitCode == 0
    }

    suspend fun restoreDisplaySize(): Boolean = withContext(Dispatchers.IO) {
        val cmd = listOf(
            "wm size reset 2>/dev/null || true",
            "wm density reset 2>/dev/null || true"
        ).joinToString("; ")
        runSuCommand(cmd, timeoutSec = 6L).exitCode == 0
    }

    private var savedPeakRefreshRate: String? = null
    private var savedMinRefreshRate: String? = null
    private var savedUserRefreshRate: String? = null
    private var refreshRateLocked = false

    suspend fun applyRefreshRate60(): Boolean = withContext(Dispatchers.IO) {
        if (!refreshRateLocked) {
            savedPeakRefreshRate = runSuCommand("settings get system peak_refresh_rate", timeoutSec = 3L).output.trim()
            savedMinRefreshRate = runSuCommand("settings get system min_refresh_rate", timeoutSec = 3L).output.trim()
            savedUserRefreshRate = runSuCommand("settings get system user_refresh_rate", timeoutSec = 3L).output.trim()
        }
        val cmd = listOf(
            "settings put system peak_refresh_rate 60 2>/dev/null || true",
            "settings put system min_refresh_rate 60 2>/dev/null || true",
            "settings put system user_refresh_rate 60 2>/dev/null || true"
        ).joinToString("; ")
        val ok = runSuCommand(cmd, timeoutSec = 6L).exitCode == 0
        if (ok) refreshRateLocked = true
        ok
    }

    suspend fun restoreRefreshRate(): Boolean = withContext(Dispatchers.IO) {
        fun restoreCmd(key: String, saved: String?): String {
            val clean = saved?.trim().orEmpty()
            return if (clean.isEmpty() || clean == "null") {
                "settings delete system $key 2>/dev/null || true"
            } else {
                "settings put system $key $clean 2>/dev/null || true"
            }
        }
        val cmd = listOf(
            restoreCmd("peak_refresh_rate", savedPeakRefreshRate),
            restoreCmd("min_refresh_rate", savedMinRefreshRate),
            restoreCmd("user_refresh_rate", savedUserRefreshRate)
        ).joinToString("; ")
        savedPeakRefreshRate = null
        savedMinRefreshRate = null
        savedUserRefreshRate = null
        refreshRateLocked = false
        runSuCommand(cmd, timeoutSec = 6L).exitCode == 0
    }

    /**
     * Applies both reversible Ultra Low system optimizations via Root.
     */
    suspend fun applyUltraLowSystemTweaks(): Boolean =
        applySystemTweaks(disableAnimations = true, scaleDisplay = false, displayDpi = 400)

    /**
     * Restores original display size, density, refresh rate, rotation, and Android animation scales.
     */
    suspend fun restoreSystemTweaks(): Boolean = withContext(Dispatchers.IO) {
        val ok1 = restoreDisplaySize()
        val ok2 = restoreAnimations()
        val ok3 = restoreRefreshRate()
        val ok4 = restoreRotation()
        ok1 && ok2 && ok3 && ok4
    }

    data class RawProcSample(
        val pid: Int,
        val rssKb: Long,
        val cpuTicks: Long
    )

    suspend fun readDeviceTempCelsius(): Float? = withContext(Dispatchers.IO) {
        val raw = runCatching {
            File("/sys/class/thermal/thermal_zone0/temp").bufferedReader().use { it.readLine() }
        }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            ?: run {
                val res = runSuCommand("cat /sys/class/thermal/thermal_zone0/temp 2>/dev/null", timeoutSec = 2L)
                if (res.exitCode == 0) res.output.lineSequence().firstOrNull()?.trim() else null
            }
        val num = raw?.toFloatOrNull() ?: return@withContext null
        val tempC = if (num > 200f) num / 1000f else num
        tempC.takeIf { it in 0f..130f }
    }

    /**
     * Collects PID, RSS (kB), and cumulative CPU ticks (utime+stime) for all given packages in one su call.
     */
    suspend fun sampleProcessStats(packages: List<String>): Map<String, RawProcSample> = withContext(Dispatchers.IO) {
        val valid = packages.filter { isValidPackageName(it) }
        if (valid.isEmpty()) return@withContext emptyMap()
        val quotedPkgs = valid.joinToString(" ") { shQuote(it) }
        val script = """
            for p in $quotedPkgs; do
              pid=${'$'}(pidof "${'$'}p" 2>/dev/null | awk '{print ${'$'}1}')
              if [ -n "${'$'}pid" ] && [ -r "/proc/${'$'}pid/stat" ]; then
                stat_line=${'$'}(cat "/proc/${'$'}pid/stat" 2>/dev/null)
                after=${'$'}{stat_line##*) }
                ticks=${'$'}(echo "${'$'}after" | awk '{print ${'$'}12 + ${'$'}13}')
                rss=${'$'}(awk '/^VmRSS:/{print ${'$'}2; exit}' "/proc/${'$'}pid/status" 2>/dev/null)
                echo "PROC|${'$'}p|${'$'}pid|${'$'}{rss:-0}|${'$'}{ticks:-0}"
              fi
            done
        """.trimIndent()
        val res = runSuCommand(script, timeoutSec = 10L)
        if (res.exitCode != 0 || res.output.isBlank()) return@withContext emptyMap()
        val out = HashMap<String, RawProcSample>(valid.size)
        res.output.lineSequence().forEach { line ->
            if (!line.startsWith("PROC|")) return@forEach
            val parts = line.split('|')
            if (parts.size < 5) return@forEach
            val pkg = parts[1].trim()
            val pid = parts[2].trim().toIntOrNull() ?: return@forEach
            val rssKb = parts[3].trim().toLongOrNull() ?: 0L
            val ticks = parts[4].trim().toLongOrNull() ?: 0L
            out[pkg] = RawProcSample(pid = pid, rssKb = rssKb, cpuTicks = ticks)
        }
        out
    }

    /**
     * Captures a single full-screen frame via root screencap and crops each clone's grid slot bounds.
     * Skips capture when the captured frame is not landscape so coordinates stay aligned with tiled clones.
     */
    suspend fun captureCroppedThumbnails(
        context: Context,
        orderedPackages: List<String>,
        targetMaxWidth: Int = 360
    ): Map<String, Bitmap> = withContext(Dispatchers.IO) {
        if (orderedPackages.isEmpty()) return@withContext emptyMap()
        val boundsList = computeGridBounds(context, orderedPackages.size, forceLandscape = true)
        if (boundsList.size != orderedPackages.size) return@withContext emptyMap()
        val (dispW, dispH) = readDisplaySize(context, forceLandscape = true)
        if (dispW <= 0 || dispH <= 0) return@withContext emptyMap()

        val tmpPath = "/data/local/tmp/ice_grid_cap.png"
        val cacheFile = File(context.cacheDir, "ice_grid_cap.png")
        val capCmd = "screencap -p $tmpPath && chmod 644 $tmpPath && cp $tmpPath ${shQuote(cacheFile.absolutePath)} && chmod 644 ${shQuote(cacheFile.absolutePath)} && rm -f $tmpPath"
        val res = runSuCommand(capCmd, timeoutSec = 8L)
        if (res.exitCode != 0 || !cacheFile.exists() || cacheFile.length() < 1024L) {
            runCatching { cacheFile.delete() }
            return@withContext emptyMap()
        }

        var fullBmp: Bitmap? = null
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(cacheFile.absolutePath, boundsOpts)
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW <= 0 || rawH <= 0 || rawW < rawH) {
                return@withContext emptyMap()
            }
            val sampleSize = when {
                rawW >= 2200 -> 2
                else -> 1
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            fullBmp = BitmapFactory.decodeFile(cacheFile.absolutePath, decodeOpts)
                ?: return@withContext emptyMap()
            val bmpW = fullBmp.width
            val bmpH = fullBmp.height
            val scaleX = bmpW.toFloat() / dispW.toFloat()
            val scaleY = bmpH.toFloat() / dispH.toFloat()

            val result = LinkedHashMap<String, Bitmap>(orderedPackages.size)
            orderedPackages.forEachIndexed { idx, pkg ->
                val rect = boundsList[idx]
                val left = (rect.left * scaleX).roundToInt().coerceIn(0, bmpW - 1)
                val top = (rect.top * scaleY).roundToInt().coerceIn(0, bmpH - 1)
                val right = (rect.right * scaleX).roundToInt().coerceIn(left + 1, bmpW)
                val bottom = (rect.bottom * scaleY).roundToInt().coerceIn(top + 1, bmpH)
                val cropW = (right - left).coerceAtLeast(1)
                val cropH = (bottom - top).coerceAtLeast(1)
                if (cropW < 16 || cropH < 16) return@forEachIndexed
                val cropped = Bitmap.createBitmap(fullBmp, left, top, cropW, cropH)
                val finalBmp = if (cropW > targetMaxWidth) {
                    val outH = ((cropH.toFloat() * targetMaxWidth) / cropW.toFloat()).roundToInt().coerceAtLeast(1)
                    val scaled = Bitmap.createScaledBitmap(cropped, targetMaxWidth, outH, true)
                    if (scaled != cropped) cropped.recycle()
                    scaled
                } else {
                    cropped
                }
                result[pkg] = finalBmp
            }
            result
        } catch (_: Throwable) {
            emptyMap()
        } finally {
            fullBmp?.recycle()
            runCatching { cacheFile.delete() }
        }
    }
}
