package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Question;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Service for parsing quiz questions from uploaded CSV files.
 *
 * Required CSV columns:
 *   Question, Code, Option 1, Option 2, Option 3, Option 4, Answer
 *
 * - "Question" (required): The question text.
 * - "Code" (optional): A code snippet associated with the question.
 * - "Option 1" through "Option 4" (required): The four answer choices.
 * - "Answer" (required): The correct option number (1-4) or letter (A-D).
 */
@Service
public class QuizUploadService {

    @Value("${quiz.upload.max-size-mb:50}")
    private int maxUploadSizeMb;

    private static final Set<String> REQUIRED_LOGICAL_HEADERS = Set.of(
            "question", "option 1", "option 2", "option 3", "option 4", "answer");

    private static final String LOGICAL_CODE = "code";
    private static final Pattern ANSWER_LETTER_PATTERN =
            Pattern.compile("^(?:OPTION\\s*)?\\(?\\s*([A-D])\\s*\\)?[\\)\\.\\-:]?$");

    /**
     * Validates the uploaded file: checks extension, emptiness, and size.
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
            throw new IllegalArgumentException(
                    "Unsupported file type: ." + ext + ". Only CSV files are supported.");
        }

        long maxBytes = (long) maxUploadSizeMb * 1024 * 1024;
        if (file.getSize() > maxBytes) {
            throw new IllegalArgumentException(
                    String.format("File size (%.1f MB) exceeds the maximum allowed limit of %d MB.",
                            file.getSize() / (1024.0 * 1024.0), maxUploadSizeMb));
        }
    }

    /**
     * Parses CSV file into a list of Question objects.
     * Validates that required column headers are present.
     */
    public List<Question> parseCSV(MultipartFile file) throws Exception {
        List<Question> questions = new ArrayList<>();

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

            Map<String, String> resolvedHeaders = resolveHeaders(parser.getHeaderNames());

            List<String> missingHeaders = REQUIRED_LOGICAL_HEADERS.stream()
                    .filter(h -> !resolvedHeaders.containsKey(h))
                    .sorted()
                    .toList();

            if (!missingHeaders.isEmpty()) {
                throw new IllegalArgumentException(
                        "CSV is missing required columns: " + String.join(", ", missingHeaders) +
                        ". Required columns are: Question, Code, Option 1, Option 2, Option 3, Option 4, Answer");
            }

            boolean hasCodeColumn = resolvedHeaders.containsKey(LOGICAL_CODE);

            int rowNum = 1;
            for (CSVRecord record : parser) {
                rowNum++;
                String questionText = record.get(resolvedHeaders.get("question")).trim();
                String option1 = record.get(resolvedHeaders.get("option 1")).trim();
                String option2 = record.get(resolvedHeaders.get("option 2")).trim();
                String option3 = record.get(resolvedHeaders.get("option 3")).trim();
                String option4 = record.get(resolvedHeaders.get("option 4")).trim();
                String answer = record.get(resolvedHeaders.get("answer")).trim();
                String code = hasCodeColumn ? record.get(resolvedHeaders.get(LOGICAL_CODE)).trim() : "";

                // Validate required fields
                if (questionText.isEmpty()) {
                    throw new IllegalArgumentException("Row " + rowNum + ": Question text is empty.");
                }
                if (option1.isEmpty() || option2.isEmpty() || option3.isEmpty() || option4.isEmpty()) {
                    throw new IllegalArgumentException("Row " + rowNum + ": All four options are required.");
                }
                if (answer.isEmpty()) {
                    throw new IllegalArgumentException("Row " + rowNum + ": Answer is missing.");
                }

                // Normalize answer to A-D
                String correctOption = normalizeAnswer(answer, rowNum, option1, option2, option3, option4);

                Question question = new Question();
                question.setQuestionText(questionText);
                question.setCode(code.isEmpty() ? null : code);
                question.setOptionA(stripOptionPrefix(option1));
                question.setOptionB(stripOptionPrefix(option2));
                question.setOptionC(stripOptionPrefix(option3));
                question.setOptionD(stripOptionPrefix(option4));
                question.setCorrectOption(correctOption);

                questions.add(question);
            }
        }

        if (questions.isEmpty()) {
            throw new IllegalArgumentException(
                    "The CSV file contains no data rows. Please add questions after the header row.");
        }

        return questions;
    }

    private Map<String, String> resolveHeaders(List<String> headerNames) {
        Map<String, String> normalizedToActual = new LinkedHashMap<>();
        for (String header : headerNames) {
            if (header != null && !header.isBlank()) {
                normalizedToActual.putIfAbsent(normalizeHeader(header), header);
            }
        }

        Map<String, String> resolved = new LinkedHashMap<>();
        resolvedHeader(resolved, normalizedToActual, "question", "question", "questions", "questiontext");
        resolvedHeader(resolved, normalizedToActual, "option 1", "option1", "options1", "option 1", "options 1", "a");
        resolvedHeader(resolved, normalizedToActual, "option 2", "option2", "options2", "option 2", "options 2", "b");
        resolvedHeader(resolved, normalizedToActual, "option 3", "option3", "options3", "option 3", "options 3", "c");
        resolvedHeader(resolved, normalizedToActual, "option 4", "option4", "options4", "option 4", "options 4", "d");
        resolvedHeader(resolved, normalizedToActual, "answer", "answer", "answers", "correctanswer", "correctoption");
        resolvedHeader(resolved, normalizedToActual, LOGICAL_CODE, "code", "codesnippet");
        return resolved;
    }

    private void resolvedHeader(Map<String, String> resolved,
                                Map<String, String> normalizedToActual,
                                String logicalName,
                                String... aliases) {
        for (String alias : aliases) {
            String actual = normalizedToActual.get(normalizeHeader(alias));
            if (actual != null) {
                resolved.put(logicalName, actual);
                return;
            }
        }
    }

    private String normalizeHeader(String header) {
        return header
                .replace("\uFEFF", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", "");
    }

    /**
     * Strips leading option prefixes like "A)", "A.", "(A)", "a -" from option text.
     */
    private String stripOptionPrefix(String option) {
        if (option == null) return option;
        return option.replaceFirst("^\\s*(?:\\([A-Da-d]\\)\\s*|[A-Da-d][\\)\\.:\\-]\\s+|[A-Da-d]\\s*-\\s+)", "").trim();
    }

    /**
     * Normalizes the answer value to a letter (A-D).
     * Accepts: 1-4, A-D (case-insensitive), "Option 1"-"Option 4"
     */
    private String normalizeAnswer(String answer, int rowNum,
                                   String option1, String option2, String option3, String option4) {
        String upper = answer.toUpperCase().trim();
        String compact = upper.replaceAll("\\s+", " ");

        // Direct letter match
        if (compact.matches("^[A-D]$")) {
            return compact;
        }

        // Letter with wrappers/prefixes like "Option A", "A)", "(B)"
        Matcher letterMatcher = ANSWER_LETTER_PATTERN.matcher(compact);
        if (letterMatcher.matches()) {
            return letterMatcher.group(1);
        }

        // Numeric match 1-4
        return switch (compact) {
            case "1", "OPTION 1" -> "A";
            case "2", "OPTION 2" -> "B";
            case "3", "OPTION 3" -> "C";
            case "4", "OPTION 4" -> "D";
            default -> mapAnswerTextToOption(answer, rowNum, option1, option2, option3, option4);
        };
    }

    private String mapAnswerTextToOption(String answer, int rowNum,
                                         String option1, String option2, String option3, String option4) {
        if (answer.equalsIgnoreCase(option1)) return "A";
        if (answer.equalsIgnoreCase(option2)) return "B";
        if (answer.equalsIgnoreCase(option3)) return "C";
        if (answer.equalsIgnoreCase(option4)) return "D";
        throw new IllegalArgumentException(
                "Row " + rowNum + ": Invalid answer '" + answer +
                "'. Expected 1-4, A-D, 'Option 1'-'Option 4', or exact option text.");
    }

    /**
     * Full pipeline: validate file and parse CSV into questions.
     */
    public List<Question> processUploadedFile(MultipartFile file) {
        validateFile(file);
        try {
            return parseCSV(file);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Failed to process uploaded CSV file: " + e.getMessage(), e);
        }
    }
}
