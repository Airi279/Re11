import { useState } from 'react';
import { Check, Copy, X } from 'lucide-react';

interface ScriptPreviewModalProps {
  isOpen: boolean;
  code: string;
  fileName: string;
  onClose: () => void;
}

export function ScriptPreviewModal({
  isOpen,
  code,
  fileName,
  onClose,
}: ScriptPreviewModalProps) {
  const [copied, setCopied] = useState(false);

  if (!isOpen) return null;

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(code);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // Ignore clipboard failures in restricted preview iframes
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/65"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
    >
      <div
        className="w-full max-w-[540px] rounded-2xl bg-[#2A1811] border border-[#C68B59]/45 shadow-2xl overflow-hidden flex flex-col max-h-[85vh]"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="px-4 py-3.5 border-b border-[#C68B59]/25 flex items-center justify-between">
          <div>
            <div className="font-mono text-sm font-semibold text-[#FFF8E7]">
              {fileName}
            </div>
            <div className="text-[11px] text-[#D7C0AE] mt-0.5">
              ฝัง packageName อัตโนมัติ + รองรับทั้ง POST JSON และ GET fallback
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="w-8 h-8 rounded-full flex items-center justify-center text-[#D7C0AE] hover:bg-[#362017] hover:text-[#FFF8E7]"
            aria-label="ปิด"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-4 overflow-auto flex-1 bg-[#160D09]">
          <pre className="font-mono text-[11px] leading-[1.55] text-[#E09145] whitespace-pre">
            {code}
          </pre>
        </div>

        <div className="px-4 py-3 border-t border-[#C68B59]/25 flex items-center justify-end gap-2 bg-[#2A1811]">
          <button
            type="button"
            onClick={onClose}
            className="h-9 px-4 rounded-full text-xs font-medium text-[#D7C0AE] hover:bg-[#362017] cursor-pointer"
          >
            ปิด
          </button>
          <button
            type="button"
            onClick={handleCopy}
            className="h-9 px-4 rounded-full bg-gradient-to-r from-[#E09145] to-[#B86B28] text-[#160D09] text-xs font-bold inline-flex items-center gap-1.5 cursor-pointer"
          >
            {copied ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
            <span>{copied ? 'คัดลอกแล้ว' : 'คัดลอกโค้ด'}</span>
          </button>
        </div>
      </div>
    </div>
  );
}
