import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router-dom';
import {
  BookOpen, ChevronRight, Lock, CheckCircle2, Circle, PlayCircle,
  BarChart3, Layers, ArrowRight, HelpCircle, ClipboardCheck,
  Clock, ChevronDown, ChevronUp, GraduationCap, Calendar
} from 'lucide-react';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import EmptyState from '../../components/ui/EmptyState';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import { cn, getCompletedLessonsKey } from '../../lib/utils';
import { getCourseThumbnail } from '../../lib/courseImages';
import { useAuth } from '../../hooks/useAuth';
import AssessmentBookingModal from '../../components/student/AssessmentBookingModal';

const S = {
  COMPLETED:    { icon: CheckCircle2, color: 'text-emerald-500', bg: 'bg-emerald-50', badge: 'green', label: 'Completed' },
  IN_PROGRESS:  { icon: PlayCircle,   color: 'text-indigo-500', bg: 'bg-indigo-50', badge: 'indigo', label: 'In Progress' },
  AVAILABLE:    { icon: Circle,       color: 'text-blue-500',   bg: 'bg-blue-50',   badge: 'blue',   label: 'Available' },
  LOCKED:       { icon: Lock,         color: 'text-gray-400',   bg: 'bg-gray-50',   badge: 'gray',   label: 'Locked' },
  FAILED:       { icon: Lock,         color: 'text-red-500',    bg: 'bg-red-50',    badge: 'red',    label: 'Failed' },
};

function LevelRow({ lv, cid, idx, expanded, toggle, onViewBooking }) {
  const st = S[lv.levelStatus] || S.LOCKED;
  const locked = lv.levelStatus === 'LOCKED';
  const current = lv.levelStatus === 'AVAILABLE' || lv.levelStatus === 'IN_PROGRESS';
  const done = lv.levelStatus === 'COMPLETED';

  const actionLabel = () => {
    const m = {
      CONTINUE_LEARNING: 'Continue Learning', TAKE_QUIZ: 'Take Quiz', RETAKE_QUIZ: 'Retake Quiz',
      BOOK_ASSESSMENT: 'Book Slot', VIEW_BOOKING: 'View Booking',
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
              Quiz: {!lv.hasQuiz ? '—' : lv.quizStatus === 'PASSED' ? '✓' : lv.quizStatus === 'FAILED' ? '✕' : lv.quizStatus === 'AVAILABLE' ? '→' : '○'}
            </span>
            <span className={cn('text-[11px] font-medium', lv.assessmentStatus === 'PASSED' ? 'text-emerald-600' : lv.assessmentStatus === 'FAILED' ? 'text-red-500' : (lv.assessmentStatus === 'ELIGIBLE' || lv.assessmentStatus === 'BOOKED') ? 'text-blue-600' : 'text-gray-400')}>
              Assessment: {lv.assessmentStatus === 'PASSED' ? '✓' : lv.assessmentStatus === 'FAILED' ? '✕' : (lv.assessmentStatus === 'ELIGIBLE' || lv.assessmentStatus === 'BOOKED') ? '→' : '○'}
            </span>
          </div>
        </div>
        <div className="flex items-center gap-2 shrink-0">
          {!locked ? (
            <Link to={`/student/my-courses/${cid}/learn`} onClick={(e) => e.stopPropagation()}>
              <Button variant={current ? 'primary' : 'secondary'} size="sm">
                Continue Learning <ChevronRight className="h-3.5 w-3.5" />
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
              to={`/student/my-courses/${cid}/learn`}
              className={cn('rounded-lg border p-3 text-center transition-all cursor-pointer hover:border-indigo-300', lv.learningStatus === 'COMPLETED' ? 'border-emerald-200 bg-emerald-50/30' : lv.learningStatus === 'IN_PROGRESS' ? 'border-indigo-200 bg-indigo-50/30' : 'border-gray-100 bg-gray-50/30')}
            >
              <BookOpen className={cn('h-5 w-5 mx-auto mb-1', lv.learningStatus === 'COMPLETED' ? 'text-emerald-500' : lv.learningStatus === 'IN_PROGRESS' ? 'text-indigo-500' : 'text-gray-400')} />
              <p className="text-xs font-semibold text-gray-700">Learning</p>
              <p className="text-[10px] text-gray-400 mt-0.5">{lv.learningStatus === 'COMPLETED' ? 'Completed' : lv.learningStatus === 'IN_PROGRESS' ? 'In Progress' : 'Not Started'}</p>
            </Link>
            {lv.hasQuiz && (lv.quizStatus === 'AVAILABLE' || lv.quizStatus === 'IN_PROGRESS' || lv.quizStatus === 'FAILED') ? (
              <Link
                to={`/student/my-courses/${cid}/levels/${lv.levelId}/quiz`}
                className={cn('rounded-lg border p-3 text-center transition-all cursor-pointer hover:border-indigo-300', lv.quizStatus === 'FAILED' ? 'border-red-200 bg-red-50/30' : 'border-indigo-200 bg-indigo-50/30')}
              >
                <HelpCircle className={cn('h-5 w-5 mx-auto mb-1', lv.quizStatus === 'FAILED' ? 'text-red-500' : 'text-indigo-500')} />
                <p className="text-xs font-semibold text-gray-700">Quiz</p>
                <p className="text-[10px] text-gray-400 mt-0.5">{lv.quizStatus === 'FAILED' ? 'Retake' : lv.quizStatus === 'IN_PROGRESS' ? 'Continue' : 'Ready'}</p>
              </Link>
            ) : (
              <div className={cn('rounded-lg border p-3 text-center', lv.quizStatus === 'PASSED' ? 'border-emerald-200 bg-emerald-50/30' : 'border-gray-100 bg-gray-50/30')}>
                <HelpCircle className={cn('h-5 w-5 mx-auto mb-1', lv.quizStatus === 'PASSED' ? 'text-emerald-500' : 'text-gray-400')} />
                <p className="text-xs font-semibold text-gray-700">Quiz</p>
                <p className="text-[10px] text-gray-400 mt-0.5">{lv.quizStatus === 'PASSED' ? 'Passed' : !lv.hasQuiz ? 'No Quiz' : 'Locked'}</p>
              </div>
            )}
            <div className={cn('rounded-lg border p-3 text-center', lv.assessmentStatus === 'PASSED' ? 'border-emerald-200 bg-emerald-50/30' : lv.assessmentStatus === 'FAILED' ? 'border-red-200 bg-red-50/30' : 'border-gray-100 bg-gray-50/30')}>
              <ClipboardCheck className={cn('h-5 w-5 mx-auto mb-1', lv.assessmentStatus === 'PASSED' ? 'text-emerald-500' : lv.assessmentStatus === 'FAILED' ? 'text-red-500' : 'text-gray-400')} />
              <p className="text-xs font-semibold text-gray-700">Assessment</p>
              <p className="text-[10px] text-gray-400 mt-0.5">{lv.assessmentStatus === 'PASSED' ? 'Passed' : lv.assessmentStatus === 'FAILED' ? 'Failed' : lv.assessmentStatus === 'ELIGIBLE' ? 'Eligible' : lv.assessmentStatus === 'BOOKED' ? 'Booked' : 'Pending'}</p>
            </div>
          </div>
          {lv.assessmentStatus === 'BOOKED' && (
            <div
              className="mt-3 bg-amber-50 border border-amber-200 rounded-lg p-3 flex items-center gap-3 cursor-pointer hover:bg-amber-100/60 transition-colors"
              onClick={(e) => {
                e.stopPropagation();
                if (onViewBooking) onViewBooking({ courseId: cid, levelId: lv.levelId });
              }}
            >
              <Clock className="h-4 w-4 text-amber-500 shrink-0" />
              <div className="flex-1 min-w-0">
                <p className="text-xs font-medium text-amber-800">Booked Slot</p>
                <p className="text-[11px] text-amber-600">{lv.bookingInfo?.date || 'Booked'}{lv.bookingInfo?.time ? ` at ${lv.bookingInfo.time}` : ''}</p>
              </div>
              <button
                type="button"
                className="text-xs font-medium text-amber-700 hover:text-amber-900 cursor-pointer"
                onClick={(e) => {
                  e.stopPropagation();
                  if (onViewBooking) onViewBooking({ courseId: cid, levelId: lv.levelId });
                }}
              >
                View →
              </button>
            </div>
          )}
        </div>
      )}
    </div>
  );
}

function formatRegisteredCourseTitle(course, targetLevel) {
  const levelNum = targetLevel?.levelNumber || course?.currentLevelNumber || 1;
  const rawLevelTitle = targetLevel?.title || '';
  const courseTitle = course?.title || 'Course';

  // 1. If rawLevelTitle matches "Level 1 - Java Programming" -> "Java Programming Level 1"
  const prefixMatch = rawLevelTitle.match(/^Level\s*(\d+)\s*[-:]\s*(.*)$/i);
  if (prefixMatch) {
    const num = prefixMatch[1];
    const name = prefixMatch[2].trim() || courseTitle;
    return `${name} Level ${num}`;
  }

  // 2. If rawLevelTitle matches "Java Programming - Level 1" -> "Java Programming Level 1"
  const suffixMatch = rawLevelTitle.match(/^(.*)\s*[-:]\s*Level\s*(\d+)$/i);
  if (suffixMatch) {
    const name = suffixMatch[1].trim() || courseTitle;
    const num = suffixMatch[2];
    return `${name} Level ${num}`;
  }

  // 3. If rawLevelTitle already contains Level X
  if (/Level\s*\d+/i.test(rawLevelTitle)) {
    return rawLevelTitle;
  }

  // 4. If courseTitle already contains Level X
  if (/Level\s*\d+/i.test(courseTitle)) {
    return courseTitle;
  }

  // 5. Default standard format: "[Course Title] Level [Number]"
  return `${courseTitle} Level ${levelNum}`;
}

export default function MyCoursesPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { user } = useAuth();
  const userId = user?.userId;
  const [bookingModalState, setBookingModalState] = useState(null);

  const { data: courses, isLoading, isError } = useQuery({
    queryKey: ['my-courses'],
    queryFn: () => api.get('/student/my-courses').then(r => r.data),
  });

  // Fetch real-time learning phase progress for enrolled courses
  const { data: learningProgressMap = {} } = useQuery({
    queryKey: ['my-courses-learning-progress', (courses || []).map(c => c.courseId).join(','), userId],
    queryFn: async () => {
      if (!courses || courses.length === 0) return {};
      const results = {};
      await Promise.all(
        courses.map(async (c) => {
          try {
            const [modsRes, progRes] = await Promise.all([
              api.get(`/courses/${c.courseId}/modules`),
              api.get(`/courses/${c.courseId}/lesson-progress`),
            ]);

            // Combine backend progress with local cache
            let localCompleted = [];
            try {
              if (userId) {
                const raw = localStorage.getItem(getCompletedLessonsKey(c.courseId, userId));
                if (raw) {
                  const parsed = JSON.parse(raw);
                  if (Array.isArray(parsed)) localCompleted.push(...parsed);
                }
              }
              for (let i = 0; i < localStorage.length; i++) {
                const k = localStorage.key(i);
                if (k && k.includes('completedLessons') && (k.endsWith(`-${c.courseId}`) || k.endsWith(`_${c.courseId}`))) {
                  const raw = localStorage.getItem(k);
                  if (raw) {
                    const parsed = JSON.parse(raw);
                    if (Array.isArray(parsed)) localCompleted.push(...parsed);
                  }
                }
              }
            } catch {}

            const completedSet = new Set([...(progRes.data || []), ...localCompleted]);
            const modules = modsRes.data || [];
            let totalLessons = 0;
            let completedLessons = 0;
            let totalModules = modules.length;
            let completedModules = 0;

            modules.forEach((m) => {
              const mLessons = m.lessons || [];
              totalLessons += mLessons.length;
              const doneInMod = mLessons.filter((l) => completedSet.has(l.lessonId)).length;
              completedLessons += doneInMod;
              if ((mLessons.length > 0 && doneInMod === mLessons.length) || completedSet.has(m.moduleId)) {
                completedModules++;
              }
            });

            let percent = 0;
            if (totalLessons > 0) {
              percent = Math.round((completedLessons / totalLessons) * 100);
            } else if (totalModules > 0) {
              percent = Math.round((completedModules / totalModules) * 100);
            }
            if (totalModules > 0 && completedLessons > 0) {
              const byModCount = Math.round((completedLessons / totalModules) * 100);
              if (byModCount > percent) {
                percent = byModCount;
              }
            }
            results[c.courseId] = Math.min(100, Math.max(0, percent));
          } catch {
            results[c.courseId] = 0;
          }
        })
      );
      return results;
    },
    enabled: !!courses && courses.length > 0,
  });

  if (isLoading) return <LoadingSpinner message="Loading your courses..." className="h-64" />;
  if (isError) {
    return (
      <div>
        <div className="mb-6">
          <h1 className="text-2xl font-bold text-gray-900">My Courses</h1>
          <p className="text-sm text-gray-500 mt-1">Your enrolled courses and progression.</p>
        </div>
        <EmptyState icon={BookOpen} title="Unable to load courses" description="Please try again later." />
      </div>
    );
  }
  const list = courses ?? [];

  return (
    <div className="animate-fadeIn">
      {/* Header */}
      <div className="mb-6">
        <h1 className="text-2xl font-bold text-gray-900">My Courses</h1>
        <p className="text-sm text-gray-500 mt-1">
          Showing {list.length} of {list.length} courses
        </p>
      </div>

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
            const levels = c.levels || [];
            const targetLevel = levels.find(l => l.levelStatus === 'IN_PROGRESS' || l.levelStatus === 'AVAILABLE' || l.levelStatus === 'FAILED') || levels[0] || { levelId: 1 };
            const displayTitle = formatRegisteredCourseTitle(c, targetLevel);
            const thumbnail = getCourseThumbnail(c);
            const isCompletedLevel = targetLevel.levelStatus === 'COMPLETED';
            const rawLearn = learningProgressMap[c.courseId] ?? 0;
            const learnPercent = isCompletedLevel
              ? 100
              : (rawLearn > 0 ? rawLearn : (targetLevel.learningStatus === 'COMPLETED' ? 100 : 0));

            // RULE: "IF THE STUDENT ONLY COMPLETES THE ALL LEARNING MODULE THEN ONLY THEY ABLE TO ATTEND THE QUIZ"
            const isLearnComplete = isCompletedLevel || learnPercent >= 100 || targetLevel.learningStatus === 'COMPLETED';

            // RULE: "if the student completes the quiz then only green line should show"
            const isQuizComplete = isLearnComplete && (targetLevel.quizStatus === 'PASSED' || isCompletedLevel);

            // RULE: "AFTER THAT THEYRE ELIGIBLE TO BOOK THE ASSESSMENT" & "if the eligible to book the assessment then only green line should shows"
            const isEligible = isQuizComplete && (
              targetLevel.assessmentStatus === 'ELIGIBLE' ||
              targetLevel.assessmentStatus === 'BOOKED' ||
              targetLevel.assessmentStatus === 'PASSED' ||
              isCompletedLevel
            );

            // Accurate progress badge (e.g. 67% when 2/3 module videos complete)
            const badgePercent = isCompletedLevel ? 100 : learnPercent;

            return (
              <div 
                key={c.courseId} 
                onClick={() => {
                  navigate(`/student/my-courses/${c.courseId}/learn`);
                }}
                className="group bg-white rounded-2xl border border-gray-200 p-3 shadow-sm hover:shadow-lg hover:shadow-gray-200/50 hover:-translate-y-0.5 transition-all duration-300 cursor-pointer flex flex-col justify-between"
              >
                <div>
                  {/* Photo & Frame */}
                  <div className="relative h-[250px] w-full bg-slate-100 rounded-xl overflow-hidden mb-3 border border-gray-100/80">
                    {thumbnail ? (
                      <img
                        src={thumbnail}
                        alt={displayTitle}
                        onError={(e) => {
                          e.currentTarget.onerror = null;
                          e.currentTarget.src = '/courses/backend-architecture.svg';
                        }}
                        className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-500 rounded-xl"
                      />
                    ) : (
                      <div className="flex items-center justify-center h-full w-full bg-gradient-to-br from-indigo-50 via-slate-50 to-indigo-100 rounded-xl">
                        <GraduationCap className="h-16 w-16 text-indigo-300" />
                      </div>
                    )}

                    {/* Progress Badge in corner */}
                    <div className="absolute top-2.5 right-2.5 bg-white/95 backdrop-blur-sm px-2.5 py-1 rounded-lg text-xs font-bold shadow-sm border border-slate-200/80 text-indigo-700">
                      {badgePercent}%
                    </div>
                  </div>

                  {/* Course Title */}
                  <div className="mb-2">
                    <h3 className="text-[15px] font-bold text-gray-900 line-clamp-2 group-hover:text-indigo-600 transition-colors">
                      {displayTitle}
                    </h3>
                  </div>

                  {/* Level Progress: only three-segment line and labels below */}
                  <div className="mt-3 pt-2.5 border-t border-slate-100">
                    {/* Three-segment progress line */}
                    <div className="grid grid-cols-3 gap-1.5 w-full mb-1.5">
                      {/* 1. Learn: accurate calculation green line */}
                      <div className="h-2 bg-slate-100 rounded-full overflow-hidden" title={`Learn: ${learnPercent}%`}>
                        <div 
                          className="h-full rounded-full transition-all duration-500 bg-emerald-500"
                          style={{ width: `${learnPercent}%` }}
                        />
                      </div>

                      {/* 2. Quiz: green line ONLY when completed */}
                      <div className="h-2 bg-slate-100 rounded-full overflow-hidden" title={`Quiz: ${isQuizComplete ? 'Completed' : 'Locked'}`}>
                        <div 
                          className={cn(
                            "h-full rounded-full transition-all duration-500 bg-emerald-500",
                            isQuizComplete ? "w-full" : "w-0"
                          )}
                        />
                      </div>

                      {/* 3. Eligible: green line ONLY when eligible to book assessment */}
                      <div 
                        className={cn("h-2 bg-slate-100 rounded-full overflow-hidden", isEligible && "cursor-pointer")}
                        title={isEligible ? 'Eligible — Click to view/book assessment slots' : 'Locked'}
                        onClick={(e) => {
                          if (isEligible) {
                            e.stopPropagation();
                            setBookingModalState({ courseId: c.courseId, levelId: targetLevel.levelId });
                          }
                        }}
                      >
                        <div 
                          className={cn(
                            "h-full rounded-full transition-all duration-500 bg-emerald-500",
                            isEligible ? "w-full" : "w-0"
                          )}
                        />
                      </div>
                    </div>

                    {/* Labels mentioning what each specific segment line is */}
                    <div className="grid grid-cols-3 gap-1.5 text-center">
                      <span className={cn(
                        "text-[11px] font-semibold truncate",
                        learnPercent > 0 ? "text-emerald-600 font-bold" : "text-slate-500"
                      )}>
                        Learn
                      </span>
                      <span className={cn(
                        "text-[11px] font-semibold truncate",
                        isQuizComplete ? "text-emerald-600 font-bold" : "text-slate-400"
                      )}>
                        Quiz
                      </span>
                      <span 
                        onClick={(e) => {
                          if (isEligible) {
                            e.stopPropagation();
                            setBookingModalState({ courseId: c.courseId, levelId: targetLevel.levelId });
                          }
                        }}
                        className={cn(
                          "text-[11px] font-semibold truncate",
                          isEligible ? "text-emerald-600 font-bold cursor-pointer hover:underline" : "text-slate-400"
                        )}
                      >
                        Eligible
                      </span>
                    </div>

                    {/* Action Footer: Slot Booking button / status */}
                    <div className="mt-3 pt-2.5 border-t border-slate-100 flex items-center justify-between gap-2">
                      {targetLevel.assessmentStatus === 'BOOKED' ? (
                        <>
                          <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-amber-800 bg-amber-50 px-2.5 py-1 rounded-lg border border-amber-200">
                            <Clock className="h-3.5 w-3.5 text-amber-600" />
                            Slot Booked
                          </span>
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              setBookingModalState({ courseId: c.courseId, levelId: targetLevel.levelId });
                            }}
                            className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-bold text-amber-700 bg-amber-100/70 hover:bg-amber-200/70 rounded-lg transition-colors cursor-pointer"
                          >
                            View Slot <ChevronRight className="h-3.5 w-3.5" />
                          </button>
                        </>
                      ) : isEligible && !isCompletedLevel ? (
                        <>
                          <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-800 bg-emerald-50 px-2.5 py-1 rounded-lg border border-emerald-200">
                            <Calendar className="h-3.5 w-3.5 text-emerald-600" />
                            Slots Available
                          </span>
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              setBookingModalState({ courseId: c.courseId, levelId: targetLevel.levelId });
                            }}
                            className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-700 active:bg-indigo-800 rounded-lg shadow-xs transition-all cursor-pointer hover:shadow-indigo-500/20"
                          >
                            Book Slot <ChevronRight className="h-3.5 w-3.5" />
                          </button>
                        </>
                      ) : isCompletedLevel ? (
                        <div className="flex items-center justify-between w-full text-xs font-semibold text-emerald-600">
                          <span className="flex items-center gap-1.5">
                            <CheckCircle2 className="h-3.5 w-3.5 text-emerald-500" /> Course Completed
                          </span>
                          <span className="text-slate-400 font-medium">100%</span>
                        </div>
                      ) : (
                        <div className="flex items-center justify-between w-full text-xs text-slate-500">
                          <span className="flex items-center gap-1.5 text-slate-400">
                            <Lock className="h-3.5 w-3.5" /> Complete learning &amp; quiz
                          </span>
                          <span className="text-indigo-600 font-semibold group-hover:underline flex items-center gap-0.5">
                            Learn <ChevronRight className="h-3 w-3" />
                          </span>
                        </div>
                      )}
                    </div>
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* In-place Booking Popup Modal */}
      <AssessmentBookingModal
        isOpen={!!bookingModalState}
        onClose={() => setBookingModalState(null)}
        courseId={bookingModalState?.courseId}
        levelId={bookingModalState?.levelId}
        onSlotBooked={() => {
          queryClient.invalidateQueries({ queryKey: ['my-courses'] });
          queryClient.invalidateQueries({ queryKey: ['course-levels'] });
        }}
      />
    </div>
  );
}
