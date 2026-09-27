package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.ProctoringPolicy;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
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

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * The question draw for a multi-section assessment must be made PER SECTION.
 *
 * <p>Bug: the draw shuffled the whole bank and took a single global count, so with a
 * global count smaller than the section count some sections received zero questions — a
 * configured section could silently never be asked. Section-level "questions per attempt"
 * is a per-section setting, so the draw has to honour it per section.
 *
 * <p>Also covers the structured frozen question set: the section each question was drawn
 * for is persisted, and legacy flat-id frozen sets written before section-aware draws must
 * still be readable so no existing attempt breaks.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentSectionQuestionDrawTest {

    private static final Long ASSESSMENT_ID = 6098L;

    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentSectionRepository sectionRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private ProctoringPolicyRepository proctoringPolicyRepository;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks private AssessmentService service;

    private Assessment assessment;
    private AssessmentSection codingSection;
    private AssessmentSection mcqSection;
    private List<AssessmentQuestion> bank;

    @BeforeEach
    void setUp() {
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Multi Section").build();
        codingSection = AssessmentSection.builder().sectionId(1L).assessment(assessment)
                .title("Coding").displayOrder(1).build();
        mcqSection = AssessmentSection.builder().sectionId(2L).assessment(assessment)
                .title("MCQ").displayOrder(2).build();

        bank = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            bank.add(AssessmentQuestion.builder().questionId((long) i).assessment(assessment)
                    .title("Coding Q" + i).section(codingSection).build());
        }
        for (int i = 11; i <= 20; i++) {
            bank.add(AssessmentQuestion.builder().questionId((long) i).assessment(assessment)
                    .title("MCQ Q" + i).section(mcqSection).build());
        }

        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(ASSESSMENT_ID))
                .thenReturn(bank);
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(ASSESSMENT_ID))
                .thenReturn(Optional.empty());
        when(attemptRepository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @SuppressWarnings("unchecked")
    private List<AssessmentQuestion> draw(Integer globalCount) throws Exception {
        assessment.setQuestionCount(globalCount);
        Method m = AssessmentService.class.getDeclaredMethod(
                "computeDraw", Assessment.class, List.class, Random.class);
        m.setAccessible(true);
        return (List<AssessmentQuestion>) m.invoke(service, assessment, bank, new Random(7L));
    }

    @SuppressWarnings("unchecked")
    private List<AssessmentQuestion> drawWithSeed(Integer globalCount, long seed) throws Exception {
        assessment.setQuestionCount(globalCount);
        Method m = AssessmentService.class.getDeclaredMethod(
                "computeDraw", Assessment.class, List.class, Random.class);
        m.setAccessible(true);
        return (List<AssessmentQuestion>) m.invoke(service, assessment, bank, new Random(seed));
    }

    private List<Long> ids(List<AssessmentQuestion> drawn) {
        return drawn.stream().map(AssessmentQuestion::getQuestionId).toList();
    }

    private long countIn(List<AssessmentQuestion> drawn, AssessmentSection section) {
        return drawn.stream().filter(q -> q.getSection() != null
                && section.getSectionId().equals(q.getSection().getSectionId())).count();
    }

    /**
     * The regression: a global count of 1 with 2 sections used to leave one section with
     * nothing. With per-section configuration each section is drawn from its own bank.
     */
    @Test
    void perSectionCountIsHonouredForEverySection() throws Exception {
        codingSection.setQuestionsPerAttempt(3);
        mcqSection.setQuestionsPerAttempt(5);

        List<AssessmentQuestion> drawn = draw(1);

        assertEquals(3L, countIn(drawn, codingSection), "Coding section must get its configured 3");
        assertEquals(5L, countIn(drawn, mcqSection), "MCQ section must get its configured 5");
        assertEquals(8, drawn.size());
    }

    /** A section that does not override contributes its whole bank, so nothing is starved. */
    @Test
    void sectionWithoutOverrideContributesAllOfItsQuestions() throws Exception {
        codingSection.setQuestionsPerAttempt(2);
        mcqSection.setQuestionsPerAttempt(null);

        List<AssessmentQuestion> drawn = draw(1);

        assertEquals(2L, countIn(drawn, codingSection));
        assertEquals(10L, countIn(drawn, mcqSection), "an un-overriding section keeps all its questions");
    }

    /** A section asking for more than it has is clamped to its own bank size, never padded. */
    @Test
    void sectionRequestingMoreThanAvailableIsClamped() throws Exception {
        codingSection.setQuestionsPerAttempt(99);
        mcqSection.setQuestionsPerAttempt(4);

        List<AssessmentQuestion> drawn = draw(1);

        assertEquals(10L, countIn(drawn, codingSection));
        assertEquals(4L, countIn(drawn, mcqSection));
    }

    /**
     * No section overrides the count, so the pre-existing global draw must be used
     * unchanged — this is what keeps every current single-section and multi-section
     * assessment behaving exactly as before.
     */
    @Test
    void withoutAnySectionOverrideTheGlobalDrawIsUnchanged() throws Exception {
        List<AssessmentQuestion> drawn = draw(4);

        assertEquals(4, drawn.size(), "a global count of 4 must still yield 4 questions overall");
        assertEquals((long) drawn.size(), countIn(drawn, codingSection) + countIn(drawn, mcqSection),
                "every drawn question is still attributed to its section");
    }

    /** The frozen set records which section each question was drawn for. */
    @Test
    void frozenQuestionSetRecordsTheSectionLayout() throws Exception {
        codingSection.setQuestionsPerAttempt(2);
        mcqSection.setQuestionsPerAttempt(2);
        List<AssessmentQuestion> drawn = draw(1);

        AssessmentAttempt attempt = AssessmentAttempt.builder()
                .attemptId(500L).assessment(assessment).build();
        Method freeze = AssessmentService.class.getDeclaredMethod(
                "freezeQuestionSet", AssessmentAttempt.class, List.class);
        freeze.setAccessible(true);
        freeze.invoke(service, attempt, drawn);

        String json = attempt.getQuestionSetJson();
        assertNotNull(json);
        assertTrue(json.contains("\"sectionId\""), "frozen set must record the section each question belongs to: " + json);
        assertTrue(json.contains("\"questionIds\""), "frozen set must record the drawn question ids: " + json);

        // The structured freeze must read back to the same flat, section-grouped ids.
        Method parse = AssessmentService.class.getDeclaredMethod("parseFrozenQuestionIds", String.class);
        parse.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<Long> ids = (List<Long>) parse.invoke(service, json);
        assertEquals(drawn.stream().map(AssessmentQuestion::getQuestionId).collect(Collectors.toList()), ids);
    }

    /** A legacy flat-id frozen set (every pre-section attempt) must still be readable. */
    @Test
    void legacyFlatFrozenQuestionSetIsStillReadable() throws Exception {
        Method parse = AssessmentService.class.getDeclaredMethod("parseFrozenQuestionIds", String.class);
        parse.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<Long> ids = (List<Long>) parse.invoke(service, "[11,12,13]");
        assertEquals(List.of(11L, 12L, 13L), ids);
    }

    /**
     * A legacy frozen set is REPLAYED on the exam, not re-drawn, and the questions keep
     * their section grouping so the section-wise result stays correct.
     */
    @Test
    void legacyFrozenSetIsReplayedForTheExamWithoutRedrawing() throws Exception {
        AssessmentAttempt attempt = AssessmentAttempt.builder()
                .attemptId(501L).assessment(assessment)
                .questionSetJson("[11,12,13]").build();
        when(questionRepository.findByQuestionIdInAndAssessment_AssessmentId(
                org.mockito.ArgumentMatchers.anyList(), org.mockito.ArgumentMatchers.eq(ASSESSMENT_ID)))
                .thenReturn(bank);

        Method replay = AssessmentService.class.getDeclaredMethod(
                "assignedQuestionsForAttempt", Assessment.class, AssessmentAttempt.class, boolean.class);
        replay.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<AssessmentQuestion> served = (List<AssessmentQuestion>) replay.invoke(service, assessment, attempt, false);

        assertEquals(List.of(11L, 12L, 13L),
                served.stream().map(AssessmentQuestion::getQuestionId).collect(Collectors.toList()));
        assertEquals(3, served.size(), "exactly the frozen questions are served, never a fresh draw");
    }

    /**
     * Turning randomization OFF must make the per-section draw deterministic.
     *
     * <p>Before this was honoured, a section with "questions per attempt" still shuffled
     * its pool, so two students taking the same paper out of one shared bank could be
     * served different questions -- the opposite of what the setting promises, and it made
     * a section's paper impossible to reproduce for review.</p>
     */
    @Test
    void randomizationOffGivesEveryStudentTheSameQuestions() throws Exception {
        codingSection.setQuestionsPerAttempt(3);
        mcqSection.setQuestionsPerAttempt(5);
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(ASSESSMENT_ID))
                .thenReturn(Optional.of(ProctoringPolicy.builder()
                        .questionRandomizationEnabled(false).build()));

        List<AssessmentQuestion> first = draw(null);
        List<AssessmentQuestion> second = drawWithSeed(null, 999L);

        assertEquals(ids(first), ids(second),
                "with randomization off every student must get the identical question set");
        assertEquals(3L, countIn(first, codingSection));
        assertEquals(5L, countIn(first, mcqSection));
    }

    /** The counterpart: randomization ON still varies the drawn set per student. */
    @Test
    void randomizationOnStillVariesTheDrawnSet() throws Exception {
        codingSection.setQuestionsPerAttempt(3);
        mcqSection.setQuestionsPerAttempt(5);

        List<AssessmentQuestion> first = draw(null);
        List<AssessmentQuestion> second = drawWithSeed(null, 999L);

        assertNotEquals(ids(first), ids(second),
                "a randomized draw must not collapse to one fixed paper for everyone");
    }

    /**
     * A SECTION that switches randomization off must get its deterministic first-N even
     * when the assessment-level policy enables randomization.
     *
     * <p>Bug: the per-section draw consulted only the global policy flag, so a section
     * that had explicitly turned randomization off was still shuffled. Every student then
     * got a different paper out of that section, and — because the attempt freezes the
     * draw it was served — the result page graded the student against questions the
     * scoring pass had independently re-drawn.</p>
     */
    @Test
    void sectionRandomizationOffWinsOverAssessmentPolicyOn() throws Exception {
        codingSection.setQuestionsPerAttempt(3);
        mcqSection.setQuestionsPerAttempt(5);
        codingSection.setQuestionRandomizationEnabled(Boolean.FALSE);
        mcqSection.setQuestionRandomizationEnabled(Boolean.FALSE);
        // Assessment policy explicitly randomizes -- the section's own switch must win.
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(ASSESSMENT_ID))
                .thenReturn(Optional.of(ProctoringPolicy.builder()
                        .questionRandomizationEnabled(true).build()));

        List<AssessmentQuestion> first = draw(null);
        List<AssessmentQuestion> second = drawWithSeed(null, 999L);

        assertEquals(ids(first), ids(second),
                "a section with randomization off must be identical for every student even when the assessment randomizes");
        assertEquals(List.of(1L, 2L, 3L), first.stream()
                        .filter(q -> codingSection.getSectionId().equals(q.getSection().getSectionId()))
                        .map(AssessmentQuestion::getQuestionId).collect(Collectors.toList()),
                "the section must deterministically take its first-N in bank order");
        assertEquals(List.of(11L, 12L, 13L, 14L, 15L), first.stream()
                        .filter(q -> mcqSection.getSectionId().equals(q.getSection().getSectionId()))
                        .map(AssessmentQuestion::getQuestionId).collect(Collectors.toList()),
                "the MCQ section must deterministically take its first-N in bank order");
    }

    /** The mirror: a section that opts IN randomizes even when the assessment policy is off. */
    @Test
    void sectionRandomizationOnWinsOverAssessmentPolicyOff() throws Exception {
        codingSection.setQuestionsPerAttempt(3);
        codingSection.setQuestionRandomizationEnabled(Boolean.TRUE);
        mcqSection.setQuestionsPerAttempt(5);
        mcqSection.setQuestionRandomizationEnabled(Boolean.FALSE);
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(ASSESSMENT_ID))
                .thenReturn(Optional.of(ProctoringPolicy.builder()
                        .questionRandomizationEnabled(false).build()));

        List<AssessmentQuestion> first = draw(null);
        List<AssessmentQuestion> second = drawWithSeed(null, 999L);

        assertNotEquals(
                first.stream().filter(q -> codingSection.getSectionId().equals(q.getSection().getSectionId()))
                        .map(AssessmentQuestion::getQuestionId).collect(Collectors.toList()),
                second.stream().filter(q -> codingSection.getSectionId().equals(q.getSection().getSectionId()))
                        .map(AssessmentQuestion::getQuestionId).collect(Collectors.toList()),
                "a section that opts into randomization must still vary per student");
        assertEquals(
                first.stream().filter(q -> mcqSection.getSectionId().equals(q.getSection().getSectionId()))
                        .map(AssessmentQuestion::getQuestionId).collect(Collectors.toList()),
                second.stream().filter(q -> mcqSection.getSectionId().equals(q.getSection().getSectionId()))
                        .map(AssessmentQuestion::getQuestionId).collect(Collectors.toList()),
                "the section that kept randomization off must stay identical across students");
    }
}
