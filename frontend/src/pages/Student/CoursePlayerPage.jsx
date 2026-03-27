import { useState, useEffect, useMemo, useCallback } from 'react';
import { useParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { BookOpen, Menu, ChevronLeft, ChevronRight, FileText } from 'lucide-react';
import api from '../../lib/axios';
import { getCompletedLessonsKey } from '../../lib/utils';
import { useAuth } from '../../hooks/useAuth';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ContentRenderer from '../../components/student/ContentRenderer';
import NotesDownloadModal from '../../components/student/NotesDownloadModal';
import CourseSidebar from '../../components/student/CourseSidebar';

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

  // Persist completed lessons to localStorage
  useEffect(() => {
    if (userId) {
      localStorage.setItem(getCompletedLessonsKey(courseId, userId), JSON.stringify([...completedLessons]));
    }
  }, [completedLessons, courseId, userId]);

  const toggleLessonComplete = useCallback((lessonId, e) => {
    e.stopPropagation();
    setCompletedLessons((prev) => {
      const next = new Set(prev);
      if (next.has(lessonId)) next.delete(lessonId);
      else next.add(lessonId);
      return next;
    });
  }, []);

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

  if (isLoading) {
    return <LoadingSpinner message="Loading course content..." className="h-screen" icon={BookOpen} />;
  }

  return (
    <div className="flex h-screen bg-gray-100 overflow-hidden">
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
        {/* Mobile toggle */}
        <button
          onClick={() => setSidebarOpen(!sidebarOpen)}
          className="absolute top-3 left-3 z-20 bg-white p-2 rounded-lg shadow-md border border-gray-200 md:hidden"
        >
          <Menu className="h-5 w-5 text-gray-700" />
        </button>

        {/* Content area */}
        <div className="flex-1 overflow-auto bg-gray-900">
          {activeLesson ? (
            <ContentRenderer lesson={activeLesson} />
          ) : (
            <div className="flex flex-col items-center justify-center h-full text-gray-400">
              <BookOpen className="h-12 w-12 mb-2" />
              <p>Select a lesson to begin</p>
            </div>
          )}
        </div>

        {/* Bottom bar: lesson info + navigation */}
        {activeLesson && (
          <div className="bg-white border-t border-gray-200 px-4 sm:px-6 py-4 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3 shrink-0">
            <div className="min-w-0">
              <h2 className="text-lg font-bold text-gray-900 truncate">{activeLesson.title}</h2>
              <p className="text-sm text-gray-400">{activeLesson.moduleName}</p>
            </div>

            <div className="flex items-center gap-2 shrink-0">
              {(activeLesson.contentType === 'TEXT' || activeLesson.contentType === 'PDF') && (
                <button
                  onClick={() => setNotesModalOpen(true)}
                  className="inline-flex items-center px-3 py-2 text-sm border border-gray-200 rounded-lg hover:bg-gray-50 text-gray-700"
                >
                  <FileText className="h-4 w-4 mr-1.5" />
                  {activeLesson.contentType === 'PDF' ? 'View PDF' : 'View Notes'}
                </button>
              )}
              <button
                onClick={() => navigateLesson(-1)}
                disabled={currentIndex <= 0 || isNextLessonLocked(-1)}
                className="inline-flex items-center px-3 py-2 text-sm border border-gray-200 rounded-lg hover:bg-gray-50 disabled:opacity-40 disabled:cursor-not-allowed text-gray-700"
              >
                <ChevronLeft className="h-4 w-4 mr-1" /> Prev
              </button>
              <button
                onClick={() => navigateLesson(1)}
                disabled={currentIndex >= allLessons.length - 1 || isNextLessonLocked(1)}
                className="inline-flex items-center px-3 py-2 text-sm bg-blue-600 text-white rounded-lg hover:bg-blue-700 disabled:opacity-40 disabled:cursor-not-allowed"
              >
                Next <ChevronRight className="h-4 w-4 ml-1" />
              </button>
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
