import React from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  ShieldCheck, Users, UserCheck, Car, GraduationCap, Home,
  Clock, Activity, MapPin, Bell, ArrowRight, RefreshCw,
  Building, Package, Lock,
} from 'lucide-react';
import { useAuthStore } from '../../store/authStore';
import { api } from '../../api/axios';
import { visitorApi } from '../../api/visitors';
import { guardApi } from '../../api/guards';
import { Card } from '../ui/Card';
import { Badge } from '../ui/Badge';
import { Button } from '../ui/Button';
import type { ApiResponse, SystemStatisticsResponse, Visitor } from '../../types';

export const AdminDashboardView: React.FC = () => {
  const { user } = useAuthStore();
  const navigate = useNavigate();

  const { data: stats, isLoading: statsLoading, refetch: refetchStats } = useQuery<SystemStatisticsResponse>({
    queryKey: ['admin-system-stats'],
    queryFn: async () => {
      const res = await api.get<ApiResponse<SystemStatisticsResponse>>('/dashboard/statistics');
      return res.data.data;
    },
    refetchInterval: 15000,
  });

  const { data: activeVisitors = [], refetch: refetchVisitors } = useQuery<Visitor[]>({
    queryKey: ['admin-active-visitors'],
    queryFn: visitorApi.getActiveInside,
    refetchInterval: 15000,
  });

  const { data: guards = [] } = useQuery<any[]>({
    queryKey: ['admin-guards-list'],
    queryFn: async () => {
      const res: any = await guardApi.getGuards();
      return Array.isArray(res) ? res : (res?.content || []);
    },
    refetchInterval: 30000,
  });

  const handleRefreshAll = () => {
    refetchStats();
    refetchVisitors();
  };

  const statCards = [
    {
      label: 'Active Visitors Inside',
      value: stats?.currentlyInside ?? activeVisitors.length ?? 0,
      icon: <Users className="w-5 h-5 text-indigo-600" />,
      bg: 'bg-indigo-50 border-indigo-200',
      path: '/visitors',
    },
    {
      label: 'Total Visitors Today',
      value: stats?.totalVisitors ?? 0,
      icon: <UserCheck className="w-5 h-5 text-emerald-600" />,
      bg: 'bg-emerald-50 border-emerald-200',
      path: '/visitors',
    },
    {
      label: 'Guards on Duty',
      value: guards.filter((g) => g.active !== false).length,
      icon: <ShieldCheck className="w-5 h-5 text-amber-600" />,
      bg: 'bg-amber-50 border-amber-200',
      path: '/guards',
    },
    {
      label: 'Vehicles Logged',
      value: stats?.totalVehicles ?? 0,
      icon: <Car className="w-5 h-5 text-sky-600" />,
      bg: 'bg-sky-50 border-sky-200',
      path: '/vehicles',
    },
    {
      label: 'Hostel Outpasses',
      value: stats?.totalHostelOutpasses ?? 0,
      icon: <Home className="w-5 h-5 text-rose-600" />,
      bg: 'bg-rose-50 border-rose-200',
      path: '/outpasses',
    },
    {
      label: 'Student Passes',
      value: stats?.totalStudentPasses ?? 0,
      icon: <GraduationCap className="w-5 h-5 text-purple-600" />,
      bg: 'bg-purple-50 border-purple-200',
      path: '/student-passes',
    },
  ];

  const controlModules = [
    { title: 'Guards & Duty Roster', desc: 'Create guard accounts, assign gates & monitor shifts', path: '/guards', icon: <ShieldCheck className="w-5 h-5 text-indigo-600" /> },
    { title: 'Shift Scheduling', desc: 'Manage morning, evening, and night gate shifts', path: '/shifts', icon: <Clock className="w-5 h-5 text-amber-600" /> },
    { title: 'Gate Checkpoints', desc: 'Configure Main Gate, Hostel Gate & Back Gate', path: '/gates', icon: <MapPin className="w-5 h-5 text-emerald-600" /> },
    { title: 'Visitor Logs & EOD', desc: 'Inspect active visitors, check-outs & EOD auto-closures', path: '/visitors', icon: <Users className="w-5 h-5 text-sky-600" /> },
    { title: 'Vehicle & Vendor Logs', desc: 'Audit campus vehicle entries & inward material deliveries', path: '/vehicles', icon: <Package className="w-5 h-5 text-purple-600" /> },
    { title: 'System Users', desc: 'Manage staff, faculty, student & guard accounts', path: '/users', icon: <Building className="w-5 h-5 text-slate-700" /> },
    { title: 'Audit & Notifications', desc: 'View system alerts, email dispatches & audit trail', path: '/notifications', icon: <Bell className="w-5 h-5 text-rose-600" /> },
  ];

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 bg-white border border-slate-200 rounded-xl p-5 shadow-xs">
        <div>
          <div className="flex items-center gap-2 mb-1">
            <Badge variant="purple" icon={<Lock className="w-3 h-3" />}>
              Single-Admin Control Center
            </Badge>
            <span className="text-xs text-slate-400 font-mono">@{user?.username}</span>
          </div>
          <h1 className="text-xl font-bold text-slate-900">
            CampusAccess Administration & Guard Oversight
          </h1>
          <p className="text-xs text-slate-500 mt-0.5">
            Central command for all guard operations, gate checkpoints, visitor traffic, and campus security logs.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Button variant="outline" size="sm" onClick={handleRefreshAll} leftIcon={<RefreshCw className="w-3.5 h-3.5" />}>
            Refresh Live Data
          </Button>
          <Button size="sm" onClick={() => navigate('/guards')} leftIcon={<ShieldCheck className="w-3.5 h-3.5" />}>
            Manage Guards
          </Button>
        </div>
      </div>

      {/* Live KPI Grid */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
        {statCards.map((c) => (
          <button
            key={c.label}
            type="button"
            onClick={() => navigate(c.path)}
            className={`text-left p-4 rounded-xl border ${c.bg} hover:shadow-sm transition-all flex items-center justify-between`}
          >
            <div>
              <p className="text-xs font-medium text-slate-600">{c.label}</p>
              <p className="text-2xl font-bold text-slate-900 mt-1">
                {statsLoading ? '—' : c.value}
              </p>
            </div>
            <div className="p-2.5 bg-white rounded-lg border border-slate-200/70 shadow-xs">
              {c.icon}
            </div>
          </button>
        ))}
      </div>

      {/* Guard Oversight & Active Visitors */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Guard Operations */}
        <Card className="p-5">
          <div className="flex items-center justify-between mb-4">
            <div className="flex items-center gap-2">
              <Activity className="w-4 h-4 text-indigo-600" />
              <h2 className="text-sm font-bold text-slate-900">Guard Operations Control</h2>
            </div>
            <button
              type="button"
              onClick={() => navigate('/guards')}
              className="text-xs font-semibold text-indigo-600 hover:text-indigo-700 flex items-center gap-1"
            >
              View All <ArrowRight className="w-3 h-3" />
            </button>
          </div>
          {guards.length === 0 ? (
            <p className="text-xs text-slate-500 py-6 text-center">No guards registered yet.</p>
          ) : (
            <div className="divide-y divide-slate-100">
              {guards.slice(0, 5).map((g: any) => (
                <div key={g.id} className="py-2.5 flex items-center justify-between">
                  <div>
                    <p className="text-xs font-semibold text-slate-900">{g.fullName || g.username}</p>
                    <p className="text-[11px] text-slate-500 font-mono">@{g.username}</p>
                  </div>
                  <Badge variant={g.active !== false ? 'success' : 'default'}>
                    {g.active !== false ? 'Active' : 'Inactive'}
                  </Badge>
                </div>
              ))}
            </div>
          )}
        </Card>

        {/* Active Visitors Inside Campus */}
        <Card className="p-5">
          <div className="flex items-center justify-between mb-4">
            <div className="flex items-center gap-2">
              <Users className="w-4 h-4 text-emerald-600" />
              <h2 className="text-sm font-bold text-slate-900">Active Visitors Inside Campus</h2>
            </div>
            <button
              type="button"
              onClick={() => navigate('/visitors')}
              className="text-xs font-semibold text-indigo-600 hover:text-indigo-700 flex items-center gap-1"
            >
              Full Log <ArrowRight className="w-3 h-3" />
            </button>
          </div>
          {activeVisitors.length === 0 ? (
            <p className="text-xs text-slate-500 py-6 text-center">No visitors currently inside campus.</p>
          ) : (
            <div className="divide-y divide-slate-100">
              {activeVisitors.slice(0, 5).map((v) => (
                <div key={v.id} className="py-2.5 flex items-center justify-between">
                  <div>
                    <p className="text-xs font-semibold text-slate-900">{v.name}</p>
                    <p className="text-[11px] text-slate-500">
                      Host: {v.hostName || 'General'} · {v.mobile}
                    </p>
                  </div>
                  <span className="text-[11px] font-mono text-emerald-700 bg-emerald-50 px-2 py-0.5 rounded">
                    {v.timeIn ? new Date(v.timeIn).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : 'In'}
                  </span>
                </div>
              ))}
            </div>
          )}
        </Card>
      </div>

      {/* Administration Modules */}
      <div>
        <h2 className="text-sm font-bold text-slate-900 mb-3">Administration & Control Modules</h2>
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
          {controlModules.map((m) => (
            <button
              key={m.title}
              type="button"
              onClick={() => navigate(m.path)}
              className="text-left p-4 bg-white border border-slate-200 rounded-xl hover:border-indigo-300 hover:shadow-xs transition-all flex items-start gap-3"
            >
              <div className="p-2 bg-slate-50 rounded-lg border border-slate-200/60 shrink-0">
                {m.icon}
              </div>
              <div className="min-w-0">
                <p className="text-xs font-bold text-slate-900">{m.title}</p>
                <p className="text-[11px] text-slate-500 mt-0.5 leading-relaxed">{m.desc}</p>
              </div>
            </button>
          ))}
        </div>
      </div>
    </div>
  );
};
