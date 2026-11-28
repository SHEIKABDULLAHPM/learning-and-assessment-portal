import { useState, useEffect, useEffectEvent, useMemo, useCallback, useRef } from 'react';
import { useParams, useOutletContext } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { BookOpen, Menu, ChevronLeft, ChevronRight, FileText, PanelLeft, Clock } from 'lucide-react';
import api from '../../lib/axios';
import { getCompletedLessonsKey, cn } from '../../lib/utils';
import { useAuth } from '../../hooks/useAuth';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ContentRenderer from '../../components/student/ContentRenderer';
import NotesDownloadModal from '../../components/student/NotesDownloadModal';
import CourseSidebar from '../../components/student/CourseSidebar';
import BookedSlotSidePanel from '../../components/student/BookedSlotSidePanel';
import StudentSlotAttendanceFullScreen from '../../components/student/StudentSlotAttendanceFullScreen';
import AssessmentBookingModal from '../../components/student/AssessmentBookingModal';
import Button from '../../components/ui/Button';

export default function CoursePlayerPage() {
  const { courseId } = useParams();
  const queryClient = useQueryClient();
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

  // Load server-persisted progress and merge with the localStorage cache.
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
      api.put(`/lessons/${lessonId}/progress`, { completed: completing })
        .then(() => {
          queryClient.invalidateQueries({ queryKey: ['course-levels', courseId] });
        })
        .catch(() => {});
    }
  }, [userId, courseId, queryClient]);

  // Fetch course structure
  const { data: course, isLoading, isError, refetch } = useQuery({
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

  const targetLevelId =
    courseLevelsData?.levels?.find((l) => l.assessmentStatus === 'ELIGIBLE' || l.assessmentStatus === 'BOOKING_REQUIRED' || l.assessmentStatus === 'IN_PROGRESS' || l.levelStatus === 'IN_PROGRESS')?.levelId ||
    courseLevelsData?.levels?.find((l) => l.levelStatus !== 'LOCKED')?.levelId ||
    courseLevelsData?.levels?.[0]?.levelId ||
    course?.modules?.[0]?.level?.levelId ||
    course?.modules?.[0]?.levelId ||
    null;

  // Fetch assessment & booking status for the level.
  //
  // The notice window (past-slot panel → re-open Slot Booking) is computed by the
  // backend from the slot end + the Admin-configured notice hours, so this page never
  // derives an expiry itself — it just re-reads. While a notice is running the query
  // refetches on a schedule derived from the backend's OWN remaining-seconds count
  // (coarse until the last minute, then quick), so the panel clears and booking
  // re-opens without a page refresh. No notice ⇒ no polling.
  const { data: assessmentData } = useQuery({
    queryKey: ['level-assessment', targetLevelId],
    queryFn: async () => {
      if (!targetLevelId) return null;
      const res = await api.get(`/student/levels/${targetLevelId}/assessment`);
      return res.data;
    },
    enabled: !!targetLevelId,
    refetchInterval: (query) => {
      const data = query.state.data;
      if (data?.isBookingCooldownActive) {
        const remaining = Number(
          data.noticeRemainingSeconds ?? data.cooldownRemainingSeconds ?? 0
        );
        return remaining > 0 && remaining <= 60 ? 5000 : 30000;
      }
      if (data?.assessmentStatus === 'BOOKED') {
        // While booked, poll periodically so staff removals, cancellations,
        // or slot updates reflect live without a page refresh.
        return 15000;
      }
      return false;
    },
    refetchIntervalInBackground: false,
  });

  const isBookingCooldownActive = Boolean(assessmentData?.isBookingCooldownActive);

  // assessmentData is the authoritative, server-reconciled read for THIS level, so it
  // wins whenever it has loaded. The course-levels payload is only a fallback before
  // that — an assessmentStatus of BOOKED still cached there used to keep this true
  // after the notice ended, pinning the past-slot panel open and the Book button shut
  // until a hard refresh.
  const isAssessmentBooked =
    (assessmentData
      ? assessmentData.assessmentStatus === 'BOOKED' ||
        Boolean(assessmentData.bookingStartDateTime)
      : courseLevelsData?.levels?.some((l) => l.assessmentStatus === 'BOOKED')) &&
    !isBookingCooldownActive;

  const isAttendedPreviousAssessment = Boolean(
    assessmentData?.hasAttendedPreviousAssessment ||
    assessmentData?.cooldownReason === 'FAILED'
  );

  // Previous Slot Details: Display Previous Slot Details ONLY if the student did not attend
  // the previously booked assessment. If the student attended (regardless of pass/fail), do not display.
  const showPastSlot =
    isBookingCooldownActive &&
    assessmentData?.cooldownReason === 'NOT_ATTENDED' &&
    !isAttendedPreviousAssessment &&
    Boolean(
      assessmentData?.pastBookingStartDateTime ||
      assessmentData?.bookingStartDateTime
    );

  const shouldShowSlotPanel = isAssessmentBooked || showPastSlot;

  // Notification informing the student that they cannot book the same course again for 12 hours
  // if they attended the assessment (regardless of whether they passed or failed).
  const showAttended12hCooldownNotice = Boolean(
    (isBookingCooldownActive && assessmentData?.cooldownReason === 'FAILED') ||
    assessmentData?.attendedCooldownActive ||
    (isAttendedPreviousAssessment && isBookingCooldownActive)
  );

  const [showSlotDetailsPanel, setShowSlotDetailsPanel] = useState(false);
  const [isBookingModalOpen, setIsBookingModalOpen] = useState(false);
  const [currentTimestamp, setCurrentTimestamp] = useState(() => Date.now());

  // Continuously poll time every second to detect when slot test assessment time arrives
  useEffect(() => {
    const timer = setInterval(() => {
      setCurrentTimestamp(Date.now());
    }, 1000);
    return () => clearInterval(timer);
  }, []);

  const bookingStartDateTime = assessmentData?.bookingStartDateTime;
  const slotStartTimestamp = useMemo(() => {
    if (!isAssessmentBooked || !bookingStartDateTime) return null;
    const normalized = bookingStartDateTime.replace(' ', 'T');
    const d = new Date(normalized);
    return isNaN(d.getTime()) ? null : d.getTime();
  }, [isAssessmentBooked, bookingStartDateTime]);

  const isSlotTimeReached = Boolean(
    isAssessmentBooked &&
    slotStartTimestamp &&
    currentTimestamp >= slotStartTimestamp
  );

  // Automatically manage sidebar and slot details panel based on active booking or 1-day cooldown past slot.
  // Routed through an effect event so the effect itself stays free of
  // synchronous setState calls.
  const syncSlotPanels = useEffectEvent((showPanel) => {
    if (showPanel) {
      setSidebarOpen(false);
      setShowSlotDetailsPanel(true);
    } else {
      // Cooldown completed / not booked -> remove slot details panel
      setShowSlotDetailsPanel(false);
    }
  });
  useEffect(() => {
    if (assessmentData !== undefined || courseLevelsData !== undefined) {
      syncSlotPanels(shouldShowSlotPanel);
    }
  }, [assessmentData, courseLevelsData, shouldShowSlotPanel]);

  /** All learning modules in an enrolled course are freely accessible and unlocked */
  const isModuleUnlocked = useCallback(() => true, []);

  // Flatten all lessons for prev/next navigation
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
      if (allLessons.length > 0) {
        setActiveLesson(allLessons[0]);
      }
    }
  }, [course, activeLesson, allLessons]);

  const toggleModule = (moduleId) => {
    setExpandedModules((prev) => ({ ...prev, [moduleId]: !prev[moduleId] }));
  };

  /** Check whether the next lesson is locked (always false since all learning modules are unlocked) */
  const isNextLessonLocked = useCallback(() => false, []);

  const navigateLesson = (direction) => {
    const newIndex = currentIndex + direction;
    if (newIndex < 0 || newIndex >= allLessons.length) return;

    const target = allLessons[newIndex];

    // Auto-mark current lesson as completed when navigating forward
    if (direction > 0 && activeLesson) {
      setCompletedLessons((prev) => {
        const next = new Set(prev);
        next.add(activeLesson.lessonId);
        return next;
      });
      if (userId) {
        api.put(`/lessons/${activeLesson.lessonId}/progress`, { completed: true })
          .then(() => {
            queryClient.invalidateQueries({ queryKey: ['course-levels', courseId] });
          })
          .catch(() => {});
      }
    }
    setActiveLesson(target);
  };

  const { setHeaderExtra } = useOutletContext() || {};

  // Accurately count only completed lessons that belong to the current course/level
  const completedCount = useMemo(() => {
    if (!allLessons.length) return 0;
    return allLessons.filter((l) => completedLessons.has(l.lessonId)).length;
  }, [allLessons, completedLessons]);

  const overallProgress = allLessons.length > 0
    ? Math.round((completedCount / allLessons.length) * 100)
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

        <div className="h-4 w-px bg-slate-200 shrink-0 hidden sm:block" />

        {/* Course Title + Progress Bar */}
        <div className="flex items-center gap-3 sm:gap-4 min-w-0 flex-1">
          <div className="min-w-0">
            <h1 className="text-xs sm:text-sm font-bold text-slate-900 truncate leading-tight">
              {course?.title || 'Loading course...'}
            </h1>
            <span className="text-[11px] font-medium text-slate-500 hidden sm:block leading-none mt-0.5">
              {allLessons.length > 0 ? `${completedCount} of ${allLessons.length} lessons` : ''}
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
  }, [setHeaderExtra, course?.title, completedCount, allLessons.length, overallProgress, sidebarOpen, courseId]);

  // Clean up layout header only when navigating away
  useEffect(() => {
    return () => {
      if (setHeaderExtra) setHeaderExtra(null);
    };
  }, [setHeaderExtra]);

  if (isLoading) {
    return <LoadingSpinner message="Loading course content..." className="h-full bg-slate-50" icon={BookOpen} />;
  }

  if (isError) {
    return (
      <div className="flex flex-col items-center justify-center h-full bg-slate-50 p-6 text-center">
        <div className="h-14 w-14 rounded-2xl bg-rose-50 border border-rose-200 flex items-center justify-center mb-3 text-rose-500">
          <BookOpen className="h-7 w-7" />
        </div>
        <h2 className="text-base font-bold text-slate-800 mb-1">Failed to load course content</h2>
        <p className="text-xs text-slate-500 max-w-sm mb-4">
          There was an issue fetching the modules and lessons for this course.
        </p>
        <Button onClick={() => refetch()} size="sm">
          Retry
        </Button>
      </div>
    );
  }

  if (isSlotTimeReached) {
    return (
      <StudentSlotAttendanceFullScreen
        assessmentData={assessmentData}
        course={course}
      />
    );
  }

  return (
    <div className="flex flex-1 h-full w-full bg-slate-50 overflow-hidden min-h-0">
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
        allLessonsCount={allLessons.length}
        courseLevelsData={courseLevelsData}
        assessmentData={assessmentData}
        isAssessmentBooked={isAssessmentBooked}
        onOpenBookingModal={() => setIsBookingModalOpen(true)}
        onToggleSlotPanel={() => setShowSlotDetailsPanel((prev) => !prev)}
      />

      {/* Main Content (Video Area - dynamically reduces width when right panel is open) */}
      <main className="flex-1 flex flex-col relative min-w-0 min-h-0 overflow-hidden transition-all duration-300 ease-in-out">
        {/* 12-Hour Cooldown Notification for Attended Assessment */}
        {showAttended12hCooldownNotice && (
          <div className="bg-amber-50 border-b border-amber-200/90 px-4 sm:px-6 py-2.5 flex items-center justify-between gap-3 shrink-0 z-10 animate-fadeIn">
            <div className="flex items-center gap-2.5 min-w-0">
              <div className="h-6 w-6 rounded-lg bg-amber-100 flex items-center justify-center text-amber-700 shrink-0">
                <Clock className="h-3.5 w-3.5" />
              </div>
              <p className="text-xs font-semibold text-amber-900 leading-tight">
                You attended the assessment. You cannot book the same course again for the next 12 hours.
              </p>
            </div>
          </div>
        )}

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
          <div className="bg-white border-t border-gray-200 px-4 sm:px-6 py-3 flex flex-wrap sm:flex-nowrap items-center justify-between gap-3 min-h-[64px] shrink-0 z-10">
            <div className="min-w-0 flex-1">
              <h2 className="text-sm sm:text-base font-semibold text-gray-900 truncate leading-tight">{activeLesson.title}</h2>
              <p className="text-xs text-gray-400 truncate mt-0.5">{activeLesson.moduleName}</p>
            </div>

            <div className="flex items-center gap-2 shrink-0 whitespace-nowrap">
              {(activeLesson.contentType === 'TEXT' || activeLesson.contentType === 'PDF') && (
                <Button
                  variant="secondary"
                  size="sm"
                  onClick={() => setNotesModalOpen(true)}
                >
                  <FileText className="h-4 w-4" />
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

      {/* Right-Side Booked Slot Details Panel */}
      {showSlotDetailsPanel && shouldShowSlotPanel && (
        <BookedSlotSidePanel
          assessmentData={assessmentData}
          course={course}
          isSlotTimeReached={isSlotTimeReached}
        />
      )}

      {/* Available Slots Booking Modal */}
      <AssessmentBookingModal
        isOpen={isBookingModalOpen}
        onClose={() => setIsBookingModalOpen(false)}
        courseId={courseId}
        levelId={targetLevelId}
        onSlotBooked={() => {
          setSidebarOpen(false);
          setShowSlotDetailsPanel(true);
          queryClient.invalidateQueries({ queryKey: ['level-assessment', targetLevelId] });
          queryClient.invalidateQueries({ queryKey: ['course-levels', courseId] });
          queryClient.invalidateQueries({ queryKey: ['level-assessment'] });
        }}
      />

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
