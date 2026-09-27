import { useParams, Link } from 'react-router-dom';
import { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { AlertTriangle, ArrowLeft, BookOpen, CalendarClock, CheckCircle2, Clock, Code2, Gavel, Globe, ImageIcon, Loader2, MessageSquare, Monitor, MonitorSmartphone, RefreshCw, ShieldAlert, ShieldCheck, Star, Target, Timer, User, XCircle } from 'lucide-react';
import { getAssessmentReport, submitResultVerdict } from '../../features/assessment/assessmentService';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import PageHeader from '../../components/common/PageHeader';
import SectionBreakdown from '../../components/assessment/SectionBreakdown';
import EvidenceImages, { parseScreenshotData } from '../../components/proctoring/EvidenceImages';
import { cn } from '../../lib/utils';

const VIOLATION_TYPE_MAP = {
  "tab-switch": "Tab switch",
  "window-blur": "Tab switch",
  TAB_SWITCH: "Tab switch",
  TAB_SWITCH_DETECTED: "Tab switch",
  NO_FACE_DETECTED: "No face detected",
  NO_PERSON_DETECTED: "No face detected",
  FACE_NOT_VISIBLE: "No face detected",
  MULTIPLE_PERSON_DETECTED: "Multiple faces detected",
  MULTIPLE_FACE_DETECTED: "Multiple faces detected",
  MULTIPLE_FACES_DETECTED: "Multiple faces detected",
  MOBILE_PHONE_DETECTED: "Phone detected",
  PHONE_DETECTED: "Phone detected",
  BOOK_DETECTED: "Book/notes detected",
  SECOND_DEVICE_DETECTED: "Second device detected",
  SUSPICIOUS_OBJECT_DETECTED: "Suspicious object detected",
  LOOKING_AWAY: "Looking away",
  EYES_CLOSED: "Eyes closed",
  NOISE_DETECTED: "Suspicious noise",
  VOICE_ACTIVITY_DETECTED: "Voice detected",
  MULTIPLE_SPEAKERS_DETECTED: "Multiple speakers",
  FACE_MISMATCH: "Face mismatch",
  IDENTITY_MISMATCH: "Face mismatch",
  CAMERA_DISCONNECTED: "Camera disconnected",
  WEBCAM_DISCONNECTED: "Camera disconnected",
  FULLSCREEN_EXIT: "Fullscreen exit",
  FULLSCREEN_EXIT_DETECTED: "Fullscreen exit",
  REATTEMPT_ALLOWED: "Reattempt allowed",
  KEEP_BLOCKED: "Blocked",
  CONCURRENT_LOGIN_ATTEMPT: "Concurrent login attempt",
};

function violationLabel(raw) {
  if (!raw) return 'Violation';
  return VIOLATION_TYPE_MAP[raw] || VIOLATION_TYPE_MAP[raw.toUpperCase()] || raw.replace(/_/g, ' ');
}

import { parseISTDate } from '../../lib/utils';

// Backend LocalDateTime values are IST wall-clock time (Asia/Kolkata). Parse
// without timezone assumption and render in IST so every date/time shown on this
// page is correct Indian Standard Time regardless of the viewer's locale.
function formatDateTime(iso) {
  if (!iso) return '—';
  const hasZone = /(?:[zZ]|[+-]\d{2}:?\d{2})$/.test(iso.trim());
  // Backend LocalDateTime strings have no timezone — treat as IST
  const d = hasZone ? new Date(iso) : parseISTDate(iso);
  if (Number.isNaN(d.getTime())) return '—';
  return d.toLocaleString('en-US', {
    timeZone: 'Asia/Kolkata',
    dateStyle: 'medium',
    timeStyle: 'short',
  });
}

// Slot date/times are stored as IST wall-clock values (the instructor enters them in
// IST and AssessmentSlotTimeUtil compares against IST). Render them literally — no
// timezone shift — by formatting the stored components directly.
function formatWallClock(localDateTime) {
  if (!localDateTime) return '—';
  const m = String(localDateTime).match(/^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})(?::(\d{2}))?/);
  if (!m) return '—';
  const [, y, mo, d, h, mi, s] = m.map(Number);
  // Parse as IST (Asia/Kolkata) since these are IST wall-clock values
  const istDate = new Date(Date.UTC(y, mo - 1, d, h - 5, mi - 30, s || 0));
  return istDate.toLocaleString('en-US', {
    timeZone: 'Asia/Kolkata',
    dateStyle: 'medium',
    timeStyle: 'short',
  });
}

function formatDuration(totalSeconds) {
  if (totalSeconds == null) return '—';
  const h = Math.floor(totalSeconds / 3600);
  const m = Math.floor((totalSeconds % 3600) / 60);
  const s = totalSeconds % 60;
  const parts = [];
  if (h > 0) parts.push(`${h}h`);
  if (m > 0 || h > 0) parts.push(`${m}m`);
  parts.push(`${s}s`);
  return parts.join(' ');
}

const severityStyles = {
  CRITICAL: 'bg-red-100 text-red-600 border-red-200',
  HIGH: 'bg-orange-100 text-orange-600 border-orange-200',
  MEDIUM: 'bg-amber-100 text-amber-700 border-amber-200',
  LOW: 'bg-slate-100 text-slate-600 border-slate-200',
};

function SeverityBadge({ severity }) {
  return (
    <span
      className={cn(
        'inline-flex px-2 py-0.5 rounded-full text-xs font-semibold border',
        severityStyles[severity] || severityStyles.MEDIUM
      )}
    >
      {severity || 'MEDIUM'}
    </span>
  );
}

function hasEvidence(v) {
  return !!parseScreenshotData(v?.screenshotData);
}

const FINAL_STATUS_META = {
  PENDING: { label: 'Pending', className: 'bg-amber-100 text-amber-700 border-amber-200' },
  CLEARED: { label: 'Cleared', className: 'bg-emerald-100 text-emerald-700 border-emerald-200' },
  NOT_CLEARED: { label: 'Not Cleared', className: 'bg-red-100 text-red-600 border-red-200' },
  BLOCKED: { label: 'Blocked', className: 'bg-slate-900 text-white border-slate-900' },
};

function FinalStatusBadge({ status }) {
  const meta = FINAL_STATUS_META[status] || FINAL_STATUS_META.PENDING;
  return (
    <span className={cn('inline-flex px-2.5 py-1 rounded-full text-xs font-semibold border', meta.className)}>
      {meta.label}
    </span>
  );
}

export default function AssessmentReportPage() {
  const { assessmentId, userId } = useParams();

  const { data: report, isLoading, isError, error, refetch: refetchReport } = useQuery({
    queryKey: ['assessment-report', assessmentId, userId],
    queryFn: () => getAssessmentReport(assessmentId, userId),
    enabled: !!assessmentId && !!userId,
  });

  const queryClient = useQueryClient();
  const [verdictDecision, setVerdictDecision] = useState(null);
  const [verdictReason, setVerdictReason] = useState('');

  const verdictMutation = useMutation({
    mutationFn: (payload) => submitResultVerdict(assessmentId, report.result.resultId, payload),
    onSuccess: () => {
      setVerdictDecision(null);
      setVerdictReason('');
      queryClient.invalidateQueries({ queryKey: ['assessment-report', assessmentId, userId] });
      queryClient.invalidateQueries({ queryKey: ['assessment-results'] });
    },
  });

  if (isLoading) {
    return <LoadingSpinner message="Loading student report..." className="h-64" />;
  }

  if (isError || !report) {
    // Distinguish "you may not see this" from "it is gone" from "try again" — a
    // non-owner instructor and an admin hitting the same 403 should not be told
    // the report simply does not exist.
    const status = error?.response?.status;
    const serverMessage = error?.response?.data?.message;
    const heading =
      status === 403
        ? 'You do not have access to this report'
        : status === 404
          ? 'Report not found'
          : 'Report unavailable';
    const detail = serverMessage
      || (status === 403
        ? 'This assessment belongs to another instructor. Only its owner or an administrator can open a student report.'
        : status === 404
          ? 'This report does not exist. It may have been removed, or the student never submitted an attempt.'
          : 'Could not load this student report.');
    return (
      <div className="max-w-3xl mx-auto text-center py-20">
        <AlertTriangle className="h-10 w-10 text-red-400 mx-auto mb-4" />
        <h2 className="text-lg font-semibold text-gray-900 mb-1">{heading}</h2>
        <p className="text-gray-500 mb-6">{detail}</p>
        <div className="flex items-center justify-center gap-4">
          {status !== 403 && status !== 404 && (
            <button
              type="button"
              onClick={() => refetchReport()}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 text-sm font-medium text-white bg-indigo-600 rounded-lg hover:bg-indigo-700"
            >
              <RefreshCw className="h-4 w-4" /> Try again
            </button>
          )}
          <Link
            to={`/instructor/assessments/${assessmentId}/results`}
            className="inline-flex items-center gap-1.5 text-indigo-600 hover:text-indigo-800 font-medium"
          >
            <ArrowLeft className="h-4 w-4" /> Back to Results
          </Link>
        </div>
      </div>
    );
  }

  const proctoring = report.proctoring;
  const result = report.result;
  // Group the question details by the section that served them (Assessment -> Section ->
  // Question), preserving section order, so each section's answers are reviewed separately
  // and never mixed. Legacy questions with no section group as "Unsectioned" instead of
  // being dropped or misfiled under another section. Single-section reports yield one
  // group, so no header is shown and the old flat layout is preserved exactly.
  const questionSections = [];
  const sectionByKey = new Map();
  for (const q of report.questions || []) {
    const key = q.sectionId != null ? `s${q.sectionId}` : 'unsectioned';
    let group = sectionByKey.get(key);
    if (!group) {
      group = { key, sectionTitle: q.sectionTitle, questions: [] };
      sectionByKey.set(key, group);
      questionSections.push(group);
    }
    group.questions.push(q);
  }
  const violations = proctoring?.events || [];
  const withEvidence = violations.filter(hasEvidence).length;

  return (
    <div className="space-y-6">
      <PageHeader
        title="Student Assessment Report"
        backTo={`/instructor/assessments/${assessmentId}/results`}
        backLabel="Back to Results"
        subtitle={report.assessmentTitle}
      />

      {/* Assessment + Student summary */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <div className="bg-white rounded-xl border border-gray-200 p-5">
          <h2 className="text-sm font-semibold text-gray-700 mb-4 flex items-center gap-2">
            <BookOpen className="h-4 w-4 text-indigo-500" /> Assessment
          </h2>
          <dl className="grid grid-cols-2 gap-3 text-sm">
            <div>
              <dt className="text-xs text-gray-400">Course</dt>
              <dd className="font-medium text-gray-900">{report.courseTitle || '—'}</dd>
            </div>
            <div>
              <dt className="text-xs text-gray-400">Status</dt>
              <dd className="font-medium text-gray-900">{report.assessmentStatus || '—'}</dd>
            </div>
            <div>
              <dt className="text-xs text-gray-400">Duration</dt>
              <dd className="font-medium text-gray-900 flex items-center gap-1">
                <Timer className="h-3.5 w-3.5 text-gray-400" /> {report.durationMinutes ?? '—'} min
              </dd>
            </div>
            <div>
              <dt className="text-xs text-gray-400">Venue</dt>
              <dd className="font-medium text-gray-900">{report.venue || '—'}</dd>
            </div>
            <div>
              <dt className="text-xs text-gray-400">Pass Marks</dt>
              <dd className="font-medium text-gray-900">{report.passMarks ?? '—'}%</dd>
            </div>
          </dl>
        </div>

        <div className="bg-white rounded-xl border border-gray-200 p-6">
          <h2 className="text-sm font-semibold text-gray-700 mb-4 flex items-center gap-2">
            <User className="h-4 w-4 text-indigo-500" /> Student
          </h2>
          <div className="flex items-center gap-3 mb-4">
            <div className="h-12 w-12 rounded-full bg-indigo-100 flex items-center justify-center shrink-0">
              <span className="text-lg font-bold text-indigo-600">
                {(report.studentName || 'S').charAt(0).toUpperCase()}
              </span>
            </div>
            <div>
              <p className="font-semibold text-gray-900">{report.studentName || '—'}</p>
              <p className="text-sm text-gray-500">{report.studentEmail || '—'}</p>
            </div>
          </div>
          <dl className="grid grid-cols-2 gap-3 text-sm">
            <div>
              <dt className="text-xs text-gray-400">Roll No.</dt>
              <dd className="font-medium text-gray-900">{report.rollNumber || '—'}</dd>
            </div>
            <div>
              <dt className="text-xs text-gray-400">Department</dt>
              <dd className="font-medium text-gray-900">{report.department || '—'}</dd>
            </div>
            <div>
              <dt className="text-xs text-gray-400">Program</dt>
              <dd className="font-medium text-gray-900">{report.program || '—'}</dd>
            </div>
            <div>
              <dt className="text-xs text-gray-400">Year / Semester</dt>
              <dd className="font-medium text-gray-900">
                {[report.year, report.semester].filter(Boolean).join(' / ') || '—'}
              </dd>
            </div>
          </dl>
        </div>
      </div>

      {/* Timeline: assessment window + submission (all in IST) */}
      <div className="bg-white rounded-xl border border-gray-200 p-5">
        <h2 className="text-sm font-semibold text-gray-700 mb-4 flex items-center gap-2">
          <CalendarClock className="h-4 w-4 text-indigo-500" /> Timeline
        </h2>
        <dl className="grid grid-cols-1 sm:grid-cols-3 gap-4 text-sm">
          <div>
            <dt className="text-xs text-gray-400">Assessment Start (IST)</dt>
            <dd className="font-medium text-gray-900 flex items-center gap-1">
              <CalendarClock className="h-3.5 w-3.5 text-gray-400" /> {formatWallClock(report.slotStartAt)}
            </dd>
          </div>
          <div>
            <dt className="text-xs text-gray-400">Assessment End (IST)</dt>
            <dd className="font-medium text-gray-900 flex items-center gap-1">
              <Timer className="h-3.5 w-3.5 text-gray-400" /> {formatWallClock(report.slotEndAt)}
            </dd>
          </div>
          <div>
            <dt className="text-xs text-gray-400">Submitted At (IST)</dt>
            <dd className="font-medium text-gray-900 flex items-center gap-1">
              <CheckCircle2 className="h-3.5 w-3.5 text-emerald-500" /> {formatDateTime(report.submittedAt)}
            </dd>
          </div>
        </dl>
      </div>

      {/* Result summary */}
      {result && (
        <div className="bg-white rounded-xl border border-gray-200 p-6">
          <h2 className="text-sm font-semibold text-gray-700 mb-4 flex items-center gap-2">
            <Target className="h-4 w-4 text-emerald-500" /> Result
          </h2>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
            <div className="bg-slate-50 rounded-lg p-4 text-center">
              <p className="text-2xl font-black text-gray-900">{result.percentage?.toFixed(1)}%</p>
              <p className="text-xs text-gray-500 mt-1">Percentage</p>
            </div>
            <div className="bg-slate-50 rounded-lg p-4 text-center">
              <p className="text-2xl font-black text-gray-900">{result.totalScore}/{result.maxScore}</p>
              <p className="text-xs text-gray-500 mt-1">Score</p>
            </div>
            <div className="bg-slate-50 rounded-lg p-4 text-center">
              <p className={cn('text-2xl font-black', result.passed ? 'text-emerald-600' : 'text-red-500')}>
                {result.passed ? 'PASS' : 'FAIL'}
              </p>
              <p className="text-xs text-gray-500 mt-1">Pass marks {result.passMarks ?? 100}%</p>
            </div>
            <div className="bg-slate-50 rounded-lg p-4 text-center">
              <p className="text-2xl font-black text-gray-900">
                {result.attemptNumber}/{result.attemptLimit ?? '∞'}
              </p>
              <p className="text-xs text-gray-500 mt-1">Attempt</p>
            </div>
          </div>
          {result.executionSummary && (
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 mt-4">
              <div className="flex items-center gap-2 text-sm text-gray-600">
                <Star className="h-4 w-4 text-yellow-500" />
                Fully passed: <strong className="text-gray-900">{result.executionSummary.fullyPassed}</strong>
              </div>
              <div className="flex items-center gap-2 text-sm text-gray-600">
                <Clock className="h-4 w-4 text-amber-500" />
                Partial: <strong className="text-gray-900">{result.executionSummary.partiallyPassed}</strong>
              </div>
              <div className="flex items-center gap-2 text-sm text-gray-600">
                <XCircle className="h-4 w-4 text-red-500" />
                Failed: <strong className="text-gray-900">{result.executionSummary.failed}</strong>
              </div>
              <div className="flex items-center gap-2 text-sm text-gray-600">
                <CheckCircle2 className="h-4 w-4 text-emerald-500" />
                Test cases: <strong className="text-gray-900">
                  {result.executionSummary.passedTestCases}/{result.executionSummary.totalTestCases}
                </strong>
              </div>
            </div>
          )}
        </div>
      )}

      {/* Section-wise result. A multi-section assessment is graded per section, and each
          section carries its own pass mark, so the report has to break the marks down the
          same way the student sees them rather than showing one flattened total. */}
      <SectionBreakdown sections={result?.sectionResults} />

      {/* Final status + Manual Correction verdict */}
      {result && (
        <div className="bg-white rounded-xl border border-gray-200 p-6">
          <div className="flex flex-wrap items-center justify-between gap-3 mb-4">
            <h2 className="text-sm font-semibold text-gray-700 flex items-center gap-2">
              <Gavel className="h-4 w-4 text-indigo-500" /> Final Status
            </h2>
            <FinalStatusBadge status={result.finalStatus || 'PENDING'} />
          </div>

          {result.resultVisibility === 'MANUAL' && (!result.finalStatus || result.finalStatus === 'PENDING') ? (
            <>
              <p className="text-sm text-gray-500 mb-4">
                This result uses <strong>Manual Correction</strong>. The student currently sees a
                pending result and cannot re-book until you decide. Any decision is final.
              </p>
              <div className="flex flex-wrap gap-2 mb-4">
                {Object.keys(FINAL_STATUS_META)
                  .filter((k) => k !== 'PENDING' && k !== 'BLOCKED')
                  .map((k) => {
                    const meta = FINAL_STATUS_META[k];
                    return (
                      <button
                        key={k}
                        type="button"
                        onClick={() => setVerdictDecision(verdictDecision === k ? null : k)}
                        className={cn(
                          'px-4 py-2 rounded-xl text-sm font-semibold border transition-colors',
                          verdictDecision === k
                            ? meta.className + ' ring-2 ring-offset-1 ring-indigo-400'
                            : 'bg-white text-gray-700 border-gray-300 hover:border-gray-400'
                        )}
                      >
                        {meta.label}
                      </button>
                    );
                  })}
              </div>
              <textarea
                value={verdictReason}
                onChange={(e) => setVerdictReason(e.target.value)}
                rows={2}
                placeholder="Reason (optional) — shown to the student"
                className="w-full border border-gray-300 rounded-xl px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent resize-none"
              />
              <div className="mt-4 flex items-center justify-end gap-3">
                {verdictMutation.isError && (
                  <span className="text-sm text-red-600">
                    {verdictMutation.error?.response?.data?.message || 'Could not issue the verdict.'}
                  </span>
                )}
                <button
                  type="button"
                  disabled={!verdictDecision || verdictMutation.isPending}
                  onClick={() => verdictMutation.mutate({ decision: verdictDecision, reason: verdictReason.trim() })}
                  className="inline-flex items-center gap-2 px-4 py-2.5 text-sm font-medium text-white bg-indigo-600 hover:bg-indigo-700 rounded-xl transition-colors disabled:opacity-50"
                >
                  {verdictMutation.isPending ? <Loader2 className="h-4 w-4 animate-spin" /> : <Gavel className="h-4 w-4" />}
                  Issue Verdict
                </button>
              </div>
            </>
          ) : result.resultVisibility === 'MANUAL' ? (
            <p className="text-sm text-gray-500">
              Verdict issued: <strong className="text-gray-700">{result.finalStatus}</strong>
              {result.verdictReason ? ` — ${result.verdictReason}` : ''}.
              Final decisions cannot be changed.
            </p>
          ) : (
            <p className="text-sm text-gray-500">
              Automatic correction: the student receives the result immediately and no instructor verdict is required.
            </p>
          )}
        </div>
      )}

      {/* Proctoring + Violations */}
      {proctoring && (
        <div className="bg-white rounded-xl border border-gray-200 overflow-hidden">
          <div className="px-6 pt-6 pb-4 border-b border-gray-100">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <h2 className="text-sm font-semibold text-gray-700 flex items-center gap-2">
                <MonitorSmartphone className="h-4 w-4 text-indigo-500" /> Proctoring Details
              </h2>
              {withEvidence > 0 && (
                <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-medium bg-indigo-50 text-indigo-600 border border-indigo-100">
                  <ImageIcon className="h-3.5 w-3.5" /> {withEvidence} violation{withEvidence > 1 ? 's' : ''} with evidence
                </span>
              )}
            </div>
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 mt-4">
              <div className="flex items-center gap-2 text-sm">
                <Globe className="h-4 w-4 text-gray-400" />
                <div>
                  <p className="text-xs text-gray-400">IP Address</p>
                  <p className="font-medium text-gray-900 font-mono">{proctoring.ipAddress || '—'}</p>
                </div>
              </div>
              <div className="flex items-center gap-2 text-sm">
                <Monitor className="h-4 w-4 text-gray-400" />
                <div>
                  <p className="text-xs text-gray-400">Device</p>
                  <p className="font-medium text-gray-900">{proctoring.device || proctoring.devicePlatform || '—'}</p>
                </div>
              </div>
              <div className="flex items-center gap-2 text-sm">
                <Timer className="h-4 w-4 text-gray-400" />
                <div>
                  <p className="text-xs text-gray-400">Duration</p>
                  <p className="font-medium text-gray-900">{formatDuration(proctoring.durationSeconds)}</p>
                </div>
              </div>
              <div className="flex items-center gap-2 text-sm">
                {proctoring.totalViolations > 0 ? (
                  <ShieldAlert className="h-4 w-4 text-red-500" />
                ) : (
                  <ShieldCheck className="h-4 w-4 text-emerald-500" />
                )}
                <div>
                  <p className="text-xs text-gray-400">Violations</p>
                  <p className={cn('font-medium', proctoring.totalViolations > 0 ? 'text-red-600' : 'text-emerald-600')}>
                    {proctoring.totalViolations ?? 0}
                  </p>
                </div>
              </div>
            </div>
          </div>

          {violations.length > 0 ? (
            <ViolationsSection violations={violations} />
          ) : (
            <p className="text-sm text-gray-500 flex items-center gap-2 px-6 py-6">
              <ShieldCheck className="h-4 w-4 text-emerald-500" /> No violations recorded for this session.
            </p>
          )}
        </div>
      )}

      {/* Question details with submissions + expected outputs */}
      {report.questions?.length > 0 && (
        <div className="space-y-4">
          <h2 className="text-lg font-semibold text-gray-900 flex items-center gap-2">
            <Code2 className="h-5 w-5 text-indigo-500" />
            Question Details
          </h2>
          {questionSections.map((section) => (
            <div key={section.key} className="space-y-4">
              {questionSections.length > 1 && (
                <div className="flex items-center gap-2.5 pt-1">
                  <span className="px-2.5 py-1 rounded-full text-xs font-bold bg-indigo-50 text-indigo-700 border border-indigo-200">
                    {section.sectionTitle || 'Unsectioned'}
                  </span>
                  <span className="text-xs text-gray-500">
                    {section.questions.length} question{section.questions.length === 1 ? '' : 's'}
                  </span>
                </div>
              )}
              {section.questions.map((q, idx) => (
            <div key={q.questionId} className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden">
              <div className="p-6">
                <div className="flex items-start justify-between mb-3 gap-3">
                  <div className="flex items-center gap-3 flex-wrap">
                    <span className="inline-flex items-center justify-center h-7 w-7 rounded-lg bg-indigo-50 text-indigo-600 text-xs font-bold shrink-0">
                      {idx + 1}
                    </span>
                    <h3 className="font-semibold text-gray-900">{q.questionTitle}</h3>
                    <span className={cn(
                      'px-2 py-0.5 text-xs font-semibold rounded-full border',
                      q.difficulty === 'HARD' ? 'bg-red-50 text-red-600 border-red-200'
                        : q.difficulty === 'MEDIUM' ? 'bg-amber-50 text-amber-700 border-amber-200'
                        : 'bg-emerald-50 text-emerald-700 border-emerald-200'
                    )}>
                      {q.difficulty}
                    </span>
                    {q.marks != null && (
                      <span className="px-2 py-0.5 text-xs font-semibold rounded-full border bg-slate-50 text-slate-600 border-slate-200">
                        {q.marks} marks
                      </span>
                    )}
                  </div>
                  {q.submissionId ? (
                    <div className="flex items-center gap-2 shrink-0">
                      {q.status === 'PASSED' ? (
                        <CheckCircle2 className="h-5 w-5 text-emerald-500" />
                      ) : q.status === 'PARTIAL' ? (
                        <Clock className="h-5 w-5 text-amber-500" />
                      ) : (
                        <XCircle className="h-5 w-5 text-red-500" />
                      )}
                      <span className={cn('text-sm font-bold', q.status === 'PASSED' ? 'text-emerald-600' : q.status === 'PARTIAL' ? 'text-amber-600' : 'text-red-600')}>
                        {q.score?.toFixed(0)}%
                      </span>
                    </div>
                  ) : (
                    <span className="inline-flex items-center gap-1 text-xs font-medium text-gray-400 shrink-0">
                      <XCircle className="h-4 w-4" /> Not attempted
                    </span>
                  )}
                </div>

                {q.description && (
                  <p className="text-sm text-gray-600 whitespace-pre-wrap mb-3">{q.description}</p>
                )}

                {q.submissionId && (
                  <div className="flex flex-wrap gap-x-6 gap-y-1 text-sm text-gray-500 mb-3">
                    <span>Language: <strong className="text-gray-700">{q.language || '—'}</strong></span>
                    <span>Test cases: <strong className="text-gray-700">{q.totalPassed}/{q.totalTestCases}</strong></span>
                    <span>Visible: <strong className="text-gray-700">{q.visibleTestsPassed}</strong></span>
                    <span>Hidden: <strong className="text-gray-700">{q.hiddenTestsPassed}</strong></span>
                  </div>
                )}

                {/* MCQ / multiple-answer / fill-blank: the correct answer is what makes the
                    response verifiable at a glance (selected answer is shown as the
                    submission below). Null for coding questions. */}
                {q.correctAnswer && (
                  <div className="text-sm text-gray-600 mb-3">
                    <span className="text-xs font-semibold uppercase tracking-wide text-gray-400 mr-1.5">Correct answer</span>
                    <span className="font-mono bg-emerald-50 text-emerald-800 px-2 py-0.5 rounded">{q.correctAnswer}</span>
                  </div>
                )}

                <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
                  {q.submissionId && q.sourceCode != null && (
                    <div>
                      <p className="text-xs font-semibold text-gray-500 uppercase tracking-wide mb-1">
                        Submitted Code {q.submittedAt && <span className="text-gray-400 normal-case">· {formatDateTime(q.submittedAt)}</span>}
                      </p>
                      <pre className="bg-slate-900 text-slate-200 rounded-xl p-4 text-xs font-mono overflow-x-auto max-h-72 overflow-y-auto">
                        {q.sourceCode}
                      </pre>
                      {q.error && (
                        <p className="mt-2 text-xs text-red-600 bg-red-50 rounded-lg px-3 py-2 font-mono whitespace-pre-wrap">{q.error}</p>
                      )}
                      {q.output && (
                        <p className="mt-2 text-xs text-gray-600 bg-gray-50 rounded-lg px-3 py-2 font-mono whitespace-pre-wrap">
                          <strong>Output:</strong> {q.output}
                        </p>
          )}
        </div>
      )}

                  {q.expectedTestCases?.length > 0 && (
                    <div>
                      <p className="text-xs font-semibold text-gray-500 uppercase tracking-wide mb-1">Expected Test Cases</p>
<div className="border border-gray-200 rounded-xl overflow-x-auto">
                        <table className="w-full text-xs min-w-[480px]">
                          <thead className="bg-slate-50 border-b border-gray-200">
                            <tr>
                              <th className="text-left px-3 py-2 text-[10px] font-semibold text-gray-500 uppercase">#</th>
                              <th className="text-left px-3 py-2 text-[10px] font-semibold text-gray-500 uppercase">Input</th>
                              <th className="text-left px-3 py-2 text-[10px] font-semibold text-gray-500 uppercase">Expected Output</th>
                              <th className="text-left px-3 py-2 text-[10px] font-semibold text-gray-500 uppercase">Type</th>
                            </tr>
                          </thead>
                          <tbody className="divide-y divide-gray-100">
                            {q.expectedTestCases.map((tc) => (
                              <tr key={tc.testCaseId}>
                                <td className="px-3 py-2 text-gray-500">{tc.testCaseOrder ?? '—'}</td>
                                <td className="px-3 py-2 font-mono text-gray-700 whitespace-pre-wrap max-w-40">{tc.input || '—'}</td>
                                <td className="px-3 py-2 font-mono text-gray-700 whitespace-pre-wrap max-w-40">{tc.expectedOutput || '—'}</td>
                                <td className="px-3 py-2">
                                  {tc.hidden ? (
                                    <span className="inline-flex px-1.5 py-0.5 rounded-full text-[10px] font-semibold bg-indigo-100 text-indigo-700">Hidden</span>
                                  ) : (
                                    <span className="inline-flex px-1.5 py-0.5 rounded-full text-[10px] font-semibold bg-emerald-100 text-emerald-700">Visible</span>
                                  )}
                                </td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      </div>
                    </div>
                  )}
                </div>
              </div>
            </div>
              ))}
            </div>
          ))}
        </div>
      )}

      {/* Code review — the student's request and the instructor's reply. Read from the
          result row rather than the booking, so it stays visible after the booking
          window is cleaned up. Rendered ONCE at report level: it used to sit inside the
          per-question loop, so a report with N questions repeated it N times inside the
          question cards. */}
      {result && (result.studentComment || result.instructorFeedback || result.reviewStatus !== 'PENDING') && (
        <div className="bg-white rounded-xl border border-gray-200 overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100 flex items-center justify-between gap-3">
            <h3 className="text-sm font-semibold text-gray-900 flex items-center gap-2">
              <MessageSquare className="h-4 w-4 text-gray-400" />
              Code Review
            </h3>
            <span className="text-xs font-medium px-2 py-0.5 rounded-full bg-gray-100 text-gray-600">
              {result.reviewStatus === 'REVIEWED' ? 'Reviewed'
                : result.reviewStatus === 'REVIEW_REQUESTED' ? 'Requested'
                : 'Not requested'}
            </span>
          </div>
          <div className="p-6 space-y-4">
            {result.studentComment && (
              <div>
                <p className="text-xs font-semibold uppercase tracking-wide text-indigo-400 mb-1.5">Student comment</p>
                <p className="text-sm text-gray-700 bg-indigo-50 border border-indigo-100 rounded-lg p-3 whitespace-pre-wrap">
                  {result.studentComment}
                </p>
              </div>
            )}
            {result.instructorFeedback && (
              <div>
                <p className="text-xs font-semibold uppercase tracking-wide text-emerald-600 mb-1.5">Instructor feedback</p>
                <p className="text-sm text-gray-700 bg-emerald-50 border border-emerald-100 rounded-lg p-3 whitespace-pre-wrap">
                  {result.instructorFeedback}
                </p>
              </div>
            )}
            {result.reviewStatus === 'REVIEW_REQUESTED' && !result.instructorFeedback && (
              <p className="text-sm text-gray-500">
                The student requested a code review and is waiting for a response.
              </p>
            )}
          </div>
        </div>
      )}
    </div>
  );
}

function ViolationsSection({ violations }) {
  const evidenceCount = violations.filter((v) => hasEvidence(v)).length;

  return (
    <div className="p-6">
      {evidenceCount > 0 && (
        <div className="mb-6 p-4 rounded-xl border border-indigo-100 bg-indigo-50/50">
          <h3 className="text-sm font-semibold text-gray-800 flex items-center gap-2 mb-3">
            <ImageIcon className="h-4 w-4 text-indigo-600" /> Captured Evidence
          </h3>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            {violations.filter((v) => hasEvidence(v)).map((v) => (
              <div key={v.frameId + v.timestamp} className="bg-white rounded-lg border border-gray-200 p-3">
                <div className="flex items-center justify-between gap-2 mb-2">
                  <span className="text-xs font-medium text-gray-700 truncate">{violationLabel(v.violationType)}</span>
                  <SeverityBadge severity={v.severity} />
                </div>
                <p className="text-[11px] text-gray-400 mb-2">{formatDateTime(v.timestamp)}</p>
                <EvidenceImages screenshotData={v.screenshotData} />
              </div>
))}
          </div>
        </div>
      )}

      <div className="flex flex-wrap items-center justify-between gap-2 mb-3">
        <h3 className="text-sm font-semibold text-gray-700">
          All Violations <span className="text-gray-400 font-normal">({violations.length})</span>
        </h3>
      </div>

<div className="border border-gray-200 rounded-xl overflow-x-auto">
        <table className="w-full text-sm min-w-[720px]">
          <thead className="bg-slate-50 border-b border-gray-200">
            <tr>
              <th className="text-left px-4 py-2.5 text-xs font-semibold text-gray-500 uppercase tracking-wide">Time</th>
              <th className="text-left px-4 py-2.5 text-xs font-semibold text-gray-500 uppercase tracking-wide">Type</th>
              <th className="text-left px-4 py-2.5 text-xs font-semibold text-gray-500 uppercase tracking-wide">Severity</th>
              <th className="text-left px-4 py-2.5 text-xs font-semibold text-gray-500 uppercase tracking-wide">Details</th>
              <th className="text-left px-4 py-2.5 text-xs font-semibold text-gray-500 uppercase tracking-wide">Evidence</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-100">
            {violations.map((ev, idx) => {
              const hasEv = hasEvidence(ev);
              return (
                <tr key={idx} className="hover:bg-slate-50/60 transition-colors align-top">
                  <td className="px-4 py-3 text-gray-600 whitespace-nowrap">{formatDateTime(ev.timestamp)}</td>
                  <td className="px-4 py-3">
                    <span className="inline-flex items-center gap-1.5 text-gray-800 font-medium">
                      {ev.severity === 'HIGH' || ev.severity === 'CRITICAL' ? (
                        <AlertTriangle className="h-3.5 w-3.5 text-red-500 shrink-0" />
                      ) : (
                        <AlertTriangle className="h-3.5 w-3.5 text-amber-500 shrink-0" />
                      )}
                      {violationLabel(ev.violationType)}
                    </span>
                    {ev.frameId && (
                      <span className="block text-[11px] text-gray-400 mt-0.5">frame: {ev.frameId}</span>
                    )}
                  </td>
                  <td className="px-4 py-3">
                    <SeverityBadge severity={ev.severity} />
                  </td>
                  <td className="px-4 py-3 text-gray-600">{ev.details || '—'}</td>
                  <td className="px-4 py-3">
                    {hasEv ? (
                      <EvidenceImages screenshotData={ev.screenshotData} layout="row" />
                    ) : (
                      <span className="text-xs text-gray-300">—</span>
                    )}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </div>
  );
}
