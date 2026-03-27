<<<<<<< Updated upstream
package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentSubmission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AssessmentSubmissionRepository extends JpaRepository<AssessmentSubmission, Long> {
    List<AssessmentSubmission> findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(Long assessmentId, Integer userId);
    Optional<AssessmentSubmission> findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserId(Long assessmentId, Long questionId, Integer userId);
    List<AssessmentSubmission> findByAssessment_AssessmentIdOrderBySubmittedAtDesc(Long assessmentId);
    void deleteByAssessment_Course_CourseId(Integer courseId);
}
=======
package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentSubmission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AssessmentSubmissionRepository extends JpaRepository<AssessmentSubmission, Long> {
    List<AssessmentSubmission> findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(Long assessmentId, Integer userId);
    Optional<AssessmentSubmission> findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserId(Long assessmentId, Long questionId, Integer userId);
    List<AssessmentSubmission> findByAssessment_AssessmentIdOrderBySubmittedAtDesc(Long assessmentId);
    void deleteByAssessment_Course_CourseId(Integer courseId);
}
>>>>>>> Stashed changes
