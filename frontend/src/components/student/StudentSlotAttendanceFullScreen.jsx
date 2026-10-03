import { useState, useEffect, useCallback, useRef, useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Building, Clock, User, Hash, Check, Sparkles, ArrowRight,
  Maximize2, Lock, AlertTriangle, ShieldAlert, XCircle, AlertOctagon
} from 'lucide-react';
import api from '../../lib/axios';
import { useAuth } from '../../hooks/useAuth';
import { getProfile } from '../../features/user/userService';
import portalLogo from '../../assets/portal-logo.png';
import { cn } from '../../lib/utils';

export default function StudentSlotAttendanceFullScreen({
  assessmentData,
  course,
  levelId,
  onAbsentRecorded,
}) {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { user: authUser } = useAuth();
  const [attendanceStatus, setAttendanceStatus] = useState('PRESENT');
  const [isSubmittingAbsent, setIsSubmittingAbsent] = useState(false);
  const [isFullscreen, setIsFullscreen] = useState(() => Boolean(document.fullscreenElement));
  const [exitAttemptCount, setExitAttemptCount] = useState(0);
  const [showExitWarning, setShowExitWarning] = useState(false);
  const [warningReason, setWarningReason] = useState('');
  const isNavigatingToAssessmentRef = useRef(false);

  const { data: profile } = useQuery({
    queryKey: ['profile'],
    queryFn: getProfile,
  });

  // Trigger Warning Popup & Increment Exit Count
  const triggerExitWarning = useCallback((reason) => {
    if (isNavigatingToAssessmentRef.current) return;
    setExitAttemptCount((prev) => prev + 1);
    setWarningReason(reason || 'Unauthorized attempt to exit the full screen assessment window.');
    setShowExitWarning(true);
  }, []);

  // Return to test and re-lock browser into Fullscreen
  const handleAcknowledgeWarning = useCallback(async () => {
    setShowExitWarning(false);
    try {
      if (!document.fullscreenElement && document.documentElement.requestFullscreen) {
        await document.documentElement.requestFullscreen();
        setIsFullscreen(true);
      }
    } catch (err) {
      // Browser gesture restriction fallback
    }
  }, []);

  // History trap (prevents browser Back button) & Window security listeners
  useEffect(() => {
    // 1. Trap Browser Back Button Navigation
    window.history.pushState(null, '', window.location.href);
    const handlePopState = (e) => {
      e.preventDefault();
      window.history.pushState(null, '', window.location.href);
      triggerExitWarning('You attempted to click the Back button or navigate away from the test.');
    };

    // 2. Prevent Closing Tab or Reloading Page (beforeunload)
    const handleBeforeUnload = (e) => {
      if (isNavigatingToAssessmentRef.current) return;
      triggerExitWarning('You attempted to close or reload the test window.');
      e.preventDefault();
      e.returnValue = 'Assessment session in progress. Leaving may cause disqualification.';
      return e.returnValue;
    };

    // 3. Monitor Fullscreen Exit (Escape key or browser exit)
    const handleFullscreenChange = () => {
      const active = Boolean(document.fullscreenElement);
      setIsFullscreen(active);
      if (!active && !isNavigatingToAssessmentRef.current) {
        triggerExitWarning('You exited or minimized the required full screen test window.');
      }
    };

    // 4. Intercept Keyboard Shortcuts (Alt+Left, Escape, Backspace, Ctrl+W, Ctrl+R, F5)
    const handleKeyDown = (e) => {
      if (isNavigatingToAssessmentRef.current) return;

      // Escape key
      if (e.key === 'Escape') {
        e.preventDefault();
        triggerExitWarning('Escape key pressed: Exiting full screen is not permitted during test timing.');
      }
      // Alt + Left Arrow (Back shortcut)
      if (e.altKey && e.key === 'ArrowLeft') {
        e.preventDefault();
        triggerExitWarning('Back navigation shortcut detected.');
      }
      // F5 or Ctrl+R (Reload)
      if (e.key === 'F5' || (e.ctrlKey && e.key.toLowerCase() === 'r')) {
        e.preventDefault();
        triggerExitWarning('Page reload is locked during the active assessment session.');
      }
      // Ctrl+W or Ctrl+F4 (Close Tab)
      if (e.ctrlKey && (e.key.toLowerCase() === 'w' || e.key === 'F4')) {
        e.preventDefault();
        triggerExitWarning('Attempt to close test tab intercepted.');
      }
    };

    // 5. Initial Fullscreen Activation on mount
    const enterFullscreen = async () => {
      try {
        if (!document.fullscreenElement && document.documentElement.requestFullscreen) {
          await document.documentElement.requestFullscreen();
          setIsFullscreen(true);
        }
      } catch (err) {
        // Will be triggered on first interaction
      }
    };

    enterFullscreen();

    const handleInitialInteraction = () => {
      if (!document.fullscreenElement && document.documentElement.requestFullscreen) {
        document.documentElement.requestFullscreen()
          .then(() => setIsFullscreen(true))
          .catch(() => {});
      }
    };

    window.addEventListener('popstate', handlePopState);
    window.addEventListener('beforeunload', handleBeforeUnload);
    document.addEventListener('fullscreenchange', handleFullscreenChange);
    window.addEventListener('keydown', handleKeyDown);
    window.addEventListener('click', handleInitialInteraction, { once: true });

    return () => {
      window.removeEventListener('popstate', handlePopState);
      window.removeEventListener('beforeunload', handleBeforeUnload);
      document.removeEventListener('fullscreenchange', handleFullscreenChange);
      window.removeEventListener('keydown', handleKeyDown);
      window.removeEventListener('click', handleInitialInteraction);
    };
  }, [triggerExitWarning]);

  const toggleFullscreenMode = async () => {
    try {
      if (!document.fullscreenElement) {
        await document.documentElement.requestFullscreen();
        setIsFullscreen(true);
      } else {
        triggerExitWarning('You attempted to exit full screen mode.');
      }
    } catch (err) {
      console.warn('Fullscreen toggle failed:', err);
    }
  };

  if (!assessmentData) return null;

  // Real Student Details
  const studentName = profile?.fullName || authUser?.fullName || 'Student';
  const regNo =
    profile?.rollNumber ||
    authUser?.rollNumber ||
    (profile?.userId ? `REG-${String(profile.userId).padStart(5, '0')}` : authUser?.userId ? `REG-${String(authUser.userId).padStart(5, '0')}` : '—');

  // Real Venue
  const venueName = assessmentData?.bookingVenueName || assessmentData?.venueName || 'Main Lab';

  // Real Timing
  const startDt = assessmentData?.bookingStartDateTime || assessmentData?.scheduledAt;
  const endDt = assessmentData?.bookingEndDateTime;

  const formattedTiming = useMemo(() => {
    if (!startDt) return '—';
    try {
      const s = new Date(String(startDt).replace(' ', 'T'));
      if (isNaN(s.getTime())) return String(startDt);

      const dateStr = s.toLocaleDateString('en-US', {
        month: 'short',
        day: 'numeric',
        year: 'numeric',
      });

      const startTimeStr = s.toLocaleTimeString('en-US', {
        hour: 'numeric',
        minute: '2-digit',
        hour12: true,
      });

      if (endDt) {
        const e = new Date(String(endDt).replace(' ', 'T'));
        if (!isNaN(e.getTime())) {
          const endTimeStr = e.toLocaleTimeString('en-US', {
            hour: 'numeric',
            minute: '2-digit',
            hour12: true,
          });
          return `${dateStr} • ${startTimeStr} - ${endTimeStr}`;
        }
      }
      return `${dateStr} • ${startTimeStr}`;
    } catch {
      return String(startDt);
    }
  }, [startDt, endDt]);

  // Assessment navigation resolution
  const assessmentId = assessmentData?.assessmentId || assessmentData?.id;
  const assessmentHref = assessmentId ? `/student/assessment/${assessmentId}/guidelines` : null;

  const handleAction = async () => {
    if (attendanceStatus === 'ABSENT') {
      setIsSubmittingAbsent(true);
      isNavigatingToAssessmentRef.current = true;
      try {
        const targetLvlId = levelId || assessmentData?.levelId;
        if (targetLvlId) {
          await api.post(`/student/levels/${targetLvlId}/mark-absent`);
        }
        if (document.fullscreenElement && document.exitFullscreen) {
          await document.exitFullscreen().catch(() => {});
        }
        await queryClient.invalidateQueries({ queryKey: ['level-assessment'] });
        await queryClient.invalidateQueries({ queryKey: ['course-levels'] });
        if (onAbsentRecorded) {
          onAbsentRecorded();
        }
      } catch (err) {
        console.error('Failed to mark absent:', err);
      } finally {
        setIsSubmittingAbsent(false);
      }
      return;
    }

    isNavigatingToAssessmentRef.current = true;
    try {
      if (!document.fullscreenElement && document.documentElement.requestFullscreen) {
        await document.documentElement.requestFullscreen();
      }
    } catch (err) {
      // Continue navigation
    }

    if (assessmentHref) {
      navigate(assessmentHref);
    }
  };

  return (
    <div className="fixed inset-0 z-[99999] w-screen h-screen min-h-screen bg-[#f8fafc] text-slate-900 flex flex-col items-center justify-center p-4 sm:p-6 overflow-y-auto select-none">
      {/* Soft ambient project brand background glow */}
      <div className="fixed inset-0 overflow-hidden pointer-events-none -z-10 bg-[#f8fafc]">
        <div className="absolute -top-24 right-1/4 w-[600px] h-[600px] bg-indigo-100/50 rounded-full blur-[100px]" />
        <div className="absolute -bottom-24 left-1/4 w-[600px] h-[600px] bg-violet-100/40 rounded-full blur-[100px]" />
      </div>

      {/* Main Container Card */}
      <div className="w-full max-w-xl bg-white border border-slate-200/90 rounded-3xl shadow-2xl shadow-indigo-900/10 p-6 sm:p-8 flex flex-col relative overflow-hidden transition-all duration-300">
        
        {/* Top Header: Logo with Name Only */}
        <div className="flex items-center justify-between border-b border-slate-100 pb-5 mb-6">
          <div className="flex items-center gap-3">
            <img
              src={portalLogo}
              alt="Portal Logo"
              className="h-9 w-9 object-contain shrink-0"
            />
            <span className="font-extrabold text-xl text-slate-900 tracking-tight">
              SkillStreak
            </span>
          </div>

          <div className="flex items-center gap-2">
            {exitAttemptCount > 0 && (
              <span className="px-2.5 py-1 rounded-lg bg-rose-50 text-rose-600 border border-rose-200 text-xs font-bold flex items-center gap-1.5 animate-pulse">
                <AlertTriangle className="h-3.5 w-3.5" />
                Attempts: {exitAttemptCount}
              </span>
            )}
            <button
              type="button"
              onClick={toggleFullscreenMode}
              className="p-1.5 rounded-lg bg-slate-100 hover:bg-slate-200 text-slate-700 text-xs font-semibold flex items-center gap-1.5 transition-colors cursor-pointer border border-slate-200"
              title={isFullscreen ? "Fullscreen Locked" : "Full Screen"}
            >
              {isFullscreen ? <Lock className="h-3.5 w-3.5 text-emerald-600" /> : <Maximize2 className="h-3.5 w-3.5 text-slate-600" />}
              <span className="hidden sm:inline">{isFullscreen ? "Locked" : "Full Screen"}</span>
            </button>
          </div>
        </div>

        {/* Essential Info Grid: Name, Register No, Venue, Timing, Present/Absent */}
        <div className="space-y-3.5 mb-6">
          
          {/* Row 1: Name */}
          <div className="p-3.5 sm:p-4 rounded-2xl bg-slate-50/90 border border-slate-200/80 flex items-center justify-between gap-4">
            <div className="flex items-center gap-2.5 text-slate-500 text-xs font-bold uppercase tracking-wider shrink-0">
              <User className="h-4 w-4 text-indigo-600 shrink-0" />
              <span>Name</span>
            </div>
            <p className="text-sm sm:text-base font-extrabold text-slate-900 truncate text-right">
              {studentName}
            </p>
          </div>

          {/* Row 2: Register No */}
          <div className="p-3.5 sm:p-4 rounded-2xl bg-slate-50/90 border border-slate-200/80 flex items-center justify-between gap-4">
            <div className="flex items-center gap-2.5 text-slate-500 text-xs font-bold uppercase tracking-wider shrink-0">
              <Hash className="h-4 w-4 text-indigo-600 shrink-0" />
              <span>Register No</span>
            </div>
            <p className="text-sm sm:text-base font-extrabold font-mono text-indigo-600 truncate text-right">
              {regNo}
            </p>
          </div>

          {/* Row 3: Venue */}
          <div className="p-3.5 sm:p-4 rounded-2xl bg-slate-50/90 border border-slate-200/80 flex items-center justify-between gap-4">
            <div className="flex items-center gap-2.5 text-slate-500 text-xs font-bold uppercase tracking-wider shrink-0">
              <Building className="h-4 w-4 text-indigo-600 shrink-0" />
              <span>Venue</span>
            </div>
            <p className="text-sm sm:text-base font-extrabold text-slate-900 truncate text-right">
              {venueName}
            </p>
          </div>

          {/* Row 4: Timing */}
          <div className="p-3.5 sm:p-4 rounded-2xl bg-slate-50/90 border border-slate-200/80 flex items-center justify-between gap-4">
            <div className="flex items-center gap-2.5 text-slate-500 text-xs font-bold uppercase tracking-wider shrink-0">
              <Clock className="h-4 w-4 text-indigo-600 shrink-0" />
              <span>Timing</span>
            </div>
            <p className="text-xs sm:text-sm font-bold text-indigo-700 truncate text-right">
              {formattedTiming}
            </p>
          </div>

          {/* Row 5: Present / Absent */}
          <div className="p-3.5 sm:p-4 rounded-2xl bg-slate-50/90 border border-slate-200/80 flex items-center justify-between gap-4">
            <div className="text-slate-500 text-xs font-bold uppercase tracking-wider shrink-0">
              <span>Attendance</span>
            </div>
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => setAttendanceStatus('PRESENT')}
                className={cn(
                  "px-4 py-1.5 rounded-xl text-xs font-bold transition-all flex items-center gap-1.5 cursor-pointer",
                  attendanceStatus === 'PRESENT'
                    ? "bg-emerald-600 text-white shadow-md shadow-emerald-600/20"
                    : "bg-white text-slate-600 border border-slate-200 hover:bg-slate-100"
                )}
              >
                <Check className="h-3.5 w-3.5 stroke-[2.5]" /> Present
              </button>
              <button
                type="button"
                onClick={() => setAttendanceStatus('ABSENT')}
                className={cn(
                  "px-4 py-1.5 rounded-xl text-xs font-bold transition-all flex items-center gap-1.5 cursor-pointer",
                  attendanceStatus === 'ABSENT'
                    ? "bg-rose-600 text-white shadow-md shadow-rose-600/20"
                    : "bg-white text-slate-600 border border-slate-200 hover:bg-slate-100"
                )}
              >
                <XCircle className="h-3.5 w-3.5" /> Absent
              </button>
            </div>
          </div>

        </div>

        {/* Action Button: Launch Assessment / Confirm Absent */}
        <div>
          <button
            type="button"
            onClick={handleAction}
            disabled={isSubmittingAbsent}
            className={cn(
              "w-full py-3.5 px-6 rounded-2xl font-bold text-sm sm:text-base shadow-lg active:scale-[0.99] flex items-center justify-center gap-2.5 transition-all duration-200 cursor-pointer text-white",
              attendanceStatus === 'ABSENT'
                ? "bg-rose-600 hover:bg-rose-700 shadow-rose-600/20"
                : "bg-gradient-to-r from-indigo-600 to-violet-600 hover:from-indigo-700 hover:to-violet-700 shadow-indigo-600/25 group"
            )}
          >
            {attendanceStatus === 'ABSENT' ? (
              <>
                <XCircle className="h-4 w-4" />
                <span>{isSubmittingAbsent ? 'Recording Absence...' : 'Confirm Absent & Exit'}</span>
              </>
            ) : (
              <>
                <Sparkles className="h-4 w-4" />
                <span>Launch Assessment</span>
                <ArrowRight className="h-4 w-4 group-hover:translate-x-1.5 transition-transform duration-200" />
              </>
            )}
          </button>
        </div>

      </div>

      {/* ── SECURITY EXIT WARNING MODAL POPUP ── */}
      {showExitWarning && (
        <div className="fixed inset-0 z-[100000] bg-slate-950/80 backdrop-blur-md flex items-center justify-center p-4 animate-fadeIn">
          <div className="w-full max-w-lg bg-white rounded-3xl border-2 border-rose-500/40 shadow-2xl p-6 sm:p-8 space-y-5 text-center relative overflow-hidden animate-scaleUp">
            <div className="absolute -top-24 -left-24 w-48 h-48 bg-rose-500/20 rounded-full blur-2xl pointer-events-none" />
            <div className="absolute -bottom-24 -right-24 w-48 h-48 bg-amber-500/20 rounded-full blur-2xl pointer-events-none" />

            <div className="h-16 w-16 rounded-2xl bg-rose-100 text-rose-600 border border-rose-200 flex items-center justify-center mx-auto shadow-inner">
              <AlertOctagon className="h-9 w-9 animate-bounce" />
            </div>

            <div className="space-y-2">
              <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-rose-100 text-rose-700 text-xs font-extrabold uppercase tracking-wider">
                <ShieldAlert className="h-4 w-4" />
                Security Warning: Test in Progress
              </div>
              <h3 className="text-xl sm:text-2xl font-black text-slate-900 tracking-tight">
                Exit Attempt Detected
              </h3>
              <p className="text-sm text-slate-600 leading-relaxed max-w-md mx-auto">
                {warningReason}
              </p>
            </div>

            <div className="p-4 rounded-2xl bg-rose-50 border border-rose-200 flex items-center justify-between">
              <div className="text-left">
                <span className="text-xs font-bold text-rose-600 uppercase tracking-wider block">
                  Violation Record
                </span>
                <span className="text-xs text-slate-500">
                  Logged during assessment window
                </span>
              </div>
              <div className="text-right">
                <span className="text-2xl font-black font-mono text-rose-700">
                  {exitAttemptCount}
                </span>
                <span className="text-[11px] font-bold text-rose-600 block">
                  {exitAttemptCount === 1 ? 'Attempt' : 'Attempts'}
                </span>
              </div>
            </div>

            <p className="text-xs text-slate-500 leading-normal">
              Closing the window, pressing Back, or leaving full screen is strictly monitored. Please remain on the assessment screen.
            </p>

            <button
              type="button"
              onClick={handleAcknowledgeWarning}
              className="w-full py-3.5 px-6 rounded-2xl bg-gradient-to-r from-rose-600 via-rose-500 to-purple-600 hover:from-rose-700 hover:to-purple-700 active:scale-[0.99] text-white font-bold text-sm sm:text-base shadow-xl shadow-rose-500/25 flex items-center justify-center gap-2 transition-all cursor-pointer"
            >
              <Maximize2 className="h-4 w-4" />
              <span>Return to Full Screen & Continue</span>
            </button>
          </div>
        </div>
      )}
    </div>
  );
}

