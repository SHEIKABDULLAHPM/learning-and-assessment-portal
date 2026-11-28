package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.ResultCorrectionAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ResultCorrectionAuditRepository extends JpaRepository<ResultCorrectionAudit, Long> {
    List<ResultCorrectionAudit> findByResultIdOrderByCreatedAtDesc(Long resultId);
}

