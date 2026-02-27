import api from '../../lib/axios';

/**
 * Execute code via the Spring Boot backend (which proxies to Judge0).
 * @param {string} sourceCode - The source code to execute
 * @param {number} languageId - Judge0 language ID (e.g., 62 for Java, 71 for Python 3, 54 for C++)
 * @param {string} stdin - Optional standard input
 * @returns {Promise<Object>} - Execution result
 */
export const executeCode = async (sourceCode, languageId, stdin = '') => {
  const response = await api.post('/code/execute', {
    sourceCode,
    languageId,
    stdin,
  });
  return response.data;
};

/**
 * Get the list of supported languages from Judge0.
 * @returns {Promise<Array>} - Array of { id, name } objects
 */
export const getLanguages = async () => {
  const response = await api.get('/code/languages');
  return response.data;
};

/**
 * Common language IDs for quick reference:
 * 50 - C (GCC 9.2.0)
 * 54 - C++ (GCC 9.2.0)
 * 62 - Java (OpenJDK 13.0.1)
 * 71 - Python (3.8.1)
 * 63 - JavaScript (Node.js 12.14.0)
 * 72 - Ruby (2.7.0)
 * 60 - Go (1.13.5)
 * 78 - Kotlin (1.3.70)
 */
export const POPULAR_LANGUAGES = [
  { id: 62, name: 'Java', monacoId: 'java' },
  { id: 71, name: 'Python 3', monacoId: 'python' },
  { id: 54, name: 'C++', monacoId: 'cpp' },
  { id: 50, name: 'C', monacoId: 'c' },
  { id: 63, name: 'JavaScript', monacoId: 'javascript' },
];
