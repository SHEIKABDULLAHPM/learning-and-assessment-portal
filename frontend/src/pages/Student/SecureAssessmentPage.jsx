import { useState, useCallback, useEffect, useRef } from "react";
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
  RefreshCw,
  XCircle,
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
} from "../../features/assessment/assessmentService";
import { POPULAR_LANGUAGES } from "../../features/coding/codeService";
import { DEFAULT_STARTER_CODE } from "../../features/coding/practice";
import { isAiProctoringEnabled } from "../../features/proctoring/proctoringPolicy";
import {
  releaseAllMediaStreams,
  ensureCameraPermission,
  ensureScreenPermission,
} from "../../features/proctoring/mediaSessionManager";
import LoadingSpinner from "../../components/common/LoadingSpinner";
import ConfirmDialog from "../../components/common/ConfirmDialog";
import ExamTimer from "../../components/assessment/ExamTimer";
import AssessmentQuestionPanel from "../../components/assessment/AssessmentQuestionPanel";
import toast from "react-hot-toast";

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
  IDENTITY_MISMATCH: "Face mismatch",
};

export default function SecureAssessmentPage() {
  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const { user } = useAuth();

  const [sessionId, setSessionId] = useState(() => {
    if (location.state?.sessionId) return location.state.sessionId;
    try {
      const saved = sessionStorage.getItem("proctoring_session");
      if (saved) return JSON.parse(saved).sessionId;
    } catch {}
    return null;
  });
  const sessionTokenFromState =
    location.state?.sessionToken ||
    (() => {
      try {
        return sessionStorage.getItem("proctoring_session_token");
      } catch {
        return null;
      }
    })();
  const remainingMinutesFromState = location.state?.remainingMinutes;

  const [showFinishConfirm, setShowFinishConfirm] = useState(false);
  const [mediaWarning, setMediaWarning] = useState(null);
  const [autoSubmitCountdown, setAutoSubmitCountdown] = useState(null);
  const [violationBanner, setViolationBanner] = useState(null);
  const forcedExitHandledRef = useRef(false);
  const backNavBlockedToastAtRef = useRef(0);
  const sessionStartedRef = useRef(false);
  const autoSubmitHandledRef = useRef(false);
  const autoFinishAssessmentRef = useRef(null);

  useEffect(() => {
    return () => {
      releaseAllMediaStreams();
    };
  }, []);

  const { data: proctoringPolicy, isLoading: loadingProctoringPolicy } =
    useQuery({
      queryKey: ["assessment-proctoring-policy", assessmentId],
      queryFn: () => getAssessmentProctoringPolicy(assessmentId),
      enabled: !!assessmentId,
      refetchInterval: 3000,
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

  const aiProctoringEnabled = isAiProctoringEnabled(proctoringPolicy);

  const showToast = useCallback((key, message, level = "warning") => {
    const now = Date.now();
    const last =
      JSON.parse(sessionStorage.getItem("toast-last") || "{}")[key] || 0;
    if (now - last < 5000) return;
    sessionStorage.setItem("toast-last", JSON.stringify({ [key]: now }));
    level === "error" ? toast.error(message) : toast(message);
  }, []);

  const showBanner = useCallback((message, level = "warning") => {
    setViolationBanner((prev) => ({ message, level, time: Date.now() }));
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
    [showToast],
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
    status: proctoringStatus,
    sessionToken,
    streamHealth,
    webcamReady,
    screenReady,
    monitoringReady,
    secureContext,
    mediaSupport = { webcam: false, screen: false },
    mediaErrors = {},
    attachVideoRef: proctoringVideoRef,
    canvasRef: proctoringCanvasRef,
    startExamSession,
    remainingMinutes: hookRemainingMinutes,
    endSession: endProctoringSession,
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
      const reason = String(
        payload?.rejectionReason || payload?.reason || "",
      ).toUpperCase();
      if (forcedExitHandledRef.current) return;
      if (!["TERMINATED", "INVALIDATED", "REJECTED"].includes(status)) return;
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
      toast.error(
        autoSubmit
          ? "Session interrupted. Auto-submitted."
          : payload?.rejectionReason || "Session ended by faculty.",
      );
      endProctoringSession();
      navigate(
        autoSubmit
          ? `/student/assessment/${assessmentId}/result`
          : "/student/assessments",
        { replace: true },
      );
    },
  });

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
    if (!sessionStartedRef.current) return;
    const handler = () => {
      document.fullscreenElement
        ? setMediaWarning((p) => (p?.type === "fullscreen" ? null : p))
        : setMediaWarning({
            type: "fullscreen",
            message: "Stay in fullscreen mode.",
          });
    };
    document.addEventListener("fullscreenchange", handler);
    return () => document.removeEventListener("fullscreenchange", handler);
  }, []);

  const secureExam = useSecureExam({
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
    if (!sessionId) {
      toast("Session not found. Restart setup.");
      navigate(`/student/assessment/${assessmentId}/proctoring`, {
        replace: true,
      });
      return;
    }
    if (completedResult?.resultId) {
      toast("This assessment is already completed. Opening the result.");
      navigate(`/student/assessment/${assessmentId}/result`, { replace: true });
      return;
    }
    if (sessionStartedRef.current) return;
    sessionStartedRef.current = true;
    startExamSession();
  }, [
    assessmentId,
    completedResult?.resultId,
    loadingProctoringPolicy,
    navigate,
    sessionId,
    startExamSession,
  ]);

  const [activeQuestionIdx, setActiveQuestionIdx] = useState(0);
  const [maxReachedQuestionIdx, setMaxReachedQuestionIdx] = useState(0);
  const [codeMap, setCodeMap] = useState({});
  const [langMap, setLangMap] = useState({});
  const [testResults, setTestResults] = useState({});
  const [submittedQuestions, setSubmittedQuestions] = useState(new Set());
  const [leftWidth, setLeftWidth] = useState(40);
  const [outputHeight] = useState(30);

  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ["assessment", assessmentId],
    queryFn: () => getAssessment(assessmentId),
    enabled: !!assessmentId,
  });

  const { data: questions = [], isLoading: loadingQuestions } = useQuery({
    queryKey: ["my-assessment-questions", assessmentId, user?.userId],
    queryFn: async () => {
      const fetched = await getMyAssessmentQuestions(
        assessmentId,
        user?.userId,
      );
      if (Array.isArray(fetched)) {
        setCodeMap((prev) => {
          const next = { ...prev };
          fetched.forEach((q) => {
            if (!next[q.questionId])
              next[q.questionId] =
                q.starterCode || DEFAULT_STARTER_CODE.java || "";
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
    enabled: !!assessmentId && !!user?.userId,
  });

  const currentQuestion = questions[activeQuestionIdx];
  const currentQuestionId = currentQuestion?.questionId;
  const oneQuestionMode = !!proctoringPolicy?.oneQuestionAtATimeMode;
  const noBackNavigation = !!proctoringPolicy?.noBackNavigationEnabled;

  useEffect(() => {
    if (!noBackNavigation) return;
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
        toast.error("Back navigation disabled.");
      }
    };
    window.addEventListener("popstate", onPop);
    return () => window.removeEventListener("popstate", onPop);
  }, [noBackNavigation]);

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

  const navigateQuestion = useCallback(
    (targetIdx) => {
      if (!canNavigateToQuestion(targetIdx)) {
        toast.error("Navigation restricted.");
        return;
      }
      setMaxReachedQuestionIdx((p) => Math.max(p, targetIdx));
      setActiveQuestionIdx(targetIdx);
    },
    [canNavigateToQuestion],
  );

  const runMutation = useMutation({
    mutationFn: (data) => runAssessmentCode(data),
    onSuccess: (r) => {
      setTestResults((p) => ({ ...p, [currentQuestionId]: r }));
      toast.success("Code executed");
    },
    onError: (e) =>
      toast.error(e.response?.data?.message || "Execution failed"),
  });

  const submitMutation = useMutation({
    mutationFn: (data) => submitAssessmentCode(data),
    onSuccess: (r) => {
      setTestResults((p) => ({ ...p, [currentQuestionId]: r }));
      setSubmittedQuestions((p) => new Set([...p, currentQuestionId]));
      toast.success("Submitted!");
    },
    onError: (e) =>
      toast.error(e.response?.data?.message || "Submission failed"),
  });

  const finishMutation = useMutation({
    mutationFn: () => finishAssessment(assessmentId, user.userId),
    onSuccess: () => {
      endProctoringSession();
      toast.success("Assessment completed!");
      navigate(`/student/assessment/${assessmentId}/result`);
    },
    onError: (e) =>
      toast.error(e.response?.data?.message || "Failed to finish"),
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
    if (!currentQuestionId || !codeMap[currentQuestionId]?.trim()) {
      toast.error("Write code first");
      return;
    }
    runMutation.mutate({
      assessmentId: Number(assessmentId),
      questionId: currentQuestionId,
      userId: user.userId,
      sourceCode: codeMap[currentQuestionId],
      language: langMap[currentQuestionId]?.id || "java",
    });
  };

  const handleSubmit = () => {
    if (!currentQuestionId || !codeMap[currentQuestionId]?.trim()) {
      toast.error("Write code first");
      return;
    }
    submitMutation.mutate({
      assessmentId: Number(assessmentId),
      questionId: currentQuestionId,
      userId: user.userId,
      sourceCode: codeMap[currentQuestionId],
      language: langMap[currentQuestionId]?.id || "java",
    });
  };

  const handleFinish = () => {
    if (submittedQuestions.size === 0) {
      toast.error("Submit at least one question first.");
      return;
    }
    setShowFinishConfirm(true);
  };

  const handleLowTime = () => {
    toast("5 minutes remaining. Your assessment will auto-submit when the timer reaches zero.");
  };

  const handleCriticalTime = () => {
    toast.error("1 minute remaining! Your assessment will auto-submit automatically.");
  };

  const handleTimeUp = () => {
    if (autoSubmitHandledRef.current || finishMutation.isPending) return;
    autoSubmitHandledRef.current = true;
    setAutoSubmitCountdown(30);
    toast.error("Time is up! Your assessment will be auto-submitted in 30 seconds...");
  };

  useEffect(() => {
    if (autoSubmitCountdown == null) return;
    if (autoSubmitCountdown <= 0) {
      setAutoSubmitCountdown(null);
      finishMutation.mutate();
      return;
    }
    const t = setTimeout(() => setAutoSubmitCountdown((c) => c - 1), 1000);
    return () => clearTimeout(t);
  }, [autoSubmitCountdown, finishMutation]);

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

  if (loadingAssessment || loadingQuestions) {
    return (
      <div className="h-screen bg-[#1e1e1e] flex items-center justify-center">
        <LoadingSpinner
          message="Preparing assessment..."
          icon={Shield}
          className="text-gray-300"
        />
      </div>
    );
  }

  const currentLang = langMap[currentQuestionId] || POPULAR_LANGUAGES[0];
  const currentCode = codeMap[currentQuestionId] || "";
  const currentResult = testResults[currentQuestionId];
  const isRunning = runMutation.isPending || submitMutation.isPending;

  return (
    <div className="h-screen flex flex-col bg-[#1e1e1e] overflow-hidden select-none">
      <video
        ref={proctoringVideoRef}
        autoPlay
        playsInline
        muted
        className="absolute top-0 left-0 w-px h-px opacity-0 pointer-events-none"
      />
      <canvas ref={proctoringCanvasRef} className="hidden" />

      {mediaWarning && (
        <div className="shrink-0 bg-gradient-to-r from-amber-500/20 via-amber-500/10 to-transparent border-b border-amber-500/30 px-4 py-2 flex items-center gap-3">
          <AlertTriangle className="h-4 w-4 text-amber-400 shrink-0" />
          <p className="text-xs text-amber-200 flex-1">
            {mediaWarning.message}
          </p>
          {mediaWarning.type === "camera" && (
            <button
              onClick={restoreCamera}
              className="inline-flex items-center gap-1 text-xs font-medium text-amber-300 hover:text-amber-200 bg-amber-500/10 hover:bg-amber-500/20 px-2.5 py-1 rounded-md"
            >
              <RefreshCw className="h-3 w-3" /> Reconnect Camera
            </button>
          )}
          {mediaWarning.type === "screen" && (
            <button
              onClick={restoreScreenShare}
              className="inline-flex items-center gap-1 text-xs font-medium text-amber-300 hover:text-amber-200 bg-amber-500/10 hover:bg-amber-500/20 px-2.5 py-1 rounded-md"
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
              className="inline-flex items-center gap-1 text-xs font-medium text-amber-300 hover:text-amber-200 bg-amber-500/10 hover:bg-amber-500/20 px-2.5 py-1 rounded-md"
            >
              <Maximize2 className="h-3 w-3" /> Re-enter Fullscreen
            </button>
          )}
        </div>
      )}

      <header className="flex items-center justify-between px-4 py-2 bg-[#252526] border-b border-gray-700 shrink-0">
        <div className="flex items-center gap-4">
          <div className="flex items-center gap-2">
            <Shield className="h-5 w-5 text-amber-400" />
            <span className="text-sm font-semibold text-white">
              {assessment?.title || "Secure Assessment"}
            </span>
            <span
              className={`text-[10px] px-2 py-1 rounded border ${aiProctoringEnabled ? "text-emerald-300 border-emerald-500/40 bg-emerald-500/10" : "text-sky-300 border-sky-500/40 bg-sky-500/10"}`}
            >
              {aiProctoringEnabled
                ? "AI Proctoring Enabled"
                : "Basic Proctoring"}
            </span>
          </div>
          <div className="flex items-center gap-1 ml-4">
            {questions.map((q, idx) => (
              <button
                key={q.questionId}
                onClick={() => navigateQuestion(idx)}
                disabled={oneQuestionMode || !canNavigateToQuestion(idx)}
                className={`px-3 py-1 text-xs font-medium rounded-md transition-colors ${
                  idx === activeQuestionIdx
                    ? "bg-blue-600 text-white"
                    : submittedQuestions.has(q.questionId)
                      ? "bg-green-600/20 text-green-400"
                      : "bg-gray-700 text-gray-400"
                } disabled:opacity-50`}
              >
                Q{idx + 1} {submittedQuestions.has(q.questionId) && "✓"}
              </button>
            ))}
          </div>
        </div>
        <div className="flex items-center gap-3">
          {streamHealth !== "HEALTHY" && (
            <span className="text-xs text-amber-300 flex items-center gap-1">
              <AlertTriangle className="h-3.5 w-3.5" /> Connection lost
            </span>
          )}
          <ExamTimer
            durationMinutes={
              remainingMinutesFromState ??
              hookRemainingMinutes ??
              assessment?.durationMinutes ??
              60
            }
            onTimeUp={handleTimeUp}
            onLowTime={handleLowTime}
            onCriticalTime={handleCriticalTime}
          />
          <button
            onClick={handleFinish}
            disabled={finishMutation.isPending}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold bg-red-600 hover:bg-red-700 text-white rounded-lg"
          >
            <LogOut className="h-3.5 w-3.5" /> Finish
          </button>
        </div>
      </header>

      {autoSubmitCountdown != null && (
        <div className="bg-red-600/25 border-b border-red-500 px-4 py-2.5 flex items-center justify-center gap-2 animate-pulse">
          <AlertTriangle className="h-4 w-4 text-red-400" />
          <span className="text-sm font-semibold text-red-300">
            Time is up! Auto-submitting your assessment in {autoSubmitCountdown}{" "}
            second{autoSubmitCountdown === 1 ? "" : "s"}...
          </span>
        </div>
      )}

      {violationBanner && (
        <div
          className={`shrink-0 px-4 py-2 flex items-center justify-center gap-2 text-xs font-semibold ${violationBanner.level === "error" ? "bg-red-600/25 border-b border-red-500 text-red-300" : "bg-amber-500/20 border-b border-amber-500/30 text-amber-200"}`}
        >
          {violationBanner.level === "error" ? (
            <XCircle className="h-4 w-4 text-red-400" />
          ) : (
            <AlertTriangle className="h-4 w-4 text-amber-400" />
          )}
          {violationBanner.message}
        </div>
      )}

      <div className="flex-1 flex min-h-0">
        <div
          className="h-full overflow-hidden"
          style={{ width: `${leftWidth}%` }}
        >
          <div className="px-3 py-2 bg-[#252526] border-b border-gray-700 flex items-center justify-between">
            <span className="text-xs text-gray-300">
              Question {activeQuestionIdx + 1} of {questions.length}
            </span>
            <div className="flex items-center gap-2">
              <button
                onClick={() => navigateQuestion(activeQuestionIdx - 1)}
                disabled={activeQuestionIdx === 0 || noBackNavigation}
                className="inline-flex items-center gap-1 rounded bg-gray-700 px-2 py-1 text-[11px] text-gray-200 disabled:opacity-40"
              >
                <ChevronLeft className="h-3 w-3" /> Prev
              </button>
              <button
                onClick={() => navigateQuestion(activeQuestionIdx + 1)}
                disabled={
                  activeQuestionIdx >= questions.length - 1 ||
                  !canNavigateToQuestion(activeQuestionIdx + 1)
                }
                className="inline-flex items-center gap-1 rounded bg-gray-700 px-2 py-1 text-[11px] text-gray-200 disabled:opacity-40"
              >
                Next <ChevronRight className="h-3 w-3" />
              </button>
            </div>
          </div>
          <AssessmentQuestionPanel question={currentQuestion} />
        </div>

        <div
          className="w-1 cursor-col-resize shrink-0 bg-[#333] hover:bg-blue-500/50"
          onMouseDown={handleSplitDrag}
        />

        <div
          className="h-full flex flex-col min-w-0"
          style={{ width: `${100 - leftWidth}%` }}
        >
          <div className="flex items-center justify-between px-3 py-2 bg-[#252526] border-b border-gray-700 shrink-0">
            <div className="flex items-center gap-3">
              <Code2 className="h-4 w-4 text-gray-400" />
              <select
                value={currentLang.id}
                onChange={(e) => {
                  const lang = POPULAR_LANGUAGES.find(
                    (l) => l.id === e.target.value,
                  );
                  if (lang) {
                    setLangMap((p) => ({ ...p, [currentQuestionId]: lang }));
                    setCodeMap((p) => ({
                      ...p,
                      [currentQuestionId]:
                        DEFAULT_STARTER_CODE[lang.monacoId] || "",
                    }));
                  }
                }}
                className="bg-gray-700 border border-gray-600 rounded text-xs text-gray-300 px-2 py-1"
              >
                {POPULAR_LANGUAGES.map((l) => (
                  <option key={l.id} value={l.id}>
                    {l.name}
                  </option>
                ))}
              </select>
            </div>
            <div className="flex items-center gap-2">
              <button
                onClick={handleRun}
                disabled={isRunning}
                className="inline-flex items-center gap-1.5 px-3 py-1 text-xs font-medium bg-gray-600 hover:bg-gray-500 text-white rounded-md disabled:opacity-50"
              >
                <Play className="h-3 w-3" />{" "}
                {runMutation.isPending ? "Running..." : "Run"}
              </button>
              <button
                onClick={handleSubmit}
                disabled={isRunning}
                className="inline-flex items-center gap-1.5 px-3 py-1 text-xs font-medium bg-green-600 hover:bg-green-700 text-white rounded-md disabled:opacity-50"
              >
                <Send className="h-3 w-3" />{" "}
                {submitMutation.isPending ? "Submitting..." : "Submit"}
              </button>
            </div>
          </div>

          <div
            className="flex-1 min-h-0"
            style={{ height: `${100 - outputHeight}%` }}
          >
            <Editor
              language={currentLang.monacoId}
              theme="vs-dark"
              value={currentCode}
              onChange={(v) =>
                setCodeMap((p) => ({ ...p, [currentQuestionId]: v || "" }))
              }
              options={{
                minimap: { enabled: false },
                fontSize: 14,
                scrollBeyondLastLine: false,
                automaticLayout: true,
                tabSize: 4,
                wordWrap: "on",
              }}
            />
          </div>

          <div
            className="border-t border-gray-700 bg-[#1e1e1e] overflow-auto shrink-0"
            style={{ height: `${outputHeight}%` }}
          >
            <div className="px-4 py-2 bg-[#252526] border-b border-gray-700 sticky top-0">
              <span className="text-xs font-semibold text-gray-400 uppercase">
                Output
              </span>
            </div>
            <div className="p-4 text-sm font-mono">
              {isRunning && (
                <div className="flex items-center gap-2 text-blue-400">
                  <div className="w-3 h-3 border-2 border-blue-400 border-t-transparent rounded-full animate-spin" />{" "}
                  Running...
                </div>
              )}
              {!isRunning && currentResult && (
                <div className="space-y-3">
                  <div
                    className={`flex items-center gap-2 text-sm font-semibold ${
                      currentResult.status === "PASSED"
                        ? "text-green-400"
                        : currentResult.status === "PARTIAL"
                          ? "text-yellow-400"
                          : "text-red-400"
                    }`}
                  >
                    {currentResult.status === "PASSED"
                      ? "✓"
                      : currentResult.status === "PARTIAL"
                        ? "◐"
                        : "✗"}
                    {currentResult.passedTests}/{currentResult.totalTests}{" "}
                    passed
                    {currentResult.score != null &&
                      ` (${currentResult.score.toFixed(0)}%)`}
                  </div>
                  {currentResult.testResults
                    ?.filter((tr) => !tr.isHidden)
                    .map((tr, idx) => (
                      <div
                        key={tr.testCaseId || idx}
                        className={`border rounded-lg p-3 ${tr.passed ? "border-green-500/30 bg-green-500/5" : "border-red-500/30 bg-red-500/5"}`}
                      >
                        <div className="flex items-center justify-between mb-1">
                          <span className="text-xs text-gray-400">
                            Test Case {tr.testCaseOrder || idx + 1}
                          </span>
                          <span
                            className={`text-xs font-semibold ${tr.passed ? "text-green-400" : "text-red-400"}`}
                          >
                            {tr.passed ? "PASSED" : "FAILED"}
                          </span>
                        </div>
                        <div className="grid grid-cols-2 gap-2 mt-2">
                          <div>
                            <span className="text-[10px] text-gray-500 uppercase">
                              Expected
                            </span>
                            <pre className="text-xs text-gray-300 mt-0.5">
                              {tr.expectedOutput}
                            </pre>
                          </div>
                          <div>
                            <span className="text-[10px] text-gray-500 uppercase">
                              Actual
                            </span>
                            <pre
                              className={`text-xs mt-0.5 ${tr.passed ? "text-green-400" : "text-red-400"}`}
                            >
                              {tr.actualOutput || "(empty)"}
                            </pre>
                          </div>
                        </div>
                      </div>
                    ))}
                  {currentResult.testResults?.filter((tr) => tr.isHidden)
                    .length > 0 && (
                    <div className="border border-gray-700 bg-gray-800/40 rounded-lg p-3">
                      <p className="text-xs text-gray-400">
                        Hidden test cases evaluated during submission.
                      </p>
                    </div>
                  )}
                  {currentResult.error && (
                    <div className="border border-red-500/30 bg-red-500/5 rounded-lg p-3">
                      <span className="text-xs text-red-400 font-semibold">
                        Error
                      </span>
                      <pre className="text-xs text-red-300 mt-1 whitespace-pre-wrap">
                        {currentResult.error}
                      </pre>
                    </div>
                  )}
                </div>
              )}
              {!isRunning && !currentResult && (
                <p className="text-gray-500 italic text-xs">
                  Run code to test, or Submit to evaluate all test cases.
                </p>
              )}
            </div>
          </div>
        </div>
      </div>

      <ConfirmDialog
        isOpen={showFinishConfirm}
        onClose={() => setShowFinishConfirm(false)}
        onConfirm={() => {
          setShowFinishConfirm(false);
          finishMutation.mutate();
        }}
        title="Finish Assessment"
        message="Are you sure you want to finish? This cannot be undone."
        confirmLabel="Finish"
        variant="primary"
      />
    </div>
  );
}
