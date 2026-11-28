package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.AssessmentSubmission;
import com.miniprojects.learnandassessportal.model.AssessmentType;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringPolicyRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * THE scoring invariants a multi-section paper must never break.
 *
 * <p>Every rule here used to be re-implemented per call site — the live panel, the section
 * cards on the result, and the persisted overall total each priced an answer slightly
 * differently. These tests pin the ONE shared core so those three can never drift apart
 * again, and so the denominators a student is graded against stay explicable:
 *
 * <ul>
 *   <li>negative marking is a percentage of that question's OWN marks, resolved
 *       section-first then assessment;</li>
 *   <li>a negative mark is applied EXACTLY ONCE — the persisted score already carries it,
 *       so the aggregate must not deduct it a second time;</li>
 *   <li>the section maxima and the overall maximum are the same numbers, so the cards and
 *       the total always add up;</li>
 *   <li>unanswered non-Linux questions stay in the denominator, but unanswered Linux tasks
 *       and PENDING Linux scripts do not, because they are auto-graded against the
 *       container and a task never touched must not be priced as wrong;</li>
 *   <li>a submitted-but-zero coding answer is WRONG, not UNANSWERED.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentSectionScoringCoreTest {

    private static final Long ASSESSMENT_ID = 6098L;

    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentSubmissionRepository submissionRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private ProctoringPolicyRepository proctoringPolicyRepository;
    @Mock private CourseEnrollmentRepository enrollmentRepository;

    @InjectMocks private AssessmentService service;

    private Assessment assessment;
    private AssessmentSection codingSection;
    private AssessmentSection mcqSection;
    private AssessmentSection linuxSection;
    private AssessmentAttempt attempt;
    private List<AssessmentQuestion> bank;

    @BeforeEach
    void setUp() {
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Mixed Paper")
                .passMarks(50).negativeMarking(20.0d)
                .resultVisibility(Assessment.ResultVisibility.IMMEDIATE)
                .build();
        // Only the MCQ section overrides negative marking; the coding section must inherit
        // the assessment's 20%.
        codingSection = AssessmentSection.builder().sectionId(1L).assessment(assessment)
                .title("Coding").displayOrder(1).build();
        mcqSection = AssessmentSection.builder().sectionId(2L).assessment(assessment)
                .title("MCQ").displayOrder(2).negativeMarking(50.0d).build();
        linuxSection = linuxSection();

        bank = new ArrayList<>();
        bank.add(question(1L, "C1", 20, codingSection, null));
        bank.add(mcqQuestion(11L, "M1", 10, mcqSection));
        bank.add(question(21L, "L1", 30, linuxSection, null));

        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(ASSESSMENT_ID)).thenReturn(bank);
        when(questionRepository.findByQuestionIdInAndAssessment_AssessmentId(anyList(), eq(ASSESSMENT_ID))).thenReturn(bank);
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(ASSESSMENT_ID)).thenReturn(Optional.empty());

        attempt = AssessmentAttempt.builder().attemptId(900L).assessment(assessment)
                .questionSetJson("{\"sections\":[{\"sectionId\":1,\"questionIds\":[1]},"
                        + "{\"sectionId\":2,\"questionIds\":[11]},"
                        + "{\"sectionId\":3,\"questionIds\":[21]}]}")
                .build();
    }

    private AssessmentSection linuxSection() {
        AssessmentCategory category = new AssessmentCategory();
        category.setName("Linux");
        AssessmentType type = new AssessmentType();
        type.setName("Linux");
        type.setCategory(category);
        return AssessmentSection.builder().sectionId(3L).assessment(assessment)
                .title("Linux").displayOrder(3).category(category).type(type).build();
    }

    /** An MCQ question with real options — its correctness is re-derived from the answer. */
    private AssessmentQuestion mcqQuestion(Long id, String title, int marks, AssessmentSection section) {
        mcqCategory(); // configures the section's MCQ category + type
        return AssessmentQuestion.builder().questionId(id).assessment(assessment)
                .title(title).marks(marks).section(section)
                .difficulty(AssessmentQuestion.Difficulty.EASY)
                .optionsJson("[\"Delhi\",\"Mumbai\",\"Chennai\"]")
                .correctAnswer("Delhi")
                .build();
    }

    private AssessmentCategory mcqCategory() {
        AssessmentCategory category = new AssessmentCategory();
        category.setName("MCQs");
        AssessmentType type = new AssessmentType();
        type.setName("Standard MCQs");
        type.setCategory(category);
        mcqSection.setCategory(category);
        mcqSection.setType(type);
        return category;
    }

    private AssessmentQuestion question(Long id, String title, int marks, AssessmentSection section, AssessmentCategory ignored) {
        return AssessmentQuestion.builder().questionId(id).assessment(assessment)
                .title(title).marks(marks).section(section)
                .difficulty(AssessmentQuestion.Difficulty.EASY).build();
    }

    private AssessmentSubmission submission(AssessmentQuestion question, Double score, AssessmentSubmission.SubmissionStatus status) {
        return AssessmentSubmission.builder().question(question)
                .score(score).status(status).build();
    }

    /** An MCQ submission: the student's chosen option is what gets graded. */
    private AssessmentSubmission mcqSubmission(AssessmentQuestion question, String chosen, AssessmentSubmission.SubmissionStatus status) {
        return AssessmentSubmission.builder().question(question)
                .sourceCode(chosen).status(status).build();
    }

    /** A typed-but-not-yet-auto-graded Linux script. */
    private AssessmentSubmission scriptSubmission(AssessmentQuestion question) {
        return AssessmentSubmission.builder().question(question)
                .language("script").score(0.0d)
                .status(AssessmentSubmission.SubmissionStatus.PENDING).build();
    }

    /** The section cards, read back out of the private shared core. */
    @SuppressWarnings("unchecked")
    private List<Object> scoreSections(Map<Long, AssessmentSubmission> submissions) throws Exception {
        Method m = AssessmentService.class.getDeclaredMethod("scoreSections", Assessment.class, Map.class, AssessmentAttempt.class);
        m.setAccessible(true);
        return (List<Object>) m.invoke(service, assessment, submissions, attempt);
    }

    private Object field(Object sectionScore, String name) throws Exception {
        return ReflectionTestUtils.getField(sectionScore, name);
    }

    /**
     * THE published-marks invariant.
     *
     * <p>When a section configures {@code marksPerQuestion}, the question rows keep whatever
     * per-question value they were authored with. A real fixture had an MCQ section priced at
     * 1 mark/question whose 70 question rows all still said 50: the scorer honoured the
     * section (1 mark) while every result, report and analysis row published 50, so the
     * student's own result page contradicted the section card it was derived from.
     *
     * <p>These pin that every consumer of "what is this question worth" resolves through the
     * section configuration. {@code effectiveMarksOf} is the one supported entry point, so the
     * raw-column read that caused the split is asserted against directly.
     */
    @Test
    void publishedMarksFollowTheSectionConfigurationNotTheStaleQuestionRow() throws Exception {
        // The MCQ section is re-priced at 1 mark/question while the question row keeps the
        // 10 it was authored with — the same shape as the live fixture (1 configured vs a
        // stale 50 on the row).
        mcqSection.setMarksPerQuestion(1);
        AssessmentQuestion mcqQuestion = bank.get(1);
        assertEquals(10, mcqQuestion.getMarks().intValue(),
                "precondition: the question row still carries its own authored value");

        Method m = AssessmentService.class.getDeclaredMethod(
                "effectiveMarksOf", AssessmentQuestion.class);
        m.setAccessible(true);
        assertEquals(1, ((Integer) m.invoke(service, mcqQuestion)).intValue(),
                "the published value must be the section's marksPerQuestion, not the row's 10");

        // A question in a section with no override keeps its own marks.
        assertEquals(20, ((Integer) m.invoke(service, bank.get(0))).intValue(),
                "a section without an override must not be re-priced");
    }

    /** A section's maximum is QPA × marksPerQuestion, and that is what the card reports. */
    @Test
    void sectionMaximumIsQuestionsPerAttemptTimesMarksPerQuestion() throws Exception {
        mcqSection.setMarksPerQuestion(1);
        mcqSection.setQuestionsPerAttempt(40);
        Map<Long, AssessmentSubmission> subs = new LinkedHashMap<Long, AssessmentSubmission>();
        subs.put(11L, mcqSubmission(bank.get(1), "Delhi", AssessmentSubmission.SubmissionStatus.PASSED));

        Object mcq = scoreSections(subs).get(1);
        assertEquals(1.0d, (Double) field(mcq, "drawnMax"), 0.0001d,
                "the drawn sum reflects only the question actually served");

        // The declared maximum is the CONFIGURED 40 × 1, not the drawn sum: a short draw
        // must never silently lower what the student is held to.
        Method maxMethod = mcq.getClass().getDeclaredMethod("max");
        maxMethod.setAccessible(true);
        assertEquals(40.0d, ((Double) maxMethod.invoke(mcq)).doubleValue(), 0.0001d,
                "Total Marks = Questions per Attempt × Marks per Question");
    }

    // ---------------------------------------------------------------------------------
    // Negative marking: section-first, then assessment, applied to that question's marks.
    // ---------------------------------------------------------------------------------

    /**
     * A wrong MCQ in a section configured for 50% must cost half the question's 10 marks,
     * even though the assessment only configures 20%. A wrong coding answer in a section
     * with NO override must fall back to the assessment's 20% of its 20 marks.
     */
    @Test
    void negativeMarkingIsSectionFirstThenAssessment() throws Exception {
        Map<Long, AssessmentSubmission> subs = new LinkedHashMap<Long, AssessmentSubmission>();
        subs.put(11L, mcqSubmission(bank.get(1), "Mumbai", AssessmentSubmission.SubmissionStatus.FAILED));
        subs.put(1L, submission(bank.get(0), -20.0d, AssessmentSubmission.SubmissionStatus.FAILED));

        List<Object> sections = scoreSections(subs);
        Object mcq = sections.get(1);
        Object coding = sections.get(0);

        assertEquals(5.0d, (Double) field(mcq, "negative"), 0.001d,
                "50% of a 10-mark question is a 5-mark deduction, not 50% of the assessment's marks");
        assertEquals(-5.0d, (Double) field(mcq, "obtained"), 0.001d, "the deduction is applied to the earned total");
        assertEquals(1, field(mcq, "wrong"), "a negatively marked answer is still WRONG, not unanswered");

        assertEquals(4.0d, (Double) field(coding, "negative"), 0.001d,
                "the section has no override, so the assessment's 20% of 20 marks applies");
        assertEquals(-4.0d, (Double) field(coding, "obtained"), 0.001d);
    }

    /**
     * THE double-deduction regression. The student's stored score is deliberately IGNORED
     * for an MCQ and the answer is re-graded, because the deduction has to be recomputed
     * against the SECTION's percentage. The aggregate must take that single recomputed
     * deduction as the earned total and not also subtract a second 50% of the marks —
     * which is what produced students scoring -10 on a question worth 10.
     */
    @Test
    void anAlreadyNegativelyScoredAnswerIsNotDeductedTwice() throws Exception {
        Map<Long, AssessmentSubmission> subs = new LinkedHashMap<Long, AssessmentSubmission>();
        // The persisted score is a STALE -50 (written under the old assessment-level rule).
        AssessmentSubmission sub = mcqSubmission(bank.get(1), "Mumbai", AssessmentSubmission.SubmissionStatus.FAILED);
        sub.setScore(-50.0d);
        subs.put(11L, sub);

        Object mcq = scoreSections(subs).get(1);
        assertEquals(-5.0d, (Double) field(mcq, "obtained"), 0.001d,
                "the section's own 50% of a 10-mark question is deducted exactly once");
        assertEquals(5.0d, (Double) field(mcq, "negative"), 0.001d);
        assertEquals(0.0d, (Double) field(mcq, "positive"), 0.001d);
    }

    /** A correct MCQ earns its full marks and deducts nothing. */
    @Test
    void aCorrectAnswerEarnsFullMarksAndDeductsNothing() throws Exception {
        Map<Long, AssessmentSubmission> subs = new LinkedHashMap<Long, AssessmentSubmission>();
        subs.put(11L, mcqSubmission(bank.get(1), "Delhi", AssessmentSubmission.SubmissionStatus.PASSED));

        Object mcq = scoreSections(subs).get(1);
        assertEquals(10.0d, (Double) field(mcq, "obtained"), 0.001d);
        assertEquals(0.0d, (Double) field(mcq, "negative"), 0.001d);
        assertEquals(1, field(mcq, "correct"));
    }

    // ---------------------------------------------------------------------------------
    // The cards and the total must be the same numbers.
    // ---------------------------------------------------------------------------------

    /**
     * The overall total is the SUM of the section scores, not a second, independent
     * computation. This is asserted through the same ScoredSubmissions the persisted result
     * stores, so a mismatch between the cards and the total is impossible by construction.
     */
    @Test
    void overallTotalIsExactlyTheSumOfTheSectionScores() throws Exception {
        Map<Long, AssessmentSubmission> subs = new LinkedHashMap<Long, AssessmentSubmission>();
        subs.put(1L, submission(bank.get(0), 100.0d, AssessmentSubmission.SubmissionStatus.PASSED));
        subs.put(11L, mcqSubmission(bank.get(1), "Delhi", AssessmentSubmission.SubmissionStatus.PASSED));
        subs.put(21L, submission(bank.get(2), 50.0d, AssessmentSubmission.SubmissionStatus.PASSED));

        Method m = AssessmentService.class.getDeclaredMethod("accumulateScores",
                Assessment.class, java.util.LinkedHashMap.class, AssessmentAttempt.class);
        m.setAccessible(true);
        Object scored = m.invoke(service, assessment, new LinkedHashMap<Long, AssessmentSubmission>(subs), attempt);
        double obtained = (Double) ReflectionTestUtils.getField(scored, "totalScore");
        double max = (Double) ReflectionTestUtils.getField(scored, "scorable");

        double sectionObtained = 0.0d;
        double sectionMax = 0.0d;
        for (Object section : scoreSections(subs)) {
            sectionObtained += (Double) field(section, "obtained");
            sectionMax += (Double) field(section, "drawnMax");
        }
        assertEquals(sectionObtained, obtained, 0.0001d, "the total must be the sum of the cards");
        assertEquals(sectionMax, max, 0.0001d, "the maximum must be the sum of the cards' maxima");
    }

    /**
     * A section with configured marksPerQuestion and questionsPerAttempt uses
     * the auto-calculated Total Marks (QPA × Marks/Q), NOT a manual maxMarks override.
     * Total Marks = Questions per Attempt × Marks per Question
     */
    @Test
    void aSectionUsesAutoCalculatedTotalMarks() throws Exception {
        mcqSection.setMarksPerQuestion(2);
        mcqSection.setQuestionsPerAttempt(5);
        Map<Long, AssessmentSubmission> subs = new LinkedHashMap<Long, AssessmentSubmission>();
        subs.put(11L, mcqSubmission(bank.get(1), "Delhi", AssessmentSubmission.SubmissionStatus.PASSED));

        Method m = AssessmentService.class.getDeclaredMethod("accumulateScores",
                Assessment.class, java.util.LinkedHashMap.class, AssessmentAttempt.class);
        m.setAccessible(true);
        Object scored = m.invoke(service, assessment, new LinkedHashMap<Long, AssessmentSubmission>(subs), attempt);
        double max = (Double) ReflectionTestUtils.getField(scored, "scorable");

        // Coding (20) + MCQ (5 × 2 = 10) + Linux (0, excluded) = 30
        assertEquals(30.0d, max, 0.0001d);
    }

    // ---------------------------------------------------------------------------------
    // Denominator rules — what an untouched question is worth.
    // ---------------------------------------------------------------------------------

    /**
     * An untouched non-Linux question keeps its marks in the section's denominator, so a
     * student cannot answer one easy question in a five question section and read 100%.
     */
    @Test
    void anUnansweredNonLinuxQuestionStaysInTheDenominator() throws Exception {
        Map<Long, AssessmentSubmission> subs = new LinkedHashMap<Long, AssessmentSubmission>();
        subs.put(1L, submission(bank.get(0), 100.0d, AssessmentSubmission.SubmissionStatus.PASSED));

        Object mcq = scoreSections(subs).get(1);
        assertEquals(10.0d, (Double) field(mcq, "drawnMax"), 0.001d,
                "the untouched MCQ question still carries its 10 marks in the denominator");
        assertEquals(1, field(mcq, "unanswered"));
        assertEquals(0, field(mcq, "correct"), "and it earns nothing");
    }

    /**
     * An untouched LINUX task is EXCLUDED. Linux is auto-graded against the student's
     * container, so a task never opened cannot fairly be priced as wrong.
     */
    @Test
    void anUnansweredLinuxTaskIsExcludedFromTheDenominator() throws Exception {
        Map<Long, AssessmentSubmission> subs = new LinkedHashMap<Long, AssessmentSubmission>();
        subs.put(1L, submission(bank.get(0), 100.0d, AssessmentSubmission.SubmissionStatus.PASSED));

        Object linux = scoreSections(subs).get(2);
        assertEquals(0.0d, (Double) field(linux, "drawnMax"), 0.001d,
                "an untouched Linux task must contribute nothing to the maximum");
        assertEquals(0.0d, (Double) field(linux, "obtained"), 0.001d);
    }

    /** A typed-but-ungraded Linux script is ungraded, not wrong, and is not scored. */
    @Test
    void aPendingLinuxScriptIsUngradedRatherThanWrong() throws Exception {
        Map<Long, AssessmentSubmission> subs = new LinkedHashMap<Long, AssessmentSubmission>();
        subs.put(21L, scriptSubmission(bank.get(2)));

        Object linux = scoreSections(subs).get(2);
        assertEquals(1, field(linux, "ungraded"), "PENDING means awaiting the container, not an error");
        assertEquals(0, field(linux, "wrong"), "an ungraded script must never be reported as wrong");
        assertEquals(0, field(linux, "unanswered"));
        assertEquals(0.0d, (Double) field(linux, "drawnMax"), 0.001d);
        assertEquals(0.0d, (Double) field(linux, "obtained"), 0.001d);
    }

    /** A Linux task the container graded as fully passed is worth its full marks. */
    @Test
    void aGradedLinuxTaskContributesItsMarks() throws Exception {
        Map<Long, AssessmentSubmission> subs = new LinkedHashMap<Long, AssessmentSubmission>();
        subs.put(21L, submission(bank.get(2), 100.0d, AssessmentSubmission.SubmissionStatus.PASSED));

        Object linux = scoreSections(subs).get(2);
        assertEquals(30.0d, (Double) field(linux, "obtained"), 0.001d);
        assertEquals(30.0d, (Double) field(linux, "drawnMax"), 0.001d);
        assertEquals(1, field(linux, "correct"));
    }

    /**
     * A coding answer that was submitted and scored 0 is WRONG. Reporting it as UNANSWERED
     * let a completely failed coding section read as though the student had skipped it.
     */
    @Test
    void aSubmittedZeroScoringCodingAnswerIsWrongNotUnanswered() throws Exception {
        Map<Long, AssessmentSubmission> subs = new LinkedHashMap<Long, AssessmentSubmission>();
        subs.put(1L, submission(bank.get(0), 0.0d, AssessmentSubmission.SubmissionStatus.FAILED));

        Object coding = scoreSections(subs).get(0);
        assertEquals(1, field(coding, "wrong"), "a submitted zero is wrong");
        assertEquals(0, field(coding, "unanswered"), "it must not be counted as never attempted");
        assertEquals(0.0d, (Double) field(coding, "obtained"), 0.001d);
        assertEquals(20.0d, (Double) field(coding, "drawnMax"), 0.001d,
                "a wrong answer still occupies its place in the denominator");
    }

    // ---------------------------------------------------------------------------------
    // Backward compatibility.
    // ---------------------------------------------------------------------------------

    /**
     * A section-less paper keeps the historical per-question rule and produces NO section
     * scores, so every pre-existing result renders byte-identically to how it used to.
     */
    @Test
    void aSectionlessPaperIsUnchanged() throws Exception {
        for (AssessmentQuestion question : bank) {
            question.setSection(null);
        }
        when(questionRepository.findById(1L)).thenReturn(Optional.of(bank.get(0)));
        Map<Long, AssessmentSubmission> subs = new LinkedHashMap<Long, AssessmentSubmission>();
        subs.put(1L, submission(bank.get(0), 100.0d, AssessmentSubmission.SubmissionStatus.PASSED));

        assertTrue(scoreSections(subs).isEmpty(), "no sections means the legacy path is used");

        Method m = AssessmentService.class.getDeclaredMethod("accumulateScores",
                Assessment.class, java.util.LinkedHashMap.class, AssessmentAttempt.class);
        m.setAccessible(true);
        Object scored = m.invoke(service, assessment, new LinkedHashMap<Long, AssessmentSubmission>(subs), attempt);
        // Legacy: the 20 marks are earned.
        assertEquals(20.0d, (Double) ReflectionTestUtils.getField(scored, "totalScore"), 0.0001d);
        // And with no section FK the Linux question falls back to the ASSESSMENT format, which
        // is unset here and therefore resolves to coding — so it is a normal unanswered
        // question and keeps its 30 marks. This is the documented legacy rule (only for
        // questions with no section FK), pinned here so it cannot change unnoticed.
        assertEquals(60.0d, (Double) ReflectionTestUtils.getField(scored, "scorable"), 0.0001d,
                "20 coding + 10 MCQ + 30 Linux, all unattempted and therefore all in the denominator");
    }

    /**
     * A question with no section FK inside an otherwise sectioned paper is SERVED (the
     * question modal explicitly offers "— No section (unassigned) —" and both the per-section
     * and the global draw return it) and is ANSWERABLE ({@code assertQuestionInAssignedDraw}
     * only checks the frozen id set). If the scorer silently skips it, a paper whose questions
     * are all unsectioned but which owns a default section grades 0% no matter what the
     * student answered — and every section card sums to less than the answers the student gave.
     *
     * <p>So an unsectioned group earns one synthetic "Unsectioned" card, appended last and
     * priced by the same {@link QuestionMark} rule, so {@code overall == Σ cards} still holds
     * on the result page, the instructor report and the live panel.
     */
    @Test
    void anUnsectionedQuestionGetsItsOwnCardAndIsCountedInTheTotal() throws Exception {
        bank.get(0).setSection(null);
        Map<Long, AssessmentSubmission> subs = new LinkedHashMap<Long, AssessmentSubmission>();
        subs.put(1L, submission(bank.get(0), 100.0d, AssessmentSubmission.SubmissionStatus.PASSED));
        subs.put(11L, mcqSubmission(bank.get(1), "Delhi", AssessmentSubmission.SubmissionStatus.PASSED));

        List<Object> sections = scoreSections(subs);
        assertEquals(3, sections.size(),
                "two sectioned cards (MCQ + Linux) plus one synthetic Unsectioned card");

        Object unsectioned = null;
        for (Object section : sections) {
            if (field(section, "section") == null) {
                unsectioned = section;
            }
        }
        assertTrue(unsectioned != null, "an unsectioned group must produce its own card");
        assertEquals(20.0d, (Double) field(unsectioned, "drawnMax"), 0.0001d,
                "the served-but-unsectioned question is worth its own marks, not dropped");
        assertEquals(20.0d, (Double) field(unsectioned, "obtained"), 0.0001d);

        // And the overall is still exactly the sum of the cards, including the synthetic one.
        Method m = AssessmentService.class.getDeclaredMethod("accumulateScores",
                Assessment.class, java.util.LinkedHashMap.class, AssessmentAttempt.class);
        m.setAccessible(true);
        Object scored = m.invoke(service, assessment, new LinkedHashMap<Long, AssessmentSubmission>(subs), attempt);
        double cardObtained = 0.0d;
        double cardMax = 0.0d;
        for (Object section : scoreSections(subs)) {
            cardObtained += (Double) field(section, "obtained");
            cardMax += (Double) ReflectionTestUtils.invokeMethod(section, "max");
        }
        assertEquals(cardObtained, (Double) ReflectionTestUtils.getField(scored, "totalScore"), 0.0001d);
        assertEquals(cardMax, (Double) ReflectionTestUtils.getField(scored, "scorable"), 0.0001d);
        assertEquals(30.0d, cardMax, 0.0001d, "20 unsectioned + 10 MCQ + 0 untouched Linux");
    }

    // ---------------------------------------------------------------------------------
    // The denominator of a section is the sum of EACH drawn question's own marks.
    // ---------------------------------------------------------------------------------

    /**
     * A section with questions of different marks must be priced by summing each question's
     * own value. The first implementation of the drawn sum multiplied the FIRST question's
     * marks by the question count, so a section holding a 20-mark and a 10-mark question was
     * worth 40 marks while the student could only earn 30 — and with the marks the other way
     * round (1 then 10) it was worth 2 while the student could earn 11, i.e. obtained greater
     * than the maximum. Either way the denominator is not the documented DRAWN_SUM.
     */
    @Test
    void aSectionsDrawnSumIsEachQuestionsOwnMarksNotTheFirstQuestions() throws Exception {
        bank.add(question(2L, "C2", 10, codingSection, null));
        attempt.setQuestionSetJson("{\"sections\":[{\"sectionId\":1,\"questionIds\":[1,2]},"
                + "{\"sectionId\":2,\"questionIds\":[11]},"
                + "{\"sectionId\":3,\"questionIds\":[21]}]}");
        Map<Long, AssessmentSubmission> subs = new LinkedHashMap<Long, AssessmentSubmission>();
        subs.put(1L, submission(bank.get(0), 100.0d, AssessmentSubmission.SubmissionStatus.PASSED));
        subs.put(2L, submission(bank.get(3), 100.0d, AssessmentSubmission.SubmissionStatus.PASSED));

        Object coding = scoreSections(subs).get(0);
        assertEquals(30.0d, (Double) field(coding, "drawnMax"), 0.0001d,
                "20 + 10, the sum of the drawn questions' own marks");
        assertEquals(30.0d, (Double) field(coding, "obtained"), 0.0001d);
        assertEquals(30.0d, (Double) ReflectionTestUtils.invokeMethod(coding, "max"), 0.0001d,
                "a fully correct student must read exactly 100%, not 75%");
    }

    // ---------------------------------------------------------------------------------
    // One percentage rule, clamped, everywhere.
    // ---------------------------------------------------------------------------------

    /**
     * A section that declares a CONFIGURED maximum smaller than the marks its drawn questions
     * carry can produce obtained > max. Every display path clamps 0–100; the persisted result
     * percentage used to be the one place that did not, so a single result could show 400% in
     * the database/result row while its own section card showed 100%.
     */
    @Test
    void thePercentageRuleClampsToTheHundredPercentCeilingAndGuardsZero() {
        assertEquals(50.0d, (Double) ReflectionTestUtils.invokeMethod(service, "percentageOf", 5.0d, 10.0d), 0.0001d,
                "the ordinary case is unchanged");
        assertEquals(100.0d, (Double) ReflectionTestUtils.invokeMethod(service, "percentageOf", 20.0d, 5.0d), 0.0001d,
                "obtained above the configured maximum cannot publish more than 100%");
        assertEquals(0.0d, (Double) ReflectionTestUtils.invokeMethod(service, "percentageOf", 3.0d, 0.0d), 0.0001d,
                "a zero/absent maximum is 0%, never a division by zero");
        assertEquals(0.0d, (Double) ReflectionTestUtils.invokeMethod(service, "percentageOf", -4.0d, 10.0d), 0.0001d,
                "a negative total cannot publish a negative percentage");
    }

    // ---------------------------------------------------------------------------------
    // A submission with NO executed test case is not a perfect score.
    // ---------------------------------------------------------------------------------

    /**
     * {@code determineStatus} compared passed == total. For a submission that never executed a
     * test case both are 0, so it reported PASSED — a coding answer with no test cases at all
     * (or an execution that returned nothing) was stored as a full pass, counted in
     * {@code executionSummary.fullyPassed} and rendered green, while the scorer priced it 0.
     */
    @Test
    void aSubmissionWithNoExecutedTestCaseIsNotPassed() {
        AssessmentSubmission none = AssessmentSubmission.builder()
                .totalTestCases(0).totalPassed(0).build();
        assertEquals(AssessmentSubmission.SubmissionStatus.FAILED,
                ReflectionTestUtils.invokeMethod(service, "determineStatus", none),
                "zero test cases is not evidence of a pass");

        AssessmentSubmission full = AssessmentSubmission.builder().totalTestCases(3).totalPassed(3).build();
        assertEquals(AssessmentSubmission.SubmissionStatus.PASSED,
                ReflectionTestUtils.invokeMethod(service, "determineStatus", full));

        AssessmentSubmission some = AssessmentSubmission.builder().totalTestCases(3).totalPassed(1).build();
        assertEquals(AssessmentSubmission.SubmissionStatus.PARTIAL,
                ReflectionTestUtils.invokeMethod(service, "determineStatus", some));

        AssessmentSubmission zero = AssessmentSubmission.builder().totalTestCases(3).totalPassed(0).build();
        assertEquals(AssessmentSubmission.SubmissionStatus.FAILED,
                ReflectionTestUtils.invokeMethod(service, "determineStatus", zero));
    }
}
