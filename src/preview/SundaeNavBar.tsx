import type { ComponentType } from 'react';

export interface NavBarItem {
  id: string;
  label: string;
  icon: ComponentType<{ className?: string }>;
}

interface SundaeNavBarProps {
  items: NavBarItem[];
  selectedId: string;
  onSelect: (id: string) => void;
}

/**
 * 1:1 Web mirror of SundaeComponents.kt -> FloatingSundaeNavBar
 * Rounded dark chocolate pill (#22130D), 40px circular caramel highlight on active icon,
 * label displayed only when selected.
 */
export function SundaeNavBar({ items, selectedId, onSelect }: SundaeNavBarProps) {
  return (
    <div className="absolute inset-x-0 bottom-0 px-[18px] py-[10px] z-30 pointer-events-none">
      <div
        className="w-full rounded-[36px] bg-[#22130D] border border-[#C68B59]/35 px-3 py-2 flex items-center justify-evenly pointer-events-auto"
        style={{ boxShadow: '0 10px 28px rgba(0,0,0,0.72)' }}
      >
        {items.map((item) => {
          const Icon = item.icon;
          const selected = item.id === selectedId;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => onSelect(item.id)}
              className="rounded-full px-2.5 py-1.5 flex items-center gap-2 transition-colors cursor-pointer"
            >
              <div
                className="w-[40px] h-[40px] rounded-full flex items-center justify-center shrink-0 transition-all"
                style={{
                  background: selected
                    ? 'linear-gradient(135deg, #E09145 0%, #B86B28 100%)'
                    : 'transparent',
                }}
              >
                <Icon
                  className={`w-[22px] h-[22px] ${
                    selected ? 'text-[#160D09]' : 'text-[#D7C0AE]'
                  }`}
                />
              </div>
              {selected && (
                <span className="text-[13px] font-bold text-[#E09145] whitespace-nowrap">
                  {item.label}
                </span>
              )}
            </button>
          );
        })}
      </div>
    </div>
  );
}
