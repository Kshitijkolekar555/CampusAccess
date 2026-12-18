import React, { useState, useRef, useEffect, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  ArrowLeft, ArrowRight, Camera, CheckCircle2, UserPlus, Sparkles,
  AlertCircle, RefreshCw, Users, CameraOff, Loader2, X, Shield,
  Phone, Mail, MapPin, Car, FileText, ScanFace, ChevronDown,
} from 'lucide-react';
import { motion, AnimatePresence } from 'framer-motion';
import { toast } from 'sonner';
import { visitorApi } from '../api/visitors';
import { VisitorWebcamModal } from '../components/visitor/VisitorWebcamModal';
import type { VisitorRecognitionResponse } from '../types';
import facultiesData from '../data/faculties.json';

/* ── colour tokens ────────────────────────────────────────────────────────── */
const C = {
  ink:    '#14171c',
  paper:  '#fafaf8',
  line:   '#e2e0da',
  text:   '#1c1c1a',
  mute:   '#8c887e',
  accent: '#2f5d7c',
  green:  '#047857',
};

/* ── Underline Input ──────────────────────────────────────────────────────── */
interface UInputProps {
  label: string;
  type?: string;
  value: string;
  onChange: (v: string) => void;
  placeholder?: string;
  icon?: React.ReactNode;
  required?: boolean;
  disabled?: boolean;
  list?: string;
}
const UInput: React.FC<UInputProps> = ({ label, type = 'text', value, onChange, placeholder, icon, required, disabled, list }) => {
  const [focused, setFocused] = useState(false);
  return (
    <div style={{ marginBottom: 18 }}>
      <label style={{
        display: 'block', fontFamily: 'Inter,sans-serif', fontSize: 11,
        fontWeight: 500, letterSpacing: '0.06em', textTransform: 'uppercase',
        color: C.mute, marginBottom: 7,
      }}>{label}{required && <span style={{ color: '#e53e3e', marginLeft: 3 }}>*</span>}</label>
      <div style={{
        display: 'flex', alignItems: 'center', gap: 8,
        borderBottom: `1px solid ${disabled ? C.line : focused ? C.text : C.line}`,
        paddingBottom: 8, transition: 'border-color 0.15s',
        opacity: disabled ? 0.55 : 1,
      }}>
        {icon && <span style={{ color: focused ? C.text : C.mute, flexShrink: 0, display: 'flex' }}>{icon}</span>}
        <input
          type={type} value={value} onChange={e => onChange(e.target.value)}
          placeholder={placeholder} required={required} disabled={disabled}
          list={list}
          onFocus={() => setFocused(true)} onBlur={() => setFocused(false)}
          style={{
            flex: 1, background: 'transparent', border: 'none', outline: 'none',
            fontFamily: 'Inter,sans-serif', fontSize: 14, color: C.text,
            caretColor: C.accent,
          }}
        />
      </div>
    </div>
  );
};

/* ── USelect ──────────────────────────────────────────────────────────────── */
const USelect: React.FC<{
  label: string; value: string; onChange: (v: string) => void;
  options: { value: string; label: string }[]; required?: boolean;
}> = ({ label, value, onChange, options, required }) => (
  <div style={{ marginBottom: 18 }}>
    <label style={{
      display: 'block', fontFamily: 'Inter,sans-serif', fontSize: 11,
      fontWeight: 500, letterSpacing: '0.06em', textTransform: 'uppercase',
      color: C.mute, marginBottom: 7,
    }}>{label}{required && <span style={{ color: '#e53e3e', marginLeft: 3 }}>*</span>}</label>
    <select value={value} onChange={e => onChange(e.target.value)} required={required}
      style={{
        width: '100%', background: 'transparent', border: 'none',
        borderBottom: `1px solid ${C.line}`, paddingBottom: 8, paddingTop: 2,
        fontFamily: 'Inter,sans-serif', fontSize: 14, color: C.text, outline: 'none',
        appearance: 'none', cursor: 'pointer',
      }}>
      <option value="">Select…</option>
      {options.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
    </select>
  </div>
);

/* ── Step type ───────────────────────────────────────────────────────────── */
type Step = 'CAMERA' | 'RECOGNIZING' | 'RETURNING' | 'REGISTER' | 'CONFIRM';

/* ── HOST options ─────────────────────────────────────────────────────────── */
interface HostComboboxProps {
  label: string;
  value: string;
  onChange: (v: string) => void;
  options: any[];
  placeholder?: string;
}

const HostCombobox: React.FC<HostComboboxProps> = ({
  label, value, onChange, options, placeholder = 'e.g. Prof. Sharma',
}) => {
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState('');
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const handleClickOutside = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  const filtered = React.useMemo(() => {
    const q = (open ? query : '').trim().toLowerCase();
    if (!q) return options.slice(0, 50);
    return options
      .filter(
        (f) =>
          f.name?.toLowerCase().includes(q) ||
          f.department?.toLowerCase().includes(q) ||
          (f.empNo && String(f.empNo).toLowerCase().includes(q))
      )
      .slice(0, 50);
  }, [options, query, open]);

  return (
    <div ref={containerRef} style={{ position: 'relative', marginBottom: 18 }}>
      <label style={{
        display: 'block', fontSize: 10.5, fontWeight: 700,
        letterSpacing: '0.1em', textTransform: 'uppercase',
        color: C.mute, marginBottom: 6,
      }}>
        {label}
      </label>
      <div style={{
        display: 'flex', alignItems: 'center', gap: 8,
        borderBottom: `1.5px solid ${open ? C.ink : C.line}`,
        paddingBottom: 7, transition: 'border-color 0.2s',
      }}>
        <span style={{ color: C.mute, display: 'flex', flexShrink: 0 }}><Shield size={14} /></span>
        <input
          type="text"
          value={value}
          onFocus={() => {
            setQuery('');
            setOpen(true);
          }}
          onChange={(e) => {
            const v = e.target.value;
            onChange(v);
            setQuery(v);
            setOpen(true);
          }}
          placeholder={placeholder}
          style={{
            flex: 1, background: 'transparent', border: 'none', outline: 'none',
            fontSize: 13.5, fontWeight: 500, color: C.text, padding: 0,
            fontFamily: 'inherit',
          }}
        />
        {value && (
          <button
            type="button"
            onClick={() => {
              onChange('');
              setQuery('');
              setOpen(true);
            }}
            title="Clear host"
            style={{
              background: 'none', border: 'none', padding: 2, cursor: 'pointer',
              color: C.mute, display: 'flex', alignItems: 'center',
            }}
          >
            <X size={14} />
          </button>
        )}
        <button
          type="button"
          onClick={() => {
            setQuery('');
            setOpen((prev) => !prev);
          }}
          title="Toggle faculty list"
          style={{
            background: 'none', border: 'none', padding: 2, cursor: 'pointer',
            color: C.mute, display: 'flex', alignItems: 'center',
          }}
        >
          <ChevronDown size={14} style={{ transform: open ? 'rotate(180deg)' : 'none', transition: 'transform 0.15s' }} />
        </button>
      </div>
      {open && (
        <div style={{
          position: 'absolute', left: 0, right: 0, top: '100%', zIndex: 50,
          marginTop: 4, maxHeight: 210, overflowY: 'auto',
          background: '#fff', border: `1px solid ${C.line}`, borderRadius: 10,
          boxShadow: '0 10px 25px rgba(20, 23, 28, 0.12)',
        }}>
          {filtered.length === 0 ? (
            <div style={{ padding: '10px 12px', fontSize: 12, color: C.mute }}>
              No matching faculty — using "{value}" as custom host
            </div>
          ) : (
            filtered.map((f) => (
              <button
                key={`${f.name}-${f.email || f.empNo || f.department}`}
                type="button"
                onMouseDown={(e) => {
                  e.preventDefault();
                  onChange(f.name);
                  setQuery('');
                  setOpen(false);
                }}
                style={{
                  width: '100%', textAlign: 'left', padding: '8px 12px',
                  background: f.name === value ? '#f3f4f6' : 'transparent',
                  border: 'none', borderBottom: `1px solid ${C.line}`,
                  cursor: 'pointer', display: 'flex', justifyContent: 'space-between',
                  alignItems: 'center', fontSize: 13, color: C.text,
                }}
              >
                <span style={{ fontWeight: 500 }}>{f.name}</span>
                {f.department && (
                  <span style={{ fontSize: 11, color: C.mute, marginLeft: 8 }}>{f.department}</span>
                )}
              </button>
            ))
          )}
        </div>
      )}
    </div>
  );
};

const HOST_TYPES = [
  { value: 'FACULTY', label: 'Faculty / Professor' },
  { value: 'HOD', label: 'Head of Department' },
  { value: 'ADMIN_STAFF', label: 'Administrative Staff' },
  { value: 'STUDENT', label: 'Student (relative/friend)' },
  { value: 'ALUMNI', label: 'Alumni' },
  { value: 'VENDOR', label: 'Vendor / Service' },
  { value: 'OTHER', label: 'Other' },
];
const DEPARTMENTS = [
  { value: 'IT',    label: 'Information Technology' },
  { value: 'CE',    label: 'Computer Engineering' },
  { value: 'ENTC',  label: 'E&TC Engineering' },
  { value: 'ECE',   label: 'Electronics & Communication' },
  { value: 'AIDS',  label: 'AI & Data Science' },
  { value: 'ADMIN', label: 'Administration / General' },
];
// Removed ID proof type and number from public visitor flow as requested
/* ═══════════════════════════════════════════════════════════════════════════ */
/*  VisitorPortal — main component                                            */
/* ═══════════════════════════════════════════════════════════════════════════ */
export const VisitorPortal: React.FC = () => {
  const navigate = useNavigate();

  /* ── step state ─────────────────────────────────────────────────────────── */
  const [step, setStep] = useState<Step>('CAMERA');
  const [capturedBlob, setCapturedBlob] = useState<Blob | null>(null);
  const [capturedPreview, setCapturedPreview] = useState<string | null>(null);
  const [recognitionResult, setRecognitionResult] = useState<VisitorRecognitionResponse | null>(null);

  /* ── registration form state ────────────────────────────────────────────── */
  const [name, setName]           = useState('');
  const [mobile, setMobile]       = useState('');
  const [email, setEmail]         = useState('');
  const [hostName, setHostName]   = useState('');
  const [hostType, setHostType]   = useState('FACULTY');
  const [hostDept, setHostDept]   = useState('IT');
  const [purpose, setPurpose]     = useState('');
  const [vehicle, setVehicle]     = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submittedVisitor, setSubmittedVisitor] = useState<any>(null);

  // Handler when user selects/types hostName
  const handleHostNameChange = (val: string) => {
    setHostName(val);
    const trimmed = val.trim().toLowerCase();
    if (!trimmed) return;
    const matched = (facultiesData as any[]).find(
      (f) => f.name.toLowerCase() === trimmed ||
             trimmed.includes(f.name.toLowerCase()) ||
             (f.empNo && trimmed.includes(String(f.empNo)))
    );
    if (matched) {
      if (matched.department) {
        setHostDept(matched.department);
      }
      setHostType('FACULTY');
    }
  };

  // Full faculty list with current department prioritized
  const facultyOptions = React.useMemo(() => {
    if (!hostDept) return facultiesData;
    const sameDept = (facultiesData as any[]).filter(f => f.department === hostDept);
    const otherDept = (facultiesData as any[]).filter(f => f.department !== hostDept);
    return [...sameDept, ...otherDept];
  }, [hostDept]);

  /* ── camera recognition handlers (from shared VisitorWebcamModal) ────────── */
  const handleVisitorRecognized = (match: VisitorRecognitionResponse, blob: Blob | null) => {
    setRecognitionResult(match);
    if (blob) {
      setCapturedBlob(blob);
      setCapturedPreview(URL.createObjectURL(blob));
    } else if (match.photoPath) {
      const cleanPath = match.photoPath.startsWith('/') ? match.photoPath : `/${match.photoPath}`;
      setCapturedPreview(cleanPath);
    }

    // Pre-fill returning visitor fields
    if (match.visitorName)             setName(match.visitorName);
    if (match.mobileNumber)            setMobile(match.mobileNumber);
    if (match.hostName)                setHostName(match.hostName);
    if (match.hostType)                setHostType(match.hostType);
    if (match.hostDepartment)          setHostDept(match.hostDepartment);
    if (match.purpose)                 setPurpose(match.purpose);
    if (match.vehicleNumber)           setVehicle(match.vehicleNumber);

    setStep('RETURNING');
  };

  const handleVisitorRegisterNew = (blob: Blob | null) => {
    if (blob) {
      setCapturedBlob(blob);
      setCapturedPreview(URL.createObjectURL(blob));
    }
    setRecognitionResult(null);
    setStep('REGISTER');
  };

  /* ── submit registration ────────────────────────────────────────────────── */
  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim() || !mobile.trim() || !purpose.trim()) {
      toast.error('Please fill all required fields (Name, Mobile, Purpose)');
      return;
    }
    const mobileRe = /^[6-9]\d{9}$/;
    if (!mobileRe.test(mobile.replace(/\s/g, ''))) {
      toast.error('Please enter a valid 10-digit Indian mobile number');
      return;
    }

    setIsSubmitting(true);
    try {
      const cleanVehicle = vehicle.trim().toUpperCase().replace(/[\s\-]/g, '');
      const visitorData = {
        name:            name.trim(),
        mobile:          mobile.trim().replace(/\D/g, ''),
        purpose:         purpose.trim(),
        hostName:        hostName.trim() || 'General Inquiry',
        hostType:        hostType || 'OTHER',
        hostDepartment:  hostDept || 'ADMIN',
        gateId:          1,
        vehicleNumber:   cleanVehicle || undefined,
        email:           email.trim() || undefined,
        // If returning, pass existing visitor ID so backend can update rather than create
        ...(recognitionResult?.matched && recognitionResult?.visitorId
            ? { existingVisitorId: recognitionResult.visitorId }
            : {}),
      };

      const result = await visitorApi.registerWithPhoto(capturedBlob, visitorData);
      setSubmittedVisitor(result);
      setStep('CONFIRM');
      toast.success('Visitor registration successful! Proceed to the gate for security verification.');
    } catch (err: any) {
      const errData = err.response?.data;
      if (errData?.errors && typeof errData.errors === 'object') {
        const errorList = Object.values(errData.errors).join(', ');
        toast.error(`Validation failed: ${errorList}`);
      } else {
        toast.error(errData?.message || err.message || 'Registration failed — please try again.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  /* ── retake ─────────────────────────────────────────────────────────────── */
  const retake = () => {
    setCapturedBlob(null);
    setCapturedPreview(null);
    setRecognitionResult(null);
    setStep('CAMERA');
  };

  /* ════════════════════════════════════════════════════════════════════════ */
  /*  Render                                                                  */
  /* ════════════════════════════════════════════════════════════════════════ */
  return (
    <div style={{ minHeight: '100vh', background: C.paper, fontFamily: 'Inter, sans-serif', display: 'flex', flexDirection: 'column' }}>
      <style>{`
        @import url('https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&family=JetBrains+Mono:wght@400;500;600&display=swap');
        .submit-btn {
          display: flex; align-items: center; justify-content: center; gap: 8px;
          width: 100%; padding: 13px 0; background: ${C.ink}; color: #fff; border: none;
          border-radius: 2px; font-family: Inter,sans-serif; font-size: 13px; font-weight: 500;
          cursor: pointer; transition: background .18s;
        }
        .submit-btn:hover  { background: ${C.accent}; }
        .submit-btn:disabled { opacity: .6; cursor: not-allowed; }
        .outline-btn {
          display: flex; align-items: center; justify-content: center; gap: 6px;
          padding: 10px 20px; background: transparent; border: 1px solid ${C.line};
          border-radius: 2px; font-family: Inter,sans-serif; font-size: 13px;
          color: ${C.text}; cursor: pointer; transition: border-color .15s;
        }
        .outline-btn:hover { border-color: ${C.text}; }
        .cam-btn {
          padding: 12px 24px; border-radius: 2px; font-family: Inter,sans-serif;
          font-size: 13.5px; font-weight: 600; cursor: pointer; border: none;
          display: inline-flex; align-items: center; gap: 8px; transition: background .18s;
        }
        .cam-btn.primary { background: ${C.ink}; color: white; }
        .cam-btn.primary:hover { background: ${C.accent}; }
        .cam-btn.outline { background: transparent; border: 1px solid rgba(255,255,255,0.3); color: white; }
        .cam-btn.outline:hover { border-color: white; }
        *:focus-visible { outline: 2px solid ${C.accent}; outline-offset: 2px; }
        @media (max-width: 640px) {
          .form-grid { grid-template-columns: 1fr !important; }
          .visitor-content { padding: 20px 16px !important; }
          .visitor-header { padding: 0 16px !important; }
          .visitor-stepper { padding: 10px 16px !important; }
        }
      `}</style>

      {/* ── Header ──────────────────────────────────────────────────────────── */}
      <header style={{
        position: 'sticky', top: 0, zIndex: 40,
        background: 'rgba(250,250,248,0.92)', backdropFilter: 'blur(8px)',
        borderBottom: `1px solid ${C.line}`,
      }}>
        <div className="visitor-header" style={{
          maxWidth: 960, margin: '0 auto', padding: '0 24px',
          height: 56, display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8,
        }}>
          <button onClick={() => navigate('/enter')}
            aria-label="Back to portal selection"
            style={{ background: 'none', border: 'none', cursor: 'pointer', display: 'flex', alignItems: 'center', gap: 6, color: C.mute, fontSize: 13, fontFamily: 'Inter,sans-serif', padding: '6px 8px', minHeight: 36 }}>
            <ArrowLeft size={16} />
            <span>Back</span>
          </button>
          <img src="/logo.png" alt="CampusAccess" style={{ height: 32, objectFit: 'contain' }} />
          <div style={{ display: 'flex', alignItems: 'center', gap: 6, padding: '4px 10px', background: 'rgba(47,93,124,0.08)', borderRadius: 4, border: `1px solid rgba(47,93,124,0.18)` }}>
            <Users size={13} style={{ color: C.accent }} />
            <span style={{ fontFamily: 'JetBrains Mono, monospace', fontSize: 10, letterSpacing: '0.08em', textTransform: 'uppercase', color: C.accent }} className="hidden sm:inline">
              Visitor Portal
            </span>
          </div>
        </div>
      </header>

      {/* ── Progress indicator ──────────────────────────────────────────────── */}
      <div style={{ borderBottom: `1px solid ${C.line}`, background: 'white', overflowX: 'auto', WebkitOverflowScrolling: 'touch' }}>
        <div className="visitor-stepper" style={{ maxWidth: 720, margin: '0 auto', padding: '12px 24px', display: 'flex', alignItems: 'center', gap: 6, minWidth: 'max-content' }}>
          {[
            { key: 'CAMERA', label: 'Camera' },
            { key: 'RECOGNIZING', label: 'Identifying' },
            { key: 'RETURNING',   label: 'Confirm Details' },
            { key: 'REGISTER',    label: 'Register' },
            { key: 'CONFIRM',     label: 'Done' },
          ].map((s, i, arr) => {
            const steps: Step[] = ['CAMERA','RECOGNIZING','RETURNING','REGISTER','CONFIRM'];
            const currentIdx = steps.indexOf(step);
            const thisIdx    = steps.indexOf(s.key as Step);
            const isDone     = thisIdx < currentIdx;
            const isActive   = s.key === step;
            if (s.key === 'RECOGNIZING') return null; // internal only
            if (s.key === 'RETURNING' && step === 'REGISTER') return null;
            if (s.key === 'REGISTER' && step === 'RETURNING') return null;
            return (
              <React.Fragment key={s.key}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                  <div style={{
                    width: 22, height: 22, borderRadius: '50%',
                    background: isDone ? C.accent : isActive ? C.ink : C.line,
                    color: isDone || isActive ? 'white' : C.mute,
                    display: 'flex', alignItems: 'center', justifyContent: 'center',
                    fontSize: 10, fontWeight: 600, flexShrink: 0,
                    transition: 'background 0.2s',
                  }}>
                    {isDone ? <CheckCircle2 size={13} /> : i + 1}
                  </div>
                  <span style={{
                    fontFamily: 'Inter,sans-serif', fontSize: 12,
                    fontWeight: isActive ? 600 : 400,
                    color: isActive ? C.text : isDone ? C.accent : C.mute,
                    whiteSpace: 'nowrap',
                  }}>{s.label}</span>
                </div>
                {i < arr.filter(x => x.key !== 'RECOGNIZING').length - 1 && (
                  <div style={{ width: 24, height: 1, background: C.line, flexShrink: 0 }} />
                )}
              </React.Fragment>
            );
          })}
        </div>
      </div>

      {/* ── Content area ────────────────────────────────────────────────────── */}
      <main style={{ flex: 1, display: 'flex', flexDirection: 'column' }}>
        <div className="visitor-content" style={{ maxWidth: 720, width: '100%', margin: '0 auto', padding: '40px 32px', flex: 1 }}>
          <AnimatePresence mode="wait">

            {/* ════════ STEP: CAMERA ════════════════════════════════════════ */}
            {step === 'CAMERA' && (
              <motion.div key="camera" initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0 }}>
                <span className="inline-block text-xs font-medium text-blue-600 bg-blue-50 border border-blue-200 rounded px-2 py-0.5 mb-2.5">
                  Facial Verification
                </span>
                <h1 style={{ fontFamily: 'Inter,sans-serif', fontWeight: 700, fontSize: 'clamp(20px, 3vw, 26px)', color: C.text, margin: '0 0 6px', letterSpacing: '-0.02em' }}>
                  Photo Verification
                </h1>
                <p style={{ fontFamily: 'Inter,sans-serif', fontSize: 13, color: C.mute, margin: '0 0 20px', lineHeight: 1.5, maxWidth: 600 }}>
                  Take a photo to verify your visitor profile or enroll for swift gate clearance.
                </p>

                {/* Shared VisitorWebcamModal rendered inline */}
                <div style={{ maxWidth: 680, marginBottom: 16 }}>
                  <VisitorWebcamModal
                    isOpen={true}
                    inline={true}
                    onClose={() => navigate('/enter')}
                    onRecognized={handleVisitorRecognized}
                    onRegisterNew={handleVisitorRegisterNew}
                  />
                </div>
              </motion.div>
            )}

            {/* ════════ STEP: RECOGNIZING ═══════════════════════════════════ */}
            {step === 'RECOGNIZING' && (
              <motion.div key="recognizing" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
                style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', minHeight: 320, gap: 16, textAlign: 'center' }}>
                <div style={{ width: 72, height: 72, borderRadius: '50%', background: 'rgba(47,93,124,0.08)', border: `1.5px solid ${C.accent}`, display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
                  <ScanFace size={32} style={{ color: C.accent, animation: 'pulse 1.5s ease-in-out infinite' }} />
                </div>
                <h2 style={{ fontFamily: 'Inter,sans-serif', fontWeight: 600, fontSize: 20, color: C.text, margin: 0 }}>Checking visitor records…</h2>
                <p style={{ fontFamily: 'Inter,sans-serif', fontSize: 13.5, color: C.mute, margin: 0 }}>Comparing your photo against previous visits. This usually takes a few seconds.</p>
                {capturedPreview && (
                  <img src={capturedPreview} alt="Captured" style={{ width: 90, height: 90, borderRadius: '50%', objectFit: 'cover', border: `2px solid ${C.accent}` }} />
                )}
                <style>{`@keyframes pulse { 0%,100%{opacity:1} 50%{opacity:0.5} } @keyframes spin { to{transform:rotate(360deg)} }`}</style>
              </motion.div>
            )}

            {/* ════════ STEP: RETURNING VISITOR ═════════════════════════════ */}
            {step === 'RETURNING' && recognitionResult && (
              <motion.div key="returning" initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0 }}>
                <span className="inline-block text-xs font-medium text-emerald-700 bg-emerald-50 border border-emerald-200 rounded px-2 py-0.5 mb-2.5">
                  Visitor Recognised
                </span>
                <h1 style={{ fontFamily: 'Inter,sans-serif', fontWeight: 700, fontSize: 'clamp(20px, 3vw, 26px)', color: C.text, margin: '0 0 6px', letterSpacing: '-0.02em' }}>
                  Welcome back
                </h1>
                <p style={{ fontFamily: 'Inter,sans-serif', fontSize: 13, color: C.mute, margin: '0 0 20px', lineHeight: 1.5 }}>
                  Profile details have been auto-filled. Confirm or update below.
                </p>

                {/* Recognised banner */}
                <div style={{
                  display: 'flex', alignItems: 'center', gap: 12, padding: '10px 14px',
                  background: '#f0fdf4', border: '1px solid #bbf7d0', borderRadius: 6, marginBottom: 20,
                }}>
                  {capturedPreview && (
                    <img src={capturedPreview} alt="Photo" style={{ width: 44, height: 44, borderRadius: '50%', objectFit: 'cover', border: '2px solid #4ade80', flexShrink: 0 }} />
                  )}
                  <div>
                    <p style={{ fontFamily: 'Inter,sans-serif', fontWeight: 600, fontSize: 13.5, color: '#065f46', margin: 0 }}>
                      <Sparkles size={13} style={{ display: 'inline', marginRight: 5 }} />
                      {recognitionResult.visitorName || name || 'Visitor'}
                    </p>
                    <p style={{ fontFamily: 'Inter,sans-serif', fontSize: 11.5, color: '#047857', margin: '2px 0 0' }}>
                      Profile found · Details auto-filled
                    </p>
                  </div>
                </div>

                <form onSubmit={handleSubmit}>
                  <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }} className="form-grid">
                    <UInput label="Full Name" value={name} onChange={setName} placeholder="Your full name" icon={<Users size={14} />} required />
                    <UInput label="Mobile Number" value={mobile} onChange={setMobile} type="tel" placeholder="10-digit number" icon={<Phone size={14} />} required />
                  </div>
                  <UInput label="Email (optional)" value={email} onChange={setEmail} type="email" placeholder="you@example.com" icon={<Mail size={14} />} />
                  <HostCombobox
                    label="Host Name / Person being visited"
                    value={hostName}
                    onChange={handleHostNameChange}
                    options={facultyOptions}
                    placeholder="e.g. Prof. Sharma"
                  />
                  <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }} className="form-grid">
                    <USelect label="Host Type" value={hostType} onChange={setHostType} options={HOST_TYPES} required />
                    <USelect label="Department" value={hostDept} onChange={setHostDept} options={DEPARTMENTS} required />
                  </div>
                  <UInput label="Purpose of Today's Visit" value={purpose} onChange={setPurpose} placeholder="e.g. Parent Meeting, Admission Enquiry" icon={<FileText size={14} />} required />
                  <UInput label="Vehicle Number (optional)" value={vehicle} onChange={setVehicle} placeholder="e.g. MH12AB1234" icon={<Car size={14} />} />

                  <div style={{ display: 'flex', gap: 10, marginTop: 8 }}>
                    <button type="button" className="outline-btn" onClick={retake} style={{ flex: 1 }}>
                      <RefreshCw size={13} /> Retake Photo
                    </button>
                    <button type="submit" className="submit-btn" disabled={isSubmitting} style={{ flex: 2 }}>
                      {isSubmitting ? <><Loader2 size={14} style={{ animation: 'spin 1s linear infinite' }} /> Submitting…</> : <>Confirm Visit & Submit <ArrowRight size={14} /></>}
                    </button>
                  </div>
                </form>
              </motion.div>
            )}

            {/* ════════ STEP: REGISTER (new visitor) ════════════════════════ */}
            {step === 'REGISTER' && (
              <motion.div key="register" initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0 }}>
                <span className="inline-block text-xs font-medium text-blue-600 bg-blue-50 border border-blue-200 rounded px-2 py-0.5 mb-2.5">
                  Visitor Details
                </span>
                <h1 style={{ fontFamily: 'Inter,sans-serif', fontWeight: 700, fontSize: 'clamp(20px, 3vw, 26px)', color: C.text, margin: '0 0 6px', letterSpacing: '-0.02em' }}>
                  Visit Details
                </h1>
                <p style={{ fontFamily: 'Inter,sans-serif', fontSize: 13, color: C.mute, margin: '0 0 20px', lineHeight: 1.5 }}>
                  Enter your details to generate your campus digital entry pass.
                </p>

                {/* Photo preview strip */}
                {capturedPreview && (
                  <div style={{ display: 'flex', alignItems: 'center', gap: 12, padding: '10px 14px', background: 'rgba(47,93,124,0.05)', border: `1px solid rgba(47,93,124,0.15)`, borderRadius: 4, marginBottom: 22 }}>
                    <img src={capturedPreview} alt="Captured" style={{ width: 44, height: 44, borderRadius: '50%', objectFit: 'cover', border: `2px solid ${C.accent}` }} />
                    <div style={{ flex: 1 }}>
                      <p style={{ fontFamily: 'Inter,sans-serif', fontWeight: 600, fontSize: 12.5, color: C.text, margin: '0 0 2px' }}>Photo captured ✓</p>
                      <p style={{ fontFamily: 'Inter,sans-serif', fontSize: 11.5, color: C.mute, margin: 0 }}>Your photo will be stored for future gate recognition.</p>
                    </div>
                    <button type="button" onClick={retake} style={{ background: 'none', border: 'none', cursor: 'pointer', color: C.mute, fontSize: 11, textDecoration: 'underline', padding: 0 }}>
                      Retake
                    </button>
                  </div>
                )}

                <form onSubmit={handleSubmit}>
                  <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }} className="form-grid">
                    <UInput label="Full Name" value={name} onChange={setName} placeholder="Your full name" icon={<Users size={14} />} required />
                    <UInput label="Mobile Number" value={mobile} onChange={setMobile} type="tel" placeholder="10-digit number" icon={<Phone size={14} />} required />
                  </div>
                  <UInput label="Email (optional)" value={email} onChange={setEmail} type="email" placeholder="you@example.com" icon={<Mail size={14} />} />
                  <HostCombobox
                    label="Host Name / Person being visited"
                    value={hostName}
                    onChange={handleHostNameChange}
                    options={facultyOptions}
                    placeholder="e.g. Prof. Sharma"
                  />
                  <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }} className="form-grid">
                    <USelect label="Host Type" value={hostType} onChange={setHostType} options={HOST_TYPES} required />
                    <USelect label="Department" value={hostDept} onChange={setHostDept} options={DEPARTMENTS} required />
                  </div>
                  <UInput label="Purpose of Visit" value={purpose} onChange={setPurpose} placeholder="e.g. Parent Meeting, Admission Enquiry" icon={<FileText size={14} />} required />
                  <UInput label="Vehicle Number (optional)" value={vehicle} onChange={setVehicle} placeholder="e.g. MH12AB1234" icon={<Car size={14} />} />

                  <button type="submit" className="submit-btn" disabled={isSubmitting} style={{ marginTop: 8 }}>
                    {isSubmitting ? <><Loader2 size={14} style={{ animation: 'spin 1s linear infinite' }} /> Submitting…</> : <>Submit Visitor Registration <ArrowRight size={14} /></>}
                  </button>
                </form>
              </motion.div>
            )}

            {/* ════════ STEP: CONFIRM ════════════════════════════════════════ */}
            {step === 'CONFIRM' && submittedVisitor && (
              <motion.div key="confirm" initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0 }}>
                <div style={{ textAlign: 'center', padding: '40px 0' }}>
                  <div style={{ width: 72, height: 72, borderRadius: '50%', background: '#f0fdf4', border: '2px solid #4ade80', display: 'flex', alignItems: 'center', justifyContent: 'center', margin: '0 auto 20px' }}>
                    <CheckCircle2 size={36} style={{ color: '#16a34a' }} />
                  </div>
                  <p style={{ fontFamily: 'JetBrains Mono, monospace', fontSize: 10.5, letterSpacing: '0.12em', textTransform: 'uppercase', color: C.green, margin: '0 0 12px' }}>
                    Registration Successful
                  </p>
                  <h1 style={{ fontFamily: 'Inter,sans-serif', fontWeight: 700, fontSize: 28, color: C.text, margin: '0 0 10px', letterSpacing: '-0.02em' }}>
                    You're registered!
                  </h1>
                  <p style={{ fontFamily: 'Inter,sans-serif', fontSize: 14, color: C.mute, margin: '0 auto 28px', maxWidth: 480, lineHeight: 1.65 }}>
                    Your visitor pass has been created. Please proceed to the security gate and show this reference number to the guard for entry clearance.
                  </p>

                  {/* Pass card */}
                  <div style={{ background: C.ink, borderRadius: 6, padding: '24px 28px', maxWidth: 400, margin: '0 auto 32px', textAlign: 'left' }}>
                    <p style={{ fontFamily: 'JetBrains Mono, monospace', fontSize: 9.5, letterSpacing: '0.12em', textTransform: 'uppercase', color: 'rgba(255,255,255,0.4)', margin: '0 0 4px' }}>Visitor Token</p>
                    <p style={{ fontFamily: 'JetBrains Mono, monospace', fontSize: 22, fontWeight: 700, color: C.accent, margin: '0 0 18px' }}>
                      {submittedVisitor.passNumber || `VT-${submittedVisitor.id}`}
                    </p>
                    <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 12, fontSize: 12 }}>
                      <div>
                        <p style={{ color: 'rgba(255,255,255,0.35)', margin: '0 0 2px' }}>Name</p>
                        <p style={{ color: '#f0ede8', fontWeight: 500, margin: 0 }}>{submittedVisitor.name}</p>
                      </div>
                      <div>
                        <p style={{ color: 'rgba(255,255,255,0.35)', margin: '0 0 2px' }}>Mobile</p>
                        <p style={{ color: '#f0ede8', fontWeight: 500, margin: 0 }}>{submittedVisitor.mobile}</p>
                      </div>
                      <div>
                        <p style={{ color: 'rgba(255,255,255,0.35)', margin: '0 0 2px' }}>Purpose</p>
                        <p style={{ color: '#f0ede8', fontWeight: 500, margin: 0 }}>{submittedVisitor.purpose}</p>
                      </div>
                      <div>
                        <p style={{ color: 'rgba(255,255,255,0.35)', margin: '0 0 2px' }}>Time</p>
                        <p style={{ color: '#6ee7b7', fontWeight: 500, fontFamily: 'JetBrains Mono, monospace', margin: 0 }}>
                          {new Date(submittedVisitor.timeIn || submittedVisitor.createdAt || Date.now()).toLocaleTimeString()}
                        </p>
                      </div>
                    </div>
                    {submittedVisitor.qrCodeDataUrl && (
                      <div style={{ marginTop: 18, paddingTop: 16, borderTop: '1px solid rgba(255,255,255,0.1)', textAlign: 'center' }}>
                        <img
                          src={submittedVisitor.qrCodeDataUrl}
                          alt="Visitor Gate QR Code"
                          style={{ width: 156, height: 156, margin: '0 auto 8px', display: 'block', background: '#ffffff', padding: 8, borderRadius: 6 }}
                        />
                        <p style={{ fontFamily: 'JetBrains Mono, monospace', fontSize: 10, color: 'rgba(255,255,255,0.55)', margin: 0 }}>
                          Present QR at Guard Terminal for Gate Check-Out
                        </p>
                      </div>
                    )}
                  </div>

                  {/* Important notice */}
                  <div style={{ padding: '14px 18px', background: 'rgba(251,191,36,0.08)', border: '1px solid rgba(251,191,36,0.25)', borderRadius: 4, maxWidth: 460, margin: '0 auto 28px', textAlign: 'left' }}>
                    <p style={{ fontFamily: 'Inter,sans-serif', fontWeight: 600, fontSize: 12.5, color: '#92400e', margin: '0 0 5px' }}>
                      ⚠ Guard verification required
                    </p>
                    <p style={{ fontFamily: 'Inter,sans-serif', fontSize: 12, color: '#78350f', margin: 0, lineHeight: 1.5 }}>
                      This registration does not automatically grant campus entry. Please proceed to the security gate where a guard will verify your identity and approve your entry.
                    </p>
                  </div>

                  <div style={{ display: 'flex', gap: 10, justifyContent: 'center', flexWrap: 'wrap' }}>
                    <button onClick={() => { retake(); setName(''); setMobile(''); setEmail(''); setHostName(''); setPurpose(''); setVehicle(''); setSubmittedVisitor(null); }}
                      className="outline-btn" type="button">
                      Register Another Visit
                    </button>
                    <button onClick={() => navigate('/')} className="submit-btn" type="button" style={{ width: 'auto', padding: '10px 24px' }}>
                      Return to Home
                    </button>
                  </div>
                </div>
              </motion.div>
            )}
          </AnimatePresence>
        </div>
      </main>

      {/* Footer */}
      <footer style={{ borderTop: `1px solid ${C.line}`, padding: '16px 32px' }}>
        <p style={{ fontFamily: 'JetBrains Mono, monospace', fontSize: 10, letterSpacing: '0.08em', textTransform: 'uppercase', color: C.line, textAlign: 'center', margin: 0 }}>
          Authorized use only · PICT Gate Security Terminal
        </p>
      </footer>
    </div>
  );
};
