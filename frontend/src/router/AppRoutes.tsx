import React from 'react';
import { Routes, Route, Navigate, Outlet } from 'react-router-dom';
import { useAuthStore } from '../store/authStore';
import { Layout } from '../components/layout/Layout';
import { Login } from '../pages/Login';
import { LandingPage } from '../pages/LandingPage';
import { EnterSystem } from '../pages/EnterSystem';
import { StudentPortal } from '../pages/StudentPortal';
import { VisitorPortal } from '../pages/VisitorPortal';
import { Dashboard } from '../pages/Dashboard';
import { Visitors } from '../pages/Visitors';
import { Vehicles } from '../pages/Vehicles';
import { Vendors } from '../pages/Vendors';
import { StudentPasses } from '../pages/StudentPasses';
import { HostelOutpasses } from '../pages/HostelOutpasses';
import { Guards } from '../pages/Guards';
import { Shifts } from '../pages/Shifts';
import { Users } from '../pages/Users';
import { Gates } from '../pages/Gates';
import { Notifications } from '../pages/Notifications';
import { Profile } from '../pages/Profile';
import { TeacherDashboardView } from '../pages/TeacherDashboardView';
import { FacultyPortal } from '../pages/FacultyPortal';
import { FacultyDashboard } from '../pages/FacultyDashboard';
import { ResetPassword } from '../pages/ResetPassword';
import type { UserRole } from '../types';

// Protected Route Component with strict role checks
const ProtectedLayout: React.FC<{ allowedRoles?: UserRole[] }> = ({ allowedRoles }) => {
  const { isAuthenticated, user } = useAuthStore();

  if (!isAuthenticated) {
    return <Navigate to="/enter" replace />;
  }

  // Supported roles include Student, Guards, Faculty, Staff, HOD, Admin, and Hostel Warden
  const supportedRoles: UserRole[] = ['STUDENT', 'SECURITY_GUARD', 'GUARD', 'SECURITY_OFFICER', 'STAFF', 'FACULTY', 'HOD', 'ADMIN', 'HOSTEL_WARDEN'];
  if (user && !supportedRoles.includes(user.role)) {
    return <Navigate to="/enter" replace />;
  }

  if (allowedRoles && user && !allowedRoles.includes(user.role)) {
    return <Navigate to="/dashboard" replace />;
  }

  return (
    <Layout>
      <Outlet />
    </Layout>
  );
};

export const AppRoutes: React.FC = () => {
  return (
    <Routes>
      {/* ── Public Routes ─────────────────────────────────────────────── */}
      <Route path="/" element={<LandingPage />} />

      {/* Enter System selection page */}
      <Route path="/enter" element={<EnterSystem />} />

      {/* Student portal (student login/register — STUDENT role only) */}
      <Route path="/student/login"    element={<StudentPortal />} />
      <Route path="/student/register" element={<StudentPortal />} />

      {/* Faculty portal (faculty verification, registration & login) */}
      <Route path="/faculty/login"    element={<FacultyPortal />} />
      <Route path="/faculty/register" element={<FacultyPortal />} />
      <Route path="/faculty"          element={<FacultyPortal />} />

      {/* Visitor self-registration portal */}
      <Route path="/visitor" element={<VisitorPortal />} />

      {/* Guard/Warden/Admin login routes */}
      <Route path="/login" element={<Login />} />
      <Route path="/warden/login" element={<Login defaultRole="HOSTEL_WARDEN" />} />
      <Route path="/admin/login" element={<Login defaultRole="ADMIN" />} />
      <Route path="/reset-password" element={<ResetPassword />} />

      {/* ── General Protected Routes ──────────────────────────────────── */}
      <Route element={<ProtectedLayout />}>
        <Route path="/dashboard" element={<Dashboard />} />
        <Route path="/profile"   element={<Profile />} />
      </Route>

      {/* ── Guard & Admin Operations Routes ───────────────────────────── */}
      <Route element={<ProtectedLayout allowedRoles={['SECURITY_GUARD', 'GUARD', 'SECURITY_OFFICER', 'ADMIN']} />}>
        <Route path="/visitors" element={<Visitors />} />
        <Route path="/vehicles" element={<Vehicles />} />
        <Route path="/vendors"  element={<Vendors />} />
        <Route path="/guards"   element={<Guards />} />
        <Route path="/gates"    element={<Gates />} />
        <Route path="/shifts"   element={<Shifts />} />
      </Route>

      {/* ── Admin User Management Route ───────────────────────────────── */}
      <Route element={<ProtectedLayout allowedRoles={['ADMIN']} />}>
        <Route path="/users" element={<Users />} />
      </Route>

      {/* ── Notifications (All Authorized Campus Roles) ───────────────── */}
      <Route element={<ProtectedLayout allowedRoles={['SECURITY_GUARD', 'GUARD', 'SECURITY_OFFICER', 'STUDENT', 'HOSTEL_WARDEN', 'ADMIN', 'FACULTY', 'STAFF', 'HOD']} />}>
        <Route path="/notifications" element={<Notifications />} />
      </Route>

      {/* ── Passes & Outpasses (Guard, Student, Warden, Admin) ────────── */}
      <Route element={<ProtectedLayout allowedRoles={['SECURITY_GUARD', 'GUARD', 'SECURITY_OFFICER', 'STUDENT', 'HOSTEL_WARDEN', 'ADMIN']} />}>
        <Route path="/student-passes"   element={<StudentPasses />} />
        <Route path="/outpasses"        element={<HostelOutpasses />} />
      </Route>

      {/* ── Faculty Outpasses (Guard, Admin, Faculty, Staff, HOD) ─────── */}
      <Route element={<ProtectedLayout allowedRoles={['SECURITY_GUARD', 'GUARD', 'SECURITY_OFFICER', 'ADMIN', 'FACULTY', 'STAFF', 'HOD']} />}>
        <Route path="/faculty-outpasses" element={<Dashboard defaultMode="FACULTY_OUTPASSES" />} />
      </Route>

      {/* ── Faculty / Staff Routes ────────────────────────────────────── */}
      <Route element={<ProtectedLayout allowedRoles={['FACULTY', 'STAFF', 'HOD', 'ADMIN']} />}>
        <Route path="/faculty/dashboard" element={<FacultyDashboard />} />
        <Route path="/teacher" element={<TeacherDashboardView />} />
      </Route>

      {/* ── Default Catch-All ─────────────────────────────────────────── */}
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
};
