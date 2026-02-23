import { useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  HelpCircle, CheckCircle, XCircle, ArrowLeft, RotateCcw,
  Loader2, Clock, BookOpen, AlertCircle, ChevronLeft, ChevronRight,
  Hash, BarChart2,
} from 'lucide-react';
import api from '../../lib/axios';
import toast from 'react-hot-toast';

export default function StudentQuizPage() {
  const { courseId, moduleId } = useParams();
  const [selectedAnswers, setSelectedAnswers] = useState({});
  const [submitted, setSubmitted] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [result, setResult] = useState(null);
  const [quizStarted, setQuizStarted] = useState(false);
  const [timeElapsed, setTimeElapsed] = useState(0);
  const [timerRef, setTimerRef] = useState(null);
  const [currentQuestionIndex, setCurrentQuestionIndex] = useState(0);

  const userId = localStorage.getItem('userId');

  // Fetch previous attempts for this module
  const { data: previousAttempts = [], refetch: refetchAttempts } = useQuery({
    queryKey: ['quiz-attempts', moduleId, userId],
    queryFn: async () => {
      if (!userId) return [];
      const res = await api.get(`/modules/${moduleId}/quizzes/attempts`, {
        params: { userId: parseInt(userId) },
      });
      return res.data || [];
    },
    retry: false,
    refetchOnWindowFocus: false,
  });

  // Fetch a randomized quiz from the question pool for this module
  const { data: quiz, isLoading, isError, refetch } = useQuery({
    queryKey: ['student-quiz-random', moduleId],
    queryFn: async () => {
      const res = await api.get(`/modules/${moduleId}/quizzes/random`, {
        params: { numQuestions: 10 },
      });
      // If the server returns an error object instead of a quiz
      if (res.data?.error) return null;
      return res.data;
    },
    retry: false,
    refetchOnWindowFocus: false,
  });

  const questions = quiz?.questions || [];
  const hasQuiz = questions.length > 0;

  const startQuiz = () => {
    setQuizStarted(true);
    setSelectedAnswers({});
    setSubmitted(false);
    setResult(null);
    setTimeElapsed(0);
    setCurrentQuestionIndex(0);
    const interval = setInterval(() => setTimeElapsed((t) => t + 1), 1000);
    setTimerRef(interval);
  };

  const handleSelect = (questionId, option) => {
    if (submitted) return;
    setSelectedAnswers((prev) => ({ ...prev, [questionId]: option }));
  };

  const handleSubmit = async () => {
    if (Object.keys(selectedAnswers).length < questions.length) {
      toast.error('Please answer all questions before submitting.');
      return;
    }
    if (timerRef) clearInterval(timerRef);
    setSubmitting(true);

    try {
      const userId = localStorage.getItem('userId');

      // Submit to backend for evaluation and saving the attempt
      const { data } = await api.post(
        `/modules/${moduleId}/quizzes/${quiz.quizId}/submit`,
        {
          answers: selectedAnswers,
          userId: userId ? parseInt(userId) : null,
        }
      );

      setResult(data);
      setSubmitted(true);
      refetchAttempts();

      const pct = data.percentage;
      if (pct >= 80) toast.success(`Excellent! You scored ${pct}%`);
      else if (pct >= 50) toast('Good effort! Keep practicing.', { icon: '💪' });
      else toast('Keep studying and try again!', { icon: '📖' });
    } catch (error) {
      console.error('Quiz submission error:', error);
      toast.error('Failed to submit quiz. Please try again.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleRetry = () => {
    setSelectedAnswers({});
    setSubmitted(false);
    setResult(null);
    setTimeElapsed(0);
    setCurrentQuestionIndex(0);
    const interval = setInterval(() => setTimeElapsed((t) => t + 1), 1000);
    setTimerRef(interval);
    // Refetch a fresh randomized quiz so each retry has new questions/order
    refetch();
  };

  const goToNextQuestion = () => {
    if (currentQuestionIndex < questions.length - 1) {
      setCurrentQuestionIndex((i) => i + 1);
    }
  };

  const goToPrevQuestion = () => {
    if (currentQuestionIndex > 0) {
      setCurrentQuestionIndex((i) => i - 1);
    }
  };

  const formatTime = (secs) => {
    const m = Math.floor(secs / 60);
    const s = secs % 60;
    return `${m}:${s.toString().padStart(2, '0')}`;
  };

  const score = result?.score ?? null;
  const percentage = result?.percentage ?? null;
  const questionResults = result?.questionResults || [];

  // Build a lookup: questionId -> { selectedOption, correctOption, correct }
  const resultMap = {};
  for (const qr of questionResults) {
    resultMap[qr.questionId] = qr;
  }

  // ─── Loading ──────────────────────────────────────────────────────────────
  if (isLoading) {
    return (
      <div className="min-h-screen bg-gray-50 flex items-center justify-center">
        <div className="text-center">
          <Loader2 className="h-10 w-10 text-gray-600 animate-spin mx-auto mb-4" />
          <p className="text-gray-500 font-medium">Loading quiz...</p>
        </div>
      </div>
    );
  }

  // ─── Error / No quiz available ────────────────────────────────────────────
  if (isError || !hasQuiz) {
    return (
      <div className="min-h-screen bg-gray-50 flex items-center justify-center p-4">
        <div className="text-center max-w-md">
          <div className="bg-white rounded-2xl shadow-sm border border-gray-200 p-10">
            <AlertCircle className="h-16 w-16 text-gray-300 mx-auto mb-5" />
            <h2 className="text-xl font-bold text-gray-800 mb-2">No Quiz Available</h2>
            <p className="text-gray-500 text-sm mb-6">
              The instructor hasn&apos;t created a quiz for this module yet. Check back later!
            </p>
            <Link
              to={`/student/courses/${courseId}/learn`}
              className="inline-flex items-center px-5 py-2.5 bg-gray-900 text-white rounded-lg hover:bg-gray-800 font-medium text-sm transition-colors"
            >
              <ArrowLeft className="h-4 w-4 mr-2" /> Back to Course
            </Link>
          </div>
        </div>
      </div>
    );
  }

  // ─── Quiz Intro (before starting) ────────────────────────────────────────
  if (!quizStarted) {
    const bestAttempt = previousAttempts.length > 0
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
              {previousAttempts.length > 0 && (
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

              <div className="bg-gray-50 border border-gray-200 rounded-xl p-4">
                <h3 className="text-sm font-semibold text-gray-700 mb-2">Instructions</h3>
                <ul className="text-xs text-gray-500 space-y-1.5">
                  <li>• Read each question carefully before selecting an answer.</li>
                  <li>• You must answer all questions before submitting.</li>
                  <li>• Results will be shown immediately after submission.</li>
                  <li>• You can retry the quiz as many times as you want.</li>
                </ul>
              </div>

              <div className="flex gap-3 pt-2">
                <Link
                  to={`/student/courses/${courseId}/learn`}
                  className="flex-1 px-4 py-3 border border-gray-200 text-gray-700 rounded-xl hover:bg-gray-50 font-medium text-center text-sm transition-colors"
                >
                  <ArrowLeft className="h-4 w-4 inline mr-1" /> Back
                </Link>
                <button
                  onClick={startQuiz}
                  className="flex-1 px-4 py-3 bg-gray-900 text-white rounded-xl hover:bg-gray-800 font-semibold text-sm transition-colors"
                >
                  {previousAttempts.length > 0 ? 'Retake Quiz' : 'Start Quiz'}
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>
    );
  }

  // ─── Results Screen ───────────────────────────────────────────────────────
  if (submitted) {
    const attemptNumber = previousAttempts.length;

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
          {/* Score card — minimal, no colors */}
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
                    {Math.max(...previousAttempts.map(a => a.percentage))}%
                  </p>
                  <p className="text-xs text-gray-500">Best Score</p>
                </div>
              )}
            </div>

            <div className="flex gap-3 justify-center mt-6">
              <button
                onClick={handleRetry}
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
                <div
                  key={q.questionId}
                  className="bg-white rounded-xl border border-gray-200 p-5"
                >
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
                          {isThisSelected && !isThisCorrect && <span className="ml-2 text-xs font-medium text-gray-400">✗ your answer</span>}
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

  // ─── Quiz In Progress (One question at a time) ────────────────────────────
  const answeredCount = Object.keys(selectedAnswers).length;
  const progress = Math.round(((currentQuestionIndex + 1) / questions.length) * 100);
  const currentQuestion = questions[currentQuestionIndex];
  const isLastQuestion = currentQuestionIndex === questions.length - 1;
  const isFirstQuestion = currentQuestionIndex === 0;
  const currentAnswered = currentQuestion && selectedAnswers[currentQuestion.questionId];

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
              <p className="text-xs text-gray-400">Question {currentQuestionIndex + 1} of {questions.length}</p>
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
            <div className="flex items-start gap-4 mb-6">
              <span className="inline-flex items-center justify-center w-10 h-10 rounded-full text-sm font-bold shrink-0 bg-gray-200 text-gray-700">
                {currentQuestionIndex + 1}
              </span>
              <p className="text-gray-800 font-semibold text-lg leading-relaxed pt-1">
                {currentQuestion.questionText}
              </p>
            </div>

            {/* Options */}
            <div className="grid gap-3 pl-14">
              {['A', 'B', 'C', 'D'].map((optKey) => {
                const value = currentQuestion[`option${optKey}`];
                if (!value) return null;
                const isSelected = selectedAnswers[currentQuestion.questionId] === optKey;
                return (
                  <button
                    key={optKey}
                    onClick={() => handleSelect(currentQuestion.questionId, optKey)}
                    className={`w-full text-left px-5 py-4 rounded-xl border-2 transition-all duration-200 text-sm font-medium flex items-center gap-3 ${
                      isSelected
                        ? 'border-gray-900 bg-gray-50 text-gray-900 shadow-sm scale-[1.01]'
                        : 'border-gray-200 hover:border-gray-400 hover:bg-gray-50 text-gray-700'
                    }`}
                  >
                    <span className={`inline-flex items-center justify-center w-8 h-8 rounded-lg font-bold text-xs shrink-0 ${
                      isSelected ? 'bg-gray-900 text-white' : 'bg-gray-100 text-gray-600'
                    }`}>
                      {optKey}
                    </span>
                    <span className="flex-1">{value}</span>
                    {isSelected && (
                      <CheckCircle className="h-5 w-5 text-gray-900 shrink-0" />
                    )}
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
            onClick={goToPrevQuestion}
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
              onClick={handleSubmit}
              disabled={answeredCount < questions.length || submitting}
              className="inline-flex items-center px-6 py-2.5 bg-gray-900 text-white rounded-xl hover:bg-gray-800 font-semibold text-sm disabled:opacity-40 disabled:cursor-not-allowed transition-colors"
            >
              {submitting ? (
                <><Loader2 className="inline animate-spin h-4 w-4 mr-2" />Submitting...</>
              ) : (
                <>Submit Quiz <CheckCircle className="h-4 w-4 ml-2" /></>
              )}
            </button>
          ) : (
            <button
              onClick={goToNextQuestion}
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
