import { Link } from 'react-router-dom';
import {
  CheckCircle, ArrowLeft, Loader2, Clock, ChevronLeft, ChevronRight, Code,
} from 'lucide-react';
import { formatTime } from '../../lib/utils';

/** Code block component for displaying code snippets in questions */
function CodeBlock({ code }) {
  if (!code) return null;
  return (
    <div className="my-4 rounded-lg overflow-hidden border border-gray-700">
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
 * Active quiz view – shows one question at a time with navigation.
 *
 * @param {{
 *   courseId: string,
 *   quiz: { title?: string, questions: object[] },
 *   selectedAnswers: Record<string,string>,
 *   onSelect: (questionId: string, option: string) => void,
 *   onSubmit: () => void,
 *   submitting: boolean,
 *   timeElapsed: number,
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
  timeElapsed,
  currentQuestionIndex,
  setCurrentQuestionIndex,
}) {
  const questions = quiz?.questions || [];
  const answeredCount = Object.keys(selectedAnswers).length;
  const progress = Math.round(((currentQuestionIndex + 1) / questions.length) * 100);
  const currentQuestion = questions[currentQuestionIndex];
  const isLastQuestion = currentQuestionIndex === questions.length - 1;
  const isFirstQuestion = currentQuestionIndex === 0;
  const currentAnswered = currentQuestion && selectedAnswers[currentQuestion.questionId];

  const goToNext = () => {
    if (currentQuestionIndex < questions.length - 1) setCurrentQuestionIndex((i) => i + 1);
  };
  const goToPrev = () => {
    if (currentQuestionIndex > 0) setCurrentQuestionIndex((i) => i - 1);
  };

  return (
    <div className="min-h-screen bg-gray-50 flex flex-col">
      {/* Sticky top bar */}
      <div className="bg-white border-b border-gray-200 px-4 sm:px-6 py-3 sticky top-0 z-10 shadow-sm">
        <div className="max-w-2xl mx-auto flex items-center justify-between">
          <div className="flex items-center gap-3">
            <Link
              to={`/student/courses/${courseId}/learn`}
              className="text-gray-400 hover:text-gray-600 transition-colors"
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
          <div className="flex items-center gap-4">
            <span className="text-xs font-medium text-gray-500 bg-gray-100 px-2.5 py-1 rounded-full">
              {answeredCount}/{questions.length} answered
            </span>
            <div className="text-sm text-gray-500 flex items-center gap-1">
              <Clock className="h-4 w-4" /> {formatTime(timeElapsed)}
            </div>
          </div>
        </div>
        {/* Progress bar */}
        <div className="max-w-2xl mx-auto mt-2">
          <div className="h-1.5 bg-gray-100 rounded-full overflow-hidden">
            <div
              className="h-full bg-gray-900 rounded-full transition-all duration-500 ease-out"
              style={{ width: `${progress}%` }}
            />
          </div>
        </div>
      </div>

      {/* Question dots navigation */}
      <div className="bg-white border-b border-gray-100 px-4 py-3">
        <div className="max-w-2xl mx-auto flex items-center justify-center gap-2 flex-wrap">
          {questions.map((q, idx) => (
            <button
              key={q.questionId}
              onClick={() => setCurrentQuestionIndex(idx)}
              className={`w-8 h-8 rounded-full text-xs font-bold transition-all duration-200 ${
                idx === currentQuestionIndex
                  ? 'bg-gray-900 text-white scale-110 shadow-md'
                  : selectedAnswers[q.questionId]
                  ? 'bg-gray-300 text-gray-700 hover:bg-gray-400'
                  : 'bg-gray-100 text-gray-400 hover:bg-gray-200'
              }`}
            >
              {idx + 1}
            </button>
          ))}
        </div>
      </div>

      {/* Single question card */}
      <div className="flex-1 flex items-start justify-center px-4 sm:px-6 py-8">
        <div className="max-w-2xl w-full">
          <div
            key={currentQuestion.questionId}
            className="bg-white rounded-2xl border-2 border-gray-200 p-8 shadow-sm transition-all duration-300"
          >
            {/* Question header */}
            <div className="flex items-start gap-4 mb-2">
              <span className="inline-flex items-center justify-center w-10 h-10 rounded-full text-sm font-bold shrink-0 bg-gray-200 text-gray-700">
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
                    className={`w-full text-left px-5 py-4 rounded-xl border-2 transition-all duration-200 text-sm font-medium flex items-center gap-3 ${
                      isSelected
                        ? 'border-gray-900 bg-gray-50 text-gray-900 shadow-sm scale-[1.01]'
                        : 'border-gray-200 hover:border-gray-400 hover:bg-gray-50 text-gray-700'
                    }`}
                  >
                    <span
                      className={`inline-flex items-center justify-center w-8 h-8 rounded-lg font-bold text-xs shrink-0 ${
                        isSelected ? 'bg-gray-900 text-white' : 'bg-gray-100 text-gray-600'
                      }`}
                    >
                      {optKey}
                    </span>
                    <span className="flex-1">{value}</span>
                    {isSelected && <CheckCircle className="h-5 w-5 text-gray-900 shrink-0" />}
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      </div>

      {/* Sticky bottom navigation bar */}
      <div className="sticky bottom-0 bg-white border-t border-gray-200 px-4 sm:px-6 py-4 shadow-lg">
        <div className="max-w-2xl mx-auto flex items-center justify-between">
          <button
            onClick={goToPrev}
            disabled={isFirstQuestion}
            className="inline-flex items-center px-4 py-2.5 border border-gray-200 text-gray-600 rounded-xl hover:bg-gray-50 font-medium text-sm disabled:opacity-30 disabled:cursor-not-allowed transition-colors"
          >
            <ChevronLeft className="h-4 w-4 mr-1" /> Previous
          </button>

          <p className="text-sm text-gray-400 font-medium">
            {currentQuestionIndex + 1} / {questions.length}
          </p>

          {isLastQuestion ? (
            <button
              onClick={onSubmit}
              disabled={answeredCount === 0 || submitting}
              className="inline-flex items-center px-6 py-2.5 bg-gray-900 text-white rounded-xl hover:bg-gray-800 font-semibold text-sm disabled:opacity-40 disabled:cursor-not-allowed transition-colors"
            >
              {submitting ? (
                <>
                  <Loader2 className="inline animate-spin h-4 w-4 mr-2" />
                  Submitting...
                </>
              ) : (
                <>
                  Submit Quiz <CheckCircle className="h-4 w-4 ml-2" />
                </>
              )}
            </button>
          ) : (
            <button
              onClick={goToNext}
              disabled={!currentAnswered}
              className="inline-flex items-center px-5 py-2.5 bg-gray-900 text-white rounded-xl hover:bg-gray-800 font-semibold text-sm disabled:opacity-40 disabled:cursor-not-allowed transition-colors"
            >
              Next <ChevronRight className="h-4 w-4 ml-1" />
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
