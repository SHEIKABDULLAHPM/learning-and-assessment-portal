package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AssessmentTypeRepository extends JpaRepository<AssessmentType, Long> {
    Optional<AssessmentType> findByCategory_CategoryIdAndName(Long categoryId, String name);
    boolean existsByCategory_CategoryIdAndName(Long categoryId, String name);
    List<AssessmentType> findByCategory_CategoryIdAndEnabledTrueOrderByDisplayOrderAsc(Long categoryId);
    List<AssessmentType> findByCategory_CategoryIdOrderByDisplayOrderAsc(Long categoryId);
}