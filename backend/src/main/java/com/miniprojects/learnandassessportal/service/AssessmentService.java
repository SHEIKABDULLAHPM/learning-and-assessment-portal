package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AssessmentService {
    private static final String VENUE_ONLINE = "ONLINE";
    private static final String QUESTION_NOT_FOUND = "Question not found";
    private static final String STUDENT_NOT_FOUND = "Student not found";
    private static final String RESULT_NOT_FOUND = "Result not found";
    private static final String KEY_ASSESSMENT_ID = "assessmentId";
    private static final String KEY_POLICY_VERSION = "policyVersion";
    private static final String KEY_AI_PROCTORING = "aiProctoring";
    private static final String KEY_TAB_SWITCH_DETECTION = "tabSwitchDetectionEnabled";
    private static final String KEY_MULTI_TAB_DETECTION = "multiTabDetectionEnabled";
    private static final String KEY_TAB_SWITCH_LIMIT = "tabSwitchLimit";
    private static final String KEY_COPY_PASTE_ALLOWED = "copyPasteAllowed";
    private static final String KEY_PASTE_ALLOWED = "pasteInAnswersAllowed";
    private static final String KEY_FULLSCREEN_REQUIRED = "fullscreenRequired";
    private static final String KEY_CLIPBOARD_MONITORING = "clipboardMonitoring";
    private static final String KEY_RIGHT_CLICK_DISABLED = "rightClickDisabled";
    private static final String KEY_KEYBOARD_BLOCKING = "keyboardBlockingEnabled";
    private static final String KEY_TEXT_SELECTION_DISABLED = "textSelectionDisabled";
    private static final String KEY_SINGLE_DEVICE_LOGIN = "singleDeviceLogin";
    private static final String KEY_HEARTBEAT_TIMEOUT = "heartbeatTimeoutSeconds";
    private static final String KEY_DISCONNECT_AUTO_SUBMIT = "disconnectAutoSubmit";
    private static final String KEY_FACE_DETECTION = "faceDetectionEnabled";
    private static final String KEY_MULTIPLE_FACE_DETECTION = "multipleFaceDetection";
    private static final String KEY_AUDIO_MONITORING = "audioMonitoring";
    private static final String KEY_WARNING_THRESHOLD = "warningThreshold";
    private static final String KEY_AUTO_TERMINATE = "autoTerminate";
    private static final String KEY_MAX_VIOLATION_LIMIT = "maxViolationLimit";
    private static final String KEY_QUESTION_RANDOMIZATION = "questionRandomizationEnabled";
    private static final String KEY_ONE_QUESTION_MODE = "oneQuestionAtATimeMode";
    private static final String KEY_NO_BACK_NAVIGATION = "noBackNavigationEnabled";
    private static final String KEY_HIDDEN_TEST_CASES = "hiddenTestCasesEnabled";
    private static final String KEY_WEBCAM_MONITORING = "webcamMonitoring";
    private static final String KEY_SCREEN_MONITORING = "screenMonitoring";

    // V007 fields
    private static final String KEY_MICROPHONE_REQUIRED = "microphoneRequired";
    private static final String KEY_FACE_VISIBILITY_CHECK = "faceVisibilityCheck";
    private static final String KEY_IDENTITY_VERIFICATION = "identityVerification";
    private static final String KEY_PROFILE_PHOTO_MATCHING = "profilePhotoMatching";
    private static final String KEY_PERSON_DETECTION = "personDetection";
    private static final String KEY_MOBILE_PHONE_DETECTION = "mobilePhoneDetection";
    private static final String KEY_PROHIBITED_OBJECT_DETECTION = "prohibitedObjectDetection";
    private static final String KEY_LOOKING_AWAY_DETECTION = "lookingAwayDetection";
    private static final String KEY_BROWSER_FOCUS_DETECTION = "browserFocusDetection";
    private static final String KEY_SCREENSHOT_ON_VIOLATION = "screenshotOnViolation";
    private static final String KEY_REAL_TIME_MONITORING = "realTimeMonitoring";
    private static final String KEY_LIVE_NOTIFICATIONS = "liveNotifications";
    private static final String KEY_OPTIONAL_WEBCAM_REQUIRED = "optionalWebcamRequired";
    private static final String KEY_OPTIONAL_SCREEN_SHARING_REQUIRED = "optionalScreenSharingRequired";
    private static final String KEY_WEBCAM_REQUIRED = "webcamRequired";
    private static final String KEY_SCREEN_SHARING_REQUIRED = "screenSharingRequired";
    private static final String KEY_CONTINUOUS_IDENTITY_VERIFICATION = "continuousIdentityVerification";
    private static final String KEY_CAPTURE_EVIDENCE_ON_VIOLATION = "captureEvidenceOnViolation";
    private static final String KEY_ASSESSMENT_MONITORING_ENABLED = "assessmentMonitoringEnabled";

    private final AssessmentRepository assessmentRepository;
    private final AssessmentQuestionRepository questionRepository;
    private final AssessmentTestCaseRepository testCaseRepository;
    private final AssessmentSlotRepository slotRepository;
    private final AssessmentSubmissionRepository submissionRepository;
    private final AssessmentResultRepository resultRepository;
    private final CourseRepository courseRepository;
    private final UserRepository userRepository;
    private final ProctoringPolicyRepository proctoringPolicyRepository;
    private final ProctoringSessionRepository proctoringSessionRepository;
    private final JDoodleService jdoodleService;
    private final ObjectMapper objectMapper;
    private final SimpMessagingTemplate messagingTemplate;
    private final AuthorizationPolicyService authorizationPolicyService;
    private final AuditLogService auditLogService;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final ModuleRepository moduleRepository;

    private static final List<ProctoringSession.SessionStatus> POLICY_LOCK_STATUSES = List.of(
            ProctoringSession.SessionStatus.PENDING_APPROVAL,
            ProctoringSession.SessionStatus.APPROVED,
            ProctoringSession.SessionStatus.IN_PROGRESS,
            ProctoringSession.SessionStatus.RECONNECTED);

    // ─── Assessment CRUD ──────────────────────────────────────────

    @Transactional
    @PreAuthorize("hasAnyAuthority('COURSE_CREATE','COURSE_EDIT')")
    public Assessment createAssessment(CreateAssessmentRequest request, String instructorEmail) {
        User instructor = authorizationPolicyService.requireUser(instructorEmail);
        authorizationPolicyService.assertInstructorOrAdmin(instructor);

        Course course = courseRepository.findById(request.getCourseId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));

        Assessment assessment = Assessment.builder()
                .title(request.getTitle())
                .description(request.getDescription())
                .course(course)
                .instructor(instructor)
                .scheduledAt(request.getScheduledAt())
                .durationMinutes(request.getDurationMinutes())
                .venue(VENUE_ONLINE)
                .totalSlots(request.getTotalSlots())
                .slotStartDate(request.getSlotStartDate() != null
                        ? request.getSlotStartDate()
                        : request.getScheduledAt().toLocalDate())
                .slotEndDate(request.getSlotEndDate() != null
                        ? request.getSlotEndDate()
                        : request.getScheduledAt().toLocalDate())
                .slotStartHour(request.getSlotStartHour() != null ? request.getSlotStartHour() : 9)
                .status(Assessment.AssessmentStatus.SCHEDULED)
                .build();

        assessment = assessmentRepository.save(assessment);
        ensureDefaultProctoringPolicy(assessment);

        if (request.getQuestions() != null) {
            for (AssessmentQuestionRequest qReq : request.getQuestions()) {
                addQuestionToAssessment(assessment, qReq);
            }
        }

        return assessmentRepository.findById(assessment.getAssessmentId()).orElse(assessment);
    }

    public List<Assessment> getAllAssessments() {
        return assessmentRepository.findAllByOrderByScheduledAtDesc();
    }

    public List<Assessment> getAssessmentsByInstructor(String instructorEmail) {
        return assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(instructorEmail);
    }

    public Assessment getAssessmentById(Long assessmentId) {
        return assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
    }

    public List<Assessment> getAvailableAssessments() {
        return assessmentRepository.findByStatusOrderByScheduledAtAsc(Assessment.AssessmentStatus.SCHEDULED);
    }

    public Assessment getAssessmentByCourse(Integer courseId) {
        return assessmentRepository.findFirstByCourse_CourseIdOrderByCreatedAtDesc(courseId)
                .orElse(null);
    }

    @Transactional
    @PreAuthorize("hasAnyAuthority('COURSE_CREATE','COURSE_EDIT')")
    public Assessment ensureAssessmentForCourse(Integer courseId, String instructorEmail) {
        // Return existing assessment if one exists for this course
        Assessment existing = getAssessmentByCourse(courseId);
        if (existing != null)
            return existing;

        // Otherwise create a DRAFT assessment with sensible defaults
        User instructor = authorizationPolicyService.requireUser(instructorEmail);
        authorizationPolicyService.assertInstructorOrAdmin(instructor);
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));

        Assessment assessment = Assessment.builder()
                .title(course.getTitle() + " Assessment")
                .description("Assessment for " + course.getTitle())
                .course(course)
                .instructor(instructor)
                .scheduledAt(java.time.LocalDateTime.now().plusDays(7))
                .durationMinutes(60)
                .venue(VENUE_ONLINE)
                .totalSlots(30)
                .slotStartDate(java.time.LocalDate.now().plusDays(7))
                .slotEndDate(java.time.LocalDate.now().plusDays(7))
                .slotStartHour(9)
                .status(Assessment.AssessmentStatus.DRAFT)
                .build();

        assessment = assessmentRepository.save(assessment);
        ensureDefaultProctoringPolicy(assessment);
        return assessment;
    }

    @Transactional
    @PreAuthorize("hasAuthority('COURSE_DELETE')")
    public void deleteAssessment(Long assessmentId, String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = getAssessmentById(assessmentId);
        assessmentRepository.delete(assessment);
    }

    @Transactional
    @PreAuthorize("hasAuthority('COURSE_EDIT')")
    public Assessment updateAssessmentSettings(Long assessmentId, CreateAssessmentRequest request,
            String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = getAssessmentById(assessmentId);

        if (request.getTitle() != null)
            assessment.setTitle(request.getTitle());
        if (request.getDescription() != null)
            assessment.setDescription(request.getDescription());
        if (request.getScheduledAt() != null)
            assessment.setScheduledAt(request.getScheduledAt());
        if (request.getDurationMinutes() != null)
            assessment.setDurationMinutes(request.getDurationMinutes());
        assessment.setVenue(VENUE_ONLINE);
        if (request.getTotalSlots() != null)
            assessment.setTotalSlots(request.getTotalSlots());
        if (request.getSlotStartDate() != null)
            assessment.setSlotStartDate(request.getSlotStartDate());
        if (request.getSlotEndDate() != null)
            assessment.setSlotEndDate(request.getSlotEndDate());
        if (request.getSlotStartHour() != null)
            assessment.setSlotStartHour(request.getSlotStartHour());

        if (assessment.getSlotStartDate() == null && assessment.getScheduledAt() != null) {
            assessment.setSlotStartDate(assessment.getScheduledAt().toLocalDate());
        }
        if (assessment.getSlotEndDate() == null && assessment.getScheduledAt() != null) {
            assessment.setSlotEndDate(assessment.getScheduledAt().toLocalDate());
        }
        if (assessment.getSlotStartHour() == null) {
            assessment.setSlotStartHour(9);
        }

        if (assessment.getSlotEndDate() != null && assessment.getSlotStartDate() != null
                && assessment.getSlotEndDate().isBefore(assessment.getSlotStartDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Slot end date cannot be before slot start date");
        }

        // If all scheduling fields are set, promote from DRAFT to SCHEDULED
        if (assessment.getStatus() == Assessment.AssessmentStatus.DRAFT
                && assessment.getScheduledAt() != null
                && assessment.getDurationMinutes() != null
                && assessment.getTotalSlots() != null) {
            assessment.setStatus(Assessment.AssessmentStatus.SCHEDULED);
        }

        return assessmentRepository.save(assessment);
    }

    // ─── Question Management ──────────────────────────────────────

    @Transactional
    public AssessmentQuestion addQuestionToAssessment(Assessment assessment, AssessmentQuestionRequest qReq) {
        AssessmentQuestion question = AssessmentQuestion.builder()
                .title(qReq.getTitle())
                .description(qReq.getDescription())
                .difficulty(AssessmentQuestion.Difficulty.valueOf(qReq.getDifficulty().toUpperCase()))
                .inputFormat(qReq.getInputFormat())
                .outputFormat(qReq.getOutputFormat())
                .constraints(qReq.getConstraints())
                .sampleInput(qReq.getSampleInput())
                .sampleOutput(qReq.getSampleOutput())
                .starterCode(qReq.getStarterCode())
                .assessment(assessment)
                .build();

        question = questionRepository.save(question);

        if (qReq.getTestCases() != null) {
            int order = 1;
            for (TestCaseRequest tcReq : qReq.getTestCases()) {
                AssessmentTestCase tc = AssessmentTestCase.builder()
                        .input(tcReq.getInput())
                        .expectedOutput(tcReq.getExpectedOutput())
                        .isHidden(Boolean.TRUE.equals(tcReq.getIsHidden()))
                        .testCaseOrder(order++)
                        .question(question)
                        .build();
                testCaseRepository.save(tc);
            }
        }

        return question;
    }

    @Transactional
    public AssessmentQuestion addQuestion(Long assessmentId, AssessmentQuestionRequest qReq, String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = getAssessmentById(assessmentId);
        return addQuestionToAssessment(assessment, qReq);
    }

    public List<AssessmentQuestion> getQuestions(Long assessmentId) {
        return questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(assessmentId);
    }

    @Transactional
    public void deleteQuestion(Long questionId, String instructorEmail) {
        AssessmentQuestion question = questionRepository.findById(questionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
        authorizationPolicyService.assertAssessmentOwner(question.getAssessment().getAssessmentId(), instructorEmail);
        questionRepository.deleteById(questionId);
    }

    @Transactional
    public AssessmentQuestion updateQuestion(Long questionId, AssessmentQuestionRequest request, String instructorEmail) {
        AssessmentQuestion question = questionRepository.findById(questionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
        authorizationPolicyService.assertAssessmentOwner(question.getAssessment().getAssessmentId(), instructorEmail);

        if (request.getTitle() != null)
            question.setTitle(request.getTitle());
        if (request.getDescription() != null)
            question.setDescription(request.getDescription());
        if (request.getDifficulty() != null) {
            question.setDifficulty(AssessmentQuestion.Difficulty.valueOf(request.getDifficulty().toUpperCase()));
        }
        question.setInputFormat(request.getInputFormat());
        question.setOutputFormat(request.getOutputFormat());
        question.setConstraints(request.getConstraints());
        question.setSampleInput(request.getSampleInput());
        question.setSampleOutput(request.getSampleOutput());
        question.setStarterCode(request.getStarterCode());

        AssessmentQuestion saved = questionRepository.save(question);

        if (request.getTestCases() != null) {
            List<AssessmentTestCase> existingCases = testCaseRepository
                    .findByQuestion_QuestionIdOrderByTestCaseOrderAsc(questionId);
            if (!existingCases.isEmpty()) {
                testCaseRepository.deleteAll(existingCases);
            }

            int order = 1;
            for (TestCaseRequest tcReq : request.getTestCases()) {
                if (tcReq.getInput() == null || tcReq.getExpectedOutput() == null
                        || tcReq.getInput().isBlank() || tcReq.getExpectedOutput().isBlank()) {
                    continue;
                }

                AssessmentTestCase tc = AssessmentTestCase.builder()
                        .input(tcReq.getInput())
                        .expectedOutput(tcReq.getExpectedOutput())
                        .isHidden(Boolean.TRUE.equals(tcReq.getIsHidden()))
                        .testCaseOrder(order++)
                        .question(saved)
                        .build();
                testCaseRepository.save(tc);
            }
        }

        return questionRepository.findById(questionId).orElse(saved);
    }

    // ─── Student Question Assignment (1 Easy + 1 Medium) ─────────

    public List<AssessmentQuestion> getStudentQuestions(Long assessmentId, Integer userId) {
        List<AssessmentQuestion> easyQuestions = questionRepository
                .findByAssessment_AssessmentIdAndDifficulty(assessmentId, AssessmentQuestion.Difficulty.EASY);
        List<AssessmentQuestion> mediumQuestions = questionRepository
                .findByAssessment_AssessmentIdAndDifficulty(assessmentId, AssessmentQuestion.Difficulty.MEDIUM);

        Assessment assessment = getAssessmentById(assessmentId);
        ProctoringPolicy policy = ensureDefaultProctoringPolicy(assessment);
        boolean questionRandomizationEnabled = policy == null
                || Boolean.TRUE.equals(policy.getQuestionRandomizationEnabled());

        List<AssessmentQuestion> assigned = new ArrayList<>();

        if (questionRandomizationEnabled) {
            // Use userId as seed for deterministic but varied assignment.
            long seed = ((long) userId.hashCode()) + assessmentId.hashCode();
            Random random = new Random(seed);
            if (!easyQuestions.isEmpty()) {
                assigned.add(easyQuestions.get(random.nextInt(easyQuestions.size())));
            }
            if (!mediumQuestions.isEmpty()) {
                assigned.add(mediumQuestions.get(random.nextInt(mediumQuestions.size())));
            }
        } else {
            easyQuestions.stream()
                    .min(Comparator.comparing(AssessmentQuestion::getQuestionId))
                    .ifPresent(assigned::add);
            mediumQuestions.stream()
                    .min(Comparator.comparing(AssessmentQuestion::getQuestionId))
                    .ifPresent(assigned::add);
        }

        return assigned.stream()
            .map(this::toStudentSafeQuestion)
            .toList();
    }

    private AssessmentQuestion toStudentSafeQuestion(AssessmentQuestion question) {
        List<AssessmentTestCase> visibleCases = testCaseRepository
                .findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(question.getQuestionId(), false)
                .stream()
                .map(tc -> AssessmentTestCase.builder()
                        .testCaseId(tc.getTestCaseId())
                        .input(tc.getInput())
                        .expectedOutput(tc.getExpectedOutput())
                        .isHidden(false)
                        .testCaseOrder(tc.getTestCaseOrder())
                        .build())
                .toList();

        AssessmentQuestion safeQuestion = new AssessmentQuestion();
        safeQuestion.setQuestionId(question.getQuestionId());
        safeQuestion.setTitle(question.getTitle());
        safeQuestion.setDescription(question.getDescription());
        safeQuestion.setDifficulty(question.getDifficulty());
        safeQuestion.setInputFormat(question.getInputFormat());
        safeQuestion.setOutputFormat(question.getOutputFormat());
        safeQuestion.setConstraints(question.getConstraints());
        safeQuestion.setSampleInput(question.getSampleInput());
        safeQuestion.setSampleOutput(question.getSampleOutput());
        safeQuestion.setStarterCode(question.getStarterCode());
        safeQuestion.setTestCases(visibleCases);
        return safeQuestion;
    }

    // ─── Assessment Unlock / Prerequisite Check ───────────────────

    public Map<String, Object> checkAssessmentUnlock(Long assessmentId, Integer userId) {
        Assessment assessment = getAssessmentById(assessmentId);

        if (assessment.getStatus() != Assessment.AssessmentStatus.SCHEDULED) {
            return Map.of("unlocked", false, "reason", "Assessment is not currently scheduled");
        }

        Course course = assessment.getCourse();
        if (course == null) {
            return Map.of("unlocked", false, "reason", "Assessment is not linked to a course");
        }

        boolean enrolled = courseEnrollmentRepository
                .existsByCourse_CourseIdAndStudent_UserId(course.getCourseId(), userId);
        if (!enrolled) {
            return Map.of("unlocked", false, "reason", "You must enroll in the course first");
        }

        List<com.miniprojects.learnandassessportal.model.Module> modules =
                moduleRepository.findByCourse_CourseIdOrderByModuleOrderAsc(course.getCourseId());
        if (!modules.isEmpty()) {
            for (var module : modules) {
                List<Quiz> quizzes = quizRepository.findByModule_ModuleId(module.getModuleId());
                if (!quizzes.isEmpty()) {
                    boolean passed = quizAttemptRepository
                            .existsByStudent_UserIdAndQuiz_Module_ModuleIdAndPercentageGreaterThanEqual(
                                    userId, module.getModuleId(), 50.0);
                    if (!passed) {
                        return Map.of("unlocked", false, "reason",
                                "You must pass the quiz for module: " + module.getTitle());
                    }
                }
            }
        }

        return Map.of("unlocked", true, "reason", "All prerequisites met");
    }

    // ─── Slot Booking ─────────────────────────────────────────────

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.SERIALIZABLE)
    public AssessmentSlot bookSlot(Long assessmentId, Integer userId, AssessmentSlotRequest request) {
        Assessment assessment = getAssessmentById(assessmentId);

        if (request == null || request.getSlotDate() == null || request.getSlotIndex() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "slotDate and slotIndex are required");
        }

        int capacity = assessment.getTotalSlots() != null ? assessment.getTotalSlots() : Integer.MAX_VALUE;
        if (slotRepository.countByAssessment_AssessmentId(assessmentId) >= capacity) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "All slots are full");
        }

        Map<String, Object> unlockStatus = checkAssessmentUnlock(assessmentId, userId);
        if (!Boolean.TRUE.equals(unlockStatus.get("unlocked"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Assessment is locked. " + unlockStatus.get("reason"));
        }

        Optional<AssessmentResult> latestResult = resultRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId);
        if (latestResult.isPresent() && latestResult.get().getPercentage() != null
                && latestResult.get().getPercentage() >= 100.0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Assessment already passed with 100%. Reattempt is not allowed.");
        }

        List<AssessmentSlot.SlotStatus> activeStatuses = List.of(
                AssessmentSlot.SlotStatus.BOOKED,
                AssessmentSlot.SlotStatus.CONFIRMED,
                AssessmentSlot.SlotStatus.IN_PROGRESS);
        if (slotRepository.existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
                assessmentId, userId, activeStatuses)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You already have an active booking for this assessment");
        }

        validateSlotSelection(assessment, request.getSlotDate(), request.getSlotIndex());

        User student = userRepository.findById(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));

        AssessmentSlot slot = AssessmentSlot.builder()
                .assessment(assessment)
                .student(student)
                .status(AssessmentSlot.SlotStatus.BOOKED)
                .slotDate(request.getSlotDate())
                .slotIndex(request.getSlotIndex())
                .slotTime(resolveSlotTime(assessment, request.getSlotIndex()))
                .build();

        slot = slotRepository.save(slot);

        assessment.setBookedSlots((int) slotRepository.countByAssessment_AssessmentId(assessmentId));
        assessmentRepository.save(assessment);

        return slot;
    }

    public List<AssessmentSlot> getStudentSlots(Integer userId) {
        return slotRepository.findByStudent_UserIdOrderByBookedAtDesc(userId);
    }

    public List<AssessmentSlot> getAssessmentSlots(Long assessmentId) {
        List<AssessmentSlot> slots = slotRepository.findByAssessment_AssessmentIdOrderByBookedAtDesc(assessmentId);
        slots.forEach(slot -> slot.setAttemptCount(
                resultRepository.countByAssessment_AssessmentIdAndStudent_UserId(
                        assessmentId, slot.getStudent().getUserId())));
        return slots;
    }

    public List<AssessmentSlot> getAssessmentSlots(Long assessmentId, String search, String status,
            LocalDate slotDate) {
        List<AssessmentSlot> slots = slotRepository.findByAssessment_AssessmentIdOrderByBookedAtDesc(assessmentId);

        slots.forEach(slot -> slot.setAttemptCount(
                resultRepository.countByAssessment_AssessmentIdAndStudent_UserId(
                        assessmentId, slot.getStudent().getUserId())));

        return slots.stream()
                .filter(slot -> {
                    if (search == null || search.isBlank())
                        return true;
                    String q = search.toLowerCase();
                    String name = slot.getStudent() != null && slot.getStudent().getFullName() != null
                            ? slot.getStudent().getFullName().toLowerCase()
                            : "";
                    String email = slot.getStudent() != null && slot.getStudent().getEmail() != null
                            ? slot.getStudent().getEmail().toLowerCase()
                            : "";
                    return name.contains(q) || email.contains(q);
                })
                .filter(slot -> {
                    if (status == null || status.isBlank())
                        return true;
                    return slot.getStatus().name().equalsIgnoreCase(status);
                })
                .filter(slot -> slotDate == null || slotDate.equals(slot.getSlotDate()))
                .toList();
    }

    public List<Map<String, Object>> getSlotSchedule(Long assessmentId) {
        Assessment assessment = getAssessmentById(assessmentId);
        List<Map<String, Object>> days = new ArrayList<>();

        LocalDate startDate = assessment.getSlotStartDate() != null
                ? assessment.getSlotStartDate()
                : assessment.getScheduledAt().toLocalDate();
        LocalDate endDate = assessment.getSlotEndDate() != null
                ? assessment.getSlotEndDate()
                : startDate;

        LocalDate today = LocalDate.now();

        LocalDate effectiveStart = startDate.isBefore(today) ? today : startDate;
        if (effectiveStart.isAfter(endDate)) {
            return days;
        }

        LocalDate dateCursor = effectiveStart;
        while (!dateCursor.isAfter(endDate)) {
            List<Map<String, Object>> slots = new ArrayList<>();
            for (int idx = 1; idx <= 12; idx++) {
                LocalTime slotTime = resolveSlotTime(assessment, idx);
                boolean isBooked = slotRepository.existsByAssessment_AssessmentIdAndSlotDateAndSlotIndex(
                        assessmentId, dateCursor, idx);

                boolean slotIsPast = dateCursor.equals(today) && slotTime.plusHours(1).isBefore(LocalTime.now());
                boolean available = !isBooked && !slotIsPast;

                Map<String, Object> slot = new LinkedHashMap<>();
                slot.put("slotIndex", idx);
                slot.put("slotTime", slotTime.toString());
                slot.put("label", slotTime + " - " + slotTime.plusHours(1));
                slot.put("booked", isBooked);
                slot.put("available", available);
                slots.add(slot);
            }

            Map<String, Object> day = new LinkedHashMap<>();
            day.put("date", dateCursor.toString());
            day.put("slots", slots);
            days.add(day);
            dateCursor = dateCursor.plusDays(1);
        }
        return days;
    }

    @Transactional
    public AssessmentSlot createSlotBookingByInstructor(Long assessmentId, AssessmentSlotRequest request, String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        if (request == null || request.getSlotDate() == null || request.getSlotIndex() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "slotDate and slotIndex are required");
        }

        Integer userId = request.getUserId();
        if (userId == null && request.getStudentEmail() != null && !request.getStudentEmail().isBlank()) {
                userId = userRepository.findByEmail(request.getStudentEmail())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND))
                    .getUserId();
        }

        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "userId or studentEmail is required");
        }

        return bookSlot(assessmentId, userId, request);
    }

    @Transactional
    public AssessmentSlot updateAssessmentSlot(Long slotId, AssessmentSlotRequest request, String instructorEmail) {
        AssessmentSlot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Slot booking not found"));
        authorizationPolicyService.assertAssessmentOwner(slot.getAssessment().getAssessmentId(), instructorEmail);

        Assessment assessment = slot.getAssessment();

        if (request.getSlotDate() != null || request.getSlotIndex() != null) {
            LocalDate targetDate = request.getSlotDate() != null ? request.getSlotDate() : slot.getSlotDate();
            Integer targetIndex = request.getSlotIndex() != null ? request.getSlotIndex() : slot.getSlotIndex();

            validateSlotSelection(assessment, targetDate, targetIndex);

            boolean occupied = slotRepository.existsByAssessment_AssessmentIdAndSlotDateAndSlotIndex(
                    assessment.getAssessmentId(), targetDate, targetIndex);
            boolean sameSlot = targetDate.equals(slot.getSlotDate()) && targetIndex.equals(slot.getSlotIndex());
            if (occupied && !sameSlot) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Selected slot is already booked");
            }

            slot.setSlotDate(targetDate);
            slot.setSlotIndex(targetIndex);
            slot.setSlotTime(resolveSlotTime(assessment, targetIndex));
        }

        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            slot.setStatus(AssessmentSlot.SlotStatus.valueOf(request.getStatus().toUpperCase()));
        }

        return slotRepository.save(slot);
    }

    @Transactional
    public void deleteAssessmentSlot(Long slotId, String instructorEmail) {
        AssessmentSlot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Slot booking not found"));
        authorizationPolicyService.assertAssessmentOwner(slot.getAssessment().getAssessmentId(), instructorEmail);

        Long assessmentId = slot.getAssessment().getAssessmentId();
        slotRepository.delete(slot);

        Assessment assessment = getAssessmentById(assessmentId);
        int currentBookings = slotRepository.findByAssessment_AssessmentIdOrderByBookedAtDesc(assessmentId).size();
        assessment.setBookedSlots(currentBookings);
        assessmentRepository.save(assessment);
    }

    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void cleanupExpiredSlotBookings() {
        LocalDateTime cutoff = LocalDateTime.now().minusHours(48);
        List<AssessmentSlot> expired = slotRepository.findByBookedAtBefore(cutoff);
        if (expired.isEmpty())
            return;

        Set<Long> assessmentIds = expired.stream()
                .map(slot -> slot.getAssessment().getAssessmentId())
                .collect(Collectors.toSet());

        slotRepository.deleteAll(expired);

        for (Long assessmentId : assessmentIds) {
            Assessment assessment = getAssessmentById(assessmentId);
            int currentBookings = slotRepository.findByAssessment_AssessmentIdOrderByBookedAtDesc(assessmentId).size();
            assessment.setBookedSlots(currentBookings);
            assessmentRepository.save(assessment);
        }
    }

    // ─── Code Run (visible test cases only) ──────────────────────

    public AssessmentCodeRunResponse runCode(AssessmentCodeSubmitRequest request) {
        AssessmentQuestion question = questionRepository.findById(request.getQuestionId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));

        List<AssessmentTestCase> visibleTests = testCaseRepository
                .findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(question.getQuestionId(), false);

        return executeAgainstTestCases(request.getSourceCode(), request.getLanguage(), visibleTests, false);
    }

    // ─── Code Submit (all test cases) ────────────────────────────

    @Transactional
    public AssessmentCodeRunResponse submitCode(AssessmentCodeSubmitRequest request) {
        Assessment assessment = getAssessmentById(request.getAssessmentId());
        AssessmentQuestion question = questionRepository.findById(request.getQuestionId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
        User student = userRepository.findById(request.getUserId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));

        if (!courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(
                assessment.getCourse().getCourseId(), student.getUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not enrolled in this course");
        }

        enforceSlotTimeOrProctoring(assessment, student.getUserId());

        ProctoringPolicy policy = ensureDefaultProctoringPolicy(assessment);
        boolean hiddenTestCasesEnabled = policy == null || Boolean.TRUE.equals(policy.getHiddenTestCasesEnabled());

        List<AssessmentTestCase> evaluationTests = hiddenTestCasesEnabled
                ? testCaseRepository.findByQuestion_QuestionIdOrderByTestCaseOrderAsc(question.getQuestionId())
                : testCaseRepository
                        .findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(question.getQuestionId(), false);

        // Save or update submission
        AssessmentSubmission submission = submissionRepository
                .findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserId(
                        assessment.getAssessmentId(), question.getQuestionId(), student.getUserId())
                .orElse(AssessmentSubmission.builder()
                        .assessment(assessment)
                        .question(question)
                        .student(student)
                        .build());

        // Step 1: Persist submitted code before compilation/execution
        submission.setSourceCode(request.getSourceCode());
        submission.setLanguage(request.getLanguage());
        submission.setStatus(AssessmentSubmission.SubmissionStatus.RUNNING);
        submission.setOutput(null);
        submission.setError(null);
        submission = submissionRepository.save(submission);

        try {
            // Step 2: Compile and execute against all test cases (visible + hidden)
            AssessmentCodeRunResponse result = executeAgainstTestCases(
                    request.getSourceCode(), request.getLanguage(), evaluationTests, hiddenTestCasesEnabled);

            int visiblePassed = 0;
            int hiddenPassed = 0;
            for (AssessmentCodeRunResponse.TestCaseResult tcr : result.getTestResults()) {
                if (tcr.getPassed()) {
                    if (tcr.getIsHidden())
                        hiddenPassed++;
                    else
                        visiblePassed++;
                }
            }

            // Step 3: Update saved submission with evaluation outcome
            submission.setVisibleTestsPassed(visiblePassed);
            submission.setHiddenTestsPassed(hiddenPassed);
            submission.setTotalTestCases(evaluationTests.size());
            submission.setTotalPassed(visiblePassed + hiddenPassed);
            submission.setScore(evaluationTests.isEmpty() ? 0.0
                    : (double) (visiblePassed + hiddenPassed) / evaluationTests.size() * 100);
            submission.setStatus(determineStatus(submission));
            submission.setOutput(result.getOutput());
            submission.setError(result.getError());

            submissionRepository.save(submission);
            return result;
        } catch (Exception ex) {
            submission.setStatus(AssessmentSubmission.SubmissionStatus.ERROR);
            submission.setError(ex.getMessage());
            submissionRepository.save(submission);
            throw ex;
        }
    }

    // ─── Finish Assessment ───────────────────────────────────────

    @Transactional
    public AssessmentResultResponse finishAssessment(Long assessmentId, Integer userId) {
        Assessment assessment = getAssessmentById(assessmentId);
        User student = userRepository.findById(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));

        enforceSlotTimeOrProctoring(assessment, userId);

        // Idempotency: if a result already exists for an active/completed slot, return it
        // (prevents duplicate results from repeated finish calls within the same slot)
        boolean alreadyFinished = slotRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByBookedAtDesc(assessmentId, userId)
                .filter(slot -> slot.getStatus() == AssessmentSlot.SlotStatus.COMPLETED)
                .isPresent();
        if (alreadyFinished) {
            AssessmentResult existingResult = resultRepository
                    .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId)
                    .orElse(null);
            if (existingResult != null) {
                return buildResultResponse(existingResult, assessment);
            }
        }

        // Load all submissions and take only the latest per question (deduped)
        List<AssessmentSubmission> submissions = submissionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(assessmentId, userId);

        Map<Long, AssessmentSubmission> latestPerQuestion = new LinkedHashMap<>();
        for (AssessmentSubmission sub : submissions) {
            latestPerQuestion.putIfAbsent(sub.getQuestion().getQuestionId(), sub);
        }

        double totalScore = 0;
        double maxScore = latestPerQuestion.size() * 100.0;
        List<AssessmentResultResponse.QuestionSubmissionDetail> details = new ArrayList<>();

        for (AssessmentSubmission sub : latestPerQuestion.values()) {
            totalScore += sub.getScore();
            details.add(AssessmentResultResponse.QuestionSubmissionDetail.builder()
                    .questionId(sub.getQuestion().getQuestionId())
                    .questionTitle(sub.getQuestion().getTitle())
                    .difficulty(sub.getQuestion().getDifficulty().name())
                    .sourceCode(sub.getSourceCode())
                    .language(sub.getLanguage())
                    .totalTestCases(sub.getTotalTestCases())
                    .totalPassed(sub.getTotalPassed())
                    .score(sub.getScore())
                    .status(sub.getStatus().name())
                    .build());
        }

        double percentage = maxScore > 0 ? (totalScore / maxScore) * 100 : 0;
        boolean codeReviewEligible = percentage >= 90;

        // Mark slot as completed
        slotRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByBookedAtDesc(assessmentId, userId)
                .ifPresent(slot -> {
                    slot.setStatus(AssessmentSlot.SlotStatus.COMPLETED);
                    slotRepository.save(slot);
                });

        long existingAttempts = resultRepository
                .countByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId);

        AssessmentResult result = AssessmentResult.builder()
                .assessment(assessment)
                .student(student)
                .attemptNumber((int) existingAttempts + 1)
                .build();

        result.setTotalScore(totalScore);
        result.setMaxScore(maxScore);
        result.setPercentage(percentage);
        result.setCodeReviewEligible(codeReviewEligible);
        resultRepository.save(result);

        return AssessmentResultResponse.builder()
                .resultId(result.getResultId())
                .assessmentId(assessmentId)
                .assessmentTitle(assessment.getTitle())
                .totalScore(totalScore)
                .maxScore(maxScore)
                .percentage(percentage)
                .codeReviewEligible(codeReviewEligible)
                .reviewStatus(result.getReviewStatus().name())
                .instructorFeedback(result.getInstructorFeedback())
                .completedAt(result.getCompletedAt())
                .questionDetails(details)
                .build();
    }

    private AssessmentResultResponse buildResultResponse(AssessmentResult result, Assessment assessment) {
        return AssessmentResultResponse.builder()
                .resultId(result.getResultId())
                .assessmentId(assessment.getAssessmentId())
                .assessmentTitle(assessment.getTitle())
                .totalScore(result.getTotalScore())
                .maxScore(result.getMaxScore())
                .percentage(result.getPercentage())
                .codeReviewEligible(result.getCodeReviewEligible())
                .reviewStatus(result.getReviewStatus().name())
                .instructorFeedback(result.getInstructorFeedback())
                .completedAt(result.getCompletedAt())
                .questionDetails(List.of())
                .build();
    }

    // ─── Results ─────────────────────────────────────────────────

    public AssessmentResultResponse getResult(Long assessmentId, Integer userId) {
        AssessmentResult result = resultRepository
            .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));

        List<AssessmentSubmission> submissions = submissionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(assessmentId, userId);

        List<AssessmentResultResponse.QuestionSubmissionDetail> details = submissions.stream()
                .map(sub -> AssessmentResultResponse.QuestionSubmissionDetail.builder()
                        .questionId(sub.getQuestion().getQuestionId())
                        .questionTitle(sub.getQuestion().getTitle())
                        .difficulty(sub.getQuestion().getDifficulty().name())
                        .sourceCode(sub.getSourceCode())
                        .language(sub.getLanguage())
                        .totalTestCases(sub.getTotalTestCases())
                        .totalPassed(sub.getTotalPassed())
                        .score(sub.getScore())
                        .status(sub.getStatus().name())
                        .build())
            .toList();

        return AssessmentResultResponse.builder()
                .resultId(result.getResultId())
                .assessmentId(assessmentId)
                .assessmentTitle(result.getAssessment().getTitle())
                .totalScore(result.getTotalScore())
                .maxScore(result.getMaxScore())
                .percentage(result.getPercentage())
                .codeReviewEligible(result.getCodeReviewEligible())
                .reviewStatus(result.getReviewStatus().name())
                .instructorFeedback(result.getInstructorFeedback())
                .completedAt(result.getCompletedAt())
                .questionDetails(details)
                .build();
    }

    public List<AssessmentResult> getStudentResults(Integer userId) {
        return resultRepository.findByStudent_UserIdOrderByCompletedAtDesc(userId);
    }

    @PreAuthorize("hasAuthority('ASSESSMENT_REVIEW')")
    public List<AssessmentResult> getAssessmentResults(Long assessmentId, String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        return resultRepository.findByAssessment_AssessmentIdOrderByPercentageDesc(assessmentId);
    }

    // ─── Code Review ─────────────────────────────────────────────

    @Transactional
    public AssessmentResult submitCodeReviewRequest(Long resultId, String studentComment) {
        AssessmentResult result = resultRepository.findById(resultId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));

        if (!result.getCodeReviewEligible()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Score must be >= 90% for code review");
        }

        result.setStudentComment(studentComment);
        result.setReviewStatus(AssessmentResult.ReviewStatus.REVIEW_REQUESTED);
        return resultRepository.save(result);
    }

    @Transactional
    @PreAuthorize("hasAuthority('ASSESSMENT_REVIEW')")
    public AssessmentResult submitInstructorFeedback(Long resultId, String feedback) {
        AssessmentResult result = resultRepository.findById(resultId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));

        result.setInstructorFeedback(feedback);
        result.setReviewStatus(AssessmentResult.ReviewStatus.REVIEWED);
        return resultRepository.save(result);
    }

    @PreAuthorize("hasAuthority('ASSESSMENT_REVIEW')")
    public List<AssessmentResult> getReviewableSubmissions(String instructorEmail) {
        return resultRepository.findByAssessment_Instructor_EmailOrderByCompletedAtDesc(instructorEmail)
                .stream()
                .filter(r -> r.getCodeReviewEligible() &&
                        r.getReviewStatus() != AssessmentResult.ReviewStatus.PENDING)
                .toList();
    }

    // ─── Proctoring Policy ──────────────────────────────────────

    @Transactional
    public ProctoringPolicy getOrCreateProctoringPolicy(Long assessmentId) {
        Assessment assessment = getAssessmentById(assessmentId);
        return ensureDefaultProctoringPolicy(assessment);
    }

    @Transactional
    @PreAuthorize("hasAuthority('COURSE_EDIT')")
    public ProctoringPolicy updateProctoringPolicy(
            Long assessmentId,
            ProctoringPolicyRequest request,
            String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = getAssessmentById(assessmentId);
        assertPolicyEditable(assessmentId);

        ProctoringPolicy policy = ensureDefaultProctoringPolicy(assessment);
        String beforeSnapshot = buildPolicySnapshotJson(policy);

        if (request.getAiProctoring() != null)
            policy.setAiProctoring(request.getAiProctoring());
        if (request.getTabSwitchDetectionEnabled() != null) {
            policy.setTabSwitchDetectionEnabled(request.getTabSwitchDetectionEnabled());
        }
        if (request.getMultiTabDetectionEnabled() != null) {
            policy.setMultiTabDetectionEnabled(request.getMultiTabDetectionEnabled());
        }
        if (request.getTabSwitchLimit() != null) {
            policy.setTabSwitchLimit(Math.max(1, request.getTabSwitchLimit()));
        }
        if (request.getCopyPasteAllowed() != null)
            policy.setCopyPasteAllowed(request.getCopyPasteAllowed());
        if (request.getPasteInAnswersAllowed() != null) {
            policy.setPasteInAnswersAllowed(request.getPasteInAnswersAllowed());
        }
        if (request.getFullscreenRequired() != null)
            policy.setFullscreenRequired(request.getFullscreenRequired());
        if (request.getClipboardMonitoring() != null)
            policy.setClipboardMonitoring(request.getClipboardMonitoring());
        if (request.getRightClickDisabled() != null)
            policy.setRightClickDisabled(request.getRightClickDisabled());
        if (request.getKeyboardBlockingEnabled() != null) {
            policy.setKeyboardBlockingEnabled(request.getKeyboardBlockingEnabled());
        }
        if (request.getTextSelectionDisabled() != null) {
            policy.setTextSelectionDisabled(request.getTextSelectionDisabled());
        }
        if (request.getWebcamMonitoring() != null)
            policy.setWebcamMonitoring(request.getWebcamMonitoring());
        if (request.getScreenMonitoring() != null)
            policy.setScreenMonitoring(request.getScreenMonitoring());
        if (request.getFaceDetectionEnabled() != null)
            policy.setFaceDetectionEnabled(request.getFaceDetectionEnabled());
        if (request.getMultipleFaceDetection() != null) {
            policy.setMultipleFaceDetection(request.getMultipleFaceDetection());
        }
        if (request.getAudioMonitoring() != null)
            policy.setAudioMonitoring(request.getAudioMonitoring());
        if (request.getWarningThreshold() != null) {
            policy.setWarningThreshold(Math.max(1, request.getWarningThreshold()));
        }
        if (request.getAutoTerminate() != null)
            policy.setAutoTerminate(request.getAutoTerminate());
        if (request.getMaxViolationLimit() != null) {
            policy.setMaxViolationLimit(Math.max(1, request.getMaxViolationLimit()));
        }
        if (request.getHeartbeatTimeoutSeconds() != null) {
            policy.setHeartbeatTimeoutSeconds(Math.max(5, request.getHeartbeatTimeoutSeconds()));
        }
        if (request.getDisconnectAutoSubmit() != null) {
            policy.setDisconnectAutoSubmit(request.getDisconnectAutoSubmit());
        }
        if (request.getSingleDeviceLogin() != null) {
            policy.setSingleDeviceLogin(request.getSingleDeviceLogin());
        }
        if (request.getQuestionRandomizationEnabled() != null) {
            policy.setQuestionRandomizationEnabled(request.getQuestionRandomizationEnabled());
        }
        if (request.getOneQuestionAtATimeMode() != null) {
            policy.setOneQuestionAtATimeMode(request.getOneQuestionAtATimeMode());
        }
        if (request.getNoBackNavigationEnabled() != null) {
            policy.setNoBackNavigationEnabled(request.getNoBackNavigationEnabled());
        }
        if (request.getHiddenTestCasesEnabled() != null) {
            policy.setHiddenTestCasesEnabled(request.getHiddenTestCasesEnabled());
        }

        // V007 fields
        if (request.getMicrophoneRequired() != null) policy.setMicrophoneRequired(request.getMicrophoneRequired());
        if (request.getFaceVisibilityCheck() != null) policy.setFaceVisibilityCheck(request.getFaceVisibilityCheck());
        if (request.getIdentityVerification() != null) policy.setIdentityVerification(request.getIdentityVerification());
        if (request.getProfilePhotoMatching() != null) policy.setProfilePhotoMatching(request.getProfilePhotoMatching());
        if (request.getPersonDetection() != null) policy.setPersonDetection(request.getPersonDetection());
        if (request.getMobilePhoneDetection() != null) policy.setMobilePhoneDetection(request.getMobilePhoneDetection());
        if (request.getProhibitedObjectDetection() != null) policy.setProhibitedObjectDetection(request.getProhibitedObjectDetection());
        if (request.getLookingAwayDetection() != null) policy.setLookingAwayDetection(request.getLookingAwayDetection());
        if (request.getBrowserFocusDetection() != null) policy.setBrowserFocusDetection(request.getBrowserFocusDetection());
        if (request.getScreenshotOnViolation() != null) policy.setScreenshotOnViolation(request.getScreenshotOnViolation());
        if (request.getRealTimeMonitoring() != null) policy.setRealTimeMonitoring(request.getRealTimeMonitoring());
        if (request.getLiveNotifications() != null) policy.setLiveNotifications(request.getLiveNotifications());
        if (request.getOptionalWebcamRequired() != null) policy.setOptionalWebcamRequired(request.getOptionalWebcamRequired());
        if (request.getOptionalScreenSharingRequired() != null) policy.setOptionalScreenSharingRequired(request.getOptionalScreenSharingRequired());
        if (request.getWebcamRequired() != null) policy.setWebcamRequired(request.getWebcamRequired());
        if (request.getScreenSharingRequired() != null) policy.setScreenSharingRequired(request.getScreenSharingRequired());
        if (request.getContinuousIdentityVerification() != null) policy.setContinuousIdentityVerification(request.getContinuousIdentityVerification());
        if (request.getCaptureEvidenceOnViolation() != null) policy.setCaptureEvidenceOnViolation(request.getCaptureEvidenceOnViolation());
        if (request.getAssessmentMonitoringEnabled() != null) policy.setAssessmentMonitoringEnabled(request.getAssessmentMonitoringEnabled());

        policy.setPolicyVersion((policy.getPolicyVersion() == null ? 0 : policy.getPolicyVersion()) + 1);
        ProctoringPolicy savedPolicy = proctoringPolicyRepository.save(policy);
        List<ProctoringSession> updatedSessions = syncPolicyToNonTerminalSessions(assessment, savedPolicy);
        publishPolicyUpdateEvents(assessment, savedPolicy, updatedSessions);
        auditLogService.logEvent(
                instructorEmail,
                assessment.getInstructor() == null ? null : assessment.getInstructor().getRole().name(),
                "PROCTORING_POLICY",
                String.valueOf(assessmentId),
                "POLICY_UPDATED",
                beforeSnapshot,
                buildPolicySnapshotJson(savedPolicy),
                null,
                null,
                "Policy change");
        return savedPolicy;
    }

    @Transactional
    @PreAuthorize("hasAuthority('COURSE_EDIT')")
    public ProctoringPolicy resetProctoringPolicy(Long assessmentId, String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = getAssessmentById(assessmentId);
        assertPolicyEditable(assessmentId);

        ProctoringPolicy policy = ensureDefaultProctoringPolicy(assessment);
        String beforeSnapshot = buildPolicySnapshotJson(policy);
        int nextVersion = (policy.getPolicyVersion() == null ? 0 : policy.getPolicyVersion()) + 1;

        policy.setAiProctoring(true);
        policy.setTabSwitchDetectionEnabled(true);
        policy.setMultiTabDetectionEnabled(true);
        policy.setTabSwitchLimit(2);
        policy.setCopyPasteAllowed(false);
        policy.setPasteInAnswersAllowed(false);
        policy.setFullscreenRequired(true);
        policy.setClipboardMonitoring(true);
        policy.setRightClickDisabled(true);
        policy.setKeyboardBlockingEnabled(true);
        policy.setTextSelectionDisabled(true);
        policy.setWebcamMonitoring(true);
        policy.setScreenMonitoring(true);
        policy.setFaceDetectionEnabled(true);
        policy.setMultipleFaceDetection(true);
        policy.setAudioMonitoring(true);
        policy.setWarningThreshold(3);
        policy.setAutoTerminate(true);
        policy.setMaxViolationLimit(5);
        policy.setHeartbeatTimeoutSeconds(30);
        policy.setDisconnectAutoSubmit(true);
        policy.setSingleDeviceLogin(true);
        policy.setQuestionRandomizationEnabled(true);
        policy.setOneQuestionAtATimeMode(false);
        policy.setNoBackNavigationEnabled(false);
        policy.setHiddenTestCasesEnabled(true);

        // V007 reset to defaults
        policy.setMicrophoneRequired(false);
        policy.setFaceVisibilityCheck(true);
        policy.setIdentityVerification(true);
        policy.setProfilePhotoMatching(true);
        policy.setPersonDetection(true);
        policy.setMobilePhoneDetection(true);
        policy.setProhibitedObjectDetection(true);
        policy.setLookingAwayDetection(true);
        policy.setBrowserFocusDetection(true);
        policy.setScreenshotOnViolation(true);
        policy.setRealTimeMonitoring(true);
        policy.setLiveNotifications(true);
        policy.setOptionalWebcamRequired(false);
        policy.setOptionalScreenSharingRequired(false);
        policy.setWebcamRequired(true);
        policy.setScreenSharingRequired(true);
        policy.setContinuousIdentityVerification(true);
        policy.setCaptureEvidenceOnViolation(true);
        policy.setAssessmentMonitoringEnabled(true);

        policy.setPolicyVersion(nextVersion);

        ProctoringPolicy savedPolicy = proctoringPolicyRepository.save(policy);
        List<ProctoringSession> updatedSessions = syncPolicyToNonTerminalSessions(assessment, savedPolicy);
        publishPolicyUpdateEvents(assessment, savedPolicy, updatedSessions);
        auditLogService.logEvent(
                instructorEmail,
                assessment.getInstructor() == null ? null : assessment.getInstructor().getRole().name(),
                "PROCTORING_POLICY",
                String.valueOf(assessmentId),
                "POLICY_RESET",
                beforeSnapshot,
                buildPolicySnapshotJson(savedPolicy),
                null,
                null,
                "Policy reset");
        return savedPolicy;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> previewProctoringPolicy(Long assessmentId) {
        ProctoringPolicy policy = getOrCreateProctoringPolicy(assessmentId);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put(KEY_ASSESSMENT_ID, assessmentId);
        summary.put(KEY_POLICY_VERSION, policy.getPolicyVersion());
        summary.put(KEY_AI_PROCTORING, policy.getAiProctoring());
        Map<String, Object> securityControls = new LinkedHashMap<>();
        securityControls.put(KEY_FULLSCREEN_REQUIRED, policy.getFullscreenRequired());
        securityControls.put(KEY_TAB_SWITCH_DETECTION, policy.getTabSwitchDetectionEnabled());
        securityControls.put(KEY_MULTI_TAB_DETECTION, policy.getMultiTabDetectionEnabled());
        securityControls.put(KEY_TAB_SWITCH_LIMIT, policy.getTabSwitchLimit());
        securityControls.put(KEY_COPY_PASTE_ALLOWED, policy.getCopyPasteAllowed());
        securityControls.put(KEY_PASTE_ALLOWED, policy.getPasteInAnswersAllowed());
        securityControls.put(KEY_CLIPBOARD_MONITORING, policy.getClipboardMonitoring());
        securityControls.put(KEY_RIGHT_CLICK_DISABLED, policy.getRightClickDisabled());
        securityControls.put(KEY_KEYBOARD_BLOCKING, policy.getKeyboardBlockingEnabled());
        securityControls.put(KEY_TEXT_SELECTION_DISABLED, policy.getTextSelectionDisabled());
        securityControls.put(KEY_SINGLE_DEVICE_LOGIN, policy.getSingleDeviceLogin());
        securityControls.put(KEY_HEARTBEAT_TIMEOUT, policy.getHeartbeatTimeoutSeconds());
        securityControls.put(KEY_DISCONNECT_AUTO_SUBMIT, policy.getDisconnectAutoSubmit());
        summary.put("securityControls", securityControls);
        summary.put("aiMonitoring", Map.of(
            KEY_FACE_DETECTION, policy.getFaceDetectionEnabled(),
            KEY_MULTIPLE_FACE_DETECTION, policy.getMultipleFaceDetection(),
            KEY_AUDIO_MONITORING, policy.getAudioMonitoring()));
        summary.put("violationRules", Map.of(
            KEY_WARNING_THRESHOLD, policy.getWarningThreshold(),
            KEY_AUTO_TERMINATE, policy.getAutoTerminate(),
            KEY_MAX_VIOLATION_LIMIT, policy.getMaxViolationLimit()));
        summary.put("assessmentFlow", Map.of(
            KEY_QUESTION_RANDOMIZATION, policy.getQuestionRandomizationEnabled(),
            KEY_ONE_QUESTION_MODE, policy.getOneQuestionAtATimeMode(),
            KEY_NO_BACK_NAVIGATION, policy.getNoBackNavigationEnabled(),
            KEY_HIDDEN_TEST_CASES, policy.getHiddenTestCasesEnabled()));
        Map<String, Object> aiConfig = new LinkedHashMap<>();
        aiConfig.put("microphoneRequired", policy.getMicrophoneRequired());
        aiConfig.put("faceVisibilityCheck", policy.getFaceVisibilityCheck());
        aiConfig.put("identityVerification", policy.getIdentityVerification());
        aiConfig.put("profilePhotoMatching", policy.getProfilePhotoMatching());
        aiConfig.put("personDetection", policy.getPersonDetection());
        aiConfig.put("mobilePhoneDetection", policy.getMobilePhoneDetection());
        aiConfig.put("prohibitedObjectDetection", policy.getProhibitedObjectDetection());
        aiConfig.put("lookingAwayDetection", policy.getLookingAwayDetection());
        aiConfig.put("browserFocusDetection", policy.getBrowserFocusDetection());
        aiConfig.put("screenshotOnViolation", policy.getScreenshotOnViolation());
        aiConfig.put("realTimeMonitoring", policy.getRealTimeMonitoring());
        aiConfig.put("liveNotifications", policy.getLiveNotifications());
        aiConfig.put("continuousIdentityVerification", policy.getContinuousIdentityVerification());
        aiConfig.put("captureEvidenceOnViolation", policy.getCaptureEvidenceOnViolation());
        summary.put("aiProctoringConfig", aiConfig);
        summary.put("nonAiProctoringConfig", Map.of(
            "optionalWebcamRequired", policy.getOptionalWebcamRequired(),
            "optionalScreenSharingRequired", policy.getOptionalScreenSharingRequired(),
            "assessmentMonitoringEnabled", policy.getAssessmentMonitoringEnabled()));
        summary.put("state", buildPolicyMutabilityState(assessmentId, policy));
        summary.put("updatedAt", policy.getUpdatedAt());
        return summary;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getProctoringPolicyState(Long assessmentId, String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = getAssessmentById(assessmentId);

        ProctoringPolicy policy = ensureDefaultProctoringPolicy(assessment);
        return buildPolicyMutabilityState(assessmentId, policy);
    }

    private ProctoringPolicy ensureDefaultProctoringPolicy(Assessment assessment) {
        return proctoringPolicyRepository.findByAssessment_AssessmentId(assessment.getAssessmentId())
                .orElseGet(() -> {
                    ProctoringPolicy policy = ProctoringPolicy.builder()
                            .assessment(assessment)
                            .aiProctoring(true)
                            .tabSwitchDetectionEnabled(true)
                            .multiTabDetectionEnabled(true)
                            .tabSwitchLimit(2)
                            .copyPasteAllowed(false)
                            .pasteInAnswersAllowed(false)
                            .fullscreenRequired(true)
                            .clipboardMonitoring(true)
                            .rightClickDisabled(true)
                            .keyboardBlockingEnabled(true)
                            .textSelectionDisabled(true)
                            .webcamMonitoring(true)
                            .screenMonitoring(true)
                            .faceDetectionEnabled(true)
                            .multipleFaceDetection(true)
                            .audioMonitoring(true)
                            .warningThreshold(3)
                            .autoTerminate(true)
                            .maxViolationLimit(5)
                            .heartbeatTimeoutSeconds(30)
                            .disconnectAutoSubmit(true)
                            .singleDeviceLogin(true)
                            .questionRandomizationEnabled(true)
                            .oneQuestionAtATimeMode(false)
                            .noBackNavigationEnabled(false)
                            .hiddenTestCasesEnabled(true)
                            .microphoneRequired(false)
                            .faceVisibilityCheck(true)
                            .identityVerification(true)
                            .profilePhotoMatching(true)
                            .personDetection(true)
                            .mobilePhoneDetection(true)
                            .prohibitedObjectDetection(true)
                            .lookingAwayDetection(true)
                            .browserFocusDetection(true)
                            .screenshotOnViolation(true)
                            .realTimeMonitoring(true)
                            .liveNotifications(true)
                            .optionalWebcamRequired(false)
                            .optionalScreenSharingRequired(false)
                            .webcamRequired(true)
                            .screenSharingRequired(true)
                            .continuousIdentityVerification(true)
                            .captureEvidenceOnViolation(true)
                            .assessmentMonitoringEnabled(true)
                            .policyVersion(1)
                            .build();
                    assessment.setProctoringPolicy(policy);
                    return proctoringPolicyRepository.save(policy);
                });
    }

    private List<ProctoringSession> syncPolicyToNonTerminalSessions(Assessment assessment, ProctoringPolicy policy) {
        List<ProctoringSession.SessionStatus> syncStatuses = List.of(
                ProctoringSession.SessionStatus.PENDING_APPROVAL,
                ProctoringSession.SessionStatus.APPROVED,
                ProctoringSession.SessionStatus.IN_PROGRESS,
                ProctoringSession.SessionStatus.RECONNECTED);

        List<ProctoringSession> sessions = proctoringSessionRepository
                .findByAssessment_AssessmentIdAndStatusInOrderByStartedAtDesc(
                        assessment.getAssessmentId(),
                        syncStatuses);

        if (sessions.isEmpty()) {
            return List.of();
        }

        String snapshotJson = buildPolicySnapshotJson(policy);
        Integer policyVersion = policy.getPolicyVersion();

        sessions.forEach(session -> {
            session.setPolicySnapshotJson(snapshotJson);
            session.setPolicyVersion(policyVersion);
        });
        return proctoringSessionRepository.saveAll(sessions);
    }

    private void publishPolicyUpdateEvents(
            Assessment assessment,
            ProctoringPolicy policy,
            List<ProctoringSession> updatedSessions) {
        Map<String, Object> policyPayload = new LinkedHashMap<>();
        policyPayload.put(KEY_ASSESSMENT_ID, assessment.getAssessmentId());
        policyPayload.put(KEY_POLICY_VERSION, policy.getPolicyVersion());
        policyPayload.put(KEY_AI_PROCTORING, Boolean.TRUE.equals(policy.getAiProctoring()));
        policyPayload.put(KEY_AUDIO_MONITORING, Boolean.TRUE.equals(policy.getAudioMonitoring()));
        policyPayload.put(KEY_FACE_DETECTION, Boolean.TRUE.equals(policy.getFaceDetectionEnabled()));
        policyPayload.put(KEY_MULTIPLE_FACE_DETECTION, Boolean.TRUE.equals(policy.getMultipleFaceDetection()));
        policyPayload.put(KEY_CLIPBOARD_MONITORING, Boolean.TRUE.equals(policy.getClipboardMonitoring()));
        policyPayload.put(KEY_TAB_SWITCH_DETECTION, Boolean.TRUE.equals(policy.getTabSwitchDetectionEnabled()));
        policyPayload.put(KEY_MULTI_TAB_DETECTION, Boolean.TRUE.equals(policy.getMultiTabDetectionEnabled()));
        policyPayload.put(KEY_RIGHT_CLICK_DISABLED, Boolean.TRUE.equals(policy.getRightClickDisabled()));
        policyPayload.put(KEY_KEYBOARD_BLOCKING, Boolean.TRUE.equals(policy.getKeyboardBlockingEnabled()));
        policyPayload.put(KEY_TEXT_SELECTION_DISABLED, Boolean.TRUE.equals(policy.getTextSelectionDisabled()));
        policyPayload.put(KEY_SINGLE_DEVICE_LOGIN, Boolean.TRUE.equals(policy.getSingleDeviceLogin()));
        policyPayload.put(KEY_HEARTBEAT_TIMEOUT, policy.getHeartbeatTimeoutSeconds());
        policyPayload.put(KEY_DISCONNECT_AUTO_SUBMIT, Boolean.TRUE.equals(policy.getDisconnectAutoSubmit()));
        policyPayload.put(KEY_QUESTION_RANDOMIZATION,
            Boolean.TRUE.equals(policy.getQuestionRandomizationEnabled()));
        policyPayload.put(KEY_ONE_QUESTION_MODE, Boolean.TRUE.equals(policy.getOneQuestionAtATimeMode()));
        policyPayload.put(KEY_NO_BACK_NAVIGATION, Boolean.TRUE.equals(policy.getNoBackNavigationEnabled()));
        policyPayload.put(KEY_HIDDEN_TEST_CASES, Boolean.TRUE.equals(policy.getHiddenTestCasesEnabled()));
        // V007 fields
        policyPayload.put(KEY_MICROPHONE_REQUIRED, Boolean.TRUE.equals(policy.getMicrophoneRequired()));
        policyPayload.put(KEY_FACE_VISIBILITY_CHECK, Boolean.TRUE.equals(policy.getFaceVisibilityCheck()));
        policyPayload.put(KEY_IDENTITY_VERIFICATION, Boolean.TRUE.equals(policy.getIdentityVerification()));
        policyPayload.put(KEY_PROFILE_PHOTO_MATCHING, Boolean.TRUE.equals(policy.getProfilePhotoMatching()));
        policyPayload.put(KEY_PERSON_DETECTION, Boolean.TRUE.equals(policy.getPersonDetection()));
        policyPayload.put(KEY_MOBILE_PHONE_DETECTION, Boolean.TRUE.equals(policy.getMobilePhoneDetection()));
        policyPayload.put(KEY_PROHIBITED_OBJECT_DETECTION, Boolean.TRUE.equals(policy.getProhibitedObjectDetection()));
        policyPayload.put(KEY_LOOKING_AWAY_DETECTION, Boolean.TRUE.equals(policy.getLookingAwayDetection()));
        policyPayload.put(KEY_BROWSER_FOCUS_DETECTION, Boolean.TRUE.equals(policy.getBrowserFocusDetection()));
        policyPayload.put(KEY_SCREENSHOT_ON_VIOLATION, Boolean.TRUE.equals(policy.getScreenshotOnViolation()));
        policyPayload.put(KEY_REAL_TIME_MONITORING, Boolean.TRUE.equals(policy.getRealTimeMonitoring()));
        policyPayload.put(KEY_LIVE_NOTIFICATIONS, Boolean.TRUE.equals(policy.getLiveNotifications()));
        policyPayload.put(KEY_OPTIONAL_WEBCAM_REQUIRED, Boolean.TRUE.equals(policy.getOptionalWebcamRequired()));
        policyPayload.put(KEY_OPTIONAL_SCREEN_SHARING_REQUIRED, Boolean.TRUE.equals(policy.getOptionalScreenSharingRequired()));
        policyPayload.put(KEY_WEBCAM_REQUIRED, Boolean.TRUE.equals(policy.getWebcamRequired()));
        policyPayload.put(KEY_SCREEN_SHARING_REQUIRED, Boolean.TRUE.equals(policy.getScreenSharingRequired()));
        policyPayload.put(KEY_CONTINUOUS_IDENTITY_VERIFICATION, Boolean.TRUE.equals(policy.getContinuousIdentityVerification()));
        policyPayload.put(KEY_CAPTURE_EVIDENCE_ON_VIOLATION, Boolean.TRUE.equals(policy.getCaptureEvidenceOnViolation()));
        policyPayload.put(KEY_ASSESSMENT_MONITORING_ENABLED, Boolean.TRUE.equals(policy.getAssessmentMonitoringEnabled()));
        policyPayload.put("timestamp", LocalDateTime.now().toString());

        String aiEvent = Boolean.TRUE.equals(policy.getAiProctoring())
                ? "AI_MONITORING_ENABLED"
                : "AI_MONITORING_DISABLED";

        Map<String, Object> assessmentEvent = new LinkedHashMap<>(policyPayload);
        assessmentEvent.put("event", aiEvent);
        assessmentEvent.put("eventType", aiEvent);
        assessmentEvent.put("policy", policyPayload);
        messagingTemplate.convertAndSend(
                "/topic/proctoring/assessment/" + assessment.getAssessmentId() + "/alerts",
                assessmentEvent);

        if (updatedSessions == null || updatedSessions.isEmpty()) {
            return;
        }

        for (ProctoringSession session : updatedSessions) {
            Map<String, Object> sessionEvent = new LinkedHashMap<>(assessmentEvent);
            sessionEvent.put("sessionId", session.getSessionId());
            sessionEvent.put("studentId", session.getStudent() == null ? null : session.getStudent().getUserId());
            sessionEvent.put("studentName", session.getStudent() == null ? null : session.getStudent().getFullName());
            sessionEvent.put("status", session.getStatus() == null ? null : session.getStatus().name());
            messagingTemplate.convertAndSend(
                    "/topic/proctoring/session/" + session.getSessionId() + "/status",
                    sessionEvent);
        }
    }

    private String buildPolicySnapshotJson(ProctoringPolicy policy) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put(KEY_AI_PROCTORING, policy.getAiProctoring());
        snapshot.put(KEY_TAB_SWITCH_DETECTION, policy.getTabSwitchDetectionEnabled());
        snapshot.put(KEY_MULTI_TAB_DETECTION, policy.getMultiTabDetectionEnabled());
        snapshot.put(KEY_TAB_SWITCH_LIMIT, policy.getTabSwitchLimit());
        snapshot.put(KEY_COPY_PASTE_ALLOWED, policy.getCopyPasteAllowed());
        snapshot.put(KEY_PASTE_ALLOWED, policy.getPasteInAnswersAllowed());
        snapshot.put(KEY_FULLSCREEN_REQUIRED, policy.getFullscreenRequired());
        snapshot.put(KEY_CLIPBOARD_MONITORING, policy.getClipboardMonitoring());
        snapshot.put(KEY_RIGHT_CLICK_DISABLED, policy.getRightClickDisabled());
        snapshot.put(KEY_KEYBOARD_BLOCKING, policy.getKeyboardBlockingEnabled());
        snapshot.put(KEY_TEXT_SELECTION_DISABLED, policy.getTextSelectionDisabled());
        snapshot.put(KEY_WEBCAM_MONITORING, policy.getWebcamMonitoring());
        snapshot.put(KEY_SCREEN_MONITORING, policy.getScreenMonitoring());
        snapshot.put(KEY_FACE_DETECTION, policy.getFaceDetectionEnabled());
        snapshot.put(KEY_MULTIPLE_FACE_DETECTION, policy.getMultipleFaceDetection());
        snapshot.put(KEY_AUDIO_MONITORING, policy.getAudioMonitoring());
        snapshot.put(KEY_WARNING_THRESHOLD, policy.getWarningThreshold());
        snapshot.put(KEY_AUTO_TERMINATE, policy.getAutoTerminate());
        snapshot.put(KEY_MAX_VIOLATION_LIMIT, policy.getMaxViolationLimit());
        snapshot.put(KEY_HEARTBEAT_TIMEOUT, policy.getHeartbeatTimeoutSeconds());
        snapshot.put(KEY_DISCONNECT_AUTO_SUBMIT, policy.getDisconnectAutoSubmit());
        snapshot.put(KEY_SINGLE_DEVICE_LOGIN, policy.getSingleDeviceLogin());
        snapshot.put(KEY_QUESTION_RANDOMIZATION, policy.getQuestionRandomizationEnabled());
        snapshot.put(KEY_ONE_QUESTION_MODE, policy.getOneQuestionAtATimeMode());
        snapshot.put(KEY_NO_BACK_NAVIGATION, policy.getNoBackNavigationEnabled());
        snapshot.put(KEY_HIDDEN_TEST_CASES, policy.getHiddenTestCasesEnabled());
        // V007 fields
        snapshot.put(KEY_MICROPHONE_REQUIRED, policy.getMicrophoneRequired());
        snapshot.put(KEY_FACE_VISIBILITY_CHECK, policy.getFaceVisibilityCheck());
        snapshot.put(KEY_IDENTITY_VERIFICATION, policy.getIdentityVerification());
        snapshot.put(KEY_PROFILE_PHOTO_MATCHING, policy.getProfilePhotoMatching());
        snapshot.put(KEY_PERSON_DETECTION, policy.getPersonDetection());
        snapshot.put(KEY_MOBILE_PHONE_DETECTION, policy.getMobilePhoneDetection());
        snapshot.put(KEY_PROHIBITED_OBJECT_DETECTION, policy.getProhibitedObjectDetection());
        snapshot.put(KEY_LOOKING_AWAY_DETECTION, policy.getLookingAwayDetection());
        snapshot.put(KEY_BROWSER_FOCUS_DETECTION, policy.getBrowserFocusDetection());
        snapshot.put(KEY_SCREENSHOT_ON_VIOLATION, policy.getScreenshotOnViolation());
        snapshot.put(KEY_REAL_TIME_MONITORING, policy.getRealTimeMonitoring());
        snapshot.put(KEY_LIVE_NOTIFICATIONS, policy.getLiveNotifications());
        snapshot.put(KEY_OPTIONAL_WEBCAM_REQUIRED, policy.getOptionalWebcamRequired());
        snapshot.put(KEY_OPTIONAL_SCREEN_SHARING_REQUIRED, policy.getOptionalScreenSharingRequired());
        snapshot.put(KEY_WEBCAM_REQUIRED, policy.getWebcamRequired());
        snapshot.put(KEY_SCREEN_SHARING_REQUIRED, policy.getScreenSharingRequired());
        snapshot.put(KEY_CONTINUOUS_IDENTITY_VERIFICATION, policy.getContinuousIdentityVerification());
        snapshot.put(KEY_CAPTURE_EVIDENCE_ON_VIOLATION, policy.getCaptureEvidenceOnViolation());
        snapshot.put(KEY_ASSESSMENT_MONITORING_ENABLED, policy.getAssessmentMonitoringEnabled());
        snapshot.put(KEY_POLICY_VERSION, policy.getPolicyVersion());

        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to build policy snapshot");
        }
    }

    private Map<String, Object> buildPolicyMutabilityState(Long assessmentId, ProctoringPolicy policy) {
        boolean hasActiveSession = hasPolicyLockingSession(assessmentId);
        boolean editable = !hasActiveSession;

        Map<String, Object> state = new LinkedHashMap<>();
        state.put(KEY_ASSESSMENT_ID, assessmentId);
        state.put("editable", editable);
        state.put("status", editable ? "EDITABLE" : "LOCKED");
        state.put("activeSessionInProgress", hasActiveSession);
        state.put(
                "message",
                editable
                        ? "Policy can be updated until an exam session starts."
                        : "Policy updates are locked while sessions are active for this assessment.");

        if (policy != null) {
            state.put(KEY_POLICY_VERSION, policy.getPolicyVersion());
            state.put("updatedAt", policy.getUpdatedAt());
        }

        return state;
    }

    private boolean hasPolicyLockingSession(Long assessmentId) {
        return proctoringSessionRepository.existsByAssessment_AssessmentIdAndStatusIn(
                assessmentId,
                POLICY_LOCK_STATUSES);
    }

    private void assertPolicyEditable(Long assessmentId) {
        if (hasPolicyLockingSession(assessmentId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Policy updates are locked while sessions are active for this assessment");
        }
    }

    // ─── Private Helpers ─────────────────────────────────────────

    private AssessmentCodeRunResponse executeAgainstTestCases(
            String sourceCode, String language, List<AssessmentTestCase> testCases, boolean includeHidden) {

        List<AssessmentCodeRunResponse.TestCaseResult> results = new ArrayList<>();
        int passed = 0;
        String lastOutput = "";
        String lastError = "";

        for (AssessmentTestCase tc : testCases) {
            CodeExecutionRequest execReq = new CodeExecutionRequest();
            execReq.setSourceCode(sourceCode);
            execReq.setLanguage(language);
            execReq.setStdin(tc.getInput());

            CodeExecutionResponse execResp = jdoodleService.executeCode(execReq, null);

            String actualOutput = execResp.getOutput() != null ? execResp.getOutput().trim() : "";
            String expectedOutput = tc.getExpectedOutput() != null ? tc.getExpectedOutput().trim() : "";
            boolean testPassed = actualOutput.equals(expectedOutput);

            if (testPassed)
                passed++;
            lastOutput = actualOutput;
            if (execResp.getError() != null)
                lastError = execResp.getError();

            AssessmentCodeRunResponse.TestCaseResult tcResult = AssessmentCodeRunResponse.TestCaseResult.builder()
                    .testCaseId(tc.getTestCaseId())
                    .testCaseOrder(tc.getTestCaseOrder())
                    .isHidden(tc.getIsHidden())
                    .passed(testPassed)
                    .expectedOutput(tc.getIsHidden() && !includeHidden ? "Hidden" : expectedOutput)
                    .actualOutput(actualOutput)
                    .build();

            results.add(tcResult);
        }

        String status;
        if (passed == testCases.size())
            status = "PASSED";
        else if (passed > 0)
            status = "PARTIAL";
        else if (!lastError.isEmpty())
            status = "ERROR";
        else
            status = "FAILED";

        return AssessmentCodeRunResponse.builder()
                .totalTests(testCases.size())
                .passedTests(passed)
                .score(testCases.isEmpty() ? 0.0 : (double) passed / testCases.size() * 100)
                .status(status)
                .testResults(results)
                .output(lastOutput)
                .error(lastError.isEmpty() ? null : lastError)
                .build();
    }

    private AssessmentSubmission.SubmissionStatus determineStatus(AssessmentSubmission submission) {
        if (submission.getTotalPassed().equals(submission.getTotalTestCases())) {
            return AssessmentSubmission.SubmissionStatus.PASSED;
        } else if (submission.getTotalPassed() > 0) {
            return AssessmentSubmission.SubmissionStatus.PARTIAL;
        } else {
            return AssessmentSubmission.SubmissionStatus.FAILED;
        }
    }

    private void validateSlotSelection(Assessment assessment, LocalDate slotDate, Integer slotIndex) {
        LocalDate startDate = assessment.getSlotStartDate() != null
                ? assessment.getSlotStartDate()
                : assessment.getScheduledAt().toLocalDate();
        LocalDate endDate = assessment.getSlotEndDate() != null
                ? assessment.getSlotEndDate()
                : startDate;

        if (slotDate.isBefore(startDate) || slotDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected date is outside allowed slot schedule");
        }
        if (slotIndex < 1 || slotIndex > 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "slotIndex must be between 1 and 12");
        }
        LocalDate today = LocalDate.now();
        if (slotDate.isBefore(today)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot book a slot in the past");
        }
        if (slotDate.equals(today)) {
            LocalTime slotTime = resolveSlotTime(assessment, slotIndex);
            if (slotTime.plusHours(1).isBefore(LocalTime.now())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected slot time has already passed");
            }
        }
    }

    private LocalTime resolveSlotTime(Assessment assessment, Integer slotIndex) {
        int startHour = assessment.getSlotStartHour() != null ? assessment.getSlotStartHour() : 9;
        return LocalTime.of(startHour, 0).plusHours(slotIndex - 1L);
    }

    private void enforceSlotTimeOrProctoring(Assessment assessment, Integer userId) {
        List<AssessmentSlot.SlotStatus> activeStatuses = List.of(
                AssessmentSlot.SlotStatus.BOOKED,
                AssessmentSlot.SlotStatus.CONFIRMED,
                AssessmentSlot.SlotStatus.IN_PROGRESS);
        slotRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdAndSlotDateAndStatusIn(
                        assessment.getAssessmentId(), userId, LocalDate.now(), activeStatuses)
                .ifPresent(slot -> {
                    LocalTime slotEnd = slot.getSlotTime().plusHours(1);
                    if (LocalTime.now().isAfter(slotEnd)) {
                        slot.setStatus(AssessmentSlot.SlotStatus.COMPLETED);
                        slotRepository.save(slot);
                    }
                });
    }
}
