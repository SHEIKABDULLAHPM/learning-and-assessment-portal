package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.CodeExecutionRequest;
import com.miniprojects.learnandassessportal.dto.CodeExecutionResponse;
import com.miniprojects.learnandassessportal.dto.practice.PracticeRunResponse;
import com.miniprojects.learnandassessportal.dto.practice.PracticeSubmitResponse;
import com.miniprojects.learnandassessportal.model.PracticeProblem;
import com.miniprojects.learnandassessportal.model.PracticeProgress;
import com.miniprojects.learnandassessportal.model.PracticeSubmission;
import com.miniprojects.learnandassessportal.model.TestCase;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.PracticeProblemRepository;
import com.miniprojects.learnandassessportal.repository.PracticeProgressRepository;
import com.miniprojects.learnandassessportal.repository.PracticeSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.TestCaseRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.wrapper.CodeGenerationPipeline;
import com.miniprojects.learnandassessportal.service.wrapper.ValidationResult;
import com.miniprojects.learnandassessportal.service.wrapper.WrappedSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class PracticeExecutionService {

    private final PracticeProblemRepository problemRepository;
    private final TestCaseRepository testCaseRepository;
    private final PracticeSubmissionRepository submissionRepository;
    private final PracticeProgressRepository progressRepository;
    private final UserRepository userRepository;
    private final CodeGenerationPipeline codeGenerationPipeline;
    private final Judge0Service judge0Service;
    private final PracticeCooldownService cooldownService;

    /**
     * Executes code with custom manual input provided by the student.
     * Returns the program's output, execution time, and any error diagnostics.
     */
    public PracticeRunResponse runWithCustomInput(Long problemId, String sourceCode, String customStdin, Integer userId) {
        return runWithCustomInput(problemId, sourceCode, "java", customStdin, userId);
    }

    public PracticeRunResponse runWithCustomInput(Long problemId, String sourceCode, String language, String customStdin, Integer userId) {
        if (!cooldownService.checkAndRecordRun(userId)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait a moment before running again.");
        }

        PracticeProblem problem = problemRepository.findById(problemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Practice problem not found"));

        String lang = (language != null && !language.isBlank()) ? language.trim().toLowerCase() : "java";
        String effectiveCode = normalizeSourceCode(problem, sourceCode);

        // Stage 1: Pre-compilation Code Validation
        ValidationResult validation = codeGenerationPipeline.validate(problem, effectiveCode, lang);
        if (!validation.isValid()) {
            return PracticeRunResponse.builder()
                    .status(validation.getErrorType())
                    .passedTestCases(0)
                    .totalTestCases(1)
                    .error(validation.getErrorMessage())
                    .executionTime(0.0)
                    .build();
        }

        // Stage 2 & 3: Wrapper Generation
        WrappedSource wrapped;
        try {
            wrapped = codeGenerationPipeline.wrap(problem, effectiveCode, lang);
        } catch (Exception e) {
            log.error("Internal code generation failure: {}", e.getMessage(), e);
            return PracticeRunResponse.builder()
                    .status("INTERNAL_EXECUTION_ERROR")
                    .passedTestCases(0)
                    .totalTestCases(1)
                    .error("Internal code generation error: " + e.getMessage())
                    .executionTime(0.0)
                    .build();
        }

        CodeExecutionRequest req = new CodeExecutionRequest();
        req.setLanguage(lang);
        req.setSourceCode(wrapped.getSourceCode());
        req.setStdin(customStdin != null ? prepareStdinForExecution(customStdin) : "");

        CodeExecutionResponse res = judge0Service.executeCode(req, userId);

        String actual = res.getOutput() != null ? res.getOutput().trim() : "";
        boolean isCompileErr = isCompilationError(res);
        boolean isTimeout = res.getStatusDescription() != null && res.getStatusDescription().contains("Time Limit");
        boolean isMemErr = res.getStatusDescription() != null && (res.getStatusDescription().contains("Memory Limit") || (res.getError() != null && res.getError().contains("OutOfMemory")));
        boolean hasRuntimeErr = res.getError() != null && !res.getError().isBlank() && !isCompileErr && !isTimeout && !isMemErr;

        String finalStatus = "SUCCESS";
        String overallError = null;

        if (isCompileErr) {
            finalStatus = "COMPILATION_ERROR";
            overallError = wrapped.mapCompilerError(res.getError());
        } else if (isTimeout) {
            finalStatus = "TIME_LIMIT_EXCEEDED";
            overallError = "Execution timed out (Time Limit Exceeded).";
        } else if (isMemErr) {
            finalStatus = "MEMORY_LIMIT_EXCEEDED";
            overallError = "Memory Limit Exceeded.";
        } else if (hasRuntimeErr) {
            finalStatus = "RUNTIME_ERROR";
            overallError = sanitizeErrorOutput(res.getError());
        }

        double cpu = parseDoubleSafe(res.getCpuTime());

        PracticeRunResponse.PublicTestCaseResult result = PracticeRunResponse.PublicTestCaseResult.builder()
                .testCaseId(1L)
                .testCaseOrder(1)
                .passed(finalStatus.equals("SUCCESS"))
                .input(customStdin)
                .expectedOutput(null)
                .actualOutput(actual)
                .executionTime(res.getCpuTime())
                .error(overallError)
                .build();

        return PracticeRunResponse.builder()
                .status(finalStatus)
                .passedTestCases(finalStatus.equals("SUCCESS") ? 1 : 0)
                .totalTestCases(1)
                .publicResults(List.of(result))
                .error(overallError)
                .executionTime(cpu)
                .build();
    }

    /**
     * Executes ONLY public test cases for the problem.
     * Does not evaluate hidden test cases, does not update solved status, does not save submission.
     */
    public PracticeRunResponse runPublicTests(Long problemId, String sourceCode, Integer userId) {
        return runPublicTests(problemId, sourceCode, "java", userId);
    }

    public PracticeRunResponse runPublicTests(Long problemId, String sourceCode, String language, Integer userId) {
        if (!cooldownService.checkAndRecordRun(userId)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait a moment before running again.");
        }

        PracticeProblem problem = problemRepository.findById(problemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Practice problem not found"));

        List<TestCase> publicCases = testCaseRepository
                .findByProblem_ProblemIdAndIsHiddenOrderByTestCaseOrderAsc(problemId, false);

        String lang = (language != null && !language.isBlank()) ? language.trim().toLowerCase() : "java";
        String effectiveCode = normalizeSourceCode(problem, sourceCode);

        // Stage 1: Pre-compilation Code Validation
        ValidationResult validation = codeGenerationPipeline.validate(problem, effectiveCode, lang);
        if (!validation.isValid()) {
            return PracticeRunResponse.builder()
                    .status(validation.getErrorType())
                    .passedTestCases(0)
                    .totalTestCases(publicCases.size())
                    .error(validation.getErrorMessage())
                    .executionTime(0.0)
                    .build();
        }

        // Stage 2 & 3: Wrapper Generation
        WrappedSource wrapped;
        try {
            wrapped = codeGenerationPipeline.wrap(problem, effectiveCode, lang);
        } catch (Exception e) {
            log.error("Internal code generation failure: {}", e.getMessage(), e);
            return PracticeRunResponse.builder()
                    .status("INTERNAL_EXECUTION_ERROR")
                    .passedTestCases(0)
                    .totalTestCases(publicCases.size())
                    .error("Internal code generation error: " + e.getMessage())
                    .executionTime(0.0)
                    .build();
        }

        List<PracticeRunResponse.PublicTestCaseResult> results = new ArrayList<>();
        int passed = 0;
        double maxCpu = 0.0;
        String overallError = null;
        String detectedStatus = null;

        for (TestCase tc : publicCases) {
            CodeExecutionRequest req = new CodeExecutionRequest();
            req.setLanguage(lang);
            req.setSourceCode(wrapped.getSourceCode());
            req.setStdin(prepareStdinForExecution(tc.getInput()));

            CodeExecutionResponse res = judge0Service.executeCode(req, userId);

            String actual = res.getOutput() != null ? res.getOutput().trim() : "";
            String expected = tc.getExpectedOutput() != null ? tc.getExpectedOutput().trim() : "";
            boolean isCompileErr = isCompilationError(res);
            boolean isTimeout = res.getStatusDescription() != null && res.getStatusDescription().contains("Time Limit");
            boolean isMemErr = res.getStatusDescription() != null && (res.getStatusDescription().contains("Memory Limit") || (res.getError() != null && res.getError().contains("OutOfMemory")));
            boolean hasRuntimeErr = res.getError() != null && !res.getError().isBlank() && !isCompileErr && !isTimeout && !isMemErr;

            boolean isMatch = isOutputMatching(actual, expected) && !isCompileErr && !hasRuntimeErr && !isTimeout && !isMemErr;

            if (isMatch) {
                passed++;
            }

            if (res.getError() != null && !res.getError().isBlank() && overallError == null) {
                if (isCompileErr) {
                    overallError = wrapped.mapCompilerError(res.getError());
                    detectedStatus = "COMPILATION_ERROR";
                } else if (isTimeout) {
                    overallError = "Execution timed out (Time Limit Exceeded).";
                    detectedStatus = "TIME_LIMIT_EXCEEDED";
                } else if (isMemErr) {
                    overallError = "Memory Limit Exceeded.";
                    detectedStatus = "MEMORY_LIMIT_EXCEEDED";
                } else {
                    overallError = sanitizeErrorOutput(res.getError());
                    detectedStatus = "RUNTIME_ERROR";
                }
            }

            double cpu = parseDoubleSafe(res.getCpuTime());
            if (cpu > maxCpu) maxCpu = cpu;

            results.add(PracticeRunResponse.PublicTestCaseResult.builder()
                    .testCaseId(tc.getTestCaseId())
                    .testCaseOrder(tc.getTestCaseOrder())
                    .passed(isMatch)
                    .input(tc.getInput())
                    .expectedOutput(tc.getExpectedOutput())
                    .actualOutput(actual)
                    .executionTime(res.getCpuTime())
                    .error(res.getError() != null && isCompileErr ? wrapped.mapCompilerError(res.getError()) : (res.getError() != null ? sanitizeErrorOutput(res.getError()) : null))
                    .build());

            // If compilation error, no need to run remaining public test cases
            if (isCompileErr) {
                break;
            }
        }

        String finalStatus = "ACCEPTED";
        if (detectedStatus != null) {
            finalStatus = detectedStatus;
        } else if (passed < publicCases.size()) {
            finalStatus = "WRONG_ANSWER";
        }

        return PracticeRunResponse.builder()
                .status(finalStatus)
                .passedTestCases(passed)
                .totalTestCases(publicCases.size())
                .publicResults(results)
                .error(overallError)
                .executionTime(maxCpu)
                .build();
    }

    /**
     * Executes public + hidden test cases, records official submission, enforces 15-second cooldown,
     * updates student progress, and returns result with hidden inputs strictly protected.
     */
    public PracticeSubmitResponse submitSolution(Long problemId, String sourceCode, Integer userId) {
        return submitSolution(problemId, sourceCode, "java", userId);
    }

    @Transactional
    public PracticeSubmitResponse submitSolution(Long problemId, String sourceCode, String language, Integer userId) {
        long remainingCooldown = cooldownService.checkAndRecordSubmit(userId, problemId);
        if (remainingCooldown > 0) {
            return PracticeSubmitResponse.builder()
                    .status("SUBMISSION_COOLDOWN")
                    .code("SUBMIT_COOLDOWN")
                    .remainingSeconds(remainingCooldown)
                    .retryAfter(remainingCooldown)
                    .cooldownSeconds(remainingCooldown)
                    .error("Submission cooldown active. Please wait " + remainingCooldown + "s before submitting again.")
                    .build();
        }

        PracticeProblem problem = problemRepository.findById(problemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Practice problem not found"));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        List<TestCase> allCases = testCaseRepository.findByProblem_ProblemIdOrderByTestCaseOrderAsc(problemId);

        String lang = (language != null && !language.isBlank()) ? language.trim().toLowerCase() : "java";
        String effectiveCode = normalizeSourceCode(problem, sourceCode);

        // Stage 1: Pre-compilation Code Validation
        ValidationResult validation = codeGenerationPipeline.validate(problem, effectiveCode, lang);
        if (!validation.isValid()) {
            PracticeSubmission submission = PracticeSubmission.builder()
                    .problem(problem)
                    .user(user)
                    .sourceCode(sourceCode)
                    .language(lang)
                    .status(PracticeSubmission.SubmissionStatus.COMPILATION_ERROR)
                    .passedTestCases(0)
                    .totalTestCases(allCases.size())
                    .score(0.0)
                    .executionTime(0.0)
                    .memoryUsage(0L)
                    .errorType(validation.getErrorType())
                    .error(validation.getErrorMessage())
                    .submittedAt(LocalDateTime.now())
                    .build();
            PracticeSubmission saved = submissionRepository.save(submission);
            updateStudentProgress(user, problem, false, 0.0);

            return PracticeSubmitResponse.builder()
                    .submissionId(saved.getSubmissionId())
                    .status(validation.getErrorType())
                    .passedTestCases(0)
                    .totalTestCases(allCases.size())
                    .executionTime(0.0)
                    .memoryUsage(0L)
                    .error(validation.getErrorMessage())
                    .publicResults(List.of())
                    .cooldownSeconds(15L)
                    .build();
        }

        // Stage 2 & 3: Wrapper Generation
        WrappedSource wrapped;
        try {
            wrapped = codeGenerationPipeline.wrap(problem, effectiveCode, lang);
        } catch (Exception e) {
            log.error("Internal code generation error: {}", e.getMessage(), e);
            return PracticeSubmitResponse.builder()
                    .status("INTERNAL_EXECUTION_ERROR")
                    .passedTestCases(0)
                    .totalTestCases(allCases.size())
                    .error("Internal execution error during code generation: " + e.getMessage())
                    .cooldownSeconds(15L)
                    .build();
        }

        List<PracticeRunResponse.PublicTestCaseResult> publicResults = new ArrayList<>();
        int passed = 0;
        double maxCpu = 0.0;
        long maxMem = 0L;
        String firstError = null;
        String errorType = null;
        boolean compileFailed = false;

        for (TestCase tc : allCases) {
            CodeExecutionRequest req = new CodeExecutionRequest();
            req.setLanguage(lang);
            req.setSourceCode(wrapped.getSourceCode());
            req.setStdin(prepareStdinForExecution(tc.getInput()));

            CodeExecutionResponse res = judge0Service.executeCode(req, userId);

            String actual = res.getOutput() != null ? res.getOutput().trim() : "";
            String expected = tc.getExpectedOutput() != null ? tc.getExpectedOutput().trim() : "";
            boolean isCompileErr = isCompilationError(res);
            boolean isTimeout = res.getStatusDescription() != null && res.getStatusDescription().contains("Time Limit");
            boolean isMemErr = res.getStatusDescription() != null && (res.getStatusDescription().contains("Memory Limit") || (res.getError() != null && res.getError().contains("OutOfMemory")));
            boolean hasRuntimeErr = res.getError() != null && !res.getError().isBlank() && !isCompileErr && !isTimeout && !isMemErr;

            boolean isMatch = isOutputMatching(actual, expected) && !isCompileErr && !hasRuntimeErr && !isTimeout && !isMemErr;

            if (isMatch) {
                passed++;
            }

            if (res.getError() != null && !res.getError().isBlank() && firstError == null) {
                if (isCompileErr) {
                    firstError = wrapped.mapCompilerError(res.getError());
                    errorType = "COMPILATION_ERROR";
                    compileFailed = true;
                } else if (isTimeout) {
                    firstError = "Execution timed out (Time Limit Exceeded).";
                    errorType = "TIME_LIMIT_EXCEEDED";
                } else if (isMemErr) {
                    firstError = "Memory Limit Exceeded.";
                    errorType = "MEMORY_LIMIT_EXCEEDED";
                } else {
                    firstError = sanitizeErrorOutput(res.getError());
                    errorType = "RUNTIME_ERROR";
                }
            }

            double cpu = parseDoubleSafe(res.getCpuTime());
            if (cpu > maxCpu) maxCpu = cpu;
            long mem = parseLongSafe(res.getMemory());
            if (mem > maxMem) maxMem = mem;

            // Add public test cases with details, and hidden test cases masked
            if (!Boolean.TRUE.equals(tc.getIsHidden())) {
                publicResults.add(PracticeRunResponse.PublicTestCaseResult.builder()
                        .testCaseId(tc.getTestCaseId())
                        .testCaseOrder(tc.getTestCaseOrder())
                        .passed(isMatch)
                        .isHidden(false)
                        .input(tc.getInput())
                        .expectedOutput(tc.getExpectedOutput())
                        .actualOutput(actual)
                        .executionTime(res.getCpuTime())
                        .error(res.getError() != null && isCompileErr ? wrapped.mapCompilerError(res.getError()) : (res.getError() != null ? sanitizeErrorOutput(res.getError()) : null))
                        .build());
            } else {
                publicResults.add(PracticeRunResponse.PublicTestCaseResult.builder()
                        .testCaseId(tc.getTestCaseId())
                        .testCaseOrder(tc.getTestCaseOrder())
                        .passed(isMatch)
                        .isHidden(true)
                        .input(null)
                        .expectedOutput(null)
                        .actualOutput(null)
                        .executionTime(res.getCpuTime())
                        .error(null)
                        .build());
            }

            // If compilation error, skip remaining tests
            if (compileFailed) {
                break;
            }
        }

        // Determine final submission status
        String status;
        if (compileFailed) {
            status = "COMPILATION_ERROR";
        } else if ("TIME_LIMIT_EXCEEDED".equals(errorType)) {
            status = "TIME_LIMIT_EXCEEDED";
        } else if ("MEMORY_LIMIT_EXCEEDED".equals(errorType)) {
            status = "MEMORY_LIMIT_EXCEEDED";
        } else if ("RUNTIME_ERROR".equals(errorType)) {
            status = "RUNTIME_ERROR";
        } else if (passed == allCases.size() && allCases.size() > 0) {
            status = "ACCEPTED";
        } else {
            status = "WRONG_ANSWER";
        }

        PracticeSubmission.SubmissionStatus submissionStatus = mapToSubmissionStatus(status);

        PracticeSubmission submission = PracticeSubmission.builder()
                .problem(problem)
                .user(user)
                .sourceCode(sourceCode)
                .language("java")
                .status(submissionStatus)
                .passedTestCases(passed)
                .totalTestCases(allCases.size())
                .score(allCases.isEmpty() ? 0.0 : ((double) passed / allCases.size()) * 100.0)
                .executionTime(maxCpu)
                .memoryUsage(maxMem)
                .errorType(status.equals("ACCEPTED") ? null : status)
                .error(firstError)
                .submittedAt(LocalDateTime.now())
                .build();

        PracticeSubmission saved = submissionRepository.save(submission);

        // Update Student Progress
        updateStudentProgress(user, problem, status.equals("ACCEPTED"), maxCpu);

        return PracticeSubmitResponse.builder()
                .submissionId(saved.getSubmissionId())
                .status(status)
                .passedTestCases(passed)
                .totalTestCases(allCases.size())
                .executionTime(maxCpu)
                .memoryUsage(maxMem)
                .error(firstError)
                .publicResults(publicResults)
                .cooldownSeconds(15L)
                .build();
    }

    private void updateStudentProgress(User user, PracticeProblem problem, boolean isAccepted, double executionTime) {
        PracticeProgress progress = progressRepository
                .findByUser_UserIdAndProblem_ProblemId(user.getUserId(), problem.getProblemId())
                .orElseGet(() -> PracticeProgress.builder()
                        .user(user)
                        .problem(problem)
                        .solved(false)
                        .attemptCount(0)
                        .build());

        progress.setAttemptCount(progress.getAttemptCount() + 1);
        progress.setLastAttemptAt(LocalDateTime.now());

        if (isAccepted) {
            progress.setSolved(true);
            if (progress.getFirstSolvedAt() == null) {
                progress.setFirstSolvedAt(LocalDateTime.now());
            }
            progress.setLastSolvedAt(LocalDateTime.now());

            if (executionTime > 0) {
                if (progress.getBestExecutionTime() == null || executionTime < progress.getBestExecutionTime()) {
                    progress.setBestExecutionTime(executionTime);
                }
            }
        }

        progressRepository.save(progress);
    }

    private boolean isCompilationError(CodeExecutionResponse res) {
        if (res == null) return false;
        if (res.getStatusDescription() != null && res.getStatusDescription().toLowerCase().contains("compilation")) {
            return true;
        }
        if (res.getError() != null) {
            String err = res.getError().toLowerCase();
            return err.contains("error:") || err.contains("javac") || err.contains("compile_output");
        }
        return false;
    }

    private String sanitizeErrorOutput(String error) {
        if (error == null) return null;
        return error.replaceAll("/var/local/lib/isolate/\\d+/", "")
                .replaceAll("EmbeddedMain", "Main")
                .trim();
    }

    private PracticeSubmission.SubmissionStatus mapToSubmissionStatus(String status) {
        try {
            return PracticeSubmission.SubmissionStatus.valueOf(status);
        } catch (Exception e) {
            return PracticeSubmission.SubmissionStatus.ERROR;
        }
    }

    private double parseDoubleSafe(String val) {
        if (val == null || val.isBlank()) return 0.0;
        try { return Double.parseDouble(val.trim()); } catch (Exception e) { return 0.0; }
    }

    private long parseLongSafe(String val) {
        if (val == null || val.isBlank()) return 0L;
        try { return Long.parseLong(val.trim()); } catch (Exception e) { return 0L; }
    }

    private String normalizeSourceCode(PracticeProblem problem, String sourceCode) {
        if (sourceCode == null || problem == null) {
            return sourceCode;
        }

        // If the code contains a main method, it is a full runnable program; leave untouched!
        if (java.util.regex.Pattern.compile("\\b(?:public\\s+)?static\\s+void\\s+main\\s*\\(").matcher(sourceCode).find()) {
            return sourceCode;
        }

        if (problem.getMethodName() == null) {
            return sourceCode;
        }
        String trimmed = sourceCode.trim();
        String methodName = problem.getMethodName().trim();
        if (methodName.isEmpty()) {
            return sourceCode;
        }

        // 1. If wrapped in class Solution { ... }, strip class Solution
        java.util.regex.Pattern classPattern = java.util.regex.Pattern.compile(
                "^\\s*(?:public\\s+)?class\\s+Solution\\s*\\{", java.util.regex.Pattern.MULTILINE);
        java.util.regex.Matcher classMatcher = classPattern.matcher(trimmed);
        if (classMatcher.find()) {
            int openIdx = classMatcher.end() - 1;
            int depth = 0;
            int closeIdx = -1;
            for (int i = openIdx; i < trimmed.length(); i++) {
                char c = trimmed.charAt(i);
                if (c == '{') depth++;
                else if (c == '}') {
                    depth--;
                    if (depth == 0) {
                        closeIdx = i;
                        break;
                    }
                }
            }
            if (closeIdx > openIdx && trimmed.substring(closeIdx + 1).trim().isEmpty()) {
                trimmed = trimmed.substring(openIdx + 1, closeIdx).trim();
            }
        }

        // 2. If wrapped in methodName(...) { ... }, strip the method header and closing brace
        java.util.regex.Pattern methodPattern = java.util.regex.Pattern.compile(
                "^(?:public|protected|private|static|\\s)*\\b[\\w<>\\[\\]]+\\s+"
                        + java.util.regex.Pattern.quote(methodName) + "\\s*\\([^)]*\\)\\s*\\{",
                java.util.regex.Pattern.MULTILINE);
        java.util.regex.Matcher methodMatcher = methodPattern.matcher(trimmed);
        if (methodMatcher.find()) {
            int openIdx = methodMatcher.end() - 1;
            int depth = 0;
            int closeIdx = -1;
            for (int i = openIdx; i < trimmed.length(); i++) {
                char c = trimmed.charAt(i);
                if (c == '{') depth++;
                else if (c == '}') {
                    depth--;
                    if (depth == 0) {
                        closeIdx = i;
                        break;
                    }
                }
            }
            if (closeIdx > openIdx && trimmed.substring(closeIdx + 1).trim().isEmpty()) {
                return trimmed.substring(openIdx + 1, closeIdx).trim();
            }
        }

        return trimmed;
    }

    /**
     * Prepares stdin for execution, normalizing JSON-formatted arrays or quoted strings
     * so that standard `Scanner` or `BufferedReader` can read tokens seamlessly.
     */
    public static String prepareStdinForExecution(String rawInput) {
        if (rawInput == null || rawInput.isBlank()) return "";
        String[] lines = rawInput.split("\r?\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("[") && line.endsWith("]")) {
                line = line.replaceAll("[\\[\\],]", " ").replaceAll("\\s+", " ").trim();
            } else if (line.startsWith("\"") && line.endsWith("\"") && line.length() >= 2) {
                line = line.substring(1, line.length() - 1);
            }
            sb.append(line);
            if (i < lines.length - 1) {
                sb.append("\n");
            }
        }
        return sb.toString();
    }

    /**
     * Flexible output matcher that validates logical correctness across various
     * student answer styles, whitespace variations, and formatting conventions.
     */
    public static boolean isOutputMatching(String actual, String expected) {
        if (actual == null && expected == null) return true;
        if (actual == null || expected == null) return false;

        String a = actual.trim();
        String e = expected.trim();

        // 1. Direct exact match
        if (a.equals(e)) return true;

        // 2. Normalize line endings (\r\n -> \n) and compare
        String aNorm = a.replace("\r\n", "\n").replace("\r", "\n").trim();
        String eNorm = e.replace("\r\n", "\n").replace("\r", "\n").trim();
        if (aNorm.equals(eNorm)) return true;

        // 3. Normalized whitespace comparison (collapse consecutive spaces)
        String aCollapsed = aNorm.replaceAll("[ \\t]+", " ");
        String eCollapsed = eNorm.replaceAll("[ \\t]+", " ");
        if (aCollapsed.equals(eCollapsed)) return true;

        // 4. Case-insensitive boolean match ("true" vs "True")
        if (("true".equalsIgnoreCase(e) || "false".equalsIgnoreCase(e)) && a.equalsIgnoreCase(e)) {
            return true;
        }

        // 5. String literal quotation matching (e.g. "hello" vs hello)
        String aUnquoted = stripOuterQuotes(a);
        String eUnquoted = stripOuterQuotes(e);
        if (aUnquoted.equals(eUnquoted)) return true;

        // 6. Array / Collection representation matching (e.g. "[0, 1]" vs "0 1" vs "0, 1")
        String aCleanArray = cleanArrayRepresentation(a);
        String eCleanArray = cleanArrayRepresentation(e);
        if (!aCleanArray.isEmpty() && aCleanArray.equals(eCleanArray)) {
            return true;
        }

        // 7. Multi-line trimmed line-by-line comparison.
        // Multi-line inputs only — a single-line pair would recurse into itself
        // with identical arguments (split("\n") on a single line returns the
        // whole string), causing infinite recursion / StackOverflowError.
        String[] aLines = aNorm.split("\n");
        String[] eLines = eNorm.split("\n");
        if (aLines.length == eLines.length && aLines.length > 1) {
            boolean allLinesMatch = true;
            for (int i = 0; i < aLines.length; i++) {
                if (!isOutputMatching(aLines[i], eLines[i])) {
                    allLinesMatch = false;
                    break;
                }
            }
            if (allLinesMatch) return true;
        }

        return false;
    }

    private static String stripOuterQuotes(String s) {
        if (s == null) return "";
        s = s.trim();
        if (s.length() >= 2 && ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'")))) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }

    private static String cleanArrayRepresentation(String s) {
        if (s == null) return "";
        return s.replaceAll("[\\[\\]{},]", " ").replaceAll("\\s+", " ").trim();
    }
}
