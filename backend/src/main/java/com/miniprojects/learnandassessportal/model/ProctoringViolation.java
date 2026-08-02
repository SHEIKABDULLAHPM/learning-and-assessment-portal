package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;
import com.miniprojects.learnandassessportal.security.EncryptedStringConverter;

import java.time.LocalDateTime;

@Entity
@Table(name = "proctoring_violations", indexes = {
    @Index(name = "idx_violation_session", columnList = "session_id")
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
}
