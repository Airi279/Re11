import { useRef, useState } from 'react';
import {
  ChevronDown,
  ChevronRight,
  Clock,
  Download,
  FolderRoot,
  Plus,
  Star,
  Trash2,
  Upload,
  X,
} from 'lucide-react';
import type { FileEntry, FolderItem, NavSection } from '../types/folder';
import { FolderGraphic } from './FolderIcon';

interface SidebarProps {
  folders: FolderItem[];
  files: FileEntry[];
  activeSection: NavSection;
  activeFolderId: string | null;
  onSelectSection: (section: NavSection) => void;
  onSelectFolder: (folderId: string) => void;
  onCreateFolder: (parentId: string | null) => void;
  onDropItem: (
    targetFolderId: string | null,
    dragType: 'folder' | 'file',
    dragId: string
  ) => void;
  onExportJson: () => void;
  onImportJson: (file: File) => void;
  isOpenMobile: boolean;
  onCloseMobile: () => void;
}

export function Sidebar({
  folders,
  files,
  activeSection,
  activeFolderId,
  onSelectSection,
  onSelectFolder,
  onCreateFolder,
  onDropItem,
  onExportJson,
  onImportJson,
  isOpenMobile,
  onCloseMobile,
}: SidebarProps) {
  const [expandedIds, setExpandedIds] = useState<Set<string>>(() => {
    const initial = new Set<string>();
    for (const f of folders) {
      if (f.parentId === null) initial.add(f.id);
    }
    return initial;
  });
  const [dragOverId, setDragOverId] = useState<string | null | undefined>(undefined);
  const importInputRef = useRef<HTMLInputElement>(null);

  const activeFolders = folders.filter((f) => f.trashedAt === null);
  const activeFiles = files.filter((f) => f.trashedAt === null);

  const totalCount = activeFolders.length + activeFiles.length;
  const starredCount =
    activeFolders.filter((f) => f.starred).length +
    activeFiles.filter((f) => f.starred).length;
  const trashCount =
    folders.filter((f) => f.trashedAt !== null).length +
    files.filter((f) => f.trashedAt !== null).length;

  const toggleExpand = (id: string) => {
    setExpandedIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  };

  const handleDragOver = (e: React.DragEvent, targetId: string | null) => {
    e.preventDefault();
    e.dataTransfer.dropEffect = 'move';
    setDragOverId(targetId);
  };

  const handleDrop = (e: React.DragEvent, targetId: string | null) => {
    e.preventDefault();
    setDragOverId(undefined);
    const raw = e.dataTransfer.getData('application/x-klang-item');
    if (!raw) return;
    try {
      const parsed = JSON.parse(raw) as { type: 'folder' | 'file'; id: string };
      onDropItem(targetId, parsed.type, parsed.id);
    } catch {
      // Ignore invalid drag payloads
    }
  };

  const renderTree = (parentId: string | null, depth: number) => {
    const children = activeFolders
      .filter((f) => f.parentId === parentId)
      .sort((a, b) => a.name.localeCompare(b.name, 'th'));

    if (children.length === 0) return null;

    return children.map((folder) => {
      const hasChildren = activeFolders.some((f) => f.parentId === folder.id);
      const isExpanded = expandedIds.has(folder.id);
      const isSelected = activeSection === 'all' && activeFolderId === folder.id;
      const isDropTarget = dragOverId === folder.id;

      return (
        <div key={folder.id}>
          <div
            draggable
            onDragStart={(e) => {
              e.dataTransfer.setData(
                'application/x-klang-item',
                JSON.stringify({ type: 'folder', id: folder.id })
              );
              e.dataTransfer.effectAllowed = 'move';
            }}
            onDragOver={(e) => handleDragOver(e, folder.id)}
            onDragLeave={() => setDragOverId(undefined)}
            onDrop={(e) => handleDrop(e, folder.id)}
            style={{ paddingLeft: `${8 + depth * 16}px` }}
            className={`group flex items-center gap-1 pr-2 h-9 rounded-lg transition-colors cursor-pointer select-none ${
              isDropTarget
                ? 'bg-blue-50 ring-1 ring-blue-500 text-blue-700'
                : isSelected
                  ? 'bg-slate-200/80 text-slate-900 font-medium'
                  : 'text-slate-700 hover:bg-slate-200/50'
            }`}
            onClick={() => {
              onSelectFolder(folder.id);
              onCloseMobile();
            }}
          >
            <button
              type="button"
              onClick={(e) => {
                e.stopPropagation();
                toggleExpand(folder.id);
              }}
              className={`w-5 h-5 flex items-center justify-center rounded hover:bg-slate-300/50 shrink-0 ${
                hasChildren ? 'text-slate-500' : 'opacity-0 pointer-events-none'
              }`}
              aria-label={isExpanded ? 'ย่อโฟลเดอร์ย่อย' : 'ขยายโฟลเดอร์ย่อย'}
            >
              {isExpanded ? (
                <ChevronDown className="w-3.5 h-3.5" />
              ) : (
                <ChevronRight className="w-3.5 h-3.5" />
              )}
            </button>

            <FolderGraphic color={folder.color} icon={folder.icon} size="sm" />

            <span className="text-[13.5px] truncate flex-1 ml-1.5">{folder.name}</span>

            <button
              type="button"
              onClick={(e) => {
                e.stopPropagation();
                onCreateFolder(folder.id);
                setExpandedIds((prev) => new Set(prev).add(folder.id));
              }}
              className="opacity-0 group-hover:opacity-100 focus-visible:opacity-100 w-6 h-6 rounded flex items-center justify-center text-slate-500 hover:text-slate-900 hover:bg-slate-300/60 transition-opacity shrink-0"
              title="สร้างโฟลเดอร์ย่อย"
              aria-label={`สร้างโฟลเดอร์ย่อยใน ${folder.name}`}
            >
              <Plus className="w-3.5 h-3.5" />
            </button>
          </div>

          {hasChildren && isExpanded && <div>{renderTree(folder.id, depth + 1)}</div>}
        </div>
      );
    });
  };

  const navItems: {
    id: NavSection;
    label: string;
    icon: React.ReactNode;
    count?: number;
  }[] = [
    {
      id: 'all',
      label: 'โฟลเดอร์ทั้งหมด',
      icon: <FolderRoot className="w-4 h-4 shrink-0" />,
      count: totalCount,
    },
    {
      id: 'starred',
      label: 'ติดดาว',
      icon: <Star className="w-4 h-4 shrink-0" />,
      count: starredCount,
    },
    {
      id: 'recent',
      label: 'ล่าสุด',
      icon: <Clock className="w-4 h-4 shrink-0" />,
    },
    {
      id: 'trash',
      label: 'ถังขยะ',
      icon: <Trash2 className="w-4 h-4 shrink-0" />,
      count: trashCount,
    },
  ];

  const sidebarContent = (
    <aside className="flex flex-col h-full w-[264px] bg-[#F3F5F8] border-r border-slate-200 select-none">
      {/* Brand header */}
      <div className="h-14 px-4 flex items-center justify-between border-b border-slate-200/80 shrink-0">
        <button
          type="button"
          onClick={() => {
            onSelectSection('all');
            onCloseMobile();
          }}
          className="flex items-center gap-2.5 text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 rounded-md"
        >
          <FolderGraphic color="cobalt" icon="folder" size="sm" />
          <span className="text-[15px] font-semibold tracking-tight text-slate-900 whitespace-nowrap">
            คลังโฟลเดอร์
          </span>
        </button>

        <button
          type="button"
          onClick={onCloseMobile}
          className="lg:hidden w-8 h-8 flex items-center justify-center rounded-md text-slate-500 hover:bg-slate-200/70 hover:text-slate-900"
          aria-label="ปิดเมนู"
        >
          <X className="w-4 h-4" />
        </button>
      </div>

      {/* Scrollable navigation */}
      <div className="flex-1 overflow-y-auto px-3 py-3 space-y-5">
        <nav className="space-y-0.5" aria-label="หมวดหมู่หลัก">
          {navItems.map((item) => {
            const isActive =
              activeSection === item.id &&
              (item.id !== 'all' || activeFolderId === null);
            const isRootDrop = item.id === 'all' && dragOverId === null;

            return (
              <button
                key={item.id}
                type="button"
                onClick={() => {
                  onSelectSection(item.id);
                  onCloseMobile();
                }}
                onDragOver={
                  item.id === 'all' ? (e) => handleDragOver(e, null) : undefined
                }
                onDragLeave={
                  item.id === 'all' ? () => setDragOverId(undefined) : undefined
                }
                onDrop={item.id === 'all' ? (e) => handleDrop(e, null) : undefined}
                className={`w-full h-9 px-2.5 rounded-lg flex items-center justify-between text-[13.5px] transition-colors whitespace-nowrap ${
                  isRootDrop
                    ? 'bg-blue-50 ring-1 ring-blue-500 text-blue-700'
                    : isActive
                      ? 'bg-slate-200/85 text-slate-900 font-medium'
                      : 'text-slate-700 hover:bg-slate-200/50'
                }`}
              >
                <span className="flex items-center gap-2.5 min-w-0">
                  <span className={isActive ? 'text-blue-600' : 'text-slate-500'}>
                    {item.icon}
                  </span>
                  <span className="truncate">{item.label}</span>
                </span>
                {typeof item.count === 'number' && item.count > 0 && (
                  <span className="text-xs text-slate-500 tabular-nums ml-2">
                    {item.count}
                  </span>
                )}
              </button>
            );
          })}
        </nav>

        {/* Recursive folder tree */}
        <div>
          <div className="px-2.5 mb-1.5 flex items-center justify-between">
            <span className="text-xs font-medium text-slate-500">โครงสร้างโฟลเดอร์</span>
            <button
              type="button"
              onClick={() => onCreateFolder(activeFolderId)}
              className="w-6 h-6 rounded flex items-center justify-center text-slate-500 hover:text-slate-900 hover:bg-slate-200/70 transition-colors"
              title="เพิ่มโฟลเดอร์ใหม่"
              aria-label="เพิ่มโฟลเดอร์ใหม่"
            >
              <Plus className="w-3.5 h-3.5" />
            </button>
          </div>

          {activeFolders.length === 0 ? (
            <p className="px-2.5 py-2 text-xs text-slate-400">ยังไม่มีโฟลเดอร์</p>
          ) : (
            <div className="space-y-0.5">{renderTree(null, 0)}</div>
          )}
        </div>
      </div>

      {/* Backup footer */}
      <div className="p-3 border-t border-slate-200/80 space-y-1 shrink-0">
        <div className="grid grid-cols-2 gap-1.5">
          <button
            type="button"
            onClick={onExportJson}
            className="h-8 px-2.5 rounded-md border border-slate-200 bg-white text-xs font-medium text-slate-700 hover:bg-slate-50 hover:text-slate-900 flex items-center justify-center gap-1.5 transition-colors whitespace-nowrap"
          >
            <Download className="w-3.5 h-3.5 text-slate-500 shrink-0" />
            <span>สำรองข้อมูล</span>
          </button>
          <button
            type="button"
            onClick={() => importInputRef.current?.click()}
            className="h-8 px-2.5 rounded-md border border-slate-200 bg-white text-xs font-medium text-slate-700 hover:bg-slate-50 hover:text-slate-900 flex items-center justify-center gap-1.5 transition-colors whitespace-nowrap"
          >
            <Upload className="w-3.5 h-3.5 text-slate-500 shrink-0" />
            <span>นำเข้า JSON</span>
          </button>
        </div>
        <input
          ref={importInputRef}
          type="file"
          accept="application/json,.json"
          className="hidden"
          onChange={(e) => {
            const file = e.target.files?.[0];
            if (file) {
              onImportJson(file);
              e.target.value = '';
            }
          }}
        />
      </div>
    </aside>
  );

  return (
    <>
      {/* Desktop sidebar */}
      <div className="hidden lg:block h-full shrink-0">{sidebarContent}</div>

      {/* Mobile drawer */}
      {isOpenMobile && (
        <div className="lg:hidden fixed inset-0 z-50 flex">
          <div
            className="fixed inset-0 bg-slate-900/35 transition-opacity"
            onClick={onCloseMobile}
            aria-hidden="true"
          />
          <div className="relative z-10 h-full shadow-xl">{sidebarContent}</div>
        </div>
      )}
    </>
  );
}
