package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.ExecutionJob;

/**
 * Strategy interface for pool-specific code/task execution.
 * Each execution pool (PROGRAMMING, LINUX, WEB, ML, NETWORKING) implements
 * this interface to handle job dispatch and execution in its own way.
 *
 * <p>The scheduler routes jobs to the appropriate executor based on the
 * job's {@link ExecutionJob.ExecutionPool} value. Only pool-specific
 * executors handle their own workloads — the scheduler never executes
 * code directly.</p>
 */
public interface PoolExecutor {

    /**
     * Returns the execution pool this executor handles.
     */
    ExecutionJob.ExecutionPool getPool();

    /**
     * Executes an assigned job asynchronously. The executor is responsible
     * for marking the job as RUNNING, performing the actual execution,
     * and marking it as COMPLETED/FAILED/TIMEOUT via the scheduler.
     *
     * <p>Executors must acquire their pool permit before starting and
     * release it in a finally block. They must never execute student code
     * on the calling (scheduler) thread.</p>
     *
     * @param job the execution job to run (already in ASSIGNED status)
     */
    void executeAsync(ExecutionJob job);

    /**
     * Returns true if this executor is available to accept jobs right now.
     * Used by the scheduler to decide whether to assign queued jobs.
     */
    default boolean isAvailable() {
        return true;
    }
}
