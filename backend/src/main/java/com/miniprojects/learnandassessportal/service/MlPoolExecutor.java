package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.ExecutionJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Executes ML/Data Science assessment jobs (Python, NumPy, Pandas,
 * Scikit-learn). Uses a separate resource-controlled pool so
 * resource-heavy ML executions cannot starve normal programming workloads.
 *
 * <p>Future implementation: will use prebuilt ML Docker images with
 * GPU/CPU resource limits, run student notebooks/scripts in isolated
 * containers, and evaluate model output against expected results.</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class MlPoolExecutor implements PoolExecutor {

    private final ExecutionSchedulerService executionSchedulerService;

    @Override
    public ExecutionJob.ExecutionPool getPool() {
        return ExecutionJob.ExecutionPool.ML;
    }

    @Override
    @Async
    public void executeAsync(ExecutionJob job) {
        Long jobId = job.getJobId();
        log.info("MlPoolExecutor received job {} (runtime={})", jobId, job.getLanguageRuntime());

        executionSchedulerService.markCompleted(jobId,
                ExecutionJob.ResultStatus.SYSTEM_ERROR,
                null,
                "ML async execution: pending dedicated ML/Data Science execution infrastructure",
                null, null);
    }

    @Override
    public boolean isAvailable() {
        return true;
    }
}
