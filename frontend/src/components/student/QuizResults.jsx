import { Link } from 'react-router-dom';
import {
  CheckCircle, XCircle, ArrowLeft, RotateCcw, Clock, Hash, BarChart2, Code, ShieldCheck,
} from 'lucide-react';
import { formatTime } from '../../lib/utils';

/** Code block component for displaying code snippets in questions */
function CodeBlock({ code }) {
  if (!code) return null;
  return (
    <div className="my-3 rounded-lg overflow-hidden border border-gray-700">
      <div className="flex items-center gap-2 px-4 py-2 bg-gray-800 border-b border-gray-700">
        <Code className="h-3.5 w-3.5 text-gray-400" />
        <span className="text-xs font-medium text-gray-400">Code</span>
      </div>
      <pre className="bg-gray-900 text-gray-100 p-4 overflow-x-auto text-sm leading-relaxed">
        <code className="font-mono whitespace-pre">{code}</code>
      </pre>
    </div>
  );
}

/**
 * Normalize text for comparison (mirrors backend logic).
 * Trims, lowercases, collapses whitespace, removes non-essential punctuation.
 */
function normalizeText(value) {
  if (!value) return '';
  return value
    .normalize('NFKC')
    .toLowerCase()
    .trim()
    .replace(/[^\p{L}\p{N}<>+=*/%.-]+/gu, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

/**
 * Quiz results screen with score card and answer review.
 *
 * @param {{
 *   courseId: string,
 *   questions: object[],
 *   result: { score: number, totalAttempted: number, totalQuestions: number, percentage: number, passed: boolean, questionResults: object[] },
 *   previousAttempts: object[],
 *   timeElapsed: number,
 *   selectedAnswers: Record<string,string>,
 *   onRetry: () => void,
 *   alreadyPassed: boolean,
 * }} props
 */
export default function QuizResults({
  courseId,
  questions,
  result,
  previousAttempts,
  timeElapsed,
  onRetry,
  alreadyPassed = false,
}) {
  const score = result?.score ?? null;
  const totalAttempted = result?.totalAttempted ?? questions.length;
  const percentage = result?.percentage ?? null;
  const questionResults = result?.questionResults || [];
  const attemptNumber = previousAttempts.length;

  // Build lookup: questionId -> { selectedText, correctText, correct, attempted, ... }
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
            {score} out of {totalAttempted} attempted correct
          </p>
          {totalAttempted < questions.length && (
            <p className="text-sm text-gray-400 mt-1">
              ({totalAttempted} of {questions.length} questions attempted)
            </p>
          )}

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

          {alreadyPassed && (
            <div className="mt-6 mx-auto max-w-sm bg-green-50 border border-green-200 rounded-xl p-3 flex items-center gap-2">
              <ShieldCheck className="h-4 w-4 text-green-600 shrink-0" />
              <p className="text-xs text-green-700 font-medium">
                You have successfully passed this quiz. Reattempt is not allowed.
              </p>
            </div>
          )}

          <div className="flex gap-3 justify-center mt-6">
            {!alreadyPassed && (
              <button
                onClick={onRetry}
                className="inline-flex items-center px-5 py-2.5 border border-gray-200 text-gray-700 rounded-xl hover:bg-gray-50 font-medium text-sm transition-colors"
              >
                <RotateCcw className="h-4 w-4 mr-2" /> Retake
              </button>
            )}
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
            const wasAttempted = qr.attempted !== false;
            return (
              <div key={q.questionId} className="bg-white rounded-xl border border-gray-200 p-5">
                <div className="flex items-start gap-3 mb-3">
                  {!wasAttempted ? (
                    <span className="h-5 w-5 text-gray-300 shrink-0 mt-0.5 font-bold text-sm">—</span>
                  ) : isCorrect ? (
                    <CheckCircle className="h-5 w-5 text-gray-400 shrink-0 mt-0.5" />
                  ) : (
                    <XCircle className="h-5 w-5 text-gray-400 shrink-0 mt-0.5" />
                  )}
                  <div>
                    <span className="text-xs text-gray-400 font-medium">
                      Question {idx + 1} — {!wasAttempted ? 'Not Attempted' : isCorrect ? 'Correct' : 'Incorrect'}
                    </span>
                    <p className="text-gray-800 font-medium">{q.questionText}</p>
                    {q.code && <CodeBlock code={q.code} />}
                  </div>
                </div>
                <div className="grid gap-2 pl-8">
                  {['A', 'B', 'C', 'D'].map((optKey) => {
                    const value = q[`option${optKey}`];
                    if (!value) return null;
                    // Use text-based comparison instead of option key matching
                    const normalizedValue = normalizeText(value);
                    const isThisCorrect = normalizeText(qr.correctText) === normalizedValue;
                    const isThisSelected = wasAttempted && normalizeText(qr.selectedText) === normalizedValue;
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
