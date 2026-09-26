package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.SectionResponse;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests for the SECTION-SCOPED bulk question upload contract:
 *
 * <ul>
 *   <li>the section travels on the request, never in the sheet;</li>
 *   <li>the question format is derived from the SECTION's own category/type, never from
 *       the assessment-level value or a client-supplied mode;</li>
 *   <li>every imported row is FK-linked to the target section;</li>
 *   <li>a wrong-format sheet fails ONCE with an actionable, file-level error.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentQuestionSectionUploadServiceTest {

    private static final String INSTRUCTOR = "instructor@example.com";
    private static final Long ASSESSMENT_ID = 500L;

    /** Section templates must not carry a Section column — the request carries it. */
    private static final String MCQ_SHEET =
            "Question,Code,Question Type,Option 1,Option 2,Option 3,Option 4,Option 5,Answer";

    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentTestCaseRepository testCaseRepository;
    @Mock private AssessmentSectionRepository sectionRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;

    @InjectMocks private AssessmentQuestionUploadService uploadService;

    private Assessment assessment;

    @BeforeEach
    void setUp() {
        assessment = Assessment.builder()
                .assessmentId(ASSESSMENT_ID)
                .title("Sectioned Assessment")
                .category(AssessmentCategory.builder().name("Coding").build())
                .build();
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(java.util.Optional.of(assessment));
        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(ASSESSMENT_ID))
                .thenReturn(List.of());
    }

    // ─── Fixtures ─────────────────────────────────────────────────

    private AssessmentSection section(Long id, String title, String categoryName, String typeName) {
        AssessmentSection section = AssessmentSection.builder()
                .sectionId(id)
                .title(title)
                .displayOrder(1)
                .assessment(assessment)
                .build();
        if (categoryName != null) {
            section.setCategory(AssessmentCategory.builder().name(categoryName).build());
        }
        if (typeName != null) {
            section.setType(AssessmentType.builder().name(typeName).build());
        }
        when(sectionRepository.findById(id)).thenReturn(java.util.Optional.of(section));
        return section;
    }

    private AssessmentSection mcqSection() {
        return section(11L, "MCQ Section", "MCQ", "DBMS");
    }

    private AssessmentSection linuxSection() {
        return section(12L, "Linux Tasks", "Linux", "Command Line");
    }

    private AssessmentSection codingSection() {
        return section(13L, "Coding Section", "Coding", "Java");
    }

    private MockMultipartFile csv(String content) {
        return new MockMultipartFile(
                "file", "questions.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }

    private List<AssessmentQuestion> savedQuestions() {
        ArgumentCaptor<AssessmentQuestion> captor = ArgumentCaptor.forClass(AssessmentQuestion.class);
        verify(questionRepository, org.mockito.Mockito.atMost(50)).save(captor.capture());
        return captor.getAllValues();
    }

    /** A complete, valid coding sheet matching the 20 required coding columns. */
    private static String codingSheet() {
        String header = "Question Title,Difficulty Level,Problem Description,Input Format,Output Format,"
                + "Constraints,Sample Input,Sample Output,Test Case 1 Input,Test Case 1 Output,"
                + "Test Case 2 Input,Test Case 2 Output,Hidden Test Case 1 Input,Hidden Test Case 1 Output,"
                + "Hidden Test Case 2 Input,Hidden Test Case 2 Output,Hidden Test Case 3 Input,"
                + "Hidden Test Case 3 Output,Hidden Test Case 4 Input,Hidden Test Case 4 Output";
        String row = "Two Sum,EASY,Find two sum indices,n then array then target,Two indices,"
                + "n>=2,4 2 7 11 15 9,0 1,3 1 2 3 5,1 2,5 3 2 4 1 5,1 2,"
                + "4 1 5 3 7 8,1 3,6 0 1 2 3 4 5,4 5,3 -1 0 1,0 2,2 1000000 999999,0 1";
        return header + "\n" + row;
    }

    // ─── Format derivation ────────────────────────────────────────

    @Test
    void sectionFormatOverridesUnrelatedAssessmentCategory() {
        mcqSection();
        linuxSection();
        codingSection();
        assertEquals("mcq", uploadService.getSectionQuestionFormat(ASSESSMENT_ID, 11L, INSTRUCTOR));
        assertEquals("linux", uploadService.getSectionQuestionFormat(ASSESSMENT_ID, 12L, INSTRUCTOR));
        assertEquals("coding", uploadService.getSectionQuestionFormat(ASSESSMENT_ID, 13L, INSTRUCTOR));
    }

    @Test
    void sectionWithoutCategoryOrTypeFallsBackToAssessmentFormat() {
        // The assessment is "Coding"; an unconfigured section inherits it rather than
        // guessing a format of its own.
        section(14L, "Unconfigured", null, null);
        assertEquals("coding", uploadService.getSectionQuestionFormat(ASSESSMENT_ID, 14L, INSTRUCTOR));

        // …and when the ASSESSMENT is an MCQ assessment, the same section inherits that.
        assessment.setCategory(AssessmentCategory.builder().name("MCQ").build());
        assertEquals("mcq", uploadService.getSectionQuestionFormat(ASSESSMENT_ID, 14L, INSTRUCTOR));
    }

    @Test
    void sectionResponseExposesTheSameDerivedFormatAndCount() {
        AssessmentSection mcq = mcqSection();
        assertEquals("mcq", SectionResponse.questionFormatFor(mcq));
        assertEquals(13L, SectionResponse.from(codingSection(), 13L).getQuestionCount());
        // Both the DTO and the upload service must report mcq for the same section.
        assertEquals(uploadService.getSectionQuestionFormat(ASSESSMENT_ID, 11L, INSTRUCTOR),
                SectionResponse.questionFormatFor(mcq));
    }

    // ─── Ownership ────────────────────────────────────────────────

    @Test
    void rejectsSectionBelongingToAnotherAssessment() {
        // Section exists, but belongs to a different assessment.
        Assessment other = Assessment.builder().assessmentId(999L).title("Other").build();
        AssessmentSection foreign = AssessmentSection.builder()
                .sectionId(11L).title("MCQ Section").assessment(other)
                .category(AssessmentCategory.builder().name("MCQ").build())
                .build();
        when(sectionRepository.findById(11L)).thenReturn(java.util.Optional.of(foreign));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> uploadService.getSectionQuestionFormat(ASSESSMENT_ID, 11L, INSTRUCTOR));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        assertTrue(ex.getReason().contains("does not belong to assessment"));
    }

    @Test
    void rejectsUnknownSection() {
        when(sectionRepository.findById(77L)).thenReturn(java.util.Optional.empty());
        assertThrows(ResponseStatusException.class,
                () -> uploadService.getSectionQuestionFormat(ASSESSMENT_ID, 77L, INSTRUCTOR));
    }

    // ─── Templates ────────────────────────────────────────────────

    @Test
    void sectionTemplateMatchesTheSectionsOwnFormatAndOmitsSectionColumn() {
        mcqSection();
        linuxSection();
        String mcq = uploadService.getSectionTemplate(ASSESSMENT_ID, 11L, INSTRUCTOR);
        String firstLine = mcq.lines().findFirst().orElse("");
        assertTrue(firstLine.contains("Option 1"), firstLine);
        assertTrue(firstLine.contains("Answer"), firstLine);
        assertFalse(firstLine.toLowerCase().contains("section"),
                "section template must not ask for a Section column: " + firstLine);

        String linux = uploadService.getSectionTemplate(ASSESSMENT_ID, 12L, INSTRUCTOR);
        String linuxHeader = linux.lines().findFirst().orElse("");
        assertTrue(linuxHeader.toLowerCase().contains("title"), linuxHeader);
        assertTrue(linuxHeader.toLowerCase().contains("marks"), linuxHeader);
        assertFalse(linuxHeader.toLowerCase().contains("section"), linuxHeader);
    }

    @Test
    void sectionTemplateFileNameIsSluggedAndFormatTagged() {
        mcqSection();
        linuxSection();
        assertEquals("mcq_section_mcq_questions_template.csv",
                uploadService.getSectionTemplateFileName(ASSESSMENT_ID, 11L, INSTRUCTOR));
        assertEquals("linux_tasks_linux_questions_template.csv",
                uploadService.getSectionTemplateFileName(ASSESSMENT_ID, 12L, INSTRUCTOR));
    }

    // ─── Import ───────────────────────────────────────────────────

    @Test
    void importsMcqSheetBindingEveryRowToTheTargetSection() throws Exception {
        AssessmentSection mcq = mcqSection();
        String csv = MCQ_SHEET + "\n"
                + "What is a primary key?,,SINGLE_ANSWER,A,B,C,D,,A\n"
                + "What does JVM stand for?,,SINGLE_ANSWER,Java Virtual Machine,JRE,JIT,JDBC,,Option 1";

        Map<String, Object> result =
                uploadService.uploadSectionQuestions(ASSESSMENT_ID, 11L, csv(csv), INSTRUCTOR);

        assertEquals(2, result.get("successCount"));
        assertEquals(0, result.get("errorCount"));
        assertEquals(11L, result.get("sectionId"));
        assertEquals("MCQ Section", result.get("sectionTitle"));

        List<AssessmentQuestion> saved = savedQuestions();
        assertEquals(2, saved.size());
        for (AssessmentQuestion q : saved) {
            assertEquals(mcq, q.getSection(), "question must be FK-linked to the target section");
            assertEquals("MCQ Section", q.getSectionName(), "legacy name must mirror the section title");
        }
        assertEquals("A", saved.get(0).getCorrectAnswer());
        assertEquals(AssessmentQuestion.QuestionType.SINGLE_ANSWER, saved.get(0).getQuestionType());
    }

    @Test
    void importsLinuxSheetBindingRowsToTheSection() throws Exception {
        AssessmentSection linux = linuxSection();
        String csv = "Title (Required),Description,Difficulty (Easy/medium/Hard),Marks (Number)\n"
                + "Find large log files,List the five largest files under /var log,MEDIUM,5";

        Map<String, Object> result =
                uploadService.uploadSectionQuestions(ASSESSMENT_ID, 12L, csv(csv), INSTRUCTOR);

        assertEquals(1, result.get("successCount"));
        AssessmentQuestion saved = savedQuestions().get(0);
        assertEquals(linux, saved.getSection());
        assertEquals("Linux Tasks", saved.getSectionName());
        assertEquals("Find large log files", saved.getTitle());
    }

    @Test
    void importsCodingSheetWithTestCasesBoundToTheSection() throws Exception {
        AssessmentSection coding = codingSection();
        Map<String, Object> result =
                uploadService.uploadSectionQuestions(ASSESSMENT_ID, 13L, csv(codingSheet()), INSTRUCTOR);

        assertEquals(1, result.get("successCount"));
        AssessmentQuestion saved = savedQuestions().get(0);
        assertEquals(coding, saved.getSection());
        assertEquals("Coding Section", saved.getSectionName());
        assertEquals("Two Sum", saved.getTitle());
        ArgumentCaptor<com.miniprojects.learnandassessportal.model.AssessmentTestCase> cases =
                ArgumentCaptor.forClass(com.miniprojects.learnandassessportal.model.AssessmentTestCase.class);
        verify(testCaseRepository, org.mockito.Mockito.atLeast(1)).save(cases.capture());
        // 2 visible + 4 hidden cases in the sheet, each saved with a real input/output pair.
        List<com.miniprojects.learnandassessportal.model.AssessmentTestCase> savedCases = cases.getAllValues();
        assertEquals(6, savedCases.size());
        for (com.miniprojects.learnandassessportal.model.AssessmentTestCase tc : savedCases) {
            assertSame(saved, tc.getQuestion(),
                    "every test case must hang off the imported question");
            assertNotNull(tc.getInput(), "test case input must be captured");
            assertNotNull(tc.getExpectedOutput(), "test case output must be captured");
        }
        assertEquals(4L, savedCases.stream()
                .filter(tc -> Boolean.TRUE.equals(tc.getIsHidden()))
                .count(), "the 4 hidden cases must be flagged hidden, not shown as samples");
    }

    @Test
    void rejectsRowWithMoreValuesThanHeadersInsteadOfShiftingThem() throws Exception {
        codingSection();
        // Reproduces the real reference sheet: an UNQUOTED comma inside
        // Constraints ("-1000 <= A, B <= 1000") makes the row one value longer
        // than the header. Left-aligning would silently shift every later value,
        // corrupting the sample pair and ALL test cases and dropping the last one.
        String header = "Question Title,Difficulty Level,Problem Description,Input Format,Output Format,"
                + "Constraints,Sample Input,Sample Output,Test Case 1 Input,Test Case 1 Output,"
                + "Test Case 2 Input,Test Case 2 Output,Hidden Test Case 1 Input,Hidden Test Case 1 Output,"
                + "Hidden Test Case 2 Input,Hidden Test Case 2 Output,Hidden Test Case 3 Input,"
                + "Hidden Test Case 3 Output,Hidden Test Case 4 Input,Hidden Test Case 4 Output";
        String ragged = "Sum of Two Numbers,Easy,Add two integers,Two integers A and B,Print the sum,"
                + "-1000 <= A, B <= 1000,5 7,12,2 3,5,10 20,30,100 200,300,-5 10,5,0 0,0,50 60,110";

        Map<String, Object> result =
                uploadService.uploadSectionQuestions(ASSESSMENT_ID, 13L, csv(header + "\n" + ragged), INSTRUCTOR);

        assertEquals(0, result.get("successCount"), "an over-long row must not import");
        assertEquals(1, result.get("errorCount"));
        String errors = result.get("errors").toString();
        assertTrue(errors.contains("21 values"), "error must state the observed vs expected width: " + errors);
        assertTrue(errors.contains("unquoted comma"), "error must name the likely cause: " + errors);
        // Nothing may be persisted — a silent mis-map is the failure mode we are preventing.
        assertEquals(0, savedQuestions().size());
    }

    @Test
    void importsRowThatIsShorterThanTheHeaderByOmittingTrailingTestCases() throws Exception {
        codingSection();
        // Rows 4..10 of the reference sheet legitimately stop early because they
        // declare fewer test cases. Missing TRAILING cells are unambiguous padding
        // and must still import, with only the declared cases created.
        String header = "Question Title,Difficulty Level,Problem Description,Input Format,Output Format,"
                + "Constraints,Sample Input,Sample Output,Test Case 1 Input,Test Case 1 Output,"
                + "Test Case 2 Input,Test Case 2 Output,Hidden Test Case 1 Input,Hidden Test Case 1 Output,"
                + "Hidden Test Case 2 Input,Hidden Test Case 2 Output,Hidden Test Case 3 Input,"
                + "Hidden Test Case 3 Output,Hidden Test Case 4 Input,Hidden Test Case 4 Output";
        String shortRow = "Reverse a Number,Easy,Reverse digits,One integer,Print reversed,"
                + "N>=0,1234,4321,1234,4321,5678,8765,999,999";

        Map<String, Object> result =
                uploadService.uploadSectionQuestions(ASSESSMENT_ID, 13L, csv(header + "\n" + shortRow), INSTRUCTOR);

        assertEquals(1, result.get("successCount"));
        assertEquals(0, result.get("errorCount"));
        assertEquals("4321", savedQuestions().get(0).getSampleOutput());
        ArgumentCaptor<com.miniprojects.learnandassessportal.model.AssessmentTestCase> cases =
                ArgumentCaptor.forClass(com.miniprojects.learnandassessportal.model.AssessmentTestCase.class);
        verify(testCaseRepository, org.mockito.Mockito.atLeast(1)).save(cases.capture());
        // 2 visible + 1 declared hidden = 3 cases; the absent trailing pairs stay empty.
        assertEquals(3, cases.getAllValues().size());
    }

    @Test
    void invalidRowsAreReportedButValidRowsStillImport() throws Exception {
        mcqSection();
        String csv = MCQ_SHEET + "\n"
                + "Valid question,,SINGLE_ANSWER,A,B,C,D,,A\n"
                + "Broken question,,SINGLE_ANSWER,A,,C,D,,A";

        Map<String, Object> result =
                uploadService.uploadSectionQuestions(ASSESSMENT_ID, 11L, csv(csv), INSTRUCTOR);

        assertEquals(1, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        assertTrue(result.get("errors").toString().contains("Option 2 is empty"));
        assertEquals(1, savedQuestions().size());
    }

    @Test
    void rejectsDuplicateQuestionAlreadyInTheBank() throws Exception {
        mcqSection();
        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(ASSESSMENT_ID))
                .thenReturn(List.of(AssessmentQuestion.builder()
                        .title("What is a primary key?")
                        .assessment(assessment)
                        .build()));

        String csv = MCQ_SHEET + "\nWhat is a primary key?,,SINGLE_ANSWER,A,B,C,D,,A";
        Map<String, Object> result =
                uploadService.uploadSectionQuestions(ASSESSMENT_ID, 11L, csv(csv), INSTRUCTOR);

        assertEquals(0, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        assertTrue(result.get("errors").toString().contains("Duplicate question"));
        verify(questionRepository, never()).save(any());
    }

    // ─── Wrong-format rejection (file-level, once) ─────────────────

    @Test
    void codingSheetIntoMcqSectionFailsOnceWithAnActionableError() {
        mcqSection();
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> uploadService.uploadSectionQuestions(ASSESSMENT_ID, 11L, csv(codingSheet()), INSTRUCTOR));
        assertTrue(ex.getMessage().contains("MCQ Section"), ex.getMessage());
        assertTrue(ex.getMessage().contains("missing required columns"), ex.getMessage());
        assertTrue(ex.getMessage().contains("Download this section's template"), ex.getMessage());
        verify(questionRepository, never()).save(any());
    }

    @Test
    void mcqSheetIntoLinuxSectionIsRejected() {
        linuxSection();
        String csv = MCQ_SHEET + "\nWhat is 2+2?,,SINGLE_ANSWER,3,4,5,6,,B";
        assertThrows(IllegalArgumentException.class,
                () -> uploadService.uploadSectionQuestions(ASSESSMENT_ID, 12L, csv(csv), INSTRUCTOR));
    }

    // ─── Legacy "Section" column ──────────────────────────────────

    @Test
    void legacySectionColumnIsAcceptedWhenItNamesTheTargetSection() throws Exception {
        AssessmentSection mcq = mcqSection();
        String csv = "Section," + MCQ_SHEET + "\n"
                + "MCQ Section,What is a primary key?,,SINGLE_ANSWER,A,B,C,D,,A";

        Map<String, Object> result =
                uploadService.uploadSectionQuestions(ASSESSMENT_ID, 11L, csv(csv), INSTRUCTOR);

        assertEquals(1, result.get("successCount"));
        AssessmentQuestion saved = savedQuestions().get(0);
        assertEquals(mcq, saved.getSection());
        assertEquals("MCQ Section", saved.getSectionName());
    }

    @Test
    void legacySectionColumnNamingAnotherSectionIsRejected() {
        section(21L, "Database MCQ", "MCQ", "DBMS");
        mcqSection();
        String csv = "Section," + MCQ_SHEET + "\n"
                + "Database MCQ,What is a primary key?,,SINGLE_ANSWER,A,B,C,D,,A";

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> uploadService.uploadSectionQuestions(ASSESSMENT_ID, 11L, csv(csv), INSTRUCTOR));
        assertTrue(ex.getMessage().contains("declares Section 'Database MCQ'"), ex.getMessage());
        assertTrue(ex.getMessage().contains("remove the Section column"), ex.getMessage());
        verify(questionRepository, never()).save(any());
    }

    // ─── Preview must not persist ─────────────────────────────────

    @Test
    void previewValidatesEveryRowWithoutPersistingAnything() throws Exception {
        mcqSection();
        String csv = MCQ_SHEET + "\n"
                + "Good question,,SINGLE_ANSWER,A,B,C,D,,A\n"
                + "Bad question,,SINGLE_ANSWER,A,,C,D,,A";

        Map<String, Object> result = uploadService.previewSectionUpload(ASSESSMENT_ID, 11L, csv(csv), INSTRUCTOR);

        assertEquals(1, result.get("successCount"));
        assertEquals(1, result.get("errorCount"));
        assertEquals(11L, result.get("sectionId"));
        assertEquals("MCQ Section", result.get("sectionTitle"));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("rows");
        assertEquals(2, rows.size());
        assertEquals("OK", rows.get(0).get("status"));
        assertEquals("MCQ Section", rows.get(0).get("section"));
        assertEquals("ERROR", rows.get(1).get("status"));
        assertTrue(String.valueOf(rows.get(1).get("error")).contains("Option 2 is empty"));

        verify(questionRepository, never()).save(any());
        verify(testCaseRepository, never()).save(any());
    }

    @Test
    void previewRejectsAWrongFormatSheetTheSameWayImportDoes() {
        mcqSection();
        assertThrows(IllegalArgumentException.class,
                () -> uploadService.previewSectionUpload(ASSESSMENT_ID, 11L, csv(codingSheet()), INSTRUCTOR));
    }

    // ─── Non-CSV guard ────────────────────────────────────────────

    @Test
    void rejectsNonCsvUpload() {
        mcqSection();
        MockMultipartFile xlsx = new MockMultipartFile(
                "file", "questions.xlsx", "application/vnd.ms-excel", "x".getBytes(StandardCharsets.UTF_8));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> uploadService.uploadSectionQuestions(ASSESSMENT_ID, 11L, xlsx, INSTRUCTOR));
        assertTrue(ex.getMessage().contains("Only CSV files are supported"), ex.getMessage());
    }
}
