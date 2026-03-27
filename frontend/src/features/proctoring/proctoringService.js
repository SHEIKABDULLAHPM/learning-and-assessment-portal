<<<<<<< Updated upstream
import api from '../../lib/axios';

// ─── Session Lifecycle ────────────────────────────────────────

export const startProctoringSession = async (assessmentId, media = {}) => {
  const parsedAssessmentId = Number(assessmentId);
  const parsedStudentId = media.studentId != null ? Number(media.studentId) : null;

  if (!Number.isFinite(parsedAssessmentId) || parsedAssessmentId <= 0) {
    throw new Error('Invalid assessmentId. Please reopen the assessment and retry setup.');
  }

  if (parsedStudentId != null && (!Number.isFinite(parsedStudentId) || parsedStudentId <= 0)) {
    throw new Error('Invalid studentId in session context. Please re-login and retry.');
  }

  const response = await api.post('/proctoring/sessions/start', {
    assessmentId: parsedAssessmentId,
    studentId: parsedStudentId,
    webcamReady: media.webcamReady,
    screenReady: media.screenReady,
  });
  return response.data;
};

export const startApprovedSession = async (sessionId) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/start-exam`);
  return response.data;
};

export const endProctoringSession = async (sessionId) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/end`);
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

// ─── Frame / Face Analysis ────────────────────────────────────

export const registerFace = async (sessionId, frameBase64) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/register-face`, {
    frameBase64,
  });
  return response.data;
};

export const analyzeFrame = async (sessionId, sessionToken, frameBase64, frameId, clientTimestamp) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/analyze-frame`,
    {
      frameBase64,
      frameId,
      clientTimestamp: String(clientTimestamp),
    },
    {
      headers: { 'X-Session-Token': sessionToken },
    }
  );
  return response.data;
};

export const analyzeAudio = async (sessionId, sessionToken, audioBase64, chunkId, clientTimestamp) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/analyze-audio`,
    {
      audioBase64,
      chunkId,
      clientTimestamp: String(clientTimestamp),
    },
    {
      headers: { 'X-Session-Token': sessionToken },
    }
  );
  return response.data;
};

export const updateMediaStatus = async (sessionId, payload) => {
  const response = await api.patch(`/proctoring/sessions/${sessionId}/media-status`, payload);
  return response.data;
};

// ─── Faculty / Instructor ─────────────────────────────────────

export const getPendingSessions = async (assessmentId) => {
  const response = await api.get('/proctoring/sessions/pending', {
    params: { assessmentId },
  });
  return response.data;
};

export const approveSession = async (sessionId) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/approve`);
  return response.data;
};

export const rejectSession = async (sessionId, reason) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/reject`, { reason });
  return response.data;
};

export const getMonitorSessions = async (assessmentId) => {
  const response = await api.get('/proctoring/sessions/monitor', {
    params: { assessmentId },
  });
  return response.data;
};

export const warnStudent = async (sessionId, message) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/warn`, null, {
    params: { message },
  });
  return response.data;
};

export const terminateSession = async (sessionId) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/terminate`);
  return response.data;
};

export const flagSession = async (sessionId, reason) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/flag`, { reason });
  return response.data;
};

export const markSessionInvalid = async (sessionId) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/mark-invalid`);
  return response.data;
};

// ─── Logs / Violations ────────────────────────────────────────

export const reportViolation = async (data) => {
  const response = await api.post('/proctoring/violations/report', data);
  return response.data;
};

export const getSessionLogs = async (sessionId) => {
  const response = await api.get(`/proctoring/sessions/${sessionId}/logs`);
  return response.data;
};

export const getAssessmentLogs = async (assessmentId) => {
  const response = await api.get(`/proctoring/assessments/${assessmentId}/logs`);
  return response.data;
};

export const getAssessmentSummary = async (assessmentId) => {
  const response = await api.get(`/proctoring/assessments/${assessmentId}/summary`);
  return response.data;
};

// ─── Live Frame Feeds (Faculty Dashboard) ─────────────────────

export const getLatestFrame = async (sessionId) => {
  const response = await api.get(`/proctoring/sessions/${sessionId}/latest-frame`);
  return response.data;
};

export const heartbeat = async (sessionId, sessionToken, payload = {}) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/heartbeat`,
    payload,
    { headers: { 'X-Session-Token': sessionToken } }
  );
  return response.data;
};
=======
import api from '../../lib/axios';

// ─── Session Lifecycle ────────────────────────────────────────

export const startProctoringSession = async (assessmentId, media = {}) => {
  const parsedAssessmentId = Number(assessmentId);
  const parsedStudentId = media.studentId != null ? Number(media.studentId) : null;

  if (!Number.isFinite(parsedAssessmentId) || parsedAssessmentId <= 0) {
    throw new Error('Invalid assessmentId. Please reopen the assessment and retry setup.');
  }

  if (parsedStudentId != null && (!Number.isFinite(parsedStudentId) || parsedStudentId <= 0)) {
    throw new Error('Invalid studentId in session context. Please re-login and retry.');
  }

  const response = await api.post('/proctoring/sessions/start', {
    assessmentId: parsedAssessmentId,
    studentId: parsedStudentId,
    webcamReady: media.webcamReady,
    screenReady: media.screenReady,
  });
  return response.data;
};

export const startApprovedSession = async (sessionId) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/start-exam`);
  return response.data;
};

export const endProctoringSession = async (sessionId) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/end`);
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

// ─── Frame / Face Analysis ────────────────────────────────────

export const registerFace = async (sessionId, frameBase64) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/register-face`, {
    frameBase64,
  });
  return response.data;
};

export const analyzeFrame = async (sessionId, sessionToken, frameBase64, frameId, clientTimestamp) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/analyze-frame`,
    {
      frameBase64,
      frameId,
      clientTimestamp: String(clientTimestamp),
    },
    {
      headers: { 'X-Session-Token': sessionToken },
    }
  );
  return response.data;
};

export const analyzeAudio = async (sessionId, sessionToken, audioBase64, chunkId, clientTimestamp) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/analyze-audio`,
    {
      audioBase64,
      chunkId,
      clientTimestamp: String(clientTimestamp),
    },
    {
      headers: { 'X-Session-Token': sessionToken },
    }
  );
  return response.data;
};

export const updateMediaStatus = async (sessionId, payload) => {
  const response = await api.patch(`/proctoring/sessions/${sessionId}/media-status`, payload);
  return response.data;
};

// ─── Faculty / Instructor ─────────────────────────────────────

export const getPendingSessions = async (assessmentId) => {
  const response = await api.get('/proctoring/sessions/pending', {
    params: { assessmentId },
  });
  return response.data;
};

export const approveSession = async (sessionId) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/approve`);
  return response.data;
};

export const rejectSession = async (sessionId, reason) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/reject`, { reason });
  return response.data;
};

export const getMonitorSessions = async (assessmentId) => {
  const response = await api.get('/proctoring/sessions/monitor', {
    params: { assessmentId },
  });
  return response.data;
};

export const warnStudent = async (sessionId, message) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/warn`, null, {
    params: { message },
  });
  return response.data;
};

export const terminateSession = async (sessionId) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/terminate`);
  return response.data;
};

export const flagSession = async (sessionId, reason) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/flag`, { reason });
  return response.data;
};

export const markSessionInvalid = async (sessionId) => {
  const response = await api.post(`/proctoring/sessions/${sessionId}/mark-invalid`);
  return response.data;
};

// ─── Logs / Violations ────────────────────────────────────────

export const reportViolation = async (data) => {
  const response = await api.post('/proctoring/violations/report', data);
  return response.data;
};

export const getSessionLogs = async (sessionId) => {
  const response = await api.get(`/proctoring/sessions/${sessionId}/logs`);
  return response.data;
};

export const getAssessmentLogs = async (assessmentId) => {
  const response = await api.get(`/proctoring/assessments/${assessmentId}/logs`);
  return response.data;
};

export const getAssessmentSummary = async (assessmentId) => {
  const response = await api.get(`/proctoring/assessments/${assessmentId}/summary`);
  return response.data;
};

// ─── Live Frame Feeds (Faculty Dashboard) ─────────────────────

export const getLatestFrame = async (sessionId) => {
  const response = await api.get(`/proctoring/sessions/${sessionId}/latest-frame`);
  return response.data;
};

export const heartbeat = async (sessionId, sessionToken, payload = {}) => {
  const response = await api.post(
    `/proctoring/sessions/${sessionId}/heartbeat`,
    payload,
    { headers: { 'X-Session-Token': sessionToken } }
  );
  return response.data;
};
>>>>>>> Stashed changes
