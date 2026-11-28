package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Set;

public interface PracticeProblemRepository extends JpaRepository<PracticeProblem, Long> {
    /** Active catalogue (archived rows are soft-deleted and must never be listed). */
    List<PracticeProblem> findAllByArchivedFalseOrderByProblemOrderAsc();
    List<PracticeProblem> findByIsPublishedTrueAndArchivedFalseOrderByProblemOrderAsc();
    List<PracticeProblem> findByDifficultyOrderByProblemOrderAsc(PracticeProblem.Difficulty difficulty);
    List<PracticeProblem> findByPlatformOrderByProblemOrderAsc(PracticeProblem.Platform platform);
    List<PracticeProblem> findByCategoryOrderByProblemOrderAsc(String category);
    java.util.Optional<PracticeProblem> findBySlug(String slug);
    boolean existsBySlug(String slug);
    List<PracticeProblem> findByProblemIdIn(Set<Long> problemIds);
    long countByArchivedFalse();
    long countByProblemIdIn(Set<Long> problemIds);
}
