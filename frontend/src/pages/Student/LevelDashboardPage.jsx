import { useParams, Link, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  BookOpen, CheckCircle2, Lock, PlayCircle, ArrowRight,
  AlertCircle, Clock, HelpCircle, ClipboardCheck, MessageSquare,
  ChevronRight, ListChecks
} from 'lucide-react';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import { cn } from '../../lib/utils';

const ST = {
  COMPLETED: { icon: CheckCircle2, color: 'text-emerald-500', bg: 'bg-emerald-50', label: 'Completed', badge: 'green' },
  AVAILABLE: { icon: PlayCircle, color: 'text-blue-500', bg: 'bg-blue-50', label: 'Available', badge: 'blue' },
  IN_PROGRESS: { icon: Clock, color: 'text-indigo-500', bg: 'bg-indigo-50', label: 'In Progress', badge: 'indigo' },
  LOCKED: { icon: Lock, color: 'text-gray-400', bg: 'bg-gray-50', label: 'Locked', badge: 'gray' },
  FAILED: { icon: AlertCircle, color: 'text-red-500', bg: 'bg-red-50', label: 'Failed', badge: 'red' },
  PASSED: { icon: CheckCircle2, color: 'text-emerald-500', bg: 'bg-emerald-50', label: 'Passed', badge: 'green' },
  ELIGIBLE: { icon: PlayCircle, color: 'text-blue-500', bg: 'bg-blue-50', label: 'Eligible', badge: 'blue' },
  BOOKED: { icon: Clock, color: 'text-amber-500', bg: 'bg-amber-50', label: 'Booked', badge: 'yellow' },
  BOOKING_REQUIRED: { icon: PlayCircle, color: 'text-blue-500', bg: 'bg-blue-50', label: 'Ready', badge: 'blue' },
  ATTEMPTS_EXHAUSTED: { icon: AlertCircle, color: 'text-red-500', bg: 'bg-red-50', label: 'Exhausted', badge: 'red' },
};

function Step({ icon: Icon, title, status, detail, action, onClick, last }) {
  const c = ST[status] || ST.LOCKED;
  const Ic = c.icon;
  return (
    <div className="flex gap-4">
      <div className="flex flex-col items-center shrink-0">
        <div className={cn('h-10 w-10 rounded-full flex items-center justify-center border-2', c.bg,
          status === 'COMPLETED' || status === 'PASSED' ? 'border-emerald-200' :
          status === 'FAILED' || status === 'ATTEMPTS_EXHAUSTED' ? 'border-red-200' : 'border-gray-200'
        )}>
          <Ic className={cn('h-5 w-5', c.color)} />
        </div>
        {!last && <div className={cn('w-0.5 flex-1 min-h-[2rem] my-1', status === 'COMPLETED' || status === 'PASSED' ? 'bg-emerald-200' : 'bg-gray-200')} />}
      </div>
      <div className={cn('flex-1 pb-6', last && 'pb-0')}>
        <div className={cn(
          'rounded-xl border p-4 transition-all',
          status === 'COMPLETED' || status === 'PASSED' ? 'border-emerald-200 bg-emerald-50/30' :
          ['AVAILABLE','IN_PROGRESS','ELIGIBLE','BOOKED','BOOKING_REQUIRED'].includes(status) ? 'border-indigo-200 bg-indigo-50/30 shadow-sm' :
          status === 'FAILED' || status === 'ATTEMPTS_EXHAUSTED' ? 'border-red-200 bg-red-50/30' :
          'border-gray-100 bg-gray-50/30'
        )}>
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <Icon className="h-4 w-4 text-gray-400" />
              <h3 className="font-semibold text-gray-900 text-sm">{title}</h3>
            </div>
            <Badge variant={c.badge}>{c.label}</Badge>
          </div>
          {detail && <p className="text-xs text-gray-500 mt-1.5">{detail}</p>}
          {action && onClick && (
            <Button
              variant={status === 'FAILED' || status === 'ATTEMPTS_EXHAUSTED' ? 'warning' : 'primary'}
              size="sm"
              className="mt-3"
              onClick={onClick}
            >
              {action} <ChevronRight className="h-3.5 w-3.5" />
            </Button>
          )}
        </div>
      </div>
    </div>
  );
}

export default function LevelDashboardPage() {
  const { courseId, levelId } = useParams();
  const nav = useNavigate();

  const { data: d, isLoading, isError } = useQuery({
    queryKey: ['level-dashboard', levelId],
    queryFn: () => api.get(`/student/levels/${levelId}/dashboard`).then(r => r.data),
  });

  if (isLoading) return <LoadingSpinner message="Loading level..." className="h-64" />;
  if (isError) return (
    <div className="p-8 text-center">
      <div className="text-red-500 font-medium">Unable to load level data.</div>
      <p className="text-sm text-gray-500 mt-1">Please try again later.</p>
    </div>
  );
  if (!d) return <div className="p-8 text-center text-red-500">Level not found.</div>;

  const locked = d.levelStatus === 'LOCKED';
  const completed = d.levelStatus === 'COMPLETED';

  return (
    <div className="animate-fadeIn">
      <Link to={`/student/courses/${courseId}`} className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 mb-4 transition-colors">
        <ArrowRight className="h-4 w-4 rotate-180 mr-1.5" /> Course
      </Link>

      <div className="mb-6">
        <span className="text-xs font-semibold text-indigo-600 uppercase tracking-wide">Level {d.levelNumber}</span>
        <h1 className="text-xl font-bold text-gray-900 mt-0.5">{d.title}</h1>
        <p className="text-sm text-gray-500 mt-1">{d.description || 'Complete each step to progress.'}</p>
      </div>

      {(() => {
        let concepts = [];
        try {
          if (d.concepts) {
            const parsed = JSON.parse(d.concepts);
            concepts = Array.isArray(parsed) ? parsed.filter(Boolean) : [];
          }
        } catch { concepts = []; }
        if (!concepts.length) return null;
        return (
          <div className="bg-white border border-gray-200 rounded-xl p-5 mb-6">
            <div className="flex items-center gap-2 mb-3">
              <ListChecks className="h-4 w-4 text-indigo-500" />
              <h3 className="text-sm font-semibold text-gray-900">Concepts Covered</h3>
            </div>
            <ul className="space-y-2">
              {concepts.map((concept, i) => (
                <li key={i} className="flex items-start gap-2 text-sm text-gray-600">
                  <span className="inline-flex items-center justify-center h-5 w-5 rounded-full bg-indigo-50 text-indigo-600 text-[11px] font-semibold shrink-0 mt-0.5">
                    {i + 1}
                  </span>
                  {concept}
                </li>
              ))}
            </ul>
          </div>
        );
      })()}

      {locked && (
        <div className="bg-gray-50 border border-gray-200 rounded-xl p-8 text-center mb-6">
          <Lock className="h-10 w-10 mx-auto text-gray-300 mb-3" />
          <h3 className="text-lg font-semibold text-gray-700">This Level is Locked</h3>
          <p className="text-gray-500 text-sm mt-2">Complete the previous level to unlock this one.</p>
          <Link to={`/student/courses/${courseId}`} className="mt-4 inline-flex items-center gap-2 text-indigo-600 hover:text-indigo-800 font-medium text-sm">
            View Course Progress <ArrowRight className="h-4 w-4" />
          </Link>
        </div>
      )}

      {completed && (
        <div className="bg-emerald-50 border border-emerald-200 rounded-xl p-6 text-center mb-6">
          <CheckCircle2 className="h-8 w-8 mx-auto text-emerald-500 mb-2" />
          <h3 className="text-lg font-semibold text-emerald-800">Level Completed!</h3>
          <p className="text-emerald-600 text-sm mt-1">Great job! You've completed all requirements for this level.</p>
          <Link to={`/student/courses/${courseId}`} className="mt-3 inline-flex items-center gap-2 text-emerald-700 hover:text-emerald-900 font-medium text-sm">
            Continue to Next Level <ArrowRight className="h-4 w-4" />
          </Link>
        </div>
      )}

      {/* Quick status */}
      <div className="grid grid-cols-3 gap-3 mb-6">
        {[
          { label: 'Learning', status: d.learningStatus },
          { label: 'Quiz', status: d.quizStatus },
          { label: 'Assessment', status: d.assessmentStatus },
        ].map(({ label, status }) => (
          <div key={label} className="bg-white rounded-lg border border-gray-200 p-3 text-center">
            <div className={cn('text-lg font-bold', status === 'COMPLETED' || status === 'PASSED' ? 'text-emerald-600' : status === 'FAILED' ? 'text-red-500' : 'text-gray-400')}>
              {status === 'COMPLETED' || status === 'PASSED' ? '✓' : status === 'FAILED' ? '✕' : '○'}
            </div>
            <div className="text-[11px] text-gray-500 mt-0.5 font-medium">{label}</div>
          </div>
        ))}
      </div>

      {/* Steps */}
      {!locked && (
        <div>
          <h2 className="text-sm font-semibold text-gray-700 mb-4">Level Progression</h2>
          <Step
            icon={BookOpen}
            title="Learning Content"
            status={d.learningStatus}
            detail={
              d.learningStatus === 'COMPLETED' ? 'All learning content completed.' :
              d.learningStatus === 'IN_PROGRESS' ? 'Continue where you left off.' :
              'Complete the required learning to unlock the quiz.'
            }
            action={
              d.learningStatus === 'NOT_STARTED' ? 'Start Learning' :
              d.learningStatus === 'IN_PROGRESS' ? 'Continue Learning' : null
            }
            onClick={() => nav(`/student/courses/${courseId}/levels/${levelId}/learning`)}
          />
          <Step
            icon={HelpCircle}
            title="Level Quiz"
            status={d.quizStatus}
            detail={
              d.quizStatus === 'PASSED' ? `Quiz passed! (Score: ${d.lastScore || '-'}%)` :
              d.quizStatus === 'FAILED' ? 'Quiz not passed. Review and try again.' :
              d.quizStatus === 'AVAILABLE' ? `Pass mark: ${d.quizPassPercent}%` :
              d.quizStatus === 'ATTEMPTS_EXHAUSTED' ? 'Maximum attempts reached.' :
              'Complete learning to unlock the quiz.'
            }
            action={
              d.quizStatus === 'AVAILABLE' || d.quizStatus === 'FAILED' || d.quizStatus === 'ATTEMPTS_EXHAUSTED' ? 'Take Quiz' : null
            }
            onClick={() => {
              if (['AVAILABLE','FAILED','ATTEMPTS_EXHAUSTED'].includes(d.quizStatus))
                nav(`/student/courses/${courseId}/levels/${levelId}/quiz`);
            }}
          />
          <Step
            icon={ClipboardCheck}
            title="Level Assessment"
            status={d.assessmentStatus}
            detail={
              d.assessmentStatus === 'PASSED' ? 'Assessment passed! Level completed.' :
              d.assessmentStatus === 'FAILED' ? `Attempts used: ${d.assessmentAttemptsUsed || 0}${d.assessmentAttemptsRemaining != null ? ' / ' + (d.assessmentAttemptsUsed + d.assessmentAttemptsRemaining) : ''}` :
              d.assessmentStatus === 'BOOKED' ? 'Assessment booked. View your booking details.' :
              d.assessmentStatus === 'ELIGIBLE' || d.assessmentStatus === 'BOOKING_REQUIRED' ? 'Eligible to book. Choose an available slot.' :
              'Pass the quiz to unlock the assessment.'
            }
            action={
              d.assessmentStatus === 'ELIGIBLE' || d.assessmentStatus === 'BOOKING_REQUIRED' ? 'Book Assessment' :
              d.assessmentStatus === 'BOOKED' ? 'View Booking' :
              d.assessmentStatus === 'IN_PROGRESS' ? 'View Assessment' :
              d.assessmentStatus === 'FAILED' && !d.requiresApproval ? 'Book Reattempt' :
              d.assessmentStatus === 'FAILED' && d.requiresApproval ? 'Request Reattempt' : null
            }
            onClick={() => nav(`/student/courses/${courseId}/levels/${levelId}/assessment`)}
            last
          />
        </div>
      )}

      {d.hasPendingReattemptRequest && (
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
