package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentSubmission;
import com.miniprojects.learnandassessportal.model.ExecutionJob;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.ExecutionJobRepository;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import jakarta.annotation.PostConstruct;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Centralized execution scheduler responsible for:
 * - Routing jobs to the correct execution pool based on assessment type
 * - Managing pool-based concurrency limits (backpressure)
 * - Preventing duplicate executions via idempotency keys
 * - Dispatching assigned jobs to pool-specific executors
 * - Handling stuck job recovery and infrastructure retry
 * - Emitting real-time status updates via WebSocket
 * - Lifecycle validation before execution
 *
 * <p>This service does NOT execute code itself — it only manages the job lifecycle
 * and delegates actual execution to pool-specific executors.</p>
 */
@Service
@Slf4j
public class ExecutionSchedulerService {

    private final ExecutionJobRepository executionJobRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final AssessmentSubmissionRepository submissionRepository;
    private final ApplicationContext applicationContext;

    // ─── Pool executor registry (lazy-loaded to avoid circular dependency) ──
    private final Map<ExecutionJob.ExecutionPool, PoolExecutor> poolExecutors = new ConcurrentHashMap<>();
    private volatile boolean executorsInitialized = false;

    // ─── Pool capacity configuration ─────────────────────────────

    @Value("${execution.pool.programming.max-concurrent:20}")
    private int programmingPoolMaxConcurrent;

    @Value("${execution.pool.linux.max-concurrent:10}")
    private int linuxPoolMaxConcurrent;

    @Value("${execution.pool.web-static.max-concurrent:15}")
    private int webStaticPoolMaxConcurrent;

    @Value("${execution.pool.web-dynamic.max-concurrent:10}")
    private int webDynamicMaxConcurrent;

    @Value("${execution.pool.ml.max-concurrent:5}")
    private int mlPoolMaxConcurrent;

    @Value("${execution.pool.networking.max-concurrent:8}")
    private int networkingPoolMaxConcurrent;

    @Value("${execution.pool.stuck-job-timeout-seconds:120}")
    private int stuckJobTimeoutSeconds;

    /** In-memory concurrency counter per pool (reset by the scheduled sweep). */

    public ExecutionSchedulerService(
            ExecutionJobRepository executionJobRepository,
            SimpMessagingTemplate messagingTemplate,
            AssessmentRepository assessmentRepository,
            AssessmentAttemptRepository attemptRepository,
            AssessmentSubmissionRepository submissionRepository,
            ApplicationContext applicationContext) {
        this.executionJobRepository = executionJobRepository;
        this.messagingTemplate = messagingTemplate;
        this.assessmentRepository = assessmentRepository;
        this.attemptRepository = attemptRepository;
        this.submissionRepository = submissionRepository;
        this.applicationContext = applicationContext;
    }

    /**
     * Lazily discover and register all PoolExecutor beans.
     * Uses ApplicationContext to avoid circular dependency:
     * ExecutionSchedulerService → PoolExecutor → Judge0Service → ExecutionSchedulerService
     */
    @PostConstruct
    public void discoverPoolExecutors() {
        try {
            Map<String, PoolExecutor> beans = applicationContext.getBeansOfType(PoolExecutor.class);
            for (PoolExecutor executor : beans.values()) {
                poolExecutors.put(executor.getPool(), executor);
                log.info("Registered pool executor for pool: {}", executor.getPool());
            }
            executorsInitialized = true;
            log.info("Discovered {} pool executors", poolExecutors.size());
        } catch (Exception e) {
            // Executors may not be fully initialized yet due to circular dependency.
            // They will be discovered on first use.
            log.warn("Deferred pool executor discovery: {}", e.getMessage());
        }
    }

    /** Ensures pool executors are discovered (for first-use lazy init). */
    private void ensureExecutors() {
        if (!executorsInitialized) {
            discoverPoolExecutors();
        }
    }

    // ─── Public API ──────────────────────────────────────────────

    /**
     * Submits an execution job. Creates the job record, checks idempotency,
     * routes to the correct pool, validates lifecycle, and dispatches to
     * the pool executor if capacity is available.
     *
     * @return the created/already-existing job
     */
    @Transactional
    public ExecutionJob submitJob(ExecutionJob job) {
        // 1. Idempotency check — prevent duplicate executions
        if (job.getIdempotencyKey() != null) {
            Optional<ExecutionJob> existing = executionJobRepository
                    .findByIdempotencyKey(job.getIdempotencyKey());
            if (existing.isPresent()) {
                log.debug("Duplicate execution prevented for key: {}", job.getIdempotencyKey());
                return existing.get();
            }
        }

        // 2. Lifecycle validation before execution
        validateLifecycle(job);

        // 3. Route to the correct execution pool
        ExecutionJob.ExecutionPool pool = routeToPool(job);
        job.setExecutionPool(pool);

        // 4. Check pool capacity (backpressure)
        long active = executionJobRepository.countActiveByPool(pool);
        int maxConcurrent = getMaxConcurrent(pool);
        if (active >= maxConcurrent) {
            log.info("Pool {} at capacity ({}/{}), job {} queued",
                    pool, active, maxConcurrent, job.getJobId());
            // Job stays QUEUED — the scheduled processor will pick it up
        } else {
            job.setStatus(ExecutionJob.JobStatus.ASSIGNED);
        }

        // 5. Persist the job
        ExecutionJob saved = executionJobRepository.save(job);

        // 6. Emit WebSocket status update
        emitStatusUpdate(saved);

        log.info("Execution job {} created: pool={}, kind={}, language={}, status={}",
                saved.getJobId(), pool, saved.getAssessmentKind(),
                saved.getLanguageRuntime(), saved.getStatus());

        // 7. Dispatch to pool executor if assigned.
        //    Dispatch happens AFTER the transaction commits: the worker writes
        //    the job's status on its own connection, and an open transaction
        //    here would let this transaction's stale ASSIGNED write land last
        //    and undo the worker's terminal status (→ the job looked stuck and
        //    was executed a second time by the recovery sweep).
        if (saved.getStatus() == ExecutionJob.JobStatus.ASSIGNED) {
            dispatchAfterCommit(saved);
        }

        return saved;
    }

    /**
     * Dispatches a job to its pool executor once the current transaction has
     * committed. Falls back to dispatching inline when no transaction is active.
     */
    private void dispatchAfterCommit(ExecutionJob job) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            dispatchToExecutor(job);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                dispatchToExecutor(job);
            }
        });
    }

    /**
     * Creates an ExecutionJob from an AssessmentSubmission and assessment metadata.
     */
    @Transactional
    public ExecutionJob createJobFromSubmission(AssessmentSubmission submission, Assessment assessment,
                                                  AssessmentQuestion question, boolean isFinal,
                                                  String sourceCode, String stdin, String language) {
        // Build the idempotency key from the submission identity
        String idempotencyKey = buildIdempotencyKey(
                assessment.getAssessmentId(),
                submission.getAttempt() != null ? submission.getAttempt().getAttemptId() : null,
                question.getQuestionId(),
                sourceCode);

        ExecutionJob job = ExecutionJob.builder()
                .idempotencyKey(idempotencyKey)
                .assessment(assessment)
                .attempt(submission.getAttempt())
                .submission(submission)
                .question(question)
                .student(submission.getStudent())
                .assessmentKind(resolveAssessmentKind(assessment))
                .languageRuntime(resolveLanguageRuntime(assessment, language))
                .sourceCode(sourceCode)
                .stdin(stdin)
                .isFinalSubmission(isFinal)
                .maxRetries(2)
                .build();

        return submitJob(job);
    }

    // ─── Lifecycle Validation (Section 10) ───────────────────────

    /**
     * Validates assessment and attempt state at every critical stage before execution.
     * Prevents execution after attempt/assessment expiration, attempt termination,
     * or unauthorized access.
     *
     * @throws IllegalStateException if any validation fails
     */
    private void validateLifecycle(ExecutionJob job) {
        // 1. Verify assessment exists
        Assessment assessment = job.getAssessment();
        if (assessment == null || assessment.getAssessmentId() == null) {
            throw new IllegalStateException("Execution rejected: assessment not found");
        }

        // 2. Verify student exists
        User student = job.getStudent();
        if (student == null || student.getUserId() == null) {
            throw new IllegalStateException("Execution rejected: student not found");
        }

        // 3. Verify attempt if present — must be in an active state
        AssessmentAttempt attempt = job.getAttempt();
        if (attempt != null && attempt.getAttemptId() != null) {
            Set<AssessmentAttempt.AttemptStatus> activeAttemptStatuses = Set.of(
                    AssessmentAttempt.AttemptStatus.CREATED,
                    AssessmentAttempt.AttemptStatus.ELIGIBLE,
                    AssessmentAttempt.AttemptStatus.STARTED,
                    AssessmentAttempt.AttemptStatus.IN_PROGRESS
            );
            if (!activeAttemptStatuses.contains(attempt.getStatus())) {
                log.warn("Execution rejected for job {}: attempt {} is in terminal status {}",
                        job.getJobId(), attempt.getAttemptId(), attempt.getStatus());
                throw new IllegalStateException(
                        "Execution rejected: attempt is " + attempt.getStatus()
                        + " — only active attempts can execute code");
            }

            // 4. Verify attempt belongs to this student
            if (attempt.getStudent() != null
                    && !attempt.getStudent().getUserId().equals(student.getUserId())) {
                log.warn("Execution rejected for job {}: attempt {} does not belong to student {}",
                        job.getJobId(), attempt.getAttemptId(), student.getUserId());
                throw new IllegalStateException("Execution rejected: attempt does not belong to this student");
            }

            // 5. Verify assessment has not expired (check effective deadline)
            if (attempt.getEffectiveDeadlineAt() != null
                    && AssessmentSlotTimeUtil.nowDateTime().isAfter(attempt.getEffectiveDeadlineAt())) {
                log.warn("Execution rejected for job {}: attempt {} has expired (deadline={})",
                        job.getJobId(), attempt.getAttemptId(), attempt.getEffectiveDeadlineAt());
                throw new IllegalStateException("Execution rejected: attempt has expired");
            }
        }

        // 6. Verify submission if present — must reference valid data
        AssessmentSubmission submission = job.getSubmission();
        if (submission != null && submission.getSubmissionId() != null) {
            if (submission.getSourceCode() == null || submission.getSourceCode().isBlank()) {
                throw new IllegalStateException("Execution rejected: submission has no source code");
            }
        }

        // 7. Verify source code is present
        if (job.getSourceCode() == null || job.getSourceCode().isBlank()) {
            throw new IllegalStateException("Execution rejected: no source code provided");
        }
    }

    /**
     * Marks a job as running and records the worker/container ID.
     */
    @Transactional
    public void markRunning(Long jobId, String workerId) {
        ExecutionJob job = executionJobRepository.findById(jobId).orElse(null);
        if (job == null || job.getStatus() == ExecutionJob.JobStatus.COMPLETED
                || job.getStatus() == ExecutionJob.JobStatus.CANCELLED
                || job.getStatus() == ExecutionJob.JobStatus.FAILED) {
            // A terminal job is never resurrected. FAILED in particular is
            // reached by the stuck-job recovery sweep; letting a late worker
            // flip it back to RUNNING would re-run the student's code.
            return;
        }
        job.setStatus(ExecutionJob.JobStatus.RUNNING);
        job.setStartedAt(LocalDateTime.now());
        if (workerId != null) {
            job.setWorkerId(workerId);
        }
        executionJobRepository.save(job);
        emitStatusUpdate(job);
    }

    /**
     * Marks a job as completed with the given result.
     * Also persists the result back to the linked AssessmentSubmission.
     */
    @Transactional
    public void markCompleted(Long jobId, ExecutionJob.ResultStatus resultStatus,
                               String output, String error, String cpuTime, String memory) {
        ExecutionJob job = executionJobRepository.findById(jobId).orElse(null);
        if (job == null) return;

        // Re-validate lifecycle before result persistence (Section 10)
        if (!canAcceptResult(job)) {
            log.warn("Rejecting stale result for job {}: assessment/attempt no longer valid", jobId);
            return;
        }

        job.setStatus(ExecutionJob.JobStatus.COMPLETED);
        job.setResultStatus(resultStatus);
        job.setOutput(output);
        job.setError(error);
        job.setCpuTime(cpuTime);
        job.setMemory(memory);
        job.setCompletedAt(LocalDateTime.now());
        job.setWallTimeMs(job.getStartedAt() != null
                ? java.time.Duration.between(job.getStartedAt(), job.getCompletedAt()).toMillis()
                : null);

        // Classify the error
        job.setErrorCategory(classifyError(resultStatus));

        executionJobRepository.save(job);
        emitStatusUpdate(job);

        // Persist result back to AssessmentSubmission (Section 6 bridge)
        persistResultToSubmission(job);
    }

    /**
     * Marks a job as failed — infrastructure failure if retryable, student error otherwise.
     */
    @Transactional
    public void markFailed(Long jobId, ExecutionJob.ResultStatus resultStatus, String error) {
        ExecutionJob job = executionJobRepository.findById(jobId).orElse(null);
        if (job == null) return;

        job.setError(resultStatus != null ? resultStatus.name() : "UNKNOWN_ERROR");
        if (error != null) {
            job.setError(error);
        }
        job.setResultStatus(resultStatus);
        job.setErrorCategory(classifyError(resultStatus));

        // Retry eligibility must be evaluated on the error category and the
        // retry budget, NOT on the job's current status. ExecutionJob.canRetry()
        // additionally requires the status to already be FAILED/TIMEOUT, which is
        // never true here (the job is RUNNING/ASSIGNED) — so the retry branch
        // used to be unreachable and every infrastructure failure ended the job
        // permanently.
        boolean retryable = job.isInfrastructureError()
                && job.getRetryCount() < job.getMaxRetries();

        if (retryable) {
            job.setRetryCount(job.getRetryCount() + 1);
            job.setStatus(ExecutionJob.JobStatus.QUEUED); // Re-queue for retry
            job.setWorkerId(null);
            job.setStartedAt(null);
            job.setCompletedAt(null);
            log.info("Re-queueing infrastructure job {} for retry (attempt {}/{})",
                    jobId, job.getRetryCount(), job.getMaxRetries());
        } else {
            job.setStatus(ExecutionJob.JobStatus.FAILED);
            job.setCompletedAt(LocalDateTime.now());
        }

        executionJobRepository.save(job);
        emitStatusUpdate(job);

        // For terminal failures, persist the error to the submission
        if (job.getStatus() == ExecutionJob.JobStatus.FAILED) {
            persistResultToSubmission(job);
        }
    }

    /**
     * Marks a job as timed out.
     */
    @Transactional
    public void markTimeout(Long jobId) {
        markFailed(jobId, ExecutionJob.ResultStatus.TIMEOUT, "Execution timed out");
    }

    /**
     * Cancels a job (e.g., attempt expired, assessment cancelled).
     */
    @Transactional
    public void markCancelled(Long jobId) {
        ExecutionJob job = executionJobRepository.findById(jobId).orElse(null);
        if (job == null) return;

        job.setStatus(ExecutionJob.JobStatus.CANCELLED);
        job.setResultStatus(ExecutionJob.ResultStatus.SYSTEM_ERROR);
        job.setErrorCategory(ExecutionJob.ErrorCategory.INFRASTRUCTURE_ERROR);
        job.setCompletedAt(LocalDateTime.now());
        executionJobRepository.save(job);
        emitStatusUpdate(job);
    }

    // ─── Executor Dispatch ───────────────────────────────────────

    /**
     * Dispatches an assigned job to the appropriate pool executor for async execution.
     * Falls back to PROGRAMMING pool if the specific executor is not found.
     */
    private void dispatchToExecutor(ExecutionJob job) {
        ensureExecutors();

        PoolExecutor executor = poolExecutors.get(job.getExecutionPool());
        if (executor == null) {
            log.warn("No executor found for pool {}, falling back to PROGRAMMING", job.getExecutionPool());
            executor = poolExecutors.get(ExecutionJob.ExecutionPool.PROGRAMMING);
        }
        if (executor == null) {
            log.error("No executor available for job {} in pool {}", job.getJobId(), job.getExecutionPool());
            markFailed(job.getJobId(), ExecutionJob.ResultStatus.WORKER_UNAVAILABLE,
                    "No executor available for pool " + job.getExecutionPool());
            return;
        }

        try {
            log.info("Dispatching job {} to {} executor", job.getJobId(), job.getExecutionPool());
            executor.executeAsync(job);
        } catch (Exception e) {
            log.error("Failed to dispatch job {} to {} executor: {}",
                    job.getJobId(), job.getExecutionPool(), e.getMessage(), e);
            markFailed(job.getJobId(), ExecutionJob.ResultStatus.EXECUTION_SERVICE_ERROR,
                    "Executor dispatch failed: " + e.getMessage());
        }
    }

    // ─── Result → Submission Bridge ──────────────────────────────

    /**
     * Persists the execution result back to the linked AssessmentSubmission.
     * This bridges async execution results into the existing submission/scoring model.
     */
    private void persistResultToSubmission(ExecutionJob job) {
        if (job.getSubmission() == null || job.getSubmission().getSubmissionId() == null) {
            return; // No linked submission — standalone execution job
        }

        try {
            AssessmentSubmission submission = submissionRepository
                    .findById(job.getSubmission().getSubmissionId()).orElse(null);
            if (submission == null) return;

            // Update submission with execution results
            submission.setOutput(job.getOutput());
            submission.setError(job.getError());

            // Map ExecutionJob.ResultStatus to SubmissionStatus
            AssessmentSubmission.SubmissionStatus status = mapResultToSubmissionStatus(job.getResultStatus());
            submission.setStatus(status);

            submissionRepository.save(submission);
            log.debug("Persisted execution result for job {} to submission {}",
                    job.getJobId(), submission.getSubmissionId());
        } catch (Exception e) {
            // Best-effort — never break the execution flow for submission persistence
            log.warn("Failed to persist execution result to submission for job {}: {}",
                    job.getJobId(), e.getMessage());
        }
    }

    /**
     * Maps ExecutionJob.ResultStatus to AssessmentSubmission.SubmissionStatus.
     */
    private AssessmentSubmission.SubmissionStatus mapResultToSubmissionStatus(
            ExecutionJob.ResultStatus resultStatus) {
        if (resultStatus == null) return AssessmentSubmission.SubmissionStatus.ERROR;
        return switch (resultStatus) {
            case SUCCESS -> AssessmentSubmission.SubmissionStatus.PASSED;
            case COMPILE_ERROR, RUNTIME_ERROR -> AssessmentSubmission.SubmissionStatus.ERROR;
            case WRONG_ANSWER -> AssessmentSubmission.SubmissionStatus.FAILED;
            case TEST_FAILURE -> AssessmentSubmission.SubmissionStatus.FAILED;
            case TIMEOUT -> AssessmentSubmission.SubmissionStatus.ERROR;
            case MEMORY_LIMIT -> AssessmentSubmission.SubmissionStatus.ERROR;
            default -> AssessmentSubmission.SubmissionStatus.ERROR;
        };
    }

    // ─── Revalidation Before Result Persistence (Section 10) ────

    /**
     * Revalidates attempt and submission state before final result persistence.
     * Rejects execution results that are no longer valid.
     */
    private boolean canAcceptResult(ExecutionJob job) {
        // Re-check attempt state if present
        if (job.getAttempt() != null && job.getAttempt().getAttemptId() != null) {
            AssessmentAttempt attempt = attemptRepository
                    .findById(job.getAttempt().getAttemptId()).orElse(null);
            if (attempt == null) {
                return false;
            }
            Set<AssessmentAttempt.AttemptStatus> acceptableForResults = Set.of(
                    AssessmentAttempt.AttemptStatus.STARTED,
                    AssessmentAttempt.AttemptStatus.IN_PROGRESS,
                    AssessmentAttempt.AttemptStatus.SUBMITTED,
                    AssessmentAttempt.AttemptStatus.EVALUATING
            );
            if (!acceptableForResults.contains(attempt.getStatus())) {
                log.debug("Attempt {} is in terminal status {} — result rejected for job {}",
                        attempt.getAttemptId(), attempt.getStatus(), job.getJobId());
                return false;
            }
        }

        // Re-check assessment exists and is not archived/cancelled
        if (job.getAssessment() != null && job.getAssessment().getAssessmentId() != null) {
            Assessment assessment = assessmentRepository
                    .findById(job.getAssessment().getAssessmentId()).orElse(null);
            if (assessment == null) {
                return false;
            }
            if (assessment.getStatus() == Assessment.AssessmentStatus.CANCELLED
                    || assessment.getStatus() == Assessment.AssessmentStatus.ARCHIVED) {
                log.debug("Assessment {} is {} — result rejected for job {}",
                        assessment.getAssessmentId(), assessment.getStatus(), job.getJobId());
                return false;
            }
        }

        return true;
    }

    // ─── Pool Routing ────────────────────────────────────────────

    private ExecutionJob.ExecutionPool routeToPool(ExecutionJob job) {
        ExecutionJob.AssessmentKind kind = job.getAssessmentKind();
        String runtime = job.getLanguageRuntime();

        if (kind == null) return ExecutionJob.ExecutionPool.PROGRAMMING;

        return switch (kind) {
            case LINUX -> ExecutionJob.ExecutionPool.LINUX;
            case WEB -> {
                if (isStaticWebRuntime(runtime)) {
                    yield ExecutionJob.ExecutionPool.WEB_STATIC;
                }
                yield ExecutionJob.ExecutionPool.WEB_DYNAMIC;
            }
            case ML -> ExecutionJob.ExecutionPool.ML;
            case NETWORKING -> ExecutionJob.ExecutionPool.NETWORKING;
            case PROGRAMMING -> ExecutionJob.ExecutionPool.PROGRAMMING;
        };
    }

    private boolean isStaticWebRuntime(String runtime) {
        if (runtime == null) return false;
        String lower = runtime.toLowerCase();
        return lower.contains("html") || lower.contains("css")
                || lower.contains("javascript");
    }

    // ─── Idempotency ─────────────────────────────────────────────

    private String buildIdempotencyKey(Long assessmentId, Long attemptId,
                                        Long questionId, String sourceCode) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(
                    (sourceCode != null ? sourceCode : "").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String codeHash = HexFormat.of().formatHex(hash).substring(0, 16);
            return String.format("%d:%d:%d:%s",
                    assessmentId != null ? assessmentId : 0,
                    attemptId != null ? attemptId : 0,
                    questionId != null ? questionId : 0,
                    codeHash);
        } catch (Exception e) {
            return String.format("%d:%d:%d:%d",
                    assessmentId, attemptId, questionId, System.nanoTime());
        }
    }

    // ─── Assessment Kind Resolution ──────────────────────────────

    private ExecutionJob.AssessmentKind resolveAssessmentKind(Assessment assessment) {
        String category = assessment.getCategory() != null
                ? assessment.getCategory().getName().toLowerCase() : "";
        String type = assessment.getType() != null
                ? assessment.getType().getName().toLowerCase() : "";

        if (category.contains("mcq") || category.contains("objective")
                || category.contains("multiple choice")
                || type.contains("mcq") || type.contains("objective")
                || type.contains("multiple choice")) {
            return ExecutionJob.AssessmentKind.PROGRAMMING;
        }
        if (category.contains("linux") || type.contains("linux")
                || type.contains("command line")
                || type.contains("system administration")) {
            return ExecutionJob.AssessmentKind.LINUX;
        }
        if (category.contains("web") || type.contains("web")
                || type.contains("html") || type.contains("css")
                || type.contains("react") || type.contains("node")) {
            return ExecutionJob.AssessmentKind.WEB;
        }
        if (category.contains("ml") || category.contains("data science")
                || type.contains("machine learning") || type.contains("data science")
                || type.contains("numpy") || type.contains("pandas")
                || type.contains("scikit")) {
            return ExecutionJob.AssessmentKind.ML;
        }
        if (category.contains("network") || type.contains("network")) {
            return ExecutionJob.AssessmentKind.NETWORKING;
        }
        return ExecutionJob.AssessmentKind.PROGRAMMING;
    }

    private String resolveLanguageRuntime(Assessment assessment, String language) {
        if (language != null && !language.isBlank()) {
            return language.toLowerCase().trim();
        }
        List<String> compilers = assessment.getAllowedCompilerList();
        if (!compilers.isEmpty()) {
            return compilers.get(0);
        }
        return "java";
    }

    // ─── Error Classification ────────────────────────────────────

    private ExecutionJob.ErrorCategory classifyError(ExecutionJob.ResultStatus resultStatus) {
        if (resultStatus == null) return ExecutionJob.ErrorCategory.INFRASTRUCTURE_ERROR;
        return switch (resultStatus) {
            case COMPILE_ERROR, RUNTIME_ERROR, WRONG_ANSWER, TEST_FAILURE -> ExecutionJob.ErrorCategory.STUDENT_ERROR;
            case TIMEOUT, MEMORY_LIMIT -> ExecutionJob.ErrorCategory.STUDENT_ERROR;
            case WORKER_UNAVAILABLE, SANDBOX_START_FAILED, SCHEDULER_ERROR,
                 EXECUTION_SERVICE_ERROR, QUEUE_ERROR, SYSTEM_ERROR -> ExecutionJob.ErrorCategory.INFRASTRUCTURE_ERROR;
            default -> ExecutionJob.ErrorCategory.INFRASTRUCTURE_ERROR;
        };
    }

    // ─── Pool Capacity ───────────────────────────────────────────

    private int getMaxConcurrent(ExecutionJob.ExecutionPool pool) {
        return switch (pool) {
            case PROGRAMMING -> programmingPoolMaxConcurrent;
            case LINUX -> linuxPoolMaxConcurrent;
            case WEB_STATIC -> webStaticPoolMaxConcurrent;
            case WEB_DYNAMIC -> webDynamicMaxConcurrent;
            case ML -> mlPoolMaxConcurrent;
            case NETWORKING -> networkingPoolMaxConcurrent;
        };
    }

    // ─── Scheduled Tasks ─────────────────────────────────────────

    /**
     * Processes queued jobs: assigns them to workers when pool capacity is available,
     * then dispatches to the appropriate pool executor for async execution.
     * Runs every 2 seconds to keep queue processing responsive.
     *
     * <p>Deliberately NOT {@code @Transactional}. Each job is claimed with an
     * atomic {@code QUEUED -> ASSIGNED} update that commits on its own, and only
     * the caller whose update affected a row dispatches it. Wrapping the whole
     * loop in one transaction used to keep the {@code ASSIGNED} write open while
     * the worker thread wrote the job's terminal status on a separate
     * connection — whichever committed last won, so a finished job could be
     * dragged back to {@code ASSIGNED} and then executed a second time by
     * {@link #recoverStuckJobs()}.
     */
    @Scheduled(fixedDelayString = "${execution.scheduler.process-interval-ms:2000}")
    public void processQueuedJobs() {
        List<ExecutionJob> queued = executionJobRepository.findByStatusOrderByCreatedAtAsc(ExecutionJob.JobStatus.QUEUED);
        if (queued.isEmpty()) return;

        for (ExecutionJob job : queued) {
            ExecutionJob.ExecutionPool pool = job.getExecutionPool();
            long active = executionJobRepository.countActiveByPool(pool);
            int max = getMaxConcurrent(pool);

            if (active >= max) {
                continue;
            }

            // Atomic claim — only the winner dispatches the job.
            int claimed = executionJobRepository.transitionStatus(
                    job.getJobId(),
                    ExecutionJob.JobStatus.QUEUED,
                    ExecutionJob.JobStatus.ASSIGNED);
            if (claimed == 0) {
                // Another tick (or a retry) already moved this job on.
                continue;
            }

            ExecutionJob assigned = executionJobRepository.findById(job.getJobId()).orElse(null);
            if (assigned == null) {
                continue;
            }
            log.debug("Assigned job {} to pool {} ({}/{})", assigned.getJobId(), pool, active + 1, max);
            emitStatusUpdate(assigned);

            // The ASSIGNED write is already committed, so the worker can no
            // longer be clobbered by this scheduler.
            dispatchToExecutor(assigned);
        }
    }

    /**
     * Detects and recovers stuck jobs (ASSIGNED/RUNNING too long without progress).
     */
    @Scheduled(fixedDelayString = "${execution.scheduler.recovery-interval-ms:30000}")
    @Transactional
    public void recoverStuckJobs() {
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(stuckJobTimeoutSeconds);
        List<ExecutionJob> stuck = executionJobRepository.findStuckJobs(cutoff);

        for (ExecutionJob job : stuck) {
            log.warn("Recovering stuck job {} (pool={}, status={}, created={})",
                    job.getJobId(), job.getExecutionPool(), job.getStatus(), job.getCreatedAt());

            if (job.canRetry()) {
                markFailed(job.getJobId(), ExecutionJob.ResultStatus.SYSTEM_ERROR,
                        "Job timed out — infrastructure retry");
            } else {
                markFailed(job.getJobId(), ExecutionJob.ResultStatus.SYSTEM_ERROR,
                        "Job exceeded maximum timeout — marked as failed");
            }
        }
    }

    /**
     * Retries infrastructure-failure jobs that have retries remaining.
     *
     * <p>{@link #markFailed(Long, ExecutionJob.ResultStatus, String)} already
     * re-queues a retryable infrastructure failure, so in the steady state this
     * sweep finds nothing. It is the repair path for jobs that ended up
     * terminally FAILED while still holding retry budget — e.g. rows written
     * before the retry branch was reachable, or jobs whose status was
     * overwritten by an out-of-order worker write.
     */
    @Scheduled(fixedDelayString = "${execution.scheduler.retry-interval-ms:10000}")
    @Transactional
    public void retryInfrastructureFailures() {
        List<ExecutionJob> retryable = executionJobRepository
                .findByStatusAndErrorCategoryAndRetryCountLessThan(
                        ExecutionJob.JobStatus.FAILED,
                        ExecutionJob.ErrorCategory.INFRASTRUCTURE_ERROR,
                        2);

        for (ExecutionJob job : retryable) {
            if (!job.canRetry()) {
                continue;
            }
            job.setRetryCount(job.getRetryCount() + 1);
            job.setStatus(ExecutionJob.JobStatus.QUEUED);
            job.setWorkerId(null);
            job.setStartedAt(null);
            job.setCompletedAt(null);
            executionJobRepository.save(job);
            log.info("Re-queueing infrastructure job {} for retry (attempt {}/{})",
                    job.getJobId(), job.getRetryCount(), job.getMaxRetries());
            emitStatusUpdate(job);
        }
    }

    // ─── Admin Monitoring & Health Checks ────────────────────────

    /**
     * Comprehensive execution system status for admin monitoring.
     * Returns pool utilization, queue depth, recent error rates,
     * and worker health across all pools.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getExecutionSystemStatus() {
        Map<String, Object> status = new java.util.LinkedHashMap<>();

        // Pool utilization
        Map<String, Object> pools = new java.util.LinkedHashMap<>();
        for (ExecutionJob.ExecutionPool pool : ExecutionJob.ExecutionPool.values()) {
            long queued = executionJobRepository.countQueuedByPool(pool);
            long active = executionJobRepository.countActiveByPool(pool);
            int max = getMaxConcurrent(pool);
            pools.put(pool.name(), Map.of(
                    "queued", queued,
                    "active", active,
                    "maxConcurrent", max,
                    "utilizationPercent", max > 0 ? Math.round(active * 100.0 / max) : 0,
                    "available", max - active
            ));
        }
        status.put("pools", pools);

        // Overall statistics
        long totalQueued = executionJobRepository.findByStatusOrderByCreatedAtAsc(ExecutionJob.JobStatus.QUEUED).size();
        long totalActive = executionJobRepository.countActiveByPool(ExecutionJob.ExecutionPool.PROGRAMMING)
                + executionJobRepository.countActiveByPool(ExecutionJob.ExecutionPool.LINUX)
                + executionJobRepository.countActiveByPool(ExecutionJob.ExecutionPool.WEB_STATIC)
                + executionJobRepository.countActiveByPool(ExecutionJob.ExecutionPool.WEB_DYNAMIC)
                + executionJobRepository.countActiveByPool(ExecutionJob.ExecutionPool.ML)
                + executionJobRepository.countActiveByPool(ExecutionJob.ExecutionPool.NETWORKING);
        status.put("totalQueued", totalQueued);
        status.put("totalActive", totalActive);

        // Recent error count (last hour)
        LocalDateTime oneHourAgo = LocalDateTime.now().minusHours(1);
        List<ExecutionJob> recentFailed = executionJobRepository.findAll().stream()
                .filter(j -> j.getCompletedAt() != null && j.getCompletedAt().isAfter(oneHourAgo))
                .filter(j -> j.getStatus() == ExecutionJob.JobStatus.FAILED
                        || j.getStatus() == ExecutionJob.JobStatus.TIMEOUT)
                .toList();
        status.put("recentErrorsLastHour", recentFailed.size());
        status.put("recentInfrastructureErrors", recentFailed.stream()
                .filter(j -> j.getErrorCategory() == ExecutionJob.ErrorCategory.INFRASTRUCTURE_ERROR)
                .count());
        status.put("recentStudentErrors", recentFailed.stream()
                .filter(j -> j.getErrorCategory() == ExecutionJob.ErrorCategory.STUDENT_ERROR)
                .count());

        // Health check: stuck jobs
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(stuckJobTimeoutSeconds);
        long stuckCount = executionJobRepository.findStuckJobs(cutoff).size();
        status.put("stuckJobs", stuckCount);
        status.put("healthy", stuckCount == 0);
        status.put("timestamp", LocalDateTime.now().toString());

        return status;
    }

    /**
     * Worker health check: verifies each pool executor is responsive.
     * Returns health status per pool.
     */
    public Map<String, Object> getWorkerHealth() {
        ensureExecutors();
        Map<String, Object> health = new java.util.LinkedHashMap<>();
        for (ExecutionJob.ExecutionPool pool : ExecutionJob.ExecutionPool.values()) {
            PoolExecutor executor = poolExecutors.get(pool);
            boolean available = executor != null && executor.isAvailable();
            health.put(pool.name(), Map.of(
                    "registered", executor != null,
                    "available", available,
                    "pool", pool.name()
            ));
        }
        return health;
    }

    // ─── Cancel active jobs for expired attempts ─────────────────

    @Transactional
    public void cancelJobsForAttempt(Long attemptId) {
        List<ExecutionJob> activeJobs = executionJobRepository
                .findByAttempt_AttemptIdOrderByCreatedAtDesc(attemptId).stream()
                .filter(j -> j.getStatus() != ExecutionJob.JobStatus.COMPLETED
                        && j.getStatus() != ExecutionJob.JobStatus.FAILED
                        && j.getStatus() != ExecutionJob.JobStatus.CANCELLED)
                .toList();
        for (ExecutionJob job : activeJobs) {
            markCancelled(job.getJobId());
            log.info("Cancelled execution job {} for terminated attempt {}", job.getJobId(), attemptId);
        }
    }

    @Transactional
    public void cancelJobsForStudentOnAssessment(Long assessmentId, Integer studentId) {
        List<ExecutionJob> activeJobs = executionJobRepository
                .findByStudent_UserIdAndStatusIn(studentId, List.of(
                        ExecutionJob.JobStatus.QUEUED,
                        ExecutionJob.JobStatus.ASSIGNED,
                        ExecutionJob.JobStatus.RUNNING));
        for (ExecutionJob job : activeJobs) {
            if (job.getAssessment() != null
                    && job.getAssessment().getAssessmentId().equals(assessmentId)) {
                markCancelled(job.getJobId());
                log.info("Cancelled execution job {} for student {} on assessment {}",
                        job.getJobId(), studentId, assessmentId);
            }
        }
    }

    // ─── WebSocket Status Updates ────────────────────────────────

    private void emitStatusUpdate(ExecutionJob job) {
        try {
            // Eagerly resolve lazy-loaded proxy IDs within the transaction context
            // to avoid LazyInitializationException when the message is sent after commit
            Long assessmentId = null;
            Integer studentId = null;
            try {
                if (job.getAssessment() != null) assessmentId = job.getAssessment().getAssessmentId();
                if (job.getStudent() != null) studentId = job.getStudent().getUserId();
            } catch (Exception e) {
                // If lazy loading fails, try to reload from repository
                if (assessmentId == null && job.getJobId() != null) {
                    ExecutionJob reloaded = executionJobRepository.findById(job.getJobId()).orElse(null);
                    if (reloaded != null) {
                        if (reloaded.getAssessment() != null) assessmentId = reloaded.getAssessment().getAssessmentId();
                        if (reloaded.getStudent() != null) studentId = reloaded.getStudent().getUserId();
                    }
                }
            }

            Map<String, Object> payload = Map.of(
                    "jobId", job.getJobId(),
                    "status", job.getStatus().name(),
                    "resultStatus", job.getResultStatus() != null ? job.getResultStatus().name() : null,
                    "errorCategory", job.getErrorCategory() != null ? job.getErrorCategory().name() : null,
                    "pool", job.getExecutionPool() != null ? job.getExecutionPool().name() : null,
                    "retryCount", job.getRetryCount(),
                    "timestamp", LocalDateTime.now().toString()
            );
            if (assessmentId != null) {
                messagingTemplate.convertAndSend(
                        "/topic/execution/" + assessmentId + "/status",
                        payload);
            }
            if (studentId != null) {
                messagingTemplate.convertAndSend(
                        "/topic/execution/student/" + studentId + "/status",
                        payload);
            }
        } catch (Exception e) {
            log.debug("Failed to emit execution status: {}", e.getMessage());
        }
    }
}
