package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.ProctoringViolation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.time.LocalDateTime;

public interface ProctoringViolationRepository extends JpaRepository<ProctoringViolation, Long> {

    List<ProctoringViolation> findBySession_SessionIdOrderByDetectedAtDesc(String sessionId);

    List<ProctoringViolation> findBySession_Assessment_AssessmentIdOrderByDetectedAtDesc(Long assessmentId);

    List<ProctoringViolation> findAllByOrderByDetectedAtDesc();

    List<ProctoringViolation> findBySession_Assessment_Instructor_EmailOrderByDetectedAtDesc(String email);

    List<ProctoringViolation> findBySession_SessionIdInOrderByDetectedAtDesc(List<String> sessionIds);

    long deleteByDetectedAtBefore(LocalDateTime cutoff);

    void deleteBySession_Assessment_Course_CourseId(Integer courseId);
    void deleteBySession_Assessment_AssessmentId(Long assessmentId);
    void deleteBySession_Student_UserId(Integer userId);
    void deleteBySession_Assessment_AssessmentIdAndSession_Student_UserId(Long assessmentId, Integer userId);
    long countBySession_Assessment_AssessmentIdAndSession_Student_UserId(Long assessmentId, Integer userId);
}
