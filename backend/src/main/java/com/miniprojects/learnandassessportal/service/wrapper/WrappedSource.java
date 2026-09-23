package com.miniprojects.learnandassessportal.service.wrapper;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WrappedSource {
    private String sourceCode;
    private int studentLineOffset;
    private int studentLineCount;
    private String fileName;
    private String language;

    private static final Pattern JAVA_ERROR_PATTERN = Pattern.compile(
            "(?:[\\w./\\\\-]+/)?(\\w+\\.java):(\\d+)(?::(\\d+))?:\\s*(?:error:\\s*)?(.*)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern GENERIC_LINE_PATTERN = Pattern.compile(
            "(?:line\\s+|:)(\\d+)(?::(\\d+))?",
            Pattern.CASE_INSENSITIVE
    );

    /**
     * Translates compiler errors containing internal generated file line numbers
     * back to the corresponding student code line numbers.
     */
    public String mapCompilerError(String rawError) {
        if (rawError == null || rawError.isBlank()) {
            return "Compilation failed.";
        }

        // Clean out sandbox isolate paths
        String cleaned = rawError.replaceAll("/var/local/lib/isolate/\\d+/", "")
                .replaceAll("/tmp/[\\w-]+/", "")
                .replaceAll("EmbeddedMain", "Main")
                .trim();

        String[] lines = cleaned.split("\\r?\\n");
        StringBuilder mapped = new StringBuilder();

        for (String line : lines) {
            Matcher m = JAVA_ERROR_PATTERN.matcher(line);
            if (m.find()) {
                try {
                    int genLine = Integer.parseInt(m.group(2));
                    String msg = m.group(4);

                    int studentLine = genLine - studentLineOffset;
                    if (studentLine >= 1 && studentLine <= studentLineCount + 1) {
                        mapped.append("Line ").append(studentLine).append(": ").append(msg).append("\n");
                        continue;
                    } else if (genLine <= studentLineOffset) {
                        // Error in imports / signature header
                        mapped.append("Declaration Error: ").append(msg).append("\n");
                        continue;
                    } else {
                        // After student code
                        mapped.append("Error: ").append(msg).append("\n");
                        continue;
                    }
                } catch (Exception ignored) {
                }
            }
            String cleanedLine = line.replaceAll("[\\w./\\\\-]+/(\\w+\\.java)", "$1")
                    .replaceAll("\\bMain\\.java:?", "")
                    .replaceAll("\\bclass Main\\b", "class Solution")
                    .trim();
            if (!cleanedLine.isEmpty()) {
                mapped.append(cleanedLine).append("\n");
            }
        }

        return mapped.toString().trim();
    }
}
