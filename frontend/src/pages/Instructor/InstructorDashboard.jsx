import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  BookOpen,
  Users,
  TrendingUp,
  FileEdit,
  ClipboardCheck,
  Activity,
  ArrowRight,
  CheckCircle2,
  Clock,
  LayoutDashboard,
} from 'lucide-react';
import StatCard from '../../components/common/StatCard';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import PageHeader from '../../components/common/PageHeader';
import api from '../../lib/axios';

const STATUS_BADGE = {
  PUBLISHED: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
  DRAFT: 'bg-amber-50 text-amber-700 ring-amber-200',
  ARCHIVED: 'bg-gray-50 text-gray-600 ring-gray-200',
};

const STATUS_DOT = {
  PUBLISHED: 'bg-emerald-500',
  DRAFT: 'bg-amber-500',
  ARCHIVED: 'bg-gray-400',
};

export default function InstructorDashboard() {
  const { data: courses, isLoading: loadingCourses } = useQuery({
    queryKey: ['instructor-courses'],
    queryFn: () => api.get('/courses/mine').then(r => r.data),
  });
  const courseList = Array.isArray(courses) ? courses : [];
  const published = courseList.filter(c => c.status === 'PUBLISHED').length;
  const drafts = courseList.filter(c => c.status === 'DRAFT').length;

  const { data: instructorStats } = useQuery({
    queryKey: ['instructor-dashboard-stats'],
    queryFn: () => api.get('/instructor/dashboard/stats').then(r => r.data),
  });

  const stats = [
    {
      label: 'Total Courses',
      value: String(instructorStats?.totalCourses ?? courseList.length ?? '—'),
      icon: BookOpen,
      color: 'indigo',
      colorSoft: 'bg-indigo-50 text-indigo-600',
      accent: 'from-indigo-500 to-violet-600',
      footer: <span className="text-xs text-gray-500">{published} published</span>,
    },
    {
      label: 'Total Students',
      value: String(instructorStats?.totalStudents ?? '—'),
      icon: Users,
      color: 'blue',
      colorSoft: 'bg-blue-50 text-blue-600',
      accent: 'from-blue-500 to-cyan-500',
      footer: <span className="text-xs text-gray-500">across your courses</span>,
    },
    {
      label: 'Assessments',
      value: String(instructorStats?.totalAssessments ?? '—'),
      icon: ClipboardCheck,
      color: 'purple',
      colorSoft: 'bg-purple-50 text-purple-600',
      accent: 'from-purple-500 to-fuchsia-500',
      footer: <span className="text-xs text-gray-500">created by you</span>,
    },
    {
      label: 'Results Recorded',
      value: String(instructorStats?.totalResults ?? '—'),
      icon: TrendingUp,
      color: 'green',
      colorSoft: 'bg-emerald-50 text-emerald-600',
      accent: 'from-emerald-500 to-teal-500',
      footer: (
        <span className="text-xs text-gray-500">
          {String(instructorStats?.totalViolations ?? 0)} proctoring violations
        </span>
      ),
    },
  ];

  const quickActions = [
    {
      to: '/instructor/courses',
      icon: BookOpen,
      label: 'View My Courses',
      desc: 'Manage modules, lessons, and quizzes',
      color: 'bg-indigo-50 text-indigo-700 hover:bg-indigo-100',
    },
    {
      to: '/instructor/assessments',
      icon: FileEdit,
      label: 'Manage Assessments',
      desc: 'Create and configure coding assessments',
      color: 'bg-purple-50 text-purple-700 hover:bg-purple-100',
    },
    {
      to: '/instructor/monitoring',
      icon: Activity,
      label: 'Live Monitoring',
      desc: 'Monitor students in real time',
      color: 'bg-emerald-50 text-emerald-700 hover:bg-emerald-100',
    },
  ];

  return (
    <div>
      <PageHeader
        variant="hero"
        eyebrow="Faculty Workspace"
        icon={LayoutDashboard}
        title="Dashboard"
        subtitle="Welcome back! Here's an overview of your courses, assessments, and student activity."
        actions={
          <Link
            to="/instructor/courses"
            className="inline-flex items-center gap-2 rounded-lg bg-white/15 px-4 py-2.5 text-sm font-semibold backdrop-blur-sm ring-1 ring-white/20 hover:bg-white/25 transition-colors"
          >
            Manage Courses <ArrowRight className="h-4 w-4" />
          </Link>
        }
      />

      {/* Stats Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6 mb-8">
        {stats.map((stat, index) => (
          <StatCard
            key={index}
            label={stat.label}
            value={stat.value}
            icon={stat.icon}
            color={stat.color}
            colorSoft={stat.colorSoft}
            accent={stat.accent}
            footer={stat.footer}
          />
        ))}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Quick Actions */}
        <div className="bg-white rounded-2xl shadow-sm border border-gray-200 overflow-hidden lg:col-span-1">
          <div className="px-6 py-4 border-b border-gray-100 flex items-center justify-between">
            <h2 className="text-lg font-semibold text-gray-900">Quick Actions</h2>
            <span className="h-2 w-2 rounded-full bg-emerald-400" />
          </div>
          <div className="p-4 space-y-3">
            {quickActions.map(action => (
              <Link
                key={action.to}
                to={action.to}
                className="flex items-start gap-3 rounded-xl px-4 py-3 transition-all duration-150 hover:shadow-sm group"
              >
                <span className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-lg ${action.color}`}>
                  <action.icon className="h-5 w-5" />
                </span>
                <span className="min-w-0">
                  <span className="block font-medium text-gray-900 group-hover:text-indigo-700 transition-colors">
                    {action.label}
                  </span>
                  <span className="block text-xs text-gray-500 mt-0.5">{action.desc}</span>
                </span>
              </Link>
            ))}
          </div>
        </div>

        {/* Recent Courses */}
        <div className="bg-white rounded-2xl shadow-sm border border-gray-200 overflow-hidden lg:col-span-2">
          <div className="px-6 py-4 border-b border-gray-100 flex items-center justify-between">
            <h2 className="text-lg font-semibold text-gray-900">Recent Courses</h2>
            <Link
              to="/instructor/courses"
              className="inline-flex items-center gap-1 text-sm font-medium text-indigo-600 hover:text-indigo-500"
            >
              View all <ArrowRight className="h-3.5 w-3.5" />
            </Link>
          </div>
          <div className="p-6">
            {loadingCourses ? (
              <div className="flex justify-center py-10">
                <LoadingSpinner />
              </div>
            ) : courseList.length === 0 ? (
              <div className="text-center py-12">
                <div className="mx-auto mb-4 flex h-14 w-14 items-center justify-center rounded-full bg-gray-50">
                  <BookOpen className="h-7 w-7 text-gray-300" />
                </div>
                <p className="font-medium text-gray-700">No courses assigned yet</p>
                <p className="mt-1 text-sm text-gray-500">
                  Courses are assigned by an administrator.
                </p>
              </div>
            ) : (
              <ul className="divide-y divide-gray-100">
                {courseList.slice(0, 5).map(course => (
                  <li key={course.courseId} className="py-3.5 flex items-center justify-between gap-4">
                    <div className="flex items-center gap-3 min-w-0">
                      <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-gradient-to-br from-indigo-100 to-violet-100">
                        <BookOpen className="h-5 w-5 text-indigo-600" />
                      </div>
                      <div className="min-w-0">
                        <p className="font-medium text-gray-900 truncate">{course.title}</p>
                        <p className="text-xs text-gray-500 flex items-center gap-1.5 mt-0.5">
                          <span className={`inline-flex items-center gap-1.5 rounded-full px-2 py-0.5 text-[11px] font-medium ring-1 ring-inset ${STATUS_BADGE[course.status] || STATUS_BADGE.DRAFT}`}>
                            <span className={`h-1.5 w-1.5 rounded-full ${STATUS_DOT[course.status] || STATUS_DOT.DRAFT}`} />
                            {course.status || 'DRAFT'}
                          </span>
                          {course.enrolledCount != null && (
                            <span className="inline-flex items-center gap-1">
                              <Users className="h-3 w-3" /> {course.enrolledCount}
                            </span>
                          )}
                        </p>
                      </div>
                    </div>
                    <div className="flex items-center gap-2 shrink-0">
                      {course.status === 'PUBLISHED' && (
                        <span className="hidden sm:inline-flex items-center gap-1 text-xs text-emerald-600">
                          <CheckCircle2 className="h-3.5 w-3.5" /> Live
                        </span>
                      )}
                      {course.status === 'DRAFT' && (
                        <span className="hidden sm:inline-flex items-center gap-1 text-xs text-amber-600">
                          <Clock className="h-3.5 w-3.5" /> Draft
                        </span>
                      )}
                      <Link
                        to={`/instructor/courses/${course.courseId}`}
                        className="rounded-lg border border-gray-200 px-3 py-1.5 text-sm font-medium text-indigo-600 hover:bg-indigo-50 transition-colors"
                      >
                        Manage
                      </Link>
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
