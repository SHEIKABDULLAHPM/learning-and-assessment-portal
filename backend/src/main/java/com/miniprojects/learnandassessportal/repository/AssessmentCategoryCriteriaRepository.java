package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentCategoryCriteria;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AssessmentCategoryCriteriaRepository extends JpaRepository<AssessmentCategoryCriteria, Long> {

    List<AssessmentCategoryCriteria> findByAssessment_AssessmentIdOrderByCriteriaIdAsc(Long assessmentId);

    Optional<AssessmentCategoryCriteria> findByAssessment_AssessmentIdAndCategory_CategoryId(
            Long assessmentId, Long categoryId);

    /**
     * Bulk delete used by the configuration endpoint (removing criteria the instructor
     * unticked) and by the assessment delete cascade. Bulk JPQL, not a derived delete, so
     * Hibernate never tries to null the FK and trip the NOT NULL column.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM AssessmentCategoryCriteria c WHERE c.assessment.assessmentId = :assessmentId")
    int deleteByAssessment_AssessmentId(@Param("assessmentId") Long assessmentId);
}
