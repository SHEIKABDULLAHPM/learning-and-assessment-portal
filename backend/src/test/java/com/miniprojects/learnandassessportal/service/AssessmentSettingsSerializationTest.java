package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.miniprojects.learnandassessportal.dto.CreateAssessmentRequest;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.AssessmentTestCase;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Regression cover for the HTTP 500 on PUT /api/assessments/{id}/settings.
 *
 * <p>The endpoint used to hand the live managed {@link Assessment} straight back to the
 * controller. Once the transaction closed, Jackson walked
 * {@code questions[].section} and hit an uninitialised {@link AssessmentSection} proxy
 * ("No serializer found for ... ByteBuddyInterceptor"), so every save failed. The same raw
 * return also exposed hidden test cases, which every read path strips.
 *
 * <p>These tests pin the contract: the service must return a sanitised, detached copy that
 * serialises cleanly, carries no section proxy, and leaks no hidden test cases.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentSettingsSerializationTest {

    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;

    @InjectMocks private AssessmentService assessmentService;

    private static final Long ASSESSMENT_ID = 6098L;
    private static final String OWNER = "instructor@example.com";

    /**
     * A section linked back to its assessment — the exact shape that produced the
     * recursive/corrupt JSON seen on the section endpoints.
     */
    private static Assessment assessmentWithSectionLinkedQuestion() {
        Assessment assessment = Assessment.builder()
                .assessmentId(ASSESSMENT_ID)
                .title("Assessment C1L1")
                .description("before")
                .level(new CourseLevel())
                .build();

        AssessmentSection section = new AssessmentSection();
        section.setSectionId(22L);
        section.setTitle("codng");
        section.setAssessment(assessment); // back-reference: must never reach Jackson

        AssessmentQuestion question = new AssessmentQuestion();
        question.setQuestionId(1L);
        question.setTitle("Reverse a string");
        question.setSection(section);
        question.setSectionName("codng");
        question.setCorrectAnswer("hidden-answer-key");

        List<AssessmentTestCase> cases = new ArrayList<>();
        cases.add(AssessmentTestCase.builder().testCaseId(1L).input("abc").expectedOutput("cba").isHidden(false).testCaseOrder(1).build());
        cases.add(AssessmentTestCase.builder().testCaseId(2L).input("xyz").expectedOutput("SECRET-EXPECTED").isHidden(true).testCaseOrder(2).build());
        question.setTestCases(cases);

        assessment.setQuestions(new ArrayList<>(List.of(question)));
        return assessment;
    }

    private Assessment saveWith(Assessment stored) {
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(stored));
        when(authorizationPolicyService.requireUser(OWNER)).thenReturn(new User());
        when(assessmentRepository.save(any(Assessment.class))).thenAnswer(inv -> inv.getArgument(0));
        return stored;
    }

    @Test
    void updateSettingsReturnsDetachedSanitisedCopy() {
        Assessment managed = saveWith(assessmentWithSectionLinkedQuestion());

        CreateAssessmentRequest request = new CreateAssessmentRequest();
        request.setTitle("Assessment C1L1");
        request.setDescription("after");

        Assessment result = assessmentService.updateAssessmentSettings(ASSESSMENT_ID, request, OWNER);

        // A detached copy, not the live managed entity that Jackson used to choke on.
        assertNotSame(managed, result, "must not return the live managed entity");
        assertEquals("after", result.getDescription(), "the update must still be applied");

        AssessmentQuestion returned = result.getQuestions().get(0);
        // No lazy section proxy may travel into the response; the display value is carried
        // by sectionName / effectiveSectionName instead.
        assertNull(returned.getSection(), "section proxy must not be serialised");
        assertEquals("codng", returned.getSectionName());
        assertNull(returned.getCorrectAnswer(), "correctAnswer must be stripped");
    }

    @Test
    void updateSettingsHidesHiddenTestCases() {
        saveWith(assessmentWithSectionLinkedQuestion());

        CreateAssessmentRequest request = new CreateAssessmentRequest();
        request.setTitle("Assessment C1L1");
        request.setDescription("after");

        Assessment result = assessmentService.updateAssessmentSettings(ASSESSMENT_ID, request, OWNER);

        List<AssessmentTestCase> returned = result.getQuestions().get(0).getTestCases();
        assertEquals(1, returned.size(), "hidden test case must be dropped");
        assertTrue(returned.stream().noneMatch(tc -> Boolean.TRUE.equals(tc.getIsHidden())));
        assertTrue(returned.stream().noneMatch(tc -> "SECRET-EXPECTED".equals(tc.getExpectedOutput())));
    }

    @Test
    void updateSettingsResultSerialisesCleanly() throws Exception {
        saveWith(assessmentWithSectionLinkedQuestion());

        CreateAssessmentRequest request = new CreateAssessmentRequest();
        request.setTitle("Assessment C1L1");
        request.setDescription("after");

        Assessment result = assessmentService.updateAssessmentSettings(ASSESSMENT_ID, request, OWNER);
        // Spring Boot auto-registers JSR-310 for LocalDateTime; mirror that here.
        ObjectMapper mapper = JsonMapper.builder()
                .addModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();

        // The failure mode was a serialisation error, so assert serialisation succeeds.
        String json = assertDoesNotThrow(() -> mapper.writeValueAsString(result));
        assertTrue(json.contains("\"title\":\"Assessment C1L1\""));
        assertTrue(json.contains("\"sectionName\":\"codng\""));
        // No section object, and no hidden expected output in the payload.
        assertTrue(json.contains("\"section\":null"), "section must serialise as null, not as a proxy graph");
        assertTrue(!json.contains("SECRET-EXPECTED"), "hidden test-case output must not be serialised");
        assertTrue(!json.contains("hidden-answer-key"), "correctAnswer must not be serialised");
    }

    @Test
    void ensureForCourseReturnsSanitisedCopyForExistingAssessment() {
        Assessment managed = saveWith(assessmentWithSectionLinkedQuestion());
        when(assessmentRepository.findFirstByCourse_CourseIdOrderByCreatedAtDesc(1)).thenReturn(Optional.of(managed));

        Assessment result = assessmentService.ensureAssessmentForCourse(1, OWNER);

        assertNotSame(managed, result, "existing-assessment path must return a sanitised copy too");
        assertNull(result.getQuestions().get(0).getSection());
        assertEquals(1, result.getQuestions().get(0).getTestCases().size(), "hidden test case must be dropped");
    }
}
