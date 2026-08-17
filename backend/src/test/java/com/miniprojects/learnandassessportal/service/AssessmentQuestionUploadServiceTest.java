package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentTestCaseRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the MCQ branch of the assessment question bulk CSV upload.
 * The 8-column format is: Question, Code, Option 1..Option 5, Answer.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentQuestionUploadServiceTest {

    private static final String HEADER =
            "Question,Code,Option 1,Option 2,Option 3,Option 4,Option 5,Answer";

    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentTestCaseRepository testCaseRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;

    @InjectMocks private AssessmentQuestionUploadService uploadService;

    // ─── Helpers ──────────────────────────────────────────────────

    private Assessment mcqAssessment(Long id) {
        return Assessment.builder()
                .assessmentId(id)
                .title("MCQ Assessment")
                .category(AssessmentCategory.builder().name("MCQ").build())
                .build();
    }

    private MockMultipartFile csv(String content) {
        return new MockMultipartFile(
                "file", "questions.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }

    private Map<String, Object> upload(String csvContent, Assessment assessment) throws Exception {
        when(assessmentRepository.findById(assessment.getAssessmentId()))
                .thenReturn(Optional.of(assessment));
        return uploadService.uploadQuestions(
                assessment.getAssessmentId(), csv(csvContent), "instructor@example.com");
    }

    private List<AssessmentQuestion> savedQuestions() {
        ArgumentCaptor<AssessmentQuestion> captor = ArgumentCaptor.forClass(AssessmentQuestion.class);
        // atMost(100): captures every save while still tolerating zero saves
        // (e.g. when every row is rejected as a duplicate).
        verify(questionRepository, atMost(100)).save(captor.capture());
        return captor.getAllValues();
    }

    private static String row(String... cells) {
        return String.join(",", cells);
    }

    // ─── Basic import ─────────────────────────────────────────────

    @Test
    void importsMcqWithExactTextAnswerAndEmptyOptionFive() throws Exception {
        String csv = HEADER + "\n" + row(
                "Which command prints the current working directory?", "",
                "pwd", "cd", "ls", "mkdir", "", "PWD");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(1, result.get("successCount"));
        assertEquals(0, result.get("errorCount"));
        assertEquals(1, result.get("totalRows"));

        AssessmentQuestion saved = savedQuestions().get(0);
        assertEquals("Which command prints the current working directory?", saved.getTitle());
        // Case-insensitive exact-text answer resolves to the option's exact text.
        assertEquals("pwd", saved.getCorrectAnswer());
        assertEquals(List.of("pwd", "cd", "ls", "mkdir"), parseOptions(saved));
        assertNull(saved.getStarterCode());
    }

    @Test
    void acceptsOptionNumberNumericAndLetterAnswers() throws Exception {
        String csv = HEADER + "\n"
                + row("What is the capital of France?", "", "Paris", "London", "Berlin", "Madrid", "", "Option 3") + "\n"
                + row("Which planet is closest to the sun?", "", "Mars", "Mercury", "Venus", "Earth", "", "2") + "\n"
                + row("What is 2+2?", "", "1", "2", "4", "8", "", "C");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(3, result.get("successCount"));
        assertEquals(0, result.get("errorCount"));

        List<AssessmentQuestion> saved = savedQuestions();
        assertEquals("Berlin", saved.get(0).getCorrectAnswer());
        assertEquals("Mercury", saved.get(1).getCorrectAnswer());
        assertEquals("4", saved.get(2).getCorrectAnswer());
    }

    @Test
    void importsFiveOptionsWhenOptionFiveIsFilled() throws Exception {
        String csv = HEADER + "\n" + row(
                "Which is a prime number?", "", "2", "4", "6", "8", "10", "Option 1");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(1, result.get("successCount"));
        assertEquals(List.of("2", "4", "6", "8", "10"), parseOptions(savedQuestions().get(0)));
    }

    @Test
    void importsCodeSnippet() throws Exception {
        String csv = HEADER + "\n" + row(
                "What does this print?", "System.out.println(1 + 2);",
                "3", "12", "Error", "None", "", "Option 1");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(1, result.get("successCount"));
        assertEquals("System.out.println(1 + 2);", savedQuestions().get(0).getStarterCode());
    }

    // ─── Special characters / commas / multiline code ─────────────

    @Test
    void preservesMultilineCodeAndCommasInsideQuotedFields() throws Exception {
        String csv = HEADER + "\n"
                + "\"What is the output of this code?\",\"int x = 10;\n"
                + "System.out.println(x++ + ++x);\",21,22,23,24,,\"22\"\n"
                + "Which of these contains a comma?,,\"hello, world\",\"foo, bar\",baz,qux,,Option 1";

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(2, result.get("successCount"));
        assertEquals(0, result.get("errorCount"));

        List<AssessmentQuestion> saved = savedQuestions();
        assertEquals("int x = 10;\nSystem.out.println(x++ + ++x);", saved.get(0).getStarterCode());
        assertEquals("hello, world", parseOptions(saved.get(1)).get(0));
    }

    @Test
    void acceptsUtf8BomPrefixedHeader() throws Exception {
        String csv = "\uFEFF" + HEADER + "\n" + row(
                "What is 2+2?", "", "3", "4", "5", "6", "", "Option 2");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(1, result.get("successCount"));
        assertEquals(0, result.get("errorCount"));
    }

    // ─── Empty optional fields / required fields ──────────────────

    @Test
    void rejectsRowWhenARequiredOptionIsEmpty() throws Exception {
        String csv = HEADER + "\n" + row(
                "Which is a prime number?", "", "2", "4", "", "8", "", "2");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(0, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        assertTrue(result.get("errors").toString().contains("Option 3 is empty"));
    }

    @Test
    void rejectsRowWhenQuestionIsEmpty() throws Exception {
        String csv = HEADER + "\n" + row(
                "", "", "2", "4", "6", "8", "", "2");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(0, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        assertTrue(result.get("errors").toString().contains("Question is empty"));
    }

    // ─── Invalid answers ──────────────────────────────────────────

    @Test
    void rejectsInvalidAnswerWithClearMessage() throws Exception {
        String csv = HEADER + "\n" + row(
                "What is 2+2?", "", "3", "4", "5", "6", "", "seven");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(0, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        assertTrue(result.get("errors").toString().contains("Invalid answer 'seven'"));
    }

    @Test
    void rejectsAnswerReferencingEmptyOptionFive() throws Exception {
        String csv = HEADER + "\n" + row(
                "What is 2+2?", "", "3", "4", "5", "6", "", "Option 5");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(0, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        assertTrue(result.get("errors").toString().contains("references Option 5, but only 4 option(s)"));
    }

    // ─── Duplicate questions ──────────────────────────────────────

    @Test
    void rejectsDuplicateQuestionWithinFile() throws Exception {
        String csv = HEADER + "\n"
                + row("What is 2+2?", "", "3", "4", "5", "6", "", "Option 2") + "\n"
                + row("What is 2+2?", "", "3", "4", "5", "6", "", "Option 2");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        // The second row is an exact duplicate of the first → reported as a
        // row-level error and never imported twice.
        assertEquals(1, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        assertEquals(1, savedQuestions().size());
        assertTrue(result.get("errors").toString().contains("Duplicate question"));
    }

    @Test
    void rejectsQuestionAlreadyPresentInAssessment() throws Exception {
        Assessment assessment = mcqAssessment(1L);
        AssessmentQuestion existing = AssessmentQuestion.builder()
                .title("What is 2+2?")
                .build();
        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(1L))
                .thenReturn(List.of(existing));

        String csv = HEADER + "\n" + row(
                "What is 2+2?", "", "3", "4", "5", "6", "", "Option 2");

        Map<String, Object> result = upload(csv, assessment);

        // A question already in the bank is a duplicate → row error, not imported.
        assertEquals(0, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        assertEquals(0, savedQuestions().size());
        assertTrue(result.get("errors").toString().contains("Duplicate question"));
    }

    // ─── Preview (validate without importing) ────────────────────

    @Test
    void previewValidatesRowsWithoutPersistingAnything() throws Exception {
        Assessment assessment = mcqAssessment(1L);
        String csv = HEADER + "\n"
                + row("Good question 1?", "", "a", "b", "c", "d", "", "Option 1") + "\n"
                + row("", "", "a", "b", "c", "d", "", "Option 1");
        when(assessmentRepository.findById(assessment.getAssessmentId()))
                .thenReturn(Optional.of(assessment));

        Map<String, Object> result = uploadService.previewUpload(
                assessment.getAssessmentId(), csv(csv), "instructor@example.com");

        // Summary matches the import summary (1 valid, 1 error) ...
        assertEquals(2, result.get("totalRows"));
        assertEquals(1, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        // ... and the per-row preview is exposed (row 3 = the empty-question row).
        List<?> rows = (List<?>) result.get("rows");
        assertEquals(2, rows.size());
        assertEquals("OK", ((Map<?, ?>) rows.get(0)).get("status"));
        assertEquals("ERROR", ((Map<?, ?>) rows.get(1)).get("status"));
        assertEquals(3, ((Map<?, ?>) rows.get(1)).get("row"));
        // Nothing was persisted during the preview.
        verify(questionRepository, never()).save(any(AssessmentQuestion.class));
    }

    // ─── Multi-row partial import ─────────────────────────────────

    @Test
    void importsValidRowsAndReportsBadRowsIndependently() throws Exception {
        String csv = HEADER + "\n"
                + row("Good question 1?", "", "a", "b", "c", "d", "", "Option 1") + "\n"
                + row("", "", "a", "b", "c", "d", "", "Option 1") + "\n"
                + row("Good question 2?", "", "a", "b", "c", "d", "", "Option 2");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(3, result.get("totalRows"));
        assertEquals(2, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        assertEquals(2, savedQuestions().size());
        // Error row = data row 2 → CSV line 3.
        assertEquals(3, ((Map<?, ?>) ((List<?>) result.get("errors")).get(0)).get("row"));
    }

    @SuppressWarnings("unchecked")
    private static List<String> parseOptions(AssessmentQuestion question) {
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            return mapper.readValue(question.getOptionsJson(), List.class);
        } catch (Exception e) {
            throw new AssertionError("Failed to parse optionsJson", e);
        }
    }
}
