/**
 * Evidence screenshot helpers (no components in this module — Fast Refresh
 * requires component files to export only components).
 *
 * Normalizes a single evidence value to a usable <img> src.
 * The webcam/screen capture pipeline stores raw base64 (canvas toDataURL
 * split, no MIME prefix); this re-adds it so the image renders. Values that
 * are already data URIs (or URLs) pass through untouched.
 */
export function toImageSrc(value) {
  if (!value) return null;
  if (value.startsWith('data:') || value.startsWith('http://') || value.startsWith('https://')) {
    return value;
  }
  return `data:image/jpeg;base64,${value}`;
}

export function parseScreenshotData(json) {
  if (!json) return null;
  try {
    const parsed = JSON.parse(json);
    if (typeof parsed === 'string') return { webcam: parsed };
    return parsed;
  } catch {
    return null;
  }
}
