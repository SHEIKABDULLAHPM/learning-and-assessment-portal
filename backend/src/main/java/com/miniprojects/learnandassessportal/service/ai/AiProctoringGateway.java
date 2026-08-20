package com.miniprojects.learnandassessportal.service.ai;

import java.util.Map;

public interface AiProctoringGateway {
    Map<String, Object> startProctoringSession(String sessionId, Number studentId, Number assessmentId);

    Map<String, Object> startProctoringSessionWithFace(String sessionId, Number studentId, Number assessmentId, String referenceEmbedding);

    Map<String, Object> registerFace(String sessionId, String imageData);

    default Map<String, Object> registerFace(String sessionId, String imageData, String referenceImageData) {
        return registerFace(sessionId, imageData);
    }

    Map<String, Object> analyzeFrame(Map<String, Object> payload);

    Map<String, Object> analyzeAudio(Map<String, Object> payload);

    Map<String, Object> health();

    /**
     * Releases the AI engine's in-memory session for the given proctoring
     * session. Called by the backend on every terminal path (exam end,
     * termination, invalidation, timeout) so the engine's MAX_SESSIONS
     * capacity is freed immediately instead of leaking until TTL eviction.
     * Must be failure-tolerant and non-throwing: capacity release is a
     * best-effort cleanup on the way out of an exam.
     *
     * @return a status/ack map (may be empty/error), never throws
     */
    Map<String, Object> stopProctoringSession(String sessionId);
}
