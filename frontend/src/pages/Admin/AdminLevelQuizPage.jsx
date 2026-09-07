import { useParams, Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  HelpCircle, ChevronRight,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Badge from '../../components/ui/Badge';
import { getAdminCourse, getCourseLevels } from '../../features/admin/adminService';
import api from '../../lib/axios';

export default function AdminLevelQuizPage() {
  const { courseId, levelId } = useParams();

  const { data: course, isLoading: loadingCourse } = useQuery({
    queryKey: ['admin-course', courseId],
    queryFn: () => getAdminCourse(courseId),
  });

  const { data: levels = [], isLoading: loadingLevels } = useQuery({
    queryKey: ['admin-course-levels', courseId],
    queryFn: () => getCourseLevels(courseId),
  });

  const { data: quizData, isLoading: loadingQuiz } = useQuery({
    queryKey: ['admin-level-quiz', courseId],
    queryFn: async () => {
      try {
        const res = await api.get(`/courses/${courseId}/modules`);
        const modules = res.data || [];
        // Find module linked to this level
        const linkedModule = modules.find((m) => m.level?.levelId === Number(levelId));
        if (!linkedModule) return null;
        // Get quizzes for this module
        const quizRes = await api.get(`/modules/${linkedModule.moduleId}/quizzes`);
        return { module: linkedModule, quizzes: quizRes.data || [] };
      } catch {
        return null;
      }
    },
  });

  const level = levels.find((l) => String(l.levelId) === String(levelId));

  if (loadingCourse || loadingLevels || loadingQuiz) return <LoadingSpinner message="Loading quiz configuration..." className="h-64" />;
  if (!course || !level) return (
    <div className="flex flex-col items-center justify-center py-20 text-center">
      <p className="text-sm font-medium text-red-500">Level not found.</p>
    </div>
  );

  const quizzes = quizData?.quizzes || [];
  const linkedModule = quizData?.module;

  return (
    <div>
      {/* Breadcrumbs */}
      <div className="flex items-center gap-2 text-sm text-gray-500 mb-4 flex-wrap">
        <Link to="/admin/courses" className="hover:text-indigo-600 transition-colors">Courses</Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link to={`/admin/courses/${courseId}`} className="hover:text-indigo-600 transition-colors truncate max-w-[200px]">
          {course.title}
        </Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link to={`/admin/courses/${courseId}/levels/${levelId}`} className="hover:text-indigo-600 transition-colors">
          Level {level.levelNumber}
        </Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <span className="text-gray-900 font-medium">Quiz</span>
      </div>

      <PageHeader
        variant="hero"
        eyebrow="Level Quiz"
        title={`Level ${level.levelNumber} — Quiz`}
        subtitle={`Quiz configuration for "${level.title}"`}
        backTo={`/admin/courses/${courseId}/levels/${levelId}`}
        backLabel="Back to Level"
        icon={HelpCircle}
      />

      {/* Quiz Settings Summary */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6 mb-6">
        <h2 className="text-base font-semibold text-gray-900 mb-4">Quiz Settings</h2>
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
          <div className="text-center p-3 rounded-xl bg-gray-50">
            <p className="text-lg font-bold text-gray-900">{level.quizPassPercent}%</p>
            <p className="text-xs text-gray-500 mt-0.5">Pass Mark</p>
          </div>
          <div className="text-center p-3 rounded-xl bg-gray-50">
            <p className="text-lg font-bold text-gray-900">{level.attemptLimit ?? '∞'}</p>
            <p className="text-xs text-gray-500 mt-0.5">Max Attempts</p>
          </div>
          <div className="text-center p-3 rounded-xl bg-gray-50">
            <p className="text-lg font-bold text-gray-900">{quizzes.length}</p>
            <p className="text-xs text-gray-500 mt-0.5">Quizzes</p>
          </div>
          <div className="text-center p-3 rounded-xl bg-gray-50">
            <p className="text-lg font-bold text-gray-900">
              {quizzes.reduce((acc, q) => acc + (q.questions?.length || 0), 0)}
            </p>
            <p className="text-xs text-gray-500 mt-0.5">Questions</p>
          </div>
        </div>
      </div>

      {/* Quiz List */}
      {quizzes.length > 0 ? (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100">
            <h2 className="text-base font-semibold text-gray-900">
              {linkedModule?.title ? `Module: ${linkedModule.title}` : 'Quizzes'}
            </h2>
          </div>
          <div className="divide-y divide-gray-50">
            {quizzes.map((quiz) => (
              <div key={quiz.quizId} className="px-6 py-4 hover:bg-gray-50/50 transition-colors">
                <div className="flex items-center gap-3">
                  <div className="h-9 w-9 rounded-lg bg-violet-50 flex items-center justify-center shrink-0">
                    <HelpCircle className="h-4.5 w-4.5 text-violet-600" />
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="text-sm font-semibold text-gray-900">{quiz.title}</p>
                    {quiz.description && (
                      <p className="text-xs text-gray-500 mt-0.5 truncate">{quiz.description}</p>
                    )}
                  </div>
                  <div className="flex items-center gap-2 shrink-0">
                    <Badge variant="indigo">{quiz.questions?.length || 0} questions</Badge>
                    {quiz.questionsPerAttempt ? (
                      <Badge variant="purple">{quiz.questionsPerAttempt} per attempt</Badge>
                    ) : (
                      <Badge variant="gray">All per attempt</Badge>
                    )}
                  </div>
                </div>
              </div>
            ))}
          </div>
        </div>
      ) : (
        <div className="bg-white rounded-2xl border border-gray-200 p-12 text-center">
          <HelpCircle className="h-12 w-12 mx-auto text-gray-300 mb-3" />
          <h3 className="text-base font-semibold text-gray-700">No quizzes linked to this level</h3>
          <p className="text-sm text-gray-500 mt-1 max-w-sm mx-auto">
            Quizzes are created and managed by the assigned instructor through the Instructor workspace.
          </p>
        </div>
      )}

      {/* Info Banner */}
      <div className="mt-6 bg-violet-50 border border-violet-100 rounded-xl p-4">
        <p className="text-sm text-violet-800">
          <strong>Note:</strong> Quiz creation and question management is handled by the assigned instructor.
          Admin configures the level settings (pass mark, attempt limit) that govern quiz behavior.
        </p>
      </div>
    </div>
  );
}
