<<<<<<< Updated upstream
import { createElement, useState, useCallback, useMemo, useEffect } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Shield, Users, AlertTriangle, CheckCircle, XCircle,
  Eye, Send, MonitorOff, RefreshCw, Clock, Camera, Monitor,
  Wifi, WifiOff, Activity, Flag, Ban, Play, BarChart3, FileText
} from 'lucide-react';
import toast from 'react-hot-toast';
import {
  getPendingSessions,
  getMonitorSessions,
  approveSession,
  rejectSession,
  warnStudent,
  terminateSession,
  flagSession,
  markSessionInvalid,
  getAssessmentLogs,
  getAssessmentSummary,
  getLatestFrame,
} from '../../features/proctoring/proctoringService';
import { getAllAssessments } from '../../features/assessment/assessmentService';
import useWebSocket from '../../hooks/useWebSocket';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';

const FRAME_POLL_INTERVAL = 1800; // poll frames every 1.8 seconds
const ACTIVE_MONITOR_STATUSES = new Set(['APPROVED', 'IN_PROGRESS', 'RECONNECTED']);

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
    riskScore: normalizeRiskValue(patch.riskScore, normalizeRiskValue(previous.riskScore, 0)),
    totalViolations: normalizeCountValue(patch.totalViolations, normalizeCountValue(previous.totalViolations, 0)),
    totalWarnings: normalizeCountValue(patch.totalWarnings, normalizeCountValue(previous.totalWarnings, 0)),
    timestamp: patch.timestamp || patch.at || previous.timestamp || previous.at,
  };
}

const ALERT_VIOLATION_LABELS = {
  MULTIPLE_PERSON_DETECTED: 'Multiple faces',
  MULTIPLE_FACES_DETECTED: 'Multiple faces',
  MULTIPLE_FACE_DETECTED: 'Multiple faces',
  MOBILE_PHONE_DETECTED: 'Phone detected',
  PHONE_DETECTED: 'Phone detected',
  BOOK_DETECTED: 'Book or notes detected',
  SECOND_DEVICE_DETECTED: 'Second device detected',
  SUSPICIOUS_OBJECT_DETECTED: 'Suspicious object detected',
  LOOKING_AWAY: 'Looking away',
  EYES_CLOSED: 'Eyes closed',
  SUSPICIOUS_BEHAVIOR_PATTERN: 'Suspicious behavior pattern',
  NOISE_DETECTED: 'Suspicious noise',
  VOICE_ACTIVITY_DETECTED: 'Background voice activity',
  MULTIPLE_SPEAKERS_DETECTED: 'Multiple speakers',
  TAB_SWITCH: 'Tab switch',
  TAB_SWITCH_DETECTED: 'Tab switch',
  'tab-switch': 'Tab switch',
};

function normalizeSeverityLevel(severity) {
  const raw = String(severity || '').toUpperCase();
  if (raw === 'CRITICAL' || raw === 'HIGH') return 'HIGH';
  if (raw === 'MEDIUM') return 'MEDIUM';
  return 'LOW';
}

function prettifyViolationType(type) {
  if (!type) return 'Unknown';
  if (ALERT_VIOLATION_LABELS[type]) return ALERT_VIOLATION_LABELS[type];
  return String(type).replace(/[_-]+/g, ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase());
}

function isWarningEvent(eventType, severity) {
  const type = String(eventType || '').toUpperCase();
  const level = String(severity || '').toUpperCase();
  return type.startsWith('WARNING_') || level === 'LOW';
}

function extractPattern(details, fallbackType) {
  try {
    const parsed = JSON.parse(details || '{}');
    if (parsed?.pattern) return String(parsed.pattern);
  } catch {
    // details may be plain text
  }
  return prettifyViolationType(fallbackType);
}

function formatEventDetails(details) {
  if (!details) return '—';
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
  if (session?.flagged || risk > 70 || session?.latestViolationType) return 'SUSPICIOUS';
  if (session?.status === 'IN_PROGRESS' || session?.status === 'APPROVED' || session?.status === 'RECONNECTED') return 'ACTIVE';
  return session?.status || 'UNKNOWN';
}

function getRiskBorderColor(score) {
  if (score > 70) return 'border-red-400 ring-2 ring-red-100';
  if (score > 40) return 'border-yellow-400 ring-1 ring-yellow-100';
  return 'border-gray-200';
}

function getRiskTextColor(score) {
  if (score > 70) return 'text-red-600';
  if (score > 40) return 'text-yellow-600';
  return 'text-green-600';
}

export default function FacultyMonitorDashboard() {
  const queryClient = useQueryClient();
  const [selectedAssessmentId, setSelectedAssessmentId] = useState('');
  const [tab, setTab] = useState('live'); // 'pending' | 'live' | 'logs' | 'analytics'
  const [warnModalSession, setWarnModalSession] = useState(null);
  const [warnMessage, setWarnMessage] = useState('');
  const [flagModalSession, setFlagModalSession] = useState(null);
  const [flagReason, setFlagReason] = useState('');
  const [realtimeAlerts, setRealtimeAlerts] = useState([]);
  const [riskFilter, setRiskFilter] = useState('all');
  const [statusFilter, setStatusFilter] = useState('all');
  const [suspiciousOnly, setSuspiciousOnly] = useState(false);
  const [candidateSearch, setCandidateSearch] = useState('');
  const [liveSessionPatches, setLiveSessionPatches] = useState({});

  // ── Fetch assessments for dropdown ──────────────────────────
  const { data: assessments = [] } = useQuery({
    queryKey: ['all-assessments'],
    queryFn: getAllAssessments,
  });

  // ── Pending sessions ────────────────────────────────────────
  const { data: pendingSessions = [], isLoading: loadingPending } = useQuery({
    queryKey: ['pending-sessions', selectedAssessmentId],
    queryFn: () => getPendingSessions(selectedAssessmentId),
    enabled: !!selectedAssessmentId,
    refetchInterval: 6000,
  });

  // ── Live monitored sessions ─────────────────────────────────
  const { data: liveSessions = [], isLoading: loadingLive } = useQuery({
    queryKey: ['monitor-sessions', selectedAssessmentId],
    queryFn: () => getMonitorSessions(selectedAssessmentId),
    enabled: !!selectedAssessmentId,
    refetchInterval: 2500,
  });

  // ── Assessment logs ─────────────────────────────────────────
  const { data: assessmentLogs, isLoading: loadingLogs } = useQuery({
    queryKey: ['assessment-logs', selectedAssessmentId],
    queryFn: () => getAssessmentLogs(selectedAssessmentId),
    enabled: !!selectedAssessmentId && (tab === 'logs' || tab === 'analytics'),
  });

  const { data: assessmentSummary } = useQuery({
    queryKey: ['assessment-summary', selectedAssessmentId],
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
      const status = String(s?.status || '').toUpperCase();
      return !status || ACTIVE_MONITOR_STATUSES.has(status);
    });
  }, [liveSessions, liveSessionPatches]);

  // ── WebSocket real-time updates + alerts ────────────────────
  const handleAlert = useCallback((data) => {
    if (data.event === 'ALERT' && data.violations?.length > 0) {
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

      const newAlerts = data.violations.map((v) => ({
        id: `${data.sessionId}-${Date.now()}-${Math.random()}`,
        sessionId: data.sessionId,
        studentName: data.studentName,
        studentId: data.studentId,
        severity: normalizeSeverityLevel(v.severity),
        violationLabel: prettifyViolationType(v.violationType),
        ...v,
        timestamp: new Date(v.timestamp || data.timestamp || data.at || Date.now()),
      }));
      setRealtimeAlerts((prev) => [...newAlerts, ...prev].slice(0, 50));
    }
  }, [mergeLiveSessionPatch]);

  const handleLiveStreamEvent = useCallback((payload) => {
    if (!payload?.sessionId) return;
    mergeLiveSessionPatch(payload);
  }, [mergeLiveSessionPatch]);

  const wsSubscriptions = useMemo(() => {
    if (!selectedAssessmentId) return [];
    return [
      {
        destination: `/topic/proctoring/assessment/${selectedAssessmentId}/pending`,
        callback: () => queryClient.invalidateQueries({ queryKey: ['pending-sessions', selectedAssessmentId] }),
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

  useWebSocket({ enabled: !!selectedAssessmentId, subscriptions: wsSubscriptions });

  // ── Mutations ───────────────────────────────────────────────
  const invalidateAll = () => {
    queryClient.invalidateQueries({ queryKey: ['pending-sessions'] });
    queryClient.invalidateQueries({ queryKey: ['monitor-sessions'] });
    queryClient.invalidateQueries({ queryKey: ['assessment-summary'] });
    queryClient.invalidateQueries({ queryKey: ['assessment-logs'] });
  };

  const approveMut = useMutation({
    mutationFn: approveSession,
    onSuccess: () => { toast.success('Session approved'); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || 'Approval failed'),
  });

  const rejectMut = useMutation({
    mutationFn: ({ sessionId, reason }) => rejectSession(sessionId, reason),
    onSuccess: () => { toast.success('Session rejected'); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || 'Rejection failed'),
  });

  const warnMut = useMutation({
    mutationFn: ({ sessionId, message }) => warnStudent(sessionId, message),
    onSuccess: () => { toast.success('Warning sent'); setWarnModalSession(null); setWarnMessage(''); },
    onError: (e) => toast.error(e.response?.data?.message || 'Failed to send warning'),
  });

  const terminateMut = useMutation({
    mutationFn: terminateSession,
    onSuccess: (result) => {
      const sid = result?.sessionId;
      if (sid) {
        mergeLiveSessionPatch({
          sessionId: sid,
          status: 'TERMINATED',
          timestamp: new Date().toISOString(),
        });
      }
      toast.success('Session terminated');
      invalidateAll();
    },
    onError: (e) => toast.error(e.response?.data?.message || 'Termination failed'),
  });

  const flagMut = useMutation({
    mutationFn: ({ sessionId, reason }) => flagSession(sessionId, reason),
    onSuccess: () => { toast.success('Session flagged'); setFlagModalSession(null); setFlagReason(''); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || 'Flagging failed'),
  });

  const markInvalidMut = useMutation({
    mutationFn: markSessionInvalid,
    onSuccess: (result) => {
      const sid = result?.sessionId;
      if (sid) {
        mergeLiveSessionPatch({
          sessionId: sid,
          status: 'INVALIDATED',
          timestamp: new Date().toISOString(),
        });
      }
      toast.success('Session marked as invalid');
      invalidateAll();
    },
    onError: (e) => toast.error(e.response?.data?.message || 'Failed to mark invalid'),
  });

  const handleSendWarn = useCallback(() => {
    if (!warnModalSession || !warnMessage.trim()) return;
    warnMut.mutate({ sessionId: warnModalSession, message: warnMessage.trim() });
  }, [warnModalSession, warnMessage, warnMut]);

  const handleSendFlag = useCallback(() => {
    if (!flagModalSession || !flagReason.trim()) return;
    flagMut.mutate({ sessionId: flagModalSession, reason: flagReason.trim() });
  }, [flagModalSession, flagReason, flagMut]);

  // ── Stats ───────────────────────────────────────────────────
  const totalActive = mergedLiveSessions.length;
  const inProgress = mergedLiveSessions.filter((s) => s.status === 'IN_PROGRESS').length;
  const highRisk = mergedLiveSessions.filter((s) => normalizeRiskValue(s.riskScore, 0) > 70).length;
  const totalViolations = mergedLiveSessions.reduce((sum, s) => sum + normalizeCountValue(s.totalViolations, 0), 0);
  const totalWarnings = mergedLiveSessions.reduce((sum, s) => sum + normalizeCountValue(s.totalWarnings, 0), 0);

  const filteredLiveSessions = useMemo(() => {
    return mergedLiveSessions.filter((s) => {
      const risk = normalizeRiskValue(s.riskScore, 0);
      const statusOk = statusFilter === 'all' || s.status === statusFilter;

      const riskOk =
        riskFilter === 'all'
          ? true
          : riskFilter === 'high'
          ? risk > 70
          : riskFilter === 'medium'
          ? risk > 40 && risk <= 70
          : risk <= 40;

      const suspicious = Boolean(
        s.flagged ||
        risk > 70 ||
        (s.totalViolations || 0) > 0 ||
        s.latestViolationType
      );

      const suspiciousOk = suspiciousOnly ? suspicious : true;

      const query = candidateSearch.trim().toLowerCase();
      const searchOk =
        !query ||
        String(s.studentName || '').toLowerCase().includes(query) ||
        String(s.studentEmail || '').toLowerCase().includes(query) ||
        String(s.studentId || '').toLowerCase().includes(query) ||
        String(s.sessionId || '').toLowerCase().includes(query);

      return statusOk && riskOk && suspiciousOk && searchOk;
    });
  }, [mergedLiveSessions, riskFilter, statusFilter, suspiciousOnly, candidateSearch]);

  const analytics = useMemo(() => {
    const logs = assessmentLogs || [];
    const bySeverity = { HIGH: 0, MEDIUM: 0, LOW: 0 };
    const byType = {};
    const byPattern = {};
    const byMinute = {};
    const byStudent = {};
    let warningEvents = 0;
    let violationEvents = 0;

    logs.forEach((v) => {
      const severity = normalizeSeverityLevel(v.severity);
      const typeLabel = prettifyViolationType(v.violationType);
      const warning = isWarningEvent(v.violationType, v.severity);
      const pattern = extractPattern(v.details, v.violationType);
      bySeverity[severity] = (bySeverity[severity] || 0) + 1;
      byType[typeLabel] = (byType[typeLabel] || 0) + 1;
      byPattern[pattern] = (byPattern[pattern] || 0) + 1;
      if (warning) warningEvents += 1;
      else violationEvents += 1;

      const t = v.timestamp ? new Date(v.timestamp) : null;
      if (t && !Number.isNaN(t.getTime())) {
        const minuteKey = `${t.getHours().toString().padStart(2, '0')}:${t.getMinutes().toString().padStart(2, '0')}`;
        byMinute[minuteKey] = (byMinute[minuteKey] || 0) + 1;
      }

      const studentKey = String(v.studentId || 'unknown');
      const studentName = v.studentName || 'Unknown';
      if (!byStudent[studentKey]) {
        byStudent[studentKey] = {
          studentId: v.studentId,
          studentName,
          violations: 0,
          warnings: 0,
          highSeverity: 0,
          lastViolationAt: v.timestamp || null,
          riskScore: 0,
        };
      }
      if (warning) {
        byStudent[studentKey].warnings += 1;
      } else {
        byStudent[studentKey].violations += 1;
      }
      if (severity === 'HIGH') byStudent[studentKey].highSeverity += 1;
      if (v.timestamp && (!byStudent[studentKey].lastViolationAt || v.timestamp > byStudent[studentKey].lastViolationAt)) {
        byStudent[studentKey].lastViolationAt = v.timestamp;
      }
    });

    mergedLiveSessions.forEach((s) => {
      const key = String(s.studentId || 'unknown');
      if (!byStudent[key]) {
        byStudent[key] = {
          studentId: s.studentId,
          studentName: s.studentName || 'Unknown',
          violations: 0,
          warnings: Number(s.totalWarnings || 0),
          highSeverity: 0,
          lastViolationAt: s.latestViolationAt || null,
          riskScore: Number(s.riskScore || 0),
          status: s.status || 'UNKNOWN',
        };
      } else {
        byStudent[key].riskScore = Number(s.riskScore || 0);
        byStudent[key].warnings = Math.max(byStudent[key].warnings || 0, Number(s.totalWarnings || 0));
        byStudent[key].status = s.status || byStudent[key].status || 'UNKNOWN';
      }
    });

    const summaryCandidates = Array.isArray(assessmentSummary?.candidates) ? assessmentSummary.candidates : [];
    summaryCandidates.forEach((s) => {
      const key = String(s.studentId || `session-${s.sessionId}` || 'unknown');
      if (!byStudent[key]) {
        byStudent[key] = {
          studentId: s.studentId,
          studentName: s.studentName || 'Unknown',
          violations: Number(s.totalViolations || 0),
          warnings: Number(s.totalWarnings || 0),
          highSeverity: 0,
          lastViolationAt: s.endedAt || s.lastFrameAt || s.lastHeartbeatAt || null,
          riskScore: Number(s.riskScore || 0),
          status: s.status || 'UNKNOWN',
        };
      } else {
        byStudent[key].violations = Math.max(byStudent[key].violations || 0, Number(s.totalViolations || 0));
        byStudent[key].warnings = Math.max(byStudent[key].warnings || 0, Number(s.totalWarnings || 0));
        byStudent[key].riskScore = Math.max(byStudent[key].riskScore || 0, Number(s.riskScore || 0));
        byStudent[key].status = s.status || byStudent[key].status || 'UNKNOWN';
      }
    });

    const timeline = Object.entries(byMinute)
      .map(([minute, count]) => ({ minute, count }))
      .sort((a, b) => a.minute.localeCompare(b.minute));

    const studentRows = Object.values(byStudent)
      .sort((a, b) => (b.riskScore || 0) - (a.riskScore || 0) || (b.violations || 0) - (a.violations || 0));

    const topTypes = Object.entries(byType)
      .map(([type, count]) => ({ type, count }))
      .sort((a, b) => b.count - a.count)
      .slice(0, 5);

    const topPatterns = Object.entries(byPattern)
      .map(([pattern, count]) => ({ pattern, count }))
      .sort((a, b) => b.count - a.count)
      .slice(0, 5);

    return {
      totalEvents: Number(assessmentSummary?.totalEvents ?? logs.length),
      totalViolations: Number(assessmentSummary?.totalViolations ?? violationEvents),
      totalWarnings: Number(assessmentSummary?.totalWarnings ?? warningEvents),
      bySeverity,
      timeline,
      studentRows,
      topTypes,
      topPatterns,
      statusCounts: assessmentSummary?.statusCounts || {},
      averageRiskScore: Number(assessmentSummary?.averageRiskScore ?? 0),
      maxRiskScore: Number(assessmentSummary?.maxRiskScore ?? 0),
    };
  }, [assessmentLogs, mergedLiveSessions, assessmentSummary]);

  return (
    <div className="space-y-6">
      <PageHeader
        title="Faculty Monitoring Dashboard"
        subtitle="Monitor all students in real time during assessments"
        icon={Shield}
      />

      {/* Assessment Selector + Stats */}
      <div className="flex flex-wrap items-center gap-4">
        <select
          className="rounded-lg border border-gray-300 bg-white px-4 py-2 text-sm shadow-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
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

        {selectedAssessmentId && (
          <button
            onClick={invalidateAll}
            className="inline-flex items-center gap-1.5 rounded-lg bg-gray-100 px-3 py-2 text-sm hover:bg-gray-200"
          >
            <RefreshCw className="h-4 w-4" /> Refresh
          </button>
        )}
      </div>

      {!selectedAssessmentId && (
        <div className="text-center py-20 text-gray-500">
          <Shield className="mx-auto h-12 w-12 mb-4 text-gray-300" />
          <p>Select an assessment to begin monitoring.</p>
        </div>
      )}

      {selectedAssessmentId && (
        <>
          {/* Summary Stats */}
          <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
            <StatCard icon={Users} label="Active Sessions" value={totalActive} color="indigo" />
            <StatCard icon={Activity} label="In Progress" value={inProgress} color="blue" />
            <StatCard icon={AlertTriangle} label="High Risk" value={highRisk} color="red" />
            <StatCard icon={Eye} label="Total Violations" value={totalViolations} color="yellow" />
            <StatCard icon={AlertTriangle} label="Total Warnings" value={totalWarnings} color="green" />
          </div>

          {/* Real-time Alert Banner */}
          {realtimeAlerts.length > 0 && (
            <AlertBanner alerts={realtimeAlerts} onClear={() => setRealtimeAlerts([])} />
          )}

          {/* Tabs */}
          <div className="border-b border-gray-200">
            <nav className="flex -mb-px space-x-8">
              {[
                { key: 'live', label: 'Live Monitor', icon: Eye, count: mergedLiveSessions.length },
                { key: 'pending', label: 'Pending Approval', icon: Clock, count: pendingSessions.length },
                { key: 'logs', label: 'Violation Logs', icon: AlertTriangle },
                { key: 'analytics', label: 'Analytics', icon: BarChart3 },
              ].map(({ key, label, icon, count }) => (
                <button
                  key={key}
                  onClick={() => setTab(key)}
                  className={`inline-flex items-center gap-2 py-3 px-1 border-b-2 text-sm font-medium ${
                    tab === key
                      ? 'border-indigo-500 text-indigo-600'
                      : 'border-transparent text-gray-500 hover:border-gray-300 hover:text-gray-700'
                  }`}
                >
                  {createElement(icon, { className: 'h-4 w-4' })}
                  {label}
                  {count !== undefined && (
                    <span className="ml-1 rounded-full bg-gray-100 px-2 py-0.5 text-xs font-medium text-gray-600">
                      {count}
                    </span>
                  )}
                </button>
              ))}
            </nav>
          </div>

          {/* Tab Content */}
          {tab === 'live' && (
            <>
              <div className="rounded-xl border border-gray-200 bg-white p-3 shadow-sm">
                <div className="flex flex-wrap items-center gap-2">
                  <input
                    type="text"
                    value={candidateSearch}
                    onChange={(e) => setCandidateSearch(e.target.value)}
                    placeholder="Search student, email, ID, or session"
                    className="min-w-64 flex-1 rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
                  />

                  <select
                    value={statusFilter}
                    onChange={(e) => setStatusFilter(e.target.value)}
                    className="rounded-lg border border-gray-300 px-3 py-2 text-sm"
                  >
                    <option value="all">All status</option>
                    <option value="IN_PROGRESS">In progress</option>
                    <option value="APPROVED">Approved</option>
                    <option value="RECONNECTED">Reconnected</option>
                  </select>

                  <select
                    value={riskFilter}
                    onChange={(e) => setRiskFilter(e.target.value)}
                    className="rounded-lg border border-gray-300 px-3 py-2 text-sm"
                  >
                    <option value="all">All risk</option>
                    <option value="high">High risk (&gt;70%)</option>
                    <option value="medium">Medium risk (41-70%)</option>
                    <option value="low">Low risk (0-40%)</option>
                  </select>

                  <label className="inline-flex items-center gap-2 rounded-lg border border-gray-300 px-3 py-2 text-sm text-gray-700">
                    <input
                      type="checkbox"
                      checked={suspiciousOnly}
                      onChange={(e) => setSuspiciousOnly(e.target.checked)}
                    />
                    Suspicious only
                  </label>
                </div>
                <p className="mt-2 text-xs text-gray-500">
                  Showing {filteredLiveSessions.length} of {mergedLiveSessions.length} candidates.
                </p>
              </div>

              <LiveMonitorTab
                sessions={filteredLiveSessions}
                loading={loadingLive}
                onWarn={(id) => setWarnModalSession(id)}
                onReject={(id) => {
                  if (globalThis.confirm('Reject this candidate attempt immediately?')) {
                    rejectMut.mutate({ sessionId: id, reason: 'Rejected during live monitoring due to suspicious behaviour.' });
                  }
                }}
                onTerminate={(id) => {
                  if (globalThis.confirm('Are you sure you want to terminate this session?')) {
                    terminateMut.mutate(id);
                  }
                }}
                onFlag={(id) => setFlagModalSession(id)}
                onMarkInvalid={(id) => {
                  if (globalThis.confirm('Are you sure you want to mark this attempt as INVALID? This cannot be undone.')) {
                    markInvalidMut.mutate(id);
                  }
                }}
                terminating={terminateMut.isPending}
              />
            </>
          )}

          {tab === 'pending' && (
            <PendingTab
              sessions={pendingSessions}
              loading={loadingPending}
              onApprove={(id) => approveMut.mutate(id)}
              onReject={(id) => rejectMut.mutate({ sessionId: id, reason: 'Not approved by faculty' })}
              approving={approveMut.isPending}
              rejecting={rejectMut.isPending}
            />
          )}

          {tab === 'logs' && (
            <LogsTab logs={assessmentLogs} loading={loadingLogs} />
          )}

          {tab === 'analytics' && (
            <AnalyticsTab analytics={analytics} loading={loadingLogs} selectedAssessmentId={selectedAssessmentId} />
          )}
        </>
      )}

      {/* Warn Modal */}
      {warnModalSession && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40">
          <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl">
            <h3 className="text-lg font-semibold mb-3">Send Warning to Student</h3>
            <textarea
              rows={3}
              className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
              placeholder="Enter warning message..."
              value={warnMessage}
              onChange={(e) => setWarnMessage(e.target.value)}
            />
            <div className="flex justify-end gap-3 mt-4">
              <button
                onClick={() => { setWarnModalSession(null); setWarnMessage(''); }}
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
            <h3 className="text-lg font-semibold mb-3">Flag Suspicious Behavior</h3>
            <textarea
              rows={3}
              className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
              placeholder="Describe the suspicious behavior..."
              value={flagReason}
              onChange={(e) => setFlagReason(e.target.value)}
            />
            <div className="flex justify-end gap-3 mt-4">
              <button
                onClick={() => { setFlagModalSession(null); setFlagReason(''); }}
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
    </div>
  );
}

// ─── Live Monitor Tab ────────────────────────────────────────

function LiveMonitorTab({ sessions, loading, onWarn, onReject, onTerminate, onFlag, onMarkInvalid, terminating }) {
  if (loading) return <LoadingSpinner />;
  if (!sessions.length) return <EmptyState message="No active proctored sessions." />;

  return (
    <div className="grid gap-5 sm:grid-cols-1 lg:grid-cols-2 xl:grid-cols-2">
      {sessions.map((s) => (
        <StudentMonitorPanel
          key={s.sessionId}
          session={s}
          onWarn={onWarn}
          onReject={onReject}
          onTerminate={onTerminate}
          onFlag={onFlag}
          onMarkInvalid={onMarkInvalid}
          terminating={terminating}
        />
      ))}
    </div>
  );
}

// ─── Student Monitor Panel (Core Component) ──────────────────

function StudentMonitorPanel({ session, onWarn, onReject, onTerminate, onFlag, onMarkInvalid, terminating }) {
  const s = session;
  const isActive = s.status === 'IN_PROGRESS';
  const candidateStatus = getCandidateStatus(s);
  const [showPlayback, setShowPlayback] = useState(false);
  const [playbackIndex, setPlaybackIndex] = useState(0);
  const [isPlaying, setIsPlaying] = useState(false);
  const [frameHistory, setFrameHistory] = useState([]);

  // Poll webcam frame
  const { data: webcamData } = useQuery({
    queryKey: ['webcam-frame', s.sessionId],
    queryFn: async () => {
      try {
        const data = await getLatestFrame(s.sessionId);
        if (data?.frame) {
          const now = Date.now();
          setFrameHistory((prev) => {
            const last = prev[prev.length - 1];
            if (last?.frame === data.frame) return prev;
            const next = [...prev, { frame: data.frame, timestamp: now }];
            return next.length > 120 ? next.slice(next.length - 120) : next;
          });
        }
        return data;
      } catch {
        return null;
      }
    },
    refetchInterval: isActive ? FRAME_POLL_INTERVAL : false,
    enabled: isActive,
    retry: false,
    refetchOnWindowFocus: false,
    staleTime: FRAME_POLL_INTERVAL,
  });

  useEffect(() => {
    if (!showPlayback || !isPlaying) return;

    const interval = window.setInterval(() => {
      const max = frameHistory.length - 1;
      if (max <= 0) {
        setIsPlaying(false);
        return;
      }

      setPlaybackIndex((current) => {
        if (current >= max) {
          setIsPlaying(false);
          return max;
        }
        return current + 1;
      });
    }, 500);

    return () => window.clearInterval(interval);
  }, [showPlayback, isPlaying, frameHistory.length]);

  const riskColor = getRiskBorderColor(s.riskScore);
  const playbackFrame = frameHistory[playbackIndex];
  const hasPlayback = frameHistory.length > 1;

  return (
    <div className={`rounded-xl border bg-white shadow-sm overflow-hidden ${riskColor}`}>
      {/* Header: Student Info */}
      <div className="flex items-center justify-between px-4 py-3 bg-gray-50 border-b border-gray-100">
        <div className="flex items-center gap-3">
          <div className="flex h-10 w-10 items-center justify-center rounded-full bg-indigo-100 text-indigo-600 font-bold text-sm">
            {s.studentName?.[0] || '?'}
          </div>
          <div>
            <p className="font-semibold text-gray-900 text-sm">{s.studentName || 'Student'}</p>
            <p className="text-xs text-gray-500">
              ID: {s.studentId} &middot; {s.studentEmail}
            </p>
          </div>
        </div>
        <div className="flex items-center gap-2">
          <StatusBadge status={s.status} />
          <CandidateStatusBadge status={candidateStatus} />
          <RiskBadge score={s.riskScore} />
          {s.flagged && (
            <span className="inline-flex items-center gap-1 rounded-full bg-orange-100 px-2 py-0.5 text-[10px] font-semibold text-orange-700">
              <Flag className="h-2.5 w-2.5" /> Flagged
            </span>
          )}
        </div>
      </div>

      {/* Live Feed: Webcam */}
      <div className="p-3 grid grid-cols-1 md:grid-cols-2 gap-3">
        <div className="space-y-1">
          <div className="flex items-center gap-1 text-xs font-medium text-gray-600">
            <Camera className="h-3 w-3" />
            <span>Webcam Feed</span>
            {isActive && <LiveDot />}
          </div>
          <div className="relative aspect-video bg-gray-900 rounded-lg overflow-hidden">
            {webcamData?.frame ? (
              <img
                src={`data:image/jpeg;base64,${webcamData.frame}`}
                alt="Webcam"
                className="w-full h-full object-cover"
              />
            ) : (
              <FeedPlaceholder label="Waiting for webcam..." icon={Camera} />
            )}
          </div>
        </div>

        <div className="space-y-1">
          <div className="flex items-center gap-1 text-xs font-medium text-gray-600">
            <Monitor className="h-3 w-3" />
            <span>Screen View</span>
            {isActive && <LiveDot />}
          </div>
          <div className="relative aspect-video bg-gray-900 rounded-lg overflow-hidden">
            {webcamData?.screenFrame ? (
              <img
                src={`data:image/jpeg;base64,${webcamData.screenFrame}`}
                alt="Candidate screen"
                className="w-full h-full object-cover"
              />
            ) : (
              <FeedPlaceholder label="Waiting for screen share..." icon={Monitor} />
            )}
          </div>
        </div>
      </div>

      {/* Violations Info */}
      <div className="px-4 py-2 border-t border-gray-100">
        <div className="flex items-center justify-between text-xs mb-1">
          <div className="flex items-center gap-4">
            <span className="text-gray-500">
              Violations: <strong className="text-gray-800">{s.totalViolations || 0}</strong>
            </span>
            <span className="text-gray-500">
              Warnings: <strong className="text-gray-800">{s.totalWarnings || 0}</strong>
            </span>
            <span className="text-gray-500">
              Risk: <strong className={getRiskTextColor(s.riskScore)}>
                {Math.round(s.riskScore || 0)}%
              </strong>
            </span>
          </div>
          <div className="flex items-center gap-2">
            {s.webcamReady && <span className="text-green-600 flex items-center gap-0.5"><Wifi className="h-3 w-3" /> Cam</span>}
            {!s.webcamReady && <span className="text-red-400 flex items-center gap-0.5"><WifiOff className="h-3 w-3" /> Cam</span>}
            {s.screenReady && <span className="text-green-600 flex items-center gap-0.5"><Wifi className="h-3 w-3" /> Screen</span>}
            {!s.screenReady && <span className="text-red-400 flex items-center gap-0.5"><WifiOff className="h-3 w-3" /> Screen</span>}
          </div>
        </div>

        {/* Latest Violation Alert */}
        {s.latestViolationType && (
          <div className="mt-1 rounded-md bg-red-50 border border-red-200 px-3 py-1.5 flex items-center gap-2 text-xs">
            <SeverityDot severity={s.latestViolationSeverity} />
            <span className="font-mono font-medium text-red-700">{s.latestViolationType}</span>
            <span className="text-red-500 truncate flex-1">{s.latestViolationDetails}</span>
            {s.latestViolationAt && (
              <span className="text-red-400 whitespace-nowrap">
                {new Date(s.latestViolationAt).toLocaleTimeString()}
              </span>
            )}
          </div>
        )}
      </div>

      {/* Action Buttons */}
      <div className="flex flex-wrap gap-2 px-4 py-3 bg-gray-50 border-t border-gray-100">
        <button
          onClick={() => onWarn(s.sessionId)}
          className="flex-1 inline-flex items-center justify-center gap-1.5 rounded-lg bg-yellow-500 px-3 py-2 text-xs font-medium text-white hover:bg-yellow-600 transition-colors"
        >
          <AlertTriangle className="h-3.5 w-3.5" /> Warn
        </button>
        <button
          onClick={() => onReject(s.sessionId)}
          className="flex-1 inline-flex items-center justify-center gap-1.5 rounded-lg bg-rose-600 px-3 py-2 text-xs font-medium text-white hover:bg-rose-700 transition-colors"
        >
          <XCircle className="h-3.5 w-3.5" /> Reject
        </button>
        <button
          onClick={() => onFlag(s.sessionId)}
          disabled={s.flagged}
          className="flex-1 inline-flex items-center justify-center gap-1.5 rounded-lg bg-orange-500 px-3 py-2 text-xs font-medium text-white hover:bg-orange-600 disabled:opacity-50 transition-colors"
        >
          <Flag className="h-3.5 w-3.5" /> {s.flagged ? 'Flagged' : 'Flag'}
        </button>
        <button
          onClick={() => onTerminate(s.sessionId)}
          disabled={terminating}
          className="flex-1 inline-flex items-center justify-center gap-1.5 rounded-lg bg-red-500 px-3 py-2 text-xs font-medium text-white hover:bg-red-600 disabled:opacity-50 transition-colors"
        >
          <MonitorOff className="h-3.5 w-3.5" /> Terminate
        </button>
        <button
          onClick={() => onMarkInvalid(s.sessionId)}
          disabled={s.status === 'INVALIDATED'}
          className="flex-1 inline-flex items-center justify-center gap-1.5 rounded-lg bg-gray-700 px-3 py-2 text-xs font-medium text-white hover:bg-gray-800 disabled:opacity-50 transition-colors"
        >
          <Ban className="h-3.5 w-3.5" /> {s.status === 'INVALIDATED' ? 'Invalid' : 'Mark Invalid'}
        </button>
        <button
          onClick={() => {
            setPlaybackIndex(Math.max(frameHistory.length - 1, 0));
            setShowPlayback(true);
          }}
          disabled={!hasPlayback}
          className="flex-1 inline-flex items-center justify-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-2 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-50 transition-colors"
          title={hasPlayback ? 'Open session playback' : 'Playback will be available after more live frames are captured'}
        >
          <Play className="h-3.5 w-3.5" /> Playback
        </button>
      </div>

      {showPlayback && (
        <PlaybackModal
          studentName={s.studentName}
          sessionId={s.sessionId}
          frames={frameHistory}
          playbackFrame={playbackFrame}
          playbackIndex={playbackIndex}
          setPlaybackIndex={setPlaybackIndex}
          isPlaying={isPlaying}
          setIsPlaying={setIsPlaying}
          onClose={() => {
            setIsPlaying(false);
            setShowPlayback(false);
          }}
        />
      )}
    </div>
  );
}

function PlaybackModal({
  studentName,
  sessionId,
  frames,
  playbackFrame,
  playbackIndex,
  setPlaybackIndex,
  isPlaying,
  setIsPlaying,
  onClose,
}) {
  const total = frames.length;
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
      <div className="w-full max-w-3xl rounded-xl bg-white shadow-xl overflow-hidden">
        <div className="flex items-center justify-between border-b border-gray-200 px-4 py-3">
          <div>
            <h3 className="text-sm font-semibold text-gray-900">Session Playback</h3>
            <p className="text-xs text-gray-500">{studentName || 'Student'} - {sessionId}</p>
          </div>
          <button onClick={onClose} className="rounded-lg px-3 py-1.5 text-xs text-gray-600 hover:bg-gray-100">Close</button>
        </div>

        <div className="p-4">
          <div className="aspect-video rounded-lg bg-gray-900 overflow-hidden border border-gray-200">
            {playbackFrame?.frame ? (
              <img
                src={`data:image/jpeg;base64,${playbackFrame.frame}`}
                alt="Session playback frame"
                className="h-full w-full object-cover"
              />
            ) : (
              <FeedPlaceholder label="No recorded frames available" icon={Camera} />
            )}
          </div>

          <div className="mt-3 flex flex-wrap items-center gap-2">
            <button
              onClick={() => setIsPlaying((p) => !p)}
              disabled={total <= 1}
              className="rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {isPlaying ? 'Pause' : 'Play'}
            </button>
            <button
              onClick={() => {
                setIsPlaying(false);
                setPlaybackIndex((idx) => Math.max(0, idx - 1));
              }}
              disabled={playbackIndex <= 0}
              className="rounded-lg bg-gray-100 px-3 py-1.5 text-xs font-medium text-gray-700 hover:bg-gray-200 disabled:opacity-50"
            >
              Prev
            </button>
            <button
              onClick={() => {
                setIsPlaying(false);
                setPlaybackIndex((idx) => Math.min(total - 1, idx + 1));
              }}
              disabled={playbackIndex >= total - 1}
              className="rounded-lg bg-gray-100 px-3 py-1.5 text-xs font-medium text-gray-700 hover:bg-gray-200 disabled:opacity-50"
            >
              Next
            </button>
            <span className="ml-auto text-xs text-gray-500">
              Frame {Math.min(playbackIndex + 1, total)}/{total}
            </span>
          </div>

          <input
            type="range"
            min={0}
            max={Math.max(total - 1, 0)}
            value={Math.min(playbackIndex, Math.max(total - 1, 0))}
            onChange={(e) => {
              setIsPlaying(false);
              setPlaybackIndex(Number(e.target.value));
            }}
            className="mt-3 w-full"
          />

          <p className="mt-1 text-xs text-gray-500">
            Captured at: {playbackFrame?.timestamp ? new Date(playbackFrame.timestamp).toLocaleTimeString() : 'N/A'}
          </p>
        </div>
      </div>
    </div>
  );
}

// ─── Pending Approval Tab ────────────────────────────────────

function PendingTab({ sessions, loading, onApprove, onReject, approving, rejecting }) {
  if (loading) return <LoadingSpinner />;
  if (!sessions.length) return <EmptyState message="No sessions pending approval." />;

  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
      {sessions.map((s) => (
        <div key={s.sessionId} className="rounded-xl border border-gray-200 bg-white p-5 shadow-sm">
          <div className="flex items-center gap-3 mb-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-full bg-indigo-100 text-indigo-600 font-bold text-sm">
              {s.studentName?.[0] || '?'}
            </div>
            <div>
              <p className="font-medium text-gray-900 text-sm">{s.studentName || 'Student'}</p>
              <p className="text-xs text-gray-500">{s.studentEmail}</p>
              <p className="text-xs text-gray-400">ID: {s.studentId}</p>
            </div>
          </div>
          <div className="flex items-center gap-2 mb-3">
            <StatusBadge status={s.approvalStatus} />
            {s.webcamReady && <span className="text-xs text-green-600">Webcam ✓</span>}
          </div>
          <div className="flex gap-2">
            <button
              onClick={() => onApprove(s.sessionId)}
              disabled={approving}
              className="flex-1 inline-flex items-center justify-center gap-1 rounded-lg bg-green-500 px-3 py-2 text-xs font-medium text-white hover:bg-green-600 disabled:opacity-50"
            >
              <CheckCircle className="h-3.5 w-3.5" /> Approve
            </button>
            <button
              onClick={() => onReject(s.sessionId)}
              disabled={rejecting}
              className="flex-1 inline-flex items-center justify-center gap-1 rounded-lg bg-red-500 px-3 py-2 text-xs font-medium text-white hover:bg-red-600 disabled:opacity-50"
            >
              <XCircle className="h-3.5 w-3.5" /> Reject
            </button>
          </div>
        </div>
      ))}
    </div>
  );
}

// ─── Violation Logs Tab ──────────────────────────────────────

function LogsTab({ logs, loading }) {
  if (loading) return <LoadingSpinner />;
  const violations = logs || [];
  if (!violations.length) return <EmptyState message="No violation logs for this assessment." />;

  return (
    <div className="rounded-xl border border-gray-200 bg-white overflow-hidden">
      <div className="overflow-auto max-h-150">
        <table className="min-w-full divide-y divide-gray-100">
          <thead className="bg-gray-50 sticky top-0">
            <tr>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Student</th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Severity</th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Type</th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Details</th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Confidence</th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Time</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-50">
            {violations.map((v, i) => (
              <tr key={`${v.violationType}-${v.timestamp || i}`} className="hover:bg-gray-50">
                <td className="px-4 py-2 text-xs">
                  <div>
                    <span className="font-medium text-gray-800">{v.studentName || '—'}</span>
                    {v.studentId && <span className="ml-1 text-gray-400">#{v.studentId}</span>}
                  </div>
                </td>
                <td className="px-4 py-2 text-xs">
                  <div className="flex items-center gap-1.5">
                    <SeverityDot severity={v.severity} />
                    <span className="font-medium">{v.severity}</span>
                  </div>
                </td>
                <td className="px-4 py-2 text-xs font-mono text-gray-700">{v.violationType}</td>
                <td className="px-4 py-2 text-xs text-gray-600 max-w-xs truncate">{formatEventDetails(v.details)}</td>
                <td className="px-4 py-2 text-xs text-gray-600">
                  {v.confidence == null ? '—' : `${(v.confidence * 100).toFixed(0)}%`}
                </td>
                <td className="px-4 py-2 text-xs text-gray-400 whitespace-nowrap">
                  {v.timestamp ? new Date(v.timestamp).toLocaleTimeString() : '—'}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

function AnalyticsTab({ analytics, loading, selectedAssessmentId }) {
  if (loading) return <LoadingSpinner />;

  const exportSummary = () => {
    const report = {
      generatedAt: new Date().toISOString(),
      assessmentId: selectedAssessmentId,
      totalEvents: analytics.totalEvents,
      totalViolations: analytics.totalViolations,
      totalWarnings: analytics.totalWarnings,
      averageRiskScore: analytics.averageRiskScore,
      maxRiskScore: analytics.maxRiskScore,
      statusCounts: analytics.statusCounts,
      severity: analytics.bySeverity,
      topTypes: analytics.topTypes,
      topPatterns: analytics.topPatterns,
      students: analytics.studentRows,
      timeline: analytics.timeline,
    };

    const blob = new Blob([JSON.stringify(report, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `exam-summary-${selectedAssessmentId}-${new Date().toISOString().slice(0, 19).replace(/[:T]/g, '-')}.json`;
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
        <StatCard icon={FileText} label="Total Events" value={analytics.totalEvents} color="blue" />
        <StatCard icon={AlertTriangle} label="Violations" value={analytics.totalViolations} color="yellow" />
        <StatCard icon={AlertTriangle} label="Warnings" value={analytics.totalWarnings} color="green" />
        <StatCard icon={AlertTriangle} label="High Severity" value={analytics.bySeverity.HIGH || 0} color="red" />
      </div>

      <div className="rounded-xl border border-gray-200 bg-white p-4 shadow-sm">
        <h3 className="mb-3 text-sm font-semibold text-gray-800">Final Status Distribution</h3>
        <div className="grid grid-cols-2 md:grid-cols-4 gap-2">
          {Object.entries(analytics.statusCounts || {}).map(([status, count]) => (
            <div key={status} className="rounded-lg border border-gray-200 bg-gray-50 px-3 py-2 text-xs">
              <p className="font-semibold text-gray-700">{status}</p>
              <p className="text-gray-500">{count}</p>
            </div>
          ))}
          {Object.keys(analytics.statusCounts || {}).length === 0 && (
            <p className="text-xs text-gray-500">No status data available yet.</p>
          )}
        </div>
        <div className="mt-3 text-xs text-gray-600">
          <span className="mr-4">Average Risk: <strong>{Math.round(analytics.averageRiskScore || 0)}%</strong></span>
          <span>Max Risk: <strong>{Math.round(analytics.maxRiskScore || 0)}%</strong></span>
        </div>
      </div>

      <div className="rounded-xl border border-gray-200 bg-white p-4 shadow-sm">
        <div className="flex items-center justify-between mb-3">
          <h3 className="text-sm font-semibold text-gray-800">Exam Summary Report</h3>
          <button
            onClick={exportSummary}
            className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-indigo-700"
          >
            Export JSON Report
          </button>
        </div>
        <div className="grid md:grid-cols-2 gap-3">
          <div className="rounded-lg bg-gray-50 p-3">
            <p className="text-xs font-semibold text-gray-700 mb-2">Top Event Types</p>
            <ul className="space-y-1 text-xs text-gray-600">
              {(analytics.topTypes.length ? analytics.topTypes : [{ type: 'No violations', count: 0 }]).map((t) => (
                <li key={t.type} className="flex justify-between">
                  <span>{t.type}</span>
                  <strong>{t.count}</strong>
                </li>
              ))}
            </ul>
          </div>
          <div className="rounded-lg bg-gray-50 p-3">
            <p className="text-xs font-semibold text-gray-700 mb-2">Behavior Patterns</p>
            <ul className="space-y-1 text-xs text-gray-600 mb-3">
              {(analytics.topPatterns.length ? analytics.topPatterns : [{ pattern: 'N/A', count: 0 }]).map((item) => (
                <li key={item.pattern} className="flex justify-between">
                  <span>{item.pattern}</span>
                  <strong>{item.count}</strong>
                </li>
              ))}
            </ul>
            <p className="text-xs font-semibold text-gray-700 mb-2">Violation Timeline</p>
            <div className="space-y-1 max-h-44 overflow-auto">
              {(analytics.timeline.length ? analytics.timeline : [{ minute: 'N/A', count: 0 }]).map((point) => (
                <div key={point.minute} className="flex items-center gap-2 text-xs text-gray-600">
                  <span className="w-12 shrink-0 font-mono text-gray-500">{point.minute}</span>
                  <div className="h-2 rounded bg-indigo-200" style={{ width: `${Math.max(8, point.count * 12)}px` }} />
                  <span>{point.count}</span>
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>

      <div className="rounded-xl border border-gray-200 bg-white overflow-hidden">
        <div className="px-4 py-3 border-b border-gray-100">
          <h3 className="text-sm font-semibold text-gray-800">Risk Score Per Candidate</h3>
        </div>
        <div className="overflow-auto max-h-120">
          <table className="min-w-full divide-y divide-gray-100">
            <thead className="bg-gray-50 sticky top-0">
              <tr>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Candidate</th>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Risk</th>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Violations</th>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Warnings</th>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">High Severity</th>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Final Status</th>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Latest</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-50">
              {(analytics.studentRows.length ? analytics.studentRows : [{ studentName: 'No candidates', riskScore: 0, violations: 0, warnings: 0, highSeverity: 0, lastViolationAt: null }]).map((row, idx) => (
                <tr key={`${row.studentId || row.studentName}-${idx}`} className="hover:bg-gray-50">
                  <td className="px-4 py-2 text-xs text-gray-800">{row.studentName}{row.studentId ? ` (#${row.studentId})` : ''}</td>
                  <td className="px-4 py-2 text-xs">
                    <span className={getRiskTextColor(row.riskScore)}>{Math.round(row.riskScore || 0)}%</span>
                  </td>
                  <td className="px-4 py-2 text-xs text-gray-700">{row.violations || 0}</td>
                  <td className="px-4 py-2 text-xs text-gray-700">{row.warnings || 0}</td>
                  <td className="px-4 py-2 text-xs text-gray-700">{row.highSeverity || 0}</td>
                  <td className="px-4 py-2 text-xs text-gray-700">{row.status || 'UNKNOWN'}</td>
                  <td className="px-4 py-2 text-xs text-gray-500">{row.lastViolationAt ? new Date(row.lastViolationAt).toLocaleTimeString() : '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}

// ─── Real-time Alert Banner ──────────────────────────────────

function AlertBanner({ alerts, onClear }) {
  const latestAlerts = alerts.slice(0, 5);

  return (
    <div className="rounded-xl border border-red-200 bg-red-50 overflow-hidden">
      <div className="flex items-center justify-between px-4 py-2 bg-red-100 border-b border-red-200">
        <div className="flex items-center gap-2 text-sm font-medium text-red-800">
          <AlertTriangle className="h-4 w-4" />
          Real-time Alerts ({alerts.length})
        </div>
        <button onClick={onClear} className="text-xs text-red-600 hover:text-red-800 underline">
          Clear
        </button>
      </div>
      <div className="divide-y divide-red-100 max-h-40 overflow-auto">
        {latestAlerts.map((alert) => (
          <div key={alert.id} className="flex items-center gap-3 px-4 py-2 text-xs">
            <SeverityDot severity={alert.severity} />
            <span className="font-medium text-red-800">{alert.studentName}</span>
            <span className="font-mono text-red-700">{alert.violationLabel || prettifyViolationType(alert.violationType)}</span>
            <span className="text-red-500 truncate flex-1">{alert.details}</span>
            <span className="text-red-400 whitespace-nowrap">
              {alert.timestamp.toLocaleTimeString()}
            </span>
          </div>
        ))}
      </div>
    </div>
  );
}

// ─── Tiny UI Helpers ─────────────────────────────────────────

function StatCard({ icon, label, value, color }) {
  const colors = {
    indigo: 'bg-indigo-50 text-indigo-600',
    blue: 'bg-blue-50 text-blue-600',
    red: 'bg-red-50 text-red-600',
    yellow: 'bg-yellow-50 text-yellow-600',
    green: 'bg-green-50 text-green-600',
  };

  return (
    <div className="rounded-xl border border-gray-200 bg-white p-4 shadow-sm">
      <div className="flex items-center gap-3">
        <div className={`rounded-lg p-2 ${colors[color]}`}>
          {createElement(icon, { className: 'h-5 w-5' })}
        </div>
        <div>
          <p className="text-2xl font-bold text-gray-900">{value}</p>
          <p className="text-xs text-gray-500">{label}</p>
        </div>
      </div>
    </div>
  );
}

function FeedPlaceholder({ label, icon }) {
  return (
    <div className="flex flex-col items-center justify-center h-full text-gray-500">
      {createElement(icon, { className: 'h-8 w-8 mb-1 text-gray-600' })}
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

function EmptyState({ message }) {
  return (
    <div className="text-center py-16 text-gray-500">
      <Users className="mx-auto h-10 w-10 mb-3 text-gray-300" />
      <p className="text-sm">{message}</p>
    </div>
  );
}

function StatusBadge({ status }) {
  const colors = {
    PENDING: 'bg-yellow-100 text-yellow-700',
    PENDING_APPROVAL: 'bg-yellow-100 text-yellow-700',
    APPROVED: 'bg-green-100 text-green-700',
    IN_PROGRESS: 'bg-blue-100 text-blue-700',
    COMPLETED: 'bg-gray-100 text-gray-600',
    ENDED: 'bg-gray-100 text-gray-600',
    REJECTED: 'bg-red-100 text-red-700',
    TERMINATED: 'bg-red-100 text-red-700',
    INVALIDATED: 'bg-gray-800 text-white',
  };
  return (
    <span className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-semibold ${
      colors[status] || 'bg-gray-100 text-gray-600'
    }`}>
      {status}
    </span>
  );
}

function CandidateStatusBadge({ status }) {
  const color = status === 'SUSPICIOUS' ? 'bg-red-100 text-red-700' : 'bg-green-100 text-green-700';
  return (
    <span className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-semibold ${color}`}>
      {status}
    </span>
  );
}

function RiskBadge({ score }) {
  let color = 'text-green-600 bg-green-50';
  if (score > 70) color = 'text-red-600 bg-red-50';
  else if (score > 40) color = 'text-yellow-600 bg-yellow-50';
  return (
    <span className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-bold ${color}`}>
      Risk: {score ?? 0}%
    </span>
  );
}

function SeverityDot({ severity }) {
  const colorMap = { CRITICAL: 'bg-red-500', HIGH: 'bg-orange-500', MEDIUM: 'bg-yellow-500' };
  const color = colorMap[severity] || 'bg-blue-400';
  return <span className={`inline-block h-2 w-2 rounded-full ${color}`} />;
}
=======
import { createElement, useState, useCallback, useMemo, useEffect } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Shield, Users, AlertTriangle, CheckCircle, XCircle,
  Eye, Send, MonitorOff, RefreshCw, Clock, Camera, Monitor,
  Wifi, WifiOff, Activity, Flag, Ban, Play, BarChart3, FileText
} from 'lucide-react';
import toast from 'react-hot-toast';
import {
  getPendingSessions,
  getMonitorSessions,
  approveSession,
  rejectSession,
  warnStudent,
  terminateSession,
  flagSession,
  markSessionInvalid,
  getAssessmentLogs,
  getAssessmentSummary,
  getLatestFrame,
} from '../../features/proctoring/proctoringService';
import { getAllAssessments } from '../../features/assessment/assessmentService';
import useWebSocket from '../../hooks/useWebSocket';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';

const FRAME_POLL_INTERVAL = 1800; // poll frames every 1.8 seconds
const ACTIVE_MONITOR_STATUSES = new Set(['APPROVED', 'IN_PROGRESS', 'RECONNECTED']);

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
    riskScore: normalizeRiskValue(patch.riskScore, normalizeRiskValue(previous.riskScore, 0)),
    totalViolations: normalizeCountValue(patch.totalViolations, normalizeCountValue(previous.totalViolations, 0)),
    totalWarnings: normalizeCountValue(patch.totalWarnings, normalizeCountValue(previous.totalWarnings, 0)),
    timestamp: patch.timestamp || patch.at || previous.timestamp || previous.at,
  };
}

const ALERT_VIOLATION_LABELS = {
  MULTIPLE_PERSON_DETECTED: 'Multiple faces',
  MULTIPLE_FACES_DETECTED: 'Multiple faces',
  MULTIPLE_FACE_DETECTED: 'Multiple faces',
  MOBILE_PHONE_DETECTED: 'Phone detected',
  PHONE_DETECTED: 'Phone detected',
  BOOK_DETECTED: 'Book or notes detected',
  SECOND_DEVICE_DETECTED: 'Second device detected',
  SUSPICIOUS_OBJECT_DETECTED: 'Suspicious object detected',
  LOOKING_AWAY: 'Looking away',
  EYES_CLOSED: 'Eyes closed',
  SUSPICIOUS_BEHAVIOR_PATTERN: 'Suspicious behavior pattern',
  NOISE_DETECTED: 'Suspicious noise',
  VOICE_ACTIVITY_DETECTED: 'Background voice activity',
  MULTIPLE_SPEAKERS_DETECTED: 'Multiple speakers',
  TAB_SWITCH: 'Tab switch',
  TAB_SWITCH_DETECTED: 'Tab switch',
  'tab-switch': 'Tab switch',
};

function normalizeSeverityLevel(severity) {
  const raw = String(severity || '').toUpperCase();
  if (raw === 'CRITICAL' || raw === 'HIGH') return 'HIGH';
  if (raw === 'MEDIUM') return 'MEDIUM';
  return 'LOW';
}

function prettifyViolationType(type) {
  if (!type) return 'Unknown';
  if (ALERT_VIOLATION_LABELS[type]) return ALERT_VIOLATION_LABELS[type];
  return String(type).replace(/[_-]+/g, ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase());
}

function isWarningEvent(eventType, severity) {
  const type = String(eventType || '').toUpperCase();
  const level = String(severity || '').toUpperCase();
  return type.startsWith('WARNING_') || level === 'LOW';
}

function extractPattern(details, fallbackType) {
  try {
    const parsed = JSON.parse(details || '{}');
    if (parsed?.pattern) return String(parsed.pattern);
  } catch {
    // details may be plain text
  }
  return prettifyViolationType(fallbackType);
}

function formatEventDetails(details) {
  if (!details) return '—';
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
  if (session?.flagged || risk > 70 || session?.latestViolationType) return 'SUSPICIOUS';
  if (session?.status === 'IN_PROGRESS' || session?.status === 'APPROVED' || session?.status === 'RECONNECTED') return 'ACTIVE';
  return session?.status || 'UNKNOWN';
}

function getRiskBorderColor(score) {
  if (score > 70) return 'border-red-400 ring-2 ring-red-100';
  if (score > 40) return 'border-yellow-400 ring-1 ring-yellow-100';
  return 'border-gray-200';
}

function getRiskTextColor(score) {
  if (score > 70) return 'text-red-600';
  if (score > 40) return 'text-yellow-600';
  return 'text-green-600';
}

export default function FacultyMonitorDashboard() {
  const queryClient = useQueryClient();
  const [selectedAssessmentId, setSelectedAssessmentId] = useState('');
  const [tab, setTab] = useState('live'); // 'pending' | 'live' | 'logs' | 'analytics'
  const [warnModalSession, setWarnModalSession] = useState(null);
  const [warnMessage, setWarnMessage] = useState('');
  const [flagModalSession, setFlagModalSession] = useState(null);
  const [flagReason, setFlagReason] = useState('');
  const [realtimeAlerts, setRealtimeAlerts] = useState([]);
  const [riskFilter, setRiskFilter] = useState('all');
  const [statusFilter, setStatusFilter] = useState('all');
  const [suspiciousOnly, setSuspiciousOnly] = useState(false);
  const [candidateSearch, setCandidateSearch] = useState('');
  const [liveSessionPatches, setLiveSessionPatches] = useState({});

  // ── Fetch assessments for dropdown ──────────────────────────
  const { data: assessments = [] } = useQuery({
    queryKey: ['all-assessments'],
    queryFn: getAllAssessments,
  });

  // ── Pending sessions ────────────────────────────────────────
  const { data: pendingSessions = [], isLoading: loadingPending } = useQuery({
    queryKey: ['pending-sessions', selectedAssessmentId],
    queryFn: () => getPendingSessions(selectedAssessmentId),
    enabled: !!selectedAssessmentId,
    refetchInterval: 6000,
  });

  // ── Live monitored sessions ─────────────────────────────────
  const { data: liveSessions = [], isLoading: loadingLive } = useQuery({
    queryKey: ['monitor-sessions', selectedAssessmentId],
    queryFn: () => getMonitorSessions(selectedAssessmentId),
    enabled: !!selectedAssessmentId,
    refetchInterval: 2500,
  });

  // ── Assessment logs ─────────────────────────────────────────
  const { data: assessmentLogs, isLoading: loadingLogs } = useQuery({
    queryKey: ['assessment-logs', selectedAssessmentId],
    queryFn: () => getAssessmentLogs(selectedAssessmentId),
    enabled: !!selectedAssessmentId && (tab === 'logs' || tab === 'analytics'),
  });

  const { data: assessmentSummary } = useQuery({
    queryKey: ['assessment-summary', selectedAssessmentId],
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
      const status = String(s?.status || '').toUpperCase();
      return !status || ACTIVE_MONITOR_STATUSES.has(status);
    });
  }, [liveSessions, liveSessionPatches]);

  // ── WebSocket real-time updates + alerts ────────────────────
  const handleAlert = useCallback((data) => {
    if (data.event === 'ALERT' && data.violations?.length > 0) {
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

      const newAlerts = data.violations.map((v) => ({
        id: `${data.sessionId}-${Date.now()}-${Math.random()}`,
        sessionId: data.sessionId,
        studentName: data.studentName,
        studentId: data.studentId,
        severity: normalizeSeverityLevel(v.severity),
        violationLabel: prettifyViolationType(v.violationType),
        ...v,
        timestamp: new Date(v.timestamp || data.timestamp || data.at || Date.now()),
      }));
      setRealtimeAlerts((prev) => [...newAlerts, ...prev].slice(0, 50));
    }
  }, [mergeLiveSessionPatch]);

  const handleLiveStreamEvent = useCallback((payload) => {
    if (!payload?.sessionId) return;
    mergeLiveSessionPatch(payload);
  }, [mergeLiveSessionPatch]);

  const wsSubscriptions = useMemo(() => {
    if (!selectedAssessmentId) return [];
    return [
      {
        destination: `/topic/proctoring/assessment/${selectedAssessmentId}/pending`,
        callback: () => queryClient.invalidateQueries({ queryKey: ['pending-sessions', selectedAssessmentId] }),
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

  useWebSocket({ enabled: !!selectedAssessmentId, subscriptions: wsSubscriptions });

  // ── Mutations ───────────────────────────────────────────────
  const invalidateAll = () => {
    queryClient.invalidateQueries({ queryKey: ['pending-sessions'] });
    queryClient.invalidateQueries({ queryKey: ['monitor-sessions'] });
    queryClient.invalidateQueries({ queryKey: ['assessment-summary'] });
    queryClient.invalidateQueries({ queryKey: ['assessment-logs'] });
  };

  const approveMut = useMutation({
    mutationFn: approveSession,
    onSuccess: () => { toast.success('Session approved'); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || 'Approval failed'),
  });

  const rejectMut = useMutation({
    mutationFn: ({ sessionId, reason }) => rejectSession(sessionId, reason),
    onSuccess: () => { toast.success('Session rejected'); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || 'Rejection failed'),
  });

  const warnMut = useMutation({
    mutationFn: ({ sessionId, message }) => warnStudent(sessionId, message),
    onSuccess: () => { toast.success('Warning sent'); setWarnModalSession(null); setWarnMessage(''); },
    onError: (e) => toast.error(e.response?.data?.message || 'Failed to send warning'),
  });

  const terminateMut = useMutation({
    mutationFn: terminateSession,
    onSuccess: (result) => {
      const sid = result?.sessionId;
      if (sid) {
        mergeLiveSessionPatch({
          sessionId: sid,
          status: 'TERMINATED',
          timestamp: new Date().toISOString(),
        });
      }
      toast.success('Session terminated');
      invalidateAll();
    },
    onError: (e) => toast.error(e.response?.data?.message || 'Termination failed'),
  });

  const flagMut = useMutation({
    mutationFn: ({ sessionId, reason }) => flagSession(sessionId, reason),
    onSuccess: () => { toast.success('Session flagged'); setFlagModalSession(null); setFlagReason(''); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || 'Flagging failed'),
  });

  const markInvalidMut = useMutation({
    mutationFn: markSessionInvalid,
    onSuccess: (result) => {
      const sid = result?.sessionId;
      if (sid) {
        mergeLiveSessionPatch({
          sessionId: sid,
          status: 'INVALIDATED',
          timestamp: new Date().toISOString(),
        });
      }
      toast.success('Session marked as invalid');
      invalidateAll();
    },
    onError: (e) => toast.error(e.response?.data?.message || 'Failed to mark invalid'),
  });

  const handleSendWarn = useCallback(() => {
    if (!warnModalSession || !warnMessage.trim()) return;
    warnMut.mutate({ sessionId: warnModalSession, message: warnMessage.trim() });
  }, [warnModalSession, warnMessage, warnMut]);

  const handleSendFlag = useCallback(() => {
    if (!flagModalSession || !flagReason.trim()) return;
    flagMut.mutate({ sessionId: flagModalSession, reason: flagReason.trim() });
  }, [flagModalSession, flagReason, flagMut]);

  // ── Stats ───────────────────────────────────────────────────
  const totalActive = mergedLiveSessions.length;
  const inProgress = mergedLiveSessions.filter((s) => s.status === 'IN_PROGRESS').length;
  const highRisk = mergedLiveSessions.filter((s) => normalizeRiskValue(s.riskScore, 0) > 70).length;
  const totalViolations = mergedLiveSessions.reduce((sum, s) => sum + normalizeCountValue(s.totalViolations, 0), 0);
  const totalWarnings = mergedLiveSessions.reduce((sum, s) => sum + normalizeCountValue(s.totalWarnings, 0), 0);

  const filteredLiveSessions = useMemo(() => {
    return mergedLiveSessions.filter((s) => {
      const risk = normalizeRiskValue(s.riskScore, 0);
      const statusOk = statusFilter === 'all' || s.status === statusFilter;

      const riskOk =
        riskFilter === 'all'
          ? true
          : riskFilter === 'high'
          ? risk > 70
          : riskFilter === 'medium'
          ? risk > 40 && risk <= 70
          : risk <= 40;

      const suspicious = Boolean(
        s.flagged ||
        risk > 70 ||
        (s.totalViolations || 0) > 0 ||
        s.latestViolationType
      );

      const suspiciousOk = suspiciousOnly ? suspicious : true;

      const query = candidateSearch.trim().toLowerCase();
      const searchOk =
        !query ||
        String(s.studentName || '').toLowerCase().includes(query) ||
        String(s.studentEmail || '').toLowerCase().includes(query) ||
        String(s.studentId || '').toLowerCase().includes(query) ||
        String(s.sessionId || '').toLowerCase().includes(query);

      return statusOk && riskOk && suspiciousOk && searchOk;
    });
  }, [mergedLiveSessions, riskFilter, statusFilter, suspiciousOnly, candidateSearch]);

  const analytics = useMemo(() => {
    const logs = assessmentLogs || [];
    const bySeverity = { HIGH: 0, MEDIUM: 0, LOW: 0 };
    const byType = {};
    const byPattern = {};
    const byMinute = {};
    const byStudent = {};
    let warningEvents = 0;
    let violationEvents = 0;

    logs.forEach((v) => {
      const severity = normalizeSeverityLevel(v.severity);
      const typeLabel = prettifyViolationType(v.violationType);
      const warning = isWarningEvent(v.violationType, v.severity);
      const pattern = extractPattern(v.details, v.violationType);
      bySeverity[severity] = (bySeverity[severity] || 0) + 1;
      byType[typeLabel] = (byType[typeLabel] || 0) + 1;
      byPattern[pattern] = (byPattern[pattern] || 0) + 1;
      if (warning) warningEvents += 1;
      else violationEvents += 1;

      const t = v.timestamp ? new Date(v.timestamp) : null;
      if (t && !Number.isNaN(t.getTime())) {
        const minuteKey = `${t.getHours().toString().padStart(2, '0')}:${t.getMinutes().toString().padStart(2, '0')}`;
        byMinute[minuteKey] = (byMinute[minuteKey] || 0) + 1;
      }

      const studentKey = String(v.studentId || 'unknown');
      const studentName = v.studentName || 'Unknown';
      if (!byStudent[studentKey]) {
        byStudent[studentKey] = {
          studentId: v.studentId,
          studentName,
          violations: 0,
          warnings: 0,
          highSeverity: 0,
          lastViolationAt: v.timestamp || null,
          riskScore: 0,
        };
      }
      if (warning) {
        byStudent[studentKey].warnings += 1;
      } else {
        byStudent[studentKey].violations += 1;
      }
      if (severity === 'HIGH') byStudent[studentKey].highSeverity += 1;
      if (v.timestamp && (!byStudent[studentKey].lastViolationAt || v.timestamp > byStudent[studentKey].lastViolationAt)) {
        byStudent[studentKey].lastViolationAt = v.timestamp;
      }
    });

    mergedLiveSessions.forEach((s) => {
      const key = String(s.studentId || 'unknown');
      if (!byStudent[key]) {
        byStudent[key] = {
          studentId: s.studentId,
          studentName: s.studentName || 'Unknown',
          violations: 0,
          warnings: Number(s.totalWarnings || 0),
          highSeverity: 0,
          lastViolationAt: s.latestViolationAt || null,
          riskScore: Number(s.riskScore || 0),
          status: s.status || 'UNKNOWN',
        };
      } else {
        byStudent[key].riskScore = Number(s.riskScore || 0);
        byStudent[key].warnings = Math.max(byStudent[key].warnings || 0, Number(s.totalWarnings || 0));
        byStudent[key].status = s.status || byStudent[key].status || 'UNKNOWN';
      }
    });

    const summaryCandidates = Array.isArray(assessmentSummary?.candidates) ? assessmentSummary.candidates : [];
    summaryCandidates.forEach((s) => {
      const key = String(s.studentId || `session-${s.sessionId}` || 'unknown');
      if (!byStudent[key]) {
        byStudent[key] = {
          studentId: s.studentId,
          studentName: s.studentName || 'Unknown',
          violations: Number(s.totalViolations || 0),
          warnings: Number(s.totalWarnings || 0),
          highSeverity: 0,
          lastViolationAt: s.endedAt || s.lastFrameAt || s.lastHeartbeatAt || null,
          riskScore: Number(s.riskScore || 0),
          status: s.status || 'UNKNOWN',
        };
      } else {
        byStudent[key].violations = Math.max(byStudent[key].violations || 0, Number(s.totalViolations || 0));
        byStudent[key].warnings = Math.max(byStudent[key].warnings || 0, Number(s.totalWarnings || 0));
        byStudent[key].riskScore = Math.max(byStudent[key].riskScore || 0, Number(s.riskScore || 0));
        byStudent[key].status = s.status || byStudent[key].status || 'UNKNOWN';
      }
    });

    const timeline = Object.entries(byMinute)
      .map(([minute, count]) => ({ minute, count }))
      .sort((a, b) => a.minute.localeCompare(b.minute));

    const studentRows = Object.values(byStudent)
      .sort((a, b) => (b.riskScore || 0) - (a.riskScore || 0) || (b.violations || 0) - (a.violations || 0));

    const topTypes = Object.entries(byType)
      .map(([type, count]) => ({ type, count }))
      .sort((a, b) => b.count - a.count)
      .slice(0, 5);

    const topPatterns = Object.entries(byPattern)
      .map(([pattern, count]) => ({ pattern, count }))
      .sort((a, b) => b.count - a.count)
      .slice(0, 5);

    return {
      totalEvents: Number(assessmentSummary?.totalEvents ?? logs.length),
      totalViolations: Number(assessmentSummary?.totalViolations ?? violationEvents),
      totalWarnings: Number(assessmentSummary?.totalWarnings ?? warningEvents),
      bySeverity,
      timeline,
      studentRows,
      topTypes,
      topPatterns,
      statusCounts: assessmentSummary?.statusCounts || {},
      averageRiskScore: Number(assessmentSummary?.averageRiskScore ?? 0),
      maxRiskScore: Number(assessmentSummary?.maxRiskScore ?? 0),
    };
  }, [assessmentLogs, mergedLiveSessions, assessmentSummary]);

  return (
    <div className="space-y-6">
      <PageHeader
        title="Faculty Monitoring Dashboard"
        subtitle="Monitor all students in real time during assessments"
        icon={Shield}
      />

      {/* Assessment Selector + Stats */}
      <div className="flex flex-wrap items-center gap-4">
        <select
          className="rounded-lg border border-gray-300 bg-white px-4 py-2 text-sm shadow-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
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

        {selectedAssessmentId && (
          <button
            onClick={invalidateAll}
            className="inline-flex items-center gap-1.5 rounded-lg bg-gray-100 px-3 py-2 text-sm hover:bg-gray-200"
          >
            <RefreshCw className="h-4 w-4" /> Refresh
          </button>
        )}
      </div>

      {!selectedAssessmentId && (
        <div className="text-center py-20 text-gray-500">
          <Shield className="mx-auto h-12 w-12 mb-4 text-gray-300" />
          <p>Select an assessment to begin monitoring.</p>
        </div>
      )}

      {selectedAssessmentId && (
        <>
          {/* Summary Stats */}
          <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
            <StatCard icon={Users} label="Active Sessions" value={totalActive} color="indigo" />
            <StatCard icon={Activity} label="In Progress" value={inProgress} color="blue" />
            <StatCard icon={AlertTriangle} label="High Risk" value={highRisk} color="red" />
            <StatCard icon={Eye} label="Total Violations" value={totalViolations} color="yellow" />
            <StatCard icon={AlertTriangle} label="Total Warnings" value={totalWarnings} color="green" />
          </div>

          {/* Real-time Alert Banner */}
          {realtimeAlerts.length > 0 && (
            <AlertBanner alerts={realtimeAlerts} onClear={() => setRealtimeAlerts([])} />
          )}

          {/* Tabs */}
          <div className="border-b border-gray-200">
            <nav className="flex -mb-px space-x-8">
              {[
                { key: 'live', label: 'Live Monitor', icon: Eye, count: mergedLiveSessions.length },
                { key: 'pending', label: 'Pending Approval', icon: Clock, count: pendingSessions.length },
                { key: 'logs', label: 'Violation Logs', icon: AlertTriangle },
                { key: 'analytics', label: 'Analytics', icon: BarChart3 },
              ].map(({ key, label, icon, count }) => (
                <button
                  key={key}
                  onClick={() => setTab(key)}
                  className={`inline-flex items-center gap-2 py-3 px-1 border-b-2 text-sm font-medium ${
                    tab === key
                      ? 'border-indigo-500 text-indigo-600'
                      : 'border-transparent text-gray-500 hover:border-gray-300 hover:text-gray-700'
                  }`}
                >
                  {createElement(icon, { className: 'h-4 w-4' })}
                  {label}
                  {count !== undefined && (
                    <span className="ml-1 rounded-full bg-gray-100 px-2 py-0.5 text-xs font-medium text-gray-600">
                      {count}
                    </span>
                  )}
                </button>
              ))}
            </nav>
          </div>

          {/* Tab Content */}
          {tab === 'live' && (
            <>
              <div className="rounded-xl border border-gray-200 bg-white p-3 shadow-sm">
                <div className="flex flex-wrap items-center gap-2">
                  <input
                    type="text"
                    value={candidateSearch}
                    onChange={(e) => setCandidateSearch(e.target.value)}
                    placeholder="Search student, email, ID, or session"
                    className="min-w-64 flex-1 rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
                  />

                  <select
                    value={statusFilter}
                    onChange={(e) => setStatusFilter(e.target.value)}
                    className="rounded-lg border border-gray-300 px-3 py-2 text-sm"
                  >
                    <option value="all">All status</option>
                    <option value="IN_PROGRESS">In progress</option>
                    <option value="APPROVED">Approved</option>
                    <option value="RECONNECTED">Reconnected</option>
                  </select>

                  <select
                    value={riskFilter}
                    onChange={(e) => setRiskFilter(e.target.value)}
                    className="rounded-lg border border-gray-300 px-3 py-2 text-sm"
                  >
                    <option value="all">All risk</option>
                    <option value="high">High risk (&gt;70%)</option>
                    <option value="medium">Medium risk (41-70%)</option>
                    <option value="low">Low risk (0-40%)</option>
                  </select>

                  <label className="inline-flex items-center gap-2 rounded-lg border border-gray-300 px-3 py-2 text-sm text-gray-700">
                    <input
                      type="checkbox"
                      checked={suspiciousOnly}
                      onChange={(e) => setSuspiciousOnly(e.target.checked)}
                    />
                    Suspicious only
                  </label>
                </div>
                <p className="mt-2 text-xs text-gray-500">
                  Showing {filteredLiveSessions.length} of {mergedLiveSessions.length} candidates.
                </p>
              </div>

              <LiveMonitorTab
                sessions={filteredLiveSessions}
                loading={loadingLive}
                onWarn={(id) => setWarnModalSession(id)}
                onReject={(id) => {
                  if (globalThis.confirm('Reject this candidate attempt immediately?')) {
                    rejectMut.mutate({ sessionId: id, reason: 'Rejected during live monitoring due to suspicious behaviour.' });
                  }
                }}
                onTerminate={(id) => {
                  if (globalThis.confirm('Are you sure you want to terminate this session?')) {
                    terminateMut.mutate(id);
                  }
                }}
                onFlag={(id) => setFlagModalSession(id)}
                onMarkInvalid={(id) => {
                  if (globalThis.confirm('Are you sure you want to mark this attempt as INVALID? This cannot be undone.')) {
                    markInvalidMut.mutate(id);
                  }
                }}
                terminating={terminateMut.isPending}
              />
            </>
          )}

          {tab === 'pending' && (
            <PendingTab
              sessions={pendingSessions}
              loading={loadingPending}
              onApprove={(id) => approveMut.mutate(id)}
              onReject={(id) => rejectMut.mutate({ sessionId: id, reason: 'Not approved by faculty' })}
              approving={approveMut.isPending}
              rejecting={rejectMut.isPending}
            />
          )}

          {tab === 'logs' && (
            <LogsTab logs={assessmentLogs} loading={loadingLogs} />
          )}

          {tab === 'analytics' && (
            <AnalyticsTab analytics={analytics} loading={loadingLogs} selectedAssessmentId={selectedAssessmentId} />
          )}
        </>
      )}

      {/* Warn Modal */}
      {warnModalSession && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40">
          <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl">
            <h3 className="text-lg font-semibold mb-3">Send Warning to Student</h3>
            <textarea
              rows={3}
              className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
              placeholder="Enter warning message..."
              value={warnMessage}
              onChange={(e) => setWarnMessage(e.target.value)}
            />
            <div className="flex justify-end gap-3 mt-4">
              <button
                onClick={() => { setWarnModalSession(null); setWarnMessage(''); }}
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
            <h3 className="text-lg font-semibold mb-3">Flag Suspicious Behavior</h3>
            <textarea
              rows={3}
              className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
              placeholder="Describe the suspicious behavior..."
              value={flagReason}
              onChange={(e) => setFlagReason(e.target.value)}
            />
            <div className="flex justify-end gap-3 mt-4">
              <button
                onClick={() => { setFlagModalSession(null); setFlagReason(''); }}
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
    </div>
  );
}

// ─── Live Monitor Tab ────────────────────────────────────────

function LiveMonitorTab({ sessions, loading, onWarn, onReject, onTerminate, onFlag, onMarkInvalid, terminating }) {
  if (loading) return <LoadingSpinner />;
  if (!sessions.length) return <EmptyState message="No active proctored sessions." />;

  return (
    <div className="grid gap-5 sm:grid-cols-1 lg:grid-cols-2 xl:grid-cols-2">
      {sessions.map((s) => (
        <StudentMonitorPanel
          key={s.sessionId}
          session={s}
          onWarn={onWarn}
          onReject={onReject}
          onTerminate={onTerminate}
          onFlag={onFlag}
          onMarkInvalid={onMarkInvalid}
          terminating={terminating}
        />
      ))}
    </div>
  );
}

// ─── Student Monitor Panel (Core Component) ──────────────────

function StudentMonitorPanel({ session, onWarn, onReject, onTerminate, onFlag, onMarkInvalid, terminating }) {
  const s = session;
  const isActive = s.status === 'IN_PROGRESS';
  const candidateStatus = getCandidateStatus(s);
  const [showPlayback, setShowPlayback] = useState(false);
  const [playbackIndex, setPlaybackIndex] = useState(0);
  const [isPlaying, setIsPlaying] = useState(false);
  const [frameHistory, setFrameHistory] = useState([]);

  // Poll webcam frame
  const { data: webcamData } = useQuery({
    queryKey: ['webcam-frame', s.sessionId],
    queryFn: async () => {
      try {
        const data = await getLatestFrame(s.sessionId);
        if (data?.frame) {
          const now = Date.now();
          setFrameHistory((prev) => {
            const last = prev[prev.length - 1];
            if (last?.frame === data.frame) return prev;
            const next = [...prev, { frame: data.frame, timestamp: now }];
            return next.length > 120 ? next.slice(next.length - 120) : next;
          });
        }
        return data;
      } catch {
        return null;
      }
    },
    refetchInterval: isActive ? FRAME_POLL_INTERVAL : false,
    enabled: isActive,
    retry: false,
    refetchOnWindowFocus: false,
    staleTime: FRAME_POLL_INTERVAL,
  });

  useEffect(() => {
    if (!showPlayback || !isPlaying) return;

    const interval = window.setInterval(() => {
      const max = frameHistory.length - 1;
      if (max <= 0) {
        setIsPlaying(false);
        return;
      }

      setPlaybackIndex((current) => {
        if (current >= max) {
          setIsPlaying(false);
          return max;
        }
        return current + 1;
      });
    }, 500);

    return () => window.clearInterval(interval);
  }, [showPlayback, isPlaying, frameHistory.length]);

  const riskColor = getRiskBorderColor(s.riskScore);
  const playbackFrame = frameHistory[playbackIndex];
  const hasPlayback = frameHistory.length > 1;

  return (
    <div className={`rounded-xl border bg-white shadow-sm overflow-hidden ${riskColor}`}>
      {/* Header: Student Info */}
      <div className="flex items-center justify-between px-4 py-3 bg-gray-50 border-b border-gray-100">
        <div className="flex items-center gap-3">
          <div className="flex h-10 w-10 items-center justify-center rounded-full bg-indigo-100 text-indigo-600 font-bold text-sm">
            {s.studentName?.[0] || '?'}
          </div>
          <div>
            <p className="font-semibold text-gray-900 text-sm">{s.studentName || 'Student'}</p>
            <p className="text-xs text-gray-500">
              ID: {s.studentId} &middot; {s.studentEmail}
            </p>
          </div>
        </div>
        <div className="flex items-center gap-2">
          <StatusBadge status={s.status} />
          <CandidateStatusBadge status={candidateStatus} />
          <RiskBadge score={s.riskScore} />
          {s.flagged && (
            <span className="inline-flex items-center gap-1 rounded-full bg-orange-100 px-2 py-0.5 text-[10px] font-semibold text-orange-700">
              <Flag className="h-2.5 w-2.5" /> Flagged
            </span>
          )}
        </div>
      </div>

      {/* Live Feed: Webcam */}
      <div className="p-3 grid grid-cols-1 md:grid-cols-2 gap-3">
        <div className="space-y-1">
          <div className="flex items-center gap-1 text-xs font-medium text-gray-600">
            <Camera className="h-3 w-3" />
            <span>Webcam Feed</span>
            {isActive && <LiveDot />}
          </div>
          <div className="relative aspect-video bg-gray-900 rounded-lg overflow-hidden">
            {webcamData?.frame ? (
              <img
                src={`data:image/jpeg;base64,${webcamData.frame}`}
                alt="Webcam"
                className="w-full h-full object-cover"
              />
            ) : (
              <FeedPlaceholder label="Waiting for webcam..." icon={Camera} />
            )}
          </div>
        </div>

        <div className="space-y-1">
          <div className="flex items-center gap-1 text-xs font-medium text-gray-600">
            <Monitor className="h-3 w-3" />
            <span>Screen View</span>
            {isActive && <LiveDot />}
          </div>
          <div className="relative aspect-video bg-gray-900 rounded-lg overflow-hidden">
            {webcamData?.screenFrame ? (
              <img
                src={`data:image/jpeg;base64,${webcamData.screenFrame}`}
                alt="Candidate screen"
                className="w-full h-full object-cover"
              />
            ) : (
              <FeedPlaceholder label="Waiting for screen share..." icon={Monitor} />
            )}
          </div>
        </div>
      </div>

      {/* Violations Info */}
      <div className="px-4 py-2 border-t border-gray-100">
        <div className="flex items-center justify-between text-xs mb-1">
          <div className="flex items-center gap-4">
            <span className="text-gray-500">
              Violations: <strong className="text-gray-800">{s.totalViolations || 0}</strong>
            </span>
            <span className="text-gray-500">
              Warnings: <strong className="text-gray-800">{s.totalWarnings || 0}</strong>
            </span>
            <span className="text-gray-500">
              Risk: <strong className={getRiskTextColor(s.riskScore)}>
                {Math.round(s.riskScore || 0)}%
              </strong>
            </span>
          </div>
          <div className="flex items-center gap-2">
            {s.webcamReady && <span className="text-green-600 flex items-center gap-0.5"><Wifi className="h-3 w-3" /> Cam</span>}
            {!s.webcamReady && <span className="text-red-400 flex items-center gap-0.5"><WifiOff className="h-3 w-3" /> Cam</span>}
            {s.screenReady && <span className="text-green-600 flex items-center gap-0.5"><Wifi className="h-3 w-3" /> Screen</span>}
            {!s.screenReady && <span className="text-red-400 flex items-center gap-0.5"><WifiOff className="h-3 w-3" /> Screen</span>}
          </div>
        </div>

        {/* Latest Violation Alert */}
        {s.latestViolationType && (
          <div className="mt-1 rounded-md bg-red-50 border border-red-200 px-3 py-1.5 flex items-center gap-2 text-xs">
            <SeverityDot severity={s.latestViolationSeverity} />
            <span className="font-mono font-medium text-red-700">{s.latestViolationType}</span>
            <span className="text-red-500 truncate flex-1">{s.latestViolationDetails}</span>
            {s.latestViolationAt && (
              <span className="text-red-400 whitespace-nowrap">
                {new Date(s.latestViolationAt).toLocaleTimeString()}
              </span>
            )}
          </div>
        )}
      </div>

      {/* Action Buttons */}
      <div className="flex flex-wrap gap-2 px-4 py-3 bg-gray-50 border-t border-gray-100">
        <button
          onClick={() => onWarn(s.sessionId)}
          className="flex-1 inline-flex items-center justify-center gap-1.5 rounded-lg bg-yellow-500 px-3 py-2 text-xs font-medium text-white hover:bg-yellow-600 transition-colors"
        >
          <AlertTriangle className="h-3.5 w-3.5" /> Warn
        </button>
        <button
          onClick={() => onReject(s.sessionId)}
          className="flex-1 inline-flex items-center justify-center gap-1.5 rounded-lg bg-rose-600 px-3 py-2 text-xs font-medium text-white hover:bg-rose-700 transition-colors"
        >
          <XCircle className="h-3.5 w-3.5" /> Reject
        </button>
        <button
          onClick={() => onFlag(s.sessionId)}
          disabled={s.flagged}
          className="flex-1 inline-flex items-center justify-center gap-1.5 rounded-lg bg-orange-500 px-3 py-2 text-xs font-medium text-white hover:bg-orange-600 disabled:opacity-50 transition-colors"
        >
          <Flag className="h-3.5 w-3.5" /> {s.flagged ? 'Flagged' : 'Flag'}
        </button>
        <button
          onClick={() => onTerminate(s.sessionId)}
          disabled={terminating}
          className="flex-1 inline-flex items-center justify-center gap-1.5 rounded-lg bg-red-500 px-3 py-2 text-xs font-medium text-white hover:bg-red-600 disabled:opacity-50 transition-colors"
        >
          <MonitorOff className="h-3.5 w-3.5" /> Terminate
        </button>
        <button
          onClick={() => onMarkInvalid(s.sessionId)}
          disabled={s.status === 'INVALIDATED'}
          className="flex-1 inline-flex items-center justify-center gap-1.5 rounded-lg bg-gray-700 px-3 py-2 text-xs font-medium text-white hover:bg-gray-800 disabled:opacity-50 transition-colors"
        >
          <Ban className="h-3.5 w-3.5" /> {s.status === 'INVALIDATED' ? 'Invalid' : 'Mark Invalid'}
        </button>
        <button
          onClick={() => {
            setPlaybackIndex(Math.max(frameHistory.length - 1, 0));
            setShowPlayback(true);
          }}
          disabled={!hasPlayback}
          className="flex-1 inline-flex items-center justify-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-2 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-50 transition-colors"
          title={hasPlayback ? 'Open session playback' : 'Playback will be available after more live frames are captured'}
        >
          <Play className="h-3.5 w-3.5" /> Playback
        </button>
      </div>

      {showPlayback && (
        <PlaybackModal
          studentName={s.studentName}
          sessionId={s.sessionId}
          frames={frameHistory}
          playbackFrame={playbackFrame}
          playbackIndex={playbackIndex}
          setPlaybackIndex={setPlaybackIndex}
          isPlaying={isPlaying}
          setIsPlaying={setIsPlaying}
          onClose={() => {
            setIsPlaying(false);
            setShowPlayback(false);
          }}
        />
      )}
    </div>
  );
}

function PlaybackModal({
  studentName,
  sessionId,
  frames,
  playbackFrame,
  playbackIndex,
  setPlaybackIndex,
  isPlaying,
  setIsPlaying,
  onClose,
}) {
  const total = frames.length;
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
      <div className="w-full max-w-3xl rounded-xl bg-white shadow-xl overflow-hidden">
        <div className="flex items-center justify-between border-b border-gray-200 px-4 py-3">
          <div>
            <h3 className="text-sm font-semibold text-gray-900">Session Playback</h3>
            <p className="text-xs text-gray-500">{studentName || 'Student'} - {sessionId}</p>
          </div>
          <button onClick={onClose} className="rounded-lg px-3 py-1.5 text-xs text-gray-600 hover:bg-gray-100">Close</button>
        </div>

        <div className="p-4">
          <div className="aspect-video rounded-lg bg-gray-900 overflow-hidden border border-gray-200">
            {playbackFrame?.frame ? (
              <img
                src={`data:image/jpeg;base64,${playbackFrame.frame}`}
                alt="Session playback frame"
                className="h-full w-full object-cover"
              />
            ) : (
              <FeedPlaceholder label="No recorded frames available" icon={Camera} />
            )}
          </div>

          <div className="mt-3 flex flex-wrap items-center gap-2">
            <button
              onClick={() => setIsPlaying((p) => !p)}
              disabled={total <= 1}
              className="rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {isPlaying ? 'Pause' : 'Play'}
            </button>
            <button
              onClick={() => {
                setIsPlaying(false);
                setPlaybackIndex((idx) => Math.max(0, idx - 1));
              }}
              disabled={playbackIndex <= 0}
              className="rounded-lg bg-gray-100 px-3 py-1.5 text-xs font-medium text-gray-700 hover:bg-gray-200 disabled:opacity-50"
            >
              Prev
            </button>
            <button
              onClick={() => {
                setIsPlaying(false);
                setPlaybackIndex((idx) => Math.min(total - 1, idx + 1));
              }}
              disabled={playbackIndex >= total - 1}
              className="rounded-lg bg-gray-100 px-3 py-1.5 text-xs font-medium text-gray-700 hover:bg-gray-200 disabled:opacity-50"
            >
              Next
            </button>
            <span className="ml-auto text-xs text-gray-500">
              Frame {Math.min(playbackIndex + 1, total)}/{total}
            </span>
          </div>

          <input
            type="range"
            min={0}
            max={Math.max(total - 1, 0)}
            value={Math.min(playbackIndex, Math.max(total - 1, 0))}
            onChange={(e) => {
              setIsPlaying(false);
              setPlaybackIndex(Number(e.target.value));
            }}
            className="mt-3 w-full"
          />

          <p className="mt-1 text-xs text-gray-500">
            Captured at: {playbackFrame?.timestamp ? new Date(playbackFrame.timestamp).toLocaleTimeString() : 'N/A'}
          </p>
        </div>
      </div>
    </div>
  );
}

// ─── Pending Approval Tab ────────────────────────────────────

function PendingTab({ sessions, loading, onApprove, onReject, approving, rejecting }) {
  if (loading) return <LoadingSpinner />;
  if (!sessions.length) return <EmptyState message="No sessions pending approval." />;

  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
      {sessions.map((s) => (
        <div key={s.sessionId} className="rounded-xl border border-gray-200 bg-white p-5 shadow-sm">
          <div className="flex items-center gap-3 mb-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-full bg-indigo-100 text-indigo-600 font-bold text-sm">
              {s.studentName?.[0] || '?'}
            </div>
            <div>
              <p className="font-medium text-gray-900 text-sm">{s.studentName || 'Student'}</p>
              <p className="text-xs text-gray-500">{s.studentEmail}</p>
              <p className="text-xs text-gray-400">ID: {s.studentId}</p>
            </div>
          </div>
          <div className="flex items-center gap-2 mb-3">
            <StatusBadge status={s.approvalStatus} />
            {s.webcamReady && <span className="text-xs text-green-600">Webcam ✓</span>}
          </div>
          <div className="flex gap-2">
            <button
              onClick={() => onApprove(s.sessionId)}
              disabled={approving}
              className="flex-1 inline-flex items-center justify-center gap-1 rounded-lg bg-green-500 px-3 py-2 text-xs font-medium text-white hover:bg-green-600 disabled:opacity-50"
            >
              <CheckCircle className="h-3.5 w-3.5" /> Approve
            </button>
            <button
              onClick={() => onReject(s.sessionId)}
              disabled={rejecting}
              className="flex-1 inline-flex items-center justify-center gap-1 rounded-lg bg-red-500 px-3 py-2 text-xs font-medium text-white hover:bg-red-600 disabled:opacity-50"
            >
              <XCircle className="h-3.5 w-3.5" /> Reject
            </button>
          </div>
        </div>
      ))}
    </div>
  );
}

// ─── Violation Logs Tab ──────────────────────────────────────

function LogsTab({ logs, loading }) {
  if (loading) return <LoadingSpinner />;
  const violations = logs || [];
  if (!violations.length) return <EmptyState message="No violation logs for this assessment." />;

  return (
    <div className="rounded-xl border border-gray-200 bg-white overflow-hidden">
      <div className="overflow-auto max-h-150">
        <table className="min-w-full divide-y divide-gray-100">
          <thead className="bg-gray-50 sticky top-0">
            <tr>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Student</th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Severity</th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Type</th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Details</th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Confidence</th>
              <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Time</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-50">
            {violations.map((v, i) => (
              <tr key={`${v.violationType}-${v.timestamp || i}`} className="hover:bg-gray-50">
                <td className="px-4 py-2 text-xs">
                  <div>
                    <span className="font-medium text-gray-800">{v.studentName || '—'}</span>
                    {v.studentId && <span className="ml-1 text-gray-400">#{v.studentId}</span>}
                  </div>
                </td>
                <td className="px-4 py-2 text-xs">
                  <div className="flex items-center gap-1.5">
                    <SeverityDot severity={v.severity} />
                    <span className="font-medium">{v.severity}</span>
                  </div>
                </td>
                <td className="px-4 py-2 text-xs font-mono text-gray-700">{v.violationType}</td>
                <td className="px-4 py-2 text-xs text-gray-600 max-w-xs truncate">{formatEventDetails(v.details)}</td>
                <td className="px-4 py-2 text-xs text-gray-600">
                  {v.confidence == null ? '—' : `${(v.confidence * 100).toFixed(0)}%`}
                </td>
                <td className="px-4 py-2 text-xs text-gray-400 whitespace-nowrap">
                  {v.timestamp ? new Date(v.timestamp).toLocaleTimeString() : '—'}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

function AnalyticsTab({ analytics, loading, selectedAssessmentId }) {
  if (loading) return <LoadingSpinner />;

  const exportSummary = () => {
    const report = {
      generatedAt: new Date().toISOString(),
      assessmentId: selectedAssessmentId,
      totalEvents: analytics.totalEvents,
      totalViolations: analytics.totalViolations,
      totalWarnings: analytics.totalWarnings,
      averageRiskScore: analytics.averageRiskScore,
      maxRiskScore: analytics.maxRiskScore,
      statusCounts: analytics.statusCounts,
      severity: analytics.bySeverity,
      topTypes: analytics.topTypes,
      topPatterns: analytics.topPatterns,
      students: analytics.studentRows,
      timeline: analytics.timeline,
    };

    const blob = new Blob([JSON.stringify(report, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `exam-summary-${selectedAssessmentId}-${new Date().toISOString().slice(0, 19).replace(/[:T]/g, '-')}.json`;
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
        <StatCard icon={FileText} label="Total Events" value={analytics.totalEvents} color="blue" />
        <StatCard icon={AlertTriangle} label="Violations" value={analytics.totalViolations} color="yellow" />
        <StatCard icon={AlertTriangle} label="Warnings" value={analytics.totalWarnings} color="green" />
        <StatCard icon={AlertTriangle} label="High Severity" value={analytics.bySeverity.HIGH || 0} color="red" />
      </div>

      <div className="rounded-xl border border-gray-200 bg-white p-4 shadow-sm">
        <h3 className="mb-3 text-sm font-semibold text-gray-800">Final Status Distribution</h3>
        <div className="grid grid-cols-2 md:grid-cols-4 gap-2">
          {Object.entries(analytics.statusCounts || {}).map(([status, count]) => (
            <div key={status} className="rounded-lg border border-gray-200 bg-gray-50 px-3 py-2 text-xs">
              <p className="font-semibold text-gray-700">{status}</p>
              <p className="text-gray-500">{count}</p>
            </div>
          ))}
          {Object.keys(analytics.statusCounts || {}).length === 0 && (
            <p className="text-xs text-gray-500">No status data available yet.</p>
          )}
        </div>
        <div className="mt-3 text-xs text-gray-600">
          <span className="mr-4">Average Risk: <strong>{Math.round(analytics.averageRiskScore || 0)}%</strong></span>
          <span>Max Risk: <strong>{Math.round(analytics.maxRiskScore || 0)}%</strong></span>
        </div>
      </div>

      <div className="rounded-xl border border-gray-200 bg-white p-4 shadow-sm">
        <div className="flex items-center justify-between mb-3">
          <h3 className="text-sm font-semibold text-gray-800">Exam Summary Report</h3>
          <button
            onClick={exportSummary}
            className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-indigo-700"
          >
            Export JSON Report
          </button>
        </div>
        <div className="grid md:grid-cols-2 gap-3">
          <div className="rounded-lg bg-gray-50 p-3">
            <p className="text-xs font-semibold text-gray-700 mb-2">Top Event Types</p>
            <ul className="space-y-1 text-xs text-gray-600">
              {(analytics.topTypes.length ? analytics.topTypes : [{ type: 'No violations', count: 0 }]).map((t) => (
                <li key={t.type} className="flex justify-between">
                  <span>{t.type}</span>
                  <strong>{t.count}</strong>
                </li>
              ))}
            </ul>
          </div>
          <div className="rounded-lg bg-gray-50 p-3">
            <p className="text-xs font-semibold text-gray-700 mb-2">Behavior Patterns</p>
            <ul className="space-y-1 text-xs text-gray-600 mb-3">
              {(analytics.topPatterns.length ? analytics.topPatterns : [{ pattern: 'N/A', count: 0 }]).map((item) => (
                <li key={item.pattern} className="flex justify-between">
                  <span>{item.pattern}</span>
                  <strong>{item.count}</strong>
                </li>
              ))}
            </ul>
            <p className="text-xs font-semibold text-gray-700 mb-2">Violation Timeline</p>
            <div className="space-y-1 max-h-44 overflow-auto">
              {(analytics.timeline.length ? analytics.timeline : [{ minute: 'N/A', count: 0 }]).map((point) => (
                <div key={point.minute} className="flex items-center gap-2 text-xs text-gray-600">
                  <span className="w-12 shrink-0 font-mono text-gray-500">{point.minute}</span>
                  <div className="h-2 rounded bg-indigo-200" style={{ width: `${Math.max(8, point.count * 12)}px` }} />
                  <span>{point.count}</span>
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>

      <div className="rounded-xl border border-gray-200 bg-white overflow-hidden">
        <div className="px-4 py-3 border-b border-gray-100">
          <h3 className="text-sm font-semibold text-gray-800">Risk Score Per Candidate</h3>
        </div>
        <div className="overflow-auto max-h-120">
          <table className="min-w-full divide-y divide-gray-100">
            <thead className="bg-gray-50 sticky top-0">
              <tr>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Candidate</th>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Risk</th>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Violations</th>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Warnings</th>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">High Severity</th>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Final Status</th>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Latest</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-50">
              {(analytics.studentRows.length ? analytics.studentRows : [{ studentName: 'No candidates', riskScore: 0, violations: 0, warnings: 0, highSeverity: 0, lastViolationAt: null }]).map((row, idx) => (
                <tr key={`${row.studentId || row.studentName}-${idx}`} className="hover:bg-gray-50">
                  <td className="px-4 py-2 text-xs text-gray-800">{row.studentName}{row.studentId ? ` (#${row.studentId})` : ''}</td>
                  <td className="px-4 py-2 text-xs">
                    <span className={getRiskTextColor(row.riskScore)}>{Math.round(row.riskScore || 0)}%</span>
                  </td>
                  <td className="px-4 py-2 text-xs text-gray-700">{row.violations || 0}</td>
                  <td className="px-4 py-2 text-xs text-gray-700">{row.warnings || 0}</td>
                  <td className="px-4 py-2 text-xs text-gray-700">{row.highSeverity || 0}</td>
                  <td className="px-4 py-2 text-xs text-gray-700">{row.status || 'UNKNOWN'}</td>
                  <td className="px-4 py-2 text-xs text-gray-500">{row.lastViolationAt ? new Date(row.lastViolationAt).toLocaleTimeString() : '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}

// ─── Real-time Alert Banner ──────────────────────────────────

function AlertBanner({ alerts, onClear }) {
  const latestAlerts = alerts.slice(0, 5);

  return (
    <div className="rounded-xl border border-red-200 bg-red-50 overflow-hidden">
      <div className="flex items-center justify-between px-4 py-2 bg-red-100 border-b border-red-200">
        <div className="flex items-center gap-2 text-sm font-medium text-red-800">
          <AlertTriangle className="h-4 w-4" />
          Real-time Alerts ({alerts.length})
        </div>
        <button onClick={onClear} className="text-xs text-red-600 hover:text-red-800 underline">
          Clear
        </button>
      </div>
      <div className="divide-y divide-red-100 max-h-40 overflow-auto">
        {latestAlerts.map((alert) => (
          <div key={alert.id} className="flex items-center gap-3 px-4 py-2 text-xs">
            <SeverityDot severity={alert.severity} />
            <span className="font-medium text-red-800">{alert.studentName}</span>
            <span className="font-mono text-red-700">{alert.violationLabel || prettifyViolationType(alert.violationType)}</span>
            <span className="text-red-500 truncate flex-1">{alert.details}</span>
            <span className="text-red-400 whitespace-nowrap">
              {alert.timestamp.toLocaleTimeString()}
            </span>
          </div>
        ))}
      </div>
    </div>
  );
}

// ─── Tiny UI Helpers ─────────────────────────────────────────

function StatCard({ icon, label, value, color }) {
  const colors = {
    indigo: 'bg-indigo-50 text-indigo-600',
    blue: 'bg-blue-50 text-blue-600',
    red: 'bg-red-50 text-red-600',
    yellow: 'bg-yellow-50 text-yellow-600',
    green: 'bg-green-50 text-green-600',
  };

  return (
    <div className="rounded-xl border border-gray-200 bg-white p-4 shadow-sm">
      <div className="flex items-center gap-3">
        <div className={`rounded-lg p-2 ${colors[color]}`}>
          {createElement(icon, { className: 'h-5 w-5' })}
        </div>
        <div>
          <p className="text-2xl font-bold text-gray-900">{value}</p>
          <p className="text-xs text-gray-500">{label}</p>
        </div>
      </div>
    </div>
  );
}

function FeedPlaceholder({ label, icon }) {
  return (
    <div className="flex flex-col items-center justify-center h-full text-gray-500">
      {createElement(icon, { className: 'h-8 w-8 mb-1 text-gray-600' })}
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

function EmptyState({ message }) {
  return (
    <div className="text-center py-16 text-gray-500">
      <Users className="mx-auto h-10 w-10 mb-3 text-gray-300" />
      <p className="text-sm">{message}</p>
    </div>
  );
}

function StatusBadge({ status }) {
  const colors = {
    PENDING: 'bg-yellow-100 text-yellow-700',
    PENDING_APPROVAL: 'bg-yellow-100 text-yellow-700',
    APPROVED: 'bg-green-100 text-green-700',
    IN_PROGRESS: 'bg-blue-100 text-blue-700',
    COMPLETED: 'bg-gray-100 text-gray-600',
    ENDED: 'bg-gray-100 text-gray-600',
    REJECTED: 'bg-red-100 text-red-700',
    TERMINATED: 'bg-red-100 text-red-700',
    INVALIDATED: 'bg-gray-800 text-white',
  };
  return (
    <span className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-semibold ${
      colors[status] || 'bg-gray-100 text-gray-600'
    }`}>
      {status}
    </span>
  );
}

function CandidateStatusBadge({ status }) {
  const color = status === 'SUSPICIOUS' ? 'bg-red-100 text-red-700' : 'bg-green-100 text-green-700';
  return (
    <span className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-semibold ${color}`}>
      {status}
    </span>
  );
}

function RiskBadge({ score }) {
  let color = 'text-green-600 bg-green-50';
  if (score > 70) color = 'text-red-600 bg-red-50';
  else if (score > 40) color = 'text-yellow-600 bg-yellow-50';
  return (
    <span className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-bold ${color}`}>
      Risk: {score ?? 0}%
    </span>
  );
}

function SeverityDot({ severity }) {
  const colorMap = { CRITICAL: 'bg-red-500', HIGH: 'bg-orange-500', MEDIUM: 'bg-yellow-500' };
  const color = colorMap[severity] || 'bg-blue-400';
  return <span className={`inline-block h-2 w-2 rounded-full ${color}`} />;
}
>>>>>>> Stashed changes
