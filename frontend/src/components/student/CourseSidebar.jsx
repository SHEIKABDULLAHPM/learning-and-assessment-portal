import { useMemo } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  BookOpen, X, ChevronUp, ChevronDown, Lock, Video, FileText, File,
  PlayCircle, CheckCircle2, Circle, ClipboardCheck, HelpCircle, ArrowLeft,
  Presentation, ChevronRight, Calendar
} from 'lucide-react';
import { cn } from '../../lib/utils';

/**
 * Modern model sidebar for the Learning Phase matching the reference UI design.
 * Features:
 * - Top header with icon, title, close button, and lesson completion progress bar.
 * - Module accordion list with color-coded uppercase labels (MODULE 1, MODULE 2, MODULE 3).
 * - Categorized sub-sections: VIDEOS (purple), SLIDES (amber with > symbol), and NOTES & RESOURCES (green).
 * - Active item indicator with purple/amber left border accent and background fill.
 * - Right-aligned status indicators (Green Checkmark for completed, Grey Circle for incomplete).
 * - Styled Quiz Cards: Passed (green badge), Ready (purple interactive action), Locked (dashed border).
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
  areAllLessonsComplete,
  getBestScore,
  allLessonsCount,
  onTakeQuiz,
  courseLevelsData,
  moduleQuizzes = {},
  backPath = '/student/courses',
  backLabel = 'All Courses',
}) {
  const navigate = useNavigate();
  const courseTitle = course?.title || 'Course Content';
  const modules = course?.modules || course?.levels || [];
  
  // Calculate completed count
  const completedCount = completedLessons instanceof Set 
    ? completedLessons.size 
    : (typeof completedLessons === 'number' ? completedLessons : 0);
    
  const totalLessons = allLessonsCount || modules.reduce((acc, m) => acc + (m.lessons?.length || 0), 0);
  const progressPct = totalLessons > 0 ? Math.round((completedCount / totalLessons) * 100) : 0;

  // Strict check: ALL modules must have completed lessons AND passed quizzes (if published quiz exists)
  const allModulesAndQuizzesCompleted = useMemo(() => {
    if (!modules || modules.length === 0) return false;
    return modules.every((m) => {
      const mLessons = m.lessons || [];
      const mLessonsDone = typeof areAllLessonsComplete === 'function'
        ? areAllLessonsComplete(m)
        : (mLessons.length === 0 || mLessons.every((l) => completedLessons?.has ? completedLessons.has(l.lessonId) : l.completed));
      
      const mId = m.moduleId || m.levelId;
      const modQuizzes = moduleQuizzes?.[mId] || [];
      const publishedQuiz = modQuizzes.find((q) => q.published !== false);

      // If no published quiz exists for this module, lesson completion alone satisfies this module
      if (!publishedQuiz) {
        return mLessonsDone;
      }

      const mScore = typeof getBestScore === 'function' ? getBestScore(mId) : (m.lastScore ?? null);
      const passPercent = publishedQuiz.passingPercentage || 50;
      const mQuizPassed = m.quizStatus === 'PASSED' || (mScore !== null && mScore >= passPercent);

      return mLessonsDone && mQuizPassed;
    });
  }, [modules, completedLessons, areAllLessonsComplete, getBestScore, moduleQuizzes]);

  const targetLevelId =
    courseLevelsData?.levels?.[0]?.levelId ||
    modules[0]?.level?.levelId ||
    modules[modules.length - 1]?.level?.levelId ||
    modules[0]?.levelId ||
    modules[modules.length - 1]?.moduleId ||
    course?.courseId;

  const assessPath = backPath?.includes('my-courses')
    ? `/student/my-courses/${course?.courseId}/levels/${targetLevelId}/assessment`
    : `/student/courses/${course?.courseId}/levels/${targetLevelId}/assessment`;

  const isAssessmentBooked =
    courseLevelsData?.levels?.some((l) => l.assessmentStatus === 'BOOKED') ||
    modules.some((m) => m.assessmentStatus === 'BOOKED');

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
            {completedCount}/{totalLessons} lessons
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

          
          const modQuizzes = moduleQuizzes?.[moduleId] || [];
          const publishedQuiz = modQuizzes.find((q) => q.published !== false);
          const hasPublishedQuiz = Boolean(publishedQuiz);
          const passPercent = publishedQuiz?.passingPercentage || 50;

          const allDone = typeof areAllLessonsComplete === 'function'
            ? areAllLessonsComplete(module)
            : (lessons.length > 0 && lessons.every(l => completedLessons?.has ? completedLessons.has(l.lessonId) : l.completed));
            
          const score = typeof getBestScore === 'function' ? getBestScore(moduleId) : (module.lastScore ?? null);
          const isQuizPassed = hasPublishedQuiz && (module.quizStatus === 'PASSED' || (score !== null && score >= passPercent));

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
                        !isUnlocked ? 'text-gray-400' : isQuizPassed ? 'text-emerald-600' : 'text-indigo-600'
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

                  {/* QUIZ CARD SECTION */}
                  <div className="p-3 space-y-3">
                    {hasPublishedQuiz ? (
                      isQuizPassed ? (
                        <div className="bg-emerald-50/80 border border-emerald-200 rounded-xl p-3 flex items-center justify-between shadow-xs">
                          <div className="flex items-center gap-2.5">
                            <div className="h-7 w-7 rounded-lg bg-emerald-100 flex items-center justify-center text-emerald-700 shrink-0">
                              <ClipboardCheck className="h-4 w-4" />
                            </div>
                            <div>
                              <span className="text-xs font-bold text-emerald-900 block">Quiz Passed</span>
                              <span className="text-[10px] text-emerald-600">Pass requirement: {passPercent}%</span>
                            </div>
                          </div>
                          <span className="text-xs font-extrabold text-emerald-700 bg-emerald-100 px-2.5 py-1 rounded-md">
                            {score !== null ? `${score}%` : 'Passed'}
                          </span>
                        </div>
                      ) : allDone ? (
                        <div
                          onClick={() => {
                            if (onTakeQuiz) {
                              onTakeQuiz(module);
                            } else if (course?.courseId && moduleId) {
                              const quizPath = backPath?.includes('my-courses')
                                ? `/student/my-courses/${course.courseId}/modules/${moduleId}/quiz`
                                : `/student/courses/${course.courseId}/modules/${moduleId}/quiz`;
                              navigate(quizPath);
                            }
                          }}
                          className="bg-indigo-50/60 border border-indigo-200 hover:border-indigo-300 hover:bg-indigo-50/90 transition-all rounded-xl p-3 flex items-center justify-between cursor-pointer group shadow-xs"
                        >
                          <div className="flex items-center gap-2.5 min-w-0">
                            <div className="h-7 w-7 rounded-lg bg-indigo-100 flex items-center justify-center text-indigo-600 shrink-0 group-hover:scale-105 transition-transform">
                              <HelpCircle className="h-4 w-4" />
                            </div>
                            <div className="min-w-0">
                              <span className="text-xs font-bold text-indigo-900 truncate block">
                                {publishedQuiz.title || 'Take Quiz'}
                              </span>
                              <span className="text-[10px] text-indigo-600 block">
                                {(publishedQuiz.questionsPerAttempt && publishedQuiz.questionsPerAttempt > 0 ? publishedQuiz.questionsPerAttempt : (publishedQuiz.questions?.length || 0))} questions · {publishedQuiz.durationMinutes ? `${publishedQuiz.durationMinutes}m` : 'No limit'} · {passPercent}% to pass
                              </span>
                            </div>
                          </div>
                          <span className="text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-700 px-2.5 py-1 rounded-lg transition-colors shrink-0">
                            Start Quiz →
                          </span>
                        </div>
                      ) : (
                        <div className="border border-dashed border-gray-200 bg-gray-50/50 rounded-xl p-3 flex items-center justify-between text-gray-400">
                          <div className="flex items-center gap-2.5">
                            <Lock className="h-4 w-4 text-gray-400 shrink-0" />
                            <div>
                              <span className="text-xs font-semibold text-gray-500 block">Take Quiz</span>
                              <span className="text-[10px] text-gray-400">{passPercent}% required to pass</span>
                            </div>
                          </div>
                          <span className="text-[11px] text-gray-400 font-medium">
                            Complete all lessons first
                          </span>
                        </div>
                      )
                    ) : (
                      <div className="px-3 py-2.5 rounded-xl border border-dashed border-gray-200 bg-gray-50/40 flex items-center justify-between text-gray-400">
                        <div className="flex items-center gap-2">
                          <CheckCircle2 className="h-3.5 w-3.5 text-gray-400" />
                          <span className="text-xs font-medium text-gray-500">No Quiz Required</span>
                        </div>
                        <span className="text-[10px] text-gray-400">Lessons only</span>
                      </div>
                    )}
                  </div>
                </div>
              )}
            </div>
          );
        })}
      </div>

      {/* Dedicated Assessment Section at bottom of sidebar — ONLY enabled after completing ALL modules and quizzes, otherwise hidden */}
      {allModulesAndQuizzesCompleted && (
        <div className="p-4 border-t border-indigo-100 bg-gradient-to-b from-indigo-50/80 via-white to-white shrink-0 shadow-lg animate-fadeIn">
          <div className="flex items-center gap-2 mb-1.5">
            <div className="h-6 w-6 rounded-lg bg-emerald-100 text-emerald-600 flex items-center justify-center shrink-0">
              <CheckCircle2 className="h-4 w-4" />
            </div>
            <span className="text-xs font-bold text-emerald-900 tracking-tight">
              All Modules & Quizzes Completed!
            </span>
          </div>
          <p className="text-[11px] text-gray-500 mb-3 leading-relaxed">
            You are now eligible to book your assessment slot.
          </p>
          <button
            type="button"
            onClick={() => navigate(assessPath)}
            className="w-full bg-indigo-600 hover:bg-indigo-700 active:bg-indigo-800 text-white font-bold text-xs py-2.5 px-3 rounded-xl flex items-center justify-center gap-2 shadow-md hover:shadow-indigo-500/25 transition-all cursor-pointer group"
          >
            <Calendar className="h-4 w-4" />
            <span>{isAssessmentBooked ? 'View Booked Slot' : 'Book Assessment Slot'}</span>
            <ChevronRight className="h-4 w-4 group-hover:translate-x-1 transition-transform" />
          </button>
        </div>
      )}

      </div>
    </aside>
  );
}

