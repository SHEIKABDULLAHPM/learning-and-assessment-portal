import { useState, useCallback, useMemo, useEffect, useRef } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import toast from "react-hot-toast";
import {
  getMonitorSessions,
  rejectCandidate,
  warnStudent,
  terminateSession,
  flagSession,
  markSessionInvalid,
  overrideSession,
  getAllAssessmentLogs,
  getAllAssessmentSummary,
} from "../../../features/proctoring/proctoringService";
import {
  getMyAssessments,
  getScopeProctoringPolicy,
  updateScopeProctoringPolicy,
  grantTimeExtension,
} from "../../../features/assessment/assessmentService";
import useWebSocket from "../../../hooks/useWebSocket";
import useCourseLevelFilters from "./useCourseLevelFilters";
import {
  normalizeRiskValue,
  normalizeCountValue,
  isBlockedRejoinSession,
  normalizeSessionPatch,
  normalizeSeverityLevel,
  prettifyViolationType,
} from "./monitorUtils";

// ── Constants ──────────────────────────────────────────────
const ACTIVE_MONITOR_STATUSES = new Set([
  "APPROVED",
  "IN_PROGRESS",
  "RECONNECTED",
]);

/**
 * Live Monitoring has no per-assessment selector any more, but the broker still only
 * publishes per-assessment topics, so the client subscribes to the topics of the scope
 * it is showing. That has to be bounded: an instructor with hundreds of papers would
 * otherwise open one STOMP connection with hundreds of SUBSCRIBE frames, each of which
 * costs the server an ownership lookup. Sessions already carrying traffic are subscribed
 * first, then the rest of the scope, capped here. Everything beyond the cap still arrives
 * through the 2.5s/6s polling below — realtime is an optimisation, not the only path.
 */
const MAX_WS_TOPIC_ASSESSMENTS = 20;

// ── Hook ───────────────────────────────────────────────────
export default function useMonitorData(initialTab = "live") {
  const queryClient = useQueryClient();
  const [tab, setTab] = useState(initialTab);
  const [liveSessionPatches, setLiveSessionPatches] = useState({});
  const [realtimeAlertPool, setRealtimeAlertPool] = useState([]);
  const [refreshing, setRefreshing] = useState(false);

  // Course/level scope shared by every monitoring subsection: it narrows the assessment
  // list, and therefore everything selected from it. Ids are numeric and sent to the
  // backend, which matches them against each assessment's own course/level FKs. There is
  // no per-assessment selector any more — the scope IS the selection.
  const courseLevelFilters = useCourseLevelFilters();
  const { courseId, levelId } = courseLevelFilters;
  const scopeKey = `${courseId ?? ""}:${levelId ?? ""}`;

  // Push callbacks are stable, so they read the live scope through a ref rather than
  // being rebuilt (and re-subscribed) whenever a filter changes.
  const scopeKeyRef = useRef(scopeKey);
  scopeKeyRef.current = scopeKey;

  // ── Queries (all keyed by scope) ─────────────────────────
  const { data: assessments = [] } = useQuery({
    queryKey: ["my-assessments", courseId, levelId],
    queryFn: () => getMyAssessments(courseId, levelId),
    refetchOnWindowFocus: false,
  });

  const { data: liveSessions = [], isLoading: loadingLive } = useQuery({
    queryKey: ["monitor-sessions", courseId, levelId],
    queryFn: () => getMonitorSessions(null, courseId, levelId),
    refetchInterval: 2500,
  });

  const { data: assessmentLogs, isLoading: loadingLogs } = useQuery({
    queryKey: ["assessment-logs", courseId, levelId],
    queryFn: () => getAllAssessmentLogs(courseId, levelId),
    // The summary polls every 5s; keep the rows on a slower cadence so the
    // durable-total banner and the table cannot drift apart for long.
    refetchInterval: 10000,
  });

  const { data: proctoringPolicy } = useQuery({
    queryKey: ["monitoring-scope-policy", courseId, levelId],
    queryFn: () => getScopeProctoringPolicy(courseId, levelId),
    refetchInterval: 4000,
  });

  const { data: assessmentSummary } = useQuery({
    // The Reattempt tab lists ONLY actionable Resume rows, so it fetches the
    // backend-filtered variant (candidates pre-narrowed to resumeEligible).
    // Every other tab keeps the full-scope summary — aggregates must never
    // shrink just because one page hides ineligible cards.
    queryKey: ["assessment-summary", courseId, levelId, tab === "blocked" ? "resumable" : "all"],
    queryFn: () => getAllAssessmentSummary(courseId, levelId, tab === "blocked"),
    refetchInterval: 5000,
  });

  const isAiProctored = proctoringPolicy?.aiProctoring !== false;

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

  // Alerts are tagged with the scope that produced them and filtered at render, so
  // changing Course/Level hides the old scope's alerts without a setState-in-effect.
  const pushRealtimeAlerts = useCallback((next) => {
    const key = scopeKeyRef.current;
    setRealtimeAlertPool((prev) => {
      const inScope = prev.filter((a) => a.scopeKey === key);
      const known = new Set(inScope.map((a) => a.id));
      const tagged = next.map((a) => ({ ...a, scopeKey: key }));
      return [...tagged.filter((a) => !known.has(a.id)), ...inScope].slice(0, 50);
    });
  }, []);

  const realtimeAlerts = useMemo(
    () => realtimeAlertPool.filter((a) => a.scopeKey === scopeKey),
    [realtimeAlertPool, scopeKey],
  );

  const clearRealtimeAlerts = useCallback(() => {
    const key = scopeKeyRef.current;
    setRealtimeAlertPool((prev) => prev.filter((a) => a.scopeKey !== key));
  }, []);

  // ── Merged live sessions ─────────────────────────────────
  const mergedLiveSessions = useMemo(() => {
    const mergedMap = {};
    liveSessions.forEach((session) => {
      if (!session?.sessionId) return;
      mergedMap[session.sessionId] = normalizeSessionPatch(session, {}, { stripReadiness: false });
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
  // `blocked` is computed server-side by isRejoinBlockedTermination — the exact
  // predicate that gates POST /sessions/{id}/override — so trust it instead of
  // re-deriving blocked-ness from status/reason locally. Local re-derivation
  // diverged in both directions: null-reason TERMINATED sessions (blocked) were
  // hidden, while COMPLETED/INVALIDATED/ENDED rows with non-blocking reasons
  // and already-resumed (INSTRUCTOR_REJOIN_ALLOWED) rows were shown although
  // every Resume click on them can only 400.
  const blockedCandidates = useMemo(() => {
    const candidates = Array.isArray(assessmentSummary?.candidates)
      ? assessmentSummary.candidates
      : [];
    // Backend pre-filters to resumeEligible on the Reattempt tab; this second
    // gate keeps ineligible cards hidden even if the data arrived unfiltered.
    // `!== false` (not `=== true`) so a missing field degrades to the old
    // blocked-only behavior instead of an empty page.
    return candidates.filter(
      (candidate) => candidate?.blocked === true && candidate?.resumeEligible !== false,
    );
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
            event === "SESSION_TERMINATED" || event === "SESSION_BLOCKED"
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
              event === "SESSION_TERMINATED" || event === "SESSION_BLOCKED"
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

  // Topics of the assessments actually carrying traffic in this scope come first, then
  // the rest of the scope, capped. Derived as a joined string so a 2.5s poll that merely
  // reorders the same ids does not rebuild (and re-run the diff over) the subscription
  // list — only a real membership change does.
  const wsScopeKey = useMemo(() => {
    const seen = new Set();
    const ids = [];
    const push = (id) => {
      if (id == null || id === "") return;
      const key = String(id);
      if (seen.has(key)) return;
      seen.add(key);
      ids.push(key);
    };
    mergedLiveSessions.forEach((s) => push(s.assessmentId));
    assessments.forEach((a) => push(a.assessmentId));
    return ids.slice(0, MAX_WS_TOPIC_ASSESSMENTS).join(",");
  }, [mergedLiveSessions, assessments]);

  const wsSubscriptions = useMemo(() => {
    if (!wsScopeKey) return [];
    const subs = [];
    wsScopeKey.split(",").forEach((id) => {
      subs.push({
        destination: `/topic/proctoring/assessment/${id}/live`,
        callback: handleLiveStreamEvent,
      });
      subs.push({
        destination: `/topic/proctoring/assessment/${id}/alerts`,
        callback: handleAlert,
      });
    });
    return subs;
  }, [wsScopeKey, handleAlert, handleLiveStreamEvent]);

  useWebSocket({
    enabled: wsSubscriptions.length > 0,
    subscriptions: wsSubscriptions,
  });

  // ── Invalidate helper ────────────────────────────────────
  // monitoring-results (Students Report table) rides along so result-affecting
  // actions (override, cancel/remove booking, verdicts) never leave it stale.
  const invalidateAll = useCallback(() => {
    queryClient.invalidateQueries({ queryKey: ["monitor-sessions"] });
    queryClient.invalidateQueries({ queryKey: ["assessment-summary"] });
    queryClient.invalidateQueries({ queryKey: ["assessment-logs"] });
    queryClient.invalidateQueries({ queryKey: ["monitoring-scope-policy"] });
    queryClient.invalidateQueries({ queryKey: ["monitoring-results"] });
  }, [queryClient]);

  const handleRefresh = useCallback(async () => {
    if (refreshing) return;
    setRefreshing(true);
    try {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ["monitor-sessions"], refetchType: "all" }),
        queryClient.invalidateQueries({ queryKey: ["assessment-summary"], refetchType: "all" }),
        queryClient.invalidateQueries({ queryKey: ["assessment-logs"], refetchType: "all" }),
        queryClient.invalidateQueries({ queryKey: ["monitoring-scope-policy"], refetchType: "all" }),
        queryClient.invalidateQueries({ queryKey: ["monitoring-results"], refetchType: "all" }),
      ]);
    } finally {
      setTimeout(() => setRefreshing(false), 400);
    }
  }, [queryClient, refreshing]);

  // ── Mutations ────────────────────────────────────────────
  const rejectMut = useMutation({
    mutationFn: ({ sessionId, reason }) => rejectCandidate(sessionId, reason),
    onSuccess: () => { toast.success("Candidate rejected"); invalidateAll(); },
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
      // Two-person approval: the first call only records PENDING_APPROVAL and the
      // session stays live until a second instructor confirms — do not paint it
      // INVALIDATED locally in that case.
      if (result?.status === "PENDING_APPROVAL") {
        toast.success(result?.message || "Second approver required — invalidation pending");
      } else {
        if (result?.sessionId) {
          mergeLiveSessionPatch({
            sessionId: result.sessionId,
            status: "INVALIDATED",
            timestamp: new Date().toISOString(),
          });
        }
        toast.success("Session marked as invalid");
      }
      invalidateAll();
    },
    onError: (e) => toast.error(e.response?.data?.message || "Failed to mark invalid"),
  });

  // Single RESUME override (V062): the same session/attempt resumes, reason-only.
  const overrideMut = useMutation({
    mutationFn: ({ sessionId, reason }) => overrideSession(sessionId, reason),
    onSuccess: (result) => {
      toast.success(result?.message || "Session resumed");
      invalidateAll();
    },
    onError: (e) => toast.error(e.response?.data?.message || "Override action failed"),
  });

  // One toggle applies to every unlocked assessment in the current Course/Level scope —
  // there is no single-assessment AI switch left to drive.
  const aiToggleMut = useMutation({
    mutationFn: ({ aiProctoring }) =>
      updateScopeProctoringPolicy(courseId, levelId, { aiProctoring }),
    onSuccess: (_, vars) => {
      toast.success(
        vars.aiProctoring
          ? "AI monitoring activated for the scope"
          : "AI monitoring disabled for the scope",
      );
      queryClient.invalidateQueries({
        queryKey: ["monitoring-scope-policy", courseId, levelId],
      });
      invalidateAll();
    },
    onError: (e) => toast.error(e.response?.data?.message || "Failed to update AI monitoring setting"),
  });

  // The extension target is the SESSION's own assessment (sessions from several papers
  // are listed together now), so the caller passes it in with the student.
  const extendTimeMut = useMutation({
    mutationFn: ({ assessmentId, userId, minutes, reason }) =>
      grantTimeExtension(assessmentId, {
        userId,
        extensionMinutes: minutes,
        reason: reason || "Instructor extension during monitoring",
      }),
    onSuccess: () => { toast.success("Time extension granted"); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || "Failed to grant extension"),
  });

  // ── Stats ────────────────────────────────────────────────
  const totalActive = mergedLiveSessions.length;
  // A RECONNECTED session is just as live as an IN_PROGRESS one — counting only the
  // latter hid students from the header stat for the rest of the exam after a blip.
  const inProgress = mergedLiveSessions.filter((s) =>
    ACTIVE_MONITOR_STATUSES.has(String(s.status || "").toUpperCase()),
  ).length;
  // Alive but silent: the heartbeat has gone stale and the backend will terminate it
  // at the policy timeout if the student does not come back. Shown separately so a
  // temporary network drop is never mistaken for an exit.
  const disconnected = mergedLiveSessions.filter(
    (s) =>
      String(s.lifecycleState || "").toUpperCase() === "TEMPORARILY_DISCONNECTED" ||
      String(s.connectionState || "").toUpperCase() === "DISCONNECTED",
  ).length;
  const highRisk = mergedLiveSessions.filter((s) => normalizeRiskValue(s.riskScore, 0) > 70).length;
  const totalViolations = mergedLiveSessions.reduce(
    (sum, s) => sum + normalizeCountValue(s.totalViolations, 0), 0,
  );
  const totalWarnings = mergedLiveSessions.reduce(
    (sum, s) => sum + normalizeCountValue(s.totalWarnings, 0), 0,
  );

  return {
    // Scope (Course/Level). There is deliberately no per-assessment selection any more —
    // the scope is the selection, and every query above is already keyed by it.
    assessments,
    courseLevelFilters,
    scope: { courseId, levelId },
    proctoringPolicy,
    isAiProctored,
    assessmentSummary,

    // Tab
    tab,
    setTab,

    // Data
    liveSessions,
    loadingLive,
    mergedLiveSessions,
    assessmentLogs,
    loadingLogs,
    blockedCandidates,

    // Realtime
    realtimeAlerts,
    clearRealtimeAlerts,
    liveSessionPatches,
    mergeLiveSessionPatch,

    // Stats
    totalActive,
    inProgress,
    disconnected,
    highRisk,
    totalViolations,
    totalWarnings,

    // Refresh
    refreshing,
    handleRefresh,

    // Mutations
    rejectMut,
    warnMut,
    terminateMut,
    flagMut,
    markInvalidMut,
    overrideMut,
    aiToggleMut,
    extendTimeMut,

    // Helpers
    invalidateAll,
  };
}
