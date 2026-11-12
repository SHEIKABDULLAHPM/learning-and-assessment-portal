package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.PracticeProgress;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PracticeProgressRepository extends JpaRepository<PracticeProgress, Long> {
    List<PracticeProgress> findByUser_UserId(Integer userId);
    Optional<PracticeProgress> findByUser_UserIdAndProblem_ProblemId(Integer userId, Long problemId);
    void deleteByProblem_ProblemId(Long problemId);
    void deleteByUser_UserId(Integer userId);
}
