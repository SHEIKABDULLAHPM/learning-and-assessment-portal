import api from '../../lib/axios';

// ─── Course Management ─────────────────────────────────────

export const getMyCourses = async () => {
  const response = await api.get('/courses/mine');
  return response.data;
};

export const getCourse = async (courseId) => {
  const response = await api.get(`/courses/${courseId}`);
  return response.data;
};

export const getCourseModules = async (courseId) => {
  const response = await api.get(`/courses/${courseId}/modules`);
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

// ─── Student Progress ──────────────────────────────────────

export const getStudentProgress = async (courseId) => {
  const response = await api.get(`/instructor/levels/courses/${courseId}/student-progress`);
  return response.data;
};

// ─── Reattempt Requests ────────────────────────────────────

export const getReattemptRequests = async (courseId) => {
  const response = await api.get(`/instructor/levels/courses/${courseId}/reattempt-requests`);
  return response.data;
};

export const reviewReattemptRequest = async (requestId, approved, comment) => {
  const response = await api.post(`/instructor/levels/reattempt-requests/${requestId}/review`, {
    approved,
    comment,
  });
  return response.data;
};

// ─── Dashboard Stats ───────────────────────────────────────

export const getDashboardStats = async () => {
  const response = await api.get('/instructor/dashboard/stats');
  return response.data;
};

// ─── Assessment (via existing service) ─────────────────────

export const getAssessmentsByCourse = async (courseId) => {
  const response = await api.get(`/assessments/by-course/${courseId}`);
  return response.data;
};

export const getAssessmentByLevel = async (levelId) => {
  const response = await api.get(`/assessments/by-level/${levelId}`);
  return response.data;
};

export const ensureAssessmentForCourse = async (courseId) => {
  const response = await api.post(`/assessments/ensure-for-course/${courseId}`);
  return response.data;
};
