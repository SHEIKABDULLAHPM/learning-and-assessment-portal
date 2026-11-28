import { useState, useEffect, useRef, useMemo, useCallback } from 'react';
import { useParams, Link, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  CheckCircle2, XCircle, ArrowRight, ArrowLeft,
  Clock, AlertTriangle, ListChecks, Maximize2, Minimize2,
  Grid3x3, Bookmark, Eye, RotateCcw, Shield, LogOut,
  Award, Copy, Check, Save, HelpCircle,
} from 'lucide-react';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Modal from '../../components/ui/Modal';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import QuestionNavigator from '../../components/assessment/QuestionNavigator';
import portalLogo from '../../assets/portal-logo.png';
import { formatTime, cn, enterFullscreen, exitFullscreen, isFullscreenActive } from '../../lib/utils';
import { toast } from 'react-hot-toast';

/* -------------------------------------------------------------------------- */
/* Countdown Timer Component                                                  */
/* -------------------------------------------------------------------------- */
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
  }, [deadlineAt, onExpire]);

  if (!deadlineAt) {
    return (
      <span className="text-xs text-gray-400 font-medium px-2 py-1 rounded-md bg-gray-50 border border-gray-200">
        No time limit
      </span>
    );
  }

  const low = remaining <= 60;
  const medium = remaining <= 180;
  const color = low
    ? 'text-red-700 bg-red-50 border-red-200 animate-pulse'
    : medium
    ? 'text-amber-700 bg-amber-50 border-amber-200'
    : 'text-indigo-700 bg-indigo-50 border-indigo-200';

  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs sm:text-sm font-bold border tabular-nums shadow-2xs',
        color
      )}
      title="Remaining time — auto-submits when it reaches zero"
    >
      <Clock className="h-3.5 w-3.5 sm:h-4 sm:w-4" />
      {formatTime(remaining)}
    </span>
  );
}

/* -------------------------------------------------------------------------- */
/* Code Snippet Box with Copy Button                                         */
/* -------------------------------------------------------------------------- */
function CodeSnippetBox({ code }) {
  const [copied, setCopied] = useState(false);

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(code);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      toast.error('Failed to copy code snippet');
    }
  };

  return (
    <div className="relative rounded-xl overflow-hidden border border-slate-700 bg-slate-900 my-4 shadow-sm">
      <div className="flex items-center justify-between px-4 py-2 bg-slate-800/80 border-b border-slate-700 text-xs text-slate-300 font-mono">
        <span>Code Snippet</span>
        <button
          type="button"
          onClick={handleCopy}
          className="inline-flex items-center gap-1 text-[11px] text-slate-400 hover:text-white transition-colors"
          title="Copy code"
        >
          {copied ? <Check className="h-3.5 w-3.5 text-emerald-400" /> : <Copy className="h-3.5 w-3.5" />}
          {copied ? 'Copied' : 'Copy'}
        </button>
      </div>
      <pre className="p-4 text-xs font-mono text-slate-100 overflow-x-auto leading-relaxed">
        <code>{code}</code>
      </pre>
    </div>
  );
}

/* -------------------------------------------------------------------------- */
/* Main Level Quiz Page Component                                             */
/* -------------------------------------------------------------------------- */
export default function LevelQuizPage() {
  const { courseId, levelId, quizId } = useParams();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const [phase, setPhase] = useState('start'); // start | attempt | result
  const [isRetaking, setIsRetaking] = useState(false);
  const [currentQ, setCurrentQ] = useState(0);
  const [answers, setAnswers] = useState({});
  const [bookmarkSet, setBookmarkSet] = useState(new Set());
  const [reviewSet, setReviewSet] = useState(new Set());
  const [result, setResult] = useState(null);
  const [timeExpiredNotice, setTimeExpiredNotice] = useState(false);
  const [navigatorOpen, setNavigatorOpen] = useState(false);
  const [showExitModal, setShowExitModal] = useState(false);
  const [showSubmitConfirm, setShowSubmitConfirm] = useState(false);
  const [saveStatus, setSaveStatus] = useState('idle'); // idle | saving | saved
  const [isFullscreen, setIsFullscreen] = useState(isFullscreenActive());

  const isExitingRef = useRef(false);
  const autoSubmitRef = useRef(false);

  // Fetch Level Quiz Data (supports either quizId or levelId)
  const queryParam = quizId || levelId;
  const { data: quizData, isLoading, isError } = useQuery({
    queryKey: ['level-quiz', queryParam],
    queryFn: async () => {
      const endpoint = quizId
        ? `/student/quiz/${encodeURIComponent(quizId)}`
        : `/student/levels/${levelId}/quiz`;
      const res = await api.get(endpoint);
      return res.data;
    },
    enabled: Boolean(quizId || levelId),
  });

  const resolvedLevelId = levelId || quizData?.levelId;
  const resolvedQuizId = quizId || quizData?.encryptedQuizId || quizData?.quizId;
  const resolvedCourseId = courseId || quizData?.courseId;

  // Sync OpenSSL-compatible encrypted token to browser URL
  useEffect(() => {
    if (quizData?.encryptedQuizId && !window.location.pathname.includes(quizData.encryptedQuizId)) {
      window.history.replaceState(null, '', `/student/quiz/${quizData.encryptedQuizId}`);
    }
  }, [quizData?.encryptedQuizId]);

  const questions = useMemo(() => quizData?.questions || [], [quizData?.questions]);
  const totalQuestions = quizData?.questionCount ?? questions.length;
  const duration = quizData?.durationMinutes ?? 0;

  const isAttemptActive = Boolean(quizData?.startedAt && !quizData?.submitted && questions.length > 0);
  const currentPhase = (phase === 'start' && isAttemptActive) ? 'attempt' : phase;

  // Answered Set for QuestionNavigator
  const answeredSet = useMemo(() => {
    const set = new Set();
    Object.entries(answers).forEach(([qId, val]) => {
      if (val && String(val).trim()) set.add(String(qId));
    });
    return set;
  }, [answers]);

  const answeredCount = answeredSet.size;
  const currentQuestion = questions[currentQ];
  const currentQId = currentQuestion ? String(currentQuestion.questionId) : null;
  const currentAnswer = currentQId ? answers[currentQId] || '' : '';
  const isBookmarked = currentQId ? bookmarkSet.has(currentQId) : false;
  const isReviewed = currentQId ? reviewSet.has(currentQId) : false;

  // Toggle Bookmark
  const toggleBookmark = useCallback(() => {
    if (!currentQId) return;
    setBookmarkSet((prev) => {
      const next = new Set(prev);
      if (next.has(currentQId)) next.delete(currentQId);
      else next.add(currentQId);
      return next;
    });
  }, [currentQId]);

  // Toggle Review
  const toggleReview = useCallback(() => {
    if (!currentQId) return;
    setReviewSet((prev) => {
      const next = new Set(prev);
      if (next.has(currentQId)) next.delete(currentQId);
      else next.add(currentQId);
      return next;
    });
  }, [currentQId]);

  // Clear current response
  const clearCurrentAnswer = useCallback(() => {
    if (!currentQId) return;
    setAnswers((prev) => {
      const next = { ...prev };
      delete next[currentQId];
      return next;
    });
  }, [currentQId]);

  // Submit Quiz Mutation
  const submitQuiz = useMutation({
    mutationFn: async () => {
      if (!quizData?.quizId || quizData?.attemptId == null) {
        throw new Error('Quiz is not ready. Please refresh the page.');
      }
      const answerMap = {};
      Object.entries(answers).forEach(([qId, text]) => {
        if (text) answerMap[Number(qId)] = text;
      });
      const submitEndpoint = resolvedLevelId
        ? `/student/levels/${resolvedLevelId}/quiz/submit`
        : `/student/quiz/${encodeURIComponent(resolvedQuizId)}/submit`;
      const res = await api.post(submitEndpoint, {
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
        const evalEndpoint = resolvedLevelId
          ? `/student/levels/${resolvedLevelId}/quiz/evaluate`
          : `/student/quiz/${encodeURIComponent(resolvedQuizId)}/evaluate`;
        const levelRes = await api.post(evalEndpoint, {
          percentage: quizResult.percentage,
          quizId: quizData.quizId,
        });
        if (resolvedLevelId) {
          queryClient.invalidateQueries({ queryKey: ['level-dashboard', resolvedLevelId] });
          queryClient.invalidateQueries({ queryKey: ['level-assessment', resolvedLevelId] });
        }
        if (resolvedCourseId) {
          queryClient.invalidateQueries({ queryKey: ['course-levels', resolvedCourseId] });
        }
        queryClient.invalidateQueries({ queryKey: ['level-assessment'] });
        queryClient.invalidateQueries({ queryKey: ['bookable-slots'] });
        queryClient.invalidateQueries({ queryKey: ['my-courses'] });

        if (levelRes.data.passed) {
          toast.success('Quiz passed! Assessment is now unlocked.');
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
        autoSubmitRef.current = false;
        isExitingRef.current = false;
        if (answersStorageKey) {
          try { localStorage.removeItem(answersStorageKey); } catch { /* ignore */ }
        }
        try {
          const refetchEndpoint = resolvedQuizId
            ? `/student/quiz/${encodeURIComponent(resolvedQuizId)}`
            : `/student/levels/${resolvedLevelId}/quiz`;
          const res = await api.get(refetchEndpoint);
          const data = res.data;
          queryClient.setQueryData(['level-quiz', queryParam], data);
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
      autoSubmitRef.current = false;
      isExitingRef.current = false;
      toast.error(msg);
      setPhase('attempt');
    },
  });

  // Start Quiz Mutation
  const startQuiz = useMutation({
    mutationFn: async () => {
      const startEndpoint = resolvedLevelId
        ? `/student/levels/${resolvedLevelId}/quiz/start`
        : `/student/quiz/${encodeURIComponent(resolvedQuizId)}/start`;
      const res = await api.post(startEndpoint);
      return res.data;
    },
    onSuccess: async (data) => {
      if (data.attemptId !== quizData?.attemptId) {
        setAnswers({});
        setAnswersRestoredAttemptId(null);
        await queryClient.invalidateQueries({ queryKey: ['level-quiz'] });
      } else {
        queryClient.setQueryData(['level-quiz', queryParam], (prev) =>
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

  const submitNow = useCallback(async (opts = {}) => {
    if (autoSubmitRef.current) return;
    autoSubmitRef.current = true;
    isExitingRef.current = true;
    await exitFullscreen().catch(() => {});
    if (opts.timeExpired) setTimeExpiredNotice(true);
    submitQuiz.mutate();
  }, [submitQuiz]);

  // Fullscreen & Exit Detection during attempt
  useEffect(() => {
    if (currentPhase !== 'attempt') return;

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
  }, [currentPhase, submitQuiz.isPending]);

  // Re-entry & Answer Hydration
  const answersStorageKey = quizData?.attemptId != null
    ? `lap-level-quiz-answers:${resolvedLevelId || resolvedQuizId}:${quizData.attemptId}`
    : null;
  const [answersRestoredAttemptId, setAnswersRestoredAttemptId] = useState(null);
  const [answersHydrated, setAnswersHydrated] = useState(false);

  useEffect(() => {
    if (!quizData || !quizData.questions?.length || answersRestoredAttemptId === quizData?.attemptId) return;
    const saved = {};
    (quizData.questions || []).forEach((q) => {
      if (q.answer) saved[q.questionId] = q.answer;
    });
    let draft = {};
    if (answersStorageKey) {
      try {
        const raw = localStorage.getItem(answersStorageKey);
        if (raw) draft = JSON.parse(raw) || {};
      } catch { /* ignore corrupt */ }
    }
    const merged = { ...saved, ...draft };
    const timer = setTimeout(() => {
      if (Object.keys(merged).length > 0) {
        setAnswers((prev) => ({ ...merged, ...prev }));
      }
      setAnswersRestoredAttemptId(quizData?.attemptId);
      setAnswersHydrated(true);
    }, 0);
    return () => clearTimeout(timer);
  }, [quizData, answersStorageKey, answersRestoredAttemptId]);

  // LocalStorage draft sync
  useEffect(() => {
    if (!answersStorageKey || !answersHydrated) return;
    try {
      localStorage.setItem(answersStorageKey, JSON.stringify(answers));
    } catch { /* storage full */ }
  }, [answersStorageKey, answers, answersHydrated]);

  // Server-side debounced autosave
  const autosaveRef = useRef({ attemptId: null, saved: {} });
  useEffect(() => {
    const attemptId = quizData?.attemptId;
    if (!attemptId || !quizData?.startedAt || !answersHydrated) return undefined;
    if (autosaveRef.current.attemptId !== attemptId) {
      autosaveRef.current = { attemptId, saved: {} };
    }
    const saved = autosaveRef.current.saved;
    const changed = Object.entries(answers).filter(
      ([questionId, value]) => value != null && value !== '' && saved[questionId] !== value,
    );
    if (changed.length === 0) return undefined;

    const timer = setTimeout(() => {
      setSaveStatus('saving');
      const autosaveEndpoint = resolvedLevelId
        ? `/student/levels/${resolvedLevelId}/quiz/answer`
        : `/student/quiz/${encodeURIComponent(resolvedQuizId)}/answer`;
      Promise.all(
        changed.map(([questionId, value]) =>
          api.post(autosaveEndpoint, {
            attemptId,
            questionId: Number(questionId),
            answer: value,
          }).then(() => {
            saved[questionId] = value;
          })
        )
      )
        .then(() => {
          setSaveStatus('saved');
          setTimeout(() => setSaveStatus('idle'), 2500);
        })
        .catch(() => {
          setSaveStatus('idle');
        });
    }, 700);

    return () => clearTimeout(timer);
  }, [answers, answersHydrated, resolvedLevelId, resolvedQuizId, quizData?.attemptId, quizData?.startedAt]);

  const toggleFullscreenMode = async () => {
    if (isFullscreenActive()) {
      await exitFullscreen().catch(() => {});
      setIsFullscreen(false);
    } else {
      await enterFullscreen().catch(() => {});
      setIsFullscreen(true);
    }
  };

  /* ------------------------------------------------------------------------ */
  /* LOADING PHASE                                                            */
  /* ------------------------------------------------------------------------ */
  if (isLoading) {
    return (
      <div className="h-screen w-screen flex items-center justify-center bg-slate-50">
        <LoadingSpinner message="Preparing your quiz assessment..." className="h-64" />
      </div>
    );
  }

  /* ------------------------------------------------------------------------ */
  /* ERROR / NO QUIZ STATE                                                    */
  /* ------------------------------------------------------------------------ */
  if (isError || !quizData || !quizData.hasQuiz) {
    return (
      <div className="min-h-screen bg-slate-50 flex flex-col">
        <header className="h-16 border-b border-gray-200 bg-white px-6 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <img src={portalLogo} alt="Logo" className="h-8 w-8 object-contain" />
            <span className="font-bold text-lg text-slate-900 tracking-tight">SkillStreak</span>
          </div>
          <Link
            to={resolvedCourseId ? `/student/courses/${resolvedCourseId}` : '/student/courses'}
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 hover:text-indigo-600"
          >
            <ArrowLeft className="h-4 w-4" /> Back to Course
          </Link>
        </header>

        <div className="flex-1 flex items-center justify-center p-6">
          <div className="max-w-md w-full bg-white rounded-2xl border border-gray-200 p-8 text-center shadow-sm">
            <div className="w-14 h-14 rounded-2xl bg-indigo-50 border border-indigo-100 flex items-center justify-center mx-auto mb-4 text-indigo-600">
              <HelpCircle className="h-7 w-7" />
            </div>
            <h2 className="text-lg font-bold text-gray-900 mb-2">
              {isError ? 'Unable to load quiz' : 'No Quiz Available'}
            </h2>
            <p className="text-sm text-gray-500 mb-6">
              {isError
                ? 'We encountered an error loading this level quiz. Please try again.'
                : 'No quiz has been published for this level yet. Please check back later.'}
            </p>
            <Link to={resolvedCourseId ? `/student/courses/${resolvedCourseId}` : '/student/courses'}>
              <Button variant="primary" className="w-full">
                <ArrowLeft className="h-4 w-4 mr-2" /> Back to Course
              </Button>
            </Link>
          </div>
        </div>
      </div>
    );
  }

  /* ------------------------------------------------------------------------ */
  /* START SCREEN                                                             */
  /* ------------------------------------------------------------------------ */
  if (currentPhase === 'start') {
    return (
      <div className="min-h-screen bg-[#f8fafc] flex flex-col">
        {/* Top Header */}
        <header className="h-16 border-b border-gray-200 bg-white px-6 sm:px-8 flex items-center justify-between shrink-0 shadow-xs z-30">
          <div className="flex items-center gap-3">
            <img src={portalLogo} alt="Logo" className="h-8 w-8 object-contain shrink-0" />
            <span className="font-bold text-lg text-slate-900 tracking-tight">SkillStreak</span>
            <span className="text-slate-300">|</span>
            <span className="text-xs sm:text-sm font-semibold text-slate-700 truncate">
              {quizData.quizTitle || 'Level Quiz'}
            </span>
          </div>
          <Link
            to={resolvedCourseId ? `/student/courses/${resolvedCourseId}` : '/student/courses'}
            className="inline-flex items-center gap-2 px-3 py-1.5 rounded-lg text-xs font-semibold text-slate-600 hover:text-indigo-600 hover:bg-slate-50 transition-colors"
          >
            <ArrowLeft className="h-4 w-4" /> Back to Course
          </Link>
        </header>

        {/* Content Body */}
        <main className="flex-1 overflow-y-auto p-4 sm:p-6 lg:p-8 flex items-center justify-center">
          <div className="max-w-3xl w-full bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden animate-fadeIn">
            {/* Hero Banner */}
            <div className="bg-gradient-to-r from-indigo-600 via-indigo-700 to-violet-700 px-6 sm:px-8 py-8 text-white relative overflow-hidden">
              <div className="absolute right-0 top-0 translate-x-10 -translate-y-10 w-48 h-48 rounded-full bg-white/10 blur-2xl pointer-events-none" />
              <div className="relative z-10">
                <div className="flex items-center gap-2.5 mb-2">
                  <span className="px-2.5 py-0.5 rounded-md text-[11px] font-bold bg-white/20 text-white uppercase tracking-wider">
                    Level Quiz Assessment
                  </span>
                  {quizData.quizPassPercent && (
                    <span className="px-2.5 py-0.5 rounded-md text-[11px] font-bold bg-emerald-400/30 text-emerald-100 border border-emerald-300/30">
                      Pass Threshold: {quizData.quizPassPercent}%
                    </span>
                  )}
                </div>
                <h1 className="text-2xl sm:text-3xl font-black tracking-tight text-white mb-2">
                  {quizData.quizTitle || 'Level Quiz'}
                </h1>
                <p className="text-indigo-100 text-sm max-w-xl leading-relaxed">
                  {quizData.quizDescription || 'Evaluate your understanding of the concepts covered in this level to unlock the next progression stage.'}
                </p>
              </div>
            </div>

            {/* Quick Metrics Grid */}
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-px bg-slate-100 border-b border-slate-100">
              <div className="bg-white p-4 sm:p-5 text-center">
                <span className="text-xs font-semibold text-slate-400 uppercase tracking-wider block">Questions</span>
                <p className="text-xl sm:text-2xl font-black text-slate-800 mt-0.5">{totalQuestions}</p>
                <span className="text-[11px] text-slate-500">Multiple Choice</span>
              </div>
              <div className="bg-white p-4 sm:p-5 text-center">
                <span className="text-xs font-semibold text-slate-400 uppercase tracking-wider block">Duration</span>
                <p className="text-xl sm:text-2xl font-black text-indigo-600 mt-0.5">
                  {duration > 0 ? `${duration}m` : 'Open'}
                </p>
                <span className="text-[11px] text-slate-500">{duration > 0 ? 'Timed attempt' : 'Untimed'}</span>
              </div>
              <div className="bg-white p-4 sm:p-5 text-center">
                <span className="text-xs font-semibold text-slate-400 uppercase tracking-wider block">Passing Score</span>
                <p className="text-xl sm:text-2xl font-black text-emerald-600 mt-0.5">
                  {quizData.quizPassPercent}%
                </p>
                <span className="text-[11px] text-slate-500">Required to Clear</span>
              </div>
              <div className="bg-white p-4 sm:p-5 text-center">
                <span className="text-xs font-semibold text-slate-400 uppercase tracking-wider block">Total Marks</span>
                <p className="text-xl sm:text-2xl font-black text-slate-800 mt-0.5">
                  {quizData.totalMarks ?? totalQuestions}
                </p>
                <span className="text-[11px] text-slate-500">Maximum score</span>
              </div>
            </div>

            {/* Guidelines & Rules */}
            <div className="p-6 sm:p-8 space-y-6">
              <div>
                <h3 className="text-sm font-bold text-slate-900 uppercase tracking-wider mb-3 flex items-center gap-2">
                  <ListChecks className="h-4 w-4 text-indigo-600" /> Exam Instructions & Integrity Guidelines
                </h3>
                <ul className="text-xs sm:text-sm text-slate-600 space-y-2.5">
                  <li className="flex items-start gap-2">
                    <span className="h-1.5 w-1.5 rounded-full bg-indigo-600 mt-2 shrink-0" />
                    <span>The countdown timer starts <strong>the moment you click Start Quiz</strong>. Reading instructions does not consume your attempt time.</span>
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="h-1.5 w-1.5 rounded-full bg-indigo-600 mt-2 shrink-0" />
                    <span>Selected answers are <strong>automatically saved in real-time</strong>. If your browser closes or disconnects, your progress is preserved upon re-entry.</span>
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="h-1.5 w-1.5 rounded-full bg-indigo-600 mt-2 shrink-0" />
                    <span>You can <strong>Bookmark</strong> or <strong>Mark for Review</strong> questions and jump directly to them using the Question Navigator palette.</span>
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="h-1.5 w-1.5 rounded-full bg-indigo-600 mt-2 shrink-0" />
                    <span>When time runs out, the quiz will <strong>automatically submit</strong> all saved responses for immediate grading.</span>
                  </li>
                </ul>
              </div>

              {/* Previous Attempts Bar if available */}
              {quizData.attemptsMade > 0 && (
                <div className="bg-slate-50 border border-slate-200 rounded-xl p-4 flex items-center justify-between">
                  <div className="flex items-center gap-3">
                    <div className="h-9 w-9 rounded-lg bg-indigo-50 border border-indigo-100 flex items-center justify-center text-indigo-600 font-bold">
                      #{quizData.attemptsMade}
                    </div>
                    <div>
                      <p className="text-xs font-bold text-slate-800">Previous Attempt History</p>
                      <p className="text-xs text-slate-500">Total attempts completed: {quizData.attemptsMade}</p>
                    </div>
                  </div>
                  {quizData.lastScore != null && (
                    <div className="text-right">
                      <span className="text-[11px] font-semibold text-slate-400 block uppercase">Last Score</span>
                      <span className={cn('text-base font-bold', quizData.lastScore >= quizData.quizPassPercent ? 'text-emerald-600' : 'text-red-600')}>
                        {quizData.lastScore}%
                      </span>
                    </div>
                  )}
                </div>
              )}

              {/* Action Buttons */}
              <div className="flex items-center justify-between gap-4 pt-4 border-t border-slate-100">
                <Link
                  to={resolvedCourseId ? `/student/courses/${resolvedCourseId}` : '/student/courses'}
                  className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl text-sm font-semibold text-slate-600 hover:bg-slate-100 transition-colors"
                >
                  <ArrowLeft className="h-4 w-4" /> Cancel & Return
                </Link>
                <Button
                  variant="primary"
                  size="lg"
                  className="px-6 shadow-md shadow-indigo-600/20"
                  onClick={async () => {
                    await enterFullscreen().catch(() => {});
                    startQuiz.mutate();
                  }}
                  loading={startQuiz.isPending}
                >
                  {quizData.attemptsMade > 0 ? 'Start Next Attempt' : 'Start Quiz'}
                  <ArrowRight className="h-4 w-4 ml-2" />
                </Button>
              </div>
            </div>
          </div>
        </main>
      </div>
    );
  }

  /* ------------------------------------------------------------------------ */
  /* RESULT SCREEN                                                            */
  /* ------------------------------------------------------------------------ */
  if (currentPhase === 'result') {
    const passed = result?.passed ?? ((result?.percentage ?? 0) >= (quizData?.quizPassPercent ?? 50));
    const scorePct = Math.round(result?.percentage ?? 0);

    return (
      <div className="min-h-screen bg-[#f8fafc] flex flex-col">
        {/* Header */}
        <header className="h-16 border-b border-gray-200 bg-white px-6 sm:px-8 flex items-center justify-between shrink-0 shadow-xs z-30">
          <div className="flex items-center gap-3">
            <img src={portalLogo} alt="Logo" className="h-8 w-8 object-contain shrink-0" />
            <span className="font-bold text-lg text-slate-900 tracking-tight">SkillStreak</span>
            <span className="text-slate-300">|</span>
            <span className="text-xs sm:text-sm font-semibold text-slate-700">Quiz Evaluation Verdict</span>
          </div>
          <Link
            to={resolvedCourseId ? `/student/courses/${resolvedCourseId}` : '/student/courses'}
            className="inline-flex items-center gap-2 px-3 py-1.5 rounded-lg text-xs font-semibold text-slate-600 hover:text-indigo-600 hover:bg-slate-50"
          >
            <ArrowLeft className="h-4 w-4" /> Back to Course
          </Link>
        </header>

        <main className="flex-1 overflow-y-auto p-4 sm:p-6 lg:p-8 flex items-center justify-center">
          <div className="max-w-xl w-full bg-white rounded-2xl border border-gray-200 shadow-sm p-6 sm:p-8 text-center animate-fadeIn">
            {timeExpiredNotice && (
              <div className="mb-4 inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-amber-50 text-amber-800 text-xs font-semibold border border-amber-200">
                <AlertTriangle className="h-4 w-4 text-amber-600" />
                Time expired — quiz was auto-submitted
              </div>
            )}

            {passed ? (
              <div className="space-y-2">
                <div className="w-16 h-16 rounded-2xl bg-emerald-50 border border-emerald-200 flex items-center justify-center mx-auto text-emerald-600 shadow-xs">
                  <CheckCircle2 className="h-9 w-9" />
                </div>
                <h2 className="text-2xl font-black text-slate-900 tracking-tight">Quiz Cleared!</h2>
                <p className="text-xs sm:text-sm text-slate-500">
                  Congratulations! You have satisfied the passing criteria for this level quiz.
                </p>
              </div>
            ) : (
              <div className="space-y-2">
                <div className="w-16 h-16 rounded-2xl bg-rose-50 border border-rose-200 flex items-center justify-center mx-auto text-rose-600 shadow-xs">
                  <XCircle className="h-9 w-9" />
                </div>
                <h2 className="text-2xl font-black text-slate-900 tracking-tight">Quiz Incomplete</h2>
                <p className="text-xs sm:text-sm text-slate-500">
                  You did not meet the minimum required passing percentage. You can retake the quiz to progress.
                </p>
              </div>
            )}

            {/* Score Ring Display */}
            <div className="my-8 p-6 rounded-2xl bg-slate-50 border border-slate-100">
              <span className="text-xs font-bold text-slate-400 uppercase tracking-widest block mb-1">
                Your Final Score
              </span>
              <p className={cn('text-6xl font-black tracking-tight tabular-nums', passed ? 'text-emerald-600' : 'text-rose-600')}>
                {scorePct}%
              </p>
              <div className="flex items-center justify-center gap-4 mt-3 text-xs font-semibold text-slate-500">
                <span>Passing Required: <strong className="text-slate-800">{quizData.quizPassPercent}%</strong></span>
                <span>•</span>
                <span>Answered: <strong className="text-slate-800">{answeredCount} of {totalQuestions}</strong></span>
              </div>
            </div>

            {/* Action Bar */}
            <div className="flex flex-col sm:flex-row gap-3 justify-center">
              {!passed && (
                <Button
                  variant="primary"
                  className="flex-1"
                  loading={isRetaking}
                  disabled={isRetaking}
                  onClick={async () => {
                    if (isRetaking) return;
                    setIsRetaking(true);
                    try {
                      const reattemptEndpoint = resolvedQuizId
                        ? `/student/quiz/${encodeURIComponent(resolvedQuizId)}/reattempt`
                        : `/student/levels/${resolvedLevelId}/quiz/reattempt`;
                      await api.post(reattemptEndpoint);
                      await queryClient.invalidateQueries({ queryKey: ['level-quiz'] });
                      setPhase('start');
                      setResult(null);
                      setAnswers({});
                      setCurrentQ(0);
                      setBookmarkSet(new Set());
                      setReviewSet(new Set());
                      setTimeExpiredNotice(false);
                      setAnswersRestoredAttemptId(null);
                      autoSubmitRef.current = false;
                    } catch (e) {
                      toast.error(e.response?.data?.message || 'Could not start retake attempt.');
                    } finally {
                      setIsRetaking(false);
                    }
                  }}
                >
                  <RotateCcw className="h-4 w-4 mr-2" /> Retake Quiz
                </Button>
              )}
              <Link
                to={passed ? (resolvedCourseId ? `/student/courses/${resolvedCourseId}/learn` : '/student/courses') : (resolvedCourseId ? `/student/courses/${resolvedCourseId}` : '/student/courses')}
                className={passed ? 'w-full' : 'flex-1'}
              >
                <Button variant={passed ? 'success' : 'secondary'} className="w-full">
                  {passed ? 'Continue to Assessment' : 'Back to Course'}
                  <ArrowRight className="h-4 w-4 ml-2" />
                </Button>
              </Link>
            </div>
          </div>
        </main>
      </div>
    );
  }

  /* ------------------------------------------------------------------------ */
  /* ACTIVE ATTEMPT SCREEN (THE REFERENCE MCQ ASSESSMENT INTERFACE)            */
  /* ------------------------------------------------------------------------ */
  const options = currentQuestion
    ? [
        { key: 'A', text: currentQuestion.optionA },
        { key: 'B', text: currentQuestion.optionB },
        { key: 'C', text: currentQuestion.optionC },
        { key: 'D', text: currentQuestion.optionD },
      ].filter((o) => o.text)
    : [];

  return (
    <div className="h-screen w-screen max-h-screen bg-[#f8fafc] flex flex-col overflow-hidden select-none">
      {/* ── Top Assessment Header ──────────────────────────────────────── */}
      <header className="h-16 border-b border-gray-200 bg-white px-4 sm:px-6 flex items-center justify-between shrink-0 z-30 shadow-xs">
        {/* Left: Brand & Quiz Details */}
        <div className="flex items-center gap-3 min-w-0">
          <img src={portalLogo} alt="Logo" className="h-8 w-8 object-contain shrink-0" />
          <span className="font-bold text-base text-slate-900 tracking-tight hidden sm:inline">
            SkillStreak
          </span>
          <span className="text-slate-300 hidden sm:inline">|</span>
          <div className="flex items-center gap-2 min-w-0">
            <span className="px-2 py-0.5 text-xs font-semibold rounded-md bg-indigo-50 text-indigo-700 border border-indigo-200 shrink-0">
              Level Quiz
            </span>
            <span className="text-xs sm:text-sm font-semibold text-slate-800 truncate max-w-[140px] sm:max-w-xs">
              {quizData.quizTitle || 'Quiz Assessment'}
            </span>
          </div>
        </div>

        {/* Right: Autosave status, Timer, Controls */}
        <div className="flex items-center gap-2 sm:gap-3">
          {/* Real-time Save status */}
          <div className="hidden md:flex items-center gap-1.5 text-xs font-medium text-slate-400">
            {saveStatus === 'saving' ? (
              <span className="inline-flex items-center gap-1 text-amber-600">
                <span className="h-2.5 w-2.5 rounded-full border-2 border-amber-600 border-t-transparent animate-spin" />
                Saving...
              </span>
            ) : saveStatus === 'saved' ? (
              <span className="inline-flex items-center gap-1 text-emerald-600">
                <Check className="h-3.5 w-3.5" />
                Saved
              </span>
            ) : (
              <span className="inline-flex items-center gap-1 text-slate-400">
                <Save className="h-3.5 w-3.5" />
                Auto-save
              </span>
            )}
          </div>

          <div className="hidden sm:block h-6 w-px bg-slate-200" />

          {/* Countdown Timer */}
          <CountdownTimer
            deadlineAt={quizData.deadlineAt}
            onExpire={() => submitNow({ timeExpired: true })}
          />

          {/* Fullscreen Toggle */}
          <button
            type="button"
            onClick={toggleFullscreenMode}
            className="p-2 rounded-lg text-slate-500 hover:text-indigo-600 hover:bg-slate-100 transition-colors"
            title={isFullscreen ? 'Exit Fullscreen' : 'Enter Fullscreen'}
          >
            {isFullscreen ? <Minimize2 className="h-4 w-4" /> : <Maximize2 className="h-4 w-4" />}
          </button>

          {/* Question Palette Drawer Trigger */}
          <button
            type="button"
            onClick={() => setNavigatorOpen(true)}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold text-indigo-700 bg-indigo-50 hover:bg-indigo-100 border border-indigo-200 rounded-lg transition-colors cursor-pointer"
            title="Open Question Navigator"
          >
            <Grid3x3 className="h-4 w-4" />
            <span className="hidden sm:inline">Questions</span>
            <span className="px-1.5 py-0.2 rounded-full bg-indigo-600 text-white text-[11px] font-bold">
              {answeredCount}/{totalQuestions}
            </span>
          </button>

          {/* Exit Quiz Button */}
          <button
            type="button"
            onClick={() => setShowExitModal(true)}
            className="inline-flex items-center gap-1 px-2.5 sm:px-3 py-1.5 text-xs font-semibold text-slate-600 bg-white hover:bg-slate-100 border border-slate-200 rounded-lg transition-colors cursor-pointer"
            title="Leave the quiz"
          >
            <LogOut className="h-3.5 w-3.5 text-slate-500" />
            <span className="hidden sm:inline">Exit</span>
          </button>

          {/* Submit Quiz CTA */}
          <button
            type="button"
            onClick={() => setShowSubmitConfirm(true)}
            disabled={submitQuiz.isPending}
            className="inline-flex items-center gap-1.5 px-3.5 sm:px-4 py-1.5 text-xs font-bold bg-emerald-600 hover:bg-emerald-700 text-white rounded-lg shadow-xs transition-colors cursor-pointer disabled:opacity-50"
          >
            <CheckCircle2 className="h-4 w-4" />
            <span>Submit</span>
          </button>
        </div>
      </header>

      {/* ── Main Assessment Body (Split Layout with Fixed Footer) ─────── */}
      <div className="flex-1 flex min-h-0 overflow-hidden">
        {/* Left / Center: Question Canvas */}
        <div className="flex-1 flex flex-col min-w-0 bg-white overflow-hidden">
          {/* Question Subheader Toolbar */}
          <div className="px-4 sm:px-6 py-2.5 bg-slate-50 border-b border-gray-200 flex items-center justify-between shrink-0">
            <div className="flex items-center gap-2">
              <span className="text-xs font-bold text-slate-800">
                Question {currentQ + 1} <span className="font-normal text-slate-400">of {totalQuestions}</span>
              </span>
              <span className="text-slate-300">•</span>
              <span className="text-[11px] font-semibold text-slate-500 bg-white px-2 py-0.5 rounded border border-slate-200">
                Single Choice
              </span>
              <span className="text-[11px] font-semibold text-indigo-700 bg-indigo-50 px-2 py-0.5 rounded border border-indigo-100">
                {quizData.marksPerQuestion || 1} Mark
              </span>
            </div>

            {/* Quick Action Badges */}
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={toggleBookmark}
                className={cn(
                  'inline-flex items-center gap-1 rounded-lg px-2.5 py-1 text-xs font-medium border transition-colors cursor-pointer',
                  isBookmarked
                    ? 'bg-amber-50 text-amber-700 border-amber-300 font-semibold'
                    : 'text-slate-500 border-slate-200 hover:bg-white hover:text-amber-600'
                )}
                title="Bookmark question"
              >
                <Bookmark className={cn('h-3.5 w-3.5', isBookmarked && 'fill-amber-500 text-amber-500')} />
                <span className="hidden sm:inline">{isBookmarked ? 'Bookmarked' : 'Bookmark'}</span>
              </button>

              <button
                type="button"
                onClick={toggleReview}
                className={cn(
                  'inline-flex items-center gap-1 rounded-lg px-2.5 py-1 text-xs font-medium border transition-colors cursor-pointer',
                  isReviewed
                    ? 'bg-violet-50 text-violet-700 border-violet-300 font-semibold'
                    : 'text-slate-500 border-slate-200 hover:bg-white hover:text-violet-600'
                )}
                title="Mark for review"
              >
                <Eye className={cn('h-3.5 w-3.5', isReviewed && 'text-violet-600 fill-violet-600')} />
                <span className="hidden sm:inline">{isReviewed ? 'Marked for Review' : 'Review'}</span>
              </button>

              {currentAnswer && (
                <button
                  type="button"
                  onClick={clearCurrentAnswer}
                  className="inline-flex items-center gap-1 rounded-lg px-2.5 py-1 text-xs font-medium text-slate-500 border border-slate-200 hover:text-rose-600 hover:border-rose-200 hover:bg-rose-50 transition-colors cursor-pointer"
                  title="Clear selected option"
                >
                  <RotateCcw className="h-3 w-3" />
                  <span className="hidden sm:inline">Clear</span>
                </button>
              )}
            </div>
          </div>

          {/* Question Content & Option Area */}
          <div className="flex-1 overflow-y-auto p-4 sm:p-6 lg:p-8 max-w-4xl w-full mx-auto">
            {currentQuestion ? (
              <div className="space-y-6">
                {/* Question Statement */}
                <div className="flex items-start gap-4">
                  <span className="inline-flex items-center justify-center w-8 h-8 rounded-lg text-sm font-black shrink-0 bg-indigo-600 text-white shadow-xs">
                    {currentQ + 1}
                  </span>
                  <div className="flex-1 pt-0.5">
                    <p className="text-base sm:text-lg font-semibold text-slate-900 leading-relaxed whitespace-pre-wrap">
                      {currentQuestion.questionText}
                    </p>
                    {currentQuestion.code && <CodeSnippetBox code={currentQuestion.code} />}
                  </div>
                </div>

                {/* Option Cards */}
                <div className="space-y-3 pt-2">
                  <p className="text-xs font-bold text-slate-400 uppercase tracking-wider mb-2">
                    Select one option:
                  </p>
                  {options.map((opt) => {
                    const isSelected = currentAnswer === opt.text;
                    return (
                      <div
                        key={opt.key}
                        onClick={() => {
                          setAnswers((prev) => ({
                            ...prev,
                            [currentQuestion.questionId]: opt.text,
                          }));
                        }}
                        className={cn(
                          'w-full flex items-center gap-4 p-4 rounded-xl border transition-all cursor-pointer select-none group',
                          isSelected
                            ? 'border-indigo-600 bg-indigo-50/70 ring-2 ring-indigo-500/20 shadow-xs'
                            : 'border-slate-200 bg-white hover:border-indigo-300 hover:bg-indigo-50/20'
                        )}
                      >
                        {/* Option Letter Badge */}
                        <span
                          className={cn(
                            'w-8 h-8 rounded-lg flex items-center justify-center font-bold text-sm shrink-0 transition-colors',
                            isSelected
                              ? 'bg-indigo-600 text-white shadow-xs'
                              : 'bg-slate-100 text-slate-600 border border-slate-200 group-hover:border-indigo-300 group-hover:bg-indigo-50 group-hover:text-indigo-600'
                          )}
                        >
                          {opt.key}
                        </span>

                        {/* Option Text */}
                        <span
                          className={cn(
                            'flex-1 text-sm sm:text-base leading-snug',
                            isSelected ? 'font-semibold text-indigo-950' : 'text-slate-800'
                          )}
                        >
                          {opt.text}
                        </span>

                        {/* Radio Check Circle */}
                        <span
                          className={cn(
                            'w-5 h-5 rounded-full border-2 flex items-center justify-center shrink-0 transition-colors',
                            isSelected
                              ? 'border-indigo-600 bg-indigo-600 text-white'
                              : 'border-slate-300 group-hover:border-indigo-400'
                          )}
                        >
                          {isSelected && <span className="h-2 w-2 rounded-full bg-white" />}
                        </span>
                      </div>
                    );
                  })}
                </div>
              </div>
            ) : (
              <div className="py-20 text-center text-slate-400">
                <HelpCircle className="h-10 w-10 mx-auto mb-2 text-slate-300" />
                <p>Question not found.</p>
              </div>
            )}
          </div>

          {/* Sticky Bottom Navigation Footer */}
          <footer className="h-16 px-4 sm:px-6 bg-white border-t border-gray-200 flex items-center justify-between shrink-0">
            <Button
              variant="secondary"
              onClick={() => setCurrentQ((p) => Math.max(0, p - 1))}
              disabled={currentQ === 0}
              className="gap-1.5"
            >
              <ArrowLeft className="h-4 w-4" /> Previous
            </Button>

            <div className="flex items-center gap-3">
              <Button
                variant="secondary"
                onClick={() => {
                  toggleReview();
                  if (currentQ < totalQuestions - 1) {
                    setCurrentQ((p) => p + 1);
                  }
                }}
                className={cn(
                  'hidden sm:inline-flex gap-1.5',
                  isReviewed && 'text-violet-700 bg-violet-50 border-violet-200'
                )}
              >
                <Eye className="h-4 w-4" /> Mark & Next
              </Button>

              {currentQ < totalQuestions - 1 ? (
                <Button
                  variant="primary"
                  onClick={() => setCurrentQ((p) => p + 1)}
                  className="gap-1.5"
                >
                  Next <ArrowRight className="h-4 w-4" />
                </Button>
              ) : (
                <Button
                  variant="primary"
                  onClick={() => setShowSubmitConfirm(true)}
                  className="gap-1.5 bg-emerald-600 hover:bg-emerald-700 border-emerald-600 text-white"
                >
                  Review & Submit <CheckCircle2 className="h-4 w-4" />
                </Button>
              )}
            </div>
          </footer>
        </div>
      </div>

      {/* ── Question Navigator Slide-in Drawer ─────────────────────────── */}
      <QuestionNavigator
        open={navigatorOpen}
        onClose={() => setNavigatorOpen(false)}
        questions={questions}
        activeQuestionIdx={currentQ}
        onSelect={(idx) => setCurrentQ(idx)}
        answeredSet={answeredSet}
        bookmarkSet={bookmarkSet}
        reviewSet={reviewSet}
        assessmentTypeName={quizData?.quizTitle || 'Level Quiz'}
      />

      {/* ── Submit Confirmation Modal ─────────────────────────────────── */}
      <Modal
        isOpen={showSubmitConfirm}
        onClose={() => setShowSubmitConfirm(false)}
        title="Submit Quiz Assessment?"
        subtitle="Please review your attempt before final submission"
        icon={CheckCircle2}
        size="md"
      >
        <div className="space-y-4">
          <div className="grid grid-cols-3 gap-2 text-center">
            <div className="p-3 rounded-xl bg-slate-50 border border-slate-100">
              <span className="text-[11px] font-bold text-slate-400 uppercase">Answered</span>
              <p className="text-xl font-black text-emerald-600">{answeredCount}</p>
            </div>
            <div className="p-3 rounded-xl bg-slate-50 border border-slate-100">
              <span className="text-[11px] font-bold text-slate-400 uppercase">Review</span>
              <p className="text-xl font-black text-violet-600">{reviewSet.size}</p>
            </div>
            <div className="p-3 rounded-xl bg-slate-50 border border-slate-100">
              <span className="text-[11px] font-bold text-slate-400 uppercase">Unanswered</span>
              <p className="text-xl font-black text-rose-600">{totalQuestions - answeredCount}</p>
            </div>
          </div>

          {totalQuestions - answeredCount > 0 && (
            <div className="p-3 rounded-xl bg-amber-50 border border-amber-200 text-amber-800 text-xs flex items-start gap-2">
              <AlertTriangle className="h-4 w-4 text-amber-600 shrink-0 mt-0.5" />
              <span>
                You have <strong>{totalQuestions - answeredCount} unanswered</strong> question(s). Unanswered questions will receive zero marks.
              </span>
            </div>
          )}

          <p className="text-xs text-slate-500 leading-relaxed">
            Once submitted, your answers will be immediately evaluated server-side and recorded toward your level progression.
          </p>

          <div className="flex gap-2 pt-2 border-t border-slate-100">
            <Button
              variant="secondary"
              className="flex-1"
              onClick={() => setShowSubmitConfirm(false)}
            >
              Return to Quiz
            </Button>
            <Button
              variant="primary"
              className="flex-1 bg-emerald-600 hover:bg-emerald-700 text-white"
              onClick={() => {
                setShowSubmitConfirm(false);
                submitNow();
              }}
              loading={submitQuiz.isPending}
            >
              Confirm & Submit
            </Button>
          </div>
        </div>
      </Modal>

      {/* ── Exit Confirmation Modal ───────────────────────────────────── */}
      <Modal
        isOpen={showExitModal}
        onClose={() => setShowExitModal(false)}
        title="Exit Quiz Attempt?"
        subtitle="Your attempt is currently active"
        icon={AlertTriangle}
        size="md"
      >
        <div className="space-y-4">
          <p className="text-sm text-slate-600 leading-relaxed">
            You are taking an active quiz attempt. Leaving the exam window will interrupt your progress and may forfeit remaining time.
          </p>
          <div className="flex gap-2 pt-2 border-t border-slate-100">
            <Button
              variant="secondary"
              className="flex-1 text-rose-600 border-rose-200 hover:bg-rose-50"
              onClick={async () => {
                isExitingRef.current = true;
                setShowExitModal(false);
                await exitFullscreen().catch(() => {});
                navigate(resolvedCourseId ? `/student/courses/${resolvedCourseId}` : '/student/courses');
              }}
            >
              Yes, Exit to Course
            </Button>
            <Button
              variant="primary"
              className="flex-1"
              onClick={async () => {
                setShowExitModal(false);
                await enterFullscreen().catch(() => {});
              }}
            >
              Resume Quiz
            </Button>
          </div>
        </div>
      </Modal>
    </div>
  );
}
