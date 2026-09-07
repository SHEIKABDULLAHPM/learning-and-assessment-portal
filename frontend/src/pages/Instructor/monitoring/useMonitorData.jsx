import { useState, useCallback, useMemo, useEffect, useRef } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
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
  getAllAssessmentLogs,
  getAssessmentSummary,
  getAllAssessmentSummary,
} from "../../../features/proctoring/proctoringService";
import {
  getMyAssessments,
  getAssessmentProctoringPolicy,
  updateAssessmentProctoringPolicy,
  grantTimeExtension,
} from "../../../features/assessment/assessmentService";
import useWebSocket from "../../../hooks/useWebSocket";

// ── Constants ──────────────────────────────────────────────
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

// ── Shared helpers ─────────────────────────────────────────
export function normalizeRiskValue(value, fallback = 0) {
  const parsed = Number(value);
  if (Number.isFinite(parsed)) return parsed;
  return fallback;
}

export function normalizeCountValue(value, fallback = 0) {
  const parsed = Number(value);
  if (Number.isFinite(parsed)) return parsed;
  return fallback;
}

export function isBlockedRejoinSession(session) {
  if (!session) return false;
  if (String(session.status || "").toUpperCase() === "BLOCKED") return true;
  if (
    String(session.status || "").toUpperCase() === "RECONNECTED" &&
    session.rejoinAllowed
  )
    return true;
  const reason = String(
    session?.terminationReason || session?.rejectionReason || session?.reason,
  );
  return REJOIN_BLOCK_REASONS.has(reason);
}

export function normalizeSessionPatch(patch = {}, previous = {}) {
  const { webcamReady: _webcamReady, screenReady: _screenReady, ...patchRest } =
    patch || {};
  return {
    ...previous,
    ...patchRest,
    sessionId: patchRest.sessionId || previous.sessionId,
    riskScore: normalizeRiskValue(
      patchRest.riskScore,
      normalizeRiskValue(previous.riskScore, 0),
    ),
  };
}

export function normalizeSeverityLevel(severity) {
  const raw = String(severity || "").toUpperCase();
  if (raw === "CRITICAL" || raw === "HIGH") return "HIGH";
  if (raw === "MEDIUM") return "MEDIUM";
  return "LOW";
}

export function prettifyViolationType(type) {
  if (!type) return "Unknown";
  return String(type)
    .replace(/[_-]+/g, " ")
    .toLowerCase()
    .replace(/^\w/, (c) => c.toUpperCase());
}

export function formatEventDetails(details) {
  if (!details) return "—";
  try {
    const parsed = JSON.parse(details);
    if (parsed?.message) return parsed.message;
  } catch {
    // details may be plain text
  }
  return details;
}

export function getRiskBorderColor(score) {
  if (score > 70) return "border-red-400 ring-2 ring-red-100";
  if (score > 40) return "border-yellow-400 ring-1 ring-yellow-100";
  return "border-gray-200";
}

export function getRiskTextColor(score) {
  if (score > 70) return "text-red-600";
  if (score > 40) return "text-yellow-600";
  return "text-green-600";
}

export function getCandidateStatus(session) {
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

export function StatusBadge({ status }) {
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
    RECONNECTED: "bg-blue-100 text-blue-700",
  };
  return (
    <span
      className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-semibold ${colors[status] || "bg-gray-100 text-gray-600"}`}
    >
      {status || "UNKNOWN"}
    </span>
  );
}

// ── Hook ───────────────────────────────────────────────────
export default function useMonitorData(initialTab = "live") {
  const queryClient = useQueryClient();
  const [selectedAssessmentId, setSelectedAssessmentId] = useState("");
  const [tab, setTab] = useState(initialTab);
  const [liveSessionPatches, setLiveSessionPatches] = useState({});
  const [realtimeAlerts, setRealtimeAlerts] = useState([]);
  const [refreshing, setRefreshing] = useState(false);

  // ── Queries ──────────────────────────────────────────────
  const { data: assessments = [] } = useQuery({
    queryKey: ["my-assessments"],
    queryFn: getMyAssessments,
  });

  const { data: pendingSessions = [], isLoading: loadingPending } = useQuery({
    queryKey: ["pending-sessions", selectedAssessmentId],
    queryFn: () => getPendingSessions(selectedAssessmentId || null),
    refetchInterval: 6000,
  });

  const { data: liveSessions = [], isLoading: loadingLive } = useQuery({
    queryKey: ["monitor-sessions", selectedAssessmentId],
    queryFn: () => getMonitorSessions(selectedAssessmentId || null),
    refetchInterval: 2500,
  });

  const { data: assessmentLogs, isLoading: loadingLogs } = useQuery({
    queryKey: ["assessment-logs", selectedAssessmentId],
    queryFn: () => selectedAssessmentId ? getAssessmentLogs(selectedAssessmentId) : getAllAssessmentLogs(),
  });

  const { data: proctoringPolicy } = useQuery({
    queryKey: ["assessment-proctoring-policy", selectedAssessmentId],
    queryFn: () => getAssessmentProctoringPolicy(selectedAssessmentId),
    enabled: !!selectedAssessmentId,
    refetchInterval: 4000,
  });

  const { data: assessmentSummary } = useQuery({
    queryKey: ["assessment-summary", selectedAssessmentId],
    queryFn: () => selectedAssessmentId ? getAssessmentSummary(selectedAssessmentId) : getAllAssessmentSummary(),
    refetchInterval: 5000,
  });

  const isAiProctored = proctoringPolicy?.aiProctoring !== false;
  const isAiProctoredRef = useRef(isAiProctored);
  isAiProctoredRef.current = isAiProctored;

  // ── WebSocket merge helpers ──────────────────────────────
  const mergeLiveSessionPatch = useCallback((patch) => {
    const sessionId = patch?.sessionId;
    if (!sessionId) return;
    setLiveSessionPatches((prev) => {
      const existing = prev[sessionId] || {};
      const merged = normalizeSessionPatch(patch, existing);
      return { ...prev, [sessionId]: merged };
    });
  }, []);

  const pushRealtimeAlerts = useCallback((next) => {
    setRealtimeAlerts((prev) => {
      const known = new Set(prev.map((a) => a.id));
      return [...next.filter((a) => !known.has(a.id)), ...prev].slice(0, 50);
    });
  }, []);

  // ── Merged live sessions ─────────────────────────────────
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

  // Clean stale patches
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

  // ── Blocked candidates ───────────────────────────────────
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

  // ── WebSocket handlers ───────────────────────────────────
  const handleAlert = useCallback(
    (data) => {
      const event = String(data?.event || data?.eventType || "").toUpperCase();

      if (event === "WARNING" || event === "SESSION_WARNING") {
        mergeLiveSessionPatch({
          sessionId: data.sessionId,
          riskScore: data.riskScore,
          totalWarnings: data.totalWarnings,
          totalViolations: data.totalViolations,
          timestamp: data.timestamp || data.at,
        });
        pushRealtimeAlerts([
          {
            id: `${data.sessionId}-warn-${data.timestamp || data.at || Date.now()}`,
            sessionId: data.sessionId,
            studentName: data.studentName || "Candidate",
            severity: "LOW",
            violationLabel: "Instructor Warning",
            details: data.message || "Warning from instructor",
            timestamp: new Date(data.timestamp || data.at || Date.now()),
          },
        ]);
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
        pushRealtimeAlerts(newAlerts);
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
        pushRealtimeAlerts([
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
        ]);
      }
    },
    [mergeLiveSessionPatch, pushRealtimeAlerts],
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

  // ── Invalidate helper ────────────────────────────────────
  const invalidateAll = useCallback(() => {
    queryClient.invalidateQueries({ queryKey: ["pending-sessions"] });
    queryClient.invalidateQueries({ queryKey: ["monitor-sessions"] });
    queryClient.invalidateQueries({ queryKey: ["assessment-summary"] });
    queryClient.invalidateQueries({ queryKey: ["assessment-logs"] });
    queryClient.invalidateQueries({ queryKey: ["assessment-proctoring-policy"] });
    queryClient.invalidateQueries({ queryKey: ["webcam-frame"] });
  }, [queryClient]);

  const handleRefresh = useCallback(async () => {
    if (refreshing) return;
    setRefreshing(true);
    try {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ["pending-sessions"], refetchType: "all" }),
        queryClient.invalidateQueries({ queryKey: ["monitor-sessions"], refetchType: "all" }),
        queryClient.invalidateQueries({ queryKey: ["assessment-summary"], refetchType: "all" }),
        queryClient.invalidateQueries({ queryKey: ["assessment-logs"], refetchType: "all" }),
        queryClient.invalidateQueries({ queryKey: ["assessment-proctoring-policy"], refetchType: "all" }),
        queryClient.invalidateQueries({ queryKey: ["webcam-frame"], refetchType: "active" }),
      ]);
    } finally {
      setTimeout(() => setRefreshing(false), 400);
    }
  }, [queryClient, refreshing]);

  // ── Mutations ────────────────────────────────────────────
  const approveMut = useMutation({
    mutationFn: approveSession,
    onSuccess: () => { toast.success("Session approved"); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || "Approval failed"),
  });

  const rejectMut = useMutation({
    mutationFn: ({ sessionId, reason }) => rejectSession(sessionId, reason),
    onSuccess: () => { toast.success("Session rejected"); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || "Rejection failed"),
  });

  const warnMut = useMutation({
    mutationFn: ({ sessionId, message }) => warnStudent(sessionId, message),
    onSuccess: () => { toast.success("Warning sent"); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || "Failed to send warning"),
  });

  const terminateMut = useMutation({
    mutationFn: terminateSession,
    onSuccess: (result) => {
      if (result?.sessionId) {
        mergeLiveSessionPatch({
          sessionId: result.sessionId,
          status: "TERMINATED",
          timestamp: new Date().toISOString(),
        });
      }
      toast.success("Session terminated");
      invalidateAll();
    },
    onError: (e) => toast.error(e.response?.data?.message || "Termination failed"),
  });

  const flagMut = useMutation({
    mutationFn: ({ sessionId, reason }) => flagSession(sessionId, reason),
    onSuccess: () => { toast.success("Session flagged"); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || "Flagging failed"),
  });

  const markInvalidMut = useMutation({
    mutationFn: markSessionInvalid,
    onSuccess: (result) => {
      if (result?.sessionId) {
        mergeLiveSessionPatch({
          sessionId: result.sessionId,
          status: "INVALIDATED",
          timestamp: new Date().toISOString(),
        });
      }
      toast.success("Session marked as invalid");
      invalidateAll();
    },
    onError: (e) => toast.error(e.response?.data?.message || "Failed to mark invalid"),
  });

  const allowRejoinMut = useMutation({
    mutationFn: allowSessionRejoin,
    onSuccess: (result) => { toast.success(result?.message || "Student rejoin allowed"); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || "Failed to allow rejoin"),
  });

  const overrideMut = useMutation({
    mutationFn: ({ sessionId, action, reason }) => overrideSession(sessionId, action, reason),
    onSuccess: (_, vars) => {
      toast.success(vars.action === "ALLOW_REATTEMPT" ? "Reattempt allowed" : "Session remains blocked");
      invalidateAll();
    },
    onError: (e) => toast.error(e.response?.data?.message || "Override action failed"),
  });

  const aiToggleMut = useMutation({
    mutationFn: ({ aiProctoring }) =>
      updateAssessmentProctoringPolicy(selectedAssessmentId, { aiProctoring }),
    onSuccess: (_, vars) => {
      toast.success(vars.aiProctoring ? "AI monitoring activated" : "AI monitoring disabled");
      queryClient.invalidateQueries({ queryKey: ["assessment-proctoring-policy", selectedAssessmentId] });
      invalidateAll();
    },
    onError: (e) => toast.error(e.response?.data?.message || "Failed to update AI monitoring setting"),
  });

  const extendTimeMut = useMutation({
    mutationFn: ({ userId, minutes, reason }) =>
      grantTimeExtension(selectedAssessmentId, {
        userId,
        extensionMinutes: minutes,
        reason: reason || "Instructor extension during monitoring",
      }),
    onSuccess: () => { toast.success("Time extension granted"); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || "Failed to grant extension"),
  });

  // ── Stats ────────────────────────────────────────────────
  const totalActive = mergedLiveSessions.length;
  const inProgress = mergedLiveSessions.filter((s) => s.status === "IN_PROGRESS").length;
  const highRisk = mergedLiveSessions.filter((s) => normalizeRiskValue(s.riskScore, 0) > 70).length;
  const totalViolations = mergedLiveSessions.reduce(
    (sum, s) => sum + normalizeCountValue(s.totalViolations, 0), 0,
  );
  const totalWarnings = mergedLiveSessions.reduce(
    (sum, s) => sum + normalizeCountValue(s.totalWarnings, 0), 0,
  );

  return {
    // Assessment
    selectedAssessmentId,
    setSelectedAssessmentId,
    assessments,
    proctoringPolicy,
    isAiProctored,
    assessmentSummary,

    // Tab
    tab,
    setTab,

    // Data
    pendingSessions,
    loadingPending,
    liveSessions,
    loadingLive,
    mergedLiveSessions,
    assessmentLogs,
    loadingLogs,
    blockedCandidates,

    // Realtime
    realtimeAlerts,
    setRealtimeAlerts,
    liveSessionPatches,
    mergeLiveSessionPatch,

    // Stats
    totalActive,
    inProgress,
    highRisk,
    totalViolations,
    totalWarnings,

    // Refresh
    refreshing,
    handleRefresh,

    // Mutations
    approveMut,
    rejectMut,
    warnMut,
    terminateMut,
    flagMut,
    markInvalidMut,
    allowRejoinMut,
    overrideMut,
    aiToggleMut,
    extendTimeMut,

    // Helpers
    invalidateAll,
  };
}
