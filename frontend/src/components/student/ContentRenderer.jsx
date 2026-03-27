import { File } from 'lucide-react';
import YouTubeEmbed from '../ui/YouTubeEmbed';
import { getGoogleDriveEmbedUrl } from '../../lib/utils';

/**
 * Renders lesson content based on type (VIDEO / PDF / TEXT).
 * @param {{ lesson: { contentType: string, videoPath?: string, pdfPath?: string, textContent?: string, title: string } }} props
 */
export default function ContentRenderer({ lesson }) {
  if (lesson.contentType === 'VIDEO') {
    return (
      <div className="flex items-center justify-center h-full w-full bg-black">
        <YouTubeEmbed url={lesson.videoPath} title={lesson.title} className="w-full h-full" />
      </div>
    );
  }

  if (lesson.contentType === 'PDF') {
    const embedUrl = getGoogleDriveEmbedUrl(lesson.pdfPath);
    if (embedUrl) {
      return <iframe src={embedUrl} className="w-full h-full" title="PDF Viewer" allow="autoplay" />;
    }
    return (
      <div className="flex flex-col items-center justify-center h-full text-gray-300 gap-4">
        <File className="h-12 w-12" />
        <a
          href={lesson.pdfPath}
          target="_blank"
          rel="noopener noreferrer"
          className="px-4 py-2 bg-blue-600 text-white rounded-lg hover:bg-blue-700 text-sm"
        >
          Open in Google Drive
        </a>
      </div>
    );
  }

  if (lesson.contentType === 'TEXT') {
    return (
      <div className="h-full overflow-y-auto bg-gray-50 p-6 sm:p-10">
        <div className="bg-white shadow-sm border border-gray-200 rounded-xl max-w-4xl mx-auto p-8 min-h-[50vh]">
          <h1 className="text-2xl font-bold text-gray-900 mb-6 pb-4 border-b border-gray-100">
            {lesson.title}
          </h1>
          <div className="prose max-w-none text-gray-700 leading-relaxed whitespace-pre-wrap">
            {lesson.textContent}
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="flex items-center justify-center h-full text-gray-400">
      Unsupported content type
    </div>
  );
}
