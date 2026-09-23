import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  FileText,
  Users,
  BarChart3,
  Trophy,
  Monitor,
  ChevronDown,
  CheckCircle2,
  XCircle,
} from 'lucide-react';
import {
  getMyAssessments,
  getAssessmentResults,
  getAssessmentResultSettings,
} from '../../../features/assessment/assessmentService';
import PageHeader from '../../../components/common/PageHeader';
import LoadingSpinner from '../../../components/common/LoadingSpinner';
import EmptyState from '../../../components/ui/EmptyState';

export default function StudentsReportPage() {
  const [selectedAssessmentId, setSelectedAssessmentId] = useState('');

  const { data: assessments = [] } = useQuery({
    queryKey: ['my-assessments'],
    queryFn: getMyAssessments,
  });

  const { data: results = [], isLoading } = useQuery({
    queryKey: ['assessment-results', selectedAssessmentId],
    queryFn: () => getAssessmentResults(selectedAssessmentId),
    enabled: !!selectedAssessmentId,
  });

  const { data: resultSettings } = useQuery({
    queryKey: ['assessment-result-settings', selectedAssessmentId],
    queryFn: () => getAssessmentResultSettings(selectedAssessmentId),
    enabled: !!selectedAssessmentId,
  });

  const passMarks = resultSettings?.passMarks ?? 100;
  const avgPercentage =
    results.length > 0
      ? results.reduce((sum, r) => sum + (r.percentage || 0), 0) / results.length
      : 0;
  const passedCount = results.filter((r) => (r.percentage || 0) >= passMarks).length;

  return (
    <div className="space-y-5">
      <PageHeader
        title="Students Report"
        subtitle="Per-student assessment results and detailed proctoring reports."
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
          icon={FileText}
          title="Select an assessment to view student reports"
          description="Choose an assessment from the dropdown above to view per-student results, scores, and detailed proctoring reports."
        />
      ) : isLoading ? (
        <LoadingSpinner message="Loading results..." className="h-64" />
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
              label={`Passed (≥ ${passMarks}%)`}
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
                      Score
                    </th>
                    <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                      Percentage
                    </th>
                    <th className="px-4 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wider">
                      Status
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
                    const passed = pct >= passMarks;
                    return (
                      <tr
                        key={r.resultId}
                        className="transition-colors hover:bg-gray-50/50"
                      >
                        <td className="px-4 py-3">
                          <div className="flex items-center gap-3">
                            <div className="flex h-9 w-9 items-center justify-center rounded-full bg-gradient-to-br from-indigo-100 to-blue-100 text-indigo-700 font-bold text-xs shrink-0">
                              {(r.student?.fullName ||
                                r.student?.email ||
                                'S').charAt(0).toUpperCase()}
                            </div>
                            <div className="min-w-0">
                              <p className="text-sm font-medium text-gray-900 truncate">
                                {r.student?.fullName || 'Student'}
                              </p>
                              <p className="text-xs text-gray-500 truncate">
                                {r.student?.email || '—'}
                              </p>
                            </div>
                          </div>
                        </td>
                        <td className="px-4 py-3 text-sm font-medium text-gray-900">
                          {r.totalScore}/{r.maxScore}
                        </td>
                        <td className="px-4 py-3">
                          <div className="flex items-center gap-2">
                            <div className="flex-1 h-2 bg-gray-200 rounded-full max-w-25">
                              <div
                                className={`h-2 rounded-full ${
                                  passed ? 'bg-green-500' : 'bg-red-500'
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
                          {passed ? (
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
                          {r.student?.userId ? (
                            <Link
                              to={`/instructor/assessments/${selectedAssessmentId}/report/${r.student?.userId}`}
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