package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.ProctoringSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProctoringSessionRepository extends JpaRepository<ProctoringSession, Long> {

    Optional<ProctoringSession> findBySessionId(String sessionId);

    List<ProctoringSession> findByAssessment_AssessmentIdOrderByStartedAtDesc(Long assessmentId);

    List<ProctoringSession> findByAssessment_AssessmentIdAndApprovalStatusOrderByStartedAtDesc(
            Long assessmentId, ProctoringSession.ApprovalStatus approvalStatus);

    List<ProctoringSession> findByStatusInOrderByStartedAtDesc(
            List<ProctoringSession.SessionStatus> statuses);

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
        void deleteByAssessment_AssessmentId(Long assessmentId);
        void deleteByStudent_UserId(Integer userId);
        void deleteByAssessment_AssessmentIdAndStudent_UserId(Long assessmentId, Integer userId);
        long countByAssessment_AssessmentIdAndStudent_UserId(Long assessmentId, Integer userId);
}
