import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  BookOpen, Users, TrendingUp, ClipboardCheck, ArrowRight, LayoutDashboard,
  Activity, ShieldCheck,
} from 'lucide-react';
import StatCard from '../../components/common/StatCard';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import PageHeader from '../../components/common/PageHeader';
import api from '../../lib/axios';

export default function InstructorDashboard() {
  const { data: courses, isLoading: loadingCourses } = useQuery({
    queryKey: ['instructor-courses'],
    queryFn: () => api.get('/courses/mine').then(r => r.data),
  });
  const courseList = Array.isArray(courses) ? courses : [];

  const { data: instructorStats } = useQuery({
    queryKey: ['instructor-dashboard-stats'],
    queryFn: () => api.get('/instructor/dashboard/stats').then(r => r.data),
  });

  const stats = [
    {
      label: 'Total Courses',
      value: String(instructorStats?.totalCourses ?? courseList.length ?? '—'),
      icon: BookOpen,
      colorSoft: 'bg-indigo-50 text-indigo-600',
      accent: 'from-indigo-500 to-violet-600',
      footer: <span className="text-xs text-gray-500">{courseList.length} assigned</span>,
    },
    {
      label: 'Total Students',
      value: String(instructorStats?.totalStudents ?? '—'),
      icon: Users,
      colorSoft: 'bg-blue-50 text-blue-600',
      accent: 'from-blue-500 to-cyan-500',
      footer: <span className="text-xs text-gray-500">{instructorStats?.totalEnrollments ?? '—'} enrollments across your courses</span>,
    },
    {
      label: 'Assessments',
      value: String(instructorStats?.totalAssessments ?? '—'),
      icon: ClipboardCheck,
      colorSoft: 'bg-purple-50 text-purple-600',
      accent: 'from-purple-500 to-fuchsia-500',
      footer: <span className="text-xs text-gray-500">created by you</span>,
    },
    {
      label: 'Results Recorded',
      value: String(instructorStats?.totalResults ?? '—'),
      icon: TrendingUp,
      colorSoft: 'bg-emerald-50 text-emerald-600',
      accent: 'from-emerald-500 to-teal-500',
      footer: (
        <span className="text-xs text-gray-500">
          {String(instructorStats?.totalViolations ?? 0)} proctoring violations
        </span>
      ),
    },
  ];

  return (
    <div>
      <PageHeader
        variant="hero"
        eyebrow="Instructor Workspace"
        icon={LayoutDashboard}
        title="Dashboard"
        subtitle="Welcome back! Here's an overview of your courses, assessments, and student activity."
        actions={
          <Link
            to="/instructor/courses"
            className="inline-flex items-center gap-2 rounded-lg bg-white/15 px-4 py-2.5 text-sm font-semibold backdrop-blur-sm ring-1 ring-white/20 hover:bg-white/25 transition-colors"
          >
            My Courses <ArrowRight className="h-4 w-4" />
          </Link>
        }
      />

      {/* Stats Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-5 mb-8">
        {stats.map((stat, index) => (
          <StatCard
            key={index}
            label={stat.label}
            value={stat.value}
            icon={stat.icon}
            colorSoft={stat.colorSoft}
            accent={stat.accent}
            footer={stat.footer}
          />
        ))}
      </div>

      {/* Quick Navigation */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6">
        <h2 className="text-lg font-semibold text-gray-900 mb-4">Quick Navigation</h2>
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <Link
            to="/instructor/courses"
            className="group flex items-center gap-3 p-4 rounded-xl border border-gray-100 hover:border-indigo-200 hover:bg-indigo-50/30 transition-all"
          >
            <div className="h-10 w-10 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0 group-hover:bg-indigo-100 transition-colors">
              <BookOpen className="h-5 w-5 text-indigo-600" />
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-sm font-semibold text-gray-900">My Courses</p>
              <p className="text-xs text-gray-500 mt-0.5">Manage course content and levels</p>
            </div>
            <ArrowRight className="h-4 w-4 text-gray-400 group-hover:text-indigo-600 transition-colors shrink-0" />
          </Link>

          <Link
            to="/instructor/assessments"
            className="group flex items-center gap-3 p-4 rounded-xl border border-gray-100 hover:border-indigo-200 hover:bg-indigo-50/30 transition-all"
          >
            <div className="h-10 w-10 rounded-xl bg-purple-50 flex items-center justify-center shrink-0 group-hover:bg-purple-100 transition-colors">
              <ShieldCheck className="h-5 w-5 text-purple-600" />
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-sm font-semibold text-gray-900">My Assessments</p>
              <p className="text-xs text-gray-500 mt-0.5">Assessment operations and management</p>
            </div>
            <ArrowRight className="h-4 w-4 text-gray-400 group-hover:text-purple-600 transition-colors shrink-0" />
          </Link>

          <Link
            to="/instructor/monitoring"
            className="group flex items-center gap-3 p-4 rounded-xl border border-gray-100 hover:border-indigo-200 hover:bg-indigo-50/30 transition-all"
          >
            <div className="h-10 w-10 rounded-xl bg-emerald-50 flex items-center justify-center shrink-0 group-hover:bg-emerald-100 transition-colors">
              <Activity className="h-5 w-5 text-emerald-600" />
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-sm font-semibold text-gray-900">Live Monitoring</p>
              <p className="text-xs text-gray-500 mt-0.5">Monitor active assessment sessions</p>
            </div>
            <ArrowRight className="h-4 w-4 text-gray-400 group-hover:text-emerald-600 transition-colors shrink-0" />
          </Link>

          <Link
            to="/instructor/practice"
            className="group flex items-center gap-3 p-4 rounded-xl border border-gray-100 hover:border-indigo-200 hover:bg-indigo-50/30 transition-all"
          >
            <div className="h-10 w-10 rounded-xl bg-amber-50 flex items-center justify-center shrink-0 group-hover:bg-amber-100 transition-colors">
              <TrendingUp className="h-5 w-5 text-amber-600" />
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-sm font-semibold text-gray-900">Practice Problems</p>
              <p className="text-xs text-gray-500 mt-0.5">Manage coding practice problems</p>
            </div>
            <ArrowRight className="h-4 w-4 text-gray-400 group-hover:text-amber-600 transition-colors shrink-0" />
          </Link>
        </div>
      </div>
    </div>
  );
}
