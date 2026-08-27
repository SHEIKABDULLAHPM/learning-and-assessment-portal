import { useState } from 'react';
import { useParams, Link, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  HelpCircle, CheckCircle2, XCircle, ArrowRight, ArrowLeft
} from 'lucide-react';
import api from '../../lib/axios';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Button from '../../components/ui/Button';
import { cn } from '../../lib/utils';
import { toast } from 'react-hot-toast';

function QuestionCard({ question, selectedAnswer, onSelect }) {
  const options = [
    { key: 'A', text: question.optionA },
    { key: 'B', text: question.optionB },
    { key: 'C', text: question.optionC },
    { key: 'D', text: question.optionD },
  ].filter(o => o.text);

  return (
    <div className="bg-white rounded-xl border border-gray-200 p-6">
      <p className="text-sm font-medium text-gray-900 mb-4 whitespace-pre-wrap">{question.questionText}</p>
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
    </div>
  );
}

export default function LevelQuizPage() {
  const { courseId, levelId } = useParams();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [currentQ, setCurrentQ] = useState(0);
  const [answers, setAnswers] = useState({});
  const [result, setResult] = useState(null);

  const { data: quizData, isLoading } = useQuery({
    queryKey: ['level-quiz', levelId],
    queryFn: async () => {
      const res = await api.get(`/student/levels/${levelId}/quiz`);
      return res.data;
    },
  });

  const submitQuiz = useMutation({
    mutationFn: async () => {
      if (!quizData?.quizId) return null;
      const moduleId = quizData.moduleId;
      if (!moduleId) {
        throw new Error('Module not configured for this level');
      }
      // Map question IDs to selected answers
      const answerMap = {};
      Object.entries(answers).forEach(([qId, text]) => {
        answerMap[Number(qId)] = text;
      });
      const res = await api.post(`/modules/${moduleId}/quizzes/${quizData.quizId}/submit`, {
        answers: answerMap,
      });
      return res.data;
    },
    onSuccess: async (quizResult) => {
      if (!quizResult) return;
      setResult(quizResult);

      // Evaluate for level progression (pass quizId for server validation)
      try {
        const levelRes = await api.post(`/student/levels/${levelId}/quiz/evaluate`, {
          percentage: quizResult.percentage,
          quizId: quizData.quizId,
        });
        queryClient.invalidateQueries({ queryKey: ['level-dashboard', levelId] });

        if (levelRes.data.passed) {
          toast.success('Quiz passed! Assessment is now available.');
        } else {
          toast.error(`Quiz not passed. Score: ${quizResult.percentage}%`);
        }
      } catch (err) {
        toast.error(err.response?.data?.message || 'Failed to evaluate level quiz');
      }
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to submit quiz');
    },
  });

  if (isLoading) return <LoadingSpinner message="Loading quiz..." className="h-64" />;

  if (!quizData || !quizData.hasQuiz) {
    return (
      <div className="animate-fadeIn">
        <PageHeader
          variant="hero"
          eyebrow="Quiz"
          icon={HelpCircle}
          title="Level Quiz"
          backTo={`/student/courses/${courseId}/levels/${levelId}`}
          backLabel="Level Dashboard"
        />
        <div className="bg-white rounded-xl border border-gray-200 p-8 text-center">
          <HelpCircle className="h-10 w-10 mx-auto text-gray-300 mb-3" />
          <p className="text-gray-500 font-medium">No quiz available for this level yet.</p>
          <Link
            to={`/student/courses/${courseId}/levels/${levelId}`}
            className="mt-4 inline-flex items-center gap-2 text-indigo-600 hover:text-indigo-800 font-medium"
          >
            Back to Level Dashboard
          </Link>
        </div>
      </div>
    );
  }

  const questions = quizData.questions || [];
  const totalQuestions = questions.length;

  // Result screen
  if (result) {
    return (
    <div className="animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow="Quiz Result"
        icon={result.passed ? CheckCircle2 : XCircle}
        title="Quiz Result"
        backTo={`/student/courses/${courseId}/levels/${levelId}`}
        backLabel="Level Dashboard"
      />
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-8 text-center max-w-lg mx-auto">
          {result.passed ? (
            <>
              <CheckCircle2 className="h-16 w-16 mx-auto text-emerald-500 mb-4" />
              <h2 className="text-2xl font-bold text-emerald-700">Quiz Passed!</h2>
            </>
          ) : (
            <>
              <XCircle className="h-16 w-16 mx-auto text-red-500 mb-4" />
              <h2 className="text-2xl font-bold text-red-700">Quiz Not Passed</h2>
            </>
          )}
          <div className="mt-6 space-y-3">
            <div className="flex justify-between text-sm">
              <span className="text-gray-500">Score</span>
              <span className="font-semibold">{result.score}/{result.totalAttempted}</span>
            </div>
            <div className="flex justify-between text-sm">
              <span className="text-gray-500">Percentage</span>
              <span className={cn('font-semibold', result.passed ? 'text-emerald-600' : 'text-red-600')}>
                {result.percentage}%
              </span>
            </div>
            <div className="flex justify-between text-sm">
              <span className="text-gray-500">Pass Mark</span>
              <span className="font-semibold">{quizData.quizPassPercent}%</span>
            </div>
          </div>
          <div className="mt-8 flex gap-3 justify-center">
            {!result.passed && (
              <Button
                variant="primary"
                onClick={() => {
                  setResult(null);
                  setAnswers({});
                  setCurrentQ(0);
                }}
              >
                Retake Quiz
              </Button>
            )}
            <Link to={`/student/courses/${courseId}/levels/${levelId}`}>
              <Button variant={result.passed ? 'success' : 'secondary'}>
                {result.passed ? 'Continue to Assessment' : 'Back to Level'}
                <ArrowRight className="h-4 w-4" />
              </Button>
            </Link>
          </div>
        </div>
      </div>
    );
  }

  // No questions loaded yet
  if (totalQuestions === 0) {
    return (
      <div className="animate-fadeIn">
        <PageHeader
          variant="hero"
          eyebrow="Quiz"
          icon={HelpCircle}
          title={quizData.quizTitle || 'Level Quiz'}
          backTo={`/student/courses/${courseId}/levels/${levelId}`}
          backLabel="Level Dashboard"
        />
        <div className="bg-white rounded-xl border border-gray-200 p-8 text-center">
          <p className="text-gray-500">No questions available. Contact your instructor.</p>
        </div>
      </div>
    );
  }

  const question = questions[currentQ];
  const answeredCount = Object.keys(answers).length;
  const progressPercent = totalQuestions > 0 ? (answeredCount / totalQuestions) * 100 : 0;

  return (
    <div className="animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow="Quiz"
        icon={HelpCircle}
        title={quizData.quizTitle || 'Level Quiz'}
        subtitle={`Question ${currentQ + 1} of ${totalQuestions}`}
        backTo={`/student/courses/${courseId}/levels/${levelId}`}
        backLabel="Level Dashboard"
      />

      {/* Progress bar */}
      <div className="mb-6">
        <div className="h-2 bg-gray-100 rounded-full overflow-hidden">
          <div
            className="h-full bg-gradient-to-r from-indigo-500 to-violet-500 rounded-full transition-all duration-300"
            style={{ width: `${((currentQ + 1) / totalQuestions) * 100}%` }}
          />
        </div>
        <div className="flex justify-between mt-1 text-xs text-gray-400">
          <span>{answeredCount} answered</span>
          <span>Pass: {quizData.quizPassPercent}%</span>
        </div>
      </div>

      {/* Question */}
      <QuestionCard
        question={question}
        selectedAnswer={answers[question.questionId]}
        onSelect={(qId, text) => setAnswers(prev => ({ ...prev, [qId]: text }))}
      />

      {/* Navigation */}
      <div className="mt-6 flex items-center justify-between">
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
                toast.error('Please answer all questions before submitting.');
                return;
              }
              submitQuiz.mutate();
            }}
            loading={submitQuiz.isPending}
          >
            Submit Quiz
          </Button>
        )}
      </div>
    </div>
  );
}
