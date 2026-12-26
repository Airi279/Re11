export type CloneStatus =
  | 'IN_GAME'
  | 'WAITING'
  | 'NEED_VERIFY'
  | 'DISCONNECTED';

export type CheckMethod = 'heartbeat' | 'process' | 'hybrid';
export type DeviceMode = 'worker' | 'master';
export type WorkerTab = 'rejoin' | 'settings' | 'accounts';
export type MasterTab = 'dashboard' | 'vault' | 'settings';
export type VaultCategory = 'ready' | 'farming' | 'need_verify' | 'invalid';

export interface PreviewClone {
  packageName: string;
  displayLabel: string;
  username: string;
  placeId: string;
  enabled: boolean;
  selectedForBatch: boolean;
  status: CloneStatus;
  lastSignalSec: number | null;
  rejoinCount: number;
  hasCookie: boolean;
  userId?: string;
  cpuPercent?: number;
  ramMb?: number;
}

export interface PreviewLog {
  id: number;
  time: string;
  source: string;
  message: string;
  isError?: boolean;
}

export interface PreviewFolder {
  executorName: string;
  path: string;
  txtInstalled: boolean;
  customTxtInstalled: boolean;
  legacyRemoved: boolean;
}

export interface PreviewVaultItem {
  id: string;
  username: string;
  category: VaultCategory;
  assignedDevice?: string;
  placeId: string;
}

export const INITIAL_CLONES: PreviewClone[] = [
  {
    packageName: 'com.roblox.clien1',
    displayLabel: 'Clone #1',
    username: 'SundaeFarm01',
    placeId: '2753915549',
    enabled: true,
    selectedForBatch: true,
    status: 'IN_GAME',
    lastSignalSec: 3,
    rejoinCount: 0,
    hasCookie: true,
    userId: '4459551102',
    cpuPercent: 43.7,
    ramMb: 487,
  },
  {
    packageName: 'com.roblox.clien2',
    displayLabel: 'Clone #2',
    username: 'WaffleAlt02',
    placeId: '2753915549',
    enabled: true,
    selectedForBatch: true,
    status: 'WAITING',
    lastSignalSec: 22,
    rejoinCount: 1,
    hasCookie: true,
    userId: '6050739717',
    cpuPercent: 36.0,
    ramMb: 554,
  },
  {
    packageName: 'com.roblox.clien3',
    displayLabel: 'Clone #3',
    username: 'CaramelAlt03',
    placeId: '2753915549',
    enabled: true,
    selectedForBatch: false,
    status: 'DISCONNECTED',
    lastSignalSec: 118,
    rejoinCount: 2,
    hasCookie: true,
    userId: '9267302448',
    cpuPercent: 0,
    ramMb: 0,
  },
];

export const INITIAL_FOLDERS: PreviewFolder[] = [
  {
    executorName: 'Delta',
    path: '/storage/emulated/0/Delta/Autoexecute',
    txtInstalled: true,
    customTxtInstalled: true,
    legacyRemoved: true,
  },
  {
    executorName: 'Android/data (com.roblox.clien1)',
    path: '/storage/emulated/0/Android/data/com.roblox.clien1/files/gloop/external/Autoexecute',
    txtInstalled: true,
    customTxtInstalled: false,
    legacyRemoved: true,
  },
  {
    executorName: 'Android/data (com.roblox.clien2)',
    path: '/storage/emulated/0/Android/data/com.roblox.clien2/files/gloop/external/Autoexecute',
    txtInstalled: true,
    customTxtInstalled: false,
    legacyRemoved: true,
  },
];

export const INITIAL_VAULT: PreviewVaultItem[] = [
  { id: 'v1', username: 'SundaeFarm01', category: 'farming', assignedDevice: 'Cloud-01', placeId: '2753915549' },
  { id: 'v2', username: 'WaffleAlt09', category: 'ready', placeId: '2753915549' },
  { id: 'v3', username: 'CocoaSpare12', category: 'ready', placeId: '2753915549' },
  { id: 'v4', username: 'ChocoCheck04', category: 'need_verify', placeId: '2753915549' },
];

export function buildPreviewScript(
  autoLowGraphics: boolean,
  autoMuteAudio: boolean,
  defaultPackage = 'com.roblox.clien1'
): string {
  const optLines: string[] = [];
  if (autoLowGraphics || autoMuteAudio) {
    optLines.push('-- ice Cream Auto Optimizer');
    optLines.push('pcall(function()');
    optLines.push('    local ugs = UserSettings():GetService("UserGameSettings")');
    if (autoLowGraphics) {
      optLines.push('    ugs.SavedQualityLevel = Enum.SavedQualitySetting.QualityLevel1');
      optLines.push('    settings().Rendering.QualityLevel = Enum.QualityLevel.Level01');
      optLines.push('    game:GetService("Lighting").GlobalShadows = false');
    }
    if (autoMuteAudio) {
      optLines.push('    ugs.MasterVolume = 0');
    }
    optLines.push('end)');
  }

  return `-- ice Cream - Local Heartbeat & Auto Optimizer Script (Port 8080)
-- 100% Local Loopback (127.0.0.1) | Saved as .txt for Delta Autoexecute
if getgenv()._ICE_CREAM_HB_RUNNING then return end
getgenv()._ICE_CREAM_HB_RUNNING = true

local DEFAULT_PACKAGE = "${defaultPackage}"

local function clone_gate()
    repeat task.wait(0.5) until game:IsLoaded()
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
${optLines.join('\n')}

local ENDPOINT = "http://127.0.0.1:8080/heartbeat"
local INTERVAL = 5

local function urlEncode(str)
    return (string.gsub(tostring(str or ""), "([^%w%-_%.~])", function(c)
        return string.format("%%%02X", string.byte(c))
    end))
end

local function getPackageName()
    local ok, val = pcall(function() return getgenv().CLONE_PACKAGE_NAME or "" end)
    if ok and type(val) == "string" and val ~= "" then return val end
    return DEFAULT_PACKAGE
end

local function sendHeartbeat()
    local pkg = getPackageName()
    local uname = tostring(localPlayer.Name or "")
    local uid = tostring(localPlayer.UserId or "")
    local pid = tostring(game.PlaceId or "")
    local jid = tostring(game.JobId or "")

    local payload = HttpService:JSONEncode({
        packageName = pkg, username = uname,
        userId = uid, placeId = pid, jobId = jid
    })

    local sentOk = false
    if req then
        local ok, res = pcall(function()
            return req({
                Url = ENDPOINT, Method = "POST",
                Headers = {
                    ["Content-Type"] = "application/json",
                    ["Connection"] = "close"
                },
                Body = payload
            })
        end)
        if ok and type(res) == "table" then
            local code = tonumber(res.StatusCode or res.status_code or 200) or 200
            if code >= 200 and code < 300 then sentOk = true end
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
        pcall(function()
            if req then req({ Url = queryUrl, Method = "GET" })
            else game:HttpGet(queryUrl, true) end
        end)
    end
end

task.spawn(function()
    while getgenv()._ICE_CREAM_HB_RUNNING do
        pcall(sendHeartbeat)
        task.wait(INTERVAL)
    end
end)
`;
}

export function formatTimeNow(): string {
  return new Date().toLocaleTimeString('th-TH', {
    hour12: false,
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  });
}
