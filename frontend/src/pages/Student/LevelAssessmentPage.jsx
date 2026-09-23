import { useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  ClipboardCheck, Lock, CheckCircle2, AlertCircle, Calendar, Clock,
  ArrowRight, Users, FileText, ChevronRight, MapPin, Hourglass
} from 'lucide-react';
import api from '../../lib/axios';
import { getBookableSlots, bookBookingSlot } from '../../features/assessment/assessmentService';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Button from '../../components/ui/Button';
import Modal from '../../components/ui/Modal';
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

export default function LevelAssessmentPage() {
  const { courseId, levelId } = useParams();
  const queryClient = useQueryClient();
  const [showBookingModal, setShowBookingModal] = useState(false);
  const [selectedSlotId, setSelectedSlotId] = useState('');

  const { data: assessmentData, isLoading, isError } = useQuery({
    queryKey: ['level-assessment', levelId],
    queryFn: async () => {
      const res = await api.get(`/student/levels/${levelId}/assessment`);
      return res.data;
    },
  });

  const { data: bookableSlots = [] } = useQuery({
    queryKey: ['bookable-slots-v2', assessmentData?.assessmentId],
    queryFn: () => getBookableSlots(assessmentData.assessmentId),
    enabled: !!assessmentData?.assessmentId,
    refetchInterval: 15000, // Poll every 15s so slots opening / filling update in real-time.
  });

  const bookMutation = useMutation({
    mutationFn: (slotId) => bookBookingSlot(slotId, assessmentData.assessmentId),
    onSuccess: () => {
      toast.success('Assessment slot booked');
      queryClient.invalidateQueries({ queryKey: ['level-assessment', levelId] });
      queryClient.invalidateQueries({ queryKey: ['level-dashboard', levelId] });
      queryClient.invalidateQueries({ queryKey: ['bookable-slots-v2', assessmentData?.assessmentId] });
      queryClient.invalidateQueries({ queryKey: ['admin-booking-slots'] });
      setShowBookingModal(false);
      setSelectedSlotId('');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to book slot'),
  });

  if (isLoading) return <LoadingSpinner message="Loading assessment..." className="h-64" />;
  if (isError) return (
    <div className="p-8 text-center">
      <div className="text-red-500 font-medium">Unable to load assessment data.</div>
      <p className="text-sm text-gray-500 mt-1">Please try again later.</p>
    </div>
  );
  if (!assessmentData) return <div className="p-8 text-center text-red-500">Assessment not found.</div>;

  const isEligible = assessmentData.eligible && assessmentData.allModulesCompleted !== false && assessmentData.allQuizzesPassed !== false;
  const isLocked = !isEligible && (assessmentData.assessmentStatus === 'LOCKED' || !assessmentData.eligible);
  const isFailed = assessmentData.assessmentStatus === 'FAILED';
  const isBooked = assessmentData.assessmentStatus === 'BOOKED';
  const attemptsExhausted = assessmentData.cycleAttemptLimit && assessmentData.cycleAttemptsUsed >= assessmentData.cycleAttemptLimit;
  const hasResult = assessmentData.assessmentId && (assessmentData.assessmentStatus === 'PASSED' || assessmentData.assessmentStatus === 'FAILED');
  const isPendingResult = assessmentData.assessmentStatus === 'SUBMITTED' || assessmentData.assessmentStatus === 'EVALUATING';
  const assessmentHref = assessmentData.assessmentId
    ? `/student/assessment/${assessmentData.assessmentId}/guidelines`
    : null;

  return (
    <div className="animate-fadeIn">
      {/* Back link */}
      <Link
        to={`/student/courses/${courseId}`}
        className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 mb-4 transition-colors"
      >
        <ArrowRight className="h-4 w-4 rotate-180 mr-1.5" /> Back to Course
      </Link>

      {/* Header */}
      <div className="mb-6">
        <span className="text-xs font-semibold text-indigo-600 uppercase tracking-wide">Assessment</span>
        <h1 className="text-xl font-bold text-gray-900 mt-0.5">Level Assessment</h1>
        <p className="text-sm text-gray-500 mt-0.5">{assessmentData.title || 'Complete the assessment to finish this level'}</p>
      </div>

      <div className="max-w-lg mx-auto">
        {/* Locked state */}
        {isLocked && (
          <div className="bg-white rounded-xl border border-gray-200 shadow-sm p-8 text-center">
            <Lock className="h-10 w-10 mx-auto text-gray-300 mb-3" />
            <h3 className="text-lg font-semibold text-gray-700">Assessment Not Available</h3>
            <p className="text-gray-500 mt-2 text-sm">
              {assessmentData.allModulesCompleted === false && 'Complete all modules and lessons first.'}
              {assessmentData.allModulesCompleted !== false && assessmentData.allQuizzesPassed === false && 'Pass all module quizzes to unlock the assessment.'}
              {assessmentData.allModulesCompleted === undefined && !assessmentData.learningCompleted && 'Complete the learning content first.'}
              {assessmentData.allModulesCompleted === undefined && assessmentData.learningCompleted && !assessmentData.quizPassed && 'Pass the level quiz to unlock the assessment.'}
            </p>
            <Link
              to={courseId ? `/student/courses/${courseId}/learn` : '/student/my-courses'}
              className="mt-4 inline-flex items-center gap-2 text-indigo-600 hover:text-indigo-800 font-medium text-sm"
            >
              Back to Course Learning
            </Link>
          </div>
        )}

        {/* Prerequisites checklist */}
        {!isLocked && (
          <div className="bg-white rounded-xl border border-gray-200 shadow-sm p-5 mb-5">
            <h3 className="text-xs font-semibold text-gray-600 uppercase tracking-wide mb-3">Prerequisites</h3>
            <div className="space-y-2.5">
              <div className="flex items-center gap-3">
                {(assessmentData.allModulesCompleted ?? assessmentData.learningCompleted) ? (
                  <CheckCircle2 className="h-5 w-5 text-emerald-500 shrink-0" />
                ) : (
                  <AlertCircle className="h-5 w-5 text-gray-300 shrink-0" />
                )}
                <span className={cn('text-sm', (assessmentData.allModulesCompleted ?? assessmentData.learningCompleted) ? 'text-emerald-700' : 'text-gray-500')}>
                  {assessmentData.allModulesCompleted !== undefined ? 'All Modules & Lessons Completed' : 'Learning Content Completed'}
                </span>
              </div>
              <div className="flex items-center gap-3">
                {(assessmentData.allQuizzesPassed ?? assessmentData.quizPassed) ? (
                  <CheckCircle2 className="h-5 w-5 text-emerald-500 shrink-0" />
                ) : (
                  <AlertCircle className="h-5 w-5 text-gray-300 shrink-0" />
                )}
                <span className={cn('text-sm', (assessmentData.allQuizzesPassed ?? assessmentData.quizPassed) ? 'text-emerald-700' : 'text-gray-500')}>
                  {assessmentData.allQuizzesPassed !== undefined ? 'All Module Quizzes Passed' : 'Level Quiz Passed'}
                </span>
              </div>
            </div>
          </div>
        )}

        {/* Assessment info */}
        {!isLocked && assessmentData.assessmentId && (
          <div className="bg-white rounded-xl border border-gray-200 shadow-sm p-5 mb-5">
            <h3 className="text-xs font-semibold text-gray-600 uppercase tracking-wide mb-3">Assessment Details</h3>
            <div className="space-y-2.5">
              <div className="flex items-center gap-3 text-sm">
                <ClipboardCheck className="h-4 w-4 text-gray-400" />
                <span className="text-gray-600">Duration:</span>
                <span className="font-medium text-gray-900">{assessmentData.durationMinutes} minutes</span>
              </div>
              {assessmentData.scheduledAt && (
                <div className="flex items-center gap-3 text-sm">
                  <Calendar className="h-4 w-4 text-gray-400" />
                  <span className="text-gray-600">Scheduled:</span>
                  <span className="font-medium text-gray-900">{fmtSlotDateTime(assessmentData.scheduledAt)}</span>
                </div>
              )}
              <div className="flex items-center gap-3 text-sm">
                <Clock className="h-4 w-4 text-gray-400" />
                <span className="text-gray-600">Attempts:</span>
                <span className="font-medium text-gray-900">
                  {assessmentData.cycleAttemptsUsed}
                  {assessmentData.cycleAttemptLimit ? ` / ${assessmentData.cycleAttemptLimit}` : ''}
                  <span className="text-gray-400 font-normal"> · cycle {assessmentData.attemptCycle ?? 1}</span>
                </span>
              </div>
              {assessmentData.totalAttemptsUsed > 0 && (
                <div className="flex items-center gap-3 text-sm">
                  <span className="text-gray-600">Total:</span>
                  <span className="font-medium text-gray-900">{assessmentData.totalAttemptsUsed} attempt{assessmentData.totalAttemptsUsed === 1 ? '' : 's'} overall</span>
                </div>
              )}
            </div>
          </div>
        )}

        {/* Booked state */}
        {isBooked && (
          <div className="bg-amber-50 border border-amber-200 rounded-xl p-5 text-center mb-5">
            <Clock className="h-8 w-8 mx-auto text-amber-500 mb-2" />
            <h3 className="text-lg font-semibold text-amber-800">Assessment Booked</h3>
            <p className="text-amber-600 mt-1 text-sm">You have a booking for this assessment.</p>
            {assessmentData.bookingStartDateTime && (
              <p className="text-xs text-amber-700 mt-2">
                Slot: {fmtSlotDateTime(assessmentData.bookingStartDateTime)}
                {assessmentData.bookingEndDateTime && ` → ${fmtSlotDateTime(assessmentData.bookingEndDateTime)}`}
                {assessmentData.bookingDurationMinutes && ` (${assessmentData.bookingDurationMinutes} min)`}
              </p>
            )}
            {assessmentData.bookingVenueName && (
              <p className="text-xs text-amber-700 mt-1 inline-flex items-center justify-center gap-1">
                <MapPin className="h-3.5 w-3.5" /> Venue: {assessmentData.bookingVenueName}
              </p>
            )}
            {assessmentHref && (
              <Link
                to={assessmentHref}
                className="mt-4 inline-flex items-center gap-2 text-amber-700 hover:text-amber-900 font-medium text-sm"
              >
                Go to Assessment <ArrowRight className="h-4 w-4" />
              </Link>
            )}
          </div>
        )}

        {/* Result pending — Manual Correction awaiting the instructor verdict */}
        {isPendingResult && (
          <div className="bg-amber-50 border border-amber-200 rounded-xl p-5 text-center mb-5">
            <Hourglass className="h-8 w-8 mx-auto text-amber-500 mb-2" />
            <h3 className="text-lg font-semibold text-amber-800">Result Pending</h3>
            <p className="text-amber-600 mt-1 text-sm">
              Your assessment has been submitted. The instructor will review it and issue a
              decision. You cannot book a new slot until the result is decided.
            </p>
            {assessmentHref && (
              <Link
                to={`/student/assessment/${assessmentData.assessmentId}/result`}
                className="mt-4 inline-flex items-center gap-2 text-amber-700 hover:text-amber-900 font-medium text-sm"
              >
                View Submission Status <ArrowRight className="h-4 w-4" />
              </Link>
            )}
          </div>
        )}

        {/* Failed state — per-cycle (V062): remaining attempts auto-eligibly rebook;
            at the per-cycle cap the level resets and learning re-unlocks on the dashboard. */}
        {isFailed && !isBooked && (
          <div className="bg-white rounded-xl border border-gray-200 shadow-sm p-5 mb-5">
            <div className="text-center mb-4">
              <AlertCircle className="h-8 w-8 mx-auto text-red-500 mb-2" />
              <h3 className="text-lg font-semibold text-gray-900">Assessment Failed</h3>
              <p className="text-sm text-gray-500 mt-1">
                Attempts used this cycle: {assessmentData.cycleAttemptsUsed}
                {assessmentData.cycleAttemptLimit ? ` / ${assessmentData.cycleAttemptLimit}` : ''}
              </p>
            </div>

            {attemptsExhausted ? (
              <div className="mt-4">
                <p className="text-sm text-red-600 text-center">
                  You have reached the maximum number of attempts for this cycle. Your learning
                  and quiz progress for this level have been reset — complete them again to unlock
                  a fresh round of attempts.
                </p>
                <Link
                  to={`/student/courses/${courseId}/levels/${levelId}`}
                  className="mt-4 inline-flex justify-center w-full rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white text-sm font-semibold px-4 py-2.5 transition-colors"
                >
                  Return to Level Dashboard
                </Link>
              </div>
            ) : (
              <div className="mt-4">
                <Button variant="primary" className="w-full" onClick={() => setShowBookingModal(true)}>
                  Book Reattempt Slot
                </Button>
              </div>
            )}
          </div>
        )}

        {/* Book assessment */}
        {isEligible && !isBooked && (
          <div className="bg-white rounded-xl border border-gray-200 shadow-sm p-5">
            <div className="flex items-center gap-2 mb-3">
              <CheckCircle2 className="h-5 w-5 text-emerald-500" />
              <h3 className="text-base font-semibold text-gray-900">Book Assessment Slot</h3>
            </div>
            <p className="text-sm text-gray-500 mb-4">Choose a bookable time window for this assessment.</p>
            <Button variant="primary" className="w-full" onClick={() => setShowBookingModal(true)}>
              Book a Slot <ChevronRight className="h-4 w-4" />
            </Button>
          </div>
        )}

        {/* View result */}
        {hasResult && (
          <div className="bg-white rounded-xl border border-gray-200 shadow-sm p-5 text-center">
            <FileText className="h-8 w-8 mx-auto text-indigo-500 mb-2" />
            <h3 className="text-base font-semibold text-gray-900">Assessment Result</h3>
            <p className="text-sm text-gray-500 mt-1">
              {assessmentData.assessmentStatus === 'PASSED' ? 'You passed this assessment. Review your result below.' : 'Review your result and take the appropriate next step.'}
            </p>
            <Link
              to={`/student/assessment/${assessmentData.assessmentId}/result`}
              className="mt-3 inline-flex items-center gap-2 text-indigo-600 hover:text-indigo-800 font-medium text-sm"
            >
              View Result <ArrowRight className="h-4 w-4" />
            </Link>
          </div>
        )}
      </div>

      {/* Booking Modal */}
      <Modal
        isOpen={showBookingModal}
        onClose={() => setShowBookingModal(false)}
        title="Book Slot"
        subtitle="Select an available time slot for your assessment"
        size="md"
        icon={Calendar}
      >
        {bookableSlots.length === 0 ? (
          <div className="text-center py-6">
            <Users className="h-10 w-10 mx-auto text-gray-300 mb-3" />
            <p className="text-sm font-medium text-gray-700">No booking slots available</p>
            <p className="text-xs text-gray-500 mt-1">Please check back later. The administrator has not configured any booking slots for this assessment.</p>
          </div>
        ) : (
          <div className="space-y-4">
            {/* Summary line */}
            <div className="rounded-lg bg-slate-50 border border-slate-200 px-4 py-3 space-y-1">
              <div className="text-sm text-gray-600">
                <span className="font-semibold text-gray-800">Assessment:</span> {assessmentData.title}
              </div>
              <div className="text-sm text-gray-600">
                <span className="font-semibold text-gray-800">Assessment Duration:</span> {assessmentData.durationMinutes} minutes
              </div>
            </div>

            {/* Single Available Slot dropdown */}
            <div>
              <label htmlFor="available-slot" className="block text-sm font-semibold text-gray-800 mb-1.5">
                Available Slot
              </label>
              <select
                id="available-slot"
                value={selectedSlotId}
                onChange={(e) => setSelectedSlotId(e.target.value)}
                className="w-full rounded-lg border border-gray-300 bg-white py-2.5 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/40"
              >
                <option value="">Select a slot</option>
                {bookableSlots.map((slot) => (
                  <option key={slot.slotId} value={slot.slotId}>
                    {fmtAvailableSlot(slot)}
                  </option>
                ))}
              </select>
            </div>

            {/* One Book Slot button */}
            <Button
              variant="primary"
              className="w-full"
              disabled={!selectedSlotId || bookMutation.isPending}
              loading={bookMutation.isPending}
              onClick={() => bookMutation.mutate(Number(selectedSlotId))}
            >
              Book Slot <ChevronRight className="h-4 w-4" />
            </Button>
            {bookMutation.isError && (
              <p className="text-sm text-red-600 text-center">{bookMutation.error?.response?.data?.message || 'Failed to book slot'}</p>
            )}
          </div>
        )}
      </Modal>
    </div>
  );
}
