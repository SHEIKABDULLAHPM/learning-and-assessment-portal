package com.miniprojects.learnandassessportal.dto;

import lombok.*;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProctoringViolationDto {
    /** Stable row id for React keys and drill-downs (never null on persisted rows). */
    private Long id;
    private String violationType;
    private String severity;
    private Double confidence;
    private String details;
    private String frameId;
    /** Evidence screenshot JSON: {"webcam": "data:image/...", "screen": "data:image/..."} */
    private String screenshotData;
    private LocalDateTime timestamp;

    /** Non-null when the screenshot/details payload was removed by retention. */
    private LocalDateTime evidenceStrippedAt;
    private Integer studentId;
    private String studentName;
    /**
     * Assessment the violation belongs to. Present so a monitoring subsection can scope
     * and group its rows client-side; null on rows whose session is already detached.
     */
    private Long assessmentId;
    private String assessmentTitle;

    /** SHA-256 hash of the evidence payload stored in object storage. */
    private String evidenceHash;
    /** Human-readable reference/key for the evidence payload in object storage. */
    private String evidenceReference;
    /** Payload size in bytes at the time of capture. */
    private Long evidenceSizeBytes;
}
