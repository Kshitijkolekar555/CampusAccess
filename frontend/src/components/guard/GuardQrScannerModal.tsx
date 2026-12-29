import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Html5Qrcode } from 'html5-qrcode';
import { motion, AnimatePresence } from 'framer-motion';
import {
  QrCode,
  X,
  Camera,
  CameraOff,
  CheckCircle2,
  AlertTriangle,
  ArrowRight,
  LogOut,
  LogIn,
  RotateCcw,
  ShieldCheck,
  Keyboard,
  Clock,
} from 'lucide-react';
import { toast } from 'sonner';
import { gateQrApi } from '../../api/gateQr';
import { Gate, QrScanResponse, QrVerifyResponse } from '../../types';

interface GuardQrScannerModalProps {
  isOpen: boolean;
  onClose: () => void;
  gates: Gate[];
  defaultGateId: number;
  onScanCompleted: () => void;
}

const SCANNER_REGION_ID = 'guard-qr-reader-region';

export const GuardQrScannerModal: React.FC<GuardQrScannerModalProps> = ({
  isOpen,
  onClose,
  gates,
  defaultGateId,
  onScanCompleted,
}) => {
  const [selectedGateId, setSelectedGateId] = useState<number>(defaultGateId);
  const [manualPayload, setManualPayload] = useState('');
  const [scanNotes, setScanNotes] = useState('');
  const [verifiedPass, setVerifiedPass] = useState<QrVerifyResponse | null>(null);
  const [verifiedPayload, setVerifiedPayload] = useState<string>('');
  const [scanResult, setScanResult] = useState<QrScanResponse | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const [isVerifying, setIsVerifying] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [cameraActive, setCameraActive] = useState(false);
  const [cameraStarting, setCameraStarting] = useState(false);
  const [cameraError, setCameraError] = useState<string | null>(null);

  const scannerRef = useRef<Html5Qrcode | null>(null);
  const scanLockRef = useRef(false);
  const lastDecodedRef = useRef<{ payload: string; ts: number }>({ payload: '', ts: 0 });

  useEffect(() => {
    if (defaultGateId) {
      setSelectedGateId(defaultGateId);
    }
  }, [defaultGateId]);

  const stopCamera = useCallback(async () => {
    const instance = scannerRef.current;
    scannerRef.current = null;
    if (instance) {
      try {
        if (instance.isScanning) {
          await instance.stop();
        }
      } catch {
        // Ignore cleanup stop errors if camera was already stopped
      }
      try {
        instance.clear();
      } catch {
        // Ignore DOM clear warnings
      }
    }
    setCameraActive(false);
    setCameraStarting(false);
  }, []);

  const handleVerifyPayload = useCallback(
    async (rawPayload: string) => {
      const payload = rawPayload.trim();
      if (!payload || scanLockRef.current) return;

      const now = Date.now();
      if (lastDecodedRef.current.payload === payload && now - lastDecodedRef.current.ts < 2500) {
        return;
      }
      lastDecodedRef.current = { payload, ts: now };

      scanLockRef.current = true;
      setIsVerifying(true);
      setErrorMessage(null);
      setScanResult(null);

      await stopCamera();

      try {
        const preview = await gateQrApi.verifyQr(payload);
        setVerifiedPass(preview);
        setVerifiedPayload(payload);
        setManualPayload(payload);
      } catch (err: any) {
        const msg = err.response?.data?.message || err.message || 'QR verification failed';
        setVerifiedPass(null);
        setVerifiedPayload('');
        setErrorMessage(msg);
        toast.error(msg);
      } finally {
        setIsVerifying(false);
        scanLockRef.current = false;
      }
    },
    [stopCamera]
  );

  const startCamera = useCallback(async () => {
    if (!isOpen || scannerRef.current || cameraStarting) return;
    setCameraError(null);
    setCameraStarting(true);

    try {
      const scanner = new Html5Qrcode(SCANNER_REGION_ID);
      scannerRef.current = scanner;

      await scanner.start(
        { facingMode: 'environment' },
        {
          fps: 10,
          qrbox: { width: 220, height: 220 },
          aspectRatio: 1.0,
        },
        (decodedText) => {
          handleVerifyPayload(decodedText);
        },
        () => {
          // Ignore per-frame decode misses while scanning
        }
      );

      setCameraActive(true);
    } catch (err: any) {
      scannerRef.current = null;
      setCameraActive(false);
      const msg =
        typeof err === 'string'
          ? err
          : err?.message || 'Camera permission denied or no camera available. Use USB/manual QR input below.';
      setCameraError(msg);
    } finally {
      setCameraStarting(false);
    }
  }, [isOpen, cameraStarting, handleVerifyPayload]);

  // Reset modal state cleanly and request camera ONLY when opened
  useEffect(() => {
    if (isOpen) {
      setVerifiedPass(null);
      setVerifiedPayload('');
      setScanResult(null);
      setErrorMessage(null);
      setManualPayload('');
      setScanNotes('');
      lastDecodedRef.current = { payload: '', ts: 0 };

      const timer = window.setTimeout(() => {
        startCamera();
      }, 120);
      return () => {
        window.clearTimeout(timer);
        stopCamera();
      };
    } else {
      stopCamera();
    }
  }, [isOpen]); // eslint-disable-line react-hooks/exhaustive-deps

  const handleConfirmScan = async () => {
    if (!verifiedPass || !verifiedPayload || isSubmitting) return;
    if (!selectedGateId) {
      toast.error('Please select a valid gate before recording movement.');
      return;
    }

    setIsSubmitting(true);
    setErrorMessage(null);

    try {
      const res = await gateQrApi.scanQr({
        qrPayload: verifiedPayload,
        gateId: selectedGateId,
        action: verifiedPass.suggestedAction,
        notes: scanNotes.trim() || undefined,
      });
      setScanResult(res);
      setVerifiedPass(null);
      setVerifiedPayload('');
      setScanNotes('');
      toast.success(res.message);
      onScanCompleted();
    } catch (err: any) {
      const msg = err.response?.data?.message || err.message || 'Failed to record QR movement';
      setErrorMessage(msg);
      toast.error(msg);
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleScanNext = () => {
    setVerifiedPass(null);
    setVerifiedPayload('');
    setScanResult(null);
    setErrorMessage(null);
    setManualPayload('');
    setScanNotes('');
    lastDecodedRef.current = { payload: '', ts: 0 };
    startCamera();
  };

  const handleManualSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!manualPayload.trim()) {
      toast.error('Enter or scan a QR payload first.');
      return;
    }
    lastDecodedRef.current = { payload: '', ts: 0 };
    handleVerifyPayload(manualPayload);
  };

  if (!isOpen) return null;

  const activeGateName =
    gates.find((g) => g.id === selectedGateId)?.name || `Gate #${selectedGateId}`;

  return (
    <AnimatePresence>
      <div
        className="fixed inset-0 z-50 bg-slate-900/70 backdrop-blur-xs flex items-center justify-center p-4 overflow-y-auto"
        onClick={() => {
          stopCamera();
          onClose();
        }}
      >
        <motion.div
          initial={{ opacity: 0, scale: 0.96, y: 12 }}
          animate={{ opacity: 1, scale: 1, y: 0 }}
          exit={{ opacity: 0, scale: 0.96, y: 12 }}
          transition={{ duration: 0.2 }}
          onClick={(e) => e.stopPropagation()}
          className="max-w-lg w-full max-h-[92vh] overflow-y-auto bg-white border border-slate-200 rounded-2xl shadow-2xl overflow-hidden"
        >
          {/* Modal Header */}
          <div className="bg-[#0f172a] text-white p-4 sm:px-5 flex items-center justify-between">
            <div className="flex items-center gap-2.5">
              <div className="w-9 h-9 rounded-lg bg-indigo-500/20 border border-indigo-400/30 flex items-center justify-center text-indigo-300">
                <QrCode className="w-5 h-5" />
              </div>
              <div>
                <h3 className="text-sm sm:text-base font-bold text-white leading-snug">
                  Unified Gate QR Scanner
                </h3>
                <p className="text-[11px] text-slate-400">
                  Verifies Student, Hostel, Faculty &amp; Visitor Passes
                </p>
              </div>
            </div>
            <button
              type="button"
              onClick={() => {
                stopCamera();
                onClose();
              }}
              aria-label="Close QR scanner"
              className="w-8 h-8 rounded-lg bg-slate-800 hover:bg-slate-700 flex items-center justify-center text-slate-300 hover:text-white transition"
            >
              <X className="w-4 h-4" />
            </button>
          </div>

          <div className="p-4 sm:p-5 space-y-4">
            {/* Active Gate Bar */}
            <div className="bg-slate-50 border border-slate-200 rounded-lg p-3 flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <div className="flex items-center gap-2 text-xs text-slate-700">
                <ShieldCheck className="w-4 h-4 text-indigo-600 shrink-0" />
                <span className="font-semibold">Terminal Gate:</span>
              </div>
              {gates.length > 0 ? (
                <select
                  value={selectedGateId}
                  onChange={(e) => setSelectedGateId(Number(e.target.value))}
                  disabled={isSubmitting}
                  className="bg-white border border-slate-300 rounded-md px-2.5 py-1.5 text-xs font-medium text-slate-900 focus:outline-none focus:border-indigo-600"
                >
                  {gates.map((gate) => (
                    <option key={gate.id} value={gate.id}>
                      {gate.name} (#{gate.id})
                    </option>
                  ))}
                </select>
              ) : (
                <span className="text-xs font-mono font-semibold text-slate-800">
                  {activeGateName}
                </span>
              )}
            </div>

            {/* Camera Viewport (shown while scanning before verify/result) */}
            {!verifiedPass && !scanResult && (
              <div className="space-y-3">
                <div className="rounded-xl border border-slate-200 bg-slate-950 overflow-hidden relative">
                  <div
                    id={SCANNER_REGION_ID}
                    className="w-full min-h-[240px] flex items-center justify-center text-slate-400"
                  />
                  {!cameraActive && !cameraStarting && (
                    <div className="absolute inset-0 flex flex-col items-center justify-center p-4 text-center bg-slate-900/95 text-slate-300 space-y-2">
                      <CameraOff className="w-8 h-8 text-slate-400" />
                      <p className="text-xs font-medium">
                        {cameraError || 'Camera preview inactive'}
                      </p>
                      <button
                        type="button"
                        onClick={startCamera}
                        className="bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-semibold px-3 py-1.5 rounded-md flex items-center gap-1.5 transition"
                      >
                        <Camera className="w-3.5 h-3.5" />
                        <span>Enable Camera Scanner</span>
                      </button>
                    </div>
                  )}
                </div>

                {/* USB / Manual QR Fallback Input */}
                <form onSubmit={handleManualSubmit} className="space-y-2">
                  <label className="text-[11px] font-semibold text-slate-600 flex items-center gap-1.5">
                    <Keyboard className="w-3.5 h-3.5 text-slate-400" />
                    <span>USB Barcode Scanner / Manual QR Payload</span>
                  </label>
                  <div className="flex gap-2">
                    <input
                      type="text"
                      value={manualPayload}
                      onChange={(e) => setManualPayload(e.target.value)}
                      placeholder="Scan with USB reader or paste CAQR1... payload"
                      className="flex-1 bg-slate-50 border border-slate-300 rounded-lg px-3 py-2 text-xs font-mono text-slate-900 focus:outline-none focus:border-indigo-600 focus:bg-white"
                    />
                    <button
                      type="submit"
                      disabled={isVerifying || !manualPayload.trim()}
                      className="bg-slate-900 hover:bg-slate-800 text-white text-xs font-semibold px-3.5 py-2 rounded-lg transition disabled:opacity-50 shrink-0"
                    >
                      {isVerifying ? 'Verifying...' : 'Verify QR'}
                    </button>
                  </div>
                </form>
              </div>
            )}

            {/* Verification / Scan Error Banner */}
            {errorMessage && (
              <div className="rounded-xl border border-rose-200 bg-rose-50 p-3.5 flex items-start gap-2.5 text-xs text-rose-800">
                <AlertTriangle className="w-4 h-4 text-rose-600 shrink-0 mt-0.5" />
                <div className="flex-1 space-y-2">
                  <p className="font-semibold">QR Scan Rejected</p>
                  <p className="text-rose-700">{errorMessage}</p>
                  {!verifiedPass && !scanResult && !cameraActive && (
                    <button
                      type="button"
                      onClick={handleScanNext}
                      className="inline-flex items-center gap-1 text-xs font-semibold text-rose-800 underline"
                    >
                      <RotateCcw className="w-3 h-3" />
                      Resume Scanner
                    </button>
                  )}
                </div>
              </div>
            )}

            {/* Verified Pass Preview & Guard Confirmation */}
            {verifiedPass && (
              <div className="rounded-xl border border-indigo-200 bg-indigo-50/40 p-4 space-y-3.5">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <span className="inline-block text-[10px] font-bold uppercase tracking-wider px-2 py-0.5 rounded bg-indigo-100 text-indigo-800 border border-indigo-200">
                      {verifiedPass.passTypeLabel}
                    </span>
                    <h4 className="text-base font-bold text-slate-900 mt-1">
                      {verifiedPass.holderName}
                    </h4>
                    <p className="text-xs font-mono text-slate-600">
                      {verifiedPass.passReference}
                      {verifiedPass.holderIdentifier ? ` · ${verifiedPass.holderIdentifier}` : ''}
                    </p>
                  </div>
                  <span
                    className={`text-xs font-bold px-2.5 py-1 rounded-full border shrink-0 ${
                      verifiedPass.suggestedAction === 'OUT'
                        ? 'bg-amber-100 text-amber-900 border-amber-300'
                        : 'bg-emerald-100 text-emerald-900 border-emerald-300'
                    }`}
                  >
                    {verifiedPass.suggestedAction}
                  </span>
                </div>

                {verifiedPass.actionLabel && (
                  <p className="text-[11px] font-medium text-indigo-800 bg-indigo-100/70 border border-indigo-200 rounded-md px-2.5 py-1.5">
                    {verifiedPass.actionLabel}
                    {verifiedPass.passType === 'FAC' ? ' — Faculty departure does not require QR scanning.' : ''}
                  </p>
                )}

                <div className="grid grid-cols-2 gap-2.5 bg-white border border-slate-200 rounded-lg p-3 text-xs">
                  <div>
                    <span className="text-slate-400 text-[11px] block">Current Status</span>
                    <span className="font-semibold text-slate-800">{verifiedPass.currentStatus}</span>
                  </div>
                  <div>
                    <span className="text-slate-400 text-[11px] block">After Confirmation</span>
                    <span className="font-semibold text-indigo-700 flex items-center gap-1">
                      <ArrowRight className="w-3 h-3" />
                      {verifiedPass.resultingStatus}
                    </span>
                  </div>
                  <div>
                    <span className="text-slate-400 text-[11px] block">Department / Host</span>
                    <span className="font-medium text-slate-800">
                      {verifiedPass.departmentOrHost || 'Campus'}
                    </span>
                  </div>
                  <div>
                    <span className="text-slate-400 text-[11px] block">Purpose</span>
                    <span className="font-medium text-slate-800 truncate block">
                      {verifiedPass.purpose || 'Gate Pass'}
                    </span>
                  </div>
                </div>

                <div>
                  <label className="text-xs font-semibold text-slate-700 block mb-1">
                    Guard Remarks (Optional)
                  </label>
                  <input
                    type="text"
                    value={scanNotes}
                    onChange={(e) => setScanNotes(e.target.value)}
                    placeholder={`Confirming ${verifiedPass.suggestedAction} at ${activeGateName}`}
                    className="w-full bg-white border border-slate-300 rounded-lg px-3 py-2 text-xs text-slate-900 focus:outline-none focus:border-indigo-600"
                  />
                </div>

                <div className="flex flex-col sm:flex-row justify-end gap-2 pt-2 border-t border-indigo-200/70">
                  <button
                    type="button"
                    disabled={isSubmitting}
                    onClick={handleScanNext}
                    className="px-3.5 py-2 rounded-lg border border-slate-300 bg-white hover:bg-slate-50 text-xs font-medium text-slate-700 transition"
                  >
                    Cancel / Rescan
                  </button>
                  <button
                    type="button"
                    disabled={isSubmitting}
                    onClick={handleConfirmScan}
                    className={`px-4 py-2 rounded-lg text-white text-xs font-semibold flex items-center justify-center gap-1.5 shadow-xs transition disabled:opacity-50 ${
                      verifiedPass.suggestedAction === 'OUT'
                        ? 'bg-amber-600 hover:bg-amber-700'
                        : 'bg-emerald-600 hover:bg-emerald-700'
                    }`}
                  >
                    {verifiedPass.suggestedAction === 'OUT' ? (
                      <LogOut className="w-4 h-4" />
                    ) : (
                      <LogIn className="w-4 h-4" />
                    )}
                    <span>
                      {isSubmitting
                        ? 'Recording...'
                        : `Confirm ${verifiedPass.suggestedAction} (${verifiedPass.passType})`}
                    </span>
                  </button>
                </div>
              </div>
            )}

            {/* Scan Success Confirmation */}
            {scanResult && (
              <div className="rounded-xl border border-emerald-200 bg-emerald-50/70 p-4 space-y-3 text-center">
                <div className="w-11 h-11 rounded-full bg-emerald-100 border border-emerald-300 text-emerald-700 flex items-center justify-center mx-auto">
                  <CheckCircle2 className="w-6 h-6" />
                </div>
                <div>
                  <span className="text-[11px] font-bold uppercase tracking-wider text-emerald-700">
                    {scanResult.passTypeLabel} · {scanResult.direction} Recorded
                  </span>
                  <h4 className="text-base font-bold text-slate-900 mt-0.5">
                    {scanResult.holderName}
                  </h4>
                  <p className="text-xs text-slate-600 mt-0.5">{scanResult.message}</p>
                </div>

                <div className="grid grid-cols-2 gap-2 bg-white border border-emerald-200 rounded-lg p-3 text-xs text-left">
                  <div>
                    <span className="text-slate-400 text-[11px] block">Status Transition</span>
                    <span className="font-semibold text-slate-800">
                      {scanResult.previousStatus} → {scanResult.updatedStatus}
                    </span>
                  </div>
                  <div>
                    <span className="text-slate-400 text-[11px] block">Gate &amp; Time</span>
                    <span className="font-mono text-slate-800 flex items-center gap-1">
                      <Clock className="w-3 h-3 text-slate-400 shrink-0" />
                      {new Date(scanResult.recordedAt).toLocaleTimeString()} ({scanResult.gateName})
                    </span>
                  </div>
                </div>

                {scanResult.isLateReturn && (
                  <p className="text-xs font-semibold text-amber-800 bg-amber-100 border border-amber-300 rounded-md px-3 py-1.5">
                    Flagged as Late Return (after expected return time)
                  </p>
                )}

                <div className="flex justify-center gap-2 pt-2">
                  <button
                    type="button"
                    onClick={handleScanNext}
                    className="bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-semibold px-4 py-2 rounded-lg transition flex items-center gap-1.5 shadow-xs"
                  >
                    <QrCode className="w-4 h-4" />
                    <span>Scan Next Pass</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      stopCamera();
                      onClose();
                    }}
                    className="bg-white hover:bg-slate-50 border border-slate-300 text-slate-700 text-xs font-medium px-4 py-2 rounded-lg transition"
                  >
                    Done
                  </button>
                </div>
              </div>
            )}
          </div>
        </motion.div>
      </div>
    </AnimatePresence>
  );
};
