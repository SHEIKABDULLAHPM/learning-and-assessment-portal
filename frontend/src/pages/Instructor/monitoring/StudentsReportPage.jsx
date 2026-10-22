import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  FileText,
  Users,
  BarChart3,
  Trophy,
  CheckCircle2,
  XCircle,
} from 'lucide-react';
import { getScopedResults } from '../../../features/assessment/assessmentService';
import PageHeader from '../../../components/common/PageHeader';
import CourseLevelFilter from '../../../components/monitoring/CourseLevelFilter';
import useCourseLevelFilters from './useCourseLevelFilters';
import LoadingSpinner from '../../../components/common/LoadingSpinner';
import EmptyState from '../../../components/ui/EmptyState';

/**
 * Each row carries the server's own `passed` verdict, so the pass rule is never
 * re-derived here — which matters now that a single list spans several papers
 * with different pass marks.
 *
 * A previous fallback (`percentage >= (passMarks ?? 100)`) silently applied a
 * DIFFERENT rule when the server omitted `passed`, and with an unset pass mark
 * that fallback is 100 — so a 90 % result rendered "Failed" right next to the
 * server's own "Cleared" verdict. The verdict is now read from the server, and
 * a row that carries no verdict is shown as such rather than guessed.
 */
function rowPassed(r) {
  return r?.passed === true;
}

/** True when the server gave no verdict for this row (nothing to guess). */
function rowHasNoVerdict(r) {
  return typeof r?.passed !== 'boolean';
}

export default function StudentsReportPage() {
  // Course/level scope is the ONLY filter: the server returns every result row in the
  // scope, each tagged with the assessment it belongs to.
  const filters = useCourseLevelFilters();
  const { courseId, levelId } = filters;

  const { data: results = [], isLoading, isError, error, refetch } = useQuery({
    queryKey: ['monitoring-results', courseId, levelId],
    queryFn: () => getScopedResults(courseId, levelId),
    // Result-affecting actions (finish, verdict, override, booking changes)
    // invalidate this key; polling covers anything missed between visits.
    refetchInterval: 15000,
    refetchOnWindowFocus: true,
  });

  const avgPercentage =
    results.length > 0
      ? results.reduce((sum, r) => sum + (r.percentage || 0), 0) / results.length
      : 0;
  const passedCount = results.filter(rowPassed).length;

  return (
    <div className="space-y-5">
      <PageHeader
        title="Students Report"
        subtitle="Per-student assessment results and detailed proctoring reports."
        backTo="/instructor/monitoring"
        backLabel="Back to Live Monitoring"
      />

      {/* ── Scope: Course + Level only — no per-assessment selector ── */}
      <div className="rounded-xl border border-gray-200 bg-white p-3 shadow-sm">
        <CourseLevelFilter filters={filters} />
      </div>

      {/* ── Content ── */}
      {isLoading ? (
        <LoadingSpinner message="Loading results..." className="h-64" />
      ) : isError ? (
        // A denied read must not look like an empty report: this page renders the
        // empty state for zero rows, so a 403 used to read as "no results yet".
        <div className="rounded-xl border border-red-200 bg-red-50/60 p-6">
          <p className="text-sm font-semibold text-red-800">Could not load the results</p>
          <p className="text-xs text-red-700 mt-1">
            {error?.response?.data?.message ||
              'The results could not be read. This is a read failure, not an empty report.'}
          </p>
          <button
            type="button"
            onClick={() => refetch()}
            className="mt-3 inline-flex items-center rounded-lg bg-white px-3 py-1.5 text-xs font-semibold text-red-700 ring-1 ring-inset ring-red-200 hover:bg-red-100"
          >
            Try again
          </button>
        </div>
      ) : results.length === 0 ? (
        <EmptyState
          icon={Trophy}
          title="No results yet"
          description="Results will appear here once students complete the assessment."
        />
      ) : (
        <div className="space-y-4">
          {/* ── Summary Stats ── */}
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <SummaryStat
              icon={Users}
              label="Submissions"
              value={results.length}
              color="bg-blue-50 text-blue-700 ring-blue-200"
            />
            <SummaryStat
              icon={BarChart3}
              label="Average Score"
              value={`${avgPercentage.toFixed(1)}%`}
              color="bg-emerald-50 text-emerald-700 ring-emerald-200"
            />
            <SummaryStat
              icon={CheckCircle2}
              label="Passed"
              value={passedCount}
              color="bg-indigo-50 text-indigo-700 ring-indigo-200"
            />
          </div>

          {/* ── Results Table ── */}
          <div className="rounded-2xl border border-gray-200 bg-white overflow-hidden shadow-sm">
            <div className="overflow-auto max-h-[70vh]">
              <table className="min-w-full divide-y divide-gray-100">
                <thead className="bg-gray-50 sticky top-0 z-10">
                  <tr>
                    <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                      Candidate
                    </th>
                    <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                      Assessment
                    </th>
                    <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                      Score
                    </th>
                    <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                      Percentage
                    </th>
                    <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                      Status
                    </th>
                    <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                      Attempt
                    </th>
                    <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                      Review
                    </th>
                    <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                      Completed
                    </th>
                    <th className="px-4 py-3 text-right text-xs font-semibold text-gray-500 uppercase tracking-wider">
                      Report
                    </th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-50">
                  {results.map((r) => {
                    const pct = r.percentage || 0;
                    const passed = rowPassed(r);
                    return (
                      <tr
                        key={r.resultId}
                        className="transition-colors hover:bg-gray-50/50"
                      >
                        <td className="px-4 py-3">
                          <div className="flex items-center gap-3">
                            <div className="flex h-9 w-9 items-center justify-center rounded-full bg-gradient-to-br from-indigo-100 to-blue-100 text-indigo-700 font-bold text-xs shrink-0">
                              {(r.studentName || r.studentEmail || 'S')
                                .charAt(0)
                                .toUpperCase()}
                            </div>
                            <div className="min-w-0">
                              <p className="text-sm font-medium text-gray-900 truncate">
                                {r.studentName || 'Student'}
                              </p>
                              <p className="text-xs text-gray-500 truncate">
                                {r.studentEmail ||
                                  (r.rollNumber ? `Roll ${r.rollNumber}` : '—')}
                              </p>
                            </div>
                          </div>
                        </td>
                        <td className="px-4 py-3">
                          <p className="text-sm text-gray-700 max-w-56 truncate">
                            {r.assessmentTitle || '—'}
                          </p>
                        </td>
                        <td className="px-4 py-3 text-sm font-medium text-gray-900">
                          {r.totalScore}/{r.maxScore}
                        </td>
                        <td className="px-4 py-3">
                          <div className="flex items-center gap-2">
                            <div className="flex-1 h-2 bg-gray-200 rounded-full max-w-25">
                              <div
                                className={`h-2 rounded-full ${
                                  rowHasNoVerdict(r)
                                    ? 'bg-gray-400'
                                    : passed
                                      ? 'bg-green-500'
                                      : 'bg-red-500'
                                }`}
                                style={{ width: `${Math.min(pct, 100)}%` }}
                              />
                            </div>
                            <span className="text-sm font-medium text-gray-700">
                              {pct.toFixed(1)}%
                            </span>
                          </div>
                        </td>
                        <td className="px-4 py-3">
                          {rowHasNoVerdict(r) ? (
                            <span className="inline-flex items-center gap-1 rounded-full bg-gray-50 text-gray-600 ring-1 ring-inset ring-gray-200 px-2.5 py-0.5 text-[10px] font-semibold">
                              No verdict
                            </span>
                          ) : passed ? (
                            <span className="inline-flex items-center gap-1 rounded-full bg-green-50 text-green-700 ring-1 ring-inset ring-green-200 px-2.5 py-0.5 text-[10px] font-semibold">
                              <CheckCircle2 className="h-3 w-3" /> Passed
                            </span>
                          ) : (
                            <span className="inline-flex items-center gap-1 rounded-full bg-red-50 text-red-700 ring-1 ring-inset ring-red-200 px-2.5 py-0.5 text-[10px] font-semibold">
                              <XCircle className="h-3 w-3" /> Failed
                            </span>
                          )}
                        </td>
                        <td className="px-4 py-3">
                          <p className="text-xs text-gray-500 whitespace-nowrap">
                            Attempt {r.attemptNumber ?? '—'}
                            {r.attemptLimit ? ` of ${r.attemptLimit}` : ''}
                          </p>
                        </td>
                        <td className="px-4 py-3">
                          <div className="flex flex-col items-start gap-1">
                            {r.finalStatus && r.finalStatus !== 'PENDING' ? (
                              <span
                                className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-[10px] font-semibold ring-1 ring-inset ${
                                  r.finalStatus === 'CLEARED'
                                    ? 'bg-green-50 text-green-700 ring-green-200'
                                    : r.finalStatus === 'BLOCKED'
                                      ? 'bg-gray-800 text-white ring-gray-800'
                                      : 'bg-red-50 text-red-700 ring-red-200'
                                }`}
                              >
                                {r.finalStatus === 'CLEARED'
                                  ? 'Cleared'
                                  : r.finalStatus === 'BLOCKED'
                                    ? 'Blocked'
                                    : 'Not cleared'}
                              </span>
                            ) : r.reviewStatus === 'REVIEW_REQUESTED' ? (
                              <span className="inline-flex items-center rounded-full bg-amber-50 text-amber-700 ring-1 ring-inset ring-amber-200 px-2.5 py-0.5 text-[10px] font-semibold">
                                Review requested
                              </span>
                            ) : r.reviewStatus === 'REVIEWED' ? (
                              <span className="inline-flex items-center rounded-full bg-blue-50 text-blue-700 ring-1 ring-inset ring-blue-200 px-2.5 py-0.5 text-[10px] font-semibold">
                                Reviewed
                              </span>
                            ) : (
                              <span className="text-xs text-gray-400">Auto</span>
                            )}
                            {r.resultVisibility === 'MANUAL' && !r.published && (
                              <span className="inline-flex items-center rounded-full bg-gray-100 text-gray-500 ring-1 ring-inset ring-gray-200 px-2.5 py-0.5 text-[10px] font-semibold">
                                Unpublished
                              </span>
                            )}
                          </div>
                        </td>
                        <td className="px-4 py-3">
                          <p className="text-xs text-gray-500 whitespace-nowrap">
                            {r.completedAt
                              ? new Date(r.completedAt).toLocaleString(
                                  'en-US',
                                  {
                                    month: 'short',
                                    day: 'numeric',
                                    hour: '2-digit',
                                    minute: '2-digit',
                                    timeZone: 'Asia/Kolkata',
                                  },
                                )
                              : '—'}
                          </p>
                        </td>
                        <td className="px-4 py-3">
                          {r.assessmentId && r.studentId ? (
                            <Link
                              to={`/instructor/assessments/${r.assessmentId}/report/${r.studentId}`}
                              className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-800"
                            >
                              <FileText className="h-3.5 w-3.5" /> View Report
                            </Link>
                          ) : (
                            <span className="text-xs text-gray-400">—</span>
                          )}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function SummaryStat({ icon, label, value, color }) {
  const IconComponent = icon;
  return (
    <div
      className={`rounded-xl border bg-white p-3 ring-1 ring-inset ${color}`}
    >
      <div className="flex items-center gap-2">
        <IconComponent className="h-4 w-4" />
        <span className="text-xs font-medium">{label}</span>
      </div>
      <p className="mt-1 text-2xl font-bold">{value}</p>
    </div>
  );
}