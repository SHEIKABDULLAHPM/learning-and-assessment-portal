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
export function StatusBadge({ status }) {
  const colors = {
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
  };
  return (
    <span
      className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-semibold ${colors[status] || "bg-gray-100 text-gray-600"}`}
    >
      {status || "UNKNOWN"}
    </span>
  );
}
