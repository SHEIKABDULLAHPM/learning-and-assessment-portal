import { useEffect, useState, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  CheckCircle2, ArrowLeft, Clock, ChevronLeft, ChevronRight, Code,
  AlertTriangle, Maximize2, ShieldAlert
} from 'lucide-react';
import { formatTime, cn, enterFullscreen, exitFullscreen, isFullscreenActive } from '../../lib/utils';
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
 * Active quiz view – full screen secure test environment with exit confirmation.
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
  onExit,
}) {
  const navigate = useNavigate();
  const questions = quiz?.questions || [];
  const [remaining, setRemaining] = useState(null);
  const [showExitModal, setShowExitModal] = useState(false);
  const [isFullscreen, setIsFullscreen] = useState(isFullscreenActive());
  const isExitingRef = useRef(false);

  // Request full screen on mount if not already active
  useEffect(() => {
    if (!isFullscreenActive()) {
      enterFullscreen();
    }
  }, []);

  // Monitor fullscreen change: if student exits fullscreen mode, prompt warning modal
  useEffect(() => {
    const handleFullscreenChange = () => {
      const active = isFullscreenActive();
      setIsFullscreen(active);
      if (!active && !submitting && !isExitingRef.current) {
        setShowExitModal(true);
      }
    };

    document.addEventListener('fullscreenchange', handleFullscreenChange);
    document.addEventListener('webkitfullscreenchange', handleFullscreenChange);
    document.addEventListener('mozfullscreenchange', handleFullscreenChange);
    document.addEventListener('MSFullscreenChange', handleFullscreenChange);

    return () => {
      document.removeEventListener('fullscreenchange', handleFullscreenChange);
      document.removeEventListener('webkitfullscreenchange', handleFullscreenChange);
      document.removeEventListener('mozfullscreenchange', handleFullscreenChange);
      document.removeEventListener('MSFullscreenChange', handleFullscreenChange);
    };
  }, [submitting]);

  // Intercept window close / page reload
  useEffect(() => {
    const handleBeforeUnload = (e) => {
      if (!submitting && !isExitingRef.current) {
        e.preventDefault();
        e.returnValue = '';
        return '';
      }
    };
    window.addEventListener('beforeunload', handleBeforeUnload);
    return () => {
      window.removeEventListener('beforeunload', handleBeforeUnload);
    };
  }, [submitting]);

  // Intercept browser back navigation
  useEffect(() => {
    window.history.pushState({ inQuiz: true }, '');
    const handlePopState = () => {
      if (!submitting && !isExitingRef.current) {
        window.history.pushState({ inQuiz: true }, '');
        setShowExitModal(true);
      }
    };
    window.addEventListener('popstate', handlePopState);
    return () => {
      window.removeEventListener('popstate', handlePopState);
    };
  }, [submitting]);

  const handleResumeQuiz = async () => {
    setShowExitModal(false);
    await enterFullscreen();
  };

  const handleConfirmExit = async () => {
    isExitingRef.current = true;
    setShowExitModal(false);
    await exitFullscreen();
    if (onExit) {
      onExit();
    } else {
      navigate(`/student/courses/${courseId}/learn`);
    }
  };

  const handleSafeSubmit = async () => {
    isExitingRef.current = true;
    await exitFullscreen();
    onSubmit();
  };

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
    if (remaining === 0) {
      isExitingRef.current = true;
      exitFullscreen();
      onTimeExpire?.();
    }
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
    <div className="min-h-screen bg-slate-50 flex flex-col select-none">
      {/* Sticky top bar */}
      <div className="bg-white border-b border-gray-200 px-4 sm:px-6 py-3 sticky top-0 z-10 shadow-sm">
        <div className="max-w-3xl mx-auto flex items-center justify-between">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setShowExitModal(true)}
              className="p-1.5 rounded-lg text-gray-400 hover:text-gray-700 hover:bg-gray-100 transition-colors cursor-pointer"
              title="Exit Quiz"
            >
              <ArrowLeft className="h-5 w-5" />
            </button>
            <div>
              <h1 className="text-sm font-bold text-gray-800">{quiz.title || 'Module Quiz'}</h1>
              <p className="text-xs text-gray-400">
                Question {currentQuestionIndex + 1} of {questions.length}
              </p>
            </div>
          </div>
          <div className="flex items-center gap-2 sm:gap-3">
            <button
              type="button"
              onClick={enterFullscreen}
              className={cn(
                'inline-flex items-center gap-1.5 text-xs font-semibold px-2.5 py-1 rounded-full border transition-all cursor-pointer',
                isFullscreen
                  ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                  : 'bg-amber-50 text-amber-700 border-amber-300 animate-pulse hover:bg-amber-100'
              )}
              title={isFullscreen ? 'Fullscreen active' : 'Click to enter fullscreen'}
            >
              <Maximize2 className="h-3 w-3" />
              <span className="hidden sm:inline">{isFullscreen ? 'Fullscreen' : 'Enter Fullscreen'}</span>
            </button>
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
        <div className="max-w-3xl mx-auto mt-2">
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
              onClick={handleSafeSubmit}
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

      {/* Exit Confirmation Warning Modal */}
      {showExitModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/70 backdrop-blur-xs animate-fadeIn">
          <div className="bg-white rounded-2xl shadow-2xl border border-gray-200 max-w-md w-full p-6 text-center animate-scaleUp">
            <div className="w-14 h-14 rounded-2xl bg-amber-50 border border-amber-200 text-amber-600 flex items-center justify-center mx-auto mb-4">
              <AlertTriangle className="h-7 w-7" />
            </div>
            <h3 className="text-lg font-bold text-gray-900 mb-2">
              Exit Quiz Confirmation
            </h3>
            <p className="text-sm text-gray-600 mb-6 leading-relaxed">
              You are currently taking an active quiz in full screen mode.
              Exiting or leaving full screen mode will interrupt your test attempt.
              Are you sure you want to exit?
            </p>
            <div className="flex flex-col sm:flex-row gap-3">
              <Button
                variant="secondary"
                className="flex-1 order-2 sm:order-1 border-red-200 text-red-600 hover:bg-red-50 hover:border-red-300"
                onClick={handleConfirmExit}
              >
                Yes, Exit Quiz
              </Button>
              <Button
                variant="primary"
                className="flex-1 order-1 sm:order-2 shadow-md shadow-indigo-600/20"
                onClick={handleResumeQuiz}
              >
                Resume Quiz
              </Button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

