<<<<<<< Updated upstream
import { useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  Shield, AlertTriangle, CheckCircle2, ArrowRight, ArrowLeft
} from 'lucide-react';
import { getAssessment, EXAM_GUIDELINES } from '../../features/assessment/assessmentService';
import LoadingSpinner from '../../components/common/LoadingSpinner';

export default function AssessmentGuidelinesPage() {
  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const [accepted, setAccepted] = useState(false);

  const { data: assessment, isLoading } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
    enabled: !!assessmentId,
  });

  if (isLoading) {
    return <LoadingSpinner message="Loading assessment details..." className="h-screen" />;
  }

  const handleStart = () => {
    if (!accepted) return;
    navigate(`/student/assessment/${assessmentId}/proctoring`);
  };

  return (
    <div className="min-h-screen bg-linear-to-br from-gray-900 via-gray-800 to-gray-900 flex items-center justify-center p-4">
      <div className="w-full max-w-2xl">
        {/* Header */}
        <div className="text-center mb-8">
          <div className="inline-flex items-center justify-center w-16 h-16 rounded-full bg-amber-500/10 mb-4">
            <Shield className="h-8 w-8 text-amber-400" />
          </div>
          <h1 className="text-3xl font-bold text-white mb-2">Secure Assessment Mode</h1>
          <p className="text-gray-400">
            {assessment?.title || 'Assessment'} · {assessment?.durationMinutes} minutes
          </p>
        </div>

        {/* Guidelines Card */}
        <div className="bg-gray-800/80 backdrop-blur-sm rounded-2xl border border-gray-700 shadow-xl overflow-hidden">
          <div className="px-6 py-4 bg-amber-500/10 border-b border-amber-500/20">
            <div className="flex items-center gap-2 text-amber-400">
              <AlertTriangle className="h-5 w-5" />
              <h2 className="font-semibold">Assessment Guidelines</h2>
            </div>
            <p className="text-sm text-gray-400 mt-1">
              Please read the following guidelines carefully before starting.
            </p>
          </div>

          <div className="p-6 space-y-4">
            {EXAM_GUIDELINES.map((guideline, index) => (
              <div key={index} className="flex items-start gap-3">
                <span className="text-xl shrink-0 mt-0.5">{guideline.icon}</span>
                <p className="text-gray-300 text-sm leading-relaxed">{guideline.text}</p>
              </div>
            ))}
          </div>

          {/* Assessment Info */}
          <div className="px-6 py-4 bg-gray-900/50 border-t border-gray-700">
            <div className="grid grid-cols-2 gap-4 text-sm">
              <div>
                <span className="text-gray-500">Course</span>
                <p className="text-gray-300 font-medium">{assessment?.course?.title || '-'}</p>
              </div>
              <div>
                <span className="text-gray-500">Duration</span>
                <p className="text-gray-300 font-medium">{assessment?.durationMinutes} minutes</p>
              </div>
              <div>
                <span className="text-gray-500">Questions</span>
                <p className="text-gray-300 font-medium">2 (1 Easy + 1 Medium)</p>
              </div>
              {assessment?.venue && (
                <div>
                  <span className="text-gray-500">Venue</span>
                  <p className="text-gray-300 font-medium">{assessment.venue}</p>
                </div>
              )}
            </div>
          </div>

          {/* Acceptance */}
          <div className="p-6 border-t border-gray-700">
            <label className="flex items-start gap-3 cursor-pointer group">
              <input
                type="checkbox"
                checked={accepted}
                onChange={(e) => setAccepted(e.target.checked)}
                className="mt-1 h-4 w-4 rounded border-gray-600 text-amber-500 focus:ring-amber-500 bg-gray-700"
              />
              <span className="text-sm text-gray-300 group-hover:text-white transition-colors">
                I have read and understood all the guidelines. I agree to follow the rules during
                the assessment. I understand that any violation may result in disqualification.
              </span>
            </label>
          </div>

          {/* Actions */}
          <div className="px-6 py-4 border-t border-gray-700 flex items-center justify-between">
            <button
              onClick={() => navigate('/student/assessments')}
              className="inline-flex items-center gap-2 px-4 py-2 text-sm text-gray-400 hover:text-white transition-colors"
            >
              <ArrowLeft className="h-4 w-4" />
              Back
            </button>
            <button
              onClick={handleStart}
              disabled={!accepted}
              className={`inline-flex items-center gap-2 px-6 py-2.5 text-sm font-medium rounded-lg transition-all ${
                accepted
                  ? 'bg-amber-500 hover:bg-amber-600 text-black shadow-lg shadow-amber-500/25'
                  : 'bg-gray-700 text-gray-500 cursor-not-allowed'
              }`}
            >
              <CheckCircle2 className="h-4 w-4" />
              Start Assessment
              <ArrowRight className="h-4 w-4" />
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
=======
import { useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  Shield, AlertTriangle, CheckCircle2, ArrowRight, ArrowLeft
} from 'lucide-react';
import { getAssessment, EXAM_GUIDELINES } from '../../features/assessment/assessmentService';
import LoadingSpinner from '../../components/common/LoadingSpinner';

export default function AssessmentGuidelinesPage() {
  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const [accepted, setAccepted] = useState(false);

  const { data: assessment, isLoading } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
    enabled: !!assessmentId,
  });

  if (isLoading) {
    return <LoadingSpinner message="Loading assessment details..." className="h-screen" />;
  }

  const handleStart = () => {
    if (!accepted) return;
    navigate(`/student/assessment/${assessmentId}/proctoring`);
  };

  return (
    <div className="min-h-screen bg-linear-to-br from-gray-900 via-gray-800 to-gray-900 flex items-center justify-center p-4">
      <div className="w-full max-w-2xl">
        {/* Header */}
        <div className="text-center mb-8">
          <div className="inline-flex items-center justify-center w-16 h-16 rounded-full bg-amber-500/10 mb-4">
            <Shield className="h-8 w-8 text-amber-400" />
          </div>
          <h1 className="text-3xl font-bold text-white mb-2">Secure Assessment Mode</h1>
          <p className="text-gray-400">
            {assessment?.title || 'Assessment'} · {assessment?.durationMinutes} minutes
          </p>
        </div>

        {/* Guidelines Card */}
        <div className="bg-gray-800/80 backdrop-blur-sm rounded-2xl border border-gray-700 shadow-xl overflow-hidden">
          <div className="px-6 py-4 bg-amber-500/10 border-b border-amber-500/20">
            <div className="flex items-center gap-2 text-amber-400">
              <AlertTriangle className="h-5 w-5" />
              <h2 className="font-semibold">Assessment Guidelines</h2>
            </div>
            <p className="text-sm text-gray-400 mt-1">
              Please read the following guidelines carefully before starting.
            </p>
          </div>

          <div className="p-6 space-y-4">
            {EXAM_GUIDELINES.map((guideline, index) => (
              <div key={index} className="flex items-start gap-3">
                <span className="text-xl shrink-0 mt-0.5">{guideline.icon}</span>
                <p className="text-gray-300 text-sm leading-relaxed">{guideline.text}</p>
              </div>
            ))}
          </div>

          {/* Assessment Info */}
          <div className="px-6 py-4 bg-gray-900/50 border-t border-gray-700">
            <div className="grid grid-cols-2 gap-4 text-sm">
              <div>
                <span className="text-gray-500">Course</span>
                <p className="text-gray-300 font-medium">{assessment?.course?.title || '-'}</p>
              </div>
              <div>
                <span className="text-gray-500">Duration</span>
                <p className="text-gray-300 font-medium">{assessment?.durationMinutes} minutes</p>
              </div>
              <div>
                <span className="text-gray-500">Questions</span>
                <p className="text-gray-300 font-medium">2 (1 Easy + 1 Medium)</p>
              </div>
              {assessment?.venue && (
                <div>
                  <span className="text-gray-500">Venue</span>
                  <p className="text-gray-300 font-medium">{assessment.venue}</p>
                </div>
              )}
            </div>
          </div>

          {/* Acceptance */}
          <div className="p-6 border-t border-gray-700">
            <label className="flex items-start gap-3 cursor-pointer group">
              <input
                type="checkbox"
                checked={accepted}
                onChange={(e) => setAccepted(e.target.checked)}
                className="mt-1 h-4 w-4 rounded border-gray-600 text-amber-500 focus:ring-amber-500 bg-gray-700"
              />
              <span className="text-sm text-gray-300 group-hover:text-white transition-colors">
                I have read and understood all the guidelines. I agree to follow the rules during
                the assessment. I understand that any violation may result in disqualification.
              </span>
            </label>
          </div>

          {/* Actions */}
          <div className="px-6 py-4 border-t border-gray-700 flex items-center justify-between">
            <button
              onClick={() => navigate('/student/assessments')}
              className="inline-flex items-center gap-2 px-4 py-2 text-sm text-gray-400 hover:text-white transition-colors"
            >
              <ArrowLeft className="h-4 w-4" />
              Back
            </button>
            <button
              onClick={handleStart}
              disabled={!accepted}
              className={`inline-flex items-center gap-2 px-6 py-2.5 text-sm font-medium rounded-lg transition-all ${
                accepted
                  ? 'bg-amber-500 hover:bg-amber-600 text-black shadow-lg shadow-amber-500/25'
                  : 'bg-gray-700 text-gray-500 cursor-not-allowed'
              }`}
            >
              <CheckCircle2 className="h-4 w-4" />
              Start Assessment
              <ArrowRight className="h-4 w-4" />
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
>>>>>>> Stashed changes
