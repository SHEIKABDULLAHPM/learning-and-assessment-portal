import { File, FileText } from 'lucide-react';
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
      return <iframe src={embedUrl} className="w-full h-full bg-white" title="PDF Viewer" allow="autoplay" />;
    }
    return (
      <div className="flex flex-col items-center justify-center h-full text-slate-300 gap-4">
        <div className="h-16 w-16 rounded-2xl bg-slate-800 flex items-center justify-center">
          <File className="h-8 w-8 text-slate-500" />
        </div>
        <p className="text-sm text-slate-400">This document is hosted externally.</p>
        <a
          href={lesson.pdfPath}
          target="_blank"
          rel="noopener noreferrer"
          className="inline-flex items-center px-5 py-2.5 bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 text-sm font-medium shadow-md shadow-indigo-600/20 transition-colors"
        >
          Open in Google Drive
        </a>
      </div>
    );
  }

  if (lesson.contentType === 'TEXT') {
    return (
      <div className="h-full overflow-y-auto bg-slate-50 p-6 sm:p-10">
        <div className="bg-white shadow-sm border border-gray-200 rounded-2xl max-w-4xl mx-auto p-8 sm:p-10 min-h-[60vh] animate-fadeIn">
          <div className="flex items-center gap-3 mb-6 pb-5 border-b border-gray-100">
            <div className="h-10 w-10 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0">
              <FileText className="h-5 w-5 text-indigo-600" />
            </div>
            <div>
              <h1 className="text-2xl font-bold text-gray-900 leading-tight">{lesson.title}</h1>
              <p className="text-sm text-gray-400 mt-0.5">Lesson Notes</p>
            </div>
          </div>
          <div className="prose max-w-none text-gray-700 leading-relaxed whitespace-pre-wrap text-[15px]">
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
