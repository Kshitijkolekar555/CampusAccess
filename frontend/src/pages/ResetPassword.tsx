import React, { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { ArrowLeft, ArrowRight, Eye, EyeOff, KeyRound, Lock, ShieldCheck } from 'lucide-react';
import { toast } from 'sonner';
import { authApi } from '../api/auth';
import { validatePasswordStrength } from '../utils/validation';

const C = {
  ink: '#14171c',
  paper: '#fafaf8',
  line: '#e2e0da',
  text: '#1c1c1a',
  mute: '#6b675e',
  accent: '#2f5d7c',
};

export const ResetPassword: React.FC = () => {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const initialToken = searchParams.get('token') || '';

  const [token, setToken] = useState(initialToken);
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [loading, setLoading] = useState(false);
  const [completed, setCompleted] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleanToken = token.trim();
    if (!cleanToken) {
      toast.error('Please enter the password reset token from your email');
      return;
    }
    const passError = validatePasswordStrength(newPassword);
    if (passError) {
      toast.error(passError);
      return;
    }
    if (newPassword !== confirmPassword) {
      toast.error('New password and confirmation do not match');
      return;
    }

    setLoading(true);
    try {
      await authApi.resetPassword({ token: cleanToken, newPassword });
      setCompleted(true);
      toast.success('Password has been reset successfully. Please sign in with your new password.');
    } catch (err: any) {
      toast.error(err.response?.data?.message || 'Failed to reset password. The token may be invalid or expired.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div style={{ minHeight: '100vh', background: C.paper, display: 'flex', alignItems: 'center', justifyContent: 'center', padding: '32px 16px', fontFamily: 'Inter, sans-serif' }}>
      <div style={{ width: '100%', maxWidth: 440, background: '#ffffff', border: `1px solid ${C.line}`, borderRadius: 12, padding: '32px 28px', boxShadow: '0 4px 16px rgba(0,0,0,0.04)' }}>
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 24 }}>
          <button
            type="button"
            onClick={() => navigate('/enter')}
            style={{
              display: 'inline-flex', alignItems: 'center', gap: 6, background: '#ffffff',
              border: `1px solid ${C.line}`, borderRadius: 8, padding: '8px 12px',
              fontSize: 13, fontWeight: 500, color: C.text, cursor: 'pointer', minHeight: 40,
            }}
          >
            <ArrowLeft size={15} />
            Back to portals
          </button>
          <div style={{ display: 'flex', alignItems: 'center', gap: 6, color: C.accent, fontSize: 12, fontWeight: 600 }}>
            <ShieldCheck size={16} />
            CampusAccess
          </div>
        </div>

        <h1 style={{ fontSize: 22, fontWeight: 600, color: C.text, margin: '0 0 8px' }}>
          Set a new password
        </h1>
        <p style={{ fontSize: 13, color: C.mute, lineHeight: 1.55, margin: '0 0 24px' }}>
          Paste the reset token sent to your institutional email and choose a strong password.
        </p>

        {completed ? (
          <div style={{ padding: 20, borderRadius: 8, background: '#f0fdf4', border: '1px solid #bbf7d0', color: '#166534' }}>
            <p style={{ fontSize: 14, fontWeight: 600, margin: '0 0 8px' }}>Password updated</p>
            <p style={{ fontSize: 13, margin: '0 0 16px', lineHeight: 1.5 }}>
              All previous sessions have been revoked. You can now sign in with your new password.
            </p>
            <button
              type="button"
              onClick={() => navigate('/enter')}
              style={{
                width: '100%', padding: '12px 16px', background: C.ink, color: '#ffffff',
                border: 'none', borderRadius: 6, fontSize: 13.5, fontWeight: 500, cursor: 'pointer',
                display: 'inline-flex', alignItems: 'center', justifyContent: 'center', gap: 8,
              }}
            >
              Continue to Sign In <ArrowRight size={14} />
            </button>
          </div>
        ) : (
          <form onSubmit={handleSubmit}>
            <div style={{ marginBottom: 18 }}>
              <label style={{ display: 'block', fontSize: 11, fontWeight: 600, textTransform: 'uppercase', letterSpacing: '0.06em', color: C.mute, marginBottom: 8 }}>
                Reset Token
              </label>
              <div style={{ display: 'flex', alignItems: 'center', gap: 8, border: `1px solid ${C.line}`, borderRadius: 8, padding: '10px 12px', background: '#fafaf9' }}>
                <KeyRound size={15} style={{ color: C.mute, flexShrink: 0 }} />
                <input
                  type="text"
                  value={token}
                  onChange={(e) => setToken(e.target.value)}
                  placeholder="Paste reset token UUID"
                  required
                  style={{ flex: 1, border: 'none', outline: 'none', background: 'transparent', fontSize: 13.5, color: C.text }}
                />
              </div>
            </div>

            <div style={{ marginBottom: 18 }}>
              <label style={{ display: 'block', fontSize: 11, fontWeight: 600, textTransform: 'uppercase', letterSpacing: '0.06em', color: C.mute, marginBottom: 8 }}>
                New Password
              </label>
              <div style={{ display: 'flex', alignItems: 'center', gap: 8, border: `1px solid ${C.line}`, borderRadius: 8, padding: '10px 12px', background: '#fafaf9' }}>
                <Lock size={15} style={{ color: C.mute, flexShrink: 0 }} />
                <input
                  type={showPassword ? 'text' : 'password'}
                  value={newPassword}
                  onChange={(e) => setNewPassword(e.target.value)}
                  placeholder="Minimum 6 characters"
                  required
                  autoComplete="new-password"
                  style={{ flex: 1, border: 'none', outline: 'none', background: 'transparent', fontSize: 13.5, color: C.text }}
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((v) => !v)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  style={{ background: 'none', border: 'none', cursor: 'pointer', color: C.mute, padding: 0, display: 'flex' }}
                >
                  {showPassword ? <EyeOff size={15} /> : <Eye size={15} />}
                </button>
              </div>
            </div>

            <div style={{ marginBottom: 24 }}>
              <label style={{ display: 'block', fontSize: 11, fontWeight: 600, textTransform: 'uppercase', letterSpacing: '0.06em', color: C.mute, marginBottom: 8 }}>
                Confirm New Password
              </label>
              <div style={{ display: 'flex', alignItems: 'center', gap: 8, border: `1px solid ${C.line}`, borderRadius: 8, padding: '10px 12px', background: '#fafaf9' }}>
                <Lock size={15} style={{ color: C.mute, flexShrink: 0 }} />
                <input
                  type={showPassword ? 'text' : 'password'}
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  placeholder="Re-enter new password"
                  required
                  autoComplete="new-password"
                  style={{ flex: 1, border: 'none', outline: 'none', background: 'transparent', fontSize: 13.5, color: C.text }}
                />
              </div>
            </div>

            <button
              type="submit"
              disabled={loading}
              style={{
                width: '100%', padding: '12px 16px', background: C.ink, color: '#ffffff',
                border: 'none', borderRadius: 8, fontSize: 13.5, fontWeight: 600,
                cursor: loading ? 'not-allowed' : 'pointer', opacity: loading ? 0.65 : 1,
                display: 'inline-flex', alignItems: 'center', justifyContent: 'center', gap: 8, minHeight: 44,
              }}
            >
              {loading ? 'Resetting password…' : 'Reset Password'}
              {!loading && <ArrowRight size={15} />}
            </button>
          </form>
        )}
      </div>
    </div>
  );
};
