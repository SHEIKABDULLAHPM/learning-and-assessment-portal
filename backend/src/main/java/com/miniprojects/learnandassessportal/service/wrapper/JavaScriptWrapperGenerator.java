package com.miniprojects.learnandassessportal.service.wrapper;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import org.springframework.stereotype.Component;

@Component
public class JavaScriptWrapperGenerator implements LanguageWrapperGenerator {

    @Override
    public String getLanguage() {
        return "javascript";
    }

    @Override
    public ValidationResult validate(PracticeProblem problem, String studentCode) {
        if (studentCode == null || studentCode.trim().isEmpty()) {
            return ValidationResult.fail("Source code cannot be empty.", "INVALID_SUBMISSION");
        }
        if (studentCode.getBytes().length > 65536) {
            return ValidationResult.fail("Source code exceeds maximum allowed size of 64 KB.", "INVALID_SUBMISSION");
        }
        return CodeDelimiterValidator.validate(studentCode);
    }

    @Override
    public WrappedSource wrap(PracticeProblem problem, String studentCode) {
        String methodName = problem.getMethodName() != null && !problem.getMethodName().isBlank()
                ? problem.getMethodName().trim()
                : "solve";

        String normalizedCode = studentCode.replace("\r\n", "\n").trim();
        int studentLineCount = normalizedCode.split("\n", -1).length;

        // If the student wrote a full runnable script or problem has no methodName
        if (problem == null || problem.getMethodName() == null || problem.getMethodName().isBlank()
                || (!normalizedCode.contains("function " + methodName) && (normalizedCode.contains("console.log") || normalizedCode.contains("readline") || normalizedCode.contains("process.stdin") || normalizedCode.contains("require(")))) {
            return WrappedSource.builder()
                    .sourceCode(normalizedCode)
                    .studentLineOffset(0)
                    .studentLineCount(studentLineCount)
                    .fileName("solution.js")
                    .language("javascript")
                    .build();
        }

        StringBuilder header = new StringBuilder();
        header.append("const fs = require('fs');\n\n");
        header.append("function ").append(methodName).append("(input) {\n");

        int studentLineOffset = header.toString().split("\n", -1).length - 1;

        StringBuilder body = new StringBuilder();
        String[] lines = normalizedCode.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            body.append("    ").append(lines[i]);
            if (i < lines.length - 1) body.append("\n");
        }

        StringBuilder footer = new StringBuilder();
        footer.append("\n}\n\n");
        footer.append("const raw = fs.readFileSync(0, 'utf-8').trim();\n");
        footer.append("if (raw) {\n");
        footer.append("    try { console.log(").append(methodName).append("(JSON.parse(raw))); } catch(e) { console.log(").append(methodName).append("(raw)); }\n");
        footer.append("}\n");

        return WrappedSource.builder()
                .sourceCode(header.toString() + body.toString() + footer.toString())
                .studentLineOffset(studentLineOffset)
                .studentLineCount(studentLineCount)
                .fileName("solution.js")
                .language("javascript")
                .build();
    }
}
