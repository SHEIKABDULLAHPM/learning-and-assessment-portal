import { useMemo, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import toast from 'react-hot-toast';
import {
  UserCheck,
  Users,
  Clock,
  Building,
  Hash,
  Landmark,
  GraduationCap,
  Check,
  PlayCircle,
  BookOpen,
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
      // Only the row being touched goes into a pending state; the sheet stays readable so
      // the instructor can keep marking down the list while a request is in flight.
      setPendingBookingId(entries[0]?.bookingId ?? null);
    },
    onSuccess: (updated, variables) => {
      // The overview is the only half of this view — refresh it so the cross-course
      // totals and this instructor's marks cannot drift apart. Launch gating reads
      // live sessions, so refresh those too: a fresh PRESENT must unlock launch
      // without waiting for the next poll.
      //
      // The list is a QUEUE of students still waiting to be marked, so a seat
      // that has just been marked Present must LEAVE it. The server drops it on
      // the next read; dropping it from the cached list as well makes the
      // disappearance instant, without waiting for that round trip.
      const markedBookingIds = new Set(
        (variables?.entries || [])
          .filter((e) => e.status === 'PRESENT')
          .map((e) => e.bookingId)
      );
      if (markedBookingIds.size > 0) {
        queryClient.setQueryData(
          ['attendance-overview', courseId, levelId],
          (previous) => {
            if (!previous?.rows) return previous;
            return {
              ...previous,
              rows: previous.rows.filter((r) => !markedBookingIds.has(r.bookingId)),
            };
          }
        );
      }
      queryClient.invalidateQueries({ queryKey: ['attendance-overview'] });
      queryClient.invalidateQueries({ queryKey: ['monitor-sessions'] });
      toast.success(
        updated?.summary
          ? `Attendance saved — ${updated.summary.present} of ${updated.summary.total} present`
          : 'Attendance saved'
      );
    },
    onError: (err) => {
      toast.error(err?.response?.data?.message || 'Could not save attendance');
    },
    onSettled: () => setPendingBookingId(null),
  });

  const rows = useMemo(() => overview?.rows ?? [], [overview]);
  const summary = overview?.summary;

  // The rows are the PENDING queue (a student the instructor has already marked
  // Present has left the list), so the "x of y" figures come from the server's
  // scope summary — y is every seat in the roll call, not the number of rows
  // still waiting.
  const presentCount = summary?.present ?? 0;
  const totalCount = summary?.total ?? rows.length;
  const pendingCount = summary?.absent ?? rows.length;

  const mark = (row, status) => {
    markMutation.mutate({
      targetAssessmentId: row.assessmentId,
      entries: [{ bookingId: row.bookingId, status }],
    });
  };

  const markAllPresent = () => {
    // Grouped by assessment because the endpoint validates each booking against the
    // assessment it belongs to; one request cannot span two papers.
    const byAssessment = new Map();
    for (const row of rows) {
      const key = row.assessmentId;
      if (!key) continue;
      if (!byAssessment.has(key)) byAssessment.set(key, []);
      byAssessment.get(key).push({ bookingId: row.bookingId, status: 'PRESENT' });
    }
    if (rows.length === 0) {
      toast('Nobody is waiting to be marked present', { icon: '👌' });
      return;
    }
    for (const [targetAssessmentId, entries] of byAssessment) {
      markMutation.mutate({ targetAssessmentId: String(targetAssessmentId), entries });
    }
  };

  // A failed roster is a distinct state from an empty one, and it must be visible: the
  // instructor's only question on this page is "who still needs marking", so silently
  // rendering "nobody is booked" after a 500 would read as "the session is complete".
  const loading = loadingOverview;
  const rosterError = overviewError;
  const rosterErrorDetail = overviewErrorDetail;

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
                {presentCount} of {totalCount} present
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
          title={presentCount > 0 ? 'Everyone here has been marked present' : 'Nobody is waiting to be marked'}
          description={
            presentCount > 0
              ? `All ${presentCount} student(s) in this scope are marked present and have left the roll call. A student appears here as soon as they book a slot, and leaves it the moment you mark them present.`
              : 'No student currently holds a seat in the selected scope. Students appear here as soon as they book a slot, and are ABSENT until you mark them present.'
          }
        />
      )}

      {!loading && rows.length > 0 && (
        <div className="space-y-4">
          {/* Progress */}
          <div className="rounded-2xl border border-slate-200 bg-white p-5">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <p className="text-sm font-semibold text-slate-900">
                  {presentCount} of {totalCount} marked present
                </p>
                <p className="mt-0.5 text-xs text-slate-500">
                  {pendingCount} still waiting to be marked — they cannot launch the
                  assessment until you mark them present.
                </p>
              </div>
              <button
                type="button"
                onClick={markAllPresent}
                disabled={markMutation.isPending}
                className="inline-flex cursor-pointer items-center gap-2 rounded-xl bg-emerald-600 px-4 py-2 text-xs font-bold text-white transition-colors hover:bg-emerald-700 disabled:opacity-60"
              >
                <Check className="h-3.5 w-3.5" />
                Mark all present
              </button>
            </div>

            <div className="mt-4 h-2 w-full overflow-hidden rounded-full bg-slate-100">
              <div
                className="h-full rounded-full bg-emerald-500 transition-all duration-500"
                style={{ width: totalCount ? `${(presentCount / totalCount) * 100}%` : '0%' }}
              />
            </div>
          </div>

          {/* Roll-call cards — one seat per card in a responsive grid, with the
              Present/Absent actions pinned to the bottom (mt-auto) so a long course or
              assessment line cannot push a row's buttons out of line with its neighbours.
              Everything the horizontal row carried is still here: identity,
              registration/department/year, the course·assessment·slot·venue context,
              the started flag and who marked it. */}
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {rows.map((row) => {
              const isPresent = row.status === 'PRESENT';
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
                          {isPresent ? 'Present' : 'Not marked'}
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
                    // Server-derived lifecycle: the SAME value Live Streams renders for
                    // this student, so the roll-call and the monitor cannot disagree
                    // about whether a seat is waiting, running, disconnected or gone.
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

                  {/* Mark control — the list is a QUEUE of students still waiting to be
                      marked, and a student is ABSENT until the instructor marks them
                      present. So the only action on a card is "mark present": it clears
                      them from the queue and unlocks their launch. The separate
                      "mark absent" button is gone because every row here IS absent —
                      it was only ever reachable for a student who had already been
                      marked present, and those students are no longer listed. */}
                  <div className="mt-auto pt-3">
                    <button
                      type="button"
                      onClick={() => mark(row, 'PRESENT')}
                      disabled={busy || isPresent}
                      aria-label={`Mark ${row.studentName || 'student'} present`}
                      aria-pressed={isPresent}
                      className={cn(
                        'inline-flex h-10 w-full cursor-pointer items-center justify-center gap-1.5 rounded-xl border text-xs font-bold transition-colors disabled:cursor-not-allowed',
                        isPresent
                          ? 'border-emerald-600 bg-emerald-600 text-white'
                          : 'border-slate-200 bg-white text-slate-500 hover:border-emerald-50 hover:bg-emerald-50 hover:text-emerald-700'
                      )}
                    >
                      <UserCheck className="h-4 w-4" />
                      Mark present
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}