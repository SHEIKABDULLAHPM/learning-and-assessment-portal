import { Download } from 'lucide-react';
import { getGoogleDriveEmbedUrl } from '../../lib/utils';
import Modal from '../ui/Modal';
import YouTubeEmbed from '../ui/YouTubeEmbed';

/**
 * Modal for previewing a lesson (video / PDF / text).
 * @param {object|null} lesson - lesson object, null hides modal
 * @param {function} onClose
 */
export default function LessonPreviewModal({ lesson, onClose }) {
  if (!lesson) return null;

  return (
    <Modal isOpen={!!lesson} onClose={onClose} title={`Preview: ${lesson.title}`} size="2xl">
      {lesson.contentType === 'VIDEO' && (
        <YouTubeEmbed url={lesson.videoPath} title={lesson.title} className="aspect-video rounded-lg" />
      )}
      {lesson.contentType === 'PDF' && (
        <div className="space-y-4">
          {(() => {
            const embedUrl = getGoogleDriveEmbedUrl(lesson.pdfPath);
            if (embedUrl) {
              return (
                <>
                  <iframe
                    src={embedUrl}
                    className="w-full rounded-lg border border-gray-200 h-[45vh] sm:h-[60vh] max-h-[520px]"
                    title="PDF Preview"
                    allow="autoplay"
                  />
                  <a
                    href={lesson.pdfPath}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex items-center px-4 py-2 text-sm text-indigo-600 hover:text-blue-800 font-medium"
                  >
                    <Download className="h-4 w-4 mr-2" /> Open in Google Drive
                  </a>
                </>
              );
            }
            return (
              <a
                href={lesson.pdfPath}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center px-4 py-2 bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 text-sm"
              >
                <Download className="h-4 w-4 mr-2" /> Open Link
              </a>
            );
          })()}
        </div>
      )}
      {(lesson.contentType === 'SLIDE' || lesson.contentType === 'SLIDES') && (
        <div className="space-y-4">
          {(() => {
            const slideUrl = lesson.pdfPath || lesson.videoPath;
            const embedUrl = slideUrl ? getGoogleDriveEmbedUrl(slideUrl) : null;
            if (embedUrl) {
              return (
                <>
                  <iframe
                    src={embedUrl}
                    className="w-full rounded-lg border border-gray-200 h-[45vh] sm:h-[60vh] max-h-[520px]"
                    title="Slide Preview"
                    allow="autoplay"
                  />
                  <a
                    href={slideUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex items-center px-4 py-2 text-sm text-amber-600 hover:text-amber-800 font-medium"
                  >
                    <Download className="h-4 w-4 mr-2" /> Open in Google Drive
                  </a>
                </>
              );
            }
            return (
              <a
                href={slideUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center px-4 py-2 bg-amber-600 text-white rounded-lg hover:bg-amber-700 text-sm"
              >
                <Download className="h-4 w-4 mr-2" /> Open Link
              </a>
            );
          })()}
        </div>
      )}
      {lesson.contentType === 'TEXT' && (
        <div className="bg-gray-50 p-6 rounded-lg whitespace-pre-wrap text-gray-800 leading-relaxed max-h-[60dvh] overflow-y-auto">
          {lesson.textContent}
        </div>
      )}
    </Modal>
  );
}
