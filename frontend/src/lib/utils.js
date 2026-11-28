import { clsx } from 'clsx';
import { twMerge } from 'tailwind-merge';

export function cn(...inputs) {
  return twMerge(clsx(inputs));
}

/** Convert a Google Drive share URL to an embeddable preview URL */
export function getGoogleDriveEmbedUrl(url) {
  if (!url) return null;
  const match =
    url.match(/\/file\/d\/([a-zA-Z0-9_-]+)/) ||
    url.match(/[?&]id=([a-zA-Z0-9_-]+)/);
  if (match) return `https://drive.google.com/file/d/${match[1]}/preview`;
  return null;
}

/** localStorage key for completed lessons scoped by user + course */
export function getCompletedLessonsKey(courseId, userId) {
  return `completedLessons-${userId}-${courseId}`;
}

/** Format seconds as m:ss */
export function formatTime(secs) {
  const m = Math.floor(secs / 60);
  const s = secs % 60;
  return `${m}:${s.toString().padStart(2, '0')}`;
}

/** ─── IST (Indian Standard Time) Date Formatting ──────────────────
 * All dates in this application are stored and served in IST (Asia/Kolkata).
 * These helpers ensure consistent display regardless of the browser's local
 * timezone.
 */
const IST_TIMEZONE = 'Asia/Kolkata';
const IST_OFFSET = '+05:30';

/** Parse a date string that may be a LocalDateTime (no timezone) or ISO with tz.
 * Backend LocalDateTime values are IST wall-clock time. If the string has no
 * timezone indicator, we assume IST so that the resulting Date represents the
 * correct instant.
 * @param {string|Date} dateStr
 * @returns {Date}
 */
export function parseISTDate(dateStr) {
  if (dateStr instanceof Date) return dateStr;
  if (!dateStr) return new Date(NaN);
  // Already has timezone info (Z, +XX:XX)
  if (/[Zz]$/.test(dateStr) || /\+[\d:]+$/.test(dateStr) || /[-+][\d]{4}$/.test(dateStr)) {
    return new Date(dateStr);
  }
  // LocalDateTime without timezone — treat as IST (Asia/Kolkata = UTC+05:30)
  return new Date(dateStr + IST_OFFSET);
}

/** Format a date/time string to IST with date + time.
 * @param {string|Date} dateStr - ISO date string or Date object
 * @param {object} [opts] - Additional Intl.DateTimeFormat options
 * @returns {string} Formatted date-time string in IST
 */
export function formatISTDateTime(dateStr, opts = {}) {
  if (!dateStr) return '—';
  const d = parseISTDate(dateStr);
  if (isNaN(d.getTime())) return '—';

  const use12Hour = opts.hour12 !== false;
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: IST_TIMEZONE,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: use12Hour ? 'numeric' : '2-digit',
    minute: '2-digit',
    hour12: use12Hour,
    ...opts,
  }).formatToParts(d);

  const get = (type) => parts.find((p) => p.type === type)?.value || '';
  const dd = get('day');
  const mm = get('month');
  const yyyy = get('year');
  const hh = get('hour');
  const min = get('minute');
  // en-GB renders the day period as "am"/"pm"; the product copy uses capitals.
  const period = (get('dayPeriod') || '').toUpperCase();
  const clock = use12Hour ? `${hh}:${min} ${period}`.trim() : `${hh}:${min}`;

  if (opts.dateOnly) return `${dd}/${mm}/${yyyy}`;
  if (opts.timeOnly) return clock;
  return `${dd}/${mm}/${yyyy} ${clock}`;
}

/** Format a date string to IST with date only.
 * @param {string|Date} dateStr
 * @param {object} [opts]
 * @returns {string} Formatted date string in IST
 */
export function formatISTDate(dateStr, opts = {}) {
  if (!dateStr) return '—';
  const d = parseISTDate(dateStr);
  if (isNaN(d.getTime())) return '—';
  return d.toLocaleDateString('en-US', {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    timeZone: IST_TIMEZONE,
    ...opts,
  });
}

/** Format a date string to IST with full weekday + date.
 * @param {string|Date} dateStr
 * @returns {string} e.g. "Mon, Aug 28, 2026"
 */
export function formatISTDateFull(dateStr) {
  return formatISTDate(dateStr, { weekday: 'short' });
}

/** Format a time string (HH:mm) as IST wall-clock time.
 * @param {string} timeStr - "HH:mm" in IST
 * @returns {string} e.g. "09:00 AM"
 */
export function formatISTTime(timeStr) {
  if (!timeStr) return '—';
  const [h, m] = timeStr.split(':').map(Number);
  if (isNaN(h) || isNaN(m)) return timeStr;
  // IST is UTC+05:30
  const d = new Date(Date.UTC(2000, 0, 1, h - 5, m - 30));
  return d.toLocaleTimeString('en-US', {
    hour: '2-digit',
    minute: '2-digit',
    timeZone: IST_TIMEZONE,
  });
}

/** Format an IST wall-clock time ("HH:mm", "HH:mm:ss" or a full ISO string) as a
 * 12-hour AM/PM label. Booking windows are always shown this way — the product
 * never renders a slot as "14:30".
 * @param {string} value - e.g. "14:30", "14:30:00" or "2026-10-06T14:30:00"
 * @returns {string} e.g. "2:30 PM"
 */
export function formatISTTime12(value) {
  if (!value) return '—';
  const str = String(value).trim();
  const ampmMatch = str.match(/(AM|PM)/i);
  const match = str.match(/(\d{1,2}):(\d{2})/);
  if (!match) return str;
  const totalHours = Number(match[1]);
  if (isNaN(totalHours)) return str;
  const minutes = match[2];
  if (ampmMatch) {
    const period = ampmMatch[1].toUpperCase();
    const hours = totalHours % 12 || 12;
    return `${hours}:${minutes} ${period}`;
  }
  const period = totalHours >= 12 ? 'PM' : 'AM';
  const hours = totalHours % 12 || 12;
  return `${hours}:${minutes} ${period}`;
}

/** Format a booking window from two IST wall-clock values as "9:00 AM – 10:00 AM".
 * @param {string} start - "HH:mm[:ss]" (or an ISO string)
 * @param {string} [end]
 * @returns {string}
 */
export function formatISTTimeRange(start, end) {
  if (!start) return '—';
  const from = formatISTTime12(start);
  return end ? `${from} – ${formatISTTime12(end)}` : from;
}

/** Format a timestamp to IST short time (e.g. "2:30 PM").
 * @param {string|Date} dateStr
 * @returns {string}
 */
export function formatISTTimeShort(dateStr) {
  if (!dateStr) return '—';
  const d = parseISTDate(dateStr);
  if (isNaN(d.getTime())) return '—';
  return d.toLocaleTimeString('en-US', {
    hour: '2-digit',
    minute: '2-digit',
    timeZone: IST_TIMEZONE,
  });
}

/** Format a date for datetime-local input value in IST.
 * @param {string|Date} dateStr
 * @returns {string} "YYYY-MM-DDTHH:MM" in IST
 */
export function toISTInputValue(dateStr) {
  if (!dateStr) return '';
  const d = parseISTDate(dateStr);
  if (isNaN(d.getTime())) return '';
  return d.toLocaleString('sv-SE', { timeZone: IST_TIMEZONE }).slice(0, 16);
}

/** Generate and download a sample CSV template for bulk course upload.
 * @param {string} [levelTitle] - Optional level title to show in the filename */
export function downloadCSVTemplate(levelTitle) {
  const headers = 'ModuleTitle,LessonTitle,LessonType,LessonContent';
  const sampleRows = [
    'Introduction to Java,What is Java?,VIDEO,https://www.youtube.com/watch?v=example1',
    'Introduction to Java,Java History,TEXT,Java was developed by Sun Microsystems in 1995.',
    'Introduction to Java,Java Setup Guide,PDF,https://drive.google.com/file/d/xxx/view?usp=sharing',
    'Data Types & Variables,Primitive Types,VIDEO,https://www.youtube.com/watch?v=example2',
    'Data Types & Variables,Type Casting Notes,TEXT,Implicit and explicit type casting in Java.',
  ];
  const csvContent = [headers, ...sampleRows].join('\n');
  const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  const suffix = levelTitle ? `_${levelTitle.replace(/[^a-zA-Z0-9]/g, '_')}` : '';
  link.download = `course_content_template${suffix}.csv`;
  link.click();
  URL.revokeObjectURL(url);
}

/** Fullscreen helpers for secure quiz / assessment environment */
export async function enterFullscreen() {
  try {
    const el = document.documentElement;
    if (el.requestFullscreen) {
      await el.requestFullscreen();
    } else if (el.webkitRequestFullscreen) {
      await el.webkitRequestFullscreen();
    } else if (el.mozRequestFullScreen) {
      await el.mozRequestFullScreen();
    } else if (el.msRequestFullscreen) {
      await el.msRequestFullscreen();
    }
  } catch (err) {
    console.warn('Fullscreen request failed or was not allowed:', err);
  }
}

export async function exitFullscreen() {
  try {
    if (document.fullscreenElement || document.webkitFullscreenElement) {
      if (document.exitFullscreen) {
        await document.exitFullscreen();
      } else if (document.webkitExitFullscreen) {
        await document.webkitExitFullscreen();
      } else if (document.mozCancelFullScreen) {
        await document.mozCancelFullScreen();
      } else if (document.msExitFullscreen) {
        await document.msExitFullscreen();
      }
    }
  } catch (err) {
    console.warn('Exit fullscreen failed:', err);
  }
}

export function isFullscreenActive() {
  return !!(document.fullscreenElement || document.webkitFullscreenElement);
}