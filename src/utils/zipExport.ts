import JSZip from 'jszip';
import type { FileEntry, FolderItem, WorkspaceData } from '../types/folder';
import { getDescendantFolderIds, sanitizeFolderName } from './storage';

function triggerDownload(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  document.body.removeChild(anchor);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export async function exportFoldersAsZip(
  folders: FolderItem[],
  files: FileEntry[],
  rootFolderId: string | null,
  zipLabel?: string
): Promise<void> {
  const zip = new JSZip();
  const activeFolders = folders.filter((f) => f.trashedAt === null);
  const activeFiles = files.filter((f) => f.trashedAt === null);

  let targetFolderIds: Set<string>;
  if (rootFolderId) {
    const desc = getDescendantFolderIds(activeFolders, rootFolderId);
    desc.add(rootFolderId);
    targetFolderIds = desc;
  } else {
    targetFolderIds = new Set(activeFolders.map((f) => f.id));
  }

  const folderMap = new Map<string, FolderItem>();
  for (const f of activeFolders) {
    folderMap.set(f.id, f);
  }

  const resolveRelativePath = (folderId: string | null): string => {
    if (!folderId) return '';
    const segments: string[] = [];
    const visited = new Set<string>();
    let current: string | null = folderId;

    while (current && !visited.has(current)) {
      visited.add(current);
      const item = folderMap.get(current);
      if (!item) break;
      segments.unshift(sanitizeFolderName(item.name) || 'โฟลเดอร์');
      if (rootFolderId && current === rootFolderId) {
        break;
      }
      current = item.parentId;
    }

    return segments.join('/');
  };

  // Ensure every folder (including empty folders) exists inside the ZIP archive
  for (const f of activeFolders) {
    if (!targetFolderIds.has(f.id)) continue;
    const relPath = resolveRelativePath(f.id);
    if (relPath) {
      zip.folder(relPath);
    }
  }

  // Add notes and text file contents inside their respective folders
  for (const file of activeFiles) {
    const belongsHere = rootFolderId
      ? file.folderId !== null && targetFolderIds.has(file.folderId)
      : file.folderId === null || targetFolderIds.has(file.folderId);
    if (!belongsHere) continue;

    const dirPath = resolveRelativePath(file.folderId);
    const safeName = sanitizeFolderName(file.name) || 'note.txt';
    const fullPath = dirPath ? `${dirPath}/${safeName}` : safeName;

    if (file.kind === 'note' || file.content) {
      const contentPath =
        file.kind === 'note' && !fullPath.includes('.') ? `${fullPath}.txt` : fullPath;
      zip.file(contentPath, file.content);
    }
  }

  const blob = await zip.generateAsync({ type: 'blob' });
  const dateTag = new Date().toISOString().slice(0, 10);
  const safeZipName = sanitizeFolderName(zipLabel || 'klang-folders') || 'klang-folders';
  triggerDownload(blob, `${safeZipName}-${dateTag}.zip`);
}

export function exportWorkspaceJson(data: WorkspaceData): void {
  const blob = new Blob([JSON.stringify(data, null, 2)], {
    type: 'application/json;charset=utf-8',
  });
  const dateTag = new Date().toISOString().slice(0, 10);
  triggerDownload(blob, `klang-folders-backup-${dateTag}.json`);
}

export function parseWorkspaceJson(raw: string): WorkspaceData | null {
  try {
    const parsed = JSON.parse(raw) as Partial<WorkspaceData>;
    if (!Array.isArray(parsed.folders) || !Array.isArray(parsed.files)) {
      return null;
    }
    return {
      version: 1,
      folders: parsed.folders,
      files: parsed.files,
    };
  } catch {
    return null;
  }
}
