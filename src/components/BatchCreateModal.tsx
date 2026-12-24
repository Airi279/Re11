import { useEffect, useMemo, useState } from 'react';
import { Folder, X } from 'lucide-react';
import {
  FOLDER_COLORS,
  FOLDER_TEMPLATES,
  type FolderColorKey,
  type FolderIconKey,
  type FolderItem,
} from '../types/folder';
import { parseIndentedFolderTree } from '../utils/storage';

interface BatchCreateModalProps {
  isOpen: boolean;
  defaultParentId: string | null;
  allFolders: FolderItem[];
  onClose: () => void;
  onCreateBatch: (payload: {
    rawText: string;
    parentId: string | null;
    color: FolderColorKey;
    icon: FolderIconKey;
  }) => void;
}

const DEFAULT_SAMPLE = `โปรเจกต์ใหม่
  เอกสารและบรีฟ
  ไฟล์ออกแบบ
    ฉบับร่าง
    ฉบับพร้อมใช้
  ไฟล์ส่งมอบ`;

export function BatchCreateModal({
  isOpen,
  defaultParentId,
  allFolders,
  onClose,
  onCreateBatch,
}: BatchCreateModalProps) {
  const [rawText, setRawText] = useState(DEFAULT_SAMPLE);
  const [parentId, setParentId] = useState<string | null>(defaultParentId);
  const [color, setColor] = useState<FolderColorKey>('cobalt');
  const [icon, setIcon] = useState<FolderIconKey>('folder');

  useEffect(() => {
    if (!isOpen) return;
    setParentId(defaultParentId);
  }, [isOpen, defaultParentId]);

  useEffect(() => {
    if (!isOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [isOpen, onClose]);

  const parsedNodes = useMemo(() => parseIndentedFolderTree(rawText), [rawText]);

  if (!isOpen) return null;

  const activeFolders = allFolders.filter((f) => f.trashedAt === null);

  const buildParentOptions = (
    parent: string | null,
    depth: number
  ): { id: string; label: string }[] => {
    const list: { id: string; label: string }[] = [];
    const children = activeFolders
      .filter((f) => f.parentId === parent)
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
    if (parsedNodes.length === 0) return;
    onCreateBatch({ rawText, parentId, color, icon });
    onClose();
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/40"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-labelledby="batch-modal-title"
    >
      <div
        className="w-full max-w-[780px] bg-white rounded-xl border border-slate-200 shadow-2xl overflow-hidden max-h-[90vh] flex flex-col"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="px-5 py-4 border-b border-slate-200 flex items-center justify-between shrink-0">
          <div>
            <h2 id="batch-modal-title" className="text-base font-semibold text-slate-900">
              สร้างหลายโฟลเดอร์พร้อมกัน
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              พิมพ์หนึ่งชื่อต่อบรรทัด และเว้นวรรค 2 ช่องด้านหน้าเพื่อสร้างโฟลเดอร์ย่อยซ้อนกัน
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="w-8 h-8 rounded-lg flex items-center justify-center text-slate-400 hover:text-slate-700 hover:bg-slate-100 transition-colors"
            aria-label="ปิดหน้าต่าง"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="flex-1 overflow-y-auto p-5 space-y-5">
          {/* Quick Thai templates */}
          <div className="space-y-2">
            <span className="text-xs font-medium text-slate-500">เลือกจากเทมเพลตสำเร็จรูป</span>
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-2">
              {FOLDER_TEMPLATES.map((tpl) => (
                <button
                  key={tpl.id}
                  type="button"
                  onClick={() => {
                    setRawText(tpl.treeText);
                    setColor(tpl.color);
                    setIcon(tpl.icon);
                  }}
                  className="p-3 rounded-lg border border-slate-200 bg-slate-50/70 hover:bg-blue-50/60 hover:border-blue-300 text-left transition-colors cursor-pointer"
                >
                  <div className="text-[13px] font-medium text-slate-900 leading-snug">
                    {tpl.title}
                  </div>
                  <div className="text-xs text-slate-500 mt-1 line-clamp-2 leading-relaxed">
                    {tpl.description}
                  </div>
                </button>
              ))}
            </div>
          </div>

          {/* Editor + live preview */}
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <div className="space-y-1.5 flex flex-col">
              <label
                htmlFor="batch-tree-textarea"
                className="text-sm font-medium text-slate-700"
              >
                รายชื่อโฟลเดอร์
              </label>
              <textarea
                id="batch-tree-textarea"
                value={rawText}
                onChange={(e) => setRawText(e.target.value)}
                rows={10}
                spellCheck={false}
                placeholder={`ชื่อโฟลเดอร์หลัก\n  โฟลเดอร์ย่อยที่ 1\n  โฟลเดอร์ย่อยที่ 2`}
                className="flex-1 w-full p-3 rounded-lg border border-slate-300 font-mono text-[13px] leading-relaxed text-slate-900 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600 resize-none"
              />
            </div>

            <div className="space-y-1.5 flex flex-col">
              <div className="flex items-center justify-between">
                <span className="text-sm font-medium text-slate-700">
                  ตัวอย่างโครงสร้าง
                </span>
                <span className="text-xs text-slate-500 tabular-nums">
                  {parsedNodes.length} โฟลเดอร์
                </span>
              </div>
              <div className="flex-1 rounded-lg border border-slate-200 bg-slate-50 p-3 overflow-y-auto max-h-[260px]">
                {parsedNodes.length === 0 ? (
                  <p className="text-xs text-slate-400 py-8 text-center">
                    ยังไม่มีรายชื่อโฟลเดอร์
                  </p>
                ) : (
                  <ul className="space-y-1">
                    {parsedNodes.map((node) => (
                      <li
                        key={node.tempId}
                        style={{ paddingLeft: `${node.depth * 18}px` }}
                        className="flex items-center gap-2 text-[13px] text-slate-800"
                      >
                        <Folder
                          className="w-3.5 h-3.5 shrink-0"
                          style={{
                            color:
                              FOLDER_COLORS.find((c) => c.key === color)?.swatch ??
                              '#2563EB',
                          }}
                        />
                        <span className="truncate">{node.name}</span>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            </div>
          </div>

          {/* Destination & color */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 pt-1">
            <div className="space-y-1.5">
              <label
                htmlFor="batch-parent-select"
                className="block text-sm font-medium text-slate-700"
              >
                สร้างไว้ใน
              </label>
              <select
                id="batch-parent-select"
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

            <div className="space-y-1.5">
              <span className="block text-sm font-medium text-slate-700">สีชุดโฟลเดอร์</span>
              <div className="h-10 flex items-center gap-2.5">
                {FOLDER_COLORS.map((preset) => (
                  <button
                    key={preset.key}
                    type="button"
                    onClick={() => setColor(preset.key)}
                    style={{ backgroundColor: preset.swatch }}
                    aria-label={`เลือกสี${preset.label}`}
                    className={`w-7 h-7 rounded-full transition-transform cursor-pointer ${
                      color === preset.key
                        ? 'ring-2 ring-offset-2 ring-slate-900 scale-105'
                        : 'hover:scale-105'
                    }`}
                  />
                ))}
              </div>
            </div>
          </div>

          <div className="pt-2 border-t border-slate-100 flex items-center justify-end gap-2">
            <button
              type="button"
              onClick={onClose}
              className="h-9 px-4 rounded-lg border border-slate-200 bg-white text-sm font-medium text-slate-700 hover:bg-slate-50 transition-colors whitespace-nowrap"
            >
              ยกเลิก
            </button>
            <button
              type="submit"
              disabled={parsedNodes.length === 0}
              className="h-9 px-5 rounded-lg bg-blue-600 text-sm font-medium text-white hover:bg-blue-700 disabled:bg-slate-300 disabled:cursor-not-allowed transition-colors whitespace-nowrap"
            >
              สร้างทั้งหมด ({parsedNodes.length})
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
