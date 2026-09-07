import { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Trophy, CheckCircle2, XCircle, Code2, MessageSquare,
  ArrowLeft, Star, Send, Clock, Target, FileText, Hourglass,
  MonitorSmartphone, Globe, Server, AlertTriangle, MousePointerClick,
  Maximize, Layers, ShieldCheck, CalendarClock, Timer
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import {
  getAssessment, getAssessmentResult, requestCodeReview, getTimeExtensions, DIFFICULTY_BADGE
} from '../../features/assessment/assessmentService';
import { releaseAllMediaStreams } from '../../features/proctoring/mediaSessionManager';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import { parseISTDate } from '../../lib/utils';
import Button from '../../components/ui/Button';
import { cn } from '../../lib/utils';
import toast from 'react-hot-toast';

function formatDuration(totalSeconds) {
  if (totalSeconds == null) return '—';
  const h = Math.floor(totalSeconds / 3600);
  const m = Math.floor((totalSeconds % 3600) / 60);
  const s = totalSeconds % 60;
  const parts = [];
  if (h > 0) parts.push(`${h}h`);
  if (m > 0 || h > 0) parts.push(`${m}m`);
  parts.push(`${s}s`);
  return parts.join(' ');
}

function formatDateTime(iso) {
  if (!iso) return '—';
  const d = parseISTDate(iso);
  if (isNaN(d.getTime())) return '—';
  return d.toLocaleString('en-US', {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    timeZone: 'Asia/Kolkata',
  });
}

export default function AssessmentResultPage() {
  useEffect(() => {
    releaseAllMediaStreams();
  }, []);
  const { assessmentId } = useParams();
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const [comment, setComment] = useState('');

  // Time extension history for this student
  const { data: timeExtensions = [] } = useQuery({
    queryKey: ['time-extensions', assessmentId, user?.userId],
    queryFn: () => getTimeExtensions(assessmentId, { userId: user?.userId }),
    enabled: !!assessmentId && !!user?.userId,
  });

  const { data: result, isLoading, isError, error } = useQuery({
    queryKey: ['assessment-result', assessmentId, user?.userId],
    queryFn: () => getAssessmentResult(assessmentId, user?.userId),
    enabled: !!assessmentId && !!user?.userId,
    retry: false,
  });

  // Assessment metadata (category/type) so the result page reflects the
  // assessment's configured kind — MCQ vs coding vs script vs Linux.
  const { data: assessment } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
    enabled: !!assessmentId,
  });

  const reviewMutation = useMutation({
    mutationFn: () => requestCodeReview(result.resultId, comment),
    onSuccess: () => {
      toast.success('Code review request submitted!');
      queryClient.invalidateQueries({ queryKey: ['assessment-result'] });
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to submit review request');
    },
  });

  if (isLoading) {
    return <LoadingSpinner message="Loading results..." className="h-dvh" />;
  }

  // Result exists but is held (MANUAL visibility + not yet published) — the backend
  // returns 403 so we surface a friendly "pending" state instead of an error page.
  const isPendingResult = isError && error?.response?.status === 403;
  if (isPendingResult) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-slate-50">
        <div className="text-center animate-fadeIn max-w-md mx-auto px-6">
          <div className="h-20 w-20 rounded-2xl bg-gradient-to-br from-amber-50 to-orange-50 border border-amber-100 flex items-center justify-center mx-auto mb-5">
            <Hourglass className="h-10 w-10 text-amber-400" />
          </div>
          <h2 className="text-xl font-bold text-gray-900 mb-2">Result Awaited</h2>
          <p className="text-gray-500 mb-6">
            Your assessment has been submitted. The instructor will review and publish your
            result shortly. Please check back later.
          </p>
          <Link
            to="/student/my-courses"
            className="inline-flex items-center gap-1.5 text-indigo-600 hover:text-indigo-800 font-medium"
          >
            <ArrowLeft className="h-4 w-4" /> Back to My Courses
          </Link>
        </div>
      </div>
    );
  }

  if (isError || !result) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-slate-50">
        <div className="text-center animate-fadeIn">
          <XCircle className="h-16 w-16 text-red-300 mx-auto mb-4" />
          <h2 className="text-xl font-bold text-gray-900 mb-2">Result Not Found</h2>
          <p className="text-gray-500 mb-6">You may not have completed this assessment yet.</p>
          <Link
            to="/student/my-courses"
            className="text-indigo-600 hover:text-indigo-800 font-medium inline-flex items-center gap-1.5"
          >
            <ArrowLeft className="h-4 w-4" /> Back to My Courses
          </Link>
        </div>
      </div>
    );
  }

  const passed = result.passed ?? result.percentage >= (result.passMarks ?? 0);
  const scoreColor = passed ? 'text-emerald-600' : 'text-red-500';
  const scoreRingColor = passed ? 'border-emerald-200' : 'border-red-100';
  const summary = result.executionSummary;
  const proctoring = result.proctoring;
  const finalScoreDisplay = (
    (summary?.finalScore != null ? summary.finalScore : result.totalScore) ?? 0
  ).toFixed(1).replace(/\.0$/, '');
  const totalMarksDisplay = (
    (summary?.totalMarks != null ? summary.totalMarks : result.maxScore) ?? 0
  ).toFixed(1).replace(/\.0$/, '');
  const fmtMarks = (v) => ((v ?? 0).toFixed(1).replace(/\.0$/, ''));

  const submissionMeta = [
    {
      icon: CalendarClock,
      label: 'Submitted At',
      value: formatDateTime(result.completedAt),
    },
    {
      icon: Timer,
      label: 'Duration',
      value: formatDuration(result.durationSeconds ?? proctoring?.durationSeconds),
    },
    {
      icon: Layers,
      label: 'Attempt',
      value: result.attemptNumber
        ? `${result.attemptNumber}${result.attemptLimit ? ` / ${result.attemptLimit}` : ''}`
        : '—',
    },
    {
      icon: Target,
      label: 'Pass Marks',
      value: result.passMarks != null ? `${result.passMarks}%` : '—',
    },
    ...(timeExtensions.length > 0 ? [{
      icon: Timer,
      label: 'Time Extension',
      value: `+${timeExtensions.reduce((sum, e) => sum + (e.extensionMinutes || 0), 0)} min`,
    }] : []),
  ];

  return (
    <div className="min-h-screen bg-slate-50">
      {/* Header */}
      <div className="bg-white border-b border-gray-200">
        <div className="max-w-4xl mx-auto px-4 py-6">
          <Link
            to="/student/my-courses"
            className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 mb-4 transition-colors"
          >
            <ArrowLeft className="h-4 w-4 mr-1.5" /> Back to My Courses
          </Link>
          <h1 className="text-2xl font-bold text-gray-900 tracking-tight">{result.assessmentTitle}</h1>
          <div className="flex items-center gap-2 mt-1">
            <p className="text-sm text-gray-500">Assessment Results</p>
            {(assessment?.category?.name || assessment?.type?.name) && (
              <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 text-[11px] font-semibold rounded-full bg-indigo-50 text-indigo-700 border border-indigo-100">
                {[assessment?.category?.name, assessment?.type?.name]
                  .filter(Boolean)
                  .join(' · ')}
              </span>
            )}
          </div>
        </div>
      </div>

      <div className="max-w-4xl mx-auto px-4 py-8 space-y-8 animate-fadeIn">
        {/* Score Card */}
        <div className="bg-white rounded-2xl shadow-sm border border-gray-200 overflow-hidden relative">
          <div className={cn('absolute inset-x-0 top-0 h-1.5 bg-gradient-to-r', passed ? 'from-emerald-500 to-teal-500' : 'from-red-400 to-orange-400')} />
          <div className="p-8 flex flex-col md:flex-row items-center gap-8">
            {/* Score Circle */}
            <div className="shrink-0">
              <div className={cn('w-36 h-36 rounded-full border-8 flex items-center justify-center bg-slate-50', scoreRingColor)}>
                <div className="text-center">
                  <p className={cn('text-3xl font-black', scoreColor)}>
                    {result.percentage?.toFixed(0)}%
                  </p>
                  <p className="text-xs text-gray-500 mt-1 font-medium">{passed ? 'Passed' : 'Not Passed'}</p>
                </div>
              </div>
            </div>

            {/* Score Details */}
            <div className="flex-1 grid grid-cols-2 md:grid-cols-3 gap-6">
              <div>
                <p className="text-xs text-gray-400 uppercase tracking-wide font-semibold">Total Score</p>
                <p className="text-2xl font-bold text-gray-900">
                  {finalScoreDisplay}/{totalMarksDisplay}
                </p>
                <p className="text-[11px] text-gray-400 mt-0.5">Correct − Negative</p>
              </div>
              <div>
                <p className="text-xs text-gray-400 uppercase tracking-wide font-semibold flex items-center gap-1">
                  <Target className="h-3 w-3" /> Answered
                </p>
                <p className="text-2xl font-bold text-gray-900">
                  {summary?.attempted ?? summary?.answeredQuestions ?? (result.questionDetails?.length || 0)}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-400 uppercase tracking-wide font-semibold flex items-center gap-1">
                  <MessageSquare className="h-3 w-3" /> Code Review
                </p>
                <p className={cn('text-lg font-bold', result.codeReviewEligible ? 'text-emerald-600' : 'text-gray-400')}>
                  {result.codeReviewEligible ? '✓ Eligible' : 'Not Eligible'}
                </p>
              </div>
            </div>

            {/* Trophy */}
            {result.percentage >= 90 && (
              <div className="shrink-0 text-center">
                <div className="h-20 w-20 rounded-2xl bg-gradient-to-br from-amber-50 to-orange-50 border border-amber-100 flex items-center justify-center mx-auto">
                  <Trophy className="h-10 w-10 text-amber-400" />
                </div>
                <p className="text-xs text-amber-600 font-bold mt-1.5">Excellent!</p>
              </div>
            )}
          </div>
        </div>

        {/* Submission Info */}
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
          {submissionMeta.map(({ icon: Icon, label, value }) => (
            <div key={label} className="bg-white rounded-xl shadow-sm border border-gray-200 p-4">
              <p className="text-xs text-gray-400 uppercase tracking-wide font-semibold flex items-center gap-1.5 mb-1.5">
                <Icon className="h-3.5 w-3.5" /> {label}
              </p>
              <p className="text-sm font-bold text-gray-900 truncate">{value}</p>
            </div>
          ))}
        </div>

        {/* Execution Summary */}
        {summary && (
          <div className="bg-white rounded-2xl shadow-sm border border-gray-200 overflow-hidden">
            <div className="px-6 py-4 bg-gradient-to-r from-indigo-50 to-violet-50 border-b border-indigo-100 flex items-center gap-2">
              <ShieldCheck className="h-5 w-5 text-indigo-600" />
              <h2 className="text-lg font-semibold text-gray-900">Result Breakdown</h2>
            </div>
            <div className="p-6">
              {/* Primary breakdown table */}
              <div className="rounded-xl border border-gray-200 overflow-hidden mb-6">
                <table className="w-full text-sm">
                  <thead>
                    <tr className="bg-slate-50 border-b border-gray-200">
                      <th className="text-left px-4 py-2.5 font-semibold text-gray-600">Metric</th>
                      <th className="text-right px-4 py-2.5 font-semibold text-gray-600">Value</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-gray-100">
                    <tr>
                      <td className="px-4 py-2.5 text-gray-700">Total Questions</td>
                      <td className="px-4 py-2.5 text-right font-bold text-gray-900">{summary.totalQuestions}</td>
                    </tr>
                    <tr>
                      <td className="px-4 py-2.5 text-gray-700">Answered</td>
                      <td className="px-4 py-2.5 text-right font-bold text-emerald-600">{summary.attempted ?? summary.answeredQuestions}</td>
                    </tr>
                    <tr>
                      <td className="px-4 py-2.5 text-gray-700">Not Answered</td>
                      <td className="px-4 py-2.5 text-right font-bold text-red-500">{summary.notAttempted ?? (summary.totalQuestions - (summary.attempted ?? summary.answeredQuestions ?? 0))}</td>
                    </tr>
                    <tr>
                      <td className="px-4 py-2.5 text-gray-700">Correct</td>
                      <td className="px-4 py-2.5 text-right font-bold text-emerald-600">{summary.correct ?? '—'}</td>
                    </tr>
                    <tr>
                      <td className="px-4 py-2.5 text-gray-700">Wrong</td>
                      <td className="px-4 py-2.5 text-right font-bold text-red-500">{summary.wrong ?? '—'}</td>
                    </tr>
                    <tr>
                      <td className="px-4 py-2.5 text-gray-700">Bookmarked</td>
                      <td className="px-4 py-2.5 text-right font-bold text-amber-600">{summary.bookmarked ?? 0}</td>
                    </tr>
                    <tr className="border-t-2 border-gray-200">
                      <td className="px-4 py-2.5 text-gray-700 font-semibold">Total Marks</td>
                      <td className="px-4 py-2.5 text-right font-bold text-gray-900">{totalMarksDisplay}</td>
                    </tr>
                    <tr>
                      <td className="px-4 py-2.5 text-gray-700">Correct Marks</td>
                      <td className="px-4 py-2.5 text-right font-bold text-emerald-600">
                        +{fmtMarks(summary.correctMarks)}
                      </td>
                    </tr>
                    <tr>
                      <td className="px-4 py-2.5 text-gray-700">Negative Marks</td>
                      <td className="px-4 py-2.5 text-right font-bold text-red-500">
                        {summary.negativeMarks > 0 ? `-${fmtMarks(summary.negativeMarks)}` : '0'}
                      </td>
                    </tr>
                    <tr className="bg-slate-50 border-t-2 border-gray-200">
                      <td className="px-4 py-2.5 font-bold text-gray-900">Final Score</td>
                      <td className={cn('px-4 py-2.5 text-right font-black text-lg', passed ? 'text-emerald-600' : 'text-red-500')}>
                        {finalScoreDisplay} / {totalMarksDisplay}
                      </td>
                    </tr>
                    <tr className="bg-slate-50 border-t-2 border-gray-200">
                      <td className="px-4 py-2.5 font-bold text-gray-900">Status</td>
                      <td className="px-4 py-2.5 text-right">
                        <span className={cn(
                          'inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-bold',
                          passed ? 'bg-emerald-100 text-emerald-700' : 'bg-red-100 text-red-600',
                        )}>
                          {passed ? 'Passed' : 'Failed'}
                        </span>
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>

              {/* Coding test case progress (if applicable) */}
              {summary.totalTestCases > 0 && (
                <div>
                  <div className="flex items-center justify-between text-sm mb-2">
                    <span className="text-gray-500 font-medium">
                      Test Cases: {summary.passedTestCases}/{summary.totalTestCases}
                    </span>
                    <span className="text-gray-900 font-bold">{summary.accuracyPercent?.toFixed(1)}% accuracy</span>
                  </div>
                  <div className="h-2.5 rounded-full bg-slate-100 overflow-hidden">
                    <div
                      className={cn('h-full rounded-full bg-gradient-to-r', passed ? 'from-emerald-500 to-teal-500' : 'from-red-400 to-orange-400')}
                      style={{ width: `${Math.min(100, (summary.passedTestCases / summary.totalTestCases) * 100)}%` }}
                    />
                  </div>
                </div>
              )}
            </div>
          </div>
        )}

        {/* Proctoring Details */}
        {proctoring && (
          <div className="bg-white rounded-2xl shadow-sm border border-gray-200 overflow-hidden">
            <div className="px-6 py-4 bg-gradient-to-r from-slate-50 to-slate-100 border-b border-gray-200 flex items-center gap-2">
              <MonitorSmartphone className="h-5 w-5 text-slate-600" />
              <h2 className="text-lg font-semibold text-gray-900">Proctoring Details</h2>
            </div>
            <div className="p-6 space-y-6">
              <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
                <div className="rounded-xl bg-slate-50 border border-gray-200 p-4">
                  <p className="text-xs text-gray-400 uppercase tracking-wide font-semibold flex items-center gap-1.5 mb-1">
                    <Globe className="h-3.5 w-3.5" /> IP Address
                  </p>
                  <p className="text-sm font-bold text-gray-900 font-mono">{proctoring.ipAddress || '—'}</p>
                </div>
                <div className="rounded-xl bg-slate-50 border border-gray-200 p-4">
                  <p className="text-xs text-gray-400 uppercase tracking-wide font-semibold flex items-center gap-1.5 mb-1">
                    <Server className="h-3.5 w-3.5" /> Operating System
                  </p>
                  <p className="text-sm font-bold text-gray-900">{proctoring.os || proctoring.devicePlatform || '—'}</p>
                </div>
                <div className="rounded-xl bg-slate-50 border border-gray-200 p-4">
                  <p className="text-xs text-gray-400 uppercase tracking-wide font-semibold flex items-center gap-1.5 mb-1">
                    <Globe className="h-3.5 w-3.5" /> Browser
                  </p>
                  <p className="text-sm font-bold text-gray-900">{proctoring.browser || '—'}</p>
                </div>
                <div className="rounded-xl bg-slate-50 border border-gray-200 p-4">
                  <p className="text-xs text-gray-400 uppercase tracking-wide font-semibold flex items-center gap-1.5 mb-1">
                    <MonitorSmartphone className="h-3.5 w-3.5" /> Device
                  </p>
                  <p className="text-sm font-bold text-gray-900">{proctoring.device || '—'}</p>
                </div>
              </div>

              <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
                <div className="rounded-xl bg-slate-50 border border-gray-200 p-4">
                  <p className="text-xs text-gray-400 uppercase tracking-wide font-semibold flex items-center gap-1.5 mb-1">
                    <MousePointerClick className="h-3.5 w-3.5" /> Tab Switches
                  </p>
                  <p className={cn('text-xl font-black', proctoring.tabSwitchCount > 0 ? 'text-amber-600' : 'text-emerald-600')}>
                    {proctoring.tabSwitchCount ?? 0}
                  </p>
                </div>
                <div className="rounded-xl bg-slate-50 border border-gray-200 p-4">
                  <p className="text-xs text-gray-400 uppercase tracking-wide font-semibold flex items-center gap-1.5 mb-1">
                    <Maximize className="h-3.5 w-3.5" /> Fullscreen Exits
                  </p>
                  <p className={cn('text-xl font-black', proctoring.fullscreenExitCount > 0 ? 'text-amber-600' : 'text-emerald-600')}>
                    {proctoring.fullscreenExitCount ?? 0}
                  </p>
                </div>
                <div className="rounded-xl bg-slate-50 border border-gray-200 p-4">
                  <p className="text-xs text-gray-400 uppercase tracking-wide font-semibold flex items-center gap-1.5 mb-1">
                    <AlertTriangle className="h-3.5 w-3.5" /> Violations
                  </p>
                  <p className={cn('text-xl font-black', proctoring.totalViolations > 0 ? 'text-red-500' : 'text-emerald-600')}>
                    {proctoring.totalViolations ?? 0}
                  </p>
                </div>
                <div className="rounded-xl bg-slate-50 border border-gray-200 p-4">
                  <p className="text-xs text-gray-400 uppercase tracking-wide font-semibold flex items-center gap-1.5 mb-1">
                    <ShieldCheck className="h-3.5 w-3.5" /> Status
                  </p>
                  <p className="text-xl font-black text-gray-900 capitalize">{proctoring.status || '—'}</p>
                </div>
              </div>
            </div>
          </div>
        )}

        {/* Question Details */}
        {result.questionDetails?.length > 0 && (
          <div className="space-y-4">
            <h2 className="text-lg font-semibold text-gray-900 flex items-center gap-2">
              <Code2 className="h-5 w-5 text-indigo-500" />
              Question Results
            </h2>
            {result.questionDetails.map((q, idx) => {
              const diff = DIFFICULTY_BADGE[q.difficulty] || DIFFICULTY_BADGE.EASY;
              const qLang = String(q.language || '').toLowerCase();
              return (
                <div
                  key={q.questionId}
                  className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden hover:shadow-md transition-shadow"
                >
                  <div className="p-5">
                    <div className="flex items-start justify-between mb-3 gap-3">
                      <div className="flex items-center gap-3 flex-wrap">
                        <span className="inline-flex items-center justify-center h-7 w-7 rounded-lg bg-indigo-50 text-indigo-600 text-xs font-bold shrink-0">
                          {idx + 1}
                        </span>
                        <h3 className="font-semibold text-gray-900">{q.questionTitle}</h3>
                        <span className={cn('px-2 py-0.5 text-xs font-semibold rounded-full border', diff.bg, diff.color, diff.border)}>
                          {diff.label}
                        </span>
                      </div>
                      <div className="flex items-center gap-2 shrink-0">
                        {q.status === 'PASSED' ? (
                          <CheckCircle2 className="h-5 w-5 text-emerald-500" />
                        ) : q.status === 'PARTIAL' ? (
                          <Clock className="h-5 w-5 text-amber-500" />
                        ) : (
                          <XCircle className="h-5 w-5 text-red-500" />
                        )}
                        <span className={cn('text-sm font-bold', q.status === 'PASSED' ? 'text-emerald-600' : q.status === 'PARTIAL' ? 'text-amber-600' : 'text-red-600')}>
                          {q.score?.toFixed(0)}%
                        </span>
                      </div>
                    </div>

                    <div className="flex flex-wrap items-center gap-5 text-sm text-gray-500 mb-3 pl-10">
                      {String(q.language || '').toLowerCase() === 'mcq' ? (
                        <span>
                          Type: <strong className="text-gray-700">Multiple Choice</strong>
                        </span>
                      ) : String(q.language || '').toLowerCase() === 'script' ? (
                        <span>
                          Type: <strong className="text-gray-700">Script / Text Answer</strong>
                        </span>
                      ) : (
                        <span>Language: <strong className="text-gray-700">{q.language}</strong></span>
                      )}
                      {q.language !== 'mcq' && (
                        <span>
                          Test Cases: <strong className="text-gray-700">{q.totalPassed}/{q.totalTestCases}</strong>
                        </span>
                      )}
                      {qLang === 'mcq' && q.sourceCode != null && (
                        <span className="inline-flex items-center gap-1.5">
                          <span className="text-gray-400">Selected:</span>
                          <strong className="text-gray-700">{q.sourceCode}</strong>
                        </span>
                      )}
                    </div>

                    {/* Submitted answer preview — only for actual coding (or script/text)
                        answers. MCQ options are already shown inline above. */}
                    {q.sourceCode != null && qLang !== 'mcq' && (
                      <details className="group pl-10">
                        <summary className="text-sm text-indigo-600 cursor-pointer hover:text-indigo-800 font-medium inline-flex items-center gap-1.5">
                          <FileText className="h-3.5 w-3.5" /> {qLang === 'script' ? 'View Submitted Answer' : 'View Submitted Code'}
                        </summary>
                        <pre className="mt-2 bg-slate-900 text-slate-200 rounded-xl p-4 text-xs font-mono overflow-x-auto max-h-64 overflow-y-auto">
                          {q.sourceCode}
                        </pre>
                      </details>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )}

        {/* Code Review Section */}
        {result.codeReviewEligible && (
          <div className="bg-white rounded-2xl shadow-sm border border-gray-200 overflow-hidden">
            <div className="px-6 py-4 bg-gradient-to-r from-emerald-50 to-teal-50 border-b border-emerald-100 flex items-center gap-2">
              <Star className="h-5 w-5 text-emerald-600" />
              <h2 className="text-lg font-semibold text-emerald-900">Code Review</h2>
            </div>
            <div className="p-6">
              {result.reviewStatus === 'PENDING' && (
                <div>
                  <p className="text-sm text-gray-600 mb-4 leading-relaxed">
                    You scored in the 90–99% range! You can request a code review from your instructor.
                  </p>
                  <textarea
                    value={comment}
                    onChange={(e) => setComment(e.target.value)}
                    placeholder="Add your code explanation or specific questions for the instructor..."
                    className="w-full border border-gray-300 rounded-xl p-3 text-sm focus:ring-2 focus:ring-indigo-500/30 focus:border-indigo-500 outline-none transition-all resize-none h-24 bg-white"
                  />
                  <Button
                    onClick={() => reviewMutation.mutate()}
                    disabled={reviewMutation.isPending || !comment.trim()}
                    loading={reviewMutation.isPending}
                    className="mt-3"
                  >
                    <Send className="h-4 w-4" />
                    {reviewMutation.isPending ? 'Submitting...' : 'Request Code Review'}
                  </Button>
                </div>
              )}

              {result.reviewStatus === 'REVIEW_REQUESTED' && (
                <div className="flex items-center gap-3 text-amber-700 bg-amber-50 border border-amber-100 rounded-xl p-4">
                  <MessageSquare className="h-5 w-5 shrink-0" />
                  <div>
                    <p className="font-medium">Review Requested</p>
                    <p className="text-sm text-amber-600 mt-0.5">
                      Your code review request has been sent to the instructor. You'll receive feedback soon.
                    </p>
                  </div>
                </div>
              )}

              {result.reviewStatus === 'REVIEWED' && (
                <div>
                  <div className="flex items-center gap-2 text-emerald-700 mb-3">
                    <CheckCircle2 className="h-5 w-5" />
                    <p className="font-semibold">Instructor Feedback Received</p>
                  </div>
                  <div className="bg-slate-50 border border-gray-200 rounded-xl p-4 text-sm text-gray-700 leading-relaxed">
                    {result.instructorFeedback}
                  </div>
                </div>
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
