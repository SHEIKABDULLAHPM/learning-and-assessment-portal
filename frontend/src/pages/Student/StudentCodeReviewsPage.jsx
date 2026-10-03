import React, { useState, useMemo } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useParams, useNavigate } from 'react-router-dom';
import {
  Code2, MessageSquare, Search, Filter, Clock, CheckCircle2,
  HelpCircle, User, ArrowRight, MessageSquareCode, Sparkles, BookOpen,
  ChevronRight, RefreshCw, Trophy
} from 'lucide-react';
import { getStudentCodeReviews, getCodeReviewById } from '../../features/codereview/codeReviewService';
import { useAuth } from '../../hooks/useAuth';
import PageHeader from '../../components/common/PageHeader';
import StatCard from '../../components/common/StatCard';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import EmptyState from '../../components/ui/EmptyState';
import CodeReviewStatusBadge from '../../components/codereview/CodeReviewStatusBadge';
import CodeReviewThread from '../../components/codereview/CodeReviewThread';

export default function StudentCodeReviewsPage() {
  const { user } = useAuth();
  const { reviewId } = useParams();
  const navigate = useNavigate();

  const [selectedReviewId, setSelectedReviewId] = useState(reviewId ? parseInt(reviewId, 10) : null);
  const [searchQuery, setSearchQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');

  // Fetch student's list of code reviews
  const {
    data: reviews = [],
    isLoading: isListLoading,
    refetch: refetchList,
    isRefetching,
  } = useQuery({
    queryKey: ['student-code-reviews'],
    queryFn: getStudentCodeReviews,
  });

  // Auto-select first review on desktop if none selected
  const activeId = selectedReviewId || (reviews.length > 0 ? reviews[0].id : null);

  // Fetch active review details (with full messages & submissions)
  const {
    data: activeReview,
    isLoading: isReviewLoading,
  } = useQuery({
    queryKey: ['code-review', activeId],
    queryFn: () => getCodeReviewById(activeId),
    enabled: !!activeId,
  });

  // Filter reviews
  const filteredReviews = useMemo(() => {
    return reviews.filter((r) => {
      const matchesStatus =
        statusFilter === 'ALL' || r.status === statusFilter;
      const matchesSearch =
        !searchQuery.trim() ||
        r.title?.toLowerCase().includes(searchQuery.toLowerCase()) ||
        r.reason?.toLowerCase().includes(searchQuery.toLowerCase()) ||
        r.assessmentTitle?.toLowerCase().includes(searchQuery.toLowerCase()) ||
        r.courseTitle?.toLowerCase().includes(searchQuery.toLowerCase()) ||
        r.language?.toLowerCase().includes(searchQuery.toLowerCase());
      return matchesStatus && matchesSearch;
    });
  }, [reviews, statusFilter, searchQuery]);

  // Stats calculation
  const totalCount = reviews.length;
  const openCount = reviews.filter((r) => r.status === 'OPEN').length;
  const inReviewCount = reviews.filter((r) => r.status === 'IN_REVIEW').length;
  const resolvedCount = reviews.filter((r) => r.status === 'RESOLVED').length;

  const handleSelectReview = (id) => {
    setSelectedReviewId(id);
    navigate(`/student/code-reviews/${id}`, { replace: true });
  };

  const formatDate = (dateString) => {
    if (!dateString) return '';
    try {
      const d = new Date(dateString);
      return d.toLocaleDateString(undefined, {
        month: 'short',
        day: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      });
    } catch {
      return dateString;
    }
  };

  if (isListLoading) {
    return <LoadingSpinner message="Loading your code review queries..." className="h-64" />;
  }

  return (
    <div className="space-y-6 pb-12">
      {/* Header (without Add Query button per requirements) */}
      <PageHeader
        variant="hero"
        eyebrow="Mentorship & Learning"
        icon={MessageSquareCode}
        title="Code Reviews"
        subtitle="Review instructor feedback, explanation threads, and follow up on code queries from your completed tests."
      />

      {/* Stats Cards */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        <StatCard
          label="Total Reviews"
          value={totalCount}
          icon={MessageSquare}
          color="indigo"
          colorSoft="bg-indigo-50 text-indigo-600"
          accent="from-indigo-500 to-indigo-600"
        />
        <StatCard
          label="Awaiting Reply"
          value={openCount}
          icon={HelpCircle}
          color="amber"
          colorSoft="bg-amber-50 text-amber-600"
          accent="from-amber-500 to-orange-500"
        />
        <StatCard
          label="In Discussion"
          value={inReviewCount}
          icon={Clock}
          color="blue"
          colorSoft="bg-blue-50 text-blue-600"
          accent="from-blue-500 to-cyan-500"
        />
        <StatCard
          label="Resolved"
          value={resolvedCount}
          icon={CheckCircle2}
          color="green"
          colorSoft="bg-emerald-50 text-emerald-600"
          accent="from-emerald-500 to-teal-500"
        />
      </div>

      {/* Filter and Search Bar */}
      <div className="bg-white rounded-2xl border border-slate-200 p-4 shadow-sm flex flex-col sm:flex-row items-center justify-between gap-4">
        {/* Search */}
        <div className="relative w-full sm:w-80">
          <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            placeholder="Search test name, questions, feedback..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="w-full pl-9 pr-4 py-2 bg-slate-50 rounded-xl border border-slate-200 text-sm text-slate-800 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-indigo-500 transition-all"
          />
        </div>

        {/* Filter Pills */}
        <div className="flex items-center gap-1.5 w-full sm:w-auto overflow-x-auto pb-1 sm:pb-0">
          {[
            { id: 'ALL', label: 'All Reviews' },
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
            onClick={() => refetchList()}
            title="Refresh list"
            className="p-2 rounded-xl text-slate-400 hover:text-slate-600 hover:bg-slate-100 transition-colors ml-1"
          >
            <RefreshCw className={`w-4 h-4 ${isRefetching ? 'animate-spin' : ''}`} />
          </button>
        </div>
      </div>

      {/* Main Content Area: Split View */}
      {reviews.length === 0 ? (
        <EmptyState
          icon={MessageSquareCode}
          title="No code reviews requested yet"
          description="When you complete a test, you can request a code review from your instructor via the post-test prompt."
        />
      ) : (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
          {/* Left Column: List of Queries */}
          <div className="lg:col-span-5 space-y-3">
            {filteredReviews.length === 0 ? (
              <div className="bg-white rounded-2xl border border-slate-200 p-8 text-center text-slate-500">
                <Search className="w-8 h-8 mx-auto mb-2 text-slate-400" />
                <p className="text-sm font-semibold text-slate-700">No matching reviews found</p>
                <p className="text-xs text-slate-400 mt-1">Try clearing your search query or filter.</p>
              </div>
            ) : (
              filteredReviews.map((r) => {
                const isSelected = r.id === activeId;

                return (
                  <div
                    key={r.id}
                    onClick={() => handleSelectReview(r.id)}
                    className={`p-4 rounded-2xl border transition-all cursor-pointer ${
                      isSelected
                        ? 'bg-indigo-50/50 border-indigo-300 ring-2 ring-indigo-500/20 shadow-md'
                        : 'bg-white border-slate-200 hover:border-slate-300 hover:shadow-sm'
                    }`}
                  >
                    <div className="flex items-start justify-between gap-2 mb-2">
                      <div className="flex items-center gap-2">
                        <span className="px-2 py-0.5 rounded bg-indigo-100 text-indigo-800 text-[10px] font-mono uppercase font-bold">
                          {r.language}
                        </span>
                        {r.testPercentage != null && (
                          <span className="px-2 py-0.5 rounded bg-slate-100 text-slate-700 text-[10px] font-bold flex items-center gap-1">
                            <Trophy className="w-3 h-3 text-amber-500" />
                            {Math.round(r.testPercentage)}%
                          </span>
                        )}
                        {r.assessmentTitle && (
                          <span className="text-[11px] font-medium text-slate-500 truncate max-w-[130px]">
                            {r.assessmentTitle}
                          </span>
                        )}
                      </div>
                      <CodeReviewStatusBadge status={r.status} />
                    </div>

                    <h3 className="text-sm font-bold text-slate-900 line-clamp-1 mb-1.5">
                      {r.title}
                    </h3>

                    <p className="text-xs text-slate-600 line-clamp-2 mb-3">
                      {r.reason}
                    </p>

                    <div className="flex items-center justify-between text-[11px] text-slate-400 pt-2 border-t border-slate-100">
                      <span className="flex items-center gap-1 text-slate-500">
                        <MessageSquare className="w-3 h-3 text-slate-400" />
                        {r.messageCount || 0} {r.messageCount === 1 ? 'reply' : 'replies'}
                      </span>
                      <span>{formatDate(r.updatedAt || r.createdAt)}</span>
                    </div>
                  </div>
                );
              })
            )}
          </div>

          {/* Right Column: Selected Thread View */}
          <div className="lg:col-span-7 h-[700px]">
            {isReviewLoading ? (
              <div className="bg-white rounded-2xl border border-slate-200 p-12 h-full flex items-center justify-center">
                <LoadingSpinner message="Loading review conversation..." />
              </div>
            ) : activeReview ? (
              <CodeReviewThread
                review={activeReview}
                currentUserRole="STUDENT"
                currentUserId={user?.userId}
                onStatusChange={() => {
                  refetchList();
                }}
                onNewMessage={() => {
                  refetchList();
                }}
              />
            ) : (
              <div className="bg-white rounded-2xl border border-slate-200 p-12 h-full flex flex-col items-center justify-center text-center text-slate-400">
                <Code2 className="w-12 h-12 text-slate-300 mb-3" />
                <p className="text-base font-semibold text-slate-700">Select a Code Review</p>
                <p className="text-xs text-slate-400 max-w-sm mt-1">
                  Choose a review query from the list on the left to view the code snippet, instructor feedback, and discussion thread.
                </p>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
