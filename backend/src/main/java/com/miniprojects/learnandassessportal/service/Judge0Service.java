package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.CodeExecutionRequest;
import com.miniprojects.learnandassessportal.dto.CodeExecutionResponse;
import com.miniprojects.learnandassessportal.model.CodeExecution;
import com.miniprojects.learnandassessportal.model.ExecutionJob;
import com.miniprojects.learnandassessportal.repository.CodeExecutionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

/**
 * Executes user code against a self-hosted Judge0 instance.
 * Languages supported: C (50), C++17 (54), Java (62), Python3 (71), JavaScript (63).
 *
 * <p>Integrates with {@link ExecutionSchedulerService} for async execution tracking,
 * pool-based concurrency, idempotency, and error classification. The synchronous
 * {@link #executeCode} path is preserved for backward compatibility; the async path
 * ({@link #executeJobAsync}) is used by the scheduler for non-blocking assessment
 * submissions.</p>
 */
@Service
public class Judge0Service {

    private static final Logger log = LoggerFactory.getLogger(Judge0Service.class);

    @Value("${judge0.api-url:http://localhost:2358}")
    private String apiBaseUrl;

    /**
     * Shared secret presented to Judge0 on every request as {@code X-Auth-Token}.
     * Judge0 rejects any request without it, so this is the only thing standing
     * between the docker network and unauthenticated code execution.
     */
    @Value("${judge0.auth-token:}")
    private String authToken;

    @Value("${judge0.rate-limit-per-minute:10}")
    private int rateLimitPerMinute;

    /**
     * Adds the {@code X-Auth-Token} header to a Judge0 request when a token is
     * configured. A blank token is a misconfiguration (Judge0 is deployed with
     * authentication enabled) and is reported loudly rather than silently
     * producing 401s on every call.
     */
    private HttpRequest.Builder withAuth(HttpRequest.Builder builder) {
        if (authToken != null && !authToken.isBlank()) {
            builder.header("X-Auth-Token", authToken.trim());
        }
        return builder;
    }

    /**
     * Warns once at startup when no Judge0 token is configured. Judge0 is
     * deployed with {@code AUTHN_TOKEN} set, so a blank token means every
     * execution request will be rejected with HTTP 401.
     */
    @jakarta.annotation.PostConstruct
    void warnIfAuthTokenMissing() {
        if (authToken == null || authToken.isBlank()) {
            log.warn("judge0.auth-token is not configured — Judge0 requests will be "
                    + "rejected with HTTP 401. Set JUDGE0_AUTH_TOKEN in the environment.");
        }
        int permits = playgroundMaxConcurrent > 0 ? playgroundMaxConcurrent : 8;
        this.playgroundCapacity = new Semaphore(permits, true);
        log.info("Playground code execution capped at {} concurrent run(s)", permits);
    }

    /** Sliding-window per-user execution tracking to bound resource burn / DoS. */
    private final Map<String, Deque<Long>> recentExecutions = new ConcurrentHashMap<>();

    /**
     * Process-wide ceiling on concurrently running playground executions.
     *
     * <p>{@code /api/code/execute} is a general-purpose code runner reachable by every
     * authenticated account, so without a global bound a burst of users (or one user on
     * many connections, past the per-user rate window) can queue unbounded work inside
     * Judge0 and starve assessment submissions — the exact resource the exam depends on.
     * The per-user limit alone cannot express that: it bounds one caller, not the system.
     * A saturated pool answers 429 immediately rather than piling onto the queue.</p>
     */
    @Value("${judge0.playground-max-concurrent:8}")
    private int playgroundMaxConcurrent;

    private Semaphore playgroundCapacity = new Semaphore(8, true);

    /** languageKey -> Judge0 language id. */
    private static final Map<String, Integer> LANGUAGE_MAP = Map.of(
            "java", 62,
            "python3", 71,
            "python", 71,
            "cpp", 54,
            "c", 50,
            "javascript", 63,
            "js", 63
    );

    private final CodeExecutionRepository codeExecutionRepository;
    private final ExecutionSchedulerService executionSchedulerService;
    private final ExecutionPoolManager executionPoolManager;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public Judge0Service(CodeExecutionRepository codeExecutionRepository,
                        ExecutionSchedulerService executionSchedulerService,
                        ExecutionPoolManager executionPoolManager) {
        this.codeExecutionRepository = codeExecutionRepository;
        this.executionSchedulerService = executionSchedulerService;
        this.executionPoolManager = executionPoolManager;
        this.objectMapper = new ObjectMapper();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    // ─── Async Execution (used by the scheduler for assessment submissions) ──

    /**
     * Asynchronously executes an execution job via Judge0. Called by the scheduler
     * when a job is assigned to the PROGRAMMING pool. Updates the job status through
     * the scheduler as the execution progresses.
     */
    @Async
    public void executeJobAsync(ExecutionJob job) {
        if (job == null || job.getJobId() == null) return;

        Long jobId = job.getJobId();
        String langKey = job.getLanguageRuntime();
        Integer languageId = LANGUAGE_MAP.get(langKey);
        if (languageId == null) {
            executionSchedulerService.markFailed(jobId,
                    ExecutionJob.ResultStatus.COMPILE_ERROR,
                    "Unsupported language: " + langKey);
            return;
        }

        // Acquire pool permit (backpressure)
        if (!executionPoolManager.acquirePermit(job.getExecutionPool())) {
            executionSchedulerService.markFailed(jobId,
                    ExecutionJob.ResultStatus.WORKER_UNAVAILABLE,
                    "No workers available in programming pool");
            return;
        }

        try {
            executionSchedulerService.markRunning(jobId, "judge0-worker");

            Map<String, Object> body = new HashMap<>();
            body.put("source_code", Base64.getEncoder().encodeToString(
                    job.getSourceCode() != null ? job.getSourceCode().getBytes() : new byte[0]));
            body.put("language_id", languageId);
            if (job.getStdin() != null && !job.getStdin().isEmpty()) {
                body.put("stdin", Base64.getEncoder().encodeToString(job.getStdin().getBytes()));
            }
            body.put("enable_per_process_and_thread_time_limit", true);
            body.put("enable_per_process_and_thread_memory_limit", true);

            String submitUrl = apiBaseUrl + "/submissions?base64_encoded=true";
            String jsonBody = objectMapper.writeValueAsString(body);
            HttpRequest submitReq = withAuth(HttpRequest.newBuilder()
                    .uri(URI.create(submitUrl))
                    .timeout(Duration.ofSeconds(45))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody)))
                    .build();
            HttpResponse<String> submitResponse = httpClient.send(submitReq, HttpResponse.BodyHandlers.ofString());
            if (submitResponse.statusCode() < 200 || submitResponse.statusCode() >= 300) {
                executionSchedulerService.markFailed(jobId,
                        ExecutionJob.ResultStatus.EXECUTION_SERVICE_ERROR,
                        "Judge0 HTTP " + submitResponse.statusCode());
                return;
            }

            Map<String, Object> created = objectMapper.readValue(submitResponse.body(),
                    new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {});
            String token = created != null ? strOf(created.get("token")) : null;
            if (token == null || token.isBlank()) {
                executionSchedulerService.markFailed(jobId,
                        ExecutionJob.ResultStatus.SCHEDULER_ERROR,
                        "Judge0 did not return a submission token");
                return;
            }

            // Poll for result
            long deadline = System.currentTimeMillis() + 45000L;
            Map<String, Object> result = null;
            while (System.currentTimeMillis() < deadline) {
                HttpRequest resultReq = withAuth(HttpRequest.newBuilder()
                        .uri(URI.create(apiBaseUrl + "/submissions/" + token + "?base64_encoded=true"))
                        .timeout(Duration.ofSeconds(20))
                        .header("Accept", "application/json")
                        .GET())
                        .build();
                HttpResponse<String> resultResponse = httpClient.send(resultReq, HttpResponse.BodyHandlers.ofString());
                if (resultResponse.statusCode() >= 200 && resultResponse.statusCode() < 300) {
                    result = objectMapper.readValue(resultResponse.body(),
                            new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {});
                    Map<String, Object> pollStatus = result != null ? mapOf(result.get("status")) : null;
                    Integer pollStatusId = pollStatus != null ? intOf(pollStatus.get("id")) : null;
                    if (pollStatusId == null || (pollStatusId != 1 && pollStatusId != 2)) {
                        break;
                    }
                }
                Thread.sleep(500L);
            }

            if (result == null) {
                executionSchedulerService.markTimeout(jobId);
                return;
            }

            Map<String, Object> status = mapOf(result.get("status"));
            Integer statusId = status != null ? intOf(status.get("id")) : null;
            String statusDescription = status != null ? strOf(status.get("description")) : null;
            String stdout = decodeBase64(strOf(result.get("stdout")));
            String stderr = decodeBase64(strOf(result.get("stderr")));
            String compileOutput = decodeBase64(strOf(result.get("compile_output")));
            String message = decodeBase64(strOf(result.get("message")));
            String time = strOf(result.get("time"));
            String memory = result.get("memory") != null ? strOf(result.get("memory")) : null;

            // Classify the result
            ExecutionJob.ResultStatus resultStatus;
            if (statusId != null && statusId == 3) {
                resultStatus = ExecutionJob.ResultStatus.SUCCESS;
            } else if (statusId != null && statusId == 6) {
                resultStatus = ExecutionJob.ResultStatus.COMPILE_ERROR;
            } else if (statusId != null && statusId == 11) {
                resultStatus = ExecutionJob.ResultStatus.RUNTIME_ERROR;
            } else if (statusId != null && statusId == 5) {
                resultStatus = ExecutionJob.ResultStatus.TIMEOUT;
            } else if (statusId != null && statusId == 12) {
                resultStatus = ExecutionJob.ResultStatus.MEMORY_LIMIT;
            } else {
                resultStatus = ExecutionJob.ResultStatus.WRONG_ANSWER;
            }

            String output = firstNonBlank(stdout, null);
            String error = firstNonBlank(compileOutput, message, stderr, statusDescription);

            executionSchedulerService.markCompleted(jobId, resultStatus, output, error, time, memory);

        } catch (Exception e) {
            log.error("Async Judge0 execution failed for job {}: {}", jobId, e.getMessage(), e);
            executionSchedulerService.markFailed(jobId,
                    ExecutionJob.ResultStatus.EXECUTION_SERVICE_ERROR,
                    "Execution failed: " + e.getMessage());
        } finally {
            executionPoolManager.releasePermit(job.getExecutionPool());
        }
    }

    /**
     * The playground entry point behind {@code POST /api/code/execute}: bounded by the
     * process-wide concurrency ceiling (see {@link #playgroundCapacity}).
     *
     * <p>Only the free-form playground goes through here. Assessment and practice
     * submissions call {@link #executeCode} directly, so this ceiling can never delay or
     * refuse a student's exam code — the playground yields to the exam, never the reverse.</p>
     */
    public CodeExecutionResponse executePlaygroundCode(CodeExecutionRequest request, Integer userId) {
        if (!playgroundCapacity.tryAcquire()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Code execution is at capacity right now. Please retry in a moment.");
        }
        try {
            return executeCodeWithinCapacity(request, userId);
        } finally {
            playgroundCapacity.release();
        }
    }

    /**
     * Execute code via Judge0 and persist the result.
     *
     * <p>Used by the assessment and practice grading paths, which are already bounded by
     * the execution scheduler and must never be throttled by the playground's ceiling.</p>
     */
    public CodeExecutionResponse executeCode(CodeExecutionRequest request, Integer userId) {
        return executeCodeWithinCapacity(request, userId);
    }

    private CodeExecutionResponse executeCodeWithinCapacity(CodeExecutionRequest request, Integer userId) {
        if (request == null || request.getSourceCode() == null || request.getSourceCode().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sourceCode is required");
        }
        if (request.getLanguage() == null || request.getLanguage().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "language is required");
        }

        String langKey = request.getLanguage().toLowerCase().trim();
        Integer languageId = LANGUAGE_MAP.get(langKey);
        if (languageId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unsupported language: " + langKey);
        }

        if (userId != null && rateLimitPerMinute > 0) {
            enforceRateLimit(userId);
        }

        CodeExecutionResponse response = new CodeExecutionResponse();
        response.setLanguage(langKey);

        try {
            Map<String, Object> body = new HashMap<>();
            body.put("source_code", Base64.getEncoder().encodeToString(request.getSourceCode().getBytes()));
            body.put("language_id", languageId);
            if (request.getStdin() != null && !request.getStdin().isEmpty()) {
                body.put("stdin", Base64.getEncoder().encodeToString(request.getStdin().getBytes()));
            }
            // Use ulimit-based resource limits (--cg-mem fallback) instead of
            // cgroup accounting (--cg). The official Judge0 1.8.x image ships
            // isolate 1.8.x which only supports cgroup v1 memory hierarchy
            // (/sys/fs/cgroup/memory/), but modern hosts run cgroup v2, so
            // --cg fails with "No such file or directory". Setting both flags
            // to true makes Judge0 pass NO --cg flag; isolate falls back to
            // ulimit -v / RLIMIT_AS which works everywhere.
            body.put("enable_per_process_and_thread_time_limit", true);
            body.put("enable_per_process_and_thread_memory_limit", true);

            // Two-step flow: create the submission, then poll for the result.
            // Judge0's single-call "wait=true" path drops stdout when base64
            // encoding is combined with per-process (RLIMIT) resource limits on
            // some versions, so we submit first and poll the result endpoint.
            String submitUrl = apiBaseUrl + "/submissions?base64_encoded=true&wait=true";
            String jsonBody = objectMapper.writeValueAsString(body);
            HttpRequest submitReq = withAuth(HttpRequest.newBuilder()
                    .uri(URI.create(submitUrl))
                    .timeout(Duration.ofSeconds(45))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody)))
                    .build();
            HttpResponse<String> submitResponse = httpClient.send(submitReq, HttpResponse.BodyHandlers.ofString());
            if (submitResponse.statusCode() < 200 || submitResponse.statusCode() >= 300) {
                throw new ResponseStatusException(HttpStatus.valueOf(submitResponse.statusCode()),
                        "Judge0 responded with HTTP " + submitResponse.statusCode() + ": " + submitResponse.body());
            }
            Map<String, Object> result = objectMapper.readValue(submitResponse.body(),
                    new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {});

            Map<String, Object> initStatus = result != null ? mapOf(result.get("status")) : null;
            Integer initStatusId = initStatus != null ? intOf(initStatus.get("id")) : null;

            // If not finished immediately, poll by token
            if (initStatusId != null && (initStatusId == 1 || initStatusId == 2)) {
                String token = result != null ? strOf(result.get("token")) : null;
                if (token != null && !token.isBlank()) {
                    long deadline = System.currentTimeMillis() + 45000L;
                    while (System.currentTimeMillis() < deadline) {
                        HttpRequest resultReq = withAuth(HttpRequest.newBuilder()
                                .uri(URI.create(apiBaseUrl + "/submissions/" + token + "?base64_encoded=true"))
                                .timeout(Duration.ofSeconds(20))
                                .header("Accept", "application/json")
                                .GET())
                                .build();
                        HttpResponse<String> resultResponse = httpClient.send(resultReq, HttpResponse.BodyHandlers.ofString());
                        if (resultResponse.statusCode() >= 200 && resultResponse.statusCode() < 300) {
                            result = objectMapper.readValue(resultResponse.body(),
                                    new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {});
                            Map<String, Object> pollStatus = result != null ? mapOf(result.get("status")) : null;
                            Integer pollStatusId = pollStatus != null ? intOf(pollStatus.get("id")) : null;
                            if (pollStatusId == null || (pollStatusId != 1 && pollStatusId != 2)) {
                                break;
                            }
                        }
                        Thread.sleep(500L);
                    }
                }
            }
            if (result == null) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Timed out waiting for Judge0 result");
            }

            Map<String, Object> status = mapOf(result.get("status"));
            Integer statusId = status != null ? intOf(status.get("id")) : null;
            String statusDescription = status != null ? strOf(status.get("description")) : null;

            String stdout = decodeBase64(strOf(result.get("stdout")));
            String stderr = decodeBase64(strOf(result.get("stderr")));
            String compileOutput = decodeBase64(strOf(result.get("compile_output")));
            String message = decodeBase64(strOf(result.get("message")));
            String time = strOf(result.get("time"));
            String memory = result.get("memory") != null ? strOf(result.get("memory")) : null;

            if (statusId != null && statusId == 3) {
                // Accepted
                response.setOutput(stdout);
                response.setError(null);
                response.setStatusCode(HttpStatus.OK.value());
                response.setStatusDescription("Success");
            } else if (statusId != null && statusId == 6) {
                // Compilation Error
                String compileErr = firstNonBlank(compileOutput, message, "Compilation Error");
                response.setOutput(null);
                response.setError(compileErr);
                response.setStatusCode(HttpStatus.BAD_REQUEST.value());
                response.setStatusDescription("Compilation Error");
            } else if (statusId != null && statusId == 11) {
                // Runtime Error (SIGSEGV etc.)
                response.setOutput(stdout);
                response.setError(runtimeError(stderr, message, statusDescription));
                response.setStatusCode(HttpStatus.BAD_REQUEST.value());
                response.setStatusDescription(statusDescription != null ? statusDescription : "Runtime Error");
            } else {
                // Everything else (wrong answer, time limit, memory limit, internal error...)
                String err = firstNonBlank(stderr, message, compileOutput, statusDescription);
                response.setOutput(stdout);
                response.setError(err != null ? err : "Execution Error");
                response.setStatusCode(HttpStatus.BAD_REQUEST.value());
                response.setStatusDescription(statusDescription != null ? statusDescription : "Error");
            }

            if (time != null) response.setCpuTime(time);
            if (memory != null) response.setMemory(memory);

        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            log.error("Judge0 API call failed: {}", e.getMessage(), e);
            response.setOutput(null);
            response.setError("Code execution failed: " + e.getMessage());
            response.setStatusCode(500);
            response.setStatusDescription("Execution Failed");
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
     * GET /languages returns Judge0's list of supported languages.
     */
    public Object getSupportedLanguages() {
        try {
            return List.of(
                    Map.of("id", 62, "name", "Java", "monacoId", "java"),
                    Map.of("id", 71, "name", "Python 3", "monacoId", "python"),
                    Map.of("id", 54, "name", "C++ 17", "monacoId", "cpp"),
                    Map.of("id", 50, "name", "C", "monacoId", "c"),
                    Map.of("id", 63, "name", "JavaScript", "monacoId", "javascript")
            );
        } catch (Exception e) {
            log.error("Failed to fetch Judge0 languages: {}", e.getMessage(), e);
            return List.of();
        }
    }

    /**
     * Check Judge0 API service status.
     */
    public Map<String, Object> checkCredits() {
        Map<String, Object> status = new HashMap<>();
        try {
            HttpRequest hsReq = withAuth(HttpRequest.newBuilder()
                    .uri(URI.create(apiBaseUrl + "/about"))
                    .timeout(Duration.ofSeconds(15))
                    .GET())
                    .build();
            HttpResponse<String> httpResp = httpClient.send(hsReq, HttpResponse.BodyHandlers.ofString());
            Map<String, Object> about = httpResp.statusCode() == 200
                    ? objectMapper.readValue(httpResp.body(),
                        new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {})
                    : null;
            status.put("provider", "judge0");
            status.put("version", about != null ? about.get("version") : null);
            status.put("credits", -1);
            status.put("message", "Judge0 is self-hosted; no external credit limit.");
        } catch (Exception e) {
            status.put("provider", "judge0");
            status.put("version", null);
            status.put("credits", -1);
            status.put("message", "Unable to reach Judge0: " + e.getMessage());
        }
        return status;
    }

    /**
     * Get execution history for a user.
     */
    public List<CodeExecution> getHistory(Integer userId) {
        return codeExecutionRepository.findByUserIdOrderByExecutedAtDesc(userId);
    }

    private String decodeBase64(String encoded) {
        if (encoded == null || encoded.isEmpty()) return null;
        try {
            // Judge0 appends a stray newline to base64 payloads; use the MIME
            // decoder which tolerates embedded whitespace instead of failing.
            return new String(Base64.getMimeDecoder().decode(encoded));
        } catch (Exception e) {
            return encoded;
        }
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v;
        }
        return null;
    }

    private static Map<String, Object> mapOf(Object o) {
        if (!(o instanceof Map<?, ?> m)) return Map.of();
        Map<String, Object> out = new HashMap<>();
        m.forEach((k, v) -> out.put(String.valueOf(k), v));
        return out;
    }

    private static Integer intOf(Object o) {
        if (o instanceof Number n) return n.intValue();
        return null;
    }

    private static String strOf(Object o) {
        return o != null ? String.valueOf(o) : null;
    }

    private String runtimeError(String stderr, String message, String statusDescription) {
        return firstNonBlank(stderr, message, statusDescription, "Runtime Error");
    }

    /** Sliding one-minute window rate limit per user; oldest timestamps are pruned. */
    private void enforceRateLimit(Integer userId) {
        long now = System.currentTimeMillis();
        long windowMs = 60_000L;
        Deque<Long> window = recentExecutions.computeIfAbsent(String.valueOf(userId), k -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && now - window.peek() > windowMs) {
                window.poll();
            }
            // Rapid consecutive test-case evaluations in a loop (< 3000ms apart) belong to the same
            // submission/run action and must not consume multiple rate-limit tokens.
            Long lastExec = window.peekLast();
            if (lastExec != null && (now - lastExec) < 3_000L) {
                return;
            }
            if (window.size() >= rateLimitPerMinute) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Code execution rate limit exceeded. Try again shortly.");
            }
            window.addLast(now);
        }
    }
}