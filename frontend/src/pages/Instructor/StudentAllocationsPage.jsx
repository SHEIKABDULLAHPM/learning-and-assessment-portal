import { useParams, Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { ArrowLeft, Users, Calendar, MapPin, Clock, UserCheck, UserX } from 'lucide-react';
import { getAssessmentSlots, SLOT_STATUS } from '../../features/assessment/assessmentService';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';

export default function StudentAllocationsPage() {
  const { assessmentId } = useParams();

  const { data: assessment } = useQuery({
    queryKey: ['assessment-detail', assessmentId],
    queryFn: async () => {
      const res = await api.get(`/assessments/${assessmentId}`);
      return res.data;
    },
  });

  const { data: slots = [], isLoading } = useQuery({
    queryKey: ['assessment-slots', assessmentId],
    queryFn: () => getAssessmentSlots(assessmentId),
  });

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
                <th className="px-5 py-3 text-left text-xs font-semibold text-gray-500 uppercase">Booked At</th>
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
                          {(slot.studentName || slot.studentEmail || 'S').charAt(0).toUpperCase()}
                        </span>
                      </div>
                      <span className="text-sm font-medium text-gray-900">
                        {slot.studentName || 'Student'}
                      </span>
                    </div>
                  </td>
                  <td className="px-5 py-3 text-sm text-gray-500">{slot.studentEmail || '—'}</td>
                  <td className="px-5 py-3">
                    <span className={`inline-flex items-center gap-1 px-2 py-0.5 text-xs font-semibold rounded-full ${slotStatusColors[slot.status] || 'bg-gray-100 text-gray-600'}`}>
                      {slot.status === 'COMPLETED' || slot.status === 'CONFIRMED' ? (
                        <UserCheck className="h-3 w-3" />
                      ) : slot.status === 'CANCELLED' ? (
                        <UserX className="h-3 w-3" />
                      ) : null}
                      {SLOT_STATUS[slot.status]?.label || slot.status}
                    </span>
                  </td>
                  <td className="px-5 py-3 text-sm text-gray-500">
                    {slot.bookedAt ? new Date(slot.bookedAt).toLocaleString() : '—'}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
