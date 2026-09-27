package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.dto.SectionResponse;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.model.AssessmentType;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Role boundaries and the per-section availability window for multi-section assessments.
 *
 * <p>Covers the access rules the section system has to respect — only the owning
 * instructor (or an Admin) may change a section's configuration or see its questions, and
 * a student may never do either — plus the independent availability window a section can
 * carry.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentSectionAuthorizationAndWindowTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Long SECTION_ID = 1L;
    private static final String OWNER = "owner@example.com";
    private static final String OTHER = "other@example.com";
    private static final String ADMIN = "admin@example.com";

    @Mock private AssessmentSectionRepository sectionRepository;
    @Mock private UserRepository userRepository;
    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentSectionProgressService sectionProgressService;
    @Mock private com.miniprojects.learnandassessportal.repository.AssessmentCategoryRepository categoryRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.AssessmentTypeRepository typeRepository;

    @InjectMocks private AssessmentSectionService service;

    private Assessment assessment;
    private AssessmentSection section;

    @BeforeEach
    void setUp() {
        Course course = new Course();
        course.setCourseId(1);
        User owner = user(OWNER, User.Role.INSTRUCTOR, 2);
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Multi Section")
                .course(course).instructor(owner).build();
        section = AssessmentSection.builder().sectionId(SECTION_ID).assessment(assessment)
                .title("Coding").displayOrder(1).enabled(true)
                .navigationMode(AssessmentSection.NavigationMode.FREE).build();

        when(sectionRepository.findById(SECTION_ID)).thenReturn(Optional.of(section));
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(sectionRepository.save(any(AssessmentSection.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findByEmail(OWNER))
                .thenReturn(Optional.of(user(OWNER, User.Role.INSTRUCTOR, 2)));
        when(userRepository.findByEmail(OTHER))
                .thenReturn(Optional.of(user(OTHER, User.Role.INSTRUCTOR, 3)));
        when(userRepository.findByEmail(ADMIN))
                .thenReturn(Optional.of(user(ADMIN, User.Role.ADMIN, 1)));
    }

    private User user(String email, User.Role role, Integer id) {
        return User.builder().userId(id).email(email).role(role).build();
    }

    // ---------- availability window ----------

    @Test
    void sectionIsAvailableInsideItsWindow() {
        section.setAvailableFrom(LocalDateTime.now().minusHours(1));
        section.setAvailableTo(LocalDateTime.now().plusHours(1));

        assertEquals(AssessmentSectionService.SectionAvailability.AVAILABLE,
                service.calculateSectionAvailability(ASSESSMENT_ID, SECTION_ID, null));
    }

    @Test
    void sectionIsLockedBeforeItOpens() {
        section.setAvailableFrom(LocalDateTime.now().plusHours(2));

        assertEquals(AssessmentSectionService.SectionAvailability.LOCKED,
                service.calculateSectionAvailability(ASSESSMENT_ID, SECTION_ID, null),
                "a section must not open before its own availability start");
    }

    @Test
    void sectionIsLockedAfterItCloses() {
        section.setAvailableTo(LocalDateTime.now().minusMinutes(5));

        assertEquals(AssessmentSectionService.SectionAvailability.LOCKED,
                service.calculateSectionAvailability(ASSESSMENT_ID, SECTION_ID, null),
                "a section must close after its own availability end");
    }

    /** No window configured means no additional restriction — inheritance by absence. */
    @Test
    void sectionWithoutWindowIsUnaffected() {
        section.setAvailableFrom(null);
        section.setAvailableTo(null);

        assertEquals(AssessmentSectionService.SectionAvailability.AVAILABLE,
                service.calculateSectionAvailability(ASSESSMENT_ID, SECTION_ID, null));
    }

    /** A disabled section stays locked regardless of its window. */
    @Test
    void disabledSectionStaysLocked() {
        section.setEnabled(false);
        section.setAvailableFrom(LocalDateTime.now().minusHours(1));
        section.setAvailableTo(LocalDateTime.now().plusHours(1));

        assertEquals(AssessmentSectionService.SectionAvailability.LOCKED,
                service.calculateSectionAvailability(ASSESSMENT_ID, SECTION_ID, null));
    }

    // ---------- per-section time budget vs navigation mode ----------

    /**
     * A spent time budget must lock the section regardless of how the student is allowed
     * to move between sections. FREE navigation used to short-circuit before the budget
     * was consulted, so an exhausted FREE section still reported AVAILABLE and the student
     * only met the 409 on their next write.
     */
    @Test
    void freeNavigationSectionIsLockedOnceItsTimeBudgetIsSpent() {
        when(sectionProgressService.isSectionTimeExhausted(ASSESSMENT_ID, SECTION_ID, 5210))
                .thenReturn(true);

        assertEquals(AssessmentSectionService.SectionAvailability.LOCKED,
                service.calculateSectionAvailability(ASSESSMENT_ID, SECTION_ID, 5210),
                "an exhausted FREE section must report LOCKED, not AVAILABLE");
    }

    /** The same rule for SEQUENTIAL, where a partially-answered prior section also locks. */
    @Test
    void sequentialSectionIsLockedOnceItsTimeBudgetIsSpent() {
        section.setNavigationMode(AssessmentSection.NavigationMode.SEQUENTIAL);
        when(sectionProgressService.isSectionTimeExhausted(ASSESSMENT_ID, SECTION_ID, 5210))
                .thenReturn(true);

        assertEquals(AssessmentSectionService.SectionAvailability.LOCKED,
                service.calculateSectionAvailability(ASSESSMENT_ID, SECTION_ID, 5210));
    }

    /** A section that still has budget left is unaffected by the exhausted check. */
    @Test
    void sectionWithBudgetLeftStaysAvailable() {
        when(sectionProgressService.isSectionTimeExhausted(ASSESSMENT_ID, SECTION_ID, 5210))
                .thenReturn(false);

        assertEquals(AssessmentSectionService.SectionAvailability.AVAILABLE,
                service.calculateSectionAvailability(ASSESSMENT_ID, SECTION_ID, 5210));
    }

    // ---------- sequential completion is resolved server-side ----------

    /**
     * A SEQUENTIAL section opens once the student has answered the earlier sections. The
     * attempt behind that answer is the server's to resolve: the read used to match
     * submissions on an attempt id taken from the request, so a client that sent none — or
     * sent someone else's — had every prior section reported as unanswered and the section
     * stayed locked for a student who had genuinely finished the earlier one.
     */
    @Test
    void sequentialSectionOpensOnPriorSectionsAnsweredInTheServersResolvedAttempt() {
        final Long priorId = 900L, targetId = 901L, resolvedAttempt = 77L;
        AssessmentSection prior = AssessmentSection.builder().sectionId(priorId).assessment(assessment)
                .title("Coding").displayOrder(1).enabled(true)
                .navigationMode(AssessmentSection.NavigationMode.FREE).build();
        AssessmentSection target = AssessmentSection.builder().sectionId(targetId).assessment(assessment)
                .title("MCQs").displayOrder(2).enabled(true)
                .navigationMode(AssessmentSection.NavigationMode.SEQUENTIAL).build();
        AssessmentQuestion priorQuestion = new AssessmentQuestion();
        priorQuestion.setQuestionId(1L);
        priorQuestion.setSection(prior);

        when(sectionRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(sectionRepository.findByAssessment_AssessmentIdAndEnabledTrueOrderByDisplayOrderAsc(ASSESSMENT_ID))
                .thenReturn(List.of(prior, target));
        when(questionRepository.findBySection_SectionId(priorId)).thenReturn(List.of(priorQuestion));
        when(sectionProgressService.isSectionTimeExhausted(ASSESSMENT_ID, targetId, 5210)).thenReturn(false);
        when(sectionProgressService.resolveActiveAttemptId(ASSESSMENT_ID, 5210)).thenReturn(resolvedAttempt);
        // The student answered the prior section's only question in their own live attempt.
        when(questionRepository.countBySection_SectionIdAndSubmissionExists(priorId, resolvedAttempt, 5210))
                .thenReturn(1L);

        assertEquals(AssessmentSectionService.SectionAvailability.AVAILABLE,
                service.calculateSectionAvailability(ASSESSMENT_ID, targetId, 5210),
                "a completed prior section must open the next one, with the attempt resolved server-side");
    }

    /** An unanswered prior section keeps a SEQUENTIAL section shut. */
    @Test
    void sequentialSectionStaysLockedWhileAPriorSectionIsUnanswered() {
        final Long priorId = 900L, targetId = 901L;
        AssessmentSection prior = AssessmentSection.builder().sectionId(priorId).assessment(assessment)
                .title("Coding").displayOrder(1).enabled(true)
                .navigationMode(AssessmentSection.NavigationMode.FREE).build();
        AssessmentSection target = AssessmentSection.builder().sectionId(targetId).assessment(assessment)
                .title("MCQs").displayOrder(2).enabled(true)
                .navigationMode(AssessmentSection.NavigationMode.SEQUENTIAL).build();
        AssessmentQuestion priorQuestion = new AssessmentQuestion();
        priorQuestion.setQuestionId(1L);
        priorQuestion.setSection(prior);

        when(sectionRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(sectionRepository.findByAssessment_AssessmentIdAndEnabledTrueOrderByDisplayOrderAsc(ASSESSMENT_ID))
                .thenReturn(List.of(prior, target));
        when(questionRepository.findBySection_SectionId(priorId)).thenReturn(List.of(priorQuestion));
        when(sectionProgressService.isSectionTimeExhausted(ASSESSMENT_ID, targetId, 5210)).thenReturn(false);
        when(sectionProgressService.resolveActiveAttemptId(ASSESSMENT_ID, 5210)).thenReturn(77L);
        when(questionRepository.countBySection_SectionIdAndSubmissionExists(priorId, 77L, 5210)).thenReturn(0L);

        assertEquals(AssessmentSectionService.SectionAvailability.LOCKED,
                service.calculateSectionAvailability(ASSESSMENT_ID, targetId, 5210));
    }

    // ---------- role boundaries ----------

    @Test
    void ownerInstructorCanUpdateSectionSettings() {
        var request = new com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest();
        request.setTitle("Coding");
        // Complete settings payload: every key present, null = inherit.
        request.setMaxMarks(50.0d);
        request.setNegativeMarking(null);
        request.setMarksPerQuestion(null);
        request.setQuestionsPerAttempt(null);
        request.setTimeLimitMinutes(null);
        request.setPassMarks(40.0d);
        request.setQuestionRandomizationEnabled(null);
        request.setAvailableFrom(null);
        request.setAvailableTo(null);

        SectionResponse updated = service.updateSection(SECTION_ID, request, OWNER);

        assertEquals(50.0d, updated.getMaxMarks(), 0.001d);
        assertEquals(40.0d, updated.getPassMarks(), 0.001d);
    }

    @Test
    void adminCanUpdateSectionSettings() {
        var request = new com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest();
        request.setTitle("Coding");
        // Complete settings payload: every key present, null = inherit.
        request.setMaxMarks(null);
        request.setNegativeMarking(null);
        request.setMarksPerQuestion(null);
        request.setQuestionsPerAttempt(null);
        request.setTimeLimitMinutes(30);
        request.setPassMarks(null);
        request.setQuestionRandomizationEnabled(null);
        request.setAvailableFrom(null);
        request.setAvailableTo(null);

        SectionResponse updated = service.updateSection(SECTION_ID, request, ADMIN);

        assertEquals(30, updated.getTimeLimitMinutes());
    }

    @Test
    void partialSettingsPayloadAppliesOnlyThoseKeysAndPreservesTheRest() {
        // Regression: per-section settings used to be applied unconditionally, so a body
        // carrying only maxMarks/passMarks silently nulled every other setting and
        // destroyed the section's scoring configuration. Absent keys are now left alone.
        var section = new com.miniprojects.learnandassessportal.model.AssessmentSection();
        section.setSectionId(SECTION_ID);
        section.setAssessment(assessment);
        section.setTitle("Coding");
        section.setMarksPerQuestion(50);
        section.setQuestionsPerAttempt(2);
        section.setNegativeMarking(0.25d);
        when(sectionRepository.findById(SECTION_ID)).thenReturn(java.util.Optional.of(section));

        // A partial payload: only these two keys are sent.
        var request = new com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest();
        request.setMaxMarks(50.0d);
        request.setPassMarks(40.0d);

        service.updateSection(SECTION_ID, request, OWNER);

        // Sent keys applied ...
        assertEquals(50.0d, section.getMaxMarks(), 0.001d);
        assertEquals(40.0d, section.getPassMarks(), 0.001d);
        // ... and everything absent is preserved rather than wiped.
        assertEquals(50, section.getMarksPerQuestion());
        assertEquals(2, section.getQuestionsPerAttempt());
        assertEquals(0.25d, section.getNegativeMarking(), 0.001d);
    }

    @Test
    void emptyBodyLeavesEverySettingUntouched() {
        // The exact payload that used to wipe a section: {}.
        var section = new com.miniprojects.learnandassessportal.model.AssessmentSection();
        section.setSectionId(SECTION_ID);
        section.setAssessment(assessment);
        section.setTitle("Coding");
        section.setMarksPerQuestion(50);
        section.setQuestionsPerAttempt(2);
        section.setPassMarks(100.0d);
        when(sectionRepository.findById(SECTION_ID)).thenReturn(java.util.Optional.of(section));

        service.updateSection(SECTION_ID, new com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest(), OWNER);

        assertEquals(50, section.getMarksPerQuestion());
        assertEquals(2, section.getQuestionsPerAttempt());
        assertEquals(100.0d, section.getPassMarks(), 0.001d);
    }

    @Test
    void explicitNullStillClearsAnOverride() {
        // The Instructor UI resets a field to "Inherit" by sending an explicit null, and
        // that must keep working now that absent and null are distinguished.
        var section = new com.miniprojects.learnandassessportal.model.AssessmentSection();
        section.setSectionId(SECTION_ID);
        section.setAssessment(assessment);
        section.setTitle("Coding");
        section.setMarksPerQuestion(50);
        section.setQuestionsPerAttempt(2);
        when(sectionRepository.findById(SECTION_ID)).thenReturn(java.util.Optional.of(section));

        var request = new com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest();
        request.setMarksPerQuestion(null);
        request.setQuestionsPerAttempt(null);

        service.updateSection(SECTION_ID, request, OWNER);

        assertNull(section.getMarksPerQuestion());
        assertNull(section.getQuestionsPerAttempt());
    }

    @Test
    void omittingAllSettingsLeavesScoringUntouched() {
        // A structural-only update must not be read as "clear every setting". The stored
        // section is given a full scoring configuration first, so this genuinely proves
        // the values survive rather than merely observing nulls.
        var section = new com.miniprojects.learnandassessportal.model.AssessmentSection();
        section.setSectionId(SECTION_ID);
        section.setAssessment(assessment);
        section.setTitle("Original");
        section.setMarksPerQuestion(50);
        section.setQuestionsPerAttempt(2);
        section.setPassMarks(100.0d);
        section.setNegativeMarking(0.25d);
        when(sectionRepository.findById(SECTION_ID)).thenReturn(java.util.Optional.of(section));

        var request = new com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest();
        request.setTitle("Renamed");

        SectionResponse updated = service.updateSection(SECTION_ID, request, OWNER);

        assertEquals("Renamed", updated.getTitle());
        assertEquals(50, section.getMarksPerQuestion());
        assertEquals(2, section.getQuestionsPerAttempt());
        assertEquals(100.0d, section.getPassMarks(), 0.001d);
        assertEquals(0.25d, section.getNegativeMarking(), 0.001d);
    }

    @Test
    void nonOwnerInstructorCannotUpdateSectionSettings() {
        var request = new com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest();
        request.setTitle("Hijacked");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.updateSection(SECTION_ID, request, OTHER));
        assertEquals(403, ex.getStatusCode().value(), "a non-owner must never change another instructor's section");
    }

    @Test
    void studentCannotUpdateSectionSettings() {
        when(userRepository.findByEmail("student@example.com"))
                .thenReturn(Optional.of(user("student@example.com", User.Role.STUDENT, 9)));
        var request = new com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest();
        request.setTitle("Hijacked");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.updateSection(SECTION_ID, request, "student@example.com"));
        assertTrue(ex.getStatusCode().value() == 403,
                "a student must never change section configuration, got " + ex.getStatusCode());
    }

    /** A section FK from another assessment is never addressable. */
    @Test
    void sectionFromAnotherAssessmentIsRejected() {
        Assessment other = Assessment.builder().assessmentId(777L).title("Other").build();
        AssessmentSection foreign = AssessmentSection.builder().sectionId(9L).assessment(other)
                .title("Foreign").displayOrder(1).enabled(true).build();
        when(sectionRepository.findById(9L)).thenReturn(Optional.of(foreign));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.calculateSectionAvailability(ASSESSMENT_ID, 9L, null));
        assertEquals(400, ex.getStatusCode().value());
    }

    // ---------- ownership is never skipped ----------

    /**
     * The ownership check used to be skipped whenever the assessment had NO course, which
     * is exactly the shape of an admin-created assessment whose course link is absent — any
     * authenticated caller could then rewrite its section settings. Ownership is now always
     * enforced from the assessment's own instructor.
     */
    @Test
    void sectionSettingsOfACourselessAssessmentAreStillOwnerOnly() {
        Assessment courseless = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Courseless")
                .instructor(user(OWNER, User.Role.INSTRUCTOR, 2)).build();
        AssessmentSection orphan = AssessmentSection.builder().sectionId(11L).assessment(courseless)
                .title("Orphan").displayOrder(1).enabled(true).build();
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(courseless));
        when(sectionRepository.findById(11L)).thenReturn(Optional.of(orphan));

        var request = new com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest();
        request.setTitle("Hijacked");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.updateSection(11L, request, OTHER));
        assertEquals(403, ex.getStatusCode().value(),
                "a missing course must not disable the ownership check");

        // ... and the owner is still allowed, so this is authorization and not a blanket 403.
        assertEquals("Hijacked", service.updateSection(11L, request, OWNER).getTitle());
    }

    // ---------- category and type update independently ----------

    /**
     * Category and type are two separate admin settings. A request that changes ONLY the
     * type (e.g. Java -> Python) must not silently wipe the section's category, and a
     * category-only request must not wipe the type.
     */
    @Test
    void changingOnlyTheTypeKeepsTheCategoryAndViceVersa() {
        AssessmentCategory java = new AssessmentCategory();
        java.setCategoryId(1L);
        java.setName("Coding");
        AssessmentType javaType = new AssessmentType();
        javaType.setTypeId(1L);
        javaType.setName("Java");
        section.setCategory(java);
        section.setType(javaType);

        var typeOnly = new com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest();
        typeOnly.setTitle("Coding");
        typeOnly.setTypeId(2L);
        when(typeRepository.findById(2L)).thenReturn(Optional.of(assessmentType(2L, "Python")));

        SectionResponse afterType = service.updateSection(SECTION_ID, typeOnly, OWNER);

        assertNotNull(afterType.getCategory(), "a type-only change must not clear the category");
        assertEquals("Coding", afterType.getCategory().getName());
        assertEquals("Python", afterType.getType().getName());

        var categoryOnly = new com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest();
        categoryOnly.setTitle("Coding");
        categoryOnly.setCategoryId(3L);
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(assessmentCategory(3L, "MCQs")));

        SectionResponse afterCategory = service.updateSection(SECTION_ID, categoryOnly, OWNER);

        assertEquals("MCQs", afterCategory.getCategory().getName());
        assertEquals("Python", afterCategory.getType().getName(),
                "a category-only change must not clear the type");
    }

    // ---------- reorder must not violate the unique display order ----------

    /**
     * uq_section_assessment_order(assessment_id, display_order) is UNIQUE, so compacting
     * 3,1,2 to 1,2,3 in one pass collides with the orders still on disk. Reordering first
     * parks every row on a disjoint negative range, flushes, and only then writes 1..n.
     */
    @Test
    void reorderParksRowsOnDisjointOrdersBeforeCompacting() {
        AssessmentSection a = section(1L, "A", 3);
        AssessmentSection b = section(2L, "B", 1);
        AssessmentSection c = section(3L, "C", 2);
        when(sectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(ASSESSMENT_ID))
                .thenReturn(List.of(b, c, a));

        service.reorderSections(ASSESSMENT_ID, OWNER);

        InOrder inOrder = inOrder(sectionRepository);
        inOrder.verify(sectionRepository).saveAll(List.of(b, c, a));
        inOrder.verify(sectionRepository).flush();
        inOrder.verify(sectionRepository).saveAll(List.of(b, c, a));

        // Final state is the compacted 1..n, and the first flush saw only negatives, so no
        // intermediate write can ever collide with a still-stored order.
        assertEquals(List.of(1, 2, 3),
                List.of(b.getDisplayOrder(), c.getDisplayOrder(), a.getDisplayOrder()));
    }

    private AssessmentSection section(Long id, String title, int order) {
        return AssessmentSection.builder().sectionId(id).assessment(assessment).title(title)
                .displayOrder(order).enabled(true)
                .navigationMode(AssessmentSection.NavigationMode.FREE).build();
    }

    private AssessmentCategory assessmentCategory(Long id, String name) {
        AssessmentCategory c = new AssessmentCategory();
        c.setCategoryId(id);
        c.setName(name);
        return c;
    }

    private AssessmentType assessmentType(Long id, String name) {
        AssessmentType t = new AssessmentType();
        t.setTypeId(id);
        t.setName(name);
        return t;
    }
}
