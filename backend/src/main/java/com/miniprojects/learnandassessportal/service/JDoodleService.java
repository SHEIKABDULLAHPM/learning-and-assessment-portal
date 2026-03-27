<<<<<<< Updated upstream
package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.CodeExecutionRequest;
import com.miniprojects.learnandassessportal.dto.CodeExecutionResponse;
import com.miniprojects.learnandassessportal.model.CodeExecution;
import com.miniprojects.learnandassessportal.repository.CodeExecutionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class JDoodleService {

    private static final Logger log = LoggerFactory.getLogger(JDoodleService.class);

    @Value("${jdoodle.client-id}")
    private String clientId;

    @Value("${jdoodle.client-secret}")
    private String clientSecret;

    @Value("${jdoodle.api-url:https://api.jdoodle.com/v1/execute}")
    private String apiUrl;

    @Value("${jdoodle.credit-url:https://api.jdoodle.com/v1/credit-spent}")
    private String creditUrl;

    private final RestTemplate restTemplate = new RestTemplate();
    private final CodeExecutionRepository codeExecutionRepository;

    public JDoodleService(CodeExecutionRepository codeExecutionRepository) {
        this.codeExecutionRepository = codeExecutionRepository;
    }

    /**
     * Mapping from our internal language key to JDoodle's language id and versionIndex.
     * JDoodle requires a specific language string and a versionIndex integer.
     */
    private static final Map<String, String> LANGUAGE_MAP = Map.ofEntries(
            Map.entry("java", "java"),
            Map.entry("python3", "python3"),
            Map.entry("cpp", "cpp17"),
            Map.entry("c", "c"),
            Map.entry("javascript", "nodejs")
    );

    private static final Map<String, String> VERSION_MAP = Map.ofEntries(
            Map.entry("java", "4"),
            Map.entry("python3", "4"),
            Map.entry("cpp17", "1"),
            Map.entry("c", "5"),
            Map.entry("nodejs", "4")
    );

    /**
     * Execute code via JDoodle API and persist the result.
     */
    public CodeExecutionResponse executeCode(CodeExecutionRequest request, Integer userId) {
        if (request == null || request.getSourceCode() == null || request.getSourceCode().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sourceCode is required");
        }
        if (request.getLanguage() == null || request.getLanguage().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "language is required");
        }

        String langKey = request.getLanguage().toLowerCase().trim();
        String jdoodleLang = LANGUAGE_MAP.getOrDefault(langKey, langKey);
        String versionIndex = VERSION_MAP.getOrDefault(jdoodleLang, "0");

        // Build JDoodle request body
        Map<String, Object> body = new HashMap<>();
        body.put("clientId", clientId);
        body.put("clientSecret", clientSecret);
        body.put("script", request.getSourceCode());
        body.put("language", jdoodleLang);
        body.put("versionIndex", versionIndex);
        if (request.getStdin() != null && !request.getStdin().isBlank()) {
            body.put("stdin", request.getStdin());
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

        CodeExecutionResponse response = new CodeExecutionResponse();

        try {
            log.info("Calling JDoodle API for language: {} ({})", langKey, jdoodleLang);
                ResponseEntity<Map<String, Object>> apiResponse = restTemplate.exchange(
                    apiUrl,
                    HttpMethod.POST,
                    entity,
                    new ParameterizedTypeReference<>() {
                    }
                );
            Map<String, Object> responseBody = apiResponse.getBody();

            if (responseBody == null) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Empty response from JDoodle");
            }

            String output = (String) responseBody.get("output");
            String statusCode = String.valueOf(responseBody.get("statusCode"));
            String memory = responseBody.get("memory") != null ? String.valueOf(responseBody.get("memory")) : null;
            String cpuTime = responseBody.get("cpuTime") != null ? String.valueOf(responseBody.get("cpuTime")) : null;
            String error = (String) responseBody.get("error");

            // Parse statusCode
            int statusCodeInt;
            try {
                statusCodeInt = Integer.parseInt(statusCode);
            } catch (NumberFormatException e) {
                statusCodeInt = -1;
            }

            // Determine success: JDoodle returns statusCode 200 on success
            boolean isSuccess = statusCodeInt == 200 && (error == null || error.isBlank());

            // Build response
            response.setOutput(output);
            response.setStatusCode(statusCodeInt);
            response.setMemory(memory);
            response.setCpuTime(cpuTime);
            response.setLanguage(langKey);

            if (isSuccess) {
                response.setStatusDescription("Success");
            } else if (error != null && !error.isBlank()) {
                response.setStatusDescription("Error");
                response.setError(error);
            } else {
                // statusCode != 200, but no error string – check if output contains compilation errors
                response.setStatusDescription(output != null && output.contains("error") ? "Compilation Error" : "Error");
            }

        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            log.error("JDoodle API call failed: {}", e.getMessage(), e);
            response.setOutput(null);
            response.setError("Code execution failed: " + e.getMessage());
            response.setStatusCode(500);
            response.setStatusDescription("Execution Failed");
            response.setLanguage(langKey);
        }

        // Persist to database
        try {
            CodeExecution execution = CodeExecution.builder()
                    .userId(userId)
                    .language(langKey)
                    .sourceCode(request.getSourceCode())
                    .stdin(request.getStdin())
                    .output(response.getOutput())
                    .error(response.getError())
                    .statusCode(response.getStatusCode())
                    .statusDescription(response.getStatusDescription())
                    .memory(response.getMemory())
                    .cpuTime(response.getCpuTime())
                    .executedAt(LocalDateTime.now())
                    .build();
            codeExecutionRepository.save(execution);
        } catch (Exception e) {
            log.warn("Failed to persist code execution: {}", e.getMessage());
        }

        return response;
    }

    /**
     * Check remaining JDoodle API credits.
     */
    public Map<String, Object> checkCredits() {
        Map<String, String> body = new HashMap<>();
        body.put("clientId", clientId);
        body.put("clientSecret", clientSecret);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, String>> entity = new HttpEntity<>(body, headers);

        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
            creditUrl,
            HttpMethod.POST,
            entity,
            new ParameterizedTypeReference<>() {
            }
        );
        return response.getBody();
    }

    /**
     * Return supported languages for the frontend.
     */
    public List<Map<String, String>> getSupportedLanguages() {
        return List.of(
                Map.of("id", "java", "name", "Java", "monacoId", "java"),
                Map.of("id", "python3", "name", "Python 3", "monacoId", "python"),
                Map.of("id", "cpp", "name", "C++ 17", "monacoId", "cpp"),
                Map.of("id", "c", "name", "C", "monacoId", "c"),
                Map.of("id", "javascript", "name", "JavaScript", "monacoId", "javascript")
        );
    }

    /**
     * Get execution history for a user.
     */
    public List<CodeExecution> getHistory(Integer userId) {
        return codeExecutionRepository.findByUserIdOrderByExecutedAtDesc(userId);
    }
}
=======
package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.CodeExecutionRequest;
import com.miniprojects.learnandassessportal.dto.CodeExecutionResponse;
import com.miniprojects.learnandassessportal.model.CodeExecution;
import com.miniprojects.learnandassessportal.repository.CodeExecutionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class JDoodleService {

    private static final Logger log = LoggerFactory.getLogger(JDoodleService.class);

    @Value("${jdoodle.client-id}")
    private String clientId;

    @Value("${jdoodle.client-secret}")
    private String clientSecret;

    @Value("${jdoodle.api-url:https://api.jdoodle.com/v1/execute}")
    private String apiUrl;

    @Value("${jdoodle.credit-url:https://api.jdoodle.com/v1/credit-spent}")
    private String creditUrl;

    private final RestTemplate restTemplate = new RestTemplate();
    private final CodeExecutionRepository codeExecutionRepository;

    public JDoodleService(CodeExecutionRepository codeExecutionRepository) {
        this.codeExecutionRepository = codeExecutionRepository;
    }

    /**
     * Mapping from our internal language key to JDoodle's language id and versionIndex.
     * JDoodle requires a specific language string and a versionIndex integer.
     */
    private static final Map<String, String> LANGUAGE_MAP = Map.ofEntries(
            Map.entry("java", "java"),
            Map.entry("python3", "python3"),
            Map.entry("cpp", "cpp17"),
            Map.entry("c", "c"),
            Map.entry("javascript", "nodejs")
    );

    private static final Map<String, String> VERSION_MAP = Map.ofEntries(
            Map.entry("java", "4"),
            Map.entry("python3", "4"),
            Map.entry("cpp17", "1"),
            Map.entry("c", "5"),
            Map.entry("nodejs", "4")
    );

    /**
     * Execute code via JDoodle API and persist the result.
     */
    public CodeExecutionResponse executeCode(CodeExecutionRequest request, Integer userId) {
        if (request == null || request.getSourceCode() == null || request.getSourceCode().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sourceCode is required");
        }
        if (request.getLanguage() == null || request.getLanguage().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "language is required");
        }

        String langKey = request.getLanguage().toLowerCase().trim();
        String jdoodleLang = LANGUAGE_MAP.getOrDefault(langKey, langKey);
        String versionIndex = VERSION_MAP.getOrDefault(jdoodleLang, "0");

        // Build JDoodle request body
        Map<String, Object> body = new HashMap<>();
        body.put("clientId", clientId);
        body.put("clientSecret", clientSecret);
        body.put("script", request.getSourceCode());
        body.put("language", jdoodleLang);
        body.put("versionIndex", versionIndex);
        if (request.getStdin() != null && !request.getStdin().isBlank()) {
            body.put("stdin", request.getStdin());
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

        CodeExecutionResponse response = new CodeExecutionResponse();

        try {
            log.info("Calling JDoodle API for language: {} ({})", langKey, jdoodleLang);
                ResponseEntity<Map<String, Object>> apiResponse = restTemplate.exchange(
                    apiUrl,
                    HttpMethod.POST,
                    entity,
                    new ParameterizedTypeReference<>() {
                    }
                );
            Map<String, Object> responseBody = apiResponse.getBody();

            if (responseBody == null) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Empty response from JDoodle");
            }

            String output = (String) responseBody.get("output");
            String statusCode = String.valueOf(responseBody.get("statusCode"));
            String memory = responseBody.get("memory") != null ? String.valueOf(responseBody.get("memory")) : null;
            String cpuTime = responseBody.get("cpuTime") != null ? String.valueOf(responseBody.get("cpuTime")) : null;
            String error = (String) responseBody.get("error");

            // Parse statusCode
            int statusCodeInt;
            try {
                statusCodeInt = Integer.parseInt(statusCode);
            } catch (NumberFormatException e) {
                statusCodeInt = -1;
            }

            // Determine success: JDoodle returns statusCode 200 on success
            boolean isSuccess = statusCodeInt == 200 && (error == null || error.isBlank());

            // Build response
            response.setOutput(output);
            response.setStatusCode(statusCodeInt);
            response.setMemory(memory);
            response.setCpuTime(cpuTime);
            response.setLanguage(langKey);

            if (isSuccess) {
                response.setStatusDescription("Success");
            } else if (error != null && !error.isBlank()) {
                response.setStatusDescription("Error");
                response.setError(error);
            } else {
                // statusCode != 200, but no error string – check if output contains compilation errors
                response.setStatusDescription(output != null && output.contains("error") ? "Compilation Error" : "Error");
            }

        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            log.error("JDoodle API call failed: {}", e.getMessage(), e);
            response.setOutput(null);
            response.setError("Code execution failed: " + e.getMessage());
            response.setStatusCode(500);
            response.setStatusDescription("Execution Failed");
            response.setLanguage(langKey);
        }

        // Persist to database
        try {
            CodeExecution execution = CodeExecution.builder()
                    .userId(userId)
                    .language(langKey)
                    .sourceCode(request.getSourceCode())
                    .stdin(request.getStdin())
                    .output(response.getOutput())
                    .error(response.getError())
                    .statusCode(response.getStatusCode())
                    .statusDescription(response.getStatusDescription())
                    .memory(response.getMemory())
                    .cpuTime(response.getCpuTime())
                    .executedAt(LocalDateTime.now())
                    .build();
            codeExecutionRepository.save(execution);
        } catch (Exception e) {
            log.warn("Failed to persist code execution: {}", e.getMessage());
        }

        return response;
    }

    /**
     * Check remaining JDoodle API credits.
     */
    public Map<String, Object> checkCredits() {
        Map<String, String> body = new HashMap<>();
        body.put("clientId", clientId);
        body.put("clientSecret", clientSecret);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, String>> entity = new HttpEntity<>(body, headers);

        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
            creditUrl,
            HttpMethod.POST,
            entity,
            new ParameterizedTypeReference<>() {
            }
        );
        return response.getBody();
    }

    /**
     * Return supported languages for the frontend.
     */
    public List<Map<String, String>> getSupportedLanguages() {
        return List.of(
                Map.of("id", "java", "name", "Java", "monacoId", "java"),
                Map.of("id", "python3", "name", "Python 3", "monacoId", "python"),
                Map.of("id", "cpp", "name", "C++ 17", "monacoId", "cpp"),
                Map.of("id", "c", "name", "C", "monacoId", "c"),
                Map.of("id", "javascript", "name", "JavaScript", "monacoId", "javascript")
        );
    }

    /**
     * Get execution history for a user.
     */
    public List<CodeExecution> getHistory(Integer userId) {
        return codeExecutionRepository.findByUserIdOrderByExecutedAtDesc(userId);
    }
}
>>>>>>> Stashed changes
