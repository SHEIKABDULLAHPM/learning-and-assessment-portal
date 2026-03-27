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

/** Generate and download a sample CSV template for bulk course upload */
export function downloadCSVTemplate() {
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
  link.download = 'course_content_template.csv';
  link.click();
  URL.revokeObjectURL(url);
}