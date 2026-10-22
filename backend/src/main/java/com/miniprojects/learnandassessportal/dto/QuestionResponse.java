package com.miniprojects.learnandassessportal.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentTestCase;
import lombok.Builder;
import lombok.Getter;

import java.util.Comparator;
import java.util.List;

/**
 * Read model for a single authored question as returned by the question-management
 * endpoints.
 *
 * <p>This exists because {@code GET /api/assessments/{id}/questions} used to return the raw
 * {@link AssessmentQuestion} entity. The entity's lazy {@code section} association was still
 * an uninitialized {@code AssessmentSection$HibernateProxy} when Jackson serialized the
 * response, and Jackson refuses to serialize that proxy type, so every request for an
 * assessment whose questions are bound to a section failed with HTTP 500
 * ({@code No serializer found for class ...ByteBuddyInterceptor}). The same problem had
 * already been hit and solved for sections themselves via {@link SectionResponse}.
 *
 * <p>This mapper deliberately reproduces the field names and nesting the previous entity
 * serialization produced ({@code section: {sectionId, title, displayOrder}} and
 * {@code testCases: [...]}) so no client has to change. All lazy references are resolved
 * here, inside the caller's transaction, instead of during serialization.
 */
@Getter
@Builder
@JsonInclude(JsonInclude.Include.ALWAYS)
public class QuestionResponse {

    private Long questionId;
    private String title;
    private String description;
    private String difficulty;
    private String inputFormat;
    private String outputFormat;
    private String constraints;
    private String sampleInput;
    private String sampleOutput;
    private String starterCode;
    private String optionsJson;
    private String correctAnswer;
    private String questionType;
    private Integer marks;
    private Boolean multipleAnswer;
    private String verificationScript;

    /** Mirrors the entity's {@code sectionName} (the section FK's title, or the legacy text). */
    private String sectionName;

    /** Only the section identity the management UI needs; never the whole section entity. */
    private SectionRef section;

    private List<TestCaseResponse> testCases;

    @Getter
    @Builder
    public static class SectionRef {
        private Long sectionId;
        private String title;
        private Integer displayOrder;
    }

    @Getter
    @Builder
    public static class TestCaseResponse {
        private Long testCaseId;
        private String input;
        private String expectedOutput;
        private Integer testCaseOrder;
        private Boolean isHidden;
    }

    public static QuestionResponse from(AssessmentQuestion question) {
        if (question == null) {
            return null;
        }
        return QuestionResponse.builder()
                .questionId(question.getQuestionId())
                .title(question.getTitle())
                .description(question.getDescription())
                .difficulty(question.getDifficulty() == null ? null : question.getDifficulty().name())
                .inputFormat(question.getInputFormat())
                .outputFormat(question.getOutputFormat())
                .constraints(question.getConstraints())
                .sampleInput(question.getSampleInput())
                .sampleOutput(question.getSampleOutput())
                .starterCode(question.getStarterCode())
                .optionsJson(question.getOptionsJson())
                .correctAnswer(question.getCorrectAnswer())
                .questionType(question.getQuestionType() == null ? null : question.getQuestionType().name())
                .marks(question.getMarks())
                .multipleAnswer(question.getMultipleAnswer())
                .verificationScript(question.getVerificationScript())
                .sectionName(question.getSectionName())
                .section(question.getSection() == null
                        ? null
                        : SectionRef.builder()
                                .sectionId(question.getSection().getSectionId())
                                .title(question.getSection().getTitle())
                                .displayOrder(question.getSection().getDisplayOrder())
                                .build())
                .testCases(question.getTestCases() == null
                        ? List.of()
                        : question.getTestCases().stream()
                                .sorted(Comparator.comparing(
                                        (AssessmentTestCase t) -> t.getTestCaseOrder(),
                                        Comparator.nullsLast(Comparator.naturalOrder())))
                                .map(QuestionResponse::fromTestCase)
                                .toList())
                .build();
    }

    private static TestCaseResponse fromTestCase(AssessmentTestCase testCase) {
        return TestCaseResponse.builder()
                .testCaseId(testCase.getTestCaseId())
                .input(testCase.getInput())
                .expectedOutput(testCase.getExpectedOutput())
                .testCaseOrder(testCase.getTestCaseOrder())
                .isHidden(testCase.getIsHidden())
                .build();
    }

    public static List<QuestionResponse> from(List<AssessmentQuestion> questions) {
        return questions == null ? List.of() : questions.stream().map(QuestionResponse::from).toList();
    }
}
