package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.ExecutionJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Executes dynamic web assessment jobs (React, Node.js, Express.js).
 * Uses heavier container environments with Node.js runtime compared
 * to the lightweight WEB_STATIC pool for HTML/CSS/JS.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class WebDynamicPoolExecutor implements PoolExecutor {

    private final ExecutionSchedulerService executionSchedulerService;

    @Override
    public ExecutionJob.ExecutionPool getPool() {
        return ExecutionJob.ExecutionPool.WEB_DYNAMIC;
    }

    @Override
    @Async
    public void executeAsync(ExecutionJob job) {
        Long jobId = job.getJobId();
        log.info("WebDynamicPoolExecutor received job {} (runtime={})", jobId, job.getLanguageRuntime());

        executionSchedulerService.markCompleted(jobId,
                ExecutionJob.ResultStatus.SYSTEM_ERROR,
                null,
                "Dynamic web async execution: pending dedicated React/Node.js assessment infrastructure",
                null, null);
    }

    @Override
    public boolean isAvailable() {
        return true;
    }
}
