import { createElement, useState, useCallback, useMemo } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Shield, Users, AlertTriangle, CheckCircle, XCircle,
  Eye, Send, MonitorOff, RefreshCw, Clock, Camera,
  Wifi, WifiOff, Activity, Flag, Ban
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
  getLatestFrame,
} from '../../features/proctoring/proctoringService';
import { getAllAssessments } from '../../features/assessment/assessmentService';
import useWebSocket from '../../hooks/useWebSocket';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';

const FRAME_POLL_INTERVAL = 4000; // poll frames every 4 seconds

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
  const [tab, setTab] = useState('live'); // 'pending' | 'live' | 'logs'
  const [warnModalSession, setWarnModalSession] = useState(null);
  const [warnMessage, setWarnMessage] = useState('');
  const [flagModalSession, setFlagModalSession] = useState(null);
  const [flagReason, setFlagReason] = useState('');
  const [realtimeAlerts, setRealtimeAlerts] = useState([]);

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
    refetchInterval: 10000,
  });

  // ── Live monitored sessions ─────────────────────────────────
  const { data: liveSessions = [], isLoading: loadingLive } = useQuery({
    queryKey: ['monitor-sessions', selectedAssessmentId],
    queryFn: () => getMonitorSessions(selectedAssessmentId),
    enabled: !!selectedAssessmentId,
    refetchInterval: 5000,
  });

  // ── Assessment logs ─────────────────────────────────────────
  const { data: assessmentLogs, isLoading: loadingLogs } = useQuery({
    queryKey: ['assessment-logs', selectedAssessmentId],
    queryFn: () => getAssessmentLogs(selectedAssessmentId),
    enabled: !!selectedAssessmentId && tab === 'logs',
  });

  // ── WebSocket real-time updates + alerts ────────────────────
  const handleAlert = useCallback((data) => {
    if (data.event === 'ALERT' && data.violations?.length > 0) {
      const newAlerts = data.violations.map((v) => ({
        id: `${data.sessionId}-${Date.now()}-${Math.random()}`,
        sessionId: data.sessionId,
        studentName: data.studentName,
        studentId: data.studentId,
        ...v,
        timestamp: new Date(),
      }));
      setRealtimeAlerts((prev) => [...newAlerts, ...prev].slice(0, 50));
    }
  }, []);

  const wsSubscriptions = useMemo(() => {
    if (!selectedAssessmentId) return [];
    return [
      {
        destination: `/topic/proctoring/assessment/${selectedAssessmentId}/pending`,
        callback: () => queryClient.invalidateQueries({ queryKey: ['pending-sessions', selectedAssessmentId] }),
      },
      {
        destination: `/topic/proctoring/assessment/${selectedAssessmentId}/live`,
        callback: () => queryClient.invalidateQueries({ queryKey: ['monitor-sessions', selectedAssessmentId] }),
      },
      {
        destination: `/topic/proctoring/assessment/${selectedAssessmentId}/alerts`,
        callback: handleAlert,
      },
    ];
  }, [selectedAssessmentId, queryClient, handleAlert]);

  useWebSocket({ enabled: !!selectedAssessmentId, subscriptions: wsSubscriptions });

  // ── Mutations ───────────────────────────────────────────────
  const invalidateAll = () => {
    queryClient.invalidateQueries({ queryKey: ['pending-sessions'] });
    queryClient.invalidateQueries({ queryKey: ['monitor-sessions'] });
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
    onSuccess: () => { toast.success('Session terminated'); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || 'Termination failed'),
  });

  const flagMut = useMutation({
    mutationFn: ({ sessionId, reason }) => flagSession(sessionId, reason),
    onSuccess: () => { toast.success('Session flagged'); setFlagModalSession(null); setFlagReason(''); invalidateAll(); },
    onError: (e) => toast.error(e.response?.data?.message || 'Flagging failed'),
  });

  const markInvalidMut = useMutation({
    mutationFn: markSessionInvalid,
    onSuccess: () => { toast.success('Session marked as invalid'); invalidateAll(); },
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
  const totalActive = liveSessions.length;
  const inProgress = liveSessions.filter((s) => s.status === 'IN_PROGRESS').length;
  const highRisk = liveSessions.filter((s) => (s.riskScore || 0) > 70).length;
  const totalViolations = liveSessions.reduce((sum, s) => sum + (s.totalViolations || 0), 0);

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
          </div>

          {/* Real-time Alert Banner */}
          {realtimeAlerts.length > 0 && (
            <AlertBanner alerts={realtimeAlerts} onClear={() => setRealtimeAlerts([])} />
          )}

          {/* Tabs */}
          <div className="border-b border-gray-200">
            <nav className="flex -mb-px space-x-8">
              {[
                { key: 'live', label: 'Live Monitor', icon: Eye, count: liveSessions.length },
                { key: 'pending', label: 'Pending Approval', icon: Clock, count: pendingSessions.length },
                { key: 'logs', label: 'Violation Logs', icon: AlertTriangle },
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
            <LiveMonitorTab
              sessions={liveSessions}
              loading={loadingLive}
              onWarn={(id) => setWarnModalSession(id)}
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

function LiveMonitorTab({ sessions, loading, onWarn, onTerminate, onFlag, onMarkInvalid, terminating }) {
  if (loading) return <LoadingSpinner />;
  if (!sessions.length) return <EmptyState message="No active proctored sessions." />;

  return (
    <div className="grid gap-5 sm:grid-cols-1 lg:grid-cols-2 xl:grid-cols-2">
      {sessions.map((s) => (
        <StudentMonitorPanel
          key={s.sessionId}
          session={s}
          onWarn={onWarn}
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

function StudentMonitorPanel({ session, onWarn, onTerminate, onFlag, onMarkInvalid, terminating }) {
  const s = session;
  const isActive = s.status === 'IN_PROGRESS';

  // Poll webcam frame
  const { data: webcamData } = useQuery({
    queryKey: ['webcam-frame', s.sessionId],
    queryFn: () => getLatestFrame(s.sessionId).catch(() => null),
    refetchInterval: isActive ? FRAME_POLL_INTERVAL : false,
    enabled: isActive,
    retry: false,
  });

  const riskColor = getRiskBorderColor(s.riskScore);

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
          <RiskBadge score={s.riskScore} />
          {s.flagged && (
            <span className="inline-flex items-center gap-1 rounded-full bg-orange-100 px-2 py-0.5 text-[10px] font-semibold text-orange-700">
              <Flag className="h-2.5 w-2.5" /> Flagged
            </span>
          )}
        </div>
      </div>

      {/* Live Feed: Webcam */}
      <div className="p-3">
        {/* Webcam Feed */}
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
      </div>

      {/* Violations Info */}
      <div className="px-4 py-2 border-t border-gray-100">
        <div className="flex items-center justify-between text-xs mb-1">
          <div className="flex items-center gap-4">
            <span className="text-gray-500">
              Violations: <strong className="text-gray-800">{s.totalViolations || 0}</strong>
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
                <td className="px-4 py-2 text-xs text-gray-600 max-w-xs truncate">{v.details}</td>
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
            <span className="font-mono text-red-700">{alert.violationType}</span>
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
