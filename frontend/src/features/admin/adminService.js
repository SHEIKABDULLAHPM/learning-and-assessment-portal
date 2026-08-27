import api from '../../lib/axios';

// ─── Course Management ─────────────────────────────────────

export const getAdminCourses = async () => {
  const response = await api.get('/courses');
  return response.data;
};

export const getAdminCourse = async (courseId) => {
  const response = await api.get(`/courses/${courseId}`);
  return response.data;
};

export const createCourse = async (data) => {
  const response = await api.post('/courses', data);
  return response.data;
};

export const updateCourse = async (courseId, data) => {
  const response = await api.put(`/courses/${courseId}`, data);
  return response.data;
};

export const deleteCourse = async (courseId) => {
  const response = await api.delete(`/courses/${courseId}`);
  return response.data;
};

// ─── Level Management ──────────────────────────────────────

export const getCourseLevels = async (courseId) => {
  const response = await api.get(`/admin/courses/${courseId}/levels`);
  return response.data;
};

export const createLevel = async (courseId, data) => {
  const response = await api.post(`/admin/courses/${courseId}/levels`, data);
  return response.data;
};

export const updateLevel = async (levelId, data) => {
  const response = await api.put(`/admin/levels/${levelId}`, data);
  return response.data;
};

export const updateLevelStatus = async (levelId, status) => {
  const response = await api.put(`/admin/levels/${levelId}/status`, { status });
  return response.data;
};

export const deleteLevel = async (levelId) => {
  const response = await api.delete(`/admin/levels/${levelId}`);
  return response.data;
};

// ─── Instructor Assignment ─────────────────────────────────

export const getInstructors = async () => {
  const response = await api.get('/admin/instructors');
  return response.data;
};

export const assignCourseToInstructor = async (courseId, instructorId) => {
  const response = await api.put(`/admin/courses/${courseId}/assign`, { instructorId: Number(instructorId) });
  return response.data;
};

export const assignAssessmentToInstructor = async (assessmentId, instructorId) => {
  const response = await api.put(`/admin/assessments/${assessmentId}/assign`, { instructorId: Number(instructorId) });
  return response.data;
};

// ─── Enrollment Management ─────────────────────────────────

export const getCourseEnrollments = async (courseId) => {
  const response = await api.get(`/admin/courses/${courseId}/enrollments`);
  return response.data;
};

export const enrollStudent = async (courseId, studentId) => {
  const response = await api.post(`/admin/courses/${courseId}/enroll/${studentId}`);
  return response.data;
};

export const unenrollStudent = async (courseId, studentId) => {
  const response = await api.delete(`/admin/courses/${courseId}/enroll/${studentId}`);
  return response.data;
};

// ─── Assessment Management ─────────────────────────────────

export const getAllAssessments = async () => {
  const response = await api.get('/assessments');
  return response.data;
};

export const getAssessmentsByCourse = async (courseId) => {
  const response = await api.get(`/assessments/by-course/${courseId}`);
  return response.data;
};

// ─── Dashboard Stats ───────────────────────────────────────

export const getDashboardStats = async () => {
  const response = await api.get('/admin/dashboard/stats');
  return response.data;
};

// ─── Users ─────────────────────────────────────────────────

export const getAllUsers = async (params = {}) => {
  const response = await api.get('/admin/users', { params });
  return response.data;
};
