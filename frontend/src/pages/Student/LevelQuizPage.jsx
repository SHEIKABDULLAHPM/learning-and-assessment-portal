import { useState, useEffect, useRef } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  HelpCircle, CheckCircle2, XCircle, ArrowRight, ArrowLeft, Shuffle, Layers,
  Clock, AlertTriangle, ListChecks, Maximize2,
} from 'lucide-react';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import { formatTime, cn, enterFullscreen, exitFullscreen, isFullscreenActive } from '../../lib/utils';
import { toast } from 'react-hot-toast';

function CountdownTimer({ deadlineAt, onExpire }) {
  const [remaining, setRemaining] = useState(0);

  useEffect(() => {
    if (!deadlineAt) return;
    const tick = () => {
      const ms = new Date(deadlineAt).getTime() - Date.now();
      const secs = Math.max(0, Math.floor(ms / 1000));
      setRemaining(secs);
      if (secs <= 0) onExpire?.();
    };
    tick();
    const id = setInterval(tick, 1000);
    return () => clearInterval(id);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [deadlineAt]);

  if (!deadlineAt) return <span className="text-xs text-gray-400 font-medium">No time limit</span>;

  const low = remaining <= 60;
  const color = low
    ? 'text-red-600 bg-red-50 border-red-200 animate-pulse'
    : remaining <= 180
    ? 'text-amber-600 bg-amber-50 border-amber-200'
    : 'text-indigo-700 bg-indigo-50 border-indigo-100';

  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-sm font-bold border tabular-nums',
        color
      )}
      title="Time remaining — auto-submits when it reaches zero"
    >
      <Clock className="h-4 w-4" />
      {formatTime(remaining)}
    </span>
  );
}

function QuestionCard({ question, index, total, selectedAnswer, onSelect }) {
  const options = [
    { key: 'A', text: question.optionA },
    { key: 'B', text: question.optionB },
    { key: 'C', text: question.optionC },
    { key: 'D', text: question.optionD },
  ].filter(o => o.text);

  return (
    <div className="bg-white rounded-xl border border-gray-200 p-6">
      <div className="flex items-start gap-3 mb-4">
        <span className="inline-flex items-center justify-center w-9 h-9 rounded-xl text-sm font-bold shrink-0 bg-indigo-600 text-white shadow-md shadow-indigo-600/25">
          {index + 1}
        </span>
        <p className="text-sm font-medium text-gray-900 pt-1 whitespace-pre-wrap">{question.questionText}</p>
      </div>
      {question.code && (
        <pre className="bg-gray-900 text-gray-100 text-xs p-3 rounded-lg mb-4 overflow-x-auto">{question.code}</pre>
      )}
      <div className="space-y-2">
        {options.map(opt => (
          <label
            key={opt.key}
            className={cn(
              'flex items-center gap-3 p-3 rounded-lg border cursor-pointer transition-all',
              selectedAnswer === opt.text
                ? 'border-indigo-300 bg-indigo-50 ring-1 ring-indigo-200'
                : 'border-gray-100 hover:border-gray-200 hover:bg-gray-50'
            )}
          >
            <input
              type="radio"
              name={`q-${question.questionId}`}
              value={opt.text}
              checked={selectedAnswer === opt.text}
              onChange={() => onSelect(question.questionId, opt.text)}
              className="h-4 w-4 text-indigo-600 focus:ring-indigo-500"
            />
            <div className="flex items-center gap-2">
              <span className="text-xs font-bold text-gray-500 w-5">{opt.key}.</span>
              <span className="text-sm text-gray-700">{opt.text}</span>
            </div>
          </label>
        ))}
      </div>
      <p className="text-right text-xs text-gray-400 mt-3">Question {index + 1} of {total}</p>
    </div>
  );
}

export default function LevelQuizPage() {
  const { courseId, levelId } = useParams();
  const queryClient = useQueryClient();
  const [phase, setPhase] = useState('loading'); // loading | start | attempt | result
  const [currentQ, setCurrentQ] = useState(0);
  const [answers, setAnswers] = useState({});
  const [result, setResult] = useState(null);
  const [timeExpiredNotice, setTimeExpiredNotice] = useState(false);
  const [showExitModal, setShowExitModal] = useState(false);
  // STU-026c: in-app confirm for submitting with unanswered questions (replaces window.confirm).
  const [showSubmitConfirm, setShowSubmitConfirm] = useState(false);
  const [isFullscreen, setIsFullscreen] = useState(isFullscreenActive());
  const isExitingRef = useRef(false);
  const autoSubmitRef = useRef(false);

  useEffect(() => {
    if (phase === 'attempt' && !isFullscreenActive()) {
      enterFullscreen();
    }
  }, [phase]);

  const { data: quizData, isLoading, isError } = useQuery({
    queryKey: ['level-quiz', levelId],
    queryFn: async () => {
      const res = await api.get(`/student/levels/${levelId}/quiz`);
      return res.data;
    },
  });

  const submitQuiz = useMutation({
    mutationFn: async () => {
      if (!quizData?.quizId || quizData?.attemptId == null) {
        throw new Error('Quiz is not ready. Please refresh the page.');
      }
      const answerMap = {};
      Object.entries(answers).forEach(([qId, text]) => {
        answerMap[Number(qId)] = text;
      });
      const res = await api.post(`/student/levels/${levelId}/quiz/submit`, {
        attemptId: quizData.attemptId,
        answers: answerMap,
      });
      return res.data;
    },
    onSuccess: async (quizResult) => {
      if (!quizResult) return;
      setResult(quizResult);
      if (answersStorageKey) {
        try { localStorage.removeItem(answersStorageKey); } catch { /* ignore */ }
      }

      try {
        const levelRes = await api.post(`/student/levels/${levelId}/quiz/evaluate`, {
          percentage: quizResult.percentage,
          quizId: quizData.quizId,
        });
        queryClient.invalidateQueries({ queryKey: ['level-dashboard', levelId] });
        queryClient.invalidateQueries({ queryKey: ['course-levels', courseId] });
        queryClient.invalidateQueries({ queryKey: ['level-assessment', levelId] });
        queryClient.invalidateQueries({ queryKey: ['level-assessment'] });
        queryClient.invalidateQueries({ queryKey: ['bookable-slots'] });
        queryClient.invalidateQueries({ queryKey: ['my-courses'] });

        if (levelRes.data.passed) {
          toast.success('Quiz passed! Assessment is now available.');
        } else {
          toast(`${quizResult.timeExpired ? 'Time expired. ' : ''}Score: ${quizResult.percentage}%`, {
            icon: quizResult.timeExpired ? '⏰' : '📖',
          });
        }
      } catch (err) {
        toast.error(err.response?.data?.message || 'Failed to evaluate level quiz');
      }
      setPhase('result');
    },
    onError: async (err) => {
      const msg = err.response?.data?.message || err.message || 'Failed to submit quiz';
      if (msg.includes('already been submitted')) {
        // Another tab/device already submitted this attempt — surface the graded
        // outcome (refetched) instead of entering the result phase with a null
        // result and crashing on result.percentage.
        autoSubmitRef.current = false;
        isExitingRef.current = false;
        if (answersStorageKey) {
          try { localStorage.removeItem(answersStorageKey); } catch { /* ignore */ }
        }
        try {
          const res = await api.get(`/student/levels/${levelId}/quiz`);
          const data = res.data;
          queryClient.setQueryData(['level-quiz', levelId], data);
          const lastScore = typeof data.lastScore === 'number' ? data.lastScore : null;
          if (lastScore == null) {
            toast.info(msg);
            setPhase('start');
            return;
          }
          const passPct = typeof data.quizPassPercent === 'number' ? data.quizPassPercent : 50;
          setResult({ percentage: lastScore, passed: lastScore >= passPct });
          setPhase('result');
        } catch {
          toast.error(msg);
          setPhase('start');
        }
        return;
      }
      // Failed submit — release the one-shot submit guard so the student can
      // retry, and re-arm the exit guards that submitNow disabled pre-mutation.
      autoSubmitRef.current = false;
      isExitingRef.current = false;
      toast.error(msg);
      setPhase('attempt');
    },
  });

  // Explicit Start click (STU-017): the server mints the countdown HERE, not on the
  // page GET, so reading the instructions never consumes exam time. Idempotent —
  // a mid-attempt refresh resumes the original deadline (set-once backend).
  const startQuiz = useMutation({
    mutationFn: async () => {
      const res = await api.post(`/student/levels/${levelId}/quiz/start`);
      return res.data;
    },
    onSuccess: async (data) => {
      if (data.attemptId !== quizData?.attemptId) {
        // The backend had to close/recreate the attempt (e.g. QPA changed between
        // page load and Start) — refetch so questions, draw and timer all belong
        // to the same attempt before entering the exam.
        setAnswers({});
        restoredAnswersRef.current = false;
        await queryClient.invalidateQueries({ queryKey: ['level-quiz', levelId] });
      } else {
        queryClient.setQueryData(['level-quiz', levelId], (prev) =>
          prev ? { ...prev, startedAt: data.startedAt, deadlineAt: data.deadlineAt } : prev,
        );
      }
      await enterFullscreen();
      setPhase('attempt');
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Could not start the quiz. Please try again.');
      exitFullscreen().catch(() => {});
    },
  });

  // NOTE: declared after `submitQuiz` on purpose — its deps array reads
  // submitQuiz.isPending during render, so it must not be hoisted above the
  // mutation declaration (that was a TDZ crash: "Cannot access ... before
  // initialization" killed the page on first render).
  useEffect(() => {
    if (phase !== 'attempt') return;

    const handleFullscreenChange = () => {
      const active = isFullscreenActive();
      setIsFullscreen(active);
      if (!active && !submitQuiz.isPending && !isExitingRef.current) {
        setShowExitModal(true);
      }
    };

    document.addEventListener('fullscreenchange', handleFullscreenChange);
    document.addEventListener('webkitfullscreenchange', handleFullscreenChange);
    document.addEventListener('mozfullscreenchange', handleFullscreenChange);
    document.addEventListener('MSFullscreenChange', handleFullscreenChange);

    const handleBeforeUnload = (e) => {
      if (!submitQuiz.isPending && !isExitingRef.current) {
        e.preventDefault();
        e.returnValue = '';
        return '';
      }
    };
    window.addEventListener('beforeunload', handleBeforeUnload);

    window.history.pushState({ inLevelQuiz: true }, '');
    const handlePopState = () => {
      if (!submitQuiz.isPending && !isExitingRef.current) {
        window.history.pushState({ inLevelQuiz: true }, '');
        setShowExitModal(true);
      }
    };
    window.addEventListener('popstate', handlePopState);

    return () => {
      document.removeEventListener('fullscreenchange', handleFullscreenChange);
      document.removeEventListener('webkitfullscreenchange', handleFullscreenChange);
      document.removeEventListener('mozfullscreenchange', handleFullscreenChange);
      document.removeEventListener('MSFullscreenChange', handleFullscreenChange);
      window.removeEventListener('beforeunload', handleBeforeUnload);
      window.removeEventListener('popstate', handlePopState);
    };
  }, [phase, submitQuiz.isPending]);

  const submitNow = async (opts = {}) => {
    if (autoSubmitRef.current) return;
    autoSubmitRef.current = true;
    isExitingRef.current = true;
    await exitFullscreen();
    if (opts.timeExpired) setTimeExpiredNotice(true);
    submitQuiz.mutate();
  };

  // Determine the phase once quiz data is available.
  useEffect(() => {
    if (isLoading || !quizData) return;
    if (!quizData.hasQuiz || !quizData.questions?.length) {
      setPhase('start');
      return;
    }
    // If there's an already-submitted in-progress attempt flagged, show the intro again.
    setPhase('start');
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isLoading, quizData?.hasQuiz]);

  // Re-entry: restore any previously saved per-question answers for this attempt.
  // Server-side: graded answers come back on `q.answer`; in-progress answers are
  // kept in localStorage (keyed by attempt) so a refresh or crash doesn't wipe them.
  const answersStorageKey = quizData?.attemptId != null
    ? `lap-level-quiz-answers:${levelId}:${quizData.attemptId}`
    : null;
  const restoredAnswersRef = useRef(false);
  // Gate the draft-save effect until restore has completed (and re-rendered), so
  // an initial empty `answers` object can never overwrite a stored draft.
  const [answersHydrated, setAnswersHydrated] = useState(false);
  useEffect(() => {
    if (!quizData || !quizData.questions?.length || restoredAnswersRef.current) return;
    const saved = {};
    (quizData.questions || []).forEach((q) => {
      if (q.answer) saved[q.questionId] = q.answer;
    });
    let draft = {};
    if (answersStorageKey) {
      try {
        const raw = localStorage.getItem(answersStorageKey);
        if (raw) draft = JSON.parse(raw) || {};
      } catch { /* corrupt draft — ignore */ }
    }
    const merged = { ...saved, ...draft };
    if (Object.keys(merged).length > 0) {
      setAnswers((prev) => ({ ...merged, ...prev }));
    }
    restoredAnswersRef.current = true;
    setAnswersHydrated(true);
  }, [quizData, answersStorageKey]);

  // Persist the in-progress draft as the student answers (the "saved as you go"
  // promise on the start screen). Cleared on successful submit below.
  useEffect(() => {
    if (!answersStorageKey || !answersHydrated) return;
    try {
      localStorage.setItem(answersStorageKey, JSON.stringify(answers));
    } catch { /* storage full/unavailable — drafts are best-effort */ }
  }, [answersStorageKey, answers, answersHydrated]);

  if (isLoading) return <LoadingSpinner message="Loading quiz..." className="h-64" />;

  if (isError) {
    return (
      <div className="animate-fadeIn">
        <div className="mb-6">
          <Link to={`/student/courses/${courseId}`} className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 mb-4 transition-colors">
            <ArrowLeft className="h-4 w-4 mr-1.5" /> Back to Course
          </Link>
          <h1 className="text-xl font-bold text-gray-900">Level Quiz</h1>
        </div>
        <div className="bg-white rounded-xl border border-gray-200 p-8 text-center">
          <div className="text-red-500 font-medium">Unable to load quiz data.</div>
          <p className="text-sm text-gray-500 mt-1">Please try again later.</p>
        </div>
      </div>
    );
  }

  if (!quizData || !quizData.hasQuiz) {
    return (
      <div className="animate-fadeIn">
        <Link to={`/student/courses/${courseId}`} className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 mb-4 transition-colors">
          <ArrowLeft className="h-4 w-4 mr-1.5" /> Back to Course
        </Link>
        <div className="mb-6">
          <h1 className="text-xl font-bold text-gray-900">Level Quiz</h1>
          <p className="text-sm text-gray-500 mt-1">No quiz available for this level yet.</p>
        </div>
        <div className="bg-white rounded-xl border border-gray-200 p-8 text-center">
          <HelpCircle className="h-10 w-10 mx-auto text-gray-300 mb-3" />
          <p className="text-gray-500 font-medium">Please check back later or contact your instructor.</p>
        </div>
      </div>
    );
  }

  const questions = quizData.questions || [];
  const totalQuestions = questions.length;
  const duration = quizData.durationMinutes;

  if (phase === 'loading') return <LoadingSpinner message="Preparing quiz..." className="h-64" />;

  // ── START SCREEN ───────────────────────────────────────────────────────
  if (phase === 'start') {
    return (
      <div className="animate-fadeIn">
        <Link to={`/student/courses/${courseId}`} className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 mb-4 transition-colors">
          <ArrowLeft className="h-4 w-4 mr-1.5" /> Back to Course
        </Link>
        <div className="mb-6">
          <h1 className="text-xl font-bold text-gray-900">{quizData.quizTitle || 'Level Quiz'}</h1>
          <p className="text-sm text-gray-500 mt-1">Read the instructions, then begin your attempt</p>
        </div>

        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden max-w-3xl mx-auto">
          {/* Header strip */}
          <div className="bg-gradient-to-br from-indigo-600 to-violet-700 px-8 py-6 text-white">
            <p className="text-indigo-100 text-sm mb-3">{quizData.quizDescription || 'Test your knowledge and unlock the next stage.'}</p>
            <div className="flex flex-wrap gap-2">
              <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white/15 text-xs font-semibold">
                <ListChecks className="h-3.5 w-3.5" /> {totalQuestions} question{totalQuestions !== 1 ? 's' : ''}
              </span>
              {duration > 0 && (
                <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white/15 text-xs font-semibold">
                  <Clock className="h-3.5 w-3.5" /> {duration} minutes
                </span>
              )}
              <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white/15 text-xs font-semibold">
                Pass: {quizData.quizPassPercent}%
              </span>
            </div>
          </div>

          <div className="p-8 space-y-6">
            {/* Instructions */}
            <div>
              <h3 className="text-sm font-semibold text-gray-700 mb-3 flex items-center gap-2">
                <ListChecks className="h-4 w-4 text-indigo-500" /> Instructions
              </h3>
              <ul className="text-sm text-gray-500 space-y-2">
                <li>• You have <strong>{duration > 0 ? `${duration} minutes` : 'no time limit'}</strong> to complete this quiz.</li>
                {duration > 0 && (
                  <>
                    <li>• The timer <strong>starts when you click Start Quiz</strong> — reading these instructions doesn't use your time.{' '}
                      {quizData.deadlineAt ? (
                        <>Already started (e.g. after a refresh)? Time keeps running: <CountdownTimer deadlineAt={quizData.deadlineAt} /></>
                      ) : null}
                    </li>
                    <li>• The quiz <strong>auto-submits when the timer reaches zero</strong> — answers are graded at that point.</li>
                  </>
                )}
                <li>• A refresh or navigation within the time limit returns you to the <strong>same questions</strong>. Your answers are kept in <strong>this browser only until you submit</strong> — don't clear site data or switch devices mid-attempt.</li>
                <li>• Each attempt presents a <strong>randomized set of {totalQuestions}</strong> questions.</li>
                <li>• Pass this quiz to unlock the assessment for this level.</li>
              </ul>
            </div>

            {/* Attempts so far */}
            {quizData.attemptsMade > 0 && (
              <div className="bg-slate-50 border border-gray-200 rounded-xl p-4 flex items-center justify-between">
                <p className="text-sm text-gray-600">
                  Attempts so far: <strong>{quizData.attemptsMade}</strong>
                </p>
                {quizData.lastScore != null && (
                  <p className="text-sm text-gray-600">
                    Last score: <strong className={quizData.lastScore >= quizData.quizPassPercent ? 'text-emerald-600' : 'text-red-600'}>{quizData.lastScore}%</strong>
                  </p>
                )}
              </div>
            )}

            <div className="flex flex-wrap gap-3 pt-2 border-t border-gray-100">
              <Link
                to={`/student/courses/${courseId}`}
                className="inline-flex items-center gap-2 px-5 py-2.5 rounded-lg text-sm font-medium text-gray-700 bg-white border border-gray-200 hover:bg-gray-50"
              >
                <ArrowLeft className="h-4 w-4" /> Back to Course
              </Link>
              <Button
                className="flex-1"
                onClick={async () => {
                  // Fullscreen first — must stay inside the user gesture; the timer
                  // is minted server-side by the mutation below.
                  await enterFullscreen();
                  startQuiz.mutate();
                }}
                disabled={startQuiz.isPending}
                size="lg"
              >
                {startQuiz.isPending
                  ? 'Starting…'
                  : quizData.attemptsMade > 0 ? 'Start Next Attempt' : 'Start Quiz'}{' '}
                {!startQuiz.isPending && <ArrowRight className="h-4 w-4" />}
              </Button>
            </div>
          </div>
        </div>
      </div>
    );
  }

  // ── RESULT SCREEN ──────────────────────────────────────────────────────
  if (phase === 'result') {
    const passed = result?.passed;
    return (
      <div className="animate-fadeIn">
        <Link to={`/student/courses/${courseId}`} className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 mb-4 transition-colors">
          <ArrowLeft className="h-4 w-4 mr-1.5" /> Back to Course
        </Link>
        <div className="mb-6">
          <h1 className="text-xl font-bold text-gray-900">Quiz Complete</h1>
          <p className="text-sm text-gray-500 mt-1">{passed ? 'You passed the quiz!' : 'Quiz not passed. Try again.'}</p>
        </div>
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-8 max-w-lg mx-auto text-center">
          {timeExpiredNotice && (
            <div className="mb-4 inline-flex items-center gap-2 px-3 py-1.5 rounded-full bg-amber-50 text-amber-700 text-xs font-semibold">
              <AlertTriangle className="h-4 w-4" /> Time expired — your answers were submitted automatically
            </div>
          )}
          {passed ? (
            <>
              <CheckCircle2 className="h-16 w-16 mx-auto text-emerald-500 mb-4" />
              <h2 className="text-2xl font-bold text-emerald-700">Quiz Passed!</h2>
            </>
          ) : (
            <>
              <XCircle className="h-16 w-16 mx-auto text-amber-500 mb-4" />
              <h2 className="text-2xl font-bold text-gray-800">Quiz Completed</h2>
            </>
          )}

          <div className="my-6">
            <p className="text-xs font-semibold text-gray-400 uppercase tracking-wider mb-1">Final Score</p>
            <p className={cn('text-5xl font-black tracking-tight', passed ? 'text-emerald-600' : 'text-amber-600')}>
              {result?.percentage ?? 0}%
            </p>
            <p className="text-xs text-gray-500 mt-2">
              Pass requirement: <strong>{quizData.quizPassPercent}%</strong>
            </p>
          </div>

          {/* Progress bar */}
          <div className="mt-6">
            <div className="h-2 bg-gray-100 rounded-full overflow-hidden">
              <div
                className={cn('h-full rounded-full transition-all duration-500', passed ? 'bg-emerald-500' : 'bg-red-500')}
                style={{ width: `${Math.min(100, result?.percentage ?? 0)}%` }}
              />
            </div>
          </div>

          <div className="mt-8 flex gap-3 justify-center flex-wrap">
            {!passed && (
              <Button
                variant="primary"
                onClick={async () => {
                  try {
                    const res = await api.get(`/student/levels/${levelId}/quiz`, { params: { reattempt: true } });
                    if (res.data) {
                      queryClient.setQueryData(['level-quiz', levelId], res.data);
                    }
                  } catch (e) {
                    console.error('Failed to start new attempt', e);
                  }
                  await queryClient.invalidateQueries({ queryKey: ['level-quiz', levelId] });
                  setPhase('start');
                  setResult(null);
                  setAnswers({});
                  setCurrentQ(0);
                  setTimeExpiredNotice(false);
                  restoredAnswersRef.current = false;
                  autoSubmitRef.current = false;
                }}
              >
                Retake Quiz
              </Button>
            )}
            <Link to={passed ? `/student/courses/${courseId}/learn` : `/student/courses/${courseId}`}>
              <Button variant={passed ? 'success' : 'secondary'}>
                {passed ? 'Continue to Assessment' : 'Back to Course'}
                <ArrowRight className="h-4 w-4" />
              </Button>
            </Link>
          </div>
        </div>
      </div>
    );
  }

  // ── ATTEMPT SCREEN ─────────────────────────────────────────────────────
  if (totalQuestions === 0) {
    return (
      <div className="animate-fadeIn">
        <Link to={`/student/courses/${courseId}`} className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 mb-4 transition-colors">
          <ArrowLeft className="h-4 w-4 mr-1.5" /> Back to Course
        </Link>
        <div className="mb-6">
          <h1 className="text-xl font-bold text-gray-900">{quizData.quizTitle || 'Level Quiz'}</h1>
        </div>
        <div className="bg-white rounded-xl border border-gray-200 p-8 text-center">
          <HelpCircle className="h-10 w-10 mx-auto text-gray-300 mb-3" />
          <p className="text-gray-500 font-medium">No questions available. Contact your instructor.</p>
        </div>
      </div>
    );
  }

  const question = questions[currentQ];
  const answeredCount = Object.keys(answers).length;
  const progressPercent = totalQuestions > 0 ? ((currentQ + 1) / totalQuestions) * 100 : 0;

  return (
    <div className="animate-fadeIn">
      {/* Sticky header with timer */}
      <div className="max-w-3xl mx-auto mt-2 mb-6 rounded-2xl border border-gray-200 bg-white shadow-sm px-6 py-4 sticky top-4 z-20">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setShowExitModal(true)}
              className="p-1.5 rounded-lg text-gray-400 hover:text-gray-700 hover:bg-gray-100 transition-colors cursor-pointer"
              title="Exit Quiz"
            >
              <ArrowLeft className="h-5 w-5" />
            </button>
            <div className="min-w-0">
              <h1 className="text-sm font-bold text-gray-800 truncate">{quizData.quizTitle || 'Level Quiz'}</h1>
              <div className="flex flex-wrap items-center gap-2 mt-1">
                <span className="text-xs text-gray-400 font-medium">Question {currentQ + 1} of {totalQuestions}</span>
                <Badge variant="green">Pass: {quizData.quizPassPercent}%</Badge>
              </div>
            </div>
          </div>
          <div className="flex items-center gap-2">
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
            <CountdownTimer deadlineAt={quizData.deadlineAt} onExpire={() => submitNow({ timeExpired: true })} />
          </div>
        </div>
        <div className="mt-3">
          <div className="h-2 bg-gray-100 rounded-full overflow-hidden">
            <div
              className="h-full bg-gradient-to-r from-indigo-500 to-violet-500 rounded-full transition-all duration-300"
              style={{ width: `${progressPercent}%` }}
            />
          </div>
          <div className="flex justify-between mt-1 text-xs text-gray-400">
            <span>{answeredCount} answered</span>
            <span>{totalQuestions - answeredCount} remaining</span>
          </div>
        </div>
      </div>

      {/* The question */}
      <div className="max-w-3xl mx-auto">
        <QuestionCard
          question={question}
          index={currentQ}
          total={totalQuestions}
          selectedAnswer={answers[question.questionId]}
          onSelect={(qId, text) => setAnswers(prev => ({ ...prev, [qId]: text }))}
        />

        {/* Navigation */}
        <div className="mt-6 flex items-center justify-between pb-8">
          <Button
            variant="secondary"
            onClick={() => setCurrentQ(prev => Math.max(0, prev - 1))}
            disabled={currentQ === 0}
          >
            <ArrowLeft className="h-4 w-4" /> Previous
          </Button>

          {currentQ < totalQuestions - 1 ? (
            <Button
              variant="primary"
              onClick={() => setCurrentQ(prev => prev + 1)}
            >
              Next <ArrowRight className="h-4 w-4" />
            </Button>
          ) : (
            <Button
              variant={answeredCount === totalQuestions ? 'success' : 'primary'}
              onClick={() => {
                if (answeredCount < totalQuestions) {
                  setShowSubmitConfirm(true);
                  return;
                }
                submitNow();
              }}
              loading={submitQuiz.isPending}
            >
              Submit Quiz
            </Button>
          )}
        </div>
      </div>

      {/* STU-026c: submit-with-unanswered confirm (replaces window.confirm) */}
      <ConfirmDialog
        isOpen={showSubmitConfirm}
        onClose={() => setShowSubmitConfirm(false)}
        onConfirm={async () => {
          setShowSubmitConfirm(false);
          submitNow();
        }}
        title="Submit quiz?"
        message={`You have answered ${answeredCount} of ${totalQuestions} questions. Unanswered questions will be marked as not attempted. Submit anyway?`}
        confirmLabel="Submit Quiz"
        variant="primary"
      />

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
                onClick={async () => {
                  isExitingRef.current = true;
                  setShowExitModal(false);
                  await exitFullscreen();
                  setPhase('start');
                }}
              >
                Yes, Exit Quiz
              </Button>
              <Button
                variant="primary"
                className="flex-1 order-1 sm:order-2 shadow-md shadow-indigo-600/20"
                onClick={async () => {
                  setShowExitModal(false);
                  await enterFullscreen();
                }}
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
