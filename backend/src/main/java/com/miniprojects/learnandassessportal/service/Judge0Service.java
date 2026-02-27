package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.CodeExecutionRequest;
import com.miniprojects.learnandassessportal.dto.CodeExecutionResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

@Service
public class Judge0Service {

    @Value("${judge0.api.url}")
    private String judge0ApiUrl;

    @Value("${judge0.api.auth-token:}")
    private String authToken;

    private final RestTemplate restTemplate = new RestTemplate();

    /**
     * Submit code to Judge0 and wait for the result (synchronous).
     * Uses ?base64_encoded=true&wait=true for simplicity.
     */
    public CodeExecutionResponse executeCode(CodeExecutionRequest request) {
        String url = judge0ApiUrl + "/submissions?base64_encoded=true&wait=true";

        // Build the request body
        Map<String, Object> body = new HashMap<>();
        body.put("source_code", Base64.getEncoder().encodeToString(request.getSourceCode().getBytes()));
        body.put("language_id", request.getLanguageId());
        if (request.getStdin() != null && !request.getStdin().isEmpty()) {
            body.put("stdin", Base64.getEncoder().encodeToString(request.getStdin().getBytes()));
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (authToken != null && !authToken.isEmpty()) {
            headers.set("X-Auth-Token", authToken);
        }

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

        ResponseEntity<Map> response = restTemplate.exchange(url, HttpMethod.POST, entity, Map.class);
        Map<String, Object> responseBody = response.getBody();

        return mapToResponse(responseBody);
    }

    /**
     * Get the list of available languages from Judge0.
     */
    public Object getLanguages() {
        String url = judge0ApiUrl + "/languages";

        HttpHeaders headers = new HttpHeaders();
        if (authToken != null && !authToken.isEmpty()) {
            headers.set("X-Auth-Token", authToken);
        }

        HttpEntity<Void> entity = new HttpEntity<>(headers);
        ResponseEntity<Object> response = restTemplate.exchange(url, HttpMethod.GET, entity, Object.class);
        return response.getBody();
    }

    private CodeExecutionResponse mapToResponse(Map<String, Object> body) {
        CodeExecutionResponse response = new CodeExecutionResponse();

        response.setStdout(decodeBase64((String) body.get("stdout")));
        response.setStderr(decodeBase64((String) body.get("stderr")));
        response.setCompileOutput(decodeBase64((String) body.get("compile_output")));
        response.setMessage(decodeBase64((String) body.get("message")));
        response.setTime((String) body.get("time"));

        if (body.get("memory") != null) {
            response.setMemory(((Number) body.get("memory")).intValue());
        }

        Map<String, Object> status = (Map<String, Object>) body.get("status");
        if (status != null) {
            response.setStatusId(((Number) status.get("id")).intValue());
            response.setStatusDescription((String) status.get("description"));
        }

        return response;
    }

    private String decodeBase64(String encoded) {
        if (encoded == null || encoded.isEmpty()) return null;
        try {
            return new String(Base64.getDecoder().decode(encoded));
        } catch (Exception e) {
            return encoded;
        }
    }
}
