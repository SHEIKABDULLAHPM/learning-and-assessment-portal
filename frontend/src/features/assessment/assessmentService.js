import api from '../../lib/axios';
import {
  buildAssessmentRules,
  defaultPolicy as DEFAULT_PROCTORING_POLICY,
} from '../proctoring/proctoringPolicy';

// ─── Assessment CRUD ──────────────────────────────────────────

export const createAssessment = async (data) => {
  const response = await api.post('/assessments', data);
  return response.data;
};

export const getAllAssessments = async () => {
  const response = await api.get('/assessments');
  return response.data;
};

export const getAvailableAssessments = async () => {
  const response = await api.get('/assessments/available');
  return response.data;
};

export const getMyAssessments = async () => {
  const response = await api.get('/assessments/mine');
  return response.data;
};

export const getAssessment = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}`);
  return response.data;
};

export const deleteAssessment = async (assessmentId) => {
  const response = await api.delete(`/assessments/${assessmentId}`);
  return response.data;
};

export const updateAssessmentSettings = async (assessmentId, data) => {
  const response = await api.put(`/assessments/${assessmentId}/settings`, data);
  return response.data;
};

export const getAssessmentProctoringPolicy = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/proctoring-policy`);
  return response.data;
};

export const updateAssessmentProctoringPolicy = async (assessmentId, data) => {
  const response = await api.put(`/assessments/${assessmentId}/proctoring-policy`, data);
  return response.data;
};

export const resetAssessmentProctoringPolicy = async (assessmentId) => {
  const response = await api.post(`/assessments/${assessmentId}/proctoring-policy/reset`);
  return response.data;
};

export const previewAssessmentProctoringPolicy = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/proctoring-policy/preview`);
  return response.data;
};

export const getAssessmentProctoringPolicyState = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/proctoring-policy/state`);
  return response.data;
};

// ─── Question Management ──────────────────────────────────────

export const addQuestion = async (assessmentId, question) => {
  const response = await api.post(`/assessments/${assessmentId}/questions`, question);
  return response.data;
};

export const getQuestions = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/questions`);
  return response.data;
};

export const getAssessmentQuestions = getQuestions;

export const deleteQuestion = async (questionId) => {
  const response = await api.delete(`/assessments/questions/${questionId}`);
  return response.data;
};

export const deleteAssessmentQuestion = deleteQuestion;

export const deleteAllAssessmentQuestions = async (assessmentId) => {
  const response = await api.delete(`/assessments/${assessmentId}/questions`);
  return response.data;
};

export const updateAssessmentQuestion = async (questionId, question) => {
  const response = await api.put(`/assessments/questions/${questionId}`, question);
  return response.data;
};

// ─── CSV Bulk Upload ──────────────────────────────────────────

export const uploadQuestionsCsv = async (assessmentId, file) => {
  const formData = new FormData();
  formData.append('file', file);
  const response = await api.post(
    `/assessments/${assessmentId}/questions/upload-csv`,
    formData,
    { headers: { 'Content-Type': 'multipart/form-data' } }
  );
  return response.data;
};

// Validate + preview a CSV upload WITHOUT importing anything. Returns the same
// summary plus a per-row preview (row, question, type, status, error) so the
// instructor can fix errors before confirming the real import.
export const previewQuestionsCsv = async (assessmentId, file) => {
  const formData = new FormData();
  formData.append('file', file);
  const response = await api.post(
    `/assessments/${assessmentId}/questions/upload-csv/preview`,
    formData,
    { headers: { 'Content-Type': 'multipart/form-data' } }
  );
  return response.data;
};

export const ASSESSMENT_QUESTION_CSV_HEADERS = [
  'Section',
  'Question Title',
  'Difficulty Level',
  'Problem Description',
  'Input Format',
  'Output Format',
  'Constraints',
  'Sample Input',
  'Sample Output',
  'Test Case 1 Input',
  'Test Case 1 Output',
  'Test Case 2 Input',
  'Test Case 2 Output',
  'Hidden Test Case 1 Input',
  'Hidden Test Case 1 Output',
  'Hidden Test Case 2 Input',
  'Hidden Test Case 2 Output',
  'Hidden Test Case 3 Input',
  'Hidden Test Case 3 Output',
  'Hidden Test Case 4 Input',
  'Hidden Test Case 4 Output',
];

export const MCQ_QUESTION_CSV_HEADERS = [
  'Section',
  'Question',
  'Code',
  'Question Type',
  'Option 1',
  'Option 2',
  'Option 3',
  'Option 4',
  'Option 5',
  'Answer',
];

export const MCQ_QUESTION_SAMPLE_ROW = [
  'Default',
  'Which command prints the current working directory?',
  '',
  'SINGLE_ANSWER',
  'pwd',
  'cd',
  'ls',
  'mkdir',
  'cat',
  'pwd',
];

export const LINUX_QUESTION_CSV_HEADERS = [
  'Section',
  'Title (Required)',
  'Description',
  'Difficulty (Easy/medium/Hard)',
  'Marks (Number)',
];

export const LINUX_QUESTION_SAMPLE_ROW = [
  'Default',
  'Find large log files',
  'Write a command that lists the five largest files under /var/log.',
  'Medium',
  '5',
];

export const ASSESSMENT_QUESTION_SAMPLE_ROW = [
  'Default',
  'Two Sum',
  'Easy',
  'Given an array nums and target, return indices of two numbers adding to target.',
  'First line n, second line values, third line target',
  'Two space-separated indices',
  '2 <= n <= 10^4',
  '4\\n2 7 11 15\\n9',
  '0 1',
  '3\\n1 2 3\\n5',
  '1 2',
  '5\\n3 2 4 1 5\\n6',
  '1 2',
  '4\\n1 5 3 7\\n8',
  '1 3',
  '6\\n0 1 2 3 4 5\\n9',
  '4 5',
  '3\\n-1 0 1\\n0',
  '0 2',
  '2\\n1000000 999999\\n1999999',
  '0 1',
];

// Section-scoped template columns. These mirror the server's section templates
// exactly (see AssessmentQuestionUploadService) and deliberately have NO "Section"
// column: the section is carried by the request, not by the sheet.

export const SECTION_CODING_CSV_HEADERS = [
  'Question Title',
  'Difficulty Level',
  'Problem Description',
  'Input Format',
  'Output Format',
  'Constraints',
  'Sample Input',
  'Sample Output',
  'Test Case 1 Input',
  'Test Case 1 Output',
  'Test Case 2 Input',
  'Test Case 2 Output',
  'Hidden Test Case 1 Input',
  'Hidden Test Case 1 Output',
  'Hidden Test Case 2 Input',
  'Hidden Test Case 2 Output',
  'Hidden Test Case 3 Input',
  'Hidden Test Case 3 Output',
  'Hidden Test Case 4 Input',
  'Hidden Test Case 4 Output',
];

export const SECTION_CODING_SAMPLE_ROW = [
  'Two Sum',
  'EASY',
  'Given an array of integers nums and an integer target, return indices of the two numbers such that they add up to target.',
  'First line: n\nSecond line: n space-separated integers\nThird line: target',
  'Two space-separated indices',
  '2 <= nums.length <= 10^4',
  '4\n2 7 11 15\n9',
  '0 1',
  '3\n1 2 3\n5',
  '1 2',
  '5\n3 2 4 1 5\n6',
  '1 2',
  '4\n1 5 3 7\n8',
  '1 3',
  '6\n0 1 2 3 4 5\n9',
  '4 5',
  '3\n-1 0 1\n0',
  '0 2',
  '2\n1000000 999999\n1999999',
  '0 1',
];

export const SECTION_MCQ_CSV_HEADERS = [
  'Question',
  'Code',
  'Question Type',
  'Option 1',
  'Option 2',
  'Option 3',
  'Option 4',
  'Option 5',
  'Answer',
];

export const SECTION_MCQ_SAMPLE_ROWS = [
  ['Which command prints the current working directory?', '', 'SINGLE_ANSWER', 'pwd', 'cd', 'ls', 'mkdir', 'cat', 'pwd'],
  ['Which of these are valid Linux file permissions?', '', 'MULTIPLE_ANSWER', 'rwx', 'r--', 'wx-', 'r-x', '', 'rwx,r--'],
  ['The default shell on most Linux systems is ___.', '', 'FILL_BLANK', '', '', '', '', '', 'bash'],
];

export const SECTION_LINUX_CSV_HEADERS = [
  'Title (Required)',
  'Description',
  'Difficulty (Easy/medium/Hard)',
  'Marks (Number)',
];

export const SECTION_LINUX_SAMPLE_ROW = [
  'Find large log files',
  'Write a command that lists the five largest files under /var/log.',
  'MEDIUM',
  '5',
];

// ─── Section-scoped CSV Bulk Upload ────────────────────────────
//
// The section lives in the URL, so the template format, the column
// validation and the section every question is filed under are all fixed
// by the request. There is no "Section" column to mistype and no
// client-chosen mode.

/** Import a CSV into one specific section. Every row is bound to that section. */
export const uploadSectionQuestionsCsv = async (assessmentId, sectionId, file) => {
  const formData = new FormData();
  formData.append('file', file);
  const response = await api.post(
    `/assessments/${assessmentId}/questions/sections/${sectionId}/upload-csv`,
    formData,
    { headers: { 'Content-Type': 'multipart/form-data' } }
  );
  return response.data;
};

/** Validate + preview a section-scoped CSV WITHOUT importing anything. */
export const previewSectionQuestionsCsv = async (assessmentId, sectionId, file) => {
  const formData = new FormData();
  formData.append('file', file);
  const response = await api.post(
    `/assessments/${assessmentId}/questions/sections/${sectionId}/upload-csv/preview`,
    formData,
    { headers: { 'Content-Type': 'multipart/form-data' } }
  );
  return response.data;
};

/** The question format a section accepts: 'coding' | 'mcq' | 'linux'. */
export const getSectionQuestionFormat = async (assessmentId, sectionId) => {
  const response = await api.get(
    `/assessments/${assessmentId}/questions/sections/${sectionId}/format`
  );
  return response.data;
};

/**
 * Download the CSV template for ONE section. The server derives the columns
 * from the section's own category/type, so the sheet always matches the
 * section it will be imported into.
 */
export const downloadSectionQuestionTemplate = async (assessmentId, sectionId, fallbackName) => {
  const response = await api.get(
    `/assessments/${assessmentId}/questions/sections/${sectionId}/template-csv`,
    { responseType: 'blob' }
  );
  const blob = new Blob([response.data], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = fallbackName || 'section_questions_template.csv';
  link.click();
  URL.revokeObjectURL(url);
};

/**
 * Download the bulk-upload CSV template for the given question type.
 * @param {'coding'|'mcq'|'linux'|'mixed'} mode - defaults to 'coding'
 */
export const downloadAssessmentQuestionTemplate = async (mode = 'coding') => {
  const response = await api.get('/assessments/questions/template-csv', {
    params: { mode },
    responseType: 'blob',
  });

  const filename =
    mode === 'mcq'
      ? 'mcq_questions_template.csv'
      : mode === 'linux'
        ? 'linux_script_questions_template.csv'
        : mode === 'mixed'
          ? 'multi_section_questions_template.csv'
        : 'assessment_questions_template.csv';

  const blob = new Blob([response.data], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
};

// ─── Student Questions ────────────────────────────────────────

export const getMyAssessmentQuestions = async (assessmentId, userId) => {
  const response = await api.get(`/assessments/${assessmentId}/my-questions`, {
    params: { userId },
  });
  return response.data;
};

export const getAssessmentUnlockStatus = async (assessmentId, userId) => {
  const response = await api.get(`/assessments/${assessmentId}/unlock-status`, { params: { userId } });
  return response.data;
};

// ─── Slot Booking ─────────────────────────────────────────────

// ─── Code Execution ───────────────────────────────────────────

export const runAssessmentCode = async (data) => {
  const response = await api.post('/assessments/run', data);
  return response.data;
};

export const submitAssessmentCode = async (data) => {
  const response = await api.post('/assessments/submit', data);
  return response.data;
};

// ─── Execution Job Status (Async Execution) ───────────────────

/**
 * Get the execution job status for a specific question.
 * Polls the backend for real-time execution status.
 */
export const getExecutionStatus = async (assessmentId, { jobId, attemptId, questionId } = {}) => {
  const params = {};
  if (jobId) params.jobId = jobId;
  if (attemptId) params.attemptId = attemptId;
  if (questionId) params.questionId = questionId;
  const response = await api.get(`/assessments/${assessmentId}/execution-status`, { params });
  return response.data;
};

/**
 * Get all execution jobs for an assessment attempt.
 */
export const getExecutionJobs = async (assessmentId, attemptId) => {
  const response = await api.get(`/assessments/${assessmentId}/execution-jobs`, {
    params: { attemptId },
  });
  return response.data;
};

/**
 * Get execution pool status (for instructors/admins monitoring capacity).
 */
export const getPoolStatus = async () => {
  const response = await api.get('/assessments/pools/status');
  return response.data;
};

/**
 * Get comprehensive execution system status (admin/instructor).
 * Shows pool utilization, queue depth, error rates, and worker health.
 */
export const getExecutionSystemStatus = async () => {
  const response = await api.get('/assessments/execution/system-status');
  return response.data;
};

/**
 * Get worker health status (admin only).
 */
export const getWorkerHealth = async () => {
  const response = await api.get('/assessments/execution/worker-health');
  return response.data;
};

/**
 * Execution status constants for UI display.
 */
export const EXECUTION_STATUS = {
  QUEUED: { label: 'Queued', color: 'text-blue-600', bg: 'bg-blue-100', icon: 'clock' },
  ASSIGNED: { label: 'Assigned', color: 'text-indigo-600', bg: 'bg-indigo-100', icon: 'loader' },
  RUNNING: { label: 'Running', color: 'text-yellow-600', bg: 'bg-yellow-100', icon: 'play' },
  COMPLETED: { label: 'Completed', color: 'text-green-600', bg: 'bg-green-100', icon: 'check-circle' },
  FAILED: { label: 'Failed', color: 'text-red-600', bg: 'bg-red-100', icon: 'x-circle' },
  TIMEOUT: { label: 'Timed Out', color: 'text-orange-600', bg: 'bg-orange-100', icon: 'alert-triangle' },
  CANCELLED: { label: 'Cancelled', color: 'text-gray-600', bg: 'bg-gray-100', icon: 'x' },
};

export const EXECUTION_RESULT_STATUS = {
  SUCCESS: { label: 'Success', color: 'text-green-600', bg: 'bg-green-100' },
  COMPILE_ERROR: { label: 'Compile Error', color: 'text-red-600', bg: 'bg-red-100' },
  RUNTIME_ERROR: { label: 'Runtime Error', color: 'text-red-600', bg: 'bg-red-100' },
  WRONG_ANSWER: { label: 'Wrong Answer', color: 'text-red-600', bg: 'bg-red-100' },
  TEST_FAILURE: { label: 'Test Failed', color: 'text-red-600', bg: 'bg-red-100' },
  TIMEOUT: { label: 'Time Limit Exceeded', color: 'text-orange-600', bg: 'bg-orange-100' },
  MEMORY_LIMIT: { label: 'Memory Limit Exceeded', color: 'text-orange-600', bg: 'bg-orange-100' },
  WORKER_UNAVAILABLE: { label: 'System Busy', color: 'text-gray-600', bg: 'bg-gray-100' },
  SANDBOX_START_FAILED: { label: 'System Error', color: 'text-gray-600', bg: 'bg-gray-100' },
  SCHEDULER_ERROR: { label: 'System Error', color: 'text-gray-600', bg: 'bg-gray-100' },
  EXECUTION_SERVICE_ERROR: { label: 'System Error', color: 'text-gray-600', bg: 'bg-gray-100' },
  QUEUE_ERROR: { label: 'System Error', color: 'text-gray-600', bg: 'bg-gray-100' },
  SYSTEM_ERROR: { label: 'System Error', color: 'text-gray-600', bg: 'bg-gray-100' },
};

// ─── Finish Assessment ────────────────────────────────────────

// ─── Time Extension ───────────────────────────────────────────

export const grantTimeExtension = async (assessmentId, data) => {
  const response = await api.post(`/assessments/${assessmentId}/time-extension`, data);
  return response.data;
};

export const getTimeExtensions = async (assessmentId, params = {}) => {
  const response = await api.get(`/assessments/${assessmentId}/time-extensions`, {
    params,
  });
  return response.data;
};

// ─── MCQ Answer Save ─────────────────────────────────────────

export const saveMcqAnswer = async (assessmentId, questionId, selectedOption) => {
  const response = await api.post(
    `/assessments/${assessmentId}/questions/${questionId}/mcq-answer`,
    { selectedOption },
  );
  return response.data;
};

// ─── Script (Linux) Answer Save ──────────────────────────────

export const saveScriptAnswer = async (assessmentId, questionId, script) => {
  const response = await api.post(
    `/assessments/${assessmentId}/questions/${questionId}/script-answer`,
    { script },
  );
  return response.data;
};

export const finishAssessment = async (assessmentId, userId, bookmarkedQuestionIds = []) => {
  const response = await api.post(`/assessments/${assessmentId}/finish`, {
    bookmarkedQuestionIds,
  }, {
    params: { userId },
  });
  return response.data;
};

// ─── Results ──────────────────────────────────────────────────

export const getAssessmentResult = async (assessmentId, userId) => {
  const response = await api.get(`/assessments/${assessmentId}/result`, {
    params: { userId },
  });
  return response.data;
};

export const getStudentResultStatus = async (assessmentId, userId) => {
  const response = await api.get(`/assessments/${assessmentId}/result-status`, {
    params: { userId },
  });
  return response.data;
};

export const getAssessmentResults = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/results`);
  return response.data;
};

/** Per-question aggregate: cleared / not cleared / unanswered / cleared percentage. */
export const getQuestionAnalysis = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/question-analysis`);
  return response.data;
};

/** Instructor/admin soft-cancels a student's booking (history preserved). */
export const cancelStudentBooking = async (assessmentId, bookingId) => {
  const response = await api.post(`/assessments/${assessmentId}/bookings/${bookingId}/cancel`);
  return response.data;
};

/** Instructor/admin removes a booking; refused by the API once attempt history exists. */
export const removeStudentBooking = async (assessmentId, bookingId) => {
  const response = await api.delete(`/assessments/${assessmentId}/bookings/${bookingId}`);
  return response.data;
};

export const downloadAssessmentResultsCsv = async (assessmentId, userId) => {
  const response = await api.get(`/assessments/${assessmentId}/results/download`, {
    params: userId ? { userId } : undefined,
    responseType: 'blob',
  });
  return response.data;
};

export const getAssessmentReport = async (assessmentId, userId) => {
  const response = await api.get(`/assessments/${assessmentId}/report`, {
    params: { userId },
  });
  return response.data;
};

// ─── Manual Correction verdicts ──────────────────────────────

export const submitResultVerdict = async (assessmentId, resultId, payload) => {
  const response = await api.post(
    `/assessments/${assessmentId}/results/${resultId}/verdict`,
    payload
  );
  return response.data;
};

// ─── Result Settings (Instructor) ─────────────────────────────

export const getAssessmentResultSettings = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/result-settings`);
  return response.data;
};

export const updateAssessmentResultSettings = async (assessmentId, data) => {
  const response = await api.put(`/assessments/${assessmentId}/result-settings`, data);
  return response.data;
};

// ─── Code Review ──────────────────────────────────────────────

export const requestCodeReview = async (resultId, studentComment) => {
  const response = await api.post('/assessments/review/request', {
    resultId,
    studentComment,
  });
  return response.data;
};

export const submitInstructorFeedback = async ({ resultId, feedback }) => {
  const response = await api.post('/assessments/review/feedback', {
    resultId,
    feedback,
  });
  return response.data;
};

export const getReviewableSubmissions = async () => {
  const response = await api.get('/assessments/review/submissions');
  return response.data;
};

// ─── Constants ────────────────────────────────────────────────

export const ASSESSMENT_STATUS = {
  DRAFT: { label: 'Draft', color: 'text-gray-500', bg: 'bg-gray-100' },
  VALIDATED: { label: 'Validated', color: 'text-gray-600', bg: 'bg-gray-100' },
  PUBLISHED: { label: 'Published', color: 'text-indigo-600', bg: 'bg-indigo-100' },
  SCHEDULED: { label: 'Scheduled', color: 'text-blue-600', bg: 'bg-blue-100' },
  OPEN: { label: 'Open', color: 'text-cyan-600', bg: 'bg-cyan-100' },
  IN_PROGRESS: { label: 'In Progress', color: 'text-yellow-600', bg: 'bg-yellow-100' },
  CLOSED: { label: 'Closed', color: 'text-orange-600', bg: 'bg-orange-100' },
  COMPLETED: { label: 'Completed', color: 'text-green-600', bg: 'bg-green-100' },
  ARCHIVED: { label: 'Archived', color: 'text-gray-400', bg: 'bg-gray-50' },
  CANCELLED: { label: 'Cancelled', color: 'text-red-600', bg: 'bg-red-100' },
};

export const SLOT_STATUS = {
  BOOKED: { label: 'Booked', color: 'text-blue-600', bg: 'bg-blue-100' },
  CONFIRMED: { label: 'Confirmed', color: 'text-green-600', bg: 'bg-green-100' },
  CHECKED_IN: { label: 'Checked In', color: 'text-cyan-600', bg: 'bg-cyan-100' },
  IN_PROGRESS: { label: 'In Progress', color: 'text-yellow-600', bg: 'bg-yellow-100' },
  COMPLETED: { label: 'Completed', color: 'text-gray-600', bg: 'bg-gray-100' },
  EXPIRED: { label: 'Expired', color: 'text-orange-600', bg: 'bg-orange-100' },
  CANCELLED: { label: 'Cancelled', color: 'text-red-600', bg: 'bg-red-100' },
  NO_SHOW: { label: 'No Show', color: 'text-red-700', bg: 'bg-red-50' },
  REJECTED: { label: 'Rejected', color: 'text-red-700', bg: 'bg-red-50' },
};

export const DIFFICULTY_BADGE = {
  EASY: { label: 'Easy', color: 'text-green-400', bg: 'bg-green-500/10', border: 'border-green-500/30' },
  MEDIUM: { label: 'Medium', color: 'text-yellow-400', bg: 'bg-yellow-500/10', border: 'border-yellow-500/30' },
  HARD: { label: 'Hard', color: 'text-red-400', bg: 'bg-red-500/10', border: 'border-red-500/30' },
};

/**
 * Builds the assessment guideline list dynamically from the assessment's type
 * and its proctoring policy, so students only see rules that actually apply
 * (e.g. no "camera is monitored" line for an assessment with webcam monitoring
 * turned off, and no AI rules for a non-AI assessment). Falls back to the
 * application's default policy when the policy is unavailable.
 */
export function buildAssessmentGuidelines(assessment, policy = null) {
  // Merge the raw policy over the application defaults so a missing property
  // never accidentally flips a rule on or off (true → show, false → hide,
  // undefined/null → default policy).
  const p = {
    ...DEFAULT_PROCTORING_POLICY,
    ...(policy || assessment?.proctoringPolicy || {}),
  };
  const cat = (assessment?.category?.name || '').toLowerCase();
  const type = (assessment?.type?.name || '').toLowerCase();
  const isMcq =
    cat.includes('mcq') || cat.includes('objective') || cat.includes('multiple choice')
    || type.includes('mcq') || type.includes('objective') || type.includes('multiple choice');
  const isLinux =
    cat.includes('linux') || type.includes('linux') || type.includes('command line')
    || type.includes('system administration');

  const guidelines = [
    {
      icon: 'timer',
      text: `Timed at ${assessment?.durationMinutes ?? 'the configured'} minutes — auto-submits when time expires.`,
    },
  ];

  if (isMcq) {
    guidelines.push({
      icon: 'check',
      text: 'Select the best answer. Questions marked "Multiple Answer" accept more than one.',
    });
  } else if (isLinux) {
    guidelines.push({
      icon: 'terminal',
      text: 'Complete each task in the Linux terminal. Tasks are graded from the live state of your environment.',
    });
  } else {
    guidelines.push({
      icon: 'code',
      text: 'Write your solution in the editor and run it against the sample inputs before submitting.',
    });
  }

  // Question-flow / delivery rules (shared across AI and non-AI proctoring).
  if (p.oneQuestionAtATimeMode) {
    guidelines.push({ icon: 'arrow-right', text: 'Questions appear one at a time — save your answer before moving on.' });
  }
  if (p.noBackNavigationEnabled) {
    guidelines.push({ icon: 'ban', text: 'You cannot return to previously answered questions.' });
  }
  if (!isMcq && p.hiddenTestCasesEnabled) {
    guidelines.push({ icon: 'flask', text: 'Some questions are graded against hidden test cases too.' });
  }

  // Proctoring / security / media rules — built from the actual policy
  // configuration (AI rules only when AI proctoring is enabled).
  guidelines.push(...buildAssessmentRules(policy || assessment?.proctoringPolicy));

  return guidelines;
}

// ─── Assessment Categories & Types (Admin) ───────────────────────

export const getAssessmentCategories = async () => {
  const response = await api.get('/admin/assessment-categories');
  return response.data;
};

export const getEnabledAssessmentCategories = async () => {
  const response = await api.get('/assessments/categories/enabled');
  return response.data;
};

export const createAssessmentCategory = async (data) => {
  const response = await api.post('/admin/assessment-categories', data);
  return response.data;
};

export const updateAssessmentCategory = async (categoryId, data) => {
  const response = await api.put(`/admin/assessment-categories/${categoryId}`, data);
  return response.data;
};

export const deleteAssessmentCategory = async (categoryId) => {
  const response = await api.delete(`/admin/assessment-categories/${categoryId}`);
  return response.data;
};

export const getAssessmentTypes = async () => {
  const response = await api.get('/admin/assessment-types');
  return response.data;
};

export const getAssessmentTypesByCategory = async (categoryId) => {
  const response = await api.get(`/admin/assessment-categories/${categoryId}/types`);
  return response.data;
};

export const getEnabledAssessmentTypesByCategory = async (categoryId) => {
  const response = await api.get(`/assessments/categories/${categoryId}/types/enabled`);
  return response.data;
};

export const createAssessmentType = async (categoryId, data) => {
  const response = await api.post(`/admin/assessment-categories/${categoryId}/types`, data);
  return response.data;
};

export const updateAssessmentType = async (typeId, data) => {
  const response = await api.put(`/admin/assessment-types/${typeId}`, data);
  return response.data;
};

export const deleteAssessmentType = async (typeId) => {
  const response = await api.delete(`/admin/assessment-types/${typeId}`);
  return response.data;
};

// ─── Instructor Assignments (Admin) ──────────────────────────────

export const getInstructorsWithAssignedTypes = async () => {
  const response = await api.get('/admin/instructors/with-assigned-types');
  return response.data;
};

export const getInstructorAssignedTypes = async (instructorId) => {
  const response = await api.get(`/admin/instructors/${instructorId}/assigned-types`);
  return response.data;
};

export const updateInstructorAssignedTypes = async (instructorId, typeIds) => {
  const response = await api.put(`/admin/instructors/${instructorId}/assigned-types`, { typeIds });
  return response.data;
};

// ─── Linux Assessment Environment ────────────────────────────

export const startLinuxEnvironment = async (assessmentId) => {
  // /start is non-blocking: docker run returns as soon as the container is
  // created and readiness is reported via GET /status (the panel polls it).
  const response = await api.post(`/linux-env/${assessmentId}/start`, null, {
    timeout: 120000,
  });
  return response.data;
};

export const execLinuxCommand = async (assessmentId, command) => {
  const response = await api.post(
    `/linux-env/${assessmentId}/exec`,
    { command },
    { timeout: 120000 },
  );
  return response.data;
};

export const getLinuxEnvironmentStatus = async (assessmentId) => {
  const response = await api.get(`/linux-env/${assessmentId}/status`);
  return response.data;
};

export const stopLinuxEnvironment = async (assessmentId) => {
  const response = await api.post(`/linux-env/${assessmentId}/stop`);
  return response.data;
};

// ─── Linux Marked Sheet (per-assessment marking script) ───────

export const getLinuxMarkedSheet = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/linux-marked-sheet`);
  return response.data;
};

export const updateLinuxMarkedSheet = async (assessmentId, script) => {
  const response = await api.put(`/assessments/${assessmentId}/linux-marked-sheet`, { script });
  return response.data;
};

export const getLinuxProgress = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/linux-progress`);
  return response.data;
};

export const evaluateLinuxProgress = async (assessmentId) => {
  const response = await api.post(`/assessments/${assessmentId}/linux-progress/evaluate`);
  return response.data;
};

/**
 * The student's CURRENT section-wise marks, counts and pass status.
 *
 * Recomputed server-side from persisted answers on every call, using the same scoring the
 * final result persists, so the exam shell never has to estimate marks in the browser.
 */
export const getSectionProgress = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/section-progress`);
  return response.data;
};

// ─── Booking Slots (Student — slot-based system) ──────────

export const getBookableSlots = async (assessmentId, courseId, levelId) => {
  const params = {};
  if (assessmentId) params.assessmentId = assessmentId;
  if (courseId) params.courseId = courseId;
  if (levelId) params.levelId = levelId;
  const response = await api.get('/student/bookings/available', { params });
  return response.data;
};

export const bookBookingSlot = async (slotId, assessmentId) => {
  const response = await api.post('/student/bookings', { slotId, assessmentId });
  return response.data;
};

/** Read-only list of students booked for an assessment (instructor/admin). */
export const getBookedStudents = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/students`);
  return response.data;
};

// ─── Assessment Sections (Multi-Section Architecture) ────────────

/** List all sections for an assessment (admin/instructor). */
export const getAssessmentSections = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/sections`);
  return response.data;
};

/** List only enabled sections for an assessment. */
export const getEnabledAssessmentSections = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/sections/enabled`);
  return response.data;
};

/** Get a single section by ID. */
export const getAssessmentSection = async (assessmentId, sectionId) => {
  const response = await api.get(`/assessments/${assessmentId}/sections/${sectionId}`);
  return response.data;
};

// ── Per-section clock (V070) ──────────────────────────────────────
// The server owns the clock. The client never names the attempt — the backend
// resolves the caller's current attempt from their authenticated identity — and
// never sends a duration. Every response is the server's view of the budget,
// so a tampered client cannot buy extra time.

/** Mark the student as inside a section; starts or continues its clock. */
export const enterAssessmentSection = async (assessmentId, sectionId) => {
  const response = await api.post(`/assessments/${assessmentId}/sections/${sectionId}/time/enter`);
  return response.data;
};

/** Charge elapsed time without changing whether the student is inside the section. */
export const heartbeatAssessmentSection = async (assessmentId, sectionId) => {
  const response = await api.post(`/assessments/${assessmentId}/sections/${sectionId}/time/heartbeat`);
  return response.data;
};

/** Stop the clock. Time already spent is not refunded. */
export const leaveAssessmentSection = async (assessmentId, sectionId) => {
  const response = await api.post(`/assessments/${assessmentId}/sections/${sectionId}/time/leave`);
  return response.data;
};

/** Read-only clock status for one section. Never charges time. */
export const getAssessmentSectionTime = async (assessmentId, sectionId) => {
  const response = await api.get(`/assessments/${assessmentId}/sections/${sectionId}/time`);
  return response.data;
};

/** Every section's clock for the current attempt, ordered by display order. */
export const getAssessmentSectionTimes = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/sections/time`);
  return response.data;
};

/** Create a new section within an assessment. */
export const createAssessmentSection = async (assessmentId, data) => {
  const response = await api.post(`/assessments/${assessmentId}/sections`, data);
  return response.data;
};

/** Update an existing section. */
export const updateAssessmentSection = async (assessmentId, sectionId, data) => {
  const response = await api.put(`/assessments/${assessmentId}/sections/${sectionId}`, data);
  return response.data;
};

/** Delete a section. Questions are detached, not deleted. */
export const deleteAssessmentSection = async (assessmentId, sectionId) => {
  const response = await api.delete(`/assessments/${assessmentId}/sections/${sectionId}`);
  return response.data;
};

/** Reorder sections to compact display_order values. */
export const reorderAssessmentSections = async (assessmentId) => {
  const response = await api.post(`/assessments/${assessmentId}/sections/reorder`);
  return response.data;
};
