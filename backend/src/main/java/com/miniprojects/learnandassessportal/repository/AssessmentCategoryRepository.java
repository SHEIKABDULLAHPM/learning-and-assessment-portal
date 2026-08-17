package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AssessmentCategoryRepository extends JpaRepository<AssessmentCategory, Long> {
    Optional<AssessmentCategory> findByName(String name);
    boolean existsByName(String name);
    List<AssessmentCategory> findByEnabledTrueOrderByDisplayOrderAsc();

    @EntityGraph(attributePaths = {"types"})
    List<AssessmentCategory> findAllByOrderByDisplayOrderAsc();
}