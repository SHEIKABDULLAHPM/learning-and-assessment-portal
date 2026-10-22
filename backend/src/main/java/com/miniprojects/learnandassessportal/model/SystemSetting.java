package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "system_settings")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SystemSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    @Builder.Default
    private Boolean enableSelfRegistration = true;

    @Column(nullable = false)
    @Builder.Default
    private Boolean enableGoogleAuth = false;

    @Column(name = "booking_slot_cleanup_hours", nullable = false)
    @Builder.Default
    private Integer bookingSlotCleanupHours = 24;

    /**
     * Days to keep violation evidence (screenshot_data + details payload) before it is
     * stripped from the row. Authoritative retention knob (admin UI); the
     * {@code proctoring.evidence-retention-days} property is only the fallback when the
     * singleton settings row is missing. {@code <= 0} disables evidence stripping.
     */
    @Column(name = "proctoring_evidence_retention_days", nullable = false)
    @Builder.Default
    private Integer proctoringEvidenceRetentionDays = 90;

    /**
     * Days to keep the violation event rows themselves (type, severity, detected_at,
     * confidence) before they are deleted from {@code proctoring_violations}. Defaults to
     * the same 90-day window as evidence so a fresh install behaves exactly like a
     * pre-retention install. {@code <= 0} disables event deletion.
     */
    @Column(name = "proctoring_log_retention_days", nullable = false)
    @Builder.Default
    private Integer proctoringLogRetentionDays = 90;

    @Column(name = "proctoring_evidence_cleanup_enabled", nullable = false)
    @Builder.Default
    private Boolean proctoringEvidenceCleanupEnabled = true;

    /** When true the cleanup reports what it *would* do and writes nothing. */
    @Column(name = "proctoring_evidence_cleanup_dry_run", nullable = false)
    @Builder.Default
    private Boolean proctoringEvidenceCleanupDryRun = false;

    /** Rows processed per batch, per phase (strip / delete). */
    @Column(name = "proctoring_evidence_cleanup_batch", nullable = false)
    @Builder.Default
    private Integer proctoringEvidenceCleanupBatch = 500;
}
