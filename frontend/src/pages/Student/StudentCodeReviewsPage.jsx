import React, { useState, useMemo } from 'react';
import { useQuery } from '@tanstack/react-query';
import {
  Search, Filter, ArrowUpDown,
  Code2, CheckCircle2, Clock, X, Copy, Check, MessageSquare,
  Sparkles
} from 'lucide-react';
import { getStudentCodeReviews } from '../../features/codereview/codeReviewService';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import CodeSnippetViewer from '../../components/codereview/CodeSnippetViewer';
import toast from 'react-hot-toast';

export default function StudentCodeReviewsPage() {
  const [searchQuery, setSearchQuery] = useState('');
  const [sortField, setSortField] = useState('sNo');
  const [sortOrder, setSortOrder] = useState('asc'); // 'asc' | 'desc'
  const [isFilterOpen, setIsFilterOpen] = useState(false);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [selectedReview, setSelectedReview] = useState(null);
  const [copied, setCopied] = useState(false);

  // Fetch reviews directly from backend database API
  const {
    data: reviews = [],
    isLoading,
    isError,
    refetch,
  } = useQuery({
    queryKey: ['student-code-reviews'],
    queryFn: getStudentCodeReviews,
  });

  // Handle column sorting
  const handleSort = (field) => {
    if (sortField === field) {
      setSortOrder((prev) => (prev === 'asc' ? 'desc' : 'asc'));
    } else {
      setSortField(field);
      setSortOrder('asc');
    }
  };

  // Filter and sort reviews
  const processedReviews = useMemo(() => {
    let result = [...reviews];

    // Filter by status
    if (statusFilter !== 'ALL') {
      result = result.filter((r) => {
        const statusLabel = r.statusLabel || (r.status === 'RESOLVED' || r.status === 'CLOSED' ? 'Review Completed' : 'Pending Review');
        return statusFilter === 'COMPLETED'
          ? statusLabel === 'Review Completed'
          : statusLabel !== 'Review Completed';
      });
    }

    // Filter by search query
    if (searchQuery.trim()) {
      const q = searchQuery.toLowerCase().trim();
      result = result.filter((r) => {
        const courseName = (r.courseName || r.courseTitle || '').toLowerCase();
        const slot = (r.slot || '').toLowerCase();
        const comments = (r.comments || r.reason || '').toLowerCase();
        const status = (r.statusLabel || r.status || '').toLowerCase();
        return (
          courseName.includes(q) ||
          slot.includes(q) ||
          comments.includes(q) ||
          status.includes(q)
        );
      });
    }

    // Sort
    result.sort((a, b) => {
      let aVal = a[sortField];
      let bVal = b[sortField];

      if (sortField === 'sNo') {
        aVal = a.sNo != null ? a.sNo : a.id || 0;
        bVal = b.sNo != null ? b.sNo : b.id || 0;
        return sortOrder === 'asc' ? aVal - bVal : bVal - aVal;
      }

      if (sortField === 'courseName') {
        aVal = a.courseName || a.courseTitle || '';
        bVal = b.courseName || b.courseTitle || '';
      } else if (sortField === 'slot') {
        aVal = a.slot || '';
        bVal = b.slot || '';
      } else if (sortField === 'comments') {
        aVal = a.comments || a.reason || '';
        bVal = b.comments || b.reason || '';
      } else if (sortField === 'status') {
        aVal = a.statusLabel || a.status || '';
        bVal = b.statusLabel || b.status || '';
      }

      const cmp = String(aVal).localeCompare(String(bVal), undefined, { numeric: true });
      return sortOrder === 'asc' ? cmp : -cmp;
    });

    return result;
  }, [reviews, searchQuery, sortField, sortOrder, statusFilter]);

  const handleCopySolution = (code) => {
    if (!code) return;
    navigator.clipboard.writeText(code);
    setCopied(true);
    toast.success('Solution copied to clipboard!');
    setTimeout(() => setCopied(false), 2000);
  };

  if (isLoading) {
    return (
      <div className="flex items-center justify-center min-h-100">
        <LoadingSpinner message="Loading code reviews..." />
      </div>
    );
  }

  // A failed fetch must not masquerade as "No code reviews found".
  if (isError) {
    return (
      <div className="flex flex-col items-center justify-center min-h-100 gap-3 text-center px-4">
        <X className="w-8 h-8 text-rose-400" />
        <p className="text-sm font-semibold text-slate-700">Unable to load your code reviews</p>
        <p className="text-xs text-slate-500">Something went wrong while fetching your reviews.</p>
        <button
          type="button"
          onClick={() => refetch()}
          className="px-4 py-2 rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white text-sm font-semibold shadow-sm transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/40"
        >
          Try again
        </button>
      </div>
    );
  }

  return (
    <div className="space-y-4 max-w-7xl mx-auto py-2 px-1">
      {/* Top Search and Filter Bar matching reference UI */}
      <div className="flex items-center gap-2 relative">
        {/* Search Input Box */}
        <div className="relative w-72">
          <input
            type="text"
            placeholder="Search..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="w-full pl-3.5 pr-4 py-2 bg-[#f1f5f9]/70 hover:bg-[#f1f5f9] focus:bg-white rounded-lg border border-slate-200/80 text-sm text-slate-700 placeholder:text-slate-400 focus:outline-none focus:ring-1 focus:ring-indigo-400 transition-all shadow-2xs"
          />
        </div>

        {/* Filter Button */}
        <div className="relative">
          <button
            type="button"
            onClick={() => setIsFilterOpen(!isFilterOpen)}
            title="Filter by status"
            className={`p-2.5 rounded-lg border transition-all cursor-pointer flex items-center justify-center ${
              isFilterOpen || statusFilter !== 'ALL'
                ? 'bg-indigo-50 border-indigo-300 text-indigo-600 shadow-xs'
                : 'bg-white border-slate-200/90 text-slate-500 hover:bg-slate-50 hover:text-slate-700'
            }`}
          >
            <Filter className="w-4 h-4" />
          </button>

          {/* Filter Dropdown Popover */}
          {isFilterOpen && (
            <div className="absolute left-0 mt-2 w-48 bg-white border border-slate-200 rounded-xl shadow-xl z-30 py-1.5 animate-in fade-in zoom-in-95 duration-150">
              <div className="px-3 py-1.5 text-[11px] font-bold text-slate-400 uppercase tracking-wider border-b border-slate-100">
                Filter by Status
              </div>
              <button
                type="button"
                onClick={() => {
                  setStatusFilter('ALL');
                  setIsFilterOpen(false);
                }}
                className={`w-full text-left px-3 py-2 text-xs font-medium transition-colors cursor-pointer flex items-center justify-between ${
                  statusFilter === 'ALL'
                    ? 'bg-indigo-50 text-indigo-700 font-semibold'
                    : 'text-slate-700 hover:bg-slate-50'
                }`}
              >
                <span>All Statuses</span>
                {statusFilter === 'ALL' && <Check className="w-3.5 h-3.5 text-indigo-600" />}
              </button>
              <button
                type="button"
                onClick={() => {
                  setStatusFilter('COMPLETED');
                  setIsFilterOpen(false);
                }}
                className={`w-full text-left px-3 py-2 text-xs font-medium transition-colors cursor-pointer flex items-center justify-between ${
                  statusFilter === 'COMPLETED'
                    ? 'bg-indigo-50 text-indigo-700 font-semibold'
                    : 'text-slate-700 hover:bg-slate-50'
                }`}
              >
                <span>Review Completed</span>
                {statusFilter === 'COMPLETED' && <Check className="w-3.5 h-3.5 text-indigo-600" />}
              </button>
              <button
                type="button"
                onClick={() => {
                  setStatusFilter('PENDING');
                  setIsFilterOpen(false);
                }}
                className={`w-full text-left px-3 py-2 text-xs font-medium transition-colors cursor-pointer flex items-center justify-between ${
                  statusFilter === 'PENDING'
                    ? 'bg-indigo-50 text-indigo-700 font-semibold'
                    : 'text-slate-700 hover:bg-slate-50'
                }`}
              >
                <span>Pending Review</span>
                {statusFilter === 'PENDING' && <Check className="w-3.5 h-3.5 text-indigo-600" />}
              </button>
            </div>
          )}
        </div>
      </div>

      {/* Main Table Card matching reference image UI */}
      <div className="bg-white rounded-xl border border-slate-200/90 shadow-2xs overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse text-sm">
            <thead>
              <tr className="border-b border-slate-200/80 bg-[#f8fafc]/90 text-slate-800 select-none">
                {/* 1. S. No */}
                <th
                  scope="col"
                  className="py-3.5 px-4 font-bold text-xs text-slate-900 w-14"
                >
                  S. No
                </th>

                {/* 2. Course Name */}
                <th
                  scope="col"
                  onClick={() => handleSort('courseName')}
                  className="py-3.5 px-4 font-bold text-xs text-slate-900 cursor-pointer hover:bg-slate-100/70 transition-colors"
                >
                  <span className="inline-flex items-center gap-1">
                    Course & Slot
                    <ArrowUpDown className="w-3 h-3 text-slate-400 shrink-0" />
                  </span>
                </th>

                {/* 3. Question */}
                <th
                  scope="col"
                  className="py-3.5 px-4 font-bold text-xs text-slate-900 min-w-40"
                >
                  Question
                </th>

                {/* 4. My Query */}
                <th
                  scope="col"
                  className="py-3.5 px-4 font-bold text-xs text-slate-900 max-w-xs"
                >
                  My Query
                </th>

                {/* 5. Instructor Reason / Explanation */}
                <th
                  scope="col"
                  onClick={() => handleSort('comments')}
                  className="py-3.5 px-4 font-bold text-xs text-slate-900 cursor-pointer hover:bg-slate-100/70 transition-colors max-w-sm"
                >
                  <span className="inline-flex items-center gap-1">
                    Instructor Reason / Explanation
                    <ArrowUpDown className="w-3 h-3 text-slate-400 shrink-0" />
                  </span>
                </th>

                {/* 6. Status */}
                <th
                  scope="col"
                  onClick={() => handleSort('status')}
                  className="py-3.5 px-4 font-bold text-xs text-slate-900 cursor-pointer hover:bg-slate-100/70 transition-colors text-right sm:text-left min-w-32.5"
                >
                  <span className="inline-flex items-center gap-1">
                    Status
                    <ArrowUpDown className="w-3 h-3 text-slate-400 shrink-0" />
                  </span>
                </th>
              </tr>
            </thead>

            <tbody className="divide-y divide-slate-100 text-slate-700">
              {processedReviews.length === 0 ? (
                <tr>
                  <td colSpan={6} className="py-12 text-center text-slate-400">
                    <Code2 className="w-8 h-8 mx-auto mb-2 text-slate-300" />
                    <p className="text-sm font-semibold text-slate-700">No code reviews found</p>
                    <p className="text-xs text-slate-400 mt-0.5">
                      {searchQuery ? 'Try clearing your search filters' : 'When you complete an assessment, your code reviews will appear here.'}
                    </p>
                  </td>
                </tr>
              ) : (
                processedReviews.map((r, index) => {
                  const sNo = r.sNo != null ? r.sNo : index + 1;
                  const courseName = r.courseName || r.courseTitle || 'Course';
                  const slot = r.slot || 'Assessment Slot';
                  const explanation = r.comments || r.instructorFeedback || '';
                  const statusLabel = r.statusLabel || (r.status === 'RESOLVED' || r.status === 'CLOSED' ? 'Review Completed' : 'Pending Review');
                  const isCompleted = statusLabel === 'Review Completed' || Boolean(explanation);

                  return (
                    <tr
                      key={r.id || index}
                      onClick={() => setSelectedReview(r)}
                      className="hover:bg-slate-50/80 transition-colors cursor-pointer group"
                    >
                      {/* 1. S. No */}
                      <td className="py-4 px-4 text-xs font-medium text-slate-600 align-top">
                        {sNo}
                      </td>

                      {/* 2. Course Name & Slot */}
                      <td className="py-4 px-4 text-xs font-semibold text-slate-900 align-top">
                        <div className="space-y-0.5">
                          <span className="group-hover:text-indigo-600 transition-colors font-bold block">
                            {courseName}
                          </span>
                          <span className="text-[11px] font-normal text-slate-500 block">
                            {slot}
                          </span>
                        </div>
                      </td>

                      {/* 3. Question */}
                      <td className="py-4 px-4 text-xs text-slate-800 align-top">
                        <div className="flex items-center gap-1.5">
                          <span className="px-2 py-0.5 rounded bg-indigo-50 text-indigo-700 font-bold text-[10px] shrink-0 border border-indigo-100">
                            Q{r.questionNumber || 1}
                          </span>
                          <span className="truncate max-w-37.5 font-medium" title={r.questionTitle || r.title}>
                            {r.questionTitle || r.title || `Question #${r.questionNumber || 1}`}
                          </span>
                        </div>
                      </td>

                      {/* 4. My Query */}
                      <td className="py-4 px-4 text-xs text-slate-700 align-top max-w-xs">
                        <p className="line-clamp-2 italic text-slate-600" title={r.reason}>
                          "{r.reason}"
                        </p>
                      </td>

                      {/* 5. Instructor Reason / Explanation */}
                      <td className="py-4 px-4 text-xs text-slate-800 align-top max-w-sm">
                        {explanation ? (
                          <div className="space-y-1">
                            <span className="line-clamp-2 font-medium text-emerald-900 bg-emerald-50/80 p-2 rounded-lg border border-emerald-100 block" title={explanation}>
                              {explanation}
                            </span>
                            {r.solution && (
                              <span className="inline-flex items-center gap-1 text-[10px] font-semibold text-indigo-600">
                                <Code2 className="w-3 h-3" /> Solution code included
                              </span>
                            )}
                          </div>
                        ) : (
                          <span className="text-slate-400 italic text-[11px] flex items-center gap-1">
                            <Clock className="w-3 h-3" /> Awaiting instructor reply
                          </span>
                        )}
                      </td>

                      {/* 6. Status */}
                      <td className="py-4 px-4 text-xs font-medium text-slate-900 align-top whitespace-nowrap">
                        <span
                          className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-bold ${
                            isCompleted
                              ? 'bg-emerald-100 text-emerald-800 border border-emerald-200'
                              : 'bg-amber-100 text-amber-800 border border-amber-200'
                          }`}
                        >
                          {isCompleted ? (
                            <CheckCircle2 className="w-3 h-3 text-emerald-600" />
                          ) : (
                            <Clock className="w-3 h-3 text-amber-600" />
                          )}
                          <span>{isCompleted ? 'Review Completed' : 'Pending Review'}</span>
                        </span>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Instructor Solution & Explanation Modal (Only student viewing, NO reply option) */}
      {selectedReview && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/50 backdrop-blur-xs animate-in fade-in duration-150">
          <div
            className="bg-white rounded-2xl shadow-2xl border border-slate-200 w-full max-w-2xl max-h-[90vh] flex flex-col overflow-hidden animate-in zoom-in-95 duration-150"
          >
            {/* Modal Header */}
            <div className="p-5 border-b border-slate-100 flex items-start justify-between gap-4 bg-[#f8fafc]">
              <div>
                <div className="flex items-center gap-2 mb-1">
                  <span className="px-2.5 py-0.5 rounded-full text-[10px] font-bold bg-emerald-100 text-emerald-800 border border-emerald-200">
                    {selectedReview.statusLabel || (selectedReview.comments ? 'Review Completed' : 'Pending Review')}
                  </span>
                  <span className="px-2 py-0.5 rounded bg-indigo-600 text-white text-[10px] font-bold">
                    Question {selectedReview.questionNumber || 1}
                  </span>
                  {selectedReview.language && (
                    <span className="px-2 py-0.5 rounded bg-slate-800 text-slate-200 text-[10px] font-mono uppercase font-bold">
                      {selectedReview.language}
                    </span>
                  )}
                </div>
                <h3 className="text-base font-bold text-slate-900">
                  {selectedReview.questionTitle || selectedReview.title || 'Code Review'}
                </h3>
                <p className="text-xs text-slate-500 mt-0.5">
                  Course: <span className="font-semibold text-slate-700">{selectedReview.courseName || selectedReview.courseTitle || 'N/A'}</span>
                  {selectedReview.slot && ` • Slot: ${selectedReview.slot}`}
                </p>
              </div>

              <button
                type="button"
                onClick={() => setSelectedReview(null)}
                className="p-1.5 rounded-lg text-slate-400 hover:text-slate-600 hover:bg-slate-100 transition-colors cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            {/* Modal Body */}
            <div className="p-5 overflow-y-auto space-y-5 flex-1">
              {/* Student Query Section */}
              <div className="space-y-1.5">
                <label className="text-xs font-bold uppercase tracking-wider text-slate-600 flex items-center gap-1.5">
                  <Sparkles className="w-3.5 h-3.5 text-indigo-600" />
                  Your Submitted Query
                </label>
                <div className="bg-indigo-50/50 rounded-xl p-3.5 border border-indigo-100 text-sm text-indigo-950 leading-relaxed font-medium">
                  {selectedReview.reason || 'No query text recorded.'}
                </div>
              </div>

              {/* Instructor Explanation & Reason Section */}
              <div className="space-y-1.5">
                <p className="text-xs font-bold uppercase tracking-wider text-slate-700 flex items-center justify-between">
                  <span className="flex items-center gap-1.5">
                    <MessageSquare className="w-3.5 h-3.5 text-emerald-600" />
                    Instructor Reason & Explanation
                  </span>
                  <span className="text-[10px] font-semibold text-emerald-700 bg-emerald-50 px-2 py-0.5 rounded border border-emerald-100">
                    Verified Instructor Feedback
                  </span>
                </p>
                <div className="bg-emerald-50/60 rounded-xl p-4 border border-emerald-200/80 text-sm text-emerald-950 leading-relaxed whitespace-pre-wrap font-medium">
                  {selectedReview.comments || selectedReview.instructorFeedback || (
                    <span className="text-slate-400 italic">
                      The instructor has not yet provided an explanation for this query. Please check back shortly.
                    </span>
                  )}
                </div>
              </div>

              {/* Instructor Solution Code Section (if provided) */}
              {(selectedReview.solution || selectedReview.codeSnippet) && (
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between">
                    <label className="text-xs font-bold uppercase tracking-wider text-slate-600 flex items-center gap-1.5">
                      <Code2 className="w-3.5 h-3.5 text-indigo-600" />
                      Instructor Solution Code
                    </label>
                    <button
                      type="button"
                      onClick={() => handleCopySolution(selectedReview.solution || selectedReview.codeSnippet)}
                      className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg text-xs font-semibold text-indigo-600 bg-indigo-50 hover:bg-indigo-100 transition-colors cursor-pointer"
                    >
                      {copied ? <Check className="w-3 h-3 text-emerald-600" /> : <Copy className="w-3 h-3" />}
                      <span>{copied ? 'Copied' : 'Copy Solution'}</span>
                    </button>
                  </div>

                  <CodeSnippetViewer
                    code={selectedReview.solution || selectedReview.codeSnippet}
                    language={selectedReview.language || 'java'}
                    title="Instructor Solution"
                    maxHeight="max-h-72"
                    collapsible={false}
                    defaultExpanded={true}
                  />
                </div>
              )}
            </div>

            {/* Modal Footer (No reply option for student) */}
            <div className="p-4 border-t border-slate-100 bg-slate-50 flex items-center justify-between">
              <span className="text-[11px] text-slate-400 italic">
                Only the course instructor can provide explanations and solutions for code review queries.
              </span>
              <button
                type="button"
                onClick={() => setSelectedReview(null)}
                className="px-5 py-2 rounded-xl text-xs font-bold text-slate-700 bg-white border border-slate-200 hover:bg-slate-100 transition-colors cursor-pointer"
              >
                Close
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
