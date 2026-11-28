import React, { useState, useRef, useEffect } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Send, User, CheckCircle2, Clock, MessageSquare, Code2, AlertCircle,
  Sparkles, RefreshCw, ChevronDown, ChevronUp, CornerDownRight, Check,
  Trophy, BookOpen, Layers
} from 'lucide-react';
import CodeSnippetViewer from './CodeSnippetViewer';
import CodeReviewStatusBadge from './CodeReviewStatusBadge';
import { sendReviewMessage, updateReviewStatus } from '../../features/codereview/codeReviewService';
import toast from 'react-hot-toast';

export default function CodeReviewThread({
  review,
  currentUserRole = 'STUDENT',
  onStatusChange,
  onNewMessage,
  onOpenStudentDetails,
}) {
  const queryClient = useQueryClient();
  const messagesEndRef = useRef(null);

  const [replyText, setReplyText] = useState('');
  const [showCodeInput, setShowCodeInput] = useState(false);
  const [replyCode, setReplyCode] = useState('');

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [review?.messages?.length]);

  const messageMutation = useMutation({
    mutationFn: ({ reviewId, payload }) => sendReviewMessage(reviewId, payload),
    onSuccess: (savedMsg) => {
      setReplyText('');
      setReplyCode('');
      setShowCodeInput(false);
      queryClient.invalidateQueries({ queryKey: ['code-review', review.id] });
      queryClient.invalidateQueries({ queryKey: ['student-code-reviews'] });
      queryClient.invalidateQueries({ queryKey: ['instructor-code-reviews'] });
      toast.success('Reply sent!');
      if (onNewMessage) onNewMessage(savedMsg);
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to send reply');
    },
  });

  const statusMutation = useMutation({
    mutationFn: ({ reviewId, status }) => updateReviewStatus(reviewId, status),
    onSuccess: (updatedReview) => {
      queryClient.invalidateQueries({ queryKey: ['code-review', review.id] });
      queryClient.invalidateQueries({ queryKey: ['student-code-reviews'] });
      queryClient.invalidateQueries({ queryKey: ['instructor-code-reviews'] });
      toast.success(`Status updated to ${updatedReview.status}`);
      if (onStatusChange) onStatusChange(updatedReview);
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to update status');
    },
  });

  const handleSendReply = (e) => {
    if (e) e.preventDefault();
    if (!replyText.trim()) {
      toast.error('Please enter a message');
      return;
    }

    messageMutation.mutate({
      reviewId: review.id,
      payload: {
        message: replyText.trim(),
        codeSnippet: showCodeInput && replyCode.trim() ? replyCode.trim() : null,
      },
    });
  };

  const handleKeyDown = (e) => {
    if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') {
      handleSendReply();
    }
  };

  const handleToggleStatus = (targetStatus) => {
    statusMutation.mutate({ reviewId: review.id, status: targetStatus });
  };

  const formatDate = (dateString) => {
    if (!dateString) return '';
    try {
      const d = new Date(dateString);
      return d.toLocaleDateString(undefined, {
        month: 'short',
        day: 'numeric',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      });
    } catch {
      return dateString;
    }
  };

  if (!review) return null;

  return (
    <div className="bg-white rounded-2xl border border-slate-200/80 shadow-sm flex flex-col h-full overflow-hidden">
      {/* Thread Header */}
      <div className="p-5 border-b border-slate-100 bg-gradient-to-r from-slate-50/80 via-white to-indigo-50/30">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="space-y-1">
            <div className="flex flex-wrap items-center gap-2">
              <CodeReviewStatusBadge status={review.status} />
              {review.assessmentTitle && (
                <span className="px-2.5 py-0.5 rounded-full text-xs font-semibold bg-indigo-50 text-indigo-700 border border-indigo-200 flex items-center gap-1">
                  <Sparkles className="w-3 h-3" />
                  {review.assessmentTitle}
                </span>
              )}
              {review.courseTitle && (
                <span className="px-2.5 py-0.5 rounded-full text-xs font-medium bg-slate-100 text-slate-700 border border-slate-200">
                  {review.courseTitle}
                </span>
              )}
              <span className="px-2 py-0.5 rounded bg-slate-800 text-slate-200 text-xs font-mono uppercase font-bold">
                {review.language}
              </span>
            </div>
            <h1 className="text-xl font-bold text-slate-900 tracking-tight">{review.title}</h1>
            <div className="flex flex-wrap items-center gap-3 text-xs text-slate-500 pt-1">
              <button
                type="button"
                onClick={onOpenStudentDetails}
                className="inline-flex items-center gap-1.5 font-bold text-indigo-600 hover:text-indigo-800 hover:underline cursor-pointer transition-colors bg-indigo-50/70 hover:bg-indigo-100/70 px-2.5 py-1 rounded-lg border border-indigo-200/80 shadow-2xs"
                title="Click to view complete student details and actual test assessment answers"
              >
                <User className="w-3.5 h-3.5 text-indigo-600" />
                <span>{review.studentName || review.studentEmail}</span>
                <span className="text-[10px] font-semibold text-indigo-500 bg-white px-1.5 py-0.2 rounded border border-indigo-200">
                  View Profile & Test Answers
                </span>
              </button>
              <span>•</span>
              <span className="flex items-center gap-1">
                <Clock className="w-3.5 h-3.5 text-slate-400" />
                Submitted {formatDate(review.createdAt)}
              </span>
              {review.instructorName && (
                <>
                  <span>•</span>
                  <span className="text-indigo-600 font-medium">
                    Instructor: {review.instructorName}
                  </span>
                </>
              )}
            </div>
          </div>

          {/* Quick Status Actions */}
          <div className="flex items-center gap-2 self-start sm:self-center">
            {review.status !== 'RESOLVED' ? (
              <button
                type="button"
                onClick={() => handleToggleStatus('RESOLVED')}
                disabled={statusMutation.isPending}
                className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-xl text-xs font-semibold text-emerald-700 bg-emerald-50 hover:bg-emerald-100 border border-emerald-200 transition-colors active:scale-95 disabled:opacity-50 cursor-pointer"
              >
                <CheckCircle2 className="w-3.5 h-3.5 text-emerald-600" />
                Mark Resolved
              </button>
            ) : (
              <button
                type="button"
                onClick={() => handleToggleStatus('OPEN')}
                disabled={statusMutation.isPending}
                className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-xl text-xs font-semibold text-slate-700 bg-slate-100 hover:bg-slate-200 border border-slate-200 transition-colors active:scale-95 disabled:opacity-50 cursor-pointer"
              >
                <RefreshCw className="w-3.5 h-3.5 text-slate-500" />
                Reopen Query
              </button>
            )}
          </div>
        </div>
      </div>

      {/* Main Conversation Scrollable Area */}
      <div className="flex-1 overflow-y-auto p-5 sm:p-6 space-y-6 bg-slate-50/40">
        
        {/* Test Performance & History Card (if from assessment) */}
        {review.testPercentage != null && (
          <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm p-4 flex flex-wrap items-center justify-between gap-4">
            <div className="flex items-center gap-3">
              <div className="w-10 h-10 rounded-xl bg-amber-50 border border-amber-200 flex items-center justify-center text-amber-600">
                <Trophy className="w-5 h-5" />
              </div>
              <div>
                <p className="text-xs text-slate-500 font-semibold uppercase tracking-wider">Test Performance History</p>
                <p className="text-sm font-bold text-slate-900">
                  {review.assessmentTitle || 'Completed Assessment'}
                </p>
              </div>
            </div>

            <div className="flex items-center gap-3 text-xs">
              <div className="text-right">
                <span className="font-extrabold text-base text-slate-900">
                  {Math.round(review.testPercentage)}%
                </span>
                {review.testScore != null && (
                  <span className="text-slate-400 text-[11px] block">
                    Score: {review.testScore}/{review.testMaxScore || 100}
                  </span>
                )}
              </div>
              <span
                className={`px-2.5 py-1 rounded-lg font-bold text-xs ${
                  review.testPassed
                    ? 'bg-emerald-100 text-emerald-800 border border-emerald-200'
                    : 'bg-rose-100 text-rose-800 border border-rose-200'
                }`}
              >
                {review.testPassed ? 'Passed' : 'Not Cleared'}
              </span>
            </div>
          </div>
        )}

        {/* Initial Question & Reason Card */}
        <div className="bg-white rounded-2xl border border-indigo-100 shadow-sm p-5 space-y-4">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-indigo-700">
              <MessageSquare className="w-4 h-4 text-indigo-600" />
              Student Query & Submitted Code
            </div>
            {review.questionNumber != null && (
              <span className="px-2.5 py-0.5 rounded-full text-xs font-bold bg-indigo-50 text-indigo-700 border border-indigo-200">
                Question {review.questionNumber}{review.questionTitle ? `: ${review.questionTitle}` : ''}
              </span>
            )}
          </div>

          <p className="text-sm text-slate-800 leading-relaxed whitespace-pre-wrap bg-indigo-50/40 p-3.5 rounded-xl border border-indigo-100/60 font-medium">
            {review.reason}
          </p>

          {/* Test Submissions or Code Snippet */}
          {review.testSubmissions && review.testSubmissions.length > 0 ? (
            <div className="space-y-3 pt-2">
              <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-slate-700">
                <Layers className="w-4 h-4 text-indigo-600" />
                Submitted Test Solutions ({review.testSubmissions.length})
              </div>

              {review.testSubmissions.map((sub, idx) => (
                <div key={sub.submissionId || idx} className="space-y-1.5">
                  <div className="flex items-center justify-between text-xs px-1">
                    <span className="font-semibold text-slate-700">
                      {sub.questionTitle}
                    </span>
                    <span className="text-slate-500 font-mono text-[11px]">
                      Passed: {sub.totalPassed || 0}/{sub.totalTestCases || 0} tests
                    </span>
                  </div>
                  <CodeSnippetViewer
                    code={sub.sourceCode}
                    language={sub.language || review.language || 'java'}
                    title={sub.questionTitle}
                    maxHeight="max-h-60"
                    collapsible={true}
                    defaultExpanded={idx === 0}
                  />
                </div>
              ))}
            </div>
          ) : (
            <div className="pt-2">
              <CodeSnippetViewer
                code={review.codeSnippet}
                language={review.language || 'java'}
                title="Submitted Code for Review"
                maxHeight="max-h-80"
                collapsible={true}
                defaultExpanded={true}
              />
            </div>
          )}
        </div>

        {/* Message Thread Separator */}
        <div className="relative flex py-2 items-center">
          <div className="flex-grow border-t border-slate-200"></div>
          <span className="flex-shrink mx-4 text-xs font-semibold uppercase tracking-wider text-slate-400">
            Discussion & Replies ({review.messages?.length || 0})
          </span>
          <div className="flex-grow border-t border-slate-200"></div>
        </div>

        {/* Chronological Messages List */}
        {(!review.messages || review.messages.length === 0) ? (
          <div className="text-center py-6 text-slate-400 bg-white/60 rounded-xl border border-dashed border-slate-200">
            <MessageSquare className="w-8 h-8 mx-auto mb-2 text-slate-300" />
            <p className="text-xs font-medium">No replies in this thread yet.</p>
            <p className="text-[11px] text-slate-400 mt-0.5">
              {currentUserRole === 'INSTRUCTOR' || currentUserRole === 'ADMIN'
                ? 'Reply with your explanation and guidance for the student.'
                : 'Your instructor will reply soon with a detailed explanation.'}
            </p>
          </div>
        ) : (
          <div className="space-y-4">
            {review.messages.map((msg) => {
              const isInstructor = msg.senderRole === 'INSTRUCTOR' || msg.senderRole === 'ADMIN';

              return (
                <div
                  key={msg.id}
                  className={`flex gap-3 sm:gap-4 ${
                    isInstructor
                      ? 'bg-emerald-50/40 border border-emerald-100 rounded-2xl p-4 sm:p-5'
                      : 'bg-white border border-slate-200/90 rounded-2xl p-4 sm:p-5'
                  }`}
                >
                  {/* Sender Avatar */}
                  <div
                    className={`w-9 h-9 rounded-xl flex-shrink-0 flex items-center justify-center font-bold text-xs shadow-xs ${
                      isInstructor
                        ? 'bg-emerald-600 text-white shadow-emerald-200'
                        : 'bg-indigo-600 text-white shadow-indigo-200'
                    }`}
                  >
                    {msg.senderName ? msg.senderName.charAt(0).toUpperCase() : 'U'}
                  </div>

                  {/* Message Content */}
                  <div className="flex-1 min-w-0 space-y-2">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex items-center gap-2">
                        <span className="text-xs font-bold text-slate-900">{msg.senderName}</span>
                        {isInstructor ? (
                          <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] font-bold bg-emerald-100 text-emerald-800 border border-emerald-200">
                            <Sparkles className="w-2.5 h-2.5" /> Instructor
                          </span>
                        ) : (
                          <span className="px-2 py-0.5 rounded-full text-[10px] font-bold bg-slate-100 text-slate-700 border border-slate-200">
                            Student
                          </span>
                        )}
                      </div>
                      <span className="text-[11px] text-slate-400">
                        {formatDate(msg.createdAt)}
                      </span>
                    </div>

                    <p className="text-sm text-slate-800 leading-relaxed whitespace-pre-wrap">
                      {msg.message}
                    </p>

                    {/* Attached Code Snippet in reply if present */}
                    {msg.codeSnippet && (
                      <div className="pt-2">
                        <CodeSnippetViewer
                          code={msg.codeSnippet}
                          language={review.language || 'java'}
                          title="Suggested Solution / Snippet"
                          maxHeight="max-h-64"
                          collapsible={true}
                          defaultExpanded={true}
                        />
                      </div>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )}

        <div ref={messagesEndRef} />
      </div>

      {/* Reply Composer - Only available for Instructors / Admins when ELIGIBLE */}
      {(currentUserRole === 'INSTRUCTOR' || currentUserRole === 'ADMIN') ? (
        review.isEligible === false ? (
          <div className="p-4 sm:p-5 border-t border-slate-200/80 bg-slate-50 flex items-start gap-3">
            <AlertCircle className="w-5 h-5 text-amber-600 shrink-0 mt-0.5" />
            <div>
              <h4 className="text-xs font-bold uppercase tracking-wider text-slate-800">
                Code Review Ineligible
              </h4>
              <p className="text-xs text-slate-600 mt-1">
                {review.eligibilityFeedback || "This submission does not meet the configured score eligibility criteria for code review."}
              </p>
            </div>
          </div>
        ) : (
        <div className="p-4 sm:p-5 border-t border-slate-200/80 bg-white space-y-3">
          <div className="flex items-center justify-between">
            <div>
              <h4 className="text-xs font-bold uppercase tracking-wider text-slate-800 flex items-center gap-1.5">
                <Sparkles className="w-3.5 h-3.5 text-indigo-600" />
                Reply with Reason or Explanation
              </h4>
              <p className="text-[11px] text-slate-500 mt-0.5">
                Only the instructor can reply. Your explanation will be displayed in the student's portal under Code Review.
              </p>
            </div>
          </div>
          <form onSubmit={handleSendReply} className="space-y-3">
            <div className="relative rounded-xl border border-slate-300 focus-within:border-indigo-500 focus-within:ring-2 focus-within:ring-indigo-500/20 transition-all bg-white overflow-hidden">
              <textarea
                rows={3}
                placeholder="Write your reason, explanation, or guidance for the student's query... (Ctrl+Enter to send)"
                value={replyText}
                onChange={(e) => setReplyText(e.target.value)}
                onKeyDown={handleKeyDown}
                className="w-full p-3.5 text-sm text-slate-800 placeholder:text-slate-400 focus:outline-none resize-y"
              />

              {/* Optional Code Snippet inside reply */}
              {showCodeInput && (
                <div className="border-t border-slate-200 bg-slate-900 p-3">
                  <div className="flex items-center justify-between text-xs text-slate-400 font-mono mb-2">
                    <span className="flex items-center gap-1.5 text-indigo-300">
                      <Code2 className="w-3.5 h-3.5" /> Include Instructor Solution Snippet
                    </span>
                    <button
                      type="button"
                      onClick={() => setShowCodeInput(false)}
                      className="text-slate-400 hover:text-slate-200 text-xs cursor-pointer"
                    >
                      Remove Code
                    </button>
                  </div>
                  <textarea
                    rows={6}
                    placeholder={`// Paste suggested ${review.language || 'java'} solution code here...`}
                    value={replyCode}
                    onChange={(e) => setReplyCode(e.target.value)}
                    className="w-full font-mono text-xs text-slate-100 bg-transparent placeholder:text-slate-600 focus:outline-none resize-y"
                    spellCheck={false}
                  />
                </div>
              )}

              {/* Composer Toolbar */}
              <div className="flex items-center justify-between px-3 py-2 bg-slate-50 border-t border-slate-100 text-xs text-slate-500">
                <button
                  type="button"
                  onClick={() => setShowCodeInput(!showCodeInput)}
                  className={`flex items-center gap-1.5 px-2.5 py-1 rounded-lg text-xs font-medium transition-colors cursor-pointer ${
                    showCodeInput
                      ? 'bg-indigo-100 text-indigo-700 font-semibold'
                      : 'hover:bg-slate-200/70 text-slate-600'
                  }`}
                >
                  <Code2 className="w-3.5 h-3.5" />
                  {showCodeInput ? 'Solution Code Attached' : 'Attach Solution Code'}
                </button>

                <span className="hidden sm:inline text-[11px] text-slate-400">
                  Press <kbd className="px-1.5 py-0.5 rounded bg-slate-200 text-slate-700 font-mono text-[10px]">Ctrl+Enter</kbd> to send
                </span>
              </div>
            </div>

            {/* Send Button */}
            <div className="flex items-center justify-end gap-3">
              <button
                type="submit"
                disabled={messageMutation.isPending || !replyText.trim()}
                className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl text-sm font-semibold text-white bg-indigo-600 hover:bg-indigo-700 shadow-md shadow-indigo-200 transition-all disabled:opacity-50 active:scale-95 cursor-pointer"
              >
                {messageMutation.isPending ? (
                  <>
                    <div className="w-4 h-4 border-2 border-white/30 border-t-white rounded-full animate-spin" />
                    Sending Explanation...
                  </>
                ) : (
                  <>
                    <Send className="w-4 h-4" />
                    Send Reason & Explanation
                  </>
                )}
              </button>
            </div>
          </form>
        </div>
        )
      ) : null}
    </div>
  );
}
