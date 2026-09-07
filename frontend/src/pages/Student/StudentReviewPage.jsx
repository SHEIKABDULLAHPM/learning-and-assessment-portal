import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  FileCheck, ArrowLeft, Calendar, Clock, Target, Award,
  MessageSquare, CheckCircle2, XCircle, AlertCircle, BookOpen,
  Download
} from 'lucide-react';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import EmptyState from '../../components/ui/EmptyState';
import Badge from '../../components/ui/Badge';
import { cn, parseISTDate } from '../../lib/utils';

function formatDate(dateStr) {
  if (!dateStr) return '—';
  const d = parseISTDate(dateStr);
  if (isNaN(d.getTime())) return '—';
  return d.toLocaleDateString('en-IN', {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    timeZone: 'Asia/Kolkata',
  });
}

function formatTime(dateStr) {
  if (!dateStr) return '—';
  const d = parseISTDate(dateStr);
  if (isNaN(d.getTime())) return '—';
  return d.toLocaleTimeString('en-US', {
    hour: '2-digit',
    minute: '2-digit',
    timeZone: 'Asia/Kolkata',
  });
}

function ResultRow({ result }) {
  const passed = result.passed;
  const statusVariant = passed ? 'green' : 'red';
  const statusLabel = passed ? 'Passed' : 'Not Passed';

  const reviewVariant =
    result.codeReviewStatus === 'COMPLETED' ? 'green' :
    result.codeReviewStatus === 'PENDING' ? 'yellow' :
    result.codeReviewStatus === 'REQUESTED' ? 'orange' : 'gray';

  const reviewLabel =
    result.codeReviewStatus === 'COMPLETED' ? 'Reviewed' :
    result.codeReviewStatus === 'PENDING' ? 'Pending Review' :
    result.codeReviewStatus === 'REQUESTED' ? 'Requested' :
    result.codeReviewEligible ? 'Eligible' : '—';

  return (
    <tr className="border-b border-gray-100 hover:bg-gray-50/50 transition-colors">
      <td className="px-4 py-3">
        <div>
          <p className="text-sm font-semibold text-gray-900">
            {result.assessmentTitle || 'Assessment'}
          </p>
          <p className="text-xs text-gray-500 mt-0.5">
            {result.courseTitle || result.courseName || 'Course'}
            {result.levelTitle ? ` · ${result.levelTitle}` : ''}
          </p>
        </div>
      </td>
      <td className="px-4 py-3">
        <span className="text-xs text-gray-600">
          {result.categoryName || result.typeName || '—'}
        </span>
      </td>
      <td className="px-4 py-3">
        <div className="text-sm font-medium text-gray-900">
          {formatDate(result.completedAt)}
        </div>
        <div className="text-xs text-gray-500">
          {formatTime(result.completedAt)}
        </div>
      </td>
      <td className="px-4 py-3 text-center">
        <div className="text-sm font-bold text-gray-900">
          {result.totalScore != null ? result.totalScore.toFixed(1) : '—'}
        </div>
        <div className="text-[11px] text-gray-400">
          / {result.maxScore != null ? result.maxScore.toFixed(1) : '—'}
        </div>
      </td>
      <td className="px-4 py-3 text-center">
        <div className={cn('text-sm font-bold', passed ? 'text-emerald-600' : 'text-red-500')}>
          {result.percentage != null ? `${result.percentage.toFixed(0)}%` : '—'}
        </div>
        <div className="text-[11px] text-gray-400">
          Pass: {result.passMarks != null ? `${result.passMarks}%` : '—'}
        </div>
      </td>
      <td className="px-4 py-3 text-center">
        <Badge variant={statusVariant}>{statusLabel}</Badge>
      </td>
      <td className="px-4 py-3 text-center">
        {reviewVariant !== 'gray' ? (
          <Badge variant={reviewVariant}>{reviewLabel}</Badge>
        ) : (
          <span className="text-xs text-gray-400">{reviewLabel}</span>
        )}
      </td>
      <td className="px-4 py-3">
        <Link
          to={`/student/assessment/${result.assessmentId}/result`}
          className="text-xs font-medium text-indigo-600 hover:text-indigo-800"
        >
          View
        </Link>
      </td>
    </tr>
  );
}

export default function StudentReviewPage() {
  const { data: myCourses = [], isLoading: coursesLoading, isError: coursesError } = useQuery({
    queryKey: ['my-courses'],
    queryFn: () => api.get('/student/my-courses').then(r => r.data),
  });

  // Fetch assessment results for all enrolled courses
  const { data: allResults = [], isLoading: resultsLoading, isError: resultsError } = useQuery({
    queryKey: ['student-review-results'],
    queryFn: async () => {
      try {
        const res = await api.get('/assessments/my-results');
        return Array.isArray(res.data) ? res.data : [];
      } catch {
        return [];
      }
    },
  });

  const isLoading = coursesLoading || resultsLoading;
  const isError = coursesError || resultsError;

  if (isLoading) {
    return <LoadingSpinner message="Loading review data..." className="h-64" />;
  }

  if (isError) {
    return (
      <div className="p-8 text-center">
        <EmptyState icon={FileCheck} title="Unable to load review data" description="Please try again later." />
      </div>
    );
  }

  const hasResults = allResults.length > 0;

  return (
    <div className="animate-fadeIn">
      {/* Header */}
      <div className="mb-6">
        <Link to="/student/my-courses" className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 mb-4 transition-colors">
          <ArrowLeft className="h-4 w-4 mr-1.5" /> My Courses
        </Link>
        <h1 className="text-2xl font-bold text-gray-900">Assessment Review</h1>
        <p className="text-sm text-gray-500 mt-1">View your assessment results, scores, and instructor feedback.</p>
      </div>

      {!hasResults ? (
        <EmptyState
          icon={FileCheck}
          title="No assessment results yet"
          description="Complete an assessment to see your results and review here."
          action={
            <Link to="/student/my-courses" className="mt-4 inline-flex items-center gap-2 text-indigo-600 hover:text-indigo-800 font-medium">
              Go to My Courses <ArrowLeft className="h-4 w-4 rotate-180" />
            </Link>
          }
        />
      ) : (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          {/* Desktop table */}
          <div className="hidden md:block overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr className="bg-slate-50 border-b border-gray-200">
                  <th className="text-left px-4 py-3 font-semibold text-gray-600">Assessment</th>
                  <th className="text-left px-4 py-3 font-semibold text-gray-600">Type</th>
                  <th className="text-left px-4 py-3 font-semibold text-gray-600">Date</th>
                  <th className="text-center px-4 py-3 font-semibold text-gray-600">Score</th>
                  <th className="text-center px-4 py-3 font-semibold text-gray-600">Percentage</th>
                  <th className="text-center px-4 py-3 font-semibold text-gray-600">Status</th>
                  <th className="text-center px-4 py-3 font-semibold text-gray-600">Review</th>
                  <th className="text-center px-4 py-3 font-semibold text-gray-600">Details</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-100">
                {allResults.map((result, idx) => (
                  <ResultRow key={result.resultId || idx} result={result} />
                ))}
              </tbody>
            </table>
          </div>

          {/* Mobile cards */}
          <div className="md:hidden divide-y divide-gray-100">
            {allResults.map((result, idx) => {
              const passed = result.passed;
              return (
                <div key={result.resultId || idx} className="p-4 space-y-2">
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <p className="text-sm font-semibold text-gray-900 truncate">
                        {result.assessmentTitle || 'Assessment'}
                      </p>
                      <p className="text-xs text-gray-500">
                        {result.courseTitle || result.courseName || 'Course'}
                        {result.levelTitle ? ` · ${result.levelTitle}` : ''}
                      </p>
                    </div>
                    <Badge variant={passed ? 'green' : 'red'}>
                      {passed ? 'Passed' : 'Not Passed'}
                    </Badge>
                  </div>
                  <div className="grid grid-cols-3 gap-2 text-xs">
                    <div>
                      <span className="text-gray-400">Date</span>
                      <p className="font-medium text-gray-700">{formatDate(result.completedAt)}</p>
                    </div>
                    <div>
                      <span className="text-gray-400">Score</span>
                      <p className="font-medium text-gray-700">
                        {result.totalScore != null ? result.totalScore.toFixed(1) : '—'} / {result.maxScore != null ? result.maxScore.toFixed(1) : '—'}
                      </p>
                    </div>
                    <div>
                      <span className="text-gray-400">Pass %</span>
                      <p className="font-medium text-gray-700">
                        {result.passMarks != null ? `${result.passMarks}%` : '—'}
                      </p>
                    </div>
                  </div>
                  <Link
                    to={`/student/assessment/${result.assessmentId}/result`}
                    className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-800"
                  >
                    View Details →
                  </Link>
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}
