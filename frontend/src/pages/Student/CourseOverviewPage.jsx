import { useParams, Link, useLocation } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  BookOpen, ChevronRight, Lock, CheckCircle2, Circle, PlayCircle,
  ArrowRight, Layers, Tag, HelpCircle, ClipboardCheck, GraduationCap, Award
} from 'lucide-react';
import api from '../../lib/axios';
import { toast } from 'react-hot-toast';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import EmptyState from '../../components/ui/EmptyState';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import { cn } from '../../lib/utils';
import { getCourseThumbnail } from '../../lib/courseImages';

const STATUS = {
  COMPLETED: { icon: CheckCircle2, color: 'text-emerald-500', bg: 'bg-emerald-50', label: 'Completed', badge: 'green' },
  AVAILABLE: { icon: Circle, color: 'text-blue-500', bg: 'bg-blue-50', label: 'Available', badge: 'blue' },
  IN_PROGRESS: { icon: PlayCircle, color: 'text-indigo-500', bg: 'bg-indigo-50', label: 'In Progress', badge: 'indigo' },
  LOCKED: { icon: Lock, color: 'text-gray-400', bg: 'bg-gray-50', label: 'Locked', badge: 'gray' },
  FAILED: { icon: Lock, color: 'text-red-500', bg: 'bg-red-50', label: 'Failed', badge: 'red' },
};

export default function CourseOverviewPage() {
  const { courseId } = useParams();
  const location = useLocation();
  const isMyCourses = location.pathname.includes('/my-courses');
  const backPath = isMyCourses ? '/student/my-courses' : '/student/courses';
  const backLabel = isMyCourses ? 'My Courses' : 'Available Courses';
  const qc = useQueryClient();

  const { data: dash, isLoading, isError } = useQuery({
    queryKey: ['course-levels', courseId],
    queryFn: () => api.get(`/student/courses/${courseId}/levels`).then(r => r.data),
  });

  const { data: enrollments = [] } = useQuery({
    queryKey: ['my-enrollments'],
    queryFn: () => api.get('/courses/my-enrollments').then(r => r.data),
  });

  const enrolled = dash?.isEnrolled ?? (Array.isArray(enrollments) && enrollments.some(e =>
    String(e.course?.encryptedId || e.course?.courseId || e.courseId) === String(courseId) ||
    (e.course?.courseId != null && String(e.course.courseId) === String(courseId))
  ));

  const register = useMutation({
    mutationFn: () => api.post(`/courses/${courseId}/enroll`),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['available-courses'] });
      qc.invalidateQueries({ queryKey: ['my-courses'] });
      qc.invalidateQueries({ queryKey: ['my-enrollments'] });
      qc.invalidateQueries({ queryKey: ['course-levels', courseId] });
      toast.success('Registered successfully!');
    },
    onError: (e) => toast.error(e.response?.data?.message || 'Registration failed'),
  });

  if (isLoading) return <LoadingSpinner message="Loading course details..." className="h-64" />;
  if (isError) return (
    <div className="p-8 text-center">
      <EmptyState
        icon={BookOpen}
        title="Unable to load course"
        description="Something went wrong while loading this course."
        action={
          <button
            type="button"
            onClick={() => qc.refetchQueries({ queryKey: ['course-levels', courseId] })}
            className="px-4 py-2 rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white text-sm font-semibold shadow-sm transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/40"
          >
            Try again
          </button>
        }
      />
    </div>
  );
  if (!dash) return <div className="p-8 text-center text-red-500">Course not found.</div>;

  const levels = dash.levels || [];
  const total = dash.totalLevels || 0;

  return (
    <div className="animate-fadeIn">
      <Link to={backPath} className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 mb-4 transition-colors">
        <ArrowRight className="h-4 w-4 rotate-180 mr-1.5" /> Back to {backLabel}
      </Link>

      {/* Hero Card - Styled to match reference portal design */}
      <div className="bg-white rounded-2xl border border-gray-100/90 shadow-sm p-6 sm:p-7 mb-6">
        <div className="flex flex-col-reverse sm:flex-row items-start sm:items-center justify-between gap-6">
          {/* Course Info — Left Side */}
          <div className="flex-1 min-w-0 flex flex-col justify-between self-stretch">
            <div>
              <h1 className="text-xl sm:text-2xl font-bold text-gray-900 tracking-tight truncate">
                {dash.title || 'Course'}
              </h1>
              <p className="text-sm text-gray-400 font-medium mt-1 line-clamp-2">
                {dash.description || dash.title || 'Course Description'}
              </p>
            </div>

            {/* Bottom metadata matching reference: [icon] Levels: 2    [icon] Beginner */}
            <div className="flex items-center gap-6 mt-6 sm:mt-10">
              <span className="inline-flex items-center gap-2 text-sm font-semibold text-gray-800">
                <BookOpen className="h-4 w-4 text-gray-400 shrink-0" />
                Levels: {total}
              </span>
              <span className="inline-flex items-center gap-2 text-sm font-semibold text-gray-800">
                <Award className="h-4 w-4 text-gray-400 shrink-0" />
                {dash.category || 'Beginner'}
              </span>
            </div>
          </div>

          {/* Course Thumbnail Image — Right Side with rounded container inside card */}
          <div className="w-full sm:w-[380px] md:w-[420px] h-[165px] sm:h-[185px] rounded-2xl overflow-hidden shrink-0 shadow-xs border border-gray-100 bg-slate-900 relative">
            {getCourseThumbnail(dash) ? (
              <img
                src={getCourseThumbnail(dash)}
                alt={dash.title}
                onError={(e) => {
                  e.currentTarget.onerror = null;
                  e.currentTarget.src = '/courses/backend-architecture.svg';
                }}
                className="w-full h-full object-cover"
              />
            ) : (
              <div className="flex items-center justify-center h-full w-full bg-gradient-to-br from-indigo-50 via-violet-50 to-indigo-100">
                <GraduationCap className="h-16 w-16 text-indigo-200" />
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Levels */}
      <div className="mb-4">
        <h2 className="text-lg font-semibold text-gray-900 flex items-center gap-2">
          <Layers className="h-5 w-5 text-indigo-600" /> Course Contents
        </h2>
        <p className="text-sm text-gray-500 mt-0.5">
          {enrolled ? 'Complete each level to progress through the course.' : 'Register to start learning.'}
        </p>
      </div>

      {levels.length === 0 ? (
        <div className="bg-white rounded-xl border border-gray-200 p-8 text-center">
          <BookOpen className="h-10 w-10 mx-auto text-gray-300 mb-3" />
          <p className="text-gray-500 font-medium">No levels configured yet.</p>
        </div>
      ) : (
        <div className="space-y-6">
          {levels.map((lv, i) => {
            const isFirstLevel = i === 0;
            const prevLevel = i > 0 ? levels[i - 1] : null;
            const isPrevCompleted = isFirstLevel || prevLevel?.levelStatus === 'COMPLETED';
            const locked = !isPrevCompleted;
            const completed = isPrevCompleted && lv.levelStatus === 'COMPLETED';
            const inProgress = isPrevCompleted && lv.levelStatus === 'IN_PROGRESS';
            const isAvailable = isPrevCompleted && !completed && !inProgress;
            const current = inProgress || (isAvailable && enrolled && isFirstLevel);

            // Try to parse concepts if available
            let conceptsList = [];
            if (lv.concepts) {
              try {
                conceptsList = JSON.parse(lv.concepts);
              } catch {
                conceptsList = lv.concepts.split(',').map(c => c.trim()).filter(Boolean);
              }
            }

            return (
              <div key={lv.levelId} className="bg-white rounded-2xl p-6 transition-all border border-gray-100 shadow-sm hover:shadow-md">

                {/* Header Section */}
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 mb-6">
                  <div className="flex items-center gap-4">
                    <div className="h-10 w-10 rounded-full bg-indigo-500 text-white flex items-center justify-center font-bold text-sm shrink-0">
                      {i + 1}
                    </div>
                    <h3 className="text-base font-semibold text-gray-900">{lv.title}</h3>
                  </div>

                  <div className="flex flex-wrap items-center gap-2 pl-14 sm:pl-0">
                    {enrolled && (
                      <span className="px-3 py-1 rounded-full text-xs font-medium bg-indigo-50 text-indigo-500 border border-indigo-100">
                        Attempts: {lv.totalAttemptCount ?? lv.attemptCount ?? lv.attemptsUsed ?? 0}
                      </span>
                    )}
                    {locked ? (
                      <span className="p-1.5 text-gray-400 flex items-center justify-center" title="Locked">
                        <Lock className="h-5 w-5" />
                      </span>
                    ) : (
                      <span className={cn("px-3 py-1 rounded-full text-xs font-medium",
                        completed ? "bg-emerald-100 text-emerald-700" :
                        current ? "bg-blue-50 text-blue-600" :
                        "bg-indigo-50 text-indigo-600"
                      )}>
                        {completed ? 'Completed' : current ? 'Ongoing' : 'Available'}
                      </span>
                    )}
                  </div>
                </div>

                {/* Body Section */}
                <div className="flex flex-col md:flex-row gap-8 pl-0 sm:pl-14">

                  {/* Left Column: Concepts or default sub-items */}
                  <div className="flex-1 space-y-2.5">
                    {conceptsList.length > 0 ? (
                      conceptsList.map((concept, idx) => {
                        return (
                          <div key={idx} className="bg-gray-50/80 rounded-lg px-4 py-3 text-sm text-gray-700 flex justify-between items-center">
                            <span className="flex items-center gap-2">
                              <BookOpen className="h-4 w-4 text-gray-400" />
                              {idx + 1}. {concept}
                            </span>
                          </div>
                        );
                      })
                    ) : (
                      <div className="bg-gray-50/80 rounded-lg px-4 py-3 text-sm text-gray-500 italic flex items-center justify-center h-full min-h-[44px]">
                        No concepts added yet.
                      </div>
                    )}
                  </div>

                  {/* Right Column: Details & Action */}
                  <div className="md:w-64 shrink-0 flex flex-col justify-between gap-4">
                    <div className="space-y-4">
                      <div>
                        <p className="text-xs font-semibold text-gray-900 mb-0.5">Assessment Type</p>
                        <p className="text-xs text-gray-500">
                          Programming / MCQ
                        </p>
                      </div>
                      {enrolled && (
                        <div>
                          <p className="text-xs font-semibold text-gray-900 mb-0.5">Attempt Count</p>
                          <p className="text-xs text-gray-500 font-medium">
                            {lv.totalAttemptCount ?? lv.attemptCount ?? lv.attemptsUsed ?? 0}
                          </p>
                        </div>
                      )}
                    </div>

                    {/* Actions: No locked button shown for locked levels; sequential register/view buttons */}
                    {!locked && (
                      <div className="mt-auto pt-4">
                        {!enrolled ? (
                          // Unenrolled student on Level 1
                          <Button
                            variant="primary"
                            onClick={() => register.mutate()}
                            loading={register.isPending}
                            className="w-full justify-center bg-indigo-600 hover:bg-indigo-700 shadow-sm"
                          >
                            Register
                          </Button>
                        ) : isAvailable && !isFirstLevel ? (
                          // Student completed previous level -> Register button enabled for this level
                          <Link
                            to={`/student/my-courses/${courseId}/learn`}
                            className="block"
                          >
                            <Button
                              variant="primary"
                              className="w-full justify-center bg-indigo-600 hover:bg-indigo-700 shadow-sm"
                            >
                              Register
                            </Button>
                          </Link>
                        ) : (
                          // Ongoing/completed levels
                          <Link to={`/student/my-courses/${courseId}/learn`} className="block">
                            <Button
                              variant="primary"
                              className="w-full justify-center bg-indigo-600 hover:bg-indigo-700 shadow-sm"
                            >
                              View Course
                            </Button>
                          </Link>
                        )}
                      </div>
                    )}
                  </div>

                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
