import { useParams, Link, useNavigate } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  BookOpen, CheckCircle2, Lock, PlayCircle, ArrowRight,
  AlertCircle, Clock, HelpCircle, ClipboardCheck, MessageSquare
} from 'lucide-react';
import api from '../../lib/axios';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Button from '../../components/ui/Button';
import { cn } from '../../lib/utils';

const STATUS_STYLES = {
  COMPLETED: { icon: CheckCircle2, color: 'text-emerald-500', bg: 'bg-emerald-50', label: 'Completed' },
  AVAILABLE: { icon: PlayCircle, color: 'text-blue-500', bg: 'bg-blue-50', label: 'Available' },
  IN_PROGRESS: { icon: Clock, color: 'text-indigo-500', bg: 'bg-indigo-50', label: 'In Progress' },
  LOCKED: { icon: Lock, color: 'text-gray-400', bg: 'bg-gray-50', label: 'Locked' },
  FAILED: { icon: AlertCircle, color: 'text-red-500', bg: 'bg-red-50', label: 'Failed' },
  PASSED: { icon: CheckCircle2, color: 'text-emerald-500', bg: 'bg-emerald-50', label: 'Passed' },
  ELIGIBLE: { icon: PlayCircle, color: 'text-blue-500', bg: 'bg-blue-50', label: 'Eligible' },
  BOOKED: { icon: Clock, color: 'text-amber-500', bg: 'bg-amber-50', label: 'Booked' },
  BOOKING_REQUIRED: { icon: PlayCircle, color: 'text-blue-500', bg: 'bg-blue-50', label: 'Ready' },
  ATTEMPTS_EXHAUSTED: { icon: AlertCircle, color: 'text-red-500', bg: 'bg-red-50', label: 'Exhausted' },
};

function StepCard({ step, icon: Icon, title, status, detail, nextAction, onClick }) {
  const config = STATUS_STYLES[status] || STATUS_STYLES.LOCKED;
  const StatusIcon = config.icon;

  return (
    <div className={cn(
      'relative flex items-start gap-4 p-5 rounded-xl border transition-all',
      status === 'COMPLETED' || status === 'PASSED' ? 'border-emerald-200 bg-emerald-50/30' :
      status === 'AVAILABLE' || status === 'IN_PROGRESS' || status === 'ELIGIBLE' || status === 'BOOKED' || status === 'BOOKING_REQUIRED' ?
        'border-indigo-200 bg-indigo-50/30 shadow-sm' :
      status === 'FAILED' || status === 'ATTEMPTS_EXHAUSTED' ? 'border-red-200 bg-red-50/30' :
      'border-gray-100 bg-gray-50/30'
    )}>
      {/* Connector line */}
      <div className={cn(
        'flex flex-col items-center shrink-0',
      )}>
        <div className={cn('h-10 w-10 rounded-xl flex items-center justify-center', config.bg)}>
          <StatusIcon className={cn('h-5 w-5', config.color)} />
        </div>
        {step < 3 && (
          <div className={cn(
            'w-0.5 h-8 mt-1',
            status === 'COMPLETED' || status === 'PASSED' ? 'bg-emerald-300' : 'bg-gray-200'
          )} />
        )}
      </div>

      <div className="flex-1 min-w-0">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <Icon className="h-4 w-4 text-gray-400" />
            <h3 className="font-semibold text-gray-900">{title}</h3>
          </div>
          <span className={cn(
            'text-xs font-medium px-2 py-0.5 rounded-full',
            config.bg, config.color
          )}>
            {config.label}
          </span>
        </div>
        {detail && <p className="text-sm text-gray-500 mt-1">{detail}</p>}
        {nextAction && onClick && (
          <Button
            variant={status === 'FAILED' || status === 'ATTEMPTS_EXHAUSTED' ? 'warning' : 'primary'}
            size="sm"
            className="mt-3"
            onClick={onClick}
          >
            {nextAction} <ArrowRight className="h-3.5 w-3.5" />
          </Button>
        )}
      </div>
    </div>
  );
}

export default function LevelDashboardPage() {
  const { courseId, levelId } = useParams();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const { data: dashboard, isLoading } = useQuery({
    queryKey: ['level-dashboard', levelId],
    queryFn: async () => {
      const res = await api.get(`/student/levels/${levelId}/dashboard`);
      return res.data;
    },
  });

  if (isLoading) return <LoadingSpinner message="Loading level..." className="h-64" />;
  if (!dashboard) return <div className="p-8 text-center text-red-500">Level not found.</div>;

  const isLocked = dashboard.levelStatus === 'LOCKED';
  const isCompleted = dashboard.levelStatus === 'COMPLETED';

  return (
    <div className="animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow={`Level ${dashboard.levelNumber}`}
        icon={BookOpen}
        title={dashboard.title}
        subtitle={dashboard.description || 'Complete each step to progress.'}
        backTo={`/student/courses/${courseId}`}
        backLabel="Course"
      />

      {/* Locked overlay */}
      {isLocked && (
        <div className="bg-gray-50 border border-gray-200 rounded-2xl p-8 text-center mb-6">
          <Lock className="h-12 w-12 mx-auto text-gray-300 mb-3" />
          <h3 className="text-lg font-semibold text-gray-700">This Level is Locked</h3>
          <p className="text-gray-500 mt-2">Complete the previous level to unlock this one.</p>
          <Link
            to={`/student/courses/${courseId}`}
            className="mt-4 inline-flex items-center gap-2 text-indigo-600 hover:text-indigo-800 font-medium"
          >
            View Course Progress <ArrowRight className="h-4 w-4" />
          </Link>
        </div>
      )}

      {/* Completed banner */}
      {isCompleted && (
        <div className="bg-emerald-50 border border-emerald-200 rounded-2xl p-6 text-center mb-6">
          <CheckCircle2 className="h-10 w-10 mx-auto text-emerald-500 mb-2" />
          <h3 className="text-lg font-semibold text-emerald-800">Level Completed!</h3>
          <p className="text-emerald-600 mt-1">Great job! You've completed all requirements for this level.</p>
          <Link
            to={`/student/courses/${courseId}`}
            className="mt-4 inline-flex items-center gap-2 text-emerald-700 hover:text-emerald-900 font-medium"
          >
            Continue to Next Level <ArrowRight className="h-4 w-4" />
          </Link>
        </div>
      )}

      {/* Progress overview */}
      <div className="grid grid-cols-3 gap-4 mb-6">
        <div className="bg-white rounded-xl border border-gray-200 p-4 text-center">
          <div className={cn('text-lg font-bold', dashboard.learningStatus === 'COMPLETED' ? 'text-emerald-600' : 'text-gray-900')}>
            {dashboard.learningStatus === 'COMPLETED' ? '✓' : '○'}
          </div>
          <div className="text-xs text-gray-500 mt-1">Learning</div>
        </div>
        <div className="bg-white rounded-xl border border-gray-200 p-4 text-center">
          <div className={cn('text-lg font-bold', dashboard.quizStatus === 'PASSED' ? 'text-emerald-600' : dashboard.quizStatus === 'FAILED' ? 'text-red-600' : 'text-gray-900')}>
            {dashboard.quizStatus === 'PASSED' ? '✓' : dashboard.quizStatus === 'FAILED' ? '✕' : '○'}
          </div>
          <div className="text-xs text-gray-500 mt-1">Quiz</div>
        </div>
        <div className="bg-white rounded-xl border border-gray-200 p-4 text-center">
          <div className={cn('text-lg font-bold', dashboard.assessmentStatus === 'PASSED' ? 'text-emerald-600' : dashboard.assessmentStatus === 'FAILED' ? 'text-red-600' : 'text-gray-900')}>
            {dashboard.assessmentStatus === 'PASSED' ? '✓' : dashboard.assessmentStatus === 'FAILED' ? '✕' : '○'}
          </div>
          <div className="text-xs text-gray-500 mt-1">Assessment</div>
        </div>
      </div>

      {/* Steps */}
      {!isLocked && (
        <div className="space-y-1">
          <StepCard
            step={1}
            icon={BookOpen}
            title="Learning Content"
            status={dashboard.learningStatus}
            detail={
              dashboard.learningStatus === 'COMPLETED' ? 'All learning content completed.' :
              dashboard.learningStatus === 'IN_PROGRESS' ? 'Continue where you left off.' :
              'Complete the required learning to unlock the quiz.'
            }
            nextAction={
              dashboard.learningStatus === 'NOT_STARTED' ? 'Start Learning' :
              dashboard.learningStatus === 'IN_PROGRESS' ? 'Continue Learning' :
              null
            }
            onClick={() => navigate(`/student/courses/${courseId}/levels/${levelId}/learning`)}
          />

          <StepCard
            step={2}
            icon={HelpCircle}
            title="Level Quiz"
            status={dashboard.quizStatus}
            detail={
              dashboard.quizStatus === 'PASSED' ? `Quiz passed! (Score: ${dashboard.lastScore || '-'}%)` :
              dashboard.quizStatus === 'FAILED' ? 'Quiz not passed. Review and try again.' :
              dashboard.quizStatus === 'AVAILABLE' ? `Pass mark: ${dashboard.quizPassPercent}%` :
              dashboard.quizStatus === 'ATTEMPTS_EXHAUSTED' ? 'Maximum attempts reached.' :
              'Complete learning to unlock the quiz.'
            }
            nextAction={
              dashboard.quizStatus === 'AVAILABLE' ? 'Take Quiz' :
              dashboard.quizStatus === 'FAILED' ? 'Retake Quiz' :
              dashboard.quizStatus === 'ATTEMPTS_EXHAUSTED' ? 'Retake Quiz' :
              null
            }
            onClick={() => {
              if (dashboard.quizStatus === 'AVAILABLE' || dashboard.quizStatus === 'FAILED' || dashboard.quizStatus === 'ATTEMPTS_EXHAUSTED') {
                navigate(`/student/courses/${courseId}/levels/${levelId}/quiz`);
              }
            }}
          />

          <StepCard
            step={3}
            icon={ClipboardCheck}
            title="Level Assessment"
            status={dashboard.assessmentStatus}
            detail={
              dashboard.assessmentStatus === 'PASSED' ? 'Assessment passed! Level completed.' :
              dashboard.assessmentStatus === 'FAILED' ? `Attempts used: ${dashboard.assessmentAttemptsUsed || 0}${dashboard.assessmentAttemptsRemaining != null ? ' / ' + (dashboard.assessmentAttemptsUsed + dashboard.assessmentAttemptsRemaining) : ''}` :
              dashboard.assessmentStatus === 'BOOKED' ? 'Assessment booked. View your booking details.' :
              dashboard.assessmentStatus === 'ELIGIBLE' || dashboard.assessmentStatus === 'BOOKING_REQUIRED' ? 'Eligible to book. Choose an available slot.' :
              'Pass the quiz to unlock the assessment.'
            }
            nextAction={
              dashboard.assessmentStatus === 'ELIGIBLE' || dashboard.assessmentStatus === 'BOOKING_REQUIRED' ? 'Book Assessment' :
              dashboard.assessmentStatus === 'BOOKED' ? 'View Booking' :
              dashboard.assessmentStatus === 'IN_PROGRESS' ? 'View Assessment' :
              dashboard.assessmentStatus === 'FAILED' && !dashboard.requiresApproval ? 'Book Reattempt' :
              dashboard.assessmentStatus === 'FAILED' && dashboard.requiresApproval ? 'Request Reattempt' :
              null
            }
            onClick={() => {
              if (dashboard.assessmentStatus === 'ELIGIBLE' || dashboard.assessmentStatus === 'BOOKING_REQUIRED') {
                navigate(`/student/courses/${courseId}/levels/${levelId}/assessment`);
              } else if (dashboard.assessmentStatus === 'BOOKED') {
                navigate(`/student/courses/${courseId}/levels/${levelId}/assessment`);
              } else if (dashboard.assessmentStatus === 'FAILED') {
                navigate(`/student/courses/${courseId}/levels/${levelId}/assessment`);
              } else if (dashboard.assessmentStatus === 'IN_PROGRESS') {
                navigate(`/student/courses/${courseId}/levels/${levelId}/assessment`);
              }
            }}
          />
        </div>
      )}

      {/* Reattempt request status */}
      {dashboard.hasPendingReattemptRequest && (
        <div className="mt-6 bg-amber-50 border border-amber-200 rounded-xl p-4 flex items-center gap-3">
          <MessageSquare className="h-5 w-5 text-amber-500 shrink-0" />
          <div>
            <p className="text-sm font-medium text-amber-800">Reattempt Request Pending</p>
            <p className="text-xs text-amber-600">Your reattempt request is awaiting instructor approval.</p>
          </div>
        </div>
      )}
    </div>
  );
}
