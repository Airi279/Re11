import { useEffect, useRef, useState } from 'react';
import { X } from 'lucide-react';
import type { FileEntry, FolderItem } from '../types/folder';

interface NoteModalProps {
  isOpen: boolean;
  editingFile: FileEntry | null;
  defaultFolderId: string | null;
  allFolders: FolderItem[];
  onClose: () => void;
  onSave: (payload: {
    id?: string;
    name: string;
    folderId: string | null;
    content: string;
  }) => void;
}

export function NoteModal({
  isOpen,
  editingFile,
  defaultFolderId,
  allFolders,
  onClose,
  onSave,
}: NoteModalProps) {
  const [name, setName] = useState('');
  const [folderId, setFolderId] = useState<string | null>(defaultFolderId);
  const [content, setContent] = useState('');
  const [error, setError] = useState('');
  const titleRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!isOpen) return;
    if (editingFile) {
      setName(editingFile.name);
      setFolderId(editingFile.folderId);
      setContent(editingFile.content);
    } else {
      setName('');
      setFolderId(defaultFolderId);
      setContent('');
    }
    setError('');
    setTimeout(() => titleRef.current?.focus(), 40);
  }, [isOpen, editingFile, defaultFolderId]);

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

  const buildFolderOptions = (
    parent: string | null,
    depth: number
  ): { id: string; label: string }[] => {
    const out: { id: string; label: string }[] = [];
    const children = activeFolders
      .filter((f) => f.parentId === parent)
      .sort((a, b) => a.name.localeCompare(b.name, 'th'));

    for (const child of children) {
      const prefix = depth > 0 ? `${'— '.repeat(depth)}` : '';
      out.push({ id: child.id, label: `${prefix}${child.name}` });
      out.push(...buildFolderOptions(child.id, depth + 1));
    }
    return out;
  };

  const folderOptions = buildFolderOptions(null, 0);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = name.trim();
    if (!trimmed) {
      setError('กรุณากรอกชื่อไฟล์โน้ต');
      titleRef.current?.focus();
      return;
    }
    onSave({
      id: editingFile?.id,
      name: trimmed,
      folderId,
      content,
    });
    onClose();
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/40"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-labelledby="note-modal-title"
    >
      <div
        className="w-full max-w-[600px] bg-white rounded-xl border border-slate-200 shadow-2xl overflow-hidden"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="px-5 py-4 border-b border-slate-200 flex items-center justify-between">
          <h2 id="note-modal-title" className="text-base font-semibold text-slate-900">
            {editingFile ? 'แก้ไขโน้ต' : 'สร้างโน้ตใหม่'}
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

        <form onSubmit={handleSubmit} className="p-5 space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div className="sm:col-span-2 space-y-1.5">
              <label
                htmlFor="note-name-input"
                className="block text-sm font-medium text-slate-700"
              >
                ชื่อโน้ต / ไฟล์
              </label>
              <input
                ref={titleRef}
                id="note-name-input"
                type="text"
                value={name}
                onChange={(e) => {
                  setName(e.target.value);
                  if (error) setError('');
                }}
                placeholder="เช่น รายการสิ่งที่ต้องทำ.txt"
                className="w-full h-10 px-3 rounded-lg border border-slate-300 text-sm text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
              />
              {error && <p className="text-xs text-red-600">{error}</p>}
            </div>

            <div className="space-y-1.5">
              <label
                htmlFor="note-folder-select"
                className="block text-sm font-medium text-slate-700"
              >
                เก็บในโฟลเดอร์
              </label>
              <select
                id="note-folder-select"
                value={folderId ?? ''}
                onChange={(e) => setFolderId(e.target.value || null)}
                className="w-full h-10 px-3 rounded-lg border border-slate-300 text-sm text-slate-900 bg-white focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
              >
                <option value="">หน้าหลัก</option>
                {folderOptions.map((opt) => (
                  <option key={opt.id} value={opt.id}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="space-y-1.5">
            <label
              htmlFor="note-content-input"
              className="block text-sm font-medium text-slate-700"
            >
              ข้อความ
            </label>
            <textarea
              id="note-content-input"
              value={content}
              onChange={(e) => setContent(e.target.value)}
              rows={9}
              placeholder="พิมพ์รายละเอียดหรือบันทึกข้อความที่นี่..."
              className="w-full p-3 rounded-lg border border-slate-300 text-sm leading-relaxed text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600 resize-y"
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
              บันทึกโน้ต
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
