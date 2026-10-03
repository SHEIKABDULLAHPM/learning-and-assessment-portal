package com.miniprojects.learnandassessportal.service.wrapper;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import org.springframework.stereotype.Component;

@Component
public class CppWrapperGenerator implements LanguageWrapperGenerator {

    @Override
    public String getLanguage() {
        return "cpp";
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

        String returnType = problem.getReturnType() != null && !problem.getReturnType().isBlank()
                ? problem.getReturnType().trim()
                : "int";

        String parameterDef = problem.getParameterDef() != null && !problem.getParameterDef().isBlank()
                ? problem.getParameterDef().trim()
                : "vector<int>& nums";

        String normalizedCode = studentCode.replace("\r\n", "\n").trim();
        int studentLineCount = normalizedCode.split("\n", -1).length;

        // If the student wrote a full runnable C++ program with a main() function, execute it directly
        if (normalizedCode.contains("main(") || normalizedCode.contains("main (")) {
            return WrappedSource.builder()
                    .sourceCode(normalizedCode)
                    .studentLineOffset(0)
                    .studentLineCount(studentLineCount)
                    .fileName("solution.cpp")
                    .language("cpp")
                    .build();
        }

        StringBuilder header = new StringBuilder();
        header.append("#include <iostream>\n");
        header.append("#include <vector>\n");
        header.append("#include <string>\n");
        header.append("#include <algorithm>\n");
        header.append("using namespace std;\n\n");
        header.append("class Solution {\n");
        header.append("public:\n");
        header.append("    ").append(returnType).append(" ").append(methodName).append("(").append(parameterDef).append(") {\n");

        int studentLineOffset = header.toString().split("\n", -1).length - 1;

        StringBuilder body = new StringBuilder();
        String[] lines = normalizedCode.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            body.append("        ").append(lines[i]);
            if (i < lines.length - 1) body.append("\n");
        }

        StringBuilder footer = new StringBuilder();
        footer.append("\n    }\n");
        footer.append("};\n\n");
        footer.append("int main() {\n");
        footer.append("    // Driver execution placeholder\n");
        footer.append("    return 0;\n");
        footer.append("}\n");

        return WrappedSource.builder()
                .sourceCode(header.toString() + body.toString() + footer.toString())
                .studentLineOffset(studentLineOffset)
                .studentLineCount(studentLineCount)
                .fileName("solution.cpp")
                .language("cpp")
                .build();
    }
}
