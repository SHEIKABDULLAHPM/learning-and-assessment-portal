package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AnalyzeFrameResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * Unit test verifying the Dynamic Sample-Rate Governor for AI Proctoring.
 * Verifies that under normal load (queueDepth <= 50, active leases < 20),
 * the governor maintains NORMAL state with 3,000ms sample interval.
 * When queue depth exceeds 50 or active lease count reaches capacity (20),
 * the governor activates CONGESTED state and raises the interval to 10,000ms.
 */
class ProctoringFrameGovernorTest {

    private ProctoringService proctoringService;
    private AiCapacityService aiCapacityService;

    @BeforeEach
    void setUp() throws Exception {
        java.lang.reflect.Constructor<?> constructor = ProctoringService.class.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        Object[] args = new Object[constructor.getParameterCount()];
        proctoringService = (ProctoringService) constructor.newInstance(args);

        aiCapacityService = Mockito.mock(AiCapacityService.class);
        ReflectionTestUtils.setField(proctoringService, "aiCapacityService", aiCapacityService);
    }

    @Test
    void normalLoadMaintainsNormalStateAnd3SecondInterval() {
        when(aiCapacityService.getActiveLeaseCount()).thenReturn(5);

        boolean congested = proctoringService.isAiCongested(10);
        assertFalse(congested, "Queue depth 10 with 5 active leases must not trigger congestion");

        // Verify constants
        assertEquals(3000L, ProctoringService.NORMAL_SAMPLE_INTERVAL_MS);
        assertEquals(10000L, ProctoringService.CONGESTED_SAMPLE_INTERVAL_MS);
        assertEquals(50, ProctoringService.AI_QUEUE_CONGESTION_THRESHOLD);
    }

    @Test
    void queueDepthExceedingThresholdTriggersCongestedState() {
        when(aiCapacityService.getActiveLeaseCount()).thenReturn(5);

        boolean congested = proctoringService.isAiCongested(51);
        assertTrue(congested, "Queue depth > 50 must trigger congestion governor");
    }

    @Test
    void activeLeasesAtCapacityTriggersCongestion() {
        when(aiCapacityService.getActiveLeaseCount()).thenReturn(20);

        boolean congested = proctoringService.isAiCongested(1);
        assertTrue(congested, "Active lease count >= 20 must trigger congestion governor");
    }

    @Test
    void analyzeFrameResponseCarriesGovernorMetadata() {
        AnalyzeFrameResponse response = AnalyzeFrameResponse.builder()
                .sessionId("test-session")
                .processingMs(45L)
                .totalViolations(0)
                .nextIntervalMs(ProctoringService.CONGESTED_SAMPLE_INTERVAL_MS)
                .queueLength(55)
                .governorState("CONGESTED")
                .build();

        assertEquals(10000L, response.getNextIntervalMs());
        assertEquals(55, response.getQueueLength());
        assertEquals("CONGESTED", response.getGovernorState());
    }
}

