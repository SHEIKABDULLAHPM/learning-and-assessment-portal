import { useEffect } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  Trophy, XCircle, Hourglass, ShieldAlert, ArrowLeft,
  CalendarClock, Target, Layers, CheckCircle2, MessageSquare
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { getStudentResultStatus } from '../../features/assessment/assessmentService';
import { releaseAllMediaStreams } from '../../features/proctoring/mediaSessionManager';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import { buttonVariants } from '../../components/ui/Button';
import { parseISTDate } from '../../lib/utils';
import { cn } from '../../lib/utils';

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

const FINAL_STATUS_META = {
  PENDING: {
    icon: Hourglass,
    title: 'Result Awaited',
    tone: 'amber',
    ring: 'border-amber-100',
    chip: 'bg-amber-100 text-amber-700',
    dot: 'bg-amber-400',
    description:
      'Your assessment has been submitted. The instructor will review your submission and issue a decision shortly. You will not be able to re-book while the result is pending.',
  },
  CLEARED: {
    icon: CheckCircle2,
    title: 'Cleared',
    tone: 'emerald',
    ring: 'border-emerald-200',
    chip: 'bg-emerald-100 text-emerald-700',
    dot: 'bg-emerald-500',
    description: 'The instructor cleared your assessment. The level is now completed and unlocked.',
  },
  NOT_CLEARED: {
    icon: XCircle,
    title: 'Not Cleared',
    tone: 'red',
    ring: 'border-red-100',
    chip: 'bg-red-100 text-red-600',
    dot: 'bg-red-500',
    description:
      'The instructor did not clear your assessment. You may re-attempt it according to the assessment\u2019s re-attempt policy.',
  },
  BLOCKED: {
    icon: ShieldAlert,
    title: 'Blocked',
    tone: 'red',
    ring: 'border-red-100',
    chip: 'bg-red-100 text-red-600',
    dot: 'bg-red-500',
    description: 'This level is blocked by a confirmed decision. Contact your instructor if you believe this is in error.',
  },
};

export default function AssessmentResultPage() {
  useEffect(() => {
    releaseAllMediaStreams();
  }, []);

  const { assessmentId } = useParams();
  const { user } = useAuth();

  const { data: status, isLoading } = useQuery({
    queryKey: ['result-status', assessmentId, user?.userId],
    queryFn: () => getStudentResultStatus(assessmentId, user?.userId),
    enabled: !!assessmentId && !!user?.userId,
    retry: false,
  });

  if (isLoading) {
    return <LoadingSpinner message="Loading result..." className="h-dvh" />;
  }

  // Student never finished this assessment.
  if (!status?.hasResult) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-slate-50">
        <div className="text-center animate-fadeIn">
          <XCircle className="h-16 w-16 text-red-300 mx-auto mb-4" />
          <h2 className="text-xl font-bold text-gray-900 mb-2">Result Not Found</h2>
          <p className="text-gray-500 mb-6">You may not have completed this assessment yet.</p>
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

  // Automatic-Correction mode derives the final outcome from the score.
  const finalStatus = status.finalStatus || (status.passed ? 'CLEARED' : 'NOT_CLEARED');
  const meta = FINAL_STATUS_META[finalStatus] || FINAL_STATUS_META.PENDING;
  const StatusIcon = meta.icon;
  const manual = status.resultVisibility === 'MANUAL';
  const pending = finalStatus === 'PENDING';
  const blocked = finalStatus === 'BLOCKED';
  const passed = finalStatus === 'CLEARED';
  const scoreColor = passed ? 'text-emerald-600' : 'text-red-500';
  const scoreRingColor = passed ? 'border-emerald-200' : 'border-red-100';
  const summary = status.executionSummary;
  const proctoring = status.proctoring;
  const finalScoreDisplay = (
    (summary?.finalScore != null ? summary.finalScore : status.totalScore) ?? 0
  ).toFixed(1).replace(/\.0$/, '');
  const totalMarksDisplay = (
    (summary?.totalMarks != null ? summary.totalMarks : status.maxScore) ?? 0
  ).toFixed(1).replace(/\.0$/, '');
  const fmtMarks = (v) => ((v ?? 0).toFixed(1).replace(/\.0$/, ''));

  const submissionMeta = [
    {
      icon: CalendarClock,
      label: 'Submitted At',
      value: formatDateTime(status.completedAt),
    },
    {
      icon: Timer,
      label: 'Duration',
      value: formatDuration(status.durationSeconds ?? proctoring?.durationSeconds),
    },
    {
      icon: Layers,
      label: 'Attempt',
      value: status.attemptNumber
        ? `${status.attemptNumber}${status.attemptLimit ? ` / ${status.attemptLimit}` : ''}`
        : '—',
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
        <div className="max-w-3xl mx-auto px-4 py-6">
          <Link
            to="/student/my-courses"
            className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 mb-4 transition-colors"
          >
            <ArrowLeft className="h-4 w-4 mr-1.5" /> Back to My Courses
          </Link>
          <h1 className="text-2xl font-bold text-gray-900 tracking-tight">{status.assessmentTitle}</h1>
          <div className="flex items-center gap-2 mt-1">
            <p className="text-sm text-gray-500">Assessment Result</p>
            <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 text-[11px] font-semibold rounded-full bg-indigo-50 text-indigo-700 border border-indigo-100">
              {manual ? 'Manual Correction' : 'Automatic Correction'}
            </span>
          </div>
        </div>
      </div>

      <div className="max-w-3xl mx-auto px-4 py-8 space-y-6 animate-fadeIn">
        {/* Status Hero */}
        <div className={cn('bg-white rounded-2xl shadow-sm border overflow-hidden relative', meta.ring)}>
          <div className={cn('absolute inset-x-0 top-0 h-1.5 bg-gradient-to-r', pending ? 'from-amber-400 to-orange-400' : blocked ? 'from-red-500 to-rose-500' : passed ? 'from-emerald-500 to-teal-500' : 'from-red-400 to-orange-400')} />
          <div className="p-8 flex flex-col md:flex-row items-center gap-8">
            <div className="shrink-0">
              <div className={cn('h-32 w-32 rounded-full border-8 flex items-center justify-center bg-slate-50', meta.ring)}>
                <StatusIcon className={cn('h-12 w-12', pending ? 'text-amber-400' : passed ? 'text-emerald-500' : 'text-red-500')} />
              </div>
            </div>

            <div className="flex-1 text-center md:text-left">
              <p className="text-xs text-gray-400 uppercase tracking-widest font-semibold mb-1">
                {pending ? 'Awaiting instructor decision' : manual ? 'Instructor decision' : 'Final status'}
              </p>
              <h2 className={cn('text-3xl font-black mb-2', pending ? 'text-amber-600' : passed ? 'text-emerald-600' : blocked ? 'text-red-600' : 'text-red-500')}>
                {meta.title}
              </h2>
              <p className="text-sm text-gray-500 max-w-md mx-auto md:mx-0 leading-relaxed">
                {manual && !pending ? `${meta.description} ` : meta.description}
              </p>

              {!pending && status.percentage != null && (
                <div className="flex flex-wrap items-center justify-center md:justify-start gap-4 mt-4">
                  <div className="text-center">
                    <p className="text-2xl font-black text-gray-900">{status.percentage?.toFixed(0)}%</p>
                    <p className="text-[11px] text-gray-400 font-medium">Score</p>
                  </div>
                  <div className="h-10 w-px bg-gray-200" />
                  <div className="text-center">
                    <p className="text-2xl font-black text-gray-900">{passed ? 'Passed' : blocked ? 'Blocked' : 'Not Passed'}</p>
                    <p className="text-[11px] text-gray-400 font-medium">Outcome</p>
                  </div>
                </div>
              )}
            </div>
          </div>
        </div>

        {/* Submission meta */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          {metaCards.map(({ icon: Icon, label, value }) => (
            <div key={label} className="bg-white rounded-xl shadow-sm border border-gray-200 p-4">
              <p className="text-xs text-gray-400 uppercase tracking-wide font-semibold flex items-center gap-1.5 mb-1.5">
                <Icon className="h-3.5 w-3.5" /> {label}
              </p>
              <p className="text-sm font-bold text-gray-900 truncate">{value}</p>
            </div>
          ))}
        </div>

        {/* Code review eligibility hint */}
        {status.codeReviewEligible && (
          <div className="flex items-center gap-3 bg-emerald-50 border border-emerald-100 rounded-xl p-4">
            <MessageSquare className="h-5 w-5 text-emerald-600 shrink-0" />
            <p className="text-sm text-emerald-800">
              You scored in the 90–99% range — you are eligible for a code review from your instructor.
            </p>
          </div>
        )}

        {/* Pending banner */}
        {pending && (
          <div className="rounded-xl bg-amber-50 border border-amber-100 p-4 text-sm text-amber-800">
            <p className="font-semibold mb-0.5">What happens next?</p>
            <p>
              The instructor will review your submission and issue one of: Cleared, Not Cleared, or Blocked.
              Re-booking stays closed until a decision is made so this attempt is not double-counted.
            </p>
          </div>
        )}

        {/* Verdict reason for manual correction */}
        {status.verdictReason && (
          <div className="rounded-xl bg-indigo-50 border border-indigo-100 p-4 text-sm text-indigo-900">
            <p className="font-semibold mb-0.5">Instructor note</p>
            <p>{status.verdictReason}</p>
          </div>
        )}

        {/* Re-attempt hint for Not Cleared */}
        {finalStatus === 'NOT_CLEARED' && (
          <div className="flex items-center gap-3 rounded-xl bg-slate-50 border border-gray-200 p-4">
            <Trophy className="h-5 w-5 text-indigo-400 shrink-0" />
            <p className="text-sm text-gray-600">
              You can attempt this assessment again from your course&apos;s level page, subject to the configured
              re-attempt policy.
            </p>
          </div>
        )}

        <div className="flex flex-col sm:flex-row gap-3 pt-2">
          <Link className={buttonVariants({ variant: 'primary' })} to="/student/my-courses">
            Return to My Courses
          </Link>
          {!pending && !blocked && status.attemptLimit && status.attemptNumber < status.attemptLimit && (
            <Link className={buttonVariants({ variant: 'secondary' })} to="/student/my-courses">
              View My Courses
            </Link>
          )}
        </div>
      </div>
    </div>
  );
}