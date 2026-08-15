package com.miniprojects.learnandassessportal.service;

import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RateLimiterService {

    private static class Window {
        long windowStartEpochSec;
        int count;

        Window(long windowStartEpochSec, int count) {
            this.windowStartEpochSec = windowStartEpochSec;
            this.count = count;
        }
    }

    /** Upper bound on cached windows; when exceeded we prune stale entries. */
    private static final int MAX_CACHED_WINDOWS = 10_000;

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public void assertAllowed(String key, int limit, int windowSeconds) {
        if (limit <= 0 || windowSeconds <= 0) {
            return;
        }
        long now = Instant.now().getEpochSecond();
        Window current = windows.compute(key, (k, window) -> {
            if (window == null || now - window.windowStartEpochSec >= windowSeconds) {
                return new Window(now, 1);
            }
            window.count += 1;
            return window;
        });

        if (current.count > limit) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Rate limit exceeded");
        }

        // Opportunistic eviction so a long-lived instance never stores unbounded keys.
        if (windows.size() > MAX_CACHED_WINDOWS) {
            evictStale(now, windowSeconds);
        }
    }

    private void evictStale(long now, int windowSeconds) {
        int staleCutoff = windowSeconds * 2;
        windows.forEach((k, w) -> {
            if (now - w.windowStartEpochSec >= staleCutoff) {
                windows.remove(k, w);
            }
        });
    }

    /**
     * Periodic sweep so the rate-limit map never grows unbounded under sustained
     * load (e.g. 500 students each hitting the Judge0 / linux-progress limits
     * keeps 500+ keys alive that the opportunistic eviction may never reach).
     */
    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void periodicCleanup() {
        long now = Instant.now().getEpochSecond();
        windows.forEach((k, w) -> {
            if (now - w.windowStartEpochSec >= 120) {
                windows.remove(k, w);
            }
        });
    }
}
