package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentTestCase;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentTestCaseRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.beans.factory.annotation.Autowired;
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
 *   - Duplicate question texts are imported as-is (each CSV row always produces
 *     a question); de-duplicating the source sheet is up to the instructor.
 *
 * Linux (4 columns):
 *   Title (Required), Description, Difficulty (Easy/medium/Hard), Marks (Number)
 */

@Service
public class AssessmentQuestionUploadService {

    @Autowired private AssessmentRepository assessmentRepository;
    @Autowired private AssessmentQuestionRepository questionRepository;
    @Autowired private AssessmentTestCaseRepository testCaseRepository;
    @Autowired private AuthorizationPolicyService authorizationPolicyService;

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
            "question", "code",
            "option 1", "option 2", "option 3", "option 4", "option 5",
            "answer"
    );

    /** Optional MCQ header — defaults to SINGLE_ANSWER when absent. */
    private static final String MCQ_OPTIONAL_QUESTION_TYPE_HEADER = "question type";

    private static final List<String> LINUX_REQUIRED_HEADERS = List.of(
            "title", "description", "difficulty", "marks"
    );

    private static final Pattern OPTIONS_HEADER_PATTERN = Pattern.compile("^options (\\d+)$");

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    public String getTemplateCsv(String mode) {
        if ("mcq".equalsIgnoreCase(mode)) {
            return getMcqTemplateCsv();
        }
        if ("linux".equalsIgnoreCase(mode)) {
            return getLinuxTemplateCsv();
        }
        String header = String.join(",", List.of(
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
        ));

        String row = String.join(",", List.of(
                csv("Two Sum"),
                csv("EASY"),
                csv("Given an array of integers nums and an integer target, return indices of the two numbers such that they add up to target."),
                csv("First line: n\nSecond line: n space-separated integers\nThird line: target"),
                csv("Two space-separated indices"),
                csv("2 <= nums.length <= 10^4\n-10^9 <= nums[i] <= 10^9"),
                csv("4\n2 7 11 15\n9"),
                csv("0 1"),
                csv("3\n1 2 3\n5"),
                csv("1 2"),
                csv("5\n3 2 4 1 5\n6"),
                csv("1 2"),
                csv("4\n1 5 3 7\n8"),
                csv("1 3"),
                csv("6\n0 1 2 3 4 5\n9"),
                csv("4 5"),
                csv("3\n-1 0 1\n0"),
                csv("0 2"),
                csv("2\n1000000 999999\n1999999"),
                csv("0 1")
        ));

        return header + "\n" + row + "\n";
    }

    private String getMcqTemplateCsv() {
        String header = String.join(",", List.of(
                "Question",
                "Code",
                "Question Type",
                "Option 1",
                "Option 2",
                "Option 3",
                "Option 4",
                "Option 5",
                "Answer"
        ));
        String row1 = String.join(",", List.of(
                csv("Which command prints the current working directory?"),
                csv(""),
                csv("SINGLE_ANSWER"),
                csv("pwd"),
                csv("cd"),
                csv("ls"),
                csv("mkdir"),
                csv("cat"),
                csv("pwd")
        ));
        String row2 = String.join(",", List.of(
                csv("Which of these are valid Linux file permissions?"),
                csv(""),
                csv("MULTIPLE_ANSWER"),
                csv("rwx"),
                csv("r--"),
                csv("wx-"),
                csv("r-x"),
                csv(""),
                csv("rwx,r--")
        ));
        String row3 = String.join(",", List.of(
                csv("The default shell on most Linux systems is ___."),
                csv(""),
                csv("FILL_BLANK"),
                csv(""),
                csv(""),
                csv(""),
                csv(""),
                csv(""),
                csv("bash")
        ));
        return header + "\n" + row1 + "\n" + row2 + "\n" + row3 + "\n";
    }

    private String getLinuxTemplateCsv() {
        String header = String.join(",", List.of(
                "Title (Required)",
                "Description",
                "Difficulty (Easy/medium/Hard)",
                "Marks (Number)"
        ));
        String row = String.join(",", List.of(
                csv("Find large log files"),
                csv("Write a command that lists the five largest files under /var/log."),
                csv("MEDIUM"),
                csv("5")
        ));
        return header + "\n" + row + "\n";
    }

    private String getCodingTemplateCsv() {
        return getTemplateCsv("coding");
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
     * only the valid rows. Duplicate question texts are reported as row-level
     * errors and never imported twice.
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
    public Map<String, Object> previewUpload(Long assessmentId, MultipartFile file, String instructorEmail) throws Exception {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));

        validateFile(file);

        ParseResult parsed = parseUpload(assessment, file);
        Map<String, Object> result = parsed.summary();
        result.put("rows", parsed.rows.stream().map(ParsedRow::toPreviewMap).toList());
        return result;
    }

    /**
     * Shared parse+validate phase for both import and preview. Builds every row
     * into an unsaved question (with its test cases) or a row-level error, and
     * rejects duplicates — against the existing question bank AND earlier rows in
     * the same file — by normalized question text.
     */
    private ParseResult parseUpload(Assessment assessment, MultipartFile file) throws Exception {
        String mode = determineMode(assessment);
        List<String> requiredHeaders;
        if ("mcq".equals(mode)) {
            requiredHeaders = MCQ_REQUIRED_HEADERS;
        } else if ("linux".equals(mode)) {
            requiredHeaders = LINUX_REQUIRED_HEADERS;
        } else {
            requiredHeaders = REQUIRED_HEADERS;
        }

        List<ParsedRow> rows = new ArrayList<>();
        Set<String> seenTitles = questionRepository
                .findByAssessment_AssessmentIdOrderByDifficultyAsc(assessment.getAssessmentId())
                .stream()
                .map(q -> normalizeTitle(q.getTitle()))
                .collect(Collectors.toCollection(HashSet::new));
        int totalRows = 0;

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

            // Validate headers
            Map<String, String> headerMap = resolveHeaders(parser.getHeaderNames(), requiredHeaders);
            List<String> missingHeaders = requiredHeaders.stream()
                    .filter(h -> !headerMap.containsKey(h))
                    .toList();

            if (!missingHeaders.isEmpty()) {
                throw new IllegalArgumentException(
                        "CSV is missing required columns for this question type: " + String.join(", ", missingHeaders));
            }

            for (CSVRecord record : parser) {
                totalRows++;
                int rowNum = totalRows + 1; // +1 for header row
                ParsedRow row;
                try {
                    if ("mcq".equals(mode)) {
                        row = buildMcqRow(record, headerMap, assessment, rowNum);
                    } else if ("linux".equals(mode)) {
                        row = buildLinuxRow(record, headerMap, assessment, rowNum);
                    } else {
                        row = buildCodingRow(record, headerMap, assessment, rowNum);
                    }
                } catch (Exception e) {
                    rows.add(ParsedRow.error(rowNum, null, null, e.getMessage()));
                    continue;
                }
                if (row.error != null) {
                    rows.add(row);
                    continue;
                }
                String normalized = normalizeTitle(row.title);
                if (seenTitles.contains(normalized)) {
                    rows.add(ParsedRow.error(rowNum, row.title, row.typeLabel,
                            "Duplicate question — \"" + row.title + "\" already exists in this assessment"));
                    continue;
                }
                seenTitles.add(normalized);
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
        final AssessmentQuestion question;
        final List<AssessmentTestCase> testCases;
        final String error;

        ParsedRow(int row, String title, String typeLabel, AssessmentQuestion question,
                  List<AssessmentTestCase> testCases, String error) {
            this.row = row;
            this.title = title;
            this.typeLabel = typeLabel;
            this.question = question;
            this.testCases = testCases;
            this.error = error;
        }

        static ParsedRow ok(int row, String title, String typeLabel, AssessmentQuestion question,
                            List<AssessmentTestCase> testCases) {
            return new ParsedRow(row, title, typeLabel, question, testCases, null);
        }

        static ParsedRow error(int row, String title, String typeLabel, String error) {
            return new ParsedRow(row, title, typeLabel, null, null, error);
        }

        Map<String, Object> toPreviewMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("row", row);
            m.put("title", title == null ? "" : title);
            m.put("type", typeLabel == null ? "" : typeLabel);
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
    }

    private ParsedRow buildCodingRow(CSVRecord record, Map<String, String> headerMap,
                                     Assessment assessment, int rowNum) {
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

        return ParsedRow.ok(rowNum, title, "Coding", question, testCases);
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

    /**
     * Determines the bulk-upload mode from the assessment's category/subtype:
     * "mcq" for MCQ categories/types, "linux" for Linux categories/types, otherwise "coding".
     */
    private String determineMode(Assessment assessment) {
        String category = assessment.getCategory() != null
                ? assessment.getCategory().getName().toLowerCase() : "";
        String type = assessment.getType() != null
                ? assessment.getType().getName().toLowerCase() : "";
        if (category.contains("mcq") || category.contains("objective") || category.contains("multiple choice")
                || type.contains("mcq") || type.contains("objective") || type.contains("multiple choice")) {
            return "mcq";
        }
        if (category.contains("linux") || type.contains("linux")
                || type.contains("command line") || type.contains("system administration")) {
            return "linux";
        }
        return "coding";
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
                                  Assessment assessment, int rowNum) {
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
                .build();

        String typeLabel = qType == AssessmentQuestion.QuestionType.MULTIPLE_ANSWER ? "Multiple Answer"
                : qType == AssessmentQuestion.QuestionType.FILL_BLANK ? "Fill in the Blank"
                : "Single Answer";
        return ParsedRow.ok(rowNum, title, typeLabel, question, null);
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
                                    Assessment assessment, int rowNum) {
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
                .build();

        return ParsedRow.ok(rowNum, title, "Linux Script", question, null);
    }


    private String csv(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
