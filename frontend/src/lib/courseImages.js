/**
 * Utility to get course thumbnail image URL.
 * Dedicated course graphics take precedence for featured courses like Backend Architecture,
 * otherwise prefers DB thumbnail or default fallback.
 */
export function getCourseThumbnail(courseOrThumbnail, courseTitle) {
  let thumbnail = null;
  let title = '';

  if (courseOrThumbnail && typeof courseOrThumbnail === 'object') {
    thumbnail = courseOrThumbnail.thumbnail;
    title = courseOrThumbnail.title || courseTitle || '';
  } else if (typeof courseOrThumbnail === 'string') {
    thumbnail = courseOrThumbnail;
    title = courseTitle || '';
  }

  const lowerTitle = title.toLowerCase();
  if (lowerTitle.includes('backend architecture') || lowerTitle.includes('backend')) {
    return '/courses/backend-architecture.svg';
  }

  if (thumbnail && thumbnail.trim() !== '') {
    return thumbnail;
  }

  return null;
}
