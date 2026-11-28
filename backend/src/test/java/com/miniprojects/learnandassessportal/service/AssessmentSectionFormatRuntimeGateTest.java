package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.AssessmentSubmission;
import com.miniprojects.learnandassessportal.model.AssessmentType;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentTestCaseRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringPolicyRepository;
import com.miniprojects.learnandassessportal.dto.SectionResponse;
import com.miniprojects.learnandassessportal.util.QuestionFormatResolver;
import com.miniprojects.learnandassessportal.dto.AssessmentCodeSubmitRequest;
import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * A multi-section assessment may hold a Coding, an MCQ <em>and</em> a Linux section at once.
 * Every runtime decision therefore has to come from the question's OWN section, never from
 * the assessment's single category/type.
 *
 * <p>Bug: the exam shell, the code gates and the Linux grader all read the
 * assessment-level kind, so in a mixed paper
 * <ul>
 *   <li>a Linux section inside a Coding-typed assessment was unanswerable — the student was
 *       shown the code editor and the container was refused with
 *       "This assessment does not use a Linux environment";</li>
 *   <li>a Coding section inside a Linux-typed assessment was given the script panel;</li>
 *   <li>the Linux grader walked questions positionally, so bundled verifier {@code q1.sh}..{@code q10.sh}
 *       could grade a coding question as Failed and overwrite its real result;</li>
 *   <li>unanswered Linux tasks were still added to the auto-scored denominator, so a coding
 *       student could never reach a passing percentage.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentSectionFormatRuntimeGateTest {

    private static final Long ASSESSMENT_ID = 6098L;

    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentSubmissionRepository submissionRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentSectionRepository assessmentSectionRepository;
    @Mock private ProctoringPolicyRepository proctoringPolicyRepository;
    @Mock private LinuxEnvironmentService linuxEnvironmentService;
    @Mock private AssessmentSectionProgressService sectionProgressService;
    @Mock private AssessmentTestCaseRepository testCaseRepository;

    @InjectMocks private AssessmentService service;

    // ---------- format resolution: section first, assessment as fallback ----------

    /**
     * A Linux section inside a Coding-typed assessment must resolve as Linux, and a Coding
     * section inside a Linux-typed assessment as Coding. The section wins.
     */
    @Test
    void questionFormatComesFromItsOwnSectionNotTheAssessment() {
        Assessment codingTyped = assessmentWithType("Coding", "Java");
        AssessmentSection linuxInCodingPaper = section("Linux Tasks", QuestionFormatResolver.LINUX);
        AssessmentQuestion linuxQ = question(1L, "L1", linuxInCodingPaper);
        assertEquals(QuestionFormatResolver.LINUX, QuestionFormatResolver.fromQuestion(linuxQ),
                "a Linux section inside a Coding-typed assessment must resolve as Linux");
        assertTrue(QuestionFormatResolver.isLinuxCapable(codingTyped, List.of(linuxInCodingPaper)),
                "one Linux section makes the assessment Linux-capable");

        Assessment linuxTyped = assessmentWithType("Linux", "System Administration");
        AssessmentSection codingInLinuxPaper = section("Java Coding", QuestionFormatResolver.CODING);
        AssessmentQuestion codingQ = question(2L, "C1", codingInLinuxPaper);
        assertEquals(QuestionFormatResolver.CODING, QuestionFormatResolver.fromQuestion(codingQ),
                "a Coding section inside a Linux-typed assessment must resolve as Coding");
        assertTrue(QuestionFormatResolver.isLinuxCapable(linuxTyped, List.of(codingInLinuxPaper)),
                "a Linux-typed assessment stays Linux-capable for its other sections");
    }

    /** A legacy question with no section link falls back to the assessment's own format. */
    @Test
    void legacyQuestionWithoutASectionFallsBackToTheAssessment() {
        Assessment linuxTyped = assessmentWithType("Linux", "System Administration");
        AssessmentQuestion legacy = AssessmentQuestion.builder().questionId(9L).assessment(linuxTyped)
                .title("legacy").marks(10).build();

        assertEquals(QuestionFormatResolver.LINUX, QuestionFormatResolver.fromQuestion(legacy),
                "a pre-section question must keep behaving as the assessment did");
    }

    /** A Coding paper with no Linux anywhere is not Linux-capable — the container stays closed. */
    @Test
    void purelyCodingAssessmentIsNotLinuxCapable() {
        Assessment codingTyped = assessmentWithType("Coding", "Java");
        List<AssessmentSection> sections = List.of(
                section("Java Coding", QuestionFormatResolver.CODING),
                section("MCQs", QuestionFormatResolver.MCQ));

        assertFalse(QuestionFormatResolver.isLinuxCapable(codingTyped, sections),
                "with no Linux section and a non-Linux assessment there is nothing to run");
    }

    // ---------- scoring: Linux questions are excluded from the denominator ----------

    /**
     * Unanswered Linux tasks are manual-review questions and must NOT dilute the
     * auto-scored percentage. The student below answers both coding questions perfectly;
     * the two Linux tasks are untouched. They must not be counted as zero.
     */
    @Test
    void unansweredLinuxQuestionsAreNotAddedToTheScoredDenominator() throws Exception {
        Assessment assessment = assessmentWithType("Coding", "Java");
        AssessmentSection coding = section("Java Coding", QuestionFormatResolver.CODING);
        AssessmentSection linux = section("Linux Tasks", QuestionFormatResolver.LINUX);
        AssessmentQuestion c1 = question(1L, "C1", coding);
        AssessmentQuestion c2 = question(2L, "C2", coding);
        AssessmentQuestion l1 = question(3L, "L1", linux);
        AssessmentQuestion l2 = question(4L, "L2", linux);

        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(assessmentSectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(ASSESSMENT_ID))
                .thenReturn(List.of(coding, linux));
        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(ASSESSMENT_ID))
                .thenReturn(List.of(c1, c2, l1, l2));
        stubQuestionLookup(c1, c2, l1, l2);

        LinkedHashMap<Long, AssessmentSubmission> latest = new LinkedHashMap<>();
        latest.put(1L, submission(c1, 100d, AssessmentSubmission.SubmissionStatus.PASSED));
        latest.put(2L, submission(c2, 100d, AssessmentSubmission.SubmissionStatus.PASSED));
        // l1 / l2 deliberately absent — the student never touched them.

        ScoredSubmissions scored = score(assessment, latest);

        assertEquals(20.0d, scored.scorable, 0.001d,
                "only the two coding questions (10 marks each) are auto-scored; the untouched "
                        + "Linux tasks must not be added to the denominator");
        assertEquals(20.0d, scored.totalScore, 0.001d);
        assertEquals(100.0d, scored.percentage(), 0.001d,
                "2/2 coding questions correct = 100%; the untouched Linux tasks must not drag it down");
    }

    /**
     * A Linux task the student did answer is still reported as pending manual review and is
     * likewise kept out of the auto-scored denominator, so passing the coding part is not
     * punished for a manually-graded task.
     */
    @Test
    void answeredButPendingLinuxTaskStaysOutOfTheAutoScoredDenominator() throws Exception {
        Assessment assessment = assessmentWithType("Coding", "Java");
        AssessmentSection coding = section("Java Coding", QuestionFormatResolver.CODING);
        AssessmentSection linux = section("Linux Tasks", QuestionFormatResolver.LINUX);
        AssessmentQuestion c1 = question(1L, "C1", coding);
        AssessmentQuestion l1 = question(3L, "L1", linux);

        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(assessmentSectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(ASSESSMENT_ID))
                .thenReturn(List.of(coding, linux));
        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(ASSESSMENT_ID))
                .thenReturn(List.of(c1, l1));
        stubQuestionLookup(c1, l1);

        LinkedHashMap<Long, AssessmentSubmission> latest = new LinkedHashMap<>();
        latest.put(1L, submission(c1, 100d, AssessmentSubmission.SubmissionStatus.PASSED));
        latest.put(3L, submission(l1, 0d, AssessmentSubmission.SubmissionStatus.PENDING));

        ScoredSubmissions scored = score(assessment, latest);

        assertEquals(10.0d, scored.scorable, 0.001d,
                "the pending Linux task is excluded from the auto-scored maximum");
        assertEquals(100.0d, scored.percentage(), 0.001d,
                "a pending, manually-graded Linux task must not count as a wrong answer");
    }

    /**
     * The reverse guard: an unanswered MCQ question in the same mixed paper IS still added to
     * the denominator. Only Linux-format questions are excluded, so the existing
     * unanswered-top-up behaviour is untouched for every other format.
     */
    @Test
    void unansweredMcqQuestionInAMixedPaperIsStillScored() throws Exception {
        Assessment assessment = assessmentWithType("Coding", "Java");
        AssessmentSection coding = section("Java Coding", QuestionFormatResolver.CODING);
        AssessmentSection mcq = section("MCQs", QuestionFormatResolver.MCQ);
        AssessmentQuestion c1 = question(1L, "C1", coding);
        AssessmentQuestion m1 = question(2L, "M1", mcq);

        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(assessmentSectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(ASSESSMENT_ID))
                .thenReturn(List.of(coding, mcq));
        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(ASSESSMENT_ID))
                .thenReturn(List.of(c1, m1));
        stubQuestionLookup(c1, m1);

        LinkedHashMap<Long, AssessmentSubmission> latest = new LinkedHashMap<>();
        latest.put(1L, submission(c1, 100d, AssessmentSubmission.SubmissionStatus.PASSED));

        ScoredSubmissions scored = score(assessment, latest);

        assertEquals(20.0d, scored.scorable, 0.001d,
                "an unanswered MCQ question is still added to the denominator");
        assertEquals(50.0d, scored.percentage(), 0.001d);
    }

    // ---------- the Linux grader must only touch Linux questions ----------

    /**
     * Bundled verifiers are named {@code q1.sh}..{@code q10.sh} and are resolved by the
     * question's POSITION in the section-ordered list. In a mixed paper, position 1 is a
     * coding question — running {@code q1.sh} against it would overwrite a real Passed
     * result with a Linux "Failed". The grader must therefore never see it.
     */
    @Test
    void linuxGraderIgnoresNonLinuxQuestionsInAMixedPaper() throws Exception {
        Assessment assessment = assessmentWithType("Coding", "Java");
        AssessmentSection coding = section("Java Coding", QuestionFormatResolver.CODING);
        AssessmentSection linux = section("Linux Tasks", QuestionFormatResolver.LINUX);
        AssessmentQuestion codingQ = question(1L, "C1", coding);
        AssessmentQuestion linuxQ = question(2L, "L1", linux);

        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(assessmentSectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(ASSESSMENT_ID))
                .thenReturn(List.of(coding, linux));
        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(ASSESSMENT_ID))
                .thenReturn(List.of(codingQ, linuxQ));
        stubQuestionLookup(codingQ, linuxQ);

        LinkedHashMap<Long, AssessmentSubmission> latest = new LinkedHashMap<>();
        latest.put(1L, submission(codingQ, 100d, AssessmentSubmission.SubmissionStatus.PASSED));
        latest.put(2L, submission(linuxQ, 0d, AssessmentSubmission.SubmissionStatus.PENDING));

        // LinuxEnvironmentService is a mock and no marked sheet resolves, so the grader
        // bails out early. What matters is that it did not rewrite the coding submission
        // while doing so.
        Method m = AssessmentService.class.getDeclaredMethod("evaluateLinuxMarkedSheet",
                Assessment.class, User.class, LinkedHashMap.class);
        m.setAccessible(true);
        User student = User.builder().userId(2).email("student@example.com")
                .role(User.Role.STUDENT).build();
        m.invoke(service, assessment, student, latest);

        AssessmentSubmission codingAfter = latest.get(1L);
        assertEquals(AssessmentSubmission.SubmissionStatus.PASSED, codingAfter.getStatus(),
                "a coding question must never be re-graded by the Linux marked sheet");
        assertEquals(100d, codingAfter.getScore(), 0.001d, "its real score must be preserved");

        // Saving the LINUX task's own outcome is correct; saving anything for the coding
        // question is the bug, so assert on what was persisted rather than that nothing was.
        ArgumentCaptor<AssessmentSubmission> saved = ArgumentCaptor.forClass(AssessmentSubmission.class);
        verify(submissionRepository, atLeast(0)).save(saved.capture());
        for (AssessmentSubmission s : saved.getAllValues()) {
            assertTrue(QuestionFormatResolver.LINUX.equals(
                            QuestionFormatResolver.fromQuestion(s.getQuestion())),
                    "the Linux grader must only ever write outcomes for Linux questions, but wrote one for "
                            + s.getQuestion().getTitle());
        }
    }

    // ---------- the code-editor gate follows the QUESTION's section ----------

    /**
     * The regression this whole class exists for: a Coding section inside an assessment whose
     * own category is "MCQs". {@code runCode} used to read the assessment-level kind, so the
     * student was told "This assessment does not use a code editor" on a coding question and
     * could not answer it at all. With no test cases the call returns normally past the gate,
     * so a clean return IS the proof that the editor was allowed.
     */
    @Test
    void codeEditorIsAvailableForACodingSectionInsideAnMcqTypedAssessment() {
        Assessment mcqTyped = assessmentWithType("MCQs", "Standard MCQs");
        AssessmentSection codingSection = section("Java Coding", QuestionFormatResolver.CODING);
        AssessmentQuestion codingQ = question(1L, "Two Sum", codingSection);
        codingQ.setAssessment(mcqTyped);
        stubCodeRunPath(mcqTyped, codingQ);

        assertDoesNotThrow(() -> service.runCode(codeRequest(codingQ.getQuestionId())),
                "a Coding-section question must get the code editor whatever the assessment is typed as");
    }

    /** The mirror image: a Linux-section question must NOT be offered the code editor. */
    @Test
    void codeEditorIsRefusedForALinuxSectionQuestion() {
        Assessment mcqTyped = assessmentWithType("MCQs", "Standard MCQs");
        AssessmentSection linuxSection = section("Linux Tasks", QuestionFormatResolver.LINUX);
        AssessmentQuestion linuxQ = question(2L, "chmod the script", linuxSection);
        linuxQ.setAssessment(mcqTyped);
        stubCodeRunPath(mcqTyped, linuxQ);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.runCode(codeRequest(linuxQ.getQuestionId())),
                "a Linux-section question must be refused by the code editor gate");
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertTrue(ex.getMessage().contains("code editor"),
                "the refusal must name the reason, got: " + ex.getMessage());
    }

    /** An MCQ-section question is not code either, so it is refused the same way. */
    @Test
    void codeEditorIsRefusedForAnMcqSectionQuestion() {
        Assessment codingTyped = assessmentWithType("Coding", "Java");
        AssessmentSection mcqSection = section("MCQs", QuestionFormatResolver.MCQ);
        AssessmentQuestion mcqQ = question(3L, "Which keyword is final?", mcqSection);
        mcqQ.setAssessment(codingTyped);
        stubCodeRunPath(codingTyped, mcqQ);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.runCode(codeRequest(mcqQ.getQuestionId())),
                "an MCQ-section question must be refused by the code editor gate");
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    // ---------- the format must survive SERIALIZATION to the exam shell ----------

    /**
     * The exam shell picks the editor / terminal / MCQ panel from
     * {@code assessment.sections[].questionFormat}. The section ENDPOINTS return
     * {@link com.miniprojects.learnandassessportal.dto.SectionResponse}, which carried the
     * field — but the student-facing assessment payload serializes raw
     * {@link AssessmentSection} entities, which did NOT. The client therefore received
     * {@code questionFormat: null}, fell back to the assessment-level category, and
     * rendered an MCQ panel for a Coding-section question: a live, unanswerable question
     * even though the server-side gate was already correct. This pins the entity shape.
     */
    @Test
    void rawSectionSerializationCarriesTheDerivedQuestionFormat() throws Exception {
        Assessment mcqTyped = assessmentWithType("MCQs", "Standard MCQs");
        AssessmentSection codingSection = section("codng", QuestionFormatResolver.CODING);
        codingSection.setAssessment(mcqTyped);
        AssessmentSection mcqSection = section("mcqs", QuestionFormatResolver.MCQ);
        mcqSection.setAssessment(mcqTyped);
        mcqTyped.setSections(new java.util.ArrayList<>(List.of(codingSection, mcqSection)));

        ObjectMapper mapper = JsonMapper.builder().addModule(new JavaTimeModule()).build();
        com.fasterxml.jackson.databind.JsonNode root = mapper.readTree(mapper.writeValueAsString(mcqTyped));
        com.fasterxml.jackson.databind.JsonNode secs = root.get("sections");

        assertNotNull(secs, "the student payload must still carry the section list");
        assertEquals(2, secs.size());
        assertEquals(QuestionFormatResolver.CODING, secs.get(0).get("questionFormat").asText(),
                "section 0 (Coding category) must serialize as coding even though the assessment is MCQs");
        assertEquals(QuestionFormatResolver.MCQ, secs.get(1).get("questionFormat").asText(),
                "section 1 (MCQs category) must serialize as mcq");
    }

    /**
     * Same defect class as {@link #rawSectionSerializationCarriesTheDerivedQuestionFormat()},
     * one field group over: {@code stripHiddenTestCases} rebuilds every
     * {@link AssessmentSection} through a builder so the detached copy can be serialised
     * after the session closes. That builder call listed only the 11 descriptive fields and
     * silently dropped all EIGHT per-section settings, so {@code GET /assessments/{id}}
     * reported every section as "unset" ({@code maxMarks: null}, {@code passMarks: null}, …)
     * while the DB and {@code GET /assessments/{id}/sections} held the saved values.
     *
     * <p>Consequence for the client: the settings page reads section scoring from the
     * assessment payload, so a value it had just saved vanished on the next load and the page
     * fell back to assessment-level defaults. This pins every field across the copy.
     */
    @Test
    void sanitisedAssessmentCopyKeepsEveryPerSectionSetting() {
        Assessment mcqTyped = assessmentWithType("MCQs", "Standard MCQs");

        AssessmentSection coding = section("codng", QuestionFormatResolver.CODING);
        coding.setMaxMarks(50.0);
        coding.setNegativeMarking(0.0);
        coding.setQuestionsPerAttempt(5);
        coding.setTimeLimitMinutes(10);
        coding.setPassMarks(60.0);
        coding.setQuestionRandomizationEnabled(Boolean.FALSE);
        coding.setAvailableFrom(java.time.LocalDateTime.of(2026, 9, 1, 9, 0));
        coding.setAvailableTo(java.time.LocalDateTime.of(2026, 9, 30, 17, 0));
        coding.setAssessment(mcqTyped);

        // Deliberately different values: a copy that leaks one section's settings into
        // another would pass a single-section assertion.
        AssessmentSection mcq = section("mcqs", QuestionFormatResolver.MCQ);
        mcq.setMaxMarks(80.0);
        mcq.setNegativeMarking(25.0);
        mcq.setQuestionsPerAttempt(40);
        mcq.setPassMarks(50.0);
        mcq.setQuestionRandomizationEnabled(Boolean.TRUE);
        mcq.setAssessment(mcqTyped);

        mcqTyped.setSections(new java.util.ArrayList<>(List.of(coding, mcq)));

        List<AssessmentSection> copied = service.stripHiddenTestCases(mcqTyped).getSections();

        assertEquals(2, copied.size());
        AssessmentSection c = copied.get(0);
        assertEquals(50.0, c.getMaxMarks());
        assertEquals(0.0, c.getNegativeMarking());
        assertEquals(5, c.getQuestionsPerAttempt());
        assertEquals(10, c.getTimeLimitMinutes());
        assertEquals(60.0, c.getPassMarks());
        assertEquals(Boolean.FALSE, c.getQuestionRandomizationEnabled());
        assertEquals(java.time.LocalDateTime.of(2026, 9, 1, 9, 0), c.getAvailableFrom());
        assertEquals(java.time.LocalDateTime.of(2026, 9, 30, 17, 0), c.getAvailableTo());

        AssessmentSection m = copied.get(1);
        assertEquals(80.0, m.getMaxMarks());
        assertEquals(25.0, m.getNegativeMarking());
        assertEquals(40, m.getQuestionsPerAttempt());
        assertEquals(50.0, m.getPassMarks());
        assertEquals(Boolean.TRUE, m.getQuestionRandomizationEnabled());

        // A blank field must stay blank (it means "inherit the assessment value") and must
        // not be back-filled from a sibling section.
        assertNull(m.getTimeLimitMinutes());
        assertNull(m.getAvailableFrom());
        assertNull(m.getAvailableTo());
    }

    /**
     * The copy and {@link SectionResponse} are the two shapes the settings page reads, so
     * they must report identical scoring — the same "cannot drift" invariant the
     * {@code questionFormat} fix established.
     */
    @Test
    void sanitisedCopyAndSectionResponseAgreeOnScoring() {
        Assessment mcqTyped = assessmentWithType("MCQs", "Standard MCQs");
        AssessmentSection s = section("codng", QuestionFormatResolver.CODING);
        s.setMaxMarks(50.0);
        s.setNegativeMarking(0.0);
        s.setQuestionsPerAttempt(5);
        s.setPassMarks(60.0);
        s.setTimeLimitMinutes(10);
        s.setAssessment(mcqTyped);
        mcqTyped.setSections(new java.util.ArrayList<>(List.of(s)));

        AssessmentSection copy = service.stripHiddenTestCases(mcqTyped).getSections().get(0);
        SectionResponse dto = SectionResponse.from(s);

        assertEquals(copy.getMaxMarks(), dto.getMaxMarks());
        assertEquals(copy.getNegativeMarking(), dto.getNegativeMarking());
        assertEquals(copy.getQuestionsPerAttempt(), dto.getQuestionsPerAttempt());
        assertEquals(copy.getPassMarks(), dto.getPassMarks());
        assertEquals(copy.getTimeLimitMinutes(), dto.getTimeLimitMinutes());
    }

    /**
     * The DTO and the entity are the two shapes the same client reads the format from, so
     * they must never disagree — re-deriving the value independently in each place is what
     * let them drift in the first place.
     */
    @Test
    void sectionResponseAndEntityAgreeOnQuestionFormat() {
        Assessment linuxTyped = assessmentWithType("Linux", "System Administration");
        AssessmentSection codingSection = section("Java Coding", QuestionFormatResolver.CODING);
        codingSection.setAssessment(linuxTyped);
        AssessmentSection legacyBare = AssessmentSection.builder().sectionId(777L)
                .title("legacy").displayOrder(2).enabled(true).build();
        legacyBare.setAssessment(linuxTyped);

        assertEquals(QuestionFormatResolver.CODING,
                SectionResponse.from(codingSection).getQuestionFormat(),
                "DTO must expose the same format the entity derives");
        assertEquals(QuestionFormatResolver.CODING, codingSection.getQuestionFormat());
        // A section that configures neither inherits the ASSESSMENT's format, in both shapes.
        assertEquals(QuestionFormatResolver.LINUX, SectionResponse.from(legacyBare).getQuestionFormat());
        assertEquals(QuestionFormatResolver.LINUX, legacyBare.getQuestionFormat());
    }

    @Test
    void toStudentSafeQuestionPreservesSectionIdAndNullsCodingQuestionType() throws Exception {
        Assessment assessment = assessmentWithType("Coding", "Java");
        AssessmentSection codingSection = section("Java Coding", QuestionFormatResolver.CODING);
        AssessmentQuestion codingQ = question(13L, "Matrix Normalization", codingSection);
        codingQ.setAssessment(assessment);
        codingQ.setQuestionType(AssessmentQuestion.QuestionType.SINGLE_ANSWER);

        Method method = AssessmentService.class.getDeclaredMethod("toStudentSafeQuestion", AssessmentQuestion.class);
        method.setAccessible(true);
        AssessmentQuestion safe = (AssessmentQuestion) method.invoke(service, codingQ);

        assertNotNull(safe.getSection(), "section reference must be copied to student safe question");
        assertEquals(codingSection.getSectionId(), safe.getSectionId(), "sectionId getter must return sectionId");
        assertNull(safe.getQuestionType(), "coding question must have questionType stripped on student payload");
    }

    @Test
    void toStudentSafeQuestionPreservesMcqQuestionTypeForMcqSection() throws Exception {
        Assessment assessment = assessmentWithType("MCQs", "Standard MCQs");
        AssessmentSection mcqSection = section("MCQs", QuestionFormatResolver.MCQ);
        AssessmentQuestion mcqQ = question(14L, "Python GIL", mcqSection);
        mcqQ.setAssessment(assessment);
        mcqQ.setQuestionType(AssessmentQuestion.QuestionType.SINGLE_ANSWER);

        Method method = AssessmentService.class.getDeclaredMethod("toStudentSafeQuestion", AssessmentQuestion.class);
        method.setAccessible(true);
        AssessmentQuestion safe = (AssessmentQuestion) method.invoke(service, mcqQ);

        assertNotNull(safe.getSection(), "section reference must be copied to student safe question");
        assertEquals(mcqSection.getSectionId(), safe.getSectionId(), "sectionId getter must return sectionId");
        assertEquals(AssessmentQuestion.QuestionType.SINGLE_ANSWER, safe.getQuestionType(),
                "MCQ question must retain its questionType on student payload");
    }

    // ---------- helpers ----------

    /**
     * Mocks the collaborators {@code runCode} touches before its editor gate, plus the
     * (empty) visible-test-case lookup that lets the call return without reaching Judge0.
     * {@code userId} is left null on the request so the slot/proctoring gate is skipped.
     */
    private void stubCodeRunPath(Assessment assessment, AssessmentQuestion question) {
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(questionRepository.findById(question.getQuestionId())).thenReturn(Optional.of(question));
        when(testCaseRepository
                .findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(question.getQuestionId(), false))
                .thenReturn(List.of());
    }

    private AssessmentCodeSubmitRequest codeRequest(Long questionId) {
        AssessmentCodeSubmitRequest req = new AssessmentCodeSubmitRequest();
        req.setAssessmentId(ASSESSMENT_ID);
        req.setQuestionId(questionId);
        req.setLanguage("java");
        req.setSourceCode("public class Solution { public static void main(String[] a) {} }");
        return req;
    }

    /** Mirrors the private AssessmentService.ScoredSubmissions carrier (totalScore / scorable). */
    private static final class ScoredSubmissions {
        private final double totalScore;
        private final double scorable;

        private ScoredSubmissions(double totalScore, double scorable) {
            this.totalScore = totalScore;
            this.scorable = scorable;
        }

        /** Same formula the finish path uses. */
        private double percentage() {
            return scorable > 0.0 ? Math.max(0.0, totalScore / scorable * 100.0) : 0.0;
        }
    }

    private ScoredSubmissions score(Assessment assessment, LinkedHashMap<Long, AssessmentSubmission> latest)
            throws Exception {
        Method m = AssessmentService.class.getDeclaredMethod("scoreLatestSubmissions",
                Long.class, Integer.class, LinkedHashMap.class, AssessmentAttempt.class);
        m.setAccessible(true);
        Object raw = m.invoke(service, ASSESSMENT_ID, 2, latest, null);
        java.lang.reflect.Field total = raw.getClass().getDeclaredField("totalScore");
        total.setAccessible(true);
        java.lang.reflect.Field scorable = raw.getClass().getDeclaredField("scorable");
        scorable.setAccessible(true);
        return new ScoredSubmissions((double) total.get(raw), (double) scorable.get(raw));
    }

    private Assessment assessmentWithType(String categoryName, String typeName) {
        AssessmentCategory category = new AssessmentCategory();
        category.setCategoryId(1L);
        category.setName(categoryName);
        AssessmentType type = new AssessmentType();
        type.setTypeId(1L);
        type.setName(typeName);
        return Assessment.builder().assessmentId(ASSESSMENT_ID).title("Mixed Paper")
                .passMarks(50).category(category).type(type).build();
    }

    private AssessmentSection section(String title, String format) {
        AssessmentSection s = AssessmentSection.builder().sectionId((long) title.hashCode())
                .title(title).displayOrder(1).enabled(true).build();
        AssessmentCategory category = new AssessmentCategory();
        category.setCategoryId(1L);
        category.setName(QuestionFormatResolver.MCQ.equals(format) ? "MCQs"
                : QuestionFormatResolver.LINUX.equals(format) ? "Linux" : "Coding");
        AssessmentType type = new AssessmentType();
        type.setTypeId(1L);
        type.setName(QuestionFormatResolver.MCQ.equals(format) ? "Standard MCQs"
                : QuestionFormatResolver.LINUX.equals(format) ? "System Administration" : "Java");
        s.setCategory(category);
        s.setType(type);
        return s;
    }

    /** The scorer re-reads each question to get its marks, so findById must resolve. */
    private void stubQuestionLookup(AssessmentQuestion... questions) {
        java.util.Map<Long, AssessmentQuestion> byId = new java.util.HashMap<>();
        for (AssessmentQuestion q : questions) byId.put(q.getQuestionId(), q);
        when(questionRepository.findById(any())).thenAnswer(i -> Optional.ofNullable(byId.get(i.getArgument(0))));
    }

    private AssessmentQuestion question(Long id, String title, AssessmentSection section) {
        return AssessmentQuestion.builder().questionId(id).title(title).marks(10)
                .difficulty(AssessmentQuestion.Difficulty.EASY).section(section).build();
    }

    private AssessmentSubmission submission(AssessmentQuestion q, double score, AssessmentSubmission.SubmissionStatus status) {
        return AssessmentSubmission.builder().submissionId((long) (q.getQuestionId() * 10)).question(q)
                .score(score).status(status).language("script").build();
    }
}
