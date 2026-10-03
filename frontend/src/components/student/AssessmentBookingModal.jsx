import { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  Calendar, Clock, Users, CheckCircle2, AlertCircle,
  ChevronRight, MapPin, Hourglass, ArrowRight, ShieldAlert, Sparkles
} from 'lucide-react';
import api from '../../lib/axios';
import { getBookableSlots, bookBookingSlot } from '../../features/assessment/assessmentService';
import LoadingSpinner from '../common/LoadingSpinner';
import Button from '../ui/Button';
import Modal from '../ui/Modal';
import { cn, formatISTDateTime } from '../../lib/utils';
import { toast } from 'react-hot-toast';

function fmtSlotDateTime(iso) {
  if (!iso) return '—';
  return formatISTDateTime(iso, {
    day: '2-digit', month: '2-digit', year: 'numeric',
    hour: '2-digit', minute: '2-digit', hour12: false,
  });
}

function fmtAvailableSlot(slot) {
  const capacity = slot?.maxCapacity != null
    ? ` · ${slot.bookedCount ?? 0}/${slot.maxCapacity} booked · ${slot.remainingCapacity ?? 0} left`
    : '';
  if (slot?.date && slot?.startTime && slot?.endTime) {
    return `${fmtSlotDateTime(`${slot.date}T${slot.startTime}:00`)} - ${slot.endTime}${capacity}`;
  }
  return `${slot?.label || 'Unavailable time window'}${capacity}`;
}

export default function AssessmentBookingModal({ isOpen, onClose, courseId, levelId, onSlotBooked }) {
  const queryClient = useQueryClient();
  const [selectedSlotId, setSelectedSlotId] = useState('');

  const { data: assessmentData, isLoading, isError, refetch } = useQuery({
    queryKey: ['level-assessment', levelId],
    queryFn: async () => {
      const res = await api.get(`/student/levels/${levelId}/assessment`);
      return res.data;
    },
    enabled: !!levelId && isOpen,
  });

  const { data: bookableSlots = [], isLoading: isLoadingSlots } = useQuery({
    queryKey: ['bookable-slots', assessmentData?.assessmentId],
    queryFn: () => getBookableSlots(assessmentData.assessmentId),
    enabled: !!assessmentData?.assessmentId && isOpen,
    refetchInterval: isOpen ? 15000 : false, // Poll every 15s so slots opening/filling update in real-time
  });

  const bookMutation = useMutation({
    mutationFn: (slotId) => bookBookingSlot(slotId, assessmentData.assessmentId),
    onSuccess: () => {
      toast.success('Assessment slot booked successfully!');
      queryClient.invalidateQueries({ queryKey: ['level-assessment', levelId] });
      queryClient.invalidateQueries({ queryKey: ['level-dashboard', levelId] });
      queryClient.invalidateQueries({ queryKey: ['course-levels', courseId] });
      queryClient.invalidateQueries({ queryKey: ['bookable-slots', assessmentData?.assessmentId] });
      queryClient.invalidateQueries({ queryKey: ['admin-booking-slots'] });
      queryClient.invalidateQueries({ queryKey: ['my-courses'] });
      setSelectedSlotId('');
      if (onSlotBooked) {
        onSlotBooked();
      }
      onClose();
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to book slot');
    },
  });

  const isEligible = assessmentData?.eligible === true;
  const isLocked = assessmentData && !isEligible && (assessmentData.assessmentStatus === 'LOCKED' || !assessmentData.eligible);
  const isFailed = assessmentData?.assessmentStatus === 'FAILED';
  const isBooked = assessmentData?.assessmentStatus === 'BOOKED';
  const attemptsExhausted = assessmentData?.cycleAttemptLimit && assessmentData?.cycleAttemptsUsed >= assessmentData?.cycleAttemptLimit;
  const hasResult = assessmentData?.assessmentId && (assessmentData.assessmentStatus === 'PASSED' || assessmentData.assessmentStatus === 'FAILED');
  const isPendingResult = assessmentData?.assessmentStatus === 'SUBMITTED' || assessmentData?.assessmentStatus === 'EVALUATING';
  const assessmentHref = assessmentData?.assessmentId
    ? `/student/assessment/${assessmentData.assessmentId}/guidelines`
    : null;

  const handleClose = () => {
    setSelectedSlotId('');
    onClose();
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={handleClose}
      title={isBooked ? 'Assessment Booking' : 'Book Assessment Slot'}
      subtitle={isBooked ? 'View your booked assessment slot details' : 'Select an available time slot for your assessment'}
      size="md"
      icon={Calendar}
    >
      {isLoading ? (
        <div className="py-8 flex justify-center items-center">
          <LoadingSpinner message="Loading assessment slot details..." />
        </div>
      ) : isError || !assessmentData ? (
        <div className="text-center py-6">
          <AlertCircle className="h-10 w-10 mx-auto text-rose-500 mb-2" />
          <p className="text-sm font-semibold text-gray-800">Unable to load assessment details</p>
          <p className="text-xs text-gray-500 mt-1 mb-4">Please check your connection and try again.</p>
          <Button variant="secondary" size="sm" onClick={() => refetch()}>
            Retry
          </Button>
        </div>
      ) : isLocked ? (
        <div className="text-center py-6 space-y-3">
          <div className="h-12 w-12 rounded-2xl bg-amber-50 text-amber-600 flex items-center justify-center mx-auto">
            <ShieldAlert className="h-6 w-6" />
          </div>
          <h4 className="text-sm font-bold text-gray-900">Assessment Locked</h4>
          <p className="text-xs text-gray-500 max-w-sm mx-auto leading-relaxed">
            {!assessmentData.learningCompleted && 'Complete all learning lessons first.'}
            {assessmentData.learningCompleted && !assessmentData.quizPassed && assessmentData.hasQuiz && 'Pass the level quiz to unlock this assessment slot.'}
            {assessmentData.learningCompleted && !assessmentData.quizPassed && !assessmentData.hasQuiz && 'Complete the learning content to unlock the assessment.'}
          </p>
          <Button variant="secondary" size="sm" onClick={handleClose}>
            Close
          </Button>
        </div>
      ) : (
        <div className="space-y-4">
          {/* Assessment Summary Card */}
          <div className="rounded-xl bg-gradient-to-r from-slate-50 to-indigo-50/40 border border-slate-200/90 p-3.5 space-y-1.5 shadow-xs">
            <div className="flex items-center justify-between text-xs">
              <span className="font-semibold text-gray-700">Assessment</span>
              <span className="font-bold text-indigo-950 truncate max-w-[200px]">{assessmentData.title || 'Level Assessment'}</span>
            </div>
            <div className="flex items-center justify-between text-xs">
              <span className="font-semibold text-gray-700">Duration</span>
              <span className="font-bold text-slate-800">{assessmentData.durationMinutes || 30} minutes</span>
            </div>
            {assessmentData.attemptCycle != null && (
              <div className="flex items-center justify-between text-xs text-gray-500">
                <span>Attempts</span>
                <span className="font-medium text-slate-700">
                  {assessmentData.cycleAttemptsUsed ?? 0}
                  {assessmentData.cycleAttemptLimit ? ` / ${assessmentData.cycleAttemptLimit}` : ''}
                  {assessmentData.attemptCycle ? ` (cycle ${assessmentData.attemptCycle})` : ''}
                </span>
              </div>
            )}
          </div>

          {/* Booked State */}
          {isBooked && (
            <div className="bg-amber-50 border border-amber-200/90 rounded-xl p-4 text-center space-y-3">
              <div className="h-10 w-10 rounded-full bg-amber-100 text-amber-600 flex items-center justify-center mx-auto">
                <Clock className="h-5 w-5" />
              </div>
              <div>
                <h4 className="text-sm font-bold text-amber-900">Assessment Slot Booked</h4>
                <p className="text-xs text-amber-700 mt-0.5">You have a confirmed slot for this assessment.</p>
              </div>

              {assessmentData.bookingStartDateTime && (
                <div className="bg-white/80 rounded-lg border border-amber-200 p-2.5 text-xs text-amber-800 font-medium">
                  <div>
                    📅 Slot: {fmtSlotDateTime(assessmentData.bookingStartDateTime)}
                    {assessmentData.bookingEndDateTime && ` → ${fmtSlotDateTime(assessmentData.bookingEndDateTime)}`}
                  </div>
                  {assessmentData.bookingDurationMinutes && (
                    <div className="mt-0.5 text-amber-700">Duration: {assessmentData.bookingDurationMinutes} min</div>
                  )}
                </div>
              )}

              {assessmentData.bookingVenueName && (
                <p className="text-xs text-amber-700 flex items-center justify-center gap-1 font-medium">
                  <MapPin className="h-3.5 w-3.5" /> Venue: {assessmentData.bookingVenueName}
                </p>
              )}

              {assessmentHref && (
                <Link
                  to={assessmentHref}
                  onClick={handleClose}
                  className="w-full inline-flex items-center justify-center gap-2 bg-amber-600 hover:bg-amber-700 active:bg-amber-800 text-white text-xs font-bold py-2.5 px-4 rounded-xl shadow-sm transition-all"
                >
                  <Sparkles className="h-4 w-4" /> Go to Assessment
                  <ArrowRight className="h-4 w-4" />
                </Link>
              )}
            </div>
          )}

          {/* Result Pending */}
          {isPendingResult && (
            <div className="bg-amber-50 border border-amber-200 rounded-xl p-4 text-center space-y-3">
              <Hourglass className="h-8 w-8 mx-auto text-amber-500" />
              <div>
                <h4 className="text-sm font-bold text-amber-900">Result Pending</h4>
                <p className="text-xs text-amber-700 mt-1">
                  Your assessment has been submitted. The instructor will review it and issue a decision.
                </p>
              </div>
              <Link
                to={`/student/assessment/${assessmentData.assessmentId}/result`}
                onClick={handleClose}
                className="inline-flex items-center justify-center gap-2 text-amber-800 font-bold text-xs hover:text-amber-950"
              >
                View Submission Status <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </div>
          )}

          {/* Failed State & Attempts Exhausted */}
          {isFailed && !isBooked && attemptsExhausted && (
            <div className="bg-rose-50 border border-rose-200 rounded-xl p-4 text-center space-y-2.5">
              <AlertCircle className="h-8 w-8 mx-auto text-rose-500" />
              <h4 className="text-sm font-bold text-rose-900">Attempts Exhausted</h4>
              <p className="text-xs text-rose-700 leading-relaxed">
                You have reached the maximum number of attempts for this cycle. Complete the learning content again to unlock a fresh cycle.
              </p>
            </div>
          )}

          {/* Booking Available Form (Initial Booking or Reattempt Booking) */}
          {((isEligible && !isBooked && !isPendingResult) || (isFailed && !isBooked && !attemptsExhausted)) && (
            <div className="space-y-4 pt-1">
              {isFailed && (
                <div className="rounded-lg bg-rose-50 border border-rose-200 p-2.5 text-xs text-rose-700 flex items-center gap-2">
                  <AlertCircle className="h-4 w-4 text-rose-500 shrink-0" />
                  <span>Previous attempt did not pass. Choose a new slot to reattempt.</span>
                </div>
              )}

              {isLoadingSlots ? (
                <div className="py-4 text-center">
                  <LoadingSpinner message="Checking available slots..." />
                </div>
              ) : bookableSlots.length === 0 ? (
                <div className="text-center py-5 px-3 bg-slate-50 border border-slate-200/80 rounded-xl space-y-1.5">
                  <Users className="h-8 w-8 mx-auto text-slate-400 mb-1" />
                  <p className="text-xs font-bold text-slate-700">No booking slots available right now</p>
                  <p className="text-[11px] text-slate-500 max-w-xs mx-auto leading-normal">
                    There are no open time windows at this moment. Please check back shortly as instructors publish new assessment slots.
                  </p>
                </div>
              ) : (
                <div className="space-y-3.5">
                  <div>
                    <label htmlFor="available-slot-select" className="block text-xs font-bold text-gray-800 mb-1.5">
                      Select Available Slot
                    </label>
                    <select
                      id="available-slot-select"
                      value={selectedSlotId}
                      onChange={(e) => setSelectedSlotId(e.target.value)}
                      className="w-full rounded-xl border border-gray-300 bg-white py-2.5 px-3 text-xs font-medium text-gray-900 focus:outline-none focus:ring-2 focus:ring-indigo-500/30 focus:border-indigo-500"
                    >
                      <option value="">-- Choose a slot --</option>
                      {bookableSlots.map((slot) => (
                        <option key={slot.slotId} value={slot.slotId}>
                          {fmtAvailableSlot(slot)}
                        </option>
                      ))}
                    </select>
                  </div>

                  <Button
                    variant="primary"
                    className="w-full justify-center bg-indigo-600 hover:bg-indigo-700 py-2.5 font-bold text-xs shadow-md"
                    disabled={!selectedSlotId || bookMutation.isPending}
                    loading={bookMutation.isPending}
                    onClick={() => bookMutation.mutate(Number(selectedSlotId))}
                  >
                    {isFailed ? 'Confirm Reattempt Slot' : 'Confirm Book Slot'} <ChevronRight className="h-4 w-4 ml-1" />
                  </Button>

                  {bookMutation.isError && (
                    <p className="text-xs text-rose-600 text-center font-medium">
                      {bookMutation.error?.response?.data?.message || 'Failed to book slot'}
                    </p>
                  )}
                </div>
              )}
            </div>
          )}

          {/* Completed / Passed Result */}
          {hasResult && assessmentData.assessmentStatus === 'PASSED' && (
            <div className="bg-emerald-50 border border-emerald-200 rounded-xl p-4 text-center space-y-2.5">
              <CheckCircle2 className="h-8 w-8 mx-auto text-emerald-500" />
              <h4 className="text-sm font-bold text-emerald-900">Assessment Passed</h4>
              <p className="text-xs text-emerald-700">You have successfully passed this assessment.</p>
              <Link
                to={`/student/assessment/${assessmentData.assessmentId}/result`}
                onClick={handleClose}
                className="inline-flex items-center gap-1.5 text-xs font-bold text-emerald-700 hover:text-emerald-900"
              >
                View Assessment Results <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </div>
          )}
        </div>
      )}
    </Modal>
  );
}
