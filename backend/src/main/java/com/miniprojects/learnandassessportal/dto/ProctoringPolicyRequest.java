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
}