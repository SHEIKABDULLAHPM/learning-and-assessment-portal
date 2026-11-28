package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentSection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AssessmentSectionRepository extends JpaRepository<AssessmentSection, Long> {

    /** All enabled sections for an assessment, ordered by display_order. */
    @Query("SELECT s FROM AssessmentSection s LEFT JOIN FETCH s.category LEFT JOIN FETCH s.type WHERE s.assessment.assessmentId = :assessmentId AND s.enabled = true ORDER BY s.displayOrder ASC")
    List<AssessmentSection> findByAssessment_AssessmentIdAndEnabledTrueOrderByDisplayOrderAsc(@Param("assessmentId") Long assessmentId);

    /** All sections for an assessment (including disabled), ordered by display_order. */
    @Query("SELECT s FROM AssessmentSection s LEFT JOIN FETCH s.category LEFT JOIN FETCH s.type WHERE s.assessment.assessmentId = :assessmentId ORDER BY s.displayOrder ASC")
    List<AssessmentSection> findByAssessment_AssessmentIdOrderByDisplayOrderAsc(@Param("assessmentId") Long assessmentId);

    /** Find a section by assessment + display order. */
    Optional<AssessmentSection> findByAssessment_AssessmentIdAndDisplayOrder(Long assessmentId, Integer displayOrder);

    /** Find a section by assessment + exact title (used to FK-link questions). */
    Optional<AssessmentSection> findByAssessment_AssessmentIdAndTitleIgnoreCase(Long assessmentId, String title);

    /** Count sections for an assessment. */
    long countByAssessment_AssessmentId(Long assessmentId);

    /** Get the maximum display order for an assessment. */
    @Query("SELECT COALESCE(MAX(s.displayOrder), 0) FROM AssessmentSection s WHERE s.assessment.assessmentId = :assessmentId")
    int findMaxDisplayOrder(@Param("assessmentId") Long assessmentId);

    /** Delete all sections for an assessment. */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM AssessmentSection s WHERE s.assessment.id = :assessmentId")
    void deleteByAssessment_AssessmentId(@Param("assessmentId") Long assessmentId);

    /** Check if an assessment has any sections. */
    boolean existsByAssessment_AssessmentId(Long assessmentId);

    /** Find the first section (lowest display order) for an assessment. */
    Optional<AssessmentSection> findFirstByAssessment_AssessmentIdAndEnabledTrueOrderByDisplayOrderAsc(Long assessmentId);
}
