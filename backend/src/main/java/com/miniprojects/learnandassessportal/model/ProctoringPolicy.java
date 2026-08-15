package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "proctoring_policies")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProctoringPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long policyId;

    @OneToOne
    @JoinColumn(name = "assessment_id", nullable = false, unique = true)
    @JsonIgnore
    private Assessment assessment;

    @Builder.Default
    @Column(nullable = false)
    private Boolean aiProctoring = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean tabSwitchDetectionEnabled = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean multiTabDetectionEnabled = true;

    @Builder.Default
    @Column(nullable = false)
    private Integer tabSwitchLimit = 2;

    @Builder.Default
    @Column(nullable = false)
    private Boolean copyPasteAllowed = false;

    @Builder.Default
    @Column(nullable = false)
    private Boolean pasteInAnswersAllowed = false;

    @Builder.Default
    @Column(nullable = false)
    private Boolean fullscreenRequired = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean clipboardMonitoring = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean rightClickDisabled = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean keyboardBlockingEnabled = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean textSelectionDisabled = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean webcamMonitoring = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean screenMonitoring = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean faceDetectionEnabled = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean multipleFaceDetection = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean audioMonitoring = true;

    @Builder.Default
    @Column(nullable = false)
    private Integer warningThreshold = 3;

    @Builder.Default
    @Column(nullable = false)
    private Boolean autoTerminate = true;

    @Builder.Default
    @Column(nullable = false)
    private Integer maxViolationLimit = 5;

    @Builder.Default
    @Column(nullable = false)
    private Integer heartbeatTimeoutSeconds = 45;

    @Builder.Default
    @Column(nullable = false)
    private Boolean disconnectAutoSubmit = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean singleDeviceLogin = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean questionRandomizationEnabled = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean oneQuestionAtATimeMode = false;

    @Builder.Default
    @Column(nullable = false)
    private Boolean noBackNavigationEnabled = false;

    @Builder.Default
    @Column(nullable = false)
    private Boolean hiddenTestCasesEnabled = true;

    // ─── V007: New AI/Non-AI Proctored Assessment Configuration ───

    @Builder.Default
    @Column(nullable = false)
    private Boolean microphoneRequired = false;

    @Builder.Default
    @Column(nullable = false)
    private Boolean faceVisibilityCheck = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean identityVerification = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean profilePhotoMatching = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean personDetection = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean mobilePhoneDetection = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean prohibitedObjectDetection = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean lookingAwayDetection = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean browserFocusDetection = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean screenshotOnViolation = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean realTimeMonitoring = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean liveNotifications = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean optionalWebcamRequired = false;

    @Builder.Default
    @Column(nullable = false)
    private Boolean optionalScreenSharingRequired = false;

    @Builder.Default
    @Column(nullable = false)
    private Boolean webcamRequired = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean screenSharingRequired = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean continuousIdentityVerification = false;

    @Builder.Default
    @Column(nullable = false)
    private Boolean captureEvidenceOnViolation = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean assessmentMonitoringEnabled = true;

    @Builder.Default
    @Column(nullable = false)
    private Integer policyVersion = 1;

    @Builder.Default
    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Builder.Default
    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PrePersist
    public void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
    }

    @PreUpdate
    public void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}