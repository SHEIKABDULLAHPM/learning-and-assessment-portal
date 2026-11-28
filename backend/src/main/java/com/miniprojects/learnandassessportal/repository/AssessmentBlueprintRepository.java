package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentBlueprint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AssessmentBlueprintRepository extends JpaRepository<AssessmentBlueprint, Long> {

    List<AssessmentBlueprint> findByAssessmentIdOrderByVersionDesc(Long assessmentId);

    Optional<AssessmentBlueprint> findFirstByAssessmentIdAndStatusOrderByVersionDesc(
            Long assessmentId, AssessmentBlueprint.Status status);

    Optional<AssessmentBlueprint> findByAssessmentIdAndVersion(Long assessmentId, Integer version);

    long countByAssessmentId(Long assessmentId);
}
