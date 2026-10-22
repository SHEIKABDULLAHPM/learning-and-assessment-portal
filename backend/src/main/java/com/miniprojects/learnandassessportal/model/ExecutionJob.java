package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Central execution record for every student code/task submission.
 * Every execution — programming, Linux, web, ML, networking — goes through
 * an ExecutionJob routed by the scheduler to the appropriate pool.
 *
 * <p>Lifecycle: {@code QUEUED → ASSIGNED → RUNNING → COMPLETED | FAILED | TIMEOUT | CANCELLED}</p>
 */
@Entity
@Table(name = "execution_jobs", indexes = {
    @Index(name = "idx_ej_assessment", columnList = "assessment_id"),
    @Index(name = "idx_ej_attempt", columnList = "attempt_id"),
    @Index(name = "idx_ej_submission", columnList = "submission_id"),
    @Index(name = "idx_ej_student", columnList = "student_id"),
    @Index(name = "idx_ej_status", columnList = "status"),
    @Index(name = "idx_ej_pool", columnList = "execution_pool"),
    @Index(name = "idx_ej_idempotency", columnList = "idempotency_key", unique = true)
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExecutionJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long jobId;

    /** Unique idempotency key (assessmentId|attemptId|questionId|submissionHash) preventing duplicate executions. */
    @Column(name = "idempotency_key", length = 512, unique = true)
    @JsonIgnore
    private String idempotencyKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assessment_id", nullable = false)
    @JsonIgnoreProperties({"questions", "proctoringPolicy", "instructor", "course", "hibernateLazyInitializer", "handler"})
    private Assessment assessment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attempt_id")
    @JsonIgnoreProperties({"assessment", "student", "slot", "parentAttempt", "result", "questionSetJson", "hibernateLazyInitializer", "handler"})
    private AssessmentAttempt attempt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "submission_id")
    @JsonIgnoreProperties({"assessment", "question", "student", "attempt", "hibernateLazyInitializer", "handler"})
    private AssessmentSubmission submission;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id")
    @JsonIgnoreProperties({"assessment", "testCases", "correctAnswer", "verificationScript", "hibernateLazyInitializer", "handler"})
    private AssessmentQuestion question;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt", "hibernateLazyInitializer", "handler"})
    private User student;

    /** Assessment category/type kind: PROGRAMMING, LINUX, WEB, ML, NETWORKING */
    @Enumerated(EnumType.STRING)
    @Column(name = "assessment_kind", nullable = false, length = 30)
    private AssessmentKind assessmentKind;

    /** Language or runtime: java, python3, c, cpp, javascript, html, css, react, nodejs, bash, etc. */
    @Column(name = "language_runtime", nullable = false, length = 50)
    private String languageRuntime;

    /** Target execution pool: PROGRAMMING, LINUX, WEB_STATIC, WEB_DYNAMIC, ML, NETWORKING */
    @Enumerated(EnumType.STRING)
    @Column(name = "execution_pool", nullable = false, length = 30)
    private ExecutionPool executionPool;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private JobStatus status = JobStatus.QUEUED;

    /** The error classification: student error or infrastructure error */
    @Enumerated(EnumType.STRING)
    @Column(name = "error_category", length = 30)
    private ErrorCategory errorCategory;

    /** Normalized result status: COMPILE_ERROR, RUNTIME_ERROR, WRONG_ANSWER, TIMEOUT, MEMORY_LIMIT, etc. */
    @Enumerated(EnumType.STRING)
    @Column(name = "result_status", length = 30)
    private ResultStatus resultStatus;

    /** Source code or command submitted for execution */
    @Column(name = "source_code", columnDefinition = "LONGTEXT")
    private String sourceCode;

    /** Standard input (if any) */
    @Column(columnDefinition = "TEXT")
    private String stdin;

    /** Execution output (stdout) */
    @Column(columnDefinition = "LONGTEXT")
    private String output;

    /** Execution error (stderr, compile errors, etc.) */
    @Column(columnDefinition = "LONGTEXT")
    private String error;

    /** CPU time consumed */
    @Column(name = "cpu_time", length = 50)
    private String cpuTime;

    /** Memory consumed */
    @Column(length = 50)
    private String memory;

    /** Wall-clock time in milliseconds */
    @Column(name = "wall_time_ms")
    private Long wallTimeMs;

    /** Resource limits as JSON */
    @Column(name = "resource_limits", columnDefinition = "TEXT")
    @JsonIgnore
    private String resourceLimitsJson;

    /** Worker/container ID that executed this job (for traceability) */
    @Column(name = "worker_id", length = 128)
    @JsonIgnore
    private String workerId;

    /** Infrastructure retry count (0 = first attempt) */
    @Column(nullable = false)
    @Builder.Default
    private Integer retryCount = 0;

    /** Max retries allowed for infrastructure failures (not student errors) */
    @Column(name = "max_retries", nullable = false)
    @Builder.Default
    private Integer maxRetries = 2;

    /** Whether this job is a "run" (sample tests) or "submit" (all tests) */
    @Column(nullable = false)
    @Builder.Default
    private Boolean isFinalSubmission = false;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    // ─── Enums ───────────────────────────────────────────────────

    public enum AssessmentKind {
        PROGRAMMING, LINUX, WEB, ML, NETWORKING
    }

    public enum ExecutionPool {
        PROGRAMMING, LINUX, WEB_STATIC, WEB_DYNAMIC, ML, NETWORKING
    }

    public enum JobStatus {
        QUEUED, ASSIGNED, RUNNING, COMPLETED, FAILED, TIMEOUT, CANCELLED
    }

    public enum ErrorCategory {
        STUDENT_ERROR, INFRASTRUCTURE_ERROR
    }

    /** Normalized result classification independent of language/executor exit codes. */
    public enum ResultStatus {
        SUCCESS,
        COMPILE_ERROR,
        RUNTIME_ERROR,
        WRONG_ANSWER,
        TEST_FAILURE,
        TIMEOUT,
        MEMORY_LIMIT,
        // Infrastructure errors — never retried as student errors
        WORKER_UNAVAILABLE,
        SANDBOX_START_FAILED,
        SCHEDULER_ERROR,
        EXECUTION_SERVICE_ERROR,
        QUEUE_ERROR,
        SYSTEM_ERROR
    }

    /** True when the result represents a student-side error (not infrastructure). */
    public boolean isStudentError() {
        return errorCategory == ErrorCategory.STUDENT_ERROR;
    }

    /** True when the job failed due to infrastructure and may be safely retried. */
    public boolean isInfrastructureError() {
        return errorCategory == ErrorCategory.INFRASTRUCTURE_ERROR;
    }

    /** True when the job can be retried (infrastructure failure, retries remaining). */
    public boolean canRetry() {
        return isInfrastructureError()
                && retryCount < maxRetries
                && (status == JobStatus.FAILED || status == JobStatus.TIMEOUT);
    }
}
