package com.miniprojects.learnandassessportal.dto;

import lombok.Data;

@Data
public class ProctoringPolicyRequest {
    private Boolean aiProctoring;
    private Boolean tabSwitchDetectionEnabled;
    private Boolean multiTabDetectionEnabled;
    private Integer tabSwitchLimit;
    private Boolean copyPasteAllowed;
    private Boolean pasteInAnswersAllowed;
    private Boolean fullscreenRequired;
    private Boolean clipboardMonitoring;
    private Boolean rightClickDisabled;
    private Boolean keyboardBlockingEnabled;
    private Boolean textSelectionDisabled;
    private Boolean webcamMonitoring;
    private Boolean screenMonitoring;
    private Boolean faceDetectionEnabled;
    private Boolean multipleFaceDetection;
    private Boolean audioMonitoring;
    private Integer warningThreshold;
    private Boolean autoTerminate;
    private Integer maxViolationLimit;
    private Integer heartbeatTimeoutSeconds;
    private Boolean disconnectAutoSubmit;
    private Boolean singleDeviceLogin;
    private Boolean questionRandomizationEnabled;
    private Boolean oneQuestionAtATimeMode;
    private Boolean noBackNavigationEnabled;
    private Boolean hiddenTestCasesEnabled;

    // V007: New AI/Non-AI Proctored assessment configuration fields
    private Boolean microphoneRequired;
    private Boolean faceVisibilityCheck;
    private Boolean identityVerification;
    private Boolean profilePhotoMatching;
    private Boolean personDetection;
    private Boolean mobilePhoneDetection;
    private Boolean prohibitedObjectDetection;
    private Boolean lookingAwayDetection;
    private Boolean browserFocusDetection;
    private Boolean screenshotOnViolation;
    private Boolean realTimeMonitoring;
    private Boolean liveNotifications;
    private Boolean optionalWebcamRequired;
    private Boolean optionalScreenSharingRequired;
    private Boolean webcamRequired;
    private Boolean screenSharingRequired;
    private Boolean continuousIdentityVerification;
    private Boolean captureEvidenceOnViolation;
    private Boolean assessmentMonitoringEnabled;
}