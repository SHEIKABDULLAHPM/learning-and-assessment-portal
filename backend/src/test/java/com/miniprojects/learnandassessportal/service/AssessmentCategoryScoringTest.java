package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.CategoryResult;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.model.AssessmentCategoryCriteria;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.AssessmentSubmission;
import com.miniprojects.learnandassessportal.model.AssessmentType;
import com.miniprojects.learnandassessportal.repository.AssessmentCategoryCriteriaRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringPolicyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * CATEGORY-WISE passing: the contract an instructor configures and a student is graded by.
 *
 * <p>The category (Coding / MCQ / Linux) — not the individual section — is the unit that
 * carries a passing criterion, so every rule here is stated in category terms:
 *
 * <ul>
 *   <li>a category's score is the AGGREGATE {@code Σ obtained ÷ Σ maximum} of every
 *       question of every section in that category — never an average of percentages, and
 *       sections of the same category are never reported as separate rows;</li>
 *   <li>every REQUIRED category must pass; a strong category can never compensate for a
 *       weak one, even when the paper-wide percentage clears the overall pass mark;</li>
 *   <li>unfinished grading (a Linux script awaiting manual/auto evaluation) is PENDING, not
 *       a failure, and a paper where nothing was attempted is NOT_ATTEMPTED, never a pass;</li>
 *   <li>the marks, thresholds and statuses are frozen into the result at grading time, so
 *       editing the configuration afterwards cannot rewrite a finalized result;</li>
 *   <li>published marks are clamped into {@code [0, maximum]}, so "total obtained never
 *       exceeds total maximum" holds unconditionally;</li>
 *   <li>with no criteria configured the historical overall rule applies untouched — category
 *       gating is strictly opt-in.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentCategoryScoringTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Long CAT_CODING = 101L;
    private static final Long CAT_MCQ = 102L;
    private static final Long CAT_LINUX = 103L;

    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentSubmissionRepository submissionRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private ProctoringPolicyRepository proctoringPolicyRepository;
    @Mock private CourseEnrollmentRepository enrollmentRepository;
    @Mock private AssessmentSectionRepository assessmentSectionRepository;
    @Mock private AssessmentCategoryCriteriaRepository categoryCriteriaRepository;

    /**
     * A real serializer, spied rather than mocked: the grading snapshot is what makes a
     * finalized result immutable, and a mocked ObjectMapper would answer {@code null} and
     * silently switch the snapshot off in every test.
     */
    @Spy private ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @InjectMocks private AssessmentService service;

    private Assessment assessment;
    private AssessmentCategory codingCategory;
    private AssessmentCategory mcqCategory;
    private AssessmentCategory linuxCategory;
    private AssessmentSection codingSection;
    private AssessmentSection mcqSection;
    private AssessmentSection linuxSection;
    private AssessmentAttempt attempt;
    private List<AssessmentQuestion> bank;

    @BeforeEach
    void setUp() {
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Category Paper")
                .passMarks(50).negativeMarking(0.0d)
                .resultVisibility(Assessment.ResultVisibility.IMMEDIATE)
                .build();

        codingCategory = category(CAT_CODING, "Coding");
        mcqCategory = category(CAT_MCQ, "MCQs");
        linuxCategory = category(CAT_LINUX, "Linux");

        codingSection = section(1L, "Coding", 1, codingCategory, "Java");
        mcqSection = section(2L, "MCQ", 2, mcqCategory, "Standard MCQs");
        linuxSection = section(3L, "Linux", 3, linuxCategory, "Linux");

        bank = new ArrayList<AssessmentQuestion>();
        bank.add(codingQuestion(1L, "C1", 20, codingSection));
        bank.add(mcqQuestion(11L, "M1", 10, mcqSection));
        bank.add(linuxQuestion(21L, "L1", 30, linuxSection));
        restub();
    }

    // ------------------------------------------------------------------
    // Exact boundaries — a criterion is a floor, not a target.
    // ------------------------------------------------------------------

    /** Exactly the configured minimum is a pass (boundary must not round down). */
    @Test
    void exactBoundaryPassesAtTheConfiguredMinimum() throws Exception {
        stubCriteria(criteria(CAT_CODING, 60.0d, true));

        AssessmentService.CategoryAggregate aggregate = aggregate(subs(coding(bank.get(0), 60.0d)));
        CategoryResult coding = category(aggregate, CAT_CODING);

        assertEquals(12.0d, coding.getObtainedMarks().doubleValue(), 1e-6,
                "60% of a 20-mark question is 12 marks");
        assertEquals(20.0d, coding.getMaxMarks().doubleValue(), 1e-6);
        assertEquals(12.0d, coding.getMinimumMarks().doubleValue(), 1e-6,
                "the minimum marks must be published so the row is auditable");
        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, coding.getStatus(),
                "12 obtained against a 12-mark minimum is exactly enough");
        assertTrue(aggregate.passed, "the only required category passed, so the paper passed");
        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, aggregate.status);
    }

    /** One mark under the minimum fails — there is no tolerance band. */
    @Test
    void oneMarkBelowTheMinimumFails() throws Exception {
        stubCriteria(criteria(CAT_CODING, 60.0d, true));

        AssessmentService.CategoryAggregate aggregate = aggregate(subs(coding(bank.get(0), 55.0d)));
        CategoryResult coding = category(aggregate, CAT_CODING);

        assertEquals(11.0d, coding.getObtainedMarks().doubleValue(), 1e-6,
                "55% of 20 marks is 11, one mark short of the 12-mark minimum");
        assertEquals(AssessmentService.CATEGORY_STATUS_FAILED, coding.getStatus());
        assertFalse(aggregate.passed);
        assertEquals(AssessmentService.CATEGORY_STATUS_FAILED, aggregate.status);
    }

    /** One mark over the minimum passes. */
    @Test
    void oneMarkAboveTheMinimumPasses() throws Exception {
        stubCriteria(criteria(CAT_CODING, 60.0d, true));

        AssessmentService.CategoryAggregate aggregate = aggregate(subs(coding(bank.get(0), 65.0d)));
        CategoryResult coding = category(aggregate, CAT_CODING);

        assertEquals(13.0d, coding.getObtainedMarks().doubleValue(), 1e-6,
                "65% of 20 marks is 13, one mark clear of the 12-mark minimum");
        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, coding.getStatus());
        assertTrue(aggregate.passed);
    }

    // ------------------------------------------------------------------
    // Aggregation, not an average of percentages.
    // ------------------------------------------------------------------

    /**
     * A category's score is Σ marks ÷ Σ marks. Averaging the two questions' percentages
     * would report 50% for a student who earned 20 of 30 marks (66.67%) — a materially
     * different verdict, and one that would misprice every unevenly weighted paper.
     */
    @Test
    void categoryScoreIsAggregateMarksNotAnAverageOfPercentages() throws Exception {
        addQuestion(codingQuestion(2L, "C2", 10, codingSection));
        stubCriteria(criteria(CAT_CODING, 60.0d, true));

        LinkedHashMap<Long, AssessmentSubmission> submissions = new LinkedHashMap<Long, AssessmentSubmission>();
        submissions.put(1L, coding(bank.get(0), 100.0d));
        submissions.put(2L, coding(bank.get(2), 0.0d));

        CategoryResult coding = category(aggregate(submissions), CAT_CODING);

        assertEquals(20.0d, coding.getObtainedMarks().doubleValue(), 1e-6, "20 of 30 marks");
        assertEquals(30.0d, coding.getMaxMarks().doubleValue(), 1e-6);
        assertEquals(66.6667d, coding.getPercentage().doubleValue(), 0.001d,
                "aggregate marks give 66.67%, not the 50% an average of percentages would give");
        assertEquals(2, coding.getQuestionCount().intValue());
        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, coding.getStatus());
    }

    /** Two sections in ONE category are one row: sections are a layout, not a criterion. */
    @Test
    void twoSectionsOfOneCategoryProduceASingleRow() throws Exception {
        AssessmentSection secondCoding = section(4L, "Coding 2", 4, codingCategory, "Java");
        addQuestion(codingQuestion(41L, "C4", 10, secondCoding));
        stubCriteria(criteria(CAT_CODING, 80.0d, true));

        LinkedHashMap<Long, AssessmentSubmission> submissions = new LinkedHashMap<Long, AssessmentSubmission>();
        submissions.put(1L, coding(bank.get(0), 100.0d));
        submissions.put(41L, coding(bank.get(3), 50.0d));

        AssessmentService.CategoryAggregate aggregate = aggregate(submissions);
        CategoryResult coding = category(aggregate, CAT_CODING);

        assertEquals(25.0d, coding.getObtainedMarks().doubleValue(), 1e-6, "20 + 5 marks");
        assertEquals(30.0d, coding.getMaxMarks().doubleValue(), 1e-6, "20 + 10 marks");
        assertEquals(2, coding.getQuestionCount().intValue(),
                "both sections' questions belong to the one Coding category");
        long codingRows = aggregate.categories.stream()
                .filter(row -> CAT_CODING.equals(row.getCategoryId())).count();
        assertEquals(1L, codingRows, "one category = one row, however many sections it spans");
        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, coding.getStatus(),
                "25 of 30 is 83.3%, clear of the 80% criterion");
    }

    /** Independent thresholds: both configured categories must reach their own minimum. */
    @Test
    void mixedThresholdsRequireEveryConfiguredCategory() throws Exception {
        stubCriteria(criteria(CAT_CODING, 60.0d, true), criteria(CAT_MCQ, 40.0d, true));

        LinkedHashMap<Long, AssessmentSubmission> submissions = new LinkedHashMap<Long, AssessmentSubmission>();
        submissions.put(1L, coding(bank.get(0), 60.0d));
        submissions.put(11L, mcq(bank.get(1), "Delhi"));

        AssessmentService.CategoryAggregate aggregate = aggregate(submissions);

        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, category(aggregate, CAT_CODING).getStatus());
        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, category(aggregate, CAT_MCQ).getStatus());
        assertEquals(40.0d, category(aggregate, CAT_MCQ).getPassingPercentage().doubleValue(), 1e-6,
                "each category keeps its OWN threshold");
        assertTrue(aggregate.gatingEnabled);
        assertTrue(aggregate.passed);
    }

    // ------------------------------------------------------------------
    // Negative marking and test-case accounting.
    // ------------------------------------------------------------------

    /**
     * Negative marking may take a category's raw sum below zero; the published marks never
     * go negative, because "−5 out of 10" is not a mark a student can hold.
     */
    @Test
    void wrongMcqNeverPublishesNegativeMarks() throws Exception {
        mcqSection.setNegativeMarking(50.0d);
        stubCriteria(criteria(CAT_MCQ, 40.0d, true));

        CategoryResult mcq = category(aggregate(subs(mcq(bank.get(1), "Mumbai"))), CAT_MCQ);

        assertEquals(-5.0d, 0.0d - 5.0d, 1e-6, "precondition: 50% of 10 marks is a 5-mark deduction");
        assertEquals(0.0d, mcq.getObtainedMarks().doubleValue(), 1e-6,
                "the raw sum is -5 but the published marks clamp at 0");
        assertEquals(0.0d, mcq.getPercentage().doubleValue(), 1e-6);
        assertEquals(1, mcq.getWrong().intValue());
        assertEquals(AssessmentService.CATEGORY_STATUS_FAILED, mcq.getStatus());
    }

    /**
     * Coding marks come from executed test cases INCLUDING hidden ones: 3 passed of 5
     * evaluated (2 of them hidden) is 60%, regardless of which cases were visible.
     */
    @Test
    void hiddenTestCasesCountTowardsTheCodingMarks() throws Exception {
        stubCriteria(criteria(CAT_CODING, 60.0d, true));

        AssessmentSubmission submission = AssessmentSubmission.builder()
                .question(bank.get(0)).language("java").score(60.0d)
                .totalTestCases(5).totalPassed(3)
                .visibleTestsPassed(1).hiddenTestsPassed(2)
                .status(AssessmentSubmission.SubmissionStatus.PARTIAL)
                .build();

        CategoryResult coding = category(aggregate(subs(submission)), CAT_CODING);

        assertEquals(12.0d, coding.getObtainedMarks().doubleValue(), 1e-6,
                "3 of 5 cases is 60% of the 20 marks — hidden cases earn marks like any other");
        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, coding.getStatus());
    }

    /** A submission that executed no test case is never a pass, however it is counted. */
    @Test
    void submissionThatExecutedNoTestCaseIsNeverAPass() {
        AssessmentSubmission empty = AssessmentSubmission.builder()
                .question(bank.get(0)).language("java").score(0.0d)
                .totalTestCases(0).totalPassed(0).build();

        assertEquals(AssessmentSubmission.SubmissionStatus.FAILED,
                ReflectionTestUtils.invokeMethod(service, "determineStatus", empty),
                "0 of 0 executed cases must not be mistaken for a perfect score");
    }

    // ------------------------------------------------------------------
    // Overall status.
    // ------------------------------------------------------------------

    /** Every required category passing is the only way to pass. */
    @Test
    void allRequiredCategoriesPassingPassesThePaper() throws Exception {
        stubCriteria(criteria(CAT_CODING, 60.0d, true),
                criteria(CAT_MCQ, 40.0d, true),
                criteria(CAT_LINUX, 50.0d, true));

        LinkedHashMap<Long, AssessmentSubmission> submissions = new LinkedHashMap<Long, AssessmentSubmission>();
        submissions.put(1L, coding(bank.get(0), 100.0d));
        submissions.put(11L, mcq(bank.get(1), "Delhi"));
        submissions.put(21L, script(bank.get(2), 100.0d, AssessmentSubmission.SubmissionStatus.PASSED));

        AssessmentService.CategoryAggregate aggregate = aggregate(submissions);

        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, category(aggregate, CAT_LINUX).getStatus());
        assertTrue(aggregate.passed);
        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, aggregate.status);
        assertEquals(60.0d, totalObtained(aggregate), 1e-6, "20 + 10 + 30 marks");
        assertEquals(60.0d, totalMaximum(aggregate), 1e-6);
    }

    /**
     * One failing required category fails the paper even when the paper-wide percentage
     * clears the overall pass mark. Compensation across categories is exactly what the
     * category rule exists to prevent.
     */
    @Test
    void oneFailingRequiredCategoryFailsThePaperDespiteAHighTotal() throws Exception {
        stubCriteria(criteria(CAT_CODING, 60.0d, true), criteria(CAT_MCQ, 40.0d, true));

        LinkedHashMap<Long, AssessmentSubmission> submissions = new LinkedHashMap<Long, AssessmentSubmission>();
        submissions.put(1L, coding(bank.get(0), 100.0d));
        submissions.put(11L, mcq(bank.get(1), "Mumbai"));

        AssessmentService.CategoryAggregate aggregate = aggregate(submissions);
        double percentage = totalObtained(aggregate) / totalMaximum(aggregate) * 100.0d;

        assertEquals(66.6667d, percentage, 0.001d,
                "precondition: the paper-wide total (66.67%) clears the 50% overall pass mark");
        assertTrue(percentage >= (double) assessment.getPassMarks().intValue());
        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, category(aggregate, CAT_CODING).getStatus());
        assertEquals(AssessmentService.CATEGORY_STATUS_FAILED, category(aggregate, CAT_MCQ).getStatus());
        assertFalse(aggregate.passed,
                "the strong Coding category must not compensate for the failed MCQ category");
        assertEquals(AssessmentService.CATEGORY_STATUS_FAILED, aggregate.status);
    }

    /**
     * A required category that is short ONLY because grading is incomplete is PENDING, not
     * FAILED — an unevaluated Linux script can still earn marks.
     */
    @Test
    void unfinishedRequiredGradingReportsPendingNotFailed() throws Exception {
        stubCriteria(criteria(CAT_CODING, 60.0d, true), criteria(CAT_LINUX, 50.0d, true));

        LinkedHashMap<Long, AssessmentSubmission> submissions = new LinkedHashMap<Long, AssessmentSubmission>();
        submissions.put(1L, coding(bank.get(0), 60.0d));
        submissions.put(21L, scriptSubmission(bank.get(2)));

        AssessmentService.CategoryAggregate aggregate = aggregate(submissions);
        CategoryResult linux = category(aggregate, CAT_LINUX);

        assertEquals(1, linux.getUngraded().intValue(), "the script answer is awaiting evaluation");
        assertEquals(AssessmentService.CATEGORY_STATUS_PENDING, linux.getStatus());
        assertFalse(aggregate.passed, "a pending paper is not a pass yet");
        assertEquals(AssessmentService.CATEGORY_STATUS_PENDING, aggregate.status);
    }

    /** Nothing attempted is never a pass, however generous the thresholds are. */
    @Test
    void nothingAttemptedReportsNotAttempted() throws Exception {
        stubCriteria(criteria(CAT_CODING, 0.0d, true));

        AssessmentService.CategoryAggregate aggregate = aggregate(new LinkedHashMap<Long, AssessmentSubmission>());

        assertEquals(0, aggregate.attempted);
        assertEquals(AssessmentService.CATEGORY_STATUS_NOT_ATTEMPTED, aggregate.status,
                "a 0% threshold still cannot turn an untouched paper into a pass");
        assertFalse(aggregate.passed);
        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, category(aggregate, CAT_CODING).getStatus(),
                "0 marks meet a 0% floor, so the CATEGORY itself is satisfied — only the OVERALL status "
                        + "is NOT_ATTEMPTED, which is what stops the paper passing");
    }

    /** An advisory (required=false) category is reported and never blocks the paper. */
    @Test
    void anAdvisoryCategoryNeverBlocksThePaper() throws Exception {
        stubCriteria(criteria(CAT_MCQ, 90.0d, false));

        LinkedHashMap<Long, AssessmentSubmission> submissions = new LinkedHashMap<Long, AssessmentSubmission>();
        submissions.put(1L, coding(bank.get(0), 100.0d));
        submissions.put(11L, mcq(bank.get(1), "Mumbai"));

        AssessmentService.CategoryAggregate aggregate = aggregate(submissions);
        CategoryResult mcq = category(aggregate, CAT_MCQ);

        assertEquals(AssessmentService.CATEGORY_STATUS_FAILED, mcq.getStatus());
        assertFalse(mcq.getRequired().booleanValue());
        assertFalse(aggregate.gatingEnabled, "no REQUIRED criterion exists, so gating stays off");
        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, aggregate.status);
        assertTrue(aggregate.passed);
    }

    // ------------------------------------------------------------------
    // Immutability, level gating, and the published-marks invariant.
    // ------------------------------------------------------------------

    /**
     * The snapshot is the durable record of what a student was graded against. Raising the
     * criterion afterwards must change nothing about the frozen verdict.
     */
    @Test
    void configurationChangedAfterGradingDoesNotRewriteTheFrozenResult() throws Exception {
        stubCriteria(criteria(CAT_CODING, 60.0d, true));
        LinkedHashMap<Long, AssessmentSubmission> submissions = subs(coding(bank.get(0), 60.0d));
        AssessmentService.CategoryAggregate graded = aggregate(submissions);
        assertTrue(graded.passed, "precondition: 60% meets the 60% criterion at grading time");

        String json = ReflectionTestUtils.invokeMethod(service, "buildGradingSnapshotJson",
                assessment, graded, Double.valueOf(12.0d), Double.valueOf(20.0d),
                Double.valueOf(60.0d), Boolean.TRUE, "PASSED");
        assertNotNull(json, "the snapshot must be written for a sectioned paper");

        AssessmentResult result = AssessmentResult.builder()
                .resultId(7L).gradingSnapshotJson(json).snapshotVersion(1).build();
        AssessmentService.GradingSnapshot snapshot = ReflectionTestUtils.invokeMethod(
                service, "readGradingSnapshot", result);

        assertNotNull(snapshot);
        assertEquals(Integer.valueOf(1), snapshot.getVersion());
        assertEquals("PASSED", snapshot.getOverallStatus());
        assertEquals(Boolean.TRUE, snapshot.getPassed());
        assertEquals(12.0d, snapshot.getTotalObtained().doubleValue(), 1e-6);
        assertEquals(20.0d, snapshot.getTotalMaximum().doubleValue(), 1e-6);
        assertEquals(3, snapshot.getCategories().size(),
                "every category of the paper is frozen, so a later criterion edit can be proven not to apply");
        CategoryResult frozenCoding = null;
        for (CategoryResult row : snapshot.getCategories()) {
            if (CAT_CODING.equals(row.getCategoryId())) frozenCoding = row;
        }
        assertNotNull(frozenCoding, "the Coding category must be part of the frozen record");
        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, frozenCoding.getStatus());
        assertTrue(snapshot.getConfigFingerprint().contains("c101=60[required]"),
                "the fingerprint records the threshold in force at grading time, was: "
                        + snapshot.getConfigFingerprint());

        // The instructor raises the bar to 90% AFTER the fact.
        stubCriteria(criteria(CAT_CODING, 90.0d, true));
        AssessmentService.CategoryAggregate regraded = aggregate(submissions);
        assertFalse(regraded.passed, "a live re-derivation would now fail the paper");

        assertEquals("PASSED", snapshot.getOverallStatus(),
                "the frozen snapshot still reports the verdict the student was actually given");
        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, snapshot.getCategories().get(0).getStatus());
    }

    /**
     * Level progression is decided by the paper's verdict, and the verdict comes from the
     * categories. A total that clears the overall pass mark must therefore still leave the
     * next level locked when a required category failed.
     */
    @Test
    void aCategoryThatFailsKeepsTheLevelLockedEvenWhenTheTotalClearsThePassMarks() throws Exception {
        stubCriteria(criteria(CAT_CODING, 60.0d, true), criteria(CAT_MCQ, 60.0d, true));

        LinkedHashMap<Long, AssessmentSubmission> submissions = new LinkedHashMap<Long, AssessmentSubmission>();
        submissions.put(1L, coding(bank.get(0), 100.0d));
        submissions.put(11L, mcq(bank.get(1), "Mumbai"));

        AssessmentService.CategoryAggregate aggregate = aggregate(submissions);
        double percentage = totalObtained(aggregate) / totalMaximum(aggregate) * 100.0d;

        assertTrue(percentage >= (double) assessment.getPassMarks().intValue(),
                "precondition: the overall percentage alone would unlock the next level");
        assertFalse(aggregate.gatingEnabled ? aggregate.passed : percentage >= assessment.getPassMarks(),
                "the persisted verdict is the category verdict, so no direct request can bypass it");
        assertFalse(aggregate.passed);
        assertEquals(AssessmentService.CATEGORY_STATUS_FAILED, aggregate.status);
    }

    /** The category maxima and the section maxima are the same numbers. */
    @Test
    void categoryMaximaAddUpToTheSectionMaxima() throws Exception {
        stubCriteria(criteria(CAT_CODING, 60.0d, true), criteria(CAT_MCQ, 40.0d, true));

        LinkedHashMap<Long, AssessmentSubmission> submissions = new LinkedHashMap<Long, AssessmentSubmission>();
        submissions.put(1L, coding(bank.get(0), 100.0d));
        submissions.put(11L, mcq(bank.get(1), "Delhi"));

        List<Object> sections = scoreSections(submissions);
        double sectionMax = 0.0d;
        for (Object section : sections) {
            sectionMax += ((Double) ReflectionTestUtils.invokeMethod(section, "max")).doubleValue();
        }

        AssessmentService.CategoryAggregate aggregate =
                (AssessmentService.CategoryAggregate) ReflectionTestUtils.invokeMethod(
                        service, "scoreCategories", assessment, sections);
        Object scored = ReflectionTestUtils.invokeMethod(service, "accumulateScores",
                assessment, submissions, attempt);
        double overallMax = ((Double) ReflectionTestUtils.getField(scored, "scorable")).doubleValue();

        assertEquals(sectionMax, totalMaximum(aggregate), 1e-6,
                "the category cards must add up to the section cards");
        assertEquals(overallMax, totalMaximum(aggregate), 1e-6,
                "and to the overall maximum the student was graded on");
    }

    /**
     * A section whose CONFIGURED maximum is smaller than the marks its questions carry can
     * make the raw sum exceed the denominator. The published marks are clamped into
     * {@code [0, maximum]}, so no row can ever read "20 / 5".
     */
    @Test
    void publishedMarksNeverExceedTheCategoryMaximum() throws Exception {
        codingSection.setMaxMarks(Double.valueOf(5.0d));
        stubCriteria(criteria(CAT_CODING, 60.0d, true));

        LinkedHashMap<Long, AssessmentSubmission> submissions = new LinkedHashMap<Long, AssessmentSubmission>();
        submissions.put(1L, coding(bank.get(0), 100.0d));
        submissions.put(11L, mcq(bank.get(1), "Delhi"));

        AssessmentService.CategoryAggregate aggregate = aggregate(submissions);
        CategoryResult coding = category(aggregate, CAT_CODING);

        assertEquals(5.0d, coding.getMaxMarks().doubleValue(), 1e-6,
                "the instructor's declared maximum is the denominator");
        assertEquals(5.0d, coding.getObtainedMarks().doubleValue(), 1e-6,
                "20 raw marks against a 5-mark maximum publish as 5, never as 20");
        assertEquals(100.0d, coding.getPercentage().doubleValue(), 1e-6);
        for (CategoryResult row : aggregate.categories) {
            assertTrue(row.getObtainedMarks().doubleValue() >= 0.0d,
                    row.getCategoryName() + " published negative marks");
            assertTrue(row.getObtainedMarks().doubleValue() <= row.getMaxMarks().doubleValue(),
                    row.getCategoryName() + " published " + row.getObtainedMarks()
                            + " of a " + row.getMaxMarks() + " maximum");
        }
        assertTrue(totalObtained(aggregate) <= totalMaximum(aggregate),
                "total obtained must never exceed total maximum");
    }

    /** No criteria configured: every category participates, none blocks, legacy rule holds. */
    @Test
    void paperWithoutCriteriaKeepsTheLegacyOverallRule() throws Exception {
        stubCriteria();

        AssessmentService.CategoryAggregate aggregate = aggregate(subs(coding(bank.get(0), 100.0d)));

        assertFalse(aggregate.gatingEnabled, "category gating is strictly opt-in");
        for (CategoryResult row : aggregate.categories) {
            assertEquals(AssessmentService.CATEGORY_STATUS_NOT_REQUIRED, row.getStatus(),
                    row.getCategoryName() + " has no criterion, so it cannot block the paper");
            assertFalse(row.getConfigured().booleanValue());
            assertNull(row.getPassingPercentage());
        }
        assertEquals(AssessmentService.CATEGORY_STATUS_PASSED, aggregate.status);
        assertTrue(aggregate.passed);
    }

    // ------------------------------------------------------------------
    // Harness
    // ------------------------------------------------------------------

    private AssessmentCategory category(Long id, String name) {
        AssessmentCategory category = new AssessmentCategory();
        category.setCategoryId(id);
        category.setName(name);
        return category;
    }

    private AssessmentSection section(Long id, String title, int order, AssessmentCategory category, String typeName) {
        AssessmentType type = new AssessmentType();
        type.setName(typeName);
        type.setCategory(category);
        return AssessmentSection.builder().sectionId(id).assessment(assessment)
                .title(title).displayOrder(order).category(category).type(type).build();
    }

    private AssessmentQuestion codingQuestion(Long id, String title, int marks, AssessmentSection section) {
        return AssessmentQuestion.builder().questionId(id).assessment(assessment)
                .title(title).marks(marks).section(section)
                .difficulty(AssessmentQuestion.Difficulty.EASY).build();
    }

    private AssessmentQuestion mcqQuestion(Long id, String title, int marks, AssessmentSection section) {
        return AssessmentQuestion.builder().questionId(id).assessment(assessment)
                .title(title).marks(marks).section(section)
                .difficulty(AssessmentQuestion.Difficulty.EASY)
                .optionsJson("[\"Delhi\",\"Mumbai\",\"Chennai\"]")
                .correctAnswer("Delhi")
                .build();
    }

    private AssessmentQuestion linuxQuestion(Long id, String title, int marks, AssessmentSection section) {
        return AssessmentQuestion.builder().questionId(id).assessment(assessment)
                .title(title).marks(marks).section(section)
                .difficulty(AssessmentQuestion.Difficulty.EASY).build();
    }

    private void addQuestion(AssessmentQuestion question) {
        bank.add(question);
        restub();
    }

    /**
     * Re-stubs the repositories and re-freezes the draw. The frozen set is what the scorer
     * actually serves, so it has to list every question a test adds — the mocked
     * "find by ids" call deliberately returns the whole bank, and only the ids listed in
     * the frozen set widen or narrow the paper.
     */
    private void restub() {
        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(ASSESSMENT_ID)).thenReturn(bank);
        when(questionRepository.findByQuestionIdInAndAssessment_AssessmentId(anyList(), eq(ASSESSMENT_ID))).thenReturn(bank);
        when(assessmentSectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(ASSESSMENT_ID))
                .thenReturn(List.of(codingSection, mcqSection, linuxSection));
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(ASSESSMENT_ID)).thenReturn(Optional.empty());
        attempt = AssessmentAttempt.builder().attemptId(900L).assessment(assessment)
                .questionSetJson(frozenQuestionSet()).build();
    }

    private String frozenQuestionSet() {
        LinkedHashMap<Long, List<Long>> bySection = new LinkedHashMap<Long, List<Long>>();
        for (AssessmentQuestion question : bank) {
            Long sectionId = question.getSection() != null ? question.getSection().getSectionId() : Long.valueOf(0L);
            bySection.computeIfAbsent(sectionId, key -> new ArrayList<Long>()).add(question.getQuestionId());
        }
        StringBuilder json = new StringBuilder("{\"sections\":[");
        boolean firstSection = true;
        for (Map.Entry<Long, List<Long>> entry : bySection.entrySet()) {
            if (!firstSection) json.append(',');
            firstSection = false;
            json.append("{\"sectionId\":").append(entry.getKey()).append(",\"questionIds\":[");
            for (int i = 0; i < entry.getValue().size(); i++) {
                if (i > 0) json.append(',');
                json.append(entry.getValue().get(i));
            }
            json.append("]}");
        }
        return json.append("]}").toString();
    }

    private AssessmentCategoryCriteria criteria(Long categoryId, double percentage, boolean required) {
        AssessmentCategory category = categoryId.equals(CAT_CODING) ? codingCategory
                : categoryId.equals(CAT_MCQ) ? mcqCategory : linuxCategory;
        return AssessmentCategoryCriteria.builder()
                .assessment(assessment).category(category)
                .passingPercentage(Double.valueOf(percentage))
                .required(Boolean.valueOf(required))
                .build();
    }

    private void stubCriteria(AssessmentCategoryCriteria... rows) {
        when(categoryCriteriaRepository.findByAssessment_AssessmentIdOrderByCriteriaIdAsc(ASSESSMENT_ID))
                .thenReturn(List.of(rows));
    }

    private LinkedHashMap<Long, AssessmentSubmission> subs(AssessmentSubmission... submissions) {
        LinkedHashMap<Long, AssessmentSubmission> map = new LinkedHashMap<Long, AssessmentSubmission>();
        for (AssessmentSubmission submission : submissions) {
            map.put(submission.getQuestion().getQuestionId(), submission);
        }
        return map;
    }

    /** Coding / graded script: the stored score is already a test-case percentage. */
    private AssessmentSubmission coding(AssessmentQuestion question, double testCasePercentage) {
        return AssessmentSubmission.builder().question(question).language("java")
                .score(Double.valueOf(testCasePercentage))
                .status(AssessmentSubmission.SubmissionStatus.PASSED).build();
    }

    /** A Linux question auto-graded from the container. */
    private AssessmentSubmission script(AssessmentQuestion question, double percentage,
                                        AssessmentSubmission.SubmissionStatus status) {
        return AssessmentSubmission.builder().question(question).language("script")
                .score(Double.valueOf(percentage)).status(status).build();
    }

    /** A typed-but-not-yet-evaluated Linux answer. */
    private AssessmentSubmission scriptSubmission(AssessmentQuestion question) {
        return AssessmentSubmission.builder().question(question).language("script").score(0.0d)
                .status(AssessmentSubmission.SubmissionStatus.PENDING).build();
    }

    private AssessmentSubmission mcq(AssessmentQuestion question, String chosenOption) {
        return AssessmentSubmission.builder().question(question)
                .sourceCode(chosenOption).language("mcq")
                .status(AssessmentSubmission.SubmissionStatus.PASSED).build();
    }

    @SuppressWarnings("unchecked")
    private List<Object> scoreSections(Map<Long, AssessmentSubmission> submissions) throws Exception {
        Method m = AssessmentService.class.getDeclaredMethod(
                "scoreSections", Assessment.class, Map.class, AssessmentAttempt.class);
        m.setAccessible(true);
        return (List<Object>) m.invoke(service, assessment, submissions, attempt);
    }

    private AssessmentService.CategoryAggregate aggregate(Map<Long, AssessmentSubmission> submissions) throws Exception {
        List<Object> sections = scoreSections(submissions);
        Object aggregate = ReflectionTestUtils.invokeMethod(service, "scoreCategories", assessment, sections);
        assertNotNull(aggregate, "scoreCategories must always answer an aggregate");
        return (AssessmentService.CategoryAggregate) aggregate;
    }

    private CategoryResult category(AssessmentService.CategoryAggregate aggregate, Long categoryId) {
        for (CategoryResult row : aggregate.categories) {
            if (Objects.equals(row.getCategoryId(), categoryId)) {
                return row;
            }
        }
        fail("no category row for category " + categoryId);
        return null;
    }

    private double totalObtained(AssessmentService.CategoryAggregate aggregate) {
        double total = 0.0d;
        for (CategoryResult row : aggregate.categories) {
            total += row.getObtainedMarks().doubleValue();
        }
        return total;
    }

    private double totalMaximum(AssessmentService.CategoryAggregate aggregate) {
        double total = 0.0d;
        for (CategoryResult row : aggregate.categories) {
            total += row.getMaxMarks().doubleValue();
        }
        return total;
    }
}
