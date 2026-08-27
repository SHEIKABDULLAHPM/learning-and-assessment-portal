package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.ExecutionJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Executes Linux/Ubuntu command-line assessment jobs in dedicated isolated
 * Ubuntu execution environments. Linux assessments must NOT consume
 * programming/Judge0 worker capacity.
 *
 * <p>Current implementation: when a Linux execution job arrives, this
 * executor stores the result as SYSTEM_ERROR (placeholder) until the
 * dedicated Linux container pool infrastructure is deployed. The actual
 * Linux assessment flow currently uses {@link LinuxEnvironmentService}
 * for interactive terminal sessions and marked-sheet evaluation at
 * finish time.</p>
 *
 * <p>Future: will manage a pool of pre-warmed Ubuntu containers,
 * allocate one per student, execute commands in isolation, and
 * clean up after completion.</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class LinuxPoolExecutor implements PoolExecutor {

    private final ExecutionSchedulerService executionSchedulerService;

    @Override
    public ExecutionJob.ExecutionPool getPool() {
        return ExecutionJob.ExecutionPool.LINUX;
    }

    @Override
    @Async
    public void executeAsync(ExecutionJob job) {
        Long jobId = job.getJobId();
        log.info("LinuxPoolExecutor received job {} (runtime={})", jobId, job.getLanguageRuntime());

        // Linux assessments currently run through the interactive terminal
        // (LinuxEnvironmentService) and are evaluated at finish time via the
        // marked sheet. Execution jobs for Linux are created for tracking
        // and audit purposes but don't go through the Judge0-style async path.
        //
        // When dedicated Linux container infrastructure is available, this method
        // will:
        // 1. Acquire a Linux pool permit
        // 2. Allocate an isolated Ubuntu container
        // 3. Execute the student's commands against the container
        // 4. Evaluate results against test cases
        // 5. Release the container and permit

        executionSchedulerService.markCompleted(jobId,
                ExecutionJob.ResultStatus.SYSTEM_ERROR,
                null,
                "Linux async execution: deferred to interactive terminal and finish-time evaluation",
                null, null);
    }

    @Override
    public boolean isAvailable() {
        // Linux pool uses dedicated infrastructure — always available
        // when the Linux container fleet is running.
        return true;
    }
}
