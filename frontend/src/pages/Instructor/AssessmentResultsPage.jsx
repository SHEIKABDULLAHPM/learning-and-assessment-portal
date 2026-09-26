import { useParams, Link } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Trophy, Users, Star, BarChart3, FileText, Download, Clock, CheckCircle2 } from 'lucide-react';
import {
  getAssessmentResults, getAssessmentResultSettings,
  downloadAssessmentResultsCsv, getQuestionAnalysis,
} from '../../features/assessment/assessmentService';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import StatCard from '../../components/common/StatCard';
import PageHeader from '../../components/common/PageHeader';
import EmptyState from '../../components/ui/EmptyState';
import toast from 'react-hot-toast';
import { cn } from '../../lib/utils';

export default function AssessmentResultsPage() {
  const { assessmentId } = useParams();
  const queryClient = useQueryClient();

  const handleDownload = async () => {
    try {
      const blob = await downloadAssessmentResultsCsv(assessmentId);
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `assessment-${assessmentId}-results.csv`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
      toast.success('Results CSV downloaded');
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to download results');
    }
  };

  const { data: assessment } = useQuery({
    // Shared key with every other page that fetches GET /assessments/{id}, so
    // invalidations (settings saves, question edits) refresh this page too.
    queryKey: ['assessment', assessmentId],
    queryFn: async () => {
      const res = await api.get(`/assessments/${assessmentId}`);
      return res.data;
    },
  });

  const { data: resultSettings } = useQuery({
    queryKey: ['assessment-result-settings', assessmentId],
    queryFn: () => getAssessmentResultSettings(assessmentId),
    enabled: !!assessmentId,
  });

  const { data: results = [], isLoading } = useQuery({
    queryKey: ['assessment-results', assessmentId],
    queryFn: () => getAssessmentResults(assessmentId),
  });

  const { data: analysis } = useQuery({
    queryKey: ['assessment-question-analysis', assessmentId],
    queryFn: () => getQuestionAnalysis(assessmentId),
    enabled: !!assessmentId,
  });

  const avgPercentage = results.length > 0
    ? results.reduce((sum, r) => sum + (r.percentage || 0), 0) / results.length
    : 0;

  const eligibleCount = results.filter((r) => r.codeReviewEligible).length;

  const isManual = resultSettings?.resultVisibility === 'MANUAL';

  if (isLoading) {
    return <LoadingSpinner message="Loading results..." className="h-64" />;
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Assessment Results"
        backTo="/instructor/assessments"
        backLabel="Back to Assessments"
        subtitle={assessment ? (
          <span className="inline-flex items-center gap-2">
            <span>{assessment.title}</span>
            {(assessment?.category?.name || assessment?.type?.name) && (
              <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 text-[11px] font-semibold rounded-full bg-indigo-50 text-indigo-700 border border-indigo-100">
                {[assessment?.category?.name, assessment?.type?.name]
                  .filter(Boolean)
                  .join(' · ')}
              </span>
            )}
          </span>
        ) : (
          assessment?.title
        )}
        actions={
          <button
            type="button"
            onClick={handleDownload}
            disabled={results.length === 0}
            className="inline-flex items-center gap-1.5 px-3 py-2 text-sm font-medium text-white bg-indigo-600 rounded-lg hover:bg-indigo-700 disabled:opacity-50 disabled:cursor-not-allowed"
          >
            <Download className="h-4 w-4" /> Download CSV
          </button>
        }
      />

      {/* Summary */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-6">
        <StatCard
          label="Submissions"
          value={results.length}
          icon={Users}
          color="blue"
          colorSoft="bg-blue-50 text-blue-600"
          accent="from-blue-500 to-cyan-500"
        />
        <StatCard
          label="Average Score"
          value={`${avgPercentage.toFixed(1)}%`}
          icon={BarChart3}
          color="green"
          colorSoft="bg-emerald-50 text-emerald-600"
          accent="from-emerald-500 to-teal-500"
        />
        <StatCard
          label="Highest Score"
          value={results.length > 0 ? `${Math.max(...results.map((r) => r.percentage || 0)).toFixed(0)}%` : '0%'}
          icon={Trophy}
          color="yellow"
          colorSoft="bg-amber-50 text-amber-600"
          accent="from-amber-500 to-orange-500"
        />
        <StatCard
          label="Code Review Eligible"
          value={eligibleCount}
          icon={Star}
          color="purple"
          colorSoft="bg-purple-50 text-purple-600"
          accent="from-purple-500 to-fuchsia-500"
        />
      </div>

      {/* Question-wise analysis */}
      {analysis?.questions?.length > 0 && (
        <div className="mb-6 bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-200 flex items-center justify-between">
            <div className="flex items-center gap-3">
              <BarChart3 className="h-5 w-5 text-indigo-600" />
              <div>
                <h2 className="text-base font-semibold text-gray-900">Question-wise analysis</h2>
                <p className="text-xs text-gray-500">
                  Based on each student&apos;s latest attempt
                  {analysis.attemptedStudents > 0 && ` — ${analysis.attemptedStudents} student${analysis.attemptedStudents === 1 ? '' : 's'} attempted`}
                </p>
              </div>
            </div>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[720px]">
              <thead className="bg-gray-50 border-b border-gray-200">
                <tr>
                  <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Question</th>
                  <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Section</th>
                  <th className="px-5 py-3 text-center text-xs font-semibold text-gray-500 uppercase">Cleared</th>
                  <th className="px-5 py-3 text-center text-xs font-semibold text-gray-500 uppercase">Not cleared</th>
                  <th className="px-5 py-3 text-center text-xs font-semibold text-gray-500 uppercase">Unanswered</th>
                  <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Cleared %</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-100">
                {analysis.questions.map((q, i) => (
                  <tr key={q.questionId ?? i} className="hover:bg-gray-50">
                    <td className="px-5 py-3 text-sm text-gray-900">
                      <span className="font-medium">Q{i + 1}.</span>{' '}
                      {q.questionTitle || 'Untitled question'}
                      {q.marks != null && (
                        <span className="ml-2 text-xs text-gray-500">({q.marks} {q.marks === 1 ? 'mark' : 'marks'})</span>
                      )}
                    </td>
                    <td className="px-5 py-3 text-sm text-gray-500">{q.sectionName || '—'}</td>
                    <td className="px-5 py-3 text-center text-sm font-semibold text-emerald-600">{q.clearedCount}</td>
                    <td className="px-5 py-3 text-center text-sm font-medium text-amber-600">{q.notClearedCount}</td>
                    <td className="px-5 py-3 text-center text-sm text-gray-400">{q.unansweredCount}</td>
                    <td className="px-5 py-3">
                      {q.clearedPercentage == null ? (
                        <span className="text-xs text-gray-400">Not assigned</span>
                      ) : (
                        <div className="flex items-center gap-2">
                          <div className="h-1.5 w-20 rounded-full bg-gray-100 overflow-hidden">
                            <div
                              className="h-full rounded-full bg-emerald-500"
                              style={{ width: `${Math.min(100, q.clearedPercentage)}%` }}
                            />
                          </div>
                          <span className="text-sm font-medium text-gray-700">{q.clearedPercentage}%</span>
                        </div>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Results Table */}
      {results.length === 0 ? (
        <EmptyState
          icon={Trophy}
          title="No results yet"
          description="Results will appear here once students complete the assessment."
        />
      ) : (
        <div className="bg-white rounded-2xl border border-gray-200 overflow-x-auto shadow-sm">
          <table className="w-full min-w-[640px]">
            <thead className="bg-gray-50 border-b border-gray-200">
              <tr>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Rank</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Student</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Score</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Percentage</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Review</th>
                {isManual && (
                  <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Status</th>
                )}
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Report</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-100">
              {[...results]
                .sort((a, b) => (b.percentage || 0) - (a.percentage || 0))
                .map((r, idx) => (
                  <tr key={r.resultId} className="hover:bg-gray-50">
                    <td className="px-5 py-3 text-sm">
                      {idx === 0 && results.length > 1 ? (
                        <span className="text-yellow-500 font-bold">🏆 1</span>
                      ) : (
                        <span className="text-gray-400">{idx + 1}</span>
                      )}
                    </td>
                    <td className="px-5 py-3">
                      <div className="flex items-center gap-2">
                        <div className="h-8 w-8 rounded-full bg-indigo-100 flex items-center justify-center">
                          <span className="text-xs font-semibold text-indigo-600">
                             {(r.student?.fullName || r.student?.email || 'S').charAt(0).toUpperCase()}
                           </span>
                         </div>
                         <div>
                           <p className="text-sm font-medium text-gray-900">{r.student?.fullName || 'Student'}</p>
                           <p className="text-xs text-gray-400">{r.student?.email}</p>
                        </div>
                      </div>
                    </td>
                    <td className="px-5 py-3 text-sm font-medium text-gray-900">
                      {r.totalScore}/{r.maxScore}
                    </td>
                    <td className="px-5 py-3">
                      <div className="flex items-center gap-2">
                        <div className="flex-1 h-2 bg-gray-200 rounded-full max-w-25">
                          <div
                            className={`h-2 rounded-full ${
                              r.percentage >= 90 ? 'bg-green-500' :
                              r.percentage >= 70 ? 'bg-blue-500' :
                              r.percentage >= 50 ? 'bg-yellow-500' : 'bg-red-500'
                            }`}
                            style={{ width: `${Math.min(r.percentage || 0, 100)}%` }}
                          />
                        </div>
                        <span className="text-sm font-medium text-gray-700">{r.percentage?.toFixed(1)}%</span>
                      </div>
                    </td>
                    <td className="px-5 py-3">
                      {r.codeReviewEligible ? (
                        <span className="inline-flex items-center gap-1 px-2 py-0.5 text-xs font-semibold rounded-full bg-green-100 text-green-700">
                          <Star className="h-3 w-3" /> Eligible
                        </span>
                      ) : (
                        <span className="text-xs text-gray-400">—</span>
                      )}
                    </td>
                    {isManual && (
                      <td className="px-5 py-3">
                        <span className={cn(
                          'inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-semibold border',
                          r.finalStatus === 'CLEARED'
                            ? 'text-emerald-600 bg-emerald-50 border-emerald-100'
                            : r.finalStatus === 'BLOCKED'
                              ? 'text-white bg-slate-900 border-slate-900'
                              : r.finalStatus === 'NOT_CLEARED'
                                ? 'text-red-600 bg-red-50 border-red-100'
                                : 'text-amber-600 bg-amber-50 border-amber-100'
                        )}>
                        {r.finalStatus === 'PENDING' || !r.finalStatus ? (
                          <Clock className="h-3.5 w-3.5" />
                        ) : (
                          <CheckCircle2 className="h-3.5 w-3.5" />
                        )}
                          {r.finalStatus === 'PENDING' || !r.finalStatus ? 'Pending' : r.finalStatus.replace(/_/g, ' ')}
                        </span>
                        {!r.finalStatus || r.finalStatus === 'PENDING' ? (
                          <Link
                            to={`/instructor/assessments/${assessmentId}/report/${r.student?.userId}`}
                            className="ml-2 text-xs font-medium text-indigo-600 hover:text-indigo-800 underline-offset-2 hover:underline"
                          >
                            Issue verdict
                          </Link>
                        ) : null}
                      </td>
                    )}
                    <td className="px-5 py-3">
                      {r.student?.userId ? (
                        <Link
                          to={`/instructor/assessments/${assessmentId}/report/${r.student?.userId}`}
                          className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-800"
                        >
                          <FileText className="h-3.5 w-3.5" /> View Report
                        </Link>
                      ) : (
                        <span className="text-xs text-gray-400">—</span>
                      )}
                    </td>
                  </tr>
                ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
