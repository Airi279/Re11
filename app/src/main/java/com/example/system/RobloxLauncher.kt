package com.example.system

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import com.example.data.CloneAccount

object RobloxLauncher {

    private val PLACE_ID_REGEX = Regex("""(?:games/|placeId=)(\d+)""", RegexOption.IGNORE_CASE)
    private val LINK_CODE_REGEX = Regex("""(?:privateServerLinkCode|linkCode)=([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)
    private val DIGITS_ONLY_REGEX = Regex("""^\d+$""")

    @Volatile
    private var displayWindowingModeSupported: Boolean? = null

    /**
     * Scans all installed Roblox & renamed clone apps using 3 signals:
     * 1) Apps handling the roblox:// deep-link scheme (catches renamed clones like free.hotdogdott1)
     * 2) Non-system apps declaring an Activity under com.roblox.* (e.g. com.roblox.client.ActivityNativeMain)
     * 3) Apps whose packageName starts with "com.roblox"
     */
    fun scanInstalledClones(context: Context): List<CloneAccount> {
        val pm = context.packageManager
        val matchedPackages = linkedMapOf<String, ApplicationInfo>()

        fun recordAppInfo(info: ApplicationInfo?) {
            if (info == null) return
            val pkg = info.packageName
            if (pkg.isBlank() || pkg == context.packageName) return
            matchedPackages.putIfAbsent(pkg, info)
        }

        // 1) Apps supporting roblox:// deep links
        val deepLinkIntent = Intent(Intent.ACTION_VIEW, Uri.parse("roblox://experiences/start"))
        val resolveInfos = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    deepLinkIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(deepLinkIntent, PackageManager.MATCH_ALL)
            }
        }.getOrDefault(emptyList())
        for (ri in resolveInfos) {
            recordAppInfo(ri.activityInfo?.applicationInfo)
        }

        // 2) & 3) Installed applications: com.roblox* package prefix OR com.roblox.* Activity class
        val packages = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        }.getOrDefault(emptyList())

        for (appInfo in packages) {
            val pkg = appInfo.packageName
            if (pkg.isBlank() || pkg == context.packageName || matchedPackages.containsKey(pkg)) continue

            // 3) Package name prefix
            if (pkg.startsWith("com.roblox", ignoreCase = true)) {
                recordAppInfo(appInfo)
                continue
            }

            // 2) Check internal activities on non-system apps (catches renamed Roblox/Delta clones)
            val isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            if (isSystemApp) continue

            val hasRobloxActivity = runCatching {
                val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        pkg,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong())
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
                }
                pkgInfo.activities.orEmpty().any { activity ->
                    activity.name.startsWith("com.roblox.", ignoreCase = true)
                }
            }.getOrDefault(false)

            if (hasRobloxActivity) {
                recordAppInfo(appInfo)
            }
        }

        return matchedPackages.values
            .sortedBy { it.packageName.lowercase() }
            .map { appInfo ->
                val label = runCatching { pm.getApplicationLabel(appInfo).toString() }
                    .getOrDefault(appInfo.packageName)
                CloneAccount(
                    packageName = appInfo.packageName,
                    displayLabel = label,
                    enabled = true,
                    selectedForBatch = false
                )
            }
    }

    /**
     * Extracts numeric Place ID from raw ID, place URL, or VIP link.
     */
    fun extractPlaceId(placeIdInput: String, vipLinkInput: String): String {
        val trimmedPlace = placeIdInput.trim()
        if (DIGITS_ONLY_REGEX.matches(trimmedPlace)) return trimmedPlace

        PLACE_ID_REGEX.find(trimmedPlace)?.groupValues?.getOrNull(1)?.let { return it }
        PLACE_ID_REGEX.find(vipLinkInput.trim())?.groupValues?.getOrNull(1)?.let { return it }
        return ""
    }

    /**
     * Extracts VIP/Private server link code if present.
     */
    fun extractLinkCode(vipLinkInput: String): String {
        val raw = vipLinkInput.trim()
        if (raw.isEmpty()) return ""
        return LINK_CODE_REGEX.find(raw)?.groupValues?.getOrNull(1).orEmpty()
    }

    /**
     * Builds the deep-link URI roblox://experiences/start?placeId={placeId}
     * (and optional private server linkCode).
     */
    fun buildLaunchUri(account: CloneAccount): Uri? {
        val placeId = extractPlaceId(account.placeId, account.vipLink)
        if (placeId.isEmpty()) return null
        val linkCode = extractLinkCode(account.vipLink)
        val uriString = buildString {
            append("roblox://experiences/start?placeId=")
            append(placeId)
            if (linkCode.isNotEmpty()) {
                append("&linkCode=")
                append(linkCode)
            }
        }
        return Uri.parse(uriString)
    }

    /**
     * Launches strictly the target clone package using setPackage(packageName).
     * When displayId > 0, launches onto that Virtual Display via root `am start --display <id>`.
     * When freeformBounds is provided and rooted, launches in freeform window mode fitted to the grid tile.
     */
    fun launchClone(
        context: Context,
        account: CloneAccount,
        freeformBounds: Rect? = null,
        useRootFreeform: Boolean = false,
        displayId: Int? = null
    ): Result<String> {
        return runCatching {
            val uri = buildLaunchUri(account)
            fun shQuote(value: String): String = "'" + value.replace("'", "'\"'\"'") + "'"

            // Launch onto a specific Virtual Display via root shell when displayId is provided
            if (displayId != null && displayId >= 0) {
                val targetUriStr = uri?.toString()
                val launchComponent = context.packageManager
                    .getLaunchIntentForPackage(account.packageName)
                    ?.component
                    ?.flattenToShortString()
                val qPkg = shQuote(account.packageName)
                val baseCmd = when {
                    targetUriStr != null ->
                        "am start --display $displayId -a android.intent.action.VIEW -d ${shQuote(targetUriStr)} -p $qPkg"
                    launchComponent != null ->
                        "am start --display $displayId -n ${shQuote(launchComponent)}"
                    else ->
                        "am start --display $displayId -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p $qPkg"
                }
                val tryWindowingMode = displayWindowingModeSupported != false
                var activeCmd = if (tryWindowingMode) {
                    baseCmd.replaceFirst(
                        "--display $displayId ",
                        "--display $displayId --windowingMode 1 "
                    )
                } else {
                    baseCmd
                }
                var res = RootHelper.runSuCommand(activeCmd, timeoutSec = 12L)
                var outLower = res.output.lowercase()
                if (tryWindowingMode) {
                    if (outLower.contains("unknown option") || outLower.contains("windowingmode")) {
                        displayWindowingModeSupported = false
                        activeCmd = baseCmd
                        res = RootHelper.runSuCommand(activeCmd, timeoutSec = 12L)
                        outLower = res.output.lowercase()
                    } else if (res.exitCode == 0) {
                        displayWindowingModeSupported = true
                    }
                }
                val alreadyOnOtherDisplay = outLower.contains("warning: activity not started") ||
                    outLower.contains("delivered to currently running")
                if (alreadyOnOtherDisplay) {
                    RootHelper.forceStopAndWaitBlocking(account.packageName, maxWaitMs = 2000L)
                    res = RootHelper.runSuCommand(activeCmd, timeoutSec = 12L)
                    outLower = res.output.lowercase()
                }
                val launchOk = res.exitCode == 0 &&
                    !outLower.contains("error:") &&
                    !outLower.contains("unknown option") &&
                    !outLower.contains("exception") &&
                    !outLower.contains("not allowed") &&
                    !outLower.contains("warning: activity not started")
                if (launchOk) {
                    return@runCatching if (uri != null) {
                        "สั่งเปิดบน D$displayId (${account.packageName} -> Place ${extractPlaceId(account.placeId, account.vipLink)})"
                    } else {
                        "สั่งเปิดบน D$displayId (${account.packageName})"
                    }
                }
                error("เปิดลงจอ D$displayId ไม่สำเร็จ: ${res.output.trim().take(140)}")
            }

            // Prefer root freeform launch when tiling is enabled for reliable multi-window sizing
            if (useRootFreeform && freeformBounds != null) {
                val targetUriStr = uri?.toString()
                val launchComponent = context.packageManager
                    .getLaunchIntentForPackage(account.packageName)
                    ?.component
                    ?.flattenToShortString()
                val qPkg = shQuote(account.packageName)
                val cmd = when {
                    targetUriStr != null ->
                        "am start --windowingMode 5 -a android.intent.action.VIEW -d ${shQuote(targetUriStr)} -p $qPkg"
                    launchComponent != null ->
                        "am start --windowingMode 5 -n ${shQuote(launchComponent)}"
                    else ->
                        "monkey -p $qPkg -c android.intent.category.LAUNCHER 1"
                }
                val res = RootHelper.runSuCommand(cmd, timeoutSec = 8L)
                val outLower = res.output.lowercase()
                val launchOk = res.exitCode == 0 &&
                    !outLower.contains("error:") &&
                    !outLower.contains("unknown option") &&
                    !outLower.contains("exception")
                if (launchOk) {
                    return@runCatching if (uri != null) {
                        "สั่งเปิด (Freeform) ${account.packageName} -> Place ${extractPlaceId(account.placeId, account.vipLink)}"
                    } else {
                        "สั่งเปิด (Freeform) ${account.packageName}"
                    }
                }
            }

            val intent = if (uri != null) {
                Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage(account.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
            } else {
                context.packageManager.getLaunchIntentForPackage(account.packageName)?.apply {
                    setPackage(account.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                } ?: error("ไม่พบแอป ${account.packageName} ในเครื่อง")
            }

            val optionsBundle = if (freeformBounds != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val options = ActivityOptions.makeBasic().setLaunchBounds(freeformBounds)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    runCatching {
                        val method = options.javaClass.getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
                        method.invoke(options, 5) // WINDOWING_MODE_FREEFORM
                    }
                }
                options.toBundle()
            } else null

            if (optionsBundle != null) {
                context.startActivity(intent, optionsBundle)
            } else {
                context.startActivity(intent)
            }

            if (uri != null) {
                "สั่งเปิด ${account.packageName} -> Place ${extractPlaceId(account.placeId, account.vipLink)}"
            } else {
                "สั่งเปิดหน้าหลัก ${account.packageName} (ยังไม่ได้ระบุ Place ID)"
            }
        }
    }
}
