// ── Compact stat badge ───────────────────────────────────────
export function CompactStat({ icon, label, value, tone }) {
  const Icon = icon;
  const tones = {
    indigo: "text-indigo-600 bg-indigo-50 ring-indigo-200",
    blue: "text-blue-600 bg-blue-50 ring-blue-200",
    red: "text-red-600 bg-red-50 ring-red-200",
    amber: "text-amber-600 bg-amber-50 ring-amber-200",
    emerald: "text-emerald-600 bg-emerald-50 ring-emerald-200",
  };
  return (
    <div
      className={`inline-flex items-center gap-2 rounded-xl px-3 py-2 text-xs font-medium ring-1 ring-inset ${tones[tone] || tones.indigo}`}
    >
      <Icon className="h-3.5 w-3.5" />
      <span className="text-gray-600">{label}</span>
      <span className="font-bold">{value}</span>
    </div>
  );
}

// ── Session status badge ─────────────────────────────────────
// Moved here from useMonitorData: Fast Refresh requires component files to
// export only components, so a component cannot live beside that hook.
//
// Accepts EITHER a raw session status (IN_PROGRESS, TERMINATED, ...) or the
// server-derived `lifecycleState`, which is what the pages pass when they have it:
// the same backend derivation renders identically here, in the roll-call sheet and
// in the student report, so the three views can never disagree about one student.
const STATUS_COLORS = {
  PENDING: "bg-yellow-100 text-yellow-700",
  APPROVED: "bg-green-100 text-green-700",
  IN_PROGRESS: "bg-blue-100 text-blue-700",
  COMPLETED: "bg-gray-100 text-gray-600",
  ENDED: "bg-gray-100 text-gray-600",
  REJECTED: "bg-red-100 text-red-700",
  TERMINATED: "bg-red-100 text-red-700",
  BLOCKED: "bg-red-100 text-red-700",
  INVALIDATED: "bg-gray-800 text-white",
  RECONNECTED: "bg-blue-100 text-blue-700",
  // Derived lifecycle states
  SCHEDULED: "bg-gray-100 text-gray-600",
  AWAITING_ATTENDANCE: "bg-yellow-100 text-yellow-700",
  READY_TO_START: "bg-green-100 text-green-700",
  TEMPORARILY_DISCONNECTED: "bg-amber-100 text-amber-800 ring-1 ring-inset ring-amber-300",
  EXITED: "bg-orange-100 text-orange-700",
  EXPIRED: "bg-gray-200 text-gray-600",
};

const STATUS_LABELS = {
  SCHEDULED: "Scheduled",
  AWAITING_ATTENDANCE: "Awaiting attendance",
  READY_TO_START: "Ready to start",
  PENDING: "Pending",
  APPROVED: "Setup complete",
  IN_PROGRESS: "In progress",
  TEMPORARILY_DISCONNECTED: "Temporarily disconnected",
  RECONNECTED: "Reconnected",
  EXITED: "Student exited",
  TERMINATED: "Terminated",
  REJECTED: "Rejected",
  COMPLETED: "Completed",
  ENDED: "Ended",
  BLOCKED: "Blocked",
  INVALIDATED: "Invalidated",
  EXPIRED: "Expired",
};

export function StatusBadge({ status }) {
  const key = String(status || "").toUpperCase();
  return (
    <span
      className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-semibold ${STATUS_COLORS[key] || "bg-gray-100 text-gray-600"}`}
      title={key}
    >
      {STATUS_LABELS[key] || status || "UNKNOWN"}
    </span>
  );
}
