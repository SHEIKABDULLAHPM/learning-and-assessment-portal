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
}
