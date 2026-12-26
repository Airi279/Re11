package com.example.system

import com.example.data.RemoteCloudConfig
import com.example.data.RemoteCommand
import com.example.data.VaultAccountEntry
import com.example.data.VaultCategory
import com.example.data.WorkerSlotState
import com.example.data.WorkerStatusSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Lightweight Firebase Realtime Database REST client synced strictly under:
 *   {firebaseUrl}/vault/{sanitizedPasscode}/...
 *
 * Security safeguards:
 * - Requires HTTPS and restricts host strictly to Firebase RTDB domains (*.firebaseio.com, *.firebasedatabase.app)
 * - Sanitizes passcode & keys to prevent path traversal or invalid Firebase key characters
 * - Never logs passwords, cookies, or passcodes
 */
object FirebaseVaultClient {

    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 10_000
    const val DEFAULT_STALE_NODE_TTL_MS = 24 * 60 * 60 * 1000L
    private val PASSCODE_SAFE_REGEX = Regex("""[^A-Za-z0-9_-]""")

    /**
     * Optional Firebase Auth ID-token supplier for deployments enforcing Firebase Auth Rules.
     * When null/blank, REST requests continue using the room-scoped path directly.
     */
    @Volatile
    var authTokenProvider: (() -> String?)? = null

    fun normalizeAndValidateBaseUrl(rawUrl: String): String? {
        val cleaned = rawUrl.trim().trimEnd('/')
        if (cleaned.isEmpty()) return null
        return runCatching {
            val uri = URI(cleaned)
            if (!uri.scheme.equals("https", ignoreCase = true)) return null
            val host = uri.host?.lowercase() ?: return null
            val isAllowedFirebaseHost = host.endsWith(".firebaseio.com") ||
                host.endsWith(".firebasedatabase.app")
            if (!isAllowedFirebaseHost) return null
            "https://$host"
        }.getOrNull()
    }

    fun sanitizeKey(raw: String): String {
        val cleaned = raw.trim().replace(PASSCODE_SAFE_REGEX, "_")
        return cleaned.take(64)
    }

    fun isStrongPasscode(raw: String): Boolean = sanitizeKey(raw).length >= 12

    private fun buildEndpoint(baseUrl: String, passcode: String, subPath: String): String? {
        val validBase = normalizeAndValidateBaseUrl(baseUrl) ?: return null
        val safeCode = sanitizeKey(passcode)
        if (safeCode.length < 3) return null
        val encodedCode = URLEncoder.encode(safeCode, "UTF-8")
        val normalizedSub = subPath.trimStart('/')
        val token = authTokenProvider?.invoke()?.trim().orEmpty()
        val authQuery = if (token.isNotEmpty()) "?auth=${URLEncoder.encode(token, "UTF-8")}" else ""
        return "$validBase/vault/$encodedCode/$normalizedSub.json$authQuery"
    }

    suspend fun testConnection(baseUrl: String, passcode: String): Result<String> = withContext(Dispatchers.IO) {
        val url = buildEndpoint(baseUrl, passcode, "ping")
            ?: return@withContext Result.failure(
                IllegalArgumentException("กรุณาใส่ Firebase Realtime DB URL (https://...firebaseio.com หรือ .firebasedatabase.app) และรหัสห้องอย่างน้อย 3 ตัว")
            )
        runCatching {
            val payload = JSONObject().put("ok", true).put("ts", System.currentTimeMillis()).toString()
            request("PUT", url, payload)
            "เชื่อมต่อห้องซิงก์ Firebase สำเร็จ!"
        }
    }

    suspend fun upsertAccount(
        baseUrl: String,
        passcode: String,
        entry: VaultAccountEntry
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeId = sanitizeKey(entry.id)
        val url = buildEndpoint(baseUrl, passcode, "accounts/$safeId")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            request("PUT", url, encodeVaultEntry(entry, passcode).toString())
            Unit
        }
    }

    suspend fun upsertAccountsBatch(
        baseUrl: String,
        passcode: String,
        entries: List<VaultAccountEntry>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (entries.isEmpty()) return@withContext Result.success(Unit)
        val url = buildEndpoint(baseUrl, passcode, "accounts")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            val patchObj = JSONObject()
            entries.forEach { entry ->
                patchObj.put(sanitizeKey(entry.id), encodeVaultEntry(entry, passcode))
            }
            request("PATCH", url, patchObj.toString())
            Unit
        }
    }

    suspend fun deleteAccount(
        baseUrl: String,
        passcode: String,
        entryId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeId = sanitizeKey(entryId)
        val url = buildEndpoint(baseUrl, passcode, "accounts/$safeId")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            request("DELETE", url, null)
            Unit
        }
    }

    suspend fun fetchAllAccounts(
        baseUrl: String,
        passcode: String
    ): Result<List<VaultAccountEntry>> = withContext(Dispatchers.IO) {
        val url = buildEndpoint(baseUrl, passcode, "accounts")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            val body = request("GET", url, null)
            if (body.isBlank() || body == "null") return@runCatching emptyList()
            val root = JSONObject(body)
            val result = mutableListOf<VaultAccountEntry>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val rawCookie = obj.optString("cookie").trim()
                if (rawCookie.isEmpty()) continue
                val cookie = CryptoVault.decryptForRoom(rawCookie, passcode).trim()
                if (cookie.isEmpty()) continue
                val rawPwd = obj.optString("password", "")
                val password = if (rawPwd.isEmpty()) "" else CryptoVault.decryptForRoom(rawPwd, passcode)
                result.add(
                    VaultAccountEntry(
                        id = obj.optString("id", key).ifBlank { key },
                        username = obj.optString("username", ""),
                        password = password,
                        cookie = cookie,
                        category = VaultCategory.fromKey(obj.optString("category")),
                        assignedDevice = obj.optString("assignedDevice", ""),
                        assignedPackage = obj.optString("assignedPackage", ""),
                        placeId = obj.optString("placeId", ""),
                        updatedAtMs = obj.optLong("updatedAtMs", 0L)
                    )
                )
            }
            result.sortedByDescending { it.updatedAtMs }
        }
    }

    suspend fun pushWorkerStatus(
        baseUrl: String,
        passcode: String,
        snapshot: WorkerStatusSnapshot
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeDevId = sanitizeKey(snapshot.deviceId)
        val url = buildEndpoint(baseUrl, passcode, "workers/$safeDevId")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            val slotsArr = JSONArray()
            snapshot.slotStatuses.forEach { slot ->
                slotsArr.put(
                    JSONObject()
                        .put("packageName", slot.packageName)
                        .put("status", slot.status)
                        .put("username", slot.username)
                        .put("entryId", slot.entryId)
                        .put("placeId", slot.placeId)
                        .put("lastSeenMs", slot.lastSeenMs)
                )
            }
            val payload = JSONObject()
                .put("deviceId", snapshot.deviceId)
                .put("deviceName", snapshot.deviceName)
                .put("totalSlots", snapshot.totalSlots)
                .put("activeSlots", snapshot.activeSlots)
                .put("freeSlots", snapshot.freeSlots)
                .put("requestedSlots", snapshot.requestedSlots)
                .put("updatedAtMs", snapshot.updatedAtMs)
                .put("slotStatuses", slotsArr)
            request("PUT", url, payload.toString())
            Unit
        }
    }

    suspend fun fetchWorkers(
        baseUrl: String,
        passcode: String
    ): Result<List<WorkerStatusSnapshot>> = withContext(Dispatchers.IO) {
        val url = buildEndpoint(baseUrl, passcode, "workers")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            val body = request("GET", url, null)
            if (body.isBlank() || body == "null") return@runCatching emptyList()
            val root = JSONObject(body)
            val result = mutableListOf<WorkerStatusSnapshot>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val slotsArr = obj.optJSONArray("slotStatuses")
                val slots = buildList {
                    if (slotsArr != null) {
                        for (i in 0 until slotsArr.length()) {
                            val s = slotsArr.optJSONObject(i) ?: continue
                            add(
                                WorkerSlotState(
                                    packageName = s.optString("packageName", ""),
                                    status = s.optString("status", "DISCONNECTED"),
                                    username = s.optString("username", ""),
                                    entryId = s.optString("entryId", ""),
                                    placeId = s.optString("placeId", ""),
                                    lastSeenMs = s.optLong("lastSeenMs", 0L)
                                )
                            )
                        }
                    }
                }
                result.add(
                    WorkerStatusSnapshot(
                        deviceId = obj.optString("deviceId", key),
                        deviceName = obj.optString("deviceName", key),
                        totalSlots = obj.optInt("totalSlots", 0),
                        activeSlots = obj.optInt("activeSlots", 0),
                        freeSlots = obj.optInt("freeSlots", 0),
                        requestedSlots = obj.optInt("requestedSlots", 0),
                        updatedAtMs = obj.optLong("updatedAtMs", 0L),
                        slotStatuses = slots
                    )
                )
            }
            result.sortedBy { it.deviceName.lowercase() }
        }
    }

    suspend fun deleteWorkerSnapshot(
        baseUrl: String,
        passcode: String,
        deviceId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeDevId = sanitizeKey(deviceId)
        val url = buildEndpoint(baseUrl, passcode, "workers/$safeDevId")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            request("DELETE", url, null)
            Unit
        }
    }

    suspend fun enqueueCommand(
        baseUrl: String,
        passcode: String,
        command: RemoteCommand
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeCmdId = sanitizeKey(command.id)
        val url = buildEndpoint(baseUrl, passcode, "commands/$safeCmdId")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            val payload = JSONObject()
                .put("id", command.id)
                .put("action", command.action)
                .put("targetDeviceId", command.targetDeviceId)
                .put("targetPackage", command.targetPackage)
                .put("entryId", command.entryId)
                .put("placeId", command.placeId)
                .put("vipLink", command.vipLink)
                .put("createdAtMs", command.createdAtMs)
            request("PUT", url, payload.toString())
            Unit
        }
    }

    suspend fun fetchCommandsForDevice(
        baseUrl: String,
        passcode: String,
        deviceId: String,
        deviceName: String
    ): Result<List<RemoteCommand>> = withContext(Dispatchers.IO) {
        val url = buildEndpoint(baseUrl, passcode, "commands")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            val body = request("GET", url, null)
            if (body.isBlank() || body == "null") return@runCatching emptyList()
            val root = JSONObject(body)
            val result = mutableListOf<RemoteCommand>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val target = obj.optString("targetDeviceId", "")
                if (target.isBlank() || target == deviceId || target.equals(deviceName, ignoreCase = true) || target == "ANY") {
                    result.add(
                        RemoteCommand(
                            id = obj.optString("id", key),
                            action = obj.optString("action", ""),
                            targetDeviceId = target,
                            targetPackage = obj.optString("targetPackage", ""),
                            entryId = obj.optString("entryId", ""),
                            placeId = obj.optString("placeId", ""),
                            vipLink = obj.optString("vipLink", ""),
                            createdAtMs = obj.optLong("createdAtMs", 0L)
                        )
                    )
                }
            }
            result.sortedBy { it.createdAtMs }
        }
    }

    suspend fun deleteCommand(
        baseUrl: String,
        passcode: String,
        commandId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeCmdId = sanitizeKey(commandId)
        val url = buildEndpoint(baseUrl, passcode, "commands/$safeCmdId")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            request("DELETE", url, null)
            Unit
        }
    }

    suspend fun pushRemoteConfig(
        baseUrl: String,
        passcode: String,
        config: RemoteCloudConfig
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val url = buildEndpoint(baseUrl, passcode, "config")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            val payload = JSONObject()
                .put("checkIntervalSec", config.checkIntervalSec.coerceIn(3, 120))
                .put("disconnectTimeoutSec", config.disconnectTimeoutSec.coerceIn(10, 300))
                .put("launchDelaySec", config.launchDelaySec.coerceIn(1, 60))
                .put("autoTileWindows", config.autoTileWindows)
                .put("autoLowGraphics", config.autoLowGraphics)
                .put("autoMuteAudio", config.autoMuteAudio)
                .put("ultraLowMode", config.ultraLowMode)
                .put("optDisable3dRender", config.optDisable3dRender)
                .put("optFpsCapEnabled", config.optFpsCapEnabled)
                .put("optFpsCapValue", config.optFpsCapValue.coerceIn(1, 240))
                .put("optPotatoMode", config.optPotatoMode)
                .put("optPeriodicGc", config.optPeriodicGc)
                .put("optClearCache", config.optClearCache)
                .put("optDisableAnimations", config.optDisableAnimations)
                .put("optScaleDisplay", config.optScaleDisplay)
                .put("optDisplayDpi", config.optDisplayDpi.coerceIn(240, 1000))
                .put("optLightWatchdog", config.optLightWatchdog)
                .put("optStripTexturesAndClothing", config.optStripTexturesAndClothing)
                .put("optStripWorldLighting", config.optStripWorldLighting)
                .put("optDisableOverlayPulse", config.optDisableOverlayPulse)
                .put("optSlowOverlayStats", config.optSlowOverlayStats)
                .put("optSlowHeartbeat", config.optSlowHeartbeat)
                .put("optLockRefreshRate", config.optLockRefreshRate)
                .put("optHideCoreGuiAndReassert3d", config.optHideCoreGuiAndReassert3d)
                .put("customUserScript", config.customUserScript)
                .put("defaultPlaceId", config.defaultPlaceId.filter { it.isDigit() }.take(32))
                .put("defaultVipLink", config.defaultVipLink.trim().take(512))
                .put("updatedAtMs", config.updatedAtMs)
            request("PUT", url, payload.toString())
            Unit
        }
    }

    suspend fun fetchRemoteConfig(
        baseUrl: String,
        passcode: String
    ): Result<RemoteCloudConfig?> = withContext(Dispatchers.IO) {
        val url = buildEndpoint(baseUrl, passcode, "config")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            val body = request("GET", url, null)
            if (body.isBlank() || body == "null") return@runCatching null
            val obj = JSONObject(body)
            val legacyUltra = obj.optBoolean("ultraLowMode", true)
            val hasExplicitUltra = obj.has("ultraLowMode")
            val optDefault = if (hasExplicitUltra) legacyUltra else true
            RemoteCloudConfig(
                checkIntervalSec = obj.optInt("checkIntervalSec", 10).coerceIn(3, 120),
                disconnectTimeoutSec = obj.optInt("disconnectTimeoutSec", 90).coerceIn(10, 300),
                launchDelaySec = obj.optInt("launchDelaySec", 5).coerceIn(1, 60),
                autoTileWindows = obj.optBoolean("autoTileWindows", true),
                autoLowGraphics = obj.optBoolean("autoLowGraphics", true),
                autoMuteAudio = obj.optBoolean("autoMuteAudio", true),
                ultraLowMode = legacyUltra,
                optDisable3dRender = obj.optBoolean("optDisable3dRender", optDefault),
                optFpsCapEnabled = obj.optBoolean("optFpsCapEnabled", optDefault),
                optFpsCapValue = obj.optInt("optFpsCapValue", 15).coerceIn(1, 240),
                optPotatoMode = obj.optBoolean("optPotatoMode", optDefault),
                optPeriodicGc = obj.optBoolean("optPeriodicGc", optDefault),
                optClearCache = obj.optBoolean("optClearCache", optDefault),
                optDisableAnimations = obj.optBoolean("optDisableAnimations", optDefault),
                optScaleDisplay = obj.optBoolean("optScaleDisplay", false),
                optDisplayDpi = obj.optInt("optDisplayDpi", 400).coerceIn(240, 1000),
                optLightWatchdog = obj.optBoolean("optLightWatchdog", optDefault),
                optStripTexturesAndClothing = obj.optBoolean("optStripTexturesAndClothing", optDefault),
                optStripWorldLighting = obj.optBoolean("optStripWorldLighting", optDefault),
                optDisableOverlayPulse = obj.optBoolean("optDisableOverlayPulse", optDefault),
                optSlowOverlayStats = obj.optBoolean("optSlowOverlayStats", optDefault),
                optSlowHeartbeat = obj.optBoolean("optSlowHeartbeat", optDefault),
                optLockRefreshRate = obj.optBoolean("optLockRefreshRate", optDefault),
                optHideCoreGuiAndReassert3d = obj.optBoolean("optHideCoreGuiAndReassert3d", optDefault),
                customUserScript = obj.optString("customUserScript", ""),
                defaultPlaceId = obj.optString("defaultPlaceId", "").filter { it.isDigit() }.take(32),
                defaultVipLink = obj.optString("defaultVipLink", "").trim().take(512),
                updatedAtMs = obj.optLong("updatedAtMs", 0L)
            )
        }
    }

    /**
     * Transient event-driven delivery queue: Master pushes ONLY the requested N entries
     * into /vault/{passcode}/deliveries/{deviceId}/{entryId}.json, and Worker deletes each
     * item immediately after consuming it so Firebase storage and egress stay tiny.
     */
    suspend fun pushDeliveryEntry(
        baseUrl: String,
        passcode: String,
        deviceId: String,
        entry: VaultAccountEntry
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeDev = sanitizeKey(deviceId)
        val safeId = sanitizeKey(entry.id)
        val url = buildEndpoint(baseUrl, passcode, "deliveries/$safeDev/$safeId")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            request("PUT", url, encodeVaultEntry(entry, passcode).toString())
            Unit
        }
    }

    suspend fun fetchDeliveriesForDevice(
        baseUrl: String,
        passcode: String,
        deviceId: String
    ): Result<List<VaultAccountEntry>> = withContext(Dispatchers.IO) {
        val safeDev = sanitizeKey(deviceId)
        val url = buildEndpoint(baseUrl, passcode, "deliveries/$safeDev")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            val body = request("GET", url, null)
            if (body.isBlank() || body == "null") return@runCatching emptyList()
            val root = JSONObject(body)
            val result = mutableListOf<VaultAccountEntry>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val rawCookie = obj.optString("cookie", "").trim()
                if (rawCookie.isEmpty()) continue
                val cookie = CryptoVault.decryptForRoom(rawCookie, passcode).trim()
                if (cookie.length < 15) continue
                val rawPwd = obj.optString("password", "")
                val password = if (rawPwd.isEmpty()) "" else CryptoVault.decryptForRoom(rawPwd, passcode)
                result.add(
                    VaultAccountEntry(
                        id = obj.optString("id", key),
                        username = obj.optString("username", ""),
                        password = password,
                        cookie = cookie,
                        category = VaultCategory.fromKey(obj.optString("category")),
                        assignedDevice = obj.optString("assignedDevice", ""),
                        assignedPackage = obj.optString("assignedPackage", ""),
                        placeId = obj.optString("placeId", ""),
                        updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
                    )
                )
            }
            result.sortedBy { it.updatedAtMs }
        }
    }

    suspend fun deleteDelivery(
        baseUrl: String,
        passcode: String,
        deviceId: String,
        entryId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeDev = sanitizeKey(deviceId)
        val safeId = sanitizeKey(entryId)
        val url = buildEndpoint(baseUrl, passcode, "deliveries/$safeDev/$safeId")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            request("DELETE", url, null)
            Unit
        }
    }

    /**
     * Removes expired transient nodes (`deliveries`) older than
     * [maxAgeMs] so stale secrets never accumulate on Firebase if a device goes offline.
     */
    suspend fun cleanupStaleNodes(
        baseUrl: String,
        passcode: String,
        maxAgeMs: Long = DEFAULT_STALE_NODE_TTL_MS
    ): Result<Int> = withContext(Dispatchers.IO) {
        if (normalizeAndValidateBaseUrl(baseUrl) == null || sanitizeKey(passcode).length < 3) {
            return@withContext Result.success(0)
        }
        runCatching {
            val cutoff = System.currentTimeMillis() - maxAgeMs
            var deleted = 0

            // Stale deliveries/{devId}/{entryId}
            buildEndpoint(baseUrl, passcode, "deliveries")?.let { url ->
                val body = request("GET", url, null)
                if (body.isNotBlank() && body != "null") {
                    val root = JSONObject(body)
                    val devKeys = root.keys()
                    while (devKeys.hasNext()) {
                        val dev = devKeys.next()
                        val entryMap = root.optJSONObject(dev) ?: continue
                        val entryKeys = entryMap.keys()
                        while (entryKeys.hasNext()) {
                            val entryKey = entryKeys.next()
                            val ts = entryMap.optJSONObject(entryKey)?.optLong("updatedAtMs", 0L) ?: 0L
                            if (ts in 1 until cutoff) {
                                deleteDelivery(baseUrl, passcode, dev, entryKey)
                                deleted++
                            }
                        }
                    }
                }
            }

            deleted
        }
    }

    private fun encodeVaultEntry(entry: VaultAccountEntry, passcode: String): JSONObject =
        JSONObject()
            .put("id", entry.id)
            .put("username", entry.username)
            .put("password", if (entry.password.isEmpty()) "" else CryptoVault.encryptForRoom(entry.password, passcode))
            .put("cookie", if (entry.cookie.isEmpty()) "" else CryptoVault.encryptForRoom(entry.cookie, passcode))
            .put("category", entry.category.key)
            .put("assignedDevice", entry.assignedDevice)
            .put("assignedPackage", entry.assignedPackage)
            .put("placeId", entry.placeId)
            .put("updatedAtMs", entry.updatedAtMs)

    private fun request(method: String, urlStr: String, jsonBody: String?): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = if (method == "PATCH") "POST" else method
            if (method == "PATCH") {
                setRequestProperty("X-HTTP-Method-Override", "PATCH")
            }
            setRequestProperty("Accept", "application/json")
            if (jsonBody != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
        }
        try {
            if (jsonBody != null) {
                conn.outputStream.use { os ->
                    os.write(jsonBody.toByteArray(StandardCharsets.UTF_8))
                    os.flush()
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, StandardCharsets.UTF_8)).use { r -> r.readText() }
            }.orEmpty()
            if (code !in 200..299) {
                error("HTTP $code จาก Firebase Realtime DB")
            }
            return body
        } finally {
            conn.disconnect()
        }
    }
}
