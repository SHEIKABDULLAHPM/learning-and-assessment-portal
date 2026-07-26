package com.miniprojects.learnandassessportal.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * In-memory cache for latest webcam frame per proctoring session.
 * Faculty dashboard polls this to display the live feed.
 * Uses LRU eviction when max capacity is reached.
 */
@Service
public class FrameCacheService {

    private final int maxCapacity;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    private final LinkedHashMap<String, String> webcamFrames;
    private final LinkedHashMap<String, String> screenFrames;

    public FrameCacheService(@Value("${proctoring.frame-cache.max-capacity:200}") int maxCapacity) {
        this.maxCapacity = maxCapacity;
        this.webcamFrames = createLruMap();
        this.screenFrames = createLruMap();
    }

    private LinkedHashMap<String, String> createLruMap() {
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
                return size() > maxCapacity;
            }
        };
    }

    public void cacheWebcamFrame(String sessionId, String base64Frame) {
        if (sessionId != null && base64Frame != null) {
            lock.writeLock().lock();
            try {
                webcamFrames.put(sessionId, base64Frame);
            } finally {
                lock.writeLock().unlock();
            }
        }
    }

    public String getWebcamFrame(String sessionId) {
        lock.readLock().lock();
        try {
            return webcamFrames.get(sessionId);
        } finally {
            lock.readLock().unlock();
        }
    }

    public void cacheScreenFrame(String sessionId, String base64Frame) {
        if (sessionId != null && base64Frame != null) {
            lock.writeLock().lock();
            try {
                screenFrames.put(sessionId, base64Frame);
            } finally {
                lock.writeLock().unlock();
            }
        }
    }

    public String getScreenFrame(String sessionId) {
        lock.readLock().lock();
        try {
            return screenFrames.get(sessionId);
        } finally {
            lock.readLock().unlock();
        }
    }

    public void removeSession(String sessionId) {
        lock.writeLock().lock();
        try {
            webcamFrames.remove(sessionId);
            screenFrames.remove(sessionId);
        } finally {
            lock.writeLock().unlock();
        }
    }
}
