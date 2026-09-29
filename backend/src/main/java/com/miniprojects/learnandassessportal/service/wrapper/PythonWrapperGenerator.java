package com.miniprojects.learnandassessportal.service.wrapper;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import org.springframework.stereotype.Component;

@Component
public class PythonWrapperGenerator implements LanguageWrapperGenerator {

    @Override
    public String getLanguage() {
        return "python";
    }

    @Override
    public ValidationResult validate(PracticeProblem problem, String studentCode) {
        if (studentCode == null || studentCode.trim().isEmpty()) {
            return ValidationResult.fail("Source code cannot be empty.", "INVALID_SUBMISSION");
        }
        if (studentCode.getBytes().length > 65536) {
            return ValidationResult.fail("Source code exceeds maximum allowed size of 64 KB.", "INVALID_SUBMISSION");
        }
        return ValidationResult.ok();
    }

    @Override
    public WrappedSource wrap(PracticeProblem problem, String studentCode) {
        String methodName = problem.getMethodName() != null && !problem.getMethodName().isBlank()
                ? problem.getMethodName().trim()
                : "solve";

        String normalizedCode = studentCode.replace("\r\n", "\n").trim();
        int studentLineCount = normalizedCode.split("\n", -1).length;

        // If student wrote a full runnable script or problem has no methodName
        if (problem == null || problem.getMethodName() == null || problem.getMethodName().isBlank()
                || normalizedCode.contains("__main__")
                || (!normalizedCode.contains("def " + methodName) && (normalizedCode.contains("print(") || normalizedCode.contains("input(")))) {
            return WrappedSource.builder()
                    .sourceCode(normalizedCode)
                    .studentLineOffset(0)
                    .studentLineCount(studentLineCount)
                    .fileName("solution.py")
                    .language("python")
                    .build();
        }

        StringBuilder header = new StringBuilder();
        header.append("import sys\nimport json\nimport math\n\n");
        header.append("class Solution:\n");
        header.append("    def ").append(methodName).append("(self, *args):\n");

        int studentLineOffset = header.toString().split("\n", -1).length - 1;

        StringBuilder body = new StringBuilder();
        String[] lines = normalizedCode.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            body.append("        ").append(lines[i]);
            if (i < lines.length - 1) body.append("\n");
        }

        StringBuilder footer = new StringBuilder();
        footer.append("\n\nif __name__ == '__main__':\n");
        footer.append("    raw = sys.stdin.read().strip()\n");
        footer.append("    if raw:\n");
        footer.append("        try:\n");
        footer.append("            parsed = json.loads(raw)\n");
        footer.append("            res = getattr(Solution(), '").append(methodName).append("')(parsed)\n");
        footer.append("            print(json.dumps(res) if isinstance(res, (list, dict)) else res)\n");
        footer.append("        except Exception:\n");
        footer.append("            res = getattr(Solution(), '").append(methodName).append("')(raw)\n");
        footer.append("            print(res)\n");

        return WrappedSource.builder()
                .sourceCode(header.toString() + body.toString() + footer.toString())
                .studentLineOffset(studentLineOffset)
                .studentLineCount(studentLineCount)
                .fileName("solution.py")
                .language("python")
                .build();
    }
}
