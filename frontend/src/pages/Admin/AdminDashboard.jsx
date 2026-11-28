import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  Users, BookOpen, ShieldCheck, GraduationCap, ArrowRight, LayoutDashboard, Layers,
  Calendar, CalendarRange, Settings, UserCog, UserCheck, Clock3, ShieldAlert,
} from 'lucide-react';
import StatCard from '../../components/common/StatCard';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import { getDashboardStats } from '../../features/admin/adminService';
import { getAdminAnalyticsOverview } from '../../features/obe/obeService';

export default function AdminDashboard() {
  const { data: stats, isLoading } = useQuery({
    queryKey: ['admin-dashboard-stats'],
    queryFn: getDashboardStats,
  });
  const { data: obeOverview } = useQuery({
    queryKey: ['admin-analytics-overview'],
    queryFn: getAdminAnalyticsOverview,
  });

  if (isLoading) return <LoadingSpinner message="Loading dashboard..." className="h-64" />;
  if (!stats) return (
    <div className="flex flex-col items-center justify-center py-20 text-center">
      <p className="text-sm font-medium text-gray-500">Failed to load dashboard data.</p>
    </div>
  );

  /**
   * ADM-12: the dashboard previously showed four raw totals, so an administrator had to
   * open three other pages to answer "is anything stuck / did anyone sit an exam today".
   * Every card below is a count the server can answer in one pass (no per-row hydration),
   * and the footers split the totals that hide two very different states (active vs
   * inactive accounts, published vs draft papers).
   */
  const statCards = [
    {
      label: 'Total Users',
      value: stats?.totalUsers ?? '—',
      icon: Users,
      colorSoft: 'bg-indigo-50 text-indigo-600',
      accent: 'from-indigo-500 to-violet-600',
      footer: (
        <p className="text-xs text-gray-500">
          <span className="font-medium text-emerald-600">{stats?.activeUsers ?? 0}</span> active ·{' '}
          <span className="font-medium text-rose-500">{stats?.inactiveUsers ?? 0}</span> inactive
        </p>
      ),
    },
    {
      label: 'Total Courses',
      value: stats?.totalCourses ?? '—',
      icon: BookOpen,
      colorSoft: 'bg-violet-50 text-violet-600',
      accent: 'from-violet-500 to-fuchsia-600',
    },
    {
      label: 'Total Assessments',
      value: stats?.totalAssessments ?? '—',
      icon: ShieldCheck,
      colorSoft: 'bg-emerald-50 text-emerald-600',
      accent: 'from-emerald-500 to-teal-600',
      footer: (
        <p className="text-xs text-gray-500">
          <span className="font-medium text-emerald-600">{stats?.publishedAssessments ?? 0}</span> published ·{' '}
          <span className="font-medium text-amber-600">{stats?.draftAssessments ?? 0}</span> draft
        </p>
      ),
    },
    {
      label: 'Total Enrollments',
      value: stats?.totalEnrollments ?? '—',
      icon: GraduationCap,
      colorSoft: 'bg-amber-50 text-amber-600',
      accent: 'from-amber-500 to-orange-600',
      footer: (
        <p className="text-xs text-gray-500">
          <span className="font-medium text-emerald-600">{stats?.completedEnrollments ?? 0}</span> completed
        </p>
      ),
    },
  ];

  const activityCards = [
    {
      label: 'Students',
      value: stats?.students ?? '—',
      icon: GraduationCap,
      colorSoft: 'bg-sky-50 text-sky-600',
      accent: 'from-sky-500 to-blue-600',
    },
    {
      label: 'Instructors',
      value: stats?.instructors ?? '—',
      icon: UserCheck,
      colorSoft: 'bg-teal-50 text-teal-600',
      accent: 'from-teal-500 to-emerald-600',
      footer: (
        <p className="text-xs text-gray-500">
          <span className="font-medium text-gray-700">{stats?.admins ?? 0}</span> admin{stats?.admins === 1 ? '' : 's'}
        </p>
      ),
    },
    {
      label: 'Bookings Today',
      value: stats?.bookingsToday ?? '—',
      icon: Calendar,
      colorSoft: 'bg-indigo-50 text-indigo-600',
      accent: 'from-indigo-500 to-sky-600',
    },
    {
      label: 'Results Awaiting a Verdict',
      value: stats?.pendingResults ?? '—',
      icon: Clock3,
      colorSoft: 'bg-amber-50 text-amber-600',
      accent: 'from-amber-500 to-rose-500',
      footer: (
        <p className="text-xs text-gray-500">Manual-correction results the instructor has not decided yet</p>
      ),
    },
    {
      label: 'Violations (24h)',
      value: stats?.violationsLast24h ?? '—',
      icon: ShieldAlert,
      colorSoft: 'bg-rose-50 text-rose-600',
      accent: 'from-rose-500 to-red-600',
    },
  ];

  return (
    <div>
      <PageHeader
        title="Admin Dashboard"
        subtitle="Institutional overview and quick navigation"
        variant="hero"
        eyebrow="Administrator"
        icon={LayoutDashboard}
      />

      {/* Stats */}
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-5 mb-5">
        {statCards.map((stat) => (
          <StatCard key={stat.label} {...stat} />
        ))}
      </div>

      {/* Activity — "what is happening right now" rather than lifetime totals */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-5 mb-8">
        {activityCards.map((stat) => (
          <StatCard key={stat.label} {...stat} />
        ))}
      </div>

      {/* Blueprint, Slot & Result Summary */}
      {obeOverview && (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6 mb-8">
          <div className="flex items-center justify-between mb-4">
            <h2 className="text-lg font-semibold text-gray-900">Blueprints, Slots &amp; Results</h2>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 text-sm">
            <div className="rounded-xl bg-gray-50 p-3">
              <p className="text-xs text-gray-500">Active Blueprints</p>
              <p className="text-xl font-bold text-gray-900">{obeOverview.activeBlueprints ?? 0}</p>
            </div>
            <div className="rounded-xl bg-gray-50 p-3">
              <p className="text-xs text-gray-500">Open Slots</p>
              <p className="text-xl font-bold text-gray-900">{obeOverview.openBookingSlots ?? 0}</p>
            </div>
            <div className="rounded-xl bg-amber-50 p-3">
              <p className="text-xs text-amber-700">Pending Results</p>
              <p className="text-xl font-bold text-amber-900">{obeOverview.pendingResults ?? 0}</p>
            </div>
          </div>
        </div>
      )}

      {/* Quick Navigation */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6">
        <h2 className="text-lg font-semibold text-gray-900 mb-4">Quick Navigation</h2>
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          {[
            { to: '/admin/courses', icon: BookOpen, title: 'Course Management', description: 'Manage courses, levels, and structure', chip: 'bg-indigo-50 group-hover:bg-indigo-100', iconColor: 'text-indigo-600', arrowHover: 'group-hover:text-indigo-600' },
            { to: '/admin/users', icon: Users, title: 'User Management', description: 'Create and manage user accounts', chip: 'bg-violet-50 group-hover:bg-violet-100', iconColor: 'text-violet-600', arrowHover: 'group-hover:text-violet-600' },
            { to: '/admin/student-management', icon: GraduationCap, title: 'Student Management', description: 'Manage student enrollments and records', chip: 'bg-amber-50 group-hover:bg-amber-100', iconColor: 'text-amber-600', arrowHover: 'group-hover:text-amber-600' },
            { to: '/admin/assessment-categories', icon: Layers, title: 'Assessment Categories', description: 'Configure assessment types and categories', chip: 'bg-emerald-50 group-hover:bg-emerald-100', iconColor: 'text-emerald-600', arrowHover: 'group-hover:text-emerald-600' },
            { to: '/admin/booking-slots', icon: Calendar, title: 'Booking Slots', description: 'Create and manage shared capacity slots', chip: 'bg-sky-50 group-hover:bg-sky-100', iconColor: 'text-sky-600', arrowHover: 'group-hover:text-sky-600' },
            { to: '/admin/bookings', icon: CalendarRange, title: 'Student Bookings', description: 'Review and manage individual bookings', chip: 'bg-indigo-50 group-hover:bg-indigo-100', iconColor: 'text-indigo-600', arrowHover: 'group-hover:text-indigo-600' },
            { to: '/admin/venues', icon: CalendarRange, title: 'Venues & Allocations', description: 'Configure venues, capacity, and schedules', chip: 'bg-orange-50 group-hover:bg-orange-100', iconColor: 'text-orange-600', arrowHover: 'group-hover:text-orange-600' },
            { to: '/admin/settings', icon: Settings, title: 'Settings', description: 'System configuration and preferences', chip: 'bg-gray-100 group-hover:bg-gray-200', iconColor: 'text-gray-600', arrowHover: 'group-hover:text-gray-600' },
            { to: '/admin/profile', icon: UserCog, title: 'Profile', description: 'View and edit your account details', chip: 'bg-rose-50 group-hover:bg-rose-100', iconColor: 'text-rose-600', arrowHover: 'group-hover:text-rose-600' },
          ].map((item) => (
            <Link
              key={item.to}
              to={item.to}
              className="group flex items-center gap-3 p-4 rounded-xl border border-gray-100 hover:border-indigo-200 hover:bg-indigo-50/30 transition-all"
            >
              <div className={`h-10 w-10 rounded-xl flex items-center justify-center shrink-0 transition-colors ${item.chip}`}>
                <item.icon className={`h-5 w-5 ${item.iconColor}`} />
              </div>
              <div className="flex-1 min-w-0">
                <p className="text-sm font-semibold text-gray-900">{item.title}</p>
                <p className="text-xs text-gray-500 mt-0.5">{item.description}</p>
              </div>
              <ArrowRight className={`h-4 w-4 text-gray-400 shrink-0 transition-colors ${item.arrowHover}`} />
            </Link>
          ))}
        </div>
      </div>
    </div>
  );
}
