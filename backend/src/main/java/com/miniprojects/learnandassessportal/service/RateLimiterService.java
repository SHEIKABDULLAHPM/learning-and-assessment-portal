package com.miniprojects.learnandassessportal.service;

import org.springframework.http.HttpStatus;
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

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public void assertAllowed(String key, int limit, int windowSeconds) {
        if (limit <= 0 || windowSeconds <= 0) {
            return;
        }
        long now = Instant.now().getEpochSecond();
        windows.compute(key, (k, window) -> {
            if (window == null || now - window.windowStartEpochSec >= windowSeconds) {
                return new Window(now, 1);
            }
            window.count += 1;
            return window;
        });

        Window current = windows.get(key);
        if (current != null && current.count > limit) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Rate limit exceeded");
        }
    }
}
