import { Link } from 'react-router-dom';
import {
  CheckCircle, XCircle, ArrowLeft, RotateCcw, Clock, Hash, BarChart2,
} from 'lucide-react';
import { formatTime } from '../../lib/utils';

/**
 * Quiz results screen with score card and answer review.
 *
 * @param {{
 *   courseId: string,
 *   questions: object[],
 *   result: { score: number, percentage: number, questionResults: object[] },
 *   previousAttempts: object[],
 *   timeElapsed: number,
 *   selectedAnswers: Record<string,string>,
 *   onRetry: () => void,
 * }} props
 */
export default function QuizResults({
  courseId,
  questions,
  result,
  previousAttempts,
  timeElapsed,
  onRetry,
}) {
  const score = result?.score ?? null;
  const percentage = result?.percentage ?? null;
  const questionResults = result?.questionResults || [];
  const attemptNumber = previousAttempts.length;

  // Build lookup: questionId -> { selectedOption, correctOption, correct }
  const resultMap = {};
  for (const qr of questionResults) {
    resultMap[qr.questionId] = qr;
  }

  return (
    <div className="min-h-screen bg-gray-50">
      {/* Top bar */}
      <div className="bg-white border-b border-gray-200 px-4 sm:px-6 py-3 sticky top-0 z-10">
        <div className="max-w-3xl mx-auto flex items-center justify-between">
          <Link
            to={`/student/courses/${courseId}/learn`}
            className="inline-flex items-center text-sm text-gray-500 hover:text-gray-700"
          >
            <ArrowLeft className="h-4 w-4 mr-1" /> Back to Course
          </Link>
          <div className="text-sm text-gray-400 flex items-center gap-1">
            <Clock className="h-4 w-4" /> {formatTime(timeElapsed)}
          </div>
        </div>
      </div>

      <div className="max-w-3xl mx-auto px-4 sm:px-6 py-8">
        {/* Score card */}
        <div className="bg-white rounded-2xl border border-gray-200 p-8 text-center mb-6">
          <p className="text-sm font-medium text-gray-400 uppercase tracking-wide mb-1">Your Score</p>
          <p className="text-6xl font-black text-gray-900">{percentage}%</p>
          <p className="text-base text-gray-500 mt-2">
            {score} out of {questions.length} correct
          </p>

          {/* Attempt info */}
          <div className="flex items-center justify-center gap-6 mt-6 pt-6 border-t border-gray-100">
            <div className="text-center">
              <Hash className="h-4 w-4 text-gray-400 mx-auto mb-1" />
              <p className="text-lg font-bold text-gray-800">{attemptNumber}</p>
              <p className="text-xs text-gray-500">Attempt{attemptNumber !== 1 ? 's' : ''}</p>
            </div>
            {previousAttempts.length > 1 && (
              <div className="text-center">
                <BarChart2 className="h-4 w-4 text-gray-400 mx-auto mb-1" />
                <p className="text-lg font-bold text-gray-800">
                  {Math.max(...previousAttempts.map((a) => a.percentage))}%
                </p>
                <p className="text-xs text-gray-500">Best Score</p>
              </div>
            )}
          </div>

          <div className="flex gap-3 justify-center mt-6">
            <button
              onClick={onRetry}
              className="inline-flex items-center px-5 py-2.5 border border-gray-200 text-gray-700 rounded-xl hover:bg-gray-50 font-medium text-sm transition-colors"
            >
              <RotateCcw className="h-4 w-4 mr-2" /> Retake
            </button>
            <Link
              to={`/student/courses/${courseId}/learn`}
              className="inline-flex items-center px-5 py-2.5 bg-gray-900 text-white rounded-xl hover:bg-gray-800 font-medium text-sm transition-colors"
            >
              Continue Learning
            </Link>
          </div>
        </div>

        {/* Review answers */}
        <h3 className="text-sm font-semibold text-gray-700 mb-4">Review Answers</h3>
        <div className="space-y-3">
          {questions.map((q, idx) => {
            const qr = resultMap[q.questionId] || {};
            const isCorrect = qr.correct;
            return (
              <div key={q.questionId} className="bg-white rounded-xl border border-gray-200 p-5">
                <div className="flex items-start gap-3 mb-3">
                  {isCorrect ? (
                    <CheckCircle className="h-5 w-5 text-gray-400 shrink-0 mt-0.5" />
                  ) : (
                    <XCircle className="h-5 w-5 text-gray-400 shrink-0 mt-0.5" />
                  )}
                  <div>
                    <span className="text-xs text-gray-400 font-medium">
                      Question {idx + 1} — {isCorrect ? 'Correct' : 'Incorrect'}
                    </span>
                    <p className="text-gray-800 font-medium">{q.questionText}</p>
                  </div>
                </div>
                <div className="grid gap-2 pl-8">
                  {['A', 'B', 'C', 'D'].map((optKey) => {
                    const value = q[`option${optKey}`];
                    if (!value) return null;
                    const isThisCorrect = qr.correctOption === optKey;
                    const isThisSelected = qr.selectedOption === optKey;
                    let classes = 'px-3 py-2 rounded-lg text-sm border ';
                    if (isThisCorrect) classes += 'bg-gray-100 border-gray-300 text-gray-900 font-semibold';
                    else if (isThisSelected) classes += 'bg-gray-50 border-gray-300 text-gray-600 line-through';
                    else classes += 'bg-gray-50 border-gray-100 text-gray-400';
                    return (
                      <div key={optKey} className={classes}>
                        <span className="font-bold mr-2">{optKey}.</span>
                        {value}
                        {isThisCorrect && <span className="ml-2 text-xs font-medium text-gray-500">✓ correct</span>}
                        {isThisSelected && !isThisCorrect && (
                          <span className="ml-2 text-xs font-medium text-gray-400">✗ your answer</span>
                        )}
                      </div>
                    );
                  })}
                </div>
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}
