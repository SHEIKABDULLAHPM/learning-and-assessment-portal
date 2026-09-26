package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.util.QuestionFormatResolver;
import com.miniprojects.learnandassessportal.model.AssessmentTestCase;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentTestCaseRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Service for bulk-uploading assessment questions from CSV files.
 *
 * The expected CSV format depends on the assessment's category/subtype:
 *
 * Coding (20 columns):
 *   Question Title, Difficulty Level, Problem Description, Input Format, Output Format,
 *   Constraints, Sample Input, Sample Output,
 *   Test Case 1 Input, Test Case 1 Output, Test Case 2 Input, Test Case 2 Output,
 *   Hidden Test Case 1 Input, Hidden Test Case 1 Output, Hidden Test Case 2 Input, Hidden Test Case 2 Output,
 *   Hidden Test Case 3 Input, Hidden Test Case 3 Output, Hidden Test Case 4 Input, Hidden Test Case 4 Output
 *
 * MCQ (8 columns):
 *   Question, Code (optional), Option 1 .. Option 5, Answer
 *
 *   - Question and Answer are required; Code is optional.
 *   - Options 1-4 are required; Option 5 may be left empty when not needed.
 *   - Answer accepts "Option 1"-"Option 5", "1"-"5", "A"-"E", or the exact
 *     option text (case-insensitive).
 *   - Repeated question texts WITHIN the sheet are imported as-is (each CSV row
 *     always produces a question) — sheets legitimately reuse a generic stem such
 *     as "What will be the output?" for questions with different code and options.
 *     Only a title that already exists in the question bank is rejected.
 *
 * Linux (4 columns):
 *   Title (Required), Description, Difficulty (Easy/medium/Hard), Marks (Number)
 */

@Service
@RequiredArgsConstructor
public class AssessmentQuestionUploadService {

    private final AssessmentRepository assessmentRepository;
    private final AssessmentQuestionRepository questionRepository;
    private final AssessmentTestCaseRepository testCaseRepository;
    private final AssessmentSectionRepository sectionRepository;
    private final AuthorizationPolicyService authorizationPolicyService;

    private static final Set<String> VALID_DIFFICULTIES = Set.of("EASY", "MEDIUM", "HARD");

    private static final List<String> REQUIRED_HEADERS = List.of(
            "question title", "difficulty level", "problem description",
            "input format", "output format", "constraints",
            "sample input", "sample output",
            "test case 1 input", "test case 1 output",
            "test case 2 input", "test case 2 output",
            "hidden test case 1 input", "hidden test case 1 output",
            "hidden test case 2 input", "hidden test case 2 output",
            "hidden test case 3 input", "hidden test case 3 output",
            "hidden test case 4 input", "hidden test case 4 output"
    );

    private static final List<String> MCQ_REQUIRED_HEADERS = List.of(
            "question",
            "option 1", "option 2", "option 3", "option 4",
            "answer"
    );

    /** Optional MCQ header — defaults to SINGLE_ANSWER when absent. */
    private static final String MCQ_OPTIONAL_QUESTION_TYPE_HEADER = "question type";
        private static final List<String> MCQ_OPTIONAL_HEADERS = List.of(
            "code", MCQ_OPTIONAL_QUESTION_TYPE_HEADER, "option 5");

    private static final List<String> LINUX_REQUIRED_HEADERS = List.of(
            "title", "description", "difficulty", "marks"
    );

    private static final Pattern OPTIONS_HEADER_PATTERN = Pattern.compile("^options (\\d+)$");

    /** Optional CSV header for section assignment. */
    private static final String SECTION_HEADER = "section";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /* ------------------------------------------------------------------ *
     *  Template generation                                                  *
     *                                                                      *
     *  Headers and sample rows are declared ONCE per mode as parallel       *
     *  lists, so a row can never drift out of alignment with its header     *
     *  (the previous hand-written MCQ template emitted 10 headers with      *
     *  9-cell rows, which silently shifted the question text into the      *
     *  "Section" column).                                                   *
     *                                                                      *
     *  Section-scoped templates omit the "Section" column entirely because  *
     *  the target section is carried by the request, not by the sheet.      *
     * ------------------------------------------------------------------ */

    private static final List<String> CODING_TEMPLATE_HEADERS = List.of(
            "Question Title",
            "Difficulty Level",
            "Problem Description",
            "Input Format",
            "Output Format",
            "Constraints",
            "Sample Input",
            "Sample Output",
            "Test Case 1 Input",
            "Test Case 1 Output",
            "Test Case 2 Input",
            "Test Case 2 Output",
            "Hidden Test Case 1 Input",
            "Hidden Test Case 1 Output",
            "Hidden Test Case 2 Input",
            "Hidden Test Case 2 Output",
            "Hidden Test Case 3 Input",
            "Hidden Test Case 3 Output",
            "Hidden Test Case 4 Input",
            "Hidden Test Case 4 Output"
    );

    private static final List<List<String>> CODING_TEMPLATE_ROWS = List.of(
            List.of(
                    "Two Sum",
                    "EASY",
                    "Given an array of integers nums and an integer target, return indices of the two numbers such that they add up to target.",
                    "First line: n\nSecond line: n space-separated integers\nThird line: target",
                    "Two space-separated indices",
                    "2 <= nums.length <= 10^4\n-10^9 <= nums[i] <= 10^9",
                    "4\n2 7 11 15\n9",
                    "0 1",
                    "3\n1 2 3\n5",
                    "1 2",
                    "5\n3 2 4 1 5\n6",
                    "1 2",
                    "4\n1 5 3 7\n8",
                    "1 3",
                    "6\n0 1 2 3 4 5\n9",
                    "4 5",
                    "3\n-1 0 1\n0",
                    "0 2",
                    "2\n1000000 999999\n1999999",
                    "0 1"
            )
    );

    private static final List<String> MCQ_TEMPLATE_HEADERS = List.of(
            "Question",
            "Code",
            "Question Type",
            "Option 1",
            "Option 2",
            "Option 3",
            "Option 4",
            "Option 5",
            "Answer"
    );

    private static final List<List<String>> MCQ_TEMPLATE_ROWS = List.of(
            List.of("Which command prints the current working directory?", "", "SINGLE_ANSWER",
                    "pwd", "cd", "ls", "mkdir", "cat", "pwd"),
            List.of("Which of these are valid Linux file permissions?", "", "MULTIPLE_ANSWER",
                    "rwx", "r--", "wx-", "r-x", "", "rwx,r--"),
            List.of("The default shell on most Linux systems is ___.", "", "FILL_BLANK",
                    "", "", "", "", "", "bash")
    );

    private static final List<String> LINUX_TEMPLATE_HEADERS = List.of(
            "Title (Required)",
            "Description",
            "Difficulty (Easy/medium/Hard)",
            "Marks (Number)"
    );

    private static final List<List<String>> LINUX_TEMPLATE_ROWS = List.of(
            List.of("Find large log files",
                    "Write a command that lists the five largest files under /var/log.",
                    "MEDIUM",
                    "5")
    );

    /** Template column set (without the optional "Section" column) for a resolved mode. */
    private static List<String> templateHeadersFor(String mode) {
        if ("mcq".equals(mode)) return MCQ_TEMPLATE_HEADERS;
        if ("linux".equals(mode)) return LINUX_TEMPLATE_HEADERS;
        return CODING_TEMPLATE_HEADERS;
    }

    /** Template sample rows (without the optional "Section" cell) for a resolved mode. */
    private static List<List<String>> templateRowsFor(String mode) {
        if ("mcq".equals(mode)) return MCQ_TEMPLATE_ROWS;
        if ("linux".equals(mode)) return LINUX_TEMPLATE_ROWS;
        return CODING_TEMPLATE_ROWS;
    }

    /** Joins a header/cell list into a CSV line, quoting every cell. */
    private String csvLine(List<String> cells) {
        return cells.stream().map(this::csv).collect(Collectors.joining(","));
    }

    /**
     * Legacy assessment-wide template (retained for the non-section-scoped upload
     * endpoints). Includes the optional "Section" column, seeded with "Default" so
     * single-section assessments import without editing, and stripped automatically
     * to the only section by the parser.
     */
    public String getTemplateCsv(String mode) {
        if ("mixed".equalsIgnoreCase(mode)) {
            return getMixedTemplateCsv();
        }
        String resolved = "mcq".equalsIgnoreCase(mode) ? "mcq"
                : "linux".equalsIgnoreCase(mode) ? "linux" : "coding";
        List<String> headers = new ArrayList<>();
        headers.add("Section");
        headers.addAll(templateHeadersFor(resolved));

        StringBuilder sb = new StringBuilder(csvLine(headers)).append("\n");
        for (List<String> row : templateRowsFor(resolved)) {
            List<String> cells = new ArrayList<>();
            cells.add(csv("Default"));
            cells.addAll(row);
            sb.append(csvLine(cells)).append("\n");
        }
        return sb.toString();
    }

    /**
     * Section-scoped template. The format is derived from the section's own
     * category/type and the "Section" column is omitted, because the section is
     * already fixed by the request that downloads this template. This structurally
     * prevents an instructor from filing a Coding sheet into an MCQ section.
     */
    public String getSectionTemplateCsv(String mode) {
        String resolved = "mcq".equals(mode) ? "mcq" : "linux".equals(mode) ? "linux" : "coding";
        StringBuilder sb = new StringBuilder(csvLine(templateHeadersFor(resolved))).append("\n");
        for (List<String> row : templateRowsFor(resolved)) {
            sb.append(csvLine(row)).append("\n");
        }
        return sb.toString();
    }

    /** Suggested download file name for a section-scoped template. */
    public String getSectionTemplateFileName(String sectionTitle, String mode) {
        String slug = sectionTitle == null ? "section"
                : sectionTitle.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        if (slug.isBlank()) slug = "section";
        String kind = "mcq".equals(mode) ? "mcq" : "linux".equals(mode) ? "linux" : "coding";
        return slug + "_" + kind + "_questions_template.csv";
    }

    private String getMixedTemplateCsv() {
        String header = String.join(",", List.of(
                "Section", "Question Title", "Difficulty Level", "Problem Description",
                "Input Format", "Output Format", "Constraints", "Sample Input", "Sample Output",
                "Test Case 1 Input", "Test Case 1 Output", "Test Case 2 Input", "Test Case 2 Output",
                "Hidden Test Case 1 Input", "Hidden Test Case 1 Output", "Hidden Test Case 2 Input",
                "Hidden Test Case 2 Output", "Hidden Test Case 3 Input", "Hidden Test Case 3 Output",
                "Hidden Test Case 4 Input", "Hidden Test Case 4 Output", "Question", "Code",
                "Question Type", "Option 1", "Option 2", "Option 3", "Option 4", "Option 5", "Answer",
                "Title", "Description", "Marks"
        ));
        return header + "\n"
                + "\"Coding Section\",\"Two Sum\",\"EASY\",\"Return indices that add to target.\"\n"
                + "\"MCQ Section\",,,,,,,,,,,,,,,,,,,,,\"Which command prints the working directory?\",,\"SINGLE_ANSWER\",\"pwd\",\"cd\",\"ls\",\"mkdir,,\"Option 1\"\n"
                + "\"Linux Section\",,,,,,,,,,,,,,,,,,,,,,,,,,,,,\"Find large log files\",\"List the five largest files under /var/log.\",\"5\"\n";
    }

    /**
     * Validates the uploaded CSV file (type, size, non-empty).
     */
    public void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty.");
        }
        String originalName = file.getOriginalFilename();
        if (originalName == null) {
            throw new IllegalArgumentException("File name is missing.");
        }
        String ext = originalName.substring(originalName.lastIndexOf('.') + 1).toLowerCase();
        if (!ext.equals("csv")) {
            throw new IllegalArgumentException("Unsupported file type: ." + ext + ". Only CSV files are supported.");
        }
        long maxBytes = 10L * 1024 * 1024; // 10 MB
        if (file.getSize() > maxBytes) {
            throw new IllegalArgumentException("File size exceeds maximum limit of 10 MB.");
        }
    }

    /**
     * Parses CSV and creates questions with test cases for the given assessment.
     * Two-phase: parse + validate first (see {@link #parseUpload}), then persist
     * only the valid rows. A question title that already exists in the bank is
     * reported as a row-level error; repeated stems within the sheet are imported.
     */
    @Transactional
    public Map<String, Object> uploadQuestions(Long assessmentId, MultipartFile file, String instructorEmail) throws Exception {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));

        validateFile(file);

        ParseResult parsed = parseUpload(assessment, file);
        for (ParsedRow row : parsed.rows) {
            if (row.error != null || row.question == null) continue;
            questionRepository.save(row.question);
            if (row.testCases != null) {
                for (AssessmentTestCase tc : row.testCases) {
                    testCaseRepository.save(tc);
                }
            }
        }
        return parsed.summary();
    }

    /**
     * Validates and parses the CSV exactly like {@link #uploadQuestions} but
     * WITHOUT persisting anything, so the instructor can preview every row,
     * inspect row-level errors, and fix the sheet before the real import.
     * Returns the same summary plus a per-row preview list.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> previewUpload(Long assessmentId, MultipartFile file, String instructorEmail) throws Exception {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));

        validateFile(file);

        ParseResult parsed = parseUpload(assessment, file);
        Map<String, Object> result = parsed.summary();
        result.put("rows", parsed.rows.stream().map(r -> r.toPreviewMap()).toList());
        return result;
    }

    /* ------------------------------------------------------------------ *
     *  Section-scoped bulk upload                                            *
     *                                                                      *
     *  The section is carried by the request, never by the sheet. Every     *
     *  imported question is FK-linked to that section and its legacy         *
     *  section_name is overwritten with the section title, so a question    *
     *  can never be filed into a different section by a mistyped cell.       *
     *                                                                      *
     *  The CSV format (coding / mcq / linux) and its required columns are    *
     *  derived from the SECTION's own category + type, never from an         *
     *  assessment-level value or a client-supplied mode.                     *
     * ------------------------------------------------------------------ */

    /** Resolves a section, asserting it belongs to the given assessment. */
    private AssessmentSection requireOwnedSection(Long assessmentId, Long sectionId, String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        AssessmentSection section = sectionRepository.findById(sectionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment section not found"));
        if (section.getAssessment() == null
                || !section.getAssessment().getAssessmentId().equals(assessmentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Section " + sectionId + " does not belong to assessment " + assessmentId);
        }
        return section;
    }

    /** The question format ("coding" / "mcq" / "linux") configured for a section. */
    public String getSectionQuestionFormat(Long assessmentId, Long sectionId, String instructorEmail) {
        AssessmentSection section = requireOwnedSection(assessmentId, sectionId, instructorEmail);
        Assessment assessment = section.getAssessment();
        return determineModeForSection(section, determineMode(assessment));
    }

    /** Section-derived CSV template (no "Section" column — the request carries it). */
    public String getSectionTemplate(Long assessmentId, Long sectionId, String instructorEmail) {
        AssessmentSection section = requireOwnedSection(assessmentId, sectionId, instructorEmail);
        String mode = determineModeForSection(section, determineMode(section.getAssessment()));
        return getSectionTemplateCsv(mode);
    }

    public String getSectionTemplateFileName(Long assessmentId, Long sectionId, String instructorEmail) {
        AssessmentSection section = requireOwnedSection(assessmentId, sectionId, instructorEmail);
        String mode = determineModeForSection(section, determineMode(section.getAssessment()));
        return getSectionTemplateFileName(section.getTitle(), mode);
    }

    /**
     * Validates and parses a section-scoped CSV WITHOUT persisting anything, so the
     * instructor can inspect every row and its error before importing.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> previewSectionUpload(Long assessmentId, Long sectionId,
                                                   MultipartFile file, String instructorEmail) throws Exception {
        AssessmentSection section = requireOwnedSection(assessmentId, sectionId, instructorEmail);
        validateFile(file);
        ParseResult parsed = parseSectionUpload(section, file);
        Map<String, Object> result = parsed.summary(section);
        result.put("rows", parsed.rows.stream().map(r -> r.toPreviewMap()).toList());
        return result;
    }

    /** Section-scoped import: only the valid rows are persisted, all bound to the section. */
    @Transactional
    public Map<String, Object> uploadSectionQuestions(Long assessmentId, Long sectionId,
                                                     MultipartFile file, String instructorEmail) throws Exception {
        AssessmentSection section = requireOwnedSection(assessmentId, sectionId, instructorEmail);
        validateFile(file);
        ParseResult parsed = parseSectionUpload(section, file);
        for (ParsedRow row : parsed.rows) {
            if (row.error != null || row.question == null) continue;
            questionRepository.save(row.question);
            if (row.testCases != null) {
                for (AssessmentTestCase tc : row.testCases) {
                    testCaseRepository.save(tc);
                }
            }
        }
        return parsed.summary(section);
    }

    /**
     * Parse + validate phase for a section-scoped upload. Unlike {@link #parseUpload}
     * the section is never inferred from the sheet: it is forced onto every row, the
     * format is fixed by the section, and the required headers for exactly that
     * format are validated up front so a wrong-format file fails once with an
     * actionable message instead of row-by-row.
     */
    private ParseResult parseSectionUpload(AssessmentSection section, MultipartFile file) throws Exception {
        Assessment assessment = section.getAssessment();
        String mode = determineModeForSection(section, determineMode(assessment));
        String sectionTitle = section.getTitle();

        List<ParsedRow> rows = new ArrayList<>();
        Set<String> bankTitles = questionRepository
                .findByAssessment_AssessmentIdOrderByDifficultyAsc(assessment.getAssessmentId())
                .stream()
                .map(q -> normalizeTitle(q.getTitle()))
                .collect(Collectors.toCollection(HashSet::new));
        int totalRows = 0;

        List<String> requiredHeaders;
        if ("mcq".equals(mode)) {
            requiredHeaders = MCQ_REQUIRED_HEADERS;
        } else if ("linux".equals(mode)) {
            requiredHeaders = LINUX_REQUIRED_HEADERS;
        } else {
            requiredHeaders = REQUIRED_HEADERS;
        }

        try (Reader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT
                     .builder()
                     .setHeader()
                     .setSkipHeaderRecord(true)
                     .setIgnoreHeaderCase(true)
                     .setTrim(true)
                     .setIgnoreEmptyLines(true)
                     .build()
                     .parse(reader)) {

            List<String> headersForMode = new ArrayList<>(requiredHeaders);
            if ("mcq".equals(mode)) {
                headersForMode.addAll(MCQ_OPTIONAL_HEADERS);
            }
            Map<String, String> headerMap = resolveHeaders(parser.getHeaderNames(), headersForMode);
            int headerCount = parser.getHeaderMap().size();

            // A legacy sheet may still carry a "Section" column. Honour it only when it
            // agrees with the target section; reject it when it names a different one so
            // the question is never silently mis-filed.
            boolean hasSectionColumn = false;
            for (String actual : parser.getHeaderNames()) {
                if (SECTION_HEADER.equals(actual.toLowerCase().replace("\uFEFF", "").trim())) {
                    hasSectionColumn = true;
                    break;
                }
            }

            List<String> missingHeaders = requiredHeaders.stream()
                    .filter(h -> !headerMap.containsKey(h))
                    .toList();
            if (!missingHeaders.isEmpty()) {
                String detectedFormat = detectCsvFormat(headerMap);
                String formatHint = detectedFormat == null ? ""
                        : " This sheet looks like a " + detectedFormat
                          + " question template, but this section is configured for "
                          + mode + " questions.";
                throw new IllegalArgumentException(
                        "CSV is missing required columns for this section (" + sectionTitle + ", "
                                + mode + "): " + String.join(", ", missingHeaders) + "." + formatHint
                                + " Download this section's template to get the correct columns.");
            }

            for (CSVRecord record : parser) {
                totalRows++;
                int rowNum = totalRows + 1; // +1 for header row
                if (record.size() > headerCount) {
                    rows.add(ParsedRow.error(rowNum, null, null, sectionTitle,
                            "Row " + rowNum + " has " + record.size() + " values but the header declares only "
                                    + headerCount + ". One of the cells most likely contains an unquoted comma, which "
                                    + "would shift every later value and silently corrupt the question and its test "
                                    + "cases. Wrap that cell in double quotes (\"a, b\") and upload again."));
                    continue;
                }
                if (hasSectionColumn) {
                    String declared = getField(record, Map.of(SECTION_HEADER, sectionColumnName(parser)), SECTION_HEADER);
                    if (!declared.isEmpty() && !normalizeTitle(declared).equals(normalizeTitle(sectionTitle))) {
                        throw new IllegalArgumentException(
                                "Row " + rowNum + " declares Section '" + declared + "' but you are importing into '"
                                        + sectionTitle + "'. Use the section's own template, or remove the Section column.");
                    }
                }
                ParsedRow row;
                try {
                    if ("mcq".equals(mode)) {
                        row = buildMcqRow(record, headerMap, assessment, section, sectionTitle, rowNum);
                    } else if ("linux".equals(mode)) {
                        row = buildLinuxRow(record, headerMap, assessment, section, sectionTitle, rowNum);
                    } else {
                        row = buildCodingRow(record, headerMap, assessment, section, sectionTitle, rowNum);
                    }
                } catch (Exception e) {
                    rows.add(ParsedRow.error(rowNum, null, null, sectionTitle, e.getMessage()));
                    continue;
                }
                if (row.error != null) {
                    rows.add(row);
                    continue;
                }
                String normalized = normalizeTitle(row.title);
                if (bankTitles.contains(normalized)) {
                    rows.add(ParsedRow.error(rowNum, row.title, row.typeLabel, sectionTitle,
                            "Duplicate question — \"" + row.title + "\" already exists in this assessment"));
                    continue;
                }
                rows.add(row);
            }
        }
        return new ParseResult(rows, totalRows);
    }

    /** The literal CSV header text for the optional "Section" column, if present. */
    private static String sectionColumnName(CSVParser parser) {
        for (String actual : parser.getHeaderNames()) {
            if (SECTION_HEADER.equals(actual.toLowerCase().replace("\uFEFF", "").trim())) {
                return actual;
            }
        }
        return SECTION_HEADER;
    }

    /**
     * Shared parse+validate phase for both import and preview. Builds every row
     * into an unsaved question (with its test cases) or a row-level error, and
     * rejects titles that already exist in the question bank (repeated stems within
     * the same sheet are allowed). A row carrying more values than the header
     * declares is rejected rather than silently shifted, so an unquoted comma can
     * never corrupt a question or its test cases.
     *
     * Section-aware: reads the optional "Section" column from the CSV. When present,
     * each row's question mode (coding/mcq/linux) is determined from the section's
     * own category/type, not the assessment-level category/type. The question is
     * FK-linked to the resolved section.
     *
     * When the Section column is absent or blank:
     *   - Single-section assessment: auto-assigns to the only section.
     *   - Multi-section assessment: rejects the row with an error asking the
     *     instructor to specify the section.
     */
    private ParseResult parseUpload(Assessment assessment, MultipartFile file) throws Exception {
        String assessmentMode = determineMode(assessment);

        List<ParsedRow> rows = new ArrayList<>();
        Set<String> bankTitles = questionRepository
                .findByAssessment_AssessmentIdOrderByDifficultyAsc(assessment.getAssessmentId())
                .stream()
                .map(q -> normalizeTitle(q.getTitle()))
                .collect(Collectors.toCollection(HashSet::new));
        int totalRows = 0;

        // Load section map once for the whole upload
        Map<String, AssessmentSection> sectionMap = loadSectionMap(assessment);
        boolean hasMultipleSections = sectionMap.size() > 1;
        // Default section: the single section when only one exists, or null
        AssessmentSection defaultSection = sectionMap.size() == 1
                ? sectionMap.values().iterator().next() : null;

        try (Reader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT
                     .builder()
                     .setHeader()
                     .setSkipHeaderRecord(true)
                     .setIgnoreHeaderCase(true)
                     .setTrim(true)
                     .setIgnoreEmptyLines(true)
                     .build()
                     .parse(reader)) {

            // Parse headers (Section is optional)
            Map<String, String> headerMap = resolveHeaders(parser.getHeaderNames(),
                    List.of(SECTION_HEADER));
            int headerCount = parser.getHeaderMap().size();
            boolean hasSectionColumn = headerMap.containsKey(SECTION_HEADER);

            // Determine the set of required headers based on assessment mode
            // (will be overridden per-row when sections are present)
            List<String> requiredHeaders;
            if ("mcq".equals(assessmentMode)) {
                requiredHeaders = MCQ_REQUIRED_HEADERS;
            } else if ("linux".equals(assessmentMode)) {
                requiredHeaders = LINUX_REQUIRED_HEADERS;
            } else {
                requiredHeaders = REQUIRED_HEADERS;
            }

            // When sections exist, we need ALL mode headers since the mode varies
            // per row. Validate that the CSV contains headers for all possible modes.
            if (hasMultipleSections || (sectionMap.size() == 1 && hasSectionColumn)) {
                // Accept any union of headers — per-row validation will catch mismatches
                List<String> allPossibleHeaders = new ArrayList<>();
                allPossibleHeaders.addAll(REQUIRED_HEADERS);
                allPossibleHeaders.addAll(MCQ_REQUIRED_HEADERS);
                allPossibleHeaders.addAll(MCQ_OPTIONAL_HEADERS);
                allPossibleHeaders.addAll(LINUX_REQUIRED_HEADERS);
                Map<String, String> fullHeaderMap = resolveHeaders(parser.getHeaderNames(),
                        allPossibleHeaders);
                // Merge so per-row field lookups work regardless of which headers are present
                headerMap.putAll(fullHeaderMap);
            }

            // For single-mode (no Section column, single section or no sections):
            // validate the required headers for that mode.
            if (!hasSectionColumn) {
                List<String> headersForMode = new ArrayList<>(requiredHeaders);
                if ("mcq".equals(assessmentMode)) {
                    headersForMode.addAll(MCQ_OPTIONAL_HEADERS);
                }
                headerMap.putAll(resolveHeaders(parser.getHeaderNames(), headersForMode));
                List<String> missingHeaders = requiredHeaders.stream()
                        .filter(h -> !headerMap.containsKey(h))
                        .toList();
                if (!missingHeaders.isEmpty()) {
                    String detectedFormat = detectCsvFormat(headerMap);
                    String formatHint = detectedFormat == null ? "" :
                        " Detected a " + detectedFormat + " question template instead.";
                    throw new IllegalArgumentException(
                        "CSV is missing required columns for this question type: "
                            + String.join(", ", missingHeaders) + "." + formatHint
                            + " Download the template for this assessment section.");
                }
            }

            for (CSVRecord record : parser) {
                totalRows++;
                int rowNum = totalRows + 1; // +1 for header row
                if (record.size() > headerCount) {
                    rows.add(ParsedRow.error(rowNum, null, null, null,
                            "Row " + rowNum + " has " + record.size() + " values but the header declares only "
                                    + headerCount + ". One of the cells most likely contains an unquoted comma, which "
                                    + "would shift every later value and silently corrupt the question and its test "
                                    + "cases. Wrap that cell in double quotes (\"a, b\") and upload again."));
                    continue;
                }
                ParsedRow row;
                try {
                    // Resolve section from the CSV "Section" column
                    String sectionName = getField(record, headerMap, SECTION_HEADER);
                    AssessmentSection section;
                    String mode;
                    String sectionTitleLabel;

                    if (!sectionName.isEmpty()) {
                        // Look up the section by normalized title
                        String normalized = normalizeTitle(sectionName);
                        section = sectionMap.get(normalized);
                        if (section == null) {
                            String availableSections = String.join(", ",
                                    sectionMap.values().stream()
                                            .map(sec -> sec.getTitle())
                                            .toList());
                            throw new IllegalArgumentException(
                                    "Section '" + sectionName + "' not found in this assessment. "
                                    + "Available sections: " + availableSections);
                        }
                        mode = determineModeForSection(section, assessmentMode);
                        sectionTitleLabel = section.getTitle();
                    } else if (defaultSection != null) {
                        // Single section, no Section column → auto-assign
                        section = defaultSection;
                        mode = determineModeForSection(section, assessmentMode);
                        sectionTitleLabel = defaultSection.getTitle();
                    } else if (!hasSectionColumn && !hasMultipleSections && sectionMap.isEmpty()) {
                        // No sections exist at all (legacy assessment) → no section assignment
                        section = null;
                        mode = assessmentMode;
                        sectionTitleLabel = "";
                    } else {
                        // Multi-section but Section column is missing or blank
                        String availableSections = String.join(", ",
                                sectionMap.values().stream()
                                        .map(sec -> sec.getTitle())
                                        .toList());
                        throw new IllegalArgumentException(
                                "This assessment has multiple sections. "
                                + "Please specify the Section column. Available sections: " + availableSections);
                    }

                    // Build the row using the section-specific mode
                    if ("mcq".equals(mode)) {
                        row = buildMcqRow(record, headerMap, assessment, section, sectionTitleLabel, rowNum);
                    } else if ("linux".equals(mode)) {
                        row = buildLinuxRow(record, headerMap, assessment, section, sectionTitleLabel, rowNum);
                    } else {
                        row = buildCodingRow(record, headerMap, assessment, section, sectionTitleLabel, rowNum);
                    }
                } catch (Exception e) {
                    rows.add(ParsedRow.error(rowNum, null, null, null, e.getMessage()));
                    continue;
                }
                if (row.error != null) {
                    rows.add(row);
                    continue;
                }
                String normalized = normalizeTitle(row.title);
                if (bankTitles.contains(normalized)) {
                    rows.add(ParsedRow.error(rowNum, row.title, row.typeLabel, row.sectionTitle,
                            "Duplicate question — \"" + row.title + "\" already exists in this assessment"));
                    continue;
                }
                rows.add(row);
            }
        }
        return new ParseResult(rows, totalRows);
    }

    /** Normalized question text used for duplicate detection (trim + lowercase + collapsed whitespace). */
    private static String normalizeTitle(String title) {
        if (title == null) return "";
        return title.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    /** A parsed CSV row: either a ready-to-save question (+ test cases) or a row-level error. */
    private static final class ParsedRow {
        final int row;
        final String title;
        final String typeLabel;
        final String sectionTitle;
        final AssessmentQuestion question;
        final List<AssessmentTestCase> testCases;
        final String error;

        ParsedRow(int row, String title, String typeLabel, String sectionTitle, AssessmentQuestion question,
                  List<AssessmentTestCase> testCases, String error) {
            this.row = row;
            this.title = title;
            this.typeLabel = typeLabel;
            this.sectionTitle = sectionTitle;
            this.question = question;
            this.testCases = testCases;
            this.error = error;
        }

        static ParsedRow ok(int row, String title, String typeLabel, String sectionTitle,
                            AssessmentQuestion question, List<AssessmentTestCase> testCases) {
            return new ParsedRow(row, title, typeLabel, sectionTitle, question, testCases, null);
        }

        static ParsedRow error(int row, String title, String typeLabel, String sectionTitle, String error) {
            return new ParsedRow(row, title, typeLabel, sectionTitle, null, null, error);
        }

        Map<String, Object> toPreviewMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("row", row);
            m.put("title", title == null ? "" : title);
            m.put("type", typeLabel == null ? "" : typeLabel);
            m.put("section", sectionTitle == null ? "" : sectionTitle);
            m.put("status", error == null ? "OK" : "ERROR");
            m.put("error", error == null ? "" : error);
            return m;
        }
    }

    private static final class ParseResult {
        final List<ParsedRow> rows;
        final int totalRows;

        ParseResult(List<ParsedRow> rows, int totalRows) {
            this.rows = rows;
            this.totalRows = totalRows;
        }

        Map<String, Object> summary() {
            int success = (int) rows.stream().filter(r -> r.error == null && r.question != null).count();
            List<Map<String, Object>> errors = rows.stream()
                    .filter(r -> r.error != null)
                    .map(r -> {
                        Map<String, Object> e = new LinkedHashMap<>();
                        e.put("row", r.row);
                        e.put("error", r.error);
                        return e;
                    })
                    .toList();
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("totalRows", totalRows);
            result.put("successCount", success);
            result.put("errorCount", errors.size());
            result.put("errors", errors);
            return result;
        }

        /** Section-scoped variant: echoes the section the rows were bound to. */
        Map<String, Object> summary(AssessmentSection section) {
            Map<String, Object> result = summary();
            result.put("sectionId", section == null ? null : section.getSectionId());
            result.put("sectionTitle", section == null ? null : section.getTitle());
            return result;
        }
    }

    private ParsedRow buildCodingRow(CSVRecord record, Map<String, String> headerMap,
                                     Assessment assessment, AssessmentSection section, String sectionTitleLabel, int rowNum) {
        String title = getField(record, headerMap, "question title");
        String difficulty = getField(record, headerMap, "difficulty level").toUpperCase().trim();
        String description = getField(record, headerMap, "problem description");
        String inputFormat = getField(record, headerMap, "input format");
        String outputFormat = getField(record, headerMap, "output format");
        String constraints = getField(record, headerMap, "constraints");
        String sampleInput = getField(record, headerMap, "sample input");
        String sampleOutput = getField(record, headerMap, "sample output");

        // Validate required fields
        if (title.isEmpty()) {
            throw new IllegalArgumentException("Question Title is empty");
        }
        if (description.isEmpty()) {
            throw new IllegalArgumentException("Problem Description is empty");
        }
        if (!VALID_DIFFICULTIES.contains(difficulty)) {
            throw new IllegalArgumentException(
                    "Invalid Difficulty Level: '" + difficulty + "'. Must be EASY, MEDIUM, or HARD");
        }

        // Build question (not saved here — the import phase persists it)
        AssessmentQuestion question = AssessmentQuestion.builder()
                .title(title)
                .description(description)
                .difficulty(AssessmentQuestion.Difficulty.valueOf(difficulty))
                .inputFormat(inputFormat.isEmpty() ? null : inputFormat)
                .outputFormat(outputFormat.isEmpty() ? null : outputFormat)
                .constraints(constraints.isEmpty() ? null : constraints)
                .sampleInput(sampleInput.isEmpty() ? null : sampleInput)
                .sampleOutput(sampleOutput.isEmpty() ? null : sampleOutput)
                .assessment(assessment)
                .section(section)
                .sectionName(section != null ? section.getTitle() : null)
                .build();

        List<AssessmentTestCase> testCases = new ArrayList<>();
        int order = 1;

        // Visible test cases (2)
        order = addTestCase(record, headerMap, "test case 1 input", "test case 1 output",
                false, order, question, testCases);
        order = addTestCase(record, headerMap, "test case 2 input", "test case 2 output",
                false, order, question, testCases);

        // Hidden test cases (4)
        order = addTestCase(record, headerMap, "hidden test case 1 input", "hidden test case 1 output",
                true, order, question, testCases);
        order = addTestCase(record, headerMap, "hidden test case 2 input", "hidden test case 2 output",
                true, order, question, testCases);
        order = addTestCase(record, headerMap, "hidden test case 3 input", "hidden test case 3 output",
                true, order, question, testCases);
        addTestCase(record, headerMap, "hidden test case 4 input", "hidden test case 4 output",
                true, order, question, testCases);

        return ParsedRow.ok(rowNum, title, "Coding", sectionTitleLabel, question, testCases);
    }

    private int addTestCase(CSVRecord record, Map<String, String> headerMap,
                            String inputKey, String outputKey,
                            boolean isHidden, int order, AssessmentQuestion question,
                            List<AssessmentTestCase> testCases) {
        String input = getField(record, headerMap, inputKey);
        String expectedOutput = getField(record, headerMap, outputKey);

        if (!input.isEmpty() && !expectedOutput.isEmpty()) {
            testCases.add(AssessmentTestCase.builder()
                    .input(input)
                    .expectedOutput(expectedOutput)
                    .isHidden(isHidden)
                    .testCaseOrder(order)
                    .question(question)
                    .build());
            return order + 1;
        }
        return order;
    }

    private String getField(CSVRecord record, Map<String, String> headerMap, String logicalName) {
        String actualHeader = headerMap.get(logicalName);
        if (actualHeader == null) return "";
        try {
            String val = record.get(actualHeader);
            return val != null ? val.trim() : "";
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Maps actual CSV header names to logical names. Matching is case-insensitive and
     * whitespace-normalized, AND tolerant of trailing parenthetical annotations so the
     * reference sheets ("Title (Required)", "Difficulty (Easy/medium/Hard)",
     * "Marks (Number)") import cleanly alongside plain templates ("Title"). MCQ
     * reference sheets often use the plural "Options 1..N" — those alias to the
     * singular "option N" logical names too.
     */
    private Map<String, String> resolveHeaders(List<String> actualHeaders, List<String> requiredHeaders) {
        Map<String, String> resolved = new LinkedHashMap<>();
        for (String actual : actualHeaders) {
            // Strip a UTF-8 BOM and collapse whitespace so Excel/Sheets exports
            // (which often prefix the first column with \uFEFF) map cleanly.
            String normalized = actual.toLowerCase()
                    .replace("\uFEFF", "")
                    .replaceAll("\\s+", " ")
                    .trim();
            String stripped = normalized.replaceAll("\\s*\\([^)]*\\)\\s*$", "").trim();
            String key = requiredHeaders.contains(normalized) ? normalized
                    : (requiredHeaders.contains(stripped) ? stripped : null);
            if (key == null) {
                Matcher m = OPTIONS_HEADER_PATTERN.matcher(stripped);
                if (m.matches()) {
                    String optionKey = "option " + m.group(1);
                    if (requiredHeaders.contains(optionKey)) {
                        key = optionKey;
                    }
                }
            }
            if (key != null) {
                resolved.put(key, actual);
            }
        }
        return resolved;
    }

    /** Identifies an obviously different template to make validation errors actionable. */
    private String detectCsvFormat(Map<String, String> headerMap) {
        if (headerMap.containsKey("question title") || headerMap.containsKey("test case 1 input")) {
            return "coding";
        }
        if (headerMap.containsKey("title") || headerMap.containsKey("marks")) {
            return "linux";
        }
        if (headerMap.containsKey("question") || headerMap.containsKey("option 1")) {
            return "MCQ";
        }
        return null;
    }

    /**
     * Determines the bulk-upload mode from the assessment's category/subtype:
     * "mcq" for MCQ categories/types, "linux" for Linux categories/types, otherwise "coding".
     */
    private String determineMode(Assessment assessment) {
        return QuestionFormatResolver.fromAssessment(assessment);
    }

    /**
     * Determines the bulk-upload mode from a section's category/type rather than
     * the assessment-level category/type. This ensures that in a multi-section
     * assessment (e.g. Section 1 = Coding/Java, Section 2 = MCQ/DBMS), each
     * section's questions are validated and built using the correct format.
     */
    private String determineModeForSection(AssessmentSection section, String fallbackMode) {
        String sectionFormat = QuestionFormatResolver.fromNullable(section.getCategory(), section.getType());
        return sectionFormat != null ? sectionFormat : fallbackMode;
    }

    /**
     * Loads all sections for the assessment and builds a normalized-title → Section map.
     * If the assessment has exactly one section and the CSV omits the Section column,
     * that section is used as the default. For multi-section assessments, the Section
     * column is required so questions are assigned to the correct section.
     */
    private Map<String, AssessmentSection> loadSectionMap(Assessment assessment) {
        List<AssessmentSection> sections = sectionRepository
                .findByAssessment_AssessmentIdOrderByDisplayOrderAsc(assessment.getAssessmentId());
        Map<String, AssessmentSection> map = new LinkedHashMap<>();
        for (AssessmentSection s : sections) {
            String key = normalizeTitle(s.getTitle());
            if (map.containsKey(key)) {
                throw new IllegalArgumentException(
                        "Assessment sections must have unique titles for bulk upload: '" + s.getTitle() + "'");
            }
            map.put(key, s);
        }
        return map;
    }

    /**
     * Builds an MCQ row: question text, optional code snippet, question type,
     * up to five options and the answer. Options are stored as optionsJson; no
     * test cases are created. Difficulty defaults to MEDIUM. The question is NOT
     * persisted here — the import phase saves it after duplicate detection.
     *
     * Question Type column accepts: SINGLE_ANSWER (default), MULTIPLE_ANSWER, FILL_BLANK.
     *  - SINGLE_ANSWER / MULTIPLE_ANSWER: Options 1-4 required, Option 5 optional.
     *    Answer for SINGLE: one option. Answer for MULTIPLE: comma-separated options.
     *  - FILL_BLANK: no options required. Answer is the expected text (or comma-separated
     *    accepted variants). Stored as a JSON array when multiple, plain string when single.
     */
    private ParsedRow buildMcqRow(CSVRecord record, Map<String, String> headerMap,
                                  Assessment assessment, AssessmentSection section, String sectionTitleLabel, int rowNum) {
        String title = getField(record, headerMap, "question");
        if (title.isEmpty()) {
            throw new IllegalArgumentException("Question is empty");
        }

        String typeStr = getField(record, headerMap, "question type").toUpperCase().trim();
        AssessmentQuestion.QuestionType qType;
        if ("MULTIPLE_ANSWER".equals(typeStr) || "MULTIPLE".equals(typeStr)) {
            qType = AssessmentQuestion.QuestionType.MULTIPLE_ANSWER;
        } else if ("FILL_BLANK".equals(typeStr) || "FILL".equals(typeStr) || "FILL-IN-THE-BLANK".equals(typeStr)) {
            qType = AssessmentQuestion.QuestionType.FILL_BLANK;
        } else {
            qType = AssessmentQuestion.QuestionType.SINGLE_ANSWER;
        }

        String optionsJson = null;
        String correctAnswer;
        boolean isMultiple = qType == AssessmentQuestion.QuestionType.MULTIPLE_ANSWER;

        if (qType == AssessmentQuestion.QuestionType.FILL_BLANK) {
            // FILL_BLANK: no options needed, answer is free text
            String answer = getField(record, headerMap, "answer");
            if (answer.isEmpty()) {
                throw new IllegalArgumentException("Answer is empty");
            }
            // Multiple accepted answers: comma-separated → JSON array; single → plain string
            String[] parts = answer.split(",");
            if (parts.length > 1) {
                List<String> accepted = new ArrayList<>();
                for (String p : parts) {
                    String trimmed = p.trim();
                    if (!trimmed.isEmpty()) accepted.add(trimmed);
                }
                try {
                    correctAnswer = OBJECT_MAPPER.writeValueAsString(accepted);
                } catch (Exception e) {
                    correctAnswer = answer.trim();
                }
            } else {
                correctAnswer = answer.trim();
            }
        } else {
            // SINGLE_ANSWER / MULTIPLE_ANSWER: options required
            List<String> options = new ArrayList<>();
            for (int i = 1; i <= 4; i++) {
                String option = getField(record, headerMap, "option " + i);
                if (option.isEmpty()) {
                    throw new IllegalArgumentException(
                            "Option " + i + " is empty. Options 1-4 are required; only Option 5 may be left empty.");
                }
                options.add(option);
            }
            String option5 = getField(record, headerMap, "option 5");
            if (!option5.isEmpty()) {
                options.add(option5);
            }

            String answer = getField(record, headerMap, "answer");
            if (answer.isEmpty()) {
                throw new IllegalArgumentException("Answer is empty");
            }

            if (isMultiple) {
                // Multiple answer: comma-separated option references/texts
                String[] parts = answer.split(",");
                List<String> chosenTexts = new ArrayList<>();
                for (String part : parts) {
                    String trimmed = part.trim();
                    if (!trimmed.isEmpty()) {
                        chosenTexts.add(resolveMcqAnswer(trimmed, options));
                    }
                }
                if (chosenTexts.isEmpty()) {
                    throw new IllegalArgumentException("No valid answers resolved from '" + answer + "'");
                }
                try {
                    correctAnswer = OBJECT_MAPPER.writeValueAsString(chosenTexts);
                } catch (Exception e) {
                    correctAnswer = answer.trim();
                }
            } else {
                correctAnswer = resolveMcqAnswer(answer, options);
            }

            try {
                optionsJson = OBJECT_MAPPER.writeValueAsString(options);
            } catch (Exception e) {
                throw new IllegalArgumentException("Failed to serialize options: " + e.getMessage());
            }
        }

        String code = getField(record, headerMap, "code");

        AssessmentQuestion question = AssessmentQuestion.builder()
                .title(title)
                .description("")
                .difficulty(AssessmentQuestion.Difficulty.MEDIUM)
                .starterCode(code.isEmpty() ? null : code)
                .optionsJson(optionsJson)
                .correctAnswer(correctAnswer)
                .questionType(qType)
                .multipleAnswer(isMultiple)
                .marks(assessment.getMarksPerQuestion() != null ? assessment.getMarksPerQuestion() : 1)
                .assessment(assessment)
                .section(section)
                .sectionName(section != null ? section.getTitle() : null)
                .build();

String typeLabel = qType == AssessmentQuestion.QuestionType.MULTIPLE_ANSWER ? "Multiple Answer"
                : qType == AssessmentQuestion.QuestionType.FILL_BLANK ? "Fill in the Blank"
                : "Single Answer";
return ParsedRow.ok(rowNum, title, typeLabel, sectionTitleLabel, question, null);
    }

    /**
     * Resolves the Answer cell to the option text it refers to.
     *
     * Accepts (case-insensitive, tolerant of punctuation/spacing):
     *  - "Option 1".."Option 5" (the documented format)
     *  - "1".."5"
     *  - "A".."E"
     *  - the exact option text (fallback, matching the sample sheets)
     *
     * Index-style answers always resolve to the N-th option; exact-text matching
     * is only a fallback so an option literally named "Option 1" is unambiguous.
     * The stored correctAnswer is the option's exact text, which is what the
     * student answer panel and the scorer compare against.
     */
    private String resolveMcqAnswer(String answer, List<String> options) {
        String compact = answer.toLowerCase().replaceAll("[^a-z0-9]", "");

        int index = -1;
        if (compact.matches("option([1-5])")) {
            index = Integer.parseInt(compact.substring("option".length()));
        } else if (compact.matches("[1-5]")) {
            index = Integer.parseInt(compact);
        } else if (compact.matches("[a-e]")) {
            index = compact.charAt(0) - 'a' + 1;
        }

        if (index != -1) {
            if (index > options.size()) {
                throw new IllegalArgumentException(
                        "Answer '" + answer + "' references Option " + index
                                + ", but only " + options.size() + " option(s) were provided");
            }
            return options.get(index - 1);
        }

        for (String option : options) {
            if (option.equalsIgnoreCase(answer.trim())) {
                return option;
            }
        }
        throw new IllegalArgumentException(
                "Invalid answer '" + answer + "'. Expected 'Option 1'-'Option 5', '1'-'5', 'A'-'E', or the exact option text.");
    }

    /**
     * Builds a Linux Script row: title, description, difficulty and marks.
     * No test cases are created — the assessment's marked sheet evaluates the
     * student's final container state at finish time. Marks default to the
     * assessment's marks-per-question (or 1) when blank. Not persisted here.
     */
private ParsedRow buildLinuxRow(CSVRecord record, Map<String, String> headerMap,
                                     Assessment assessment, AssessmentSection section, String sectionTitleLabel, int rowNum) {
        String title = getField(record, headerMap, "title");
        String description = getField(record, headerMap, "description");
        String difficulty = getField(record, headerMap, "difficulty").toUpperCase().trim();
        String marksStr = getField(record, headerMap, "marks").trim();

        if (title.isEmpty()) {
            throw new IllegalArgumentException("Title is empty");
        }
        if (description.isEmpty()) {
            throw new IllegalArgumentException("Description is empty");
        }
        if (difficulty.isEmpty()) {
            difficulty = "MEDIUM";
        }
        if (!VALID_DIFFICULTIES.contains(difficulty)) {
            throw new IllegalArgumentException(
                    "Invalid Difficulty: '" + difficulty + "'. Must be Easy, Medium, or Hard");
        }

        // Default to the assessment's configured marks per question when the CSV
        // leaves the marks cell blank, so Total Marks = Marks per Question × Count
        // holds for uploaded questions too. An explicit CSV value always wins.
        int marks = assessment.getMarksPerQuestion() != null ? assessment.getMarksPerQuestion() : 1;
        if (!marksStr.isEmpty()) {
            try {
                marks = Integer.parseInt(marksStr);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Marks must be a number");
            }
            if (marks < 1) {
                throw new IllegalArgumentException("Marks must be at least 1");
            }
        }

        AssessmentQuestion question = AssessmentQuestion.builder()
                .title(title)
                .description(description)
                .difficulty(AssessmentQuestion.Difficulty.valueOf(difficulty))
                .marks(marks)
                .assessment(assessment)
                .section(section)
                .sectionName(section != null ? section.getTitle() : null)
                .build();

        return ParsedRow.ok(rowNum, title, "Linux Script", sectionTitleLabel, question, null);
    }


    private String csv(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
