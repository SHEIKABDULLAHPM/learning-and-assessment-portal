package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {
}
