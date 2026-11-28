package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {

    /**
     * Paged audit-trail read with optional filters (ADM-03). All parameters are null-able;
     * actor matches as a case-insensitive fragment, {@code action}/{@code targetType} match
     * exactly (they are codes, not prose), and the range is inclusive.
     */
    @Query("SELECT e FROM AuditEvent e WHERE "
            + "(:actor IS NULL OR LOWER(e.actorEmail) LIKE LOWER(CONCAT('%', :actor, '%'))) "
            + "AND (:action IS NULL OR e.action = :action) "
            + "AND (:targetType IS NULL OR e.targetType = :targetType) "
            + "AND (:targetId IS NULL OR e.targetId = :targetId) "
            + "AND (:from IS NULL OR e.occurredAt >= :from) "
            + "AND (:to IS NULL OR e.occurredAt <= :to)")
    Page<AuditEvent> search(@Param("actor") String actor,
                            @Param("action") String action,
                            @Param("targetType") String targetType,
                            @Param("targetId") String targetId,
                            @Param("from") LocalDateTime from,
                            @Param("to") LocalDateTime to,
                            Pageable pageable);
}
