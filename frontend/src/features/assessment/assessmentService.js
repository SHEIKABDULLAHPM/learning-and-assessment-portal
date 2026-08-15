import api from '../../lib/axios';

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

export const getAssessmentByCourse = async (courseId) => {
  const response = await api.get(`/assessments/by-course/${courseId}`);
  return response.data;
};

export const ensureAssessmentForCourse = async (courseId) => {
  const response = await api.post(`/assessments/ensure-for-course/${courseId}`);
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

export const ASSESSMENT_QUESTION_CSV_HEADERS = [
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
  'Question',
  'Code',
  'Option 1',
  'Option 2',
  'Option 3',
  'Option 4',
  'Option 5',
  'Answer',
];

export const MCQ_QUESTION_SAMPLE_ROW = [
  'Which command prints the current working directory?',
  '',
  'pwd',
  'cd',
  'ls',
  'mkdir',
  'cat',
  'pwd',
];

export const LINUX_QUESTION_CSV_HEADERS = [
  'Title (Required)',
  'Description',
  'Difficulty (Easy/medium/Hard)',
  'Marks (Number)',
];

export const LINUX_QUESTION_SAMPLE_ROW = [
  'Find large log files',
  'Write a command that lists the five largest files under /var/log.',
  'Medium',
  '5',
];

export const ASSESSMENT_QUESTION_SAMPLE_ROW = [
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

/**
 * Download the bulk-upload CSV template for the given question type.
 * @param {'coding'|'mcq'|'linux'} mode - defaults to 'coding'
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

export const getSlotSchedule = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/slot-schedule`);
  return response.data;
};

export const bookSlot = async (assessmentId, userId, slotPayload) => {
  const response = await api.post(`/assessments/${assessmentId}/book`, slotPayload, {
    params: { userId },
  });
  return response.data;
};

export const getMySlots = async (userId) => {
  const response = await api.get('/assessments/my-slots', {
    params: { userId },
  });
  return response.data;
};

export const getAssessmentSlots = async (assessmentId, filters = {}) => {
  const response = await api.get(`/assessments/${assessmentId}/slots`, {
    params: filters,
  });
  return response.data;
};

export const createAssessmentSlot = async (assessmentId, data) => {
  const response = await api.post(`/assessments/${assessmentId}/slots`, data);
  return response.data;
};

export const updateAssessmentSlot = async (slotId, data) => {
  const response = await api.put(`/assessments/slots/${slotId}`, data);
  return response.data;
};

export const deleteAssessmentSlot = async (slotId) => {
  const response = await api.delete(`/assessments/slots/${slotId}`);
  return response.data;
};

export const deleteAllAssessmentSlots = async (assessmentId) => {
  const response = await api.delete(`/assessments/${assessmentId}/slots`);
  return response.data;
};

// ─── Code Execution ───────────────────────────────────────────

export const runAssessmentCode = async (data) => {
  const response = await api.post('/assessments/run', data);
  return response.data;
};

export const submitAssessmentCode = async (data) => {
  const response = await api.post('/assessments/submit', data);
  return response.data;
};

// ─── Finish Assessment ────────────────────────────────────────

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

export const finishAssessment = async (assessmentId, userId) => {
  const response = await api.post(`/assessments/${assessmentId}/finish`, null, {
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

export const getMyResults = async (userId) => {
  const response = await api.get('/assessments/my-results', {
    params: { userId },
  });
  return response.data;
};

export const getAssessmentResults = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/results`);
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

// ─── Result Settings (Instructor) ─────────────────────────────

export const getAssessmentResultSettings = async (assessmentId) => {
  const response = await api.get(`/assessments/${assessmentId}/result-settings`);
  return response.data;
};

export const updateAssessmentResultSettings = async (assessmentId, data) => {
  const response = await api.put(`/assessments/${assessmentId}/result-settings`, data);
  return response.data;
};

export const publishAssessmentResult = async (assessmentId, userId, published = true) => {
  const response = await api.post(`/assessments/${assessmentId}/result/publish`, null, {
    params: { userId, published },
  });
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
  SCHEDULED: { label: 'Scheduled', color: 'text-blue-600', bg: 'bg-blue-100' },
  IN_PROGRESS: { label: 'In Progress', color: 'text-yellow-600', bg: 'bg-yellow-100' },
  COMPLETED: { label: 'Completed', color: 'text-green-600', bg: 'bg-green-100' },
  CANCELLED: { label: 'Cancelled', color: 'text-red-600', bg: 'bg-red-100' },
};

export const SLOT_STATUS = {
  BOOKED: { label: 'Booked', color: 'text-blue-600', bg: 'bg-blue-100' },
  CONFIRMED: { label: 'Confirmed', color: 'text-green-600', bg: 'bg-green-100' },
  IN_PROGRESS: { label: 'In Progress', color: 'text-yellow-600', bg: 'bg-yellow-100' },
  COMPLETED: { label: 'Completed', color: 'text-gray-600', bg: 'bg-gray-100' },
  CANCELLED: { label: 'Cancelled', color: 'text-red-600', bg: 'bg-red-100' },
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
 * turned off). Falls back to a safe baseline when the policy is unavailable.
 */
export function buildAssessmentGuidelines(assessment, policy = null) {
  const p = policy || assessment?.proctoringPolicy || {};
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
      icon: '⏱️',
      text: `The assessment is timed at ${assessment?.durationMinutes ?? 'the configured'} minutes. The timer starts once you begin and the exam auto-submits when time expires.`,
    },
  ];

  if (isMcq) {
    guidelines.push({
      icon: '☑️',
      text: 'Select the best answer for each question. Questions marked "Multiple Answer" allow more than one selection.',
    });
  } else if (isLinux) {
    guidelines.push({
      icon: '💻',
      text: 'Complete each task in the Linux terminal workspace. Tasks are auto-graded from the actual state of your environment.',
    });
  } else {
    guidelines.push({
      icon: '🧩',
      text: 'Write your solution in the code editor. Use Run to test against the sample inputs before submitting.',
    });
  }

  const flag = (value, defaultsTo = false) => (p[value] ?? defaultsTo) === true;

  if (flag('tabSwitchDetectionEnabled', true)) {
    guidelines.push({ icon: '🖥️', text: 'Do not switch browser tabs during the assessment. Tab switching is monitored and flagged.' });
  }
  if (!flag('copyPasteAllowed')) {
    guidelines.push({ icon: '📋', text: 'Copy and paste is disabled throughout the exam.' });
  }
  if (flag('screenMonitoring', true)) {
    guidelines.push({ icon: '👁️', text: 'Screen activity is continuously monitored.' });
  }
  if (flag('webcamMonitoring', true)) {
    guidelines.push({
      icon: '📷',
      text: `Camera monitoring is enabled during the assessment${flag('webcamRequired', true) ? '. A working webcam is required' : ''}.`,
    });
  }
  if (flag('audioMonitoring', true)) {
    guidelines.push({ icon: '🎙️', text: 'Audio is monitored during the assessment.' });
  }
  if (flag('identityVerification', true) || flag('continuousIdentityVerification', true)) {
    guidelines.push({ icon: '🪪', text: 'Your identity is verified against your profile photo before and continuously during the exam.' });
  }
  if (flag('multipleFaceDetection', true)) {
    guidelines.push({ icon: '👥', text: 'Only one person may appear in the camera frame at any time.' });
  }
  if (flag('mobilePhoneDetection', true) || flag('prohibitedObjectDetection', true)) {
    guidelines.push({ icon: '📵', text: 'Use of mobile phones, books, notes or other unauthorized materials is monitored and flagged.' });
  }
  if (flag('fullscreenRequired', true)) {
    guidelines.push({ icon: '🔒', text: 'The exam runs in full-screen mode. Exiting fullscreen is flagged.' });
  }
  if (flag('rightClickDisabled', true)) {
    guidelines.push({ icon: '🖱️', text: 'Right-click is disabled during the assessment.' });
  }
  if (flag('keyboardBlockingEnabled', true)) {
    guidelines.push({ icon: '⌨️', text: 'Keyboard shortcuts are restricted during the exam.' });
  }
  if (flag('textSelectionDisabled', true)) {
    guidelines.push({ icon: '✂️', text: 'Text selection is disabled during the assessment.' });
  }
  if (flag('singleDeviceLogin', true)) {
    guidelines.push({ icon: '📱', text: 'Only one device/session is allowed at a time for this assessment.' });
  }
  if (flag('oneQuestionAtATimeMode')) {
    guidelines.push({ icon: '➡️', text: 'Questions are shown one at a time. You must save your answer before moving to the next question.' });
  }
  if (flag('noBackNavigationEnabled')) {
    guidelines.push({ icon: '🚫', text: 'You cannot navigate back to previously answered questions.' });
  }
  if (flag('disconnectAutoSubmit', true)) {
    guidelines.push({ icon: '⚠️', text: 'If your connection drops, your work so far is auto-submitted.' });
  }
  if (!isMcq && flag('hiddenTestCasesEnabled', true)) {
    guidelines.push({ icon: '🧪', text: 'Some questions are graded against hidden test cases in addition to the visible ones.' });
  }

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
