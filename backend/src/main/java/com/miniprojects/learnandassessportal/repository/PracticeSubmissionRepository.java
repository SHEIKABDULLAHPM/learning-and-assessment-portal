package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.PracticeSubmission;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Set;

public interface PracticeSubmissionRepository extends JpaRepository<PracticeSubmission, Long> {
    List<PracticeSubmission> findByUser_UserIdOrderBySubmittedAtDesc(Integer userId);
    List<PracticeSubmission> findByProblem_ProblemIdOrderBySubmittedAtDesc(Long problemId);
    List<PracticeSubmission> findByUser_UserIdAndProblem_ProblemIdOrderBySubmittedAtDesc(Integer userId, Long problemId);

    /** Read-only counts: archiving a problem must report, never delete, student work. */
    long countByProblem_ProblemId(Long problemId);
    long countByProblem_ProblemIdIn(Set<Long> problemIds);

    void deleteByProblem_ProblemId(Long problemId);
    void deleteByProblem_ProblemIdIn(Set<Long> problemIds);
    void deleteByUser_UserId(Integer userId);
}
