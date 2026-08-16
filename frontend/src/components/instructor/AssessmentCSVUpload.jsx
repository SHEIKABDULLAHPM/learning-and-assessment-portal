import { useRef, useState } from 'react';
import {
  Download, UploadCloud, Loader2, CheckCircle2, XCircle, AlertTriangle, X, FileSpreadsheet,
} from 'lucide-react';
import {
  uploadQuestionsCsv,
  downloadAssessmentQuestionTemplate,
  ASSESSMENT_QUESTION_CSV_HEADERS,
  ASSESSMENT_QUESTION_SAMPLE_ROW,
  MCQ_QUESTION_CSV_HEADERS,
  MCQ_QUESTION_SAMPLE_ROW,
  LINUX_QUESTION_CSV_HEADERS,
  LINUX_QUESTION_SAMPLE_ROW,
} from '../../features/assessment/assessmentService';
import Modal from '../ui/Modal';
import toast from 'react-hot-toast';

/**
 * Category-specific CSV bulk upload interface for assessment questions.
 *
 * The "Bulk Upload CSV" button opens the bulk upload modal for the assessment's
 * category: Coding → coding template (test cases), MCQ → options + correct answer,
 * Linux Script → title/description/difficulty/marks format.
 *
 * @param {string|number} assessmentId
 * @param {function} onUploadSuccess - called after a successful upload to refresh data
 * @param {'coding'|'mcq'|'linux'} mode - question type derived from the assessment category/subtype
 */
const MODE_CONFIG = {
  coding: {
    title: 'Coding Bulk Upload',
    badge: 'Coding Questions',
    headers: ASSESSMENT_QUESTION_CSV_HEADERS,
    sampleRow: ASSESSMENT_QUESTION_SAMPLE_ROW,
    description:
      'Upload coding questions with sample input/output and up to 6 test cases (2 visible, 4 hidden).',
    requirements: [
      'Question Title, Difficulty Level (Easy / Medium / Hard) and Problem Description are required.',
      'Test case columns are optional — rows without test cases still import.',
    ],
  },
  mcq: {
    title: 'MCQ Bulk Upload',
    badge: 'MCQ Questions',
    headers: MCQ_QUESTION_CSV_HEADERS,
    sampleRow: MCQ_QUESTION_SAMPLE_ROW,
    description:
      'Upload multiple-choice questions with up to five options and an optional code snippet.',
    requirements: [
      'Question and Answer are required; Code is optional.',
      'Options 1-4 are required; Option 5 may be left empty when not needed.',
      'Answer accepts "Option 1"-"Option 5", "1"-"5", "A"-"E", or the exact option text.',
      'Duplicate question texts are imported as-is — every CSV row becomes a question.',
    ],
  },
  linux: {
    title: 'Linux Script Bulk Upload',
    badge: 'Linux Script Questions',
    headers: LINUX_QUESTION_CSV_HEADERS,
    sampleRow: LINUX_QUESTION_SAMPLE_ROW,
    description:
      'Upload Linux script questions with a title, description, difficulty and marks. Scores come from the assessment marked sheet at finish.',
    requirements: [
      'Title and Description are required; Difficulty and Marks are optional.',
      'Difficulty must be Easy, Medium, or Hard (defaults to Medium).',
      'Marks must be a positive number (defaults to 1).',
      'Parenthesized header annotations (e.g. "Title (Required)") are accepted.',
    ],
  },};

export default function AssessmentCSVUpload({ assessmentId, onUploadSuccess, mode = 'coding' }) {
  const fileInputRef = useRef(null);
  const [isUploading, setIsUploading] = useState(false);
  const [report, setReport] = useState(null);
  const [showUploadModal, setShowUploadModal] = useState(false);

  const config = MODE_CONFIG[mode] || MODE_CONFIG.coding;

  const handleFileChange = async (event) => {
    const file = event.target.files[0];
    if (!file) return;

    // Client-side validations
    if (!file.name.endsWith('.csv')) {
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
    setReport(null);

    try {
      const result = await uploadQuestionsCsv(assessmentId, file);
      setReport(result);
      setShowUploadModal(false);

      if (result.errorCount === 0) {
        toast.success(`${result.successCount} question(s) imported successfully!`);
      } else if (result.successCount > 0) {
        toast.success(`${result.successCount} imported, ${result.errorCount} row(s) had errors`);
      } else {
        toast.error('All rows had errors. Check the report below.');
      }

      if (result.successCount > 0 && onUploadSuccess) {
        onUploadSuccess();
      }
    } catch (error) {
      const msg = error.response?.data?.error || error.response?.data?.message || 'Failed to upload CSV';
      toast.error(typeof msg === 'string' ? msg : 'Failed to upload CSV');
      setReport(null);
    } finally {
      setIsUploading(false);
      event.target.value = null;
    }
  };

  return (
    <div className="space-y-4">
      {/* Action buttons */}
      <div className="flex items-center gap-3">
        <button
          onClick={() => downloadAssessmentQuestionTemplate(mode)}
          className="inline-flex items-center gap-1.5 px-3.5 py-2 border border-gray-300 text-gray-700 rounded-lg hover:bg-gray-50 font-medium text-sm transition-colors"
        >
          <Download className="h-4 w-4" />
          CSV Template
        </button>

        <button
          onClick={() => setShowUploadModal(true)}
          disabled={isUploading}
          className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-green-600 text-white rounded-lg hover:bg-green-700 disabled:opacity-50 font-medium text-sm transition-colors shadow-sm"
        >
          {isUploading ? (
            <Loader2 className="animate-spin h-4 w-4" />
          ) : (
            <UploadCloud className="h-4 w-4" />
          )}
          {isUploading ? 'Uploading...' : 'Bulk Upload CSV'}
        </button>

        <input
          type="file"
          accept=".csv"
          ref={fileInputRef}
          onChange={handleFileChange}
          className="hidden"
        />
      </div>

      {/* Category-specific bulk upload interface */}
      <Modal
        isOpen={showUploadModal}
        onClose={() => setShowUploadModal(false)}
        title={config.title}
        size="2xl"
      >
        <div className="space-y-4">
          <div className="flex items-center gap-2">
            <span className="inline-flex items-center gap-1.5 px-2.5 py-1 bg-indigo-50 text-indigo-700 text-xs font-semibold rounded-full">
              <FileSpreadsheet className="h-3.5 w-3.5" />
              {config.badge}
            </span>
            <p className="text-sm text-gray-600">{config.description}</p>
          </div>

          <div className="overflow-x-auto border border-gray-200 rounded-lg">
            <table className="min-w-full text-xs">
              <thead className="bg-gray-50">
                <tr>
                  {config.headers.map((header) => (
                    <th key={header} className="px-2 py-2 text-left font-semibold text-gray-600 whitespace-nowrap">
                      {header}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                <tr className="border-t border-gray-200">
                  {config.sampleRow.map((cell, idx) => (
                    <td key={idx} className="px-2 py-2 text-gray-600 whitespace-nowrap">
                      {cell}
                    </td>
                  ))}
                </tr>
              </tbody>
            </table>
          </div>

          <ul className="space-y-1.5 text-xs text-gray-500 bg-gray-50 border border-gray-100 rounded-lg p-3">
            {config.requirements.map((req, idx) => (
              <li key={idx} className="flex items-start gap-2">
                <span className="text-indigo-400 mt-0.5">•</span>
                {req}
              </li>
            ))}
            <li className="flex items-start gap-2">
              <span className="text-indigo-400 mt-0.5">•</span>
              Keep headers unchanged and quote values containing commas or new lines.
            </li>
          </ul>

          <div className="flex items-center justify-between gap-2 pt-2">
            <button
              onClick={() => downloadAssessmentQuestionTemplate(mode)}
              className="inline-flex items-center gap-1.5 px-3 py-2 border border-gray-300 text-gray-700 rounded-lg hover:bg-gray-50 text-sm font-medium"
            >
              <Download className="h-4 w-4" />
              Download Template
            </button>
            <div className="flex items-center gap-2">
              <button
                onClick={() => setShowUploadModal(false)}
                className="px-3 py-2 border border-gray-300 text-gray-700 rounded-lg hover:bg-gray-50 text-sm font-medium"
              >
                Cancel
              </button>
              <button
                onClick={() => fileInputRef.current?.click()}
                disabled={isUploading}
                className="inline-flex items-center gap-1.5 px-3 py-2 bg-green-600 text-white rounded-lg hover:bg-green-700 disabled:opacity-50 text-sm font-medium"
              >
                {isUploading ? (
                  <Loader2 className="animate-spin h-4 w-4" />
                ) : (
                  <UploadCloud className="h-4 w-4" />
                )}
                {isUploading ? 'Uploading...' : 'Upload CSV'}
              </button>
            </div>
          </div>
        </div>
      </Modal>

      {/* Upload report */}
      {report && (
        <div className="bg-white rounded-xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-5 py-3 bg-gray-50 border-b border-gray-200 flex items-center justify-between">
            <h3 className="text-sm font-semibold text-gray-700">Upload Report</h3>
            <button
              onClick={() => setReport(null)}
              className="p-1 text-gray-400 hover:text-gray-600 rounded"
            >
              <X className="h-4 w-4" />
            </button>
          </div>

          <div className="p-5">
            {/* Summary */}
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 mb-4">
              <div className="text-center p-3 rounded-lg bg-gray-50">
                <p className="text-xl font-bold text-gray-900">{report.totalRows}</p>
                <p className="text-xs text-gray-500">Total Rows</p>
              </div>
              <div className="text-center p-3 rounded-lg bg-green-50">
                <p className="text-xl font-bold text-green-600">{report.successCount}</p>
                <p className="text-xs text-green-600">Imported</p>
              </div>
              <div className="text-center p-3 rounded-lg bg-red-50">
                <p className="text-xl font-bold text-red-600">{report.errorCount}</p>
                <p className="text-xs text-red-600">Errors</p>
              </div>
            </div>

            {/* Status indicator */}
            {report.errorCount === 0 ? (
              <div className="flex items-center gap-2 text-green-700 bg-green-50 rounded-lg p-3">
                <CheckCircle2 className="h-5 w-5 shrink-0" />
                <p className="text-sm font-medium">All questions imported successfully!</p>
              </div>
            ) : report.successCount > 0 ? (
              <div className="flex items-center gap-2 text-amber-700 bg-amber-50 rounded-lg p-3">
                <AlertTriangle className="h-5 w-5 shrink-0" />
                <p className="text-sm font-medium">
                  Partially imported. {report.errorCount} row(s) had errors.
                </p>
              </div>
            ) : (
              <div className="flex items-center gap-2 text-red-700 bg-red-50 rounded-lg p-3">
                <XCircle className="h-5 w-5 shrink-0" />
                <p className="text-sm font-medium">Upload failed. All rows had errors.</p>
              </div>
            )}

            {/* Error details */}
            {report.errors && report.errors.length > 0 && (
              <div className="mt-4">
                <h4 className="text-xs font-semibold text-red-600 uppercase tracking-wide mb-2">
                  Error Details
                </h4>
                <div className="border border-red-200 rounded-lg divide-y divide-red-100 max-h-48 overflow-y-auto">
                  {report.errors.map((err, idx) => (
                    <div key={idx} className="px-3 py-2 text-sm flex items-start gap-2">
                      <span className="text-red-500 font-mono text-xs mt-0.5 shrink-0">
                        Row {err.row}:
                      </span>
                      <span className="text-red-700">{err.error}</span>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
