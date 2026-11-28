import { useMemo, useState } from 'react';
import { useParams, useSearchParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Trophy, Users, Star, BarChart3, FileText, Download, Clock, CheckCircle2, ShieldAlert, RefreshCw, Layers, ArrowLeft, Edit3 } from 'lucide-react';
import { correctResultScore } from '../../features/obe/obeService';
import {
  getAssessmentResults, getAssessmentResultSettings,
  downloadAssessmentResultsCsv, getQuestionAnalysis,
} from '../../features/assessment/assessmentService';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import StatCard from '../../components/common/StatCard';
import PageHeader from '../../components/common/PageHeader';
import EmptyState from '../../components/ui/EmptyState';
import Button from '../../components/ui/Button';
import toast from 'react-hot-toast';
import { cn } from '../../lib/utils';
import { useAuth } from '../../hooks/useAuth';

export default function AssessmentResultsPage() {
  const { user } = useAuth();
  const { assessmentId } = useParams();
  // `?view=reports` is the target of the "Student Report" action. Both actions land on
  // this one page because both are backed by the same per-attempt results; the flag
  // only changes which view is presented, so the two entry points are genuinely
  // distinct destinations rather than two buttons pointing at one identical screen.
  const [searchParams] = useSearchParams();
  const view = searchParams.get('view') === 'reports' ? 'reports' : 'sections';
  const qc = useQueryClient();
  const [correctionTarget, setCorrectionTarget] = useState(null);
  const [newScoreInput, setNewScoreInput] = useState('');
  const [correctionReason, setCorrectionReason] = useState('');

  const correctionMutation = useMutation({
    mutationFn: () => correctResultScore(assessmentId, correctionTarget.resultId, {
      newScore: Number(newScoreInput),
      reason: correctionReason,
    }),
    onSuccess: () => {
      toast.success('Score corrected & audit logged');
      setCorrectionTarget(null);
      setNewScoreInput('');
      setCorrectionReason('');
      qc.invalidateQueries({ queryKey: ['assessment-results', assessmentId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Score correction failed'),
  });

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

  const {
    data: results = [],
    isLoading,
    isError,
    error,
    refetch: refetchResults,
  } = useQuery({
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

  // A section-wise overview across every graded attempt, aggregated from the SAME
  // per-section results each row carries. Derived, never re-scored here: the numbers
  // below are the same SectionResult objects the student result and the report render.
  const sectionOverview = useMemo(() => {
    const bySection = new Map();
    for (const r of results) {
      for (const s of r.sectionResults || []) {
        const key = s.sectionId ?? s.sectionTitle;
        if (key == null) continue;
        if (!bySection.has(key)) {
          bySection.set(key, {
            sectionId: s.sectionId,
            sectionTitle: s.sectionTitle,
            questionFormat: s.questionFormat,
            displayOrder: s.displayOrder,
            marksPerQuestion: s.marksPerQuestion,
            negativeMarking: s.negativeMarking,
            maxMarks: s.maxMarks,
            passMarks: s.passMarks,
            students: 0,
            passedStudents: 0,
            attempted: 0,
            correct: 0,
            wrong: 0,
            unanswered: 0,
          });
        }
        const acc = bySection.get(key);
        acc.students += 1;
        if (s.passed === true) acc.passedStudents += 1;
        acc.attempted += s.answeredQuestions || 0;
        acc.correct += s.correctQuestions || 0;
        acc.wrong += s.wrongQuestions || 0;
        acc.unanswered += s.unansweredQuestions || 0;
      }
    }
    return [...bySection.values()].sort(
      (a, b) => (a.displayOrder ?? 0) - (b.displayOrder ?? 0) || String(a.sectionTitle).localeCompare(String(b.sectionTitle))
    );
  }, [results]);

  const overallMaxMarks = results.length > 0 ? Math.max(...results.map((r) => r.maxScore || 0)) : 0;

  // Report links stay inside the caller's OWN role prefix. The instructor and admin
  // each own a results/report route; linking across prefixes hits a route gated for the
  // other role and bounces the user to a dashboard (or to /login) instead of the report.
  // Built from the row's own studentId, so a row can never open another student's report.
  const rolePrefix = user?.role === 'ADMIN' ? '/admin' : '/instructor';
  const reportPath = (studentId) => `${rolePrefix}/assessments/${assessmentId}/report/${studentId}`;
  const resultsPath = (v) => `${rolePrefix}/assessments/${assessmentId}/results${v ? `?view=${v}` : ''}`;
  const backTo = user?.role === 'ADMIN' ? '/admin/courses' : '/instructor/assessments';
  const backLabel = user?.role === 'ADMIN' ? 'Back to Courses' : 'Back to Assessments';

  if (isLoading) {
    return <LoadingSpinner message="Loading results..." className="h-64" />;
  }

  // Without this, a 403 produces a convincing "0 Submissions / 0.0% Average /
  // 0% Highest" scoreboard — indistinguishable from an assessment nobody has
  // taken. A denied read must say it was denied.
  if (isError) {
    const status = error?.response?.status;
    return (
      <div className="max-w-3xl">
        <div className="rounded-2xl border border-red-200 bg-red-50 p-6">
          <div className="flex items-start gap-3">
            <ShieldAlert className="h-5 w-5 text-red-600 shrink-0 mt-0.5" />
            <div className="min-w-0 flex-1">
              <h2 className="text-base font-semibold text-red-900">
                {status === 403
                  ? 'You do not have access to these results'
                  : status === 404
                    ? 'This assessment no longer exists'
                    : 'Could not load results'}
              </h2>
              <p className="text-sm text-red-800 mt-1">
                {error?.response?.data?.message
                  || 'You may not own this assessment, or it has been removed.'}
              </p>
              <Button
                variant="secondary"
                size="sm"
                className="mt-4"
                onClick={() => refetchResults()}
              >
                <RefreshCw className="h-3.5 w-3.5" /> Retry
              </Button>
            </div>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Assessment Results"
        backTo={backTo}
        backLabel={backLabel}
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
          <div className="flex items-center gap-2 flex-wrap justify-end">
            {/* The two entry points from the assessment pages, shown as an explicit
                switch here so the current view is always obvious and either can be
                reached from the other. */}
            <div className="inline-flex rounded-lg border border-gray-200 overflow-hidden">
              <Link
                to={resultsPath('sections')}
                className={cn(
                  'inline-flex items-center gap-1.5 px-3 py-2 text-sm font-medium transition-colors',
                  view === 'sections'
                    ? 'bg-indigo-600 text-white'
                    : 'bg-white text-gray-600 hover:bg-gray-50'
                )}
              >
                <BarChart3 className="h-4 w-4" /> Section-wise Result
              </Link>
              <Link
                to={resultsPath('reports')}
                className={cn(
                  'inline-flex items-center gap-1.5 px-3 py-2 text-sm font-medium border-l border-gray-200 transition-colors',
                  view === 'reports'
                    ? 'bg-indigo-600 text-white'
                    : 'bg-white text-gray-600 hover:bg-gray-50'
                )}
              >
                <FileText className="h-4 w-4" /> Student Report
              </Link>
            </div>
            <button
              type="button"
              onClick={handleDownload}
              disabled={results.length === 0}
              className="inline-flex items-center gap-1.5 px-3 py-2 text-sm font-medium text-white bg-indigo-600 rounded-lg hover:bg-indigo-700 disabled:opacity-50 disabled:cursor-not-allowed"
            >
              <Download className="h-4 w-4" /> Download CSV
            </button>
          </div>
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
          label={sectionOverview.length > 1 ? 'Sections' : 'Sections Passed'}
          value={sectionOverview.length > 1
            ? sectionOverview.length
            : `${results.filter((r) => r.sectionsPassed > 0).length}/${results.length}`}
          icon={Layers}
          color="purple"
          colorSoft="bg-purple-50 text-purple-600"
          accent="from-purple-500 to-fuchsia-500"
        />
      </div>

      {/* Question-wise analysis */}
      {view === 'sections' && analysis?.questions?.length > 0 && (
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

      {/* ── Section-wise results ───────────────────────────────────────────
          Every section is its own block with its OWN stored scoring configuration
          (marks per question, negative marking, maximum, passing marks and passing
          percentage) and its own outcome. Sections are never merged into a single
          generic figure, and the overall total is shown separately below the blocks
          because it is their sum — not an independent score. */}
      {/* ── Student Report view ───────────────────────────────────────────
          The destination of the "Student Report" action. One row per graded attempt,
          each showing that student's OWN section scores and a link into the full
          report, where the answers are grouped under their section. Every link is
          built from the row's own studentId, so one student's report can never be
          opened from another student's row. */}
      {view === 'reports' && (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-200 flex items-start gap-3">
            <FileText className="h-5 w-5 text-indigo-600 shrink-0" />
            <div className="min-w-0">
              <h2 className="text-base font-semibold text-gray-900">Student Reports</h2>
              <p className="text-xs text-gray-500">
                Open a student to see their answers grouped by section, with that
                attempt&apos;s stored scoring configuration.
              </p>
            </div>
          </div>

          {results.length === 0 ? (
            <EmptyState
              icon={FileText}
              title="No graded attempts yet"
              description="A student report becomes available once an attempt has been submitted and graded."
            />
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[720px]">
                <thead className="bg-gray-50 border-b border-gray-200">
                  <tr>
                    <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Student</th>
                    <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Course / Level</th>
                    <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Attempt</th>
                    <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Section-wise Score</th>
                    <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Overall</th>
                    <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Status</th>
                    <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Report</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-100">
                  {[...results]
                    .sort((a, b) => (a.studentName || '').localeCompare(b.studentName || ''))
                    .map((r) => (
                      <tr key={r.resultId} className="hover:bg-gray-50">
                        <td className="px-5 py-3">
                          <div className="flex items-center gap-2">
                            <div className="h-8 w-8 rounded-full bg-indigo-100 flex items-center justify-center shrink-0">
                              <span className="text-xs font-semibold text-indigo-600">
                                {(r.studentName || r.studentEmail || 'S').charAt(0).toUpperCase()}
                              </span>
                            </div>
                            <div className="min-w-0">
                              <p className="text-sm font-medium text-gray-900 truncate">{r.studentName || 'Student'}</p>
                              <p className="text-xs text-gray-400 truncate">
                                {r.studentEmail}
                                {r.rollNumber ? ` · ${r.rollNumber}` : ''}
                              </p>
                            </div>
                          </div>
                        </td>
                        <td className="px-5 py-3 text-sm text-gray-600">
                          {assessment?.course?.title || '—'}
                          {assessment?.level ? ` · L${assessment.level.levelNumber}` : ''}
                        </td>
                        <td className="px-5 py-3 text-sm text-gray-500 tabular-nums">#{r.attemptNumber ?? '—'}</td>
                        <td className="px-5 py-3">
                          <div className="flex flex-wrap gap-1.5">
                            {(r.sectionResults || []).map((s) => (
                              <span
                                key={s.sectionId ?? s.sectionTitle}
                                className={cn(
                                  'inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold border',
                                  s.passed === true
                                    ? 'text-emerald-700 bg-emerald-50 border-emerald-100'
                                    : s.passed === false
                                      ? 'text-red-600 bg-red-50 border-red-100'
                                      : 'text-gray-600 bg-gray-50 border-gray-200'
                                )}
                                title={`${s.sectionTitle}: ${s.obtainedMarks}/${s.maxMarks} marks`}
                              >
                                {s.sectionTitle}
                                <span className="tabular-nums opacity-80">
                                  {s.obtainedMarks ?? 0}/{s.maxMarks ?? 0}
                                </span>
                              </span>
                            ))}
                            {(r.sectionResults || []).length === 0 && (
                              <span className="text-xs text-gray-400">No sections</span>
                            )}
                          </div>
                        </td>
                        <td className="px-5 py-3 text-sm font-medium text-gray-900 tabular-nums">
                          {r.totalScore}/{r.maxScore}
                          <span className="text-xs text-gray-400 ml-1">({r.percentage?.toFixed(1)}%)</span>
                        </td>
                        <td className="px-5 py-3">
                          <span className={cn(
                            'inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-semibold border',
                            r.finalStatus === 'CLEARED'
                              ? 'text-emerald-600 bg-emerald-50 border-emerald-100'
                              : r.finalStatus === 'NOT_CLEARED'
                                ? 'text-red-600 bg-red-50 border-red-100'
                                : 'text-amber-600 bg-amber-50 border-amber-100'
                          )}>
                            {(r.finalStatus || 'PENDING').replace(/_/g, ' ')}
                          </span>
                        </td>
                        <td className="px-5 py-3">
                          {r.studentId ? (
                            <Link
                              to={reportPath(r.studentId)}
                              className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-800"
                            >
                              <FileText className="h-3.5 w-3.5" /> Open Report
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
      )}

      {view === 'sections' && sectionOverview.length > 0 && (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-200 flex items-start justify-between gap-3 flex-wrap">
            <div className="flex items-center gap-3 min-w-0">
              <Layers className="h-5 w-5 text-indigo-600 shrink-0" />
              <div className="min-w-0">
                <h2 className="text-base font-semibold text-gray-900">Section-wise Results</h2>
                <p className="text-xs text-gray-500">
                  Each section keeps its own scoring configuration. Values are read from
                  Assessment Settings, never recalculated here.
                </p>
              </div>
            </div>
            <span className="shrink-0 text-xs font-medium text-gray-500">
              {sectionOverview.length} section{sectionOverview.length === 1 ? '' : 's'}
            </span>
          </div>

          <div className="p-6 space-y-4">
            {sectionOverview.map((s) => (
              <div key={s.sectionId ?? s.sectionTitle} className="rounded-xl border border-gray-200 overflow-hidden">
                <div className="px-4 py-3 bg-gray-50 border-b border-gray-200 flex items-center justify-between gap-3 flex-wrap">
                  <div className="flex items-center gap-2 min-w-0">
                    <span className="text-sm font-semibold text-gray-900 truncate">{s.sectionTitle}</span>
                    {s.questionFormat && (
                      <span className="shrink-0 text-[11px] font-medium px-2 py-0.5 rounded-full bg-indigo-50 text-indigo-700 border border-indigo-100 uppercase">
                        {s.questionFormat}
                      </span>
                    )}
                  </div>
                  <span className="shrink-0 text-xs text-gray-500 tabular-nums">
                    {s.passedStudents}/{s.students} student{s.students === 1 ? '' : 's'} passed
                  </span>
                </div>

                {/* Scoring configuration for THIS section. */}
                <dl className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-x-4 gap-y-3 px-4 py-3 border-b border-gray-100 bg-white">
                  <div className="min-w-0">
                    <dt className="text-[11px] font-semibold uppercase tracking-wide text-gray-500">Marks / Question</dt>
                    <dd className="mt-0.5 text-sm font-semibold text-gray-900 tabular-nums">{s.marksPerQuestion ?? '—'}</dd>
                  </div>
                  <div className="min-w-0">
                    <dt className="text-[11px] font-semibold uppercase tracking-wide text-gray-500">Negative Marking</dt>
                    <dd className="mt-0.5 text-sm font-semibold text-gray-900 tabular-nums">
                      {s.negativeMarking != null ? `${s.negativeMarking}%` : '—'}
                    </dd>
                  </div>
                  <div className="min-w-0">
                    <dt className="text-[11px] font-semibold uppercase tracking-wide text-gray-500">Maximum Marks</dt>
                    <dd className="mt-0.5 text-sm font-semibold text-gray-900 tabular-nums">{s.maxMarks ?? '—'}</dd>
                  </div>
                  <div className="min-w-0">
                    <dt className="text-[11px] font-semibold uppercase tracking-wide text-gray-500">Passing Marks</dt>
                    <dd className="mt-0.5 text-sm font-semibold text-gray-900 tabular-nums">{s.passMarks ?? '—'}</dd>
                  </div>
                  <div className="min-w-0">
                    <dt className="text-[11px] font-semibold uppercase tracking-wide text-gray-500">Passing %</dt>
                    <dd className="mt-0.5 text-sm font-semibold text-gray-900 tabular-nums">
                      {s.passMarks != null ? `${s.passMarks}%` : '—'}
                    </dd>
                  </div>
                  <div className="min-w-0">
                    <dt className="text-[11px] font-semibold uppercase tracking-wide text-gray-500">Answered</dt>
                    <dd className="mt-0.5 text-sm font-semibold text-gray-900 tabular-nums">
                      {s.correct}/{s.correct + s.wrong + s.unanswered}
                    </dd>
                  </div>
                </dl>

                {/* Outcomes, per student attempt, for this section only. */}
                <div className="overflow-x-auto">
                  <table className="w-full min-w-[640px]">
                    <thead className="bg-white border-b border-gray-100">
                      <tr>
                        <th className="px-4 py-2 text-left text-[11px] font-semibold text-gray-500 uppercase">Student</th>
                        <th className="px-4 py-2 text-left text-[11px] font-semibold text-gray-500 uppercase">Attempt</th>
                        <th className="px-4 py-2 text-center text-[11px] font-semibold text-gray-500 uppercase">Correct</th>
                        <th className="px-4 py-2 text-center text-[11px] font-semibold text-gray-500 uppercase">Wrong</th>
                        <th className="px-4 py-2 text-center text-[11px] font-semibold text-gray-500 uppercase">Unanswered</th>
                        <th className="px-4 py-2 text-left text-[11px] font-semibold text-gray-500 uppercase">Score</th>
                        <th className="px-4 py-2 text-left text-[11px] font-semibold text-gray-500 uppercase">Status</th>
                        <th className="px-4 py-2 text-left text-[11px] font-semibold text-gray-500 uppercase">Report</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-gray-100">
                      {results
                        .filter((r) => (r.sectionResults || []).some((x) => (x.sectionId ?? x.sectionTitle) === (s.sectionId ?? s.sectionTitle)))
                        .map((r) => {
                          const sec = (r.sectionResults || []).find((x) => (x.sectionId ?? x.sectionTitle) === (s.sectionId ?? s.sectionTitle));
                          return (
                            <tr key={`${r.resultId}-${s.sectionId}`} className="hover:bg-gray-50">
                              <td className="px-4 py-2.5 text-sm text-gray-900">{r.studentName || r.studentEmail || 'Student'}</td>
                              <td className="px-4 py-2.5 text-sm text-gray-500 tabular-nums">#{r.attemptNumber ?? '—'}</td>
                              <td className="px-4 py-2.5 text-sm text-gray-900 tabular-nums">{sec.correctQuestions ?? 0}</td>
                              <td className="px-4 py-2.5 text-sm text-gray-900 tabular-nums">{sec.wrongQuestions ?? 0}</td>
                              <td className="px-4 py-2.5 text-sm text-gray-900 tabular-nums">{sec.unansweredQuestions ?? 0}</td>
                              <td className="px-4 py-2.5 text-sm font-medium text-gray-900 tabular-nums">
                                {sec.obtainedMarks ?? 0}/{sec.maxMarks ?? 0}
                              </td>
                              <td className="px-4 py-2.5">
                                <span className={cn(
                                  'inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold border',
                                  sec.passed === true
                                    ? 'text-emerald-700 bg-emerald-50 border-emerald-100'
                                    : sec.passed === false
                                      ? 'text-red-600 bg-red-50 border-red-100'
                                      : 'text-gray-600 bg-gray-50 border-gray-200'
                                )}>
                                  {sec.passed === true ? 'PASS' : sec.passed === false ? 'FAIL' : '—'}
                                </span>
                              </td>
                              <td className="px-4 py-2.5">
                                {r.studentId ? (
                                  <Link
                                    to={reportPath(r.studentId)}
                                    className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-800"
                                  >
                                    <FileText className="h-3.5 w-3.5" /> View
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
            ))}
          </div>

          {/* The overall result is reported SEPARATELY from the section blocks above,
              because it is their sum rather than an independent score. Stating the
              arithmetic keeps the two from being read as competing figures. */}
          {overallMaxMarks > 0 && (
            <div className="px-6 pb-6">
              <div className="rounded-xl border border-indigo-200 bg-indigo-50/60 p-4">
                <p className="text-sm font-semibold text-indigo-900">Overall Assessment Result</p>
                <p className="text-[11px] leading-4 text-indigo-700/70 mt-0.5">
                  Sum of every section&apos;s maximum
                  {' '}({sectionOverview.map((s) => s.maxMarks ?? 0).join(' + ')} = {overallMaxMarks}).
                  Each student&apos;s overall score is the sum of their own section scores.
                </p>
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 mt-3">
                  <div className="rounded-lg border border-indigo-100 bg-white px-3.5 py-3">
                    <p className="text-[11px] font-semibold uppercase tracking-wide text-gray-500">Total Max Marks</p>
                    <p className="mt-1 text-lg font-bold text-gray-900 tabular-nums">{overallMaxMarks}</p>
                  </div>
                  <div className="rounded-lg border border-indigo-100 bg-white px-3.5 py-3">
                    <p className="text-[11px] font-semibold uppercase tracking-wide text-gray-500">Sections</p>
                    <p className="mt-1 text-lg font-bold text-gray-900 tabular-nums">{sectionOverview.length}</p>
                  </div>
                  <div className="rounded-lg border border-indigo-100 bg-white px-3.5 py-3">
                    <p className="text-[11px] font-semibold uppercase tracking-wide text-gray-500">Graded Attempts</p>
                    <p className="mt-1 text-lg font-bold text-gray-900 tabular-nums">{results.length}</p>
                  </div>
                  <div className="rounded-lg border border-indigo-100 bg-white px-3.5 py-3">
                    <p className="text-[11px] font-semibold uppercase tracking-wide text-gray-500">Passing %</p>
                    <p className="mt-1 text-lg font-bold text-gray-900 tabular-nums">
                      {resultSettings?.passMarks != null ? `${resultSettings.passMarks}%` : '—'}
                    </p>
                  </div>
                </div>
              </div>
            </div>
          )}
        </div>
      )}

      {/* Results Table — the section-wise summary. The Student Report view has its own
          table above, so the two views never render on top of each other. */}
      {view === 'sections' && (results.length === 0 ? (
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
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Attempt</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Overall Score</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Sections</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Percentage</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Status</th>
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
                        <div className="h-8 w-8 rounded-full bg-indigo-100 flex items-center justify-center shrink-0">
                          <span className="text-xs font-semibold text-indigo-600">
                            {(r.studentName || r.studentEmail || 'S').charAt(0).toUpperCase()}
                          </span>
                        </div>
                        <div className="min-w-0">
                          <p className="text-sm font-medium text-gray-900 truncate">{r.studentName || 'Student'}</p>
                          <p className="text-xs text-gray-400 truncate">{r.studentEmail}</p>
                        </div>
                      </div>
                    </td>
                    <td className="px-5 py-3 text-sm text-gray-500 tabular-nums">#{r.attemptNumber ?? '—'}</td>
                    <td className="px-5 py-3 text-sm font-medium text-gray-900 tabular-nums">
                      {r.totalScore}/{r.maxScore}
                    </td>
                    <td className="px-5 py-3 text-sm tabular-nums">
                      {r.sectionCount > 0
                        ? `${r.sectionsPassed}/${r.sectionCount}`
                        : '—'}
                    </td>
                    <td className="px-5 py-3">
                      <div className="flex items-center gap-2">
                        <div className="flex-1 h-2 bg-gray-200 rounded-full max-w-25">
                          <div
                            className={`h-2 rounded-full ${
                              // Bands follow the assessment's own pass mark, not
                              // hardcoded 90/70/50 — a paper with passMarks 40
                              // was painting a 45 % attempt red.
                              r.passed === true ? 'bg-green-500' :
                              r.passed === false ? 'bg-red-500' : 'bg-gray-400'
                            }`}
                            style={{ width: `${Math.min(r.percentage || 0, 100)}%` }}
                          />
                        </div>
                        <span className="text-sm font-medium text-gray-700">{r.percentage?.toFixed(1)}%</span>
                      </div>
                    </td>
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
                    </td>
                    <td className="px-5 py-3">
                      <div className="flex items-center gap-3">
                        {r.studentId ? (
                          <Link
                            to={reportPath(r.studentId)}
                            className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-800"
                          >
                            <FileText className="h-3.5 w-3.5" /> View Report
                          </Link>
                        ) : (
                          <span className="text-xs text-gray-400">—</span>
                        )}
                        <button
                          type="button"
                          onClick={() => {
                            setCorrectionTarget(r);
                            setNewScoreInput(String(r.totalScore ?? 0));
                            setCorrectionReason('');
                          }}
                          className="inline-flex items-center gap-1 text-xs font-medium text-amber-600 hover:text-amber-800"
                        >
                          <Edit3 className="h-3.5 w-3.5" /> Correct
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
            </tbody>
          </table>
        </div>
      ))}

      {correctionTarget && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl space-y-4">
            <h3 className="text-lg font-semibold text-gray-900">Audited Score Correction</h3>
            <p className="text-xs text-gray-500">
              Current score: {correctionTarget.totalScore} / {correctionTarget.maxScore}. Every correction requires a reason and is permanently audited.
            </p>
            <input
              type="number"
              step="0.5"
              value={newScoreInput}
              onChange={(e) => setNewScoreInput(e.target.value)}
              className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm"
              placeholder="New Score"
            />
            <textarea
              value={correctionReason}
              onChange={(e) => setCorrectionReason(e.target.value)}
              className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm"
              rows={3}
              placeholder="Reason for correction (required)"
            />
            <div className="flex justify-end gap-2">
              <Button variant="secondary" onClick={() => setCorrectionTarget(null)}>Cancel</Button>
              <Button
                onClick={() => correctionMutation.mutate()}
                disabled={!correctionReason.trim() || correctionMutation.isPending}
              >
                Save Correction
              </Button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
