package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.ProctoringActionApproval;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProctoringActionApprovalRepository extends JpaRepository<ProctoringActionApproval, Long> {
    Optional<ProctoringActionApproval> findTopBySessionIdAndActionTypeAndStatusOrderByRequestedAtDesc(
            String sessionId,
            String actionType,
            String status);
}
