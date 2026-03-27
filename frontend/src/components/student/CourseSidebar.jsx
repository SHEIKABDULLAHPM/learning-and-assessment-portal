import { Link } from 'react-router-dom';
import {
  PlayCircle, FileText, File, CheckCircle, X, ChevronDown,
  ArrowLeft, Video, HelpCircle, Circle, Lock,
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

  return (
    <aside
      className={cn(
        'bg-white border-r border-gray-200 flex flex-col shrink-0 transition-all duration-300',
        'absolute inset-y-0 z-30 md:relative',
        sidebarOpen ? 'w-80 translate-x-0' : '-translate-x-full md:translate-x-0 md:w-0 md:border-none'
      )}
    >
      {/* Sidebar header */}
      <div className="px-4 py-4 border-b border-gray-200 bg-gray-50 flex items-center justify-between shrink-0">
        <div className="min-w-0">
          <h2 className="font-bold text-gray-900 truncate text-sm">{course?.title}</h2>
          <p className="text-xs text-gray-400 mt-0.5">{allLessonsCount} lessons</p>
        </div>
        <button onClick={() => setSidebarOpen(false)} className="p-1 rounded hover:bg-gray-200 md:hidden">
          <X className="h-5 w-5 text-gray-500" />
        </button>
      </div>

      {/* Module accordion list */}
      <div className="flex-1 overflow-y-auto">
        {course?.modules?.map((module, idx) => {
          const unlocked = isModuleUnlocked(idx);
          const allDone = areAllLessonsComplete(module);
          const quizUnlocked = unlocked && allDone;
          const bestScore = getBestScore(module.moduleId);

          return (
            <div key={module.moduleId} className="border-b border-gray-100">
              {/* Module header */}
              <button
                onClick={() => unlocked && toggleModule(module.moduleId)}
                className={cn(
                  'w-full flex items-center justify-between px-4 py-3 transition-colors text-left',
                  unlocked ? 'hover:bg-gray-50' : 'opacity-60 cursor-not-allowed'
                )}
              >
                <div className="min-w-0 flex items-center gap-2">
                  {!unlocked && <Lock className="h-3.5 w-3.5 text-gray-400 shrink-0" />}
                  <div>
                    <span className="text-xs font-medium text-blue-600">MODULE {idx + 1}</span>
                    <p className="text-sm font-semibold text-gray-800 truncate">{module.title}</p>
                  </div>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  {bestScore !== null && (
                    <span className="text-[11px] font-medium text-gray-500 bg-gray-100 px-1.5 py-0.5 rounded">
                      {bestScore}%
                    </span>
                  )}
                  <span className="text-xs text-gray-400">{module.lessons?.length || 0}</span>
                  {unlocked && (
                    <ChevronDown
                      className={cn(
                        'h-4 w-4 text-gray-400 transition-transform',
                        expandedModules[module.moduleId] && 'rotate-180'
                      )}
                    />
                  )}
                </div>
              </button>

              {/* Lessons – split into Videos & Notes */}
              {unlocked && expandedModules[module.moduleId] && (
                <div className="bg-gray-50/50">
                  {module.lessons?.length === 0 ? (
                    <div className="px-4 py-2 text-xs text-gray-400 italic">No lessons</div>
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
                              colorBg="bg-blue-50/70"
                              colorIcon="text-blue-500"
                              colorLabel="text-blue-600"
                              colorCount="text-blue-400"
                              activeColor="bg-blue-50 text-blue-700 border-blue-600"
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
                              colorBg="bg-green-50/70"
                              colorIcon="text-green-500"
                              colorLabel="text-green-600"
                              colorCount="text-green-400"
                              activeColor="bg-green-50 text-green-700 border-green-600"
                              lessons={notes}
                              module={module}
                              activeLesson={activeLesson}
                              setActiveLesson={setActiveLesson}
                              completedLessons={completedLessons}
                              toggleLessonComplete={toggleLessonComplete}
                            />
                          )}

                          {/* Quiz button */}
                          <div className="px-4 py-3">
                            {quizUnlocked ? (
                              <Link
                                to={`/student/courses/${courseId}/modules/${module.moduleId}/quiz`}
                                className="w-full flex items-center gap-3 px-5 py-2.5 text-sm transition-colors text-left text-gray-600 hover:bg-gray-100 border-l-2 border-transparent"
                              >
                                {bestScore !== null && bestScore >= 50 ? (
                                  <CheckCircle className="h-4 w-4 text-green-600" />
                                ) : (
                                  <HelpCircle className="h-4 w-4" />
                                )}
                                Take Quiz
                                {bestScore !== null && (
                                  <span className={`ml-auto text-[11px] font-medium ${bestScore >= 50 ? 'text-green-600' : 'text-gray-400'}`}>
                                    {bestScore}%
                                  </span>
                                )}
                              </Link>
                            ) : (
                              <div className="w-full flex items-center gap-3 px-5 py-2.5 text-sm text-gray-400 cursor-not-allowed border-l-2 border-transparent">
                                <Lock className="h-4 w-4" />
                                <span>Take Quiz</span>
                                <span className="ml-auto text-[11px] text-gray-400">Complete all lessons first</span>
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
      <div className="p-3 border-t border-gray-200 shrink-0">
        <Link
          to="/student/courses"
          className="inline-flex items-center text-sm text-gray-500 hover:text-gray-700"
        >
          <ArrowLeft className="h-4 w-4 mr-1" /> All Courses
        </Link>
      </div>
    </aside>
  );
}

// ─── Lesson Group (videos / notes section inside sidebar) ────────────────────

function LessonGroup({
  icon,
  label,
  colorBg,
  colorIcon,
  colorLabel,
  colorCount,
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
      <div className={`flex items-center gap-2 px-4 py-1.5 ${colorBg}`}>
        <Icon className={`h-3.5 w-3.5 ${colorIcon}`} />
        <span className={`text-[11px] font-semibold ${colorLabel} uppercase tracking-wide`}>{label}</span>
        <span className={`text-[11px] ${colorCount} ml-auto`}>{lessons.length}</span>
      </div>
      {lessons.map((lesson) => {
        const isActive = activeLesson?.lessonId === lesson.lessonId;
        const isDone = completedLessons.has(lesson.lessonId);
        const LessonIcon = lessonIcon || (lesson.contentType === 'PDF' ? File : FileText);
        return (
          <button
            key={lesson.lessonId}
            onClick={() => setActiveLesson({ ...lesson, moduleName: module.title, moduleId: module.moduleId })}
            className={cn(
              'w-full flex items-center gap-3 px-5 py-2.5 text-sm transition-colors text-left',
              isActive
                ? `${activeColor} border-l-2`
                : 'text-gray-600 hover:bg-gray-100 border-l-2 border-transparent'
            )}
          >
            <LessonIcon className="h-4 w-4 shrink-0" />
            <span className="truncate flex-1">{lesson.title}</span>
            <button
              onClick={(e) => toggleLessonComplete(lesson.lessonId, e)}
              className="shrink-0 p-0.5 rounded hover:bg-gray-200 transition-colors"
              title={isDone ? 'Mark incomplete' : 'Mark complete'}
            >
              {isDone ? (
                <CheckCircle className="h-4 w-4 text-gray-700" />
              ) : (
                <Circle className="h-4 w-4 text-gray-300" />
              )}
            </button>
          </button>
        );
      })}
    </div>
  );
}
