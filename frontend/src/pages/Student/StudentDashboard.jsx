import { useMemo } from 'react';
import { useQuery, useQueries } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  BookOpen, GraduationCap, Clock, PlayCircle, ArrowRight, Sparkles, ChevronRight, LayoutDashboard,
} from 'lucide-react';
import StatCard from '../../components/common/StatCard';
import { buttonVariants } from '../../components/ui/Button';
import PageHeader from '../../components/common/PageHeader';
import { cn, getCompletedLessonsKey } from '../../lib/utils';
import { useAuth } from '../../hooks/useAuth';
import api from '../../lib/axios';

const ACTIVE_SLOT_STATUSES = ['BOOKED', 'CONFIRMED', 'IN_PROGRESS'];

export default function StudentDashboard() {
  const { user } = useAuth();

  const { data: enrollments } = useQuery({
    queryKey: ['my-enrollments'],
    queryFn: () => api.get('/courses/my-enrollments').then(r => r.data),
  });
  const enrollmentList = Array.isArray(enrollments) ? enrollments : [];
  const enrolledCourseIds = enrollmentList.map(e => e.course?.courseId || e.courseId).filter(Boolean);

  const { data: slots } = useQuery({
    queryKey: ['my-slots'],
    queryFn: () => api.get('/assessments/my-slots').then(r => r.data),
  });
  const slotList = Array.isArray(slots) ? slots : [];
  const completedAssessments = slotList.filter(s => s.status === 'COMPLETED').length;
  const scheduledAssessments = slotList.filter(s => ACTIVE_SLOT_STATUSES.includes(s.status)).length;
  const upcomingAssessment = slotList.find(s => ['BOOKED', 'CONFIRMED'].includes(s.status));

  // The backend doesn't send a lesson count on the enrollment payload, so count
  // each enrolled course's lessons from its modules to compute real progress.
  const lessonCountQueries = useQueries({
    queries: enrolledCourseIds.map((courseId) => ({
      queryKey: ['course-lesson-count', courseId],
      queryFn: async () => {
        const res = await api.get(`/courses/${courseId}/modules`);
        const modules = Array.isArray(res.data) ? res.data : [];
        return modules.reduce((sum, m) => sum + (m.lessons?.length || 0), 0);
      },
      enabled: enrolledCourseIds.length > 0,
    })),
  });
  const lessonCountByCourse = useMemo(() => {
    const map = {};
    enrolledCourseIds.forEach((id, idx) => {
      map[id] = lessonCountQueries[idx]?.data ?? 0;
    });
    return map;
  }, [enrolledCourseIds, lessonCountQueries]);

  // Read per-course progress from localStorage (completed lessons)
  const courseProgress = useMemo(() => {
    const map = {};
    for (const enr of enrollmentList) {
      const id = enr.course?.courseId || enr.courseId;
      if (!id) continue;
      try {
        const saved = localStorage.getItem(getCompletedLessonsKey(id, user?.userId));
        const set = saved ? new Set(JSON.parse(saved)) : new Set();
        map[id] = set;
      } catch {
        map[id] = new Set();
      }
    }
    return map;
  }, [enrollmentList, user?.userId]);

  const { data: myCourses } = useQuery({
    queryKey: ['my-courses'],
    queryFn: () => api.get('/student/my-courses').then(r => r.data),
    enabled: enrolledCourseIds.length > 0,
  });

  const stats = [
    { label: 'Enrolled Courses', value: String(enrolledCourseIds.length), icon: BookOpen, colorSoft: 'bg-indigo-50 text-indigo-600', accent: 'from-indigo-500 to-violet-600' },
    { label: 'Assessments Completed', value: String(completedAssessments), icon: GraduationCap, colorSoft: 'bg-emerald-50 text-emerald-600', accent: 'from-emerald-500 to-teal-500' },
    { label: 'Assessments Scheduled', value: String(scheduledAssessments), icon: Clock, colorSoft: 'bg-amber-50 text-amber-600', accent: 'from-amber-400 to-orange-500' },
  ];

  return (
    <div className="animate-fadeIn">
      {/* Welcome banner */}
      <PageHeader
        variant="hero"
        eyebrow="Student Workspace"
        icon={LayoutDashboard}
        title="Dashboard"
        subtitle="Welcome back! Here's what's happening with your learning journey today."
        actions={
          <span className="inline-flex items-center gap-2 rounded-lg bg-white/15 px-4 py-2.5 text-sm font-semibold backdrop-blur-sm ring-1 ring-white/20">
            <Sparkles className="h-4 w-4" />
            Keep learning!
          </span>
        }
      />

      {/* Stats Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5 mb-8">
        {stats.map((stat, index) => (
          <StatCard key={index} {...stat} />
        ))}
      </div>

      {/* Continue Learning + Upcoming assessment */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 mb-8">
        {/* Continue learning */}
        <div className="lg:col-span-2 bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100 flex items-center justify-between">
            <h2 className="text-base font-semibold text-gray-900 flex items-center gap-2">
              <PlayCircle className="h-4 w-4 text-indigo-600" />
              Continue Learning
            </h2>
            <Link
              to="/student/my-courses"
              className="text-sm font-medium text-indigo-600 hover:text-indigo-800 inline-flex items-center gap-1 transition-colors"
            >
              My Courses <ChevronRight className="h-4 w-4" />
            </Link>
          </div>
          <div className="p-6">
            {enrolledCourseIds.length === 0 ? (
              <div className="text-center py-10">
                <GraduationCap className="h-12 w-12 mx-auto text-indigo-200 mb-4" />
                <p className="text-gray-500 font-medium">You haven&apos;t enrolled in any courses yet.</p>
                <Link to="/student/courses" className={cn(buttonVariants({ variant: 'primary' }), 'mt-5')}>
                  Explore Courses <ArrowRight className="h-4 w-4" />
                </Link>
              </div>
            ) : (
              <ul className="divide-y divide-gray-100">
                {(myCourses || enrollmentList.slice(0, 4)).map(enr => {
                  const id = enr.courseId || enr.course?.courseId;
                  const title = enr.title || enr.course?.title || `Course #${id}`;
                  const pct = enr.progressPercent != null ? enr.progressPercent : null;
                  const completedLevels = enr.completedLevels || 0;
                  const totalLevels = enr.totalLevels || 0;
                  return (
                    <li key={enr.courseId || enr.enrollmentId || id} className="py-3.5 flex items-center gap-4">
                      <div className="h-11 w-11 rounded-xl bg-gradient-to-br from-indigo-50 to-violet-100 flex items-center justify-center shrink-0">
                        <BookOpen className="h-5 w-5 text-indigo-600" />
                      </div>
                      <div className="flex-1 min-w-0">
                        <p className="font-semibold text-gray-900 truncate">{title}</p>
                        <div className="flex items-center gap-2 mt-1.5">
                          <div className="h-1.5 w-40 bg-gray-100 rounded-full overflow-hidden">
                            <div
                              className="h-full bg-gradient-to-r from-indigo-500 to-violet-500 rounded-full transition-all duration-700"
                              style={{ width: `${pct || 0}%` }}
                            />
                          </div>
                          <span className="text-xs text-gray-400 font-medium">
                            {pct != null ? `${pct}%` : 'Enrolled'}
                          </span>
                        </div>
                        {totalLevels > 0 && (
                          <div className="flex items-center gap-1 mt-1 text-xs text-gray-500">
                            <span className="font-medium">{completedLevels}/{totalLevels} levels</span>
                          </div>
                        )}
                      </div>
                      <Link
                        to={`/student/courses/${id}`}
                        className="inline-flex items-center gap-1.5 text-sm font-medium text-indigo-600 hover:text-indigo-800 shrink-0 transition-colors"
                      >
                        {enr.nextAction ? 'Continue' : 'View'} <ArrowRight className="h-4 w-4" />
                      </Link>
                    </li>
                  );
                })}
              </ul>
            )}
          </div>
        </div>

        {/* Upcoming assessment */}
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100">
            <h2 className="text-base font-semibold text-gray-900 flex items-center gap-2">
              <Clock className="h-4 w-4 text-indigo-600" />
              Upcoming
            </h2>
          </div>
          <div className="p-6">
            {upcomingAssessment ? (
              <div className="space-y-4">
                <div className="p-4 rounded-xl bg-gradient-to-br from-indigo-50 to-violet-50 border border-indigo-100">
                  <p className="text-sm font-semibold text-gray-900">
                    {upcomingAssessment.assessment?.title || 'Assessment'}
                  </p>
                  <p className="text-xs text-gray-500 mt-1">
                    {upcomingAssessment.slotDate
                      ? new Date(`${upcomingAssessment.slotDate}T00:00:00Z`).toLocaleDateString('en-US', { weekday: 'short', month: 'short', day: 'numeric', timeZone: 'Asia/Kolkata' })
                      : ''}
                    {upcomingAssessment.slotTime ? ` · ${upcomingAssessment.slotTime}` : ''}
                  </p>
                </div>
                <Link
                  to={`/student/assessment/${upcomingAssessment.assessment?.assessmentId}/guidelines`}
                  className={cn(buttonVariants({ variant: 'primary' }), 'w-full')}
                >
                  Start Assessment <ArrowRight className="h-4 w-4" />
                </Link>
              </div>
            ) : (
              <div className="text-center py-10">
                <Clock className="h-10 w-10 mx-auto text-gray-300 mb-3" />
                <p className="text-sm text-gray-500">No upcoming assessments.</p>
                <Link to="/student/my-courses" className="inline-flex items-center gap-1 mt-4 text-sm font-medium text-indigo-600 hover:text-indigo-800">
                  View My Courses <ArrowRight className="h-3.5 w-3.5" />
                </Link>
              </div>
            )}
            <div className="mt-5 pt-4 border-t border-gray-100">
              <Link to="/student/courses" className={cn(buttonVariants({ variant: 'outline' }), 'w-full')}>
                <BookOpen className="h-4 w-4" />
                Browse Courses
              </Link>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
