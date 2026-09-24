package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.ExecutionJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

/**
 * Manages dedicated execution pools with controlled concurrency per assessment type.
 * Each pool has its own semaphore for backpressure, ensuring one pool cannot starve another.
 *
 * <p>Pool isolation rules:
 * - Programming pool: Judge0-backed (Java, Python, C, C++, JS)
 * - Linux pool: Dedicated Ubuntu containers (separate from Judge0)
 * - Web Static pool: HTML/CSS/JS rendering (lightweight)
 * - Web Dynamic pool: React/Node.js/Express (heavier)
 * - ML pool: Resource-controlled Python workloads
 * - Networking pool: Isolated networking environments
 * </p>
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ExecutionPoolManager {

    @Value("${execution.pool.programming.max-concurrent:20}")
    private int programmingMaxConcurrent;

    @Value("${execution.pool.linux.max-concurrent:10}")
    private int linuxMaxConcurrent;

    @Value("${execution.pool.web-static.max-concurrent:15}")
    private int webStaticMaxConcurrent;

    @Value("${execution.pool.web-dynamic.max-concurrent:10}")
    private int webDynamicMaxConcurrent;

    @Value("${execution.pool.ml.max-concurrent:5}")
    private int mlMaxConcurrent;

    @Value("${execution.pool.networking.max-concurrent:8}")
    private int networkingMaxConcurrent;

    /** Semaphore per pool — enforces hard concurrency limit (backpressure). */
    private final Map<ExecutionJob.ExecutionPool, Semaphore> poolSemaphores = new ConcurrentHashMap<>();

    /** Active worker count per pool (for monitoring/diagnostics). */
    private final Map<ExecutionJob.ExecutionPool, Integer> activeWorkers = new ConcurrentHashMap<>();

    {
        // Initialize semaphores on construction
        poolSemaphores.put(ExecutionJob.ExecutionPool.PROGRAMMING,
                new Semaphore(programmingMaxConcurrent, true));
        poolSemaphores.put(ExecutionJob.ExecutionPool.LINUX,
                new Semaphore(linuxMaxConcurrent, true));
        poolSemaphores.put(ExecutionJob.ExecutionPool.WEB_STATIC,
                new Semaphore(webStaticMaxConcurrent, true));
        poolSemaphores.put(ExecutionJob.ExecutionPool.WEB_DYNAMIC,
                new Semaphore(webDynamicMaxConcurrent, true));
        poolSemaphores.put(ExecutionJob.ExecutionPool.ML,
                new Semaphore(mlMaxConcurrent, true));
        poolSemaphores.put(ExecutionJob.ExecutionPool.NETWORKING,
                new Semaphore(networkingMaxConcurrent, true));
    }

    /**
     * Acquires a permit for execution in the given pool.
     * Blocks until a permit is available (backpressure).
     *
     * @return true if acquired, false if interrupted
     */
    public boolean acquirePermit(ExecutionJob.ExecutionPool pool) {
        Semaphore semaphore = poolSemaphores.get(pool);
        if (semaphore == null) {
            log.warn("Unknown pool: {}, using PROGRAMMING as fallback", pool);
            semaphore = poolSemaphores.get(ExecutionJob.ExecutionPool.PROGRAMMING);
        }
        try {
            boolean acquired = semaphore.tryAcquire();
            if (acquired) {
                activeWorkers.merge(pool, 1, (a, b) -> a + b);
                log.debug("Acquired permit for pool {}: {}/{} active",
                        pool, activeWorkers.get(pool), getMaxForPool(pool));
            }
            return acquired;
        } catch (Exception e) {
            log.error("Failed to acquire permit for pool {}: {}", pool, e.getMessage());
            return false;
        }
    }

    /**
     * Releases a permit back to the pool after execution completes.
     */
    public void releasePermit(ExecutionJob.ExecutionPool pool) {
        Semaphore semaphore = poolSemaphores.get(pool);
        if (semaphore == null) return;
        semaphore.release();
        activeWorkers.merge(pool, -1, (a, b) -> Math.max(0, a + b));
        log.debug("Released permit for pool {}: {} active", pool, activeWorkers.get(pool));
    }

    /**
     * Returns the number of available permits (concurrent slots) for a pool.
     */
    public int availablePermits(ExecutionJob.ExecutionPool pool) {
        Semaphore semaphore = poolSemaphores.get(pool);
        return semaphore != null ? semaphore.availablePermits() : 0;
    }

    /**
     * Returns the active worker count for a pool.
     */
    public int getActiveWorkers(ExecutionJob.ExecutionPool pool) {
        return activeWorkers.getOrDefault(pool, 0);
    }

    /**
     * Returns a snapshot of all pool utilization for monitoring.
     */
    public Map<String, Object> getPoolStatus() {
        return Map.of(
                "PROGRAMMING", poolSnapshot(ExecutionJob.ExecutionPool.PROGRAMMING),
                "LINUX", poolSnapshot(ExecutionJob.ExecutionPool.LINUX),
                "WEB_STATIC", poolSnapshot(ExecutionJob.ExecutionPool.WEB_STATIC),
                "WEB_DYNAMIC", poolSnapshot(ExecutionJob.ExecutionPool.WEB_DYNAMIC),
                "ML", poolSnapshot(ExecutionJob.ExecutionPool.ML),
                "NETWORKING", poolSnapshot(ExecutionJob.ExecutionPool.NETWORKING)
        );
    }

    private Map<String, Object> poolSnapshot(ExecutionJob.ExecutionPool pool) {
        return Map.of(
                "pool", pool.name(),
                "active", getActiveWorkers(pool),
                "maxConcurrent", getMaxForPool(pool),
                "available", availablePermits(pool)
        );
    }

    private int getMaxForPool(ExecutionJob.ExecutionPool pool) {
        return switch (pool) {
            case PROGRAMMING -> programmingMaxConcurrent;
            case LINUX -> linuxMaxConcurrent;
            case WEB_STATIC -> webStaticMaxConcurrent;
            case WEB_DYNAMIC -> webDynamicMaxConcurrent;
            case ML -> mlMaxConcurrent;
            case NETWORKING -> networkingMaxConcurrent;
        };
    }
}
