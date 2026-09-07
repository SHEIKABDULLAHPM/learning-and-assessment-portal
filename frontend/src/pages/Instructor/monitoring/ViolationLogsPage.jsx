import { History, Search, AlertTriangle, Filter, Monitor, ChevronDown } from "lucide-react";
import { useState, useMemo } from "react";
import useMonitorData, {
  prettifyViolationType,
  formatEventDetails,
} from "./useMonitorData";
import LoadingSpinner from "../../../components/common/LoadingSpinner";
import EmptyState from "../../../components/ui/EmptyState";

export default function ViolationLogsPage() {
  const {
    selectedAssessmentId,
    setSelectedAssessmentId,
    assessments,
    assessmentLogs,
    loadingLogs,
  } = useMonitorData("logs");

  return (
    <div className="space-y-5">
      {/* ── Page Header ── */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold text-gray-900 tracking-tight">
            Violation Logs
          </h1>
          <p className="mt-0.5 text-sm text-gray-500">
            Comprehensive audit trail of all proctoring violations, warnings,
            and system events.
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
          icon={History}
          title="Select an assessment to view violation logs"
          description="Choose an assessment from the dropdown above to view the full audit trail of proctoring violations and system events."
        />
      ) : (
        <LogsContent logs={assessmentLogs} loading={loadingLogs} />
      )}
    </div>
  );
}

function LogsContent({ logs, loading }) {
  const [search, setSearch] = useState("");
  const [severityFilter, setSeverityFilter] = useState("all");
  const [typeFilter, setTypeFilter] = useState("all");

  const allLogs = logs || [];

  const severityCounts = useMemo(() => {
    const counts = { HIGH: 0, MEDIUM: 0, LOW: 0 };
    allLogs.forEach((v) => {
      const sev = String(v?.severity || "").toUpperCase();
      if (counts[sev] !== undefined) counts[sev]++;
    });
    return counts;
  }, [allLogs]);

  const violationTypes = useMemo(() => {
    const types = new Set();
    allLogs.forEach((v) => {
      if (v?.violationType) types.add(v.violationType);
    });
    return Array.from(types).sort();
  }, [allLogs]);

  const violations = useMemo(() => {
    const q = search.trim().toLowerCase();
    return allLogs.filter((v) => {
      const sevOk =
        severityFilter === "all" ||
        String(v?.severity || "").toUpperCase() ===
          severityFilter.toUpperCase();
      const typeOk =
        typeFilter === "all" || v?.violationType === typeFilter;
      const searchOk =
        !q ||
        String(v?.studentName || "")
          .toLowerCase()
          .includes(q) ||
        String(v?.studentId || "")
          .toLowerCase()
          .includes(q) ||
        String(v?.violationType || "")
          .toLowerCase()
          .includes(q) ||
        String(v?.details || "")
          .toLowerCase()
          .includes(q);
      return sevOk && typeOk && searchOk;
    });
  }, [allLogs, search, severityFilter, typeFilter]);

  if (loading) return <LoadingSpinner />;

  if (!allLogs.length)
    return (
      <EmptyState
        icon={History}
        title="No violation logs"
        description="No violations have been recorded for this assessment. Violations will appear here when students exhibit suspicious behavior during proctored sessions."
      />
    );

  return (
    <div className="space-y-4">
      {/* Severity Distribution */}
      <div className="grid grid-cols-3 gap-3">
        <SeverityStat
          label="High Severity"
          count={severityCounts.HIGH}
          total={allLogs.length}
          color="red"
        />
        <SeverityStat
          label="Medium Severity"
          count={severityCounts.MEDIUM}
          total={allLogs.length}
          color="amber"
        />
        <SeverityStat
          label="Low Severity"
          count={severityCounts.LOW}
          total={allLogs.length}
          color="blue"
        />
      </div>

      {/* Filters */}
      <div className="rounded-xl border border-gray-200 bg-white p-3 shadow-sm">
        <div className="flex flex-wrap items-center gap-2.5">
          <div className="relative min-w-64 flex-1">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-400" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search by student, ID, type, or details..."
              className="w-full rounded-lg border border-gray-300 py-2 pl-9 pr-3 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
            />
          </div>

          <div className="flex items-center gap-1.5">
            <Filter className="h-3.5 w-3.5 text-gray-400" />
            <select
              value={severityFilter}
              onChange={(e) => setSeverityFilter(e.target.value)}
              className="rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
            >
              <option value="all">All Severity</option>
              <option value="HIGH">High</option>
              <option value="MEDIUM">Medium</option>
              <option value="LOW">Low</option>
            </select>

            <select
              value={typeFilter}
              onChange={(e) => setTypeFilter(e.target.value)}
              className="rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
            >
              <option value="all">All Types</option>
              {violationTypes.map((t) => (
                <option key={t} value={t}>
                  {prettifyViolationType(t)}
                </option>
              ))}
            </select>
          </div>

          <p className="ml-auto text-xs text-gray-500">
            <span className="font-semibold text-gray-700">
              {violations.length}
            </span>{" "}
            of{" "}
            <span className="font-semibold text-gray-700">{allLogs.length}</span>{" "}
            entries
          </p>
        </div>
      </div>

      {/* Logs Table */}
      <div className="rounded-2xl border border-gray-200 bg-white overflow-hidden shadow-sm">
        <div className="overflow-auto max-h-[70vh]">
          <table className="min-w-full divide-y divide-gray-100">
            <thead className="bg-gray-50 sticky top-0 z-10">
              <tr>
                <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                  Student
                </th>
                <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                  Severity
                </th>
                <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                  Violation Type
                </th>
                <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                  Details
                </th>
                <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                  Confidence
                </th>
                <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                  Timestamp (IST)
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-50">
              {violations.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-4 py-12 text-center">
                    <AlertTriangle className="mx-auto h-8 w-8 text-gray-300 mb-2" />
                    <p className="text-sm text-gray-500">
                      No violations match your filters
                    </p>
                  </td>
                </tr>
              ) : (
                violations.map((v, i) => (
                  <tr
                    key={v?.violationId || v?.id || i}
                    className="hover:bg-gray-50/50 transition-colors"
                  >
                    <td className="px-4 py-3">
                      <div className="flex items-center gap-2.5">
                        <div className="flex h-7 w-7 items-center justify-center rounded-full bg-gray-100 text-gray-600 font-bold text-[10px] shrink-0">
                          {v?.studentName?.[0] || "?"}
                        </div>
                        <div className="min-w-0">
                          <p className="text-sm font-medium text-gray-900 truncate">
                            {v?.studentName || "Student"}
                          </p>
                          <p className="text-[11px] text-gray-400">
                            ID: {v?.studentId || "N/A"}
                          </p>
                        </div>
                      </div>
                    </td>
                    <td className="px-4 py-3">
                      <span
                        className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-[10px] font-bold uppercase tracking-wide ${
                          v?.severity === "HIGH"
                            ? "bg-red-100 text-red-700 ring-1 ring-inset ring-red-200"
                            : v?.severity === "MEDIUM"
                              ? "bg-amber-100 text-amber-700 ring-1 ring-inset ring-amber-200"
                              : "bg-blue-100 text-blue-700 ring-1 ring-inset ring-blue-200"
                        }`}
                      >
                        {v?.severity || "N/A"}
                      </span>
                    </td>
                    <td className="px-4 py-3">
                      <span className="text-sm text-gray-700">
                        {prettifyViolationType(v?.violationType)}
                      </span>
                    </td>
                    <td className="px-4 py-3">
                      <p className="text-xs text-gray-600 max-w-xs truncate">
                        {formatEventDetails(v?.details)}
                      </p>
                    </td>
                    <td className="px-4 py-3">
                      {v?.confidence != null ? (
                        <div className="flex items-center gap-2">
                          <div className="h-1.5 w-12 rounded-full bg-gray-200 overflow-hidden">
                            <div
                              className={`h-full rounded-full ${
                                v.confidence >= 0.8
                                  ? "bg-red-500"
                                  : v.confidence >= 0.5
                                    ? "bg-amber-500"
                                    : "bg-blue-500"
                              }`}
                              style={{ width: `${Math.round(v.confidence * 100)}%` }}
                            />
                          </div>
                          <span className="text-xs text-gray-500">
                            {Math.round(v.confidence * 100)}%
                          </span>
                        </div>
                      ) : (
                        <span className="text-xs text-gray-400">—</span>
                      )}
                    </td>
                    <td className="px-4 py-3">
                      <span className="text-xs text-gray-500 whitespace-nowrap">
                        {v?.timestamp
                          ? new Date(v.timestamp).toLocaleString("en-US", {
                              year: "numeric",
                              month: "short",
                              day: "numeric",
                              hour: "2-digit",
                              minute: "2-digit",
                              timeZone: "Asia/Kolkata",
                            })
                          : "N/A"}
                      </span>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}

function SeverityStat({ label, count, total, color }) {
  const colors = {
    red: "from-red-50 to-red-100/50 border-red-200 text-red-700",
    amber: "from-amber-50 to-amber-100/50 border-amber-200 text-amber-700",
    blue: "from-blue-50 to-blue-100/50 border-blue-200 text-blue-700",
  };
  const barColors = {
    red: "bg-red-500",
    amber: "bg-amber-500",
    blue: "bg-blue-500",
  };
  const pct = total > 0 ? Math.round((count / total) * 100) : 0;

  return (
    <div
      className={`rounded-xl border bg-gradient-to-br p-3 ${colors[color]}`}
    >
      <p className="text-xs font-semibold uppercase tracking-wide opacity-75">
        {label}
      </p>
      <div className="flex items-baseline gap-2 mt-1">
        <span className="text-2xl font-bold">{count}</span>
        <span className="text-xs opacity-60">{pct}%</span>
      </div>
      <div className="mt-2 h-1 rounded-full bg-white/50 overflow-hidden">
        <div
          className={`h-full rounded-full ${barColors[color]} transition-all`}
          style={{ width: `${pct}%` }}
        />
      </div>
    </div>
  );
}
