package com.miniprojects.learnandassessportal.service;

/**
 * Serialises proctoring evidence-cleanup runs so the scheduled 03:00 sweep and a manual
 * admin trigger can never run at the same time (and so two backend instances could never
 * double-process a batch).
 *
 * <p>Implementations must run {@code work} at most once and return {@code false} without
 * running it when the lock cannot be acquired.</p>
 */
public interface EvidenceCleanupLock {

    boolean tryRunLocked(Runnable work);
}
