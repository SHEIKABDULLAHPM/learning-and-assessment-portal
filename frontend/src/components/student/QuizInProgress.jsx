import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  CheckCircle2, ArrowLeft, Loader2, Clock, ChevronLeft, ChevronRight, Code,
} from 'lucide-react';
import { formatTime, cn } from '../../lib/utils';
import Button from '../ui/Button';

/** Code block component for displaying code snippets in questions */
function CodeBlock({ code }) {
  if (!code) return null;
  return (
    <div className="my-4 rounded-xl overflow-hidden border border-gray-200">
      <div className="flex items-center gap-2 px-4 py-2 bg-slate-800 border-b border-slate-700">
        <Code className="h-3.5 w-3.5 text-slate-400" />
        <span className="text-xs font-medium text-slate-400">Code</span>
      </div>
      <pre className="bg-slate-900 text-slate-100 p-4 overflow-x-auto text-sm leading-relaxed">
        <code className="font-mono whitespace-pre">{code}</code>
      </pre>
    </div>
  );
}

/**
 * Active quiz view – shows one question at a time with navigation.
 *
 * @param {{
 *   courseId: string,
 *   quiz: { title?: string, questions: object[], questionsPerAttempt?: number },
 *   selectedAnswers: Record<string,string>,
 *   onSelect: (questionId: string, option: string) => void,
 *   onSubmit: () => void,
 *   submitting: boolean,
 *   deadlineAt?: string|null,
 *   onTimeExpire?: () => void,
 *   currentQuestionIndex: number,
 *   setCurrentQuestionIndex: (i: number | ((prev: number) => number)) => void,
 * }} props
 */
export default function QuizInProgress({
  courseId,
  quiz,
  selectedAnswers,
  onSelect,
  onSubmit,
  submitting,
  deadlineAt,
  onTimeExpire,
  currentQuestionIndex,
  setCurrentQuestionIndex,
}) {
  const questions = quiz?.questions || [];
  const [remaining, setRemaining] = useState(null);

  // Server-authoritative countdown derived from deadlineAt (frozen on first start).
  useEffect(() => {
    if (!deadlineAt) { setRemaining(null); return; }
    const tick = () => {
      const ms = new Date(deadlineAt).getTime() - Date.now();
      setRemaining(Math.max(0, Math.floor(ms / 1000)));
    };
    tick();
    const id = setInterval(tick, 1000);
    return () => clearInterval(id);
  }, [deadlineAt]);

  // Auto-submit once the timer hits zero.
  useEffect(() => {
    if (remaining === 0) onTimeExpire?.();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [remaining]);

  const answeredCount = Object.keys(selectedAnswers).length;
  const progress = Math.round(((currentQuestionIndex + 1) / questions.length) * 100);
  const currentQuestion = questions[currentQuestionIndex];
  const isLastQuestion = currentQuestionIndex === questions.length - 1;
  const isFirstQuestion = currentQuestionIndex === 0;
  const currentAnswered = currentQuestion && selectedAnswers[currentQuestion.questionId];
  const low = remaining !== null && remaining <= 60;
  const timerColor = low
    ? 'text-red-600 bg-red-50 animate-pulse'
    : remaining !== null && remaining <= 180
    ? 'text-amber-600 bg-amber-50'
    : 'text-slate-700 bg-slate-100';

  const goToNext = () => {
    if (currentQuestionIndex < questions.length - 1) setCurrentQuestionIndex((i) => i + 1);
  };
  const goToPrev = () => {
    if (currentQuestionIndex > 0) setCurrentQuestionIndex((i) => i - 1);
  };

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col">
      {/* Sticky top bar */}
      <div className="bg-white border-b border-gray-200 px-4 sm:px-6 py-3 sticky top-0 z-10 shadow-sm">
        <div className="max-w-2xl mx-auto flex items-center justify-between">
          <div className="flex items-center gap-3">
            <Link
              to={`/student/courses/${courseId}/learn`}
              className="p-1.5 rounded-lg text-gray-400 hover:text-gray-700 hover:bg-gray-100 transition-colors"
            >
              <ArrowLeft className="h-5 w-5" />
            </Link>
            <div>
              <h1 className="text-sm font-bold text-gray-800">{quiz.title || 'Module Quiz'}</h1>
              <p className="text-xs text-gray-400">
                Question {currentQuestionIndex + 1} of {questions.length}
              </p>
            </div>
          </div>
          <div className="flex items-center gap-3">
            {quiz.questionsPerAttempt ? (
              <span className="hidden sm:inline-flex items-center gap-1 text-[11px] font-semibold px-2.5 py-1 rounded-full bg-violet-50 text-violet-700 border border-violet-100" title="Questions per attempt">
                {quiz.questionsPerAttempt} per attempt
              </span>
            ) : null}
            <span className={cn(
              'text-xs font-semibold px-2.5 py-1 rounded-full',
              answeredCount === questions.length ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-gray-600'
            )}>
              {answeredCount}/{questions.length} answered
            </span>
            {remaining !== null ? (
              <div className={cn('text-sm rounded-lg px-3 py-1 flex items-center gap-1 font-bold tabular-nums transition-colors', timerColor)} title="Time remaining — auto-submits at zero">
                <Clock className="h-4 w-4" /> {formatTime(remaining)}
              </div>
            ) : (
              <div className="text-xs text-gray-400 font-medium">No time limit</div>
            )}
          </div>
        </div>
        {/* Progress bar */}
        <div className="max-w-2xl mx-auto mt-2">
          <div className="h-1.5 bg-gray-100 rounded-full overflow-hidden">
            <div
              className="h-full bg-gradient-to-r from-indigo-500 to-violet-600 rounded-full transition-all duration-500 ease-out"
              style={{ width: `${progress}%` }}
            />
          </div>
        </div>
      </div>

      {/* Question dots navigation */}
      <div className="bg-white border-b border-gray-100 px-4 py-3">
        <div className="max-w-2xl mx-auto flex items-center justify-center gap-2 flex-wrap">
          {questions.map((q, idx) => {
            const isAnswered = !!selectedAnswers[q.questionId];
            return (
              <button
                key={q.questionId}
                onClick={() => setCurrentQuestionIndex(idx)}
                className={cn(
                  'w-8 h-8 rounded-full text-xs font-bold transition-all duration-200',
                  idx === currentQuestionIndex
                    ? 'bg-indigo-600 text-white scale-110 shadow-md shadow-indigo-600/30'
                    : isAnswered
                    ? 'bg-indigo-100 text-indigo-700 hover:bg-indigo-200'
                    : 'bg-gray-100 text-gray-400 hover:bg-gray-200'
                )}
              >
                {idx + 1}
              </button>
            );
          })}
        </div>
      </div>

      {/* Single question card */}
      <div className="flex-1 flex items-start justify-center px-4 sm:px-6 py-8">
        <div className="max-w-2xl w-full">
          <div
            key={currentQuestion.questionId}
            className="bg-white rounded-2xl border border-gray-200 p-8 shadow-sm animate-fadeIn"
          >
            {/* Question header */}
            <div className="flex items-start gap-4 mb-2">
              <span className="inline-flex items-center justify-center w-10 h-10 rounded-xl text-sm font-bold shrink-0 bg-indigo-600 text-white shadow-md shadow-indigo-600/25">
                {currentQuestionIndex + 1}
              </span>
              <p className="text-gray-800 font-semibold text-lg leading-relaxed pt-1">
                {currentQuestion.questionText}
              </p>
            </div>

            {/* Code block */}
            {currentQuestion.code && (
              <div className="pl-14 mb-4">
                <CodeBlock code={currentQuestion.code} />
              </div>
            )}

            {/* Options */}
            <div className="grid gap-3 pl-14">
              {['A', 'B', 'C', 'D'].map((optKey) => {
                const value = currentQuestion[`option${optKey}`];
                if (!value) return null;
                const isSelected = selectedAnswers[currentQuestion.questionId] === optKey;
                return (
                  <button
                    key={optKey}
                    onClick={() => onSelect(currentQuestion.questionId, optKey)}
                    className={cn(
                      'w-full text-left px-5 py-4 rounded-xl border-2 transition-all duration-200 text-sm font-medium flex items-center gap-3',
                      isSelected
                        ? 'border-indigo-600 bg-indigo-50/50 text-gray-900 shadow-sm'
                        : 'border-gray-200 hover:border-indigo-300 hover:bg-gray-50 text-gray-700'
                    )}
                  >
                    <span
                      className={cn(
                        'inline-flex items-center justify-center w-8 h-8 rounded-lg font-bold text-xs shrink-0 transition-colors',
                        isSelected ? 'bg-indigo-600 text-white' : 'bg-gray-100 text-gray-600'
                      )}
                    >
                      {optKey}
                    </span>
                    <span className="flex-1">{value}</span>
                    {isSelected && <CheckCircle2 className="h-5 w-5 text-indigo-600 shrink-0" />}
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      </div>

      {/* Sticky bottom navigation bar */}
      <div className="sticky bottom-0 bg-white border-t border-gray-200 px-4 sm:px-6 py-4 shadow-[0_-4px_12px_rgba(0,0,0,0.05)]">
        <div className="max-w-2xl mx-auto flex items-center justify-between">
          <Button
            variant="secondary"
            size="md"
            onClick={goToPrev}
            disabled={isFirstQuestion}
          >
            <ChevronLeft className="h-4 w-4 mr-1" /> Previous
          </Button>

          <p className="text-sm text-gray-400 font-medium">
            {currentQuestionIndex + 1} / {questions.length}
          </p>

          {isLastQuestion ? (
            <Button
              onClick={onSubmit}
              disabled={answeredCount === 0 || submitting}
              loading={submitting}
            >
              {submitting ? 'Submitting...' : (
                <>
                  Submit Quiz <CheckCircle2 className="h-4 w-4 ml-1" />
                </>
              )}
            </Button>
          ) : (
            <Button onClick={goToNext} disabled={!currentAnswered}>
              Next <ChevronRight className="h-4 w-4 ml-1" />
            </Button>
          )}
        </div>
      </div>
    </div>
  );
}

