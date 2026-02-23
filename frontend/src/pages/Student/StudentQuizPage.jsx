import { useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Loader2, AlertCircle, ArrowLeft } from 'lucide-react';
import api from '../../lib/axios';
import toast from 'react-hot-toast';
import QuizIntro from '../../components/student/QuizIntro';
import QuizResults from '../../components/student/QuizResults';
import QuizInProgress from '../../components/student/QuizInProgress';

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

  // Fetch a randomized quiz from the question pool
  const { data: quiz, isLoading, isError, refetch } = useQuery({
    queryKey: ['student-quiz-random', moduleId],
    queryFn: async () => {
      const res = await api.get(`/modules/${moduleId}/quizzes/random`, {
        params: { numQuestions: 10 },
      });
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
      else if (pct >= 50) toast('Good effort! Keep practicing.', { icon: '\uD83D\uDCAA' });
      else toast('Keep studying and try again!', { icon: '\uD83D\uDCD6' });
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
    refetch();
  };

  // Loading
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

  // Error / No quiz available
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

  // Quiz Intro
  if (!quizStarted) {
    return (
      <QuizIntro
        courseId={courseId}
        quiz={quiz}
        previousAttempts={previousAttempts}
        onStart={startQuiz}
      />
    );
  }

  // Results Screen
  if (submitted) {
    return (
      <QuizResults
        courseId={courseId}
        questions={questions}
        result={result}
        previousAttempts={previousAttempts}
        timeElapsed={timeElapsed}
        onRetry={handleRetry}
      />
    );
  }

  // Quiz In Progress
  return (
    <QuizInProgress
      courseId={courseId}
      quiz={quiz}
      selectedAnswers={selectedAnswers}
      onSelect={handleSelect}
      onSubmit={handleSubmit}
      submitting={submitting}
      timeElapsed={timeElapsed}
      currentQuestionIndex={currentQuestionIndex}
      setCurrentQuestionIndex={setCurrentQuestionIndex}
    />
  );
}
