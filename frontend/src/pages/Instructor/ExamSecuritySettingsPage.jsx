import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  ArrowLeft,
  Shield,
  Bot,
  AlertTriangle,
  Save,
  RotateCcw,
  Eye,
} from 'lucide-react';
import toast from 'react-hot-toast';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import {
  getAssessment,
  getAssessmentProctoringPolicy,
  getAssessmentProctoringPolicyState,
  previewAssessmentProctoringPolicy,
  resetAssessmentProctoringPolicy,
  updateAssessmentProctoringPolicy,
} from '../../features/assessment/assessmentService';

const defaultPolicy = {
  aiProctoring: true,
  tabSwitchDetectionEnabled: true,
  multiTabDetectionEnabled: true,
  tabSwitchLimit: 3,
  copyPasteAllowed: false,
  pasteInAnswersAllowed: false,
  fullscreenRequired: true,
  clipboardMonitoring: true,
  rightClickDisabled: true,
  keyboardBlockingEnabled: true,
  textSelectionDisabled: true,
  faceDetectionEnabled: true,
  multipleFaceDetection: true,
  audioMonitoring: true,
  warningThreshold: 3,
  autoTerminate: true,
  maxViolationLimit: 5,
  heartbeatTimeoutSeconds: 30,
  disconnectAutoSubmit: true,
  singleDeviceLogin: true,
  questionRandomizationEnabled: true,
  oneQuestionAtATimeMode: false,
  noBackNavigationEnabled: false,
  hiddenTestCasesEnabled: true,
};

function ToggleField({ label, hint, checked, onChange, disabled = false }) {
  return (
    <label className="flex items-start justify-between gap-4 rounded-lg border border-gray-200 p-3">
      <div>
        <div className="text-sm font-medium text-gray-900">{label}</div>
        {hint && <div className="mt-0.5 text-xs text-gray-500">{hint}</div>}
      </div>
      <button
        type="button"
        onClick={onChange}
        disabled={disabled}
        className={`relative inline-flex h-6 w-11 items-center rounded-full transition ${
          checked ? 'bg-blue-600' : 'bg-gray-300'
        }`}
      >
        <span
          className={`inline-block h-5 w-5 transform rounded-full bg-white transition ${
            checked ? 'translate-x-5' : 'translate-x-1'
          }`}
        />
      </button>
    </label>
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
    ...defaultPolicy,
    ...(value || {}),
    tabSwitchLimit: Math.max(1, Number(value?.tabSwitchLimit ?? defaultPolicy.tabSwitchLimit)),
    warningThreshold: Math.max(1, Number(value?.warningThreshold ?? defaultPolicy.warningThreshold)),
    maxViolationLimit: Math.max(1, Number(value?.maxViolationLimit ?? defaultPolicy.maxViolationLimit)),
    heartbeatTimeoutSeconds: Math.max(5, Number(value?.heartbeatTimeoutSeconds ?? defaultPolicy.heartbeatTimeoutSeconds)),
  });

  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
    enabled: !!assessmentId,
  });

  const { data: policy, isLoading: loadingPolicy } = useQuery({
    queryKey: ['assessment-proctoring-policy', assessmentId],
    queryFn: () => getAssessmentProctoringPolicy(assessmentId),
    enabled: !!assessmentId,
    refetchInterval: 3000,
    refetchOnWindowFocus: true,
  });

  const { data: policyState, isLoading: loadingPolicyState } = useQuery({
    queryKey: ['assessment-proctoring-policy-state', assessmentId],
    queryFn: () => getAssessmentProctoringPolicyState(assessmentId),
    enabled: !!assessmentId,
    refetchInterval: 3000,
    refetchOnWindowFocus: true,
  });
  const isEditable = policyState?.editable !== false;
  const lockMessage = policyState?.message || 'Policy updates are currently locked.';

  const ensureEditable = () => {
    if (isEditable) return true;
    toast.error(lockMessage);
    return false;
  };

  /* eslint-disable react-hooks/set-state-in-effect */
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
  /* eslint-enable react-hooks/set-state-in-effect */

  const saveMutation = useMutation({
    mutationFn: (payload) => updateAssessmentProctoringPolicy(assessmentId, payload),
    onSuccess: (savedPolicy) => {
      const normalized = normalizePolicyPayload(savedPolicy);
      const key = JSON.stringify(normalized);
      syncKeyRef.current = key;
      hydratedFromServerRef.current = true;
      setForm(normalized);
      setHasUnsavedChanges(false);
      setLastSyncAt(new Date());

      queryClient.setQueryData(['assessment-proctoring-policy', assessmentId], savedPolicy);
      queryClient.invalidateQueries({ queryKey: ['assessment-proctoring-policy', assessmentId] });
      queryClient.invalidateQueries({ queryKey: ['assessment-proctoring-policy-state', assessmentId] });
      queryClient.invalidateQueries({ queryKey: ['assessment-proctoring-policy-preview', assessmentId] });
      toast.success('Policy saved and synced');
    },
    onError: (err) => {
      const message = err.response?.data?.message || 'Failed to save exam security policy';
      toast.error(message);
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
      setForm(normalized);
      setHasUnsavedChanges(false);
      setLastSyncAt(new Date());
      queryClient.invalidateQueries({ queryKey: ['assessment-proctoring-policy', assessmentId] });
      queryClient.invalidateQueries({ queryKey: ['assessment-proctoring-policy-state', assessmentId] });
      queryClient.invalidateQueries({ queryKey: ['assessment-proctoring-policy-preview', assessmentId] });
      toast.success('Policy reset to defaults');
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to reset policy');
    },
  });

  const { data: preview, refetch: refetchPreview, isFetching: previewLoading } = useQuery({
    queryKey: ['assessment-proctoring-policy-preview', assessmentId],
    queryFn: () => previewAssessmentProctoringPolicy(assessmentId),
    enabled: false,
  });

  const previewSummary = useMemo(() => {
    if (!preview) return null;
    return JSON.stringify(preview, null, 2);
  }, [preview]);

  const updateField = (key, value) => {
    if (!ensureEditable()) {
      return;
    }
    setForm((prev) => ({ ...prev, [key]: value }));
  };

  /* eslint-disable react-hooks/set-state-in-effect */
  useEffect(() => {
    if (!assessmentId || saveMutation.isPending || !isEditable) {
      setHasUnsavedChanges(false);
      return;
    }

    const normalized = normalizePolicyPayload(form);
    const nextKey = JSON.stringify(normalized);

    if (hydratedFromServerRef.current) {
      hydratedFromServerRef.current = false;
      return;
    }

    if (nextKey === syncKeyRef.current) {
      setHasUnsavedChanges(false);
      return;
    }

    setHasUnsavedChanges(true);
    const timer = window.setTimeout(() => {
      saveMutation.mutate(normalized);
    }, 700);

    return () => window.clearTimeout(timer);
  }, [assessmentId, form, isEditable, saveMutation]);
  /* eslint-enable react-hooks/set-state-in-effect */

  const submit = (e) => {
    e.preventDefault();
    if (!ensureEditable()) {
      return;
    }
    saveMutation.mutate(normalizePolicyPayload(form));
  };

  if (loadingAssessment || loadingPolicy || loadingPolicyState) {
    return <LoadingSpinner message="Loading exam security policy..." className="h-64" />;
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div>
        <Link
          to="/instructor/assessments"
          className="inline-flex items-center text-sm text-gray-500 hover:text-gray-900"
        >
          <ArrowLeft className="mr-1 h-4 w-4" /> Back to Assessments
        </Link>
        <h1 className="mt-3 text-2xl font-bold text-gray-900">Exam Security Settings</h1>
        <p className="mt-1 text-sm text-gray-500">
          Configure policy-driven proctoring controls for {assessment?.title || 'this assessment'}.
        </p>
        <div className="mt-3 flex flex-wrap items-center gap-3 text-xs">
          <span
            className={`inline-flex items-center rounded-full px-2.5 py-1 font-semibold ${
              isEditable ? 'bg-emerald-100 text-emerald-700' : 'bg-red-100 text-red-700'
            }`}
          >
            {isEditable ? 'Editable' : 'Locked'}
          </span>
          <span className="text-gray-600">{lockMessage}</span>
          {lastSyncAt && <span className="text-gray-500">Last synced: {lastSyncAt.toLocaleTimeString()}</span>}
          {hasUnsavedChanges && <span className="text-amber-600">Syncing changes...</span>}
        </div>
      </div>

      <form onSubmit={submit} className="space-y-6">
        <section className="rounded-xl border border-gray-200 bg-white p-5 shadow-sm">
          <h2 className="mb-4 flex items-center gap-2 text-base font-semibold text-gray-900">
            <Shield className="h-4 w-4 text-blue-600" /> Security Controls
          </h2>
          <div className="space-y-3">
            <ToggleField
              label="Fullscreen required"
              hint="Students must stay in fullscreen during assessment"
              checked={!!form.fullscreenRequired}
              onChange={() => updateField('fullscreenRequired', !form.fullscreenRequired)}
              disabled={!isEditable}
            />
            <ToggleField
              label="Tab switching detection"
              hint="Detect tab/window focus exits"
              checked={!!form.tabSwitchDetectionEnabled}
              onChange={() => updateField('tabSwitchDetectionEnabled', !form.tabSwitchDetectionEnabled)}
              disabled={!isEditable}
            />
            <ToggleField
              label="Multi-tab detection"
              hint="Detect duplicate exam tabs/windows"
              checked={!!form.multiTabDetectionEnabled}
              onChange={() => updateField('multiTabDetectionEnabled', !form.multiTabDetectionEnabled)}
              disabled={!isEditable}
            />
            <div className="rounded-lg border border-gray-200 p-3">
              <label className="mb-1 block text-sm font-medium text-gray-700">Tab switching limit</label>
              <input
                type="number"
                min="1"
                value={form.tabSwitchLimit}
                disabled={!isEditable}
                onChange={(e) => updateField('tabSwitchLimit', e.target.value)}
                className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-blue-500 focus:ring-2 focus:ring-blue-500"
              />
            </div>
            <ToggleField
              label="Copy / paste allowed"
              hint="Allow copy, cut, and paste operations"
              checked={!!form.copyPasteAllowed}
              onChange={() => updateField('copyPasteAllowed', !form.copyPasteAllowed)}
              disabled={!isEditable}
            />
            <ToggleField
              label="Paste allowed in answers"
              hint="Allow paste in code/input fields"
              checked={!!form.pasteInAnswersAllowed}
              onChange={() => updateField('pasteInAnswersAllowed', !form.pasteInAnswersAllowed)}
              disabled={!isEditable}
            />
            <ToggleField
              label="Clipboard monitoring"
              hint="Track clipboard-related exam events"
              checked={!!form.clipboardMonitoring}
              onChange={() => updateField('clipboardMonitoring', !form.clipboardMonitoring)}
              disabled={!isEditable}
            />
            <ToggleField
              label="Disable right click"
              hint="Block context menu interactions"
              checked={!!form.rightClickDisabled}
              onChange={() => updateField('rightClickDisabled', !form.rightClickDisabled)}
              disabled={!isEditable}
            />
            <ToggleField
              label="Keyboard shortcut blocking"
              hint="Block restricted key combinations"
              checked={!!form.keyboardBlockingEnabled}
              onChange={() => updateField('keyboardBlockingEnabled', !form.keyboardBlockingEnabled)}
              disabled={!isEditable}
            />
            <ToggleField
              label="Disable question text selection"
              hint="Prevent selecting question text"
              checked={!!form.textSelectionDisabled}
              onChange={() => updateField('textSelectionDisabled', !form.textSelectionDisabled)}
              disabled={!isEditable}
            />
          </div>
        </section>

        <section className="rounded-xl border border-gray-200 bg-white p-5 shadow-sm">
          <h2 className="mb-4 flex items-center gap-2 text-base font-semibold text-gray-900">
            <Shield className="h-4 w-4 text-indigo-600" /> Session & Network Controls
          </h2>
          <div className="space-y-3">
            <ToggleField
              label="Single device login"
              hint="Allow only one active session per student"
              checked={!!form.singleDeviceLogin}
              onChange={() => updateField('singleDeviceLogin', !form.singleDeviceLogin)}
              disabled={!isEditable}
            />
            <ToggleField
              label="Disconnect auto submit"
              hint="Terminate/submit if offline beyond timeout"
              checked={!!form.disconnectAutoSubmit}
              onChange={() => updateField('disconnectAutoSubmit', !form.disconnectAutoSubmit)}
              disabled={!isEditable}
            />
            <div className="rounded-lg border border-gray-200 p-3">
              <label className="mb-1 block text-sm font-medium text-gray-700">Heartbeat timeout (seconds)</label>
              <input
                type="number"
                min="5"
                value={form.heartbeatTimeoutSeconds}
                disabled={!isEditable}
                onChange={(e) => updateField('heartbeatTimeoutSeconds', e.target.value)}
                className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-blue-500 focus:ring-2 focus:ring-blue-500"
              />
            </div>
          </div>
        </section>

        <section className="rounded-xl border border-gray-200 bg-white p-5 shadow-sm">
          <h2 className="mb-4 flex items-center gap-2 text-base font-semibold text-gray-900">
            <Shield className="h-4 w-4 text-fuchsia-600" /> Question & Coding Flow
          </h2>
          <div className="space-y-3">
            <ToggleField
              label="Question randomization"
              hint="Shuffle question order per student"
              checked={!!form.questionRandomizationEnabled}
              onChange={() => updateField('questionRandomizationEnabled', !form.questionRandomizationEnabled)}
              disabled={!isEditable}
            />
            <ToggleField
              label="One question at a time"
              hint="Restrict jumping across questions"
              checked={!!form.oneQuestionAtATimeMode}
              onChange={() => updateField('oneQuestionAtATimeMode', !form.oneQuestionAtATimeMode)}
              disabled={!isEditable}
            />
            <ToggleField
              label="No back navigation"
              hint="Prevent returning to previous questions"
              checked={!!form.noBackNavigationEnabled}
              onChange={() => updateField('noBackNavigationEnabled', !form.noBackNavigationEnabled)}
              disabled={!isEditable}
            />
            <ToggleField
              label="Hidden test cases enabled"
              hint="Evaluate hidden tests during submission"
              checked={!!form.hiddenTestCasesEnabled}
              onChange={() => updateField('hiddenTestCasesEnabled', !form.hiddenTestCasesEnabled)}
              disabled={!isEditable}
            />
          </div>
        </section>

        <section className="rounded-xl border border-gray-200 bg-white p-5 shadow-sm">
          <h2 className="mb-4 flex items-center gap-2 text-base font-semibold text-gray-900">
            <Bot className="h-4 w-4 text-emerald-600" /> AI Monitoring Controls
          </h2>
          <div className="space-y-3">
            <ToggleField
              label="Enable AI proctoring"
              hint="Master switch for AI frame and audio monitoring"
              checked={!!form.aiProctoring}
              onChange={() => updateField('aiProctoring', !form.aiProctoring)}
              disabled={!isEditable}
            />
            <ToggleField
              label="Face detection"
              hint="Detect face presence and identity consistency"
              checked={!!form.faceDetectionEnabled}
              onChange={() => updateField('faceDetectionEnabled', !form.faceDetectionEnabled)}
              disabled={!isEditable}
            />
            <ToggleField
              label="Multiple face detection"
              hint="Flag extra persons in camera feed"
              checked={!!form.multipleFaceDetection}
              onChange={() => updateField('multipleFaceDetection', !form.multipleFaceDetection)}
              disabled={!isEditable}
            />
            <ToggleField
              label="Audio monitoring"
              hint="Detect suspicious noise or multiple voices"
              checked={!!form.audioMonitoring}
              onChange={() => updateField('audioMonitoring', !form.audioMonitoring)}
              disabled={!isEditable}
            />
          </div>
        </section>

        <section className="rounded-xl border border-gray-200 bg-white p-5 shadow-sm">
          <h2 className="mb-4 flex items-center gap-2 text-base font-semibold text-gray-900">
            <AlertTriangle className="h-4 w-4 text-amber-600" /> Violation Rules
          </h2>
          <div className="grid grid-cols-1 gap-3 md:grid-cols-3">
            <div className="rounded-lg border border-gray-200 p-3">
              <label className="mb-1 block text-sm font-medium text-gray-700">Warning threshold</label>
              <input
                type="number"
                min="1"
                value={form.warningThreshold}
                disabled={!isEditable}
                onChange={(e) => updateField('warningThreshold', e.target.value)}
                className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-blue-500 focus:ring-2 focus:ring-blue-500"
              />
            </div>
            <div className="rounded-lg border border-gray-200 p-3">
              <label className="mb-1 block text-sm font-medium text-gray-700">Max violation limit</label>
              <input
                type="number"
                min="1"
                value={form.maxViolationLimit}
                disabled={!isEditable}
                onChange={(e) => updateField('maxViolationLimit', e.target.value)}
                className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-blue-500 focus:ring-2 focus:ring-blue-500"
              />
            </div>
            <div className="rounded-lg border border-gray-200 p-3">
              <ToggleField
                label="Auto terminate"
                hint="Terminate session on threshold breach"
                checked={!!form.autoTerminate}
                onChange={() => updateField('autoTerminate', !form.autoTerminate)}
                disabled={!isEditable}
              />
            </div>
          </div>
        </section>

        <section className="rounded-xl border border-gray-200 bg-white p-5 shadow-sm">
          <h2 className="mb-4 text-base font-semibold text-gray-900">Actions</h2>
          <div className="flex flex-wrap items-center gap-3">
            <button
              type="submit"
              disabled={!isEditable || saveMutation.isPending}
              className="inline-flex items-center gap-2 rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-60"
            >
              <Save className="h-4 w-4" /> {saveMutation.isPending ? 'Saving...' : 'Save Policy'}
            </button>
            <button
              type="button"
              disabled={!isEditable || resetMutation.isPending}
              onClick={() => {
                if (!ensureEditable()) return;
                setShowResetConfirm(true);
              }}
              className="inline-flex items-center gap-2 rounded-lg border border-gray-300 bg-white px-4 py-2 text-sm font-medium text-gray-700 hover:bg-gray-50 disabled:opacity-60"
            >
              <RotateCcw className="h-4 w-4" /> Reset to Default
            </button>
            <button
              type="button"
              onClick={() => refetchPreview()}
              disabled={previewLoading}
              className="inline-flex items-center gap-2 rounded-lg border border-indigo-300 bg-indigo-50 px-4 py-2 text-sm font-medium text-indigo-700 hover:bg-indigo-100 disabled:opacity-60"
            >
              <Eye className="h-4 w-4" /> Preview Policy Summary
            </button>
          </div>
          {previewSummary && (
            <pre className="mt-4 max-h-80 overflow-auto rounded-lg bg-gray-900 p-4 text-xs text-green-200">
              {previewSummary}
            </pre>
          )}
        </section>
      </form>

      <ConfirmDialog
        isOpen={showResetConfirm}
        onClose={() => setShowResetConfirm(false)}
        onConfirm={async () => {
          setShowResetConfirm(false);
          resetMutation.mutate();
        }}
        title="Reset Policy"
        message="Are you sure you want to reset the proctoring policy to default values? This will discard all current settings."
        confirmLabel="Reset"
        variant="danger"
      />
    </div>
  );
}
