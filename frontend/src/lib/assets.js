export function assetUrl(url) {
  if (!url) return url;
  if (url.startsWith('/uploads/')) return `/assessment${url}`;
  return url;
}