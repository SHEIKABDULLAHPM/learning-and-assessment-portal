package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import com.miniprojects.learnandassessportal.repository.PracticeProblemRepository;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class PracticeProblemUploadService {

    @Autowired
    private PracticeProblemRepository practiceProblemRepository;

    private static final Set<String> VALID_DIFFICULTIES = Set.of("EASY", "MEDIUM", "HARD");
    private static final Set<String> VALID_PLATFORMS = Set.of("LEETCODE", "HACKERRANK", "NEETCODE", "CUSTOM");

    private static final List<String> REQUIRED_HEADERS = List.of(
            "title",
            "difficulty",
            "platform",
            "problem url",
            "description",
            "tags",
            "constraints",
            "sample input",
            "expected output",
            "examples",
            "example 1 input",
            "example 1 output",
            "example 1 explanation",
            "starter code java",
            "starter code python",
            "starter code cpp",
            "starter code c",
            "starter code javascript"
    );

    public void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty.");
        }

        String originalName = file.getOriginalFilename();
        if (originalName == null || !originalName.toLowerCase().endsWith(".csv")) {
            throw new IllegalArgumentException("Only CSV files are supported.");
        }

        long maxBytes = 10L * 1024 * 1024;
        if (file.getSize() > maxBytes) {
            throw new IllegalArgumentException("File size exceeds maximum limit of 10 MB.");
        }
    }

    @Transactional
    public Map<String, Object> uploadProblems(MultipartFile file) throws Exception {
        validateFile(file);

        List<Map<String, Object>> rowErrors = new ArrayList<>();
        List<Map<String, Object>> skippedDuplicates = new ArrayList<>();
        int successCount = 0;
        int totalRows = 0;
        int duplicateCount = 0;
        int nextOrder = (int) practiceProblemRepository.count() + 1;
        Set<String> existingSignatures = new HashSet<>();

        for (PracticeProblem existing : practiceProblemRepository.findAll()) {
            existingSignatures.add(PracticeProblemService.buildDuplicateSignature(existing));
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
                int rowNum = totalRows + 1;
                try {
                    PracticeProblem problem = processRow(record, headerMap);
                    String signature = PracticeProblemService.buildDuplicateSignature(problem);
                    if (existingSignatures.contains(signature)) {
                        duplicateCount++;
                        skippedDuplicates.add(Map.of(
                                "row", rowNum,
                                "reason", "Duplicate question detected and skipped"
                        ));
                        continue;
                    }

                    existingSignatures.add(signature);
                    problem.setProblemOrder(nextOrder++);
                    practiceProblemRepository.save(problem);
                    successCount++;
                } catch (Exception e) {
                    rowErrors.add(Map.of("row", rowNum, "error", e.getMessage()));
                }
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalRows", totalRows);
        result.put("successCount", successCount);
        result.put("duplicateCount", duplicateCount);
        result.put("errorCount", rowErrors.size());
        result.put("duplicates", skippedDuplicates);
        result.put("errors", rowErrors);
        return result;
    }

    public String getTemplateCsv() {
        String header = String.join(",", List.of(
                "Title",
                "Difficulty",
                "Platform",
                "Problem URL",
                "Description",
                "Tags",
                "Constraints",
                "Sample Input",
                "Expected Output",
                "Examples",
                "Example 1 Input",
                "Example 1 Output",
                "Example 1 Explanation",
                "Starter Code Java",
                "Starter Code Python",
                "Starter Code Cpp",
                "Starter Code C",
                "Starter Code JavaScript"
        ));

        String row = String.join(",", List.of(
                csv("Two Sum"),
                csv("EASY"),
                csv("LEETCODE"),
                csv("https://leetcode.com/problems/two-sum/"),
                csv("Given an array of integers nums and an integer target, return indices of the two numbers such that they add up to target."),
                csv("Array, Hash Table"),
                csv("2 <= nums.length <= 10^4\n-10^9 <= nums[i] <= 10^9"),
                csv("4\n2 7 11 15\n9"),
                csv("0 1"),
                csv("Classic hash map lookup problem"),
                csv("nums = [2,7,11,15], target = 9"),
                csv("[0,1]"),
                csv("nums[0] + nums[1] equals 9"),
                csv("import java.util.*;\n\npublic class Main {\n  public static void main(String[] args) {\n  }\n}"),
                csv("def solve():\n    pass"),
                csv("#include <bits/stdc++.h>\nusing namespace std;\n\nint main() {\n  return 0;\n}"),
                csv("#include <stdio.h>\n\nint main() {\n  return 0;\n}"),
                csv("function solve(input) {\n  // TODO\n}")
        ));

        return header + "\n" + row + "\n";
    }

    private PracticeProblem processRow(CSVRecord record, Map<String, String> headerMap) {
        String title = getField(record, headerMap, "title");
        String difficulty = getField(record, headerMap, "difficulty").toUpperCase();
        String platform = getField(record, headerMap, "platform").toUpperCase();
        String problemUrl = getField(record, headerMap, "problem url");
        String description = getField(record, headerMap, "description");
        String tags = getField(record, headerMap, "tags");
        String constraints = getField(record, headerMap, "constraints");
        String sampleInput = getField(record, headerMap, "sample input");
        String expectedOutput = getField(record, headerMap, "expected output");
        String examplesSummary = getField(record, headerMap, "examples");

        String exampleInput = getField(record, headerMap, "example 1 input");
        String exampleOutput = getField(record, headerMap, "example 1 output");
        String exampleExplanation = getField(record, headerMap, "example 1 explanation");

        String starterJava = getField(record, headerMap, "starter code java");
        String starterPython = getField(record, headerMap, "starter code python");
        String starterCpp = getField(record, headerMap, "starter code cpp");
        String starterC = getField(record, headerMap, "starter code c");
        String starterJs = getField(record, headerMap, "starter code javascript");

        if (title.isBlank()) {
            throw new IllegalArgumentException("Title is required");
        }
        if (description.isBlank()) {
            throw new IllegalArgumentException("Description is required");
        }
        if (!VALID_DIFFICULTIES.contains(difficulty)) {
            throw new IllegalArgumentException("Difficulty must be EASY, MEDIUM, or HARD");
        }
        if (!VALID_PLATFORMS.contains(platform)) {
            throw new IllegalArgumentException("Platform must be LEETCODE, HACKERRANK, NEETCODE, or CUSTOM");
        }
        if (expectedOutput.isBlank()) {
            throw new IllegalArgumentException("Expected Output is required");
        }

        Map<String, String> starterCode = new LinkedHashMap<>();
        starterCode.put("java", starterJava);
        starterCode.put("python", starterPython);
        starterCode.put("cpp", starterCpp);
        starterCode.put("c", starterC);
        starterCode.put("javascript", starterJs);

        List<Map<String, String>> examples = new ArrayList<>();
        if (!exampleInput.isBlank() || !exampleOutput.isBlank() || !exampleExplanation.isBlank()) {
            Map<String, String> ex = new LinkedHashMap<>();
            ex.put("input", exampleInput);
            ex.put("output", exampleOutput);
            ex.put("explanation", exampleExplanation);
            examples.add(ex);
        }

        PracticeProblem problem = new PracticeProblem();
        problem.setTitle(title);
        problem.setDifficulty(PracticeProblem.Difficulty.valueOf(difficulty));
        problem.setPlatform(PracticeProblem.Platform.valueOf(platform));
        problem.setPlatformUrl(problemUrl.isBlank() ? null : problemUrl);
        problem.setDescription(description);
        problem.setTags(tags.isBlank() ? null : tags);
        problem.setConstraints(constraints.isBlank() ? null : constraints);
        problem.setSampleInput(sampleInput.isBlank() ? null : sampleInput);
        problem.setExpectedOutput(expectedOutput);
        problem.setCategory("practice");
        problem.setStarterCode(toJsonObject(starterCode));
        problem.setExamples(toExamplesJson(examplesSummary, examples));

        return problem;
    }

    private String toExamplesJson(String examplesSummary, List<Map<String, String>> examples) {
        if (examples.isEmpty() && examplesSummary.isBlank()) {
            return "[]";
        }

        StringBuilder builder = new StringBuilder("[");
        if (!examplesSummary.isBlank()) {
            builder.append("{\"input\":\"\",\"output\":\"\",\"explanation\":")
                    .append(jsonString(examplesSummary))
                    .append("}");
            if (!examples.isEmpty()) {
                builder.append(",");
            }
        }

        for (int i = 0; i < examples.size(); i++) {
            Map<String, String> ex = examples.get(i);
            builder.append("{\"input\":")
                    .append(jsonString(ex.get("input")))
                    .append(",\"output\":")
                    .append(jsonString(ex.get("output")))
                    .append(",\"explanation\":")
                    .append(jsonString(ex.get("explanation")))
                    .append("}");
            if (i < examples.size() - 1) {
                builder.append(",");
            }
        }
        builder.append("]");
        return builder.toString();
    }

    private String toJsonObject(Map<String, String> map) {
        StringBuilder builder = new StringBuilder("{");
        int idx = 0;
        for (Map.Entry<String, String> entry : map.entrySet()) {
            builder.append(jsonString(entry.getKey()))
                    .append(":")
                    .append(jsonString(entry.getValue()));
            if (idx < map.size() - 1) {
                builder.append(",");
            }
            idx++;
        }
        builder.append("}");
        return builder.toString();
    }

    private String getField(CSVRecord record, Map<String, String> headerMap, String logicalName) {
        String actualHeader = headerMap.get(logicalName);
        if (actualHeader == null) return "";
        try {
            String value = record.get(actualHeader);
            return value != null ? value.trim() : "";
        } catch (Exception ignored) {
            return "";
        }
    }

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

    private String jsonString(String value) {
        String safe = value == null ? "" : value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "");
        return "\"" + safe + "\"";
    }
}
