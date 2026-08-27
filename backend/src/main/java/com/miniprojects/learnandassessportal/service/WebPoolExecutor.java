package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.ExecutionJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Executes web development assessment jobs (HTML, CSS, JavaScript, React,
 * Node.js, Express.js). Separated into WEB_STATIC and WEB_DYNAMIC pools
 * by the scheduler based on the language/runtime.
 *
 * <p>Future implementation: will spin up predefined runtime environments
 * in isolated student workspaces, validate HTML/CSS output against expected
 * DOM structure, run React/Node.js apps in containers, and verify
 * functionality against test criteria.</p>
 *
 * <p>Static web (HTML/CSS/JS) is lightweight; dynamic web (React/Node/Express)
 * requires heavier containers with Node.js runtime.</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class WebPoolExecutor implements PoolExecutor {

    private final ExecutionSchedulerService executionSchedulerService;

    @Override
    public ExecutionJob.ExecutionPool getPool() {
        return ExecutionJob.ExecutionPool.WEB_STATIC;
    }

    @Override
    @Async
    public void executeAsync(ExecutionJob job) {
        Long jobId = job.getJobId();
        log.info("WebPoolExecutor received job {} (pool={}, runtime={})",
                jobId, job.getExecutionPool(), job.getLanguageRuntime());

        // Web assessment infrastructure is a future deployment target.
        // Current web assessments use MCQ-style questions or instructor-managed
        // evaluations. Execution jobs are created for tracking but don't have
        // an automated execution path yet.

        executionSchedulerService.markCompleted(jobId,
                ExecutionJob.ResultStatus.SYSTEM_ERROR,
                null,
                "Web async execution: pending dedicated web assessment infrastructure",
                null, null);
    }

    @Override
    public boolean isAvailable() {
        return true;
    }
}
