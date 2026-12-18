import React, { useState } from 'react';
import { motion } from 'framer-motion';
import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/axios';
import {
  AreaChart,
  Area,
  BarChart,
  Bar,
  PieChart,
  Pie,
  Cell,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  Legend,
  ResponsiveContainer,
} from 'recharts';
import {
  TrendingUp,
  Clock,
  Building,
  DoorClosed,
  Download,
  Calendar,
  AlertTriangle,
  Users,
  ShieldCheck,
  FileSpreadsheet,
  FileText,
} from 'lucide-react';
import { toast } from 'sonner';

type Granularity = 'DAY' | 'WEEK' | 'MONTH' | 'YEAR' | 'CUSTOM';

const COLORS = ['#4f46e5', '#06b6d4', '#10b981', '#f59e0b', '#ec4899', '#8b5cf6'];

export const GraphicalAnalyticsHub: React.FC = () => {
  const formatLocalDate = (d: Date) =>
    `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;

  const defaultToday = formatLocalDate(new Date());
  const defaultWeekAgo = formatLocalDate(new Date(Date.now() - 6 * 86400000));

  const [granularity, setGranularity] = useState<Granularity>('DAY');
  const [customStart, setCustomStart] = useState(defaultWeekAgo);
  const [customEnd, setCustomEnd] = useState(defaultToday);
  const [appliedStart, setAppliedStart] = useState(defaultWeekAgo);
  const [appliedEnd, setAppliedEnd] = useState(defaultToday);
  const [isExporting, setIsExporting] = useState<'xlsx' | 'csv' | null>(null);

  const dateRange = (() => {
    const now = new Date();
    const toDate = formatLocalDate(now);
    if (granularity === 'DAY') {
      return { fromDate: formatLocalDate(new Date(now.getTime() - 6 * 86400000)), toDate };
    }
    if (granularity === 'WEEK') {
      return { fromDate: formatLocalDate(new Date(now.getTime() - 83 * 86400000)), toDate };
    }
    if (granularity === 'MONTH') {
      return { fromDate: formatLocalDate(new Date(now.getTime() - 364 * 86400000)), toDate };
    }
    if (granularity === 'YEAR') {
      return { fromDate: `${now.getFullYear()}-01-01`, toDate };
    }
    return { fromDate: appliedStart || defaultWeekAgo, toDate: appliedEnd || defaultToday };
  })();

  const useDailyEndpoint = (() => {
    if (granularity === 'DAY') return true;
    if (granularity === 'CUSTOM' && dateRange.fromDate && dateRange.toDate) {
      const spanDays = (new Date(dateRange.toDate).getTime() - new Date(dateRange.fromDate).getTime()) / 86400000;
      return spanDays <= 90;
    }
    return false;
  })();

  // 1. Traffic Flow Data Query
  const { data: trafficData = [], isLoading: isTrafficLoading, isError: isTrafficError } = useQuery({
    queryKey: ['analytics-traffic-flow', granularity, dateRange.fromDate, dateRange.toDate],
    queryFn: async () => {
      let endpoint = '/dashboard/analytics/daily-trends';
      if (granularity === 'WEEK') {
        endpoint = '/dashboard/analytics/weekly-trends';
      } else if (granularity === 'MONTH' || granularity === 'YEAR') {
        endpoint = '/dashboard/analytics/monthly-trends';
      } else if (granularity === 'CUSTOM' && !useDailyEndpoint) {
        endpoint = '/dashboard/analytics/monthly-trends';
      }

      const res = await api.get(endpoint, { params: dateRange });
      const raw = res.data?.data;

      if (raw && Array.isArray(raw.visitorTrend)) {
        const vehicleMap = new Map<string, number>(
          (raw.vehicleTrend || []).map((v: any) => [String(v.date), Number(v.count ?? 0)])
        );
        const vendorMap = new Map<string, number>(
          (raw.vendorTrend || []).map((v: any) => [String(v.date), Number(v.count ?? 0)])
        );
        return raw.visitorTrend.map((v: any) => {
          const d = String(v.date);
          return {
            label: d,
            visitors: Number(v.count ?? 0),
            otherTraffic: (vehicleMap.get(d) ?? 0) + (vendorMap.get(d) ?? 0),
          };
        });
      }

      if (Array.isArray(raw)) {
        return raw.map((item: any, idx: number) => ({
          label: item.label || item.date || item.month || `P${idx + 1}`,
          visitors: Number(item.count ?? item.visitors ?? 0),
          otherTraffic: 0,
        }));
      }

      return [];
    },
  });

  // 2. Gate Peak Density Query
  const { data: gateData = [], isError: isGateError } = useQuery({
    queryKey: ['analytics-gate-hours', dateRange.fromDate, dateRange.toDate],
    queryFn: async () => {
      const res = await api.get('/dashboard/analytics/gates', { params: dateRange });
      const raw = res.data?.data;
      if (!Array.isArray(raw)) return [];
      return raw.map((g: any) => ({
        name: g.gateName || `Gate ${g.gateId}`,
        visitors: Number(g.visitorCount ?? 0),
        vehicles: Number(g.vehicleCount ?? 0),
      }));
    },
  });

  // 3. Department Breakdown Query
  const { data: deptData = [], isError: isDeptError } = useQuery({
    queryKey: ['analytics-departments', dateRange.fromDate, dateRange.toDate],
    queryFn: async () => {
      const res = await api.get('/dashboard/analytics/department', { params: dateRange });
      const raw = res.data?.data;
      if (!Array.isArray(raw)) return [];
      return raw
        .map((d: any) => ({
          name: d.department || 'General',
          value: Number(d.visitorCount ?? 0) + Number(d.gatePassCount ?? 0),
        }))
        .filter((d: any) => d.value > 0);
    },
  });

  // 4. Real KPI Metrics from /dashboard/statistics + /visitors/active
  const { data: statsData } = useQuery({
    queryKey: ['analytics-system-statistics', dateRange.fromDate, dateRange.toDate],
    queryFn: async () => {
      const res = await api.get('/dashboard/statistics', {
        params: {
          filterType: 'CUSTOM',
          fromDate: dateRange.fromDate,
          toDate: dateRange.toDate,
        },
      });
      return res.data?.data || null;
    },
  });

  const { data: activeVisitors = [] } = useQuery({
    queryKey: ['analytics-active-visitors-overstay'],
    queryFn: async () => {
      const res = await api.get('/visitors/active');
      return Array.isArray(res.data?.data) ? res.data.data : [];
    },
  });

  const totalCampusFootfall = statsData
    ? Number(statsData.totalVisitors ?? 0) +
      Number(statsData.totalVehicles ?? 0) +
      Number(statsData.totalStudentPasses ?? 0) +
      Number(statsData.totalHostelOutpasses ?? 0) +
      Number(statsData.totalFacultyOutpasses ?? 0) +
      Number(statsData.totalVendorVisits ?? 0)
    : trafficData.reduce((acc: number, curr: any) => acc + (curr.visitors || 0) + (curr.otherTraffic || 0), 0);

  const currentlyInsideVisitors = Number(statsData?.currentlyInside ?? activeVisitors.length ?? 0);
  const activeStudentPasses = Number(statsData?.totalStudentPasses ?? 0) + Number(statsData?.totalHostelOutpasses ?? 0);
  const overstayCount = activeVisitors.filter((v: any) => {
    if (!v.timeIn) return false;
    return Date.now() - new Date(v.timeIn).getTime() > 8 * 60 * 60 * 1000;
  }).length;

  // Authenticated Blob Download Export Handler
  const handleExport = async (format: 'xlsx' | 'csv') => {
    setIsExporting(format);
    try {
      const res = await api.get('/reports/visitors/export', {
        params: {
          format,
          fromDate: dateRange.fromDate,
          toDate: dateRange.toDate,
        },
        responseType: 'blob',
      });
      const blob = new Blob([res.data], {
        type:
          format === 'xlsx'
            ? 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
            : 'text/csv;charset=utf-8;',
      });
      const url = window.URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.setAttribute('download', `visitors_report_${dateRange.fromDate}_to_${dateRange.toDate}.${format}`);
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      window.URL.revokeObjectURL(url);
      toast.success(`Downloaded ${format.toUpperCase()} visitor report`);
    } catch (err: any) {
      toast.error(err?.response?.data?.message || `Failed to export ${format.toUpperCase()} report`);
    } finally {
      setIsExporting(null);
    }
  };

  return (
    <div className="space-y-6">
      {/* ── HEADER & GRANULARITY ENGINE CONTROLS ─────────────────────────── */}
      <div className="bg-white border border-slate-200 rounded-xl p-4 sm:p-5 shadow-xs">
        <div className="flex flex-col lg:flex-row justify-between items-start lg:items-center gap-4">
          <div>
            <div className="flex items-center gap-2 mb-1">
              <TrendingUp className="w-5 h-5 text-indigo-600" />
              <h2 className="text-base sm:text-lg font-bold text-slate-900 tracking-tight">
                Campus Traffic Flow &amp; Periodical Graphical Analytics
              </h2>
            </div>
            <p className="text-xs text-slate-500">
              Interactive high-precision density curves, peak gate utilization, and department distributions
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2 w-full lg:w-auto">
            {/* Time Granularity Toggle */}
            <div className="flex items-center bg-slate-100 p-1 rounded-lg">
              {(['DAY', 'WEEK', 'MONTH', 'YEAR', 'CUSTOM'] as const).map((mode) => (
                <button
                  key={mode}
                  onClick={() => setGranularity(mode)}
                  className={`px-3 py-1.5 rounded-md text-xs font-semibold transition ${
                    granularity === mode
                      ? 'bg-white text-indigo-700 shadow-xs'
                      : 'text-slate-600 hover:text-slate-900'
                  }`}
                >
                  {mode === 'DAY' ? 'Day' : mode === 'WEEK' ? 'Week' : mode === 'MONTH' ? 'Month' : mode === 'YEAR' ? 'Year' : 'Custom'}
                </button>
              ))}
            </div>

            {/* 1-Click Export Buttons */}
            <div className="flex items-center gap-1.5">
              <button
                type="button"
                disabled={isExporting !== null}
                onClick={() => handleExport('xlsx')}
                className="bg-emerald-50 hover:bg-emerald-100 disabled:opacity-50 text-emerald-700 border border-emerald-200 px-3 py-1.5 min-h-[38px] rounded-md text-xs font-semibold flex items-center gap-1.5 transition"
                title="Export as Excel"
              >
                <FileSpreadsheet className="w-3.5 h-3.5" />
                <span>{isExporting === 'xlsx' ? 'Exporting…' : 'Export Excel'}</span>
              </button>
              <button
                type="button"
                disabled={isExporting !== null}
                onClick={() => handleExport('csv')}
                className="bg-slate-50 hover:bg-slate-100 disabled:opacity-50 text-slate-700 border border-slate-200 px-3 py-1.5 min-h-[38px] rounded-md text-xs font-semibold flex items-center gap-1.5 transition"
                title="Export as CSV"
              >
                <FileText className="w-3.5 h-3.5" />
                <span>{isExporting === 'csv' ? 'Exporting…' : 'Export CSV'}</span>
              </button>
            </div>
          </div>
        </div>

        {/* Custom Range Selector */}
        {granularity === 'CUSTOM' && (
          <div className="mt-4 pt-4 border-t border-slate-100 flex flex-wrap items-center gap-3">
            <span className="text-xs font-medium text-slate-700">Custom Date Span:</span>
            <input
              type="date"
              value={customStart}
              onChange={(e) => setCustomStart(e.target.value)}
              className="text-xs p-1.5 bg-slate-50 border border-slate-200 rounded text-slate-800"
            />
            <span className="text-xs text-slate-400">to</span>
            <input
              type="date"
              value={customEnd}
              onChange={(e) => setCustomEnd(e.target.value)}
              className="text-xs p-1.5 bg-slate-50 border border-slate-200 rounded text-slate-800"
            />
            <button
              type="button"
              onClick={() => {
                if (!customStart || !customEnd) {
                  toast.error('Please select both start and end dates');
                  return;
                }
                if (customEnd < customStart) {
                  toast.error('End date cannot be earlier than start date');
                  return;
                }
                setAppliedStart(customStart);
                setAppliedEnd(customEnd);
                toast.success('Applied custom date range');
              }}
              className="px-3 py-1.5 min-h-[36px] bg-indigo-600 text-white text-xs font-semibold rounded hover:bg-indigo-700 transition"
            >
              Apply Filter
            </button>
          </div>
        )}
      </div>

      {/* ── KPI METRICS CARDS ────────────────────────────────────────────── */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4">
        <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-xs">
          <div className="flex items-center justify-between text-slate-500 mb-1">
            <span className="text-xs font-semibold uppercase tracking-wider">Total Campus Activity</span>
            <Users className="w-4 h-4 text-indigo-600" />
          </div>
          <div className="flex items-baseline gap-2 mt-2 flex-wrap">
            <span className="text-2xl font-black text-slate-900">{totalCampusFootfall}</span>
            <span className="text-[11px] font-semibold text-indigo-700 bg-indigo-50 px-1.5 py-0.5 rounded">
              {dateRange.fromDate} – {dateRange.toDate}
            </span>
          </div>
          <span className="text-[11px] text-slate-400 block mt-1">Visitors, vehicles, vendors &amp; passes</span>
        </div>

        <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-xs">
          <div className="flex items-center justify-between text-slate-500 mb-1">
            <span className="text-xs font-semibold uppercase tracking-wider">Currently Inside Campus</span>
            <DoorClosed className="w-4 h-4 text-emerald-600" />
          </div>
          <div className="flex items-baseline gap-2 mt-2">
            <span className="text-2xl font-black text-emerald-600">{currentlyInsideVisitors}</span>
            <span className="text-[11px] text-slate-500">live guests</span>
          </div>
          <span className="text-[11px] text-slate-400 block mt-1">Active unchecked-out visitors</span>
        </div>

        <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-xs">
          <div className="flex items-center justify-between text-slate-500 mb-1">
            <span className="text-xs font-semibold uppercase tracking-wider">Student Gate &amp; Hostel Passes</span>
            <ShieldCheck className="w-4 h-4 text-blue-600" />
          </div>
          <div className="flex items-baseline gap-2 mt-2">
            <span className="text-2xl font-black text-blue-600">{activeStudentPasses}</span>
            <span className="text-[11px] text-slate-500">in selected period</span>
          </div>
          <span className="text-[11px] text-slate-400 block mt-1">Hostel &amp; Day permits</span>
        </div>

        <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-xs">
          <div className="flex items-center justify-between text-slate-500 mb-1">
            <span className="text-xs font-semibold uppercase tracking-wider">Overstay Alert Count</span>
            <AlertTriangle className="w-4 h-4 text-rose-600" />
          </div>
          <div className="flex items-baseline gap-2 mt-2">
            <span className="text-2xl font-black text-rose-600">{overstayCount}</span>
            <span className="text-[11px] font-bold text-rose-600 bg-rose-50 px-1.5 py-0.5 rounded">&gt; 8 hours</span>
          </div>
          <span className="text-[11px] text-slate-400 block mt-1">Requires security check</span>
        </div>
      </div>

      {/* ── CHARTS ROW 1: TRAFFIC FLOW CURVE (AreaChart) ─────────────────── */}
      <div className="bg-white border border-slate-200 rounded-xl p-4 sm:p-5 shadow-xs space-y-4">
        <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-2 pb-2 border-b border-slate-100">
          <div>
            <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2">
              <TrendingUp className="w-4 h-4 text-indigo-600" />
              {useDailyEndpoint ? 'Traffic Flow Curve: Visitors vs Vehicles & Vendors' : 'Visitor Traffic Trend'}
            </h3>
            <p className="text-[11px] text-slate-400">
              Live database aggregation ({dateRange.fromDate} to {dateRange.toDate})
            </p>
          </div>
          <div className="flex items-center gap-4 text-xs font-medium">
            <span className="flex items-center gap-1.5 text-indigo-600">
              <span className="w-2.5 h-2.5 rounded-full bg-indigo-600" /> Visitors Inflow
            </span>
            {useDailyEndpoint && (
              <span className="flex items-center gap-1.5 text-cyan-600">
                <span className="w-2.5 h-2.5 rounded-full bg-cyan-500" /> Vehicles &amp; Vendors
              </span>
            )}
          </div>
        </div>

        <div className="h-72 w-full">
          {isTrafficLoading ? (
            <div className="h-full flex items-center justify-center text-xs text-slate-400">Loading traffic metrics…</div>
          ) : isTrafficError ? (
            <div className="h-full flex items-center justify-center text-xs text-rose-500">Unable to load live traffic analytics.</div>
          ) : trafficData.length === 0 ? (
            <div className="h-full flex items-center justify-center text-xs text-slate-400">No traffic records found for the selected timeframe.</div>
          ) : (
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={trafficData} margin={{ top: 10, right: 10, left: -20, bottom: 0 }}>
                <defs>
                  <linearGradient id="colorVisitors" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#4f46e5" stopOpacity={0.4} />
                    <stop offset="95%" stopColor="#4f46e5" stopOpacity={0.0} />
                  </linearGradient>
                  <linearGradient id="colorStudents" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#06b6d4" stopOpacity={0.4} />
                    <stop offset="95%" stopColor="#06b6d4" stopOpacity={0.0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#f1f5f9" />
                <XAxis dataKey="label" tickLine={false} axisLine={{ stroke: '#e2e8f0' }} tick={{ fontSize: 11, fill: '#64748b' }} />
                <YAxis tickLine={false} axisLine={false} tick={{ fontSize: 11, fill: '#64748b' }} />
                <Tooltip
                  contentStyle={{ backgroundColor: '#0f172a', borderColor: '#1e293b', borderRadius: 8, color: '#fff', fontSize: 12 }}
                />
                <Area type="monotone" dataKey="visitors" name="Visitors" stroke="#4f46e5" strokeWidth={2.5} fillOpacity={1} fill="url(#colorVisitors)" />
                {useDailyEndpoint && (
                  <Area type="monotone" dataKey="otherTraffic" name="Vehicles & Vendors" stroke="#06b6d4" strokeWidth={2.5} fillOpacity={1} fill="url(#colorStudents)" />
                )}
              </AreaChart>
            </ResponsiveContainer>
          )}
        </div>
      </div>

      {/* ── CHARTS ROW 2: PEAK GATE HOURS & DEPARTMENT DISTRIBUTION ──────── */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Peak Gate Density (BarChart) */}
        <div className="bg-white border border-slate-200 rounded-xl p-4 sm:p-5 shadow-xs space-y-4">
          <div className="pb-2 border-b border-slate-100">
            <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2">
              <DoorClosed className="w-4 h-4 text-emerald-600" />
              Gate Traffic Density Distribution
            </h3>
            <p className="text-[11px] text-slate-400">Inflow breakdown across campus gates</p>
          </div>

          <div className="h-64 w-full">
            {isGateError ? (
              <div className="h-full flex items-center justify-center text-xs text-rose-500">Unable to load gate analytics.</div>
            ) : gateData.length === 0 ? (
              <div className="h-full flex items-center justify-center text-xs text-slate-400">No active gates recorded for this range.</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={gateData} margin={{ top: 10, right: 10, left: -20, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#f1f5f9" />
                  <XAxis dataKey="name" tickLine={false} axisLine={{ stroke: '#e2e8f0' }} tick={{ fontSize: 10, fill: '#64748b' }} />
                  <YAxis tickLine={false} axisLine={false} tick={{ fontSize: 11, fill: '#64748b' }} />
                  <Tooltip
                    contentStyle={{ backgroundColor: '#0f172a', borderColor: '#1e293b', borderRadius: 8, color: '#fff', fontSize: 12 }}
                  />
                  <Bar dataKey="visitors" name="Pedestrians / Visitors" fill="#4f46e5" radius={[4, 4, 0, 0]} />
                  <Bar dataKey="vehicles" name="Vehicles" fill="#10b981" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>

        {/* Host Department Distribution (Donut / PieChart) */}
        <div className="bg-white border border-slate-200 rounded-xl p-4 sm:p-5 shadow-xs space-y-4">
          <div className="pb-2 border-b border-slate-100">
            <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2">
              <Building className="w-4 h-4 text-indigo-600" />
              Host Department Distribution
            </h3>
            <p className="text-[11px] text-slate-400">Proportional breakdown of visits &amp; gate passes across departments</p>
          </div>

          <div className="h-64 w-full flex items-center justify-center">
            {isDeptError ? (
              <div className="h-full flex items-center justify-center text-xs text-rose-500">Unable to load department analytics.</div>
            ) : deptData.length === 0 ? (
              <div className="h-full flex items-center justify-center text-xs text-slate-400">No department visits or passes in this range.</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie
                    data={deptData}
                    cx="50%"
                    cy="50%"
                    innerRadius={55}
                    outerRadius={85}
                    paddingAngle={4}
                    dataKey="value"
                    label={({ name, percent }: any) => `${name} ${(percent * 100).toFixed(0)}%`}
                  >
                    {deptData.map((_, index) => (
                      <Cell key={`cell-${index}`} fill={COLORS[index % COLORS.length]} />
                    ))}
                  </Pie>
                  <Tooltip
                    contentStyle={{ backgroundColor: '#0f172a', borderColor: '#1e293b', borderRadius: 8, color: '#fff', fontSize: 12 }}
                  />
                </PieChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
