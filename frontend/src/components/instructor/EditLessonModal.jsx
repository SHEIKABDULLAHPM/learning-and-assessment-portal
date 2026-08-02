import { useState } from 'react';
import Modal from '../ui/Modal';
import YouTubeEmbed from '../ui/YouTubeEmbed';
import api from '../../lib/axios';
import toast from 'react-hot-toast';

/**
 * Modal for editing a lesson's title and content.
 * @param {object} lesson - { lessonId, moduleId, title, contentType, videoPath, pdfPath, textContent }
 * @param {function} onClose
 * @param {function} onSuccess
 */
export default function EditLessonModal({ lesson, onClose, onSuccess }) {
  const [title, setTitle] = useState(lesson.title);
  const [videoUrl, setVideoUrl] = useState(lesson.videoPath || '');
  const [textContent, setTextContent] = useState(lesson.textContent || '');
  const [pdfUrl, setPdfUrl] = useState(lesson.pdfPath || '');
  const [saving, setSaving] = useState(false);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setSaving(true);
    const params = new URLSearchParams();
    params.append('title', title);
    params.append('type', lesson.contentType);
    if (lesson.contentType === 'VIDEO') params.append('videoUrl', videoUrl);
    else if (lesson.contentType === 'PDF') params.append('pdfUrl', pdfUrl);
    else if (lesson.contentType === 'TEXT') params.append('textContent', textContent);

    try {
      await api.put(`/modules/${lesson.moduleId}/lessons/${lesson.lessonId}`, params);
      toast.success('Lesson updated!');
      onSuccess();
      onClose();
    } catch {
      toast.error('Failed to update lesson');
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal isOpen onClose={onClose} title={`Edit Lesson: ${lesson.title}`} size="lg">
      <form onSubmit={handleSubmit} className="space-y-4">
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1">Lesson Title</label>
          <input value={title} onChange={(e) => setTitle(e.target.value)} className="w-full border border-gray-300 p-2.5 rounded-lg focus:ring-2 focus:ring-blue-500 outline-none" required />
        </div>

        {lesson.contentType === 'VIDEO' && (
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">YouTube Link</label>
            <input type="url" value={videoUrl} onChange={(e) => setVideoUrl(e.target.value)} className="w-full border border-gray-300 p-2.5 rounded-lg focus:ring-2 focus:ring-blue-500 outline-none" required />
            {videoUrl && (
              <div className="mt-3 rounded-lg overflow-hidden border border-gray-200">
                <YouTubeEmbed url={videoUrl} className="aspect-video" />
              </div>
            )}
          </div>
        )}

        {lesson.contentType === 'PDF' && (
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Google Drive Link</label>
            <input type="url" value={pdfUrl} onChange={(e) => setPdfUrl(e.target.value)} placeholder="https://drive.google.com/file/d/.../view?usp=sharing" className="w-full border border-gray-300 p-2.5 rounded-lg focus:ring-2 focus:ring-blue-500 outline-none" required />
            <p className="text-xs text-gray-400 mt-1.5">Paste a publicly shared Google Drive link.</p>
          </div>
        )}

        {lesson.contentType === 'TEXT' && (
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Note Content</label>
            <textarea value={textContent} onChange={(e) => setTextContent(e.target.value)} rows={8} className="w-full border border-gray-300 p-2.5 rounded-lg focus:ring-2 focus:ring-blue-500 outline-none resize-y" required />
          </div>
        )}

        <div className="flex justify-end gap-3 pt-2">
          <button type="button" onClick={onClose} className="px-4 py-2 text-gray-700 hover:bg-gray-100 rounded-lg">Cancel</button>
          <button type="submit" disabled={saving} className="px-4 py-2 bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 disabled:opacity-50">
            {saving ? 'Saving...' : 'Save Changes'}
          </button>
        </div>
      </form>
    </Modal>
  );
}
