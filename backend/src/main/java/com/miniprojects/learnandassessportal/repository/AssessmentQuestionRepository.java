package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AssessmentQuestionRepository extends JpaRepository<AssessmentQuestion, Long> {
    List<AssessmentQuestion> findByAssessment_AssessmentIdOrderByDifficultyAsc(Long assessmentId);
    List<AssessmentQuestion> findByAssessment_AssessmentIdAndDifficulty(Long assessmentId, AssessmentQuestion.Difficulty difficulty);
}
