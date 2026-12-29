import React from 'react';
import { Download, QrCode, ShieldAlert } from 'lucide-react';
import { Button } from '../ui/Button';

interface StudentPassQrSectionProps {
  qrEligible?: boolean;
  qrCodeDataUrl?: string | null;
  status?: string;
  passRef: string;
  compact?: boolean;
  inactiveMessage?: string;
}

export const StudentPassQrSection: React.FC<StudentPassQrSectionProps> = ({
  qrEligible,
  qrCodeDataUrl,
  status,
  passRef,
  compact = false,
  inactiveMessage,
}) => {
  const isUsable = Boolean(qrEligible && qrCodeDataUrl);

  const handleDownload = () => {
    if (!qrCodeDataUrl) return;
    const safeRef = (passRef || 'student-pass').replace(/[^a-zA-Z0-9_-]/g, '_');
    const link = document.createElement('a');
    link.href = qrCodeDataUrl;
    link.download = `${safeRef}-qr.png`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
  };

  if (!isUsable) {
    const normalized = (status || 'PENDING').toUpperCase();
    const message =
      inactiveMessage ||
      (normalized === 'PENDING'
        ? 'QR code will be issued once this pass is approved.'
        : `QR code is unavailable because this pass is ${normalized.toLowerCase().replace(/_/g, ' ')}.`);

    return (
      <div className="rounded-lg border border-slate-200 bg-slate-50/90 p-3.5 text-center space-y-1.5">
        <div className="w-9 h-9 rounded-full bg-slate-200/80 text-slate-500 flex items-center justify-center mx-auto">
          <ShieldAlert className="w-4 h-4" />
        </div>
        <p className="text-xs font-semibold text-slate-700">No Active QR Pass</p>
        <p className="text-[11px] text-slate-500">{message}</p>
      </div>
    );
  }

  return (
    <div
      className={`rounded-xl border border-emerald-200 bg-emerald-50/40 ${
        compact ? 'p-3' : 'p-4'
      } flex flex-col items-center text-center gap-3`}
    >
      <div className="flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-wider text-emerald-800">
        <QrCode className="w-3.5 h-3.5 text-emerald-600" />
        <span>Verified Digital Gate QR</span>
      </div>

      <div className="bg-white p-2.5 rounded-lg border border-slate-200 shadow-xs inline-flex items-center justify-center">
        <img
          src={qrCodeDataUrl!}
          alt={`QR code for ${passRef}`}
          className={compact ? 'w-36 h-36 sm:w-40 sm:h-40 object-contain' : 'w-44 h-44 sm:w-48 sm:h-48 object-contain'}
        />
      </div>

      <div className="space-y-2 w-full flex flex-col items-center">
        <p className="text-[11px] text-slate-600">
          Present this QR code at the campus gate for verification.
        </p>
        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={handleDownload}
          leftIcon={<Download className="w-3.5 h-3.5" />}
          className="bg-white border-emerald-300 text-emerald-800 hover:bg-emerald-50 text-xs"
        >
          Download QR
        </Button>
      </div>
    </div>
  );
};
