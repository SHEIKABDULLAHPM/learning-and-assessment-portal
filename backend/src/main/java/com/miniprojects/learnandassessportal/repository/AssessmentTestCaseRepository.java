package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentTestCase;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AssessmentTestCaseRepository extends JpaRepository<AssessmentTestCase, Long> {
    List<AssessmentTestCase> findByQuestion_QuestionIdOrderByTestCaseOrderAsc(Long questionId);
    List<AssessmentTestCase> findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(Long questionId, Boolean isHidden);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM AssessmentTestCase tc WHERE tc.question.assessment.id = :assessmentId")
    void deleteByQuestion_Assessment_AssessmentId(@Param("assessmentId") Long assessmentId);
}
