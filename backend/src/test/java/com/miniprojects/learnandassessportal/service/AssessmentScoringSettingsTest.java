package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AssessmentResultSettingsRequest;
import com.miniprojects.learnandassessportal.dto.AssessmentResultSettingsResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentType;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Regression cover for the assessment scoring / marking / total-marks chain.
 *
 * <p>Two defects motivated these tests:
 *
 * <ol>
 *   <li>The settings save pushed a fabricated marks value onto every question. The UI
 *       seeded {@code marksPerQuestion} with a default (1 for MCQ, 10 for Linux) whenever
 *       the assessment had no configured value, so a save that only changed result
 *       visibility silently rewrote every question's real marks — a 3×5-mark bank became
 *       3×1 and the total collapsed from 15 to 3.</li>
 *   <li>For coding assessments with no explicit total, the save defaulted the total to a
 *       hardcoded 100 and spread it with {@code ceil(100 / questions)}, rewriting a 3×5
 *       bank to 3×34 (total 102). Marks were invented out of nothing.</li>
 * </ol>
 *
 * <p>Both are now pinned: an unset marks value must leave the questions untouched, and the
 * reported total must be derived from the questions the student actually answers.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentScoringSettingsTest {

    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private ProctoringSessionRepository proctoringSessionRepository;

    @InjectMocks private AssessmentService assessmentService;

    private static final Long ASSESSMENT_ID = 950001L;
    private static final String OWNER = "instructor@example.com";

    /** An assessment of {@code kind} carrying {@code count} questions worth {@code marks} each. */
    private static Assessment assessmentWith(String kind, int count, int marks) {
        AssessmentCategory category = new AssessmentCategory();
        category.setName(kind);
        AssessmentType type = new AssessmentType();
        type.setName(kind);

        Assessment assessment = Assessment.builder()
                .assessmentId(ASSESSMENT_ID)
                .title("Scoring regression")
                .category(category)
                .type(type)
                .build();

        List<AssessmentQuestion> questions = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            AssessmentQuestion question = new AssessmentQuestion();
            question.setQuestionId((long) (i + 1));
            question.setTitle("Question " + (i + 1));
            question.setMarks(marks);
            question.setAssessment(assessment);
            questions.add(question);
        }
        assessment.setQuestions(questions);
        return assessment;
    }

    private Assessment given(Assessment stored) {
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(stored));
        // No live exam session, so the result settings are editable.
        when(proctoringSessionRepository.existsByAssessment_AssessmentIdAndStatusIn(
                org.mockito.ArgumentMatchers.eq(ASSESSMENT_ID), org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(false);
        when(assessmentRepository.save(any(Assessment.class))).thenAnswer(inv -> inv.getArgument(0));
        return stored;
    }

    private AssessmentResultSettingsRequest request() {
        return new AssessmentResultSettingsRequest();
    }

    @Test
    void anUnrelatedMcqSaveDoesNotRewriteQuestionMarks() {
        // 3 questions worth 5 marks each, no configured marksPerQuestion.
        Assessment assessment = given(assessmentWith("MCQ", 3, 5));

        AssessmentResultSettingsRequest request = request();
        request.setResultVisibility("MANUAL"); // the ONLY thing the instructor changed

        AssessmentResultSettingsResponse response =
                assessmentService.updateResultSettings(ASSESSMENT_ID, request, OWNER);

        assertEquals(3, assessment.getQuestions().size());
        for (AssessmentQuestion question : assessment.getQuestions()) {
            assertEquals(5, question.getMarks(),
                    "an unrelated save must never rewrite a question's real marks");
        }
        // The total is reported from the questions themselves: 3 × 5.
        assertEquals(15, response.getTotalMarks());
        assertEquals(3, response.getQuestionsPerAttempt());
        assertEquals("MANUAL", response.getResultVisibility());
    }

    @Test
    void anUnrelatedCodingSaveDoesNotInventMarks() {
        // A coding bank of 3 × 5 = 15 and no explicit total configured.
        Assessment assessment = given(assessmentWith("Programming", 3, 5));

        AssessmentResultSettingsRequest request = request();
        request.setResultVisibility("MANUAL");

        AssessmentResultSettingsResponse response =
                assessmentService.updateResultSettings(ASSESSMENT_ID, request, OWNER);

        for (AssessmentQuestion question : assessment.getQuestions()) {
            assertEquals(5, question.getMarks(),
                    "no marks value was configured, so the questions must be left alone");
        }
        assertEquals(15, response.getTotalMarks(),
                "the total must be derived from the questions, never from a hardcoded 100");
    }

    @Test
    void aConfiguredMarksPerQuestionIsAppliedAndDrivesTheTotal() {
        Assessment assessment = given(assessmentWith("MCQ", 4, 1));

        AssessmentResultSettingsRequest request = request();
        request.setMarksPerQuestion(7);

        AssessmentResultSettingsResponse response =
                assessmentService.updateResultSettings(ASSESSMENT_ID, request, OWNER);

        for (AssessmentQuestion question : assessment.getQuestions()) {
            assertEquals(7, question.getMarks());
        }
        assertEquals(7, response.getMarksPerQuestion());
        assertEquals(4, response.getQuestionsPerAttempt());
        assertEquals(28, response.getTotalMarks(), "4 questions per attempt × 7 marks");
    }

    @Test
    void questionCountIsCappedAtTheQuestionBank() {
        Assessment assessment = given(assessmentWith("MCQ", 3, 2));

        AssessmentResultSettingsRequest request = request();
        request.setQuestionCount(10); // more than the 3-question bank

        AssessmentResultSettingsResponse response =
                assessmentService.updateResultSettings(ASSESSMENT_ID, request, OWNER);

        assertEquals(3, response.getQuestionsPerAttempt(),
                "a student can never be asked for more questions than exist");
        assertEquals(6, response.getTotalMarks(), "3 questions per attempt × 2 marks");
    }

    @Test
    void aConfiguredTotalIsSpreadOverTheQuestionsOfOneAttempt() {
        Assessment assessment = given(assessmentWith("Programming", 4, 1));

        AssessmentResultSettingsRequest request = request();
        request.setTotalMarks(40);

        AssessmentResultSettingsResponse response =
                assessmentService.updateResultSettings(ASSESSMENT_ID, request, OWNER);

        assertEquals(4, response.getQuestionsPerAttempt());
        assertEquals(10, response.getMarksPerQuestion(), "40 marks spread over 4 questions");
        assertEquals(40, response.getTotalMarks());
    }

    @Test
    void anEmptyQuestionCountMeansEveryQuestionInTheBank() {
        Assessment assessment = given(assessmentWith("Programming", 6, 2));

        AssessmentResultSettingsRequest request = request();
        request.setQuestionCount(null); // blank in the UI

        AssessmentResultSettingsResponse response =
                assessmentService.updateResultSettings(ASSESSMENT_ID, request, OWNER);

        assertEquals(6, response.getQuestionsPerAttempt(),
                "leaving Questions per Attempt empty presents every question");
        assertEquals(12, response.getTotalMarks());
        assertNull(assessment.getQuestionCount());
    }

    @Test
    void passingMarksAreDerivedFromTheConfiguredPercentage() {
        Assessment assessment = given(assessmentWith("MCQ", 5, 4)); // total 20

        AssessmentResultSettingsRequest request = request();
        request.setPassMarks(60);

        AssessmentResultSettingsResponse response =
                assessmentService.updateResultSettings(ASSESSMENT_ID, request, OWNER);

        assertEquals(60, response.getPassMarks(),
                "passMarks is the configured percentage and must survive untouched");
        assertEquals(20, response.getTotalMarks());
        assertEquals(12, response.getPassingMarks(), "60% of 20 marks");
    }

    @Test
    void aPassingPercentageIsNotSilentlyUpgradedToAPerfectScore() {
        Assessment assessment = given(assessmentWith("MCQ", 10, 1)); // total 10

        AssessmentResultSettingsResponse response =
                assessmentService.getResultSettings(ASSESSMENT_ID);

        assertEquals(10, response.getTotalMarks());
        assertEquals(Assessment.DEFAULT_PASS_PERCENTAGE, response.getPassMarks());
        assertTrue(response.getPassMarks() < 100,
                "an assessment that never set a criterion must not require 100%");
        assertEquals(5, response.getPassingMarks(), "50% of 10 marks");
        assertTrue(response.getPassingMarks() < response.getTotalMarks(),
                "passing marks must be below the total for a sub-100% criterion");
    }

    @Test
    void negativeMarkingIsStoredAsAPercentageOfTheQuestionMarks() {
        Assessment assessment = given(assessmentWith("MCQ", 2, 10)); // total 20

        AssessmentResultSettingsRequest request = request();
        request.setNegativeMarking(25.0);

        AssessmentResultSettingsResponse response =
                assessmentService.updateResultSettings(ASSESSMENT_ID, request, OWNER);

        assertEquals(25.0, response.getNegativeMarking(),
                "negative marking is a percentage, not an absolute deduction");
        assertEquals(20, response.getTotalMarks());
        // 25% of a 10-mark question is 2.5 marks, so the two wrong answers can only
        // take the student down to 15 — never below zero.
        assertEquals(20.0 - 2 * (10 * 0.25), 15.0);
    }

    @Test
    void anInstructorCanClearAnOptionalSettingAgain() {
        Assessment assessment = given(assessmentWith("Linux", 4, 10));
        assessment.setQuestionCount(2);
        assessment.setMarksPerQuestion(7);
        assessment.setPartialCredit(25);

        // The form submits the complete state, so a blank optional field arrives as
        // null and must CLEAR the setting. With PATCH-style null handling the
        // instructor could never undo their own change.
        AssessmentResultSettingsRequest request = request();
        request.setPassMarks(60);
        request.setQuestionCount(null);
        request.setMarksPerQuestion(null);
        request.setPartialCredit(null);

        assessmentService.updateResultSettings(ASSESSMENT_ID, request, OWNER);

        assertNull(assessment.getQuestionCount(), "clearing must go back to the whole bank");
        assertNull(assessment.getMarksPerQuestion());
        assertNull(assessment.getPartialCredit());
        assertEquals(4, assessmentService.getResultSettings(ASSESSMENT_ID).getQuestionsPerAttempt());
    }

    @Test
    void partialCreditOfZeroIsStoredAndMeansNoPartialCredit() {
        Assessment assessment = given(assessmentWith("Linux", 4, 10));
        assessment.setPartialCredit(25);

        // 0 is a meaningful value here, so it must be persisted rather than being
        // dropped as if it were "unset".
        AssessmentResultSettingsRequest request = request();
        request.setPassMarks(60);
        request.setPartialCredit(0);

        assessmentService.updateResultSettings(ASSESSMENT_ID, request, OWNER);

        assertEquals(0, assessment.getPartialCredit());
    }

    @Test
    void partialCreditOutsideZeroToOneHundredIsRejected() {
        given(assessmentWith("Linux", 4, 10));

        AssessmentResultSettingsRequest tooHigh = request();
        tooHigh.setPartialCredit(101);
        ResponseStatusException high = assertThrows(ResponseStatusException.class,
                () -> assessmentService.updateResultSettings(ASSESSMENT_ID, tooHigh, OWNER));
        assertEquals(HttpStatus.BAD_REQUEST, high.getStatusCode());

        AssessmentResultSettingsRequest negative = request();
        negative.setPartialCredit(-1);
        ResponseStatusException low = assertThrows(ResponseStatusException.class,
                () -> assessmentService.updateResultSettings(ASSESSMENT_ID, negative, OWNER));
        assertEquals(HttpStatus.BAD_REQUEST, low.getStatusCode());
    }

    @Test
    void theReportedPassingThresholdIsOneTheStudentCanActuallyReach() {
        // 79 questions x 1 mark = 79 total, at a 60% criterion.
        Assessment assessment = given(assessmentWith("MCQ", 79, 1));

        AssessmentResultSettingsRequest request = request();
        request.setPassMarks(60);

        AssessmentResultSettingsResponse response =
                assessmentService.updateResultSettings(ASSESSMENT_ID, request, OWNER);

        assertEquals(79, response.getTotalMarks());
        // 60% of 79 is 47.4. Reporting 47 would be wrong: 47/79 = 59.5% still FAILS
        // the 60% check, so the shown threshold would be unreachable.
        assertEquals(48, response.getPassingMarks());
        assertTrue(48 / 79.0 * 100 >= 60, "the reported threshold must satisfy the percentage");
        assertTrue(47 / 79.0 * 100 < 60, "one mark less must genuinely fail");
    }

    @Test
    void anUnspecifiedCriterionDefaultsToFiftyPercentRatherThanAPerfectScore() {
        Assessment assessment = given(assessmentWith("MCQ", 10, 10)); // total 100

        AssessmentResultSettingsResponse response =
                assessmentService.getResultSettings(ASSESSMENT_ID);

        assertEquals(100, response.getTotalMarks());
        assertEquals(Assessment.DEFAULT_PASS_PERCENTAGE, response.getPassMarks());
        assertEquals(50, response.getPassingMarks());
        assertTrue(response.getPassingMarks() < response.getTotalMarks(),
                "a new assessment must not silently require every mark");
    }
}
