import { Link, useLocation } from 'react-router-dom';
import {
  ArrowLeft, RotateCcw, Clock, ShieldCheck, Trophy, AlertTriangle, XCircle
} from 'lucide-react';
import Button, { buttonVariants } from '../ui/Button';
import { cn } from '../../lib/utils';

/**
 * Quiz results screen displaying only the final score and result.
 * Extra details such as questions, answers, breakdowns, and attempt history are withheld.
 */
export default function QuizResults({
  courseId,
  result,
  onRetry,
  alreadyPassed = false,
  timeExpired = false,
  passingPercentage = 50,
}) {
  const percentage = result?.percentage ?? 0;
  const passed = alreadyPassed || result?.passed;
  const scoreColor = passed ? 'text-emerald-600' : 'text-amber-600';

  const location = useLocation();
  const isMyCourses = location.pathname.includes('/my-courses');
  const returnPath = isMyCourses
    ? `/student/my-courses/${courseId}/learn`
    : `/student/courses/${courseId}/learn`;

  return (
    <div className="min-h-screen bg-slate-50">
      {/* Top bar */}
      <div className="bg-white border-b border-gray-200 px-4 sm:px-6 py-3 sticky top-0 z-10">
        <div className="max-w-2xl mx-auto flex items-center justify-between">
          <Link
            to={returnPath}
            className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 transition-colors"
          >
            <ArrowLeft className="h-4 w-4 mr-1.5" /> Back to Course
          </Link>
        </div>
      </div>

      <div className="max-w-lg mx-auto px-4 sm:px-6 py-12 animate-fadeIn">
        <div className="bg-white rounded-2xl border border-gray-200 shadow-xl shadow-gray-200/50 p-8 text-center relative overflow-hidden">
          <div className="absolute inset-x-0 top-0 h-1.5 bg-gradient-to-r from-indigo-500 via-violet-500 to-emerald-500" />

          {timeExpired && (
            <div className="mb-6 inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-amber-50 text-amber-700 border border-amber-200 text-xs font-semibold">
              <Clock className="h-4 w-4 shrink-0" /> Time expired — answers were submitted automatically
            </div>
          )}

          <div className="mb-6">
            {passed ? (
              <div className="w-16 h-16 rounded-2xl bg-emerald-50 text-emerald-600 flex items-center justify-center mx-auto mb-4 border border-emerald-100 shadow-sm">
                <Trophy className="h-8 w-8 text-emerald-500" />
              </div>
            ) : (
              <div className="w-16 h-16 rounded-2xl bg-amber-50 text-amber-600 flex items-center justify-center mx-auto mb-4 border border-amber-100 shadow-sm">
                <XCircle className="h-8 w-8 text-amber-500" />
              </div>
            )}
            <h1 className="text-2xl font-bold text-gray-900">
              {passed ? 'Quiz Passed!' : 'Quiz Completed'}
            </h1>
            <p className="text-sm text-gray-500 mt-1">
              {passed
                ? 'Congratulations! You have successfully passed this quiz.'
                : 'You have completed this attempt.'}
            </p>
          </div>

          {/* Final Score Display */}
          <div className="bg-slate-50 border border-gray-100 rounded-2xl p-6 mb-6">
            <p className="text-xs font-semibold text-gray-400 uppercase tracking-wider mb-2">Final Score</p>
            <p className={cn('text-6xl font-black tracking-tight', scoreColor)}>
              {percentage}%
            </p>

            <div className="mt-4">
              <div className="h-2 bg-gray-200 rounded-full overflow-hidden max-w-xs mx-auto">
                <div
                  className={cn(
                    'h-full rounded-full transition-all duration-700',
                    passed ? 'bg-emerald-500' : 'bg-amber-500'
                  )}
                  style={{ width: `${Math.min(100, Math.max(0, percentage))}%` }}
                />
              </div>
            </div>

            <div className="mt-4 flex items-center justify-center gap-2">
              {passed ? (
                <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-emerald-100 text-emerald-800 text-xs font-semibold">
                  <ShieldCheck className="h-4 w-4 text-emerald-600" /> Passed
                </span>
              ) : (
                <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-amber-100 text-amber-800 text-xs font-semibold">
                  <AlertTriangle className="h-4 w-4 text-amber-600" /> Pass requirement: {passingPercentage}%
                </span>
              )}
            </div>
          </div>

          {alreadyPassed && (
            <div className="mb-6 bg-emerald-50 border border-emerald-200 rounded-xl p-3 text-center">
              <p className="text-xs text-emerald-700 font-medium">
                You have passed this quiz. Reattempt is not required.
              </p>
            </div>
          )}

          {/* Actions */}
          <div className="flex gap-3 justify-center">
            {!alreadyPassed && !passed && (
              <Button variant="secondary" onClick={onRetry} className="flex-1">
                <RotateCcw className="h-4 w-4 mr-1.5" /> Retake Quiz
              </Button>
            )}
            <Link
              to={returnPath}
              className={cn(buttonVariants({ variant: 'primary' }), 'flex-1')}
            >
              Continue Learning
            </Link>
          </div>
        </div>
      </div>
    </div>
  );
}
