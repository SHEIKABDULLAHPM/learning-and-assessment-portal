package com.miniprojects.learnandassessportal.dto;

import com.miniprojects.learnandassessportal.model.ProctoringSession;

import java.time.LocalDateTime;

/**
 * One violation row selected as a retention-candidate, carrying just enough session
 * state for the sweep to re-check the hold / live-session guards in Java before it
 * touches anything. Deliberately holds no evidence payload - candidate selection must
 * never load {@code screenshot_data} or {@code details}.
 *
 * @param violationId   primary key of {@code proctoring_violations}
 * @param sessionId     numeric {@code proctoring_sessions.id} the row belongs to
 * @param holdUntil     the session's compliance hold, or {@code null}
 * @param sessionStatus the session status, used to skip live sessions
 * @param evidenceHash  SHA-256 hash of the evidence payload in object storage (null if none)
 * @param evidenceReference human-readable reference/key for the evidence object
 * @param evidenceSizeBytes payload size in bytes at capture time (null if none)
 */
public record EvidenceCandidate(
        Long violationId,
        Long sessionId,
        LocalDateTime holdUntil,
        ProctoringSession.SessionStatus sessionStatus,
        String evidenceHash,
        String evidenceReference,
        Long evidenceSizeBytes) {
}
