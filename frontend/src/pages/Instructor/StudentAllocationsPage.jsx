import { useMemo, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, Users, Calendar, MapPin, Clock, UserCheck, UserX, Trash2, Save, Plus } from 'lucide-react';
import {
  getAssessmentSlots,
  updateAssessmentSlot,
  deleteAssessmentSlot,
  createAssessmentSlot,
  SLOT_STATUS,
} from '../../features/assessment/assessmentService';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import toast from 'react-hot-toast';

export default function StudentAllocationsPage() {
  const { assessmentId } = useParams();
  const queryClient = useQueryClient();
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [dateFilter, setDateFilter] = useState('');
  const [confirmDeleteSlotId, setConfirmDeleteSlotId] = useState(null);
  const [newBooking, setNewBooking] = useState({
    studentEmail: '',
    slotDate: '',
    slotIndex: '',
  });

  const { data: assessment } = useQuery({
    queryKey: ['assessment-detail', assessmentId],
    queryFn: async () => {
      const res = await api.get(`/assessments/${assessmentId}`);
      return res.data;
    },
  });

  const { data: slots = [], isLoading } = useQuery({
    queryKey: ['assessment-slots', assessmentId, search, statusFilter, dateFilter],
    queryFn: () => getAssessmentSlots(assessmentId, {
      search: search || undefined,
      status: statusFilter || undefined,
      slotDate: dateFilter || undefined,
    }),
  });

  const updateMutation = useMutation({
    mutationFn: ({ slotId, data }) => updateAssessmentSlot(slotId, data),
    onSuccess: () => {
      toast.success('Booking updated');
      queryClient.invalidateQueries({ queryKey: ['assessment-slots', assessmentId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update booking'),
  });

  const deleteMutation = useMutation({
    mutationFn: (slotId) => deleteAssessmentSlot(slotId),
    onSuccess: () => {
      toast.success('Booking deleted');
      queryClient.invalidateQueries({ queryKey: ['assessment-slots', assessmentId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete booking'),
  });

  const createMutation = useMutation({
    mutationFn: (data) => createAssessmentSlot(assessmentId, data),
    onSuccess: () => {
      toast.success('Booking created');
      setNewBooking({ studentEmail: '', slotDate: '', slotIndex: '' });
      queryClient.invalidateQueries({ queryKey: ['assessment-slots', assessmentId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to create booking'),
  });

  const dailySlots = useMemo(() => {
    const startHour = assessment?.slotStartHour ?? 9;
    return Array.from({ length: 12 }).map((_, idx) => {
      const hour = startHour + idx;
      const from = `${String(hour).padStart(2, '0')}:00`;
      const to = `${String(hour + 1).padStart(2, '0')}:00`;
      return { slotIndex: idx + 1, label: `${from} - ${to}` };
    });
  }, [assessment]);

  const handleCreateBooking = () => {
    if (!newBooking.studentEmail || !newBooking.slotDate || !newBooking.slotIndex) {
      toast.error('Email, date and slot are required');
      return;
    }
    createMutation.mutate({
      studentEmail: newBooking.studentEmail,
      slotDate: newBooking.slotDate,
      slotIndex: Number(newBooking.slotIndex),
    });
  };

  const slotStatusColors = {
    BOOKED: 'bg-blue-100 text-blue-700',
    CONFIRMED: 'bg-green-100 text-green-700',
    IN_PROGRESS: 'bg-yellow-100 text-yellow-700',
    COMPLETED: 'bg-gray-100 text-gray-600',
    CANCELLED: 'bg-red-100 text-red-600',
  };

  if (isLoading) {
    return <LoadingSpinner message="Loading student allocations..." className="h-64" />;
  }

  return (
    <div className="space-y-6">
      {/* Header */}
      <div>
        <Link
          to="/instructor/assessments"
          className="inline-flex items-center text-sm text-gray-500 hover:text-gray-900 mb-4"
        >
          <ArrowLeft className="h-4 w-4 mr-1" /> Back to Assessments
        </Link>
        <h1 className="text-2xl font-bold text-gray-900">Student Allocations</h1>
        {assessment && (
          <div className="flex flex-wrap items-center gap-4 mt-2 text-sm text-gray-500">
            <span className="font-medium text-gray-700">{assessment.title}</span>
            {assessment.scheduledAt && (
              <span className="inline-flex items-center gap-1">
                <Calendar className="h-3.5 w-3.5" />
                {new Date(assessment.scheduledAt).toLocaleString()}
              </span>
            )}
            {assessment.venue && (
              <span className="inline-flex items-center gap-1">
                <MapPin className="h-3.5 w-3.5" /> {assessment.venue}
              </span>
            )}
            {assessment.durationMinutes && (
              <span className="inline-flex items-center gap-1">
                <Clock className="h-3.5 w-3.5" /> {assessment.durationMinutes} mins
              </span>
            )}
          </div>
        )}
      </div>

      {/* Summary cards */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <p className="text-2xl font-bold text-blue-600">{slots.length}</p>
          <p className="text-xs text-gray-500">Total Booked</p>
        </div>
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <p className="text-2xl font-bold text-green-600">{slots.filter((s) => s.status === 'CONFIRMED').length}</p>
          <p className="text-xs text-gray-500">Confirmed</p>
        </div>
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <p className="text-2xl font-bold text-yellow-600">{slots.filter((s) => s.status === 'IN_PROGRESS').length}</p>
          <p className="text-xs text-gray-500">In Progress</p>
        </div>
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <p className="text-2xl font-bold text-gray-600">{slots.filter((s) => s.status === 'COMPLETED').length}</p>
          <p className="text-xs text-gray-500">Completed</p>
        </div>
      </div>

      <div className="bg-white rounded-xl border border-gray-200 p-4 space-y-4">
        <h3 className="text-sm font-semibold text-gray-800">Create Booking</h3>
        <div className="grid grid-cols-1 md:grid-cols-4 gap-3">
          <input
            type="email"
            value={newBooking.studentEmail}
            onChange={(e) => setNewBooking((prev) => ({ ...prev, studentEmail: e.target.value }))}
            placeholder="Student email"
            className="border border-gray-300 rounded-lg px-3 py-2 text-sm"
          />
          <input
            type="date"
            value={newBooking.slotDate}
            onChange={(e) => setNewBooking((prev) => ({ ...prev, slotDate: e.target.value }))}
            className="border border-gray-300 rounded-lg px-3 py-2 text-sm"
          />
          <select
            value={newBooking.slotIndex}
            onChange={(e) => setNewBooking((prev) => ({ ...prev, slotIndex: e.target.value }))}
            className="border border-gray-300 rounded-lg px-3 py-2 text-sm"
          >
            <option value="">Select slot</option>
            {dailySlots.map((slot) => (
              <option key={slot.slotIndex} value={slot.slotIndex}>{slot.label}</option>
            ))}
          </select>
          <button
            onClick={handleCreateBooking}
            disabled={createMutation.isPending}
            className="inline-flex items-center justify-center gap-1.5 px-3 py-2 bg-blue-600 text-white rounded-lg hover:bg-blue-700 disabled:opacity-50 text-sm"
          >
            <Plus className="h-4 w-4" /> Create
          </button>
        </div>
      </div>

      <div className="bg-white rounded-xl border border-gray-200 p-4">
        <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search by student name/email"
            className="border border-gray-300 rounded-lg px-3 py-2 text-sm"
          />
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            className="border border-gray-300 rounded-lg px-3 py-2 text-sm"
          >
            <option value="">All Statuses</option>
            {Object.keys(SLOT_STATUS).map((status) => (
              <option key={status} value={status}>{SLOT_STATUS[status].label}</option>
            ))}
          </select>
          <input
            type="date"
            value={dateFilter}
            onChange={(e) => setDateFilter(e.target.value)}
            className="border border-gray-300 rounded-lg px-3 py-2 text-sm"
          />
        </div>
      </div>

      {/* Students Table */}
      {slots.length === 0 ? (
        <div className="text-center py-16 bg-white rounded-xl border border-gray-200">
          <Users className="h-10 w-10 text-gray-300 mx-auto mb-3" />
          <p className="text-gray-500">No students have booked slots yet.</p>
        </div>
      ) : (
        <div className="bg-white rounded-xl border border-gray-200 overflow-hidden">
          <table className="w-full">
            <thead className="bg-gray-50 border-b border-gray-200">
              <tr>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">#</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Student</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Email</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Status</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Slot Date</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Slot Time</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Attempts</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Booked At</th>
                <th className="px-5 py-3 text-right text-xs font-semibold text-gray-500 uppercase">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-100">
              {slots.map((slot, idx) => (
                <tr key={slot.slotId} className="hover:bg-gray-50">
                  <td className="px-5 py-3 text-sm text-gray-400">{idx + 1}</td>
                  <td className="px-5 py-3">
                    <div className="flex items-center gap-2">
                      <div className="h-8 w-8 rounded-full bg-blue-100 flex items-center justify-center">
                        <span className="text-xs font-semibold text-blue-600">
                          {(slot.student?.fullName || slot.student?.email || 'S').charAt(0).toUpperCase()}
                        </span>
                      </div>
                      <span className="text-sm font-medium text-gray-900">
                        {slot.student?.fullName || 'Student'}
                      </span>
                    </div>
                  </td>
                  <td className="px-5 py-3 text-sm text-gray-500">{slot.student?.email || '—'}</td>
                  <td className="px-5 py-3">
                    <select
                      value={slot.status}
                      onChange={(e) => updateMutation.mutate({
                        slotId: slot.slotId,
                        data: { status: e.target.value },
                      })}
                      className={`text-xs font-semibold rounded-full px-2 py-1 border ${slotStatusColors[slot.status] || 'bg-gray-100 text-gray-600 border-gray-200'}`}
                    >
                      {Object.keys(SLOT_STATUS).map((status) => (
                        <option key={status} value={status}>{SLOT_STATUS[status].label}</option>
                      ))}
                    </select>
                  </td>
                  <td className="px-5 py-3 text-sm text-gray-500">
                    {slot.slotDate ? new Date(`${slot.slotDate}T00:00:00`).toLocaleDateString() : '—'}
                  </td>
                  <td className="px-5 py-3 text-sm text-gray-500">
                    {slot.slotTime || '—'}
                  </td>
                  <td className="px-5 py-3 text-sm font-medium text-gray-700">
                    {slot.attemptCount ?? 0}
                  </td>
                  <td className="px-5 py-3 text-sm text-gray-500">
                    {slot.bookedAt ? new Date(slot.bookedAt).toLocaleString() : '—'}
                  </td>
                  <td className="px-5 py-3 text-right">
                    <button
                      onClick={() => setConfirmDeleteSlotId(slot.slotId)}
                      className="inline-flex items-center gap-1 px-2 py-1 text-xs text-red-600 hover:bg-red-50 rounded"
                    >
                      <Trash2 className="h-3.5 w-3.5" /> Delete
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <ConfirmDialog
        isOpen={!!confirmDeleteSlotId}
        onClose={() => setConfirmDeleteSlotId(null)}
        onConfirm={async () => {
          const id = confirmDeleteSlotId;
          setConfirmDeleteSlotId(null);
          deleteMutation.mutate(id);
        }}
        title="Delete Booking"
        message="Are you sure you want to delete this booking? This action cannot be undone."
        confirmLabel="Delete"
        variant="danger"
      />
    </div>
  );
}
