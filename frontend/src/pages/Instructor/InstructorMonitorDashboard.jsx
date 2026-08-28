import {
  createElement,
  useState,
  useCallback,
  useMemo,
  useEffect,
  useRef,
} from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import {
  Shield,
  Users,
  AlertTriangle,
  CheckCircle,
  XCircle,
  Eye,
  Send,
  MonitorOff,
  RefreshCw,
  Clock,
  Camera,
  Monitor,
  Wifi,
  WifiOff,
  RotateCcw,
  Activity,
  Flag,
  Ban,
  Play,
  BarChart3,
  ShieldCheck,
  ShieldAlert,
  Bot,
  Search,
  Radio,
  History,
  ChevronDown,
} from "lucide-react";
import toast from "react-hot-toast";
import {
  getPendingSessions,
  getMonitorSessions,
  approveSession,
  rejectSession,
  warnStudent,
  terminateSession,
  flagSession,
  markSessionInvalid,
  allowSessionRejoin,
  overrideSession,
  getAssessmentLogs,
  getAssessmentSummary,
  getLatestFrame,
} from "../../features/proctoring/proctoringService";
import {
  getMyAssessments,
  getAssessmentProctoringPolicy,
  updateAssessmentProctoringPolicy,
  grantTimeExtension,
} from "../../features/assessment/assessmentService";
import useWebSocket from "../../hooks/useWebSocket";
import LoadingSpinner from "../../components/common/LoadingSpinner";
import ConfirmDialog from "../../components/common/ConfirmDialog";
import PageHeader from "../../components/common/PageHeader";
import StatCard from "../../components/common/StatCard";
import EmptyState from "../../components/ui/EmptyState";
import Badge from "../../components/ui/Badge";
import Button from "../../components/ui/Button";

const REJOIN_BLOCK_REASONS = new Set([
  "TAB_SWITCH_DETECTED",
  "WINDOW_BLUR_DETECTED",
  "FULLSCREEN_EXIT_DETECTED",
  "MULTI_TAB_DETECTED",
  "UNLOAD_ATTEMPT_DETECTED",
  "BROWSER_CLOSED",
  "MANUAL_EXIT",
  "INACTIVITY_TIMEOUT",
  "SESSION_LEFT",
  "SCREEN_SHARE_ENDED",
  "SCREEN_TRACK_ENDED",
  "AI_VIOLATION_DETECTED",
  "AUDIO_VIOLATION_DETECTED",
  "CLIENT_VIOLATION_REPORTED",
]);

const ACTIVE_MONITOR_STATUSES = new Set([
  "PENDING_APPROVAL",
  "APPROVED",
  "IN_PROGRESS",
  "RECONNECTED",
]);

function normalizeRiskValue(value, fallback = 0) {
  const parsed = Number(value);
  if (Number.isFinite(parsed)) return parsed;
  return fallback;
}

function normalizeCountValue(value, fallback = 0) {
  const parsed = Number(value);
  if (Number.isFinite(parsed)) return parsed;
  return fallback;
}

function normalizeSessionPatch(patch = {}, previous = {}) {
  return {
    ...previous,
    ...patch,
    sessionId: patch.sessionId || previous.sessionId,
    riskScore: normalizeRiskValue(
      patch.riskScore,
      normalizeRiskValue(previous.riskScore, 0),
    ),
    totalViolations: normalizeCountValue(
      patch.totalViolations,
      normalizeCountValue(previous.totalViolations, 0),
    ),
    totalWarnings: normalizeCountValue(
      patch.totalWarnings,
      normalizeCountValue(previous.totalWarnings, 0),
    ),
    timestamp: patch.timestamp || patch.at || previous.timestamp || previous.at,
  };
}

const ALERT_VIOLATION_LABELS = {
  MULTIPLE_PERSON_DETECTED: "Multiple faces",
  MULTIPLE_FACES_DETECTED: "Multiple faces",
  MULTIPLE_FACE_DETECTED: "Multiple faces",
  MOBILE_PHONE_DETECTED: "Phone detected",
  PHONE_DETECTED: "Phone detected",
  BOOK_DETECTED: "Book or notes detected",
  SECOND_DEVICE_DETECTED: "Second device detected",
  SUSPICIOUS_OBJECT_DETECTED: "Suspicious object detected",
  LOOKING_AWAY: "Looking away",
  EYES_CLOSED: "Eyes closed",
  SUSPICIOUS_BEHAVIOR_PATTERN: "Suspicious behavior pattern",
  NOISE_DETECTED: "Suspicious noise",
  VOICE_ACTIVITY_DETECTED: "Background voice activity",
  MULTIPLE_SPEAKERS_DETECTED: "Multiple speakers",
  TAB_SWITCH: "Tab switch",
  TAB_SWITCH_DETECTED: "Tab switch",
  "tab-switch": "Tab switch",
};

function normalizeSeverityLevel(severity) {
  const raw = String(severity || "").toUpperCase();
  if (raw === "CRITICAL" || raw === "HIGH") return "HIGH";
  if (raw === "MEDIUM") return "MEDIUM";
  return "LOW";
}

function prettifyViolationType(type) {
  if (!type) return "Unknown";
  if (ALERT_VIOLATION_LABELS[type]) return ALERT_VIOLATION_LABELS[type];
  return String(type)
    .replace(/[_-]+/g, " ")
    .toLowerCase()
    .replace(/^\w/, (c) => c.toUpperCase());
}

function isWarningEvent(eventType, severity) {
  const type = String(eventType || "").toUpperCase();
  const level = String(severity || "").toUpperCase();
  return type.startsWith("WARNING_") || level === "LOW";
}

function extractPattern(details, fallbackType) {
  try {
    const parsed = JSON.parse(details || "{}");
    if (parsed?.pattern) return String(parsed.pattern);
  } catch {
    // details may be plain text
  }
  return prettifyViolationType(fallbackType);
}

function formatEventDetails(details) {
  if (!details) return "—";
  try {
    const parsed = JSON.parse(details);
    if (parsed?.message) {
      return parsed.message;
    }
  } catch {
    // details may be plain text
  }
  return details;
}

function getCandidateStatus(session) {
  const risk = Number(session?.riskScore || 0);
  if (session?.flagged || risk > 70 || session?.latestViolationType)
    return "SUSPICIOUS";
  if (
    session?.status === "IN_PROGRESS" ||
    session?.status === "APPROVED" ||
    session?.status === "RECONNECTED"
  )
    return "ACTIVE";
  return session?.status || "UNKNOWN";
}

function getRiskBorderColor(score) {
  if (score > 70) return "border-red-400 ring-2 ring-red-100";
  if (score > 40) return "border-yellow-400 ring-1 ring-yellow-100";
  return "border-gray-200";
}

function getRiskTextColor(score) {
  if (score > 70) return "text-red-600";
  if (score > 40) return "text-yellow-600";
  return "text-green-600";
}

function normalizeReason(reason) {
  if (!reason) return "";
  return String(reason)
    .trim()
    .toUpperCase()
    .replace(/[-\s]+/g, "_");
}

function isBlockedRejoinSession(session) {
  if (String(session?.status || "").toUpperCase() !== "TERMINATED")
    return false;
  const reason = normalizeReason(
    session?.terminationReason || session?.rejectionReason || session?.reason,
  );
  return REJOIN_BLOCK_REASONS.has(reason);
}

export default function InstructorMonitorDashboard() {
  const queryClient = useQueryClient();
  const [selectedAssessmentId, setSelectedAssessmentId] = useState("");
  const [tab, setTab] = useState("live"); // 'pending' | 'live' | 'blocked' | 'logs'
  const [warnModalSession, setWarnModalSession] = useState(null);
  const [warnMessage, setWarnMessage] = useState("");
  const [flagModalSession, setFlagModalSession] = useState(null);
  const [flagReason, setFlagReason] = useState("");
  const [realtimeAlerts, setRealtimeAlerts] = useState([]);
  const [riskFilter, setRiskFilter] = useState("all");
  const [statusFilter, setStatusFilter] = useState("all");
  const [suspiciousOnly, setSuspiciousOnly] = useState(false);
  const [candidateSearch, setCandidateSearch] = useState("");
  const [liveSessionPatches, setLiveSessionPatches] = useState({});
  const [timelineSession, setTimelineSession] = useState(null);
  const [confirmDialog, setConfirmDialog] = useState(null);
  const [overrideDialog, setOverrideDialog] = useState(null);
  const [extendTimeDialog, setExtendTimeDialog] = useState(null);
  const [extendTimeForm, setExtendTimeForm] = useState({ minutes: 15, reason: '' });
  const [refreshing, setRefreshing] = useState(false);

  // ── Fetch this instructor's assessments for dropdown ────────
  const { data: assessments = [] } = useQuery({
    queryKey: ["my-assessments"],
    queryFn: getMyAssessments,
  });

  // ── Pending sessions ────────────────────────────────────────
  const { data: pendingSessions = [], isLoading: loadingPending } = useQuery({
    queryKey: ["pending-sessions", selectedAssessmentId],
    queryFn: () => getPendingSessions(selectedAssessmentId),
    enabled: !!selectedAssessmentId,
    refetchInterval: 6000,
  });

  // ── Live monitored sessions ─────────────────────────────────
  const { data: liveSessions = [], isLoading: loadingLive } = useQuery({
    queryKey: ["monitor-sessions", selectedAssessmentId],
    queryFn: () => getMonitorSessions(selectedAssessmentId),
    enabled: !!selectedAssessmentId,
    refetchInterval: 2500,
  });

  // ── Assessment logs ─────────────────────────────────────────
  const { data: assessmentLogs, isLoading: loadingLogs } = useQuery({
    queryKey: ["assessment-logs", selectedAssessmentId],
    queryFn: () => getAssessmentLogs(selectedAssessmentId),
    enabled: !!selectedAssessmentId && (tab === "logs" || tab === "blocked"),
  });

  const { data: proctoringPolicy } = useQuery({
    queryKey: ["assessment-proctoring-policy", selectedAssessmentId],
    queryFn: () => getAssessmentProctoringPolicy(selectedAssessmentId),
    enabled: !!selectedAssessmentId,
    refetchInterval: 4000,
  });

  const isAiProctored = proctoringPolicy?.aiProctoring !== false;
  const isAiProctoredRef = useRef(isAiProctored);
  isAiProctoredRef.current = isAiProctored;

  const { data: assessmentSummary } = useQuery({
    queryKey: ["assessment-summary", selectedAssessmentId],
    queryFn: () => getAssessmentSummary(selectedAssessmentId),
    enabled: !!selectedAssessmentId,
    refetchInterval: 5000,
  });

  const mergeLiveSessionPatch = useCallback((patch) => {
    const sessionId = patch?.sessionId;
    if (!sessionId) return;

    setLiveSessionPatches((prev) => {
      const existing = prev[sessionId] || {};
      const merged = normalizeSessionPatch(patch, existing);
      return {
        ...prev,
        [sessionId]: merged,
      };
    });
  }, []);

  const mergedLiveSessions = useMemo(() => {
    const mergedMap = {};
    liveSessions.forEach((session) => {
      if (!session?.sessionId) return;
      mergedMap[session.sessionId] = normalizeSessionPatch(session, {});
    });

    Object.entries(liveSessionPatches).forEach(([sessionId, patch]) => {
      const existing = mergedMap[sessionId] || {};
      mergedMap[sessionId] = normalizeSessionPatch(patch, existing);
    });

    return Object.values(mergedMap).filter((s) => {
      const status = String(s?.status || "").toUpperCase();
      return (
        !status ||
        ACTIVE_MONITOR_STATUSES.has(status) ||
        isBlockedRejoinSession(s)
      );
    });
  }, [liveSessions, liveSessionPatches]);

  // Clean up stale patches for sessions no longer in live data
  useEffect(() => {
    const activeIds = new Set(
      liveSessions.map((s) => s.sessionId).filter(Boolean),
    );
    setLiveSessionPatches((prev) => {
      const stale = Object.keys(prev).filter((id) => !activeIds.has(id));
      if (stale.length === 0) return prev;
      const next = { ...prev };
      stale.forEach((id) => delete next[id]);
      return next;
    });
  }, [liveSessions]);

  const blockedCandidates = useMemo(() => {
    const candidates = Array.isArray(assessmentSummary?.candidates)
      ? assessmentSummary.candidates
      : [];
    return candidates.filter((candidate) => {
      const status = String(candidate?.status || "").toUpperCase();
      const reason = String(candidate?.rejectionReason || "").toUpperCase();
      const explicitBlocked = Boolean(candidate?.blocked);
      const blockedByStatus =
        status === "TERMINATED" && reason && reason !== "REATTEMPT_ALLOWED";
      const completedForReview =
        (status === "COMPLETED" ||
          status === "INVALIDATED" ||
          status === "ENDED") &&
        reason !== "REATTEMPT_ALLOWED";
      return explicitBlocked || blockedByStatus || completedForReview;
    });
  }, [assessmentSummary]);

  // ── WebSocket real-time updates + alerts ────────────────────
  const handleAlert = useCallback(
    (data) => {
      const event = String(data?.event || data?.eventType || "").toUpperCase();
      const isAi = isAiProctoredRef.current;

      if (event === "WARNING" || event === "SESSION_WARNING") {
        mergeLiveSessionPatch({
          sessionId: data.sessionId,
          riskScore: data.riskScore,
          totalWarnings: data.totalWarnings,
          totalViolations: data.totalViolations,
          timestamp: data.timestamp || data.at,
        });
        setRealtimeAlerts((prev) =>
          [
            {
              id: `${data.sessionId}-warn-${data.timestamp || data.at || Date.now()}`,
              sessionId: data.sessionId,
              studentName: data.studentName || "Candidate",
              severity: "LOW",
              violationLabel: "Instructor Warning",
              details: data.message || "Warning from instructor",
              timestamp: new Date(data.timestamp || data.at || Date.now()),
            },
            ...prev,
          ].slice(0, 50),
        );
        return;
      }

      if (
        (event === "ALERT" || event === "VIOLATION_DETECTED") &&
        data.violations?.length > 0
      ) {
        mergeLiveSessionPatch({
          sessionId: data.sessionId,
          studentId: data.studentId,
          studentName: data.studentName,
          riskScore: data.riskScore,
          totalViolations: data.totalViolations,
          totalWarnings: data.totalWarnings,
          timestamp: data.timestamp || data.at,
        });

        const latest = data.violations[0];
        if (latest) {
          mergeLiveSessionPatch({
            sessionId: data.sessionId,
            latestViolationType: latest.violationType,
            latestViolationSeverity: latest.severity,
            latestViolationDetails: latest.details,
            latestViolationAt: latest.timestamp || data.timestamp || data.at,
          });
        }

        const newAlerts = data.violations.map((v, idx) => ({
          id: `${data.sessionId}-${v.timestamp || data.timestamp || Date.now()}-${idx}`,
          sessionId: data.sessionId,
          studentName: data.studentName,
          studentId: data.studentId,
          severity: normalizeSeverityLevel(v.severity),
          violationLabel: prettifyViolationType(v.violationType),
          ...v,
          timestamp: new Date(
            v.timestamp || data.timestamp || data.at || Date.now(),
          ),
        }));
        setRealtimeAlerts((prev) => [...newAlerts, ...prev].slice(0, 50));
        return;
      }

      if (
        event === "SESSION_TERMINATED" ||
        event === "SESSION_BLOCKED" ||
        event === "STUDENT_BLOCKED" ||
        event === "INSTRUCTOR_OVERRIDE_REQUIRED" ||
        event === "REATTEMPT_REQUESTED" ||
        event === "OVERRIDE_UPDATED" ||
        event === "OVERRIDE_DECISION_UPDATED" ||
        event === "INSTRUCTOR_ACTION_REQUIRED" ||
        event === "REATTEMPT_ALLOWED" ||
        event === "AI_MONITORING_ENABLED" ||
        event === "AI_MONITORING_DISABLED"
      ) {
        mergeLiveSessionPatch({
          sessionId: data.sessionId,
          studentId: data.studentId,
          studentName: data.studentName,
          status: data.status,
          latestViolationType: data.reason || data.decision || event,
          latestViolationSeverity:
            event === "SESSION_TERMINATED" ||
            event === "SESSION_BLOCKED" ||
            event === "STUDENT_BLOCKED"
              ? "HIGH"
              : "MEDIUM",
          latestViolationDetails:
            data.reason || data.message || data.decision || event,
          latestViolationAt: data.timestamp || data.at,
          timestamp: data.timestamp || data.at,
          aiProctoring: data.aiProctoring,
          audioMonitoring: data.audioMonitoring,
        });

        setRealtimeAlerts((prev) =>
          [
            {
              id: `${data.sessionId || "assessment"}-${data.timestamp || data.at || Date.now()}`,
              sessionId: data.sessionId,
              studentId: data.studentId,
              studentName: data.studentName || "Candidate",
              severity:
                event === "SESSION_TERMINATED" ||
                event === "SESSION_BLOCKED" ||
                event === "STUDENT_BLOCKED"
                  ? "HIGH"
                  : "MEDIUM",
              violationLabel: event,
              details: data.reason || data.message || data.decision || event,
              timestamp: new Date(data.timestamp || data.at || Date.now()),
            },
            ...prev,
          ].slice(0, 50),
        );
      }
    },
    [mergeLiveSessionPatch],
  );

  const handleLiveStreamEvent = useCallback(
    (payload) => {
      if (!payload?.sessionId) return;
      mergeLiveSessionPatch(payload);
    },
    [mergeLiveSessionPatch],
  );

  const wsSubscriptions = useMemo(() => {
    if (!selectedAssessmentId) return [];
    return [
      {
        destination: `/topic/proctoring/assessment/${selectedAssessmentId}/pending`,
        callback: () =>
          queryClient.invalidateQueries({
            queryKey: ["pending-sessions", selectedAssessmentId],
          }),
      },
      {
        destination: `/topic/proctoring/assessment/${selectedAssessmentId}/live`,
        callback: handleLiveStreamEvent,
      },
      {
        destination: `/topic/proctoring/assessment/${selectedAssessmentId}/alerts`,
        callback: handleAlert,
      },
    ];
  }, [selectedAssessmentId, queryClient, handleAlert, handleLiveStreamEvent]);

  useWebSocket({
    enabled: !!selectedAssessmentId,
    subscriptions: wsSubscriptions,
  });

  // ── Mutations ───────────────────────────────────────────────
  const invalidateAll = () => {
    queryClient.invalidateQueries({ queryKey: ["pending-sessions"] });
    queryClient.invalidateQueries({ queryKey: ["monitor-sessions"] });
    queryClient.invalidateQueries({ queryKey: ["assessment-summary"] });
    queryClient.invalidateQueries({ queryKey: ["assessment-logs"] });
    queryClient.invalidateQueries({
      queryKey: ["assessment-proctoring-policy"],
    });
    queryClient.invalidateQueries({ queryKey: ["webcam-frame"] });
  };

  const handleRefresh = useCallback(async () => {
    if (refreshing) return;
    setRefreshing(true);
    try {
      await Promise.all([
        queryClient.invalidateQueries({
          queryKey: ["pending-sessions"],
          refetchType: "all",
        }),
        queryClient.invalidateQueries({
          queryKey: ["monitor-sessions"],
          refetchType: "all",
        }),
        queryClient.invalidateQueries({
          queryKey: ["assessment-summary"],
          refetchType: "all",
        }),
        queryClient.invalidateQueries({
          queryKey: ["assessment-logs"],
          refetchType: "all",
        }),
        queryClient.invalidateQueries({
          queryKey: ["assessment-proctoring-policy"],
          refetchType: "all",
        }),
        queryClient.invalidateQueries({
          queryKey: ["webcam-frame"],
          refetchType: "active",
        }),
      ]);
    } finally {
      setTimeout(() => setRefreshing(false), 400);
    }
  }, [queryClient, refreshing]);

  const approveMut = useMutation({
    mutationFn: approveSession,
    onSuccess: () => {
      toast.success("Session approved");
      invalidateAll();
    },
    onError: (e) => toast.error(e.response?.data?.message || "Approval failed"),
  });

  const rejectMut = useMutation({
    mutationFn: ({ sessionId, reason }) => rejectSession(sessionId, reason),
    onSuccess: () => {
      toast.success("Session rejected");
      invalidateAll();
    },
    onError: (e) =>
      toast.error(e.response?.data?.message || "Rejection failed"),
  });

  const warnMut = useMutation({
    mutationFn: ({ sessionId, message }) => warnStudent(sessionId, message),
    onSuccess: () => {
      toast.success("Warning sent");
      setWarnModalSession(null);
      setWarnMessage("");
      invalidateAll();
    },
    onError: (e) =>
      toast.error(e.response?.data?.message || "Failed to send warning"),
  });

  const terminateMut = useMutation({
    mutationFn: terminateSession,
    onSuccess: (result) => {
      const sid = result?.sessionId;
      if (sid) {
        mergeLiveSessionPatch({
          sessionId: sid,
          status: "TERMINATED",
          timestamp: new Date().toISOString(),
        });
      }
      toast.success("Session terminated");
      invalidateAll();
    },
    onError: (e) =>
      toast.error(e.response?.data?.message || "Termination failed"),
  });

  const flagMut = useMutation({
    mutationFn: ({ sessionId, reason }) => flagSession(sessionId, reason),
    onSuccess: () => {
      toast.success("Session flagged");
      setFlagModalSession(null);
      setFlagReason("");
      invalidateAll();
    },
    onError: (e) => toast.error(e.response?.data?.message || "Flagging failed"),
  });

  const markInvalidMut = useMutation({
    mutationFn: markSessionInvalid,
    onSuccess: (result) => {
      const sid = result?.sessionId;
      if (sid) {
        mergeLiveSessionPatch({
          sessionId: sid,
          status: "INVALIDATED",
          timestamp: new Date().toISOString(),
        });
      }
      toast.success("Session marked as invalid");
      invalidateAll();
    },
    onError: (e) =>
      toast.error(e.response?.data?.message || "Failed to mark invalid"),
  });

  const allowRejoinMut = useMutation({
    mutationFn: allowSessionRejoin,
    onSuccess: (result) => {
      toast.success(result?.message || "Student rejoin allowed");
      invalidateAll();
    },
    onError: (e) =>
      toast.error(e.response?.data?.message || "Failed to allow rejoin"),
  });

  const overrideMut = useMutation({
    mutationFn: ({ sessionId, action, reason }) =>
      overrideSession(sessionId, action, reason),
    onSuccess: (_, vars) => {
      toast.success(
        vars.action === "ALLOW_REATTEMPT"
          ? "Reattempt allowed"
          : "Session remains blocked",
      );
      invalidateAll();
    },
    onError: (e) =>
      toast.error(e.response?.data?.message || "Override action failed"),
  });

  const aiToggleMut = useMutation({
    mutationFn: ({ aiProctoring }) =>
      updateAssessmentProctoringPolicy(selectedAssessmentId, { aiProctoring }),
    onSuccess: (_, vars) => {
      toast.success(
        vars.aiProctoring
          ? "AI monitoring activated"
          : "AI monitoring disabled",
      );
      queryClient.invalidateQueries({
        queryKey: ["assessment-proctoring-policy", selectedAssessmentId],
      });
      invalidateAll();
    },
    onError: (e) =>
      toast.error(
        e.response?.data?.message || "Failed to update AI monitoring setting",
      ),
  });

  const extendTimeMut = useMutation({
    mutationFn: ({ userId, minutes, reason }) =>
      grantTimeExtension(selectedAssessmentId, {
        userId,
        extensionMinutes: minutes,
        reason: reason || 'Instructor extension during monitoring',
      }),
    onSuccess: () => {
      toast.success('Time extension granted');
      setExtendTimeDialog(null);
      setExtendTimeForm({ minutes: 15, reason: '' });
      invalidateAll();
    },
    onError: (e) => toast.error(e.response?.data?.message || 'Failed to grant extension'),
  });

  const handleSendWarn = useCallback(() => {
    if (!warnModalSession || !warnMessage.trim()) return;
    warnMut.mutate({
      sessionId: warnModalSession,
      message: warnMessage.trim(),
    });
  }, [warnModalSession, warnMessage, warnMut]);

  const handleSendFlag = useCallback(() => {
    if (!flagModalSession || !flagReason.trim()) return;
    flagMut.mutate({ sessionId: flagModalSession, reason: flagReason.trim() });
  }, [flagModalSession, flagReason, flagMut]);

  // ── Stats ───────────────────────────────────────────────────
  const totalActive = mergedLiveSessions.length;
  const inProgress = mergedLiveSessions.filter(
    (s) => s.status === "IN_PROGRESS",
  ).length;
  const highRisk = mergedLiveSessions.filter(
    (s) => normalizeRiskValue(s.riskScore, 0) > 70,
  ).length;
  const totalViolations = mergedLiveSessions.reduce(
    (sum, s) => sum + normalizeCountValue(s.totalViolations, 0),
    0,
  );
  const totalWarnings = mergedLiveSessions.reduce(
    (sum, s) => sum + normalizeCountValue(s.totalWarnings, 0),
    0,
  );

  const filteredLiveSessions = useMemo(() => {
    return mergedLiveSessions.filter((s) => {
      const risk = normalizeRiskValue(s.riskScore, 0);
      const statusOk = statusFilter === "all" || s.status === statusFilter;

      const riskOk =
        riskFilter === "all"
          ? true
          : riskFilter === "high"
            ? risk > 70
            : riskFilter === "medium"
              ? risk > 40 && risk <= 70
              : risk <= 40;

      const suspicious = Boolean(
        s.flagged ||
        risk > 70 ||
        (s.totalViolations || 0) > 0 ||
        s.latestViolationType,
      );

      const suspiciousOk = suspiciousOnly ? suspicious : true;

      const query = candidateSearch.trim().toLowerCase();
      const searchOk =
        !query ||
        String(s.studentName || "")
          .toLowerCase()
          .includes(query) ||
        String(s.studentEmail || "")
          .toLowerCase()
          .includes(query) ||
        String(s.studentId || "")
          .toLowerCase()
          .includes(query) ||
        String(s.sessionId || "")
          .toLowerCase()
          .includes(query);

      return statusOk && riskOk && suspiciousOk && searchOk;
    });
  }, [
    mergedLiveSessions,
    riskFilter,
    statusFilter,
    suspiciousOnly,
    candidateSearch,
  ]);

  // analytics removed — unnecessary complexity

  return (
    <div className="space-y-6">
      <PageHeader
        variant="hero"
        eyebrow="Live Proctoring Center"
        icon={Shield}
        title="Instructor Monitoring Dashboard"
        subtitle="Monitor all students in real time during assessments."
        actions={
          selectedAssessmentId && (
            <button
              onClick={handleRefresh}
              disabled={refreshing}
              className="inline-flex shrink-0 items-center gap-2 rounded-lg bg-white/15 px-3.5 py-2 text-sm font-semibold text-white backdrop-blur-sm ring-1 ring-white/25 hover:bg-white/25 disabled:opacity-70 transition-colors"
            >
              <RefreshCw
                className={`h-4 w-4 ${refreshing ? "animate-spin" : ""}`}
              />
              {refreshing ? "Refreshing..." : "Refresh"}
            </button>
          )
        }
      >
        <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:gap-5">
          <div className="w-full max-w-xl">
            <label className="mb-1.5 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-widest text-indigo-200">
              <Monitor className="h-3.5 w-3.5" />
              Assessment
            </label>
            <div className="relative">
              <select
                className="w-full appearance-none rounded-lg border border-white/20 bg-white/10 py-2 pl-3.5 pr-9 text-sm text-white backdrop-blur-sm focus:border-indigo-300 focus:outline-none focus:ring-2 focus:ring-indigo-300/40 [&>option]:text-gray-900"
                value={selectedAssessmentId}
                onChange={(e) => {
                  setSelectedAssessmentId(e.target.value);
                  setRealtimeAlerts([]);
                  setLiveSessionPatches({});
                }}
              >
                <option value="">Select an assessment</option>
                {assessments.map((a) => (
                  <option key={a.assessmentId} value={a.assessmentId}>
                    {a.title}
                  </option>
                ))}
              </select>
              <ChevronDown className="pointer-events-none absolute right-3 top-1/2 h-4 w-4 -translate-y-1/2 text-indigo-200" />
            </div>
          </div>
          {selectedAssessmentId && (
            <div className="hidden pb-0.5 sm:flex sm:items-center">
              <span className="inline-flex items-center gap-2 rounded-full bg-white/10 px-3 py-1 text-xs font-semibold text-indigo-100 ring-1 ring-inset ring-white/25">
                <span className="h-1.5 w-1.5 rounded-full bg-indigo-300" />
                Live
              </span>
            </div>
          )}
        </div>
      </PageHeader>

      {!selectedAssessmentId && (
        <EmptyState
          icon={Shield}
          title="Select an assessment to begin monitoring"
          description="Choose an assessment from the dropdown above to view live student sessions, violations, and proctoring controls."
        />
      )}

      {selectedAssessmentId && (
        <>
          {/* AI Monitoring Controls */}
          <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
              <div className="flex items-start gap-3.5">
                <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-gradient-to-br from-violet-500 to-indigo-600 text-white shadow-sm shadow-violet-500/20">
                  <Bot className="h-5 w-5" />
                </div>
                <div className="min-w-0">
                  <h3 className="text-sm font-semibold text-gray-900">
                    AI Monitoring Controls
                  </h3>
                  <p className="mt-0.5 text-xs leading-relaxed text-gray-500">
                    Instructor changes are synced to active sessions in real
                    time.
                  </p>
                </div>
              </div>
              <div className="flex items-center gap-2.5">
                <Button
                  variant="success"
                  size="sm"
                  onClick={() => aiToggleMut.mutate({ aiProctoring: true })}
                  disabled={
                    aiToggleMut.isPending || !!proctoringPolicy?.aiProctoring
                  }
                >
                  <Play className="h-3.5 w-3.5" /> Activate
                </Button>
                <Button
                  variant="secondary"
                  size="sm"
                  onClick={() => aiToggleMut.mutate({ aiProctoring: false })}
                  disabled={
                    aiToggleMut.isPending || !proctoringPolicy?.aiProctoring
                  }
                >
                  <MonitorOff className="h-3.5 w-3.5" /> Disable
                </Button>
              </div>
            </div>
          </div>

          {/* Summary Stats */}
          <div
            className={`grid gap-4 ${isAiProctored ? "grid-cols-2 lg:grid-cols-5" : "grid-cols-1 sm:grid-cols-2"}`}
          >
            <StatCard
              icon={Users}
              label="Active Sessions"
              value={totalActive}
              color="indigo"
              colorSoft="bg-indigo-50 text-indigo-600"
              accent="from-indigo-500 to-violet-600"
            />
            <StatCard
              icon={Activity}
              label="In Progress"
              value={inProgress}
              color="blue"
              colorSoft="bg-blue-50 text-blue-600"
              accent="from-blue-500 to-cyan-500"
            />
            {isAiProctored && (
              <StatCard
                icon={AlertTriangle}
                label="High Risk"
                value={highRisk}
                color="red"
                colorSoft="bg-red-50 text-red-600"
                accent="from-red-500 to-rose-500"
              />
            )}
            {isAiProctored && (
              <StatCard
                icon={Eye}
                label="Total Violations"
                value={totalViolations}
                color="yellow"
                colorSoft="bg-amber-50 text-amber-600"
                accent="from-amber-500 to-orange-500"
              />
            )}
            {isAiProctored && (
              <StatCard
                icon={ShieldAlert}
                label="Total Warnings"
                value={totalWarnings}
                color="green"
                colorSoft="bg-emerald-50 text-emerald-600"
                accent="from-emerald-500 to-teal-500"
              />
            )}
          </div>

          {/* Real-time Alert Banner — AI only */}
          {isAiProctored && realtimeAlerts.length > 0 && (
            <AlertBanner
              alerts={realtimeAlerts}
              onClear={() => setRealtimeAlerts([])}
            />
          )}

          {/* Tabs */}
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="inline-flex flex-wrap items-center gap-1 rounded-2xl border border-gray-200 bg-white p-1 shadow-sm">
              {[
                {
                  key: "live",
                  label: "Live Monitor",
                  icon: Eye,
                  count: mergedLiveSessions.length,
                },
                {
                  key: "pending",
                  label: "Pending Approval",
                  icon: Clock,
                  count: pendingSessions.length,
                },
                {
                  key: "blocked",
                  label: "Reattempt & Override",
                  icon: Shield,
                  count: blockedCandidates.length,
                },
                { key: "logs", label: "Violation Logs", icon: History },
              ].map(({ key, label, icon, count }) => (
                <button
                  key={key}
                  onClick={() => setTab(key)}
                  className={`inline-flex items-center gap-2 rounded-xl px-3.5 py-2 text-sm font-medium whitespace-nowrap transition-all ${
                    tab === key
                      ? "bg-indigo-600 text-white shadow-sm shadow-indigo-600/20"
                      : "text-gray-500 hover:bg-gray-50 hover:text-gray-900"
                  }`}
                >
                  {createElement(icon, { className: "h-4 w-4" })}
                  {label}
                  {count !== undefined && (
                    <span
                      className={`rounded-full px-2 py-0.5 text-xs font-semibold ${
                        tab === key
                          ? "bg-white/20 text-white"
                          : "bg-gray-100 text-gray-600"
                      }`}
                    >
                      {count}
                    </span>
                  )}
                </button>
              ))}
            </div>
            {selectedAssessmentId && (
              <span
                className={`inline-flex shrink-0 items-center gap-1.5 rounded-full px-3 py-1.5 text-xs font-semibold ring-1 ring-inset ${
                  proctoringPolicy?.aiProctoring
                    ? "bg-emerald-50 text-emerald-700 ring-emerald-200"
                    : "bg-gray-100 text-gray-600 ring-gray-200"
                }`}
              >
                <Radio
                  className={`h-3.5 w-3.5 ${proctoringPolicy?.aiProctoring ? "text-emerald-500 animate-pulse" : "text-gray-400"}`}
                />
                {proctoringPolicy?.aiProctoring
                  ? "AI Proctoring Active"
                  : "Standard Monitoring"}
              </span>
            )}
          </div>

          {/* Tab Content */}
          {tab === "live" && (
            <>
              <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
                <div className="flex flex-wrap items-center gap-3">
                  <div className="relative min-w-64 flex-1">
                    <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-400" />
                    <input
                      type="text"
                      value={candidateSearch}
                      onChange={(e) => setCandidateSearch(e.target.value)}
                      placeholder="Search student, email, ID, or session"
                      className="w-full rounded-lg border border-gray-300 py-2.5 pl-9 pr-3 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
                    />
                  </div>

                  <select
                    value={statusFilter}
                    onChange={(e) => setStatusFilter(e.target.value)}
                    className="rounded-lg border border-gray-300 px-3.5 py-2.5 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
                  >
                    <option value="all">All status</option>
                    <option value="IN_PROGRESS">In progress</option>
                    <option value="APPROVED">Approved</option>
                    <option value="RECONNECTED">Reconnected</option>
                    <option value="TERMINATED">Terminated</option>
                  </select>

                  {isAiProctored && (
                    <select
                      value={riskFilter}
                      onChange={(e) => setRiskFilter(e.target.value)}
                      className="rounded-lg border border-gray-300 px-3.5 py-2.5 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
                    >
                      <option value="all">All risk</option>
                      <option value="high">High risk (&gt;70%)</option>
                      <option value="medium">Medium risk (41-70%)</option>
                      <option value="low">Low risk (0-40%)</option>
                    </select>
                  )}

                  {isAiProctored && (
                    <label className="inline-flex cursor-pointer items-center gap-2 rounded-lg border border-gray-300 px-3.5 py-2.5 text-sm text-gray-700 hover:bg-gray-50 transition-colors">
                      <input
                        type="checkbox"
                        checked={suspiciousOnly}
                        onChange={(e) => setSuspiciousOnly(e.target.checked)}
                        className="rounded border-gray-300 text-indigo-600 focus:ring-indigo-500"
                      />
                      Suspicious only
                    </label>
                  )}
                </div>
                <p className="mt-3 border-t border-gray-100 pt-3 text-xs text-gray-500">
                  Showing{" "}
                  <span className="font-semibold text-gray-700">
                    {filteredLiveSessions.length}
                  </span>{" "}
                  of{" "}
                  <span className="font-semibold text-gray-700">
                    {mergedLiveSessions.length}
                  </span>{" "}
                  candidates.
                </p>
              </div>

              <LiveMonitorTab
                sessions={filteredLiveSessions}
                loading={loadingLive}
                proctoringPolicy={proctoringPolicy}
                onWarn={(id) => setWarnModalSession(id)}
                onReject={(id) =>
                  setConfirmDialog({
                    action: "reject",
                    sessionId: id,
                    title: "Reject Candidate",
                    message: "Reject this candidate attempt immediately?",
                  })
                }
                onTerminate={(id) =>
                  setConfirmDialog({
                    action: "terminate",
                    sessionId: id,
                    title: "Terminate Session",
                    message: "Are you sure you want to terminate this session?",
                  })
                }
                onFlag={(id) => setFlagModalSession(id)}
                onMarkInvalid={(id) =>
                  setConfirmDialog({
                    action: "markInvalid",
                    sessionId: id,
                    title: "Mark Attempt Invalid",
                    message:
                      "Are you sure you want to mark this attempt as INVALID? This cannot be undone.",
                  })
                }
                onAllowRejoin={(id) =>
                  setConfirmDialog({
                    action: "allowRejoin",
                    sessionId: id,
                    title: "Allow Rejoin",
                    message: "Allow this student to rejoin this assessment?",
                  })
                }
                terminating={terminateMut.isPending}
                rejoining={allowRejoinMut.isPending}
                onExtendTime={(session) =>
                  setExtendTimeDialog(session)
                }
              />
            </>
          )}

          {tab === "pending" && (
            <PendingTab
              sessions={pendingSessions}
              loading={loadingPending}
              onApprove={(id) => approveMut.mutate(id)}
              onReject={(id) =>
                rejectMut.mutate({
                  sessionId: id,
                  reason: "Not approved by instructor",
                })
              }
              approving={approveMut.isPending}
              rejecting={rejectMut.isPending}
            />
          )}

          {tab === "blocked" && (
            <div className="space-y-4">
              <div className="flex items-start gap-3 rounded-2xl border border-red-200 bg-gradient-to-r from-red-50 to-orange-50 px-5 py-4">
                <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-red-100">
                  <ShieldAlert className="h-4.5 w-4.5 text-red-600" />
                </div>
                <div>
                  <h3 className="text-sm font-semibold text-red-800">
                    Reattempt & Override Management Panel
                  </h3>
                  <p className="mt-1 text-xs text-red-700">
                    Review blocked or completed students, inspect violation
                    timeline, and apply instructor override decisions (e.g.
                    allow reattempt).
                  </p>
                </div>
              </div>
              <BlockedTab
                sessions={blockedCandidates}
                logs={assessmentLogs || []}
                actionPending={overrideMut.isPending}
                onViewTimeline={(session) => setTimelineSession(session)}
                onAllow={(sessionId) =>
                  setOverrideDialog({
                    sessionId,
                    action: "ALLOW_REATTEMPT",
                    defaultReason: "Instructor override approved",
                  })
                }
                onDeny={(sessionId) =>
                  setOverrideDialog({
                    sessionId,
                    action: "KEEP_BLOCKED",
                    defaultReason: "Violation confirmed after review",
                  })
                }
              />
            </div>
          )}

          {tab === "logs" && (
            <LogsTab logs={assessmentLogs} loading={loadingLogs} />
          )}
        </>
      )}

      {/* Warn Modal */}
      {warnModalSession && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40">
          <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl">
            <h3 className="text-lg font-semibold mb-3">
              Send Warning to Student
            </h3>
            <textarea
              rows={3}
              className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
              placeholder="Enter warning message..."
              value={warnMessage}
              onChange={(e) => setWarnMessage(e.target.value)}
            />
            <div className="flex justify-end gap-3 mt-4">
              <button
                onClick={() => {
                  setWarnModalSession(null);
                  setWarnMessage("");
                }}
                className="rounded-lg px-4 py-2 text-sm text-gray-600 hover:bg-gray-100"
              >
                Cancel
              </button>
              <button
                onClick={handleSendWarn}
                disabled={!warnMessage.trim() || warnMut.isPending}
                className="inline-flex items-center gap-1.5 rounded-lg bg-yellow-500 px-4 py-2 text-sm font-medium text-white hover:bg-yellow-600 disabled:opacity-50"
              >
                <Send className="h-4 w-4" /> Send Warning
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Flag Modal */}
      {flagModalSession && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40">
          <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl">
            <h3 className="text-lg font-semibold mb-3">
              Flag Suspicious Behavior
            </h3>
            <textarea
              rows={3}
              className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
              placeholder="Describe the suspicious behavior..."
              value={flagReason}
              onChange={(e) => setFlagReason(e.target.value)}
            />
            <div className="flex justify-end gap-3 mt-4">
              <button
                onClick={() => {
                  setFlagModalSession(null);
                  setFlagReason("");
                }}
                className="rounded-lg px-4 py-2 text-sm text-gray-600 hover:bg-gray-100"
              >
                Cancel
              </button>
              <button
                onClick={handleSendFlag}
                disabled={!flagReason.trim() || flagMut.isPending}
                className="inline-flex items-center gap-1.5 rounded-lg bg-orange-500 px-4 py-2 text-sm font-medium text-white hover:bg-orange-600 disabled:opacity-50"
              >
                <Flag className="h-4 w-4" /> Flag Session
              </button>
            </div>
          </div>
        </div>
      )}

      {timelineSession && (
        <ViolationTimelineModal
          session={timelineSession}
          logs={assessmentLogs || []}
          onClose={() => setTimelineSession(null)}
        />
      )}

      <ConfirmDialog
        isOpen={!!confirmDialog}
        onClose={() => setConfirmDialog(null)}
        onConfirm={async () => {
          const cd = confirmDialog;
          setConfirmDialog(null);
          if (cd.action === "reject") {
            rejectMut.mutate({
              sessionId: cd.sessionId,
              reason:
                "Rejected during live monitoring due to suspicious behaviour.",
            });
          } else if (cd.action === "terminate") {
            terminateMut.mutate(cd.sessionId);
          } else if (cd.action === "markInvalid") {
            markInvalidMut.mutate(cd.sessionId);
          } else if (cd.action === "allowRejoin") {
            allowRejoinMut.mutate(cd.sessionId);
          }
        }}
        title={confirmDialog?.title || "Confirm"}
        message={confirmDialog?.message}
        confirmLabel="Confirm"
        variant={confirmDialog?.action === "allowRejoin" ? "primary" : "danger"}
      />

      {overrideDialog && (
        <ConfirmDialog
          isOpen={!!overrideDialog}
          onClose={() => setOverrideDialog(null)}
          onConfirm={async () => {
            const od = overrideDialog;
            setOverrideDialog(null);
            overrideMut.mutate({
              sessionId: od.sessionId,
              action: od.action,
              reason: od.reason || od.defaultReason,
            });
          }}
          title={
            overrideDialog.action === "ALLOW_REATTEMPT"
              ? "Allow Reattempt"
              : "Keep Blocked"
          }
          message={
            overrideDialog.action === "ALLOW_REATTEMPT"
              ? "Add an optional note explaining why this student is being allowed to reattempt."
              : "Provide a reason for keeping this student permanently blocked."
          }
          confirmLabel={
            overrideDialog.action === "ALLOW_REATTEMPT"
              ? "Allow Reattempt"
              : "Keep Blocked"
          }
          variant={
            overrideDialog.action === "ALLOW_REATTEMPT" ? "primary" : "danger"
          }
          inputLabel="Instructor Note"
          inputValue={
            overrideDialog.reason || overrideDialog.defaultReason || ""
          }
          onInputChange={(val) =>
            setOverrideDialog((prev) =>
              prev ? { ...prev, reason: val } : null,
            )
          }
          inputPlaceholder="Enter reason..."
        />
      )}

      {/* Time Extension Dialog */}
      {extendTimeDialog && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40">
          <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl">
            <h3 className="text-lg font-semibold mb-1">Extend Exam Time</h3>
            <p className="text-sm text-gray-500 mb-4">
              Grant extra time for <span className="font-medium text-gray-700">{extendTimeDialog.studentName || 'this student'}</span>
              {' '}(ID: {extendTimeDialog.studentId})
            </p>
            <div className="mb-4">
              <label className="block text-sm font-medium text-gray-700 mb-1">Extension (minutes) *</label>
              <input
                type="number"
                min="1"
                max="480"
                value={extendTimeForm.minutes}
                onChange={(e) => setExtendTimeForm(prev => ({ ...prev, minutes: Number(e.target.value) }))}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
              />
            </div>
            <div className="mb-4">
              <label className="block text-sm font-medium text-gray-700 mb-1">Reason</label>
              <textarea
                rows={2}
                value={extendTimeForm.reason}
                onChange={(e) => setExtendTimeForm(prev => ({ ...prev, reason: e.target.value }))}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
                placeholder="e.g. Technical issue, connectivity..."
              />
            </div>
            <div className="flex justify-end gap-3">
              <button
                onClick={() => { setExtendTimeDialog(null); setExtendTimeForm({ minutes: 15, reason: '' }); }}
                className="rounded-lg px-4 py-2 text-sm text-gray-600 hover:bg-gray-100"
              >
                Cancel
              </button>
              <button
                onClick={() => {
                  if (!extendTimeForm.minutes || extendTimeForm.minutes <= 0) {
                    toast.error('Extension minutes must be a positive number');
                    return;
                  }
                  extendTimeMut.mutate({
                    userId: extendTimeDialog.studentId,
                    minutes: extendTimeForm.minutes,
                    reason: extendTimeForm.reason,
                  });
                }}
                disabled={extendTimeMut.isPending}
                className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-50"
              >
                <Clock className="h-4 w-4" /> {extendTimeMut.isPending ? 'Extending...' : 'Extend Time'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

// ─── Live Monitor Tab ────────────────────────────────────────

function LiveMonitorTab({
  sessions,
  loading,
  proctoringPolicy,
  onWarn,
  onReject,
  onTerminate,
  onFlag,
  onMarkInvalid,
  onAllowRejoin,
  terminating,
  rejoining,
  onExtendTime,
}) {
  if (loading) return <LoadingSpinner />;
  if (!sessions.length)
    return (
      <EmptyState
        icon={Activity}
        title="No active sessions"
        description="Students have not started any proctored sessions for this assessment yet."
      />
    );

  return (
    <div className="space-y-3">
      <div className="flex items-center gap-2.5">
        <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-2.5 py-1 text-[11px] font-semibold text-emerald-700 ring-1 ring-inset ring-emerald-200">
          <span className="h-1.5 w-1.5 rounded-full bg-emerald-500 animate-pulse" />
          LIVE
        </span>
        <p className="text-sm text-gray-500">
          Monitoring{" "}
          <span className="font-semibold text-gray-800">{sessions.length}</span>{" "}
          active session{sessions.length !== 1 ? "s" : ""}
        </p>
      </div>
      <div className="grid gap-5 sm:grid-cols-1 lg:grid-cols-2">
        {sessions.map((s) => (
          <StudentMonitorPanel
            key={s.sessionId}
            session={s}
            proctoringPolicy={proctoringPolicy}
            onWarn={onWarn}
            onReject={onReject}
            onTerminate={onTerminate}
            onFlag={onFlag}
            onMarkInvalid={onMarkInvalid}
            onAllowRejoin={onAllowRejoin}
            terminating={terminating}
            rejoining={rejoining}
            onExtendTime={onExtendTime}
          />
        ))}
      </div>
    </div>
  );
}

// ─── Student Monitor Panel (Core Component) ──────────────────

function StudentMonitorPanel({
  session,
  proctoringPolicy,
  onWarn,
  onReject,
  onTerminate,
  onFlag,
  onMarkInvalid,
  onAllowRejoin,
  terminating,
  rejoining,
  onExtendTime,
}) {
  const s = session;
  const isActive = s.status === "IN_PROGRESS";
  const canAllowRejoin = isBlockedRejoinSession(s);
  const candidateStatus = getCandidateStatus(s);

  const isAiProctored = proctoringPolicy?.aiProctoring !== false;
  const showWebcam = proctoringPolicy?.webcamMonitoring !== false;
  const showScreen = proctoringPolicy?.screenMonitoring !== false;

  const riskScore = normalizeRiskValue(s.riskScore, 0);

  const riskBorderColor = getRiskBorderColor(riskScore);
  const riskTextColor = getRiskTextColor(riskScore);

  // Only render a stream when it is ENABLED by the policy AND the student's
  // device actually has that stream connected (backend reports
  // webcamReady/screenReady and enforces webcam staleness, so disconnected
  // cameras flip to false automatically).
  const webcamActive = showWebcam && Boolean(s.webcamReady);
  const screenActive = showScreen && Boolean(s.screenReady);
  const feedCount = [webcamActive, screenActive].filter(Boolean).length;
  const feedGridClass =
    feedCount === 2
      ? "grid-cols-1 md:grid-cols-2"
      : feedCount === 1
        ? "grid-cols-1 max-w-2xl mx-auto"
        : "hidden";

  const streamLive = s.status === "IN_PROGRESS" || s.status === "RECONNECTED";
  const { webcamFrame, screenFrame } = useLiveFrames(
    s.sessionId,
    streamLive && (webcamActive || screenActive),
  );

  const webcamConnected = Boolean(s.webcamReady);
  const screenConnected = Boolean(s.screenReady);

  return (
    <div
      className={`rounded-2xl border bg-white shadow-sm overflow-hidden transition-shadow hover:shadow-md ${riskBorderColor}`}
    >
      {/* Header: Gradient + Student Info */}
      <div
        className={`relative px-4 py-3.5 ${isAiProctored && riskScore > 40 ? "bg-gradient-to-r from-red-50 to-orange-50" : "bg-gradient-to-r from-indigo-50 to-blue-50"} border-b border-gray-100`}
      >
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-3 min-w-0">
            <div
              className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-sm font-bold shadow-sm ${
                isAiProctored && candidateStatus === "SUSPICIOUS"
                  ? "bg-red-100 text-red-600"
                  : isAiProctored && candidateStatus === "ACTIVE"
                    ? "bg-emerald-100 text-emerald-600"
                    : "bg-indigo-100 text-indigo-600"
              }`}
            >
              {s.studentName?.[0] || "?"}
            </div>
            <div className="min-w-0">
              <p className="font-semibold text-gray-900 text-sm truncate">
                {s.studentName || "Student"}
              </p>
              <p className="text-[11px] text-gray-500 truncate">
                ID: {s.studentId || "—"} &middot; {s.studentEmail || "—"}
              </p>
            </div>
          </div>
          <div className="flex items-center gap-1.5 shrink-0">
            <StatusBadge status={s.status} />
          </div>
        </div>
        <div className="mt-2 flex flex-wrap items-center gap-1.5">
          <CandidateStatusBadge status={candidateStatus} />
          <RiskBadge score={riskScore} />
          {isAiProctored && (
            <span
              className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-medium ${
                s.identityVerified
                  ? "bg-emerald-50 text-emerald-700"
                  : "bg-amber-50 text-amber-700"
              }`}
              title={
                s.identityVerified
                  ? "Identity verified against profile photo at exam start"
                  : "Identity not verified at exam start"
              }
            >
              {s.identityVerified ? (
                <ShieldCheck className="h-2.5 w-2.5" />
              ) : (
                <ShieldAlert className="h-2.5 w-2.5" />
              )}
              ID
            </span>
          )}
          {s.flagged && (
            <span className="inline-flex items-center gap-1 rounded-full bg-orange-100 px-2 py-0.5 text-[10px] font-semibold text-orange-700">
              <Flag className="h-2.5 w-2.5" /> Flagged
            </span>
          )}
          <span
            className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-medium ${
              webcamConnected
                ? "bg-green-50 text-green-700"
                : "bg-gray-100 text-gray-500"
            }`}
          >
            {webcamConnected ? (
              <Wifi className="h-2.5 w-2.5" />
            ) : (
              <WifiOff className="h-2.5 w-2.5" />
            )}
            Cam
          </span>
          <span
            className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-medium ${
              screenConnected
                ? "bg-green-50 text-green-700"
                : "bg-gray-100 text-gray-500"
            }`}
          >
            {screenConnected ? (
              <Wifi className="h-2.5 w-2.5" />
            ) : (
              <WifiOff className="h-2.5 w-2.5" />
            )}
            Screen
          </span>
        </div>
      </div>

      {/* Live Feeds — only streams that are connected AND active are shown.
          Disabled (policy off) or disconnected streams render nothing. */}
      {feedCount > 0 && (
        <div className={`p-3 grid ${feedGridClass} gap-3`}>
          {webcamActive && (
            <div className="space-y-1">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-1 text-xs font-medium text-gray-600">
                  <Camera className="h-3 w-3" />
                  <span>Webcam Feed</span>
                  {isActive && <LiveDot />}
                </div>
              </div>
              <div className="relative aspect-video bg-gray-900 rounded-lg overflow-hidden ring-1 ring-gray-800">
                {webcamFrame ? (
                  <img
                    src={webcamFrame}
                    alt="Student webcam feed"
                    className="h-full w-full object-contain"
                  />
                ) : (
                  <FeedPlaceholder
                    label="Connecting to webcam..."
                    icon={Camera}
                  />
                )}
              </div>
            </div>
          )}

          {screenActive && (
            <div className="space-y-1">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-1 text-xs font-medium text-gray-600">
                  <Monitor className="h-3 w-3" />
                  <span>Screen View</span>
                  {isActive && <LiveDot />}
                </div>
              </div>
              <div className="relative aspect-video bg-gray-900 rounded-lg overflow-hidden ring-1 ring-gray-800">
                {screenFrame ? (
                  <img
                    src={screenFrame}
                    alt="Student screen feed"
                    className="h-full w-full object-contain"
                  />
                ) : (
                  <FeedPlaceholder
                    label="Connecting to screen..."
                    icon={Monitor}
                  />
                )}
              </div>
            </div>
          )}
        </div>
      )}

      {/* Violations Info */}
      {(s.totalViolations > 0 ||
        s.totalWarnings > 0 ||
        s.latestViolationType) && (
        <div className="border-t border-gray-100">
          <div className="px-4 py-2.5">
            <div className="flex items-center justify-between text-xs">
              <div className="flex items-center gap-3">
                <span className="text-gray-500">
                  Violations:{" "}
                  <strong
                    className={
                      s.totalViolations > 0 ? "text-red-600" : "text-gray-800"
                    }
                  >
                    {s.totalViolations || 0}
                  </strong>
                </span>
                <span className="text-gray-500">
                  Warnings:{" "}
                  <strong
                    className={
                      s.totalWarnings > 0 ? "text-amber-600" : "text-gray-800"
                    }
                  >
                    {s.totalWarnings || 0}
                  </strong>
                </span>
                <span className="text-gray-500">
                  Risk:{" "}
                  <strong className={riskTextColor}>
                    {Math.round(riskScore)}%
                  </strong>
                </span>
              </div>
            </div>
            {riskScore > 0 && (
              <div className="mt-1.5 h-1.5 w-full rounded-full bg-gray-100 overflow-hidden">
                <div
                  className={`h-full rounded-full transition-all duration-500 ${
                    riskScore > 70
                      ? "bg-red-500"
                      : riskScore > 40
                        ? "bg-yellow-500"
                        : "bg-green-500"
                  }`}
                  style={{ width: `${Math.min(riskScore, 100)}%` }}
                />
              </div>
            )}
          </div>

          {/* Latest Violation Alert */}
          {s.latestViolationType && (
            <div
              className={`mx-4 mb-2.5 rounded-lg border px-3 py-2 text-xs ${
                s.latestViolationSeverity === "HIGH" ||
                s.latestViolationSeverity === "CRITICAL"
                  ? "bg-red-50 border-red-200"
                  : "bg-amber-50 border-amber-200"
              }`}
            >
              <div className="flex items-center gap-2">
                <SeverityDot severity={s.latestViolationSeverity} />
                <span
                  className={`font-semibold ${
                    s.latestViolationSeverity === "HIGH" ||
                    s.latestViolationSeverity === "CRITICAL"
                      ? "text-red-700"
                      : "text-amber-700"
                  }`}
                >
                  {prettifyViolationType(s.latestViolationType)}
                </span>
                {s.latestViolationAt && (
                  <span className="ml-auto text-gray-400 whitespace-nowrap">
                    {new Date(s.latestViolationAt).toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit', timeZone: 'Asia/Kolkata' })}
                  </span>
                )}
              </div>
              {s.latestViolationDetails && (
                <p className="mt-0.5 text-gray-500 leading-relaxed">
                  {s.latestViolationDetails}
                </p>
              )}
            </div>
          )}
        </div>
      )}

      {/* Action Buttons */}
      <div className="grid grid-cols-2 gap-1.5 px-3 py-3 bg-gray-50/80 border-t border-gray-100 sm:grid-cols-4">
        <button
          onClick={() => onWarn(s.sessionId)}
          className="inline-flex items-center justify-center gap-1 rounded-lg bg-yellow-500 px-2 py-1.5 text-[11px] font-medium text-white hover:bg-yellow-600 transition-colors"
          title="Send warning to student"
        >
          <AlertTriangle className="h-3 w-3" /> Warn
        </button>
        <button
          onClick={() => onReject(s.sessionId)}
          className="inline-flex items-center justify-center gap-1 rounded-lg bg-rose-600 px-2 py-1.5 text-[11px] font-medium text-white hover:bg-rose-700 transition-colors"
          title="Reject this session"
        >
          <XCircle className="h-3 w-3" /> Reject
        </button>
        <button
          onClick={() => onFlag(s.sessionId)}
          disabled={s.flagged}
          className="inline-flex items-center justify-center gap-1 rounded-lg bg-orange-500 px-2 py-1.5 text-[11px] font-medium text-white hover:bg-orange-600 disabled:opacity-40 transition-colors"
          title={s.flagged ? "Already flagged" : "Flag this session"}
        >
          <Flag className="h-3 w-3" /> {s.flagged ? "Flagged" : "Flag"}
        </button>
        <button
          onClick={() => onTerminate(s.sessionId)}
          disabled={terminating}
          className="inline-flex items-center justify-center gap-1 rounded-lg bg-red-500 px-2 py-1.5 text-[11px] font-medium text-white hover:bg-red-600 disabled:opacity-40 transition-colors"
          title="Terminate this session"
        >
          <MonitorOff className="h-3 w-3" /> Terminate
        </button>
        <button
          onClick={() => onMarkInvalid(s.sessionId)}
          disabled={s.status === "INVALIDATED"}
          className="inline-flex items-center justify-center gap-1 rounded-lg bg-gray-700 px-2 py-1.5 text-[11px] font-medium text-white hover:bg-gray-800 disabled:opacity-40 transition-colors"
          title={
            s.status === "INVALIDATED"
              ? "Already invalid"
              : "Mark attempt as invalid"
          }
        >
          <Ban className="h-3 w-3" />{" "}
          {s.status === "INVALIDATED" ? "Invalid" : "Invalidate"}
        </button>
        <button
          onClick={() => onExtendTime && onExtendTime(s)}
          disabled={!onExtendTime || !isActive}
          className="inline-flex items-center justify-center gap-1 rounded-lg bg-blue-600 px-2 py-1.5 text-[11px] font-medium text-white hover:bg-blue-700 disabled:opacity-40 transition-colors"
          title={isActive ? "Extend this student's exam time" : "Only for active sessions"}
        >
          <Clock className="h-3 w-3" /> Extend
        </button>
        <button
          onClick={() => onAllowRejoin(s.sessionId)}
          disabled={!canAllowRejoin || rejoining}
          className="inline-flex items-center justify-center gap-1 rounded-lg bg-emerald-600 px-2 py-1.5 text-[11px] font-medium text-white hover:bg-emerald-700 disabled:opacity-40 transition-colors"
          title={
            canAllowRejoin
              ? "Allow student to rejoin"
              : "Only for blocked terminated sessions"
          }
        >
          <RotateCcw className="h-3 w-3" /> Rejoin
        </button>
      </div>
    </div>
  );
}

// ─── Pending Approval Tab ────────────────────────────────────

function PendingTab({
  sessions,
  loading,
  onApprove,
  onReject,
  approving,
  rejecting,
}) {
  if (loading) return <LoadingSpinner />;
  if (!sessions.length)
    return (
      <EmptyState
        icon={Clock}
        title="No sessions pending approval"
        description="There are no candidate sessions waiting for your approval right now."
      />
    );

  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
      {sessions.map((s) => (
        <div
          key={s.sessionId}
          className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm"
        >
          <div className="flex items-center gap-3 mb-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-full bg-indigo-100 text-indigo-600 font-bold text-sm">
              {s.studentName?.[0] || "?"}
            </div>
            <div>
              <p className="font-medium text-gray-900 text-sm">
                {s.studentName || "Student"}
              </p>
              <p className="text-xs text-gray-500">{s.studentEmail}</p>
              <p className="text-xs text-gray-400">ID: {s.studentId}</p>
            </div>
          </div>
          <div className="flex items-center gap-2 mb-3">
            <StatusBadge status={s.approvalStatus} />
            {s.webcamReady && (
              <Badge variant="green" className="text-[10px]">
                Webcam ready
              </Badge>
            )}
          </div>
          <div className="flex gap-2">
            <Button
              variant="success"
              size="sm"
              className="flex-1"
              onClick={() => onApprove(s.sessionId)}
              disabled={approving}
            >
              <CheckCircle className="h-3.5 w-3.5" /> Approve
            </Button>
            <Button
              variant="danger"
              size="sm"
              className="flex-1"
              onClick={() => onReject(s.sessionId)}
              disabled={rejecting}
            >
              <XCircle className="h-3.5 w-3.5" /> Reject
            </Button>
          </div>
        </div>
      ))}
    </div>
  );
}

function BlockedTab({
  sessions,
  logs,
  actionPending,
  onAllow,
  onDeny,
  onViewTimeline,
}) {
  if (!sessions.length)
    return (
      <EmptyState
        icon={Shield}
        title="No blocked students"
        description="There are no blocked, terminated, or completed candidates awaiting an override decision."
      />
    );

  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
      {sessions.map((session) => (
        <div
          key={session.sessionId}
          className="rounded-2xl border border-red-200 bg-white p-5 shadow-sm"
        >
          <div className="mb-3 flex items-start justify-between gap-2">
            <div>
              <p className="text-sm font-semibold text-gray-900">
                {session.studentName || "Student"}
              </p>
              <p className="text-xs text-gray-500">
                ID: {session.studentId || "N/A"}
              </p>
              <p className="mt-1 text-xs text-gray-500">
                Session: {session.sessionId}
              </p>
            </div>
            <StatusBadge status={session.status || "TERMINATED"} />
          </div>

          <div className="mb-4 rounded-lg border border-red-100 bg-red-50 px-3 py-2 text-xs text-red-700">
            <p className="font-semibold">
              {String(session.status || "").toUpperCase() === "COMPLETED"
                ? "Assessment Completed"
                : "Block Reason"}
            </p>
            <p className="mt-1 break-words">
              {String(session.status || "").toUpperCase() === "COMPLETED"
                ? "This attempt was auto-submitted/completed. Allow a reattempt if the student is eligible."
                : session.rejectionReason || "Violation threshold crossed"}
            </p>
            <p className="mt-1 text-[11px] text-red-600">
              Current status: {session.status || "TERMINATED"}
            </p>
            <p className="mt-1 text-[11px] text-red-600">
              Violation history entries:{" "}
              {
                logs.filter(
                  (entry) =>
                    String(entry?.studentId || "") ===
                    String(session.studentId || ""),
                ).length
              }
            </p>
          </div>

          <div className="grid grid-cols-1 gap-2">
            <Button
              variant="outline"
              size="sm"
              onClick={() => onViewTimeline(session)}
            >
              <BarChart3 className="h-3.5 w-3.5" /> View Violation Timeline
            </Button>

            <div className="grid grid-cols-2 gap-2">
              <Button
                variant="success"
                size="sm"
                onClick={() => onAllow(session.sessionId)}
                disabled={actionPending}
              >
                <CheckCircle className="h-3.5 w-3.5" /> Allow Reattempt
              </Button>
              <Button
                variant="danger"
                size="sm"
                onClick={() => onDeny(session.sessionId)}
                disabled={actionPending}
              >
                <XCircle className="h-3.5 w-3.5" /> Deny Permanently
              </Button>
            </div>
          </div>
        </div>
      ))}
    </div>
  );
}

function ViolationTimelineModal({ session, logs, onClose }) {
  const timeline = (logs || [])
    .filter(
      (entry) =>
        String(entry?.studentId || "") === String(session?.studentId || ""),
    )
    .sort(
      (a, b) =>
        new Date(a?.timestamp || 0).getTime() -
        new Date(b?.timestamp || 0).getTime(),
    );

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4">
      <div className="w-full max-w-3xl rounded-xl bg-white shadow-xl">
        <div className="flex items-center justify-between border-b border-gray-200 px-4 py-3">
          <div>
            <h3 className="text-sm font-semibold text-gray-900">
              Violation Timeline
            </h3>
            <p className="text-xs text-gray-500">
              {session?.studentName || "Student"} • Session {session?.sessionId}
            </p>
          </div>
          <button
            onClick={onClose}
            className="rounded-lg px-3 py-1.5 text-xs text-gray-600 hover:bg-gray-100"
          >
            Close
          </button>
        </div>
        <div className="max-h-[65dvh] space-y-2 overflow-auto p-4">
          {!timeline.length && (
            <p className="text-xs text-gray-500">
              No violations recorded for this student in current assessment
              logs.
            </p>
          )}
          {timeline.map((item, idx) => (
            <div
              key={`${item?.violationType || "event"}-${item?.timestamp || idx}`}
              className="rounded-lg border border-gray-200 bg-gray-50 px-3 py-2 text-xs"
            >
              <div className="flex items-center justify-between gap-2">
                <span className="font-semibold text-gray-800">
                  {prettifyViolationType(item?.violationType)}
                </span>
                <span className="text-gray-500">
                  {item?.timestamp
                    ? new Date(item.timestamp).toLocaleString('en-US', { year: 'numeric', month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit', timeZone: 'Asia/Kolkata' })
                    : "N/A"}
                </span>
              </div>
              <p className="mt-1 text-gray-600">
                {formatEventDetails(item?.details)}
              </p>
              <p className="mt-1 text-[11px] text-gray-500">
                Severity: {item?.severity || "N/A"}
              </p>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}

// ─── Violation Logs Tab ──────────────────────────────────────

function LogsTab({ logs, loading }) {
  if (loading) return <LoadingSpinner />;
  const violations = logs || [];
  if (!violations.length)
    return (
      <EmptyState
        icon={History}
        title="No violation logs"
        description="No violations have been recorded for this assessment."
      />
    );

  return (
    <div className="rounded-2xl border border-gray-200 bg-white overflow-hidden">
      <div className="overflow-auto max-h-150">
        <table className="min-w-full divide-y divide-gray-100">
          <thead className="bg-gray-50 sticky top-0">
            <tr>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">
                Student
              </th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">
                Severity
              </th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">
                Type
              </th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">
                Details
              </th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">
                Confidence
              </th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">
                Time
              </th>
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-50">
            {violations.map((v, i) => (
              <tr
                key={`${v.violationType}-${v.timestamp || i}`}
                className="hover:bg-gray-50"
              >
                <td className="px-4 py-2 text-xs">
                  <div>
                    <span className="font-medium text-gray-800">
                      {v.studentName || "—"}
                    </span>
                    {v.studentId && (
                      <span className="ml-1 text-gray-400">#{v.studentId}</span>
                    )}
                  </div>
                </td>
                <td className="px-4 py-2 text-xs">
                  <div className="flex items-center gap-1.5">
                    <SeverityDot severity={v.severity} />
                    <span className="font-medium">{v.severity}</span>
                  </div>
                </td>
                <td className="px-4 py-2 text-xs font-mono text-gray-700">
                  {v.violationType}
                </td>
                <td className="px-4 py-2 text-xs text-gray-600 max-w-xs truncate">
                  {formatEventDetails(v.details)}
                </td>
                <td className="px-4 py-2 text-xs text-gray-600">
                  {v.confidence == null
                    ? "—"
                    : `${(v.confidence * 100).toFixed(0)}%`}
                </td>
                <td className="px-4 py-2 text-xs text-gray-400 whitespace-nowrap">
                  {v.timestamp
                    ? new Date(v.timestamp).toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit', timeZone: 'Asia/Kolkata' })
                    : "—"}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

// ─── Real-time Alert Banner ──────────────────────────────────

function AlertBanner({ alerts, onClear }) {
  const latestAlerts = alerts.slice(0, 5);

  return (
    <div className="overflow-hidden rounded-2xl border border-red-200 bg-white shadow-sm">
      <div className="flex items-center justify-between border-b border-red-100 bg-red-50 px-4 py-2.5">
        <div className="flex items-center gap-2 text-sm font-medium text-red-800">
          <span className="flex h-6 w-6 items-center justify-center rounded-full bg-red-100">
            <AlertTriangle className="h-3.5 w-3.5 text-red-600" />
          </span>
          Real-time Alerts ({alerts.length})
        </div>
        <button
          onClick={onClear}
          className="text-xs font-medium text-red-600 hover:text-red-800 underline underline-offset-2"
        >
          Clear
        </button>
      </div>
      <div className="max-h-40 divide-y divide-gray-100 overflow-auto">
        {latestAlerts.map((alert) => (
          <div
            key={alert.id}
            className="flex items-center gap-3 px-4 py-2 text-xs"
          >
            <SeverityDot severity={alert.severity} />
            <span className="font-semibold text-gray-800">
              {alert.studentName}
            </span>
            <Badge variant="red" className="text-[10px]">
              {alert.violationLabel ||
                prettifyViolationType(alert.violationType)}
            </Badge>
            <span className="flex-1 truncate text-gray-500">
              {alert.details}
            </span>
            <span className="whitespace-nowrap text-gray-400">
              {alert.timestamp.toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit', timeZone: 'Asia/Kolkata' })}
            </span>
          </div>
        ))}
      </div>
    </div>
  );
}

// ─── Tiny UI Helpers ─────────────────────────────────────────

// Polls the backend `latest-frame` cache for a session while it is live and
// monitoring is enabled, and returns the latest webcam/screen frames as data
// URIs. Returns null for a stream that has not produced a frame yet.
function useLiveFrames(sessionId, active) {
  const [frames, setFrames] = useState({ webcam: null, screen: null });

  useEffect(() => {
    if (!sessionId || !active) return undefined;

    let cancelled = false;
    const load = async () => {
      try {
        const data = await getLatestFrame(sessionId);
        if (cancelled || !data) return;
        const prefix = "data:image/jpeg;base64,";
        setFrames((prev) => ({
          webcam: data.frame ? `${prefix}${data.frame}` : prev.webcam,
          screen: data.screenFrame ? `${prefix}${data.screenFrame}` : prev.screen,
        }));
      } catch {
        /* session ended or no frames cached yet — keep last frames */
      }
    };

    load();
    const id = setInterval(load, 2500);
    return () => {
      cancelled = true;
      clearInterval(id);
    };
  }, [sessionId, active]);

  return frames;
}

function FeedPlaceholder({ label, icon }) {
  return (
    <div className="flex flex-col items-center justify-center h-full text-gray-500">
      {createElement(icon, { className: "h-8 w-8 mb-1 text-gray-600" })}
      <span className="text-[10px] text-gray-400">{label}</span>
    </div>
  );
}

function LiveDot() {
  return (
    <span className="relative flex h-2 w-2 ml-1">
      <span className="animate-ping absolute inline-flex h-full w-full rounded-full bg-green-400 opacity-75" />
      <span className="relative inline-flex rounded-full h-2 w-2 bg-green-500" />
    </span>
  );
}

function StatusBadge({ status }) {
  const colors = {
    PENDING: "bg-yellow-100 text-yellow-700",
    PENDING_APPROVAL: "bg-yellow-100 text-yellow-700",
    APPROVED: "bg-green-100 text-green-700",
    IN_PROGRESS: "bg-blue-100 text-blue-700",
    COMPLETED: "bg-gray-100 text-gray-600",
    ENDED: "bg-gray-100 text-gray-600",
    REJECTED: "bg-red-100 text-red-700",
    TERMINATED: "bg-red-100 text-red-700",
    BLOCKED: "bg-red-100 text-red-700",
    INVALIDATED: "bg-gray-800 text-white",
  };
  return (
    <span
      className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-semibold ${
        colors[status] || "bg-gray-100 text-gray-600"
      }`}
    >
      {status}
    </span>
  );
}

function CandidateStatusBadge({ status }) {
  const color =
    status === "SUSPICIOUS"
      ? "bg-red-100 text-red-700"
      : "bg-green-100 text-green-700";
  return (
    <span
      className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-semibold ${color}`}
    >
      {status}
    </span>
  );
}

function RiskBadge({ score }) {
  let color = "text-green-600 bg-green-50";
  if (score > 70) color = "text-red-600 bg-red-50";
  else if (score > 40) color = "text-yellow-600 bg-yellow-50";
  return (
    <span
      className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-bold ${color}`}
    >
      Risk: {score ?? 0}%
    </span>
  );
}

function SeverityDot({ severity }) {
  const colorMap = {
    CRITICAL: "bg-red-500",
    HIGH: "bg-orange-500",
    MEDIUM: "bg-yellow-500",
  };
  const color = colorMap[severity] || "bg-blue-400";
  return <span className={`inline-block h-2 w-2 rounded-full ${color}`} />;
}
