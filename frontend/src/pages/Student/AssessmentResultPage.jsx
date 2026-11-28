import { useEffect, useEffectEvent, useMemo, useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Trophy, CheckCircle2, XCircle, Hourglass, HelpCircle, ShieldAlert,
  MessageSquare, ArrowRight, Sparkles, Send, MessageSquareCode, Clock,
  Code2, Check, Layers, ChevronRight
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { getStudentResultStatus, getStudentAttemptHistory } from '../../features/assessment/assessmentService';
import { createCodeReview } from '../../features/codereview/codeReviewService';
import { releaseAllMediaStreams } from '../../features/proctoring/mediaSessionManager';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import CodeSnippetViewer from '../../components/codereview/CodeSnippetViewer';
import PostTestCodeReviewModal from '../../components/student/PostTestCodeReviewModal';
import portalLogo from '../../assets/portal-logo.png';
import toast from 'react-hot-toast';
import { cn } from '../../lib/utils';

export default function AssessmentResultPage() {
  useEffect(() => {
    releaseAllMediaStreams();
  }, []);

  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();
  const queryClient = useQueryClient();

  // State for Code Review interactive section
  const [selectedReviewChoice, setSelectedReviewChoice] = useState(null); // 'YES' | 'NO' | null
  const [selectedQuestionId, setSelectedQuestionId] = useState(null);
  const [studentQueryText, setStudentQueryText] = useState('');
  const [submittedQuestions, setSubmittedQuestions] = useState(new Set());
  const [isReviewModalOpen, setIsReviewModalOpen] = useState(false);
  const [promptShown, setPromptShown] = useState(false);

  const { data: status, isLoading, isError, refetch } = useQuery({
    queryKey: ['result-status', assessmentId, user?.userId],
    queryFn: () => getStudentResultStatus(assessmentId, user?.userId),
    enabled: !!assessmentId && !!user?.userId,
    retry: false,
  });

  // The student's own attempt history — every try, not just the latest result.
  const { data: attemptHistory } = useQuery({
    queryKey: ['assessment-attempts', assessmentId, user?.userId],
    queryFn: () => getStudentAttemptHistory(assessmentId, user?.userId),
    enabled: !!assessmentId && !!user?.userId,
    retry: false,
  });

  // Memoized: a bare `|| []` would allocate a new array every render, making
  // the effect below re-run on every render (react-hooks/exhaustive-deps).
  const attendedQuestions = useMemo(() => status?.attendedQuestions || [], [status]);

  // Default selection to first attended question when available
  useEffect(() => {
    if (attendedQuestions.length > 0 && !selectedQuestionId) {
      setSelectedQuestionId(attendedQuestions[0].questionId);
    }
  }, [attendedQuestions, selectedQuestionId]);

  const [isEnding, setIsEnding] = useState(false);

  // Mutation to submit code review query for a specific question
  const submitQueryMutation = useMutation({
    mutationFn: ({ question, queryText }) =>
      createCodeReview({
        assessmentId: assessmentId || null,
        resultId: status?.resultId ? Number(status.resultId) : null,
        courseId: status?.encryptedCourseId || status?.courseId || null,
        questionId: question.questionId,
        questionNumber: question.questionNumber,
        questionTitle: question.questionTitle,
        title: `Question ${question.questionNumber}: ${question.questionTitle || 'Coding Problem'}`,
        codeSnippet: question.sourceCode || '// No code recorded',
        language: question.language || 'java',
        reason: queryText.trim(),
      }),
    onSuccess: (newReview, variables) => {
      setSubmittedQuestions((prev) => new Set(prev).add(variables.question.questionId));
      setStudentQueryText('');
      queryClient.invalidateQueries({ queryKey: ['result-status', assessmentId, user?.userId] });
      queryClient.invalidateQueries({ queryKey: ['student-code-reviews'] });
      toast.success(`Query for Question ${variables.question.questionNumber} submitted to course instructor!`);
    },
    onError: (err) => {
      toast.error(err?.response?.data?.message || 'Failed to submit review query');
    },
  });

  const handleSubmitQuestionQuery = (e) => {
    e.preventDefault();
    if (!studentQueryText.trim()) {
      toast.error('Please enter your query or feedback for the instructor');
      return;
    }
    const currentQ = attendedQuestions.find((q) => q.questionId === selectedQuestionId) || attendedQuestions[0];
    if (!currentQ) {
      toast.error('Please select a question to review');
      return;
    }
    submitQueryMutation.mutate({
      question: currentQ,
      queryText: studentQueryText,
    });
  };

  const handleEndAssessment = async () => {
    const currentQ = attendedQuestions.find((q) => q.questionId === selectedQuestionId) || attendedQuestions[0];
    if (studentQueryText.trim() && currentQ && (!selectedReviewChoice || selectedReviewChoice === 'YES') && isEligible) {
      setIsEnding(true);
      try {
        await submitQueryMutation.mutateAsync({
          question: currentQ,
          queryText: studentQueryText.trim(),
        });
      } catch (err) {
        console.error('Failed to submit query on End Assessment:', err);
      } finally {
        setIsEnding(false);
      }
    }
    navigate('/student/my-courses');
  };

  // Automatically trigger Post-Test Code Review Prompt Modal on test completion
  // Open the code-review prompt once, when an unreviewed result first appears.
  // Routed through an effect event so the effect itself stays free of
  // synchronous setState calls.
  const openReviewPrompt = useEffectEvent(() => {
    setPromptShown(true);
    setIsReviewModalOpen(true);
  });
  useEffect(() => {
    if (
      status?.hasResult &&
      !promptShown &&
      status.reviewStatus !== 'REVIEW_REQUESTED' &&
      status.reviewStatus !== 'REVIEWED'
    ) {
      openReviewPrompt();
    }
  }, [status?.hasResult, status?.reviewStatus, promptShown]);

  if (isLoading) {
    return <LoadingSpinner message="Loading assessment result..." className="h-screen bg-slate-50" />;
  }

  // The fetch itself failed (network/server) — do NOT render "Result Not Found",
  // which would wrongly tell the student they never finished.
  if (isError || !status) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-slate-50 p-4">
        <div className="w-full max-w-md bg-white border border-slate-200 rounded-3xl p-6 text-center shadow-lg animate-fadeIn">
          <XCircle className="h-12 w-12 text-rose-500 mx-auto mb-3" />
          <h2 className="text-lg font-bold text-slate-900 mb-1">Unable to load your result</h2>
          <p className="text-xs text-slate-500 mb-5">Something went wrong while fetching this result. Please try again.</p>
          <div className="flex gap-2">
            <button
              type="button"
              onClick={() => refetch()}
              className="flex-1 py-2.5 px-4 rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-bold transition-all cursor-pointer"
            >
              Try again
            </button>
            <button
              type="button"
              onClick={() => navigate('/student/my-courses')}
              className="flex-1 py-2.5 px-4 rounded-xl bg-white border border-slate-200 hover:bg-slate-50 text-slate-700 text-xs font-bold transition-all cursor-pointer"
            >
              Return to My Courses
            </button>
          </div>
        </div>
      </div>
    );
  }

  // No result. The server now reports the latest attempt's status, so a
  // TERMINATED / INVALIDATED attempt gets an honest explanation instead of the
  // misleading "you may not have completed this assessment yet" — the student
  // DID sit it; the proctoring system (or an instructor) ended it.
  if (!status?.hasResult) {
    const attemptStatus = status?.attemptStatus;
    const wasEnded = attemptStatus === 'TERMINATED' || attemptStatus === 'INVALIDATED';
    return (
      <div className="min-h-screen flex items-center justify-center bg-slate-50 p-4">
        <div className="w-full max-w-md bg-white border border-slate-200 rounded-3xl p-6 text-center shadow-lg animate-fadeIn">
          <XCircle className="h-12 w-12 text-rose-500 mx-auto mb-3" />
          <h2 className="text-lg font-bold text-slate-900 mb-1">
            {wasEnded ? 'Assessment ended without a result' : 'Result Not Found'}
          </h2>
          <p className="text-xs text-slate-500 mb-5">
            {wasEnded
              ? attemptStatus === 'INVALIDATED'
                ? 'This assessment was invalidated by a confirmed decision, so no result was recorded for it. Please contact your instructor.'
                : 'This assessment was ended during the exam (for example by a monitoring rule or an instructor action), so no result was recorded for it. Please contact your instructor.'
              : 'You may not have completed this assessment yet.'}
          </p>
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

  // The server's verdict is authoritative. The old fallback
  // (`passed ? CLEARED : NOT_CLEARED`) collapsed the third state, so a BLOCKED
  // result delivered without finalStatus rendered as "Not Cleared". When the
  // server sends no verdict at all, say so rather than inventing one.
  const finalStatus = status.finalStatus || null;
  const isEligible = Boolean(status.codeReviewCriteriaMet);
  const activeQuestion = attendedQuestions.find((q) => q.questionId === selectedQuestionId) || attendedQuestions[0];

  // Resolved feedback message
  const feedbackMessage =
    status.instructorFeedback ||
    status.verdictReason ||
    (finalStatus === 'PENDING'
      ? 'Your assessment has been submitted. The instructor will review your submission and provide feedback shortly.'
      : finalStatus === 'BLOCKED'
        ? 'This assessment was blocked by a confirmed decision. Please contact your instructor.'
        : finalStatus === 'CLEARED'
          ? 'Great job! You have successfully completed this assessment.'
          : 'Assessment completed. Please review your concepts and prepare for the next attempt.');

  return (
    <div className="min-h-screen bg-[#f8fafc] text-slate-900 flex flex-col items-center justify-center p-4 sm:p-6 relative select-none">
      {/* Soft ambient project brand background glow */}
      <div className="fixed inset-0 overflow-hidden pointer-events-none -z-10 bg-[#f8fafc]">
        <div className="absolute -top-24 right-1/4 w-150 h-150 bg-indigo-100/50 rounded-full blur-[100px]" />
        <div className="absolute -bottom-24 left-1/4 w-150 h-150 bg-violet-100/40 rounded-full blur-[100px]" />
      </div>

      {/* Main Container Card */}
      <div className="w-full max-w-xl bg-white border border-slate-200/90 rounded-3xl shadow-2xl shadow-indigo-900/10 p-6 sm:p-8 flex flex-col relative overflow-hidden transition-all duration-300 my-8">
        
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

        {/* 1. SCORE & PERFORMANCE SUMMARY */}
        <div className="mb-6 space-y-4">
          {/* Status Verdict Banner */}
          {finalStatus === 'CLEARED' ? (
            <div className="flex items-center gap-3.5 p-4 rounded-2xl bg-emerald-50 border border-emerald-200">
              <CheckCircle2 className="h-8 w-8 text-emerald-600 shrink-0" />
              <div>
                <h3 className="text-base font-extrabold text-emerald-950 leading-tight">Passed / Assessment Cleared</h3>
                <p className="text-xs text-emerald-800 mt-0.5">Congratulations! You have satisfied the required passing criteria.</p>
              </div>
            </div>
          ) : finalStatus === 'PENDING' ? (
            <div className="flex items-center gap-3.5 p-4 rounded-2xl bg-amber-50 border border-amber-200">
              <Hourglass className="h-8 w-8 text-amber-600 shrink-0" />
              <div>
                <h3 className="text-base font-extrabold text-amber-950 leading-tight">Result Awaited</h3>
                <p className="text-xs text-amber-800 mt-0.5">Your assessment has been submitted. The instructor will evaluate and publish results shortly.</p>
              </div>
            </div>
          ) : finalStatus === 'BLOCKED' ? (
            <div className="flex items-center gap-3.5 p-4 rounded-2xl bg-slate-900 text-white border border-slate-700">
              <ShieldAlert className="h-8 w-8 text-rose-400 shrink-0" />
              <div>
                <h3 className="text-base font-extrabold text-white leading-tight">Assessment Blocked</h3>
                <p className="text-xs text-slate-300 mt-0.5">This attempt was blocked by a confirmed proctoring decision. Please contact your instructor.</p>
              </div>
            </div>
          ) : (
            <div className="flex items-center gap-3.5 p-4 rounded-2xl bg-rose-50 border border-rose-200">
              <XCircle className="h-8 w-8 text-rose-600 shrink-0" />
              <div>
                <h3 className="text-base font-extrabold text-rose-950 leading-tight">Not Cleared</h3>
                <p className="text-xs text-rose-800 mt-0.5">You did not achieve the required passing score on this attempt.</p>
              </div>
            </div>
          )}

          {/* Metrics Grid */}
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            <div className="p-3.5 rounded-2xl bg-slate-50 border border-slate-200 text-center">
              <span className="text-[11px] font-semibold text-slate-500 uppercase tracking-wider block">Score</span>
              <p className="text-2xl font-black text-slate-900 mt-0.5">
                {status.percentage != null ? `${status.percentage.toFixed(1)}%` : 'Pending'}
              </p>
            </div>
            <div className="p-3.5 rounded-2xl bg-slate-50 border border-slate-200 text-center">
              <span className="text-[11px] font-semibold text-slate-500 uppercase tracking-wider block">Marks Obtained</span>
              <p className="text-2xl font-black text-indigo-600 mt-0.5">
                {status.totalScore != null
                  ? Number(status.totalScore).toFixed(1)
                  : status.percentage != null && status.maxScore != null
                    ? ((status.percentage / 100) * status.maxScore).toFixed(1)
                    : '—'}
              </p>
            </div>
            <div className="p-3.5 rounded-2xl bg-slate-50 border border-slate-200 text-center">
              <span className="text-[11px] font-semibold text-slate-500 uppercase tracking-wider block">Total Marks</span>
              <p className="text-2xl font-black text-slate-900 mt-0.5">
                {status.maxScore != null ? Number(status.maxScore).toFixed(1) : '—'}
              </p>
            </div>
            <div className="p-3.5 rounded-2xl bg-slate-50 border border-slate-200 text-center">
              <span className="text-[11px] font-semibold text-slate-500 uppercase tracking-wider block">Passing Required</span>
              <p className="text-2xl font-black text-slate-700 mt-0.5">
                {status.passMarks || 50}%
              </p>
            </div>
          </div>
        </div>

        {/* 2. CODE REVIEW ELIGIBILITY & QUESTION-BY-QUESTION SUBMISSION */}
        <div className="mb-5 p-5 rounded-2xl bg-slate-50/90 border border-slate-200/80 space-y-4">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-2.5 text-slate-700 text-xs font-bold uppercase tracking-wider shrink-0">
              <MessageSquareCode className="h-4 w-4 text-indigo-600 shrink-0" />
              <span>Code Review Eligible</span>
            </div>

            {/* If Eligible is NO: Default displays "No" badge */}
            {!isEligible ? (
              <span className="text-xs font-extrabold px-3 py-1 rounded-xl border flex items-center gap-1.5 bg-slate-100 text-slate-700 border-slate-300">
                <XCircle className="h-3.5 w-3.5 text-slate-500" />
                <span>No</span>
              </span>
            ) : (
              /* If Eligible is YES: Allow student to select Yes or No */
              <div className="flex items-center gap-1 bg-white p-1 rounded-xl border border-slate-200 shadow-2xs">
                <button
                  type="button"
                  onClick={() => setSelectedReviewChoice('NO')}
                  className={`px-3 py-1.5 rounded-lg text-xs font-bold transition-all cursor-pointer ${
                    selectedReviewChoice === 'NO'
                      ? 'bg-slate-200 text-slate-800 shadow-xs'
                      : 'text-slate-500 hover:text-slate-800'
                  }`}
                >
                  No
                </button>
                <button
                  type="button"
                  onClick={() => setSelectedReviewChoice('YES')}
                  className={`px-3.5 py-1.5 rounded-lg text-xs font-bold transition-all cursor-pointer flex items-center gap-1.5 ${
                    selectedReviewChoice === 'YES'
                      ? 'bg-emerald-600 text-white shadow-xs'
                      : 'text-emerald-700 hover:bg-emerald-50'
                  }`}
                >
                  <CheckCircle2 className="w-3.5 h-3.5" />
                  <span>Yes</span>
                </button>
              </div>
            )}
          </div>

          {/* Criteria feedback explanation */}
          <div className="text-[11px] font-medium leading-relaxed bg-white/90 p-3 rounded-xl border border-slate-200/70">
            {isEligible ? (
              <div className="flex items-start gap-2 text-emerald-800 font-semibold">
                <CheckCircle2 className="h-3.5 w-3.5 text-emerald-600 shrink-0 mt-0.5" />
                <span>{status.codeReviewCriteriaFeedback || 'Submitted score satisfies all instructor-defined criteria for Code Review.'}</span>
              </div>
            ) : (
              <div className="flex items-start gap-2 text-slate-600">
                <XCircle className="h-3.5 w-3.5 text-slate-400 shrink-0 mt-0.5" />
                <span>{status.codeReviewCriteriaFeedback || 'Submitted code does not meet the instructor-defined criteria for Code Review.'}</span>
              </div>
            )}
          </div>

          {/* Prompt when student hasn't selected Yes or No yet */}
          {isEligible && selectedReviewChoice === null && (
            <div className="p-3 bg-indigo-50/60 rounded-xl border border-indigo-100 flex items-center justify-between text-xs text-indigo-900">
              <span className="font-medium">
                You meet the criteria! Select <strong className="text-emerald-700 font-bold">Yes</strong> above to choose a question and ask your instructor a query.
              </span>
              <button
                type="button"
                onClick={() => setSelectedReviewChoice('YES')}
                className="px-3 py-1 rounded-lg bg-emerald-600 text-white font-bold text-xs hover:bg-emerald-700 shadow-xs cursor-pointer shrink-0 ml-2"
              >
                Select Yes
              </button>
            </div>
          )}

          {/* If No is selected */}
          {isEligible && selectedReviewChoice === 'NO' && (
            <div className="p-3 bg-slate-50 rounded-xl border border-slate-200 text-xs text-slate-600">
              You selected <strong className="font-semibold text-slate-800">No</strong> for Code Review. You may proceed to click "End Assessment" below.
            </div>
          )}

          {/* If Eligible and student selected "YES": Show Question Number Selection & Query Submission */}
          {isEligible && selectedReviewChoice === 'YES' && (
            <div className="pt-2 border-t border-slate-200 space-y-4 animate-in fade-in duration-150">
              <div>
                <label className="block text-xs font-bold uppercase tracking-wider text-slate-800 mb-2">
                  Choose Relevant Question Number for Code Review
                </label>
                
                {attendedQuestions.length === 0 ? (
                  <p className="text-xs text-slate-400 italic">No questions found for this assessment.</p>
                ) : (
                  <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
                    {attendedQuestions.map((q) => {
                      const isSelected = (selectedQuestionId === q.questionId);
                      const isSubmitted = submittedQuestions.has(q.questionId);

                      return (
                        <button
                          key={q.questionId}
                          type="button"
                          onClick={() => setSelectedQuestionId(q.questionId)}
                          className={`p-2.5 rounded-xl border text-left transition-all cursor-pointer relative flex flex-col justify-between gap-1 ${
                            isSelected
                              ? 'bg-indigo-50/80 border-indigo-400 ring-2 ring-indigo-500/20 shadow-xs'
                              : 'bg-white border-slate-200 hover:border-slate-300 hover:bg-slate-50/70'
                          }`}
                        >
                          <div className="flex items-center justify-between">
                            <span className="text-xs font-bold text-slate-900">
                              Question {q.questionNumber}
                            </span>
                            {isSubmitted && (
                              <span className="text-[10px] font-bold text-emerald-600 bg-emerald-50 px-1.5 py-0.2 rounded border border-emerald-200">
                                Sent
                              </span>
                            )}
                          </div>
                          <span className="text-[10px] text-slate-500 truncate max-w-32.5">
                            {q.questionTitle || `Question #${q.questionNumber}`}
                          </span>
                        </button>
                      );
                    })}
                  </div>
                )}
              </div>

              {/* Detail view of active selected question */}
              {activeQuestion && (
                <div className="space-y-3 bg-white p-4 rounded-xl border border-slate-200/90 shadow-2xs">
                  <div className="flex items-center justify-between border-b border-slate-100 pb-2">
                    <div>
                      <span className="text-xs font-bold text-indigo-600 uppercase tracking-wider">
                        Question {activeQuestion.questionNumber}
                      </span>
                      <h4 className="text-sm font-bold text-slate-900">
                        {activeQuestion.questionTitle || `Coding Problem #${activeQuestion.questionNumber}`}
                      </h4>
                    </div>
                    <span className="text-[10px] font-mono uppercase font-bold px-2 py-0.5 rounded bg-slate-100 text-slate-700">
                      {activeQuestion.language || 'java'}
                    </span>
                  </div>

                  {/* Submitted Code Preview */}
                  <div className="space-y-1">
                    <label className="text-[11px] font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1">
                      <Code2 className="w-3 h-3 text-indigo-500" />
                      Your Submitted Code
                    </label>
                    <CodeSnippetViewer
                      code={activeQuestion.sourceCode}
                      language={activeQuestion.language || 'java'}
                      title={`Your Code for Question ${activeQuestion.questionNumber}`}
                      maxHeight="max-h-40"
                      collapsible={true}
                      defaultExpanded={false}
                    />
                  </div>

                  {/* Query Input Box */}
                  <form onSubmit={handleSubmitQuestionQuery} className="space-y-2.5 pt-1">
                    <label className="block text-[11px] font-bold uppercase tracking-wider text-slate-700">
                      Your Query for Instructor on Question {activeQuestion.questionNumber} <span className="text-rose-500">*</span>
                    </label>
                    <textarea
                      rows={3}
                      required
                      placeholder={`Ask your instructor about your approach, errors, or logic for Question ${activeQuestion.questionNumber}...`}
                      value={studentQueryText}
                      onChange={(e) => setStudentQueryText(e.target.value)}
                      className="w-full p-3 rounded-xl border border-slate-200 text-xs text-slate-800 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-indigo-500 bg-slate-50/50"
                    />

                    <div className="flex items-center justify-between pt-1">
                      <span className="text-[10px] text-slate-400">
                        Submit one question query at a time
                      </span>
                      <button
                        type="submit"
                        disabled={submitQueryMutation.isPending || !studentQueryText.trim()}
                        className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-700 shadow-md shadow-indigo-100 transition-all disabled:opacity-50 cursor-pointer active:scale-95"
                      >
                        {submitQueryMutation.isPending ? (
                          <>
                            <div className="w-3 h-3 border-2 border-white/30 border-t-white rounded-full animate-spin" />
                            Sending...
                          </>
                        ) : (
                          <>
                            <Send className="w-3 h-3" />
                            Submit Query for Question {activeQuestion.questionNumber}
                          </>
                        )}
                      </button>
                    </div>
                  </form>
                </div>
              )}

              {/* View in Code Reviews link */}
              <div className="flex items-center justify-between text-xs pt-1 border-t border-slate-200/60">
                <span className="text-slate-500 text-[11px]">Track instructor solutions:</span>
                <button
                  type="button"
                  onClick={() => navigate('/student/code-reviews')}
                  className="font-bold text-indigo-600 hover:text-indigo-800 flex items-center gap-1 cursor-pointer"
                >
                  <span>Go to Code Reviews</span>
                  <ArrowRight className="w-3.5 h-3.5" />
                </button>
              </div>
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

        {/* 4. PROCTORING EVIDENCE NOTICE — rendered only when the backend reports that
            this session's evidence was actually removed by the retention policy (stripped
            payloads or a purged session), never merely because a cleanup run completed. */}
        {status.evidenceNotice && (
          <div className="mb-6 p-4 rounded-2xl bg-amber-50/90 border border-amber-200/90 space-y-1.5">
            <div className="flex items-center gap-2.5 text-amber-800 text-xs font-bold uppercase tracking-wider">
              <Clock className="h-4 w-4 text-amber-600 shrink-0" />
              <span>Proctoring Records</span>
            </div>
            <p className="text-xs sm:text-sm text-amber-900/90 leading-relaxed">
              {status.evidenceNotice} Your scores, result and the recorded event counts are
              unchanged and remain part of your assessment history.
            </p>
          </div>
        )}

        {/* Attempt N of M — the attempt number and the limit were on the response
            but never rendered, so a student could not tell which try they were
            looking at. */}
        {status.attemptNumber != null && (
          <div className="w-full max-w-3xl rounded-2xl border border-slate-200 bg-white px-5 py-3 shadow-sm flex items-center justify-between gap-3">
            <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">
              Attempt
            </span>
            <span className="text-sm font-semibold text-slate-800">
              {status.attemptNumber}
              {status.attemptLimit != null ? ` of ${status.attemptLimit}` : ''}
              {attemptHistory?.totalAttempts > 1 ? (
                <span className="ml-2 text-xs font-normal text-slate-500">
                  ({attemptHistory.totalAttempts} attempts in total)
                </span>
              ) : null}
            </span>
          </div>
        )}

        {/* Every attempt of this assessment, with the score recorded for it. */}
        {attemptHistory?.attempts?.length > 1 && (
          <div className="w-full max-w-3xl rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
            <h3 className="text-sm font-semibold text-slate-800 mb-3">Attempt history</h3>
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead>
                  <tr className="border-b border-slate-200 text-left">
                    <th className="py-2 pr-3 text-xs font-semibold uppercase tracking-wide text-slate-500">Attempt</th>
                    <th className="py-2 pr-3 text-xs font-semibold uppercase tracking-wide text-slate-500">Status</th>
                    <th className="py-2 pr-3 text-xs font-semibold uppercase tracking-wide text-slate-500">Score</th>
                    <th className="py-2 pr-3 text-xs font-semibold uppercase tracking-wide text-slate-500">Verdict</th>
                    <th className="py-2 text-xs font-semibold uppercase tracking-wide text-slate-500">Completed</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {attemptHistory.attempts.map((a) => (
                    <tr key={a.attemptId}>
                      <td className="py-2 pr-3 text-slate-800">
                        #{a.attemptNumber}
                        {a.attemptCycle > 1 ? ` (cycle ${a.attemptCycle})` : ''}
                      </td>
                      <td className="py-2 pr-3 text-slate-600">{a.status}</td>
                      <td className="py-2 pr-3 text-slate-800">
                        {a.percentage != null ? `${a.percentage.toFixed(1)}%` : '—'}
                        {a.maxScore ? ` (${a.totalScore}/${a.maxScore})` : ''}
                      </td>
                      <td className="py-2 pr-3">
                        <span
                          className={cn(
                            'inline-block rounded-md px-2 py-0.5 text-[10px] font-bold',
                            a.finalStatus === 'CLEARED'
                              ? 'bg-emerald-100 text-emerald-700'
                              : a.finalStatus === 'NOT_CLEARED'
                                ? 'bg-rose-100 text-rose-700'
                                : a.finalStatus === 'PENDING'
                                  ? 'bg-amber-100 text-amber-700'
                                  : 'bg-slate-100 text-slate-600',
                          )}
                        >
                          {a.finalStatus || (a.status === 'TERMINATED' ? 'TERMINATED' : '—')}
                        </span>
                      </td>
                      <td className="py-2 text-slate-500">
                        {a.completedAt
                          ? new Date(a.completedAt).toLocaleString('en-US', {
                              month: 'short',
                              day: 'numeric',
                              hour: '2-digit',
                              minute: '2-digit',
                            })
                          : '—'}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {/* 4. END ASSESSMENT BUTTON */}
        <div>
          <button
            type="button"
            onClick={handleEndAssessment}
            disabled={isEnding || submitQueryMutation.isPending}
            className="w-full py-3.5 px-6 rounded-2xl font-bold text-sm sm:text-base text-white shadow-lg bg-linear-to-r from-indigo-600 to-violet-600 hover:from-indigo-700 hover:to-violet-700 shadow-indigo-600/25 active:scale-[0.99] flex items-center justify-center gap-2.5 transition-all duration-200 cursor-pointer group disabled:opacity-60"
          >
            {isEnding || submitQueryMutation.isPending ? (
              <>
                <div className="w-4 h-4 border-2 border-white/30 border-t-white rounded-full animate-spin" />
                <span>Submitting Query & Ending Assessment...</span>
              </>
            ) : (
              <>
                <span>End Assessment</span>
                <ArrowRight className="h-4 w-4 group-hover:translate-x-1.5 transition-transform duration-200" />
              </>
            )}
          </button>
        </div>

      </div>

      <PostTestCodeReviewModal
        isOpen={isReviewModalOpen}
        onClose={() => setIsReviewModalOpen(false)}
        assessmentId={assessmentId || null}
        assessmentTitle={status.assessmentTitle || 'Assessment'}
        resultId={status?.resultId ? Number(status.resultId) : null}
        percentage={status?.percentage}
        onSuccess={() => queryClient.invalidateQueries({ queryKey: ['result-status', assessmentId, user?.userId] })}
      />
    </div>
  );
}
