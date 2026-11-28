package com.miniprojects.learnandassessportal.service;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code registerFace} used to mark the session's webcam as READY unconditionally, so a
 * caller could "register a face" with no frame (or a two-character string) and the
 * instructor's monitor would show a live camera that was never there. The guard is the
 * difference between "a frame was supplied" and "a verdict was reached" — they are
 * separate facts, and the identity verdict must never be inferred from the mere attempt.
 */
class ProctoringSuppliedFrameGuardTest {

    @Test
    void aRealBase64FrameCountsAsSupplied() throws Exception {
        String frame = Base64.getEncoder().encodeToString(new byte[48]);

        assertTrue(looksLikeSuppliedFrame(frame));
    }

    @Test
    void aDataUriFrameCountsAsSupplied() throws Exception {
        String frame = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(new byte[48]);

        assertTrue(looksLikeSuppliedFrame(frame));
    }

    @Test
    void aNullFrameIsNotSupplied() throws Exception {
        assertFalse(looksLikeSuppliedFrame(null));
    }

    @Test
    void aTooShortFrameIsNotSupplied() throws Exception {
        // A handful of bytes can satisfy "is not null" but cannot be an image; marking the
        // camera ready off it would be a lie the monitor would show.
        assertFalse(looksLikeSuppliedFrame("AAA="));
        assertFalse(looksLikeSuppliedFrame(Base64.getEncoder().encodeToString(new byte[16])));
    }

    @Test
    void aNonBase64StringIsNotSupplied() throws Exception {
        assertFalse(looksLikeSuppliedFrame("!".repeat(64)));
    }

    /**
     * The helper is pure (no dependency touches), so it is exercised on a dependency-free
     * instance rather than standing up the whole proctoring service.
     */
    private static boolean looksLikeSuppliedFrame(String frame) throws Exception {
        java.lang.reflect.Constructor<?> constructor = ProctoringService.class.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        Object[] args = new Object[constructor.getParameterCount()];
        ProctoringService service = (ProctoringService) constructor.newInstance(args);
        Object result = ReflectionTestUtils.invokeMethod(service, "looksLikeSuppliedFrame", frame);
        return Boolean.TRUE.equals(result);
    }
}
