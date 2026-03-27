package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.CodeExecution;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CodeExecutionRepository extends JpaRepository<CodeExecution, Long> {
    List<CodeExecution> findByUserIdOrderByExecutedAtDesc(Integer userId);
}
