package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentStateTransition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AssessmentStateTransitionRepository extends JpaRepository<AssessmentStateTransition, Long> {
    List<AssessmentStateTransition> findByEntityTypeAndEntityIdOrderByCreatedAtAsc(String entityType, Long entityId);
}

