import { useState, useEffect, useMemo, useCallback, useRef } from 'react';
import { useParams, Link, useLocation, useOutletContext } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { BookOpen, Menu, ChevronLeft, ChevronRight, FileText, ArrowLeft, PanelLeft } from 'lucide-react';
import api from '../../lib/axios';
import { getCompletedLessonsKey, cn } from '../../lib/utils';
import { useAuth } from '../../hooks/useAuth';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ContentRenderer from '../../components/student/ContentRenderer';
import NotesDownloadModal from '../../components/student/NotesDownloadModal';
import CourseSidebar from '../../components/student/CourseSidebar';
import Button from '../../components/ui/Button';

export default function CoursePlayerPage() {
  const { courseId } = useParams();
  const location = useLocation();
  const isMyCourses = location.pathname.includes('/my-courses');
  const backPath = isMyCourses ? '/student/my-courses' : '/student/courses';
  const backLabel = isMyCourses ? 'My Courses' : 'All Courses';
  const { user } = useAuth();
  const userId = user?.userId;
  const [activeLesson, setActiveLesson] = useState(null);
  const [sidebarOpen, setSidebarOpen] = useState(true);
  const [notesModalOpen, setNotesModalOpen] = useState(false);
  const [expandedModules, setExpandedModules] = useState({});
  const [completedLessons, setCompletedLessons] = useState(() => {
    try {
      const saved = localStorage.getItem(getCompletedLessonsKey(courseId, userId));
      return saved ? new Set(JSON.parse(saved)) : new Set();
    } catch { return new Set(); }
  });

  // Mirror of completedLessons for read access outside the state updater.
  const completedLessonsRef = useRef(completedLessons);
  useEffect(() => { completedLessonsRef.current = completedLessons; });

  // Persist completed lessons to localStorage (offline fallback cache)
  useEffect(() => {
    if (userId) {
      localStorage.setItem(getCompletedLessonsKey(courseId, userId), JSON.stringify([...completedLessons]));
    }
  }, [completedLessons, courseId, userId]);

  // Load server-persisted progress and merge with the localStorage cache. The
  // server is the source of truth; any completions that exist only locally
  // (e.g. made while offline) are pushed up in the background so the two
  // converge. If the server is unreachable, the local cache simply stays put.
  useEffect(() => {
    if (!userId || !courseId) return;
    let cancelled = false;
    (async () => {
      try {
        const res = await api.get(`/courses/${courseId}/lesson-progress`);
        if (cancelled) return;
        const serverSet = new Set(res.data || []);
        setCompletedLessons((prev) => new Set([...prev, ...serverSet]));
        // Best-effort convergence for offline-made completions (idempotent).
        let local;
        try {
          local = new Set(JSON.parse(localStorage.getItem(getCompletedLessonsKey(courseId, userId)) || '[]'));
        } catch { local = new Set(); }
        local.forEach((id) => {
          if (!serverSet.has(id)) {
            api.put(`/lessons/${id}/progress`, { completed: true }).catch(() => {});
          }
        });
      } catch {
        // Offline / backend down: keep the localStorage fallback as-is.
      }
    })();
    return () => { cancelled = true; };
  }, [courseId, userId]);

  const toggleLessonComplete = useCallback((lessonId, e) => {
    e.stopPropagation();
    const completing = !completedLessonsRef.current.has(lessonId);
    setCompletedLessons((prev) => {
      const next = new Set(prev);
      if (completing) next.add(lessonId);
      else next.delete(lessonId);
      return next;
    });
    if (userId) {
      // Best-effort sync; localStorage (persisted by the effect above) remains
      // the offline fallback if this request fails.
      api.put(`/lessons/${lessonId}/progress`, { completed: completing }).catch(() => {});
    }
  }, [userId]);

  // Fetch course structure
  const { data: course, isLoading } = useQuery({
    queryKey: ['course-player', courseId],
    queryFn: async () => {
      const courseRes = await api.get(`/courses/${courseId}`);
      const modulesRes = await api.get(`/courses/${courseId}/modules`);
      return { ...courseRes.data, modules: modulesRes.data };
    },
  });

  // Fetch course levels (for level ID and assessment status)
  const { data: courseLevelsData } = useQuery({
    queryKey: ['course-levels', courseId],
    queryFn: () => api.get(`/student/courses/${courseId}/levels`).then((r) => r.data).catch(() => null),
    enabled: !!courseId,
  });

  // Fetch quiz attempts for all modules to determine module unlock status
  const { data: moduleAttempts = {} } = useQuery({
    queryKey: ['course-module-attempts', courseId, userId],
    queryFn: async () => {
      if (!course?.modules || !userId) return {};
      const results = {};
      for (const mod of course.modules) {
        try {
          const res = await api.get(`/modules/${mod.moduleId}/quizzes/attempts`, {
            params: { userId: parseInt(userId) },
          });
          results[mod.moduleId] = res.data || [];
        } catch {
          results[mod.moduleId] = [];
        }
      }
      return results;
    },
    enabled: !!course?.modules && !!userId,
    retry: false,
    refetchOnWindowFocus: false,
  });

  // Fetch published quizzes for all course modules (single source of truth from backend)
  const { data: moduleQuizzes = {} } = useQuery({
    queryKey: ['course-module-quizzes', courseId],
    queryFn: async () => {
      if (!course?.modules) return {};
      const results = {};
      await Promise.all(
        course.modules.map(async (mod) => {
          try {
            const res = await api.get(`/modules/${mod.moduleId}/quizzes`);
            results[mod.moduleId] = res.data || [];
          } catch {
            results[mod.moduleId] = [];
          }
        })
      );
      return results;
    },
    enabled: !!course?.modules,
    retry: false,
    refetchOnWindowFocus: false,
  });

  /** Check if all lessons in a module are completed */
  const areAllLessonsComplete = useCallback((module) => {
    const lessons = module.lessons || [];
    if (lessons.length === 0) return true;
    return lessons.every((l) => completedLessons.has(l.lessonId));
  }, [completedLessons]);

  /** Get best quiz percentage for a module */
  const getBestScore = useCallback((moduleId) => {
    const attempts = moduleAttempts[moduleId] || [];
    if (attempts.length === 0) return null;
    return Math.max(...attempts.map((a) => a.percentage));
  }, [moduleAttempts]);

  /** Check if a module is unlocked */
  const isModuleUnlocked = useCallback((moduleIndex) => {
    if (moduleIndex === 0) return true;
    const prevModule = course?.modules?.[moduleIndex - 1];
    if (!prevModule) return false;

    // All lessons in previous module must be complete
    if (!areAllLessonsComplete(prevModule)) return false;

    // If previous module has a published quiz, it must be passed
    const prevQuizzes = moduleQuizzes[prevModule.moduleId] || [];
    const publishedQuiz = prevQuizzes.find((q) => q.published !== false);
    if (!publishedQuiz) {
      // No published quiz for previous module -> lesson completion unlocks the next module
      return true;
    }

    const best = getBestScore(prevModule.moduleId);
    const passPercent = publishedQuiz.passingPercentage || 50;
    return best !== null && best >= passPercent;
  }, [course, areAllLessonsComplete, moduleQuizzes, getBestScore]);

  // Flatten all lessons for prev/next navigation (include moduleIndex for lock checks)
  const allLessons = useMemo(() => {
    if (!course?.modules) return [];
    return course.modules.flatMap((mod, modIdx) =>
      (mod.lessons || []).map((lesson) => ({ ...lesson, moduleName: mod.title, moduleId: mod.moduleId, moduleIndex: modIdx }))
    );
  }, [course]);

  const currentIndex = allLessons.findIndex((l) => l.lessonId === activeLesson?.lessonId);

  // Set first lesson active on load & expand all modules
  useEffect(() => {
    if (course?.modules?.length && !activeLesson) {
      const initial = {};
      course.modules.forEach((m) => { initial[m.moduleId] = true; });
      // eslint-disable-next-line react-hooks/set-state-in-effect
      setExpandedModules(initial);
      if (course.modules[0].lessons?.length) {
        const first = course.modules[0].lessons[0];
        setActiveLesson({ ...first, moduleName: course.modules[0].title, moduleId: course.modules[0].moduleId });
      }
    }
  }, [course, activeLesson]);

  const toggleModule = (moduleId) => {
    setExpandedModules((prev) => ({ ...prev, [moduleId]: !prev[moduleId] }));
  };

  /** Check whether the next lesson (in the given direction) lives in a locked module */
  const isNextLessonLocked = useCallback((direction) => {
    const newIndex = currentIndex + direction;
    if (newIndex < 0 || newIndex >= allLessons.length) return false;
    const target = allLessons[newIndex];
    return !isModuleUnlocked(target.moduleIndex);
  }, [currentIndex, allLessons, isModuleUnlocked]);

  const navigateLesson = (direction) => {
    const newIndex = currentIndex + direction;
    if (newIndex < 0 || newIndex >= allLessons.length) return;

    // Block navigation into a locked module
    const target = allLessons[newIndex];
    if (!isModuleUnlocked(target.moduleIndex)) return;

    // Auto-mark current lesson as completed when navigating forward
    if (direction > 0 && activeLesson) {
      setCompletedLessons((prev) => {
        const next = new Set(prev);
        next.add(activeLesson.lessonId);
        return next;
      });
    }
    setActiveLesson(target);
  };

  const { setHeaderExtra } = useOutletContext() || {};

  const overallProgress = allLessons.length > 0
    ? Math.round((completedLessons.size / allLessons.length) * 100)
    : 0;

  // Push course title and progress into top layout header to fill empty space seamlessly
  useEffect(() => {
    if (!setHeaderExtra) return;

    setHeaderExtra(
      <div className="flex items-center gap-2.5 sm:gap-3 min-w-0 flex-1">
        {/* Collapse sidebar button (available on both desktop and mobile) */}
        <button
          type="button"
          onClick={() => setSidebarOpen((v) => !v)}
          className={cn(
            'inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-xl border text-xs font-semibold transition-all duration-200 shrink-0 cursor-pointer',
            sidebarOpen
              ? 'bg-slate-100/90 border-slate-200 text-slate-700 hover:bg-slate-200 hover:text-slate-900'
              : 'bg-indigo-50 border-indigo-200 text-indigo-700 hover:bg-indigo-100'
          )}
          title={sidebarOpen ? 'Collapse modules sidebar' : 'Expand modules sidebar'}
          aria-label={sidebarOpen ? 'Collapse sidebar' : 'Expand sidebar'}
        >
          <PanelLeft className={cn('h-4 w-4 transition-transform duration-200', !sidebarOpen && 'rotate-180')} />
          <span className="hidden md:inline">{sidebarOpen ? 'Collapse' : 'Expand'}</span>
        </button>

        {/* Back Link to My Courses / All Courses */}
        <Link
          to={backPath}
          className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl text-xs sm:text-sm font-semibold text-slate-700 bg-slate-100 hover:bg-indigo-50 hover:text-indigo-600 border border-slate-200/80 transition-colors shrink-0"
          title={`Back to ${backLabel}`}
        >
          <ArrowLeft className="h-4 w-4 shrink-0" />
          <span>Back to {backLabel}</span>
        </Link>

        <div className="h-4 w-px bg-slate-200 shrink-0 hidden sm:block" />

        {/* Course Title + Progress Bar */}
        <div className="flex items-center gap-3 sm:gap-4 min-w-0 flex-1">
          <div className="min-w-0">
            <h1 className="text-xs sm:text-sm font-bold text-slate-900 truncate leading-tight">
              {course?.title || 'Loading course...'}
            </h1>
            <span className="text-[11px] font-medium text-slate-500 hidden sm:block leading-none mt-0.5">
              {completedLessons.size} of {allLessons.length} lessons
            </span>
          </div>

          <div className="flex items-center gap-2 shrink-0 ml-auto sm:ml-0">
            <div className="h-2 w-20 sm:w-28 bg-slate-100 rounded-full overflow-hidden border border-slate-200/80">
              <div
                className="h-full bg-gradient-to-r from-indigo-500 to-indigo-600 rounded-full transition-all duration-500"
                style={{ width: `${overallProgress}%` }}
              />
            </div>
            <span className="text-[11px] font-bold text-indigo-600">
              {overallProgress}%
            </span>
          </div>
        </div>
      </div>
    );
  }, [setHeaderExtra, backPath, backLabel, course?.title, completedLessons.size, allLessons.length, overallProgress, sidebarOpen, courseId]);

  // Clean up layout header only when navigating away
  useEffect(() => {
    return () => {
      if (setHeaderExtra) setHeaderExtra(null);
    };
  }, [setHeaderExtra]);

  if (isLoading) {
    return <LoadingSpinner message="Loading course content..." className="h-full bg-slate-50" icon={BookOpen} />;
  }

  return (
    <div className="flex h-full w-full bg-slate-50 overflow-hidden min-h-0">
      {/* Mobile backdrop for CourseSidebar */}
      {sidebarOpen && (
        <div
          className="fixed inset-0 z-20 bg-slate-900/50 backdrop-blur-xs md:hidden"
          onClick={() => setSidebarOpen(false)}
          aria-hidden="true"
        />
      )}

      {/* Sidebar - permanently stable and visible on desktop */}
      <CourseSidebar
        course={course}
        activeLesson={activeLesson}
        setActiveLesson={setActiveLesson}
        sidebarOpen={sidebarOpen}
        setSidebarOpen={setSidebarOpen}
        expandedModules={expandedModules}
        toggleModule={toggleModule}
        completedLessons={completedLessons}
        toggleLessonComplete={toggleLessonComplete}
        isModuleUnlocked={isModuleUnlocked}
        areAllLessonsComplete={areAllLessonsComplete}
        getBestScore={getBestScore}
        moduleQuizzes={moduleQuizzes}
        allLessonsCount={allLessons.length}
        courseLevelsData={courseLevelsData}
        backPath={backPath}
        backLabel={backLabel}
      />

      {/* Main Content */}
      <main className="flex-1 flex flex-col h-full relative min-w-0 min-h-0 overflow-hidden">
        {/* Content area */}
        <div className="flex-1 overflow-hidden bg-slate-900 min-h-0 relative flex items-center justify-center">
          {activeLesson ? (
            <ContentRenderer lesson={activeLesson} />
          ) : (
            <div className="flex flex-col items-center justify-center h-full text-slate-400">
              <div className="h-16 w-16 rounded-2xl bg-slate-800 flex items-center justify-center mb-4">
                <BookOpen className="h-8 w-8 text-slate-500" />
              </div>
              <p className="font-medium">Select a lesson to begin</p>
            </div>
          )}
        </div>

        {/* Bottom bar: lesson info + navigation */}
        {activeLesson && (
          <div className="bg-white border-t border-gray-200 px-4 sm:px-6 py-3 sm:py-3.5 flex items-center justify-between gap-3 shrink-0 z-10">
            <div className="min-w-0">
              <h2 className="text-sm sm:text-base font-semibold text-gray-900 truncate leading-tight">{activeLesson.title}</h2>
              <p className="text-xs text-gray-400 truncate mt-0.5">{activeLesson.moduleName}</p>
            </div>

            <div className="flex items-center gap-2 shrink-0">
              {(activeLesson.contentType === 'TEXT' || activeLesson.contentType === 'PDF') && (
                <Button
                  variant="secondary"
                  size="sm"
                  onClick={() => setNotesModalOpen(true)}
                >
                  <FileText className="h-4 w-4 mr-1.5" />
                  <span className="hidden sm:inline">{activeLesson.contentType === 'PDF' ? 'View PDF' : 'View Notes'}</span>
                  <span className="sm:hidden">{activeLesson.contentType === 'PDF' ? 'PDF' : 'Notes'}</span>
                </Button>
              )}
              <Button
                variant="secondary"
                size="sm"
                onClick={() => navigateLesson(-1)}
                disabled={currentIndex <= 0 || isNextLessonLocked(-1)}
              >
                <ChevronLeft className="h-4 w-4 mr-1" /> Prev
              </Button>
              <Button
                size="sm"
                onClick={() => navigateLesson(1)}
                disabled={currentIndex >= allLessons.length - 1 || isNextLessonLocked(1)}
              >
                Next <ChevronRight className="h-4 w-4 ml-1" />
              </Button>
            </div>
          </div>
        )}
      </main>

      {/* Notes Modal */}
      {activeLesson && (
        <NotesDownloadModal
          isOpen={notesModalOpen}
          onClose={() => setNotesModalOpen(false)}
          lesson={activeLesson}
        />
      )}
    </div>
  );
}
