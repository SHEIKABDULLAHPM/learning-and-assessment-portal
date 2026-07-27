package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.PracticeSubmission;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PracticeSubmissionRepository extends JpaRepository<PracticeSubmission, Long> {
    List<PracticeSubmission> findByUser_UserIdOrderBySubmittedAtDesc(Integer userId);
    List<PracticeSubmission> findByProblem_ProblemIdOrderBySubmittedAtDesc(Long problemId);
    List<PracticeSubmission> findByUser_UserIdAndProblem_ProblemIdOrderBySubmittedAtDesc(Integer userId, Long problemId);
}
