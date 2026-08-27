import { useState, useCallback, useRef, useEffect } from 'react';
import useWebSocket from './useWebSocket';
import { getExecutionStatus } from '../features/assessment/assessmentService';

/**
 * Custom hook for real-time execution status monitoring during assessments.
 * Subscribes to WebSocket topics for live execution job updates and provides
 * polling fallback when WebSocket is unavailable.
 *
 * @param {Object} options
 * @param {number} options.assessmentId - the assessment ID
 * @param {number} options.userId - the student's user ID
 * @param {boolean} options.enabled - whether to activate monitoring
 * @param {number} options.pollIntervalMs - polling interval in ms (default 3000)
 * @returns {{ status, jobResult, isPolling, subscribe, unsubscribe }}
 */
export function useExecutionStatus({ assessmentId, userId, enabled = true, pollIntervalMs = 3000 } = {}) {
  const [status, setStatus] = useState(null);
  const [jobResult, setJobResult] = useState(null);
  const pollRef = useRef(null);
  const subscribedJobIds = useRef(new Set());

  // WebSocket subscription for real-time execution status updates
  const wsSubscriptions = enabled && assessmentId && userId
    ? [
        {
          destination: `/topic/execution/${assessmentId}/status`,
          callback: (message) => {
            // Only process messages for this student's jobs
            if (message) {
              setStatus(message.status || null);
              if (message.status === 'COMPLETED' || message.status === 'FAILED' || message.status === 'TIMEOUT') {
                setJobResult(message);
                stopPolling();
              }
            }
          },
        },
        {
          destination: `/topic/execution/student/${userId}/status`,
          callback: (message) => {
            if (message) {
              setStatus(message.status || null);
              if (message.status === 'COMPLETED' || message.status === 'FAILED' || message.status === 'TIMEOUT') {
                setJobResult(message);
                stopPolling();
              }
            }
          },
        },
      ]
    : [];

  const { connected: wsConnected } = useWebSocket({
    enabled: enabled && wsSubscriptions.length > 0,
    subscriptions: wsSubscriptions,
  });

  // Polling fallback — polls execution status when WebSocket is unavailable
  const pollForStatus = useCallback(async (jobId) => {
    if (!assessmentId || !jobId) return;
    try {
      const result = await getExecutionStatus(assessmentId, { jobId });
      if (result && result.status) {
        setStatus(result.status);
        if (result.status === 'COMPLETED' || result.status === 'FAILED' || result.status === 'TIMEOUT' || result.status === 'NO_JOB') {
          setJobResult(result);
          stopPolling();
          return;
        }
      }
    } catch (err) {
      // Polling errors are non-fatal
    }
  }, [assessmentId]);

  const startPolling = useCallback((jobId) => {
    if (pollRef.current) return; // Already polling
    // Initial poll
    pollForStatus(jobId);
    // Set up interval
    pollRef.current = setInterval(() => pollForStatus(jobId), pollIntervalMs);
  }, [pollForStatus, pollIntervalMs]);

  const stopPolling = useCallback(() => {
    if (pollRef.current) {
      clearInterval(pollRef.current);
      pollRef.current = null;
    }
  }, []);

  // Subscribe to monitoring for a specific job
  const subscribe = useCallback((jobId) => {
    if (!jobId) return;
    subscribedJobIds.current.add(jobId);
    setStatus('QUEUED');
    setJobResult(null);
    // If WebSocket is not connected, start polling as fallback
    if (!wsConnected) {
      startPolling(jobId);
    }
  }, [wsConnected, startPolling]);

  // Unsubscribe from monitoring
  const unsubscribe = useCallback(() => {
    subscribedJobIds.current.clear();
    stopPolling();
    setStatus(null);
    setJobResult(null);
  }, [stopPolling]);

  // Clean up polling on unmount
  useEffect(() => {
    return () => stopPolling();
  }, [stopPolling]);

  return { status, jobResult, isPolling: pollRef.current !== null, subscribe, unsubscribe, wsConnected };
}

export default useExecutionStatus;
