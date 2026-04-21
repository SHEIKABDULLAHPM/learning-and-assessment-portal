import { useRef, useState } from 'react';
import { Download, UploadCloud, Loader2 } from 'lucide-react';
import {
  uploadPracticeProblemsCsv,
  downloadPracticeQuestionTemplate,
  PRACTICE_QUESTION_SAMPLE_PREVIEW,
} from '../../features/coding/practice';
import Modal from '../ui/Modal';
import toast from 'react-hot-toast';

export default function PracticeCSVUpload({ onUploadSuccess }) {
  const fileInputRef = useRef(null);
  const [isUploading, setIsUploading] = useState(false);
  const [showFormatModal, setShowFormatModal] = useState(false);

  const handleFileChange = async (event) => {
    const file = event.target.files?.[0];
    if (!file) return;

    if (!file.name.toLowerCase().endsWith('.csv')) {
      toast.error('Only CSV files are supported');
      event.target.value = null;
      return;
    }

    if (file.size > 10 * 1024 * 1024) {
      toast.error('File size exceeds 10 MB limit');
      event.target.value = null;
      return;
    }

    setIsUploading(true);

    try {
      const result = await uploadPracticeProblemsCsv(file);

      const duplicateCount = result.duplicateCount || 0;

      if (result.errorCount === 0 && duplicateCount === 0) {
        toast.success(`${result.successCount} practice problem(s) imported successfully`);
      } else if (duplicateCount > 0 && result.errorCount === 0) {
        toast.success('Upload completed. Duplicate questions were detected and skipped.');
      } else if (result.successCount > 0) {
        toast.success(`${result.successCount} imported, ${result.errorCount} row(s) had errors`);
      } else {
        toast.error('Upload failed. Please verify the CSV content and try again.');
      }

      if (result.successCount > 0) {
        onUploadSuccess?.();
      }
    } catch (error) {
      const msg = error.response?.data?.error || error.response?.data?.message || 'Failed to upload CSV';
      toast.error(typeof msg === 'string' ? msg : 'Failed to upload CSV');
    } finally {
      setIsUploading(false);
      event.target.value = null;
    }
  };

  return (
    <div className="space-y-4">
      <div className="flex items-center gap-3">
        <button
          onClick={downloadPracticeQuestionTemplate}
          className="inline-flex items-center gap-1.5 px-3.5 py-2 border border-gray-300 text-gray-700 rounded-lg hover:bg-gray-50 font-medium text-sm transition-colors"
        >
          <Download className="h-4 w-4" />
          CSV Template
        </button>

        <input
          type="file"
          accept=".csv"
          ref={fileInputRef}
          onChange={handleFileChange}
          className="hidden"
        />

        <button
          onClick={() => setShowFormatModal(true)}
          disabled={isUploading}
          className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-green-600 text-white rounded-lg hover:bg-green-700 disabled:opacity-50 font-medium text-sm transition-colors shadow-sm"
        >
          {isUploading ? <Loader2 className="animate-spin h-4 w-4" /> : <UploadCloud className="h-4 w-4" />}
          {isUploading ? 'Uploading...' : 'Bulk Upload CSV'}
        </button>
      </div>

      <Modal
        isOpen={showFormatModal}
        onClose={() => setShowFormatModal(false)}
        title="Practice CSV Format Preview"
        size="2xl"
      >
        <div className="space-y-4">
          <p className="text-sm text-gray-600">
            Review this sample format before upload. Keep headers unchanged and quote values containing commas or new lines.
          </p>

          <div className="overflow-x-auto border border-gray-200 rounded-lg">
            <table className="min-w-full text-xs">
              <thead className="bg-gray-50">
                <tr>
                  {PRACTICE_QUESTION_SAMPLE_PREVIEW.headers.map((header) => (
                    <th key={header} className="px-2 py-2 text-left font-semibold text-gray-600 whitespace-nowrap">
                      {header}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                <tr className="border-t border-gray-200">
                  {PRACTICE_QUESTION_SAMPLE_PREVIEW.row.map((cell, idx) => (
                    <td key={idx} className="px-2 py-2 text-gray-600 whitespace-nowrap">
                      {cell}
                    </td>
                  ))}
                </tr>
              </tbody>
            </table>
          </div>

          <div className="flex items-center justify-end gap-2 pt-2">
            <button
              onClick={downloadPracticeQuestionTemplate}
              className="inline-flex items-center gap-1.5 px-3 py-2 border border-gray-300 text-gray-700 rounded-lg hover:bg-gray-50 text-sm font-medium"
            >
              <Download className="h-4 w-4" />
              Download Template
            </button>
            <button
              onClick={() => setShowFormatModal(false)}
              className="px-3 py-2 border border-gray-300 text-gray-700 rounded-lg hover:bg-gray-50 text-sm font-medium"
            >
              Cancel
            </button>
            <button
              onClick={() => {
                setShowFormatModal(false);
                fileInputRef.current?.click();
              }}
              className="inline-flex items-center gap-1.5 px-3 py-2 bg-green-600 text-white rounded-lg hover:bg-green-700 text-sm font-medium"
            >
              <UploadCloud className="h-4 w-4" />
              Continue to Upload
            </button>
          </div>
        </div>
      </Modal>
    </div>
  );
}
