import { useState, useMemo, useEffect } from 'react';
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
import { formatISTDateTime, formatISTTime12, cn } from '../../lib/utils';
import { toast } from 'react-hot-toast';

function fmtSlotDateTime(iso) {
  if (!iso) return '—';
  return formatISTDateTime(iso, { hour12: true, hour: 'numeric' });
}

export default function AssessmentBookingModal({ isOpen, onClose, courseId, levelId, onSlotBooked }) {
  const queryClient = useQueryClient();
  const [selectedSlotId, setSelectedSlotId] = useState('');
  const [currentTimestamp, setCurrentTimestamp] = useState(() => Date.now());

  useEffect(() => {
    if (!isOpen) return undefined;
    const timer = setInterval(() => setCurrentTimestamp(Date.now()), 5000);
    return () => clearInterval(timer);
  }, [isOpen]);

  // Always fetch course levels when modal is open to ensure accurate level resolution
  const { data: courseLevels } = useQuery({
    queryKey: ['course-levels', courseId],
    queryFn: () => api.get(`/student/courses/${courseId}/levels`).then((r) => r.data).catch(() => null),
    enabled: !!courseId && isOpen,
  });

  // Resolve the true levelId belonging to this course
  const resolvedLevelId = useMemo(() => {
    if (courseLevels?.levels?.length) {
      // If a valid levelId belonging to this course was passed, use it
      if (levelId && courseLevels.levels.some((l) => l.levelId === Number(levelId))) {
        return Number(levelId);
      }
      // Otherwise find the active eligible or in-progress level
      const eligible = courseLevels.levels.find(
        (l) => l.assessmentStatus === 'ELIGIBLE' || l.assessmentStatus === 'BOOKING_REQUIRED' || l.assessmentStatus === 'IN_PROGRESS' || l.levelStatus === 'IN_PROGRESS'
      );
      if (eligible) return eligible.levelId;
      const unlocked = courseLevels.levels.find((l) => l.levelStatus !== 'LOCKED');
      if (unlocked) return unlocked.levelId;
      return courseLevels.levels[0].levelId;
    }
    // Prevent accidentally using courseId as a levelId
    if (levelId && String(levelId) !== String(courseId)) {
      return Number(levelId);
    }
    return null;
  }, [courseLevels, levelId, courseId]);

  const { data: assessmentData, isLoading, isError, refetch } = useQuery({
    queryKey: ['level-assessment', resolvedLevelId],
    queryFn: async () => {
      const res = await api.get(`/student/levels/${resolvedLevelId}/assessment`);
      return res.data;
    },
    enabled: !!resolvedLevelId && isOpen,
    staleTime: 0,
    refetchInterval: (query) => {
      if (!isOpen) return false;
      const data = query.state.data;
      if (data?.isBookingCooldownActive || data?.attendedCooldownActive) {
        const remaining = Number(
          data.noticeRemainingSeconds ?? data.cooldownRemainingSeconds ?? data.attendedRemainingSeconds ?? 0
        );
        return remaining > 0 && remaining <= 60 ? 5000 : 30000;
      }
      return false;
    },
  });

  useEffect(() => {
    if (isOpen) {
      if (courseId) {
        queryClient.invalidateQueries({ queryKey: ['course-levels', courseId] });
      }
      if (resolvedLevelId) {
        queryClient.invalidateQueries({ queryKey: ['level-assessment', resolvedLevelId] });
      }
    }
  }, [isOpen, courseId, resolvedLevelId, queryClient]);

  const isBookingCooldownActive = Boolean(
    assessmentData?.isBookingCooldownActive || assessmentData?.attendedCooldownActive
  );

  const { data: bookableSlots = [], isLoading: isLoadingSlots } = useQuery({
    queryKey: ['bookable-slots', assessmentData?.assessmentId, courseId, resolvedLevelId],
    queryFn: () => getBookableSlots(assessmentData?.assessmentId, courseId, resolvedLevelId),
    enabled: (!!assessmentData?.assessmentId || !!courseId) && isOpen && !isBookingCooldownActive,
    refetchInterval: isOpen && !isBookingCooldownActive ? 3000 : false, // Poll every 3s so newly created/edited slots appear in real-time
  });

  const bookingAssessmentId = assessmentData?.encryptedId || assessmentData?.assessmentId;

  const bookMutation = useMutation({
    mutationFn: (slotId) => bookBookingSlot(slotId, bookingAssessmentId),
    onSuccess: () => {
      toast.success('Assessment slot booked successfully!');
      queryClient.invalidateQueries({ queryKey: ['level-assessment'] });
      queryClient.invalidateQueries({ queryKey: ['level-dashboard'] });
      queryClient.invalidateQueries({ queryKey: ['course-levels'] });
      queryClient.invalidateQueries({ queryKey: ['bookable-slots'] });
      queryClient.invalidateQueries({ queryKey: ['admin-booking-slots'] });
      queryClient.invalidateQueries({ queryKey: ['my-courses'] });
      setSelectedSlotId('');
      if (onSlotBooked) {
        onSlotBooked();
      }
      onClose();
    },
    onError: (err) => {
      const message = err.response?.data?.message
        || err.response?.data?.error
        || err.message
        || 'Failed to book slot';
      toast.error(message);
    },
  });

  const isEligible = assessmentData?.eligible === true;
  const isLocked = assessmentData && !isEligible && (assessmentData.assessmentStatus === 'LOCKED' || !assessmentData.eligible);
  const isFailed = assessmentData?.assessmentStatus === 'FAILED';
  const isBooked = assessmentData?.assessmentStatus === 'BOOKED';
  const attemptsExhausted = assessmentData?.cycleAttemptLimit && assessmentData?.cycleAttemptsUsed >= assessmentData?.cycleAttemptLimit;
  const hasResult = assessmentData?.assessmentId && (assessmentData.assessmentStatus === 'PASSED' || assessmentData.assessmentStatus === 'FAILED');
  const isPendingResult = assessmentData?.assessmentStatus === 'SUBMITTED' || assessmentData?.assessmentStatus === 'EVALUATING';
  const assessmentHref = assessmentData?.encryptedId || assessmentData?.assessmentId
    ? `/student/assessment/${assessmentData.encryptedId || assessmentData.assessmentId}/guidelines`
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
            {/* Attempt count is intentionally NOT shown. The per-cycle attempt limit is
                still fully enforced server-side (registerAssessmentAttempt /
                canBookAssessmentAttempt); surfacing "2 / 3" here only gave students a
                number to reason about with no action they could take. */}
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
                to={`/student/assessment/${assessmentData.encryptedId || assessmentData.assessmentId}/result`}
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

          {/* 12-Hour Cooldown Active — hide all slot booking options */}
          {isBookingCooldownActive && !isBooked && (
            <div className="bg-amber-50 border border-amber-200 rounded-xl p-4 text-center space-y-2.5">
              <div className="h-10 w-10 rounded-full bg-amber-100 text-amber-600 flex items-center justify-center mx-auto">
                <Clock className="h-5 w-5" />
              </div>
              <h4 className="text-sm font-bold text-amber-900">12-Hour Cooldown Active</h4>
              <p className="text-xs text-amber-800 leading-relaxed">
                You attended the assessment. You cannot book the same course again for the next 12 hours.
              </p>
            </div>
          )}

          {/* Booking Available Form (Initial Booking or Reattempt Booking) */}
          {!isBookingCooldownActive && ((isEligible && !isBooked && !isPendingResult) || (isFailed && !isBooked && !attemptsExhausted)) && (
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
                    <label className="block text-xs font-bold text-gray-800 mb-1.5 flex items-center justify-between">
                      <span>Available Time Slots ({bookableSlots.length})</span>
                      {selectedSlotId && (
                        <span className="text-[11px] font-semibold text-indigo-600">
                          1 slot selected
                        </span>
                      )}
                    </label>

                    {/* Interactive Slot Cards */}
                    <div className="space-y-2 max-h-56 overflow-y-auto pr-1">
                      {bookableSlots.map((slot) => {
                        const isSelected = String(selectedSlotId) === String(slot.slotId);
                        const remaining = slot.remainingCapacity ?? (slot.maxCapacity != null ? slot.maxCapacity - (slot.bookedCount || 0) : null);
                        const isFull = (remaining !== null && remaining <= 0) || slot.status === 'FULL';
                        const isOverlapping = slot.status === 'OVERLAPPING';
                        const slotStartMs = slot.startDateTime ? new Date(slot.startDateTime).getTime() : null;
                        const isExpired = slot.status === 'EXPIRED' || (slotStartMs && slotStartMs <= currentTimestamp);
                        const isUnavailable = slot.status === 'UNAVAILABLE' || isExpired;
                        const isDisabled = isFull || isOverlapping || isUnavailable;

                        return (
                          <div
                            key={slot.slotId}
                            onClick={() => !isDisabled && setSelectedSlotId(String(slot.slotId))}
                            className={cn(
                              "border rounded-xl p-3 transition-all flex items-center justify-between gap-3 text-left",
                              isSelected
                                ? "border-indigo-600 bg-indigo-50/70 shadow-xs ring-1 ring-indigo-500 cursor-pointer"
                                : isDisabled
                                ? "border-slate-200 bg-slate-50 opacity-60 cursor-not-allowed"
                                : "border-slate-200 bg-white hover:border-indigo-200 hover:bg-slate-50/60 cursor-pointer"
                            )}
                          >
                            <div className="flex items-start gap-2.5 min-w-0">
                              <div className={cn(
                                "h-8 w-8 rounded-lg flex items-center justify-center shrink-0 mt-0.5",
                                isSelected ? "bg-indigo-600 text-white" : "bg-slate-100 text-slate-600"
                              )}>
                                <Calendar className="h-4 w-4" />
                              </div>
                              <div className="min-w-0">
                                <p className="text-xs font-bold text-slate-900 flex items-center gap-2">
                                  <span>{slot.date ? fmtSlotDateTime(`${slot.date}T${slot.startTime || '00:00'}:00`).split(',')[0] : 'Scheduled Date'}</span>
                                  <span className="text-slate-400 font-normal">·</span>
                                  <span className="text-indigo-600 font-semibold">{formatISTTime12(slot.startTime)} – {formatISTTime12(slot.endTime)}</span>
                                </p>
                                <p className="text-[11px] text-slate-500 mt-0.5 flex items-center gap-1.5 flex-wrap">
                                  <Clock className="h-3 w-3" />
                                  <span>{slot.durationMinutes || 60} mins</span>
                                  {remaining !== null && (
                                    <>
                                      <span>·</span>
                                      <span className={cn(isFull ? "text-rose-600 font-semibold" : remaining <= 3 ? "text-amber-600 font-semibold" : "text-emerald-600 font-medium")}>
                                        {isFull ? 'Full (0 seats)' : `${remaining} seat${remaining === 1 ? '' : 's'} available`}
                                      </span>
                                    </>
                                  )}
                                  {isExpired ? (
                                    <>
                                      <span>·</span>
                                      <span className="text-rose-600 font-semibold">(Expired)</span>
                                    </>
                                  ) : isUnavailable ? (
                                    <>
                                      <span>·</span>
                                      <span className="text-slate-500 font-semibold">(Unavailable)</span>
                                    </>
                                  ) : isOverlapping ? (
                                    <>
                                      <span>·</span>
                                      <span className="text-amber-600 font-semibold">(Time Conflict)</span>
                                    </>
                                  ) : null}
                                </p>
                              </div>
                            </div>

                            <div className="shrink-0">
                              <div className={cn(
                                "h-5 w-5 rounded-full border flex items-center justify-center transition-all",
                                isSelected ? "border-indigo-600 bg-indigo-600 text-white" : "border-slate-300 bg-white"
                              )}>
                                {isSelected && <CheckCircle2 className="h-3.5 w-3.5" />}
                              </div>
                            </div>
                          </div>
                        );
                      })}
                    </div>
                  </div>

                  <Button
                    variant="primary"
                    className="w-full justify-center bg-indigo-600 hover:bg-indigo-700 py-2.5 font-bold text-xs shadow-md"
                    disabled={!selectedSlotId || bookingAssessmentId == null || bookMutation.isPending}
                    loading={bookMutation.isPending}
                    onClick={() => bookMutation.mutate(Number(selectedSlotId))}
                  >
                    {isFailed ? 'Confirm Reattempt Slot' : 'Confirm Book Slot'} <ChevronRight className="h-4 w-4 ml-1" />
                  </Button>

                  {bookMutation.isError && (
                    <p className="text-xs text-rose-600 text-center font-medium">
                      {bookMutation.error?.response?.data?.message
                        || bookMutation.error?.response?.data?.error
                        || bookMutation.error?.message
                        || 'Failed to book slot'}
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
                to={`/student/assessment/${assessmentData.encryptedId || assessmentData.assessmentId}/result`}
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
