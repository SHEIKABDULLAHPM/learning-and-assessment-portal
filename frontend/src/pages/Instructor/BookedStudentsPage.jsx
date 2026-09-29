import { useParams } from 'react-router-dom';
import { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Users, CalendarDays, Clock, Layers, BookOpen, ShieldCheck, XCircle, Trash2 } from 'lucide-react';
import { getBookedStudents, cancelStudentBooking, removeStudentBooking } from '../../features/assessment/assessmentService';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import EmptyState from '../../components/ui/EmptyState';
import Badge from '../../components/ui/Badge';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import toast from 'react-hot-toast';
import { parseISTDate } from '../../lib/utils';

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
  // Rows whose source is ATTEMPT (a student whose booking has rolled to a terminal
  // state or been swept, but whose exam is still under way) carry an ATTEMPT status,
  // not a booking status. These are mapped explicitly so an attempt mid-exam is not
  // silently relabelled "Booked" by the fallback below.
  CREATED: { variant: 'blue', label: 'Attempt Created' },
  ELIGIBLE: { variant: 'blue', label: 'Eligible' },
  STARTED: { variant: 'amber', label: 'Exam Started' },
  SUBMITTED: { variant: 'indigo', label: 'Submitted' },
  EVALUATING: { variant: 'indigo', label: 'Evaluating' },
  ABANDONED: { variant: 'gray', label: 'Abandoned' },
  TERMINATED: { variant: 'red', label: 'Terminated' },
  INVALIDATED: { variant: 'red', label: 'Invalidated' },
};

function fmtDate(d) {
  if (!d) return '—';
  const [y, m, day] = String(d).split('-');
  if (!y || !m || !day) return String(d);
  return `${day}/${m}/${y}`;
}

function fmtTime(t) {
  if (!t) return '—';
  return String(t);
}

export default function BookedStudentsPage() {
  const { assessmentId } = useParams();
  const queryClient = useQueryClient();
  const [confirm, setConfirm] = useState(null);

  const { data, isLoading, isError, refetch } = useQuery({
    queryKey: ['booked-students', assessmentId],
    queryFn: () => getBookedStudents(assessmentId),
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['booked-students', assessmentId] });
    queryClient.invalidateQueries({ queryKey: ['assessment-results', assessmentId] });
  };

  const cancelMut = useMutation({
    mutationFn: (bookingId) => cancelStudentBooking(assessmentId, bookingId),
    onSuccess: (res) => {
      toast.success(`Booking cancelled for ${res.studentId ? 'the student' : 'this row'}. The seat has been released.`);
      setConfirm(null);
      invalidate();
    },
    onError: (err) => toast.error(err?.response?.data?.message || 'Could not cancel the booking'),
  });

  const removeMut = useMutation({
    mutationFn: (bookingId) => removeStudentBooking(assessmentId, bookingId),
    onSuccess: () => {
      toast.success('Booking removed. The seat has been released.');
      setConfirm(null);
      invalidate();
    },
    onError: (err) => toast.error(err?.response?.data?.message || 'Could not remove the booking'),
  });

  if (isLoading) {
    return <LoadingSpinner message="Loading booked students..." className="h-64" />;
  }

  const context = data?.context || {};
  const bookings = data?.bookings || [];
  const activeCount = bookings.filter((b) =>
    ['BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS'].includes(b.status)
  ).length;

  return (
    <div className="space-y-6 animate-fadeIn">
      <PageHeader
        variant="hero"
        backTo="/instructor/assessments"
        eyebrow="Booking View"
        icon={Users}
        title="Slot Booked Students"
        subtitle="Students who have booked this assessment (read-only)."
      />

      {isError ? (
        <div className="text-center py-12 bg-white rounded-2xl border border-red-200">
          <div className="mx-auto h-16 w-16 rounded-2xl bg-red-50 flex items-center justify-center mb-4">
            <ShieldCheck className="h-8 w-8 text-red-400" />
          </div>
          <p className="text-gray-700 font-semibold">Unable to load booked students</p>
          <p className="text-gray-500 text-sm mt-1 max-w-sm mx-auto">
            You may not own this assessment, or it no longer exists.
          </p>
          <button
            onClick={() => refetch()}
            className="mt-4 inline-flex items-center gap-2 px-4 py-2 text-sm font-medium text-indigo-600 hover:text-indigo-700 hover:bg-indigo-50 rounded-lg transition-colors"
          >
            Retry
          </button>
        </div>
      ) : (
        <>
          {/* Assessment context */}
          <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-5">
            <div className="flex flex-wrap items-center gap-x-6 gap-y-2">
              <span className="inline-flex items-center gap-1.5 text-sm font-semibold text-gray-900">
                <BookOpen className="h-4 w-4 text-indigo-500" />
                {context.assessmentTitle}
              </span>
              {context.courseTitle && (
                <span className="inline-flex items-center gap-1.5 text-sm text-gray-600">
                  <Layers className="h-4 w-4 text-gray-400" />
                  {context.courseTitle}
                </span>
              )}
              {context.levelTitle && (
                <span className="inline-flex items-center gap-1.5 text-sm text-gray-600">
                  <span className="h-5 w-5 rounded bg-indigo-50 flex items-center justify-center text-[10px] font-bold text-indigo-600">
                    {String(context.levelNumber ?? '').padStart(2, '0')}
                  </span>
                  {context.levelTitle}
                </span>
              )}
              <span className="ml-auto inline-flex items-center gap-1.5 text-sm text-gray-500">
                <Users className="h-4 w-4 text-gray-400" />
                <span className="font-semibold text-gray-900">{bookings.length}</span> booking
                {bookings.length !== 1 ? 's' : ''}
                {activeCount > 0 && (
                  <Badge variant="blue" className="ml-1">{activeCount} active</Badge>
                )}
              </span>
            </div>
          </div>

          {/* Bookings table */}            {bookings.length === 0 ? (
            <EmptyState
              icon={Users}
              title="No bookings yet"
              description="No student has booked this assessment yet. Admin can configure venues and allocations for students to book."
            />
          ) : (
            <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-gray-200">
                  <thead className="bg-gray-50">
                    <tr>
                      <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase tracking-wide">Student</th>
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
                      return (
                        <tr key={b.bookingId ?? b.studentId} className="hover:bg-gray-50/70 transition-colors">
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
                            <span className="inline-flex items-center gap-1.5 text-sm text-gray-700">
                              <CalendarDays className="h-4 w-4 text-gray-400" />
                              {fmtDate(b.slotStartDateTime || b.slotDate)}
                            </span>
                          </td>
                          <td className="px-5 py-3.5">
                            <span className="inline-flex items-center gap-1.5 text-sm text-gray-700">
                              <Clock className="h-4 w-4 text-gray-400" />
                              {b.slotStartDateTime ? `${fmtTime(b.slotStartDateTime)} – ${fmtTime(b.slotEndDateTime || '')}` : fmtTime(b.slotTime)}
                            </span>
                          </td>
                          <td className="px-5 py-3.5">
                            <Badge variant={st.variant}>{st.label}</Badge>
                          </td>
                          <td className="px-5 py-3.5 text-right text-xs text-gray-500 whitespace-nowrap">
                            {b.bookedAt ? parseISTDate(b.bookedAt).toLocaleString('en-GB', { timeZone: 'Asia/Kolkata' }) : '—'}
                          </td>
                          <td className="px-5 py-3.5 text-right whitespace-nowrap">
                            {b.bookingId && ACTIVE_STATUSES.includes(b.status) ? (
                              <div className="inline-flex items-center gap-2">
                                <button
                                  type="button"
                                  onClick={() => setConfirm({ action: 'cancel', booking: b })}
                                  disabled={cancelMut.isPending}
                                  className="inline-flex items-center gap-1.5 rounded-lg border border-amber-200 bg-amber-50 px-2.5 py-1.5 text-xs font-medium text-amber-700 transition-colors hover:bg-amber-100 disabled:opacity-50"
                                >
                                  <XCircle className="h-3.5 w-3.5" />
                                  Cancel
                                </button>
                                <button
                                  type="button"
                                  onClick={() => setConfirm({ action: 'remove', booking: b })}
                                  disabled={removeMut.isPending}
                                  className="inline-flex items-center gap-1.5 rounded-lg border border-red-200 bg-red-50 px-2.5 py-1.5 text-xs font-medium text-red-700 transition-colors hover:bg-red-100 disabled:opacity-50"
                                >
                                  <Trash2 className="h-3.5 w-3.5" />
                                  Remove
                                </button>
                              </div>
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

          <ConfirmDialog
            isOpen={!!confirm}
            onClose={() => setConfirm(null)}
            onConfirm={() => {
              if (confirm?.action === 'cancel') return cancelMut.mutateAsync(confirm.booking.bookingId);
              return removeMut.mutateAsync(confirm.booking.bookingId);
            }}
            title={confirm?.action === 'remove' ? 'Remove this booking?' : 'Cancel this booking?'}
            confirmLabel={confirm?.action === 'remove' ? 'Remove booking' : 'Cancel booking'}
            variant={confirm?.action === 'remove' ? 'danger' : 'primary'}
            message={
              confirm?.action === 'remove' ? (
                <>
                  This permanently deletes <strong>{confirm?.booking?.studentName}</strong>&apos;s booking and frees the
                  seat. It is only possible while the student has no attempt history — otherwise the
                  request is refused so assessment records stay intact.
                </>
              ) : (
                <>
                  <strong>{confirm?.booking?.studentName}</strong>&apos;s booking will be marked{' '}
                  <strong>Cancelled</strong> and the seat released so they can re-book. Their attempts,
                  submissions and results are not affected.
                </>
              )
            }
          />
        </>
      )}
    </div>
  );
}
