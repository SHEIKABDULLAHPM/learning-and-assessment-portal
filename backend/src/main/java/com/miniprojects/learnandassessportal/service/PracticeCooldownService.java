package com.miniprojects.learnandassessportal.service;

import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Enforces per-student, per-problem submission cooldowns and protects against
 * rapid repeated requests, double clicks, and API spam.
 */
@Service
public class PracticeCooldownService {

    private static final long SUBMIT_COOLDOWN_MILLIS = 15_000L; // 15 seconds
    private static final long RUN_COOLDOWN_MILLIS = 2_000L;      // 2 seconds

    /** Key: "userId:problemId" -> timestamp of last official submission attempt */
    private final Map<String, Long> lastSubmitTime = new ConcurrentHashMap<>();

    /** Key: "userId:problemId" -> active submission lock object */
    private final Map<String, Object> locks = new ConcurrentHashMap<>();

    /** Key: "userId" -> timestamp of last run request */
    private final Map<Integer, Long> lastRunTime = new ConcurrentHashMap<>();

    /**
     * Checks if a submission is allowed. If allowed, records the submission timestamp.
     * If on cooldown, returns remaining seconds (> 0).
     *
     * @param userId the student user id
     * @param problemId the practice problem id
     * @return 0 if allowed and recorded; positive seconds remaining if rejected
     */
    public long checkAndRecordSubmit(Integer userId, Long problemId) {
        if (userId == null || problemId == null) {
            return 0;
        }

        String key = userId + ":" + problemId;
        Object lock = locks.computeIfAbsent(key, k -> new Object());

        synchronized (lock) {
            long now = System.currentTimeMillis();
            Long previous = lastSubmitTime.get(key);

            if (previous != null) {
                long elapsed = now - previous;
                if (elapsed < SUBMIT_COOLDOWN_MILLIS) {
                    long remainingMillis = SUBMIT_COOLDOWN_MILLIS - elapsed;
                    return Math.max(1, (remainingMillis + 999) / 1000); // round up to whole seconds
                }
            }

            // Allowed: record now
            lastSubmitTime.put(key, now);
            return 0;
        }
    }

    /**
     * Retrieves the remaining cooldown in seconds for a specific student and problem
     * without recording a new submission.
     */
    public long getRemainingCooldown(Integer userId, Long problemId) {
        if (userId == null || problemId == null) {
            return 0;
        }
        String key = userId + ":" + problemId;
        Long previous = lastSubmitTime.get(key);
        if (previous == null) {
            return 0;
        }
        long elapsed = System.currentTimeMillis() - previous;
        if (elapsed < SUBMIT_COOLDOWN_MILLIS) {
            return Math.max(1, ((SUBMIT_COOLDOWN_MILLIS - elapsed) + 999) / 1000);
        }
        return 0;
    }

    /**
     * Checks if a Run request is permitted under basic rate limiting.
     *
     * @param userId the student user id
     * @return true if permitted, false if rate limited
     */
    public boolean checkAndRecordRun(Integer userId) {
        if (userId == null) {
            return true;
        }
        long now = System.currentTimeMillis();
        Long previous = lastRunTime.get(userId);
        if (previous != null && (now - previous) < RUN_COOLDOWN_MILLIS) {
            return false;
        }
        lastRunTime.put(userId, now);
        return true;
    }
}
