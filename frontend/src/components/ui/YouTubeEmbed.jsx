import { getYouTubeEmbedUrl } from './youtubeUtils';

export default function YouTubeEmbed({ url, title = 'Video', className = '' }) {
  const embedUrl = getYouTubeEmbedUrl(url);

  if (!embedUrl) {
    return (
      <div className={`flex items-center justify-center bg-gray-900 text-gray-400 aspect-video rounded-lg ${className}`}>
        No video available
      </div>
    );
  }

  const hasExplicitAspectOrHeight = className.includes('h-') || className.includes('aspect-');
  const baseClasses = `w-full border-0 max-w-full ${!hasExplicitAspectOrHeight ? 'aspect-video' : ''}`;

  return (
    <iframe
      src={embedUrl}
      title={title}
      loading="lazy"
      className={`${baseClasses} ${className}`.trim()}
      allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share; fullscreen"
      allowFullScreen
    />
  );
}
