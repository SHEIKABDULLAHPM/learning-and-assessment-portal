package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.ExecutionJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Executes networking assessment jobs in isolated networking environments.
 * Networking workloads must NOT run in the normal programming pool.
 *
 * <p>Future implementation: will provision isolated network namespaces,
 * virtual routers/switches, and run practical networking tasks (packet
 * capture analysis, firewall rules, routing configuration, etc.) in
 * dedicated containers with network isolation.</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NetworkingPoolExecutor implements PoolExecutor {

    private final ExecutionSchedulerService executionSchedulerService;

    @Override
    public ExecutionJob.ExecutionPool getPool() {
        return ExecutionJob.ExecutionPool.NETWORKING;
    }

    @Override
    @Async
    public void executeAsync(ExecutionJob job) {
        Long jobId = job.getJobId();
        log.info("NetworkingPoolExecutor received job {} (runtime={})", jobId, job.getLanguageRuntime());

        executionSchedulerService.markCompleted(jobId,
                ExecutionJob.ResultStatus.SYSTEM_ERROR,
                null,
                "Networking async execution: pending dedicated networking assessment infrastructure",
                null, null);
    }

    @Override
    public boolean isAvailable() {
        return true;
    }
}
