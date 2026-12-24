import { useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  CloudUpload,
  Copy,
  LogOut,
  Package,
  PlayCircle,
  PlusCircle,
  RefreshCw,
  Rocket,
  RotateCcw,
  ShieldCheck,
  Trash2,
} from 'lucide-react';
import type { PreviewVaultItem, VaultCategory } from './IceCreamData';

const CATEGORIES: {
  key: VaultCategory;
  label: string;
  shortLabel: string;
  accent: string;
  bg: string;
  icon: typeof CheckCircle2;
}[] = [
  {
    key: 'ready',
    label: 'พร้อมใช้งาน',
    shortLabel: 'พร้อมใช้',
    accent: '#E09145',
    bg: '#3C2312',
    icon: CheckCircle2,
  },
  {
    key: 'farming',
    label: 'กำลังฟาร์ม',
    shortLabel: 'กำลังฟาร์ม',
    accent: '#4ADE80',
    bg: '#173624',
    icon: PlayCircle,
  },
  {
    key: 'need_verify',
    label: 'ติดยืนยันตัวตน',
    shortLabel: 'ติดยืนยัน',
    accent: '#FACC15',
    bg: '#3D310E',
    icon: ShieldCheck,
  },
  {
    key: 'invalid',
    label: 'ไอดีเสีย',
    shortLabel: 'ไอดีเสีย',
    accent: '#FB7185',
    bg: '#401A21',
    icon: AlertCircle,
  },
];

interface VaultCookieViewProps {
  entries: PreviewVaultItem[];
  isSyncConfigured: boolean;
  onAddBulk: (rawText: string) => void;
  onMoveCategory: (id: string, target: VaultCategory) => void;
  onDelete: (id: string) => void;
  onToast: (msg: string) => void;
}

/**
 * 1:1 Web mirror of VaultCookieCard.kt:
 * 1) Compact "เพิ่มคุกกี้ไอดี" card at the top
 * 2) Single row of 4 square 104px status boxes with live counts
 * 3) Detail panel below for the tapped status box + "คัดลอกคุกกี้ทั้งหมด (N)"
 */
export function VaultCookieView({
  entries,
  isSyncConfigured,
  onAddBulk,
  onMoveCategory,
  onDelete,
  onToast,
}: VaultCookieViewProps) {
  const [selectedCategory, setSelectedCategory] = useState<VaultCategory>('ready');
  const [showBulkInput, setShowBulkInput] = useState(false);
  const [bulkInput, setBulkInput] = useState('');

  const selectedMeta = CATEGORIES.find((c) => c.key === selectedCategory) ?? CATEGORIES[0];
  const SelectedIcon = selectedMeta.icon;
  const selectedList = entries.filter((e) => e.category === selectedCategory);

  return (
    <div className="space-y-3">
      {/* 1. Compact "เพิ่มคุกกี้ไอดี" Card */}
      <div
        className="rounded-[20px] bg-[#2A1811] border border-[#C68B59]/35 p-4 space-y-3"
        style={{ boxShadow: '0 4px 14px rgba(0,0,0,0.45)' }}
      >
        <div className="flex items-center gap-2">
          <Package className="w-[22px] h-[22px] text-[#E09145] shrink-0" />
          <div className="min-w-0 flex-1">
            <div className="text-[15px] font-bold text-[#FFF8E7] truncate">
              เพิ่มคุกกี้ไอดี
            </div>
            <div
              className={`text-[11px] font-mono truncate ${
                isSyncConfigured ? 'text-[#4ADE80]' : 'text-[#A68974]'
              }`}
            >
              {isSyncConfigured
                ? `ทั้งหมด ${entries.length} ไอดี • ซิงก์กับห้องส่วนตัวแล้ว`
                : `ทั้งหมด ${entries.length} ไอดี • เก็บในเครื่อง`}
            </div>
          </div>
          {isSyncConfigured && (
            <button
              type="button"
              onClick={() => onToast('ซิงก์คลังคุกกี้แล้ว')}
              className="w-9 h-9 rounded-full flex items-center justify-center text-[#E09145] hover:bg-[#362017] cursor-pointer"
              aria-label="ซิงก์คลังคุกกี้"
            >
              <RefreshCw className="w-[18px] h-[18px]" />
            </button>
          )}
        </div>

        <button
          type="button"
          onClick={() => setShowBulkInput((v) => !v)}
          className="w-full h-[48px] rounded-full bg-[#3C2312] text-[#E09145] text-[13px] font-semibold flex items-center justify-center gap-1.5 hover:bg-[#4A2C17] cursor-pointer"
        >
          <PlusCircle className="w-[18px] h-[18px]" />
          <span>{showBulkInput ? 'ซ่อนช่องเพิ่มคุกกี้ไอดี' : 'เพิ่มคุกกี้ไอดี'}</span>
        </button>

        {showBulkInput && (
          <div className="space-y-2">
            <textarea
              value={bulkInput}
              onChange={(e) => setBulkInput(e.target.value)}
              rows={3}
              placeholder={'user1:pass1:_|WARNING:-DO-NOT-SHARE-THIS...\n_|WARNING:-DO-NOT-SHARE-THIS...'}
              className="w-full rounded-xl bg-[#160D09] border border-[#C68B59]/40 px-3 py-2 font-mono text-[11px] text-[#FFF8E7] placeholder:text-[#A68974] focus:outline-none focus:border-[#E09145]"
            />
            <button
              type="button"
              disabled={!bulkInput.trim()}
              onClick={() => {
                onAddBulk(bulkInput);
                setBulkInput('');
                setShowBulkInput(false);
              }}
              className="w-full h-[50px] rounded-full font-bold text-[14px] flex items-center justify-center gap-2 cursor-pointer disabled:opacity-50"
              style={{
                background: bulkInput.trim()
                  ? 'linear-gradient(90deg, #E09145 0%, #B86B28 100%)'
                  : 'linear-gradient(90deg, #4B372B 0%, #3E2D22 100%)',
                color: bulkInput.trim() ? '#160D09' : '#D7C0AE',
              }}
            >
              <CloudUpload className="w-[18px] h-[18px]" />
              <span>เพิ่มคุกกี้ไอดีเข้า 'พร้อมใช้งาน'</span>
            </button>
          </div>
        )}
      </div>

      {/* 2. Single row of 4 square 104px status boxes */}
      <div className="grid grid-cols-4 gap-2">
        {CATEGORIES.map((cat) => {
          const Icon = cat.icon;
          const count = entries.filter((e) => e.category === cat.key).length;
          const isSelected = selectedCategory === cat.key;
          return (
            <button
              key={cat.key}
              type="button"
              onClick={() => setSelectedCategory(cat.key)}
              className="h-[104px] rounded-[18px] px-1.5 py-2.5 flex flex-col items-center justify-between transition-colors cursor-pointer"
              style={{
                backgroundColor: isSelected ? cat.bg : 'rgba(22,13,9,0.72)',
                border: `${isSelected ? 2 : 1}px solid ${
                  isSelected ? cat.accent : 'rgba(198,139,89,0.28)'
                }`,
              }}
            >
              <Icon
                className="w-5 h-5"
                style={{ color: isSelected ? cat.accent : `${cat.accent}B3` }}
              />
              <span
                className="text-[24px] leading-none font-extrabold tabular-nums"
                style={{ color: isSelected ? cat.accent : '#FFF8E7' }}
              >
                {count}
              </span>
              <span
                className={`text-[11px] leading-tight truncate max-w-full ${
                  isSelected ? 'font-bold' : 'font-medium'
                }`}
                style={{ color: isSelected ? cat.accent : '#D7C0AE' }}
              >
                {cat.shortLabel}
              </span>
            </button>
          );
        })}
      </div>

      {/* 3. Selected Category Detail Panel */}
      <div
        className="rounded-[20px] bg-[#2A1811] p-4 space-y-3"
        style={{
          border: `1px solid ${selectedMeta.accent}66`,
          boxShadow: '0 4px 14px rgba(0,0,0,0.45)',
        }}
      >
        <div className="flex items-center gap-2">
          <SelectedIcon className="w-5 h-5 shrink-0" style={{ color: selectedMeta.accent }} />
          <div
            className="text-[15px] font-bold flex-1 truncate"
            style={{ color: selectedMeta.accent }}
          >
            {selectedMeta.label} ({selectedList.length})
          </div>
          <span
            className="rounded-full px-2.5 py-1 text-[11px] font-mono font-bold shrink-0"
            style={{
              backgroundColor: selectedMeta.bg,
              color: selectedMeta.accent,
              border: `1px solid ${selectedMeta.accent}73`,
            }}
          >
            {selectedList.length} ไอดี
          </span>
        </div>

        <button
          type="button"
          disabled={selectedList.length === 0}
          onClick={() =>
            onToast(`คัดลอกทั้งหมด ${selectedList.length} ไอดีจาก '${selectedMeta.label}' แล้ว`)
          }
          className="w-full h-[48px] rounded-full border border-[#C68B59]/45 flex items-center justify-center gap-1.5 text-[13px] font-semibold cursor-pointer disabled:opacity-45"
          style={{ color: selectedList.length > 0 ? '#FFF8E7' : '#A68974' }}
        >
          <Copy
            className="w-4 h-4"
            style={{ color: selectedList.length > 0 ? '#E09145' : '#A68974' }}
          />
          <span>คัดลอกคุกกี้ทั้งหมด ({selectedList.length})</span>
        </button>

        {selectedList.length === 0 ? (
          <div className="text-center text-[12px] text-[#A68974] py-4">
            ไม่มีรายการในหมวด '{selectedMeta.label}'
          </div>
        ) : (
          <div className="space-y-2">
            {selectedList.map((entry) => (
              <div
                key={entry.id}
                className="rounded-[14px] bg-[#160D09]/70 border border-[#C68B59]/25 p-3 space-y-2"
              >
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="text-[13px] font-bold text-[#FFF8E7] truncate">
                      {entry.username}
                    </div>
                    <div className="text-[11px] font-mono text-[#A68974] truncate">
                      Place {entry.placeId}
                      {entry.assignedDevice ? ` • ${entry.assignedDevice}` : ''}
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => onDelete(entry.id)}
                    className="w-8 h-8 rounded-full flex items-center justify-center text-[#FB7185] hover:bg-[#401A21] cursor-pointer"
                    aria-label="ลบรายการ"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>

                <div className="flex flex-wrap gap-1.5">
                  {entry.category === 'ready' && (
                    <button
                      type="button"
                      onClick={() => {
                        onMoveCategory(entry.id, 'farming');
                        onToast(`ส่ง ${entry.username} เข้าจอว่างแล้ว`);
                      }}
                      className="h-9 px-3 rounded-full bg-[#3C2312] text-[#E09145] text-[11px] font-semibold inline-flex items-center gap-1 cursor-pointer"
                    >
                      <Rocket className="w-3.5 h-3.5" />
                      <span>Deploy</span>
                    </button>
                  )}
                  {entry.category === 'farming' && (
                    <button
                      type="button"
                      onClick={() => {
                        onMoveCategory(entry.id, 'ready');
                        onToast(`ล็อกเอาต์ ${entry.username} และคืนจอว่างแล้ว`);
                      }}
                      className="h-9 px-3 rounded-full bg-[#401A21] text-[#FB7185] text-[11px] font-semibold inline-flex items-center gap-1 cursor-pointer"
                    >
                      <LogOut className="w-3.5 h-3.5" />
                      <span>ล็อกเอาต์</span>
                    </button>
                  )}
                  {(entry.category === 'need_verify' || entry.category === 'invalid') && (
                    <button
                      type="button"
                      onClick={() => {
                        onMoveCategory(entry.id, 'ready');
                        onToast(`ย้าย ${entry.username} กลับพร้อมใช้แล้ว`);
                      }}
                      className="h-9 px-3 rounded-full bg-[#173624] text-[#4ADE80] text-[11px] font-semibold inline-flex items-center gap-1 cursor-pointer"
                    >
                      <RotateCcw className="w-3.5 h-3.5" />
                      <span>ย้ายกลับพร้อมใช้</span>
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => onToast(`คัดลอก id:pass ของ ${entry.username} แล้ว`)}
                    className="h-9 px-3 rounded-full border border-[#C68B59]/40 text-[#D7C0AE] text-[11px] font-semibold inline-flex items-center gap-1 cursor-pointer"
                  >
                    <Copy className="w-3 h-3" />
                    <span>คัดลอก id:pass</span>
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
