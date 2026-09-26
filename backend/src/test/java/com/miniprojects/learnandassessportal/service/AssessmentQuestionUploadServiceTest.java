package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.AssessmentType;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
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
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

import java.nio.charset.StandardCharsets;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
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
            "Section,Question,Code,Option 1,Option 2,Option 3,Option 4,Option 5,Answer";

    private static final String MINIMAL_MCQ_HEADER =
            "Section,Question,Option 1,Option 2,Option 3,Option 4,Answer";

    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentTestCaseRepository testCaseRepository;
    @Mock private AssessmentSectionRepository sectionRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;

    @InjectMocks private AssessmentQuestionUploadService uploadService;

    // ─── Helpers ──────────────────────────────────────────────────

    private Assessment mcqAssessment(Long id) {
        Assessment assessment = Assessment.builder()
                .assessmentId(id)
                .title("MCQ Assessment")
                .category(AssessmentCategory.builder().name("MCQ").build())
                .build();
        // Mock section repository to return a default section
        when(sectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(id))
                .thenReturn(List.of(AssessmentSection.builder()
                        .sectionId(1L)
                        .title("Default")
                        .assessment(assessment)
                        .build()));
        return assessment;
    }

        private Assessment sectionConfiguredAssessment(Long id, AssessmentSection... sections) {
                Assessment assessment = Assessment.builder()
                                .assessmentId(id)
                                .title("Sectioned Assessment")
                                // Deliberately unrelated to the section format.
                                .category(AssessmentCategory.builder().name("Coding").build())
                                .build();
                for (AssessmentSection section : sections) {
                        section.setAssessment(assessment);
                }
                when(sectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(id))
                        .thenReturn(java.util.Arrays.asList(sections));
                return assessment;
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
                "Default", "Which command prints the current working directory?", "",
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
        void acceptsMcqWithoutOptionalCodeQuestionTypeOrOptionFive() throws Exception {
                String csv = MINIMAL_MCQ_HEADER + "\n" + row(
                                "Default", "Which command prints the working directory?",
                                "pwd", "cd", "ls", "mkdir", "Option 1");

                Map<String, Object> result = upload(csv, mcqAssessment(1L));

                assertEquals(1, result.get("successCount"));
                assertEquals(0, result.get("errorCount"));
                AssessmentQuestion saved = savedQuestions().get(0);
                assertEquals(AssessmentQuestion.QuestionType.SINGLE_ANSWER, saved.getQuestionType());
                assertNull(saved.getStarterCode());
        }

    @Test
    void configuredSingleSectionOverridesUnrelatedAssessmentFormat() throws Exception {
        AssessmentSection mcqSection = AssessmentSection.builder()
                .sectionId(11L)
                .title("MCQ Section")
                .displayOrder(1)
                .category(AssessmentCategory.builder().name("MCQ").build())
                .type(AssessmentType.builder().name("DBMS").build())
                .build();
        Assessment assessment = sectionConfiguredAssessment(11L, mcqSection);

        Map<String, Object> result = upload(HEADER + "\n" + row(
                "MCQ Section", "Which command prints the working directory?", "",
                "pwd", "cd", "ls", "mkdir", "", "Option 1"), assessment);

        assertEquals(1, result.get("successCount"));
        AssessmentQuestion saved = savedQuestions().get(0);
        assertEquals(mcqSection, saved.getSection());
        assertEquals("MCQ Section", saved.getSectionName());
        assertEquals(AssessmentQuestion.QuestionType.SINGLE_ANSWER, saved.getQuestionType());
    }

    @Test
    void multiSectionRowsStayAttachedToTheirOwnSections() throws Exception {
        AssessmentSection first = AssessmentSection.builder()
                .sectionId(21L).title("Database MCQ").displayOrder(1)
                .category(AssessmentCategory.builder().name("MCQ").build())
                .type(AssessmentType.builder().name("DBMS").build()).build();
        AssessmentSection second = AssessmentSection.builder()
                .sectionId(22L).title("Java MCQ").displayOrder(2)
                .category(AssessmentCategory.builder().name("MCQ").build())
                .type(AssessmentType.builder().name("Java").build()).build();
        Assessment assessment = sectionConfiguredAssessment(22L, first, second);

        String csv = HEADER + "\n"
                + row("Database MCQ", "What is a primary key?", "", "A", "B", "C", "D", "", "A") + "\n"
                + row("Java MCQ", "What does JVM mean?", "", "A", "B", "C", "D", "", "B");
        Map<String, Object> result = upload(csv, assessment);

        assertEquals(2, result.get("successCount"));
        List<AssessmentQuestion> saved = savedQuestions();
        assertEquals(first, saved.get(0).getSection());
        assertEquals(second, saved.get(1).getSection());
        assertEquals("Database MCQ", saved.get(0).getSectionName());
        assertEquals("Java MCQ", saved.get(1).getSectionName());
    }

    @Test
    void mixedThreeSectionUploadUsesEachSectionsConfiguredFormat() throws Exception {
        AssessmentSection coding = AssessmentSection.builder()
                .sectionId(31L).title("Java Coding").displayOrder(1)
                .category(AssessmentCategory.builder().name("Coding").build())
                .type(AssessmentType.builder().name("Java").build()).build();
        AssessmentSection mcq = AssessmentSection.builder()
                .sectionId(32L).title("DBMS MCQ").displayOrder(2)
                .category(AssessmentCategory.builder().name("MCQ").build())
                .type(AssessmentType.builder().name("DBMS").build()).build();
        AssessmentSection linux = AssessmentSection.builder()
                .sectionId(33L).title("Linux Commands").displayOrder(3)
                .category(AssessmentCategory.builder().name("Linux").build())
                .type(AssessmentType.builder().name("Linux Commands").build()).build();
        Assessment assessment = sectionConfiguredAssessment(33L, coding, mcq, linux);

        StringWriter output = new StringWriter();
        String[] headers = {
                "Section", "Question Title", "Difficulty Level", "Problem Description", "Input Format",
                "Output Format", "Constraints", "Sample Input", "Sample Output", "Test Case 1 Input",
                "Test Case 1 Output", "Test Case 2 Input", "Test Case 2 Output", "Hidden Test Case 1 Input",
                "Hidden Test Case 1 Output", "Hidden Test Case 2 Input", "Hidden Test Case 2 Output",
                "Hidden Test Case 3 Input", "Hidden Test Case 3 Output", "Hidden Test Case 4 Input",
                "Hidden Test Case 4 Output", "Question", "Code", "Question Type", "Option 1", "Option 2",
                "Option 3", "Option 4", "Option 5", "Answer", "Title", "Description", "Marks"
        };
        try (CSVPrinter printer = new CSVPrinter(output, CSVFormat.DEFAULT.builder().setHeader(headers).build())) {
            String[] codingRow = new String[headers.length];
            codingRow[0] = "Java Coding"; codingRow[1] = "Sum"; codingRow[2] = "EASY";
            codingRow[3] = "Return the sum";
            printer.printRecord((Object[]) codingRow);

            String[] mcqRow = new String[headers.length];
            mcqRow[0] = "DBMS MCQ"; mcqRow[21] = "What is SQL?"; mcqRow[23] = "SINGLE_ANSWER";
            mcqRow[24] = "A"; mcqRow[25] = "B"; mcqRow[26] = "C"; mcqRow[27] = "D"; mcqRow[29] = "A";
            printer.printRecord((Object[]) mcqRow);

            String[] linuxRow = new String[headers.length];
            linuxRow[0] = "Linux Commands"; linuxRow[30] = "List files";
            linuxRow[31] = "Use the list command"; linuxRow[32] = "5";
            printer.printRecord((Object[]) linuxRow);
        }

        Map<String, Object> result = upload(output.toString(), assessment);

        assertEquals(3, result.get("successCount"));
        List<AssessmentQuestion> saved = savedQuestions();
        assertEquals(coding, saved.get(0).getSection());
        assertEquals(mcq, saved.get(1).getSection());
        assertEquals(linux, saved.get(2).getSection());
        assertEquals(AssessmentQuestion.QuestionType.SINGLE_ANSWER, saved.get(1).getQuestionType());
        assertEquals("List files", saved.get(2).getTitle());
    }

    @Test
    void acceptsOptionNumberNumericAndLetterAnswers() throws Exception {
        String csv = HEADER + "\n"
                + row("Default", "What is the capital of France?", "", "Paris", "London", "Berlin", "Madrid", "", "Option 3") + "\n"
                + row("Default", "Which planet is closest to the sun?", "", "Mars", "Mercury", "Venus", "Earth", "", "2") + "\n"
                + row("Default", "What is 2+2?", "", "1", "2", "4", "8", "", "C");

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
                "Default", "Which is a prime number?", "", "2", "4", "6", "8", "10", "Option 1");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(1, result.get("successCount"));
        assertEquals(List.of("2", "4", "6", "8", "10"), parseOptions(savedQuestions().get(0)));
    }

    @Test
    void importsCodeSnippet() throws Exception {
        String csv = HEADER + "\n" + row(
                "Default", "What does this print?", "System.out.println(1 + 2);",
                "3", "12", "Error", "None", "", "Option 1");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(1, result.get("successCount"));
        assertEquals("System.out.println(1 + 2);", savedQuestions().get(0).getStarterCode());
    }

    // ─── Special characters / commas / multiline code ─────────────

    @Test
    void preservesMultilineCodeAndCommasInsideQuotedFields() throws Exception {
        String csv = HEADER + "\n"
                + "\"Default\",\"What is the output of this code?\",\"int x = 10;\n"
                + "System.out.println(x++ + ++x);\",21,22,23,24,,\"22\"\n"
                + "\"Default\",\"Which of these contains a comma?\",\"\",\"hello, world\",\"foo, bar\",baz,qux,,Option 1";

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
                "Default", "What is 2+2?", "", "3", "4", "5", "6", "", "Option 2");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(1, result.get("successCount"));
        assertEquals(0, result.get("errorCount"));
    }

    // ─── Empty optional fields / required fields ──────────────────

    @Test
    void rejectsRowWhenARequiredOptionIsEmpty() throws Exception {
        String csv = HEADER + "\n" + row(
                "Default", "Which is a prime number?", "", "2", "4", "", "8", "", "2");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(0, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        assertTrue(result.get("errors").toString().contains("Option 3 is empty"));
    }

    @Test
    void rejectsRowWhenQuestionIsEmpty() throws Exception {
        String csv = HEADER + "\n" + row(
                "Default", "", "", "2", "4", "6", "8", "", "2");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(0, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        assertTrue(result.get("errors").toString().contains("Question is empty"));
    }

    // ─── Invalid answers ──────────────────────────────────────────

    @Test
    void rejectsInvalidAnswerWithClearMessage() throws Exception {
        String csv = HEADER + "\n" + row(
                "Default", "What is 2+2?", "", "3", "4", "5", "6", "", "seven");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(0, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        assertTrue(result.get("errors").toString().contains("Invalid answer 'seven'"));
    }

    @Test
    void rejectsAnswerReferencingEmptyOptionFive() throws Exception {
        String csv = HEADER + "\n" + row(
                "Default", "What is 2+2?", "", "3", "4", "5", "6", "", "Option 5");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(0, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        assertTrue(result.get("errors").toString().contains("references Option 5, but only 4 option(s)"));
    }

    // ─── Duplicate questions ──────────────────────────────────────

    @Test
    void importsRepeatedQuestionStemsWithDifferentOptions() throws Exception {
        // Real instructor sheets reuse a generic stem ("What will be the output?")
        // for genuinely different questions. Each row is a distinct question and
        // must import — only collisions with the existing bank are rejected.
        String csv = HEADER + "\n"
                + row("Default", "What will be the output?", "print(1+1)", "2", "3", "4", "5", "", "Option 1") + "\n"
                + row("Default", "What will be the output?", "print(2+2)", "4", "5", "6", "7", "", "Option 2") + "\n"
                + row("Default", "What will be the output?", "print(3+3)", "6", "7", "8", "9", "", "Option 3");

        Map<String, Object> result = upload(csv, mcqAssessment(1L));

        assertEquals(3, result.get("totalRows"));
        assertEquals(3, result.get("successCount"));
        assertEquals(0, result.get("errorCount"));
        List<AssessmentQuestion> saved = savedQuestions();
        assertEquals(3, saved.size());
        // Each row kept its OWN resolved answer text (Option 1/2/3 of its own
        // options), i.e. the three rows were not collapsed together.
        assertEquals(List.of("2", "5", "8"),
                saved.stream().map(AssessmentQuestion::getCorrectAnswer).toList());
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
                "Default", "What is 2+2?", "", "3", "4", "5", "6", "", "Option 2");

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
                + row("Default", "Good question 1?", "", "a", "b", "c", "d", "", "Option 1") + "\n"
                + row("Default", "", "", "a", "b", "c", "d", "", "Option 1");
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
                + row("Default", "Good question 1?", "", "a", "b", "c", "d", "", "Option 1") + "\n"
                + row("Default", "", "", "a", "b", "c", "d", "", "Option 1") + "\n"
                + row("Default", "Good question 2?", "", "a", "b", "c", "d", "", "Option 2");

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
