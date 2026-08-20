package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentSubmission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AssessmentSubmissionRepository extends JpaRepository<AssessmentSubmission, Long> {
    List<AssessmentSubmission> findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(Long assessmentId, Integer userId);
    List<AssessmentSubmission> findByAssessment_AssessmentIdAndStudent_UserIdAndAttempt_AttemptIdOrderBySubmittedAtDesc(Long assessmentId, Integer userId, Long attemptId);
    Optional<AssessmentSubmission> findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserId(Long assessmentId, Long questionId, Integer userId);
    Optional<AssessmentSubmission> findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserIdAndAttempt_AttemptId(
            Long assessmentId, Long questionId, Integer userId, Long attemptId);
    List<AssessmentSubmission> findByAssessment_AssessmentIdOrderBySubmittedAtDesc(Long assessmentId);
    List<AssessmentSubmission> findByAssessment_AssessmentIdAndQuestion_QuestionIdIn(Long assessmentId, List<Long> questionIds);
    void deleteByAssessment_AssessmentId(Long assessmentId);
    void deleteByAssessment_Course_CourseId(Integer courseId);
    void deleteByAssessment_AssessmentIdAndStudent_UserId(Long assessmentId, Integer userId);
    void deleteByStudent_UserId(Integer userId);
}
