import { useEffect, useState } from 'react';
import { FolderRoot, X } from 'lucide-react';
import type { FolderItem } from '../types/folder';
import { getDescendantFolderIds } from '../utils/storage';
import { FolderGraphic } from './FolderIcon';

interface MoveModalProps {
  isOpen: boolean;
  itemType: 'folder' | 'file';
  itemId: string;
  itemName: string;
  currentParentId: string | null;
  allFolders: FolderItem[];
  onClose: () => void;
  onMove: (targetParentId: string | null) => void;
}

export function MoveModal({
  isOpen,
  itemType,
  itemId,
  itemName,
  currentParentId,
  allFolders,
  onClose,
  onMove,
}: MoveModalProps) {
  const [selectedParentId, setSelectedParentId] = useState<string | null>(currentParentId);

  useEffect(() => {
    if (!isOpen) return;
    setSelectedParentId(currentParentId);
  }, [isOpen, currentParentId]);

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
  const blockedIds =
    itemType === 'folder'
      ? new Set<string>([itemId, ...getDescendantFolderIds(activeFolders, itemId)])
      : new Set<string>();

  const renderOptions = (parentId: string | null, depth: number): React.ReactNode => {
    const children = activeFolders
      .filter((f) => f.parentId === parentId && !blockedIds.has(f.id))
      .sort((a, b) => a.name.localeCompare(b.name, 'th'));

    return children.map((folder) => {
      const isSelected = selectedParentId === folder.id;
      return (
        <div key={folder.id}>
          <button
            type="button"
            onClick={() => setSelectedParentId(folder.id)}
            style={{ paddingLeft: `${12 + depth * 18}px` }}
            className={`w-full h-9 pr-3 rounded-lg flex items-center gap-2 text-sm transition-colors text-left ${
              isSelected
                ? 'bg-blue-50 text-blue-700 font-medium ring-1 ring-inset ring-blue-500'
                : 'text-slate-700 hover:bg-slate-100'
            }`}
          >
            <FolderGraphic color={folder.color} icon={folder.icon} size="sm" />
            <span className="truncate">{folder.name}</span>
          </button>
          {renderOptions(folder.id, depth + 1)}
        </div>
      );
    });
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/40"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-labelledby="move-modal-title"
    >
      <div
        className="w-full max-w-[420px] bg-white rounded-xl border border-slate-200 shadow-2xl overflow-hidden"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="px-5 py-4 border-b border-slate-200 flex items-center justify-between">
          <div className="min-w-0 pr-3">
            <h2 id="move-modal-title" className="text-base font-semibold text-slate-900">
              ย้ายไปยังโฟลเดอร์
            </h2>
            <p className="text-xs text-slate-500 truncate mt-0.5">{itemName}</p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="w-8 h-8 rounded-lg flex items-center justify-center text-slate-400 hover:text-slate-700 hover:bg-slate-100 shrink-0"
            aria-label="ปิดหน้าต่าง"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-4">
          <div className="max-h-[280px] overflow-y-auto space-y-0.5 border border-slate-200 rounded-lg p-1.5">
            <button
              type="button"
              onClick={() => setSelectedParentId(null)}
              className={`w-full h-9 px-3 rounded-lg flex items-center gap-2 text-sm transition-colors text-left ${
                selectedParentId === null
                  ? 'bg-blue-50 text-blue-700 font-medium ring-1 ring-inset ring-blue-500'
                  : 'text-slate-700 hover:bg-slate-100'
              }`}
            >
              <FolderRoot className="w-4 h-4 text-slate-500 shrink-0" />
              <span>หน้าหลัก (ระดับบนสุด)</span>
            </button>
            {renderOptions(null, 1)}
          </div>

          <div className="mt-4 flex items-center justify-end gap-2">
            <button
              type="button"
              onClick={onClose}
              className="h-9 px-4 rounded-lg border border-slate-200 bg-white text-sm font-medium text-slate-700 hover:bg-slate-50 transition-colors"
            >
              ยกเลิก
            </button>
            <button
              type="button"
              onClick={() => {
                onMove(selectedParentId);
                onClose();
              }}
              className="h-9 px-5 rounded-lg bg-blue-600 text-sm font-medium text-white hover:bg-blue-700 transition-colors"
            >
              ย้ายมาที่นี่
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
