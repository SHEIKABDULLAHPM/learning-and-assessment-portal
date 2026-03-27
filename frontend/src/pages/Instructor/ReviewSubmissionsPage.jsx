import { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  MessageSquare, Send, ChevronDown, ChevronUp, Star,
  Code2, User, CheckCircle2
} from 'lucide-react';
import {
  getReviewableSubmissions, submitInstructorFeedback,
} from '../../features/assessment/assessmentService';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import toast from 'react-hot-toast';

export default function ReviewSubmissionsPage() {
  const queryClient = useQueryClient();
  const [expandedResult, setExpandedResult] = useState(null);
  const [feedbackMap, setFeedbackMap] = useState({});

  const { data: results = [], isLoading } = useQuery({
    queryKey: ['reviewable-submissions'],
    queryFn: getReviewableSubmissions,
  });

  const feedbackMutation = useMutation({
    mutationFn: ({ resultId, feedback }) =>
      submitInstructorFeedback({ resultId, feedback }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['reviewable-submissions'] });
      toast.success('Feedback submitted successfully!');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to submit feedback'),
  });

  const handleFeedback = (resultId) => {
    const feedback = feedbackMap[resultId];
    if (!feedback?.trim()) {
      toast.error('Please enter feedback');
      return;
    }
    feedbackMutation.mutate({ resultId, feedback });
  };

  const reviewStatuses = {
    PENDING: { label: 'Pending', color: 'bg-gray-100 text-gray-600' },
    REVIEW_REQUESTED: { label: 'Review Requested', color: 'bg-amber-100 text-amber-700' },
    REVIEWED: { label: 'Reviewed', color: 'bg-green-100 text-green-700' },
  };

  if (isLoading) {
    return <LoadingSpinner message="Loading submissions for review..." className="h-64" />;
  }

  return (
    <div className="space-y-6">
      {/* Header */}
      <div>
        <h1 className="text-3xl font-bold text-gray-900">Code Reviews</h1>
        <p className="text-gray-500 mt-1">
          Review submissions from students who scored 90% or above.
        </p>
      </div>

      {/* Stats */}
      <div className="grid grid-cols-3 gap-4">
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <p className="text-2xl font-bold text-amber-600">
            {results.filter((r) => r.reviewStatus === 'REVIEW_REQUESTED').length}
          </p>
          <p className="text-xs text-gray-500">Awaiting Review</p>
        </div>
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <p className="text-2xl font-bold text-green-600">
            {results.filter((r) => r.reviewStatus === 'REVIEWED').length}
          </p>
          <p className="text-xs text-gray-500">Reviewed</p>
        </div>
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <p className="text-2xl font-bold text-gray-600">{results.length}</p>
          <p className="text-xs text-gray-500">Total Eligible</p>
        </div>
      </div>

      {/* Submissions */}
      {results.length === 0 ? (
        <div className="text-center py-16 bg-white rounded-xl border border-gray-200">
          <Star className="h-10 w-10 text-gray-300 mx-auto mb-3" />
          <p className="text-gray-500">No submissions eligible for code review yet.</p>
        </div>
      ) : (
        <div className="space-y-4">
          {results.map((result) => {
            const isExpanded = expandedResult === result.resultId;
            const rstatus = reviewStatuses[result.reviewStatus] || reviewStatuses.PENDING;

            return (
              <div
                key={result.resultId}
                className="bg-white rounded-xl border border-gray-200 shadow-sm overflow-hidden"
              >
                {/* Row header */}
                <div
                  className="p-5 flex items-center justify-between cursor-pointer hover:bg-gray-50"
                  onClick={() => setExpandedResult(isExpanded ? null : result.resultId)}
                >
                  <div className="flex items-center gap-4">
                    <div className="h-10 w-10 rounded-full bg-blue-100 flex items-center justify-center">
                      <User className="h-5 w-5 text-blue-600" />
                    </div>
                    <div>
                      <p className="font-semibold text-gray-900">
                        {result.studentName || result.studentEmail || 'Student'}
                      </p>
                      <p className="text-xs text-gray-500">
                        {result.assessmentTitle || `Assessment #${result.assessmentId}`}
                      </p>
                    </div>
                  </div>
                  <div className="flex items-center gap-3">
                    <div className="text-right mr-2">
                      <p className="text-lg font-bold text-gray-900">{result.percentage?.toFixed(0)}%</p>
                      <p className="text-xs text-gray-400">{result.totalScore}/{result.maxScore}</p>
                    </div>
                    <span className={`px-2 py-0.5 text-xs font-semibold rounded-full ${rstatus.color}`}>
                      {rstatus.label}
                    </span>
                    {isExpanded ? (
                      <ChevronUp className="h-4 w-4 text-gray-400" />
                    ) : (
                      <ChevronDown className="h-4 w-4 text-gray-400" />
                    )}
                  </div>
                </div>

                {/* Expanded detail */}
                {isExpanded && (
                  <div className="border-t border-gray-100 p-5 space-y-5">
                    {/* Student comment */}
                    {result.studentComment && (
                      <div className="bg-blue-50 rounded-lg p-4">
                        <p className="text-xs font-semibold text-blue-600 mb-1 flex items-center gap-1">
                          <MessageSquare className="h-3.5 w-3.5" /> Student Comment
                        </p>
                        <p className="text-sm text-blue-800">{result.studentComment}</p>
                      </div>
                    )}

                    {/* Code submissions */}
                    {result.submissions?.map((sub) => (
                      <div key={sub.questionId || sub.submissionId} className="space-y-2">
                        <div className="flex items-center gap-2">
                          <Code2 className="h-4 w-4 text-gray-400" />
                          <span className="text-sm font-semibold text-gray-700">
                            {sub.questionTitle || `Question #${sub.questionId}`}
                          </span>
                          <span className="px-1.5 py-0.5 text-xs bg-gray-100 text-gray-500 rounded">
                            {sub.language || 'java'}
                          </span>
                          <span className="text-xs text-gray-400">
                            {sub.totalPassed}/{sub.totalTestCases} tests passed
                          </span>
                        </div>
                        <pre className="bg-gray-900 text-gray-100 rounded-lg p-4 text-xs font-mono overflow-x-auto max-h-60 overflow-y-auto">
                          {sub.sourceCode || '// No code submitted'}
                        </pre>
                      </div>
                    ))}

                    {/* Existing feedback */}
                    {result.instructorFeedback && (
                      <div className="bg-green-50 rounded-lg p-4">
                        <p className="text-xs font-semibold text-green-600 mb-1 flex items-center gap-1">
                          <CheckCircle2 className="h-3.5 w-3.5" /> Your Feedback
                        </p>
                        <p className="text-sm text-green-800">{result.instructorFeedback}</p>
                      </div>
                    )}

                    {/* Feedback form */}
                    {result.reviewStatus !== 'REVIEWED' && (
                      <div className="space-y-2">
                        <label className="text-sm font-medium text-gray-700">Provide Feedback</label>
                        <textarea
                          value={feedbackMap[result.resultId] || ''}
                          onChange={(e) =>
                            setFeedbackMap((prev) => ({ ...prev, [result.resultId]: e.target.value }))
                          }
                          className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-blue-500 focus:border-transparent h-28 resize-none"
                          placeholder="Write your code review feedback here... Include suggestions for improvement, best practices, etc."
                        />
                        <div className="flex justify-end">
                          <button
                            onClick={() => handleFeedback(result.resultId)}
                            disabled={feedbackMutation.isPending}
                            className="inline-flex items-center gap-1.5 px-4 py-2 bg-blue-600 text-white text-sm font-medium rounded-lg hover:bg-blue-700 transition-colors disabled:opacity-50"
                          >
                            <Send className="h-4 w-4" />
                            {feedbackMutation.isPending ? 'Submitting...' : 'Submit Feedback'}
                          </button>
                        </div>
                      </div>
                    )}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
