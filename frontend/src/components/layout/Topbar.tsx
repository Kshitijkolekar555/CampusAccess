
import React, { useState } from 'react';
import { useAuthStore } from '../../store/authStore';
import { authApi } from '../../api/auth';
import { LogOut, Menu, Search } from 'lucide-react';
import { Link, useNavigate } from 'react-router-dom';

interface TopbarProps {
  onToggleMenu?: () => void;
}

export const Topbar: React.FC<TopbarProps> = ({ onToggleMenu }) => {
  const { user, logout } = useAuthStore();
  const navigate = useNavigate();
  const [globalQuery, setGlobalQuery] = useState('');

  const userInitial = user?.fullName?.trim()?.charAt(0)?.toUpperCase() || user?.username?.charAt(0)?.toUpperCase() || 'U';
  const role = user?.role?.toUpperCase() || '';

  const handleGlobalSearch = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = globalQuery.trim();
    const qs = trimmed ? `?q=${encodeURIComponent(trimmed)}` : '';
    if (role === 'HOSTEL_WARDEN') {
      navigate(`/outpasses${qs}`);
    } else if (role === 'ADMIN' || role === 'SECURITY_OFFICER' || role === 'SECURITY_GUARD' || role === 'GUARD') {
      navigate(`/visitors${qs}`);
    } else if (role === 'FACULTY' || role === 'STAFF' || role === 'HOD') {
      navigate('/faculty-dashboard');
    } else if (role === 'STUDENT') {
      navigate('/dashboard');
    } else {
      navigate(`/visitors${qs}`);
    }
  };

  return (
    <header className="h-[52px] px-3 sm:px-6 bg-white border-b border-slate-200/90 flex items-center justify-between gap-2 sticky top-0 z-20 shrink-0">
      {/* Left controls: Mobile Menu + Search */}
      <div className="flex items-center gap-2 sm:gap-3 flex-1 min-w-0">
        {onToggleMenu && (
          <button
            type="button"
            onClick={onToggleMenu}
            aria-label="Toggle navigation menu"
            className="md:hidden flex items-center justify-center w-10 h-10 min-w-[40px] min-h-[40px] rounded-md text-slate-600 hover:text-slate-900 hover:bg-slate-100 transition-colors shrink-0"
          >
            <Menu className="w-5 h-5" />
          </button>
        )}

        {/* Global search */}
        <form
          onSubmit={handleGlobalSearch}
          className="flex items-center gap-2 border-b border-slate-200 pb-1 focus-within:border-indigo-500 transition-colors flex-1 sm:flex-initial max-w-[180px] sm:max-w-none"
        >
          <button type="submit" aria-label="Search" className="text-slate-400 hover:text-indigo-600 shrink-0">
            <Search className="w-3.5 h-3.5" />
          </button>
          <input
            type="search"
            value={globalQuery}
            onChange={(e) => setGlobalQuery(e.target.value)}
            placeholder={role === 'HOSTEL_WARDEN' ? 'Search outpasses…' : 'Search visitors, passes…'}
            aria-label="Global search"
            className="bg-transparent border-none outline-none font-sans text-xs sm:text-[13px] text-slate-800 placeholder:text-slate-400 w-full sm:w-44 md:w-56 focus:outline-none"
          />
        </form>
      </div>

      {/* Right controls: User Profile + Logout */}
      <div className="flex items-center gap-3 sm:gap-4">

        {/* User + logout */}
        <div className="flex items-center gap-2 sm:gap-3 pl-2 sm:pl-4 border-l border-slate-200">
          <Link
            to="/profile"
            className="flex items-center gap-2 text-decoration-none group min-h-[38px] py-1"
            title="View Profile"
          >
            <div className="w-7 h-7 rounded bg-slate-900 flex items-center justify-center font-sans font-bold text-xs text-slate-100 group-hover:bg-indigo-600 transition-colors shadow-xs">
              {userInitial}
            </div>
            <span className="font-sans text-[13px] font-medium text-slate-800 group-hover:text-indigo-600 transition-colors max-w-[100px] sm:max-w-[140px] truncate">
              {user?.fullName || user?.username || 'User'}
            </span>
          </Link>

          <button
            type="button"
            onClick={async () => {
              try {
                await authApi.logout();
              } catch {
                // Ensure client signs out cleanly even if token already expired
              } finally {
                logout();
                navigate('/enter', { replace: true });
              }
            }}
            title="Sign out"
            aria-label="Sign out"
            className="p-2 min-w-[38px] min-h-[38px] flex items-center justify-center rounded-md text-slate-400 hover:text-rose-600 hover:bg-rose-50 transition-colors"
          >
            <LogOut className="w-4 h-4" />
          </button>
        </div>
      </div>
    </header>
  );
};
