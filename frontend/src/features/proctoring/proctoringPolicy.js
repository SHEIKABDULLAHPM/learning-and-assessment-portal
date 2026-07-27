export const isAiProctoringEnabled = (policy) => policy?.aiProctoring !== false;

export const resolveProctoringMode = (policy) => ({
  aiProctoringEnabled: isAiProctoringEnabled(policy),
});

export const getActiveProctoringSettings = (policy) => {
  if (!policy) return {};
  const ai = isAiProctoringEnabled(policy);
  return {
    ...policy,
    // AI-specific settings (only relevant when aiProctoring is true)
    faceDetectionEnabled: ai && policy.faceDetectionEnabled !== false,
    multipleFaceDetection: ai && policy.multipleFaceDetection !== false,
    audioMonitoring: ai && policy.audioMonitoring !== false,
    microphoneRequired: ai && policy.microphoneRequired === true,
    faceVisibilityCheck: ai && policy.faceVisibilityCheck !== false,
    identityVerification: ai && policy.identityVerification !== false,
    profilePhotoMatching: ai && policy.profilePhotoMatching !== false,
    personDetection: ai && policy.personDetection !== false,
    mobilePhoneDetection: ai && policy.mobilePhoneDetection !== false,
    prohibitedObjectDetection: ai && policy.prohibitedObjectDetection !== false,
    lookingAwayDetection: ai && policy.lookingAwayDetection !== false,
    browserFocusDetection: ai && policy.browserFocusDetection !== false,
    screenshotOnViolation: ai && policy.screenshotOnViolation !== false,
    realTimeMonitoring: ai && policy.realTimeMonitoring !== false,
    liveNotifications: ai && policy.liveNotifications !== false,
    continuousIdentityVerification: ai && policy.continuousIdentityVerification !== false,
    captureEvidenceOnViolation: ai && policy.captureEvidenceOnViolation !== false,
    // Non-AI settings
    optionalWebcamRequired: !ai && policy.optionalWebcamRequired === true,
    optionalScreenSharingRequired: !ai && policy.optionalScreenSharingRequired === true,
    assessmentMonitoringEnabled: !ai ? policy.assessmentMonitoringEnabled !== false : true,
    webcamRequired: policy?.webcamRequired !== false,
    screenSharingRequired: policy?.screenSharingRequired !== false,
  };
};

export const getAiSettings = (policy) => ({
  faceDetectionEnabled: policy?.faceDetectionEnabled !== false,
  multipleFaceDetection: policy?.multipleFaceDetection !== false,
  audioMonitoring: policy?.audioMonitoring !== false,
  microphoneRequired: policy?.microphoneRequired === true,
  faceVisibilityCheck: policy?.faceVisibilityCheck !== false,
  identityVerification: policy?.identityVerification !== false,
  profilePhotoMatching: policy?.profilePhotoMatching !== false,
  personDetection: policy?.personDetection !== false,
  mobilePhoneDetection: policy?.mobilePhoneDetection !== false,
  prohibitedObjectDetection: policy?.prohibitedObjectDetection !== false,
  lookingAwayDetection: policy?.lookingAwayDetection !== false,
  browserFocusDetection: policy?.browserFocusDetection !== false,
  screenshotOnViolation: policy?.screenshotOnViolation !== false,
  realTimeMonitoring: policy?.realTimeMonitoring !== false,
  liveNotifications: policy?.liveNotifications !== false,
  continuousIdentityVerification: policy?.continuousIdentityVerification !== false,
  captureEvidenceOnViolation: policy?.captureEvidenceOnViolation !== false,
});

export const getNonAiSettings = (policy) => ({
  webcamMonitoring: policy?.webcamMonitoring !== false,
  screenMonitoring: policy?.screenMonitoring !== false,
  fullscreenRequired: policy?.fullscreenRequired !== false,
  webcamRequired: policy?.webcamRequired !== false,
  screenSharingRequired: policy?.screenSharingRequired !== false,
  optionalWebcamRequired: policy?.optionalWebcamRequired === true,
  optionalScreenSharingRequired: policy?.optionalScreenSharingRequired === true,
  assessmentMonitoringEnabled: policy?.assessmentMonitoringEnabled !== false,
});

export const getSecurityControls = (policy) => ({
  tabSwitchDetectionEnabled: policy?.tabSwitchDetectionEnabled !== false,
  multiTabDetectionEnabled: policy?.multiTabDetectionEnabled !== false,
  tabSwitchLimit: policy?.tabSwitchLimit ?? 2,
  copyPasteAllowed: policy?.copyPasteAllowed === true,
  pasteInAnswersAllowed: policy?.pasteInAnswersAllowed === true,
  clipboardMonitoring: policy?.clipboardMonitoring !== false,
  rightClickDisabled: policy?.rightClickDisabled !== false,
  keyboardBlockingEnabled: policy?.keyboardBlockingEnabled !== false,
  textSelectionDisabled: policy?.textSelectionDisabled !== false,
  fullscreenRequired: policy?.fullscreenRequired !== false,
  webcamRequired: policy?.webcamRequired !== false,
  screenSharingRequired: policy?.screenSharingRequired !== false,
});

export const getViolationRules = (policy) => ({
  warningThreshold: Math.max(1, policy?.warningThreshold ?? 3),
  maxViolationLimit: Math.max(1, policy?.maxViolationLimit ?? 5),
  autoTerminate: policy?.autoTerminate !== false,
});

export const getSessionPolicy = (policy) => ({
  singleDeviceLogin: policy?.singleDeviceLogin !== false,
  disconnectAutoSubmit: policy?.disconnectAutoSubmit !== false,
  heartbeatTimeoutSeconds: Math.max(5, policy?.heartbeatTimeoutSeconds ?? 30),
});

export const getQuestionFlow = (policy) => ({
  questionRandomizationEnabled: policy?.questionRandomizationEnabled !== false,
  oneQuestionAtATimeMode: policy?.oneQuestionAtATimeMode === true,
  noBackNavigationEnabled: policy?.noBackNavigationEnabled === true,
  hiddenTestCasesEnabled: policy?.hiddenTestCasesEnabled !== false,
});

export const defaultPolicy = {
  aiProctoring: true,
  tabSwitchDetectionEnabled: true, multiTabDetectionEnabled: true, tabSwitchLimit: 2,
  copyPasteAllowed: false, pasteInAnswersAllowed: false,
  fullscreenRequired: true, clipboardMonitoring: true, rightClickDisabled: true,
  keyboardBlockingEnabled: true, textSelectionDisabled: true,
  webcamMonitoring: true, screenMonitoring: true,
  faceDetectionEnabled: true, multipleFaceDetection: true, audioMonitoring: true,
  warningThreshold: 3, autoTerminate: true, maxViolationLimit: 5,
  heartbeatTimeoutSeconds: 30, disconnectAutoSubmit: true, singleDeviceLogin: true,
  questionRandomizationEnabled: true, oneQuestionAtATimeMode: false,
  noBackNavigationEnabled: false, hiddenTestCasesEnabled: true,
  // V007 defaults
  microphoneRequired: false, faceVisibilityCheck: true,
  identityVerification: true, profilePhotoMatching: true,
  personDetection: true, mobilePhoneDetection: true,
  prohibitedObjectDetection: true, lookingAwayDetection: true,
  browserFocusDetection: true, screenshotOnViolation: true,
  realTimeMonitoring: true, liveNotifications: true,
  optionalWebcamRequired: false, optionalScreenSharingRequired: false,
  webcamRequired: true, screenSharingRequired: true,
  continuousIdentityVerification: true, captureEvidenceOnViolation: true,
  assessmentMonitoringEnabled: true,
};
