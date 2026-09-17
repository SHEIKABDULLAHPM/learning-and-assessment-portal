import { useState, useRef } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Loader2, AlertCircle, ArrowLeft } from 'lucide-react';
import { buttonVariants } from '../../components/ui/Button';
import { cn, enterFullscreen, exitFullscreen } from '../../lib/utils';
import api from '../../lib/axios';
import toast from 'react-hot-toast';
import { useAuth } from '../../hooks/useAuth';
import QuizIntro from '../../components/student/QuizIntro';
import QuizResults from '../../components/student/QuizResults';
import QuizInProgress from '../../components/student/QuizInProgress';

export default function StudentQuizPage() {
  const { courseId, moduleId } = useParams();
  const { user } = useAuth();
  const userId = user?.userId;
  const queryClient = useQueryClient();
  const [selectedAnswers, setSelectedAnswers] = useState({});
  const [submitted, setSubmitted] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [result, setResult] = useState(null);
  const [quizStarted, setQuizStarted] = useState(false);
  const [currentQuestionIndex, setCurrentQuestionIndex] = useState(0);
  const [timeExpiredNotice, setTimeExpiredNotice] = useState(false);
  const startedRef = useRef(false);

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

  // Check if the student has already passed this module's quiz
  const { data: passStatus } = useQuery({
    queryKey: ['quiz-pass-status', moduleId, userId],
    queryFn: async () => {
      if (!userId) return { passed: false };
      const res = await api.get(`/modules/${moduleId}/quizzes/pass-status`, {
        params: { userId: parseInt(userId) },
      });
      return res.data;
    },
    retry: false,
    refetchOnWindowFocus: false,
  });
  const alreadyPassed = passStatus?.passed ?? false;

  // Fetch course details (category/subject, title)
  const { data: course } = useQuery({
    queryKey: ['course-header', courseId],
    queryFn: async () => {
      const res = await api.get(`/courses/${courseId}`);
      return res.data;
    },
    enabled: !!courseId,
  });

  // Fetch quizzes for this module directly from the single source of truth
  const { data: moduleQuizzes = [], isLoading: loadingQuizzes } = useQuery({
    queryKey: ['module-quizzes', moduleId],
    queryFn: async () => {
      const res = await api.get(`/modules/${moduleId}/quizzes`);
      return res.data || [];
    },
    retry: false,
    refetchOnWindowFocus: false,
  });

  const publishedQuiz = moduleQuizzes.find((q) => q.published !== false);

  // Server-authoritative attempt: persisted QPA-aware frozen subset + timer.
  const { data: quiz, isLoading: loadingAttempt, isError, refetch } = useQuery({
    queryKey: ['student-quiz-start', moduleId, publishedQuiz?.quizId],
    queryFn: async () => {
      if (!publishedQuiz) return null;
      const res = await api.get(`/modules/${moduleId}/quizzes/start`, {
        params: { quizId: publishedQuiz.quizId },
      });
      if (res.data?.error) return null;
      return res.data;
    },
    enabled: !!publishedQuiz,
    retry: false,
    refetchOnWindowFocus: false,
  });

  const isLoading = loadingQuizzes || (Boolean(publishedQuiz) && loadingAttempt);
  const questions = quiz?.questions || [];
  const hasQuiz = Boolean(publishedQuiz) && questions.length > 0;
  const attemptId = quiz?.attemptId;

  const submittedAttempts = (previousAttempts || []).filter(a => a.submittedAt != null);

  const startQuiz = async () => {
    // Enter fullscreen upon student starting the quiz
    await enterFullscreen();

    // If student has previous attempts, ensure a fresh randomized set of questions is drawn
    if (submittedAttempts.length > 0 && publishedQuiz?.quizId) {
      try {
        const res = await api.get(`/modules/${moduleId}/quizzes/start`, {
          params: { quizId: publishedQuiz.quizId, reattempt: true },
        });
        if (res.data && !res.data.error) {
          queryClient.setQueryData(['student-quiz-start', moduleId, publishedQuiz.quizId], res.data);
        }
      } catch (err) {
        console.error('Failed to draw new attempt for retake', err);
      }
    }
    setQuizStarted(true);
    setSelectedAnswers({});
    setSubmitted(false);
    setResult(null);
    setCurrentQuestionIndex(0);
    startedRef.current = true;
  };

  const handleSelect = (questionId, option) => {
    if (submitted) return;
    setSelectedAnswers((prev) => ({ ...prev, [questionId]: option }));
  };

  const handleSubmit = async () => {
    const answeredCount = Object.keys(selectedAnswers).length;
    if (answeredCount === 0) {
      toast.error('Please answer at least one question before submitting.');
      return;
    }
    setSubmitting(true);

    try {
      // Transform option keys to full answer text for each served question.
      // Unanswered served questions are sent as empty strings so the backend
      // distinguishes attempted vs unattempted (scoped to the frozen subset).
      const textAnswers = {};
      for (const q of questions) {
        const optKey = selectedAnswers[q.questionId];
        textAnswers[q.questionId] = optKey ? (q[`option${optKey}`] || '') : '';
      }

      const { data } = await api.post(
        `/modules/${moduleId}/quizzes/${quiz.quizId}/submit`,
        {
          answers: textAnswers,
          userId: userId ? parseInt(userId) : null,
          attemptId,
        }
      );

      await exitFullscreen();
      if (data?.timeExpired) setTimeExpiredNotice(true);
      setResult(data);
      setSubmitted(true);
      refetchAttempts();
      await queryClient.invalidateQueries({ queryKey: ['quiz-pass-status', moduleId, userId] });
      await queryClient.invalidateQueries({ queryKey: ['course-module-attempts', courseId, userId] });
      await queryClient.invalidateQueries({ queryKey: ['course-module-quizzes', courseId] });
      await queryClient.invalidateQueries({ queryKey: ['assessment-unlock'] });
      await queryClient.invalidateQueries({ queryKey: ['course-player', courseId] });

      const pct = data.percentage;
      if (pct >= 80) toast.success(`Excellent! You scored ${pct}%`);
      else if (pct >= 50) toast('Good effort! Keep practicing.', { icon: '\uD83D\uDCAA' });
      else toast('Keep studying and try again!', { icon: '\uD83D\uDCD6' });
    } catch (error) {
      console.error('Quiz submission error:', error);
      const msg = error?.response?.data?.message || 'Failed to submit quiz. Please try again.';
      if (msg.includes('already passed')) {
        setSubmitted(true);
        setResult({ percentage: 100, passed: true });
        toast.success('You have already passed this quiz.');
        return;
      }
      toast.error(msg);
    } finally {
      setSubmitting(false);
    }
  };

  const handleRetry = async () => {
    setSelectedAnswers({});
    setSubmitted(false);
    setResult(null);
    setCurrentQuestionIndex(0);
    setTimeExpiredNotice(false);
    startedRef.current = false;
    if (publishedQuiz?.quizId) {
      try {
        const res = await api.get(`/modules/${moduleId}/quizzes/start`, {
          params: { quizId: publishedQuiz.quizId, reattempt: true },
        });
        if (res.data && !res.data.error) {
          queryClient.setQueryData(['student-quiz-start', moduleId, publishedQuiz.quizId], res.data);
        }
      } catch (err) {
        console.error('Failed to draw new attempt for retry', err);
        refetch();
      }
    } else {
      refetch();
    }
  };

  // Loading
  if (isLoading) {
    return (
      <div className="min-h-screen bg-gray-50 flex items-center justify-center">
        <div className="text-center">
          <Loader2 className="h-10 w-10 text-indigo-600 animate-spin mx-auto mb-4" />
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
              className={cn(buttonVariants({ variant: 'primary' }))}
            >
              <ArrowLeft className="h-4 w-4 mr-2" /> Back to Course
            </Link>
          </div>
        </div>
      </div>
    );
  }

  // Quiz Intro (or locked if already passed)
  if (!quizStarted) {
    const attemptQCount = quiz?.questionsPerAttempt || publishedQuiz?.questionsPerAttempt || questions.length;
    return (
      <QuizIntro
        courseId={courseId}
        course={course}
        user={user}
        quiz={{
          ...quiz,
          title: quiz?.title || publishedQuiz?.title,
          description: quiz?.description || publishedQuiz?.description,
          questions,
          questionsPerAttempt: attemptQCount,
          durationMinutes: quiz?.durationMinutes ?? publishedQuiz?.durationMinutes,
          marksPerQuestion: quiz?.marksPerQuestion ?? publishedQuiz?.marksPerQuestion,
          passingPercentage: quiz?.passingPercentage ?? publishedQuiz?.passingPercentage,
          totalMarks: quiz?.totalMarks,
        }}
        previousAttempts={submittedAttempts}
        onStart={startQuiz}
        alreadyPassed={alreadyPassed}
      />
    );
  }

  // Results Screen
  if (submitted) {
    return (
      <QuizResults
        courseId={courseId}
        result={result}
        onRetry={handleRetry}
        alreadyPassed={alreadyPassed || result?.passed}
        timeExpired={timeExpiredNotice}
        passingPercentage={quiz?.passingPercentage || publishedQuiz?.passingPercentage || 50}
      />
    );
  }

  // Quiz In Progress
  return (
    <QuizInProgress
      courseId={courseId}
      quiz={{ ...quiz, questions }}
      selectedAnswers={selectedAnswers}
      onSelect={handleSelect}
      onSubmit={handleSubmit}
      submitting={submitting}
      deadlineAt={quiz.deadlineAt}
      onTimeExpire={() => handleSubmit()}
      currentQuestionIndex={currentQuestionIndex}
      setCurrentQuestionIndex={setCurrentQuestionIndex}
      onExit={() => setQuizStarted(false)}
    />
  );
}
