package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AssessmentQuestionRequest;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.AssessmentType;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentTestCaseRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * A question must be validated against the format of ITS OWN SECTION, not against one
 * global assessment kind.
 *
 * <p>Bug: {@code addQuestionToAssessment}/{@code updateQuestion} computed the question
 * format with {@code determineAssessmentKind(assessment)} — a single value derived from
 * the assessment's own category/type. In a multi-section assessment (Section 1 Coding,
 * Section 2 MCQ, Section 3 Linux) that meant a legitimate Coding question added to the
 * Coding section was validated as though the whole assessment were MCQ (or vice versa):
 * questions were effectively mapped by the overall assessment category/type instead of
 * by the selected assessment+section pair. The section-scoped CSV upload path already
 * resolved the section correctly, so the two paths disagreed.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentSectionQuestionFormatTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final String OWNER = "owner@example.com";

    @Mock private AssessmentSectionRepository sectionRepository;
    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentTestCaseRepository testCaseRepository;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks private AssessmentService service;
    private Assessment assessment;
    private AssessmentSection codingSection;
    private AssessmentSection mcqSection;

    @BeforeEach
    void setUp() {
        // The ASSESSMENT itself is typed as Coding — this is the value that used to be
        // applied to every question regardless of section.
        assessment = Assessment.builder()
                .assessmentId(ASSESSMENT_ID)
                .title("Full Stack Assessment")
                .category(AssessmentCategory.builder().categoryId(1L).name("Coding").build())
                .build();

        codingSection = AssessmentSection.builder().sectionId(1L).assessment(assessment)
                .title("Coding").displayOrder(1)
                .category(AssessmentCategory.builder().categoryId(1L).name("Coding").build())
                .build();
        mcqSection = AssessmentSection.builder().sectionId(2L).assessment(assessment)
                .title("MCQ").displayOrder(2)
                .category(AssessmentCategory.builder().categoryId(2L).name("MCQs").build())
                .type(AssessmentType.builder().typeId(6L).name("Standard MCQs").build())
                .build();

        when(sectionRepository.findById(1L)).thenReturn(Optional.of(codingSection));
        when(sectionRepository.findById(2L)).thenReturn(Optional.of(mcqSection));
        when(questionRepository.save(any(AssessmentQuestion.class))).thenAnswer(i -> i.getArgument(0));
    }

    private AssessmentQuestionRequest base() {
        AssessmentQuestionRequest r = new AssessmentQuestionRequest();
        r.setTitle("Q");
        r.setDifficulty("EASY");
        r.setDescription("d");
        return r;
    }

    /**
     * The regression: an MCQ question filed under the MCQ section of an assessment whose
     * own category is Coding. Under the old global-kind rule this was rejected
     * ("A Coding assessment requires coding questions"); the MCQ section's own
     * category/type must decide instead.
     */
    @Test
    void mcqQuestionInMcqSectionIsAcceptedEvenThoughAssessmentIsTypedCoding() {
        AssessmentQuestionRequest r = base();
        r.setSectionId(2L);
        r.setOptions(java.util.List.of("A", "B"));
        r.setCorrectAnswer("A");

        service.addQuestionToAssessment(assessment, r);

        ArgumentCaptor<AssessmentQuestion> captor = ArgumentCaptor.forClass(AssessmentQuestion.class);
        org.mockito.Mockito.verify(questionRepository).save(captor.capture());
        assertEquals(2L, captor.getValue().getSection().getSectionId(),
                "the question must be filed under the MCQ section FK");
    }

    /**
     * The mirror image: a coding question (no options, with test cases) filed under the
     * Coding section must be accepted, and must NOT be forced through MCQ rules.
     */
    @Test
    void codingQuestionInCodingSectionIsAccepted() {
        AssessmentQuestionRequest r = base();
        r.setSectionId(1L);

        service.addQuestionToAssessment(assessment, r);

        ArgumentCaptor<AssessmentQuestion> captor = ArgumentCaptor.forClass(AssessmentQuestion.class);
        org.mockito.Mockito.verify(questionRepository).save(captor.capture());
        assertEquals(1L, captor.getValue().getSection().getSectionId());
    }

    /**
     * Format still has to match the section it is filed under: MCQ options inside the
     * CODING section are rejected — but now because the *Coding section* forbids them,
     * not because of the assessment's category.
     */
    @Test
    void mcqOptionsAreStillRejectedInsideTheCodingSection() {
        AssessmentQuestionRequest r = base();
        r.setSectionId(1L);
        r.setOptions(java.util.List.of("A", "B"));
        r.setCorrectAnswer("A");

        assertThrows(ResponseStatusException.class, () -> service.addQuestionToAssessment(assessment, r));
    }

    /**
     * And a question with no options is rejected inside the MCQ section, proving the two
     * sections are validated independently rather than sharing one global verdict.
     */
    @Test
    void optionlessQuestionIsRejectedInsideTheMcqSection() {
        AssessmentQuestionRequest r = base();
        r.setSectionId(2L);

        ResponseStatusException ex =
                assertThrows(ResponseStatusException.class, () -> service.addQuestionToAssessment(assessment, r));
        assertEquals(400, ex.getStatusCode().value());
    }

    /** A section FK from a different assessment is still refused. */
    @Test
    void sectionFromAnotherAssessmentIsRejected() {
        Assessment other = Assessment.builder().assessmentId(999L).title("Other").build();
        AssessmentSection foreign = AssessmentSection.builder().sectionId(5L).assessment(other)
                .title("Foreign").displayOrder(1).build();
        when(sectionRepository.findById(5L)).thenReturn(Optional.of(foreign));

        AssessmentQuestionRequest r = base();
        r.setSectionId(5L);

        ResponseStatusException ex =
                assertThrows(ResponseStatusException.class, () -> service.addQuestionToAssessment(assessment, r));
        assertEquals(400, ex.getStatusCode().value());
    }
}
