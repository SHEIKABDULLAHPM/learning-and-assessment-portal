import { useRef, useState } from 'react';
import { Download, UploadCloud, Loader2 } from 'lucide-react';
import api from '../../lib/axios';
import toast from 'react-hot-toast';
import { downloadCSVTemplate } from '../../lib/utils';

/**
 * CSV template download + bulk upload toolbar for a course.
 * @param {string|number} courseId
 * @param {string|number} [levelId] - If provided, uploads are scoped to this level
 * @param {string} [levelTitle] - Display label for the selected level
 * @param {function} onUploadSuccess - called after a successful upload to refresh data
 */
export default function CSVUploadToolbar({ courseId, levelId, levelTitle, onUploadSuccess }) {
  const fileInputRef = useRef(null);
  const [isUploading, setIsUploading] = useState(false);

  const handleTemplateDownload = () => {
    downloadCSVTemplate(levelTitle);
  };

  const handleFileChange = async (event) => {
    const file = event.target.files[0];
    if (!file) return;
    setIsUploading(true);
    const formData = new FormData();
    formData.append('file', file);
    if (levelId) {
      formData.append('levelId', levelId);
    }
    try {
      await api.post(`/courses/${courseId}/bulk-upload`, formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      toast.success(levelTitle ? `Content uploaded to ${levelTitle}!` : 'Course content uploaded successfully!');
      onUploadSuccess();
    } catch (error) {
      const msg = error.response?.data || 'Failed to upload CSV. Please check the format.';
      toast.error(typeof msg === 'string' ? msg : 'Failed to upload CSV.');
    } finally {
      setIsUploading(false);
      event.target.value = null;
    }
  };

  return (
    <>
      <button
        onClick={handleTemplateDownload}
        className="inline-flex items-center px-4 py-2.5 border border-gray-300 text-gray-700 rounded-lg hover:bg-gray-50 font-medium text-sm"
      >
        <Download className="h-4 w-4 mr-2" /> CSV Template
      </button>
      <input type="file" accept=".csv" ref={fileInputRef} onChange={handleFileChange} className="hidden" />
      <button
        onClick={() => fileInputRef.current.click()}
        disabled={isUploading}
        className="inline-flex items-center px-4 py-2.5 bg-green-600 text-white rounded-lg hover:bg-green-700 disabled:opacity-50 font-medium text-sm shadow-sm"
      >
        {isUploading ? <Loader2 className="animate-spin h-4 w-4 mr-2" /> : <UploadCloud className="h-4 w-4 mr-2" />}
        {isUploading ? 'Uploading...' : 'Bulk Upload CSV'}
      </button>
    </>
  );
}
