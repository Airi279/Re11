package com.example.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import com.example.data.AutoexecFolderInfo
import com.example.data.AutoexecInstallResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object AutoexecInstaller {

    const val SCRIPT_FILE_NAME = "rejoin_heartbeat.txt"
    const val CUSTOM_SCRIPT_FILE_NAME = "ice_cream_custom.txt"
    private const val LEGACY_SCRIPT_FILE_NAME = "rejoin_heartbeat.lua"
    private const val LEGACY_CUSTOM_SCRIPT_FILE_NAME = "ice_cream_custom.lua"

    private data class KnownExecutor(val name: String, val paths: List<String>)

    private val KNOWN_EXECUTORS = listOf(
        KnownExecutor(
            name = "Delta",
            paths = listOf(
                "/storage/emulated/0/Delta/Autoexecute",
                "/storage/emulated/0/Delta/autoexecute",
                "/storage/emulated/0/Delta/Autoexec",
                "/storage/emulated/0/Delta/autoexec"
            )
        ),
        KnownExecutor(
            name = "Codex",
            paths = listOf(
                "/storage/emulated/0/Codex/Autoexec",
                "/storage/emulated/0/Codex/autoexec",
                "/storage/emulated/0/Codex/Autoexecute",
                "/storage/emulated/0/Codex/autoexecute"
            )
        ),
        KnownExecutor(
            name = "Arceus X",
            paths = listOf(
                "/storage/emulated/0/Arceus X/Autoexec",
                "/storage/emulated/0/Arceus X/autoexec",
                "/storage/emulated/0/Arceus X/Autoexecute",
                "/storage/emulated/0/ArceusX/Autoexec",
                "/storage/emulated/0/ArceusX/Autoexecute"
            )
        ),
        KnownExecutor(
            name = "Fluxus",
            paths = listOf(
                "/storage/emulated/0/Fluxus/Autoexec",
                "/storage/emulated/0/Fluxus/autoexec",
                "/storage/emulated/0/Fluxus/Autoexecute",
                "/storage/emulated/0/Fluxus/autoexecute"
            )
        ),
        KnownExecutor(
            name = "Hydrogen",
            paths = listOf(
                "/storage/emulated/0/Hydrogen/Autoexec",
                "/storage/emulated/0/Hydrogen/autoexec",
                "/storage/emulated/0/Hydrogen/Autoexecute",
                "/storage/emulated/0/Hydrogen/autoexecute"
            )
        ),
        KnownExecutor(
            name = "VegaX",
            paths = listOf(
                "/storage/emulated/0/VegaX/Autoexec",
                "/storage/emulated/0/VegaX/autoexec",
                "/storage/emulated/0/VegaX/Autoexecute",
                "/storage/emulated/0/Vega X/Autoexec",
                "/storage/emulated/0/Vega X/Autoexecute"
            )
        )
    )

    fun buildHeartbeatLuaScript(
        autoLowGraphics: Boolean = true,
        autoMuteAudio: Boolean = true,
        defaultPackageName: String = "",
        ultraLowMode: Boolean = false,
        disable3dRender: Boolean = ultraLowMode,
        fpsCapEnabled: Boolean = ultraLowMode,
        fpsCapValue: Int = 15,
        potatoMode: Boolean = ultraLowMode,
        periodicGc: Boolean = ultraLowMode,
        stripTexturesAndClothing: Boolean = ultraLowMode,
        stripWorldLighting: Boolean = ultraLowMode,
        slowHeartbeat: Boolean = true,
        hideCoreGuiAndReassert3d: Boolean = true
    ): String {
        val escapedPackage = defaultPackageName
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .trim()
        val safeFps = fpsCapValue.coerceIn(1, 240)
        val heartbeatIntervalSec = if (slowHeartbeat) 15 else 5
        val anyLuaOpt = autoLowGraphics || autoMuteAudio || ultraLowMode ||
            disable3dRender || fpsCapEnabled || potatoMode || periodicGc ||
            stripTexturesAndClothing || stripWorldLighting || hideCoreGuiAndReassert3d

        val optimizerBlock = buildString {
            if (anyLuaOpt) {
                appendLine("        -- ice Cream Auto Optimizer")
                appendLine("        pcall(function()")
                appendLine("            local ugs = UserSettings():GetService(\"UserGameSettings\")")
                if (autoLowGraphics || potatoMode || stripWorldLighting) {
                    appendLine("            ugs.SavedQualityLevel = Enum.SavedQualitySetting.QualityLevel1")
                    appendLine("            settings().Rendering.QualityLevel = Enum.QualityLevel.Level01")
                    appendLine("            local Lighting = game:GetService(\"Lighting\")")
                    appendLine("            Lighting.GlobalShadows = false")
                    appendLine("            Lighting.FogEnd = 9e9")
                    appendLine("            for _, v in ipairs(Lighting:GetChildren()) do")
                    appendLine("                if v:IsA(\"PostEffect\") then v.Enabled = false end")
                    appendLine("            end")
                    appendLine("            pcall(function() game:GetService(\"Workspace\").Terrain.WaterWaveSize = 0 end)")
                }
                if (stripWorldLighting) {
                    appendLine("            pcall(function()")
                    appendLine("                local Lighting = game:GetService(\"Lighting\")")
                    appendLine("                Lighting.Brightness = 0")
                    appendLine("                Lighting.EnvironmentDiffuseScale = 0")
                    appendLine("                Lighting.EnvironmentSpecularScale = 0")
                    appendLine("                pcall(function() if sethiddenproperty then sethiddenproperty(Lighting, \"Technology\", Enum.Technology.Compatibility) end end)")
                    appendLine("                for _, v in ipairs(Lighting:GetChildren()) do")
                    appendLine("                    if v:IsA(\"Atmosphere\") or v:IsA(\"Sky\") or v:IsA(\"Clouds\") or v:IsA(\"PostEffect\") then")
                    appendLine("                        pcall(function() v:Destroy() end)")
                    appendLine("                    end")
                    appendLine("                end")
                    appendLine("                local terrain = game:GetService(\"Workspace\").Terrain")
                    appendLine("                terrain.WaterWaveSize = 0")
                    appendLine("                terrain.WaterWaveSpeed = 0")
                    appendLine("                terrain.WaterReflectance = 0")
                    appendLine("                terrain.WaterTransparency = 1")
                    appendLine("                pcall(function() if sethiddenproperty then sethiddenproperty(terrain, \"Decoration\", false) end end)")
                    appendLine("            end)")
                }
                if (autoMuteAudio) {
                    appendLine("            ugs.MasterVolume = 0")
                    appendLine("            pcall(function()")
                    appendLine("                local SoundService = game:GetService(\"SoundService\")")
                    appendLine("                SoundService.RespectFilteringEnabled = true")
                    appendLine("            end)")
                }
                if (fpsCapEnabled) {
                    appendLine("            pcall(function()")
                    appendLine("                if type(setfpscap) == \"function\" then setfpscap($safeFps) end")
                    appendLine("            end)")
                }
                if (disable3dRender) {
                    appendLine("            pcall(function()")
                    appendLine("                game:GetService(\"RunService\"):Set3dRenderingEnabled(false)")
                    appendLine("            end)")
                }
                if (potatoMode || stripTexturesAndClothing) {
                    appendLine("            local function stripFx(obj)")
                    if (potatoMode) {
                        appendLine("                if obj:IsA(\"BasePart\") then")
                        appendLine("                    obj.CastShadow = false")
                        appendLine("                    obj.Material = Enum.Material.SmoothPlastic")
                        if (stripTexturesAndClothing) {
                            appendLine("                    if obj:IsA(\"MeshPart\") then obj.TextureID = \"\" end")
                        }
                        appendLine("                elseif obj:IsA(\"Decal\") or obj:IsA(\"Texture\") then")
                        appendLine("                    obj.Transparency = 1")
                        appendLine("                elseif obj:IsA(\"ParticleEmitter\") or obj:IsA(\"Trail\") or obj:IsA(\"Beam\") or obj:IsA(\"Fire\") or obj:IsA(\"Smoke\") or obj:IsA(\"Sparkles\") then")
                        appendLine("                    obj.Enabled = false")
                        appendLine("                end")
                    } else if (stripTexturesAndClothing) {
                        appendLine("                if obj:IsA(\"MeshPart\") then")
                        appendLine("                    obj.TextureID = \"\"")
                        appendLine("                end")
                    }
                    if (stripTexturesAndClothing) {
                        appendLine("                if obj:IsA(\"SpecialMesh\") then")
                        appendLine("                    obj.TextureId = \"\"")
                        appendLine("                elseif obj:IsA(\"Shirt\") or obj:IsA(\"Pants\") or obj:IsA(\"ShirtGraphic\") or obj:IsA(\"Accessory\") then")
                        appendLine("                    pcall(function() obj:Destroy() end)")
                        appendLine("                elseif obj:IsA(\"Sound\") then")
                        appendLine("                    obj.Volume = 0")
                        appendLine("                    pcall(function() obj:Stop() end)")
                        appendLine("                end")
                    }
                    appendLine("            end")
                    appendLine("            local ws = game:GetService(\"Workspace\")")
                    appendLine("            task.spawn(function()")
                    appendLine("                local list = ws:GetDescendants()")
                    appendLine("                for i, inst in ipairs(list) do")
                    appendLine("                    pcall(stripFx, inst)")
                    appendLine("                    if i % 500 == 0 then task.wait() end")
                    appendLine("                end")
                    appendLine("                if $stripTexturesAndClothing then")
                    appendLine("                    for _, snd in ipairs(game:GetService(\"SoundService\"):GetDescendants()) do")
                    appendLine("                        if snd:IsA(\"Sound\") then pcall(function() snd.Volume = 0; snd:Stop() end) end")
                    appendLine("                    end")
                    appendLine("                end")
                    appendLine("            end)")
                    appendLine("            ws.DescendantAdded:Connect(function(inst) pcall(stripFx, inst) end)")
                }
                if (hideCoreGuiAndReassert3d) {
                    appendLine("            local trackedGuis = setmetatable({}, { __mode = \"k\" })")
                    appendLine("            local function hideGuiObj(g)")
                    appendLine("                if g:IsA(\"LayerCollector\") then")
                    appendLine("                    trackedGuis[g] = true")
                    appendLine("                    if g.Enabled then pcall(function() g.Enabled = false end) end")
                    appendLine("                end")
                    appendLine("            end")
                    appendLine("            local function applyHideAllUi(fullScan)")
                    appendLine("                pcall(function()")
                    appendLine("                    local sg = game:GetService(\"StarterGui\")")
                    appendLine("                    sg:SetCoreGuiEnabled(Enum.CoreGuiType.All, false)")
                    appendLine("                    pcall(function() sg:SetCore(\"TopbarEnabled\", false) end)")
                    appendLine("                end)")
                    appendLine("                pcall(function()")
                    appendLine("                    if fullScan then")
                    appendLine("                        local lp = game:GetService(\"Players\").LocalPlayer")
                    appendLine("                        local pg = lp and lp:FindFirstChildOfClass(\"PlayerGui\")")
                    appendLine("                        if pg then")
                    appendLine("                            for _, g in ipairs(pg:GetDescendants()) do hideGuiObj(g) end")
                    appendLine("                        end")
                    appendLine("                    else")
                    appendLine("                        for g in pairs(trackedGuis) do")
                    appendLine("                            if g.Parent and g.Enabled then pcall(function() g.Enabled = false end) end")
                    appendLine("                        end")
                    appendLine("                    end")
                    appendLine("                end)")
                    appendLine("            end")
                    appendLine("            applyHideAllUi(true)")
                    appendLine("            task.spawn(function()")
                    appendLine("                local players = game:GetService(\"Players\")")
                    appendLine("                local lp = players.LocalPlayer or players.PlayerAdded:Wait()")
                    appendLine("                local pg = lp:WaitForChild(\"PlayerGui\", 30)")
                    appendLine("                if pg then")
                    appendLine("                    applyHideAllUi(true)")
                    appendLine("                    pg.DescendantAdded:Connect(hideGuiObj)")
                    appendLine("                end")
                    appendLine("            end)")
                    appendLine("            task.spawn(function()")
                    appendLine("                while task.wait(15) do")
                    appendLine("                    applyHideAllUi(false)")
                    if (disable3dRender) {
                        appendLine("                    pcall(function() game:GetService(\"RunService\"):Set3dRenderingEnabled(false) end)")
                    }
                    appendLine("                end")
                    appendLine("            end)")
                }
                if (periodicGc) {
                    appendLine("            task.spawn(function()")
                    appendLine("                while task.wait(30) do")
                    appendLine("                    pcall(function() collectgarbage(\"collect\") end)")
                    appendLine("                end")
                    appendLine("            end)")
                }
                appendLine("        end)")
            }
        }

        return """
        -- ice Cream - Local Heartbeat & Auto Optimizer Script (Port 8080)
        -- 100% Local Loopback (127.0.0.1) | Saved as .txt for Delta Autoexecute
        if getgenv()._ICE_CREAM_HB_RUNNING then return end
        getgenv()._ICE_CREAM_HB_RUNNING = true

        local DEFAULT_PACKAGE = "$escapedPackage"

        local function clone_gate()
            repeat
                task.wait(0.5)
            until game:IsLoaded()

            local Players = game:GetService("Players")
            local localPlayer = Players.LocalPlayer
            while not localPlayer do
                task.wait(0.5)
                localPlayer = Players.LocalPlayer
            end
            return localPlayer
        end

        local HttpService = game:GetService("HttpService")
        local req = (syn and syn.request)
            or (http and http.request)
            or http_request
            or request

        local localPlayer = clone_gate()
$optimizerBlock
        local ENDPOINT = "http://127.0.0.1:8080/heartbeat"
        local DISCONNECT_ENDPOINT = "http://127.0.0.1:8080/disconnect"
        local INTERVAL = $heartbeatIntervalSec
        local GuiService = game:GetService("GuiService")
        local CoreGui = game:GetService("CoreGui")
        local disconnectReported = false

        local function urlEncode(str)
            local s = tostring(str or "")
            return (string.gsub(s, "([^%w%-_%.~])", function(c)
                return string.format("%%%02X", string.byte(c))
            end))
        end

        local function getPackageName()
            local ok, val = pcall(function()
                return getgenv().CLONE_PACKAGE_NAME or ""
            end)
            if ok and type(val) == "string" and val ~= "" then
                return val
            end
            return DEFAULT_PACKAGE
        end

        local function isDisconnected()
            local okCode, codeVal = pcall(function()
                local c = GuiService:GetErrorCode()
                return c and c.Value or 0
            end)
            if okCode and type(codeVal) == "number" and codeVal ~= 0 then
                return true
            end
            local okMsg, msg = pcall(function()
                return GuiService:GetErrorMessage()
            end)
            if okMsg and type(msg) == "string" and msg ~= "" then
                return true
            end
            local okPrompt, hasPrompt = pcall(function()
                local pg = CoreGui:FindFirstChild("RobloxPromptGui")
                local overlay = pg and pg:FindFirstChild("promptOverlay")
                local err = overlay and overlay:FindFirstChild("ErrorPrompt")
                return err ~= nil and err.Visible ~= false
            end)
            return okPrompt and hasPrompt == true
        end

        local function sendDisconnectAndStop()
            if disconnectReported then return end
            disconnectReported = true
            getgenv()._ICE_CREAM_HB_RUNNING = false
            local pkg = getPackageName()
            local uname = tostring(localPlayer.Name or "")
            local uid = tostring(localPlayer.UserId or "")
            local pid = tostring(game.PlaceId or "")
            local payload = HttpService:JSONEncode({
                packageName = pkg,
                username = uname,
                userId = uid,
                placeId = pid
            })
            local sentOk = false
            if req then
                local ok = pcall(function()
                    req({
                        Url = DISCONNECT_ENDPOINT,
                        Method = "POST",
                        Headers = {
                            ["Content-Type"] = "application/json",
                            ["Connection"] = "close"
                        },
                        Body = payload
                    })
                end)
                if ok then sentOk = true end
            end
            if not sentOk then
                local q = DISCONNECT_ENDPOINT
                    .. "?packageName=" .. urlEncode(pkg)
                    .. "&username=" .. urlEncode(uname)
                    .. "&userId=" .. urlEncode(uid)
                    .. "&placeId=" .. urlEncode(pid)
                pcall(function()
                    if req then req({ Url = q, Method = "GET" })
                    else game:HttpGet(q, true) end
                end)
            end
        end

        local disconnectStreak = 0
        local function confirmDisconnectAndStop()
            if disconnectReported then return end
            task.wait(2)
            if not disconnectReported and isDisconnected() then
                sendDisconnectAndStop()
            end
        end

        pcall(function()
            GuiService.ErrorMessageChanged:Connect(function(msg)
                if type(msg) == "string" and msg ~= "" then
                    task.spawn(confirmDisconnectAndStop)
                end
            end)
        end)
        pcall(function()
            local pg = CoreGui:WaitForChild("RobloxPromptGui", 15)
            local overlay = pg and pg:WaitForChild("promptOverlay", 15)
            if overlay then
                overlay.ChildAdded:Connect(function(child)
                    if child.Name == "ErrorPrompt" then
                        task.spawn(confirmDisconnectAndStop)
                    end
                end)
            end
        end)

        local function sendHeartbeat()
            if isDisconnected() then
                disconnectStreak = disconnectStreak + 1
                if disconnectStreak >= 2 then
                    sendDisconnectAndStop()
                end
                return
            end
            disconnectStreak = 0
            local pkg = getPackageName()
            local uname = tostring(localPlayer.Name or "")
            local uid = tostring(localPlayer.UserId or "")
            local pid = tostring(game.PlaceId or "")
            local jid = tostring(game.JobId or "")

            local payload = HttpService:JSONEncode({
                packageName = pkg,
                username = uname,
                userId = uid,
                placeId = pid,
                jobId = jid
            })

            local sentOk = false
            if req then
                local ok, res = pcall(function()
                    return req({
                        Url = ENDPOINT,
                        Method = "POST",
                        Headers = {
                            ["Content-Type"] = "application/json",
                            ["Connection"] = "close"
                        },
                        Body = payload
                    })
                end)
                if ok and type(res) == "table" then
                    local code = tonumber(res.StatusCode or res.status_code or 200) or 200
                    if code >= 200 and code < 300 then
                        sentOk = true
                    end
                elseif ok then
                    sentOk = true
                end
            end

            if not sentOk then
                local queryUrl = ENDPOINT
                    .. "?packageName=" .. urlEncode(pkg)
                    .. "&username=" .. urlEncode(uname)
                    .. "&userId=" .. urlEncode(uid)
                    .. "&placeId=" .. urlEncode(pid)
                    .. "&jobId=" .. urlEncode(jid)
                local okGet = pcall(function()
                    if req then
                        req({ Url = queryUrl, Method = "GET" })
                    else
                        game:HttpGet(queryUrl, true)
                    end
                end)
                if not okGet then
                    warn("[ice Cream] Heartbeat failed -> " .. ENDPOINT)
                end
            end
        end

        task.spawn(function()
            while getgenv()._ICE_CREAM_HB_RUNNING do
                pcall(sendHeartbeat)
                if not getgenv()._ICE_CREAM_HB_RUNNING then break end
                task.wait(INTERVAL)
            end
        end)
        """.trimIndent() + "\n"
    }

    private fun extractPackageNameFromPath(path: String): String {
        val marker = "/Android/data/"
        val idx = path.indexOf(marker, ignoreCase = true)
        if (idx < 0) return ""
        val after = path.substring(idx + marker.length)
        val pkg = after.substringBefore("/").trim()
        return if (Regex("^[A-Za-z0-9._]+$").matches(pkg)) pkg else ""
    }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    fun buildAllFilesSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
    }

    suspend fun scanFolders(
        context: Context,
        customPaths: List<String>,
        safTreeUris: List<String>
    ): List<AutoexecFolderInfo> = withContext(Dispatchers.IO) {
        val result = mutableListOf<AutoexecFolderInfo>()

        for (executor in KNOWN_EXECUTORS) {
            val foundPath = executor.paths.firstOrNull { File(it).exists() }
            val chosenPath = foundPath ?: executor.paths.first()
            val dir = File(chosenPath)
            val scriptFile = File(dir, SCRIPT_FILE_NAME)
            val customFile = File(dir, CUSTOM_SCRIPT_FILE_NAME)
            result.add(
                AutoexecFolderInfo(
                    executorName = executor.name,
                    path = chosenPath,
                    exists = dir.exists() && dir.isDirectory,
                    scriptInstalled = scriptFile.exists() && scriptFile.length() > 0L,
                    customScriptInstalled = customFile.exists() && customFile.length() > 0L,
                    isCustom = false
                )
            )
        }

        for (customPath in customPaths.distinct()) {
            val dir = File(customPath)
            val scriptFile = File(dir, SCRIPT_FILE_NAME)
            val customFile = File(dir, CUSTOM_SCRIPT_FILE_NAME)
            result.add(
                AutoexecFolderInfo(
                    executorName = "กำหนดเอง",
                    path = customPath,
                    exists = dir.exists() && dir.isDirectory,
                    scriptInstalled = scriptFile.exists() && scriptFile.length() > 0L,
                    customScriptInstalled = customFile.exists() && customFile.length() > 0L,
                    isCustom = true
                )
            )
        }

        for (uriStr in safTreeUris.distinct()) {
            val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: continue
            val exists = checkSafScriptExists(context, uri, SCRIPT_FILE_NAME)
            val customExists = checkSafScriptExists(context, uri, CUSTOM_SCRIPT_FILE_NAME)
            val displayPath = uri.lastPathSegment?.replace("primary:", "/storage/emulated/0/") ?: uriStr
            result.add(
                AutoexecFolderInfo(
                    executorName = "SAF Folder",
                    path = displayPath,
                    exists = true,
                    scriptInstalled = exists,
                    customScriptInstalled = customExists,
                    isCustom = true,
                    safUri = uriStr
                )
            )
        }

        // Discover ANY folder named Autoexecute / Autoexec (case-insensitive) across both
        // /storage/emulated/0/Android/data/<pkg>/... and top-level storage, since parent/package names change often.
        val discoveredPaths = discoverAutoexecPathsByName()
        for (path in discoveredPaths) {
            if (result.any { it.path.equals(path, ignoreCase = true) }) continue
            val scriptExists = fileExistsMaybeRoot(path, SCRIPT_FILE_NAME)
            val customExists = fileExistsMaybeRoot(path, CUSTOM_SCRIPT_FILE_NAME)
            val label = if (path.contains("/Android/data/")) {
                val pkgHint = path.substringAfter("/Android/data/", "").substringBefore("/")
                if (pkgHint.isNotBlank()) "Android/data ($pkgHint)" else "Android/data"
            } else {
                val parentName = File(path).parentFile?.name.orEmpty()
                if (parentName.isNotBlank()) "พบอัตโนมัติ ($parentName)" else "พบอัตโนมัติ"
            }
            result.add(
                AutoexecFolderInfo(
                    executorName = label,
                    path = path,
                    exists = true,
                    scriptInstalled = scriptExists,
                    customScriptInstalled = customExists,
                    isCustom = false
                )
            )
        }

        result
    }

    suspend fun installToAllTargets(
        context: Context,
        customPaths: List<String>,
        safTreeUris: List<String>,
        autoLowGraphics: Boolean = true,
        autoMuteAudio: Boolean = true,
        customUserScript: String = "",
        ultraLowMode: Boolean = false,
        disable3dRender: Boolean = ultraLowMode,
        fpsCapEnabled: Boolean = ultraLowMode,
        fpsCapValue: Int = 15,
        potatoMode: Boolean = ultraLowMode,
        periodicGc: Boolean = ultraLowMode,
        stripTexturesAndClothing: Boolean = ultraLowMode,
        stripWorldLighting: Boolean = ultraLowMode,
        slowHeartbeat: Boolean = true,
        hideCoreGuiAndReassert3d: Boolean = true
    ): AutoexecInstallResult = withContext(Dispatchers.IO) {
        val heartbeatContent = buildHeartbeatLuaScript(
            autoLowGraphics = autoLowGraphics,
            autoMuteAudio = autoMuteAudio,
            ultraLowMode = ultraLowMode,
            disable3dRender = disable3dRender,
            fpsCapEnabled = fpsCapEnabled,
            fpsCapValue = fpsCapValue,
            potatoMode = potatoMode,
            periodicGc = periodicGc,
            stripTexturesAndClothing = stripTexturesAndClothing,
            stripWorldLighting = stripWorldLighting,
            slowHeartbeat = slowHeartbeat,
            hideCoreGuiAndReassert3d = hideCoreGuiAndReassert3d
        )
        val trimmedCustom = customUserScript.trim()
        val targets = scanFolders(context, customPaths, safTreeUris)
        var successCount = 0
        val failed = mutableListOf<String>()

        for (target in targets) {
            if (target.safUri != null) {
                val uri = Uri.parse(target.safUri)
                val ok = writeScriptViaSaf(context, uri, SCRIPT_FILE_NAME, heartbeatContent)
                if (ok) {
                    deleteSafScriptIfExists(context, uri, LEGACY_SCRIPT_FILE_NAME)
                    if (trimmedCustom.isNotEmpty()) {
                        writeScriptViaSaf(context, uri, CUSTOM_SCRIPT_FILE_NAME, "$trimmedCustom\n")
                        deleteSafScriptIfExists(context, uri, LEGACY_CUSTOM_SCRIPT_FILE_NAME)
                    }
                    successCount++
                } else {
                    failed.add(target.path)
                }
            } else if (target.exists || target.isCustom) {
                val pkgHint = extractPackageNameFromPath(target.path)
                val contentForTarget = if (pkgHint.isNotEmpty()) {
                    buildHeartbeatLuaScript(
                        autoLowGraphics = autoLowGraphics,
                        autoMuteAudio = autoMuteAudio,
                        defaultPackageName = pkgHint,
                        ultraLowMode = ultraLowMode,
                        disable3dRender = disable3dRender,
                        fpsCapEnabled = fpsCapEnabled,
                        fpsCapValue = fpsCapValue,
                        potatoMode = potatoMode,
                        periodicGc = periodicGc,
                        stripTexturesAndClothing = stripTexturesAndClothing,
                        stripWorldLighting = stripWorldLighting,
                        slowHeartbeat = slowHeartbeat,
                        hideCoreGuiAndReassert3d = hideCoreGuiAndReassert3d
                    )
                } else {
                    heartbeatContent
                }
                val ok = writeScriptViaFile(target.path, SCRIPT_FILE_NAME, contentForTarget)
                if (ok) {
                    deleteScriptIfExists(target.path, LEGACY_SCRIPT_FILE_NAME)
                    if (trimmedCustom.isNotEmpty()) {
                        writeScriptViaFile(target.path, CUSTOM_SCRIPT_FILE_NAME, "$trimmedCustom\n")
                        deleteScriptIfExists(target.path, LEGACY_CUSTOM_SCRIPT_FILE_NAME)
                    }
                    successCount++
                } else {
                    failed.add(target.path)
                }
            }
        }

        // If no existing executor folder was found yet, create standard folders when storage access is granted
        if (successCount == 0 && targets.none { it.exists || it.safUri != null } && hasAllFilesAccess()) {
            for (executor in KNOWN_EXECUTORS) {
                val path = executor.paths.first()
                if (writeScriptViaFile(path, SCRIPT_FILE_NAME, heartbeatContent)) {
                    deleteScriptIfExists(path, LEGACY_SCRIPT_FILE_NAME)
                    if (trimmedCustom.isNotEmpty()) {
                        writeScriptViaFile(path, CUSTOM_SCRIPT_FILE_NAME, "$trimmedCustom\n")
                        deleteScriptIfExists(path, LEGACY_CUSTOM_SCRIPT_FILE_NAME)
                    }
                    successCount++
                }
            }
        }

        val updated = scanFolders(context, customPaths, safTreeUris)
        AutoexecInstallResult(
            successCount = successCount,
            failedTargets = failed,
            updatedFolders = updated
        )
    }

    /**
     * Fast per-package check for freshly installed clones: once the app has been opened at least
     * once and creates an Autoexecute/Autoexec folder inside Android/data/<packageName>, installs
     * rejoin_heartbeat.txt (and optional custom script .txt) if missing, and removes legacy .lua files.
     */
    suspend fun ensureInstalledForPackage(
        packageName: String,
        autoLowGraphics: Boolean = true,
        autoMuteAudio: Boolean = true,
        customUserScript: String = "",
        ultraLowMode: Boolean = false,
        disable3dRender: Boolean = ultraLowMode,
        fpsCapEnabled: Boolean = ultraLowMode,
        fpsCapValue: Int = 15,
        potatoMode: Boolean = ultraLowMode,
        periodicGc: Boolean = ultraLowMode,
        stripTexturesAndClothing: Boolean = ultraLowMode,
        stripWorldLighting: Boolean = ultraLowMode,
        slowHeartbeat: Boolean = true,
        hideCoreGuiAndReassert3d: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        if (!Regex("^[A-Za-z0-9._]+$").matches(packageName)) return@withContext false

        val found = linkedMapOf<String, String>()
        fun recordPath(raw: String) {
            val normalized = normalizeStoragePath(raw)
            if (normalized.startsWith("/storage/emulated/0/Android/data/$packageName/") &&
                !normalized.contains("..")
            ) {
                found.putIfAbsent(normalized.lowercase(), normalized)
            }
        }

        val probeCmd = listOf(
            "for r in /storage/emulated/0/Android/data/$packageName /data/media/0/Android/data/$packageName; do",
            "  [ -d \"\$r\" ] || continue",
            "  for d in \\",
            "    \"\$r\"/files/gloop/external/Autoexecute \\",
            "    \"\$r\"/files/gloop/external/autoexecute \\",
            "    \"\$r\"/files/gloop/external/Autoexec \\",
            "    \"\$r\"/files/Delta/Autoexecute \\",
            "    \"\$r\"/files/Autoexecute \\",
            "    \"\$r\"/files/Autoexec \\",
            "    \"\$r\"/files/*/Autoexecute \\",
            "    \"\$r\"/files/*/Autoexec",
            "  do",
            "    [ -d \"\$d\" ] && echo \"\$d\"",
            "  done",
            "  [ -d \"\$r/files/gloop/external\" ] && echo \"\$r/files/gloop/external/Autoexecute\"",
            "  find \"\$r\" -maxdepth 6 \\( -iname 'cache' -o -iname 'code_cache' -o -iname 'http' -o -iname 'content' -o -iname 'logs' -o -iname 'ota' -o -iname 'workspace' -o -iname 'scripts' -o -iname 'internals' \\) -prune -o -type d \\( -iname 'autoexecute' -o -iname 'autoexec' \\) -print 2>/dev/null | head -n 20",
            "done 2>/dev/null"
        ).joinToString("\n")

        val res = RootHelper.runSuCommand(probeCmd, timeoutSec = 6L)
        if (res.output.isNotBlank()) {
            res.output.lineSequence().forEach { recordPath(it) }
        }
        if (found.isEmpty()) return@withContext false

        val heartbeatContent = buildHeartbeatLuaScript(
            autoLowGraphics = autoLowGraphics,
            autoMuteAudio = autoMuteAudio,
            defaultPackageName = packageName,
            ultraLowMode = ultraLowMode,
            disable3dRender = disable3dRender,
            fpsCapEnabled = fpsCapEnabled,
            fpsCapValue = fpsCapValue,
            potatoMode = potatoMode,
            periodicGc = periodicGc,
            stripTexturesAndClothing = stripTexturesAndClothing,
            stripWorldLighting = stripWorldLighting,
            slowHeartbeat = slowHeartbeat,
            hideCoreGuiAndReassert3d = hideCoreGuiAndReassert3d
        )
        val trimmedCustom = customUserScript.trim()
        var wroteAny = false

        for (dir in found.values) {
            if (!fileExistsMaybeRoot(dir, SCRIPT_FILE_NAME)) {
                if (writeScriptViaFile(dir, SCRIPT_FILE_NAME, heartbeatContent)) {
                    deleteScriptIfExists(dir, LEGACY_SCRIPT_FILE_NAME)
                    wroteAny = true
                }
            } else {
                deleteScriptIfExists(dir, LEGACY_SCRIPT_FILE_NAME)
            }
            if (trimmedCustom.isNotEmpty() && !fileExistsMaybeRoot(dir, CUSTOM_SCRIPT_FILE_NAME)) {
                if (writeScriptViaFile(dir, CUSTOM_SCRIPT_FILE_NAME, "$trimmedCustom\n")) {
                    deleteScriptIfExists(dir, LEGACY_CUSTOM_SCRIPT_FILE_NAME)
                    wroteAny = true
                }
            }
        }
        wroteAny
    }

    private fun writeScriptViaFile(folderPath: String, fileName: String, content: String): Boolean {
        val directOk = runCatching {
            val dir = File(folderPath)
            if (!dir.exists()) {
                dir.mkdirs()
            }
            if (!dir.exists() || !dir.isDirectory) return@runCatching false
            val targetFile = File(dir, fileName)
            targetFile.writeText(content, Charsets.UTF_8)
            true
        }.getOrDefault(false)
        if (directOk) return true

        // Fallback via Root when targeting /storage/emulated/0/Android/data/...
        return writeScriptViaRoot(folderPath, fileName, content)
    }

    private fun normalizeStoragePath(rawPath: String): String {
        val trimmed = rawPath.trim().trimEnd('/')
        return if (trimmed.startsWith("/data/media/0/")) {
            "/storage/emulated/0/" + trimmed.removePrefix("/data/media/0/")
        } else {
            trimmed
        }
    }

    private fun toDataMediaMirror(path: String): String? {
        return if (path.startsWith("/storage/emulated/0/")) {
            "/data/media/0/" + path.removePrefix("/storage/emulated/0/")
        } else {
            null
        }
    }

    private fun discoverAutoexecPathsByName(): List<String> {
        val found = linkedMapOf<String, String>() // lowercase -> canonical path
        fun recordPath(raw: String) {
            val normalized = normalizeStoragePath(raw)
            if (normalized.startsWith("/storage/emulated/0/") &&
                !normalized.startsWith("/storage/emulated/0/Android/obb/") &&
                !normalized.contains("..")
            ) {
                found.putIfAbsent(normalized.lowercase(), normalized)
            }
        }

        // 1) Fast direct glob probes for known scoped-storage layouts
        val probeCmd = listOf(
            "for r in /storage/emulated/0/Android/data /data/media/0/Android/data; do",
            "  for d in \\",
            "    \"\$r\"/*/files/gloop/external/Autoexecute \\",
            "    \"\$r\"/*/files/gloop/external/autoexecute \\",
            "    \"\$r\"/*/files/gloop/external/Autoexec \\",
            "    \"\$r\"/*/files/gloop/external/autoexec \\",
            "    \"\$r\"/*/files/Delta/Autoexecute \\",
            "    \"\$r\"/*/files/Delta/autoexecute \\",
            "    \"\$r\"/*/files/Delta/Autoexec \\",
            "    \"\$r\"/*/files/Autoexecute \\",
            "    \"\$r\"/*/files/autoexecute \\",
            "    \"\$r\"/*/files/Autoexec \\",
            "    \"\$r\"/*/files/autoexec \\",
            "    \"\$r\"/*/files/*/Autoexecute \\",
            "    \"\$r\"/*/files/*/Autoexec",
            "  do",
            "    [ -d \"\$d\" ] && echo \"\$d\"",
            "  done",
            "  for ext in \"\$r\"/*/files/gloop/external; do",
            "    [ -d \"\$ext\" ] && echo \"\$ext/Autoexecute\"",
            "  done",
            "done 2>/dev/null | head -n 200"
        ).joinToString("\n")

        val fastRes = RootHelper.runSuCommand(probeCmd, timeoutSec = 8L)
        if (fastRes.output.isNotBlank()) {
            fastRes.output.lineSequence().forEach { recordPath(it) }
        }

        // 2) Always search by folder name ('autoexecute' / 'autoexec', case-insensitive) inside Android/data
        //    so renamed parent/package/executor folders are still found (maxdepth 7, cache folders pruned).
        val androidDataFindCmd = "find /storage/emulated/0/Android/data -maxdepth 7 " +
            "\\( -iname 'cache' -o -iname 'code_cache' -o -iname 'http' -o -iname 'content' -o -iname 'logs' -o -iname 'ota' -o -iname 'workspace' -o -iname 'scripts' -o -iname 'internals' -o -iname 'thumbnails' -o -iname 'shaders' -o -iname 'textures' \\) -prune -o " +
            "-type d \\( -iname 'autoexecute' -o -iname 'autoexec' \\) -print 2>/dev/null | head -n 200"
        val androidDataRes = RootHelper.runSuCommand(androidDataFindCmd, timeoutSec = 10L)
        if (androidDataRes.output.isNotBlank()) {
            androidDataRes.output.lineSequence().forEach { recordPath(it) }
        }

        // 3) Also search top-level /storage/emulated/0 (maxdepth 4) by folder name, skipping Android & media folders
        //    so renamed executor folders outside Android/data are found automatically too.
        val externalFindCmd = "find /storage/emulated/0 -maxdepth 4 " +
            "\\( -path '/storage/emulated/0/Android' -o -iname 'DCIM' -o -iname 'Pictures' -o -iname 'Movies' -o -iname 'Music' -o -iname 'Download' -o -iname 'Documents' -o -iname 'Alarms' -o -iname 'Notifications' -o -iname 'Ringtones' -o -iname 'Podcasts' -o -iname 'Audiobooks' -o -iname 'Recordings' -o -iname '.thumbnails' -o -iname 'workspace' -o -iname 'scripts' -o -iname 'internals' \\) -prune -o " +
            "-type d \\( -iname 'autoexecute' -o -iname 'autoexec' \\) -print 2>/dev/null | head -n 100"
        val externalRes = RootHelper.runSuCommand(externalFindCmd, timeoutSec = 8L)
        if (externalRes.output.isNotBlank()) {
            externalRes.output.lineSequence().forEach { recordPath(it) }
        }

        return found.values.toList()
    }

    private fun fileExistsMaybeRoot(folderPath: String, fileName: String): Boolean {
        val direct = runCatching {
            val f = File(folderPath, fileName)
            f.exists() && f.length() > 0L
        }.getOrDefault(false)
        if (direct) return true

        val candidates = listOfNotNull(folderPath, toDataMediaMirror(folderPath))
        for (dir in candidates) {
            val safePath = "$dir/$fileName".replace("'", "'\"'\"'")
            val res = RootHelper.runSuCommand("[ -s '$safePath' ] && echo OK || echo NO", timeoutSec = 4L)
            if (res.output.contains("OK")) return true
        }
        return false
    }

    private fun deleteScriptIfExists(folderPath: String, fileName: String) {
        val directDeleted = runCatching {
            val f = File(folderPath, fileName)
            if (f.exists()) f.delete() else false
        }.getOrDefault(false)
        if (directDeleted) return

        val candidates = listOfNotNull(folderPath, toDataMediaMirror(folderPath))
        for (dir in candidates) {
            val safePath = "$dir/$fileName".replace("'", "'\"'\"'")
            RootHelper.runSuCommand("rm -f '$safePath' 2>/dev/null", timeoutSec = 4L)
        }
    }

    private fun deleteSafScriptIfExists(context: Context, treeUri: Uri, fileName: String) {
        runCatching {
            val cr = context.contentResolver
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            cr.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME
                ),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(1) == fileName) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(0))
                        DocumentsContract.deleteDocument(cr, docUri)
                        break
                    }
                }
            }
        }
    }

    private fun writeScriptViaRoot(folderPath: String, fileName: String, content: String): Boolean {
        val tmpFile = runCatching {
            File.createTempFile("ice_autoexec_", ".txt").apply {
                writeText(content, Charsets.UTF_8)
            }
        }.getOrNull() ?: return false
        return try {
            val qSrc = "'${tmpFile.absolutePath.replace("'", "'\"'\"'")}'"
            val candidates = listOfNotNull(folderPath, toDataMediaMirror(folderPath))
            for (dir in candidates) {
                val qDir = "'${dir.replace("'", "'\"'\"'")}'"
                val qDst = "'${"$dir/$fileName".replace("'", "'\"'\"'")}'"
                val cmd = "mkdir -p $qDir && cp -f $qSrc $qDst && " +
                    "OWNER=\$(stat -c '%u:%g' $qDir 2>/dev/null); " +
                    "if [ -n \"\$OWNER\" ]; then chown \"\$OWNER\" $qDst 2>/dev/null; fi; " +
                    "chmod 664 $qDst"
                val res = RootHelper.runSuCommand(cmd, timeoutSec = 8L)
                if (res.exitCode == 0) return true
            }
            false
        } finally {
            runCatching { tmpFile.delete() }
        }
    }

    private fun checkSafScriptExists(context: Context, treeUri: Uri, fileName: String): Boolean {
        return runCatching {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            context.contentResolver.query(
                childrenUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(0) == fileName) return@runCatching true
                }
            }
            false
        }.getOrDefault(false)
    }

    private fun writeScriptViaSaf(
        context: Context,
        treeUri: Uri,
        fileName: String,
        content: String
    ): Boolean {
        return runCatching {
            val cr = context.contentResolver
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)

            var existingFileUri: Uri? = null
            cr.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME
                ),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(1) == fileName) {
                        val docId = cursor.getString(0)
                        existingFileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        break
                    }
                }
            }

            val fileUri = existingFileUri ?: DocumentsContract.createDocument(
                cr,
                parentDocUri,
                "text/plain",
                fileName
            ) ?: return@runCatching false

            cr.openOutputStream(fileUri, "wt")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return@runCatching false
            true
        }.getOrDefault(false)
    }
}
