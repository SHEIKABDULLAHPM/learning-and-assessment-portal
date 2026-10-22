import { useState } from "react";
import {
  Shield,
  RotateCcw,
  BarChart3,
  Clock,
  User,
  FileText,
} from "lucide-react";
import useMonitorData from "./useMonitorData";
import { formatEventDetails, prettifyViolationType } from "./monitorUtils";
import { StatusBadge } from "./sharedComponents";
import EmptyState from "../../../components/ui/EmptyState";
import Button from "../../../components/ui/Button";
import PageHeader from "../../../components/common/PageHeader";
import CourseLevelFilter from "../../../components/monitoring/CourseLevelFilter";
import ConfirmDialog from "../../../components/common/ConfirmDialog";

// V062 redesign: the ONLY override action is a single RESUME of the same
// in-flight attempt/session. Fresh attempts flow through the automatic
// per-cycle reattempt (course_levels.attemptLimit) and level blocking is
// Admin-only, so neither "allow reattempt" nor "keep blocked" belong here.
export default function ReattemptOverridePage() {
  const {
    blockedCandidates,
    assessmentLogs,
    overrideMut,
    courseLevelFilters,
  } = useMonitorData("blocked");

  const [timelineSession, setTimelineSession] = useState(null);
  const [overrideDialog, setOverrideDialog] = useState(null);

  return (
    <div className="space-y-5">
      {/* ── Page Header ── */}
      <PageHeader
        title="Reattempt & Override"
        subtitle="Resume a student's own in-flight attempt whose session was stopped or rejected. Fresh attempts are handled automatically by the per-cycle reattempt flow."
        backTo="/instructor/monitoring"
        backLabel="Back to Live Monitoring"
      />

      {/* ── Scope: Course + Level only — no per-assessment selector ── */}
      <div className="rounded-xl border border-gray-200 bg-white p-3 shadow-sm">
        <CourseLevelFilter filters={courseLevelFilters} />
      </div>

      {/* ── Content ── */}
      <BlockedContent
        sessions={blockedCandidates}
        logs={assessmentLogs || []}
        actionPending={overrideMut.isPending}
        onViewTimeline={(session) => setTimelineSession(session)}
        onResume={(sessionId) =>
          setOverrideDialog({
            sessionId,
            defaultReason: "Session resumed by instructor override",
          })
        }
      />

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
              reason: od.reason || od.defaultReason,
            });
          }}
          title="Resume Session"
          message="This resumes the student's SAME attempt and session in place. It does not create a new attempt, consume a reattempt, or modify learning/quiz progress."
          confirmLabel="Resume Session"
          variant="primary"
          inputLabel="Reason (required)"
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

/**
 * Live Monitoring no longer reads one paper at a time, so a violation row belongs to a
 * session only when it names the same student AND the same assessment. When either side
 * is missing an assessment id (legacy row) the student match still applies rather than
 * dropping history that cannot be attributed.
 */
function sameSubject(entry, session) {
  const sameStudent =
    String(entry?.studentId || "") === String(session?.studentId || "");
  if (!sameStudent) return false;
  const entryAssessment = entry?.assessmentId;
  const sessionAssessment = session?.assessmentId;
  if (entryAssessment == null || sessionAssessment == null) return true;
  return String(entryAssessment) === String(sessionAssessment);
}

function countViolationsFor(logs, session) {
  return logs.reduce(
    (total, entry) => total + (sameSubject(entry, session) ? 1 : 0),
    0,
  );
}

function BlockedContent({
  sessions,
  logs,
  actionPending,
  onViewTimeline,
  onResume,
}) {
  if (!sessions.length)
    return (
      <EmptyState
        icon={Shield}
        title="No resumable sessions"
        description="There are no blocked or rejected sessions awaiting an override decision. Terminated or rejected sessions that are still within their booking window will appear here for a single resume."
      />
    );

  return (
    <div className="space-y-4">
      {/* Summary */}
      <div className="flex items-center gap-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-2.5">
        <FileText className="h-4 w-4 text-amber-600 shrink-0" />
        <p className="text-sm text-amber-700">
          <span className="font-semibold">{sessions.length}</span> candidate
          {sessions.length !== 1 ? "s" : ""} with a stopped/rejected session
          ready for a single resume (same attempt, booking window still open).
        </p>
      </div>

      {/* Resumable Session Cards — every card rendered here is actionable:
          blocked session, open booking window (backend `resumableOnly` filter
          plus the hook gate below). Anything else never becomes a card. */}
      <div className="grid gap-4 lg:grid-cols-2">
        {sessions.map((session) => {
          const vCount = countViolationsFor(logs, session);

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

              {/* Summary */}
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
                    <User className="h-3 w-3 text-gray-400" />
                    <span className="text-xs font-semibold text-gray-700">
                      Stop Reason
                    </span>
                  </div>
                  <p className="text-xs text-gray-600">
                    {session.rejectionReason || "Violation threshold crossed"}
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
                    onClick={() => onResume(session.sessionId)}
                    disabled={actionPending}
                  >
                    <RotateCcw className="h-3.5 w-3.5" /> Resume Session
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
  const timeline = (logs || []).filter((entry) =>
    sameSubject(entry, session),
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
                      <p
                        className="mt-1 text-xs text-gray-600 whitespace-pre-wrap break-words"
                        title={String(item?.details || "")}
                      >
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