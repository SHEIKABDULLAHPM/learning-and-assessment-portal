<<<<<<< Updated upstream
import { useState, useEffect } from 'react';
import { Clock, AlertTriangle } from 'lucide-react';

/**
 * ExamTimer – countdown timer for the assessment.
 * @param {number}   durationMinutes – total exam time
 * @param {function} onTimeUp        – callback when time expires
 */
export default function ExamTimer({ durationMinutes = 60, onTimeUp }) {
  const [secondsLeft, setSecondsLeft] = useState(durationMinutes * 60);

  useEffect(() => {
    if (secondsLeft <= 0) {
      onTimeUp?.();
      return;
    }
    const timer = setInterval(() => setSecondsLeft((s) => s - 1), 1000);
    return () => clearInterval(timer);
  }, [secondsLeft, onTimeUp]);

  const hours = Math.floor(secondsLeft / 3600);
  const minutes = Math.floor((secondsLeft % 3600) / 60);
  const seconds = secondsLeft % 60;
  const pad = (n) => String(n).padStart(2, '0');

  const isLow = secondsLeft < 300; // less than 5 minutes
  const isCritical = secondsLeft < 60; // less than 1 minute

  return (
    <div
      className={`flex items-center gap-2 px-3 py-1.5 rounded-lg font-mono text-sm font-bold transition-colors ${
        isCritical
          ? 'bg-red-500/20 text-red-400 animate-pulse'
          : isLow
          ? 'bg-yellow-500/20 text-yellow-400'
          : 'bg-gray-700/50 text-gray-300'
      }`}
    >
      {isCritical ? (
        <AlertTriangle className="h-4 w-4" />
      ) : (
        <Clock className="h-4 w-4" />
      )}
      <span>
        {hours > 0 ? `${pad(hours)}:` : ''}
        {pad(minutes)}:{pad(seconds)}
      </span>
    </div>
  );
}
=======
import { useState, useEffect } from 'react';
import { Clock, AlertTriangle } from 'lucide-react';

/**
 * ExamTimer – countdown timer for the assessment.
 * @param {number}   durationMinutes – total exam time
 * @param {function} onTimeUp        – callback when time expires
 */
export default function ExamTimer({ durationMinutes = 60, onTimeUp }) {
  const [secondsLeft, setSecondsLeft] = useState(durationMinutes * 60);

  useEffect(() => {
    if (secondsLeft <= 0) {
      onTimeUp?.();
      return;
    }
    const timer = setInterval(() => setSecondsLeft((s) => s - 1), 1000);
    return () => clearInterval(timer);
  }, [secondsLeft, onTimeUp]);

  const hours = Math.floor(secondsLeft / 3600);
  const minutes = Math.floor((secondsLeft % 3600) / 60);
  const seconds = secondsLeft % 60;
  const pad = (n) => String(n).padStart(2, '0');

  const isLow = secondsLeft < 300; // less than 5 minutes
  const isCritical = secondsLeft < 60; // less than 1 minute

  return (
    <div
      className={`flex items-center gap-2 px-3 py-1.5 rounded-lg font-mono text-sm font-bold transition-colors ${
        isCritical
          ? 'bg-red-500/20 text-red-400 animate-pulse'
          : isLow
          ? 'bg-yellow-500/20 text-yellow-400'
          : 'bg-gray-700/50 text-gray-300'
      }`}
    >
      {isCritical ? (
        <AlertTriangle className="h-4 w-4" />
      ) : (
        <Clock className="h-4 w-4" />
      )}
      <span>
        {hours > 0 ? `${pad(hours)}:` : ''}
        {pad(minutes)}:{pad(seconds)}
      </span>
    </div>
  );
}
>>>>>>> Stashed changes
