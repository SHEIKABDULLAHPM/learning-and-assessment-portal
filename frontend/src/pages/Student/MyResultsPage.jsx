import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  Trophy, CheckCircle2, XCircle, Clock, ArrowRight,
  BarChart3, Calendar, FileText
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { getMyResults, ASSESSMENT_STATUS, DIFFICULTY_BADGE } from '../../features/assessment/assessmentService';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import PageHeader from '../../components/common/PageHeader';
import { cn } from '../../lib/utils';

export default function MyResultsPage() {
  const { user } = useAuth();

  const { data: results = [], isLoading, isError } = useQuery({
    queryKey: ['my-results', user?.userId],
    queryFn: () => getMyResults(user?.userId),
    enabled: !!user?.userId,
  });

  if (isLoading) {
    return <LoadingSpinner message="Loading your results..." className="h-64" />;
  }

  if (isError) {
    return (
      <div className="text-center py-16">
        <XCircle className="h-12 w-12 text-red-300 mx-auto mb-4" />
        <p className="text-gray-500 font-medium">Failed to load results</p>
      </div>
    );
  }

  if (results.length === 0) {
    return (
      <div>
        <PageHeader
          variant="hero"
          eyebrow="Academic Progress"
          icon={BarChart3}
          title="My Results"
          subtitle="View all your assessment results in one place."
        />
        <div className="text-center py-16 bg-white rounded-2xl border border-dashed border-gray-300 mt-6">
          <div className="mx-auto h-16 w-16 rounded-2xl bg-indigo-50 flex items-center justify-center mb-4">
            <FileText className="h-8 w-8 text-indigo-300" />
          </div>
          <p className="text-gray-500 font-medium">No results yet</p>
          <p className="text-gray-400 text-sm mt-1">
            Complete an assessment to see your results here.
          </p>
          <Link
            to="/student/my-courses"
            className="inline-flex items-center gap-1.5 text-indigo-600 hover:text-indigo-800 font-medium mt-4"
          >
            Go to My Courses <ArrowRight className="h-4 w-4" />
          </Link>
        </div>
      </div>
    );
  }

  // Group results by assessment
  const groupedByAssessment = {};
  results.forEach((result) => {
    const key = result.assessment?.assessmentId || result.assessmentId;
    if (!groupedByAssessment[key]) {
      groupedByAssessment[key] = {
        assessment: result.assessment || { assessmentId: key, title: `Assessment #${key}` },
        results: [],
      };
    }
    groupedByAssessment[key].results.push(result);
  });

  const overallPassed = results.filter((r) => r.percentage >= (r.assessment?.passMarks || 100)).length;

  return (
    <div className="space-y-6 animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow="Academic Progress"
        icon={BarChart3}
        title="My Results"
        subtitle="View all your assessment results in one place."
      />

      {/* Summary stats */}
      <div className="grid grid-cols-3 gap-4">
        <div className="bg-white rounded-xl shadow-sm border border-gray-200 p-4 text-center">
          <p className="text-2xl font-bold text-gray-900">{results.length}</p>
          <p className="text-xs text-gray-500 mt-0.5">Total Results</p>
        </div>
        <div className="bg-white rounded-xl shadow-sm border border-gray-200 p-4 text-center">
          <p className="text-2xl font-bold text-emerald-600">{overallPassed}</p>
          <p className="text-xs text-gray-500 mt-0.5">Passed</p>
        </div>
        <div className="bg-white rounded-xl shadow-sm border border-gray-200 p-4 text-center">
          <p className="text-2xl font-bold text-red-500">{results.length - overallPassed}</p>
          <p className="text-xs text-gray-500 mt-0.5">Not Passed</p>
        </div>
      </div>

      {/* Results grouped by assessment */}
      <div className="space-y-4">
        {Object.values(groupedByAssessment).map(({ assessment, results: assessmentResults }) => {
          const latest = assessmentResults[0];
          const passed = latest?.percentage >= (latest?.assessment?.passMarks || 100);
          const catName = assessment.category?.name || assessment.type?.name || '';

          return (
            <div key={assessment.assessmentId} className="bg-white rounded-2xl shadow-sm border border-gray-200 overflow-hidden hover:shadow-md transition-shadow">
              <div className="p-5">
                <div className="flex items-start justify-between mb-3">
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center gap-3 flex-wrap">
                      <h3 className="font-semibold text-gray-900 truncate">
                        {assessment.title || `Assessment #${assessment.assessmentId}`}
                      </h3>
                      <span className={cn(
                        'inline-flex items-center gap-1.5 px-2.5 py-0.5 text-[11px] font-semibold rounded-full',
                        passed ? 'bg-emerald-100 text-emerald-700 border border-emerald-200' :
                        'bg-red-100 text-red-600 border border-red-100'
                      )}>
                        {passed ? 'Passed' : 'Not Passed'}
                      </span>
                      {catName && (
                        <span className="px-2 py-0.5 text-[11px] font-semibold bg-blue-50 text-blue-700 rounded-full border border-blue-100">
                          {catName}
                        </span>
                      )}
                    </div>
                  </div>
                  <Link
                    to={`/student/assessment/${assessment.assessmentId}/result`}
                    className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium text-indigo-600 hover:text-indigo-800 bg-indigo-50 hover:bg-indigo-100 rounded-lg transition-colors shrink-0"
                  >
                    View Details <ArrowRight className="h-3 w-3" />
                  </Link>
                </div>

                <div className="flex flex-wrap items-center gap-5 text-sm text-gray-500 mt-2">
                  <span className="inline-flex items-center gap-1.5 font-medium">
                    <Trophy className={cn('h-4 w-4', passed ? 'text-amber-500' : 'text-gray-400')} />
                    {latest?.percentage?.toFixed(1)}%
                  </span>
                  <span className="inline-flex items-center gap-1.5 font-medium">
                    <BarChart3 className="h-4 w-4 text-gray-400" />
                    {latest?.totalScore?.toFixed(1)} / {latest?.maxScore?.toFixed(1)}
                  </span>
                  {latest?.attemptNumber && (
                    <span className="inline-flex items-center gap-1.5 font-medium">
                      <FileText className="h-4 w-4 text-gray-400" />
                      Attempt {latest.attemptNumber}{latest.assessment?.attemptLimit ? ` / ${latest.assessment.attemptLimit}` : ''}
                    </span>
                  )}
                  {latest?.completedAt && (
                    <span className="inline-flex items-center gap-1.5 font-medium">
                      <Calendar className="h-4 w-4 text-gray-400" />
                      {new Date(latest.completedAt).toLocaleDateString('en-US', { year: 'numeric', month: 'short', day: 'numeric', timeZone: 'Asia/Kolkata' })}
                    </span>
                  )}
                </div>

                {/* Multiple attempts */}
                {assessmentResults.length > 1 && (
                  <div className="mt-3 pt-3 border-t border-gray-100">
                    <p className="text-xs text-gray-400 font-medium mb-2">
                      {assessmentResults.length} attempts
                    </p>
                    <div className="flex gap-2 overflow-x-auto pb-1">
                      {assessmentResults.sort((a, b) => (a.attemptNumber || 0) - (b.attemptNumber || 0)).map((r) => {
                        const rPassed = r.percentage >= (r.assessment?.passMarks || 100);
                        return (
                          <span
                            key={r.resultId}
                            className={cn(
                              'inline-flex items-center gap-1 px-2.5 py-1 text-[11px] font-semibold rounded-lg shrink-0',
                              rPassed ? 'bg-emerald-50 text-emerald-700 border border-emerald-100' :
                              'bg-red-50 text-red-600 border border-red-100'
                            )}
                          >
                            #{r.attemptNumber}: {r.percentage?.toFixed(1)}%
                          </span>
                        );
                      })}
                    </div>
                  </div>
                )}
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}
