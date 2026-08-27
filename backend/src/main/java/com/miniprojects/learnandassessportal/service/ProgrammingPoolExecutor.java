package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.ExecutionJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Executes programming-language jobs via Judge0.
 * Handles Java, Python, C, C++, and JavaScript.
 *
 * <p>The async {@link #executeAsync} method is called by the scheduler
 * when a job is assigned to the PROGRAMMING pool. It delegates to
 * {@link Judge0Service#executeJobAsync} which handles the actual
 * Judge0 submission, polling, and result classification.</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ProgrammingPoolExecutor implements PoolExecutor {

    private final Judge0Service judge0Service;
    private final ExecutionPoolManager poolManager;

    @Override
    public ExecutionJob.ExecutionPool getPool() {
        return ExecutionJob.ExecutionPool.PROGRAMMING;
    }

    @Override
    @Async
    public void executeAsync(ExecutionJob job) {
        log.info("ProgrammingPoolExecutor dispatching job {} (lang={})",
                job.getJobId(), job.getLanguageRuntime());
        judge0Service.executeJobAsync(job);
    }

    @Override
    public boolean isAvailable() {
        return poolManager.availablePermits(ExecutionJob.ExecutionPool.PROGRAMMING) > 0;
    }
}
