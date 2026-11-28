import api from '../../lib/axios';

// ─── Course Management ─────────────────────────────────────

export const getAdminCourses = async () => {
  const response = await api.get('/courses');
  return response.data;
};

// ─── Individual booking management ────────────────────────

export const getAdminBookings = async (params = {}) => {
  const response = await api.get('/admin/bookings', { params });
  return response.data;
};

export const createAdminBooking = async (data) => {
  if (
    data?.assessmentId == null || data.assessmentId === ''
    || data?.slotId == null || data.slotId === ''
  ) {
    throw new Error('assessmentId and slotId are required');
  }
  const response = await api.post('/admin/bookings', data);
  return response.data;
};

export const getAdminBooking = async (bookingId) => {
  const response = await api.get(`/admin/bookings/${bookingId}`);
  return response.data;
};

export const getAdminBookingSlot = async (slotId) => {
  const response = await api.get(`/admin/booking-slots/${slotId}`);
  return response.data;
};

export const moveAdminBooking = async (bookingId, slotId) => {
  const response = await api.put(`/admin/bookings/${bookingId}`, { slotId });
  return response.data;
};

export const cancelAdminBooking = async (bookingId) => {
  const response = await api.post(`/admin/bookings/${bookingId}/cancel`);
  return response.data;
};

export const removeAdminBooking = async (bookingId) => {
  const response = await api.delete(`/admin/bookings/${bookingId}`);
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

// ─── Course Image ──────────────────────────────────────────

/** Upload a course image (SVG, PNG, JPEG, GIF, WebP). Max 5 MB. */
export const uploadCourseImage = async (courseId, file) => {
  const formData = new FormData();
  formData.append('file', file);
  const response = await api.post(`/courses/${courseId}/image`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  });
  return response.data;
};

/** Remove the course image. */
export const removeCourseImage = async (courseId) => {
  const response = await api.delete(`/courses/${courseId}/image`);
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

// ─── Dashboard Stats ───────────────────────────────────────

export const getDashboardStats = async () => {
  const response = await api.get('/admin/dashboard/stats');
  return response.data;
};

// ─── Users ─────────────────────────────────────────────────

// NOTE: replaced by the server-side /admin/students pagination below.

// ─── Student Management (Course-Level Progression) ─────────

/** Paginated, server-filtered student list. Filters: courseId, levelId, status. */
export const getStudents = async (params = {}) => {
  const response = await api.get('/admin/students', { params });
  return response.data;
};

export const getStudentDetail = async (studentId) => {
  const response = await api.get(`/admin/students/${studentId}`);
  return response.data;
};

/** Courses a student is enrolled in, with derived completion. */
export const getStudentCourses = async (studentId) => {
  const response = await api.get(`/admin/students/${studentId}/courses`);
  return response.data;
};

/** Levels of a student in a course with canonical + operational status and history. */
export const getStudentCourseLevels = async (studentId, courseId) => {
  const response = await api.get(`/admin/students/${studentId}/courses/${courseId}/levels`);
  return response.data;
};

/** Admin override of a level's canonical progression status. Body { status, reason }. */
export const setStudentLevelStatus = async (studentId, courseId, levelId, data) => {
  const response = await api.patch(`/admin/students/${studentId}/courses/${courseId}/levels/${levelId}/status`, data);
  return response.data;
};

// ─── Venues (Admin) ───────────────────────────────────────

export const getAllVenues = async () => {
  const response = await api.get('/admin/venues');
  return response.data;
};

export const createVenue = async (data) => {
  const response = await api.post('/admin/venues', data);
  return response.data;
};

export const updateVenue = async (id, data) => {
  const response = await api.put(`/admin/venues/${id}`, data);
  return response.data;
};

export const deleteVenue = async (id) => {
  const response = await api.delete(`/admin/venues/${id}`);
  return response.data;
};

// ─── Venue Allocations (Admin) ────────────────────────────

export const getAllocations = async (venueId) => {
  const params = venueId ? { venueId } : {};
  const response = await api.get('/admin/venue-allocations', { params });
  return response.data;
};

export const createAllocation = async (data) => {
  const response = await api.post('/admin/venue-allocations', data);
  return response.data;
};

export const updateAllocation = async (id, data) => {
  const response = await api.put(`/admin/venue-allocations/${id}`, data);
  return response.data;
};

export const deleteAllocation = async (id) => {
  const response = await api.delete(`/admin/venue-allocations/${id}`);
  return response.data;
};

// ─── Allocation Eligibilities (Admin) ──────────────────────

export const getEligibilities = async (allocationId) => {
  const response = await api.get(`/admin/venue-allocations/${allocationId}/eligibilities`);
  return response.data;
};

export const addEligibility = async (allocationId, data) => {
  const response = await api.post(`/admin/venue-allocations/${allocationId}/eligibilities`, data);
  return response.data;
};

export const updateEligibility = async (allocationId, eligibilityId, data) => {
  const response = await api.put(`/admin/venue-allocations/${allocationId}/eligibilities/${eligibilityId}`, data);
  return response.data;
};

export const removeEligibility = async (allocationId, eligibilityId) => {
  const response = await api.delete(`/admin/venue-allocations/${allocationId}/eligibilities/${eligibilityId}`);
  return response.data;
};

// ─── Allocation Schedules (Admin) ─────────────────────────

export const getSchedules = async (allocationId) => {
  const response = await api.get(`/admin/venue-allocations/${allocationId}/schedules`);
  return response.data;
};

export const createSchedule = async (allocationId, data) => {
  const response = await api.post(`/admin/venue-allocations/${allocationId}/schedules`, data);
  return response.data;
};

export const updateSchedule = async (allocationId, scheduleId, data) => {
  const response = await api.put(`/admin/venue-allocations/${allocationId}/schedules/${scheduleId}`, data);
  return response.data;
};

export const deleteSchedule = async (allocationId, scheduleId) => {
  const response = await api.delete(`/admin/venue-allocations/${allocationId}/schedules/${scheduleId}`);
  return response.data;
};

export const regenerateSlots = async (allocationId, scheduleId) => {
  const response = await api.post(`/admin/venue-allocations/${allocationId}/schedules/${scheduleId}/regenerate`);
  return response.data;
};

// ─── Booking Slots (Admin — Primary Booking Entity) ──────

export const getAdminBookingSlots = async (params = {}) => {
  const response = await api.get('/admin/booking-slots', { params });
  return response.data;
};

export const createBookingSlot = async (data) => {
  const response = await api.post('/admin/booking-slots', data);
  return response.data;
};

export const updateBookingSlot = async (slotId, data) => {
  const response = await api.put(`/admin/booking-slots/${slotId}`, data);
  return response.data;
};

export const deleteBookingSlot = async (slotId) => {
  const response = await api.delete(`/admin/booking-slots/${slotId}`);
  return response.data;
};

export const bulkDeleteBookingSlots = async (payload) => {
  const response = await api.post('/admin/booking-slots/bulk-delete', payload);
  return response.data;
};

export const bulkGenerateBookingSlots = async (allocationId, selectedDates, options = {}) => {
  const body = { allocationId };
  if (selectedDates && selectedDates.length > 0) {
    body.selectedDates = selectedDates;
  }
  if (options?.opensAt) {
    body.opensAt = options.opensAt;
  }
  if (options?.closesAt) {
    body.closesAt = options.closesAt;
  }
  const response = await api.post('/admin/booking-slots/bulk-generate', body);
  return response.data;
};

export const getBookingSlotStats = async () => {
  const response = await api.get('/admin/booking-slots/stats');
  return response.data;
};

// ─── Proctoring Evidence Retention ─────────────────────────

/** Current retention policy + what the last cleanup run did (read-only). */
export const getEvidenceCleanupStatus = async () => {
  const response = await api.get('/admin/evidence-cleanup/status');
  return response.data;
};

/**
 * Trigger the evidence cleanup. `dryRun === null` honours the stored dry-run
 * setting; `true` reports what would change and writes nothing.
 */
export const runEvidenceCleanup = async (dryRun) => {
  const response = await api.post(
    '/admin/evidence-cleanup/run',
    dryRun == null ? {} : { dryRun },
  );
  return response.data;
};

/**
 * Truncates the proctoring VIOLATION LOG data.
 *
 * `dryRun: true` reports what would be removed and changes nothing. The
 * per-session durable counters are kept by default (so the report's historical
 * totals stay truthful) unless `resetCounters` is set.
 */
export const purgeViolationLogs = async (options = {}) => {
  const response = await api.post('/admin/violations/purge', options);
  return response.data;
};

// ─── Audit Trail (ADM-03) ──────────────────────────────────
// The Admin UI page that read this trail was removed at the user's request after a
// React #310 render failure. The trail itself is unchanged and remains queryable at
// `GET /api/admin/audit-events`; no frontend consumer calls it today, so the wrapper
// is gone rather than left as dead code.
