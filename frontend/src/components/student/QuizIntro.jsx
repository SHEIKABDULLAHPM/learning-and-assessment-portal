import { Link } from 'react-router-dom';
import { HelpCircle, ArrowLeft, Clock, BookOpen, BarChart2, ShieldCheck } from 'lucide-react';

/**
 * Quiz intro screen displayed before the student starts the quiz.
 *
 * @param {{
 *   courseId: string,
 *   quiz: { title?: string, description?: string, questions: object[] },
 *   previousAttempts: object[],
 *   onStart: () => void,
 *   alreadyPassed: boolean,
 * }} props
 */
export default function QuizIntro({ courseId, quiz, previousAttempts, onStart, alreadyPassed = false }) {
  const questions = quiz?.questions || [];
  const bestAttempt =
    previousAttempts.length > 0
      ? previousAttempts.reduce((best, a) => (a.percentage > best.percentage ? a : best), previousAttempts[0])
      : null;

  return (
    <div className="min-h-screen bg-gray-50 flex items-center justify-center p-4">
      <div className="max-w-lg w-full">
        <div className="bg-white rounded-2xl shadow-sm border border-gray-200 overflow-hidden">
          {/* Header */}
          <div className="bg-gray-900 p-8 text-center text-white">
            <div className="bg-white/10 w-16 h-16 rounded-2xl flex items-center justify-center mx-auto mb-4">
              <HelpCircle className="h-8 w-8" />
            </div>
            <h1 className="text-2xl font-bold">{quiz.title || 'Module Quiz'}</h1>
            <p className="text-gray-400 mt-2 text-sm">{quiz.description || 'Test your knowledge'}</p>
          </div>

          {/* Quiz info */}
          <div className="p-6 space-y-4">
            <div className="grid grid-cols-2 gap-4">
              <div className="bg-gray-50 rounded-xl p-4 text-center">
                <BookOpen className="h-5 w-5 text-gray-500 mx-auto mb-1" />
                <p className="text-2xl font-bold text-gray-800">{questions.length}</p>
                <p className="text-xs text-gray-500">Questions</p>
              </div>
              <div className="bg-gray-50 rounded-xl p-4 text-center">
                <Clock className="h-5 w-5 text-gray-500 mx-auto mb-1" />
                <p className="text-2xl font-bold text-gray-800">~{questions.length * 2}</p>
                <p className="text-xs text-gray-500">Minutes</p>
              </div>
            </div>

            {/* Previous attempts summary */}
            {previousAttempts.length > 0 && bestAttempt && (
              <div className="border border-gray-200 rounded-xl p-4">
                <h3 className="text-sm font-semibold text-gray-700 mb-3 flex items-center gap-2">
                  <BarChart2 className="h-4 w-4" /> Previous Attempts
                </h3>
                <div className="grid grid-cols-3 gap-3 text-center">
                  <div>
                    <p className="text-xl font-bold text-gray-800">{previousAttempts.length}</p>
                    <p className="text-xs text-gray-500">Attempts</p>
                  </div>
                  <div>
                    <p className="text-xl font-bold text-gray-800">{bestAttempt.percentage}%</p>
                    <p className="text-xs text-gray-500">Best Score</p>
                  </div>
                  <div>
                    <p className="text-xl font-bold text-gray-800">
                      {bestAttempt.score}/{bestAttempt.totalMarks}
                    </p>
                    <p className="text-xs text-gray-500">Best Result</p>
                  </div>
                </div>
              </div>
            )}

            {/* Locked banner when already passed */}
            {alreadyPassed && (
              <div className="bg-green-50 border border-green-200 rounded-xl p-4 flex items-start gap-3">
                <ShieldCheck className="h-5 w-5 text-green-600 shrink-0 mt-0.5" />
                <div>
                  <h3 className="text-sm font-semibold text-green-800">Quiz Passed</h3>
                  <p className="text-xs text-green-600 mt-0.5">
                    You have successfully passed this quiz. Reattempt is not allowed.
                  </p>
                </div>
              </div>
            )}

            <div className="bg-gray-50 border border-gray-200 rounded-xl p-4">
              <h3 className="text-sm font-semibold text-gray-700 mb-2">Instructions</h3>
              <ul className="text-xs text-gray-500 space-y-1.5">
                <li>• Read each question carefully before selecting an answer.</li>
                <li>• Results will be shown immediately after submission.</li>
                {!alreadyPassed && (
                  <li>• You can retry the quiz until you pass. Once passed, the quiz is locked.</li>
                )}
              </ul>
            </div>

            <div className="flex gap-3 pt-2">
              <Link
                to={`/student/courses/${courseId}/learn`}
                className="flex-1 px-4 py-3 border border-gray-200 text-gray-700 rounded-xl hover:bg-gray-50 font-medium text-center text-sm transition-colors"
              >
                <ArrowLeft className="h-4 w-4 inline mr-1" /> Back
              </Link>
              {!alreadyPassed && (
                <button
                  onClick={onStart}
                  className="flex-1 px-4 py-3 bg-gray-900 text-white rounded-xl hover:bg-gray-800 font-semibold text-sm transition-colors"
                >
                  {previousAttempts.length > 0 ? 'Retake Quiz' : 'Start Quiz'}
                </button>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
