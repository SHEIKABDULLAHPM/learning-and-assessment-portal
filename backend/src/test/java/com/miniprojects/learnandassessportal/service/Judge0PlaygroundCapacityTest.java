package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.CodeExecutionRequest;
import com.miniprojects.learnandassessportal.repository.CodeExecutionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.Semaphore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@code /api/code/execute} is a general-purpose code runner reachable by every
 * authenticated account, so it must be bounded: a saturating burst has to be refused with
 * 429 immediately instead of queueing inside Judge0 and starving assessment submissions.
 * The Judge0 HTTP path is never reached in these tests — the permit decision happens first.
 */
class Judge0PlaygroundCapacityTest {

    private Judge0Service newService() {
        return new Judge0Service(null, null, null);
    }

    @Test
    void aSaturatedRunnerRefusesWorkWithoutCallingJudge0() {
        Judge0Service service = newService();
        // Zero permits: the pool is saturated.
        ReflectionTestUtils.setField(service, "playgroundCapacity", new Semaphore(0, true));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.executePlaygroundCode(new CodeExecutionRequest("print(1)", "python3", ""), 7));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatusCode());
    }

    @Test
    void assessmentAndPracticeExecutionAreNotThrottledByThePlaygroundCeiling() {
        Judge0Service service = newService();
        // Playground fully saturated: the exam path must still be able to run.
        ReflectionTestUtils.setField(service, "playgroundCapacity", new Semaphore(0, true));

        var response = service.executeCode(new CodeExecutionRequest("print(1)", "python3", ""), 7);

        // Reaching Judge0 is what matters; it is unreachable in this unit test, so the
        // call reports the failure instead of being refused with 429.
        assertEquals(500, response.getStatusCode());
    }

    @Test
    void aFreePermitIsReleasedAfterTheCallFailsSoThePoolCannotLeak() {
        Judge0Service service = newService();
        Semaphore capacity = new Semaphore(1, true);
        ReflectionTestUtils.setField(service, "playgroundCapacity", capacity);

        // No Judge0 is configured, so the inner call returns an error response instead of
        // throwing — either way the permit must come back, or the pool drains to zero and
        // the playground stops working until a restart.
        var response = service.executePlaygroundCode(new CodeExecutionRequest("print(1)", "python3", ""), 7);

        assertEquals(500, response.getStatusCode(), "an unreachable Judge0 is reported, not hidden");
        assertEquals(1, capacity.availablePermits(), "the playground permit must never leak");
    }

    @Test
    void anUnknownLanguageIsRejectedBeforeAnyPermitIsTaken() {
        Judge0Service service = newService();
        Semaphore capacity = new Semaphore(2, true);
        ReflectionTestUtils.setField(service, "playgroundCapacity", capacity);

        assertThrows(ResponseStatusException.class,
                () -> service.executePlaygroundCode(new CodeExecutionRequest("print(1)", "brainfuck", ""), 7));
        assertEquals(2, capacity.availablePermits());
    }

    @Test
    void batchTestCasesDoNotExhaustRateLimit() {
        Judge0Service service = newService();
        ReflectionTestUtils.setField(service, "rateLimitPerMinute", 5);

        // Execute 12 consecutive test cases in rapid succession (< 3s between calls)
        // Under the old implementation, call #6 would fail with 429.
        // With batch coalescing, all 12 are treated as one submission batch.
        for (int i = 0; i < 12; i++) {
            ReflectionTestUtils.invokeMethod(service, "enforceRateLimit", 999);
        }
    }
}
