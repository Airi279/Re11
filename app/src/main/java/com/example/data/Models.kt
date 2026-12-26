package com.example.data

enum class CheckMethod(val storageKey: String) {
    HEARTBEAT("heartbeat"),
    PROCESS("process"),
    HYBRID("hybrid");

    companion object {
        fun fromKey(key: String?): CheckMethod =
            entries.firstOrNull { it.storageKey == key } ?: HYBRID
    }
}

enum class DeviceMode(val storageKey: String, val displayLabel: String) {
    WORKER("worker", "เครื่องรอง/คลาวด์โฟน (Cloud Worker)"),
    MASTER("master", "เครื่องหลัก (Master Phone)");

    companion object {
        fun fromKey(key: String?): DeviceMode =
            entries.firstOrNull { it.storageKey == key } ?: WORKER
    }
}

enum class VaultCategory(val key: String, val label: String) {
    READY("ready", "พร้อมใช้งาน"),
    FARMING("farming", "กำลังฟาร์ม"),
    NEED_VERIFY("need_verify", "ติดยืนยันตัวตน"),
    INVALID("invalid", "ไอดีเสีย");

    companion object {
        fun fromKey(key: String?): VaultCategory =
            entries.firstOrNull { it.key == key } ?: READY
    }
}

enum class CloneStatus {
    IN_GAME,
    WAITING,
    NEED_VERIFY,
    DISCONNECTED
}

enum class VirtualDisplayResolution(
    val key: String,
    val width: Int,
    val height: Int,
    val dpi: Int,
    val label: String,
    val hint: String
) {
    MATCH_TILE("match_tile", 0, 0, 0, "เท่าเรียงจอ", "พอดีช่อง"),
    HD_640("640x360", 640, 360, 160, "640×360", "มาตรฐาน"),
    MD_480("480x270", 480, 270, 120, "480×270", "ประหยัด"),
    LD_320("320x180", 320, 180, 100, "320×180", "ต่ำสุด");

    companion object {
        fun fromKey(key: String?): VirtualDisplayResolution =
            entries.firstOrNull { it.key == key } ?: HD_640
    }
}

enum class CookieCopyFormat(val storageKey: String) {
    COOKIE_ONLY("cookie"),
    USER_AND_COOKIE("user_cookie");

    companion object {
        fun fromKey(key: String?): CookieCopyFormat =
            entries.firstOrNull { it.storageKey == key } ?: COOKIE_ONLY
    }
}

data class CloneAccount(
    val packageName: String,
    val displayLabel: String = packageName,
    val robloxUsername: String = "",
    val robloxUserId: String = "",
    val placeId: String = "",
    val vipLink: String = "",
    val savedCookie: String = "",
    val activeVaultEntryId: String = "",
    val enabled: Boolean = true,
    val selectedForBatch: Boolean = false
)

data class VaultAccountEntry(
    val id: String,
    val username: String = "",
    val password: String = "",
    val cookie: String,
    val category: VaultCategory = VaultCategory.READY,
    val assignedDevice: String = "",
    val assignedPackage: String = "",
    val placeId: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun displayName(): String = when {
        username.isNotBlank() -> username
        else -> "ID-${id.takeLast(6)}"
    }

    fun toRawLine(): String = when {
        username.isNotBlank() && password.isNotBlank() -> "$username:$password:$cookie"
        username.isNotBlank() -> "$username:$cookie"
        else -> cookie
    }

    fun toIdPassLine(): String = when {
        username.isNotBlank() && password.isNotBlank() -> "$username:$password"
        username.isNotBlank() -> username
        else -> id
    }
}

data class WorkerSlotState(
    val packageName: String,
    val status: String,
    val username: String = "",
    val entryId: String = "",
    val placeId: String = "",
    val lastSeenMs: Long = 0L
)

data class WorkerStatusSnapshot(
    val deviceId: String,
    val deviceName: String,
    val totalSlots: Int,
    val activeSlots: Int,
    val freeSlots: Int,
    val requestedSlots: Int = 0,
    val updatedAtMs: Long,
    val slotStatuses: List<WorkerSlotState> = emptyList()
)

data class RemoteCommand(
    val id: String,
    val action: String,
    val targetDeviceId: String,
    val targetPackage: String = "",
    val entryId: String = "",
    val placeId: String = "",
    val vipLink: String = "",
    val createdAtMs: Long = 0L
) {
    companion object {
        const val ACTION_DEPLOY_ENTRY = "DEPLOY_ENTRY"
        const val ACTION_REMOTE_LOGOUT = "REMOTE_LOGOUT"
        const val ACTION_REMOTE_LOGOUT_ALL = "REMOTE_LOGOUT_ALL"
        const val ACTION_START_ALL = "START_ALL"
        const val ACTION_STOP_ALL = "STOP_ALL"
    }
}

data class CloneRuntimeState(
    val packageName: String,
    val status: CloneStatus = CloneStatus.DISCONNECTED,
    val onlineUsername: String = "",
    val onlineUserId: String = "",
    val activePlaceId: String = "",
    val jobId: String = "",
    val lastHeartbeatMs: Long = 0L,
    val lastLaunchMs: Long = 0L,
    val processRunning: Boolean = false,
    val rejoinCount: Int = 0
)

data class SystemStatsSnapshot(
    val cpuPercent: Int? = null,
    val cpuCores: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
    val ramPercent: Int? = null,
    val ramFreeMb: Long? = null,
    val ramTotalMb: Long? = null,
    val tempCelsius: Float? = null,
    val updatedAtMs: Long = 0L
)

data class CloneResourceMetrics(
    val packageName: String,
    val pid: Int? = null,
    val cpuPercent: Float? = null,
    val ramMb: Int? = null,
    val updatedAtMs: Long = 0L
)

data class RemoteCloudConfig(
    val checkIntervalSec: Int = 10,
    val disconnectTimeoutSec: Int = 90,
    val launchDelaySec: Int = 5,
    val autoTileWindows: Boolean = true,
    val autoLowGraphics: Boolean = true,
    val autoMuteAudio: Boolean = true,
    val ultraLowMode: Boolean = true,
    val optDisable3dRender: Boolean = true,
    val optFpsCapEnabled: Boolean = true,
    val optFpsCapValue: Int = 15,
    val optPotatoMode: Boolean = true,
    val optPeriodicGc: Boolean = true,
    val optClearCache: Boolean = true,
    val optDisableAnimations: Boolean = true,
    val optScaleDisplay: Boolean = false,
    val optDisplayDpi: Int = 400,
    val optLightWatchdog: Boolean = true,
    val optStripTexturesAndClothing: Boolean = true,
    val optStripWorldLighting: Boolean = true,
    val optDisableOverlayPulse: Boolean = true,
    val optSlowOverlayStats: Boolean = true,
    val optSlowHeartbeat: Boolean = true,
    val optLockRefreshRate: Boolean = true,
    val optHideCoreGuiAndReassert3d: Boolean = true,
    val customUserScript: String = "",
    val defaultPlaceId: String = "",
    val defaultVipLink: String = "",
    val updatedAtMs: Long = 0L
)

data class WatchdogSettings(
    val checkIntervalSec: Int = 10,
    val disconnectTimeoutSec: Int = 90,
    val launchDelaySec: Int = 5,
    val checkMethod: CheckMethod = CheckMethod.HYBRID,
    val customAutoexecPaths: List<String> = emptyList(),
    val safTreeUris: List<String> = emptyList(),
    val copyFormat: CookieCopyFormat = CookieCopyFormat.COOKIE_ONLY,
    val enableOverlay: Boolean = false,
    val autoTileWindows: Boolean = true,
    val useVirtualDisplays: Boolean = true,
    val virtualDisplayResolution: VirtualDisplayResolution = VirtualDisplayResolution.HD_640,
    val autoLowGraphics: Boolean = true,
    val autoMuteAudio: Boolean = true,
    val ultraLowMode: Boolean = false,
    val optDisable3dRender: Boolean = false,
    val optFpsCapEnabled: Boolean = false,
    val optFpsCapValue: Int = 15,
    val optPotatoMode: Boolean = false,
    val optPeriodicGc: Boolean = false,
    val optClearCache: Boolean = false,
    val optDisableAnimations: Boolean = false,
    val optScaleDisplay: Boolean = false,
    val optDisplayDpi: Int = 400,
    val optLightWatchdog: Boolean = false,
    val optStripTexturesAndClothing: Boolean = false,
    val optStripWorldLighting: Boolean = false,
    val optDisableOverlayPulse: Boolean = false,
    val optSlowOverlayStats: Boolean = false,
    val optSlowHeartbeat: Boolean = false,
    val optLockRefreshRate: Boolean = false,
    val optHideCoreGuiAndReassert3d: Boolean = false,
    val customUserScript: String = "",
    val deviceMode: DeviceMode = DeviceMode.WORKER,
    val syncPasscode: String = "",
    val firebaseDbUrl: String = DEFAULT_FIREBASE_DB_URL,
    val deviceName: String = "Cloud-01",
    val deviceId: String = "",
    val defaultPlaceId: String = "",
    val defaultVipLink: String = "",
    val followMaster: Boolean = true,
    val autoSendOnRequest: Boolean = true,
    val lastAppliedRemoteConfigMs: Long = 0L
) {
    val isSyncConfigured: Boolean
        get() = syncPasscode.trim().length >= 3 && firebaseDbUrl.trim().startsWith("https://")

    companion object {
        const val DEFAULT_FIREBASE_DB_URL = "https://airi-47eca-default-rtdb.firebaseio.com"
    }
}

data class AutoexecFolderInfo(
    val executorName: String,
    val path: String,
    val exists: Boolean,
    val scriptInstalled: Boolean,
    val customScriptInstalled: Boolean = false,
    val isCustom: Boolean = false,
    val safUri: String? = null
)

data class HeartbeatPayload(
    val packageName: String,
    val username: String,
    val userId: String,
    val placeId: String,
    val jobId: String,
    val receivedAtMs: Long = System.currentTimeMillis()
)

data class RejoinEventLog(
    val id: Long,
    val timestampMs: Long,
    val packageName: String,
    val message: String,
    val isError: Boolean = false
)

data class CookieBatchResult(
    val extractedCount: Int,
    val failedPackages: List<String>,
    val clipboardText: String,
    val extractedByPackage: Map<String, String> = emptyMap()
)

data class CookieInjectResult(
    val success: Boolean,
    val message: String
)

data class AutoexecInstallResult(
    val successCount: Int,
    val failedTargets: List<String>,
    val updatedFolders: List<AutoexecFolderInfo>
)

data class WindowTileResult(
    val success: Boolean,
    val tiledCount: Int,
    val message: String
)
