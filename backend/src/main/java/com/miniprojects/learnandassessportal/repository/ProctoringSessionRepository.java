package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.ProctoringSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ProctoringSessionRepository extends JpaRepository<ProctoringSession, Long> {

    Optional<ProctoringSession> findBySessionId(String sessionId);

    List<ProctoringSession> findByAssessment_AssessmentIdOrderByStartedAtDesc(Long assessmentId);

    /**
     * System-wide session list. Used only by the admin-scoped monitoring summary,
     * where the caller has already been authorised by role (ADMIN) and no
     * instructor ownership scope applies. Never call this from a request path
     * that is reachable by an instructor.
     */
    List<ProctoringSession> findAllByOrderByStartedAtDesc();

    List<ProctoringSession> findByStatusInOrderByStartedAtDesc(
            List<ProctoringSession.SessionStatus> statuses);

    /**
     * Stale-candidate query for the heartbeat/approved sweeps. Only sessions that
     * missed at least one heartbeat tick (or never heartbeated) are loaded, so a
     * healthy 500-student exam scans a handful of rows every 10s instead of 500.
     */
    @Query("select s from ProctoringSession s where s.status in :statuses "
            + "and (s.lastHeartbeatAt is null or s.lastHeartbeatAt < :cutoff) order by s.startedAt desc")
    List<ProctoringSession> findSweepCandidates(
            @Param("statuses") List<ProctoringSession.SessionStatus> statuses,
            @Param("cutoff") LocalDateTime cutoff);

    List<ProctoringSession> findByAssessment_AssessmentIdAndStatusInOrderByStartedAtDesc(
            Long assessmentId, List<ProctoringSession.SessionStatus> statuses);

    List<ProctoringSession> findByAssessment_Instructor_EmailOrderByStartedAtDesc(String email);

    List<ProctoringSession> findByAssessment_Instructor_EmailAndStatusInOrderByStartedAtDesc(
            String email, List<ProctoringSession.SessionStatus> statuses);

    List<ProctoringSession> findByStudent_UserIdOrderByStartedAtDesc(Integer studentId);

    /**
     * Every session a student has had on one assessment, newest first, whatever its
     * status. The attendance roll-call derives both its "started" flag and its live
     * lifecycle chip from this one list, so the two can never disagree.
     */
    List<ProctoringSession> findByAssessment_AssessmentIdAndStudent_UserIdOrderByStartedAtDesc(
            Long assessmentId, Integer studentId);

    Optional<ProctoringSession> findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByStartedAtDesc(
            Long assessmentId, Integer studentId);

    Optional<ProctoringSession> findByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
            Long assessmentId, Integer studentId, List<ProctoringSession.SessionStatus> statuses);

    List<ProctoringSession> findByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByStartedAtDesc(
            Long assessmentId, Integer studentId, List<ProctoringSession.SessionStatus> statuses);

    List<ProctoringSession> findByStudent_UserIdAndStatusInOrderByStartedAtDesc(
            Integer studentId, List<ProctoringSession.SessionStatus> statuses);

    boolean existsByAssessment_AssessmentIdAndStatusIn(
            Long assessmentId, List<ProctoringSession.SessionStatus> statuses);

        void deleteByAssessment_Course_CourseId(Integer courseId);
        @Modifying(flushAutomatically = true)
        @Query("DELETE FROM ProctoringSession s WHERE s.assessment.id = :assessmentId")
        void deleteByAssessment_AssessmentId(@Param("assessmentId") Long assessmentId);
        void deleteByStudent_UserId(Integer userId);
        void deleteByAssessment_AssessmentIdAndStudent_UserId(Long assessmentId, Integer userId);
        long countByAssessment_AssessmentIdAndStudent_UserId(Long assessmentId, Integer userId);

        /**
         * Marks sessions whose violation rows are now all gone, so the report can say
         * "evidence expired and removed according to retention policy" instead of showing
         * an empty list with no explanation. Sessions that never had violations are never
         * passed in, so this cannot fabricate a purge marker.
         */
        @Transactional
        @Modifying(flushAutomatically = true, clearAutomatically = true)
        @Query("UPDATE ProctoringSession s SET s.evidencePurgedAt = :now "
                + "WHERE s.id IN :sessionIds AND s.evidencePurgedAt IS NULL "
                + "AND (SELECT COUNT(v) FROM ProctoringViolation v WHERE v.session.id = s.id) = 0")
        int markEvidencePurged(
                @Param("sessionIds") java.util.Collection<Long> sessionIds,
                @Param("now") LocalDateTime now);

    /**
     * Zeroes the DURABLE counters of the given sessions.
     *
     * <p>Used by the optional "reset counters" step of a full violation-log purge:
     * the event rows are gone, so the per-session totals must not keep counting
     * events that no longer exist, or the report would claim violations the log
     * no longer shows.
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE ProctoringSession s SET "
            + "s.totalViolations = 0, s.violationLowCount = 0, s.violationMediumCount = 0, "
            + "s.violationHighCount = 0, s.violationCriticalCount = 0, "
            + "s.fullscreenExitCount = 0, s.tabSwitchCount = 0, "
            + "s.riskScore = 0.0, s.thresholdReached = false "
            + "WHERE s.id IN :sessionIds")
    int resetViolationCounters(@Param("sessionIds") java.util.Collection<Long> sessionIds);

    /**
     * Detaches a staff member from sessions they acted on. The rejected/flagged actor
     * columns are NO ACTION keys to users, so deleting an instructor who reviewed a
     * candidate failed until these were cleared. The sessions themselves (and their
     * evidence) belong to the student and must survive.
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE ProctoringSession s SET s.rejectedBy = null WHERE s.rejectedBy.userId = :userId")
    int clearRejecterByUserId(@Param("userId") Integer userId);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE ProctoringSession s SET s.flaggedBy = null WHERE s.flaggedBy.userId = :userId")
    int clearFlaggerByUserId(@Param("userId") Integer userId);
}
