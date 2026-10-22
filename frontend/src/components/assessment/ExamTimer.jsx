import { useState, useEffect, useEffectEvent, useRef } from 'react';
import { Clock, AlertTriangle } from 'lucide-react';
import { cn } from '../../lib/utils';

/**
 * ExamTimer – countdown timer for the assessment.
 * @param {number}   durationMinutes – total exam time
 * @param {function} onTimeUp        – callback when time expires
 * @param {function} onLowTime       – fires once when 5 minutes remain
 * @param {function} onCriticalTime  – fires once when 1 minute remains
 * @param {boolean}  showProgress    – render a thin progress bar of remaining time
 */
export default function ExamTimer({
  durationMinutes = 60,
  onTimeUp,
  onLowTime,
  onCriticalTime,
  showProgress = true,
}) {
  const [secondsLeft, setSecondsLeft] = useState(durationMinutes * 60);
  const warningsFiredRef = useRef({ low: false, critical: false });
  const appliedDurationRef = useRef(durationMinutes);

  // Re-sync the countdown when the authoritative duration arrives after mount
  // (e.g. the server-capped remaining time resolves from the session status),
  // so a refresh or late-resolving value cannot silently restart the timer.
  // The state update lives in an effect event: effects must not call setState
  // synchronously, but may call an effect event that does.
  const resyncCountdown = useEffectEvent((nextDuration) => {
    appliedDurationRef.current = nextDuration;
    warningsFiredRef.current = { low: false, critical: false };
    setSecondsLeft(nextDuration * 60);
  });
  useEffect(() => {
    if (appliedDurationRef.current !== durationMinutes) {
      resyncCountdown(durationMinutes);
    }
  }, [durationMinutes]);

  useEffect(() => {
    if (secondsLeft <= 0) {
      onTimeUp?.();
      return;
    }
    if (secondsLeft <= 300 && !warningsFiredRef.current.low) {
      warningsFiredRef.current.low = true;
      onLowTime?.();
    }
    if (secondsLeft <= 60 && !warningsFiredRef.current.critical) {
      warningsFiredRef.current.critical = true;
      onCriticalTime?.();
    }
    const timer = setInterval(() => setSecondsLeft((s) => s - 1), 1000);
    return () => clearInterval(timer);
  }, [secondsLeft, onTimeUp, onLowTime, onCriticalTime]);

  const total = durationMinutes * 60;
  const hours = Math.floor(secondsLeft / 3600);
  const minutes = Math.floor((secondsLeft % 3600) / 60);
  const seconds = secondsLeft % 60;
  const pad = (n) => String(n).padStart(2, '0');

  const isLow = secondsLeft < 300; // less than 5 minutes
  const isCritical = secondsLeft < 60; // less than 1 minute
  const pct = total > 0 ? Math.max(0, (secondsLeft / total) * 100) : 0;

  return (
    <div className="flex flex-col items-end gap-1">
      <div
        className={cn(
          'flex items-center gap-2 px-3 py-1.5 rounded-lg font-mono text-sm font-bold border transition-colors',
          isCritical
            ? 'bg-red-50 border-red-200 text-red-600 animate-pulse'
            : isLow
              ? 'bg-amber-50 border-amber-200 text-amber-600'
              : 'bg-white border-gray-200 text-gray-700',
        )}
      >
        {isCritical ? (
          <AlertTriangle className="h-4 w-4" />
        ) : (
          <Clock className="h-4 w-4 text-gray-400" />
        )}
        <span>
          {hours > 0 ? `${pad(hours)}:` : ''}
          {pad(minutes)}:{pad(seconds)}
        </span>
      </div>
      {showProgress && (
        <div className="w-28 h-1 bg-gray-200 rounded-full overflow-hidden">
          <div
            className={cn(
              'h-full rounded-full transition-all duration-1000',
              isCritical ? 'bg-red-500' : isLow ? 'bg-amber-500' : 'bg-indigo-500',
            )}
            style={{ width: `${pct}%` }}
          />
        </div>
      )}
    </div>
  );
}
