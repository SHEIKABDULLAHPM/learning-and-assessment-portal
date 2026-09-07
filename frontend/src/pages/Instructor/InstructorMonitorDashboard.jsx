import {
  createElement,
  useState,
  useCallback,
  useMemo,
  useEffect,
} from "react";
import {
  Shield,
  Users,
  AlertTriangle,
  Eye,
  Send,
  MonitorOff,
  RefreshCw,
  Clock,
  Monitor,
  Activity,
  Flag,
  Ban,
  Play,
  ShieldCheck,
  ShieldAlert,
  Search,
  Radio,
  ChevronDown,
} from "lucide-react";
import toast from "react-hot-toast";
import { useQueryClient } from "@tanstack/react-query";
import useMonitorData, {
  normalizeRiskValue,
  normalizeCountValue,
  normalizeSeverityLevel,
  prettifyViolationType,
  getCandidateStatus,
  getRiskBorderColor,
  getRiskTextColor,
  StatusBadge,
} from "./monitoring/useMonitorData";
import { useLiveFrames, CompactStat } from "./monitoring/sharedComponents";
import LoadingSpinner from "../../components/common/LoadingSpinner";
import ConfirmDialog from "../../components/common/ConfirmDialog";
import PageHeader from "../../components/common/PageHeader";
import EmptyState from "../../components/ui/EmptyState";
import Badge from "../../components/ui/Badge";
import Button from "../../components/ui/Button";

// ─── Main Component (Live Streams only) ─────────────────────

export default function InstructorMonitorDashboard() {
  const queryClient = useQueryClient();
  const {
    selectedAssessmentId,
    setSelectedAssessmentId,
    assessments,
    proctoringPolicy,
    isAiProctored,
    mergedLiveSessions,
    loadingLive,
    realtimeAlerts,
    setRealtimeAlerts,
    totalActive,
    inProgress,
    highRisk,
    totalViolations,
    totalWarnings,
    refreshing,
    handleRefresh,
    warnMut,
    rejectMut,
    terminateMut,
    flagMut,
    markInvalidMut,
    allowRejoinMut,
    extendTimeMut,
    aiToggleMut,
    invalidateAll,
    mergeLiveSessionPatch,
  } = useMonitorData("live");

  const [warnModalSession, setWarnModalSession] = useState(null);
  const [warnMessage, setWarnMessage] = useState("");
  const [flagModalSession, setFlagModalSession] = useState(null);
  const [flagReason, setFlagReason] = useState("");
  const [riskFilter, setRiskFilter] = useState("all");
  const [statusFilter, setStatusFilter] = useState("all");
  const [suspiciousOnly, setSuspiciousOnly] = useState(false);
  const [candidateSearch, setCandidateSearch] = useState("");
  const [confirmDialog, setConfirmDialog] = useState(null);
  const [extendTimeDialog, setExtendTimeDialog] = useState(null);
  const [extendTimeForm, setExtendTimeForm] = useState({
    minutes: 15,
    reason: "",
  });

  // ── Filtered live sessions ──────────────────────────────────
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

  // ── Warning/Flag handlers ──────────────────────────────────
  const handleSendWarn = useCallback(() => {
    if (!warnModalSession || !warnMessage.trim()) return;
    warnMut.mutate({ sessionId: warnModalSession, message: warnMessage.trim() });
    setWarnModalSession(null);
    setWarnMessage("");
  }, [warnModalSession, warnMessage, warnMut]);

  const handleSendFlag = useCallback(() => {
    if (!flagModalSession || !flagReason.trim()) return;
    flagMut.mutate({ sessionId: flagModalSession, reason: flagReason.trim() });
    setFlagModalSession(null);
    setFlagReason("");
  }, [flagModalSession, flagReason, flagMut]);

  return (
    <div className="space-y-4">
      <PageHeader
        title="Live Proctoring Center"
        subtitle="Monitor student streams, real-time alerts, and violations in real-time."
        variant="hero"
        eyebrow="Live Monitoring"
        icon={Eye}
        actions={
          selectedAssessmentId && (
            <button
              onClick={handleRefresh}
              disabled={refreshing}
              className="inline-flex items-center gap-2 rounded-lg border border-gray-200 bg-white px-3 py-2 text-sm font-semibold text-gray-700 shadow-sm hover:bg-gray-50 disabled:opacity-70 transition-colors"
            >
              <RefreshCw
                className={`h-4 w-4 ${refreshing ? "animate-spin" : ""}`}
              />
              {refreshing ? "Refreshing..." : "Refresh"}
            </button>
          )
        }
      />

      {/* ── Assessment selector ── */}
      <div className="rounded-xl border border-gray-200 bg-white p-3 shadow-sm">
        <div className="flex flex-wrap items-end gap-2.5">
          <div className="relative min-w-64 flex-1">
            <label className="mb-1 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-gray-500">
              <Monitor className="h-3.5 w-3.5" />
              Choose Assessment
            </label>
            <div className="relative">
              <select
                className="w-full appearance-none rounded-lg border border-gray-300 bg-white py-2 pl-3.5 pr-9 text-sm text-gray-800 focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
                value={selectedAssessmentId}
                onChange={(e) => {
                  setSelectedAssessmentId(e.target.value);
                  setRealtimeAlerts([]);
                }}
              >
                <option value="">All Assessments</option>
                {assessments.map((a) => (
                  <option key={a.assessmentId} value={a.assessmentId}>
                    {a.title}
                  </option>
                ))}
              </select>
              <ChevronDown className="pointer-events-none absolute right-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-400" />
            </div>
          </div>

          {selectedAssessmentId && (
            <>
              <div
                className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 text-xs font-semibold ring-1 ring-inset ${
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
              </div>

              <div className="flex items-center gap-1.5 pb-0.5">
                <Button
                  variant="success"
                  size="xs"
                  onClick={() => aiToggleMut.mutate({ aiProctoring: true })}
                  disabled={
                    aiToggleMut.isPending || !!proctoringPolicy?.aiProctoring
                  }
                >
                  <Play className="h-3 w-3" /> AI On
                </Button>
                <Button
                  variant="secondary"
                  size="xs"
                  onClick={() => aiToggleMut.mutate({ aiProctoring: false })}
                  disabled={
                    aiToggleMut.isPending || !proctoringPolicy?.aiProctoring
                  }
                >
                  <MonitorOff className="h-3 w-3" /> AI Off
                </Button>
              </div>
            </>
          )}
        </div>
      </div>

      {!selectedAssessmentId ? (
        <EmptyState
          icon={Shield}
          title="Select an assessment to begin monitoring"
          description="Choose an assessment from the dropdown above to view live student sessions, violations, and proctoring controls."
        />
      ) : (
        <>
          {/* ── Stats ── */}
          <div className="flex flex-wrap gap-2">
            <CompactStat
              icon={Users}
              label="Active"
              value={totalActive}
              tone="indigo"
            />
            <CompactStat
              icon={Activity}
              label="In Progress"
              value={inProgress}
              tone="blue"
            />
            {isAiProctored && (
              <CompactStat
                icon={AlertTriangle}
                label="High Risk"
                value={highRisk}
                tone="red"
              />
            )}
            {isAiProctored && (
              <CompactStat
                icon={Eye}
                label="Violations"
                value={totalViolations}
                tone="amber"
              />
            )}
            {isAiProctored && (
              <CompactStat
                icon={ShieldAlert}
                label="Warnings"
                value={totalWarnings}
                tone="emerald"
              />
            )}
          </div>

          {/* ── Real-time Alerts ── */}
          {realtimeAlerts.length > 0 && (
            <AlertBanner
              alerts={realtimeAlerts}
              onClear={() => setRealtimeAlerts([])}
            />
          )}

          {/* ── Filters ── */}
          <div className="rounded-xl border border-gray-200 bg-white p-3 shadow-sm">
            <div className="flex flex-wrap items-center gap-2.5">
              <div className="relative min-w-64 flex-1">
                <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-400" />
                <input
                  type="text"
                  value={candidateSearch}
                  onChange={(e) => setCandidateSearch(e.target.value)}
                  placeholder="Search student, email, ID, or session"
                  className="w-full rounded-lg border border-gray-300 py-2 pl-9 pr-3 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
                />
              </div>
              <select
                value={statusFilter}
                onChange={(e) => setStatusFilter(e.target.value)}
                className="rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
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
                  className="rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
                >
                  <option value="all">All risk</option>
                  <option value="high">High risk (&gt;70%)</option>
                  <option value="medium">Medium risk (41-70%)</option>
                  <option value="low">Low risk (0-40%)</option>
                </select>
              )}
              {isAiProctored && (
                <label className="inline-flex cursor-pointer items-center gap-2 rounded-lg border border-gray-300 px-3 py-2 text-sm text-gray-700 hover:bg-gray-50 transition-colors">
                  <input
                    type="checkbox"
                    checked={suspiciousOnly}
                    onChange={(e) => setSuspiciousOnly(e.target.checked)}
                    className="rounded border-gray-300 text-indigo-600 focus:ring-indigo-500"
                  />
                  Suspicious only
                </label>
              )}
              <p className="ml-auto text-xs text-gray-500">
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
          </div>

          {/* ── Live Streams ── */}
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
                message:
                  "Are you sure you want to terminate this session?",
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
                message:
                  "Allow this student to rejoin this assessment?",
              })
            }
            terminating={terminateMut.isPending}
            rejoining={allowRejoinMut.isPending}
            onExtendTime={(session) => setExtendTimeDialog(session)}
          />
        </>
      )}

      {/* ── Warn Modal ── */}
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

      {/* ── Flag Modal ── */}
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

      {/* ── Confirm Dialog ── */}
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

      {/* ── Time Extension Dialog ── */}
      {extendTimeDialog && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40">
          <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl">
            <h3 className="text-lg font-semibold mb-1">Extend Exam Time</h3>
            <p className="text-sm text-gray-500 mb-4">
              Grant extra time for{" "}
              <span className="font-medium text-gray-700">
                {extendTimeDialog.studentName || "this student"}
              </span>{" "}
              (ID: {extendTimeDialog.studentId})
            </p>
            <div className="mb-4">
              <label className="block text-sm font-medium text-gray-700 mb-1">
                Extension (minutes) *
              </label>
              <input
                type="number"
                min="1"
                max="480"
                value={extendTimeForm.minutes}
                onChange={(e) =>
                  setExtendTimeForm((prev) => ({
                    ...prev,
                    minutes: Number(e.target.value),
                  }))
                }
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
              />
            </div>
            <div className="mb-4">
              <label className="block text-sm font-medium text-gray-700 mb-1">
                Reason
              </label>
              <textarea
                rows={2}
                value={extendTimeForm.reason}
                onChange={(e) =>
                  setExtendTimeForm((prev) => ({
                    ...prev,
                    reason: e.target.value,
                  }))
                }
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
                placeholder="e.g. Technical issue, connectivity..."
              />
            </div>
            <div className="flex justify-end gap-3">
              <button
                onClick={() => {
                  setExtendTimeDialog(null);
                  setExtendTimeForm({ minutes: 15, reason: "" });
                }}
                className="rounded-lg px-4 py-2 text-sm text-gray-600 hover:bg-gray-100"
              >
                Cancel
              </button>
              <button
                onClick={() => {
                  if (!extendTimeForm.minutes || extendTimeForm.minutes <= 0) {
                    toast.error(
                      "Extension minutes must be a positive number",
                    );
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
                <Clock className="h-4 w-4" />{" "}
                {extendTimeMut.isPending ? "Extending..." : "Extend Time"}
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

// ─── Student Monitor Panel ──────────────────────────────────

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
  const canAllowRejoin = Boolean(
    s.status === "BLOCKED" ||
      (s.status === "RECONNECTED" && s.rejoinAllowed),
  );
  const candidateStatus = getCandidateStatus(s);

  const isAiProctored = proctoringPolicy?.aiProctoring !== false;
  const showWebcam = proctoringPolicy?.webcamMonitoring !== false;
  const showScreen = proctoringPolicy?.screenMonitoring !== false;

  const riskScore = normalizeRiskValue(s.riskScore, 0);
  const riskBorderColor = getRiskBorderColor(riskScore);
  const riskTextColor = getRiskTextColor(riskScore);

  const streamLive =
    s.status === "IN_PROGRESS" || s.status === "RECONNECTED";
  const { webcamFrame, screenFrame } = useLiveFrames(s.sessionId, streamLive);

  const webcamActive =
    showWebcam && (Boolean(s.webcamReady) || Boolean(webcamFrame));
  const screenActive =
    showScreen && (Boolean(s.screenReady) || Boolean(screenFrame));
  const feedCount = [webcamActive, screenActive].filter(Boolean).length;
  const feedGridClass =
    feedCount === 2
      ? "grid-cols-1 md:grid-cols-2"
      : feedCount === 1
        ? "grid-cols-1 max-w-2xl mx-auto"
        : "hidden";

  const webcamConnected = Boolean(s.webcamReady);
  const screenConnected = Boolean(s.screenReady);

  return (
    <div
      className={`rounded-2xl border bg-white shadow-sm overflow-hidden transition-shadow hover:shadow-md ${riskBorderColor}`}
    >
      {/* Header */}
      <div
        className={`relative px-3.5 py-2.5 ${
          isAiProctored && riskScore > 40
            ? "bg-gradient-to-r from-red-50 to-orange-50"
            : "bg-gradient-to-r from-indigo-50 to-blue-50"
        } border-b border-gray-100`}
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
                {s.studentEmail} • ID: {s.studentId}
              </p>
            </div>
          </div>
          <div className="flex items-center gap-2 shrink-0">
            {isAiProctored && riskScore > 0 && (
              <span
                className={`text-xs font-bold px-2 py-0.5 rounded-full ring-1 ring-inset ${riskTextColor} ${
                  riskScore > 70
                    ? "bg-red-50 ring-red-200"
                    : riskScore > 40
                      ? "bg-yellow-50 ring-yellow-200"
                      : "bg-green-50 ring-green-200"
                }`}
              >
                {Math.round(riskScore)}%
              </span>
            )}
            <StatusBadge status={s.status} />
          </div>
        </div>
      </div>

      {/* Streams */}
      <div className={`grid gap-2 p-3 ${feedGridClass}`}>
        {webcamActive && (
          <div className="relative rounded-xl overflow-hidden bg-gray-900 aspect-video">
            {webcamFrame ? (
              <img
                src={webcamFrame}
                alt="Webcam"
                className="w-full h-full object-cover"
              />
            ) : (
              <div className="absolute inset-0 flex items-center justify-center">
                <p className="text-xs text-gray-400">
                  {webcamConnected ? "Waiting for frame..." : "Connecting..."}
                </p>
              </div>
            )}
            <div className="absolute top-2 left-2 flex items-center gap-1.5">
              <Badge
                variant={webcamConnected ? "green" : "gray"}
                className="text-[10px]"
              >
                <Monitor className="h-3 w-3 mr-1 inline" />
                Webcam
              </Badge>
            </div>
          </div>
        )}
        {screenActive && (
          <div className="relative rounded-xl overflow-hidden bg-gray-900 aspect-video">
            {screenFrame ? (
              <img
                src={screenFrame}
                alt="Screen"
                className="w-full h-full object-cover"
              />
            ) : (
              <div className="absolute inset-0 flex items-center justify-center">
                <p className="text-xs text-gray-400">
                  {screenConnected ? "Waiting for frame..." : "Connecting..."}
                </p>
              </div>
            )}
            <div className="absolute top-2 left-2 flex items-center gap-1.5">
              <Badge
                variant={screenConnected ? "green" : "gray"}
                className="text-[10px]"
              >
                <Monitor className="h-3 w-3 mr-1 inline" />
                Screen
              </Badge>
            </div>
          </div>
        )}
        {!webcamActive && !screenActive && (
          <div className="flex items-center justify-center py-6 text-xs text-gray-400">
            No active streams
          </div>
        )}
      </div>

      {/* Actions */}
      <div className="flex flex-wrap gap-1.5 px-3.5 pb-3 pt-1">
        <Button
          variant="warning"
          size="xs"
          onClick={() => onWarn(s.sessionId)}
        >
          <Send className="h-3 w-3" /> Warn
        </Button>
        <Button
          variant="danger"
          size="xs"
          onClick={() => onTerminate(s.sessionId)}
          disabled={terminating}
        >
          <Ban className="h-3 w-3" /> Terminate
        </Button>
        <Button
          variant="outline"
          size="xs"
          onClick={() => onFlag(s.sessionId)}
        >
          <Flag className="h-3 w-3" /> Flag
        </Button>
        <Button
          variant="secondary"
          size="xs"
          onClick={() => onReject(s.sessionId)}
        >
          <ShieldAlert className="h-3 w-3" /> Reject
        </Button>
        {canAllowRejoin && (
          <Button
            variant="success"
            size="xs"
            onClick={() => onAllowRejoin(s.sessionId)}
            disabled={rejoining}
          >
            <Play className="h-3 w-3" /> Allow Rejoin
          </Button>
        )}
        <Button
          variant="secondary"
          size="xs"
          onClick={() => onMarkInvalid(s.sessionId)}
        >
          <Ban className="h-3 w-3" /> Invalidate
        </Button>
        <Button
          variant="outline"
          size="xs"
          onClick={() => onExtendTime(s)}
        >
          <Clock className="h-3 w-3" /> Extend Time
        </Button>
      </div>

      {/* Violation info */}
      {isAiProctored && s.latestViolationType && (
        <div className="px-3.5 pb-3">
          <div className="rounded-lg bg-red-50 border border-red-100 px-3 py-2 text-xs text-red-700">
            <p className="font-semibold">
              Latest: {prettifyViolationType(s.latestViolationType)}
            </p>
            {s.latestViolationDetails && (
              <p className="mt-0.5 text-red-600 truncate">
                {s.latestViolationDetails}
              </p>
            )}
          </div>
        </div>
      )}
    </div>
  );
}

// ─── Alert Banner ────────────────────────────────────────────

function AlertBanner({ alerts, onClear }) {
  const latestAlerts = alerts.slice(0, 5);

  return (
    <div className="overflow-hidden rounded-2xl border border-red-200 bg-white shadow-sm">
      <div className="flex items-center justify-between border-b border-red-100 bg-red-50 px-4 py-2.5">
        <div className="flex items-center gap-2">
          <AlertTriangle className="h-4 w-4 text-red-500" />
          <span className="text-sm font-semibold text-red-700">
            {alerts.length} Alert{alerts.length !== 1 ? "s" : ""}
          </span>
        </div>
        <button
          onClick={onClear}
          className="text-xs text-red-500 hover:text-red-700 font-medium"
        >
          Clear all
        </button>
      </div>
      <div className="divide-y divide-red-50">
        {latestAlerts.map((alert) => (
          <div key={alert.id} className="px-4 py-2.5 flex items-start gap-3">
            <div
              className={`mt-0.5 h-2 w-2 rounded-full shrink-0 ${
                alert.severity === "HIGH"
                  ? "bg-red-500"
                  : alert.severity === "MEDIUM"
                    ? "bg-yellow-500"
                    : "bg-blue-500"
              }`}
            />
            <div className="min-w-0 flex-1">
              <p className="text-sm font-medium text-gray-900">
                {alert.studentName || "Student"} — {alert.violationLabel}
              </p>
              <p className="text-xs text-gray-500 truncate">{alert.details}</p>
            </div>
            <span className="text-[10px] text-gray-400 shrink-0">
              {alert.timestamp
                ? new Date(alert.timestamp).toLocaleTimeString("en-US", {
                    hour: "2-digit",
                    minute: "2-digit",
                    timeZone: "Asia/Kolkata",
                  })
                : ""}
            </span>
          </div>
        ))}
      </div>
    </div>
  );
}
