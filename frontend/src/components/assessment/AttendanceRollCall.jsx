import { useMemo, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import toast from 'react-hot-toast';
import {
  UserCheck,
  UserX,
  Users,
  Clock,
  Building,
  Hash,
  Landmark,
  GraduationCap,
  PlayCircle,
  BookOpen,
  Lock,
  CheckCircle2,
  ChevronDown,
} from 'lucide-react';
import LoadingSpinner from '../common/LoadingSpinner';
import EmptyState from '../ui/EmptyState';
import {
  getAttendanceOverview,
  markAssessmentAttendance,
} from '../../features/assessment/assessmentService';
import { cn } from '../../lib/utils';
import CourseLevelFilter from '../monitoring/CourseLevelFilter';
import useCourseLevelFilters from '../../pages/Instructor/monitoring/useCourseLevelFilters';

function fmtSlot(value) {
  if (!value) return '—';
  const d = new Date(String(value).replace(' ', 'T'));
  if (isNaN(d.getTime())) return String(value);
  return d.toLocaleString('en-US', {
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
    hour12: true,
  });
}

// Server-derived session lifecycle for a seat (see SessionLifecycle on the backend).
// Labels and tones live here so a card reads the same states the Live Streams panel
// does — one derivation, several views.
const SESSION_STATE_LABELS = {
  SCHEDULED: 'Scheduled',
  AWAITING_ATTENDANCE: 'Waiting to be marked',
  READY_TO_START: 'Cleared to start',
  IN_PROGRESS: 'Exam in progress',
  TEMPORARILY_DISCONNECTED: 'Temporarily disconnected',
  RECONNECTED: 'Reconnected',
  EXITED: 'Student exited',
  TERMINATED: 'Terminated',
  COMPLETED: 'Completed',
  ENDED: 'Session ended',
  REJECTED: 'Rejected',
  INVALIDATED: 'Invalidated',
  EXPIRED: 'Slot expired',
};

const SESSION_STATE_TONE = {
  AWAITING_ATTENDANCE: 'text-amber-700',
  READY_TO_START: 'text-emerald-700',
  IN_PROGRESS: 'text-indigo-600',
  TEMPORARILY_DISCONNECTED: 'text-amber-700',
  RECONNECTED: 'text-emerald-700',
  EXITED: 'text-orange-700',
  TERMINATED: 'text-red-600',
  REJECTED: 'text-red-600',
  INVALIDATED: 'text-red-700',
  COMPLETED: 'text-slate-600',
  EXPIRED: 'text-slate-500',
};

// Sessions that have definitively ended and whose attendance is an immutable audit record.
const ENDED_SESSION_STATES = new Set([
  'COMPLETED',
  'ENDED',
  'TERMINATED',
  'REJECTED',
  'INVALIDATED',
  'EXITED',
  'EXPIRED',
]);

function Avatar({ src, name, className }) {
  if (src) {
    return (
      <img
        src={src.startsWith('http') ? src : `/${src.replace(/^\/+/, '')}`}
        alt={name || 'Student'}
        className={cn('shrink-0 rounded-full object-cover border-2 border-white shadow', className)}
      />
    );
  }
  return (
    <div
      className={cn(
        'flex shrink-0 items-center justify-center rounded-full bg-slate-100',
        className
      )}
    >
      <Users className="h-1/2 w-1/2 text-slate-400" />
    </div>
  );
}

/**
 * Instructor roll-call, living under Live Monitoring.
 *
 * <p>Moved here from the per-assessment page it used to hang off. The old placement forced
 * an instructor into one course at a time to find out who still needed marking; this view
 * defaults to every live seat they own, across every course, and narrows only by Course
 * and Level — Live Monitoring has no per-assessment selector any more.</p>
 *
 * <p>Scope note: this is a real cross-course list, not a course picker that filters one
 * sheet. Each row names its own course, assessment and booked slot, because rows from
 * several papers sit side by side and a bare student name would be ambiguous.</p>
 *
 * <p>Marking is bulk-capable and posts to the per-assessment endpoint using each row's own
 * assessment id — so one "mark all present" across several papers is still validated
 * booking-by-booking against the assessment it belongs to.</p>
 */
export default function AttendanceRollCall() {
  const queryClient = useQueryClient();
  const [pendingBookingId, setPendingBookingId] = useState(null);
  const [dismissedBookingIds, setDismissedBookingIds] = useState(new Set());
  const [showMarked, setShowMarked] = useState(false);

  // Course/level scope is the only filter. The ids are numeric and matched server-side
  // against the caller's own assessments — never against a row's label.
  const courseLevelFilters = useCourseLevelFilters();
  const { courseId, levelId } = courseLevelFilters;

  // isError is destructured separately because this query's failure must never be allowed
  // to fall through to the empty state — "nobody is booked" is the one answer roll call
  // must never give when the truth is that the roster failed to load.
  const {
    data: overview,
    isLoading: loadingOverview,
    isError: overviewError,
    error: overviewErrorDetail,
  } = useQuery({
    queryKey: ['attendance-overview', courseId, levelId],
    queryFn: () => getAttendanceOverview(courseId, levelId),
    refetchInterval: 30000,
    refetchOnWindowFocus: true,
  });

  const markMutation = useMutation({
    mutationFn: async ({ targetAssessmentId, entries }) =>
      markAssessmentAttendance(targetAssessmentId, entries),
    onMutate: ({ entries }) => {
      setPendingBookingId(entries[0]?.bookingId ?? null);
    },
    onSuccess: (_updated, variables) => {
      queryClient.invalidateQueries({ queryKey: ['attendance-overview'] });
      queryClient.invalidateQueries({ queryKey: ['monitor-sessions'] });
      const markedStatus = variables?.entries?.[0]?.status;
      toast.success(
        markedStatus === 'PRESENT' ? 'Marked student Present' : 'Marked student Absent'
      );
    },
    onError: (err, variables) => {
      const failedId = variables?.entries?.[0]?.bookingId;
      if (failedId) {
        setDismissedBookingIds((prev) => {
          const next = new Set(prev);
          next.delete(failedId);
          return next;
        });
      }
      toast.error(err?.response?.data?.message || 'Could not save attendance');
    },
    onSettled: () => setPendingBookingId(null),
  });

  const rows = useMemo(() => overview?.rows ?? [], [overview]);
  const summary = overview?.summary;

  const mark = (row, status) => {
    // Optimistically update attendance status and remove student card from the active roll-call queue
    setDismissedBookingIds((prev) => new Set(prev).add(row.bookingId));
    markMutation.mutate({
      targetAssessmentId: row.assessmentId,
      entries: [{ bookingId: row.bookingId, status }],
    });
  };

  const pendingRows = useMemo(() => {
    return rows.filter((r) => {
      if (dismissedBookingIds.has(r.bookingId)) return false;
      if (r.markedAt != null) return false;
      if (r.status === 'PRESENT') return false;
      if (r.bookingStatus === 'COMPLETED' || r.bookingStatus === 'EXPIRED') return false;
      if (ENDED_SESSION_STATES.has(r.sessionState)) return false;
      return true;
    });
  }, [rows, dismissedBookingIds]);

  const markedRows = useMemo(() => {
    return rows.filter((r) => r.markedAt != null || dismissedBookingIds.has(r.bookingId));
  }, [rows, dismissedBookingIds]);

  const presentCount = useMemo(
    () => rows.filter((r) => r.status === 'PRESENT').length,
    [rows]
  );
  const markedCount = markedRows.length;

  // A failed roster is a distinct state from an empty one, and it must be visible: the
  // instructor's only question on this page is "who still needs marking", so silently
  // rendering "nobody is booked" after a 500 would read as "the session is complete".
  const loading = loadingOverview;
  const rosterError = overviewError;
  const rosterErrorDetail = overviewErrorDetail;

  const renderCard = (row) => {
    const isPresent = row.status === 'PRESENT';
    const isEnded = ENDED_SESSION_STATES.has(row.sessionState);
    const isPending = pendingBookingId === row.bookingId;
    const busy = isPending || markMutation.isPending;
    return (
      <div
        key={`${row.assessmentId ?? 'a'}-${row.bookingId}`}
        className={cn(
          'flex h-full flex-col rounded-2xl border bg-white p-4 transition-colors',
          isPresent ? 'border-emerald-200' : 'border-slate-200'
        )}
      >
        <div className="flex items-start gap-3">
          <Avatar
            src={row.studentPhotoUrl}
            name={row.studentName}
            className="h-11 w-11"
          />
          <div className="min-w-0 flex-1">
            <div className="flex items-start justify-between gap-2">
              <div className="min-w-0">
                <p className="truncate text-sm font-bold text-slate-900">
                  {row.studentName || 'Unknown student'}
                </p>
                <p className="truncate text-xs text-slate-500">{row.studentEmail}</p>
              </div>
              <span
                className={cn(
                  'shrink-0 rounded-full px-2 py-0.5 text-[10px] font-bold uppercase tracking-wide',
                  isPresent
                    ? 'bg-emerald-100 text-emerald-700'
                    : 'bg-rose-50 text-rose-600'
                )}
              >
                {isPresent ? 'Present' : 'Absent'}
              </span>
            </div>
            <div className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1 text-[11px] text-slate-500">
              {row.registrationNumber && (
                <span className="inline-flex items-center gap-1">
                  <Hash className="h-3 w-3" /> {row.registrationNumber}
                </span>
              )}
              {row.department && (
                <span className="inline-flex items-center gap-1">
                  <Landmark className="h-3 w-3" /> {row.department}
                </span>
              )}
              {row.academicYear && (
                <span className="inline-flex items-center gap-1">
                  <GraduationCap className="h-3 w-3" /> {row.academicYear}
                </span>
              )}
            </div>
          </div>
        </div>

        {/* Course / assessment / slot context — rows from several papers sit
            side by side, so every row names its own. */}
        <div className="mt-3 flex flex-wrap items-center gap-x-3 gap-y-1 rounded-lg bg-indigo-50/60 px-2.5 py-1.5 text-[11px] text-indigo-800">
          <span className="inline-flex items-center gap-1 font-semibold">
            <BookOpen className="h-3 w-3" />
            {row.courseTitle || 'Unassigned course'}
          </span>
          <span aria-hidden="true" className="text-indigo-300">|</span>
          <span className="truncate">{row.assessmentTitle}</span>
          {row.slotStart && (
            <>
              <span aria-hidden="true" className="text-indigo-300">|</span>
              <span className="inline-flex items-center gap-1">
                <Clock className="h-3 w-3" />
                {fmtSlot(row.slotStart)}
              </span>
            </>
          )}
          {row.venueName && (
            <>
              <span aria-hidden="true" className="text-indigo-300">|</span>
              <span className="inline-flex items-center gap-1">
                <Building className="h-3 w-3" />
                {row.venueName}
              </span>
            </>
          )}
        </div>

        {row.sessionState ? (
          <p
            className={cn(
              'mt-1.5 inline-flex items-center gap-1 text-[11px] font-semibold',
              SESSION_STATE_TONE[row.sessionState] || 'text-indigo-600',
            )}
          >
            <PlayCircle className="h-3 w-3" />
            {SESSION_STATE_LABELS[row.sessionState] || row.sessionState}
            {row.connectionState === 'DISCONNECTED' &&
              row.sessionState !== 'TEMPORARILY_DISCONNECTED' &&
              ' (no signal)'}
          </p>
        ) : (
          row.sessionStarted && (
            <p className="mt-1.5 inline-flex items-center gap-1 text-[11px] font-semibold text-indigo-600">
              <PlayCircle className="h-3 w-3" />
              Already started the exam
            </p>
          )
        )}

        {isPresent && row.markedByName && (
          <p className="mt-1.5 text-[11px] text-slate-400">
            Marked present by {row.markedByName}
            {row.markedAt ? ` • ${fmtSlot(row.markedAt)}` : ''}
          </p>
        )}

        {isEnded && (
          <p className="mt-1.5 inline-flex items-center gap-1 text-[11px] font-medium text-slate-500">
            <Lock className="h-3 w-3 text-slate-400" />
            Attendance locked (session ended)
          </p>
        )}

        {/* Mark controls — fixed-height, equal-width actions held at the bottom
            of the card, so every card's buttons line up across the grid. */}
        <div className="mt-auto grid grid-cols-2 gap-2 pt-3">
          <button
            type="button"
            onClick={() => mark(row, 'PRESENT')}
            disabled={busy || isEnded || isPresent}
            aria-label={`Mark ${row.studentName || 'student'} present`}
            aria-pressed={isPresent}
            title={isEnded ? 'Attendance locked: session has ended' : undefined}
            className={cn(
              'inline-flex h-10 w-full cursor-pointer items-center justify-center gap-1.5 rounded-xl border text-xs font-bold transition-colors disabled:cursor-not-allowed',
              isPresent
                ? 'border-emerald-600 bg-emerald-600 text-white'
                : 'border-slate-200 bg-white text-slate-500 hover:border-emerald-50 hover:bg-emerald-50 hover:text-emerald-700',
              isEnded && 'opacity-60 cursor-not-allowed'
            )}
          >
            <UserCheck className="h-4 w-4" />
            Present
          </button>
          <button
            type="button"
            onClick={() => mark(row, 'ABSENT')}
            disabled={busy || isEnded || !isPresent}
            aria-label={`Mark ${row.studentName || 'student'} absent`}
            aria-pressed={!isPresent}
            title={isEnded ? 'Attendance locked: session has ended' : undefined}
            className={cn(
              'inline-flex h-10 w-full cursor-pointer items-center justify-center gap-1.5 rounded-xl border text-xs font-bold transition-colors disabled:cursor-not-allowed',
              !isPresent
                ? 'border-rose-600 bg-rose-600 text-white'
                : 'border-slate-200 bg-white text-slate-500 hover:border-rose-50 hover:bg-rose-50 hover:text-rose-700',
              isEnded && 'opacity-60 cursor-not-allowed'
            )}
          >
            <UserX className="h-4 w-4" />
            Absent
          </button>
        </div>
      </div>
    );
  };

  return (
    <div className="space-y-4">
      {/* ── Scope: Course + Level only — no per-assessment selector ── */}
      <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
        <div className="flex flex-wrap items-end gap-3">
          <CourseLevelFilter filters={courseLevelFilters} />

          {summary && (
            <div className="rounded-xl bg-gray-50 px-4 py-2 ring-1 ring-inset ring-gray-200">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-gray-500">
                In selected scope
              </p>
              <p className="text-sm font-bold text-gray-900">
                {presentCount} of {rows.length} present
              </p>
            </div>
          )}
        </div>
      </div>

      {loading && <LoadingSpinner message="Loading roll-call..." />}

      {rosterError && (
        <div className="rounded-2xl border border-rose-200 bg-rose-50 p-5 text-sm text-rose-800">
          <p className="font-semibold">
            Could not load the roll call — this is a loading failure, not an empty roll call.
          </p>
          <p className="mt-1">
            {rosterErrorDetail?.response?.data?.message ||
              'Retrying automatically every 30 seconds.'}
          </p>
        </div>
      )}

      {!rosterError && !loading && rows.length === 0 && (
        <EmptyState
          icon={Users}
          title="Nobody is booked yet"
          description="No student currently holds a live seat in the selected scope. Students appear here as soon as they book a slot, and are ABSENT until you mark them."
        />
      )}

      {!loading && rows.length > 0 && (
        <div className="space-y-4">
          {/* Progress */}
          <div className="rounded-2xl border border-slate-200 bg-white p-5">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <p className="text-sm font-semibold text-slate-900">
                  {markedCount} of {rows.length} marked
                </p>
                <p className="mt-0.5 text-xs text-slate-500">
                  {pendingRows.length > 0
                    ? `${pendingRows.length} remaining to be marked`
                    : 'All students marked'}{' '}
                  • {presentCount} Present • {Math.max(0, markedCount - presentCount)} Absent
                </p>
              </div>
            </div>

            <div className="mt-4 h-2 w-full overflow-hidden rounded-full bg-slate-100">
              <div
                className="h-full rounded-full bg-emerald-500 transition-all duration-500"
                style={{ width: rows.length ? `${(markedCount / rows.length) * 100}%` : '0%' }}
              />
            </div>
          </div>

          {/* Roll-call cards for pending students */}
          {pendingRows.length > 0 ? (
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-3">
              {pendingRows.map(renderCard)}
            </div>
          ) : (
            <div className="rounded-2xl border border-emerald-200 bg-emerald-50/60 p-8 text-center">
              <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-emerald-100 text-emerald-700">
                <CheckCircle2 className="h-6 w-6" />
              </div>
              <h3 className="mt-3 text-base font-bold text-slate-900">Roll Call Completed</h3>
              <p className="mt-1 text-sm text-slate-600">
                All {rows.length} booked students in this scope have been marked.
              </p>
              <div className="mt-4 flex justify-center gap-4 text-xs font-semibold">
                <span className="inline-flex items-center gap-1.5 text-emerald-700">
                  <span className="h-2 w-2 rounded-full bg-emerald-600" />
                  {presentCount} Present
                </span>
                <span className="inline-flex items-center gap-1.5 text-rose-600">
                  <span className="h-2 w-2 rounded-full bg-rose-500" />
                  {Math.max(0, markedCount - presentCount)} Absent
                </span>
              </div>
            </div>
          )}

          {/* Collapsible section for already marked students */}
          {markedRows.length > 0 && (
            <div className="pt-2">
              <button
                type="button"
                onClick={() => setShowMarked((prev) => !prev)}
                className="inline-flex items-center gap-1.5 text-xs font-semibold text-indigo-600 hover:text-indigo-800 transition-colors cursor-pointer"
              >
                <ChevronDown className={cn('h-4 w-4 transition-transform', showMarked && 'rotate-180')} />
                {showMarked ? 'Hide marked students' : `Show marked students (${markedRows.length})`}
              </button>

              {showMarked && (
                <div className="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-3">
                  {markedRows.map(renderCard)}
                </div>
              )}
            </div>
          )}
        </div>
      )}
    </div>
  );
}