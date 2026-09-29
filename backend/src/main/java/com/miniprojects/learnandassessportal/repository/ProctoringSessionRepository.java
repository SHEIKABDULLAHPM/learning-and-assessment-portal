package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.ProctoringSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    List<ProctoringSession> findByAssessment_AssessmentIdAndApprovalStatusOrderByStartedAtDesc(
            Long assessmentId, ProctoringSession.ApprovalStatus approvalStatus);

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

    List<ProctoringSession> findByApprovalStatusOrderByStartedAtDesc(
            ProctoringSession.ApprovalStatus approvalStatus);

    List<ProctoringSession> findByAssessment_Instructor_EmailOrderByStartedAtDesc(String email);

    List<ProctoringSession> findByAssessment_Instructor_EmailAndApprovalStatusOrderByStartedAtDesc(
            String email, ProctoringSession.ApprovalStatus approvalStatus);

    List<ProctoringSession> findByAssessment_Instructor_EmailAndStatusInOrderByStartedAtDesc(
            String email, List<ProctoringSession.SessionStatus> statuses);

    List<ProctoringSession> findByStudent_UserIdOrderByStartedAtDesc(Integer studentId);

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
}
