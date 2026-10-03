import { useEffect, useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Trophy, CheckCircle2, XCircle, Hourglass, ShieldAlert,
  MessageSquare, ArrowRight, Sparkles, Send, MessageSquareCode
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import {
  getStudentResultStatus, requestCodeReview,
} from '../../features/assessment/assessmentService';
import { releaseAllMediaStreams } from '../../features/proctoring/mediaSessionManager';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import PostTestCodeReviewModal from '../../components/student/PostTestCodeReviewModal';
import portalLogo from '../../assets/portal-logo.png';
import { cn } from '../../lib/utils';

export default function AssessmentResultPage() {
  useEffect(() => {
    releaseAllMediaStreams();
  }, []);

  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const [comment, setComment] = useState('');
  const [reviewError, setReviewError] = useState('');
  const [isReviewModalOpen, setIsReviewModalOpen] = useState(false);
  const [promptShown, setPromptShown] = useState(false);

  const { data: status, isLoading } = useQuery({
    queryKey: ['result-status', assessmentId, user?.userId],
    queryFn: () => getStudentResultStatus(assessmentId, user?.userId),
    enabled: !!assessmentId && !!user?.userId,
    retry: false,
  });

  // Automatically trigger Post-Test Code Review Prompt Modal on test completion
  useEffect(() => {
    if (
      status?.hasResult &&
      !promptShown &&
      status.reviewStatus !== 'REVIEW_REQUESTED' &&
      status.reviewStatus !== 'REVIEWED'
    ) {
      setPromptShown(true);
      setIsReviewModalOpen(true);
    }
  }, [status?.hasResult, status?.reviewStatus, promptShown]);

  const reviewMutation = useMutation({
    mutationFn: (studentComment) => requestCodeReview(status?.resultId, studentComment),
    onSuccess: () => {
      setComment('');
      setReviewError('');
      queryClient.invalidateQueries({ queryKey: ['result-status', assessmentId, user?.userId] });
      queryClient.invalidateQueries({ queryKey: ['student-code-reviews'] });
    },
    onError: (err) => {
      setReviewError(
        err?.response?.data?.message
          || 'Your review request could not be sent. Please try again.',
      );
    },
  });

  if (isLoading) {
    return <LoadingSpinner message="Loading assessment result..." className="h-screen bg-slate-50" />;
  }

  // Student never finished this assessment
  if (!status?.hasResult) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-slate-50 p-4">
        <div className="w-full max-w-md bg-white border border-slate-200 rounded-3xl p-6 text-center shadow-lg animate-fadeIn">
          <XCircle className="h-12 w-12 text-rose-500 mx-auto mb-3" />
          <h2 className="text-lg font-bold text-slate-900 mb-1">Result Not Found</h2>
          <p className="text-xs text-slate-500 mb-5">You may not have completed this assessment yet.</p>
          <button
            type="button"
            onClick={() => navigate('/student/my-courses')}
            className="w-full py-2.5 px-4 rounded-xl bg-violet-600 hover:bg-violet-700 text-white text-xs font-bold transition-all cursor-pointer"
          >
            Return to My Courses
          </button>
        </div>
      </div>
    );
  }

  const finalStatus = status.finalStatus || (status.passed ? 'CLEARED' : 'NOT_CLEARED');
  const pending = finalStatus === 'PENDING';
  const reviewRequested = status.reviewStatus === 'REVIEW_REQUESTED' || status.reviewStatus === 'REVIEWED';

  // Resolved feedback message
  const feedbackMessage =
    status.instructorFeedback ||
    status.verdictReason ||
    (pending
      ? 'Your assessment has been submitted. The instructor will review your submission and provide feedback shortly.'
      : status.passed
        ? 'Great job! You have successfully completed this assessment.'
        : 'Assessment completed. Please review your concepts and prepare for the next attempt.');

  return (
    <div className="min-h-screen bg-[#f8fafc] text-slate-900 flex flex-col items-center justify-center p-4 sm:p-6 relative select-none">
      {/* Soft ambient project brand background glow */}
      <div className="fixed inset-0 overflow-hidden pointer-events-none -z-10 bg-[#f8fafc]">
        <div className="absolute -top-24 right-1/4 w-[600px] h-[600px] bg-indigo-100/50 rounded-full blur-[100px]" />
        <div className="absolute -bottom-24 left-1/4 w-[600px] h-[600px] bg-violet-100/40 rounded-full blur-[100px]" />
      </div>

      {/* Main Container Card */}
      <div className="w-full max-w-lg bg-white border border-slate-200/90 rounded-3xl shadow-2xl shadow-indigo-900/10 p-6 sm:p-8 flex flex-col relative overflow-hidden transition-all duration-300">
        
        {/* Top Header: Logo with Name */}
        <div className="flex items-center justify-between border-b border-slate-100 pb-5 mb-6">
          <div className="flex items-center gap-3">
            <img
              src={portalLogo}
              alt="Portal Logo"
              className="h-9 w-9 object-contain shrink-0"
            />
            <div>
              <span className="font-extrabold text-lg sm:text-xl text-slate-900 tracking-tight block leading-tight">
                SkillStreak
              </span>
              <span className="text-[11px] font-medium text-slate-500 block">
                {status.assessmentTitle || 'Assessment Summary'}
              </span>
            </div>
          </div>
          <span className="px-2.5 py-1 rounded-lg bg-indigo-50 text-indigo-700 border border-indigo-100 text-xs font-bold">
            Completed
          </span>
        </div>

        {/* 1. SCORE */}
        <div className="mb-4 p-4 rounded-2xl bg-slate-50/90 border border-slate-200/80 flex items-center justify-between gap-4">
          <div className="flex items-center gap-2.5 text-slate-500 text-xs font-bold uppercase tracking-wider shrink-0">
            <Trophy className="h-4 w-4 text-indigo-600 shrink-0" />
            <span>Score</span>
          </div>
          <div className="text-right">
            <p className="text-xl sm:text-2xl font-black text-slate-900 leading-tight">
              {status.percentage != null ? `${Math.round(status.percentage)}%` : 'Pending'}
            </p>
            <span
              className={cn(
                "inline-block text-[11px] font-bold px-2 py-0.5 rounded-md mt-1",
                finalStatus === 'CLEARED'
                  ? "bg-emerald-100 text-emerald-700 border border-emerald-200"
                  : finalStatus === 'PENDING'
                    ? "bg-amber-100 text-amber-700 border border-amber-200"
                    : "bg-rose-100 text-rose-700 border border-rose-200"
              )}
            >
              {finalStatus === 'CLEARED'
                ? 'Passed / Cleared'
                : finalStatus === 'PENDING'
                  ? 'Result Awaited'
                  : 'Not Cleared'}
            </span>
          </div>
        </div>

        {/* 2. CODE REVIEW STATUS / ACTION */}
        <div className="mb-4 p-4 rounded-2xl bg-slate-50/90 border border-slate-200/80 space-y-3">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-2.5 text-slate-500 text-xs font-bold uppercase tracking-wider shrink-0">
              <MessageSquareCode className="h-4 w-4 text-indigo-600 shrink-0" />
              <span>Code Review</span>
            </div>
            {reviewRequested ? (
              <span className="text-xs font-extrabold px-3 py-1 rounded-xl border flex items-center gap-1.5 bg-amber-100 text-amber-800 border-amber-300">
                <Hourglass className="h-3.5 w-3.5 text-amber-600" />
                <span>Requested</span>
              </span>
            ) : (
              <button
                type="button"
                onClick={() => setIsReviewModalOpen(true)}
                className="text-xs font-bold px-3 py-1 rounded-xl border border-indigo-200 bg-indigo-50 hover:bg-indigo-100 text-indigo-700 transition-colors flex items-center gap-1.5 cursor-pointer"
              >
                <Sparkles className="h-3.5 w-3.5 text-indigo-600" />
                <span>Request Review</span>
              </button>
            )}
          </div>

          <p className="text-[11px] text-slate-500 font-medium">
            {reviewRequested
              ? 'Your query has been submitted. Check the Code Review section for instructor feedback and replies.'
              : 'Submit your code query or questions to get detailed feedback from the instructor.'}
          </p>

          {reviewRequested && (
            <div className="pt-2 border-t border-slate-200/60 flex items-center justify-between">
              <span className="text-[11px] text-slate-500">Track discussion in Code Review</span>
              <button
                type="button"
                onClick={() => navigate('/student/code-reviews')}
                className="text-xs font-bold text-indigo-600 hover:text-indigo-800 flex items-center gap-1"
              >
                <span>View Thread</span>
                <ArrowRight className="w-3.5 h-3.5" />
              </button>
            </div>
          )}
        </div>

        {/* 3. FEEDBACK */}
        <div className="mb-6 p-4 rounded-2xl bg-slate-50/90 border border-slate-200/80 space-y-1.5">
          <div className="flex items-center gap-2.5 text-slate-500 text-xs font-bold uppercase tracking-wider">
            <MessageSquare className="h-4 w-4 text-indigo-600 shrink-0" />
            <span>Feedback</span>
          </div>
          <p className="text-xs sm:text-sm text-slate-700 leading-relaxed pt-1">
            {feedbackMessage}
          </p>
        </div>

        {/* 4. END ASSESSMENT BUTTON */}
        <div>
          <button
            type="button"
            onClick={() => navigate('/student/my-courses')}
            className="w-full py-3.5 px-6 rounded-2xl font-bold text-sm sm:text-base text-white shadow-lg bg-gradient-to-r from-indigo-600 to-violet-600 hover:from-indigo-700 hover:to-violet-700 shadow-indigo-600/25 active:scale-[0.99] flex items-center justify-center gap-2.5 transition-all duration-200 cursor-pointer group"
          >
            <span>End Assessment</span>
            <ArrowRight className="h-4 w-4 group-hover:translate-x-1.5 transition-transform duration-200" />
          </button>
        </div>

      </div>

      {/* Post-Test Code Review Yes/No Popup Modal */}
      <PostTestCodeReviewModal
        isOpen={isReviewModalOpen}
        onClose={() => setIsReviewModalOpen(false)}
        assessmentId={assessmentId}
        assessmentTitle={status.assessmentTitle}
        resultId={status.resultId}
        percentage={status.percentage}
        score={status.totalScore}
        maxScore={status.maxScore}
        onSuccess={() => {
          queryClient.invalidateQueries({ queryKey: ['result-status', assessmentId, user?.userId] });
        }}
      />
    </div>
  );
}
