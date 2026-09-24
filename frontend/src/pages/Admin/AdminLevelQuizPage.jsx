import { useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  HelpCircle, ChevronRight, Globe, EyeOff, Settings2, Trash2,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Badge from '../../components/ui/Badge';
import QuizQuestionsManager from '../../components/quiz/QuizQuestionsManager';
import QuizSettingsModal from '../../components/quiz/QuizSettingsModal';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import toast from 'react-hot-toast';
import { getAdminCourse, getCourseLevels } from '../../features/admin/adminService';
import api from '../../lib/axios';

export default function AdminLevelQuizPage() {
  const { courseId, levelId } = useParams();
  const queryClient = useQueryClient();
  const [editingQuiz, setEditingQuiz] = useState(null);
  const [deletingQuiz, setDeletingQuiz] = useState(null);

  const { data: course, isLoading: loadingCourse } = useQuery({
    queryKey: ['admin-course', courseId],
    queryFn: () => getAdminCourse(courseId),
  });

  const { data: levels = [], isLoading: loadingLevels } = useQuery({
    queryKey: ['admin-course-levels', courseId],
    queryFn: () => getCourseLevels(courseId),
  });

  const { data: quizzes = [], isLoading: loadingQuiz } = useQuery({
    queryKey: ['admin-level-quiz', courseId, levelId],
    queryFn: () => api.get(`/instructor/levels/${levelId}/quiz`).then((res) => res.data || []),
    enabled: !!levelId,
  });

  const level = levels.find((l) => String(l.levelId) === String(levelId));

  const invalidateAll = () => {
    queryClient.invalidateQueries({ queryKey: ['admin-level-quiz'] });
    queryClient.invalidateQueries({ queryKey: ['instructor-level-quiz'] });
    queryClient.invalidateQueries({ queryKey: ['course-levels'] });
    queryClient.invalidateQueries({ queryKey: ['student-quiz-start'] });
    queryClient.invalidateQueries({ queryKey: ['level-quiz'] });
    queryClient.invalidateQueries({ queryKey: ['course-player'] });
    queryClient.invalidateQueries({ queryKey: ['assessment-unlock'] });
  };

  const togglePublishQuiz = async (quiz) => {
    try {
      const newStatus = !(quiz.published !== false);
      await api.patch(`/instructor/levels/${levelId}/quiz/${quiz.quizId}/publish`, null, {
        params: { published: newStatus },
      });
      toast.success(newStatus ? 'Quiz published! Visible in Student Portal.' : 'Quiz unpublished (draft mode).');
      invalidateAll();
    } catch (err) {
      console.error('Failed to toggle publish:', err);
      toast.error('Failed to update quiz publish status.');
    }
  };

  const handleDeleteQuiz = async () => {
    try {
      await api.delete(`/instructor/levels/${levelId}/quiz/${deletingQuiz.quizId}`);
      toast.success('Overall quiz deleted.');
      invalidateAll();
      setDeletingQuiz(null);
    } catch (err) {
      toast.error('Failed to delete overall quiz.');
    }
  };

  if (loadingCourse || loadingLevels || loadingQuiz) return <LoadingSpinner message="Loading quiz configuration..." className="h-64" />;
  if (!course || !level) return (
    <div className="flex flex-col items-center justify-center py-20 text-center">
      <p className="text-sm font-medium text-red-500">Level not found.</p>
    </div>
  );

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
            <h2 className="text-base font-semibold text-gray-900">Overall Quiz</h2>
          </div>
          <div className="divide-y divide-gray-50">
            {quizzes.map((quiz) => {
              const isPub = quiz.published !== false;
              return (
              <div key={quiz.quizId}>
                <div className="px-6 py-4 hover:bg-gray-50/50 transition-colors">
                  <div className="flex items-center gap-3">
                    <div className="h-9 w-9 rounded-lg bg-violet-50 flex items-center justify-center shrink-0">
                      <HelpCircle className="h-4.5 w-4.5 text-violet-600" />
                    </div>
                    <div className="flex-1 min-w-0">
                      <div className="flex items-center gap-2 flex-wrap">
                        <p className="text-sm font-semibold text-gray-900">{quiz.title}</p>
                        <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold border ${
                          isPub
                            ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                            : 'bg-amber-50 text-amber-700 border-amber-200'
                        }`}>
                          {isPub ? (
                            <><Globe className="h-3 w-3" /> Published</>
                          ) : (
                            <><EyeOff className="h-3 w-3" /> Draft (Hidden)</>
                          )}
                        </span>
                      </div>
                      {quiz.description && (
                        <p className="text-xs text-gray-500 mt-0.5 truncate">{quiz.description}</p>
                      )}
                    </div>
                    <div className="flex items-center gap-2 shrink-0 flex-wrap">
                      <Badge variant="indigo">{quiz.questions?.length || 0} questions</Badge>
                      <Badge variant="gray">{quiz.marksPerQuestion || 1} mark/q</Badge>
                      <Badge variant="purple" title="Level Quiz Pass % — the authoritative pass threshold for progression">
                        {level.quizPassPercent ?? quiz.passingPercentage ?? 50}% pass
                      </Badge>
                      {quiz.questionsPerAttempt ? (
                        <Badge variant="purple">{quiz.questionsPerAttempt} per attempt</Badge>
                      ) : (
                        <Badge variant="gray">All per attempt</Badge>
                      )}
                      {quiz.durationMinutes > 0 && (
                        <Badge variant="yellow">{quiz.durationMinutes} min</Badge>
                      )}
                      <button
                        type="button"
                        onClick={() => setEditingQuiz(quiz)}
                        className="p-1.5 rounded-lg text-gray-400 hover:text-indigo-600 hover:bg-indigo-50"
                        title="Edit quiz settings (title, QPA, marks, pass %, duration, publish status)"
                      >
                        <Settings2 className="h-4 w-4" />
                      </button>
                      <button
                        type="button"
                        onClick={() => togglePublishQuiz(quiz)}
                        className={`px-2.5 py-1 text-xs font-semibold rounded-lg border transition-colors ${
                          isPub
                            ? 'text-amber-700 bg-amber-50 hover:bg-amber-100 border-amber-200'
                            : 'text-emerald-700 bg-emerald-50 hover:bg-emerald-100 border-emerald-200'
                        }`}
                        title={isPub ? 'Unpublish quiz (hide from students)' : 'Publish quiz (visible to students)'}
                      >
                        {isPub ? 'Unpublish' : 'Publish'}
                      </button>
                      <button
                        type="button"
                        onClick={() => setDeletingQuiz(quiz)}
                        className="p-1.5 rounded-lg text-gray-400 hover:text-red-500 hover:bg-red-50"
                        title="Delete overall quiz"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  </div>
                </div>
                <QuizQuestionsManager levelId={levelId} quiz={quiz} onChanged={invalidateAll} />
              </div>
              );
            })}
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
          <strong>Note:</strong> Quiz creation and uploads are handled through the Instructor workspace, and the
          assigned instructor owns quiz settings. Admins can review, edit settings, publish/unpublish, and delete
          this level&rsquo;s overall quiz, and manage its question pool here (add, edit, delete individual questions).
        </p>
      </div>

      {editingQuiz && (
        <QuizSettingsModal
          levelId={levelId}
          quiz={editingQuiz}
          levelPassPercent={level.quizPassPercent}
          onClose={() => setEditingQuiz(null)}
          onChanged={invalidateAll}
        />
      )}

      <ConfirmDialog
        isOpen={!!deletingQuiz}
        onClose={() => setDeletingQuiz(null)}
        onConfirm={handleDeleteQuiz}
        title="Delete Overall Quiz"
        message={
          <p>
            Are you sure you want to delete &ldquo;<span className="font-semibold">{deletingQuiz?.title}</span>&rdquo;
            and all its questions? This cannot be undone.
          </p>
        }
        confirmLabel="Delete"
        variant="danger"
      />
    </div>
  );
}
