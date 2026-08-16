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
    screenshotOnViolation: ai && policy.screenshotOnViolation !== false,
    realTimeMonitoring: ai && policy.realTimeMonitoring !== false,
    liveNotifications: ai && policy.liveNotifications !== false,
    continuousIdentityVerification: ai && policy.continuousIdentityVerification !== false,
    captureEvidenceOnViolation: ai && policy.captureEvidenceOnViolation !== false,
    // Shared media settings
    webcamMonitoring: policy?.webcamMonitoring !== false,
    screenMonitoring: policy?.screenMonitoring !== false,
    webcamRequired: policy?.webcamRequired !== false,
    screenSharingRequired: policy?.screenSharingRequired !== false,
    // Non-AI settings
    optionalWebcamRequired: !ai && policy.optionalWebcamRequired === true,
    optionalScreenSharingRequired: !ai && policy.optionalScreenSharingRequired === true,
    assessmentMonitoringEnabled: !ai ? policy.assessmentMonitoringEnabled !== false : true,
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
  // Must match the backend's production heartbeat policy (45s). The frontend
  // heartbeats every 10s, so 45s tolerates ~3 missed beats without killing an
  // active assessment during temporary network delay.
  heartbeatTimeoutSeconds: Math.max(5, policy?.heartbeatTimeoutSeconds ?? 45),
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
  heartbeatTimeoutSeconds: 45, disconnectAutoSubmit: true, singleDeviceLogin: true,
  questionRandomizationEnabled: true, oneQuestionAtATimeMode: false,
  noBackNavigationEnabled: false, hiddenTestCasesEnabled: true,
  // V007 defaults
  microphoneRequired: false, faceVisibilityCheck: true,
  identityVerification: true, profilePhotoMatching: true,
  personDetection: true, mobilePhoneDetection: true,
  prohibitedObjectDetection: true, lookingAwayDetection: true,
  screenshotOnViolation: true,
  realTimeMonitoring: true, liveNotifications: true,
  optionalWebcamRequired: false, optionalScreenSharingRequired: false,
  webcamRequired: true, screenSharingRequired: true,
  continuousIdentityVerification: true, captureEvidenceOnViolation: true,
  assessmentMonitoringEnabled: true,
};

/**
 * Builds the student-facing "Assessment Rules" list from the actual proctoring
 * policy configuration. Only rules backed by an enabled policy feature are
 * shown, so what the student sees always matches what is enforced:
 *
 * - AI-specific rules (face detection, identity verification, object/device
 *   detection, audio analysis, AI evidence capture) are emitted ONLY when
 *   `aiProctoring` is enabled.
 * - `true` shows the rule, `false` hides it. `undefined`/`null` fall back to
 *   the application's default policy (`defaultPolicy`) — a missing property
 *   never flips a rule on or off by itself.
 * - Rules that share the same user-facing requirement are combined into a
 *   single statement (e.g. face detection + face visibility + face tracking).
 *
 * Returns an array of { icon, text } rules — `icon` is one of the guideline
 * icon keys used by AssessmentGuidelinesPage, `text` is the student-facing
 * rule statement.
 */
export function buildAssessmentRules(policy) {
  const p = { ...defaultPolicy, ...(policy || {}) };
  const ai = isAiProctoringEnabled(p);
  const rules = [];
  const push = (icon, text) => rules.push({ icon, text });

  // ── AI proctoring rules (only when AI proctoring is enabled) ──
  if (ai) {
    // Face detection, face visibility check, and face tracking all produce the
    // same user-facing requirement — keep the face in view — so they are shown
    // as one combined rule.
    if (p.faceDetectionEnabled || p.faceVisibilityCheck || p.personDetection) {
      push(
        'camera',
        'Keep your face clearly visible and within the camera frame throughout the assessment.',
      );
    }
    if (p.multipleFaceDetection) {
      push('users', 'Only one person is permitted in the camera view.');
    }
    if (p.lookingAwayDetection) {
      push('eye', 'Avoid repeatedly looking away from the screen.');
    }
    if (p.identityVerification || p.profilePhotoMatching) {
      push('fingerprint', 'Your identity will be verified before the assessment.');
    }
    if (p.continuousIdentityVerification) {
      push('fingerprint', 'Your identity may be re-verified during the assessment.');
    }
    if (p.mobilePhoneDetection) {
      push('phone-off', 'Mobile phones are prohibited.');
    }
    if (p.prohibitedObjectDetection) {
      push('ban',
        'Unauthorized objects such as books, notes, or secondary devices may be detected and flagged.');
    }
    // Audio monitoring covers suspicious-noise detection — one combined rule.
    if (p.audioMonitoring) {
      push('mic',
        'Audio activity may be monitored — suspicious or unusual sounds may be flagged.');
    }
    // "Flagged, recorded, and reported" is only true when the policy actually
    // enables real-time analysis, evidence capture, or live instructor alerts.
    if (
      p.realTimeMonitoring ||
      p.screenshotOnViolation ||
      p.captureEvidenceOnViolation ||
      p.liveNotifications
    ) {
      push('alert',
        'Suspicious activity will be flagged, recorded, and reported to your instructor.');
    }
  }

  // ── Webcam & screen media rules (AI and non-AI) ──
  if (p.webcamMonitoring) {
    push('camera', 'Webcam access is required and the webcam feed is monitored.');
  } else if (p.webcamRequired) {
    push('camera', 'A working webcam is required for this assessment.');
  }

  if (p.screenSharingRequired) {
    push('monitor', 'Screen sharing is required — screen activity may be monitored.');
  } else if (p.screenMonitoring) {
    push('monitor', 'Screen activity will be monitored during the assessment.');
  }

  // ── Browser & security controls (AI and non-AI) ──
  if (p.fullscreenRequired) {
    push('lock', 'Fullscreen mode is required — exiting fullscreen is flagged.');
  }
  // Tab switching, multi-tab, and leaving the window share one requirement.
  if (p.tabSwitchDetectionEnabled || p.multiTabDetectionEnabled) {
    push('monitor', 'Do not switch tabs, open additional tabs, or leave the assessment window.');
  }
  if (!p.copyPasteAllowed) {
    push('clipboard', 'Copy, paste, and clipboard operations are restricted.');
  }
  if (p.rightClickDisabled) {
    push('mouse', 'Right-click is disabled.');
  }
  if (p.keyboardBlockingEnabled) {
    push('keyboard', 'Restricted keyboard shortcuts are blocked.');
  }
  if (p.textSelectionDisabled) {
    push('scissors', 'Text selection is disabled.');
  }
  if (p.singleDeviceLogin) {
    push('smartphone', 'Only one device or session may be used at a time.');
  }
  if (p.disconnectAutoSubmit) {
    push('alert', 'If your connection drops, your work is auto-submitted.');
  }

  return rules;
}
