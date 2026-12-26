package com.example.system

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.MotionEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets

/**
 * Client wrapper communicating over loopback (127.0.0.1) with [RootVirtualDisplayDaemon].
 */
object VirtualDisplayManager {

    const val DEFAULT_WIDTH = 640
    const val DEFAULT_HEIGHT = 360
    const val DEFAULT_DPI = 160
    private const val PORT = RootVirtualDisplayDaemon.DEFAULT_PORT
    private const val EXPECTED_PROTO = RootVirtualDisplayDaemon.PROTOCOL_VERSION

    private val daemonMutex = Mutex()
    private val imeHideInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

    @Volatile
    var activeViewerPackage: String? = null

    @Volatile
    private var activePort: Int = PORT

    @Volatile
    private var authToken: String = ""

    @Volatile
    private var lastSocketError: String = ""

    @Volatile
    private var lastPingReply: String = ""

    private val lastCropRects = java.util.concurrent.ConcurrentHashMap<String, IntArray>()

    private fun getOrCreateToken(context: Context?): String {
        authToken.takeIf { it.isNotEmpty() }?.let { return it }
        if (context != null) {
            val file = java.io.File(context.filesDir, "vdisp.token")
            val existing = runCatching {
                if (file.exists()) file.readText().trim() else ""
            }.getOrDefault("")
            if (existing.length >= 32) {
                authToken = existing
                return existing
            }
            val bytes = ByteArray(16)
            java.security.SecureRandom().nextBytes(bytes)
            val generated = bytes.joinToString("") { "%02x".format(it) }
            runCatching {
                file.writeText(generated)
                file.setReadable(true, true)
                file.setWritable(true, true)
            }
            authToken = generated
            return generated
        }
        return authToken
    }

    private fun sanitizeKey(packageName: String): String =
        packageName.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun formatAuthCmd(cmd: String): String {
        val tok = authToken
        return if (tok.isNotEmpty()) "AUTH $tok $cmd" else cmd
    }

    private fun isHealthyPong(reply: String?): Boolean {
        if (reply == null) return false
        return reply.startsWith("PONG $EXPECTED_PROTO ") && reply.contains("AUTH_OK")
    }

    suspend fun ping(): Boolean = withContext(Dispatchers.IO) {
        isHealthyPong(sendRawLine(formatAuthCmd("PING")))
    }

    private fun discoverActivePortFromLog(): Int? {
        val readyLine = RootHelper.runSuCommand(
            "grep -m1 '^READY ' /data/local/tmp/ice_vdisp.log 2>/dev/null || true",
            timeoutSec = 2L
        ).output.trim()
        val parsedPort = readyLine.split(' ').getOrNull(2)?.toIntOrNull()
        return parsedPort?.takeIf { it in 1024..65535 }
    }

    private fun isDaemonPidAlive(): Boolean {
        val out = RootHelper.runSuCommand(
            "pid=\$(cat /data/local/tmp/ice_vdisp.pid 2>/dev/null); " +
                "if [ -n \"\$pid\" ] && kill -0 \"\$pid\" 2>/dev/null; then echo YES; else echo NO; fi",
            timeoutSec = 2L
        ).output.trim()
        return out == "YES"
    }

    private suspend fun pingWithRetry(
        attempts: Int,
        delayMs: Long,
        connectTimeoutMs: Int = 2000,
        readTimeoutMs: Int = 6000
    ): String? {
        var lastReply: String? = null
        repeat(attempts) { idx ->
            val reply = sendRawLine(
                formatAuthCmd("PING"),
                connectTimeoutMs = connectTimeoutMs,
                readTimeoutMs = readTimeoutMs
            )
            lastReply = reply
            if (isHealthyPong(reply)) return reply
            if (reply != null && (reply.contains("AUTH_FAIL") || (reply.startsWith("PONG ") && !reply.startsWith("PONG $EXPECTED_PROTO ")))) {
                return reply
            }
            if (idx < attempts - 1) delay(delayMs)
        }
        return lastReply
    }

    suspend fun ensureDaemonRunning(context: Context): Result<Unit> = daemonMutex.withLock {
        withContext(Dispatchers.IO) {
            val token = getOrCreateToken(context)
            var pingReply = pingWithRetry(attempts = 3, delayMs = 350L)
            if (isHealthyPong(pingReply)) {
                return@withContext Result.success(Unit)
            }

            // Before killing anything, check if the daemon fell back to an alternate port in ice_vdisp.log
            val mismatchReply = pingReply != null &&
                (pingReply.contains("AUTH_FAIL") || (pingReply.startsWith("PONG ") && !pingReply.startsWith("PONG $EXPECTED_PROTO ")))
            if (!mismatchReply) {
                val logPort = discoverActivePortFromLog()
                if (logPort != null && logPort != activePort) {
                    activePort = logPort
                    pingReply = pingWithRetry(attempts = 2, delayMs = 300L)
                    if (isHealthyPong(pingReply)) {
                        return@withContext Result.success(Unit)
                    }
                }
                // If PID is still alive and just busy under heavy multi-clone load, wait longer instead of nuking all live displays
                if (isDaemonPidAlive()) {
                    pingReply = pingWithRetry(
                        attempts = 4,
                        delayMs = 500L,
                        connectTimeoutMs = 2500,
                        readTimeoutMs = 8000
                    )
                    if (isHealthyPong(pingReply)) {
                        return@withContext Result.success(Unit)
                    }
                }
            }

            // Only force-clean when daemon is genuinely dead, incompatible, or persistently unresponsive
            if (pingReply != null && pingReply.startsWith("PONG")) {
                sendRawLine(formatAuthCmd("SHUTDOWN"), connectTimeoutMs = 1500, readTimeoutMs = 2500)
            }
            val killCmd = "if [ -f /data/local/tmp/ice_vdisp.pid ]; then " +
                "kill -9 \$(cat /data/local/tmp/ice_vdisp.pid) 2>/dev/null || true; " +
                "rm -f /data/local/tmp/ice_vdisp.pid; fi; " +
                "for p in /proc/[0-9]*; do " +
                "case \"\$(tr '\\0' ' ' < \"\$p/cmdline\" 2>/dev/null)\" in " +
                "*RootVirtualDisplayDaemon*) kill -9 \"\${p##*/}\" 2>/dev/null || true ;; " +
                "esac; done; " +
                "rm -f /data/local/tmp/ice_vdisp.log"
            RootHelper.runSuCommand(killCmd, timeoutSec = 4L)
            delay(350L)

            val apkPath = context.applicationInfo.sourceDir
            val qApk = "'" + apkPath.replace("'", "'\"'\"'") + "'"
            val qTok = "'" + token.replace("'", "'\"'\"'") + "'"
            val daemonClass = RootVirtualDisplayDaemon::class.java.name
            val appProc = if (java.io.File("/system/bin/app_process64").exists()) {
                "/system/bin/app_process64"
            } else {
                "/system/bin/app_process"
            }
            val setsidPrefix = if (java.io.File("/system/bin/setsid").exists() || java.io.File("/system/xbin/setsid").exists()) "setsid " else ""
            val runScript = "/data/local/tmp/ice_vdisp_run.sh"
            val redir = "</dev/null >/data/local/tmp/ice_vdisp.log 2>&1 &"

            // Binder captures calling UID when /dev/binder is first opened.
            // Using a standalone launcher script avoids all nested-quoting and `mcid su -c` quirks:
            // verified on Redfinger Android 10 (KVIP-8): `su 1000 /system/bin/id` -> uid=1000(system).
            val writeScriptCmd =
                "cat > $runScript <<'ICE_EOF'\n" +
                    "#!/system/bin/sh\n" +
                    "export ICE_VDISP_TOKEN=$qTok\n" +
                    "export CLASSPATH=$qApk\n" +
                    "exec $appProc /system/bin $daemonClass $PORT $qTok\n" +
                    "ICE_EOF\n" +
                    "chmod 755 $runScript"
            val startCmd =
                "$writeScriptCmd\n" +
                    "if su 1000 /system/bin/id 2>/dev/null | grep -q 'uid=1000'; then " +
                        "${setsidPrefix}su 1000 /system/bin/sh $runScript $redir " +
                    "elif su 2000 /system/bin/id 2>/dev/null | grep -q 'uid=2000'; then " +
                        "${setsidPrefix}su 2000 /system/bin/sh $runScript $redir " +
                    "elif su shell /system/bin/id 2>/dev/null | grep -q 'uid=2000'; then " +
                        "${setsidPrefix}su shell /system/bin/sh $runScript $redir " +
                    "elif su 1000 -c id 2>/dev/null | grep -q 'uid=1000'; then " +
                        "${setsidPrefix}su 1000 -c $runScript $redir " +
                    "elif su 2000 -c id 2>/dev/null | grep -q 'uid=2000'; then " +
                        "${setsidPrefix}su 2000 -c $runScript $redir " +
                    "else " +
                        "${setsidPrefix}/system/bin/sh $runScript $redir " +
                    "fi; echo \$! > /data/local/tmp/ice_vdisp.pid"
            val res = RootHelper.runSuCommand(startCmd, timeoutSec = 5L)
            if (res.exitCode != 0) {
                return@withContext Result.failure(
                    IllegalStateException("เริ่มตัวช่วย Virtual Display ไม่สำเร็จ (exit ${res.exitCode})")
                )
            }
            activePort = PORT
            lastPingReply = ""
            lastSocketError = ""
            repeat(25) { attempt ->
                delay(200L)
                // Check fallback port from READY line without spawning su on every single loop tick
                if (attempt == 1 || attempt % 3 == 0) {
                    discoverActivePortFromLog()?.let { parsedPort ->
                        activePort = parsedPort
                    }
                }
                val reply = sendRawLine(formatAuthCmd("PING"))
                lastPingReply = reply.orEmpty()
                if (isHealthyPong(reply)) {
                    return@withContext Result.success(Unit)
                }
            }
            val aliveCheck = RootHelper.runSuCommand(
                "pid=\$(cat /data/local/tmp/ice_vdisp.pid 2>/dev/null); " +
                    "if [ -n \"\$pid\" ] && kill -0 \"\$pid\" 2>/dev/null; then echo YES; else echo NO; fi",
                timeoutSec = 2L
            ).output.trim()
            val logHint = RootHelper.runSuCommand("tail -n 3 /data/local/tmp/ice_vdisp.log 2>/dev/null", timeoutSec = 2L)
                .output.trim().replace('\n', ' ').take(120)
            val diag = buildString {
                append("p=$activePort alive=$aliveCheck")
                if (lastPingReply.isNotBlank()) append(" pong='$lastPingReply'")
                if (lastSocketError.isNotBlank()) append(" err='$lastSocketError'")
                if (logHint.isNotBlank()) append(" log='$logHint'")
            }
            Result.failure(
                IllegalStateException("ตัวช่วย Virtual Display ไม่ตอบสนอง ($diag)")
            )
        }
    }

    suspend fun createOrGetDisplay(
        context: Context,
        packageName: String,
        width: Int = DEFAULT_WIDTH,
        height: Int = DEFAULT_HEIGHT,
        dpi: Int = DEFAULT_DPI
    ): Result<Int> {
        val ready = ensureDaemonRunning(context)
        if (ready.isFailure) return Result.failure(ready.exceptionOrNull()!!)
        return withContext(Dispatchers.IO) {
            val key = sanitizeKey(packageName)
            val reply = sendLine("CREATE $key $width $height $dpi")
                ?: return@withContext Result.failure(IllegalStateException("เชื่อมต่อตัวช่วย Virtual Display ไม่ได้"))
            if (reply.startsWith("OK ")) {
                val id = reply.removePrefix("OK ").trim().toIntOrNull()
                if (id != null && id > 0) return@withContext Result.success(id)
            }
            Result.failure(IllegalStateException("สร้าง Virtual Display ไม่ผ่าน: $reply"))
        }
    }

    suspend fun listDisplays(context: Context? = null): Map<String, Int> = withContext(Dispatchers.IO) {
        if (context != null) {
            getOrCreateToken(context)
        }
        var reply = sendLine("LIST", connectTimeoutMs = 1800, readTimeoutMs = 4500)
        if (reply == null || !reply.startsWith("OK")) {
            discoverActivePortFromLog()?.let { parsedPort ->
                if (parsedPort != activePort) {
                    activePort = parsedPort
                    reply = sendLine("LIST", connectTimeoutMs = 1800, readTimeoutMs = 4500)
                }
            }
        }
        val finalReply = reply ?: return@withContext emptyMap()
        if (!finalReply.startsWith("OK")) return@withContext emptyMap()
        val body = finalReply.removePrefix("OK").trim()
        if (body.isEmpty()) return@withContext emptyMap()
        val out = LinkedHashMap<String, Int>()
        body.split(',').forEach { pair ->
            val sep = pair.indexOf('=')
            if (sep <= 0) return@forEach
            val key = pair.substring(0, sep).trim()
            val id = pair.substring(sep + 1).trim().toIntOrNull()
            if (key.isNotEmpty() && id != null && id > 0) {
                out[key] = id
            }
        }
        out
    }

    suspend fun destroyDisplay(packageName: String) = withContext(Dispatchers.IO) {
        val key = sanitizeKey(packageName)
        lastCropRects.remove(key)
        sendLine("DESTROY $key")
        Unit
    }

    suspend fun destroyAllDisplays() = withContext(Dispatchers.IO) {
        lastCropRects.clear()
        sendLine("DESTROY_ALL")
        sendLine("SHUTDOWN")
        Unit
    }

    suspend fun fetchFrame(packageName: String, quality: Int = 65): Bitmap? = withContext(Dispatchers.IO) {
        val key = sanitizeKey(packageName)
        try {
            Socket().use { sock ->
                sock.connect(InetSocketAddress("127.0.0.1", activePort), 1800)
                sock.soTimeout = 3500
                val out = DataOutputStream(BufferedOutputStream(sock.getOutputStream()))
                val input = DataInputStream(BufferedInputStream(sock.getInputStream()))
                val cmd = formatAuthCmd("FRAME $key $quality")
                out.write("$cmd\n".toByteArray(StandardCharsets.UTF_8))
                out.flush()
                val header = readLineAscii(input) ?: return@withContext null
                if (!header.startsWith("FRAME ")) return@withContext null
                val headerParts = header.trim().split(' ')
                val len = headerParts.getOrNull(1)?.toIntOrNull() ?: return@withContext null
                if (len <= 0 || len > 5 * 1024 * 1024) return@withContext null
                if (headerParts.size >= 6) {
                    val cl = headerParts[2].toIntOrNull()
                    val ct = headerParts[3].toIntOrNull()
                    val cr = headerParts[4].toIntOrNull()
                    val cb = headerParts[5].toIntOrNull()
                    if (cl != null && ct != null && cr != null && cb != null && cl >= 0 && ct >= 0 && cr > cl && cb > ct) {
                        lastCropRects[key] = intArrayOf(cl, ct, cr, cb)
                    } else {
                        lastCropRects.remove(key)
                    }
                } else {
                    lastCropRects.remove(key)
                }
                val bytes = ByteArray(len)
                input.readFully(bytes)
                BitmapFactory.decodeByteArray(bytes, 0, len)
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun sendTouch(
        packageName: String,
        action: Int,
        normX: Float,
        normY: Float,
        downTimeMs: Long,
        width: Int = DEFAULT_WIDTH,
        height: Int = DEFAULT_HEIGHT
    ): Boolean = withContext(Dispatchers.IO) {
        val key = sanitizeKey(packageName)
        val crop = lastCropRects[key]
        val nx = normX.coerceIn(0f, 1f)
        val ny = normY.coerceIn(0f, 1f)
        val x = if (crop != null && crop.size == 4) crop[0] + nx * (crop[2] - crop[0]) else nx * width
        val y = if (crop != null && crop.size == 4) crop[1] + ny * (crop[3] - crop[1]) else ny * height
        val reply = sendLine("TOUCH $key $action $x $y $downTimeMs")
        reply == "OK" || reply == "FALLBACK"
    }

    suspend fun sendTap(
        packageName: String,
        normX: Float,
        normY: Float,
        width: Int = DEFAULT_WIDTH,
        height: Int = DEFAULT_HEIGHT
    ): Boolean = withContext(Dispatchers.IO) {
        val now = android.os.SystemClock.uptimeMillis()
        val okDown = sendTouch(packageName, MotionEvent.ACTION_DOWN, normX, normY, now, width, height)
        delay(35L)
        val okUp = sendTouch(packageName, MotionEvent.ACTION_UP, normX, normY, now, width, height)
        okDown || okUp
    }

    suspend fun sendSwipe(
        packageName: String,
        normX1: Float,
        normY1: Float,
        normX2: Float,
        normY2: Float,
        durationMs: Int = 220,
        width: Int = DEFAULT_WIDTH,
        height: Int = DEFAULT_HEIGHT
    ): Boolean = withContext(Dispatchers.IO) {
        val key = sanitizeKey(packageName)
        val crop = lastCropRects[key]
        val nx1 = normX1.coerceIn(0f, 1f)
        val ny1 = normY1.coerceIn(0f, 1f)
        val nx2 = normX2.coerceIn(0f, 1f)
        val ny2 = normY2.coerceIn(0f, 1f)
        val x1 = (if (crop != null && crop.size == 4) crop[0] + nx1 * (crop[2] - crop[0]) else nx1 * width).toInt()
        val y1 = (if (crop != null && crop.size == 4) crop[1] + ny1 * (crop[3] - crop[1]) else ny1 * height).toInt()
        val x2 = (if (crop != null && crop.size == 4) crop[0] + nx2 * (crop[2] - crop[0]) else nx2 * width).toInt()
        val y2 = (if (crop != null && crop.size == 4) crop[1] + ny2 * (crop[3] - crop[1]) else ny2 * height).toInt()
        sendLine("SWIPE $key $x1 $y1 $x2 $y2 $durationMs")?.startsWith("OK") == true
    }

    suspend fun sendKey(packageName: String, keyCode: Int): Boolean = withContext(Dispatchers.IO) {
        val key = sanitizeKey(packageName)
        val reply = sendLine("KEY $key $keyCode")
        reply == "OK" || reply == "FALLBACK"
    }

    suspend fun sendText(packageName: String, text: String): Boolean = withContext(Dispatchers.IO) {
        val clean = text.replace("\n", " ").replace("\r", "").trim()
        if (clean.isEmpty()) return@withContext false
        val key = sanitizeKey(packageName)
        val reply = sendLine("TEXT $key $clean")
        reply?.startsWith("OK") == true || reply == "FALLBACK"
    }

    suspend fun forceFullscreen(packageName: String, taskId: Int = -1): Boolean = withContext(Dispatchers.IO) {
        val key = sanitizeKey(packageName)
        val reply = sendLine("FULLSCREEN $key $taskId")
        reply == "OK" || reply == "FALLBACK"
    }

    /**
     * Suppresses soft keyboard popups caused by clone input fields on Virtual Displays:
     * - Re-applies WM IME hide policy on Android 11+ via daemon HIDE_IME when [reapplyPolicy] is true.
     * - On Android 10 (where setDisplayImePolicy does not exist), detects visible keyboard via
     *   `dumpsys input_method` (`mInputShown=true`, `mIsInputViewShown=true`, or non-zero `mImeWindowVis`)
     *   and stops the active IME package without sending KEYCODE_BACK so clone dialogs stay open.
     */
    suspend fun hideImeIfShown(
        excludePackage: String? = null,
        reapplyPolicy: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        if (!imeHideInFlight.compareAndSet(false, true)) return@withContext false
        try {
            if (reapplyPolicy) {
                runCatching { sendLine("HIDE_IME", connectTimeoutMs = 1000, readTimeoutMs = 1500) }
            }
            val safeExclude = excludePackage?.takeIf { it.matches(Regex("^[A-Za-z0-9._]+$")) }
            val cmd = buildString {
                append("IM=\$(dumpsys input_method 2>/dev/null); ")
                append("if echo \"\$IM\" | grep -qE 'mInputShown=true|mIsInputViewShown=true|mImeWindowVis=0x[1-9a-fA-F]'; then ")
                append("IME_PKG=\$(settings get secure default_input_method 2>/dev/null | cut -d/ -f1 | tr -d ' \\r\\n'); ")
                append("if [ -z \"\$IME_PKG\" ] || [ \"\$IME_PKG\" = \"null\" ]; then ")
                append("IME_PKG=\$(echo \"\$IM\" | sed -n 's/.*mCurMethodId=\\([^/[:space:]]*\\).*/\\1/p' | head -n 1 | tr -d ' \\r\\n'); ")
                append("fi; ")
                append("case \"\$IME_PKG\" in ''|null|android|com.android.systemui")
                if (!safeExclude.isNullOrBlank()) {
                    append('|').append(safeExclude)
                }
                append(") echo SKIP ;; ")
                append("*) am force-stop \"\$IME_PKG\" >/dev/null 2>&1 && echo KILLED || echo FAIL ;; ")
                append("esac; else echo HIDDEN; fi")
            }
            val res = RootHelper.runSuCommand(cmd, timeoutSec = 3L)
            res.output.contains("KILLED")
        } catch (_: Throwable) {
            false
        } finally {
            imeHideInFlight.set(false)
        }
    }

    private fun sendLine(
        cmd: String,
        connectTimeoutMs: Int = 2000,
        readTimeoutMs: Int = 6000
    ): String? = sendRawLine(formatAuthCmd(cmd), connectTimeoutMs, readTimeoutMs)

    private fun sendRawLine(
        cmd: String,
        connectTimeoutMs: Int = 2000,
        readTimeoutMs: Int = 6000
    ): String? = try {
        Socket().use { sock ->
            sock.connect(InetSocketAddress("127.0.0.1", activePort), connectTimeoutMs)
            sock.soTimeout = readTimeoutMs
            val out = DataOutputStream(BufferedOutputStream(sock.getOutputStream()))
            val input = DataInputStream(BufferedInputStream(sock.getInputStream()))
            out.write((cmd + "\n").toByteArray(StandardCharsets.UTF_8))
            out.flush()
            lastSocketError = ""
            readLineAscii(input)
        }
    } catch (t: Throwable) {
        lastSocketError = "${t.javaClass.simpleName}:${t.message}".take(80)
        null
    }

    private fun readLineAscii(input: DataInputStream): String? {
        val baos = ByteArrayOutputStream(128)
        while (true) {
            val b = input.read()
            if (b == -1) return if (baos.size() == 0) null else baos.toString("UTF-8")
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
            if (baos.size() > 4096) break
        }
        return baos.toString("UTF-8")
    }
}
