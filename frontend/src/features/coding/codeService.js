import api from '../../lib/axios';

/**
 * Execute code via the Spring Boot backend (which proxies to Judge0).
 * @param {string} sourceCode - The source code to execute
 * @param {string} language - Code language key (e.g., 'java', 'python3', 'cpp')
 * @param {string} stdin - Optional standard input
 * @returns {Promise<Object>} - Execution result
 */
export const executeCode = async (sourceCode, language, stdin = '') => {
  const normalizedSourceCode = typeof sourceCode === 'string' ? sourceCode : '';
  const normalizedLanguage = typeof language === 'string' ? language.trim() : '';

  if (!normalizedSourceCode.trim()) {
    throw new Error('Source code cannot be empty.');
  }

  if (!normalizedLanguage) {
    throw new Error('Please select a valid programming language.');
  }

  const response = await api.post('/code/execute', {
    sourceCode: normalizedSourceCode,
    language: normalizedLanguage,
    stdin,
  });
  return response.data;
};

/**
 * Get the list of supported languages from backend.
 * @returns {Promise<Array>} - Array of { id, name, monacoId } objects
 */
export const getLanguages = async () => {
  const response = await api.get('/code/languages');
  return response.data;
};

/**
 * Check Judge0 API status/credits.
 * @returns {Promise<Object>} - Credit info
 */
export const checkCredits = async () => {
  const response = await api.get('/code/credits');
  return response.data;
};

/**
 * Get execution history for the current user.
 * @returns {Promise<Array>} - Array of execution records
 */
export const getHistory = async () => {
  const response = await api.get('/code/history');
  return response.data;
};

/**
 * Supported languages for Judge0:
 * java     - Java (JDK 17+)
 * python3  - Python 3
 * cpp      - C++ 17
 * c        - C (GCC)
 * javascript - JavaScript (Node.js)
 * go       - Go
 * ruby     - Ruby
 * kotlin   - Kotlin
 * csharp   - C#
 * php      - PHP
 * typescript - TypeScript
 * rust     - Rust
 * swift    - Swift
 */
export const POPULAR_LANGUAGES = [
  { id: 'java', name: 'Java', monacoId: 'java' },
  { id: 'python3', name: 'Python 3', monacoId: 'python' },
  { id: 'cpp', name: 'C++ 17', monacoId: 'cpp' },
  { id: 'c', name: 'C', monacoId: 'c' },
  { id: 'javascript', name: 'JavaScript', monacoId: 'javascript' },
];
/**
 * Compilers that an instructor may permit for coding assessments.
 * (Plain list without Monaco ids — used by the Configure page.)
 */
export const POPULAR_COMPILERS = [
  { id: 'java', name: 'Java' },
  { id: 'python3', name: 'Python 3' },
  { id: 'cpp', name: 'C++ 17' },
  { id: 'c', name: 'C' },
  { id: 'javascript', name: 'JavaScript' },
];
