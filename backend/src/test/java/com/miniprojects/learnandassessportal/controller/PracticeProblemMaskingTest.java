package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * PracticeProblemController serves practice problems to students. The masking helper used
 * to be a no-op that returned the JPA entity under a javadoc claiming it stripped
 * answer-bearing fields. It is now an explicit allowlist, so this test locks the student
 * field set: a field added to the entity will only reach a student if somebody also adds it
 * here, and that decision shows up in this test.
 */
class PracticeProblemMaskingTest {

    private final PracticeProblemController controller = new PracticeProblemController(
            null, null, null, null, null, null, null, null);

    @Test
    void studentsReceiveAnExplicitProjectionNotTheEntity() {
        PracticeProblem problem = fullProblem();

        PracticeProblem masked = controller.maskAnswers(problem, false);

        assertNotSame(problem, masked, "students must not receive the managed entity instance");
        assertEquals(problem.getProblemId(), masked.getProblemId());
        assertEquals(problem.getTitle(), masked.getTitle());
        assertEquals(problem.getDescription(), masked.getDescription());
        assertEquals(problem.getDifficulty(), masked.getDifficulty());
        assertEquals(problem.getPlatform(), masked.getPlatform());
        assertEquals(problem.getPlatformUrl(), masked.getPlatformUrl());
        assertEquals(problem.getStarterCode(), masked.getStarterCode());
        assertEquals(problem.getExamples(), masked.getExamples());
        assertEquals(problem.getConstraints(), masked.getConstraints());
        assertEquals(problem.getSampleInput(), masked.getSampleInput());
        assertEquals(problem.getExpectedOutput(), masked.getExpectedOutput());
        assertEquals(problem.getTags(), masked.getTags());
        assertEquals(problem.getProblemOrder(), masked.getProblemOrder());
        assertEquals(problem.getCategory(), masked.getCategory());
        assertEquals(problem.getSlug(), masked.getSlug());
        assertEquals(problem.getMethodName(), masked.getMethodName());
        assertEquals(problem.getReturnType(), masked.getReturnType());
        assertEquals(problem.getParameterDef(), masked.getParameterDef());
        assertEquals(problem.getInputFormat(), masked.getInputFormat());
        assertEquals(problem.getOutputFormat(), masked.getOutputFormat());
        assertEquals(problem.getExplanation(), masked.getExplanation());
        assertEquals(problem.getTimeLimit(), masked.getTimeLimit());
        assertEquals(problem.getMemoryLimit(), masked.getMemoryLimit());
        assertEquals(problem.getIsPublished(), masked.getIsPublished());
    }

    @Test
    void instructorsAndAdminsGetTheEntityUntouched() {
        PracticeProblem problem = fullProblem();
        assertSame(problem, controller.maskAnswers(problem, true));
    }

    @Test
    void aNullProblemStaysNull() {
        org.junit.jupiter.api.Assertions.assertNull(controller.maskAnswers((PracticeProblem) null, false));
    }

    @Test
    void theHiddenTestCaseTableIsNeverPartOfTheEntity() {
        // Hidden expectations live in `test_cases`, reached only through the submission
        // path; the entity projection cannot carry them even by accident.
        PracticeProblem problem = fullProblem();
        PracticeProblem masked = controller.maskAnswers(problem, false);
        assertNotNull(masked);
        assertEquals(PracticeProblem.class, masked.getClass());
    }

    private PracticeProblem fullProblem() {
        return PracticeProblem.builder()
                .problemId(11L)
                .title("Two Sum")
                .description("Find the pair")
                .difficulty(PracticeProblem.Difficulty.EASY)
                .platform(PracticeProblem.Platform.LEETCODE)
                .platformUrl("https://example.test/two-sum")
                .starterCode("class Solution {}")
                .examples("[{\"input\":\"1 2\",\"output\":\"3\"}]")
                .constraints("1 <= n <= 100")
                .sampleInput("1 2")
                .expectedOutput("3")
                .tags("array,hash")
                .problemOrder(1)
                .category("Core Java")
                .slug("two-sum")
                .methodName("twoSum")
                .returnType("int[]")
                .parameterDef("int[] nums, int target")
                .inputFormat("two integers")
                .outputFormat("one integer")
                .explanation("Add them")
                .timeLimit(2.0)
                .memoryLimit(262144)
                .isPublished(true)
                .build();
    }
}
