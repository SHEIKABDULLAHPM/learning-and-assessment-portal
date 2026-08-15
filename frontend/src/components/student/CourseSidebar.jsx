import { Link } from 'react-router-dom';
import {
  PlayCircle, FileText, File, CheckCircle2, X, ChevronDown,
  ArrowLeft, Video, HelpCircle, Circle, Lock, BookOpen, ClipboardCheck,
} from 'lucide-react';
import { cn } from '../../lib/utils';

/**
 * Course player sidebar with module accordion, lesson list, and quiz links.
 *
 * @param {{
 *   course: object,
 *   activeLesson: object | null,
 *   setActiveLesson: (l: object) => void,
 *   sidebarOpen: boolean,
 *   setSidebarOpen: (v: boolean) => void,
 *   expandedModules: Record<string,boolean>,
 *   toggleModule: (id: string) => void,
 *   completedLessons: Set<string>,
 *   toggleLessonComplete: (id: string, e: Event) => void,
 *   isModuleUnlocked: (idx: number) => boolean,
 *   areAllLessonsComplete: (mod: object) => boolean,
 *   getBestScore: (moduleId: string) => number | null,
 *   allLessonsCount: number,
 * }} props
 */
export default function CourseSidebar({
  course,
  activeLesson,
  setActiveLesson,
  sidebarOpen,
  setSidebarOpen,
  expandedModules,
  toggleModule,
  completedLessons,
  toggleLessonComplete,
  isModuleUnlocked,
  areAllLessonsComplete,
  getBestScore,
  allLessonsCount,
}) {
  const courseId = course?.courseId;
  const completedCount = completedLessons.size;
  const progress = allLessonsCount > 0 ? Math.round((completedCount / allLessonsCount) * 100) : 0;

  return (
    <aside
      className={cn(
        'bg-white border-r border-gray-200 flex flex-col shrink-0 transition-all duration-300 z-30',
        'absolute inset-y-0 md:relative',
        sidebarOpen ? 'w-80 translate-x-0 shadow-xl md:shadow-none' : '-translate-x-full md:translate-x-0 md:w-0 md:border-none'
      )}
    >
      {/* Sidebar header */}
      <div className="px-5 py-4 border-b border-gray-100 bg-gradient-to-r from-indigo-50/80 to-transparent flex items-center justify-between shrink-0">
        <div className="min-w-0">
          <div className="flex items-center gap-2">
            <BookOpen className="h-4 w-4 text-indigo-600 shrink-0" />
            <h2 className="font-bold text-gray-900 truncate text-sm">{course?.title}</h2>
          </div>
          <div className="flex items-center gap-2 mt-1.5">
            <div className="h-1.5 w-32 bg-gray-200 rounded-full overflow-hidden">
              <div
                className="h-full bg-indigo-600 rounded-full transition-all duration-500"
                style={{ width: `${progress}%` }}
              />
            </div>
            <span className="text-[11px] font-medium text-gray-500">
              {completedCount}/{allLessonsCount} lessons
            </span>
          </div>
        </div>
        <button
          onClick={() => setSidebarOpen(false)}
          className="p-1.5 rounded-lg hover:bg-gray-100 text-gray-400 md:hidden shrink-0"
          aria-label="Close sidebar"
        >
          <X className="h-5 w-5" />
        </button>
      </div>

      {/* Module accordion list */}
      <div className="flex-1 overflow-y-auto">
        {course?.modules?.map((module, idx) => {
          const unlocked = isModuleUnlocked(idx);
          const allDone = areAllLessonsComplete(module);
          const quizUnlocked = unlocked && allDone;
          const bestScore = getBestScore(module.moduleId);
          const moduleDone = allDone && bestScore !== null && bestScore >= 50;

          return (
            <div key={module.moduleId} className="border-b border-gray-100">
              {/* Module header */}
              <button
                onClick={() => unlocked && toggleModule(module.moduleId)}
                className={cn(
                  'w-full flex items-center justify-between px-5 py-3.5 transition-colors text-left',
                  unlocked ? 'hover:bg-gray-50' : 'opacity-60 cursor-not-allowed'
                )}
              >
                <div className="min-w-0 flex items-center gap-2.5">
                  {!unlocked && <Lock className="h-3.5 w-3.5 text-gray-400 shrink-0" />}
                  <div className="min-w-0">
                    <span className={cn(
                      'text-[11px] font-bold uppercase tracking-wider',
                      moduleDone ? 'text-emerald-600' : 'text-indigo-600'
                    )}>
                      {moduleDone ? 'Completed' : `Module ${idx + 1}`}
                    </span>
                    <p className="text-sm font-semibold text-gray-800 truncate mt-0.5">{module.title}</p>
                  </div>
                </div>
                <div className="flex items-center gap-2 shrink-0 ml-2">
                  {bestScore !== null && (
                    <span className={cn(
                      'text-[11px] font-semibold px-2 py-0.5 rounded-full',
                      bestScore >= 50 ? 'bg-emerald-50 text-emerald-700' : 'bg-amber-50 text-amber-700'
                    )}>
                      {bestScore}%
                    </span>
                  )}
                  <span className="text-xs font-medium text-gray-400">{module.lessons?.length || 0}</span>
                  {unlocked && (
                    <ChevronDown
                      className={cn(
                        'h-4 w-4 text-gray-400 transition-transform duration-200',
                        expandedModules[module.moduleId] && 'rotate-180'
                      )}
                    />
                  )}
                </div>
              </button>

              {/* Lessons – split into Videos & Notes */}
              {unlocked && expandedModules[module.moduleId] && (
                <div className="bg-gray-50/60">
                  {module.lessons?.length === 0 ? (
                    <div className="px-5 py-2.5 text-xs text-gray-400 italic">No lessons</div>
                  ) : (
                    (() => {
                      const videos = (module.lessons || []).filter((l) => l.contentType === 'VIDEO');
                      const notes = (module.lessons || []).filter((l) => l.contentType === 'PDF' || l.contentType === 'TEXT');
                      return (
                        <div className="divide-y divide-gray-100">
                          {/* Videos */}
                          {videos.length > 0 && (
                            <LessonGroup
                              icon={Video}
                              label="Videos"
                              iconClass="text-indigo-500"
                              labelClass="text-indigo-600"
                              countClass="text-indigo-400"
                              activeColor="bg-indigo-50 text-indigo-700 border-indigo-600"
                              lessons={videos}
                              module={module}
                              activeLesson={activeLesson}
                              setActiveLesson={setActiveLesson}
                              completedLessons={completedLessons}
                              toggleLessonComplete={toggleLessonComplete}
                              lessonIcon={PlayCircle}
                            />
                          )}

                          {/* Notes & Resources */}
                          {notes.length > 0 && (
                            <LessonGroup
                              icon={FileText}
                              label="Notes & Resources"
                              iconClass="text-emerald-500"
                              labelClass="text-emerald-600"
                              countClass="text-emerald-400"
                              activeColor="bg-emerald-50 text-emerald-700 border-emerald-600"
                              lessons={notes}
                              module={module}
                              activeLesson={activeLesson}
                              setActiveLesson={setActiveLesson}
                              completedLessons={completedLessons}
                              toggleLessonComplete={toggleLessonComplete}
                            />
                          )}

                          {/* Quiz button */}
                          <div className="px-5 py-3">
                            {quizUnlocked ? (
                              <Link
                                to={`/student/courses/${courseId}/modules/${module.moduleId}/quiz`}
                                className={cn(
                                  'w-full flex items-center gap-3 px-3 py-2.5 text-sm font-medium rounded-lg border transition-all',
                                  bestScore !== null && bestScore >= 50
                                    ? 'bg-emerald-50 border-emerald-200 text-emerald-700 hover:bg-emerald-100'
                                    : 'bg-white border-gray-200 text-gray-700 hover:border-indigo-300 hover:text-indigo-700 hover:bg-indigo-50/40'
                                )}
                              >
                                {bestScore !== null && bestScore >= 50 ? (
                                  <ClipboardCheck className="h-4 w-4 text-emerald-600" />
                                ) : (
                                  <HelpCircle className="h-4 w-4 text-indigo-500" />
                                )}
                                <span>{bestScore !== null && bestScore >= 50 ? 'Quiz Passed' : 'Take Quiz'}</span>
                                {bestScore !== null && (
                                  <span className={cn(
                                    'ml-auto text-[11px] font-semibold',
                                    bestScore >= 50 ? 'text-emerald-600' : 'text-gray-400'
                                  )}>
                                    {bestScore}%
                                  </span>
                                )}
                              </Link>
                            ) : (
                              <div className="w-full flex items-center gap-3 px-3 py-2.5 text-sm text-gray-400 cursor-not-allowed border border-dashed border-gray-200 rounded-lg bg-white/60">
                                <Lock className="h-4 w-4" />
                                <span>Take Quiz</span>
                                <span className="ml-auto text-[11px]">Complete all lessons first</span>
                              </div>
                            )}
                          </div>
                        </div>
                      );
                    })()
                  )}
                </div>
              )}
            </div>
          );
        })}
      </div>

      {/* Back link */}
      <div className="p-3 border-t border-gray-100 shrink-0 bg-gray-50/60">
        <Link
          to="/student/courses"
          className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 transition-colors"
        >
          <ArrowLeft className="h-4 w-4 mr-1.5" /> All Courses
        </Link>
      </div>
    </aside>
  );
}

// ─── Lesson Group (videos / notes section inside sidebar) ────────────────────

function LessonGroup({
  icon,
  label,
  iconClass,
  labelClass,
  countClass,
  activeColor,
  lessons,
  module,
  activeLesson,
  setActiveLesson,
  completedLessons,
  toggleLessonComplete,
  lessonIcon,
}) {
  const Icon = icon;
  return (
    <div>
      <div className="flex items-center gap-2 px-5 py-2 bg-white/70 border-y border-gray-100">
        <Icon className={cn('h-3.5 w-3.5', iconClass)} />
        <span className={cn('text-[11px] font-semibold uppercase tracking-wide', labelClass)}>{label}</span>
        <span className={cn('text-[11px] font-medium', countClass, 'ml-auto')}>{lessons.length}</span>
      </div>
      {lessons.map((lesson) => {
        const isActive = activeLesson?.lessonId === lesson.lessonId;
        const isDone = completedLessons.has(lesson.lessonId);
        const LessonIcon = lessonIcon || (lesson.contentType === 'PDF' ? File : FileText);
        return (
          <div
            key={lesson.lessonId}
            role="button"
            tabIndex={0}
            onClick={() => setActiveLesson({ ...lesson, moduleName: module.title, moduleId: module.moduleId })}
            onKeyDown={(e) => {
              if (e.key === 'Enter' || e.key === ' ') {
                e.preventDefault();
                setActiveLesson({ ...lesson, moduleName: module.title, moduleId: module.moduleId });
              }
            }}
            className={cn(
              'w-full flex items-center gap-3 px-5 py-2.5 text-sm transition-colors text-left cursor-pointer',
              'focus:outline-none focus-visible:bg-indigo-50/60',
              isActive
                ? `${activeColor} border-l-2`
                : 'text-gray-600 hover:bg-gray-100 border-l-2 border-transparent'
            )}
          >
            <LessonIcon className="h-4 w-4 shrink-0" />
            <span className="truncate flex-1">{lesson.title}</span>
            <button
              onClick={(e) => toggleLessonComplete(lesson.lessonId, e)}
              className="shrink-0 p-0.5 rounded-full hover:bg-gray-200 transition-colors"
              title={isDone ? 'Mark incomplete' : 'Mark complete'}
            >
              {isDone ? (
                <CheckCircle2 className="h-4 w-4 text-emerald-500" />
              ) : (
                <Circle className="h-4 w-4 text-gray-300" />
              )}
            </button>
          </div>
        );
      })}
    </div>
  );
}
