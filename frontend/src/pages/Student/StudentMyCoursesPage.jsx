import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  BookOpen, ChevronRight, Lock, CheckCircle2, Circle, PlayCircle,
  Award, BarChart3
} from 'lucide-react';
import api from '../../lib/axios';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import EmptyState from '../../components/ui/EmptyState';
import Button from '../../components/ui/Button';
import { cn } from '../../lib/utils';

const STATUS_ICONS = {
  COMPLETED: { icon: CheckCircle2, color: 'text-emerald-500', bg: 'bg-emerald-50' },
  IN_PROGRESS: { icon: PlayCircle, color: 'text-indigo-500', bg: 'bg-indigo-50' },
  AVAILABLE: { icon: Circle, color: 'text-blue-500', bg: 'bg-blue-50' },
  LOCKED: { icon: Lock, color: 'text-gray-400', bg: 'bg-gray-50' },
  FAILED: { icon: Lock, color: 'text-red-500', bg: 'bg-red-50' },
};

function LevelStatusIcon({ status }) {
  const config = STATUS_ICONS[status] || STATUS_ICONS.LOCKED;
  const Icon = config.icon;
  return (
    <div className={cn('h-8 w-8 rounded-lg flex items-center justify-center shrink-0', config.bg)}>
      <Icon className={cn('h-4 w-4', config.color)} />
    </div>
  );
}

function LevelCard({ level, courseId }) {
  const isLocked = level.levelStatus === 'LOCKED';
  const isCompleted = level.levelStatus === 'COMPLETED';
  const isCurrent = level.levelStatus === 'AVAILABLE' || level.levelStatus === 'IN_PROGRESS';

  return (
    <div className={cn(
      'flex items-center gap-4 p-4 rounded-xl border transition-all',
      isCurrent ? 'border-indigo-200 bg-indigo-50/50 shadow-sm' :
      isCompleted ? 'border-emerald-200 bg-emerald-50/30' :
      'border-gray-100 bg-gray-50/50'
    )}>
      <LevelStatusIcon status={level.levelStatus} />
      <div className="flex-1 min-w-0">
        <div className="flex items-center gap-2">
          <span className="text-xs font-semibold text-gray-500">Level {level.levelNumber}</span>
          {isCompleted && <span className="text-xs text-emerald-600 font-medium">✓ Completed</span>}
          {isCurrent && <span className="text-xs text-indigo-600 font-medium">● Current</span>}
        </div>
        <p className="text-sm font-medium text-gray-900 truncate">{level.title}</p>
        <div className="flex items-center gap-3 mt-1 text-xs text-gray-500">
          <span className={cn(
            level.learningStatus === 'COMPLETED' ? 'text-emerald-600' : 'text-gray-500'
          )}>
            Learning: {level.learningStatus === 'COMPLETED' ? '✓' : level.learningStatus === 'IN_PROGRESS' ? '●' : '○'}
          </span>
          <span className={cn(
            level.quizStatus === 'PASSED' ? 'text-emerald-600' : 'text-gray-500'
          )}>
            Quiz: {level.quizStatus === 'PASSED' ? '✓' : level.quizStatus === 'AVAILABLE' ? '→' : level.quizStatus === 'FAILED' ? '✕' : '○'}
          </span>
          <span className={cn(
            level.assessmentStatus === 'PASSED' ? 'text-emerald-600' : 'text-gray-500'
          )}>
            Assessment: {level.assessmentStatus === 'PASSED' ? '✓' : level.assessmentStatus === 'ELIGIBLE' ? '→' : level.assessmentStatus === 'FAILED' ? '✕' : '○'}
          </span>
        </div>
      </div>
      {!isLocked && level.nextAction && (
        <Link
          to={`/student/courses/${courseId}/levels/${level.levelId}`}
          className="shrink-0"
        >
          <Button variant={isCurrent ? 'primary' : 'secondary'} size="sm">
            {level.nextAction === 'CONTINUE_LEARNING' && 'Continue'}
            {level.nextAction === 'TAKE_QUIZ' && 'Take Quiz'}
            {level.nextAction === 'RETAKE_QUIZ' && 'Retake Quiz'}
            {level.nextAction === 'BOOK_ASSESSMENT' && 'Book'}
            {level.nextAction === 'VIEW_BOOKING' && 'View'}
            {level.nextAction === 'REQUEST_REATTEMPT' && 'Request'}
            {level.nextAction === 'BOOK_REATTEMPT' && 'Reattempt'}
            {level.nextAction === 'CONTINUE_TO_NEXT_LEVEL' && 'Continue'}
            {!['CONTINUE_LEARNING', 'TAKE_QUIZ', 'RETAKE_QUIZ', 'BOOK_ASSESSMENT', 'VIEW_BOOKING', 'REQUEST_REATTEMPT', 'BOOK_REATTEMPT', 'CONTINUE_TO_NEXT_LEVEL'].includes(level.nextAction) && 'View'}
          </Button>
        </Link>
      )}
    </div>
  );
}

export default function MyCoursesPage() {
  const { data: myCourses, isLoading } = useQuery({
    queryKey: ['my-courses'],
    queryFn: async () => {
      const res = await api.get('/student/my-courses');
      return res.data;
    },
  });

  if (isLoading) return <LoadingSpinner message="Loading your courses..." className="h-64" />;

  const courses = myCourses ?? [];

  return (
    <div className="animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow="Learning Workspace"
        icon={BookOpen}
        title="My Courses"
        subtitle="Your enrolled courses and level-wise progress."
      />

      {courses.length === 0 ? (
        <EmptyState
          icon={BookOpen}
          title="No courses enrolled"
          description="Explore available courses and enroll to start your learning journey."
          action={
            <Link to="/student/courses" className="mt-4 inline-flex items-center gap-2 text-indigo-600 hover:text-indigo-800 font-medium">
              Browse Courses <ChevronRight className="h-4 w-4" />
            </Link>
          }
        />
      ) : (
        <div className="space-y-6">
          {courses.map(course => (
            <div key={course.courseId} className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
              {/* Course Header */}
              <div className="px-6 py-5 border-b border-gray-100">
                <div className="flex items-start justify-between gap-4">
                  <div className="flex-1 min-w-0">
                    <h3 className="text-lg font-bold text-gray-900">{course.title}</h3>
                    {course.description && (
                      <p className="text-sm text-gray-500 mt-1 line-clamp-2">{course.description}</p>
                    )}
                    <div className="flex items-center gap-4 mt-3">
                      <div className="flex items-center gap-1.5 text-sm text-gray-600">
                        <BarChart3 className="h-4 w-4 text-indigo-500" />
                        <span className="font-semibold">{course.progressPercent || 0}%</span>
                        <span className="text-gray-400">Complete</span>
                      </div>
                      <div className="flex items-center gap-1.5 text-sm text-gray-600">
                        <Award className="h-4 w-4 text-emerald-500" />
                        <span>{course.completedLevels || 0}/{course.totalLevels || 0} Levels</span>
                      </div>
                      {course.currentLevelTitle && (
                        <div className="flex items-center gap-1.5 text-sm text-indigo-600">
                          <PlayCircle className="h-4 w-4" />
                          <span>Level {course.currentLevelNumber}: {course.currentLevelTitle}</span>
                        </div>
                      )}
                    </div>
                  </div>
                  <div className="shrink-0">
                    <div className="text-right">
                      <div className="text-2xl font-bold text-indigo-600">{course.progressPercent || 0}%</div>
                      <div className="text-xs text-gray-400 mt-0.5">Progress</div>
                    </div>
                  </div>
                </div>
                {/* Progress bar */}
                <div className="mt-4 h-2 bg-gray-100 rounded-full overflow-hidden">
                  <div
                    className="h-full bg-gradient-to-r from-indigo-500 to-violet-500 rounded-full transition-all duration-700"
                    style={{ width: `${course.progressPercent || 0}%` }}
                  />
                </div>
              </div>

              {/* Levels */}
              {course.levels && course.levels.length > 0 && (
                <div className="p-6">
                  <h4 className="text-sm font-semibold text-gray-700 mb-3">Level Progression</h4>
                  <div className="space-y-2">
                    {course.levels.map(level => (
                      <LevelCard key={level.levelId} level={level} courseId={course.courseId} />
                    ))}
                  </div>
                </div>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
