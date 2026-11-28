import { useState, useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  BookOpen, X, Lock, Video, FileText, File,
  PlayCircle, CheckCircle2, Circle, ClipboardCheck, HelpCircle,
  Presentation, ChevronRight, Calendar, Clock
} from 'lucide-react';
import { cn } from '../../lib/utils';
import AssessmentBookingModal from './AssessmentBookingModal';

/**
 * Modern model sidebar for the Learning Phase matching the reference UI design.
 * Features:
 * - Top header with icon, title, close button, and lesson completion progress bar.
 * - Module accordion list with color-coded uppercase labels (MODULE 1, MODULE 2, MODULE 3).
 * - Categorized sub-sections: VIDEOS (purple), SLIDES (amber with > symbol), and NOTES & RESOURCES (green).
 * - Active item indicator with purple/amber left border accent and background fill.
 * - Right-aligned status indicators (Green Checkmark for completed, Grey Circle for incomplete).
 * - Level Progression footer: one Level Quiz card (when the level has a quiz) plus the
 *   assessment booking gate, unlocked once all level lessons are completed and the quiz passed.
 * - Locked Module state with lock icon and disabled accordion behavior.
 */
export default function CourseSidebar({
  course,
  activeLesson,
  setActiveLesson,
  sidebarOpen,
  setSidebarOpen,
  expandedModules = {},
  toggleModule,
  completedLessons = new Set(),
  toggleLessonComplete,
  isModuleUnlocked,
  allLessonsCount,
  courseLevelsData,
  assessmentData,
  backPath = '/student/courses',
  isAssessmentBooked: isBookedProp,
  onOpenBookingModal,
}) {
  const navigate = useNavigate();
  const [isBookingModalOpen, setIsBookingModalOpen] = useState(false);
  const courseTitle = course?.title || 'Course Content';
  const modules = useMemo(() => course?.modules || course?.levels || [], [course]);
  
  // Flatten current valid lessons from modules to accurately match completed IDs
  const allCurrentLessons = useMemo(() => {
    return modules.flatMap((m) => m.lessons || []);
  }, [modules]);

  // Calculate completed count accurately against valid lessons in this course
  const completedCount = useMemo(() => {
    if (typeof completedLessons === 'number') return completedLessons;
    if (completedLessons instanceof Set) {
      return allCurrentLessons.filter((l) => completedLessons.has(l.lessonId)).length;
    }
    return 0;
  }, [allCurrentLessons, completedLessons]);
    
  const totalLessons = allLessonsCount || allCurrentLessons.length;
  const progressPct = totalLessons > 0 ? Math.round((completedCount / totalLessons) * 100) : 0;

  // Unified per-level model: learning = lessons of the level's linked module(s),
  // one overall Level Quiz, then the assessment. The Level Quiz card and the
  // Assessment section at the bottom are driven by the FIRST level (the active
  // learning level); the module accordion surface plays all of that level's lessons.
  const targetLevelId =
    courseLevelsData?.levels?.find((l) => l.assessmentStatus === 'ELIGIBLE' || l.assessmentStatus === 'BOOKING_REQUIRED' || l.assessmentStatus === 'IN_PROGRESS' || l.levelStatus === 'IN_PROGRESS')?.levelId ||
    courseLevelsData?.levels?.find((l) => l.levelStatus !== 'LOCKED')?.levelId ||
    courseLevelsData?.levels?.[0]?.levelId ||
    modules[0]?.level?.levelId ||
    modules[modules.length - 1]?.level?.levelId ||
    modules[0]?.levelId ||
    modules[modules.length - 1]?.moduleId ||
    null;

  const targetLevel = courseLevelsData?.levels?.find((l) => l.levelId === targetLevelId) || null;

  // Strict rule: Learning is only done and the quiz is ONLY unlocked once all learning modules/lessons are completed
  const allLessonsDone = totalLessons > 0 && completedCount >= totalLessons;
  const learningDone = allLessonsDone;

  const hasLevelQuiz = Boolean(targetLevel?.hasQuiz);
  const levelQuizStatus = targetLevel?.quizStatus;
  const quizPassed = levelQuizStatus === 'PASSED';
  const quizFailed = levelQuizStatus === 'FAILED';
  const quizInProgress = levelQuizStatus === 'IN_PROGRESS';

  // Quiz is ONLY ready and unlocked if all lessons are completed AND quiz is not locked
  const quizReady = hasLevelQuiz && allLessonsDone && (levelQuizStatus === 'AVAILABLE' || quizInProgress || quizFailed || !levelQuizStatus);
  const isServerEligible = targetLevel?.assessmentStatus === 'ELIGIBLE' || assessmentData?.eligible === true || targetLevel?.nextAction === 'BOOK_ASSESSMENT';
  const assessmentEligible = isServerEligible || (learningDone && (!hasLevelQuiz || quizPassed));

  const quizPath = targetLevel?.encryptedQuizId
    ? `/student/quiz/${targetLevel.encryptedQuizId}`
    : backPath?.includes('my-courses')
      ? `/student/my-courses/${course?.courseId}/levels/${targetLevelId}/quiz`
      : `/student/courses/${course?.courseId}/levels/${targetLevelId}/quiz`;

  const isBookingCooldownActive = Boolean(assessmentData?.isBookingCooldownActive);

  // Same precedence as CoursePlayerPage: the server-reconciled level payload is
  // authoritative; course/module payloads are only a fallback while it is absent, so a
  // stale 'BOOKED' cached there cannot hold the Book button shut after the notice ends.
  const isAssessmentBooked =
    ((isBookedProp !== undefined
      ? isBookedProp
      : assessmentData
        ? assessmentData.assessmentStatus === 'BOOKED' ||
          Boolean(assessmentData.bookingStartDateTime)
        : courseLevelsData?.levels?.some((l) => l.assessmentStatus === 'BOOKED') ||
          modules.some((m) => m.assessmentStatus === 'BOOKED'))) && !isBookingCooldownActive;

  return (
    <aside
      className={cn(
        'bg-white border-r border-gray-200 flex flex-col shrink-0 h-full z-30 transition-[width,opacity] duration-300 ease-in-out',
        // Desktop: smoothly expand/collapse width
        sidebarOpen
          ? 'w-80 relative translate-x-0 opacity-100'
          : 'w-0 overflow-hidden border-r-0 opacity-0 pointer-events-none -translate-x-full md:translate-x-0',
        // Mobile: Off-canvas drawer sliding from left when open
        'max-md:fixed max-md:inset-y-0 max-md:left-0 max-md:shadow-2xl max-md:w-80 max-md:opacity-100 max-md:pointer-events-auto max-md:transition-transform',
        !sidebarOpen && 'max-md:-translate-x-full max-md:w-0'
      )}
    >
      <div className="w-80 h-full flex flex-col min-w-[20rem] overflow-hidden">
      {/* Sidebar Header */}
      <div className="p-4 border-b border-gray-100 bg-white flex flex-col shrink-0">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2.5 min-w-0">
            <BookOpen className="h-5 w-5 text-indigo-600 shrink-0" />
            <h2 className="font-extrabold text-gray-900 truncate text-sm sm:text-base">{courseTitle}</h2>
          </div>
          <button
            onClick={() => setSidebarOpen(false)}
            className="p-1.5 rounded-lg hover:bg-gray-100 text-gray-400 md:hidden shrink-0 transition-colors"
            aria-label="Close sidebar"
            title="Close sidebar"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Progress Bar */}
        <div className="flex items-center gap-3 mt-3">
          <div className="h-1.5 flex-1 bg-gray-100 rounded-full overflow-hidden">
            <div
              className="h-full bg-indigo-600 rounded-full transition-all duration-500"
              style={{ width: `${progressPct}%` }}
            />
          </div>
          <span className="text-xs font-semibold text-gray-500 shrink-0">
            {totalLessons > 0 ? `${completedCount}/${totalLessons} lessons` : '0 lessons'}
          </span>
        </div>
      </div>

      {/* Module Accordion List */}
      <div className="flex-1 overflow-y-auto divide-y divide-gray-100">
        {modules.map((module, idx) => {
          const moduleId = module.moduleId || module.levelId || idx;
          const isUnlocked = typeof isModuleUnlocked === 'function' 
            ? isModuleUnlocked(idx, module)
            : (module.levelStatus ? module.levelStatus !== 'LOCKED' : true);
            
          const isExpanded = expandedModules ? !!expandedModules[moduleId] : true;
          
          const lessons = module.lessons || [];
          const videoLessons = lessons.filter(l => l.contentType === 'VIDEO');
          const slideLessons = lessons.filter(l => l.contentType === 'SLIDE' || l.contentType === 'SLIDES' || l.contentType === 'PRESENTATION');
          const notesLessons = lessons.filter(l => l.contentType === 'PDF' || l.contentType === 'TEXT' || l.contentType === 'IMAGE' || (!l.contentType && l.contentType !== 'SLIDE' && l.contentType !== 'VIDEO'));

          return (
            <div key={moduleId} className="bg-white">
              {/* Module Header Button */}
              <button
                onClick={() => isUnlocked && toggleModule && toggleModule(moduleId)}
                className={cn(
                  'w-full flex items-center justify-between px-4 py-3.5 transition-colors text-left',
                  isUnlocked ? 'hover:bg-gray-50/80 cursor-pointer' : 'opacity-75 cursor-not-allowed bg-gray-50/20'
                )}
              >
                <div className="flex items-start gap-2.5 min-w-0 flex-1 pr-2">
                  {!isUnlocked ? (
                    <Lock className="h-4 w-4 text-gray-400 shrink-0 mt-0.5" />
                  ) : null}
                  <div className="min-w-0 flex-1">
                    <span
                      className={cn(
                        'text-[11px] font-extrabold uppercase tracking-wider block mb-0.5',
                        !isUnlocked ? 'text-gray-400' : 'text-indigo-600'
                      )}
                    >
                      MODULE {module.moduleOrder || module.levelNumber || (idx + 1)}
                    </span>
                    <h3
                      className={cn(
                        'text-sm font-bold truncate leading-snug',
                        !isUnlocked ? 'text-gray-400 font-semibold' : 'text-gray-900'
                      )}
                    >
                      {module.title}
                    </h3>
                  </div>
                </div>

                <div className="flex items-center gap-2 shrink-0">
                  <span className="text-xs font-semibold text-gray-400">
                    {lessons.length || module.totalLessons || 0}
                  </span>
                  {isUnlocked && (
                    <div className="text-gray-400">
                      <ChevronRight
                        className={cn(
                          "h-4 w-4 font-bold transition-transform duration-200",
                          isExpanded ? "rotate-90 text-indigo-600" : "rotate-0 text-gray-400"
                        )}
                      />
                    </div>
                  )}
                </div>
              </button>

              {/* Module Content (Expanded & Unlocked) */}
              {isUnlocked && isExpanded && (
                <div className="bg-white">
                  {/* VIDEOS SECTION */}
                  {videoLessons.length > 0 && (
                    <div>
                      <div className="flex items-center justify-between px-4 py-2 bg-slate-50/60 border-y border-gray-100">
                        <div className="flex items-center gap-1.5">
                          <Video className="h-3.5 w-3.5 text-indigo-600" />
                          <span className="text-[11px] font-extrabold text-indigo-600 uppercase tracking-wider">
                            VIDEOS
                          </span>
                        </div>
                        <span className="text-[11px] font-bold text-indigo-500">
                          {videoLessons.length}
                        </span>
                      </div>

                      <div className="divide-y divide-gray-50">
                        {videoLessons.map((lesson) => {
                          const isActive = activeLesson?.lessonId === lesson.lessonId;
                          const isDone = completedLessons?.has 
                            ? completedLessons.has(lesson.lessonId) 
                            : lesson.completed;

                          return (
                            <div
                              key={lesson.lessonId}
                              onClick={() => setActiveLesson && setActiveLesson({ ...lesson, moduleName: module.title, moduleId })}
                              className={cn(
                                'w-full flex items-center justify-between px-4 py-2.5 transition-all text-left cursor-pointer group',
                                isActive
                                  ? 'bg-indigo-50/80 border-l-4 border-indigo-600 text-indigo-950 font-semibold'
                                  : 'hover:bg-gray-50 border-l-4 border-transparent text-gray-700'
                              )}
                            >
                              <div className="flex items-center gap-2.5 min-w-0 flex-1 pr-2">
                                <PlayCircle
                                  className={cn(
                                    'h-4 w-4 shrink-0',
                                    isActive ? 'text-indigo-600' : 'text-gray-400 group-hover:text-indigo-500'
                                  )}
                                />
                                <span className={cn('text-xs truncate', isActive ? 'font-bold text-indigo-950' : 'font-medium text-gray-800')}>
                                  {lesson.title}
                                </span>
                              </div>

                              <button
                                type="button"
                                onClick={(e) => {
                                  e.stopPropagation();
                                  toggleLessonComplete && toggleLessonComplete(lesson.lessonId, e);
                                }}
                                className="shrink-0 hover:scale-110 transition-transform p-0.5"
                                title={isDone ? 'Mark as incomplete' : 'Mark as complete'}
                              >
                                {isDone ? (
                                  <CheckCircle2 className="h-4 w-4 text-emerald-500" />
                                ) : (
                                  <Circle className="h-4 w-4 text-gray-300 group-hover:text-indigo-400" />
                                )}
                              </button>
                            </div>
                          );
                        })}
                      </div>
                    </div>
                  )}

                  {/* SLIDES SECTION */}
                  {slideLessons.length > 0 && (
                    <div>
                      <div className="flex items-center justify-between px-4 py-2 bg-slate-50/60 border-y border-gray-100">
                        <div className="flex items-center gap-1.5">
                          <ChevronRight className="h-3.5 w-3.5 text-amber-600 font-bold" />
                          <span className="text-[11px] font-extrabold text-amber-600 uppercase tracking-wider">
                            SLIDES
                          </span>
                        </div>
                        <span className="text-[11px] font-bold text-amber-500">
                          {slideLessons.length}
                        </span>
                      </div>

                      <div className="divide-y divide-gray-50">
                        {slideLessons.map((lesson) => {
                          const isActive = activeLesson?.lessonId === lesson.lessonId;
                          const isDone = completedLessons?.has 
                            ? completedLessons.has(lesson.lessonId) 
                            : lesson.completed;

                          return (
                            <div
                              key={lesson.lessonId}
                              onClick={() => setActiveLesson && setActiveLesson({ ...lesson, moduleName: module.title, moduleId })}
                              className={cn(
                                'w-full flex items-center justify-between px-4 py-2.5 transition-all text-left cursor-pointer group',
                                isActive
                                  ? 'bg-amber-50/80 border-l-4 border-amber-600 text-amber-950 font-semibold'
                                  : 'hover:bg-gray-50 border-l-4 border-transparent text-gray-700'
                              )}
                            >
                              <div className="flex items-center gap-2.5 min-w-0 flex-1 pr-2">
                                <Presentation
                                  className={cn(
                                    'h-4 w-4 shrink-0',
                                    isActive ? 'text-amber-600' : 'text-gray-400 group-hover:text-amber-500'
                                  )}
                                />
                                <span className={cn('text-xs truncate', isActive ? 'font-bold text-amber-950' : 'font-medium text-gray-800')}>
                                  {lesson.title}
                                </span>
                              </div>

                              <button
                                type="button"
                                onClick={(e) => {
                                  e.stopPropagation();
                                  toggleLessonComplete && toggleLessonComplete(lesson.lessonId, e);
                                }}
                                className="shrink-0 hover:scale-110 transition-transform p-0.5"
                                title={isDone ? 'Mark as incomplete' : 'Mark as complete'}
                              >
                                {isDone ? (
                                  <CheckCircle2 className="h-4 w-4 text-emerald-500" />
                                ) : (
                                  <Circle className="h-4 w-4 text-gray-300 group-hover:text-amber-400" />
                                )}
                              </button>
                            </div>
                          );
                        })}
                      </div>
                    </div>
                  )}

                  {/* NOTES & RESOURCES SECTION */}
                  {notesLessons.length > 0 && (
                    <div>
                      <div className="flex items-center justify-between px-4 py-2 bg-slate-50/60 border-y border-gray-100">
                        <div className="flex items-center gap-1.5">
                          <FileText className="h-3.5 w-3.5 text-emerald-600" />
                          <span className="text-[11px] font-extrabold text-emerald-600 uppercase tracking-wider">
                            NOTES & RESOURCES
                          </span>
                        </div>
                        <span className="text-[11px] font-bold text-emerald-600">
                          {notesLessons.length}
                        </span>
                      </div>

                      <div className="divide-y divide-gray-50">
                        {notesLessons.map((lesson) => {
                          const isActive = activeLesson?.lessonId === lesson.lessonId;
                          const isDone = completedLessons?.has 
                            ? completedLessons.has(lesson.lessonId) 
                            : lesson.completed;
                          const Ic = lesson.contentType === 'PDF' ? File : FileText;

                          return (
                            <div
                              key={lesson.lessonId}
                              onClick={() => setActiveLesson && setActiveLesson({ ...lesson, moduleName: module.title, moduleId })}
                              className={cn(
                                'w-full flex items-center justify-between px-4 py-2.5 transition-all text-left cursor-pointer group',
                                isActive
                                  ? 'bg-indigo-50/80 border-l-4 border-indigo-600 text-indigo-950 font-semibold'
                                  : 'hover:bg-gray-50 border-l-4 border-transparent text-gray-700'
                              )}
                            >
                              <div className="flex items-center gap-2.5 min-w-0 flex-1 pr-2">
                                <Ic
                                  className={cn(
                                    'h-4 w-4 shrink-0',
                                    isActive ? 'text-indigo-600' : 'text-gray-400 group-hover:text-indigo-500'
                                  )}
                                />
                                <span className={cn('text-xs truncate', isActive ? 'font-bold text-indigo-950' : 'font-medium text-gray-800')}>
                                  {lesson.title}
                                </span>
                              </div>

                              <button
                                type="button"
                                onClick={(e) => {
                                  e.stopPropagation();
                                  toggleLessonComplete && toggleLessonComplete(lesson.lessonId, e);
                                }}
                                className="shrink-0 hover:scale-110 transition-transform p-0.5"
                                title={isDone ? 'Mark as incomplete' : 'Mark as complete'}
                              >
                                {isDone ? (
                                  <CheckCircle2 className="h-4 w-4 text-emerald-500" />
                                ) : (
                                  <Circle className="h-4 w-4 text-gray-300 group-hover:text-indigo-400" />
                                )}
                              </button>
                            </div>
                          );
                        })}
                      </div>
                    </div>
                  )}
                </div>
              )}
            </div>
          );
        })}
      </div>

      {/* Level Progression Actions at bottom of sidebar: one overall Level Quiz
          (when the level has one), then the assessment once all level lessons are
          done and the quiz (if any) is passed. */}
      <div className="shrink-0 border-t border-gray-100 bg-gray-50/40 p-3 space-y-3">
        {hasLevelQuiz && (
          quizPassed ? (
            <div className="bg-emerald-50/80 border border-emerald-200 rounded-xl p-3 flex items-center justify-between shadow-xs">
              <div className="flex items-center gap-2.5">
                <div className="h-7 w-7 rounded-lg bg-emerald-100 flex items-center justify-center text-emerald-700 shrink-0">
                  <ClipboardCheck className="h-4 w-4" />
                </div>
                <div>
                  <span className="text-xs font-bold text-emerald-900 block">Level Quiz Passed</span>
                  <span className="text-[10px] text-emerald-600">Assessment unlocked</span>
                </div>
              </div>
            </div>
          ) : quizReady ? (
            <div
              onClick={() => navigate(quizPath)}
              className="bg-indigo-50/60 border border-indigo-200 hover:border-indigo-300 hover:bg-indigo-50/90 transition-all rounded-xl p-3 flex items-center justify-between cursor-pointer group shadow-xs"
            >
              <div className="flex items-center gap-2.5 min-w-0">
                <div className="h-7 w-7 rounded-lg bg-indigo-100 flex items-center justify-center text-indigo-600 shrink-0 group-hover:scale-105 transition-transform">
                  <HelpCircle className="h-4 w-4" />
                </div>
                <div className="min-w-0">
                  <span className="text-xs font-bold text-indigo-900 truncate block">Level Quiz</span>
                  <span className="text-[10px] text-indigo-600 block">
                    {quizFailed ? 'Retake the quiz to qualify' : quizInProgress ? 'Continue your quiz' : 'Take the quiz to unlock the assessment'}
                  </span>
                </div>
              </div>
              <span className="text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-700 px-2.5 py-1 rounded-lg transition-colors shrink-0">
                {quizFailed ? 'Retake Quiz →' : 'Start Quiz →'}
              </span>
            </div>
          ) : (
            <div className="border border-dashed border-gray-200 bg-white/60 rounded-xl p-3 flex items-center justify-between text-gray-400">
              <div className="flex items-center gap-2.5">
                <Lock className="h-4 w-4 text-gray-400 shrink-0" />
                <div>
                  <span className="text-xs font-semibold text-gray-600 block">Level Quiz Locked</span>
                  <span className="text-[10px] text-gray-400">Complete all learning modules to unlock</span>
                </div>
              </div>
              <span className="text-[11px] text-indigo-600 font-semibold bg-indigo-50 px-2 py-0.5 rounded-md border border-indigo-100">
                {completedCount}/{totalLessons} lessons
              </span>
            </div>
          )
        )}

        {/* Attended Assessment 12-hour Cooldown Notification */}
        {((isBookingCooldownActive && assessmentData?.cooldownReason === 'FAILED') ||
          assessmentData?.attendedCooldownActive ||
          (assessmentData?.hasAttendedPreviousAssessment && isBookingCooldownActive)) && (
          <div className="p-3 rounded-xl border border-amber-200 bg-amber-50/80 shadow-xs animate-fadeIn">
            <div className="flex items-center gap-2 mb-1.5">
              <div className="h-6 w-6 rounded-lg bg-amber-100 text-amber-600 flex items-center justify-center shrink-0">
                <Clock className="h-3.5 w-3.5" />
              </div>
              <span className="text-xs font-bold text-amber-900 tracking-tight">
                12-Hour Cooldown Active
              </span>
            </div>
            <p className="text-[11px] text-amber-800 leading-relaxed">
              You attended the assessment. You cannot book the same course again for the next 12 hours.
            </p>
          </div>
        )}

        {assessmentEligible && !isAssessmentBooked && !isBookingCooldownActive && !assessmentData?.attendedCooldownActive && (
          <div className="p-3 rounded-xl border border-indigo-100 bg-gradient-to-b from-indigo-50/80 via-white to-white shadow-sm animate-fadeIn">
            <div className="flex items-center gap-2 mb-1.5">
              <div className="h-6 w-6 rounded-lg bg-emerald-100 text-emerald-600 flex items-center justify-center shrink-0">
                <CheckCircle2 className="h-4 w-4" />
              </div>
              <span className="text-xs font-bold text-emerald-900 tracking-tight">
                {hasLevelQuiz ? 'Quiz Passed — Ready for Assessment' : 'Learning Complete — Ready for Assessment'}
              </span>
            </div>
            <p className="text-[11px] text-gray-500 mb-3 leading-relaxed">
              You are now eligible to book your assessment slot.
            </p>
            <button
              type="button"
              onClick={() => {
                if (onOpenBookingModal) onOpenBookingModal();
                else setIsBookingModalOpen(true);
              }}
              className="w-full bg-indigo-600 hover:bg-indigo-700 active:bg-indigo-800 text-white font-bold text-xs py-2.5 px-3 rounded-xl flex items-center justify-center gap-2 shadow-md hover:shadow-indigo-500/25 transition-all cursor-pointer group"
            >
              <Calendar className="h-4 w-4" />
              <span>Slot Booking</span>
              <ChevronRight className="h-4 w-4 group-hover:translate-x-1 transition-transform" />
            </button>
          </div>
        )}
      </div>

      {/* Standalone fallback booking modal if not controlled externally */}
      {!onOpenBookingModal && (
        <AssessmentBookingModal
          isOpen={isBookingModalOpen}
          onClose={() => setIsBookingModalOpen(false)}
          courseId={course?.courseId}
          levelId={targetLevelId}
        />
      )}

      </div>
    </aside>
  );
}

