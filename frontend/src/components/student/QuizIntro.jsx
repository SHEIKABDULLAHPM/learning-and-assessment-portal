import { Link } from 'react-router-dom';
import { HelpCircle, ArrowLeft, Clock, BookOpen, BarChart2, ShieldCheck, TrendingUp, Shuffle } from 'lucide-react';
import Button, { buttonVariants } from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import { cn } from '../../lib/utils';

/**
 * Quiz intro screen displayed before the student starts the quiz.
 *
 * @param {{
 *   courseId: string,
 *   quiz: { title?: string, description?: string, questions: object[], questionsPerAttempt?: number, poolSize?: number, durationMinutes?: number },
 *   previousAttempts: object[],
 *   onStart: () => void,
 *   alreadyPassed: boolean,
 * }} props
 */
export default function QuizIntro({ courseId, quiz, previousAttempts, onStart, alreadyPassed = false }) {
  const questions = quiz?.questions || [];
  const qpa = quiz?.questionsPerAttempt;
  const poolSize = quiz?.poolSize ?? questions.length;
  const duration = quiz?.durationMinutes > 0 ? quiz.durationMinutes : 0;
  const bestAttempt =
    previousAttempts.length > 0
      ? previousAttempts.reduce((best, a) => (a.percentage > best.percentage ? a : best), previousAttempts[0])
      : null;

  return (
    <div className="min-h-screen bg-slate-50 flex items-center justify-center p-4">
      <div className="max-w-lg w-full animate-fadeIn">
        <div className="bg-white rounded-2xl shadow-xl shadow-gray-200/60 border border-gray-200 overflow-hidden">
          {/* Header */}
          <div className="bg-gradient-to-br from-indigo-600 to-violet-700 p-8 text-center text-white">
            <div className="bg-white/15 backdrop-blur-sm w-16 h-16 rounded-2xl flex items-center justify-center mx-auto mb-4 shadow-lg">
              <HelpCircle className="h-8 w-8" />
            </div>
            <h1 className="text-2xl font-bold tracking-tight">{quiz.title || 'Module Quiz'}</h1>
            <p className="text-indigo-100 mt-2 text-sm">{quiz.description || 'Test your knowledge'}</p>
            <div className="mt-4 flex flex-wrap items-center justify-center gap-2">
              {qpa ? (
                <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white/15 text-white text-xs font-semibold">
                  <Shuffle className="h-3.5 w-3.5" /> {qpa} per attempt
                </span>
              ) : (
                <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white/15 text-white text-xs font-semibold">
                  <BookOpen className="h-3.5 w-3.5" /> All questions
                </span>
              )}
            </div>
          </div>

          {/* Quiz info */}
          <div className="p-6 space-y-4">
            <div className="grid grid-cols-2 gap-4">
              <div className="bg-slate-50 rounded-xl p-4 text-center border border-gray-100">
                <BookOpen className="h-5 w-5 text-indigo-500 mx-auto mb-1.5" />
                <p className="text-2xl font-bold text-gray-800">{questions.length}</p>
                <p className="text-xs text-gray-500 font-medium">Questions</p>
                {qpa && poolSize > questions.length && (
                  <p className="text-[10px] text-gray-400 mt-1">from a pool of {poolSize}</p>
                )}
              </div>
              <div className="bg-slate-50 rounded-xl p-4 text-center border border-gray-100">
                <Clock className="h-5 w-5 text-indigo-500 mx-auto mb-1.5" />
                <p className="text-2xl font-bold text-gray-800">{duration > 0 ? duration : '∞'}</p>
                <p className="text-xs text-gray-500 font-medium">{duration > 0 ? 'Minutes' : 'No limit'}</p>
              </div>
            </div>

            {qpa && poolSize > questions.length && (
              <div className="bg-violet-50 border border-violet-100 rounded-xl px-4 py-3 flex items-center gap-2">
                <Shuffle className="h-4 w-4 text-violet-500 shrink-0" />
                <p className="text-xs text-violet-700">
                  This attempt draws a random set of <strong>{qpa}</strong> question{qpa !== 1 ? 's' : ''} from a
                  pool of <strong>{poolSize}</strong> — different every time.
                </p>
              </div>
            )}

            {/* Previous attempts summary */}
            {previousAttempts.length > 0 && bestAttempt && (
              <div className="border border-gray-200 rounded-xl p-4 bg-gradient-to-br from-indigo-50/60 to-transparent">
                <h3 className="text-sm font-semibold text-gray-700 mb-3 flex items-center gap-2">
                  <TrendingUp className="h-4 w-4 text-indigo-500" /> Previous Attempts
                </h3>
                <div className="grid grid-cols-3 gap-3 text-center">
                  <div>
                    <p className="text-xl font-bold text-gray-800">{previousAttempts.length}</p>
                    <p className="text-xs text-gray-500">Attempts</p>
                  </div>
                  <div>
                    <p className="text-xl font-bold text-indigo-600">{bestAttempt.percentage}%</p>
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
              <div className="bg-emerald-50 border border-emerald-200 rounded-xl p-4 flex items-start gap-3">
                <ShieldCheck className="h-5 w-5 text-emerald-600 shrink-0 mt-0.5" />
                <div>
                  <h3 className="text-sm font-semibold text-emerald-800">Quiz Passed</h3>
                  <p className="text-xs text-emerald-600 mt-0.5">
                    You have successfully passed this quiz. Reattempt is not allowed.
                  </p>
                </div>
              </div>
            )}

            <div className="bg-slate-50 border border-gray-200 rounded-xl p-4">
              <h3 className="text-sm font-semibold text-gray-700 mb-2">Instructions</h3>
              <ul className="text-xs text-gray-500 space-y-1.5">
                <li>• Read each question carefully before selecting an answer.</li>
                <li>• Results will be shown immediately after submission.</li>
                {duration > 0 && (
                  <li>• You have <strong>{duration} minutes</strong>. The quiz auto-submits when time runs out.</li>
                )}
                {!alreadyPassed && (
                  <li>• You can retry the quiz until you pass. Once passed, the quiz is locked.</li>
                )}
              </ul>
            </div>

            <div className="flex flex-wrap gap-3 pt-2">
              <Link
                to={`/student/courses/${courseId}/learn`}
                className={cn(buttonVariants({ variant: 'secondary' }), 'flex-1')}
              >
                <ArrowLeft className="h-4 w-4" /> Back
              </Link>
              {!alreadyPassed && (
                <Button onClick={onStart} className="flex-1">
                  {previousAttempts.length > 0 ? 'Retake Quiz' : 'Start Quiz'}
                </Button>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
