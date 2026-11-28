package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.dto.EvidenceCandidate;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.ProctoringViolation;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.time.LocalDateTime;

public interface ProctoringViolationRepository extends JpaRepository<ProctoringViolation, Long> {

    /** Violations detected after the given instant (dashboard "last 24 h" counter). */
    long countByDetectedAtAfter(java.time.LocalDateTime since);

    List<ProctoringViolation> findBySession_SessionIdOrderByDetectedAtDesc(String sessionId);

    List<ProctoringViolation> findBySession_Assessment_AssessmentIdOrderByDetectedAtDesc(Long assessmentId);

    List<ProctoringViolation> findAllByOrderByDetectedAtDesc();

    List<ProctoringViolation> findBySession_Assessment_Instructor_EmailOrderByDetectedAtDesc(String email);

    /**
     * Dashboard stat: violations across every level-linked assessment the instructor owns,
     * counted in the database instead of loading one violation list per assessment.
     */
    long countBySession_Assessment_Instructor_EmailAndSession_Assessment_LevelIsNotNull(String email);

    List<ProctoringViolation> findBySession_SessionIdInOrderByDetectedAtDesc(List<String> sessionIds);

    /**
     * Retention candidate selection for {@code EvidenceRetentionService}.
     *
     * <p>The SQL already excludes held and live sessions so the {@code LIMIT} batch is
     * always made of eligible rows (otherwise a head of protected rows would stall the
     * sweep for ever); the returned projection lets the service re-check both guards in
     * Java before deleting anything.</p>
     *
     * <p>Only id/session metadata is selected - the evidence columns are never read.</p>
     */
    @Query("SELECT new com.miniprojects.learnandassessportal.dto.EvidenceCandidate(v.id, s.id, s.holdUntil, s.status, v.evidenceHash, v.evidenceReference, v.evidenceSizeBytes) "
            + "FROM ProctoringViolation v JOIN v.session s "
            + "WHERE v.detectedAt < :cutoff "
            + "AND (s.holdUntil IS NULL OR s.holdUntil <= :now) "
            + "AND s.status NOT IN :liveStatuses "
            + "ORDER BY v.id")
    List<EvidenceCandidate> findEvidenceCandidates(
            @Param("cutoff") LocalDateTime cutoff,
            @Param("now") LocalDateTime now,
            @Param("liveStatuses") Collection<ProctoringSession.SessionStatus> liveStatuses,
            Pageable pageable);

    /**
     * Strip-phase twin of {@link #findEvidenceCandidates}: only rows that still carry
     * evidence. Without this filter a batch would keep returning the same already-stripped
     * rows and the sweep would never make progress.
     *
     * <p>The {@code screenshotData/details IS NOT NULL} guard matters for the reported
     * counts as much as for progress: a row that never held evidence (or was already
     * nulled) must never be counted - let alone written - as "stripped", otherwise the
     * sweep reports work it did not actually do. The same predicate backs
     * {@link #countStripCandidatesBefore} / {@link #countStripCandidatesBetween}.</p>
     */
    @Query("SELECT new com.miniprojects.learnandassessportal.dto.EvidenceCandidate(v.id, s.id, s.holdUntil, s.status, v.evidenceHash, v.evidenceReference, v.evidenceSizeBytes) "
            + "FROM ProctoringViolation v JOIN v.session s "
            + "WHERE v.detectedAt < :cutoff AND v.evidenceStrippedAt IS NULL "
            + "AND (v.screenshotData IS NOT NULL OR v.details IS NOT NULL) "
            + "AND (s.holdUntil IS NULL OR s.holdUntil <= :now) "
            + "AND s.status NOT IN :liveStatuses "
            + "ORDER BY v.id")
    List<EvidenceCandidate> findStripCandidates(
            @Param("cutoff") LocalDateTime cutoff,
            @Param("now") LocalDateTime now,
            @Param("liveStatuses") Collection<ProctoringSession.SessionStatus> liveStatuses,
            Pageable pageable);

    /** Rows past the log-retention cutoff, ignoring holds (dry-run reporting). */
    long countByDetectedAtBefore(LocalDateTime cutoff);

    /**
     * Rows that still carry an evidence payload and are already past the evidence
     * retention cutoff (the strip population when log retention is disabled).
     * Same predicate as {@link #findStripCandidates}.
     */
    @Query("SELECT COUNT(v) FROM ProctoringViolation v "
            + "WHERE v.detectedAt < :cutoff AND v.evidenceStrippedAt IS NULL "
            + "AND (v.screenshotData IS NOT NULL OR v.details IS NOT NULL)")
    long countStripCandidatesBefore(@Param("cutoff") LocalDateTime cutoff);

    /**
     * Rows that will survive the delete phase (detected at/after the log cutoff) but are
     * already outside the evidence window and still carry evidence - the exact
     * strip-only population. Same predicate as {@link #findStripCandidates}.
     */
    @Query("SELECT COUNT(v) FROM ProctoringViolation v "
            + "WHERE v.detectedAt >= :from AND v.detectedAt < :to "
            + "AND v.evidenceStrippedAt IS NULL "
            + "AND (v.screenshotData IS NOT NULL OR v.details IS NOT NULL)")
    long countStripCandidatesBetween(
            @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Rows past the cutoff that the sweep must NOT touch (hold or live session). */
    @Query("SELECT COUNT(v) FROM ProctoringViolation v JOIN v.session s "
            + "WHERE v.detectedAt < :cutoff "
            + "AND ((s.holdUntil IS NOT NULL AND s.holdUntil > :now) OR s.status IN :liveStatuses)")
    long countProtectedByHoldOrLiveSession(
            @Param("cutoff") LocalDateTime cutoff,
            @Param("now") LocalDateTime now,
            @Param("liveStatuses") Collection<ProctoringSession.SessionStatus> liveStatuses);

    /**
     * Every violation EVENT row, regardless of age, for the manual purge.
     *
     * <p>Unlike {@link #findEvidenceCandidates}, this has no age filter: a purge
     * truncates the log data, it does not apply a retention window. It carries the
     * same two guards the retention sweep uses - a session under a compliance hold
     * and a live session are both skipped unless the caller explicitly overrides
     * it - and it optionally narrows to one assessment.
     *
     * <p>Ordered by id and paged so the caller can walk the whole set in bounded
     * batches instead of loading it at once.
     */
    @Query("SELECT new com.miniprojects.learnandassessportal.dto.EvidenceCandidate(v.id, s.id, s.holdUntil, s.status, v.evidenceHash, v.evidenceReference, v.evidenceSizeBytes) "
            + "FROM ProctoringViolation v JOIN v.session s "
            + "WHERE (:assessmentId IS NULL OR v.session.assessment.id = :assessmentId) "
            + "AND (s.holdUntil IS NULL OR s.holdUntil <= :now) "
            + "AND (s.status NOT IN :liveStatuses OR :includeLive = true) "
            + "ORDER BY v.id")
    List<EvidenceCandidate> findPurgeCandidates(
            @Param("assessmentId") Long assessmentId,
            @Param("now") LocalDateTime now,
            @Param("liveStatuses") Collection<ProctoringSession.SessionStatus> liveStatuses,
            @Param("includeLive") boolean includeLive,
            Pageable pageable);

    /** Total number of violation event rows (the population a purge would remove). */
    @Query("SELECT COUNT(v) FROM ProctoringViolation v "
            + "WHERE (:assessmentId IS NULL OR v.session.assessment.id = :assessmentId)")
    long countAll(@Param("assessmentId") Long assessmentId);

    /** Event rows a purge would SKIP because their session is held or live. */
    @Query("SELECT COUNT(v) FROM ProctoringViolation v JOIN v.session s "
            + "WHERE (:assessmentId IS NULL OR v.session.assessment.id = :assessmentId) "
            + "AND ((s.holdUntil IS NOT NULL AND s.holdUntil > :now) "
            + "     OR (s.status IN :liveStatuses AND :includeLive = false))")
    long countProtectedFromPurge(
            @Param("assessmentId") Long assessmentId,
            @Param("now") LocalDateTime now,
            @Param("liveStatuses") Collection<ProctoringSession.SessionStatus> liveStatuses,
            @Param("includeLive") boolean includeLive);

    /**
     * Bulk-delete a batch of expired event rows. Each call is its own transaction so a
     * sweep runs as bounded batches instead of one unbounded transaction.
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM ProctoringViolation v WHERE v.id IN :ids")
    int deleteEvidenceByIds(@Param("ids") Collection<Long> ids);

    /**
     * Bulk-strip a batch of rows that are inside the log window but outside the evidence
     * window: keeps the event (type/severity/time) and drops the bulky payloads. Bulk JPQL
     * bypasses {@code EncryptedStringConverter}, which is exactly what we want - the stored
     * ciphertext is replaced by a plain {@code NULL} in one statement.
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE ProctoringViolation v SET v.screenshotData = NULL, v.details = NULL, "
            + "v.evidenceHash = NULL, v.evidenceReference = NULL, v.evidenceSizeBytes = NULL, "
            + "v.evidenceStrippedAt = :now WHERE v.id IN :ids")
    int stripEvidenceByIds(@Param("ids") Collection<Long> ids, @Param("now") LocalDateTime now);

    void deleteBySession_Assessment_Course_CourseId(Integer courseId);
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM ProctoringViolation v WHERE v.session.assessment.id = :assessmentId")
    void deleteBySession_Assessment_AssessmentId(@Param("assessmentId") Long assessmentId);
    void deleteBySession_Student_UserId(Integer userId);
    void deleteBySession_Assessment_AssessmentIdAndSession_Student_UserId(Long assessmentId, Integer userId);
    long countBySession_Assessment_AssessmentIdAndSession_Student_UserId(Long assessmentId, Integer userId);
}
