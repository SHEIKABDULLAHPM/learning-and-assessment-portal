<<<<<<< Updated upstream
import { getYouTubeEmbedUrl } from './youtubeUtils';

export default function YouTubeEmbed({ url, title = 'Video', className = '' }) {
  const embedUrl = getYouTubeEmbedUrl(url);

  if (!embedUrl) {
    return (
      <div className={`flex items-center justify-center bg-gray-900 text-gray-400 ${className}`}>
        No video available
      </div>
    );
  }

  return (
    <iframe
      src={embedUrl}
      title={title}
      className={`w-full border-0 ${className}`}
      allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
      allowFullScreen
    />
  );
}
=======
import { getYouTubeEmbedUrl } from './youtubeUtils';

export default function YouTubeEmbed({ url, title = 'Video', className = '' }) {
  const embedUrl = getYouTubeEmbedUrl(url);

  if (!embedUrl) {
    return (
      <div className={`flex items-center justify-center bg-gray-900 text-gray-400 ${className}`}>
        No video available
      </div>
    );
  }

  return (
    <iframe
      src={embedUrl}
      title={title}
      className={`w-full border-0 ${className}`}
      allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
      allowFullScreen
    />
  );
}
>>>>>>> Stashed changes
