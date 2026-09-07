import { useState, useMemo } from "react";
import {
  Shield,
  ShieldAlert,
  CheckCircle,
  XCircle,
  BarChart3,
  AlertTriangle,
  Clock,
  User,
  FileText,
  Monitor,
  ChevronDown,
} from "lucide-react";
import useMonitorData, {
  StatusBadge,
  formatEventDetails,
  prettifyViolationType,
} from "./useMonitorData";
import EmptyState from "../../../components/ui/EmptyState";
import Button from "../../../components/ui/Button";
import ConfirmDialog from "../../../components/common/ConfirmDialog";

export default function ReattemptOverridePage() {
  const {
    selectedAssessmentId,
    setSelectedAssessmentId,
    assessments,
    blockedCandidates,
    assessmentLogs,
    overrideMut,
  } = useMonitorData("blocked");

  const [timelineSession, setTimelineSession] = useState(null);
  const [overrideDialog, setOverrideDialog] = useState(null);

  return (
    <div className="space-y-5">
      {/* ── Page Header ── */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold text-gray-900 tracking-tight">
            Reattempt & Override
          </h1>
          <p className="mt-0.5 text-sm text-gray-500">
            Review blocked students, assess violation severity, and make
            override decisions — allow reattempt or keep blocked.
          </p>
        </div>
      </div>

      {/* ── Assessment Selector ── */}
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
                onChange={(e) => setSelectedAssessmentId(e.target.value)}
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
        </div>
      </div>

      {/* ── Content ── */}
      {!selectedAssessmentId ? (
        <EmptyState
          icon={Shield}
          title="Select an assessment to view override candidates"
          description="Choose an assessment from the dropdown above to review blocked candidates and manage override decisions."
        />
      ) : (
        <BlockedContent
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
      )}

      {timelineSession && (
        <ViolationTimelineModal
          session={timelineSession}
          logs={assessmentLogs || []}
          onClose={() => setTimelineSession(null)}
        />
      )}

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
    </div>
  );
}

function BlockedContent({
  sessions,
  logs,
  actionPending,
  onViewTimeline,
  onAllow,
  onDeny,
}) {
  const violationCounts = useMemo(() => {
    const counts = {};
    logs.forEach((entry) => {
      const sid = String(entry?.studentId || "");
      if (sid) counts[sid] = (counts[sid] || 0) + 1;
    });
    return counts;
  }, [logs]);

  if (!sessions.length)
    return (
      <EmptyState
        icon={Shield}
        title="No override decisions pending"
        description="There are no blocked, terminated, or completed candidates awaiting an override decision. When sessions are terminated or blocked, they will appear here."
      />
    );

  return (
    <div className="space-y-4">
      {/* Summary */}
      <div className="flex items-center gap-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-2.5">
        <AlertTriangle className="h-4 w-4 text-amber-600 shrink-0" />
        <p className="text-sm text-amber-700">
          <span className="font-semibold">{sessions.length}</span> candidate
          {sessions.length !== 1 ? "s" : ""} require
          {sessions.length === 1 ? "s" : ""} an override decision. Review
          violation history before deciding.
        </p>
      </div>

      {/* Decision Cards */}
      <div className="grid gap-4 lg:grid-cols-2">
        {sessions.map((session) => {
          const vCount = violationCounts[String(session.studentId)] || 0;
          const isCompleted =
            String(session.status || "").toUpperCase() === "COMPLETED";

          return (
            <div
              key={session.sessionId}
              className="rounded-2xl border border-gray-200 bg-white shadow-sm overflow-hidden hover:shadow-md transition-shadow"
            >
              {/* Header */}
              <div className="flex items-center justify-between px-5 py-3 bg-gradient-to-r from-gray-50 to-slate-50 border-b border-gray-100">
                <div className="flex items-center gap-3">
                  <div className="flex h-10 w-10 items-center justify-center rounded-full bg-gradient-to-br from-red-100 to-orange-100 text-red-700 font-bold text-sm">
                    {session.studentName?.[0] || "?"}
                  </div>
                  <div>
                    <p className="text-sm font-semibold text-gray-900">
                      {session.studentName || "Student"}
                    </p>
                    <p className="text-xs text-gray-500">
                      ID: {session.studentId || "N/A"} • Session:{" "}
                      {session.sessionId}
                    </p>
                  </div>
                </div>
                <StatusBadge status={session.status || "TERMINATED"} />
              </div>

              {/* Violation Summary */}
              <div className="px-5 py-3 space-y-2">
                <div className="flex items-center gap-4 text-xs">
                  <span className="flex items-center gap-1.5 text-gray-500">
                    <BarChart3 className="h-3.5 w-3.5" />
                    <span className="font-semibold text-gray-700">
                      {vCount}
                    </span>{" "}
                    violation{vCount !== 1 ? "s" : ""}
                  </span>
                  <span className="flex items-center gap-1.5 text-gray-500">
                    <Clock className="h-3.5 w-3.5" />
                    {session.startedAt
                      ? new Date(session.startedAt).toLocaleString("en-US", {
                          month: "short",
                          day: "numeric",
                          hour: "2-digit",
                          minute: "2-digit",
                          timeZone: "Asia/Kolkata",
                        })
                      : "—"}
                  </span>
                </div>

                <div className="rounded-lg border bg-gray-50 px-3 py-2">
                  <div className="flex items-center gap-1.5 mb-1">
                    {isCompleted ? (
                      <FileText className="h-3 w-3 text-gray-400" />
                    ) : (
                      <AlertTriangle className="h-3 w-3 text-red-400" />
                    )}
                    <span className="text-xs font-semibold text-gray-700">
                      {isCompleted ? "Assessment Completed" : "Block Reason"}
                    </span>
                  </div>
                  <p className="text-xs text-gray-600">
                    {isCompleted
                      ? "This attempt was auto-submitted or completed. Allow a reattempt if the student is eligible."
                      : session.rejectionReason || "Violation threshold crossed"}
                  </p>
                </div>
              </div>

              {/* Actions */}
              <div className="flex items-center gap-2 px-5 py-3 border-t border-gray-100 bg-gray-50/50">
                <Button
                  variant="outline"
                  size="xs"
                  onClick={() => onViewTimeline(session)}
                >
                  <BarChart3 className="h-3 w-3" /> Timeline
                </Button>
                <div className="ml-auto flex items-center gap-2">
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
                    <XCircle className="h-3.5 w-3.5" /> Keep Blocked
                  </Button>
                </div>
              </div>
            </div>
          );
        })}
      </div>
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
      <div className="w-full max-w-2xl rounded-2xl bg-white shadow-2xl overflow-hidden">
        <div className="flex items-center justify-between border-b border-gray-200 px-5 py-3 bg-gray-50">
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
            className="rounded-lg px-3 py-1.5 text-xs font-medium text-gray-600 hover:bg-gray-200 transition-colors"
          >
            Close
          </button>
        </div>
        <div className="max-h-[65dvh] overflow-auto p-5">
          {!timeline.length ? (
            <div className="text-center py-8">
              <BarChart3 className="mx-auto h-8 w-8 text-gray-300 mb-2" />
              <p className="text-sm text-gray-500">
                No violations recorded for this student.
              </p>
            </div>
          ) : (
            <div className="relative">
              <div className="absolute left-[15px] top-0 bottom-0 w-px bg-gray-200" />

              <div className="space-y-3">
                {timeline.map((item, idx) => (
                  <div
                    key={`${item?.violationType || "event"}-${item?.timestamp || idx}`}
                    className="relative flex gap-3"
                  >
                    <div
                      className={`relative z-10 h-[30px] w-[30px] rounded-full flex items-center justify-center shrink-0 ${
                        item?.severity === "HIGH"
                          ? "bg-red-100"
                          : item?.severity === "MEDIUM"
                            ? "bg-amber-100"
                            : "bg-blue-100"
                      }`}
                    >
                      <div
                        className={`h-2 w-2 rounded-full ${
                          item?.severity === "HIGH"
                            ? "bg-red-500"
                            : item?.severity === "MEDIUM"
                              ? "bg-amber-500"
                              : "bg-blue-500"
                        }`}
                      />
                    </div>

                    <div className="flex-1 rounded-lg border border-gray-200 bg-white p-3 mb-1">
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-sm font-semibold text-gray-800">
                          {prettifyViolationType(item?.violationType)}
                        </span>
                        <span className="text-[11px] text-gray-400">
                          {item?.timestamp
                            ? new Date(item.timestamp).toLocaleString("en-US", {
                                month: "short",
                                day: "numeric",
                                hour: "2-digit",
                                minute: "2-digit",
                                timeZone: "Asia/Kolkata",
                              })
                            : "N/A"}
                        </span>
                      </div>
                      <p className="mt-1 text-xs text-gray-600">
                        {formatEventDetails(item?.details)}
                      </p>
                      <div className="mt-1.5 flex items-center gap-2">
                        <span
                          className={`inline-flex items-center rounded-full px-1.5 py-0.5 text-[9px] font-bold uppercase ${
                            item?.severity === "HIGH"
                              ? "bg-red-100 text-red-700"
                              : item?.severity === "MEDIUM"
                                ? "bg-amber-100 text-amber-700"
                                : "bg-blue-100 text-blue-700"
                          }`}
                        >
                          {item?.severity || "N/A"}
                        </span>
                      </div>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
