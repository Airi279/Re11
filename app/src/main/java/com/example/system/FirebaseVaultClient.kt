package com.example.system

import com.example.data.KeyReply
import com.example.data.KeyRequest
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
    private val PASSCODE_SAFE_REGEX = Regex("""[^A-Za-z0-9_-]""")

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

    private fun buildEndpoint(baseUrl: String, passcode: String, subPath: String): String? {
        val validBase = normalizeAndValidateBaseUrl(baseUrl) ?: return null
        val safeCode = sanitizeKey(passcode)
        if (safeCode.length < 3) return null
        val encodedCode = URLEncoder.encode(safeCode, "UTF-8")
        val normalizedSub = subPath.trimStart('/')
        return "$validBase/vault/$encodedCode/$normalizedSub.json"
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
            request("PUT", url, encodeVaultEntry(entry).toString())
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
                patchObj.put(sanitizeKey(entry.id), encodeVaultEntry(entry))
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
                val cookie = obj.optString("cookie").trim()
                if (cookie.isEmpty()) continue
                result.add(
                    VaultAccountEntry(
                        id = obj.optString("id", key).ifBlank { key },
                        username = obj.optString("username", ""),
                        password = obj.optString("password", ""),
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
            RemoteCloudConfig(
                checkIntervalSec = obj.optInt("checkIntervalSec", 10).coerceIn(3, 120),
                disconnectTimeoutSec = obj.optInt("disconnectTimeoutSec", 90).coerceIn(10, 300),
                launchDelaySec = obj.optInt("launchDelaySec", 5).coerceIn(1, 60),
                autoTileWindows = obj.optBoolean("autoTileWindows", true),
                autoLowGraphics = obj.optBoolean("autoLowGraphics", true),
                autoMuteAudio = obj.optBoolean("autoMuteAudio", true),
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
            request("PUT", url, encodeVaultEntry(entry).toString())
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
                val cookie = obj.optString("cookie", "")
                if (cookie.length < 15) continue
                result.add(
                    VaultAccountEntry(
                        id = obj.optString("id", key),
                        username = obj.optString("username", ""),
                        password = obj.optString("password", ""),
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
     * Delta Key Relay:
     * - Worker pushes KeyRequest under /vault/{passcode}/keyRequests/{requestId}.json
     * - Master replies with transient KeyReply under /vault/{passcode}/keyReplies/{safeDev}/{safePkg}.json
     * - Worker writes delta_key via Root and deletes both transient nodes immediately.
     */
    fun buildKeyRequestId(deviceId: String, packageName: String): String {
        val safeDev = sanitizeKey(deviceId).take(28)
        val safePkg = sanitizeKey(packageName).take(35)
        return "${safeDev}_${safePkg}"
    }

    suspend fun pushKeyRequest(
        baseUrl: String,
        passcode: String,
        keyRequest: KeyRequest
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val reqId = sanitizeKey(keyRequest.id.ifBlank { buildKeyRequestId(keyRequest.deviceId, keyRequest.packageName) })
        val url = buildEndpoint(baseUrl, passcode, "keyRequests/$reqId")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            val payload = JSONObject()
                .put("id", reqId)
                .put("deviceId", keyRequest.deviceId)
                .put("deviceName", keyRequest.deviceName)
                .put("packageName", keyRequest.packageName)
                .put("displayLabel", keyRequest.displayLabel)
                .put("keyLink", keyRequest.keyLink.trim().take(1024))
                .put("keyFilePath", keyRequest.keyFilePath.trim().take(512))
                .put("keyStatus", keyRequest.keyStatus)
                .put("updatedAtMs", keyRequest.updatedAtMs)
            request("PUT", url, payload.toString())
            Unit
        }
    }

    suspend fun fetchKeyRequests(
        baseUrl: String,
        passcode: String
    ): Result<List<KeyRequest>> = withContext(Dispatchers.IO) {
        val url = buildEndpoint(baseUrl, passcode, "keyRequests")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            val body = request("GET", url, null)
            if (body.isBlank() || body == "null") return@runCatching emptyList()
            val root = JSONObject(body)
            val result = mutableListOf<KeyRequest>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val pkg = obj.optString("packageName", "").trim()
                if (pkg.isEmpty()) continue
                result.add(
                    KeyRequest(
                        id = obj.optString("id", key).ifBlank { key },
                        deviceId = obj.optString("deviceId", ""),
                        deviceName = obj.optString("deviceName", ""),
                        packageName = pkg,
                        displayLabel = obj.optString("displayLabel", pkg),
                        keyLink = obj.optString("keyLink", ""),
                        keyFilePath = obj.optString("keyFilePath", ""),
                        keyStatus = obj.optString("keyStatus", KeyRequest.STATUS_NEED_KEY),
                        updatedAtMs = obj.optLong("updatedAtMs", 0L)
                    )
                )
            }
            result.sortedByDescending { it.updatedAtMs }
        }
    }

    suspend fun deleteKeyRequest(
        baseUrl: String,
        passcode: String,
        requestId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeReqId = sanitizeKey(requestId)
        val url = buildEndpoint(baseUrl, passcode, "keyRequests/$safeReqId")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            request("DELETE", url, null)
            Unit
        }
    }

    suspend fun pushKeyReply(
        baseUrl: String,
        passcode: String,
        reply: KeyReply
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeDev = sanitizeKey(reply.deviceId)
        val safePkg = sanitizeKey(reply.packageName)
        val url = buildEndpoint(baseUrl, passcode, "keyReplies/$safeDev/$safePkg")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            val payload = JSONObject()
                .put("deviceId", reply.deviceId)
                .put("packageName", reply.packageName)
                .put("keyValue", reply.keyValue)
                .put("targetPath", reply.targetPath)
                .put("createdAtMs", reply.createdAtMs)
            request("PUT", url, payload.toString())
            Unit
        }
    }

    suspend fun fetchKeyRepliesForDevice(
        baseUrl: String,
        passcode: String,
        deviceId: String
    ): Result<List<KeyReply>> = withContext(Dispatchers.IO) {
        val safeDev = sanitizeKey(deviceId)
        val url = buildEndpoint(baseUrl, passcode, "keyReplies/$safeDev")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            val body = request("GET", url, null)
            if (body.isBlank() || body == "null") return@runCatching emptyList()
            val root = JSONObject(body)
            val result = mutableListOf<KeyReply>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val pkg = obj.optString("packageName", "").trim()
                val keyVal = obj.optString("keyValue", "").trim()
                if (pkg.isEmpty() || keyVal.isEmpty()) continue
                result.add(
                    KeyReply(
                        deviceId = obj.optString("deviceId", deviceId),
                        packageName = pkg,
                        keyValue = keyVal,
                        targetPath = obj.optString("targetPath", ""),
                        createdAtMs = obj.optLong("createdAtMs", 0L)
                    )
                )
            }
            result.sortedBy { it.createdAtMs }
        }
    }

    suspend fun deleteKeyReply(
        baseUrl: String,
        passcode: String,
        deviceId: String,
        packageName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeDev = sanitizeKey(deviceId)
        val safePkg = sanitizeKey(packageName)
        val url = buildEndpoint(baseUrl, passcode, "keyReplies/$safeDev/$safePkg")
            ?: return@withContext Result.failure(IllegalArgumentException("ยังไม่ได้ตั้งค่าการซิงก์ Firebase"))
        runCatching {
            request("DELETE", url, null)
            Unit
        }
    }

    private fun encodeVaultEntry(entry: VaultAccountEntry): JSONObject =
        JSONObject()
            .put("id", entry.id)
            .put("username", entry.username)
            .put("password", entry.password)
            .put("cookie", entry.cookie)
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
