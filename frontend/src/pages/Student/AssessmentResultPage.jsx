import { useEffect, useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Trophy, CheckCircle2, XCircle, Hourglass, HelpCircle,
  MessageSquare, ArrowRight, Sparkles, Send, MessageSquareCode,
  Code2, Check, Layers, ChevronRight
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { getStudentResultStatus } from '../../features/assessment/assessmentService';
import { createCodeReview } from '../../features/codereview/codeReviewService';
import { releaseAllMediaStreams } from '../../features/proctoring/mediaSessionManager';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import CodeSnippetViewer from '../../components/codereview/CodeSnippetViewer';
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

  const { data: status, isLoading } = useQuery({
    queryKey: ['result-status', assessmentId, user?.userId],
    queryFn: () => getStudentResultStatus(assessmentId, user?.userId),
    enabled: !!assessmentId && !!user?.userId,
    retry: false,
  });

  const attendedQuestions = status?.attendedQuestions || [];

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
        assessmentId: assessmentId ? Number(assessmentId) : null,
        resultId: status?.resultId ? Number(status.resultId) : null,
        courseId: status?.courseId ? Number(status.courseId) : null,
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
  const isEligible = Boolean(status.codeReviewCriteriaMet);
  const activeQuestion = attendedQuestions.find((q) => q.questionId === selectedQuestionId) || attendedQuestions[0];
  const isCurrentQSubmitted = activeQuestion && submittedQuestions.has(activeQuestion.questionId);

  // Resolved feedback message
  const feedbackMessage =
    status.instructorFeedback ||
    status.verdictReason ||
    (finalStatus === 'PENDING'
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

        {/* 1. SCORE */}
        <div className="mb-5 p-4 rounded-2xl bg-slate-50/90 border border-slate-200/80 flex items-center justify-between gap-4">
          <div className="flex items-center gap-2.5 text-slate-500 text-xs font-bold uppercase tracking-wider shrink-0">
            <Trophy className="h-4 w-4 text-indigo-600 shrink-0" />
            <span>Score</span>
          </div>
          <div className="text-right">
            <p className="text-2xl font-black text-slate-900 leading-tight">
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
                          <span className="text-[10px] text-slate-500 truncate max-w-[130px]">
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

        {/* 4. END ASSESSMENT BUTTON */}
        <div>
          <button
            type="button"
            onClick={handleEndAssessment}
            disabled={isEnding || submitQueryMutation.isPending}
            className="w-full py-3.5 px-6 rounded-2xl font-bold text-sm sm:text-base text-white shadow-lg bg-gradient-to-r from-indigo-600 to-violet-600 hover:from-indigo-700 hover:to-violet-700 shadow-indigo-600/25 active:scale-[0.99] flex items-center justify-center gap-2.5 transition-all duration-200 cursor-pointer group disabled:opacity-60"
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
    </div>
  );
}
