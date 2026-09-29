import { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Trophy, XCircle, Hourglass, ShieldAlert, ArrowLeft,
  CalendarClock, Timer, Layers, CheckCircle2, MessageSquare
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import {
  getStudentResultStatus, getTimeExtensions, requestCodeReview,
} from '../../features/assessment/assessmentService';
import { releaseAllMediaStreams } from '../../features/proctoring/mediaSessionManager';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import SectionBreakdown from '../../components/assessment/SectionBreakdown';
import { buttonVariants } from '../../components/ui/Button';
import { cn, parseISTDate } from '../../lib/utils';

function formatDateTime(iso) {
  if (!iso) return '—';
  const d = parseISTDate(iso);
  if (Number.isNaN(d.getTime())) return '—';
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

// Every colour the status hero needs, keyed by final status. Keeping these as
// lookup tables avoids scattering nested ternaries through the JSX and makes it
// impossible for the accent of one element to drift from the accent of another.
const STATUS_TONE = {
  PENDING: {
    bar: 'from-amber-400 to-orange-400',
    icon: 'text-amber-400',
    title: 'text-amber-600',
    outcome: 'Awaiting Decision',
  },
  CLEARED: {
    bar: 'from-emerald-500 to-teal-500',
    icon: 'text-emerald-500',
    title: 'text-emerald-600',
    outcome: 'Passed',
  },
  NOT_CLEARED: {
    bar: 'from-red-400 to-orange-400',
    icon: 'text-red-500',
    title: 'text-red-500',
    outcome: 'Not Passed',
  },
  BLOCKED: {
    bar: 'from-red-500 to-rose-500',
    icon: 'text-red-500',
    title: 'text-red-600',
    outcome: 'Blocked',
  },
};


function AssessmentResultPage() {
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

  // Time-extension history for this student's latest attempt. Declared alongside
  // the other queries (not further down) so hook order stays stable across the
  // early returns below. The endpoint only ever returns the latest attempt's
  // rows, so summing extensionMinutes cannot double-count a previous attempt.
  const { data: timeExtensions = [] } = useQuery({
    queryKey: ['time-extensions', assessmentId, user?.userId],
    queryFn: () => getTimeExtensions(assessmentId, { userId: user?.userId }),
    enabled: !!assessmentId && !!user?.userId,
    retry: false,
  });

  // Code-review request. Declared before the early returns below so hook order stays
  // stable. The server re-validates eligibility and result ownership, so the button
  // state here is only a convenience — it never has to be trusted as the gate.
  const [comment, setComment] = useState('');
  const [reviewError, setReviewError] = useState('');
  const queryClient = useQueryClient();

  const reviewMutation = useMutation({
    mutationFn: (studentComment) => requestCodeReview(status?.resultId, studentComment),
    onSuccess: () => {
      setComment('');
      setReviewError('');
      queryClient.invalidateQueries({ queryKey: ['result-status', assessmentId, user?.userId] });
    },
    onError: (err) => {
      setReviewError(
        err?.response?.data?.message
          || 'Your review request could not be sent. Please try again.',
      );
    },
  });

  const submitReviewRequest = () => {
    setReviewError('');
    reviewMutation.mutate(comment.trim() || null);
  };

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
  const tone = STATUS_TONE[finalStatus] || STATUS_TONE.PENDING;
  const StatusIcon = meta.icon;
  const manual = status.resultVisibility === 'MANUAL';
  const pending = finalStatus === 'PENDING';
  const blocked = finalStatus === 'BLOCKED';
  // A requested review is closed to further requests; the student waits for the reply.
  const reviewRequested = status.reviewStatus === 'REVIEW_REQUESTED' || status.reviewStatus === 'REVIEWED';
  const totalExtensionMinutes = timeExtensions.reduce((sum, e) => sum + (e.extensionMinutes || 0), 0);
  const attemptLabel = status.attemptNumber == null
    ? '—'
    : `${status.attemptNumber}${status.attemptLimit ? ' / ' + status.attemptLimit : ''}`;

  const metaCards = [
    {
      icon: CalendarClock,
      label: 'Submitted At',
      value: formatDateTime(status.completedAt),
    },
    {
      icon: Layers,
      label: 'Attempt',
      value: attemptLabel,
    },
    ...(totalExtensionMinutes > 0 ? [{
      icon: Timer,
      label: 'Time Extension',
      value: `+${totalExtensionMinutes} min`,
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
          <div className={cn('absolute inset-x-0 top-0 h-1.5 bg-linear-to-r', tone.bar)} />
          <div className="p-8 flex flex-col md:flex-row items-center gap-8">
            <div className="shrink-0">
              <div className={cn('h-32 w-32 rounded-full border-8 flex items-center justify-center bg-slate-50', meta.ring)}>
                <StatusIcon className={cn('h-12 w-12', tone.icon)} />
              </div>
            </div>

            <div className="flex-1 text-center md:text-left">
              <p className="text-xs text-gray-400 uppercase tracking-widest font-semibold mb-1">
                {pending ? 'Awaiting instructor decision' : manual ? 'Instructor decision' : 'Final status'}
              </p>
              <h2 className={cn('text-3xl font-black mb-2', tone.title)}>
                {meta.title}
              </h2>
              <p className="text-sm text-gray-500 max-w-md mx-auto md:mx-0 leading-relaxed">
                {meta.description}
              </p>

              {!pending && status.percentage != null && (
                <div className="flex flex-wrap items-center justify-center md:justify-start gap-4 mt-4">
                  <div className="text-center">
                    <p className="text-2xl font-black text-gray-900">{status.percentage?.toFixed(0)}%</p>
                    <p className="text-[11px] text-gray-400 font-medium">Score</p>
                  </div>
                  <div className="h-10 w-px bg-gray-200" />
                  <div className="text-center">
                    <p className="text-2xl font-black text-gray-900">{tone.outcome}</p>
                    <p className="text-[11px] text-gray-400 font-medium">Outcome</p>
                  </div>
                </div>
              )}
            </div>
          </div>
        </div>

        {/* Submission meta */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          {metaCards.map(({ icon, label, value }) => {
            const Icon = icon;
            return (
              <div key={label} className="bg-white rounded-xl shadow-sm border border-gray-200 p-4">
                <p className="text-xs text-gray-400 uppercase tracking-wide font-semibold flex items-center gap-1.5 mb-1.5">
                  <Icon className="h-3.5 w-3.5" /> {label}
                </p>
                <p className="text-sm font-bold text-gray-900 truncate">{value}</p>
              </div>
            );
          })}
        </div>

        {/* Code review — eligibility is driven by the assessment's own settings
            (Manual Correction => always reviewable, otherwise meeting passMarks), so the
            copy must not name a hardcoded score range. The request itself posts to the
            existing /assessments/review/request endpoint, which re-validates eligibility
            and ownership server-side. */}
        {status.codeReviewEligible && (
          <div className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden">
            <div className="flex items-center gap-3 px-4 py-3 border-b border-gray-100 bg-emerald-50/60">
              <MessageSquare className="h-5 w-5 text-emerald-600 shrink-0" />
              <p className="text-sm text-emerald-800">
                {status.resultVisibility === 'MANUAL'
                  ? 'This result was graded by your instructor — you are eligible to request a code review.'
                  : `You met the pass mark of ${status.passMarks ?? 100}% — you are eligible for a code review from your instructor.`}
              </p>
            </div>

            <div className="p-4 space-y-4">
              {reviewRequested && (
                <div className="rounded-lg bg-amber-50 border border-amber-100 p-3 text-sm text-amber-800">
                  <p className="font-semibold mb-0.5">Review requested</p>
                  <p>Your request is with the instructor. You will see their feedback here once it is answered.</p>
                </div>
              )}

              {status.studentComment && (
                <div>
                  <p className="text-xs font-semibold uppercase tracking-wide text-gray-400 mb-1.5">Your comment</p>
                  <p className="text-sm text-gray-700 bg-gray-50 border border-gray-200 rounded-lg p-3 whitespace-pre-wrap">
                    {status.studentComment}
                  </p>
                </div>
              )}

              {status.instructorFeedback && (
                <div>
                  <p className="text-xs font-semibold uppercase tracking-wide text-indigo-400 mb-1.5">Instructor feedback</p>
                  <p className="text-sm text-gray-700 bg-indigo-50 border border-indigo-100 rounded-lg p-3 whitespace-pre-wrap">
                    {status.instructorFeedback}
                  </p>
                </div>
              )}

              {!reviewRequested && (
                <div>
                  <label htmlFor="code-review-comment" className="block text-xs font-semibold uppercase tracking-wide text-gray-400 mb-1.5">
                    What would you like reviewed?
                  </label>
                  <textarea
                    id="code-review-comment"
                    rows={3}
                    value={comment}
                    onChange={(e) => setComment(e.target.value)}
                    placeholder="Describe what you would like the instructor to look at (optional)."
                    className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm text-gray-900 placeholder:text-gray-400 focus:outline-none focus:ring-2 focus:ring-indigo-500/40 focus:border-indigo-500 transition-colors"
                  />
                  {reviewError && (
                    <p className="mt-2 text-sm text-red-600">{reviewError}</p>
                  )}
                  <div className="mt-3 flex justify-end">
                    <button
                      type="button"
                      onClick={submitReviewRequest}
                      disabled={reviewMutation.isPending}
                      className={buttonVariants({ variant: 'primary' })}
                    >
                      {reviewMutation.isPending ? 'Sending...' : 'Request code review'}
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>
        )}

        {/* Section-wise result (multi-section assessments). Gated like the score card above,
            so an unpublished Manual Correction result never reveals its section marks. */}
        {!pending && <SectionBreakdown sections={status.sectionResults} />}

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

export default AssessmentResultPage;
