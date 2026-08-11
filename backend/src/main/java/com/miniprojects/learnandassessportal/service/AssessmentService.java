package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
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
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AssessmentService {
    private static final String VENUE_ONLINE = "ONLINE";
    private static final String QUESTION_NOT_FOUND = "Question not found";
    private static final String STUDENT_NOT_FOUND = "Student not found";
    private static final String RESULT_NOT_FOUND = "Result not found";
    private static final ConcurrentHashMap<String, Object> FINISH_LOCKS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Object> SUBMIT_LOCKS = new ConcurrentHashMap<>();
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

    private static final List<AssessmentSlot.SlotStatus> ACTIVE_SLOT_STATUSES = List.of(
            AssessmentSlot.SlotStatus.BOOKED,
            AssessmentSlot.SlotStatus.CONFIRMED,
            AssessmentSlot.SlotStatus.IN_PROGRESS);

    private Assessment.ResultVisibility parseResultVisibility(String value) {
        if (value == null || value.isBlank()) return Assessment.ResultVisibility.IMMEDIATE;
        try {
            return Assessment.ResultVisibility.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return Assessment.ResultVisibility.IMMEDIATE;
        }
    }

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
    private final ProctoringViolationRepository proctoringViolationRepository;
    private final Judge0Service judge0Service;
    private final ObjectMapper objectMapper;
    private final SimpMessagingTemplate messagingTemplate;

    @Value("${judge0.max-tests-per-execution:20}")
    private int maxTestsPerExecution;
    private final AuthorizationPolicyService authorizationPolicyService;
    private final AuditLogService auditLogService;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final ModuleRepository moduleRepository;
    @Autowired
    @Lazy
    private ProctoringService proctoringService;

    // Per-process guard to keep result finalisation idempotent/unique under concurrent
    // instructor + student + scheduler actions on the same (assessment, student) pair.
    private final Map<String, Object> resultFinalizationLocks = new ConcurrentHashMap<>();

    private String actorRoleFor(String email) {
        return userRepository.findByEmail(email)
                .map(u -> u.getRole().name()).orElse(null);
    }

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
                .slotEndHour(request.getSlotEndHour() != null ? request.getSlotEndHour() : 18)
                .passMarks(request.getPassMarks() != null ? request.getPassMarks() : 100)
                .attemptLimit(request.getAttemptLimit())
                .resultVisibility(parseResultVisibility(request.getResultVisibility()))
                .showProctoringInfo(request.getShowProctoringInfo() != null
                        ? request.getShowProctoringInfo() : true)
                .showDetailedResult(request.getShowDetailedResult() != null
                        ? request.getShowDetailedResult() : true)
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

    @Transactional(readOnly = true)
    public List<Assessment> getAllAssessments() {
        return stripHiddenTestCases(assessmentRepository.findAllByOrderByScheduledAtDesc());
    }

    @Transactional(readOnly = true)
    public List<Assessment> getAllAssessmentsFor(String email) {
        User caller = authorizationPolicyService.requireUser(email);
        if (caller.getRole() == User.Role.ADMIN) {
            return getAllAssessments();
        }
        return getAssessmentsByInstructor(email);
    }

    @Transactional(readOnly = true)
    public List<Assessment> getAssessmentsByInstructor(String instructorEmail) {
        return stripHiddenTestCases(
                assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(instructorEmail));
    }

    @Transactional(readOnly = true)
    public Assessment getAssessmentById(Long assessmentId) {
        return assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
    }

    /**
     * Reader-gated variant for the public {@code GET /api/assessments/{id}} endpoint:
     * only an enrolled student, the owning course's instructor, or an admin may read an
     * assessment (its questions, pass marks, schedule and proctoring policy). Prevents a
     * non-enrolled authenticated user from harvesting exam metadata by iterating IDs.
     */
    @Transactional(readOnly = true)
    public Assessment getAssessmentForReader(Long assessmentId, String email) {
        Assessment assessment = getAssessmentById(assessmentId);
        if (assessment.getCourse() != null) {
            authorizationPolicyService.assertCourseAccess(assessment.getCourse().getCourseId(), email);
        }
        return assessment;
    }

    @Transactional(readOnly = true)
    public void assertReadCourseAccess(Integer courseId, String email) {
        authorizationPolicyService.assertCourseAccess(courseId, email);
    }

    @Transactional(readOnly = true)
    public List<Assessment> getAvailableAssessments() {
        return stripHiddenTestCases(
                assessmentRepository.findByStatusOrderByScheduledAtAsc(Assessment.AssessmentStatus.SCHEDULED));
    }

    public Assessment getAssessmentByCourse(Integer courseId) {
        return assessmentRepository.findFirstByCourse_CourseIdOrderByCreatedAtDesc(courseId)
                .orElse(null);
    }

    /**
     * Returns a copy of the assessment whose embedded questions carry ONLY the
     * VISIBLE (non-hidden) test cases. Hidden/answer data (hidden inputs and their
     * expected outputs) must never be serialized to browsers/students through the
     * assessment read endpoints. The internal model (grades, reports, execution)
     * still uses the full entity via {@link #getAssessmentById}.
     */
    public List<Assessment> stripHiddenTestCases(List<Assessment> assessments) {
        if (assessments == null) {
            return null;
        }
        return assessments.stream().map(this::stripHiddenTestCases).collect(java.util.stream.Collectors.toList());
    }

    public Assessment stripHiddenTestCases(Assessment a) {
        if (a == null) {
            return null;
        }
        List<AssessmentQuestion> sanitized = new ArrayList<>();
        if (a.getQuestions() != null) {
            for (AssessmentQuestion q : a.getQuestions()) {
                AssessmentQuestion copy = new AssessmentQuestion();
                copy.setQuestionId(q.getQuestionId());
                copy.setTitle(q.getTitle());
                copy.setDescription(q.getDescription());
                copy.setDifficulty(q.getDifficulty());
                copy.setInputFormat(q.getInputFormat());
                copy.setOutputFormat(q.getOutputFormat());
                copy.setConstraints(q.getConstraints());
                copy.setSampleInput(q.getSampleInput());
                copy.setSampleOutput(q.getSampleOutput());
                copy.setStarterCode(q.getStarterCode());

                List<AssessmentTestCase> visible = new ArrayList<>();
                if (q.getTestCases() != null) {
                    for (AssessmentTestCase tc : q.getTestCases()) {
                        if (Boolean.TRUE.equals(tc.getIsHidden())) {
                            continue;
                        }
                        visible.add(AssessmentTestCase.builder()
                                .testCaseId(tc.getTestCaseId())
                                .input(tc.getInput())
                                .expectedOutput(tc.getExpectedOutput())
                                .isHidden(false)
                                .testCaseOrder(tc.getTestCaseOrder())
                                .build());
                    }
                }
                copy.setTestCases(visible);
                sanitized.add(copy);
            }
        }

        Assessment copy = Assessment.builder()
                .assessmentId(a.getAssessmentId())
                .title(a.getTitle())
                .description(a.getDescription())
                .course(a.getCourse())
                .instructor(a.getInstructor())
                .scheduledAt(a.getScheduledAt())
                .durationMinutes(a.getDurationMinutes())
                .venue(a.getVenue())
                .totalSlots(a.getTotalSlots())
                .slotStartDate(a.getSlotStartDate())
                .slotEndDate(a.getSlotEndDate())
                .slotStartHour(a.getSlotStartHour())
                .slotEndHour(a.getSlotEndHour())
                .bookedSlots(a.getBookedSlots())
                .status(a.getStatus())
                .createdAt(a.getCreatedAt())
                .proctoringPolicy(a.getProctoringPolicy())
                .passMarks(a.getPassMarks())
                .attemptLimit(a.getAttemptLimit())
                .resultVisibility(a.getResultVisibility())
                .showProctoringInfo(a.getShowProctoringInfo())
                .showDetailedResult(a.getShowDetailedResult())
                .questions(sanitized)
                .build();
        return copy;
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
                .slotEndHour(18)
                .status(Assessment.AssessmentStatus.DRAFT)
                .passMarks(100)
                .resultVisibility(Assessment.ResultVisibility.IMMEDIATE)
                .showProctoringInfo(true)
                .showDetailedResult(true)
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
        if (request.getSlotEndHour() != null)
            assessment.setSlotEndHour(request.getSlotEndHour());

        if (request.getPassMarks() != null)
            assessment.setPassMarks(request.getPassMarks());
        if (request.getAttemptLimit() != null)
            assessment.setAttemptLimit(request.getAttemptLimit());
        if (request.getResultVisibility() != null)
            assessment.setResultVisibility(parseResultVisibility(request.getResultVisibility()));
        if (request.getShowProctoringInfo() != null)
            assessment.setShowProctoringInfo(request.getShowProctoringInfo());
        if (request.getShowDetailedResult() != null)
            assessment.setShowDetailedResult(request.getShowDetailedResult());

        if (assessment.getSlotStartDate() == null && assessment.getScheduledAt() != null) {
            assessment.setSlotStartDate(assessment.getScheduledAt().toLocalDate());
        }
        if (assessment.getSlotEndDate() == null && assessment.getScheduledAt() != null) {
            assessment.setSlotEndDate(assessment.getScheduledAt().toLocalDate());
        }
        if (assessment.getSlotStartHour() == null) {
            assessment.setSlotStartHour(9);
        }
        if (assessment.getSlotEndHour() == null) {
            assessment.setSlotEndHour(18);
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

    public List<AssessmentQuestion> getQuestions(Long assessmentId, String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        return getQuestions(assessmentId);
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

    public List<AssessmentQuestion> getStudentQuestions(Long assessmentId, Integer userId, String email) {
        Assessment assessment = getAssessmentById(assessmentId);
        if (assessment.getCourse() != null) {
            authorizationPolicyService.assertCourseAccess(assessment.getCourse().getCourseId(), email);
        }
        return getAssignedQuestions(assessmentId, userId).stream()
            .map(this::toStudentSafeQuestion)
            .toList();
    }

    /**
     * Core per-student question assignment. When "Randomize Questions" is
     * enabled in the assessment's proctoring policy, each student receives a
     * stable (seeded by student + assessment) random selection of one EASY and
     * one MEDIUM question. When disabled, all students get the lowest-Id EASY
     * and MEDIUM questions. The same assignment drives both the exam view and
     * the instructor report so a report only ever shows the questions that
     * student was actually given.
     */
    private List<AssessmentQuestion> getAssignedQuestions(Long assessmentId, Integer userId) {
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

        return assigned;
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
        if (slotRepository.countByAssessment_AssessmentIdAndStatusIn(assessmentId, ACTIVE_SLOT_STATUSES) >= capacity) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "All slots are full");
        }

        Map<String, Object> unlockStatus = checkAssessmentUnlock(assessmentId, userId);
        if (!Boolean.TRUE.equals(unlockStatus.get("unlocked"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Assessment is locked. " + unlockStatus.get("reason"));
        }

        // A completed attempt blocks rebooking only when a finite attempt limit is
        // reached. An empty/absent attempt limit means unlimited attempts, so
        // re-booking must still be allowed (matches finishAssessment's gate).
        Integer attemptLimit = assessment.getAttemptLimit();
        if (attemptLimit != null
                && attemptLimit >= 1
                && resultRepository.countByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId) >= attemptLimit) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Assessment already completed. Reattempt is not allowed.");
        }

        if (slotRepository.existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
                assessmentId, userId, ACTIVE_SLOT_STATUSES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "You already have an active booking for this assessment");
        }

        validateSlotSelection(assessment, request.getSlotDate(), request.getSlotIndex());

        // Enforce per-window capacity: a time slot can hold up to totalSlots
        // students. CANCELLED rows are stale history and do not count against capacity.
        int windowCapacity = assessment.getTotalSlots() != null ? assessment.getTotalSlots() : Integer.MAX_VALUE;
        long windowActiveCount = slotRepository.countByAssessment_AssessmentIdAndSlotDateAndSlotIndexAndStatusIn(
                assessmentId, request.getSlotDate(), request.getSlotIndex(), ACTIVE_SLOT_STATUSES);
        if (windowActiveCount >= windowCapacity) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This time slot is full");
        }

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

        assessment.setBookedSlots(
                (int) slotRepository.countByAssessment_AssessmentIdAndStatusIn(assessmentId, ACTIVE_SLOT_STATUSES));
        assessmentRepository.save(assessment);

        return slot;
    }

    public List<AssessmentSlot> getStudentSlots(Integer userId) {
        return slotRepository.findByStudent_UserIdOrderByBookedAtDesc(userId);
    }

    public List<AssessmentSlot> getAssessmentSlots(Long assessmentId) {
        List<AssessmentSlot> slots = slotRepository.findByAssessment_AssessmentIdOrderByBookedAtDesc(assessmentId);
        populateAttemptCounts(assessmentId, slots);
        return slots;
    }

    public List<AssessmentSlot> getAssessmentSlots(Long assessmentId, String search, String status,
            LocalDate slotDate, String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        List<AssessmentSlot> slots = slotRepository.findByAssessment_AssessmentIdOrderByBookedAtDesc(assessmentId);
        populateAttemptCounts(assessmentId, slots);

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

    /** Populates attempt counts for all slots with a single grouped query (no N+1). */
    private void populateAttemptCounts(Long assessmentId, List<AssessmentSlot> slots) {
        if (slots.isEmpty()) {
            return;
        }
        Map<Integer, Long> counts = resultRepository.countByStudentForAssessment(assessmentId).stream()
                .collect(java.util.stream.Collectors.toMap(
                        row -> ((Number) row[0]).intValue(),
                        row -> ((Number) row[1]).longValue()));
        for (AssessmentSlot slot : slots) {
            if (slot.getStudent() != null) {
                slot.setAttemptCount(counts.getOrDefault(slot.getStudent().getUserId(), 0L));
            }
        }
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
        int slotMinutes = effectiveSlotMinutes(assessment);

        // Load active booking counts per (date, slotIndex) window to avoid
        // a per-slot count query. CANCELLED rows do not count against capacity.
        Map<String, Long> windowCounts = slotRepository
                .findByAssessment_AssessmentIdAndStatusIn(assessmentId, ACTIVE_SLOT_STATUSES)
                .stream()
                .collect(Collectors.groupingBy(
                        slot -> slot.getSlotDate() + "|" + slot.getSlotIndex(),
                        Collectors.counting()));

        int windowCapacity = assessment.getTotalSlots() != null ? assessment.getTotalSlots() : Integer.MAX_VALUE;

        while (!dateCursor.isAfter(endDate)) {
            List<Map<String, Object>> slots = new ArrayList<>();
            for (int idx = 1; idx <= effectiveSlotCount(assessment); idx++) {
                LocalTime slotTime = resolveSlotTime(assessment, idx);
                LocalTime slotEnd = slotTime.plusMinutes(slotMinutes);

                // Skip slots that wrap past midnight (e.g. 20:00 - 01:00). Cross-day
                // windows are confusing and clash with the next day's schedule.
                if (slotEnd.isBefore(slotTime) || slotEnd.equals(slotTime)) {
                    continue;
                }

                long bookedCount = windowCounts.getOrDefault(dateCursor + "|" + idx, 0L);

                boolean slotIsPast = dateCursor.equals(today) && slotEnd.isBefore(LocalTime.now());
                boolean available = bookedCount < windowCapacity && !slotIsPast;

                Map<String, Object> slot = new LinkedHashMap<>();
                slot.put("slotIndex", idx);
                slot.put("slotTime", slotTime.toString());
                slot.put("label", slotTime + " - " + slotEnd);
                slot.put("bookedCount", bookedCount);
                slot.put("capacity", windowCapacity);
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

            boolean sameSlot = targetDate.equals(slot.getSlotDate()) && targetIndex.equals(slot.getSlotIndex());
            if (!sameSlot) {
                // Enforce per-window capacity when moving to a different window.
                int cap = assessment.getTotalSlots() != null ? assessment.getTotalSlots() : Integer.MAX_VALUE;
                long occ = slotRepository.countByAssessment_AssessmentIdAndSlotDateAndSlotIndexAndStatusIn(
                        assessment.getAssessmentId(), targetDate, targetIndex, ACTIVE_SLOT_STATUSES);
                if (occ >= cap) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "This time slot is full");
                }
            }

            slot.setSlotDate(targetDate);
            slot.setSlotIndex(targetIndex);
            slot.setSlotTime(resolveSlotTime(assessment, targetIndex));
        }

        AssessmentSlot.SlotStatus previousStatus = slot.getStatus();

        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            slot.setStatus(AssessmentSlot.SlotStatus.valueOf(request.getStatus().toUpperCase()));
        }

        AssessmentSlot saved = slotRepository.save(slot);

        assessment.setBookedSlots((int) slotRepository
                .countByAssessment_AssessmentIdAndStatusIn(assessment.getAssessmentId(), ACTIVE_SLOT_STATUSES));
        assessmentRepository.save(assessment);

        // Instructor-driven status change: keep proctoring sessions, results and submissions
        // consistent with the new slot state. (Pre-exam slots BOOKED/CONFIRMED have no
        // active proctoring session in practice; COMPLETED also finalizes a result if the
        // student never submitted their own finish.)
        if (slot.getStatus() != previousStatus) {
            auditLogService.logEvent(
                    instructorEmail,
                    actorRoleFor(instructorEmail),
                    "ASSESSMENT_SLOT",
                    String.valueOf(slot.getSlotId()),
                    "SLOT_STATUS_CHANGED",
                    Map.of("status", previousStatus.name(), "studentId", saved.getStudent().getUserId()),
                    Map.of("status", slot.getStatus().name(), "studentId", saved.getStudent().getUserId()),
                    null, null,
                    "Instructor changed slot status on the Student Allocations page");
            // Reconcile related data: close/terminate the proctoring session so the
            // monitor stops capturing evidence and new violations stop accruing, and
            // (for COMPLETED) materialise a result from the student's submissions if one
            // does not exist yet. BOOKED/CONFIRMED are pre-exam: a no-op here.
            proctoringService.syncActiveSessionToSlotStatus(
                    assessment.getAssessmentId(), saved.getStudent().getUserId(), slot.getStatus());
            if (slot.getStatus() == AssessmentSlot.SlotStatus.COMPLETED) {
                finalizeResultFromSubmissions(assessment, saved.getStudent());
            }
        }

        return saved;
    }

    @Transactional
    public void deleteAssessmentSlot(Long slotId, String instructorEmail) {
        AssessmentSlot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Slot booking not found"));
        authorizationPolicyService.assertAssessmentOwner(slot.getAssessment().getAssessmentId(), instructorEmail);

        Long assessmentId = slot.getAssessment().getAssessmentId();
        Integer studentId = slot.getStudent().getUserId();
        AssessmentSlot.SlotStatus statusBeforeDelete = slot.getStatus();

        // A slot is the parent record of the student's attempt for this assessment.
        // When the slot is actively in use (student mid-exam / pending), tear down the
        // related proctoring session first so the AI engine session is released, cached
        // frames are dropped and the monitor surface reflects the cancellation.
        if (ACTIVE_SLOT_STATUSES.contains(statusBeforeDelete)) {
            proctoringService.syncActiveSessionToSlotStatus(
                    assessmentId, studentId, AssessmentSlot.SlotStatus.CANCELLED);
        }

        // Cascade: every record directly tied to this booking/attempt is removed so no
        // orphaned submissions, violations, results or monitoring sessions survive the
        // deletion. Deleting the results also resets the student's attempt gate, so the
        // student may re-book and reattempt per the assessment's attempt rules.
        proctoringViolationRepository
                .deleteBySession_Assessment_AssessmentIdAndSession_Student_UserId(assessmentId, studentId);
        proctoringSessionRepository.deleteByAssessment_AssessmentIdAndStudent_UserId(assessmentId, studentId);
        submissionRepository.deleteByAssessment_AssessmentIdAndStudent_UserId(assessmentId, studentId);
        resultRepository.deleteByAssessment_AssessmentIdAndStudent_UserId(assessmentId, studentId);

        slotRepository.delete(slot);

        Assessment assessment = getAssessmentById(assessmentId);
        assessment.setBookedSlots((int) slotRepository
                .countByAssessment_AssessmentIdAndStatusIn(assessmentId, ACTIVE_SLOT_STATUSES));
        assessmentRepository.save(assessment);

        auditLogService.logEvent(
                instructorEmail,
                actorRoleFor(instructorEmail),
                "ASSESSMENT_SLOT",
                String.valueOf(slot.getSlotId()),
                "SLOT_DELETED",
                Map.of("status", statusBeforeDelete.name(), "studentId", studentId,
                        "cascade", "submissions, results, violations, sessions"),
                null,
                null, null,
                "Instructor deleted an assessment slot booking and its related attempt data");
    }

    /**
     * Ensures an assessment attempt has a result record when a slot is marked COMPLETED by an
     * instructor (the student may never have called finish). Idempotent: if a result already
     * exists (the normal student-finish path, or a concurrent finalisation), it is left
     * untouched — this is guarded by an in-process lock keyed on (assessment, student) so
     * concurrent instructor/student/scheduler actions cannot create duplicate attempts.
     *
     * Scoring mirrors finishAssessment: latest submission per question, score = passed/total*100.
     * When the student submitted nothing (no valid submissions) the materialised result is the
     * "Not Attempted / Absent" attempt (maxScore and totalScore both 0, percentage 0, not passed)
     * rather than a fabricated 0-of-N score — i.e. it is explicitly an absent attempt.
     */
    private void finalizeResultFromSubmissions(Assessment assessment, User student) {
        Long assessmentId = assessment.getAssessmentId();
        Integer userId = student.getUserId();
        String lockKey = assessmentId + "|" + userId;
        synchronized (resultFinalizationLocks.computeIfAbsent(lockKey, k -> new Object())) {
            // Re-check after acquiring the lock: another thread may have created the result.
            if (resultRepository
                    .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                            assessmentId, userId)
                    .isPresent()) {
                return;
            }

            List<AssessmentSubmission> submissions = submissionRepository
                    .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(
                            assessmentId, userId);
            Map<Long, AssessmentSubmission> latestPerQuestion = new LinkedHashMap<>();
            for (AssessmentSubmission sub : submissions) {
                latestPerQuestion.putIfAbsent(sub.getQuestion().getQuestionId(), sub);
            }

            double totalScore = 0.0;
            for (AssessmentSubmission sub : latestPerQuestion.values()) {
                totalScore += sub.getScore() != null ? sub.getScore() : 0.0;
            }
            double maxScore = latestPerQuestion.isEmpty() ? 0.0 : latestPerQuestion.size() * 100.0;
            double percentage = maxScore > 0 ? (totalScore / maxScore) * 100.0 : 0.0;

            long existingAttempts = resultRepository
                    .countByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId);

            AssessmentResult result = AssessmentResult.builder()
                    .assessment(assessment)
                    .student(student)
                    .attemptNumber((int) existingAttempts + 1)
                    .totalScore(totalScore)
                    .maxScore(maxScore)
                    .percentage(percentage)
                    .codeReviewEligible(percentage >= 90)
                    .published(assessment.getResultVisibility() == Assessment.ResultVisibility.IMMEDIATE)
                    .build();
            resultRepository.save(result);
        }
    }

    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void cleanupExpiredSlotBookings() {
        LocalDate today = LocalDate.now();
        LocalTime now = LocalTime.now();
        Set<Long> affectedAssessmentIds = new HashSet<>();

        // 1) Overdue active slots: keep as COMPLETED when the student has a result
        //    (exam history), otherwise drop the no-show so the slot frees up.
        List<AssessmentSlot> overdueActive = slotRepository
                .findByStatusInAndSlotDateBefore(ACTIVE_SLOT_STATUSES, today);
        overdueActive.addAll(slotRepository
                .findByStatusInAndSlotDateAndSlotTimeBefore(ACTIVE_SLOT_STATUSES, today, now));

        for (AssessmentSlot slot : overdueActive) {
            Long assessmentId = slot.getAssessment().getAssessmentId();
            Integer studentId = slot.getStudent().getUserId();
            affectedAssessmentIds.add(assessmentId);
            boolean hasResult = resultRepository
                    .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, studentId)
                    .isPresent();
            if (hasResult) {
                slot.setStatus(AssessmentSlot.SlotStatus.COMPLETED);
                slotRepository.save(slot);
            } else {
                slotRepository.delete(slot);
            }
        }

        // 2) Drop CANCELLED rows whose window already passed — they are stale history
        //    that would otherwise lock the (date, slotIndex) combination forever.
        List<AssessmentSlot> staleCancelled = slotRepository
                .findByStatusInAndSlotDateBefore(
                        List.of(AssessmentSlot.SlotStatus.CANCELLED), today);
        staleCancelled.addAll(slotRepository
                .findByStatusInAndSlotDateAndSlotTimeBefore(
                        List.of(AssessmentSlot.SlotStatus.CANCELLED), today, now));
        if (!staleCancelled.isEmpty()) {
            staleCancelled.forEach(s -> affectedAssessmentIds.add(s.getAssessment().getAssessmentId()));
            slotRepository.deleteAll(staleCancelled);
        }

        for (Long assessmentId : affectedAssessmentIds) {
            Assessment assessment = getAssessmentById(assessmentId);
            assessment.setBookedSlots((int) slotRepository
                    .countByAssessment_AssessmentIdAndStatusIn(assessmentId, ACTIVE_SLOT_STATUSES));
            assessmentRepository.save(assessment);
        }
    }

    // ─── Code Run (visible test cases only) ──────────────────────

    public AssessmentCodeRunResponse runCode(AssessmentCodeSubmitRequest request) {
        if (request.getAssessmentId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "assessmentId is required to run code");
        }
        Assessment assessment = getAssessmentById(request.getAssessmentId());
        AssessmentQuestion question = questionRepository.findById(request.getQuestionId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));

        // The question must belong to the assessment the caller claims to be working on,
        // so a candidate cannot run a question from a different assessment via /run.
        boolean belongs = question.getAssessment() != null
                && question.getAssessment().getAssessmentId().equals(request.getAssessmentId());
        if (!belongs) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "The question does not belong to the given assessment");
        }

        // Hard-gate the slot window for /run too (mirrors submitCode), so direct calls
        // cannot run code once the exam slot has ended.
        if (request.getUserId() != null) {
            enforceSlotTimeOrProctoring(assessment, request.getUserId());
        }

        List<AssessmentTestCase> visibleTests = testCaseRepository
                .findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(question.getQuestionId(), false);

        return executeAgainstTestCases(request.getSourceCode(), request.getLanguage(), visibleTests, false);
    }

    // ─── Code Submit (all test cases) ────────────────────────────

    @Transactional
    public AssessmentCodeRunResponse submitCode(AssessmentCodeSubmitRequest request) {
        // Serialize runs per (assessment, question, student): a double-click on Run or
        // Submit while a run is in-flight must not compile/execute twice concurrently
        // or interleave submission writes.
        Object submitLock = SUBMIT_LOCKS.computeIfAbsent(
                request.getAssessmentId() + ":" + request.getQuestionId() + ":" + request.getUserId(),
                k -> new Object());
        synchronized (submitLock) {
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
    }

    // ─── Finish Assessment ───────────────────────────────────────

    @Transactional
    public AssessmentResultResponse finishAssessment(Long assessmentId, Integer userId) {
        Assessment assessment = getAssessmentById(assessmentId);
        User student = userRepository.findById(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));

        enforceSlotTimeOrProctoring(assessment, userId);

        // Serialize finish per (assessment, student) so a double-submit (manual + auto
        // time-up, or a double-click) can only ever create ONE result for this attempt.
        Object finishLock = FINISH_LOCKS.computeIfAbsent(assessmentId + ":" + userId, k -> new Object());
        synchronized (finishLock) {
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

        // Attempt limit enforcement
        Integer attemptLimit = assessment.getAttemptLimit();
        long existingAttempts = resultRepository
                .countByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId);
        if (attemptLimit != null && existingAttempts >= attemptLimit) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Attempt limit reached. You have used all " + attemptLimit + " allowed attempt(s).");
        }

        // Mark slot as completed
        slotRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByBookedAtDesc(assessmentId, userId)
                .ifPresent(slot -> {
                    slot.setStatus(AssessmentSlot.SlotStatus.COMPLETED);
                    slotRepository.save(slot);
                    // COMPLETED is excluded from ACTIVE_SLOT_STATUSES, so re-sync the
                    // counter here or assessment.bookedSlots over-counts until a later
                    // cleanup/delete/rebook path happens to resync it.
                    assessment.setBookedSlots((int) slotRepository
                            .countByAssessment_AssessmentIdAndStatusIn(assessmentId, ACTIVE_SLOT_STATUSES));
                });

        AssessmentResult result = AssessmentResult.builder()
                .assessment(assessment)
                .student(student)
                .attemptNumber((int) existingAttempts + 1)
                .published(assessment.getResultVisibility() == Assessment.ResultVisibility.IMMEDIATE)
                .build();

        result.setTotalScore(totalScore);
        result.setMaxScore(maxScore);
        result.setPercentage(percentage);
        result.setCodeReviewEligible(codeReviewEligible);
        resultRepository.save(result);

        // Automatically mark the course enrollment complete when the student
        // passes the assessment (Module → Quiz → Assessment → Unlock next).
        boolean passed = percentage >= (assessment.getPassMarks() != null ? assessment.getPassMarks() : 100);
        if (passed) {
            courseEnrollmentRepository
                    .findByCourse_CourseIdAndStudent_UserId(assessment.getCourse().getCourseId(), userId)
                    .ifPresent(enrollment -> {
                        if (!Boolean.TRUE.equals(enrollment.getCompleted())) {
                            enrollment.setCompleted(true);
                            enrollment.setCompletedAt(LocalDateTime.now());
                            courseEnrollmentRepository.save(enrollment);
                        }
                    });
        }

        return buildResultResponse(result, assessment, details);
        }
    }

    private AssessmentResultResponse buildResultResponse(AssessmentResult result, Assessment assessment) {
        return buildResultResponse(result, assessment, null);
    }

    private AssessmentResultResponse buildResultResponse(AssessmentResult result, Assessment assessment,
            List<AssessmentResultResponse.QuestionSubmissionDetail> details) {
        AssessmentResultResponse.ExecutionSummary executionSummary =
                buildExecutionSummary(details);

        boolean passed = result.getPercentage() >= (assessment.getPassMarks() != null
                ? assessment.getPassMarks() : 100);

        return AssessmentResultResponse.builder()
                .resultId(result.getResultId())
                .assessmentId(assessment.getAssessmentId())
                .assessmentTitle(assessment.getTitle())
                .totalScore(result.getTotalScore())
                .maxScore(result.getMaxScore())
                .percentage(result.getPercentage())
                .passed(passed)
                .passMarks(assessment.getPassMarks())
                .attemptNumber(result.getAttemptNumber())
                .attemptLimit(assessment.getAttemptLimit())
                .resultVisibility(assessment.getResultVisibility().name())
                .published(result.getPublished())
                .codeReviewEligible(result.getCodeReviewEligible())
                .reviewStatus(result.getReviewStatus().name())
                .instructorFeedback(result.getInstructorFeedback())
                .completedAt(result.getCompletedAt())
                .executionSummary(executionSummary)
                .questionDetails(details)
                .build();
    }

    private AssessmentResultResponse.ExecutionSummary buildExecutionSummary(
            List<AssessmentResultResponse.QuestionSubmissionDetail> details) {
        if (details == null) return null;
        int totalQuestions = details.size();
        int fullyPassed = 0;
        int partiallyPassed = 0;
        int failed = 0;
        int totalTestCases = 0;
        int passedTestCases = 0;
        for (var d : details) {
            totalTestCases += d.getTotalTestCases() != null ? d.getTotalTestCases() : 0;
            passedTestCases += d.getTotalPassed() != null ? d.getTotalPassed() : 0;
            if ("PASSED".equals(d.getStatus())) fullyPassed++;
            else if ("PARTIAL".equals(d.getStatus())) partiallyPassed++;
            else failed++;
        }
        double accuracy = totalTestCases > 0 ? ((double) passedTestCases / totalTestCases) * 100 : 0;
        return AssessmentResultResponse.ExecutionSummary.builder()
                .totalQuestions(totalQuestions)
                .answeredQuestions(totalQuestions)
                .totalTestCases(totalTestCases)
                .passedTestCases(passedTestCases)
                .fullyPassed(fullyPassed)
                .partiallyPassed(partiallyPassed)
                .failed(failed)
                .accuracyPercent(Math.round(accuracy * 100.0) / 100.0)
                .build();
    }

    // ─── Results ─────────────────────────────────────────────────

    public AssessmentResultResponse getResult(Long assessmentId, Integer userId) {
        AssessmentResult result = resultRepository
            .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));

        Assessment assessment = result.getAssessment();

        // Delayed-release gating: the result only appears to the student once the
        // instructor publishes it (MANUAL visibility) — otherwise it's IMMEDIATE.
        if (assessment.getResultVisibility() == Assessment.ResultVisibility.MANUAL
                && !Boolean.TRUE.equals(result.getPublished())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Your result has not been published yet. Please check back later.");
        }

        List<AssessmentSubmission> submissions = submissionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(assessmentId, userId);

        Map<Long, AssessmentSubmission> latest = new LinkedHashMap<>();
        for (AssessmentSubmission sub : submissions) {
            latest.putIfAbsent(sub.getQuestion().getQuestionId(), sub);
        }

        List<AssessmentResultResponse.QuestionSubmissionDetail> details = latest.values().stream()
                .map(sub -> AssessmentResultResponse.QuestionSubmissionDetail.builder()
                        .questionId(sub.getQuestion().getQuestionId())
                        .questionTitle(sub.getQuestion().getTitle())
                        .difficulty(sub.getQuestion().getDifficulty().name())
                        .sourceCode(Boolean.TRUE.equals(assessment.getShowDetailedResult()) ? sub.getSourceCode() : null)
                        .language(sub.getLanguage())
                        .totalTestCases(sub.getTotalTestCases())
                        .totalPassed(sub.getTotalPassed())
                        .score(Boolean.TRUE.equals(assessment.getShowDetailedResult()) ? sub.getScore() : null)
                        .status(sub.getStatus().name())
                        .build())
            .toList();

        Long durationSeconds = null;
        ProctoringDetailsDto proctoring = null;
        if (Boolean.TRUE.equals(assessment.getShowProctoringInfo())) {
            proctoring = proctoringService.getStudentProctoringDetails(assessmentId, userId);
            if (proctoring != null) durationSeconds = proctoring.getDurationSeconds();
        }

        AssessmentResultResponse response = buildResultResponse(result, assessment, details);
        response.setProctoring(proctoring);
        response.setDurationSeconds(durationSeconds);
        return response;
    }

    // ─── Instructor Report ────────────────────────────────────────

    /**
     * Builds the instructor-facing report for a single student's attempt on an
     * assessment: result summary, per-question submissions with expected outputs,
     * proctoring session details and violations (with captured evidence).
     */
    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyAuthority('ASSESSMENT_REVIEW','COURSE_EDIT','COURSE_CREATE')")
    public AssessmentReportResponse getStudentReport(Long assessmentId, Integer studentId, String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);

        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        User student = userRepository.findById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));

        AssessmentResult result = resultRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, studentId)
                .orElse(null);

        List<AssessmentSubmission> submissions = submissionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(assessmentId, studentId);

        Map<Long, AssessmentSubmission> latestSubmissions = new LinkedHashMap<>();
        for (AssessmentSubmission sub : submissions) {
            latestSubmissions.putIfAbsent(sub.getQuestion().getQuestionId(), sub);
        }

        // Report shows ONLY the questions that were assigned to this student
        // (randomized selection when "Randomize Questions" is enabled), so the
        // report is scoped to what the student actually received.
        List<AssessmentQuestion> questions = getAssignedQuestions(assessmentId, studentId);
        boolean showDetailedResult = Boolean.TRUE.equals(assessment.getShowDetailedResult());

        List<AssessmentReportResponse.ReportQuestionDetail> questionDetails = new ArrayList<>();
        for (AssessmentQuestion question : questions) {
            AssessmentReportResponse.ReportQuestionDetail.ReportQuestionDetailBuilder detail =
                    AssessmentReportResponse.ReportQuestionDetail.builder()
                            .questionId(question.getQuestionId())
                            .questionTitle(question.getTitle())
                            .difficulty(question.getDifficulty().name())
                            .description(question.getDescription())
                            .inputFormat(question.getInputFormat())
                            .outputFormat(question.getOutputFormat())
                            .constraints(question.getConstraints())
                            .sampleInput(question.getSampleInput())
                            .sampleOutput(question.getSampleOutput())
                            .starterCode(question.getStarterCode());

            List<AssessmentReportResponse.ExpectedTestCase> expectedTestCases = testCaseRepository
                    .findByQuestion_QuestionIdOrderByTestCaseOrderAsc(question.getQuestionId())
                    .stream()
                    .map(tc -> AssessmentReportResponse.ExpectedTestCase.builder()
                            .testCaseId(tc.getTestCaseId())
                            .input(tc.getInput())
                            .expectedOutput(tc.getExpectedOutput())
                            .hidden(tc.getIsHidden())
                            .testCaseOrder(tc.getTestCaseOrder())
                            .build())
                    .toList();
            detail.expectedTestCases(expectedTestCases);

            AssessmentSubmission sub = latestSubmissions.get(question.getQuestionId());
            if (sub != null) {
                detail.submissionId(sub.getSubmissionId())
                        .sourceCode(showDetailedResult ? sub.getSourceCode() : null)
                        .language(sub.getLanguage())
                        .visibleTestsPassed(sub.getVisibleTestsPassed())
                        .hiddenTestsPassed(sub.getHiddenTestsPassed())
                        .totalTestCases(sub.getTotalTestCases())
                        .totalPassed(sub.getTotalPassed())
                        .score(showDetailedResult ? sub.getScore() : null)
                        .status(sub.getStatus().name())
                        .output(sub.getOutput())
                        .error(sub.getError())
                        .submittedAt(sub.getSubmittedAt());
            }

            questionDetails.add(detail.build());
        }

        ProctoringDetailsDto proctoring = Boolean.TRUE.equals(assessment.getShowProctoringInfo())
                ? proctoringService.getStudentProctoringDetails(assessmentId, studentId)
                : null;

        AssessmentResultResponse resultResponse = null;
        if (result != null) {
            List<AssessmentResultResponse.QuestionSubmissionDetail> detailList = latestSubmissions.values().stream()
                    .map(sub -> AssessmentResultResponse.QuestionSubmissionDetail.builder()
                            .questionId(sub.getQuestion().getQuestionId())
                            .questionTitle(sub.getQuestion().getTitle())
                            .difficulty(sub.getQuestion().getDifficulty().name())
                            .sourceCode(showDetailedResult ? sub.getSourceCode() : null)
                            .language(sub.getLanguage())
                            .totalTestCases(sub.getTotalTestCases())
                            .totalPassed(sub.getTotalPassed())
                            .score(showDetailedResult ? sub.getScore() : null)
                            .status(sub.getStatus().name())
                            .build())
                    .toList();
            resultResponse = buildResultResponse(result, assessment, detailList);
            resultResponse.setDurationSeconds(proctoring != null ? proctoring.getDurationSeconds() : null);
        }

        return AssessmentReportResponse.builder()
                .assessmentId(assessment.getAssessmentId())
                .assessmentTitle(assessment.getTitle())
                .assessmentDescription(assessment.getDescription())
                .courseTitle(assessment.getCourse() != null ? assessment.getCourse().getTitle() : null)
                .assessmentStatus(assessment.getStatus().name())
                .scheduledAt(assessment.getScheduledAt())
                .durationMinutes(assessment.getDurationMinutes())
                .venue(assessment.getVenue())
                .passMarks(assessment.getPassMarks())
                .attemptLimit(assessment.getAttemptLimit())
                .resultVisibility(assessment.getResultVisibility().name())
                .studentId(student.getUserId())
                .studentName(student.getFullName())
                .studentEmail(student.getEmail())
                .rollNumber(student.getRollNumber())
                .department(student.getDepartment())
                .program(student.getProgram())
                .year(student.getYear())
                .semester(student.getSemester())
                .avatarUrl(student.getAvatarUrl())
                .result(resultResponse)
                .proctoring(proctoring)
                .questions(questionDetails)
                .build();
    }

    public List<AssessmentResult> getStudentResults(Integer userId) {
        return resultRepository.findByStudent_UserIdOrderByCompletedAtDesc(userId);
    }

    public boolean hasCompletedAttempt(Long assessmentId, Integer userId) {
        Assessment assessment = assessmentRepository.findById(assessmentId).orElse(null);
        if (assessment == null || assessment.getAttemptLimit() == null || assessment.getAttemptLimit() < 1) {
            // No finite attempt limit configured => unlimited attempts allowed.
            return false;
        }
        return resultRepository
                .countByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId) >= assessment.getAttemptLimit();
    }

    @PreAuthorize("hasAuthority('ASSESSMENT_REVIEW')")
    public List<AssessmentResult> getAssessmentResults(Long assessmentId, String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        return resultRepository.findByAssessment_AssessmentIdOrderByPercentageDesc(assessmentId);
    }

    // ─── Result Settings (Instructor) ─────────────────────────────

    public AssessmentResultSettingsResponse getResultSettings(Long assessmentId) {
        Assessment assessment = getAssessmentById(assessmentId);
        return buildResultSettings(assessment);
    }

    public AssessmentResultSettingsResponse getOwnedResultSettings(Long assessmentId, String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        return getResultSettings(assessmentId);
    }

    private AssessmentResultSettingsResponse buildResultSettings(Assessment assessment) {
        Long assessmentId = assessment.getAssessmentId();
        return AssessmentResultSettingsResponse.builder()
                .assessmentId(assessmentId)
                .passMarks(assessment.getPassMarks())
                .attemptLimit(assessment.getAttemptLimit())
                .resultVisibility(assessment.getResultVisibility().name())
                .showProctoringInfo(assessment.getShowProctoringInfo())
                .showDetailedResult(assessment.getShowDetailedResult())
                .build();
    }

    @Transactional
    @PreAuthorize("hasAuthority('COURSE_EDIT')")
    public AssessmentResultSettingsResponse updateResultSettings(Long assessmentId,
            AssessmentResultSettingsRequest request, String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = getAssessmentById(assessmentId);

        if (request.getPassMarks() != null) {
            if (request.getPassMarks() < 0 || request.getPassMarks() > 100) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pass marks must be between 0 and 100");
            }
            assessment.setPassMarks(request.getPassMarks());
        }
        if (request.getAttemptLimit() != null) {
            if (request.getAttemptLimit() < 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attempt limit must be at least 1");
            }
            assessment.setAttemptLimit(request.getAttemptLimit());
        }
        if (request.getResultVisibility() != null) {
            assessment.setResultVisibility(parseResultVisibility(request.getResultVisibility()));
        }
        if (request.getShowProctoringInfo() != null)
            assessment.setShowProctoringInfo(request.getShowProctoringInfo());
        if (request.getShowDetailedResult() != null)
            assessment.setShowDetailedResult(request.getShowDetailedResult());

        assessmentRepository.save(assessment);
        return getResultSettings(assessmentId);
    }

    @Transactional
    @PreAuthorize("hasAuthority('COURSE_EDIT')")
    public AssessmentResult publishStudentResult(Long assessmentId, Integer studentId, Boolean published,
            String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        AssessmentResult result = resultRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));
        result.setPublished(published != null && published);
        return resultRepository.save(result);
    }

    // ─── Code Review ─────────────────────────────────────────────

    @Transactional
    public AssessmentResult submitCodeReviewRequest(Long resultId, String studentEmail, String studentComment) {
        AssessmentResult result = resultRepository.findById(resultId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));

        if (result.getStudent() == null || !studentEmail.equalsIgnoreCase(result.getStudent().getEmail())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only request a review on your own result");
        }

        if (!result.getCodeReviewEligible()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Score must be >= 90% for code review");
        }

        result.setStudentComment(studentComment);
        result.setReviewStatus(AssessmentResult.ReviewStatus.REVIEW_REQUESTED);
        return resultRepository.save(result);
    }

    @Transactional
    @PreAuthorize("hasAuthority('ASSESSMENT_REVIEW')")
    public AssessmentResult submitInstructorFeedback(Long resultId, String feedback, String instructorEmail) {
        AssessmentResult result = resultRepository.findById(resultId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));

        authorizationPolicyService.assertAssessmentOwner(
                result.getAssessment().getAssessmentId(), instructorEmail);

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
        // Read-only: must not persist a default policy (avoid write-on-read).
        Assessment assessment = getAssessmentById(assessmentId);
        ProctoringPolicy policy = proctoringPolicyRepository
                .findByAssessment_AssessmentId(assessmentId)
                .orElse(buildDefaultPolicy());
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
                    ProctoringPolicy policy = buildDefaultPolicy();
                    policy.setAssessment(assessment);
                    assessment.setProctoringPolicy(policy);
                    return proctoringPolicyRepository.save(policy);
                });
    }

    /** Builds a detached default proctoring policy (used by read-only previews without persisting). */
    private ProctoringPolicy buildDefaultPolicy() {
        return ProctoringPolicy.builder()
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
        String maxCpuTime = null;
        String maxMemory = null;

        // Cap the number of remote executions per request so a single submit cannot
        // bombard Judge0 with one HTTP call per test case (DoS / resource burn).
        int maxTests = maxTestsPerExecution > 0 ? maxTestsPerExecution : testCases.size();
        int executed = 0;

        for (AssessmentTestCase tc : testCases) {
            if (executed >= maxTests) {
                AssessmentCodeRunResponse.TestCaseResult skipped = AssessmentCodeRunResponse.TestCaseResult.builder()
                        .testCaseId(tc.getTestCaseId())
                        .testCaseOrder(tc.getTestCaseOrder())
                        .isHidden(tc.getIsHidden())
                        .passed(false)
                        .expectedOutput(tc.getIsHidden() && !includeHidden ? "Hidden" : tc.getExpectedOutput())
                        .actualOutput("")
                        .build();
                results.add(skipped);
                continue;
            }
            executed++;

            CodeExecutionRequest execReq = new CodeExecutionRequest();
            execReq.setSourceCode(sourceCode);
            execReq.setLanguage(language);
            execReq.setStdin(tc.getInput());

            CodeExecutionResponse execResp = judge0Service.executeCode(execReq, null);

            String actualOutput = execResp.getOutput() != null ? execResp.getOutput().trim() : "";
            String expectedOutput = tc.getExpectedOutput() != null ? tc.getExpectedOutput().trim() : "";
            boolean testPassed = actualOutput.equals(expectedOutput);

            if (testPassed)
                passed++;
            lastOutput = actualOutput;
            if (execResp.getError() != null)
                lastError = execResp.getError();

            maxCpuTime = pickMaxNumeric(maxCpuTime, execResp.getCpuTime());
            maxMemory = pickMaxNumeric(maxMemory, execResp.getMemory());

            AssessmentCodeRunResponse.TestCaseResult tcResult = AssessmentCodeRunResponse.TestCaseResult.builder()
                    .testCaseId(tc.getTestCaseId())
                    .testCaseOrder(tc.getTestCaseOrder())
                    .isHidden(tc.getIsHidden())
                    .passed(testPassed)
                    .expectedOutput(tc.getIsHidden() && !includeHidden ? "Hidden" : expectedOutput)
                    .actualOutput(actualOutput)
                    .cpuTime(execResp.getCpuTime())
                    .memory(execResp.getMemory())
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
                .cpuTime(maxCpuTime)
                .memory(maxMemory)
                .build();
    }

    /** Returns the numerically larger of two String numbers (e.g. "0.05", "8127"). */
    private String pickMaxNumeric(String current, String candidate) {
        if (candidate == null || candidate.isBlank()) return current;
        if (current == null || current.isBlank()) return candidate;
        try {
            double cur = Double.parseDouble(current.trim());
            double cand = Double.parseDouble(candidate.trim());
            return cand > cur ? candidate : current;
        } catch (NumberFormatException e) {
            return current;
        }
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
        int slotCount = effectiveSlotCount(assessment);
        if (slotIndex < 1 || slotIndex > slotCount) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "slotIndex must be between 1 and " + slotCount);
        }
        LocalTime slotTime = resolveSlotTime(assessment, slotIndex);
        LocalTime slotEnd = slotTime.plusMinutes(effectiveSlotMinutes(assessment));
        if (slotEnd.isBefore(slotTime) || slotEnd.equals(slotTime)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Selected slot crosses midnight and is not available");
        }
        LocalDate today = LocalDate.now();
        if (slotDate.isBefore(today)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot book a slot in the past");
        }
        if (slotDate.equals(today)) {
            if (slotEnd.isBefore(LocalTime.now())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected slot time has already passed");
            }
        }
    }

    private LocalTime resolveSlotTime(Assessment assessment, Integer slotIndex) {
        int startHour = assessment.getSlotStartHour() != null ? assessment.getSlotStartHour() : 9;
        return LocalTime.of(startHour, 0).plusHours(slotIndex - 1L);
    }

    private int effectiveSlotCount(Assessment assessment) {
        int start = assessment.getSlotStartHour() != null ? assessment.getSlotStartHour() : 9;
        int end = assessment.getSlotEndHour() != null ? assessment.getSlotEndHour() : 18;
        return Math.max(1, end - start);
    }

    private int effectiveSlotMinutes(Assessment assessment) {
        return assessment.getDurationMinutes() != null && assessment.getDurationMinutes() > 0
                ? assessment.getDurationMinutes()
                : 60;
    }

    private void enforceSlotTimeOrProctoring(Assessment assessment, Integer userId) {
        List<AssessmentSlot.SlotStatus> activeStatuses = List.of(
                AssessmentSlot.SlotStatus.BOOKED,
                AssessmentSlot.SlotStatus.CONFIRMED,
                AssessmentSlot.SlotStatus.IN_PROGRESS);
        // No active booking today => nothing to enforce (seat not reserved yet).
        AssessmentSlot slot = slotRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdAndSlotDateAndStatusIn(
                        assessment.getAssessmentId(), userId, LocalDate.now(), activeStatuses)
                .orElse(null);
        if (slot == null || assessment.getSlotStartHour() == null) {
            return;
        }
        LocalTime slotEnd = slot.getSlotTime().plusMinutes(effectiveSlotMinutes(assessment));
        boolean wrapsMidnight = slotEnd.isBefore(slot.getSlotTime()) || slotEnd.equals(slot.getSlotTime());
        if (!wrapsMidnight && LocalTime.now().isAfter(slotEnd)) {
            slot.setStatus(AssessmentSlot.SlotStatus.COMPLETED);
            slotRepository.save(slot);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Exam slot has ended. Submission is closed.");
        }
    }
}
