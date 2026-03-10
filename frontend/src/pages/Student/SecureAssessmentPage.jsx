import { useState, useCallback, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { useQuery, useMutation } from '@tanstack/react-query';
import {
  Play, Send, LogOut, ChevronLeft, ChevronRight, Shield, Code2, AlertTriangle
} from 'lucide-react';
import Editor from '@monaco-editor/react';
import { useAuth } from '../../hooks/useAuth';
import useSecureExam from '../../hooks/useSecureExam';
import {
  getAssessment,
  getMyAssessmentQuestions,
  runAssessmentCode,
  submitAssessmentCode,
  finishAssessment
} from '../../features/assessment/assessmentService';
import { POPULAR_LANGUAGES } from '../../features/coding/codeService';
import { DEFAULT_STARTER_CODE } from '../../features/coding/practiceService';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ExamTimer from '../../components/assessment/ExamTimer';
import ViolationAlert from '../../components/assessment/ViolationAlert';
import AssessmentQuestionPanel from '../../components/assessment/AssessmentQuestionPanel';
import toast from 'react-hot-toast';

export default function SecureAssessmentPage() {
  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();

  // Security state
  const [currentViolation, setCurrentViolation] = useState(null);
  const [violationCount, setViolationCount] = useState(0);

  const handleViolation = useCallback((v) => {
    setCurrentViolation(v);
    setViolationCount((c) => c + 1);
  }, []);

  useSecureExam({ enabled: true, onViolation: handleViolation });

  // Question state
  const [activeQuestionIdx, setActiveQuestionIdx] = useState(0);
  const [codeMap, setCodeMap] = useState({}); // { questionId: code }
  const [langMap, setLangMap] = useState({}); // { questionId: language }
  const [testResults, setTestResults] = useState({}); // { questionId: result }
  const [submittedQuestions, setSubmittedQuestions] = useState(new Set());

  // Resizable split
  const [leftWidth, setLeftWidth] = useState(40);
  const [outputHeight, setOutputHeight] = useState(30); // percentage of right panel

  // Fetch assessment
  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
    enabled: !!assessmentId,
  });

  // Fetch student-specific questions (1 Easy + 1 Medium)
  const { data: questions = [], isLoading: loadingQuestions } = useQuery({
    queryKey: ['my-assessment-questions', assessmentId, user?.userId],
    queryFn: () => getMyAssessmentQuestions(assessmentId, user?.userId),
    enabled: !!assessmentId && !!user?.userId,
  });

  const currentQuestion = questions[activeQuestionIdx];
  const currentQuestionId = currentQuestion?.questionId;

  // Initialize code when questions load
  useEffect(() => {
    if (questions.length > 0) {
      const newCodeMap = {};
      const newLangMap = {};
      questions.forEach((q) => {
        if (!codeMap[q.questionId]) {
          newCodeMap[q.questionId] = q.starterCode || DEFAULT_STARTER_CODE.java || '';
        }
        if (!langMap[q.questionId]) {
          newLangMap[q.questionId] = POPULAR_LANGUAGES[0];
        }
      });
      if (Object.keys(newCodeMap).length) setCodeMap((prev) => ({ ...prev, ...newCodeMap }));
      if (Object.keys(newLangMap).length) setLangMap((prev) => ({ ...prev, ...newLangMap }));
    }
  }, [questions]); // eslint-disable-line react-hooks/exhaustive-deps

  // Run code mutation (visible test cases only)
  const runMutation = useMutation({
    mutationFn: (data) => runAssessmentCode(data),
    onSuccess: (result) => {
      setTestResults((prev) => ({ ...prev, [currentQuestionId]: result }));
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Code execution failed');
    },
  });

  // Submit code mutation (all test cases)
  const submitMutation = useMutation({
    mutationFn: (data) => submitAssessmentCode(data),
    onSuccess: (result) => {
      setTestResults((prev) => ({ ...prev, [currentQuestionId]: result }));
      setSubmittedQuestions((prev) => new Set([...prev, currentQuestionId]));
      toast.success('Code submitted successfully!');
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Submission failed');
    },
  });

  // Finish assessment mutation
  const finishMutation = useMutation({
    mutationFn: () => finishAssessment(assessmentId, user.userId),
    onSuccess: () => {
      toast.success('Assessment completed!');
      navigate(`/student/assessment/${assessmentId}/result`);
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to finish assessment');
    },
  });

  const handleRun = () => {
    if (!currentQuestionId || !codeMap[currentQuestionId]?.trim()) {
      toast.error('Please write some code first');
      return;
    }
    runMutation.mutate({
      assessmentId: Number(assessmentId),
      questionId: currentQuestionId,
      userId: user.userId,
      sourceCode: codeMap[currentQuestionId],
      language: langMap[currentQuestionId]?.id || 'java',
    });
  };

  const handleSubmit = () => {
    if (!currentQuestionId || !codeMap[currentQuestionId]?.trim()) {
      toast.error('Please write some code first');
      return;
    }
    submitMutation.mutate({
      assessmentId: Number(assessmentId),
      questionId: currentQuestionId,
      userId: user.userId,
      sourceCode: codeMap[currentQuestionId],
      language: langMap[currentQuestionId]?.id || 'java',
    });
  };

  const handleFinish = () => {
    if (submittedQuestions.size === 0) {
      toast.error('You must submit at least one question before finishing');
      return;
    }
    if (!window.confirm('Are you sure you want to finish the assessment? This action cannot be undone.')) {
      return;
    }
    finishMutation.mutate();
  };

  const handleTimeUp = () => {
    toast.error('Time is up! Submitting your assessment...');
    finishMutation.mutate();
  };

  // Split drag
  const handleSplitDrag = (e) => {
    e.preventDefault();
    const container = e.currentTarget.parentElement;
    const rect = container.getBoundingClientRect();
    const onMove = (me) => {
      const pct = ((me.clientX - rect.left) / rect.width) * 100;
      setLeftWidth(Math.max(25, Math.min(65, pct)));
    };
    const onUp = () => {
      window.removeEventListener('mousemove', onMove);
      window.removeEventListener('mouseup', onUp);
    };
    window.addEventListener('mousemove', onMove);
    window.addEventListener('mouseup', onUp);
  };

  if (loadingAssessment || loadingQuestions) {
    return (
      <div className="h-screen bg-[#1e1e1e] flex items-center justify-center">
        <LoadingSpinner message="Preparing your assessment..." icon={Shield} className="text-gray-300" />
      </div>
    );
  }

  const currentLang = langMap[currentQuestionId] || POPULAR_LANGUAGES[0];
  const currentCode = codeMap[currentQuestionId] || '';
  const currentResult = testResults[currentQuestionId];
  const isRunning = runMutation.isPending || submitMutation.isPending;
  const visibleResultRows = currentResult?.testResults?.filter((tr) => !tr.isHidden) || [];
  const hiddenResultCount = currentResult?.testResults?.filter((tr) => tr.isHidden).length || 0;

  return (
    <div className="h-screen flex flex-col bg-[#1e1e1e] overflow-hidden select-none">
      {/* Violation alert */}
      <ViolationAlert
        violation={currentViolation}
        onDismiss={() => setCurrentViolation(null)}
      />

      {/* Top bar */}
      <header className="flex items-center justify-between px-4 py-2 bg-[#252526] border-b border-gray-700 shrink-0">
        <div className="flex items-center gap-4">
          <div className="flex items-center gap-2">
            <Shield className="h-5 w-5 text-amber-400" />
            <span className="text-sm font-semibold text-white">
              {assessment?.title || 'Secure Assessment'}
            </span>
          </div>

          {/* Question tabs */}
          <div className="flex items-center gap-1 ml-4">
            {questions.map((q, idx) => (
              <button
                key={q.questionId}
                onClick={() => setActiveQuestionIdx(idx)}
                className={`px-3 py-1 text-xs font-medium rounded-md transition-colors ${
                  idx === activeQuestionIdx
                    ? 'bg-blue-600 text-white'
                    : submittedQuestions.has(q.questionId)
                    ? 'bg-green-600/20 text-green-400 hover:bg-green-600/30'
                    : 'bg-gray-700 text-gray-400 hover:bg-gray-600'
                }`}
              >
                Q{idx + 1} - {q.difficulty}
                {submittedQuestions.has(q.questionId) && ' ✓'}
              </button>
            ))}
          </div>
        </div>

        <div className="flex items-center gap-4">
          {violationCount > 0 && (
            <span className="text-xs text-red-400 flex items-center gap-1">
              <AlertTriangle className="h-3.5 w-3.5" />
              {violationCount} violation{violationCount > 1 ? 's' : ''}
            </span>
          )}

          <ExamTimer
            durationMinutes={assessment?.durationMinutes || 60}
            onTimeUp={handleTimeUp}
          />

          <button
            onClick={handleFinish}
            disabled={finishMutation.isPending}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold bg-red-600 hover:bg-red-700 text-white rounded-lg transition-colors"
          >
            <LogOut className="h-3.5 w-3.5" />
            Finish
          </button>
        </div>
      </header>

      {/* Main content */}
      <div className="flex-1 flex min-h-0">
        {/* Left: Question panel */}
        <div className="h-full overflow-hidden" style={{ width: `${leftWidth}%` }}>
          <AssessmentQuestionPanel question={currentQuestion} />
        </div>

        {/* Splitter */}
        <div
          className="w-1 cursor-col-resize shrink-0 bg-[#333] hover:bg-blue-500/50 transition-colors"
          onMouseDown={handleSplitDrag}
        />

        {/* Right: Editor + Output */}
        <div className="h-full flex flex-col min-w-0" style={{ width: `${100 - leftWidth}%` }}>
          {/* Editor toolbar */}
          <div className="flex items-center justify-between px-3 py-2 bg-[#252526] border-b border-gray-700 shrink-0">
            <div className="flex items-center gap-3">
              <Code2 className="h-4 w-4 text-gray-400" />
              <select
                value={currentLang.id}
                onChange={(e) => {
                  const lang = POPULAR_LANGUAGES.find((l) => l.id === e.target.value);
                  if (lang) {
                    setLangMap((prev) => ({ ...prev, [currentQuestionId]: lang }));
                    if (!codeMap[currentQuestionId]?.trim() || codeMap[currentQuestionId] === DEFAULT_STARTER_CODE[currentLang.monacoId]) {
                      setCodeMap((prev) => ({
                        ...prev,
                        [currentQuestionId]: DEFAULT_STARTER_CODE[lang.monacoId] || '',
                      }));
                    }
                  }
                }}
                className="bg-gray-700 border border-gray-600 rounded text-xs text-gray-300 px-2 py-1 focus:ring-1 focus:ring-blue-500"
              >
                {POPULAR_LANGUAGES.map((l) => (
                  <option key={l.id} value={l.id}>{l.name}</option>
                ))}
              </select>
            </div>

            <div className="flex items-center gap-2">
              <button
                onClick={handleRun}
                disabled={isRunning}
                className="inline-flex items-center gap-1.5 px-3 py-1 text-xs font-medium bg-gray-600 hover:bg-gray-500 text-white rounded-md transition-colors disabled:opacity-50"
              >
                <Play className="h-3 w-3" />
                {runMutation.isPending ? 'Running...' : 'Run Code'}
              </button>
              <button
                onClick={handleSubmit}
                disabled={isRunning}
                className="inline-flex items-center gap-1.5 px-3 py-1 text-xs font-medium bg-green-600 hover:bg-green-700 text-white rounded-md transition-colors disabled:opacity-50"
              >
                <Send className="h-3 w-3" />
                {submitMutation.isPending ? 'Submitting...' : 'Submit Code'}
              </button>
            </div>
          </div>

          {/* Code Editor */}
          <div className="flex-1 min-h-0" style={{ height: `${100 - outputHeight}%` }}>
            <Editor
              language={currentLang.monacoId}
              theme="vs-dark"
              value={currentCode}
              onChange={(value) =>
                setCodeMap((prev) => ({ ...prev, [currentQuestionId]: value || '' }))
              }
              options={{
                minimap: { enabled: false },
                fontSize: 14,
                scrollBeyondLastLine: false,
                automaticLayout: true,
                tabSize: 4,
                wordWrap: 'on',
              }}
            />
          </div>

          {/* Output Panel */}
          <div
            className="border-t border-gray-700 bg-[#1e1e1e] overflow-auto shrink-0"
            style={{ height: `${outputHeight}%` }}
          >
            <div className="px-4 py-2 bg-[#252526] border-b border-gray-700 sticky top-0">
              <span className="text-xs font-semibold text-gray-400 uppercase tracking-wide">
                Output
              </span>
            </div>
            <div className="p-4 text-sm font-mono">
              {isRunning && (
                <div className="flex items-center gap-2 text-blue-400">
                  <div className="w-3 h-3 border-2 border-blue-400 border-t-transparent rounded-full animate-spin" />
                  Running test cases...
                </div>
              )}

              {!isRunning && currentResult && (
                <div className="space-y-3">
                  {/* Summary */}
                  <div className={`flex items-center gap-2 text-sm font-semibold ${
                    currentResult.status === 'PASSED' ? 'text-green-400' :
                    currentResult.status === 'PARTIAL' ? 'text-yellow-400' :
                    'text-red-400'
                  }`}>
                    {currentResult.status === 'PASSED' ? '✓' : currentResult.status === 'PARTIAL' ? '◐' : '✗'}
                    {currentResult.passedTests}/{currentResult.totalTests} test cases passed
                    {currentResult.score != null && ` (${currentResult.score.toFixed(0)}%)`}
                  </div>

                  {/* Individual test results */}
                  {visibleResultRows.map((tr, idx) => (
                    <div
                      key={tr.testCaseId || idx}
                      className={`border rounded-lg p-3 ${
                        tr.passed ? 'border-green-500/30 bg-green-500/5' : 'border-red-500/30 bg-red-500/5'
                      }`}
                    >
                      <div className="flex items-center justify-between mb-1">
                        <span className="text-xs text-gray-400">
                          Test Case {tr.testCaseOrder || idx + 1}
                        </span>
                        <span className={`text-xs font-semibold ${tr.passed ? 'text-green-400' : 'text-red-400'}`}>
                          {tr.passed ? 'PASSED' : 'FAILED'}
                        </span>
                      </div>
                      <div className="grid grid-cols-2 gap-2 mt-2">
                        <div>
                          <span className="text-[10px] text-gray-500 uppercase">Expected</span>
                          <pre className="text-xs text-gray-300 mt-0.5">{tr.expectedOutput}</pre>
                        </div>
                        <div>
                          <span className="text-[10px] text-gray-500 uppercase">Actual</span>
                          <pre className={`text-xs mt-0.5 ${tr.passed ? 'text-green-400' : 'text-red-400'}`}>
                            {tr.actualOutput || '(empty)'}
                          </pre>
                        </div>
                      </div>
                    </div>
                  ))}

                  {hiddenResultCount > 0 && (
                    <div className="border border-gray-700 bg-gray-800/40 rounded-lg p-3">
                      <p className="text-xs text-gray-400">
                        Hidden test cases were evaluated during submission and included in the final result.
                      </p>
                    </div>
                  )}

                  {/* Errors */}
                  {currentResult.error && (
                    <div className="border border-red-500/30 bg-red-500/5 rounded-lg p-3">
                      <span className="text-xs text-red-400 font-semibold">Error</span>
                      <pre className="text-xs text-red-300 mt-1 whitespace-pre-wrap">{currentResult.error}</pre>
                    </div>
                  )}
                </div>
              )}

              {!isRunning && !currentResult && (
                <p className="text-gray-500 italic text-xs">
                  Click "Run Code" to test with visible test cases, or "Submit Code" to run all test cases.
                </p>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
