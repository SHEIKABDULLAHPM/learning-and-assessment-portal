import { useParams, Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  BookOpen, ChevronRight, Lock, CheckCircle2, Circle, PlayCircle,
  ArrowRight, BarChart3
} from 'lucide-react';
import api from '../../lib/axios';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import { cn } from '../../lib/utils';

const STATUS_CONFIG = {
  COMPLETED: { icon: CheckCircle2, color: 'text-emerald-500', bg: 'bg-emerald-50', label: 'Completed' },
  AVAILABLE: { icon: Circle, color: 'text-blue-500', bg: 'bg-blue-50', label: 'Available' },
  IN_PROGRESS: { icon: PlayCircle, color: 'text-indigo-500', bg: 'bg-indigo-50', label: 'In Progress' },
  LOCKED: { icon: Lock, color: 'text-gray-400', bg: 'bg-gray-50', label: 'Locked' },
  FAILED: { icon: Lock, color: 'text-red-500', bg: 'bg-red-50', label: 'Failed' },
};

export default function CourseOverviewPage() {
  const { courseId } = useParams();
  const { data: dashboard, isLoading } = useQuery({
    queryKey: ['course-levels', courseId],
    queryFn: async () => {
      const res = await api.get(`/student/courses/${courseId}/levels`);
      return res.data;
    },
  });

  if (isLoading) return <LoadingSpinner message="Loading course..." className="h-64" />;
  if (!dashboard) return <div className="p-8 text-center text-red-500">Course not found.</div>;

  const levels = dashboard.levels || [];
  const progressPercent = dashboard.progressPercent || 0;

  // Find the current level to redirect to
  const currentLevel = levels.find(l => l.levelStatus === 'AVAILABLE' || l.levelStatus === 'IN_PROGRESS');
  const nextLevel = currentLevel || levels.find(l => l.levelStatus !== 'COMPLETED' && l.levelStatus !== 'LOCKED');

  return (
    <div className="animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow="Course Overview"
        icon={BookOpen}
        title={dashboard.title || 'Course Overview'}
        subtitle={`${dashboard.completedLevels || 0}/${dashboard.totalLevels || 0} levels completed`}
        backTo="/student/my-courses"
        backLabel="My Courses"
        actions={
          nextLevel && (
            <Link
              to={`/student/courses/${courseId}/levels/${nextLevel.levelId}`}
              className="inline-flex items-center gap-2 text-sm font-semibold text-white bg-white/15 hover:bg-white/25 px-4 py-2.5 rounded-xl backdrop-blur-sm ring-1 ring-white/20 transition-all"
            >
              Continue Learning <ArrowRight className="h-4 w-4" />
            </Link>
          )
        }
      />

      {/* Progress */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6 mb-6">
        <div className="flex items-center justify-between mb-2">
          <span className="text-sm font-medium text-gray-700">Overall Progress</span>
          <span className="text-sm font-bold text-indigo-600">{progressPercent}%</span>
        </div>
        <div className="h-3 bg-gray-100 rounded-full overflow-hidden">
          <div
            className="h-full bg-gradient-to-r from-indigo-500 to-violet-500 rounded-full transition-all duration-700"
            style={{ width: `${progressPercent}%` }}
          />
        </div>
      </div>

      {/* Levels */}
      {levels.length === 0 ? (
        <div className="bg-white rounded-xl border border-gray-200 p-8 text-center">
          <BookOpen className="h-10 w-10 mx-auto text-gray-300 mb-3" />
          <p className="text-gray-500 font-medium">No levels configured for this course yet.</p>
        </div>
      ) : (
        <div className="space-y-3">
          {levels.map(level => {
            const config = STATUS_CONFIG[level.levelStatus] || STATUS_CONFIG.LOCKED;
            const Icon = config.icon;
            const isClickable = level.levelStatus !== 'LOCKED' && level.nextAction;

            return (
              <div
                key={level.levelId}
                className={cn(
                  'flex items-center gap-4 p-5 rounded-xl border transition-all',
                  level.levelStatus === 'AVAILABLE' || level.levelStatus === 'IN_PROGRESS'
                    ? 'border-indigo-200 bg-indigo-50/30 shadow-sm'
                    : level.levelStatus === 'COMPLETED'
                    ? 'border-emerald-200 bg-emerald-50/30'
                    : 'border-gray-100 bg-white'
                )}
              >
                <div className={cn('h-10 w-10 rounded-xl flex items-center justify-center shrink-0', config.bg)}>
                  <Icon className={cn('h-5 w-5', config.color)} />
                </div>
                <div className="flex-1 min-w-0">
                  <div className="flex items-center gap-2">
                    <span className="text-xs font-semibold text-gray-500">Level {level.levelNumber}</span>
                    <span className={cn('text-xs font-medium', config.color)}>{config.label}</span>
                  </div>
                  <p className="text-sm font-medium text-gray-900">{level.title}</p>
                  <div className="flex items-center gap-3 mt-1.5 text-xs text-gray-500">
                    <span className={level.learningStatus === 'COMPLETED' ? 'text-emerald-600 font-medium' : ''}>
                      Learning: {level.learningStatus === 'COMPLETED' ? '✓' : '○'}
                    </span>
                    <span className={level.quizStatus === 'PASSED' ? 'text-emerald-600 font-medium' : ''}>
                      Quiz: {level.quizStatus === 'PASSED' ? '✓' : level.quizStatus === 'FAILED' ? '✕' : '○'}
                    </span>
                    <span className={level.assessmentStatus === 'PASSED' ? 'text-emerald-600 font-medium' : ''}>
                      Assessment: {level.assessmentStatus === 'PASSED' ? '✓' : level.assessmentStatus === 'FAILED' ? '✕' : '○'}
                    </span>
                  </div>
                </div>
                {isClickable && (
                  <Link
                    to={`/student/courses/${courseId}/levels/${level.levelId}`}
                    className="shrink-0"
                  >
                    <button className={cn(
                      'inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg transition-colors',
                      level.levelStatus === 'AVAILABLE' || level.levelStatus === 'IN_PROGRESS'
                        ? 'bg-indigo-600 text-white hover:bg-indigo-700'
                        : 'bg-gray-100 text-gray-600 hover:bg-gray-200'
                    )}>
                      {level.nextAction === 'CONTINUE_LEARNING' && 'Continue'}
                      {level.nextAction === 'TAKE_QUIZ' && 'Take Quiz'}
                      {level.nextAction === 'BOOK_ASSESSMENT' && 'Book'}
                      {level.nextAction === 'VIEW_BOOKING' && 'View'}
                      {level.nextAction === 'REQUEST_REATTEMPT' && 'Request'}
                      {level.nextAction === 'BOOK_REATTEMPT' && 'Reattempt'}
                      {level.nextAction === 'CONTINUE_TO_NEXT_LEVEL' && 'Review'}
                      <ChevronRight className="h-3.5 w-3.5" />
                    </button>
                  </Link>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
