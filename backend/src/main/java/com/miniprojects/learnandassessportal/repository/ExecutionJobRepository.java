package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.ExecutionJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ExecutionJobRepository extends JpaRepository<ExecutionJob, Long> {

    /** Idempotency lookup — prevents duplicate executions of the same submission. */
    Optional<ExecutionJob> findByIdempotencyKey(String idempotencyKey);

    /** Jobs waiting for assignment to a worker in a specific pool. */
    List<ExecutionJob> findByStatusAndExecutionPoolOrderByCreatedAtAsc(
            ExecutionJob.JobStatus status, ExecutionJob.ExecutionPool pool);

    /** All queued jobs across all pools (for the scheduler). */
    List<ExecutionJob> findByStatusOrderByCreatedAtAsc(ExecutionJob.JobStatus status);

    /** Jobs currently running in a specific pool (for concurrency counting). */
    long countByStatusAndExecutionPool(ExecutionJob.JobStatus status, ExecutionJob.ExecutionPool pool);

    /** Jobs running or assigned in a pool (total active count). */
    long countByStatusInAndExecutionPool(List<ExecutionJob.JobStatus> statuses, ExecutionJob.ExecutionPool pool);

    /** Active (non-terminal) jobs for a specific student — for duplicate prevention. */
    List<ExecutionJob> findByStudent_UserIdAndStatusIn(
            Integer studentId, List<ExecutionJob.JobStatus> statuses);

    /** Jobs for a specific submission (submission can have run + submit jobs). */
    List<ExecutionJob> findBySubmission_SubmissionIdOrderByCreatedAtDesc(Long submissionId);

    /** Jobs for a specific attempt (for the assessment lifecycle). */
    List<ExecutionJob> findByAttempt_AttemptIdOrderByCreatedAtDesc(Long attemptId);

    /** Find stuck jobs (ASSIGNED/RUNNING but no progress for too long). */
    @Query("SELECT j FROM ExecutionJob j WHERE j.status IN ('ASSIGNED', 'RUNNING') " +
           "AND j.createdAt < :cutoff ORDER BY j.createdAt ASC")
    List<ExecutionJob> findStuckJobs(@Param("cutoff") LocalDateTime cutoff);

    /** Latest job for a specific question in an attempt (for status display). */
    Optional<ExecutionJob> findTopByAttempt_AttemptIdAndQuestion_QuestionIdAndIsFinalSubmissionTrueOrderByCreatedAtDesc(
            Long attemptId, Long questionId);

    /** Pending infrastructure-failure jobs that can be retried. */
    List<ExecutionJob> findByStatusAndErrorCategoryAndRetryCountLessThan(
            ExecutionJob.JobStatus status, ExecutionJob.ErrorCategory errorCategory, Integer maxRetries);

    /** Count active jobs for capacity checks. */
    @Query("SELECT COUNT(j) FROM ExecutionJob j WHERE j.executionPool = :pool " +
           "AND j.status IN ('QUEUED', 'ASSIGNED', 'RUNNING')")
    long countActiveByPool(@Param("pool") ExecutionJob.ExecutionPool pool);

    /**
     * Atomically transitions a job's status, but ONLY from the expected status.
     *
     * <p>Returns the number of rows actually updated: {@code 1} means this caller
     * performed the transition and therefore owns the job from here on;
     * {@code 0} means the job had already moved on (another scheduler tick
     * claimed it, or a worker already finished it) and the caller must not act.
     *
     * <p>This is what makes "claim a queued job" safe. A read-then-write
     * ({@code findByStatus} → {@code setStatus} → {@code save}) races with the
     * worker's own status write on a different connection: whichever commits
     * last wins, so a job that already completed can be dragged back to
     * ASSIGNED and then re-run by the stuck-job recovery sweep.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("UPDATE ExecutionJob j SET j.status = :newStatus WHERE j.jobId = :jobId AND j.status = :expectedStatus")
    int transitionStatus(@Param("jobId") Long jobId,
                         @Param("expectedStatus") ExecutionJob.JobStatus expectedStatus,
                         @Param("newStatus") ExecutionJob.JobStatus newStatus);

    /** Get queue depth for a pool. */
    @Query("SELECT COUNT(j) FROM ExecutionJob j WHERE j.executionPool = :pool " +
           "AND j.status = 'QUEUED'")
    long countQueuedByPool(@Param("pool") ExecutionJob.ExecutionPool pool);

    /** FK-safe cleanup: execution_jobs reference submissions/attempts/questions (all NO ACTION),
     *  so they must be removed before the assessment is deleted. Bulk delete so Hibernate never
     *  rewrites associations on rows that reference the soon-to-be-deleted assessment. */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM ExecutionJob j WHERE j.assessment.id = :assessmentId")
    void deleteByAssessment_AssessmentId(@Param("assessmentId") Long assessmentId);

    /** Remove all execution jobs belonging to any assessment of a course. */
    void deleteByAssessment_Course_CourseId(Integer courseId);

    /** Remove execution jobs for a specific (assessment, student) before their submissions are deleted. */
    void deleteBySubmission_Assessment_AssessmentIdAndSubmission_Student_UserId(Long assessmentId, Integer userId);

    /** Execution jobs reference their student with a NO ACTION key; account deletion must clear them. */
    void deleteByStudent_UserId(Integer userId);
}
