import { useParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Users, CalendarDays, Clock, Layers, BookOpen, ShieldCheck } from 'lucide-react';
import { getBookedStudents } from '../../features/assessment/assessmentService';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import EmptyState from '../../components/ui/EmptyState';
import Badge from '../../components/ui/Badge';
import { parseISTDate } from '../../lib/utils';

const STATUS_BADGE = {
  BOOKED: { variant: 'blue', label: 'Booked' },
  CONFIRMED: { variant: 'indigo', label: 'Confirmed' },
  CHECKED_IN: { variant: 'amber', label: 'Checked In' },
  IN_PROGRESS: { variant: 'amber', label: 'In Progress' },
  COMPLETED: { variant: 'green', label: 'Completed' },
  EXPIRED: { variant: 'gray', label: 'Expired' },
  CANCELLED: { variant: 'red', label: 'Cancelled' },
  REJECTED: { variant: 'red', label: 'Rejected' },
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

  const { data, isLoading, isError, refetch } = useQuery({
    queryKey: ['booked-students', assessmentId],
    queryFn: () => getBookedStudents(assessmentId),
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
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </>
      )}
    </div>
  );
}
