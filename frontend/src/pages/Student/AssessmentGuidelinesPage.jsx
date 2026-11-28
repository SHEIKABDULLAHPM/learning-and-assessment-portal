import { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import toast from 'react-hot-toast';
import {
  Shield, AlertTriangle, CheckCircle2, ArrowRight, ArrowLeft, Clock, ListChecks, MapPin,
  Timer, Check, Terminal, Code2, Monitor, Clipboard, Eye, Camera, Mic, Fingerprint,
  Users, PhoneOff, Lock, MousePointer2, Keyboard, Scissors, Smartphone, Ban, FlaskConical,
} from 'lucide-react';

// Maps the icon keys produced by buildAssessmentGuidelines to consistent icons.
const GUIDELINE_ICONS = {
  timer: Timer,
  check: Check,
  terminal: Terminal,
  code: Code2,
  monitor: Monitor,
  clipboard: Clipboard,
  eye: Eye,
  camera: Camera,
  mic: Mic,
  fingerprint: Fingerprint,
  users: Users,
  'phone-off': PhoneOff,
  lock: Lock,
  mouse: MousePointer2,
  keyboard: Keyboard,
  scissors: Scissors,
  smartphone: Smartphone,
  'arrow-right': ArrowRight,
  ban: Ban,
  alert: AlertTriangle,
  flask: FlaskConical,
};
import {
  getAssessment,
  getAssessmentProctoringPolicy,
  getMyAssessmentAttendance,
  buildAssessmentGuidelines,
} from '../../features/assessment/assessmentService';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Button from '../../components/ui/Button';
import AssessmentTopHeader from '../../components/student/AssessmentTopHeader';

export default function AssessmentGuidelinesPage() {
  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const [accepted, setAccepted] = useState(false);

  const { data: assessment, isLoading, isError, refetch } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
    enabled: !!assessmentId,
  });

  // The assessment detail already embeds its proctoring policy, but fetch it
  // explicitly so the guideline list is correct even if it is missing.
  const { data: policy } = useQuery({
    queryKey: ['assessment-proctoring-policy', assessmentId],
    queryFn: () => getAssessmentProctoringPolicy(assessmentId),
    enabled: !!assessmentId,
  });

  const { data: attendance, isLoading: loadingAttendance, isError: attendanceError } = useQuery({
    queryKey: ['my-assessment-attendance', assessmentId],
    queryFn: () => getMyAssessmentAttendance(assessmentId),
    enabled: !!assessmentId,
    retry: false,
  });

  useEffect(() => {
    if (loadingAttendance) return;
    const isPresent = attendance?.canLaunch === true || attendance?.status === 'PRESENT';
    if (attendanceError || (attendance && !isPresent)) {
      toast.error("Instructor approval required before starting assessment.");
      const courseId = assessment?.courseId || assessment?.course?.courseId;
      navigate(courseId ? `/student/my-courses/${courseId}/learn` : '/student/my-courses', { replace: true });
    }
  }, [attendance, attendanceError, loadingAttendance, assessment, navigate]);

  if (isLoading || loadingAttendance) {
    return <LoadingSpinner message="Loading assessment details..." className="h-dvh" />;
  }

  // A failed fetch must not render empty guidelines (it previously fell through
  // as if the assessment simply had none).
  if (isError || !assessment) {
    return (
      <div className="min-h-dvh flex flex-col items-center justify-center gap-3 p-6 text-center">
        <p className="text-sm font-semibold text-gray-800">Unable to load these exam guidelines</p>
        <p className="text-xs text-gray-500">Something went wrong while fetching the assessment details.</p>
        <button
          type="button"
          onClick={() => refetch()}
          className="px-4 py-2 rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white text-sm font-semibold shadow-sm transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/40"
        >
          Try again
        </button>
      </div>
    );
  }

  const guidelines = buildAssessmentGuidelines(assessment, policy);
  // When the instructor configured a per-attempt question count, each student gets
  // a random draw of that many questions — show the drawn size, not the full bank.
  const drawnCount =
    assessment?.questionCount != null && assessment?.questions?.length != null
      ? Math.min(Number(assessment.questionCount), assessment.questions.length)
      : null;
  const questionCount = drawnCount ?? assessment?.questions?.length ?? null;

  const handleStart = () => {
    if (!accepted) return;
    navigate(`/student/assessment/${assessmentId}/proctoring`);
  };

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col">
      <AssessmentTopHeader />
      <div className="flex-1 flex items-center justify-center p-4 py-8">
        <div className="w-full max-w-2xl animate-fadeIn">
        {/* Header */}
        <div className="text-center mb-5">
          <div className="inline-flex items-center justify-center h-12 w-12 rounded-xl bg-gradient-to-br from-indigo-600 to-violet-600 shadow-md shadow-indigo-600/25 mb-3">
            <Shield className="h-6 w-6 text-white" />
          </div>
          <h1 className="text-2xl font-bold text-gray-900 mb-1 tracking-tight">Secure Assessment</h1>
          <p className="text-gray-500 font-medium">
            {assessment?.title || 'Assessment'} · {assessment?.durationMinutes} minutes
          </p>
        </div>

        {/* Guidelines Card */}
        <div className="bg-white rounded-2xl shadow-xl shadow-gray-200/60 border border-gray-200 overflow-hidden">
          <div className="px-5 py-3 bg-gradient-to-r from-amber-50 to-orange-50 border-b border-amber-100">
            <div className="flex items-center gap-2.5 text-amber-700">
              <AlertTriangle className="h-5 w-5" />
              <h2 className="font-semibold">Assessment Guidelines</h2>
            </div>
            <p className="text-sm text-amber-600/80 mt-1">
              Please read the following guidelines carefully before starting.
            </p>
          </div>

          <div className="p-4 sm:p-5 space-y-2">
            {guidelines.map((guideline, index) => {
              const Icon = GUIDELINE_ICONS[guideline.icon] || Shield;
              return (
                <div key={index} className="flex items-start gap-3 p-2 rounded-lg hover:bg-slate-50 transition-colors">
                  <span className="mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-md bg-indigo-50 text-indigo-600">
                    <Icon className="h-3.5 w-3.5" />
                  </span>
                  <p className="pt-1 text-gray-600 text-sm leading-snug">{guideline.text}</p>
                </div>
              );
            })}
          </div>

          {/* Assessment Info */}
          <div className="px-5 py-3 bg-slate-50 border-t border-gray-200">
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-sm">
              <div>
                <span className="text-xs text-gray-400 font-medium uppercase tracking-wide">Course</span>
                <p className="text-gray-700 font-semibold mt-0.5 line-clamp-1">{assessment?.course?.title || '-'}</p>
              </div>
              <div>
                <span className="text-xs text-gray-400 font-medium uppercase tracking-wide flex items-center gap-1">
                  <Clock className="h-3 w-3" /> Duration
                </span>
                <p className="text-gray-700 font-semibold mt-0.5">{assessment?.durationMinutes} minutes</p>
              </div>
              <div>
                <span className="text-xs text-gray-400 font-medium uppercase tracking-wide flex items-center gap-1">
                  <ListChecks className="h-3 w-3" /> Questions
                </span>
                <p className="text-gray-700 font-semibold mt-0.5">{questionCount ?? 'Per assessment'}</p>
                {drawnCount != null && (
                  <p className="text-[10px] text-gray-400 mt-0.5">randomly drawn per student</p>
                )}
              </div>
              {assessment?.venue && (
                <div>
                  <span className="text-xs text-gray-400 font-medium uppercase tracking-wide flex items-center gap-1">
                    <MapPin className="h-3 w-3" /> Venue
                  </span>
                  <p className="text-gray-700 font-semibold mt-0.5 line-clamp-1">{assessment.venue}</p>
                </div>
              )}
            </div>
          </div>

          {/* Acceptance */}
          <div className="p-5 border-t border-gray-200">
            <label className="flex items-start gap-3 cursor-pointer group">
              <input
                type="checkbox"
                checked={accepted}
                onChange={(e) => setAccepted(e.target.checked)}
                className="mt-0.5 h-5 w-5 rounded-md border-gray-300 text-indigo-600 focus:ring-indigo-500 focus:ring-offset-2 accent-indigo-600"
              />
              <span className="text-sm text-gray-600 group-hover:text-gray-800 transition-colors leading-snug">
                I have read and understood the guidelines and agree to follow the rules. Any
                violation may lead to disqualification.
              </span>
            </label>
          </div>

          {/* Actions */}
          <div className="px-5 py-3 border-t border-gray-200 flex items-center justify-between bg-slate-50/60">
            <Button
              variant="ghost"
              onClick={() => navigate('/student/my-courses')}
            >
              <ArrowLeft className="h-4 w-4" />
              Back
            </Button>
            <Button
              onClick={handleStart}
              disabled={!accepted}
            >
              <CheckCircle2 className="h-4 w-4" />
              Begin Setup
              <ArrowRight className="h-4 w-4" />
            </Button>
          </div>
        </div>
      </div>
      </div>
    </div>
  );
}
