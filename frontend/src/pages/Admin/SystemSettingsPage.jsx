import { useState, useEffect, useEffectEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import { Settings, Save, ShieldCheck, History, PlayCircle, Eye, Clock3, Trash2 } from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import Button from '../../components/ui/Button';
import api from '../../lib/axios';
import { getEvidenceCleanupStatus, runEvidenceCleanup, purgeViolationLogs } from '../../features/admin/adminService';

const DEFAULTS = {
  enableSelfRegistration: true,
  enableGoogleAuth: false,
  bookingSlotCleanupHours: 24,
  // Proctoring evidence retention - mirrors SystemSetting's defaults (see V075).
  proctoringEvidenceRetentionDays: 90,
  proctoringLogRetentionDays: 90,
  proctoringEvidenceCleanupEnabled: true,
  proctoringEvidenceCleanupDryRun: true,
  proctoringEvidenceCleanupBatch: 500,
};

const pad = (n) => String(n).padStart(2, '0');

/** Backend datetimes are naive Asia/Kolkata wall-clock strings (no offset suffix). */
function formatWhen(value) {
  if (value == null || value === '') return '—';
  if (Array.isArray(value) && value.length >= 5) {
    return `${value[0]}-${pad(value[1])}-${pad(value[2])} ${pad(value[3])}:${pad(value[4])} IST`;
  }
  const text = String(value);
  const hasZone = /Z|[+-]\d{2}:?\d{2}$/.test(text);
  const parsed = new Date(text);
  if (hasZone && !Number.isNaN(parsed.getTime())) {
    return `${parsed.toLocaleString('en-GB', { timeZone: 'Asia/Kolkata', hour12: false })} IST`;
  }
  return `${text.replace('T', ' ').slice(0, 16)} IST`;
}

function NumberField({ id, label, hint, value, min, max, onChange }) {
  return (
    <div className="p-3 rounded-xl bg-gray-50/60 border border-gray-100 flex items-start gap-4">
      <div className="flex-1">
        <label htmlFor={id} className="text-sm font-medium text-gray-900">{label}</label>
        <p className="text-xs text-gray-500 mt-0.5">{hint}</p>
      </div>
      <input
        id={id}
        type="number"
        min={min}
        max={max}
        value={value}
        onChange={(e) => onChange(Number(e.target.value))}
        className="h-9 w-24 rounded-lg border border-gray-300 px-3 text-sm focus:ring-indigo-500 focus:border-indigo-500"
      />
    </div>
  );
}

function ToggleRow({ id, label, hint, checked, onChange }) {
  return (
    <label htmlFor={id} className="flex items-center gap-3 p-3 rounded-xl hover:bg-gray-50 transition-colors cursor-pointer">
      <input
        id={id}
        type="checkbox"
        checked={checked}
        onChange={(e) => onChange(e.target.checked)}
        className="h-4 w-4 text-indigo-600 rounded border-gray-300 focus:ring-indigo-500"
      />
      <div>
        <span className="text-sm font-medium text-gray-900">{label}</span>
        <p className="text-xs text-gray-500 mt-0.5">{hint}</p>
      </div>
    </label>
  );
}

export default function SystemSettingsPage() {
  const [settings, setSettings] = useState(DEFAULTS);
  const [confirmRealRun, setConfirmRealRun] = useState(false);
  const queryClient = useQueryClient();

  const { data, isLoading } = useQuery({
    queryKey: ['system-settings'],
    queryFn: () => api.get('/admin/settings').then((r) => r.data),
  });

  // Hydrate the form once the server settings arrive. Routed through an effect
  // event so the effect itself stays free of synchronous setState calls.
  const hydrateSettings = useEffectEvent((serverData) => {
    setSettings({
      enableSelfRegistration: serverData.enableSelfRegistration ?? DEFAULTS.enableSelfRegistration,
      enableGoogleAuth: serverData.enableGoogleAuth ?? DEFAULTS.enableGoogleAuth,
      bookingSlotCleanupHours: serverData.bookingSlotCleanupHours ?? DEFAULTS.bookingSlotCleanupHours,
      proctoringEvidenceRetentionDays:
        serverData.proctoringEvidenceRetentionDays ?? DEFAULTS.proctoringEvidenceRetentionDays,
      proctoringLogRetentionDays:
        serverData.proctoringLogRetentionDays ?? DEFAULTS.proctoringLogRetentionDays,
      proctoringEvidenceCleanupEnabled:
        serverData.proctoringEvidenceCleanupEnabled ?? DEFAULTS.proctoringEvidenceCleanupEnabled,
      proctoringEvidenceCleanupDryRun:
        serverData.proctoringEvidenceCleanupDryRun ?? DEFAULTS.proctoringEvidenceCleanupDryRun,
      proctoringEvidenceCleanupBatch:
        serverData.proctoringEvidenceCleanupBatch ?? DEFAULTS.proctoringEvidenceCleanupBatch,
    });
  });
  useEffect(() => {
    if (data) {
      hydrateSettings(data);
    }
  }, [data]);

  const { data: cleanupStatus, isLoading: loadingStatus } = useQuery({
    queryKey: ['evidence-cleanup-status'],
    queryFn: getEvidenceCleanupStatus,
  });

  const saveMutation = useMutation({
    mutationFn: (payload) => api.put('/admin/settings', payload),
    onSuccess: () => {
      toast.success('Settings saved');
      queryClient.invalidateQueries({ queryKey: ['evidence-cleanup-status'] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to save settings'),
  });

  const [purgeScope, setPurgeScope] = useState('all');
  const [purgeAssessmentId, setPurgeAssessmentId] = useState('');
  const [purgeResetCounters, setPurgeResetCounters] = useState(false);
  const [confirmPurge, setConfirmPurge] = useState(false);
  const [purgePreview, setPurgePreview] = useState(null);

  const purgeMutation = useMutation({
    mutationFn: (dryRun) =>
      purgeViolationLogs({
        dryRun,
        assessmentId: purgeScope === 'assessment' ? Number(purgeAssessmentId) || null : null,
        includeLive: false,
        resetCounters: purgeResetCounters,
      }),
    onSuccess: (summary, dryRun) => {
      if (dryRun) {
        setPurgePreview(summary);
        toast(summary?.message || 'Dry run - nothing was changed', { icon: 'ℹ️', duration: 8000 });
        return;
      }
      setPurgePreview(null);
      queryClient.invalidateQueries({ queryKey: ['evidence-cleanup-status'] });
      queryClient.invalidateQueries({ queryKey: ['assessment-logs'] });
      // An open instructor report kept showing screenshots the sweep had just
      // removed until it was refetched.
      queryClient.invalidateQueries({ queryKey: ['assessment-report'] });
      queryClient.invalidateQueries({ queryKey: ['monitoring-results'] });
      toast.success(summary?.message || 'Violation log cleared', { duration: 8000 });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Purge failed'),
  });

  const runMutation = useMutation({
    mutationFn: (dryRun) => runEvidenceCleanup(dryRun),
    onSuccess: (summary) => {
      queryClient.invalidateQueries({ queryKey: ['evidence-cleanup-status'] });
      if (summary?.mode === 'DRY_RUN') {
        toast.success(
          `Dry run: ${summary.deleteCandidates ?? 0} to delete, ${summary.stripCandidates ?? 0} to strip — nothing was changed`,
          { duration: 6000 },
        );
      } else if (summary?.mode === 'SKIPPED_DISABLED') {
        toast(summary.message || 'Cleanup is disabled in settings', { icon: 'ℹ️' });
      } else if (summary?.mode === 'SKIPPED_LOCKED') {
        toast(summary.message || 'Another cleanup run is already in progress', { icon: 'ℹ️' });
      } else if (summary?.mode === 'FAILED') {
        toast.error(summary.message || 'Cleanup failed');
      } else {
        toast.success(
          summary?.message || `Deleted ${summary?.deleted ?? 0}, stripped ${summary?.stripped ?? 0}`,
          { duration: 6000 },
        );
      }
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Cleanup run failed'),
  });

  /**
   * ADM-06: the payload is sent exactly as the operator typed it.
   *
   * <p>This used to clamp the batch size (`Math.min(Math.max(v, 1), 5000)`) before
   * sending, so an out-of-range value was silently rewritten and the operator saw
   * "Settings saved" for a number they had not asked for. The server now answers 400
   * with the accepted range and nothing is written — the client must not disguise
   * that by repairing the input.</p>
   */
  const handleSave = () => saveMutation.mutate({ ...settings });

  if (isLoading) return <LoadingSpinner message="Loading settings..." className="h-64" />;

  const lastRun = cleanupStatus?.lastRun;
  const hasLastRun = lastRun && lastRun.mode && lastRun.mode !== 'NOT_RUN_YET';
  // A run "executing" is not the same as records actually being removed - the chips say so.
  const runRemovedSomething = ((lastRun?.deleted ?? 0) + (lastRun?.stripped ?? 0)) > 0;
  const runPartial = Boolean(lastRun?.partialWork);

  return (
    <div>
      <PageHeader
        title="Settings"
        subtitle="Manage global system configuration"
        variant="hero"
        eyebrow="System Settings"
        icon={Settings}
      />

      <div className="space-y-6">
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100">
            <h2 className="text-base font-semibold text-gray-900">Feature Toggles</h2>
            <p className="text-xs text-gray-500 mt-0.5">Control system-wide features and capabilities</p>
          </div>
          <div className="p-6 space-y-5">
            <ToggleRow
              id="enable-self-registration"
              label="Enable Self Registration"
              hint="Allow students to create their own accounts"
              checked={settings.enableSelfRegistration}
              onChange={(v) => setSettings((s) => ({ ...s, enableSelfRegistration: v }))}
            />
            <ToggleRow
              id="enable-google-auth"
              label="Enable Google Authentication"
              hint="Allow users to sign in with their Google account"
              checked={settings.enableGoogleAuth}
              onChange={(v) => setSettings((s) => ({ ...s, enableGoogleAuth: v }))}
            />

            <NumberField
              id="booking-slot-cleanup-hours"
              label="Expired Booking Slot Cleanup Period (hours)"
              hint="Expired booking slots are automatically removed this many hours after their end time, along with their stale student bookings. Set to 0 to keep expired slots (disabled)."
              min={0}
              max={8760}
              value={settings.bookingSlotCleanupHours}
              onChange={(v) => setSettings((s) => ({ ...s, bookingSlotCleanupHours: v }))}
            />

            <div className="border-t border-gray-100 pt-5">
              <Button onClick={handleSave} loading={saveMutation.isPending}>
                <Save className="h-4 w-4" /> Save Settings
              </Button>
            </div>
          </div>
        </div>

        {/* ── Proctoring evidence retention ── */}
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100 flex items-start justify-between gap-3">
            <div>
              <h2 className="text-base font-semibold text-gray-900 flex items-center gap-2">
                <ShieldCheck className="h-4 w-4 text-indigo-500" /> Proctoring Evidence Retention
              </h2>
              <p className="text-xs text-gray-500 mt-0.5">
                Screenshots, frame details and event rows are time-limited evidence. Counts, termination
                facts and reports are permanent and are never affected by this policy.
              </p>
            </div>
          </div>
          <div className="p-6 space-y-5">
            <NumberField
              id="evidence-retention-days"
              label="Evidence Retention (days)"
              hint="Screenshots and per-event details are removed this many days after the event. At that age a violation row may also be deleted entirely once its session is over. Range 1–3650."
              min={1}
              max={3650}
              value={settings.proctoringEvidenceRetentionDays}
              onChange={(v) => setSettings((s) => ({ ...s, proctoringEvidenceRetentionDays: v }))}
            />
            <NumberField
              id="log-retention-days"
              label="Event Log Retention (days)"
              hint="How long stripped event rows stay readable in reports before they are deleted. 0 keeps log rows forever (evidence is still removed on the schedule above). Range 0–3650."
              min={0}
              max={3650}
              value={settings.proctoringLogRetentionDays}
              onChange={(v) => setSettings((s) => ({ ...s, proctoringLogRetentionDays: v }))}
            />
            <NumberField
              id="evidence-cleanup-batch"
              label="Cleanup Batch Size"
              hint="Rows touched per transaction, 1–5000. Larger batches run faster, smaller batches keep each transaction short."
              min={1}
              max={5000}
              value={settings.proctoringEvidenceCleanupBatch}
              onChange={(v) => setSettings((s) => ({ ...s, proctoringEvidenceCleanupBatch: v }))}
            />
            <ToggleRow
              id="evidence-cleanup-enabled"
              label="Enable Scheduled Evidence Cleanup"
              hint="Runs daily at 03:00 IST, plus on demand below. Disable to pause all evidence retention processing."
              checked={settings.proctoringEvidenceCleanupEnabled}
              onChange={(v) => setSettings((s) => ({ ...s, proctoringEvidenceCleanupEnabled: v }))}
            />
            <ToggleRow
              id="evidence-cleanup-dry-run"
              label="Dry-run Mode"
              hint="Report what a run would change without writing anything. Leave on until you have reviewed a dry run, then turn it off for real runs."
              checked={settings.proctoringEvidenceCleanupDryRun}
              onChange={(v) => setSettings((s) => ({ ...s, proctoringEvidenceCleanupDryRun: v }))}
            />

            <div className="border-t border-gray-100 pt-5">
              <Button onClick={handleSave} loading={saveMutation.isPending}>
                <Save className="h-4 w-4" /> Save Settings
              </Button>
            </div>
          </div>
        </div>

        {/* ── Cleanup status + manual run ── */}
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100">
            <h2 className="text-base font-semibold text-gray-900 flex items-center gap-2">
              <History className="h-4 w-4 text-indigo-500" /> Evidence Cleanup
            </h2>
            <p className="text-xs text-gray-500 mt-0.5">
              Last run in this backend process and manual trigger.
            </p>
          </div>

          {loadingStatus ? (
            <div className="p-6">
              <LoadingSpinner message="Loading cleanup status..." className="h-24" />
            </div>
          ) : (
            <div className="p-6 space-y-5">
              <div className="flex flex-wrap gap-2">
                <span className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-medium border ${cleanupStatus?.enabled ? 'bg-emerald-50 text-emerald-700 border-emerald-100' : 'bg-gray-100 text-gray-600 border-gray-200'}`}>
                  {cleanupStatus?.enabled ? 'Enabled' : 'Disabled'}
                </span>
                <span className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-medium border ${cleanupStatus?.dryRun ? 'bg-amber-50 text-amber-700 border-amber-100' : 'bg-indigo-50 text-indigo-700 border-indigo-100'}`}>
                  {cleanupStatus?.dryRun ? 'Dry-run mode' : 'Real writes'}
                </span>
                <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-medium bg-gray-50 text-gray-700 border border-gray-200">
                  <Clock3 className="h-3.5 w-3.5" /> Evidence {cleanupStatus?.evidenceRetentionDays}d · Logs{' '}
                  {cleanupStatus?.logRetentionDays}d · Batch {cleanupStatus?.batch}
                </span>
              </div>

              {cleanupStatus?.evidenceNotice && (
                <p className="text-xs text-gray-600 bg-gray-50 border border-gray-100 rounded-xl p-3">
                  Exact copy shown by the instructor report, violation logs and the student result —
                  only once that session's evidence has actually been removed (never merely because a
                  cleanup run completed):{' '}
                  <span className="font-medium text-gray-800">“{cleanupStatus.evidenceNotice}”</span>
                </p>
              )}

              <div className="rounded-xl border border-gray-200 bg-slate-50/60 p-4">
                <p className="text-xs font-semibold uppercase tracking-wide text-gray-500 mb-2">Last run</p>
                {!hasLastRun ? (
                  <p className="text-sm text-gray-500">{lastRun?.message || 'No cleanup run has happened in this process yet.'}</p>
                ) : (
                  <div className="space-y-3">
                    <div className="flex flex-wrap items-center gap-2 text-xs">
                      <span className={`px-2 py-0.5 rounded-full font-semibold ${lastRun.mode === 'DRY_RUN' ? 'bg-amber-100 text-amber-700' : lastRun.mode === 'FAILED' ? 'bg-red-100 text-red-700' : lastRun.mode === 'SKIPPED_DISABLED' || lastRun.mode === 'SKIPPED_LOCKED' ? 'bg-gray-100 text-gray-600' : runRemovedSomething ? 'bg-emerald-100 text-emerald-700' : 'bg-gray-100 text-gray-600'}`}>
                        {lastRun.mode}
                      </span>
                      {lastRun.mode === 'EXECUTED' && (
                        <span
                          className={`px-2 py-0.5 rounded-full font-semibold ${runRemovedSomething ? 'bg-emerald-50 text-emerald-700 border border-emerald-100' : 'bg-amber-50 text-amber-700 border border-amber-100'}`}
                        >
                          {runRemovedSomething ? 'Records removed' : 'Nothing eligible — nothing removed'}
                        </span>
                      )}
                      {runPartial && (
                        <span className="px-2 py-0.5 rounded-full font-semibold bg-amber-100 text-amber-800 border border-amber-200">
                          Batch cap reached — run again to finish
                        </span>
                      )}
                      <span className="text-gray-500">
                        {formatWhen(lastRun.startedAt)} → {formatWhen(lastRun.finishedAt)}
                        {lastRun.durationMs != null ? ` (${lastRun.durationMs} ms)` : ''}
                      </span>
                    </div>
                    <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-sm">
                      <div>
                        <p className="text-xs text-gray-400">Candidates</p>
                        <p className="font-medium text-gray-900">
                          {lastRun.deleteCandidates ?? 0} delete / {lastRun.stripCandidates ?? 0} strip
                        </p>
                      </div>
                      <div>
                        <p className="text-xs text-gray-400">Changed</p>
                        <p className="font-medium text-gray-900">
                          {lastRun.deleted ?? 0} deleted / {lastRun.stripped ?? 0} stripped
                        </p>
                      </div>
                      <div>
                        <p className="text-xs text-gray-400">Sessions purged</p>
                        <p className="font-medium text-gray-900">{lastRun.sessionsPurged ?? 0}</p>
                      </div>
                      <div>
                        <p className="text-xs text-gray-400">Protected (hold / live)</p>
                        <p className="font-medium text-gray-900">{lastRun.protectedByHoldOrLiveSession ?? 0}</p>
                      </div>
                    </div>
                    <p className="text-xs text-gray-600">
                      Cutoffs — evidence older than {formatWhen(lastRun.evidenceCutoff)}, log rows older than{' '}
                      {formatWhen(lastRun.logCutoff)}
                    </p>
                    {lastRun.message && <p className="text-xs text-gray-700">{lastRun.message}</p>}
                  </div>
                )}
              </div>

              <div className="flex flex-wrap items-center gap-3 border-t border-gray-100 pt-5">
                <Button
                  variant="secondary"
                  disabled={runMutation.isPending || cleanupStatus?.enabled === false}
                  onClick={() => runMutation.mutate(true)}
                >
                  <Eye className="h-4 w-4" /> Run Dry Run
                </Button>
                <Button
                  variant="danger"
                  disabled={runMutation.isPending || cleanupStatus?.enabled === false}
                  onClick={() => setConfirmRealRun(true)}
                >
                  <PlayCircle className="h-4 w-4" /> Run Cleanup Now
                </Button>
                {cleanupStatus?.enabled === false && (
                  <p className="text-xs text-gray-500">
                    Cleanup is disabled — enable it above (and save) before running.
                  </p>
                )}
              </div>
            </div>
          )}

          {/* ── Truncate the violation log ─────────────────────────────── */}
          <div className="rounded-2xl border border-gray-200 bg-white p-6 shadow-sm">
            <div className="flex flex-wrap items-start justify-between gap-3 mb-4">
              <div>
                <h2 className="text-base font-semibold text-gray-900 flex items-center gap-2">
                  <Trash2 className="h-4 w-4 text-rose-600" /> Violation log data
                </h2>
                <p className="text-sm text-gray-500 mt-1">
                  Remove the proctoring violation log rows — the violation events, their details and
                  their screenshot evidence — on demand. The retention sweep above only removes rows
                  once they age out of the log window; this truncates the log outright.
                </p>
              </div>
            </div>

            <div className="rounded-xl border border-amber-200 bg-amber-50/60 p-4 mb-4">
              <p className="text-xs text-amber-800">
                Attempts, bookings, results, attendance and the proctoring sessions themselves are
                never touched. Sessions under a compliance hold, and exams that are still running,
                are always skipped.
              </p>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 mb-4">
              <div>
                <label
                  htmlFor="violation-purge-scope"
                  className="block text-xs font-semibold uppercase tracking-wide text-gray-500 mb-1.5"
                >
                  Scope
                </label>
                <select
                  id="violation-purge-scope"
                  value={purgeScope}
                  onChange={(e) => setPurgeScope(e.target.value)}
                  className="w-full rounded-xl border border-gray-200 bg-white px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
                >
                  <option value="all">All assessments</option>
                  <option value="assessment">One assessment</option>
                </select>
              </div>
              {purgeScope === 'assessment' && (
                <div>
                  <label
                    htmlFor="violation-purge-assessment"
                    className="block text-xs font-semibold uppercase tracking-wide text-gray-500 mb-1.5"
                  >
                    Assessment ID
                  </label>
                  <input
                    id="violation-purge-assessment"
                    type="number"
                    min="1"
                    value={purgeAssessmentId}
                    onChange={(e) => setPurgeAssessmentId(e.target.value)}
                    placeholder="e.g. 6098"
                    className="w-full rounded-xl border border-gray-200 bg-white px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
                  />
                </div>
              )}
            </div>

            <label className="flex items-start gap-2.5 mb-4 cursor-pointer">
              <input
                type="checkbox"
                checked={purgeResetCounters}
                onChange={(e) => setPurgeResetCounters(e.target.checked)}
                className="mt-0.5 h-4 w-4 rounded border-gray-300 text-indigo-600 focus:ring-indigo-500"
              />
              <span className="text-sm text-gray-700">
                Also reset the durable per-session counters
                <span className="block text-xs text-gray-500">
                  Off by default, so the historical totals in the instructor report stay truthful.
                  Tick it for a completely empty slate.
                </span>
              </span>
            </label>

            {purgePreview && (
              <div className="rounded-xl border border-gray-200 bg-slate-50/60 p-4 mb-4">
                <p className="text-xs font-semibold uppercase tracking-wide text-gray-500 mb-2">
                  Preview
                </p>
                <div className="grid grid-cols-2 sm:grid-cols-3 gap-3 text-sm">
                  <div>
                    <p className="text-xs text-gray-400">Rows in scope</p>
                    <p className="font-medium text-gray-900">{purgePreview.totalRows ?? 0}</p>
                  </div>
                  <div>
                    <p className="text-xs text-gray-400">Protected (hold / live)</p>
                    <p className="font-medium text-gray-900">{purgePreview.protectedRows ?? 0}</p>
                  </div>
                  <div>
                    <p className="text-xs text-gray-400">Would be removed</p>
                    <p className="font-medium text-gray-900">
                      {Math.max((purgePreview.totalRows ?? 0) - (purgePreview.protectedRows ?? 0), 0)}
                    </p>
                  </div>
                </div>
                {purgePreview.message && (
                  <p className="text-xs text-gray-700 mt-2">{purgePreview.message}</p>
                )}
              </div>
            )}

            <div className="flex flex-wrap items-center gap-3 border-t border-gray-100 pt-5">
              <Button
                variant="secondary"
                disabled={purgeMutation.isPending}
                onClick={() => purgeMutation.mutate(true)}
              >
                <Eye className="h-4 w-4" /> Preview
              </Button>
              <Button
                variant="danger"
                disabled={
                  purgeMutation.isPending ||
                  (purgeScope === 'assessment' && !Number(purgeAssessmentId))
                }
                onClick={() => setConfirmPurge(true)}
              >
                <Trash2 className="h-4 w-4" /> Clear Violation Logs
              </Button>
            </div>
          </div>
        </div>
      </div>

      <ConfirmDialog
        isOpen={confirmRealRun}
        onClose={() => setConfirmRealRun(false)}
        title="Run Evidence Cleanup"
        message="Permanently delete expired proctoring evidence (screenshots, event details, aged event rows)? Counts, termination facts and results are not affected. Sessions with a compliance hold or a live session are skipped."
        confirmLabel="Run Cleanup"
        onConfirm={() => {
          setConfirmRealRun(false);
          runMutation.mutate(false);
        }}
      />

      <ConfirmDialog
        isOpen={confirmPurge}
        onClose={() => setConfirmPurge(false)}
        title="Clear the Violation Log"
        message={
          purgeScope === 'assessment'
            ? `Permanently remove the violation log rows of assessment ${purgeAssessmentId}? Attempts, bookings, results, attendance and the sessions themselves are not affected, and sessions under a hold or still running are skipped.`
            : 'Permanently remove EVERY violation log row (all assessments)? Attempts, bookings, results, attendance and the sessions themselves are not affected, and sessions under a hold or still running are skipped.'
        }
        confirmLabel="Clear Violation Logs"
        onConfirm={() => {
          setConfirmPurge(false);
          purgeMutation.mutate(false);
        }}
      />
    </div>
  );
}
