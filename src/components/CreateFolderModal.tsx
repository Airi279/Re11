import { useEffect, useRef, useState } from 'react';
import { Check, X } from 'lucide-react';
import {
  FOLDER_COLORS,
  FOLDER_ICON_OPTIONS,
  type FolderColorKey,
  type FolderIconKey,
  type FolderItem,
} from '../types/folder';
import { getDescendantFolderIds } from '../utils/storage';
import { FolderCategoryGlyph, FolderGraphic } from './FolderIcon';

interface CreateFolderModalProps {
  isOpen: boolean;
  editingFolder: FolderItem | null;
  defaultParentId: string | null;
  allFolders: FolderItem[];
  onClose: () => void;
  onSubmit: (payload: {
    id?: string;
    name: string;
    parentId: string | null;
    color: FolderColorKey;
    icon: FolderIconKey;
    description: string;
  }) => void;
}

export function CreateFolderModal({
  isOpen,
  editingFolder,
  defaultParentId,
  allFolders,
  onClose,
  onSubmit,
}: CreateFolderModalProps) {
  const [name, setName] = useState('');
  const [parentId, setParentId] = useState<string | null>(null);
  const [color, setColor] = useState<FolderColorKey>('cobalt');
  const [icon, setIcon] = useState<FolderIconKey>('folder');
  const [description, setDescription] = useState('');
  const [error, setError] = useState('');
  const nameInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!isOpen) return;
    if (editingFolder) {
      setName(editingFolder.name);
      setParentId(editingFolder.parentId);
      setColor(editingFolder.color);
      setIcon(editingFolder.icon);
      setDescription(editingFolder.description);
    } else {
      setName('');
      setParentId(defaultParentId);
      setColor('cobalt');
      setIcon('folder');
      setDescription('');
    }
    setError('');
    setTimeout(() => nameInputRef.current?.focus(), 40);
  }, [isOpen, editingFolder, defaultParentId]);

  useEffect(() => {
    if (!isOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [isOpen, onClose]);

  if (!isOpen) return null;

  const activeFolders = allFolders.filter((f) => f.trashedAt === null);
  const excludedIds = editingFolder
    ? new Set<string>([
        editingFolder.id,
        ...getDescendantFolderIds(activeFolders, editingFolder.id),
      ])
    : new Set<string>();

  const buildParentOptions = (
    parent: string | null,
    depth: number
  ): { id: string; label: string }[] => {
    const list: { id: string; label: string }[] = [];
    const children = activeFolders
      .filter((f) => f.parentId === parent && !excludedIds.has(f.id))
      .sort((a, b) => a.name.localeCompare(b.name, 'th'));

    for (const child of children) {
      const prefix = depth > 0 ? `${'— '.repeat(depth)}` : '';
      list.push({ id: child.id, label: `${prefix}${child.name}` });
      list.push(...buildParentOptions(child.id, depth + 1));
    }
    return list;
  };

  const parentOptions = buildParentOptions(null, 0);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = name.trim();
    if (!trimmed) {
      setError('กรุณากรอกชื่อโฟลเดอร์');
      nameInputRef.current?.focus();
      return;
    }
    onSubmit({
      id: editingFolder?.id,
      name: trimmed,
      parentId,
      color,
      icon,
      description: description.trim(),
    });
    onClose();
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/40"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-labelledby="folder-modal-title"
    >
      <div
        className="w-full max-w-[460px] bg-white rounded-xl border border-slate-200 shadow-2xl overflow-hidden"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="px-5 py-4 border-b border-slate-200 flex items-center justify-between">
          <h2 id="folder-modal-title" className="text-base font-semibold text-slate-900">
            {editingFolder ? 'แก้ไขโฟลเดอร์' : 'สร้างโฟลเดอร์ใหม่'}
          </h2>
          <button
            type="button"
            onClick={onClose}
            className="w-8 h-8 rounded-lg flex items-center justify-center text-slate-400 hover:text-slate-700 hover:bg-slate-100 transition-colors"
            aria-label="ปิดหน้าต่าง"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-5 space-y-5">
          {/* Live folder preview */}
          <div className="flex items-center gap-4 pb-4 border-b border-slate-100">
            <FolderGraphic color={color} icon={icon} size="lg" />
            <div className="min-w-0 flex-1">
              <div className="text-[15px] font-semibold text-slate-900 truncate">
                {name.trim() || 'ชื่อโฟลเดอร์ของคุณ'}
              </div>
              <div className="text-xs text-slate-500 truncate mt-0.5">
                {description.trim() || 'แสดงตัวอย่างสีและไอคอน'}
              </div>
            </div>
          </div>

          {/* Name */}
          <div className="space-y-1.5">
            <label
              htmlFor="folder-name-input"
              className="block text-sm font-medium text-slate-700"
            >
              ชื่อโฟลเดอร์
            </label>
            <input
              ref={nameInputRef}
              id="folder-name-input"
              type="text"
              value={name}
              onChange={(e) => {
                setName(e.target.value);
                if (error) setError('');
              }}
              placeholder="เช่น เอกสารปี 2569, รูปทริปเชียงใหม่"
              className="w-full h-10 px-3 rounded-lg border border-slate-300 text-sm text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
            />
            {error && <p className="text-xs text-red-600">{error}</p>}
          </div>

          {/* Parent folder */}
          <div className="space-y-1.5">
            <label
              htmlFor="folder-parent-select"
              className="block text-sm font-medium text-slate-700"
            >
              ตำแหน่งจัดเก็บ
            </label>
            <select
              id="folder-parent-select"
              value={parentId ?? ''}
              onChange={(e) => setParentId(e.target.value || null)}
              className="w-full h-10 px-3 rounded-lg border border-slate-300 text-sm text-slate-900 bg-white focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
            >
              <option value="">หน้าหลัก (ระดับบนสุด)</option>
              {parentOptions.map((opt) => (
                <option key={opt.id} value={opt.id}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>

          {/* Color picker */}
          <div className="space-y-2">
            <span className="block text-sm font-medium text-slate-700">สีโฟลเดอร์</span>
            <div className="flex items-center gap-2.5">
              {FOLDER_COLORS.map((preset) => {
                const selected = color === preset.key;
                return (
                  <button
                    key={preset.key}
                    type="button"
                    onClick={() => setColor(preset.key)}
                    title={preset.label}
                    aria-label={`เลือกสี${preset.label}`}
                    style={{ backgroundColor: preset.swatch }}
                    className={`w-8 h-8 rounded-full flex items-center justify-center transition-transform cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-blue-600 ${
                      selected ? 'scale-105 ring-2 ring-offset-2 ring-slate-900' : 'hover:scale-105'
                    }`}
                  >
                    {selected && <Check className="w-4 h-4 text-white stroke-[2.5]" />}
                  </button>
                );
              })}
            </div>
          </div>

          {/* Icon picker */}
          <div className="space-y-2">
            <span className="block text-sm font-medium text-slate-700">สัญลักษณ์หมวดหมู่</span>
            <div className="grid grid-cols-5 gap-1.5">
              {FOLDER_ICON_OPTIONS.map((opt) => {
                const selected = icon === opt.key;
                return (
                  <button
                    key={opt.key}
                    type="button"
                    onClick={() => setIcon(opt.key)}
                    title={opt.label}
                    className={`h-10 rounded-lg border flex flex-col items-center justify-center transition-colors cursor-pointer ${
                      selected
                        ? 'border-blue-600 bg-blue-50 text-blue-700'
                        : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50 hover:text-slate-900'
                    }`}
                  >
                    <FolderCategoryGlyph icon={opt.key} className="w-4 h-4" />
                  </button>
                );
              })}
            </div>
          </div>

          {/* Description */}
          <div className="space-y-1.5">
            <label
              htmlFor="folder-desc-input"
              className="block text-sm font-medium text-slate-700"
            >
              คำอธิบายสั้นๆ <span className="text-slate-400 font-normal">(ไม่บังคับ)</span>
            </label>
            <input
              id="folder-desc-input"
              type="text"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="เช่น ใช้เก็บไฟล์นำเสนองานลูกค้า"
              className="w-full h-10 px-3 rounded-lg border border-slate-300 text-sm text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
            />
          </div>

          <div className="pt-2 flex items-center justify-end gap-2">
            <button
              type="button"
              onClick={onClose}
              className="h-9 px-4 rounded-lg border border-slate-200 bg-white text-sm font-medium text-slate-700 hover:bg-slate-50 transition-colors whitespace-nowrap"
            >
              ยกเลิก
            </button>
            <button
              type="submit"
              className="h-9 px-5 rounded-lg bg-blue-600 text-sm font-medium text-white hover:bg-blue-700 transition-colors whitespace-nowrap"
            >
              {editingFolder ? 'บันทึกการแก้ไข' : 'สร้างโฟลเดอร์'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
