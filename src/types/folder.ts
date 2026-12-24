export type FolderColorKey =
  | 'cobalt'
  | 'slate'
  | 'emerald'
  | 'amber'
  | 'rose'
  | 'indigo';

export type FolderIconKey =
  | 'folder'
  | 'briefcase'
  | 'file'
  | 'image'
  | 'code'
  | 'wallet'
  | 'video'
  | 'music'
  | 'archive'
  | 'book';

export interface FolderColorPreset {
  key: FolderColorKey;
  label: string;
  tab: string;
  body: string;
  stroke: string;
  swatch: string;
  iconTint: string;
}

export const FOLDER_COLORS: FolderColorPreset[] = [
  {
    key: 'cobalt',
    label: 'น้ำเงิน',
    tab: '#2563EB',
    body: '#3B82F6',
    stroke: '#1D4ED8',
    swatch: '#2563EB',
    iconTint: '#EFF6FF',
  },
  {
    key: 'slate',
    label: 'เทาหิน',
    tab: '#475569',
    body: '#64748B',
    stroke: '#334155',
    swatch: '#475569',
    iconTint: '#F1F5F9',
  },
  {
    key: 'emerald',
    label: 'เขียว',
    tab: '#059669',
    body: '#10B981',
    stroke: '#047857',
    swatch: '#059669',
    iconTint: '#ECFDF5',
  },
  {
    key: 'amber',
    label: 'เหลืองอำพัน',
    tab: '#D97706',
    body: '#F59E0B',
    stroke: '#B45309',
    swatch: '#D97706',
    iconTint: '#FFFBEB',
  },
  {
    key: 'rose',
    label: 'แดงกุหลาบ',
    tab: '#E11D48',
    body: '#F43F5E',
    stroke: '#BE123C',
    swatch: '#E11D48',
    iconTint: '#FFF1F2',
  },
  {
    key: 'indigo',
    label: 'คราม',
    tab: '#4F46E5',
    body: '#6366F1',
    stroke: '#4338CA',
    swatch: '#4F46E5',
    iconTint: '#EEF2FF',
  },
];

export const FOLDER_COLOR_MAP: Record<FolderColorKey, FolderColorPreset> =
  FOLDER_COLORS.reduce(
    (acc, preset) => {
      acc[preset.key] = preset;
      return acc;
    },
    {} as Record<FolderColorKey, FolderColorPreset>
  );

export interface FolderIconOption {
  key: FolderIconKey;
  label: string;
}

export const FOLDER_ICON_OPTIONS: FolderIconOption[] = [
  { key: 'folder', label: 'ทั่วไป' },
  { key: 'briefcase', label: 'งาน' },
  { key: 'file', label: 'เอกสาร' },
  { key: 'image', label: 'รูปภาพ' },
  { key: 'wallet', label: 'การเงิน' },
  { key: 'code', label: 'โปรเจกต์โค้ด' },
  { key: 'video', label: 'วิดีโอ' },
  { key: 'music', label: 'เสียง/เพลง' },
  { key: 'book', label: 'คู่มือ/เรียน' },
  { key: 'archive', label: 'เก็บถาวร' },
];

export interface FolderItem {
  id: string;
  name: string;
  parentId: string | null;
  color: FolderColorKey;
  icon: FolderIconKey;
  description: string;
  starred: boolean;
  trashedAt: number | null;
  createdAt: number;
  updatedAt: number;
}

export interface FileEntry {
  id: string;
  name: string;
  folderId: string | null;
  kind: 'note' | 'file';
  content: string;
  mimeType: string;
  size: number;
  starred: boolean;
  trashedAt: number | null;
  createdAt: number;
  updatedAt: number;
}

export interface WorkspaceData {
  version: number;
  folders: FolderItem[];
  files: FileEntry[];
}

export type NavSection = 'all' | 'starred' | 'recent' | 'trash';
export type ViewMode = 'grid' | 'list';
export type SortField = 'name' | 'updatedAt' | 'createdAt';
export type SortDirection = 'asc' | 'desc';

export interface FolderTemplate {
  id: string;
  title: string;
  description: string;
  color: FolderColorKey;
  icon: FolderIconKey;
  treeText: string;
}

export const FOLDER_TEMPLATES: FolderTemplate[] = [
  {
    id: 'client-project',
    title: 'งานโปรเจกต์ลูกค้า',
    description: 'บรีฟ ดีไซน์ เอกสารส่งมอบ และใบเสนอราคา',
    color: 'cobalt',
    icon: 'briefcase',
    treeText: `โปรเจกต์ลูกค้าใหม่
  01_บรีฟและข้อกำหนด
  02_การออกแบบ
    ฉบับร่าง
    ฉบับอนุมัติ
  03_ไฟล์ต้นฉบับ
  04_ส่งมอบงาน
  05_เอกสารและสัญญา`,
  },
  {
    id: 'annual-finance',
    title: 'บัญชีและการเงินรายปี',
    description: 'รายรับ รายจ่าย ใบกำกับภาษี และสลิปโอนเงิน',
    color: 'emerald',
    icon: 'wallet',
    treeText: `การเงินปี_2569
  ใบเสร็จรายจ่าย
    ไตรมาส_1
    ไตรมาส_2
    ไตรมาส_3
    ไตรมาส_4
  ใบแจ้งหนี้และรายรับ
  เอกสารภาษี
  สลิปและรายการเดินบัญชี`,
  },
  {
    id: 'photo-media',
    title: 'คลังรูปภาพและวิดีโอ',
    description: 'แยกตามไฟล์ดิบ ไฟล์แต่งแล้ว และงานโพสต์',
    color: 'amber',
    icon: 'image',
    treeText: `สื่อและคอนเทนต์
  ภาพถ่ายต้นฉบับ
  ภาพที่แต่งแล้ว
  วิดีโอดิบ
  ไฟล์ตัดต่อ
  พร้อมเผยแพร่`,
  },
  {
    id: 'personal-docs',
    title: 'เอกสารส่วนตัวสำคัญ',
    description: 'บัตรประชาชน การศึกษา สุขภาพ และประกัน',
    color: 'slate',
    icon: 'file',
    treeText: `เอกสารส่วนตัว
  บัตรและทะเบียน
  การศึกษาและใบรับรอง
  สุขภาพและประกัน
  สัญญาที่อยู่อาศัย`,
  },
];
