package com.miniprojects.learnandassessportal.service;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The finish/submit mutual exclusion is striped rather than keyed, so it must be
 * bounded (no per-attempt map entry that is never freed) while still handing every
 * caller of the same key the same monitor. Both halves are asserted here.
 */
class AssessmentLockStripeTest {

    @Test
    void theLockSetIsBounded() {
        assertEquals(AssessmentService.LOCK_STRIPES, AssessmentService.FINISH_LOCKS.length);
        assertEquals(AssessmentService.LOCK_STRIPES, AssessmentService.SUBMIT_LOCKS.length);
        // A hard ceiling is the point: thousands of attempts must not allocate
        // thousands of lock objects that live for the life of the JVM.
        assertTrue(AssessmentService.LOCK_STRIPES <= 1024);
    }

    @Test
    void theSameKeyAlwaysMapsToTheSameMonitor() {
        Object[] stripes = AssessmentService.createLockStripes();
        assertSame(AssessmentService.lockFor(stripes, "6098:7211"),
                AssessmentService.lockFor(stripes, "6098:7211"));
        assertSame(AssessmentService.lockFor(stripes, "6098:1:244"),
                AssessmentService.lockFor(stripes, "6098:1:244"));
    }

    @Test
    void differentKeysSpreadAcrossMoreThanOneStripe() {
        Object[] stripes = AssessmentService.createLockStripes();
        Set<Object> used = new HashSet<>();
        for (int student = 1; student <= 100; student++) {
            used.add(AssessmentService.lockFor(stripes, "6098:" + student));
        }
        // 100 distinct students must not all serialize on one monitor.
        assertTrue(used.size() > 50, "expected a wide spread, got " + used.size() + " stripes");
    }

    @Test
    void distinctKeysCanStillShareAStripe() {
        Object[] stripes = AssessmentService.createLockStripes();
        Set<Object> monitors = new HashSet<>();
        String a = null;
        String b = null;
        for (int i = 0; i < 2000 && b == null; i++) {
            String key = "k" + i;
            if (a == null) {
                a = key;
                monitors.add(AssessmentService.lockFor(stripes, key));
            } else if (monitors.contains(AssessmentService.lockFor(stripes, key))
                    && !key.equals(a)) {
                b = key;
            }
        }
        // Collisions are expected and harmless (stricter serialization), never incorrect:
        // two different keys may share a monitor, one key never gets two.
        assertTrue(b != null, "expected at least one stripe collision across 2000 keys");
        assertSame(AssessmentService.lockFor(stripes, a), AssessmentService.lockFor(stripes, b));
        assertNotSame(AssessmentService.FINISH_LOCKS, AssessmentService.SUBMIT_LOCKS);
    }
}
