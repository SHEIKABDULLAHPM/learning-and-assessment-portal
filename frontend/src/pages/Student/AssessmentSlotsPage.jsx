import { useState } from 'react';
import { useQuery, useMutation, useQueryClient, useQueries } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  Calendar, Clock, MapPin, Users, BookOpen, CheckCircle2,
  AlertCircle, ArrowRight, Lock, Unlock
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import {
  getAvailableAssessments, getMySlots, bookSlot, getSlotSchedule, getAssessmentUnlockStatus,
  ASSESSMENT_STATUS, SLOT_STATUS
} from '../../features/assessment/assessmentService';
import SlotCalendar from '../../components/student/SlotCalendar';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import toast from 'react-hot-toast';

export default function AssessmentSlotsPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const [activeTab, setActiveTab] = useState('available');
  const [selectedSlots, setSelectedSlots] = useState({});
  const [confirmBooking, setConfirmBooking] = useState(null);

  const { data: availableAssessments = [], isLoading: loadingAvailable } = useQuery({
    queryKey: ['available-assessments'],
    queryFn: getAvailableAssessments,
  });

  const { data: mySlots = [], isLoading: loadingSlots } = useQuery({
    queryKey: ['my-slots', user?.userId],
    queryFn: () => getMySlots(user?.userId),
    enabled: !!user?.userId,
  });

  // Fetch unlock status for each assessment
  const unlockQueries = useQueries({
    queries: availableAssessments.map((assessment) => ({
      queryKey: ['assessment-unlock', assessment.assessmentId, user?.userId],
      queryFn: () => getAssessmentUnlockStatus(assessment.assessmentId, user?.userId),
      enabled: !!user?.userId,
    })),
  });

  const unlockStatusByAssessment = availableAssessments.reduce((acc, assessment, idx) => {
    acc[assessment.assessmentId] = unlockQueries[idx]?.data || { unlocked: false, reason: 'Checking...' };
    return acc;
  }, {});

  const slotScheduleQueries = useQueries({
    queries: availableAssessments.map((assessment) => ({
      queryKey: ['slot-schedule', assessment.assessmentId],
      queryFn: () => getSlotSchedule(assessment.assessmentId),
      enabled: activeTab === 'available',
    })),
  });

  const slotSchedulesByAssessment = availableAssessments.reduce((acc, assessment, idx) => {
    acc[assessment.assessmentId] = slotScheduleQueries[idx]?.data || [];
    return acc;
  }, {});

  const bookMutation = useMutation({
    mutationFn: ({ assessmentId, payload }) => bookSlot(assessmentId, user.userId, payload),
    onSuccess: () => {
      toast.success('Slot booked successfully!');
      queryClient.invalidateQueries({ queryKey: ['available-assessments'] });
      queryClient.invalidateQueries({ queryKey: ['my-slots'] });
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to book slot');
    },
  });

  const activeBookingStatuses = new Set(['BOOKED', 'CONFIRMED', 'IN_PROGRESS']);
  const bookedAssessmentIds = new Set(
    mySlots
      .filter((s) => activeBookingStatuses.has(s.status))
      .map((s) => s.assessment?.assessmentId)
  );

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

  const formatSlotTime = (timeStr) => {
    if (!timeStr) return '';
    const [h, m] = timeStr.split(':').map(Number);
    const d = new Date();
    d.setHours(h, m || 0, 0, 0);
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
              const unlockStatus = unlockStatusByAssessment[assessment.assessmentId] || {};
              const isUnlocked = unlockStatus.unlocked;
              const slotsLeft = assessment.totalSlots - (assessment.bookedSlots || 0);
              const schedule = slotSchedulesByAssessment[assessment.assessmentId] || [];

              const selected = selectedSlots[assessment.assessmentId] || {};
              const dateSchedule = schedule.find((d) => d.date === selected.slotDate);
              const slotSchedule = dateSchedule?.slots?.find((s) => s.slotIndex === Number(selected.slotIndex));

              return (
                <div
                  key={assessment.assessmentId}
                  className={`bg-white rounded-xl shadow-sm border overflow-hidden hover:shadow-md transition-shadow ${
                    !isUnlocked ? 'border-yellow-200 opacity-90' : 'border-gray-200'
                  }`}
                >
                  <div className="p-6">
                    <div className="flex items-start justify-between mb-3">
                      <h3 className="text-lg font-semibold text-gray-900">{assessment.title}</h3>
                      <div className="flex items-center gap-2">
                        {isUnlocked ? (
                          <span className="flex items-center gap-1 px-2 py-0.5 text-xs font-medium text-green-700 bg-green-50 rounded-full">
                            <Unlock className="h-3 w-3" /> Unlocked
                          </span>
                        ) : (
                          <span className="flex items-center gap-1 px-2 py-0.5 text-xs font-medium text-yellow-700 bg-yellow-50 rounded-full">
                            <Lock className="h-3 w-3" /> Locked
                          </span>
                        )}
                        <span className={`px-2.5 py-0.5 text-xs font-medium rounded-full ${
                          ASSESSMENT_STATUS[assessment.status]?.bg || 'bg-gray-100'
                        } ${ASSESSMENT_STATUS[assessment.status]?.color || 'text-gray-500'}`}>
                          {ASSESSMENT_STATUS[assessment.status]?.label || assessment.status}
                        </span>
                      </div>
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

                    {/* Lock reason */}
                    {!isUnlocked && unlockStatus.reason && (
                      <div className="mt-3 flex items-start gap-2 p-3 bg-yellow-50 border border-yellow-200 rounded-lg">
                        <Lock className="h-4 w-4 text-yellow-600 mt-0.5 flex-shrink-0" />
                        <p className="text-xs text-yellow-700">{unlockStatus.reason}</p>
                      </div>
                    )}

                    {/* Booking UI - only show if unlocked */}
                    {isUnlocked && (
                      <div className="mt-4 space-y-2">
                        <label className="block text-xs font-semibold text-gray-500 uppercase">Select Date</label>
                        <SlotCalendar
                          schedule={schedule}
                          selectedDate={selected.slotDate}
                          onSelect={(date) => setSelectedSlots((prev) => ({
                            ...prev,
                            [assessment.assessmentId]: { slotDate: date, slotIndex: '' },
                          }))}
                          disabled={isBooked}
                        />

                        <label className="block text-xs font-semibold text-gray-500 uppercase">Select Time Slot</label>
                        <select
                          value={selected.slotIndex || ''}
                          onChange={(e) => setSelectedSlots((prev) => ({
                            ...prev,
                            [assessment.assessmentId]: {
                              ...(prev[assessment.assessmentId] || {}),
                              slotIndex: e.target.value,
                            },
                          }))}
                          className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
                          disabled={!selected.slotDate || isBooked}
                        >
                          <option value="">Choose slot</option>
                          {(dateSchedule?.slots || [])
                            .filter((slot) => slot.available)
                            .map((slot) => (
                              <option key={slot.slotIndex} value={slot.slotIndex}>
                                {slot.label}
                              </option>
                            ))}
                        </select>
                      </div>
                    )}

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
                      ) : isUnlocked ? (
                        <button
                          onClick={() => setConfirmBooking({
                            assessmentId: assessment.assessmentId,
                            payload: {
                              slotDate: selected.slotDate,
                              slotIndex: Number(selected.slotIndex),
                            },
                          })}
                          disabled={slotsLeft <= 0 || bookMutation.isPending || !selected.slotDate || !selected.slotIndex || !slotSchedule?.available}
                          className="px-4 py-1.5 text-sm font-medium text-white bg-green-600 hover:bg-green-700 rounded-lg transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
                        >
                          {bookMutation.isPending ? 'Booking...' : 'Book Slot'}
                        </button>
                      ) : (
                        <span className="text-xs text-yellow-600 font-medium">Complete prerequisites to unlock</span>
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
                      {slot.slotDate ? formatDate(`${slot.slotDate}T00:00:00`) : formatDate(slot.assessment?.scheduledAt)}
                    </div>
                    <div className="flex items-center gap-1.5">
                      <Clock className="h-3.5 w-3.5" />
                      {slot.slotTime ? formatSlotTime(slot.slotTime) : formatTime(slot.assessment?.scheduledAt)}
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

      <ConfirmDialog
        isOpen={!!confirmBooking}
        onClose={() => setConfirmBooking(null)}
        onConfirm={async () => {
          const cb = confirmBooking;
          setConfirmBooking(null);
          bookMutation.mutate(cb);
        }}
        title="Book Slot"
        message="Are you sure you want to book this assessment slot?"
        confirmLabel="Book"
        variant="primary"
      />
    </div>
  );
}
