package com.example.service

import android.graphics.Bitmap
import com.example.data.CloneAccount
import com.example.data.CloneResourceMetrics
import com.example.data.CloneRuntimeState
import com.example.data.CloneStatus
import com.example.data.HeartbeatPayload
import com.example.data.RejoinEventLog
import com.example.data.SystemStatsSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/**
 * In-memory reactive state hub shared between WatchdogForegroundService, FloatingStatusOverlay, and UI.
 */
object WatchdogRuntimeHub {

    private val logIdGen = AtomicLong(1L)

    private val _isWatchdogRunning = MutableStateFlow(false)
    val isWatchdogRunning: StateFlow<Boolean> = _isWatchdogRunning.asStateFlow()

    private val _isOpenOnlyRunning = MutableStateFlow(false)
    val isOpenOnlyRunning: StateFlow<Boolean> = _isOpenOnlyRunning.asStateFlow()

    private val _isServerRunning = MutableStateFlow(false)
    val isServerRunning: StateFlow<Boolean> = _isServerRunning.asStateFlow()

    private val _isRooted = MutableStateFlow<Boolean?>(null)
    val isRooted: StateFlow<Boolean?> = _isRooted.asStateFlow()

    private val _runtimeStates = MutableStateFlow<Map<String, CloneRuntimeState>>(emptyMap())
    val runtimeStates: StateFlow<Map<String, CloneRuntimeState>> = _runtimeStates.asStateFlow()

    private val _logs = MutableStateFlow<List<RejoinEventLog>>(emptyList())
    val logs: StateFlow<List<RejoinEventLog>> = _logs.asStateFlow()

    private val _isLaunchingAll = MutableStateFlow(false)
    val isLaunchingAll: StateFlow<Boolean> = _isLaunchingAll.asStateFlow()

    private val _activeCheckLabel = MutableStateFlow("พร้อมเริ่มเฝ้าดู")
    val activeCheckLabel: StateFlow<String> = _activeCheckLabel.asStateFlow()

    private val _activeCheckTimeMs = MutableStateFlow(System.currentTimeMillis())
    val activeCheckTimeMs: StateFlow<Long> = _activeCheckTimeMs.asStateFlow()

    private val _isOverlayShowing = MutableStateFlow(false)
    val isOverlayShowing: StateFlow<Boolean> = _isOverlayShowing.asStateFlow()

    private val _workerSnapshots = MutableStateFlow<List<com.example.data.WorkerStatusSnapshot>>(emptyList())
    val workerSnapshots: StateFlow<List<com.example.data.WorkerStatusSnapshot>> = _workerSnapshots.asStateFlow()

    private val _vaultEntries = MutableStateFlow<List<com.example.data.VaultAccountEntry>>(emptyList())
    val vaultEntries: StateFlow<List<com.example.data.VaultAccountEntry>> = _vaultEntries.asStateFlow()

    private val _syncStatusText = MutableStateFlow("")
    val syncStatusText: StateFlow<String> = _syncStatusText.asStateFlow()

    private val _systemStats = MutableStateFlow(SystemStatsSnapshot())
    val systemStats: StateFlow<SystemStatsSnapshot> = _systemStats.asStateFlow()

    private val _cloneMetrics = MutableStateFlow<Map<String, CloneResourceMetrics>>(emptyMap())
    val cloneMetrics: StateFlow<Map<String, CloneResourceMetrics>> = _cloneMetrics.asStateFlow()

    private val _manuallyStoppedPackages = MutableStateFlow<Set<String>>(emptySet())
    val manuallyStoppedPackages: StateFlow<Set<String>> = _manuallyStoppedPackages.asStateFlow()

    private val _screenThumbnails = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val screenThumbnails: StateFlow<Map<String, Bitmap>> = _screenThumbnails.asStateFlow()

    private val _thumbnailTimestamps = MutableStateFlow<Map<String, Long>>(emptyMap())
    val thumbnailTimestamps: StateFlow<Map<String, Long>> = _thumbnailTimestamps.asStateFlow()

    private val _virtualDisplayIds = MutableStateFlow<Map<String, Int>>(emptyMap())
    val virtualDisplayIds: StateFlow<Map<String, Int>> = _virtualDisplayIds.asStateFlow()

    private val _virtualDisplayStatus = MutableStateFlow("")
    val virtualDisplayStatus: StateFlow<String> = _virtualDisplayStatus.asStateFlow()

    private val _isAppInForeground = MutableStateFlow(true)
    val isAppInForeground: StateFlow<Boolean> = _isAppInForeground.asStateFlow()

    fun setWatchdogRunning(running: Boolean) {
        _isWatchdogRunning.value = running
    }

    fun setOpenOnlyRunning(running: Boolean) {
        _isOpenOnlyRunning.value = running
    }

    fun setServerRunning(running: Boolean) {
        _isServerRunning.value = running
    }

    fun setRooted(rooted: Boolean) {
        _isRooted.value = rooted
    }

    fun setLaunchingAll(launching: Boolean) {
        _isLaunchingAll.value = launching
    }

    fun setOverlayShowing(showing: Boolean) {
        _isOverlayShowing.value = showing
    }

    fun setWorkerSnapshots(snapshots: List<com.example.data.WorkerStatusSnapshot>) {
        _workerSnapshots.value = snapshots
    }

    fun setVaultEntries(entries: List<com.example.data.VaultAccountEntry>) {
        _vaultEntries.value = entries
    }

    fun setSyncStatusText(text: String) {
        _syncStatusText.value = text
    }

    fun setSystemStats(snapshot: SystemStatsSnapshot) {
        _systemStats.value = snapshot
    }

    fun setCloneMetrics(metrics: Map<String, CloneResourceMetrics>) {
        _cloneMetrics.value = metrics
    }

    fun markManuallyStopped(packageName: String) {
        _manuallyStoppedPackages.update { it + packageName }
    }

    fun clearManuallyStopped(packageName: String) {
        _manuallyStoppedPackages.update { it - packageName }
    }

    fun clearAllManuallyStopped() {
        _manuallyStoppedPackages.value = emptySet()
    }

    fun updateScreenThumbnails(captured: Map<String, Bitmap>, timestampMs: Long = System.currentTimeMillis()) {
        if (captured.isEmpty()) return
        _screenThumbnails.update { current -> current + captured }
        _thumbnailTimestamps.update { current ->
            val updated = current.toMutableMap()
            captured.keys.forEach { pkg -> updated[pkg] = timestampMs }
            updated
        }
    }

    fun setVirtualDisplayId(packageName: String, displayId: Int) {
        _virtualDisplayIds.update { it + (packageName to displayId) }
    }

    fun removeVirtualDisplayId(packageName: String) {
        _virtualDisplayIds.update { it - packageName }
    }

    fun clearVirtualDisplayIds() {
        _virtualDisplayIds.value = emptyMap()
    }

    fun replaceVirtualDisplayIds(ids: Map<String, Int>) {
        _virtualDisplayIds.value = ids
    }

    fun setVirtualDisplayStatus(status: String) {
        _virtualDisplayStatus.value = status
    }

    fun setAppInForeground(inForeground: Boolean) {
        _isAppInForeground.value = inForeground
    }

    fun updateActiveCheck(label: String, timeMs: Long = System.currentTimeMillis()) {
        _activeCheckLabel.value = label
        _activeCheckTimeMs.value = timeMs
    }

    fun addLog(packageName: String, message: String, isError: Boolean = false) {
        val entry = RejoinEventLog(
            id = logIdGen.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            packageName = packageName,
            message = message,
            isError = isError
        )
        _logs.update { current -> (listOf(entry) + current).take(60) }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun markLaunched(packageName: String, isAutoRejoin: Boolean = false) {
        val now = System.currentTimeMillis()
        _runtimeStates.update { map ->
            val current = map[packageName] ?: CloneRuntimeState(packageName = packageName)
            map + (packageName to current.copy(
                status = CloneStatus.WAITING,
                lastLaunchMs = now,
                rejoinCount = if (isAutoRejoin) current.rejoinCount + 1 else current.rejoinCount
            ))
        }
    }

    fun clearRuntimeAfterLogout(packageName: String) {
        _runtimeStates.update { map ->
            map + (packageName to CloneRuntimeState(
                packageName = packageName,
                status = CloneStatus.DISCONNECTED,
                processRunning = false
            ))
        }
    }

    fun updateRuntimeState(
        packageName: String,
        status: CloneStatus,
        processRunning: Boolean
    ) {
        _runtimeStates.update { map ->
            val current = map[packageName] ?: CloneRuntimeState(packageName = packageName)
            map + (packageName to current.copy(
                status = status,
                processRunning = processRunning
            ))
        }
    }

    fun clearRuntimeForCookieSwap(packageName: String) {
        _runtimeStates.update { map ->
            val current = map[packageName] ?: CloneRuntimeState(packageName = packageName)
            map + (packageName to current.copy(
                status = CloneStatus.WAITING,
                onlineUsername = "",
                onlineUserId = "",
                activePlaceId = "",
                jobId = "",
                lastHeartbeatMs = 0L,
                lastLaunchMs = 0L
            ))
        }
    }

    fun resolveTargetPackage(
        payload: HeartbeatPayload,
        enabledAccounts: List<CloneAccount>
    ): String? {
        if (enabledAccounts.isEmpty()) return null

        if (payload.packageName.isNotBlank()) {
            return enabledAccounts.firstOrNull {
                it.packageName.equals(payload.packageName, ignoreCase = true)
            }?.packageName
        }

        // Prefer immutable Roblox userId over mutable username when matching accounts
        if (payload.userId.isNotBlank()) {
            enabledAccounts.firstOrNull {
                it.robloxUserId == payload.userId
            }?.let { return it.packageName }
        }

        val currentStates = _runtimeStates.value
        if (payload.userId.isNotBlank()) {
            val byRuntimeUserId = enabledAccounts.firstOrNull { acc ->
                currentStates[acc.packageName]?.onlineUserId == payload.userId
            }
            if (byRuntimeUserId != null) return byRuntimeUserId.packageName
        }

        if (payload.username.isNotBlank()) {
            enabledAccounts.firstOrNull {
                it.robloxUsername.equals(payload.username, ignoreCase = true)
            }?.let { return it.packageName }
            val byRuntimeUsername = enabledAccounts.firstOrNull { acc ->
                currentStates[acc.packageName]?.onlineUsername.equals(payload.username, ignoreCase = true)
            }
            if (byRuntimeUsername != null) return byRuntimeUsername.packageName
        }

        if (enabledAccounts.size == 1) {
            val single = enabledAccounts.first()
            val rtUid = currentStates[single.packageName]?.onlineUserId.orEmpty()
            if (payload.userId.isBlank() || rtUid.isBlank() || rtUid == payload.userId) {
                return single.packageName
            }
            return null
        }

        if (payload.placeId.isNotBlank()) {
            val matchingPlace = enabledAccounts.filter { it.placeId.contains(payload.placeId) }
            if (matchingPlace.size == 1) {
                val match = matchingPlace.first()
                val rtUid = currentStates[match.packageName]?.onlineUserId.orEmpty()
                if (payload.userId.isBlank() || rtUid.isBlank() || rtUid == payload.userId) {
                    return match.packageName
                }
            }
        }

        // Do not guess across multiple clones by lastLaunchMs (prevents cross-clone status corruption)
        return null
    }

    fun recordHeartbeat(targetPackage: String, payload: HeartbeatPayload) {
        _runtimeStates.update { map ->
            val current = map[targetPackage] ?: CloneRuntimeState(packageName = targetPackage)
            map + (targetPackage to current.copy(
                status = CloneStatus.IN_GAME,
                onlineUsername = payload.username.ifBlank { current.onlineUsername },
                onlineUserId = payload.userId.ifBlank { current.onlineUserId },
                activePlaceId = payload.placeId.ifBlank { current.activePlaceId },
                jobId = payload.jobId.ifBlank { current.jobId },
                lastHeartbeatMs = payload.receivedAtMs,
                processRunning = true
            ))
        }
    }

    fun recordDisconnect(targetPackage: String) {
        _runtimeStates.update { map ->
            val current = map[targetPackage] ?: CloneRuntimeState(packageName = targetPackage)
            map + (targetPackage to current.copy(
                status = CloneStatus.DISCONNECTED,
                lastHeartbeatMs = 0L,
                lastLaunchMs = 0L
            ))
        }
    }

    fun removePackage(packageName: String) {
        _runtimeStates.update { it - packageName }
        _cloneMetrics.update { it - packageName }
        _manuallyStoppedPackages.update { it - packageName }
        _screenThumbnails.update { it - packageName }
        _thumbnailTimestamps.update { it - packageName }
        _virtualDisplayIds.update { it - packageName }
    }
}
