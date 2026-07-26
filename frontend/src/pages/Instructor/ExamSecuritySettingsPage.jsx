import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, Shield, Bot, AlertTriangle, Save, RotateCcw, Eye, Camera, Monitor, Wifi, Mic, Lock, Globe, FileCode, HelpCircle, ChevronDown, ChevronUp, Clock, Sliders, Loader2 } from 'lucide-react';
import toast from 'react-hot-toast';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import { getAssessment, getAssessmentProctoringPolicy, getAssessmentProctoringPolicyState, previewAssessmentProctoringPolicy, resetAssessmentProctoringPolicy, updateAssessmentProctoringPolicy } from '../../features/assessment/assessmentService';

const defaultPolicy = {
  aiProctoring: true,
  tabSwitchDetectionEnabled: true, multiTabDetectionEnabled: true, tabSwitchLimit: 3,
  copyPasteAllowed: false, pasteInAnswersAllowed: false,
  fullscreenRequired: true, clipboardMonitoring: true, rightClickDisabled: true,
  keyboardBlockingEnabled: true, textSelectionDisabled: true,
  webcamMonitoring: true, screenMonitoring: true,
  faceDetectionEnabled: true, multipleFaceDetection: true, audioMonitoring: true,
  warningThreshold: 3, autoTerminate: true, maxViolationLimit: 5,
  heartbeatTimeoutSeconds: 30, disconnectAutoSubmit: true, singleDeviceLogin: true,
  questionRandomizationEnabled: true, oneQuestionAtATimeMode: false,
  noBackNavigationEnabled: false, hiddenTestCasesEnabled: true,
};

const POLICY_SECTIONS = [
  {
    key: 'ai', icon: Bot, color: 'emerald', label: 'AI Proctoring', desc: 'AI-powered monitoring and violation detection',
    fields: ['aiProctoring', 'faceDetectionEnabled', 'multipleFaceDetection', 'audioMonitoring', 'webcamMonitoring', 'screenMonitoring'],
  },
  {
    key: 'security', icon: Lock, color: 'blue', label: 'Security Controls', desc: 'Browser-level exam security enforcement',
    fields: ['fullscreenRequired', 'tabSwitchDetectionEnabled', 'multiTabDetectionEnabled', 'tabSwitchLimit', 'copyPasteAllowed', 'pasteInAnswersAllowed', 'clipboardMonitoring', 'rightClickDisabled', 'keyboardBlockingEnabled', 'textSelectionDisabled'],
  },
  {
    key: 'session', icon: Wifi, color: 'indigo', label: 'Session & Network', desc: 'Connection and device session policies',
    fields: ['singleDeviceLogin', 'disconnectAutoSubmit', 'heartbeatTimeoutSeconds'],
  },
  {
    key: 'questions', icon: FileCode, color: 'fuchsia', label: 'Question Flow', desc: 'Question delivery and navigation rules',
    fields: ['questionRandomizationEnabled', 'oneQuestionAtATimeMode', 'noBackNavigationEnabled', 'hiddenTestCasesEnabled'],
  },
  {
    key: 'violations', icon: AlertTriangle, color: 'amber', label: 'Violation Rules', desc: 'Thresholds for warnings and auto-termination',
    fields: ['warningThreshold', 'maxViolationLimit', 'autoTerminate'],
  },
];

const FIELD_LABELS = {
  aiProctoring: { label: 'Enable AI Proctoring', hint: 'Master switch for AI frame, face, and audio monitoring' },
  faceDetectionEnabled: { label: 'Face Detection', hint: 'Detect face presence and identity consistency' },
  multipleFaceDetection: { label: 'Multiple Face Detection', hint: 'Flag extra persons in camera feed' },
  audioMonitoring: { label: 'Audio Monitoring', hint: 'Detect suspicious noise or multiple voices' },
  webcamMonitoring: { label: 'Webcam Monitoring', hint: 'Enable live webcam feed viewing for instructors' },
  screenMonitoring: { label: 'Screen Monitoring', hint: 'Enable live screen sharing feed for instructors' },
  fullscreenRequired: { label: 'Require Fullscreen', hint: 'Students must stay in fullscreen mode during assessment' },
  tabSwitchDetectionEnabled: { label: 'Tab Switch Detection', hint: 'Detect when students leave the exam window' },
  multiTabDetectionEnabled: { label: 'Multi-Tab Detection', hint: 'Detect duplicate exam tabs or windows' },
  tabSwitchLimit: { label: 'Tab Switch Limit', hint: 'Max allowed tab switches before action' },
  copyPasteAllowed: { label: 'Allow Copy & Paste', hint: 'Allow copy, cut, and paste operations during exam' },
  pasteInAnswersAllowed: { label: 'Paste in Answers', hint: 'Allow pasting content into answer fields' },
  clipboardMonitoring: { label: 'Clipboard Monitoring', hint: 'Track clipboard-related exam events' },
  rightClickDisabled: { label: 'Disable Right Click', hint: 'Block context menu interactions during exam' },
  keyboardBlockingEnabled: { label: 'Block Keyboard Shortcuts', hint: 'Block restricted key combinations' },
  textSelectionDisabled: { label: 'Disable Text Selection', hint: 'Prevent selecting question text' },
  singleDeviceLogin: { label: 'Single Device Login', hint: 'Allow only one active session per student' },
  disconnectAutoSubmit: { label: 'Auto-Submit on Disconnect', hint: 'Terminate and submit if offline beyond timeout' },
  heartbeatTimeoutSeconds: { label: 'Heartbeat Timeout', hint: 'Seconds without heartbeat before considered disconnected' },
  questionRandomizationEnabled: { label: 'Randomize Questions', hint: 'Shuffle question order per student' },
  oneQuestionAtATimeMode: { label: 'One Question at a Time', hint: 'Restrict jumping across questions' },
  noBackNavigationEnabled: { label: 'No Back Navigation', hint: 'Prevent returning to previous questions' },
  hiddenTestCasesEnabled: { label: 'Hidden Test Cases', hint: 'Evaluate hidden test cases during submission' },
  warningThreshold: { label: 'Warning Threshold', hint: 'Number of warnings before escalation' },
  maxViolationLimit: { label: 'Max Violation Limit', hint: 'Auto-terminate after this many violations' },
  autoTerminate: { label: 'Auto-Terminate', hint: 'Automatically terminate session on threshold breach' },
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
          checked ? 'bg-blue-600' : 'bg-gray-300'
        } ${disabled ? 'opacity-50 cursor-not-allowed' : ''}`}
      >
        <span className={`inline-block h-5 w-5 transform rounded-full bg-white shadow-sm transition ${
          checked ? 'translate-x-5' : 'translate-x-1'
        }`} />
      </button>
    </label>
  );
}

function NumericField({ label, hint, value, min, onChange, disabled }) {
  return (
    <div className="rounded-lg border border-gray-200 p-3.5">
      <label className="mb-1 block text-sm font-medium text-gray-700">{label}</label>
      {hint && <p className="mb-2 text-xs text-gray-500">{hint}</p>}
      <input type="number" min={min} value={value} disabled={disabled}
        onChange={(e) => onChange(e.target.value)}
        className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-blue-500 focus:ring-2 focus:ring-blue-500 outline-none disabled:bg-gray-100 disabled:cursor-not-allowed"
      />
    </div>
  );
}

function SectionCard({ icon: Icon, color, label, desc, children, defaultOpen }) {
  const [open, setOpen] = useState(defaultOpen !== false);
  const colorClasses = {
    emerald: { bg: 'bg-emerald-50', icon: 'text-emerald-600', border: 'border-emerald-200' },
    blue: { bg: 'bg-blue-50', icon: 'text-blue-600', border: 'border-blue-200' },
    indigo: { bg: 'bg-indigo-50', icon: 'text-indigo-600', border: 'border-indigo-200' },
    fuchsia: { bg: 'bg-fuchsia-50', icon: 'text-fuchsia-600', border: 'border-fuchsia-200' },
    amber: { bg: 'bg-amber-50', icon: 'text-amber-600', border: 'border-amber-200' },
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
      {open && <div className="px-5 pb-5 space-y-3 border-t border-gray-100 pt-4">{children}</div>}
    </div>
  );
}

export default function ExamSecuritySettingsPage() {
  const { assessmentId } = useParams();
  const queryClient = useQueryClient();
  const [form, setForm] = useState(defaultPolicy);
  const [hasUnsavedChanges, setHasUnsavedChanges] = useState(false);
  const [lastSyncAt, setLastSyncAt] = useState(null);
  const [showResetConfirm, setShowResetConfirm] = useState(false);
  const syncKeyRef = useRef('');
  const hydratedFromServerRef = useRef(false);

  const normalizePolicyPayload = (value) => ({
    ...defaultPolicy, ...(value || {}),
    tabSwitchLimit: Math.max(1, Number(value?.tabSwitchLimit ?? defaultPolicy.tabSwitchLimit)),
    warningThreshold: Math.max(1, Number(value?.warningThreshold ?? defaultPolicy.warningThreshold)),
    maxViolationLimit: Math.max(1, Number(value?.maxViolationLimit ?? defaultPolicy.maxViolationLimit)),
    heartbeatTimeoutSeconds: Math.max(5, Number(value?.heartbeatTimeoutSeconds ?? defaultPolicy.heartbeatTimeoutSeconds)),
  });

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

  useEffect(() => {
    if (!policy) return;
    const normalized = normalizePolicyPayload(policy);
    const key = JSON.stringify(normalized);
    if (syncKeyRef.current !== key) {
      hydratedFromServerRef.current = true;
      syncKeyRef.current = key;
      setForm(normalized);
      setHasUnsavedChanges(false);
      setLastSyncAt(new Date());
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

  useEffect(() => {
    if (!assessmentId || saveMutation.isPending || !isEditable) { setHasUnsavedChanges(false); return; }
    const normalized = normalizePolicyPayload(form);
    const nextKey = JSON.stringify(normalized);
    if (hydratedFromServerRef.current) { hydratedFromServerRef.current = false; return; }
    if (nextKey === syncKeyRef.current) { setHasUnsavedChanges(false); return; }
    setHasUnsavedChanges(true);
    const timer = window.setTimeout(() => saveMutation.mutate(normalized), 700);
    return () => window.clearTimeout(timer);
  }, [assessmentId, form, isEditable, saveMutation]);

  const submit = (e) => { e.preventDefault(); if (!ensureEditable()) return; saveMutation.mutate(normalizePolicyPayload(form)); };

  const renderField = (fieldKey) => {
    const meta = FIELD_LABELS[fieldKey];
    if (!meta) return null;
    const val = form[fieldKey];
    if (fieldKey === 'tabSwitchLimit' || fieldKey === 'heartbeatTimeoutSeconds' || fieldKey === 'warningThreshold' || fieldKey === 'maxViolationLimit') {
      return <NumericField key={fieldKey} label={meta.label} hint={meta.hint} value={val} min={fieldKey === 'heartbeatTimeoutSeconds' ? 5 : 1} onChange={(v) => updateField(fieldKey, v)} disabled={!isEditable} />;
    }
    return <ToggleField key={fieldKey} label={meta.label} hint={meta.hint} checked={!!val} onChange={() => updateField(fieldKey, !val)} disabled={!isEditable} />;
  };

  if (loadingAssessment || loadingPolicy || loadingPolicyState) {
    return <LoadingSpinner message="Loading exam security policy..." className="h-64" />;
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div>
          <Link to="/instructor/assessments" className="inline-flex items-center text-sm text-gray-500 hover:text-gray-900 mb-2">
            <ArrowLeft className="mr-1 h-4 w-4" /> Back to Assessments
          </Link>
          <h1 className="text-2xl font-bold text-gray-900">Exam Security Settings</h1>
          <p className="mt-1 text-sm text-gray-500">
            Configure proctoring and security policies for <span className="font-medium text-gray-700">{assessment?.title || 'this assessment'}</span>
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2 text-xs">
          <span className={`inline-flex items-center rounded-full px-2.5 py-1 font-semibold ${isEditable ? 'bg-emerald-100 text-emerald-700' : 'bg-red-100 text-red-700'}`}>
            {isEditable ? 'Editable' : 'Locked'}
          </span>
          {lastSyncAt && <span className="text-gray-500 flex items-center gap-1"><Clock className="h-3 w-3" /> {lastSyncAt.toLocaleTimeString()}</span>}
          {hasUnsavedChanges && <span className="text-amber-600 flex items-center gap-1"><Sliders className="h-3 w-3 animate-pulse" /> Syncing...</span>}
        </div>
      </div>

      <form onSubmit={submit} className="space-y-4">
        {POLICY_SECTIONS.map((section) => (
          <SectionCard key={section.key} icon={section.icon} color={section.color} label={section.label} desc={section.desc}>
            <div className={section.fields.length > 3 && ['warningThreshold', 'maxViolationLimit', 'tabSwitchLimit', 'heartbeatTimeoutSeconds'].some(f => section.fields.includes(f))
              ? 'grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-3' : 'space-y-3'}>
              {section.fields.map(renderField)}
            </div>
          </SectionCard>
        ))}

        <div className="rounded-xl border border-gray-200 bg-white p-5 shadow-sm">
          <h3 className="text-sm font-semibold text-gray-900 mb-4 flex items-center gap-2">
            <Sliders className="h-4 w-4 text-gray-400" /> Actions
          </h3>
          <div className="flex flex-wrap items-center gap-3">
            <button type="submit" disabled={!isEditable || saveMutation.isPending}
              className="inline-flex items-center gap-2 rounded-lg bg-blue-600 px-5 py-2.5 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-60 transition shadow-sm">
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
