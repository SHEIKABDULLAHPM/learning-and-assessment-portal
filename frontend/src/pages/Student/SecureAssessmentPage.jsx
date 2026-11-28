import { useState, useCallback, useEffect, useRef, useMemo } from "react";
import { useParams, useNavigate, useLocation } from "react-router-dom";
import { useQuery, useMutation } from "@tanstack/react-query";
import {
  Play,
  Send,
  LogOut,
  ChevronLeft,
  ChevronRight,
  Shield,
  Code2,
  AlertTriangle,
  Maximize2,
  Minimize2,
  RefreshCw,
  XCircle,
  Sun,
  Moon,
  Bookmark,
  Eye,
  Grid3x3,
  Save,
  CheckCircle2,
  User,
  GraduationCap,
  ListChecks,
  ShieldCheck,
  Clock,
  Layers,
  SquareTerminal,
  BarChart3,
  ChevronDown,
} from "lucide-react";
import Editor from "@monaco-editor/react";
import { useAuth } from "../../hooks/useAuth";
import useSecureExam from "../../hooks/useSecureExam";
import useProctoring from "../../hooks/useProctoring";
import {
  getAssessment,
  getAssessmentProctoringPolicy,
  getAssessmentResult,
  getMyAssessmentQuestions,
  runAssessmentCode,
  submitAssessmentCode,
  finishAssessment,
  saveMcqAnswer,
  saveScriptAnswer,
  stopLinuxEnvironment,
  getLinuxProgress,
  getSectionProgress,
  evaluateLinuxProgress,
  getAssessmentSectionTimes,
  enterAssessmentSection,
  heartbeatAssessmentSection,
  leaveAssessmentSection,
} from "../../features/assessment/assessmentService";
import { getProfile } from "../../features/user/userService";
import { POPULAR_LANGUAGES } from "../../features/coding/codeService";
import { DEFAULT_STARTER_CODE } from "../../features/coding/practice";
import {
  isAiProctoringEnabled,
  buildAssessmentRules,
} from "../../features/proctoring/proctoringPolicy";
import {
  releaseAllMediaStreams,
  ensureCameraPermission,
  ensureScreenPermission,
  getMediaStreams,
} from "../../features/proctoring/mediaSessionManager";
import { getMyActiveSession } from "../../features/proctoring/proctoringService";
import LoadingSpinner from "../../components/common/LoadingSpinner";
import Modal from "../../components/ui/Modal";
import ExamTimer from "../../components/assessment/ExamTimer";
import AssessmentQuestionPanel from "../../components/assessment/AssessmentQuestionPanel";
import AssessmentOutputPanel from "../../components/assessment/AssessmentOutputPanel";
import QuestionNavigator from "../../components/assessment/QuestionNavigator";
import McqAnswerPanel from "../../components/assessment/McqAnswerPanel";
import ScriptAnswerPanel from "../../components/assessment/ScriptAnswerPanel";
import LinuxTerminalPanel from "../../components/assessment/LinuxTerminalPanel";
import {
  LinuxProgressSummary,
  LinuxQuestionStatusBar,
  LinuxStatusBadge,
} from "../../components/assessment/LinuxProgress";
import toast from "react-hot-toast";
import { cn } from "../../lib/utils";
import { assetUrl } from "../../lib/assets";
import DesktopOnlyGate from "../../components/common/DesktopOnlyGate";

const VIOLATION_TYPE_MAP = {
  "tab-switch": "Tab switch",
  "window-blur": "Tab switch",
  TAB_SWITCH: "Tab switch",
  TAB_SWITCH_DETECTED: "Tab switch",
  NO_FACE_DETECTED: "No face detected",
  NO_PERSON_DETECTED: "No face detected",
  FACE_NOT_VISIBLE: "No face detected",
  MULTIPLE_PERSON_DETECTED: "Multiple faces detected",
  MULTIPLE_FACE_DETECTED: "Multiple faces detected",
  MULTIPLE_FACES_DETECTED: "Multiple faces detected",
  MOBILE_PHONE_DETECTED: "Phone detected",
  PHONE_DETECTED: "Phone detected",
  BOOK_DETECTED: "Book/notes detected",
  SECOND_DEVICE_DETECTED: "Second device detected",
  SUSPICIOUS_OBJECT_DETECTED: "Suspicious object detected",
  LOOKING_AWAY: "Looking away",
  EYES_CLOSED: "Eyes closed",
  NOISE_DETECTED: "Suspicious noise",
  VOICE_ACTIVITY_DETECTED: "Voice detected",
  MULTIPLE_SPEAKERS_DETECTED: "Multiple speakers",
  FACE_MISMATCH: "Face mismatch",
  IDENTITY_MISMATCH: "Face mismatch",
  "camera-disconnected": "Camera disconnected",
  WEBCAM_DISCONNECTED: "Camera disconnected",
  CAMERA_DISCONNECTED: "Camera disconnected",
};

const EDITOR_THEME_KEY = "assessment-editor-theme";

// Brief pre-exam overview: the student sees the rules summary for a few seconds
// before the exam shell appears. Kept in one place so the timer, the reset and
// the SVG progress ring can never disagree.
const PRE_EXAM_COUNTDOWN_SECONDS = 5;

// Mirrors AssessmentService.determineAssessmentKind — the exam shell must know
// whether this is a Linux assessment before hooks run (used for live progress).
function resolveAssessmentKind(assessment) {
  const cat = (assessment?.category?.name || "").toLowerCase();
  const type = (assessment?.type?.name || "").toLowerCase();
  if (
    cat.includes("mcq") ||
    cat.includes("objective") ||
    cat.includes("multiple choice") ||
    type.includes("mcq") ||
    type.includes("objective") ||
    type.includes("multiple choice")
  )
    return "mcq";
  if (
    cat.includes("linux") ||
    type.includes("linux") ||
    type.includes("command line") ||
    type.includes("system administration")
  )
    return "linux";
  return "coding";
}

// Mirrors QuestionFormatResolver.fromQuestion — the format of the question's OWN
// section, not of the assessment as a whole. An assessment may hold a Coding, an MCQ
// and a Linux section at once, so one assessment-level category/type cannot decide
// which panel the current question needs. The backend resolves the same way, so a
// Linux section always shows the terminal and a Coding section always shows the
// editor, even inside an assessment of a different type.
function questionFormatForQuestion(question, assessment) {
  const sections = Array.isArray(assessment?.sections) ? assessment.sections : [];
  // sectionId is the authoritative key. The student payload currently carries only
  // sectionName, but the same response already exposes every section (id included),
  // so preferring the id is forward-compatible and is used the moment it is sent.
  const id = question?.sectionId;
  if (id != null) {
    const byId = sections.find((s) => String(s.sectionId) === String(id));
    if (byId?.questionFormat) return byId.questionFormat;
  }
  // Legacy/fallback: match the section title. The backend fills sectionName from the
  // question's own section FK, so for a filed question this always matches its real
  // section even if the section was renamed after the question was created.
  const name = question?.sectionName;
  if (name) {
    const trimmed = name.trim().toLowerCase();
    const section =
      sections.find((s) => s.title === name) ||
      sections.find((s) => (s.title || "").trim().toLowerCase() === trimmed);
    if (section?.questionFormat) return section.questionFormat;
  }
  return resolveAssessmentKind(assessment);
}

// Mirrors QuestionFormatResolver.isLinuxCapable — the container and the task-progress
// strip are per-assessment resources, so they apply when the assessment itself is
// Linux OR when any one of its sections is. Previously a Linux section inside a
// Coding-typed assessment hid the terminal entirely.
function usesLinuxEnvironment(assessment) {
  if (resolveAssessmentKind(assessment) === "linux") return true;
  const sections = assessment?.sections;
  return Array.isArray(sections)
    ? sections.some((s) => s?.questionFormat === "linux")
    : false;
}

// Renders a section clock as mm:ss, and h:mm:ss once a section has more than an hour left.
// Returns '' for a section with no per-section limit so the tab stays clean.
function formatClock(seconds) {
  if (seconds == null) return '';
  const s = Math.max(0, Math.floor(seconds));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = s % 60;
  const mm = String(m).padStart(2, '0');
  const ss = String(sec).padStart(2, '0');
  return h > 0 ? `${h}:${mm}:${ss}` : `${mm}:${ss}`;
}

// Key for codeMap entries
function codeKey(qid, lang) {
  return `${qid}:${lang?.id || "java"}`;
}

function SecureAssessmentPage() {
  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const { user } = useAuth();

  const [sessionId, setSessionId] = useState(() => {
    if (location.state?.sessionId) return location.state.sessionId;
    try {
      const saved = sessionStorage.getItem("proctoring_session");
      if (saved) {
        const parsed = JSON.parse(saved);
        if (!parsed.assessmentId || String(parsed.assessmentId) === String(assessmentId)) {
          return parsed.sessionId;
        }
      }
    } catch { /* no saved session — start fresh */ }
    return null;
  });
  const [recoveredRemainingMinutes, setRecoveredRemainingMinutes] = useState(null);
  const [recoveredDeadlineAt, setRecoveredDeadlineAt] = useState(null);
  // True once the async "is there an active session?" recovery has concluded.
  // The redirect guard below must wait for it, otherwise a reload/fresh window
  // is bounced to the proctoring setup page before the recovery can restore the
  // in-flight exam session.
  const [recoveryChecked, setRecoveryChecked] = useState(() => Boolean(sessionId));

  // Recovery effect: if sessionId was not in location.state or sessionStorage (e.g. reload or fresh window),
  // query the server for an active session before deciding to kick the user out.
  useEffect(() => {
    if (sessionId) return;
    let cancelled = false;
    (async () => {
      try {
        const active = await getMyActiveSession(assessmentId);
        if (cancelled) return;
        if (active && active.sessionId) {
          const status = String(active.status || "").toUpperCase();
          if (status === "IN_PROGRESS" || status === "INTERRUPTED" || status === "RECONNECTED" || status === "APPROVED") {
            setSessionId(active.sessionId);
            if (active.remainingMinutes != null) {
              setRecoveredRemainingMinutes(active.remainingMinutes);
            }
            // Carry the absolute deadline so the restored countdown resumes from
            // the server's real remaining time instead of restarting the clock.
            if (active.deadlineEpochMs != null) {
              setRecoveredDeadlineAt(active.deadlineEpochMs);
            }
            return;
          }
        }
        // If no active session, check if paper is already finished
        try {
          const res = await getAssessmentResult(assessmentId);
          if (!cancelled && res && res.resultId) {
            navigate(`/student/assessment/${assessmentId}/result`, { replace: true });
            return;
          }
        } catch { /* ignored */ }
        if (!cancelled) {
          navigate(`/student/assessment/${assessmentId}/guidelines`, { replace: true });
        }
      } catch {
        if (!cancelled) {
          navigate(`/student/assessment/${assessmentId}/guidelines`, { replace: true });
        }
      } finally {
        if (!cancelled) setRecoveryChecked(true);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [assessmentId, sessionId, navigate]);

  const sessionTokenFromState =
    location.state?.sessionToken ||
    (() => {
      try {
        return sessionStorage.getItem("proctoring_session_token");
      } catch {
        return null;
      }
    })();
  const remainingMinutesFromState = location.state?.remainingMinutes ?? recoveredRemainingMinutes;

  const [showFinishConfirm, setShowFinishConfirm] = useState(false);
  const [finishConfirmText, setFinishConfirmText] = useState("");
  const [mediaWarning, setMediaWarning] = useState(null);
  const [violationBanner, setViolationBanner] = useState(null);
  const forcedExitHandledRef = useRef(false);
  const backNavBlockedToastAtRef = useRef(0);
  const sessionStartedRef = useRef(false);
  const autoSubmitHandledRef = useRef(false);
  const autoFinishAssessmentRef = useRef(null);
  const selfViewRef = useRef(null);

  // ─── UI state (added in redesign) ──────────────────────────────
  const [navigatorOpen, setNavigatorOpen] = useState(false);
  const [bookmarkSet, setBookmarkSet] = useState(new Set());
  const [reviewSet, setReviewSet] = useState(new Set());
  const [visitedSet, setVisitedSet] = useState(new Set());
  const [skippedSet, setSkippedSet] = useState(new Set());
  const [editorTheme, setEditorTheme] = useState(() => {
    try {
      return localStorage.getItem(EDITOR_THEME_KEY) || "light";
    } catch {
      return "light";
    }
  });
  const [isFullscreen, setIsFullscreen] = useState(
    typeof document !== "undefined" && !!document.fullscreenElement,
  );
  const [saveStatus, setSaveStatus] = useState("idle"); // 'idle' | 'saving' | 'saved'
  const saveTimerRef = useRef(null);
  const lastActionRef = useRef("run"); // 'run' | 'submit' — decides output panel mode
  const [examStarted, setExamStarted] = useState(false);

  // ─── Pre-exam overview countdown (after setup, before exam UI) ──
  const [preExamCountdown, setPreExamCountdown] = useState(
    PRE_EXAM_COUNTDOWN_SECONDS,
  );
  const [showPreExamOverview, setShowPreExamOverview] = useState(true);

  const toggleEditorTheme = () => {
    setEditorTheme((prev) => {
      const next = prev === "dark" ? "light" : "dark";
      try {
        localStorage.setItem(EDITOR_THEME_KEY, next);
      } catch { /* storage unavailable (private mode) — theme just won't persist */ }
      return next;
    });
  };

  useEffect(() => {
    const handler = () => setIsFullscreen(!!document.fullscreenElement);
    document.addEventListener("fullscreenchange", handler);
    return () => document.removeEventListener("fullscreenchange", handler);
  }, []);

  // ─── Auto-save draft to localStorage (debounced) ───────────────
  // (effects live below the codeMap/langMap state declarations)

  useEffect(() => {
    return () => {
      releaseAllMediaStreams();
    };
  }, []);

  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ["assessment", assessmentId],
    queryFn: () => getAssessment(assessmentId),
    enabled: !!assessmentId,
  });

  const { data: proctoringPolicy, isLoading: loadingProctoringPolicy } =
    useQuery({
      queryKey: ["assessment-proctoring-policy", assessmentId],
      queryFn: () => getAssessmentProctoringPolicy(assessmentId),
      enabled: !!assessmentId,
      staleTime: Infinity,
    });

  const { data: completedResult } = useQuery({
    queryKey: [
      "assessment-result",
      assessmentId,
      user?.userId,
      "secure-precheck",
    ],
    queryFn: async () => {
      try {
        return await getAssessmentResult(assessmentId, user?.userId);
      } catch (err) {
        if (err.response?.status === 404) return null;
        throw err;
      }
    },
    enabled: !!assessmentId && !!user?.userId,
  });

  // Student identity for the header (profile photo, name, roll number)
  const { data: profile } = useQuery({
    queryKey: ["profile-me", user?.userId],
    queryFn: () => getProfile(),
    enabled: !!user?.userId,
  });

  const aiProctoringEnabled = isAiProctoringEnabled(proctoringPolicy);
  const webcamMonitoringEnabled = proctoringPolicy?.webcamMonitoring !== false;

  const fullscreenRequired = proctoringPolicy?.fullscreenRequired !== false;

  const toggleFullscreen = async () => {
    if (fullscreenRequired) return; // enforced — cannot exit
    try {
      if (!document.fullscreenElement) {
        await document.documentElement.requestFullscreen?.();
      } else {
        await document.exitFullscreen?.();
      }
    } catch { /* fullscreen request denied — exam continues windowed */ }
  };

  useEffect(() => {
    if (!aiProctoringEnabled && !webcamMonitoringEnabled) return;
    const bind = () => {
      if (!selfViewRef.current) return;
      const stream = getMediaStreams()?.webcam;
      if (stream && selfViewRef.current.srcObject !== stream) {
        selfViewRef.current.srcObject = stream;
      }
      if (stream) selfViewRef.current.play().catch(() => {});
    };
    bind();
    const t = setInterval(bind, 2000);
    return () => clearInterval(t);
  }, [aiProctoringEnabled, webcamMonitoringEnabled]);

  const showToast = useCallback((key, message, level = "warning") => {
    const now = Date.now();
    // STU-026b: merge per-key timestamps — the old write clobbered the map with
    // a single entry, so every other key's rate-limit state was lost and
    // repeated warnings re-toasted on every tick.
    const stored = JSON.parse(sessionStorage.getItem("toast-last") || "{}");
    const last = stored[key] || 0;
    if (now - last < 5000) return;
    stored[key] = now;
    sessionStorage.setItem("toast-last", JSON.stringify(stored));
    level === "error" ? toast.error(message) : toast(message);
  }, []);

  const showBanner = useCallback((message, level = "warning") => {
    setViolationBanner(() => ({ message, level, time: Date.now() }));
    setTimeout(() => setViolationBanner((prev) => (prev?.message === message ? null : prev)), 4500);
  }, []);

  const handleViolation = useCallback(
    (v) => {
      const batch = v?.violations;
      if (Array.isArray(batch) && batch.length > 0) {
        batch.forEach((item) => handleViolation(item));
        return;
      }
      const raw = (v.violationType || v.type || "").toString().trim();
      if (!raw || raw === "AI_SERVICE_UNAVAILABLE") return;
      const label =
        VIOLATION_TYPE_MAP[raw] ||
        VIOLATION_TYPE_MAP[raw.toUpperCase()] ||
        raw
          .replace(/[_-]+/g, " ")
          .toLowerCase()
          .replace(/^\w/, (c) => c.toUpperCase());
      const message = v.message || v.details || label;
      const severity = String(v.severity || "").toUpperCase();
      if (severity === "HIGH") {
        showToast(`v-${raw}`, `${label}: ${message}`, "error");
        showBanner(`${label}: ${message}`, "error");
      } else {
        showBanner(`${label}: ${message}`, "warning");
      }
    },
    [showToast, showBanner],
  );

  const handleWarning = useCallback(
    (payload) => {
      if (payload?.message) {
        showBanner(payload.message, "warning");
        showToast(
          `w-${payload.warningType || payload.type}`,
          payload.message,
          "warning",
        );
      }
      if (
        payload?.type === "termination-threshold-reached" ||
        payload?.policyReason
      ) {
        autoFinishAssessmentRef.current?.(payload);
      }
    },
    [showToast, showBanner],
  );

  const restoreCamera = useCallback(async () => {
    const result = await ensureCameraPermission();
    if (result.ok) {
      setMediaWarning((p) => (p?.type === "camera" ? null : p));
      toast.success("Camera reconnected");
    } else toast.error("Failed to reconnect camera");
  }, []);

  const restoreScreenShare = useCallback(async () => {
    const result = await ensureScreenPermission();
    if (result.ok) {
      setMediaWarning((p) => (p?.type === "screen" ? null : p));
      toast.success("Screen sharing reconnected");
    } else toast.error("Failed to re-share screen");
  }, []);

  const {
    sessionToken,
    webcamReady,
    screenReady,
    attachVideoRef: proctoringVideoRef,
    canvasRef: proctoringCanvasRef,
    startExamSession,
    startAnalysisLoop,
    remainingMinutes: hookRemainingMinutes,
    examDeadlineAt,
    endSession: endProctoringSession,
    profilePhotoUrl,
    identityLive,
  } = useProctoring({
    assessmentId,
    enabled: !!sessionId,
    existingSessionId: sessionId,
    existingSessionToken: sessionTokenFromState,
    policy: proctoringPolicy,
    onViolation: handleViolation,
    onWarning: handleWarning,
    onStatusChange: (payload) => {
      const status = String(payload?.status || "").toUpperCase();
      const event = String(payload?.event || payload?.eventType || "").toUpperCase();
      const reason = String(
        payload?.rejectionReason || payload?.reason || "",
      ).toUpperCase();

      // Instructor override / rejoin unblock: navigate the student to the start
      // flow (fresh session) instead of force-exiting. Must run before the terminal
      // force-exit guard so a rejoin-allowed event is never treated as a terminal
      // kick-out.
      // V062: the only unblock publisher emits rejoinAllowed=true / REJOIN_ALLOWED.
      const reattemptAllowed = payload?.rejoinAllowed === true
        || status === "REJOIN_ALLOWED";
      if (reattemptAllowed) {
        if (forcedExitHandledRef.current) return;
        forcedExitHandledRef.current = true;
        toast.success(
          "Instructor allowed you to rejoin the assessment. Restarting your session...",
        );
        endProctoringSession();
        navigate(`/student/assessment/${assessmentId}/guidelines`, {
          replace: true,
        });
        return;
      }

      if (forcedExitHandledRef.current) return;

      // Only terminal statuses / terminal lifecycle events may end the exam.
      // The backend broadcasts a session-status event for every state change
      // (STARTED, HEARTBEAT, APPROVED, IN_PROGRESS, FRAME_ANALYZED,
      // MEDIA_UPDATED, ...). Treating any of those as a forced exit makes the
      // assessment terminate seconds after the student starts it — the student
      // never reaches the questions and no frames ever reach the instructor
      // monitor. Benign updates are ignored here; the heartbeat poll and the
      // WebSocket terminal-event branch surface real terminations.
      const terminalStatuses = [
        "TERMINATED",
        "INVALIDATED",
        "REJECTED",
        "COMPLETED",
        "ENDED",
      ];
      const terminalEvents = [
        "SESSION_TERMINATED",
        "TERMINATED_BY_INSTRUCTOR",
        "TERMINATED_BY_SLOT_CANCELLATION",
        "TERMINATED_BY_SLOT_COMPLETION",
        "REJECTED",
        "INVALIDATED",
        "ENDED",
      ];
      const isTerminal =
        terminalStatuses.includes(status) || terminalEvents.includes(event);
      if (!isTerminal) return;

      forcedExitHandledRef.current = true;
      const autoSubmit = [
        "INACTIVITY_TIMEOUT",
        "SESSION_LEFT",
        "BROWSER_CLOSED",
        "SCREEN_SHARE_ENDED",
        "SCREEN_TRACK_ENDED",
        "MANUAL_EXIT",
        "TAB_SWITCH_LIMIT_REACHED",
        "POLICY_MAX_VIOLATIONS_REACHED",
        "RISK_THRESHOLD_REACHED",
        "FULLSCREEN_EXIT_DETECTED",
        "MULTI_TAB_DETECTED",
        "UNLOAD_ATTEMPT_DETECTED",
        "CLIENT_VIOLATION_REPORTED",
        "AI_VIOLATION_DETECTED",
        "AUDIO_VIOLATION_DETECTED",
      ].some((t) => reason.includes(t));
      // A COMPLETED/ENDED session means the assessment is over (slot completed or
      // the session was ended server-side) — a result should exist, so route the
      // student to their result instead of the assessment list.
      const finishedNormally = status === "COMPLETED" || status === "ENDED";
      const humanReason =
        (payload?.rejectionReason || payload?.reason || "").replace(/[_-]+/g, " ") || "terminated by instructor";
      showBanner(
        autoSubmit
          ? `Assessment ended — ${humanReason}. Auto-submitted.`
          : `Assessment ended — ${humanReason}.`,
        "error",
      );
      // Securely record the exit, then exit the session regardless of auto-submit status.
      endProctoringSession();
      const courseRouteId =
        assessment?.course?.encryptedId || assessment?.courseId || assessment?.course?.courseId;
      if (finishedNormally && !autoSubmit) {
        navigate(`/student/assessment/${assessmentId}/result`, { replace: true });
      } else if (courseRouteId && autoSubmit) {
        navigate(`/student/my-courses/${courseRouteId}/learn`, { replace: true });
      } else {
        navigate(
          autoSubmit
            ? `/student/assessment/${assessmentId}/result`
            : "/student/my-courses",
          { replace: true },
        );
      }
    },
  });

  // Absolute deadline for the countdown: the live hook value (refreshed by
  // status polls and time extensions) wins, then the launch response carried in
  // route state, then the session restored after a reload. A null value keeps
  // the legacy duration-only countdown.
  const effectiveDeadlineAt =
    examDeadlineAt ?? location.state?.deadlineEpochMs ?? recoveredDeadlineAt ?? null;

  useEffect(() => {
    if (!sessionStartedRef.current || webcamReady) {
      setMediaWarning((p) => (p?.type === "camera" ? null : p));
      return;
    }
    setMediaWarning({
      type: "camera",
      message: "Camera disconnected. Keep your face visible.",
    });
  }, [webcamReady]);

  useEffect(() => {
    if (!sessionStartedRef.current || screenReady) {
      setMediaWarning((p) => (p?.type === "screen" ? null : p));
      return;
    }
    setMediaWarning({
      type: "screen",
      message: "Screen sharing stopped. Re-share your screen.",
    });
  }, [screenReady]);

  useEffect(() => {
    if (!examStarted) return;
    const handler = () => {
      const inFullscreen = !!document.fullscreenElement;
      setMediaWarning((p) =>
        inFullscreen || !fullscreenRequired
          ? p?.type === "fullscreen"
            ? null
            : p
          : {
              type: "fullscreen",
              message: "Fullscreen mode is required. You cannot exit the exam view.",
            },
      );
      // If the instructor enforces fullscreen, snap back immediately.
      if (fullscreenRequired && !inFullscreen) {
        document.documentElement.requestFullscreen?.().catch(() => {});
      }
    };
    document.addEventListener("fullscreenchange", handler);
    return () => document.removeEventListener("fullscreenchange", handler);
  }, [examStarted, fullscreenRequired]);

  // While the exam is active and fullscreen is enforced, watch for any
  // exit attempt (Escape / OS shortcut) and restore fullscreen.
  useEffect(() => {
    if (!examStarted || !fullscreenRequired) return;
    document.documentElement.requestFullscreen?.().catch(() => {});
    const watcher = setInterval(() => {
      if (document.fullscreenElement) return;
      document.documentElement.requestFullscreen?.().catch(() => {});
    }, 1000);
    return () => clearInterval(watcher);
  }, [examStarted, fullscreenRequired]);

  // Runs the secure-exam enforcements (fullscreen, focus, copy guards) as a side
  // effect only — no return value is read.
  useSecureExam({
    enabled: !!sessionId && !loadingProctoringPolicy,
    policy: proctoringPolicy,
    onViolation: handleViolation,
    onWarning: handleWarning,
    sessionId,
    sessionToken: sessionToken || sessionTokenFromState,
    assessmentId,
  });

  useEffect(() => {
    if (loadingProctoringPolicy) return;
    // Wait for the active-session recovery to conclude: on a reload the sessionId
    // is restored asynchronously, and redirecting before that finishes kicks a
    // student out of an exam they are legitimately still sitting.
    if (!recoveryChecked) return;
    if (!sessionId) {
      if (completedResult?.resultId) {
        toast("This assessment is already completed.");
        navigate("/student/my-courses", { replace: true });
        return;
      }
      toast("Session not found. Restart setup.");
      navigate(`/student/assessment/${assessmentId}/proctoring`, {
        replace: true,
      });
      return;
    }
    if (sessionStartedRef.current) return;
    sessionStartedRef.current = true;
    setExamStarted(true);
    // Start the proctoring analysis loop (webcam + screen frame streaming)
    // immediately — the instructor's live monitor must see the student's feeds
    // from the moment the session is live, not only after the pre-exam
    // overview countdown. The countdown effect below calls startAnalysisLoop
    // again as an idempotent safety net (it clears + recreates the intervals).
    startExamSession({ startAnalysis: true });
    setPreExamCountdown(PRE_EXAM_COUNTDOWN_SECONDS);
    setShowPreExamOverview(true);
  }, [
    assessmentId,
    assessment?.courseId,
    assessment?.course?.courseId,
    completedResult?.resultId,
    loadingProctoringPolicy,
    navigate,
    recoveryChecked,
    sessionId,
    startExamSession,
    startAnalysisLoop,
  ]);

  // Pre-exam overview countdown. Runs only on the desktop gate once the
  // exam session has started; hides the overview when it reaches zero and starts
  // the AI detection/proctoring analysis loop.
  //
  // Dependencies are limited to the three values that actually control the
  // countdown state machine (examStarted, showPreExamOverview, preExamCountdown).
  // Callback refs are used for startAnalysisLoop/sessionId/sessionToken so that
  // identity changes in those values (which happen on every render because
  // useCallback dependencies shift) do NOT cancel and restart the 1-second
  // setTimeout — that was the bug that made the timer appear frozen: the effect
  // re-ran faster than 1 s, clearing the pending timeout before it could fire.
  const startAnalysisLoopRef = useRef(startAnalysisLoop);
  const sessionIdForCountdownRef = useRef(sessionId);
  const sessionTokenForCountdownRef = useRef(sessionToken);
  useEffect(() => { startAnalysisLoopRef.current = startAnalysisLoop; }, [startAnalysisLoop]);
  useEffect(() => { sessionIdForCountdownRef.current = sessionId; }, [sessionId]);
  useEffect(() => { sessionTokenForCountdownRef.current = sessionToken; }, [sessionToken]);

  useEffect(() => {
    if (!examStarted || !showPreExamOverview) return;
    if (preExamCountdown === 0) {
      setShowPreExamOverview(false);
      if (startAnalysisLoopRef.current && sessionIdForCountdownRef.current) {
        startAnalysisLoopRef.current(sessionIdForCountdownRef.current, sessionTokenForCountdownRef.current);
      }
      return;
    }
    const t = setTimeout(() => setPreExamCountdown((c) => c - 1), 1000);
    return () => clearTimeout(t);
  }, [examStarted, showPreExamOverview, preExamCountdown]);

  const [maxReachedQuestionIdx, setMaxReachedQuestionIdx] = useState(0);
  const [codeMap, setCodeMap] = useState({});
  const [langMap, setLangMap] = useState({});
  const [testResults, setTestResults] = useState({});
  const [submittedQuestions, setSubmittedQuestions] = useState(new Set());
  const [mcqAnswers, setMcqAnswers] = useState({});
  const [scriptAnswers, setScriptAnswers] = useState({});
  const [leftWidth, setLeftWidth] = useState(40);
  const [outputHeight, setOutputHeight] = useState(32);
  const [linuxTerminalPct, setLinuxTerminalPct] = useState(55);

  // ─── Auto-save draft to localStorage (debounced) ───────────────
  const draftKey = `assessment-draft-${assessmentId}-${user?.userId}`;

  useEffect(() => {
    try {
      const raw = localStorage.getItem(draftKey);
      if (!raw) return;
      const draft = JSON.parse(raw);
      if (draft.codeMap) setCodeMap(draft.codeMap);
      if (draft.langMap) {
        const restored = {};
        Object.entries(draft.langMap).forEach(([qid, langId]) => {
          restored[qid] =
            POPULAR_LANGUAGES.find((l) => l.id === langId) || POPULAR_LANGUAGES[0];
        });
        setLangMap(restored);
      }
      if (Array.isArray(draft.bookmarkSet)) setBookmarkSet(new Set(draft.bookmarkSet.map(String)));
      if (Array.isArray(draft.reviewSet)) setReviewSet(new Set(draft.reviewSet.map(String)));
      if (Array.isArray(draft.visitedSet)) setVisitedSet(new Set(draft.visitedSet.map(String)));
      if (Array.isArray(draft.skippedSet)) setSkippedSet(new Set(draft.skippedSet.map(String)));
      if (draft.mcqAnswers && typeof draft.mcqAnswers === "object") {
        setMcqAnswers(draft.mcqAnswers);
      }
      if (draft.scriptAnswers && typeof draft.scriptAnswers === "object") {
        setScriptAnswers(draft.scriptAnswers);
      }
      if (typeof draft.activeQuestionIdxInSection === "number") {
        setActiveQuestionIdxInSection(draft.activeQuestionIdxInSection);
      }
      if (draft.activeSection) {
        setActiveSection(draft.activeSection);
      }
      if (typeof draft.maxReachedQuestionIdx === "number") {
        setMaxReachedQuestionIdx(draft.maxReachedQuestionIdx);
      }
    } catch { /* corrupted draft — start with blank answers */ }
  }, [draftKey]);

  const { data: questions = [], isLoading: loadingQuestions } = useQuery({
    queryKey: ["my-assessment-questions", assessmentId, user?.userId],
    queryFn: async () => {
      const fetched = await getMyAssessmentQuestions(
        assessmentId,
        user?.userId,
      );
      if (Array.isArray(fetched)) {
        // STU-018: cross-device restore — answers the server already persisted
        // (MCQ selections, script answers, last submitted code) seed every
        // bucket the LOCAL draft didn't cover. Local keystrokes always win;
        // this only fills the gaps, so a resume on a different browser or a
        // cleared site data no longer shows an empty paper. Runs before the
        // starter-code default-fill below so a restored answer is never
        // overwritten by an empty template.
        fetched.forEach((q) => {
          const answer = q.studentAnswer;
          if (answer == null || answer === "") return;
          const savedLang = q.studentAnswerLanguage;
          if (savedLang === "mcq") {
            setMcqAnswers((prev) =>
              prev[q.questionId] ? prev : { ...prev, [q.questionId]: answer },
            );
          } else if (savedLang === "script") {
            setScriptAnswers((prev) =>
              prev[q.questionId] ? prev : { ...prev, [q.questionId]: answer },
            );
          } else {
            const savedLangEntry = POPULAR_LANGUAGES.find(
              (l) => l.id === savedLang,
            );
            if (!savedLangEntry) return;
            const key = codeKey(q.questionId, savedLangEntry);
            setCodeMap((prev) => (prev[key] ? prev : { ...prev, [key]: answer }));
            setLangMap((prev) =>
              prev[q.questionId] ? prev : { ...prev, [q.questionId]: savedLangEntry },
            );
          }
        });
        setCodeMap((prev) => {
          const next = { ...prev };
          fetched.forEach((q) => {
            POPULAR_LANGUAGES.forEach((lang) => {
              const key = codeKey(q.questionId, lang);
              if (!next[key]) {
                next[key] =
                  q.starterCode && lang.id === POPULAR_LANGUAGES[0].id
                    ? q.starterCode
                    : DEFAULT_STARTER_CODE[lang.monacoId] ||
                      DEFAULT_STARTER_CODE.java ||
                      "";
              }
            });
          });
          return next;
        });
        setLangMap((prev) => {
          const next = { ...prev };
          fetched.forEach((q) => {
            if (!next[q.questionId]) next[q.questionId] = POPULAR_LANGUAGES[0];
          });
          return next;
        });
      }
      return fetched;
    },
    enabled: !!assessmentId && !!user?.userId && examStarted,
  });

  // ─── Linux assessment live progress (per-question evaluation status) ─────
  // True when a Linux container is in play for this assessment — the assessment
  // itself is Linux, or any of its sections is (a mixed assessment).
  const isLinuxAssessment = usesLinuxEnvironment(assessment);

  const {
    data: linuxProgress,
    refetch: refetchLinuxProgress,
  } = useQuery({
    queryKey: ["linux-progress", assessmentId, user?.userId],
    queryFn: () => getLinuxProgress(assessmentId),
    enabled: !!assessmentId && !!user?.userId && examStarted && isLinuxAssessment,
    refetchInterval: isLinuxAssessment ? 20000 : false,
  });

  const evaluateProgressMutation = useMutation({
    mutationFn: () => evaluateLinuxProgress(assessmentId),
    onSuccess: async (data) => {
      await refetchLinuxProgress();
      if (data?.message) toast.success(data.message);
      else toast.success("Task evaluation complete");
    },
    onError: (e) =>
      toast.error(e.response?.data?.message || "Task evaluation failed"),
  });

  // Per-question evaluation status from the live progress payload (a Map of
  // questionId → { status, marks, obtainedMarks }). Declared before the early
  // return so the hook count never varies between renders.
  const linuxStatusByQuestion = useMemo(() => {
    const map = new Map();
    (linuxProgress?.questions || []).forEach((q) => {
      if (q.questionId != null) map.set(q.questionId, q);
    });
    return map;
  }, [linuxProgress]);

  // ─── Live section-wise marks (authoritative, server-computed) ────────
  // Recomputed on the backend from persisted answers, so nothing here is an
  // estimate. Polled while the exam runs and re-fetched on demand after each
  // answer/evaluation so the marks move the moment an answer is graded.
  const {
    data: _sectionProgress,
    refetch: refetchSectionProgress,
  } = useQuery({
    queryKey: ["section-progress", assessmentId, user?.userId],
    queryFn: () => getSectionProgress(assessmentId),
    enabled: !!assessmentId && !!user?.userId && examStarted,
    refetchInterval: examStarted ? 30000 : false,
  });

  const getQuestionSectionTitle = useCallback(
    (q) => {
      if (!q) return "Section 1";
      if (q.sectionId != null && Array.isArray(assessment?.sections)) {
        const s = assessment.sections.find(
          (sec) => String(sec.sectionId) === String(q.sectionId),
        );
        if (s?.title) return s.title;
      }
      return (
        q.sectionName ||
        q.effectiveSectionName ||
        assessment?.type?.name ||
        "Section 1"
      );
    },
    [assessment?.sections, assessment?.type?.name],
  );

  const sections = useMemo(() => {
    if (assessment?.sections && assessment.sections.length > 0) {
      return assessment.sections
        .filter((s) => s.enabled)
        .sort((a, b) => (a.displayOrder || 0) - (b.displayOrder || 0))
        .map((s) => s.title);
    }
    const names = [];
    questions.forEach((q) => {
      const name = getQuestionSectionTitle(q);
      if (!names.includes(name)) names.push(name);
    });
    return names.length > 0 ? names : ["Section 1"];
  }, [questions, assessment?.sections, getQuestionSectionTitle]);

  const [activeSection, setActiveSection] = useState(null);
  const effectiveActiveSection = activeSection || sections[0] || "Section 1";

  const activeSectionQuestions = useMemo(() => {
    if (!questions.length) return [];
    const list = questions.filter(
      (q) => getQuestionSectionTitle(q) === effectiveActiveSection,
    );
    return list.length > 0 ? list : questions;
  }, [questions, effectiveActiveSection, getQuestionSectionTitle]);

  const [activeQuestionIdxInSection, setActiveQuestionIdxInSection] = useState(0);

  const safeIdxInSection = Math.max(
    0,
    Math.min(
      activeQuestionIdxInSection,
      Math.max(0, activeSectionQuestions.length - 1),
    ),
  );

  const currentQuestion = activeSectionQuestions[safeIdxInSection] || questions[0];
  const currentQuestionId = currentQuestion?.questionId;
  const activeQuestionIdx = questions.findIndex(
    (q) => q.questionId === currentQuestionId,
  );
  const oneQuestionMode = !!proctoringPolicy?.oneQuestionAtATimeMode;
  const noBackNavigation = !!proctoringPolicy?.noBackNavigationEnabled;

  // Auto-save draft to localStorage (debounced) + synchronous beforeunload flush.
  // Placed after activeQuestionIdx so the dependency array never hits a TDZ ReferenceError.
  useEffect(() => {
    setSaveStatus("saving");
    if (saveTimerRef.current) clearTimeout(saveTimerRef.current);
    saveTimerRef.current = setTimeout(() => {
      try {
        localStorage.setItem(
          draftKey,
          JSON.stringify({
            codeMap,
            langMap: Object.fromEntries(
              Object.entries(langMap).map(([k, v]) => [k, v?.id]),
            ),
            bookmarkSet: [...bookmarkSet],
            reviewSet: [...reviewSet],
            visitedSet: [...visitedSet],
            skippedSet: [...skippedSet],
            activeQuestionIdx,
            mcqAnswers,
            scriptAnswers,
          }),
        );
        setSaveStatus("saved");
      } catch {
        setSaveStatus("idle");
      }
    }, 700);
    return () => {
      if (saveTimerRef.current) clearTimeout(saveTimerRef.current);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [codeMap, langMap, bookmarkSet, reviewSet, visitedSet, skippedSet, activeQuestionIdx]);

  useEffect(() => {
    const flush = () => {
      try {
        localStorage.setItem(
          draftKey,
          JSON.stringify({
            codeMap,
            langMap: Object.fromEntries(
              Object.entries(langMap).map(([k, v]) => [k, v?.id]),
            ),
            bookmarkSet: [...bookmarkSet],
            reviewSet: [...reviewSet],
            visitedSet: [...visitedSet],
            skippedSet: [...skippedSet],
            activeQuestionIdx,
            mcqAnswers,
            scriptAnswers,
          }),
        );
      } catch { /* beacon failed — answers already saved via mutation */ }
    };
    window.addEventListener("beforeunload", flush);
    return () => window.removeEventListener("beforeunload", flush);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [codeMap, langMap, bookmarkSet, reviewSet, visitedSet, skippedSet, activeQuestionIdx]);

  // Drop restored-draft ids that are no longer part of this attempt's question
  // set (the instructor may have changed the question bank or the per-attempt
  // count since the draft was saved). Without this, stale ids would inflate the
  // finish-confirmation counts (Answered can exceed Total), pollute the navigator
  // palette, and over-report the bookmarked count to the backend.
  useEffect(() => {
    if (!questions.length) return;
    const valid = new Set(questions.map((q) => String(q.questionId)));
    const pruneSet = (set) =>
      new Set([...set].map(String).filter((id) => valid.has(id)));
    setBookmarkSet((prev) => pruneSet(prev));
    setReviewSet((prev) => pruneSet(prev));
    setVisitedSet((prev) => pruneSet(prev));
    setSkippedSet((prev) => pruneSet(prev));
    setSubmittedQuestions((prev) => pruneSet(prev));
    setMcqAnswers((prev) =>
      Object.fromEntries(Object.entries(prev).filter(([k]) => valid.has(String(k)))),
    );
    setScriptAnswers((prev) =>
      Object.fromEntries(Object.entries(prev).filter(([k]) => valid.has(String(k)))),
    );
    setLangMap((prev) =>
      Object.fromEntries(Object.entries(prev).filter(([k]) => valid.has(String(k)))),
    );
    setCodeMap((prev) =>
      Object.fromEntries(
        Object.entries(prev).filter(([key]) => valid.has(String(key).split(":")[0])),
      ),
    );
  }, [questions]);

  // Back navigation while the exam is live. The history entry is re-locked
  // so Back is blocked completely.
  useEffect(() => {
    if (!examStarted) return;
    const push = () =>
      window.history.pushState(
        { secureExamLock: true },
        "",
        window.location.href,
      );
    push();
    const onPop = () => {
      push();
      const now = Date.now();
      if (now - backNavBlockedToastAtRef.current > 1500) {
        backNavBlockedToastAtRef.current = now;
        toast.warning(
          noBackNavigation
            ? "Back navigation is disabled for this assessment."
            : "Back navigation is blocked during the assessment. Use the Finish button to submit.",
        );
      }
    };
    window.addEventListener("popstate", onPop);
    return () => window.removeEventListener("popstate", onPop);
  }, [examStarted, noBackNavigation]);

  const canNavigateToQuestion = useCallback(
    (targetIdx) => {
      if (targetIdx < 0 || targetIdx >= questions.length) return false;
      if (!oneQuestionMode && !noBackNavigation) return true;
      if (targetIdx === activeQuestionIdx) return true;
      if (targetIdx > maxReachedQuestionIdx + 1) return false;
      if (noBackNavigation && targetIdx < activeQuestionIdx) return false;
      if (oneQuestionMode && Math.abs(targetIdx - activeQuestionIdx) > 1)
        return false;
      return true;
    },
    [
      activeQuestionIdx,
      maxReachedQuestionIdx,
      noBackNavigation,
      oneQuestionMode,
      questions.length,
    ],
  );



  const runMutation = useMutation({
    mutationFn: (data) => runAssessmentCode(data),
    onSuccess: (r) => {
      lastActionRef.current = "run";
      setTestResults((p) => ({ ...p, [currentQuestionId]: r }));
      toast.success("Sample test cases executed");
    },
    onError: (e) =>
      toast.error(e.response?.data?.message || "Execution failed"),
  });

  const submitMutation = useMutation({
    mutationFn: (data) => submitAssessmentCode(data, { preferAsync: true }),
    onSuccess: (r) => {
      lastActionRef.current = "submit";
      setTestResults((p) => ({ ...p, [currentQuestionId]: r }));
      setSubmittedQuestions((p) => new Set([...p, String(currentQuestionId)]));
      toast.success("Submitted against all test cases!");
    },
    onError: (e) =>
      toast.error(e.response?.data?.message || "Submission failed"),
  });

  const parseQuestionOptions = (q) => {
    if (!q?.optionsJson) return [];
    try {
      const parsed = JSON.parse(q.optionsJson);
      return Array.isArray(parsed) ? parsed.map(String) : [];
    } catch {
      return [];
    }
  };

  const mcqAnswerMutation = useMutation({
    mutationFn: ({ questionId, selectedOption }) =>
      saveMcqAnswer(assessmentId, questionId, selectedOption),
    onSuccess: (data, variables) => {
      setMcqAnswers((prev) => {
        const next = { ...prev };
        if (data.selectedOption) {
          next[variables.questionId] = data.selectedOption;
        } else {
          delete next[variables.questionId];
        }
        return next;
      });
      setSubmittedQuestions((prev) => {
        const next = new Set(prev);
        if (data.selectedOption) next.add(String(variables.questionId));
        else next.delete(String(variables.questionId));
        return next;
      });
      setSkippedSet((prev) => {
        if (!data.selectedOption || !prev.has(String(variables.questionId))) return prev;
        const next = new Set(prev);
        next.delete(String(variables.questionId));
        return next;
      });
    },
    onError: (e) =>
      toast.error(e.response?.data?.message || "Failed to save answer"),
  });

  const scriptAnswerMutation = useMutation({
    mutationFn: ({ questionId, script }) =>
      saveScriptAnswer(assessmentId, questionId, script),
    onSuccess: (data, variables) => {
      setScriptAnswers((prev) => {
        const next = { ...prev };
        if (data.script) {
          next[variables.questionId] = data.script;
        } else {
          delete next[variables.questionId];
        }
        return next;
      });
      setSubmittedQuestions((prev) => {
        const next = new Set(prev);
        if (data.script) next.add(String(variables.questionId));
        else next.delete(String(variables.questionId));
        return next;
      });
      setSkippedSet((prev) => {
        if (!data.script || !prev.has(String(variables.questionId))) return prev;
        const next = new Set(prev);
        next.delete(String(variables.questionId));
        return next;
      });
    },
    onError: (e) =>
      toast.error(e.response?.data?.message || "Failed to save answer"),
  });

  // Refresh the authoritative marks whenever an answer is graded. One list of every
  // mutation that can change a score, so no future mutation can silently change an
  // answer without also moving the numbers shown for it.
  const scoringMutations = [
    evaluateProgressMutation,
    runMutation,
    submitMutation,
    mcqAnswerMutation,
    scriptAnswerMutation,
  ];
  const scoringSuccessKey = scoringMutations
    .map((m) => (m.isSuccess ? "1" : "0"))
    .join("");
  useEffect(() => {
    if (examStarted) refetchSectionProgress();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [scoringSuccessKey, examStarted]);

  const finishMutation = useMutation({
    mutationFn: () => finishAssessment(assessmentId, user.userId, [...bookmarkSet]),
    onSuccess: async () => {
      // A finish is a SUBMISSION, not an exit: the reason keeps the two flows apart
      // server-side so a normal submit can never be graded as a mid-exam departure.
      await endProctoringSession("SUBMITTED");
      // Exam is over — now the Linux container can be torn down (finishAssessment
      // already graded against it server-side; the backend sweep handles stragglers).
      if (usesLinuxEnvironment(assessment) && assessmentId) {
        stopLinuxEnvironment(assessmentId).catch(() => {});
      }
      try {
        localStorage.removeItem(draftKey);
      } catch { /* already cleared — nothing to do */ }
      toast.success("Assessment completed!");
      navigate("/student/my-courses", { replace: true });
    },
    onError: (e) => {
      // Release the one-shot finish guard so the student can retry Finish after a
      // failed attempt (network/500), otherwise the button stays dead until reload.
      autoSubmitHandledRef.current = false;
      toast.error(e.response?.data?.message || "Failed to finish");
    },
  });

  useEffect(() => {
    autoFinishAssessmentRef.current = (payload) => {
      if (autoSubmitHandledRef.current || finishMutation.isPending) return;
      autoSubmitHandledRef.current = true;
      toast.error(
        payload?.message ||
          "Security threshold reached. Auto-submitting assessment.",
      );
      finishMutation.mutate();
    };

    return () => {
      autoFinishAssessmentRef.current = null;
    };
  }, [finishMutation]);

  const handleRun = () => {
    const key = currentQuestionId
      ? codeKey(currentQuestionId, currentLang)
      : null;
    if (!currentQuestionId || !codeMap[key]?.trim()) {
      toast.error("Write code first");
      return;
    }
    runMutation.mutate({
      assessmentId: assessmentId,
      questionId: currentQuestionId,
      userId: user.userId,
      sourceCode: codeMap[key],
      // Send the language shown in the dropdown (already filtered to permitted compilers),
      // never a stale default like java for an assessment that does not allow it.
      language: currentLang.id,
    });
  };

  const handleSubmit = () => {
    const key = currentQuestionId
      ? codeKey(currentQuestionId, currentLang)
      : null;
    if (!currentQuestionId || !codeMap[key]?.trim()) {
      toast.error("Write code first");
      return;
    }
        submitMutation.mutate({
          assessmentId: assessmentId,
          questionId: currentQuestionId,
          userId: user.userId,
          sourceCode: codeMap[key],
          language: currentLang.id,
        });
  };

  const toggleBookmark = () => {
    if (!currentQuestionId) return;
    const id = String(currentQuestionId);
    setBookmarkSet((prev) => {
      const next = new Set(prev);
      next.has(id) ? next.delete(id) : next.add(id);
      return next;
    });
  };

  const toggleReview = () => {
    if (!currentQuestionId) return;
    const id = String(currentQuestionId);
    setReviewSet((prev) => {
      const next = new Set(prev);
      next.has(id) ? next.delete(id) : next.add(id);
      return next;
    });
  };

  // A question counts as answered when it has a saved submission, a stored MCQ /
  // script answer, or typed code — regardless of whether the question id in the
  // draft is a number or a string (localStorage round-trips strip the type).
  const questionHasAnswer = (qid) => {
    const id = String(qid);
    return (
      submittedQuestions.has(id) ||
      submittedQuestions.has(qid) ||
      Object.prototype.hasOwnProperty.call(mcqAnswers, id) ||
      Object.prototype.hasOwnProperty.call(scriptAnswers, id) ||
      Object.entries(codeMap).some(
        ([key, code]) => !!code?.trim() && String(key).split(":")[0] === id,
      )
    );
  };

  const handleFinish = () => {
    if (!questions.some((q) => questionHasAnswer(q.questionId))) {
      toast.error("Answer at least one question first.");
      return;
    }
    setFinishConfirmText("");
    setShowFinishConfirm(true);
  };

  const handleLowTime = () => {
    toast("5 minutes remaining. Your assessment will auto-submit when the timer reaches zero.");
  };

  const handleCriticalTime = () => {
    toast.error("1 minute remaining! Your assessment will auto-submit automatically.");
  };

  const handleTimeUp = () => {
    // Never submit before the exam has actually started (the timer can mount on
    // the pre-exam overview) or before questions have loaded.
    if (!examStarted || !sessionId || questions.length === 0) return;
    if (autoSubmitHandledRef.current || finishMutation.isPending) return;
    autoSubmitHandledRef.current = true;
    // Submit immediately when the timer expires. A countdown delay would land the
    // finish request AFTER the slot window closes (the server rejects finishes
    // past the window end), leaving the student stranded on the exam screen with
    // a 403 while the backend's own auto-submit already completed the attempt.
    toast.error("Time is up! Auto-submitting your assessment now...");
    finishMutation.mutate();
  };

  const handleSplitDrag = useCallback((e) => {
    e.preventDefault();
    const rect = e.currentTarget.parentElement.getBoundingClientRect();
    const onMove = (me) =>
      setLeftWidth(
        Math.max(
          25,
          Math.min(65, ((me.clientX - rect.left) / rect.width) * 100),
        ),
      );
    const onUp = () => {
      window.removeEventListener("mousemove", onMove);
      window.removeEventListener("mouseup", onUp);
    };
    window.addEventListener("mousemove", onMove);
    window.addEventListener("mouseup", onUp);
  }, []);

  // Vertical drag handle for the output panel (editor ↔ output).
  const handleOutputDrag = useCallback((e) => {
    e.preventDefault();
    const parentRect = e.currentTarget.parentElement.getBoundingClientRect();
    const onMove = (me) => {
      const editorTop = parentRect.top;
      const editorBottom = parentRect.bottom;
      const heightPx = editorBottom - editorTop;
      if (heightPx <= 0) return;
      const pct = ((editorBottom - me.clientY) / heightPx) * 100;
      setOutputHeight(Math.max(12, Math.min(60, pct)));
    };
    const onUp = () => {
      document.body.style.cursor = "";
      window.removeEventListener("mousemove", onMove);
      window.removeEventListener("mouseup", onUp);
    };
    document.body.style.cursor = "row-resize";
    window.addEventListener("mousemove", onMove);
    window.addEventListener("mouseup", onUp);
  }, []);

  // Vertical drag handle between the Linux terminal and the answer panel — lets
  // the student give the terminal more (or less) room while working.
  const handleLinuxTerminalDrag = useCallback((e) => {
    e.preventDefault();
    const parentRect = e.currentTarget.parentElement.getBoundingClientRect();
    const onMove = (me) => {
      const top = parentRect.top;
      const bottom = parentRect.bottom;
      const heightPx = bottom - top;
      if (heightPx <= 0) return;
      const pct = ((me.clientY - top) / heightPx) * 100;
      setLinuxTerminalPct(Math.max(25, Math.min(75, pct)));
    };
    const onUp = () => {
      document.body.style.cursor = "";
      window.removeEventListener("mousemove", onMove);
      window.removeEventListener("mouseup", onUp);
    };
    document.body.style.cursor = "row-resize";
    window.addEventListener("mousemove", onMove);
    window.addEventListener("mouseup", onUp);
  }, []);

  // ─── Derived status ───────────────────────────────────────────
  // All question ids are normalized to strings — the draft round-trips through
  // localStorage (which strips number types) and codeMap keys are strings, while
  // submittedQuestions holds whatever type the caller passed. A mixed set would
  // make `Set.has()` lookups fail for half the entries.
  const answeredSet = useMemo(() => {
    const set = new Set();
    submittedQuestions.forEach((qid) => set.add(String(qid)));
    Object.entries(codeMap).forEach(([key, code]) => {
      if (code && code.trim()) {
        const qid = String(key).split(":")[0];
        if (qid) set.add(qid);
      }
    });
    Object.keys(mcqAnswers).forEach((qid) => set.add(String(qid)));
    Object.keys(scriptAnswers).forEach((qid) => set.add(String(qid)));
    return set;
  }, [codeMap, submittedQuestions, mcqAnswers, scriptAnswers]);

  // Mark the active question as viewed so the palette can distinguish
  // "Not Viewed" from "Viewed but unanswered".
  useEffect(() => {
    const qid = questions[activeQuestionIdx]?.questionId;
    if (qid == null) return;
    const id = String(qid);
    setVisitedSet((prev) => (prev.has(id) ? prev : new Set([...prev, id])));
  }, [activeQuestionIdx, questions]);

  // ─── Per-section clock (V070) ────────────────────────────────────────
  // The server owns the time. We keep a local mirror of its answer purely to
  // tick the countdown smoothly between heartbeats; every value here is
  // OVERWRITTEN by the server on each beat, and nothing the client computes is
  // ever sent back. A section the server reports as expired is disabled, so a
  // tampered client cannot reopen it.
  const { data: sectionClocks, refetch: refetchSectionClocks } = useQuery({
    queryKey: ['section-clocks', assessmentId],
    queryFn: () => getAssessmentSectionTimes(assessmentId),
    enabled: !!assessmentId,
    // The clock is authoritative server state; do not let a cached copy outlive it.
    staleTime: 0,
    refetchOnWindowFocus: true,
  });

  const [clockBySection, setClockBySection] = useState({});
  useEffect(() => {
    if (Array.isArray(sectionClocks)) {
      setClockBySection(Object.fromEntries(sectionClocks.map((c) => [c.sectionId, c])));
    }
  }, [sectionClocks]);

  // Client-side countdown mirror, decremented once a second between heartbeats.
  // seedKey changes force a re-seed from the server's value, so the mirror can
  // never drift away from the authoritative total.
  const [localRemaining, setLocalRemaining] = useState({});
  useEffect(() => {
    setLocalRemaining(
      Object.fromEntries(
        Object.entries(clockBySection).map(([id, c]) => [id, c.remainingSeconds ?? null]),
      ),
    );
  }, [clockBySection]);

  useEffect(() => {
    const t = setInterval(() => {
      setLocalRemaining((prev) => {
        const next = {};
        let changed = false;
        for (const [id, v] of Object.entries(prev)) {
          if (v === null || v === undefined) { next[id] = v; continue; }
          const dec = Math.max(0, v - 1);
          next[id] = dec;
          if (dec !== v) changed = true;
        }
        return changed ? next : prev;
      });
    }, 1000);
    return () => clearInterval(t);
  }, []);

  const activeSectionId = useMemo(() => {
    const name = activeSection || currentQuestion?.sectionName
      || currentQuestion?.effectiveSectionName || assessment?.type?.name || "Section 1";
    return assessment?.sections?.find((s) => s.title === name)?.sectionId ?? null;
  }, [activeSection, currentQuestion, assessment]);

  const setSectionClock = useCallback((sectionId, state) => {
    if (sectionId == null || !state) return;
    setClockBySection((prev) => ({ ...prev, [sectionId]: state }));
  }, []);

  const enterMut = useMutation({
    mutationFn: ({ sectionId }) => enterAssessmentSection(assessmentId, sectionId),
    onSuccess: (state) => setSectionClock(activeSectionId, state),
    // A refused enter (locked section, no active attempt) is otherwise invisible: the tab
    // would just never start ticking. Say why, rather than failing silently.
    onError: (e) =>
      toast.error(
        e.response?.data?.message
          || "This section's timer could not be started. Reload the page to retry.",
      ),
  });
  // Leaving and beating are best-effort sync: the server charges the real elapsed time
  // either way, so a dropped call must not interrupt the student with an error.
  const leaveMut = useMutation({
    mutationFn: ({ sectionId }) => leaveAssessmentSection(assessmentId, sectionId),
    onSuccess: (state, { sectionId }) => setSectionClock(sectionId, state),
  });
  const beatMut = useMutation({
    mutationFn: ({ sectionId }) => heartbeatAssessmentSection(assessmentId, sectionId),
    onSuccess: (state) => setSectionClock(activeSectionId, state),
  });

  // Start the clock when the student settles into a section. `mutate` is the stable
  // function from the library; the `useMutation` result object is a new literal each
  // render, so it must not be listed as a dependency here.
  const enterSection = enterMut.mutate;
  useEffect(() => {
    if (activeSectionId == null) return;
    if (clockBySection[activeSectionId]?.running) return;
    if (clockBySection[activeSectionId]?.timeLimitExpired) return;
    enterSection({ sectionId: activeSectionId });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activeSectionId]);

  // Beat while the student stays put. 30s is short enough that a closed tab
  // cannot hide much time, and the server charges the real interval either way.
  //
  // Depend on the `mutate` FUNCTION, not the `useMutation` result object: the library
  // returns a fresh object literal on every render, so listing it here restarted this
  // interval on each render and the beat never actually fired.
  const beatSection = beatMut.mutate;
  useEffect(() => {
    if (activeSectionId == null) return;
    const t = setInterval(() => {
      if (document.hidden) return;
      beatSection({ sectionId: activeSectionId });
    }, 30000);
    return () => clearInterval(t);
  }, [activeSectionId, beatSection]);

  // Confirm the moment a section's budget runs out. The local mirror reaching zero is only
  // a prediction — the authoritative `timeLimitExpired` flag comes back with the clocks —
  // so re-read them as soon as another section hits zero, instead of leaving the student to
  // discover it as a 409 on their next answer.
  const zeroedSections = useMemo(
    () => Object.values(localRemaining).filter((v) => v === 0).length,
    [localRemaining],
  );
  const refetchedAtZeroRef = useRef(0);
  useEffect(() => {
    if (zeroedSections > refetchedAtZeroRef.current) {
      refetchSectionClocks();
    }
    refetchedAtZeroRef.current = zeroedSections;
  }, [zeroedSections, refetchSectionClocks]);

  const sectionTimeFor = useCallback(
    (sectionId) => (sectionId == null ? null : clockBySection[sectionId] ?? null),
    [clockBySection],
  );

  // The server decides what is locked. Using its answer removes the old local
  // guess (which only ever checked for empty sections) and keeps the tab strip
  // consistent with the availability endpoint the writes are actually gated by.
  const isSectionLocked = useCallback(
    (section, index) => {
      if (!section) return false;
      if (section.enabled === false) return true;
      if (clockBySection[section.sectionId]?.timeLimitExpired) return true;
      if (section.navigationMode !== 'SEQUENTIAL') return false;
      const ordered = [...sections]
        .map((name) => assessment?.sections?.find((s) => s.title === name))
        .filter(Boolean)
        .sort((a, b) => (a.displayOrder || 0) - (b.displayOrder || 0));
      return ordered.slice(0, index).some((prev) => {
        if (prev.enabled === false) return false;
        return !clockBySection[prev.sectionId]?.completed;
      });
    },
    [clockBySection, sections, assessment],
  );

  const leaveSection = leaveMut.mutate;
  const handleSectionChange = useCallback(
    (name) => {
      const nextId = assessment?.sections?.find((s) => s.title === name)?.sectionId ?? null;
      if (activeSectionId != null && activeSectionId !== nextId) {
        leaveSection({ sectionId: activeSectionId });
      }
      setActiveSection(name);
      setActiveQuestionIdxInSection(0);
      if (nextId != null) {
        enterSection({ sectionId: nextId });
      }
    },
    [assessment?.sections, activeSectionId, leaveSection, enterSection],
  );

  const questionSectionName = useMemo(
    () => getQuestionSectionTitle(currentQuestion),
    [currentQuestion, getQuestionSectionTitle],
  );
  const questionSectionId = useMemo(
    () => assessment?.sections?.find((s) => s.title === questionSectionName)?.sectionId ?? null,
    [assessment, questionSectionName],
  );
  useEffect(() => {
    if (questionSectionId == null || questionSectionId === activeSectionId) return;
    if (activeSectionId != null) leaveSection({ sectionId: activeSectionId });
    setActiveSection(questionSectionName);
    enterSection({ sectionId: questionSectionId });
  }, [questionSectionId, activeSectionId, questionSectionName, leaveSection, enterSection]);

  // Only the compilers the instructor/admin permitted are shown to the student.
  const permittedLanguages = useMemo(() => {
    const raw = assessment?.allowedCompilers;
    if (!raw) return POPULAR_LANGUAGES;
    const allowed = raw
      .split(",")
      .map((s) => s.trim().toLowerCase())
      .filter(Boolean);
    if (allowed.length === 0 || allowed.includes("mcq")) return POPULAR_LANGUAGES;
    const filtered = POPULAR_LANGUAGES.filter((l) => allowed.includes(l.id));
    return filtered.length > 0 ? filtered : POPULAR_LANGUAGES;
  }, [assessment?.allowedCompilers]);

  // The Linux environment must survive for the WHOLE exam: the terminal, the
  // "Verify Task" evaluation, and the finish-time auto-grading all inspect the
  // SAME container, so leaving the page must NOT tear it down mid-attempt. The
  // backend sweeps stale containers (idle 30 min) and finishAssessment cleans up
  // when the exam completes; the page only stops it in finishMutation.onSuccess.

  if (loadingAssessment || loadingQuestions) {
    return (
      <div className="h-dvh bg-slate-50 flex items-center justify-center">
        <LoadingSpinner
          message="Preparing assessment..."
          icon={Shield}
        />
      </div>
    );
  }

  const currentLang =
    langMap[currentQuestionId] &&
    permittedLanguages.some((l) => l.id === langMap[currentQuestionId].id)
      ? langMap[currentQuestionId]
      : permittedLanguages[0];
  const currentCode = currentQuestionId
    ? codeMap[codeKey(currentQuestionId, currentLang)] || ""
    : "";
  const currentQuestionOptions = currentQuestionId
    ? parseQuestionOptions(currentQuestion)
    : [];
  // The current question's own section decides script-vs-coding; the assessment-level
  // kind is only the fallback for a legacy question with no section. Deciding this from
  // the assessment alone meant a Linux section inside a Coding-typed assessment rendered
  // the code editor, and a Coding section inside an MCQ-typed assessment was gated off the
  // editor entirely — the student could not answer the question at all.
  const currentSectionFormat = questionFormatForQuestion(currentQuestion, assessment);

  const hasOptions = currentQuestionOptions.length > 0;
  const isFillBlank = currentQuestion?.questionType === "FILL_BLANK";
  const hasTestCases = Array.isArray(currentQuestion?.testCases) && currentQuestion.testCases.length > 0;
  const hasCodingMarkers = hasTestCases || Boolean(currentQuestion?.starterCode) || Boolean(currentQuestion?.inputFormat);

  let questionKind = "coding";
  if (currentQuestionId) {
    if (currentSectionFormat === "linux") {
      questionKind = "script";
    } else if (hasCodingMarkers && !hasOptions && !isFillBlank) {
      questionKind = "coding";
    } else if (hasOptions || isFillBlank) {
      questionKind = "mcq";
    } else if (currentSectionFormat === "coding") {
      questionKind = "coding";
    } else if (currentSectionFormat === "mcq") {
      questionKind = "mcq";
    } else {
      questionKind = "coding";
    }
  }

  const isCurrentMcq = questionKind === "mcq";
  const isCurrentScript = questionKind === "script";
  const currentMcqAnswer = currentQuestionId
    ? mcqAnswers[currentQuestionId]
    : null;
  const currentScriptAnswer = currentQuestionId
    ? scriptAnswers[currentQuestionId] || ""
    : "";
  const currentResult = testResults[currentQuestionId];
  const isRunning = runMutation.isPending || submitMutation.isPending;
  const isBookmarked = bookmarkSet.has(String(currentQuestionId));
  const isReviewed = reviewSet.has(String(currentQuestionId));

  // Per-question evaluation status from the live progress payload.
  const currentLinuxEntry = currentQuestionId
    ? linuxStatusByQuestion.get(currentQuestionId)
    : null;
  const currentLinuxStatus = currentLinuxEntry?.status || "NOT_STARTED";
  const currentLinuxMarks =
    currentLinuxEntry?.marks || currentQuestion?.marks || 1;
  const currentLinuxObtained = currentLinuxEntry?.obtainedMarks || 0;

  const studentName = profile?.fullName || user?.fullName || "Student";
  const studentRoll = profile?.rollNumber || user?.rollNumber || "—";
  const studentDepartment = profile?.department || "—";
  const avatarUrl = assetUrl(profilePhotoUrl || profile?.avatarUrl);

  // ── Status counts (current question set only) ───────────────────
  // Answered is always derived from the current questions (Total − Not Answered),
  // never from the raw state-set size: a restored draft can carry ids for
  // questions that are no longer in this attempt (the instructor changed the
  // bank or the per-attempt count), which would otherwise inflate the count
  // beyond the total.
  const unansweredCount = questions.filter(
    (q) => !answeredSet.has(String(q.questionId)),
  ).length;
  const answeredCount = questions.length - unansweredCount;
  const bookmarkedCount = questions.filter((q) =>
    bookmarkSet.has(String(q.questionId)),
  ).length;

  return (
    <DesktopOnlyGate>
      <div className="h-dvh flex flex-col bg-slate-50 overflow-hidden select-none">
      <video
        ref={proctoringVideoRef}
        autoPlay
        playsInline
        muted
        className="absolute top-0 left-0 w-px h-px opacity-0 pointer-events-none"
      />
      <canvas ref={proctoringCanvasRef} className="hidden" />

      {showPreExamOverview && (
        <div className="fixed inset-0 z-[60] flex items-center justify-center bg-slate-900/70 backdrop-blur-sm p-4">
          <div className="w-full max-w-2xl rounded-2xl bg-white shadow-2xl ring-1 ring-slate-200 animate-scaleIn overflow-hidden">
            {/* Header band */}
            <div className="px-6 py-5 bg-gradient-to-br from-indigo-600 via-indigo-600 to-violet-700 text-white">
              <div className="flex items-center gap-3">
                <div className="h-11 w-11 rounded-xl bg-white/20 flex items-center justify-center shadow-inner">
                  <ShieldCheck className="h-6 w-6" />
                </div>
                <div className="min-w-0">
                  <p className="text-[10px] font-semibold uppercase tracking-widest text-indigo-200">
                    Get Ready
                  </p>
                  <h2 className="text-lg font-bold truncate leading-tight">
                    {assessment?.title || "Your Assessment"}
                  </h2>
                </div>
              </div>

              {/* Circular countdown */}
              <div className="mt-5 flex items-center justify-center">
                <div className="relative">
                  <svg
                    className="-rotate-90"
                    width="120"
                    height="120"
                    viewBox="0 0 120 120"
                  >
                    <circle
                      cx="60"
                      cy="60"
                      r="52"
                      fill="none"
                      stroke="rgba(255,255,255,0.25)"
                      strokeWidth="8"
                    />
                    <circle
                      cx="60"
                      cy="60"
                      r="52"
                      fill="none"
                      stroke="white"
                      strokeWidth="8"
                      strokeLinecap="round"
                      strokeDasharray={2 * Math.PI * 52}
                      strokeDashoffset={
                        2 *
                        Math.PI *
                        52 *
                        (1 - preExamCountdown / PRE_EXAM_COUNTDOWN_SECONDS)
                      }
                      className="transition-all duration-1000 ease-linear"
                    />
                  </svg>
                  <div className="absolute inset-0 flex flex-col items-center justify-center">
                    <span className="text-4xl font-black tabular-nums">
                      {preExamCountdown}
                    </span>
                    <span className="text-[10px] font-medium uppercase tracking-widest text-indigo-200">
                      seconds
                    </span>
                  </div>
                </div>
              </div>
              <p className="mt-3 text-center text-xs text-indigo-200">
                Review the assessment summary — it begins automatically.
              </p>
              <div className="mt-3 flex justify-center">
                <button
                  type="button"
                  onClick={() => setPreExamCountdown(0)}
                  className="inline-flex items-center gap-1.5 px-4 py-1.5 rounded-lg bg-white/20 hover:bg-white/30 text-xs font-semibold text-white transition-colors cursor-pointer"
                >
                  Start Assessment Now →
                </button>
              </div>
            </div>

            {/* Body — scrolls when the rules list is long so every applicable
                rule stays reachable within the fixed overview overlay. */}
            <div className="px-6 py-5 space-y-4 max-h-[70vh] overflow-y-auto">
              <div className="grid grid-cols-3 gap-3">
                <div className="rounded-xl bg-slate-50 border border-gray-200 p-3 text-center">
                  <ListChecks className="h-5 w-5 text-indigo-600 mx-auto mb-1" />
                  <p className="text-xl font-black text-gray-900">{questions.length || assessment?.totalQuestions || "—"}</p>
                  <p className="text-[11px] text-gray-500 font-medium">Questions</p>
                </div>
                <div className="rounded-xl bg-slate-50 border border-gray-200 p-3 text-center">
                  <Clock className="h-5 w-5 text-indigo-600 mx-auto mb-1" />
                  <p className="text-xl font-black text-gray-900">
                    {hookRemainingMinutes ?? remainingMinutesFromState ?? assessment?.durationMinutes ?? 60}
                  </p>
                  <p className="text-[11px] text-gray-500 font-medium">Minutes</p>
                </div>
                <div className="rounded-xl bg-slate-50 border border-gray-200 p-3 text-center">
                  <ShieldCheck className="h-5 w-5 text-indigo-600 mx-auto mb-1" />
                  <p className="text-xl font-black text-gray-900">
                    {aiProctoringEnabled ? "AI" : "Basic"}
                  </p>
                  <p className="text-[11px] text-gray-500 font-medium">Proctoring</p>
                </div>
              </div>

<div className="rounded-xl border border-gray-200 bg-slate-50 p-3.5">
                  <h3 className="text-xs font-bold text-gray-700 uppercase tracking-wide mb-2.5 flex items-center gap-1.5">
                    <ShieldCheck className="h-3.5 w-3.5 text-indigo-500" /> Assessment Rules
                  </h3>
                  <ul className="grid gap-1.5 text-xs text-gray-600">
                    {buildAssessmentRules(proctoringPolicy).map((rule) => (
                      <li key={rule.text} className="flex items-start gap-2">
                        <CheckCircle2 className="h-3.5 w-3.5 text-emerald-500 mt-0.5 shrink-0" />
                        {rule.text}
                      </li>
                    ))}
                  </ul>
                </div>
            </div>
          </div>
        </div>
      )}

      {mediaWarning && (
        <div className="shrink-0 bg-amber-50 border-b border-amber-200 px-4 py-2 flex items-center gap-3">
          <AlertTriangle className="h-4 w-4 text-amber-500 shrink-0" />
          <p className="text-xs text-amber-800 flex-1">
            {mediaWarning.message}
          </p>
          {mediaWarning.type === "camera" && (
            <button
              onClick={restoreCamera}
              className="inline-flex items-center gap-1 text-xs font-medium text-amber-700 hover:text-amber-900 bg-amber-100 hover:bg-amber-200 px-2.5 py-1 rounded-md"
            >
              <RefreshCw className="h-3 w-3" /> Reconnect Camera
            </button>
          )}
          {mediaWarning.type === "screen" && (
            <button
              onClick={restoreScreenShare}
              className="inline-flex items-center gap-1 text-xs font-medium text-amber-700 hover:text-amber-900 bg-amber-100 hover:bg-amber-200 px-2.5 py-1 rounded-md"
            >
              <RefreshCw className="h-3 w-3" /> Re-share Screen
            </button>
          )}
          {mediaWarning.type === "fullscreen" && (
            <button
              onClick={() => {
                document.documentElement.requestFullscreen?.()?.catch(() => {});
                setMediaWarning((p) => (p?.type === "fullscreen" ? null : p));
              }}
              className="inline-flex items-center gap-1 text-xs font-medium text-amber-700 hover:text-amber-900 bg-amber-100 hover:bg-amber-200 px-2.5 py-1 rounded-md"
            >
              <Maximize2 className="h-3 w-3" /> Re-enter Fullscreen
            </button>
          )}
        </div>
      )}

      <header className="flex items-center justify-between gap-3 px-4 py-2.5 bg-white border-b border-gray-200 shrink-0">
        {/* Left: assessment title */}
        <div className="flex items-center gap-3 min-w-0">
          <div className="h-9 w-9 rounded-xl bg-gradient-to-br from-indigo-600 to-violet-600 flex items-center justify-center shrink-0 shadow-sm shadow-indigo-600/25">
            <Shield className="h-5 w-5 text-white" />
          </div>
          <div className="min-w-0">
            <div className="flex items-center gap-2 flex-wrap">
              <h1 className="text-sm font-semibold text-gray-900 truncate">
                {assessment?.title || "Secure Assessment"}
              </h1>
              <span
                className={cn(
                  "text-[10px] px-2 py-0.5 rounded-full border font-medium",
                  aiProctoringEnabled
                    ? "text-emerald-700 border-emerald-300 bg-emerald-50"
                    : "text-sky-700 border-sky-300 bg-sky-50",
                )}
              >
                {aiProctoringEnabled ? "AI Proctoring" : "Basic Proctoring"}
              </span>
            </div>
            <p className="text-[11px] text-gray-400 truncate">
              {assessment?.course?.title || "Coding Assessment"} · {questions.length}{" "}
              questions
            </p>
          </div>
        </div>

        {/* Right: identity + timer + actions */}
        <div className="flex items-center gap-2.5 shrink-0">
          {/* Student identity */}
          <div className="hidden md:flex items-center gap-3 pl-2.5 pr-3 py-1.5 rounded-xl bg-slate-50 border border-gray-200">
            <div className="relative h-9 w-9 rounded-full overflow-hidden bg-indigo-100 flex items-center justify-center shrink-0">
              {avatarUrl ? (
                <img
                  src={avatarUrl}
                  alt={studentName}
                  className="h-full w-full object-cover"
                />
              ) : (
                <User className="h-5 w-5 text-indigo-600" />
              )}
            </div>
            <div className="leading-tight">
              <p className="text-xs font-semibold text-gray-900 max-w-36 truncate">
                {studentName}
              </p>
              <p className="text-[10px] text-gray-500 flex items-center gap-1">
                <GraduationCap className="h-3 w-3 text-indigo-500" />
                {studentDepartment}
              </p>
            </div>
            <div className="h-8 w-px bg-gray-200 mx-1" />
            <div className="leading-tight text-right">
              <p className="text-[10px] text-gray-400 uppercase tracking-wider font-medium">
                Roll No
              </p>
              <p className="text-xs font-bold text-gray-800 font-mono">
                {studentRoll}
              </p>
            </div>
          </div>

          <div className="hidden sm:block h-8 w-px bg-gray-200" />

          {/* Save indicator */}
          <div className="hidden lg:flex items-center gap-1.5 text-[11px] font-medium text-gray-400">
            <Save
              className={cn(
                "h-3.5 w-3.5",
                saveStatus === "saving" ? "text-amber-500 animate-pulse" : "text-emerald-500",
              )}
            />
            {saveStatus === "saving" ? "Saving..." : saveStatus === "saved" ? "Saved" : "Auto-save"}
          </div>

          <ExamTimer
            deadlineAt={effectiveDeadlineAt}
            durationMinutes={
              hookRemainingMinutes ??
              remainingMinutesFromState ??
              assessment?.durationMinutes ??
              60
            }
            onTimeUp={handleTimeUp}
            onLowTime={handleLowTime}
            onCriticalTime={handleCriticalTime}
          />

          <button
            onClick={toggleFullscreen}
            className="p-2 rounded-lg text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 transition-colors"
            title={
              fullscreenRequired
                ? "Fullscreen is required for this assessment"
                : isFullscreen
                  ? "Exit fullscreen"
                  : "Enter fullscreen"
            }
          >
            {fullscreenRequired && isFullscreen ? (
              <Shield className="h-4 w-4 text-emerald-500" />
            ) : fullscreenRequired ? (
              <Maximize2 className="h-4 w-4 text-amber-500" />
            ) : isFullscreen ? (
              <Minimize2 className="h-4 w-4" />
            ) : (
              <Maximize2 className="h-4 w-4" />
            )}
          </button>

          <button
            onClick={() => setNavigatorOpen(true)}
            className="inline-flex items-center gap-1.5 px-3 py-2 text-xs font-semibold text-indigo-600 bg-indigo-50 hover:bg-indigo-100 rounded-lg transition-colors"
            title="Open question navigator"
          >
            <Grid3x3 className="h-3.5 w-3.5" />
            <span className="hidden sm:inline">Questions</span>
          </button>

          <button
            onClick={handleFinish}
            disabled={finishMutation.isPending}
            className="inline-flex items-center gap-1.5 px-3 py-2 text-xs font-semibold bg-red-600 hover:bg-red-700 text-white rounded-lg disabled:opacity-50"
          >
            <LogOut className="h-3.5 w-3.5" /> Finish
          </button>
        </div>
      </header>

      {violationBanner && (
        <div
          className={cn(
            "shrink-0 px-4 py-2 flex items-center justify-center gap-2 text-xs font-semibold",
            violationBanner.level === "error"
              ? "bg-red-50 border-b border-red-200 text-red-600"
              : "bg-amber-50 border-b border-amber-200 text-amber-700",
          )}
        >
          {violationBanner.level === "error" ? (
            <XCircle className="h-4 w-4 text-red-400" />
          ) : (
            <AlertTriangle className="h-4 w-4 text-amber-400" />
          )}
          {violationBanner.message}
        </div>
      )}

      {sections.length > 1 && (
        <div className="shrink-0 px-4 py-2 bg-white border-b border-gray-200 flex items-center gap-1.5 overflow-x-auto">
          <Layers className="h-4 w-4 text-indigo-400 shrink-0" />
          {sections.map((name, sIdx) => {
            // Prefer assessment.sections for question count, fall back to legacy filter
            const sectionMeta = assessment?.sections?.find((s) => s.title === name);
            const count = questions.filter(
              (q) => (q?.sectionName || q?.effectiveSectionName || assessment?.type?.name || "Section 1") === name,
            ).length;
            const active =
              name ===
              (activeSection || currentQuestion?.sectionName || currentQuestion?.effectiveSectionName || assessment?.type?.name || "Section 1");
            // Lock state comes from the server's per-section clock, which is the same
            // state the answer endpoints gate on. The previous local check only asked
            // whether a section had any questions at all, so a student could click into
            // a section whose questions were unanswered.
            const isLocked = isSectionLocked(sectionMeta, sIdx);
            const clock = sectionTimeFor(sectionMeta?.sectionId);
            const remaining = sectionMeta?.sectionId != null
              ? localRemaining[sectionMeta.sectionId]
              : null;
            const isTimeOut = Boolean(clock?.timeLimitExpired);
            return (
              <button
                key={name}
                type="button"
                onClick={() => !isLocked && handleSectionChange(name)}
                disabled={isLocked}
                className={cn(
                  "shrink-0 inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-semibold border transition-colors",
                  isLocked
                    ? "bg-gray-50 text-gray-400 border-gray-200 cursor-not-allowed"
                    : active
                      ? "bg-indigo-600 text-white border-indigo-600 shadow-sm"
                      : "bg-white text-gray-600 border-gray-200 hover:border-indigo-300 hover:text-indigo-600",
                )}
              >
                {isLocked ? <span aria-hidden="true">🔒</span> : null}
                {isTimeOut ? (
                  <span className={cn(
                    "px-1 rounded text-[10px] font-bold",
                    active ? "bg-white/25 text-white" : "bg-rose-100 text-rose-700",
                  )}>
                    time up
                  </span>
                ) : remaining != null ? (
                  <span className={cn(
                    "px-1 rounded text-[10px] tabular-nums font-semibold",
                    remaining <= 60
                      ? (active ? "bg-rose-300 text-rose-950" : "bg-rose-100 text-rose-700")
                      : (active ? "bg-white/25 text-white" : "bg-gray-100 text-gray-600"),
                  )}>
                    {formatClock(remaining)}
                  </span>
                ) : null}
                {name}
                <span
                  className={cn(
                    "text-[10px] font-bold rounded-full px-1.5 py-0.5",
                    active ? "bg-white/20 text-white" : "bg-gray-100 text-gray-500",
                  )}
                >
                  {count}
                </span>
              </button>
            );
          })}
        </div>
      )}

      {isLinuxAssessment && examStarted && (
        <LinuxProgressSummary
          progress={linuxProgress}
          evaluating={evaluateProgressMutation.isPending}
        />
      )}

      {(aiProctoringEnabled || webcamMonitoringEnabled) && webcamReady && (
        <div className="fixed bottom-4 right-4 z-40 w-32 sm:w-44 rounded-xl overflow-hidden bg-white border border-gray-200 shadow-xl pointer-events-none">
          <video
            ref={selfViewRef}
            autoPlay
            playsInline
            muted
            className="w-full aspect-video object-cover bg-slate-900"
            style={{ transform: 'scaleX(-1)' }}
          />
          <div className="flex items-center gap-1.5 sm:gap-2 px-2 py-1.5 bg-white/95">
            <span className={`h-2 w-2 rounded-full ${webcamReady ? "bg-emerald-400" : "bg-red-400"}`} />
            <span className="text-[9px] sm:text-[10px] text-gray-500">Cam</span>
            <span className={`h-2 w-2 rounded-full ${screenReady ? "bg-emerald-400" : "bg-red-400"}`} />
            <span className="text-[9px] sm:text-[10px] text-gray-500">Screen</span>
            {aiProctoringEnabled && (
              <span
                className={`ml-0.5 sm:ml-1 inline-flex items-center gap-1 rounded px-1 sm:px-1.5 py-0.5 text-[8px] sm:text-[9px] font-medium ${
                  identityLive?.verified === false
                    ? "bg-red-50 text-red-500"
                    : identityLive?.verified === true
                      ? "bg-emerald-50 text-emerald-600"
                      : "bg-gray-100 text-gray-500"
                }`}
                title={
                  identityLive?.verified === false
                    ? "Identity mismatch detected — the person on camera no longer matches the verified student."
                    : identityLive?.verified === true
                      ? "Identity verified continuously against your profile photo"
                      : "Identity verification status pending"
                }
              >
                {identityLive?.verified === false
                  ? "ID FAIL"
                  : identityLive?.verified === true
                    ? "ID OK"
                    : "ID —"}
              </span>
            )}
            {profilePhotoUrl && (
              <img
                src={profilePhotoUrl}
                alt="Profile"
                className="ml-auto h-5 w-5 sm:h-6 sm:w-6 rounded-full object-cover border border-gray-200"
              />
            )}
          </div>
        </div>
      )}

      <div className="flex-1 flex min-h-0">
        <div
          className="h-full overflow-hidden flex flex-col"
          style={{ width: `${leftWidth}%` }}
        >
          {/* Question toolbar */}
          <div className="px-3 py-2 bg-white border-b border-gray-200 flex items-center justify-between shrink-0">
            <span className="text-xs font-medium text-gray-500">
              Question <span className="font-bold text-gray-900">{safeIdxInSection + 1}</span> of {activeSectionQuestions.length}
            </span>
            <div className="flex items-center gap-1.5">
              <button
                onClick={toggleBookmark}
                className={cn(
                  "inline-flex items-center gap-1 rounded-lg px-2 py-1.5 text-[11px] font-medium transition-colors",
                  isBookmarked
                    ? "bg-amber-50 text-amber-600 border border-amber-200"
                    : "text-gray-400 hover:text-amber-500 hover:bg-amber-50",
                )}
                title="Bookmark this question"
              >
                <Bookmark className={cn("h-3.5 w-3.5", isBookmarked && "fill-amber-500 text-amber-500")} />
                <span className="hidden sm:inline">Bookmark</span>
              </button>
              <button
                onClick={toggleReview}
                className={cn(
                  "inline-flex items-center gap-1 rounded-lg px-2 py-1.5 text-[11px] font-medium transition-colors",
                  isReviewed
                    ? "bg-violet-50 text-violet-600 border border-violet-200"
                    : "text-gray-400 hover:text-violet-500 hover:bg-violet-50",
                )}
                title="Mark for review"
              >
                <Eye className={cn("h-3.5 w-3.5", isReviewed && "text-violet-500 fill-violet-500")} />
                <span className="hidden sm:inline">Review</span>
              </button>
              <div className="h-5 w-px bg-gray-200 mx-1" />
              <button
                onClick={() => setActiveQuestionIdxInSection((p) => Math.max(0, p - 1))}
                disabled={safeIdxInSection === 0 || noBackNavigation}
                className="inline-flex items-center gap-1 rounded-lg bg-white border border-gray-200 px-2 py-1.5 text-[11px] font-medium text-gray-600 hover:border-gray-300 hover:bg-gray-50 disabled:opacity-40"
              >
                <ChevronLeft className="h-3 w-3" /> Prev
              </button>
              {safeIdxInSection < activeSectionQuestions.length - 1 ? (
                <button
                  onClick={() => setActiveQuestionIdxInSection((p) => p + 1)}
                  disabled={oneQuestionMode}
                  className="inline-flex items-center gap-1 rounded-lg bg-white border border-gray-200 px-2 py-1.5 text-[11px] font-medium text-gray-600 hover:border-gray-300 hover:bg-gray-50 disabled:opacity-40"
                >
                  Next <ChevronRight className="h-3 w-3" />
                </button>
              ) : (() => {
                const curSecIdx = sections.indexOf(effectiveActiveSection);
                const hasNextSec = curSecIdx >= 0 && curSecIdx < sections.length - 1;
                const nextSecName = hasNextSec ? sections[curSecIdx + 1] : null;
                const nextSecMeta = nextSecName ? assessment?.sections?.find((s) => s.title === nextSecName) : null;
                const isNextSecLocked = nextSecMeta ? isSectionLocked(nextSecMeta, curSecIdx + 1) : false;
                return hasNextSec ? (
                  <button
                    onClick={() => {
                      if (!isNextSecLocked) {
                        handleSectionChange(nextSecName);
                      }
                    }}
                    disabled={isNextSecLocked}
                    className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-indigo-700 shadow-sm disabled:opacity-40 transition-colors cursor-pointer"
                    title={isNextSecLocked ? "Next section is locked" : `Proceed to ${nextSecName}`}
                  >
                    Next Section <ChevronRight className="h-3.5 w-3.5" />
                  </button>
                ) : (
                  <button
                    disabled
                    className="inline-flex items-center gap-1 rounded-lg bg-white border border-gray-200 px-2 py-1.5 text-[11px] font-medium text-gray-400 opacity-40 cursor-not-allowed"
                  >
                    Next <ChevronRight className="h-3 w-3" />
                  </button>
                );
              })()}
            </div>
          </div>

          {isCurrentScript && currentQuestion && (
            <LinuxQuestionStatusBar
              index={activeQuestionIdx}
              marks={currentLinuxMarks}
              status={currentLinuxStatus}
              obtainedMarks={currentLinuxObtained}
              checks={currentLinuxEntry?.checks}
              summary={currentLinuxEntry?.summary}
            />
          )}

          <div className="flex-1 min-h-0 overflow-hidden">
            <AssessmentQuestionPanel
              question={currentQuestion}
              index={safeIdxInSection + 1}
            />
          </div>
        </div>

        <div
          className="w-1 cursor-col-resize shrink-0 bg-gray-200 hover:bg-indigo-400/60 transition-colors"
          onMouseDown={handleSplitDrag}
        />

        <div
          className="h-full flex flex-col min-w-0"
          style={{ width: `${100 - leftWidth}%` }}
        >
          {/* Type label / editor toolbar (MCQ questions show a type chip instead) */}
          {isCurrentScript ? (
            <div className="flex items-center justify-between px-3 py-2 bg-white border-b border-gray-200 shrink-0">
              <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-indigo-600">
                <SquareTerminal className="h-4 w-4" />
                Linux Task Workspace
              </span>
              <div className="flex items-center gap-2">
                <LinuxStatusBadge status={currentLinuxStatus} />
                <button
                  onClick={() => evaluateProgressMutation.mutate()}
                  disabled={evaluateProgressMutation.isPending}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold bg-indigo-600 hover:bg-indigo-700 text-white rounded-lg shadow-sm shadow-indigo-600/20 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
                  title="Run the marked sheet against your environment to check this task"
                >
                  {evaluateProgressMutation.isPending ? (
                    <>
                      <span className="h-3 w-3 rounded-full border-2 border-white/40 border-t-white animate-spin" />
                      Evaluating…
                    </>
                  ) : (
                    <>
                      <CheckCircle2 className="h-3.5 w-3.5" />
                      Verify Task
                    </>
                  )}
                </button>
              </div>
            </div>
          ) : isCurrentMcq && (hasOptions || isFillBlank) ? (
            <div className="flex items-center justify-between px-3 py-2 bg-white border-b border-gray-200 shrink-0">
              <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-indigo-600">
                <ListChecks className="h-4 w-4" />
                {currentQuestion?.questionType === "FILL_BLANK"
                  ? "Fill in the Blank"
                  : currentQuestion?.multipleAnswer ||
                      currentQuestion?.questionType === "MULTIPLE_ANSWER"
                    ? "Multiple Answer"
                    : "Single Answer"}
              </span>
              {/* Save state + clear are rendered inside the answer panel */}
            </div>
          ) : (
          <div className="flex items-center justify-between px-3 py-2 bg-white border-b border-gray-200 shrink-0">
            <div className="flex items-center gap-2.5">
              <div className="flex items-center gap-2 text-gray-400">
                <Code2 className="h-4 w-4" />
              </div>
              <div className="relative">
                <select
                  value={currentLang.id}
                  onChange={(e) => {
                    const lang = permittedLanguages.find(
                      (l) => l.id === e.target.value,
                    );
                    if (lang) {
                      setLangMap((p) => ({ ...p, [currentQuestionId]: lang }));
                      setCodeMap((p) => ({
                        ...p,
                        [codeKey(currentQuestionId, lang)]:
                          p[codeKey(currentQuestionId, lang)] ??
                          (DEFAULT_STARTER_CODE[lang.monacoId] ||
                            DEFAULT_STARTER_CODE.java ||
                            ""),
                      }));
                    }
                  }}
                  className="appearance-none bg-slate-50 text-gray-700 text-xs font-semibold rounded-lg pl-3 pr-8 py-2 border border-gray-200 focus:outline-none focus:ring-2 focus:ring-indigo-500/30 cursor-pointer"
                >
                  {permittedLanguages.map((l) => (
                    <option key={l.id} value={l.id}>
                      {l.name}
                    </option>
                  ))}
                </select>
                <svg
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 h-3 w-3 text-gray-400 pointer-events-none"
                  viewBox="0 0 20 20"
                  fill="currentColor"
                >
                  <path
                    fillRule="evenodd"
                    d="M5.23 7.21a.75.75 0 011.06.02L10 11.168l3.71-3.938a.75.75 0 111.08 1.04l-4.25 4.5a.75.75 0 01-1.08 0l-4.25-4.5a.75.75 0 01.02-1.06z"
                    clipRule="evenodd"
                  />
                </svg>
              </div>
            </div>

            <div className="flex items-center gap-2">
              <button
                onClick={toggleEditorTheme}
                className="p-2 rounded-lg text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 transition-colors"
                title={editorTheme === "dark" ? "Switch to light theme" : "Switch to dark theme"}
              >
                {editorTheme === "dark" ? (
                  <Sun className="h-4 w-4" />
                ) : (
                  <Moon className="h-4 w-4" />
                )}
              </button>
              <button
                onClick={handleRun}
                disabled={isRunning}
                className="inline-flex items-center gap-1.5 px-3 py-2 text-xs font-medium bg-white border border-gray-200 hover:border-indigo-300 hover:text-indigo-600 text-gray-700 rounded-lg disabled:opacity-50 transition-colors"
              >
                <Play className="h-3.5 w-3.5" />{" "}
                {runMutation.isPending ? "Running..." : "Run"}
              </button>
              <button
                onClick={handleSubmit}
                disabled={isRunning}
                className="inline-flex items-center gap-1.5 px-3 py-2 text-xs font-semibold bg-emerald-600 hover:bg-emerald-700 text-white rounded-lg disabled:opacity-50"
              >
                <Send className="h-3.5 w-3.5" />{" "}
                {submitMutation.isPending ? "Submitting..." : "Submit"}
              </button>
            </div>
          </div>
          )}

          {isCurrentScript ? (
            <div className="flex flex-col min-h-0 flex-1">
              {evaluateProgressMutation.data?.message &&
                !evaluateProgressMutation.data?.evaluated && (
                  <div className="shrink-0 mx-3 mt-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-[11px] font-medium text-amber-700 flex items-start gap-1.5">
                    <AlertTriangle className="h-3.5 w-3.5 shrink-0 mt-0.5" />
                    <span>{evaluateProgressMutation.data.message}</span>
                  </div>
                )}
              <div
                className="shrink-0 min-h-0"
                style={{ height: `${linuxTerminalPct}%` }}
              >
                <LinuxTerminalPanel
                  assessmentId={assessmentId}
                  fill
                />
              </div>
              <div
                className="group h-1 cursor-row-resize shrink-0 bg-gray-100 hover:bg-indigo-400/60 active:bg-indigo-500/70 transition-colors relative"
                onMouseDown={handleLinuxTerminalDrag}
                title="Drag to resize the terminal"
              >
                <div className="absolute left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2 flex items-center gap-1 opacity-0 group-hover:opacity-100 transition-opacity">
                  <div className="h-1 w-8 rounded-full bg-indigo-400" />
                </div>
              </div>
              <ScriptAnswerPanel
                question={currentQuestion}
                assessmentId={assessmentId}
                value={currentScriptAnswer}
                isSaving={scriptAnswerMutation.isPending}
                onSave={(questionId, script) =>
                  scriptAnswerMutation.mutate({ questionId, script })
                }
                onClear={(questionId) =>
                  scriptAnswerMutation.mutate({ questionId, script: "" })
                }
              />
            </div>
          ) : isCurrentMcq && (hasOptions || isFillBlank) ? (
            <McqAnswerPanel
              question={currentQuestion}
              value={currentMcqAnswer}
              isSaving={mcqAnswerMutation.isPending}
              onSave={(questionId, selectedOption) =>
                mcqAnswerMutation.mutate({ questionId, selectedOption })
              }
              onClear={(questionId) =>
                mcqAnswerMutation.mutate({ questionId, selectedOption: "" })
              }
            />
          ) : (
          <>
          <div
            className="flex-1 min-h-0"
            style={{ height: `calc(${100 - outputHeight}% - 4px)` }}
          >
            <Editor
              language={currentLang.monacoId}
              theme={editorTheme === "dark" ? "vs-dark" : "light"}
              value={currentCode}
              onChange={(v) =>
                setCodeMap((p) => ({
                  ...p,
                  [codeKey(currentQuestionId, currentLang)]: v || "",
                }))
              }
              options={{
                minimap: { enabled: false },
                fontSize: 14,
                scrollBeyondLastLine: false,
                automaticLayout: true,
                tabSize: 4,
                wordWrap: "on",
                padding: { top: 12 },
                fontLigatures: true,
                scrollbar: { verticalScrollbarSize: 8, horizontalScrollbarSize: 8 },
              }}
            />
          </div>

          {/* Output resize handle */}
          <div
            className="group h-1 cursor-row-resize shrink-0 bg-gray-100 hover:bg-indigo-400/60 active:bg-indigo-500/70 transition-colors relative"
            onMouseDown={handleOutputDrag}
            title="Drag to resize output"
          >
            <div className="absolute left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2 flex items-center gap-1 opacity-0 group-hover:opacity-100 transition-opacity">
              <div className="h-1 w-8 rounded-full bg-indigo-400" />
            </div>
          </div>

          <div
            className="border-t border-gray-200 shrink-0 overflow-hidden"
            style={{ height: `${outputHeight}%` }}
          >
            <AssessmentOutputPanel
              result={currentResult}
              error={currentResult?.error || null}
              isRunning={isRunning}
              onSubmitMode={lastActionRef.current === "submit"}
            />
          </div>
          </>
          )}
        </div>
      </div>

      <QuestionNavigator
        open={navigatorOpen}
        assessmentTypeName={assessment?.type?.name}
        onClose={() => setNavigatorOpen(false)}
        questions={questions}
        activeQuestionIdx={activeQuestionIdx}
        onSelect={(idx) => {
          if (!canNavigateToQuestion(idx)) {
            toast.error("Navigation restricted.");
            return;
          }
          const targetQ = questions[idx];
          if (targetQ) {
            const targetSec = getQuestionSectionTitle(targetQ);
            if (targetSec !== effectiveActiveSection) {
              handleSectionChange(targetSec);
            }
            const targetSecQuestions = questions.filter(
              (q) => getQuestionSectionTitle(q) === targetSec,
            );
            const idxInSec = targetSecQuestions.findIndex(
              (q) => q.questionId === targetQ.questionId,
            );
            setMaxReachedQuestionIdx((p) => Math.max(p, idx));
            setActiveQuestionIdxInSection(Math.max(0, idxInSec));
            setNavigatorOpen(false);
          }
        }}
        answeredSet={answeredSet}
        bookmarkSet={bookmarkSet}
        reviewSet={reviewSet}
        statusByQuestion={isLinuxAssessment ? linuxStatusByQuestion : null}
      />

      <Modal
        isOpen={showFinishConfirm}
        onClose={() => setShowFinishConfirm(false)}
        title="Finish Assessment"
        subtitle="Confirm your submission"
        icon={ShieldCheck}
        size="lg"
      >
        <div className="space-y-5">
          {/* Progress summary */}
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            <div className="rounded-xl border border-gray-200 bg-slate-50 p-3 text-center">
              <p className="text-2xl font-black text-gray-900">{questions.length}</p>
              <p className="text-[11px] text-gray-500 font-medium mt-0.5">Total</p>
            </div>
            <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-center">
              <p className="text-2xl font-black text-emerald-600">{answeredCount}</p>
              <p className="text-[11px] text-emerald-600/70 font-medium mt-0.5">Answered</p>
            </div>
            <div className="rounded-xl border border-red-200 bg-red-50 p-3 text-center">
              <p className="text-2xl font-black text-red-500">{unansweredCount}</p>
              <p className="text-[11px] text-red-500/70 font-medium mt-0.5">Not Answered</p>
            </div>
            <div className="rounded-xl border border-amber-200 bg-amber-50 p-3 text-center">
              <p className="text-2xl font-black text-amber-600">{bookmarkedCount}</p>
              <p className="text-[11px] text-amber-600/70 font-medium mt-0.5">Bookmarked</p>
            </div>
          </div>

          <div className="rounded-xl border border-gray-200 bg-slate-50 p-3.5 text-sm text-gray-600 flex items-start gap-2.5">
            <AlertTriangle className="h-4 w-4 text-amber-500 shrink-0 mt-0.5" />
            <p>
              Submitting will end your session and you cannot make further changes.
              {unansweredCount > 0 && (
                <span className="font-medium text-amber-700">
                  {" "}You still have {unansweredCount} unanswered question{unansweredCount === 1 ? "" : "s"}.
                </span>
              )}
            </p>
          </div>

          {/* Type-to-confirm */}
          <div className="rounded-xl border border-red-200 bg-red-50/70 p-4">
            <label htmlFor="finish-confirm" className="block text-xs font-semibold text-red-700 mb-2">
              To confirm, type{" "}
              <span className="inline-flex items-center gap-1 rounded-md border border-red-300 bg-white px-1.5 py-0.5 font-black tracking-widest text-red-700">
                END
              </span>{" "}
              in the box below
            </label>
            <input
              id="finish-confirm"
              type="text"
              value={finishConfirmText}
              onChange={(e) => setFinishConfirmText(e.target.value)}
              autoFocus
              autoComplete="off"
              className="w-full rounded-lg border border-gray-300 bg-white px-3.5 py-2.5 text-base font-semibold uppercase tracking-widest text-gray-800 shadow-sm focus:outline-none focus:ring-2 focus:ring-red-500 focus:border-red-400"
              placeholder="Type END"
            />
            {finishConfirmText.trim().toUpperCase() === "END" && (
              <p className="mt-2 flex items-center gap-1.5 text-xs font-medium text-emerald-700">
                <CheckCircle2 className="h-3.5 w-3.5" /> Confirmed — you can now submit.
              </p>
            )}
          </div>

          <div className="flex items-center justify-end gap-2.5 pt-1">
            <button
              onClick={() => setShowFinishConfirm(false)}
              className="px-4 py-2.5 text-sm font-medium text-gray-600 hover:text-gray-900 hover:bg-gray-100 rounded-lg transition-colors"
            >
              Keep Working
            </button>
            <button
              onClick={() => {
                if (autoSubmitHandledRef.current || finishMutation.isPending) return;
                setShowFinishConfirm(false);
                finishMutation.mutate();
              }}
              disabled={finishMutation.isPending || finishConfirmText.trim().toUpperCase() !== "END"}
              className="inline-flex items-center gap-2 px-4 py-2.5 text-sm font-semibold bg-red-600 hover:bg-red-700 text-white rounded-lg shadow-sm shadow-red-600/20 disabled:opacity-50 disabled:cursor-not-allowed disabled:shadow-none"
            >
              {finishMutation.isPending ? (
                <>
                  <svg className="animate-spin h-4 w-4" viewBox="0 0 24 24">
                    <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" fill="none" />
                    <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z" />
                  </svg>
                  Submitting...
                </>
              ) : (
                <>
                  <CheckCircle2 className="h-4 w-4" />
                  Finish & Submit
                </>
              )}
            </button>
          </div>
        </div>
      </Modal>
    </div>
    </DesktopOnlyGate>
  );
}

export default SecureAssessmentPage;
