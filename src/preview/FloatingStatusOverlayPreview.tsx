import { useEffect, useRef, useState } from 'react';
import type { CloneStatus, PreviewClone } from './IceCreamData';

interface FloatingStatusOverlayPreviewProps {
  clones: PreviewClone[];
  disablePulse: boolean;
  cpuPercent: number;
  ramPercent: number;
  onClose: () => void;
}

function getStatusColor(status: CloneStatus): string {
  switch (status) {
    case 'IN_GAME':
      return '#4ADE80';
    case 'WAITING':
      return '#FACC15';
    case 'NEED_VERIFY':
    case 'DISCONNECTED':
      return '#FB7185';
  }
}

function getStatusLabel(status: CloneStatus, sec: number): string {
  switch (status) {
    case 'IN_GAME':
      return `${sec}s`;
    case 'WAITING':
      return `open ${sec}s`;
    case 'NEED_VERIFY':
      return `verify ${sec}s`;
    case 'DISCONNECTED':
      return `offline ${sec}s`;
  }
}

export function FloatingStatusOverlayPreview({
  clones,
  disablePulse,
  cpuPercent,
  ramPercent,
  onClose,
}: FloatingStatusOverlayPreviewProps) {
  const overlayRef = useRef<HTMLDivElement>(null);
  const dragRef = useRef<{
    pointerId: number;
    startX: number;
    startY: number;
    originX: number;
    originY: number;
  } | null>(null);
  const [offset, setOffset] = useState({ x: 0, y: 0 });
  const [tick, setTick] = useState(0);

  useEffect(() => {
    const id = window.setInterval(() => setTick((t) => t + 1), 1000);
    return () => window.clearInterval(id);
  }, []);

  const peak = Math.max(cpuPercent, ramPercent);
  const statsColor = peak >= 90 ? '#FB7185' : peak >= 70 ? '#FACC15' : '#4ADE80';

  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if ((e.target as HTMLElement).closest('button')) return;
    e.currentTarget.setPointerCapture(e.pointerId);
    dragRef.current = {
      pointerId: e.pointerId,
      startX: e.clientX,
      startY: e.clientY,
      originX: offset.x,
      originY: offset.y,
    };
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    const drag = dragRef.current;
    if (!drag || drag.pointerId !== e.pointerId) return;
    const dx = e.clientX - drag.startX;
    const dy = drag.startY - e.clientY;
    setOffset({
      x: Math.max(-110, Math.min(110, drag.originX + dx)),
      y: Math.max(-10, Math.min(540, drag.originY + dy)),
    });
  };

  const handlePointerUp = (e: React.PointerEvent<HTMLDivElement>) => {
    if (dragRef.current?.pointerId === e.pointerId) {
      dragRef.current = null;
    }
  };

  return (
    <div
      ref={overlayRef}
      onPointerDown={handlePointerDown}
      onPointerMove={handlePointerMove}
      onPointerUp={handlePointerUp}
      onPointerCancel={handlePointerUp}
      className="absolute left-1/2 z-30 flex flex-col items-center select-none touch-none cursor-grab active:cursor-grabbing"
      style={{
        bottom: `${92 + offset.y}px`,
        transform: `translateX(calc(-50% + ${offset.x}px))`,
      }}
      title="ลากย้ายตำแหน่งหน้าต่างแท็บสถานะได้"
    >
      {/* 1) Dedicated floating CPU/RAM% pill above the status card */}
      <div
        className="mb-1.5 rounded-full px-3 py-1 font-mono text-[10.5px] whitespace-nowrap"
        style={{
          backgroundColor: 'rgba(22, 13, 9, 0.92)',
          border: '1px solid #C68B59',
          color: statsColor,
          boxShadow: '0 8px 20px rgba(0, 0, 0, 0.65)',
        }}
      >
        CPU {cpuPercent}% • RAM {ramPercent}%
      </div>

      {/* 2) Compact translucent dark chocolate floating status window */}
      <div
        className="w-[268px] rounded-[16px] px-2.5 pt-1.5 pb-2"
        style={{
          backgroundColor: 'rgba(22, 13, 9, 0.92)',
          border: '1px solid #C68B59',
          boxShadow: '0 10px 26px rgba(0, 0, 0, 0.72)',
        }}
      >
        {/* Header bar: -----------------------x */}
        <div className="flex items-center gap-2 pb-1 pl-0.5">
          <div className="h-[2px] flex-1 rounded-full bg-[#C68B59]/55" />
          <button
            type="button"
            onClick={onClose}
            aria-label="ปิดแถบลอยและหยุด Watchdog"
            className="rounded-[10px] px-2 py-0.5 text-[12px] font-bold leading-none text-[#FFF8E7] cursor-pointer hover:brightness-110 active:scale-95"
            style={{ backgroundColor: 'rgba(251, 113, 133, 0.35)' }}
          >
            ✕
          </button>
        </div>

        {/* Account status rows */}
        <div className="max-h-[150px] overflow-y-auto space-y-[3px] px-0.5">
          {clones.length === 0 ? (
            <div className="py-0.5 text-[11px] text-[#FFF8E7]">
              🟢 กำลังเตรียมตัวโคลน...
            </div>
          ) : (
            clones.map((clone, idx) => {
              const color = getStatusColor(clone.status);
              const shouldPulse =
                !disablePulse &&
                (clone.status === 'IN_GAME' || clone.status === 'WAITING');
              const baseSec = clone.lastSignalSec ?? 12 + idx * 9;
              const elapsedSec =
                clone.status === 'IN_GAME' ? baseSec : baseSec + (tick % 60);

              return (
                <div
                  key={clone.packageName}
                  className="flex items-center gap-1.5 font-mono text-[11px] leading-[15px]"
                >
                  <span
                    className={`w-[9px] h-[9px] rounded-full shrink-0 ${
                      shouldPulse ? 'animate-pulse' : ''
                    }`}
                    style={{ backgroundColor: color }}
                  />
                  <span className="flex-1 min-w-0 truncate text-[#FFF8E7]">
                    {clone.username || clone.displayLabel}
                  </span>
                  <span className="ml-2 shrink-0 whitespace-nowrap text-right" style={{ color }}>
                    {getStatusLabel(clone.status, elapsedSec)}
                  </span>
                </div>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
}
