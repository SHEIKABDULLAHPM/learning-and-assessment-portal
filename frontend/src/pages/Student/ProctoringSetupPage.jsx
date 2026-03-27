<<<<<<< Updated upstream
import { createElement, useState, useCallback } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Camera, Monitor, Shield, Loader2, CheckCircle, XCircle, AlertTriangle } from 'lucide-react';
import { getAssessment } from '../../features/assessment/assessmentService';
import useProctoring from '../../hooks/useProctoring';
import { useAuth } from '../../hooks/useAuth';
import toast from 'react-hot-toast';

export default function ProctoringSetupPage() {
  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();
  const [warningMessage, setWarningMessage] = useState(null);

  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
    enabled: !!assessmentId,
  });

  const handleViolation = useCallback((v) => {
    toast.error(`Violation: ${v.violationType || v.message || 'Unknown'}`);
  }, []);

  const handleWarning = useCallback((w) => {
    setWarningMessage(w.message);
  }, []);

  const handleStatusChange = useCallback(
    (data) => {
      if (data.status === 'APPROVED' || data.status === 'IN_PROGRESS') {
        toast.success('Session approved! Starting exam...');
        setTimeout(() => {
          navigate(`/student/assessment/${assessmentId}/exam`, {
            state: { sessionId: data.sessionId },
          });
        }, 1500);
      } else if (data.status === 'REJECTED') {
        toast.error('Session was rejected by faculty.');
      } else if (data.status === 'TERMINATED') {
        toast.error('Session was terminated.');
        navigate(`/student/assessments`);
      }
    },
    [assessmentId, navigate]
  );

  const {
    session,
    status,
    webcamReady,
    screenReady,
    mediaErrors,
    startSession,
    videoRef,
    canvasRef,
  } = useProctoring({
    assessmentId,
    studentId: user?.userId,
    enabled: true,
    onViolation: handleViolation,
    onWarning: handleWarning,
    onStatusChange: handleStatusChange,
  });

  const statusMessage = {
    IDLE: 'Click "Begin Setup" to start the proctoring process.',
    STARTING: 'Initializing webcam and session...',
    WEBCAM_DENIED: 'Webcam access was denied. Please allow camera permissions and try again.',
    MEDIA_SETUP_REQUIRED: 'Screen sharing is required for proctored exams. Please allow permissions and retry.',
    IDENTITY_CHECK_FAILED: 'Identity verification failed. Capture a clearer face image and retry setup.',
    PENDING_APPROVAL: 'Your session is pending faculty approval. Please wait...',
    APPROVED: 'Session approved! Redirecting to exam...',
    REJECTED: 'Your session was rejected by faculty.',
    TERMINATED: 'Your session was terminated.',
    ERROR: 'Setup failed. Check the details below and retry.',
  };

  const statusColor = {
    IDLE: 'text-gray-600',
    STARTING: 'text-blue-600',
    WEBCAM_DENIED: 'text-red-600',
    MEDIA_SETUP_REQUIRED: 'text-red-600',
    IDENTITY_CHECK_FAILED: 'text-red-600',
    PENDING_APPROVAL: 'text-yellow-600',
    APPROVED: 'text-green-600',
    REJECTED: 'text-red-600',
    TERMINATED: 'text-red-600',
    ERROR: 'text-red-600',
  };

  if (loadingAssessment) {
    return (
      <div className="min-h-screen flex items-center justify-center">
        <Loader2 className="h-8 w-8 animate-spin text-indigo-500" />
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-linear-to-br from-slate-50 to-indigo-50 flex items-center justify-center p-4">
      {/* Hidden canvas for frame capture */}
      <canvas ref={canvasRef} className="hidden" />

      <div className="w-full max-w-2xl">
        {/* Header Card */}
        <div className="bg-white rounded-2xl shadow-lg border border-gray-100 overflow-hidden">
          <div className="bg-indigo-600 px-6 py-4">
            <div className="flex items-center gap-3">
              <Shield className="h-6 w-6 text-white" />
              <div>
                <h1 className="text-lg font-bold text-white">Proctored Exam Setup</h1>
                <p className="text-indigo-200 text-sm">{assessment?.title || 'Assessment'}</p>
              </div>
            </div>
          </div>

          <div className="p-6 space-y-6">
            {/* Warning alert from faculty */}
            {warningMessage && (
              <div className="rounded-lg bg-yellow-50 border border-yellow-200 p-4 flex items-start gap-3">
                <AlertTriangle className="h-5 w-5 text-yellow-600 mt-0.5 shrink-0" />
                <div>
                  <p className="text-sm font-medium text-yellow-800">Faculty Warning</p>
                  <p className="text-sm text-yellow-700 mt-1">{warningMessage}</p>
                </div>
                <button
                  onClick={() => setWarningMessage(null)}
                  className="ml-auto text-yellow-500 hover:text-yellow-700"
                >
                  <XCircle className="h-4 w-4" />
                </button>
              </div>
            )}

            {/* Webcam Preview */}
            <div className="rounded-xl bg-gray-900 aspect-video flex items-center justify-center overflow-hidden">
              {webcamReady ? (
                <video
                  ref={videoRef}
                  autoPlay
                  playsInline
                  muted
                  className="w-full h-full object-cover"
                />
              ) : (
                <div className="text-center text-gray-400">
                  <Camera className="mx-auto h-12 w-12 mb-2" />
                  <p className="text-sm">Camera preview will appear here</p>
                </div>
              )}
            </div>

            {/* Checklist */}
            <div className="space-y-3">
              <h3 className="text-sm font-semibold text-gray-700">Pre-exam Checklist</h3>
              <CheckItem label="Camera access" checked={webcamReady} icon={Camera} />
              <CheckItem label="Screen sharing access" checked={screenReady} icon={Monitor} />
              <CheckItem label="Proctoring session created" checked={!!session} icon={Shield} />
            </div>

            {/* Status */}
            <div className={`rounded-lg bg-gray-50 p-4 text-center ${statusColor[status] || 'text-gray-600'}`}>
              {status === 'STARTING' || status === 'PENDING_APPROVAL' ? (
                <div className="flex items-center justify-center gap-2">
                  <Loader2 className="h-4 w-4 animate-spin" />
                  <span className="text-sm font-medium">{statusMessage[status]}</span>
                </div>
              ) : (
                <span className="text-sm font-medium">{statusMessage[status] || status}</span>
              )}
              {(mediaErrors?.webcam?.message || mediaErrors?.screen?.message) && (
                <p className="mt-2 text-xs text-red-500">
                  {mediaErrors?.screen?.message || mediaErrors?.webcam?.message}
                </p>
              )}
            </div>

            {/* Action */}
            {status === 'IDLE' && (
              <button
                onClick={startSession}
                className="w-full rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 transition"
              >
                Begin Setup
              </button>
            )}

            {status === 'WEBCAM_DENIED' && (
              <button
                onClick={startSession}
                className="w-full rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 transition"
              >
                Retry Setup
              </button>
            )}

            {status === 'MEDIA_SETUP_REQUIRED' && (
              <button
                onClick={startSession}
                className="w-full rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 transition"
              >
                Retry Setup
              </button>
            )}

            {status === 'IDENTITY_CHECK_FAILED' && (
              <button
                onClick={startSession}
                className="w-full rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 transition"
              >
                Retry Identity Verification
              </button>
            )}

            {status === 'ERROR' && (
              <button
                onClick={startSession}
                className="w-full rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 transition"
              >
                Retry
              </button>
            )}

            {status === 'REJECTED' && (
              <button
                onClick={() => navigate('/student/assessments')}
                className="w-full rounded-xl bg-gray-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-gray-700 transition"
              >
                Back to Assessments
              </button>
            )}
          </div>
        </div>

        {/* Guidelines */}
        <div className="mt-4 rounded-xl bg-white/80 backdrop-blur p-5 shadow-sm border border-gray-100">
          <h3 className="text-sm font-semibold text-gray-700 mb-2">Important Guidelines</h3>
          <ul className="space-y-1 text-xs text-gray-500">
            <li>• Ensure you are in a well-lit, quiet room.</li>
            <li>• Keep your face clearly visible to the camera at all times.</li>
            <li>• Do not use mobile phones or secondary devices.</li>
            <li>• Do not leave the exam window or switch tabs.</li>
            <li>• Any suspicious activity will be flagged and reported.</li>
          </ul>
        </div>
      </div>
    </div>
  );
}

function CheckItem({ label, checked, icon: Icon, detail }) {
  return (
    <div className="flex items-start gap-3">
      {checked ? (
        <CheckCircle className="h-5 w-5 text-green-500" />
      ) : (
        <div className="h-5 w-5 rounded-full border-2 border-gray-300" />
      )}
      {createElement(Icon, { className: 'h-4 w-4 text-gray-400' })}
      <div>
        <span className={`text-sm ${checked ? 'text-gray-900' : 'text-gray-400'}`}>{label}</span>
        {detail && (
          <p className="text-xs text-gray-500 mt-0.5">{detail}</p>
        )}
      </div>
    </div>
  );
}
=======
import { createElement, useState, useCallback } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Camera, Monitor, Shield, Loader2, CheckCircle, XCircle, AlertTriangle } from 'lucide-react';
import { getAssessment } from '../../features/assessment/assessmentService';
import useProctoring from '../../hooks/useProctoring';
import { useAuth } from '../../hooks/useAuth';
import toast from 'react-hot-toast';

export default function ProctoringSetupPage() {
  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();
  const [warningMessage, setWarningMessage] = useState(null);

  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
    enabled: !!assessmentId,
  });

  const handleViolation = useCallback((v) => {
    toast.error(`Violation: ${v.violationType || v.message || 'Unknown'}`);
  }, []);

  const handleWarning = useCallback((w) => {
    setWarningMessage(w.message);
  }, []);

  const handleStatusChange = useCallback(
    (data) => {
      if (data.status === 'APPROVED' || data.status === 'IN_PROGRESS') {
        toast.success('Session approved! Starting exam...');
        setTimeout(() => {
          navigate(`/student/assessment/${assessmentId}/exam`, {
            state: { sessionId: data.sessionId },
          });
        }, 1500);
      } else if (data.status === 'REJECTED') {
        toast.error('Session was rejected by faculty.');
      } else if (data.status === 'TERMINATED') {
        toast.error('Session was terminated.');
        navigate(`/student/assessments`);
      }
    },
    [assessmentId, navigate]
  );

  const {
    session,
    status,
    webcamReady,
    screenReady,
    mediaErrors,
    startSession,
    videoRef,
    canvasRef,
  } = useProctoring({
    assessmentId,
    studentId: user?.userId,
    enabled: true,
    onViolation: handleViolation,
    onWarning: handleWarning,
    onStatusChange: handleStatusChange,
  });

  const statusMessage = {
    IDLE: 'Click "Begin Setup" to start the proctoring process.',
    STARTING: 'Initializing webcam and session...',
    WEBCAM_DENIED: 'Webcam access was denied. Please allow camera permissions and try again.',
    MEDIA_SETUP_REQUIRED: 'Screen sharing is required for proctored exams. Please allow permissions and retry.',
    IDENTITY_CHECK_FAILED: 'Identity verification failed. Capture a clearer face image and retry setup.',
    PENDING_APPROVAL: 'Your session is pending faculty approval. Please wait...',
    APPROVED: 'Session approved! Redirecting to exam...',
    REJECTED: 'Your session was rejected by faculty.',
    TERMINATED: 'Your session was terminated.',
    ERROR: 'Setup failed. Check the details below and retry.',
  };

  const statusColor = {
    IDLE: 'text-gray-600',
    STARTING: 'text-blue-600',
    WEBCAM_DENIED: 'text-red-600',
    MEDIA_SETUP_REQUIRED: 'text-red-600',
    IDENTITY_CHECK_FAILED: 'text-red-600',
    PENDING_APPROVAL: 'text-yellow-600',
    APPROVED: 'text-green-600',
    REJECTED: 'text-red-600',
    TERMINATED: 'text-red-600',
    ERROR: 'text-red-600',
  };

  if (loadingAssessment) {
    return (
      <div className="min-h-screen flex items-center justify-center">
        <Loader2 className="h-8 w-8 animate-spin text-indigo-500" />
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-linear-to-br from-slate-50 to-indigo-50 flex items-center justify-center p-4">
      {/* Hidden canvas for frame capture */}
      <canvas ref={canvasRef} className="hidden" />

      <div className="w-full max-w-2xl">
        {/* Header Card */}
        <div className="bg-white rounded-2xl shadow-lg border border-gray-100 overflow-hidden">
          <div className="bg-indigo-600 px-6 py-4">
            <div className="flex items-center gap-3">
              <Shield className="h-6 w-6 text-white" />
              <div>
                <h1 className="text-lg font-bold text-white">Proctored Exam Setup</h1>
                <p className="text-indigo-200 text-sm">{assessment?.title || 'Assessment'}</p>
              </div>
            </div>
          </div>

          <div className="p-6 space-y-6">
            {/* Warning alert from faculty */}
            {warningMessage && (
              <div className="rounded-lg bg-yellow-50 border border-yellow-200 p-4 flex items-start gap-3">
                <AlertTriangle className="h-5 w-5 text-yellow-600 mt-0.5 shrink-0" />
                <div>
                  <p className="text-sm font-medium text-yellow-800">Faculty Warning</p>
                  <p className="text-sm text-yellow-700 mt-1">{warningMessage}</p>
                </div>
                <button
                  onClick={() => setWarningMessage(null)}
                  className="ml-auto text-yellow-500 hover:text-yellow-700"
                >
                  <XCircle className="h-4 w-4" />
                </button>
              </div>
            )}

            {/* Webcam Preview */}
            <div className="rounded-xl bg-gray-900 aspect-video flex items-center justify-center overflow-hidden">
              {webcamReady ? (
                <video
                  ref={videoRef}
                  autoPlay
                  playsInline
                  muted
                  className="w-full h-full object-cover"
                />
              ) : (
                <div className="text-center text-gray-400">
                  <Camera className="mx-auto h-12 w-12 mb-2" />
                  <p className="text-sm">Camera preview will appear here</p>
                </div>
              )}
            </div>

            {/* Checklist */}
            <div className="space-y-3">
              <h3 className="text-sm font-semibold text-gray-700">Pre-exam Checklist</h3>
              <CheckItem label="Camera access" checked={webcamReady} icon={Camera} />
              <CheckItem label="Screen sharing access" checked={screenReady} icon={Monitor} />
              <CheckItem label="Proctoring session created" checked={!!session} icon={Shield} />
            </div>

            {/* Status */}
            <div className={`rounded-lg bg-gray-50 p-4 text-center ${statusColor[status] || 'text-gray-600'}`}>
              {status === 'STARTING' || status === 'PENDING_APPROVAL' ? (
                <div className="flex items-center justify-center gap-2">
                  <Loader2 className="h-4 w-4 animate-spin" />
                  <span className="text-sm font-medium">{statusMessage[status]}</span>
                </div>
              ) : (
                <span className="text-sm font-medium">{statusMessage[status] || status}</span>
              )}
              {(mediaErrors?.webcam?.message || mediaErrors?.screen?.message) && (
                <p className="mt-2 text-xs text-red-500">
                  {mediaErrors?.screen?.message || mediaErrors?.webcam?.message}
                </p>
              )}
            </div>

            {/* Action */}
            {status === 'IDLE' && (
              <button
                onClick={startSession}
                className="w-full rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 transition"
              >
                Begin Setup
              </button>
            )}

            {status === 'WEBCAM_DENIED' && (
              <button
                onClick={startSession}
                className="w-full rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 transition"
              >
                Retry Setup
              </button>
            )}

            {status === 'MEDIA_SETUP_REQUIRED' && (
              <button
                onClick={startSession}
                className="w-full rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 transition"
              >
                Retry Setup
              </button>
            )}

            {status === 'IDENTITY_CHECK_FAILED' && (
              <button
                onClick={startSession}
                className="w-full rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 transition"
              >
                Retry Identity Verification
              </button>
            )}

            {status === 'ERROR' && (
              <button
                onClick={startSession}
                className="w-full rounded-xl bg-indigo-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 transition"
              >
                Retry
              </button>
            )}

            {status === 'REJECTED' && (
              <button
                onClick={() => navigate('/student/assessments')}
                className="w-full rounded-xl bg-gray-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-gray-700 transition"
              >
                Back to Assessments
              </button>
            )}
          </div>
        </div>

        {/* Guidelines */}
        <div className="mt-4 rounded-xl bg-white/80 backdrop-blur p-5 shadow-sm border border-gray-100">
          <h3 className="text-sm font-semibold text-gray-700 mb-2">Important Guidelines</h3>
          <ul className="space-y-1 text-xs text-gray-500">
            <li>• Ensure you are in a well-lit, quiet room.</li>
            <li>• Keep your face clearly visible to the camera at all times.</li>
            <li>• Do not use mobile phones or secondary devices.</li>
            <li>• Do not leave the exam window or switch tabs.</li>
            <li>• Any suspicious activity will be flagged and reported.</li>
          </ul>
        </div>
      </div>
    </div>
  );
}

function CheckItem({ label, checked, icon: Icon, detail }) {
  return (
    <div className="flex items-start gap-3">
      {checked ? (
        <CheckCircle className="h-5 w-5 text-green-500" />
      ) : (
        <div className="h-5 w-5 rounded-full border-2 border-gray-300" />
      )}
      {createElement(Icon, { className: 'h-4 w-4 text-gray-400' })}
      <div>
        <span className={`text-sm ${checked ? 'text-gray-900' : 'text-gray-400'}`}>{label}</span>
        {detail && (
          <p className="text-xs text-gray-500 mt-0.5">{detail}</p>
        )}
      </div>
    </div>
  );
}
>>>>>>> Stashed changes
