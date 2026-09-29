import { useRef, useState } from 'react';
import {
  Download, UploadCloud, Loader2, CheckCircle2, XCircle, AlertTriangle, X, FileSpreadsheet, Lock,
} from 'lucide-react';
import {
  uploadSectionQuestionsCsv,
  previewSectionQuestionsCsv,
  downloadSectionQuestionTemplate,
  SECTION_CODING_CSV_HEADERS,
  SECTION_CODING_SAMPLE_ROW,
  SECTION_MCQ_CSV_HEADERS,
  SECTION_MCQ_SAMPLE_ROWS,
  SECTION_LINUX_CSV_HEADERS,
  SECTION_LINUX_SAMPLE_ROW,
} from '../../features/assessment/assessmentService';
import Modal from '../ui/Modal';
import toast from 'react-hot-toast';

/**
 * Section-locked CSV bulk upload for assessment questions.
 *
 * The section travels in the URL, so a sheet can never be filed into the wrong
 * section: the template columns, the column validation and the section every
 * imported row is bound to are all decided by the server from the section's own
 * category/type. There is no "Section" column to mistype and no client-chosen mode.
 *
 * Two-step flow: choose a CSV → the backend validates EVERY row (required fields,
 * question type, correct answers, duplicates) and returns a per-row preview WITHOUT
 * importing anything → the instructor reviews the rows/errors, fixes the sheet if
 * needed, and only then confirms the real import.
 *
 * @param {string|number} assessmentId
 * @param {object} section - the target section: { sectionId, title, questionFormat }
 * @param {function} onUploadSuccess - called after a successful import to refresh data
 */
const MODE_CONFIG = {
  coding: {
    title: 'Coding Bulk Upload',
    badge: 'Coding Questions',
    headers: SECTION_CODING_CSV_HEADERS,
    sampleRows: [SECTION_CODING_SAMPLE_ROW],
    fileName: 'coding_questions_template.csv',
    description:
      'Upload coding questions with sample input/output and up to 6 test cases (2 visible, 4 hidden).',
    requirements: [
      'Question Title, Difficulty Level (EASY / MEDIUM / HARD) and Problem Description are required.',
      'Test case columns are optional — rows without test cases still import.',
      'Duplicate question texts are detected and reported as row errors.',
    ],
  },
  mcq: {
    title: 'MCQ Bulk Upload',
    badge: 'MCQ Questions',
    headers: SECTION_MCQ_CSV_HEADERS,
    sampleRows: SECTION_MCQ_SAMPLE_ROWS,
    fileName: 'mcq_questions_template.csv',
    description:
      'Upload single-answer, multiple-answer and fill-in-the-blank questions in one file.',
    requirements: [
      'Question, Question Type and Answer are required; Code is optional.',
      'Question Type accepts SINGLE_ANSWER (default), MULTIPLE_ANSWER, or FILL_BLANK.',
      'SINGLE_ANSWER / MULTIPLE_ANSWER: Options 1-4 required; Option 5 optional. Multiple answers are comma-separated.',
      'FILL_BLANK: no options needed; the Answer cell holds the expected text (comma-separated = accepted variants).',
      'Answer accepts "Option 1"-"Option 5", "1"-"5", "A"-"E", or the exact option text.',
      'Duplicate question texts are detected and reported as row errors.',
    ],
  },
  linux: {
    title: 'Linux Script Bulk Upload',
    badge: 'Linux Script Questions',
    headers: SECTION_LINUX_CSV_HEADERS,
    sampleRows: [SECTION_LINUX_SAMPLE_ROW],
    fileName: 'linux_script_questions_template.csv',
    description:
      'Upload Linux script questions with a title, description, difficulty and marks. Scores come from the assessment marked sheet at finish.',
    requirements: [
      'Title and Description are required; Difficulty and Marks are optional.',
      'Difficulty must be Easy, Medium, or Hard (defaults to Medium).',
      'Marks must be a positive number (defaults to the assessment marks-per-question).',
      'Parenthesized header annotations (e.g. "Title (Required)") are accepted.',
      'Duplicate question texts are detected and reported as row errors.',
    ],
  },
};

const formatLabel = (format) =>
  format === 'mcq' ? 'MCQ' : format === 'linux' ? 'Linux' : 'Coding';

export default function AssessmentCSVUpload({ assessmentId, section, onUploadSuccess }) {
  const fileInputRef = useRef(null);
  const [showUploadModal, setShowUploadModal] = useState(false);
  const [isPreviewing, setIsPreviewing] = useState(false);
  const [isUploading, setIsUploading] = useState(false);
  const [preview, setPreview] = useState(null);
  const [pendingFile, setPendingFile] = useState(null);
  const [report, setReport] = useState(null);

  const format = section?.questionFormat || 'coding';
  const config = MODE_CONFIG[format] || MODE_CONFIG.coding;
  const sectionTitle = section?.title || 'Section';

  if (section?.sectionId == null) return null;

  const resetFlow = () => {
    setPreview(null);
    setPendingFile(null);
    setReport(null);
  };

  const closeModal = () => {
    setShowUploadModal(false);
    setPreview(null);
    setPendingFile(null);
    setIsPreviewing(false);
  };

  const downloadTemplate = () =>
    downloadSectionQuestionTemplate(assessmentId, section.sectionId, config.fileName);

  const handleFileChange = async (event) => {
    const file = event.target.files[0];
    if (!file) return;

    // Client-side validations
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

    setIsPreviewing(true);
    setPreview(null);
    setPendingFile(null);
    try {
      const result = await previewSectionQuestionsCsv(assessmentId, section.sectionId, file);
      setPreview(result);
      setPendingFile(file);
      if (result.errorCount === 0) {
        toast.success(`${result.successCount} row(s) validated — ready to import.`);
      } else if (result.successCount > 0) {
        toast.info(`${result.successCount} valid, ${result.errorCount} row(s) need fixing.`);
      } else {
        toast.error('No valid rows — fix the errors below before importing.');
      }
    } catch (error) {
      const msg = error.response?.data?.error || error.response?.data?.message || 'Failed to preview CSV';
      toast.error(typeof msg === 'string' ? msg : 'Failed to preview CSV');
    } finally {
      setIsPreviewing(false);
      event.target.value = null;
    }
  };

  const confirmImport = async () => {
    if (!pendingFile) return;
    setIsUploading(true);
    try {
      const result = await uploadSectionQuestionsCsv(assessmentId, section.sectionId, pendingFile);
      setReport(result);
      closeModal();

      if (result.errorCount === 0) {
        toast.success(`${result.successCount} question(s) imported into "${sectionTitle}".`);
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
    } finally {
      setIsUploading(false);
    }
  };

  const readyCount = preview?.successCount ?? 0;

  return (
    <div className="space-y-4">
      {/* Action toolbar */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
        <div className="px-5 py-3 border-b border-gray-100 flex items-center gap-2 flex-wrap">
          <FileSpreadsheet className="h-4 w-4 text-indigo-500" />
          <h3 className="text-sm font-semibold text-gray-800">Bulk Question Upload</h3>
          <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 bg-indigo-50 text-indigo-700 text-xs font-semibold rounded-full">
            {config.badge}
          </span>
          <span
            className="inline-flex items-center gap-1.5 px-2.5 py-0.5 bg-gray-100 text-gray-700 text-xs font-semibold rounded-full"
            title="Every row in this sheet is bound to this section"
          >
            <Lock className="h-3 w-3" />
            {sectionTitle}
          </span>
        </div>
        <div className="flex items-center gap-3 flex-wrap px-5 py-4">
          <button
            onClick={downloadTemplate}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 border border-gray-300 text-gray-700 rounded-lg hover:bg-gray-50 font-medium text-sm transition-colors"
          >
            <Download className="h-4 w-4" />
            CSV Template
          </button>

          <button
            onClick={() => {
              resetFlow();
              setShowUploadModal(true);
            }}
            disabled={isUploading || isPreviewing}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-green-600 text-white rounded-lg hover:bg-green-700 disabled:opacity-50 font-medium text-sm transition-colors shadow-sm"
          >
            {isUploading || isPreviewing ? (
              <Loader2 className="animate-spin h-4 w-4" />
            ) : (
              <UploadCloud className="h-4 w-4" />
            )}
            {isUploading ? 'Importing...' : isPreviewing ? 'Validating...' : 'Bulk Upload CSV'}
          </button>
        </div>

        <input
          type="file"
          accept=".csv"
          ref={fileInputRef}
          onChange={handleFileChange}
          className="hidden"
        />
      </div>

      {/* Section-specific bulk upload interface */}
      <Modal
        isOpen={showUploadModal}
        onClose={closeModal}
        title={preview ? `${config.title} — Preview` : config.title}
        size={preview ? '3xl' : '2xl'}
      >
        {!preview ? (
          <div className="space-y-5">
            <div className="flex items-start gap-3">
              <span className="inline-flex items-center gap-1.5 px-2.5 py-1 bg-indigo-50 text-indigo-700 text-xs font-semibold rounded-full shrink-0 mt-0.5">
                <FileSpreadsheet className="h-3.5 w-3.5" />
                {config.badge}
              </span>
              <p className="text-sm text-gray-600">{config.description}</p>
            </div>

            <div className="flex items-start gap-2.5 text-xs text-gray-600 bg-indigo-50/60 border border-indigo-100 rounded-lg p-3">
              <Lock className="h-4 w-4 text-indigo-500 shrink-0 mt-0.5" />
              <p>
                Every row in this file is imported into{' '}
                <span className="font-semibold text-indigo-800">{sectionTitle}</span>. This section
                accepts <span className="font-semibold text-indigo-800">{formatLabel(format)}</span>{' '}
                questions, so the template has no Section column and the columns below are the only
                ones this sheet may use.
              </p>
            </div>

            <div className="border border-gray-200 rounded-lg overflow-hidden">
              <div className="overflow-x-auto">
                <table className="min-w-full text-xs">
                  <thead className="bg-gray-50">
                    <tr>
                      {config.headers.map((header) => (
                        <th key={header} className="px-3 py-2.5 text-left font-semibold text-gray-600 whitespace-nowrap">
                          {header}
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody>
                    {config.sampleRows.map((sampleRow, rowIdx) => (
                      <tr key={rowIdx} className="border-t border-gray-200">
                        {sampleRow.map((cell, idx) => (
                          <td key={idx} className="px-3 py-2.5 text-gray-600 whitespace-nowrap">
                            {cell}
                          </td>
                        ))}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>

            <div>
              <h4 className="text-[11px] font-semibold text-gray-500 uppercase tracking-wider mb-2">
                Format Requirements
              </h4>
              <ul className="space-y-1.5 text-xs text-gray-600 bg-gray-50 border border-gray-100 rounded-lg p-3.5">
                {config.requirements.map((req, idx) => (
                  <li key={idx} className="flex items-start gap-2">
                    <span className="text-indigo-400 mt-0.5 shrink-0">•</span>
                    <span>{req}</span>
                  </li>
                ))}
                <li className="flex items-start gap-2">
                  <span className="text-indigo-400 mt-0.5 shrink-0">•</span>
                  <span>Keep headers unchanged and quote values containing commas or new lines.</span>
                </li>
              </ul>
            </div>

            <div className="flex items-center justify-between gap-2 pt-1 border-t border-gray-100">
              <button
                onClick={downloadTemplate}
                className="inline-flex items-center gap-1.5 px-3 py-2 border border-gray-300 text-gray-700 rounded-lg hover:bg-gray-50 text-sm font-medium"
              >
                <Download className="h-4 w-4" />
                Download Template
              </button>
              <div className="flex items-center gap-2">
                <button
                  onClick={closeModal}
                  className="px-3 py-2 border border-gray-300 text-gray-700 rounded-lg hover:bg-gray-50 text-sm font-medium"
                >
                  Cancel
                </button>
                <button
                  onClick={() => fileInputRef.current?.click()}
                  disabled={isPreviewing}
                  className="inline-flex items-center gap-1.5 px-3 py-2 bg-green-600 text-white rounded-lg hover:bg-green-700 disabled:opacity-50 text-sm font-medium"
                >
                  {isPreviewing ? (
                    <Loader2 className="animate-spin h-4 w-4" />
                  ) : (
                    <UploadCloud className="h-4 w-4" />
                  )}
                  {isPreviewing ? 'Validating...' : 'Choose CSV File'}
                </button>
              </div>
            </div>
          </div>
        ) : (
          <div className="space-y-4">
            {/* Preview summary */}
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
              <div className="rounded-lg border border-gray-100 bg-gray-50 p-4 text-center">
                <p className="text-2xl font-bold text-gray-900">{preview.totalRows}</p>
                <p className="text-xs text-gray-500 mt-1">Total Rows</p>
              </div>
              <div className="rounded-lg border border-green-100 bg-green-50 p-4 text-center">
                <p className="text-2xl font-bold text-green-600">{readyCount}</p>
                <p className="text-xs text-green-600 mt-1">Ready to Import</p>
              </div>
              <div className="rounded-lg border border-red-100 bg-red-50 p-4 text-center">
                <p className="text-2xl font-bold text-red-600">{preview.errorCount}</p>
                <p className="text-xs text-red-600 mt-1">Errors</p>
              </div>
            </div>

            <div className="flex items-start gap-2 text-xs text-gray-500 bg-amber-50 border border-amber-100 rounded-lg p-3">
              <AlertTriangle className="h-4 w-4 text-amber-500 shrink-0 mt-0.5" />
              <p>
                Nothing has been imported yet. Fix the rows flagged below in your sheet, then re-choose the file,
                or confirm the import to add the valid questions to <strong>{sectionTitle}</strong>.
              </p>
            </div>

            {/* Per-row preview */}
            {preview.rows?.length > 0 && (
              <div className="border border-gray-200 rounded-lg overflow-hidden">
                <div className="overflow-y-auto max-h-80">
                  <table className="min-w-full text-xs">
                    <thead className="bg-gray-50 sticky top-0">
                      <tr>
                        <th className="px-3 py-2.5 text-left font-semibold text-gray-600">Row</th>
                        <th className="px-3 py-2.5 text-left font-semibold text-gray-600">Question</th>
                        <th className="px-3 py-2.5 text-left font-semibold text-gray-600">Type</th>
                        <th className="px-3 py-2.5 text-left font-semibold text-gray-600">Status</th>
                        <th className="px-3 py-2.5 text-left font-semibold text-gray-600">Message</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-gray-100">
                      {preview.rows.map((row) => (
                        <tr key={row.row} className={row.status === 'OK' ? 'bg-white' : 'bg-red-50/40'}>
                          <td className="px-3 py-2.5 font-mono text-gray-500">{row.row}</td>
                          <td className="px-3 py-2.5 text-gray-800 font-medium max-w-xs truncate" title={row.title}>
                            {row.title || '—'}
                          </td>
                          <td className="px-3 py-2.5 text-gray-600">{row.type || '—'}</td>
                          <td className="px-3 py-2.5">
                            {row.status === 'OK' ? (
                              <span className="inline-flex items-center gap-1 text-green-700 font-semibold">
                                <CheckCircle2 className="h-3.5 w-3.5" /> OK
                              </span>
                            ) : (
                              <span className="inline-flex items-center gap-1 text-red-600 font-semibold">
                                <XCircle className="h-3.5 w-3.5" /> Error
                              </span>
                            )}
                          </td>
                          <td className="px-3 py-2.5 text-red-700">{row.error || ''}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            )}

            <div className="flex items-center justify-between gap-2 pt-1 border-t border-gray-100">
              <button
                onClick={() => fileInputRef.current?.click()}
                disabled={isPreviewing || isUploading}
                className="inline-flex items-center gap-1.5 px-3 py-2 border border-gray-300 text-gray-700 rounded-lg hover:bg-gray-50 text-sm font-medium disabled:opacity-50"
              >
                <UploadCloud className="h-4 w-4" />
                Choose a different file
              </button>
              <div className="flex items-center gap-2">
                <button
                  onClick={closeModal}
                  disabled={isUploading}
                  className="px-3 py-2 border border-gray-300 text-gray-700 rounded-lg hover:bg-gray-50 text-sm font-medium disabled:opacity-50"
                >
                  Cancel
                </button>
                <button
                  onClick={confirmImport}
                  disabled={isUploading || readyCount === 0}
                  className="inline-flex items-center gap-1.5 px-4 py-2 bg-green-600 text-white rounded-lg hover:bg-green-700 disabled:opacity-50 text-sm font-medium"
                >
                  {isUploading ? (
                    <Loader2 className="animate-spin h-4 w-4" />
                  ) : (
                    <CheckCircle2 className="h-4 w-4" />
                  )}
                  {isUploading ? 'Importing...' : `Import ${readyCount} Question${readyCount === 1 ? '' : 's'}`}
                </button>
              </div>
            </div>
          </div>
        )}
      </Modal>

      {/* Upload report */}
      {report && (
        <div className="bg-white rounded-xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-5 py-3 bg-gray-50 border-b border-gray-200 flex items-center justify-between">
            <h3 className="text-sm font-semibold text-gray-700">Upload Report — {sectionTitle}</h3>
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
                  Partially imported. {report.errorCount} row(s) had errors and were skipped.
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
