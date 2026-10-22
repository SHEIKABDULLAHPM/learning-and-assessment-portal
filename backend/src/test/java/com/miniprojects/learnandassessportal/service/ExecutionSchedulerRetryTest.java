package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.ExecutionJob;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.ExecutionJobRepository;
import org.springframework.context.ApplicationContext;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pins the execution-scheduler invariants that were broken before the §26 audit
 * remediation:
 *
 * <ul>
 *   <li><b>Job status clobber</b> — the queue processor used to dispatch the
 *       worker INSIDE its own transaction, so the outer {@code save(job)}
 *       (holding {@code ASSIGNED}) could commit AFTER the worker had already
 *       written a terminal status, reverting it. The stuck-job sweep then
 *       executed the student's code a second time. The claim is now an atomic
 *       {@code QUEUED -> ASSIGNED} update and only the winner dispatches.</li>
 *   <li><b>Infrastructure retries never happened</b> — {@code markFailed}
 *       evaluated {@code ExecutionJob.canRetry()}, which requires the status to
 *       already be {@code FAILED}/{@code TIMEOUT}. At that point the status is
 *       {@code RUNNING}/{@code ASSIGNED}, so the retry branch was unreachable
 *       and every infrastructure failure ended the job permanently.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ExecutionSchedulerRetryTest {

    @Mock private ExecutionJobRepository executionJobRepository;
    @Mock private SimpMessagingTemplate messagingTemplate;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentSubmissionRepository submissionRepository;
    @Mock private ApplicationContext applicationContext;

    private ExecutionSchedulerService service;

    @BeforeEach
    void setUp() {
        service = new ExecutionSchedulerService(
                executionJobRepository,
                messagingTemplate,
                assessmentRepository,
                attemptRepository,
                submissionRepository,
                applicationContext);
        // The pool capacities are @Value-injected, so they are 0 in a plain
        // unit test. Set the one this test uses, otherwise every job looks
        // like "pool at capacity" and is skipped.
        setField("programmingPoolMaxConcurrent", 20);
    }

    private void setField(String name, int value) {
        try {
            java.lang.reflect.Field f = ExecutionSchedulerService.class.getDeclaredField(name);
            f.setAccessible(true);
            f.set(service, value);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("could not set " + name, ex);
        }
    }

    // ─── H1: the claim must be atomic and only the winner may dispatch ───────

    @Test
    void aQueuedJobIsClaimedWithAnAtomicStatusTransition() {
        ExecutionJob job = job(1L, ExecutionJob.JobStatus.QUEUED);
        when(executionJobRepository.findByStatusOrderByCreatedAtAsc(ExecutionJob.JobStatus.QUEUED))
                .thenReturn(List.of(job));
        when(executionJobRepository.countActiveByPool(any())).thenReturn(0L);
        when(executionJobRepository.transitionStatus(eq(1L),
                eq(ExecutionJob.JobStatus.QUEUED), eq(ExecutionJob.JobStatus.ASSIGNED)))
                .thenReturn(1);
        when(executionJobRepository.findById(1L)).thenReturn(Optional.of(job));

        service.processQueuedJobs();

        // The claim is a conditional UPDATE, not a read-modify-write save.
        verify(executionJobRepository).transitionStatus(1L,
                ExecutionJob.JobStatus.QUEUED, ExecutionJob.JobStatus.ASSIGNED);

        // The clobber-prone path was `save(job)` with status ASSIGNED: the
        // scheduler's write could land after the worker's terminal write.
        // No save() may ever carry ASSIGNED.
        ArgumentCaptor<ExecutionJob> captor = ArgumentCaptor.forClass(ExecutionJob.class);
        verify(executionJobRepository, atLeastOnce()).save(captor.capture());
        for (ExecutionJob saved : captor.getAllValues()) {
            assertNotEquals(ExecutionJob.JobStatus.ASSIGNED, saved.getStatus(),
                    "the scheduler must not write ASSIGNED via save() — that is what clobbers "
                            + "the worker's terminal status");
        }
    }

    @Test
    void aJobAnotherTickAlreadyClaimedIsNotDispatched() {
        ExecutionJob job = job(2L, ExecutionJob.JobStatus.QUEUED);
        when(executionJobRepository.findByStatusOrderByCreatedAtAsc(ExecutionJob.JobStatus.QUEUED))
                .thenReturn(List.of(job));
        when(executionJobRepository.countActiveByPool(any())).thenReturn(0L);
        // 0 rows updated => another tick won the race.
        when(executionJobRepository.transitionStatus(eq(2L),
                eq(ExecutionJob.JobStatus.QUEUED), eq(ExecutionJob.JobStatus.ASSIGNED)))
                .thenReturn(0);

        service.processQueuedJobs();

        // The losing tick must not re-read or dispatch the job.
        verify(executionJobRepository, never()).findById(2L);
    }

    @Test
    void aJobIsNotClaimedWhenThePoolIsAtCapacity() {
        ExecutionJob job = job(3L, ExecutionJob.JobStatus.QUEUED);
        when(executionJobRepository.findByStatusOrderByCreatedAtAsc(ExecutionJob.JobStatus.QUEUED))
                .thenReturn(List.of(job));
        when(executionJobRepository.countActiveByPool(any())).thenReturn(999L);

        service.processQueuedJobs();

        verify(executionJobRepository, never()).transitionStatus(any(), any(), any());
    }

    // ─── M5: an infrastructure failure must actually be retried ───────────────

    @Test
    void anInfrastructureFailureIsRequeuedInsteadOfBeingFailedPermanently() {
        ExecutionJob job = job(4L, ExecutionJob.JobStatus.RUNNING);
        job.setErrorCategory(ExecutionJob.ErrorCategory.INFRASTRUCTURE_ERROR);
        job.setRetryCount(0);
        job.setMaxRetries(3);
        when(executionJobRepository.findById(4L)).thenReturn(Optional.of(job));

        service.markFailed(4L, ExecutionJob.ResultStatus.SYSTEM_ERROR, "judge0 unreachable");

        ArgumentCaptor<ExecutionJob> captor = ArgumentCaptor.forClass(ExecutionJob.class);
        verify(executionJobRepository).save(captor.capture());
        ExecutionJob saved = captor.getValue();

        assertEquals(ExecutionJob.JobStatus.QUEUED, saved.getStatus(),
                "an infrastructure failure with retries left must go back to QUEUED");
        assertEquals(1, saved.getRetryCount());
        assertEquals(null, saved.getCompletedAt(),
                "a re-queued attempt is not completed");
    }

    @Test
    void aStudentErrorIsNotRetried() {
        ExecutionJob job = job(5L, ExecutionJob.JobStatus.RUNNING);
        job.setErrorCategory(ExecutionJob.ErrorCategory.STUDENT_ERROR);
        job.setRetryCount(0);
        job.setMaxRetries(3);
        when(executionJobRepository.findById(5L)).thenReturn(Optional.of(job));

        service.markFailed(5L, ExecutionJob.ResultStatus.RUNTIME_ERROR, "wrong answer");

        ArgumentCaptor<ExecutionJob> captor = ArgumentCaptor.forClass(ExecutionJob.class);
        verify(executionJobRepository).save(captor.capture());

        assertEquals(ExecutionJob.JobStatus.FAILED, captor.getValue().getStatus());
    }

    @Test
    void anInfrastructureFailureWithNoRetriesLeftIsFailed() {
        ExecutionJob job = job(6L, ExecutionJob.JobStatus.RUNNING);
        job.setErrorCategory(ExecutionJob.ErrorCategory.INFRASTRUCTURE_ERROR);
        job.setRetryCount(3);
        job.setMaxRetries(3);
        when(executionJobRepository.findById(6L)).thenReturn(Optional.of(job));

        service.markFailed(6L, ExecutionJob.ResultStatus.SYSTEM_ERROR, "still unreachable");

        ArgumentCaptor<ExecutionJob> captor = ArgumentCaptor.forClass(ExecutionJob.class);
        verify(executionJobRepository).save(captor.capture());

        assertEquals(ExecutionJob.JobStatus.FAILED, captor.getValue().getStatus());
    }

    // ─── H1: a terminal job must never be resurrected ────────────────────────

    @Test
    void aCompletedJobIsNotResurrectedByALateWorker() {
        ExecutionJob job = job(7L, ExecutionJob.JobStatus.COMPLETED);
        when(executionJobRepository.findById(7L)).thenReturn(Optional.of(job));

        service.markRunning(7L, "judge0-worker");

        verify(executionJobRepository, never()).save(any());
    }

    @Test
    void aFailedJobIsNotResurrectedByALateWorker() {
        ExecutionJob job = job(8L, ExecutionJob.JobStatus.FAILED);
        when(executionJobRepository.findById(8L)).thenReturn(Optional.of(job));

        service.markRunning(8L, "judge0-worker");

        verify(executionJobRepository, never()).save(any());
    }

    @Test
    void aPendingJobIsMarkedRunning() {
        ExecutionJob job = job(9L, ExecutionJob.JobStatus.ASSIGNED);
        when(executionJobRepository.findById(9L)).thenReturn(Optional.of(job));

        service.markRunning(9L, "judge0-worker");

        ArgumentCaptor<ExecutionJob> captor = ArgumentCaptor.forClass(ExecutionJob.class);
        verify(executionJobRepository).save(captor.capture());
        assertEquals(ExecutionJob.JobStatus.RUNNING, captor.getValue().getStatus());
        assertEquals("judge0-worker", captor.getValue().getWorkerId());
        assertNotEquals(null, captor.getValue().getStartedAt());
    }

    // ─── helpers ─────────────────────────────────────────────────────────────

    private ExecutionJob job(Long id, ExecutionJob.JobStatus status) {
        ExecutionJob job = new ExecutionJob();
        job.setJobId(id);
        job.setStatus(status);
        job.setExecutionPool(ExecutionJob.ExecutionPool.PROGRAMMING);
        job.setCreatedAt(LocalDateTime.now());
        job.setRetryCount(0);
        job.setMaxRetries(3);
        return job;
    }
}
