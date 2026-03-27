import { useState, useCallback } from 'react';
import { executeCode } from '../features/coding/codeService';

/**
 * Custom hook for code execution via Judge0.
 * Manages loading state, results, and errors.
 */
export function useCodeExecution() {
  const [isRunning, setIsRunning] = useState(false);
  const [result, setResult] = useState(null);
  const [error, setError] = useState(null);

  const runCode = useCallback(async (sourceCode, languageId, stdin = '') => {
    setIsRunning(true);
    setError(null);
    setResult(null);

    try {
      const response = await executeCode(sourceCode, languageId, stdin);
      setResult(response);
      return response;
    } catch (err) {
      const errorMessage = err.response?.data?.message || err.message || 'Code execution failed';
      setError(errorMessage);
      throw err;
    } finally {
      setIsRunning(false);
    }
  }, []);

  const reset = useCallback(() => {
    setResult(null);
    setError(null);
    setIsRunning(false);
  }, []);

  return { runCode, isRunning, result, error, reset };
}
