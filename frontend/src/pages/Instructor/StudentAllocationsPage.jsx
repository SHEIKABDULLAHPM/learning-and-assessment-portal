import { useMemo, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Users, Calendar, MapPin, Clock, UserCheck, UserX, Trash2, Save, Plus, FileText, ExternalLink } from 'lucide-react';
import {
  getAssessmentSlots,
  updateAssessmentSlot,
  deleteAssessmentSlot,
  deleteAllAssessmentSlots,
  createAssessmentSlot,
  getAssessmentResults,
  SLOT_STATUS,
} from '../../features/assessment/assessmentService';
import api from '../../lib/axios';
import { assetUrl } from '../../lib/assets';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import PageHeader from '../../components/common/PageHeader';
import toast from 'react-hot-toast';

export default function StudentAllocationsPage() {
  const { assessmentId } = useParams();
  const queryClient = useQueryClient();
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [dateFilter, setDateFilter] = useState('');
  const [confirmDeleteSlotId, setConfirmDeleteSlotId] = useState(null);
  const [confirmDeleteAll, setConfirmDeleteAll] = useState(false);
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

  // Results keyed by student id so each allocation row can show a Result icon
  // only when a result actually exists for that student. Owner-gated endpoint,
  // which is fine since this page is instructor-only.
  const { data: results = [] } = useQuery({
    queryKey: ['assessment-results', assessmentId],
    queryFn: () => getAssessmentResults(assessmentId),
    staleTime: 30_000,
  });
  const resultByUserId = useMemo(() => {
    const map = new Map();
    for (const r of results) {
      const sid = r?.student?.userId;
      if (sid != null) map.set(Number(sid), r);
    }
    return map;
  }, [results]);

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
      // Deleting a booking cascades the student's submissions/results/violations,
      // so the result row (and its Result icon) must also refresh.
      queryClient.invalidateQueries({ queryKey: ['assessment-results', assessmentId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete booking'),
  });

  const deleteAllMutation = useMutation({
    mutationFn: () => deleteAllAssessmentSlots(assessmentId),
    onSuccess: (res) => {
      toast.success(res?.message || 'All bookings deleted');
      queryClient.invalidateQueries({ queryKey: ['assessment-slots', assessmentId] });
      queryClient.invalidateQueries({ queryKey: ['assessment-results', assessmentId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete all bookings'),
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
    EXPIRED: 'bg-orange-100 text-orange-700',
    CANCELLED: 'bg-red-100 text-red-600',
  };

  if (isLoading) {
    return <LoadingSpinner message="Loading student allocations..." className="h-64" />;
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Student Allocations"
        backTo="/instructor/assessments"
        backLabel="Back to Assessments"
      >
        {assessment && (
          <div className="flex flex-wrap items-center gap-4 mt-1 text-sm text-gray-600">
            <span className="font-semibold text-gray-800">{assessment.title}</span>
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
            {slots.length > 0 && (
              <button
                onClick={() => setConfirmDeleteAll(true)}
                disabled={deleteAllMutation.isPending}
                className="ml-auto inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-red-600 border border-red-200 rounded-lg hover:bg-red-50 disabled:opacity-50"
              >
                <Trash2 className="h-3.5 w-3.5" />
                {deleteAllMutation.isPending ? 'Deleting...' : 'Delete All Bookings'}
              </button>
            )}
          </div>
        )}
      </PageHeader>

      {/* Summary cards */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <p className="text-2xl font-bold text-indigo-600">{slots.length}</p>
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
            className="inline-flex items-center justify-center gap-1.5 px-3 py-2 bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 disabled:opacity-50 text-sm"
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
        <div className="bg-white rounded-xl border border-gray-200 overflow-x-auto">
          <table className="w-full min-w-[980px]">
            <thead className="bg-gray-50 border-b border-gray-200">
              <tr>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">#</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Student</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Email</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Profile</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Status</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Slot Date</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Slot Time</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Attempts</th>
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Booked At</th>
                 <th className="px-5 py-3 text-right text-xs font-semibold text-gray-500 uppercase">Actions</th>
                 <th className="px-5 py-3 text-center text-xs font-semibold text-gray-500 uppercase">Result</th>
               </tr>
            </thead>
            <tbody className="divide-y divide-gray-100">
              {slots.map((slot, idx) => (
                <tr key={slot.slotId} className="hover:bg-gray-50">
                  <td className="px-5 py-3 text-sm text-gray-400">{idx + 1}</td>
                  <td className="px-5 py-3">
                    <div className="flex items-center gap-2">
                      {slot.student?.avatarUrl ? (
                        <img
                          src={assetUrl(slot.student.avatarUrl)}
                          alt=""
                          className="h-8 w-8 rounded-full object-cover bg-indigo-100"
                        />
                      ) : (
                        <div className="h-8 w-8 rounded-full bg-indigo-100 flex items-center justify-center">
                          <span className="text-xs font-semibold text-indigo-600">
                            {(slot.student?.fullName || slot.student?.email || 'S').charAt(0).toUpperCase()}
                          </span>
                        </div>
                      )}
                      <div className="min-w-0">
                        <span className="text-sm font-medium text-gray-900">
                          {slot.student?.fullName || 'Student'}
                        </span>
                        {slot.student?.rollNumber && (
                          <span className="block text-[11px] text-gray-400">
                            {slot.student.rollNumber}
                          </span>
                        )}
                      </div>
                    </div>
                  </td>
                  <td className="px-5 py-3 text-sm text-gray-500">{slot.student?.email || '—'}</td>
                  <td className="px-5 py-3">
                    {slot.student?.department || slot.student?.program || slot.student?.phone ? (
                      <div className="space-y-0.5 text-[11px] text-gray-600">
                        {slot.student?.department && (
                          <span className="block">{slot.student.department}</span>
                        )}
                        {slot.student?.program && (
                          <span className="block text-gray-500">{slot.student.program}</span>
                        )}
                        {slot.student?.year && (
                          <span className="block text-gray-400">
                            Year {slot.student.year}
                            {slot.student.semester ? ` / Sem ${slot.student.semester}` : ''}
                          </span>
                        )}
                        {slot.student?.phone && (
                          <span className="block text-gray-400">{slot.student.phone}</span>
                        )}
                      </div>
                    ) : (
                      <span className="text-sm text-gray-300">—</span>
                    )}
                  </td>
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
                   <td className="px-5 py-3 text-center">
                     {slot.student?.userId != null && resultByUserId.has(Number(slot.student.userId)) ? (
                       <Link
                         to={`/instructor/assessments/${assessmentId}/report/${Number(slot.student.userId)}`}
                         className="inline-flex items-center justify-center h-7 w-7 rounded-lg text-indigo-600 hover:bg-indigo-50 hover:text-indigo-800"
                         title="View student result / report"
                       >
                         <FileText className="h-4 w-4" />
                       </Link>
                     ) : (
                       <span className="text-xs text-gray-400">—</span>
                     )}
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

      <ConfirmDialog
        isOpen={confirmDeleteAll}
        onClose={() => setConfirmDeleteAll(false)}
        onConfirm={async () => {
          setConfirmDeleteAll(false);
          deleteAllMutation.mutate();
        }}
        title="Delete All Bookings"
        message={`Are you sure you want to delete all ${slots.length} booking(s) for this assessment? This also removes their submissions, results, violations and monitoring sessions. This action cannot be undone.`}
        confirmLabel="Delete All"
        variant="danger"
      />
    </div>
  );
}
