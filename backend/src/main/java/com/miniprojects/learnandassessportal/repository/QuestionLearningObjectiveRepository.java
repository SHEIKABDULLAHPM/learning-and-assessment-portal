package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.QuestionLearningObjective;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface QuestionLearningObjectiveRepository extends JpaRepository<QuestionLearningObjective, Long> {

    List<QuestionLearningObjective> findByQuestionIdOrderByMappingIdAsc(Long questionId);

    List<QuestionLearningObjective> findByQuestionIdInOrderByMappingIdAsc(Collection<Long> questionIds);

    long countByObjectiveId(Long objectiveId);

    long countByQuestionId(Long questionId);

    /**
     * True when at least one question of this assessment carries an objective tag, i.e.
     * the paper is OBE-configured. One aggregate query, so grading never walks the bank
     * per question. A question's tag rows cascade with the question, so this cannot be
     * inflated by a deleted question.
     */
    @Query("SELECT COUNT(t) FROM QuestionLearningObjective t "
            + "WHERE t.questionId IN (SELECT q.questionId FROM AssessmentQuestion q "
            + "WHERE q.assessment.assessmentId = :assessmentId)")
    long countByAssessmentId(@Param("assessmentId") Long assessmentId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM QuestionLearningObjective m WHERE m.questionId = :questionId")
    void deleteByQuestionIdBulk(@Param("questionId") Long questionId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM QuestionLearningObjective m WHERE m.questionId IN :questionIds")
    void deleteByQuestionIdInBulk(@Param("questionIds") Collection<Long> questionIds);
}
