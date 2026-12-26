/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import { useEffect, useMemo, useState } from 'react';
import {
  ArrowLeft,
  ClipboardPaste,
  Cloud,
  CloudUpload,
  Code2,
  Copy,
  Delete,
  Download,
  Eye,
  FolderCog,
  FolderOpen,
  Keyboard,
  Layers,
  LayoutGrid,
  LogOut,
  Monitor,
  MoreVertical,
  Package,
  Play,
  Plus,
  Radar,
  Radio,
  RefreshCw,
  Rocket,
  Save,
  Send,
  Server,
  Settings,
  ShieldCheck,
  Sliders,
  Square,
  Timer,
  Trash2,
  UserCog,
  Wifi,
  X,
} from 'lucide-react';
import { ChocolateHeader } from './preview/ChocolateHeader';
import { FloatingStatusOverlayPreview } from './preview/FloatingStatusOverlayPreview';
import {
  INITIAL_CLONES,
  INITIAL_FOLDERS,
  INITIAL_VAULT,
  buildPreviewScript,
  formatTimeNow,
  type CheckMethod,
  type CloneStatus,
  type DeviceMode,
  type MasterTab,
  type PreviewClone,
  type PreviewLog,
  type PreviewVaultItem,
  type VaultCategory,
  type WorkerTab,
} from './preview/IceCreamData';
import { ScriptPreviewModal } from './preview/ScriptPreviewModal';
import { SundaeNavBar, type NavBarItem } from './preview/SundaeNavBar';
import { VaultCookieView } from './preview/VaultCookieView';

const STATUS_META: Record<
  CloneStatus,
  { label: string; color: string; bg: string }
> = {
  IN_GAME: { label: 'In game', color: '#4ADE80', bg: '#173624' },
  WAITING: { label: 'Launching / Waiting', color: '#FACC15', bg: '#3D310E' },
  NEED_VERIFY: { label: 'ติดยืนยันตัวตน', color: '#FB7185', bg: '#401A21' },
  DISCONNECTED: { label: 'Disconnected', color: '#FB7185', bg: '#401A21' },
};

const WORKER_NAV: NavBarItem[] = [
  { id: 'rejoin', label: 'รีจอย', icon: RefreshCw },
  { id: 'settings', label: 'ตั้งค่า', icon: Settings },
  { id: 'accounts', label: 'จัดการบัญชี', icon: UserCog },
];

const MASTER_NAV: NavBarItem[] = [
  { id: 'dashboard', label: 'ภาพรวมคลาวด์', icon: Cloud },
  { id: 'vault', label: 'คลังคุกกี้', icon: Package },
  { id: 'settings', label: 'ตั้งค่ารีโมต', icon: Sliders },
];

function ToggleSwitch({
  checked,
  onChange,
}: {
  checked: boolean;
  onChange: (next: boolean) => void;
}) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      onClick={() => onChange(!checked)}
      className={`w-[50px] h-[28px] rounded-full p-[3px] shrink-0 transition-colors cursor-pointer flex items-center ${
        checked ? 'bg-[#4ADE80] justify-end' : 'bg-[#362017] border border-[#C68B59]/40 justify-start'
      }`}
    >
      <span
        className={`w-[22px] h-[22px] rounded-full transition-colors ${
          checked ? 'bg-[#160D09]' : 'bg-[#A68974]'
        }`}
      />
    </button>
  );
}

function SundaeCard({
  children,
  borderColor = 'rgba(198,139,89,0.35)',
  className = '',
}: {
  children: React.ReactNode;
  borderColor?: string;
  className?: string;
}) {
  return (
    <div
      className={`w-full rounded-[20px] bg-[#2A1811] p-4 flex flex-col gap-3 ${className}`}
      style={{
        border: `1px solid ${borderColor}`,
        boxShadow: '0 6px 18px rgba(0,0,0,0.52)',
      }}
    >
      {children}
    </div>
  );
}

function SliderRow({
  label,
  value,
  min,
  max,
  hint,
  onChange,
}: {
  label: string;
  value: number;
  min: number;
  max: number;
  hint?: string;
  onChange: (v: number) => void;
}) {
  return (
    <div className="space-y-1.5">
      <div className="flex items-center justify-between gap-2">
        <div className="min-w-0">
          <div className="text-[13px] font-medium text-[#FFF8E7] truncate">{label}</div>
          {hint && <div className="text-[11px] text-[#A68974]">{hint}</div>}
        </div>
        <div className="h-[38px] px-2.5 rounded-xl bg-[#160D09] border border-[#C68B59]/40 flex items-center gap-1 shrink-0">
          <input
            type="number"
            min={min}
            max={max}
            value={value}
            onChange={(e) => {
              const n = Number(e.target.value);
              if (!Number.isNaN(n)) onChange(Math.min(max, Math.max(min, n)));
            }}
            className="w-10 bg-transparent text-right font-mono text-[13px] text-[#4ADE80] focus:outline-none tabular-nums"
          />
          <span className="text-[11px] text-[#A68974]">วิ</span>
        </div>
      </div>
      <input
        type="range"
        min={min}
        max={max}
        value={value}
        onChange={(e) => onChange(Number(e.target.value))}
        className="w-full accent-[#4ADE80] cursor-pointer"
      />
    </div>
  );
}

export default function App() {
  const [deviceMode, setDeviceMode] = useState<DeviceMode>('worker');
  const [workerTab, setWorkerTab] = useState<WorkerTab>('rejoin');
  const [masterTab, setMasterTab] = useState<MasterTab>('dashboard');
  const [accountsSection, setAccountsSection] = useState<'clones' | 'cookie' | 'vault'>('clones');

  const [isWatchdogRunning, setIsWatchdogRunning] = useState(true);
  const [isOpenOnlyRunning, setIsOpenOnlyRunning] = useState(false);
  const [isServerRunning, setIsServerRunning] = useState(true);
  const [isRooted, setIsRooted] = useState(true);
  const [checkMethod, setCheckMethod] = useState<CheckMethod>('hybrid');
  const [checkInterval, setCheckInterval] = useState(10);
  const [disconnectTimeout, setDisconnectTimeout] = useState(90);
  const [launchDelay, setLaunchDelay] = useState(5);
  const [enableOverlay, setEnableOverlay] = useState(true);
  const [ultraLowMode, setUltraLowMode] = useState(true);
  const [optDisable3d, setOptDisable3d] = useState(true);
  const [optFpsCapEnabled, setOptFpsCapEnabled] = useState(true);
  const [optFpsCapValue, setOptFpsCapValue] = useState(15);
  const [fpsCapDraft, setFpsCapDraft] = useState('15');
  const [optPotatoMode, setOptPotatoMode] = useState(true);
  const [optPeriodicGc, setOptPeriodicGc] = useState(true);
  const [optStripTextures, setOptStripTextures] = useState(true);
  const [optStripWorld, setOptStripWorld] = useState(true);
  const [optClearCache, setOptClearCache] = useState(true);
  const [optDisableAnimations, setOptDisableAnimations] = useState(true);
  const [optScaleDisplay, setOptScaleDisplay] = useState(false);
  const [optDisplayDpi, setOptDisplayDpi] = useState(400);
  const [optDisableOverlayPulse, setOptDisableOverlayPulse] = useState(true);
  const [optSlowOverlayStats, setOptSlowOverlayStats] = useState(true);
  const [optSlowHeartbeat, setOptSlowHeartbeat] = useState(true);
  const [optLockRefreshRate, setOptLockRefreshRate] = useState(true);
  const [optHideCoreGui, setOptHideCoreGui] = useState(true);
  const [optLightWatchdog, setOptLightWatchdog] = useState(true);
  const [autoTileWindows, setAutoTileWindows] = useState(true);
  const [autoLowGraphics, setAutoLowGraphics] = useState(true);
  const [autoMuteAudio, setAutoMuteAudio] = useState(true);
  const [showStartPicker, setShowStartPicker] = useState(false);
  const [selectedStartPkgs, setSelectedStartPkgs] = useState<string[]>([]);
  const [loggingOutPkgs, setLoggingOutPkgs] = useState<Record<string, boolean>>({});
  const [followMaster, setFollowMaster] = useState(false);
  const [autoSendOnRequest, setAutoSendOnRequest] = useState(true);
  const [syncPasscode, setSyncPasscode] = useState('myfarm_2026');
  const [deviceName, setDeviceName] = useState('Cloud-01');
  const [savedPasscode, setSavedPasscode] = useState('myfarm_2026');
  const [savedDeviceName, setSavedDeviceName] = useState('Cloud-01');
  const [defaultPlaceId, setDefaultPlaceId] = useState('2753915549');
  const [defaultVipLink, setDefaultVipLink] = useState('');
  const [customScript, setCustomScript] = useState('');
  const [savedCustomScript, setSavedCustomScript] = useState('');

  const [clones, setClones] = useState<PreviewClone[]>(INITIAL_CLONES);
  const [vaultEntries, setVaultEntries] = useState<PreviewVaultItem[]>(INITIAL_VAULT);
  const [logs, setLogs] = useState<PreviewLog[]>([
    {
      id: 3,
      time: formatTimeNow(),
      source: 'com.roblox.clien1',
      message: 'รับสัญญาณ Heartbeat สำเร็จ (SundaeFarm01 • เข้าเกมแล้ว)',
    },
    {
      id: 2,
      time: formatTimeNow(),
      source: 'AUTOEXEC',
      message: 'ติดตั้ง rejoin_heartbeat.txt และลบไฟล์ .lua เก่าแล้ว 3 โฟลเดอร์',
    },
    {
      id: 1,
      time: formatTimeNow(),
      source: 'SERVER',
      message: 'Local HTTP Server เปิดทำงานที่ 127.0.0.1:8080 (POST + GET)',
    },
  ]);
  const [showScriptModal, setShowScriptModal] = useState(false);
  const [showOverlayBar, setShowOverlayBar] = useState(true);
  const [pendingLogoutAll, setPendingLogoutAll] = useState<'all' | 'worker' | null>(null);
  const [toast, setToast] = useState<string | null>(null);
  const [activeClock, setActiveClock] = useState(formatTimeNow());

  useEffect(() => {
    if (!isWatchdogRunning) return;
    const timer = window.setInterval(() => {
      setActiveClock(formatTimeNow());
      setClones((prev) =>
        prev.map((c) => ({
          ...c,
          lastSignalSec:
            c.status === 'IN_GAME'
              ? c.lastSignalSec !== null
                ? (c.lastSignalSec % 5) + 1
                : 1
              : c.lastSignalSec !== null
                ? c.lastSignalSec + 1
                : null,
        }))
      );
    }, 1000);
    return () => window.clearInterval(timer);
  }, [isWatchdogRunning]);

  const showToast = (msg: string) => {
    setToast(msg);
    window.setTimeout(() => setToast(null), 2600);
  };

  const addLog = (source: string, message: string, isError = false) => {
    setLogs((prev) => [
      { id: Date.now() + Math.random(), time: formatTimeNow(), source, message, isError },
      ...prev.slice(0, 19),
    ]);
  };

  const enabledClones = clones.filter((c) => c.enabled);
  const inGameCount = enabledClones.filter((c) => c.status === 'IN_GAME').length;
  const waitingCount = enabledClones.filter((c) => c.status === 'WAITING').length;
  const disconnectedCount = enabledClones.filter(
    (c) => c.status === 'DISCONNECTED' || c.status === 'NEED_VERIFY'
  ).length;
  const freeSlots = Math.max(0, enabledClones.length - inGameCount - waitingCount);
  const readyEntries = vaultEntries.filter((e) => e.category === 'ready');
  const farmingEntries = vaultEntries.filter((e) => e.category === 'farming');
  const verifyEntries = vaultEntries.filter((e) => e.category === 'need_verify');
  const invalidEntries = vaultEntries.filter((e) => e.category === 'invalid');
  const isSyncConfigured = savedPasscode.trim().length >= 3;
  const hasSyncChanges =
    syncPasscode !== savedPasscode || deviceName !== savedDeviceName;

  const previewCode = useMemo(
    () => buildPreviewScript(autoLowGraphics, autoMuteAudio, 'com.roblox.clien1'),
    [autoLowGraphics, autoMuteAudio]
  );

  const handleToggleWatchdog = () => {
    if (isWatchdogRunning) {
      setIsWatchdogRunning(false);
      setIsOpenOnlyRunning(false);
      setIsServerRunning(false);
      setShowOverlayBar(false);
      addLog('WATCHDOG', 'หยุดระบบเฝ้าดู Ice Cream แล้ว');
      return;
    }
    if (enabledClones.length === 0) {
      showToast('ยังไม่มีตัวโคลนที่เปิดใช้งาน');
      return;
    }
    setSelectedStartPkgs(enabledClones.map((c) => c.packageName));
    setShowStartPicker(true);
  };

  const handleToggleOpenAllNoRejoin = () => {
    if (isOpenOnlyRunning) {
      setIsOpenOnlyRunning(false);
      setIsWatchdogRunning(false);
      setIsServerRunning(false);
      setShowOverlayBar(false);
      setClones((prev) =>
        prev.map((c) =>
          c.enabled ? { ...c, status: 'DISCONNECTED', lastSignalSec: null } : c
        )
      );
      addLog('SYSTEM', 'สั่งปิดทุกจอแล้ว');
      showToast('สั่งปิดทุกจอแล้ว');
      return;
    }
    if (enabledClones.length === 0) {
      showToast('ยังไม่มีตัวโคลนที่เปิดใช้งาน');
      return;
    }
    setIsWatchdogRunning(false);
    setIsOpenOnlyRunning(true);
    setIsServerRunning(true);
    if (enableOverlay) setShowOverlayBar(true);
    setClones((prev) =>
      prev.map((c) =>
        c.enabled ? { ...c, status: 'WAITING', lastSignalSec: 0 } : c
      )
    );
    addLog('SYSTEM', `เปิดจออย่างเดียว ${enabledClones.length} จอ (ไม่รีจอยอัตโนมัติ)`);
    showToast(`กำลังเปิด ${enabledClones.length} จอ (ไม่รีจอยอัตโนมัติ)...`);
  };

  const handleConfirmStartSelected = () => {
    if (selectedStartPkgs.length === 0) {
      showToast('กรุณาเลือกอย่างน้อย 1 จอที่จะเปิด');
      return;
    }
    setShowStartPicker(false);
    setIsOpenOnlyRunning(false);
    setIsWatchdogRunning(true);
    setIsServerRunning(true);
    if (enableOverlay) setShowOverlayBar(true);
    addLog('WATCHDOG', `เริ่มเฝ้าดูตัวโคลนที่เลือก ${selectedStartPkgs.length}/${enabledClones.length} จอ`);
    if (autoTileWindows) {
      addLog('TILE', `จัดขนาดและเรียงหน้าต่างอัตโนมัติแล้ว ${selectedStartPkgs.length} จอ`);
      showToast(`เริ่มเปิดและจัดเรียงหน้าต่างแล้ว ${selectedStartPkgs.length} จอ`);
    } else {
      showToast(`เริ่มเปิดที่เลือกแล้ว ${selectedStartPkgs.length} จอ`);
    }
  };

  const [logsExpanded, setLogsExpanded] = useState(false);
  const [useVirtualDisplays, setUseVirtualDisplays] = useState(false);
  const [vdResolution, setVdResolution] = useState<'match_tile' | '640x360' | '480x270' | '320x180'>('640x360');
  const [showApkInstaller, setShowApkInstaller] = useState(false);
  const [apkUrlInput, setApkUrlInput] = useState('');
  const [apkStopAndRescan, setApkStopAndRescan] = useState(true);
  const [apkUninstallFirst, setApkUninstallFirst] = useState(false);
  const [apkStatusText, setApkStatusText] = useState<string | null>(null);
  const [viewingPkg, setViewingPkg] = useState<string | null>(null);
  const [viewerTap, setViewerTap] = useState<{ x: number; y: number } | null>(null);
  const [viewerLastTapNorm, setViewerLastTapNorm] = useState<{ x: number; y: number } | null>(null);
  const [viewerTextOpen, setViewerTextOpen] = useState(true);
  const [viewerText, setViewerText] = useState('');
  const [viewerSendStatus, setViewerSendStatus] = useState<string | null>(null);
  const [viewerLastSentText, setViewerLastSentText] = useState<string | null>(null);
  const [viewerPendingAutoPaste, setViewerPendingAutoPaste] = useState<string | null>(null);
  const [viewerSyncAll, setViewerSyncAll] = useState(false);
  const [viewerHideKeyboard, setViewerHideKeyboard] = useState(true);

  const vdResolutionOptions = [
    { key: 'match_tile', label: 'เท่าเรียงจอ', hint: 'พอดีช่อง' },
    { key: '640x360', label: '640×360', hint: 'มาตรฐาน' },
    { key: '480x270', label: '480×270', hint: 'ประหยัด' },
    { key: '320x180', label: '320×180', hint: 'ต่ำสุด' },
  ] as const;
  const activeVdLabel =
    vdResolutionOptions.find((o) => o.key === vdResolution)?.label ?? '640×360';

  const handleStopOne = (pkg: string) => {
    setClones((prev) =>
      prev.map((c) =>
        c.packageName === pkg
          ? { ...c, status: 'DISCONNECTED', lastSignalSec: null, cpuPercent: 0, ramMb: 0 }
          : c
      )
    );
    addLog(pkg, 'สั่งหยุดจอนี้แล้ว (ไม่เปิดซ้ำจนกว่าจะกด Start/Rejoin)');
    showToast(`หยุด ${pkg} แล้ว`);
  };

  const handleRejoinOne = (pkg: string) => {
    setClones((prev) =>
      prev.map((c) =>
        c.packageName === pkg
          ? { ...c, status: 'WAITING', lastSignalSec: 0, rejoinCount: c.rejoinCount + 1 }
          : c
      )
    );
    addLog(pkg, 'กำลัง Rejoin เข้าเกมใหม่');
    showToast(`กำลังเปิด ${pkg} ใหม่...`);
  };

  const handleAddVaultBulk = (raw: string) => {
    const lines = raw
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter(Boolean);
    if (lines.length === 0) return;
    const added: PreviewVaultItem[] = lines.map((line, i) => {
      const name = line.includes(':') ? line.split(':')[0].trim() : `ID-${Date.now().toString().slice(-4)}${i}`;
      return {
        id: `v_${Date.now()}_${i}`,
        username: name || `Account_${i + 1}`,
        category: 'ready',
        placeId: defaultPlaceId || '2753915549',
      };
    });
    setVaultEntries((prev) => [...added, ...prev]);
    showToast(`เพิ่ม ${added.length} ไอดีเข้าหมวด 'พร้อมใช้งาน' แล้ว`);
  };

  const handleLogoutAll = (scopeLabel: string) => {
    const count = enabledClones.length;
    setClones((prev) =>
      prev.map((c) => (c.enabled ? { ...c, status: 'DISCONNECTED', lastSignalSec: null } : c))
    );
    setVaultEntries((prev) =>
      prev.map((e) => (e.category === 'farming' ? { ...e, category: 'ready' } : e))
    );
    setPendingLogoutAll(null);
    addLog('REMOTE', `สั่งออกจากระบบทั้งหมด -> ${scopeLabel} (คืนจอว่าง ${count} จอ)`);
    showToast(`ออกจากระบบทั้งหมด (${count} จอ) และย้ายกลับพร้อมใช้แล้ว`);
  };

  const headerConfig =
    deviceMode === 'master'
      ? masterTab === 'dashboard'
        ? { title: 'ภาพรวมคลาวด์', subtitle: 'Master • คุมฟาร์มระยะไกล', display: false }
        : masterTab === 'vault'
          ? { title: 'คลังคุกกี้', subtitle: 'จัดการ 4 หมวด • id:pass:cookie', display: false }
          : { title: 'ตั้งค่ารีโมต', subtitle: 'ซิงก์ห้องส่วนตัว • ส่งการตั้งค่าไปคลาวด์', display: false }
      : workerTab === 'rejoin'
        ? {
            title: 'Ice Cream',
            subtitle: `ทั้งหมด ${enabledClones.length} • ทำงาน ${inGameCount + waitingCount} • หยุด ${disconnectedCount}`,
            display: false,
          }
        : workerTab === 'settings'
          ? { title: 'ตั้งค่า & Autoexec', subtitle: 'Cloud Worker • เลขแมพ & สคริปต์', display: false }
          : { title: 'จัดการบัญชี', subtitle: 'Cloud Worker • แอปโคลน & คุกกี้', display: false };

  return (
    <div className="min-h-screen w-full bg-[#120A07] flex items-center justify-center sm:py-4">
      {/* Exact Full-Bleed Dark Chocolate Gradient Canvas (#160D09 -> #22130D -> #2A1811) */}
      <div
        className="relative w-full max-w-[430px] h-[100dvh] sm:h-[880px] sm:max-h-[94dvh] sm:rounded-[32px] sm:border sm:border-[#C68B59]/25 overflow-hidden flex flex-col"
        style={{
          background:
            'linear-gradient(180deg, #160D09 0%, #22130D 52%, rgba(42,24,17,0.92) 100%)',
          boxShadow: '0 24px 80px rgba(0,0,0,0.8)',
        }}
      >
        <div className="flex-1 overflow-y-auto pb-[106px]">
          <ChocolateHeader
            title={headerConfig.title}
            subtitle={headerConfig.subtitle}
            deviceMode={deviceMode}
            onChangeMode={setDeviceMode}
            useDisplayFont={headerConfig.display}
          />

          {/* ==================== WORKER: REJOIN (SESSIONS GRID) ==================== */}
          {deviceMode === 'worker' && workerTab === 'rejoin' && (
            <div className="px-3 space-y-2.5">
              {/* System Summary Banner */}
              <div className="pt-1.5">
                <SundaeCard>
                  <div className="space-y-1 font-mono text-[11px]">
                    <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
                      <span className="text-[#D7C0AE]">
                        ทั้งหมด <b className="text-[#FFF8E7]">{enabledClones.length}</b>
                      </span>
                      <span className="text-[#D7C0AE]">
                        ทำงาน <b className="text-[#4ADE80]">{inGameCount + waitingCount}</b>
                      </span>
                      <span className="text-[#D7C0AE]">
                        หยุด{' '}
                        <b style={{ color: disconnectedCount > 0 ? '#FB7185' : '#D7C0AE' }}>
                          {disconnectedCount}
                        </b>
                      </span>
                      <span className="text-[#D7C0AE]">
                        CPU <b className="text-[#E09145]">66.7%</b>
                      </span>
                      <span className="text-[#D7C0AE]">
                        Cores <b className="text-[#A68974]">0-7</b>
                      </span>
                    </div>
                    <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
                      <span className="text-[#D7C0AE]">
                        RAM <b className="text-[#E09145]">76.4%</b>
                      </span>
                      <span className="text-[#D7C0AE]">
                        ว่าง <b className="text-[#FFF8E7]">965 MB</b>
                      </span>
                      <span className="text-[#D7C0AE]">
                        อุณหภูมิ <b className="text-[#A68974]">34.0 °C</b>
                      </span>
                    </div>
                  </div>

                  {/* Server & Root chips + Refresh */}
                  <div className="flex items-center gap-2">
                    <div
                      className="flex-1 min-w-0 rounded-[10px] px-2 py-1.5 flex items-center gap-1.5"
                      style={{
                        backgroundColor: isServerRunning ? '#173624' : '#401A21',
                        border: `1px solid ${isServerRunning ? 'rgba(74,222,128,0.4)' : 'rgba(251,113,133,0.4)'}`,
                      }}
                    >
                      <Server
                        className="w-3.5 h-3.5 shrink-0"
                        style={{ color: isServerRunning ? '#4ADE80' : '#FB7185' }}
                      />
                      <span
                        className="text-[11px] font-bold truncate"
                        style={{ color: isServerRunning ? '#4ADE80' : '#FB7185' }}
                      >
                        {isServerRunning ? 'เปิดทำงาน' : 'ปิดอยู่'}
                      </span>
                    </div>
                    <div
                      className="flex-1 min-w-0 rounded-[10px] px-2 py-1.5 flex items-center gap-1.5"
                      style={{
                        backgroundColor: isRooted ? '#173624' : '#3D310E',
                        border: `1px solid ${isRooted ? 'rgba(74,222,128,0.4)' : 'rgba(250,204,21,0.4)'}`,
                      }}
                    >
                      <ShieldCheck
                        className="w-3.5 h-3.5 shrink-0"
                        style={{ color: isRooted ? '#4ADE80' : '#FACC15' }}
                      />
                      <span
                        className="text-[11px] font-bold truncate"
                        style={{ color: isRooted ? '#4ADE80' : '#FACC15' }}
                      >
                        {isRooted ? 'Rooted' : 'Non-Root'}
                      </span>
                    </div>
                    <button
                      type="button"
                      onClick={() => {
                        setIsRooted(true);
                        showToast('อัปเดตสถานะ CPU / RAM / อุณหภูมิแล้ว');
                      }}
                      className="w-8 h-8 rounded-full flex items-center justify-center text-[#E09145] hover:bg-[#362017] shrink-0 cursor-pointer"
                      aria-label="รีเฟรชสถานะ"
                    >
                      <RefreshCw className="w-4 h-4" />
                    </button>
                  </div>

                  {isWatchdogRunning && (
                    <div className="rounded-[10px] bg-[#160D09]/65 border border-[#4ADE80]/35 px-2.5 py-1.5 flex items-center gap-2">
                      <Wifi className="w-3.5 h-3.5 text-[#4ADE80] shrink-0" />
                      <span className="text-[11px] text-[#FFF8E7] truncate flex-1">
                        กำลังเฝ้าดูตัวโคลน ({checkMethod.toUpperCase()})...
                      </span>
                      <span className="text-[10.5px] font-mono text-[#4ADE80] tabular-nums shrink-0">
                        {activeClock}
                      </span>
                    </div>
                  )}
                </SundaeCard>
              </div>

              {/* Compact Pill Toolbar Row */}
              <div className="flex items-center gap-1.5 overflow-x-auto pb-0.5">
                <button
                  type="button"
                  onClick={handleToggleWatchdog}
                  className="h-[36px] px-3 rounded-full text-[11.5px] font-bold flex items-center gap-1 shrink-0 cursor-pointer"
                  style={{
                    backgroundColor: isWatchdogRunning ? '#FB7185' : '#E09145',
                    color: isWatchdogRunning ? '#FFFFFF' : '#160D09',
                  }}
                >
                  {isWatchdogRunning ? (
                    <>
                      <Square className="w-3.5 h-3.5 fill-current" />
                      <span>Stop เฝ้าดู</span>
                    </>
                  ) : (
                    <>
                      <Play className="w-3.5 h-3.5 fill-current" />
                      <span>Start</span>
                    </>
                  )}
                </button>
                <button
                  type="button"
                  onClick={handleToggleOpenAllNoRejoin}
                  className={`h-[36px] px-3 rounded-full text-[11.5px] font-bold flex items-center gap-1 shrink-0 cursor-pointer border ${
                    isOpenOnlyRunning
                      ? 'bg-[#FB7185] border-transparent text-white'
                      : 'bg-[#362017] border-[#4ADE80]/50 text-[#4ADE80] hover:bg-[#43291E]'
                  }`}
                >
                  {isOpenOnlyRunning ? (
                    <>
                      <Square className="w-3.5 h-3.5 fill-current" />
                      <span>ปิดทุกจอ</span>
                    </>
                  ) : (
                    <>
                      <Eye className="w-3.5 h-3.5" />
                      <span>เปิดจอ (ไม่รีจอย)</span>
                    </>
                  )}
                </button>
                <button
                  type="button"
                  onClick={() => {
                    const next = !useVirtualDisplays;
                    setUseVirtualDisplays(next);
                    showToast(
                      next
                        ? 'เปิดโหมด Virtual Display แล้ว (กดที่ภาพพรีวิวเพื่อควบคุมจอ)'
                        : 'สลับกลับโหมดหน้าต่างลอยแล้ว'
                    );
                  }}
                  className={`h-[36px] px-3 rounded-full border text-[11.5px] font-bold flex items-center gap-1 shrink-0 cursor-pointer ${
                    useVirtualDisplays
                      ? 'bg-[#173624] border-[#4ADE80]/50 text-[#4ADE80]'
                      : 'bg-[#362017] border-[#C68B59]/35 text-[#D7C0AE]'
                  }`}
                >
                  <Monitor className="w-3.5 h-3.5" />
                  <span>{useVirtualDisplays ? 'Virtual: ON' : 'Virtual: OFF'}</span>
                </button>
                <button
                  type="button"
                  onClick={() => setWorkerTab('settings')}
                  className="h-[36px] px-3 rounded-full bg-[#362017] border border-[#C68B59]/35 text-[#FFF8E7] text-[11.5px] font-bold flex items-center gap-1 shrink-0 cursor-pointer hover:bg-[#43291E]"
                >
                  <Settings className="w-3.5 h-3.5" />
                  <span>ตั้งค่ารวม</span>
                </button>
                {!useVirtualDisplays && (
                  <button
                    type="button"
                    onClick={() => {
                      addLog('TILE', `จัดขนาดและเรียงหน้าต่างพอดีจอแล้ว ${enabledClones.length}/${enabledClones.length} จอ`);
                      showToast(`จัดเรียงหน้าต่างใหม่แล้ว ${enabledClones.length} จอ`);
                    }}
                    className="h-[36px] px-3 rounded-full bg-[#362017] border border-[#C68B59]/35 text-[#E09145] text-[11.5px] font-bold flex items-center gap-1 shrink-0 cursor-pointer hover:bg-[#43291E]"
                  >
                    <LayoutGrid className="w-3.5 h-3.5" />
                    <span>จัดเรียงจอ</span>
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => {
                    addLog('SCAN', `สแกนพบแอปโคลน ${enabledClones.length} ตัว (มีครบแล้ว)`);
                    showToast(`สแกนหาตัวโคลนแล้ว: พบ ${enabledClones.length} จอ`);
                  }}
                  className="h-[36px] px-3 rounded-full bg-[#173624] border border-[#4ADE80]/45 text-[#4ADE80] text-[11.5px] font-bold flex items-center gap-1 shrink-0 cursor-pointer"
                >
                  <Plus className="w-3.5 h-3.5" />
                  <span>สแกนเพิ่มจอ</span>
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setApkStatusText(null);
                    setShowApkInstaller(true);
                  }}
                  className="h-[36px] px-3 rounded-full bg-[#362017] border border-[#4ADE80]/45 text-[#4ADE80] text-[11.5px] font-bold flex items-center gap-1 shrink-0 cursor-pointer hover:bg-[#43291E]"
                >
                  <Download className="w-3.5 h-3.5" />
                  <span>ติดตั้งตัวโคลน</span>
                </button>
                <button
                  type="button"
                  onClick={() => {
                    if (!isWatchdogRunning) {
                      setIsWatchdogRunning(true);
                      setIsServerRunning(true);
                    }
                    setEnableOverlay(true);
                    setShowOverlayBar((v) => !v);
                  }}
                  className="h-[36px] px-3 rounded-full bg-[#362017] border border-[#C68B59]/35 text-[#D7C0AE] text-[11.5px] font-bold flex items-center gap-1 shrink-0 cursor-pointer"
                >
                  <Layers className="w-3.5 h-3.5" />
                  <span>{showOverlayBar && isWatchdogRunning && enableOverlay ? 'ซ่อนแถบลอย' : 'แถบลอย'}</span>
                </button>
              </div>

              {/* Multi-Session Grid (2 columns in phone preview) */}
              <div className="grid grid-cols-2 gap-2.5">
                {enabledClones.map((clone, idx) => {
                  const meta = STATUS_META[clone.status];
                  const isActive = clone.status === 'IN_GAME' || clone.status === 'WAITING';
                  const shortTag =
                    clone.status === 'IN_GAME'
                      ? 'RUNNING'
                      : clone.status === 'WAITING'
                        ? 'WAITING'
                        : clone.status === 'NEED_VERIFY'
                          ? 'VERIFY'
                          : 'STOPPED';
                  const bannerText =
                    clone.status === 'IN_GAME'
                      ? 'อยู่ในเกม • จอพร้อม'
                      : clone.status === 'WAITING'
                        ? 'กำลังเปิด • รอสัญญาณ'
                        : clone.status === 'NEED_VERIFY'
                          ? 'ติดยืนยันตัวตน'
                          : 'หยุดทำงาน / หลุด';
                  return (
                    <div
                      key={clone.packageName}
                      className="rounded-[15px] bg-[#2B1912] p-2.5 space-y-1.5 min-w-0"
                      style={{ border: `1px solid ${meta.color}66` }}
                    >
                      {/* Top row */}
                      <div className="flex items-center justify-between gap-1">
                        <div className="flex items-center gap-1 min-w-0">
                          <span
                            className="w-[7px] h-[7px] rounded-full shrink-0"
                            style={{ backgroundColor: meta.color }}
                          />
                          <span
                            className="text-[10.5px] font-bold truncate"
                            style={{ color: meta.color }}
                          >
                            {clone.username || clone.displayLabel} • {shortTag}
                          </span>
                        </div>
                        <button
                          type="button"
                          onClick={() =>
                            showToast(`เมนู ${clone.displayLabel}: Rejoin / Stop / Tile / จัดการบัญชี`)
                          }
                          className="w-6 h-6 rounded-[8px] bg-[#362017] flex items-center justify-center text-[#FFF8E7] shrink-0 cursor-pointer"
                          aria-label="เมนูจอนี้"
                        >
                          <MoreVertical className="w-3.5 h-3.5" />
                        </button>
                      </div>

                      {/* Inner status strip */}
                      <div
                        className="rounded-[8px] px-2 py-1 text-[9.5px] truncate"
                        style={{
                          backgroundColor: meta.bg,
                          color: meta.color,
                          border: `1px solid ${meta.color}40`,
                        }}
                      >
                        {bannerText}
                      </div>

                      {/* 16:10 preview box (tap to open interactive viewer) */}
                      <button
                        type="button"
                        onClick={() => setViewingPkg(clone.packageName)}
                        className="aspect-[16/10] w-full rounded-[9px] bg-[#0A0604] flex flex-col items-center justify-center gap-0.5 px-1 border border-[#C68B59]/20 cursor-pointer hover:border-[#E09145]/55 transition-colors"
                      >
                        <Monitor
                          className="w-5 h-5"
                          style={{ color: `${meta.color}99` }}
                        />
                        <span className="font-mono text-[9px] text-[#D7C0AE] truncate max-w-full">
                          {clone.packageName.split('.').pop()}
                        </span>
                        <span className="text-[8.5px] text-[#A68974]">
                          {useVirtualDisplays && isActive
                            ? 'แตะเพื่อควบคุมสด'
                            : isActive
                              ? 'แตะดูพรีวิวจอ'
                              : 'ไม่ได้เปิดจอ'}
                        </span>
                      </button>

                      {/* 4-line metrics block */}
                      <div className="font-mono text-[9.5px] leading-[13px] space-y-0.5">
                        <div className="text-[#FFF8E7] font-semibold truncate">
                          {clone.userId || `Place ${clone.placeId || '-'}`}
                        </div>
                        <div className="text-[#D7C0AE]">
                          {useVirtualDisplays ? `D${59 + idx}` : `S${idx + 1}`} •{' '}
                          {clone.lastSignalSec !== null ? `${clone.lastSignalSec}s` : '-'}
                        </div>
                        <div className="text-[#E09145]">
                          CPU {clone.cpuPercent !== undefined && isActive ? `${clone.cpuPercent.toFixed(1)}%` : '--%'}
                        </div>
                        <div className="text-[#A68974]">
                          RAM {clone.ramMb !== undefined && clone.ramMb > 0 && isActive ? `${clone.ramMb} MB` : '-- MB'}
                        </div>
                      </div>

                      {/* Bottom Stop/Start + Rejoin row */}
                      <div className="grid grid-cols-2 gap-1.5 pt-0.5">
                        <button
                          type="button"
                          onClick={() =>
                            isActive ? handleStopOne(clone.packageName) : handleRejoinOne(clone.packageName)
                          }
                          className={`h-[32px] rounded-[9px] text-[10.5px] font-bold cursor-pointer border ${
                            isActive
                              ? 'bg-[#362017] text-[#FFF8E7] border-[#C68B59]/40'
                              : 'bg-[#173624] text-[#4ADE80] border-[#4ADE80]/45'
                          }`}
                        >
                          {isActive ? 'Stop' : 'Start'}
                        </button>
                        <button
                          type="button"
                          onClick={() => handleRejoinOne(clone.packageName)}
                          className="h-[32px] rounded-[9px] bg-[#B86B28] text-[#160D09] text-[10.5px] font-bold cursor-pointer hover:brightness-110"
                        >
                          Rejoin
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>

              <div className="px-1 text-[11px] text-[#A68974] truncate">
                เช็กทุก {checkInterval}วิ • หลุดเกิน {disconnectTimeout}วิ • หน่วงเปิด {launchDelay}วิ
              </div>

              {/* Collapsible Recent Event Logs Card */}
              <div className="pt-0.5">
                <SundaeCard>
                  <div
                    role="button"
                    tabIndex={0}
                    onClick={() => setLogsExpanded((v) => !v)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' || e.key === ' ') setLogsExpanded((v) => !v);
                    }}
                    className="flex items-center justify-between cursor-pointer"
                  >
                    <span className="text-[13.5px] font-bold text-[#FFF8E7]">
                      บันทึกการทำงานล่าสุด ({logs.length})
                    </span>
                    <div className="flex items-center gap-1">
                      <button
                        type="button"
                        disabled={logs.length === 0}
                        onClick={(e) => {
                          e.stopPropagation();
                          setLogs([]);
                        }}
                        className="w-8 h-8 rounded-full flex items-center justify-center hover:bg-[#362017] disabled:opacity-40 cursor-pointer"
                        aria-label="ล้างบันทึก"
                      >
                        <Delete
                          className="w-4 h-4"
                          style={{ color: logs.length > 0 ? '#E09145' : '#A68974' }}
                        />
                      </button>
                      <span className="text-[11px] text-[#D7C0AE] px-1">
                        {logsExpanded ? 'ซ่อน' : 'ดู'}
                      </span>
                    </div>
                  </div>

                  {logsExpanded &&
                    (logs.length === 0 ? (
                      <div className="text-[12px] text-[#A68974]">ยังไม่มีประวัติเหตุการณ์</div>
                    ) : (
                      <div className="space-y-1.5">
                        {logs.slice(0, 12).map((log) => (
                          <div
                            key={log.id}
                            className="rounded-[10px] bg-[#160D09]/55 px-2.5 py-1.5 flex items-start gap-2"
                          >
                            <span
                              className="text-[11px] font-mono shrink-0 tabular-nums"
                              style={{ color: log.isError ? '#FB7185' : '#E09145' }}
                            >
                              {log.time}
                            </span>
                            <div className="min-w-0 flex-1">
                              <div className="text-[11px] font-mono text-[#D7C0AE] truncate">
                                {log.source}
                              </div>
                              <div
                                className="text-[12px] leading-[16px]"
                                style={{ color: log.isError ? '#FB7185' : '#FFF8E7' }}
                              >
                                {log.message}
                              </div>
                            </div>
                          </div>
                        ))}
                      </div>
                    ))}
                </SundaeCard>
              </div>

              {/* Interactive Virtual Display Viewer Modal */}
              {viewingPkg && (() => {
                const idx = clones.findIndex((c) => c.packageName === viewingPkg);
                const activeClone = clones[idx];
                if (!activeClone) return null;
                const displayId = useVirtualDisplays ? 59 + idx : null;
                const meta = STATUS_META[activeClone.status];
                const isRunning = activeClone.status !== 'DISCONNECTED';
                const activeVirtualCount = useVirtualDisplays ? clones.length : 0;
                const canSyncAll = useVirtualDisplays && activeVirtualCount > 1;
                const targetCount = viewerSyncAll && canSyncAll ? activeVirtualCount : 1;

                const closeViewer = () => {
                  setViewingPkg(null);
                  setViewerTextOpen(true);
                  setViewerTap(null);
                  setViewerLastTapNorm(null);
                  setViewerSendStatus(null);
                  setViewerPendingAutoPaste(null);
                  setViewerSyncAll(false);
                  setViewerText('');
                };

                const sendViewerPayload = (raw: string, singleSuccessMsg: string) => {
                  const cleaned = raw.replace(/\n/g, ' ').replace(/\r/g, '').trim();
                  if (!cleaned) {
                    if (viewerLastSentText) {
                      setViewerPendingAutoPaste(viewerLastSentText);
                      setViewerSendStatus(null);
                      showToast('พร้อมวาง 1 ที แตะช่องในจอโคลนให้กะพริบเพื่อวางออโต้');
                    }
                    return;
                  }
                  setViewerLastSentText(cleaned);
                  setViewerPendingAutoPaste(null);
                  setViewerText('');
                  const msg =
                    targetCount > 1
                      ? `ส่งแล้ว ${targetCount}/${targetCount} จอ`
                      : singleSuccessMsg;
                  setViewerSendStatus(msg);
                  window.setTimeout(() => {
                    setViewerSendStatus((cur) => (cur === msg ? null : cur));
                  }, 2400);
                  showToast(
                    targetCount > 1
                      ? `ส่งข้อความ "${cleaned}" พร้อมกัน ${targetCount} จอ`
                      : displayId !== null
                        ? `ส่งข้อความ "${cleaned}" เข้าช่องที่กะพริบบน D${displayId}`
                        : 'พรีวิว: ต้องเปิด Virtual: ON ก่อนส่งข้อความ'
                  );
                };

                return (
                  <div
                    className="fixed inset-0 z-50 bg-black/85 flex items-center justify-center p-3"
                    onClick={closeViewer}
                  >
                    <div
                      className="w-full max-w-[440px] rounded-[18px] bg-[#1E130E] border border-[#C68B59]/40 overflow-hidden shadow-2xl"
                      onClick={(e) => e.stopPropagation()}
                    >
                      {/* Top Header */}
                      <div className="px-3.5 py-2.5 bg-[#2A1912] border-b border-[#C68B59]/25 flex items-center justify-between gap-2">
                        <div className="min-w-0 flex-1">
                          <div className="flex items-center gap-1.5">
                            <span className="text-[13px] font-bold text-[#FFF8E7] truncate">
                              {activeClone.displayLabel}
                            </span>
                            <span
                              className="px-1.5 py-0.5 rounded-[6px] text-[9px] font-mono font-bold shrink-0 border"
                              style={{
                                color: useVirtualDisplays && displayId !== null ? '#4ADE80' : meta.color,
                                backgroundColor:
                                  useVirtualDisplays && displayId !== null ? '#173624' : meta.bg,
                                borderColor:
                                  useVirtualDisplays && displayId !== null
                                    ? 'rgba(74, 222, 128, 0.45)'
                                    : 'rgba(198, 139, 89, 0.35)',
                              }}
                            >
                              {displayId !== null ? `LIVE D${displayId}` : 'พรีวิวจอลอย'}
                            </span>
                          </div>
                          <div className="text-[10px] font-mono text-[#A68974] truncate">
                            {activeClone.packageName}
                          </div>
                        </div>
                        <div className="flex items-center gap-1.5 shrink-0">
                          {displayId !== null && (
                            <button
                              type="button"
                              onClick={() => {
                                setViewerHideKeyboard((prev) => {
                                  const next = !prev;
                                  setViewerSendStatus(
                                    next ? 'เปิดซ่อนคีย์บอร์ดจอโคลนแล้ว' : 'ปิดการซ่อนคีย์บอร์ดชั่วคราว'
                                  );
                                  showToast(
                                    next
                                      ? 'เปิดโหมดซ่อนคีย์บอร์ดเมื่อแตะจอโคลนแล้ว'
                                      : 'อนุญาตให้คีย์บอร์ดเด้งได้ตามปกติ'
                                  );
                                  return next;
                                });
                              }}
                              className={`h-8 px-2.5 rounded-full text-[11px] font-bold flex items-center gap-1 border cursor-pointer transition ${
                                viewerHideKeyboard
                                  ? 'bg-[#173624] text-[#4ADE80] border-[#4ADE80]/60'
                                  : 'bg-[#362017] text-[#D7C0AE] border-[#C68B59]/40 hover:bg-[#44281D]'
                              }`}
                            >
                              <Keyboard className="w-3.5 h-3.5" />
                              <span>{viewerHideKeyboard ? 'ซ่อน KB' : 'เปิด KB'}</span>
                            </button>
                          )}
                          {canSyncAll && (
                            <button
                              type="button"
                              onClick={() => {
                                setViewerSyncAll((prev) => {
                                  const next = !prev;
                                  setViewerSendStatus(
                                    next ? `เปิดซิงก์ ${activeVirtualCount} จอ` : 'ปิดซิงก์ (คุมจอเดียว)'
                                  );
                                  showToast(
                                    next
                                      ? `เปิดซิงก์การกดและคีย์บอร์ด ${activeVirtualCount} จอ`
                                      : 'ปิดซิงก์ (คุมเฉพาะจอนี้)'
                                  );
                                  return next;
                                });
                              }}
                              className={`h-8 px-2.5 rounded-full text-[11px] font-bold flex items-center gap-1 border cursor-pointer transition ${
                                viewerSyncAll
                                  ? 'bg-[#E09145]/25 text-[#E09145] border-[#E09145]/75'
                                  : 'bg-[#362017] text-[#D7C0AE] border-[#C68B59]/40 hover:bg-[#44281D]'
                              }`}
                            >
                              <RefreshCw className="w-3.5 h-3.5" />
                              <span>{viewerSyncAll ? `ซิงก์ ${activeVirtualCount} จอ` : 'ซิงก์'}</span>
                            </button>
                          )}
                          <button
                            type="button"
                            onClick={closeViewer}
                            className="h-8 px-2.5 rounded-full bg-[#3A1616] text-[#F87171] border border-[#F87171]/50 text-[11px] font-bold flex items-center gap-1 shrink-0 cursor-pointer hover:brightness-110"
                            aria-label="ปิดหน้าต่าง"
                          >
                            <X className="w-3.5 h-3.5" />
                            <span>ปิด</span>
                          </button>
                        </div>
                      </div>

                      {/* Interactive Virtual Surface */}
                      <div className="p-3 bg-[#160D09]">
                        <div
                          role="button"
                          tabIndex={0}
                          onClick={(e) => {
                            const rect = e.currentTarget.getBoundingClientRect();
                            const nx = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
                            const ny = Math.max(0, Math.min(1, (e.clientY - rect.top) / rect.height));
                            setViewerTap({ x: nx, y: ny });
                            setViewerLastTapNorm({ x: nx, y: ny });
                            if (useVirtualDisplays && displayId !== null) {
                              const [vw, vh] =
                                vdResolution === '480x270'
                                  ? [480, 270]
                                  : vdResolution === '320x180'
                                    ? [320, 180]
                                    : vdResolution === 'match_tile'
                                      ? [420, 270]
                                      : [640, 360];
                              if (viewerPendingAutoPaste) {
                                const payload = viewerPendingAutoPaste;
                                setViewerPendingAutoPaste(null);
                                const status =
                                  targetCount > 1
                                    ? `วางออโต้แล้ว ${targetCount}/${targetCount} จอ`
                                    : 'วางออโต้เข้าจุดที่จิ้มแล้ว';
                                setViewerSendStatus(status);
                                window.setTimeout(() => {
                                  setViewerSendStatus((cur) => (cur === status ? null : cur));
                                }, 2400);
                                showToast(
                                  targetCount > 1
                                    ? `วางออโต้ "${payload}" พร้อมกัน ${targetCount} จอ`
                                    : `วางออโต้ "${payload}" ที่ D${displayId} (${Math.round(nx * vw)}, ${Math.round(ny * vh)})`
                                );
                              } else {
                                setViewerSendStatus(null);
                                showToast(
                                  targetCount > 1
                                    ? `ส่งทัชพร้อมกัน ${targetCount} จอ (${Math.round(nx * vw)}, ${Math.round(ny * vh)})`
                                    : `ส่งทัชไปยัง D${displayId} (${Math.round(nx * vw)}, ${Math.round(ny * vh)})`
                                );
                              }
                            } else {
                              showToast('เปิดโหมด Virtual: ON เพื่อส่งทัชตรงเข้าจอเสมือน');
                            }
                            window.setTimeout(() => setViewerTap(null), 550);
                          }}
                          onKeyDown={(e) => {
                            if (e.key === 'Enter' || e.key === ' ') {
                              showToast(`ทดสอบแตะกลางจอ ${activeClone.displayLabel}`);
                            }
                          }}
                          className="relative aspect-[16/10] w-full rounded-[12px] bg-[#0A0604] border border-[#C68B59]/30 overflow-hidden flex flex-col items-center justify-center gap-1.5 cursor-crosshair select-none"
                        >
                          <Monitor className="w-9 h-9" style={{ color: `${meta.color}AA` }} />
                          <div className="text-[12px] font-bold text-[#FFF8E7]">
                            {useVirtualDisplays && isRunning
                              ? `สตรีมสด Virtual Display (D${displayId})`
                              : isRunning
                                ? 'พรีวิวจอ (โหมดหน้าต่างลอย)'
                                : 'หน้าจอนี้หยุดทำงานอยู่'}
                          </div>
                          <div className="text-[10px] font-mono text-[#D7C0AE] text-center px-4">
                            {useVirtualDisplays && isRunning
                              ? viewerPendingAutoPaste
                                ? 'แตะช่องในจอเพื่อวางออโต้ 1 ที'
                                : `แตะที่ใดก็ได้เพื่อปักจุดวาง/ส่งทัช • ${activeVdLabel}`
                              : 'กด Start / Rejoin หรือเปิด Virtual: ON เพื่อทดลองแตะ'}
                          </div>
                          {viewerTap && (
                            <span
                              className="pointer-events-none absolute w-7 h-7 -ml-3.5 -mt-3.5 rounded-full border-2 border-[#E09145] bg-[#E09145]/25"
                              style={{ left: `${viewerTap.x * 100}%`, top: `${viewerTap.y * 100}%` }}
                            />
                          )}
                        </div>
                      </div>

                      {/* Quick Text Input Bar (Tap Paste to arm direct 1-shot tap-to-paste, OR type & press Send) */}
                      {viewerTextOpen && useVirtualDisplays && (
                        <div className="px-3 pb-2.5 bg-[#160D09] flex items-center gap-1.5">
                          <input
                            type="text"
                            value={viewerText}
                            onChange={(e) => setViewerText(e.target.value)}
                            onKeyDown={(e) => {
                              if (e.key === 'Enter' && viewerText.trim()) {
                                sendViewerPayload(viewerText, 'ส่งเข้าจุดที่จิ้มแล้ว');
                              }
                            }}
                            placeholder={
                              viewerPendingAutoPaste
                                ? 'พร้อมวาง 1 ที: แตะช่องในจอโคลนได้เลย'
                                : viewerSendStatus ??
                                  (viewerLastTapNorm
                                    ? 'พิมพ์/วางข้อความแล้วกดส่ง (ไม่เข้ากดส่งซ้ำ)'
                                    : 'แตะช่องในจอโคลนให้กะพริบก่อน')
                            }
                            className={`flex-1 h-[38px] px-2.5 rounded-[12px] bg-[#241610] border text-[11.5px] text-[#FFF8E7] outline-none focus:border-[#E09145] ${
                              viewerPendingAutoPaste ? 'border-[#E09145]/75' : 'border-[#C68B59]/35'
                            } ${
                              viewerPendingAutoPaste
                                ? 'placeholder:text-[#E09145]'
                                : viewerSendStatus?.startsWith('ส่งไม่') ||
                                    viewerSendStatus === 'คลิปบอร์ดว่าง'
                                  ? 'placeholder:text-[#F87171]'
                                  : viewerSendStatus
                                    ? 'placeholder:text-[#4ADE80]'
                                    : 'placeholder:text-[#8E7360]'
                            }`}
                          />
                          <button
                            type="button"
                            onClick={async () => {
                              if (viewerPendingAutoPaste) {
                                setViewerPendingAutoPaste(null);
                                setViewerSendStatus('ยกเลิกโหมดรอวางแล้ว');
                                return;
                              }
                              let clip = '';
                              try {
                                clip = await navigator.clipboard.readText();
                              } catch {
                                clip = '';
                              }
                              const cleaned = clip.replace(/\n/g, ' ').replace(/\r/g, '').trim();
                              if (!cleaned) {
                                setViewerSendStatus('คลิปบอร์ดว่าง');
                                showToast('ไม่พบข้อความในคลิปบอร์ด (หรือเบราว์เซอร์จำกัดสิทธิ์)');
                                return;
                              }
                              setViewerLastSentText(cleaned);
                              setViewerPendingAutoPaste(cleaned);
                              setViewerText('');
                              setViewerSendStatus(null);
                              showToast('พร้อมวาง 1 ที แตะช่องในจอโคลนเพื่อวางได้เลย');
                            }}
                            title={viewerPendingAutoPaste ? 'ยกเลิกโหมดรอวาง' : 'เตรียมวาง 1 ที'}
                            aria-label={viewerPendingAutoPaste ? 'ยกเลิกโหมดรอวาง' : 'เตรียมวาง 1 ที'}
                            className={`w-[38px] h-[38px] rounded-full flex items-center justify-center shrink-0 cursor-pointer border transition ${
                              viewerPendingAutoPaste
                                ? 'bg-[#E09145] text-[#160D09] border-[#FFF8E7]/50'
                                : 'bg-[#362017] text-[#E09145] border-[#C68B59]/35 hover:bg-[#44281D]'
                            }`}
                          >
                            <ClipboardPaste className="w-4 h-4" />
                          </button>
                          <button
                            type="button"
                            onClick={() => sendViewerPayload(viewerText, 'ส่งเข้าจุดที่จิ้มแล้ว')}
                            title="ส่งเข้าจุดที่จิ้ม"
                            aria-label="ส่งเข้าจุดที่จิ้ม"
                            className="w-[38px] h-[38px] rounded-full bg-[#B86B28] text-[#160D09] flex items-center justify-center shrink-0 cursor-pointer hover:brightness-110"
                          >
                            <Send className="w-4 h-4" />
                          </button>
                        </div>
                      )}

                      {/* Action Controls */}
                      <div className="p-3 pt-2 bg-[#241610] border-t border-[#C68B59]/25 space-y-2">
                        <div className="grid grid-cols-2 gap-1.5">
                          <button
                            type="button"
                            onClick={() =>
                              showToast(
                                targetCount > 1
                                  ? `ส่งปุ่ม Back พร้อมกัน ${targetCount} จอ`
                                  : displayId !== null
                                    ? `ส่งปุ่ม Back ไปที่ D${displayId}`
                                    : 'เปิด Virtual: ON เพื่อส่งปุ่ม Back'
                              )
                            }
                            className="h-[34px] rounded-[9px] bg-[#362017] text-[#FFF8E7] border border-[#C68B59]/35 text-[11px] font-semibold flex items-center justify-center gap-1 cursor-pointer hover:bg-[#44281D]"
                          >
                            <ArrowLeft className="w-3.5 h-3.5" />
                            Back จอ
                          </button>
                          <button
                            type="button"
                            onClick={() => setViewerTextOpen((v) => !v)}
                            className={`h-[34px] rounded-[9px] border text-[11px] font-semibold flex items-center justify-center gap-1 cursor-pointer ${
                              viewerTextOpen
                                ? 'bg-[#E09145]/25 text-[#E09145] border-[#E09145]/50'
                                : 'bg-[#362017] text-[#E09145] border-[#C68B59]/35 hover:bg-[#44281D]'
                            }`}
                          >
                            <Keyboard className="w-3.5 h-3.5" />
                            พิมพ์
                          </button>
                        </div>
                        <div className="grid grid-cols-2 gap-1.5">
                          <button
                            type="button"
                            onClick={() =>
                              isRunning
                                ? handleStopOne(activeClone.packageName)
                                : handleRejoinOne(activeClone.packageName)
                            }
                            className={`h-[34px] rounded-[9px] text-[11px] font-bold flex items-center justify-center gap-1 cursor-pointer border ${
                              isRunning
                                ? 'bg-[#3A1616] text-[#F87171] border-[#F87171]/45'
                                : 'bg-[#173624] text-[#4ADE80] border-[#4ADE80]/45'
                            }`}
                          >
                            {isRunning ? <Square className="w-3 h-3" /> : <Play className="w-3 h-3" />}
                            {isRunning ? 'Stop' : 'Start'}
                          </button>
                          <button
                            type="button"
                            onClick={() => handleRejoinOne(activeClone.packageName)}
                            className="h-[34px] rounded-[9px] bg-[#B86B28] text-[#160D09] text-[11px] font-bold flex items-center justify-center gap-1 cursor-pointer hover:brightness-110"
                          >
                            <RefreshCw className="w-3.5 h-3.5" />
                            Rejoin
                          </button>
                        </div>
                      </div>
                    </div>
                  </div>
                );
              })()}
            </div>
          )}

          {/* ==================== WORKER: SETTINGS ==================== */}
          {deviceMode === 'worker' && workerTab === 'settings' && (
            <div className="px-4 pt-1.5 space-y-3.5">
              {/* Section 0: Device Mode & Sync Card (Passcode Only, NO URL input) */}
              <SundaeCard>
                <div className="flex items-center gap-2">
                  <Wifi className="w-5 h-5 text-[#E09145]" />
                  <span className="text-[15px] font-bold text-[#FFF8E7]">
                    ซิงก์เครื่องฟาร์ม (Cloud Worker)
                  </span>
                </div>
                <div className="text-[12px] text-[#A68974]">
                  สลับโหมด Master / Cloud ได้ที่ปุ่มมุมขวาบน • ใส่แค่รหัสห้องซิงก์ส่วนตัว
                </div>

                {/* Follow Master Toggle Surface */}
                <div
                  className="rounded-[14px] p-3 flex items-center gap-3"
                  style={{
                    backgroundColor: followMaster ? 'rgba(23,54,36,0.55)' : '#362017',
                    border: `1px solid ${
                      followMaster ? 'rgba(74,222,128,0.55)' : 'rgba(198,139,89,0.35)'
                    }`,
                  }}
                >
                  <div className="min-w-0 flex-1">
                    <div className="text-[13px] font-semibold text-[#FFF8E7]">
                      ตั้งค่าตามเครื่องหลัก (Master)
                    </div>
                    <div className="text-[11.5px] text-[#A68974] mt-0.5">
                      {followMaster
                        ? 'โหลดครั้งเดียวตอนเริ่มแอป หรือกดปุ่มดึงด้านล่าง (ประหยัดโควต้า)'
                        : 'ปิดอยู่ • แก้เลขแมพ สคริปต์ และเวลาเองในเครื่องนี้ได้'}
                    </div>
                  </div>
                  <ToggleSwitch checked={followMaster} onChange={setFollowMaster} />
                </div>

                {followMaster && (
                  <button
                    type="button"
                    onClick={() => {
                      addLog('CONFIG', 'บันทึกการตั้งค่าตาม Master เรียบร้อยแล้ว');
                      showToast('ดึงและบันทึกการตั้งค่าตาม Master แล้ว');
                    }}
                    className="w-full h-[46px] rounded-full bg-transparent border border-[#4ADE80]/65 text-[#4ADE80] text-[13px] font-semibold flex items-center justify-center gap-1.5 cursor-pointer hover:bg-[#173624]/60"
                  >
                    <Cloud className="w-4 h-4" />
                    <span>บันทึกตั้งค่าตาม Master (ดึง 1 ครั้ง)</span>
                  </button>
                )}

                <div className="space-y-1">
                  <label className="text-[11px] text-[#D7C0AE]">
                    รหัสห้องซิงก์ส่วนตัว (Personal Sync Passcode)
                  </label>
                  <input
                    type="text"
                    value={syncPasscode}
                    onChange={(e) => setSyncPasscode(e.target.value)}
                    placeholder="เช่น myfarm_2026"
                    className="w-full h-[46px] rounded-xl bg-[#160D09] border border-[#C68B59]/40 px-3 text-[13px] text-[#FFF8E7] placeholder:text-[#A68974] focus:outline-none focus:border-[#E09145]"
                  />
                </div>

                <div className="space-y-1">
                  <label className="text-[11px] text-[#D7C0AE]">ชื่อเครื่อง (Device Name)</label>
                  <input
                    type="text"
                    value={deviceName}
                    onChange={(e) => setDeviceName(e.target.value)}
                    placeholder="เช่น Cloud-01 หรือ Master-01"
                    className="w-full h-[46px] rounded-xl bg-[#160D09] border border-[#C68B59]/40 px-3 text-[13px] text-[#FFF8E7] placeholder:text-[#A68974] focus:outline-none focus:border-[#E09145]"
                  />
                </div>

                <div className="grid grid-cols-2 gap-2">
                  <button
                    type="button"
                    disabled={!hasSyncChanges}
                    onClick={() => {
                      setSavedPasscode(syncPasscode);
                      setSavedDeviceName(deviceName);
                      showToast('บันทึกการตั้งค่าห้องซิงก์ถาวรแล้ว');
                    }}
                    className="h-[48px] rounded-full font-bold text-[13px] flex items-center justify-center gap-1.5 cursor-pointer disabled:opacity-55"
                    style={{
                      background: hasSyncChanges
                        ? 'linear-gradient(90deg, #E09145 0%, #B86B28 100%)'
                        : 'linear-gradient(90deg, #4B372B 0%, #3E2D22 100%)',
                      color: hasSyncChanges ? '#160D09' : '#D7C0AE',
                    }}
                  >
                    <Save className="w-4 h-4" />
                    <span>{hasSyncChanges ? 'บันทึกการตั้งค่า' : 'บันทึกแล้ว'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setSavedPasscode(syncPasscode);
                      setSavedDeviceName(deviceName);
                      showToast(
                        syncPasscode.trim().length >= 3
                          ? 'เชื่อมต่อ Firebase พร้อมใช้งาน'
                          : 'กรุณาใส่รหัสห้องซิงก์อย่างน้อย 3 ตัว'
                      );
                    }}
                    className="h-[48px] rounded-full border border-[#E09145]/60 text-[#E09145] font-semibold text-[13px] cursor-pointer hover:bg-[#3C2312]"
                  >
                    ทดสอบเชื่อมต่อ
                  </button>
                </div>
              </SundaeCard>

              {followMaster && (
                <div className="rounded-[14px] bg-[#362017]/70 border border-[#C68B59]/35 px-3.5 py-2.5 flex items-center gap-2.5 text-[12px] text-[#A68974]">
                  <Cloud className="w-[18px] h-[18px] shrink-0" />
                  <span>
                    การตั้งค่าด้านล่างถูกปิดชั่วคราว (สีเทา) เพราะดึงจากเครื่องหลักอัตโนมัติ — ปิดสวิตช์ด้านบนหากต้องการแก้เอง
                  </span>
                </div>
              )}

              {/* Locked dim wrapper matching DimmedWhenLocked */}
              <div
                className={`space-y-3.5 transition-opacity ${
                  followMaster ? 'opacity-45 pointer-events-none select-none' : ''
                }`}
              >
                {/* Section 1: Place ID & VIP Link */}
                <SundaeCard>
                  <div className="flex items-center gap-2">
                    <Rocket className="w-5 h-5 text-[#E09145]" />
                    <span className="text-[15px] font-bold text-[#FFF8E7]">
                      ตั้งค่าแมพ (Place ID & VIP)
                    </span>
                  </div>
                  <input
                    type="text"
                    value={defaultPlaceId}
                    onChange={(e) => setDefaultPlaceId(e.target.value.replace(/\D/g, ''))}
                    placeholder="เลขแมพ (Place ID) เช่น 2753915549"
                    className="w-full h-[46px] rounded-xl bg-[#160D09] border border-[#C68B59]/40 px-3 font-mono text-[13px] text-[#FFF8E7] focus:outline-none focus:border-[#E09145]"
                  />
                  <input
                    type="text"
                    value={defaultVipLink}
                    onChange={(e) => setDefaultVipLink(e.target.value)}
                    placeholder="ลิงก์ VIP Server (ไม่บังคับ)"
                    className="w-full h-[46px] rounded-xl bg-[#160D09] border border-[#C68B59]/40 px-3 font-mono text-[12px] text-[#FFF8E7] placeholder:text-[#A68974] focus:outline-none focus:border-[#E09145]"
                  />
                </SundaeCard>

                {/* Section 2: Autoexec */}
                <SundaeCard>
                  <div className="flex items-center gap-2">
                    <FolderCog className="w-5 h-5 text-[#4ADE80]" />
                    <span className="text-[15px] font-bold text-[#FFF8E7]">
                      ติดตั้งสคริปต์ Autoexec อัตโนมัติ
                    </span>
                  </div>
                  <div className="text-[13px] font-semibold text-[#E09145]">
                    ช่องใส่สคริปต์ Lua ของคุณเอง (ice_cream_custom.txt)
                  </div>
                  <textarea
                    value={customScript}
                    onChange={(e) => setCustomScript(e.target.value)}
                    rows={4}
                    placeholder={'-- วางโค้ด Lua ของคุณที่นี่ เช่น\n-- loadstring(game:HttpGet("..."))()'}
                    className="w-full rounded-xl bg-[#160D09] border border-[#C68B59]/40 p-3 font-mono text-[11px] text-[#FFF8E7] placeholder:text-[#A68974] focus:outline-none focus:border-[#E09145]"
                  />
                  <button
                    type="button"
                    disabled={customScript === savedCustomScript}
                    onClick={() => {
                      setSavedCustomScript(customScript);
                      showToast('บันทึกสคริปต์ ice_cream_custom.txt แล้ว');
                    }}
                    className="w-full h-[46px] rounded-xl bg-[#3C2312] text-[#E09145] text-[13px] font-semibold flex items-center justify-center gap-1.5 disabled:opacity-55 cursor-pointer"
                  >
                    <Save className="w-4 h-4" />
                    <span>{customScript !== savedCustomScript ? 'บันทึกสคริปต์' : 'บันทึกแล้ว'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      addLog(
                        'AUTOEXEC',
                        `ติดตั้ง rejoin_heartbeat.txt${customScript.trim() ? ' + ice_cream_custom.txt' : ''} แล้ว`
                      );
                      showToast('ติดตั้งไฟล์ .txt และลบ .lua เก่าแล้ว');
                    }}
                    className="w-full h-[50px] rounded-full font-bold text-[14px] flex items-center justify-center gap-2 cursor-pointer"
                    style={{
                      background: 'linear-gradient(90deg, #E09145 0%, #B86B28 100%)',
                      color: '#160D09',
                    }}
                  >
                    <FolderCog className="w-4 h-4" />
                    <span>ติดตั้งสคริปต์ Autoexec อัตโนมัติ</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => setShowScriptModal(true)}
                    className="w-full h-[46px] rounded-xl border border-[#C68B59]/45 text-[#FFF8E7] text-[13px] font-medium flex items-center justify-center gap-1.5 cursor-pointer"
                  >
                    <Code2 className="w-4 h-4 text-[#E09145]" />
                    <span>ดูตัวอย่างโค้ดสคริปต์</span>
                  </button>

                  <div className="space-y-1.5">
                    {INITIAL_FOLDERS.map((f) => (
                      <div
                        key={f.path}
                        className="rounded-xl bg-[#160D09]/70 border border-[#C68B59]/25 px-3 py-2"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="text-[12.5px] font-semibold text-[#FFF8E7] truncate">
                            {f.executorName}
                          </span>
                          <span className="text-[10.5px] font-mono text-[#4ADE80]">
                            .txt พร้อมใช้
                          </span>
                        </div>
                        <div className="text-[10.5px] font-mono text-[#A68974] truncate">
                          {f.path}
                        </div>
                      </div>
                    ))}
                  </div>
                </SundaeCard>

                {/* Section 3: Watchdog Timers */}
                <SundaeCard>
                  <div className="flex items-center gap-2">
                    <Timer className="w-5 h-5 text-[#4ADE80]" />
                    <span className="text-[15px] font-bold text-[#FFF8E7]">
                      เงื่อนไขและเวลาตรวจสอบ (Watchdog)
                    </span>
                  </div>
                  <SliderRow
                    label="รอบการเช็กสถานะ (Check Interval)"
                    value={checkInterval}
                    min={3}
                    max={120}
                    hint="ค่าเริ่มต้น 10 วินาที"
                    onChange={setCheckInterval}
                  />
                  <hr className="border-[#C68B59]/20" />
                  <SliderRow
                    label="เวลาถือว่าหลุด (Disconnect Timeout)"
                    value={disconnectTimeout}
                    min={10}
                    max={300}
                    hint="ค่าเริ่มต้น 90 วินาที"
                    onChange={setDisconnectTimeout}
                  />
                  <hr className="border-[#C68B59]/20" />
                  <SliderRow
                    label="หน่วงเวลาเปิดแต่ละจอ (Launch Delay)"
                    value={launchDelay}
                    min={1}
                    max={60}
                    hint="ค่าเริ่มต้น 5 วินาทีต่อจอ"
                    onChange={setLaunchDelay}
                  />
                </SundaeCard>

                {/* Section 4: Check Method */}
                <SundaeCard>
                  <div className="flex items-center gap-2">
                    <Radio className="w-5 h-5 text-[#E09145]" />
                    <span className="text-[15px] font-bold text-[#FFF8E7]">
                      รูปแบบการตรวจสอบ (Check Method)
                    </span>
                  </div>
                  {(
                    [
                      ['heartbeat', 'สคริปต์ Lua (Heartbeat Port 8080)', 'รับสัญญาณ POST จากสคริปต์ในเกมเข้า 127.0.0.1:8080', false],
                      ['process', 'เช็กโปรเซสในเครื่องผ่าน Root (Process Check)', 'ใช้คำสั่ง su pidof เช็กว่าตัวแอปโคลนยังรันอยู่หรือไม่', false],
                      ['hybrid', 'ใช้ทั้ง 2 ระบบร่วมกัน (Hybrid - แม่นยำสูงสุด)', 'ยืนยันทั้งสัญญาณ Heartbeat และ Process ป้องกันค้างหน้าโหลด', true],
                    ] as const
                  ).map(([key, title, sub, rec]) => {
                    const selected = checkMethod === key;
                    return (
                      <button
                        key={key}
                        type="button"
                        onClick={() => setCheckMethod(key)}
                        className="w-full text-left rounded-[14px] p-3 flex items-start gap-2.5 cursor-pointer"
                        style={{
                          backgroundColor: selected ? '#3C2312' : 'rgba(22,13,9,0.5)',
                          border: `1px solid ${
                            selected ? 'rgba(224,145,69,0.7)' : 'rgba(198,139,89,0.22)'
                          }`,
                        }}
                      >
                        <span
                          className={`mt-0.5 w-4 h-4 rounded-full border-2 shrink-0 flex items-center justify-center ${
                            selected ? 'border-[#E09145]' : 'border-[#A68974]'
                          }`}
                        >
                          {selected && <span className="w-2 h-2 rounded-full bg-[#E09145]" />}
                        </span>
                        <div className="min-w-0 flex-1">
                          <div className="flex items-center gap-1.5 flex-wrap">
                            <span className="text-[13px] font-semibold text-[#FFF8E7]">
                              {title}
                            </span>
                            {rec && (
                              <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-[#173624] text-[#4ADE80]">
                                แนะนำ
                              </span>
                            )}
                          </div>
                          <div className="text-[11.5px] text-[#A68974] mt-0.5">{sub}</div>
                        </div>
                      </button>
                    );
                  })}
                </SundaeCard>

                {/* Section 5: Overlay & Optimizer */}
                <SundaeCard>
                  <div className="flex items-center gap-2">
                    <Layers className="w-5 h-5 text-[#4ADE80]" />
                    <span className="text-[15px] font-bold text-[#FFF8E7]">
                      แถบสถานะลอย & จัดเรียงหน้าต่าง
                    </span>
                  </div>
                  <div className="space-y-2.5">
                    <div className="rounded-xl bg-[#241610]/90 border border-[#3A271E] p-3 space-y-2.5">
                      <div className="flex items-center justify-between gap-3">
                        <div className="min-w-0">
                          <div className="text-[13px] text-[#FFF8E7]">
                            แสดงแถบสถานะลอยล่างจอ (ลากหลบได้)
                          </div>
                          <div className="text-[11px] text-[#A68974] mt-0.5">
                            โชว์แถบ CPU/RAM % ด้านบน เหนือสถานะลอยของรีจอย
                          </div>
                        </div>
                        <ToggleSwitch checked={enableOverlay} onChange={setEnableOverlay} />
                      </div>
                      <div className="pt-2 border-t border-[#3A271E]/70 flex items-center justify-between gap-3">
                        <span className="text-[13px] text-[#FFF8E7]">
                          จัดเรียงหน้าต่างอัตโนมัติ (Auto-Tile)
                        </span>
                        <ToggleSwitch checked={autoTileWindows} onChange={setAutoTileWindows} />
                      </div>
                      <div className="pt-2 border-t border-[#3A271E]/70 space-y-2">
                        <div>
                          <div className="text-[13px] font-semibold text-[#FFF8E7]">
                            ความละเอียดจอเสมือน (Virtual Display)
                          </div>
                          <div className="text-[11px] text-[#A68974] mt-0.5">
                            เลือกขนาดจอเสมือน — เท่าเรียงจอ (พอดี 1 ช่องเหมือนตอนเรียงจอปกติ) หรือเลือกขนาดคงที่
                          </div>
                        </div>
                        <div className="grid grid-cols-2 gap-2">
                          {vdResolutionOptions.map((opt) => {
                            const selected = vdResolution === opt.key;
                            return (
                              <button
                                key={opt.key}
                                type="button"
                                onClick={() => {
                                  setVdResolution(opt.key);
                                  showToast(`ตั้งความละเอียดจอเสมือนเป็น ${opt.label} แล้ว`);
                                }}
                                className="h-[48px] rounded-xl border flex flex-col items-center justify-center cursor-pointer transition-colors"
                                style={{
                                  backgroundColor: selected ? 'rgba(74,222,128,0.14)' : '#2C1B13',
                                  borderColor: selected ? 'rgba(74,222,128,0.7)' : 'rgba(198,139,89,0.35)',
                                }}
                              >
                                <span
                                  className="text-[12px] font-bold font-mono leading-tight"
                                  style={{ color: selected ? '#4ADE80' : '#FFF8E7' }}
                                >
                                  {opt.label}
                                </span>
                                <span
                                  className="text-[10.5px] leading-tight"
                                  style={{ color: selected ? 'rgba(74,222,128,0.9)' : '#A68974' }}
                                >
                                  {opt.hint}
                                </span>
                              </button>
                            );
                          })}
                        </div>
                      </div>
                      <div className="pt-2 border-t border-[#3A271E]/70 flex items-center justify-between gap-3">
                        <span className="text-[13px] text-[#FFF8E7]">
                          กราฟิกต่ำสุดอัตโนมัติ (Quality 1)
                        </span>
                        <ToggleSwitch checked={autoLowGraphics} onChange={setAutoLowGraphics} />
                      </div>
                      <div className="pt-2 border-t border-[#3A271E]/70 flex items-center justify-between gap-3">
                        <span className="text-[13px] text-[#FFF8E7]">
                          ปิดเสียงเกมอัตโนมัติ (Mute Audio)
                        </span>
                        <ToggleSwitch checked={autoMuteAudio} onChange={setAutoMuteAudio} />
                      </div>
                      <div className="pt-2 border-t border-[#3A271E]/70">
                      {([
                        ['ปิดเรนเดอร์ภาพ 3D (Set3dRenderingEnabled)', 'ลดภาระ GPU/แบตสูงสุด สคริปต์ยังรันปกติ', optDisable3d, setOptDisable3d],
                      ] as const).map(([label, sub, val, setter]) => (
                        <div key={label} className="flex items-start justify-between gap-3">
                          <div className="min-w-0">
                            <div className="text-[12px] text-[#FFF8E7]">{label}</div>
                            <div className="text-[10.5px] text-[#A68974]">{sub}</div>
                          </div>
                          <ToggleSwitch
                            checked={val}
                            onChange={(v) => {
                              setter(v);
                              setUltraLowMode(
                                v && optFpsCapEnabled && optPotatoMode && optPeriodicGc && optStripTextures && optStripWorld && optClearCache && optDisableAnimations && optScaleDisplay && optDisableOverlayPulse && optSlowOverlayStats && optSlowHeartbeat && optLockRefreshRate && optHideCoreGui && optLightWatchdog
                              );
                            }}
                          />
                        </div>
                      ))}
                      </div>

                      <div className="pt-2 border-t border-[#3A271E]/70 space-y-2">
                        <div className="flex items-start justify-between gap-3">
                          <div className="min-w-0">
                            <div className="text-[12px] text-[#FFF8E7]">ล็อก FPS เอง (setfpscap)</div>
                            <div className="text-[10.5px] text-[#A68974]">
                              กรอกจำนวน FPS ที่ต้องการได้เอง (1–240)
                            </div>
                          </div>
                          <ToggleSwitch
                            checked={optFpsCapEnabled}
                            onChange={(v) => {
                              setOptFpsCapEnabled(v);
                              setUltraLowMode(
                                optDisable3d && v && optPotatoMode && optPeriodicGc && optStripTextures && optStripWorld && optClearCache && optDisableAnimations && optScaleDisplay && optDisableOverlayPulse && optSlowOverlayStats && optSlowHeartbeat && optLockRefreshRate && optHideCoreGui && optLightWatchdog
                              );
                            }}
                          />
                        </div>
                        <div className="flex items-center gap-2">
                          <input
                            type="text"
                            inputMode="numeric"
                            value={fpsCapDraft}
                            onChange={(e) => setFpsCapDraft(e.target.value.replace(/\D/g, '').slice(0, 3))}
                            placeholder="5"
                            aria-label="จำนวน FPS (1–240)"
                            className="flex-1 min-w-0 px-3 py-1.5 rounded-lg bg-[#160D09] border border-[#5C3D2E] text-[12.5px] font-mono text-[#FFF8E7] focus:outline-none focus:border-[#4ADE80]"
                          />
                          <button
                            type="button"
                            onClick={() => {
                              const parsed = Math.max(1, Math.min(240, parseInt(fpsCapDraft || `${optFpsCapValue}`, 10) || 15));
                              setOptFpsCapValue(parsed);
                              setFpsCapDraft(String(parsed));
                              showToast(
                                optFpsCapEnabled
                                  ? `บันทึกค่าล็อก FPS = ${parsed} และอัปเดตสคริปต์แล้ว`
                                  : `บันทึกค่า FPS = ${parsed} แล้ว (เปิดสวิตช์เพื่อใช้งาน)`
                              );
                            }}
                            className="px-3.5 py-1.5 rounded-lg bg-[#173624] text-[#4ADE80] text-[12px] font-semibold active:opacity-80 shrink-0"
                          >
                            บันทึก
                          </button>
                        </div>
                        <div className="flex flex-wrap gap-1.5">
                          {[3, 5, 10, 15, 20, 30, 60].map((preset) => (
                            <button
                              key={preset}
                              type="button"
                              onClick={() => {
                                setOptFpsCapValue(preset);
                                setFpsCapDraft(String(preset));
                                showToast(`ตั้งค่า FPS = ${preset} แล้ว`);
                              }}
                              className={`px-2 py-1 rounded-lg text-[10.5px] font-semibold border transition-colors ${
                                optFpsCapValue === preset
                                  ? 'border-[#4ADE80] text-[#4ADE80] bg-[#173624]/60'
                                  : 'border-[#4A3227] text-[#A68974]'
                              }`}
                            >
                              {preset} FPS
                            </button>
                          ))}
                        </div>
                      </div>

                      {([
                        ['potato', 'Potato Mode (ลดวัสดุ/ปิดเงา/เอฟเฟกต์)', 'SmoothPlastic และปิด Decal/Texture/Particle', optPotatoMode, setOptPotatoMode],
                        ['gc', 'ล้างแรม Lua อัตโนมัติ (collectgarbage)', 'คืนหน่วยความจำที่ไม่ได้ใช้ทุก 30 วินาที', optPeriodicGc, setOptPeriodicGc],
                        ['stripTextures', 'ล้างเทกซ์เจอร์ & เสื้อผ้า/ของประดับ + ปิดเสียงในแมพ (Lua)', 'ล้าง TextureID, ลบ Shirt/Pants/Accessory และหยุดเสียง Sound', optStripTextures, setOptStripTextures],
                        ['stripWorld', 'ลบ Sky/Atmosphere/Clouds + ปิดหญ้า/น้ำ (Lua)', 'บังคับ Compatibility, Brightness 0 (วนลูปแบบหน่วงจังหวะกันค้าง)', optStripWorld, setOptStripWorld],
                        ['clearCache', 'ล้างแคชตัวโคลนอัตโนมัติ (Root)', 'ลบเฉพาะ cache/code_cache/logs/http ไม่แตะคุกกี้หรือสคริปต์', optClearCache, setOptClearCache],
                        ['animations', 'ปิดอนิเมชันระบบ Android (Root)', 'ตั้งค่า scale อนิเมชันหน้าต่างเป็น 0', optDisableAnimations, setOptDisableAnimations],
                        ['scaleDisplay', `ปรับ DPI หน้าจอ (${optDisplayDpi} dp) (Root)`, 'คำนวณ wm density จากขนาดจอจริง (เหมือนตัวเลือกนักพัฒนา • คืนค่าเมื่อปิด)', optScaleDisplay, setOptScaleDisplay],
                        ['disableOverlayPulse', 'ปิดอนิเมชันกระพริบจุดบนแถบลอย', 'ลดการใช้ CPU วาด UI ต่อเนื่องของแถบสถานะ Ice Cream', optDisableOverlayPulse, setOptDisableOverlayPulse],
                        ['slowOverlayStats', 'ลดความถี่อ่านค่า CPU & แถบลอย (10 วิ / 3 วิ)', 'ลดการเรียกคำสั่ง su เพื่ออ่าน /proc/stat ถี่เกินไป', optSlowOverlayStats, setOptSlowOverlayStats],
                        ['slowHeartbeat', 'ลดความถี่ Heartbeat ในเกม (15 วิ)', 'ลดโหลด HTTP :8080 และ Lua ลง 3 เท่า (ยังต่ำกว่าตัดหลุด 90 วิ)', optSlowHeartbeat, setOptSlowHeartbeat],
                        ['lockRefreshRate', 'ล็อก Refresh Rate จอเหลือ 60Hz (Root)', 'ลดความร้อน/GPU บนแท็บเล็ต 90Hz/120Hz (คืนค่าเดิมตอนกด Stop)', optLockRefreshRate, setOptLockRefreshRate],
                        ['hideCoreGui', 'ซ่อน UI เกมทั้งหมด/CoreGui + ย้ำปิด 3D (Lua)', 'ปิดแสดงผล PlayerGui ทุกอัน (Enabled=false) + Topbar + CoreGui และย้ำทุก 15 วิ', optHideCoreGui, setOptHideCoreGui],
                        ['lightWatchdog', 'ลดความถี่เช็ก Watchdog (≥ 15 วิ)', 'ช่วยลด CPU เบื้องหลังเมื่อเปิดหลายจอ', optLightWatchdog, setOptLightWatchdog],
                      ] as const).map(([key, label, sub, val, setter]) => (
                        <div key={key} className="pt-2 border-t border-[#3A271E]/70 space-y-2">
                          <div className="flex items-start justify-between gap-3">
                            <div className="min-w-0">
                              <div className="text-[12px] text-[#FFF8E7]">{label}</div>
                              <div className="text-[10.5px] text-[#A68974]">{sub}</div>
                            </div>
                            <ToggleSwitch
                              checked={val}
                              onChange={(v) => {
                                setter(v);
                                const stateMap = {
                                  potato: optPotatoMode,
                                  gc: optPeriodicGc,
                                  stripTextures: optStripTextures,
                                  stripWorld: optStripWorld,
                                  clearCache: optClearCache,
                                  animations: optDisableAnimations,
                                  scaleDisplay: optScaleDisplay,
                                  disableOverlayPulse: optDisableOverlayPulse,
                                  slowOverlayStats: optSlowOverlayStats,
                                  slowHeartbeat: optSlowHeartbeat,
                                  lockRefreshRate: optLockRefreshRate,
                                  hideCoreGui: optHideCoreGui,
                                  lightWatchdog: optLightWatchdog,
                                };
                                const nextMap = { ...stateMap, [key]: v };
                                setUltraLowMode(
                                  optDisable3d &&
                                    optFpsCapEnabled &&
                                    nextMap.potato &&
                                    nextMap.gc &&
                                    nextMap.stripTextures &&
                                    nextMap.stripWorld &&
                                    nextMap.clearCache &&
                                    nextMap.animations &&
                                    nextMap.scaleDisplay &&
                                    nextMap.disableOverlayPulse &&
                                    nextMap.slowOverlayStats &&
                                    nextMap.slowHeartbeat &&
                                    nextMap.lockRefreshRate &&
                                    nextMap.hideCoreGui &&
                                    nextMap.lightWatchdog
                                );
                              }}
                            />
                          </div>
                          {key === 'scaleDisplay' && (
                            <div className="flex flex-wrap gap-1.5">
                              {[400, 500, 600, 700].map((dpi) => (
                                <button
                                  key={dpi}
                                  type="button"
                                  onClick={() => {
                                    setOptDisplayDpi(dpi);
                                    showToast(
                                      optScaleDisplay
                                        ? `ปรับ DPI หน้าจอเป็น ${dpi} แล้ว`
                                        : `เลือก DPI ${dpi} แล้ว (เปิดสวิตช์เพื่อใช้งาน)`
                                    );
                                  }}
                                  className={`px-3 py-1 rounded-lg text-[10.5px] font-semibold border transition-colors ${
                                    optDisplayDpi === dpi
                                      ? 'border-[#4ADE80] text-[#4ADE80] bg-[#173624]/60'
                                      : 'border-[#4A3227] text-[#A68974]'
                                  }`}
                                >
                                  {dpi}
                                </button>
                              ))}
                            </div>
                          )}
                        </div>
                      ))}
                    </div>

                    {(optScaleDisplay || optDisableAnimations || ultraLowMode) && (
                      <button
                        type="button"
                        onClick={() => showToast('คืนค่าขนาดหน้าจอและอนิเมชันเดิมแล้ว')}
                        className="w-full py-2 rounded-xl border border-[#22D3EE]/60 text-[#22D3EE] text-[12px] font-semibold active:opacity-80"
                      >
                        คืนค่าขนาดหน้าจอและอนิเมชันเดิม
                      </button>
                    )}
                  </div>
                </SundaeCard>
              </div>
            </div>
          )}

          {/* ==================== WORKER: ACCOUNTS ==================== */}
          {deviceMode === 'worker' && workerTab === 'accounts' && (
            <div className="px-4 pt-1.5 space-y-3">
              {/* Top Scan Clones Button (54dp) */}
              <button
                type="button"
                onClick={() => {
                  addLog('SCAN', 'สแกนพบ 3 แอปโคลน • อัปเดตสคริปต์ rejoin_heartbeat.txt แล้ว');
                  showToast('สแกนพบ 3 ตัวโคลน และใส่สคริปต์ .txt แล้ว');
                }}
                className="w-full h-[54px] rounded-full font-bold text-[14.5px] flex items-center justify-center gap-2 cursor-pointer"
                style={{
                  background: 'linear-gradient(90deg, #E09145 0%, #B86B28 100%)',
                  color: '#160D09',
                  boxShadow: '0 6px 16px rgba(224,145,69,0.3)',
                }}
              >
                <Radar className="w-5 h-5" />
                <span>สแกนหาแอปโคลน + ใส่สคริปต์ออโต้</span>
              </button>

              {/* 3-Part Pill Switcher */}
              <div className="rounded-full bg-[#2A1811] border border-[#C68B59]/35 p-1 grid grid-cols-3 gap-1">
                {(
                  [
                    ['clones', 'เลือกจอโคลน'],
                    ['cookie', 'ล็อกอินคุกกี้'],
                    ['vault', 'คลัง 4 หมวด'],
                  ] as const
                ).map(([id, label]) => {
                  const selected = accountsSection === id;
                  return (
                    <button
                      key={id}
                      type="button"
                      onClick={() => setAccountsSection(id)}
                      className="h-[48px] rounded-full text-[11.5px] transition-colors cursor-pointer truncate px-1"
                      style={{
                        background: selected
                          ? 'linear-gradient(90deg, #E09145 0%, #B86B28 100%)'
                          : 'transparent',
                        color: selected ? '#160D09' : '#D7C0AE',
                        fontWeight: selected ? 700 : 500,
                      }}
                    >
                      {label}
                    </button>
                  );
                })}
              </div>

              {accountsSection === 'clones' && (
                <div className="space-y-3">
                  <div className="flex items-center justify-between pt-0.5">
                    <span className="text-[15px] font-bold text-[#FFF8E7]">
                      รายการจอโคลน ({clones.length})
                    </span>
                    <span className="text-[11px] font-mono text-[#4ADE80]">
                      เปิดใช้งาน {enabledClones.length} จอ • มีคุกกี้ {clones.filter((c) => c.hasCookie).length} จอ
                    </span>
                  </div>
                  {clones.map((c) => (
                    <SundaeCard key={c.packageName}>
                      <div className="flex items-center justify-between gap-2">
                        <div className="min-w-0">
                          <div className="text-[14.5px] font-bold text-[#FFF8E7] truncate">
                            {c.username || c.displayLabel}
                          </div>
                          <div className="text-[11.5px] font-mono text-[#A68974] truncate">
                            {c.packageName}
                          </div>
                        </div>
                        <ToggleSwitch
                          checked={c.enabled}
                          onChange={(next) =>
                            setClones((prev) =>
                              prev.map((x) =>
                                x.packageName === c.packageName ? { ...x, enabled: next } : x
                              )
                            )
                          }
                        />
                      </div>
                      <div className="flex items-center gap-2">
                        <button
                          type="button"
                          onClick={() => showToast(`คัดลอกคุกกี้ของ ${c.packageName} แล้ว`)}
                          className="h-9 px-3 rounded-full bg-[#3C2312] text-[#E09145] text-[12px] font-semibold inline-flex items-center gap-1 cursor-pointer"
                        >
                          <Copy className="w-3.5 h-3.5" />
                          <span>คัดลอกคุกกี้</span>
                        </button>
                        <button
                          type="button"
                          onClick={() =>
                            setClones((prev) => prev.filter((x) => x.packageName !== c.packageName))
                          }
                          className="w-9 h-9 rounded-full flex items-center justify-center text-[#FB7185] hover:bg-[#401A21] cursor-pointer ml-auto"
                          aria-label="ลบตัวโคลน"
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      </div>
                    </SundaeCard>
                  ))}
                </div>
              )}

              {accountsSection === 'cookie' && (
                <SundaeCard>
                  <div className="text-[15px] font-bold text-[#FFF8E7]">
                    ล็อกอินด้วย Cookie (หลายจอ)
                  </div>
                  <textarea
                    rows={5}
                    placeholder="วางคุกกี้ 1 บรรทัดต่อ 1 ไอดี (รองรับ id:pass:cookie หรือ cookie ล้วน)"
                    className="w-full rounded-xl bg-[#160D09] border border-[#C68B59]/40 p-3 font-mono text-[11px] text-[#FFF8E7] placeholder:text-[#A68974] focus:outline-none focus:border-[#E09145]"
                  />
                  <button
                    type="button"
                    onClick={() => showToast('ในแอปจริงระบบจะ Inject คุกกี้ผ่าน Root และเปิดเกมตามลำดับ')}
                    className="w-full h-[50px] rounded-full font-bold text-[14px] cursor-pointer"
                    style={{
                      background: 'linear-gradient(90deg, #E09145 0%, #B86B28 100%)',
                      color: '#160D09',
                    }}
                  >
                    ล็อกอินด้วย Cookie
                  </button>
                </SundaeCard>
              )}

              {accountsSection === 'vault' && (
                <VaultCookieView
                  entries={vaultEntries}
                  isSyncConfigured={isSyncConfigured}
                  onAddBulk={handleAddVaultBulk}
                  onMoveCategory={(id, target: VaultCategory) =>
                    setVaultEntries((prev) =>
                      prev.map((e) => (e.id === id ? { ...e, category: target } : e))
                    )
                  }
                  onDelete={(id) => setVaultEntries((prev) => prev.filter((e) => e.id !== id))}
                  onToast={showToast}
                />
              )}
            </div>
          )}

          {/* ==================== MASTER: DASHBOARD ==================== */}
          {deviceMode === 'master' && masterTab === 'dashboard' && (
            <div className="px-4 pt-1.5 space-y-3">
              {/* Hero Summary Card */}
              <SundaeCard borderColor="rgba(74,222,128,0.45)">
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="text-[18px] font-extrabold text-[#4ADE80]">
                      กำลังฟาร์มอยู่ทั้งหมด {inGameCount} จอ
                    </div>
                    <div className="text-[12px] font-medium text-[#E09145] truncate">
                      จอว่างทั้งหมด {freeSlots} จอ • ออนไลน์ 1/1 เครื่อง
                    </div>
                    <div className="text-[11px] font-mono text-[#A68974] truncate">
                      {isSyncConfigured
                        ? `ซิงก์ห้อง ${savedPasscode} พร้อมใช้งาน`
                        : 'ยังไม่ได้ตั้งค่ารหัสห้องซิงก์'}
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => showToast('ซิงก์ข้อมูลจากห้องส่วนตัวสำเร็จ (1 เครื่องคลาวด์)')}
                    className="w-9 h-9 rounded-full flex items-center justify-center text-[#E09145] hover:bg-[#362017] shrink-0 cursor-pointer"
                    aria-label="ซิงก์ข้อมูลล่าสุด"
                  >
                    <RefreshCw className="w-5 h-5" />
                  </button>
                </div>

                {/* 3 Summary Pills matching real MasterDashboardScreen */}
                <button
                  type="button"
                  onClick={() => setMasterTab('vault')}
                  className="w-full text-left cursor-pointer"
                >
                  <div className="grid grid-cols-3 gap-2">
                    {[
                      { label: 'จอว่าง', value: freeSlots, accent: '#67E8F9', bg: '#13313A' },
                      { label: 'ฟาร์มอยู่', value: inGameCount, accent: '#4ADE80', bg: '#173624' },
                      { label: 'ติดยืนยัน', value: verifyEntries.length, accent: '#FACC15', bg: '#3D310E' },
                    ].map((m) => (
                      <div
                        key={m.label}
                        className="rounded-[12px] py-2 text-center"
                        style={{
                          backgroundColor: m.bg,
                          border: `1px solid ${m.accent}55`,
                        }}
                      >
                        <div className="text-[18px] font-extrabold leading-none tabular-nums" style={{ color: m.accent }}>
                          {m.value}
                        </div>
                        <div className="text-[10.5px] text-[#D7C0AE] mt-1">{m.label}</div>
                      </div>
                    ))}
                  </div>
                </button>

                {/* Deploy All Free Slots */}
                <button
                  type="button"
                  onClick={() =>
                    readyEntries.length === 0
                      ? setMasterTab('vault')
                      : showToast(`ส่งคุกกี้เข้าทุกจอว่าง (${Math.min(freeSlots || 1, readyEntries.length)} จอ) แล้ว`)
                  }
                  className="w-full h-[52px] rounded-full font-bold text-[14px] flex items-center justify-center gap-2 cursor-pointer"
                  style={{
                    background: 'linear-gradient(90deg, #E09145 0%, #B86B28 100%)',
                    color: '#160D09',
                  }}
                >
                  <Rocket className="w-[18px] h-[18px]" />
                  <span>
                    {freeSlots > 0 && readyEntries.length > 0
                      ? `ส่งคุกกี้เข้าทุกจอว่าง (${Math.min(freeSlots, readyEntries.length)} จอ)`
                      : readyEntries.length === 0
                        ? 'ไปเติมคุกกี้ในคลัง 4 หมวด'
                        : 'ส่งคุกกี้เข้าทุกจอว่าง (รอจอว่าง)'}
                  </span>
                </button>

                {/* Auto-Send Toggle */}
                <div
                  className="rounded-[14px] px-3 py-2.5 flex items-center gap-2.5"
                  style={{
                    backgroundColor: autoSendOnRequest ? 'rgba(23,54,36,0.55)' : 'rgba(22,13,9,0.45)',
                    border: `1px solid ${
                      autoSendOnRequest ? 'rgba(74,222,128,0.5)' : 'rgba(198,139,89,0.3)'
                    }`,
                  }}
                >
                  <div className="min-w-0 flex-1">
                    <div
                      className="text-[13px] font-bold truncate"
                      style={{ color: autoSendOnRequest ? '#4ADE80' : '#FFF8E7' }}
                    >
                      ส่งคุกกี้อัตโนมัติตามคำขอเครื่องรอง
                    </div>
                    <div className="text-[10.5px] font-mono text-[#D7C0AE] truncate">
                      {autoSendOnRequest
                        ? 'เปิดอยู่ • ขอ N ใบ ส่งให้ N ใบเองทันที (ลบคิวหลังรับ)'
                        : 'ปิดอยู่ • กดปุ่มส่งเองเมื่อต้องการ'}
                    </div>
                  </div>
                  <ToggleSwitch checked={autoSendOnRequest} onChange={setAutoSendOnRequest} />
                </div>

                {/* Start / Stop All Cloud Clones Toggle */}
                <button
                  type="button"
                  onClick={() => {
                    if (isWatchdogRunning) {
                      setIsWatchdogRunning(false);
                      setIsServerRunning(false);
                      addLog('REMOTE', 'ส่งคำสั่งปิดทุกจอ -> ทุกเครื่องคลาวด์');
                      showToast('ส่งคำสั่งปิดทุกจอ -> ทุกเครื่องคลาวด์แล้ว');
                    } else {
                      setIsWatchdogRunning(true);
                      setIsServerRunning(true);
                      addLog('REMOTE', 'ส่งคำสั่งเปิดทุกจอ -> ทุกเครื่องคลาวด์');
                      showToast('ส่งคำสั่งเปิดทุกจอ -> ทุกเครื่องคลาวด์แล้ว');
                    }
                  }}
                  className={`w-full h-[50px] rounded-full font-bold text-[13.5px] flex items-center justify-center gap-1.5 cursor-pointer border transition-colors ${
                    isWatchdogRunning
                      ? 'bg-[#401A21] text-[#FB7185] border-[#FB7185]/45'
                      : 'bg-[#173624] text-[#4ADE80] border-[#4ADE80]/45'
                  }`}
                >
                  {isWatchdogRunning ? (
                    <>
                      <Square className="w-[16px] h-[16px] fill-current" />
                      <span>ปิดทุกจอ</span>
                    </>
                  ) : (
                    <>
                      <Play className="w-[18px] h-[18px] fill-current" />
                      <span>เปิดทุกจอ</span>
                    </>
                  )}
                </button>

                {/* Logout All Cloud Clones */}
                {pendingLogoutAll === 'all' ? (
                  <div className="rounded-[14px] bg-[#401A21]/80 border border-[#FB7185]/45 p-2.5 space-y-2">
                    <div className="text-[11.5px] text-[#FFF8E7] text-center">
                      ล้างคุกกี้ทุกจอและย้ายไอดีกลับหมวด &apos;พร้อมใช้งาน&apos;?
                    </div>
                    <div className="grid grid-cols-2 gap-2">
                      <button
                        type="button"
                        onClick={() => setPendingLogoutAll(null)}
                        className="h-[38px] rounded-full bg-[#362017] text-[#D7C0AE] text-[12px] font-semibold cursor-pointer"
                      >
                        ยกเลิก
                      </button>
                      <button
                        type="button"
                        onClick={() => handleLogoutAll('ทุกเครื่องคลาวด์')}
                        className="h-[38px] rounded-full bg-[#FB7185] text-[#160D09] text-[12px] font-bold cursor-pointer"
                      >
                        ยืนยันออกทั้งหมด
                      </button>
                    </div>
                  </div>
                ) : (
                  <button
                    type="button"
                    onClick={() => setPendingLogoutAll('all')}
                    className="w-full h-[46px] rounded-full bg-[#401A21]/85 border border-[#FB7185]/35 text-[#FB7185] font-semibold text-[13px] flex items-center justify-center gap-1.5 cursor-pointer hover:bg-[#52222B]"
                  >
                    <LogOut className="w-[16px] h-[16px]" />
                    <span>ออกจากระบบทั้งหมด</span>
                  </button>
                )}
              </SundaeCard>

              <div className="px-1 pt-1 text-[15px] font-bold text-[#FFF8E7]">
                เครื่องคลาวด์โฟน (1)
              </div>

              <SundaeCard>
                <div className="flex items-center justify-between gap-2">
                  <div className="min-w-0">
                    <div className="text-[15px] font-bold text-[#FFF8E7] truncate">{savedDeviceName}</div>
                    <div className="text-[12px] text-[#A68974]">
                      ว่าง {freeSlots} จอ • รัน {inGameCount + waitingCount}/{enabledClones.length}
                    </div>
                  </div>
                  <span className="rounded-full px-2.5 py-1 text-[11px] font-bold bg-[#173624] text-[#4ADE80] border border-[#4ADE80]/40 shrink-0">
                    Online
                  </span>
                </div>

                {/* Worker Start / Stop Toggle */}
                <button
                  type="button"
                  onClick={() => {
                    if (isWatchdogRunning) {
                      setIsWatchdogRunning(false);
                      setIsServerRunning(false);
                      addLog('REMOTE', `ส่งคำสั่งปิด -> ${savedDeviceName}`);
                      showToast(`ส่งคำสั่งปิดไปที่ ${savedDeviceName} แล้ว`);
                    } else {
                      setIsWatchdogRunning(true);
                      setIsServerRunning(true);
                      addLog('REMOTE', `ส่งคำสั่งเปิด -> ${savedDeviceName}`);
                      showToast(`ส่งคำสั่งเปิดไปที่ ${savedDeviceName} แล้ว`);
                    }
                  }}
                  className={`w-full h-[46px] rounded-full font-bold text-[13px] flex items-center justify-center gap-1.5 cursor-pointer border transition-colors ${
                    isWatchdogRunning
                      ? 'bg-[#401A21] text-[#FB7185] border-[#FB7185]/45'
                      : 'bg-[#173624] text-[#4ADE80] border-[#4ADE80]/45'
                  }`}
                >
                  {isWatchdogRunning ? (
                    <>
                      <Square className="w-[15px] h-[15px] fill-current" />
                      <span>ปิด</span>
                    </>
                  ) : (
                    <>
                      <Play className="w-[16px] h-[16px] fill-current" />
                      <span>เปิด</span>
                    </>
                  )}
                </button>

                {/* Clone Slot Status Chips */}
                {enabledClones.length > 0 && (
                  <div className="flex gap-1.5 overflow-x-auto pb-0.5">
                    {enabledClones.map((slot) => {
                      const chip =
                        slot.status === 'IN_GAME'
                          ? { label: 'ฟาร์ม', color: '#4ADE80', bg: '#173624' }
                          : slot.status === 'WAITING'
                            ? { label: 'กำลังเปิด', color: '#FACC15', bg: '#3D310E' }
                            : slot.status === 'NEED_VERIFY'
                              ? { label: 'ติดยืนยัน', color: '#FB7185', bg: '#401A21' }
                              : { label: 'ว่าง', color: '#A68974', bg: 'rgba(22,13,9,0.55)' };
                      return (
                        <div
                          key={slot.packageName}
                          className="rounded-[12px] px-2.5 py-1.5 shrink-0"
                          style={{
                            backgroundColor: chip.bg,
                            border: `1px solid ${chip.color}66`,
                          }}
                        >
                          <div className="text-[11px] font-bold text-[#FFF8E7] whitespace-nowrap">
                            {slot.username || slot.packageName.split('.').pop()}
                          </div>
                          <div className="text-[10px] font-medium" style={{ color: chip.color }}>
                            {chip.label}
                          </div>
                        </div>
                      );
                    })}
                  </div>
                )}

                {/* Active Slots with Remote Logout */}
                {(() => {
                  const activeSlots = enabledClones.filter(
                    (c) => c.status === 'IN_GAME' || c.status === 'WAITING'
                  );
                  if (activeSlots.length === 0) return null;
                  return (
                    <div className="space-y-1.5">
                      {activeSlots.map((slot) => (
                        <div
                          key={`row_${slot.packageName}`}
                          className="rounded-[12px] bg-[#160D09]/45 pl-3 pr-1.5 py-1.5 flex items-center justify-between gap-2"
                        >
                          <div className="text-[12px] truncate flex-1 text-[#FFF8E7]">
                            {slot.username || slot.packageName.split('.').pop()} •{' '}
                            {slot.status === 'WAITING' ? 'กำลังเปิด' : 'กำลังรัน'}
                          </div>
                          <button
                            type="button"
                            disabled={!!loggingOutPkgs[slot.packageName]}
                            onClick={() => {
                              if (loggingOutPkgs[slot.packageName]) return;
                              const pkg = slot.packageName;
                              const label = slot.username || pkg;
                              setLoggingOutPkgs((prev) => ({ ...prev, [pkg]: true }));
                              window.setTimeout(() => {
                                setClones((prev) =>
                                  prev.map((c) =>
                                    c.packageName === pkg
                                      ? { ...c, status: 'DISCONNECTED', lastSignalSec: null }
                                      : c
                                  )
                                );
                                setLoggingOutPkgs((prev) => {
                                  const next = { ...prev };
                                  delete next[pkg];
                                  return next;
                                });
                                addLog('REMOTE', `สั่งล็อกเอาต์ ${label} และคืนจอว่างแล้ว`);
                                showToast(`ส่งคำสั่งล็อกเอาต์ ${label} แล้ว`);
                              }, 1000);
                            }}
                            className="h-[38px] px-3 rounded-full bg-[#401A21] text-[#FB7185] text-[12px] font-semibold flex items-center gap-1 shrink-0 cursor-pointer hover:bg-[#52222B] disabled:opacity-60"
                          >
                            <LogOut className="w-3.5 h-3.5" />
                            <span>{loggingOutPkgs[slot.packageName] ? 'กำลังออก...' : 'สั่งออก'}</span>
                          </button>
                        </div>
                      ))}

                      {pendingLogoutAll === 'worker' ? (
                        <div className="rounded-[12px] bg-[#401A21]/80 border border-[#FB7185]/45 p-2 space-y-1.5">
                          <div className="text-[11px] text-[#FFF8E7] text-center">
                            ยืนยันออกจากระบบ {savedDeviceName} ทั้ง {activeSlots.length} จอ?
                          </div>
                          <div className="grid grid-cols-2 gap-1.5">
                            <button
                              type="button"
                              onClick={() => setPendingLogoutAll(null)}
                              className="h-[36px] rounded-full bg-[#362017] text-[#D7C0AE] text-[11.5px] font-semibold cursor-pointer"
                            >
                              ยกเลิก
                            </button>
                            <button
                              type="button"
                              onClick={() => handleLogoutAll(savedDeviceName)}
                              className="h-[36px] rounded-full bg-[#FB7185] text-[#160D09] text-[11.5px] font-bold cursor-pointer"
                            >
                              ยืนยัน
                            </button>
                          </div>
                        </div>
                      ) : (
                        <button
                          type="button"
                          onClick={() => setPendingLogoutAll('worker')}
                          className="w-full h-[42px] rounded-full bg-[#401A21]/85 border border-[#FB7185]/35 text-[#FB7185] text-[12.5px] font-semibold flex items-center justify-center gap-1.5 cursor-pointer hover:bg-[#52222B]"
                        >
                          <LogOut className="w-3.5 h-3.5" />
                          <span>ออกจากระบบทั้งหมด ({activeSlots.length} จอ)</span>
                        </button>
                      )}
                    </div>
                  );
                })()}
              </SundaeCard>
            </div>
          )}

          {/* ==================== MASTER: VAULT ==================== */}
          {deviceMode === 'master' && masterTab === 'vault' && (
            <div className="px-4 pt-1.5">
              <VaultCookieView
                entries={vaultEntries}
                isSyncConfigured={isSyncConfigured}
                onAddBulk={handleAddVaultBulk}
                onMoveCategory={(id, target: VaultCategory) =>
                  setVaultEntries((prev) =>
                    prev.map((e) => (e.id === id ? { ...e, category: target } : e))
                  )
                }
                onDelete={(id) => setVaultEntries((prev) => prev.filter((e) => e.id !== id))}
                onToast={showToast}
              />
            </div>
          )}

          {/* ==================== MASTER: SETTINGS ==================== */}
          {deviceMode === 'master' && masterTab === 'settings' && (
            <div className="px-4 pt-1.5 space-y-3.5">
              {/* 1. Master Sync Card (Passcode Only, NO URL input!) */}
              <SundaeCard>
                <div className="flex items-center gap-2">
                  <Wifi className="w-5 h-5 text-[#E09145]" />
                  <span className="text-[15px] font-bold text-[#FFF8E7]">
                    ตั้งค่าซิงก์เครื่องหลัก (Firebase)
                  </span>
                </div>
                <div className="text-[12px] text-[#A68974]">
                  ใส่แค่รหัสห้องซิงก์ส่วนตัว • ข้อมูลทั้งหมดถูกซิงก์ภายใต้ /vault/{'{passcode}'}/ แยกเฉพาะของคุณเอง
                </div>
                <div className="space-y-1">
                  <label className="text-[11px] text-[#D7C0AE]">
                    รหัสห้องซิงก์ส่วนตัว (Personal Sync Passcode)
                  </label>
                  <input
                    type="text"
                    value={syncPasscode}
                    onChange={(e) => setSyncPasscode(e.target.value)}
                    placeholder="เช่น myfarm_2026"
                    className="w-full h-[46px] rounded-xl bg-[#160D09] border border-[#C68B59]/40 px-3 text-[13px] text-[#FFF8E7] focus:outline-none focus:border-[#E09145]"
                  />
                </div>
                <div className="space-y-1">
                  <label className="text-[11px] text-[#D7C0AE]">
                    ชื่อเครื่องหลัก (Device Name)
                  </label>
                  <input
                    type="text"
                    value={deviceName}
                    onChange={(e) => setDeviceName(e.target.value)}
                    placeholder="เช่น Master-01"
                    className="w-full h-[46px] rounded-xl bg-[#160D09] border border-[#C68B59]/40 px-3 text-[13px] text-[#FFF8E7] focus:outline-none focus:border-[#E09145]"
                  />
                </div>
                <div className="grid grid-cols-2 gap-2">
                  <button
                    type="button"
                    disabled={!hasSyncChanges}
                    onClick={() => {
                      setSavedPasscode(syncPasscode);
                      setSavedDeviceName(deviceName);
                      showToast('บันทึกค่าซิงก์แล้ว');
                    }}
                    className="h-[48px] rounded-full font-bold text-[13px] flex items-center justify-center gap-1.5 cursor-pointer disabled:opacity-55"
                    style={{
                      background: hasSyncChanges
                        ? 'linear-gradient(90deg, #E09145 0%, #B86B28 100%)'
                        : 'linear-gradient(90deg, #4B372B 0%, #3E2D22 100%)',
                      color: hasSyncChanges ? '#160D09' : '#D7C0AE',
                    }}
                  >
                    <Save className="w-4 h-4" />
                    <span>{hasSyncChanges ? 'บันทึกค่าซิงก์' : 'บันทึกแล้ว'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setSavedPasscode(syncPasscode);
                      setSavedDeviceName(deviceName);
                      showToast('เชื่อมต่อ Firebase พร้อมใช้งาน');
                    }}
                    className="h-[48px] rounded-full border border-[#E09145]/60 text-[#E09145] font-semibold text-[13px] cursor-pointer"
                  >
                    ทดสอบเชื่อมต่อ
                  </button>
                </div>
              </SundaeCard>

              {/* 2. Remote Cloud Config Card */}
              <SundaeCard borderColor="rgba(224,145,69,0.35)">
                <div className="flex items-center gap-2">
                  <Sliders className="w-5 h-5 text-[#E09145]" />
                  <span className="text-[15px] font-bold text-[#FFF8E7]">
                    ควบคุมการตั้งค่าคลาวด์จากระยะไกล
                  </span>
                </div>
                <div className="text-[12px] text-[#A68974]">
                  ปรับค่าครั้งเดียวแล้วส่งไปยังเครื่องฟาร์ม (Cloud Worker) ทุกเครื่องอัตโนมัติ
                </div>
                <div
                  className="rounded-xl px-3 py-2 text-[11px] font-bold"
                  style={{
                    backgroundColor: defaultPlaceId ? '#173624' : '#362017',
                    color: defaultPlaceId ? '#4ADE80' : '#A68974',
                    border: `1px solid ${
                      defaultPlaceId ? 'rgba(74,222,128,0.5)' : 'rgba(198,139,89,0.25)'
                    }`,
                  }}
                >
                  {defaultPlaceId
                    ? `✓ เลขแมพที่บันทึกถาวร: ${defaultPlaceId}${defaultVipLink ? ' • มีลิงก์ VIP' : ''}`
                    : 'ยังไม่ได้บันทึกเลขแมพสำหรับส่งให้เครื่องรอง'}
                </div>

                <input
                  type="text"
                  value={defaultPlaceId}
                  onChange={(e) => setDefaultPlaceId(e.target.value.replace(/\D/g, ''))}
                  placeholder="เลขแมพ (Place ID) ส่งให้เครื่องรองทุกเครื่อง"
                  className="w-full h-[46px] rounded-xl bg-[#160D09] border border-[#C68B59]/40 px-3 font-mono text-[12px] text-[#FFF8E7] focus:outline-none focus:border-[#E09145]"
                />
                <input
                  type="text"
                  value={defaultVipLink}
                  onChange={(e) => setDefaultVipLink(e.target.value)}
                  placeholder="ลิงก์ VIP Server (ไม่บังคับ)"
                  className="w-full h-[46px] rounded-xl bg-[#160D09] border border-[#C68B59]/40 px-3 font-mono text-[12px] text-[#FFF8E7] placeholder:text-[#A68974] focus:outline-none focus:border-[#E09145]"
                />

                <div className="space-y-1.5">
                  <div className="text-[13px] font-semibold text-[#E09145]">
                    สคริปต์ฟาร์ม (Custom Lua Script)
                  </div>
                  <textarea
                    value={customScript}
                    onChange={(e) => setCustomScript(e.target.value)}
                    rows={4}
                    placeholder="-- วางสคริปต์ที่ต้องการส่งให้เครื่องคลาวด์ทุกเครื่อง"
                    className="w-full rounded-xl bg-[#160D09] border border-[#C68B59]/40 p-3 font-mono text-[11px] text-[#FFF8E7] placeholder:text-[#A68974] focus:outline-none focus:border-[#E09145]"
                  />
                </div>

                <hr className="border-[#C68B59]/20" />
                <SliderRow label="รอบการเช็กสถานะ" value={checkInterval} min={3} max={120} onChange={setCheckInterval} />
                <hr className="border-[#C68B59]/20" />
                <SliderRow label="เวลาตัดหลุด (Timeout)" value={disconnectTimeout} min={10} max={300} onChange={setDisconnectTimeout} />
                <hr className="border-[#C68B59]/20" />
                <SliderRow label="หน่วงเวลาเปิดทีละจอ" value={launchDelay} min={1} max={60} onChange={setLaunchDelay} />
                <hr className="border-[#C68B59]/20" />

                <div className="space-y-2.5">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[13px] font-medium text-[#FFF8E7]">
                      เปิด/ปิดระบบจัดเรียงจอ (Auto-Tile)
                    </span>
                    <ToggleSwitch checked={autoTileWindows} onChange={setAutoTileWindows} />
                  </div>
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[13px] font-medium text-[#FFF8E7]">
                      กราฟิกต่ำสุดอัตโนมัติ (Quality 1)
                    </span>
                    <ToggleSwitch checked={autoLowGraphics} onChange={setAutoLowGraphics} />
                  </div>
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[13px] font-medium text-[#FFF8E7]">
                      ปิดเสียงเกมอัตโนมัติ (Mute Audio)
                    </span>
                    <ToggleSwitch checked={autoMuteAudio} onChange={setAutoMuteAudio} />
                  </div>
                </div>

                <hr className="border-[#C68B59]/20" />
                <div className="text-[13px] font-bold text-[#4ADE80]">
                  ลดภาระเครื่อง (CPU / GPU / RAM)
                </div>

                <div className="space-y-2">
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <div className="text-[12px] text-[#FFF8E7]">ปิดเรนเดอร์ภาพ 3D (Set3dRenderingEnabled)</div>
                      <div className="text-[10.5px] text-[#A68974]">ลดภาระ GPU/แบตสูงสุด สคริปต์ยังรันปกติ</div>
                    </div>
                    <ToggleSwitch
                      checked={optDisable3d}
                      onChange={(v) => {
                        setOptDisable3d(v);
                        setUltraLowMode(
                          v && optFpsCapEnabled && optPotatoMode && optPeriodicGc && optStripTextures && optStripWorld && optClearCache && optDisableAnimations && optScaleDisplay && optDisableOverlayPulse && optSlowOverlayStats && optSlowHeartbeat && optLockRefreshRate && optHideCoreGui && optLightWatchdog
                        );
                      }}
                    />
                  </div>

                  <div className="pt-2 border-t border-[#3A271E]/70 space-y-2">
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <div className="text-[12px] text-[#FFF8E7]">ล็อก FPS เอง (setfpscap)</div>
                        <div className="text-[10.5px] text-[#A68974]">
                          กรอกจำนวน FPS ที่ต้องการส่งให้ทุกเครื่อง (1–240)
                        </div>
                      </div>
                      <ToggleSwitch
                        checked={optFpsCapEnabled}
                        onChange={(v) => {
                          setOptFpsCapEnabled(v);
                          setUltraLowMode(
                            optDisable3d && v && optPotatoMode && optPeriodicGc && optStripTextures && optStripWorld && optClearCache && optDisableAnimations && optScaleDisplay && optDisableOverlayPulse && optSlowOverlayStats && optSlowHeartbeat && optLockRefreshRate && optHideCoreGui && optLightWatchdog
                          );
                        }}
                      />
                    </div>
                    <div className="flex items-center gap-2">
                      <input
                        type="text"
                        inputMode="numeric"
                        value={fpsCapDraft}
                        onChange={(e) => {
                          const clean = e.target.value.replace(/\D/g, '').slice(0, 3);
                          setFpsCapDraft(clean);
                          const n = parseInt(clean, 10);
                          if (!Number.isNaN(n)) {
                            setOptFpsCapValue(Math.max(1, Math.min(240, n)));
                          }
                        }}
                        placeholder="5"
                        aria-label="จำนวน FPS (1–240)"
                        className="flex-1 min-w-0 px-3 py-1.5 rounded-lg bg-[#160D09] border border-[#5C3D2E] text-[12.5px] font-mono text-[#FFF8E7] focus:outline-none focus:border-[#4ADE80]"
                      />
                      <button
                        type="button"
                        onClick={() => {
                          const parsed = Math.max(1, Math.min(240, parseInt(fpsCapDraft || `${optFpsCapValue}`, 10) || 15));
                          setOptFpsCapValue(parsed);
                          setFpsCapDraft(String(parsed));
                          showToast(`ตั้งค่า FPS = ${parsed} สำหรับส่งไปคลาวด์แล้ว`);
                        }}
                        className="px-3.5 py-1.5 rounded-lg bg-[#173624] text-[#4ADE80] text-[12px] font-semibold active:opacity-80 shrink-0"
                      >
                        บันทึก
                      </button>
                    </div>
                    <div className="flex flex-wrap gap-1.5">
                      {[3, 5, 10, 15, 20, 30, 60].map((preset) => (
                        <button
                          key={preset}
                          type="button"
                          onClick={() => {
                            setOptFpsCapValue(preset);
                            setFpsCapDraft(String(preset));
                            showToast(`ตั้งค่า FPS = ${preset} แล้ว`);
                          }}
                          className={`px-2 py-1 rounded-lg text-[10.5px] font-semibold border transition-colors ${
                            optFpsCapValue === preset
                              ? 'border-[#4ADE80] text-[#4ADE80] bg-[#173624]/60'
                              : 'border-[#4A3227] text-[#A68974]'
                          }`}
                        >
                          {preset} FPS
                        </button>
                      ))}
                    </div>
                  </div>

                  {([
                    ['potato', 'Potato Mode (ลดวัสดุ/ปิดเงา/เอฟเฟกต์)', 'SmoothPlastic และปิด Decal/Texture/Particle', optPotatoMode, setOptPotatoMode],
                    ['gc', 'ล้างแรม Lua อัตโนมัติ (collectgarbage)', 'คืนหน่วยความจำที่ไม่ได้ใช้ทุก 30 วินาที', optPeriodicGc, setOptPeriodicGc],
                    ['stripTextures', 'ล้างเทกซ์เจอร์ & เสื้อผ้า/ของประดับ + ปิดเสียงในแมพ (Lua)', 'ล้าง TextureID, ลบ Shirt/Pants/Accessory และหยุดเสียง Sound', optStripTextures, setOptStripTextures],
                    ['stripWorld', 'ลบ Sky/Atmosphere/Clouds + ปิดหญ้า/น้ำ (Lua)', 'บังคับ Compatibility, Brightness 0 และลดเอฟเฟกต์ Lighting/Terrain', optStripWorld, setOptStripWorld],
                    ['clearCache', 'ล้างแคชตัวโคลนอัตโนมัติ (Root)', 'ลบเฉพาะ cache/code_cache/logs/http ไม่แตะคุกกี้หรือสคริปต์', optClearCache, setOptClearCache],
                    ['animations', 'ปิดอนิเมชันระบบ Android (Root)', 'ตั้งค่า scale อนิเมชันหน้าต่างเป็น 0', optDisableAnimations, setOptDisableAnimations],
                    ['scaleDisplay', `ปรับ DPI หน้าจอ (${optDisplayDpi} dp) (Root)`, 'คำนวณ wm density จากขนาดจอจริง (เหมือนตัวเลือกนักพัฒนา • คืนค่าเมื่อปิด)', optScaleDisplay, setOptScaleDisplay],
                    ['disableOverlayPulse', 'ปิดอนิเมชันกระพริบจุดบนแถบลอย', 'ลดการใช้ CPU วาด UI ต่อเนื่องของแถบสถานะ Ice Cream', optDisableOverlayPulse, setOptDisableOverlayPulse],
                    ['slowOverlayStats', 'ลดความถี่อ่านค่า CPU & แถบลอย (10 วิ / 3 วิ)', 'ลดการเรียกคำสั่ง su เพื่ออ่าน /proc/stat ถี่เกินไป', optSlowOverlayStats, setOptSlowOverlayStats],
                    ['slowHeartbeat', 'ลดความถี่ Heartbeat ในเกม (15 วิ)', 'ลดโหลด HTTP :8080 และ Lua ลง 3 เท่า (ยังต่ำกว่าตัดหลุด 90 วิ)', optSlowHeartbeat, setOptSlowHeartbeat],
                    ['lockRefreshRate', 'ล็อก Refresh Rate จอเหลือ 60Hz (Root)', 'ลดความร้อน/GPU บนแท็บเล็ต 90Hz/120Hz (คืนค่าเดิมตอนกด Stop)', optLockRefreshRate, setOptLockRefreshRate],
                    ['hideCoreGui', 'ซ่อน UI เกมทั้งหมด/CoreGui + ย้ำปิด 3D (Lua)', 'ปิดแสดงผล PlayerGui ทุกอัน (Enabled=false) + Topbar + CoreGui และย้ำทุก 15 วิ', optHideCoreGui, setOptHideCoreGui],
                    ['lightWatchdog', 'ลดความถี่เช็ก Watchdog (≥ 15 วิ)', 'ช่วยลด CPU เบื้องหลังเมื่อเปิดหลายจอ', optLightWatchdog, setOptLightWatchdog],
                  ] as const).map(([key, label, sub, val, setter]) => (
                    <div key={`master_${key}`} className="pt-2 border-t border-[#3A271E]/70 space-y-2">
                      <div className="flex items-start justify-between gap-3">
                        <div className="min-w-0">
                          <div className="text-[12px] text-[#FFF8E7]">{label}</div>
                          <div className="text-[10.5px] text-[#A68974]">{sub}</div>
                        </div>
                        <ToggleSwitch
                          checked={val}
                          onChange={(v) => {
                            setter(v);
                            const nextMap = {
                              potato: optPotatoMode,
                              gc: optPeriodicGc,
                              stripTextures: optStripTextures,
                              stripWorld: optStripWorld,
                              clearCache: optClearCache,
                              animations: optDisableAnimations,
                              scaleDisplay: optScaleDisplay,
                              disableOverlayPulse: optDisableOverlayPulse,
                              slowOverlayStats: optSlowOverlayStats,
                              slowHeartbeat: optSlowHeartbeat,
                              lockRefreshRate: optLockRefreshRate,
                              hideCoreGui: optHideCoreGui,
                              lightWatchdog: optLightWatchdog,
                              [key]: v,
                            };
                            setUltraLowMode(
                              optDisable3d &&
                                optFpsCapEnabled &&
                                nextMap.potato &&
                                nextMap.gc &&
                                nextMap.stripTextures &&
                                nextMap.stripWorld &&
                                nextMap.clearCache &&
                                nextMap.animations &&
                                nextMap.scaleDisplay &&
                                nextMap.disableOverlayPulse &&
                                nextMap.slowOverlayStats &&
                                nextMap.slowHeartbeat &&
                                nextMap.lockRefreshRate &&
                                nextMap.hideCoreGui &&
                                nextMap.lightWatchdog
                            );
                          }}
                        />
                      </div>
                      {key === 'scaleDisplay' && (
                        <div className="flex flex-wrap gap-1.5">
                          {[400, 500, 600, 700].map((dpi) => (
                            <button
                              key={`master_dpi_${dpi}`}
                              type="button"
                              onClick={() => {
                                setOptDisplayDpi(dpi);
                                showToast(`เลือก DPI ${dpi} สำหรับส่งไปคลาวด์แล้ว`);
                              }}
                              className={`px-3 py-1 rounded-lg text-[10.5px] font-semibold border transition-colors ${
                                optDisplayDpi === dpi
                                  ? 'border-[#4ADE80] text-[#4ADE80] bg-[#173624]/60'
                                  : 'border-[#4A3227] text-[#A68974]'
                              }`}
                            >
                              {dpi}
                            </button>
                          ))}
                        </div>
                      )}
                    </div>
                  ))}
                </div>

                <hr className="border-[#C68B59]/20" />

                <button
                  type="button"
                  onClick={() =>
                    showToast('บันทึกถาวร และส่งการตั้งค่าไปเครื่องรองทุกเครื่องแล้ว!')
                  }
                  className="w-full h-[54px] rounded-full font-bold text-[14px] flex items-center justify-center gap-2 cursor-pointer"
                  style={{
                    background: 'linear-gradient(90deg, #E09145 0%, #B86B28 100%)',
                    color: '#160D09',
                  }}
                >
                  <CloudUpload className="w-5 h-5" />
                  <span>อัปเดตการตั้งค่าไปยังคลาวด์ทุกเครื่อง</span>
                </button>
              </SundaeCard>
            </div>
          )}
        </div>

        {/* Floating Snackbar positioned above FloatingSundaeNavBar */}
        {toast && (
          <div className="absolute left-4 right-4 bottom-[86px] z-40 rounded-[18px] bg-[#362017] border border-[#C68B59]/45 px-4 py-2.5 text-[12.5px] text-[#FFF8E7] shadow-xl">
            {toast}
          </div>
        )}

        {/* Draggable Floating Status Overlay (exact mirror of FloatingStatusOverlay.kt) */}
        {isWatchdogRunning && enableOverlay && showOverlayBar && (
          <FloatingStatusOverlayPreview
            clones={enabledClones}
            disablePulse={optDisableOverlayPulse}
            cpuPercent={Math.min(95, 18 + enabledClones.length * 8 + (optDisable3d ? 0 : 18))}
            ramPercent={Math.min(94, 42 + enabledClones.length * 7)}
            onClose={() => {
              setShowOverlayBar(false);
              setIsWatchdogRunning(false);
              setIsServerRunning(false);
              addLog('OVERLAY', 'ปิดหน้าต่างแท็บสถานะ และหยุดระบบเฝ้าดูแล้ว');
              showToast('ปิดแถบลอยสถานะและหยุด Watchdog แล้ว');
            }}
          />
        )}

        {/* Exact Floating Rounded Dark Chocolate Navigation Bar */}
        <SundaeNavBar
          items={deviceMode === 'master' ? MASTER_NAV : WORKER_NAV}
          selectedId={deviceMode === 'master' ? masterTab : workerTab}
          onSelect={(id) => {
            if (deviceMode === 'master') setMasterTab(id as MasterTab);
            else setWorkerTab(id as WorkerTab);
          }}
        />
      </div>

      <ScriptPreviewModal
        isOpen={showScriptModal}
        code={previewCode}
        fileName="rejoin_heartbeat.txt"
        onClose={() => setShowScriptModal(false)}
      />

      {showStartPicker && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/65 p-4">
          <div className="w-full max-w-[360px] rounded-2xl bg-[#241610] border border-[#C68B59]/40 p-4 shadow-2xl space-y-3">
            <div>
              <div className="text-[16px] font-bold text-[#FFF8E7]">
                เลือกจอที่จะเปิด (Start)
              </div>
              <div className="text-[12px] text-[#A68974] mt-0.5">
                เลือกแล้ว {selectedStartPkgs.length}/{enabledClones.length} จอ
              </div>
            </div>

            <div className="flex items-center gap-2 border-b border-[#3A271E] pb-2">
              <button
                type="button"
                onClick={() => setSelectedStartPkgs(enabledClones.map((c) => c.packageName))}
                className="flex-1 py-1.5 rounded-lg text-[12px] font-semibold text-[#4ADE80] hover:bg-[#173624]/50"
              >
                เลือกทั้งหมด
              </button>
              <button
                type="button"
                onClick={() => setSelectedStartPkgs([])}
                className="flex-1 py-1.5 rounded-lg text-[12px] font-semibold text-[#FBBF24] hover:bg-[#3A271E]/60"
              >
                ล้างทั้งหมด
              </button>
            </div>

            <div className="max-h-[260px] overflow-y-auto space-y-1.5 pr-1">
              {enabledClones.map((clone) => {
                const checked = selectedStartPkgs.includes(clone.packageName);
                return (
                  <button
                    key={clone.packageName}
                    type="button"
                    onClick={() =>
                      setSelectedStartPkgs((prev) =>
                        checked
                          ? prev.filter((p) => p !== clone.packageName)
                          : [...prev, clone.packageName]
                      )
                    }
                    className={`w-full flex items-center gap-2.5 p-2.5 rounded-xl border text-left transition-colors ${
                      checked
                        ? 'bg-[#362017] border-[#4ADE80]/55'
                        : 'bg-[#1A100C] border-[#3A271E]'
                    }`}
                  >
                    <span
                      className={`w-4 h-4 rounded flex items-center justify-center text-[11px] font-bold shrink-0 ${
                        checked
                          ? 'bg-[#4ADE80] text-[#160D09]'
                          : 'border border-[#A68974]'
                      }`}
                    >
                      {checked ? '✓' : ''}
                    </span>
                    <div className="min-w-0 flex-1">
                      <div className="text-[13px] font-semibold text-[#FFF8E7] truncate">
                        {clone.username || clone.displayLabel}
                      </div>
                      <div className="text-[11px] font-mono text-[#A68974] truncate">
                        {clone.packageName}
                      </div>
                    </div>
                  </button>
                );
              })}
            </div>

            <div className="flex items-center justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={() => setShowStartPicker(false)}
                className="px-4 py-2 rounded-xl text-[13px] text-[#A68974] hover:text-[#FFF8E7]"
              >
                ยกเลิก
              </button>
              <button
                type="button"
                disabled={selectedStartPkgs.length === 0}
                onClick={handleConfirmStartSelected}
                className="px-4 py-2 rounded-xl text-[13px] font-bold bg-[#4ADE80] text-[#160D09] disabled:opacity-40"
              >
                เริ่มเปิด ({selectedStartPkgs.length} จอ)
              </button>
            </div>
          </div>
        </div>
      )}

      {showApkInstaller && (
        <div
          className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4"
          onClick={() => setShowApkInstaller(false)}
        >
          <div
            className="w-full max-w-[380px] rounded-[20px] border border-[#C68B59]/45 bg-[#1B110D] p-4 space-y-3"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center gap-2">
              <Download className="w-5 h-5 text-[#4ADE80]" />
              <div className="text-[16px] font-bold text-[#FFF8E7]">ติดตั้งตัวโคลน</div>
            </div>

            <p className="text-[12px] leading-[17px] text-[#D7C0AE]">
              เลือกไฟล์ .apk ในเครื่อง (เลือกพร้อมกันหลายไฟล์ได้) หรือวางลิงก์ดาวน์โหลดตรง ติดตั้งผ่าน Root (pm install -r -d)
            </p>

            <label className="w-full h-[46px] rounded-xl border border-[#4ADE80]/65 text-[#4ADE80] text-[13px] font-semibold flex items-center justify-center gap-2 cursor-pointer hover:bg-[#4ADE80]/10 transition-colors">
              <FolderOpen className="w-4 h-4" />
              <span>เลือกไฟล์ APK (ติดตั้งทั้งหมด)</span>
              <input
                type="file"
                accept=".apk,application/vnd.android.package-archive"
                multiple
                className="hidden"
                onChange={(e) => {
                  const files = Array.from(e.target.files ?? []);
                  if (files.length === 0) return;
                  const msg = `พรีวิว: เตรียมติดตั้ง ${files.length} ไฟล์ (${files[0].name})${apkUninstallFirst ? ' • ลบตัวเก่าก่อนลงใหม่' : ''}${apkStopAndRescan ? ' • ปิดตัวโคลนและสแกนใหม่หลังติดตั้ง' : ''}`;
                  setApkStatusText(msg);
                  addLog('APK', msg);
                  showToast(`พรีวิว: เลือก ${files.length} ไฟล์ APK แล้ว (ติดตั้งจริงบนแอป Android)`);
                  e.target.value = '';
                }}
              />
            </label>

            <div className="space-y-1">
              <label className="text-[11px] text-[#D7C0AE]">หรือวางลิงก์ APK (https://...)</label>
              <input
                type="url"
                value={apkUrlInput}
                onChange={(e) => setApkUrlInput(e.target.value)}
                placeholder="https://example.com/app.apk"
                className="w-full h-[42px] px-3 rounded-xl bg-[#2C1B13] border border-[#C68B59]/45 text-[13px] text-[#FFF8E7] placeholder:text-[#8E7360] outline-none focus:border-[#E09145]"
              />
            </div>

            <label className="flex items-center gap-2 text-[12px] text-[#FFF8E7] cursor-pointer">
              <input
                type="checkbox"
                checked={apkStopAndRescan}
                onChange={(e) => setApkStopAndRescan(e.target.checked)}
                className="accent-[#4ADE80] w-4 h-4"
              />
              <span>ปิดตัวโคลนก่อนติดตั้ง + สแกนหาตัวโคลนหลังติดตั้ง</span>
            </label>

            <div className="space-y-1">
              <label className="flex items-center gap-2 text-[12px] font-semibold cursor-pointer">
                <input
                  type="checkbox"
                  checked={apkUninstallFirst}
                  onChange={(e) => setApkUninstallFirst(e.target.checked)}
                  className="accent-[#E09145] w-4 h-4"
                />
                <span className={apkUninstallFirst ? 'text-[#E09145]' : 'text-[#FFF8E7]'}>
                  ลบตัวเก่าออกก่อน แล้วค่อยลงตัวใหม่
                </span>
              </label>
              {apkUninstallFirst && (
                <p className="pl-6 text-[11px] leading-[15px] text-[#D7C0AE]">
                  ใช้เวลาอัปเดตแล้วลายเซ็น/เวอร์ชันชน (คุกกี้และข้อมูลล็อกอินเดิมของแพ็กเกจนั้นจะถูกลบ)
                </p>
              )}
            </div>

            {apkStatusText && (
              <div className="rounded-xl border border-[#4ADE80]/35 bg-[#4ADE80]/10 px-3 py-2 text-[12px] text-[#FFF8E7]">
                {apkStatusText}
              </div>
            )}

            <div className="flex items-center justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={() => setShowApkInstaller(false)}
                className="px-4 py-2 rounded-xl text-[13px] text-[#A68974] hover:text-[#FFF8E7] cursor-pointer"
              >
                ปิด
              </button>
              <button
                type="button"
                disabled={!apkUrlInput.trim()}
                onClick={() => {
                  const trimmed = apkUrlInput.trim();
                  if (!/^https?:\/\/\S+/i.test(trimmed)) {
                    const err = 'ลิงก์ไม่ถูกต้อง (รองรับเฉพาะ http:// หรือ https://)';
                    setApkStatusText(err);
                    showToast(err);
                    return;
                  }
                  const msg = `พรีวิว: ดาวน์โหลดจากลิงก์และติดตั้งผ่าน Root${apkUninstallFirst ? ' • ลบตัวเก่าก่อนลงใหม่' : ''}${apkStopAndRescan ? ' • ปิดและสแกนใหม่หลังติดตั้ง' : ''}`;
                  setApkStatusText(msg);
                  addLog('APK', msg);
                  showToast('พรีวิว: บันทึกคำสั่งโหลดแล้ว (ติดตั้งจริงบนแอป Android)');
                }}
                className="px-4 py-2 rounded-xl text-[13px] font-bold bg-[#E09145] text-[#160D09] disabled:opacity-40 cursor-pointer"
              >
                โหลดและติดตั้ง
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
