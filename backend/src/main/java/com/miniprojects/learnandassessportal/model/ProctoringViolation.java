package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;
import com.miniprojects.learnandassessportal.security.EncryptedStringConverter;

import java.time.LocalDateTime;

@Entity
@Table(name = "proctoring_violations", indexes = {
    @Index(name = "idx_violation_session", columnList = "session_id"),
    @Index(name = "idx_violation_detected", columnList = "detected_at"),
    @Index(name = "idx_violation_cleanup", columnList = "evidence_stripped_at, detected_at")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProctoringViolation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "session_id", nullable = false)
    private ProctoringSession session;

    @Column(nullable = false)
    private String violationType;

    @Builder.Default
    private String severity = "MEDIUM";

    private Double confidence;

    /**
     * SHA-256 hash of the evidence payload stored in object storage.
     * Null when no evidence was captured, or when evidence has been
     * stripped (evidenceStrippedAt set) and the reference removed.
     */
    @Column(name = "evidence_hash", length = 64)
    private String evidenceHash;

    /**
     * Human-readable reference/key for the evidence payload in object storage.
     * Format: "sessionId/violationId" or a storage provider-specific key.
     * Null when no evidence was captured, or when evidence has been
     * stripped and the object removed.
     */
    @Column(name = "evidence_reference", length = 255)
    private String evidenceReference;

    /**
     * Payload size in bytes at the time of capture. Used for storage accounting
     * and cleanup reporting. Null when no evidence was captured.
     */
    @Column(name = "evidence_size_bytes")
    private Long evidenceSizeBytes;

    @Column(columnDefinition = "TEXT")
    @Convert(converter = EncryptedStringConverter.class)
    private String details;

    /** Evidence screenshot captured at violation time (JSON: {"webcam": "...", "screen": "..."}). */
    @Column(name = "screenshot_data", columnDefinition = "LONGTEXT")
    @Convert(converter = EncryptedStringConverter.class)
    private String screenshotData;

    private String frameId;

    @Builder.Default
    @Column(nullable = false)
    private LocalDateTime detectedAt = LocalDateTime.now();

    /**
     * Set when the bulky evidence ({@link #screenshotData} + {@link #details}) was removed
     * by the retention sweep while the event row itself is still inside the log retention
     * window. Non-null = "evidence expired and removed according to retention policy".
     * When non-null, evidenceHash and evidenceReference are cleared.
     */
    private LocalDateTime evidenceStrippedAt;
}
