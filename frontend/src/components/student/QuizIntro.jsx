import { Link, useLocation } from 'react-router-dom';
import { HelpCircle, ArrowLeft, BookOpen, ShieldCheck, Clock, Play } from 'lucide-react';
import Button, { buttonVariants } from '../../components/ui/Button';
import { cn } from '../../lib/utils';

/**
 * Simplified Quiz Intro Screen:
 * Displays Course Name, Eligibility / Pass Criteria, Questions for this Attempt, and a Take Quiz button.
 */
export default function QuizIntro({
  courseId,
  quiz,
  course,
  user,
  previousAttempts = [],
  onStart,
  alreadyPassed = false,
}) {
  const location = useLocation();
  const isMyCourses = location.pathname.includes('/my-courses');
  const questions = quiz?.questions || [];
  const qpa = quiz?.questionsPerAttempt;
  const displayQuestionCount = (qpa && qpa > 0) ? qpa : (questions.length || 0);
  const duration = quiz?.durationMinutes > 0 ? quiz.durationMinutes : 0;
  const passingPercentage = quiz?.passingPercentage || 50;
  const courseTitle = course?.title || 'Course';
  const quizTitle = quiz?.title || 'Module Quiz';

  const backUrl = isMyCourses
    ? `/student/my-courses/${courseId}/learn`
    : `/student/courses/${courseId}/learn`;

  return (
    <div className="min-h-screen bg-slate-50 flex items-center justify-center p-4">
      <div className="max-w-md w-full animate-fadeIn">
        <div className="bg-white rounded-2xl shadow-xl shadow-gray-200/70 border border-gray-200 overflow-hidden">
          {/* Clean Gradient Header */}
          <div className="bg-gradient-to-br from-indigo-600 to-violet-700 p-8 text-center text-white relative">
            <div className="bg-white/15 backdrop-blur-sm w-14 h-14 rounded-2xl flex items-center justify-center mx-auto mb-3 shadow-md">
              <HelpCircle className="h-7 w-7 text-white" />
            </div>
            <p className="text-indigo-200 text-xs font-semibold uppercase tracking-wider mb-1">
              {courseTitle}
            </p>
            <h1 className="text-2xl font-bold tracking-tight text-white">{quizTitle}</h1>
            {quiz?.description && (
              <p className="text-indigo-100/90 mt-1.5 text-xs line-clamp-2">{quiz.description}</p>
            )}
          </div>

          {/* Simple Details Section */}
          <div className="p-6 space-y-4">
            {alreadyPassed && (
              <div className="bg-emerald-50 border border-emerald-200 rounded-xl p-3.5 flex items-center gap-3">
                <ShieldCheck className="h-5 w-5 text-emerald-600 shrink-0" />
                <div>
                  <p className="text-xs font-bold text-emerald-800">Quiz Already Passed</p>
                  <p className="text-[11px] text-emerald-600">You have already completed and passed this quiz.</p>
                </div>
              </div>
            )}

            <div className="divide-y divide-gray-100 rounded-xl border border-gray-100 bg-slate-50/70 overflow-hidden">
              {/* Course Name */}
              <div className="p-4 flex items-center justify-between">
                <span className="text-xs font-medium text-gray-500">Course Name</span>
                <span className="text-xs font-bold text-gray-800 text-right max-w-[200px] truncate" title={courseTitle}>
                  {courseTitle}
                </span>
              </div>

              {/* Questions published for this attempt */}
              <div className="p-4 flex items-center justify-between">
                <span className="text-xs font-medium text-gray-500">Questions for this Attempt</span>
                <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-indigo-50 text-indigo-700 font-bold text-xs border border-indigo-100">
                  <BookOpen className="h-3.5 w-3.5" /> {displayQuestionCount} Questions
                </span>
              </div>

              {/* Eligibility Criteria */}
              <div className="p-4 flex items-center justify-between">
                <span className="text-xs font-medium text-gray-500">Eligibility / Pass Criteria</span>
                <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-emerald-50 text-emerald-700 font-bold text-xs border border-emerald-100">
                  <ShieldCheck className="h-3.5 w-3.5" /> Minimum {passingPercentage}% Score
                </span>
              </div>

              {/* Duration (if specified) */}
              {duration > 0 && (
                <div className="p-4 flex items-center justify-between">
                  <span className="text-xs font-medium text-gray-500">Time Limit</span>
                  <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-slate-100 text-gray-700 font-bold text-xs">
                    <Clock className="h-3.5 w-3.5 text-gray-500" /> {duration} Minutes
                  </span>
                </div>
              )}
            </div>

            {/* Action Buttons: Back & Take Quiz */}
            <div className="pt-2 flex flex-col sm:flex-row gap-3">
              <Link
                to={backUrl}
                className={cn(buttonVariants({ variant: 'secondary' }), 'flex-1 justify-center')}
              >
                <ArrowLeft className="h-4 w-4 mr-1.5" /> Back
              </Link>
              {!alreadyPassed && (
                <Button
                  onClick={onStart}
                  className="flex-1 justify-center shadow-lg shadow-indigo-600/25"
                  size="lg"
                >
                  <Play className="h-4 w-4 mr-1.5 fill-current" /> Take Quiz
                </Button>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
