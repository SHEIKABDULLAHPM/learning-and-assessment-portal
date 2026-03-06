import { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  Calendar, Clock, MapPin, Users, BookOpen, CheckCircle2,
  AlertCircle, ArrowRight
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import {
  getAvailableAssessments, getMySlots, bookSlot, ASSESSMENT_STATUS, SLOT_STATUS
} from '../../features/assessment/assessmentService';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import toast from 'react-hot-toast';

export default function AssessmentSlotsPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const [activeTab, setActiveTab] = useState('available');

  const { data: availableAssessments = [], isLoading: loadingAvailable } = useQuery({
    queryKey: ['available-assessments'],
    queryFn: getAvailableAssessments,
  });

  const { data: mySlots = [], isLoading: loadingSlots } = useQuery({
    queryKey: ['my-slots', user?.userId],
    queryFn: () => getMySlots(user?.userId),
    enabled: !!user?.userId,
  });

  const bookMutation = useMutation({
    mutationFn: ({ assessmentId }) => bookSlot(assessmentId, user.userId),
    onSuccess: () => {
      toast.success('Slot booked successfully!');
      queryClient.invalidateQueries({ queryKey: ['available-assessments'] });
      queryClient.invalidateQueries({ queryKey: ['my-slots'] });
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to book slot');
    },
  });

  const bookedAssessmentIds = new Set(mySlots.map((s) => s.assessment?.assessmentId));

  const formatDate = (dateStr) => {
    if (!dateStr) return '';
    const d = new Date(dateStr);
    return d.toLocaleDateString('en-US', {
      weekday: 'short', year: 'numeric', month: 'short', day: 'numeric',
    });
  };

  const formatTime = (dateStr) => {
    if (!dateStr) return '';
    const d = new Date(dateStr);
    return d.toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit' });
  };

  if (loadingAvailable || loadingSlots) {
    return <LoadingSpinner message="Loading assessments..." className="h-64" />;
  }

  return (
    <div>
      <div className="mb-8">
        <h1 className="text-3xl font-bold text-gray-900">Assessment Slots</h1>
        <p className="mt-1 text-gray-500">View available assessments and manage your bookings.</p>
      </div>

      {/* Tabs */}
      <div className="flex border-b border-gray-200 mb-6">
        <button
          onClick={() => setActiveTab('available')}
          className={`px-6 py-3 text-sm font-medium border-b-2 transition-colors ${
            activeTab === 'available'
              ? 'border-green-500 text-green-600'
              : 'border-transparent text-gray-500 hover:text-gray-700'
          }`}
        >
          Available Assessments
        </button>
        <button
          onClick={() => setActiveTab('booked')}
          className={`px-6 py-3 text-sm font-medium border-b-2 transition-colors ${
            activeTab === 'booked'
              ? 'border-green-500 text-green-600'
              : 'border-transparent text-gray-500 hover:text-gray-700'
          }`}
        >
          My Bookings ({mySlots.length})
        </button>
      </div>

      {/* Available Assessments */}
      {activeTab === 'available' && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          {availableAssessments.length === 0 ? (
            <div className="col-span-2 text-center py-16">
              <Calendar className="h-12 w-12 mx-auto text-gray-300 mb-4" />
              <p className="text-gray-500">No assessments available at the moment.</p>
            </div>
          ) : (
            availableAssessments.map((assessment) => {
              const isBooked = bookedAssessmentIds.has(assessment.assessmentId);
              const slotsLeft = assessment.totalSlots - (assessment.bookedSlots || 0);

              return (
                <div
                  key={assessment.assessmentId}
                  className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden hover:shadow-md transition-shadow"
                >
                  <div className="p-6">
                    <div className="flex items-start justify-between mb-3">
                      <h3 className="text-lg font-semibold text-gray-900">{assessment.title}</h3>
                      <span className={`px-2.5 py-0.5 text-xs font-medium rounded-full ${
                        ASSESSMENT_STATUS[assessment.status]?.bg || 'bg-gray-100'
                      } ${ASSESSMENT_STATUS[assessment.status]?.color || 'text-gray-500'}`}>
                        {ASSESSMENT_STATUS[assessment.status]?.label || assessment.status}
                      </span>
                    </div>

                    {assessment.description && (
                      <p className="text-sm text-gray-500 mb-4 line-clamp-2">{assessment.description}</p>
                    )}

                    <div className="space-y-2 text-sm text-gray-600">
                      <div className="flex items-center gap-2">
                        <BookOpen className="h-4 w-4 text-gray-400" />
                        <span>{assessment.course?.title || 'Course'}</span>
                      </div>
                      <div className="flex items-center gap-2">
                        <Users className="h-4 w-4 text-gray-400" />
                        <span>{assessment.instructor?.fullName || 'Instructor'}</span>
                      </div>
                      <div className="flex items-center gap-2">
                        <Calendar className="h-4 w-4 text-gray-400" />
                        <span>{formatDate(assessment.scheduledAt)}</span>
                      </div>
                      <div className="flex items-center gap-2">
                        <Clock className="h-4 w-4 text-gray-400" />
                        <span>{formatTime(assessment.scheduledAt)} · {assessment.durationMinutes} min</span>
                      </div>
                      {assessment.venue && (
                        <div className="flex items-center gap-2">
                          <MapPin className="h-4 w-4 text-gray-400" />
                          <span>{assessment.venue}</span>
                        </div>
                      )}
                    </div>

                    <div className="mt-4 flex items-center justify-between">
                      <span className={`text-xs font-medium ${
                        slotsLeft > 5 ? 'text-green-600' : slotsLeft > 0 ? 'text-yellow-600' : 'text-red-600'
                      }`}>
                        {slotsLeft > 0 ? `${slotsLeft} slots available` : 'No slots left'}
                      </span>

                      {isBooked ? (
                        <span className="inline-flex items-center gap-1.5 px-3 py-1.5 text-sm font-medium text-green-700 bg-green-50 rounded-lg">
                          <CheckCircle2 className="h-4 w-4" />
                          Booked
                        </span>
                      ) : (
                        <button
                          onClick={() => bookMutation.mutate({ assessmentId: assessment.assessmentId })}
                          disabled={slotsLeft <= 0 || bookMutation.isPending}
                          className="px-4 py-1.5 text-sm font-medium text-white bg-green-600 hover:bg-green-700 rounded-lg transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
                        >
                          {bookMutation.isPending ? 'Booking...' : 'Book Slot'}
                        </button>
                      )}
                    </div>
                  </div>
                </div>
              );
            })
          )}
        </div>
      )}

      {/* My Bookings */}
      {activeTab === 'booked' && (
        <div className="space-y-4">
          {mySlots.length === 0 ? (
            <div className="text-center py-16">
              <AlertCircle className="h-12 w-12 mx-auto text-gray-300 mb-4" />
              <p className="text-gray-500">You haven't booked any assessment slots yet.</p>
            </div>
          ) : (
            mySlots.map((slot) => (
              <div
                key={slot.slotId}
                className="bg-white rounded-xl shadow-sm border border-gray-200 p-6 flex items-center justify-between"
              >
                <div className="flex-1">
                  <div className="flex items-center gap-3 mb-2">
                    <h3 className="text-lg font-semibold text-gray-900">
                      {slot.assessment?.title || 'Assessment'}
                    </h3>
                    <span className={`px-2.5 py-0.5 text-xs font-medium rounded-full ${
                      SLOT_STATUS[slot.status]?.bg || 'bg-gray-100'
                    } ${SLOT_STATUS[slot.status]?.color || 'text-gray-500'}`}>
                      {SLOT_STATUS[slot.status]?.label || slot.status}
                    </span>
                  </div>
                  <div className="flex items-center gap-6 text-sm text-gray-500">
                    <div className="flex items-center gap-1.5">
                      <Calendar className="h-3.5 w-3.5" />
                      {formatDate(slot.assessment?.scheduledAt)}
                    </div>
                    <div className="flex items-center gap-1.5">
                      <Clock className="h-3.5 w-3.5" />
                      {formatTime(slot.assessment?.scheduledAt)}
                    </div>
                    {slot.assessment?.venue && (
                      <div className="flex items-center gap-1.5">
                        <MapPin className="h-3.5 w-3.5" />
                        {slot.assessment.venue}
                      </div>
                    )}
                  </div>
                </div>

                {slot.status === 'BOOKED' || slot.status === 'CONFIRMED' ? (
                  <Link
                    to={`/student/assessment/${slot.assessment?.assessmentId}/guidelines`}
                    className="inline-flex items-center gap-2 px-4 py-2 text-sm font-medium text-white bg-green-600 hover:bg-green-700 rounded-lg transition-colors"
                  >
                    Start Assessment
                    <ArrowRight className="h-4 w-4" />
                  </Link>
                ) : slot.status === 'COMPLETED' ? (
                  <Link
                    to={`/student/assessment/${slot.assessment?.assessmentId}/result`}
                    className="inline-flex items-center gap-2 px-4 py-2 text-sm font-medium text-green-700 bg-green-50 hover:bg-green-100 rounded-lg transition-colors"
                  >
                    View Result
                    <ArrowRight className="h-4 w-4" />
                  </Link>
                ) : null}
              </div>
            ))
          )}
        </div>
      )}
    </div>
  );
}
