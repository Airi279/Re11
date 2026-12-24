import type {
  FileEntry,
  FolderColorKey,
  FolderIconKey,
  FolderItem,
  WorkspaceData,
} from '../types/folder';

const STORAGE_KEY = 'klang_folder_workspace_v1';

export function generateId(prefix: string): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return `${prefix}_${crypto.randomUUID()}`;
  }
  return `${prefix}_${Date.now()}_${Math.random().toString(36).slice(2, 9)}`;
}

export function createSeedWorkspace(): WorkspaceData {
  const now = Date.now();
  const min = 60_000;
  const hour = 60 * min;

  const docsId = 'fld_docs';
  const invoiceId = 'fld_invoices';
  const contractId = 'fld_contracts';
  const mediaId = 'fld_media';
  const projectId = 'fld_projects';

  const folders: FolderItem[] = [
    {
      id: docsId,
      name: 'งานเอกสาร',
      parentId: null,
      color: 'cobalt',
      icon: 'briefcase',
      description: 'เอกสารสำนักงาน สัญญา และใบแจ้งหนี้สำคัญ',
      starred: true,
      trashedAt: null,
      createdAt: now - 48 * hour,
      updatedAt: now - 35 * min,
    },
    {
      id: invoiceId,
      name: 'ใบแจ้งหนี้และใบเสร็จ',
      parentId: docsId,
      color: 'emerald',
      icon: 'wallet',
      description: 'เอกสารการเงินประจำเดือนสำหรับยื่นบัญชี',
      starred: false,
      trashedAt: null,
      createdAt: now - 36 * hour,
      updatedAt: now - 3 * hour,
    },
    {
      id: contractId,
      name: 'สัญญาและข้อตกลง',
      parentId: docsId,
      color: 'slate',
      icon: 'file',
      description: 'สำเนาสัญญาที่ลงนามแล้ว',
      starred: false,
      trashedAt: null,
      createdAt: now - 28 * hour,
      updatedAt: now - 6 * hour,
    },
    {
      id: mediaId,
      name: 'รูปภาพและสื่อ',
      parentId: null,
      color: 'amber',
      icon: 'image',
      description: 'ไฟล์ภาพถ่าย โลโก้ และวิดีโอประกอบงาน',
      starred: false,
      trashedAt: null,
      createdAt: now - 24 * hour,
      updatedAt: now - 5 * hour,
    },
    {
      id: projectId,
      name: 'โปรเจกต์ส่วนตัว',
      parentId: null,
      color: 'indigo',
      icon: 'code',
      description: 'โครงสร้างงาน ไอเดีย และโน้ตย่อ',
      starred: true,
      trashedAt: null,
      createdAt: now - 12 * hour,
      updatedAt: now - 18 * min,
    },
  ];

  const files: FileEntry[] = [
    {
      id: 'fil_welcome',
      name: 'คู่มือการใช้งานย่อ.txt',
      folderId: docsId,
      kind: 'note',
      content: `วิธีใช้งานคลังโฟลเดอร์อย่างรวดเร็ว\n\n1. กดปุ่ม "สร้างโฟลเดอร์" เพื่อเพิ่มโฟลเดอร์ใหม่พร้อมเลือกสีและไอคอน\n2. กด "สร้างหลายโฟลเดอร์" เพื่อวางโครงสร้างแบบหลายชั้นหรือเลือกจากเทมเพลต\n3. ลากโฟลเดอร์ไปวางบนโฟลเดอร์อื่นเพื่อจัดหมวดหมู่ใหม่\n4. กด "ดาวน์โหลด ZIP" เพื่อนำโครงสร้างโฟลเดอร์ทั้งหมดไปแตกไฟล์ใช้งานจริงบนคอมพิวเตอร์`,
      mimeType: 'text/plain',
      size: 460,
      starred: false,
      trashedAt: null,
      createdAt: now - 20 * hour,
      updatedAt: now - 30 * min,
    },
  ];

  return {
    version: 1,
    folders,
    files,
  };
}

export function loadWorkspace(): WorkspaceData {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      return createSeedWorkspace();
    }
    const parsed = JSON.parse(raw) as Partial<WorkspaceData>;
    if (!Array.isArray(parsed.folders) || !Array.isArray(parsed.files)) {
      return createSeedWorkspace();
    }
    return {
      version: 1,
      folders: parsed.folders,
      files: parsed.files,
    };
  } catch {
    return createSeedWorkspace();
  }
}

export function saveWorkspace(data: WorkspaceData): boolean {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(data));
    return true;
  } catch {
    return false;
  }
}

export function getDescendantFolderIds(
  folders: FolderItem[],
  rootId: string
): Set<string> {
  const result = new Set<string>();
  const stack = [rootId];
  while (stack.length > 0) {
    const current = stack.pop()!;
    for (const f of folders) {
      if (f.parentId === current && !result.has(f.id)) {
        result.add(f.id);
        stack.push(f.id);
      }
    }
  }
  return result;
}

export function getBreadcrumbs(
  folders: FolderItem[],
  folderId: string | null
): FolderItem[] {
  if (!folderId) return [];
  const map = new Map<string, FolderItem>();
  for (const f of folders) {
    map.set(f.id, f);
  }
  const chain: FolderItem[] = [];
  const visited = new Set<string>();
  let currentId: string | null = folderId;
  while (currentId && !visited.has(currentId)) {
    visited.add(currentId);
    const found = map.get(currentId);
    if (!found) break;
    chain.unshift(found);
    currentId = found.parentId;
  }
  return chain;
}

export function countDirectChildren(
  folders: FolderItem[],
  files: FileEntry[],
  folderId: string
): { folderCount: number; fileCount: number } {
  let folderCount = 0;
  let fileCount = 0;
  for (const f of folders) {
    if (f.parentId === folderId && f.trashedAt === null) folderCount += 1;
  }
  for (const file of files) {
    if (file.folderId === folderId && file.trashedAt === null) fileCount += 1;
  }
  return { folderCount, fileCount };
}

export function formatRelativeThai(timestamp: number): string {
  const diffSec = Math.max(0, Math.floor((Date.now() - timestamp) / 1000));
  if (diffSec < 60) return 'เมื่อสักครู่';
  const diffMin = Math.floor(diffSec / 60);
  if (diffMin < 60) return `${diffMin} นาทีที่แล้ว`;
  const diffHr = Math.floor(diffMin / 60);
  if (diffHr < 24) return `${diffHr} ชม. ที่แล้ว`;
  const diffDay = Math.floor(diffHr / 24);
  if (diffDay < 7) return `${diffDay} วันที่แล้ว`;

  return new Intl.DateTimeFormat('th-TH', {
    day: 'numeric',
    month: 'short',
    year: '2-digit',
  }).format(new Date(timestamp));
}

export function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  const kb = bytes / 1024;
  if (kb < 1024) return `${kb.toFixed(1)} KB`;
  const mb = kb / 1024;
  return `${mb.toFixed(1)} MB`;
}

export function sanitizeFolderName(name: string): string {
  return name.replace(/[\\/:*?"<>|]/g, '-').trim();
}

export interface ParsedTreeNode {
  name: string;
  depth: number;
  tempId: string;
  parentTempId: string | null;
}

export function parseIndentedFolderTree(rawText: string): ParsedTreeNode[] {
  const lines = rawText.split(/\r?\n/);
  const nodes: ParsedTreeNode[] = [];
  const stack: { depth: number; tempId: string }[] = [];

  let counter = 0;
  for (const line of lines) {
    if (!line.trim()) continue;

    // Normalize leading tabs to 2 spaces and detect tree box characters
    const expanded = line
      .replace(/\t/g, '  ')
      .replace(/│/g, ' ')
      .replace(/[├└]──?/g, '  ');

    const leadingSpaces = expanded.match(/^(\s*)/)?.[1].length ?? 0;
    let cleaned = expanded.trim();

    // Strip leading bullets or slash markers
    cleaned = cleaned.replace(/^[-*•]\s+/, '').replace(/\/+$/, '').trim();
    if (!cleaned) continue;

    const depth = Math.floor(leadingSpaces / 2);

    while (stack.length > 0 && stack[stack.length - 1].depth >= depth) {
      stack.pop();
    }

    counter += 1;
    const tempId = `tmp_${counter}`;
    const parentTempId = stack.length > 0 ? stack[stack.length - 1].tempId : null;

    nodes.push({
      name: sanitizeFolderName(cleaned) || cleaned,
      depth: stack.length,
      tempId,
      parentTempId,
    });

    stack.push({ depth, tempId });
  }

  return nodes;
}

export function buildBatchFolders(
  nodes: ParsedTreeNode[],
  baseParentId: string | null,
  color: FolderColorKey,
  icon: FolderIconKey
): FolderItem[] {
  const now = Date.now();
  const idMap = new Map<string, string>();

  return nodes.map((node, index) => {
    const id = generateId('fld');
    idMap.set(node.tempId, id);
    const parentId = node.parentTempId
      ? (idMap.get(node.parentTempId) ?? baseParentId)
      : baseParentId;
    return {
      id,
      name: node.name,
      parentId,
      color,
      icon,
      description: '',
      starred: false,
      trashedAt: null,
      createdAt: now + index,
      updatedAt: now + index,
    };
  });
}

export function getFolderPathString(
  folders: FolderItem[],
  folderId: string | null
): string {
  if (!folderId) return 'หน้าหลัก';
  const crumbs = getBreadcrumbs(folders, folderId);
  if (crumbs.length === 0) return 'หน้าหลัก';
  return crumbs.map((c) => c.name).join(' / ');
}
