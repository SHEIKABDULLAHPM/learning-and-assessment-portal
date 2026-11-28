package com.miniprojects.learnandassessportal.service;

import java.util.concurrent.CompletableFuture;
import java.util.Objects;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.AssessmentCodeRunResponse;
import com.miniprojects.learnandassessportal.dto.AssessmentCodeSubmitRequest;
import com.miniprojects.learnandassessportal.dto.AssessmentQuestionRequest;
import com.miniprojects.learnandassessportal.dto.AssessmentReportResponse;
import com.miniprojects.learnandassessportal.dto.QuestionAnalysisResponse;
import com.miniprojects.learnandassessportal.dto.AssessmentResultResponse;
import com.miniprojects.learnandassessportal.dto.SectionProgressResponse;
import com.miniprojects.learnandassessportal.dto.QuestionResponse;
import com.miniprojects.learnandassessportal.dto.AssessmentResultSettingsRequest;
import com.miniprojects.learnandassessportal.dto.AssessmentResultSettingsResponse;
import com.miniprojects.learnandassessportal.dto.CategoryCriteriaRequest;
import com.miniprojects.learnandassessportal.dto.CategoryCriteriaResponse;
import com.miniprojects.learnandassessportal.dto.CategoryResult;
import com.miniprojects.learnandassessportal.dto.CodeExecutionRequest;
import com.miniprojects.learnandassessportal.dto.CodeExecutionResponse;
import com.miniprojects.learnandassessportal.dto.CreateAssessmentRequest;
import com.miniprojects.learnandassessportal.dto.ProctoringDetailsDto;
import com.miniprojects.learnandassessportal.dto.ProctoringPolicyRequest;
import com.miniprojects.learnandassessportal.dto.ReviewableSubmissionResponse;
import com.miniprojects.learnandassessportal.dto.StudentResultStatusResponse;
import com.miniprojects.learnandassessportal.dto.StudentAttemptHistoryResponse;
import com.miniprojects.learnandassessportal.dto.TestCaseRequest;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.model.AssessmentCategoryCriteria;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.AssessmentSubmission;
import com.miniprojects.learnandassessportal.model.ExecutionJob;
import com.miniprojects.learnandassessportal.model.AssessmentTestCase;
import com.miniprojects.learnandassessportal.model.AssessmentType;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.TimeExtension;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.model.ProctoringPolicy;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.Quiz;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AllocationEligibilityRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentCategoryRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentCategoryCriteriaRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionProgressRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotEligibilityRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotRepository;
import com.miniprojects.learnandassessportal.repository.LevelProgressRepository;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.LevelProgress;
import com.miniprojects.learnandassessportal.model.StudentLevelStatusHistory;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentTestCaseRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentTypeRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.ExecutionJobRepository;
import com.miniprojects.learnandassessportal.repository.InstructorTypeAssignmentRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringPolicyRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.TimeExtensionRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import com.miniprojects.learnandassessportal.util.QuestionFormatResolver;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.hibernate.Hibernate;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class AssessmentService {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AssessmentService.class);
    private static final String VENUE_ONLINE = "ONLINE";
    private static final String QUESTION_NOT_FOUND = "Question not found";
    private static final String STUDENT_NOT_FOUND = "Student not found";
    private static final String RESULT_NOT_FOUND = "Result not found";
    /**
     * Per-(student, assessment[, question]) mutual exclusion for the finish/submit
     * paths. These are STRIPED, not a keyed map: a {@code ConcurrentHashMap} that
     * only ever {@code computeIfAbsent}es grows for the lifetime of the JVM (one
     * entry per student × assessment × question, never removed, because removing a
     * key another thread is waiting on would break the mutual exclusion it exists
     * for). A fixed stripe array gives the same exclusion guarantee with a hard
     * memory ceiling.
     */
    static final int LOCK_STRIPES = 256;
    static final Object[] FINISH_LOCKS = createLockStripes();
    static final Object[] SUBMIT_LOCKS = createLockStripes();

    static Object[] createLockStripes() {
        Object[] stripes = new Object[LOCK_STRIPES];
        for (int i = 0; i < stripes.length; i++) {
            stripes[i] = new Object();
        }
        return stripes;
    }

    /** Stable stripe for a lock key: equal keys always get the same monitor. */
    static Object lockFor(Object[] stripes, String key) {
        return stripes[Math.floorMod(key.hashCode(), stripes.length)];
    }
    /**
     * Grace (seconds) past the slot end during which the final submission is still
     * accepted. The client's timer-based auto-submit fires the moment the countdown
     * hits zero — i.e. exactly at the window end — so a small skew must not strand
     * the student with a 403 after the attempt was already finalized server-side.
     */
    private static final long FINISH_GRACE_SECONDS = 300L;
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
    private static final Set<StudentBooking.BookingStatus> ACTIVE_BOOKING_STATUSES = Set.of(
            StudentBooking.BookingStatus.BOOKED, StudentBooking.BookingStatus.CONFIRMED,
            StudentBooking.BookingStatus.CHECKED_IN, StudentBooking.BookingStatus.IN_PROGRESS);
    /**
     * Attempt states that mean the exam is genuinely UNDER WAY right now.
     *
     * <p>Used by the Instructor "Slot Booked Students" view, which shows the booking
     * lifecycle rather than permanent assessment history.
     *
     * <p>Deliberately EXCLUDES {@code CREATED} and {@code ELIGIBLE}. Those are
     * pre-exam placeholders written when a booking was made: the student never opened the
     * exam ({@code startedAt} is null). Once the booking is swept, such an attempt is an
     * orphan placeholder for an exam that never happened, and listing it made
     * long-expired windows reappear in the active view. Only an attempt the student has
     * actually entered, or that is still being graded, counts as active.
     */
    private static final Set<AssessmentAttempt.AttemptStatus> IN_FLIGHT_BOOKED_ATTEMPT_STATUSES = Set.of(
            AssessmentAttempt.AttemptStatus.STARTED, AssessmentAttempt.AttemptStatus.IN_PROGRESS,
            AssessmentAttempt.AttemptStatus.SUBMITTED, AssessmentAttempt.AttemptStatus.EVALUATING);
    /** Matches marked-sheet outcome lines: "Q1 Passed", "Q2 Failed", "Q3 Partial" (with or without emoji). */
    private static final Pattern MARKED_SHEET_QUESTION_PATTERN = Pattern.compile("Q(\\d+)\\s+(Passed|Failed|Partial)");
    /** Matches structured per-question verifier lines: "CHECK|id|PASS|message". */
    private static final Pattern VERIFIER_CHECK_PATTERN = Pattern.compile("CHECK\\|([^|]+)\\|(PASS|FAIL)\\|(.*)");
    /** Matches an optional overall result override line: "RESULT|PASS" / "RESULT|FAIL". */
    private static final Pattern VERIFIER_RESULT_PATTERN = Pattern.compile("RESULT\\|(PASS|FAIL)");
    private final AssessmentRepository assessmentRepository;
    private final AssessmentQuestionRepository questionRepository;
    private final AssessmentTestCaseRepository testCaseRepository;
    private final StudentBookingRepository studentBookingRepository;
    private final AssessmentSubmissionRepository submissionRepository;
    private final AssessmentResultRepository resultRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final AssessmentSectionProgressRepository sectionProgressRepository;
    private final com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository attendanceRepository;
    private final com.miniprojects.learnandassessportal.repository.LegacyTableCleanupRepository legacyTableCleanupRepository;
    private final TimeExtensionRepository timeExtensionRepository;
    private final CourseRepository courseRepository;
    private final UserRepository userRepository;
    private final ProctoringPolicyRepository proctoringPolicyRepository;
    private final ProctoringSessionRepository proctoringSessionRepository;
    private final ProctoringViolationRepository proctoringViolationRepository;
    private final Judge0Service judge0Service;
    private final ObjectMapper objectMapper;
    private final SimpMessagingTemplate messagingTemplate;
    private final AssessmentCategoryRepository categoryRepository;
    private final AssessmentTypeRepository typeRepository;
    /**
     * Per-category passing criteria (Coding / MCQ / Linux …). Optional: under some unit
     * harnesses this collaborator is absent, so every use is null-guarded and an absent
     * repository simply means "no category gating configured".
     */
    private final AssessmentCategoryCriteriaRepository categoryCriteriaRepository;
    private final InstructorTypeAssignmentRepository instructorTypeAssignmentRepository;
    @Value(value="${judge0.max-tests-per-execution:100}")
    private int maxTestsPerExecution;
    private final AuthorizationPolicyService authorizationPolicyService;
    private final AuditLogService auditLogService;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final CourseLevelRepository courseLevelRepository;
    private final LevelProgressRepository levelProgressRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final ModuleRepository moduleRepository;
    private final LinuxEnvironmentService linuxEnvironmentService;
    private final ExecutionSchedulerService executionSchedulerService;
    private final ExecutionJobRepository executionJobRepository;
    private final ObjectProvider<ProctoringService> proctoringServiceProvider;
    private final ObjectProvider<LevelProgressionService> levelProgressionServiceProvider;
    private final ObjectProvider<StudentProgressionService> studentProgressionServiceProvider;
    /**
     * Bounded manual transaction used by the finish path: the 120s docker
     * marked-sheet evaluation must never hold a pooled connection, so only the
     * short DB commit runs inside a real transaction (see {@link #finishAssessment}).
     */
    private final ObjectProvider<TransactionTemplate> transactionTemplateProvider;
    private final AssessmentSectionRepository assessmentSectionRepository;
    private final AssessmentSectionProgressService sectionProgressService;
    private final AllocationEligibilityRepository allocationEligibilityRepository;
    private final BookingSlotEligibilityRepository bookingSlotEligibilityRepository;
    private final BookingSlotRepository bookingSlotRepository;
    private final AssessmentAttendanceService assessmentAttendanceService;
    /**
     * In-app notification inbox (STU-A09). Every emit here is best-effort: the
     * service swallows its own failures so publishing a result or issuing a verdict
     * can never be rolled back by a courtesy notification.
     */
    private final NotificationService notificationService;
    /** Configured post-slot notice window — the same clock the student's panel uses. */
    private final BookingNoticeService bookingNoticeService;
    /**
     * Opt-in blueprint-aware draw (Phase 6). Returns empty for a paper with no
     * {@code ACTIVE} blueprint, so every legacy draw path below stays untouched.
     */
    private final BlueprintDrawService blueprintDrawService;
    /**
     * Opt-in OBE attainment (Phase 7). A paper that is not OBE-configured writes no
     * snapshot row and reads back {@code NOT_CONFIGURED}, so legacy behaviour and
     * payloads are unchanged. Best-effort at grading time: derived reporting data can
     * never roll back a legitimate result.
     */
    private final AssessmentObeAttainmentService assessmentObeAttainmentService;
    private static final List<ProctoringSession.SessionStatus> POLICY_LOCK_STATUSES = List.of(ProctoringSession.SessionStatus.APPROVED, ProctoringSession.SessionStatus.IN_PROGRESS, ProctoringSession.SessionStatus.RECONNECTED);

    private Assessment.ResultVisibility parseResultVisibility(String value) {
        if (value == null || value.isBlank()) {
            return Assessment.ResultVisibility.IMMEDIATE;
        }
        try {
            return Assessment.ResultVisibility.valueOf(value.trim().toUpperCase());
        }
        catch (IllegalArgumentException e) {
            return Assessment.ResultVisibility.IMMEDIATE;
        }
    }

    private String actorRoleFor(String email) {
        return this.userRepository.findByEmail(email).map(u -> u.getRole().name()).orElse(null);
    }

    @Transactional
    @PreAuthorize(value="hasAnyAuthority('COURSE_CREATE','COURSE_EDIT')")
    public Assessment createAssessment(CreateAssessmentRequest request, String instructorEmail) {
        User instructor = this.authorizationPolicyService.requireUser(instructorEmail);
        this.authorizationPolicyService.assertInstructorOrAdmin(instructor);
        if (request.getCourseId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "courseId is required");
        }
        if (request.getScheduledAt() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "scheduledAt is required");
        }
        if (request.getDurationMinutes() == null || request.getDurationMinutes() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "durationMinutes must be a positive number");
        }
        // Legacy totalSlots/capacityPerSlot validation removed — booking capacity is now managed by venue allocations.
        // Validate scoring/config ranges at creation time, mirroring the update path
        // (updateResultSettings) so invalid state cannot be persisted through create.
        if (request.getPassMarks() != null && (request.getPassMarks() < 0 || request.getPassMarks() > 100)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pass marks must be between 0 and 100");
        }
        if (request.getNegativeMarking() != null && (request.getNegativeMarking() < 0 || request.getNegativeMarking() > 100)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Negative marking must be between 0 and 100");
        }
        if (request.getAttemptLimit() != null && request.getAttemptLimit() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attempt limit must be at least 1");
        }
        if (request.getQuestionCount() != null && request.getQuestionCount() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Question count must be at least 1");
        }
        if (request.getMarksPerQuestion() != null && request.getMarksPerQuestion() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Marks per question must be at least 1");
        }
        if (request.getPartialCredit() != null && request.getPartialCredit() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Partial credit cannot be negative");
        }
        Course course = (Course)this.courseRepository.findById(request.getCourseId()).orElseThrow(() -> new         ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
        // Authorise the body resource, not just the request shape: an instructor may only
        // create assessments inside a course they own (ADMIN keeps its bypass). Without
        // this, any instructor could inject a paper into another instructor's course.
        this.authorizationPolicyService.assertCourseOwner(course.getCourseId(), instructorEmail);
        // Associate the assessment with a level (level-wise flow). When a levelId is
        // provided it must belong to the same course, otherwise it is rejected.
        CourseLevel level = null;
        if (request.getLevelId() != null) {
            level = this.courseLevelRepository.findById(request.getLevelId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Level not found"));
            if (!level.getCourse().getCourseId().equals(course.getCourseId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Level does not belong to the selected course");
            }
        }
        AssessmentCategory category = null;
        if (request.getCategoryId() != null && !(category = (AssessmentCategory)this.categoryRepository.findById(request.getCategoryId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"))).getEnabled().booleanValue()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category is disabled");
        }
        AssessmentType type = null;
        if (request.getTypeId() != null) {
            type = (AssessmentType)this.typeRepository.findById(request.getTypeId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Type not found"));
            if (!type.getEnabled().booleanValue()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type is disabled");
            }
            if (category != null && !type.getCategory().getCategoryId().equals(category.getCategoryId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type does not belong to the selected category");
            }
            if (instructor.getRole() != User.Role.ADMIN && !this.instructorTypeAssignmentRepository.existsByUser_UserIdAndType_TypeId(instructor.getUserId(), type.getTypeId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not permitted to create assessments of this type. Contact your administrator.");
            }
        }
        String allowedCompilers = null;
        if (request.getAllowedCompilers() != null && !request.getAllowedCompilers().isBlank()) {
            allowedCompilers = Arrays.stream(request.getAllowedCompilers().split(",")).map(s -> s.trim()).map(s -> s.toLowerCase()).distinct().collect(Collectors.joining(","));
        }
        this.validateCompilersWithinType(type, allowedCompilers);
        // When an ADMIN creates an assessment, assign ownership to the course's
        // instructor (the actual content owner) rather than the admin who pressed
        // the button.  Instructors creating their own assessments keep themselves
        // as the owner.
        User assessmentInstructor;
        if (instructor.getRole() == User.Role.ADMIN && course.getInstructor() != null) {
            assessmentInstructor = course.getInstructor();
        } else {
            assessmentInstructor = instructor;
        }
        Assessment assessment = Assessment.builder().title(request.getTitle()).description(request.getDescription()).course(course).instructor(assessmentInstructor).category(category).type(type).allowedCompilers(allowedCompilers).scheduledAt(request.getScheduledAt()).durationMinutes(request.getDurationMinutes()).venue(VENUE_ONLINE).passMarks(request.getPassMarks() != null ? request.getPassMarks() : Assessment.DEFAULT_PASS_PERCENTAGE).negativeMarking(request.getNegativeMarking() != null ? request.getNegativeMarking() : 0).questionCount(request.getQuestionCount()).attemptLimit(request.getAttemptLimit()).resultVisibility(this.parseResultVisibility(request.getResultVisibility())).marksPerQuestion(request.getMarksPerQuestion()).partialCredit(request.getPartialCredit()).level(level).status(Assessment.AssessmentStatus.SCHEDULED).build();
        assessment = (Assessment)this.assessmentRepository.save(assessment);
        this.applyPolicyRequest(this.ensureDefaultProctoringPolicy(assessment), request.getProctoringPolicy());
        if (request.getQuestions() != null) {
            for (AssessmentQuestionRequest qReq : request.getQuestions()) {
                this.addQuestionToAssessment(assessment, qReq);
            }
        }
        // Ensure a default section exists for every new assessment (multi-section architecture).
        ensureDefaultSection(assessment);
        return this.assessmentRepository.findById(assessment.getAssessmentId()).orElse(assessment);
    }

    /**
     * Ensure an assessment has at least one default section.
     * Creates one if none exist (backward compat for existing single-section assessments).
     */
    private void ensureDefaultSection(Assessment assessment) {
        if (!assessmentSectionRepository.existsByAssessment_AssessmentId(assessment.getAssessmentId())) {
            AssessmentSection defaultSection = AssessmentSection.builder()
                    .assessment(assessment)
                    .title(assessment.getTitle())
                    .displayOrder(1)
                    .navigationMode(AssessmentSection.NavigationMode.FREE)
                    .enabled(true)
                    .build();
            assessmentSectionRepository.save(defaultSection);
        }
    }

    @Transactional(readOnly=true)
    public List<Assessment> getAllAssessments() {
        return this.stripHiddenTestCases(this.assessmentRepository.findAllByOrderByScheduledAtDesc());
    }

    @Transactional(readOnly=true)
    public List<Assessment> getAllAssessmentsFor(String email) {
        User caller = this.authorizationPolicyService.requireUser(email);
        if (caller.getRole() == User.Role.ADMIN) {
            return this.getAllAssessments();
        }
        return this.getAssessmentsByInstructor(email);
    }

    @Transactional(readOnly=true)
    public List<Assessment> getAssessmentsByInstructor(String instructorEmail) {
        return this.stripHiddenTestCases(this.assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(instructorEmail));
    }

    /**
     * The instructor's own assessments, optionally narrowed to a course and/or level.
     * The filter matches the assessment's own foreign keys (never a label) and only ever
     * narrows the instructor's list, so it can never widen who sees what. The unfiltered
     * form is the legacy behaviour and returns the same list as before.
     */
    @Transactional(readOnly=true)
    public List<Assessment> getAssessmentsByInstructor(String instructorEmail,
                                                       Integer courseId, Long levelId) {
        List<Assessment> own = this.getAssessmentsByInstructor(instructorEmail);
        if (courseId == null && levelId == null) {
            return own;
        }
        List<Assessment> filtered = new ArrayList<>();
        for (Assessment a : own) {
            if (courseId != null
                    && (a.getCourse() == null || !courseId.equals(a.getCourse().getCourseId()))) {
                continue;
            }
            if (levelId != null
                    && (a.getLevel() == null || !levelId.equals(a.getLevel().getLevelId()))) {
                continue;
            }
            filtered.add(a);
        }
        return filtered;
    }

    /**
     * The assessment-id set a monitoring read is allowed to show under a course and/or
     * level filter, or {@code null} when no filter is set (callers keep their legacy
     * unfiltered behaviour rather than intersecting with an empty set).
     *
     * <p>The base list follows the same ownership rule the caller's scope already used —
     * {@code scopeEmail == null} is the ADMIN/system-wide case, and a literal admin email
     * resolves the same way through {@link #getAllAssessmentsFor} — so a course/level
     * filter can only ever narrow what the caller could already see. Matching is done on
     * the assessment's own course/level foreign keys, never on a user-visible label.
     */
    @Transactional(readOnly=true)
    public java.util.Set<Long> resolveScopedAssessmentIds(String scopeEmail,
                                                          Integer courseId, Long levelId) {
        if (courseId == null && levelId == null) {
            return null;
        }
        java.util.Set<Long> ids = new java.util.HashSet<>();
        for (Assessment a : this.resolveScopedAssessments(scopeEmail, courseId, levelId)) {
            ids.add(a.getAssessmentId());
        }
        return ids;
    }

    /**
     * The assessments a monitoring read may show under a course and/or level filter —
     * the caller's whole visible scope when no filter is set, narrowed when one is.
     *
     * <p>Unlike {@link #resolveScopedAssessmentIds} this never returns null: callers
     * that must show something (the scoped results list, the scope policy aggregate)
     * always need a concrete list, and an empty scope simply has no rows.
     */
    @Transactional(readOnly=true)
    public List<Assessment> resolveScopedAssessments(String callerEmail,
                                                     Integer courseId, Long levelId) {
        List<Assessment> base = (callerEmail == null)
                ? this.getAllAssessments()
                : this.getAllAssessmentsFor(callerEmail);
        if (courseId == null && levelId == null) {
            return base;
        }
        List<Assessment> filtered = new ArrayList<>();
        for (Assessment a : base) {
            if (courseId != null
                    && (a.getCourse() == null || !courseId.equals(a.getCourse().getCourseId()))) {
                continue;
            }
            if (levelId != null
                    && (a.getLevel() == null || !levelId.equals(a.getLevel().getLevelId()))) {
                continue;
            }
            filtered.add(a);
        }
        return filtered;
    }

    /**
     * Per-student result rows for EVERY assessment inside a course/level scope, so a
     * Live Monitoring subsection can render one table instead of asking the operator to
     * pick a single assessment first.
     *
     * <p>Each row is produced by {@link #getAssessmentResultSummaries} — the same
     * builder the per-assessment results endpoint uses — so a scoped row is literally
     * the row that assessment's own screen shows: same scorer, same figures, same
     * section cards. The scope can only ever narrow which assessments contribute rows.
     *
     * <p>Ordered by completion, newest first, so the scope reads like a feed.
     */
    @Transactional(readOnly=true)
    public List<com.miniprojects.learnandassessportal.dto.AssessmentResultListItem>
            getScopedResultSummaries(String callerEmail, Integer courseId, Long levelId) {
        List<com.miniprojects.learnandassessportal.dto.AssessmentResultListItem> rows =
                new ArrayList<>();
        for (Assessment assessment : this.resolveScopedAssessments(callerEmail, courseId, levelId)) {
            rows.addAll(this.getAssessmentResultSummaries(assessment.getAssessmentId(), callerEmail));
        }
        rows.sort(Comparator.comparing(
                (com.miniprojects.learnandassessportal.dto.AssessmentResultListItem i) -> i.getCompletedAt(),
                Comparator.nullsLast(Comparator.reverseOrder())));
        return rows;
    }

    /**
     * Tri-state aggregate for a scope toggle: {@code TRUE} when every assessment in the
     * scope agrees it is on, {@code FALSE} when every one is off, {@code null} when the
     * scope is empty or mixed. A mixed scope must read as "mixed" — reporting {@code
     * FALSE} would render a half-enabled scope as fully disabled and the bulk write
     * would then silently turn the other half on.
     */
    private static Boolean triState(int on, int total) {
        if (total == 0) {
            return null;
        }
        if (on == 0) {
            return Boolean.FALSE;
        }
        return on == total ? Boolean.TRUE : null;
    }

    /**
     * Aggregate proctoring policy for a course/level scope: how many scoped assessments
     * have AI on/off, the tri-state toggle value ({@code true}/{@code false} when the
     * scope agrees, {@code null} when it is mixed), the same for the webcam/screen feed
     * flags, and the assessment ids so a client can subscribe to exactly the topics the
     * scope publishes on. Used by the monitoring header once the per-assessment
     * selector is gone.
     *
     * <p>Read-only: it never persists a default policy row (a GET must not write).
     */
    @Transactional(readOnly=true)
    public Map<String, Object> getScopeProctoringPolicy(String callerEmail,
                                                        Integer courseId, Long levelId) {
        List<Assessment> scope = this.resolveScopedAssessments(callerEmail, courseId, levelId);
        int aiOn = 0;
        int webcamOn = 0;
        int screenOn = 0;
        int locked = 0;
        List<Long> ids = new ArrayList<>();
        for (Assessment assessment : scope) {
            ids.add(assessment.getAssessmentId());
            ProctoringPolicy policy = this.proctoringPolicyRepository
                    .findByAssessment_AssessmentId(assessment.getAssessmentId())
                    .orElse(null);
            boolean ai = policy == null || !Boolean.FALSE.equals(policy.getAiProctoring());
            boolean webcam = policy == null || !Boolean.FALSE.equals(policy.getWebcamMonitoring());
            boolean screen = policy == null || !Boolean.FALSE.equals(policy.getScreenMonitoring());
            if (ai) aiOn++;
            if (webcam) webcamOn++;
            if (screen) screenOn++;
            if (this.hasPolicyLockingSession(assessment.getAssessmentId())) locked++;
        }
        int total = scope.size();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("assessmentCount", total);
        payload.put("assessmentIds", ids);
        payload.put("aiOnCount", aiOn);
        payload.put("aiOffCount", total - aiOn);
        payload.put("aiProctoring", triState(aiOn, total));
        payload.put("webcamOnCount", webcamOn);
        payload.put("webcamOffCount", total - webcamOn);
        payload.put("webcamMonitoring", triState(webcamOn, total));
        payload.put("screenOnCount", screenOn);
        payload.put("screenOffCount", total - screenOn);
        payload.put("screenMonitoring", triState(screenOn, total));
        payload.put("lockedCount", locked);
        payload.put("courseId", courseId);
        payload.put("levelId", levelId);
        return payload;
    }

    /**
     * Applies one (possibly partial) policy request to every assessment inside a
     * course/level scope — the write half of the scope toggle, so switching AI
     * monitoring on for a course is one call rather than one call per assessment.
     *
     * <p>Every assessment is re-checked for ownership and policy mutability inside
     * {@link #updateProctoringPolicy}, so a scope can never write outside the caller's
     * rights. A refused assessment (a mid-exam policy lock) is reported as skipped with
     * its reason instead of aborting the whole batch, and the response echoes which
     * ids actually changed so the client can refresh exactly those.
     */
    @Transactional
    public Map<String, Object> updateScopeProctoringPolicy(String callerEmail,
                                                           Integer courseId, Long levelId,
                                                           ProctoringPolicyRequest request) {
        List<Assessment> scope = this.resolveScopedAssessments(callerEmail, courseId, levelId);
        List<Long> updatedIds = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        for (Assessment assessment : scope) {
            try {
                this.updateProctoringPolicy(assessment.getAssessmentId(), request, callerEmail);
                updatedIds.add(assessment.getAssessmentId());
            } catch (ResponseStatusException ex) {
                skipped.add(assessment.getAssessmentId() + ": "
                        + (ex.getReason() != null ? ex.getReason() : ex.getMessage()));
            }
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("assessmentCount", scope.size());
        payload.put("updated", updatedIds.size());
        payload.put("updatedIds", updatedIds);
        payload.put("skipped", skipped.size());
        payload.put("skippedReasons", skipped);
        payload.put("courseId", courseId);
        payload.put("levelId", levelId);
        return payload;
    }

    @Transactional(readOnly=true)
    public Assessment getAssessmentById(Long assessmentId) {
        return (Assessment)this.assessmentRepository.findById(assessmentId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
    }

    @Transactional(readOnly=true)
    public Assessment getAssessmentForReader(Long assessmentId, String email) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        if (assessment.getCourse() != null) {
            this.authorizationPolicyService.assertCourseAccess(assessment.getCourse().getCourseId(), email);
        }
        // Force-initialise lazy associations while the session is still open,
        // so Jackson can serialize the response after the transaction ends.
        Hibernate.initialize(assessment.getLevel());
        if (assessment.getCategory() != null) Hibernate.initialize(assessment.getCategory());
        if (assessment.getType() != null) Hibernate.initialize(assessment.getType());
        return assessment;
    }

    @Transactional(readOnly=true)
    public void assertReadCourseAccess(Integer courseId, String email) {
        this.authorizationPolicyService.assertCourseAccess(courseId, email);
    }

    @Transactional(readOnly=true)
    public List<Assessment> getAvailableAssessments() {
        return this.stripHiddenTestCases(this.assessmentRepository.findByStatusOrderByScheduledAtAsc(Assessment.AssessmentStatus.SCHEDULED));
    }

    /**
     * The assessment catalogue as it applies to ONE caller.
     *
     * <p>A student's "available" assessments are the ones on their own curriculum. The
     * platform-wide list also contains other cohorts' papers — title, description, course,
     * level and scheduled time — which is not "available" to a student who is not enrolled
     * in that course. Staff keep the full operational view they need for planning.</p>
     *
     * <p>Metadata only: hidden test cases and answer keys are stripped either way (see
     * {@link #stripHiddenTestCases(List)}), so this narrows disclosure, not functionality.</p>
     */
    @Transactional(readOnly=true)
    public List<Assessment> getAvailableAssessments(String callerEmail) {
        List<Assessment> available = this.getAvailableAssessments();
        if (callerEmail == null || callerEmail.isBlank()) {
            return available;
        }
        User caller = this.authorizationPolicyService.requireUser(callerEmail);
        if (caller.getRole() != User.Role.STUDENT) {
            return available;
        }
        return available.stream()
                .filter(a -> a.getCourse() != null
                        && this.courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(
                                a.getCourse().getCourseId(), caller.getUserId()))
                .toList();
    }

    public Assessment getAssessmentByCourse(Integer courseId) {
        Assessment assessment = this.assessmentRepository.findFirstByCourse_CourseIdOrderByCreatedAtDesc(courseId).orElse(null);
        if (assessment != null) {
            Hibernate.initialize(assessment.getLevel());
            if (assessment.getCategory() != null) Hibernate.initialize(assessment.getCategory());
            if (assessment.getType() != null) Hibernate.initialize(assessment.getType());
        }
        return assessment;
    }

    @Transactional(readOnly=true)
    public Assessment getAssessmentByLevel(Long levelId) {
        Assessment assessment = this.assessmentRepository.findFirstByLevel_LevelIdOrderByCreatedAtDesc(levelId).orElse(null);
        if (assessment != null) {
            Hibernate.initialize(assessment.getLevel());
            if (assessment.getCategory() != null) Hibernate.initialize(assessment.getCategory());
            if (assessment.getType() != null) Hibernate.initialize(assessment.getType());
        }
        return assessment;
    }

    /**
     * Resolves the course an assessment belongs to, or refuses the request when the
     * assessment is not attached to any course.
     *
     * <p>A course-less assessment is a valid historical shape (it can be created
     * independently of a course), but every student write path below keys the
     * enrolment gate on the course id. Dereferencing {@code getCourse()} directly
     * there raised a bare NullPointerException, which the client saw as a 500
     * with no actionable message. Refusing with a 409 names the real cause and
     * leaves the write unperformed.
     */
    private Course requireAssessmentCourse(Assessment assessment) {
        Course course = assessment != null ? assessment.getCourse() : null;
        if (course == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This assessment is not attached to a course, so its enrolment gate cannot be evaluated.");
        }
        return course;
    }

    public List<Assessment> stripHiddenTestCases(List<Assessment> assessments) {
        if (assessments == null) {
            return null;
        }
        return assessments.stream().map(this::stripHiddenTestCases).collect(Collectors.toList());
    }

    public Assessment stripHiddenTestCases(Assessment a) {
        if (a == null) {
            return null;
        }
        ArrayList<AssessmentQuestion> sanitized = new ArrayList<AssessmentQuestion>();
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
                copy.setOptionsJson(q.getOptionsJson());
                copy.setCorrectAnswer(null);
                copy.setSectionName(effectiveSectionName(q));
                copy.setMultipleAnswer(q.getMultipleAnswer());
                String copyFmt = QuestionFormatResolver.fromQuestion(q);
                if (QuestionFormatResolver.CODING.equals(copyFmt)) {
                    copy.setQuestionType(null);
                } else {
                    copy.setQuestionType(q.getQuestionType());
                }
 
                // Section-effective marks: what the student/instructor is told this question
                // is worth must be the value the scorer actually applies.
                copy.setMarks(this.effectiveMarksOf(q));
                ArrayList<AssessmentTestCase> visible = new ArrayList<AssessmentTestCase>();
                if (q.getTestCases() != null) {
                    for (AssessmentTestCase tc : q.getTestCases()) {
                        if (Boolean.TRUE.equals(tc.getIsHidden())) continue;
                        visible.add(AssessmentTestCase.builder().testCaseId(tc.getTestCaseId()).input(tc.getInput()).expectedOutput(tc.getExpectedOutput()).isHidden(false).testCaseOrder(tc.getTestCaseOrder()).build());
                    }
                }
                copy.setTestCases(visible);
                sanitized.add(copy);
            }
        }
        // Force-initialise lazy associations before the copy so the detached
        // Assessment carries all required data for Jackson after the session closes.
        if (a.getCategory() != null) Hibernate.initialize(a.getCategory());
        if (a.getType() != null) Hibernate.initialize(a.getType());
        Hibernate.initialize(a.getLevel());
        // The proctoring policy is a LAZY @OneToOne. A proxy left uninitialised when the
        // session closes cannot be serialised ("No serializer found for ... ByteBuddyInterceptor"),
        // so force it here while a session is still available. Null on the no-session read
        // paths is a no-op because those entities are already fully initialised.
        if (a.getProctoringPolicy() != null) Hibernate.initialize(a.getProctoringPolicy());
        // Force-initialise sections if loaded.
        List<AssessmentSection> sectionsCopy = new ArrayList<>();
        if (a.getSections() != null) {
            for (AssessmentSection s : a.getSections()) {
                // Section category/type are LAZY too and are copied by reference below.
                if (s.getCategory() != null) Hibernate.initialize(s.getCategory());
                if (s.getType() != null) Hibernate.initialize(s.getType());
                sectionsCopy.add(AssessmentSection.builder()
                        .sectionId(s.getSectionId())
                        .assessment(null) // avoid circular ref
                        .title(s.getTitle())
                        .description(s.getDescription())
                        .category(s.getCategory())
                        .type(s.getType())
                        .displayOrder(s.getDisplayOrder())
                        .navigationMode(s.getNavigationMode())
                        .enabled(s.getEnabled())
                        .createdAt(s.getCreatedAt())
                        .updatedAt(s.getUpdatedAt())
                        // Per-section settings MUST be carried across, otherwise this
                        // sanitised copy silently reports every section as "unset" and the
                        // client cannot see the values it just saved. Keep these in step
                        // with SectionResponse.from() so the two shapes cannot drift.
                        .maxMarks(s.getMaxMarks())
                        .negativeMarking(s.getNegativeMarking())
                        .marksPerQuestion(s.getMarksPerQuestion())
                        .questionsPerAttempt(s.getQuestionsPerAttempt())
                        .timeLimitMinutes(s.getTimeLimitMinutes())
                        .passMarks(s.getPassMarks())
                        .questionRandomizationEnabled(s.getQuestionRandomizationEnabled())
                        .availableFrom(s.getAvailableFrom())
                        .availableTo(s.getAvailableTo())
                        .build());
            }
        }
        Assessment copy = Assessment.builder()
                .assessmentId(a.getAssessmentId())
                .title(a.getTitle())
                .description(a.getDescription())
                .course(a.getCourse())
                .level(a.getLevel())
                .instructor(a.getInstructor())
                .category(a.getCategory())
                .type(a.getType())
                .allowedCompilers(a.getAllowedCompilers())
                .scheduledAt(a.getScheduledAt())
                .durationMinutes(a.getDurationMinutes())
                .venue(a.getVenue())
                .status(a.getStatus())
                .createdAt(a.getCreatedAt())
                .proctoringPolicy(a.getProctoringPolicy())
                .passMarks(a.getPassMarks())
                .negativeMarking(a.getNegativeMarking())
                .questionCount(a.getQuestionCount())
                .attemptLimit(a.getAttemptLimit())
                .resultVisibility(a.getResultVisibility())
                .marksPerQuestion(a.getMarksPerQuestion())
                .partialCredit(a.getPartialCredit())
                .codeReviewCriteriaEnabled(a.getCodeReviewCriteriaEnabled())
                .codeReviewMinPercentage(a.getCodeReviewMinPercentage())
                .codeReviewMaxPercentage(a.getCodeReviewMaxPercentage())
                .codeReviewRequireAllTests(a.getCodeReviewRequireAllTests())
                .codeReviewRequireCleanCode(a.getCodeReviewRequireCleanCode())
                .codeReviewCriteriaRules(a.getCodeReviewCriteriaRules())
                .questions(sanitized)
                .sections(sectionsCopy)
                .build();
        return copy;
    }

    @Transactional
    @PreAuthorize(value="hasAnyAuthority('COURSE_CREATE','COURSE_EDIT')")
    public Assessment ensureAssessmentForCourse(Integer courseId, String instructorEmail) {
        // Instructors may only ensure/own assessments on courses assigned to them.
        // (ADMIN bypasses via assertCourseOwner.) Guards both the existing-assessment
        // return path (no leaking another instructor's assessment with hidden test
        // cases) and the create path (no creating assessments on unowned courses).
        this.authorizationPolicyService.assertCourseOwner(courseId, instructorEmail);
        Assessment existing = this.getAssessmentByCourse(courseId);
        if (existing != null) {
            // Same hazard as updateAssessmentSettings: an existing assessment can carry
            // section-linked questions, so return the sanitised copy from inside the
            // session rather than a live entity Jackson cannot serialise after it closes.
            return this.stripHiddenTestCases(existing);
        }
        User caller = this.authorizationPolicyService.requireUser(instructorEmail);
        Course course = (Course)this.courseRepository.findById(courseId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
        // When an ADMIN ensures an assessment, assign ownership to the course's
        // instructor rather than the admin caller.
        User assessmentInstructor;
        if (caller.getRole() == User.Role.ADMIN && course.getInstructor() != null) {
            assessmentInstructor = course.getInstructor();
        } else {
            assessmentInstructor = caller;
        }
        Assessment assessment = Assessment.builder().title(course.getTitle() + " Assessment").description("Assessment for " + course.getTitle()).course(course).instructor(assessmentInstructor).scheduledAt(AssessmentSlotTimeUtil.nowDateTime().plusDays(7L)).durationMinutes(60).venue(VENUE_ONLINE).status(Assessment.AssessmentStatus.DRAFT).passMarks(Assessment.DEFAULT_PASS_PERCENTAGE).negativeMarking(0.0).resultVisibility(Assessment.ResultVisibility.IMMEDIATE).build();
        assessment = (Assessment)this.assessmentRepository.save(assessment);
        this.ensureDefaultProctoringPolicy(assessment);
        ensureDefaultSection(assessment);
        return assessment;
    }

    @Transactional
    @PreAuthorize(value="hasAuthority('COURSE_DELETE')")
    public void deleteAssessment(Long assessmentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        this.getAssessmentById(assessmentId);
        // Delete children in FK-safe order so no parent-row constraint blocks the
        // assessment delete (all referenced tables use NO ACTION without cascade).
        //
        // The legacy tables come first: code_reviews holds NO ACTION keys onto the
        // assessment AND the assessment_results row, so a single code-review request used
        // to block both the result delete and the assessment delete with FK 1451.
        this.legacyTableCleanupRepository.deleteForAssessment(assessmentId);
        this.executionJobRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.timeExtensionRepository.deleteByAttempt_Assessment_AssessmentId(assessmentId);
        // Section clocks point at BOTH the attempt and the section with NO ACTION keys,
        // so they must go before either of those parents is bulk-deleted.
        this.sectionProgressRepository.deleteByAttempt_Assessment_AssessmentId(assessmentId);
        // The roll-call rows reference the assessment and its slot with NO ACTION keys, so
        // they must go before the assessment and before the bookings they describe. Without
        // this, deleting an assessment that had actually been sat (i.e. one with attendance)
        // failed with FK 1451 while an assessment that was merely created deleted fine.
        this.attendanceRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.proctoringViolationRepository.deleteBySession_Assessment_AssessmentId(assessmentId);
        this.proctoringSessionRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.testCaseRepository.deleteByQuestion_Assessment_AssessmentId(assessmentId);
        this.submissionRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.questionRepository.deleteByAssessment_AssessmentId(assessmentId);
        // Category criteria reference the assessment (NO ACTION) and the category, so they
        // must go before the assessment row and before the sections they describe.
        if (this.categoryCriteriaRepository != null) {
            this.categoryCriteriaRepository.deleteByAssessment_AssessmentId(assessmentId);
        }
        this.assessmentSectionRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.allocationEligibilityRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.bookingSlotEligibilityRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.proctoringPolicyRepository.deleteByAssessment_AssessmentId(assessmentId);
        // assessment_results.attempt_id and assessment_attempts.result_id point at each
        // other (both NO ACTION), so the pair cannot be deleted in either order: the
        // results delete trips the attempt's back-pointer, and the attempt delete trips
        // the result's attempt pointer. Break the cycle by clearing BOTH pointers
        // first. V083 makes the database do this as ON DELETE SET NULL; doing it in
        // code as well keeps the cascade working on a database where that migration
        // has not been applied yet.
        this.resultRepository.clearAttemptPointerByAssessmentId(assessmentId);
        this.attemptRepository.clearResultBackPointerByAssessmentId(assessmentId);
        // Retake chains are a self-referencing NO ACTION key; detach them first so the
        // bulk attempt delete does not depend on InnoDB's row-check order.
        this.attemptRepository.clearParentPointerByAssessmentId(assessmentId);
        this.resultRepository.deleteByAssessment_AssessmentId(assessmentId);
        // Assessment attempts reference the assessment row (DB cascade) but are pointed
        // back to by results, submissions, execution_jobs and time_extensions (all NO
        // ACTION). Those are cleared above, so bulk-delete the attempts now — relying on
        // Hibernate's per-entity derived delete here would try to rewrite the bidirectional
        // attempt<->result FKs on rows that reference the assessment being deleted.
        this.attemptRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.studentBookingRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.assessmentRepository.deleteByAssessmentIdBulk(assessmentId);
    }

    @Transactional
    @PreAuthorize(value="hasAuthority('COURSE_EDIT')")
    public Assessment updateAssessmentSettings(Long assessmentId, CreateAssessmentRequest request, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        // Title/description may be edited any time, but settings that affect grading
        // must not change while sessions are active.
        if (request.getPassMarks() != null || request.getNegativeMarking() != null || request.getQuestionCount() != null || request.getAttemptLimit() != null || request.getResultVisibility() != null) {
            this.assertPolicyEditable(assessmentId);
            this.assertNoPendingVerdictIsOrphaned(assessmentId, request.getResultVisibility());
        }
        Assessment assessment = this.getAssessmentById(assessmentId);
        User caller = this.authorizationPolicyService.requireUser(instructorEmail);
        if (caller.getRole() != User.Role.ADMIN && (request.getCategoryId() != null || request.getTypeId() != null)) {
            boolean typeChanged = request.getTypeId() != null && (assessment.getType() == null || !assessment.getType().getTypeId().equals(request.getTypeId()));
            boolean categoryChanged = request.getCategoryId() != null && (assessment.getCategory() == null || !assessment.getCategory().getCategoryId().equals(request.getCategoryId()));
            if (categoryChanged || typeChanged) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only administrators can change the assessment category and subtype. Contact your administrator.");
            }
        }
        if (request.getTitle() != null) {
            assessment.setTitle(request.getTitle());
        }
        if (request.getDescription() != null) {
            assessment.setDescription(request.getDescription());
        }
        if (request.getCategoryId() != null) {
            AssessmentCategory category = (AssessmentCategory)this.categoryRepository.findById(request.getCategoryId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));
            if (!category.getEnabled().booleanValue()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category is disabled");
            }
            assessment.setCategory(category);
        }
        if (request.getTypeId() != null) {
            AssessmentType type = (AssessmentType)this.typeRepository.findById(request.getTypeId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Type not found"));
            if (!type.getEnabled().booleanValue()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type is disabled");
            }
            if (assessment.getCategory() != null && !type.getCategory().getCategoryId().equals(assessment.getCategory().getCategoryId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type does not belong to the selected category");
            }
            assessment.setType(type);
        }
        if (request.getAllowedCompilers() != null) {
            if (request.getAllowedCompilers().isBlank()) {
                assessment.setAllowedCompilers(null);
            } else {
                String allowedCompilers = Arrays.stream(request.getAllowedCompilers().split(",")).map(s -> s.trim()).map(s -> s.toLowerCase()).distinct().collect(Collectors.joining(","));
                assessment.setAllowedCompilers(allowedCompilers);
            }
        }
        // Level-wise scoping: link/unlink this assessment to a level. levelId > 0
        // associates the assessment with that level (must belong to the same course);
        // levelId == 0 explicitly removes the association.
        if (request.getLevelId() != null && request.getLevelId() > 0) {
            CourseLevel level = this.courseLevelRepository.findById(request.getLevelId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Level not found"));
            if (assessment.getCourse() == null || !level.getCourse().getCourseId().equals(assessment.getCourse().getCourseId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Level does not belong to this assessment's course");
            }
            assessment.setLevel(level);
        } else if (request.getLevelId() != null && request.getLevelId() == 0L) {
            assessment.setLevel(null);
        }
        this.validateCompilersWithinType(assessment.getType(), assessment.getAllowedCompilers());
        if (request.getScheduledAt() != null) {
            assessment.setScheduledAt(request.getScheduledAt());
        }
        if (request.getDurationMinutes() != null) {
            assessment.setDurationMinutes(request.getDurationMinutes());
        }
        assessment.setVenue(VENUE_ONLINE);
        // Legacy slot scheduling fields removed — booking slots are now managed by venue allocations.
        if (request.getPassMarks() != null) {
            assessment.setPassMarks(request.getPassMarks());
        }
        if (request.getNegativeMarking() != null) {
            if (request.getNegativeMarking() < 0 || request.getNegativeMarking() > 100) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Negative marking must be between 0 and 100");
            }
            assessment.setNegativeMarking(request.getNegativeMarking());
        }
        if (request.getQuestionCount() != null) {
            if (request.getQuestionCount() < 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Question count must be at least 1");
            }
            assessment.setQuestionCount(request.getQuestionCount());
        }
        if (request.getAttemptLimit() != null) {
            assessment.setAttemptLimit(request.getAttemptLimit());
        }
        if (request.getResultVisibility() != null) {
            assessment.setResultVisibility(this.parseResultVisibility(request.getResultVisibility()));
        }
        if (request.getCodeReviewCriteriaEnabled() != null) {
            assessment.setCodeReviewCriteriaEnabled(request.getCodeReviewCriteriaEnabled());
        }
        if (request.getCodeReviewMinPercentage() != null) {
            assessment.setCodeReviewMinPercentage(request.getCodeReviewMinPercentage());
        }
        if (request.getCodeReviewMaxPercentage() != null) {
            assessment.setCodeReviewMaxPercentage(request.getCodeReviewMaxPercentage());
        }
        if (request.getCodeReviewRequireAllTests() != null) {
            assessment.setCodeReviewRequireAllTests(request.getCodeReviewRequireAllTests());
        }
        if (request.getCodeReviewRequireCleanCode() != null) {
            assessment.setCodeReviewRequireCleanCode(request.getCodeReviewRequireCleanCode());
        }
        if (request.getCodeReviewCriteriaRules() != null) {
            assessment.setCodeReviewCriteriaRules(request.getCodeReviewCriteriaRules());
        }
        if (assessment.getStatus() == Assessment.AssessmentStatus.DRAFT && assessment.getScheduledAt() != null && assessment.getDurationMinutes() != null) {
            assessment.setStatus(Assessment.AssessmentStatus.SCHEDULED);
        }
        Assessment saved = (Assessment)this.assessmentRepository.save(assessment);
        // Return a sanitised, fully-initialised DETACHED copy taken while the session is
        // still open. Handing the live entity back to the controller let Jackson walk
        // questions[].section, an uninitialised AssessmentSection proxy, once the
        // transaction had closed -> InvalidDefinitionException -> HTTP 500 on save. The same
        // raw return also exposed hidden test cases, which every read path strips.
        return this.stripHiddenTestCases(saved);
    }

    @Transactional
    public AssessmentQuestion addQuestionToAssessment(Assessment assessment, AssessmentQuestionRequest qReq) {
        // Resolve the target section FIRST so the question is validated against the
        // format of the section it will actually live in. A multi-section assessment is
        // ONE assessment with MULTIPLE INDEPENDENTLY CONFIGURED SECTIONS, so a Coding
        // question in the Coding section must be judged by that section's own
        // category/type — not by one global assessment kind, which would reject valid
        // questions (or accept wrong-format ones) purely because of which section they
        // were filed under. A section's own category/type always wins; the
        // assessment-level category/type is only a fallback, which leaves every
        // single-section assessment behaving exactly as before.
        AssessmentSection linkedSection = this.resolveTargetSection(assessment, qReq.getSectionId(), qReq.getSectionName());
        String kind = QuestionFormatResolver.fromSection(linkedSection, assessment);
        boolean typed = (linkedSection != null
                         && (linkedSection.getCategory() != null || linkedSection.getType() != null))
                || assessment.getCategory() != null
                || assessment.getType() != null;
        boolean hasOptions = qReq.getOptions() != null && !qReq.getOptions().isEmpty();
        boolean hasAnswer = qReq.getCorrectAnswer() != null && !qReq.getCorrectAnswer().isBlank();
        boolean hasTestCases = qReq.getTestCases() != null && !qReq.getTestCases().isEmpty();

        // Resolve questionType: explicit > derived from multipleAnswer + options
        AssessmentQuestion.QuestionType resolvedType = null;
        if (qReq.getQuestionType() != null && !qReq.getQuestionType().isBlank()) {
            try {
                resolvedType = AssessmentQuestion.QuestionType.valueOf(qReq.getQuestionType().trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid question type: " + qReq.getQuestionType());
            }
        } else if (typed && "mcq".equals(kind)) {
            resolvedType = Boolean.TRUE.equals(qReq.getMultipleAnswer())
                    ? AssessmentQuestion.QuestionType.MULTIPLE_ANSWER
                    : AssessmentQuestion.QuestionType.SINGLE_ANSWER;
        }

        if (typed) {
            if ("mcq".equals(kind)) {
                // FILL_BLANK: requires correctAnswer, no options needed
                if (resolvedType == AssessmentQuestion.QuestionType.FILL_BLANK) {
                    if (!hasAnswer) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A Fill-in-the-Blank question requires a correct answer");
                    }
                } else {
                    // SINGLE_ANSWER / MULTIPLE_ANSWER: requires ≥2 options + correctAnswer
                    if (qReq.getOptions() == null || qReq.getOptions().size() < 2) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A Multiple Choice assessment requires questions with at least two options");
                    }
                    if (!hasAnswer) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A Multiple Choice assessment requires a correct answer to be set for each question");
                    }
                }
            } else if ("linux".equals(kind)) {
                if (hasOptions) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Script (Linux) questions do not use options — this is not a multiple choice assessment");
                }
                if (hasAnswer) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Script (Linux) questions do not use a correct answer field");
                }
                if (hasTestCases && qReq.getTestCases().stream().anyMatch(tc -> tc.getInput() == null || tc.getInput().isBlank())) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Script (Linux) questions require a check command for each test case");
                }
            } else {
                if (hasOptions) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A Coding assessment requires coding questions — multiple choice options are not supported here");
                }
                if (hasAnswer) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A Coding assessment does not support the multiple choice 'correct answer' field");
                }
            }
        }
        String optionsJson = null;
        if (hasOptions) {
            try {
                optionsJson = this.objectMapper.writeValueAsString(qReq.getOptions());
            }
            catch (Exception e) {
                optionsJson = null;
            }
        }

        // Marks default: an explicit per-question marks value wins; otherwise the
        // instructor-configured assessment-level marksPerQuestion is used, falling
        // back to 1. This keeps Total Marks = Marks per Question × Question Count
        // consistent no matter how the question is created (modal, CSV, or API).
        Integer defaultMarks = qReq.getMarks() != null ? qReq.getMarks()
                : (assessment.getMarksPerQuestion() != null ? assessment.getMarksPerQuestion() : 1);
        // Keep the legacy string in sync with the authoritative FK so historical readers
        // still see a sensible section name.
        String resolvedSectionName = linkedSection != null
                ? linkedSection.getTitle()
                : qReq.getSectionName();
        AssessmentQuestion question = AssessmentQuestion.builder().title(qReq.getTitle()).description(qReq.getDescription()).difficulty(AssessmentQuestion.Difficulty.valueOf(qReq.getDifficulty().toUpperCase())).inputFormat(qReq.getInputFormat()).outputFormat(qReq.getOutputFormat()).constraints(qReq.getConstraints()).sampleInput(qReq.getSampleInput()).sampleOutput(qReq.getSampleOutput()).starterCode(qReq.getStarterCode()).optionsJson(optionsJson).correctAnswer(qReq.getCorrectAnswer()).sectionName(resolvedSectionName).section(linkedSection).multipleAnswer(qReq.getMultipleAnswer() != null ? qReq.getMultipleAnswer() : false).questionType(resolvedType).marks(defaultMarks).verificationScript(qReq.getVerificationScript() != null && !qReq.getVerificationScript().isBlank() ? qReq.getVerificationScript() : null).assessment(assessment).build();
        question = (AssessmentQuestion)this.questionRepository.save(question);
        // Linux (script) questions carry no test cases — the assessment's marked
        // sheet evaluates the final container state at finish time instead.
        if (qReq.getTestCases() != null && !"mcq".equals(kind) && !"linux".equals(kind)) {
            int order = 1;
            for (TestCaseRequest tcReq : qReq.getTestCases()) {
                if (tcReq.getInput() == null || tcReq.getInput().isBlank()) continue;
                AssessmentTestCase tc = AssessmentTestCase.builder().input(tcReq.getInput()).expectedOutput(tcReq.getExpectedOutput()).isHidden(Boolean.TRUE.equals(tcReq.getIsHidden())).testCaseOrder(order++).question(question).build();
                this.testCaseRepository.save(tc);
            }
        }
        return question;
    }

    /**
     * Resolve the AssessmentSection a question belongs to by the legacy
     * {@code sectionName} string, so the FK-backed section-completion/SEQUENTIAL
     * locking logic (which queries {@code section_id}) has a real question set to
     * judge. A blank/unmatched name leaves the FK null (legacy behaviour — the
     * question still groups by its {@code sectionName} string).
     */
    private AssessmentSection resolveSectionForQuestion(Assessment assessment, String sectionName) {
        if (sectionName == null || sectionName.isBlank()) {
            return null;
        }
        return this.assessmentSectionRepository
                .findByAssessment_AssessmentIdAndTitleIgnoreCase(assessment.getAssessmentId(), sectionName.trim())
                .orElse(null);
    }

    /**
     * Resolves the section a manually added/edited question belongs to.
     *
     * The client sends the section FK whenever it is adding from a section card, so the
     * section cannot drift from a mistyped/reused title. The FK is validated against the
     * assessment so a question can never be filed under another assessment's section.
     * A blank/absent FK falls back to the legacy {@code sectionName} title match.
     */
    private AssessmentSection resolveTargetSection(Assessment assessment, Long sectionId, String sectionName) {
        if (sectionId != null) {
            AssessmentSection section = this.assessmentSectionRepository.findById(sectionId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Section not found"));
            if (section.getAssessment() == null
                    || !assessment.getAssessmentId().equals(section.getAssessment().getAssessmentId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Section " + sectionId + " does not belong to this assessment");
            }
            return section;
        }
        return this.resolveSectionForQuestion(assessment, sectionName);
    }

    @Transactional
    public AssessmentQuestion addQuestion(Long assessmentId, AssessmentQuestionRequest qReq, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = this.getAssessmentById(assessmentId);
        return this.addQuestionToAssessment(assessment, qReq);
    }

    /**
     * Returns every question for the assessment for management/authoring.
     *
     * <p>The {@code section} and {@code testCases} associations are lazy, and this list is
     * serialized to JSON <em>after</em> this method returns (i.e. after the transaction
     * closes). An uninitialized {@code section} proxy therefore reached Jackson and every
     * request failed with a 500
     * ({@code No serializer found for class ...HibernateProxy$ByteBuddyInterceptor}), while
     * an uninitialized {@code testCases} bag silently serialized as {@code []} and would
     * drop a question's test cases the next time an instructor saved an edit. Both are
     * initialized here, while the session is still open, so the emitted JSON is unchanged.
     */
    @Transactional(readOnly = true)
    public List<AssessmentQuestion> getQuestions(Long assessmentId) {
        List<AssessmentQuestion> questions = this.questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(assessmentId);
        for (AssessmentQuestion question : questions) {
            if (question.getSection() != null) {
                Hibernate.initialize(question.getSection());
            }
            question.getTestCases().size();
        }
        return questions;
    }

    /**
     * Owner-gated management read used by {@code GET /api/assessments/{id}/questions}.
     * Returns the flattened {@link QuestionResponse} read model so the lazy
     * {@code section} association is resolved inside this transaction instead of during
     * JSON serialization (which produced a 500 for every section-bound question).
     */
    @Transactional(readOnly = true)
    public List<QuestionResponse> getQuestionResponses(Long assessmentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        return QuestionResponse.from(this.getQuestions(assessmentId));
    }

    public List<AssessmentQuestion> getQuestions(Long assessmentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        return this.getQuestions(assessmentId);
    }

    @Transactional
    public void deleteQuestion(Long questionId, String instructorEmail) {
        AssessmentQuestion question = (AssessmentQuestion)this.questionRepository.findById(questionId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
        this.authorizationPolicyService.assertAssessmentOwner(question.getAssessment().getAssessmentId(), instructorEmail);
        this.detachSubmissionsFromQuestions(Collections.singletonList(question));
        this.questionRepository.deleteById(questionId);
    }

    /**
     * Deletes every question (and its test cases) for a single assessment,
     * owner-gated and scoped strictly by {@code assessmentId} so no other
     * assessment is touched. Any student submissions referencing the deleted
     * questions are DETACHED first (question_id set to null with a display-data
     * snapshot stored on the submission), so historical submitted answers and
     * assessment results are preserved instead of being orphaned by the RESTRICT
     * FK or silently wiped.
     */
    @Transactional
    public int deleteAllAssessmentQuestions(Long assessmentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        List<AssessmentQuestion> questions = this.questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(assessmentId);
        if (questions.isEmpty()) {
            return 0;
        }
        this.detachSubmissionsFromQuestions(questions);
        this.questionRepository.deleteAll(questions);
        this.auditLogService.logEvent(instructorEmail, this.actorRoleFor(instructorEmail), "ASSESSMENT_QUESTION",
                String.valueOf(assessmentId), "ALL_QUESTIONS_DELETED",
                Map.of("deleted", questions.size(), "cascade", "test cases", "preserved", "submitted answers + results"), null, null, null,
                "Instructor deleted all assessment questions (historical submissions preserved via snapshot)");
        return questions.size();
    }

    /**
     * Detaches every submission that references one of the given questions so the
     * question rows can be deleted without hitting the RESTRICT FK on
     * {@code assessment_submissions.question_id}. Each submission keeps its answer
     * data (sourceCode/score/status/output/...) and gains a JSON snapshot of the
     * question's display data, so results and instructor reports keep rendering the
     * historical answer after the question is gone.
     */
    private void detachSubmissionsFromQuestions(List<AssessmentQuestion> questions) {
        if (questions == null || questions.isEmpty()) {
            return;
        }
        Set<Long> questionIds = questions.stream()
                .filter(q -> q != null && q.getQuestionId() != null)
                .map(q -> q.getQuestionId())
                .collect(Collectors.toSet());
        if (questionIds.isEmpty()) {
            return;
        }
        Long assessmentId = questions.get(0).getAssessment().getAssessmentId();
        List<AssessmentSubmission> submissions = this.submissionRepository
                .findByAssessment_AssessmentIdAndQuestion_QuestionIdIn(assessmentId, new ArrayList<>(questionIds));
        for (AssessmentSubmission sub : submissions) {
            AssessmentQuestion question = sub.getQuestion();
            if (question == null || !questionIds.contains(question.getQuestionId())) {
                continue;
            }
            sub.setQuestion(null);
            sub.setQuestionSnapshot(this.buildQuestionSnapshot(question));
            this.submissionRepository.save(sub);
        }
    }

    /** Captures the display data of a question being deleted so detached submissions stay renderable. */
    private String buildQuestionSnapshot(AssessmentQuestion q) {
        if (q == null) {
            return null;
        }
        try {
            Map<String, Object> snap = new LinkedHashMap<>();
            snap.put("questionId", q.getQuestionId());
            snap.put("title", q.getTitle());
            snap.put("description", q.getDescription());
            snap.put("difficulty", q.getDifficulty() == null ? null : q.getDifficulty().name());
            snap.put("sectionName", effectiveSectionName(q));
            // Freeze the EFFECTIVE marks, so a later re-pricing of the section cannot change
            // what a completed attempt is retrospectively reported as having been worth.
            snap.put("marks", this.effectiveMarksOf(q));
            snap.put("multipleAnswer", q.getMultipleAnswer());
            if (q.getOptionsJson() != null && !q.getOptionsJson().isBlank()) {
                try {
                    snap.put("options", this.objectMapper.readValue(q.getOptionsJson(), new TypeReference<List<String>>() {}));
                } catch (Exception ignored) {
                    snap.put("options", null);
                }
            }
            snap.put("inputFormat", q.getInputFormat());
            snap.put("outputFormat", q.getOutputFormat());
            snap.put("constraints", q.getConstraints());
            snap.put("sampleInput", q.getSampleInput());
            snap.put("sampleOutput", q.getSampleOutput());
            snap.put("starterCode", q.getStarterCode());
            return this.objectMapper.writeValueAsString(snap);
        } catch (Exception ex) {
            return null;
        }
    }

    private Map<String, Object> parseQuestionSnapshot(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) {
            return null;
        }
        try {
            return this.objectMapper.readValue(snapshot, new TypeReference<LinkedHashMap<String, Object>>() {});
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    private static String snapStr(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    /** Question id of a submission, falling back to the detached snapshot when the question was deleted. */
    private Long resolveQuestionId(AssessmentSubmission sub) {
        if (sub.getQuestion() != null) {
            return sub.getQuestion().getQuestionId();
        }
        Map<String, Object> snap = this.parseQuestionSnapshot(sub.getQuestionSnapshot());
        Object id = snap == null ? null : snap.get("questionId");
        return id instanceof Number ? ((Number) id).longValue() : null;
    }

    /** Question title of a submission, falling back to the detached snapshot when the question was deleted. */
    private String resolveQuestionTitle(AssessmentSubmission sub) {
        if (sub.getQuestion() != null) {
            return sub.getQuestion().getTitle();
        }
        Map<String, Object> snap = this.parseQuestionSnapshot(sub.getQuestionSnapshot());
        Object title = snap == null ? null : snap.get("title");
        return title == null ? "Deleted question" : String.valueOf(title);
    }

    /**
     * Refuses work on a section whose per-section time budget is spent.
     *
     * <p>The exam UI disables a spent section, but the UI is not the enforcement point:
     * without this guard a student could keep submitting answers to a closed section by
     * calling the API directly. The clock is charged here, so time spent away is billed
     * even if the client never sent a heartbeat. Questions with no section (legacy
     * single-section assessments) are governed by the assessment-level timer only.</p>
     */
    private void enforceSectionTimeForQuestion(Assessment assessment, AssessmentQuestion question, Integer userId) {
        AssessmentSection section = question.getSection();
        if (section == null || section.getSectionId() == null) {
            return;
        }
        this.sectionProgressService.assertSectionTimeAvailable(
                assessment.getAssessmentId(), section.getSectionId(), userId);
    }

    private Integer resolveQuestionMarks(AssessmentSubmission sub) {
        if (sub.getQuestion() != null) {
            // Section-effective marks, so the flat per-question list the student result
            // renders agrees with the section cards and the score that was persisted.
            return this.effectiveMarksOf(sub.getQuestion());
        }
        // Detached submission (its question was deleted): fall back to the snapshot taken
        // when the attempt was served, which is the only record of the original value.
        Map<String, Object> snap = this.parseQuestionSnapshot(sub.getQuestionSnapshot());
        Object marks = snap == null ? null : snap.get("marks");
        return marks instanceof Number ? ((Number) marks).intValue() : null;
    }

    private String resolveDifficultyName(AssessmentSubmission sub) {
        if (sub.getQuestion() != null) {
            return sub.getQuestion().getDifficulty() == null ? null : sub.getQuestion().getDifficulty().name();
        }
        Map<String, Object> snap = this.parseQuestionSnapshot(sub.getQuestionSnapshot());
        Object difficulty = snap == null ? null : snap.get("difficulty");
        return difficulty == null ? null : String.valueOf(difficulty);
    }


    /** True when the submission still references a live question OR carries a detached snapshot. */
    private boolean submissionQuestionResolvable(AssessmentSubmission sub) {
        return sub.getQuestion() != null
                || (sub.getQuestionSnapshot() != null && !sub.getQuestionSnapshot().isBlank());
    }

    @Transactional
    public AssessmentQuestion updateQuestion(Long questionId, AssessmentQuestionRequest request, String instructorEmail) {
        AssessmentQuestion question = (AssessmentQuestion)this.questionRepository.findById(questionId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
        this.authorizationPolicyService.assertAssessmentOwner(question.getAssessment().getAssessmentId(), instructorEmail);
        if (request.getTitle() != null) {
            question.setTitle(request.getTitle());
        }
        if (request.getDescription() != null) {
            question.setDescription(request.getDescription());
        }
        if (request.getDifficulty() != null) {
            question.setDifficulty(AssessmentQuestion.Difficulty.valueOf(request.getDifficulty().toUpperCase()));
        }
        if (request.getInputFormat() != null) {
            question.setInputFormat(request.getInputFormat());
        }
        if (request.getOutputFormat() != null) {
            question.setOutputFormat(request.getOutputFormat());
        }
        if (request.getConstraints() != null) {
            question.setConstraints(request.getConstraints());
        }
        if (request.getSampleInput() != null) {
            question.setSampleInput(request.getSampleInput());
        }
        if (request.getSampleOutput() != null) {
            question.setSampleOutput(request.getSampleOutput());
        }
        if (request.getStarterCode() != null) {
            question.setStarterCode(request.getStarterCode());
        }
        // Section move: the FK is authoritative when sent, the legacy title otherwise.
        if (request.getSectionId() != null) {
            AssessmentSection target = this.resolveTargetSection(
                    question.getAssessment(), request.getSectionId(), request.getSectionName());
            question.setSection(target);
            question.setSectionName(target != null ? target.getTitle() : request.getSectionName());
        } else if (request.getSectionName() != null) {
            question.setSectionName(request.getSectionName());
            question.setSection(this.resolveSectionForQuestion(question.getAssessment(), request.getSectionName()));
        }
        if (request.getMultipleAnswer() != null) {
            question.setMultipleAnswer(request.getMultipleAnswer());
        }
        if (request.getQuestionType() != null && !request.getQuestionType().isBlank()) {
            try {
                question.setQuestionType(AssessmentQuestion.QuestionType.valueOf(request.getQuestionType().trim().toUpperCase()));
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid question type: " + request.getQuestionType());
            }
        }
        if (request.getMarks() != null) {
            question.setMarks(request.getMarks());
        }
        if (request.getVerificationScript() != null) {
            question.setVerificationScript(request.getVerificationScript().isBlank() ? null : request.getVerificationScript());
        }
        // Apply MCQ options / correct answer, mirroring addQuestionToAssessment's
        // per-kind validation (previously the edit modal sent these but they were
        // silently ignored — instructors editing MCQ options or the answer lost the change).
        // The section was already re-resolved above, so validate against the section the
        // question will actually live in. A section's own category/type always wins over
        // the assessment-level one, so editing a question inside the MCQ section of a
        // multi-section assessment is judged by that section — not by one global kind.
        AssessmentSection updateSection = question.getSection();
        String updateKind = QuestionFormatResolver.fromSection(updateSection, question.getAssessment());
        boolean updateTyped = (updateSection != null
                               && (updateSection.getCategory() != null || updateSection.getType() != null))
                || question.getAssessment().getCategory() != null
                || question.getAssessment().getType() != null;
        List<String> requestedOptions = request.getOptions();
        List<String> updateOptions = requestedOptions != null ? requestedOptions : List.of();
        boolean updateHasOptions = updateOptions != null && !updateOptions.isEmpty();
        boolean updateHasAnswer = request.getCorrectAnswer() != null && !request.getCorrectAnswer().isBlank();
        if (updateTyped) {
            if ("mcq".equals(updateKind)) {
                AssessmentQuestion.QuestionType updateResolvedType = question.getQuestionType();
                if (updateResolvedType == AssessmentQuestion.QuestionType.FILL_BLANK) {
                    // FILL_BLANK: correctAnswer is required, options are not needed
                } else {
                    if (updateHasOptions && updateOptions.size() < 2) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A Multiple Choice assessment requires questions with at least two options");
                    }
                }
            } else if ("linux".equals(updateKind)) {
                if (updateHasOptions) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Script (Linux) questions do not use options — this is not a multiple choice assessment");
                }
                if (updateHasAnswer) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Script (Linux) questions do not use a correct answer field");
                }
            } else if (updateHasOptions) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A Coding assessment requires coding questions — multiple choice options are not supported here");
            }
        }
        if (updateHasOptions) {
            try {
                question.setOptionsJson(this.objectMapper.writeValueAsString(updateOptions));
            }
            catch (JsonProcessingException e) {
                question.setOptionsJson(null);
            }
        }
        if (updateHasAnswer) {
            question.setCorrectAnswer(request.getCorrectAnswer().trim());
        }
        AssessmentQuestion saved = (AssessmentQuestion)this.questionRepository.save(question);
        // Linux (script) questions have no test cases (marked-sheet evaluation).
        // Decided by the question's own SECTION, so a Linux section inside a
        // multi-section assessment is judged on its own terms.
        if (request.getTestCases() != null && !"linux".equals(QuestionFormatResolver.fromSection(saved.getSection(), saved.getAssessment()))) {
            List<AssessmentTestCase> existingCases = this.testCaseRepository.findByQuestion_QuestionIdOrderByTestCaseOrderAsc(questionId);
            if (!existingCases.isEmpty()) {
                this.testCaseRepository.deleteAll(existingCases);
            }
            int order = 1;
            for (TestCaseRequest tcReq : request.getTestCases()) {
                if (tcReq.getInput() == null || tcReq.getExpectedOutput() == null || tcReq.getInput().isBlank() || tcReq.getExpectedOutput().isBlank()) continue;
                AssessmentTestCase tc = AssessmentTestCase.builder().input(tcReq.getInput()).expectedOutput(tcReq.getExpectedOutput()).isHidden(Boolean.TRUE.equals(tcReq.getIsHidden())).testCaseOrder(order++).question(saved).build();
                this.testCaseRepository.save(tc);
            }
        }
        return this.questionRepository.findById(questionId).orElse(saved);
    }

    public List<AssessmentQuestion> getStudentQuestions(Long assessmentId, Integer userId, String email) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        if (assessment.getCourse() != null) {
            this.authorizationPolicyService.assertCourseAccess(assessment.getCourse().getCourseId(), email);
        }
        // Questions must only be served inside the student's active exam window.
        this.enforceSlotTimeOrProctoring(assessment, userId);
        // STU-018: attach this student's own already-persisted answers so a resume
        // on another device restores what they typed instead of an empty paper.
        // Scoped to the SAME attempt the save path would write to (the save and the
        // read therefore can never disagree about which rows count as "current"):
        // attempt-scoped rows while a startable attempt exists, otherwise the
        // attempt-less rows legacy saves produced. One query either way.
        AssessmentAttempt attempt = this.resolveStartableAttempt(assessmentId, userId, null);
        if (attempt != null && (attempt.getStatus() == AssessmentAttempt.AttemptStatus.CREATED
                || attempt.getStatus() == AssessmentAttempt.AttemptStatus.ELIGIBLE)) {
            attempt.setStatus(AssessmentAttempt.AttemptStatus.STARTED);
            if (attempt.getStartedAt() == null) {
                attempt.setStartedAt(AssessmentSlotTimeUtil.nowDateTime());
            }
            if (attempt.getAssessment() != null && attempt.getAssessment().getLevel() != null && attempt.getStudent() != null) {
                int registeredCycle = this.levelProgressionServiceProvider.getObject().registerAssessmentAttempt(
                        attempt.getStudent().getUserId(),
                        attempt.getAssessment().getLevel().getLevelId());
                attempt.setAttemptCycle(registeredCycle);
            }
            attempt = this.attemptRepository.save(attempt);
        }
        List<AssessmentSubmission> savedAnswers = attempt != null && attempt.getAttemptId() != null
            ? this.submissionRepository.findByAssessment_AssessmentIdAndStudent_UserIdAndAttempt_AttemptIdOrderBySubmittedAtDesc(assessmentId, userId, attempt.getAttemptId())
            : this.submissionRepository.findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(assessmentId, userId);
        List<AssessmentQuestion> questions = this.getAssignedQuestions(assessmentId, userId).stream().map(this::toStudentSafeQuestion).toList();
        this.attachSavedAnswers(questions, savedAnswers);
        return questions;
    }

    /**
     * STU-018: copies each question's latest persisted answer onto its student-safe
     * twin so a resume on another device restores answers the server already holds.
     *
     * <p>The submission list must already be scoped to the student's current attempt
     * (attempt-scoped when one exists — see {@link #getStudentQuestions}) and ordered
     * submitted-at DESC: the FIRST row seen per question wins, so an earlier try of
     * the same question can never overwrite the latest one. Detached rows (question
     * deleted by the instructor) and blank answers are skipped — there is nothing to
     * restore them into / a cleared answer must stay cleared. Pure function of its
     * two arguments (no repositories), so the contract is unit-tested directly.
     */
    void attachSavedAnswers(List<AssessmentQuestion> questions, List<AssessmentSubmission> savedAnswers) {
        Map<Long, AssessmentSubmission> latestAnswerByQuestion = new HashMap<>();
        for (AssessmentSubmission submission : savedAnswers) {
            if (submission.getQuestion() == null || submission.getQuestion().getQuestionId() == null) continue;
            if (submission.getSourceCode() == null || submission.getSourceCode().isBlank()) continue;
            latestAnswerByQuestion.putIfAbsent(submission.getQuestion().getQuestionId(), submission);
        }
        for (AssessmentQuestion question : questions) {
            AssessmentSubmission saved = latestAnswerByQuestion.get(question.getQuestionId());
            if (saved == null) continue;
            question.setStudentAnswer(saved.getSourceCode());
            question.setStudentAnswerLanguage(saved.getLanguage());
        }
    }

    private List<AssessmentQuestion> getAssignedQuestions(Long assessmentId, Integer userId) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        // The attempt is the single source of truth for WHICH questions this student
        // sees and how they are ordered. When an attempt exists (live or historical),
        // its FROZEN question set governs — the first time the exam is opened the draw
        // is computed (seeded per attempt: a reattempt therefore yields a FRESH set)
        // and persisted, so refresh/reconnect/scoring/report never regenerate it.
        AssessmentAttempt attempt = this.resolvePrimaryAttempt(assessmentId, userId);
        return this.assignedQuestionsForAttempt(assessment, attempt);
    }

    /**
     * The attempt that owns the current/historical exam for (assessment, student):
     * the latest non-CREATED attempt (i.e. granted ELIGIBLE / started / finished /
     * terminal). Used by the student exam, scoring, and instructor report so they all
     * agree on the same frozen question set. Falls back to a transient in-memory
     * draw (legacy behaviour) when no attempt exists yet.
     */
    private AssessmentAttempt resolvePrimaryAttempt(Long assessmentId, Integer userId) {
        return this.attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId)
                .orElse(null);
    }

    /**
     * The current attempt's submissions only. When attemptId is null (legacy
     * pre-V035 data with no attempt row) returns the unattached submissions so the
     * pre-attempt behavior is preserved exactly; otherwise returns the submissions
     * attached to THIS attempt (plus unattached legacy rows that were saved before
     * the attempt existed, so an in-flight exam can never lose work).
     */
    private List<AssessmentSubmission> submissionsForAttempt(Long assessmentId, Integer userId, Long attemptId) {
        List<AssessmentSubmission> all = this.submissionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(assessmentId, userId);
        if (attemptId == null) {
            return all.stream().filter(s -> s.getAttempt() == null).collect(Collectors.toList());
        }
        return all.stream()
                .filter(s -> s.getAttempt() == null || attemptId.equals(s.getAttempt().getAttemptId()))
                .collect(Collectors.toList());
    }

    /**
     * The attempt a student is about to start: the CREATED/ELIGIBLE attempt linked
     * to their booked slot (created by createAttemptForBooking), or a fresh one
     * created on the fly for bookings that predate V035 (no attempt row yet). An
     * attempt already STARTED/IN_PROGRESS is returned unchanged so a legitimate
     * resume reuses the SAME binding; a terminal attempt returns null (caller's
     * attempt-limit/eligibility rules decide).
     */
    /**
     * Returns the attempt eligible for NEW submissions (MCQ save, code submit,
     * script save). Only pre-finalization states are accepted: a SUBMITTED or
     * EVALUATING attempt must not receive additional work because it is already
     * being scored/finalized. Terminal states (COMPLETED/TERMINATED/etc.) are
     * also excluded — the student cannot modify a closed attempt.
     */
    public AssessmentAttempt resolveStartableAttempt(Long assessmentId, Integer userId, Long slotId) {
        AssessmentAttempt attempt = this.attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        assessmentId, userId).orElse(null);
        if (attempt == null) {
            return null;
        }
        AssessmentAttempt.AttemptStatus st = attempt.getStatus();
        if (st == AssessmentAttempt.AttemptStatus.CREATED
                || st == AssessmentAttempt.AttemptStatus.ELIGIBLE
                || st == AssessmentAttempt.AttemptStatus.STARTED
                || st == AssessmentAttempt.AttemptStatus.IN_PROGRESS) {
            return attempt;
        }
        return null;
    }

    /**
     * Returns the latest attempt regardless of whether it has already been
     * submitted. Used by finishAssessment, time-extension, and result-query
     * paths where the attempt may already be in SUBMITTED/EVALUATING state.
     * Does NOT return terminal states (COMPLETED/TERMINATED/etc.).
     */
    public AssessmentAttempt resolveCurrentAttempt(Long assessmentId, Integer userId) {
        AssessmentAttempt attempt = this.attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        assessmentId, userId).orElse(null);
        if (attempt == null) {
            return null;
        }
        AssessmentAttempt.AttemptStatus st = attempt.getStatus();
        if (st == AssessmentAttempt.AttemptStatus.CREATED
                || st == AssessmentAttempt.AttemptStatus.ELIGIBLE
                || st == AssessmentAttempt.AttemptStatus.STARTED
                || st == AssessmentAttempt.AttemptStatus.IN_PROGRESS
                || st == AssessmentAttempt.AttemptStatus.SUBMITTED
                || st == AssessmentAttempt.AttemptStatus.EVALUATING) {
            return attempt;
        }
        return null;
    }

    /**
     * Binds the startable attempt at exam start: ELIGIBLE + the device hash captured
     * from the client. When no startable attempt exists yet (bookings that predate
     * V035, or a prior attempt disclaimed by an ALLOW_REATTEMPT override) a FRESH
     * attempt is created on the active booking so the new attempt gets its own
     * number, its own frozen question draw and a parent link to the old one.
     * Returns null only when there is no active booking — the caller owns the
     * slot-window/eligibility checks.
     */
    public AssessmentAttempt bindAttemptAtStart(Long assessmentId, Integer userId, Long slotId, String deviceHash) {
        AssessmentAttempt attempt = this.resolveStartableAttempt(assessmentId, userId, null);
        if (attempt == null) {
            // No existing attempt — create one from the active student booking.
            StudentBooking booking = this.studentBookingRepository
                    .findActiveBooking(userId, assessmentId)
                    .stream().findFirst().orElse(null);
            if (booking != null && ACTIVE_BOOKING_STATUSES.contains(booking.getStatus())) {
                User student = this.userRepository.findById(userId).orElse(null);
                Assessment assessment = this.assessmentRepository.findById(assessmentId).orElse(null);
                if (student != null && assessment != null) {
                    attempt = this.createAttemptFromBooking(assessment, student, booking);
                }
            }
        }
        if (attempt == null) {
            return null;
        }
        // A pre-start attempt (CREATED/ELIGIBLE) whose booking was swept to a
        // terminal status (EXPIRED no-show / COMPLETED) can no longer be started.
        if (attempt.getStatus() == AssessmentAttempt.AttemptStatus.CREATED
                || attempt.getStatus() == AssessmentAttempt.AttemptStatus.ELIGIBLE) {
            StudentBooking booking = this.studentBookingRepository
                    .findActiveBooking(userId, assessmentId)
                    .stream().findFirst().orElse(null);
            if (booking != null && !ACTIVE_BOOKING_STATUSES.contains(booking.getStatus())) {
                return null;
            }
        }
        if (attempt.getStatus() == AssessmentAttempt.AttemptStatus.CREATED) {
            attempt.setStatus(AssessmentAttempt.AttemptStatus.ELIGIBLE);
        }
        if (deviceHash != null && !deviceHash.isBlank()) {
            attempt.setDeviceHash(deviceHash);
        }
        if (attempt.getStartedAt() == null) {
            attempt.setStartedAt(AssessmentSlotTimeUtil.nowDateTime());
        }
        return this.attemptRepository.save(attempt);
    }

    /**
     * Binds the minted session token hash onto the attempt once the approved session
     * actually starts. Mirrors the proctoring session's own token binding so the
     * single-device lock is attempt-scoped (a second device's start is rejected
     * while this attempt holds an unmatched device/token binding).
     */
    public AssessmentAttempt bindAttemptSessionToken(Long attemptId, String sessionTokenHash) {
        AssessmentAttempt attempt = this.attemptRepository.findById(attemptId).orElse(null);
        if (attempt == null) {
            return null;
        }
        if (sessionTokenHash != null && !sessionTokenHash.isBlank()) {
            attempt.setSessionTokenHash(sessionTokenHash);
        }
        if (attempt.getStatus() == AssessmentAttempt.AttemptStatus.ELIGIBLE
                || attempt.getStatus() == AssessmentAttempt.AttemptStatus.CREATED) {
            attempt.setStatus(AssessmentAttempt.AttemptStatus.STARTED);
            if (attempt.getStartedAt() == null) {
                attempt.setStartedAt(AssessmentSlotTimeUtil.nowDateTime());
            }
            if (attempt.getAssessment() != null && attempt.getAssessment().getLevel() != null && attempt.getStudent() != null) {
                int registeredCycle = this.levelProgressionServiceProvider.getObject().registerAssessmentAttempt(
                        attempt.getStudent().getUserId(),
                        attempt.getAssessment().getLevel().getLevelId());
                attempt.setAttemptCycle(registeredCycle);
            }
        }
        return this.attemptRepository.save(attempt);
    }

    /**
     * Computes the per-attempt question draw and FREEZES it into the attempt row the
     * first time the exam is opened. On every later invocation the frozen JSON is
     * loaded in order, so the student exam, the scoring denominator, the result
     * breakdown and the instructor report all render the exact same questions.
     * When no attempt is available (legacy/non-committed paths) the previous
     * deterministic user-seeded draw is used and nothing is persisted.
     */
    private List<AssessmentQuestion> assignedQuestionsForAttempt(Assessment assessment, AssessmentAttempt attempt) {
        return this.assignedQuestionsForAttempt(assessment, attempt, true);
    }

    /**
     * Read-only question resolution: returns the same list as
     * {@link #assignedQuestionsForAttempt} but NEVER freezes a draw. Read paths
     * (the instructor report, the student result) run in
     * {@code @Transactional(readOnly = true)} and must not persist a question set
     * as a side effect of rendering — the student still owns that decision the first
     * time they open the exam.
     */
    private List<AssessmentQuestion> readOnlyAssignedQuestions(Assessment assessment, AssessmentAttempt attempt) {
        return this.assignedQuestionsForAttempt(assessment, attempt, false);
    }

    /**
     * Rejects an answer write for a question that is not part of THIS student's
     * drawn paper.
     *
     * <p>The exam view, the scoring denominator and the frozen question set all
     * agree on the same draw, but the write paths (run/submit/MCQ/script) only
     * verified that the question belonged to the assessment. When a paper DRAWS a
     * subset — an assessment-level "questions per attempt" or a per-section count —
     * that let a student answer questions outside their draw. On the flat
     * (section-less) scoring path every submission's marks are added to the
     * numerator while the denominator stays the drawn set, so an un-drawn correct
     * answer could inflate the percentage.
     *
     * <p>Papers that present the WHOLE bank are unaffected: every question is a
     * member of the draw, so this check passes and their behaviour is unchanged.
     */
    private void assertQuestionInAssignedDraw(Assessment assessment, Integer userId, AssessmentQuestion question) {
        if (assessment == null || assessment.getAssessmentId() == null || question == null
                || userId == null) {
            return;
        }
        AssessmentAttempt attempt = this.resolvePrimaryAttempt(assessment.getAssessmentId(), userId);
        // A frozen paper is authoritative: the question must be one of ITS questions.
        if (attempt != null && attempt.getQuestionSetJson() != null && !attempt.getQuestionSetJson().isBlank()) {
            List<Long> frozenIds = this.parseFrozenQuestionIds(attempt.getQuestionSetJson());
            if (frozenIds != null && !frozenIds.isEmpty()
                    && !frozenIds.contains(question.getQuestionId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "This question is not part of your question paper");
            }
            return;
        }
        // No frozen paper yet: only a SUBSET draw restricts which questions are answerable.
        if (!this.drawRestrictedToSubset(assessment)) {
            return;
        }
        List<AssessmentQuestion> draw = this.readOnlyAssignedQuestions(assessment, attempt);
        boolean member = draw != null && draw.stream()
                .anyMatch(drawn -> drawn != null
                        && java.util.Objects.equals(drawn.getQuestionId(), question.getQuestionId()));
        if (!member) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "This question is not part of your question paper");
        }
    }

    /** True when the assessment's draw is a subset of the bank (so answering outside it must be refused). */
    private boolean drawRestrictedToSubset(Assessment assessment) {
        if (assessment.getAssessmentId() != null && this.blueprintDrawService != null
                && this.blueprintDrawService.hasActiveBlueprint(assessment.getAssessmentId())) {
            // An active blueprint always selects a subset of the bank, so a question
            // outside the drawn paper must not be answerable even before the freeze.
            return true;
        }
        Integer questionCount = assessment.getQuestionCount();
        if (questionCount != null && questionCount.intValue() > 0) {
            return true;
        }
        if (assessment.getAssessmentId() == null) {
            return false;
        }
        return this.assessmentSectionRepository
                .findByAssessment_AssessmentIdOrderByDisplayOrderAsc(assessment.getAssessmentId())
                .stream()
                .anyMatch(s -> s != null && s.getQuestionsPerAttempt() != null
                        && s.getQuestionsPerAttempt().intValue() > 0);
    }

    private List<AssessmentQuestion> assignedQuestionsForAttempt(Assessment assessment, AssessmentAttempt attempt, boolean persistFreeze) {
        Long assessmentId = assessment.getAssessmentId();
        List<AssessmentQuestion> allQuestions = this.questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(assessmentId);
        if (attempt != null && attempt.getAttemptId() != null) {
            String frozen = attempt.getQuestionSetJson();
            if (frozen != null && !frozen.isBlank()) {
                List<Long> ids = this.parseFrozenQuestionIds(frozen);
                if (ids != null && !ids.isEmpty()) {
                    return this.orderBySectionFromIds(ids, assessmentId);
                }
            }
            // First time: compute + freeze. Seed per attempt so a reattempt draws a
            // genuinely different set (spec: new set per reattempt, persisted).
            List<AssessmentQuestion> draw = this.computeDraw(assessment, allQuestions, new Random(this.drawSeed(attempt)));
            if (persistFreeze) {
                this.freezeQuestionSet(attempt, draw);
            }
            return draw;
        }
        return this.computeDraw(assessment, allQuestions,
                new Random((long) (assessmentId != null ? assessmentId.hashCode() : 0) + (attempt != null && attempt.getStudent() != null && attempt.getStudent().getUserId() != null ? attempt.getStudent().getUserId().hashCode() : 0)));
    }

    /** Deterministic per-attempt seed derived from the attempt id — a fresh attempt always gets a fresh draw. */
    private long drawSeed(AssessmentAttempt attempt) {
        long base = attempt.getAssessment().getAssessmentId() != null ? attempt.getAssessment().getAssessmentId() : 0L;
        if (attempt.getStudent() != null && attempt.getStudent().getUserId() != null) {
            base = base * 31L + attempt.getStudent().getUserId().longValue();
        }
        return (attempt.getAttemptId() != null ? attempt.getAttemptId() : 1L) * 1000003L + base;
    }

    /**
     * Draws questions <em>per section</em> when at least one section configures its own
     * "questions per attempt".
     *
     * <p>A multi-section assessment is one assessment with multiple independently
     * configured sections, so the question count is a property of the section, not of the
     * whole assessment. Each section contributes up to its own configured number of
     * questions, drawn only from that section, so no section can be starved. A section
     * that does not override contributes all of its questions. A section may also turn
     * randomization off independently of the assessment, in which case its questions keep
     * their configured order.
     *
     * @return the drawn questions grouped by section, or {@code null} when no section
     *         overrides the question count — the caller then falls back to the global
     *         draw so existing single-section and multi-section assessments behave exactly
     *         as before.
     */
    private List<AssessmentQuestion> computePerSectionDraw(List<AssessmentQuestion> base, Random random,
                                                           boolean randomize) {
        boolean anySectionOverride = false;
        for (AssessmentQuestion question : base) {
            AssessmentSection section = question.getSection();
            if (section != null && section.getQuestionsPerAttempt() != null
                    && section.getQuestionsPerAttempt().intValue() > 0) {
                anySectionOverride = true;
                break;
            }
        }
        if (!anySectionOverride) {
            return null;
        }

        // Group in bank order so sections keep their configured order. LinkedHashMap
        // preserves the order sections were first seen (== display order after
        // orderBySection).
        Map<Long, List<AssessmentQuestion>> bySection = new LinkedHashMap<Long, List<AssessmentQuestion>>();
        List<AssessmentQuestion> unsectioned = new ArrayList<AssessmentQuestion>();
        for (AssessmentQuestion question : base) {
            AssessmentSection section = question.getSection();
            if (section == null || section.getSectionId() == null) {
                // Never silently drop a question: legacy questions without a section FK
                // are kept whole and appended after the sectioned ones.
                unsectioned.add(question);
                continue;
            }
            bySection.computeIfAbsent(section.getSectionId(), k -> new ArrayList<AssessmentQuestion>()).add(question);
        }

        List<AssessmentQuestion> drawn = new ArrayList<AssessmentQuestion>();
        for (Map.Entry<Long, List<AssessmentQuestion>> entry : bySection.entrySet()) {
            List<AssessmentQuestion> pool = new ArrayList<AssessmentQuestion>(entry.getValue());
            Integer limit = this.sectionQuestionsPerAttempt(pool);
            int take = Math.min(limit == null ? pool.size() : Math.max(limit.intValue(), 0), pool.size());
            if (take == pool.size()) {
                drawn.addAll(pool);
                continue;
            }
            // Randomization is resolved PER SECTION: a section that switches it off
            // deterministically takes its first-N in bank order even when the
            // assessment-level policy enables randomization. Using only the global flag
            // here silently shuffled sections that had explicitly opted out, so a
            // "randomization off" section handed every student a different paper and its
            // result page then showed questions the student was never served.
            boolean sectionRandomize = this.sectionRandomizationEnabled(pool, randomize);
            if (sectionRandomize) {
                Collections.shuffle(pool, random);
            }
            // With randomization switched off the draw must be DETERMINISTIC: every
            // student gets the same first-N in bank order. Shuffling here regardless of
            // the policy would hand different students different questions out of one
            // shared bank, which is exactly what turning randomization off is meant to
            // prevent -- and it would make a section's paper non-reproducible for review.
            drawn.addAll(pool.subList(0, take));
        }
        drawn.addAll(unsectioned);
        return drawn;
    }

    /**
     * Effective randomization for a section pool: the section's own switch when it has
     * one, otherwise the assessment-level default.
     */
    private boolean sectionRandomizationEnabled(List<AssessmentQuestion> pool, boolean defaultValue) {
        if (pool.isEmpty()) {
            return defaultValue;
        }
        AssessmentSection section = pool.get(0).getSection();
        if (section != null && section.getQuestionRandomizationEnabled() != null) {
            return Boolean.TRUE.equals(section.getQuestionRandomizationEnabled());
        }
        return defaultValue;
    }

    /** The effective "questions per attempt" for a section pool: the section's own value when it has one, else the pool size. */
    private Integer sectionQuestionsPerAttempt(List<AssessmentQuestion> pool) {
        if (pool.isEmpty()) {
            return Integer.valueOf(0);
        }
        AssessmentSection section = pool.get(0).getSection();
        if (section != null && section.getQuestionsPerAttempt() != null
                && section.getQuestionsPerAttempt().intValue() > 0) {
            return section.getQuestionsPerAttempt();
        }
        return Integer.valueOf(pool.size());
    }

    private List<AssessmentQuestion> computeDraw(Assessment assessment, List<AssessmentQuestion> allQuestions, Random random) {
        String kind = this.determineAssessmentKind(assessment);
        boolean mcqLike = "mcq".equals(kind) || "linux".equals(kind) || this.hasMcqQuestions(allQuestions);
        // Read-only lookup: the draw also runs from @Transactional(readOnly = true)
        // report/result paths, and creating the default policy row as a side effect of
        // rendering a report throws "Connection is read-only". The real row is still
        // created by every actual policy entry point (start/apply/update/reset).
        ProctoringPolicy policy = assessment.getAssessmentId() == null ? null
                : this.proctoringPolicyRepository.findByAssessment_AssessmentId(assessment.getAssessmentId()).orElse(null);
        boolean questionRandomizationEnabled = policy == null || Boolean.TRUE.equals(policy.getQuestionRandomizationEnabled());
        // Section-ordered question bank (sections in feed/creation order).
        List<AssessmentQuestion> base = this.orderBySection(allQuestions);
        // BLUEPRINT draw (opt-in): an instructor-activated blueprint decides which
        // questions are drawn. The service returns empty when the paper has no
        // ACTIVE blueprint (or none of its rows resolve), so every legacy path below
        // — per-section draw, configured count, MCQ/Linux all-bank, coding shuffle —
        // behaves exactly as before.
        List<AssessmentQuestion> blueprintDraw = this.blueprintDrawService == null ? null
                : this.blueprintDrawService.resolveDraw(assessment, base, random).orElse(null);
        if (blueprintDraw != null && !blueprintDraw.isEmpty()) {
            return blueprintDraw;
        }
        // PER-SECTION draw: when any section configures its own "questions per attempt"
        // the draw is made per section, so every section always receives the questions it
        // was configured for. The previous single global shuffle could hand a whole
        // section zero questions whenever the assessment-level count was smaller than the
        // number of sections. Returns null when no section overrides, which keeps the
        // existing global behaviour (and every single-section assessment) untouched.
        List<AssessmentQuestion> perSectionDraw = this.computePerSectionDraw(base, random, questionRandomizationEnabled);
        if (perSectionDraw != null) {
            return perSectionDraw;
        }
        // Configured per-attempt question count: draw N random questions from the
        // WHOLE bank (any assessment kind), seeded per attempt, sections kept grouped.
        Integer questionCount = assessment.getQuestionCount();
        if (questionCount != null && questionCount.intValue() > 0) {
            List<AssessmentQuestion> pool = new ArrayList<AssessmentQuestion>(base);
            Collections.shuffle(pool, random);
            int n = Math.min(questionCount.intValue(), pool.size());
            List<AssessmentQuestion> drawn = new ArrayList<AssessmentQuestion>(pool.subList(0, n));
            return this.shuffleWithinSections(drawn, random);
        }
        if (mcqLike || !questionRandomizationEnabled) {
            // Present every question in the bank, randomizing only the per-student
            // ORDER (sections stay grouped) when randomization is enabled.
            if (questionRandomizationEnabled) {
                return this.shuffleWithinSections(base, random);
            }
            return base;
        }
        // A blank "Questions per Attempt" means every question is presented, for
        // every assessment kind. This used to fall back to a legacy 1-EASY +
        // 1-MEDIUM draw for pure-coding assessments, which silently contradicted
        // the configured Total Marks (the student answered 2 questions out of a
        // bank worth N) and made the reported total marks meaningless.
        return this.shuffleWithinSections(base, random);
    }

    private void freezeQuestionSet(AssessmentAttempt attempt, List<AssessmentQuestion> draw) {
        try {
            // Structured freeze: each question is recorded under the SECTION it was drawn
            // for, so the frozen set states the section layout it was built against and the
            // per-section draw is auditable after the fact. Read back by
            // parseFrozenQuestionIds, which still accepts the legacy flat id array written
            // by every pre-section attempt.
            Map<Long, List<Long>> grouped = new LinkedHashMap<Long, List<Long>>();
            for (AssessmentQuestion question : draw) {
                AssessmentSection section = question.getSection();
                Long sectionId = section != null ? section.getSectionId() : null;
                grouped.computeIfAbsent(sectionId, k -> new ArrayList<Long>()).add(question.getQuestionId());
            }
            List<Map<String, Object>> sections = new ArrayList<Map<String, Object>>();
            for (Map.Entry<Long, List<Long>> entry : grouped.entrySet()) {
                Map<String, Object> section = new LinkedHashMap<String, Object>();
                section.put("sectionId", entry.getKey());
                section.put("questionIds", entry.getValue());
                sections.add(section);
            }
            Map<String, Object> payload = new LinkedHashMap<String, Object>();
            payload.put("sections", sections);
            attempt.setQuestionSetJson(this.objectMapper.writeValueAsString(payload));
            if (attempt.getFormCode() == null) {
                int num = attempt.getAttemptNumber() != null ? attempt.getAttemptNumber() : 1;
                String[] forms = {"FORM_A", "FORM_B", "FORM_C", "FORM_D"};
                attempt.setFormCode(forms[Math.floorMod(num - 1, forms.length)]);
            }
            if (attempt.getOptionSeed() == null) {
                attempt.setOptionSeed(attempt.getAttemptId() != null
                        ? attempt.getAttemptId() * 6364136223846793005L + 1442695040888963407L
                        : System.nanoTime());
            }
            this.attemptRepository.save(attempt);
        } catch (Exception ex) {
            // A frozen-set failure must never break the exam — the fallback keeps the
            // live deterministic draw for the remainder of this request.
            log.warn("Could not freeze question set for attempt {}: {}", attempt.getAttemptId(), ex.toString());
        }
    }

    private List<Long> parseFrozenQuestionIds(String json) {
        // Structured format written by freezeQuestionSet:
        //   {"sections":[{"sectionId":1,"questionIds":[10,11]}, ...]}
        // Normalised back to a flat, section-grouped id list so every existing consumer of
        // the frozen set (exam view, scoring denominator, result breakdown, instructor
        // report) keeps working without change.
        try {
            Map<String, Object> payload = this.objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
            Object rawSections = payload.get("sections");
            if (rawSections instanceof List) {
                List<Long> flat = new ArrayList<Long>();
                for (Object rawSection : (List<?>) rawSections) {
                    if (!(rawSection instanceof Map)) {
                        continue;
                    }
                    Object ids = ((Map<?, ?>) rawSection).get("questionIds");
                    if (ids instanceof List) {
                        for (Object id : (List<?>) ids) {
                            if (id instanceof Number) {
                                flat.add(((Number) id).longValue());
                            }
                        }
                    }
                }
                if (!flat.isEmpty()) {
                    return flat;
                }
            }
        } catch (Exception ignored) {
            // Not the structured format — fall through to the legacy flat array.
        }
        try {
            return this.objectMapper.readValue(json, new TypeReference<List<Long>>() {});
        } catch (Exception ex) {
            return null;
        }
    }

    private List<AssessmentQuestion> orderBySectionFromIds(List<Long> ids, Long assessmentId) {
        if (ids == null || ids.isEmpty()) return List.of();
        List<AssessmentQuestion> loaded = this.questionRepository
                .findByQuestionIdInAndAssessment_AssessmentId(ids, assessmentId);
        Map<Long, AssessmentQuestion> byId = new HashMap<Long, AssessmentQuestion>();
        for (AssessmentQuestion q : loaded) byId.put(q.getQuestionId(), q);
        List<AssessmentQuestion> ordered = new ArrayList<AssessmentQuestion>();
        for (Long id : ids) {
            AssessmentQuestion q = byId.get(id);
            if (q != null) ordered.add(q);
        }
        return ordered;
    }

    /**
     * Randomizes the order of questions while keeping sections grouped (sections
     * appear in the input order; the questions INSIDE each section are shuffled
     * with the supplied seeded Random, so each student sees a stable personal order).
     */
    private List<AssessmentQuestion> shuffleWithinSections(List<AssessmentQuestion> sectionOrdered, Random random) {
        if (sectionOrdered == null || sectionOrdered.size() < 2) return sectionOrdered;
        List<AssessmentQuestion> out = new ArrayList<AssessmentQuestion>();
        List<AssessmentQuestion> run = new ArrayList<AssessmentQuestion>();
        String currentSection = null;
        for (AssessmentQuestion q : sectionOrdered) {
            String section = effectiveSectionName(q);
            if (currentSection != null && !section.equals(currentSection)) {
                Collections.shuffle(run, random);
                out.addAll(run);
                run = new ArrayList<AssessmentQuestion>();
            }
            currentSection = section;
            run.add(q);
        }
        if (!run.isEmpty()) {
            Collections.shuffle(run, random);
            out.addAll(run);
        }
        return out;
    }

    /**
     * Evaluates an MCQ answer. For Multiple Answer questions both the stored
     * correctAnswer and the student answer are JSON arrays of option texts and
     * must match exactly (order-insensitive). Standard MCQ compares case-insensitively.
     * Fill-in-the-blank compares case-insensitively; if correctAnswer is a JSON
     * array of strings, the student answer must match any one of them.
     */
    private boolean isMcqAnswerCorrect(AssessmentQuestion question, String studentAnswer) {
        String student = studentAnswer == null ? "" : studentAnswer.trim();
        if (Boolean.TRUE.equals(question.getMultipleAnswer())) {
            String correct = question.getCorrectAnswer() == null ? "" : question.getCorrectAnswer().trim();
            if (correct.isEmpty() || student.isEmpty()) return false;
            try {
                Set<String> correctSet = new HashSet<String>(this.objectMapper.readValue(correct, new TypeReference<List<String>>() {}));
                Set<String> studentSet = new HashSet<String>(this.objectMapper.readValue(student, new TypeReference<List<String>>() {}));
                return !studentSet.isEmpty() && studentSet.equals(correctSet);
            }
            catch (Exception ex) {
                return false;
            }
        }
        String correct = question.getCorrectAnswer() == null ? "" : question.getCorrectAnswer().trim();
        if (student.isEmpty()) return false;
        // FILL_BLANK: correctAnswer may be a JSON array of accepted answers
        if (question.getQuestionType() == AssessmentQuestion.QuestionType.FILL_BLANK && correct.startsWith("[")) {
            try {
                List<String> accepted = this.objectMapper.readValue(correct, new TypeReference<List<String>>() {});
                String lower = student.toLowerCase();
                return accepted.stream().anyMatch(a -> a != null && lower.equals(a.trim().toLowerCase()));
            } catch (Exception ex) {
                // fall through to exact match
            }
        }
        return student.equalsIgnoreCase(correct);
    }

    /**
     * Orders questions by section in feed/creation order — the section sequence is
     * determined by each section's earliest questionId (how the instructor built the
     * assessment), then by id within a section for stability. Section-less questions
     * participate by their own position in that sequence.
     */
    private List<AssessmentQuestion> orderBySection(List<AssessmentQuestion> input) {
        if (input == null || input.isEmpty()) return input;
        List<AssessmentQuestion> byId = new ArrayList<>(input);
        byId.sort(Comparator.comparing(q -> q.getQuestionId()));
        Map<String, Integer> rank = new HashMap<>();
        for (AssessmentQuestion q : byId) {
            String section = effectiveSectionName(q);
            if (!rank.containsKey(section)) {
                rank.put(section, rank.size());
            }
        }
        List<AssessmentQuestion> ordered = new ArrayList<AssessmentQuestion>(input);
        ordered.sort(Comparator.comparingInt((AssessmentQuestion q) -> rank.get(effectiveSectionName(q)).intValue())
                .thenComparing(q -> q.getQuestionId()));
        return ordered;
    }

    /** The section FK is authoritative; sectionName remains a legacy fallback. */
    private String effectiveSectionName(AssessmentQuestion question) {
        if (question.getSection() != null && question.getSection().getTitle() != null) {
            return question.getSection().getTitle().trim();
        }
        return question.getSectionName() == null ? "" : question.getSectionName().trim();
    }

    /** True when at least one question is MCQ-like (has selectable options, is marked multiple-answer, or is FILL_BLANK). */
    private boolean hasMcqQuestions(List<AssessmentQuestion> questions) {
        if (questions == null) return false;
        return questions.stream().anyMatch(this::isMcqShaped);
    }

    /**
     * True when the question ITSELF is MCQ-shaped. Deliberately per-question: an
     * assessment may legitimately mix MCQ and coding sections, so "is this an MCQ
     * assessment" must never decide how an individual question is scored.
     */
    private boolean isMcqShaped(AssessmentQuestion question) {
        if (question == null) return false;
        return (question.getOptionsJson() != null && !question.getOptionsJson().isBlank())
                || Boolean.TRUE.equals(question.getMultipleAnswer())
                || question.getQuestionType() == AssessmentQuestion.QuestionType.FILL_BLANK;
    }

    /**
     * Determines the canonical question format of an assessment from its category/type:
     * "mcq", "linux", or "coding". Assessments without a category AND type are generic
     * and fall back to "coding" (they may still hold a mix of question formats).
     */
    /**
     * The question format an assessment accepts, resolved from its category/type by the
     * shared {@link QuestionFormatResolver} so this gate, the section-scoped CSV parser
     * and the section DTO the UI renders can never disagree.
     */
    private String determineAssessmentKind(Assessment assessment) {
        return QuestionFormatResolver.fromAssessment(assessment);
    }

    /**
     * Whether the assessment-scoped Linux resources (the per-student container and the
     * marked-sheet grader) apply: true when the assessment itself is Linux OR any of
     * its sections is.
     *
     * <p>Previously this was a plain {@code determineAssessmentKind(assessment) ==
     * "linux"} check, which made every Linux resource unreachable in an assessment
     * whose Linux-ness is declared on a section — including the grader, so a Linux
     * section inside a mixed assessment was silently never auto-graded. For a
     * single-section Linux assessment the assessment itself is Linux, so this is
     * unchanged.
     */
    private boolean assessmentUsesLinux(Assessment assessment) {
        if (assessment == null || assessment.getAssessmentId() == null) return false;
        return QuestionFormatResolver.isLinuxCapable(assessment,
                this.assessmentSectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(assessment.getAssessmentId()));
    }

    private AssessmentQuestion toStudentSafeQuestion(AssessmentQuestion question) {
        List<AssessmentTestCase> visibleCases = this.testCaseRepository.findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(question.getQuestionId(), false).stream().map(tc -> AssessmentTestCase.builder().testCaseId(tc.getTestCaseId()).input(tc.getInput()).expectedOutput(tc.getExpectedOutput()).isHidden(false).testCaseOrder(tc.getTestCaseOrder()).build()).toList();
        AssessmentQuestion safeQuestion = new AssessmentQuestion();
        safeQuestion.setQuestionId(question.getQuestionId());
        safeQuestion.setSection(question.getSection());
        safeQuestion.setTitle(question.getTitle());
        safeQuestion.setDescription(question.getDescription());
        safeQuestion.setDifficulty(question.getDifficulty());
        safeQuestion.setInputFormat(question.getInputFormat());
        safeQuestion.setOutputFormat(question.getOutputFormat());
        safeQuestion.setConstraints(question.getConstraints());
        safeQuestion.setSampleInput(question.getSampleInput());
        safeQuestion.setSampleOutput(question.getSampleOutput());
        safeQuestion.setStarterCode(question.getStarterCode());
        safeQuestion.setOptionsJson(question.getOptionsJson());
        safeQuestion.setCorrectAnswer(null);
        safeQuestion.setSectionName(effectiveSectionName(question));
        safeQuestion.setMultipleAnswer(question.getMultipleAnswer());
        String format = QuestionFormatResolver.fromQuestion(question);
        if (QuestionFormatResolver.CODING.equals(format)) {
            safeQuestion.setQuestionType(null);
        } else {
            safeQuestion.setQuestionType(question.getQuestionType());
        }
        // Use section's marksPerQuestion when configured, otherwise the question's own marks
        double marks = this.marksOf(question);
        safeQuestion.setMarks(marks > 0 ? (int) Math.round(marks) : 1);
        safeQuestion.setTestCases(visibleCases);
        return safeQuestion;
    }

    public Map<String, Object> checkAssessmentUnlock(Long assessmentId, Integer userId) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        if (assessment.getStatus() != Assessment.AssessmentStatus.SCHEDULED
                && assessment.getStatus() != Assessment.AssessmentStatus.OPEN
                && assessment.getStatus() != Assessment.AssessmentStatus.PUBLISHED
                && assessment.getStatus() != Assessment.AssessmentStatus.IN_PROGRESS) {
            return Map.of("unlocked", false, "reason", "Assessment is not currently available");
        }
        Course course = assessment.getCourse();
        if (course == null) {
            return Map.of("unlocked", false, "reason", "Assessment is not linked to a course");
        }
        boolean enrolled = this.courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(course.getCourseId(), userId);
        if (!enrolled) {
            return Map.of("unlocked", false, "reason", "You must enroll in the course first");
        }
        // CRITICAL: If assessment is linked to a level, check level-wise progression
        if (assessment.getLevel() != null && levelProgressionServiceProvider.getIfAvailable() != null) {
            Long levelId = assessment.getLevel().getLevelId();
            if (!this.levelProgressionServiceProvider.getObject().isAssessmentEligible(userId, levelId)) {
                return Map.of("unlocked", false, "reason", "Complete the level prerequisites (learning and quiz) before booking this assessment.");
            }
            return Map.of("unlocked", true, "reason", "All prerequisites met");
        }
        // Legacy non-level flow: check module-level sequential unlock
        List<Module> modules = this.moduleRepository.findByCourse_CourseIdOrderByModuleOrderAsc(course.getCourseId());
        if (!modules.isEmpty()) {
            for (Module module : modules) {
                List<Quiz> quizzes = this.quizRepository.findByModule_ModuleId(module.getModuleId());
                if (quizzes.isEmpty() || this.quizAttemptRepository.existsByStudent_UserIdAndQuiz_Module_ModuleIdAndPercentageGreaterThanEqual(userId, module.getModuleId(), 50.0)) continue;
                return Map.of("unlocked", false, "reason", "You must pass the quiz for module: " + module.getTitle());
            }
        }
        return Map.of("unlocked", true, "reason", "All prerequisites met");
    }

    // Default isolation (REPEATABLE READ). SERIALIZABLE made every plain read
    // inside this transaction take a SHARED lock, so two concurrent bookers each
    // held an S lock on the assessment row and then both tried to upgrade it to
    // the FOR UPDATE X lock — an S-to-X upgrade deadlock that failed ~80% of
    // simultaneous bookings (surfaced as raw 500s before the lock guard below).
    // The pessimistic write lock alone serializes bookers; the capacity counts
    // run after it, so they always see committed state.
    /**
     * Creates an attempt from a student booking (new booking system).
     */
    private AssessmentAttempt createAttemptFromBooking(Assessment assessment, User student, StudentBooking booking) {
        long used = this.attemptRepository.countByAssessment_AssessmentIdAndStudent_UserId(
                assessment.getAssessmentId(), student.getUserId());
        AssessmentAttempt previous = this.attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        assessment.getAssessmentId(), student.getUserId()).orElse(null);
        // Register this attempt against the (student, level) cycle counters (V062) — but
        // ONLY the first time this booking claims a seat. This method also runs as the
        // exam-start LAZY CLAIM when the top attempt is terminal (instructor CONTINUE or
        // a reattempt after a termination), and that path must not register a SECOND seat
        // for a booking whose attempt was already counted at book time — repeated
        // terminate + continue cycles would otherwise silently spend several of the
        // student's per-cycle attempts on one seat. A booking with no linked attempt row
        // (pre-V035 legacy bookings) has never claimed its seat, so it registers as before.
        int attemptCycle = 1;
        java.util.List<AssessmentAttempt> bookingAttempts = this.attemptRepository
                .findByBooking_BookingId(booking.getBookingId());
        if (!bookingAttempts.isEmpty()) {
            AssessmentAttempt seatAttempt = bookingAttempts.get(0);
            attemptCycle = seatAttempt.getAttemptCycle() != null ? seatAttempt.getAttemptCycle() : 1;
        } else if (assessment.getLevel() != null && assessment.getLevel().getLevelId() != null) {
            attemptCycle = this.levelProgressionServiceProvider.getObject().getCurrentAttemptCycle(
                    student.getUserId(), assessment.getLevel().getLevelId());
        }
        LocalDateTime deadline = (booking.getSlot() != null) ? booking.getSlot().getEndDateTime() : null;
        // V066: snapshot the slot window on the attempt (see BookingEngine) so the report
        // timeline stays correct after the booking row is removed by retention/cascades.
        LocalDateTime slotStart = (booking.getSlot() != null) ? booking.getSlot().getStartDateTime() : null;
        AssessmentAttempt attempt = AssessmentAttempt.builder()
                .assessment(assessment)
                .student(student)
                // Provenance: link the attempt to the booking that produced it (V045
                // booking_id), matching BookingEngine.createAttemptForBooking. Both writers
                // must set it or the column is NULL and booking lookups degrade to the
                // booked_at proximity guess in findBookingForAttempt.
                .booking(booking)
                .parentAttempt(previous)
                .attemptNumber((int) used + 1)
                .attemptCycle(attemptCycle)
                .status(AssessmentAttempt.AttemptStatus.CREATED)
                .bookedAt(AssessmentSlotTimeUtil.nowDateTime())
                .slotStartAt(slotStart)
                .deadlineAt(deadline)
                .effectiveDeadlineAt(deadline)
                .totalExtensionMinutes(0)
                .build();
        return this.attemptRepository.save(attempt);
    }

    /**
     * Attempts that count against the student's attempt limit: finished attempts
     * (COMPLETED) plus unattended (EXPIRED) no-show bookings from the new booking system.
     */
    public long attemptsUsedForLimit(Long assessmentId, Integer userId) {
        long finished = this.attemptRepository.countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(
                assessmentId, userId, AssessmentAttempt.AttemptStatus.COMPLETED);
        long noShows = this.studentBookingRepository
                .countByStudent_UserIdAndAssessment_AssessmentIdAndStatus(
                        userId, assessmentId, StudentBooking.BookingStatus.EXPIRED);
        return finished + noShows;
    }

    /**
     * Grants a time extension to an in-progress or eligible attempt.
     * <p>
     * Only attempts in a non-terminal state (CREATED, ELIGIBLE, STARTED, IN_PROGRESS)
     * can be extended. COMPLETED, SUBMITTED, EVALUATING, ABANDONED, TERMINATED,
     * INVALIDATED, and EXPIRED attempts cannot be extended unless an explicit
     * override policy permits it (not currently implemented).
     * </p>
     * <p>
     * The extension is stored as an immutable audit record. The attempt's
     * {@code effectiveDeadlineAt} and {@code totalExtensionMinutes} are updated
     * to reflect the new deadline. The original slot configuration is NOT modified.
     * </p>
     *
     * @param assessmentId the assessment ID
     * @param userId the student's user ID
     * @param extensionMinutes the number of minutes to extend (must be > 0)
     * @param reason the instructor/admin reason for the extension
     * @param grantedBy the email of the instructor/admin granting the extension
     * @return the created TimeExtension record
     */
    @Transactional
    public TimeExtension grantTimeExtension(Long assessmentId, Integer userId,
                                            Integer extensionMinutes, String reason, String grantedBy) {
        // Validate inputs
        if (extensionMinutes == null || extensionMinutes <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Extension minutes must be greater than 0");
        }
        if (reason == null || reason.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reason is required for time extension");
        }
        if (grantedBy == null || grantedBy.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Granted by (instructor/admin email) is required");
        }

        // Verify the grantor is an instructor or admin
        User grantor = this.authorizationPolicyService.requireUser(grantedBy);
        this.authorizationPolicyService.assertInstructorOrAdmin(grantor);

        // Verify the grantor has access to this assessment
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, grantedBy);

        // Find the startable attempt for this student
        AssessmentAttempt attempt = this.resolveStartableAttempt(assessmentId, userId, null);
        if (attempt == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No active attempt found for this student");
        }

        // Check attempt status — only non-terminal attempts can be extended
        AssessmentAttempt.AttemptStatus status = attempt.getStatus();
        if (status == AssessmentAttempt.AttemptStatus.COMPLETED
                || status == AssessmentAttempt.AttemptStatus.SUBMITTED
                || status == AssessmentAttempt.AttemptStatus.EVALUATING
                || status == AssessmentAttempt.AttemptStatus.ABANDONED
                || status == AssessmentAttempt.AttemptStatus.TERMINATED
                || status == AssessmentAttempt.AttemptStatus.INVALIDATED
                || status == AssessmentAttempt.AttemptStatus.EXPIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot extend a " + status.name() + " attempt. Only active attempts (CREATED, ELIGIBLE, STARTED, IN_PROGRESS) may be extended.");
        }

        // Determine the current effective deadline (or original deadline if no prior extensions)
        LocalDateTime currentDeadline = attempt.getEffectiveDeadlineAt() != null
                ? attempt.getEffectiveDeadlineAt()
                : attempt.getDeadlineAt();

        if (currentDeadline == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot extend attempt: no deadline set");
        }

        // Calculate new deadline
        LocalDateTime newDeadline = currentDeadline.plusMinutes(extensionMinutes);

        // Prevent duplicate/conflicting extensions — if there's a latest extension
        // that hasn't been "consumed" (i.e., its new deadline is still in the future
        // from the original), we can still stack extensions but log it.
        // We simply allow stacking — each extension adds to the previous effective deadline.

        // Mark previous latest extension as no longer latest
        List<TimeExtension> existingExtensions = this.timeExtensionRepository.findByAttempt_AttemptIdOrderByGrantedAtDesc(attempt.getAttemptId());
        if (!existingExtensions.isEmpty()) {
            TimeExtension latest = existingExtensions.get(0);
            if (latest.getIsLatest() != null && latest.getIsLatest()) {
                latest.setIsLatest(false);
                this.timeExtensionRepository.save(latest);
            }
        }

        // Create the new extension record
        TimeExtension extension = TimeExtension.builder()
                .attempt(attempt)
                .originalDeadline(currentDeadline)
                .extensionMinutes(extensionMinutes)
                .newDeadline(newDeadline)
                .reason(reason)
                .grantedBy(grantedBy)
                .grantedAt(AssessmentSlotTimeUtil.nowDateTime())
                .isLatest(true)
                .build();
        extension = this.timeExtensionRepository.save(extension);

        // Update attempt with new effective deadline and total extension minutes
        int previousTotal = attempt.getTotalExtensionMinutes() != null ? attempt.getTotalExtensionMinutes() : 0;
        int totalExtensionMinutes = previousTotal + extensionMinutes;
        attempt.setEffectiveDeadlineAt(newDeadline);
        attempt.setTotalExtensionMinutes(totalExtensionMinutes);
        this.attemptRepository.save(attempt);

        // Audit log
        this.auditLogService.logEvent(
                grantedBy,
                grantor.getRole().name(),
                "TIME_EXTENSION",
                String.valueOf(attempt.getAttemptId()),
                "TIME_EXTENSION_GRANTED",
                Map.of("originalDeadline", currentDeadline.toString()),
                Map.of("newDeadline", newDeadline.toString(), "extensionMinutes", extensionMinutes),
                null,
                null,
                "Time extension granted: " + reason);

        // Push real-time update to the student's active proctoring session so
        // their timer immediately reflects the extended deadline.
        try {
            List<ProctoringSession.SessionStatus> activeSessionStatuses = List.of(
                    ProctoringSession.SessionStatus.APPROVED,
                    ProctoringSession.SessionStatus.IN_PROGRESS,
                    ProctoringSession.SessionStatus.RECONNECTED);
            this.proctoringSessionRepository
                    .findByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
                            assessmentId, userId, activeSessionStatuses)
                    .ifPresent(session -> {
                        long remainingMinutes = java.time.Duration.between(
                                AssessmentSlotTimeUtil.nowDateTime(), newDeadline).toMinutes();
                        Map<String, Object> payload = new java.util.HashMap<>();
                        payload.put("event", "TIME_EXTENSION_GRANTED");
                        payload.put("eventType", "TIME_EXTENSION_GRANTED");
                        payload.put("sessionId", session.getSessionId());
                        payload.put("assessmentId", assessmentId);
                        payload.put("remainingMinutes", Math.max(0, remainingMinutes));
                        payload.put("extensionMinutes", extensionMinutes);
                        payload.put("newDeadline", newDeadline.toString());
                        payload.put("totalExtensionMinutes", totalExtensionMinutes);
                        this.messagingTemplate.convertAndSend(
                                "/topic/proctoring/session/" + session.getSessionId() + "/status",
                                payload);
                    });
        } catch (Exception ex) {
            // WebSocket push is best-effort; do not fail the extension grant.
            log.warn("Failed to push time extension to student session: {}", ex.getMessage());
        }

        return extension;
    }

    /**
     * Retrieves all time extensions for a specific student's attempt on an assessment.
     *
     * @param assessmentId the assessment ID
     * @param userId the student's user ID
     * @return list of time extensions ordered by grant date (newest first)
     */
    @Transactional(readOnly = true)
    public List<TimeExtension> getTimeExtensions(Long assessmentId, Integer userId) {
        AssessmentAttempt attempt = this.attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId)
                .orElse(null);
        if (attempt == null) {
            return List.of();
        }
        return this.timeExtensionRepository.findByAttempt_AttemptIdOrderByGrantedAtDesc(attempt.getAttemptId());
    }

    /**
     * Grants a time extension to ALL eligible active attempts within a specific
     * time slot. Each affected student's effective deadline is extended and a
     * per-attempt audit record is created. The original assessment duration and
     * slot configuration are NOT modified.
     *
     * @param assessmentId the assessment ID
     * @param slotId the slot to extend (all active attempts in this slot)
     * @param extensionMinutes the number of minutes to extend (must be > 0)
     * @param reason the instructor/admin reason for the extension
     * @param grantedBy the email of the instructor/admin granting the extension
     * @return list of created TimeExtension records (one per affected attempt)
     */
    @Transactional
    public List<TimeExtension> grantSlotTimeExtension(Long assessmentId, Long slotId,
                                                      Integer extensionMinutes, String reason, String grantedBy) {
        // Validate inputs
        if (extensionMinutes == null || extensionMinutes <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Extension minutes must be greater than 0");
        }
        if (reason == null || reason.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reason is required for time extension");
        }
        if (grantedBy == null || grantedBy.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Granted by (instructor/admin email) is required");
        }

        // Verify the grantor is an instructor or admin
        User grantor = this.authorizationPolicyService.requireUser(grantedBy);
        this.authorizationPolicyService.assertInstructorOrAdmin(grantor);

        // Verify the grantor has access to this assessment
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, grantedBy);

        // Find all active attempts for this assessment that are linked to bookings in this slot
        List<AssessmentAttempt.AttemptStatus> activeAttemptStatuses = List.of(
                AssessmentAttempt.AttemptStatus.CREATED,
                AssessmentAttempt.AttemptStatus.ELIGIBLE,
                AssessmentAttempt.AttemptStatus.STARTED,
                AssessmentAttempt.AttemptStatus.IN_PROGRESS);
        List<AssessmentAttempt> activeAttempts = new ArrayList<>();
        // Find active bookings for this slot
        List<StudentBooking> slotBookings = this.studentBookingRepository.findBySlot_SlotIdAndStatusIn(slotId, ACTIVE_BOOKING_STATUSES);
        if (slotBookings.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No active bookings found in this slot to extend");
        }
        for (StudentBooking sb : slotBookings) {
            this.attemptRepository
                    .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                            assessmentId, sb.getStudent().getUserId())
                    .filter(a -> activeAttemptStatuses.contains(a.getStatus()))
                    .ifPresent(activeAttempts::add);
        }

        if (activeAttempts.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No active attempts found in this slot to extend");
        }

        List<TimeExtension> createdExtensions = new ArrayList<>();

        for (AssessmentAttempt attempt : activeAttempts) {
            // Determine the current effective deadline
            LocalDateTime currentDeadline = attempt.getEffectiveDeadlineAt() != null
                    ? attempt.getEffectiveDeadlineAt()
                    : attempt.getDeadlineAt();
            if (currentDeadline == null) {
                continue; // Skip attempts with no deadline set
            }

            // Calculate new deadline
            LocalDateTime newDeadline = currentDeadline.plusMinutes(extensionMinutes);

            // Mark previous latest extension as no longer latest
            List<TimeExtension> existingExtensions = this.timeExtensionRepository
                    .findByAttempt_AttemptIdOrderByGrantedAtDesc(attempt.getAttemptId());
            if (!existingExtensions.isEmpty()) {
                TimeExtension latest = existingExtensions.get(0);
                if (latest.getIsLatest() != null && latest.getIsLatest()) {
                    latest.setIsLatest(false);
                    this.timeExtensionRepository.save(latest);
                }
            }

            // Create the extension record with SLOT scope
            TimeExtension extension = TimeExtension.builder()
                    .attempt(attempt)
                    .originalDeadline(currentDeadline)
                    .extensionMinutes(extensionMinutes)
                    .newDeadline(newDeadline)
                    .reason(reason)
                    .grantedBy(grantedBy)
                    .grantedAt(AssessmentSlotTimeUtil.nowDateTime())
                    .isLatest(true)
                    .extensionScope(TimeExtension.ExtensionScope.SLOT)
                    .build();
            extension = this.timeExtensionRepository.save(extension);
            createdExtensions.add(extension);

            // Update attempt with new effective deadline
            int previousTotal = attempt.getTotalExtensionMinutes() != null ? attempt.getTotalExtensionMinutes() : 0;
            int totalExt = previousTotal + extensionMinutes;
            attempt.setEffectiveDeadlineAt(newDeadline);
            attempt.setTotalExtensionMinutes(totalExt);
            this.attemptRepository.save(attempt);

            // Push real-time update to the student's active proctoring session
            try {
                List<ProctoringSession.SessionStatus> activeSessionStatuses = List.of(
                            ProctoringSession.SessionStatus.APPROVED,
                        ProctoringSession.SessionStatus.IN_PROGRESS,
                        ProctoringSession.SessionStatus.RECONNECTED);
                this.proctoringSessionRepository
                        .findByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
                                assessmentId, attempt.getStudent().getUserId(), activeSessionStatuses)
                        .ifPresent(session -> {
                            long remainingMinutes = java.time.Duration.between(
                                    AssessmentSlotTimeUtil.nowDateTime(), newDeadline).toMinutes();
                            Map<String, Object> payload = new java.util.HashMap<>();
                            payload.put("event", "TIME_EXTENSION_GRANTED");
                            payload.put("eventType", "TIME_EXTENSION_GRANTED");
                            payload.put("sessionId", session.getSessionId());
                            payload.put("assessmentId", assessmentId);
                            payload.put("remainingMinutes", Math.max(0, remainingMinutes));
                            payload.put("extensionMinutes", extensionMinutes);
                            payload.put("newDeadline", newDeadline.toString());
                            payload.put("totalExtensionMinutes", totalExt);
                            payload.put("scope", "SLOT");
                            this.messagingTemplate.convertAndSend(
                                    "/topic/proctoring/session/" + session.getSessionId() + "/status",
                                    payload);
                        });
            } catch (Exception ex) {
                log.warn("Failed to push slot extension to student session {}: {}",
                        attempt.getStudent().getUserId(), ex.getMessage());
            }
        }

        // Audit log for the slot-level extension
        this.auditLogService.logEvent(
                grantedBy,
                grantor.getRole().name(),
                "TIME_EXTENSION",
                String.valueOf(slotId),
                "SLOT_TIME_EXTENSION_GRANTED",
                Map.of("scope", "SLOT", "slotId", slotId, "affectedAttempts", createdExtensions.size()),
                Map.of("extensionMinutes", extensionMinutes, "newDeadline", "varies per student"),
                null,
                null,
                "Slot-level time extension granted: " + reason);

        return createdExtensions;
    }

    /**
     * Retrieves all time extensions for a specific time slot.
     *
     * @param slotId the slot ID
     * @return list of time extensions ordered by grant date (newest first)
     */
    @Transactional(readOnly = true)
    public List<TimeExtension> getSlotTimeExtensions(Long slotId) {
        // Slot-level extensions are no longer supported; return empty.
        return java.util.Collections.emptyList();
    }







    /**
     * Auto-scores a Linux assessment by evaluating each question's verification
     * logic against the student's final container state.
     *
     * <p><b>State-based, command-syntax-independent.</b> The verifier never looks at
     * the command text the student typed; it only inspects the resulting system
     * state (files, permissions, ownership, processes, services, environment
     * variables, ...) inside the SAME student container that the terminal wrote to.
     *
     * <p>Verifier resolution per question (in section order):
     * <ol>
     *   <li>the question's own hidden {@code verificationScript} (instructor-set),
     *   <li>the bundled default {@code linux/verifiers/q<N>.sh} for the standard
     *       L1 question set,
     *   <li>nothing — the question is left untouched.
     * </ol>
     * When the instructor configured a CUSTOM assessment-wide marked sheet, that
     * legacy script runs once and its positional {@code Q<N> Passed|Failed|Partial}
     * lines decide every question (unchanged legacy behavior).
     *
     * <p>Each verifier is a bash script streamed to {@code bash -s} inside the
     * student's container (same container the terminal used). It prints structured
     * {@code CHECK|id|PASS|FAIL|message} lines; a question is PASSED when every
     * check passes, PARTIAL when some pass, FAILED otherwise (a script with no
     * CHECK lines falls back to an optional {@code RESULT|PASS|FAIL} line, then to
     * its exit code). PASSED scores 100, PARTIAL scores proportionally to the
     * passed checks, FAILED scores 0 — every question still counts in the
     * denominator so a skipped task cannot inflate the percentage.
     *
     * <p>If the container is unavailable no verifier can run: script submissions
     * are reset to PENDING (never shown as Passed) and evaluation reports
     * {@code false} so the manual-review fallback is used.
     *
     * @return true when evaluation actually ran and produced outcomes; false when
     *         it could not run (not a Linux assessment, no verifier material,
     *         container unavailable).
     */
    private boolean evaluateLinuxMarkedSheet(Assessment assessment, User student, LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion) {
        if (!this.assessmentUsesLinux(assessment)) return false;
        Long assessmentId = assessment.getAssessmentId();
        Integer userId = student.getUserId();
        List<AssessmentQuestion> ordered = this.orderBySection(this.questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(assessmentId));
        if (ordered.isEmpty()) return false;

        // Grade ONLY the questions that actually belong to a Linux section. A mixed
        // assessment (coding + mcq + linux) reaches this method because it contains a
        // Linux section, and the per-question verifier falls back to a BUNDLED script
        // chosen by position — grading the coding questions here would overwrite their
        // real Judge0 outcome with a Linux verifier result. For a single-section Linux
        // assessment every question is a Linux question, so this filter keeps the
        // previous behaviour exactly (including the positional Q1..Qn mapping).
        List<AssessmentQuestion> linuxQuestions = ordered.stream()
                .filter(q -> QuestionFormatResolver.LINUX.equals(QuestionFormatResolver.fromQuestion(q)))
                .toList();
        if (linuxQuestions.isEmpty()) return false;
        ordered = linuxQuestions;

        // Legacy path: the instructor saved a CUSTOM assessment-wide marked sheet.
        // Run it once against the container; Q1..QN map positionally to the
        // section-ordered questions, exactly as before.
        String customSheet = assessment.getLinuxMarkedSheet() != null && !assessment.getLinuxMarkedSheet().isBlank()
                ? assessment.getLinuxMarkedSheet() : null;
        if (customSheet != null) {
            Map<Integer, String> outcomes = runLegacyMarkedSheet(assessment, student, customSheet);
            if (outcomes == null) {
                // Marked sheet could not run / produced no outcome lines — reset stale
                // auto-eval results so a reattempt cannot inherit them.
                this.resetStaleScriptOutcomes(latestPerQuestion);
                return false;
            }
            for (int i = 0; i < ordered.size(); i++) {
                String outcome = outcomes.get(i + 1);
                if (outcome == null) continue;
                boolean passed = "Passed".equals(outcome);
                boolean partial = "Partial".equals(outcome);
                upsertLinuxSubmission(assessment, student, ordered.get(i), latestPerQuestion,
                        passed ? AssessmentSubmission.SubmissionStatus.PASSED
                                : partial ? AssessmentSubmission.SubmissionStatus.PARTIAL
                                : AssessmentSubmission.SubmissionStatus.FAILED,
                        passed ? 100.0 : (partial ? this.partialCreditScore(assessment, ordered.get(i)) : 0.0),
                        "Q" + (i + 1) + " " + outcome, null);
            }
            return true;
        }

        // Default path: per-question structured verifiers evaluated in the same
        // container the student's terminal wrote to.
        boolean anyEvaluated = false;
        for (int i = 0; i < ordered.size(); i++) {
            AssessmentQuestion question = ordered.get(i);
            String verifier = resolvePerQuestionVerifier(question, i + 1);
            if (verifier == null) continue;
            Map<String, Object> run = this.linuxEnvironmentService.runMarkedSheet(assessmentId, userId, verifier);
            if (run == null) {
                // Container gone mid-evaluation — treat exactly like the unavailable
                // case: reset stale outcomes and report not-evaluated.
                this.resetStaleScriptOutcomes(latestPerQuestion);
                return false;
            }
            String output = run.get("output") == null ? "" : run.get("output").toString();
            Integer exitCode = run.get("exitCode") == null ? -1 : ((Number) run.get("exitCode")).intValue();
            LinuxVerifierResult parsed = parseVerifierOutput(output, exitCode);
            if (parsed == null) continue; // verifier produced no outcome — leave the question as-is
            // Apply the instructor-configured partial-credit rule: a PARTIAL outcome
            // earns the configured fixed marks (0 = no partial credit) instead of the
            // verifier's proportional percentage.
            double finalScore = parsed.status == AssessmentSubmission.SubmissionStatus.PARTIAL
                    ? this.partialCreditScore(assessment, question) : parsed.score;
            upsertLinuxSubmission(assessment, student, question, latestPerQuestion,
                    parsed.status, finalScore, parsed.outputJson, parsed.checks);
            anyEvaluated = true;
        }
        return anyEvaluated;
    }

    /** Runs a legacy assessment-wide marked sheet and returns its positional Q&lt;N&gt; → outcome map (null when it cannot run). */
    private Map<Integer, String> runLegacyMarkedSheet(Assessment assessment, User student, String script) {
        Map<String, Object> run = this.linuxEnvironmentService.runMarkedSheet(assessment.getAssessmentId(), student.getUserId(), script);
        if (run == null) return null;
        String output = run.get("output") == null ? "" : run.get("output").toString();
        Map<Integer, String> outcomes = new HashMap<>();
        for (String line : output.split("\\n")) {
            Matcher matcher = MARKED_SHEET_QUESTION_PATTERN.matcher(line);
            if (matcher.find()) {
                outcomes.put(Integer.parseInt(matcher.group(1)), matcher.group(2));
            }
        }
        if (outcomes.isEmpty()) return null;
        return outcomes;
    }

    /**
     * Resolves the hidden verifier for a Linux question: the question's own
     * {@code verificationScript} wins, otherwise the bundled default for its
     * position in the section-ordered question list. Returns null when neither
     * exists (the question is then left unevaluated).
     */
    private String resolvePerQuestionVerifier(AssessmentQuestion question, int position) {
        if (question.getVerificationScript() != null && !question.getVerificationScript().isBlank()) {
            return question.getVerificationScript();
        }
        try (InputStream is = new ClassPathResource("linux/verifiers/q" + position + ".sh").getInputStream()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Parses a verifier's stdout into per-check outcomes. Structured lines are
     * {@code CHECK|id|PASS|FAIL|message}; an optional {@code RESULT|PASS|FAIL} line
     * overrides when no CHECK lines exist, and the script exit code is the final
     * fallback (0 = passed). Returns null when the verifier produced no outcome at
     * all (no CHECK lines, no RESULT line and a non-zero exit code are still an
     * outcome — a "failed" script).
     */
    private LinuxVerifierResult parseVerifierOutput(String output, int exitCode) {
        List<LinuxCheck> checks = new ArrayList<>();
        Boolean resultOverride = null;
        if (output != null) {
            for (String line : output.split("\\n")) {
                Matcher cm = VERIFIER_CHECK_PATTERN.matcher(line.trim());
                if (cm.matches()) {
                    checks.add(new LinuxCheck(cm.group(1), "PASS".equals(cm.group(2)),
                            cm.group(3) == null ? "" : cm.group(3)));
                    continue;
                }
                Matcher rm = VERIFIER_RESULT_PATTERN.matcher(line.trim());
                if (rm.matches()) {
                    resultOverride = "PASS".equals(rm.group(1));
                }
            }
        }
        if (checks.isEmpty() && resultOverride == null && exitCode != 0) {
            // Script ran, emitted nothing structured, and exited non-zero → failed.
            return new LinuxVerifierResult(AssessmentSubmission.SubmissionStatus.FAILED, 0.0, checks, "0 of 0 requirements met.");
        }
        AssessmentSubmission.SubmissionStatus status;
        double score;
        if (!checks.isEmpty()) {
            long passed = checks.stream().filter(c -> c.passed).count();
            if (passed == checks.size()) {
                status = AssessmentSubmission.SubmissionStatus.PASSED;
                score = 100.0;
            } else if (passed > 0) {
                status = AssessmentSubmission.SubmissionStatus.PARTIAL;
                score = Math.round(100.0 * passed / checks.size());
            } else {
                status = AssessmentSubmission.SubmissionStatus.FAILED;
                score = 0.0;
            }
        } else if (resultOverride != null) {
            status = resultOverride ? AssessmentSubmission.SubmissionStatus.PASSED : AssessmentSubmission.SubmissionStatus.FAILED;
            score = resultOverride ? 100.0 : 0.0;
        } else {
            status = AssessmentSubmission.SubmissionStatus.PASSED;
            score = 100.0;
        }
        StringBuilder summary = new StringBuilder();
        int total = checks.size();
        long passed = checks.stream().filter(c -> c.passed).count();
        if (status == AssessmentSubmission.SubmissionStatus.PASSED) {
            summary.append("All requirements met.");
        } else if (status == AssessmentSubmission.SubmissionStatus.PARTIAL) {
            summary.append(passed).append(" of ").append(total).append(" requirements met.");
        } else {
            summary.append(total == 0 ? "No requirements were satisfied." : "No requirements were satisfied (0 of " + total + ").");
        }
        return new LinuxVerifierResult(status, score, checks, summary.toString());
    }

    /**
     * Instructor-configured partial-credit rule for a PARTIAL Linux task result.
     * {@code partialCredit} is a fixed marks value awarded for a PARTIAL outcome
     * (0 = no partial credit). Expressed on the stored percentage-like score
     * scale: (partialCredit ÷ question marks) × 100, clamped to [0, 100]. A null
     * setting means the instructor never enabled partial credit, so a PARTIAL
     * result earns 0 marks (matching the Assessment.partialCredit contract).
     */
    private double partialCreditScore(Assessment assessment, AssessmentQuestion question) {
        Integer partialCredit = assessment.getPartialCredit();
        if (partialCredit == null) {
            return 0.0;
        }
        double marks = this.marksOf(question);
        double pct = partialCredit.doubleValue() / marks * 100.0;
        return Math.max(0.0, Math.min(100.0, pct));
    }

    /** Persists (or creates) the script submission for a question with the computed outcome and check details. */
    private void upsertLinuxSubmission(Assessment assessment, User student, AssessmentQuestion question,
                                       LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion,
                                       AssessmentSubmission.SubmissionStatus status, double score,
                                       String output, List<LinuxCheck> checks) {
        AssessmentSubmission sub = latestPerQuestion.get(question.getQuestionId());
        if (sub == null) {
            sub = AssessmentSubmission.builder().assessment(assessment).question(question).student(student).build();
        }
        int totalChecks = checks == null ? 1 : checks.size();
        int passedChecks = checks == null ? (status == AssessmentSubmission.SubmissionStatus.PASSED ? 1 : 0)
                : (int) checks.stream().filter(c -> c.passed).count();
        sub.setLanguage("script");
        sub.setSourceCode(sub.getSourceCode() == null ? "" : sub.getSourceCode());
        sub.setScore(score);
        sub.setTotalTestCases(totalChecks);
        sub.setTotalPassed(passedChecks);
        sub.setVisibleTestsPassed(0);
        sub.setHiddenTestsPassed(status == AssessmentSubmission.SubmissionStatus.PASSED ? 1 : 0);
        sub.setStatus(status);
        sub.setOutput(output);
        sub.setError(null);
        this.submissionRepository.save(sub);
        latestPerQuestion.putIfAbsent(question.getQuestionId(), sub);
    }

    /** Structured verifier outcome for one Linux question. */
    private static final class LinuxVerifierResult {
        final AssessmentSubmission.SubmissionStatus status;
        final double score;
        final List<LinuxCheck> checks;
        final String outputJson;

        LinuxVerifierResult(AssessmentSubmission.SubmissionStatus status, double score,
                            List<LinuxCheck> checks, String summary) {
            this.status = status;
            this.score = score;
            this.checks = checks;
            this.outputJson = buildOutputJson(checks, summary);
        }

        private static String buildOutputJson(List<LinuxCheck> checks, String summary) {
            try {
                Map<String, Object> json = new LinkedHashMap<>();
                json.put("summary", summary);
                List<Map<String, Object>> checkJson = new ArrayList<>();
                for (LinuxCheck c : checks) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", c.id);
                    m.put("passed", c.passed);
                    m.put("message", c.message);
                    checkJson.add(m);
                }
                json.put("checks", checkJson);
                return new ObjectMapper().writeValueAsString(json);
            } catch (Exception e) {
                return summary;
            }
        }
    }

    /** One CHECK|… structured verification requirement. */
    private static final class LinuxCheck {
        final String id;
        final boolean passed;
        final String message;

        LinuxCheck(String id, boolean passed, String message) {
            this.id = id;
            this.passed = passed;
            this.message = message;
        }
    }

    /**
     * Resets script submissions whose status was set by a PREVIOUS attempt's
     * auto-evaluation back to PENDING. Called when the marked sheet cannot run
     * (container unavailable) or produces no outcome lines, so a reattempt that
     * produced no new work cannot inherit the prior attempt's PASSED/FAILED
     * scores. Manually-typed answers are saved as PENDING and stay PENDING.
     */
    private void resetStaleScriptOutcomes(LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion) {
        for (AssessmentSubmission sub : latestPerQuestion.values()) {
            if (!"script".equalsIgnoreCase(sub.getLanguage())
                    || sub.getStatus() == AssessmentSubmission.SubmissionStatus.PENDING) {
                continue;
            }
            sub.setScore(0.0);
            sub.setTotalTestCases(0);
            sub.setTotalPassed(0);
            sub.setVisibleTestsPassed(0);
            sub.setHiddenTestsPassed(0);
            sub.setStatus(AssessmentSubmission.SubmissionStatus.PENDING);
            sub.setOutput(null);
            sub.setError(null);
            this.submissionRepository.save(sub);
        }
    }

    /** Owner-gated read of the assessment's Linux marked sheet (null = bundled per-question verifiers). */
    public Map<String, Object> getLinuxMarkedSheet(Long assessmentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = this.getAssessmentById(assessmentId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("script", assessment.getLinuxMarkedSheet());
        result.put("isDefault", assessment.getLinuxMarkedSheet() == null || assessment.getLinuxMarkedSheet().isBlank());
        return result;
    }

    /** Owner-gated save of the assessment's Linux marked sheet. Blank reverts to the bundled default. */
    @Transactional
    public Map<String, Object> updateLinuxMarkedSheet(Long assessmentId, String script, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = this.getAssessmentById(assessmentId);
        if (script != null && script.isBlank()) script = null;
        assessment.setLinuxMarkedSheet(script);
        this.assessmentRepository.save(assessment);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("script", assessment.getLinuxMarkedSheet());
        result.put("isDefault", assessment.getLinuxMarkedSheet() == null || assessment.getLinuxMarkedSheet().isBlank());
        return result;
    }

    /**
     * Shared scoring for the latest-per-question submission set. MCQ answers are
     * re-scored from the stored option text (they are saved as PENDING/0 and must
     * be evaluated here). Linux script answers are included ONLY when they were
     * auto-evaluated against their check commands ({@code evaluateLinuxScriptSubmissions})
     * — i.e. their status is PASSED or FAILED. Script answers still in PENDING have
     * not been evaluated (no check command / container unavailable) and need manual
     * review, so they are excluded from the score denominator. Returns the aggregate
     * totalScore and the scorable denominator.
     *
     * @param attempt the attempt being graded — its FROZEN question set defines the
     *                denominator, so a reattempt is never scored against another
     *                attempt's draw. This is the write path, so an as-yet-unfrozen
     *                draw is persisted here.
     */
    private ScoredSubmissions scoreLatestSubmissions(Long assessmentId, Integer userId, LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion, AssessmentAttempt attempt) {
        Assessment scoringAssessment = this.getAssessmentById(assessmentId);
        this.rescoreMcqSubmissions(scoringAssessment, latestPerQuestion);
        return this.accumulateScores(scoringAssessment, latestPerQuestion, attempt);
    }

    /**
     * Re-scores the stored MCQ answers in place and persists them. MCQ answers are saved
     * PENDING/0 (they must be evaluated against the question's options), so this is the
     * only place their outcome is written.
     *
     * <p>The negative-marking percentage is read from each question's OWN section, so
     * sections priced at different rates are no longer deducted at a single global rate.
     */
    private void rescoreMcqSubmissions(Assessment scoringAssessment, LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion) {
        for (AssessmentSubmission sub : latestPerQuestion.values()) {
            // Detached answers (their question was deleted) cannot be re-scored —
            // skip them so scoring never dereferences a null question.
            if (sub.getQuestion() == null) continue;
            if (!"mcq".equalsIgnoreCase(sub.getLanguage())) continue;
            AssessmentQuestion question = this.questionRepository.findById(sub.getQuestion().getQuestionId()).orElse(null);
            String studentAnswer = sub.getSourceCode() != null ? sub.getSourceCode().trim() : "";
            boolean isCorrect = question != null && this.isMcqAnswerCorrect(question, studentAnswer);
            double negativeMarking = question != null
                    ? this.negativeMarkingPercentFor(scoringAssessment, question)
                    : 0.0d;
            sub.setScore(isCorrect ? 100.0 : -negativeMarking);
            sub.setTotalTestCases(1);
            sub.setTotalPassed(isCorrect ? 1 : 0);
            sub.setVisibleTestsPassed(isCorrect ? 1 : 0);
            sub.setHiddenTestsPassed(0);
            sub.setStatus(isCorrect ? AssessmentSubmission.SubmissionStatus.PASSED : AssessmentSubmission.SubmissionStatus.FAILED);
            sub.setOutput(isCorrect ? "Correct" : "Incorrect");
            this.submissionRepository.save(sub);
        }
    }

    /**
     * Collects the per-question grades the OBE attainment writer freezes (Phase 7).
     *
     * <p>It reuses {@link #readOnlyAssignedQuestions} and {@link #gradeQuestion} — the
     * exact pair the section/overall scoring pass used — so the frozen per-outcome marks
     * can never disagree with the result that was published. Read-only: it never freezes
     * a question set as a side effect of grading.</p>
     */
    private List<AssessmentObeAttainmentService.GradedQuestion> collectGradedQuestionsForObe(
            Assessment assessment,
            AssessmentAttempt attempt,
            Map<Long, AssessmentSubmission> latestPerQuestion) {
        List<AssessmentObeAttainmentService.GradedQuestion> graded =
                new ArrayList<AssessmentObeAttainmentService.GradedQuestion>();
        List<AssessmentQuestion> questions;
        try {
            questions = this.readOnlyAssignedQuestions(assessment, attempt);
        } catch (Exception ex) {
            // Without a resolvable question set there is nothing to attribute. The
            // attainment service still records the paper as LEGACY, which is truthful.
            log.debug("Could not resolve the question set for OBE attainment: {}", ex.toString());
            return graded;
        }
        if (questions == null) {
            return graded;
        }
        for (AssessmentQuestion question : questions) {
            if (question == null || question.getQuestionId() == null) {
                continue;
            }
            AssessmentSubmission submission = latestPerQuestion != null
                    ? latestPerQuestion.get(question.getQuestionId()) : null;
            QuestionMark mark = this.gradeQuestion(assessment, question, submission);
            graded.add(new AssessmentObeAttainmentService.GradedQuestion(
                    question.getQuestionId(), mark.netMarks, mark.maxMarks,
                    mark.inDenominator, mark.outcome));
        }
        return graded;
    }

    /**
     * The PURE scoring step: every latest-per-question submission plus every unanswered
     * assigned question, priced by the shared section-wise core.
     *
     * <p>No writes, so the live section-progress endpoint and the final submission run
     * this exact method and therefore cannot disagree — the live figure the student sees
     * is produced by the same rules that later persist the result.
     */
    private ScoredSubmissions accumulateScores(Assessment scoringAssessment, LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion, AssessmentAttempt attempt) {
        // Section-wise paper: the total is the SUM OF THE SECTION MAXIMA, and each section
        // is priced by its own rules, so the overall can never contradict the section cards
        // the student is shown. One pass, one rule, shared by the live endpoint, the section
        // cards and the final result.
        List<SectionScore> sections = this.scoreSections(scoringAssessment, latestPerQuestion, attempt);
        if (!sections.isEmpty()) {
            double obtained = 0.0d;
            double max = 0.0d;
            for (SectionScore section : sections) {
                obtained += section.obtained;
                max += section.max();
            }
            return new ScoredSubmissions(obtained, max, sections);
        }

        // Section-less (legacy / single flat paper): the historical per-question rule,
        // untouched. Unanswered questions still carry their marks in the denominator so a
        // student cannot answer one easy question and reach 100%; the inclusion rule itself
        // lives in gradeQuestion (an unanswered LINUX question is excluded, because a Linux
        // section is auto-graded against the container and an untouched task must not be
        // priced as wrong).
        double totalScore = 0.0d;
        double scorable = 0.0d;
        for (AssessmentSubmission sub : latestPerQuestion.values()) {
            // Detached answers (their question was deleted) are excluded from the score
            // denominator too — they can no longer be fairly scored.
            if (sub.getQuestion() == null) continue;
            AssessmentQuestion question = this.questionRepository.findById(sub.getQuestion().getQuestionId()).orElse(null);
            if (question == null) continue;
            QuestionMark graded = this.gradeQuestion(scoringAssessment, question, sub);
            totalScore += graded.netMarks;
            if (graded.inDenominator) {
                scorable += graded.maxMarks;
            }
        }
        for (AssessmentQuestion question : this.assignedQuestionsForAttempt(scoringAssessment, attempt)) {
            if (latestPerQuestion.containsKey(question.getQuestionId())) continue;
            QuestionMark graded = this.gradeQuestion(scoringAssessment, question, null);
            if (graded.inDenominator) {
                scorable += graded.maxMarks;
            }
        }
        return new ScoredSubmissions(totalScore, scorable);
    }

    /**
     * THE single section-wise aggregation. Every number the student sees per section, and
     * the overall total, come from this one pure method.
     *
     * <p>A section's maximum is the instructor's declared {@code maxMarks} when configured,
     * otherwise the sum of that section's OWN scorable drawn questions — never the
     * assessment-wide total, which previously left a section permanently unable to reach
     * 100%. Returns an empty list for a section-less assessment so the caller keeps the
     * legacy per-question rule.
     */
    private List<SectionScore> scoreSections(Assessment assessment, Map<Long, AssessmentSubmission> latestPerQuestion, AssessmentAttempt attempt) {
        return this.scoreSections(assessment, attempt, question -> this.gradeQuestion(assessment, question,
                latestPerQuestion != null ? latestPerQuestion.get(question.getQuestionId()) : null));
    }

    /**
     * Grades a question for a section aggregate. Abstracts WHERE the grade comes from, so
     * the live/final path (raw submissions) and the legacy path (already-persisted detail
     * scores) share one aggregation and one denominator rule.
     */
    @FunctionalInterface
    private interface QuestionGrader {
        QuestionMark apply(AssessmentQuestion question);
    }

    private List<SectionScore> scoreSections(Assessment assessment, AssessmentAttempt attempt, QuestionGrader grader) {
        List<AssessmentQuestion> questions;
        try {
            questions = this.readOnlyAssignedQuestions(assessment, attempt);
        } catch (Exception ex) {
            return List.of();
        }
        Map<Long, List<AssessmentQuestion>> bySection = new LinkedHashMap<Long, List<AssessmentQuestion>>();
        Map<Long, AssessmentSection> sectionById = new HashMap<Long, AssessmentSection>();
        // Seed EVERY section of the assessment, in configured display order, before adding
        // the questions actually drawn. Without this a section the student was not served any
        // question from — an attempt whose frozen set predates the section, or a draw that
        // skipped it — simply had no entry and vanished from the report, so a two-section
        // paper could report one section and look like it were a single-section paper. An
        // empty section now reports itself as NOT_STARTED with a zero maximum instead of
        // disappearing. Sections with no question FK at all (a genuinely section-less
        // assessment) still return an empty list and keep the legacy per-question path.
        List<AssessmentSection> allSections = this.assessmentSectionRepository == null
                ? List.of()
                : this.assessmentSectionRepository
                        .findByAssessment_AssessmentIdOrderByDisplayOrderAsc(assessment.getAssessmentId());
        for (AssessmentSection section : allSections) {
            if (section.getSectionId() == null) continue;
            bySection.putIfAbsent(section.getSectionId(), new ArrayList<AssessmentQuestion>());
            sectionById.put(section.getSectionId(), section);
        }
        // Questions served WITHOUT a section FK are collected separately instead of being
        // skipped. They are genuinely reachable — the question modal offers "— No section
        // (unassigned) —", both draws return them, and the answer write path only checks the
        // frozen id set — so silently dropping them let a paper whose questions are all
        // unsectioned (but which owns a default section) grade 0% however the student
        // answered. They get ONE "Unsectioned" card so the cards still add up to the total.
        List<AssessmentQuestion> unsectioned = new ArrayList<AssessmentQuestion>();
        for (AssessmentQuestion question : questions) {
            AssessmentSection section = question.getSection();
            if (section == null || section.getSectionId() == null) {
                unsectioned.add(question);
                continue;
            }
            bySection.computeIfAbsent(section.getSectionId(), k -> new ArrayList<AssessmentQuestion>()).add(question);
            sectionById.put(section.getSectionId(), section);
        }
        // No section at all: a genuinely section-less paper keeps the legacy per-question
        // path, byte-identically to how it has always been graded.
        if (bySection.isEmpty()) {
            return List.of();
        }

        List<SectionScore> scored = new ArrayList<SectionScore>();
        for (Map.Entry<Long, List<AssessmentQuestion>> entry : bySection.entrySet()) {
            scored.add(this.accumulateSection(sectionById.get(entry.getKey()), entry.getValue(), grader));
        }
        if (!unsectioned.isEmpty()) {
            // A null section: SectionScore prices it by the DRAWN_SUM rule, inherits the
            // assessment's pass criterion and claims no format of its own.
            scored.add(this.accumulateSection(null, unsectioned, grader));
        }
        return scored;
    }

    /**
     * One section's totals from one grader. Shared by the real section cards and the
     * synthetic "Unsectioned" group so every question a student was served is priced by
     * exactly the same rule wherever it lives.
     */
    private SectionScore accumulateSection(AssessmentSection section, List<AssessmentQuestion> sectionQuestions,
                                           QuestionGrader grader) {
        double positive = 0.0d;
        double negative = 0.0d;
        double obtained = 0.0d;
        double drawnMax = 0.0d;
        int correct = 0;
        int wrong = 0;
        int unanswered = 0;
        int ungraded = 0;
        for (AssessmentQuestion question : sectionQuestions) {
            QuestionMark graded = grader.apply(question);
            positive += graded.positiveMarks;
            negative += graded.negativeMarks;
            obtained += graded.netMarks;
            if (graded.inDenominator) {
                // DRAWN_SUM: each question contributes ITS OWN marks. Pricing the count by
                // the FIRST question's marks is wrong the moment a section holds questions of
                // different value (20 + 10 was priced 40), and it disagrees with the
                // documented rule. marksOf(...) is already section-aware — it returns the
                // section's marksPerQuestion when configured — so graded.maxMarks is the
                // authoritative per-question value for BOTH the AUTO and DRAWN_SUM paths.
                drawnMax += graded.maxMarks;
            }
            if (OUTCOME_CORRECT.equals(graded.outcome)) correct++;
            else if (OUTCOME_WRONG.equals(graded.outcome)) wrong++;
            else if (OUTCOME_UNGRADED.equals(graded.outcome)) ungraded++;
            else unanswered++;
        }
        return new SectionScore(section, sectionQuestions, drawnMax, obtained,
                positive, negative, correct, wrong, unanswered, ungraded);
    }

    /** One section's authoritative totals, shared by the section cards and the total. */
    private static final class SectionScore {
        final AssessmentSection section;
        final List<AssessmentQuestion> questions;
        final double drawnMax;
        final double obtained;
        final double positive;
        final double negative;
        final int correct;
        final int wrong;
        final int unanswered;
        final int ungraded;

        SectionScore(AssessmentSection section, List<AssessmentQuestion> questions, double drawnMax,
                double obtained, double positive, double negative,
                int correct, int wrong, int unanswered, int ungraded) {
            this.section = section;
            this.questions = questions;
            this.drawnMax = drawnMax;
            this.obtained = obtained;
            this.positive = positive;
            this.negative = negative;
            this.correct = correct;
            this.wrong = wrong;
            this.unanswered = unanswered;
            this.ungraded = ungraded;
        }

        /** Total Marks = Questions per Attempt × Marks per Question (auto-calculated, no manual override). */
        /**
         * The denominator of this section.
         *
         * <p>Three rules, in precedence order:
         * <ol>
         *   <li><b>CONFIGURED</b> — the instructor declared the section's maximum
         *       ({@code AssessmentSection.maxMarks}). This is the most explicit
         *       statement of intent and is what the documented contract says
         *       ("a section's maximum is the instructor's declared maxMarks when
         *       configured, otherwise the sum of that section's OWN scorable
         *       drawn questions"). It used to be ignored entirely, so an
         *       instructor who set "Maximum Marks: 40" was graded against a
         *       different denominator than the one they configured.</li>
         *   <li><b>AUTO_CALCULATED</b> — marksPerQuestion x questionsPerAttempt.</li>
         *   <li><b>DRAWN_SUM</b> — the sum of the drawn, in-denominator question
         *       marks (the legacy shape).</li>
         * </ol>
         * A short draw never silently lowers what the student is held to: with
         * rules 2 and 3 the configured questionsPerAttempt is used, not the
         * number that happened to be drawn.
         */
        double max() {
            // A null section is the synthetic "Unsectioned" group: it has no configuration of
            // its own, so it can only be priced by the sum of its drawn question marks, and it
            // inherits the assessment's pass criterion (see passMarks).
            Double configuredMax = this.section != null ? this.section.getMaxMarks() : null;
            if (configuredMax != null && configuredMax > 0) {
                return configuredMax;
            }
            Integer marksPerQuestion = this.section != null ? this.section.getMarksPerQuestion() : null;
            Integer questionsPerAttempt = this.section != null ? this.section.getQuestionsPerAttempt() : null;
            
            if (marksPerQuestion != null && marksPerQuestion > 0) {
                int qpa = (questionsPerAttempt != null && questionsPerAttempt > 0)
                        ? questionsPerAttempt
                        : this.questions.size();
                return qpa * marksPerQuestion.doubleValue();
            }
            // Fallback: sum of drawn question marks (legacy behavior when no marksPerQuestion configured)
            return this.drawnMax;
        }

        /** Which of the three rules produced {@link #max()}. */
        String maxMarksSource() {
            Double configuredMax = this.section != null ? this.section.getMaxMarks() : null;
            if (configuredMax != null && configuredMax > 0) {
                return "CONFIGURED";
            }
            Integer marksPerQuestion = this.section != null ? this.section.getMarksPerQuestion() : null;
            if (marksPerQuestion != null && marksPerQuestion > 0) {
                return "AUTO_CALCULATED";
            }
            return "DRAWN_SUM";
        }

        Double percentage() {
            double max = this.max();
            return max > 0 ? Double.valueOf(Math.max(0.0d, Math.min(100.0d, this.obtained / max * 100.0d))) : null;
        }

        /** Section pass percentage: the section's own when configured, else the assessment's. */
        Double passMarks(Assessment assessment) {
            if (this.section != null && this.section.getPassMarks() != null) {
                return this.section.getPassMarks();
            }
            return assessment.getPassMarks() != null ? Double.valueOf(assessment.getPassMarks().intValue()) : null;
        }

        String format() {
            return this.questions.isEmpty() ? null : QuestionFormatResolver.fromQuestion(this.questions.get(0));
        }
    }

    private static final class ScoredSubmissions {
        final double totalScore;
        final double scorable;
        /**
         * The section aggregates this total was summed from, in section order. Empty for a
         * section-less (legacy flat) paper, which keeps the historical per-question rule.
         * Carrying them here means the finish path can derive category results from the
         * EXACT scores it graded, with no second scoring pass and no possibility of the
         * category cards disagreeing with the overall total.
         */
        final List<SectionScore> sections;

        ScoredSubmissions(double totalScore, double scorable) {
            this(totalScore, scorable, List.of());
        }

        ScoredSubmissions(double totalScore, double scorable, List<SectionScore> sections) {
            this.totalScore = totalScore;
            this.scorable = scorable;
            this.sections = sections != null ? sections : List.of();
        }
    }

    // ---------------------------------------------------------------------
    // Category-wise scoring
    // ---------------------------------------------------------------------
    //
    // A CATEGORY (Coding / MCQ / Linux / any admin-defined category) is the unit an
    // instructor sets a passing criterion on, so it is also the unit that decides whether a
    // paper was passed. The rules, all enforced here and nowhere else:
    //
    //   * A category's marks are the AGGREGATE of every question in every section that
    //     belongs to it: SUM(obtained) / SUM(max). Never an average of per-question or
    //     per-section percentages, and never a blend across categories.
    //   * A category maximum is the SUM of its sections' maxima (`SectionScore.max()`), so
    //     the category maxima always add up to the overall maximum — the two can never
    //     disagree.
    //   * Category gating is OPT-IN. With no REQUIRED criterion for a category the paper
    //     actually uses, the historical overall rule (percentage >= pass_marks) applies
    //     unchanged. Once a REQUIRED criterion exists, the category rule REPLACES the
    //     overall rule and every required category must pass — a strong category can never
    //     compensate for a weak one.
    //   * The marks, thresholds and statuses a student was graded against are frozen into
    //     `assessment_results.grading_snapshot_json` at finish time, so editing the
    //     configuration later can never rewrite a finalized result.

    /** FORMAT version of {@link GradingSnapshot} — not the configuration version. */
    static final int GRADING_SNAPSHOT_VERSION = 1;

    static final String CATEGORY_STATUS_PASSED = "PASSED";
    static final String CATEGORY_STATUS_FAILED = "FAILED";
    static final String CATEGORY_STATUS_PENDING = "PENDING";
    static final String CATEGORY_STATUS_NOT_ATTEMPTED = "NOT_ATTEMPTED";
    static final String CATEGORY_STATUS_NOT_APPLICABLE = "NOT_APPLICABLE";
    static final String CATEGORY_STATUS_NOT_REQUIRED = "NOT_REQUIRED";

    /**
     * The outcome of grading a paper per category.
     *
     * <p>{@code status} is the overall grading status ({@code PASSED}/{@code FAILED}/
     * {@code PENDING}/{@code NOT_ATTEMPTED}) and is {@code null} for a section-less paper,
     * which has no categories at all and keeps the legacy overall rule.
     */
    static final class CategoryAggregate {
        final List<CategoryResult> categories;
        /** True when at least one REQUIRED criterion applies to a category the paper uses. */
        final boolean gatingEnabled;
        final String status;
        final boolean passed;
        final int attempted;

        CategoryAggregate(List<CategoryResult> categories, boolean gatingEnabled, String status,
                          boolean passed, int attempted) {
            this.categories = categories != null ? categories : List.of();
            this.gatingEnabled = gatingEnabled;
            this.status = status;
            this.passed = passed;
            this.attempted = attempted;
        }

        static CategoryAggregate none() {
            return new CategoryAggregate(List.of(), false, null, false, 0);
        }
    }

    /**
     * Immutable grading snapshot serialized into `assessment_results.grading_snapshot_json`.
     *
     * <p>{@code configFingerprint} is the deterministic version of the scoring configuration
     * that produced these numbers (the per-category thresholds plus the overall pass
     * percentage), so a stored snapshot can always be traced back to the settings in force
     * at grading time. {@code capturedAt} records when it was frozen.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GradingSnapshot {
        private Integer version;
        private LocalDateTime capturedAt;
        private String configFingerprint;
        private Integer passPercentage;
        private Boolean categoryGatingEnabled;
        private Boolean passed;
        private String overallStatus;
        private Integer attempted;
        private Double totalObtained;
        private Double totalMaximum;
        private Double percentage;
        private List<CategoryResult> categories;
    }

    /**
     * Grades the paper per category from the EXACT section aggregates the overall total was
     * summed from — no second scoring pass, so the category cards and the total are
     * structurally incapable of disagreeing.
     */
    private CategoryAggregate scoreCategories(Assessment assessment, List<SectionScore> sections) {
        if (sections == null || sections.isEmpty()) {
            return CategoryAggregate.none();
        }
        Map<Long, AssessmentCategoryCriteria> criteria = this.criteriaByCategory(assessment);

        // Bucket the sections by the category of the questions they hold. A null category
        // is a real bucket ("Uncategorized"), not a skip: silently dropping it would make
        // the category maxima fail to add up to the overall maximum.
        LinkedHashMap<Long, List<SectionScore>> byCategory = new LinkedHashMap<Long, List<SectionScore>>();
        LinkedHashMap<Long, String> categoryNames = new LinkedHashMap<Long, String>();
        for (SectionScore section : sections) {
            if (section == null) continue;
            AssessmentCategory category = section.section != null ? section.section.getCategory() : null;
            Long categoryId = category != null ? category.getCategoryId() : null;
            byCategory.computeIfAbsent(categoryId, key -> new ArrayList<SectionScore>()).add(section);
            if (categoryId != null) {
                categoryNames.putIfAbsent(categoryId, category.getName());
            }
        }

        List<CategoryResult> results = new ArrayList<CategoryResult>();
        boolean gatingEnabled = false;
        int attempted = 0;
        boolean anyRequiredFailed = false;
        boolean anyRequiredPending = false;

        for (Map.Entry<Long, List<SectionScore>> entry : byCategory.entrySet()) {
            Long categoryId = entry.getKey();
            double obtained = 0.0d;
            double max = 0.0d;
            int correct = 0;
            int wrong = 0;
            int unanswered = 0;
            int ungraded = 0;
            int questionCount = 0;
            for (SectionScore section : entry.getValue()) {
                // Aggregate marks: the sum of every question's net marks over the sum of
                // every question's maximum. `max()` is the section's authoritative
                // denominator, so the category maximum is the sum of section maxima.
                obtained += section.obtained;
                max += section.max();
                correct += section.correct;
                wrong += section.wrong;
                unanswered += section.unanswered;
                ungraded += section.ungraded;
                questionCount += section.questions != null ? section.questions.size() : 0;
            }
            // Marks never exceed the maximum they are measured against. Negative marking can
            // push a raw sum below zero, and a section whose CONFIGURED maxMarks is smaller
            // than the marks its questions carry can push it above the denominator, so the
            // published aggregate is clamped on BOTH ends. Without the upper clamp a category
            // card could read "20 / 5 marks" while its own percentage was capped at 100%, and
            // the invariant "total obtained never exceeds total maximum" would not hold.
            double publishedObtained = max > 0.0d
                    ? Math.max(0.0d, Math.min(obtained, max))
                    : Math.max(0.0d, obtained);
            Double percentage = max > 0.0d
                    ? Double.valueOf(Math.max(0.0d, Math.min(100.0d, publishedObtained / max * 100.0d)))
                    : null;

            AssessmentCategoryCriteria criterion = categoryId != null ? criteria.get(categoryId) : null;
            boolean configured = criterion != null && criterion.getPassingPercentage() != null;
            boolean required = configured && Boolean.TRUE.equals(criterion.getRequired());
            Double passingPercentage = configured
                    ? Double.valueOf(Math.max(0.0d, Math.min(100.0d, criterion.getPassingPercentage().doubleValue())))
                    : null;
            Double minimumMarks = passingPercentage != null
                    ? Double.valueOf(passingPercentage.doubleValue() / 100.0d * max)
                    : null;

            String status;
            if (questionCount == 0 && max <= 0.0d) {
                status = CATEGORY_STATUS_NOT_APPLICABLE;
            } else if (!configured) {
                // Participates in the totals, never blocks the paper.
                status = CATEGORY_STATUS_NOT_REQUIRED;
            } else if (max <= 0.0d) {
                // Nothing to be measured against — no denominator. If grading is still
                // incomplete the category cannot be called a failure yet.
                status = ungraded > 0 ? CATEGORY_STATUS_PENDING
                        : (questionCount > 0 ? CATEGORY_STATUS_FAILED : CATEGORY_STATUS_NOT_APPLICABLE);
            } else if (publishedObtained >= minimumMarks.doubleValue()) {
                status = CATEGORY_STATUS_PASSED;
            } else if (ungraded > 0) {
                // A pending script answer can still earn marks, so a category that is short
                // only because grading is incomplete must not be failed prematurely.
                status = CATEGORY_STATUS_PENDING;
            } else {
                status = CATEGORY_STATUS_FAILED;
            }

            attempted += correct + wrong + ungraded;
            if (required) {
                gatingEnabled = true;
                if (CATEGORY_STATUS_FAILED.equals(status)) anyRequiredFailed = true;
                if (CATEGORY_STATUS_PENDING.equals(status)) anyRequiredPending = true;
            }

            results.add(CategoryResult.builder()
                    .categoryId(categoryId)
                    .categoryName(categoryId != null ? categoryNames.get(categoryId) : "Uncategorized")
                    .questionCount(Integer.valueOf(questionCount))
                    .obtainedMarks(Double.valueOf(publishedObtained))
                    .maxMarks(Double.valueOf(max))
                    .percentage(percentage)
                    .passingPercentage(passingPercentage)
                    .minimumMarks(minimumMarks)
                    .required(Boolean.valueOf(required))
                    .configured(Boolean.valueOf(configured))
                    .status(status)
                    .correct(Integer.valueOf(correct))
                    .wrong(Integer.valueOf(wrong))
                    .unanswered(Integer.valueOf(unanswered))
                    .ungraded(Integer.valueOf(ungraded))
                    .build());
        }

        // Overall status. NOT_ATTEMPTED wins over everything: a paper where nothing was
        // attempted can never be a pass, however generous its thresholds are.
        String status;
        if (attempted == 0) {
            status = CATEGORY_STATUS_NOT_ATTEMPTED;
        } else if (anyRequiredFailed) {
            status = CATEGORY_STATUS_FAILED;
        } else if (anyRequiredPending) {
            status = CATEGORY_STATUS_PENDING;
        } else {
            status = CATEGORY_STATUS_PASSED;
        }
        boolean passed = CATEGORY_STATUS_PASSED.equals(status);
        return new CategoryAggregate(results, gatingEnabled, status, passed, attempted);
    }

    /**
     * The configured category criteria for one assessment, keyed by category id.
     *
     * <p>Absent repository (some unit harnesses) or a read failure means "no category
     * gating", never an exception: scoring must degrade to the historical rule rather than
     * failing a student.
     */
    private Map<Long, AssessmentCategoryCriteria> criteriaByCategory(Assessment assessment) {
        if (this.categoryCriteriaRepository == null || assessment == null
                || assessment.getAssessmentId() == null) {
            return Map.of();
        }
        try {
            List<AssessmentCategoryCriteria> rows = this.categoryCriteriaRepository
                    .findByAssessment_AssessmentIdOrderByCriteriaIdAsc(assessment.getAssessmentId());
            if (rows == null || rows.isEmpty()) {
                return Map.of();
            }
            Map<Long, AssessmentCategoryCriteria> byCategory = new LinkedHashMap<Long, AssessmentCategoryCriteria>();
            for (AssessmentCategoryCriteria row : rows) {
                if (row == null || row.getCategory() == null || row.getCategory().getCategoryId() == null) continue;
                byCategory.putIfAbsent(row.getCategory().getCategoryId(), row);
            }
            return byCategory;
        } catch (Exception ex) {
            log.warn("Could not load category criteria for assessment {}: {}",
                    assessment.getAssessmentId(), ex.toString());
            return Map.of();
        }
    }

    /**
     * Deterministic fingerprint of the scoring configuration that produced a result: the
     * overall pass percentage plus every category threshold, in category-id order. Stored
     * in the snapshot so a historical result can always be traced to its settings.
     */
    private static String configFingerprint(Map<Long, AssessmentCategoryCriteria> criteria,
                                            int overallPassPercentage) {
        List<Long> ids = new ArrayList<Long>();
        if (criteria != null) ids.addAll(criteria.keySet());
        ids.sort(Comparator.nullsFirst(Comparator.naturalOrder()));
        StringBuilder fingerprint = new StringBuilder("pass=").append(overallPassPercentage);
        for (Long id : ids) {
            AssessmentCategoryCriteria row = criteria.get(id);
            if (row == null) continue;
            fingerprint.append(";c").append(id)
                    .append('=').append(row.getPassingPercentage() != null
                            ? stripTrailingZeros(row.getPassingPercentage().doubleValue()) : "none")
                    .append(Boolean.TRUE.equals(row.getRequired()) ? "[required]" : "[advisory]");
        }
        return fingerprint.toString();
    }

    private static String stripTrailingZeros(double value) {
        return java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    /**
     * Serializes the immutable grading snapshot for a finalized result.
     *
     * <p>Returns {@code null} (and writes nothing) for a section-less paper — it has no
     * categories to freeze and keeps its legacy rendering — or when no serializer is
     * available. A snapshot failure must never fail a finish: the result row is still
     * correct without it.
     */
    private String buildGradingSnapshotJson(Assessment assessment, CategoryAggregate aggregate,
                                            double totalObtained, double totalMaximum, double percentage,
                                            boolean passed, String overallStatus) {
        if (this.objectMapper == null || aggregate == null || aggregate.status == null) {
            return null;
        }
        try {
            GradingSnapshot snapshot = GradingSnapshot.builder()
                    .version(Integer.valueOf(GRADING_SNAPSHOT_VERSION))
                    .capturedAt(LocalDateTime.now())
                    .configFingerprint(configFingerprint(this.criteriaByCategory(assessment),
                            resolvePassPercentage(assessment)))
                    .passPercentage(Integer.valueOf(resolvePassPercentage(assessment)))
                    .categoryGatingEnabled(Boolean.valueOf(aggregate.gatingEnabled))
                    .passed(Boolean.valueOf(passed))
                    .overallStatus(overallStatus)
                    .attempted(Integer.valueOf(aggregate.attempted))
                    .totalObtained(Double.valueOf(totalObtained))
                    .totalMaximum(Double.valueOf(totalMaximum))
                    .percentage(Double.valueOf(percentage))
                    .categories(aggregate.categories)
                    .build();
            return this.objectMapper.writeValueAsString(snapshot);
        } catch (Exception ex) {
            log.warn("Could not build the grading snapshot for assessment {}: {}",
                    assessment != null ? assessment.getAssessmentId() : null, ex.toString());
            return null;
        }
    }

    /**
     * Reads a result's grading snapshot, or {@code null} when it has none (a result graded
     * before this feature existed) or the stored shape cannot be understood. Every caller
     * falls back to live derivation on {@code null}, so a damaged snapshot degrades instead
     * of erroring.
     */
    private GradingSnapshot readGradingSnapshot(AssessmentResult result) {
        if (result == null || this.objectMapper == null) {
            return null;
        }
        String json = result.getGradingSnapshotJson();
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            GradingSnapshot snapshot = this.objectMapper.readValue(json, GradingSnapshot.class);
            if (snapshot == null || snapshot.getVersion() == null
                    || snapshot.getVersion().intValue() != GRADING_SNAPSHOT_VERSION) {
                return null;
            }
            return snapshot;
        } catch (Exception ex) {
            log.warn("Could not read the grading snapshot for result {}: {}",
                    result.getResultId(), ex.toString());
            return null;
        }
    }

    public AssessmentCodeRunResponse runCode(AssessmentCodeSubmitRequest request) {
        if (request.getAssessmentId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "assessmentId is required to run code");
        }
        Assessment assessment = this.getAssessmentById(request.getAssessmentId());
        AssessmentQuestion question = (AssessmentQuestion)this.questionRepository.findById(request.getQuestionId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
        boolean belongs = question.getAssessment() != null && question.getAssessment().getAssessmentId().equals(request.getAssessmentId());
        if (!belongs) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The question does not belong to the given assessment");
        }
        this.assertQuestionInAssignedDraw(assessment, request.getUserId(), question);
        this.enforceSectionTimeForQuestion(assessment, question, request.getUserId());
        // The editor is gated on the format of the SECTION THAT OWNS THIS QUESTION, not
        // on one assessment-level category/type. A Coding section inside a Linux- or
        // MCQ-typed assessment must still get a code editor, and vice versa.
        String runKind = QuestionFormatResolver.fromQuestion(question);
        if (!"coding".equals(runKind)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This assessment does not use a code editor — code run is not available");
        }
        if (!assessment.isCompilerAllowedStrict(request.getLanguage())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The selected compiler is not allowed for this assessment");
        }
        if (request.getUserId() != null) {
            this.enforceSlotTimeOrProctoring(assessment, request.getUserId());
        }
        List<AssessmentTestCase> visibleTests = this.testCaseRepository.findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(question.getQuestionId(), false);
        return this.executeAgainstTestCases(request.getSourceCode(), request.getLanguage(), visibleTests, false, request.getUserId());
    }

    public String saveMcqAnswer(Long assessmentId, Long questionId, Integer userId, String selectedOption) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        AssessmentQuestion question = (AssessmentQuestion)this.questionRepository.findById(questionId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
        if (question.getAssessment() == null || !question.getAssessment().getAssessmentId().equals(assessmentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The question does not belong to the given assessment");
        }
        this.assertQuestionInAssignedDraw(assessment, userId, question);
        this.requireAnswerableAsMcq(question);
        this.enforceSectionTimeForQuestion(assessment, question, userId);
        User student = (User)this.userRepository.findById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));
        if (!this.courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(
                this.requireAssessmentCourse(assessment).getCourseId(), student.getUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not enrolled in this course");
        }
        this.enforceSlotTimeOrProctoring(assessment, student.getUserId());
        // Explicitly reject submissions to already-submitted/evaluating attempts.
        // resolveStartableAttempt returns null for these, but a clear error message
        // is better than silently dropping the save.
        AssessmentAttempt latestAttempt = this.attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId)
                .orElse(null);
        if (latestAttempt != null
                && (latestAttempt.getStatus() == AssessmentAttempt.AttemptStatus.SUBMITTED
                    || latestAttempt.getStatus() == AssessmentAttempt.AttemptStatus.EVALUATING)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Your attempt has already been submitted and is being evaluated. No further changes are allowed.");
        }
        AssessmentAttempt attempt = this.resolveStartableAttempt(assessmentId, userId, null);
        if (selectedOption == null || selectedOption.isBlank()) {
            if (attempt != null && attempt.getAttemptId() != null) {
                this.submissionRepository.findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserIdAndAttempt_AttemptId(assessmentId, questionId, userId, attempt.getAttemptId())
                        .ifPresent(arg_0 -> ((AssessmentSubmissionRepository)this.submissionRepository).delete(arg_0));
            } else {
                this.submissionRepository.findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserId(assessmentId, questionId, userId).ifPresent(arg_0 -> ((AssessmentSubmissionRepository)this.submissionRepository).delete(arg_0));
            }
            return "";
        }
        this.validateMcqSelection(question, selectedOption);
        this.saveSubmissionIdempotent(assessment, question, student, attempt, sub -> {
            sub.setSourceCode(selectedOption.trim());
            sub.setLanguage("mcq");
            sub.setStatus(AssessmentSubmission.SubmissionStatus.PENDING);
            sub.setOutput(null);
            sub.setError(null);
            sub.setScore(0.0);
            sub.setTotalTestCases(1);
            sub.setTotalPassed(0);
            sub.setVisibleTestsPassed(0);
            sub.setHiddenTestsPassed(0);
        });
        return selectedOption.trim();
    }

    /**
     * Rejects an MCQ answer submitted against a question that does not offer options.
     * <p>
     * The check is deliberately per-question rather than per-assessment: an assessment may
     * legitimately mix MCQ and coding sections, so an assessment-level kind check would
     * reject a valid MCQ answer inside a mixed assessment (or allow one on a coding
     * section). A question with options is the only thing an MCQ answer can be scored
     * against; coding questions are graded through the code submission path, so accepting
     * one here would attach a scored submission to a question the student never answered
     * in its own format. FILL_BLANK has no options by design and stays allowed.
     */
    private void requireAnswerableAsMcq(AssessmentQuestion question) {
        if (question.getQuestionType() == AssessmentQuestion.QuestionType.FILL_BLANK) return;
        String optionsRaw = question.getOptionsJson();
        if (optionsRaw == null || optionsRaw.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This question is not a multiple-choice question and cannot accept an MCQ answer");
        }
    }

    /**
     * Rejects a script/written answer submitted against a question that offers options.
     * Those are multiple-choice questions graded by the MCQ path, so a script row would
     * only add a stray non-scored submission to their question-wise result. Questions
     * without options (Linux/script and coding) are left to the existing behaviour.
     */
    private void requireAnswerableAsScript(AssessmentQuestion question) {
        String optionsRaw = question.getOptionsJson();
        if (optionsRaw != null && !optionsRaw.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This question is a multiple-choice question and cannot accept a script answer");
        }
    }

    /**
     * Rejects MCQ answers whose option text(s) are not among the question's stored
     * options. Multiple-answer payloads are JSON arrays; single-answer is plain text.
     * Fill-in-the-blank answers pass through (no options to validate against).
     * Empty/blank selections are handled by the caller (they clear the answer), so
     * this only runs for non-blank selections.
     */
    private void validateMcqSelection(AssessmentQuestion question, String selectedOption) {
        // FILL_BLANK: any non-empty text answer is valid
        if (question.getQuestionType() == AssessmentQuestion.QuestionType.FILL_BLANK) return;
        String optionsRaw = question.getOptionsJson();
        if (optionsRaw == null || optionsRaw.isBlank()) return; // legacy/unlisted question — cannot validate
        Set<String> options;
        try {
            options = this.objectMapper.readValue(optionsRaw, new TypeReference<List<String>>() {}).stream()
                    .map(s -> s == null ? "" : s.trim().toLowerCase()).collect(Collectors.toSet());
        }
        catch (Exception e) {
            return; // unparseable stored options — cannot validate
        }
        String sel = selectedOption == null ? "" : selectedOption.trim();
        boolean valid;
        if (sel.startsWith("[")) {
            try {
                List<String> chosen = this.objectMapper.readValue(sel, new TypeReference<List<String>>() {});
                valid = !chosen.isEmpty() && chosen.stream().allMatch(s -> options.contains(s == null ? "" : s.trim().toLowerCase()));
            }
            catch (Exception e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid answer format for this multiple-choice question");
            }
        } else {
            valid = options.contains(sel.toLowerCase());
        }
        if (!valid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The selected option is not one of this question's options");
        }
    }

    public String saveScriptAnswer(Long assessmentId, Long questionId, Integer userId, String script) {
        // Bill elapsed time first: a spent section refuses the write (see the helper).
        this.enforceSectionTimeForQuestion(this.getAssessmentById(assessmentId),
                (AssessmentQuestion)this.questionRepository.findById(questionId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND)),
                userId);
        Assessment assessment = this.getAssessmentById(assessmentId);
        AssessmentQuestion question = (AssessmentQuestion)this.questionRepository.findById(questionId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
        if (question.getAssessment() == null || !question.getAssessment().getAssessmentId().equals(assessmentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The question does not belong to the given assessment");
        }
        this.assertQuestionInAssignedDraw(assessment, userId, question);
        this.requireAnswerableAsScript(question);
        User student = (User)this.userRepository.findById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));
        if (!this.courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(
                this.requireAssessmentCourse(assessment).getCourseId(), student.getUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not enrolled in this course");
        }
        this.enforceSlotTimeOrProctoring(assessment, student.getUserId());
        // Explicitly reject submissions to already-submitted/evaluating attempts.
        AssessmentAttempt latestScriptAttempt = this.attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId)
                .orElse(null);
        if (latestScriptAttempt != null
                && (latestScriptAttempt.getStatus() == AssessmentAttempt.AttemptStatus.SUBMITTED
                    || latestScriptAttempt.getStatus() == AssessmentAttempt.AttemptStatus.EVALUATING)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Your attempt has already been submitted and is being evaluated. No further changes are allowed.");
        }
        AssessmentAttempt attempt = this.resolveStartableAttempt(assessmentId, userId, null);
        if (script == null || script.isBlank()) {
            if (attempt != null && attempt.getAttemptId() != null) {
                this.submissionRepository.findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserIdAndAttempt_AttemptId(assessmentId, questionId, userId, attempt.getAttemptId())
                        .ifPresent(arg_0 -> ((AssessmentSubmissionRepository)this.submissionRepository).delete(arg_0));
            } else {
                this.submissionRepository.findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserId(assessmentId, questionId, userId).ifPresent(arg_0 -> ((AssessmentSubmissionRepository)this.submissionRepository).delete(arg_0));
            }
            return "";
        }
        this.saveSubmissionIdempotent(assessment, question, student, attempt, sub -> {
            sub.setSourceCode(script);
            sub.setLanguage("script");
            sub.setStatus(AssessmentSubmission.SubmissionStatus.PENDING);
            sub.setOutput(null);
            sub.setError(null);
            sub.setScore(0.0);
            sub.setTotalTestCases(0);
            sub.setTotalPassed(0);
            sub.setVisibleTestsPassed(0);
            sub.setHiddenTestsPassed(0);
        });
        return script;
    }

    /**
     * Find-or-create + save a submission for ONE attempt, racing-proofed against
     * the UNIQUE (assessment_id, question_id, student_id, attempt_id) constraint.
     * A concurrent save from the same student (e.g. auto-save debounce overlapping
     * an explicit click, or a double-tap) makes the INSERT fail; we then reload the
     * winner and apply the update on top of it — so a duplicate never 500s and the
     * latest write always wins. The attempt is attached so a reattempt keeps its
     * OWN submissions (the previous attempt's rows are never touched). When the
     * attempt is null (legacy pre-V035 data) the old (assessment, question, student)
     * scoping is preserved exactly. Deliberately NOT @Transactional: each statement
     * auto-commits, and the failed INSERT rolls back cleanly before the fallback.
     */
    private void saveSubmissionIdempotent(Assessment assessment, AssessmentQuestion question, User student,
            AssessmentAttempt attempt, java.util.function.Consumer<AssessmentSubmission> mutator) {
        Long attemptId = attempt != null ? attempt.getAttemptId() : null;
        Optional<AssessmentSubmission> found = attemptId != null
                ? this.submissionRepository.findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserIdAndAttempt_AttemptId(
                        assessment.getAssessmentId(), question.getQuestionId(), student.getUserId(), attemptId)
                : this.submissionRepository.findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserId(
                        assessment.getAssessmentId(), question.getQuestionId(), student.getUserId());
        AssessmentSubmission submission = found.orElse(AssessmentSubmission.builder().assessment(assessment).question(question).student(student).attempt(attempt).build());
        mutator.accept(submission);
        try {
            this.submissionRepository.saveAndFlush(submission);
        } catch (DataIntegrityViolationException e) {
            AssessmentSubmission existing = (attemptId != null
                    ? this.submissionRepository.findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserIdAndAttempt_AttemptId(
                            assessment.getAssessmentId(), question.getQuestionId(), student.getUserId(), attemptId)
                    : this.submissionRepository.findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserId(
                            assessment.getAssessmentId(), question.getQuestionId(), student.getUserId())).orElseThrow(() -> e);
            mutator.accept(existing);
            this.submissionRepository.saveAndFlush(existing);
        }
    }

    /**
     * Live per-question progress for a Linux assessment, derived from the latest
     * script submission per question. Statuses reflect the last evaluation the
     * marked sheet produced: PASSED/FAILED/PARTIAL come from the sheet's outcome
     * lines, PENDING from a typed-but-not-yet-evaluated answer, and NOT_STARTED
     * when the student has no submission at all. Pure read — nothing is run.
     * (Not marked read-only because the slot-window enforcement may close an
     * expired slot.)
     */
    /**
     * The student's CURRENT section-wise marks, recomputed from persisted answers on every
     * call. This is what makes the exam shell's real-time figure correct rather than a
     * client-side guess: the backend owns the calculation, and it is the same pure scoring
     * step ({@link #accumulateScores} + {@link #buildSectionResults}) that later persists
     * the final result, so the two cannot disagree.
     *
     * <p>Read-only: nothing is re-scored or written, so polling this while the student
     * answers cannot mutate a submission. (Not read-only at the transaction level because
     * the slot/proctoring window enforcement may need to close an expired slot.)
     */
    @Transactional
    public SectionProgressResponse getSectionProgress(Long assessmentId, Integer userId) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        if (!this.courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(
                this.requireAssessmentCourse(assessment).getCourseId(), userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not enrolled in this course");
        }
        AssessmentAttempt attempt = this.resolveCurrentAttempt(assessmentId, userId);

        // Marks are only computed while the attempt is genuinely live. Outside that window
        // (no attempt yet, or the exam is over and graded) the panel publishes no figures at
        // all: the graded numbers belong to the result page, which enforces the assessment's
        // own visibility/publish gate. Computing them here would hand that gate a second,
        // ungated door — the same class of leak the student audit closed elsewhere. The
        // shape stays well-formed (attemptId + pass criterion) so the client renders an
        // empty panel rather than a 403 or a 500.
        if (!this.isLiveSectionScoringAttempt(attempt)) {
            return SectionProgressResponse.builder()
                    .assessmentId(assessmentId)
                    .attemptId(attempt != null ? attempt.getAttemptId() : null)
                    .submitted(Boolean.valueOf(attempt != null
                            && attempt.getStatus() == AssessmentAttempt.AttemptStatus.SUBMITTED))
                    .live(Boolean.TRUE)
                    .sections(List.of())
                    .overall(SectionProgressResponse.Overall.builder()
                            .totalQuestions(0)
                            .answeredQuestions(0)
                            .correctQuestions(0)
                            .wrongQuestions(0)
                            .unansweredQuestions(0)
                            .ungradedQuestions(0)
                            .positiveMarks(0.0d)
                            .negativeMarks(0.0d)
                            .obtainedMarks(0.0d)
                            .maxMarks(0.0d)
                            // No marks rendered, so no percentage can be quoted from it.
                            .percentage(null)
                            .passMarks(assessment.getPassMarks() != null
                                    ? Double.valueOf(assessment.getPassMarks().intValue()) : null)
                            .passed(null)
                            .build())
                    .build();
        }

        // The section cards. Pure read: the same scoring the final result persists, so the
        // figure shown live is the figure that will be recorded.
        List<AssessmentResultResponse.SectionResult> sections = this.buildSectionResults(assessment, null,
                this.buildQuestionDetails(assessmentId, userId, attempt != null ? attempt.getAttemptId() : null),
                attempt);
        // Withhold the per-section verdict on this LIVE payload too: the exam is still
        // running and every number below can still move. The criterion (passMarks) stays
        // visible so a student can pace themselves; only the pass/fail call is withheld.
        for (AssessmentResultResponse.SectionResult section : sections) {
            section.setPassed(null);
        }

        // The overall is aggregated FROM the section cards on screen, so the two can never
        // contradict each other. Section-less papers fall back to the historical per-question
        // accumulation, unchanged.
        int total = 0;
        int correct = 0;
        int wrong = 0;
        int unanswered = 0;
        int ungraded = 0;
        double obtained = 0.0d;
        double max = 0.0d;
        double positive = 0.0d;
        double negative = 0.0d;
        for (AssessmentResultResponse.SectionResult section : sections) {
            total += section.getTotalQuestions() != null ? section.getTotalQuestions().intValue() : 0;
            correct += section.getCorrectQuestions() != null ? section.getCorrectQuestions().intValue() : 0;
            wrong += section.getWrongQuestions() != null ? section.getWrongQuestions().intValue() : 0;
            unanswered += section.getUnansweredQuestions() != null ? section.getUnansweredQuestions().intValue() : 0;
            ungraded += section.getUngradedQuestions() != null ? section.getUngradedQuestions().intValue() : 0;
            obtained += section.getObtainedMarks() != null ? section.getObtainedMarks().doubleValue() : 0.0d;
            max += section.getMaxMarks() != null ? section.getMaxMarks().doubleValue() : 0.0d;
            positive += section.getPositiveMarks() != null ? section.getPositiveMarks().doubleValue() : 0.0d;
            negative += section.getNegativeMarks() != null ? section.getNegativeMarks().doubleValue() : 0.0d;
        }
        if (sections.isEmpty() && attempt != null) {
            LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion = new LinkedHashMap<Long, AssessmentSubmission>();
            for (AssessmentSubmission sub : this.submissionsForAttempt(assessmentId, userId, attempt.getAttemptId())) {
                if (sub.getQuestion() == null) continue;
                latestPerQuestion.putIfAbsent(sub.getQuestion().getQuestionId(), sub);
            }
            ScoredSubmissions scored = this.accumulateScores(assessment, latestPerQuestion, attempt);
            obtained = scored.totalScore;
            max = scored.scorable;
            List<AssessmentQuestion> assigned = this.assignedQuestionsForAttempt(assessment, attempt);
            total = assigned.size();
            for (AssessmentQuestion question : assigned) {
                QuestionMark graded = this.gradeQuestion(assessment, question,
                        latestPerQuestion.get(question.getQuestionId()));
                if (OUTCOME_CORRECT.equals(graded.outcome)) correct++;
                else if (OUTCOME_WRONG.equals(graded.outcome)) wrong++;
                else if (OUTCOME_UNGRADED.equals(graded.outcome)) ungraded++;
                else unanswered++;
            }
        }

        Double percentage = max > 0.0d ? Double.valueOf(Math.max(0.0d, Math.min(100.0d, obtained / max * 100.0d))) : null;
        // Assessment-level pass percentage, unchanged: a section reports its own criterion on
        // its own card and never rewrites the paper's.
        Double passMarks = assessment.getPassMarks() != null ? Double.valueOf(assessment.getPassMarks().intValue()) : null;

        return SectionProgressResponse.builder()
                .assessmentId(assessmentId)
                .attemptId(attempt != null ? attempt.getAttemptId() : null)
                .submitted(Boolean.valueOf(attempt != null && attempt.getStatus() == AssessmentAttempt.AttemptStatus.SUBMITTED))
                .live(Boolean.TRUE)
                .sections(sections)
                .overall(SectionProgressResponse.Overall.builder()
                        .totalQuestions(Integer.valueOf(total))
                        .answeredQuestions(Integer.valueOf(correct + wrong + ungraded))
                        .correctQuestions(Integer.valueOf(correct))
                        .wrongQuestions(Integer.valueOf(wrong))
                        .unansweredQuestions(Integer.valueOf(unanswered))
                        .ungradedQuestions(Integer.valueOf(ungraded))
                        .positiveMarks(Double.valueOf(positive))
                        .negativeMarks(Double.valueOf(negative))
                        .obtainedMarks(Double.valueOf(obtained))
                        .maxMarks(Double.valueOf(max))
                        .percentage(percentage)
                        .passMarks(passMarks)
                        // Deliberately NO verdict: this is live, mid-exam progress.
                        .passed(null)
                        .build())
                .live(Boolean.TRUE)
                .build();
    }

    /**
     * True while the live section panel may publish marks.
     *
     * <p>Two conditions must both hold: the attempt is in a live state, and its window has
     * not closed. The window is the extended deadline when one has been granted, else the
     * attempt's own slot deadline, plus the same finish grace the submission path uses —
     * so a student who is finishing right at the buzzer still sees their running totals.
     * A null deadline (a legacy attempt with no slot window) counts as open, matching the
     * rest of the student read paths.</p>
     */
    private boolean isLiveSectionScoringAttempt(AssessmentAttempt attempt) {
        if (attempt == null) {
            return false;
        }
        AssessmentAttempt.AttemptStatus status = attempt.getStatus();
        boolean liveStatus = status == AssessmentAttempt.AttemptStatus.CREATED
                || status == AssessmentAttempt.AttemptStatus.STARTED
                || status == AssessmentAttempt.AttemptStatus.IN_PROGRESS
                || status == AssessmentAttempt.AttemptStatus.SUBMITTED
                || status == AssessmentAttempt.AttemptStatus.EVALUATING;
        if (!liveStatus) {
            return false;
        }
        LocalDateTime deadline = attempt.getEffectiveDeadlineAt() != null
                ? attempt.getEffectiveDeadlineAt()
                : attempt.getDeadlineAt();
        if (deadline == null) {
            return true;
        }
        return !AssessmentSlotTimeUtil.nowDateTime().isAfter(deadline.plusSeconds(FINISH_GRACE_SECONDS));
    }

    @Transactional
    public Map<String, Object> getLinuxProgress(Long assessmentId, Integer userId) {
        Assessment assessment = this.requireLinuxAssessment(assessmentId, userId);
        return this.buildLinuxProgress(assessment, userId);
    }

    /**
     * Runs the assessment's marked sheet against the student's current container
     * state (the existing evaluation logic) and returns the refreshed progress.
     * When the container is unavailable the sheet cannot run: submissions are
     * reset to PENDING (never shown as Passed) and {@code evaluated} is false
     * with a clear message.
     */
    @Transactional
    public Map<String, Object> evaluateLinuxProgress(Long assessmentId, Integer userId) {
        Assessment assessment = this.requireLinuxAssessment(assessmentId, userId);
        Long aid = assessment.getAssessmentId();
        AssessmentAttempt attempt = this.resolveCurrentAttempt(aid, userId);
        LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion = new LinkedHashMap<Long, AssessmentSubmission>();
        for (AssessmentSubmission sub : this.submissionsForAttempt(aid, userId, attempt != null ? attempt.getAttemptId() : null)) {
            if (sub.getQuestion() == null) continue; // detached historical answer — not part of this attempt's progress
            latestPerQuestion.putIfAbsent(sub.getQuestion().getQuestionId(), sub);
        }
        boolean evaluated = this.evaluateLinuxMarkedSheet(assessment,
                this.userRepository.findById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND)),
                latestPerQuestion);
        Map<String, Object> progress = this.buildLinuxProgress(assessment, userId);
        progress.put("evaluated", evaluated);
        progress.put("message", evaluated
                ? "Evaluation complete — your task status has been updated."
                : "Evaluation could not run because your Linux environment is unavailable or not started. Open the terminal, then try again.");
        return progress;
    }

    /** Shared student/slot validation for the Linux progress endpoints. */
    private Assessment requireLinuxAssessment(Long assessmentId, Integer userId) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        if (!this.assessmentUsesLinux(assessment)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This assessment does not use a Linux environment");
        }
        User student = this.userRepository.findById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));
        if (assessment.getCourse() != null && !this.courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(assessment.getCourse().getCourseId(), student.getUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not enrolled in this course");
        }
        this.enforceSlotTimeOrProctoring(assessment, student.getUserId());
        return assessment;
    }

    /**
     * Summarizes the latest per-question script submission state for a Linux
     * assessment: per-question status + obtained marks, plus a compact roll-up
     * (total/completed/passed/failed/in-progress/not-started and obtained/max
     * marks with a progress percentage).
     */
    private Map<String, Object> buildLinuxProgress(Assessment assessment, Integer userId) {
        Long aid = assessment.getAssessmentId();
        List<AssessmentQuestion> questions = this.orderBySection(this.questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(aid));
        // Progress is reported for the questions that are actually Linux-graded, using
        // the same per-section resolution as the grader. Counting a mixed assessment's
        // coding/MCQ questions here would show them as "Not started" forever and drag
        // progressPercent down for work this panel does not grade.
        questions = questions.stream()
                .filter(q -> QuestionFormatResolver.LINUX.equals(QuestionFormatResolver.fromQuestion(q)))
                .toList();
        AssessmentAttempt attempt = this.resolveCurrentAttempt(aid, userId);
        List<AssessmentSubmission> submissions = this.submissionsForAttempt(aid, userId, attempt != null ? attempt.getAttemptId() : null);
        LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion = new LinkedHashMap<Long, AssessmentSubmission>();
        for (AssessmentSubmission sub : submissions) {
            if (sub.getQuestion() == null) continue; // detached historical answer — not part of this attempt's progress
            latestPerQuestion.putIfAbsent(sub.getQuestion().getQuestionId(), sub);
        }
        int passed = 0;
        int failed = 0;
        int partial = 0;
        int inProgress = 0;
        int notStarted = 0;
        double obtained = 0.0;
        double max = 0.0;
        List<Map<String, Object>> questionList = new ArrayList<>();
        for (AssessmentQuestion q : questions) {
            int marks = (int) Math.round(this.marksOf(q));
            max += marks;
            AssessmentSubmission sub = latestPerQuestion.get(q.getQuestionId());
            String status = sub == null ? "NOT_STARTED" : sub.getStatus() == null ? "PENDING" : sub.getStatus().name();
            double questionMarks = 0.0;
            switch (status) {
                case "PASSED":
                    passed++;
                    questionMarks = marks;
                    obtained += marks;
                    break;
                case "PARTIAL":
                    partial++;
                    questionMarks = sub != null && sub.getScore() != null ? marks * sub.getScore() / 100.0 : 0.0;
                    obtained += questionMarks;
                    break;
                case "FAILED":
                    failed++;
                    break;
                case "PENDING":
                case "RUNNING":
                case "ERROR":
                    inProgress++;
                    break;
                default:
                    notStarted++;
            }
            Map<String, Object> entry = new LinkedHashMap<String, Object>();
            entry.put("questionId", q.getQuestionId());
            entry.put("title", q.getTitle());
            entry.put("sectionName", effectiveSectionName(q));
            entry.put("difficulty", q.getDifficulty() == null ? null : q.getDifficulty().name());
            entry.put("marks", marks);
            entry.put("status", status);
            entry.put("obtainedMarks", questionMarks);
            if (sub != null && sub.getOutput() != null && !sub.getOutput().isBlank()) {
                Map<String, Object> details = parseVerifierOutputDetails(sub.getOutput());
                if (details != null) {
                    entry.put("summary", details.get("summary"));
                    entry.put("checks", details.get("checks"));
                }
            }
            questionList.add(entry);
        }
        Map<String, Object> progress = new LinkedHashMap<String, Object>();
        progress.put("totalQuestions", questions.size());
        progress.put("completed", passed + failed + partial);
        progress.put("passed", passed);
        progress.put("failed", failed);
        progress.put("partial", partial);
        progress.put("inProgress", inProgress);
        progress.put("notStarted", notStarted);
        progress.put("obtainedMarks", Math.round(obtained * 100.0) / 100.0);
        progress.put("maxMarks", max);
        progress.put("progressPercent", max > 0.0 ? (int) Math.round(obtained / max * 100.0) : 0);
        progress.put("questions", questionList);
        return progress;
    }

    /**
     * Extracts the persisted verifier summary/checks from a submission's output.
     * The output was stored as JSON ({@code {"summary":..., "checks":[...]}}) for
     * structured verifiers; legacy marked-sheet outputs (plain "Q1 Passed" text)
     * return null so the progress payload simply omits the details.
     */
    private Map<String, Object> parseVerifierOutputDetails(String output) {
        if (output == null || output.isBlank() || !output.trim().startsWith("{")) return null;
        try {
            return this.objectMapper.readValue(output, new TypeReference<LinkedHashMap<String, Object>>() {});
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    @Transactional
    public AssessmentCodeRunResponse submitCode(AssessmentCodeSubmitRequest request) {
        Object object = lockFor(SUBMIT_LOCKS,
                request.getAssessmentId() + ":" + request.getQuestionId() + ":" + request.getUserId());
        synchronized (object) {
            Assessment assessment = this.getAssessmentById(request.getAssessmentId());
            AssessmentQuestion question = (AssessmentQuestion)this.questionRepository.findById(request.getQuestionId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
            if (question.getAssessment() == null || !question.getAssessment().getAssessmentId().equals(request.getAssessmentId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The question does not belong to the given assessment");
            }
            this.assertQuestionInAssignedDraw(assessment, request.getUserId(), question);
            User student = (User)this.userRepository.findById(request.getUserId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));
            if (!this.courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(
                    this.requireAssessmentCourse(assessment).getCourseId(), student.getUserId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not enrolled in this course");
            }
            this.enforceSectionTimeForQuestion(assessment, question, student.getUserId());
            this.enforceSlotTimeOrProctoring(assessment, student.getUserId());
            // Explicitly reject submissions to already-submitted/evaluating attempts.
            AssessmentAttempt latestAttemptForCheck = this.attemptRepository
                    .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                            assessment.getAssessmentId(), student.getUserId())
                    .orElse(null);
            if (latestAttemptForCheck != null
                    && (latestAttemptForCheck.getStatus() == AssessmentAttempt.AttemptStatus.SUBMITTED
                        || latestAttemptForCheck.getStatus() == AssessmentAttempt.AttemptStatus.EVALUATING)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Your attempt has already been submitted and is being evaluated. No further submissions are allowed.");
            }
            String submitKind = QuestionFormatResolver.fromQuestion(question);
            if (!"coding".equals(submitKind)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This assessment does not use a code editor — code submission is not available");
            }
            if (!assessment.isCompilerAllowedStrict(request.getLanguage())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The selected compiler is not allowed for this assessment");
            }
            ProctoringPolicy policy = this.ensureDefaultProctoringPolicy(assessment);
            boolean hiddenTestCasesEnabled = policy == null || Boolean.TRUE.equals(policy.getHiddenTestCasesEnabled());
            List<AssessmentTestCase> evaluationTests = hiddenTestCasesEnabled ? this.testCaseRepository.findByQuestion_QuestionIdOrderByTestCaseOrderAsc(question.getQuestionId()) : this.testCaseRepository.findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(question.getQuestionId(), false);
            AssessmentAttempt attempt = this.resolveStartableAttempt(assessment.getAssessmentId(), student.getUserId(), null);
            Long attemptId = attempt != null ? attempt.getAttemptId() : null;
            Optional<AssessmentSubmission> found = attemptId != null
                    ? this.submissionRepository.findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserIdAndAttempt_AttemptId(
                            assessment.getAssessmentId(), question.getQuestionId(), student.getUserId(), attemptId)
                    : this.submissionRepository.findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserId(
                            assessment.getAssessmentId(), question.getQuestionId(), student.getUserId());
            AssessmentSubmission submission = found.orElse(AssessmentSubmission.builder().assessment(assessment).question(question).student(student).attempt(attempt).build());
            submission.setSourceCode(request.getSourceCode());
            submission.setLanguage(request.getLanguage());
            submission.setStatus(AssessmentSubmission.SubmissionStatus.RUNNING);
            submission.setOutput(null);
            submission.setError(null);
            submission = (AssessmentSubmission)this.submissionRepository.save(submission);
            // Score against the test cases unless the QUESTION is MCQ-shaped. The
            // previous condition was `language == "mcq" || correctAnswer is non-blank`,
            // so a coding question that merely carried a leftover correctAnswer was
            // graded as an MCQ (answer-text comparison) instead of being run against its
            // test cases. Operator precedence also made the clause fire for any
            // non-blank correctAnswer, not just MCQ submissions.
            if ("mcq".equalsIgnoreCase(request.getLanguage()) && this.isMcqShaped(question)) {
                String studentAnswer = request.getSourceCode() != null ? request.getSourceCode().trim() : "";
                boolean isCorrect = this.isMcqAnswerCorrect(question, studentAnswer);
                submission.setVisibleTestsPassed(isCorrect ? 1 : 0);
                submission.setHiddenTestsPassed(0);
                submission.setTotalTestCases(1);
                submission.setTotalPassed(isCorrect ? 1 : 0);
                submission.setScore(isCorrect ? 100.0 : 0.0);
                submission.setStatus(isCorrect ? AssessmentSubmission.SubmissionStatus.PASSED : AssessmentSubmission.SubmissionStatus.FAILED);
                submission.setOutput(isCorrect ? "Correct answer selected." : "Incorrect answer selected.");
                submission.setError(null);
                this.submissionRepository.save(submission);
                return AssessmentCodeRunResponse.builder().status(isCorrect ? "PASSED" : "FAILED").score(isCorrect ? 100.0 : 0.0).output(submission.getOutput()).totalTests(1).passedTests(isCorrect ? 1 : 0).testResults(List.of()).build();
            }
            try {
                AssessmentCodeRunResponse result = this.executeAgainstTestCases(request.getSourceCode(), request.getLanguage(), evaluationTests, hiddenTestCasesEnabled, request.getUserId());
                int visiblePassed = 0;
                int hiddenPassed = 0;
                int skipped = 0;
                for (AssessmentCodeRunResponse.TestCaseResult tcr : result.getTestResults()) {
                    if (Boolean.TRUE.equals(tcr.getSkipped())) {
                        ++skipped;
                        continue;
                    }
                    if (!tcr.getPassed().booleanValue()) continue;
                    if (tcr.getIsHidden().booleanValue()) {
                        ++hiddenPassed;
                        continue;
                    }
                    ++visiblePassed;
                }
                int evaluated = Math.max(evaluationTests.size() - skipped, 0);
                submission.setVisibleTestsPassed(visiblePassed);
                submission.setHiddenTestsPassed(hiddenPassed);
                submission.setTotalTestCases(evaluated);
                submission.setTotalPassed(visiblePassed + hiddenPassed);
                submission.setScore(evaluated == 0 ? 0.0 : (double)(visiblePassed + hiddenPassed) / (double)evaluated * 100.0);
                submission.setStatus(this.determineStatus(submission));
                submission.setOutput(result.getOutput());
                submission.setError(result.getError());
                this.submissionRepository.save(submission);
                return result;
            }
            catch (Exception ex) {
                submission.setStatus(AssessmentSubmission.SubmissionStatus.ERROR);
                submission.setError(ex.getMessage());
                this.submissionRepository.save(submission);
                throw ex;
            }
        }
    }

    /**
     * Asynchronous Code Execution Pipeline (Priority 1 Scalability).
     * Creates or updates the submission in RUNNING status, queues an ExecutionJob,
     * and offloads test case execution to background worker threads.
     * Returns HTTP 202 Accepted payload immediately.
     */
    public Map<String, Object> submitCodeAsync(AssessmentCodeSubmitRequest request) {
        Object object = lockFor(SUBMIT_LOCKS,
                request.getAssessmentId() + ":" + request.getQuestionId() + ":" + request.getUserId());
        synchronized (object) {
            Assessment assessment = this.getAssessmentById(request.getAssessmentId());
            AssessmentQuestion question = (AssessmentQuestion) this.questionRepository.findById(request.getQuestionId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
            if (question.getAssessment() == null || !question.getAssessment().getAssessmentId().equals(request.getAssessmentId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The question does not belong to the given assessment");
            }
            this.assertQuestionInAssignedDraw(assessment, request.getUserId(), question);
            User student = (User) this.userRepository.findById(request.getUserId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));
            if (!this.courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(
                    this.requireAssessmentCourse(assessment).getCourseId(), student.getUserId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not enrolled in this course");
            }
            this.enforceSectionTimeForQuestion(assessment, question, student.getUserId());
            this.enforceSlotTimeOrProctoring(assessment, student.getUserId());

            AssessmentAttempt latestAttemptForCheck = this.attemptRepository
                    .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                            assessment.getAssessmentId(), student.getUserId())
                    .orElse(null);
            if (latestAttemptForCheck != null
                    && (latestAttemptForCheck.getStatus() == AssessmentAttempt.AttemptStatus.SUBMITTED
                        || latestAttemptForCheck.getStatus() == AssessmentAttempt.AttemptStatus.EVALUATING)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Your attempt has already been submitted and is being evaluated. No further submissions are allowed.");
            }
            String submitKind = QuestionFormatResolver.fromQuestion(question);
            if (!"coding".equals(submitKind)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This assessment does not use a code editor — code submission is not available");
            }
            if (!assessment.isCompilerAllowedStrict(request.getLanguage())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The selected compiler is not allowed for this assessment");
            }
            ProctoringPolicy policy = this.ensureDefaultProctoringPolicy(assessment);
            boolean hiddenTestCasesEnabled = policy == null || Boolean.TRUE.equals(policy.getHiddenTestCasesEnabled());
            List<AssessmentTestCase> evaluationTests = hiddenTestCasesEnabled
                    ? this.testCaseRepository.findByQuestion_QuestionIdOrderByTestCaseOrderAsc(question.getQuestionId())
                    : this.testCaseRepository.findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(question.getQuestionId(), false);

            AssessmentAttempt attempt = this.resolveStartableAttempt(assessment.getAssessmentId(), student.getUserId(), null);
            Long attemptId = attempt != null ? attempt.getAttemptId() : null;
            Optional<AssessmentSubmission> found = attemptId != null
                    ? this.submissionRepository.findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserIdAndAttempt_AttemptId(
                            assessment.getAssessmentId(), question.getQuestionId(), student.getUserId(), attemptId)
                    : this.submissionRepository.findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserId(
                            assessment.getAssessmentId(), question.getQuestionId(), student.getUserId());
            AssessmentSubmission submission = found.orElse(AssessmentSubmission.builder()
                    .assessment(assessment)
                    .question(question)
                    .student(student)
                    .attempt(attempt)
                    .build());
            submission.setSourceCode(request.getSourceCode());
            submission.setLanguage(request.getLanguage());
            submission.setStatus(AssessmentSubmission.SubmissionStatus.RUNNING);
            submission.setOutput(null);
            submission.setError(null);
            submission = (AssessmentSubmission) this.submissionRepository.save(submission);

            if ("mcq".equalsIgnoreCase(request.getLanguage()) && this.isMcqShaped(question)) {
                String studentAnswer = request.getSourceCode() != null ? request.getSourceCode().trim() : "";
                boolean isCorrect = this.isMcqAnswerCorrect(question, studentAnswer);
                submission.setVisibleTestsPassed(isCorrect ? 1 : 0);
                submission.setHiddenTestsPassed(0);
                submission.setTotalTestCases(1);
                submission.setTotalPassed(isCorrect ? 1 : 0);
                submission.setScore(isCorrect ? 100.0 : 0.0);
                submission.setStatus(isCorrect ? AssessmentSubmission.SubmissionStatus.PASSED : AssessmentSubmission.SubmissionStatus.FAILED);
                submission.setOutput(isCorrect ? "Correct answer selected." : "Incorrect answer selected.");
                submission.setError(null);
                this.submissionRepository.save(submission);

                Map<String, Object> resp = new LinkedHashMap<>();
                resp.put("submissionId", submission.getSubmissionId());
                resp.put("status", submission.getStatus().name());
                resp.put("score", submission.getScore());
                resp.put("totalTests", 1);
                resp.put("passedTests", isCorrect ? 1 : 0);
                resp.put("statusUrl", "/api/assessments/" + assessment.getAssessmentId() + "/submissions/" + submission.getSubmissionId() + "/status");
                return resp;
            }

            // Create ExecutionJob for async tracking
            ExecutionJob job = ExecutionJob.builder()
                    .assessment(assessment)
                    .attempt(attempt)
                    .submission(submission)
                    .question(question)
                    .student(student)
                    .assessmentKind(ExecutionJob.AssessmentKind.PROGRAMMING)
                    .languageRuntime(request.getLanguage() != null ? request.getLanguage() : "java")
                    .executionPool(ExecutionJob.ExecutionPool.PROGRAMMING)
                    .sourceCode(request.getSourceCode())
                    .status(ExecutionJob.JobStatus.QUEUED)
                    .isFinalSubmission(true)
                    .maxRetries(1)
                    .build();
            job = this.executionJobRepository.save(job);

            final Long submissionId = submission.getSubmissionId();
            final Long jobId = job.getJobId();
            final String sourceCode = request.getSourceCode();
            final String language = request.getLanguage();
            final List<AssessmentTestCase> tests = evaluationTests;
            final boolean hiddenEnabled = hiddenTestCasesEnabled;
            final Integer studentId = request.getUserId();

            // Background worker thread execution
            CompletableFuture.runAsync(() -> {
                executeCodeSubmissionAsync(submissionId, jobId, sourceCode, language, tests, hiddenEnabled, studentId);
            });

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("submissionId", submission.getSubmissionId());
            resp.put("jobId", job.getJobId());
            resp.put("status", "QUEUED");
            resp.put("statusUrl", "/api/assessments/" + assessment.getAssessmentId() + "/submissions/" + submission.getSubmissionId() + "/status");
            return resp;
        }
    }

    private void executeCodeSubmissionAsync(Long submissionId, Long jobId, String sourceCode, String language,
                                           List<AssessmentTestCase> evaluationTests, boolean hiddenTestCasesEnabled,
                                           Integer userId) {
        try {
            executionJobRepository.findById(jobId).ifPresent(j -> {
                j.setStatus(ExecutionJob.JobStatus.RUNNING);
                j.setStartedAt(LocalDateTime.now());
                executionJobRepository.save(j);
            });

            AssessmentCodeRunResponse result = this.executeAgainstTestCases(
                    sourceCode, language, evaluationTests, hiddenTestCasesEnabled, userId);

            int visiblePassed = 0;
            int hiddenPassed = 0;
            int skipped = 0;
            for (AssessmentCodeRunResponse.TestCaseResult tcr : result.getTestResults()) {
                if (Boolean.TRUE.equals(tcr.getSkipped())) {
                    ++skipped;
                    continue;
                }
                if (!Boolean.TRUE.equals(tcr.getPassed())) continue;
                if (Boolean.TRUE.equals(tcr.getIsHidden())) {
                    ++hiddenPassed;
                    continue;
                }
                ++visiblePassed;
            }
            int evaluated = Math.max(evaluationTests.size() - skipped, 0);
            int totalPassed = visiblePassed + hiddenPassed;
            double score = evaluated == 0 ? 0.0 : (double) totalPassed / (double) evaluated * 100.0;
            AssessmentSubmission.SubmissionStatus subStatus = (evaluated > 0 && totalPassed == evaluated)
                    ? AssessmentSubmission.SubmissionStatus.PASSED
                    : AssessmentSubmission.SubmissionStatus.FAILED;

            final int finalVisiblePassed = visiblePassed;
            final int finalHiddenPassed = hiddenPassed;
            final int finalEvaluated = evaluated;
            final int finalTotalPassed = totalPassed;
            final double finalScore = score;
            final AssessmentSubmission.SubmissionStatus finalSubStatus = subStatus;

            submissionRepository.findById(submissionId).ifPresent(sub -> {
                sub.setVisibleTestsPassed(finalVisiblePassed);
                sub.setHiddenTestsPassed(finalHiddenPassed);
                sub.setTotalTestCases(finalEvaluated);
                sub.setTotalPassed(finalTotalPassed);
                sub.setScore(finalScore);
                sub.setStatus(finalSubStatus);
                sub.setOutput(result.getOutput());
                sub.setError(result.getError());
                submissionRepository.save(sub);
            });

            executionJobRepository.findById(jobId).ifPresent(j -> {
                j.setStatus(ExecutionJob.JobStatus.COMPLETED);
                j.setResultStatus(finalSubStatus == AssessmentSubmission.SubmissionStatus.PASSED
                        ? ExecutionJob.ResultStatus.SUCCESS : ExecutionJob.ResultStatus.TEST_FAILURE);
                j.setOutput(result.getOutput());
                j.setError(result.getError());
                j.setCompletedAt(LocalDateTime.now());
                executionJobRepository.save(j);
            });

            if (this.messagingTemplate != null) {
                try {
                    Map<String, Object> wsPayload = new LinkedHashMap<>();
                    wsPayload.put("submissionId", submissionId);
                    wsPayload.put("jobId", jobId);
                    wsPayload.put("status", finalSubStatus.name());
                    wsPayload.put("score", finalScore);
                    if (userId != null) {
                        this.messagingTemplate.convertAndSend("/topic/execution/student/" + userId + "/status", wsPayload);
                    }
                    this.messagingTemplate.convertAndSend("/topic/execution/submission/" + submissionId + "/status", wsPayload);
                } catch (Exception wsEx) {
                    log.debug("WebSocket execution status broadcast skipped: {}", wsEx.getMessage());
                }
            }
        } catch (Exception ex) {
            log.error("Async execution failed for submissionId={}: {}", submissionId, ex.getMessage(), ex);
            submissionRepository.findById(submissionId).ifPresent(sub -> {
                sub.setStatus(AssessmentSubmission.SubmissionStatus.ERROR);
                sub.setError(ex.getMessage());
                submissionRepository.save(sub);
            });
            executionJobRepository.findById(jobId).ifPresent(j -> {
                j.setStatus(ExecutionJob.JobStatus.FAILED);
                j.setResultStatus(ExecutionJob.ResultStatus.EXECUTION_SERVICE_ERROR);
                j.setError(ex.getMessage());
                j.setCompletedAt(LocalDateTime.now());
                executionJobRepository.save(j);
            });
            if (this.messagingTemplate != null) {
                try {
                    Map<String, Object> wsPayload = new LinkedHashMap<>();
                    wsPayload.put("submissionId", submissionId);
                    wsPayload.put("jobId", jobId);
                    wsPayload.put("status", "ERROR");
                    wsPayload.put("error", ex.getMessage());
                    if (userId != null) {
                        this.messagingTemplate.convertAndSend("/topic/execution/student/" + userId + "/status", wsPayload);
                    }
                    this.messagingTemplate.convertAndSend("/topic/execution/submission/" + submissionId + "/status", wsPayload);
                } catch (Exception wsEx) {
                    log.debug("WebSocket execution status broadcast skipped: {}", wsEx.getMessage());
                }
            }
        }
    }

    /**
     * Poll status for an asynchronous submission.
     */
    public Map<String, Object> getSubmissionStatus(Long assessmentId, Long submissionId, User user) {
        AssessmentSubmission sub = this.submissionRepository.findById(submissionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Submission not found"));

        if (sub.getAssessment() == null || !sub.getAssessment().getAssessmentId().equals(assessmentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Submission does not belong to the given assessment");
        }

        if (user.getRole() == User.Role.STUDENT) {
            if (sub.getStudent() == null || !sub.getStudent().getUserId().equals(user.getUserId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cannot view another student's submission");
            }
        } else {
            this.authorizationPolicyService.assertAssessmentOwner(assessmentId, user.getEmail());
        }

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("submissionId", sub.getSubmissionId());
        map.put("assessmentId", assessmentId);
        map.put("status", sub.getStatus() != null ? sub.getStatus().name() : "UNKNOWN");
        map.put("score", sub.getScore());
        map.put("totalTestCases", sub.getTotalTestCases());
        map.put("totalPassed", sub.getTotalPassed());
        map.put("visibleTestsPassed", sub.getVisibleTestsPassed());
        map.put("hiddenTestsPassed", sub.getHiddenTestsPassed());
        map.put("output", sub.getOutput());
        map.put("error", sub.getError());
        return map;
    }

    /**
     * Runs a best-effort side effect in its own transaction so that a failure inside it
     * cannot roll back the caller.
     *
     * <p>These progression updates are deliberately non-fatal: a missing
     * {@code level_progress} row (a level added after the student enrolled, or a student
     * who enrolled mid-course) must not cost the student their graded result. But calling
     * them inside the surrounding transaction made the {@code catch} useless — a
     * {@code ResponseStatusException} raised by the nested service marks the shared
     * transaction rollback-only, and catching the Java exception does not clear that flag.
     * The commit then failed with {@code UnexpectedRollbackException} and the whole finish
     * returned 500 with nothing persisted.
     *
     * <p>Running the side effect in a {@code REQUIRES_NEW} transaction isolates the
     * failure. The trade-off is that a successful side effect commits even if the outer
     * transaction later fails; that is the lesser evil, because the outer failure path is
     * the attempt-limit guard, which rejects the finish outright anyway.
     */
    private void runBestEffortInIsolatedTransaction(String description, Runnable action) {
        try {
            TransactionTemplate isolated = new TransactionTemplate(
                    this.transactionTemplateProvider.getObject().getTransactionManager());
            isolated.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            isolated.executeWithoutResult(status -> action.run());
        } catch (Exception ex) {
            log.warn("{}: {}", description, ex.toString());
        }
    }

    /*
     * Two-phase finish so the (potentially 120s) Linux marked-sheet evaluation
     * never holds a pooled DB connection — with 500 concurrent finishes a
     * single-transaction finish would exhaust the Hikari pool and deadlock on
     * the shared assessment.booked_slots dirty-check row. Phase A grades/scores
     * OUTSIDE any transaction (each save auto-commits); Phase B commits the
     * result atomically via TransactionTemplate. The attempt-limit check runs in
     * BOTH phases: the DB unique constraint (assessment_id, student_id,
     * attempt_number) is the cross-instance backstop for double-finishes.
     */
    public AssessmentResultResponse finishAssessment(Long assessmentId, Integer userId) {
        return finishAssessment(assessmentId, userId, null, false);
    }

    public AssessmentResultResponse finishAssessment(Long assessmentId, Integer userId, Integer bookmarkedCount) {
        return finishAssessment(assessmentId, userId, bookmarkedCount, false);
    }

    /**
     * Grades an attempt that a proctoring termination already closed.
     *
     * <p>This is the path the proctoring auto-submit uses. The attempt was
     * TERMINATED before the auto-submit ran, so the normal finish refused it and
     * the student ended up with NO result at all — a "Result Not Found" page
     * for an exam they sat. Here the work they DID is graded and recorded, so
     * the score exists, while the verdict stays honest: a terminated attempt
     * never clears the level, and its result is recorded as NOT_CLEARED.
     *
     * <p>The attempt itself keeps its TERMINATED status, so it still does not
     * consume the assessment attempt limit and the student still cannot resume
     * it — exactly as before.
     */
    public AssessmentResultResponse finishTerminatedAttempt(Long assessmentId, Integer userId,
                                                             Integer bookmarkedCount) {
        return finishAssessment(assessmentId, userId, bookmarkedCount, true);
    }

    private AssessmentResultResponse finishAssessment(Long assessmentId, Integer userId,
                                                      Integer bookmarkedCount,
                                                      boolean gradeTerminatedAttempt) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        User student = (User)this.userRepository.findById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));
        Object finishLock = lockFor(FINISH_LOCKS, assessmentId + ":" + userId);
        synchronized (finishLock) {
            AssessmentResult existingResult = (AssessmentResult)this.resultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId).orElse(null);
// Double-finish guard, keyed on the ATTEMPT (not the booking): the same
            // attempt finishing twice (racing tabs / retried client) must return the
            // already-written result instead of creating a duplicate. A prior result
            // plus an ACTIVE booking does NOT prove a double-finish — after a
            // NOT_CLEARED verdict the booking gate legitimately reopens, the student
            // re-books (new active booking + new attempt row) and this finish grades
            // the NEW attempt into a NEW result row. Comparing the existing result's
            // attempt with the attempt this finish would grade keeps those reattempts
            // functional while still short-circuiting a genuine same-attempt repeat.
            AssessmentAttempt pendingAttempt = this.resolveCurrentAttempt(assessmentId, userId);
            if (existingResult != null
                    && pendingAttempt != null
                    && existingResult.getAttempt() != null
                    && existingResult.getAttempt().getAttemptId().equals(pendingAttempt.getAttemptId())) {
                return this.buildResultResponse(existingResult, assessment, this.buildQuestionDetails(assessmentId, userId, existingResult.getAttempt() != null ? existingResult.getAttempt().getAttemptId() : null));
            }
            // A TERMINATED or INVALIDATED attempt is locked — no result should be
            // created. The session was ended by the proctoring system (violation /
            // instructor action) and the attempt record is immutable from this point.
            // The instructor may later grant an ALLOW_REATTEMPT override which
            // invalidates this attempt and reopens the booking gate for a fresh try.
            AssessmentAttempt lockedAttempt = this.attemptRepository
                    .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                            assessmentId, userId)
                    .orElse(null);
            boolean terminatedAttempt = lockedAttempt != null
                    && (lockedAttempt.getStatus() == AssessmentAttempt.AttemptStatus.TERMINATED
                        || lockedAttempt.getStatus() == AssessmentAttempt.AttemptStatus.INVALIDATED);
            if (terminatedAttempt) {
                // CRITICAL: Update level progression for terminated/invalidated attempts
                // so the student's level status reflects the termination and the reattempt
                // policy is evaluated. Without this, the level stays stuck at BOOKED/IN_PROGRESS.
                if (assessment.getLevel() != null && levelProgressionServiceProvider.getIfAvailable() != null) {
                    final Long terminatedLevelId = assessment.getLevel().getLevelId();
                    final Integer terminatedUserId = userId;
                    runBestEffortInIsolatedTransaction(
                            "Failed to update level progression for terminated attempt on level "
                                    + terminatedLevelId + " student " + terminatedUserId,
                            () -> {
                                this.levelProgressionServiceProvider.getObject().evaluateLevelAssessment(
                                        terminatedUserId, terminatedLevelId, false);
                                log.info("Level progression updated for terminated attempt: levelId={}, student={}",
                                        terminatedLevelId, terminatedUserId);
                            });
                }
                // Canonical: a terminated/invalidated attempt never clears the level.
                // NOT_CLEARED is idempotent and never regresses an already-CLEARED level.
                if (assessment.getLevel() != null && studentProgressionServiceProvider.getIfAvailable() != null) {
                    try {
                        Long relLevelId = assessment.getLevel().getLevelId();
                        boolean alreadyCleared = levelProgressRepository
                                .findByLevel_LevelIdAndStudent_UserId(relLevelId, userId)
                                .map(p -> p.getProgressStatus() == LevelProgress.ProgressStatus.CLEARED)
                                .orElse(false);
                        if (!alreadyCleared) {
                            studentProgressionServiceProvider.getObject().markNotCleared(
                                    userId, relLevelId,
                                    StudentLevelStatusHistory.ChangeSource.ASSESSMENT,
                                    null, "Attempt terminated/invalidated (not cleared)");
                        }
                    } catch (Exception ex) {
                        log.warn("Failed to mark level NOT_CLEARED after termination for level {} student {}: {}",
                                assessment.getLevel().getLevelId(), userId, ex.toString());
                    }
                }
                if (!gradeTerminatedAttempt) {
                    // A student asking to finish an exam that the proctoring
                    // system (or an instructor) already ended must get a clear
                    // answer, not a 200 with an empty body — the old behaviour
                    // left the student on a "Result Not Found" page right after
                    // a success toast.
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "This assessment was already terminated before it could be submitted, "
                                    + "so no result was recorded for it. Your instructor can review the attempt.");
                }
                // gradeTerminatedAttempt: fall through and grade the work the
                // student did. The attempt keeps its TERMINATED status (below),
                // and its result is recorded as NOT_CLEARED — a terminated exam
                // never clears the level.
            }

            // The timer-based auto-submit lands a moment AFTER the slot window
            // closes (the countdown hit zero exactly at the window end). Rejecting
            // it with a 403 left the student stuck on the exam screen while the
            // backend's own sweep already finalized the attempt. Allow the final
            // submission within a short grace window past the slot end; everything
            // else (questions, run/submit, late finishes) still enforces the window.
            this.enforceSlotTimeOrProctoring(assessment, userId, FINISH_GRACE_SECONDS);
            // The attempt is the single immutable lifecycle record of THIS finish.
            // It was created at booking and bound at exam start (device + token).
            // Legacy pre-V035 data (no attempt row) falls back to the old
            // (assessment, student) accounting so nothing regresses.
            AssessmentAttempt attempt = this.resolveCurrentAttempt(assessmentId, userId);
            Long attemptId = attempt != null ? attempt.getAttemptId() : null;
            if (attempt != null && attempt.getStatus() == AssessmentAttempt.AttemptStatus.CREATED) {
                // Exam ran without an explicit start binding (defensive): pick the
                // pending attempt up through the same ELIGIBLE transition.
                attempt.setStatus(AssessmentAttempt.AttemptStatus.ELIGIBLE);
                this.attemptRepository.save(attempt);
            }
            // A finish with neither an attempt nor a single recorded answer is not a
            // submission — it is a stray client call: a stale tab, a retried request, or a
            // student who was never admitted and never opened the paper. Grading it used to
            // publish a 0% result AND flip the booking to COMPLETED, which dropped the
            // student out of the instructor's roll-call (so they could no longer be marked
            // PRESENT) and locked them out of an exam they never sat. Refuse it loudly and
            // touch nothing. The legacy pre-V035 shape (no attempt row but real answers) is
            // preserved because those submissions are non-empty.
            if (!gradeTerminatedAttempt && attempt == null && lockedAttempt == null
                    && this.submissionsForAttempt(assessmentId, userId, null).isEmpty()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "There is nothing to submit for this assessment: no attempt was started "
                                + "for your booking. Start the assessment before submitting it.");
            }
            // STU-024: the attempt-limit gate must run BEFORE the attempt is marked
            // SUBMITTED. The phases below are long (Linux marked-sheet eval up to 120s)
            // and deliberately run outside any DB transaction, so refusing the limit
            // after the SUBMITTED write would strand the attempt in a non-terminal state
            // the student can neither finish nor restart.
            Integer attemptLimit = assessment.getAttemptLimit();
            long existingAttempts = this.resultRepository.countByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId);
            if (attemptLimit != null && existingAttempts >= (long)attemptLimit.intValue()) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Attempt limit reached. You have used all " + attemptLimit + " allowed attempt(s).");
            }
            List<AssessmentSubmission> submissions = this.submissionsForAttempt(assessmentId, userId, attemptId);
            LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion = new LinkedHashMap<Long, AssessmentSubmission>();
            for (AssessmentSubmission sub : submissions) {
                // Detached historical answers (question deleted by the instructor)
                // cannot be re-scored here — keep them out of this attempt's scoring.
                if (sub.getQuestion() == null) continue;
                latestPerQuestion.putIfAbsent(sub.getQuestion().getQuestionId(), sub);
            }
            if (attempt != null && attempt.getStatus() != AssessmentAttempt.AttemptStatus.SUBMITTED
                    && attempt.getStatus() != AssessmentAttempt.AttemptStatus.EVALUATING) {
                attempt.setStatus(AssessmentAttempt.AttemptStatus.SUBMITTED);
                attempt.setSubmittedAt(AssessmentSlotTimeUtil.nowDateTime());
                this.attemptRepository.save(attempt);
            }
            // Phase A — auto-score Linux script answers from the assessment's
            // marked sheet while the student's container is still available
            // (best-effort). The marked sheet evaluates the FINAL container state,
            // so every question gets a PASSED/FAILED/PARTIAL outcome. Deliberately
            // OUTSIDE any DB transaction (docker exec may take up to 120s).
            this.evaluateLinuxMarkedSheet(assessment, student, latestPerQuestion);
            // Re-score MCQs + compute totals via the shared helper (same rules as the
            // slot-finalization path).
            ScoredSubmissions scored = scoreLatestSubmissions(assessmentId, userId, latestPerQuestion, attempt);
            double totalScore = scored.totalScore;
            double maxScore = scored.scorable;
            ArrayList<AssessmentResultResponse.QuestionSubmissionDetail> details = this.buildQuestionDetails(assessmentId, userId, attemptId);
            // Negative marking can push totalScore below zero — clamp the displayed
            // percentage at 0 (the student can't score below zero on the report).
            double percentage = percentageOf(totalScore, maxScore);
            boolean codeReviewEligible = isCodeReviewEligible(assessment, percentage);
            // Category-wise grading. Derived from the EXACT section aggregates the total was
            // summed from (scored.sections), so the category table, the section cards and the
            // overall total can never disagree. With no REQUIRED criterion for a category the
            // paper uses, `gatingEnabled` is false and the historical overall rule decides —
            // behaviour for such a paper is unchanged.
            CategoryAggregate categoryAggregate = this.scoreCategories(assessment, scored.sections);
            boolean initialPassed = categoryAggregate.gatingEnabled
                    ? categoryAggregate.passed
                    : percentage >= (double) resolvePassPercentage(assessment);
            if (!categoryAggregate.gatingEnabled && scored.sections != null && !scored.sections.isEmpty()) {
                List<AssessmentResultResponse.SectionResult> sectionResults = this.toSectionResults(assessment, scored.sections, details);
                boolean anySectionFailed = sectionResults.stream()
                        .anyMatch(sr -> Boolean.FALSE.equals(sr.getPassed()));
                if (anySectionFailed) {
                    initialPassed = false;
                }
            }
            final boolean passed = initialPassed;
            String overallStatus = categoryAggregate.gatingEnabled
                    ? categoryAggregate.status
                    : (passed ? CATEGORY_STATUS_PASSED : CATEGORY_STATUS_FAILED);
            // Freeze the totals, thresholds and statuses into the result so editing the
            // configuration later cannot rewrite this finalized grading.
            double snapshotObtained = Math.max(0.0d,
                    maxScore > 0.0d ? Math.min(totalScore, maxScore) : 0.0d);
            String gradingSnapshotJson = this.buildGradingSnapshotJson(assessment, categoryAggregate,
                    snapshotObtained, Math.max(0.0d, maxScore), percentage, passed, overallStatus);
            int attemptNumber = attempt != null && attempt.getAttemptNumber() != null
                    ? attempt.getAttemptNumber()
                    : (int)existingAttempts + 1;
            if (attempt != null) {
                attempt.setStatus(AssessmentAttempt.AttemptStatus.EVALUATING);
                this.attemptRepository.save(attempt);
            }
            // OBE attainment input (Phase 7). Computed here, in Phase A, because it must
            // read the SAME question set and the SAME grades the scoring pass above used;
            // the write itself happens inside the Phase B transaction below. A paper that
            // is not OBE-configured adds no row at all, so legacy behaviour is unchanged.
            final boolean frozenObeQuestionSet = attempt != null
                    && attempt.getQuestionSetJson() != null
                    && !attempt.getQuestionSetJson().isBlank();
            final List<AssessmentObeAttainmentService.GradedQuestion> obeGradedQuestions =
                    this.collectGradedQuestionsForObe(assessment, attempt, latestPerQuestion);
            final Integer obeThresholdPercentage = Integer.valueOf(resolvePassPercentage(assessment));
            final String obeThresholdSource = assessment.getPassMarks() != null
                    ? AssessmentObeAttainmentService.THRESHOLD_SOURCE_CONFIGURED
                    : AssessmentObeAttainmentService.THRESHOLD_SOURCE_DEFAULT;
            // Phase B — atomic commit.
            AssessmentResultResponse finishResult;
            try {
                finishResult = this.transactionTemplateProvider.getObject().execute(status -> {
                if (attemptLimit != null && this.resultRepository.countByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId) >= (long)attemptLimit.intValue()) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Attempt limit reached. You have used all " + attemptLimit + " allowed attempt(s).");
                }
                this.studentBookingRepository.findActiveBooking(userId, assessmentId).stream().findFirst().ifPresent(booking -> {
                    booking.setStatus(StudentBooking.BookingStatus.COMPLETED);
                    booking.setUpdatedAt(AssessmentSlotTimeUtil.nowDateTime());
                    this.studentBookingRepository.save(booking);
                });
                
                AssessmentAttempt finalAttempt = attemptId != null
                        ? this.attemptRepository.findById(attemptId).orElse(null)
                        : null;
                boolean manualCorrection = assessment.getResultVisibility() == Assessment.ResultVisibility.MANUAL;
                // A terminated/invalidated attempt is graded so the student can see
                // the score for the work they did, but it never counts as cleared:
                // the exam was ended by policy, so the verdict is NOT_CLEARED even
                // when the score is high.
                AssessmentResult.FinalStatus finalStatus = manualCorrection
                        ? AssessmentResult.FinalStatus.PENDING
                        : (terminatedAttempt
                            ? AssessmentResult.FinalStatus.NOT_CLEARED
                            : (passed ? AssessmentResult.FinalStatus.CLEARED : AssessmentResult.FinalStatus.NOT_CLEARED));
                AssessmentResult result = AssessmentResult.builder().assessment(assessment).student(student).attemptNumber(attemptNumber).attempt(finalAttempt).published(!manualCorrection).finalStatus(finalStatus).build();
                result.setTotalScore(totalScore);
                result.setMaxScore(maxScore);
                result.setPercentage(percentage);
                // Immutable grading snapshot: the totals, thresholds and category statuses
                // this attempt was graded against. Written before the insert so the row is
                // frozen in one statement; null for a section-less paper (nothing to freeze).
                result.setGradingSnapshotJson(gradingSnapshotJson);
                result.setSnapshotVersion(gradingSnapshotJson != null
                        ? Integer.valueOf(GRADING_SNAPSHOT_VERSION) : null);
                result.setCodeReviewEligible(codeReviewEligible);
                result.setBookmarkedCount(bookmarkedCount != null ? bookmarkedCount : 0);
                try {
                    this.resultRepository.saveAndFlush(result);
                } catch (DataIntegrityViolationException e) {
                    result = (AssessmentResult)this.resultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId).orElseThrow(() -> e);
                } finally {
                    if (finalAttempt != null) {
                        finalAttempt.setResult(result);
                        if (terminatedAttempt) {
                            // The attempt was already closed by the proctoring
                            // system; grading it does not make it resumable and
                            // must not let it count against the attempt limit.
                            // Only the result link is added.
                            finalAttempt.setCompletedAt(AssessmentSlotTimeUtil.nowDateTime());
                        } else {
                            finalAttempt.setStatus(AssessmentAttempt.AttemptStatus.COMPLETED);
                            finalAttempt.setCompletedAt(AssessmentSlotTimeUtil.nowDateTime());
                        }
                        this.attemptRepository.save(finalAttempt);
                    }
                }
                // Freeze the OBE attainment picture (Phase 7) in the SAME transaction that
                // persists the result, so a report can never disagree with what was graded.
                // Best-effort: attainment is derived reporting data, so a failure here is
                // logged and must never roll back a legitimate result.
                try {
                    if (this.assessmentObeAttainmentService != null) {
                        this.assessmentObeAttainmentService.snapshotOnGrade(assessment, attemptId,
                                result.getResultId(), obeGradedQuestions, frozenObeQuestionSet,
                                obeThresholdPercentage, obeThresholdSource);
                    }
                } catch (Exception ex) {
                    log.warn("Could not freeze OBE attainment for assessment {} attempt {}: {}",
                            assessmentId, attemptId, ex.toString());
                }
                if (passed && !manualCorrection && !terminatedAttempt && assessment.getLevel() == null) {
                    // Only for LEVEL-LESS assessments. A level-linked assessment is one
                    // step of a course: passing it completes THAT LEVEL, and the course
                    // is completed only when the FINAL level is cleared
                    // (LevelProgressionService.evaluateLevelAssessment). Completing the
                    // enrollment here marked the whole course done after the first level.
                    this.courseEnrollmentRepository.findByCourse_CourseIdAndStudent_UserId(
                            this.requireAssessmentCourse(assessment).getCourseId(), userId).ifPresent(enrollment -> {
                        if (!Boolean.TRUE.equals(enrollment.getCompleted())) {
                            enrollment.setCompleted(true);
                            enrollment.setCompletedAt(AssessmentSlotTimeUtil.nowDateTime());
                            this.courseEnrollmentRepository.save(enrollment);
                        }
                    });
                }
                // CRITICAL: Update level progression when assessment is linked to a level.
                // In Manual Correction (resultVisibility==MANUAL) no auto-grading happens
                // at finish: the level is suspended at SUBMITTED so the booking gate stays
                // closed, nothing is Cleared/unlocked, and the student sees Result Pending
                // until the instructor verdict (markCleared/markNotCleared/markBlocked).
                if (assessment.getLevel() != null && levelProgressionServiceProvider.getIfAvailable() != null
                        && !terminatedAttempt) {
                    final Long relLevelId = assessment.getLevel().getLevelId();
                    final Integer relUserId = userId;
                    runBestEffortInIsolatedTransaction(
                            "Failed to update level progression for level " + relLevelId + " student " + relUserId,
                            () -> {
                                if (manualCorrection) {
                                    this.levelProgressionServiceProvider.getObject().suspendAssessmentAtSubmission(relUserId, relLevelId);
                                } else {
                                    this.levelProgressionServiceProvider.getObject().evaluateLevelAssessment(
                                            relUserId, relLevelId, passed);
                                }
                                log.info("Level progression updated: levelId={}, student={}, passed={}, manualCorrection={}",
                                        relLevelId, relUserId, passed, manualCorrection);
                            });
                }
                // Canonical progression (single writer): assessment pass → CLEARED,
                // non-pass → NOT_CLEARED. A non-pass NEVER regresses an already-CLEARED
                // level (once cleared, stays cleared unless a confirmed admin/proctoring
                // decision overrides it). Manual Correction makes NO canonical decision
                // here — the level stays NOT_CLEARED (no history row = pending) until the
                // instructor verdict. Wrap in the same transactional lambda.
                if (assessment.getLevel() != null && studentProgressionServiceProvider.getIfAvailable() != null
                        && !manualCorrection && !terminatedAttempt) {
                    final Long canonLevelId = assessment.getLevel().getLevelId();
                    final Integer canonUserId = userId;
                    runBestEffortInIsolatedTransaction(
                            "Failed to update canonical progression for level " + canonLevelId + " student " + canonUserId,
                            () -> {
                                if (passed) {
                                    studentProgressionServiceProvider.getObject().markCleared(
                                            canonUserId, canonLevelId,
                                            StudentLevelStatusHistory.ChangeSource.ASSESSMENT,
                                            null, "Assessment passed (finish)");
                                } else {
                                    boolean alreadyCleared = levelProgressRepository
                                            .findByLevel_LevelIdAndStudent_UserId(canonLevelId, canonUserId)
                                            .map(p -> p.getProgressStatus() == LevelProgress.ProgressStatus.CLEARED)
                                            .orElse(false);
                                    if (!alreadyCleared) {
                                        studentProgressionServiceProvider.getObject().markNotCleared(
                                                canonUserId, canonLevelId,
                                                StudentLevelStatusHistory.ChangeSource.ASSESSMENT,
                                                null, "Assessment not cleared (finish)");
                                    }
                                }
                            });
                }
                return this.buildResultResponse(result, assessment, details);
            });
            } catch (RuntimeException ex) {
                // The attempt was moved to SUBMITTED / EVALUATING OUTSIDE this
                // transaction (the marked-sheet evaluation in Phase A must not hold
                // a connection for up to 120s). If the commit failed - the attempt
                // limit being hit under the transaction is the realistic case - the
                // attempt would be stranded in EVALUATING with no result and could
                // never be finished again. Put it back where it was so the student
                // can retry.
                this.restoreAttemptAfterFailedFinish(attempt);
                throw ex;
            }
            // Cancel any remaining active execution jobs for this student
            // to free pool resources (Section 19: Failure Recovery)
            try {
                this.executionSchedulerService.cancelJobsForStudentOnAssessment(assessmentId, userId);
            } catch (Exception ex) {
                log.debug("Failed to cancel execution jobs after finish: {}", ex.getMessage());
            }
            return finishResult;
        }
    }

    /**
     * Fire-and-forget finish used by the proctoring auto-submit path (e.g.
     * INACTIVITY_TIMEOUT termination). Runs on the async executor so a slow
     * docker marked-sheet evaluation never blocks the caller's transaction.
     */
    @Async
    public void finishAssessmentAsync(Long assessmentId, Integer userId) {
        try {
            this.finishAssessment(assessmentId, userId);
        } catch (Exception ex) {
            log.warn("Async auto-submit failed for assessment {} student {}: {}", assessmentId, userId, ex.toString());
        }
    }

    /**
     * Fire-and-forget finish for an attempt a proctoring termination already
     * closed (INACTIVITY_TIMEOUT, a policy threshold, an AI violation).
     *
     * <p>Grades the work the student did so a result EXISTS — without this the
     * auto-submit was a guaranteed no-op, because the attempt had already been
     * marked TERMINATED and the normal finish refused it. The student saw an
     * "Auto-submitted" banner and then a "Result Not Found" page.
     */
    @Async
    public void finishTerminatedAttemptAsync(Long assessmentId, Integer userId) {
        try {
            this.finishTerminatedAttempt(assessmentId, userId, null);
        } catch (Exception ex) {
            log.warn("Async terminated-attempt grading failed for assessment {} student {}: {}",
                    assessmentId, userId, ex.toString());
        }
    }


    private ArrayList<AssessmentResultResponse.QuestionSubmissionDetail> buildQuestionDetails(Long assessmentId, Integer userId, Long attemptId) {
        ArrayList<AssessmentResultResponse.QuestionSubmissionDetail> details = new ArrayList<AssessmentResultResponse.QuestionSubmissionDetail>();
        LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion = new LinkedHashMap<Long, AssessmentSubmission>();
        for (AssessmentSubmission sub : this.submissionsForAttempt(assessmentId, userId, attemptId)) {
            if (!this.submissionQuestionResolvable(sub)) continue;
            latestPerQuestion.putIfAbsent(this.resolveQuestionId(sub), sub);
        }
        for (AssessmentSubmission sub : latestPerQuestion.values()) {
            details.add(AssessmentResultResponse.QuestionSubmissionDetail.builder().questionId(this.resolveQuestionId(sub)).questionTitle(this.resolveQuestionTitle(sub)).difficulty(this.resolveDifficultyName(sub)).sourceCode(sub.getSourceCode()).language(sub.getLanguage()).totalTestCases(sub.getTotalTestCases()).totalPassed(sub.getTotalPassed()).score(sub.getScore()).status(sub.getStatus().name()).marks(this.resolveQuestionMarks(sub)).build());
        }
        return details;
    }

    private AssessmentResultResponse buildResultResponse(AssessmentResult result, Assessment assessment, List<AssessmentResultResponse.QuestionSubmissionDetail> details) {
        Integer bmCount = result.getBookmarkedCount() != null ? result.getBookmarkedCount() : 0;
        // The summary must describe THIS result's attempt. Resolving the "latest"
        // attempt instead (as this used to) mixed a reattempt's question set with the
        // graded result's submissions, producing wrong totals/breaks and even a
        // negative notAttempted count.
        AssessmentResultResponse.ExecutionSummary executionSummary = this.buildExecutionSummary(
                assessment, details, bmCount, result.getAttempt());
        List<SectionScore> sectionScores = this.resolveSectionScores(assessment, details, result.getAttempt());
        List<AssessmentResultResponse.SectionResult> sectionResults =
                this.toSectionResults(assessment, sectionScores, details);
        CategoryAggregate categoryAggregate = this.scoreCategories(assessment, sectionScores);
        GradingSnapshot snapshot = this.readGradingSnapshot(result);

        // On a sectioned paper the OVERALL must be the sum of the section results, not the
        // maxScore that happened to be persisted when the attempt was finished. Those two
        // genuinely disagree for a historical attempt: a result graded before the section
        // was configured carries the then-current assessment-wide maximum (e.g. 100) while
        // the section cards now derive their own maxima from the stored section
        // configuration. Publishing the stored figure beside section cards that sum to
        // something else is the "total does not match its own sections" defect, so the
        // section figures are authoritative here.
        //
        // The persisted columns are left untouched: they are the historical record of what
        // the student was actually graded against, and rewriting them would corrupt past
        // results. A section-less assessment keeps the stored values exactly.
        Double totalScore = result.getTotalScore();
        Double maxScore = result.getMaxScore();
        Double percentage = result.getPercentage();
        boolean passed;
        String derivedStatus;
        List<CategoryResult> categoryResults;
        boolean categoryGatingEnabled;
        if (snapshot != null) {
            // FROZEN result. Everything below is what the student was graded against at
            // finish time, so an instructor editing the scoring configuration afterwards
            // can never rewrite this verdict. The section-sum override is deliberately
            // skipped: the snapshot's totals already describe the graded paper.
            if (snapshot.getTotalObtained() != null) totalScore = snapshot.getTotalObtained();
            if (snapshot.getTotalMaximum() != null) maxScore = snapshot.getTotalMaximum();
            if (snapshot.getPercentage() != null) percentage = snapshot.getPercentage();
            categoryGatingEnabled = Boolean.TRUE.equals(snapshot.getCategoryGatingEnabled());
            passed = Boolean.TRUE.equals(snapshot.getPassed());
            derivedStatus = snapshot.getOverallStatus();
            categoryResults = snapshot.getCategories() != null ? snapshot.getCategories() : List.of();
        } else {
            if (!sectionResults.isEmpty()) {
                double sumMax = 0.0d;
                double sumObtained = 0.0d;
                for (AssessmentResultResponse.SectionResult section : sectionResults) {
                    sumMax += section.getMaxMarks() != null ? section.getMaxMarks() : 0.0d;
                    sumObtained += section.getObtainedMarks() != null ? section.getObtainedMarks() : 0.0d;
                }
                if (sumMax > 0.0d) {
                    maxScore = Double.valueOf(sumMax);
                    totalScore = Double.valueOf(sumObtained);
                    percentage = Double.valueOf(Math.max(0.0d, Math.min(100.0d, sumObtained / sumMax * 100.0d)));
                }
            }
            categoryGatingEnabled = categoryAggregate.gatingEnabled;
            passed = categoryGatingEnabled
                    ? categoryAggregate.passed
                    : percentage != null && percentage >= (double) resolvePassPercentage(assessment);
            if (!categoryGatingEnabled && sectionResults != null && !sectionResults.isEmpty()) {
                boolean anySectionFailed = sectionResults.stream()
                        .anyMatch(sr -> Boolean.FALSE.equals(sr.getPassed()));
                if (anySectionFailed) {
                    passed = false;
                }
            }
            derivedStatus = categoryGatingEnabled
                    ? categoryAggregate.status
                    : (passed ? CATEGORY_STATUS_PASSED : CATEGORY_STATUS_FAILED);
            categoryResults = categoryAggregate.categories;
        }

        return AssessmentResultResponse.builder().resultId(result.getResultId()).assessmentId(assessment.getAssessmentId()).assessmentTitle(assessment.getTitle()).totalScore(totalScore).maxScore(maxScore).percentage(percentage).passed(passed).passMarks(assessment.getPassMarks()).attemptNumber(result.getAttemptNumber()).attemptLimit(assessment.getAttemptLimit()).resultVisibility(assessment.getResultVisibility().name()).finalStatus(result.getFinalStatus() != null ? result.getFinalStatus().name() : "PENDING").verdictReason(result.getVerdictReason()).published(result.getPublished()).codeReviewEligible(result.getCodeReviewEligible()).reviewStatus(result.getReviewStatus() != null ? result.getReviewStatus().name() : "PENDING").studentComment(result.getStudentComment()).instructorFeedback(result.getInstructorFeedback()).completedAt(result.getCompletedAt()).bookmarkedCount(bmCount).executionSummary(executionSummary).questionDetails(details).sectionResults(sectionResults).categoryResults(categoryResults).derivedStatus(derivedStatus).categoryGatingEnabled(Boolean.valueOf(categoryGatingEnabled)).build();
    }

    /**
     * Groups a result per section for a multi-section assessment.
     *
     * <p>Uses the attempt's own frozen question set so a section reports exactly the
     * questions this student was actually asked in it, and the section's EFFECTIVE
     * configuration: its own max marks and pass mark when set, otherwise the
     * assessment-level values. Nothing is persisted — the grouping is derived from the
     * existing question/section relationship and submissions, so a section result can never
     * drift from the question-wise result it is built from.
     *
     * <p>Returns an empty list for an assessment with no sections, and for a result with no
     * attempt, so every pre-existing result is unchanged.
     */
    private List<AssessmentResultResponse.SectionResult> buildSectionResults(Assessment assessment, Double assessmentMaxMarks, List<AssessmentResultResponse.QuestionSubmissionDetail> details, AssessmentAttempt attempt) {
        List<SectionScore> sectionScores = this.resolveSectionScores(assessment, details, attempt);
        return this.toSectionResults(assessment, sectionScores, details);
    }

    /**
     * The authoritative section aggregates behind a result.
     *
     * <p>These very {@link SectionScore} objects also drive the paper's overall total and
     * its category results, so a section card, the total and a category can never disagree.
     * Extracted from {@link #buildSectionResults} so the result-response path can score
     * ONCE and feed both the section cards and the category table.
     */
    private List<SectionScore> resolveSectionScores(Assessment assessment, List<AssessmentResultResponse.QuestionSubmissionDetail> details, AssessmentAttempt attempt) {
        if (assessment == null || assessment.getAssessmentId() == null || attempt == null) {
            return List.of();
        }
        Map<Long, AssessmentResultResponse.QuestionSubmissionDetail> detailByQuestion = new HashMap<Long, AssessmentResultResponse.QuestionSubmissionDetail>();
        if (details != null) {
            for (AssessmentResultResponse.QuestionSubmissionDetail detail : details) {
                if (detail.getQuestionId() != null) {
                    detailByQuestion.put(detail.getQuestionId(), detail);
                }
            }
        }

        // The authoritative submissions behind those details, so every section is priced by
        // the shared core the overall total uses. When they cannot be loaded (a detached
        // legacy result, or an attempt with no resolvable student) the already-persisted
        // detail scores are graded instead, so old results render exactly as they always
        // did. Both paths run the same aggregation and the same denominator rule.
        Map<Long, AssessmentSubmission> submissionByQuestion = new HashMap<Long, AssessmentSubmission>();
        boolean haveSubmissions = false;
        Integer attemptUserId = attempt.getStudent() != null ? attempt.getStudent().getUserId() : null;
        if (attemptUserId != null) {
            try {
                for (AssessmentSubmission sub : this.submissionsForAttempt(assessment.getAssessmentId(), attemptUserId, attempt.getAttemptId())) {
                    if (sub.getQuestion() == null) continue;
                    submissionByQuestion.putIfAbsent(sub.getQuestion().getQuestionId(), sub);
                }
                haveSubmissions = true;
            } catch (Exception ex) {
                submissionByQuestion.clear();
            }
        }

        // THE section totals. These very SectionScore objects also drive accumulateScores'
        // overall, so the section cards and the assessment total are guaranteed to agree.
        final Map<Long, AssessmentResultResponse.QuestionSubmissionDetail> legacyDetails = detailByQuestion;
        List<SectionScore> sectionScores = haveSubmissions
                ? this.scoreSections(assessment, submissionByQuestion, attempt)
                : this.scoreSections(assessment, attempt, question -> this.gradeFromDetail(question,
                        legacyDetails.get(question.getQuestionId())));
        return sectionScores != null ? sectionScores : List.of();
    }

    /**
     * Renders section aggregates as the section cards a result shows. Pure rendering — it
     * prices nothing, so a card can only ever publish what {@link #resolveSectionScores}
     * graded.
     */
    private List<AssessmentResultResponse.SectionResult> toSectionResults(Assessment assessment, List<SectionScore> sectionScores, List<AssessmentResultResponse.QuestionSubmissionDetail> details) {
        if (assessment == null || sectionScores == null || sectionScores.isEmpty()) {
            return List.of();
        }
        Map<Long, AssessmentResultResponse.QuestionSubmissionDetail> detailByQuestion = new HashMap<Long, AssessmentResultResponse.QuestionSubmissionDetail>();
        if (details != null) {
            for (AssessmentResultResponse.QuestionSubmissionDetail detail : details) {
                if (detail.getQuestionId() != null) {
                    detailByQuestion.put(detail.getQuestionId(), detail);
                }
            }
        }

        List<AssessmentResultResponse.SectionResult> sectionResults = new ArrayList<AssessmentResultResponse.SectionResult>();
        for (SectionScore sectionScore : sectionScores) {
            AssessmentSection section = sectionScore.section;
            List<AssessmentResultResponse.QuestionSubmissionDetail> sectionDetails = new ArrayList<AssessmentResultResponse.QuestionSubmissionDetail>();
            for (AssessmentQuestion question : sectionScore.questions) {
                AssessmentResultResponse.QuestionSubmissionDetail detail = detailByQuestion.get(question.getQuestionId());
                if (detail == null) {
                    sectionDetails.add(AssessmentResultResponse.QuestionSubmissionDetail.builder()
                            .questionId(question.getQuestionId())
                            .questionTitle(question.getTitle())
                            .difficulty(question.getDifficulty() != null ? question.getDifficulty().name() : null)
                            .status("NOT_ANSWERED")
                            .marks(this.effectiveMarksOf(question))
                            .build());
                } else {
                    // Stamp the EFFECTIVE marks onto the detail: the flat builder may have
                    // had to fall back to a snapshot, while this question's own section
                    // configuration is the authority for what it was actually worth. Using
                    // the raw per-question column here would publish a number the scorer
                    // never applied.
                    detail.setMarks(this.effectiveMarksOf(question));
                    sectionDetails.add(detail);
                }
            }

            double max = sectionScore.max();
            Double percentage = sectionScore.percentage();
            // Section pass criteria: the section's own when configured, otherwise the
            // assessment's existing rule. No section-level criterion is ever invented.
            Double passMarks = sectionScore.passMarks(assessment);
            int total = sectionScore.questions.size();
            int attempted = sectionScore.correct + sectionScore.wrong + sectionScore.ungraded;
            String status = attempted == 0 ? "NOT_STARTED"
                    : (attempted >= total ? "COMPLETED" : "IN_PROGRESS");
            double marksSum = 0.0d;
            double uniformMarks = 0.0d;
            boolean uniform = true;
            boolean firstQuestion = true;
            for (AssessmentQuestion question : sectionScore.questions) {
                double questionMarks = this.marksOf(question);
                marksSum += questionMarks;
                if (firstQuestion) {
                    uniformMarks = questionMarks;
                    firstQuestion = false;
                } else if (uniformMarks != questionMarks) {
                    uniform = false;
                }
            }
            // When the section configures marksPerQuestion, it is the authoritative
            // per-question value. Otherwise derive it from the questions as before. The
            // synthetic Unsectioned group has no section, so it always derives from its own
            // questions.
            Double marksPerQuestion;
            if (section != null && section.getMarksPerQuestion() != null && section.getMarksPerQuestion() > 0) {
                marksPerQuestion = Double.valueOf(section.getMarksPerQuestion().doubleValue());
            } else if (total == 0) {
                marksPerQuestion = null;
            } else {
                marksPerQuestion = Double.valueOf(uniform ? uniformMarks : marksSum / total);
            }
            Double negativeMarking = section != null && section.getNegativeMarking() != null
                    ? section.getNegativeMarking()
                    : assessment.getNegativeMarking();

            sectionResults.add(AssessmentResultResponse.SectionResult.builder()
                    // A null sectionId marks the synthetic Unsectioned group. The report page
                    // already buckets questions by `sectionId ?? 'unsectioned'`, so the card and
                    // its questions stay together instead of the card being dropped.
                    .sectionId(section != null ? section.getSectionId() : null)
                    .sectionTitle(section != null ? section.getTitle() : "Unsectioned")
                    .displayOrder(section != null ? section.getDisplayOrder() : null)
                    .maxMarks(Double.valueOf(max))
                    .obtainedMarks(Double.valueOf(sectionScore.obtained))
                    .percentage(percentage)
                    .passMarks(passMarks)
                    .passed(passMarks != null && percentage != null
                            ? Boolean.valueOf(percentage.doubleValue() >= passMarks.doubleValue()) : null)
                    .totalQuestions(Integer.valueOf(total))
                    .answeredQuestions(Integer.valueOf(attempted))
                    .status(status)
                    .questionFormat(sectionScore.format())
                    .marksPerQuestion(marksPerQuestion)
                    .negativeMarking(negativeMarking)
                    .maxMarksSource(sectionScore.maxMarksSource())
                    .positiveMarks(Double.valueOf(sectionScore.positive))
                    .negativeMarks(Double.valueOf(sectionScore.negative))
                    .correctQuestions(Integer.valueOf(sectionScore.correct))
                    .wrongQuestions(Integer.valueOf(sectionScore.wrong))
                    .unansweredQuestions(Integer.valueOf(sectionScore.unanswered))
                    .ungradedQuestions(Integer.valueOf(sectionScore.ungraded))
                    .questions(sectionDetails)
                    .build());
        }
        return sectionResults;
    }

    /**
     * Grades a question from an already-built submission detail, for the legacy path where
     * the raw submissions could not be loaded. Mirrors {@link #gradeQuestion} on the stored
     * percentage-like score, so a historical result renders exactly as it used to.
     */
    private QuestionMark gradeFromDetail(AssessmentQuestion question, AssessmentResultResponse.QuestionSubmissionDetail detail) {
        double marks = this.marksOf(question);
        if (detail == null || detail.getScore() == null) {
            boolean linux = QuestionFormatResolver.LINUX.equals(QuestionFormatResolver.fromQuestion(question));
            return new QuestionMark(OUTCOME_UNANSWERED, 0.0d, 0.0d, 0.0d, marks, !linux);
        }
        if ("PENDING".equalsIgnoreCase(String.valueOf(detail.getStatus()))) {
            return new QuestionMark(OUTCOME_UNGRADED, 0.0d, 0.0d, 0.0d, marks, false);
        }
        double net = this.rawMarksFor(question, detail.getScore());
        if (net < 0.0d) {
            return new QuestionMark(OUTCOME_WRONG, 0.0d, -net, net, marks, true);
        }
        return new QuestionMark(net > 0.0d ? OUTCOME_CORRECT : OUTCOME_WRONG, net, 0.0d, net, marks, true);
    }

    /**
     * The marks a question is worth, defaulting to 1 when unset — the same fallback the
     * scoring denominator uses, so section marks and overall marks can never disagree.
     * When the question's section has a configured marksPerQuestion, that value wins
     * over the question's own marks, so a section can price all its questions uniformly.
     */
    private double marksOf(AssessmentQuestion question) {
        return this.marksOf(question, question != null ? question.getSection() : null);
    }

    private double marksOf(AssessmentQuestion question, AssessmentSection section) {
        if (section != null && section.getMarksPerQuestion() != null && section.getMarksPerQuestion() > 0) {
            return section.getMarksPerQuestion().doubleValue();
        }
        if (question == null || question.getMarks() == null || question.getMarks().doubleValue() <= 0) {
            return 1.0d;
        }
        return question.getMarks().doubleValue();
    }

    /**
     * THE single source of truth for "what is this question worth", as the whole-number
     * value every DISPLAY path (result cards, per-question detail rows, instructor report,
     * question analysis, execution summary) must publish.
     *
     * <p>Reading {@code question.getMarks()} directly is a bug whenever the question's
     * section configures {@code marksPerQuestion}: the stored per-question column is then
     * a leftover that no longer reflects the section's pricing, so the scorer and the UI
     * would disagree. Concretely, a section configured for 1 mark/question whose question
     * rows still carry 50 is graded at 1 while every result and report row announces 50.
     * All such reads go through this method (or {@link #marksOf}) so the published marks
     * are always the ones actually applied.
     */
    private Integer effectiveMarksOf(AssessmentQuestion question) {
        if (question == null) {
            return null;
        }
        return Integer.valueOf((int) Math.round(this.marksOf(question)));
    }

    /**
     * Converts a stored percentage-like submission score into that question's raw marks.
     * Mirrors the conversion in scoreLatestSubmissions (correct = +marks, wrong MCQ =
     * -negativeMarking% of marks, coding = passed% of marks) so a section breakdown and the
     * overall result are always computed on the same basis.
     */
    private double rawMarksFor(AssessmentQuestion question, Double percentageLikeScore) {
        double marks = this.marksOf(question);
        double subScore = percentageLikeScore != null ? percentageLikeScore.doubleValue() : 0.0d;
        return (subScore / 100.0d) * marks;
    }

    // ------------------------------------------------------------------
    // Section-wise scoring core.
    //
    // ONE grader, used by the authoritative final score, the persisted
    // section breakdown and the live section-progress endpoint, so a
    // question can never be priced one way for the overall total and a
    // different way for its section. Every rule is resolved from the
    // question's OWN section first and only then from the assessment, so
    // one section's configuration can never price another section.
    // ------------------------------------------------------------------

    /**
     * The negative-marking percentage that applies to a question: its own section's
     * configured value when set, otherwise the assessment-level value.
     *
     * <p>The unit is unchanged from the existing model — a percentage (0-100) of THAT
     * question's marks, not a raw-mark deduction. Only the source of the number becomes
     * section-aware, so a single-section assessment scores exactly as it did before.
     */
    private double negativeMarkingPercentFor(Assessment assessment, AssessmentQuestion question) {
        AssessmentSection section = question == null ? null : question.getSection();
        if (section != null && section.getNegativeMarking() != null) {
            return this.clampNegativeMarking(section.getNegativeMarking());
        }
        if (assessment == null || assessment.getNegativeMarking() == null) {
            return 0.0d;
        }
        return this.clampNegativeMarking(assessment.getNegativeMarking());
    }

    private double clampNegativeMarking(Double value) {
        if (value == null) {
            return 0.0d;
        }
        return Math.max(0.0d, Math.min(100.0d, value.doubleValue()));
    }

    /** Outcome labels shared by every scoring/display path. */
    private static final String OUTCOME_CORRECT = "CORRECT";
    private static final String OUTCOME_WRONG = "WRONG";
    private static final String OUTCOME_UNANSWERED = "UNANSWERED";
    private static final String OUTCOME_UNGRADED = "UNGRADED";

    /**
     * The marks one question contributed, priced by its own section's rules.
     *
     * <p>{@code inDenominator} reproduces the historical overall denominator rule
     * exactly (an unanswered non-Linux question still carries its marks; a Linux
     * answer that was never auto-evaluated is excluded because it awaits manual
     * review), so the per-section maxima sum to the overall maximum instead of
     * drifting away from it.
     */
    private QuestionMark gradeQuestion(Assessment assessment, AssessmentQuestion question, AssessmentSubmission sub) {
        double marks = this.marksOf(question);
        if (sub == null) {
            // No submission row: an unanswered question. Non-Linux questions still
            // count towards the maximum (a student can still obtain those marks).
            boolean linux = QuestionFormatResolver.LINUX.equals(QuestionFormatResolver.fromQuestion(question));
            return new QuestionMark(OUTCOME_UNANSWERED, 0.0d, 0.0d, 0.0d, marks, !linux);
        }
        if ("script".equalsIgnoreCase(sub.getLanguage()) && sub.getStatus() == AssessmentSubmission.SubmissionStatus.PENDING) {
            // Linux answer that was never auto-evaluated (no check command /
            // container unavailable) — needs manual review, so it is excluded
            // from the denominator rather than scored as a wrong answer.
            return new QuestionMark(OUTCOME_UNGRADED, 0.0d, 0.0d, 0.0d, marks, false);
        }
        String format = QuestionFormatResolver.fromQuestion(question);
        if (QuestionFormatResolver.MCQ.equals(format) || "mcq".equalsIgnoreCase(sub.getLanguage())) {
            String studentAnswer = sub.getSourceCode() != null ? sub.getSourceCode().trim() : "";
            boolean correct = this.isMcqAnswerCorrect(question, studentAnswer);
            if (correct) {
                return new QuestionMark(OUTCOME_CORRECT, marks, 0.0d, marks, marks, true);
            }
            // Wrong MCQ: deduct this section's own negative-marking percentage of
            // the question's marks. The assessment-level value is only a fallback
            // for a section that has not configured its own.
            double deduction = this.negativeMarkingPercentFor(assessment, question) / 100.0d * marks;
            return new QuestionMark(OUTCOME_WRONG, 0.0d, deduction, -deduction, marks, true);
        }
        // Coding / graded script: the stored score is already a test-case percentage, so a
        // negative value can only come from a negative score — the existing historical rule
        // (there is no coding/Linux negative marking). An answer that was submitted but
        // earned nothing is a WRONG answer, not an unanswered one: the student attempted it,
        // so it must be counted in the answered tally while still contributing 0 marks.
        double net = this.rawMarksFor(question, sub.getScore());
        if (net < 0.0d) {
            return new QuestionMark(OUTCOME_WRONG, 0.0d, -net, net, marks, true);
        }
        return new QuestionMark(net > 0.0d ? OUTCOME_CORRECT : OUTCOME_WRONG,
                net, 0.0d, net, marks, true);
    }

    /** Immutable per-question grading outcome. {@code negativeMarks} is a positive deduction. */
    private static final class QuestionMark {
        final String outcome;
        final double positiveMarks;
        final double negativeMarks;
        final double netMarks;
        final double maxMarks;
        final boolean inDenominator;

        QuestionMark(String outcome, double positiveMarks, double negativeMarks, double netMarks, double maxMarks, boolean inDenominator) {
            this.outcome = outcome;
            this.positiveMarks = positiveMarks;
            this.negativeMarks = negativeMarks;
            this.netMarks = netMarks;
            this.maxMarks = maxMarks;
            this.inDenominator = inDenominator;
        }
    }

    private AssessmentResultResponse.ExecutionSummary buildExecutionSummary(Assessment assessment, List<AssessmentResultResponse.QuestionSubmissionDetail> details, Integer bookmarkedCount, AssessmentAttempt attempt) {
        if (details == null) {
            return null;
        }
        // Read-only: the attempt already owns its frozen question set, and a read path
        // must never freeze one. attempt == null only for legacy results with no attempt
        // row, where the historical user-seeded draw is used.
        List<AssessmentQuestion> assignedQuestions = this.readOnlyAssignedQuestions(assessment, attempt);
        if (assignedQuestions == null) {
            assignedQuestions = List.of();
        }
        int totalQuestions = assignedQuestions.size();
        // Build a lookup from submission details for quick access
        LinkedHashMap<Long, AssessmentResultResponse.QuestionSubmissionDetail> detailMap = new LinkedHashMap<Long, AssessmentResultResponse.QuestionSubmissionDetail>();
        for (AssessmentResultResponse.QuestionSubmissionDetail d : details) {
            detailMap.put(d.getQuestionId(), d);
        }
        int fullyPassed = 0;
        int partiallyPassed = 0;
        int failed = 0;
        int totalTestCases = 0;
        int passedTestCases = 0;
        for (AssessmentResultResponse.QuestionSubmissionDetail d : details) {
            totalTestCases += d.getTotalTestCases() != null ? d.getTotalTestCases() : 0;
            passedTestCases += d.getTotalPassed() != null ? d.getTotalPassed() : 0;
            if ("PASSED".equals(d.getStatus())) {
                ++fullyPassed;
                continue;
            }
            if ("PARTIAL".equals(d.getStatus())) {
                ++partiallyPassed;
                continue;
            }
            ++failed;
        }
        double accuracy = totalTestCases > 0 ? (double)passedTestCases / (double)totalTestCases * 100.0 : 0.0;
        // ── Result breakdown (raw-marks model) ──────────────────
        // Mirrors scoreLatestSubmissions exactly so finalScore always equals the
        // stored totalScore: a per-question score of 100.0 (PASSED) contributes +marks,
        // a negative score (wrong MCQ) contributes a deduction of |score|% of marks,
        // and a partial coding score contributes that % of marks. Applies uniformly to
        // SINGLE_ANSWER / MULTIPLE_ANSWER / FILL_BLANK MCQs and to coding.
        // ── Status counts (single source of truth) ──────────────────
        // Answered is derived from the submitted questions; Not Answered is always
        // computed as Total − Answered (never counted independently) so the two can
        // never disagree. Wrong = Answered − Correct keeps the count invariant exact.
        int attempted = 0;
        int correctCount = 0;
        double totalMarksSum = 0.0;
        double correctMarksSum = 0.0;
        double negativeMarksSum = 0.0;
        for (AssessmentQuestion q : assignedQuestions) {
            // The EFFECTIVE marks (section marksPerQuestion wins over the raw column) so
            // this summary's totals are the same numbers the section cards and the
            // persisted score were built from.
            double qMarks = this.marksOf(q);
            totalMarksSum += qMarks;
            AssessmentResultResponse.QuestionSubmissionDetail sub = detailMap.get(q.getQuestionId());
            if (sub == null || sub.getStatus() == null) {
                continue; // not attempted
            }
            String status = sub.getStatus();
            String lang = sub.getLanguage() != null ? sub.getLanguage().toLowerCase().trim() : "";
            if ("PENDING".equals(status) && "script".equals(lang)) {
                continue; // Linux script awaiting manual review — treated as not attempted for breakdown
            }
            // A question with ANY submission counts as attempted. An empty/"cleared"
            // answer is removed server-side (saveMcqAnswer deletes the row), so a
            // present detail means the student submitted a real answer.
            attempted++;
            double subScore = sub.getScore() != null ? sub.getScore().doubleValue() : 0.0;
            if (subScore > 0) {
                // PASSED (score 100.0 → +marks), or PARTIAL coding (score pc → pc% of marks)
                correctMarksSum += (subScore / 100.0) * qMarks;
                if (subScore >= 99.999) {
                    correctCount++; // fully correct answer
                }
            } else if (subScore < 0) {
                // Wrong MCQ: score is -negativeMarking → deduct negativeMarking% of marks
                negativeMarksSum += (-subScore / 100.0) * qMarks;
            }
        }
        // Clamped: "not attempted" is derived, and a detail whose question is no longer in
        // the live bank (deleted mid-attempt) must never make this count negative.
        int notAttempted = Math.max(0, totalQuestions - attempted);
        int wrongCount = attempted - correctCount;
        double finalScoreVal = correctMarksSum - negativeMarksSum;
        return AssessmentResultResponse.ExecutionSummary.builder()
                .totalQuestions(totalQuestions)
                .totalTestCases(totalTestCases)
                .passedTestCases(passedTestCases)
                .fullyPassed(fullyPassed)
                .partiallyPassed(partiallyPassed)
                .failed(failed)
                .accuracyPercent((double)Math.round(accuracy * 100.0) / 100.0)
                .answeredQuestions(attempted)
                .attempted(attempted)
                .notAttempted(notAttempted)
                .correct(correctCount)
                .wrong(wrongCount)
                .bookmarked(bookmarkedCount != null ? bookmarkedCount : 0)
                .totalMarks((double)Math.round(totalMarksSum * 100.0) / 100.0)
                .correctMarks((double)Math.round(correctMarksSum * 100.0) / 100.0)
                .negativeMarks((double)Math.round(negativeMarksSum * 100.0) / 100.0)
                .finalScore((double)Math.round(finalScoreVal * 100.0) / 100.0)
                .build();
    }

    public AssessmentResultResponse getResult(Long assessmentId, Integer userId) {
        AssessmentResult result = this.resolveResultForStudent(assessmentId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));
        Assessment assessment = result.getAssessment();
        if (assessment.getResultVisibility() == Assessment.ResultVisibility.MANUAL && !Boolean.TRUE.equals(result.getPublished())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Your result has not been published yet. Please check back later.");
        }
        Long resultAttemptId = result.getAttempt() != null ? result.getAttempt().getAttemptId() : null;
        List<AssessmentSubmission> submissions = this.submissionsForAttempt(assessmentId, userId, resultAttemptId);
        LinkedHashMap<Long, AssessmentSubmission> latest = new LinkedHashMap<Long, AssessmentSubmission>();
        for (AssessmentSubmission sub2 : submissions) {
            if (!this.submissionQuestionResolvable(sub2)) continue;
            latest.putIfAbsent(this.resolveQuestionId(sub2), sub2);
        }
        List<AssessmentResultResponse.QuestionSubmissionDetail> details = latest.values().stream().map(sub -> AssessmentResultResponse.QuestionSubmissionDetail.builder().questionId(this.resolveQuestionId(sub)).questionTitle(this.resolveQuestionTitle(sub)).difficulty(this.resolveDifficultyName(sub)).sourceCode(sub.getSourceCode()).language(sub.getLanguage()).totalTestCases(sub.getTotalTestCases()).totalPassed(sub.getTotalPassed()).score(sub.getScore()).status(sub.getStatus().name()).marks(this.resolveQuestionMarks(sub)).build()).toList();
        Long durationSeconds = null;
        ProctoringDetailsDto proctoring = this.proctoringServiceProvider.getObject().getStudentProctoringDetails(assessmentId, userId);
        if (proctoring != null) {
            durationSeconds = proctoring.getDurationSeconds();
        }
        AssessmentResultResponse response = this.buildResultResponse(result, assessment, details);
        response.setProctoring(proctoring);
        response.setDurationSeconds(durationSeconds);
        return response;
    }

    @Transactional(readOnly=true)
    @PreAuthorize(value="hasAnyAuthority('ASSESSMENT_REVIEW','COURSE_EDIT','COURSE_CREATE')")
    public AssessmentReportResponse getStudentReport(Long assessmentId, Integer studentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = (Assessment)this.assessmentRepository.findById(assessmentId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        User student = (User)this.userRepository.findById(studentId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));
        AssessmentResult result = this.resultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, studentId).orElse(null);
        Long resultAttemptId = result != null && result.getAttempt() != null ? result.getAttempt().getAttemptId() : null;
        List<AssessmentSubmission> submissions = this.submissionsForAttempt(assessmentId, studentId, resultAttemptId);
        LinkedHashMap<Long, AssessmentSubmission> latestSubmissions = new LinkedHashMap<Long, AssessmentSubmission>();
        for (AssessmentSubmission sub2 : submissions) {
            if (!this.submissionQuestionResolvable(sub2)) continue;
            latestSubmissions.putIfAbsent(this.resolveQuestionId(sub2), sub2);
        }
        // The questions are the ones THIS RESULT's attempt was graded on. Resolving the
        // latest attempt instead (as this used to) made a reattempt's report render the
        // newer draw and pair it with the older result's submissions.
        AssessmentAttempt reportAttempt = result != null ? result.getAttempt() : null;
        List<AssessmentQuestion> questions = this.readOnlyAssignedQuestions(assessment, reportAttempt);
        ArrayList<AssessmentReportResponse.ReportQuestionDetail> questionDetails = new ArrayList<AssessmentReportResponse.ReportQuestionDetail>();
        for (AssessmentQuestion question : questions) {
            AssessmentReportResponse.ReportQuestionDetail.ReportQuestionDetailBuilder detail = AssessmentReportResponse.ReportQuestionDetail.builder().questionId(question.getQuestionId()).questionTitle(question.getTitle()).difficulty(question.getDifficulty().name()).description(question.getDescription()).inputFormat(question.getInputFormat()).outputFormat(question.getOutputFormat()).constraints(question.getConstraints()).sampleInput(question.getSampleInput()).sampleOutput(question.getSampleOutput()).starterCode(question.getStarterCode());
            // Section identity (Assessment -> Section -> Question) rides on every report
            // detail so the reader can open each section's answers separately instead of one
            // flattened question list. Null only for legacy questions with no section FK,
            // which group as "unsectioned" rather than being dropped or misfiled.
            detail.sectionId(question.getSection() != null ? question.getSection().getSectionId() : null)
                    .sectionTitle(this.resolveQuestionSectionName(question))
                    .sectionDisplayOrder(question.getSection() != null ? question.getSection().getDisplayOrder() : null)
                    .marks(this.effectiveMarksOf(question))
                    .correctAnswer(question.getCorrectAnswer());
            List<AssessmentReportResponse.ExpectedTestCase> expectedTestCases = this.testCaseRepository.findByQuestion_QuestionIdOrderByTestCaseOrderAsc(question.getQuestionId()).stream().map(tc -> AssessmentReportResponse.ExpectedTestCase.builder().testCaseId(tc.getTestCaseId()).input(tc.getInput()).expectedOutput(tc.getExpectedOutput()).hidden(tc.getIsHidden()).testCaseOrder(tc.getTestCaseOrder()).build()).toList();
            detail.expectedTestCases(expectedTestCases);
            AssessmentSubmission sub3 = (AssessmentSubmission)latestSubmissions.get(question.getQuestionId());
            if (sub3 != null) {
                detail.submissionId(sub3.getSubmissionId()).sourceCode(sub3.getSourceCode()).language(sub3.getLanguage()).visibleTestsPassed(sub3.getVisibleTestsPassed()).hiddenTestsPassed(sub3.getHiddenTestsPassed()).totalTestCases(sub3.getTotalTestCases()).totalPassed(sub3.getTotalPassed()).score(sub3.getScore()).status(sub3.getStatus().name()).output(sub3.getOutput()).error(sub3.getError()).submittedAt(sub3.getSubmittedAt());
            }
            questionDetails.add(detail.build());
        }
        // Historical answers whose questions were deleted (detached submissions) are
        // not covered by the live-question loop above — render them from the snapshot
        // so the report still shows what the student actually submitted.
        for (AssessmentSubmission sub : latestSubmissions.values()) {
            if (sub.getQuestion() != null) continue; // already rendered from the live question loop
            Map<String, Object> snap = this.parseQuestionSnapshot(sub.getQuestionSnapshot());
            AssessmentReportResponse.ReportQuestionDetail.ReportQuestionDetailBuilder detail = AssessmentReportResponse.ReportQuestionDetail.builder()
                    .questionId(this.resolveQuestionId(sub))
                    .questionTitle(this.resolveQuestionTitle(sub))
                    .difficulty(this.resolveDifficultyName(sub));
            if (snap != null) {
                detail.description(snapStr(snap.get("description"))).inputFormat(snapStr(snap.get("inputFormat"))).outputFormat(snapStr(snap.get("outputFormat"))).constraints(snapStr(snap.get("constraints"))).sampleInput(snapStr(snap.get("sampleInput"))).sampleOutput(snapStr(snap.get("sampleOutput"))).starterCode(snapStr(snap.get("starterCode")));
            }
            detail.expectedTestCases(List.of())
                    .submissionId(sub.getSubmissionId())
                    .sourceCode(sub.getSourceCode())
                    .language(sub.getLanguage())
                    .visibleTestsPassed(sub.getVisibleTestsPassed())
                    .hiddenTestsPassed(sub.getHiddenTestsPassed())
                    .totalTestCases(sub.getTotalTestCases())
                    .totalPassed(sub.getTotalPassed())
                    .score(sub.getScore())
                    .status(sub.getStatus().name())
                    .output(sub.getOutput())
                    .error(sub.getError())
                    .submittedAt(sub.getSubmittedAt());
            questionDetails.add(detail.build());
        }
        ProctoringDetailsDto proctoring = this.proctoringServiceProvider.getObject().getStudentProctoringDetails(assessmentId, studentId);
        // Per-student timeline: the assessment start/end are the window of the ATTEMPT this
        // result belongs to. The attempt is the immutable record, so the timeline stays
        // correct after the booking-slot retention sweep (V065) or a delete cascade removes
        // the student_bookings row; the live booking is only consulted for legacy attempts
        // that predate the V066 snapshot.
        AssessmentAttempt resultAttempt = result != null ? result.getAttempt() : null;
        LocalDateTime[] slotWindow = this.resolveAttemptSlotWindow(assessment,
                this.resolveReportTimelineAttempt(assessmentId, studentId, resultAttempt));
        LocalDateTime slotStartAt = slotWindow[0];
        LocalDateTime slotEndAt = slotWindow[1];
        LocalDateTime submittedAt = result != null ? result.getCompletedAt() : null;
        AssessmentResultResponse resultResponse = null;
        if (result != null) {
            List<AssessmentResultResponse.QuestionSubmissionDetail> detailList = latestSubmissions.values().stream().map(sub -> AssessmentResultResponse.QuestionSubmissionDetail.builder().questionId(this.resolveQuestionId(sub)).questionTitle(this.resolveQuestionTitle(sub)).difficulty(this.resolveDifficultyName(sub)).sourceCode(sub.getSourceCode()).language(sub.getLanguage()).totalTestCases(sub.getTotalTestCases()).totalPassed(sub.getTotalPassed()).score(sub.getScore()).status(sub.getStatus().name()).marks(this.resolveQuestionMarks(sub)).build()).toList();
            resultResponse = this.buildResultResponse(result, assessment, detailList);
            resultResponse.setDurationSeconds(proctoring != null ? proctoring.getDurationSeconds() : null);
        }
        return AssessmentReportResponse.builder().assessmentId(assessment.getAssessmentId()).assessmentTitle(assessment.getTitle()).assessmentDescription(assessment.getDescription()).courseTitle(assessment.getCourse() != null ? assessment.getCourse().getTitle() : null).assessmentStatus(assessment.getStatus().name()).scheduledAt(assessment.getScheduledAt()).slotStartAt(slotStartAt).slotEndAt(slotEndAt).submittedAt(submittedAt).durationMinutes(assessment.getDurationMinutes()).venue(assessment.getVenue()).passMarks(assessment.getPassMarks()).attemptLimit(assessment.getAttemptLimit()).resultVisibility(assessment.getResultVisibility().name()).studentId(student.getUserId()).studentName(student.getFullName()).studentEmail(student.getEmail()).rollNumber(student.getRollNumber()).department(student.getDepartment()).program(student.getProgram()).year(student.getYear()).semester(student.getSemester()).avatarUrl(student.getAvatarUrl()).result(resultResponse).proctoring(proctoring).questions(questionDetails).build();
    }

    /**
     * Resolves the exam window {@code [start, end]} that a given attempt was given,
     * preferring the immutable snapshot stored on the attempt row (V066
     * {@code slot_start_at} + {@code deadline_at}).
     *
     * <p>The attempt — not the booking — is the source of truth because
     * {@code student_bookings} is transient: the retention sweep (V065) deletes
     * expired slots together with their bookings, and assessment/course deletion
     * cascades remove the rest. Reading the booking first (as this path used to)
     * made a historical report silently report whichever booking happened to
     * still exist — the newest one, possibly belonging to a different attempt, or
     * none at all once cleanup ran.</p>
     *
     * <p>Fallback chain: attempt snapshot → the booking whose {@code booked_at} is
     * closest to the attempt's (legacy pre-V066 attempts) → the slot end minus the
     * assessment duration → the assessment's own {@code scheduled_at}.</p>
     *
     * @return {@code [start, end]}; either element may be null when nothing is known
     */
    // Package-private (not private) so the attempt-window resolution is directly
    // unit-testable — it is a pure function and the core of the report-timeline fix.
    /**
     * The attempt a report's timeline should be anchored to: the graded attempt when a
     * result exists, else the student's latest attempt. Without the fallback a student
     * who never finished has no attempt anchor at all, and the timeline silently degrades
     * to assessment.scheduledAt — a window they never sat.
     */
    AssessmentAttempt resolveReportTimelineAttempt(Long assessmentId, Integer studentId, AssessmentAttempt resultAttempt) {
        if (resultAttempt != null) {
            return resultAttempt;
        }
        return (AssessmentAttempt)this.attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, studentId)
                .orElse(null);
    }

    LocalDateTime[] resolveAttemptSlotWindow(Assessment assessment, AssessmentAttempt attempt) {
        int duration = assessment.getDurationMinutes() != null ? assessment.getDurationMinutes() : 60;
        if (attempt != null) {
            LocalDateTime start = attempt.getSlotStartAt();
            LocalDateTime end = attempt.getDeadlineAt();
            if (start == null) {
                StudentBooking booking = this.findBookingForAttempt(attempt, assessment.getAssessmentId());
                if (booking != null && booking.getSlot() != null) {
                    start = booking.getSlot().getStartDateTime();
                    if (end == null) {
                        end = booking.getSlot().getEndDateTime();
                    }
                } else if (end != null) {
                    start = end.minusMinutes(duration);
                }
            }
            if (start != null || end != null) {
                return new LocalDateTime[]{start, end};
            }
        }
        if (assessment.getScheduledAt() != null) {
            return new LocalDateTime[]{assessment.getScheduledAt(), assessment.getScheduledAt().plusMinutes(duration)};
        }
        return new LocalDateTime[]{null, null};
    }

    /**
     * The booking that produced a given attempt: the one whose {@code booked_at} is
     * closest to the attempt's own {@code booked_at} (ties resolve to the most recent
     * booking). Legacy attempts only — attempts created since V066 carry their own
     * window snapshot and never reach this.
     */
    private StudentBooking findBookingForAttempt(AssessmentAttempt attempt, Long assessmentId) {
        if (attempt.getStudent() == null || attempt.getStudent().getUserId() == null) {
            return null;
        }
        List<StudentBooking> bookings = this.studentBookingRepository
                .findByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(
                        attempt.getStudent().getUserId(), assessmentId);
        if (bookings.isEmpty()) {
            return null;
        }
        LocalDateTime anchor = attempt.getBookedAt();
        if (anchor == null) {
            return bookings.get(0);
        }
        StudentBooking best = null;
        long bestGap = Long.MAX_VALUE;
        for (StudentBooking booking : bookings) {
            if (booking.getBookedAt() == null || booking.getSlot() == null) {
                continue;
            }
            long gap = Math.abs(Duration.between(anchor, booking.getBookedAt()).getSeconds());
            if (gap < bestGap) {
                bestGap = gap;
                best = booking;
            }
        }
        return best;
    }

    /**
     * Lightweight, student-safe result status used by the completion page
     * ({@code GET /assessments/{id}/result-status}).
     *
     * <p>Unlike {@link #getResult} this never 403s: while a Manual Correction result
     * is PENDING it returns 200 with {@code finalStatus=PENDING, published=false}.
     * It only exposes top-level status/marks (no answers, source code, or proctoring
     * details). Returns {@code hasResult=false} when the student has never finished.
     */
    @Transactional(readOnly = true)
    public StudentResultStatusResponse getStudentResultStatus(Long assessmentId, Integer userId) {
        AssessmentResult result = this.resultRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId)
                .orElse(null);
        if (result == null) {
            // No result — but say WHY. A terminated or invalidated attempt has no
            // result by design, and the generic "you may not have completed this
            // assessment yet" was actively misleading: the student HAD sat it.
            AssessmentAttempt latestAttempt = this.attemptRepository
                    .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId)
                    .orElse(null);
            return StudentResultStatusResponse.builder()
                    .hasResult(false)
                    .assessmentId(assessmentId)
                    .attemptStatus(latestAttempt == null || latestAttempt.getStatus() == null
                            ? null : latestAttempt.getStatus().name())
                    .build();
        }
        Assessment assessment = result.getAssessment();
        CourseLevel level = assessment.getLevel();
        // ONE scoring pass for this endpoint. The section aggregates produced here feed the
        // section cards AND the category table, exactly as they do in getResult, so the
        // percentage, the section cards and the category statuses cannot disagree.
        List<AssessmentResultResponse.QuestionSubmissionDetail> resultDetails = result.getAttempt() != null
                ? this.buildQuestionDetails(assessmentId, userId, result.getAttempt().getAttemptId())
                : List.of();
        List<SectionScore> sectionScores = this.resolveSectionScores(assessment, resultDetails, result.getAttempt());
        List<AssessmentResultResponse.SectionResult> sectionResults =
                this.toSectionResults(assessment, sectionScores, resultDetails);
        CategoryAggregate categoryAggregate = this.scoreCategories(assessment, sectionScores);
        GradingSnapshot snapshot = this.readGradingSnapshot(result);

        Double percentage = result.getPercentage();
        boolean passed;
        String derivedStatus;
        List<CategoryResult> categoryResults;
        boolean categoryGatingEnabled;
        if (snapshot != null) {
            // FROZEN grading. Thresholds and statuses are the ones in force at finish time,
            // so a later configuration edit cannot rewrite this student's verdict.
            if (snapshot.getPercentage() != null) percentage = snapshot.getPercentage();
            categoryGatingEnabled = Boolean.TRUE.equals(snapshot.getCategoryGatingEnabled());
            passed = Boolean.TRUE.equals(snapshot.getPassed());
            derivedStatus = snapshot.getOverallStatus();
            categoryResults = snapshot.getCategories() != null ? snapshot.getCategories() : List.of();
        } else {
            // Live derivation for a result graded before snapshots existed. The persisted
            // percentage stays authoritative: re-deriving it from section maxima computed
            // against today's configuration is exactly the historical-integrity problem
            // snapshots exist to prevent, and it would make this payload disagree with the
            // result row the student was actually given. The section cards below remain a
            // best-effort live breakdown of that stored figure.
            categoryGatingEnabled = categoryAggregate.gatingEnabled;
            passed = categoryGatingEnabled
                    ? categoryAggregate.passed
                    : percentage != null && percentage >= (double) resolvePassPercentage(assessment);
            if (!categoryGatingEnabled && sectionResults != null && !sectionResults.isEmpty()) {
                boolean anySectionFailed = sectionResults.stream()
                        .anyMatch(sr -> Boolean.FALSE.equals(sr.getPassed()));
                if (anySectionFailed) {
                    passed = false;
                }
            }
            derivedStatus = categoryGatingEnabled
                    ? categoryAggregate.status
                    : (passed ? CATEGORY_STATUS_PASSED : CATEGORY_STATUS_FAILED);
            categoryResults = categoryAggregate.categories;
        }
        CodeReviewCriteriaResult crResult = this.evaluateCodeReviewCriteria(assessment, result, userId);

        // PUBLICATION GATE (mirrors getResult): a MANUAL-visibility result that the
        // instructor has not published yet must not expose grades — percentage,
        // pass verdict, section marks, per-question scores and review criteria are
        // redacted here exactly as getResult 403s. The 200 + hasResult contract is
        // preserved (the completion page renders "Result Awaited" from these fields).
        boolean visibilityManual = assessment.getResultVisibility() != null
                && assessment.getResultVisibility().name().equals("MANUAL");
        boolean unpublishedManual = visibilityManual && !Boolean.TRUE.equals(result.getPublished());

        List<StudentResultStatusResponse.AttendedQuestionDTO> attendedQuestions = new ArrayList<>();
        try {
            Long resultAttemptId = result.getAttempt() != null ? result.getAttempt().getAttemptId() : null;
            List<AssessmentSubmission> allSubs = this.submissionsForAttempt(assessmentId, userId, resultAttemptId);
            if (allSubs == null || allSubs.isEmpty()) {
                allSubs = this.submissionRepository
                        .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(assessmentId, userId);
            }
            List<AssessmentQuestion> assignedQuestions = this.readOnlyAssignedQuestions(assessment, result.getAttempt());
            if (assignedQuestions == null || assignedQuestions.isEmpty()) {
                assignedQuestions = assessment.getQuestions();
            }
            if (assignedQuestions == null) {
                assignedQuestions = Collections.emptyList();
            }

            Map<Long, AssessmentSubmission> latestPerQ = new LinkedHashMap<>();
            for (AssessmentSubmission sub : allSubs) {
                if (sub == null) continue;
                Long qId = sub.getQuestion() != null ? sub.getQuestion().getQuestionId() : sub.getSubmissionId();
                if (qId != null && !latestPerQ.containsKey(qId)) {
                    latestPerQ.put(qId, sub);
                }
            }

            Set<Long> processedQIds = new HashSet<>();
            int idx = 1;
            for (AssessmentQuestion q : assignedQuestions) {
                if (q == null || q.getQuestionId() == null) continue;
                Long qId = q.getQuestionId();
                processedQIds.add(qId);
                AssessmentSubmission sub = latestPerQ.get(qId);
                attendedQuestions.add(StudentResultStatusResponse.AttendedQuestionDTO.builder()
                        .questionId(qId)
                        .questionNumber(idx++)
                        .questionTitle(q.getTitle() != null ? q.getTitle() : "Question #" + idx)
                        .language(sub != null && sub.getLanguage() != null ? sub.getLanguage() : "java")
                        .sourceCode(sub != null && sub.getSourceCode() != null ? sub.getSourceCode() : "// No code submitted for this question")
                        .totalPassed(sub != null && sub.getTotalPassed() != null ? sub.getTotalPassed() : 0)
                        .totalTestCases(sub != null && sub.getTotalTestCases() != null ? sub.getTotalTestCases() : 0)
                        .score(sub != null && sub.getScore() != null ? sub.getScore() : 0.0)
                        .build());
            }

            for (Map.Entry<Long, AssessmentSubmission> entry : latestPerQ.entrySet()) {
                Long qId = entry.getKey();
                if (!processedQIds.contains(qId)) {
                    AssessmentSubmission sub = entry.getValue();
                    attendedQuestions.add(StudentResultStatusResponse.AttendedQuestionDTO.builder()
                            .questionId(qId)
                            .questionNumber(idx++)
                            .questionTitle(sub.getQuestion() != null ? sub.getQuestion().getTitle() : "Problem #" + qId)
                            .language(sub.getLanguage() != null ? sub.getLanguage() : "java")
                            .sourceCode(sub.getSourceCode() != null ? sub.getSourceCode() : "// No code recorded")
                            .totalPassed(sub.getTotalPassed() != null ? sub.getTotalPassed() : 0)
                            .totalTestCases(sub.getTotalTestCases() != null ? sub.getTotalTestCases() : 0)
                            .score(sub.getScore() != null ? sub.getScore() : 0.0)
                            .build());
                }
            }
            attendedQuestions.sort(Comparator.comparing((StudentResultStatusResponse.AttendedQuestionDTO q) -> q.getQuestionNumber(), Comparator.nullsLast(Comparator.naturalOrder())));
        } catch (Exception ignored) {}

        // Retention disclosure for the student's own session: present only when the
        // sweep has actually removed that session's evidence (stripped payloads or a
        // purged session), never merely because a cleanup run completed. Best-effort -
        // a proctoring lookup failure must not turn this always-200 status into a 500.
        String evidenceNotice = null;
        try {
            ProctoringDetailsDto proctoring = this.proctoringServiceProvider.getObject()
                    .getStudentProctoringDetails(assessmentId, userId);
            evidenceNotice = proctoring != null ? proctoring.getEvidenceNotice() : null;
        } catch (RuntimeException ex) {
            log.warn("Could not resolve the evidence notice for assessment {} student {}: {}",
                    assessmentId, userId, ex.getMessage());
        }

        return StudentResultStatusResponse.builder()
                .hasResult(true)
                .assessmentId(assessment.getAssessmentId())
                .assessmentTitle(assessment.getTitle())
                .courseId(assessment.getCourse() != null ? assessment.getCourse().getCourseId() : null)
                .levelId(level != null ? level.getLevelId() : null)
                .levelNumber(level != null ? level.getLevelNumber() : null)
                .resultVisibility(assessment.getResultVisibility() != null ? assessment.getResultVisibility().name() : "IMMEDIATE")
                .finalStatus(result.getFinalStatus() != null ? result.getFinalStatus().name() : "PENDING")
                .verdictReason(unpublishedManual ? null : result.getVerdictReason())
                .published(Boolean.TRUE.equals(result.getPublished()))
                .percentage(unpublishedManual ? null : percentage)
                .totalScore(unpublishedManual ? null : result.getTotalScore())
                .maxScore(unpublishedManual ? null : result.getMaxScore())
                .passed(!unpublishedManual && passed)
                .passMarks(assessment.getPassMarks())
                .codeReviewEligible(!unpublishedManual && crResult.isCriteriaMet())
                .codeReviewCriteriaEnabled(crResult.isCriteriaEnabled())
                .codeReviewCriteriaMet(!unpublishedManual && crResult.isCriteriaMet())
                .codeReviewCriteriaFeedback(unpublishedManual ? null : crResult.getFeedback())
                .codeReviewRules(assessment.getCodeReviewCriteriaRules())
                .codeReviewMinPercentage(assessment.getCodeReviewMinPercentage())
                .codeReviewMaxPercentage(assessment.getCodeReviewMaxPercentage())
                .codeReviewRequireAllTests(assessment.getCodeReviewRequireAllTests())
                .codeReviewRequireCleanCode(assessment.getCodeReviewRequireCleanCode())
                .resultId(result.getResultId())
                .reviewStatus(result.getReviewStatus() != null ? result.getReviewStatus().name() : "PENDING")
                .studentComment(result.getStudentComment())
                .instructorFeedback(unpublishedManual ? null : result.getInstructorFeedback())
                .attemptNumber(result.getAttemptNumber())
                .attemptLimit(assessment.getAttemptLimit())
                .attemptStatus(result.getAttempt() != null && result.getAttempt().getStatus() != null
                        ? result.getAttempt().getStatus().name() : null)
                .completedAt(result.getCompletedAt())
                .evidenceNotice(evidenceNotice)
                .sectionResults(unpublishedManual ? List.of() : sectionResults)
                .categoryResults(unpublishedManual ? List.of() : categoryResults)
                .derivedStatus(unpublishedManual ? null : derivedStatus)
                .categoryGatingEnabled(Boolean.valueOf(categoryGatingEnabled))
                .attendedQuestions(unpublishedManual ? List.of() : attendedQuestions)
                .build();
    }

    public static class CodeReviewCriteriaResult {
        private final boolean criteriaEnabled;
        private final boolean criteriaMet;
        private final String feedback;

        public CodeReviewCriteriaResult(boolean criteriaEnabled, boolean criteriaMet, String feedback) {
            this.criteriaEnabled = criteriaEnabled;
            this.criteriaMet = criteriaMet;
            this.feedback = feedback;
        }

        public boolean isCriteriaEnabled() { return criteriaEnabled; }
        public boolean isCriteriaMet() { return criteriaMet; }
        public String getFeedback() { return feedback; }
    }

    public CodeReviewCriteriaResult evaluateCodeReviewCriteria(Assessment assessment, AssessmentResult result, Integer userId) {
        if (assessment == null || result == null) {
            return new CodeReviewCriteriaResult(false, false, "No assessment result found.");
        }
        boolean enabled = Boolean.TRUE.equals(assessment.getCodeReviewCriteriaEnabled());
        if (!enabled) {
            return new CodeReviewCriteriaResult(false, false, "Code review criteria are not configured for this assessment.");
        }

        double studentScorePct = result.getPercentage() != null ? result.getPercentage() : 0.0;
        double minScore = assessment.getCodeReviewMinPercentage() != null
                ? assessment.getCodeReviewMinPercentage()
                : (double) resolvePassPercentage(assessment);
        double maxScore = assessment.getCodeReviewMaxPercentage() != null
                ? assessment.getCodeReviewMaxPercentage()
                : 100.0;

        boolean minSatisfied = studentScorePct >= minScore;
        boolean maxSatisfied = studentScorePct <= maxScore;
        boolean criteriaMet = minSatisfied && maxSatisfied;

        String feedback;
        if (criteriaMet) {
            feedback = "Submitted score (" + Math.round(studentScorePct) + "%) satisfies the required criteria range ("
                    + (int) minScore + "% - " + (int) maxScore + "%).";
        } else {
            List<String> unfulfilled = new ArrayList<>();
            if (!minSatisfied) {
                unfulfilled.add("Score (" + Math.round(studentScorePct) + "%) is below minimum required " + (int) minScore + "%");
            }
            if (!maxSatisfied) {
                unfulfilled.add("Score (" + Math.round(studentScorePct) + "%) exceeds maximum allowed " + (int) maxScore + "%");
            }
            feedback = "Submitted score does not satisfy review criteria (" + String.join("; ", unfulfilled) + ").";
        }

        return new CodeReviewCriteriaResult(true, criteriaMet, feedback);
    }

    /**
     * Applies an audited manual score correction to an existing result so that the
     * immutable {@link GradingSnapshot} (snapshot-first readers on both student and
     * instructor views) stays synchronized with {@code assessment_results.total_score}
     * and {@code percentage}. For non-category-gated papers, also refreshes pass/fail
     * and level progression when not finalized as BLOCKED or PENDING.
     */
    @Transactional
    public void applyManualScoreCorrection(AssessmentResult result, double newScore, double newPercentage,
                                           Integer actorId, String reason) {
        if (result == null) {
            return;
        }
        Assessment assessment = result.getAssessment();
        GradingSnapshot snapshot = this.readGradingSnapshot(result);
        boolean categoryGatingEnabled = snapshot != null && Boolean.TRUE.equals(snapshot.getCategoryGatingEnabled());

        if (assessment != null) {
            result.setCodeReviewEligible(this.isCodeReviewEligible(assessment, newPercentage));
        }

        if (!categoryGatingEnabled && assessment != null) {
            int passPercent = (snapshot != null && snapshot.getPassPercentage() != null)
                    ? snapshot.getPassPercentage()
                    : resolvePassPercentage(assessment);
            boolean updatedPassed = newPercentage >= (double) passPercent;
            if (result.getFinalStatus() == AssessmentResult.FinalStatus.CLEARED
                    || result.getFinalStatus() == AssessmentResult.FinalStatus.NOT_CLEARED) {
                AssessmentResult.FinalStatus nextFinal = updatedPassed
                        ? AssessmentResult.FinalStatus.CLEARED
                        : AssessmentResult.FinalStatus.NOT_CLEARED;
                result.setFinalStatus(nextFinal);
                CourseLevel level = assessment.getLevel();
                if (level != null && result.getStudent() != null) {
                    Integer studentId = result.getStudent().getUserId();
                    Long levelId = level.getLevelId();
                    try {
                        this.levelProgressionServiceProvider.getObject()
                                .evaluateLevelAssessment(studentId, levelId, updatedPassed);
                        if (updatedPassed) {
                            this.studentProgressionServiceProvider.getObject().markCleared(
                                    studentId, levelId, StudentLevelStatusHistory.ChangeSource.INSTRUCTOR,
                                    actorId, reason);
                        } else {
                            this.studentProgressionServiceProvider.getObject().markNotCleared(
                                    studentId, levelId, StudentLevelStatusHistory.ChangeSource.INSTRUCTOR,
                                    actorId, reason);
                        }
                    } catch (Exception ex) {
                        log.warn("Score correction synced result {} but level progression failed for level {} student {}: {}",
                                result.getResultId(), levelId, studentId, ex.toString());
                    }
                }
            }
            if (snapshot != null) {
                snapshot.setPassed(Boolean.valueOf(updatedPassed));
                snapshot.setOverallStatus(updatedPassed ? CATEGORY_STATUS_PASSED : CATEGORY_STATUS_FAILED);
            }
        }

        if (snapshot != null && this.objectMapper != null) {
            snapshot.setTotalObtained(Double.valueOf(newScore));
            snapshot.setPercentage(Double.valueOf(newPercentage));
            try {
                result.setGradingSnapshotJson(this.objectMapper.writeValueAsString(snapshot));
            } catch (Exception ex) {
                log.warn("Could not re-serialize updated grading snapshot for result {}: {}",
                        result.getResultId(), ex.toString());
            }
        }
    }

    /**
     * One-shot instructor verdict for the Manual Correction workflow
     * ({@code POST /assessments/{id}/results/{resultId}/verdict}).
     *
     * <p>Owner-gated, MANUAL-only, and immutable: a PENDING result flips to
     * CLEARED / NOT_CLEARED / BLOCKED exactly once (a second attempt → 409). The
     * verdict always writes {@code finalStatus} + {@code published=true} on the
     * result, then drives the canonical level progression:
     * <ul>
     *   <li>CLEARED → {@code evaluateLevelAssessment(true)} then markCleared</li>
     *   <li>NOT_CLEARED → {@code evaluateLevelAssessment(false)} (FAILED → the
     *       existing reattempt policy re-opens the booking gate) then markNotCleared</li>
     *   <li>BLOCKED → markBlocked (level permanently gated)</li>
     * </ul>
     * All status transitions are audited as ChangeSource.INSTRUCTOR (including the
     * no-op NOT_CLEARED case, so the decision is always visible in the history).
     * Progression failures are best-effort (logged, non-fatal) so the authoritative
     * result decision always persists.
     */
    @Transactional
    public AssessmentResult submitResultVerdict(Long assessmentId, Long resultId, String decision, String reason, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = this.assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        if (assessment.getResultVisibility() != Assessment.ResultVisibility.MANUAL) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Manual Correction is not enabled for this assessment. Its result is graded automatically.");
        }
        AssessmentResult result = this.resultRepository.findById(resultId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Result not found"));
        if (!result.getAssessment().getAssessmentId().equals(assessmentId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Result does not belong to this assessment");
        }
        if (result.getFinalStatus() != AssessmentResult.FinalStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This result has already been decided (" + result.getFinalStatus().name() + "). Verdicts are one-shot.");
        }
        AssessmentResult.FinalStatus finalStatus;
        try {
            finalStatus = AssessmentResult.FinalStatus.valueOf(decision);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid verdict. Expected CLEARED, NOT_CLEARED or BLOCKED.");
        }
        if (finalStatus == AssessmentResult.FinalStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid verdict. Expected CLEARED, NOT_CLEARED or BLOCKED.");
        }
        if (finalStatus == AssessmentResult.FinalStatus.BLOCKED) {
            // BLOCKED is Admin-only (admin student-management override); the manual
            // Correction verdict is binary — a learner either CLEARED the level or did
            // not. Blocking is a governance decision, not a grading outcome.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "BLOCKED is not a valid correction verdict. Use CLEARED or NOT_CLEARED (blocking is Admin-only).");
        }
        Integer instructorId = this.userRepository.findByEmail(instructorEmail)
                .map(u -> u.getUserId())
                .orElse(null);

        result.setFinalStatus(finalStatus);
        result.setPublished(true);
        result.setVerdictReason(reason);
        this.resultRepository.save(result);

        CourseLevel level = assessment.getLevel();
        if (level != null) {
            Integer studentId = result.getStudent().getUserId();
            Long levelId = level.getLevelId();
            try {
                switch (finalStatus) {
                    case CLEARED -> {
                        this.levelProgressionServiceProvider.getObject().evaluateLevelAssessment(studentId, levelId, true);
                        this.studentProgressionServiceProvider.getObject().markCleared(studentId, levelId,
                                StudentLevelStatusHistory.ChangeSource.INSTRUCTOR, instructorId, reason);
                    }
                    case NOT_CLEARED -> {
                        this.levelProgressionServiceProvider.getObject().evaluateLevelAssessment(studentId, levelId, false);
                        this.studentProgressionServiceProvider.getObject().markNotCleared(studentId, levelId,
                                StudentLevelStatusHistory.ChangeSource.INSTRUCTOR, instructorId, reason);
                    }
                    default -> { }
                }
            } catch (Exception ex) {
                // Best-effort: the authoritative result decision is already persisted;
                // a locked/blocked level must not roll back the verdict.
                log.warn("Verdict {} applied to result {} but level progression failed for level {} student {}: {}",
                        finalStatus, resultId, levelId, studentId, ex.toString());
            }
        } else {
            log.info("Verdict {} applied to result {} (assessment {} has no linked level)",
                    finalStatus, resultId, assessmentId);
        }
        // STU-A09: the verdict is the decision the student was waiting for. Best-effort
        // by contract — notifyUser swallows its own failure so a courtesy message can
        // never undo a one-shot verdict that has already been persisted.
        try {
            Integer recipient = result.getStudent() != null ? result.getStudent().getUserId() : null;
            String headline = switch (finalStatus) {
                case CLEARED -> "Assessment cleared";
                case NOT_CLEARED -> "Assessment not cleared";
                default -> "Assessment result decided";
            };
            String detail = finalStatus == AssessmentResult.FinalStatus.CLEARED
                    ? "Your result for " + assessment.getTitle() + " was reviewed and cleared."
                    : "Your result for " + assessment.getTitle() + " was reviewed and marked not cleared.";
            this.notificationService.notifyUser(recipient, "RESULT_VERDICT", headline, detail,
                    "/student/assessment/" + assessmentId + "/result");
        } catch (RuntimeException ex) {
            log.warn("Verdict notification could not be emitted for result {}: {}", resultId, ex.toString());
        }
        return result;
    }

    public boolean hasCompletedAttempt(Long assessmentId, Integer userId) {
        Assessment assessment = this.assessmentRepository.findById(assessmentId).orElse(null);
        if (assessment == null || assessment.getAttemptLimit() == null || assessment.getAttemptLimit() < 1) {
            return false;
        }
        // Finished attempts + unattended (no-show) bookings consume attempts. An
        // instructor ALLOW_REATTEMPT override marks the prior attempt
        // INVALIDATED/ABANDONED (history preserved, not counted) so the gate
        // reopens for the fresh attempt.
        long attemptsUsed = this.attemptsUsedForLimit(assessmentId, userId);
        return attemptsUsed >= (long)assessment.getAttemptLimit().intValue();
    }

    /**
     * The section-wise results listing behind "View Section-wise Result".
     *
     * <p>Builds each row through {@link #buildResultResponse} — the same builder the
     * student's own result and the student report use — so the section cards and the
     * overall figures here are the identical numbers, computed once, by the one scoring
     * implementation. Nothing is recalculated for the admin view and no setting is
     * duplicated: every figure traces back to the stored section configuration for the
     * attempt that produced the result.
     *
     * <p>Each row is scoped to its own result's attempt, so a reattempt's questions can
     * never appear against an earlier result.
     */
    @Transactional(readOnly = true)
    public List<com.miniprojects.learnandassessportal.dto.AssessmentResultListItem> getAssessmentResultSummaries(
            Long assessmentId, String callerEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, callerEmail);
        Assessment assessment = this.getAssessmentById(assessmentId);
        List<AssessmentResult> results = this.resultRepository
                .findByAssessment_AssessmentIdOrderByPercentageDesc(assessmentId);
        List<com.miniprojects.learnandassessportal.dto.AssessmentResultListItem> items = new ArrayList<>();
        for (AssessmentResult result : results) {
            AssessmentAttempt attempt = result.getAttempt();
            Long attemptId = attempt != null ? attempt.getAttemptId() : null;
            Integer studentId = attempt != null && attempt.getStudent() != null
                    ? attempt.getStudent().getUserId()
                    : (result.getStudent() != null ? result.getStudent().getUserId() : null);

            // The per-question details for THIS attempt only. A failure to resolve them
            // (a detached legacy result) degrades to an empty list rather than failing the
            // whole listing, and buildSectionResults then falls back to the persisted
            // detail scores, so historical rows still render.
            List<AssessmentResultResponse.QuestionSubmissionDetail> details = List.of();
            if (studentId != null) {
                try {
                    details = this.buildQuestionDetails(assessmentId, studentId, attemptId);
                } catch (Exception ex) {
                    details = List.of();
                }
            }
            AssessmentResultResponse built = this.buildResultResponse(result, assessment, details);
            List<AssessmentResultResponse.SectionResult> sectionResults =
                    built.getSectionResults() != null ? built.getSectionResults() : List.of();
            int sectionsPassed = 0;
            for (AssessmentResultResponse.SectionResult section : sectionResults) {
                if (Boolean.TRUE.equals(section.getPassed())) sectionsPassed++;
            }
            User student = result.getStudent();
            if (student == null && studentId != null) {
                student = this.userRepository.findById(studentId).orElse(null);
            }
            items.add(com.miniprojects.learnandassessportal.dto.AssessmentResultListItem.builder()
                    .resultId(result.getResultId())
                    .assessmentId(assessmentId)
                    .assessmentTitle(assessment.getTitle())
                    .studentId(studentId)
                    .studentName(student != null ? student.getFullName() : null)
                    .studentEmail(student != null ? student.getEmail() : null)
                    .rollNumber(student != null ? student.getRollNumber() : null)
                    .attemptId(attemptId)
                    .attemptNumber(built.getAttemptNumber())
                    .totalScore(built.getTotalScore())
                    .maxScore(built.getMaxScore())
                    .percentage(built.getPercentage())
                    .passed(built.getPassed())
                    .passMarks(built.getPassMarks())
                    .finalStatus(built.getFinalStatus())
                    .verdictReason(built.getVerdictReason())
                    .published(built.getPublished())
                    .reviewStatus(built.getReviewStatus())
                    .resultVisibility(built.getResultVisibility())
                    .attemptLimit(built.getAttemptLimit())
                    .completedAt(built.getCompletedAt() != null ? built.getCompletedAt().toString() : null)
                    .sectionResults(sectionResults)
                    .sectionCount(sectionResults.size())
                    .sectionsPassed(sectionsPassed)
                    .build());
        }
        return items;
    }

    /**
     * Read-only list of booked students for the instructor's Live Monitoring
     * "Slot Booked Students" view. One method serves every shape the view asks for:
     * <ul>
     *   <li>{@code assessmentId} only — that one assessment (the legacy narrow read);</li>
     *   <li>{@code courseId}/{@code levelId} only — every assessment the caller may see
     *       inside that subtree (the Live Monitoring view);</li>
     *   <li>neither — every assessment the caller may see.</li>
     * </ul>
     *
     * <p>Scope is decided server-side from the caller's identity through
     * {@link #getAllAssessmentsFor(String)} (an ADMIN sees every assessment, an
     * INSTRUCTOR only the ones they own) and always before the filters, which only ever
     * NARROW that scope — a crafted {@code courseId} therefore cannot surface another
     * instructor's bookings, and an admin's view is no longer empty. Course and level are
     * matched on the assessment's own foreign keys, never on a label typed in the
     * browser, and the course id is compared as the domain's {@code Integer} because
     * {@code Integer.equals(Long)} is always false — the silent mismatch that made a
     * valid course filter return an empty list.
     *
     * <p>Rows are de-duplicated per (assessment, student): a booking row and an
     * in-flight attempt for the same seat are one fact, while the same student booked on
     * two papers is two facts and both stay visible (a global "already seen" set is what
     * made records vanish from this view). A booking is listed while EITHER its slot is
     * still inside its window — {@link #isSlotStillWithinActiveWindow}, needed because
     * the hourly expiry sweep can lag by up to an hour — OR the slot ended inside the
     * configured notice window — {@link #isBookingWithinNoticeWindow}, the same
     * {@link BookingNoticeService} clock that drives the student's past-slot panel. An
     * unattended seat (booking EXPIRED, slot EXPIRED) or a completed one therefore stays
     * on the roster for exactly as long as the student still sees it, and disappears for
     * exactly as long as their Slot Booking option has re-opened. An in-flight attempt is
     * the fallback for a seat whose booking row the retention sweep already removed. Every
     * entry carries the assessment/course/level identity it is filed under.
     *
     * <p>Purely a read: attempts, results, attendance and proctoring history are never
     * written here, so this view cannot alter assessment history.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getBookedStudents(Long assessmentId, String instructorEmail,
                                                  Long courseId, Long levelId) {
        final Integer courseFilter = courseId == null ? null : courseId.intValue();
        User caller = this.authorizationPolicyService.requireUser(instructorEmail);

        if (assessmentId != null && caller.getRole() == User.Role.INSTRUCTOR) {
            boolean hasActiveAssignedSlot = this.bookingSlotRepository.findByAssessmentId(assessmentId).stream()
                    .filter(Objects::nonNull)
                    .anyMatch(s -> s.getInstructor() != null
                            && s.getInstructor().getUserId().equals(caller.getUserId())
                            && s.getEndDateTime() != null && s.getEndDateTime().isAfter(AssessmentSlotTimeUtil.nowDateTime())
                            && s.getStatus() != BookingSlot.SlotStatus.EXPIRED);
            if (!hasActiveAssignedSlot) {
                boolean isOwner = this.assessmentRepository.findById(assessmentId)
                        .map(a -> a.getInstructor() != null && a.getInstructor().getUserId().equals(caller.getUserId()))
                        .orElse(false);
                boolean anySlotHasInstructor = this.bookingSlotRepository.findByAssessmentId(assessmentId).stream()
                        .filter(Objects::nonNull)
                        .anyMatch(s -> s.getInstructor() != null);
                if (!isOwner || anySlotHasInstructor) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                            "Access denied: You are not assigned to monitor this assessment or the slot has expired.");
                }
            }
        }

        List<Assessment> scope;
        if (assessmentId != null) {
            this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
            scope = List.of(this.getAssessmentById(assessmentId));
        } else {
            scope = this.assessmentRepository.findMonitoringScope(
                    caller.getRole() == User.Role.ADMIN ? null : instructorEmail,
                    courseFilter,
                    levelId);
        }

        List<Assessment> assessments = new ArrayList<>(scope);

        List<Map<String, Object>> bookingEntries = new ArrayList<>();
        if (!assessments.isEmpty()) {
            final LocalDateTime istNow = AssessmentSlotTimeUtil.nowDateTime();
            final int noticeHours = this.bookingNoticeService.noticeHours();
            final LocalDateTime noticeCutoff = istNow.minusHours(noticeHours);
            Set<Long> assessmentIds = new HashSet<>();
            Map<Long, Assessment> byId = new LinkedHashMap<>();
            for (Assessment a : assessments) {
                assessmentIds.add(a.getAssessmentId());
                byId.put(a.getAssessmentId(), a);
            }

            // One query for the whole scope; the id list is already ownership-filtered.
            // It returns the still-active rows PLUS everything inside the notice window,
            // which is what makes an unattended (EXPIRED) seat visible here at all.
            List<StudentBooking> visibleBookings = this.studentBookingRepository
                    .findBookingsVisibleForAssessments(assessmentIds, ACTIVE_BOOKING_STATUSES, noticeCutoff);

            // Both lifecycle inputs are read once for the entire page instead of once per
            // row: every seat's latest proctoring session and the set of seats carrying an
            // explicit PRESENT. The roster is a read-only monitoring view, so a stale-free
            // single snapshot per refresh is exactly the semantics it wants.
            RosterLifecycle lifecycle = loadRosterLifecycle(assessmentIds, visibleBookings);

            Set<String> listedSeats = new HashSet<>();
            for (StudentBooking sb : visibleBookings) {
                Assessment a = sb.getAssessment() == null ? null
                        : byId.get(sb.getAssessment().getAssessmentId());
                Integer studentId = sb.getStudent() != null ? sb.getStudent().getUserId() : null;
                if (a == null || studentId == null) {
                    continue;
                }
                if (caller.getRole() == User.Role.INSTRUCTOR) {
                    if (sb.getSlot() == null || sb.getSlot().getInstructor() == null
                            || !sb.getSlot().getInstructor().getUserId().equals(caller.getUserId())) {
                        continue;
                    }
                    if (sb.getSlot().getEndDateTime() == null || !sb.getSlot().getEndDateTime().isAfter(istNow)
                            || sb.getSlot().getStatus() == BookingSlot.SlotStatus.EXPIRED) {
                        continue;
                    }
                }
                if (!isSlotStillWithinActiveWindow(sb, istNow)
                        && !isBookingWithinNoticeWindow(sb, istNow, noticeHours)) {
                    continue;
                }
                if (!listedSeats.add(a.getAssessmentId() + ":" + studentId)) {
                    continue;
                }
                bookingEntries.add(bookingEntryFor(a, sb, lifecycle));
            }

            for (AssessmentAttempt attempt : this.attemptRepository
                    .findLatestPerStudentForAssessments(assessmentIds)) {
                if (!IN_FLIGHT_BOOKED_ATTEMPT_STATUSES.contains(attempt.getStatus())) {
                    continue;
                }
                Assessment a = attempt.getAssessment() == null ? null
                        : byId.get(attempt.getAssessment().getAssessmentId());
                Integer studentId = attempt.getStudent() != null ? attempt.getStudent().getUserId() : null;
                if (a == null || studentId == null) {
                    continue;
                }
                if (caller.getRole() == User.Role.INSTRUCTOR) {
                    if (attempt.getBooking() == null || attempt.getBooking().getSlot() == null
                            || attempt.getBooking().getSlot().getInstructor() == null
                            || !attempt.getBooking().getSlot().getInstructor().getUserId().equals(caller.getUserId())) {
                        continue;
                    }
                    if (attempt.getBooking().getSlot().getEndDateTime() == null
                            || !attempt.getBooking().getSlot().getEndDateTime().isAfter(istNow)
                            || attempt.getBooking().getSlot().getStatus() == BookingSlot.SlotStatus.EXPIRED) {
                        continue;
                    }
                }
                if (!listedSeats.add(a.getAssessmentId() + ":" + studentId)) {
                    continue;
                }
                bookingEntries.add(attemptEntryFor(a, attempt, lifecycle));
            }
        }

        bookingEntries.sort(Comparator.comparing(e -> {
            Object bookedAt = e.get("bookedAt");
            return bookedAt instanceof LocalDateTime ? (LocalDateTime) bookedAt : LocalDateTime.MIN;
        }, Comparator.reverseOrder()));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("context", bookedStudentsContext(assessmentId, courseFilter, levelId, assessments));
        response.put("bookings", bookingEntries);
        return response;
    }

    /**
     * Header block of the booked-students payload. Descriptive only — the table reads
     * the per-row identity, never this — so it degrades to "All Assessments" rather than
     * inventing a course/level when nothing matched the filter.
     */
    private Map<String, Object> bookedStudentsContext(Long assessmentId, Integer courseFilter,
                                                      Long levelId, List<Assessment> assessments) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("assessmentId", assessmentId);
        context.put("assessmentCount", assessments.size());
        context.put("courseId", courseFilter);
        context.put("levelId", levelId);
        // The scoped assessment list, so the UI can offer an assessment to act on
        // (booking creation) even when no assessment filter is applied. Capped — this
        // block is descriptive, never the table's data source.
        List<Map<String, Object>> scoped = new ArrayList<>();
        for (Assessment a : assessments) {
            if (scoped.size() >= 200) {
                break;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("assessmentId", a.getAssessmentId());
            item.put("title", a.getTitle());
            scoped.add(item);
        }
        context.put("assessments", scoped);
        Assessment sample = assessments.isEmpty() ? null : assessments.get(0);
        if (assessments.size() == 1 && sample != null) {
            context.put("assessmentTitle", sample.getTitle());
            putCourseAndLevel(context, sample.getCourse(), sample.getLevel());
        } else {
            context.put("assessmentTitle", "All Assessments");
            context.put("courseTitle", courseFilter != null && sample != null
                    && sample.getCourse() != null ? sample.getCourse().getTitle() : null);
            context.put("levelNumber", levelId != null && sample != null
                    && sample.getLevel() != null ? sample.getLevel().getLevelNumber() : null);
            context.put("levelTitle", levelId != null && sample != null
                    && sample.getLevel() != null ? sample.getLevel().getTitle() : null);
        }
        return context;
    }

    /** Booking-row entry: identity + the seat's window, venue and lifecycle status. */
    private Map<String, Object> bookingEntryFor(Assessment assessment, StudentBooking booking,
                                                RosterLifecycle lifecycle) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("bookingId", booking.getBookingId());
        entry.put("source", "BOOKING");
        putStudent(entry, booking.getStudent());
        putAssessmentContext(entry, assessment);
        if (booking.getSlot() != null) {
            entry.put("slotStartDateTime", booking.getSlot().getStartDateTime());
            entry.put("slotEndDateTime", booking.getSlot().getEndDateTime());
            entry.put("slotDurationMinutes", booking.getSlot().getDurationMinutes());
        }
        entry.put("venueName", booking.getAllocatedVenueName());
        entry.put("status", booking.getStatus());
        entry.put("bookedAt", booking.getBookedAt());
        putSessionState(entry, assessment, booking, booking.getStudent(),
                booking.getSlot() != null ? booking.getSlot().getEndDateTime() : null, lifecycle);
        return entry;
    }

    /**
     * Attempt-only entry for a seat whose booking row is gone: the attempt still owns
     * its slot-window snapshot, so the exam window stays visible and historical.
     */
    private Map<String, Object> attemptEntryFor(Assessment assessment, AssessmentAttempt attempt,
                                                RosterLifecycle lifecycle) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("bookingId", null);
        entry.put("source", "ATTEMPT");
        entry.put("attemptId", attempt.getAttemptId());
        entry.put("attemptNumber", attempt.getAttemptNumber());
        entry.put("attemptStatus", attempt.getStatus() != null ? attempt.getStatus().name() : null);
        putStudent(entry, attempt.getStudent());
        putAssessmentContext(entry, assessment);
        LocalDateTime[] window = this.resolveAttemptSlotWindow(assessment, attempt);
        entry.put("slotStartDateTime", window[0]);
        entry.put("slotEndDateTime", window[1]);
        entry.put("slotDurationMinutes", window[0] != null && window[1] != null
                ? (int) Duration.between(window[0], window[1]).toMinutes()
                : assessment.getDurationMinutes());
        entry.put("status", attempt.getStatus());
        entry.put("bookedAt", attempt.getBookedAt());
        putSessionState(entry, assessment, null, attempt.getStudent(), window[1], lifecycle);
        return entry;
    }

    /**
     * Batched lifecycle inputs for one booked-students page.
     *
     * <p>The roster previously asked the database two questions per row — "this seat's
     * sessions, newest first" (then used only the head of the list) and "is this booking
     * marked PRESENT" — so a 200-seat page cost 400 queries on top of the correctly
     * batched bookings and attempts. Both reads are now page-wide.</p>
     */
    private static final class RosterLifecycle {
        private final Map<String, ProctoringSession> latestSessionBySeat;
        private final Set<Long> presentBookingIds;

        private RosterLifecycle(Map<String, ProctoringSession> latestSessionBySeat,
                                Set<Long> presentBookingIds) {
            this.latestSessionBySeat = latestSessionBySeat;
            this.presentBookingIds = presentBookingIds;
        }

        private static String seatKey(Long assessmentId, Integer studentId) {
            return assessmentId + ":" + studentId;
        }

        private ProctoringSession latestSession(Long assessmentId, Integer studentId) {
            return latestSessionBySeat.get(seatKey(assessmentId, studentId));
        }

        private boolean markedPresent(StudentBooking booking) {
            return booking != null && booking.getBookingId() != null
                    && presentBookingIds.contains(booking.getBookingId());
        }
    }

    /**
     * Reads every seat's latest proctoring session and every PRESENT mark for the page in
     * two queries. The session query is ordered newest-first per seat, so the first row
     * seen for a seat is the same row the previous {@code get(0)} returned.
     */
    private RosterLifecycle loadRosterLifecycle(Set<Long> assessmentIds, List<StudentBooking> bookings) {
        Map<String, ProctoringSession> latestSessionBySeat = new HashMap<>();
        for (ProctoringSession session
                : this.proctoringSessionRepository.findAllForAssessmentsLatestFirst(assessmentIds)) {
            if (session.getAssessment() == null || session.getStudent() == null) {
                continue;
            }
            latestSessionBySeat.putIfAbsent(
                    RosterLifecycle.seatKey(session.getAssessment().getAssessmentId(),
                            session.getStudent().getUserId()),
                    session);
        }

        Set<Long> bookingIds = new HashSet<>();
        for (StudentBooking booking : bookings) {
            if (booking.getBookingId() != null) {
                bookingIds.add(booking.getBookingId());
            }
        }
        Set<Long> presentBookingIds = bookingIds.isEmpty()
                ? Set.of()
                : new HashSet<>(this.attendanceRepository.findBookingIdsByStatus(
                        bookingIds, com.miniprojects.learnandassessportal.model.AssessmentAttendance.Status.PRESENT));

        return new RosterLifecycle(latestSessionBySeat, presentBookingIds);
    }

    /**
     * Adds the server-derived session lifecycle to a booked-students row.
     *
     * <p>Slot Booked Students used to show ONLY the booking's own status, so a student
     * who had exited (or whose session had been terminated, or who was silently
     * disconnected) still read as "In progress" until the slot ended. Deriving the same
     * {@code sessionState} / {@code connectionState} the roll-call and Live Streams use
     * is what makes the three monitoring views agree about one student.</p>
     *
     * <p>With no session at all the state comes from the booking's own facts: the
     * instructor's mark and whether the seat's slot is already over.</p>
     */
    private void putSessionState(Map<String, Object> entry, Assessment assessment, StudentBooking booking,
            User student, LocalDateTime slotEnd, RosterLifecycle lifecycle) {
        if (assessment == null || student == null) {
            entry.put("sessionState", null);
            entry.put("connectionState", null);
            return;
        }
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        try {
            ProctoringSession latest = lifecycle != null
                    ? lifecycle.latestSession(assessment.getAssessmentId(), student.getUserId())
                    : null;
            if (latest != null) {
                int timeout = heartbeatTimeoutSecondsFor(assessment);
                entry.put("sessionState", com.miniprojects.learnandassessportal.util.SessionLifecycle
                        .lifecycleState(latest.getStatus(), latest.getRejectionReason(),
                                latest.getLastHeartbeatAt(), timeout, now));
                entry.put("connectionState", com.miniprojects.learnandassessportal.util.SessionLifecycle
                        .connectionState(latest.getStatus(), latest.getLastHeartbeatAt(), timeout, now));
                return;
            }
            boolean markedPresent = lifecycle != null && lifecycle.markedPresent(booking);
            entry.put("sessionState", com.miniprojects.learnandassessportal.util.SessionLifecycle
                    .preSessionState(markedPresent, slotEnd != null && now.isAfter(slotEnd)));
            entry.put("connectionState", null);
        } catch (RuntimeException ex) {
            log.warn("Could not derive session state for assessment {} / student {}: {}",
                    assessment.getAssessmentId(), student.getUserId(), ex.getMessage());
            entry.put("sessionState", null);
            entry.put("connectionState", null);
        }
    }

    /** This paper's own heartbeat window, defaulting to the platform default of 45s. */
    private int heartbeatTimeoutSecondsFor(Assessment assessment) {
        try {
            if (assessment.getProctoringPolicy() != null
                    && assessment.getProctoringPolicy().getHeartbeatTimeoutSeconds() != null) {
                return assessment.getProctoringPolicy().getHeartbeatTimeoutSeconds();
            }
        } catch (RuntimeException ex) {
            log.debug("Could not read the proctoring policy of assessment {}: {}",
                    assessment.getAssessmentId(), ex.getMessage());
        }
        return 45;
    }

    private void putStudent(Map<String, Object> entry, User student) {
        entry.put("studentId", student != null ? student.getUserId() : null);
        entry.put("studentName", student != null ? student.getFullName() : null);
        entry.put("studentEmail", student != null ? student.getEmail() : null);
    }

    private void putAssessmentContext(Map<String, Object> entry, Assessment assessment) {
        entry.put("assessmentId", assessment.getAssessmentId());
        entry.put("assessmentTitle", assessment.getTitle());
        putCourseAndLevel(entry, assessment.getCourse(), assessment.getLevel());
    }

    private void putCourseAndLevel(Map<String, Object> entry, Course course, CourseLevel level) {
        entry.put("courseId", course != null ? course.getCourseId() : null);
        entry.put("courseTitle", course != null ? course.getTitle() : null);
        entry.put("levelId", level != null ? level.getLevelId() : null);
        entry.put("levelNumber", level != null ? level.getLevelNumber() : null);
        entry.put("levelTitle", level != null ? level.getTitle() : null);
    }

    /**
     * Course → level filter options for the monitoring views (Live Monitoring
     * "Slot Booked Students", live streams, violation logs, reattempt &amp; override,
     * attendance and the students report).
     *
     * <p>Scoped with exactly the rule the filtered data uses
     * ({@link #getAllAssessmentsFor(String)}), so an instructor is offered only courses
     * and levels holding assessments they own and an admin sees them all. Options carry
     * numeric ids only: the UI sends an id back as a query parameter, never a label —
     * matching a user-visible title in SQL is how these filters silently returned
     * nothing (or a 400) before.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getBookingFilterOptions(String email) {
        Map<Integer, Map<String, Object>> courseNodes = new LinkedHashMap<>();
        Map<Integer, Map<Long, Map<String, Object>>> levelNodes = new LinkedHashMap<>();
        for (Assessment assessment : this.getAllAssessmentsFor(email)) {
            Course course = assessment.getCourse();
            CourseLevel level = assessment.getLevel();
            if (course == null || course.getCourseId() == null) {
                continue;
            }
            courseNodes.computeIfAbsent(course.getCourseId(), id -> {
                Map<String, Object> node = new LinkedHashMap<>();
                node.put("courseId", id);
                node.put("courseTitle", course.getTitle());
                return node;
            });
            if (level == null || level.getLevelId() == null) {
                continue;
            }
            levelNodes.computeIfAbsent(course.getCourseId(), id -> new LinkedHashMap<>())
                    .computeIfAbsent(level.getLevelId(), id -> {
                        Map<String, Object> node = new LinkedHashMap<>();
                        node.put("levelId", id);
                        node.put("levelNumber", level.getLevelNumber());
                        node.put("levelTitle", level.getTitle());
                        return node;
                    });
        }

        List<Map<String, Object>> courses = new ArrayList<>(courseNodes.values());
        for (Map<String, Object> courseNode : courses) {
            Map<Long, Map<String, Object>> levels =
                    levelNodes.get((Integer) courseNode.get("courseId"));
            List<Map<String, Object>> levelList =
                    levels == null ? new ArrayList<>() : new ArrayList<>(levels.values());
            levelList.sort(Comparator
                    .comparing((Map<String, Object> l) -> l.get("levelNumber") == null
                            ? Integer.MAX_VALUE : (Integer) l.get("levelNumber"))
                    .thenComparing(l -> String.valueOf(l.get("levelTitle"))));
            courseNode.put("levels", levelList);
        }
        courses.sort(Comparator.comparing(c -> String.valueOf(c.get("courseTitle"))));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("courses", courses);
        return response;
    }


    /**
     * True while a booking's slot is still a live, bookable window, judged in IST.
     *
     * <p>Three independent reasons a booking is no longer an ACTIVE booking:
     * <ul>
     *   <li>the slot row is gone (removed by the retention sweep);</li>
     *   <li>the slot itself is no longer ACTIVE (EXPIRED / CLOSED / ARCHIVED);</li>
     *   <li>the slot's {@code endDateTime} has already passed in IST — this is the
     *       authoritative test, and it holds even in the window before the hourly
     *       expiry sweep has flipped the booking's own status.</li>
     * </ul>
     *
     * <p>Expiry is evaluated purely against the slot's stored end datetime in the
     * configured business timezone, never against a browser- or host-local timestamp.
     *
     * <p>Package-private and static so {@code BookingSlotRetentionCleanupTest} can pin
     * the rule directly.
     */
    static boolean isSlotStillWithinActiveWindow(StudentBooking booking, LocalDateTime istNow) {
        BookingSlot slot = booking.getSlot();
        if (slot == null) {
            return false;
        }
        if (slot.getStatus() != BookingSlot.SlotStatus.ACTIVE) {
            return false;
        }
        LocalDateTime end = slot.getEndDateTime();
        return end == null || end.isAfter(istNow);
    }

    /**
     * True while a finished booking's slot is still inside its configured notice window,
     * judged in IST — the exact mirror of the student's past-slot panel.
     *
     * <p>The window is {@code slot.endDateTime + noticeHours}, where {@code noticeHours}
     * is the Admin-configured {@code system_settings.booking_slot_cleanup_hours} read once
     * by {@link BookingNoticeService}. Both sides of the product compute it the same way,
     * so "the panel still shows on the student's Learn page" and "the seat still appears
     * on the instructor's Slot Booked Students roster" are the same statement.</p>
     *
     * <p>Deliberately independent of the booking's own lifecycle status: an EXPIRED booking
     * (student never showed) and a COMPLETED one (student finished) are both still facts
     * an instructor needs while the notice period runs.</p>
     *
     * <p>Package-private and static, in the same style as
     * {@link #isSlotStillWithinActiveWindow}, so a unit test can pin both gates directly
     * without constructing the whole service.</p>
     */
    static boolean isBookingWithinNoticeWindow(StudentBooking booking, LocalDateTime istNow, int noticeHours) {
        if (noticeHours <= 0 || istNow == null) {
            return false;
        }
        BookingSlot slot = booking.getSlot();
        if (slot == null) {
            return false;
        }
        LocalDateTime end = slot.getEndDateTime();
        if (end == null) {
            return false;
        }
        return end.plusHours(noticeHours).isAfter(istNow);
    }

    /**
     * Per-question aggregate for the instructor question-wise analysis.
     *
     * <p>Reads only the attempt/submission trail, never {@code student_bookings}, so the
     * figures are unchanged after a booking expires, is cancelled, or is removed by the
     * retention sweep. See {@link QuestionAnalysisResponse} for the exact population and
     * counting rules.
     */
    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyAuthority('ASSESSMENT_REVIEW','COURSE_EDIT','COURSE_CREATE')")
    public QuestionAnalysisResponse getQuestionAnalysis(Long assessmentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = (Assessment) this.assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));

        // One representative attempt per student: the latest. Ordered student ASC /
        // attempt_number DESC, so the first row seen for a student is that student's
        // latest attempt — reattempts never double-count.
        LinkedHashMap<Integer, AssessmentAttempt> latestAttemptByStudent = new LinkedHashMap<>();
        for (AssessmentAttempt attempt : this.attemptRepository.findForAssessmentLatestPerStudent(assessmentId)) {
            if (attempt.getStudent() != null) {
                latestAttemptByStudent.putIfAbsent(attempt.getStudent().getUserId(), attempt);
            }
        }

        // Latest submission per (attempt, question). findBy...OrderBySubmittedAtDesc
        // returns newest first, so putIfAbsent keeps the most recent save.
        Set<Long> representativeAttemptIds = new HashSet<>();
        for (AssessmentAttempt attempt : latestAttemptByStudent.values()) {
            representativeAttemptIds.add(attempt.getAttemptId());
        }
        Map<Long, Map<Long, AssessmentSubmission>> submissionByAttempt = new HashMap<>();
        if (!representativeAttemptIds.isEmpty()) {
            for (AssessmentSubmission sub : this.submissionRepository
                    .findByAssessment_AssessmentIdOrderBySubmittedAtDesc(assessmentId)) {
                Long attemptId = sub.getAttempt() != null ? sub.getAttempt().getAttemptId() : null;
                if (attemptId == null || !representativeAttemptIds.contains(attemptId)) continue;
                if (!this.submissionQuestionResolvable(sub)) continue;
                Long questionId = this.resolveQuestionId(sub);
                if (questionId == null) continue;
                submissionByAttempt
                        .computeIfAbsent(attemptId, k -> new LinkedHashMap<>())
                        .putIfAbsent(questionId, sub);
            }
        }

        List<QuestionAnalysisResponse.QuestionStat> stats = new ArrayList<>();
        for (AssessmentQuestion question : this.orderBySection(
                this.questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(assessmentId))) {

            int assigned = 0;
            int cleared = 0;
            int notCleared = 0;
            int unanswered = 0;

            for (Map.Entry<Integer, AssessmentAttempt> entry : latestAttemptByStudent.entrySet()) {
                // "Assigned" follows the attempt's own frozen question set — the same rule
                // the exam, scoring and per-student report use. A question that was never
                // drawn for this student must not be reported as unanswered.
                //
                // Read-only resolution on purpose: this method is @Transactional(readOnly).
                // Freezing a set here would write to the DB from a report read, and for a
                // legacy attempt with no frozen set it would pin today's question bank as
                // if it were what the student saw. The draw is attempt-seeded, so the
                // computed list is identical either way.
                if (!this.readOnlyAssignedQuestions(assessment, entry.getValue()).contains(question)) {
                    continue;
                }
                assigned++;
                AssessmentSubmission submission = submissionByAttempt
                        .getOrDefault(entry.getValue().getAttemptId(), Map.of())
                        .get(question.getQuestionId());
                if (submission == null) {
                    unanswered++;
                } else if (submission.getStatus() == AssessmentSubmission.SubmissionStatus.PASSED) {
                    cleared++;
                } else {
                    notCleared++;
                }
            }

            stats.add(QuestionAnalysisResponse.QuestionStat.builder()
                    .questionId(question.getQuestionId())
                    .questionTitle(question.getTitle())
                    .sectionName(this.resolveQuestionSectionName(question))
                    .difficulty(question.getDifficulty() != null ? question.getDifficulty().name() : null)
                    .marks(this.effectiveMarksOf(question))
                    .assignedCount(assigned)
                    .clearedCount(cleared)
                    .notClearedCount(notCleared)
                    .unansweredCount(unanswered)
                    .clearedPercentage(assigned == 0 ? null
                            : Math.round((cleared * 1000.0) / assigned) / 10.0)
                    .build());
        }

        return QuestionAnalysisResponse.builder()
                .assessmentId(assessmentId)
                .assessmentTitle(assessment.getTitle())
                .courseTitle(assessment.getCourse() != null ? assessment.getCourse().getTitle() : null)
                .attemptedStudents(latestAttemptByStudent.size())
                .questions(stats)
                .build();
    }

    private String resolveQuestionSectionName(AssessmentQuestion question) {
        if (question.getSection() != null && question.getSection().getTitle() != null) {
            return question.getSection().getTitle();
        }
        return question.getSectionName();
    }

    /**
     * Exports an assessment's results as CSV text. Owner-gated for instructors
     * (all results) or student-scoped for a student's own single result.
     */
    public String exportResultsCsv(Long assessmentId, String requesterEmail, Integer studentUserId) {
        User requester = this.userRepository.findByEmail(requesterEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        List<AssessmentResult> results;
        if (requester.getRole() == User.Role.STUDENT) {
            if (studentUserId == null || !studentUserId.equals(requester.getUserId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Students may only download their own result");
            }
            results = this.resultRepository.findByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, studentUserId);
        } else {
            this.authorizationPolicyService.assertAssessmentOwner(assessmentId, requesterEmail);
            results = this.resultRepository.findByAssessment_AssessmentIdOrderByPercentageDesc(assessmentId);
        }
        Assessment assessment = this.getAssessmentById(assessmentId);
        // Same publication gate as getResult: a MANUAL result the instructor has not
        // adjudicated yet must not leak its score through the CSV export. Staff keep
        // the full view — they are the ones who adjudicate and publish.
        if (requester.getRole() == User.Role.STUDENT
                && assessment.getResultVisibility() == Assessment.ResultVisibility.MANUAL
                && results.stream().anyMatch(r -> !Boolean.TRUE.equals(r.getPublished()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Your result has not been published yet. Please check back later.");
        }
        try {
            StringWriter out = new StringWriter();
            try (CSVPrinter printer = new CSVPrinter(out, CSVFormat.DEFAULT.builder()
                    .setHeader("Assessment", "Student Name", "Student Email", "Attempt", "Total Score", "Max Score", "Percentage (%)", "Passed", "Code Review Eligible", "Review Status", "Published", "Completed At")
                    .build())) {
                for (AssessmentResult r : results) {
                    printer.printRecord(
                            assessment.getTitle(),
                            r.getStudent() != null ? r.getStudent().getFullName() : "",
                            r.getStudent() != null ? r.getStudent().getEmail() : "",
                            r.getAttemptNumber(),
                            r.getTotalScore() == null ? "" : r.getTotalScore(),
                            r.getMaxScore() == null ? "" : r.getMaxScore(),
                            r.getPercentage() == null ? "" : r.getPercentage(),
                            r.getPercentage() != null && assessment.getPassMarks() != null && r.getPercentage() >= assessment.getPassMarks(),
                            Boolean.TRUE.equals(r.getCodeReviewEligible()),
                            r.getReviewStatus() == null ? "" : r.getReviewStatus().name(),
                            Boolean.TRUE.equals(r.getPublished()),
                            r.getCompletedAt() == null ? "" : r.getCompletedAt().toString());
                }
                printer.flush();
            }
            return out.toString();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to generate CSV export");
        }
    }

    public AssessmentResultSettingsResponse getResultSettings(Long assessmentId) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        return this.buildResultSettings(assessment);
    }

    public AssessmentResultSettingsResponse getOwnedResultSettings(Long assessmentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        return this.getResultSettings(assessmentId);
    }

    // ---------------------------------------------------------------------
    // Category passing criteria (instructor configuration)
    // ---------------------------------------------------------------------

    /**
     * The category criteria configured for an assessment, together with every category the
     * paper actually uses and its size, so the settings UI can render one row per category
     * without inventing any number itself.
     */
    @Transactional(readOnly = true)
    public CategoryCriteriaResponse getCategoryCriteria(Long assessmentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        return this.buildCategoryCriteria(this.getAssessmentById(assessmentId));
    }

    /**
     * Replaces an assessment's category passing criteria with the supplied COMPLETE set.
     *
     * <p>Replacement semantics (not patch): a category left out of the request has its
     * criterion removed and therefore stops blocking the paper. Validation is
     * authoritative here — the settings UI mirrors it only for immediate feedback.
     */
    @Transactional
    @PreAuthorize(value="hasAuthority('COURSE_EDIT')")
    public CategoryCriteriaResponse updateCategoryCriteria(Long assessmentId, CategoryCriteriaRequest request,
                                                           String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        // Scoring thresholds must not move while a session is live: a student already
        // sitting the paper would be graded against a criterion they never saw.
        this.assertPolicyEditable(assessmentId);
        if (this.categoryCriteriaRepository == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Category passing criteria are not available in this deployment");
        }
        Assessment assessment = this.getAssessmentById(assessmentId);
        List<CategoryCriteriaRequest.Item> items = request != null && request.getCriteria() != null
                ? request.getCriteria() : List.of();
        Set<Long> usedCategoryIds = this.categoryIdsUsedByPaper(assessment.getAssessmentId());

        Map<Long, AssessmentCategory> requestedCategories = new LinkedHashMap<Long, AssessmentCategory>();
        Set<Long> seen = new HashSet<Long>();
        for (CategoryCriteriaRequest.Item item : items) {
            if (item == null || item.getCategoryId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Each category criterion must name a category");
            }
            if (!seen.add(item.getCategoryId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "The same category is listed more than once in the criteria");
            }
            Double percentage = item.getPassingPercentage();
            if (percentage == null || percentage.isNaN() || percentage.isInfinite()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "A passing percentage is required for every category criterion");
            }
            if (percentage.doubleValue() < 0.0d || percentage.doubleValue() > 100.0d) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "A category passing percentage must be between 0 and 100");
            }
            AssessmentCategory category = this.categoryRepository.findById(item.getCategoryId()).orElse(null);
            if (category == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Category not found: " + item.getCategoryId());
            }
            if (!usedCategoryIds.contains(item.getCategoryId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Category '" + category.getName()
                                + "' is not used by any section of this assessment");
            }
            requestedCategories.put(item.getCategoryId(), category);
        }

        // Replace the whole set. The bulk delete clears the persistence context, so every
        // entity used below is re-read afterwards instead of being re-attached while stale.
        this.categoryCriteriaRepository.deleteByAssessment_AssessmentId(assessmentId);
        Assessment managedAssessment = this.getAssessmentById(assessmentId);
        List<AssessmentCategoryCriteria> rows = new ArrayList<AssessmentCategoryCriteria>();
        for (CategoryCriteriaRequest.Item item : items) {
            AssessmentCategory category = this.categoryRepository.findById(item.getCategoryId()).orElse(null);
            if (category == null) continue;
            rows.add(AssessmentCategoryCriteria.builder()
                    .assessment(managedAssessment)
                    .category(category)
                    .passingPercentage(Double.valueOf(item.getPassingPercentage().doubleValue()))
                    .required(Boolean.TRUE.equals(item.getRequired()))
                    .build());
        }
        if (!rows.isEmpty()) {
            this.categoryCriteriaRepository.saveAll(rows);
        }
        return this.buildCategoryCriteria(managedAssessment);
    }

    /**
     * The category ids the paper's sections actually use.
     *
     * <p>A criterion for a category the paper never exercises could never be evaluated, so
     * accepting one would let an instructor believe a paper is gated when it is not.
     */
    private Set<Long> categoryIdsUsedByPaper(Long assessmentId) {
        Set<Long> ids = new HashSet<Long>();
        if (this.assessmentSectionRepository == null || assessmentId == null) {
            return ids;
        }
        for (AssessmentSection section : this.assessmentSectionRepository
                .findByAssessment_AssessmentIdOrderByDisplayOrderAsc(assessmentId)) {
            if (section != null && section.getCategory() != null
                    && section.getCategory().getCategoryId() != null) {
                ids.add(section.getCategory().getCategoryId());
            }
        }
        return ids;
    }

    /**
     * Builds the configuration payload: every category the paper uses, its question count,
     * its maximum marks (priced by the SAME section-maximum rule the scorer applies) and
     * the criterion currently configured for it.
     */
    private CategoryCriteriaResponse buildCategoryCriteria(Assessment assessment) {
        Long assessmentId = assessment.getAssessmentId();
        Map<Long, AssessmentCategoryCriteria> criteria = this.criteriaByCategory(assessment);
        List<AssessmentSection> sections = this.assessmentSectionRepository == null
                ? List.of()
                : this.assessmentSectionRepository
                        .findByAssessment_AssessmentIdOrderByDisplayOrderAsc(assessmentId);

        // Group the paper's questions exactly the way the scorer does: by the section that
        // owns them, with a null-section bucket for questions that have no section FK.
        List<AssessmentQuestion> questions = assessment.getQuestions() != null
                ? assessment.getQuestions() : List.of();
        Map<Long, List<AssessmentQuestion>> bySectionId = new LinkedHashMap<Long, List<AssessmentQuestion>>();
        List<AssessmentQuestion> unsectioned = new ArrayList<AssessmentQuestion>();
        for (AssessmentSection section : sections) {
            if (section.getSectionId() != null) {
                bySectionId.putIfAbsent(section.getSectionId(), new ArrayList<AssessmentQuestion>());
            }
        }
        for (AssessmentQuestion question : questions) {
            AssessmentSection section = question.getSection();
            if (section == null || section.getSectionId() == null) {
                unsectioned.add(question);
            } else {
                bySectionId.computeIfAbsent(section.getSectionId(),
                        key -> new ArrayList<AssessmentQuestion>()).add(question);
            }
        }

        // A zero-mark preview pass: `SectionScore.max()` then applies the real precedence
        // (CONFIGURED → AUTO_CALCULATED → DRAWN_SUM), so the maximum quoted in the settings
        // form is priced by the same rule the student will be graded against.
        Map<Long, String> categoryNames = new LinkedHashMap<Long, String>();
        Map<Long, double[]> categoryTotals = new LinkedHashMap<Long, double[]>();
        Map<Long, Integer> categoryQuestions = new LinkedHashMap<Long, Integer>();
        for (AssessmentSection section : sections) {
            Long categoryId = section.getCategory() != null ? section.getCategory().getCategoryId() : null;
            List<AssessmentQuestion> sectionQuestions = section.getSectionId() == null
                    ? List.of() : bySectionId.getOrDefault(section.getSectionId(), List.of());
            SectionScore preview = this.accumulateSection(section, sectionQuestions,
                    question -> new QuestionMark(OUTCOME_UNANSWERED, 0.0d, 0.0d, 0.0d,
                            this.marksOf(question), true));
            this.accumulateCategoryPreview(categoryTotals, categoryQuestions, categoryNames,
                    categoryId, section.getCategory(), preview, sectionQuestions.size());
        }
        if (!unsectioned.isEmpty()) {
            SectionScore preview = this.accumulateSection(null, unsectioned,
                    question -> new QuestionMark(OUTCOME_UNANSWERED, 0.0d, 0.0d, 0.0d,
                            this.marksOf(question), true));
            this.accumulateCategoryPreview(categoryTotals, categoryQuestions, categoryNames,
                    null, null, preview, unsectioned.size());
        }

        List<CategoryCriteriaResponse.Item> categories = new ArrayList<CategoryCriteriaResponse.Item>();
        boolean gatingEnabled = false;
        for (Map.Entry<Long, double[]> entry : categoryTotals.entrySet()) {
            Long categoryId = entry.getKey();
            double maxMarks = entry.getValue()[0];
            int questionCount = categoryQuestions.getOrDefault(categoryId, Integer.valueOf(0)).intValue();
            // A category with neither questions nor capacity can never be evaluated, so it is
            // not offered as a row (mirrors the NOT_APPLICABLE status in scoring).
            if (questionCount == 0 && maxMarks <= 0.0d) continue;
            AssessmentCategoryCriteria criterion = categoryId != null ? criteria.get(categoryId) : null;
            boolean configured = criterion != null && criterion.getPassingPercentage() != null;
            boolean required = configured && Boolean.TRUE.equals(criterion.getRequired());
            Double passingPercentage = configured
                    ? Double.valueOf(criterion.getPassingPercentage().doubleValue()) : null;
            Double minimumMarks = passingPercentage != null
                    ? Double.valueOf(passingPercentage.doubleValue() / 100.0d * maxMarks) : null;
            if (required) gatingEnabled = true;
            categories.add(CategoryCriteriaResponse.Item.builder()
                    .categoryId(categoryId)
                    .categoryName(categoryNames.getOrDefault(categoryId, "Uncategorized"))
                    .questionCount(Integer.valueOf(questionCount))
                    .maxMarks(Double.valueOf(maxMarks))
                    .passingPercentage(passingPercentage)
                    .required(Boolean.valueOf(required))
                    .minimumMarks(minimumMarks)
                    .configured(Boolean.valueOf(configured))
                    .build());
        }

        return CategoryCriteriaResponse.builder()
                .assessmentId(assessmentId)
                .assessmentTitle(assessment.getTitle())
                .categoryGatingEnabled(Boolean.valueOf(gatingEnabled))
                .overallPassPercentage(Integer.valueOf(resolvePassPercentage(assessment)))
                .categories(categories)
                .build();
    }

    private void accumulateCategoryPreview(Map<Long, double[]> totals, Map<Long, Integer> counts,
                                           Map<Long, String> names, Long categoryId,
                                           AssessmentCategory category, SectionScore preview,
                                           int questionCount) {
        double[] total = totals.computeIfAbsent(categoryId, key -> new double[] {0.0d});
        total[0] += preview.max();
        counts.merge(categoryId, Integer.valueOf(questionCount), Integer::sum);
        names.putIfAbsent(categoryId, category != null ? category.getName() : "Uncategorized");
    }

    /**
     * The single source of truth for what an assessment is worth.
     *
     * <p>Implements the canonical chain used identically by the instructor
     * settings page, the exam evaluation and every result view:</p>
     *
     * <pre>
     *   questions per attempt → marks per question → total marks
     *                                               → passing percentage → passing marks
     * </pre>
     *
     * <p>Nothing is invented here. When the instructor has configured
     * {@code marksPerQuestion} the total is
     * {@code questionsPerAttempt × marksPerQuestion}; otherwise the total is the
     * real sum of the questions' own marks — which is exactly the denominator
     * {@link #scoreLatestSubmissions} weights by, so the preview and the
     * evaluation can never disagree. A previous implementation invented a
     * marks-per-question from a hardcoded total of 100 whenever the setting was
     * absent, which silently rewrote every question's marks and reported a total
     * the instructor never asked for.</p>
     */
    private ScoringPlan scoringPlan(Assessment assessment) {
        List<AssessmentQuestion> questions = assessment.getQuestions();
        int bankSize = questions != null ? questions.size() : 0;
        Integer perAttemptConfig = assessment.getQuestionCount();
        // Capped at the bank size, exactly like computeDraw, so "questions per
        // attempt" means the same thing in the preview and in the real draw.
        int perAttempt = (perAttemptConfig != null && perAttemptConfig.intValue() > 0)
                ? Math.min(perAttemptConfig.intValue(), bankSize)
                : bankSize;
        Integer configuredMarksPerQuestion = assessment.getMarksPerQuestion();
        int configuredMarksValue = 0;
        if (configuredMarksPerQuestion != null) {
            configuredMarksValue = configuredMarksPerQuestion;
        }
        boolean hasConfiguredMarks = configuredMarksValue > 0;

        int totalMarks;
        Integer marksPerQuestion;
        if (hasConfiguredMarks) {
            marksPerQuestion = configuredMarksPerQuestion;
            totalMarks = perAttempt * configuredMarksValue;
        } else {
            totalMarks = sumQuestionMarks(questions);
            // Only report a marks-per-question when the questions genuinely carry
            // one uniform value; otherwise leave it unset so the UI shows the
            // questions' own marks instead of a fabricated number.
            marksPerQuestion = uniformQuestionMarks(questions);
        }
        if (totalMarks <= 0) {
            // No question bank yet (draft) — fall back to the configured pair only.
            totalMarks = hasConfiguredMarks && perAttempt > 0
                    ? perAttempt * configuredMarksValue
                    : 0;
        }
        int passPercentage = resolvePassPercentage(assessment);
        // Marks are whole numbers, so the passing threshold is rounded UP: it must be
        // the smallest integer mark count that actually satisfies the percentage.
        // Rounding down (e.g. 60% of 79 -> 47) would display a threshold the student
        // cannot reach, because 47/79 = 59.5% still fails the percentage check.
        int passingMarks = totalMarks > 0 ? (int) Math.ceil(totalMarks * passPercentage / 100.0) : 0;
        return new ScoringPlan(perAttempt, marksPerQuestion, totalMarks, passPercentage, passingMarks);
    }

    /**
     * The real marks the questions carry — the same weight the scorer uses. Section-aware:
     * a section that configures marksPerQuestion prices its questions at that value, so the
     * settings preview can never quote a total the scorer would not apply.
     */
    private int sumQuestionMarks(List<AssessmentQuestion> questions) {
        if (questions == null || questions.isEmpty()) return 0;
        int sum = 0;
        for (AssessmentQuestion q : questions) {
            sum += (int) Math.round(this.marksOf(q));
        }
        return sum;
    }

    /** The shared marks value when every question agrees on it, otherwise null. */
    private Integer uniformQuestionMarks(List<AssessmentQuestion> questions) {
        if (questions == null || questions.isEmpty()) return null;
        Integer first = Integer.valueOf((int) Math.round(this.marksOf(questions.get(0))));
        for (AssessmentQuestion q : questions) {
            int marks = (int) Math.round(this.marksOf(q));
            if (marks != first.intValue()) return null;
        }
        return first;
    }

    /** The configured passing percentage, clamped to a valid 0-100 range. */
    private static int resolvePassPercentage(Assessment assessment) {
        Integer passMarks = assessment.getPassMarks();
        if (passMarks == null) return Assessment.DEFAULT_PASS_PERCENTAGE;
        return Math.max(0, Math.min(100, passMarks.intValue()));
    }

    private static final class ScoringPlan {
        final int questionsPerAttempt;
        final Integer marksPerQuestion;
        final int totalMarks;
        final int passPercentage;
        final int passingMarks;

        ScoringPlan(int questionsPerAttempt, Integer marksPerQuestion, int totalMarks, int passPercentage, int passingMarks) {
            this.questionsPerAttempt = questionsPerAttempt;
            this.marksPerQuestion = marksPerQuestion;
            this.totalMarks = totalMarks;
            this.passPercentage = passPercentage;
            this.passingMarks = passingMarks;
        }
    }

    private AssessmentResultSettingsResponse buildResultSettings(Assessment assessment) {
        Long assessmentId = assessment.getAssessmentId();
        ScoringPlan plan = this.scoringPlan(assessment);
        return AssessmentResultSettingsResponse.builder().assessmentId(assessmentId).passMarks(plan.passPercentage).passingMarks(plan.passingMarks > 0 ? plan.passingMarks : null).negativeMarking(assessment.getNegativeMarking()).questionCount(assessment.getQuestionCount()).questionsPerAttempt(plan.questionsPerAttempt > 0 ? plan.questionsPerAttempt : null).marksPerQuestion(plan.marksPerQuestion).partialCredit(assessment.getPartialCredit()).totalMarks(plan.totalMarks > 0 ? plan.totalMarks : null).attemptLimit(assessment.getAttemptLimit()).resultVisibility(assessment.getResultVisibility().name()).build();
    }

    @Transactional
    @PreAuthorize(value="hasAuthority('COURSE_EDIT')")
    public AssessmentResultSettingsResponse updateResultSettings(Long assessmentId, AssessmentResultSettingsRequest request, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        // Result settings (pass marks, attempt limit, visibility) are read at finish
        // time — changing them mid-exam would retroactively alter live attempts.
        this.assertPolicyEditable(assessmentId);
        Assessment assessment = this.getAssessmentById(assessmentId);
        if (request.getPassMarks() != null) {
            if (request.getPassMarks() < 0 || request.getPassMarks() > 100) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pass marks must be between 0 and 100");
            }
            assessment.setPassMarks(request.getPassMarks());
        }
        if (request.getNegativeMarking() != null) {
            if (request.getNegativeMarking() < 0 || request.getNegativeMarking() > 100) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Negative marking must be between 0 and 100");
            }
            assessment.setNegativeMarking(request.getNegativeMarking());
        }
        if (request.getTotalMarks() != null && request.getTotalMarks() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Total marks must be at least 1");
        }
        if (request.getQuestionCount() != null && request.getQuestionCount() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Question count must be at least 1");
        }
        if (request.getAttemptLimit() != null && request.getAttemptLimit() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attempt limit must be at least 1");
        }
        if (request.getMarksPerQuestion() != null && request.getMarksPerQuestion() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Marks per question must be at least 1");
        }
        if (request.getPartialCredit() != null && (request.getPartialCredit() < 0 || request.getPartialCredit() > 100)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Partial credit must be between 0 and 100");
        }
        if (request.getResultVisibility() != null) {
            assessment.setResultVisibility(this.parseResultVisibility(request.getResultVisibility()));
        }
        // The optional settings are applied as a FULL REPLACEMENT, so a null means
        // "clear this" rather than "leave alone". This endpoint has a single caller —
        // the instructor settings form, which always submits the complete state — and
        // with the previous PATCH-style null handling an instructor could never undo
        // their own change: clearing "Questions per Attempt" to go back to the whole
        // bank, or setting Partial Credit back to 0 (no partial credit), was silently
        // ignored, leaving the form and the stored assessment permanently out of sync.
        assessment.setQuestionCount(request.getQuestionCount());
        assessment.setAttemptLimit(request.getAttemptLimit());
        assessment.setMarksPerQuestion(request.getMarksPerQuestion());
        assessment.setPartialCredit(request.getPartialCredit());
        this.assessmentRepository.save(assessment);
        // Reconcile the questions' own marks with the instructor's setting, so the
        // instructor's configuration governs scoring end-to-end. This is deliberately
        // driven ONLY by a marks value the instructor actually sent: a save that
        // touches nothing but, say, result visibility must never rewrite per-question
        // marks. The previous implementation also defaulted the coding total to a
        // hardcoded 100, which invented a marks-per-question and silently overwrote
        // every question (a 3×5-mark bank became 3×34, total 102).
        Integer requestedTotal = request.getTotalMarks();
        Integer requestedEach = request.getMarksPerQuestion();
        List<AssessmentQuestion> questions = assessment.getQuestions();
        // An assessment-level marks figure is only meaningful when the whole paper is
        // priced the same way. On a MULTI-SECTION paper the sections carry their own
        // marks (Coding 10, MCQ 1, Linux 2) and their own maxima, so spreading one
        // assessment-level number over every question collapsed all of them to a single
        // marksEach and silently destroyed every section's maximum. Marks are therefore
        // owned by their question/section there, and a single-section (or section-less)
        // paper keeps this exact behaviour.
        boolean multiSection = questions != null && questions.stream()
                .map(q -> q.getSection())
                .filter(java.util.Objects::nonNull)
                .map(s -> s.getSectionId())
                .distinct()
                .limit(2)
                .count() > 1L;
        if (!multiSection && questions != null && !questions.isEmpty()
                && ((requestedTotal != null && requestedTotal > 0) || (requestedEach != null && requestedEach > 0))) {
            // perAttempt comes from the plan, i.e. already capped at the bank size.
            int perAttempt = this.scoringPlan(assessment).questionsPerAttempt;
            Integer marksEach = null;
            if (requestedTotal != null && requestedTotal > 0 && perAttempt > 0) {
                // A total was specified — spread it over the questions of one attempt.
                // Rounded per question, so the plan reports the resulting (exact)
                // perAttempt × marksEach total rather than the requested one.
                marksEach = Math.max(1, (int) Math.round((double) requestedTotal / perAttempt));
            } else if (requestedEach != null && requestedEach > 0) {
                marksEach = requestedEach;
            }
            if (marksEach != null) {
                for (AssessmentQuestion q : questions) {
                    q.setMarks(marksEach);
                }
                assessment.setMarksPerQuestion(marksEach);
                this.assessmentRepository.save(assessment);
            }
        }
        return this.getResultSettings(assessmentId);
    }

    @Transactional
    @PreAuthorize(value="hasAuthority('COURSE_EDIT')")
    public AssessmentResult publishStudentResult(Long assessmentId, Integer studentId, Boolean published, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        AssessmentResult result = this.resultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, studentId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));
        boolean target = published != null && published != false;
        if (target && result.getFinalStatus() == AssessmentResult.FinalStatus.PENDING) {
            // A PENDING result is one the instructor has NOT adjudicated yet
            // (Manual Correction). Publishing it would hand the student the raw
            // auto-score as if it were a decision. The verdict endpoint
            // publishes the result when it decides, so the correct action is to
            // issue the verdict, not to publish.
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This result has not been decided yet. Issue a verdict (Cleared / Not cleared) "
                            + "instead - that publishes it and records the reason.");
        }
        result.setPublished(target);
        AssessmentResult saved = (AssessmentResult)this.resultRepository.save(result);
        if (target) {
            // STU-A09: tell the student their result is now visible. Best-effort — a
            // failed inbox write must never undo a publication that already committed.
            // The title is read through a fresh repository lookup so this never trips a
            // lazy association on the freshly-saved (now detached) result.
            String assessmentTitle = this.assessmentRepository.findById(assessmentId)
                    .map(Assessment::getTitle)
                    .orElse("your assessment");
            this.notificationService.notifyUser(studentId, "RESULT_PUBLISHED",
                    "Assessment result published",
                    "Your result for " + assessmentTitle + " is now available to view.",
                    "/student/assessment/" + assessmentId + "/result");
        }
        return saved;
    }

    /**
     * Code review eligibility, driven by the assessment's own configuration instead of
     * a hardcoded score band.
     *
     * <p>Two configuration-driven cases:</p>
     * <ul>
     *   <li><b>Manual Correction</b> ({@code resultVisibility == MANUAL}) — the result is
     *       graded by an instructor decision rather than an auto-score, so a review is
     *       always meaningful: every student with a published decision may request one.</li>
     *   <li><b>Auto-graded</b> — review is for students who met the assessment's
     *       {@code passMarks}. The threshold is the SAME value the pass/fail decision
     *       uses ({@code percentage >= passMarks} in {@code buildResultResponse}), so
     *       eligibility can never contradict the reported outcome: a student the report
     *       shows as failed is never invited to request a review of that score.</li>
     * </ul>
     *
     * <p>{@code course_levels.pass_marks} is deliberately NOT consulted: it is the
     * level's own configuration and is not used to grade this assessment, so mixing it
     * in would make eligibility disagree with the stored result.</p>
     */
    /**
     * Refuses a Manual-Correction -> Immediate switch while a result is still
     * awaiting a verdict.
     *
     * <p>The verdict endpoint only accepts a MANUAL assessment, so flipping the
     * visibility while a result is PENDING left that result permanently
     * invisible: the student could not see a grade and the instructor could not
     * issue the verdict that would publish it. Nothing sweeps it.
     */
    private void assertNoPendingVerdictIsOrphaned(Long assessmentId, String requestedVisibility) {
        if (requestedVisibility == null || requestedVisibility.isBlank()) {
            return;
        }
        if (!Assessment.ResultVisibility.MANUAL.name().equalsIgnoreCase(requestedVisibility.trim())) {
            // Switching AWAY from Manual Correction: only a problem when a
            // PENDING verdict already exists.
            long pending = this.resultRepository.countByAssessment_AssessmentIdAndFinalStatus(
                    assessmentId, AssessmentResult.FinalStatus.PENDING);
            if (pending > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This assessment still has " + pending + " result(s) awaiting an instructor verdict. "
                                + "Issue the verdict(s) first - switching the correction mode now would leave "
                                + "those results permanently invisible.");
            }
        }
    }

    /**
     * Puts an attempt back into a finishable state after a failed finish.
     *
     * <p>The attempt's SUBMITTED / EVALUATING status is written outside the
     * commit transaction (Phase A runs the Linux marked sheet, which must not
     * hold a DB connection for up to 120 s). When the commit then fails — the
     * attempt limit being hit under the transaction is the realistic case — the
     * attempt would be left in EVALUATING with no result row, and neither the
     * student nor the sweep could ever finish it.
     */
    private void restoreAttemptAfterFailedFinish(AssessmentAttempt attempt) {
        if (attempt == null) {
            return;
        }
        try {
            attempt.setStatus(AssessmentAttempt.AttemptStatus.IN_PROGRESS);
            attempt.setSubmittedAt(null);
            this.attemptRepository.save(attempt);
            log.warn("Restored attempt {} to IN_PROGRESS after a failed finish", attempt.getAttemptId());
        } catch (Exception ex) {
            log.warn("Could not restore attempt {} after a failed finish: {}",
                    attempt.getAttemptId(), ex.toString());
        }
    }

    /**
     * The result a student should see for an assessment.
     *
     * <p>Scoped to the attempt the student is actually looking at. Reading "the
     * latest result row" instead handed a student the score of an EARLIER
     * attempt when their current attempt produced no result (for example after a
     * proctoring termination) — the page looked like it described the exam they
     * had just sat. Falls back to the latest result only when there is no
     * current attempt at all (a student who finished weeks ago).
     */
    private Optional<AssessmentResult> resolveResultForStudent(Long assessmentId, Integer userId) {
        AssessmentAttempt currentAttempt = this.resolveCurrentAttempt(assessmentId, userId);
        if (currentAttempt != null && currentAttempt.getAttemptId() != null) {
            Optional<AssessmentResult> forCurrent =
                    this.resultRepository.findFirstByAttempt_AttemptId(currentAttempt.getAttemptId());
            if (forCurrent.isPresent()) {
                return forCurrent;
            }
            // The current attempt has no result. Only surface an older result
            // when the current attempt is itself still OPEN (the student has
            // not finished it) — otherwise there is nothing to show.
            if (currentAttempt.getStatus() == AssessmentAttempt.AttemptStatus.COMPLETED
                    || currentAttempt.getStatus() == AssessmentAttempt.AttemptStatus.SUBMITTED
                    || currentAttempt.getStatus() == AssessmentAttempt.AttemptStatus.EVALUATING) {
                return Optional.empty();
            }
        }
        return this.resultRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId);
    }

    /**
     * A student's own attempt history for an assessment.
     *
     * <p>Newest first. Every attempt is included — including the ones that were
     * terminated or never produced a result — because "attempt 3 of 3, and this
     * is what each try scored" is exactly what was missing.
     */
    public StudentAttemptHistoryResponse getStudentAttemptHistory(Long assessmentId, Integer userId) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        // The SAME publication gate getResult 403s on and getStudentResultStatus redacts
        // with. This endpoint used to hand out percentage / score / verdict for every
        // attempt regardless, so a student could read an un-adjudicated or unpublished
        // MANUAL-Correction outcome here while the result page still said "Result Awaited".
        boolean visibilityManual = assessment.getResultVisibility() == Assessment.ResultVisibility.MANUAL;
        List<AssessmentAttempt> attempts = this.attemptRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId);
        Map<Long, AssessmentResult> resultByAttempt = new HashMap<>();
        for (AssessmentResult result : this.resultRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId)) {
            if (result.getAttempt() != null && result.getAttempt().getAttemptId() != null) {
                resultByAttempt.putIfAbsent(result.getAttempt().getAttemptId(), result);
            }
        }

        List<StudentAttemptHistoryResponse.Attempt> rows = new ArrayList<>();
        for (AssessmentAttempt attempt : attempts) {
            StudentAttemptHistoryResponse.Attempt row = new StudentAttemptHistoryResponse.Attempt();
            row.setAttemptId(attempt.getAttemptId());
            row.setAttemptNumber(attempt.getAttemptNumber());
            row.setAttemptCycle(attempt.getAttemptCycle());
            row.setStatus(attempt.getStatus() == null ? null : attempt.getStatus().name());
            row.setStartedAt(attempt.getStartedAt());
            row.setSubmittedAt(attempt.getSubmittedAt());
            row.setCompletedAt(attempt.getCompletedAt());
            AssessmentResult result = attempt.getAttemptId() == null
                    ? null : resultByAttempt.get(attempt.getAttemptId());
            if (result != null) {
                boolean withheld = visibilityManual && !Boolean.TRUE.equals(result.getPublished());
                if (!withheld) {
                    row.setPercentage(result.getPercentage());
                    row.setTotalScore(result.getTotalScore());
                    row.setMaxScore(result.getMaxScore());
                    row.setFinalStatus(result.getFinalStatus() == null ? null : result.getFinalStatus().name());
                }
                row.setPublished(Boolean.TRUE.equals(result.getPublished()));
            }
            rows.add(row);
        }

        return new StudentAttemptHistoryResponse(
                assessmentId,
                assessment.getTitle(),
                assessment.getAttemptLimit(),
                rows.size(),
                rows);
    }

    private static boolean isCodeReviewEligible(Assessment assessment, double percentage) {
        if (assessment == null) {
            return false;
        }
        if (assessment.getResultVisibility() == Assessment.ResultVisibility.MANUAL) {
            return true; // Manual grading is inherently review eligible
        }
        if (Boolean.TRUE.equals(assessment.getCodeReviewCriteriaEnabled())) {
            double minScore = assessment.getCodeReviewMinPercentage() != null
                    ? assessment.getCodeReviewMinPercentage()
                    : (double) resolvePassPercentage(assessment);
            double maxScore = assessment.getCodeReviewMaxPercentage() != null
                    ? assessment.getCodeReviewMaxPercentage()
                    : 100.0;
            return percentage >= minScore && percentage <= maxScore;
        }
        double passMarks = resolvePassPercentage(assessment);
        return percentage >= passMarks;
    }

    @Transactional
    public AssessmentResult submitCodeReviewRequest(Long resultId, String studentEmail, String studentComment) {
        AssessmentResult result = (AssessmentResult)this.resultRepository.findById(resultId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));
        if (result.getStudent() == null || !studentEmail.equalsIgnoreCase(result.getStudent().getEmail())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only request a review on your own result");
        }
        // Eligibility is recomputed live from the score and the CURRENT settings, and the
        // stored flag is repaired from it. The flag is a cache of the decision made at
        // finish time, so requiring it as an AND would permanently 403 a legitimate
        // student whose instructor later lowered passMarks (the flag was written under
        // the old threshold) — or let a stale true survive a threshold that was raised.
        double pct = result.getPercentage() == null ? 0.0 : result.getPercentage();
        boolean eligible = isCodeReviewEligible(result.getAssessment(), pct);
        if (!eligible) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Code review is available for this assessment once you meet its pass mark or review criteria (a manually graded result can always be reviewed).");
        }
        result.setCodeReviewEligible(true);
        result.setStudentComment(studentComment);
        result.setReviewStatus(AssessmentResult.ReviewStatus.REVIEW_REQUESTED);
        return (AssessmentResult)this.resultRepository.save(result);
    }

    @Transactional
    @PreAuthorize(value="hasAuthority('ASSESSMENT_REVIEW')")
    public AssessmentResult submitInstructorFeedback(Long resultId, String feedback, String instructorEmail) {
        AssessmentResult result = (AssessmentResult)this.resultRepository.findById(resultId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));
        this.authorizationPolicyService.assertAssessmentOwner(result.getAssessment().getAssessmentId(), instructorEmail);
        double pct = result.getPercentage() == null ? 0.0 : result.getPercentage();
        if (!isCodeReviewEligible(result.getAssessment(), pct)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This submission does not meet the configured criteria for code review.");
        }
        result.setInstructorFeedback(feedback);
        result.setReviewStatus(AssessmentResult.ReviewStatus.REVIEWED);
        return (AssessmentResult)this.resultRepository.save(result);
    }

    @PreAuthorize(value="hasAuthority('ASSESSMENT_REVIEW')")
    public List<ReviewableSubmissionResponse> getReviewableSubmissions(String instructorEmail) {
        List<AssessmentResult> results = this.resultRepository.findByAssessment_Instructor_EmailOrderByCompletedAtDesc(instructorEmail).stream()
                .filter(r -> isCodeReviewEligible(r.getAssessment(), r.getPercentage() == null ? 0.0 : r.getPercentage()))
                .filter(r -> r.getReviewStatus() != AssessmentResult.ReviewStatus.PENDING)
                .toList();
        return results.stream().map(this::toReviewableSubmissionResponse).toList();
    }

    private ReviewableSubmissionResponse toReviewableSubmissionResponse(AssessmentResult result) {
        User student = result.getStudent();
        Assessment assessment = result.getAssessment();
        // Scoped to the attempt this result belongs to. Reading every submission of the
        // (assessment, student) pair mixed a reattempt's answers into the review of the
        // graded attempt (and could pick the newest submission of each question, which
        // may not even belong to this result).
        Long attemptId = result.getAttempt() != null ? result.getAttempt().getAttemptId() : null;
        List<AssessmentSubmission> submissions = this.submissionsForAttempt(assessment.getAssessmentId(), student.getUserId(), attemptId);
        LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion = new LinkedHashMap<Long, AssessmentSubmission>();
        for (AssessmentSubmission sub : submissions) {
            if (!this.submissionQuestionResolvable(sub)) continue;
            latestPerQuestion.putIfAbsent(this.resolveQuestionId(sub), sub);
        }
        List<ReviewableSubmissionResponse.ReviewQuestionSubmission> submissionDetails = new ArrayList<ReviewableSubmissionResponse.ReviewQuestionSubmission>();
        for (AssessmentSubmission sub : latestPerQuestion.values()) {
            submissionDetails.add(ReviewableSubmissionResponse.ReviewQuestionSubmission.builder().questionId(this.resolveQuestionId(sub)).questionTitle(this.resolveQuestionTitle(sub)).language(sub.getLanguage()).sourceCode(sub.getSourceCode()).totalTestCases(sub.getTotalTestCases()).totalPassed(sub.getTotalPassed()).build());
        }
        double pct = result.getPercentage() == null ? 0.0 : result.getPercentage();
        boolean eligible = isCodeReviewEligible(assessment, pct);
        String criteriaFeedback = eligible
                ? "Submission meets code review criteria (" + Math.round(pct) + "%)"
                : "Submission does not meet code review eligibility criteria";
        return ReviewableSubmissionResponse.builder()
                .resultId(result.getResultId())
                .totalScore(result.getTotalScore())
                .maxScore(result.getMaxScore())
                .percentage(result.getPercentage())
                .reviewStatus(result.getReviewStatus() == null ? AssessmentResult.ReviewStatus.PENDING.name() : result.getReviewStatus().name())
                .studentComment(result.getStudentComment())
                .instructorFeedback(result.getInstructorFeedback())
                .completedAt(result.getCompletedAt() == null ? null : result.getCompletedAt().toString())
                .assessmentId(assessment.getAssessmentId())
                .assessmentTitle(assessment.getTitle())
                .studentUserId(student.getUserId())
                .studentName(student.getFullName())
                .studentEmail(student.getEmail())
                .codeReviewEligible(eligible)
                .codeReviewCriteriaFeedback(criteriaFeedback)
                .submissions(submissionDetails)
                .build();
    }

    @Transactional(readOnly = true)
    public ProctoringPolicy getOrCreateProctoringPolicy(Long assessmentId) {
        this.getAssessmentById(assessmentId);
        return this.proctoringPolicyRepository.findByAssessment_AssessmentId(assessmentId).orElse(this.buildDefaultPolicy());
    }

    /**
     * Read-only policy fetch gated to course access (enrolled students + the
     * course's instructor/admin). Does NOT persist a default policy row as a GET
     * side-effect — callers that need a real row use ensureDefaultProctoringPolicy.
     */
    @Transactional(readOnly = true)
    public ProctoringPolicy getProctoringPolicy(Long assessmentId, String email) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        if (assessment.getCourse() != null) {
            this.authorizationPolicyService.assertCourseAccess(assessment.getCourse().getCourseId(), email);
        }
        return this.proctoringPolicyRepository.findByAssessment_AssessmentId(assessmentId).orElse(this.buildDefaultPolicy());
    }

    @Transactional
    @PreAuthorize(value="hasAuthority('COURSE_EDIT')")
    /**
     * Applies a (possibly partial) {@link ProctoringPolicyRequest} onto a policy,
     * keeping every unspecified field at its current value. Shared by assessment
     * creation (the request's embedded {@code proctoringPolicy}) and the
     * instructor {@code PUT proctoring-policy} endpoint.
     */
    private void applyPolicyRequest(ProctoringPolicy policy, ProctoringPolicyRequest request) {
        if (request == null) return;
        if (request.getAiProctoring() != null) {
            policy.setAiProctoring(request.getAiProctoring());
        }
        if (request.getTabSwitchDetectionEnabled() != null) {
            policy.setTabSwitchDetectionEnabled(request.getTabSwitchDetectionEnabled());
        }
        if (request.getMultiTabDetectionEnabled() != null) {
            policy.setMultiTabDetectionEnabled(request.getMultiTabDetectionEnabled());
        }
        if (request.getTabSwitchLimit() != null) {
            policy.setTabSwitchLimit(Math.max(1, request.getTabSwitchLimit()));
        }
        if (request.getCopyPasteAllowed() != null) {
            policy.setCopyPasteAllowed(request.getCopyPasteAllowed());
        }
        if (request.getPasteInAnswersAllowed() != null) {
            policy.setPasteInAnswersAllowed(request.getPasteInAnswersAllowed());
        }
        if (request.getFullscreenRequired() != null) {
            policy.setFullscreenRequired(request.getFullscreenRequired());
        }
        if (request.getClipboardMonitoring() != null) {
            policy.setClipboardMonitoring(request.getClipboardMonitoring());
        }
        if (request.getRightClickDisabled() != null) {
            policy.setRightClickDisabled(request.getRightClickDisabled());
        }
        if (request.getKeyboardBlockingEnabled() != null) {
            policy.setKeyboardBlockingEnabled(request.getKeyboardBlockingEnabled());
        }
        if (request.getTextSelectionDisabled() != null) {
            policy.setTextSelectionDisabled(request.getTextSelectionDisabled());
        }
        if (request.getWebcamMonitoring() != null) {
            policy.setWebcamMonitoring(request.getWebcamMonitoring());
        }
        if (request.getScreenMonitoring() != null) {
            policy.setScreenMonitoring(request.getScreenMonitoring());
        }
        if (request.getFaceDetectionEnabled() != null) {
            policy.setFaceDetectionEnabled(request.getFaceDetectionEnabled());
        }
        if (request.getMultipleFaceDetection() != null) {
            policy.setMultipleFaceDetection(request.getMultipleFaceDetection());
        }
        if (request.getAudioMonitoring() != null) {
            policy.setAudioMonitoring(request.getAudioMonitoring());
        }
        if (request.getWarningThreshold() != null) {
            policy.setWarningThreshold(Math.max(1, request.getWarningThreshold()));
        }
        if (request.getAutoTerminate() != null) {
            policy.setAutoTerminate(request.getAutoTerminate());
        }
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
        if (request.getMicrophoneRequired() != null) {
            policy.setMicrophoneRequired(request.getMicrophoneRequired());
        }
        if (request.getFaceVisibilityCheck() != null) {
            policy.setFaceVisibilityCheck(request.getFaceVisibilityCheck());
        }
        if (request.getIdentityVerification() != null) {
            policy.setIdentityVerification(request.getIdentityVerification());
        }
        if (request.getProfilePhotoMatching() != null) {
            policy.setProfilePhotoMatching(request.getProfilePhotoMatching());
        }
        if (request.getPersonDetection() != null) {
            policy.setPersonDetection(request.getPersonDetection());
        }
        if (request.getMobilePhoneDetection() != null) {
            policy.setMobilePhoneDetection(request.getMobilePhoneDetection());
        }
        if (request.getProhibitedObjectDetection() != null) {
            policy.setProhibitedObjectDetection(request.getProhibitedObjectDetection());
        }
        if (request.getLookingAwayDetection() != null) {
            policy.setLookingAwayDetection(request.getLookingAwayDetection());
        }
        if (request.getBrowserFocusDetection() != null) {
            policy.setBrowserFocusDetection(request.getBrowserFocusDetection());
        }
        if (request.getScreenshotOnViolation() != null) {
            policy.setScreenshotOnViolation(request.getScreenshotOnViolation());
        }
        if (request.getRealTimeMonitoring() != null) {
            policy.setRealTimeMonitoring(request.getRealTimeMonitoring());
        }
        if (request.getLiveNotifications() != null) {
            policy.setLiveNotifications(request.getLiveNotifications());
        }
        if (request.getOptionalWebcamRequired() != null) {
            policy.setOptionalWebcamRequired(request.getOptionalWebcamRequired());
        }
        if (request.getOptionalScreenSharingRequired() != null) {
            policy.setOptionalScreenSharingRequired(request.getOptionalScreenSharingRequired());
        }
        if (request.getWebcamRequired() != null) {
            policy.setWebcamRequired(request.getWebcamRequired());
        }
        if (request.getScreenSharingRequired() != null) {
            policy.setScreenSharingRequired(request.getScreenSharingRequired());
        }
        if (request.getContinuousIdentityVerification() != null) {
            policy.setContinuousIdentityVerification(request.getContinuousIdentityVerification());
        }
        if (request.getCaptureEvidenceOnViolation() != null) {
            policy.setCaptureEvidenceOnViolation(request.getCaptureEvidenceOnViolation());
        }
        if (request.getAssessmentMonitoringEnabled() != null) {
            policy.setAssessmentMonitoringEnabled(request.getAssessmentMonitoringEnabled());
        }
        // Microphone capture and audio analysis require the AI engine, and a
        // non-AI exam must never hard-require a camera. But webcam monitoring
        // itself is fully supported without AI: the student's webcam frames are
        // streamed to the instructor's live monitor (never AI-analyzed), so an
        // instructor may deliberately enable it on a non-AI assessment. Keep
        // microphone/audio and the mandatory-camera flag off for non-AI, but let
        // webcamMonitoring / optionalWebcamRequired persist as configured.
        if (!Boolean.TRUE.equals(policy.getAiProctoring())) {
            policy.setWebcamRequired(false);
            policy.setMicrophoneRequired(false);
            policy.setAudioMonitoring(false);
        }
    }

    /**
     * Updates an assessment's proctoring policy.
     *
     * <p>Transactional on purpose: this writes the policy row AND syncs it onto
     * the live (non-terminal) proctoring sessions. Without a transaction the
     * policy save can commit while the session sync fails, leaving the policy
     * and the running sessions describing different things — silently changing
     * what the exam captures mid-attempt.
     */
    @Transactional
    public ProctoringPolicy updateProctoringPolicy(Long assessmentId, ProctoringPolicyRequest request, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = this.getAssessmentById(assessmentId);
        this.assertPolicyEditable(assessmentId);
        ProctoringPolicy policy = this.ensureDefaultProctoringPolicy(assessment);
        String beforeSnapshot = this.buildPolicySnapshotJson(policy);
        this.applyPolicyRequest(policy, request);
        policy.setPolicyVersion((policy.getPolicyVersion() == null ? 0 : policy.getPolicyVersion()) + 1);
        ProctoringPolicy savedPolicy = (ProctoringPolicy)this.proctoringPolicyRepository.save(policy);
        List<ProctoringSession> updatedSessions = this.syncPolicyToNonTerminalSessions(assessment, savedPolicy);
        this.publishPolicyUpdateEvents(assessment, savedPolicy, updatedSessions);
        this.auditLogService.logEvent(instructorEmail, assessment.getInstructor() == null ? null : assessment.getInstructor().getRole().name(), "PROCTORING_POLICY", String.valueOf(assessmentId), "POLICY_UPDATED", beforeSnapshot, this.buildPolicySnapshotJson(savedPolicy), null, null, "Policy change");
        return savedPolicy;
    }

    @Transactional
    @PreAuthorize(value="hasAuthority('COURSE_EDIT')")
    public ProctoringPolicy resetProctoringPolicy(Long assessmentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = this.getAssessmentById(assessmentId);
        this.assertPolicyEditable(assessmentId);
        ProctoringPolicy policy = this.ensureDefaultProctoringPolicy(assessment);
        String beforeSnapshot = this.buildPolicySnapshotJson(policy);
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
        policy.setHeartbeatTimeoutSeconds(45);
        policy.setDisconnectAutoSubmit(true);
        policy.setSingleDeviceLogin(true);
        policy.setQuestionRandomizationEnabled(true);
        policy.setOneQuestionAtATimeMode(false);
        policy.setNoBackNavigationEnabled(false);
        policy.setHiddenTestCasesEnabled(true);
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
        ProctoringPolicy savedPolicy = (ProctoringPolicy)this.proctoringPolicyRepository.save(policy);
        List<ProctoringSession> updatedSessions = this.syncPolicyToNonTerminalSessions(assessment, savedPolicy);
        this.publishPolicyUpdateEvents(assessment, savedPolicy, updatedSessions);
        this.auditLogService.logEvent(instructorEmail, assessment.getInstructor() == null ? null : assessment.getInstructor().getRole().name(), "PROCTORING_POLICY", String.valueOf(assessmentId), "POLICY_RESET", beforeSnapshot, this.buildPolicySnapshotJson(savedPolicy), null, null, "Policy reset");
        return savedPolicy;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> previewProctoringPolicy(Long assessmentId, String email) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        if (assessment.getCourse() != null) {
            this.authorizationPolicyService.assertCourseAccess(assessment.getCourse().getCourseId(), email);
        }
        ProctoringPolicy policy = this.proctoringPolicyRepository.findByAssessment_AssessmentId(assessmentId).orElse(this.buildDefaultPolicy());
        LinkedHashMap<String, Object> summary = new LinkedHashMap<String, Object>();
        summary.put(KEY_ASSESSMENT_ID, assessmentId);
        summary.put(KEY_POLICY_VERSION, policy.getPolicyVersion());
        summary.put(KEY_AI_PROCTORING, policy.getAiProctoring());
        LinkedHashMap<String, Object> securityControls = new LinkedHashMap<String, Object>();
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
        summary.put("aiMonitoring", Map.of(KEY_FACE_DETECTION, policy.getFaceDetectionEnabled(), KEY_MULTIPLE_FACE_DETECTION, policy.getMultipleFaceDetection(), KEY_AUDIO_MONITORING, policy.getAudioMonitoring()));
        summary.put("violationRules", Map.of(KEY_WARNING_THRESHOLD, policy.getWarningThreshold(), KEY_AUTO_TERMINATE, policy.getAutoTerminate(), KEY_MAX_VIOLATION_LIMIT, policy.getMaxViolationLimit()));
        summary.put("assessmentFlow", Map.of(KEY_QUESTION_RANDOMIZATION, policy.getQuestionRandomizationEnabled(), KEY_ONE_QUESTION_MODE, policy.getOneQuestionAtATimeMode(), KEY_NO_BACK_NAVIGATION, policy.getNoBackNavigationEnabled(), KEY_HIDDEN_TEST_CASES, policy.getHiddenTestCasesEnabled()));
        LinkedHashMap<String, Boolean> aiConfig = new LinkedHashMap<String, Boolean>();
        aiConfig.put(KEY_MICROPHONE_REQUIRED, policy.getMicrophoneRequired());
        aiConfig.put(KEY_FACE_VISIBILITY_CHECK, policy.getFaceVisibilityCheck());
        aiConfig.put(KEY_IDENTITY_VERIFICATION, policy.getIdentityVerification());
        aiConfig.put(KEY_PROFILE_PHOTO_MATCHING, policy.getProfilePhotoMatching());
        aiConfig.put(KEY_PERSON_DETECTION, policy.getPersonDetection());
        aiConfig.put(KEY_MOBILE_PHONE_DETECTION, policy.getMobilePhoneDetection());
        aiConfig.put(KEY_PROHIBITED_OBJECT_DETECTION, policy.getProhibitedObjectDetection());
        aiConfig.put(KEY_LOOKING_AWAY_DETECTION, policy.getLookingAwayDetection());
        aiConfig.put(KEY_BROWSER_FOCUS_DETECTION, policy.getBrowserFocusDetection());
        aiConfig.put(KEY_SCREENSHOT_ON_VIOLATION, policy.getScreenshotOnViolation());
        aiConfig.put(KEY_REAL_TIME_MONITORING, policy.getRealTimeMonitoring());
        aiConfig.put(KEY_LIVE_NOTIFICATIONS, policy.getLiveNotifications());
        aiConfig.put(KEY_CONTINUOUS_IDENTITY_VERIFICATION, policy.getContinuousIdentityVerification());
        aiConfig.put(KEY_CAPTURE_EVIDENCE_ON_VIOLATION, policy.getCaptureEvidenceOnViolation());
        summary.put("aiProctoringConfig", aiConfig);
        summary.put("nonAiProctoringConfig", Map.of(KEY_OPTIONAL_WEBCAM_REQUIRED, policy.getOptionalWebcamRequired(), KEY_OPTIONAL_SCREEN_SHARING_REQUIRED, policy.getOptionalScreenSharingRequired(), KEY_ASSESSMENT_MONITORING_ENABLED, policy.getAssessmentMonitoringEnabled()));
        summary.put("state", this.buildPolicyMutabilityState(assessmentId, policy));
        summary.put("updatedAt", policy.getUpdatedAt());
        return summary;
    }

    @Transactional(readOnly=true)
    public Map<String, Object> getProctoringPolicyState(Long assessmentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = this.getAssessmentById(assessmentId);
        ProctoringPolicy policy = this.ensureDefaultProctoringPolicy(assessment);
        return this.buildPolicyMutabilityState(assessmentId, policy);
    }

    private ProctoringPolicy ensureDefaultProctoringPolicy(Assessment assessment) {
        return this.proctoringPolicyRepository.findByAssessment_AssessmentId(assessment.getAssessmentId()).orElseGet(() -> {
            ProctoringPolicy policy = this.buildDefaultPolicy();
            policy.setAssessment(assessment);
            assessment.setProctoringPolicy(policy);
            return (ProctoringPolicy)this.proctoringPolicyRepository.save(policy);
        });
    }

    private ProctoringPolicy buildDefaultPolicy() {
        return ProctoringPolicy.builder().aiProctoring(true).tabSwitchDetectionEnabled(true).multiTabDetectionEnabled(true).tabSwitchLimit(2).copyPasteAllowed(false).pasteInAnswersAllowed(false).fullscreenRequired(true).clipboardMonitoring(true).rightClickDisabled(true).keyboardBlockingEnabled(true).textSelectionDisabled(true).webcamMonitoring(true).screenMonitoring(true).faceDetectionEnabled(true).multipleFaceDetection(true).audioMonitoring(true).warningThreshold(3).autoTerminate(true).maxViolationLimit(5).heartbeatTimeoutSeconds(45).disconnectAutoSubmit(true).singleDeviceLogin(true).questionRandomizationEnabled(true).oneQuestionAtATimeMode(false).noBackNavigationEnabled(false).hiddenTestCasesEnabled(true).microphoneRequired(false).faceVisibilityCheck(true).identityVerification(true).profilePhotoMatching(true).personDetection(true).mobilePhoneDetection(true).prohibitedObjectDetection(true).lookingAwayDetection(true).browserFocusDetection(true).screenshotOnViolation(true).realTimeMonitoring(true).liveNotifications(true).optionalWebcamRequired(false).optionalScreenSharingRequired(false).webcamRequired(true).screenSharingRequired(true).continuousIdentityVerification(true).captureEvidenceOnViolation(true).assessmentMonitoringEnabled(true).policyVersion(1).build();
    }

    private List<ProctoringSession> syncPolicyToNonTerminalSessions(Assessment assessment, ProctoringPolicy policy) {
        List<ProctoringSession.SessionStatus> syncStatuses = List.of(ProctoringSession.SessionStatus.APPROVED, ProctoringSession.SessionStatus.IN_PROGRESS, ProctoringSession.SessionStatus.RECONNECTED);
        List<ProctoringSession> sessions = this.proctoringSessionRepository.findByAssessment_AssessmentIdAndStatusInOrderByStartedAtDesc(assessment.getAssessmentId(), syncStatuses);
        if (sessions.isEmpty()) {
            return List.of();
        }
        String snapshotJson = this.buildPolicySnapshotJson(policy);
        Integer policyVersion = policy.getPolicyVersion();
        sessions.forEach(session -> {
            session.setPolicySnapshotJson(snapshotJson);
            session.setPolicyVersion(policyVersion);
        });
        return this.proctoringSessionRepository.saveAll(sessions);
    }

    private void publishPolicyUpdateEvents(Assessment assessment, ProctoringPolicy policy, List<ProctoringSession> updatedSessions) {
        LinkedHashMap<String, Object> policyPayload = new LinkedHashMap<String, Object>();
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
        policyPayload.put(KEY_QUESTION_RANDOMIZATION, Boolean.TRUE.equals(policy.getQuestionRandomizationEnabled()));
        policyPayload.put(KEY_ONE_QUESTION_MODE, Boolean.TRUE.equals(policy.getOneQuestionAtATimeMode()));
        policyPayload.put(KEY_NO_BACK_NAVIGATION, Boolean.TRUE.equals(policy.getNoBackNavigationEnabled()));
        policyPayload.put(KEY_HIDDEN_TEST_CASES, Boolean.TRUE.equals(policy.getHiddenTestCasesEnabled()));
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
        String aiEvent = Boolean.TRUE.equals(policy.getAiProctoring()) ? "AI_MONITORING_ENABLED" : "AI_MONITORING_DISABLED";
        LinkedHashMap<String, Object> assessmentEvent = new LinkedHashMap<String, Object>(policyPayload);
        assessmentEvent.put("event", aiEvent);
        assessmentEvent.put("eventType", aiEvent);
        assessmentEvent.put("policy", policyPayload);
        this.messagingTemplate.convertAndSend("/topic/proctoring/assessment/" + assessment.getAssessmentId() + "/alerts", assessmentEvent);
        if (updatedSessions == null || updatedSessions.isEmpty()) {
            return;
        }
        for (ProctoringSession session : updatedSessions) {
            LinkedHashMap<String, Object> sessionEvent = new LinkedHashMap<String, Object>(assessmentEvent);
            sessionEvent.put("sessionId", session.getSessionId());
            sessionEvent.put("studentId", session.getStudent() == null ? null : session.getStudent().getUserId());
            sessionEvent.put("studentName", session.getStudent() == null ? null : session.getStudent().getFullName());
            sessionEvent.put("status", session.getStatus() == null ? null : session.getStatus().name());
            this.messagingTemplate.convertAndSend("/topic/proctoring/session/" + session.getSessionId() + "/status", sessionEvent);
        }
    }

    private String buildPolicySnapshotJson(ProctoringPolicy policy) {
        LinkedHashMap<String, Object> snapshot = new LinkedHashMap<String, Object>();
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
            return this.objectMapper.writeValueAsString(snapshot);
        }
        catch (JsonProcessingException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to build policy snapshot");
        }
    }

    private Map<String, Object> buildPolicyMutabilityState(Long assessmentId, ProctoringPolicy policy) {
        boolean hasActiveSession = this.hasPolicyLockingSession(assessmentId);
        boolean editable = !hasActiveSession;
        LinkedHashMap<String, Object> state = new LinkedHashMap<String, Object>();
        state.put(KEY_ASSESSMENT_ID, assessmentId);
        state.put("editable", editable);
        state.put("status", editable ? "EDITABLE" : "LOCKED");
        state.put("activeSessionInProgress", hasActiveSession);
        state.put("message", editable ? "Policy can be updated until an exam session starts." : "Policy updates are locked while sessions are active for this assessment.");
        if (policy != null) {
            state.put(KEY_POLICY_VERSION, policy.getPolicyVersion());
            state.put("updatedAt", policy.getUpdatedAt());
        }
        return state;
    }

    private boolean hasPolicyLockingSession(Long assessmentId) {
        return this.proctoringSessionRepository.existsByAssessment_AssessmentIdAndStatusIn(assessmentId, POLICY_LOCK_STATUSES);
    }

    private void assertPolicyEditable(Long assessmentId) {
        if (this.hasPolicyLockingSession(assessmentId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Policy updates are locked while sessions are active for this assessment");
        }
    }

    private AssessmentCodeRunResponse executeAgainstTestCases(String sourceCode, String language, List<AssessmentTestCase> testCases, boolean includeHidden, Integer userId) {
        ArrayList<AssessmentCodeRunResponse.TestCaseResult> results = new ArrayList<AssessmentCodeRunResponse.TestCaseResult>();
        int passed = 0;
        String lastOutput = "";
        String lastError = "";
        String maxCpuTime = null;
        String maxMemory = null;
        int maxTests = this.maxTestsPerExecution > 0 ? this.maxTestsPerExecution : testCases.size();
        int executed = 0;
        for (AssessmentTestCase tc : testCases) {
            if (executed >= maxTests) {
                AssessmentCodeRunResponse.TestCaseResult skippedRes = AssessmentCodeRunResponse.TestCaseResult.builder().testCaseId(tc.getTestCaseId()).testCaseOrder(tc.getTestCaseOrder()).isHidden(tc.getIsHidden()).passed(false).skipped(true).expectedOutput(Boolean.TRUE.equals(tc.getIsHidden()) ? "Hidden" : tc.getExpectedOutput()).actualOutput("").build();
                results.add(skippedRes);
                continue;
            }
            ++executed;
            CodeExecutionRequest execReq = new CodeExecutionRequest();
            execReq.setSourceCode(sourceCode);
            execReq.setLanguage(language);
            execReq.setStdin(tc.getInput());
            // STU-020: thread the real student id into Judge0 so the per-user
            // execution rate limit applies to the exam run/submit path too
            // (passing null here silently bypassed Judge0Service's gate).
            CodeExecutionResponse execResp = this.judge0Service.executeCode(execReq, userId);
            String actualOutput = execResp.getOutput() != null ? execResp.getOutput().trim() : "";
            String expectedOutput = tc.getExpectedOutput() != null ? tc.getExpectedOutput().trim() : "";
            boolean testPassed = actualOutput.equals(expectedOutput);
            if (testPassed) {
                ++passed;
            }
            lastOutput = actualOutput;
            if (execResp.getError() != null) {
                lastError = execResp.getError();
            }
            maxCpuTime = this.pickMaxNumeric(maxCpuTime, execResp.getCpuTime());
            maxMemory = this.pickMaxNumeric(maxMemory, execResp.getMemory());
            AssessmentCodeRunResponse.TestCaseResult tcResult = AssessmentCodeRunResponse.TestCaseResult.builder().testCaseId(tc.getTestCaseId()).testCaseOrder(tc.getTestCaseOrder()).isHidden(tc.getIsHidden()).passed(testPassed).skipped(false).expectedOutput(Boolean.TRUE.equals(tc.getIsHidden()) ? "Hidden" : expectedOutput).actualOutput(actualOutput).cpuTime(execResp.getCpuTime()).memory(execResp.getMemory()).build();
            results.add(tcResult);
        }
        int evaluated = executed;
        String status;
        if (evaluated > 0 && passed == evaluated) {
            status = "PASSED";
        } else if (passed > 0) {
            status = "PARTIAL";
        } else if (!lastError.isEmpty() && evaluated > 0) {
            status = "ERROR";
        } else {
            status = "FAILED";
        }
        double score = evaluated > 0 ? (double)passed / (double)evaluated * 100.0 : 0.0;
        return AssessmentCodeRunResponse.builder().totalTests(testCases.size()).passedTests(passed).score(score).status(status).testResults(results).output(lastOutput).error(lastError.isEmpty() ? null : lastError).cpuTime(maxCpuTime).memory(maxMemory).build();
    }

    private String pickMaxNumeric(String current, String candidate) {
        if (candidate == null || candidate.isBlank()) {
            return current;
        }
        if (current == null || current.isBlank()) {
            return candidate;
        }
        try {
            double cur = Double.parseDouble(current.trim());
            double cand = Double.parseDouble(candidate.trim());
            return cand > cur ? candidate : current;
        }
        catch (NumberFormatException e) {
            return current;
        }
    }


    static double percentageOf(Double obtained, Double max) {
        if (max == null || max.doubleValue() <= 0.0 || obtained == null) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(100.0, obtained.doubleValue() / max.doubleValue() * 100.0));
    }

    private AssessmentSubmission.SubmissionStatus determineStatus(AssessmentSubmission submission) {
        int totalTestCases = submission.getTotalTestCases() != null ? submission.getTotalTestCases() : 0;
        int totalPassed = submission.getTotalPassed() != null ? submission.getTotalPassed() : 0;
        if (totalTestCases <= 0) {
            return AssessmentSubmission.SubmissionStatus.FAILED;
        }
        if (totalPassed == totalTestCases) {
            return AssessmentSubmission.SubmissionStatus.PASSED;
        }
        if (totalPassed > 0) {
            return AssessmentSubmission.SubmissionStatus.PARTIAL;
        }
        return AssessmentSubmission.SubmissionStatus.FAILED;
    }

    private void enforceSlotTimeOrProctoring(Assessment assessment, Integer userId) {
        this.enforceSlotTimeOrProctoring(assessment, userId, 0L, true);
    }

    private void enforceSlotTimeOrProctoring(Assessment assessment, Integer userId, long graceSeconds) {
        // Finish/submit path (graceSeconds > 0). Attendance is deliberately NOT re-checked:
        // attendance gates LAUNCH, not completion. By the time a student submits they are
        // already inside the exam, and if an instructor flips them to ABSENT mid-exam — a
        // mis-click, or a student who stepped out and returned — blocking the submit would
        // strand the attempt and destroy work the student actually did. Reverting an
        // attendance mark is the instructor's job, not a reason to lose an attempt.
        this.enforceSlotTimeOrProctoring(assessment, userId, graceSeconds, false);
    }

    /**
     * The single gate in front of every content operation on an assessment: a live booking,
     * an instructor-marked PRESENT, and an open slot window.
     *
     * <p>The attendance check lives here rather than at each call site on purpose. This
     * method is already the choke point for reading questions, running code, saving every
     * answer type, and submitting — so putting the check inside it means a NEW content
     * endpoint cannot accidentally ship without the gate. Adding the check at six
     * individual call sites would instead make "did we remember all six?" a permanent
     * review question, and the sixth omission would be an unanswerable exam.</p>
     *
     * <p>Order matters: booking, then attendance, then the time window. An ABSENT student
     * gets the actionable "wait to be marked Present" message rather than a clock message,
     * because the attendance mark is the thing they are actually waiting on.</p>
     *
     * @param requirePresent false only for the finish/submit path — see the overload above
     */
    private void enforceSlotTimeOrProctoring(Assessment assessment, Integer userId, long graceSeconds,
                                            boolean requirePresent) {
        // Find the active student booking for this assessment via the new booking system.
        StudentBooking booking = this.studentBookingRepository
                .findActiveBooking(userId, assessment.getAssessmentId())
                .stream().findFirst().orElse(null);

        if (booking == null || booking.getSlot() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "No active booking for this assessment. Please book a slot first.");
        }

        // Instructor-marked attendance. Server-side and fail-closed: hiding the "Launch
        // Assessment" button in the UI is a courtesy, this is the gate.
        if (requirePresent) {
            this.assessmentAttendanceService.assertPresentForLaunch(booking);
        }

        BookingSlot slot = booking.getSlot();

        // Assessment must not begin before its permitted start time (server-authoritative, IST).
        // Mirrors ProctoringService.startProctoringSession so no content/operation can be
        // opened inside a future booking window.
        LocalDateTime slotStart = slot.getStartDateTime();
        if (AssessmentSlotTimeUtil.nowDateTime().isBefore(slotStart)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only start the exam after the booking window opens at " + slotStart
                            + ". Current time: " + AssessmentSlotTimeUtil.nowDateTime());
        }

        // Determine the effective deadline for this attempt.
        AssessmentAttempt attempt = this.resolveStartableAttempt(assessment.getAssessmentId(), userId, null);
        LocalDateTime effectiveDeadline = null;
        if (attempt != null && attempt.getEffectiveDeadlineAt() != null) {
            effectiveDeadline = attempt.getEffectiveDeadlineAt();
        }

        // Fall back to booking slot end time if no extended deadline.
        if (effectiveDeadline == null) {
            effectiveDeadline = slot.getEndDateTime();
        }

        // Check if the effective deadline has passed (with grace period).
        if (effectiveDeadline != null && AssessmentSlotTimeUtil.nowDateTime().isAfter(effectiveDeadline.plusSeconds(graceSeconds))) {
            // Mark booking as COMPLETED only when using the original slot deadline.
            if (attempt == null || attempt.getEffectiveDeadlineAt() == null) {
                booking.setStatus(StudentBooking.BookingStatus.COMPLETED);
                booking.setUpdatedAt(AssessmentSlotTimeUtil.nowDateTime());
                this.studentBookingRepository.save(booking);
            }
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Exam time has ended. Submission is closed.");
        }
    }

    private void validateCompilersWithinType(AssessmentType type, String allowedCompilers) {
        if (type == null || type.getAllowedCompilerList().isEmpty() || allowedCompilers == null || allowedCompilers.isBlank()) {
            return;
        }
        List<String> permitted = type.getAllowedCompilerList();
        List<String> chosen = Arrays.stream(allowedCompilers.split(",")).map(s -> s.trim()).filter(s -> !s.isEmpty()).collect(Collectors.toList());
        for (String c : chosen) {
            if (permitted.contains(c.toLowerCase())) continue;
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Compiler not permitted for this assessment type (configured by Admin): " + c);
        }
    }
}
