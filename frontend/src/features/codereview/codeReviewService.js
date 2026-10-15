import api from '../../lib/axios';

/**
 * Creates a new code review query from student.
 */
export const createCodeReview = async (payload) => {
  const response = await api.post('/code-reviews', payload);
  return response.data;
};

/**
 * Gets all code review queries submitted by the logged-in student.
 */
export const getStudentCodeReviews = async () => {
  const response = await api.get('/code-reviews/student');
  return response.data;
};

/**
 * Gets all relevant code review queries for the logged-in instructor/admin.
 */
export const getInstructorCodeReviews = async () => {
  const response = await api.get('/code-reviews/instructor');
  return response.data;
};

/**
 * Gets detail of a single code review query by ID, including full message thread.
 */
export const getCodeReviewById = async (id) => {
  const response = await api.get(`/code-reviews/${id}`);
  return response.data;
};

/**
 * Sends a reply message to the code review thread.
 */
export const sendReviewMessage = async (reviewId, payload) => {
  const response = await api.post(`/code-reviews/${reviewId}/messages`, payload);
  return response.data;
};

/**
 * Updates the review query status (OPEN, IN_REVIEW, RESOLVED, CLOSED).
 */
export const updateReviewStatus = async (reviewId, status) => {
  const response = await api.patch(`/code-reviews/${reviewId}/status`, { status });
  return response.data;
};

/**
 * Submits an instructor solution and comments for an eligible student review query.
 */
export const submitInstructorSolution = async (reviewId, payload) => {
  const response = await api.post(`/code-reviews/${reviewId}/solution`, payload);
  return response.data;
};

/**
 * Gets available courses and instructors for the new query form.
 */
export const getCodeReviewOptions = async () => {
  const response = await api.get('/code-reviews/options');
  return response.data;
};

