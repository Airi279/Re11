package com.example.system

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

data class DeltaKeyInfo(
    val path: String,
    val exists: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val currentKey: String
)

/**
 * Discovers, inspects, and writes plain-ASCII `delta_key` files for Delta Executor clones.
 * Supports variable clone folder layouts (e.g. `files/Delta/...`, `files/gloop/external/...`,
 * or custom renamed subfolders discovered dynamically via Root `find`).
 *
 * Does NOT touch encrypted `Cache/ui` or `Cache/data` files.
 */
object DeltaKeyHelper {

    const val GLOBAL_DELTA_LICENSE_PATH = "/storage/emulated/0/Delta/Internals/Cache/license"
    const val GLOBAL_DELTA_KEY_PATH = "/storage/emulated/0/Delta/Internals/Settings/delta_key"
    private const val ANDROID_DATA_ROOT = "/storage/emulated/0/Android/data"
    private const val CACHE_TTL_MS = 5 * 60 * 1000L

    private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z0-9._]+$")
    private val URL_REGEX = Regex("""https?://[^\s<>"'\]\)]+""", RegexOption.IGNORE_CASE)
    private val PRINTABLE_KEY_REGEX = Regex("""^[!-~]{4,256}$""")

    private data class CachedPath(val path: String, val resolvedAtMs: Long)

    private val pathCache = ConcurrentHashMap<String, CachedPath>()

    private fun shQuote(value: String): String =
        "'" + value.replace("'", "'\"'\"'") + "'"

    private fun isValidPackageName(pkg: String): Boolean =
        pkg.length in 3..150 && PACKAGE_NAME_REGEX.matches(pkg)

    private fun candidatePathsForPackage(pkg: String): List<String> = listOf(
        "$ANDROID_DATA_ROOT/$pkg/files/gloop/external/Internals/Cache/license",
        "$ANDROID_DATA_ROOT/$pkg/files/Delta/Internals/Cache/license",
        "$ANDROID_DATA_ROOT/$pkg/files/delta/Internals/Cache/license",
        "$ANDROID_DATA_ROOT/$pkg/files/gloop/external/Internals/Settings/delta_key",
        "$ANDROID_DATA_ROOT/$pkg/files/Delta/Internals/Settings/delta_key",
        "$ANDROID_DATA_ROOT/$pkg/files/delta/Internals/Settings/delta_key"
    )

    private fun isAllowedTargetPath(path: String, pkg: String): Boolean {
        val normalized = path.trim()
        if (normalized.isEmpty() || normalized.contains("..") || normalized.contains('\n') || normalized.contains('\r')) {
            return false
        }
        val pkgPrefix = "$ANDROID_DATA_ROOT/$pkg/files/"
        val isAllowedName = normalized.endsWith("/license") || normalized.endsWith("/delta_key")
        return (normalized.startsWith(pkgPrefix) && isAllowedName) ||
            normalized == GLOBAL_DELTA_LICENSE_PATH ||
            normalized == GLOBAL_DELTA_KEY_PATH
    }

    fun invalidate(packageName: String? = null) {
        if (packageName.isNullOrBlank()) {
            pathCache.clear()
        } else {
            pathCache.remove(packageName)
        }
    }

    private val KEY_SYSTEM_HOST_HINTS = listOf(
        "platoboost",
        "platorelay",
        "deltaexploits",
        "delta-executor",
        "deltaexecutor",
        "gateway.platoboost",
        "auth.platoboost",
        "lootlabs",
        "loot-link",
        "lootlink",
        "lootdest",
        "lootlinks",
        "linkvertise",
        "link-hub",
        "link-center",
        "link-to",
        "direct-link",
        "work.ink",
        "rekonise",
        "boost.ink",
        "sub2unlock",
        "bstlar",
        "keyrblx",
        "pandadevelopment",
        "luarmor",
        "ouo.io",
        "shrinkme"
    )

    private val BLOCKED_HOST_HINTS = listOf(
        "127.0.0.1",
        "localhost",
        "discord.com",
        "discordapp.com",
        "roblox.com"
    )

    private val SIMPLE_HTTP_HOST_REGEX = Regex("""^https?://([^/\s?#]+)""", RegexOption.IGNORE_CASE)

    /**
     * Validates a user-supplied Delta key string (single-line printable ASCII, no control chars).
     */
    fun sanitizeKeyValue(rawKey: String): String? {
        val cleaned = rawKey.trim()
        if (!PRINTABLE_KEY_REGEX.matches(cleaned)) return null
        return cleaned
    }

    /**
     * Normalizes a single candidate URL string while tolerating unencoded query characters.
     */
    private fun normalizeHttpUrl(candidate: String): String? {
        val cleaned = candidate.trim().trimEnd('.', ',', ';', ')', '}', ']')
        if (cleaned.isEmpty()) return null
        val parsed = runCatching {
            val uri = URI(cleaned)
            val scheme = uri.scheme?.lowercase() ?: return@runCatching null
            if ((scheme != "http" && scheme != "https") || uri.host.isNullOrBlank()) return@runCatching null
            cleaned.take(1024)
        }.getOrNull()
        if (parsed != null) return parsed

        // Fallback when raw link contains unencoded characters (e.g. | or ^ in query params)
        val host = SIMPLE_HTTP_HOST_REGEX.find(cleaned)?.groupValues?.getOrNull(1)?.substringAfterLast('@')?.substringBefore(':')
        return if (!host.isNullOrBlank() && host.contains('.')) cleaned.take(1024) else null
    }

    /**
     * Extracts all valid http/https URLs from arbitrary text.
     */
    fun extractAllHttpUrls(rawText: String): List<String> =
        URL_REGEX.findAll(rawText.trim())
            .mapNotNull { normalizeHttpUrl(it.value) }
            .distinct()
            .toList()

    /**
     * Extracts the best valid http/https URL from arbitrary clipboard text,
     * preferring allowlisted key-system URLs when multiple links are present.
     */
    fun extractHttpUrl(rawText: String): String? {
        val urls = extractAllHttpUrls(rawText)
        if (urls.isEmpty()) return null
        return urls.firstOrNull { isLikelyKeySystemUrl(it) } ?: urls.first()
    }

    private fun extractHostLower(url: String): String {
        val fromUri = runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")
        if (fromUri.isNotBlank()) return fromUri
        return SIMPLE_HTTP_HOST_REGEX.find(url)?.groupValues?.getOrNull(1)
            ?.substringAfterLast('@')
            ?.substringBefore(':')
            ?.lowercase()
            .orEmpty()
    }

    /**
     * Strict allowlist check used for automatic background capture so cookies,
     * webhooks, VIP links, or unrelated personal URLs are never uploaded.
     */
    fun isLikelyKeySystemUrl(rawText: String): Boolean {
        val urls = extractAllHttpUrls(rawText)
        val url = urls.firstOrNull() ?: return false
        val host = extractHostLower(url)
        if (host.isBlank()) return false
        if (BLOCKED_HOST_HINTS.any { host == it || host.endsWith(".$it") || host.contains(it) }) {
            return false
        }
        return KEY_SYSTEM_HOST_HINTS.any { host.contains(it) }
    }

    /**
     * Grants background clipboard read permission strictly to our own app package via Root appops.
     * Allows best-effort auto-detection of Delta key-system links on ROMs that honor appops.
     */
    suspend fun grantBackgroundClipboardPermission(appPackageName: String): Boolean = withContext(Dispatchers.IO) {
        if (!isValidPackageName(appPackageName)) return@withContext false
        val qPkg = shQuote(appPackageName)
        val cmd = "appops set $qPkg READ_CLIPBOARD_IN_BACKGROUND allow 2>/dev/null; appops set $qPkg android:read_clipboard allow 2>/dev/null"
        RootHelper.runSuCommand(cmd, timeoutSec = 5L).exitCode == 0
    }

    /**
     * Scans recent logcat entries (main + system buffers, last ~1500 lines) via Root for a Delta
     * key-system URL fired by an ACTION_VIEW / browser launch intent. Returns the most recent allowlisted URL.
     */
    suspend fun sniffRecentKeyLinkFromLogcat(): String? = withContext(Dispatchers.IO) {
        val cmd = "logcat -d -b main,system -t 1500 2>/dev/null | grep -iE 'action\\.VIEW|dat=https?://|platoboost|platorelay|lootlabs|loot-link|lootlink|lootdest|linkvertise|work\\.ink|deltaexploits|delta-executor|keyrblx|pandadevelopment|luarmor' | tail -n 60"
        val res = RootHelper.runSuCommand(cmd, timeoutSec = 6L)
        if (res.exitCode != 0 || res.output.isBlank()) return@withContext null

        val lines = res.output.lineSequence().toList().asReversed()
        for (line in lines) {
            val candidates = extractAllHttpUrls(line)
            for (candidate in candidates) {
                if (isLikelyKeySystemUrl(candidate)) {
                    return@withContext candidate.take(1024)
                }
            }
        }
        null
    }

    /**
     * Dynamically locates the Delta key file (`Cache/license` or `Settings/delta_key`)
     * for the given clone package. Handles renamed/custom executor folders via bounded Root `find`.
     */
    suspend fun findKeyFilePath(packageName: String): String? = withContext(Dispatchers.IO) {
        if (!isValidPackageName(packageName)) return@withContext null

        val now = System.currentTimeMillis()
        pathCache[packageName]?.let { cached ->
            if ((now - cached.resolvedAtMs) < CACHE_TTL_MS && isAllowedTargetPath(cached.path, packageName)) {
                return@withContext cached.path
            }
        }

        // 1. Try known per-clone layouts directly via File or Root
        val candidates = candidatePathsForPackage(packageName)
        for (path in candidates) {
            if (runCatching { File(path).isFile }.getOrDefault(false)) {
                pathCache[packageName] = CachedPath(path, now)
                return@withContext path
            }
        }

        val existsScript = candidates.joinToString(" || ") { p ->
            "[ -f ${shQuote(p)} ] && printf '%s' ${shQuote(p)}"
        }
        val directRootRes = RootHelper.runSuCommand(existsScript, timeoutSec = 5L)
        if (directRootRes.exitCode == 0 && directRootRes.output.isNotBlank()) {
            val found = directRootRes.output.lineSequence().first().trim()
            if (isAllowedTargetPath(found, packageName)) {
                pathCache[packageName] = CachedPath(found, now)
                return@withContext found
            }
        }

        // 2. Dynamic Root scan for renamed/custom Delta folders inside this clone's files/
        val filesRoot = "$ANDROID_DATA_ROOT/$packageName/files"
        val findCmd = "if [ -d ${shQuote(filesRoot)} ]; then find ${shQuote(filesRoot)} -maxdepth 6 -type f \\( -name 'license' -o -name 'delta_key' \\) 2>/dev/null | head -n 1; fi"
        val findRes = RootHelper.runSuCommand(findCmd, timeoutSec = 8L)
        if (findRes.exitCode == 0 && findRes.output.isNotBlank()) {
            val found = findRes.output.lineSequence().first().trim()
            if (isAllowedTargetPath(found, packageName)) {
                pathCache[packageName] = CachedPath(found, now)
                return@withContext found
            }
        }

        // 3. Fallback to global shared Delta paths
        val globals = listOf(GLOBAL_DELTA_LICENSE_PATH, GLOBAL_DELTA_KEY_PATH)
        for (gPath in globals) {
            if (runCatching { File(gPath).isFile }.getOrDefault(false)) {
                pathCache[packageName] = CachedPath(gPath, now)
                return@withContext gPath
            }
        }
        val globalScript = globals.joinToString(" || ") { p ->
            "[ -f ${shQuote(p)} ] && printf '%s' ${shQuote(p)}"
        }
        val globalRootRes = RootHelper.runSuCommand(globalScript, timeoutSec = 4L)
        if (globalRootRes.exitCode == 0 && globalRootRes.output.isNotBlank()) {
            val found = globalRootRes.output.lineSequence().first().trim()
            if (isAllowedTargetPath(found, packageName)) {
                pathCache[packageName] = CachedPath(found, now)
                return@withContext found
            }
        }

        null
    }

    /**
     * Inspects existence, byte size, last modified timestamp, and plain ASCII text of the key file.
     */
    suspend fun inspectDeltaKey(packageName: String): DeltaKeyInfo? = withContext(Dispatchers.IO) {
        if (!isValidPackageName(packageName)) return@withContext null
        val path = findKeyFilePath(packageName) ?: return@withContext null

        // Fast path if directly readable without su
        val direct = runCatching {
            val f = File(path)
            if (f.isFile && f.canRead()) {
                val raw = f.readText(Charsets.US_ASCII).trim().take(256)
                DeltaKeyInfo(
                    path = path,
                    exists = true,
                    sizeBytes = f.length(),
                    lastModifiedMs = f.lastModified(),
                    currentKey = raw
                )
            } else null
        }.getOrNull()
        if (direct != null) return@withContext direct

        // Root inspection
        val qPath = shQuote(path)
        val cmd = "if [ -f $qPath ]; then stat -c '%s|%Y' $qPath 2>/dev/null; echo '---KEY---'; head -c 256 $qPath 2>/dev/null; fi"
        val res = RootHelper.runSuCommand(cmd, timeoutSec = 6L)
        if (res.exitCode != 0 || res.output.isBlank()) {
            return@withContext DeltaKeyInfo(path = path, exists = false, sizeBytes = 0L, lastModifiedMs = 0L, currentKey = "")
        }

        val marker = "---KEY---"
        val splitIdx = res.output.indexOf(marker)
        val metaLine = if (splitIdx >= 0) res.output.substring(0, splitIdx).trim() else ""
        val keyText = if (splitIdx >= 0) res.output.substring(splitIdx + marker.length).trim().take(256) else ""
        val parts = metaLine.split('|')
        val sizeBytes = parts.getOrNull(0)?.toLongOrNull() ?: keyText.toByteArray(Charsets.US_ASCII).size.toLong()
        val mtimeSec = parts.getOrNull(1)?.toLongOrNull() ?: 0L

        DeltaKeyInfo(
            path = path,
            exists = true,
            sizeBytes = sizeBytes,
            lastModifiedMs = mtimeSec * 1000L,
            currentKey = keyText
        )
    }

    private suspend fun findFallbackTargetForPackage(packageName: String): String = withContext(Dispatchers.IO) {
        val filesRoot = "$ANDROID_DATA_ROOT/$packageName/files"
        val defaultPath = "$filesRoot/gloop/external/Internals/Cache/license"
        if (!isValidPackageName(packageName)) return@withContext defaultPath

        // 1. Prefer existing Internals/Cache directory (matches `free.hotdogdot*` layout)
        val cacheDirs = listOf(
            "$filesRoot/gloop/external/Internals/Cache",
            "$filesRoot/Delta/Internals/Cache",
            "$filesRoot/delta/Internals/Cache"
        )
        val cacheCheck = cacheDirs.joinToString(" || ") { d ->
            "[ -d ${shQuote(d)} ] && printf '%s' ${shQuote(d)}"
        }
        val cacheRes = RootHelper.runSuCommand(cacheCheck, timeoutSec = 5L)
        if (cacheRes.exitCode == 0 && cacheRes.output.isNotBlank()) {
            val found = cacheRes.output.lineSequence().first().trim()
            if (found.startsWith("$filesRoot/")) return@withContext "$found/license"
        }

        // 2. Otherwise locate renamed Internals/ folder via .deltaconfig.json sibling
        val findCfgCmd = "if [ -d ${shQuote(filesRoot)} ]; then find ${shQuote(filesRoot)} -maxdepth 6 -type f -name '.deltaconfig.json' 2>/dev/null | head -n 1; fi"
        val cfgRes = RootHelper.runSuCommand(findCfgCmd, timeoutSec = 8L)
        if (cfgRes.exitCode == 0 && cfgRes.output.isNotBlank()) {
            val cfgPath = cfgRes.output.lineSequence().first().trim()
            val settingsDir = cfgPath.substringBeforeLast('/')
            if (settingsDir.startsWith("$filesRoot/")) {
                val internalsDir = settingsDir.substringBeforeLast('/')
                return@withContext "$internalsDir/Cache/license"
            }
        }

        defaultPath
    }

    /**
     * Writes the validated key into the clone's key file (`Cache/license` or `Settings/delta_key`)
     * via Root, preserving owner/perms/SELinux.
     */
    suspend fun writeDeltaKey(
        packageName: String,
        keyValue: String,
        preferredPath: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!isValidPackageName(packageName)) {
            return@withContext Result.failure(IllegalArgumentException("ชื่อแพ็กเกจไม่ถูกต้อง"))
        }
        val cleanKey = sanitizeKeyValue(keyValue)
            ?: return@withContext Result.failure(IllegalArgumentException("รูปแบบคีย์ไม่ถูกต้อง (ต้องเป็นตัวอักษร ASCII บรรทัดเดียว 4-256 ตัว)"))

        val targetPath = when {
            preferredPath.isNotBlank() && isAllowedTargetPath(preferredPath, packageName) -> preferredPath.trim()
            else -> findKeyFilePath(packageName) ?: findFallbackTargetForPackage(packageName)
        }

        val parentDir = targetPath.substringBeforeLast('/')
        val cfgSibling = "$parentDir/.deltaconfig.json"
        val dataSibling = "$parentDir/data"
        val qPath = shQuote(targetPath)
        val qParent = shQuote(parentDir)
        val qCfg = shQuote(cfgSibling)
        val qData = shQuote(dataSibling)
        val qPkgDir = shQuote("$ANDROID_DATA_ROOT/$packageName")
        val qKey = shQuote(cleanKey)

        val script = buildString {
            append("OWNER=''; ")
            append("if [ -f ").append(qPath).append(" ]; then OWNER=$(stat -c '%u:%g' ").append(qPath).append(" 2>/dev/null); fi; ")
            append("mkdir -p ").append(qParent).append(" && ")
            append("if [ -z \"${'$'}OWNER\" ] && [ -f ").append(qData).append(" ]; then OWNER=$(stat -c '%u:%g' ").append(qData).append(" 2>/dev/null); fi; ")
            append("if [ -z \"${'$'}OWNER\" ] && [ -f ").append(qCfg).append(" ]; then OWNER=$(stat -c '%u:%g' ").append(qCfg).append(" 2>/dev/null); fi; ")
            append("if [ -z \"${'$'}OWNER\" ] && [ -d ").append(qPkgDir).append(" ]; then OWNER=$(stat -c '%u:%g' ").append(qPkgDir).append(" 2>/dev/null); fi; ")
            append("printf '%s' ").append(qKey).append(" > ").append(qPath).append(" && ")
            append("if [ -n \"${'$'}OWNER\" ]; then chown \"${'$'}OWNER\" ").append(qPath).append(" 2>/dev/null || true; fi && ")
            append("chmod 660 ").append(qPath).append(" 2>/dev/null || true; ")
            append("restorecon ").append(qPath).append(" 2>/dev/null || true; ")
            append("cat ").append(qPath).append(" >/dev/null")
        }

        val res = RootHelper.runSuCommand(script, timeoutSec = 8L)
        if (res.exitCode == 0) {
            pathCache[packageName] = CachedPath(targetPath, System.currentTimeMillis())
            Result.success(targetPath)
        } else {
            Result.failure(IllegalStateException("เขียนไฟล์คีย์ไม่สำเร็จ: ${res.output.ifBlank { "exit ${res.exitCode}" }}"))
        }
    }
}
