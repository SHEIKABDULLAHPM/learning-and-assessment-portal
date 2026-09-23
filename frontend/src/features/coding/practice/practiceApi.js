import api from '../../../lib/axios';

const PRACTICE_PROBLEMS_BASE_PATH = '/practice-problems';

export const getPracticeProblems = async () => {
  const response = await api.get(PRACTICE_PROBLEMS_BASE_PATH);
  return response.data;
};

export const getPracticeProblem = async (problemId) => {
  const response = await api.get(`${PRACTICE_PROBLEMS_BASE_PATH}/${problemId}`);
  return response.data;
};

export const runPracticeSolution = async (problemId, sourceCode, language = 'java', stdin = '') => {
  const response = await api.post(`${PRACTICE_PROBLEMS_BASE_PATH}/${problemId}/run`, {
    sourceCode,
    language,
    stdin,
  });
  return response.data;
};

export const submitPracticeSolution = async (problemId, sourceCode, language = 'java') => {
  const response = await api.post(`${PRACTICE_PROBLEMS_BASE_PATH}/${problemId}/submit`, {
    sourceCode,
    language,
  });
  return response.data;
};

export const getPracticeProgress = async () => {
  const response = await api.get(`${PRACTICE_PROBLEMS_BASE_PATH}/progress`);
  return response.data;
};

export const getProblemSubmissions = async (problemId) => {
  const response = await api.get(`${PRACTICE_PROBLEMS_BASE_PATH}/${problemId}/submissions`);
  return response.data;
};

export const getMyPracticeSubmissions = async () => {
  const response = await api.get(`${PRACTICE_PROBLEMS_BASE_PATH}/my-submissions`);
  return response.data;
};

export const createPracticeProblem = async (problem) => {
  const response = await api.post(PRACTICE_PROBLEMS_BASE_PATH, problem);
  return response.data;
};

export const updatePracticeProblem = async (problemId, problem) => {
  const response = await api.put(`${PRACTICE_PROBLEMS_BASE_PATH}/${problemId}`, problem);
  return response.data;
};

export const deletePracticeProblem = async (problemId) => {
  const response = await api.delete(`${PRACTICE_PROBLEMS_BASE_PATH}/${problemId}`);
  return response.data;
};

export const bulkDeletePracticeProblems = async (problemIds) => {
  const response = await api.post(`${PRACTICE_PROBLEMS_BASE_PATH}/bulk-delete`, {
    problemIds,
  });
  return response.data;
};

export const uploadPracticeProblemsCsv = async (file) => {
  const formData = new FormData();
  formData.append('file', file);

  const response = await api.post(`${PRACTICE_PROBLEMS_BASE_PATH}/upload-csv`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  });

  return response.data;
};

export const downloadPracticeQuestionTemplate = async () => {
  const response = await api.get(`${PRACTICE_PROBLEMS_BASE_PATH}/template-csv`, {
    responseType: 'blob',
  });

  const blob = new Blob([response.data], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');

  link.href = url;
  link.download = 'practice_questions_template.csv';
  link.click();

  URL.revokeObjectURL(url);
};

export const togglePracticeProblemPublish = async (problemId) => {
  const response = await api.patch(`${PRACTICE_PROBLEMS_BASE_PATH}/${problemId}/publish`);
  return response.data;
};
