import { useState } from 'react';
import { useParams, Link, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  ClipboardCheck, Lock, CheckCircle2, AlertCircle, Calendar, Clock,
  ArrowRight, MessageSquare
} from 'lucide-react';
import api from '../../lib/axios';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Button from '../../components/ui/Button';
import { cn } from '../../lib/utils';
import { toast } from 'react-hot-toast';

export default function LevelAssessmentPage() {
  const { courseId, levelId } = useParams();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [showReattemptForm, setShowReattemptForm] = useState(false);
  const [reattemptReason, setReattemptReason] = useState('');

  const { data: assessmentData, isLoading } = useQuery({
    queryKey: ['level-assessment', levelId],
    queryFn: async () => {
      const res = await api.get(`/student/levels/${levelId}/assessment`);
      return res.data;
    },
  });

  const submitReattempt = useMutation({
    mutationFn: async () => {
      const res = await api.post(`/student/levels/${levelId}/reattempt-request`, {
        reason: reattemptReason,
      });
      return res.data;
    },
    onSuccess: (data) => {
      toast.success(data.message);
      queryClient.invalidateQueries({ queryKey: ['level-assessment', levelId] });
      queryClient.invalidateQueries({ queryKey: ['level-dashboard', levelId] });
      setShowReattemptForm(false);
      setReattemptReason('');
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to submit request');
    },
  });

  if (isLoading) return <LoadingSpinner message="Loading assessment..." className="h-64" />;
  if (!assessmentData) return <div className="p-8 text-center text-red-500">Assessment not found.</div>;

  const isEligible = assessmentData.eligible;
  const isLocked = !isEligible && assessmentData.assessmentStatus === 'LOCKED';
  const isFailed = assessmentData.assessmentStatus === 'FAILED';
  const isBooked = assessmentData.assessmentStatus === 'BOOKED';
  const hasPendingRequest = assessmentData.hasPendingReattemptRequest;
  const requiresApproval = assessmentData.requiresApproval;
  const attemptsExhausted = assessmentData.attemptLimit && assessmentData.attemptsUsed >= assessmentData.attemptLimit;

  return (
    <div className="animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow="Assessment"
        icon={ClipboardCheck}
        title="Level Assessment"
        subtitle={assessmentData.title || 'Complete the assessment to finish this level'}
        backTo={`/student/courses/${courseId}/levels/${levelId}`}
        backLabel="Level Dashboard"
      />

      <div className="max-w-lg mx-auto">
        {/* Locked state */}
        {isLocked && (
          <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-8 text-center">
            <Lock className="h-12 w-12 mx-auto text-gray-300 mb-3" />
            <h3 className="text-lg font-semibold text-gray-700">Assessment Not Available</h3>
            <p className="text-gray-500 mt-2 text-sm">
              {!assessmentData.learningCompleted && 'Complete the learning content first.'}
              {assessmentData.learningCompleted && !assessmentData.quizPassed && 'Pass the level quiz to unlock the assessment.'}
            </p>
            <Link
              to={`/student/courses/${courseId}/levels/${levelId}`}
              className="mt-4 inline-flex items-center gap-2 text-indigo-600 hover:text-indigo-800 font-medium"
            >
              Back to Level Dashboard
            </Link>
          </div>
        )}

        {/* Prerequisites checklist */}
        {!isLocked && (
          <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6 mb-6">
            <h3 className="text-sm font-semibold text-gray-700 mb-4">Prerequisites</h3>
            <div className="space-y-3">
              <div className="flex items-center gap-3">
                {assessmentData.learningCompleted ? (
                  <CheckCircle2 className="h-5 w-5 text-emerald-500 shrink-0" />
                ) : (
                  <AlertCircle className="h-5 w-5 text-gray-300 shrink-0" />
                )}
                <span className={cn('text-sm', assessmentData.learningCompleted ? 'text-emerald-700' : 'text-gray-500')}>
                  Learning Content Completed
                </span>
              </div>
              <div className="flex items-center gap-3">
                {assessmentData.quizPassed ? (
                  <CheckCircle2 className="h-5 w-5 text-emerald-500 shrink-0" />
                ) : (
                  <AlertCircle className="h-5 w-5 text-gray-300 shrink-0" />
                )}
                <span className={cn('text-sm', assessmentData.quizPassed ? 'text-emerald-700' : 'text-gray-500')}>
                  Level Quiz Passed
                </span>
              </div>
            </div>
          </div>
        )}

        {/* Assessment info */}
        {!isLocked && assessmentData.assessmentId && (
          <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6 mb-6">
            <h3 className="text-sm font-semibold text-gray-700 mb-4">Assessment Details</h3>
            <div className="space-y-3">
              <div className="flex items-center gap-3 text-sm">
                <ClipboardCheck className="h-4 w-4 text-gray-400" />
                <span className="text-gray-600">Duration:</span>
                <span className="font-medium text-gray-900">{assessmentData.durationMinutes} minutes</span>
              </div>
              {assessmentData.scheduledAt && (
                <div className="flex items-center gap-3 text-sm">
                  <Calendar className="h-4 w-4 text-gray-400" />
                  <span className="text-gray-600">Scheduled:</span>
                  <span className="font-medium text-gray-900">
                    {new Date(assessmentData.scheduledAt).toLocaleDateString('en-US', {
                      weekday: 'short', month: 'short', day: 'numeric', year: 'numeric',
                      timeZone: 'Asia/Kolkata'
                    })}
                  </span>
                </div>
              )}
              <div className="flex items-center gap-3 text-sm">
                <Clock className="h-4 w-4 text-gray-400" />
                <span className="text-gray-600">Attempts:</span>
                <span className="font-medium text-gray-900">
                  {assessmentData.attemptsUsed}
                  {assessmentData.attemptLimit ? ` / ${assessmentData.attemptLimit}` : ''}
                </span>
              </div>
            </div>
          </div>
        )}

        {/* Booked state */}
        {isBooked && (
          <div className="bg-amber-50 border border-amber-200 rounded-2xl p-6 text-center mb-6">
            <Clock className="h-10 w-10 mx-auto text-amber-500 mb-2" />
            <h3 className="text-lg font-semibold text-amber-800">Assessment Booked</h3>
            <p className="text-amber-600 mt-1 text-sm">You have a booking for this assessment.</p>
            {assessmentData.bookingDate && (
              <p className="text-xs text-amber-700 mt-2">
                Date: {new Date(`${assessmentData.bookingDate}T00:00:00`).toLocaleDateString('en-US', {
                  weekday: 'short', month: 'short', day: 'numeric', year: 'numeric',
                  timeZone: 'Asia/Kolkata'
                })}
                {assessmentData.bookingTime && ` at ${assessmentData.bookingTime}`}
              </p>
            )}
            <Link
              to="/student/assessments"
              className="mt-4 inline-flex items-center gap-2 text-amber-700 hover:text-amber-900 font-medium"
            >
              View in Assessments <ArrowRight className="h-4 w-4" />
            </Link>
          </div>
        )}

        {/* Failed state */}
        {isFailed && !isBooked && (
          <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6 mb-6">
            <div className="text-center mb-4">
              <AlertCircle className="h-10 w-10 mx-auto text-red-500 mb-2" />
              <h3 className="text-lg font-semibold text-gray-900">Assessment Failed</h3>
              <p className="text-sm text-gray-500 mt-1">
                Attempts used: {assessmentData.attemptsUsed}
                {assessmentData.attemptLimit ? ` / ${assessmentData.attemptLimit}` : ''}
              </p>
            </div>

            {attemptsExhausted && !requiresApproval && (
              <p className="text-sm text-red-600 text-center">
                You have reached the maximum number of attempts.
              </p>
            )}

            {requiresApproval && !hasPendingRequest && !attemptsExhausted && (
              <div className="mt-4">
                {!showReattemptForm ? (
                  <Button
                    variant="warning"
                    className="w-full"
                    onClick={() => setShowReattemptForm(true)}
                  >
                    <MessageSquare className="h-4 w-4" /> Request Reattempt
                  </Button>
                ) : (
                  <div className="space-y-3">
                    <textarea
                      value={reattemptReason}
                      onChange={(e) => setReattemptReason(e.target.value)}
                      placeholder="Explain why you need a reattempt..."
                      className="w-full p-3 border border-gray-200 rounded-xl text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/40 resize-none"
                      rows={3}
                    />
                    <div className="flex gap-2">
                      <Button
                        variant="primary"
                        className="flex-1"
                        onClick={() => submitReattempt.mutate()}
                        loading={submitReattempt.isPending}
                        disabled={!reattemptReason.trim()}
                      >
                        Submit Request
                      </Button>
                      <Button
                        variant="secondary"
                        onClick={() => { setShowReattemptForm(false); setReattemptReason(''); }}
                      >
                        Cancel
                      </Button>
                    </div>
                  </div>
                )}
              </div>
            )}

            {hasPendingRequest && (
              <div className="bg-amber-50 border border-amber-200 rounded-xl p-4 mt-4 text-center">
                <p className="text-sm font-medium text-amber-800">Request Pending</p>
                <p className="text-xs text-amber-600 mt-1">Awaiting instructor approval.</p>
              </div>
            )}

            {!requiresApproval && !attemptsExhausted && (
              <Link
                to="/student/assessments"
                className="mt-4 block"
              >
                <Button variant="primary" className="w-full">
                  Book Reattempt <ArrowRight className="h-4 w-4" />
                </Button>
              </Link>
            )}
          </div>
        )}

        {/* Book assessment */}
        {isEligible && !isBooked && (
          <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6 text-center">
            <CheckCircle2 className="h-10 w-10 mx-auto text-emerald-500 mb-2" />
            <h3 className="text-lg font-semibold text-gray-900">Ready to Book</h3>
            <p className="text-sm text-gray-500 mt-1">You are eligible to book this assessment.</p>
            <Link
              to="/student/assessments"
              className="mt-4 block"
            >
              <Button variant="primary" className="w-full">
                Book Assessment Slot <ArrowRight className="h-4 w-4" />
              </Button>
            </Link>
          </div>
        )}
      </div>
    </div>
  );
}
