import { useState, useMemo } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  MessageSquare, Send, ChevronDown, ChevronUp, Star,
  Code2, User, CheckCircle2, ClipboardList, CheckCheck, ListChecks,
  MessageSquareCode, Search, HelpCircle, Clock, Filter, RefreshCw, AlertCircle
} from 'lucide-react';
import {
  getReviewableSubmissions, submitInstructorFeedback,
} from '../../features/assessment/assessmentService';
import {
  getInstructorCodeReviews, getCodeReviewById,
} from '../../features/codereview/codeReviewService';
import { useAuth } from '../../hooks/useAuth';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import StatCard from '../../components/common/StatCard';
import PageHeader from '../../components/common/PageHeader';
import EmptyState from '../../components/ui/EmptyState';
import CodeReviewStatusBadge from '../../components/codereview/CodeReviewStatusBadge';
import CodeReviewThread from '../../components/codereview/CodeReviewThread';
import StudentAssessmentDetailModal from '../../components/codereview/StudentAssessmentDetailModal';
import toast from 'react-hot-toast';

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
    return '';
  }
};

export default function ReviewSubmissionsPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const [activeTab, setActiveTab] = useState('STUDENT_QUERIES'); // 'STUDENT_QUERIES' | 'ASSESSMENT_SUBMISSIONS'
  const [selectedReviewId, setSelectedReviewId] = useState(null);
  const [searchQuery, setSearchQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [detailModalReview, setDetailModalReview] = useState(null);

  // For assessment submissions
  const [expandedResult, setExpandedResult] = useState(null);
  const [feedbackMap, setFeedbackMap] = useState({});

  // 1. Fetch Student Code Review Queries
  const {
    data: codeReviews = [],
    isLoading: isCodeReviewsLoading,
    refetch: refetchCodeReviews,
    isRefetching: isCodeReviewsRefetching,
  } = useQuery({
    queryKey: ['instructor-code-reviews'],
    queryFn: getInstructorCodeReviews,
  });

  // 2. Fetch Assessment Submissions
  const {
    data: assessmentResults = [],
    isLoading: isAssessmentResultsLoading,
  } = useQuery({
    queryKey: ['reviewable-submissions'],
    queryFn: getReviewableSubmissions,
  });

  // Auto-select first code review query if none selected
  const activeId = selectedReviewId || (codeReviews.length > 0 ? codeReviews[0].id : null);

  // Fetch active code review details with messages
  const {
    data: activeReview,
    isLoading: isActiveReviewLoading,
  } = useQuery({
    queryKey: ['code-review', activeId],
    queryFn: () => getCodeReviewById(activeId),
    enabled: !!activeId && activeTab === 'STUDENT_QUERIES',
  });

  // Feedback mutation for Assessment Submissions
  const feedbackMutation = useMutation({
    mutationFn: ({ resultId, feedback }) =>
      submitInstructorFeedback({ resultId, feedback }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['reviewable-submissions'] });
        // The student's result page shows the instructor feedback; without
        // this it kept the old copy until the student reloaded.
        queryClient.invalidateQueries({ queryKey: ['result-status'] });
      toast.success('Feedback submitted successfully!');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to submit feedback'),
  });

  const handleAssessmentFeedback = (resultId) => {
    const feedback = feedbackMap[resultId];
    if (!feedback?.trim()) {
      toast.error('Please enter feedback');
      return;
    }
    feedbackMutation.mutate({ resultId, feedback });
  };

  // Filter Code Reviews
  const filteredCodeReviews = useMemo(() => {
    return codeReviews.filter((r) => {
      const matchesStatus = statusFilter === 'ALL' || r.status === statusFilter;
      const matchesSearch =
        !searchQuery.trim() ||
        r.title?.toLowerCase().includes(searchQuery.toLowerCase()) ||
        r.reason?.toLowerCase().includes(searchQuery.toLowerCase()) ||
        r.studentName?.toLowerCase().includes(searchQuery.toLowerCase()) ||
        r.courseTitle?.toLowerCase().includes(searchQuery.toLowerCase()) ||
        r.language?.toLowerCase().includes(searchQuery.toLowerCase());
      return matchesStatus && matchesSearch;
    });
  }, [codeReviews, statusFilter, searchQuery]);

  const reviewStatuses = {
    PENDING: { label: 'Pending', color: 'bg-gray-100 text-gray-600' },
    REVIEW_REQUESTED: { label: 'Review Requested', color: 'bg-amber-100 text-amber-700' },
    REVIEWED: { label: 'Reviewed', color: 'bg-green-100 text-green-700' },
  };

  if (isCodeReviewsLoading && isAssessmentResultsLoading) {
    return <LoadingSpinner message="Loading code reviews..." className="h-64" />;
  }

  // Stats calculation
  const openQueriesCount = codeReviews.filter((r) => r.status === 'OPEN').length;
  const inReviewQueriesCount = codeReviews.filter((r) => r.status === 'IN_REVIEW').length;
  const resolvedQueriesCount = codeReviews.filter((r) => r.status === 'RESOLVED').length;
  const awaitingAssessmentCount = assessmentResults.filter((r) => r.reviewStatus === 'REVIEW_REQUESTED').length;

  return (
    <div className="space-y-6 pb-12">
      <PageHeader
        variant="hero"
        eyebrow="Mentoring & Guidance"
        icon={MessageSquareCode}
        title="Code Reviews"
        subtitle="Review student code queries, answer questions, provide guidance, and evaluate assessment review requests."
      />

      {/* Stats Cards */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        <StatCard
          label="Awaiting Reply"
          value={openQueriesCount}
          icon={HelpCircle}
          color="amber"
          colorSoft="bg-amber-50 text-amber-600"
          accent="from-amber-500 to-orange-500"
        />
        <StatCard
          label="In Discussion"
          value={inReviewQueriesCount}
          icon={Clock}
          color="blue"
          colorSoft="bg-blue-50 text-blue-600"
          accent="from-blue-500 to-cyan-500"
        />
        <StatCard
          label="Resolved Queries"
          value={resolvedQueriesCount}
          icon={CheckCheck}
          color="green"
          colorSoft="bg-emerald-50 text-emerald-600"
          accent="from-emerald-500 to-teal-500"
        />
        <StatCard
          label="Assessment Reviews"
          value={awaitingAssessmentCount}
          icon={ClipboardList}
          color="indigo"
          colorSoft="bg-indigo-50 text-indigo-600"
          accent="from-indigo-500 to-violet-600"
        />
      </div>

      {/* Primary Navigation Tabs */}
      <div className="flex items-center gap-3 border-b border-slate-200">
        <button
          type="button"
          onClick={() => setActiveTab('STUDENT_QUERIES')}
          className={`flex items-center gap-2 px-4 py-3 text-sm font-semibold border-b-2 transition-all cursor-pointer ${
            activeTab === 'STUDENT_QUERIES'
              ? 'border-indigo-600 text-indigo-600'
              : 'border-transparent text-slate-500 hover:text-slate-800'
          }`}
        >
          <MessageSquareCode className="w-4 h-4" />
          Student Code Queries
          <span className="px-2 py-0.5 text-xs rounded-full bg-indigo-100 text-indigo-700 font-bold">
            {codeReviews.length}
          </span>
        </button>

        <button
          type="button"
          onClick={() => setActiveTab('ASSESSMENT_SUBMISSIONS')}
          className={`flex items-center gap-2 px-4 py-3 text-sm font-semibold border-b-2 transition-all cursor-pointer ${
            activeTab === 'ASSESSMENT_SUBMISSIONS'
              ? 'border-indigo-600 text-indigo-600'
              : 'border-transparent text-slate-500 hover:text-slate-800'
          }`}
        >
          <ClipboardList className="w-4 h-4" />
          Assessment Submissions
          <span className="px-2 py-0.5 text-xs rounded-full bg-slate-100 text-slate-600 font-bold">
            {assessmentResults.length}
          </span>
        </button>
      </div>

      {/* ─────────────────── TAB 1: STUDENT CODE QUERIES ─────────────────── */}
      {activeTab === 'STUDENT_QUERIES' && (
        <div className="space-y-5">
          {/* Search & Filter Bar */}
          <div className="bg-white rounded-2xl border border-slate-200 p-4 shadow-sm flex flex-col sm:flex-row items-center justify-between gap-4">
            <div className="relative w-full sm:w-80">
              <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                placeholder="Search student, title, course, language..."
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                className="w-full pl-9 pr-4 py-2 bg-slate-50 rounded-xl border border-slate-200 text-sm text-slate-800 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-indigo-500 transition-all"
              />
            </div>

            <div className="flex items-center gap-1.5 w-full sm:w-auto overflow-x-auto pb-1 sm:pb-0">
              {[
                { id: 'ALL', label: 'All Queries' },
                { id: 'OPEN', label: 'Open' },
                { id: 'IN_REVIEW', label: 'In Review' },
                { id: 'RESOLVED', label: 'Resolved' },
              ].map((tab) => (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setStatusFilter(tab.id)}
                  className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold whitespace-nowrap transition-all cursor-pointer ${
                    statusFilter === tab.id
                      ? 'bg-indigo-600 text-white shadow-xs'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200/70'
                  }`}
                >
                  {tab.label}
                </button>
              ))}

              <button
                type="button"
                onClick={() => refetchCodeReviews()}
                title="Refresh list"
                className="p-2 rounded-xl text-slate-400 hover:text-slate-600 hover:bg-slate-100 transition-colors ml-1"
              >
                <RefreshCw className={`w-4 h-4 ${isCodeReviewsRefetching ? 'animate-spin' : ''}`} />
              </button>
            </div>
          </div>

          {/* Content: Split-View */}
          {codeReviews.length === 0 ? (
            <EmptyState
              icon={MessageSquareCode}
              title="No student code queries yet"
              description="Queries submitted by students for code review and feedback will appear here."
            />
          ) : (
            <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
              {/* Left Column: List */}
              <div className="lg:col-span-5 space-y-3">
                {filteredCodeReviews.length === 0 ? (
                  <div className="bg-white rounded-2xl border border-slate-200 p-8 text-center text-slate-500">
                    <Search className="w-8 h-8 mx-auto mb-2 text-slate-400" />
                    <p className="text-sm font-semibold text-slate-700">No matching queries found</p>
                    <p className="text-xs text-slate-400 mt-1">Try changing your search term or filter.</p>
                  </div>
                ) : (
                  filteredCodeReviews.map((r) => {
                    const isSelected = r.id === activeId;

                    return (
                      <div
                        key={r.id}
                        onClick={() => setSelectedReviewId(r.id)}
                        className={`p-4 rounded-2xl border transition-all cursor-pointer space-y-3 ${
                          isSelected
                            ? 'bg-indigo-50/50 border-indigo-300 ring-2 ring-indigo-500/20 shadow-md'
                            : 'bg-white border-slate-200 hover:border-slate-300 hover:shadow-sm'
                        }`}
                      >
                        {/* Header: Course, Language, Status */}
                        <div className="flex items-start justify-between gap-2">
                          <div className="flex items-center gap-2">
                            <span className="px-2 py-0.5 rounded bg-indigo-100 text-indigo-800 text-[10px] font-mono uppercase font-bold">
                              {r.language || 'java'}
                            </span>
                            {r.courseTitle && (
                              <span className="text-[11px] font-medium text-slate-500 truncate max-w-[140px]">
                                {r.courseTitle}
                              </span>
                            )}
                          </div>
                          <CodeReviewStatusBadge status={r.status} />
                        </div>

                        {/* Student Name (Clickable link to view details & actual test answers) */}
                        <div className="flex items-center justify-between">
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              setDetailModalReview(r);
                            }}
                            className="inline-flex items-center gap-1.5 font-bold text-sm text-indigo-600 hover:text-indigo-800 hover:underline cursor-pointer transition-colors group/btn"
                            title="Click to view complete student details and actual test assessment answers"
                          >
                            <div className="w-6 h-6 rounded-lg bg-indigo-100 text-indigo-700 flex items-center justify-center font-bold text-xs group-hover/btn:bg-indigo-600 group-hover/btn:text-white transition-colors">
                              {(r.studentName || r.studentEmail || 'S').charAt(0).toUpperCase()}
                            </div>
                            <span>{r.studentName || r.studentEmail}</span>
                          </button>

                          <span className="text-[10px] text-slate-400">
                            {formatDate(r.createdAt)}
                          </span>
                        </div>

                        {/* Question Badge and Title */}
                        <div className="flex items-center gap-1.5 text-xs font-bold text-slate-800 bg-slate-50 p-2 rounded-xl border border-slate-100">
                          <span className="px-2 py-0.5 rounded-md bg-indigo-600 text-white font-bold text-[10px] shrink-0">
                            Question {r.questionNumber || 1}
                          </span>
                          <span className="truncate">
                            {r.questionTitle || r.title}
                          </span>
                        </div>

                        {/* Submitted Query Feedback */}
                        <div className="bg-amber-50/50 rounded-xl p-2.5 border border-amber-100/70 text-xs text-slate-700">
                          <span className="text-[10px] uppercase font-bold text-amber-700 block mb-0.5">
                            Submitted Query:
                          </span>
                          <p className="line-clamp-2 font-medium text-slate-800">
                            {r.reason}
                          </p>
                        </div>

                        {/* Answer History & Test Result Pill */}
                        <div className="flex items-center justify-between text-[11px] text-slate-500 pt-2 border-t border-slate-100">
                          <div className="flex items-center gap-1.5">
                            <span className="text-slate-400 font-medium">Answer History:</span>
                            <span className={`px-2 py-0.2 rounded font-bold text-[10px] ${
                              r.testPassed
                                ? 'bg-emerald-100 text-emerald-800'
                                : 'bg-rose-100 text-rose-800'
                            }`}>
                              {r.testPassed ? 'Passed' : 'Not Cleared'} ({r.testPercentage != null ? `${Math.round(r.testPercentage)}%` : 'Completed'})
                            </span>
                          </div>

                          <span className="flex items-center gap-1 text-slate-500">
                            <MessageSquare className="w-3 h-3 text-slate-400" />
                            {r.messageCount || 0} {r.messageCount === 1 ? 'reply' : 'replies'}
                          </span>
                        </div>
                      </div>
                    );
                  })
                )}
              </div>

              {/* Right Column: Active Thread View */}
              <div className="lg:col-span-7 h-[700px]">
                {isActiveReviewLoading ? (
                  <div className="bg-white rounded-2xl border border-slate-200 p-12 h-full flex items-center justify-center">
                    <LoadingSpinner message="Loading review conversation..." />
                  </div>
                ) : activeReview ? (
                  <CodeReviewThread
                    review={activeReview}
                    currentUserRole="INSTRUCTOR"
                    currentUserId={user?.userId}
                    onStatusChange={() => {
                      refetchCodeReviews();
                    }}
                    onNewMessage={() => {
                      refetchCodeReviews();
                    }}
                    onOpenStudentDetails={() => {
                      setDetailModalReview(activeReview);
                    }}
                  />
                ) : (
                  <div className="bg-white rounded-2xl border border-slate-200 p-12 h-full flex flex-col items-center justify-center text-center text-slate-400">
                    <Code2 className="w-12 h-12 text-slate-300 mb-3" />
                    <p className="text-base font-semibold text-slate-700">Select a Code Query</p>
                    <p className="text-xs text-slate-400 max-w-sm mt-1">
                      Choose a query from the list to view the student's code snippet, question, and participate in the discussion thread.
                    </p>
                  </div>
                )}
              </div>
            </div>
          )}
        </div>
      )}

      {/* ─────────────────── TAB 2: ASSESSMENT SUBMISSIONS ─────────────────── */}
      {activeTab === 'ASSESSMENT_SUBMISSIONS' && (
        <div className="space-y-4">
          {assessmentResults.length === 0 ? (
            <EmptyState
              icon={Star}
              title="No assessment submissions eligible for review yet"
              description="Review requests submitted from assessment result pages will appear here for evaluation."
            />
          ) : (
            <div className="space-y-4">
              {assessmentResults.map((result) => {
                const isExpanded = expandedResult === result.resultId;
                const rstatus = reviewStatuses[result.reviewStatus] || reviewStatuses.PENDING;

                return (
                  <div
                    key={result.resultId}
                    className="bg-white rounded-2xl border border-slate-200 shadow-sm hover:shadow-md transition-shadow overflow-hidden"
                  >
                    {/* Row header */}
                    <div
                      className="p-5 flex items-center justify-between cursor-pointer hover:bg-slate-50 transition-colors"
                      onClick={() => setExpandedResult(isExpanded ? null : result.resultId)}
                    >
                      <div className="flex items-center gap-4">
                        <div className="h-10 w-10 rounded-full bg-indigo-100 flex items-center justify-center">
                          <User className="h-5 w-5 text-indigo-600" />
                        </div>
                        <div>
                          <p className="font-semibold text-slate-900">
                            {result.studentName || result.studentEmail || 'Student'}
                          </p>
                          <p className="text-xs text-slate-500">
                            {result.assessmentTitle || `Assessment #${result.assessmentId}`}
                          </p>
                        </div>
                      </div>
                      <div className="flex items-center gap-3">
                        <div className="text-right mr-2">
                          <p className="text-lg font-bold text-slate-900">{result.percentage?.toFixed(0)}%</p>
                          <p className="text-xs text-slate-400">{result.totalScore}/{result.maxScore}</p>
                        </div>
                        <span className={`px-2.5 py-0.5 text-xs font-semibold rounded-full ${rstatus.color}`}>
                          {rstatus.label}
                        </span>
                        {isExpanded ? (
                          <ChevronUp className="h-4 w-4 text-slate-400" />
                        ) : (
                          <ChevronDown className="h-4 w-4 text-slate-400" />
                        )}
                      </div>
                    </div>

                    {/* Expanded detail */}
                    {isExpanded && (
                      <div className="border-t border-slate-100 p-5 space-y-5 bg-slate-50/50">
                        {/* Student comment */}
                        {result.studentComment && (
                          <div className="bg-indigo-50 rounded-xl p-4 border border-indigo-100">
                            <p className="text-xs font-semibold text-indigo-600 mb-1 flex items-center gap-1">
                              <MessageSquare className="h-3.5 w-3.5" /> Student Comment
                            </p>
                            <p className="text-sm text-indigo-900">{result.studentComment}</p>
                          </div>
                        )}

                        {/* Code submissions */}
                        {result.submissions?.map((sub) => (
                          <div key={sub.questionId || sub.submissionId} className="space-y-2">
                            <div className="flex items-center gap-2">
                              <Code2 className="h-4 w-4 text-slate-400" />
                              <span className="text-sm font-semibold text-slate-700">
                                {sub.questionTitle || `Question #${sub.questionId}`}
                              </span>
                              <span className="px-1.5 py-0.5 text-xs bg-slate-100 text-slate-500 rounded">
                                {sub.language || 'java'}
                              </span>
                              <span className="text-xs text-slate-400">
                                {sub.totalPassed}/{sub.totalTestCases} tests passed
                              </span>
                            </div>
                            <pre className="bg-slate-900 text-slate-100 rounded-xl p-4 text-xs font-mono overflow-x-auto max-h-60 overflow-y-auto">
                              {sub.sourceCode || '// No code submitted'}
                            </pre>
                          </div>
                        ))}

                        {/* Existing feedback */}
                        {result.instructorFeedback && (
                          <div className="bg-emerald-50 rounded-xl p-4 border border-emerald-100">
                            <p className="text-xs font-semibold text-emerald-700 mb-1 flex items-center gap-1">
                              <CheckCircle2 className="h-3.5 w-3.5" /> Your Feedback
                            </p>
                            <p className="text-sm text-emerald-900">{result.instructorFeedback}</p>
                          </div>
                        )}

                        {/* Feedback form - only shown when submission is eligible for code review */}
                        {result.codeReviewEligible === false ? (
                          <div className="bg-amber-50 rounded-xl p-4 border border-amber-200 flex items-start gap-3">
                            <AlertCircle className="h-4 w-4 text-amber-600 mt-0.5 shrink-0" />
                            <div>
                              <p className="text-xs font-bold text-amber-900">Submission Ineligible for Code Review</p>
                              <p className="text-xs text-amber-700 mt-0.5">
                                {result.codeReviewCriteriaFeedback || "This submission does not meet the configured score eligibility criteria for code review."}
                              </p>
                            </div>
                          </div>
                        ) : result.reviewStatus !== 'REVIEWED' ? (
                          <div className="space-y-2">
                            <label className="text-sm font-medium text-slate-700">Provide Feedback</label>
                            <textarea
                              value={feedbackMap[result.resultId] || ''}
                              onChange={(e) =>
                                setFeedbackMap((prev) => ({ ...prev, [result.resultId]: e.target.value }))
                              }
                              className="w-full border border-slate-300 rounded-xl px-3.5 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent h-28 resize-none bg-white"
                              placeholder="Write your code review feedback here... Include suggestions for improvement, best practices, etc."
                            />
                            <div className="flex justify-end">
                              <button
                                onClick={() => handleAssessmentFeedback(result.resultId)}
                                disabled={feedbackMutation.isPending}
                                className="inline-flex items-center gap-1.5 px-4 py-2 bg-indigo-600 text-white text-sm font-medium rounded-xl hover:bg-indigo-700 transition-colors disabled:opacity-50 cursor-pointer"
                              >
                                <Send className="h-4 w-4" />
                                {feedbackMutation.isPending ? 'Submitting...' : 'Submit Feedback'}
                              </button>
                            </div>
                          </div>
                        ) : null}
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {/* Complete Student Details & Actual Test Answers Modal */}
      <StudentAssessmentDetailModal
        isOpen={Boolean(detailModalReview)}
        onClose={() => setDetailModalReview(null)}
        review={detailModalReview}
      />
    </div>
  );
}
