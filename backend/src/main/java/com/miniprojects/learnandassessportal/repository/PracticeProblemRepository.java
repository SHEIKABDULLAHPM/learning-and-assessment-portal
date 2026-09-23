package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Set;

public interface PracticeProblemRepository extends JpaRepository<PracticeProblem, Long> {
    List<PracticeProblem> findAllByOrderByProblemOrderAsc();
    List<PracticeProblem> findByIsPublishedTrueOrderByProblemOrderAsc();
    List<PracticeProblem> findByDifficultyOrderByProblemOrderAsc(PracticeProblem.Difficulty difficulty);
    List<PracticeProblem> findByPlatformOrderByProblemOrderAsc(PracticeProblem.Platform platform);
    List<PracticeProblem> findByCategoryOrderByProblemOrderAsc(String category);
    java.util.Optional<PracticeProblem> findBySlug(String slug);
    boolean existsBySlug(String slug);
    long countByProblemIdIn(Set<Long> problemIds);
    void deleteAllByProblemIdIn(Set<Long> problemIds);
}
