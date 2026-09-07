import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Users, BookOpen, ShieldCheck, GraduationCap, ArrowRight, LayoutDashboard, Layers } from 'lucide-react';
import StatCard from '../../components/common/StatCard';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import { getDashboardStats } from '../../features/admin/adminService';

export default function AdminDashboard() {
  const { data: stats, isLoading } = useQuery({
    queryKey: ['admin-dashboard-stats'],
    queryFn: getDashboardStats,
  });

  if (isLoading) return <LoadingSpinner message="Loading dashboard..." className="h-64" />;
  if (!stats) return (
    <div className="flex flex-col items-center justify-center py-20 text-center">
      <p className="text-sm font-medium text-gray-500">Failed to load dashboard data.</p>
    </div>
  );

  const statCards = [
    { label: 'Total Users', value: stats?.totalUsers ?? '—', icon: Users, color: 'bg-indigo-500' },
    { label: 'Total Courses', value: stats?.totalCourses ?? '—', icon: BookOpen, color: 'bg-violet-500' },
    { label: 'Total Assessments', value: stats?.totalAssessments ?? '—', icon: ShieldCheck, color: 'bg-emerald-500' },
    { label: 'Total Enrollments', value: stats?.totalEnrollments ?? '—', icon: GraduationCap, color: 'bg-amber-500' },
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
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-5 mb-8">
        {statCards.map((stat, index) => (
          <StatCard key={index} label={stat.label} value={stat.value} icon={stat.icon} color={stat.color} />
        ))}
      </div>

      {/* Quick Navigation */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6">
        <h2 className="text-lg font-semibold text-gray-900 mb-4">Quick Navigation</h2>
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <Link
            to="/admin/courses"
            className="group flex items-center gap-3 p-4 rounded-xl border border-gray-100 hover:border-indigo-200 hover:bg-indigo-50/30 transition-all"
          >
            <div className="h-10 w-10 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0 group-hover:bg-indigo-100 transition-colors">
              <BookOpen className="h-5 w-5 text-indigo-600" />
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-sm font-semibold text-gray-900">Course Management</p>
              <p className="text-xs text-gray-500 mt-0.5">Manage courses, levels, and structure</p>
            </div>
            <ArrowRight className="h-4 w-4 text-gray-400 group-hover:text-indigo-600 transition-colors shrink-0" />
          </Link>

          <Link
            to="/admin/users"
            className="group flex items-center gap-3 p-4 rounded-xl border border-gray-100 hover:border-indigo-200 hover:bg-indigo-50/30 transition-all"
          >
            <div className="h-10 w-10 rounded-xl bg-violet-50 flex items-center justify-center shrink-0 group-hover:bg-violet-100 transition-colors">
              <Users className="h-5 w-5 text-violet-600" />
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-sm font-semibold text-gray-900">User Management</p>
              <p className="text-xs text-gray-500 mt-0.5">Create and manage user accounts</p>
            </div>
            <ArrowRight className="h-4 w-4 text-gray-400 group-hover:text-violet-600 transition-colors shrink-0" />
          </Link>

          <Link
            to="/admin/enrollments"
            className="group flex items-center gap-3 p-4 rounded-xl border border-gray-100 hover:border-indigo-200 hover:bg-indigo-50/30 transition-all"
          >
            <div className="h-10 w-10 rounded-xl bg-amber-50 flex items-center justify-center shrink-0 group-hover:bg-amber-100 transition-colors">
              <GraduationCap className="h-5 w-5 text-amber-600" />
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-sm font-semibold text-gray-900">Enrollments</p>
              <p className="text-xs text-gray-500 mt-0.5">Manage student enrollments</p>
            </div>
            <ArrowRight className="h-4 w-4 text-gray-400 group-hover:text-amber-600 transition-colors shrink-0" />
          </Link>

          <Link
            to="/admin/assessment-categories"
            className="group flex items-center gap-3 p-4 rounded-xl border border-gray-100 hover:border-indigo-200 hover:bg-indigo-50/30 transition-all"
          >
            <div className="h-10 w-10 rounded-xl bg-emerald-50 flex items-center justify-center shrink-0 group-hover:bg-emerald-100 transition-colors">
              <Layers className="h-5 w-5 text-emerald-600" />
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-sm font-semibold text-gray-900">Assessment Categories</p>
              <p className="text-xs text-gray-500 mt-0.5">Configure assessment types and categories</p>
            </div>
            <ArrowRight className="h-4 w-4 text-gray-400 group-hover:text-emerald-600 transition-colors shrink-0" />
          </Link>
        </div>
      </div>
    </div>
  );
}

