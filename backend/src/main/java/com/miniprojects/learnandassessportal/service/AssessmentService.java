package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.AssessmentCodeRunResponse;
import com.miniprojects.learnandassessportal.dto.AssessmentCodeSubmitRequest;
import com.miniprojects.learnandassessportal.dto.AssessmentQuestionRequest;
import com.miniprojects.learnandassessportal.dto.AssessmentReportResponse;
import com.miniprojects.learnandassessportal.dto.AssessmentResultResponse;
import com.miniprojects.learnandassessportal.dto.AssessmentResultSettingsRequest;
import com.miniprojects.learnandassessportal.dto.AssessmentResultSettingsResponse;
import com.miniprojects.learnandassessportal.dto.AssessmentSlotRequest;
import com.miniprojects.learnandassessportal.dto.CodeExecutionRequest;
import com.miniprojects.learnandassessportal.dto.CodeExecutionResponse;
import com.miniprojects.learnandassessportal.dto.CreateAssessmentRequest;
import com.miniprojects.learnandassessportal.dto.ProctoringDetailsDto;
import com.miniprojects.learnandassessportal.dto.ProctoringPolicyRequest;
import com.miniprojects.learnandassessportal.dto.ReviewableSubmissionResponse;
import com.miniprojects.learnandassessportal.dto.TestCaseRequest;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.AssessmentSlot;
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
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentCategoryRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSlotRepository;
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
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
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
    private static final List<AssessmentSlot.SlotStatus> ACTIVE_SLOT_STATUSES = List.of(AssessmentSlot.SlotStatus.BOOKED, AssessmentSlot.SlotStatus.CONFIRMED, AssessmentSlot.SlotStatus.CHECKED_IN, AssessmentSlot.SlotStatus.IN_PROGRESS);
    /** Matches marked-sheet outcome lines: "Q1 Passed", "Q2 Failed", "Q3 Partial" (with or without emoji). */
    private static final Pattern MARKED_SHEET_QUESTION_PATTERN = Pattern.compile("Q(\\d+)\\s+(Passed|Failed|Partial)");
    /** Matches structured per-question verifier lines: "CHECK|id|PASS|message". */
    private static final Pattern VERIFIER_CHECK_PATTERN = Pattern.compile("CHECK\\|([^|]+)\\|(PASS|FAIL)\\|(.*)");
    /** Matches an optional overall result override line: "RESULT|PASS" / "RESULT|FAIL". */
    private static final Pattern VERIFIER_RESULT_PATTERN = Pattern.compile("RESULT\\|(PASS|FAIL)");
    private final AssessmentRepository assessmentRepository;
    private final AssessmentQuestionRepository questionRepository;
    private final AssessmentTestCaseRepository testCaseRepository;
    private final AssessmentSlotRepository slotRepository;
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
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final ModuleRepository moduleRepository;
    private final LinuxEnvironmentService linuxEnvironmentService;
    private final ExecutionSchedulerService executionSchedulerService;
    private final ExecutionJobRepository executionJobRepository;
    @Autowired
    @Lazy
    private ProctoringService proctoringService;
    @Autowired
    @Lazy
    private LevelProgressionService levelProgressionService;
    /**
     * Bounded manual transaction used by the finish path: the 120s docker
     * marked-sheet evaluation must never hold a pooled connection, so only the
     * short DB commit runs inside a real transaction (see {@link #finishAssessment}).
     */
    @Autowired
    @Lazy
    private TransactionTemplate transactionTemplate;
    private final Map<String, Object> resultFinalizationLocks = new ConcurrentHashMap<String, Object>();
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
        if (request.getTotalSlots() == null || request.getTotalSlots() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "totalSlots must be a positive number");
        }
        if (request.getCapacityPerSlot() != null && request.getCapacityPerSlot() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "capacityPerSlot, when set, must be a positive number");
        }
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
            allowedCompilers = Arrays.stream(request.getAllowedCompilers().split(",")).map(String::trim).map(String::toLowerCase).distinct().collect(Collectors.joining(","));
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
        Assessment assessment = Assessment.builder().title(request.getTitle()).description(request.getDescription()).course(course).instructor(assessmentInstructor).category(category).type(type).allowedCompilers(allowedCompilers).scheduledAt(request.getScheduledAt()).durationMinutes(request.getDurationMinutes()).venue(VENUE_ONLINE).totalSlots(request.getTotalSlots()).capacityPerSlot(request.getCapacityPerSlot()).slotStartDate(request.getSlotStartDate() != null ? request.getSlotStartDate() : request.getScheduledAt().toLocalDate()).slotEndDate(request.getSlotEndDate() != null ? request.getSlotEndDate() : request.getScheduledAt().toLocalDate()).slotStartHour(request.getSlotStartHour() != null ? request.getSlotStartHour() : 9).slotEndHour(request.getSlotEndHour() != null ? request.getSlotEndHour() : 18).passMarks(request.getPassMarks() != null ? request.getPassMarks() : 100).negativeMarking(request.getNegativeMarking() != null ? request.getNegativeMarking() : 0).questionCount(request.getQuestionCount()).attemptLimit(request.getAttemptLimit()).resultVisibility(this.parseResultVisibility(request.getResultVisibility())).showProctoringInfo(request.getShowProctoringInfo() != null ? request.getShowProctoringInfo() : true).showDetailedResult(request.getShowDetailedResult() != null ? request.getShowDetailedResult() : true).marksPerQuestion(request.getMarksPerQuestion()).partialCredit(request.getPartialCredit()).level(level).status(Assessment.AssessmentStatus.SCHEDULED).build();
        assessment = (Assessment)this.assessmentRepository.save(assessment);
        this.applyPolicyRequest(this.ensureDefaultProctoringPolicy(assessment), request.getProctoringPolicy());
        if (request.getQuestions() != null) {
            for (AssessmentQuestionRequest qReq : request.getQuestions()) {
                this.addQuestionToAssessment(assessment, qReq);
            }
        }
        return this.assessmentRepository.findById(assessment.getAssessmentId()).orElse(assessment);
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
        }
        return assessment;
    }

    @Transactional(readOnly=true)
    public Assessment getAssessmentByLevel(Long levelId) {
        Assessment assessment = this.assessmentRepository.findFirstByLevel_LevelIdOrderByCreatedAtDesc(levelId).orElse(null);
        if (assessment != null) {
            Hibernate.initialize(assessment.getLevel());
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
                copy.setSectionName(q.getSectionName());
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
        Assessment copy = Assessment.builder().assessmentId(a.getAssessmentId()).title(a.getTitle()).description(a.getDescription()).course(a.getCourse()).instructor(a.getInstructor()).category(a.getCategory()).type(a.getType()).allowedCompilers(a.getAllowedCompilers()).scheduledAt(a.getScheduledAt()).durationMinutes(a.getDurationMinutes()).venue(a.getVenue()).totalSlots(a.getTotalSlots()).capacityPerSlot(a.getCapacityPerSlot()).slotStartDate(a.getSlotStartDate()).slotEndDate(a.getSlotEndDate()).slotStartHour(a.getSlotStartHour()).slotEndHour(a.getSlotEndHour()).bookedSlots(a.getBookedSlots()).status(a.getStatus()).createdAt(a.getCreatedAt()).proctoringPolicy(a.getProctoringPolicy()).passMarks(a.getPassMarks()).negativeMarking(a.getNegativeMarking()).questionCount(a.getQuestionCount()).attemptLimit(a.getAttemptLimit()).resultVisibility(a.getResultVisibility()).showProctoringInfo(a.getShowProctoringInfo()).showDetailedResult(a.getShowDetailedResult()).marksPerQuestion(a.getMarksPerQuestion()).partialCredit(a.getPartialCredit()).questions(sanitized).build();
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
            return existing;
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
        Assessment assessment = Assessment.builder().title(course.getTitle() + " Assessment").description("Assessment for " + course.getTitle()).course(course).instructor(assessmentInstructor).scheduledAt(LocalDateTime.now().plusDays(7L)).durationMinutes(60).venue(VENUE_ONLINE).totalSlots(30).slotStartDate(AssessmentSlotTimeUtil.today().plusDays(7L)).slotEndDate(AssessmentSlotTimeUtil.today().plusDays(7L)).slotStartHour(9).slotEndHour(18).status(Assessment.AssessmentStatus.DRAFT).passMarks(100).negativeMarking(0.0).resultVisibility(Assessment.ResultVisibility.IMMEDIATE).showProctoringInfo(true).showDetailedResult(true).build();
        assessment = (Assessment)this.assessmentRepository.save(assessment);
        this.ensureDefaultProctoringPolicy(assessment);
        return assessment;
    }

    @Transactional
    @PreAuthorize(value="hasAuthority('COURSE_DELETE')")
    public void deleteAssessment(Long assessmentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = this.getAssessmentById(assessmentId);
        this.executionJobRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.timeExtensionRepository.deleteBySlot_Assessment_AssessmentId(assessmentId);
        this.timeExtensionRepository.deleteByAttempt_Assessment_AssessmentId(assessmentId);
        this.proctoringViolationRepository.deleteBySession_Assessment_AssessmentId(assessmentId);
        this.proctoringSessionRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.submissionRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.resultRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.slotRepository.deleteByAssessment_AssessmentId(assessmentId);
        this.assessmentRepository.delete(assessment);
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
            boolean typeChanged;
            boolean categoryChanged = request.getCategoryId() != null && (assessment.getCategory() == null || !assessment.getCategory().getCategoryId().equals(request.getCategoryId()));
            boolean bl = typeChanged = request.getTypeId() != null && (assessment.getType() == null || !assessment.getType().getTypeId().equals(request.getTypeId()));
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
                String allowedCompilers = Arrays.stream(request.getAllowedCompilers().split(",")).map(String::trim).map(String::toLowerCase).distinct().collect(Collectors.joining(","));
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
        if (request.getTotalSlots() != null) {
            assessment.setTotalSlots(request.getTotalSlots());
        }
        if (request.getSlotStartDate() != null) {
            assessment.setSlotStartDate(request.getSlotStartDate());
        }
        if (request.getSlotEndDate() != null) {
            assessment.setSlotEndDate(request.getSlotEndDate());
        }
        if (request.getSlotStartHour() != null) {
            assessment.setSlotStartHour(request.getSlotStartHour());
        }
        if (request.getSlotEndHour() != null) {
            assessment.setSlotEndHour(request.getSlotEndHour());
        }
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
        if (request.getShowProctoringInfo() != null) {
            assessment.setShowProctoringInfo(request.getShowProctoringInfo());
        }
        if (request.getShowDetailedResult() != null) {
            assessment.setShowDetailedResult(request.getShowDetailedResult());
        }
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
        if (assessment.getSlotEndDate() != null && assessment.getSlotStartDate() != null && assessment.getSlotEndDate().isBefore(assessment.getSlotStartDate())) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Slot end date cannot be before slot start date");
        }
        if (assessment.getStatus() == Assessment.AssessmentStatus.DRAFT && assessment.getScheduledAt() != null && assessment.getDurationMinutes() != null && assessment.getTotalSlots() != null) {
            assessment.setStatus(Assessment.AssessmentStatus.SCHEDULED);
        }
        return (Assessment)this.assessmentRepository.save(assessment);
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
        AssessmentQuestion question = AssessmentQuestion.builder().title(qReq.getTitle()).description(qReq.getDescription()).difficulty(AssessmentQuestion.Difficulty.valueOf(qReq.getDifficulty().toUpperCase())).inputFormat(qReq.getInputFormat()).outputFormat(qReq.getOutputFormat()).constraints(qReq.getConstraints()).sampleInput(qReq.getSampleInput()).sampleOutput(qReq.getSampleOutput()).starterCode(qReq.getStarterCode()).optionsJson(optionsJson).correctAnswer(qReq.getCorrectAnswer()).sectionName(qReq.getSectionName()).multipleAnswer(qReq.getMultipleAnswer() != null ? qReq.getMultipleAnswer() : false).questionType(resolvedType).marks(defaultMarks).verificationScript(qReq.getVerificationScript() != null && !qReq.getVerificationScript().isBlank() ? qReq.getVerificationScript() : null).assessment(assessment).build();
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

    @Transactional
    public AssessmentQuestion addQuestion(Long assessmentId, AssessmentQuestionRequest qReq, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = this.getAssessmentById(assessmentId);
        return this.addQuestionToAssessment(assessment, qReq);
    }

    public List<AssessmentQuestion> getQuestions(Long assessmentId) {
        return this.questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(assessmentId);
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
                .map(AssessmentQuestion::getQuestionId)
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
            snap.put("sectionName", q.getSectionName());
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

    /** Marks of a submission's question, falling back to the detached snapshot (default 1). */
    private double resolveQuestionMarks(AssessmentSubmission sub) {
        if (sub.getQuestion() != null && sub.getQuestion().getMarks() != null && sub.getQuestion().getMarks() > 0) {
            return sub.getQuestion().getMarks().doubleValue();
        }
        Map<String, Object> snap = this.parseQuestionSnapshot(sub.getQuestionSnapshot());
        Object marks = snap == null ? null : snap.get("marks");
        if (marks instanceof Number n && n.intValue() > 0) {
            return n.doubleValue();
        }
        return 1.0;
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
        if (request.getSectionName() != null) {
            question.setSectionName(request.getSectionName());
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
        List<String> updateOptions = request.getOptions();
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
        AssessmentAttempt attempt = slotId != null
                ? this.attemptRepository.findTopBySlot_SlotIdOrderByAttemptNumberDesc(slotId).orElse(null)
                : this.attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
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
        AssessmentAttempt attempt = this.resolveStartableAttempt(assessmentId, userId, slotId);
        if (attempt == null && slotId != null) {
            AssessmentSlot slot = this.slotRepository.findById(slotId).orElse(null);
            if (slot != null && ACTIVE_SLOT_STATUSES.contains(slot.getStatus())) {
                User student = this.userRepository.findById(userId).orElse(null);
                Assessment assessment = this.assessmentRepository.findById(assessmentId).orElse(null);
                if (student != null && assessment != null) {
                    attempt = this.createAttemptForBooking(assessment, student, slot);
                }
            }
        }
        if (attempt == null) {
            return null;
        }
        // A pre-start attempt (CREATED/ELIGIBLE) whose booking was swept to a
        // terminal status (EXPIRED no-show / COMPLETED) can no longer be started —
        // refusing here keeps the attempt roster honest even if the sweep ran after
        // the client grabbed its stale "answer" screen.
        if (attempt.getSlot() != null
                && (attempt.getStatus() == AssessmentAttempt.AttemptStatus.CREATED
                    || attempt.getStatus() == AssessmentAttempt.AttemptStatus.ELIGIBLE)
                && !ACTIVE_SLOT_STATUSES.contains(attempt.getSlot().getStatus())) {
            return null;
        }
        if (attempt.getStatus() == AssessmentAttempt.AttemptStatus.CREATED) {
            attempt.setStatus(AssessmentAttempt.AttemptStatus.ELIGIBLE);
        }
        if (deviceHash != null && !deviceHash.isBlank()) {
            attempt.setDeviceHash(deviceHash);
        }
        if (attempt.getStartedAt() == null) {
            attempt.setStartedAt(LocalDateTime.now());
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
        Long assessmentId = assessment.getAssessmentId();
        List<AssessmentQuestion> allQuestions = this.questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(assessmentId);
        if (attempt != null && attempt.getAttemptId() != null) {
            String frozen = attempt.getQuestionSetJson();
            if (frozen != null && !frozen.isBlank()) {
                List<Long> ids = this.parseFrozenQuestionIds(frozen);
                if (ids != null && !ids.isEmpty()) {
                    return this.orderBySectionFromIds(ids);
                }
            }
            // First time: compute + freeze. Seed per attempt so a reattempt draws a
            // genuinely different set (spec: new set per reattempt, persisted).
            List<AssessmentQuestion> draw = this.computeDraw(assessment, allQuestions, new Random(this.drawSeed(attempt)));
            this.freezeQuestionSet(attempt, draw);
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
        ProctoringPolicy policy = this.ensureDefaultProctoringPolicy(assessment);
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
        if (mcqLike) {
            // MCQ, Mixed and Linux (script) assessments present every question.
            if (questionRandomizationEnabled) {
                // Randomize the per-student question ORDER (sections stay grouped).
                return this.shuffleWithinSections(base, random);
            }
            return base;
        }
        // Pure coding: legacy 1-EASY + 1-MEDIUM draw (seeded random pick, or the
        // lowest-Id questions when randomization is disabled).
        List<AssessmentQuestion> easyQuestions = this.questionRepository.findByAssessment_AssessmentIdAndDifficulty(assessment.getAssessmentId(), AssessmentQuestion.Difficulty.EASY);
        List<AssessmentQuestion> mediumQuestions = this.questionRepository.findByAssessment_AssessmentIdAndDifficulty(assessment.getAssessmentId(), AssessmentQuestion.Difficulty.MEDIUM);
        ArrayList<AssessmentQuestion> assigned = new ArrayList<AssessmentQuestion>();
        if (questionRandomizationEnabled) {
            if (!easyQuestions.isEmpty()) {
                assigned.add(easyQuestions.get(random.nextInt(easyQuestions.size())));
            }
            if (!mediumQuestions.isEmpty()) {
                assigned.add(mediumQuestions.get(random.nextInt(mediumQuestions.size())));
            }
        } else {
            easyQuestions.stream().min(Comparator.comparing(AssessmentQuestion::getQuestionId)).ifPresent(assigned::add);
            mediumQuestions.stream().min(Comparator.comparing(AssessmentQuestion::getQuestionId)).ifPresent(assigned::add);
        }
        return this.orderBySection(assigned);
    }

    private void freezeQuestionSet(AssessmentAttempt attempt, List<AssessmentQuestion> draw) {
        try {
            List<Long> ids = draw.stream().map(AssessmentQuestion::getQuestionId).toList();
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

    private List<AssessmentQuestion> orderBySectionFromIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        List<AssessmentQuestion> loaded = this.questionRepository.findByQuestionIdIn(ids);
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
            String section = q.getSectionName() == null ? "" : q.getSectionName().trim();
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
        byId.sort(Comparator.comparing(AssessmentQuestion::getQuestionId));
        Map<String, Integer> rank = new HashMap<>();
        for (AssessmentQuestion q : byId) {
            String section = q.getSectionName() == null ? "" : q.getSectionName().trim();
            if (!rank.containsKey(section)) {
                rank.put(section, rank.size());
            }
        }
        List<AssessmentQuestion> ordered = new ArrayList<AssessmentQuestion>(input);
        ordered.sort(Comparator.comparingInt((AssessmentQuestion q) -> rank.get(q.getSectionName() == null ? "" : q.getSectionName().trim()).intValue())
                .thenComparing(AssessmentQuestion::getQuestionId));
        return ordered;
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
    private String determineAssessmentKind(Assessment assessment) {
        String category = assessment.getCategory() != null ? assessment.getCategory().getName().toLowerCase() : "";
        String type = assessment.getType() != null ? assessment.getType().getName().toLowerCase() : "";
        if (category.contains("mcq") || category.contains("objective") || category.contains("multiple choice")
                || type.contains("mcq") || type.contains("objective") || type.contains("multiple choice")) {
            return "mcq";
        }
        if (category.contains("linux") || type.contains("linux")
                || type.contains("command line") || type.contains("system administration")) {
            return "linux";
        }
        return "coding";
    }

    private AssessmentQuestion toStudentSafeQuestion(AssessmentQuestion question) {
        List visibleCases = this.testCaseRepository.findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(question.getQuestionId(), false).stream().map(tc -> AssessmentTestCase.builder().testCaseId(tc.getTestCaseId()).input(tc.getInput()).expectedOutput(tc.getExpectedOutput()).isHidden(false).testCaseOrder(tc.getTestCaseOrder()).build()).toList();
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
        safeQuestion.setSectionName(question.getSectionName());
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
        if (assessment.getLevel() != null && this.levelProgressionService != null) {
            Long levelId = assessment.getLevel().getLevelId();
            if (!this.levelProgressionService.isAssessmentEligible(userId, levelId)) {
                return Map.of("unlocked", false, "reason", "Complete the level prerequisites (learning and quiz) before booking this assessment.");
            }
            return Map.of("unlocked", true, "reason", "All prerequisites met");
        }
        // Legacy non-level flow: check module-level sequential unlock
        List<Module> modules = this.moduleRepository.findByCourse_CourseIdOrderByModuleOrderAsc(course.getCourseId());
        if (!modules.isEmpty()) {
            for (Module module : modules) {
                boolean passed;
                List<Quiz> quizzes = this.quizRepository.findByModule_ModuleId(module.getModuleId());
                if (quizzes.isEmpty() || (passed = this.quizAttemptRepository.existsByStudent_UserIdAndQuiz_Module_ModuleIdAndPercentageGreaterThanEqual(userId, module.getModuleId(), 50.0))) continue;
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
    @Transactional
    public AssessmentSlot bookSlot(Long assessmentId, Integer userId, AssessmentSlotRequest request) {
        int capacity;
        Assessment assessment = this.getAssessmentById(assessmentId);
        if (request == null || request.getSlotDate() == null || request.getSlotIndex() == null) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "slotDate and slotIndex are required");
        }
        // ── Read-only pre-checks (no assessment lock needed) ────────────────────
        // These validations depend only on committed state, never on mutual
        // exclusion between concurrent bookings, so they run BEFORE the
        // pessimistic lock below. That shrinks the serialized critical section
        // to the capacity/duplicate checks and the INSERT — the lock is the
        // capacity-enforcement bottleneck by design, and holding it for fewer
        // queries keeps hundreds of concurrent bookings of the same slot window
        // fast (e.g. 500 students booking at exam start).
        // Lazily auto-expire this student's own stale bookings whose exam window has
        // ended without attendance BEFORE the capacity / active-booking checks, so a
        // missed slot is closed on the spot and can never block a fresh booking — the
        // hourly sweep is only the backstop for students who never rebook.
        this.expireStaleBookings(assessment, userId);
        Map<String, Object> unlockStatus = this.checkAssessmentUnlock(assessmentId, userId);
        if (!Boolean.TRUE.equals(unlockStatus.get("unlocked"))) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "Assessment is locked. " + String.valueOf(unlockStatus.get("reason")));
        }
        User student = (User)this.userRepository.findById(userId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND));
        LocalDate slotDate = request.getSlotDate();
        Integer slotIndex = request.getSlotIndex();
        LocalTime slotTime = this.resolveSlotTime(assessment, slotIndex);
        // ── Serialized critical section ─────────────────────────────────────────
        // Take a pessimistic write lock on the assessment row so concurrent
        // bookings for the same assessment are serialized — the capacity and
        // window checks then run against committed state. Residual lock
        // conflicts are converted to a clean 409 by the guards below.
        try {
            this.assessmentRepository.findByIdForUpdate(assessmentId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, "Assessment not found"));
        } catch (org.springframework.dao.CannotAcquireLockException | org.springframework.dao.DeadlockLoserDataAccessException ex) {
            // A transient lock conflict / deadlock between concurrent bookings.
            // The student can simply retry; surface a clean 409 instead of a 500.
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT, "This slot is temporarily busy. Please try again.");
        }
        // Global capacity applies only in legacy mode (capacity_per_slot NULL):
        // with a per-slot cap the constraint is per window, so the global count
        // check is skipped here (the window check below enforces the cap).
        if (assessment.getCapacityPerSlot() == null) {
            capacity = assessment.getTotalSlots() != null ? assessment.getTotalSlots() : Integer.MAX_VALUE;
            if (this.slotRepository.countByAssessment_AssessmentIdAndStatusIn(assessmentId, ACTIVE_SLOT_STATUSES) >= (long)capacity) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT, "All slots are full");
            }
        }
        // An unattended (expired) booking consumes an attempt just like a finished one,
        // so a student may only rebook when the instructor has enabled reattempts
        // (attemptLimit > 1, or unlimited when null). Only COMPLETED attempts and
        // EXPIRED no-shows count — an instructor ALLOW_REATTEMPT override marks the
        // prior attempt INVALIDATED/ABANDONED, which reopens the booking gate while
        // preserving the old attempt's history.
        Integer attemptLimit = assessment.getAttemptLimit();
        long attemptsUsed = this.attemptsUsedForLimit(assessmentId, userId);
        if (attemptLimit != null && attemptLimit >= 1 && attemptsUsed >= (long)attemptLimit.intValue()) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT, "Attempt limit reached. You have used all " + attemptLimit + " allowed attempt(s).");
        }
        if (this.slotRepository.existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(assessmentId, userId, ACTIVE_SLOT_STATUSES)) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT, "You already have an active booking for this assessment");
        }
        // ── Cross-assessment time-overlap validation ──────────────────────────────
        // Prevent conflicting bookings across DIFFERENT assessments/courses when the
        // actual exam windows overlap. Two bookings conflict when:
        //   existingStart < newEnd AND existingEnd > newStart
        // Same-assessment active-booking check above already blocks duplicate bookings
        // for the same assessment; this catches conflicts across different assessments.
        this.validateNoTimeOverlap(assessment, userId, slotDate, slotTime);
        this.validateSlotSelection(assessment, slotDate, slotIndex);
        int windowCapacity = this.effectiveWindowCapacity(assessment);
        long windowActiveCount = this.slotRepository.countByAssessment_AssessmentIdAndSlotDateAndSlotIndexAndStatusIn(assessmentId, slotDate, slotIndex, ACTIVE_SLOT_STATUSES);
        if (windowActiveCount >= (long)windowCapacity) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT, "This time slot is full");
        }
        // The unique key uq_slot_student_window (assessment, student, date, index)
        // permits only ONE slot row per window for a student. A finished
        // (COMPLETED) or unattended (EXPIRED/CANCELLED) booking from an earlier
        // attempt already occupies that row — reactivate it in place instead of
        // INSERTing a duplicate. The old flow let the INSERT fail on the unique
        // constraint and then recover, which corrupted the persistence context
        // (HHH000099 assertion -> raw 500) on every same-window rebooking.
        Optional<AssessmentSlot> existingRow = this.slotRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdAndSlotDateAndSlotIndex(assessmentId, userId, slotDate, slotIndex);
        if (existingRow.isPresent()) {
            AssessmentSlot existing = existingRow.get();
            if (ACTIVE_SLOT_STATUSES.contains(existing.getStatus())) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT, "You already have an active booking for this assessment");
            }
            existing.setStatus(AssessmentSlot.SlotStatus.BOOKED);
            existing.setBookedAt(LocalDateTime.now());
            existing.setSlotTime(slotTime);
            AssessmentSlot reactivated = this.slotRepository.save(existing);
            try {
                assessment.setBookedSlots((int)this.slotRepository.countByAssessment_AssessmentIdAndStatusIn(assessmentId, ACTIVE_SLOT_STATUSES));
                this.assessmentRepository.save(assessment);
            } catch (org.springframework.dao.CannotAcquireLockException | org.springframework.dao.DeadlockLoserDataAccessException ex) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT, "This slot is temporarily busy. Please try again.");
            }
            this.createAttemptForBooking(assessment, student, reactivated);
            return reactivated;
        }
        AssessmentSlot slot = AssessmentSlot.builder().assessment(assessment).student(student).status(AssessmentSlot.SlotStatus.BOOKED).slotDate(slotDate).slotIndex(slotIndex).slotTime(slotTime).build();
        try {
            slot = (AssessmentSlot)this.slotRepository.save(slot);
        }
        catch (DataIntegrityViolationException ex) {
            // Safety net for a concurrent same-window booking that slipped past
            // the lookup above — reactivate the row that won the race.
            AssessmentSlot existing = this.slotRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdAndSlotDateAndSlotIndex(assessmentId, userId, slotDate, slotIndex).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT, "This slot is no longer available. Please refresh and try again."));
            if (!ACTIVE_SLOT_STATUSES.contains((Object)existing.getStatus())) {
                existing.setStatus(AssessmentSlot.SlotStatus.BOOKED);
                existing.setBookedAt(LocalDateTime.now());
                existing = (AssessmentSlot)this.slotRepository.save(existing);
            }
            return existing;
        }
        catch (org.springframework.dao.CannotAcquireLockException | org.springframework.dao.DeadlockLoserDataAccessException ex) {
            // A transient lock conflict / deadlock between concurrent bookings.
            // The student can simply retry; surface a clean 409 instead of a 500.
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT, "This slot is temporarily busy. Please try again.");
        }
        this.createAttemptForBooking(assessment, student, slot);
        try {
            assessment.setBookedSlots((int)this.slotRepository.countByAssessment_AssessmentIdAndStatusIn(assessmentId, ACTIVE_SLOT_STATUSES));
            this.assessmentRepository.save(assessment);
        } catch (org.springframework.dao.CannotAcquireLockException | org.springframework.dao.DeadlockLoserDataAccessException ex) {
            // The booked_slots counter update can also hit a gap-lock deadlock
            // between concurrent bookers — same graceful 409, never a 500.
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT, "This slot is temporarily busy. Please try again.");
        }
        return slot;
    }

    /**
     * The per-window (slotDate + slotIndex) capacity for an assessment.
     * When {@code capacityPerSlot} is set (V035) it overrides the legacy global
     * {@code totalSlots}; when both are unset there is effectively no limit.
     */
    private int effectiveWindowCapacity(Assessment assessment) {
        if (assessment.getCapacityPerSlot() != null) {
            return Math.max(0, assessment.getCapacityPerSlot());
        }
        return assessment.getTotalSlots() != null ? assessment.getTotalSlots() : Integer.MAX_VALUE;
    }

    /**
     * Creates the immutable per-attempt lifecycle row for a (assessment, student,
     * slot) booking. attemptNumber is 1-based and mirrored by the attempt limit —
     * every booking (including an ALLOW_REATTEMPT override) creates one attempt
     * row, so the sequence never collides with the unique uq_attempt constraint.
     * When a slot row is reopened for a reattempt, the existing attempt on that
     * slot is chained via parentAttempt so the full history is preserved — never
     * deleted. The deadline is pinned to the slot window end so auto-submit/expiry
     * stay deterministic per attempt.
     */
    private AssessmentAttempt createAttemptForBooking(Assessment assessment, User student, AssessmentSlot slot) {
        long used = this.attemptRepository.countByAssessment_AssessmentIdAndStudent_UserId(
                assessment.getAssessmentId(), student.getUserId());
        AssessmentAttempt previous = slot != null
                ? this.attemptRepository.findTopBySlot_SlotIdOrderByAttemptNumberDesc(slot.getSlotId()).orElse(null)
                : null;
        LocalDateTime deadline = null;
        if (slot != null && slot.getSlotDate() != null && slot.getSlotTime() != null) {
            deadline = slot.getSlotDate().atTime(slot.getSlotTime()).plusMinutes(this.effectiveSlotMinutes(assessment));
        }
        AssessmentAttempt attempt = AssessmentAttempt.builder()
                .assessment(assessment)
                .student(student)
                .slot(slot)
                .parentAttempt(previous)
                .attemptNumber((int) used + 1)
                .status(AssessmentAttempt.AttemptStatus.CREATED)
                .bookedAt(LocalDateTime.now())
                .deadlineAt(deadline)
                .effectiveDeadlineAt(deadline)
                .totalExtensionMinutes(0)
                .build();
        return this.attemptRepository.save(attempt);
    }

    /**
     * Attempts that count against the student's attempt limit: finished attempts
     * (COMPLETED — never counts an INVALIDATED/ABANDONED/TERMINATED attempt, so an
     * instructor's ALLOW_REATTEMPT override genuinely reopens the gate) plus
     * unattended (EXPIRED) no-show bookings.
     */
    public long attemptsUsedForLimit(Long assessmentId, Integer userId) {
        long finished = this.attemptRepository.countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(
                assessmentId, userId, AssessmentAttempt.AttemptStatus.COMPLETED);
        long noShows = this.slotRepository.countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(
                assessmentId, userId, AssessmentSlot.SlotStatus.EXPIRED);
        return finished + noShows;
    }

    /**
     * ALLOW_REATTEMPT override: the prior attempt is disclaimed (never deleted —
     * its result, submissions, violations and bookings all stay for the audit
     * trail) so the next booking/start is a FRESH attempt. A finished attempt is
     * marked INVALIDATED; an in-flight/pre-start one is marked ABANDONED. Both
     * stop counting against the attempt limit and stop being returned by
     * resolveStartableAttempt, so the reattempt gets a new attempt row, a new
     * slot-linked sequence number and a FRESH frozen question draw.
     */
    public AssessmentAttempt allowReattemptInvalidation(Long assessmentId, Integer userId) {
        AssessmentAttempt attempt = this.attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId)
                .orElse(null);
        if (attempt == null) {
            return null;
        }
        AssessmentAttempt.AttemptStatus current = attempt.getStatus();
        if (current == AssessmentAttempt.AttemptStatus.COMPLETED
                || current == AssessmentAttempt.AttemptStatus.TERMINATED) {
            attempt.setStatus(AssessmentAttempt.AttemptStatus.INVALIDATED);
        } else if (current != AssessmentAttempt.AttemptStatus.ABANDONED
                && current != AssessmentAttempt.AttemptStatus.INVALIDATED
                && current != AssessmentAttempt.AttemptStatus.EXPIRED) {
            attempt.setStatus(AssessmentAttempt.AttemptStatus.ABANDONED);
        }
        // Reset the slot so the student can rebook for a fresh attempt.
        // Without this, the old active slot blocks rebooking in bookSlot().
        AssessmentSlot slot = attempt.getSlot();
        if (slot != null && slot.getStatus() != AssessmentSlot.SlotStatus.CANCELLED) {
            slot.setStatus(AssessmentSlot.SlotStatus.CANCELLED);
            this.slotRepository.save(slot);
            Assessment assessment = this.assessmentRepository.findById(assessmentId).orElse(null);
            if (assessment != null) {
                assessment.setBookedSlots((int) this.slotRepository.countByAssessment_AssessmentIdAndStatusIn(
                        assessmentId, ACTIVE_SLOT_STATUSES));
                this.assessmentRepository.save(assessment);
            }
        }
        return this.attemptRepository.save(attempt);
    }

    /**
     * Marks a single attempt INVALIDATED (used by the MARK_INVALID / INVALIDATE
     * override so the attempt stops counting toward the limit and a fresh attempt
     * can be created — its history remains untouched).
     */
    public void markAttemptInvalid(AssessmentAttempt attempt) {
        if (attempt == null || attempt.getAttemptId() == null) {
            return;
        }
        if (attempt.getStatus() != AssessmentAttempt.AttemptStatus.INVALIDATED) {
            attempt.setStatus(AssessmentAttempt.AttemptStatus.INVALIDATED);
            this.attemptRepository.save(attempt);
        }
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
                .grantedAt(LocalDateTime.now())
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
                                LocalDateTime.now(), newDeadline).toMinutes();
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

        // Verify the slot exists and belongs to this assessment
        AssessmentSlot slot = this.slotRepository.findById(slotId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Slot not found"));
        if (!slot.getAssessment().getAssessmentId().equals(assessmentId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Slot does not belong to this assessment");
        }

        // Find all active (non-terminal) attempts in this slot
        List<AssessmentAttempt.AttemptStatus> activeAttemptStatuses = List.of(
                AssessmentAttempt.AttemptStatus.CREATED,
                AssessmentAttempt.AttemptStatus.ELIGIBLE,
                AssessmentAttempt.AttemptStatus.STARTED,
                AssessmentAttempt.AttemptStatus.IN_PROGRESS);
        List<AssessmentAttempt> activeAttempts = this.attemptRepository
                .findBySlot_SlotIdAndStatusIn(slotId, activeAttemptStatuses);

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
                    .grantedAt(LocalDateTime.now())
                    .isLatest(true)
                    .extensionScope(TimeExtension.ExtensionScope.SLOT)
                    .slot(slot)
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
                                    LocalDateTime.now(), newDeadline).toMinutes();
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
        return this.timeExtensionRepository.findBySlot_SlotIdOrderByGrantedAtDesc(slotId);
    }

    /**
     * Auto-expires this student's bookings whose exam window has ended without a
     * finished attempt (no-show). The booking is closed as EXPIRED (locked) — or
     * COMPLETED when a result already exists — so it can never be started and is
     * excluded from the active-booking checks that would otherwise block a new
     * booking. Mirrors the rules of the hourly sweep (cleanupExpiredSlotBookings),
     * including the finish grace period and the midnight-wrapping guard; this is
     * the lazy, on-demand path so a stale slot cannot hold a rebooking hostage
     * between sweeps.
     */
    private void expireStaleBookings(Assessment assessment, Integer userId) {
        LocalDate today = AssessmentSlotTimeUtil.today();
        LocalTime now = AssessmentSlotTimeUtil.now();
        for (AssessmentSlot slot : this.slotRepository.findByAssessment_AssessmentIdAndStudent_UserIdOrderByBookedAtDesc(assessment.getAssessmentId(), userId)) {
            if (!ACTIVE_SLOT_STATUSES.contains((Object)slot.getStatus())) {
                continue;
            }
            if (slot.getSlotDate() == null || slot.getSlotTime() == null) {
                continue;
            }
            boolean windowEnded;
            if (slot.getSlotDate().isBefore(today)) {
                // Previous-day active bookings are unconditionally stale.
                windowEnded = true;
            } else if (slot.getSlotDate().isAfter(today)) {
                windowEnded = false;
            } else {
                LocalTime slotEnd = slot.getSlotTime().plusMinutes(this.effectiveSlotMinutes(assessment));
                // Midnight-wrapping windows (e.g. 23:00 + 60 min = 00:00) must NOT be
                // expired the instant the window OPENS — slotEnd wraps to 00:00, so
                // "now isAfter slotEnd" is true immediately. The next-day branch above
                // cleans these up once the date rolls.
                boolean wrapsMidnight = slotEnd.isBefore(slot.getSlotTime()) || slotEnd.equals(slot.getSlotTime());
                windowEnded = !wrapsMidnight && now.isAfter(slotEnd.plusSeconds(FINISH_GRACE_SECONDS));
                // If the attempt has a time extension, the effective deadline may
                // push beyond the slot window — respect it.
                if (windowEnded) {
                    AssessmentAttempt slotAttempt = this.attemptRepository
                            .findTopBySlot_SlotIdOrderByAttemptNumberDesc(slot.getSlotId())
                            .orElse(null);
                    if (slotAttempt != null && slotAttempt.getEffectiveDeadlineAt() != null
                            && AssessmentSlotTimeUtil.nowDateTime().isBefore(slotAttempt.getEffectiveDeadlineAt().plusSeconds(FINISH_GRACE_SECONDS))) {
                        windowEnded = false;
                    }
                }
            }
            if (!windowEnded) {
                continue;
            }
            boolean hasResult = this.resultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessment.getAssessmentId(), userId).isPresent();
            slot.setStatus(hasResult ? AssessmentSlot.SlotStatus.COMPLETED : AssessmentSlot.SlotStatus.EXPIRED);
            this.slotRepository.save(slot);
            // Keep the slot-bound attempt in sync with the slot status so
            // resolveStartableAttempt does not return a stale attempt for an
            // expired booking. Without this, a student who rebooks after expiry
            // could still start the old attempt (the slot is EXPIRED but the
            // attempt was still IN_PROGRESS). The hourly cleanupExpiredSlotBookings
            // sweep catches these too, but this early sync prevents the gap.
            AssessmentAttempt slotAttempt = this.attemptRepository
                    .findTopBySlot_SlotIdOrderByAttemptNumberDesc(slot.getSlotId())
                    .orElse(null);
            if (slotAttempt != null
                    && slotAttempt.getStatus() != AssessmentAttempt.AttemptStatus.COMPLETED
                    && slotAttempt.getStatus() != AssessmentAttempt.AttemptStatus.EXPIRED
                    && slotAttempt.getStatus() != AssessmentAttempt.AttemptStatus.TERMINATED
                    && slotAttempt.getStatus() != AssessmentAttempt.AttemptStatus.INVALIDATED
                    && slotAttempt.getStatus() != AssessmentAttempt.AttemptStatus.ABANDONED) {
                if (hasResult) {
                    slotAttempt.setStatus(AssessmentAttempt.AttemptStatus.COMPLETED);
                } else {
                    slotAttempt.setStatus(AssessmentAttempt.AttemptStatus.EXPIRED);
                }
                this.attemptRepository.save(slotAttempt);
                // Cancel any active execution jobs for the expired attempt
                try {
                    this.executionSchedulerService.cancelJobsForAttempt(slotAttempt.getAttemptId());
                } catch (Exception ex) {
                    log.debug("Failed to cancel execution jobs for expired attempt {}: {}", slotAttempt.getAttemptId(), ex.getMessage());
                }
            }
        }
    }

    public List<AssessmentSlot> getStudentSlots(Integer userId) {
        return this.slotRepository.findByStudent_UserIdOrderByBookedAtDesc(userId);
    }

    public List<AssessmentSlot> getAssessmentSlots(Long assessmentId) {
        List<AssessmentSlot> slots = this.slotRepository.findByAssessment_AssessmentIdOrderByBookedAtDesc(assessmentId);
        this.populateAttemptCounts(assessmentId, slots);
        return slots;
    }

    public List<AssessmentSlot> getAssessmentSlots(Long assessmentId, String search, String status, LocalDate slotDate, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        List<AssessmentSlot> slots = this.slotRepository.findByAssessment_AssessmentIdOrderByBookedAtDesc(assessmentId);
        this.populateAttemptCounts(assessmentId, slots);
        return slots.stream().filter(slot -> {
            if (search == null || search.isBlank()) {
                return true;
            }
            String q = search.toLowerCase();
            String name = slot.getStudent() != null && slot.getStudent().getFullName() != null ? slot.getStudent().getFullName().toLowerCase() : "";
            String email = slot.getStudent() != null && slot.getStudent().getEmail() != null ? slot.getStudent().getEmail().toLowerCase() : "";
            return name.contains(q) || email.contains(q);
        }).filter(slot -> {
            if (status == null || status.isBlank()) {
                return true;
            }
            return slot.getStatus().name().equalsIgnoreCase(status);
        }).filter(slot -> slotDate == null || slotDate.equals(slot.getSlotDate())).toList();
    }

    private void populateAttemptCounts(Long assessmentId, List<AssessmentSlot> slots) {
        if (slots.isEmpty()) {
            return;
        }
        Map<Integer, Long> counts = this.resultRepository.countByStudentForAssessment(assessmentId).stream().collect(Collectors.toMap(row -> ((Number)row[0]).intValue(), row -> ((Number)row[1]).longValue()));
        for (AssessmentSlot slot : slots) {
            if (slot.getStudent() == null) continue;
            // Attempts used = finished results + expired (no-show) bookings, so the
            // instructor sees that a missed slot consumed one of the attempts.
            long used = counts.getOrDefault(slot.getStudent().getUserId(), 0L);
            used += this.slotRepository.countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(assessmentId, slot.getStudent().getUserId(), AssessmentSlot.SlotStatus.EXPIRED);
            slot.setAttemptCount(used);
        }
    }

    public List<Map<String, Object>> getSlotSchedule(Long assessmentId) {
        int windowCapacity;
        LocalDate effectiveStart;
        Assessment assessment = this.getAssessmentById(assessmentId);
        ArrayList<Map<String, Object>> days = new ArrayList<Map<String, Object>>();
        LocalDate startDate = assessment.getSlotStartDate() != null ? assessment.getSlotStartDate() : assessment.getScheduledAt().toLocalDate();
        LocalDate endDate = assessment.getSlotEndDate() != null ? assessment.getSlotEndDate() : startDate;
        LocalDate today = AssessmentSlotTimeUtil.today();
        LocalDate localDate = effectiveStart = startDate.isBefore(today) ? today : startDate;
        if (effectiveStart.isAfter(endDate)) {
            return days;
        }
        LocalDate dateCursor = effectiveStart;
        int slotMinutes = this.effectiveSlotMinutes(assessment);
        Map<String, Long> windowCounts = this.slotRepository.findByAssessment_AssessmentIdAndStatusIn(assessmentId, ACTIVE_SLOT_STATUSES).stream().collect(Collectors.groupingBy(slot -> String.valueOf(slot.getSlotDate()) + "|" + slot.getSlotIndex(), Collectors.counting()));
        int n = windowCapacity = this.effectiveWindowCapacity(assessment);
        while (!dateCursor.isAfter(endDate)) {
            ArrayList slots = new ArrayList();
            for (int idx = 1; idx <= this.effectiveSlotCount(assessment); ++idx) {
                LocalTime slotTime = this.resolveSlotTime(assessment, idx);
                LocalTime slotEnd = slotTime.plusMinutes(slotMinutes);
                if (slotEnd.isBefore(slotTime) || slotEnd.equals(slotTime)) continue;
                long bookedCount = windowCounts.getOrDefault(String.valueOf(dateCursor) + "|" + idx, 0L);
                boolean slotIsPast = dateCursor.equals(today) && slotEnd.isBefore(AssessmentSlotTimeUtil.now());
                boolean available = bookedCount < (long)windowCapacity && !slotIsPast;
                LinkedHashMap<String, Object> slot2 = new LinkedHashMap<String, Object>();
                slot2.put("slotIndex", idx);
                slot2.put("slotTime", slotTime.toString());
                slot2.put("label", String.valueOf(slotTime) + " - " + String.valueOf(slotEnd));
                slot2.put("bookedCount", bookedCount);
                slot2.put("capacity", windowCapacity);
                slot2.put("available", available);
                slots.add(slot2);
            }
            LinkedHashMap<String, Object> day = new LinkedHashMap<String, Object>();
            day.put("date", dateCursor.toString());
            day.put("slots", slots);
            days.add(day);
            dateCursor = dateCursor.plusDays(1L);
        }
        return days;
    }

    @Transactional
    public AssessmentSlot createSlotBookingByInstructor(Long assessmentId, AssessmentSlotRequest request, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        if (request == null || request.getSlotDate() == null || request.getSlotIndex() == null) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "slotDate and slotIndex are required");
        }
        Integer userId = request.getUserId();
        if (userId == null && request.getStudentEmail() != null && !request.getStudentEmail().isBlank()) {
            userId = this.userRepository.findByEmail(request.getStudentEmail()).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, STUDENT_NOT_FOUND)).getUserId();
        }
        if (userId == null) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "userId or studentEmail is required");
        }
        return this.bookSlot(assessmentId, userId, request);
    }

    @Transactional
    public AssessmentSlot updateAssessmentSlot(Long slotId, AssessmentSlotRequest request, String instructorEmail) {
        AssessmentSlot slot = (AssessmentSlot)this.slotRepository.findById(slotId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, "Slot booking not found"));
        this.authorizationPolicyService.assertAssessmentOwner(slot.getAssessment().getAssessmentId(), instructorEmail);
        Assessment assessment = slot.getAssessment();
        if (request.getSlotDate() != null || request.getSlotIndex() != null) {
            boolean sameSlot;
            LocalDate targetDate = request.getSlotDate() != null ? request.getSlotDate() : slot.getSlotDate();
            Integer targetIndex = request.getSlotIndex() != null ? request.getSlotIndex() : slot.getSlotIndex();
            this.validateSlotSelection(assessment, targetDate, targetIndex);
            boolean bl = sameSlot = targetDate.equals(slot.getSlotDate()) && targetIndex.equals(slot.getSlotIndex());
            if (!sameSlot) {
                int cap = this.effectiveWindowCapacity(assessment);
                long occ = this.slotRepository.countByAssessment_AssessmentIdAndSlotDateAndSlotIndexAndStatusIn(assessment.getAssessmentId(), targetDate, targetIndex, ACTIVE_SLOT_STATUSES);
                if (occ >= (long)cap) {
                    throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT, "This time slot is full");
                }
            }
            slot.setSlotDate(targetDate);
            slot.setSlotIndex(targetIndex);
            slot.setSlotTime(this.resolveSlotTime(assessment, targetIndex));
        }
        AssessmentSlot.SlotStatus previousStatus = slot.getStatus();
        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            try {
                slot.setStatus(AssessmentSlot.SlotStatus.valueOf(request.getStatus().trim().toUpperCase()));
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Invalid slot status: " + request.getStatus() + ". Expected one of " + java.util.Arrays.toString(AssessmentSlot.SlotStatus.values()));
            }
        }
        AssessmentSlot saved = (AssessmentSlot)this.slotRepository.save(slot);
        assessment.setBookedSlots((int)this.slotRepository.countByAssessment_AssessmentIdAndStatusIn(assessment.getAssessmentId(), ACTIVE_SLOT_STATUSES));
        this.assessmentRepository.save(assessment);
        if (slot.getStatus() != previousStatus) {
            this.auditLogService.logEvent(instructorEmail, this.actorRoleFor(instructorEmail), "ASSESSMENT_SLOT", String.valueOf(slot.getSlotId()), "SLOT_STATUS_CHANGED", Map.of("status", previousStatus.name(), "studentId", saved.getStudent().getUserId()), Map.of("status", slot.getStatus().name(), "studentId", saved.getStudent().getUserId()), null, null, "Instructor changed slot status on the Student Allocations page");
            this.proctoringService.syncActiveSessionToSlotStatus(assessment.getAssessmentId(), saved.getStudent().getUserId(), slot.getStatus());
            if (slot.getStatus() == AssessmentSlot.SlotStatus.COMPLETED) {
                this.finalizeResultFromSubmissions(assessment, saved.getStudent());
            }
        }
        return saved;
    }

    @Transactional
    public void deleteAssessmentSlot(Long slotId, String instructorEmail) {
        AssessmentSlot slot = (AssessmentSlot)this.slotRepository.findById(slotId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, "Slot booking not found"));
        this.authorizationPolicyService.assertAssessmentOwner(slot.getAssessment().getAssessmentId(), instructorEmail);
        Long assessmentId = slot.getAssessment().getAssessmentId();
        Integer studentId = slot.getStudent().getUserId();
        AssessmentSlot.SlotStatus statusBeforeDelete = slot.getStatus();
        if (ACTIVE_SLOT_STATUSES.contains((Object)statusBeforeDelete)) {
            try {
                this.proctoringService.syncActiveSessionToSlotStatus(assessmentId, studentId, AssessmentSlot.SlotStatus.CANCELLED);
            } catch (Exception ex) {
                // Best-effort proctoring teardown — never block slot deletion
                org.slf4j.LoggerFactory.getLogger(AssessmentService.class)
                    .warn("Failed to sync proctoring session for slot {} deletion: {}", slotId, ex.getMessage());
            }
        }
        this.timeExtensionRepository.deleteBySlot_SlotId(slotId);
        this.executionJobRepository.deleteBySubmission_Assessment_AssessmentIdAndSubmission_Student_UserId(assessmentId, studentId);
        this.proctoringViolationRepository.deleteBySession_Assessment_AssessmentIdAndSession_Student_UserId(assessmentId, studentId);
        this.proctoringSessionRepository.deleteByAssessment_AssessmentIdAndStudent_UserId(assessmentId, studentId);
        this.submissionRepository.deleteByAssessment_AssessmentIdAndStudent_UserId(assessmentId, studentId);
        this.resultRepository.deleteByAssessment_AssessmentIdAndStudent_UserId(assessmentId, studentId);
        this.slotRepository.delete(slot);
        Assessment assessment = this.getAssessmentById(assessmentId);
        assessment.setBookedSlots((int)this.slotRepository.countByAssessment_AssessmentIdAndStatusIn(assessmentId, ACTIVE_SLOT_STATUSES));
        this.assessmentRepository.save(assessment);
        this.auditLogService.logEvent(instructorEmail, this.actorRoleFor(instructorEmail), "ASSESSMENT_SLOT", String.valueOf(slot.getSlotId()), "SLOT_DELETED", Map.of("status", statusBeforeDelete.name(), "studentId", studentId, "cascade", "submissions, results, violations, sessions"), null, null, null, "Instructor deleted an assessment slot booking and its related attempt data");
    }

    /**
     * Deletes every booking for an assessment (owner-gated). Each active session
     * is torn down first (releasing AI engine sessions, tokens, cached frames),
     * then all attempt-related records for the booked students are cascade-deleted
     * and the assessment's {@code bookedSlots} counter is resynced to zero — the
     * same rules {@link #deleteAssessmentSlot} applies per slot.
     */
    @Transactional
    public int deleteAllAssessmentSlots(Long assessmentId, String instructorEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        List<AssessmentSlot> slots = this.slotRepository.findByAssessment_AssessmentIdOrderByBookedAtDesc(assessmentId);
        if (slots.isEmpty()) {
            return 0;
        }
        Map<Integer, AssessmentSlot.SlotStatus> studentStatusBefore = new HashMap<Integer, AssessmentSlot.SlotStatus>();
        for (AssessmentSlot slot : slots) {
            Integer studentId = slot.getStudent() != null ? slot.getStudent().getUserId() : null;
            if (studentId == null) {
                continue;
            }
            // First active slot wins for the session teardown decision.
            studentStatusBefore.putIfAbsent(studentId, slot.getStatus());
        }
        for (Map.Entry<Integer, AssessmentSlot.SlotStatus> entry : studentStatusBefore.entrySet()) {
            if (ACTIVE_SLOT_STATUSES.contains((Object)entry.getValue())) {
                try {
                    this.proctoringService.syncActiveSessionToSlotStatus(assessmentId, entry.getKey(), AssessmentSlot.SlotStatus.CANCELLED);
                } catch (Exception ex) {
                    org.slf4j.LoggerFactory.getLogger(AssessmentService.class)
                        .warn("Failed to sync proctoring session for student {} during slot cleanup: {}", entry.getKey(), ex.getMessage());
                }
            }
            this.timeExtensionRepository.deleteByAttempt_Assessment_AssessmentIdAndAttempt_Student_UserId(assessmentId, entry.getKey());
            this.executionJobRepository.deleteBySubmission_Assessment_AssessmentIdAndSubmission_Student_UserId(assessmentId, entry.getKey());
            this.proctoringViolationRepository.deleteBySession_Assessment_AssessmentIdAndSession_Student_UserId(assessmentId, entry.getKey());
            this.proctoringSessionRepository.deleteByAssessment_AssessmentIdAndStudent_UserId(assessmentId, entry.getKey());
            this.submissionRepository.deleteByAssessment_AssessmentIdAndStudent_UserId(assessmentId, entry.getKey());
            this.resultRepository.deleteByAssessment_AssessmentIdAndStudent_UserId(assessmentId, entry.getKey());
        }
        this.timeExtensionRepository.deleteBySlot_Assessment_AssessmentId(assessmentId);
        this.timeExtensionRepository.deleteByAttempt_Assessment_AssessmentId(assessmentId);
        this.slotRepository.deleteAll(slots);
        Assessment assessment = this.getAssessmentById(assessmentId);
        assessment.setBookedSlots(0);
        this.assessmentRepository.save(assessment);
        this.auditLogService.logEvent(instructorEmail, this.actorRoleFor(instructorEmail), "ASSESSMENT_SLOT", String.valueOf(assessmentId), "ALL_SLOTS_DELETED", Map.of("deleted", slots.size(), "cascade", "submissions, results, violations, sessions"), null, null, null, "Instructor deleted all assessment slot bookings and their related attempt data");
        return slots.size();
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private void finalizeResultFromSubmissions(Assessment assessment, User student) {
        Long assessmentId = assessment.getAssessmentId();
        Integer userId = student.getUserId();
        String lockKey = assessmentId + "|" + userId;
        Object object = this.resultFinalizationLocks.computeIfAbsent(lockKey, k -> new Object());
        synchronized (object) {
            if (this.resultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, userId).isPresent()) {
                return;
            }
            AssessmentAttempt attempt = this.resolveCurrentAttempt(assessmentId, userId);
            Long attemptId = attempt != null ? attempt.getAttemptId() : null;
            List<AssessmentSubmission> submissions = this.submissionsForAttempt(assessmentId, userId, attemptId);
            LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion = new LinkedHashMap<Long, AssessmentSubmission>();
            for (AssessmentSubmission sub : submissions) {
                // Detached historical answers (question deleted by the instructor)
                // can no longer be scored — skip them so no NPE and no stale scoring.
                if (sub.getQuestion() == null) continue;
                latestPerQuestion.putIfAbsent(sub.getQuestion().getQuestionId(), sub);
            }
            // Auto-score Linux script answers from the assessment's marked sheet
            // evaluated against the student's container state (best-effort: if the
            // container is gone the submissions stay PENDING and remain excluded,
            // exactly like the manual-review fallback).
            this.evaluateLinuxMarkedSheet(assessment, student, latestPerQuestion);
            // Re-score MCQs and exclude unevaluated script answers exactly like finishAssessment.
            ScoredSubmissions scored = scoreLatestSubmissions(assessmentId, userId, latestPerQuestion);
            double totalScore = scored.totalScore;
            double maxScore = scored.scorable;
            // Negative marking can push totalScore below zero — clamp the displayed
            // percentage at 0 (the student can't score below zero on the report).
            double percentage = maxScore > 0.0 ? Math.max(0.0, totalScore / maxScore * 100.0) : 0.0;
            long existingAttempts = this.resultRepository.countByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId);
            int attemptNumber = attempt != null && attempt.getAttemptNumber() != null
                    ? attempt.getAttemptNumber()
                    : (int)existingAttempts + 1;
            AssessmentResult result = AssessmentResult.builder().assessment(assessment).student(student).attempt(attempt).attemptNumber(attemptNumber).totalScore(totalScore).maxScore(maxScore).percentage(percentage).codeReviewEligible(isCodeReviewEligible(percentage)).published(assessment.getResultVisibility() == Assessment.ResultVisibility.IMMEDIATE).build();
            this.resultRepository.save(result);
            if (attempt != null) {
                attempt.setResult(result);
                attempt.setStatus(AssessmentAttempt.AttemptStatus.COMPLETED);
                attempt.setCompletedAt(LocalDateTime.now());
                this.attemptRepository.save(attempt);
            }
        }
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
        boolean isNew = sub == null;
        if (isNew) {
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
     */
    private ScoredSubmissions scoreLatestSubmissions(Long assessmentId, Integer userId, LinkedHashMap<Long, AssessmentSubmission> latestPerQuestion) {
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
            for (AssessmentQuestion q : this.getAssignedQuestions(assessmentId, userId)) {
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

    @Scheduled(cron="0 0 * * * *")
    @Transactional
    public void cleanupExpiredSlotBookings() {
        LocalDate today = AssessmentSlotTimeUtil.today();
        LocalTime now = AssessmentSlotTimeUtil.now();
        HashSet<Long> affectedAssessmentIds = new HashSet<Long>();
        // Previous-day active slots are unconditionally stale.
        List<AssessmentSlot> overdueActive = new java.util.ArrayList<>(this.slotRepository.findByStatusInAndSlotDateBefore(ACTIVE_SLOT_STATUSES, today));
        // Today's slots are stale only once their exam WINDOW has ended — start
        // time plus the assessment duration — not merely once they have started.
        // Expiring by start time deleted an in-progress slot the moment the clock
        // crossed the top of the hour (even mid-exam) and raced the timer-based
        // auto-submit at the window end, turning its finish into a 403 and leaving
        // the student stuck on the exam screen. The grace window keeps the final
        // submission (which lands at/just after the window end) safe.
        for (AssessmentSlot slot : this.slotRepository.findByStatusInAndSlotDateAndSlotTimeBefore(ACTIVE_SLOT_STATUSES, today, now)) {
            Assessment slotAssessment = slot.getAssessment();
            LocalTime slotEnd = slot.getSlotTime().plusMinutes(this.effectiveSlotMinutes(slotAssessment));
            // Midnight-wrapping windows (e.g. 23:00 + 60 min = 00:00) must NOT be
            // swept at 23:00 — slotEnd wraps to 00:00, so "now is after slotEnd" is
            // true the instant the window OPENS. The next-day query above (slotDate
            // before today) cleans these up once the date rolls, matching the
            // wrapsMidnight guard in enforceSlotTimeOrProctoring.
            boolean wrapsMidnight = slotEnd.isBefore(slot.getSlotTime()) || slotEnd.equals(slot.getSlotTime());
            if (wrapsMidnight) {
                continue;
            }
            if (AssessmentSlotTimeUtil.now().isAfter(slotEnd.plusSeconds(FINISH_GRACE_SECONDS))) {
                // Check if the attempt has a time extension that pushes the
                // effective deadline beyond the slot window. If so, do NOT
                // expire the slot yet — the student still has valid time.
                AssessmentAttempt slotAttempt = this.attemptRepository
                        .findTopBySlot_SlotIdOrderByAttemptNumberDesc(slot.getSlotId())
                        .orElse(null);
                if (slotAttempt != null && slotAttempt.getEffectiveDeadlineAt() != null
                        && AssessmentSlotTimeUtil.nowDateTime().isBefore(slotAttempt.getEffectiveDeadlineAt().plusSeconds(FINISH_GRACE_SECONDS))) {
                    continue;
                }
                overdueActive.add(slot);
            }
        }
        for (AssessmentSlot slot : overdueActive) {
            Long assessmentId = slot.getAssessment().getAssessmentId();
            Integer studentId = slot.getStudent().getUserId();
            affectedAssessmentIds.add(assessmentId);
            // Keep the slot-bound attempt in sync so no pre-start/in-flight attempt
            // survives a swept booking: a no-show slot EXPIRES its attempt (counts
            // against the limit), a finished slot COMPLETES it. Terminal attempts
            // (ABANDONED/INVALIDATED/TERMINATED/EXPIRED/COMPLETED) are never
            // overwritten — their history stays immutable.
            AssessmentAttempt attempt = this.attemptRepository
                    .findTopBySlot_SlotIdOrderByAttemptNumberDesc(slot.getSlotId())
                    .filter(a -> a.getStatus() == AssessmentAttempt.AttemptStatus.CREATED
                            || a.getStatus() == AssessmentAttempt.AttemptStatus.ELIGIBLE
                            || a.getStatus() == AssessmentAttempt.AttemptStatus.STARTED
                            || a.getStatus() == AssessmentAttempt.AttemptStatus.IN_PROGRESS
                            || a.getStatus() == AssessmentAttempt.AttemptStatus.SUBMITTED
                            || a.getStatus() == AssessmentAttempt.AttemptStatus.EVALUATING)
                    .orElse(null);
            boolean hasResult = this.resultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, studentId).isPresent();
            if (hasResult) {
                slot.setStatus(AssessmentSlot.SlotStatus.COMPLETED);
                this.slotRepository.save(slot);
                if (attempt != null) {
                    attempt.setStatus(AssessmentAttempt.AttemptStatus.COMPLETED);
                    this.attemptRepository.save(attempt);
                }
                continue;
            }
            // No-show / unattended booking: close it as EXPIRED (locked) instead of
            // deleting it. The closed booking is kept as an audit record, can never
            // be started, is excluded from every active-booking/capacity count, and
            // counts against the attempt limit so rebooking is only possible when
            // the instructor has enabled reattempts.
            slot.setStatus(AssessmentSlot.SlotStatus.EXPIRED);
            this.slotRepository.save(slot);
            if (attempt != null) {
                attempt.setStatus(AssessmentAttempt.AttemptStatus.EXPIRED);
                this.attemptRepository.save(attempt);
                // Cancel any active execution jobs for this expired attempt
                // to free pool resources (Section 19: Failure Recovery)
                try {
                    this.executionSchedulerService.cancelJobsForAttempt(attempt.getAttemptId());
                } catch (Exception ex) {
                    log.debug("Failed to cancel execution jobs for expired attempt {}: {}", attempt.getAttemptId(), ex.getMessage());
                }
            }
        }
        List<AssessmentSlot> staleCancelled = this.slotRepository.findByStatusInAndSlotDateBefore(List.of(AssessmentSlot.SlotStatus.CANCELLED), today);
        staleCancelled.addAll(this.slotRepository.findByStatusInAndSlotDateAndSlotTimeBefore(List.of(AssessmentSlot.SlotStatus.CANCELLED), today, now));
        if (!staleCancelled.isEmpty()) {
            staleCancelled.forEach(s -> affectedAssessmentIds.add(s.getAssessment().getAssessmentId()));
            this.slotRepository.deleteAll(staleCancelled);
        }
        for (Long assessmentId : affectedAssessmentIds) {
            Assessment assessment = this.getAssessmentById(assessmentId);
            assessment.setBookedSlots((int)this.slotRepository.countByAssessment_AssessmentIdAndStatusIn(assessmentId, ACTIVE_SLOT_STATUSES));
            this.assessmentRepository.save(assessment);
        }
    }

    /**
     * Production lifecycle sweep: assessments that are fully past their last booking
     * window — with no residual active bookings — are auto-promoted to CLOSED
     * (terminal). Runs inside the hourly cleanup so CLOSED rows appear within an
     * hour of the final window's end. Start/booking gates already check
     * {@link Assessment#isOpenForBooking()}, so a CLOSED assessment can no longer
     * be booked or started. Legacy LIVE statuses (SCHEDULED/OPEN/PUBLISHED/
     * IN_PROGRESS) are all swept; historical COMPLETED/CANCELLED/ARCHIVED rows are
     * untouched.
     */
    @Scheduled(cron = "0 15 * * * *")
    @Transactional
    public void closeExpiredAssessments() {
        LocalDateTime nowIst = LocalDateTime.now(AssessmentSlotTimeUtil.SLOT_ZONE);
        LocalDate today = AssessmentSlotTimeUtil.today();
        List<Assessment> open = this.assessmentRepository.findAll().stream()
                .filter(a -> a.getStatus() != null && a.isOpenForBooking())
                .filter(a -> a.getSlotEndDate() != null && a.getSlotStartDate() != null)
                .toList();
        for (Assessment assessment : open) {
            LocalDateTime lastWindowStart = assessment.getSlotEndDate()
                    .atTime(Math.min(assessment.getSlotEndHour() == null ? 0 : assessment.getSlotEndHour(), 23), 0);
            LocalDateTime lastWindowEnd = lastWindowStart.plusMinutes(this.effectiveSlotMinutes(assessment));
            // Midnight-wrapping last windows (e.g. 23:00 + 60 min = 00:00) are not
            // "past" on their own date — they are cleaned once slotEndDate is before
            // today (a head-drop computed here from wall-clock time would close the
            // assessment the moment the window opened).
            boolean fullyPast = assessment.getSlotEndDate().isBefore(today)
                    || (!lastWindowEnd.toLocalDate().isAfter(assessment.getSlotEndDate())
                        && nowIst.isAfter(lastWindowEnd.plusSeconds(FINISH_GRACE_SECONDS)));
            if (fullyPast) {
                long active = this.slotRepository.countByAssessment_AssessmentIdAndStatusIn(
                        assessment.getAssessmentId(), ACTIVE_SLOT_STATUSES);
                if (active == 0) {
                    assessment.setStatus(Assessment.AssessmentStatus.CLOSED);
                    this.assessmentRepository.save(assessment);
                }
            }
        }
    }

    public AssessmentCodeRunResponse runCode(AssessmentCodeSubmitRequest request) {
        boolean belongs;
        if (request.getAssessmentId() == null) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "assessmentId is required to run code");
        }
        Assessment assessment = this.getAssessmentById(request.getAssessmentId());
        AssessmentQuestion question = (AssessmentQuestion)this.questionRepository.findById(request.getQuestionId()).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND));
        boolean bl = belongs = question.getAssessment() != null && question.getAssessment().getAssessmentId().equals(request.getAssessmentId());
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
                    questionMarks = sub.getScore() != null ? marks * sub.getScore() / 100.0 : 0.0;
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
            entry.put("sectionName", q.getSectionName());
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
        Object submitLock;
        Object object = submitLock = SUBMIT_LOCKS.computeIfAbsent(request.getAssessmentId() + ":" + request.getQuestionId() + ":" + request.getUserId(), k -> new Object());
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
            boolean alreadyFinished = existingResult != null && this.slotRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByBookedAtDesc(assessmentId, userId).filter(slot -> slot.getStatus() == AssessmentSlot.SlotStatus.COMPLETED).isPresent();
            if (alreadyFinished) {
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
                if (assessment.getLevel() != null && this.levelProgressionService != null) {
                    try {
                        this.levelProgressionService.evaluateLevelAssessment(
                                userId, assessment.getLevel().getLevelId(), false);
                        log.info("Level progression updated for terminated attempt: levelId={}, student={}",
                                assessment.getLevel().getLevelId(), userId);
                    } catch (Exception ex) {
                        log.warn("Failed to update level progression for terminated attempt on level {} student {}: {}",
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
                attempt.setSubmittedAt(LocalDateTime.now());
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
            ScoredSubmissions scored = scoreLatestSubmissions(assessmentId, userId, latestPerQuestion);
            double totalScore = scored.totalScore;
            double maxScore = scored.scorable;
            ArrayList<AssessmentResultResponse.QuestionSubmissionDetail> details = this.buildQuestionDetails(assessmentId, userId, attemptId);
            // Negative marking can push totalScore below zero — clamp the displayed
            // percentage at 0 (the student can't score below zero on the report).
            double percentage = maxScore > 0.0 ? Math.max(0.0, totalScore / maxScore * 100.0) : 0.0;
            boolean codeReviewEligible = isCodeReviewEligible(percentage);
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
            AssessmentResultResponse finishResult = this.transactionTemplate.execute(status -> {
                if (attemptLimit != null && this.resultRepository.countByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId) >= (long)attemptLimit.intValue()) {
                    throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "Attempt limit reached. You have used all " + attemptLimit + " allowed attempt(s).");
                }
                this.slotRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByBookedAtDesc(assessmentId, userId).ifPresent(slot -> {
                    slot.setStatus(AssessmentSlot.SlotStatus.COMPLETED);
                    this.slotRepository.save(slot);
                    assessment.setBookedSlots((int)this.slotRepository.countByAssessment_AssessmentIdAndStatusIn(assessmentId, ACTIVE_SLOT_STATUSES));
                });
                this.proctoringService.syncActiveSessionToSlotStatus(assessmentId, userId, AssessmentSlot.SlotStatus.COMPLETED);
                AssessmentAttempt finalAttempt = attemptId != null
                        ? this.attemptRepository.findById(attemptId).orElse(null)
                        : null;
                AssessmentResult result = AssessmentResult.builder().assessment(assessment).student(student).attemptNumber(attemptNumber).attempt(finalAttempt).published(assessment.getResultVisibility() == Assessment.ResultVisibility.IMMEDIATE).build();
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
                        finalAttempt.setCompletedAt(LocalDateTime.now());
                        this.attemptRepository.save(finalAttempt);
                    }
                }
                boolean passed = percentage >= (double)(assessment.getPassMarks() != null ? assessment.getPassMarks() : 100);
                if (passed) {
                    this.courseEnrollmentRepository.findByCourse_CourseIdAndStudent_UserId(assessment.getCourse().getCourseId(), userId).ifPresent(enrollment -> {
                        if (!Boolean.TRUE.equals(enrollment.getCompleted())) {
                            enrollment.setCompleted(true);
                            enrollment.setCompletedAt(LocalDateTime.now());
                            this.courseEnrollmentRepository.save(enrollment);
                        }
                    });
                }
                // CRITICAL: Update level progression when assessment is linked to a level
                if (assessment.getLevel() != null && this.levelProgressionService != null) {
                    try {
                        this.levelProgressionService.evaluateLevelAssessment(
                                userId, assessment.getLevel().getLevelId(), passed);
                        log.info("Level progression updated: levelId={}, student={}, passed={}",
                                assessment.getLevel().getLevelId(), userId, passed);
                    } catch (Exception ex) {
                        log.warn("Failed to update level progression for level {} student {}: {}",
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

    private AssessmentResultResponse buildResultResponse(AssessmentResult result, Assessment assessment) {
        return this.buildResultResponse(result, assessment, null);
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
        AssessmentResultResponse.ExecutionSummary executionSummary = this.buildExecutionSummary(assessment.getAssessmentId(), result.getStudent().getUserId(), details, bmCount);
        boolean passed = result.getPercentage() >= (double)(assessment.getPassMarks() != null ? assessment.getPassMarks() : 100);
        return AssessmentResultResponse.builder().resultId(result.getResultId()).assessmentId(assessment.getAssessmentId()).assessmentTitle(assessment.getTitle()).totalScore(result.getTotalScore()).maxScore(result.getMaxScore()).percentage(result.getPercentage()).passed(passed).passMarks(assessment.getPassMarks()).attemptNumber(result.getAttemptNumber()).attemptLimit(assessment.getAttemptLimit()).resultVisibility(assessment.getResultVisibility().name()).published(result.getPublished()).codeReviewEligible(result.getCodeReviewEligible()).reviewStatus(result.getReviewStatus().name()).instructorFeedback(result.getInstructorFeedback()).completedAt(result.getCompletedAt()).bookmarkedCount(bmCount).executionSummary(executionSummary).questionDetails(details).build();
    }

    private AssessmentResultResponse.ExecutionSummary buildExecutionSummary(Long assessmentId, Integer userId, List<AssessmentResultResponse.QuestionSubmissionDetail> details, Integer bookmarkedCount) {
        if (details == null) {
            return null;
        }
        Assessment assessment = this.getAssessmentById(assessmentId);
        List<AssessmentQuestion> assignedQuestions = this.getAssignedQuestions(assessmentId, userId);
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
        int notAttempted = totalQuestions - attempted;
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
        List details = latest.values().stream().map(sub -> AssessmentResultResponse.QuestionSubmissionDetail.builder().questionId(this.resolveQuestionId(sub)).questionTitle(this.resolveQuestionTitle(sub)).difficulty(this.resolveDifficultyName(sub)).sourceCode(Boolean.TRUE.equals(assessment.getShowDetailedResult()) ? sub.getSourceCode() : null).language(sub.getLanguage()).totalTestCases(sub.getTotalTestCases()).totalPassed(sub.getTotalPassed()).score(Boolean.TRUE.equals(assessment.getShowDetailedResult()) ? sub.getScore() : null).status(sub.getStatus().name()).build()).toList();
        Long durationSeconds = null;
        ProctoringDetailsDto proctoring = null;
        if (Boolean.TRUE.equals(assessment.getShowProctoringInfo()) && (proctoring = this.proctoringService.getStudentProctoringDetails(assessmentId, userId)) != null) {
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
        List<AssessmentQuestion> questions = this.getAssignedQuestions(assessmentId, studentId);
        boolean showDetailedResult = Boolean.TRUE.equals(assessment.getShowDetailedResult());
        ArrayList<AssessmentReportResponse.ReportQuestionDetail> questionDetails = new ArrayList<AssessmentReportResponse.ReportQuestionDetail>();
        for (AssessmentQuestion question : questions) {
            AssessmentReportResponse.ReportQuestionDetail.ReportQuestionDetailBuilder detail = AssessmentReportResponse.ReportQuestionDetail.builder().questionId(question.getQuestionId()).questionTitle(question.getTitle()).difficulty(question.getDifficulty().name()).description(question.getDescription()).inputFormat(question.getInputFormat()).outputFormat(question.getOutputFormat()).constraints(question.getConstraints()).sampleInput(question.getSampleInput()).sampleOutput(question.getSampleOutput()).starterCode(question.getStarterCode());
            List expectedTestCases = this.testCaseRepository.findByQuestion_QuestionIdOrderByTestCaseOrderAsc(question.getQuestionId()).stream().map(tc -> AssessmentReportResponse.ExpectedTestCase.builder().testCaseId(tc.getTestCaseId()).input(tc.getInput()).expectedOutput(tc.getExpectedOutput()).hidden(tc.getIsHidden()).testCaseOrder(tc.getTestCaseOrder()).build()).toList();
            detail.expectedTestCases(expectedTestCases);
            AssessmentSubmission sub3 = (AssessmentSubmission)latestSubmissions.get(question.getQuestionId());
            if (sub3 != null) {
                detail.submissionId(sub3.getSubmissionId()).sourceCode(showDetailedResult ? sub3.getSourceCode() : null).language(sub3.getLanguage()).visibleTestsPassed(sub3.getVisibleTestsPassed()).hiddenTestsPassed(sub3.getHiddenTestsPassed()).totalTestCases(sub3.getTotalTestCases()).totalPassed(sub3.getTotalPassed()).score(showDetailedResult ? sub3.getScore() : null).status(sub3.getStatus().name()).output(sub3.getOutput()).error(sub3.getError()).submittedAt(sub3.getSubmittedAt());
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
            questionDetails.add(detail.build());
        }
        ProctoringDetailsDto proctoring = Boolean.TRUE.equals(assessment.getShowProctoringInfo()) ? this.proctoringService.getStudentProctoringDetails(assessmentId, studentId) : null;
        // Per-student timeline: the assessment start/end come from the student's own
        // booked slot (falling back to the scheduled time for non-slot assessments);
        // the submission time is when the student finished.
        LocalDateTime slotStartAt = null;
        LocalDateTime slotEndAt = null;
        AssessmentSlot slot = this.slotRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByBookedAtDesc(assessmentId, studentId).orElse(null);
        if (slot != null && slot.getSlotDate() != null && slot.getSlotTime() != null) {
            slotStartAt = LocalDateTime.of(slot.getSlotDate(), slot.getSlotTime());
            slotEndAt = slotStartAt.plusMinutes(this.effectiveSlotMinutes(assessment));
        } else if (assessment.getScheduledAt() != null) {
            slotStartAt = assessment.getScheduledAt();
            slotEndAt = slotStartAt.plusMinutes(this.effectiveSlotMinutes(assessment));
        }
        LocalDateTime submittedAt = result != null ? result.getCompletedAt() : null;
        AssessmentResultResponse resultResponse = null;
        if (result != null) {
            List detailList = latestSubmissions.values().stream().map(sub -> AssessmentResultResponse.QuestionSubmissionDetail.builder().questionId(this.resolveQuestionId(sub)).questionTitle(this.resolveQuestionTitle(sub)).difficulty(this.resolveDifficultyName(sub)).sourceCode(showDetailedResult ? sub.getSourceCode() : null).language(sub.getLanguage()).totalTestCases(sub.getTotalTestCases()).totalPassed(sub.getTotalPassed()).score(showDetailedResult ? sub.getScore() : null).status(sub.getStatus().name()).build()).toList();
            resultResponse = this.buildResultResponse(result, assessment, detailList);
            resultResponse.setDurationSeconds(proctoring != null ? proctoring.getDurationSeconds() : null);
        }
        return AssessmentReportResponse.builder().assessmentId(assessment.getAssessmentId()).assessmentTitle(assessment.getTitle()).assessmentDescription(assessment.getDescription()).courseTitle(assessment.getCourse() != null ? assessment.getCourse().getTitle() : null).assessmentStatus(assessment.getStatus().name()).scheduledAt(assessment.getScheduledAt()).slotStartAt(slotStartAt).slotEndAt(slotEndAt).submittedAt(submittedAt).durationMinutes(assessment.getDurationMinutes()).venue(assessment.getVenue()).passMarks(assessment.getPassMarks()).attemptLimit(assessment.getAttemptLimit()).resultVisibility(assessment.getResultVisibility().name()).studentId(student.getUserId()).studentName(student.getFullName()).studentEmail(student.getEmail()).rollNumber(student.getRollNumber()).department(student.getDepartment()).program(student.getProgram()).year(student.getYear()).semester(student.getSemester()).avatarUrl(student.getAvatarUrl()).result(resultResponse).proctoring(proctoring).questions(questionDetails).build();
    }

    public List<AssessmentResult> getStudentResults(Integer userId) {
        return this.resultRepository.findByStudent_UserIdOrderByCompletedAtDesc(userId);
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
            CSVPrinter printer = new CSVPrinter(out, CSVFormat.DEFAULT.builder()
                    .setHeader("Assessment", "Student Name", "Student Email", "Attempt", "Total Score", "Max Score", "Percentage (%)", "Passed", "Code Review Eligible", "Review Status", "Published", "Completed At")
                    .build());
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

    private AssessmentResultSettingsResponse buildResultSettings(Assessment assessment) {
        Long assessmentId = assessment.getAssessmentId();
        String kind = this.determineAssessmentKind(assessment);
        int bankSize = assessment.getQuestions() != null ? assessment.getQuestions().size() : 0;
        int totalMarks;
        Integer marksPerQuestion;
        if ("coding".equals(kind)) {
            // Coding: Total Marks = Questions per Attempt × Marks per Question.
            // Marks per Question was auto-derived from the instructor's Total Marks
            // ÷ Questions per Attempt at save time, so the preview reflects the max
            // a student can actually score in one attempt (same effective count as
            // getAssignedQuestions). Falls back to a 100-mark default when never
            // configured.
            Integer perAttempt = assessment.getQuestionCount();
            int effective = (perAttempt != null && perAttempt > 0)
                    ? Math.min(perAttempt.intValue(), bankSize)
                    : bankSize;
            Integer mpq = assessment.getMarksPerQuestion();
            if (mpq != null && mpq > 0 && effective > 0) {
                totalMarks = effective * mpq;
                marksPerQuestion = mpq;
            } else {
                marksPerQuestion = effective > 0 ? (int) Math.ceil(100.0 / effective) : null;
                totalMarks = marksPerQuestion != null ? effective * marksPerQuestion : 100;
            }
        } else {
            // MCQ / Linux: Total Marks = Questions per Attempt × Marks per Question.
            // Questions per Attempt = assessment.questionCount (null → the full
            // bank), capped at the bank size exactly like getAssignedQuestions, so
            // the settings preview matches the max any student can actually score.
            Integer perAttempt = assessment.getQuestionCount();
            Integer mpq = assessment.getMarksPerQuestion();
            if (mpq != null && mpq > 0) {
                int effectiveCount = (perAttempt != null && perAttempt > 0)
                        ? Math.min(perAttempt.intValue(), bankSize)
                        : bankSize;
                totalMarks = effectiveCount * mpq;
            } else {
                // Marks per question not configured — fall back to the sum of the
                // questions' own marks (heterogeneous per-question marks).
                totalMarks = assessment.getQuestions() != null
                        ? assessment.getQuestions().stream()
                                .mapToInt(q -> q.getMarks() != null ? q.getMarks() : 1).sum()
                        : 0;
            }
            marksPerQuestion = assessment.getMarksPerQuestion();
        }
        return AssessmentResultSettingsResponse.builder().assessmentId(assessmentId).passMarks(assessment.getPassMarks()).negativeMarking(assessment.getNegativeMarking()).questionCount(assessment.getQuestionCount()).marksPerQuestion(marksPerQuestion).partialCredit(assessment.getPartialCredit()).totalMarks(totalMarks > 0 ? totalMarks : null).attemptLimit(assessment.getAttemptLimit()).resultVisibility(assessment.getResultVisibility().name()).showProctoringInfo(assessment.getShowProctoringInfo()).showDetailedResult(assessment.getShowDetailedResult()).build();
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
        if (request.getQuestionCount() != null) {
            if (request.getQuestionCount() < 1) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Question count must be at least 1");
            }
            assessment.setQuestionCount(request.getQuestionCount());
        }
        if (request.getAttemptLimit() != null) {
            if (request.getAttemptLimit() < 1) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Attempt limit must be at least 1");
            }
            assessment.setAttemptLimit(request.getAttemptLimit());
        }
        if (request.getResultVisibility() != null) {
            assessment.setResultVisibility(this.parseResultVisibility(request.getResultVisibility()));
        }
        if (request.getShowProctoringInfo() != null) {
            assessment.setShowProctoringInfo(request.getShowProctoringInfo());
        }
        if (request.getShowDetailedResult() != null) {
            assessment.setShowDetailedResult(request.getShowDetailedResult());
        }
        if (request.getMarksPerQuestion() != null) {
            if (request.getMarksPerQuestion() < 1) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Marks per question must be at least 1");
            }
            assessment.setMarksPerQuestion(request.getMarksPerQuestion());
        }
        if (request.getPartialCredit() != null) {
            if (request.getPartialCredit() < 0) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Partial credit cannot be negative");
            }
            assessment.setPartialCredit(request.getPartialCredit());
        }
        this.assessmentRepository.save(assessment);
        // Push the configured marks down to every question so the instructor's
        // setting governs scoring end-to-end: Total Marks = Marks per Question ×
        // Questions per Attempt. Coding derives Marks per Question automatically
        // from the instructor's Total Marks and Questions per Attempt (capped at
        // the bank size), so the two can never be configured inconsistently.
        // MCQ/Linux apply the instructor's exact marks-per-question value.
        String kind = this.determineAssessmentKind(assessment);
        if (assessment.getQuestions() != null && !assessment.getQuestions().isEmpty()) {
            int bankSize = assessment.getQuestions().size();
            if ("coding".equals(kind)) {
                Integer perAttempt = assessment.getQuestionCount();
                int effective = (perAttempt != null && perAttempt > 0)
                        ? Math.min(perAttempt.intValue(), bankSize)
                        : bankSize;
                int baseTotal = 100;
                if (request.getTotalMarks() != null && request.getTotalMarks() > 0) {
                    baseTotal = request.getTotalMarks();
                } else if (assessment.getMarksPerQuestion() != null && effective > 0) {
                    // Total Marks not sent — preserve the previously derived total.
                    baseTotal = effective * assessment.getMarksPerQuestion();
                }
                int marksEach = (int) Math.ceil((double) baseTotal / effective);
                for (AssessmentQuestion q : assessment.getQuestions()) {
                    q.setMarks(marksEach);
                }
                assessment.setMarksPerQuestion(marksEach);
                this.assessmentRepository.save(assessment);
            } else if (request.getMarksPerQuestion() != null) {
                for (AssessmentQuestion q : assessment.getQuestions()) {
                    q.setMarks(request.getMarksPerQuestion());
                }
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
     * Code review eligibility rule: score must be at least 90% AND below 99%.
     * A perfect (or near-perfect) result has no room for meaningful review.
     *  89.99 -> not eligible, 90-98.99 -> eligible, 99+ -> not eligible.
     */
    private static boolean isCodeReviewEligible(double percentage) {
        return percentage >= 90.0 && percentage < 99.0;
    }

    @Transactional
    public AssessmentResult submitCodeReviewRequest(Long resultId, String studentEmail, String studentComment) {
        AssessmentResult result = (AssessmentResult)this.resultRepository.findById(resultId).orElseThrow(() -> new ResponseStatusException((HttpStatusCode)HttpStatus.NOT_FOUND, RESULT_NOT_FOUND));
        if (result.getStudent() == null || !studentEmail.equalsIgnoreCase(result.getStudent().getEmail())) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "You can only request a review on your own result");
        }
        // Live eligibility recomputed from the score: 90 <= score < 99. The stored
        // flag predates the 90-99 rule, so a stale eligible=true on a 99-100% result
        // (or eligible=false on a 90-98.99% result) must not be trusted.
        double pct = result.getPercentage() == null ? 0.0 : result.getPercentage();
        if (!isCodeReviewEligible(pct) || !Boolean.TRUE.equals(result.getCodeReviewEligible())) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "Code review is available for scores of 90% and above, up to 99%");
        }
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
                .filter(r -> isCodeReviewEligible(r.getPercentage() == null ? 0.0 : r.getPercentage()))
                .filter(r -> r.getReviewStatus() != AssessmentResult.ReviewStatus.PENDING)
                .toList();
        return results.stream().map(this::toReviewableSubmissionResponse).toList();
    }

    private ReviewableSubmissionResponse toReviewableSubmissionResponse(AssessmentResult result) {
        User student = result.getStudent();
        Assessment assessment = result.getAssessment();
        List<AssessmentSubmission> submissions = this.submissionRepository.findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(assessment.getAssessmentId(), student.getUserId());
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
        Assessment assessment = this.getAssessmentById(assessmentId);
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
        int skipped = 0;
        String lastOutput = "";
        String lastError = "";
        String maxCpuTime = null;
        String maxMemory = null;
        int maxTests = this.maxTestsPerExecution > 0 ? this.maxTestsPerExecution : testCases.size();
        int executed = 0;
        for (AssessmentTestCase tc : testCases) {
            if (executed >= maxTests) {
                ++skipped;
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

    private void validateSlotSelection(Assessment assessment, LocalDate slotDate, Integer slotIndex) {
        LocalDate endDate;
        LocalDate startDate = assessment.getSlotStartDate() != null ? assessment.getSlotStartDate() : assessment.getScheduledAt().toLocalDate();
        LocalDate localDate = endDate = assessment.getSlotEndDate() != null ? assessment.getSlotEndDate() : startDate;
        if (slotDate.isBefore(startDate) || slotDate.isAfter(endDate)) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Selected date is outside allowed slot schedule");
        }
        int slotCount = this.effectiveSlotCount(assessment);
        if (slotIndex < 1 || slotIndex > slotCount) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "slotIndex must be between 1 and " + slotCount);
        }
        LocalTime slotTime = this.resolveSlotTime(assessment, slotIndex);
        LocalTime slotEnd = slotTime.plusMinutes(this.effectiveSlotMinutes(assessment));
        if (slotEnd.isBefore(slotTime) || slotEnd.equals(slotTime)) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Selected slot crosses midnight and is not available");
        }
        LocalDate today = AssessmentSlotTimeUtil.today();
        if (slotDate.isBefore(today)) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Cannot book a slot in the past");
        }
        if (slotDate.equals(today) && slotEnd.isBefore(AssessmentSlotTimeUtil.now())) {
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Selected slot time has already passed");
        }
    }

    /**
     * Server-side cross-assessment time-overlap validation for the same student.
     * Prevents a new booking whose exam window overlaps an existing active booking
     * for a DIFFERENT assessment on the same date.
     *
     * Overlap rule: existingStart < newEnd AND existingEnd > newStart
     *
     * Different assessments with non-overlapping times (e.g. 10:00–11:00 vs
     * 11:00–12:00) remain bookable. Only true time conflicts are rejected.
     * Same-assessment duplicate bookings are already blocked by the caller.
     */
    private void validateNoTimeOverlap(Assessment newAssessment, Integer studentId,
                                       LocalDate slotDate, LocalTime newSlotTime) {
        int newDuration = this.effectiveSlotMinutes(newAssessment);
        LocalTime newStart = newSlotTime;
        LocalTime newEnd = newSlotTime.plusMinutes(newDuration);
        // Midnight-wrapping slots (e.g. 23:00 + 60 = 00:00): skip overlap check
        // because the wrap guard in the caller already blocks these.
        if (newEnd.isBefore(newStart) || newEnd.equals(newStart)) {
            return;
        }
        // Fetch ALL active slots for this student on the requested date.
        List<AssessmentSlot> existingSlots = this.slotRepository
                .findByStudent_UserIdAndSlotDateAndStatusIn(studentId, slotDate, ACTIVE_SLOT_STATUSES);
        for (AssessmentSlot existing : existingSlots) {
            // Skip same-assessment slots — already blocked by the active-booking check above.
            if (existing.getAssessment().getAssessmentId().equals(newAssessment.getAssessmentId())) {
                continue;
            }
            Assessment existingAssessment = existing.getAssessment();
            int existingDuration = this.effectiveSlotMinutes(existingAssessment);
            LocalTime existingStart = existing.getSlotTime();
            if (existingStart == null) continue;
            LocalTime existingEnd = existingStart.plusMinutes(existingDuration);
            // Midnight-wrapping existing slots: cannot overlap a non-wrapping new slot
            // because the existing window starts in one day and ends in the next.
            if (existingEnd.isBefore(existingStart) || existingEnd.equals(existingStart)) {
                continue;
            }
            // Standard interval overlap: existingStart < newEnd AND existingEnd > newStart
            if (existingStart.isBefore(newEnd) && existingEnd.isAfter(newStart)) {
                throw new ResponseStatusException((HttpStatusCode)HttpStatus.CONFLICT,
                    "You already have another assessment scheduled during this time ("
                        + existingStart + " - " + existingEnd + " on "
                        + (existingAssessment.getTitle() != null ? existingAssessment.getTitle() : "another assessment")
                        + "). Please choose a non-overlapping slot.");
            }
        }
    }

    private LocalTime resolveSlotTime(Assessment assessment, Integer slotIndex) {
        int startHour = assessment.getSlotStartHour() != null ? assessment.getSlotStartHour() : 9;
        return LocalTime.of(startHour, 0).plusHours((long)slotIndex.intValue() - 1L);
    }

    private int effectiveSlotCount(Assessment assessment) {
        int start = assessment.getSlotStartHour() != null ? assessment.getSlotStartHour() : 9;
        int end = assessment.getSlotEndHour() != null ? assessment.getSlotEndHour() : 18;
        return Math.max(1, end - start);
    }

    private int effectiveSlotMinutes(Assessment assessment) {
        return assessment.getDurationMinutes() != null && assessment.getDurationMinutes() > 0 ? assessment.getDurationMinutes() : 60;
    }

    private void enforceSlotTimeOrProctoring(Assessment assessment, Integer userId) {
        this.enforceSlotTimeOrProctoring(assessment, userId, 0L);
    }

    private void enforceSlotTimeOrProctoring(Assessment assessment, Integer userId, long graceSeconds) {
        boolean wrapsMidnight;
        List<AssessmentSlot.SlotStatus> activeStatuses = ACTIVE_SLOT_STATUSES;
        AssessmentSlot slot = this.slotRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdAndSlotDateAndStatusIn(assessment.getAssessmentId(), userId, AssessmentSlotTimeUtil.today(), activeStatuses).orElse(null);
        if (assessment.getSlotStartHour() == null) {
            // Non-slot-scheduled assessments have no exam window to enforce.
            return;
        }
        if (slot == null) {
            // Slot-scheduled assessments require an active booking for TODAY. A missing
            // slot means the student is outside their exam window — previously this
            // returned silently, letting an enrolled student pull the full question set
            // and run/submit code on any day outside their slot.
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "No active slot booking for today. Please book a slot first.");
        }

        // Determine the effective deadline for this attempt
        // First, try to find the active attempt and use its effective deadline (which includes extensions)
        AssessmentAttempt attempt = this.resolveStartableAttempt(assessment.getAssessmentId(), userId, slot.getSlotId());
        LocalDateTime effectiveDeadline = null;
        if (attempt != null && attempt.getEffectiveDeadlineAt() != null) {
            effectiveDeadline = attempt.getEffectiveDeadlineAt();
        }

        // Fall back to slot end time if no extended deadline
        if (effectiveDeadline == null) {
            effectiveDeadline = slot.getSlotDate().atTime(slot.getSlotTime()).plusMinutes(this.effectiveSlotMinutes(assessment));
        }

        // Check if the effective deadline has passed (with grace period)
        if (AssessmentSlotTimeUtil.nowDateTime().isAfter(effectiveDeadline.plusSeconds(graceSeconds))) {
            // Only mark slot as COMPLETED if we're using the original slot deadline
            // (not an extended one) to avoid confusing slot status with attempt deadline
            if (attempt == null || attempt.getEffectiveDeadlineAt() == null) {
                slot.setStatus(AssessmentSlot.SlotStatus.COMPLETED);
                this.slotRepository.save(slot);
            }
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.FORBIDDEN, "Exam time has ended. Submission is closed.");
        }
    }

    private void validateCompilersWithinType(AssessmentType type, String allowedCompilers) {
        if (type == null || type.getAllowedCompilerList().isEmpty() || allowedCompilers == null || allowedCompilers.isBlank()) {
            return;
        }
        List<String> permitted = type.getAllowedCompilerList();
        List<String> chosen = Arrays.stream(allowedCompilers.split(",")).map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toList());
        for (String c : chosen) {
            if (permitted.contains(c.toLowerCase())) continue;
            throw new ResponseStatusException((HttpStatusCode)HttpStatus.BAD_REQUEST, "Compiler not permitted for this assessment type (configured by Admin): " + c);
        }
    }
}
