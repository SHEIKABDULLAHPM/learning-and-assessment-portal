import {
  cancelStudentBooking,
  createBookingForStudent,
  getAvailableSlotsForBooking,
  getSlotBookedStudents,
  removeStudentBooking,
  rescheduleBookingForStudent,
} from '../../../features/assessment/assessmentService';
import { useSearchParams } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { useMemo, useState } from 'react';
import { Users, CalendarDays, Clock, Layers, XCircle, Trash2, RefreshCw, FileSearch, CalendarPlus, MoveRight, X } from 'lucide-react';
import PageHeader from '../../../components/common/PageHeader';
import LoadingSpinner from '../../../components/common/LoadingSpinner';
import EmptyState from '../../../components/ui/EmptyState';
import Badge from '../../../components/ui/Badge';
import ConfirmDialog from '../../../components/common/ConfirmDialog';
import CourseLevelFilter from '../../../components/monitoring/CourseLevelFilter';
import useCourseLevelFilters from './useCourseLevelFilters';
import toast from 'react-hot-toast';
import { formatISTDateTime, formatISTTimeRange } from '../../../lib/utils';

const ACTIVE_STATUSES = ['BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS'];

const STATUS_BADGE = {
  BOOKED: { variant: 'blue', label: 'Booked' },
  CONFIRMED: { variant: 'indigo', label: 'Confirmed' },
  CHECKED_IN: { variant: 'amber', label: 'Checked In' },
  IN_PROGRESS: { variant: 'amber', label: 'In Progress' },
  COMPLETED: { variant: 'green', label: 'Completed' },
  EXPIRED: { variant: 'gray', label: 'Expired' },
  CANCELLED: { variant: 'red', label: 'Cancelled' },
  REJECTED: { variant: 'red', label: 'Rejected' },
  CREATED: { variant: 'blue', label: 'Attempt Created' },
  ELIGIBLE: { variant: 'blue', label: 'Eligible' },
  STARTED: { variant: 'amber', label: 'Exam Started' },
  SUBMITTED: { variant: 'indigo', label: 'Submitted' },
  EVALUATING: { variant: 'indigo', label: 'Evaluating' },
  ABANDONED: { variant: 'gray', label: 'Abandoned' },
  TERMINATED: { variant: 'red', label: 'Terminated' },
  INVALIDATED: { variant: 'red', label: 'Invalidated' },
};

// Server-derived session lifecycle — the SAME derivation Live Streams and the
// Assessment Attendance roll call render (see SessionLifecycle on the backend), so
// this roster can never claim "In progress" for a student who has already exited,
// been terminated or gone silent. The booking badge above it stays the booking's own
// lifecycle; this one is what the candidate's proctoring session is actually doing.
const SESSION_STATE_BADGE = {
  SCHEDULED: { variant: 'gray', label: 'Scheduled' },
  AWAITING_ATTENDANCE: { variant: 'amber', label: 'Awaiting attendance' },
  READY_TO_START: { variant: 'green', label: 'Ready to start' },
  IN_PROGRESS: { variant: 'blue', label: 'In progress' },
  TEMPORARILY_DISCONNECTED: { variant: 'amber', label: 'Temporarily disconnected' },
  RECONNECTED: { variant: 'green', label: 'Reconnected' },
  EXITED: { variant: 'red', label: 'Student exited' },
  TERMINATED: { variant: 'red', label: 'Terminated' },
  REJECTED: { variant: 'red', label: 'Rejected' },
  COMPLETED: { variant: 'green', label: 'Completed' },
  ENDED: { variant: 'gray', label: 'Ended' },
  INVALIDATED: { variant: 'red', label: 'Invalidated' },
  EXPIRED: { variant: 'gray', label: 'Slot expired' },
};

function fmtDate(value) {
  if (!value) return '—';
  const [y, m, day] = String(value).split('T')[0].split('-');
  if (!y || !m || !day) return String(value);
  return `${day}/${m}/${y}`;
}

function fmtTimeRange(start, end) {
  // Shared 12-hour helper — a slot is never rendered as "14:30 – 15:30".
  return formatISTTimeRange(start, end);
}

/**
 * The shared slot picker behind both staff booking actions (create / move).
 *
 * <p>Slots arrive from the STUDENT's own availability query, so every row here is one the
 * named student could actually take — the picker never offers a window the student would be
 * refused. An empty list with no error is a real answer ("nothing they can sit"), not a
 * loading state.</p>
 */
function SlotDialog({
  open,
  title,
  description,
  eyebrow,
  slots,
  isLoading,
  isError,
  errorDetail,
  hasTarget = true,
  selectedSlotId,
  onClose,
  onConfirm,
  confirmLabel,
  pending,
  children,
}) {
  if (!open) return null;
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4">
      <div
        className="absolute inset-0 bg-gray-900/40 backdrop-blur-[2px]"
        onClick={onClose}
        aria-hidden="true"
      />
      <div
        role="dialog"
        aria-modal="true"
        aria-label={title}
        className="relative w-full max-w-xl overflow-hidden rounded-2xl border border-gray-200 bg-white shadow-2xl"
      >
        <div className="flex items-start justify-between gap-4 border-b border-gray-100 px-6 py-4">
          <div>
            <p className="text-[11px] font-bold uppercase tracking-widest text-indigo-500">{eyebrow}</p>
            <h2 className="mt-1 text-base font-semibold text-gray-900">{title}</h2>
            <p className="mt-1 text-xs text-gray-500">{description}</p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close"
            className="rounded-lg p-1.5 text-gray-400 transition-colors hover:bg-gray-100 hover:text-gray-600"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="max-h-[55vh] overflow-y-auto px-6 py-4">{children}</div>

        {isLoading ? (
          <p className="px-6 pb-4 text-xs text-gray-500">Loading available slots…</p>
        ) : isError ? (
          <p className="px-6 pb-4 text-xs text-rose-600">
            {errorDetail?.response?.data?.message || "Could not load the student's availability. Close and try again."}
          </p>
        ) : !hasTarget ? (
          <p className="px-6 pb-4 text-xs text-gray-500">
            Enter a student email above and click &quot;Show slots&quot; to view available time windows.
          </p>
        ) : slots.length === 0 ? (
          <p className="px-6 pb-4 text-xs text-gray-500">
            No slot this student can take right now — every window is full, closed, not yet
            open, already overlapping, or not eligible for this assessment.
          </p>
        ) : null}

        <div className="flex items-center justify-end gap-3 border-t border-gray-100 bg-gray-50 px-6 py-4">
          <button
            type="button"
            onClick={onClose}
            className="rounded-xl border border-gray-200 bg-white px-4 py-2 text-xs font-semibold text-gray-600 transition-colors hover:bg-gray-50"
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={onConfirm}
            disabled={!selectedSlotId || pending}
            className="rounded-xl bg-indigo-600 px-4 py-2 text-xs font-semibold text-white transition-colors hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-50"
          >
            {pending ? 'Working…' : confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
}

/** One selectable window in the picker: date, time range, duration, seats left. */
function SlotOption({ slot, selected, onSelect }) {
  const remaining = Number.isFinite(slot.remainingCapacity) ? slot.remainingCapacity : null;
  return (
    <button
      type="button"
      onClick={() => onSelect(slot.slotId)}
      aria-pressed={selected}
      className={`mb-2 flex w-full items-center justify-between gap-3 rounded-xl border px-4 py-3 text-left transition-colors last:mb-0 ${
        selected
          ? 'border-indigo-500 bg-indigo-50 ring-1 ring-indigo-500'
          : 'border-gray-200 bg-white hover:border-indigo-200 hover:bg-indigo-50/40'
      }`}
    >
      <span className="min-w-0">
        <span className="block text-sm font-semibold text-gray-900">
          {fmtDate(slot.startDateTime)} · {fmtTimeRange(slot.startDateTime, slot.endDateTime)}
        </span>
        <span className="mt-0.5 block text-xs text-gray-500">
          {slot.durationMinutes ? `${slot.durationMinutes} min` : '—'}
          {slot.venueName ? ` · ${slot.venueName}` : ''}
        </span>
      </span>
      <span className="shrink-0 text-right">
        <span
          className={`block text-xs font-bold ${
            remaining === null
              ? 'text-gray-400'
              : remaining > 5
                ? 'text-emerald-600'
                : remaining > 0
                  ? 'text-amber-600'
                  : 'text-rose-600'
          }`}
        >
          {remaining === null ? '—' : `${remaining} left`}
        </span>
        <span className="mt-0.5 block text-[11px] uppercase tracking-wide text-gray-400">
          {selected ? 'Selected' : 'Select'}
        </span>
      </span>
    </button>
  );
}

/**
 * Live Monitoring → "Slot Booked Students": every seat across the assessments the
 * caller may see, filterable by course and level, with cancel/remove per booking.
 *
 * <p>Scope and filtering are server-side. Course/level arrive here as NUMERIC ids from
 * {@link CourseLevelFilter} and are passed straight into the query — the earlier version
 * built its options from booking *titles* and sent those, so the backend either 400'd on
 * a non-numeric value or matched no row at all.</p>
 *
 * <p>Reads are polled every 30s; cancel/remove are the only writes and each posts to the
 * booking's own assessment id (the row's, never the URL's — this page legitimately lists
 * bookings from several assessments at once).</p>
 */
export default function SlotBookedStudentsPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const queryClient = useQueryClient();
  const [confirm, setConfirm] = useState(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [createTarget, setCreateTarget] = useState(null);
  const [createEmail, setCreateEmail] = useState('');
  const [createAssessmentId, setCreateAssessmentId] = useState('');
  const [moveTarget, setMoveTarget] = useState(null);
  const [chosenSlotId, setChosenSlotId] = useState(null);

  const assessmentId = searchParams.get('assessmentId') || '';
  // A booking always belongs to ONE assessment: the URL filter when one is applied,
  // otherwise the assessment chosen inside the create dialog. This is what lets
  // "Book a student" work on the unfiltered roster instead of demanding a filter first.
  const createAssessment = assessmentId || createAssessmentId;
  const filters = useCourseLevelFilters({
    initialCourseId: searchParams.get('courseId') || '',
    initialLevelId: searchParams.get('levelId') || '',
  });

  const { courseId, levelId, courses, levels, isLoading: loadingFilters } = filters;

  const {
    data,
    isLoading,
    isError,
    refetch,
  } = useQuery({
    queryKey: ['slot-booked-students', assessmentId, courseId, levelId],
    queryFn: () => getSlotBookedStudents(assessmentId, courseId, levelId),
    refetchInterval: 30000,
    refetchOnWindowFocus: true,
    // Retry forever would hide the failure; one page-level error card with a Retry
    // button is the honest answer when the roster cannot be loaded.
    retry: 1,
  });

  const writeUrlFilter = (next) => {
    setSearchParams(
      (prev) => {
        const merged = new URLSearchParams(prev);
        for (const [key, value] of Object.entries(next)) {
          if (value) merged.set(key, String(value));
          else merged.delete(key);
        }
        return merged;
      },
      { replace: true }
    );
  };

  const onCourseChange = (value) => {
    filters.setCourseId(value);
    writeUrlFilter({ courseId: value, levelId: '' });
  };

  const onLevelChange = (value) => {
    filters.setLevelId(value);
    writeUrlFilter({ levelId: value });
  };

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['slot-booked-students'] });
    queryClient.invalidateQueries({ queryKey: ['assessment-results'] });
    queryClient.invalidateQueries({ queryKey: ['monitoring-results'] });
    queryClient.invalidateQueries({ queryKey: ['attendance-overview'] });
    queryClient.invalidateQueries({ queryKey: ['booking-available-slots'] });
    queryClient.invalidateQueries({ queryKey: ['level-assessment'] });
    queryClient.invalidateQueries({ queryKey: ['course-levels'] });
    queryClient.invalidateQueries({ queryKey: ['bookable-slots'] });
    queryClient.invalidateQueries({ queryKey: ['my-courses'] });
  };

  const bookings = useMemo(() => data?.bookings ?? [], [data]);
  const context = useMemo(() => data?.context ?? {}, [data]);
  // The scoped assessment list — the only source for an assessment target when the
  // roster is unfiltered (the URL filter is absent, and the server may hold several).
  const scopedAssessments = useMemo(() => context.assessments ?? [], [context]);

  const cancelMut = useMutation({
    mutationFn: (booking) => cancelStudentBooking(booking.assessmentId, booking.bookingId),
    onSuccess: (res, booking) => {
      toast.success(
        `Booking cancelled for ${res?.studentName || booking?.studentName || 'the student'}. The seat has been released.`
      );
      setConfirm(null);
      invalidate();
    },
    onError: (err) => toast.error(err?.response?.data?.message || 'Could not cancel the booking'),
  });

  const removeMut = useMutation({
    mutationFn: (booking) => removeStudentBooking(booking.assessmentId, booking.bookingId),
    onSuccess: () => {
      toast.success('Booking removed. The seat has been released.');
      setConfirm(null);
      invalidate();
    },
    onError: (err) => toast.error(err?.response?.data?.message || 'Could not remove the booking'),
  });

  // Availability is the STUDENT's own query: fetching it by their id (a roster row) or
  // their email (a student who does not hold a booking yet) returns the same window list.
  const {
    data: createSlots,
    isLoading: createSlotsLoading,
    isError: createSlotsError,
    error: createSlotsErrorDetail,
  } = useQuery({
    queryKey: ['booking-available-slots', createAssessment, 'email', createTarget?.studentEmail],
    queryFn: () => getAvailableSlotsForBooking(createAssessment, { studentEmail: createTarget.studentEmail }),
    enabled: Boolean(createOpen && createTarget?.studentEmail && createAssessment),
    retry: 1,
  });

  const {
    data: moveSlots,
    isLoading: moveSlotsLoading,
    isError: moveSlotsError,
    error: moveSlotsErrorDetail,
  } = useQuery({
    queryKey: ['booking-available-slots', moveTarget?.assessmentId, 'id', moveTarget?.studentId],
    queryFn: () => getAvailableSlotsForBooking(moveTarget.assessmentId, { studentId: moveTarget.studentId }),
    enabled: Boolean(moveTarget?.assessmentId && moveTarget?.studentId != null),
    retry: 1,
  });

  const createMut = useMutation({
    mutationFn: (vars) => createBookingForStudent(vars.assessmentId, {
      studentEmail: vars.studentEmail,
      slotId: vars.slotId,
    }),
    onSuccess: (res, vars) => {
      toast.success(
        res?.message ||
          `Booking created${vars?.studentEmail ? ` for ${vars.studentEmail}` : ''}. The seat is reserved.`
      );
      closeCreate();
      invalidate();
    },
    onError: (err) => toast.error(err?.response?.data?.message || 'Could not create the booking'),
  });

  const moveMut = useMutation({
    mutationFn: (vars) => rescheduleBookingForStudent(vars.assessmentId, vars.bookingId, vars.slotId),
    onSuccess: (res) => {
      const label = res?.slotStartDateTime
        ? `${fmtDate(res.slotStartDateTime)} · ${fmtTimeRange(res.slotStartDateTime, res.slotEndDateTime)}`
        : 'the new slot';
      toast.success(res?.changed === false ? 'That booking is already on that slot.' : `Booking moved to ${label}.`);
      setMoveTarget(null);
      setChosenSlotId(null);
      invalidate();
    },
    onError: (err) => toast.error(err?.response?.data?.message || 'Could not move the booking'),
  });

  const openCreate = () => {
    setCreateEmail('');
    setCreateTarget(null);
    setChosenSlotId(null);
    // With no assessment filter applied, preselect the only assessment in scope (the
    // common single-assessment case) and leave the picker for the multi-assessment one.
    setCreateAssessmentId(
      assessmentId ? '' : scopedAssessments.length === 1 ? String(scopedAssessments[0].assessmentId) : ''
    );
    setCreateOpen(true);
  };

  const closeCreate = () => {
    setCreateOpen(false);
    setCreateTarget(null);
    setChosenSlotId(null);
    setCreateAssessmentId('');
  };

  const openMove = (booking) => {
    setChosenSlotId(null);
    setMoveTarget(booking);
  };

  const closeMove = () => {
    setMoveTarget(null);
    setChosenSlotId(null);
  };

  const activeCount = useMemo(
    () => bookings.filter((b) => ACTIVE_STATUSES.includes(b.status)).length,
    [bookings]
  );

  const hasFilters = Boolean(courseId || levelId || assessmentId);

  if (isLoading) {
    return <LoadingSpinner message="Loading booked students..." className="h-64" />;
  }

  if (isError) {
    return (
      <div className="space-y-6 animate-fadeIn">
        <PageHeader
          variant="hero"
          backTo="/instructor/monitoring"
          eyebrow="Live Monitoring"
          icon={Users}
          title="Slot Booked Students"
          subtitle="Students who have booked assessments — across all courses and levels."
        />
        <div className="rounded-2xl border border-rose-200 bg-rose-50 p-6 text-center">
          <p className="text-sm font-semibold text-rose-800">
            Could not load the booked students — this is a loading failure, not an empty list.
          </p>
          <p className="mt-1 text-xs text-rose-600">
            Retrying automatically every 30 seconds.
          </p>
          <button
            type="button"
            onClick={() => refetch()}
            className="mt-4 inline-flex items-center gap-2 rounded-xl bg-rose-600 px-4 py-2 text-xs font-bold text-white transition-colors hover:bg-rose-700"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Try again
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-6 animate-fadeIn">
      <PageHeader
        variant="hero"
        backTo="/instructor/monitoring"
        eyebrow="Live Monitoring"
        icon={Users}
        title="Slot Booked Students"
        subtitle="Students who have booked assessments — across all courses and levels. Use filters to narrow the view."
      />

      <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
        <CourseLevelFilter
          courses={courses}
          levels={levels}
          courseId={courseId}
          levelId={levelId}
          onCourseChange={onCourseChange}
          onLevelChange={onLevelChange}
          isLoading={loadingFilters}
        />
        {assessmentId ? (
          <p className="mt-3 flex items-center gap-1.5 text-xs text-gray-500">
            <FileSearch className="h-3.5 w-3.5 text-indigo-500" />
            Showing one assessment only.{' '}
            <button
              type="button"
              className="font-semibold text-indigo-600 hover:text-indigo-700"
              onClick={() => writeUrlFilter({ assessmentId: '' })}
            >
              Clear
            </button>
          </p>
        ) : null}
      </div>

      <div className="flex items-center justify-between">
        <span className="text-sm text-gray-500">
          {activeCount} active · {bookings.length} total
          {context.assessmentCount > 1 ? ` across ${context.assessmentCount} assessments` : ''}
        </span>
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={openCreate}
            disabled={!assessmentId && scopedAssessments.length === 0}
            title={
              !assessmentId && scopedAssessments.length === 0
                ? 'No assessment in scope — book from an assessment-scoped view'
                : assessmentId
                  ? 'Place a booking for a student who does not have one yet'
                  : 'Place a booking — pick the assessment in the dialog'
            }
            className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-3.5 py-2 text-xs font-semibold text-white shadow-sm transition-colors hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-50"
          >
            <CalendarPlus className="h-3.5 w-3.5" />
            Book a student
          </button>
          <button
            type="button"
            onClick={() => refetch()}
            className="inline-flex items-center gap-2 px-3 py-1.5 text-xs font-medium text-indigo-600 hover:text-indigo-700 hover:bg-indigo-50 rounded-lg transition-colors"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Refresh
          </button>
        </div>
      </div>

      {bookings.length === 0 ? (
        <EmptyState
          icon={Users}
          title={hasFilters ? 'No bookings match these filters' : 'No bookings yet'}
          description={
            hasFilters
              ? 'No student currently holds a live seat on these courses/levels. Clear the filters to see every booking you have access to.'
              : 'No student has booked any assessment yet. Students can book slots after enrolling in a course and level.'
          }
        />
      ) : null}

      {bookings.length > 0 && (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-gray-200">
              <thead className="bg-gray-50">
                <tr>
                  <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wide">Student</th>
                  <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wide">Assessment</th>
                  <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wide">Course</th>
                  <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wide">Level</th>
                  <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wide">Slot Date</th>
                  <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wide">Slot Time</th>
                  <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wide">Status</th>
                  <th className="px-5 py-3 text-right text-xs font-semibold text-gray-500 uppercase tracking-wide">Booked At</th>
                  <th className="px-5 py-3 text-right text-xs font-semibold text-gray-500 uppercase tracking-wide">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-100">
                {bookings.map((b) => {
                  const st = STATUS_BADGE[b.status] || STATUS_BADGE.BOOKED;
                  // Move/cancel are lifecycle actions on a LIVE seat (the backend
                  // refuses anything else), but the controls still render on every
                  // booked row — a visible, explained control beats a cell that looks
                  // like the CRUD vanished.
                  const isActive = ACTIVE_STATUSES.includes(b.status);
                  const heldReason = `Only a live booking can be moved, cancelled or removed — this one is ${st.label.toLowerCase()}.`;
                  return (
                    <tr
                      key={`${b.assessmentId}-${b.bookingId ?? b.attemptId ?? b.studentId}`}
                      className="hover:bg-gray-50/70 transition-colors"
                    >
                      <td className="px-5 py-3.5">
                        <div className="flex items-center gap-3">
                          <div className="h-8 w-8 rounded-full bg-indigo-50 flex items-center justify-center text-xs font-bold text-indigo-600">
                            {(b.studentName || '?').slice(0, 1).toUpperCase()}
                          </div>
                          <div>
                            <p className="text-sm font-semibold text-gray-900">{b.studentName}</p>
                            <p className="text-xs text-gray-500">{b.studentEmail}</p>
                          </div>
                        </div>
                      </td>
                      <td className="px-5 py-3.5">
                        <p className="text-sm text-gray-700">{b.assessmentTitle || '—'}</p>
                        {b.venueName ? (
                          <p className="text-xs text-gray-400">{b.venueName}</p>
                        ) : null}
                      </td>
                      <td className="px-5 py-3.5">
                        <span className="inline-flex items-center gap-1.5 text-sm text-gray-700">
                          {b.courseTitle || '—'}
                        </span>
                      </td>
                      <td className="px-5 py-3.5">
                        <span className="inline-flex items-center gap-1.5 text-sm text-gray-700">
                          <Layers className="h-4 w-4 text-gray-400" />
                          {b.levelNumber != null ? `L${b.levelNumber} · ` : ''}
                          {b.levelTitle || '—'}
                        </span>
                      </td>
                      <td className="px-5 py-3.5">
                        <span className="inline-flex items-center gap-1.5 text-sm text-gray-700">
                          <CalendarDays className="h-4 w-4 text-gray-400" />
                          {fmtDate(b.slotStartDateTime || b.slotDate)}
                        </span>
                      </td>
                      <td className="px-5 py-3.5">
                        <span className="inline-flex items-center gap-1.5 text-sm text-gray-700">
                          <Clock className="h-4 w-4 text-gray-400" />
                          {fmtTimeRange(b.slotStartDateTime, b.slotEndDateTime)}
                        </span>
                      </td>
                      <td className="px-5 py-3.5">
                        <Badge variant={st.variant}>{st.label}</Badge>
                        {SESSION_STATE_BADGE[b.sessionState] && (
                          <span className="mt-1 block" title="Candidate session state">
                            <Badge variant={SESSION_STATE_BADGE[b.sessionState].variant}>
                              {SESSION_STATE_BADGE[b.sessionState].label}
                            </Badge>
                          </span>
                        )}
                      </td>
                      <td className="px-5 py-3.5 text-right text-xs text-gray-500 whitespace-nowrap">
                        {b.bookedAt ? formatISTDateTime(b.bookedAt, { hour12: true, hour: 'numeric' }) : '—'}
                      </td>
                      <td className="px-5 py-3.5 text-right whitespace-nowrap">
                        {b.bookingId && b.assessmentId ? (
                          <div className="inline-flex items-center gap-2">
                            <button
                              type="button"
                              onClick={() => openMove(b)}
                              disabled={!isActive || moveMut.isPending}
                              title={isActive ? 'Move this booking to another slot' : heldReason}
                              className="inline-flex items-center gap-1.5 rounded-lg border border-indigo-200 bg-indigo-50 px-2.5 py-1.5 text-xs font-medium text-indigo-700 transition-colors hover:bg-indigo-100 disabled:cursor-not-allowed disabled:opacity-50"
                            >
                              <MoveRight className="h-3.5 w-3.5" />
                              Move
                            </button>
                            <button
                              type="button"
                              onClick={() => setConfirm({ action: 'cancel', booking: b })}
                                disabled={!isActive || cancelMut.isPending}
                                title={isActive ? 'Cancel this booking and release the seat' : heldReason}
                                className="inline-flex items-center gap-1.5 rounded-lg border border-amber-200 bg-amber-50 px-2.5 py-1.5 text-xs font-medium text-amber-700 transition-colors hover:bg-amber-100 disabled:cursor-not-allowed disabled:opacity-50"
                              >
                                <XCircle className="h-3.5 w-3.5" />
                                Cancel
                              </button>
                              <button
                                type="button"
                                onClick={() => setConfirm({ action: 'remove', booking: b })}
                                disabled={!isActive || removeMut.isPending}
                                title={isActive ? 'Delete this booking row — refused when the student has attempt history' : heldReason}
                                className="inline-flex items-center gap-1.5 rounded-lg border border-red-200 bg-red-50 px-2.5 py-1.5 text-xs font-medium text-red-700 transition-colors hover:bg-red-100 disabled:cursor-not-allowed disabled:opacity-50"
                              >
                                <Trash2 className="h-3.5 w-3.5" />
                                Remove
                              </button>
                            </div>
                          ) : b.source === 'ATTEMPT' ? (
                            <span className="text-[11px] uppercase tracking-wide text-gray-400">
                              History only
                            </span>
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
        )}

        <SlotDialog
          open={createOpen}
          eyebrow="Staff booking"
          title="Book a slot for a student"
          description="Enter the student's email to see the slots they can take, then reserve one. The student's own rules — enrolment, prerequisites, attempt limits, eligibility and capacity — apply."
          slots={createSlots ?? []}
        isLoading={createSlotsLoading}
        isError={createSlotsError}
        errorDetail={createSlotsErrorDetail}
        hasTarget={Boolean(createTarget?.studentEmail)}
        selectedSlotId={chosenSlotId}
        onClose={closeCreate}
        onConfirm={() =>
          createMut.mutate({
            assessmentId: createAssessment,
            studentEmail: createTarget?.studentEmail,
            slotId: chosenSlotId,
          })
        }
        confirmLabel="Create booking"
        pending={createMut.isPending}
      >
        {!assessmentId && scopedAssessments.length > 1 ? (
          <div className="mb-4">
            <label
              htmlFor="staff-booking-assessment"
              className="mb-1.5 block text-xs font-semibold uppercase tracking-wide text-gray-500"
            >
              Assessment
            </label>
            <select
              id="staff-booking-assessment"
              value={createAssessmentId}
              onChange={(e) => {
                setCreateAssessmentId(e.target.value);
                setCreateTarget(null);
                setChosenSlotId(null);
              }}
              className="w-full rounded-xl border border-gray-200 bg-white px-3 py-2 text-sm text-gray-900 focus:border-indigo-400 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            >
              <option value="">Choose an assessment…</option>
              {scopedAssessments.map((a) => (
                <option key={a.assessmentId} value={String(a.assessmentId)}>
                  {a.title || `Assessment ${a.assessmentId}`}
                </option>
              ))}
            </select>
            <p className="mt-2 text-xs text-gray-500">
              A booking always belongs to one assessment — pick the one this seat is for.
            </p>
          </div>
        ) : null}
        <div className="mb-4">
          <label
            htmlFor="staff-booking-student-email"
            className="mb-1.5 block text-xs font-semibold uppercase tracking-wide text-gray-500"
          >
            Student email
          </label>
          <div className="flex gap-2">
            <input
              id="staff-booking-student-email"
              type="email"
              value={createEmail}
              onChange={(e) => setCreateEmail(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && createEmail.trim()) {
                  setChosenSlotId(null);
                  setCreateTarget({ studentEmail: createEmail.trim() });
                }
              }}
              placeholder="student@example.com"
              className="min-w-0 flex-1 rounded-xl border border-gray-200 bg-white px-3 py-2 text-sm text-gray-900 placeholder:text-gray-400 focus:border-indigo-400 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            />
            <button
              type="button"
              onClick={() => {
                setChosenSlotId(null);
                setCreateTarget({ studentEmail: createEmail.trim() });
              }}
              disabled={!createEmail.trim() || !createAssessment}
              className="shrink-0 rounded-xl border border-gray-200 bg-white px-3.5 py-2 text-xs font-semibold text-gray-700 transition-colors hover:bg-gray-50 disabled:cursor-not-allowed disabled:opacity-50"
            >
              Show slots
            </button>
          </div>
          {!createTarget ? (
            <p className="mt-2 text-xs text-gray-500">
              Slots shown are the ones this student could take — an account that is not a
              student, or one not enrolled, is refused.
            </p>
          ) : (
            <p className="mt-2 text-xs text-gray-600">
              Availability for <strong>{createTarget.studentEmail}</strong>:
            </p>
          )}
        </div>
        {(createSlots ?? []).map((slot) => (
          <SlotOption
            key={slot.slotId}
            slot={slot}
            selected={chosenSlotId === slot.slotId}
            onSelect={setChosenSlotId}
          />
        ))}
      </SlotDialog>

      <SlotDialog
        open={Boolean(moveTarget)}
        eyebrow="Reschedule"
        title={`Move ${moveTarget?.studentName || 'this student'} to another slot`}
        description="The booking keeps its id and its attempt — only the time window changes, and the seat it leaves is released."
        slots={moveSlots ?? []}
        isLoading={moveSlotsLoading}
        isError={moveSlotsError}
        errorDetail={moveSlotsErrorDetail}
        hasTarget={true}
        selectedSlotId={chosenSlotId}
        onClose={closeMove}
        onConfirm={() =>
          moveMut.mutate({
            assessmentId: moveTarget.assessmentId,
            bookingId: moveTarget.bookingId,
            slotId: chosenSlotId,
          })
        }
        confirmLabel="Move booking"
        pending={moveMut.isPending}
      >
        <div className="mb-4 rounded-xl border border-gray-200 bg-gray-50 px-4 py-3 text-xs text-gray-600">
          <p>
            Currently:{' '}
            <strong>
              {fmtDate(moveTarget?.slotStartDateTime)} ·{' '}
              {fmtTimeRange(moveTarget?.slotStartDateTime, moveTarget?.slotEndDateTime)}
            </strong>
          </p>
          <p className="mt-1">
            {moveTarget?.assessmentTitle || '—'}
            {moveTarget?.courseTitle ? ` · ${moveTarget.courseTitle}` : ''}
          </p>
        </div>
        {(moveSlots ?? []).map((slot) => (
          <SlotOption
            key={slot.slotId}
            slot={slot}
            selected={chosenSlotId === slot.slotId}
            onSelect={setChosenSlotId}
          />
        ))}
      </SlotDialog>

      <ConfirmDialog
        isOpen={!!confirm}
        onClose={() => setConfirm(null)}
        onConfirm={() => {
          if (confirm?.action === 'remove') return removeMut.mutateAsync(confirm.booking);
          return cancelMut.mutateAsync(confirm.booking);
        }}
        title={confirm?.action === 'remove' ? 'Remove this booking?' : 'Cancel this booking?'}
        confirmLabel={confirm?.action === 'remove' ? 'Remove booking' : 'Cancel booking'}
        variant={confirm?.action === 'remove' ? 'danger' : 'primary'}
        message={
          confirm?.action === 'remove' ? (
            <>
              This permanently deletes <strong>{confirm?.booking?.studentName}</strong>'s booking and frees the
              seat. It is only possible while the student has no attempt history — otherwise the
              request is refused so assessment records stay intact.
            </>
          ) : (
            <>
              <strong>{confirm?.booking?.studentName}</strong>'s booking will be marked{' '}
              <strong>Cancelled</strong> and the seat released so they can re-book. Their attempts,
              submissions and results are not affected.
            </>
          )
        }
      />
    </div>
  );
}
