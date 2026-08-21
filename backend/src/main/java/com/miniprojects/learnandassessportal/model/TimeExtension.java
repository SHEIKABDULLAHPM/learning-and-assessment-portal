package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Audit record for a time extension granted on an assessment attempt.
 * Each extension is immutable once created — multiple extensions on the same
 * attempt form a chain with the latest one being authoritative for the
 * effective deadline.
 */
@Entity
@Table(name = "time_extensions")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TimeExtension {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long extensionId;

    @ManyToOne
    @JoinColumn(name = "attempt_id", nullable = false)
    @JsonIgnoreProperties({"assessment", "student", "slot", "parentAttempt", "result"})
    private AssessmentAttempt attempt;

    /** The original deadline before this extension was applied. */
    @Column(name = "original_deadline", nullable = false)
    private LocalDateTime originalDeadline;

    /** Duration of this extension in minutes. */
    @Column(name = "extension_minutes", nullable = false)
    private Integer extensionMinutes;

    /** The new deadline after applying this extension. */
    @Column(name = "new_deadline", nullable = false)
    private LocalDateTime newDeadline;

    /** Instructor/admin reason for granting the extension. */
    @Column(name = "reason", columnDefinition = "TEXT")
    private String reason;

    /** Who granted the extension (instructor/admin email). */
    @Column(name = "granted_by", nullable = false)
    private String grantedBy;

    /** When the extension was granted. */
    @Column(name = "granted_at", nullable = false)
    private LocalDateTime grantedAt;

    /** Whether this extension is the latest (effective) one for the attempt. */
    @Column(name = "is_latest", nullable = false)
    @Builder.Default
    private Boolean isLatest = true;

    /** Scope of the extension: INDIVIDUAL (single student) or SLOT (all students in a time slot). */
    @Enumerated(EnumType.STRING)
    @Column(name = "extension_scope", nullable = false)
    @Builder.Default
    private ExtensionScope extensionScope = ExtensionScope.INDIVIDUAL;

    /** When scope=SLOT, the slot this extension applies to (null for INDIVIDUAL). */
    @ManyToOne
    @JoinColumn(name = "slot_id")
    @JsonIgnoreProperties({"assessment", "student"})
    private AssessmentSlot slot;

    public enum ExtensionScope {
        INDIVIDUAL, SLOT
    }
}