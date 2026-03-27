<<<<<<< Updated upstream
import { useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Trophy, CheckCircle2, XCircle, Code2, MessageSquare,
  ArrowLeft, Star, Send, Clock
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import {
  getAssessmentResult, requestCodeReview, DIFFICULTY_BADGE
} from '../../features/assessment/assessmentService';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import toast from 'react-hot-toast';

export default function AssessmentResultPage() {
  const { assessmentId } = useParams();
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const [comment, setComment] = useState('');

  const { data: result, isLoading, isError } = useQuery({
    queryKey: ['assessment-result', assessmentId, user?.userId],
    queryFn: () => getAssessmentResult(assessmentId, user?.userId),
    enabled: !!assessmentId && !!user?.userId,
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
    return <LoadingSpinner message="Loading results..." className="h-screen" />;
  }

  if (isError || !result) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-gray-50">
        <div className="text-center">
          <XCircle className="h-16 w-16 text-red-400 mx-auto mb-4" />
          <h2 className="text-xl font-bold text-gray-900 mb-2">Result Not Found</h2>
          <p className="text-gray-500 mb-6">You may not have completed this assessment yet.</p>
          <Link
            to="/student/assessments"
            className="text-green-600 hover:text-green-700 font-medium"
          >
            ← Back to Assessments
          </Link>
        </div>
      </div>
    );
  }

  const scoreColor =
    result.percentage >= 90 ? 'text-green-500' :
    result.percentage >= 70 ? 'text-blue-500' :
    result.percentage >= 50 ? 'text-yellow-500' :
    'text-red-500';

  const scoreRingColor =
    result.percentage >= 90 ? 'border-green-500' :
    result.percentage >= 70 ? 'border-blue-500' :
    result.percentage >= 50 ? 'border-yellow-500' :
    'border-red-500';

  return (
    <div className="min-h-screen bg-gray-50">
      {/* Header */}
      <div className="bg-white border-b border-gray-200">
        <div className="max-w-4xl mx-auto px-4 py-6">
          <Link
            to="/student/assessments"
            className="inline-flex items-center text-sm text-gray-500 hover:text-gray-900 mb-4"
          >
            <ArrowLeft className="h-4 w-4 mr-1" /> Back to Assessments
          </Link>
          <h1 className="text-2xl font-bold text-gray-900">{result.assessmentTitle}</h1>
          <p className="text-sm text-gray-500 mt-1">Assessment Results</p>
        </div>
      </div>

      <div className="max-w-4xl mx-auto px-4 py-8 space-y-8">
        {/* Score Card */}
        <div className="bg-white rounded-2xl shadow-sm border border-gray-200 overflow-hidden">
          <div className="p-8 flex flex-col md:flex-row items-center gap-8">
            {/* Score Circle */}
            <div className="shrink-0">
              <div className={`w-36 h-36 rounded-full border-8 ${scoreRingColor} flex items-center justify-center`}>
                <div className="text-center">
                  <p className={`text-3xl font-bold ${scoreColor}`}>
                    {result.percentage?.toFixed(0)}%
                  </p>
                  <p className="text-xs text-gray-500 mt-1">Score</p>
                </div>
              </div>
            </div>

            {/* Score Details */}
            <div className="flex-1 grid grid-cols-2 md:grid-cols-3 gap-6">
              <div>
                <p className="text-xs text-gray-500 uppercase tracking-wide">Total Score</p>
                <p className="text-2xl font-bold text-gray-900">
                  {result.totalScore?.toFixed(0)}/{result.maxScore?.toFixed(0)}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500 uppercase tracking-wide">Questions</p>
                <p className="text-2xl font-bold text-gray-900">
                  {result.questionDetails?.length || 0}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500 uppercase tracking-wide">Code Review</p>
                <p className={`text-lg font-bold ${result.codeReviewEligible ? 'text-green-600' : 'text-gray-400'}`}>
                  {result.codeReviewEligible ? '✓ Eligible' : 'Not Eligible'}
                </p>
              </div>
            </div>

            {/* Trophy */}
            {result.percentage >= 90 && (
              <div className="shrink-0 text-center">
                <Trophy className="h-16 w-16 text-yellow-400 mx-auto" />
                <p className="text-xs text-yellow-600 font-semibold mt-1">Excellent!</p>
              </div>
            )}
          </div>
        </div>

        {/* Question Details */}
        <div className="space-y-4">
          <h2 className="text-lg font-semibold text-gray-900 flex items-center gap-2">
            <Code2 className="h-5 w-5 text-gray-400" />
            Question Results
          </h2>
          {result.questionDetails?.map((q, idx) => {
            const diff = DIFFICULTY_BADGE[q.difficulty] || DIFFICULTY_BADGE.EASY;
            return (
              <div
                key={q.questionId}
                className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden"
              >
                <div className="p-5">
                  <div className="flex items-start justify-between mb-3">
                    <div className="flex items-center gap-3">
                      <span className="text-sm font-bold text-gray-400">Q{idx + 1}</span>
                      <h3 className="font-semibold text-gray-900">{q.questionTitle}</h3>
                      <span className={`px-2 py-0.5 text-xs font-semibold rounded-full border ${diff.bg} ${diff.color} ${diff.border}`}>
                        {diff.label}
                      </span>
                    </div>
                    <div className="flex items-center gap-2">
                      {q.status === 'PASSED' ? (
                        <CheckCircle2 className="h-5 w-5 text-green-500" />
                      ) : q.status === 'PARTIAL' ? (
                        <Clock className="h-5 w-5 text-yellow-500" />
                      ) : (
                        <XCircle className="h-5 w-5 text-red-500" />
                      )}
                      <span className={`text-sm font-bold ${
                        q.status === 'PASSED' ? 'text-green-600' :
                        q.status === 'PARTIAL' ? 'text-yellow-600' : 'text-red-600'
                      }`}>
                        {q.score?.toFixed(0)}%
                      </span>
                    </div>
                  </div>

                  <div className="flex items-center gap-4 text-sm text-gray-500 mb-3">
                    <span>Language: <strong className="text-gray-700">{q.language}</strong></span>
                    <span>
                      Test Cases: <strong className="text-gray-700">{q.totalPassed}/{q.totalTestCases}</strong>
                    </span>
                  </div>

                  {/* Code preview */}
                  <details className="group">
                    <summary className="text-sm text-blue-600 cursor-pointer hover:text-blue-700 font-medium">
                      View Submitted Code
                    </summary>
                    <pre className="mt-2 bg-gray-900 text-gray-200 rounded-lg p-4 text-xs font-mono overflow-x-auto max-h-64 overflow-y-auto">
                      {q.sourceCode}
                    </pre>
                  </details>
                </div>
              </div>
            );
          })}
        </div>

        {/* Code Review Section */}
        {result.codeReviewEligible && (
          <div className="bg-white rounded-2xl shadow-sm border border-gray-200 overflow-hidden">
            <div className="px-6 py-4 bg-green-50 border-b border-green-100 flex items-center gap-2">
              <Star className="h-5 w-5 text-green-600" />
              <h2 className="text-lg font-semibold text-green-900">Code Review</h2>
            </div>
            <div className="p-6">
              {result.reviewStatus === 'PENDING' && (
                <div>
                  <p className="text-sm text-gray-600 mb-4">
                    Congratulations on scoring 90% or above! You can request a code review from your instructor.
                  </p>
                  <textarea
                    value={comment}
                    onChange={(e) => setComment(e.target.value)}
                    placeholder="Add your code explanation or specific questions for the instructor..."
                    className="w-full border border-gray-300 rounded-lg p-3 text-sm focus:ring-2 focus:ring-green-500 focus:border-transparent resize-none h-24"
                  />
                  <button
                    onClick={() => reviewMutation.mutate()}
                    disabled={reviewMutation.isPending || !comment.trim()}
                    className="mt-3 inline-flex items-center gap-2 px-4 py-2 text-sm font-medium bg-green-600 hover:bg-green-700 text-white rounded-lg transition-colors disabled:opacity-50"
                  >
                    <Send className="h-4 w-4" />
                    {reviewMutation.isPending ? 'Submitting...' : 'Request Code Review'}
                  </button>
                </div>
              )}

              {result.reviewStatus === 'REVIEW_REQUESTED' && (
                <div className="flex items-center gap-3 text-amber-700 bg-amber-50 rounded-lg p-4">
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
                  <div className="flex items-center gap-2 text-green-700 mb-3">
                    <CheckCircle2 className="h-5 w-5" />
                    <p className="font-semibold">Instructor Feedback Received</p>
                  </div>
                  <div className="bg-gray-50 border border-gray-200 rounded-lg p-4 text-sm text-gray-700">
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
=======
import { useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Trophy, CheckCircle2, XCircle, Code2, MessageSquare,
  ArrowLeft, Star, Send, Clock
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import {
  getAssessmentResult, requestCodeReview, DIFFICULTY_BADGE
} from '../../features/assessment/assessmentService';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import toast from 'react-hot-toast';

export default function AssessmentResultPage() {
  const { assessmentId } = useParams();
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const [comment, setComment] = useState('');

  const { data: result, isLoading, isError } = useQuery({
    queryKey: ['assessment-result', assessmentId, user?.userId],
    queryFn: () => getAssessmentResult(assessmentId, user?.userId),
    enabled: !!assessmentId && !!user?.userId,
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
    return <LoadingSpinner message="Loading results..." className="h-screen" />;
  }

  if (isError || !result) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-gray-50">
        <div className="text-center">
          <XCircle className="h-16 w-16 text-red-400 mx-auto mb-4" />
          <h2 className="text-xl font-bold text-gray-900 mb-2">Result Not Found</h2>
          <p className="text-gray-500 mb-6">You may not have completed this assessment yet.</p>
          <Link
            to="/student/assessments"
            className="text-green-600 hover:text-green-700 font-medium"
          >
            ← Back to Assessments
          </Link>
        </div>
      </div>
    );
  }

  const scoreColor =
    result.percentage >= 90 ? 'text-green-500' :
    result.percentage >= 70 ? 'text-blue-500' :
    result.percentage >= 50 ? 'text-yellow-500' :
    'text-red-500';

  const scoreRingColor =
    result.percentage >= 90 ? 'border-green-500' :
    result.percentage >= 70 ? 'border-blue-500' :
    result.percentage >= 50 ? 'border-yellow-500' :
    'border-red-500';

  return (
    <div className="min-h-screen bg-gray-50">
      {/* Header */}
      <div className="bg-white border-b border-gray-200">
        <div className="max-w-4xl mx-auto px-4 py-6">
          <Link
            to="/student/assessments"
            className="inline-flex items-center text-sm text-gray-500 hover:text-gray-900 mb-4"
          >
            <ArrowLeft className="h-4 w-4 mr-1" /> Back to Assessments
          </Link>
          <h1 className="text-2xl font-bold text-gray-900">{result.assessmentTitle}</h1>
          <p className="text-sm text-gray-500 mt-1">Assessment Results</p>
        </div>
      </div>

      <div className="max-w-4xl mx-auto px-4 py-8 space-y-8">
        {/* Score Card */}
        <div className="bg-white rounded-2xl shadow-sm border border-gray-200 overflow-hidden">
          <div className="p-8 flex flex-col md:flex-row items-center gap-8">
            {/* Score Circle */}
            <div className="shrink-0">
              <div className={`w-36 h-36 rounded-full border-8 ${scoreRingColor} flex items-center justify-center`}>
                <div className="text-center">
                  <p className={`text-3xl font-bold ${scoreColor}`}>
                    {result.percentage?.toFixed(0)}%
                  </p>
                  <p className="text-xs text-gray-500 mt-1">Score</p>
                </div>
              </div>
            </div>

            {/* Score Details */}
            <div className="flex-1 grid grid-cols-2 md:grid-cols-3 gap-6">
              <div>
                <p className="text-xs text-gray-500 uppercase tracking-wide">Total Score</p>
                <p className="text-2xl font-bold text-gray-900">
                  {result.totalScore?.toFixed(0)}/{result.maxScore?.toFixed(0)}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500 uppercase tracking-wide">Questions</p>
                <p className="text-2xl font-bold text-gray-900">
                  {result.questionDetails?.length || 0}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500 uppercase tracking-wide">Code Review</p>
                <p className={`text-lg font-bold ${result.codeReviewEligible ? 'text-green-600' : 'text-gray-400'}`}>
                  {result.codeReviewEligible ? '✓ Eligible' : 'Not Eligible'}
                </p>
              </div>
            </div>

            {/* Trophy */}
            {result.percentage >= 90 && (
              <div className="shrink-0 text-center">
                <Trophy className="h-16 w-16 text-yellow-400 mx-auto" />
                <p className="text-xs text-yellow-600 font-semibold mt-1">Excellent!</p>
              </div>
            )}
          </div>
        </div>

        {/* Question Details */}
        <div className="space-y-4">
          <h2 className="text-lg font-semibold text-gray-900 flex items-center gap-2">
            <Code2 className="h-5 w-5 text-gray-400" />
            Question Results
          </h2>
          {result.questionDetails?.map((q, idx) => {
            const diff = DIFFICULTY_BADGE[q.difficulty] || DIFFICULTY_BADGE.EASY;
            return (
              <div
                key={q.questionId}
                className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden"
              >
                <div className="p-5">
                  <div className="flex items-start justify-between mb-3">
                    <div className="flex items-center gap-3">
                      <span className="text-sm font-bold text-gray-400">Q{idx + 1}</span>
                      <h3 className="font-semibold text-gray-900">{q.questionTitle}</h3>
                      <span className={`px-2 py-0.5 text-xs font-semibold rounded-full border ${diff.bg} ${diff.color} ${diff.border}`}>
                        {diff.label}
                      </span>
                    </div>
                    <div className="flex items-center gap-2">
                      {q.status === 'PASSED' ? (
                        <CheckCircle2 className="h-5 w-5 text-green-500" />
                      ) : q.status === 'PARTIAL' ? (
                        <Clock className="h-5 w-5 text-yellow-500" />
                      ) : (
                        <XCircle className="h-5 w-5 text-red-500" />
                      )}
                      <span className={`text-sm font-bold ${
                        q.status === 'PASSED' ? 'text-green-600' :
                        q.status === 'PARTIAL' ? 'text-yellow-600' : 'text-red-600'
                      }`}>
                        {q.score?.toFixed(0)}%
                      </span>
                    </div>
                  </div>

                  <div className="flex items-center gap-4 text-sm text-gray-500 mb-3">
                    <span>Language: <strong className="text-gray-700">{q.language}</strong></span>
                    <span>
                      Test Cases: <strong className="text-gray-700">{q.totalPassed}/{q.totalTestCases}</strong>
                    </span>
                  </div>

                  {/* Code preview */}
                  <details className="group">
                    <summary className="text-sm text-blue-600 cursor-pointer hover:text-blue-700 font-medium">
                      View Submitted Code
                    </summary>
                    <pre className="mt-2 bg-gray-900 text-gray-200 rounded-lg p-4 text-xs font-mono overflow-x-auto max-h-64 overflow-y-auto">
                      {q.sourceCode}
                    </pre>
                  </details>
                </div>
              </div>
            );
          })}
        </div>

        {/* Code Review Section */}
        {result.codeReviewEligible && (
          <div className="bg-white rounded-2xl shadow-sm border border-gray-200 overflow-hidden">
            <div className="px-6 py-4 bg-green-50 border-b border-green-100 flex items-center gap-2">
              <Star className="h-5 w-5 text-green-600" />
              <h2 className="text-lg font-semibold text-green-900">Code Review</h2>
            </div>
            <div className="p-6">
              {result.reviewStatus === 'PENDING' && (
                <div>
                  <p className="text-sm text-gray-600 mb-4">
                    Congratulations on scoring 90% or above! You can request a code review from your instructor.
                  </p>
                  <textarea
                    value={comment}
                    onChange={(e) => setComment(e.target.value)}
                    placeholder="Add your code explanation or specific questions for the instructor..."
                    className="w-full border border-gray-300 rounded-lg p-3 text-sm focus:ring-2 focus:ring-green-500 focus:border-transparent resize-none h-24"
                  />
                  <button
                    onClick={() => reviewMutation.mutate()}
                    disabled={reviewMutation.isPending || !comment.trim()}
                    className="mt-3 inline-flex items-center gap-2 px-4 py-2 text-sm font-medium bg-green-600 hover:bg-green-700 text-white rounded-lg transition-colors disabled:opacity-50"
                  >
                    <Send className="h-4 w-4" />
                    {reviewMutation.isPending ? 'Submitting...' : 'Request Code Review'}
                  </button>
                </div>
              )}

              {result.reviewStatus === 'REVIEW_REQUESTED' && (
                <div className="flex items-center gap-3 text-amber-700 bg-amber-50 rounded-lg p-4">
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
                  <div className="flex items-center gap-2 text-green-700 mb-3">
                    <CheckCircle2 className="h-5 w-5" />
                    <p className="font-semibold">Instructor Feedback Received</p>
                  </div>
                  <div className="bg-gray-50 border border-gray-200 rounded-lg p-4 text-sm text-gray-700">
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
>>>>>>> Stashed changes
