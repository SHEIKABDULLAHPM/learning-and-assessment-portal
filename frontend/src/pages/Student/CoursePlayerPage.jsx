import { useState, useEffect, useMemo, useCallback, useRef } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { BookOpen, Menu, ChevronLeft, ChevronRight, FileText, ArrowLeft } from 'lucide-react';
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

  /** Check if all lessons in a module are completed */
  const areAllLessonsComplete = useCallback((module) => {
    const lessons = module.lessons || [];
    if (lessons.length === 0) return false;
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
    const best = getBestScore(prevModule.moduleId);
    return best !== null && best >= 50;
  }, [course, getBestScore]);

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

  const overallProgress = allLessons.length > 0
    ? Math.round((completedLessons.size / allLessons.length) * 100)
    : 0;

  if (isLoading) {
    return <LoadingSpinner message="Loading course content..." className="h-dvh bg-slate-50" icon={BookOpen} />;
  }

  return (
    <div className="flex h-dvh bg-slate-50 overflow-hidden">
      {/* Sidebar */}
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
        allLessonsCount={allLessons.length}
      />

      {/* Main Content */}
      <main className="flex-1 flex flex-col h-full relative min-w-0">
        {/* Top bar */}
        <div className="h-16 bg-white border-b border-gray-200 px-4 sm:px-6 flex items-center justify-between gap-4 shrink-0">
          <div className="flex items-center gap-3 min-w-0">
            <Button
              variant="ghost"
              size="sm"
              className="md:hidden -ml-1"
              onClick={() => setSidebarOpen(!sidebarOpen)}
            >
              <Menu className="h-5 w-5" />
            </Button>
            <Link
              to="/student/courses"
              className="hidden sm:inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 transition-colors"
            >
              <ArrowLeft className="h-4 w-4 mr-1.5" /> All Courses
            </Link>
            <div className="hidden sm:block h-5 w-px bg-gray-200" />
            <div className="min-w-0">
              <h1 className="text-sm font-semibold text-gray-900 truncate">{course?.title}</h1>
              <div className="flex items-center gap-2 mt-0.5">
                <div className="h-1.5 w-28 bg-gray-100 rounded-full overflow-hidden">
                  <div
                    className="h-full bg-indigo-600 rounded-full transition-all duration-500"
                    style={{ width: `${overallProgress}%` }}
                  />
                </div>
                <span className="text-[11px] font-medium text-gray-400">{overallProgress}% complete</span>
              </div>
            </div>
          </div>
        </div>

        {/* Content area */}
        <div className="flex-1 overflow-hidden bg-slate-900">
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
          <div className="bg-white border-t border-gray-200 px-4 sm:px-6 py-4 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3 shrink-0">
            <div className="min-w-0">
              <h2 className="text-base font-semibold text-gray-900 truncate">{activeLesson.title}</h2>
              <p className="text-sm text-gray-400">{activeLesson.moduleName}</p>
            </div>

            <div className="flex items-center gap-2 shrink-0 w-full sm:w-auto">
              <div className="flex-1 sm:flex-initial">
                {(activeLesson.contentType === 'TEXT' || activeLesson.contentType === 'PDF') && (
                  <Button
                    variant="secondary"
                    size="sm"
                    className="w-full sm:w-auto"
                    onClick={() => setNotesModalOpen(true)}
                  >
                    <FileText className="h-4 w-4" />
                    {activeLesson.contentType === 'PDF' ? 'View PDF' : 'View Notes'}
                  </Button>
                )}
              </div>
              <Button
                variant="secondary"
                size="sm"
                onClick={() => navigateLesson(-1)}
                disabled={currentIndex <= 0 || isNextLessonLocked(-1)}
              >
                <ChevronLeft className="h-4 w-4" /> Prev
              </Button>
              <Button
                size="sm"
                onClick={() => navigateLesson(1)}
                disabled={currentIndex >= allLessons.length - 1 || isNextLessonLocked(1)}
              >
                Next <ChevronRight className="h-4 w-4" />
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
