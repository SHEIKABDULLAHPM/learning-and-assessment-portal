import React, { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import {
  MessageSquareCode, HelpCircle, Send, CheckCircle2, ArrowRight,
  Sparkles, X, Trophy, Code2, MessageSquare
} from 'lucide-react';
import { createCodeReview } from '../../features/codereview/codeReviewService';
import toast from 'react-hot-toast';

export default function PostTestCodeReviewModal({
  isOpen,
  onClose,
  assessmentId,
  assessmentTitle = 'Assessment',
  resultId,
  percentage,
  score,
  maxScore,
  onSuccess,
}) {
  const queryClient = useQueryClient();
  const navigate = useNavigate();

  // 'PROMPT' | 'FORM' | 'SUCCESS'
  const [step, setStep] = useState('PROMPT');
  const [queryText, setQueryText] = useState('');
  const [submittedReview, setSubmittedReview] = useState(null);

  const reviewMutation = useMutation({
    mutationFn: (reason) =>
      createCodeReview({
        assessmentId: assessmentId ? Number(assessmentId) : null,
        resultId: resultId ? Number(resultId) : null,
        title: `Test Review: ${assessmentTitle}`,
        reason: reason.trim(),
      }),
    onSuccess: (newReview) => {
      queryClient.invalidateQueries({ queryKey: ['student-code-reviews'] });
      queryClient.invalidateQueries({ queryKey: ['result-status'] });
      setSubmittedReview(newReview);
      setStep('SUCCESS');
      toast.success('Code review query submitted to instructor!');
      if (onSuccess) onSuccess(newReview);
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to submit code review request');
    },
  });

  const handlePromptYes = () => {
    setStep('FORM');
  };

  const handlePromptNo = () => {
    onClose();
  };

  const handleSubmitQuery = (e) => {
    e.preventDefault();
    if (!queryText.trim()) {
      toast.error('Please enter your feedback or question for the instructor');
      return;
    }
    reviewMutation.mutate(queryText);
  };

  const handleGoToReviews = () => {
    onClose();
    if (submittedReview?.id) {
      navigate(`/student/code-reviews/${submittedReview.id}`);
    } else {
      navigate('/student/code-reviews');
    }
  };

  if (!isOpen) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/60 backdrop-blur-sm animate-in fade-in duration-200">
      <div
        className="bg-white rounded-3xl shadow-2xl border border-slate-200 w-full max-w-lg overflow-hidden animate-in zoom-in-95 duration-200"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Step 1: Yes / No Prompt */}
        {step === 'PROMPT' && (
          <div className="p-6 sm:p-8 text-center space-y-6">
            <div className="w-16 h-16 rounded-2xl bg-indigo-50 border border-indigo-100 flex items-center justify-center mx-auto text-indigo-600 shadow-md shadow-indigo-100">
              <MessageSquareCode className="w-8 h-8" />
            </div>

            <div className="space-y-2">
              <span className="inline-flex items-center gap-1 text-[11px] font-bold text-indigo-600 bg-indigo-50 px-2.5 py-0.5 rounded-full border border-indigo-100 uppercase tracking-wider">
                <Sparkles className="w-3 h-3" /> Test Completed
              </span>
              <h3 className="text-xl font-extrabold text-slate-900 tracking-tight">
                Would you like a Code Review?
              </h3>
              <p className="text-xs sm:text-sm text-slate-600 max-w-sm mx-auto leading-relaxed">
                Do you want to send your submitted code and a query to your instructor for expert feedback and guidance on this test?
              </p>
            </div>

            {/* Test quick summary pill */}
            <div className="p-3 bg-slate-50 rounded-2xl border border-slate-200/80 flex items-center justify-between text-xs">
              <span className="font-semibold text-slate-700 truncate max-w-[220px]">
                {assessmentTitle}
              </span>
              <span className="font-bold text-indigo-600 bg-indigo-50 px-2 py-0.5 rounded-lg">
                Score: {percentage != null ? `${Math.round(percentage)}%` : 'Completed'}
              </span>
            </div>

            {/* Yes / No Buttons */}
            <div className="grid grid-cols-2 gap-3 pt-2">
              <button
                type="button"
                onClick={handlePromptNo}
                className="py-3 px-4 rounded-xl text-sm font-bold text-slate-600 bg-slate-100 hover:bg-slate-200/80 transition-all cursor-pointer"
              >
                No, Thanks
              </button>

              <button
                type="button"
                onClick={handlePromptYes}
                className="py-3 px-4 rounded-xl text-sm font-bold text-white bg-indigo-600 hover:bg-indigo-700 shadow-lg shadow-indigo-200 transition-all active:scale-[0.98] cursor-pointer"
              >
                Yes, Request Review
              </button>
            </div>
          </div>
        )}

        {/* Step 2: Query / Feedback Form */}
        {step === 'FORM' && (
          <form onSubmit={handleSubmitQuery} className="p-6 sm:p-8 space-y-5">
            <div className="flex items-center justify-between border-b border-slate-100 pb-4">
              <div className="flex items-center gap-3">
                <div className="w-10 h-10 rounded-xl bg-indigo-600 text-white flex items-center justify-center">
                  <Code2 className="w-5 h-5" />
                </div>
                <div>
                  <h4 className="text-base font-bold text-slate-900">
                    Submit Code Review Query
                  </h4>
                  <p className="text-[11px] text-slate-500">
                    {assessmentTitle}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={onClose}
                className="text-slate-400 hover:text-slate-600 p-1 rounded-lg"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="space-y-1.5">
              <label className="block text-xs font-bold uppercase tracking-wider text-slate-700">
                Your Question / Feedback for Instructor <span className="text-rose-500">*</span>
              </label>
              <textarea
                rows={4}
                required
                autoFocus
                placeholder="Ask about your code approach, test cases you couldn't pass, time complexity doubts, or specific logic questions..."
                value={queryText}
                onChange={(e) => setQueryText(e.target.value)}
                className="w-full p-3.5 rounded-xl border border-slate-300 text-sm text-slate-800 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-indigo-500 bg-slate-50/50"
              />
              <p className="text-[11px] text-slate-400 flex items-center gap-1">
                <Sparkles className="w-3 h-3 text-indigo-500" />
                Your test score and all submitted code will automatically be attached for the instructor.
              </p>
            </div>

            <div className="flex items-center justify-end gap-3 pt-2">
              <button
                type="button"
                onClick={() => setStep('PROMPT')}
                disabled={reviewMutation.isPending}
                className="px-4 py-2.5 rounded-xl text-xs font-bold text-slate-600 hover:bg-slate-100 transition-colors"
              >
                Back
              </button>
              <button
                type="submit"
                disabled={reviewMutation.isPending || !queryText.trim()}
                className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-700 shadow-md shadow-indigo-200 transition-all disabled:opacity-50 cursor-pointer"
              >
                {reviewMutation.isPending ? (
                  <>
                    <div className="w-3.5 h-3.5 border-2 border-white/30 border-t-white rounded-full animate-spin" />
                    Submitting...
                  </>
                ) : (
                  <>
                    <Send className="w-3.5 h-3.5" />
                    Submit to Instructor
                  </>
                )}
              </button>
            </div>
          </form>
        )}

        {/* Step 3: Success Screen */}
        {step === 'SUCCESS' && (
          <div className="p-6 sm:p-8 text-center space-y-6">
            <div className="w-16 h-16 rounded-2xl bg-emerald-50 border border-emerald-100 flex items-center justify-center mx-auto text-emerald-600 shadow-md shadow-emerald-100">
              <CheckCircle2 className="w-8 h-8" />
            </div>

            <div className="space-y-2">
              <h3 className="text-xl font-extrabold text-slate-900 tracking-tight">
                Review Request Sent!
              </h3>
              <p className="text-xs sm:text-sm text-slate-600 max-w-sm mx-auto leading-relaxed">
                Your code query has been submitted to your instructor. You can view the response and continue the conversation in your Code Review section.
              </p>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-2">
              <button
                type="button"
                onClick={onClose}
                className="py-3 px-4 rounded-xl text-xs font-bold text-slate-700 bg-slate-100 hover:bg-slate-200 transition-all cursor-pointer"
              >
                View Assessment Result
              </button>
              <button
                type="button"
                onClick={handleGoToReviews}
                className="py-3 px-4 rounded-xl text-xs font-bold text-white bg-indigo-600 hover:bg-indigo-700 shadow-md shadow-indigo-200 flex items-center justify-center gap-1.5 transition-all cursor-pointer"
              >
                <span>Go to Code Review</span>
                <ArrowRight className="w-3.5 h-3.5" />
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
