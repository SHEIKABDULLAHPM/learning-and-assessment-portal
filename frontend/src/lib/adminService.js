import api from './axios';

export const getUsers = () => api.get('/admin/users');
export const getInstructors = () => api.get('/admin/instructors');
export const updateUser = (userId, data) => api.put(`/admin/users/${userId}`, data);
export const deleteUser = (userId) => api.delete(`/admin/users/${userId}`);

export const assignCourse = (courseId, instructorId) =>
  api.put(`/admin/courses/${courseId}/assign`, { instructorId });

export const assignAssessment = (assessmentId, instructorId) =>
  api.put(`/admin/assessments/${assessmentId}/assign`, { instructorId });

export const getCourseEnrollments = (courseId) => api.get(`/admin/courses/${courseId}/enrollments`);
export const enrollStudent = (courseId, studentId) => api.post(`/admin/courses/${courseId}/enroll/${studentId}`);
export const unenrollStudent = (courseId, studentId) => api.delete(`/admin/courses/${courseId}/enroll/${studentId}`);
