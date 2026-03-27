<<<<<<< Updated upstream
package com.miniprojects.learnandassessportal.service;

import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory cache for latest webcam frame per proctoring session.
 * Faculty dashboard polls this to display the live feed.
 */
@Service
public class FrameCacheService {

    private final ConcurrentHashMap<String, String> webcamFrames = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> screenFrames = new ConcurrentHashMap<>();

    public void cacheWebcamFrame(String sessionId, String base64Frame) {
        if (sessionId != null && base64Frame != null) {
            webcamFrames.put(sessionId, base64Frame);
        }
    }

    public String getWebcamFrame(String sessionId) {
        return webcamFrames.get(sessionId);
    }

    public void cacheScreenFrame(String sessionId, String base64Frame) {
        if (sessionId != null && base64Frame != null) {
            screenFrames.put(sessionId, base64Frame);
        }
    }

    public String getScreenFrame(String sessionId) {
        return screenFrames.get(sessionId);
    }

    public void removeSession(String sessionId) {
        webcamFrames.remove(sessionId);
        screenFrames.remove(sessionId);
    }
}
=======
package com.miniprojects.learnandassessportal.service;

import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory cache for latest webcam frame per proctoring session.
 * Faculty dashboard polls this to display the live feed.
 */
@Service
public class FrameCacheService {

    private final ConcurrentHashMap<String, String> webcamFrames = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> screenFrames = new ConcurrentHashMap<>();

    public void cacheWebcamFrame(String sessionId, String base64Frame) {
        if (sessionId != null && base64Frame != null) {
            webcamFrames.put(sessionId, base64Frame);
        }
    }

    public String getWebcamFrame(String sessionId) {
        return webcamFrames.get(sessionId);
    }

    public void cacheScreenFrame(String sessionId, String base64Frame) {
        if (sessionId != null && base64Frame != null) {
            screenFrames.put(sessionId, base64Frame);
        }
    }

    public String getScreenFrame(String sessionId) {
        return screenFrames.get(sessionId);
    }

    public void removeSession(String sessionId) {
        webcamFrames.remove(sessionId);
        screenFrames.remove(sessionId);
    }
}
>>>>>>> Stashed changes
