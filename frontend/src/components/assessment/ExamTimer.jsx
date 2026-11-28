import { useState, useEffect, useEffectEvent, useRef } from 'react';
import { Clock, AlertTriangle } from 'lucide-react';
import { cn } from '../../lib/utils';

/**
 * ExamTimer – countdown timer for the assessment.
 *
 * The countdown ticks from an ABSOLUTE deadline (`deadlineAt`, epoch ms) when the
 * server provides one. Deriving the display from `deadlineAt - Date.now()` means
 * a late status update, a re-render or a dropped WebSocket message can never
 * rewind or restart the clock: every tick recomputes the true remaining time.
 * When no deadline is available the timer falls back to a local window anchored
 * at mount time from `durationMinutes`, preserving the previous behaviour.
 *
 * @param {number}   durationMinutes – total exam time (fallback / progress base)
 * @param {number}   deadlineAt      – absolute server deadline in epoch milliseconds
 * @param {function} onTimeUp        – callback when time expires (fires once)
 * @param {function} onLowTime       – fires once when 5 minutes remain
 * @param {function} onCriticalTime  – fires once when 1 minute remains
 * @param {boolean}  showProgress    – render a thin progress bar of remaining time
 */
export default function ExamTimer({
  durationMinutes = 60,
  deadlineAt = null,
  onTimeUp,
  onLowTime,
  onCriticalTime,
  showProgress = true,
}) {
  const hasDeadline = Number.isFinite(deadlineAt) && deadlineAt > 0;

  // Anchor: the absolute deadline plus the total window used for the progress
  // bar. Created once, then replaced only when the server moves the deadline
  // (e.g. an instructor time extension). The clock is read in a lazy state
  // initialiser rather than during render so the component stays pure.
  const [anchor, setAnchor] = useState(() => {
    const fallbackTotal = Math.max(1, durationMinutes) * 60;
    const now = Date.now();
    const remaining = hasDeadline
      ? Math.max(0, Math.round((deadlineAt - now) / 1000))
      : fallbackTotal;
    return {
      deadline: hasDeadline ? deadlineAt : now + fallbackTotal * 1000,
      totalSeconds: Math.max(fallbackTotal, remaining, 1),
    };
  });

  const [secondsLeft, setSecondsLeft] = useState(() =>
    Math.max(0, Math.ceil((anchor.deadline - Date.now()) / 1000)),
  );

  const warningsFiredRef = useRef({ low: false, critical: false });
  const firedTimeUpRef = useRef(false);
  const appliedDeadlineRef = useRef(hasDeadline ? deadlineAt : null);
  const appliedDurationRef = useRef(durationMinutes);

  // Re-baseline when the authoritative deadline/duration changes after mount
  // (late-resolving session status, time extension, resume). The state update
  // lives in an effect event: effects must not call setState synchronously, but
  // may call an effect event that does.
  const rebaseline = useEffectEvent((nextDeadline, nextDuration) => {
    const fallbackTotal = Math.max(1, nextDuration) * 60;
    const now = Date.now();
    let nextAnchor;
    if (Number.isFinite(nextDeadline) && nextDeadline > 0) {
      const remaining = Math.max(0, Math.round((nextDeadline - now) / 1000));
      nextAnchor = {
        deadline: nextDeadline,
        totalSeconds: Math.max(fallbackTotal, remaining, 1),
      };
    } else {
      nextAnchor = {
        deadline: now + fallbackTotal * 1000,
        totalSeconds: fallbackTotal,
      };
    }
    setAnchor(nextAnchor);
    warningsFiredRef.current = { low: false, critical: false };
    firedTimeUpRef.current = false;
    setSecondsLeft(Math.max(0, Math.ceil((nextAnchor.deadline - now) / 1000)));
  });

  useEffect(() => {
    if (hasDeadline) {
      if (appliedDeadlineRef.current !== deadlineAt) {
        appliedDeadlineRef.current = deadlineAt;
        appliedDurationRef.current = durationMinutes;
        rebaseline(deadlineAt, durationMinutes);
      }
    } else if (appliedDeadlineRef.current !== null) {
      // The deadline disappeared (never expected, but recover gracefully).
      appliedDeadlineRef.current = null;
      appliedDurationRef.current = durationMinutes;
      rebaseline(null, durationMinutes);
    } else if (appliedDurationRef.current !== durationMinutes) {
      appliedDurationRef.current = durationMinutes;
      rebaseline(null, durationMinutes);
    }
  }, [deadlineAt, durationMinutes, hasDeadline]);

  // One interval for the whole life of the component; each tick recomputes from
  // the anchor so drift cannot accumulate and re-renders cannot restart it.
  const syncFromClock = useEffectEvent(() => {
    const deadline = anchor?.deadline;
    if (!deadline) return;
    setSecondsLeft(Math.max(0, Math.ceil((deadline - Date.now()) / 1000)));
  });
  useEffect(() => {
    syncFromClock();
    const timer = setInterval(syncFromClock, 1000);
    return () => clearInterval(timer);
  }, []);

  useEffect(() => {
    if (secondsLeft <= 0) {
      if (!firedTimeUpRef.current) {
        firedTimeUpRef.current = true;
        onTimeUp?.();
      }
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
  }, [secondsLeft, onTimeUp, onLowTime, onCriticalTime]);

  const total = Math.max(1, anchor?.totalSeconds || durationMinutes * 60);
  const hours = Math.floor(secondsLeft / 3600);
  const minutes = Math.floor((secondsLeft % 3600) / 60);
  const seconds = secondsLeft % 60;
  const pad = (n) => String(n).padStart(2, '0');

  const isLow = secondsLeft < 300; // less than 5 minutes
  const isCritical = secondsLeft < 60; // less than 1 minute
  const pct = Math.max(0, Math.min(100, (secondsLeft / total) * 100));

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
