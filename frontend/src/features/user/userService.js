import api from '../../lib/axios';

export async function getProfile() {
  const res = await api.get('/profile/me');
  return res.data;
}

export async function updateProfile(data) {
  const res = await api.put('/profile/me', data);
  return res.data;
}

export async function changePassword(currentPassword, newPassword) {
  const res = await api.put('/profile/me/password', { currentPassword, newPassword });
  return res.data;
}

export async function removeAvatar() {
  const res = await api.delete('/profile/me/avatar');
  return res.data;
}

export async function getProfileStats() {
  const res = await api.get('/profile/stats');
  return res.data;
}

// ─── Coding Profiles ────────────────────────────────────────

export async function getCodingProfile() {
  const res = await api.get('/profile/coding');
  return res.data;
}

export async function updateCodingProfile(data) {
  const res = await api.put('/profile/coding', data);
  return res.data;
}

export async function refreshLeetCode() {
  const res = await api.post('/profile/coding/leetcode/refresh');
  return res.data;
}

export async function refreshGitHub() {
  try {
    const res = await api.post('/profile/coding/github/refresh');
    return res.data;
  } catch (error) {
    if (error.response && error.response.status === 429) {
      throw new Error('GitHub API rate limit exceeded. Please try again later.');
    }
    if (error.response && error.response.status === 403) {
      throw new Error('GitHub API access forbidden. Check your GitHub token configuration.');
    }
    throw new Error('Failed to refresh GitHub data. Please try again.');
  }
}

// ─── Dashboards ─────────────────────────────────────────────

export async function getLearningDashboard() {
  const res = await api.get('/profile/dashboard/learning');
  return res.data;
}

export async function getAssessmentDashboard() {
  const res = await api.get('/profile/dashboard/assessment');
  return res.data;
}

export async function getProctoringDashboard() {
  const res = await api.get('/profile/dashboard/proctoring');
  return res.data;
}

export async function getAchievements() {
  const res = await api.get('/profile/dashboard/achievements');
  return res.data;
}

// ─── Sessions ───────────────────────────────────────────────

export async function getActiveSessions() {
  const res = await api.get('/auth/sessions');
  return res.data;
}

export async function logoutAllSessions() {
  const res = await api.post('/auth/sessions/logout-all');
  return res.data;
}
