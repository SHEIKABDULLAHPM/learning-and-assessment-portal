import api from "../../lib/axios";

/** True for an id that can safely be sent as a query parameter (never a QueryFunctionContext). */
const isFilterId = (value) =>
  typeof value === "number" || (typeof value === "string" && value.trim() !== "");

// ─── Session Lifecycle ────────────────────────────────────────

export const startProctoringSession = async (assessmentId, media = {}) => {
  const parsedAssessmentId = Number(assessmentId);
  const parsedStudentId =
    media.studentId != null ? Number(media.studentId) : null;

  if (!Number.isFinite(parsedAssessmentId) || parsedAssessmentId <= 0) {
    throw new Error(
      "Invalid assessmentId. Please reopen the assessment and retry setup.",
    );
  }

  if (
    parsedStudentId != null &&
    (!Number.isFinite(parsedStudentId) || parsedStudentId <= 0)
  ) {
    throw new Error(
      "Invalid studentId in session context. Please re-login and retry.",
    );
  }

  const response = await api.post("/proctoring/sessions/start", {
    assessmentId: parsedAssessmentId,
    studentId: parsedStudentId,
    webcamReady: media.webcamReady,
    screenReady: media.screenReady,
    deviceHash: media.deviceHash,
    userAgent: media.userAgent,
    platform: media.platform,
    screenResolution: media.screenResolution,
    timezone: media.timezone,
  });
  return response.data;
};

export const startProctoringExam = async (sessionId) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/start-exam`,
  );
  return response.data;
};

/**
 * Ends a proctoring session from the student's own client.
 *
 * `reason` is what tells the backend WHICH of the three end flows this is:
 * - `SUBMITTED` — the normal finish, the attempt is graded (session COMPLETED);
 * - `MANUAL_EXIT` — the student confirmed the exit popup mid-exam, so the
 *   configured assessment rules apply (attempt closed, auto-submit when enabled);
 * - omitted — legacy callers, unchanged behaviour.
 */
export const endProctoringSession = async (sessionId, reason) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/end`, reason
    ? { reason }
    : {});
  return response.data;
};

// ─── Session Status ───────────────────────────────────────────

export const getSessionStatus = async (sessionId) => {
  const response = await api.get(`/proctoring/sessions/${sessionId}/status`);
  return response.data;
};

export const getMyActiveSession = async (assessmentId) => {
  const response = await api.get(`/proctoring/sessions/my-active`, {
    params: { assessmentId },
  });
  return response.data;
};

export const getProctoringIntegrationHealth = async () => {
  const response = await api.get("/proctoring/integration/health");
  return response.data;
};

// ─── Frame / Face Analysis ────────────────────────────────────

export const registerFace = async (sessionId, frameBase64) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/register-face`,
    {
      frameBase64,
    },
  );
  return response.data;
};

export const analyzeFrame = async (
  sessionId,
  sessionToken,
  frameBase64,
  frameId,
  clientTimestamp,
) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/analyze-frame`,
    {
      frameBase64,
      frameId,
      clientTimestamp: String(clientTimestamp),
    },
    {
      headers: { "X-Session-Token": sessionToken },
    },
  );
  return response.data;
};

export const analyzeAudio = async (
  sessionId,
  sessionToken,
  audioBase64,
  chunkId,
  clientTimestamp,
  sampleRate = 16000,
) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/analyze-audio`,
    {
      audioBase64,
      chunkId,
      clientTimestamp: String(clientTimestamp),
      sampleRate: Number(sampleRate) || 16000,
    },
    {
      headers: { "X-Session-Token": sessionToken },
    },
  );
  return response.data;
};

export const updateMediaStatus = async (sessionId, payload, sessionToken) => {
  const config = sessionToken
    ? { headers: { "X-Session-Token": sessionToken } }
    : {};
  const response = await api.patch(
    `/proctoring/sessions/${sessionId}/media-status`,
    payload,
    config,
  );
  return response.data;
};

// ─── Faculty / Instructor ─────────────────────────────────────

/**
 * Rejects a candidate who is already sitting in a live exam (misconduct).
 *
 * This is NOT an approval step: a student's eligibility to launch is decided by
 * the attendance roll call under Live Monitoring -> Assessment Attendances.
 */
export const rejectCandidate = async (sessionId, reason) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/reject`, {
    reason,
  });
  return response.data;
};

export const getMonitorSessions = async (assessmentId, courseId, levelId) => {
  const params = {};
  if (isFilterId(assessmentId)) params.assessmentId = assessmentId;
  if (isFilterId(courseId)) params.courseId = courseId;
  if (isFilterId(levelId)) params.levelId = levelId;
  const response = await api.get("/proctoring/sessions/monitor", { params });
  return response.data;
};

export const warnStudent = async (sessionId, message) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/warn`,
    null,
    {
      params: { message: message || 'Warning from faculty' },
    },
  );
  return response.data;
};

export const terminateSession = async (sessionId) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/terminate`,
  );
  return response.data;
};

export const flagSession = async (sessionId, reason) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/flag`, {
    reason,
  });
  return response.data;
};

export const markSessionInvalid = async (sessionId) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/mark-invalid`,
  );
  return response.data;
};



export const isStudentBlockedForAssessment = async (assessmentId) => {
  const response = await api.get(
    `/proctoring/assessments/${assessmentId}/blocked`,
  );
  return response.data;
};

export const overrideSession = async (sessionId, reason) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/override`,
    {
      reason,
    },
  );
  return response.data;
};

// ─── Logs / Violations ────────────────────────────────────────

export const reportViolation = async (data, sessionToken) => {
  const requestConfig = sessionToken
    ? { headers: { "X-Session-Token": sessionToken } }
    : undefined;
  const response = await api.post(
    "/proctoring/violations/report",
    data,
    requestConfig,
  );
  return response.data;
};

export const getSessionLogs = async (sessionId) => {
  const response = await api.get(`/proctoring/sessions/${sessionId}/logs`);
  return response.data;
};

export const getAssessmentLogs = async (assessmentId) => {
  const response = await api.get(
    `/proctoring/assessments/${assessmentId}/logs`,
  );
  return response.data;
};

export const getAllAssessmentLogs = async (courseId, levelId) => {
  const params = {};
  if (isFilterId(courseId)) params.courseId = courseId;
  if (isFilterId(levelId)) params.levelId = levelId;
  const response = await api.get('/proctoring/assessments/all/logs', { params });
  return response.data;
};

export const getAssessmentSummary = async (assessmentId, resumableOnly = false) => {
  const params = resumableOnly ? { resumableOnly: true } : {};
  const response = await api.get(
    `/proctoring/assessments/${assessmentId}/summary`,
    { params },
  );
  return response.data;
};

export const getAllAssessmentSummary = async (courseId, levelId, resumableOnly = false) => {
  const params = {};
  if (isFilterId(courseId)) params.courseId = courseId;
  if (isFilterId(levelId)) params.levelId = levelId;
  if (resumableOnly) params.resumableOnly = true;
  const response = await api.get('/proctoring/assessments/all/summary', { params });
  return response.data;
};

export const heartbeat = async (sessionId, sessionToken, payload = {}) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/heartbeat`,
    payload,
    { headers: { "X-Session-Token": sessionToken } },
  );
  return response.data;
};

export const getLatestFrame = async (sessionId) => {
  const response = await api.get(
    `/proctoring/sessions/${sessionId}/latest-frame`,
  );
  return response.data;
};
