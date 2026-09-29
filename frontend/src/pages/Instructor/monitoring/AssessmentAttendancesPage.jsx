import { useState } from "react";
import {
  Users,
  CheckCircle,
  XCircle,
  Clock,
  Camera,
  Monitor,
  ChevronDown,
} from "lucide-react";
import useMonitorData, { StatusBadge } from "./useMonitorData";
import LoadingSpinner from "../../../components/common/LoadingSpinner";
import PageHeader from "../../../components/common/PageHeader";
import EmptyState from "../../../components/ui/EmptyState";
import Button from "../../../components/ui/Button";

export default function AssessmentAttendancesPage() {
  const {
    selectedAssessmentId,
    setSelectedAssessmentId,
    assessments,
    pendingSessions,
    loadingPending,
    approveMut,
    rejectMut,
  } = useMonitorData("pending");

  return (
    <div className="space-y-5">
      {/* ── Page Header ── */}
      <PageHeader
        title="Assessment Attendances"
        subtitle="Manage candidate attendance requests — approve eligible students or reject those who don't meet requirements."
        backTo="/instructor/monitoring"
        backLabel="Back to Live Monitoring"
      />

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
                <option value="">Select an assessment…</option>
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
          icon={Users}
          title="Select an assessment to view attendances"
          description="Choose an assessment from the dropdown above to manage candidate attendance requests."
        />
      ) : (
        <AttendancesContent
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
    </div>
  );
}

function AttendancesContent({
  sessions,
  loading,
  onApprove,
  onReject,
  approving,
  rejecting,
}) {
  const [selectedIds, setSelectedIds] = useState(new Set());

  const toggleSelect = (id) => {
    setSelectedIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  };

  const toggleAll = () => {
    if (selectedIds.size === sessions.length) {
      setSelectedIds(new Set());
    } else {
      setSelectedIds(new Set(sessions.map((s) => s.sessionId)));
    }
  };

  if (loading) return <LoadingSpinner />;

  if (!sessions.length)
    return (
      <EmptyState
        icon={Clock}
        title="No pending attendances"
        description="There are no candidate sessions waiting for attendance approval. When students start proctored sessions, they will appear here for your review."
      />
    );

  const webcamCount = sessions.filter((s) => s.webcamReady).length;
  const screenCount = sessions.filter((s) => s.screenReady).length;
  const selectedCount = selectedIds.size;

  return (
    <div className="space-y-4">
      {/* Summary Stats */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
        <StatCard
          icon={Users}
          label="Pending"
          value={sessions.length}
          color="amber"
        />
        <StatCard
          icon={Camera}
          label="Webcam Ready"
          value={webcamCount}
          color="emerald"
        />
        <StatCard
          icon={Monitor}
          label="Screen Ready"
          value={screenCount}
          color="emerald"
        />
        <StatCard
          icon={Clock}
          label="Awaiting Review"
          value={sessions.length - webcamCount}
          color="blue"
        />
        {selectedCount > 0 && (
          <StatCard
            icon={CheckCircle}
            label="Selected"
            value={selectedCount}
            color="indigo"
          />
        )}
      </div>

      {/* Action Bar */}
      {selectedCount > 0 && (
        <div className="flex items-center justify-between rounded-xl border border-indigo-200 bg-indigo-50 px-4 py-2.5">
          <p className="text-sm font-medium text-indigo-700">
            {selectedCount} candidate{selectedCount !== 1 ? "s" : ""} selected
          </p>
          <div className="flex items-center gap-2">
            <Button
              variant="secondary"
              size="xs"
              onClick={() => setSelectedIds(new Set())}
            >
              Clear Selection
            </Button>
            <Button
              variant="success"
              size="sm"
              onClick={() => {
                selectedIds.forEach((id) => onApprove(id));
                setSelectedIds(new Set());
              }}
              disabled={approving}
            >
              <CheckCircle className="h-3.5 w-3.5" />
              Approve Selected ({selectedCount})
            </Button>
          </div>
        </div>
      )}

      {/* Attendance Table */}
      <div className="rounded-2xl border border-gray-200 bg-white overflow-hidden shadow-sm">
        <div className="overflow-auto max-h-[70vh]">
          <table className="min-w-full divide-y divide-gray-100">
            <thead className="bg-gray-50 sticky top-0 z-10">
              <tr>
                <th className="px-4 py-3 text-left">
                  <input
                    type="checkbox"
                    checked={
                      selectedIds.size === sessions.length &&
                      sessions.length > 0
                    }
                    onChange={toggleAll}
                    className="rounded border-gray-300 text-indigo-600 focus:ring-indigo-500"
                  />
                </th>
                <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                  Candidate
                </th>
                <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                  Status
                </th>
                <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                  Equipment
                </th>
                <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                  Submitted
                </th>
                <th className="px-4 py-3 text-right text-xs font-semibold text-gray-500 uppercase tracking-wider">
                  Actions
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-50">
              {sessions.map((s) => (
                <tr
                  key={s.sessionId}
                  className={`transition-colors ${
                    selectedIds.has(s.sessionId)
                      ? "bg-indigo-50/50"
                      : "hover:bg-gray-50/50"
                  }`}
                >
                  <td className="px-4 py-3">
                    <input
                      type="checkbox"
                      checked={selectedIds.has(s.sessionId)}
                      onChange={() => toggleSelect(s.sessionId)}
                      className="rounded border-gray-300 text-indigo-600 focus:ring-indigo-500"
                    />
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex items-center gap-3">
                      <div className="flex h-9 w-9 items-center justify-center rounded-full bg-gradient-to-br from-indigo-100 to-blue-100 text-indigo-700 font-bold text-xs shrink-0">
                        {s.studentName?.[0] || "?"}
                      </div>
                      <div className="min-w-0">
                        <p className="text-sm font-medium text-gray-900 truncate">
                          {s.studentName || "Student"}
                        </p>
                        <p className="text-xs text-gray-500 truncate">
                          {s.studentEmail || "—"}
                        </p>
                      </div>
                    </div>
                  </td>
                  <td className="px-4 py-3">
                    <StatusBadge status={s.approvalStatus || s.status} />
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex items-center gap-2">
                      <span
                        className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-semibold ${
                          s.webcamReady
                            ? "bg-emerald-50 text-emerald-700 ring-1 ring-inset ring-emerald-200"
                            : "bg-gray-100 text-gray-500 ring-1 ring-inset ring-gray-200"
                        }`}
                      >
                        <Camera className="h-2.5 w-2.5" />
                        Webcam
                      </span>
                      <span
                        className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-semibold ${
                          s.screenReady
                            ? "bg-emerald-50 text-emerald-700 ring-1 ring-inset ring-emerald-200"
                            : "bg-gray-100 text-gray-500 ring-1 ring-inset ring-gray-200"
                        }`}
                      >
                        <Monitor className="h-2.5 w-2.5" />
                        Screen
                      </span>
                    </div>
                  </td>
                  <td className="px-4 py-3">
                    <p className="text-xs text-gray-500">
                      {s.startedAt
                        ? new Date(s.startedAt).toLocaleString("en-US", {
                            month: "short",
                            day: "numeric",
                            hour: "2-digit",
                            minute: "2-digit",
                            timeZone: "Asia/Kolkata",
                          })
                        : "—"}
                    </p>
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex items-center justify-end gap-2">
                      <Button
                        variant="success"
                        size="xs"
                        onClick={() => onApprove(s.sessionId)}
                        disabled={approving}
                      >
                        <CheckCircle className="h-3 w-3" /> Approve
                      </Button>
                      <Button
                        variant="danger"
                        size="xs"
                        onClick={() => onReject(s.sessionId)}
                        disabled={rejecting}
                      >
                        <XCircle className="h-3 w-3" /> Reject
                      </Button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}

function StatCard({ icon: Icon, label, value, color }) {
  const colors = {
    amber: "bg-amber-50 text-amber-700 ring-amber-200",
    emerald: "bg-emerald-50 text-emerald-700 ring-emerald-200",
    blue: "bg-blue-50 text-blue-700 ring-blue-200",
    indigo: "bg-indigo-50 text-indigo-700 ring-indigo-200",
  };
  return (
    <div
      className={`rounded-xl border bg-white p-3 ring-1 ring-inset ${colors[color] || colors.amber}`}
    >
      <div className="flex items-center gap-2">
        <Icon className="h-4 w-4" />
        <span className="text-xs font-medium">{label}</span>
      </div>
      <p className="mt-1 text-2xl font-bold">{value}</p>
    </div>
  );
}
