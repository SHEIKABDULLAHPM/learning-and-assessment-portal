import api from '../../lib/axios';

// ── Admin: Program Outcomes & Bloom Levels (V095) ────────────────────────────

export const getProgramOutcomes = () => api.get('/admin/obe/program-outcomes').then(r => r.data);
export const createProgramOutcome = (data) => api.post('/admin/obe/program-outcomes', data).then(r => r.data);
export const updateProgramOutcome = (poId, data) => api.put(`/admin/obe/program-outcomes/${poId}`, data).then(r => r.data);
export const deleteProgramOutcome = (poId) => api.delete(`/admin/obe/program-outcomes/${poId}`).then(r => r.data);
export const getBloomLevels = () => api.get('/admin/obe/bloom-levels').then(r => r.data);

// ── Instructor: Course OBE (Topics, CLOs, Objectives, Mappings) ──────────────

export const getCourseObeSnapshot = (courseId) =>
  api.get(`/instructor/courses/${courseId}/obe`).then(r => r.data);
export const getCourseProgramOutcomes = (courseId) =>
  api.get(`/instructor/courses/${courseId}/obe/program-outcomes`).then(r => r.data);
export const getCourseBloomLevels = (courseId) =>
  api.get(`/instructor/courses/${courseId}/obe/bloom-levels`).then(r => r.data);

export const createCourseTopic = (courseId, data) =>
  api.post(`/instructor/courses/${courseId}/obe/topics`, data).then(r => r.data);
export const deleteCourseTopic = (courseId, topicId) =>
  api.delete(`/instructor/courses/${courseId}/obe/topics/${topicId}`).then(r => r.data);

export const createCourseClo = (courseId, data) =>
  api.post(`/instructor/courses/${courseId}/obe/clos`, data).then(r => r.data);
export const deleteCourseClo = (courseId, cloId) =>
  api.delete(`/instructor/courses/${courseId}/obe/clos/${cloId}`).then(r => r.data);
export const replaceCloPoMappings = (courseId, cloId, mappings) =>
  api.put(`/instructor/courses/${courseId}/obe/clos/${cloId}/po-mappings`, { mappings }).then(r => r.data);

export const createLearningObjective = (courseId, data) =>
  api.post(`/instructor/courses/${courseId}/obe/objectives`, data).then(r => r.data);
export const deleteLearningObjective = (courseId, objectiveId) =>
  api.delete(`/instructor/courses/${courseId}/obe/objectives/${objectiveId}`).then(r => r.data);
export const replaceObjectiveCloMappings = (courseId, objectiveId, cloIds) =>
  api.put(`/instructor/courses/${courseId}/obe/objectives/${objectiveId}/clo-mappings`, { cloIds }).then(r => r.data);

// ── Instructor: Assessment Question Tagging, Blueprint & Attainment ──────────

export const listAssessmentQuestionObjectives = (assessmentId) =>
  api.get(`/instructor/assessments/${assessmentId}/obe/questions/objectives`).then(r => r.data);
export const replaceQuestionObjectives = (assessmentId, questionId, objectiveIds) =>
  api.put(`/instructor/assessments/${assessmentId}/obe/questions/${questionId}/objectives`, { objectiveIds }).then(r => r.data);

export const listBlueprints = (assessmentId) =>
  api.get(`/instructor/assessments/${assessmentId}/obe/blueprints`).then(r => r.data);
export const createBlueprint = (assessmentId, data) =>
  api.post(`/instructor/assessments/${assessmentId}/obe/blueprints`, data).then(r => r.data);
export const updateBlueprint = (assessmentId, blueprintId, data) =>
  api.put(`/instructor/assessments/${assessmentId}/obe/blueprints/${blueprintId}`, data).then(r => r.data);
export const deleteBlueprint = (assessmentId, blueprintId) =>
  api.delete(`/instructor/assessments/${assessmentId}/obe/blueprints/${blueprintId}`).then(r => r.data);
export const validateBlueprintPayload = (assessmentId, data) =>
  api.post(`/instructor/assessments/${assessmentId}/obe/blueprints/validate`, data).then(r => r.data);
export const activateBlueprint = (assessmentId, blueprintId) =>
  api.post(`/instructor/assessments/${assessmentId}/obe/blueprints/${blueprintId}/activate`).then(r => r.data);
export const archiveBlueprint = (assessmentId, blueprintId) =>
  api.post(`/instructor/assessments/${assessmentId}/obe/blueprints/${blueprintId}/archive`).then(r => r.data);
export const getAssessmentAttainment = (assessmentId) =>
  api.get(`/instructor/assessments/${assessmentId}/obe/attainment`).then(r => r.data);
export const getBlueprintCompliance = (assessmentId) =>
  api.get(`/instructor/assessments/${assessmentId}/obe/compliance`).then(r => r.data);

// ── Unified Analytics ────────────────────────────────────────────────────────

export const getStudentAnalyticsOverview = () =>
  api.get('/student/analytics/overview').then(r => r.data);
export const getInstructorAnalyticsOverview = () =>
  api.get('/instructor/analytics/overview').then(r => r.data);
export const getAdminAnalyticsOverview = () =>
  api.get('/admin/analytics/overview').then(r => r.data);

// ── Evaluation Rubrics & Audited Score Corrections ───────────────────────────

export const getRubricScores = (assessmentId, attemptId) =>
  api.get(`/instructor/assessments/${assessmentId}/attempts/${attemptId}/rubric-scores`).then(r => r.data);
export const saveRubricScore = (assessmentId, attemptId, questionId, data) =>
  api.put(`/instructor/assessments/${assessmentId}/attempts/${attemptId}/questions/${questionId}/rubric-score`, data).then(r => r.data);
export const correctResultScore = (assessmentId, resultId, data) =>
  api.post(`/instructor/assessments/${assessmentId}/results/${resultId}/correction`, data).then(r => r.data);
export const getResultCorrections = (assessmentId, resultId) =>
  api.get(`/instructor/assessments/${assessmentId}/results/${resultId}/corrections`).then(r => r.data);

