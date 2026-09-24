import api from '../../lib/axios';

// ─── Course Management ─────────────────────────────────────

export const getCourse = async (courseId) => {
  const response = await api.get(`/courses/${courseId}`);
  return response.data;
};

// ─── Level Management ──────────────────────────────────────

export const getCourseLevels = async (courseId) => {
  const response = await api.get(`/instructor/levels/courses/${courseId}`);
  return response.data;
};

export const createLevel = async (courseId, data) => {
  const response = await api.post(`/instructor/levels/courses/${courseId}`, data);
  return response.data;
};

export const updateLevel = async (levelId, data) => {
  const response = await api.put(`/instructor/levels/${levelId}`, data);
  return response.data;
};

export const updateLevelStatus = async (levelId, status) => {
  const response = await api.put(`/instructor/levels/${levelId}/status`, { status });
  return response.data;
};

export const deleteLevel = async (levelId) => {
  const response = await api.delete(`/instructor/levels/${levelId}`);
  return response.data;
};

// ─── Level Overall Quiz · Question CRUD ─────────────────────

export const createLevelQuizQuestion = async (levelId, quizId, data) => {
  const response = await api.post(`/instructor/levels/${levelId}/quiz/${quizId}/questions`, data);
  return response.data;
};

export const updateLevelQuizQuestion = async (levelId, quizId, questionId, data) => {
  const response = await api.put(`/instructor/levels/${levelId}/quiz/${quizId}/questions/${questionId}`, data);
  return response.data;
};

export const deleteLevelQuizQuestion = async (levelId, quizId, questionId) => {
  const response = await api.delete(`/instructor/levels/${levelId}/quiz/${quizId}/questions/${questionId}`);
  return response.data;
};

// ─── Student Progress ──────────────────────────────────────

export const getStudentProgress = async (courseId) => {
  const response = await api.get(`/instructor/levels/courses/${courseId}/student-progress`);
  return response.data;
};

// ─── Dashboard Stats ───────────────────────────────────────

export const getDashboardStats = async () => {
  const response = await api.get('/instructor/dashboard/stats');
  return response.data;
};

// ─── Assessment (via existing service) ─────────────────────

export const getAssessmentByLevel = async (levelId) => {
  const response = await api.get(`/assessments/by-level/${levelId}`);
  return response.data;
};
