package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.TestCase;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TestCaseRepository extends JpaRepository<TestCase, Long> {
    List<TestCase> findByProblem_ProblemIdOrderByTestCaseOrderAsc(Long problemId);
    List<TestCase> findByProblem_ProblemIdAndIsHiddenOrderByTestCaseOrderAsc(Long problemId, Boolean isHidden);
    List<TestCase> findByIsHidden(Boolean isHidden);
    @org.springframework.transaction.annotation.Transactional
    void deleteByIsHidden(Boolean isHidden);
    void deleteByProblem_ProblemId(Long problemId);
}
