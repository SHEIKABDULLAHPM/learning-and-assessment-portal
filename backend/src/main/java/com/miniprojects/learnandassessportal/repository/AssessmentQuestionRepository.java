package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface AssessmentQuestionRepository extends JpaRepository<AssessmentQuestion, Long> {
    @Query("SELECT q FROM AssessmentQuestion q LEFT JOIN FETCH q.section s LEFT JOIN FETCH s.category LEFT JOIN FETCH s.type WHERE q.assessment.assessmentId = :assessmentId ORDER BY q.difficulty ASC")
    List<AssessmentQuestion> findByAssessment_AssessmentIdOrderByDifficultyAsc(@Param("assessmentId") Long assessmentId);
    List<AssessmentQuestion> findByAssessment_AssessmentIdAndDifficulty(Long assessmentId, AssessmentQuestion.Difficulty difficulty);
    @Query("SELECT q FROM AssessmentQuestion q LEFT JOIN FETCH q.section s LEFT JOIN FETCH s.category LEFT JOIN FETCH s.type WHERE q.questionId IN :ids")
    List<AssessmentQuestion> findByQuestionIdIn(@Param("ids") Collection<Long> ids);
    List<AssessmentQuestion> findByQuestionIdInAndAssessment_AssessmentId(
            Collection<Long> ids, Long assessmentId);

    java.util.Optional<AssessmentQuestion> findByQuestionIdAndAssessment_AssessmentId(
            Long questionId, Long assessmentId);

    /** All questions belonging to a section. */
    List<AssessmentQuestion> findBySection_SectionId(Long sectionId);

    /** Number of questions currently filed under a section. */
    long countBySection_SectionId(Long sectionId);

    /** Count questions in a section that have submissions for a given attempt+student. */
    @Query("SELECT COUNT(q) FROM AssessmentQuestion q WHERE q.section.sectionId = :sectionId " +
           "AND EXISTS (SELECT 1 FROM AssessmentSubmission s WHERE s.question = q " +
           "AND s.attempt.attemptId = :attemptId AND s.student.userId = :studentId)")
    long countBySection_SectionIdAndSubmissionExists(
            @Param("sectionId") Long sectionId,
            @Param("attemptId") Long attemptId,
            @Param("studentId") Integer studentId);

    /** All questions for an assessment in a specific section, ordered by difficulty. */
    List<AssessmentQuestion> findByAssessment_AssessmentIdAndSection_SectionIdOrderByDifficultyAsc(
            Long assessmentId, Long sectionId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM AssessmentQuestion q WHERE q.assessment.id = :assessmentId")
    void deleteByAssessment_AssessmentId(@Param("assessmentId") Long assessmentId);
}
