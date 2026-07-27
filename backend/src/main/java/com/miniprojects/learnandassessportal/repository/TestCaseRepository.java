package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.TestCase;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TestCaseRepository extends JpaRepository<TestCase, Long> {
    List<TestCase> findByProblem_ProblemIdOrderByTestCaseOrderAsc(Long problemId);
}
