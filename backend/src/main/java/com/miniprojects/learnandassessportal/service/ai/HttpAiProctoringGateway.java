package com.miniprojects.learnandassessportal.service.ai;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class HttpAiProctoringGateway implements AiProctoringGateway {

    private static final Logger log = LoggerFactory.getLogger(HttpAiProctoringGateway.class);

    private RestTemplate restTemplate = new RestTemplate();

    @Value("${ai.service.url:http://localhost:5000}")
    private String aiServiceUrl;

    @Value("${ai.service.fallback-url:}")
    private String aiServiceFallbackUrl;

    @Value("${ai.service.api-key:}")
    private String aiServiceApiKey;

    @Value("${ai.service.health-check-timeout-seconds:5}")
    private long healthCheckTimeoutSeconds;

    @Value("${ai.service.request-timeout-seconds:10}")
    private long requestTimeoutSeconds;

    private volatile int currentUrlIndex = 0;
    private List<String> serviceUrls;
    private RestTemplate healthRestTemplate;

    @PostConstruct
    private void initRestTemplates() {
        String apiKey = aiServiceApiKey == null ? "" : aiServiceApiKey.trim();
        String lower = apiKey.toLowerCase();
        if (apiKey.isEmpty()
                || lower.contains("change-me") || lower.contains("replace-with")
                || lower.contains("placeholder") || lower.contains("secret-key")) {
            throw new IllegalStateException(
                    "AI service API key (ai.service.api-key) must be configured with a strong, "
                            + "deployment-specific secret; the default placeholder is not allowed. "
                            + "Set the AI_SERVICE_API_KEY environment variable to the same value used "
                            + "by the AI proctoring engine.");
        }
        this.aiServiceApiKey = apiKey;
        log.info("AI proctoring gateway configured for service URL(s): {}", getServiceUrls());
        this.restTemplate = new RestTemplate();
        restTemplate.setRequestFactory(new org.springframework.http.client.SimpleClientHttpRequestFactory() {{
            setConnectTimeout((int) requestTimeoutSeconds * 1000);
            setReadTimeout((int) requestTimeoutSeconds * 1000);
        }});

        this.healthRestTemplate = new RestTemplate();
        healthRestTemplate.setRequestFactory(new org.springframework.http.client.SimpleClientHttpRequestFactory() {{
            setConnectTimeout((int) healthCheckTimeoutSeconds * 1000);
            setReadTimeout((int) healthCheckTimeoutSeconds * 1000);
        }});
    }

    private List<String> getServiceUrls() {
        if (serviceUrls == null) {
            String primary = aiServiceUrl != null ? aiServiceUrl.trim() : "";
            String fallback = aiServiceFallbackUrl != null ? aiServiceFallbackUrl.trim() : "";
            if (!primary.isEmpty() && !fallback.isEmpty()) {
                serviceUrls = List.of(primary, fallback);
            } else if (!primary.isEmpty()) {
                serviceUrls = List.of(primary);
            } else if (!fallback.isEmpty()) {
                serviceUrls = List.of(fallback);
            } else {
                serviceUrls = List.of("http://localhost:5000");
            }
        }
        return serviceUrls;
    }

    private void markCurrentUrlFailed() {
        List<String> urls = getServiceUrls();
        if (urls.size() > 1) {
            currentUrlIndex = (currentUrlIndex + 1) % urls.size();
        }
    }

    private void resetUrlIndex() {
        currentUrlIndex = 0;
    }

    /**
     * Attempts an HTTP POST against all configured service URLs in order.
     * If the primary fails, falls back to the next URL. On success, the
     * primary URL is used again for the next call.
     *
     * Business-logic 4xx errors from the AI service (e.g. 422 FACE_NOT_DETECTED)
     * are treated as valid responses — the body is returned with an added
     * "httpStatus" field so callers can distinguish business errors from
     * infrastructure failures.
     */
    private Map<String, Object> postWithFallback(String path, Map<String, Object> payload) {
        List<String> urls = getServiceUrls();
        RuntimeException lastError = null;

        for (int i = 0; i < urls.size(); i++) {
            int idx = (currentUrlIndex + i) % urls.size();
            String baseUrl = urls.get(idx);
            try {
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.set("X-AI-Service-Key", aiServiceApiKey);
                HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

                ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                        baseUrl + path,
                        HttpMethod.POST,
                        entity,
                        new ParameterizedTypeReference<Map<String, Object>>() {
                        }
                );

                if (idx != 0) {
                    currentUrlIndex = 0;
                }
                Map<String, Object> body = response.getBody() == null
                        ? new HashMap<>()
                        : new HashMap<>(response.getBody());
                body.put("httpStatus", response.getStatusCode().value());
                return body;
            } catch (HttpClientErrorException ex) {
                HttpStatus statusCode = HttpStatus.resolve(ex.getStatusCode().value());
                if (statusCode != null && statusCode.is4xxClientError()) {
                    try {
                        String responseBody = ex.getResponseBodyAsString();
                        Map<String, Object> body = new HashMap<>();
                        body.put("httpStatus", ex.getStatusCode().value());
                        if (responseBody != null && !responseBody.isEmpty()) {
                            try {
                                com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                                Map<String, Object> parsed = mapper.readValue(responseBody, Map.class);
                                body.putAll(parsed);
                            } catch (Exception e) {
                                body.put("error", ex.getStatusText());
                                body.put("message", responseBody);
                            }
                        } else {
                            body.put("error", ex.getStatusText());
                            body.put("message", "AI service returned " + ex.getStatusCode().value());
                        }
                        return body;
                    } catch (Exception parseEx) {
                        lastError = ex;
                        if (i < urls.size() - 1) {
                            currentUrlIndex = (idx + 1) % urls.size();
                        }
                    }
                } else {
                    lastError = ex;
                    if (i < urls.size() - 1) {
                        currentUrlIndex = (idx + 1) % urls.size();
                    }
                }
            } catch (RuntimeException ex) {
                lastError = ex;
                if (i < urls.size() - 1) {
                    currentUrlIndex = (idx + 1) % urls.size();
                }
            }
        }

        throw lastError;
    }

    /**
     * Attempts an HTTP GET against all configured service URLs in order.
     */
    private Map<String, Object> getWithFallback(String path) {
        List<String> urls = getServiceUrls();
        RuntimeException lastError = null;

        for (int i = 0; i < urls.size(); i++) {
            int idx = (currentUrlIndex + i) % urls.size();
            String baseUrl = urls.get(idx);
            try {
                HttpHeaders headers = new HttpHeaders();
                headers.set("X-AI-Service-Key", aiServiceApiKey);

                RestTemplate rt = "/health".equals(path) ? healthRestTemplate : restTemplate;
                ResponseEntity<Map<String, Object>> response = rt.exchange(
                        baseUrl + path,
                        HttpMethod.GET,
                        new HttpEntity<>(headers),
                        new ParameterizedTypeReference<Map<String, Object>>() {
                        }
                );
                if (idx != 0) {
                    currentUrlIndex = 0;
                }
                return response.getBody() == null ? Map.of() : response.getBody();
            } catch (RuntimeException ex) {
                lastError = ex;
                if (i < urls.size() - 1) {
                    currentUrlIndex = (idx + 1) % urls.size();
                }
            }
        }
        throw lastError;
    }

    @Override
    public Map<String, Object> startProctoringSession(String sessionId, Number studentId, Number assessmentId) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", sessionId);
        payload.put("studentId", studentId);
        payload.put("assessmentId", assessmentId);
        return postWithFallback("/api/ai/start_proctoring", payload);
    }

    @Override
    public Map<String, Object> startProctoringSessionWithFace(String sessionId, Number studentId, Number assessmentId, String referenceEmbedding) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", sessionId);
        payload.put("studentId", studentId);
        payload.put("assessmentId", assessmentId);
        payload.put("referenceEmbedding", referenceEmbedding);
        return postWithFallback("/api/ai/start_proctoring", payload);
    }

    @Override
    public Map<String, Object> registerFace(String sessionId, String imageData) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", sessionId);
        payload.put("imageData", imageData);
        return postWithFallback("/api/ai/register_face", payload);
    }

    @Override
    public Map<String, Object> registerFace(String sessionId, String imageData, String referenceImageData) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", sessionId);
        payload.put("imageData", imageData);
        payload.put("referenceImageData", referenceImageData);
        return postWithFallback("/api/ai/register_face", payload);
    }

    @Override
    public Map<String, Object> analyzeFrame(Map<String, Object> payload) {
        return postWithFallback("/api/ai/analyze_frame", payload);
    }

    @Override
    public Map<String, Object> analyzeAudio(Map<String, Object> payload) {
        return postWithFallback("/api/ai/analyze_audio", payload);
    }

    @Override
    public Map<String, Object> health() {
        return getWithFallback("/health");
    }

    @Override
    public Map<String, Object> stopProctoringSession(String sessionId) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", sessionId);
        try {
            return postWithFallback("/api/ai/stop_proctoring", payload);
        } catch (RuntimeException ex) {
            // Best-effort cleanup on the way out of an exam: a failure here must
            // never break finish/terminate. The engine's TTL eviction is the
            // fallback that eventually frees the slot.
            log.warn("AI stop_proctoring failed for session {}: {}", sessionId, ex.getMessage());
            Map<String, Object> result = new HashMap<>();
            result.put("httpStatus", 0);
            result.put("error", "stop_proctoring_failed");
            result.put("message", "Engine release failed; TTL eviction will reclaim the slot");
            return result;
        }
    }
}
