package com.example.data

import android.content.Context
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.system.CryptoVault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

private val Context.iceCreamDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ice_cream_prefs"
)

/**
 * Local DataStore persistence for watchdog settings, Master/Worker sync configuration,
 * custom Lua scripts, clone account records, and the 4-category cookie vault.
 */
class AppPreferencesRepository(private val context: Context) {

    private object Keys {
        val CHECK_INTERVAL_SEC = intPreferencesKey("check_interval_sec")
        val DISCONNECT_TIMEOUT_SEC = intPreferencesKey("disconnect_timeout_sec")
        val LAUNCH_DELAY_SEC = intPreferencesKey("launch_delay_sec")
        val CHECK_METHOD = stringPreferencesKey("check_method")
        val COPY_FORMAT = stringPreferencesKey("copy_format")
        val CUSTOM_AUTOEXEC_PATHS = stringPreferencesKey("custom_autoexec_paths_json")
        val SAF_TREE_URIS = stringPreferencesKey("saf_tree_uris_json")
        val ENABLE_OVERLAY = booleanPreferencesKey("enable_overlay")
        val AUTO_TILE_WINDOWS = booleanPreferencesKey("auto_tile_windows")
        val USE_VIRTUAL_DISPLAYS = booleanPreferencesKey("use_virtual_displays")
        val AUTO_LOW_GRAPHICS = booleanPreferencesKey("auto_low_graphics")
        val AUTO_MUTE_AUDIO = booleanPreferencesKey("auto_mute_audio")
        val ULTRA_LOW_MODE = booleanPreferencesKey("ultra_low_mode")
        val OPT_DISABLE_3D_RENDER = booleanPreferencesKey("opt_disable_3d_render")
        val VIRTUAL_DISPLAY_RESOLUTION = stringPreferencesKey("virtual_display_resolution")
        val OPT_FPS_CAP_ENABLED = booleanPreferencesKey("opt_fps_cap_enabled")
        val OPT_FPS_CAP_VALUE = intPreferencesKey("opt_fps_cap_value")
        val OPT_POTATO_MODE = booleanPreferencesKey("opt_potato_mode")
        val OPT_PERIODIC_GC = booleanPreferencesKey("opt_periodic_gc")
        val OPT_CLEAR_CACHE = booleanPreferencesKey("opt_clear_cache")
        val OPT_DISABLE_ANIMATIONS = booleanPreferencesKey("opt_disable_animations")
        val OPT_SCALE_DISPLAY = booleanPreferencesKey("opt_scale_display")
        val OPT_DISPLAY_DPI = intPreferencesKey("opt_display_dpi")
        val OPT_LIGHT_WATCHDOG = booleanPreferencesKey("opt_light_watchdog")
        val OPT_STRIP_TEXTURES = booleanPreferencesKey("opt_strip_textures")
        val OPT_STRIP_WORLD = booleanPreferencesKey("opt_strip_world")
        val OPT_DISABLE_OVERLAY_PULSE = booleanPreferencesKey("opt_disable_overlay_pulse")
        val OPT_SLOW_OVERLAY_STATS = booleanPreferencesKey("opt_slow_overlay_stats")
        val OPT_SLOW_HEARTBEAT = booleanPreferencesKey("opt_slow_heartbeat")
        val OPT_LOCK_REFRESH_RATE = booleanPreferencesKey("opt_lock_refresh_rate")
        val OPT_HIDE_COREGUI_REASSERT_3D = booleanPreferencesKey("opt_hide_coregui_reassert_3d")
        val CUSTOM_USER_SCRIPT = stringPreferencesKey("custom_user_script")
        val DEVICE_MODE = stringPreferencesKey("device_mode")
        val SYNC_PASSCODE = stringPreferencesKey("sync_passcode")
        val FIREBASE_DB_URL = stringPreferencesKey("firebase_db_url")
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val DEFAULT_PLACE_ID = stringPreferencesKey("default_place_id")
        val DEFAULT_VIP_LINK = stringPreferencesKey("default_vip_link")
        val FOLLOW_MASTER = booleanPreferencesKey("follow_master")
        val AUTO_SEND_ON_REQUEST = booleanPreferencesKey("auto_send_on_request")
        val LAST_APPLIED_REMOTE_CONFIG_MS = longPreferencesKey("last_applied_remote_config_ms")
        val CLONE_ACCOUNTS = stringPreferencesKey("clone_accounts_json")
        val VAULT_ENTRIES = stringPreferencesKey("vault_entries_json")
        val CLONE_ACCOUNTS_BACKUP = stringPreferencesKey("clone_accounts_json_corrupt_backup")
        val VAULT_ENTRIES_BACKUP = stringPreferencesKey("vault_entries_json_corrupt_backup")
    }

    val settingsFlow: Flow<WatchdogSettings> = context.iceCreamDataStore.data.map { prefs ->
        readSettingsFromPrefs(prefs)
    }

    val accountsFlow: Flow<List<CloneAccount>> = context.iceCreamDataStore.data.map { prefs ->
        parseAccounts(prefs[Keys.CLONE_ACCOUNTS])
    }

    val vaultEntriesFlow: Flow<List<VaultAccountEntry>> = context.iceCreamDataStore.data.map { prefs ->
        parseVaultEntries(prefs[Keys.VAULT_ENTRIES])
    }

    private fun buildStableDeviceId(): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().trim()
        if (androidId.isNotEmpty() && androidId != "9774d56d682e549c") {
            val hash = runCatching {
                MessageDigest.getInstance("SHA-256")
                    .digest(androidId.toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                    .take(12)
            }.getOrNull()
            if (!hash.isNullOrBlank()) return "dev-$hash"
        }
        return "dev-${UUID.randomUUID().toString().replace("-", "").take(12)}"
    }

    suspend fun ensureDeviceId(): String {
        var resolved = ""
        context.iceCreamDataStore.edit { prefs ->
            val existing = prefs[Keys.DEVICE_ID].orEmpty().trim()
            if (existing.isNotEmpty()) {
                resolved = existing
            } else {
                val created = buildStableDeviceId()
                prefs[Keys.DEVICE_ID] = created
                resolved = created
            }
        }
        return resolved
    }

    /**
     * One-time transparent migration encrypting any legacy plaintext secrets in DataStore
     * using Android Keystore AES-256-GCM without asking the user to re-enter anything.
     */
    suspend fun ensureSecretsEncrypted() {
        context.iceCreamDataStore.edit { prefs ->
            val rawPass = prefs[Keys.SYNC_PASSCODE].orEmpty()
            if (rawPass.isNotEmpty() && !CryptoVault.isLocalEncrypted(rawPass)) {
                prefs[Keys.SYNC_PASSCODE] = CryptoVault.encryptLocal(rawPass)
            }
            val rawAccounts = prefs[Keys.CLONE_ACCOUNTS]
            if (!rawAccounts.isNullOrBlank()) {
                val parsed = parseAccountsOrNull(rawAccounts)
                if (parsed != null && rawAccounts.contains("\"savedCookie\"") && !rawAccounts.contains("loc:v1:")) {
                    prefs[Keys.CLONE_ACCOUNTS] = encodeAccounts(parsed)
                }
            }
            val rawVault = prefs[Keys.VAULT_ENTRIES]
            if (!rawVault.isNullOrBlank()) {
                val parsed = parseVaultEntriesOrNull(rawVault)
                if (parsed != null && !rawVault.contains("loc:v1:")) {
                    prefs[Keys.VAULT_ENTRIES] = encodeVaultEntries(parsed)
                }
            }
        }
    }

    suspend fun updateSettings(transform: (WatchdogSettings) -> WatchdogSettings) {
        context.iceCreamDataStore.edit { prefs ->
            val current = readSettingsFromPrefs(prefs)
            val updated = transform(current)
            prefs[Keys.CHECK_INTERVAL_SEC] = updated.checkIntervalSec.coerceIn(3, 120)
            prefs[Keys.DISCONNECT_TIMEOUT_SEC] = updated.disconnectTimeoutSec.coerceIn(10, 300)
            prefs[Keys.LAUNCH_DELAY_SEC] = updated.launchDelaySec.coerceIn(1, 60)
            prefs[Keys.CHECK_METHOD] = updated.checkMethod.storageKey
            prefs[Keys.COPY_FORMAT] = updated.copyFormat.storageKey
            prefs[Keys.CUSTOM_AUTOEXEC_PATHS] = encodeStringList(updated.customAutoexecPaths.distinct())
            prefs[Keys.SAF_TREE_URIS] = encodeStringList(updated.safTreeUris.distinct())
            prefs[Keys.ENABLE_OVERLAY] = updated.enableOverlay
            prefs[Keys.AUTO_TILE_WINDOWS] = updated.autoTileWindows
            prefs[Keys.USE_VIRTUAL_DISPLAYS] = updated.useVirtualDisplays
            prefs[Keys.VIRTUAL_DISPLAY_RESOLUTION] = updated.virtualDisplayResolution.key
            prefs[Keys.AUTO_LOW_GRAPHICS] = updated.autoLowGraphics
            prefs[Keys.AUTO_MUTE_AUDIO] = updated.autoMuteAudio
            prefs[Keys.ULTRA_LOW_MODE] = updated.ultraLowMode
            prefs[Keys.OPT_DISABLE_3D_RENDER] = updated.optDisable3dRender
            prefs[Keys.OPT_FPS_CAP_ENABLED] = updated.optFpsCapEnabled
            prefs[Keys.OPT_FPS_CAP_VALUE] = updated.optFpsCapValue.coerceIn(1, 240)
            prefs[Keys.OPT_POTATO_MODE] = updated.optPotatoMode
            prefs[Keys.OPT_PERIODIC_GC] = updated.optPeriodicGc
            prefs[Keys.OPT_CLEAR_CACHE] = updated.optClearCache
            prefs[Keys.OPT_DISABLE_ANIMATIONS] = updated.optDisableAnimations
            prefs[Keys.OPT_SCALE_DISPLAY] = updated.optScaleDisplay
            prefs[Keys.OPT_DISPLAY_DPI] = updated.optDisplayDpi.coerceIn(240, 1000)
            prefs[Keys.OPT_LIGHT_WATCHDOG] = updated.optLightWatchdog
            prefs[Keys.OPT_STRIP_TEXTURES] = updated.optStripTexturesAndClothing
            prefs[Keys.OPT_STRIP_WORLD] = updated.optStripWorldLighting
            prefs[Keys.OPT_DISABLE_OVERLAY_PULSE] = updated.optDisableOverlayPulse
            prefs[Keys.OPT_SLOW_OVERLAY_STATS] = updated.optSlowOverlayStats
            prefs[Keys.OPT_SLOW_HEARTBEAT] = updated.optSlowHeartbeat
            prefs[Keys.OPT_LOCK_REFRESH_RATE] = updated.optLockRefreshRate
            prefs[Keys.OPT_HIDE_COREGUI_REASSERT_3D] = updated.optHideCoreGuiAndReassert3d
            prefs[Keys.CUSTOM_USER_SCRIPT] = updated.customUserScript
            prefs[Keys.DEVICE_MODE] = updated.deviceMode.storageKey
            val trimmedPass = updated.syncPasscode.trim()
            prefs[Keys.SYNC_PASSCODE] = if (trimmedPass.isEmpty()) "" else CryptoVault.encryptLocal(trimmedPass)
            prefs[Keys.FIREBASE_DB_URL] = updated.firebaseDbUrl.trim().trimEnd('/').ifBlank {
                WatchdogSettings.DEFAULT_FIREBASE_DB_URL
            }
            prefs[Keys.DEVICE_NAME] = updated.deviceName.trim().ifEmpty { "Cloud-01" }
            if (updated.deviceId.isNotBlank()) {
                prefs[Keys.DEVICE_ID] = updated.deviceId.trim()
            }
            prefs[Keys.DEFAULT_PLACE_ID] = updated.defaultPlaceId.trim()
            prefs[Keys.DEFAULT_VIP_LINK] = updated.defaultVipLink.trim()
            prefs[Keys.FOLLOW_MASTER] = updated.followMaster
            prefs[Keys.AUTO_SEND_ON_REQUEST] = updated.autoSendOnRequest
            prefs[Keys.LAST_APPLIED_REMOTE_CONFIG_MS] = updated.lastAppliedRemoteConfigMs
        }
    }

    suspend fun updateAccounts(transform: (List<CloneAccount>) -> List<CloneAccount>) {
        context.iceCreamDataStore.edit { prefs ->
            val raw = prefs[Keys.CLONE_ACCOUNTS]
            val parsed = parseAccountsOrNull(raw)
            if (parsed == null && !raw.isNullOrBlank()) {
                prefs[Keys.CLONE_ACCOUNTS_BACKUP] = raw
                return@edit
            }
            val current = parsed.orEmpty()
            val updated = transform(current)
            prefs[Keys.CLONE_ACCOUNTS] = encodeAccounts(updated)
        }
    }

    suspend fun updateVaultEntries(transform: (List<VaultAccountEntry>) -> List<VaultAccountEntry>) {
        context.iceCreamDataStore.edit { prefs ->
            val raw = prefs[Keys.VAULT_ENTRIES]
            val parsed = parseVaultEntriesOrNull(raw)
            if (parsed == null && !raw.isNullOrBlank()) {
                prefs[Keys.VAULT_ENTRIES_BACKUP] = raw
                return@edit
            }
            val current = parsed.orEmpty()
            val updated = transform(current)
            prefs[Keys.VAULT_ENTRIES] = encodeVaultEntries(updated)
        }
    }

    suspend fun replaceVaultEntries(entries: List<VaultAccountEntry>) {
        context.iceCreamDataStore.edit { prefs ->
            val raw = prefs[Keys.VAULT_ENTRIES]
            val parsed = parseVaultEntriesOrNull(raw)
            if (parsed == null && !raw.isNullOrBlank()) {
                prefs[Keys.VAULT_ENTRIES_BACKUP] = raw
                return@edit
            }
            val localById = parsed.orEmpty().associateBy { it.id }
            val merged = entries.map { remote ->
                val local = localById[remote.id]
                if (local != null && local.updatedAtMs > remote.updatedAtMs) local else remote
            }
            prefs[Keys.VAULT_ENTRIES] = encodeVaultEntries(merged)
        }
    }

    suspend fun updateSavedCookie(packageName: String, cookie: String) {
        updateAccounts { current ->
            current.map { acc ->
                if (acc.packageName == packageName) {
                    acc.copy(savedCookie = cookie.trim())
                } else acc
            }
        }
    }

    suspend fun updateActiveVaultBinding(packageName: String, entryId: String, cookie: String) {
        updateAccounts { current ->
            current.map { acc ->
                if (acc.packageName == packageName) {
                    acc.copy(activeVaultEntryId = entryId, savedCookie = cookie.trim())
                } else acc
            }
        }
    }

    suspend fun updateSavedCookiesBatch(extractedByPackage: Map<String, String>) {
        if (extractedByPackage.isEmpty()) return
        updateAccounts { current ->
            current.map { acc ->
                val cookie = extractedByPackage[acc.packageName]
                if (!cookie.isNullOrBlank()) acc.copy(savedCookie = cookie.trim()) else acc
            }
        }
    }

    suspend fun updateKnownUsername(packageName: String, username: String, userId: String) {
        if (username.isBlank() && userId.isBlank()) return
        context.iceCreamDataStore.edit { prefs ->
            val raw = prefs[Keys.CLONE_ACCOUNTS]
            val parsed = parseAccountsOrNull(raw) ?: return@edit
            var changed = false
            val updated = parsed.map { acc ->
                if (acc.packageName == packageName) {
                    val newUser = username.ifBlank { acc.robloxUsername }
                    val newId = userId.ifBlank { acc.robloxUserId }
                    if (newUser != acc.robloxUsername || newId != acc.robloxUserId) {
                        changed = true
                        acc.copy(robloxUsername = newUser, robloxUserId = newId)
                    } else acc
                } else acc
            }
            if (changed) {
                prefs[Keys.CLONE_ACCOUNTS] = encodeAccounts(updated)
            }
        }
    }

    private fun readSettingsFromPrefs(prefs: Preferences): WatchdogSettings {
        return WatchdogSettings(
            checkIntervalSec = (prefs[Keys.CHECK_INTERVAL_SEC] ?: 10).coerceIn(3, 120),
            disconnectTimeoutSec = (prefs[Keys.DISCONNECT_TIMEOUT_SEC] ?: 90).coerceIn(10, 300),
            launchDelaySec = (prefs[Keys.LAUNCH_DELAY_SEC] ?: 5).coerceIn(1, 60),
            checkMethod = CheckMethod.fromKey(prefs[Keys.CHECK_METHOD]),
            customAutoexecPaths = parseStringList(prefs[Keys.CUSTOM_AUTOEXEC_PATHS]),
            safTreeUris = parseStringList(prefs[Keys.SAF_TREE_URIS]),
            copyFormat = CookieCopyFormat.fromKey(prefs[Keys.COPY_FORMAT]),
            enableOverlay = prefs[Keys.ENABLE_OVERLAY] ?: false,
            autoTileWindows = prefs[Keys.AUTO_TILE_WINDOWS] ?: true,
            useVirtualDisplays = prefs[Keys.USE_VIRTUAL_DISPLAYS] ?: true,
            virtualDisplayResolution = VirtualDisplayResolution.fromKey(prefs[Keys.VIRTUAL_DISPLAY_RESOLUTION]),
            autoLowGraphics = prefs[Keys.AUTO_LOW_GRAPHICS] ?: true,
            autoMuteAudio = prefs[Keys.AUTO_MUTE_AUDIO] ?: true,
            ultraLowMode = prefs[Keys.ULTRA_LOW_MODE] ?: false,
            optDisable3dRender = prefs[Keys.OPT_DISABLE_3D_RENDER] ?: false,
            optFpsCapEnabled = prefs[Keys.OPT_FPS_CAP_ENABLED] ?: false,
            optFpsCapValue = (prefs[Keys.OPT_FPS_CAP_VALUE] ?: 15).coerceIn(1, 240),
            optPotatoMode = prefs[Keys.OPT_POTATO_MODE] ?: false,
            optPeriodicGc = prefs[Keys.OPT_PERIODIC_GC] ?: false,
            optClearCache = prefs[Keys.OPT_CLEAR_CACHE] ?: false,
            optDisableAnimations = prefs[Keys.OPT_DISABLE_ANIMATIONS] ?: false,
            optScaleDisplay = prefs[Keys.OPT_SCALE_DISPLAY] ?: false,
            optDisplayDpi = (prefs[Keys.OPT_DISPLAY_DPI] ?: 400).coerceIn(240, 1000),
            optLightWatchdog = prefs[Keys.OPT_LIGHT_WATCHDOG] ?: false,
            optStripTexturesAndClothing = prefs[Keys.OPT_STRIP_TEXTURES] ?: false,
            optStripWorldLighting = prefs[Keys.OPT_STRIP_WORLD] ?: false,
            optDisableOverlayPulse = prefs[Keys.OPT_DISABLE_OVERLAY_PULSE] ?: false,
            optSlowOverlayStats = prefs[Keys.OPT_SLOW_OVERLAY_STATS] ?: false,
            optSlowHeartbeat = prefs[Keys.OPT_SLOW_HEARTBEAT] ?: false,
            optLockRefreshRate = prefs[Keys.OPT_LOCK_REFRESH_RATE] ?: false,
            optHideCoreGuiAndReassert3d = prefs[Keys.OPT_HIDE_COREGUI_REASSERT_3D] ?: false,
            customUserScript = prefs[Keys.CUSTOM_USER_SCRIPT] ?: "",
            deviceMode = DeviceMode.fromKey(prefs[Keys.DEVICE_MODE]),
            syncPasscode = CryptoVault.decryptLocal(prefs[Keys.SYNC_PASSCODE] ?: ""),
            firebaseDbUrl = prefs[Keys.FIREBASE_DB_URL]?.trim()?.trimEnd('/')?.ifBlank { null }
                ?: WatchdogSettings.DEFAULT_FIREBASE_DB_URL,
            deviceName = prefs[Keys.DEVICE_NAME] ?: "Cloud-01",
            deviceId = prefs[Keys.DEVICE_ID] ?: "",
            defaultPlaceId = prefs[Keys.DEFAULT_PLACE_ID] ?: "",
            defaultVipLink = prefs[Keys.DEFAULT_VIP_LINK] ?: "",
            followMaster = prefs[Keys.FOLLOW_MASTER] ?: true,
            autoSendOnRequest = prefs[Keys.AUTO_SEND_ON_REQUEST] ?: true,
            lastAppliedRemoteConfigMs = prefs[Keys.LAST_APPLIED_REMOTE_CONFIG_MS] ?: 0L
        )
    }

    private fun parseStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeStringList(list: List<String>): String {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun parseAccounts(raw: String?): List<CloneAccount> =
        parseAccountsOrNull(raw).orEmpty()

    private fun parseAccountsOrNull(raw: String?): List<CloneAccount>? {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val pkg = obj.optString("packageName").trim()
                    if (pkg.isEmpty()) continue
                    val storedCookie = obj.optString("savedCookie", "")
                    val decryptedCookie = if (storedCookie.isEmpty()) "" else CryptoVault.decryptLocal(storedCookie)
                    add(
                        CloneAccount(
                            packageName = pkg,
                            displayLabel = obj.optString("displayLabel", pkg),
                            robloxUsername = obj.optString("robloxUsername", ""),
                            robloxUserId = obj.optString("robloxUserId", ""),
                            placeId = obj.optString("placeId", ""),
                            vipLink = obj.optString("vipLink", ""),
                            savedCookie = decryptedCookie,
                            activeVaultEntryId = obj.optString("activeVaultEntryId", ""),
                            enabled = obj.optBoolean("enabled", true),
                            selectedForBatch = obj.optBoolean("selectedForBatch", false)
                        )
                    )
                }
            }
        }.getOrNull()
    }

    private fun encodeAccounts(accounts: List<CloneAccount>): String {
        val arr = JSONArray()
        accounts.forEach { acc ->
            val encCookie = if (acc.savedCookie.isEmpty()) "" else CryptoVault.encryptLocal(acc.savedCookie)
            val obj = JSONObject().apply {
                put("packageName", acc.packageName)
                put("displayLabel", acc.displayLabel)
                put("robloxUsername", acc.robloxUsername)
                put("robloxUserId", acc.robloxUserId)
                put("placeId", acc.placeId)
                put("vipLink", acc.vipLink)
                put("savedCookie", encCookie)
                put("activeVaultEntryId", acc.activeVaultEntryId)
                put("enabled", acc.enabled)
                put("selectedForBatch", acc.selectedForBatch)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun parseVaultEntries(raw: String?): List<VaultAccountEntry> =
        parseVaultEntriesOrNull(raw).orEmpty()

    private fun parseVaultEntriesOrNull(raw: String?): List<VaultAccountEntry>? {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val rawCookie = obj.optString("cookie").trim()
                    if (id.isEmpty() || rawCookie.isEmpty()) continue
                    val cookie = CryptoVault.decryptLocal(rawCookie).trim()
                    if (cookie.isEmpty()) continue
                    val rawPwd = obj.optString("password", "")
                    val password = if (rawPwd.isEmpty()) "" else CryptoVault.decryptLocal(rawPwd)
                    add(
                        VaultAccountEntry(
                            id = id,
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
            }
        }.getOrNull()
    }

    private fun encodeVaultEntries(entries: List<VaultAccountEntry>): String {
        val arr = JSONArray()
        entries.forEach { entry ->
            val encPwd = if (entry.password.isEmpty()) "" else CryptoVault.encryptLocal(entry.password)
            val encCookie = if (entry.cookie.isEmpty()) "" else CryptoVault.encryptLocal(entry.cookie)
            val obj = JSONObject().apply {
                put("id", entry.id)
                put("username", entry.username)
                put("password", encPwd)
                put("cookie", encCookie)
                put("category", entry.category.key)
                put("assignedDevice", entry.assignedDevice)
                put("assignedPackage", entry.assignedPackage)
                put("placeId", entry.placeId)
                put("updatedAtMs", entry.updatedAtMs)
            }
            arr.put(obj)
        }
        return arr.toString()
    }
}
