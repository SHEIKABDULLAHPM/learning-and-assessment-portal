import { useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Building, Clock, User, Hash, GraduationCap, Landmark,
  ShieldCheck, Hourglass, ArrowRight, ArrowLeft, RefreshCw
} from 'lucide-react';
import portalLogo from '../../assets/portal-logo.png';
import { cn } from '../../lib/utils';
import { getMyAssessmentAttendance } from '../../features/assessment/assessmentService';

/* Module scope, not inside render: a component defined during render is a new component
   type on every render, so React unmounts and remounts its subtree each time the 15s poll
   lands — which discards focus and any in-progress interaction. */
function DetailField({ icon: Icon, label, value, wide = false }) {
  return (
    <div className={cn('min-w-0', wide && 'sm:col-span-2')}>
      <div className="flex items-center gap-1.5">
        {Icon && <Icon className="h-3.5 w-3.5 text-indigo-600 shrink-0" aria-hidden="true" />}
        <p className="text-[10px] sm:text-[11px] font-bold uppercase tracking-wider text-slate-500">
          {label}
        </p>
      </div>
      {/* break-words, never truncate: this row sits beside a fixed-width photo frame, so a
          long department or slot window has to wrap instead of being clipped to an ellipsis. */}
      <p className="mt-1 text-sm sm:text-[15px] font-bold leading-snug text-slate-900 break-words">
        {value || '—'}
      </p>
    </div>
  );
}

/**
 * Pre-exam waiting room.
 *
 * <p>This screen used to let the student declare their OWN attendance: a
 * `useState('PRESENT')` default plus Present/Absent buttons, with "Launch Assessment"
 * enabled immediately. That is not an attendance system — the student chose their own
 * status and the server never saw it. The status shown here is now read from the server
 * (`attendance/my-status`) and can only be changed by the owning instructor.</p>
 *
 * <p>Exactly seven details are shown — photo, name, registration number, department,
 * academic year, slot start/end, venue — plus the attendance state and the action. No
 * attempt count: the exam attempt limit is enforced server-side and displaying it here
 * told students nothing actionable while giving them a number to reason about.</p>
 *
 * <p>Self-service seat release was removed. "I'm not attending — release my seat" expired
 * the student's own active bookings and started a 1-day cooldown — a destructive action on
 * a booked seat that a student could fire after being marked PRESENT. The backend endpoint
 * that backed it (POST /api/student/levels/{id}/mark-absent) is gone too, so the capability
 * is removed rather than merely hidden. Capacity is now released by the instructor marking
 * the student ABSENT, or by the booking expiry sweep. This screen is read-only apart from
 * "Launch Assessment".</p>
 *
 * <p>The fullscreen/Back-button lockdown that used to live on this screen was also
 * removed. It exists to stop cheating during a running test, and nothing is running yet
 * — a student idling at a venue waiting to be marked present was being blocked from
 * pressing Back or reloading, which serves no security purpose and strands them if the
 * page needs a refresh. The exam pages themselves keep their own fullscreen enforcement.</p>
 */
export default function StudentSlotAttendanceFullScreen({
  assessmentData,
  course,
}) {
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const assessmentId = assessmentData?.encryptedId || assessmentData?.assessmentId || assessmentData?.id;

  // Poll for the instructor's mark. This is the whole point of the screen: the student is
  // waiting for a human to roll-call them, so the state is pushed by polling rather than
  // left to a refresh. 15s keeps the handover feeling immediate without hammering the API.
  const { data: attendance, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['assessment-attendance', 'me', assessmentId],
    queryFn: () => getMyAssessmentAttendance(assessmentId),
    enabled: Boolean(assessmentId),
    refetchInterval: 15000,
    refetchOnWindowFocus: true,
  });

  const isPresent = attendance?.status === 'PRESENT';
  const isBookingReleased = error?.response?.status === 403;

  const handleReturnToCourse = () => {
    queryClient.invalidateQueries({ queryKey: ['level-assessment'] });
    queryClient.invalidateQueries({ queryKey: ['my-courses'] });
    queryClient.invalidateQueries({ queryKey: ['course-levels'] });
    const cid = course?.encryptedId || course?.courseId;
    if (cid) {
      navigate(`/student/my-courses/${cid}/learn`);
    } else {
      navigate('/student/courses');
    }
  };

  // Prefer the attendance record (authoritative) and fall back to the level-assessment
  // payload so the screen still renders useful details if attendance has not loaded yet.
  const details = useMemo(() => {
    const slotStart = attendance?.slotStart || assessmentData?.bookingStartDateTime || assessmentData?.scheduledAt;
    const slotEnd = attendance?.slotEnd || assessmentData?.bookingEndDateTime;
    return {
      photoUrl: attendance?.studentPhotoUrl ?? null,
      name: attendance?.studentName || null,
      regNo: attendance?.registrationNumber || null,
      department: attendance?.department || null,
      academicYear: attendance?.academicYear || null,
      slotStart,
      slotEnd,
      venue: attendance?.venueName || assessmentData?.bookingVenueName || assessmentData?.venueName || null,
    };
  }, [attendance, assessmentData]);

  const formattedTiming = useMemo(() => {
    const { slotStart, slotEnd } = details;
    if (!slotStart) return '—';
    const parse = (v) => new Date(String(v).replace(' ', 'T'));
    const s = parse(slotStart);
    if (isNaN(s.getTime())) return String(slotStart);

    const date = s.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' });
    const startTime = s.toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit', hour12: true });
    if (slotEnd) {
      const e = parse(slotEnd);
      if (!isNaN(e.getTime())) {
        const endTime = e.toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit', hour12: true });
        return `${date} • ${startTime} - ${endTime}`;
      }
    }
    return `${date} • ${startTime}`;
  }, [details]);

  const handleLaunch = () => {
    if (!assessmentId) return;
    navigate(`/student/assessment/${assessmentId}/guidelines`);
  };

  if (!assessmentId) return null;

  return (
    <div className="fixed inset-0 z-[99999] w-screen h-screen min-h-screen bg-[#f8fafc] text-slate-900 flex flex-col items-center justify-center p-4 sm:p-6 overflow-y-auto">
      <div className="fixed inset-0 overflow-hidden pointer-events-none -z-10 bg-[#f8fafc]">
        <div className="absolute -top-24 right-1/4 w-[600px] h-[600px] bg-indigo-100/50 rounded-full blur-[100px]" />
        <div className="absolute -bottom-24 left-1/4 w-[600px] h-[600px] bg-violet-100/40 rounded-full blur-[100px]" />
      </div>

      <div className="w-full max-w-2xl bg-white border border-slate-200/90 rounded-3xl shadow-2xl shadow-indigo-900/10 p-6 sm:p-8 flex flex-col relative overflow-hidden transition-all duration-300">

        {/* Header */}
        <div className="flex items-center justify-between border-b border-slate-100 pb-5 mb-6">
          <div className="flex items-center gap-3">
            <img src={portalLogo} alt="Portal Logo" className="h-9 w-9 object-contain shrink-0" />
            <span className="font-extrabold text-xl text-slate-900 tracking-tight">SkillStreak</span>
          </div>
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => navigate('/student/courses')}
              className="p-1.5 px-2.5 rounded-lg bg-slate-100 hover:bg-slate-200 text-slate-700 text-xs font-semibold flex items-center gap-1.5 transition-colors cursor-pointer border border-slate-200"
              title="Return to courses"
            >
              <ArrowLeft className="h-3.5 w-3.5 text-slate-600" />
              <span className="hidden sm:inline">Back</span>
            </button>
            <button
              type="button"
              onClick={() => refetch()}
              className="p-1.5 rounded-lg bg-slate-100 hover:bg-slate-200 text-slate-700 text-xs font-semibold flex items-center gap-1.5 transition-colors cursor-pointer border border-slate-200"
              title="Check attendance status again"
            >
              <RefreshCw className={cn('h-3.5 w-3.5 text-slate-600', isLoading && 'animate-spin')} />
              <span className="hidden sm:inline">Refresh</span>
            </button>
          </div>
        </div>

        {/* Title */}
        <div className="mb-5">
          <h2 className="text-lg sm:text-xl font-black text-slate-900 tracking-tight">
            {assessmentData?.title || 'Assessment'}
          </h2>
          {course?.title && (
            <p className="text-sm text-slate-500 mt-0.5">{course.title}</p>
          )}
        </div>

        {/* Passport photo + the seven permitted details.
            The photo is a fixed 7:9 ID-photo frame (35×45mm ratio) on the left, and the
            details sit in a two-column grid to its right that is stretched to the same
            height and centred against it. A fixed-ratio frame plus an intrinsic grid is what
            keeps the two columns aligned: neither one can grow the other, and every field
            wraps rather than being clipped. Single column on phones, where a photo beside
            two columns of fields would squeeze the labels. */}
        <div className="flex flex-col items-center gap-6 sm:flex-row sm:items-stretch sm:gap-7 mb-6">
          <div className="shrink-0 flex sm:flex-col justify-center">
            <div className="w-28 sm:w-32 aspect-[7/9] rounded-xl bg-white p-1.5 ring-1 ring-slate-200 shadow-md shadow-slate-900/10 flex">
              {details.photoUrl ? (
                <img
                  src={details.photoUrl.startsWith('http') ? details.photoUrl : `/${details.photoUrl.replace(/^\/+/, '')}`}
                  alt={details.name || 'Student photo'}
                  className="h-full w-full rounded-lg object-cover bg-slate-100"
                />
              ) : (
                <div className="h-full w-full rounded-lg bg-slate-100 flex items-center justify-center">
                  <User className="h-10 w-10 text-slate-300" aria-hidden="true" />
                </div>
              )}
            </div>
          </div>

          {/* items-stretch + my-auto: the grid fills the photo column's height and is centred
              against it, so the block stays visually balanced at any number of rows. */}
          <div className="w-full min-w-0 grid grid-cols-1 sm:grid-cols-2 gap-x-6 gap-y-4 content-center">
            <DetailField icon={User} label="Name" value={details.name} wide />
            <DetailField icon={Hash} label="Register No" value={details.regNo} />
            <DetailField icon={GraduationCap} label="Academic Year" value={details.academicYear} />
            <DetailField icon={Landmark} label="Department" value={details.department} />
            <DetailField icon={Building} label="Venue" value={details.venue} />
            <DetailField icon={Clock} label="Slot Timing" value={formattedTiming} wide />
          </div>
        </div>

        {/* Attendance state — server-owned, not self-declared */}
        <div
          className={cn(
            'p-4 rounded-2xl border mb-5 flex items-start gap-3',
            isBookingReleased
              ? 'bg-amber-50 border-amber-200'
              : isError
                ? 'bg-rose-50 border-rose-200'
                : isPresent
                  ? 'bg-emerald-50 border-emerald-200'
                  : 'bg-amber-50 border-amber-200'
          )}
        >
          {isPresent ? (
            <ShieldCheck className="h-5 w-5 text-emerald-600 shrink-0 mt-0.5" />
          ) : (
            <Hourglass className="h-5 w-5 text-amber-600 shrink-0 mt-0.5" />
          )}
          <div className="min-w-0">
            <p
              className={cn(
                'text-sm font-bold',
                isBookingReleased ? 'text-amber-900' : isError ? 'text-rose-800' : isPresent ? 'text-emerald-800' : 'text-amber-800'
              )}
            >
              {isBookingReleased
                ? 'Slot Booking Released'
                : isError
                  ? 'Could not load your attendance status'
                  : isPresent
                    ? 'You are marked Present'
                    : 'Waiting for your instructor to mark you Present'}
            </p>
            <p
              className={cn(
                'text-xs mt-1 leading-relaxed',
                isBookingReleased ? 'text-amber-800' : isError ? 'text-rose-700' : isPresent ? 'text-emerald-700' : 'text-amber-700'
              )}
            >
              {isBookingReleased
                ? 'Your booking for this slot is no longer active (it may have been cancelled or released by your instructor). You can return to the course and book a new slot.'
                : isError
                  ? 'Please refresh. If this persists, speak to your instructor.'
                  : isPresent
                    ? 'You may launch the assessment now.'
                    : 'This page updates automatically every few seconds. You will be able to launch the assessment as soon as your instructor marks you Present.'}
            </p>
          </div>
        </div>

        {/* Primary action — only available once the server says PRESENT */}
        {isBookingReleased ? (
          <button
            type="button"
            onClick={handleReturnToCourse}
            className="w-full py-3.5 px-6 rounded-2xl font-bold text-sm sm:text-base active:scale-[0.99] flex items-center justify-center gap-2.5 transition-all duration-200 bg-indigo-600 hover:bg-indigo-700 shadow-lg shadow-indigo-600/25 text-white cursor-pointer group"
          >
            <span>Return to Course & Book Again</span>
            <ArrowRight className="h-4 w-4 group-hover:translate-x-1.5 transition-transform duration-200" />
          </button>
        ) : (
          <button
            type="button"
            onClick={handleLaunch}
            disabled={!isPresent}
            className={cn(
              'w-full py-3.5 px-6 rounded-2xl font-bold text-sm sm:text-base active:scale-[0.99] flex items-center justify-center gap-2.5 transition-all duration-200',
              isPresent
                ? 'bg-gradient-to-r from-indigo-600 to-violet-600 hover:from-indigo-700 hover:to-violet-700 shadow-lg shadow-indigo-600/25 text-white cursor-pointer group'
                : 'bg-slate-100 text-slate-400 cursor-not-allowed shadow-none'
            )}
          >
            {isPresent ? (
              <>
                <span>Launch Assessment</span>
                <ArrowRight className="h-4 w-4 group-hover:translate-x-1.5 transition-transform duration-200" />
              </>
            ) : (
              <>
                <Hourglass className="h-4 w-4" />
                <span>Launch Assessment</span>
              </>
            )}
          </button>
        )}
      </div>
    </div>
  );
}