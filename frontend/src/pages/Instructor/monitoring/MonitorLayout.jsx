import { Eye, Users, Shield, History, ChevronDown, Radio, Monitor, MonitorOff, Play } from "lucide-react";
import { useNavigate } from "react-router-dom";
import Button from "../../../components/ui/Button";

const NAV_ITEMS = [
  { key: "live", label: "Live Streams", icon: Eye, path: "/instructor/monitoring" },
  { key: "attendances", label: "Assessment Attendances", icon: Users, path: "/instructor/monitoring/attendances" },
  { key: "blocked", label: "Reattempt & Override", icon: Shield, path: "/instructor/monitoring/reattempt" },
  { key: "logs", label: "Violation Logs", icon: History, path: "/instructor/monitoring/logs" },
];

export default function MonitorLayout({
  children,
  selectedAssessmentId,
  setSelectedAssessmentId,
  assessments,
  proctoringPolicy,
  isAiProctored,
  aiToggleMut,
  activeTab,
}) {
  const navigate = useNavigate();

  return (
    <div className="space-y-4">
      {/* Assessment selector + AI toggle */}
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
                }}
              >
                <option value="">Select an assessment</option>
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
                  disabled={aiToggleMut.isPending || !!proctoringPolicy?.aiProctoring}
                >
                  <Play className="h-3 w-3" /> AI On
                </Button>
                <Button
                  variant="secondary"
                  size="xs"
                  onClick={() => aiToggleMut.mutate({ aiProctoring: false })}
                  disabled={aiToggleMut.isPending || !proctoringPolicy?.aiProctoring}
                >
                  <MonitorOff className="h-3 w-3" /> AI Off
                </Button>
              </div>
            </>
          )}
        </div>
      </div>

      {/* Sub-page navigation */}
      <div className="inline-flex flex-wrap items-center gap-1 rounded-xl border border-gray-200 bg-white p-1 shadow-sm">
        {NAV_ITEMS.map(({ key, label, icon: Icon, path }) => (
          <button
            key={key}
            onClick={() => navigate(path)}
            className={`inline-flex items-center gap-2 rounded-lg px-3.5 py-2 text-sm font-medium whitespace-nowrap transition-all ${
              activeTab === key
                ? "bg-indigo-600 text-white shadow-sm shadow-indigo-600/20"
                : "text-gray-500 hover:bg-gray-50 hover:text-gray-900"
            }`}
          >
            <Icon className="h-4 w-4" />
            {label}
          </button>
        ))}
      </div>

      {/* Page content */}
      {selectedAssessmentId ? (
        children
      ) : (
        <div className="rounded-2xl border border-dashed border-gray-300 bg-white p-12 text-center">
          <Shield className="mx-auto h-12 w-12 text-gray-300 mb-3" />
          <h3 className="text-base font-semibold text-gray-700">
            Select an assessment to begin
          </h3>
          <p className="text-sm text-gray-500 mt-1 max-w-sm mx-auto">
            Choose an assessment from the dropdown above to access this monitoring section.
          </p>
        </div>
      )}
    </div>
  );
}
