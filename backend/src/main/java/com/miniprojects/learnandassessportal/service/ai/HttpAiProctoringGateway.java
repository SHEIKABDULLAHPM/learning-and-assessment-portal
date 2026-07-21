package com.miniprojects.learnandassessportal.service.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

@Component
public class HttpAiProctoringGateway implements AiProctoringGateway {

    private final RestTemplate restTemplate;

    @Value("${ai.service.url:http://localhost:5000}")
    private String aiServiceUrl;

    @Value("${ai.service.api-key:change-me-ai-service-key}")
    private String aiServiceApiKey;

    public HttpAiProctoringGateway() {
        this.restTemplate = new RestTemplate();
        restTemplate.setRequestFactory(new org.springframework.http.client.SimpleClientHttpRequestFactory() {{
            setConnectTimeout(3000);
            setReadTimeout(8000);
        }});
    }

    @Override
    public Map<String, Object> startProctoringSession(String sessionId, Number studentId, Number assessmentId) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", sessionId);
        payload.put("studentId", studentId);
        payload.put("assessmentId", assessmentId);
        return postForMap("/api/ai/start_proctoring", payload);
    }

    @Override
    public Map<String, Object> registerFace(String sessionId, String imageData) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", sessionId);
        payload.put("imageData", imageData);
        return postForMap("/api/ai/register_face", payload);
    }

    @Override
    public Map<String, Object> analyzeFrame(Map<String, Object> payload) {
        return postForMap("/api/ai/analyze_frame", payload);
    }

    @Override
    public Map<String, Object> analyzeAudio(Map<String, Object> payload) {
        return postForMap("/api/ai/analyze_audio", payload);
    }

    @Override
    public Map<String, Object> health() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-AI-Service-Key", aiServiceApiKey);
        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                aiServiceUrl + "/health",
                HttpMethod.GET,
            new HttpEntity<>(headers),
                new ParameterizedTypeReference<Map<String, Object>>() {
                }
        );
        return response.getBody() == null ? Map.of() : response.getBody();
    }

    private Map<String, Object> postForMap(String path, Map<String, Object> payload) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-AI-Service-Key", aiServiceApiKey);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                aiServiceUrl + path,
                HttpMethod.POST,
                entity,
                new ParameterizedTypeReference<Map<String, Object>>() {
                }
        );

        return response.getBody() == null ? Map.of() : response.getBody();
    }
}
