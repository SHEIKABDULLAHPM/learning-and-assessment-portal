<<<<<<< Updated upstream
import { useParams, Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { ArrowLeft, Trophy, Users, Star, BarChart3 } from 'lucide-react';
import { getAssessmentResults } from '../../features/assessment/assessmentService';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';

export default function AssessmentResultsPage() {
  const { assessmentId } = useParams();

  const { data: assessment } = useQuery({
    queryKey: ['assessment-detail', assessmentId],
    queryFn: async () => {
      const res = await api.get(`/assessments/${assessmentId}`);
      return res.data;
    },
  });

  const { data: results = [], isLoading } = useQuery({
    queryKey: ['assessment-results', assessmentId],
    queryFn: () => getAssessmentResults(assessmentId),
  });

  const avgPercentage = results.length > 0
    ? results.reduce((sum, r) => sum + (r.percentage || 0), 0) / results.length
    : 0;

  const eligibleCount = results.filter((r) => r.codeReviewEligible).length;

  if (isLoading) {
    return <LoadingSpinner message="Loading results..." className="h-64" />;
  }

  return (
    <div className="space-y-6">
      <div>
        <Link
          to="/instructor/assessments"
          className="inline-flex items-center text-sm text-gray-500 hover:text-gray-900 mb-4"
        >
          <ArrowLeft className="h-4 w-4 mr-1" /> Back to Assessments
        </Link>
        <h1 className="text-2xl font-bold text-gray-900">Assessment Results</h1>
        {assessment && (
          <p className="text-gray-500 mt-1">{assessment.title}</p>
        )}
      </div>

      {/* Summary */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <Users className="h-5 w-5 text-blue-500 mx-auto mb-1" />
          <p className="text-2xl font-bold text-gray-900">{results.length}</p>
          <p className="text-xs text-gray-500">Submissions</p>
        </div>
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <BarChart3 className="h-5 w-5 text-green-500 mx-auto mb-1" />
          <p className="text-2xl font-bold text-gray-900">{avgPercentage.toFixed(1)}%</p>
          <p className="text-xs text-gray-500">Average Score</p>
        </div>
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <Trophy className="h-5 w-5 text-yellow-500 mx-auto mb-1" />
          <p className="text-2xl font-bold text-gray-900">
            {results.length > 0 ? Math.max(...results.map((r) => r.percentage || 0)).toFixed(0) : 0}%
          </p>
          <p className="text-xs text-gray-500">Highest Score</p>
        </div>
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <Star className="h-5 w-5 text-purple-500 mx-auto mb-1" />
          <p className="text-2xl font-bold text-gray-900">{eligibleCount}</p>
          <p className="text-xs text-gray-500">Code Review Eligible</p>
        </div>
      </div>

      {/* Results Table */}
      {results.length === 0 ? (
        <div className="text-center py-16 bg-white rounded-xl border border-gray-200">
          <Trophy className="h-10 w-10 text-gray-300 mx-auto mb-3" />
          <p className="text-gray-500">No results yet.</p>
        </div>
      ) : (
        <div className="bg-white rounded-xl border border-gray-200 overflow-hidden">
          <table className="w-full">
            <thead className="bg-gray-50 border-b border-gray-200">
              <tr>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Rank</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Student</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Score</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Percentage</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Review</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-100">
              {[...results]
                .sort((a, b) => (b.percentage || 0) - (a.percentage || 0))
                .map((r, idx) => (
                  <tr key={r.resultId} className="hover:bg-gray-50">
                    <td className="px-5 py-3 text-sm">
                      {idx === 0 && results.length > 1 ? (
                        <span className="text-yellow-500 font-bold">🏆 1</span>
                      ) : (
                        <span className="text-gray-400">{idx + 1}</span>
                      )}
                    </td>
                    <td className="px-5 py-3">
                      <div className="flex items-center gap-2">
                        <div className="h-8 w-8 rounded-full bg-blue-100 flex items-center justify-center">
                          <span className="text-xs font-semibold text-blue-600">
                            {(r.studentName || r.studentEmail || 'S').charAt(0).toUpperCase()}
                          </span>
                        </div>
                        <div>
                          <p className="text-sm font-medium text-gray-900">{r.studentName || 'Student'}</p>
                          <p className="text-xs text-gray-400">{r.studentEmail}</p>
                        </div>
                      </div>
                    </td>
                    <td className="px-5 py-3 text-sm font-medium text-gray-900">
                      {r.totalScore}/{r.maxScore}
                    </td>
                    <td className="px-5 py-3">
                      <div className="flex items-center gap-2">
                        <div className="flex-1 h-2 bg-gray-200 rounded-full max-w-25">
                          <div
                            className={`h-2 rounded-full ${
                              r.percentage >= 90 ? 'bg-green-500' :
                              r.percentage >= 70 ? 'bg-blue-500' :
                              r.percentage >= 50 ? 'bg-yellow-500' : 'bg-red-500'
                            }`}
                            style={{ width: `${Math.min(r.percentage || 0, 100)}%` }}
                          />
                        </div>
                        <span className="text-sm font-medium text-gray-700">{r.percentage?.toFixed(1)}%</span>
                      </div>
                    </td>
                    <td className="px-5 py-3">
                      {r.codeReviewEligible ? (
                        <span className="inline-flex items-center gap-1 px-2 py-0.5 text-xs font-semibold rounded-full bg-green-100 text-green-700">
                          <Star className="h-3 w-3" /> Eligible
                        </span>
                      ) : (
                        <span className="text-xs text-gray-400">—</span>
                      )}
                    </td>
                  </tr>
                ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
=======
import { useParams, Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { ArrowLeft, Trophy, Users, Star, BarChart3 } from 'lucide-react';
import { getAssessmentResults } from '../../features/assessment/assessmentService';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';

export default function AssessmentResultsPage() {
  const { assessmentId } = useParams();

  const { data: assessment } = useQuery({
    queryKey: ['assessment-detail', assessmentId],
    queryFn: async () => {
      const res = await api.get(`/assessments/${assessmentId}`);
      return res.data;
    },
  });

  const { data: results = [], isLoading } = useQuery({
    queryKey: ['assessment-results', assessmentId],
    queryFn: () => getAssessmentResults(assessmentId),
  });

  const avgPercentage = results.length > 0
    ? results.reduce((sum, r) => sum + (r.percentage || 0), 0) / results.length
    : 0;

  const eligibleCount = results.filter((r) => r.codeReviewEligible).length;

  if (isLoading) {
    return <LoadingSpinner message="Loading results..." className="h-64" />;
  }

  return (
    <div className="space-y-6">
      <div>
        <Link
          to="/instructor/assessments"
          className="inline-flex items-center text-sm text-gray-500 hover:text-gray-900 mb-4"
        >
          <ArrowLeft className="h-4 w-4 mr-1" /> Back to Assessments
        </Link>
        <h1 className="text-2xl font-bold text-gray-900">Assessment Results</h1>
        {assessment && (
          <p className="text-gray-500 mt-1">{assessment.title}</p>
        )}
      </div>

      {/* Summary */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <Users className="h-5 w-5 text-blue-500 mx-auto mb-1" />
          <p className="text-2xl font-bold text-gray-900">{results.length}</p>
          <p className="text-xs text-gray-500">Submissions</p>
        </div>
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <BarChart3 className="h-5 w-5 text-green-500 mx-auto mb-1" />
          <p className="text-2xl font-bold text-gray-900">{avgPercentage.toFixed(1)}%</p>
          <p className="text-xs text-gray-500">Average Score</p>
        </div>
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <Trophy className="h-5 w-5 text-yellow-500 mx-auto mb-1" />
          <p className="text-2xl font-bold text-gray-900">
            {results.length > 0 ? Math.max(...results.map((r) => r.percentage || 0)).toFixed(0) : 0}%
          </p>
          <p className="text-xs text-gray-500">Highest Score</p>
        </div>
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <Star className="h-5 w-5 text-purple-500 mx-auto mb-1" />
          <p className="text-2xl font-bold text-gray-900">{eligibleCount}</p>
          <p className="text-xs text-gray-500">Code Review Eligible</p>
        </div>
      </div>

      {/* Results Table */}
      {results.length === 0 ? (
        <div className="text-center py-16 bg-white rounded-xl border border-gray-200">
          <Trophy className="h-10 w-10 text-gray-300 mx-auto mb-3" />
          <p className="text-gray-500">No results yet.</p>
        </div>
      ) : (
        <div className="bg-white rounded-xl border border-gray-200 overflow-hidden">
          <table className="w-full">
            <thead className="bg-gray-50 border-b border-gray-200">
              <tr>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Rank</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Student</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Score</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Percentage</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Review</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-100">
              {[...results]
                .sort((a, b) => (b.percentage || 0) - (a.percentage || 0))
                .map((r, idx) => (
                  <tr key={r.resultId} className="hover:bg-gray-50">
                    <td className="px-5 py-3 text-sm">
                      {idx === 0 && results.length > 1 ? (
                        <span className="text-yellow-500 font-bold">🏆 1</span>
                      ) : (
                        <span className="text-gray-400">{idx + 1}</span>
                      )}
                    </td>
                    <td className="px-5 py-3">
                      <div className="flex items-center gap-2">
                        <div className="h-8 w-8 rounded-full bg-blue-100 flex items-center justify-center">
                          <span className="text-xs font-semibold text-blue-600">
                            {(r.studentName || r.studentEmail || 'S').charAt(0).toUpperCase()}
                          </span>
                        </div>
                        <div>
                          <p className="text-sm font-medium text-gray-900">{r.studentName || 'Student'}</p>
                          <p className="text-xs text-gray-400">{r.studentEmail}</p>
                        </div>
                      </div>
                    </td>
                    <td className="px-5 py-3 text-sm font-medium text-gray-900">
                      {r.totalScore}/{r.maxScore}
                    </td>
                    <td className="px-5 py-3">
                      <div className="flex items-center gap-2">
                        <div className="flex-1 h-2 bg-gray-200 rounded-full max-w-25">
                          <div
                            className={`h-2 rounded-full ${
                              r.percentage >= 90 ? 'bg-green-500' :
                              r.percentage >= 70 ? 'bg-blue-500' :
                              r.percentage >= 50 ? 'bg-yellow-500' : 'bg-red-500'
                            }`}
                            style={{ width: `${Math.min(r.percentage || 0, 100)}%` }}
                          />
                        </div>
                        <span className="text-sm font-medium text-gray-700">{r.percentage?.toFixed(1)}%</span>
                      </div>
                    </td>
                    <td className="px-5 py-3">
                      {r.codeReviewEligible ? (
                        <span className="inline-flex items-center gap-1 px-2 py-0.5 text-xs font-semibold rounded-full bg-green-100 text-green-700">
                          <Star className="h-3 w-3" /> Eligible
                        </span>
                      ) : (
                        <span className="text-xs text-gray-400">—</span>
                      )}
                    </td>
                  </tr>
                ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
>>>>>>> Stashed changes
