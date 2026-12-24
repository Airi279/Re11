import type { DeviceMode } from './IceCreamData';

interface ChocolateHeaderProps {
  title: string;
  subtitle: string;
  deviceMode: DeviceMode;
  onChangeMode: (mode: DeviceMode) => void;
  useDisplayFont?: boolean;
}

/**
 * 1:1 Web mirror of SundaeComponents.kt -> MeltingChocolateDripHeader + TopRightModeSwitcherPill
 */
export function ChocolateHeader({
  title,
  subtitle,
  deviceMode,
  onChangeMode,
  useDisplayFont = false,
}: ChocolateHeaderProps) {
  const isMaster = deviceMode === 'master';

  return (
    <div className="relative w-full shrink-0">
      {/* Melting Chocolate Drip Wave Canvas (118dp height matching Compose) */}
      <svg
        viewBox="0 0 400 118"
        preserveAspectRatio="none"
        className="w-full h-[118px] block pointer-events-none select-none"
        aria-hidden="true"
      >
        <defs>
          <linearGradient id="sundaeDripGrad" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="#4B2B1C" />
            <stop offset="55%" stopColor="#331C12" />
            <stop offset="100%" stopColor="#26140D" />
          </linearGradient>
        </defs>
        {/* Soft drop shadow */}
        <path
          d="M0,0 L400,0 L400,66.08 C376,61.36 360,108.56 336,106.2 C312,103.84 304,59 276,64.9 C252,70.8 240,115.64 212,112.1 C184,108.56 180,61.36 148,63.72 C120,66.08 108,101.48 84,99.12 C56,96.76 48,61.36 24,68.44 Q8,73.16 0,66.08 Z"
          fill="rgba(0,0,0,0.45)"
          transform="translate(0,2)"
        />
        {/* Main glossy chocolate sauce */}
        <path
          d="M0,0 L400,0 L400,66.08 C376,61.36 360,108.56 336,106.2 C312,103.84 304,59 276,64.9 C252,70.8 240,115.64 212,112.1 C184,108.56 180,61.36 148,63.72 C120,66.08 108,101.48 84,99.12 C56,96.76 48,61.36 24,68.44 Q8,73.16 0,66.08 Z"
          fill="url(#sundaeDripGrad)"
        />
        {/* Glossy caramel sheen highlights on drip tips */}
        <circle cx="210" cy="97.94" r="6.49" fill="rgba(198,139,89,0.28)" />
        <circle cx="334" cy="92.04" r="4.96" fill="rgba(198,139,89,0.24)" />
        <circle cx="82" cy="86.14" r="4.25" fill="rgba(198,139,89,0.20)" />
        {/* Top waffle sheen line */}
        <line
          x1="16"
          y1="9.44"
          x2="384"
          y2="9.44"
          stroke="rgba(224,145,69,0.22)"
          strokeWidth="2"
        />
      </svg>

      {/* Foreground Logo + Title + TopRightModeSwitcherPill */}
      <div className="absolute inset-x-0 top-0 px-4 py-3.5 flex items-center gap-3">
        <div
          className="w-[50px] h-[50px] rounded-full bg-[#160D09] border-[1.5px] border-[#E09145]/75 shrink-0 overflow-hidden"
          style={{ boxShadow: '0 4px 12px rgba(0,0,0,0.55)' }}
        >
          <img
            src="/ic_ice_cream_fg.png"
            alt="Ice Cream Logo"
            className="w-full h-full object-cover"
          />
        </div>

        <div className="min-w-0 flex-1 flex flex-col gap-0.5">
          <div
            className={`text-[24px] leading-[29px] tracking-[-0.5px] font-bold text-[#FFF8E7] truncate ${
              useDisplayFont ? 'font-display' : ''
            }`}
          >
            {title}
          </div>
          <div className="text-[12px] leading-[16px] text-[#D7C0AE] truncate">
            {subtitle}
          </div>
        </div>

        {/* Exact TopRightModeSwitcherPill: 📱 Master | ☁️ Cloud */}
        <div
          className="h-[48px] rounded-full bg-[#160D09]/85 border border-[#C68B59]/55 p-1 flex items-center gap-0.5 shrink-0"
          style={{ boxShadow: '0 4px 10px rgba(0,0,0,0.4)' }}
        >
          <button
            type="button"
            onClick={() => onChangeMode('master')}
            className={`h-[40px] px-2.5 rounded-full text-[11px] leading-[14px] tracking-[0.2px] font-mono whitespace-nowrap transition-colors cursor-pointer ${
              isMaster
                ? 'bg-gradient-to-r from-[#E09145] to-[#B86B28] text-[#160D09] font-bold'
                : 'text-[#D7C0AE] font-medium hover:text-[#FFF8E7]'
            }`}
          >
            📱 Master
          </button>
          <button
            type="button"
            onClick={() => onChangeMode('worker')}
            className={`h-[40px] px-2.5 rounded-full text-[11px] leading-[14px] tracking-[0.2px] font-mono whitespace-nowrap transition-colors cursor-pointer ${
              !isMaster
                ? 'bg-gradient-to-r from-[#E09145] to-[#B86B28] text-[#160D09] font-bold'
                : 'text-[#D7C0AE] font-medium hover:text-[#FFF8E7]'
            }`}
          >
            ☁️ Cloud
          </button>
        </div>
      </div>
    </div>
  );
}
