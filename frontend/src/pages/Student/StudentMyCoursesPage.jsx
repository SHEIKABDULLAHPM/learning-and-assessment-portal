import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  BookOpen, ChevronRight, Lock, CheckCircle2, Circle, PlayCircle,
  BarChart3, Layers, ArrowRight, HelpCircle, ClipboardCheck,
  Clock, ChevronDown, ChevronUp, MessageSquare, GraduationCap
} from 'lucide-react';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import EmptyState from '../../components/ui/EmptyState';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import PageHeader from '../../components/common/PageHeader';
import { cn } from '../../lib/utils';

const S = {
  COMPLETED:    { icon: CheckCircle2, color: 'text-emerald-500', bg: 'bg-emerald-50', badge: 'green', label: 'Completed' },
  IN_PROGRESS:  { icon: PlayCircle,   color: 'text-indigo-500', bg: 'bg-indigo-50', badge: 'indigo', label: 'In Progress' },
  AVAILABLE:    { icon: Circle,       color: 'text-blue-500',   bg: 'bg-blue-50',   badge: 'blue',   label: 'Available' },
  LOCKED:       { icon: Lock,         color: 'text-gray-400',   bg: 'bg-gray-50',   badge: 'gray',   label: 'Locked' },
  FAILED:       { icon: Lock,         color: 'text-red-500',    bg: 'bg-red-50',    badge: 'red',    label: 'Failed' },
};

function LevelRow({ lv, cid, idx, expanded, toggle }) {
  const st = S[lv.levelStatus] || S.LOCKED;
  const locked = lv.levelStatus === 'LOCKED';
  const current = lv.levelStatus === 'AVAILABLE' || lv.levelStatus === 'IN_PROGRESS';
  const done = lv.levelStatus === 'COMPLETED';

  const actionLabel = () => {
    const m = {
      CONTINUE_LEARNING: 'Continue Learning', TAKE_QUIZ: 'Take Quiz', RETAKE_QUIZ: 'Retake Quiz',
      BOOK_ASSESSMENT: 'Book Slot', VIEW_BOOKING: 'View Booking', REQUEST_REATTEMPT: 'Request Reattempt',
      BOOK_REATTEMPT: 'Book Reattempt', CONTINUE_TO_NEXT_LEVEL: 'Next Level',
    };
    return m[lv.nextAction] || 'View';
  };

  return (
    <div className={cn(
      'rounded-xl border overflow-hidden transition-all',
      current ? 'border-indigo-200 bg-white shadow-sm' : done ? 'border-emerald-200 bg-white' : 'border-gray-100 bg-gray-50/50'
    )}>
      <div className={cn('flex items-center gap-3 p-4 cursor-pointer', current && 'hover:bg-indigo-50/30')} onClick={toggle}>
        <div className={cn('h-10 w-10 rounded-xl flex items-center justify-center shrink-0 font-bold text-sm', st.bg, st.color)}>
          {idx + 1}
        </div>
        <div className="flex-1 min-w-0">
          <div className="flex items-center gap-2">
            <p className={cn('text-sm font-semibold', locked ? 'text-gray-500' : 'text-gray-900')}>{lv.title}</p>
            <Badge variant={st.badge} className="text-[10px]">{st.label}</Badge>
          </div>
          <div className="flex items-center gap-3 mt-1.5">
            <span className={cn('text-[11px] font-medium', lv.learningStatus === 'COMPLETED' ? 'text-emerald-600' : lv.learningStatus === 'IN_PROGRESS' ? 'text-indigo-600' : 'text-gray-400')}>
              Learning: {lv.learningStatus === 'COMPLETED' ? '✓' : lv.learningStatus === 'IN_PROGRESS' ? '●' : '○'}
            </span>
            <span className={cn('text-[11px] font-medium', lv.quizStatus === 'PASSED' ? 'text-emerald-600' : lv.quizStatus === 'FAILED' ? 'text-red-500' : lv.quizStatus === 'AVAILABLE' ? 'text-blue-600' : 'text-gray-400')}>
              Quiz: {lv.quizStatus === 'PASSED' ? '✓' : lv.quizStatus === 'FAILED' ? '✕' : lv.quizStatus === 'AVAILABLE' ? '→' : '○'}
            </span>
            <span className={cn('text-[11px] font-medium', lv.assessmentStatus === 'PASSED' ? 'text-emerald-600' : lv.assessmentStatus === 'FAILED' ? 'text-red-500' : (lv.assessmentStatus === 'ELIGIBLE' || lv.assessmentStatus === 'BOOKED') ? 'text-blue-600' : 'text-gray-400')}>
              Assessment: {lv.assessmentStatus === 'PASSED' ? '✓' : lv.assessmentStatus === 'FAILED' ? '✕' : (lv.assessmentStatus === 'ELIGIBLE' || lv.assessmentStatus === 'BOOKED') ? '→' : '○'}
            </span>
          </div>
        </div>
        <div className="flex items-center gap-2 shrink-0">
          {!locked && lv.nextAction ? (
            <Link to={`/student/courses/${cid}/levels/${lv.levelId}`} onClick={(e) => e.stopPropagation()}>
              <Button variant={current ? 'primary' : 'secondary'} size="sm">
                {actionLabel()} <ChevronRight className="h-3.5 w-3.5" />
              </Button>
            </Link>
          ) : locked ? <Lock className="h-4 w-4 text-gray-300" /> : null}
          <button className="p-1 rounded hover:bg-gray-100 text-gray-400">
            {expanded ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
          </button>
        </div>
      </div>

      {expanded && !locked && (
        <div className="px-4 pb-4 pt-0 border-t border-gray-100">
          <div className="grid grid-cols-3 gap-3 mt-3">
            <Link
              to={lv.learningStatus !== 'NOT_STARTED' ? `/student/courses/${cid}/levels/${lv.levelId}/learning` : '#'}
              className={cn('rounded-lg border p-3 text-center transition-all', lv.learningStatus === 'COMPLETED' ? 'border-emerald-200 bg-emerald-50/30' : lv.learningStatus === 'IN_PROGRESS' ? 'border-indigo-200 bg-indigo-50/30' : 'border-gray-100 bg-gray-50/30')}
            >
              <BookOpen className={cn('h-5 w-5 mx-auto mb-1', lv.learningStatus === 'COMPLETED' ? 'text-emerald-500' : lv.learningStatus === 'IN_PROGRESS' ? 'text-indigo-500' : 'text-gray-400')} />
              <p className="text-xs font-semibold text-gray-700">Learning</p>
              <p className="text-[10px] text-gray-400 mt-0.5">{lv.learningStatus === 'COMPLETED' ? 'Completed' : lv.learningStatus === 'IN_PROGRESS' ? 'In Progress' : 'Not Started'}</p>
            </Link>
            <div className={cn('rounded-lg border p-3 text-center', lv.quizStatus === 'PASSED' ? 'border-emerald-200 bg-emerald-50/30' : lv.quizStatus === 'FAILED' ? 'border-red-200 bg-red-50/30' : 'border-gray-100 bg-gray-50/30')}>
              <HelpCircle className={cn('h-5 w-5 mx-auto mb-1', lv.quizStatus === 'PASSED' ? 'text-emerald-500' : lv.quizStatus === 'FAILED' ? 'text-red-500' : 'text-gray-400')} />
              <p className="text-xs font-semibold text-gray-700">Quiz</p>
              <p className="text-[10px] text-gray-400 mt-0.5">{lv.quizStatus === 'PASSED' ? 'Passed' : lv.quizStatus === 'FAILED' ? 'Failed' : lv.quizStatus === 'AVAILABLE' ? 'Ready' : 'Pending'}</p>
            </div>
            <div className={cn('rounded-lg border p-3 text-center', lv.assessmentStatus === 'PASSED' ? 'border-emerald-200 bg-emerald-50/30' : lv.assessmentStatus === 'FAILED' ? 'border-red-200 bg-red-50/30' : 'border-gray-100 bg-gray-50/30')}>
              <ClipboardCheck className={cn('h-5 w-5 mx-auto mb-1', lv.assessmentStatus === 'PASSED' ? 'text-emerald-500' : lv.assessmentStatus === 'FAILED' ? 'text-red-500' : 'text-gray-400')} />
              <p className="text-xs font-semibold text-gray-700">Assessment</p>
              <p className="text-[10px] text-gray-400 mt-0.5">{lv.assessmentStatus === 'PASSED' ? 'Passed' : lv.assessmentStatus === 'FAILED' ? 'Failed' : lv.assessmentStatus === 'ELIGIBLE' ? 'Eligible' : lv.assessmentStatus === 'BOOKED' ? 'Booked' : 'Pending'}</p>
            </div>
          </div>
          {lv.assessmentStatus === 'BOOKED' && (
            <div className="mt-3 bg-amber-50 border border-amber-200 rounded-lg p-3 flex items-center gap-3">
              <Clock className="h-4 w-4 text-amber-500 shrink-0" />
              <div className="flex-1 min-w-0">
                <p className="text-xs font-medium text-amber-800">Booked Slot</p>
                <p className="text-[11px] text-amber-600">{lv.bookingInfo?.date || 'Booked'}{lv.bookingInfo?.time ? ` at ${lv.bookingInfo.time}` : ''}</p>
              </div>
              <Link to={`/student/courses/${cid}/levels/${lv.levelId}/assessment`} className="text-xs font-medium text-amber-700 hover:text-amber-900">View →</Link>
            </div>
          )}
          {lv.hasPendingReattemptRequest === true && (
            <div className="mt-3 bg-amber-50 border border-amber-200 rounded-lg p-3 flex items-center gap-3">
              <MessageSquare className="h-4 w-4 text-amber-500 shrink-0" />
              <div>
                <p className="text-xs font-medium text-amber-800">Reattempt Request Pending</p>
                <p className="text-[11px] text-amber-600">Awaiting instructor approval.</p>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}

export default function MyCoursesPage() {
  const [open, setOpen] = useState({});

  const { data: courses, isLoading, isError } = useQuery({
    queryKey: ['my-courses'],
    queryFn: () => api.get('/student/my-courses').then(r => r.data),
  });

  if (isLoading) return <LoadingSpinner message="Loading your courses..." className="h-64" />;
  if (isError) {
    return (
      <div>
        <PageHeader
          title="My Courses"
          subtitle="Your enrolled courses and level-wise progression."
          variant="hero"
          icon={GraduationCap}
        />
        <EmptyState icon={BookOpen} title="Unable to load courses" description="Please try again later." />
      </div>
    );
  }
  const list = courses ?? [];

  return (
    <div className="animate-fadeIn">
      <PageHeader
        title="My Courses"
        subtitle="Your enrolled courses and level-wise progression."
        variant="hero"
        icon={GraduationCap}
      />

      {list.length === 0 ? (
        <EmptyState
          icon={BookOpen}
          title="No courses enrolled"
          description="Explore available courses and enroll to start your learning journey."
          action={<Link to="/student/courses" className="mt-4 inline-flex items-center gap-2 text-indigo-600 hover:text-indigo-800 font-medium">Browse Courses <ArrowRight className="h-4 w-4" /></Link>}
        />
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-5">
          {list.map(c => {
            const pct = c.progressPercent || 0;
            const d = c.completedLevels || 0;
            const t = c.totalLevels || 0;

            return (
              <div key={c.courseId} className="group bg-white rounded-xl border border-gray-200 overflow-hidden hover:shadow-lg hover:shadow-gray-200/50 hover:-translate-y-0.5 transition-all duration-300">
                {/* Course Image */}
                <div className="relative h-[160px] bg-gradient-to-br from-indigo-50 via-violet-50 to-indigo-100 overflow-hidden">
                  {c.thumbnail ? (
                    <img
                      src={c.thumbnail}
                      alt={c.title}
                      className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-500"
                    />
                  ) : (
                    <div className="flex items-center justify-center h-full">
                      <GraduationCap className="h-12 w-12 text-indigo-200" />
                    </div>
                  )}
                  {/* Status badge */}
                  {pct > 0 && (
                    <div className="absolute top-3 right-3">
                      {pct === 100 ? (
                        <span className="inline-flex items-center gap-1 text-[10px] font-semibold text-emerald-700 bg-white/90 border border-emerald-100 px-2 py-0.5 rounded-full backdrop-blur-sm">
                          <CheckCircle2 className="h-3 w-3" /> Completed
                        </span>
                      ) : (
                        <span className="inline-flex items-center gap-1 text-[10px] font-semibold text-indigo-700 bg-white/90 border border-indigo-100 px-2 py-0.5 rounded-full backdrop-blur-sm">
                          <PlayCircle className="h-3 w-3" /> In Progress
                        </span>
                      )}
                    </div>
                  )}
                </div>

                {/* Course Content */}
                <div className="px-4 pt-3.5 pb-4">
                  <h3 className="text-[15px] font-semibold text-gray-900 line-clamp-1 group-hover:text-indigo-700 transition-colors">{c.title}</h3>
                  {c.description && (
                    <div className="mt-1 h-[32px]">
                      <p className="text-[11px] text-gray-500 line-clamp-2 leading-4">{c.description}</p>
                    </div>
                  )}

                  {/* Stats row */}
                  <div className="mt-2.5 flex items-center justify-between text-[11px] text-gray-500">
                    <span className="flex items-center gap-1.5">
                      <Layers className="h-3.5 w-3.5 text-indigo-500" />
                      {d}/{t} Levels
                    </span>
                    {c.currentLevelTitle && (
                      <span className="flex items-center gap-1 text-indigo-600 min-w-0">
                        <PlayCircle className="h-3.5 w-3.5 shrink-0" />
                        <span className="truncate">Lv {c.currentLevelNumber}</span>
                      </span>
                    )}
                  </div>

                  {/* Progress */}
                  <div className="mt-3">
                    <div className="flex items-center justify-between mb-1.5">
                      <span className="text-[11px] text-gray-500 font-medium">Progress</span>
                      <span className="text-xs font-bold text-indigo-600">{pct}%</span>
                    </div>
                    <div className="h-1.5 bg-gray-100 rounded-full overflow-hidden">
                      <div
                        className="h-full bg-gradient-to-r from-indigo-500 to-violet-500 rounded-full transition-all duration-700"
                        style={{ width: `${pct}%` }}
                      />
                    </div>
                  </div>

                  {/* Action */}
                  <Link
                    to={`/student/courses/${c.courseId}`}
                    className="mt-3 flex items-center justify-center gap-2 w-full px-4 py-2 rounded-lg text-[11px] font-semibold bg-indigo-50 text-indigo-700 hover:bg-indigo-100 transition-colors"
                  >
                    View Course <ChevronRight className="h-3.5 w-3.5" />
                  </Link>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Level Progression (for all enrolled courses) */}
      {list.length > 0 && (
        <div className="mt-10">
          <h2 className="text-lg font-semibold text-gray-900 mb-4 flex items-center gap-2">
            <BarChart3 className="h-5 w-5 text-indigo-600" /> Level Progression
          </h2>
          <div className="space-y-6">
            {list.map(c => {
              const levels = c.levels || [];
              if (levels.length === 0) return null;
              return (
                <div key={c.courseId}>
                  <h3 className="text-sm font-semibold text-gray-700 mb-3">{c.title}</h3>
                  <div className="space-y-2">
                    {levels.map((lv, i) => (
                      <LevelRow
                        key={lv.levelId}
                        lv={lv}
                        cid={c.courseId}
                        idx={i}
                        expanded={open[`${c.courseId}-${lv.levelId}`]}
                        toggle={() => setOpen(p => ({ ...p, [`${c.courseId}-${lv.levelId}`]: !p[`${c.courseId}-${lv.levelId}`] }))}
                      />
                    ))}
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}
