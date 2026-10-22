import { useEffect, useEffectEvent, useMemo, useRef, useState } from 'react';
import { useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Shield, AlertTriangle, Save, RotateCcw, Eye,
  Wifi, Lock, FileCode, ChevronDown, ChevronUp, Clock,
  Sliders, Loader2, Sparkles, CheckCircle2, Gavel,
  ScanFace, Camera, UserCheck, Image, Repeat, Activity,
  Smartphone, BookOpen, EyeOff, Mic, CameraOff,
  Monitor, BellRing
} from 'lucide-react';
import toast from 'react-hot-toast';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import PageHeader from '../../components/common/PageHeader';
import {
  getAssessment, getAssessmentProctoringPolicy, getAssessmentProctoringPolicyState,
  previewAssessmentProctoringPolicy, resetAssessmentProctoringPolicy,
  updateAssessmentProctoringPolicy
} from '../../features/assessment/assessmentService';

const defaultPolicy = {
  aiProctoring: true,
  tabSwitchDetectionEnabled: true, multiTabDetectionEnabled: true, tabSwitchLimit: 2,
  copyPasteAllowed: false, pasteInAnswersAllowed: false,
  fullscreenRequired: true, clipboardMonitoring: true, rightClickDisabled: true,
  keyboardBlockingEnabled: true, textSelectionDisabled: true,
  webcamMonitoring: true, screenMonitoring: true,
  faceDetectionEnabled: true, multipleFaceDetection: true, audioMonitoring: true,
  warningThreshold: 3, autoTerminate: true, maxViolationLimit: 5,
  heartbeatTimeoutSeconds: 45, disconnectAutoSubmit: true, singleDeviceLogin: true,
  questionRandomizationEnabled: true, oneQuestionAtATimeMode: false,
  noBackNavigationEnabled: false, hiddenTestCasesEnabled: true,
  microphoneRequired: false, faceVisibilityCheck: true,
  identityVerification: true, profilePhotoMatching: true,
  personDetection: true, mobilePhoneDetection: true,
  prohibitedObjectDetection: true, lookingAwayDetection: true,
  screenshotOnViolation: true,
  realTimeMonitoring: true, liveNotifications: true,
  optionalWebcamRequired: false, optionalScreenSharingRequired: false,
  webcamRequired: true, screenSharingRequired: true,
  continuousIdentityVerification: true, captureEvidenceOnViolation: true,
  assessmentMonitoringEnabled: true,
};

const AI_FIELD_GROUPS = [
  {
    label: 'Face Detection & Tracking',
    desc: 'Detect and track the student\'s face throughout the exam',
    icon: ScanFace,
    color: 'emerald',
    fields: [
      { key: 'faceDetectionEnabled', label: 'Face Detection', hint: 'Detect whether a face is present in the camera feed', icon: ScanFace },
      { key: 'faceVisibilityCheck', label: 'Face Visibility Check', hint: 'Ensure the full face remains visible', icon: Eye },
      { key: 'multipleFaceDetection', label: 'Multiple Face Detection', hint: 'Flag when more than one face is detected', icon: Camera },
      { key: 'lookingAwayDetection', label: 'Looking Away Detection', hint: 'Detect when the student looks away from the screen', icon: EyeOff },
    ],
  },
  {
    label: 'Identity Verification',
    desc: 'Verify and continuously confirm student identity',
    icon: UserCheck,
    color: 'indigo',
    fields: [
      { key: 'identityVerification', label: 'Identity Verification', hint: 'Verify identity against profile photo at exam start', icon: UserCheck },
      { key: 'profilePhotoMatching', label: 'Profile Photo Matching', hint: 'Match captured face with registered profile photo', icon: Image },
      { key: 'continuousIdentityVerification', label: 'Continuous Identity Verification', hint: 'Periodically verify the same person remains', icon: Repeat },
    ],
  },
  {
    label: 'Object & Device Detection',
    desc: 'Detect unauthorized objects, devices, or additional persons',
    icon: Smartphone,
    color: 'amber',
    fields: [
      { key: 'personDetection', label: 'Person Detection', hint: 'Detect if a person is physically present', icon: Activity },
      { key: 'mobilePhoneDetection', label: 'Mobile Phone Detection', hint: 'Detect and flag mobile phones in the frame', icon: Smartphone },
      { key: 'prohibitedObjectDetection', label: 'Prohibited Object Detection', hint: 'Detect books, notes, or unauthorized devices', icon: BookOpen },
    ],
  },
  {
    label: 'Audio Monitoring',
    desc: 'Detect suspicious noises, conversations, or multiple speakers',
    icon: Mic,
    color: 'violet',
    fields: [
      { key: 'audioMonitoring', label: 'Audio Monitoring', hint: 'Detect suspicious noises, voices, or multiple speakers', icon: Mic },
      { key: 'microphoneRequired', label: 'Microphone Required', hint: 'Require microphone access for audio monitoring', icon: Mic },
    ],
  },
  {
    label: 'Monitoring & Evidence',
    desc: 'Configure real-time analysis, evidence capture, and instructor alerts',
    icon: Sparkles,
    color: 'sky',
    fields: [
      { key: 'realTimeMonitoring', label: 'Real-time AI Monitoring', hint: 'Continuous AI-powered frame analysis', icon: Sparkles },
      { key: 'screenshotOnViolation', label: 'Screenshot on Violation', hint: 'Capture evidence when violations are detected', icon: CameraOff },
      { key: 'captureEvidenceOnViolation', label: 'Capture Evidence', hint: 'Store captured evidence with violation records', icon: Image },
      { key: 'liveNotifications', label: 'Live Notifications', hint: 'Send real-time alerts when violations occur', icon: BellRing },
    ],
  },
];

const SECURITY_FIELDS = [
  { key: 'fullscreenRequired', label: 'Require Fullscreen', hint: 'Students must stay in fullscreen mode', icon: MaximizeIcon },
  { key: 'tabSwitchDetectionEnabled', label: 'Tab Switch Detection', hint: 'Detect when students leave the exam window', icon: SwitchIcon },
  { key: 'copyPasteAllowed', label: 'Allow Copy & Paste', hint: 'Allow clipboard operations during the exam', icon: ClipboardIcon },
  { key: 'pasteInAnswersAllowed', label: 'Paste in Answers', hint: 'Allow pasting content into answer fields', icon: ClipboardIcon },
];

const MEDIA_FIELDS = [
  { key: 'screenSharingRequired', label: 'Require Screen Share', hint: 'Students must share their screen during the exam', icon: Monitor },
  { key: 'screenMonitoring', label: 'Screen Monitoring', hint: 'Record and monitor the student\'s screen feed', icon: Monitor },
  { key: 'webcamRequired', label: 'Require Webcam', hint: 'Students must enable their webcam during the exam', icon: Camera },
  { key: 'webcamMonitoring', label: 'Webcam Monitoring', hint: 'Record and monitor the student\'s webcam feed', icon: Camera },
];

function MaximizeIcon({ className }) { return <svg className={className} fill="none" viewBox="0 0 24 24" stroke="currentColor"><path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M4 8V4m0 0h4M4 4l5 5m11-1V4m0 0h-4m4 0l-5 5M4 16v4m0 0h4m-4 0l5-5m11 5l-5-5m5 5v-4m0 4h-4" /></svg>; }
function SwitchIcon({ className }) { return <svg className={className} fill="none" viewBox="0 0 24 24" stroke="currentColor"><path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M8 7h12m0 0l-4-4m4 4l-4 4m0 6H4m0 0l4 4m-4-4l4-4" /></svg>; }
function ClipboardIcon({ className }) { return <svg className={className} fill="none" viewBox="0 0 24 24" stroke="currentColor"><path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M9 5H7a2 2 0 00-2 2v12a2 2 0 002 2h10a2 2 0 002-2V7a2 2 0 00-2-2h-2M9 5a2 2 0 002 2h2a2 2 0 002-2M9 5a2 2 0 012-2h2a2 2 0 012 2" /></svg>; }

const normalizePolicyPayload = (value) => {
  const normalized = {
    ...defaultPolicy,
    ...(value || {}),
    tabSwitchLimit: Math.max(1, Number(value?.tabSwitchLimit ?? defaultPolicy.tabSwitchLimit)),
    warningThreshold: Math.max(1, Number(value?.warningThreshold ?? defaultPolicy.warningThreshold)),
    maxViolationLimit: Math.max(1, Number(value?.maxViolationLimit ?? defaultPolicy.maxViolationLimit)),
    heartbeatTimeoutSeconds: Math.max(5, Number(value?.heartbeatTimeoutSeconds ?? defaultPolicy.heartbeatTimeoutSeconds)),
  };
  // Microphone capture / audio analysis and a mandatory camera require AI
  // proctoring, so force those off for non-AI exams. Webcam MONITORING is fully
  // supported without AI — frames are streamed to the instructor's live monitor
  // (never AI-analyzed) — so it stays configurable in non-AI mode.
  if (normalized.aiProctoring === false) {
    normalized.webcamRequired = false;
    normalized.microphoneRequired = false;
    normalized.audioMonitoring = false;
  }
  return normalized;
};

function ToggleField({ label, hint, checked, onChange, disabled }) {
  return (
    <label className="flex items-start justify-between gap-4 rounded-lg border border-gray-200 p-3.5 hover:bg-gray-50/50 transition cursor-pointer">
      <div className="min-w-0 flex-1">
        <div className="text-sm font-medium text-gray-900">{label}</div>
        {hint && <div className="mt-0.5 text-xs text-gray-500 leading-relaxed">{hint}</div>}
      </div>
      <button type="button" onClick={onChange} disabled={disabled}
        className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-all ${
          checked ? 'bg-indigo-600' : 'bg-gray-300'
        } ${disabled ? 'opacity-50 cursor-not-allowed' : ''}`}
      >
        <span className={`inline-block h-5 w-5 transform rounded-full bg-white shadow-sm transition ${
          checked ? 'translate-x-5' : 'translate-x-1'
        }`} />
      </button>
    </label>
  );
}

function ToggleCard({ icon, label, hint, checked, onChange, disabled, accent }) {
  const Icon = icon;
  const accentColor = accent || (checked ? 'emerald' : 'gray');
  const colorMap = {
    emerald: { bg: 'bg-emerald-50', icon: 'text-emerald-600', border: 'border-emerald-200', badge: 'bg-emerald-100 text-emerald-700' },
    blue: { bg: 'bg-blue-50', icon: 'text-blue-600', border: 'border-blue-200', badge: 'bg-blue-100 text-blue-700' },
    amber: { bg: 'bg-amber-50', icon: 'text-amber-600', border: 'border-amber-200', badge: 'bg-amber-100 text-amber-700' },
    indigo: { bg: 'bg-indigo-50', icon: 'text-indigo-600', border: 'border-indigo-200', badge: 'bg-indigo-100 text-indigo-700' },
    gray: { bg: 'bg-gray-50', icon: 'text-gray-400', border: 'border-gray-200', badge: 'bg-gray-100 text-gray-600' },
  };
  const cc = colorMap[accentColor] || colorMap.gray;
  return (
    <div className={`rounded-xl border transition-all ${checked ? `${cc.border} ${cc.bg}` : 'border-gray-200 bg-white'}`}>
      <div className="p-4">
        <div className="flex items-start justify-between gap-3">
          <div className="flex items-start gap-3 min-w-0 flex-1">
            <div className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-lg ${cc.bg}`}>
              <Icon className={`h-5 w-5 ${cc.icon}`} />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <span className={`text-sm font-semibold ${checked ? 'text-gray-900' : 'text-gray-600'}`}>{label}</span>
                <span className={`text-[10px] font-medium rounded px-1.5 py-0.5 ${checked ? cc.badge : 'bg-gray-100 text-gray-500'}`}>
                  {checked ? 'ON' : 'OFF'}
                </span>
              </div>
              {hint && <p className="mt-0.5 text-xs text-gray-500">{hint}</p>}
            </div>
          </div>
          <button type="button" onClick={onChange} disabled={disabled}
            className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-all ${
              checked ? 'bg-indigo-600' : 'bg-gray-300'
            } ${disabled ? 'opacity-50 cursor-not-allowed' : ''}`}
          >
            <span className={`inline-block h-5 w-5 transform rounded-full bg-white shadow-sm transition ${
              checked ? 'translate-x-5' : 'translate-x-1'
            }`} />
          </button>
        </div>
      </div>
    </div>
  );
}

function NumericField({ label, hint, value, min, onChange, disabled, icon: Icon }) {
  return (
    <div className="rounded-xl border border-gray-200 bg-white p-4">
      <div className="flex items-start gap-3">
        {Icon && (
          <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-gray-50">
            <Icon className="h-5 w-5 text-gray-400" />
          </div>
        )}
        <div className="flex-1 min-w-0">
          <label className="block text-sm font-semibold text-gray-900">{label}</label>
          {hint && <p className="mt-0.5 text-xs text-gray-500">{hint}</p>}
          <input type="number" min={min} value={value} disabled={disabled}
            onChange={(e) => onChange(e.target.value)}
            className="mt-2 w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500 outline-none disabled:bg-gray-100 disabled:cursor-not-allowed"
          />
        </div>
      </div>
    </div>
  );
}

function SectionCard({ icon, color, label, desc, children, defaultOpen }) {
  const Icon = icon;
  const [open, setOpen] = useState(defaultOpen !== false);
  const colorClasses = {
    emerald: { bg: 'bg-emerald-50', icon: 'text-emerald-600', border: 'border-emerald-200' },
    blue: { bg: 'bg-blue-50', icon: 'text-blue-600', border: 'border-blue-200' },
    indigo: { bg: 'bg-indigo-50', icon: 'text-indigo-600', border: 'border-indigo-200' },
    fuchsia: { bg: 'bg-fuchsia-50', icon: 'text-fuchsia-600', border: 'border-fuchsia-200' },
    amber: { bg: 'bg-amber-50', icon: 'text-amber-600', border: 'border-amber-200' },
    violet: { bg: 'bg-violet-50', icon: 'text-violet-600', border: 'border-violet-200' },
    sky: { bg: 'bg-sky-50', icon: 'text-sky-600', border: 'border-sky-200' },
    rose: { bg: 'bg-rose-50', icon: 'text-rose-600', border: 'border-rose-200' },
  };
  const cc = colorClasses[color] || colorClasses.blue;
  return (
    <div className="rounded-xl border border-gray-200 bg-white shadow-sm overflow-hidden">
      <button type="button" onClick={() => setOpen(!open)} className="w-full flex items-center justify-between px-5 py-4 hover:bg-gray-50/50 transition">
        <div className="flex items-center gap-3">
          <div className={`flex h-10 w-10 items-center justify-center rounded-lg ${cc.bg}`}>
            <Icon className={`h-5 w-5 ${cc.icon}`} />
          </div>
          <div className="text-left">
            <h3 className="text-sm font-semibold text-gray-900">{label}</h3>
            <p className="text-xs text-gray-500">{desc}</p>
          </div>
        </div>
        {open ? <ChevronUp className="h-4 w-4 text-gray-400" /> : <ChevronDown className="h-4 w-4 text-gray-400" />}
      </button>
      {open && <div className="px-5 pb-5 border-t border-gray-100 pt-4">{children}</div>}
    </div>
  );
}

export default function ExamSecuritySettingsPage() {
  const { assessmentId } = useParams();
  const queryClient = useQueryClient();
  const [form, setForm] = useState(defaultPolicy);
  const [, setActiveTab] = useState('ai');
  const [hasUnsavedChanges, setHasUnsavedChanges] = useState(false);
  const [lastSyncAt, setLastSyncAt] = useState(null);
  const [showResetConfirm, setShowResetConfirm] = useState(false);
  const syncKeyRef = useRef('');
  const hydratedFromServerRef = useRef(false);

  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ['assessment', assessmentId], queryFn: () => getAssessment(assessmentId), enabled: !!assessmentId,
  });

  const { data: policy, isLoading: loadingPolicy } = useQuery({
    queryKey: ['assessment-proctoring-policy', assessmentId], queryFn: () => getAssessmentProctoringPolicy(assessmentId),
    enabled: !!assessmentId, refetchInterval: 3000, refetchOnWindowFocus: true,
  });

  const { data: policyState, isLoading: loadingPolicyState } = useQuery({
    queryKey: ['assessment-proctoring-policy-state', assessmentId], queryFn: () => getAssessmentProctoringPolicyState(assessmentId),
    enabled: !!assessmentId, refetchInterval: 3000, refetchOnWindowFocus: true,
  });
  const isEditable = policyState?.editable !== false;
  const lockMessage = policyState?.message || 'Policy updates are currently locked.';

  const ensureEditable = () => { if (isEditable) return true; toast.error(lockMessage); return false; };

  // Hydrate the policy form from the server copy. Routed through an effect event
  // so the effect itself stays free of synchronous setState calls.
  const hydrateForm = useEffectEvent((serverPolicy, key) => {
    hydratedFromServerRef.current = true;
    syncKeyRef.current = key;
    setForm(serverPolicy);
    setHasUnsavedChanges(false);
    setLastSyncAt(new Date());
  });
  useEffect(() => {
    if (!policy) return;
    const normalized = normalizePolicyPayload(policy);
    const key = JSON.stringify(normalized);
    if (syncKeyRef.current !== key) {
      hydrateForm(normalized, key);
    }
  }, [policy]);

  const saveMutation = useMutation({
    mutationFn: (payload) => updateAssessmentProctoringPolicy(assessmentId, payload),
    onSuccess: (savedPolicy) => {
      const normalized = normalizePolicyPayload(savedPolicy);
      const key = JSON.stringify(normalized);
      syncKeyRef.current = key;
      hydratedFromServerRef.current = true;
      setForm(normalized); setHasUnsavedChanges(false); setLastSyncAt(new Date());
      queryClient.setQueryData(['assessment-proctoring-policy', assessmentId], savedPolicy);
      queryClient.invalidateQueries({ queryKey: ['assessment-proctoring-policy', assessmentId] });
      queryClient.invalidateQueries({ queryKey: ['assessment-proctoring-policy-state', assessmentId] });
      queryClient.invalidateQueries({ queryKey: ['assessment-proctoring-policy-preview', assessmentId] });
      toast.success('Policy saved and synced');
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to save exam security policy');
      if (err.response?.status === 409) {
        queryClient.invalidateQueries({ queryKey: ['assessment-proctoring-policy-state', assessmentId] });
        queryClient.invalidateQueries({ queryKey: ['assessment-proctoring-policy', assessmentId] });
      }
    },
  });

  const resetMutation = useMutation({
    mutationFn: () => resetAssessmentProctoringPolicy(assessmentId),
    onSuccess: (nextPolicy) => {
      const normalized = normalizePolicyPayload(nextPolicy);
      syncKeyRef.current = JSON.stringify(normalized);
      hydratedFromServerRef.current = true;
      setForm(normalized); setHasUnsavedChanges(false); setLastSyncAt(new Date());
      queryClient.invalidateQueries({ queryKey: ['assessment-proctoring-policy', assessmentId] });
      queryClient.invalidateQueries({ queryKey: ['assessment-proctoring-policy-state', assessmentId] });
      queryClient.invalidateQueries({ queryKey: ['assessment-proctoring-policy-preview', assessmentId] });
      toast.success('Policy reset to defaults');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to reset policy'),
  });

  const { data: preview, refetch: refetchPreview, isFetching: previewLoading } = useQuery({
    queryKey: ['assessment-proctoring-policy-preview', assessmentId],
    queryFn: () => previewAssessmentProctoringPolicy(assessmentId), enabled: false,
  });

  const previewSummary = useMemo(() => preview ? JSON.stringify(preview, null, 2) : null, [preview]);

  const updateField = (key, value) => { if (!ensureEditable()) return; setForm((prev) => ({ ...prev, [key]: value })); };

  const handleTabChange = (tab) => {
    setActiveTab(tab);
    if (tab === 'non-ai') {
      updateField('aiProctoring', false);
      updateField('webcamRequired', false);
      updateField('screenSharingRequired', false);
    } else {
      updateField('aiProctoring', true);
      updateField('webcamRequired', true);
      updateField('screenSharingRequired', true);
    }
  };

  // Flip the dirty flag from the autosave watcher. Routed through an effect event
  // so the effect itself stays free of synchronous setState calls.
  const markDirtyState = useEffectEvent((dirty) => {
    setHasUnsavedChanges(dirty);
  });
  useEffect(() => {
    if (!assessmentId || saveMutation.isPending || !isEditable) { markDirtyState(false); return; }
    const normalized = normalizePolicyPayload(form);
    const nextKey = JSON.stringify(normalized);
    if (hydratedFromServerRef.current) { hydratedFromServerRef.current = false; return; }
    if (nextKey === syncKeyRef.current) { markDirtyState(false); return; }
    markDirtyState(true);
    const timer = window.setTimeout(() => saveMutation.mutate(normalized), 700);
    return () => window.clearTimeout(timer);
  }, [assessmentId, form, isEditable, saveMutation]);

  const submit = (e) => { e.preventDefault(); if (!ensureEditable()) return; saveMutation.mutate(normalizePolicyPayload(form)); };

  const isAi = form?.aiProctoring !== false;

  const renderToggleField = (fieldKey, label, hint) => {
    const val = form[fieldKey];
    return <ToggleField key={fieldKey} label={label} hint={hint} checked={!!val} onChange={() => updateField(fieldKey, !val)} disabled={!isEditable} />;
  };

  const renderToggleCard = (field) => {
    const val = form[field.key];
    return <ToggleCard key={field.key} icon={field.icon} label={field.label} hint={field.hint} checked={!!val} onChange={() => updateField(field.key, !val)} disabled={!isEditable} />;
  };

  if (loadingAssessment || loadingPolicy || loadingPolicyState) {
    return <LoadingSpinner message="Loading exam security policy..." className="h-64" />;
  }

  return (
    <div className="space-y-5">
      <PageHeader
        title="Proctored Exam Setup"
        backTo="/instructor/assessments"
        backLabel="Back to Assessments"
        subtitle={
          <>
            Configure proctoring and security policies for{' '}
            <span className="font-medium text-gray-700">{assessment?.title || 'this assessment'}</span>
          </>
        }
        actions={
          <div className="flex flex-wrap items-center gap-2 text-xs">
            <span className={`inline-flex items-center rounded-full px-2.5 py-1 font-semibold ${isEditable ? 'bg-emerald-100 text-emerald-700' : 'bg-red-100 text-red-700'}`}>
              {isEditable ? 'Editable' : 'Locked'}
            </span>
            {lastSyncAt && <span className="text-gray-500 flex items-center gap-1"><Clock className="h-3 w-3" /> {lastSyncAt.toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit', timeZone: 'Asia/Kolkata' })}</span>}
            {hasUnsavedChanges && <span className="text-amber-600 flex items-center gap-1"><Sliders className="h-3 w-3 animate-pulse" /> Syncing...</span>}
          </div>
        }
      />

      {/* Mode Selection Tabs */}
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
        <button type="button" onClick={() => handleTabChange('ai')}
          className={`relative rounded-xl border-2 p-5 text-left transition-all ${
            isAi ? 'border-indigo-500 bg-indigo-50/50 shadow-md' : 'border-gray-200 bg-white hover:border-gray-300'
          }`}
        >
          <div className="flex items-start gap-4">
            <div className={`flex h-14 w-14 items-center justify-center rounded-xl ${isAi ? 'bg-indigo-100' : 'bg-gray-100'}`}>
              <Sparkles className={`h-7 w-7 ${isAi ? 'text-indigo-600' : 'text-gray-400'}`} />
            </div>
            <div className="flex-1">
              <div className="flex items-center gap-2">
                <h3 className={`text-base font-bold ${isAi ? 'text-indigo-900' : 'text-gray-700'}`}>AI-Proctored</h3>
                {isAi && (
                  <span className="rounded-full bg-indigo-100 px-2.5 py-0.5 text-[10px] font-semibold text-indigo-700">ACTIVE</span>
                )}
              </div>
              <p className="mt-1 text-sm text-gray-500">
                AI-powered proctoring with face detection, identity verification, object detection, audio monitoring, and real-time alerts.
              </p>
              <div className="mt-3 flex flex-wrap gap-1.5">
                {['Face Detection', 'Identity Check', 'Object Detection', 'Audio', 'Alerts'].map((tag) => (
                  <span key={tag} className={`rounded-full px-2 py-0.5 text-[10px] font-medium ${isAi ? 'bg-indigo-100 text-indigo-600' : 'bg-gray-100 text-gray-500'}`}>
                    {tag}
                  </span>
                ))}
              </div>
            </div>
            {isAi && <CheckCircle2 className="h-6 w-6 text-indigo-600 shrink-0" />}
          </div>
        </button>

        <button type="button" onClick={() => handleTabChange('non-ai')}
          className={`relative rounded-xl border-2 p-5 text-left transition-all ${
            !isAi ? 'border-emerald-500 bg-emerald-50/50 shadow-md' : 'border-gray-200 bg-white hover:border-gray-300'
          }`}
        >
          <div className="flex items-start gap-4">
            <div className={`flex h-14 w-14 items-center justify-center rounded-xl ${!isAi ? 'bg-emerald-100' : 'bg-gray-100'}`}>
              <Shield className={`h-7 w-7 ${!isAi ? 'text-emerald-600' : 'text-gray-400'}`} />
            </div>
            <div className="flex-1">
              <div className="flex items-center gap-2">
                <h3 className={`text-base font-bold ${!isAi ? 'text-emerald-900' : 'text-gray-700'}`}>Non-AI-Proctored</h3>
                {!isAi && (
                  <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-[10px] font-semibold text-emerald-700">ACTIVE</span>
                )}
              </div>
              <p className="mt-1 text-sm text-gray-500">
                Browser-based proctoring with webcam, screen sharing, fullscreen enforcement, and tab switch detection.
              </p>
              <div className="mt-3 flex flex-wrap gap-1.5">
                {['Screen Share', 'Fullscreen', 'Tab Detection'].map((tag) => (
                  <span key={tag} className={`rounded-full px-2 py-0.5 text-[10px] font-medium ${!isAi ? 'bg-emerald-100 text-emerald-600' : 'bg-gray-100 text-gray-500'}`}>
                    {tag}
                  </span>
                ))}
              </div>
            </div>
            {!isAi && <CheckCircle2 className="h-6 w-6 text-emerald-600 shrink-0" />}
          </div>
        </button>
      </div>

      <form onSubmit={submit}>
        <div className="grid grid-cols-1 xl:grid-cols-2 gap-5">
        {/* ── AI-PROCTORED SECTION ── */}
        {isAi && AI_FIELD_GROUPS.map((group) => (
          <SectionCard key={group.label} icon={group.icon} color={group.color} label={group.label} desc={group.desc}>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              {group.fields.map(renderToggleCard)}
            </div>
          </SectionCard>
        ))}

        {/* ── SECURITY CONTROLS (shared) ── */}
        <SectionCard icon={Lock} color="blue" label="Security Controls" desc="Browser-level exam security enforcement">
          <div className="space-y-4">
            <div>
              <h4 className="text-xs font-semibold text-gray-500 uppercase tracking-wide mb-3">Browser & Clipboard</h4>
              <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                {SECURITY_FIELDS.map((f) => renderToggleCard(f))}
              </div>
            </div>
            <div className="border-t border-gray-100 pt-3">
              <h4 className="text-xs font-semibold text-gray-500 uppercase tracking-wide mb-3">Media & Screen Sharing</h4>
              <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                {/* Webcam Monitoring is available in non-AI mode too (streamed to
                    the live monitor, never AI-analyzed). "Require Webcam" stays
                    AI-only. */}
                {MEDIA_FIELDS.filter((f) => isAi || f.key !== 'webcamRequired').map((f) => renderToggleCard(f))}
              </div>
            </div>
            <div className="border-t border-gray-100 pt-3">
              <h4 className="text-xs font-semibold text-gray-500 uppercase tracking-wide mb-3">Limits & Thresholds</h4>
              <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-3">
                <NumericField label="Tab Switch Limit" hint="Max allowed tab switches before action" value={form.tabSwitchLimit} min={1} onChange={(v) => updateField('tabSwitchLimit', v)} disabled={!isEditable} icon={SwitchIcon} />
              </div>
            </div>
          </div>
        </SectionCard>

        {/* ── SESSION & NETWORK ── */}
        <SectionCard icon={Wifi} color="indigo" label="Session & Network" desc="Connection and device session policies">
          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-3">
            {renderToggleField('singleDeviceLogin', 'Single Device Login', 'Allow only one active session per student')}
            {renderToggleField('disconnectAutoSubmit', 'Auto-Submit on Disconnect', 'Terminate and submit if offline beyond timeout')}
            <NumericField label="Heartbeat Timeout" hint="Seconds without heartbeat before considered disconnected" value={form.heartbeatTimeoutSeconds} min={5} onChange={(v) => updateField('heartbeatTimeoutSeconds', v)} disabled={!isEditable} icon={Clock} />
          </div>
        </SectionCard>

        {/* ── QUESTION FLOW ── */}
        <SectionCard icon={FileCode} color="fuchsia" label="Question Flow" desc="Question delivery and navigation rules">
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            {renderToggleField('questionRandomizationEnabled', 'Randomize Questions', 'Shuffle question order per student')}
            {renderToggleField('oneQuestionAtATimeMode', 'One Question at a Time', 'Restrict jumping across questions')}
            {renderToggleField('noBackNavigationEnabled', 'No Back Navigation', 'Prevent returning to previous questions')}
            {renderToggleField('hiddenTestCasesEnabled', 'Hidden Test Cases', 'Evaluate hidden test cases during submission')}
          </div>
        </SectionCard>

        {/* ── VIOLATION RULES ── */}
        <SectionCard icon={AlertTriangle} color="amber" label="Violation Rules" desc="Thresholds for warnings and auto-termination">
          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-3">
            <NumericField label="Warning Threshold" hint="Number of warnings before escalation" value={form.warningThreshold} min={1} onChange={(v) => updateField('warningThreshold', v)} disabled={!isEditable} icon={AlertTriangle} />
            <NumericField label="Max Violation Limit" hint="Auto-terminate after this many violations" value={form.maxViolationLimit} min={1} onChange={(v) => updateField('maxViolationLimit', v)} disabled={!isEditable} icon={Gavel} />
            {renderToggleField('autoTerminate', 'Auto-Terminate', 'Automatically terminate session on threshold breach')}
          </div>
        </SectionCard>

        {/* ── ACTIONS ── */}
        <div className="xl:col-span-2 rounded-xl border border-gray-200 bg-white p-5 shadow-sm">
          <h3 className="text-sm font-semibold text-gray-900 mb-4 flex items-center gap-2">
            <Sliders className="h-4 w-4 text-gray-400" /> Actions
          </h3>
          <div className="flex flex-wrap items-center gap-3">
            <button type="submit" disabled={!isEditable || saveMutation.isPending}
              className="inline-flex items-center gap-2 rounded-lg bg-indigo-600 px-5 py-2.5 text-sm font-medium text-white hover:bg-indigo-700 disabled:opacity-60 transition shadow-sm">
              {saveMutation.isPending ? <Loader2 className="h-4 w-4 animate-spin" /> : <Save className="h-4 w-4" />}
              {saveMutation.isPending ? 'Saving...' : 'Save Policy'}
            </button>
            <button type="button" disabled={!isEditable || resetMutation.isPending}
              onClick={() => { if (!ensureEditable()) return; setShowResetConfirm(true); }}
              className="inline-flex items-center gap-2 rounded-lg border border-gray-300 bg-white px-5 py-2.5 text-sm font-medium text-gray-700 hover:bg-gray-50 disabled:opacity-60 transition shadow-sm">
              <RotateCcw className="h-4 w-4" /> Reset to Default
            </button>
            <button type="button" onClick={() => refetchPreview()} disabled={previewLoading}
              className="inline-flex items-center gap-2 rounded-lg border border-indigo-300 bg-indigo-50 px-5 py-2.5 text-sm font-medium text-indigo-700 hover:bg-indigo-100 disabled:opacity-60 transition">
              {previewLoading ? <Loader2 className="h-4 w-4 animate-spin" /> : <Eye className="h-4 w-4" />}
              Preview Summary
            </button>
          </div>
          {previewSummary && (
            <pre className="mt-4 max-h-80 overflow-auto rounded-lg bg-gray-900 p-4 text-xs text-green-200 font-mono">{previewSummary}</pre>
          )}
        </div>
        </div>
      </form>

      <ConfirmDialog
        isOpen={showResetConfirm} onClose={() => setShowResetConfirm(false)}
        onConfirm={async () => { setShowResetConfirm(false); resetMutation.mutate(); }}
        title="Reset Policy" message="Are you sure you want to reset the proctoring policy to default values? This will discard all current settings."
        confirmLabel="Reset" variant="danger"
      />
    </div>
  );
}
