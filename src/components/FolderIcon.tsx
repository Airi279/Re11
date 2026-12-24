import {
  Archive,
  BookOpen,
  Briefcase,
  Code2,
  FileText,
  Folder,
  Image as ImageIcon,
  Music,
  Video,
  Wallet,
} from 'lucide-react';
import {
  FOLDER_COLOR_MAP,
  type FolderColorKey,
  type FolderIconKey,
} from '../types/folder';

interface GlyphProps {
  icon: FolderIconKey;
  className?: string;
}

export function FolderCategoryGlyph({ icon, className = 'w-4 h-4' }: GlyphProps) {
  switch (icon) {
    case 'briefcase':
      return <Briefcase className={className} />;
    case 'file':
      return <FileText className={className} />;
    case 'image':
      return <ImageIcon className={className} />;
    case 'code':
      return <Code2 className={className} />;
    case 'wallet':
      return <Wallet className={className} />;
    case 'video':
      return <Video className={className} />;
    case 'music':
      return <Music className={className} />;
    case 'archive':
      return <Archive className={className} />;
    case 'book':
      return <BookOpen className={className} />;
    default:
      return <Folder className={className} />;
  }
}

interface FolderGraphicProps {
  color: FolderColorKey;
  icon: FolderIconKey;
  size?: 'sm' | 'md' | 'lg';
}

export function FolderGraphic({ color, icon, size = 'lg' }: FolderGraphicProps) {
  const palette = FOLDER_COLOR_MAP[color] ?? FOLDER_COLOR_MAP.cobalt;

  if (size === 'sm') {
    return (
      <svg
        width="18"
        height="15"
        viewBox="0 0 24 20"
        fill="none"
        className="shrink-0"
        aria-hidden="true"
      >
        <path
          d="M1 4.5C1 2.84315 2.34315 1.5 4 1.5H8.67157C9.46722 1.5 10.2303 1.81607 10.7929 2.37868L12.1213 3.70711C12.6839 4.26972 13.447 4.58579 14.2426 4.58579H20C21.6569 4.58579 23 5.92893 23 7.58579V16C23 17.6569 21.6569 19 20 19H4C2.34315 19 1 17.6569 1 16V4.5Z"
          fill={palette.tab}
        />
        <rect x="1" y="6.5" width="22" height="12.5" rx="2.5" fill={palette.body} />
      </svg>
    );
  }

  if (size === 'md') {
    return (
      <div className="relative w-10 h-8 shrink-0" aria-hidden="true">
        <svg viewBox="0 0 40 32" fill="none" className="w-full h-full">
          <path
            d="M1 6C1 3.79086 2.79086 2 5 2H14.5C15.8261 2 17.0979 2.52678 18.0355 3.46447L20.0711 5.5C21.0088 6.43768 22.2805 6.96447 23.6066 6.96447H35C37.2091 6.96447 39 8.75533 39 10.9645V27C39 29.2091 37.2091 31 35 31H5C2.79086 31 1 29.2091 1 27V6Z"
            fill={palette.tab}
          />
          <rect x="1" y="9.5" width="38" height="21.5" rx="3.5" fill={palette.body} />
          <path
            d="M1 13C1 11.067 2.567 9.5 4.5 9.5H35.5C37.433 9.5 39 11.067 39 13V14.5H1V13Z"
            fill="#FFFFFF"
            fillOpacity="0.14"
          />
        </svg>
        {icon !== 'folder' && (
          <div className="absolute inset-0 pt-2.5 flex items-center justify-center text-white/95">
            <FolderCategoryGlyph icon={icon} className="w-4 h-4 stroke-[2]" />
          </div>
        )}
      </div>
    );
  }

  return (
    <div className="relative w-14 h-11 shrink-0" aria-hidden="true">
      <svg viewBox="0 0 56 44" fill="none" className="w-full h-full">
        <path
          d="M1 8C1 4.68629 3.68629 2 7 2H20.3431C21.9344 2 23.4606 2.63214 24.5858 3.75736L27.4142 6.58579C28.5394 7.711 30.0656 8.34315 31.6569 8.34315H49C52.3137 8.34315 55 11.0294 55 14.3431V37C55 40.3137 52.3137 43 49 43H7C3.68629 43 1 40.3137 1 37V8Z"
          fill={palette.tab}
        />
        <rect x="1" y="12.5" width="54" height="30.5" rx="5" fill={palette.body} />
        <path
          d="M1 17.5C1 14.7386 3.23858 12.5 6 12.5H50C52.7614 12.5 55 14.7386 55 17.5V19H1V17.5Z"
          fill="#FFFFFF"
          fillOpacity="0.16"
        />
      </svg>
      {icon !== 'folder' && (
        <div className="absolute inset-0 pt-3 flex items-center justify-center text-white/95">
          <FolderCategoryGlyph icon={icon} className="w-5 h-5 stroke-[1.9]" />
        </div>
      )}
    </div>
  );
}
