/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import { useEffect, useMemo, useState } from 'react';
import {
  Cloud,
  CloudUpload,
  Code2,
  Copy,
  Delete,
  ExternalLink,
  FolderCog,
  KeyRound,
  Layers,
  LayoutGrid,
  Package,
  Play,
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
  KEY_REQUIRED: {
    label: 'ติดคีย์ตัวรัน (รอใส่คีย์)',
    color: '#FACC15',
    bg: '#3D310E',
  },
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
  const [isServerRunning, setIsServerRunning] = useState(true);
  const [isRooted, setIsRooted] = useState(true);
  const [checkMethod, setCheckMethod] = useState<CheckMethod>('hybrid');
  const [checkInterval, setCheckInterval] = useState(10);
  const [disconnectTimeout, setDisconnectTimeout] = useState(90);
  const [launchDelay, setLaunchDelay] = useState(5);
  const [enableOverlay, setEnableOverlay] = useState(true);
  const [autoTileWindows, setAutoTileWindows] = useState(true);
  const [autoLowGraphics, setAutoLowGraphics] = useState(true);
  const [autoMuteAudio, setAutoMuteAudio] = useState(true);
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
  const [toast, setToast] = useState<string | null>(null);
  const [activeClock, setActiveClock] = useState(formatTimeNow());
  const [keyRequests, setKeyRequests] = useState<
    Array<{
      id: string;
      deviceName: string;
      packageName: string;
      displayLabel: string;
      keyFilePath: string;
      keyLink: string;
      keyStatus: 'NEED_KEY' | 'LINK_READY' | 'KEY_SENT';
    }>
  >([
    {
      id: 'cloud1_com_roblox_clien2',
      deviceName: 'Cloud-01',
      packageName: 'com.roblox.clien2',
      displayLabel: 'WaffleKey02',
      keyFilePath: 'gloop/external/Internals/Cache/license',
      keyLink: 'https://auth.platoboost.com/demo-key-link',
      keyStatus: 'LINK_READY',
    },
  ]);
  const [keyDrafts, setKeyDrafts] = useState<Record<string, string>>({});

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

  const copyText = async (text: string, successMsg: string) => {
    const clean = text.trim();
    if (!clean) {
      showToast('ยังไม่มีลิงก์รับคีย์ให้คัดลอก');
      return;
    }
    try {
      if (navigator.clipboard?.writeText) {
        await navigator.clipboard.writeText(clean);
        showToast(successMsg);
        return;
      }
    } catch {
      // Fallback below for sandboxed iframe environments
    }
    try {
      const textarea = document.createElement('textarea');
      textarea.value = clean;
      textarea.style.position = 'fixed';
      textarea.style.opacity = '0';
      document.body.appendChild(textarea);
      textarea.focus();
      textarea.select();
      const ok = document.execCommand('copy');
      document.body.removeChild(textarea);
      if (ok) {
        showToast(successMsg);
        return;
      }
    } catch {
      // Ignored
    }
    showToast('คัดลอกอัตโนมัติไม่สำเร็จ — กรุณากดค้างที่ลิงก์เพื่อคัดลอก');
  };

  const addLog = (source: string, message: string, isError = false) => {
    setLogs((prev) => [
      { id: Date.now() + Math.random(), time: formatTimeNow(), source, message, isError },
      ...prev.slice(0, 19),
    ]);
  };

  const enabledClones = clones.filter((c) => c.enabled);
  const inGameCount = enabledClones.filter((c) => c.status === 'IN_GAME').length;
  const waitingCount = enabledClones.filter(
    (c) => c.status === 'WAITING' || c.status === 'KEY_REQUIRED'
  ).length;
  const disconnectedCount = enabledClones.filter(
    (c) => c.status === 'DISCONNECTED' || c.status === 'NEED_VERIFY'
  ).length;
  const freeSlots = Math.max(0, enabledClones.length - inGameCount - waitingCount);
  const readyEntries = vaultEntries.filter((e) => e.category === 'ready');
  const verifyEntries = vaultEntries.filter((e) => e.category === 'need_verify');
  const isSyncConfigured = savedPasscode.trim().length >= 3;
  const hasSyncChanges =
    syncPasscode !== savedPasscode || deviceName !== savedDeviceName;

  const previewCode = useMemo(
    () => buildPreviewScript(autoLowGraphics, autoMuteAudio, 'com.roblox.clien1'),
    [autoLowGraphics, autoMuteAudio]
  );

  const handleToggleWatchdog = () => {
    const next = !isWatchdogRunning;
    setIsWatchdogRunning(next);
    setIsServerRunning(next);
    if (next) {
      addLog('WATCHDOG', 'เริ่มเฝ้าดูตัวโคลนอัตโนมัติ');
      if (autoTileWindows && enabledClones.length > 0) {
        addLog('TILE', `จัดขนาดและเรียงหน้าต่างอัตโนมัติแล้ว ${enabledClones.length}/${enabledClones.length} จอ`);
        showToast(`เริ่มทำงานและจัดเรียงหน้าต่างอัตโนมัติแล้ว ${enabledClones.length} จอ`);
      }
    } else {
      addLog('WATCHDOG', 'หยุดระบบเฝ้าดู Ice Cream แล้ว');
    }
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

  const formatSignalText = (sec: number | null) => {
    if (sec === null) return 'ยังไม่มีสัญญาณ';
    if (sec < 60) return `${sec} วินาทีที่แล้ว`;
    if (sec < 3600) return `${Math.floor(sec / 60)} นาทีที่แล้ว`;
    return `${Math.floor(sec / 3600)} ชั่วโมงที่แล้ว`;
  };

  const headerConfig =
    deviceMode === 'master'
      ? masterTab === 'dashboard'
        ? { title: 'ภาพรวมคลาวด์', subtitle: 'Master • คุมฟาร์มระยะไกล', display: false }
        : masterTab === 'vault'
          ? { title: 'คลังคุกกี้', subtitle: 'จัดการ 4 หมวด • id:pass:cookie', display: false }
          : { title: 'ตั้งค่ารีโมต', subtitle: 'ซิงก์ห้องส่วนตัว • ส่งการตั้งค่าไปคลาวด์', display: false }
      : workerTab === 'rejoin'
        ? { title: 'Ice Cream', subtitle: 'Cloud Worker • เฝ้าดูจอเครื่องนี้', display: true }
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

          {/* ==================== WORKER: REJOIN ==================== */}
          {deviceMode === 'worker' && workerTab === 'rejoin' && (
            <div className="px-4 space-y-2.5">
              {/* Top Status Card */}
              <div className="pt-1.5">
                <SundaeCard>
                  <div className="flex items-center gap-2">
                    {/* HTTP Server Chip */}
                    <div
                      className="flex-1 min-w-0 rounded-[14px] px-2.5 py-2 flex items-center gap-2"
                      style={{
                        backgroundColor: isServerRunning ? '#173624' : '#401A21',
                        border: `1px solid ${
                          isServerRunning ? 'rgba(74,222,128,0.45)' : 'rgba(251,113,133,0.45)'
                        }`,
                      }}
                    >
                      <Server
                        className="w-[18px] h-[18px] shrink-0"
                        style={{ color: isServerRunning ? '#4ADE80' : '#FB7185' }}
                      />
                      <div className="min-w-0">
                        <div className="text-[10.5px] font-mono text-[#D7C0AE] truncate">
                          HTTP Server :8080
                        </div>
                        <div
                          className="text-[11px] font-bold truncate"
                          style={{ color: isServerRunning ? '#4ADE80' : '#FB7185' }}
                        >
                          {isServerRunning ? 'เปิดทำงาน' : 'ปิดอยู่'}
                        </div>
                      </div>
                    </div>

                    {/* Root Chip */}
                    <div
                      className="flex-1 min-w-0 rounded-[14px] px-2.5 py-2 flex items-center gap-2"
                      style={{
                        backgroundColor: isRooted ? '#173624' : '#3D310E',
                        border: `1px solid ${
                          isRooted ? 'rgba(74,222,128,0.45)' : 'rgba(250,204,21,0.45)'
                        }`,
                      }}
                    >
                      <ShieldCheck
                        className="w-[18px] h-[18px] shrink-0"
                        style={{ color: isRooted ? '#4ADE80' : '#FACC15' }}
                      />
                      <div className="min-w-0">
                        <div className="text-[10.5px] font-mono text-[#D7C0AE] truncate">
                          สิทธิ์ Root
                        </div>
                        <div
                          className="text-[11px] font-bold truncate"
                          style={{ color: isRooted ? '#4ADE80' : '#FACC15' }}
                        >
                          {isRooted ? 'Rooted' : 'Non-Root'}
                        </div>
                      </div>
                    </div>

                    <button
                      type="button"
                      onClick={() => {
                        setIsRooted(true);
                        showToast('ตรวจสอบสิทธิ์ Root แล้ว: Rooted');
                      }}
                      className="w-9 h-9 rounded-full flex items-center justify-center text-[#E09145] hover:bg-[#362017] shrink-0 cursor-pointer"
                      aria-label="รีเฟรชสถานะ Root"
                    >
                      <RefreshCw className="w-5 h-5" />
                    </button>
                  </div>

                  {/* Active Watchdog Banner */}
                  {isWatchdogRunning && (
                    <div className="rounded-[14px] bg-[#362017] border border-[#4ADE80]/35 px-3 py-2.5 flex items-center gap-2">
                      <Wifi className="w-[18px] h-[18px] text-[#4ADE80] shrink-0" />
                      <span className="text-[12px] text-[#FFF8E7] truncate flex-1">
                        กำลังเฝ้าดูตัวโคลน ({checkMethod.toUpperCase()})...
                      </span>
                      <span className="text-[11px] font-mono text-[#4ADE80] tabular-nums shrink-0">
                        {activeClock}
                      </span>
                    </div>
                  )}

                  {/* Quick Count Pills with 8px colored dots */}
                  <div className="grid grid-cols-3 gap-2">
                    {[
                      { count: inGameCount, label: 'In game', dot: '#4ADE80' },
                      { count: waitingCount, label: 'Launching', dot: '#FACC15' },
                      { count: disconnectedCount, label: 'Disconnected', dot: '#FB7185' },
                    ].map((pill) => (
                      <div
                        key={pill.label}
                        className="rounded-full bg-[#160D09]/55 border border-[#C68B59]/25 px-2 py-1.5 flex items-center justify-center gap-1.5 min-w-0"
                      >
                        <span
                          className="w-2 h-2 rounded-full shrink-0"
                          style={{ backgroundColor: pill.dot }}
                        />
                        <span className="text-[10.5px] font-mono text-[#FFF8E7] truncate tabular-nums">
                          {pill.count} {pill.label}
                        </span>
                      </div>
                    ))}
                  </div>

                  {/* Primary Start / Stop Button (54dp) */}
                  <button
                    type="button"
                    onClick={handleToggleWatchdog}
                    className="w-full h-[54px] rounded-full font-bold text-[15px] flex items-center justify-center gap-2 cursor-pointer transition-transform active:scale-[0.99]"
                    style={{
                      background: isWatchdogRunning
                        ? 'linear-gradient(90deg, #FB7185 0%, #D94662 100%)'
                        : 'linear-gradient(90deg, #E09145 0%, #B86B28 100%)',
                      color: isWatchdogRunning ? '#FFFFFF' : '#160D09',
                      boxShadow: isWatchdogRunning
                        ? '0 6px 16px rgba(251,113,133,0.32)'
                        : '0 6px 16px rgba(224,145,69,0.32)',
                    }}
                  >
                    {isWatchdogRunning ? (
                      <>
                        <Square className="w-[19px] h-[19px] fill-current" />
                        <span>Stop เฝ้าดู</span>
                      </>
                    ) : (
                      <>
                        <Play className="w-[19px] h-[19px] fill-current" />
                        <span>Start</span>
                      </>
                    )}
                  </button>

                  {/* Manual Window Tile Action */}
                  {enabledClones.length > 0 && (
                    <button
                      type="button"
                      onClick={() => {
                        addLog('TILE', `จัดขนาดและเรียงหน้าต่างพอดีจอแล้ว ${enabledClones.length}/${enabledClones.length} จอ`);
                        showToast(`จัดเรียงหน้าต่างใหม่แล้ว ${enabledClones.length} จอ`);
                      }}
                      className="w-full h-[42px] rounded-full bg-[#362017] border border-[#C68B59]/30 text-[#E09145] text-[12.5px] font-semibold flex items-center justify-center gap-1.5 cursor-pointer hover:bg-[#43291E]"
                    >
                      <LayoutGrid className="w-4 h-4" />
                      <span>จัดเรียงหน้าต่างใหม่ (Tile)</span>
                    </button>
                  )}

                  {/* Exact compact meta info line */}
                  <div className="text-[12px] text-[#D7C0AE] truncate">
                    เช็กทุก {checkInterval}วิ • หลุดเกิน {disconnectTimeout}วิ • หน่วงเปิด{' '}
                    {launchDelay}วิ • Overlay {enableOverlay ? 'เปิด' : 'พร้อม'}
                  </div>
                </SundaeCard>
              </div>

              {/* Section title */}
              <div className="px-1 pt-2.5 text-[15px] font-bold text-[#FFF8E7]">
                สถานะตัวโคลน ({enabledClones.length})
              </div>

              {/* Clone Live Status Cards */}
              {enabledClones.map((clone) => {
                const meta = STATUS_META[clone.status];
                return (
                  <SundaeCard key={clone.packageName} borderColor={`${meta.color}59`}>
                    <div className="flex items-center gap-2.5">
                      <span
                        className="w-3 h-3 rounded-full shrink-0"
                        style={{ backgroundColor: meta.color }}
                      />
                      <div className="min-w-0 flex-1">
                        <div className="text-[15px] font-bold text-[#FFF8E7] truncate">
                          {clone.username || clone.displayLabel}
                        </div>
                        <div className="text-[12px] text-[#D7C0AE] truncate">
                          {clone.packageName}
                        </div>
                      </div>
                      <span
                        className="rounded-full px-2.5 py-1 text-[10.5px] font-mono font-bold whitespace-nowrap shrink-0"
                        style={{
                          backgroundColor: meta.bg,
                          color: meta.color,
                          border: `1px solid ${meta.color}73`,
                        }}
                      >
                        {meta.label}
                      </span>
                    </div>

                    <div className="flex items-center justify-between gap-2">
                      <div className="min-w-0 flex-1 space-y-0.5">
                        <div className="text-[12px] text-[#D7C0AE] truncate">
                          Place ID: {clone.placeId || '-'}
                        </div>
                        <div className="text-[12px] text-[#A68974] truncate">
                          สัญญาณล่าสุด: {formatSignalText(clone.lastSignalSec)}
                          {clone.rejoinCount > 0 ? ` • รีจอย ${clone.rejoinCount} ครั้ง` : ''}
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => handleRejoinOne(clone.packageName)}
                        className="h-[48px] px-4 rounded-full font-bold text-[13px] flex items-center gap-1.5 shrink-0 cursor-pointer"
                        style={{
                          background: 'linear-gradient(90deg, #E09145 0%, #B86B28 100%)',
                          color: '#160D09',
                          boxShadow: '0 4px 12px rgba(224,145,69,0.28)',
                        }}
                      >
                        <RefreshCw className="w-[18px] h-[18px]" />
                        <span>Rejoin ทันที</span>
                      </button>
                    </div>

                    {clone.status === 'KEY_REQUIRED' && (
                      <div className="grid grid-cols-2 gap-2">
                        <button
                          type="button"
                          onClick={() => {
                            const existing = keyRequests.find((r) => r.packageName === clone.packageName)?.keyLink;
                            const link = existing || 'https://auth.platoboost.com/demo-key-link';
                            void copyText(link, 'คัดลอกลิงก์รับคีย์แล้ว');
                          }}
                          className="h-[46px] rounded-full bg-[#362017] border border-[#C68B59]/30 text-[#E09145] text-[12px] font-semibold flex items-center justify-center gap-1.5 cursor-pointer hover:bg-[#43291E] min-w-0 px-2"
                        >
                          <Copy className="w-4 h-4 shrink-0" />
                          <span className="truncate">คัดลอกลิงก์คีย์</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            const reqId = `${savedDeviceName}_${clone.packageName}`;
                            setKeyRequests((prev) => {
                              const exists = prev.some((r) => r.packageName === clone.packageName);
                              const nextItem = {
                                id: reqId,
                                deviceName: savedDeviceName,
                                packageName: clone.packageName,
                                displayLabel: clone.username || clone.displayLabel,
                                keyFilePath: 'gloop/external/Internals/Cache/license',
                                keyLink: 'https://auth.platoboost.com/demo-key-link',
                                keyStatus: 'LINK_READY' as const,
                              };
                              return exists
                                ? prev.map((r) => (r.packageName === clone.packageName ? nextItem : r))
                                : [nextItem, ...prev];
                            });
                            addLog(clone.packageName, 'ส่งลิงก์รับคีย์ไปยัง Master แล้ว');
                            showToast('ส่งลิงก์รับคีย์ให้เครื่องหลัก (Master) แล้ว');
                          }}
                          className="h-[46px] rounded-full bg-[#3D310E] border border-[#FACC15]/40 text-[#FACC15] text-[12px] font-semibold flex items-center justify-center gap-1.5 cursor-pointer hover:bg-[#4A3B12] min-w-0 px-2"
                        >
                          <KeyRound className="w-4 h-4 shrink-0" />
                          <span className="truncate">ส่งให้ Master</span>
                        </button>
                      </div>
                    )}
                  </SundaeCard>
                );
              })}

              {/* Recent Event Logs Card */}
              <div className="pt-1">
                <SundaeCard>
                  <div className="flex items-center justify-between">
                    <span className="text-[15px] font-bold text-[#FFF8E7]">
                      บันทึกการทำงานล่าสุด ({logs.length})
                    </span>
                    <button
                      type="button"
                      disabled={logs.length === 0}
                      onClick={() => setLogs([])}
                      className="w-9 h-9 rounded-full flex items-center justify-center hover:bg-[#362017] disabled:opacity-40 cursor-pointer"
                      aria-label="ล้างบันทึก"
                    >
                      <Delete
                        className="w-5 h-5"
                        style={{ color: logs.length > 0 ? '#E09145' : '#A68974' }}
                      />
                    </button>
                  </div>

                  {logs.length === 0 ? (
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
                  )}
                </SundaeCard>
              </div>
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
                  <div className="flex items-center justify-between gap-3">
                    <span className="text-[13px] text-[#FFF8E7]">
                      แสดงแถบสถานะลอยล่างจอ (ลากหลบได้)
                    </span>
                    <ToggleSwitch checked={enableOverlay} onChange={setEnableOverlay} />
                  </div>
                  <div className="flex items-center justify-between gap-3">
                    <span className="text-[13px] text-[#FFF8E7]">
                      จัดเรียงหน้าต่างอัตโนมัติ (Auto-Tile)
                    </span>
                    <ToggleSwitch checked={autoTileWindows} onChange={setAutoTileWindows} />
                  </div>
                  <div className="flex items-center justify-between gap-3">
                    <span className="text-[13px] text-[#FFF8E7]">
                      กราฟิกต่ำสุดอัตโนมัติ (Quality 1)
                    </span>
                    <ToggleSwitch checked={autoLowGraphics} onChange={setAutoLowGraphics} />
                  </div>
                  <div className="flex items-center justify-between gap-3">
                    <span className="text-[13px] text-[#FFF8E7]">
                      ปิดเสียงเกมอัตโนมัติ (Mute Audio)
                    </span>
                    <ToggleSwitch checked={autoMuteAudio} onChange={setAutoMuteAudio} />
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

                {/* 3 Metric Pills */}
                <div className="grid grid-cols-3 gap-2">
                  {[
                    { label: 'จอว่าง', value: freeSlots, accent: '#E09145', bg: '#3C2312' },
                    { label: 'พร้อมใช้', value: readyEntries.length, accent: '#4ADE80', bg: '#173624' },
                    { label: 'ติดยืนยัน', value: verifyEntries.length, accent: '#FACC15', bg: '#3D310E' },
                  ].map((m) => (
                    <div
                      key={m.label}
                      className="rounded-[14px] py-2.5 text-center"
                      style={{
                        backgroundColor: m.bg,
                        border: `1px solid ${m.accent}55`,
                      }}
                    >
                      <div className="text-[20px] font-extrabold leading-none tabular-nums" style={{ color: m.accent }}>
                        {m.value}
                      </div>
                      <div className="text-[11px] text-[#D7C0AE] mt-1">{m.label}</div>
                    </div>
                  ))}
                </div>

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

                {/* Start / Stop All Cloud Clones */}
                <div className="grid grid-cols-2 gap-2">
                  <button
                    type="button"
                    onClick={() => showToast('ส่งคำสั่ง Start ทุกจอ -> ทุกเครื่องคลาวด์แล้ว')}
                    className="h-[48px] rounded-full bg-[#173624] text-[#4ADE80] font-semibold text-[13px] flex items-center justify-center gap-1 cursor-pointer"
                  >
                    <Play className="w-[18px] h-[18px] fill-current" />
                    <span>Start ทุกจอ</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => showToast('ส่งคำสั่ง Stop ทุกจอ -> ทุกเครื่องคลาวด์แล้ว')}
                    className="h-[48px] rounded-full bg-[#401A21] text-[#FB7185] font-semibold text-[13px] flex items-center justify-center gap-1 cursor-pointer"
                  >
                    <Square className="w-[16px] h-[16px] fill-current" />
                    <span>Stop ทุกจอ</span>
                  </button>
                </div>
              </SundaeCard>

              {/* Incoming Delta Key Relay Requests */}
              {keyRequests.length > 0 && (
                <SundaeCard borderColor="rgba(250,204,21,0.55)">
                  <div className="flex items-center gap-2">
                    <KeyRound className="w-5 h-5 text-[#FACC15]" />
                    <span className="text-[15px] font-bold text-[#FACC15]">
                      คำขอคีย์ตัวรัน ({keyRequests.length})
                    </span>
                  </div>
                  <div className="text-[11.5px] text-[#D7C0AE]">
                    เปิดลิงก์ไปรับคีย์จากเครื่องนี้ แล้ววางคีย์ส่งกลับให้เครื่องคลาวด์เขียนลงไฟล์ license / delta_key เองอัตโนมัติ
                  </div>
                  <div className="space-y-2.5">
                    {keyRequests.map((req) => {
                      const draft = keyDrafts[req.id] ?? '';
                      const isSent = req.keyStatus === 'KEY_SENT';
                      return (
                        <div
                          key={req.id}
                          className="rounded-[14px] bg-[#160D09]/65 p-3 space-y-2"
                          style={{
                            border: `1px solid ${isSent ? 'rgba(74,222,128,0.45)' : 'rgba(250,204,21,0.38)'}`,
                          }}
                        >
                          <div className="flex items-start justify-between gap-2">
                            <div className="min-w-0">
                              <div className="text-[13px] font-bold text-[#FFF8E7] truncate">
                                {req.deviceName} • {req.displayLabel}
                              </div>
                              <div className="text-[10.5px] font-mono text-[#A68974] truncate">
                                ไฟล์: {req.keyFilePath}
                              </div>
                            </div>
                            <button
                              type="button"
                              onClick={() =>
                                setKeyRequests((prev) => prev.filter((item) => item.id !== req.id))
                              }
                              className="w-7 h-7 rounded-full flex items-center justify-center text-[#A68974] hover:bg-[#362017] cursor-pointer shrink-0"
                              aria-label="ปิดคำขอ"
                            >
                              <X className="w-4 h-4" />
                            </button>
                          </div>

                          {req.keyLink && (
                            <div className="space-y-2">
                              <div className="rounded-[10px] bg-[#160D09] border border-[#C68B59]/25 px-2.5 py-1.5 font-mono text-[10.5px] text-[#38BDF8] truncate select-all">
                                {req.keyLink}
                              </div>
                              <div className="grid grid-cols-2 gap-2">
                                <button
                                  type="button"
                                  onClick={() => void copyText(req.keyLink, 'คัดลอกลิงก์รับคีย์แล้ว')}
                                  className="h-[42px] rounded-full bg-[#3D310E] border border-[#FACC15]/40 text-[#FACC15] text-[12px] font-semibold flex items-center justify-center gap-1.5 cursor-pointer hover:bg-[#4A3B12] min-w-0 px-2"
                                >
                                  <Copy className="w-3.5 h-3.5 shrink-0" />
                                  <span className="truncate">คัดลอกลิงก์</span>
                                </button>
                                <button
                                  type="button"
                                  onClick={() => showToast(`เปิดลิงก์รับคีย์: ${req.keyLink}`)}
                                  className="h-[42px] rounded-full bg-[#3C2312] border border-[#E09145]/45 text-[#E09145] text-[12px] font-semibold flex items-center justify-center gap-1.5 cursor-pointer min-w-0 px-2"
                                >
                                  <ExternalLink className="w-3.5 h-3.5 shrink-0" />
                                  <span className="truncate">เปิดลิงก์</span>
                                </button>
                              </div>
                            </div>
                          )}

                          {isSent ? (
                            <div className="rounded-[10px] bg-[#173624] border border-[#4ADE80]/45 px-2.5 py-2 text-[11px] font-bold text-[#4ADE80]">
                              ✓ ส่งคีย์กลับไปแล้ว รอเครื่องคลาวด์เขียนลงไฟล์และเปิดจอใหม่
                            </div>
                          ) : (
                            <>
                              <input
                                type="text"
                                value={draft}
                                onChange={(e) =>
                                  setKeyDrafts((prev) => ({ ...prev, [req.id]: e.target.value }))
                                }
                                placeholder="วางคีย์ Delta ที่นี่..."
                                className="w-full h-[42px] rounded-xl bg-[#160D09] border border-[#C68B59]/40 px-3 font-mono text-[12px] text-[#FFF8E7] placeholder:text-[#A68974] focus:outline-none focus:border-[#E09145]"
                              />
                              <button
                                type="button"
                                disabled={draft.trim().length < 4}
                                onClick={() => {
                                  setKeyRequests((prev) =>
                                    prev.map((item) =>
                                      item.id === req.id ? { ...item, keyStatus: 'KEY_SENT' } : item
                                    )
                                  );
                                  addLog(req.packageName, `ส่งคีย์จาก Master กลับไปยัง ${req.deviceName} แล้ว`);
                                  showToast(`ส่งคีย์กลับไปให้ ${req.deviceName} (${req.displayLabel}) แล้ว`);
                                }}
                                className="w-full h-[44px] rounded-full font-bold text-[12.5px] flex items-center justify-center gap-1.5 cursor-pointer disabled:opacity-50"
                                style={{
                                  background: 'linear-gradient(90deg, #E09145 0%, #B86B28 100%)',
                                  color: '#160D09',
                                }}
                              >
                                <Send className="w-3.5 h-3.5" />
                                <span>ส่งคีย์กลับไปใส่ให้</span>
                              </button>
                            </>
                          )}
                        </div>
                      );
                    })}
                  </div>
                </SundaeCard>
              )}

              <div className="px-1 pt-1 text-[15px] font-bold text-[#FFF8E7]">
                เครื่องคลาวด์โฟน (1)
              </div>

              <SundaeCard>
                <div className="flex items-center justify-between gap-2">
                  <div>
                    <div className="text-[15px] font-bold text-[#FFF8E7]">{savedDeviceName}</div>
                    <div className="text-[12px] text-[#A68974]">
                      ออนไลน์ {inGameCount}/{enabledClones.length} จอ • ว่าง {freeSlots} จอ
                    </div>
                  </div>
                  <span className="rounded-full px-2.5 py-1 text-[11px] font-bold bg-[#173624] text-[#4ADE80] border border-[#4ADE80]/40">
                    Online
                  </span>
                </div>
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
    </div>
  );
}
