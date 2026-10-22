import { CheckCircle2, History, Clock } from 'lucide-react';
import { cn } from '../../lib/utils';

export default function BookedSlotSidePanel({
  assessmentData,
  course,
  isSlotTimeReached,
  onOpenFullScreen,
}) {
  if (!assessmentData) return null;

  const isCooldown = Boolean(assessmentData?.isBookingCooldownActive);

  // 1. Course Details Title
  const courseDetailsText =
    course?.title ||
    assessmentData?.title ||
    'Data Structures and Algorithms';

  // 2. Assessment Date (YYYY-MM-DD)
  let assessmentDateText = '—';
  const startDt = isCooldown
    ? (assessmentData?.pastBookingStartDateTime || assessmentData?.bookingStartDateTime || assessmentData?.scheduledAt)
    : (assessmentData?.bookingStartDateTime || assessmentData?.scheduledAt);

  if (startDt) {
    assessmentDateText = String(startDt).split('T')[0];
  }

  // 3. Assessment Timing (HH:mm:ss TO HH:mm:ss)
  let assessmentTimingsText = '—';
  const endDt = isCooldown
    ? (assessmentData?.pastBookingEndDateTime || assessmentData?.bookingEndDateTime)
    : assessmentData?.bookingEndDateTime;

  if (startDt && endDt) {
    const rawStart = String(startDt).includes('T') ? String(startDt).split('T')[1].substring(0, 8) : String(startDt);
    const rawEnd = String(endDt).includes('T') ? String(endDt).split('T')[1].substring(0, 8) : String(endDt);
    const fullStart = rawStart.length === 5 ? `${rawStart}:00` : rawStart;
    const fullEnd = rawEnd.length === 5 ? `${rawEnd}:00` : rawEnd;
    assessmentTimingsText = `${fullStart} TO ${fullEnd}`;
  } else if (startDt) {
    const rawStart = String(startDt).includes('T') ? String(startDt).split('T')[1].substring(0, 8) : String(startDt);
    const fullStart = rawStart.length === 5 ? `${rawStart}:00` : rawStart;
    assessmentTimingsText = fullStart;
  }

  // 4. Assessment Venue
  const assessmentVenueText = isCooldown
    ? (assessmentData?.pastVenueName || assessmentData?.bookingVenueName || assessmentData?.venueName || 'Vedhanayagam Auditorium')
    : (assessmentData?.bookingVenueName || assessmentData?.venueName || 'Vedhanayagam Auditorium');

  return (
    <aside
      className="w-full sm:w-[320px] md:w-[360px] lg:w-[390px] xl:w-[410px] bg-white border-l border-gray-200/90 h-full flex flex-col shrink-0 z-20 shadow-lg sm:shadow-none animate-fadeIn transition-all duration-300 overflow-hidden"
      aria-label="Booked Assessment Slot Details"
    >
      {/* Header bar */}
      <div className="flex items-center justify-between px-6 py-4 border-b border-gray-100 bg-gradient-to-r from-slate-50/80 to-indigo-50/30 shrink-0">
        <div className="flex items-center gap-2.5 min-w-0">
          <div className={cn(
            "h-7 w-7 rounded-lg flex items-center justify-center shrink-0",
            isCooldown ? "bg-amber-100 text-amber-600" : "bg-emerald-100 text-emerald-600"
          )}>
            {isCooldown ? <History className="h-4 w-4" /> : <CheckCircle2 className="h-4 w-4" />}
          </div>
          <div>
            <h3 className="text-xs font-bold text-slate-900 tracking-tight">
              {isCooldown ? 'Previous Slot Details' : 'Slot Booking Confirmed'}
            </h3>
            <p className="text-[10px] text-slate-500">
              {isCooldown
                ? (assessmentData?.noticeSubtitle || 'Displayed for 1 day after attempt')
                : 'Your scheduled assessment'}
            </p>
          </div>
        </div>
      </div>

      {/* Main Content Area — Slot Details */}
      <div className="flex-1 overflow-y-auto px-6 sm:px-8 py-6 sm:py-8 space-y-6 sm:space-y-7">
        {isCooldown && (
          <div className="p-3 rounded-xl bg-amber-50/90 border border-amber-200/90 flex items-start gap-2.5">
            <Clock className="h-4 w-4 text-amber-600 shrink-0 mt-0.5" />
            <div>
              <p className="text-xs font-bold text-amber-900">
                {assessmentData?.noticeTitle || '1-Day Notice Period'}
              </p>
              <p className="text-[11px] text-amber-700 mt-0.5 leading-relaxed">
                {assessmentData?.noticeMessage ||
                  'Past slot details are shown for 24 hours. After 1 day, this panel will be cleared and the Slot Booking option will be re-enabled.'}
              </p>
            </div>
          </div>
        )}

        {!isCooldown && isSlotTimeReached && (
          <div className="p-3 rounded-xl bg-gradient-to-r from-emerald-50 to-indigo-50/50 border border-emerald-200 flex items-center justify-between gap-2 shadow-xs">
            <div className="flex items-center gap-2">
              <span className="h-2 w-2 rounded-full bg-emerald-500 animate-pulse" />
              <span className="text-xs font-bold text-emerald-900">Slot Time Reached</span>
            </div>
            {onOpenFullScreen && (
              <button
                type="button"
                onClick={onOpenFullScreen}
                className="text-[11px] font-bold text-indigo-600 hover:text-indigo-800 underline cursor-pointer"
              >
                View Fullscreen
              </button>
            )}
          </div>
        )}
        
        {/* 1. Course Details */}
        <div>
          <h4 className="text-[15px] font-semibold text-[#4F5D75] tracking-tight">
            Course Details
          </h4>
          <p className="text-base font-normal text-[#111827] mt-1 leading-snug">
            {courseDetailsText}
          </p>
        </div>

        {/* 2. Assessment Date */}
        <div>
          <h4 className="text-[15px] font-semibold text-[#4F5D75] tracking-tight">
            Assessment Date
          </h4>
          <p className="text-base font-normal text-[#111827] mt-1 tracking-wide">
            {assessmentDateText}
          </p>
        </div>

        {/* 3. Assessment Timing */}
        <div>
          <h4 className="text-[15px] font-semibold text-[#4F5D75] tracking-tight">
            Assessment Timing
          </h4>
          <p className="text-base font-normal text-[#111827] mt-1 tracking-wide">
            {assessmentTimingsText}
          </p>
        </div>

        {/* 4. Assessment Venue */}
        <div>
          <h4 className="text-[15px] font-semibold text-[#4F5D75] tracking-tight">
            Assessment Venue
          </h4>
          <p className="text-base font-normal text-[#111827] mt-1">
            {assessmentVenueText}
          </p>
        </div>

      </div>
    </aside>
  );
}

