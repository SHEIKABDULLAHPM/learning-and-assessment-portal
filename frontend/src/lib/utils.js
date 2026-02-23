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
export function getCompletedLessonsKey(courseId) {
  const userId = localStorage.getItem('userId');
  return `completedLessons-${userId}-${courseId}`;
}

/** Format seconds as m:ss */
export function formatTime(secs) {
  const m = Math.floor(secs / 60);
  const s = secs % 60;
  return `${m}:${s.toString().padStart(2, '0')}`;
}