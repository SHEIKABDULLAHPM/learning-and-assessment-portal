import { useState, useCallback, useEffect, useRef } from "react";
import { useParams, useNavigate } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import {
  Camera,
  Monitor,
  Shield,
  Loader2,
  CheckCircle,
  XCircle,
  AlertTriangle,
  Mic,
  Wifi,
  WifiOff,
  RefreshCw,
  ChevronRight,
  Maximize2,
} from "lucide-react";
import {
  getAssessment,
  getAssessmentProctoringPolicy,
  getMyAssessmentAttendance,
} from "../../features/assessment/assessmentService";
import useProctoring from "../../hooks/useProctoring";
import { useAuth } from "../../hooks/useAuth";
import { isAiProctoringEnabled } from "../../features/proctoring/proctoringPolicy";
import { getMediaStreams } from "../../features/proctoring/mediaSessionManager";
import { startProctoringExam, getMyActiveSession } from "../../features/proctoring/proctoringService";
import DesktopOnlyGate from "../../components/common/DesktopOnlyGate";
import AssessmentTopHeader from "../../components/student/AssessmentTopHeader";
import toast from "react-hot-toast";

function StepIndicator({ steps, currentStep }) {
  return (
    <div className="flex items-center gap-2 mb-6">
      {steps.map((step, idx) => {
        const isDone = idx < currentStep;
        const isCurrent = idx === currentStep;
        return (
          <div key={step.key} className="flex items-center gap-2 flex-1">
            <div
              className={`flex items-center gap-2 ${isCurrent ? "text-indigo-600" : isDone ? "text-emerald-600" : "text-gray-400"}`}
            >
              <div
                className={`flex h-8 w-8 items-center justify-center rounded-full text-xs font-bold transition-all ${
                  isDone
                    ? "bg-emerald-100 text-emerald-700"
                    : isCurrent
                      ? "bg-indigo-100 text-indigo-700 ring-2 ring-indigo-300"
                      : "bg-gray-100 text-gray-500"
                }`}
              >
                {isDone ? <CheckCircle className="h-4 w-4" /> : idx + 1}
              </div>
              <span
                className={`text-xs font-medium hidden sm:inline ${isCurrent ? "text-indigo-700" : isDone ? "text-emerald-600" : "text-gray-400"}`}
              >
                {step.label}
              </span>
            </div>
            {idx < steps.length - 1 && (
              <div
                className={`flex-1 h-px mx-2 ${isDone ? "bg-emerald-300" : "bg-gray-200"}`}
              />
            )}
          </div>
        );
      })}
    </div>
  );
}

function CheckCard({
  icon,
  label,
  checked,
  loading,
  error,
  detail,
  onRetry,
}) {
  const Icon = icon;
  return (
    <div
      className={`rounded-xl border p-4 transition-all ${
        checked
          ? "border-emerald-200 bg-emerald-50"
          : error
            ? "border-red-200 bg-red-50"
            : loading
              ? "border-blue-200 bg-blue-50"
              : "border-gray-200 bg-white"
      }`}
    >
      <div className="flex items-start gap-3">
        <div
          className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-lg ${
            checked
              ? "bg-emerald-100 text-emerald-600"
              : error
                ? "bg-red-100 text-red-600"
                : loading
                  ? "bg-blue-100 text-blue-600"
                  : "bg-gray-100 text-gray-400"
          }`}
        >
          {loading ? (
            <Loader2 className="h-5 w-5 animate-spin" />
          ) : checked ? (
            <CheckCircle className="h-5 w-5" />
          ) : error ? (
            <XCircle className="h-5 w-5" />
          ) : (
            <Icon className="h-5 w-5" />
          )}
        </div>
        <div className="flex-1 min-w-0">
          <div className="flex items-center gap-2">
            <span
              className={`text-sm font-semibold ${checked ? "text-emerald-800" : error ? "text-red-800" : loading ? "text-blue-800" : "text-gray-700"}`}
            >
              {label}
            </span>
            {checked && (
              <span className="text-[10px] font-medium text-emerald-600 bg-emerald-100 px-1.5 py-0.5 rounded">
                PASS
              </span>
            )}
            {error && (
              <span className="text-[10px] font-medium text-red-600 bg-red-100 px-1.5 py-0.5 rounded">
                FAIL
              </span>
            )}
          </div>
          {detail && (
            <p
              className={`text-xs mt-0.5 ${error ? "text-red-600" : "text-gray-500"}`}
            >
              {detail}
            </p>
          )}
          {error && onRetry && (
            <button
              onClick={onRetry}
              className="mt-1.5 text-xs font-medium text-red-600 hover:text-red-700 inline-flex items-center gap-1"
            >
              <RefreshCw className="h-3 w-3" /> Retry
            </button>
          )}
        </div>
      </div>
    </div>
  );
}

function ViolationAlert({ violation }) {
  const severityColors = {
    LOW: "bg-yellow-50 border-yellow-200 text-yellow-800",
    MEDIUM: "bg-orange-50 border-orange-200 text-orange-800",
    HIGH: "bg-red-50 border-red-200 text-red-800",
    CRITICAL: "bg-red-100 border-red-300 text-red-900",
  };
  const color = severityColors[violation?.severity] || severityColors.MEDIUM;
  const detectedAt = violation?.detectedAt || violation?.timestamp;
  return (
    <div className={`rounded-lg border p-3 text-xs ${color}`}>
      <div className="flex items-center gap-2">
        <AlertTriangle className="h-3.5 w-3.5 shrink-0" />
        <span className="font-mono font-semibold">
          {violation?.violationType || "VIOLATION"}
        </span>
        {detectedAt && (
          <span className="ml-auto opacity-70">
            {new Date(detectedAt).toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit', timeZone: 'Asia/Kolkata' })}
          </span>
        )}
      </div>
      {violation?.details && (
        <p className="mt-1 opacity-80">{violation.details}</p>
      )}
    </div>
  );
}

function PermissionCheckCard({ title, checks }) {
  const allPassed = checks.every((c) => c.passed);
  return (
    <div
      className={`rounded-xl border p-4 ${allPassed ? "border-emerald-200 bg-emerald-50/50" : "border-gray-200 bg-white"}`}
    >
      <div className="flex items-center gap-2 mb-3">
        {allPassed ? (
          <CheckCircle className="h-4 w-4 text-emerald-600" />
        ) : (
          <Shield className="h-4 w-4 text-gray-400" />
        )}
        <span className="text-sm font-semibold text-gray-800">{title}</span>
        {allPassed && (
          <span className="text-[10px] font-medium text-emerald-600 ml-auto">
            All Checks Passed
          </span>
        )}
      </div>
      <div className="space-y-2">
        {checks.map((check, idx) => (
          <div key={idx} className="flex items-center gap-2 text-xs">
            {check.passed ? (
              <CheckCircle className="h-3.5 w-3.5 text-emerald-500 shrink-0" />
            ) : (
              <XCircle className="h-3.5 w-3.5 text-red-400 shrink-0" />
            )}
            <span className={check.passed ? "text-gray-700" : "text-red-600"}>
              {check.label}
            </span>
          </div>
        ))}
      </div>
    </div>
  );
}

const requestFullscreenApi = () => {
  const el = document.documentElement;
  const rfs =
    el.requestFullscreen ||
    el.webkitRequestFullscreen ||
    el.msRequestFullscreen;
  if (!rfs) return false;
  const maybePromise = rfs.call(el);
  if (maybePromise && typeof maybePromise.catch === "function") {
    maybePromise.catch(() => {});
  }
  return true;
};

export default function ProctoringSetupPage() {
  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();
  const [currentStep, setCurrentStep] = useState(0);
  const [warningMessage, setWarningMessage] = useState(null);
  const [pendingViolations, setPendingViolations] = useState([]);
  const [startAttempted, setStartAttempted] = useState(false);
  const [camPermission, setCamPermission] = useState(null);
  const [micPermission, setMicPermission] = useState(null);
  const [micReady, setMicReady] = useState(false);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [browserInfo, setBrowserInfo] = useState({});
  const [fullscreenRequested, setFullscreenRequested] = useState(false);
  const [startingExam, setStartingExam] = useState(false);
  const [autoLaunchSeconds, setAutoLaunchSeconds] = useState(null);
  const autoLaunchTriggeredRef = useRef(false);
  const navigatedToExamRef = useRef(false);
  const startInFlight = useRef(false);
  const micCheckIntervalRef = useRef(null);

  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ["assessment", assessmentId],
    queryFn: () => getAssessment(assessmentId),
    enabled: !!assessmentId,
  });

  const { data: proctoringPolicy, isLoading: loadingPolicy } = useQuery({
    queryKey: ["assessment-proctoring-policy", assessmentId],
    queryFn: () => getAssessmentProctoringPolicy(assessmentId),
    enabled: !!assessmentId,
  });

  const { data: attendance, isLoading: loadingAttendance, isError: attendanceError } = useQuery({
    queryKey: ['my-assessment-attendance', assessmentId],
    queryFn: () => getMyAssessmentAttendance(assessmentId),
    enabled: !!assessmentId,
    retry: false,
  });

  useEffect(() => {
    if (loadingAttendance) return;
    const isPresent = attendance?.canLaunch === true || attendance?.status === 'PRESENT';
    if (attendanceError || (attendance && !isPresent)) {
      toast.error("Instructor approval required before starting assessment.");
      const courseId = assessment?.courseId || assessment?.course?.courseId;
      navigate(courseId ? `/student/my-courses/${courseId}/learn` : '/student/my-courses', { replace: true });
    }
  }, [attendance, attendanceError, loadingAttendance, assessment, navigate]);

  const aiProctoringEnabled = isAiProctoringEnabled(proctoringPolicy);

  const handleViolation = useCallback((v) => {
    setPendingViolations((prev) => [v, ...prev].slice(0, 20));
  }, []);

  const handleWarning = useCallback((w) => {
    setWarningMessage(w.message);
  }, []);

  const handleStatusChange = useCallback(
    (data) => {
      // There is no instructor-approval step any more: the attendance roll call
      // already cleared the student to launch, and the exam is entered by the
      // explicit "Start Assessment" button once every setup check has passed.
      // So a non-terminal session status (APPROVED = setup complete, IN_PROGRESS)
      // must NOT navigate on its own — doing so would drop the student into the
      // exam before the remaining checks (identity, fullscreen) had run.
      if (data.status === "REJECTED") {
        toast.error("Your session was rejected by the instructor.");
      } else if (data.status === "TERMINATED") {
        toast.error("Your session was terminated.");
        navigate("/student/my-courses");
      }
    },
    [navigate],
  );

  const {
    session,
    status,
    webcamReady,
    screenReady,
    mediaErrors,
    setupError,
    secureContext,
    mediaSupport,
    startSession,
    attachVideoRef,
    canvasRef,
    identityVerification,
    streamHealth,
    retryIdentityVerification,
    captureAndVerifyIdentity,
    capturing,
    profilePhotoUrl,
    initScreenShare,
  } = useProctoring({
    assessmentId,
    studentId: user?.userId,
    enabled: !!assessmentId,
    policy: proctoringPolicy,
    onViolation: handleViolation,
    onWarning: handleWarning,
    onStatusChange: handleStatusChange,
  });

  useEffect(() => {
    // Camera/microphone permission checks are only relevant for AI-proctored
    // exams. Non-AI proctoring never uses the camera or microphone, so we do
    // not query (or gate on) those permissions here.
    if (aiProctoringEnabled && navigator?.permissions?.query) {
      navigator.permissions
        .query({ name: "camera" })
        .then((s) => setCamPermission(s.state))
        .catch(() => {});
      navigator.permissions
        .query({ name: "microphone" })
        .then((s) => setMicPermission(s.state))
        .catch(() => {});
    }
    setBrowserInfo({
      userAgent: navigator.userAgent,
      platform: navigator.platform,
      language: navigator.language,
      cookiesEnabled: navigator.cookieEnabled,
      doNotTrack: navigator.doNotTrack,
      hardwareConcurrency: navigator.hardwareConcurrency,
      deviceMemory: navigator.deviceMemory,
      maxTouchPoints: navigator.maxTouchPoints,
    });
  }, [aiProctoringEnabled]);

  useEffect(() => {
    const onFullscreenChange = () => {
      setIsFullscreen(!!document.fullscreenElement);
    };
    document.addEventListener("fullscreenchange", onFullscreenChange);
    return () =>
      document.removeEventListener("fullscreenchange", onFullscreenChange);
  }, []);

  // Automatic session recovery: if an exam is already running, redirect straight to the exam
  useEffect(() => {
    let cancelled = false;
    if (!assessmentId) return;

    (async () => {
      try {
        const active = await getMyActiveSession(assessmentId);
        if (cancelled || !active || !active.sessionId) return;

        const sessionState = String(active.status || "").toUpperCase();
        if (sessionState === "IN_PROGRESS" || sessionState === "INTERRUPTED" || sessionState === "RECONNECTED") {
          toast.success("Resuming your active assessment session...");
          navigate(`/student/assessment/${assessmentId}/exam`, {
            replace: true,
            state: {
              sessionId: active.sessionId,
              sessionToken: active.sessionToken ?? null,
              remainingMinutes: active.remainingMinutes,
              deadlineEpochMs: active.deadlineEpochMs ?? null,
            },
          });
        }
      } catch {
        // Fall back to normal setup flow
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [assessmentId, navigate]);

  // Check for mic in the webcam stream
  useEffect(() => {
    if (!webcamReady) {
      setMicReady(false);
      return;
    }
    const checkMic = () => {
      const streams = getMediaStreams();
      const hasAudio = streams.webcam
        ?.getAudioTracks?.()
        ?.some((t) => t.readyState === "live");
      if (hasAudio) {
        setMicReady(true);
        if (micCheckIntervalRef.current) {
          clearInterval(micCheckIntervalRef.current);
          micCheckIntervalRef.current = null;
        }
      }
    };
    // Check immediately
    checkMic();
    // Also poll briefly in case stream is still being established
    if (!micCheckIntervalRef.current) {
      micCheckIntervalRef.current = setInterval(checkMic, 500);
      setTimeout(() => {
        if (micCheckIntervalRef.current) {
          clearInterval(micCheckIntervalRef.current);
          micCheckIntervalRef.current = null;
        }
      }, 5000);
    }
    return () => {
      if (micCheckIntervalRef.current) {
        clearInterval(micCheckIntervalRef.current);
        micCheckIntervalRef.current = null;
      }
    };
  }, [webcamReady]);

  const stepKeys = [];
  stepKeys.push("permissions");

  // Camera step: show for AI mode always; for non-AI when the instructor
  // enabled webcam monitoring (streamed to the live monitor) or explicitly
  // made the webcam optional. The step stays skippable for non-AI exams.
  const showCameraStep =
    aiProctoringEnabled ||
    proctoringPolicy?.webcamMonitoring === true ||
    proctoringPolicy?.optionalWebcamRequired === true;
  if (showCameraStep) {
    stepKeys.push("camera");
  }

  // Screen step: show for AI mode always; for non-AI only when the instructor
  // enabled screen sharing (required) or screen monitoring (optional).
  const showScreenStep =
    aiProctoringEnabled ||
    proctoringPolicy?.screenSharingRequired === true ||
    proctoringPolicy?.screenMonitoring === true ||
    proctoringPolicy?.optionalScreenSharingRequired === true;
  if (showScreenStep) {
    stepKeys.push("screen");
  }

  // Fullscreen step: only if instructor enabled fullscreen requirement
  if (proctoringPolicy?.fullscreenRequired !== false) {
    stepKeys.push("fullscreen");
  }

  // Identity step: only for AI-proctored when identity verification is enabled
  if (aiProctoringEnabled && proctoringPolicy?.identityVerification !== false) {
    stepKeys.push("identity");
  }
  stepKeys.push("ready");

  const stepLabels = {
    permissions: "Permissions",
    camera: "Camera & Mic",
    screen: "Screen Share",
    fullscreen: "Fullscreen",
    identity: "Identity Check",
    ready: "Ready",
  };
  const steps = stepKeys.map((key) => ({ key, label: stepLabels[key] }));
  const findStepIndex = useCallback((key) => steps.findIndex((s) => s.key === key), [steps]);
  const isReadyStep = currentStep === steps.length - 1;

  const preAssessmentChecks = {
    secureContext: { passed: secureContext, label: "HTTPS / Secure Context" },
    cameraApi: { passed: !aiProctoringEnabled || mediaSupport.webcam, label: "Camera API available" },
    screenApi: {
      passed: mediaSupport.screen,
      label: "Screen Share API available",
    },
    cookiesEnabled: {
      passed: browserInfo.cookiesEnabled !== false,
      label: "Cookies enabled",
    },
    webcamPermission: {
      passed: !aiProctoringEnabled || camPermission !== "denied",
      label: "Camera permission granted",
    },
    micPermission: {
      passed: !aiProctoringEnabled || micPermission !== "denied",
      label: "Microphone permission granted",
    },
  };

  const allPreChecksPassed = Object.values(preAssessmentChecks).every(
    (c) => c.passed,
  );

  const handleStartSetup = async () => {
    if (startInFlight.current) return false;
    startInFlight.current = true;
    setStartAttempted(true);
    try {
      return await startSession();
    } finally {
      startInFlight.current = false;
    }
  };

  // Step advancement using dynamic step index resolution
  const getNextStepKey = (currentKey) => {
    const currentIdx = steps.findIndex((s) => s.key === currentKey);
    const nextIdx = currentIdx + 1;
    return nextIdx < steps.length ? steps[nextIdx].key : null;
  };

  const advanceToStep = (currentKey) => {
    const nextKey = getNextStepKey(currentKey);
    if (nextKey) {
      setCurrentStep(steps.findIndex((s) => s.key === nextKey));
    }
  };

  // Camera & Mic
  const handleCameraMicDone = () => {
    advanceToStep("camera");
  };

  // Screen Share
  const handleScreenDone = () => {
    advanceToStep("screen");
  };

  const handleShareScreen = async () => {
    if (startInFlight.current) return;
    startInFlight.current = true;
    setStartAttempted(true);
    try {
      const ok = await initScreenShare();
      if (!ok) {
        toast.error(
          mediaErrors?.screen?.message ||
            "Screen share could not be started. Please allow permission and retry.",
        );
      }
    } catch {
      toast.error("Screen share could not be started. Please retry.");
    } finally {
      startInFlight.current = false;
    }
  };

  // Fullscreen step
  const handleFullscreenDone = () => {
    advanceToStep("fullscreen");
  };

  const handleRequestFullscreen = () => {
    setFullscreenRequested(true);
    requestFullscreenApi();
    // If fullscreen doesn't happen within 3s, allow proceeding anyway
    setTimeout(() => {
      if (!document.fullscreenElement) {
        toast(
          "Fullscreen could not be activated automatically. You will be prompted again during the exam.",
        );
      }
    }, 3000);
  };

  // Step 5 (AI) / Step 4 (non-AI): Ready - Start Assessment
  const handleStartAssessment = useCallback(async () => {
    if (startingExam) return;
    setStartingExam(true);
    try {
      if (aiProctoringEnabled && identityVerification.verified !== true) {
        toast.error("Please complete identity verification first.");
        setCurrentStep(findStepIndex("identity"));
        setStartingExam(false);
        return;
      }

      // Both AI and non-AI sessions follow the SAME path: the attendance roll
      // call already cleared the student at startSession (attendance PRESENT
      // is the only gate), so there is no instructor approval to wait for.
      // Launching is the same call for both: mint the session token and enter
      // the exam.
      let sid = session?.sessionId;
      if (!sid) {
        try {
          const active = await getMyActiveSession(assessmentId);
          if (active?.sessionId) sid = active.sessionId;
        } catch { /* ignore */ }
      }
      if (!sid) {
        toast.error("Session not created. Please retry setup.");
        setStartingExam(false);
        return;
      }

      const data = await startProctoringExam(sid);
      const sessionToken = data.sessionToken;

      // `start-exam` is the ONLY call that mints the session token, so it has to
      // be persisted here: the exam page reads it back after a reload, and
      // AuthProvider suppresses the 60-minute inactivity sign-out while that key
      // exists. Without this a reloaded exam re-minted a token (extra state
      // transition) and a long exam could be signed out mid-paper.
      try {
        sessionStorage.setItem(
          "proctoring_session",
          JSON.stringify({
            sessionId: sid,
            assessmentId,
            sessionToken: sessionToken ?? null,
            remainingMinutes: data.remainingMinutes ?? null,
            deadlineEpochMs: data.deadlineEpochMs ?? null,
          }),
        );
        if (sessionToken) {
          sessionStorage.setItem("proctoring_session_token", sessionToken);
        }
      } catch { /* storage unavailable — non-fatal */ }

      toast.success("All checks passed! Starting assessment...");
      navigatedToExamRef.current = true;
      navigate(`/student/assessment/${assessmentId}/exam`, {
        state: {
          sessionId: sid,
          sessionToken,
          remainingMinutes: data.remainingMinutes,
          // Absolute server deadline: the exam page ticks from this anchor so
          // the countdown starts exactly when the server started the clock.
          deadlineEpochMs: data.deadlineEpochMs ?? null,
        },
        replace: true,
      });
    } catch (err) {
      toast.error(
        err?.response?.data?.message ||
          err?.message ||
          "Failed to start assessment",
      );
      setStartingExam(false);
    }
  }, [startingExam, aiProctoringEnabled, identityVerification.verified, findStepIndex, session?.sessionId, assessmentId, navigate]);

  // Auto-advance from identity verification to ready step upon successful verification
  useEffect(() => {
    if (identityVerification.verified === true && steps[currentStep]?.key === "identity") {
      const timer = setTimeout(() => {
        const readyIdx = steps.findIndex((s) => s.key === "ready");
        if (readyIdx >= 0) setCurrentStep(readyIdx);
      }, 1200);
      return () => clearTimeout(timer);
    }
  }, [identityVerification.verified, currentStep, steps]);

  // Auto-launch assessment when all checks pass on the Ready step
  useEffect(() => {
    if (!isReadyStep) {
      setAutoLaunchSeconds(null);
      autoLaunchTriggeredRef.current = false;
      return;
    }
    if (startingExam || navigatedToExamRef.current || autoLaunchTriggeredRef.current) return;
    if (aiProctoringEnabled && identityVerification.verified !== true) return;
    if (!session?.sessionId) return;

    if (autoLaunchSeconds === null) {
      setAutoLaunchSeconds(3);
      return;
    }

    if (autoLaunchSeconds === 0) {
      autoLaunchTriggeredRef.current = true;
      handleStartAssessment();
      return;
    }

    const t = setTimeout(() => {
      setAutoLaunchSeconds((s) => (s > 0 ? s - 1 : 0));
    }, 1000);
    return () => clearTimeout(t);
  }, [isReadyStep, autoLaunchSeconds, startingExam, session?.sessionId, aiProctoringEnabled, identityVerification.verified, handleStartAssessment]);

  const statusMessage = {
    IDLE: 'Setup is ready. Click "Begin Setup" below.',
    STARTING: "Initializing webcam and session...",
    WEBCAM_DENIED:
      "Webcam access was denied. Please allow camera permissions and try again.",
    MEDIA_SETUP_REQUIRED:
      "Screen sharing is required for proctored exams. Please allow permissions and retry.",
    IDENTITY_CHECK_FAILED:
      "Identity verification failed. Ensure good lighting, center your face, and retry.",
    APPROVED: "All checks passed. You are cleared to start the assessment.",
    TERMINATED: "Your session was terminated.",
    ERROR: "Setup failed. Please check the details below and retry.",
  };

  if (loadingAssessment || loadingPolicy) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-gradient-to-br from-slate-50 to-indigo-50">
        <div className="text-center">
          <Loader2 className="h-10 w-10 animate-spin text-indigo-500 mx-auto" />
          <p className="mt-3 text-sm text-gray-500">
            Loading assessment details...
          </p>
        </div>
      </div>
    );
  }

  const showNonAi = !aiProctoringEnabled;

  // Determine if current step requirements are met
  const isCameraRequired = aiProctoringEnabled;
  const isScreenRequired =
    aiProctoringEnabled ||
    (!aiProctoringEnabled && proctoringPolicy?.screenSharingRequired === true);
  const isMicRequired = aiProctoringEnabled && proctoringPolicy?.microphoneRequired === true;

  const stepRequirementsMet = () => {
    const stepKey = steps[currentStep]?.key;
    switch (stepKey) {
      case "permissions":
        return true;
      case "camera": {
        if (isCameraRequired) return webcamReady && (!isMicRequired || micReady);
        return true; // optional or not required — can skip
      }
      case "screen": {
        if (isScreenRequired) return screenReady;
        return true; // optional or not required — can skip
      }
      case "fullscreen":
        return isFullscreen || fullscreenRequested;
      case "identity":
        return identityVerification.verified === true;
      case "ready":
        return true;
      default:
        return false;
    }
  };

  const canProceed = stepRequirementsMet();

  const handleNextStep = () => {
    const stepKey = steps[currentStep]?.key;
    switch (stepKey) {
      case "permissions":
        if (!startAttempted) {
          handleStartSetup()
            .then((ok) => {
              if (!ok) return;
              const nextIdx =
                findStepIndex("camera") >= 0
                  ? findStepIndex("camera")
                  : findStepIndex("screen");
              setTimeout(() => setCurrentStep(Math.max(1, nextIdx)), 500);
            })
            .catch((err) =>
              console.error(
                "[ProctoringSetupPage] handleStartSetup failed",
                err,
              ),
            );
          return;
        }
        advanceToStep("permissions");
        break;
      case "camera":
        handleCameraMicDone();
        break;
      case "screen":
        handleScreenDone();
        break;
      case "fullscreen":
        handleFullscreenDone();
        break;
      case "identity":
        setCurrentStep(findStepIndex("ready"));
        break;
      default:
        break;
    }
  };

  const renderStepContent = () => {
    const stepKey = steps[currentStep]?.key;

    switch (stepKey) {
      case "permissions":
        return (
          <div className="space-y-5">
            <h2 className="text-base font-semibold text-gray-800">
              Pre-Assessment System Checks
            </h2>
            <div className="grid gap-3 sm:grid-cols-2">
              <CheckCard
                icon={Shield}
                label="Secure Context (HTTPS)"
                checked={secureContext}
                detail={
                  secureContext
                    ? "Connection is secure"
                    : "Camera/screen require HTTPS"
                }
              />
              {aiProctoringEnabled && (
                <CheckCard
                  icon={Camera}
                  label="Camera API Available"
                  checked={mediaSupport.webcam}
                  detail={
                    mediaSupport.webcam
                      ? "getUserMedia supported"
                      : "Browser not supported"
                  }
                />
              )}
              <CheckCard
                icon={Monitor}
                label="Screen Share API Available"
                checked={mediaSupport.screen}
                detail={
                  mediaSupport.screen
                    ? "getDisplayMedia supported"
                    : "Browser not supported"
                }
              />
              {aiProctoringEnabled && (
                <CheckCard
                  icon={Mic}
                  label="Microphone Available"
                  checked={micPermission !== "denied"}
                  detail={
                    micPermission === "denied"
                      ? "Microphone access denied"
                      : "Microphone available"
                  }
                />
              )}
              <CheckCard
                icon={Shield}
                label="Browser Permissions"
                checked={allPreChecksPassed}
                detail={
                  allPreChecksPassed
                    ? "All permissions granted"
                    : "Some permissions needed"
                }
              />
              <CheckCard
                icon={Monitor}
                label="Device Info Captured"
                checked={!!browserInfo.cookiesEnabled}
                detail={
                  browserInfo.userAgent
                    ? `${browserInfo.platform || "Unknown"} browser`
                    : "Checking..."
                }
              />
            </div>
            {!allPreChecksPassed && (
              <div className="rounded-lg bg-amber-50 border border-amber-200 p-4">
                <div className="flex items-start gap-2">
                  <AlertTriangle className="h-4 w-4 text-amber-600 mt-0.5 shrink-0" />
                  <p className="text-xs text-amber-800">
                    Some system requirements are not met. The assessment may
                    still work, but certain features might be unavailable. For
                    the best experience, use a modern browser (Chrome, Edge, or
                    Firefox) with HTTPS or localhost.
                  </p>
                </div>
              </div>
            )}
          </div>
        );

      case "camera":
        return (
          <div className="space-y-5">
            <h2 className="text-base font-semibold text-gray-800">
              Camera & Microphone Check
            </h2>
            <div className="rounded-xl bg-gray-900 aspect-video flex items-center justify-center overflow-hidden relative">
              {webcamReady ? (
                <>
                  <video
                    ref={attachVideoRef}
                    autoPlay
                    playsInline
                    muted
                    className="w-full h-full object-cover"
                    style={{ transform: 'scaleX(-1)' }}
                  />
                  <div className="absolute top-2 left-2 flex items-center gap-1.5 rounded-full bg-black/60 px-2.5 py-1 text-[10px] text-white">
                    <Camera className="h-3 w-3" /> Live Preview
                  </div>
                  <div className="absolute top-2 right-2 flex items-center gap-1.5 rounded-full bg-black/60 px-2.5 py-1 text-[10px] text-white">
                    {streamHealth === "HEALTHY" ? (
                      <Wifi className="h-3 w-3 text-green-400" />
                    ) : (
                      <WifiOff className="h-3 w-3 text-red-400" />
                    )}
                    {streamHealth === "HEALTHY" ? "Connected" : "Disconnected"}
                  </div>
                </>
              ) : (
                <div className="text-center text-gray-400">
                  <Camera className="mx-auto h-14 w-14 mb-2 opacity-50" />
                  <p className="text-sm">Camera preview will appear here</p>
                  <p className="text-xs text-gray-500 mt-1">
                    Once you begin setup
                  </p>
                </div>
              )}
              <canvas ref={canvasRef} className="hidden" />
            </div>

            <div className="grid gap-3 sm:grid-cols-2">
              <CheckCard
                icon={Camera}
                label="Webcam"
                checked={webcamReady}
                loading={status === "STARTING"}
                error={!webcamReady && status === "WEBCAM_DENIED"}
                detail={
                  webcamReady
                    ? "Camera is active"
                    : mediaErrors?.webcam?.message || "Not started"
                }
                onRetry={handleStartSetup}
              />
              <CheckCard
                icon={Mic}
                label="Microphone"
                checked={micReady}
                detail={
                  micReady
                    ? "Microphone is active"
                    : mediaErrors?.webcam?.message || "Checking..."
                }
              />
            </div>

            {webcamReady && !micReady && isMicRequired && (
              <div className="rounded-lg bg-red-50 border border-red-200 p-3 text-xs text-red-700">
                <AlertTriangle className="h-3.5 w-3.5 inline mr-1" />
                Microphone access is required for this exam. Please allow microphone permissions and refresh the page.
              </div>
            )}
            {webcamReady && !micReady && !isMicRequired && (
              <div className="rounded-lg bg-amber-50 border border-amber-200 p-3 text-xs text-amber-700">
                <AlertTriangle className="h-3.5 w-3.5 inline mr-1" />
                Microphone access was not granted or unavailable. Audio
                monitoring will be disabled, but the assessment can still
                proceed.
              </div>
            )}

            {!startAttempted && (
              <div className="flex justify-end">
                <button
                  onClick={handleStartSetup}
                  disabled={startInFlight.current}
                  className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 disabled:opacity-50 transition"
                >
                  {startInFlight.current ? (
                    <Loader2 className="h-4 w-4 animate-spin" />
                  ) : (
                    <Camera className="h-4 w-4" />
                  )}
                  Start Camera
                </button>
              </div>
            )}
          </div>
        );

      case "screen":
        return (
          <div className="space-y-5">
            <h2 className="text-base font-semibold text-gray-800">
              Screen Sharing
            </h2>
            <div className="rounded-lg bg-gray-50 border border-gray-200 p-6 text-center">
              <Monitor className="mx-auto h-16 w-16 text-gray-300 mb-3" />
              <p className="text-sm text-gray-600 mb-1">
                {isScreenRequired
                  ? "Screen sharing is required to monitor your assessment activity."
                  : "Screen sharing helps the instructor monitor your assessment activity."}
              </p>
              <p className="text-xs text-gray-500">
                You will be prompted to choose which screen or window to share.
              </p>
            </div>

            <CheckCard
              icon={Monitor}
              label="Screen Sharing"
              checked={screenReady}
              loading={status === "STARTING"}
              error={!screenReady && status === "MEDIA_SETUP_REQUIRED"}
              detail={
                screenReady
                  ? "Screen is being shared"
                  : mediaErrors?.screen?.message || "Not started"
              }
              onRetry={handleShareScreen}
            />

            {!screenReady && startAttempted && (
              <div className="flex justify-end">
                <button
                  onClick={handleShareScreen}
                  disabled={startInFlight.current}
                  className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 disabled:opacity-50 transition"
                >
                  {startInFlight.current ? (
                    <Loader2 className="h-4 w-4 animate-spin" />
                  ) : (
                    <Monitor className="h-4 w-4" />
                  )}
                  Share Screen
                </button>
              </div>
            )}
          </div>
        );

      case "fullscreen":
        return (
          <div className="space-y-5">
            <h2 className="text-base font-semibold text-gray-800">
              Fullscreen Mode
            </h2>
            <div className="rounded-lg bg-gray-50 border border-gray-200 p-6 text-center">
              <Maximize2 className="mx-auto h-16 w-16 text-gray-300 mb-3" />
              <p className="text-sm text-gray-600 mb-1">
                The assessment requires fullscreen mode to prevent distractions.
              </p>
              <p className="text-xs text-gray-500">
                Click the button below to enter fullscreen. We'll verify it's
                active before proceeding.
              </p>
            </div>

            {isFullscreen ? (
              <CheckCard
                icon={Maximize2}
                label="Fullscreen"
                checked={true}
                detail="Fullscreen is active"
              />
            ) : (
              <div className="flex justify-center">
                <button
                  onClick={handleRequestFullscreen}
                  className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 transition"
                >
                  <Maximize2 className="h-4 w-4" />
                  {fullscreenRequested
                    ? "Retry Fullscreen"
                    : "Enter Fullscreen"}
                </button>
              </div>
            )}

            {fullscreenRequested && !isFullscreen && (
              <div className="rounded-lg bg-amber-50 border border-amber-200 p-3 text-xs text-amber-700">
                <AlertTriangle className="h-3.5 w-3.5 inline mr-1" />
                Fullscreen could not be activated. You can proceed, but
                fullscreen will be enforced during the exam.
              </div>
            )}
          </div>
        );

      case "identity":
        return (
          <div className="space-y-5">
            <div className="flex items-center gap-3">
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-indigo-100 text-indigo-600">
                <Shield className="h-5 w-5" />
              </div>
              <div>
                <h2 className="text-base font-semibold text-gray-800">
                  Identity Verification
                </h2>
                <p className="text-xs text-gray-500">
                  We'll match a live photo of your face against your profile
                  photo before you begin. Keep your face visible and well-lit.
                </p>
              </div>
            </div>

            {!profilePhotoUrl && identityVerification.verified !== true && (
              <div className="rounded-lg bg-amber-50 border border-amber-200 p-3 flex items-start gap-2">
                <AlertTriangle className="h-4 w-4 text-amber-600 mt-0.5 shrink-0" />
                <div className="text-xs text-amber-700">
                  <p className="font-semibold">
                    No profile photo found
                  </p>
                  <p>
                    A profile photo is required to verify your identity. Upload a
                    clear photo of your face in your profile before proceeding.
                  </p>
                </div>
              </div>
            )}

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              {/* Live webcam */}
              <div className="rounded-xl bg-gray-900 aspect-video flex items-center justify-center overflow-hidden relative">
                {webcamReady ? (
                  <>
                    <video
                      ref={attachVideoRef}
                      autoPlay
                      playsInline
                      muted
                      className="w-full h-full object-cover"
                      style={{ transform: 'scaleX(-1)' }}
                    />
                    <div className="absolute top-2 left-2 flex items-center gap-1.5 rounded-full bg-black/60 px-2.5 py-1 text-[10px] text-white">
                      <Camera className="h-3 w-3" /> You (live)
                    </div>
                    {/* Face positioning guide overlay */}
                    <div className="absolute inset-0 pointer-events-none flex items-center justify-center">
                      <div className="w-32 h-40 sm:w-44 sm:h-60 max-h-[85%] rounded-2xl border-2 border-dashed border-white/40 opacity-70" />
                    </div>
                    <div className="absolute bottom-2 left-2 right-2 flex items-center gap-2 bg-black/60 rounded-lg px-3 py-2 text-[10px] text-white">
                      <div className="flex items-center gap-1.5">
                        <div
                          className={`h-2 w-2 rounded-full ${identityVerification.verified === true ? "bg-emerald-400" : capturing ? "bg-amber-400 animate-pulse" : identityVerification.verified === false ? "bg-red-400" : "bg-gray-400"}`}
                        />
                        <span>
                          {identityVerification.verified === true
                            ? "Verified"
                            : capturing
                              ? "Verifying..."
                              : identityVerification.verified === false
                                ? "Failed"
                                : "Ready"}
                        </span>
                      </div>
                      <div className="text-white/60">•</div>
                      <span>Center face in the guide</span>
                    </div>
                  </>
                ) : (
                  <div className="text-center text-gray-400">
                    <Camera className="mx-auto h-14 w-14 mb-2 opacity-50" />
                    <p className="text-sm">Camera preview</p>
                  </div>
                )}
              </div>

              {/* Profile photo reference */}
              <div className="rounded-xl bg-gray-100 border border-gray-200 aspect-video flex items-center justify-center overflow-hidden relative">
                {profilePhotoUrl ? (
                  <>
                    <img
                      src={profilePhotoUrl}
                      alt="Profile"
                      className="w-full h-full object-cover"
                    />
                    <div className="absolute top-2 left-2 rounded-full bg-black/60 px-2.5 py-1 text-[10px] text-white">
                      Profile Photo
                    </div>
                    <div className="absolute bottom-2 right-2 rounded-full bg-black/60 px-2.5 py-1 text-[10px] text-white/90">
                      Reference for face matching
                    </div>
                  </>
                ) : (
                  <div className="text-center text-gray-400">
                    <Camera className="mx-auto h-14 w-14 mb-2 opacity-50" />
                    <p className="text-sm">No profile photo set</p>
                    <p className="text-xs mt-1">
                      Add one in your profile for face matching
                    </p>
                  </div>
                )}
              </div>
            </div>

            {/* Action + guidance card */}
            <div className="rounded-2xl border border-gray-200 bg-white p-4 space-y-3">
              <p className="text-xs font-semibold uppercase tracking-wide text-gray-400">
                Before you capture
              </p>
              <ul className="space-y-1.5 text-xs text-gray-600">
                <li className="flex items-start gap-2">
                  <CheckCircle className="h-3.5 w-3.5 text-indigo-500 mt-0.5 shrink-0" />
                  Face a window or bright light for even lighting (no backlight)
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle className="h-3.5 w-3.5 text-indigo-500 mt-0.5 shrink-0" />
                  Center your face inside the dashed guide on the camera preview
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle className="h-3.5 w-3.5 text-indigo-500 mt-0.5 shrink-0" />
                  Remove hats, masks, or sunglasses
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle className="h-3.5 w-3.5 text-indigo-500 mt-0.5 shrink-0" />
                  Hold still and look straight at the camera while capturing
                </li>
              </ul>

              {identityVerification.quality && (
                <div className="grid grid-cols-1 sm:grid-cols-3 gap-2 text-[10px]">
                  <div
                    className={`rounded-lg p-2 text-center ${identityVerification.quality.brightness >= 30 ? "bg-emerald-50 text-emerald-700" : identityVerification.quality.brightness >= 15 ? "bg-amber-50 text-amber-700" : "bg-red-50 text-red-700"}`}
                  >
                    <div className="font-semibold">Lighting</div>
                    <div>
                      {Math.round(identityVerification.quality.brightness)}/255
                    </div>
                  </div>
                  <div
                    className={`rounded-lg p-2 text-center ${identityVerification.quality.sharpness > 25 ? "bg-emerald-50 text-emerald-700" : "bg-red-50 text-red-700"}`}
                  >
                    <div className="font-semibold">Sharpness</div>
                    <div>
                      {identityVerification.quality.sharpness > 25
                        ? "Good"
                        : "Blurry"}
                    </div>
                  </div>
                  <div
                    className={`rounded-lg p-2 text-center ${identityVerification.quality.centerBrightness >= 30 ? "bg-emerald-50 text-emerald-700" : "bg-amber-50 text-amber-700"}`}
                  >
                    <div className="font-semibold">Face Area</div>
                    <div>
                      {Math.round(identityVerification.quality.centerBrightness)}
                      /255
                    </div>
                  </div>
                </div>
              )}

              {capturing && (
                <div className="flex items-center gap-3 rounded-xl bg-blue-50 border border-blue-200 p-3">
                  <Loader2 className="h-4 w-4 animate-spin text-blue-600 shrink-0" />
                  <div>
                    <p className="text-sm font-medium text-blue-800">
                      Verifying identity…
                    </p>
                    <p className="text-xs text-blue-600">
                      Matching your live photo with your profile photo. Please
                      stay still and face the camera.
                    </p>
                  </div>
                </div>
              )}

              {identityVerification.verified !== true && !capturing && (
                <button
                  onClick={captureAndVerifyIdentity}
                  disabled={!webcamReady || startInFlight.current}
                  className="w-full inline-flex items-center justify-center gap-2 rounded-xl bg-indigo-600 px-4 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 disabled:opacity-50 transition"
                >
                  <Camera className="h-4 w-4" />
                  {webcamReady
                    ? "Capture & Verify My Identity"
                    : "Camera not available"}
                </button>
              )}
            </div>

            {identityVerification.verified === true && (
              <div className="rounded-lg bg-emerald-50 border border-emerald-200 p-3 flex items-center gap-3">
                <CheckCircle className="h-5 w-5 text-emerald-600 shrink-0" />
                <div>
                  <p className="text-sm font-semibold text-emerald-800">
                    Identity Verified
                  </p>
                  <p className="text-xs text-emerald-600">
                    {identityVerification.profileSimilarity !== null
                      ? `Profile match: ${(identityVerification.profileSimilarity * 100).toFixed(0)}%`
                      : identityVerification.confidence !== null
                        ? `Confidence: ${(identityVerification.confidence * 100).toFixed(0)}%`
                        : "Face matched successfully"}
                  </p>
                  <p className="text-[11px] text-emerald-500 mt-0.5">
                    Your identity will be re-checked continuously against your
                    profile photo during the assessment.
                  </p>
                </div>
              </div>
            )}

            {identityVerification.verified === false && (
              <div className="rounded-lg bg-red-50 border border-red-200 p-3">
                <div className="flex items-center gap-2">
                  <XCircle className="h-5 w-5 text-red-600 shrink-0" />
                  <p className="text-sm font-semibold text-red-800">
                    {identityVerification.errorCode === "POOR_LIGHTING" &&
                      "Poor Lighting Detected"}
                    {identityVerification.errorCode === "LOW_LIGHTING" &&
                      "Low Lighting Conditions"}
                    {identityVerification.errorCode === "BLURRY_IMAGE" &&
                      "Blurry Camera Image"}
                    {identityVerification.errorCode === "FACE_CAPTURE_FAILED" &&
                      "No Frame Captured"}
                    {identityVerification.errorCode === "FACE_NOT_DETECTED" &&
                      "No Face Detected by AI"}
                    {identityVerification.errorCode ===
                      "IDENTITY_CHECK_FAILED" && "Face Does Not Match Profile"}
                    {identityVerification.errorCode ===
                      "AI_SERVICE_UNAVAILABLE" && "AI Service Unavailable"}
                    {identityVerification.errorCode === "RETRY_FAILED" &&
                      "Verification Service Error"}
                    {identityVerification.errorCode === "HTTP_503" &&
                      "Identity Service Unavailable"}
                    {identityVerification.errorCode ===
                      "PROFILE_PHOTO_REQUIRED" && "Profile Photo Required"}
                    {identityVerification.errorCode ===
                      "PROFILE_FACE_NOT_DETECTED" &&
                      "No Face Found in Profile Photo"}
                    {(!identityVerification.errorCode ||
                      identityVerification.errorCode ===
                        "SETUP_START_FAILED") &&
                      "Identity Check Failed"}
                  </p>
                </div>
                <p className="text-xs text-red-600 mt-1">
                  {identityVerification.errorMessage ||
                    "Ensure your face is clearly visible with good lighting, then retry."}
                </p>

                {/* Specific guidance based on error code */}
                <div className="mt-2 space-y-1 text-xs text-red-600">
                  {(identityVerification.errorCode === "POOR_LIGHTING" ||
                    identityVerification.errorCode === "LOW_LIGHTING") && (
                    <>
                      <p>
                        • Move to a well-lit area or face a window for natural
                        light
                      </p>
                      <p>• Avoid backlight (light source behind you)</p>
                      <p>• Remove objects casting shadows on your face</p>
                    </>
                  )}
                  {identityVerification.errorCode === "BLURRY_IMAGE" && (
                    <>
                      <p>• Hold still and avoid sudden movements</p>
                      <p>• Ensure your camera lens is clean</p>
                      <p>• Move closer to the camera for better detail</p>
                    </>
                  )}
                  {identityVerification.errorCode === "FACE_CAPTURE_FAILED" && (
                    <>
                      <p>
                        • Ensure your face is clearly visible in the camera
                        frame
                      </p>
                      <p>
                        • Remove masks, sunglasses, or items covering your face
                      </p>
                      <p>• Position yourself in the center of the frame</p>
                    </>
                  )}
                  {identityVerification.errorCode === "PROFILE_PHOTO_REQUIRED" && (
                    <>
                      <p>
                        • Upload a clear, recent photo of your face to your
                        profile
                      </p>
                      <p>
                        • Use good, even lighting so your face is clearly
                        visible
                      </p>
                      <p>
                        • Your live camera capture will be matched against this
                        photo
                      </p>
                    </>
                  )}
                  {identityVerification.errorCode ===
                    "PROFILE_FACE_NOT_DETECTED" && (
                    <>
                      <p>
                        • Your profile photo does not contain a detectable face
                      </p>
                      <p>• Update your profile photo with a clear face photo</p>
                    </>
                  )}
                  {identityVerification.errorCode === "IDENTITY_CHECK_FAILED" &&
                    identityVerification.confidence !== null && (
                      <>
                        <p>
                          • Ensure your face is well-lit and clearly visible
                        </p>
                        <p>• Remove glasses or adjust to reduce glare</p>
                        <p>
                          • Your profile photo may need to be updated if you
                          appearance has changed
                        </p>
                        {identityVerification.profileSimilarity !== null && (
                          <p className="mt-1 font-medium">
                            Profile match similarity:{" "}
                            {(identityVerification.profileSimilarity * 100).toFixed(0)}
                            % (requires{" "}
                            {(identityVerification.threshold * 100).toFixed(0)}
                            %)
                          </p>
                        )}
                        {identityVerification.profileSimilarity === null &&
                          identityVerification.threshold !== null && (
                            <p className="mt-1 font-medium">
                              Match confidence:{" "}
                              {(identityVerification.confidence * 100).toFixed(0)}
                              % (requires{" "}
                              {(identityVerification.threshold * 100).toFixed(0)}
                              %)
                            </p>
                          )}
                      </>
                    )}
                  {(!identityVerification.errorCode ||
                    identityVerification.errorCode ===
                      "SETUP_START_FAILED") && (
                    <>
                      <p>• Position your face centered in the frame</p>
                      <p>
                        • Ensure even, bright lighting on your face (avoid
                        shadows)
                      </p>
                      <p>• Remove glasses or adjust to reduce glare</p>
                      <p>• Move closer to the camera if you appear too small</p>
                    </>
                  )}
                </div>

                <button
                  onClick={async () => {
                    setStartAttempted(true);
                    await retryIdentityVerification();
                  }}
                  disabled={startInFlight.current}
                  className="mt-3 inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-xs font-semibold text-white shadow-sm hover:bg-indigo-700 disabled:opacity-50 transition"
                >
                  <RefreshCw className="h-3.5 w-3.5" /> Retry Identity Check
                </button>
              </div>
            )}

          </div>
        );

      case "ready":
        return (
          <div className="space-y-5">
            <h2 className="text-base font-semibold text-gray-800">
              {showNonAi ? "Pre-Checks Complete" : "All Checks Passed"}
            </h2>
            <p className="text-xs text-gray-500">
              All verification checks have been completed successfully. You can
              now start the assessment.
            </p>

            <div className="grid gap-2">
              <CheckCard
                icon={Shield}
                label="Secure Context & Permissions"
                checked={allPreChecksPassed}
                detail="Browser requirements met"
              />
              {aiProctoringEnabled && (
                <CheckCard
                  icon={Camera}
                  label="Camera & Microphone"
                  checked={webcamReady}
                  detail={webcamReady ? "Camera active" : "Not available"}
                />
              )}
              <CheckCard
                icon={Monitor}
                label="Screen Sharing"
                checked={screenReady}
                detail={screenReady ? "Screen being shared" : "Not available"}
              />
              <CheckCard
                icon={Maximize2}
                label="Fullscreen Mode"
                checked={isFullscreen}
                detail={
                  isFullscreen
                    ? "Fullscreen active"
                    : "Will be enforced during exam"
                }
              />
              {aiProctoringEnabled && (
                <CheckCard
                  icon={Shield}
                  label="Identity Verified"
                  checked={identityVerification.verified === true}
                  detail={
                    identityVerification.verified
                      ? "Face matched"
                      : "Not verified"
                  }
                />
              )}
            </div>

            <div
              className={`rounded-lg p-4 text-center ${status === "APPROVED" || status === "IN_PROGRESS" ? "bg-emerald-50" : status === "ERROR" || status?.includes("FAILED") ? "bg-red-50" : "bg-gray-50"}`}
            >
              {status === "STARTING" ? (
                <div className="flex items-center justify-center gap-2">
                  <Loader2 className="h-4 w-4 animate-spin text-blue-600" />
                  <span className="text-sm font-medium text-blue-700">
                    {statusMessage[status] || status}
                  </span>
                </div>
              ) : (
                <span
                  className={`text-sm font-medium ${status === "ERROR" || status?.includes("FAILED") ? "text-red-700" : status === "APPROVED" || status === "IN_PROGRESS" ? "text-emerald-700" : "text-gray-600"}`}
                >
                  {setupError || statusMessage[status] || status}
                </span>
              )}
            </div>

            {pendingViolations.length > 0 && (
              <div>
                <h3 className="text-xs font-semibold text-gray-500 uppercase tracking-wide mb-2">
                  Recent Events
                </h3>
                <div className="space-y-1.5 max-h-32 overflow-y-auto">
                  {pendingViolations.map((v, i) => (
                    <ViolationAlert key={i} violation={v} />
                  ))}
                </div>
              </div>
            )}

            <div className="flex flex-wrap gap-3 justify-end">
              {(status === "WEBCAM_DENIED" ||
                status === "MEDIA_SETUP_REQUIRED" ||
                status === "ERROR" ||
                status === "IDENTITY_CHECK_FAILED") && (
                <button
                  onClick={handleStartSetup}
                  disabled={startInFlight.current}
                  className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 disabled:opacity-50 transition"
                >
                  <RefreshCw className="h-4 w-4" /> Retry Setup
                </button>
              )}
              {status === "REJECTED" && (
                <button
                  onClick={() => navigate("/student/my-courses")}
                  className="inline-flex items-center gap-2 rounded-xl bg-gray-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-gray-700 transition"
                >
                  Back to My Courses
                </button>
              )}
            </div>
          </div>
        );

      default:
        return null;
    }
  };

  return (
    <DesktopOnlyGate>
      <div className="min-h-screen bg-gradient-to-br from-slate-50 to-indigo-50/30 flex flex-col">
        <AssessmentTopHeader />
        <div className="flex-1 p-4 md:p-6 flex items-center justify-center">
          <div className="mx-auto max-w-3xl w-full">
            <div className="bg-white rounded-2xl shadow-lg border border-gray-100 overflow-hidden">
          <div
            className={`px-6 py-5 ${showNonAi ? "bg-emerald-600" : "bg-indigo-600"}`}
          >
            <div className="flex items-center gap-3">
              <div className="flex h-12 w-12 items-center justify-center rounded-xl bg-white/20">
                <Shield className="h-6 w-6 text-white" />
              </div>
              <div className="flex-1">
                <h1 className="text-lg font-bold text-white">
                  {showNonAi ? "Assessment Pre-Checks" : "Proctored Exam Setup"}
                </h1>
                <p
                  className={`text-sm ${showNonAi ? "text-emerald-100" : "text-indigo-200"}`}
                >
                  {assessment?.title || "Assessment"}
                </p>
              </div>
              {showNonAi && (
                <span className="rounded-full bg-emerald-500/30 px-3 py-1 text-[10px] font-semibold text-white">
                  Non-AI Proctored
                </span>
              )}
              {aiProctoringEnabled && (
                <span className="rounded-full bg-indigo-500/30 px-3 py-1 text-[10px] font-semibold text-white">
                  AI Proctored
                </span>
              )}
            </div>
          </div>

          <div className="p-6">
            <StepIndicator steps={steps} currentStep={currentStep} />

            {warningMessage && (
              <div className="mb-4 rounded-lg bg-yellow-50 border border-yellow-200 p-4 flex items-start gap-3">
                <AlertTriangle className="h-5 w-5 text-yellow-600 mt-0.5 shrink-0" />
                <div>
                  <p className="text-sm font-medium text-yellow-800">
                    Instructor Warning
                  </p>
                  <p className="text-sm text-yellow-700 mt-1">
                    {warningMessage}
                  </p>
                </div>
                <button
                  onClick={() => setWarningMessage(null)}
                  className="ml-auto text-yellow-500 hover:text-yellow-700"
                >
                  <XCircle className="h-4 w-4" />
                </button>
              </div>
            )}

            {renderStepContent()}

            {/* Navigation buttons */}
            {!isReadyStep && startAttempted && (
              <div className="flex flex-wrap items-center justify-between mt-6 pt-4 border-t border-gray-100">
                <button
                  onClick={() => setCurrentStep((p) => Math.max(0, p - 1))}
                  disabled={currentStep === 0}
                  className="inline-flex items-center gap-1 px-4 py-2 text-sm text-gray-600 hover:text-gray-800 disabled:opacity-40 transition"
                >
                  <ChevronRight className="h-4 w-4 rotate-180" /> Back
                </button>
                <button
                  onClick={handleNextStep}
                  disabled={!canProceed}
                  className={`inline-flex items-center gap-2 rounded-xl px-6 py-2.5 text-sm font-semibold shadow-sm transition ${
                    canProceed
                      ? "bg-indigo-600 text-white hover:bg-indigo-700"
                      : "bg-gray-200 text-gray-400 cursor-not-allowed"
                  }`}
                >
                  {steps[currentStep]?.key === "screen" &&
                  !screenReady &&
                  !isScreenRequired
                    ? "Skip (Optional)"
                    : "Continue"}
                  <ChevronRight className="h-4 w-4" />
                </button>
              </div>
            )}

            {/* "Start Assessment" button on Ready step */}
            {isReadyStep && (
              <div className="flex flex-col items-center gap-3 mt-6 pt-4 border-t border-gray-100">
                <button
                  onClick={handleStartAssessment}
                  disabled={startingExam}
                  className="inline-flex items-center gap-2 rounded-xl bg-emerald-600 px-8 py-3 text-sm font-semibold text-white shadow-sm hover:bg-emerald-700 disabled:opacity-50 transition cursor-pointer"
                >
                  {startingExam ? (
                    <Loader2 className="h-4 w-4 animate-spin" />
                  ) : (
                    <CheckCircle className="h-4 w-4" />
                  )}
                  {startingExam
                    ? "Starting..."
                    : autoLaunchSeconds !== null && autoLaunchSeconds > 0
                      ? `Starting Assessment in ${autoLaunchSeconds}s... (Click to Start Now)`
                      : "Start Assessment"}
                </button>
                <p className="text-[10px] text-gray-400">
                  {autoLaunchSeconds !== null && autoLaunchSeconds > 0
                    ? `All checks passed. Launching assessment panel automatically in ${autoLaunchSeconds}s...`
                    : "All verification checks passed. Click to begin your assessment."}
                </p>
              </div>
            )}

            {/* Retry/restart option for failed states */}
            {!isReadyStep && !startAttempted && (
              <div className="flex justify-end mt-6 pt-4 border-t border-gray-100">
                <button
                  onClick={() => {
                    setStartAttempted(true);
                    handleStartSetup()
                      .then((ok) => {
                        if (!ok) return;
                        const nextIdx =
                          findStepIndex("camera") >= 0
                            ? findStepIndex("camera")
                            : findStepIndex("screen");
                        setTimeout(
                          () => setCurrentStep(Math.max(1, nextIdx)),
                          500,
                        );
                      })
                      .catch((err) =>
                        console.error(
                          "[ProctoringSetupPage] handleStartSetup failed",
                          err,
                        ),
                      );
                  }}
                  disabled={startInFlight.current}
                  className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 disabled:opacity-50 transition"
                >
                  {startInFlight.current ? (
                    <Loader2 className="h-4 w-4 animate-spin" />
                  ) : (
                    <Camera className="h-4 w-4" />
                  )}
                  Begin Setup
                </button>
              </div>
            )}
          </div>
        </div>

        <div className="mt-4 rounded-xl bg-white/80 backdrop-blur p-5 shadow-sm border border-gray-100">
          <h3 className="text-sm font-semibold text-gray-700 mb-3">
            Exam Guidelines
          </h3>
          <div className="grid gap-2 sm:grid-cols-2 text-xs text-gray-500">
            <div className="flex items-start gap-2">
              <div className="h-1.5 w-1.5 rounded-full bg-indigo-400 mt-1.5 shrink-0" />
              <span>
                Ensure you are in a well-lit, quiet room with no distractions.
              </span>
            </div>
            <div className="flex items-start gap-2">
              <div className="h-1.5 w-1.5 rounded-full bg-indigo-400 mt-1.5 shrink-0" />
              <span>
                Keep your face clearly visible to the camera at all times during
                the exam.
              </span>
            </div>
            <div className="flex items-start gap-2">
              <div className="h-1.5 w-1.5 rounded-full bg-indigo-400 mt-1.5 shrink-0" />
              <span>
                Do not use mobile phones, secondary devices, or unauthorized
                materials.
              </span>
            </div>
            <div className="flex items-start gap-2">
              <div className="h-1.5 w-1.5 rounded-full bg-indigo-400 mt-1.5 shrink-0" />
              <span>
                Do not leave the exam window or switch tabs during the
                assessment.
              </span>
            </div>
            <div className="flex items-start gap-2">
              <div className="h-1.5 w-1.5 rounded-full bg-indigo-400 mt-1.5 shrink-0" />
              <span>
                Any suspicious activity will be flagged and reported to the
                instructor.
              </span>
            </div>
            <div className="flex items-start gap-2">
              <div className="h-1.5 w-1.5 rounded-full bg-indigo-400 mt-1.5 shrink-0" />
              <span>
                Ensure a stable internet connection before starting the
                assessment.
              </span>
            </div>
          </div>
        </div>
      </div>
      </div>
      </div>
    </DesktopOnlyGate>
  );
}
