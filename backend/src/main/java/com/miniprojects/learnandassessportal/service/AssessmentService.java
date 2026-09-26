package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.AssessmentCodeRunResponse;
import com.miniprojects.learnandassessportal.dto.AssessmentCodeSubmitRequest;
import com.miniprojects.learnandassessportal.dto.AssessmentQuestionRequest;
import com.miniprojects.learnandassessportal.dto.AssessmentReportResponse;
import com.miniprojects.learnandassessportal.dto.QuestionAnalysisResponse;
import com.miniprojects.learnandassessportal.dto.AssessmentResultResponse;
import com.miniprojects.learnandassessportal.dto.QuestionResponse;
import com.miniprojects.learnandassessportal.dto.AssessmentResultSettingsRequest;
import com.miniprojects.learnandassessportal.dto.AssessmentResultSettingsResponse;
import com.miniprojects.learnandassessportal.dto.CodeExecutionRequest;
import com.miniprojects.learnandassessportal.dto.CodeExecutionResponse;
import com.miniprojects.learnandassessportal.dto.CreateAssessmentRequest;
import com.miniprojects.learnandassessportal.dto.ProctoringDetailsDto;
import com.miniprojects.learnandassessportal.dto.ProctoringPolicyRequest;
import com.miniprojects.learnandassessportal.dto.ReviewableSubmissionResponse;
import com.miniprojects.learnandassessportal.dto.StudentResultStatusResponse;
import com.miniprojects.learnandassessportal.dto.TestCaseRequest;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.AssessmentSubmission;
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
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotEligibilityRepository;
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
import lombok.RequiredArgsConstructor;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import com.miniprojects.learnandassessportal.service.AuditLogService;
import com.miniprojects.learnandassessportal.service.Judge0Service;
import com.miniprojects.learnandassessportal.service.ProctoringService;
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
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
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
    private static final ConcurrentHashMap<String, Object> FINISH_LOCKS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Object> SUBMIT_LOCKS = new ConcurrentHashMap<>();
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
    private final AllocationEligibilityRepository allocationEligibilityRepository;
    private final BookingSlotEligibilityRepository bookingSlotEligibilityRepository;
    private static final List<ProctoringSession.SessionStatus> POLICY_LOCK_STATUSES = List.of(ProctoringSession.SessionStatus.PENDING_APPROVAL, ProctoringSession.SessionStatus.APPROVED, ProctoringSession.SessionStatus.IN_PROGRESS, ProctoringSession.SessionStatus.RECONNECTED);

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
        Course course = (Course)this.courseRepository.findById(request.getCourseId()).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, "Course not found"));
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
        if (request.getCategoryId() != null && !(category = (AssessmentCategory)this.categoryRepository.findById(request.getCategoryId()).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, "Category not found"))).getEnabled().booleanValue()) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Category is disabled");
        }
        AssessmentType type = null;
        if (request.getTypeId() != null) {
            type = (AssessmentType)this.typeRepository.findById(request.getTypeId()).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, "Type not found"));
            if (!type.getEnabled().booleanValue()) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Type is disabled");
            }
            if (category != null && !type.getCategory().getCategoryId().equals(category.getCategoryId())) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Type does not belong to the selected category");
            }
            if (instructor.getRole() != User.Role.ADMIN && !this.instructorTypeAssignmentRepository.existsByUser_UserIdAndType_TypeId(instructor.getUserId(), type.getTypeId())) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "You are not permitted to create assessments of this type. Contact your administrator.");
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

    @Transactional(readOnly=true)
    public Assessment getAssessmentById(Long assessmentId) {
        return (Assessment)this.assessmentRepository.findById(assessmentId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, "Assessment not found"));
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
 
                copy.setMarks(q.getMarks());               ArrayList<AssessmentTestCase> visible = new ArrayList<AssessmentTestCase>();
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
                        .build());
            }
        }
        Assessment copy = Assessment.builder().assessmentId(a.getAssessmentId()).title(a.getTitle()).description(a.getDescription()).course(a.getCourse()).level(a.getLevel()).instructor(a.getInstructor()).category(a.getCategory()).type(a.getType()).allowedCompilers(a.getAllowedCompilers()).scheduledAt(a.getScheduledAt()).durationMinutes(a.getDurationMinutes()).venue(a.getVenue()).status(a.getStatus()).createdAt(a.getCreatedAt()).proctoringPolicy(a.getProctoringPolicy()).passMarks(a.getPassMarks()).negativeMarking(a.getNegativeMarking()).questionCount(a.getQuestionCount()).attemptLimit(a.getAttemptLimit()).resultVisibility(a.getResultVisibility()).marksPerQuestion(a.getMarksPerQuestion()).partialCredit(a.getPartialCredit()).questions(sanitized).sections(sectionsCopy).build();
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
        Course course = (Course)this.courseRepository.findById(courseId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, "Course not found"));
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
        this.executionJobRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.timeExtensionRepository.deleteByAttempt_Assessment_AssessmentId(assessmentId);
        this.proctoringViolationRepository.deleteBySession_Assessment_AssessmentId(assessmentId);
        this.proctoringSessionRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.testCaseRepository.deleteByQuestion_Assessment_AssessmentId(assessmentId);
        this.submissionRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.questionRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.assessmentSectionRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.allocationEligibilityRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.bookingSlotEligibilityRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.proctoringPolicyRepository.deleteByAssessment_AssessmentId(assessmentId);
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
        }
        Assessment assessment = this.getAssessmentById(assessmentId);
        User caller = this.authorizationPolicyService.requireUser(instructorEmail);
        if (caller.getRole() != User.Role.ADMIN && (request.getCategoryId() != null || request.getTypeId() != null)) {
            boolean typeChanged = request.getTypeId() != null && (assessment.getType() == null || !assessment.getType().getTypeId().equals(request.getTypeId()));
            boolean categoryChanged = request.getCategoryId() != null && (assessment.getCategory() == null || !assessment.getCategory().getCategoryId().equals(request.getCategoryId()));
            if (categoryChanged || typeChanged) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "Only administrators can change the assessment category and subtype. Contact your administrator.");
            }
        }
        if (request.getTitle() != null) {
            assessment.setTitle(request.getTitle());
        }
        if (request.getDescription() != null) {
            assessment.setDescription(request.getDescription());
        }
        if (request.getCategoryId() != null) {
            AssessmentCategory category = (AssessmentCategory)this.categoryRepository.findById(request.getCategoryId()).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, "Category not found"));
            if (!category.getEnabled().booleanValue()) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Category is disabled");
            }
            assessment.setCategory(category);
        }
        if (request.getTypeId() != null) {
            AssessmentType type = (AssessmentType)this.typeRepository.findById(request.getTypeId()).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, "Type not found"));
            if (!type.getEnabled().booleanValue()) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Type is disabled");
            }
            if (assessment.getCategory() != null && !type.getCategory().getCategoryId().equals(assessment.getCategory().getCategoryId())) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Type does not belong to the selected category");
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
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Negative marking must be between 0 and 100");
            }
            assessment.setNegativeMarking(request.getNegativeMarking());
        }
        if (request.getQuestionCount() != null) {
            if (request.getQuestionCount() < 1) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Question count must be at least 1");
            }
            assessment.setQuestionCount(request.getQuestionCount());
        }
        if (request.getAttemptLimit() != null) {
            assessment.setAttemptLimit(request.getAttemptLimit());
        }
        if (request.getResultVisibility() != null) {
            assessment.setResultVisibility(this.parseResultVisibility(request.getResultVisibility()));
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
        String kind = this.determineAssessmentKind(assessment);
        boolean typed = assessment.getCategory() != null || assessment.getType() != null;
        boolean hasOptions = qReq.getOptions() != null && !qReq.getOptions().isEmpty();
        boolean hasAnswer = qReq.getCorrectAnswer() != null && !qReq.getCorrectAnswer().isBlank();
        boolean hasTestCases = qReq.getTestCases() != null && !qReq.getTestCases().isEmpty();

        // Resolve questionType: explicit > derived from multipleAnswer + options
        AssessmentQuestion.QuestionType resolvedType = null;
        if (qReq.getQuestionType() != null && !qReq.getQuestionType().isBlank()) {
            try {
                resolvedType = AssessmentQuestion.QuestionType.valueOf(qReq.getQuestionType().trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Invalid question type: " + qReq.getQuestionType());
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
                        throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "A Fill-in-the-Blank question requires a correct answer");
                    }
                } else {
                    // SINGLE_ANSWER / MULTIPLE_ANSWER: requires ≥2 options + correctAnswer
                    if (qReq.getOptions() == null || qReq.getOptions().size() < 2) {
                        throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "A Multiple Choice assessment requires questions with at least two options");
                    }
                    if (!hasAnswer) {
                        throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "A Multiple Choice assessment requires a correct answer to be set for each question");
                    }
                }
            } else if ("linux".equals(kind)) {
                if (hasOptions) {
                    throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Script (Linux) questions do not use options — this is not a multiple choice assessment");
                }
                if (hasAnswer) {
                    throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Script (Linux) questions do not use a correct answer field");
                }
                if (hasTestCases && qReq.getTestCases().stream().anyMatch(tc -> tc.getInput() == null || tc.getInput().isBlank())) {
                    throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Script (Linux) questions require a check command for each test case");
                }
            } else {
                if (hasOptions) {
                    throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "A Coding assessment requires coding questions — multiple choice options are not supported here");
                }
                if (hasAnswer) {
                    throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "A Coding assessment does not support the multiple choice 'correct answer' field");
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
        AssessmentSection linkedSection = this.resolveTargetSection(assessment, qReq.getSectionId(), qReq.getSectionName());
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
        AssessmentQuestion question = (AssessmentQuestion)this.questionRepository.findById(questionId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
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
            snap.put("marks", q.getMarks());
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

    /** Difficulty name of a submission's question, falling back to the detached snapshot. */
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
        AssessmentQuestion question = (AssessmentQuestion)this.questionRepository.findById(questionId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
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
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Invalid question type: " + request.getQuestionType());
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
        String updateKind = this.determineAssessmentKind(question.getAssessment());
        boolean updateTyped = question.getAssessment().getCategory() != null || question.getAssessment().getType() != null;
        List<String> updateOptions = request.getOptions() != null ? request.getOptions() : List.of();
        boolean updateHasOptions = updateOptions != null && !updateOptions.isEmpty();
        boolean updateHasAnswer = request.getCorrectAnswer() != null && !request.getCorrectAnswer().isBlank();
        if (updateTyped) {
            if ("mcq".equals(updateKind)) {
                AssessmentQuestion.QuestionType updateResolvedType = question.getQuestionType();
                if (updateResolvedType == AssessmentQuestion.QuestionType.FILL_BLANK) {
                    // FILL_BLANK: correctAnswer is required, options are not needed
                } else {
                    if (updateHasOptions && updateOptions.size() < 2) {
                        throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "A Multiple Choice assessment requires questions with at least two options");
                    }
                }
            } else if ("linux".equals(updateKind)) {
                if (updateHasOptions) {
                    throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Script (Linux) questions do not use options — this is not a multiple choice assessment");
                }
                if (updateHasAnswer) {
                    throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Script (Linux) questions do not use a correct answer field");
                }
            } else if (updateHasOptions) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "A Coding assessment requires coding questions — multiple choice options are not supported here");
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
        if (request.getTestCases() != null && !"linux".equals(this.determineAssessmentKind(saved.getAssessment()))) {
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
        return this.getAssignedQuestions(assessmentId, userId).stream().map(this::toStudentSafeQuestion).toList();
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
        if (attempt.getStatus() == AssessmentAttempt.AttemptStatus.ELIGIBLE) {
            attempt.setStatus(AssessmentAttempt.AttemptStatus.STARTED);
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
            List<Long> ids = draw.stream().map(q -> q.getQuestionId()).toList();
            attempt.setQuestionSetJson(this.objectMapper.writeValueAsString(ids));
            this.attemptRepository.save(attempt);
        } catch (Exception ex) {
            // A frozen-set failure must never break the exam — the fallback keeps the
            // live deterministic draw for the remainder of this request.
            log.warn("Could not freeze question set for attempt {}: {}", attempt.getAttemptId(), ex.toString());
        }
    }

    private List<Long> parseFrozenQuestionIds(String json) {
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
        return questions.stream().anyMatch(q ->
                (q.getOptionsJson() != null && !q.getOptionsJson().isBlank())
                || Boolean.TRUE.equals(q.getMultipleAnswer())
                || q.getQuestionType() == AssessmentQuestion.QuestionType.FILL_BLANK);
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

    private AssessmentQuestion toStudentSafeQuestion(AssessmentQuestion question) {
        List<AssessmentTestCase> visibleCases = this.testCaseRepository.findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(question.getQuestionId(), false).stream().map(tc -> AssessmentTestCase.builder().testCaseId(tc.getTestCaseId()).input(tc.getInput()).expectedOutput(tc.getExpectedOutput()).isHidden(false).testCaseOrder(tc.getTestCaseOrder()).build()).toList();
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
        safeQuestion.setOptionsJson(question.getOptionsJson());
        safeQuestion.setCorrectAnswer(null);
        safeQuestion.setSectionName(effectiveSectionName(question));
        safeQuestion.setMultipleAnswer(question.getMultipleAnswer());
        safeQuestion.setQuestionType(question.getQuestionType());
        safeQuestion.setMarks(question.getMarks());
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
        // Register this attempt against the (student, level) cycle counters (V062).
        // Whether the attempt was created here (lazy claim, legacy bookings) we must
        // only reach this code when no attempt exists, so no double increment.
        int attemptCycle = levelProgressionServiceProvider.getObject().registerAssessmentAttempt(
                student.getUserId(),
                assessment.getLevel() != null ? assessment.getLevel().getLevelId() : null);
        LocalDateTime deadline = (booking.getSlot() != null) ? booking.getSlot().getEndDateTime() : null;
        // V066: snapshot the slot window on the attempt (see BookingEngine) so the report
        // timeline stays correct after the booking row is removed by retention/cascades.
        LocalDateTime slotStart = (booking.getSlot() != null) ? booking.getSlot().getStartDateTime() : null;
        AssessmentAttempt attempt = AssessmentAttempt.builder()
                .assessment(assessment)
                .student(student)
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
                    ProctoringSession.SessionStatus.PENDING_APPROVAL,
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
                        ProctoringSession.SessionStatus.PENDING_APPROVAL,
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
        if (!"linux".equals(this.determineAssessmentKind(assessment))) return false;
        Long assessmentId = assessment.getAssessmentId();
        Integer userId = student.getUserId();
        List<AssessmentQuestion> ordered = this.orderBySection(this.questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(assessmentId));
        if (ordered.isEmpty()) return false;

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
        double marks = question.getMarks() != null && question.getMarks() > 0 ? question.getMarks().doubleValue() : 1.0;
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
        for (AssessmentSubmission sub : latestPerQuestion.values()) {
            // Detached answers (their question was deleted) cannot be re-scored —
            // skip them so scoring never dereferences a null question.
            if (sub.getQuestion() == null) continue;
            if (!"mcq".equalsIgnoreCase(sub.getLanguage())) continue;
            AssessmentQuestion question = this.questionRepository.findById(sub.getQuestion().getQuestionId()).orElse(null);
            String studentAnswer = sub.getSourceCode() != null ? sub.getSourceCode().trim() : "";
            boolean isCorrect = question != null && this.isMcqAnswerCorrect(question, studentAnswer);
            // Negative marking (instructor-configured, 0-100): a WRONG MCQ answer
            // deducts that % of the question's marks instead of scoring 0.
            double negativeMarking = 0.0;
            Assessment scoringAssessment = this.getAssessmentById(assessmentId);
            if (scoringAssessment.getNegativeMarking() != null) {
                negativeMarking = Math.max(0.0, Math.min(100.0, scoringAssessment.getNegativeMarking().doubleValue()));
            }
            sub.setScore(isCorrect ? 100.0 : -negativeMarking);
            sub.setTotalTestCases(1);
            sub.setTotalPassed(isCorrect ? 1 : 0);
            sub.setVisibleTestsPassed(isCorrect ? 1 : 0);
            sub.setHiddenTestsPassed(0);
            sub.setStatus(isCorrect ? AssessmentSubmission.SubmissionStatus.PASSED : AssessmentSubmission.SubmissionStatus.FAILED);
            sub.setOutput(isCorrect ? "Correct" : "Incorrect");
            this.submissionRepository.save(sub);
        }
        double totalScore = 0.0;
        double scorable = 0.0;
        for (AssessmentSubmission sub : latestPerQuestion.values()) {
            if ("script".equalsIgnoreCase(sub.getLanguage()) && sub.getStatus() == AssessmentSubmission.SubmissionStatus.PENDING) {
                // Script (Linux) answer was not auto-evaluated (no check command /
                // container unavailable) — needs manual/instructor review. Excluded
                // from the pass percentage.
                continue;
            }
            // Detached answers (their question was deleted) are excluded from the
            // score denominator too — they can no longer be fairly scored.
            if (sub.getQuestion() == null) continue;
            AssessmentQuestion weightQ = this.questionRepository.findById(sub.getQuestion().getQuestionId()).orElse(null);
            double marks = weightQ != null && weightQ.getMarks() != null && weightQ.getMarks() > 0 ? weightQ.getMarks().doubleValue() : 1.0;
            double subScore = sub.getScore() != null ? sub.getScore().doubleValue() : 0.0;
            // Raw-marks model: the per-question score is stored as a percentage-like
            // value (100.0 for a correct answer, -negativeMarking for a wrong MCQ, or
            // the test-case % for coding). Converting it into that question's marks:
            //   correct  -> +marks        ; wrong MCQ -> -negativeMarking% of marks
            //   coding   -> passed% of marks (partial credit)
            totalScore += (subScore / 100.0) * marks;
            scorable += marks;
        }
        // Count unanswered MCQ/coding questions as 0 marks. Previously the denominator
        // only covered questions with an existing submission, so a student could answer
        // one easy MCQ/coding question and still hit 100%. The Linux marked-sheet path
        // already upserts every question (see evaluateLinuxMarkedSheet), so only
        // MCQ/coding need the unanswered questions added here.
        String kind = this.determineAssessmentKind(this.getAssessmentById(assessmentId));
        if (!"linux".equals(kind)) {
            for (AssessmentQuestion q : this.assignedQuestionsForAttempt(this.getAssessmentById(assessmentId), attempt)) {
                if (latestPerQuestion.containsKey(q.getQuestionId())) continue;
                double marks = q.getMarks() != null && q.getMarks() > 0 ? q.getMarks().doubleValue() : 1.0;
                scorable += marks;
            }
        }
        return new ScoredSubmissions(totalScore, scorable);
    }

    private static final class ScoredSubmissions {
        final double totalScore;
        final double scorable;

        ScoredSubmissions(double totalScore, double scorable) {
            this.totalScore = totalScore;
            this.scorable = scorable;
        }
    }

    public AssessmentCodeRunResponse runCode(AssessmentCodeSubmitRequest request) {
        if (request.getAssessmentId() == null) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "assessmentId is required to run code");
        }
        Assessment assessment = this.getAssessmentById(request.getAssessmentId());
        AssessmentQuestion question = (AssessmentQuestion)this.questionRepository.findById(request.getQuestionId()).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
        boolean belongs = question.getAssessment() != null && question.getAssessment().getAssessmentId().equals(request.getAssessmentId());
        if (!belongs) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "The question does not belong to the given assessment");
        }
        String runKind = this.determineAssessmentKind(assessment);
        if (!"coding".equals(runKind)) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "This assessment does not use a code editor — code run is not available");
        }
        if (!assessment.isCompilerAllowedStrict(request.getLanguage())) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "The selected compiler is not allowed for this assessment");
        }
        if (request.getUserId() != null) {
            this.enforceSlotTimeOrProctoring(assessment, request.getUserId());
        }
        List<AssessmentTestCase> visibleTests = this.testCaseRepository.findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(question.getQuestionId(), false);
        return this.executeAgainstTestCases(request.getSourceCode(), request.getLanguage(), visibleTests, false);
    }

    public String saveMcqAnswer(Long assessmentId, Long questionId, Integer userId, String selectedOption) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        AssessmentQuestion question = (AssessmentQuestion)this.questionRepository.findById(questionId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
        if (question.getAssessment() == null || !question.getAssessment().getAssessmentId().equals(assessmentId)) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "The question does not belong to the given assessment");
        }
        this.requireAnswerableAsMcq(question);
        User student = (User)this.userRepository.findById(userId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));
        if (!this.courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(assessment.getCourse().getCourseId(), student.getUserId())) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "Not enrolled in this course");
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
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT,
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
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST,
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
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST,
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
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Invalid answer format for this multiple-choice question");
            }
        } else {
            valid = options.contains(sel.toLowerCase());
        }
        if (!valid) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "The selected option is not one of this question's options");
        }
    }

    public String saveScriptAnswer(Long assessmentId, Long questionId, Integer userId, String script) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        AssessmentQuestion question = (AssessmentQuestion)this.questionRepository.findById(questionId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
        if (question.getAssessment() == null || !question.getAssessment().getAssessmentId().equals(assessmentId)) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "The question does not belong to the given assessment");
        }
        this.requireAnswerableAsScript(question);
        User student = (User)this.userRepository.findById(userId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));
        if (!this.courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(assessment.getCourse().getCourseId(), student.getUserId())) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "Not enrolled in this course");
        }
        this.enforceSlotTimeOrProctoring(assessment, student.getUserId());
        // Explicitly reject submissions to already-submitted/evaluating attempts.
        AssessmentAttempt latestScriptAttempt = this.attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId)
                .orElse(null);
        if (latestScriptAttempt != null
                && (latestScriptAttempt.getStatus() == AssessmentAttempt.AttemptStatus.SUBMITTED
                    || latestScriptAttempt.getStatus() == AssessmentAttempt.AttemptStatus.EVALUATING)) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT,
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
                this.userRepository.findById(userId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND)),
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
        if (!"linux".equals(this.determineAssessmentKind(assessment))) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "This assessment does not use a Linux environment");
        }
        User student = this.userRepository.findById(userId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));
        if (assessment.getCourse() != null && !this.courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(assessment.getCourse().getCourseId(), student.getUserId())) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "Not enrolled in this course");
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
            int marks = q.getMarks() != null && q.getMarks() > 0 ? q.getMarks() : 1;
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
        Object object = SUBMIT_LOCKS.computeIfAbsent(request.getAssessmentId() + ":" + request.getQuestionId() + ":" + request.getUserId(), k -> new Object());
        synchronized (object) {
            Assessment assessment = this.getAssessmentById(request.getAssessmentId());
            AssessmentQuestion question = (AssessmentQuestion)this.questionRepository.findById(request.getQuestionId()).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
            if (question.getAssessment() == null || !question.getAssessment().getAssessmentId().equals(request.getAssessmentId())) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "The question does not belong to the given assessment");
            }
            User student = (User)this.userRepository.findById(request.getUserId()).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));
            if (!this.courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(assessment.getCourse().getCourseId(), student.getUserId())) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "Not enrolled in this course");
            }
            this.enforceSlotTimeOrProctoring(assessment, student.getUserId());
            // Explicitly reject submissions to already-submitted/evaluating attempts.
            AssessmentAttempt latestAttemptForCheck = this.attemptRepository
                    .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                            assessment.getAssessmentId(), student.getUserId())
                    .orElse(null);
            if (latestAttemptForCheck != null
                    && (latestAttemptForCheck.getStatus() == AssessmentAttempt.AttemptStatus.SUBMITTED
                        || latestAttemptForCheck.getStatus() == AssessmentAttempt.AttemptStatus.EVALUATING)) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT,
                    "Your attempt has already been submitted and is being evaluated. No further submissions are allowed.");
            }
            String submitKind = this.determineAssessmentKind(assessment);
            if (!"coding".equals(submitKind)) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "This assessment does not use a code editor — code submission is not available");
            }
            if (!assessment.isCompilerAllowedStrict(request.getLanguage())) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "The selected compiler is not allowed for this assessment");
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
            if ("mcq".equalsIgnoreCase(request.getLanguage()) || question.getCorrectAnswer() != null && !question.getCorrectAnswer().isBlank()) {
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
                AssessmentCodeRunResponse result = this.executeAgainstTestCases(request.getSourceCode(), request.getLanguage(), evaluationTests, hiddenTestCasesEnabled);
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
        return finishAssessment(assessmentId, userId, null);
    }

    public AssessmentResultResponse finishAssessment(Long assessmentId, Integer userId, Integer bookmarkedCount) {
        Assessment assessment = this.getAssessmentById(assessmentId);
        User student = (User)this.userRepository.findById(userId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));
        Object finishLock = FINISH_LOCKS.computeIfAbsent(assessmentId + ":" + userId, k -> new Object());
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
            if (lockedAttempt != null
                    && (lockedAttempt.getStatus() == AssessmentAttempt.AttemptStatus.TERMINATED
                        || lockedAttempt.getStatus() == AssessmentAttempt.AttemptStatus.INVALIDATED)) {
                // CRITICAL: Update level progression for terminated/invalidated attempts
                // so the student's level status reflects the termination and the reattempt
                // policy is evaluated. Without this, the level stays stuck at BOOKED/IN_PROGRESS.
                if (assessment.getLevel() != null && levelProgressionServiceProvider.getIfAvailable() != null) {
                    try {
                        this.levelProgressionServiceProvider.getObject().evaluateLevelAssessment(
                                userId, assessment.getLevel().getLevelId(), false);
                        log.info("Level progression updated for terminated attempt: levelId={}, student={}",
                                assessment.getLevel().getLevelId(), userId);
                    } catch (Exception ex) {
                        log.warn("Failed to update level progression for terminated attempt on level {} student {}: {}",
                                assessment.getLevel().getLevelId(), userId, ex.toString());
                    }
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
                return null;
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
            double percentage = maxScore > 0.0 ? Math.max(0.0, totalScore / maxScore * 100.0) : 0.0;
            boolean codeReviewEligible = isCodeReviewEligible(assessment, percentage);
            Integer attemptLimit = assessment.getAttemptLimit();
            long existingAttempts = this.resultRepository.countByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId);
            if (attemptLimit != null && existingAttempts >= (long)attemptLimit.intValue()) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "Attempt limit reached. You have used all " + attemptLimit + " allowed attempt(s).");
            }
            int attemptNumber = attempt != null && attempt.getAttemptNumber() != null
                    ? attempt.getAttemptNumber()
                    : (int)existingAttempts + 1;
            if (attempt != null) {
                attempt.setStatus(AssessmentAttempt.AttemptStatus.EVALUATING);
                this.attemptRepository.save(attempt);
            }
            // Phase B — atomic commit.
            AssessmentResultResponse finishResult = this.transactionTemplateProvider.getObject().execute(status -> {
                if (attemptLimit != null && this.resultRepository.countByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId) >= (long)attemptLimit.intValue()) {
                    throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "Attempt limit reached. You have used all " + attemptLimit + " allowed attempt(s).");
                }
                this.studentBookingRepository.findActiveBooking(userId, assessmentId).stream().findFirst().ifPresent(booking -> {
                    booking.setStatus(StudentBooking.BookingStatus.COMPLETED);
                    booking.setUpdatedAt(AssessmentSlotTimeUtil.nowDateTime());
                    this.studentBookingRepository.save(booking);
                });
                
                AssessmentAttempt finalAttempt = attemptId != null
                        ? this.attemptRepository.findById(attemptId).orElse(null)
                        : null;
                boolean passed = percentage >= (double) resolvePassPercentage(assessment);
                boolean manualCorrection = assessment.getResultVisibility() == Assessment.ResultVisibility.MANUAL;
                AssessmentResult.FinalStatus finalStatus = manualCorrection
                        ? AssessmentResult.FinalStatus.PENDING
                        : (passed ? AssessmentResult.FinalStatus.CLEARED : AssessmentResult.FinalStatus.NOT_CLEARED);
                AssessmentResult result = AssessmentResult.builder().assessment(assessment).student(student).attemptNumber(attemptNumber).attempt(finalAttempt).published(!manualCorrection).finalStatus(finalStatus).build();
                result.setTotalScore(totalScore);
                result.setMaxScore(maxScore);
                result.setPercentage(percentage);
                result.setCodeReviewEligible(codeReviewEligible);
                result.setBookmarkedCount(bookmarkedCount != null ? bookmarkedCount : 0);
                try {
                    this.resultRepository.saveAndFlush(result);
                } catch (DataIntegrityViolationException e) {
                    result = (AssessmentResult)this.resultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId).orElseThrow(() -> e);
                } finally {
                    if (finalAttempt != null) {
                        finalAttempt.setResult(result);
                        finalAttempt.setStatus(AssessmentAttempt.AttemptStatus.COMPLETED);
                        finalAttempt.setCompletedAt(AssessmentSlotTimeUtil.nowDateTime());
                        this.attemptRepository.save(finalAttempt);
                    }
                }
                if (passed && !manualCorrection && assessment.getLevel() == null) {
                    // Only for LEVEL-LESS assessments. A level-linked assessment is one
                    // step of a course: passing it completes THAT LEVEL, and the course
                    // is completed only when the FINAL level is cleared
                    // (LevelProgressionService.evaluateLevelAssessment). Completing the
                    // enrollment here marked the whole course done after the first level.
                    this.courseEnrollmentRepository.findByCourse_CourseIdAndStudent_UserId(assessment.getCourse().getCourseId(), userId).ifPresent(enrollment -> {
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
                if (assessment.getLevel() != null && levelProgressionServiceProvider.getIfAvailable() != null) {
                    try {
                        Long relLevelId = assessment.getLevel().getLevelId();
                        if (manualCorrection) {
                            this.levelProgressionServiceProvider.getObject().suspendAssessmentAtSubmission(userId, relLevelId);
                        } else {
                            this.levelProgressionServiceProvider.getObject().evaluateLevelAssessment(
                                    userId, relLevelId, passed);
                        }
                        log.info("Level progression updated: levelId={}, student={}, passed={}, manualCorrection={}",
                                relLevelId, userId, passed, manualCorrection);
                    } catch (Exception ex) {
                        log.warn("Failed to update level progression for level {} student {}: {}",
                                assessment.getLevel().getLevelId(), userId, ex.toString());
                    }
                }
                // Canonical progression (single writer): assessment pass → CLEARED,
                // non-pass → NOT_CLEARED. A non-pass NEVER regresses an already-CLEARED
                // level (once cleared, stays cleared unless a confirmed admin/proctoring
                // decision overrides it). Manual Correction makes NO canonical decision
                // here — the level stays NOT_CLEARED (no history row = pending) until the
                // instructor verdict. Wrap in the same transactional lambda.
                if (assessment.getLevel() != null && studentProgressionServiceProvider.getIfAvailable() != null && !manualCorrection) {
                    try {
                        Long relLevelId = assessment.getLevel().getLevelId();
                        if (passed) {
                            studentProgressionServiceProvider.getObject().markCleared(
                                    userId, relLevelId,
                                    StudentLevelStatusHistory.ChangeSource.ASSESSMENT,
                                    null, "Assessment passed (finish)");
                        } else {
                            boolean alreadyCleared = levelProgressRepository
                                    .findByLevel_LevelIdAndStudent_UserId(relLevelId, userId)
                                    .map(p -> p.getProgressStatus() == LevelProgress.ProgressStatus.CLEARED)
                                    .orElse(false);
                            if (!alreadyCleared) {
                                studentProgressionServiceProvider.getObject().markNotCleared(
                                        userId, relLevelId,
                                        StudentLevelStatusHistory.ChangeSource.ASSESSMENT,
                                        null, "Assessment not cleared (finish)");
                            }
                        }
                    } catch (Exception ex) {
                        log.warn("Failed to update canonical progression for level {} student {}: {}",
                                assessment.getLevel().getLevelId(), userId, ex.toString());
                    }
                }
                return this.buildResultResponse(result, assessment, details);
            });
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


    private ArrayList<AssessmentResultResponse.QuestionSubmissionDetail> buildQuestionDetails(Long assessmentId, Integer userId, Long attemptId) {
        ArrayList<AssessmentResultResponse.QuestionSubmissionDetail> details = new ArrayList<AssessmentResultResponse.QuestionSubmissionDetail>();
        LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion = new LinkedHashMap<Long, AssessmentSubmission>();
        for (AssessmentSubmission sub : this.submissionsForAttempt(assessmentId, userId, attemptId)) {
            if (!this.submissionQuestionResolvable(sub)) continue;
            latestPerQuestion.putIfAbsent(this.resolveQuestionId(sub), sub);
        }
        for (AssessmentSubmission sub : latestPerQuestion.values()) {
            details.add(AssessmentResultResponse.QuestionSubmissionDetail.builder().questionId(this.resolveQuestionId(sub)).questionTitle(this.resolveQuestionTitle(sub)).difficulty(this.resolveDifficultyName(sub)).sourceCode(sub.getSourceCode()).language(sub.getLanguage()).totalTestCases(sub.getTotalTestCases()).totalPassed(sub.getTotalPassed()).score(sub.getScore()).status(sub.getStatus().name()).build());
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
        boolean passed = result.getPercentage() >= (double) resolvePassPercentage(assessment);
        return AssessmentResultResponse.builder().resultId(result.getResultId()).assessmentId(assessment.getAssessmentId()).assessmentTitle(assessment.getTitle()).totalScore(result.getTotalScore()).maxScore(result.getMaxScore()).percentage(result.getPercentage()).passed(passed).passMarks(assessment.getPassMarks()).attemptNumber(result.getAttemptNumber()).attemptLimit(assessment.getAttemptLimit()).resultVisibility(assessment.getResultVisibility().name()).finalStatus(result.getFinalStatus() != null ? result.getFinalStatus().name() : "PENDING").verdictReason(result.getVerdictReason()).published(result.getPublished()).codeReviewEligible(result.getCodeReviewEligible()).reviewStatus(result.getReviewStatus().name()).studentComment(result.getStudentComment()).instructorFeedback(result.getInstructorFeedback()).completedAt(result.getCompletedAt()).bookmarkedCount(bmCount).executionSummary(executionSummary).questionDetails(details).build();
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
            double qMarks = q.getMarks() != null && q.getMarks() > 0 ? q.getMarks().doubleValue() : 0.0;
            if (qMarks <= 0) qMarks = 1.0;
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
        AssessmentResult result = this.resultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));
        Assessment assessment = result.getAssessment();
        if (assessment.getResultVisibility() == Assessment.ResultVisibility.MANUAL && !Boolean.TRUE.equals(result.getPublished())) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "Your result has not been published yet. Please check back later.");
        }
        Long resultAttemptId = result.getAttempt() != null ? result.getAttempt().getAttemptId() : null;
        List<AssessmentSubmission> submissions = this.submissionsForAttempt(assessmentId, userId, resultAttemptId);
        LinkedHashMap<Long, AssessmentSubmission> latest = new LinkedHashMap<Long, AssessmentSubmission>();
        for (AssessmentSubmission sub2 : submissions) {
            if (!this.submissionQuestionResolvable(sub2)) continue;
            latest.putIfAbsent(this.resolveQuestionId(sub2), sub2);
        }
        List<AssessmentResultResponse.QuestionSubmissionDetail> details = latest.values().stream().map(sub -> AssessmentResultResponse.QuestionSubmissionDetail.builder().questionId(this.resolveQuestionId(sub)).questionTitle(this.resolveQuestionTitle(sub)).difficulty(this.resolveDifficultyName(sub)).sourceCode(sub.getSourceCode()).language(sub.getLanguage()).totalTestCases(sub.getTotalTestCases()).totalPassed(sub.getTotalPassed()).score(sub.getScore()).status(sub.getStatus().name()).build()).toList();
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
        Assessment assessment = (Assessment)this.assessmentRepository.findById(assessmentId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, "Assessment not found"));
        User student = (User)this.userRepository.findById(studentId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));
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
            List<AssessmentResultResponse.QuestionSubmissionDetail> detailList = latestSubmissions.values().stream().map(sub -> AssessmentResultResponse.QuestionSubmissionDetail.builder().questionId(this.resolveQuestionId(sub)).questionTitle(this.resolveQuestionTitle(sub)).difficulty(this.resolveDifficultyName(sub)).sourceCode(sub.getSourceCode()).language(sub.getLanguage()).totalTestCases(sub.getTotalTestCases()).totalPassed(sub.getTotalPassed()).score(sub.getScore()).status(sub.getStatus().name()).build()).toList();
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
            return StudentResultStatusResponse.builder().hasResult(false).assessmentId(assessmentId).build();
        }
        Assessment assessment = result.getAssessment();
        boolean passed = result.getPercentage() >= (double) resolvePassPercentage(assessment);
        CourseLevel level = assessment.getLevel();
        return StudentResultStatusResponse.builder()
                .hasResult(true)
                .assessmentId(assessment.getAssessmentId())
                .assessmentTitle(assessment.getTitle())
                .courseId(assessment.getCourse() != null ? assessment.getCourse().getCourseId() : null)
                .levelId(level != null ? level.getLevelId() : null)
                .levelNumber(level != null ? level.getLevelNumber() : null)
                .resultVisibility(assessment.getResultVisibility() != null ? assessment.getResultVisibility().name() : "IMMEDIATE")
                .finalStatus(result.getFinalStatus() != null ? result.getFinalStatus().name() : "PENDING")
                .verdictReason(result.getVerdictReason())
                .published(Boolean.TRUE.equals(result.getPublished()))
                .percentage(result.getPercentage())
                .passed(passed)
                .passMarks(assessment.getPassMarks())
                .codeReviewEligible(Boolean.TRUE.equals(result.getCodeReviewEligible()))
                .resultId(result.getResultId())
                .reviewStatus(result.getReviewStatus() != null ? result.getReviewStatus().name() : "PENDING")
                .studentComment(result.getStudentComment())
                .instructorFeedback(result.getInstructorFeedback())
                .attemptNumber(result.getAttemptNumber())
                .attemptLimit(assessment.getAttemptLimit())
                .completedAt(result.getCompletedAt())
                .build();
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

    @PreAuthorize(value="hasAuthority('ASSESSMENT_REVIEW')")
    public List<AssessmentResult> getAssessmentResults(Long assessmentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        return this.resultRepository.findByAssessment_AssessmentIdOrderByPercentageDesc(assessmentId);
    }

    /**
     * Read-only list of students who have booked this assessment (per-student
     * {@code assessment_slots} rows), with course/level context and each student's
     * window + booking lifecycle status. Owner-gated (instructor/admin); booking
     * management itself is admin-only, so this is purely a viewing concern.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getBookedStudents(Long assessmentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = this.getAssessmentById(assessmentId);

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("assessmentId", assessmentId);
        context.put("assessmentTitle", assessment.getTitle());
        context.put("courseId", assessment.getCourse() != null ? assessment.getCourse().getCourseId() : null);
        context.put("courseTitle", assessment.getCourse() != null ? assessment.getCourse().getTitle() : null);
        context.put("levelId", assessment.getLevel() != null ? assessment.getLevel().getLevelId() : null);
        context.put("levelNumber", assessment.getLevel() != null ? assessment.getLevel().getLevelNumber() : null);
        context.put("levelTitle", assessment.getLevel() != null ? assessment.getLevel().getTitle() : null);

        List<Map<String, Object>> bookingEntries = new ArrayList<>();
        List<StudentBooking> studentBookings = this.studentBookingRepository.findByAssessment_AssessmentIdOrderByBookedAtDesc(assessmentId);
        Set<Integer> studentsWithBookingRow = new HashSet<>();
        for (StudentBooking sb : studentBookings) {
            Map<String, Object> entry = new LinkedHashMap<>();
            User student = sb.getStudent();
            Integer studentId = student != null ? student.getUserId() : null;
            if (studentId != null) {
                studentsWithBookingRow.add(studentId);
            }
            entry.put("bookingId", sb.getBookingId());
            entry.put("source", "BOOKING");
            entry.put("studentId", studentId);
            entry.put("studentName", student != null ? student.getFullName() : null);
            entry.put("studentEmail", student != null ? student.getEmail() : null);
            if (sb.getSlot() != null) {
                entry.put("slotStartDateTime", sb.getSlot().getStartDateTime());
                entry.put("slotEndDateTime", sb.getSlot().getEndDateTime());
                entry.put("slotDurationMinutes", sb.getSlot().getDurationMinutes());
            }
            entry.put("status", sb.getStatus());
            entry.put("bookedAt", sb.getBookedAt());
            bookingEntries.add(entry);
        }

        // A booking row is transient: the retention sweep deletes expired slots together
        // with their bookings, and assessment/course deletion cascades remove the rest.
        // The attempt is the permanent record, so any student whose attempts survive but
        // whose bookings are gone is still reported — with the window snapshotted on the
        // attempt (V066) — instead of silently disappearing from the view.
        for (AssessmentAttempt attempt : this.attemptRepository.findForAssessmentLatestPerStudent(assessmentId)) {
            User student = attempt.getStudent();
            Integer studentId = student != null ? student.getUserId() : null;
            if (studentId == null || studentsWithBookingRow.contains(studentId)) {
                continue;
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("bookingId", null);
            entry.put("source", "ATTEMPT");
            entry.put("attemptId", attempt.getAttemptId());
            entry.put("attemptNumber", attempt.getAttemptNumber());
            entry.put("attemptStatus", attempt.getStatus() != null ? attempt.getStatus().name() : null);
            entry.put("studentId", studentId);
            entry.put("studentName", student.getFullName());
            entry.put("studentEmail", student.getEmail());
            LocalDateTime[] window = this.resolveAttemptSlotWindow(assessment, attempt);
            entry.put("slotStartDateTime", window[0]);
            entry.put("slotEndDateTime", window[1]);
            entry.put("slotDurationMinutes", window[0] != null && window[1] != null
                    ? (int) Duration.between(window[0], window[1]).toMinutes()
                    : assessment.getDurationMinutes());
            entry.put("status", attempt.getStatus());
            entry.put("bookedAt", attempt.getBookedAt());
            bookingEntries.add(entry);
        }
        bookingEntries.sort(Comparator.comparing(e -> {
            Object bookedAt = e.get("bookedAt");
            return bookedAt instanceof LocalDateTime ? (LocalDateTime) bookedAt : LocalDateTime.MIN;
        }, Comparator.reverseOrder()));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("context", context);
        response.put("bookings", bookingEntries);
        return response;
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
                    .marks(question.getMarks())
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
        boolean hasConfiguredMarks = configuredMarksPerQuestion != null && configuredMarksPerQuestion.intValue() > 0;

        int totalMarks;
        Integer marksPerQuestion;
        if (hasConfiguredMarks) {
            marksPerQuestion = configuredMarksPerQuestion;
            totalMarks = perAttempt * configuredMarksPerQuestion.intValue();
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
                    ? perAttempt * configuredMarksPerQuestion.intValue()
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

    /** The real marks the questions carry — the same weight the scorer uses. */
    private static int sumQuestionMarks(List<AssessmentQuestion> questions) {
        if (questions == null || questions.isEmpty()) return 0;
        int sum = 0;
        for (AssessmentQuestion q : questions) {
            sum += q.getMarks() != null && q.getMarks() > 0 ? q.getMarks() : 1;
        }
        return sum;
    }

    /** The shared marks value when every question agrees on it, otherwise null. */
    private static Integer uniformQuestionMarks(List<AssessmentQuestion> questions) {
        if (questions == null || questions.isEmpty()) return null;
        Integer first = questions.get(0).getMarks() != null && questions.get(0).getMarks() > 0 ? questions.get(0).getMarks() : 1;
        for (AssessmentQuestion q : questions) {
            int marks = q.getMarks() != null && q.getMarks() > 0 ? q.getMarks() : 1;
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
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Pass marks must be between 0 and 100");
            }
            assessment.setPassMarks(request.getPassMarks());
        }
        if (request.getNegativeMarking() != null) {
            if (request.getNegativeMarking() < 0 || request.getNegativeMarking() > 100) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Negative marking must be between 0 and 100");
            }
            assessment.setNegativeMarking(request.getNegativeMarking());
        }
        if (request.getTotalMarks() != null && request.getTotalMarks() < 1) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Total marks must be at least 1");
        }
        if (request.getQuestionCount() != null && request.getQuestionCount() < 1) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Question count must be at least 1");
        }
        if (request.getAttemptLimit() != null && request.getAttemptLimit() < 1) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Attempt limit must be at least 1");
        }
        if (request.getMarksPerQuestion() != null && request.getMarksPerQuestion() < 1) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Marks per question must be at least 1");
        }
        if (request.getPartialCredit() != null && (request.getPartialCredit() < 0 || request.getPartialCredit() > 100)) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Partial credit must be between 0 and 100");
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
        if (questions != null && !questions.isEmpty()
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
        AssessmentResult result = this.resultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, studentId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));
        result.setPublished(published != null && published != false);
        return (AssessmentResult)this.resultRepository.save(result);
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
    private static boolean isCodeReviewEligible(Assessment assessment, double percentage) {
        if (assessment.getResultVisibility() == Assessment.ResultVisibility.MANUAL) {
            return true; // Manual grading is inherently review eligible
        }
        double passMarks = resolvePassPercentage(assessment);
        return percentage >= passMarks;
    }

    @Transactional
    public AssessmentResult submitCodeReviewRequest(Long resultId, String studentEmail, String studentComment) {
        AssessmentResult result = (AssessmentResult)this.resultRepository.findById(resultId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));
        if (result.getStudent() == null || !studentEmail.equalsIgnoreCase(result.getStudent().getEmail())) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "You can only request a review on your own result");
        }
        // Eligibility is recomputed live from the score and the CURRENT settings, and the
        // stored flag is repaired from it. The flag is a cache of the decision made at
        // finish time, so requiring it as an AND would permanently 403 a legitimate
        // student whose instructor later lowered passMarks (the flag was written under
        // the old threshold) — or let a stale true survive a threshold that was raised.
        double pct = result.getPercentage() == null ? 0.0 : result.getPercentage();
        boolean eligible = isCodeReviewEligible(result.getAssessment(), pct);
        if (!eligible) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "Code review is available for this assessment once you meet its pass mark (a manually graded result can always be reviewed).");
        }
        result.setCodeReviewEligible(true);
        result.setStudentComment(studentComment);
        result.setReviewStatus(AssessmentResult.ReviewStatus.REVIEW_REQUESTED);
        return (AssessmentResult)this.resultRepository.save(result);
    }

    @Transactional
    @PreAuthorize(value="hasAuthority('ASSESSMENT_REVIEW')")
    public AssessmentResult submitInstructorFeedback(Long resultId, String feedback, String instructorEmail) {
        AssessmentResult result = (AssessmentResult)this.resultRepository.findById(resultId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));
        this.authorizationPolicyService.assertAssessmentOwner(result.getAssessment().getAssessmentId(), instructorEmail);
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
        return ReviewableSubmissionResponse.builder().resultId(result.getResultId()).totalScore(result.getTotalScore()).maxScore(result.getMaxScore()).percentage(result.getPercentage()).reviewStatus(result.getReviewStatus() == null ? AssessmentResult.ReviewStatus.PENDING.name() : result.getReviewStatus().name()).studentComment(result.getStudentComment()).instructorFeedback(result.getInstructorFeedback()).completedAt(result.getCompletedAt() == null ? null : result.getCompletedAt().toString()).assessmentId(assessment.getAssessmentId()).assessmentTitle(assessment.getTitle()).studentUserId(student.getUserId()).studentName(student.getFullName()).studentEmail(student.getEmail()).submissions(submissionDetails).build();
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
        List<ProctoringSession.SessionStatus> syncStatuses = List.of(ProctoringSession.SessionStatus.PENDING_APPROVAL, ProctoringSession.SessionStatus.APPROVED, ProctoringSession.SessionStatus.IN_PROGRESS, ProctoringSession.SessionStatus.RECONNECTED);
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
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.INTERNAL_SERVER_ERROR, "Failed to build policy snapshot");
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
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT, "Policy updates are locked while sessions are active for this assessment");
        }
    }

    private AssessmentCodeRunResponse executeAgainstTestCases(String sourceCode, String language, List<AssessmentTestCase> testCases, boolean includeHidden) {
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
            CodeExecutionResponse execResp = this.judge0Service.executeCode(execReq, null);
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

    private AssessmentSubmission.SubmissionStatus determineStatus(AssessmentSubmission submission) {
        if (submission.getTotalPassed().equals(submission.getTotalTestCases())) {
            return AssessmentSubmission.SubmissionStatus.PASSED;
        }
        if (submission.getTotalPassed() > 0) {
            return AssessmentSubmission.SubmissionStatus.PARTIAL;
        }
        return AssessmentSubmission.SubmissionStatus.FAILED;
    }

    private void enforceSlotTimeOrProctoring(Assessment assessment, Integer userId) {
        this.enforceSlotTimeOrProctoring(assessment, userId, 0L);
    }

    private void enforceSlotTimeOrProctoring(Assessment assessment, Integer userId, long graceSeconds) {
        // Find the active student booking for this assessment via the new booking system.
        StudentBooking booking = this.studentBookingRepository
                .findActiveBooking(userId, assessment.getAssessmentId())
                .stream().findFirst().orElse(null);

        if (booking == null || booking.getSlot() == null) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN,
                    "No active booking for this assessment. Please book a slot first.");
        }

        BookingSlot slot = booking.getSlot();

        // Assessment must not begin before its permitted start time (server-authoritative, IST).
        // Mirrors ProctoringService.startProctoringSession so no content/operation can be
        // opened inside a future booking window.
        LocalDateTime slotStart = slot.getStartDateTime();
        if (AssessmentSlotTimeUtil.nowDateTime().isBefore(slotStart)) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN,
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
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "Exam time has ended. Submission is closed.");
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
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Compiler not permitted for this assessment type (configured by Admin): " + c);
        }
    }
}
