import { useState } from 'react';
import Modal from '../ui/Modal';
import YouTubeEmbed from '../ui/YouTubeEmbed';
import api from '../../lib/axios';
import toast from 'react-hot-toast';

/**
 * Modal for adding a lesson (VIDEO / PDF / TEXT) to a module.
 * @param {number} moduleId
 * @param {'VIDEO'|'PDF'|'TEXT'} type
 * @param {function} onClose
 * @param {function} onSuccess - called after successful save to invalidate queries
 */
export default function AddLessonModal({ moduleId, type, onClose, onSuccess }) {
  const [title, setTitle] = useState('');
  const [videoUrl, setVideoUrl] = useState('');
  const [pdfUrl, setPdfUrl] = useState('');
  const [textContent, setTextContent] = useState('');
  const [uploading, setUploading] = useState(false);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setUploading(true);
    const params = new URLSearchParams();
    params.append('title', title);
    params.append('type', type);
    if (type === 'VIDEO') params.append('videoUrl', videoUrl);
    else if (type === 'PDF') params.append('pdfUrl', pdfUrl);
    else params.append('textContent', textContent);

    try {
      await api.post(`/modules/${moduleId}/lessons`, params);
      toast.success('Lesson added successfully!');
      onSuccess();
      onClose();
    } catch {
      toast.error('Failed to add lesson');
    } finally {
      setUploading(false);
    }
  };

  const typeLabels = { VIDEO: 'Video', PDF: 'PDF', TEXT: 'Note' };

  return (
    <Modal isOpen onClose={onClose} title={`Add ${typeLabels[type]} Lesson`} size="lg">
      <form onSubmit={handleSubmit} className="space-y-4">
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1">Lesson Title</label>
          <input
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            className="w-full border border-gray-300 p-2.5 rounded-lg focus:ring-2 focus:ring-blue-500 outline-none"
            required
          />
        </div>

        {type === 'VIDEO' && (
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">YouTube Link</label>
            <input
              type="url"
              value={videoUrl}
              onChange={(e) => setVideoUrl(e.target.value)}
              placeholder="https://www.youtube.com/watch?v=..."
              className="w-full border border-gray-300 p-2.5 rounded-lg focus:ring-2 focus:ring-blue-500 outline-none"
              required
            />
            {videoUrl && (
              <div className="mt-3 rounded-lg overflow-hidden border border-gray-200">
                <YouTubeEmbed url={videoUrl} className="aspect-video" />
              </div>
            )}
          </div>
        )}

        {type === 'PDF' && (
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Google Drive Link</label>
            <input
              type="url"
              value={pdfUrl}
              onChange={(e) => setPdfUrl(e.target.value)}
              placeholder="https://drive.google.com/file/d/.../view?usp=sharing"
              className="w-full border border-gray-300 p-2.5 rounded-lg focus:ring-2 focus:ring-blue-500 outline-none"
              required
            />
            <p className="text-xs text-gray-400 mt-1.5">
              Paste a publicly shared Google Drive link. Make sure the file is set to &ldquo;Anyone with the link can view&rdquo;.
            </p>
          </div>
        )}

        {type === 'TEXT' && (
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Note Content</label>
            <textarea
              value={textContent}
              onChange={(e) => setTextContent(e.target.value)}
              rows={8}
              className="w-full border border-gray-300 p-2.5 rounded-lg focus:ring-2 focus:ring-blue-500 outline-none resize-y"
              required
            />
          </div>
        )}

        <div className="flex justify-end gap-3 pt-2">
          <button type="button" onClick={onClose} className="px-4 py-2 text-gray-700 hover:bg-gray-100 rounded-lg">
            Cancel
          </button>
          <button type="submit" disabled={uploading} className="px-4 py-2 bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 disabled:opacity-50">
            {uploading ? 'Saving...' : 'Add Lesson'}
          </button>
        </div>
      </form>
    </Modal>
  );
}
