import {
  Award,
  CheckCircle2,
  Circle,
  Clock,
  ListChecks,
  XCircle,
} from "lucide-react";
import { cn } from "../../lib/utils";

/**
 * Linux assessment progress UI.
 *
 * The status of every Linux task is decided by the assessment's marked sheet
 * (evaluated against the student's container state): PASSED / FAILED / PARTIAL.
 * A typed-but-not-yet-evaluated answer shows as In Progress (PENDING), and a
 * question with no submission at all shows as Not Started.
 */

const STATUS_CONFIG = {
  PASSED: {
    label: "Passed",
    badge: "bg-emerald-50 text-emerald-700 border-emerald-200",
    dot: "bg-emerald-500",
    Icon: CheckCircle2,
    iconClass: "text-emerald-500",
  },
  PARTIAL: {
    label: "Partial",
    badge: "bg-amber-50 text-amber-700 border-amber-200",
    dot: "bg-amber-500",
    Icon: Circle,
    iconClass: "text-amber-500 fill-amber-500",
  },
  FAILED: {
    label: "Failed",
    badge: "bg-red-50 text-red-700 border-red-200",
    dot: "bg-red-500",
    Icon: XCircle,
    iconClass: "text-red-500",
  },
  PENDING: {
    label: "In Progress",
    badge: "bg-indigo-50 text-indigo-700 border-indigo-200",
    dot: "bg-indigo-400",
    Icon: Clock,
    iconClass: "text-indigo-500",
  },
  RUNNING: {
    label: "In Progress",
    badge: "bg-indigo-50 text-indigo-700 border-indigo-200",
    dot: "bg-indigo-400",
    Icon: Clock,
    iconClass: "text-indigo-500",
  },
  ERROR: {
    label: "In Progress",
    badge: "bg-indigo-50 text-indigo-700 border-indigo-200",
    dot: "bg-indigo-400",
    Icon: Clock,
    iconClass: "text-indigo-500",
  },
  NOT_STARTED: {
    label: "Not Started",
    badge: "bg-slate-50 text-slate-500 border-slate-200",
    dot: "bg-slate-300",
    Icon: Circle,
    iconClass: "text-slate-300",
  },
};

const NORMALIZED = {
  PASSED: "PASSED",
  PARTIAL: "PARTIAL",
  FAILED: "FAILED",
  PENDING: "PENDING",
  RUNNING: "PENDING",
  ERROR: "PENDING",
  NOT_STARTED: "NOT_STARTED",
};

export function normalizeLinuxStatus(status) {
  return NORMALIZED[String(status || "").toUpperCase()] || "NOT_STARTED";
}

/** Compact color-coded status chip (Passed / Failed / Partial / In Progress / Not Started). */
export function LinuxStatusBadge({ status, className }) {
  const key = normalizeLinuxStatus(status);
  const cfg = STATUS_CONFIG[key];
  const Icon = cfg.Icon;
  return (
    <span
      className={cn(
        "inline-flex items-center gap-1 rounded-md border px-1.5 py-0.5 text-[10px] font-bold uppercase tracking-wide shrink-0",
        cfg.badge,
        className,
      )}
    >
      <Icon className={cn("h-3 w-3", cfg.iconClass)} />
      {cfg.label}
    </span>
  );
}

/**
 * Compact one-line assessment summary: total / completed / passed / failed /
 * obtained-marks / max-marks + a progress bar. Renders nothing until the first
 * progress payload arrives.
 */
export function LinuxProgressSummary({ progress, evaluating }) {
  if (!progress) return null;
  const pct = Math.min(
    100,
    Math.max(0, Math.round(progress.progressPercent || 0)),
  );
  const marks = Number(progress.obtainedMarks || 0);
  return (
    <div className="shrink-0 px-4 py-2 bg-white border-b border-gray-200 flex items-center gap-3 overflow-x-auto">
      <span className="inline-flex items-center gap-1.5 text-xs font-bold text-gray-800 shrink-0">
        <ListChecks className="h-4 w-4 text-indigo-500" />
        Task Progress
      </span>
      <div className="flex items-center gap-2.5 text-xs shrink-0">
        <span className="font-medium text-gray-500">
          Total{" "}
          <span className="font-bold text-gray-900">{progress.totalQuestions}</span>
        </span>
        <span className="text-gray-300 select-none">•</span>
        <span className="font-medium text-gray-500">
          Completed{" "}
          <span className="font-bold text-gray-900">{progress.completed}</span>
        </span>
        <span className="text-gray-300 select-none">•</span>
        <span className="inline-flex items-center gap-1 font-semibold text-emerald-600">
          <CheckCircle2 className="h-3.5 w-3.5" /> Passed {progress.passed}
        </span>
        <span className="text-gray-300 select-none">•</span>
        <span className="inline-flex items-center gap-1 font-semibold text-red-500">
          <XCircle className="h-3.5 w-3.5" /> Failed {progress.failed}
        </span>
        <span className="text-gray-300 select-none">•</span>
        <span className="font-medium text-gray-500">
          Marks{" "}
          <span className="font-bold text-gray-900">{marks}</span>
          <span className="text-gray-400"> / {progress.maxMarks}</span>
        </span>
      </div>
      <div className="flex-1 min-w-[80px] flex items-center gap-2">
        <div className="h-1.5 flex-1 bg-gray-100 rounded-full overflow-hidden">
          <div
            className={cn(
              "h-full rounded-full transition-all duration-500",
              pct >= 100
                ? "bg-gradient-to-r from-emerald-500 to-teal-500"
                : "bg-gradient-to-r from-indigo-500 to-violet-500",
            )}
            style={{ width: `${pct}%` }}
          />
        </div>
        <span className="text-xs font-bold text-gray-700 w-9 text-right shrink-0">
          {pct}%
        </span>
        {evaluating && (
          <span className="inline-flex items-center gap-1 text-[10px] font-semibold text-amber-600 shrink-0">
            <span className="h-3 w-3 rounded-full border-2 border-amber-500 border-t-transparent animate-spin" />
            Evaluating…
          </span>
        )}
      </div>
    </div>
  );
}

/**
 * Per-question header strip shown above the Linux task spec: question number,
 * marks awarded, current status badge, and obtained marks once evaluated. When
 * the latest progress payload carries per-check details, an expandable list of
 * the auto-grader's requirements (with pass/fail icons) renders beneath it.
 */
export function LinuxQuestionStatusBar({ index, marks, status, obtainedMarks, checks, summary }) {
  const key = normalizeLinuxStatus(status);
  const evaluated = key === "PASSED" || key === "PARTIAL" || key === "FAILED";
  const hasDetails = evaluated && Array.isArray(checks) && checks.length > 0;
  return (
    <div className="shrink-0 bg-white border-b border-gray-200">
      <div className="px-3 py-2 flex items-center gap-2.5">
        <span className="text-xs font-bold text-gray-900">Q{index + 1}</span>
        <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-indigo-600 bg-indigo-50 border border-indigo-100 rounded-md px-1.5 py-0.5">
          <Award className="h-3 w-3" /> {marks} {marks === 1 ? "mark" : "marks"}
        </span>
        <div className="flex-1" />
        {evaluated && (
          <span className="text-[11px] font-medium text-gray-400">
            {Number(obtainedMarks || 0)} / {marks} marks
          </span>
        )}
        <LinuxStatusBadge status={status} />
      </div>
      {hasDetails && (
        <div className="px-3 pb-2 pt-0.5">
          {summary && (
            <p className="text-[11px] font-medium text-gray-500 mb-1">
              {summary}
            </p>
          )}
          <ul className="space-y-0.5">
            {checks.map((c) => {
              const ok = c.passed === true;
              const Icon = ok ? CheckCircle2 : XCircle;
              return (
                <li
                  key={c.id}
                  className="flex items-start gap-1.5 text-[11px] leading-snug"
                >
                  <Icon
                    className={cn(
                      "h-3.5 w-3.5 mt-0.5 shrink-0",
                      ok ? "text-emerald-500" : "text-red-400",
                    )}
                  />
                  <span className={ok ? "text-gray-600" : "text-gray-500"}>
                    {c.message || c.id}
                  </span>
                </li>
              );
            })}
          </ul>
        </div>
      )}
    </div>
  );
}
