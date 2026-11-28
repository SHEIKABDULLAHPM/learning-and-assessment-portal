import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CalendarClock, RefreshCw, Search, XCircle, Trash2 } from 'lucide-react';
import { getAdminBookings, createAdminBooking, moveAdminBooking, cancelAdminBooking, removeAdminBooking } from '../../features/admin/adminService';
import PageHeader from '../../components/common/PageHeader';
import Button from '../../components/ui/Button';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import { toast } from 'react-hot-toast';
import { formatISTDateTime, formatISTTimeRange } from '../../lib/utils';

const statuses = ['', 'BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED', 'EXPIRED'];

export default function AdminBookingsPage() {
  const queryClient = useQueryClient();
  const [searchParams] = useSearchParams();
  const [filters, setFilters] = useState({
    assessmentId: '',
    slotId: searchParams.get('slotId') || '',
    studentId: '',
    status: '',
  });
  const [createForm, setCreateForm] = useState({ assessmentId: '', slotId: '', studentId: '', studentEmail: '' });
  const query = useQuery({
    queryKey: ['admin-bookings', filters],
    queryFn: () => getAdminBookings(Object.fromEntries(
      Object.entries(filters).filter(([, value]) => value !== '')
    )),
  });

  const refresh = () => queryClient.invalidateQueries({ queryKey: ['admin-bookings'] });
  const mutation = useMutation({
    mutationFn: ({ action, bookingId, slotId }) => {
      if (action === 'cancel') return cancelAdminBooking(bookingId);
      if (action === 'move') return moveAdminBooking(bookingId, Number(slotId));
      return removeAdminBooking(bookingId);
    },
    onSuccess: (_, variables) => {
      toast.success(variables.action === 'cancel' ? 'Booking cancelled' : 'Booking removed');
      refresh();
      queryClient.invalidateQueries({ queryKey: ['admin-booking-slots'] });
      queryClient.invalidateQueries({ queryKey: ['slot-booked-students'] });
      queryClient.invalidateQueries({ queryKey: ['booking-available-slots'] });
      queryClient.invalidateQueries({ queryKey: ['bookable-slots'] });
      queryClient.invalidateQueries({ queryKey: ['level-dashboard'] });
    },
    onError: (error) => toast.error(error?.response?.data?.message || 'Booking update failed'),
  });
  const createMutation = useMutation({
    mutationFn: () => createAdminBooking({
      assessmentId: Number(createForm.assessmentId),
      slotId: Number(createForm.slotId),
      ...(createForm.studentId ? { studentId: Number(createForm.studentId) } : { studentEmail: createForm.studentEmail }),
    }),
    onSuccess: () => {
      toast.success('Booking created');
      setCreateForm({ assessmentId: '', slotId: '', studentId: '', studentEmail: '' });
      refresh();
      queryClient.invalidateQueries({ queryKey: ['admin-booking-slots'] });
      queryClient.invalidateQueries({ queryKey: ['slot-booked-students'] });
      queryClient.invalidateQueries({ queryKey: ['booking-available-slots'] });
      queryClient.invalidateQueries({ queryKey: ['bookable-slots'] });
      queryClient.invalidateQueries({ queryKey: ['level-dashboard'] });
    },
    onError: (error) => toast.error(error?.response?.data?.message || 'Booking creation failed'),
  });

  const updateFilter = (key, value) => setFilters((current) => ({ ...current, [key]: value }));

  return (
    <div className="space-y-6">
      <PageHeader
        title="Student Bookings"
        subtitle="Review and manage individual assessment bookings without changing assessment history."
        icon={CalendarClock}
        variant="hero"
        actions={<Button variant="secondary" onClick={refresh} disabled={query.isFetching}><RefreshCw size={16} /> Refresh</Button>}
      />

      <section className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
        <div className="grid gap-3 md:grid-cols-5">
          <label className="text-sm text-gray-600">Assessment ID
            <input className="mt-1 w-full rounded-lg border p-2" value={filters.assessmentId} onChange={(e) => updateFilter('assessmentId', e.target.value)} />
          </label>
          <label className="text-sm text-gray-600">Slot ID
            <input className="mt-1 w-full rounded-lg border p-2" value={filters.slotId} onChange={(e) => updateFilter('slotId', e.target.value)} />
          </label>
          <label className="text-sm text-gray-600">Student ID
            <input className="mt-1 w-full rounded-lg border p-2" value={filters.studentId} onChange={(e) => updateFilter('studentId', e.target.value)} />
          </label>
          <label className="text-sm text-gray-600">Status
            <select className="mt-1 w-full rounded-lg border p-2" value={filters.status} onChange={(e) => updateFilter('status', e.target.value)}>
              {statuses.map((status) => <option key={status} value={status}>{status || 'All statuses'}</option>)}
            </select>
          </label>
          <Button variant="secondary" className="self-end" onClick={() => setFilters({ assessmentId: '', slotId: '', studentId: '', status: '' })}>
            <Search size={16} /> Clear filters
          </Button>
        </div>
      </section>

      <section className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
        <h2 className="mb-3 font-semibold text-gray-900">Create booking</h2>
        <div className="grid gap-3 md:grid-cols-5">
          {['assessmentId', 'slotId', 'studentId'].map((key) => (
            <input key={key} className="rounded-lg border p-2 text-sm" placeholder={key} value={createForm[key]} onChange={(e) => setCreateForm((current) => ({ ...current, [key]: e.target.value }))} />
          ))}
          <input className="rounded-lg border p-2 text-sm" placeholder="student email (or use ID)" value={createForm.studentEmail} onChange={(e) => setCreateForm((current) => ({ ...current, studentEmail: e.target.value }))} />
          <Button onClick={() => createMutation.mutate()} loading={createMutation.isPending} disabled={!createForm.assessmentId || !createForm.slotId || (!createForm.studentId && !createForm.studentEmail)}>Create</Button>
        </div>
      </section>

      {query.isLoading ? <LoadingSpinner message="Loading bookings..." className="h-48" /> : (
        <section className="overflow-hidden rounded-2xl border border-gray-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full text-left text-sm">
              <thead className="bg-gray-50 text-xs uppercase tracking-wide text-gray-500">
                <tr><th className="px-4 py-3">Student</th><th className="px-4 py-3">Assessment</th><th className="px-4 py-3">Slot</th><th className="px-4 py-3">Status</th><th className="px-4 py-3">Actions</th></tr>
              </thead>
              <tbody className="divide-y divide-gray-100">
                {(query.data || []).map((booking) => {
                  const active = ['BOOKED', 'CONFIRMED', 'CHECKED_IN'].includes(booking.status);
                  return (
                    <tr key={booking.bookingId}>
                      <td className="px-4 py-3"><div className="font-medium">{booking.studentName || 'Unknown student'}</div><div className="text-xs text-gray-500">{booking.studentEmail}</div></td>
                      <td className="px-4 py-3">{booking.assessmentTitle}<div className="text-xs text-gray-500">#{booking.assessmentId}</div></td>
                      <td className="px-4 py-3">
                        {booking.slotStartDateTime ? (
                          <div>
                            <div className="font-medium text-gray-900">
                              {formatISTDateTime(booking.slotStartDateTime, { dateOnly: true })}
                            </div>
                            <div className="text-xs text-indigo-600 font-semibold">
                              {formatISTTimeRange(booking.slotStartDateTime, booking.slotEndDateTime)}
                            </div>
                          </div>
                        ) : '—'}
                        <div className="text-xs text-gray-500">Slot #{booking.slotId}</div>
                      </td>
                      <td className="px-4 py-3"><span className="rounded-full bg-gray-100 px-2 py-1 text-xs">{booking.status}</span></td>
                      <td className="px-4 py-3">
                        <div className="flex flex-wrap items-center gap-2">
                          {active && (
                            <div className="flex items-center gap-1">
                              <input
                                id={`move-slot-${booking.bookingId}`}
                                className="w-24 rounded border px-2 py-1 text-xs"
                                placeholder="new slot ID"
                                aria-label={`New slot for booking ${booking.bookingId}`}
                                onKeyDown={(e) => {
                                  if (e.key === 'Enter' && e.currentTarget.value) {
                                    mutation.mutate({ action: 'move', bookingId: booking.bookingId, slotId: e.currentTarget.value });
                                  }
                                }}
                              />
                              <Button
                                size="sm"
                                variant="outline"
                                className="px-2 py-1 text-xs"
                                title="Move student to specified slot"
                                onClick={() => {
                                  const input = document.getElementById(`move-slot-${booking.bookingId}`);
                                  if (input && input.value) {
                                    mutation.mutate({ action: 'move', bookingId: booking.bookingId, slotId: input.value });
                                  }
                                }}
                                disabled={mutation.isPending}
                              >
                                Move
                              </Button>
                            </div>
                          )}
                          {active && <Button size="sm" variant="secondary" onClick={() => mutation.mutate({ action: 'cancel', bookingId: booking.bookingId })} disabled={mutation.isPending}><XCircle size={14} /> Cancel</Button>}
                          {active && <Button size="sm" variant="danger" onClick={() => mutation.mutate({ action: 'remove', bookingId: booking.bookingId })} disabled={mutation.isPending}><Trash2 size={14} /> Remove</Button>}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
          {!query.data?.length && <p className="p-8 text-center text-sm text-gray-500">No bookings match the selected filters.</p>}
        </section>
      )}
    </div>
  );
}
