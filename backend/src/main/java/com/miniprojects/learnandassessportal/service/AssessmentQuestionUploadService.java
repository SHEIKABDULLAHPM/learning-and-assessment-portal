package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentTestCase;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentTestCaseRepository;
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

/**
 * Service for bulk-uploading assessment coding questions from CSV files.
 *
 * Required CSV columns (20 columns):
 *   Question Title, Difficulty Level, Problem Description, Input Format, Output Format,
 *   Constraints, Sample Input, Sample Output,
 *   Test Case 1 Input, Test Case 1 Output, Test Case 2 Input, Test Case 2 Output,
 *   Hidden Test Case 1 Input, Hidden Test Case 1 Output, Hidden Test Case 2 Input, Hidden Test Case 2 Output,
 *   Hidden Test Case 3 Input, Hidden Test Case 3 Output, Hidden Test Case 4 Input, Hidden Test Case 4 Output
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

            public String getTemplateCsv() {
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
                csv("First line: n\\nSecond line: n space-separated integers\\nThird line: target"),
                csv("Two space-separated indices"),
                csv("2 <= nums.length <= 10^4\\n-10^9 <= nums[i] <= 10^9"),
                csv("4\\n2 7 11 15\\n9"),
                csv("0 1"),
                csv("3\\n1 2 3\\n5"),
                csv("1 2"),
                csv("5\\n3 2 4 1 5\\n6"),
                csv("1 2"),
                csv("4\\n1 5 3 7\\n8"),
                csv("1 3"),
                csv("6\\n0 1 2 3 4 5\\n9"),
                csv("4 5"),
                csv("3\\n-1 0 1\\n0"),
                csv("0 2"),
                csv("2\\n1000000 999999\\n1999999"),
                csv("0 1")
            ));

            return header + "\n" + row + "\n";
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
     * Returns a result map with counts and error details.
     */
    @Transactional
    public Map<String, Object> uploadQuestions(Long assessmentId, MultipartFile file, String instructorEmail) throws Exception {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));

        validateFile(file);

        List<Map<String, Object>> rowErrors = new ArrayList<>();
        int successCount = 0;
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
            Map<String, String> headerMap = resolveHeaders(parser.getHeaderNames());
            List<String> missingHeaders = REQUIRED_HEADERS.stream()
                    .filter(h -> !headerMap.containsKey(h))
                    .toList();

            if (!missingHeaders.isEmpty()) {
                throw new IllegalArgumentException(
                        "CSV is missing required columns: " + String.join(", ", missingHeaders));
            }

            for (CSVRecord record : parser) {
                totalRows++;
                int rowNum = totalRows + 1; // +1 for header row
                try {
                    processRow(record, headerMap, assessment, rowNum);
                    successCount++;
                } catch (Exception e) {
                    rowErrors.add(Map.of("row", rowNum, "error", e.getMessage()));
                }
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalRows", totalRows);
        result.put("successCount", successCount);
        result.put("errorCount", rowErrors.size());
        result.put("errors", rowErrors);
        return result;
    }

    private void processRow(CSVRecord record, Map<String, String> headerMap,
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

        // Build question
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

        question = questionRepository.save(question);

        // Build test cases
        int order = 1;

        // Visible test cases (2)
        order = addTestCaseIfPresent(record, headerMap, "test case 1 input", "test case 1 output",
                false, order, question);
        order = addTestCaseIfPresent(record, headerMap, "test case 2 input", "test case 2 output",
                false, order, question);

        // Hidden test cases (4)
        order = addTestCaseIfPresent(record, headerMap, "hidden test case 1 input", "hidden test case 1 output",
                true, order, question);
        order = addTestCaseIfPresent(record, headerMap, "hidden test case 2 input", "hidden test case 2 output",
                true, order, question);
        order = addTestCaseIfPresent(record, headerMap, "hidden test case 3 input", "hidden test case 3 output",
                true, order, question);
        addTestCaseIfPresent(record, headerMap, "hidden test case 4 input", "hidden test case 4 output",
                true, order, question);
    }

    private int addTestCaseIfPresent(CSVRecord record, Map<String, String> headerMap,
                                     String inputKey, String outputKey,
                                     boolean isHidden, int order, AssessmentQuestion question) {
        String input = getField(record, headerMap, inputKey);
        String expectedOutput = getField(record, headerMap, outputKey);

        if (!input.isEmpty() && !expectedOutput.isEmpty()) {
            AssessmentTestCase tc = AssessmentTestCase.builder()
                    .input(input)
                    .expectedOutput(expectedOutput)
                    .isHidden(isHidden)
                    .testCaseOrder(order)
                    .question(question)
                    .build();
            testCaseRepository.save(tc);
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
     * Maps actual CSV header names (case-insensitive, whitespace-normalized) to logical names.
     */
    private Map<String, String> resolveHeaders(List<String> actualHeaders) {
        Map<String, String> resolved = new LinkedHashMap<>();
        for (String actual : actualHeaders) {
            String normalized = actual.toLowerCase().replaceAll("\\s+", " ").trim();
            if (REQUIRED_HEADERS.contains(normalized)) {
                resolved.put(normalized, actual);
            }
        }
        return resolved;
    }

    private String csv(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
