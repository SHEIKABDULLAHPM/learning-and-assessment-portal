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

/** True for an id that can safely be sent as a query parameter (never a QueryFunctionContext). */
const isFilterId = (value) =>
  typeof value === 'number' || (typeof value === 'string' && value.trim() !== '');

/**
 * The signed-in instructor's own assessments, optionally narrowed to a course/level.
 *
 * Only a real number/string id is ever forwarded as a query parameter: TanStack Query
 * hands a query *context* object to a bare `queryFn: getMyAssessments` reference, and
 * serialising that object into `?courseId=` is exactly how a filter silently breaks.
 */
export const getMyAssessments = async (courseId, levelId) => {
  const params = {};
  if (isFilterId(courseId)) params.courseId = courseId;
  if (isFilterId(levelId)) params.levelId = levelId;
  const response = await api.get('/assessments/mine', { params });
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

export const getAssessmentQuestions = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/questions`);
  return response.data;
};

export const deleteAssessmentQuestion = async (questionId) => {
  const response = await api.delete(`/assessments/questions/${questionId}`);
  return response.data;
};

export const deleteAllAssessmentQuestions = async (assessmentId) => {
  const response = await api.delete(`/assessments/${assessmentId}/questions`);
  return response.data;
};

export const updateAssessmentQuestion = async (questionId, question) => {
  const response = await api.put(`/assessments/questions/${questionId}`, question);
  return response.data;
};

// ─── CSV Bulk Upload ──────────────────────────────────────────

// Validate + preview a CSV upload WITHOUT importing anything. Returns the same
// summary plus a per-row preview (row, question, type, status, error) so the
// instructor can fix errors before confirming the real import.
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
// ─── Student Questions ────────────────────────────────────────

export const getMyAssessmentQuestions = async (assessmentId, userId) => {
  const response = await api.get(`/assessments/${assessmentId}/my-questions`, {
    params: { userId },
  });
  return response.data;
};

// ─── Slot Booking ─────────────────────────────────────────────

// ─── Code Execution ───────────────────────────────────────────

export const runAssessmentCode = async (data) => {
  const response = await api.post('/assessments/run', data);
  return response.data;
};

export const submitAssessmentCode = async (data, options = {}) => {
  if (options.preferAsync) {
    const init = await submitAssessmentCodeAsync(data);
    if (init.status && init.status !== 'QUEUED' && init.status !== 'RUNNING') {
      return init;
    }
    const deadline = Date.now() + 45000;
    while (Date.now() < deadline) {
      await new Promise((r) => setTimeout(r, 1000));
      const current = await getAssessmentSubmissionStatus(data.assessmentId, init.submissionId);
      if (current.status && current.status !== 'QUEUED' && current.status !== 'RUNNING') {
        return current;
      }
    }
    throw new Error('Async code evaluation timed out');
  }
  const response = await api.post('/assessments/submit', data);
  return response.data;
};

export const submitAssessmentCodeAsync = async (data) => {
  const response = await api.post('/assessments/submit-async', data);
  return response.data;
};

export const getAssessmentSubmissionStatus = async (assessmentId, submissionId) => {
  const response = await api.get(`/assessments/${assessmentId}/submissions/${submissionId}/status`);
  return response.data;
};

// ─── Execution Job Status (Async Execution) ───────────────────

/**
 * Get the execution job status for a specific question.
 * Polls the backend for real-time execution status.
 */
/**
 * Get all execution jobs for an assessment attempt.
 */
/**
 * Get execution pool status (for instructors/admins monitoring capacity).
 */
/**
 * Get comprehensive execution system status (admin/instructor).
 * Shows pool utilization, queue depth, error rates, and worker health.
 */
/**
 * Get worker health status (admin only).
 */
/**
 * Execution status constants for UI display.
 */
// ─── Finish Assessment ────────────────────────────────────────

// ─── Time Extension ───────────────────────────────────────────

export const grantTimeExtension = async (assessmentId, data) => {
  const response = await api.post(`/assessments/${assessmentId}/time-extension`, data);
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

/**
 * The student's OWN attempt history for an assessment: every try, its status
 * and the score recorded for it. Until now only the latest result was
 * reachable, so a student who sat the exam several times could not see the
 * earlier attempts.
 */
export const getStudentAttemptHistory = async (assessmentId, userId) => {
  const response = await api.get(
    `/assessments/${assessmentId}/attempts`,
    userId ? { params: { userId } } : undefined,
  );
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

// ─── Category Passing Criteria (Instructor) ──────────────────
// The list returned by the PUT is the COMPLETE desired set: a category omitted
// from `criteria` has its criterion removed. The server validates the values
// (0-100, existing category, no duplicates) and is authoritative.

export const getAssessmentCategoryCriteria = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/category-criteria`);
  return response.data;
};

export const updateAssessmentCategoryCriteria = async (assessmentId, criteria) => {
  const response = await api.put(`/assessments/${assessmentId}/category-criteria`, { criteria });
  return response.data;
};

// ─── Code Review ──────────────────────────────────────────────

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

/**
 * ADM-13: what a category delete would destroy. Deleting a category also deletes its
 * types, drops every instructor assignment to those types and detaches every assessment
 * that used the category or one of them — so the confirmation must state the numbers.
 */
export const getAssessmentCategoryDeleteImpact = async (categoryId) => {
  const response = await api.get(`/admin/assessment-categories/${categoryId}/delete-impact`);
  return response.data;
};

/**
 * @param {number} categoryId
 * @param {boolean} [confirm] the backend refuses an unconfirmed delete with 409 and
 *   repeats the impact in the message, so a scripted caller cannot destroy data blindly.
 */
export const deleteAssessmentCategory = async (categoryId, confirm = false) => {
  const response = await api.delete(`/admin/assessment-categories/${categoryId}`, {
    params: confirm ? { confirm: true } : undefined,
  });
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
  if (
    !Number.isFinite(Number(slotId))
    || !assessmentId
    || Number(slotId) <= 0
  ) {
    throw new Error('slotId and assessmentId are required');
  }
  const response = await api.post('/student/bookings', {
    slotId: Number(slotId),
    assessmentId: assessmentId,
  });
  return response.data;
};

/**
 * Read-only list of slot-booked students, scoped server-side to what the caller owns.
 *
 * Pass NUMERIC ids (or nothing): the backend matches them against the assessment's own
 * course/level foreign keys, so a user-visible title sent here is either a 400 or an
 * empty list. With no ids the view lists every assessment the caller may see.
 */
export const getSlotBookedStudents = async (assessmentId, courseId, levelId) => {
  const params = {};
  if (isFilterId(assessmentId)) params.assessmentId = assessmentId;
  if (isFilterId(courseId)) params.courseId = courseId;
  if (isFilterId(levelId)) params.levelId = levelId;
  const response = await api.get('/assessments/monitoring/slot-booked-students', { params });
  return response.data;
};

// ─── Staff-managed bookings (Live Monitoring → Slot Booked Students) ───────────

/**
 * The slots a student could be booked into for an assessment — their OWN availability
 * query run on their behalf (enrollment, level eligibility, slot eligibility, capacity and
 * overlap all evaluated for that student), so staff are never offered a window the student
 * could not take. Accepts an id or an email: an email is what an instructor has when the
 * student does not hold a booking yet.
 */
export const getAvailableSlotsForBooking = async (assessmentId, { studentId, studentEmail } = {}) => {
  const params = {};
  if (studentId != null) params.studentId = studentId;
  if (studentEmail) params.studentEmail = studentEmail;
  const response = await api.get(`/assessments/${assessmentId}/bookings/available-slots`, { params });
  return response.data;
};

/**
 * Instructor places a booking on a student's behalf. Enrolment, prerequisites, attempt
 * limits, duplicate/overlap rules, eligibility and capacity are the student's own — staff
 * create a booking, they do not bypass the rules that make one legitimate.
 */
export const createBookingForStudent = async (assessmentId, payload) => {
  const response = await api.post(`/assessments/${assessmentId}/bookings`, payload);
  return response.data;
};

/**
 * Move an existing booking onto another slot. Same booking id and same attempt — a move
 * must never read as "cancelled one booking, created another", and both slots' seat
 * counters are recomputed server-side so the released seat is genuinely free.
 */
export const rescheduleBookingForStudent = async (assessmentId, bookingId, slotId) => {
  const response = await api.put(`/assessments/${assessmentId}/bookings/${bookingId}`, { slotId });
  return response.data;
};

/**
 * Course -> level filter options for every Live Monitoring subsection, scoped with the
 * same rule that scopes the rows they filter. Options carry numeric ids only.
 */
export const getBookingFilterOptions = async () => {
  const response = await api.get('/assessments/monitoring/booking-filters');
  return response.data;
};

/**
 * Every result row across the caller's own assessments, narrowed to a course/level scope.
 *
 * Replaces the per-assessment selector on the results subsection: one read returns the
 * same shaped rows the per-assessment screen returns, already scoped server-side by the
 * same ownership rule, so the page never assembles scope from a client-side loop.
 */
export const getScopedResults = async (courseId, levelId) => {
  const params = {};
  if (isFilterId(courseId)) params.courseId = courseId;
  if (isFilterId(levelId)) params.levelId = levelId;
  const response = await api.get('/assessments/monitoring/results', { params });
  return response.data;
};

/**
 * The AI/webcam/screen toggle state for a whole scope in one read.
 *
 * `aiProctoring`/`webcamMonitoring`/`screenMonitoring` are TRI-STATE booleans: `true` =
 * every assessment in scope is on, `false` = every one is off, `null` = empty or mixed
 * scope (the UI must render that as "mixed", not as "off").
 */
export const getScopeProctoringPolicy = async (courseId, levelId) => {
  const params = {};
  if (isFilterId(courseId)) params.courseId = courseId;
  if (isFilterId(levelId)) params.levelId = levelId;
  const response = await api.get('/assessments/monitoring/proctoring-policy/scope', { params });
  return response.data;
};

/** Apply one policy change to every unlocked assessment in a scope. */
export const updateScopeProctoringPolicy = async (courseId, levelId, payload) => {
  const params = {};
  if (isFilterId(courseId)) params.courseId = courseId;
  if (isFilterId(levelId)) params.levelId = levelId;
  const response = await api.put(
    '/assessments/monitoring/proctoring-policy/scope',
    payload,
    { params },
  );
  return response.data;
};

// ─── Attendance (Instructor-marked, replaces student self-declaration) ───

/**
 * The signed-in student's own attendance state for their booked slot.
 *
 * Reading this is what creates the ABSENT record, so the student's first poll makes them
 * visible on the instructor's roll-call as ABSENT rather than absent from it entirely.
 */
export const getMyAssessmentAttendance = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/attendance/my-status`);
  return response.data;
};

/** Instructor roll-call: every booked student for an assessment, ABSENT by default. */
/**
 * Mark one or many seats PRESENT/ABSENT. Accepts a list so a whole lab can be marked in
 * one request when a demonstrator walks a row of seats.
 */
export const markAssessmentAttendance = async (assessmentId, entries) => {
  const response = await api.put(`/assessments/${assessmentId}/attendance`, { entries });
  return response.data;
};

/**
 * Cross-course roll-call: every live seat across every assessment the caller owns,
 * ordered by booked slot start. Read-only — marking still goes through the
 * per-assessment endpoint above, which re-checks ownership per booking.
 */
export const getAttendanceOverview = async (courseId, levelId) => {
  const params = {};
  if (isFilterId(courseId)) params.courseId = courseId;
  if (isFilterId(levelId)) params.levelId = levelId;
  const response = await api.get('/attendance/overview', { params });
  return response.data;
};

// ─── Assessment Sections (Multi-Section Architecture) ────────────

/** List all sections for an assessment (admin/instructor). */
export const getAssessmentSections = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/sections`);
  return response.data;
};

/** List only enabled sections for an assessment. */
/** Get a single section by ID. */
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