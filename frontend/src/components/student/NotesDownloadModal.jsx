import { Download } from 'lucide-react';
import Modal from '../ui/Modal';
import { getGoogleDriveEmbedUrl } from '../../lib/utils';

/**
 * Modal to view/download notes (TEXT) or PDF content.
 * @param {{ isOpen: boolean, onClose: () => void, lesson: object }} props
 */
export default function NotesDownloadModal({ isOpen, onClose, lesson }) {
  if (!lesson) return null;

  return (
    <Modal isOpen={isOpen} onClose={onClose} title={lesson.title} size="2xl">
      {lesson.contentType === 'TEXT' && (
        <div className="bg-gray-50 p-6 rounded-lg whitespace-pre-wrap text-gray-800 leading-relaxed max-h-[60dvh] overflow-y-auto">
          {lesson.textContent}
        </div>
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
                    className="w-full rounded-lg border border-gray-200"
                    style={{ height: '60vh' }}
                    title="PDF Preview"
                    allow="autoplay"
                  />
                  <a
                    href={lesson.pdfPath}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex items-center px-4 py-2.5 bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 text-sm font-medium"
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
                className="inline-flex items-center px-4 py-2.5 bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 text-sm font-medium"
              >
                <Download className="h-4 w-4 mr-2" /> Open Link
              </a>
            );
          })()}
        </div>
      )}
    </Modal>
  );
}
