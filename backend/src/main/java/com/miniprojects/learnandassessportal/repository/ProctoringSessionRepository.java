<<<<<<< Updated upstream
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

    List<ProctoringSession> findByStudent_UserIdOrderByStartedAtDesc(Integer studentId);

    Optional<ProctoringSession> findByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
            Long assessmentId, Integer studentId, List<ProctoringSession.SessionStatus> statuses);

    List<ProctoringSession> findByStudent_UserIdAndStatusInOrderByStartedAtDesc(
            Integer studentId, List<ProctoringSession.SessionStatus> statuses);

        void deleteByAssessment_Course_CourseId(Integer courseId);
}
=======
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

    List<ProctoringSession> findByStudent_UserIdOrderByStartedAtDesc(Integer studentId);

    Optional<ProctoringSession> findByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
            Long assessmentId, Integer studentId, List<ProctoringSession.SessionStatus> statuses);

    List<ProctoringSession> findByStudent_UserIdAndStatusInOrderByStartedAtDesc(
            Integer studentId, List<ProctoringSession.SessionStatus> statuses);

        void deleteByAssessment_Course_CourseId(Integer courseId);
}
>>>>>>> Stashed changes
