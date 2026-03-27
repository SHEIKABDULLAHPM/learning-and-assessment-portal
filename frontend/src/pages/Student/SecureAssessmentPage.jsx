<<<<<<< Updated upstream
import { useState, useCallback, useEffect, useRef } from 'react';
import { useParams, useNavigate, useLocation } from 'react-router-dom';
import { useQuery, useMutation } from '@tanstack/react-query';
import {
  Play, Send, LogOut, ChevronLeft, ChevronRight, Shield, Code2, AlertTriangle
} from 'lucide-react';
import Editor from '@monaco-editor/react';
import { useAuth } from '../../hooks/useAuth';
import useSecureExam from '../../hooks/useSecureExam';
import useProctoring from '../../hooks/useProctoring';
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
    import AssessmentQuestionPanel from '../../components/assessment/AssessmentQuestionPanel';
import toast from 'react-hot-toast';

const RISK_TERMINATION_THRESHOLD = 100;

const TRACKED_WARNING_TYPES = new Set([
  'tab-switch',
  'no-face-detected',
  'multiple-faces-detected',
  'phone-detected',
]);

const VIOLATION_TYPE_MAP = {
  'tab-switch': { key: 'tab-switch', label: 'Tab switch' },
  'window-blur': { key: 'tab-switch', label: 'Tab switch' },
  TAB_SWITCH: { key: 'tab-switch', label: 'Tab switch' },
  TAB_SWITCH_DETECTED: { key: 'tab-switch', label: 'Tab switch' },

  NO_FACE_DETECTED: { key: 'no-face-detected', label: 'No face detected' },
  NO_PERSON_DETECTED: { key: 'no-face-detected', label: 'No face detected' },
  FACE_NOT_VISIBLE: { key: 'no-face-detected', label: 'No face detected' },

  MULTIPLE_PERSON_DETECTED: { key: 'multiple-faces-detected', label: 'Multiple faces detected' },
  MULTIPLE_FACE_DETECTED: { key: 'multiple-faces-detected', label: 'Multiple faces detected' },
  MULTIPLE_FACES_DETECTED: { key: 'multiple-faces-detected', label: 'Multiple faces detected' },

  MOBILE_PHONE_DETECTED: { key: 'phone-detected', label: 'Phone detected' },
  PHONE_DETECTED: { key: 'phone-detected', label: 'Phone detected' },
  BOOK_DETECTED: { key: 'book-detected', label: 'Book or notes detected' },
  SECOND_DEVICE_DETECTED: { key: 'second-device-detected', label: 'Second device detected' },
  SUSPICIOUS_OBJECT_DETECTED: { key: 'suspicious-object-detected', label: 'Suspicious object detected' },
  LOOKING_AWAY: { key: 'looking-away', label: 'Looking away detected' },
  EYES_CLOSED: { key: 'eyes-closed', label: 'Eyes closed for too long' },
  SUSPICIOUS_BEHAVIOR_PATTERN: { key: 'suspicious-pattern', label: 'Suspicious behavior pattern' },
  NOISE_DETECTED: { key: 'noise-detected', label: 'Suspicious noise detected' },
  VOICE_ACTIVITY_DETECTED: { key: 'voice-activity-detected', label: 'Background voice detected' },
  MULTIPLE_SPEAKERS_DETECTED: { key: 'multiple-speakers-detected', label: 'Multiple speakers detected' },
};

const normalizeViolation = (violation = {}) => {
  const rawType = (violation.violationType || violation.type || '').toString().trim();
  const mapped = VIOLATION_TYPE_MAP[rawType] || VIOLATION_TYPE_MAP[rawType.toUpperCase()];

  if (mapped) {
    return {
      key: mapped.key,
      label: mapped.label,
      message: violation.message || violation.details || mapped.label,
      rawType: rawType || mapped.key,
      timestamp: violation.timestamp || violation.detectedAt || new Date().toISOString(),
    };
  }

  const fallbackLabel = rawType
    ? rawType.replace(/[_-]+/g, ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase())
    : 'Violation detected';

  return {
    key: rawType || 'unknown-violation',
    label: fallbackLabel,
    message: violation.message || violation.details || fallbackLabel,
    rawType: rawType || 'UNKNOWN',
    timestamp: violation.timestamp || violation.detectedAt || new Date().toISOString(),
  };
};

export default function SecureAssessmentPage() {
  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const { user } = useAuth();

  // Get sessionId passed from ProctoringSetupPage
  const sessionId = location.state?.sessionId;

  // Security state
  const [securityRiskScore, setSecurityRiskScore] = useState(0);
  const [securityWarningCount, setSecurityWarningCount] = useState(0);
  const [securityViolationCount, setSecurityViolationCount] = useState(0);
  const [securityGuidance, setSecurityGuidance] = useState('');
  const violationToastAtRef = useRef({});
  const forcedExitHandledRef = useRef(false);

  const showRealtimeToast = useCallback((toastKey, message, level = 'warning') => {
    const key = String(toastKey || 'generic');
    const now = Date.now();
    const lastAt = violationToastAtRef.current[key] || 0;
    if (now - lastAt < 1500) {
      return;
    }
    violationToastAtRef.current[key] = now;

    if (level === 'error') {
      toast.error(message);
      return;
    }
    toast(message);
  }, []);

  const handleViolation = useCallback((v) => {
    const normalized = normalizeViolation(v);
    const violationTypeUpper = String(normalized.rawType || normalized.key || '').toUpperCase();

    if (violationTypeUpper === 'AI_SERVICE_UNAVAILABLE') {
      // Keep exam resilient if AI service is restarting; do not surface this to students.
      return;
    }

    setSecurityViolationCount((c) => c + 1);
    setSecurityGuidance(normalized.message || normalized.label);
    showRealtimeToast(`violation-${normalized.key}`, `${normalized.label}: ${normalized.message}`, 'error');

    if (TRACKED_WARNING_TYPES.has(normalized.key)) {
      setSecurityWarningCount((count) => count + 1);
    }
  }, [showRealtimeToast]);

  const handleSecurityWarning = useCallback((payload) => {
    if (payload?.message) {
      setSecurityGuidance(payload.message);
      showRealtimeToast(
        `warning-${payload?.warningType || payload?.type || payload?.message}`,
        payload.message,
        'warning'
      );
    }
    if (typeof payload?.riskScore === 'number') {
      setSecurityRiskScore(payload.riskScore);
    }
    if (typeof payload?.warningCount === 'number') {
      setSecurityWarningCount(payload.warningCount);
    }
    if (typeof payload?.violationCount === 'number') {
      setSecurityViolationCount(payload.violationCount);
    }
  }, [showRealtimeToast]);

  const handleSecurityRiskUpdate = useCallback((payload) => {
    if (typeof payload?.riskScore === 'number') {
      setSecurityRiskScore(payload.riskScore);
    }
    if (typeof payload?.warningCount === 'number') {
      setSecurityWarningCount(payload.warningCount);
    }
    if (typeof payload?.violationCount === 'number') {
      setSecurityViolationCount(payload.violationCount);
    }
  }, []);

  // Resume proctoring session — continues webcam/screen capture and AI analysis
  const {
    status: proctoringStatus,
    streamHealth,
    webcamReady,
    screenReady,
    monitoringReady,
    secureContext,
    mediaSupport = { webcam: false, screen: false },
    mediaErrors = {},
    videoRef: proctoringVideoRef,
    canvasRef: proctoringCanvasRef,
    startExamSession,
    endSession: endProctoringSession,
  } = useProctoring({
    assessmentId,
    enabled: !!sessionId,
    existingSessionId: sessionId,
    onViolation: handleViolation,
    onWarning: handleSecurityWarning,
    onStatusChange: (payload) => {
      const status = String(payload?.status || '').toUpperCase();
      if (forcedExitHandledRef.current) {
        return;
      }

      if (status === 'TERMINATED' || status === 'INVALIDATED' || status === 'REJECTED') {
        forcedExitHandledRef.current = true;
        toast.error(payload?.rejectionReason || payload?.reason || 'Session ended by faculty review.');
        endProctoringSession();
        navigate('/student/assessments', { replace: true });
      }
    },
  });

  const handleSecurityTermination = useCallback((summary = {}) => {
    if (forcedExitHandledRef.current) {
      return;
    }
    forcedExitHandledRef.current = true;

    const reason = String(summary?.reason || '').toLowerCase();
    if (reason === 'repeated-tab-switch') {
      toast.error('Assessment terminated due to repeated tab switching.');
    } else {
      toast.error(
        `Assessment auto-terminated at risk ${Math.round(summary?.riskScore ?? RISK_TERMINATION_THRESHOLD)}%.`
      );
    }
    endProctoringSession();
    navigate('/student/assessments', { replace: true });
  }, [endProctoringSession, navigate]);

  const secureExam = useSecureExam({
    enabled: !!sessionId && monitoringReady,
    onViolation: handleViolation,
    onWarning: handleSecurityWarning,
    onRiskUpdate: handleSecurityRiskUpdate,
    onTerminate: handleSecurityTermination,
    sessionId,
    assessmentId,
  });
  const {
    riskScore: hookRiskScore = 0,
    warningCount: hookWarningCount = 0,
    violationCount: hookViolationCount = 0,
  } = secureExam;
  const examActivationRequestedRef = useRef(false);

  useEffect(() => {
    if (!sessionId || !monitoringReady || examActivationRequestedRef.current) {
      return;
    }

    examActivationRequestedRef.current = true;
    startExamSession().then((started) => {
      if (!started) {
        examActivationRequestedRef.current = false;
      }
    });
  }, [monitoringReady, sessionId, startExamSession]);

  // Question state
  const [activeQuestionIdx, setActiveQuestionIdx] = useState(0);
  const [codeMap, setCodeMap] = useState({}); // { questionId: code }
  const [langMap, setLangMap] = useState({}); // { questionId: language }
  const [testResults, setTestResults] = useState({}); // { questionId: result }
  const [submittedQuestions, setSubmittedQuestions] = useState(new Set());

  // Resizable split
  const [leftWidth, setLeftWidth] = useState(40);
  const [outputHeight] = useState(30); // percentage of right panel

  // Fetch assessment
  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
    enabled: !!assessmentId,
  });

  // Fetch student-specific questions (1 Easy + 1 Medium)
  const { data: questions = [], isLoading: loadingQuestions } = useQuery({
    queryKey: ['my-assessment-questions', assessmentId, user?.userId],
    queryFn: async () => {
      const fetchedQuestions = await getMyAssessmentQuestions(assessmentId, user?.userId);

      if (Array.isArray(fetchedQuestions) && fetchedQuestions.length > 0) {
        setCodeMap((prev) => {
          const next = { ...prev };
          let changed = false;
          fetchedQuestions.forEach((q) => {
            if (!next[q.questionId]) {
              next[q.questionId] = q.starterCode || DEFAULT_STARTER_CODE.java || '';
              changed = true;
            }
          });
          return changed ? next : prev;
        });

        setLangMap((prev) => {
          const next = { ...prev };
          let changed = false;
          fetchedQuestions.forEach((q) => {
            if (!next[q.questionId]) {
              next[q.questionId] = POPULAR_LANGUAGES[0];
              changed = true;
            }
          });
          return changed ? next : prev;
        });
      }

      return fetchedQuestions;
    },
    enabled: !!assessmentId && !!user?.userId,
  });

  const currentQuestion = questions[activeQuestionIdx];
  const currentQuestionId = currentQuestion?.questionId;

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
      endProctoringSession();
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
  const requiresMonitoringPrompt = !monitoringReady || ['MEDIA_SETUP_REQUIRED', 'RESUMING'].includes(proctoringStatus);

  return (
    <div className="h-screen flex flex-col bg-[#1e1e1e] overflow-hidden select-none">
      {/* Hidden proctoring video/canvas elements for AI frame capture */}
      <video ref={proctoringVideoRef} autoPlay playsInline muted className="hidden" />
      <canvas ref={proctoringCanvasRef} className="hidden" />

      {requiresMonitoringPrompt && (
        <div className="absolute inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-6">
          <div className="w-full max-w-lg rounded-2xl border border-gray-700 bg-[#1f1f1f] p-6 text-white shadow-2xl">
            <div className="flex items-center gap-3 mb-4">
              <Shield className="h-6 w-6 text-amber-400" />
              <div>
                <h2 className="text-lg font-semibold">Monitoring Access Required</h2>
                <p className="text-sm text-gray-400">Camera and screen sharing must remain active before the exam can continue.</p>
              </div>
            </div>

            {!secureContext && (
              <p className="rounded-lg border border-red-500/40 bg-red-500/10 px-3 py-2 text-sm text-red-300 mb-3">
                Secure media capture requires HTTPS or localhost.
              </p>
            )}

            {!mediaSupport.webcam && (
              <p className="rounded-lg border border-red-500/40 bg-red-500/10 px-3 py-2 text-sm text-red-300 mb-3">
                Your browser does not support the required camera capture APIs.
              </p>
            )}

            {!mediaSupport.screen && (
              <p className="rounded-lg border border-red-500/40 bg-red-500/10 px-3 py-2 text-sm text-red-300 mb-3">
                Your browser does not support the required screen sharing APIs.
              </p>
            )}

            {mediaErrors.webcam && (
              <div className="rounded-lg border border-amber-500/40 bg-amber-500/10 px-3 py-2 text-sm text-amber-200 space-y-1 mb-4">
                {mediaErrors.webcam && <p>{mediaErrors.webcam.message}</p>}
              </div>
            )}

            {mediaErrors.screen && (
              <div className="rounded-lg border border-amber-500/40 bg-amber-500/10 px-3 py-2 text-sm text-amber-200 space-y-1 mb-4">
                {mediaErrors.screen && <p>{mediaErrors.screen.message}</p>}
              </div>
            )}

            <div className="grid gap-2 text-sm text-gray-300 mb-5">
              <div className="flex items-center justify-between rounded-lg bg-white/5 px-3 py-2">
                <span>Camera</span>
                <span className={webcamReady ? 'text-green-400' : 'text-red-300'}>{webcamReady ? 'Ready' : 'Not connected'}</span>
              </div>
              <div className="flex items-center justify-between rounded-lg bg-white/5 px-3 py-2">
                <span>Screen sharing</span>
                <span className={screenReady ? 'text-green-400' : 'text-red-300'}>{screenReady ? 'Ready' : 'Not connected'}</span>
              </div>
              <div className="flex items-center justify-between rounded-lg bg-white/5 px-3 py-2">
                <span>Monitoring session</span>
                <span className="text-amber-300">{proctoringStatus}</span>
              </div>
            </div>

            <button
              onClick={() => {
                examActivationRequestedRef.current = true;
                startExamSession().then((started) => {
                  if (!started) {
                    examActivationRequestedRef.current = false;
                  }
                });
              }}
              className="w-full rounded-xl bg-amber-500 px-4 py-3 text-sm font-semibold text-black hover:bg-amber-400 transition"
            >
              Enable Monitoring And Continue
            </button>
          </div>
        </div>
      )}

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
          <span className="text-xs text-amber-300 border border-amber-500/40 bg-amber-500/10 rounded px-2 py-1">
            Risk {Math.round(Math.max(securityRiskScore, hookRiskScore))}%
          </span>
          <span className="text-xs text-gray-300">Warnings: {Math.max(securityWarningCount, hookWarningCount)}</span>
          <span className="text-xs text-gray-300">Violations: {Math.max(securityViolationCount, hookViolationCount)}</span>

          {streamHealth !== 'HEALTHY' && (
            <span className="text-xs text-amber-300 flex items-center gap-1">
              <AlertTriangle className="h-3.5 w-3.5" />
              {streamHealth === 'OFFLINE' ? 'Connection lost' : 'Monitoring recovering'}
            </span>
          )}

          {securityGuidance && (
            <span className="text-xs text-gray-300 max-w-64 truncate" title={securityGuidance}>
              Guidance: {securityGuidance}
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
=======
import { useState, useCallback, useEffect, useRef } from 'react';
import { useParams, useNavigate, useLocation } from 'react-router-dom';
import { useQuery, useMutation } from '@tanstack/react-query';
import {
  Play, Send, LogOut, ChevronLeft, ChevronRight, Shield, Code2, AlertTriangle
} from 'lucide-react';
import Editor from '@monaco-editor/react';
import { useAuth } from '../../hooks/useAuth';
import useSecureExam from '../../hooks/useSecureExam';
import useProctoring from '../../hooks/useProctoring';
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
    import AssessmentQuestionPanel from '../../components/assessment/AssessmentQuestionPanel';
import toast from 'react-hot-toast';

const RISK_TERMINATION_THRESHOLD = 100;

const TRACKED_WARNING_TYPES = new Set([
  'tab-switch',
  'no-face-detected',
  'multiple-faces-detected',
  'phone-detected',
]);

const VIOLATION_TYPE_MAP = {
  'tab-switch': { key: 'tab-switch', label: 'Tab switch' },
  'window-blur': { key: 'tab-switch', label: 'Tab switch' },
  TAB_SWITCH: { key: 'tab-switch', label: 'Tab switch' },
  TAB_SWITCH_DETECTED: { key: 'tab-switch', label: 'Tab switch' },

  NO_FACE_DETECTED: { key: 'no-face-detected', label: 'No face detected' },
  NO_PERSON_DETECTED: { key: 'no-face-detected', label: 'No face detected' },
  FACE_NOT_VISIBLE: { key: 'no-face-detected', label: 'No face detected' },

  MULTIPLE_PERSON_DETECTED: { key: 'multiple-faces-detected', label: 'Multiple faces detected' },
  MULTIPLE_FACE_DETECTED: { key: 'multiple-faces-detected', label: 'Multiple faces detected' },
  MULTIPLE_FACES_DETECTED: { key: 'multiple-faces-detected', label: 'Multiple faces detected' },

  MOBILE_PHONE_DETECTED: { key: 'phone-detected', label: 'Phone detected' },
  PHONE_DETECTED: { key: 'phone-detected', label: 'Phone detected' },
  BOOK_DETECTED: { key: 'book-detected', label: 'Book or notes detected' },
  SECOND_DEVICE_DETECTED: { key: 'second-device-detected', label: 'Second device detected' },
  SUSPICIOUS_OBJECT_DETECTED: { key: 'suspicious-object-detected', label: 'Suspicious object detected' },
  LOOKING_AWAY: { key: 'looking-away', label: 'Looking away detected' },
  EYES_CLOSED: { key: 'eyes-closed', label: 'Eyes closed for too long' },
  SUSPICIOUS_BEHAVIOR_PATTERN: { key: 'suspicious-pattern', label: 'Suspicious behavior pattern' },
  NOISE_DETECTED: { key: 'noise-detected', label: 'Suspicious noise detected' },
  VOICE_ACTIVITY_DETECTED: { key: 'voice-activity-detected', label: 'Background voice detected' },
  MULTIPLE_SPEAKERS_DETECTED: { key: 'multiple-speakers-detected', label: 'Multiple speakers detected' },
};

const normalizeViolation = (violation = {}) => {
  const rawType = (violation.violationType || violation.type || '').toString().trim();
  const mapped = VIOLATION_TYPE_MAP[rawType] || VIOLATION_TYPE_MAP[rawType.toUpperCase()];

  if (mapped) {
    return {
      key: mapped.key,
      label: mapped.label,
      message: violation.message || violation.details || mapped.label,
      rawType: rawType || mapped.key,
      timestamp: violation.timestamp || violation.detectedAt || new Date().toISOString(),
    };
  }

  const fallbackLabel = rawType
    ? rawType.replace(/[_-]+/g, ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase())
    : 'Violation detected';

  return {
    key: rawType || 'unknown-violation',
    label: fallbackLabel,
    message: violation.message || violation.details || fallbackLabel,
    rawType: rawType || 'UNKNOWN',
    timestamp: violation.timestamp || violation.detectedAt || new Date().toISOString(),
  };
};

export default function SecureAssessmentPage() {
  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const { user } = useAuth();

  // Get sessionId passed from ProctoringSetupPage
  const sessionId = location.state?.sessionId;

  // Security state
  const [securityRiskScore, setSecurityRiskScore] = useState(0);
  const [securityWarningCount, setSecurityWarningCount] = useState(0);
  const [securityViolationCount, setSecurityViolationCount] = useState(0);
  const [securityGuidance, setSecurityGuidance] = useState('');
  const violationToastAtRef = useRef({});
  const forcedExitHandledRef = useRef(false);

  const showRealtimeToast = useCallback((toastKey, message, level = 'warning') => {
    const key = String(toastKey || 'generic');
    const now = Date.now();
    const lastAt = violationToastAtRef.current[key] || 0;
    if (now - lastAt < 1500) {
      return;
    }
    violationToastAtRef.current[key] = now;

    if (level === 'error') {
      toast.error(message);
      return;
    }
    toast(message);
  }, []);

  const handleViolation = useCallback((v) => {
    const normalized = normalizeViolation(v);
    const violationTypeUpper = String(normalized.rawType || normalized.key || '').toUpperCase();

    if (violationTypeUpper === 'AI_SERVICE_UNAVAILABLE') {
      // Keep exam resilient if AI service is restarting; do not surface this to students.
      return;
    }

    setSecurityViolationCount((c) => c + 1);
    setSecurityGuidance(normalized.message || normalized.label);
    showRealtimeToast(`violation-${normalized.key}`, `${normalized.label}: ${normalized.message}`, 'error');

    if (TRACKED_WARNING_TYPES.has(normalized.key)) {
      setSecurityWarningCount((count) => count + 1);
    }
  }, [showRealtimeToast]);

  const handleSecurityWarning = useCallback((payload) => {
    if (payload?.message) {
      setSecurityGuidance(payload.message);
      showRealtimeToast(
        `warning-${payload?.warningType || payload?.type || payload?.message}`,
        payload.message,
        'warning'
      );
    }
    if (typeof payload?.riskScore === 'number') {
      setSecurityRiskScore(payload.riskScore);
    }
    if (typeof payload?.warningCount === 'number') {
      setSecurityWarningCount(payload.warningCount);
    }
    if (typeof payload?.violationCount === 'number') {
      setSecurityViolationCount(payload.violationCount);
    }
  }, [showRealtimeToast]);

  const handleSecurityRiskUpdate = useCallback((payload) => {
    if (typeof payload?.riskScore === 'number') {
      setSecurityRiskScore(payload.riskScore);
    }
    if (typeof payload?.warningCount === 'number') {
      setSecurityWarningCount(payload.warningCount);
    }
    if (typeof payload?.violationCount === 'number') {
      setSecurityViolationCount(payload.violationCount);
    }
  }, []);

  // Resume proctoring session — continues webcam/screen capture and AI analysis
  const {
    status: proctoringStatus,
    streamHealth,
    webcamReady,
    screenReady,
    monitoringReady,
    secureContext,
    mediaSupport = { webcam: false, screen: false },
    mediaErrors = {},
    videoRef: proctoringVideoRef,
    canvasRef: proctoringCanvasRef,
    startExamSession,
    endSession: endProctoringSession,
  } = useProctoring({
    assessmentId,
    enabled: !!sessionId,
    existingSessionId: sessionId,
    onViolation: handleViolation,
    onWarning: handleSecurityWarning,
    onStatusChange: (payload) => {
      const status = String(payload?.status || '').toUpperCase();
      if (forcedExitHandledRef.current) {
        return;
      }

      if (status === 'TERMINATED' || status === 'INVALIDATED' || status === 'REJECTED') {
        forcedExitHandledRef.current = true;
        toast.error(payload?.rejectionReason || payload?.reason || 'Session ended by faculty review.');
        endProctoringSession();
        navigate('/student/assessments', { replace: true });
      }
    },
  });

  const handleSecurityTermination = useCallback((summary = {}) => {
    if (forcedExitHandledRef.current) {
      return;
    }
    forcedExitHandledRef.current = true;

    const reason = String(summary?.reason || '').toLowerCase();
    if (reason === 'repeated-tab-switch') {
      toast.error('Assessment terminated due to repeated tab switching.');
    } else {
      toast.error(
        `Assessment auto-terminated at risk ${Math.round(summary?.riskScore ?? RISK_TERMINATION_THRESHOLD)}%.`
      );
    }
    endProctoringSession();
    navigate('/student/assessments', { replace: true });
  }, [endProctoringSession, navigate]);

  const secureExam = useSecureExam({
    enabled: !!sessionId && monitoringReady,
    onViolation: handleViolation,
    onWarning: handleSecurityWarning,
    onRiskUpdate: handleSecurityRiskUpdate,
    onTerminate: handleSecurityTermination,
    sessionId,
    assessmentId,
  });
  const {
    riskScore: hookRiskScore = 0,
    warningCount: hookWarningCount = 0,
    violationCount: hookViolationCount = 0,
  } = secureExam;
  const examActivationRequestedRef = useRef(false);

  useEffect(() => {
    if (!sessionId || !monitoringReady || examActivationRequestedRef.current) {
      return;
    }

    examActivationRequestedRef.current = true;
    startExamSession().then((started) => {
      if (!started) {
        examActivationRequestedRef.current = false;
      }
    });
  }, [monitoringReady, sessionId, startExamSession]);

  // Question state
  const [activeQuestionIdx, setActiveQuestionIdx] = useState(0);
  const [codeMap, setCodeMap] = useState({}); // { questionId: code }
  const [langMap, setLangMap] = useState({}); // { questionId: language }
  const [testResults, setTestResults] = useState({}); // { questionId: result }
  const [submittedQuestions, setSubmittedQuestions] = useState(new Set());

  // Resizable split
  const [leftWidth, setLeftWidth] = useState(40);
  const [outputHeight] = useState(30); // percentage of right panel

  // Fetch assessment
  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
    enabled: !!assessmentId,
  });

  // Fetch student-specific questions (1 Easy + 1 Medium)
  const { data: questions = [], isLoading: loadingQuestions } = useQuery({
    queryKey: ['my-assessment-questions', assessmentId, user?.userId],
    queryFn: async () => {
      const fetchedQuestions = await getMyAssessmentQuestions(assessmentId, user?.userId);

      if (Array.isArray(fetchedQuestions) && fetchedQuestions.length > 0) {
        setCodeMap((prev) => {
          const next = { ...prev };
          let changed = false;
          fetchedQuestions.forEach((q) => {
            if (!next[q.questionId]) {
              next[q.questionId] = q.starterCode || DEFAULT_STARTER_CODE.java || '';
              changed = true;
            }
          });
          return changed ? next : prev;
        });

        setLangMap((prev) => {
          const next = { ...prev };
          let changed = false;
          fetchedQuestions.forEach((q) => {
            if (!next[q.questionId]) {
              next[q.questionId] = POPULAR_LANGUAGES[0];
              changed = true;
            }
          });
          return changed ? next : prev;
        });
      }

      return fetchedQuestions;
    },
    enabled: !!assessmentId && !!user?.userId,
  });

  const currentQuestion = questions[activeQuestionIdx];
  const currentQuestionId = currentQuestion?.questionId;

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
      endProctoringSession();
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
  const requiresMonitoringPrompt = !monitoringReady || ['MEDIA_SETUP_REQUIRED', 'RESUMING'].includes(proctoringStatus);

  return (
    <div className="h-screen flex flex-col bg-[#1e1e1e] overflow-hidden select-none">
      {/* Hidden proctoring video/canvas elements for AI frame capture */}
      <video ref={proctoringVideoRef} autoPlay playsInline muted className="hidden" />
      <canvas ref={proctoringCanvasRef} className="hidden" />

      {requiresMonitoringPrompt && (
        <div className="absolute inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-6">
          <div className="w-full max-w-lg rounded-2xl border border-gray-700 bg-[#1f1f1f] p-6 text-white shadow-2xl">
            <div className="flex items-center gap-3 mb-4">
              <Shield className="h-6 w-6 text-amber-400" />
              <div>
                <h2 className="text-lg font-semibold">Monitoring Access Required</h2>
                <p className="text-sm text-gray-400">Camera and screen sharing must remain active before the exam can continue.</p>
              </div>
            </div>

            {!secureContext && (
              <p className="rounded-lg border border-red-500/40 bg-red-500/10 px-3 py-2 text-sm text-red-300 mb-3">
                Secure media capture requires HTTPS or localhost.
              </p>
            )}

            {!mediaSupport.webcam && (
              <p className="rounded-lg border border-red-500/40 bg-red-500/10 px-3 py-2 text-sm text-red-300 mb-3">
                Your browser does not support the required camera capture APIs.
              </p>
            )}

            {!mediaSupport.screen && (
              <p className="rounded-lg border border-red-500/40 bg-red-500/10 px-3 py-2 text-sm text-red-300 mb-3">
                Your browser does not support the required screen sharing APIs.
              </p>
            )}

            {mediaErrors.webcam && (
              <div className="rounded-lg border border-amber-500/40 bg-amber-500/10 px-3 py-2 text-sm text-amber-200 space-y-1 mb-4">
                {mediaErrors.webcam && <p>{mediaErrors.webcam.message}</p>}
              </div>
            )}

            {mediaErrors.screen && (
              <div className="rounded-lg border border-amber-500/40 bg-amber-500/10 px-3 py-2 text-sm text-amber-200 space-y-1 mb-4">
                {mediaErrors.screen && <p>{mediaErrors.screen.message}</p>}
              </div>
            )}

            <div className="grid gap-2 text-sm text-gray-300 mb-5">
              <div className="flex items-center justify-between rounded-lg bg-white/5 px-3 py-2">
                <span>Camera</span>
                <span className={webcamReady ? 'text-green-400' : 'text-red-300'}>{webcamReady ? 'Ready' : 'Not connected'}</span>
              </div>
              <div className="flex items-center justify-between rounded-lg bg-white/5 px-3 py-2">
                <span>Screen sharing</span>
                <span className={screenReady ? 'text-green-400' : 'text-red-300'}>{screenReady ? 'Ready' : 'Not connected'}</span>
              </div>
              <div className="flex items-center justify-between rounded-lg bg-white/5 px-3 py-2">
                <span>Monitoring session</span>
                <span className="text-amber-300">{proctoringStatus}</span>
              </div>
            </div>

            <button
              onClick={() => {
                examActivationRequestedRef.current = true;
                startExamSession().then((started) => {
                  if (!started) {
                    examActivationRequestedRef.current = false;
                  }
                });
              }}
              className="w-full rounded-xl bg-amber-500 px-4 py-3 text-sm font-semibold text-black hover:bg-amber-400 transition"
            >
              Enable Monitoring And Continue
            </button>
          </div>
        </div>
      )}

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
          <span className="text-xs text-amber-300 border border-amber-500/40 bg-amber-500/10 rounded px-2 py-1">
            Risk {Math.round(Math.max(securityRiskScore, hookRiskScore))}%
          </span>
          <span className="text-xs text-gray-300">Warnings: {Math.max(securityWarningCount, hookWarningCount)}</span>
          <span className="text-xs text-gray-300">Violations: {Math.max(securityViolationCount, hookViolationCount)}</span>

          {streamHealth !== 'HEALTHY' && (
            <span className="text-xs text-amber-300 flex items-center gap-1">
              <AlertTriangle className="h-3.5 w-3.5" />
              {streamHealth === 'OFFLINE' ? 'Connection lost' : 'Monitoring recovering'}
            </span>
          )}

          {securityGuidance && (
            <span className="text-xs text-gray-300 max-w-64 truncate" title={securityGuidance}>
              Guidance: {securityGuidance}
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
>>>>>>> Stashed changes
