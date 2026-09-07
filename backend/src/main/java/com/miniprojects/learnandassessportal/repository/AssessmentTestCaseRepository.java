package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentTestCase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AssessmentTestCaseRepository extends JpaRepository<AssessmentTestCase, Long> {
    List<AssessmentTestCase> findByQuestion_QuestionIdOrderByTestCaseOrderAsc(Long questionId);
    List<AssessmentTestCase> findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(Long questionId, Boolean isHidden);

    void deleteByQuestion_Assessment_AssessmentId(Long assessmentId);
}
