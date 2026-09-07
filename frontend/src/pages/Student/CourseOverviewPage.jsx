import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  BookOpen, ChevronRight, Lock, CheckCircle2, Circle, PlayCircle,
  ArrowRight, Layers, Tag, HelpCircle, ClipboardCheck, GraduationCap
} from 'lucide-react';
import api from '../../lib/axios';
import { toast } from 'react-hot-toast';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import EmptyState from '../../components/ui/EmptyState';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import { cn } from '../../lib/utils';

const STATUS = {
  COMPLETED: { icon: CheckCircle2, color: 'text-emerald-500', bg: 'bg-emerald-50', label: 'Completed', badge: 'green' },
  AVAILABLE: { icon: Circle, color: 'text-blue-500', bg: 'bg-blue-50', label: 'Available', badge: 'blue' },
  IN_PROGRESS: { icon: PlayCircle, color: 'text-indigo-500', bg: 'bg-indigo-50', label: 'In Progress', badge: 'indigo' },
  LOCKED: { icon: Lock, color: 'text-gray-400', bg: 'bg-gray-50', label: 'Locked', badge: 'gray' },
  FAILED: { icon: Lock, color: 'text-red-500', bg: 'bg-red-50', label: 'Failed', badge: 'red' },
};

export default function CourseOverviewPage() {
  const { courseId } = useParams();
  const qc = useQueryClient();

  const { data: dash, isLoading, isError } = useQuery({
    queryKey: ['course-levels', courseId],
    queryFn: () => api.get(`/student/courses/${courseId}/levels`).then(r => r.data),
  });

  const { data: enrollments = [] } = useQuery({
    queryKey: ['my-enrollments'],
    queryFn: () => api.get('/courses/my-enrollments').then(r => r.data),
  });

  const enrolled = Array.isArray(enrollments) && enrollments.some(e => (e.course?.courseId || e.courseId) === Number(courseId));

  const register = useMutation({
    mutationFn: () => api.post(`/courses/${courseId}/enroll`),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['available-courses'] });
      qc.invalidateQueries({ queryKey: ['my-courses'] });
      qc.invalidateQueries({ queryKey: ['my-enrollments'] });
      toast.success('Registered successfully!');
    },
    onError: (e) => toast.error(e.response?.data?.message || 'Registration failed'),
  });

  if (isLoading) return <LoadingSpinner message="Loading course details..." className="h-64" />;
  if (isError) return (
    <div className="p-8 text-center">
      <EmptyState icon={BookOpen} title="Unable to load course" description="Please try again later." />
    </div>
  );
  if (!dash) return <div className="p-8 text-center text-red-500">Course not found.</div>;

  const levels = dash.levels || [];
  const pct = dash.progressPercent || 0;
  const done = dash.completedLevels || 0;
  const total = dash.totalLevels || 0;

  return (
    <div className="animate-fadeIn">
      <Link to="/student/courses" className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 mb-4 transition-colors">
        <ArrowRight className="h-4 w-4 rotate-180 mr-1.5" /> Available Courses
      </Link>

      {/* Hero Card */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden mb-6">
        <div className="flex flex-col-reverse md:flex-row">
          {/* Course Info — Left Side */}
          <div className="flex-1 p-6">
            <div className="flex items-start justify-between gap-4">
              <div className="min-w-0 flex-1">
                <h1 className="text-xl font-bold text-gray-900">{dash.title || 'Course'}</h1>
                {dash.description && <p className="text-sm text-gray-500 mt-1.5 line-clamp-2">{dash.description}</p>}
                <div className="flex items-center gap-3 mt-3">
                  <span className="inline-flex items-center gap-1 text-xs text-gray-600">
                    <Layers className="h-3.5 w-3.5 text-gray-400" /> Levels: {total}
                  </span>
                  {dash.category && (
                    <span className="inline-flex items-center gap-1 text-xs text-gray-600">
                      <Tag className="h-3.5 w-3.5 text-gray-400" /> {dash.category}
                    </span>
                  )}
                </div>
              </div>
              {!enrolled ? (
                <Button variant="primary" onClick={() => register.mutate()} loading={register.isPending} className="shrink-0">
                  Register
                </Button>
              ) : (
                <Link to="/student/my-courses" className="shrink-0 inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium bg-emerald-50 text-emerald-700 hover:bg-emerald-100 transition-colors">
                  <CheckCircle2 className="h-4 w-4" /> Go to My Courses
                </Link>
              )}
            </div>
            {enrolled && (
              <div className="mt-5 pt-4 border-t border-gray-100">
                <div className="flex items-center justify-between mb-2">
                  <span className="text-sm font-medium text-gray-600">Overall Progress</span>
                  <span className="text-sm font-bold text-indigo-600">{pct}%</span>
                </div>
                <div className="h-2 bg-gray-100 rounded-full overflow-hidden">
                  <div className="h-full bg-gradient-to-r from-indigo-500 to-violet-500 rounded-full transition-all duration-700" style={{ width: `${pct}%` }} />
                </div>
                <p className="text-xs text-gray-500 mt-1.5">{done} of {total} levels completed</p>
              </div>
            )}
          </div>

          {/* Course Image — Right Side */}
          <div className="md:w-[290px] h-44 md:h-auto bg-gradient-to-br from-indigo-50 via-violet-50 to-indigo-100 shrink-0 overflow-hidden">
            {dash.thumbnail ? (
              <img
                src={dash.thumbnail}
                alt={dash.title}
                className="w-full h-full object-cover"
              />
            ) : (
              <div className="flex items-center justify-center h-full min-h-[174px]">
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
        <div className="space-y-3">
          {levels.map((lv, i) => {
            const s = STATUS[lv.levelStatus] || STATUS.LOCKED;
            const Icon = s.icon;
            const locked = lv.levelStatus === 'LOCKED';
            const current = lv.levelStatus === 'AVAILABLE' || lv.levelStatus === 'IN_PROGRESS';
            const completed = lv.levelStatus === 'COMPLETED';

            return (
              <div key={lv.levelId} className={cn(
                'bg-white rounded-xl border overflow-hidden transition-all',
                current ? 'border-indigo-200 shadow-sm' : completed ? 'border-emerald-200' : 'border-gray-100'
              )}>
                <div className="flex items-center gap-4 p-4">
                  <div className={cn('h-10 w-10 rounded-xl flex items-center justify-center shrink-0 font-bold text-sm', s.bg, s.color)}>
                    {i + 1}
                  </div>
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center gap-2">
                      <p className="text-sm font-semibold text-gray-900">{lv.title}</p>
                      <Badge variant={s.badge} className="text-[10px]">{s.label}</Badge>
                    </div>
                    <div className="flex items-center gap-3 mt-1.5 text-xs text-gray-500">
                      <span className={cn(lv.learningStatus === 'COMPLETED' ? 'text-emerald-600 font-medium' : '')}>
                        <BookOpen className="h-3 w-3 inline mr-1" />
                        Learning: {lv.learningStatus === 'COMPLETED' ? '✓ Done' : lv.learningStatus === 'IN_PROGRESS' ? '● In Progress' : '○ Pending'}
                      </span>
                      <span className={cn(lv.quizStatus === 'PASSED' ? 'text-emerald-600 font-medium' : '')}>
                        <HelpCircle className="h-3 w-3 inline mr-1" />
                        Quiz: {lv.quizStatus === 'PASSED' ? '✓ Passed' : lv.quizStatus === 'FAILED' ? '✕ Failed' : lv.quizStatus === 'AVAILABLE' ? '→ Ready' : '○ Pending'}
                      </span>
                      <span className={cn(lv.assessmentStatus === 'PASSED' ? 'text-emerald-600 font-medium' : '')}>
                        <ClipboardCheck className="h-3 w-3 inline mr-1" />
                        Assessment: {lv.assessmentStatus === 'PASSED' ? '✓ Passed' : lv.assessmentStatus === 'FAILED' ? '✕ Failed' : lv.assessmentStatus === 'ELIGIBLE' ? '→ Ready' : '○ Pending'}
                      </span>
                    </div>
                  </div>
                  {lv.attemptsUsed != null && lv.attemptsUsed > 0 && (
                    <span className="text-xs text-gray-400 font-medium shrink-0">Attempts: {lv.attemptsUsed}</span>
                  )}
                  {!locked && lv.nextAction ? (
                    <Link to={`/student/courses/${courseId}/levels/${lv.levelId}`} className="shrink-0">
                      <Button variant={current ? 'primary' : 'secondary'} size="sm">
                        {lv.nextAction === 'CONTINUE_LEARNING' && 'Continue'}
                        {lv.nextAction === 'TAKE_QUIZ' && 'Take Quiz'}
                        {lv.nextAction === 'RETAKE_QUIZ' && 'Retake Quiz'}
                        {lv.nextAction === 'BOOK_ASSESSMENT' && 'Book'}
                        {lv.nextAction === 'VIEW_BOOKING' && 'View'}
                        {lv.nextAction === 'REQUEST_REATTEMPT' && 'Request'}
                        {lv.nextAction === 'BOOK_REATTEMPT' && 'Reattempt'}
                        {lv.nextAction === 'CONTINUE_TO_NEXT_LEVEL' && 'Continue'}
                        {!['CONTINUE_LEARNING','TAKE_QUIZ','RETAKE_QUIZ','BOOK_ASSESSMENT','VIEW_BOOKING','REQUEST_REATTEMPT','BOOK_REATTEMPT','CONTINUE_TO_NEXT_LEVEL'].includes(lv.nextAction) && 'View'}
                        <ChevronRight className="h-3.5 w-3.5" />
                      </Button>
                    </Link>
                  ) : locked ? (
                    <div className="shrink-0 text-gray-400"><Lock className="h-5 w-5" /></div>
                  ) : null}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
