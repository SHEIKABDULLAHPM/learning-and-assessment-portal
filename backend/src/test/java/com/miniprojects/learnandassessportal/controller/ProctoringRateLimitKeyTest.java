package com.miniprojects.learnandassessportal.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.service.ProctoringService;
import com.miniprojects.learnandassessportal.service.RateLimiterService;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.Mockito.mock;

/**
 * The proctoring rate-limit buckets used to be keyed on the action and the session id
 * alone. A session id is a shared identifier — several actors touch the same session (the
 * student's own frames, the AI ingest, the instructor's review) — so one caller exhausting
 * a bucket throttled the others. The key is caller-scoped now, and that is what this pins.
 */
class ProctoringRateLimitKeyTest {

    @Test
    void twoCallersOnTheSameSessionDoNotShareABucket() {
        String studentKey = invoke("frame", "session-1", user("student@example.com"));
        String otherStudentKey = invoke("frame", "session-1", user("other@example.com"));

        assertNotEquals(studentKey, otherStudentKey);
    }

    @Test
    void theSameCallerAndSessionMapsToTheSameBucket() {
        // The limit only means something if repeated hits from ONE caller land in one
        // bucket — otherwise it would never be reached.
        String first = invoke("frame", "session-1", user("student@example.com"));
        String second = invoke("frame", "session-1", user("student@example.com"));

        assertEquals(first, second);
    }

    @Test
    void differentActionsAndSessionsStaySeparate() {
        UserDetails caller = user("student@example.com");

        assertNotEquals(invoke("frame", "session-1", caller), invoke("audio", "session-1", caller));
        assertNotEquals(invoke("frame", "session-1", caller), invoke("frame", "session-2", caller));
    }

    @Test
    void anAnonymousCallerStillGetsAKey() {
        // Defensive: the controllers reject an unauthenticated caller before the limiter,
        // but the key must not throw or collapse every anonymous caller into one bucket.
        String key = invoke("frame", "session-1", null);

        assertEquals("frame:session-1:anonymous", key);
    }

    private static String invoke(String action, String sessionId, UserDetails caller) {
        ProctoringController controller = new ProctoringController(
                mock(ProctoringService.class),
                mock(RateLimiterService.class),
                new ObjectMapper());
        return ReflectionTestUtils.invokeMethod(controller, "rateLimitKey", action, sessionId, caller);
    }

    private static UserDetails user(String email) {
        return User.withUsername(email).password("").roles("STUDENT").build();
    }
}
