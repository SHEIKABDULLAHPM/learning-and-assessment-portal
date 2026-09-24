package com.miniprojects.learnandassessportal.service.wrapper;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

@Component
public class JavaWrapperGenerator implements LanguageWrapperGenerator {

    private static final Pattern MAIN_METHOD_PATTERN = Pattern.compile("\\b(?:public\\s+)?static\\s+void\\s+main\\s*\\(");
    private static final Pattern PUBLIC_CLASS_PATTERN = Pattern.compile("\\bpublic\\s+class\\s+([A-Za-z0-9_$]+)");
    private static final Pattern CLASS_PATTERN = Pattern.compile("\\bclass\\s+([A-Za-z0-9_$]+)");
    private static final Pattern PACKAGE_PATTERN = Pattern.compile("^\\s*package\\s+[^;]+;\\s*", Pattern.MULTILINE);

    @Override
    public String getLanguage() {
        return "java";
    }

    @Override
    public ValidationResult validate(PracticeProblem problem, String studentCode) {
        if (studentCode == null || studentCode.trim().isEmpty()) {
            return ValidationResult.fail("Source code cannot be empty.", "INVALID_SUBMISSION");
        }

        if (studentCode.getBytes().length > 65536) {
            return ValidationResult.fail("Source code exceeds maximum allowed size of 64 KB.", "INVALID_SUBMISSION");
        }

        // Method-body problems expect only the method body. Reject accidental wrapper
        // declarations (full method signature, class Solution, class Main) so submissions
        // are never silently double-wrapped. Full runnable programs remain supported for
        // problems declared without a methodName.
        if (problem != null && problem.getMethodName() != null && !problem.getMethodName().isBlank()) {
            String methodName = problem.getMethodName().trim();
            String body = studentCode.trim();

            // Accidental surrounding "class Solution { ... }" wrapper
            if (Pattern.compile("(?m)^\\s*(?:public\\s+)?class\\s+Solution\\s*\\{").matcher(body).find()) {
                return ValidationResult.fail(
                        "Unexpected class declaration detected. Submit only the method body, not a surrounding 'class Solution' wrapper.",
                        "INVALID_SUBMISSION");
            }

            // Accidental full "class Main" runnable program with main()
            if (Pattern.compile("(?m)^\\s*(?:public\\s+)?class\\s+Main\\b").matcher(body).find()) {
                return ValidationResult.fail(
                        "Unexpected class declaration detected. Submit only the method body for '" + methodName
                                + "', not a full 'class Main' program.",
                        "INVALID_SUBMISSION");
            }

            // Accidental full method declaration covering the expected method name
            Pattern methodDeclaration = Pattern.compile(
                    "(?m)^\\s*(?:public\\s+|private\\s+|protected\\s+)?(?:static\\s+)?(?:final\\s+)?"
                            + "[\\w$<>\\[\\]]+\\s+" + Pattern.quote(methodName) + "\\s*\\([^;{}]*\\)\\s*\\{");
            if (methodDeclaration.matcher(body).find()) {
                return ValidationResult.fail(
                        "Full method declaration detected. Only the method body is required, not the entire '"
                                + methodName + "(...)' signature.",
                        "INVALID_SUBMISSION");
            }
        }

        // Delimiter balance check (lexical scanner ignoring comments and string/char literals)
        ValidationResult delimiterResult = CodeDelimiterValidator.validate(studentCode);
        if (!delimiterResult.isValid()) {
            return delimiterResult;
        }

        return ValidationResult.ok();
    }

    @Override
    public WrappedSource wrap(PracticeProblem problem, String studentCode) {
        String normalizedStudentCode = studentCode.replace("\r\n", "\n").trim();
        int studentLineCount = normalizedStudentCode.split("\n", -1).length;

        // Check if student wrote a full runnable Java program with a main method
        if (MAIN_METHOD_PATTERN.matcher(normalizedStudentCode).find()) {
            String runnableCode = prepareRunnableJavaProgram(normalizedStudentCode);
            return WrappedSource.builder()
                    .sourceCode(runnableCode)
                    .studentLineOffset(0)
                    .studentLineCount(studentLineCount)
                    .fileName("Main.java")
                    .language("java")
                    .build();
        }

        // Fallback to auto-wrapper for method-body submissions (backward compatibility)
        String methodName = problem.getMethodName() != null && !problem.getMethodName().isBlank()
                ? problem.getMethodName().trim()
                : "solve";

        String returnType = problem.getReturnType() != null && !problem.getReturnType().isBlank()
                ? problem.getReturnType().trim()
                : "void";

        String parameterDef = problem.getParameterDef() != null && !problem.getParameterDef().isBlank()
                ? problem.getParameterDef().trim()
                : "";

        // Build header
        StringBuilder header = new StringBuilder();
        header.append("// Auto-generated execution sandbox wrapper\n");
        header.append("import java.util.*;\n");
        header.append("import java.io.*;\n");
        header.append("import java.math.*;\n\n");
        header.append("class Solution {\n");
        header.append("    public ").append(returnType).append(" ").append(methodName).append("(").append(parameterDef).append(") {\n");

        int studentLineOffset = header.toString().split("\n", -1).length - 1;

        // Indent student code lines with 8 spaces
        StringBuilder body = new StringBuilder();
        String[] studentLines = normalizedStudentCode.split("\n", -1);
        for (int i = 0; i < studentLines.length; i++) {
            body.append("        ").append(studentLines[i]);
            if (i < studentLines.length - 1) {
                body.append("\n");
            }
        }

        // Build footer with driver class Main
        StringBuilder footer = new StringBuilder();
        footer.append("\n    }\n");
        footer.append("}\n\n");
        footer.append(generateDriverCode(methodName, returnType, parameterDef));

        String fullSource = header.toString() + body.toString() + footer.toString();

        return WrappedSource.builder()
                .sourceCode(fullSource)
                .studentLineOffset(studentLineOffset)
                .studentLineCount(studentLineCount)
                .fileName("Main.java")
                .language("java")
                .build();
    }

    /**
     * Prepares full runnable Java code for Judge0 execution.
     * 1. Strips any package declarations (Judge0 compiles files in default package).
     * 2. Ensures the entry point class is declared as `public class Main` so javac Main.java succeeds.
     */
    public static String prepareRunnableJavaProgram(String source) {
        if (source == null) return "";
        // Strip package declaration
        String cleaned = PACKAGE_PATTERN.matcher(source).replaceAll("");

        // If public class <Name> exists and is not Main, rename to public class Main
        java.util.regex.Matcher pubMatcher = PUBLIC_CLASS_PATTERN.matcher(cleaned);
        if (pubMatcher.find()) {
            String className = pubMatcher.group(1);
            if (!"Main".equals(className)) {
                return pubMatcher.replaceFirst("public class Main");
            }
            return cleaned;
        }

        // If class Main already exists (without public), make it public class Main
        if (Pattern.compile("\\bclass\\s+Main\\b").matcher(cleaned).find()) {
            return cleaned.replaceFirst("\\bclass\\s+Main\\b", "public class Main");
        }

        // If class <Name> exists (e.g. class Solution), make it public class Main
        java.util.regex.Matcher classMatcher = CLASS_PATTERN.matcher(cleaned);
        if (classMatcher.find()) {
            return classMatcher.replaceFirst("public class Main");
        }

        return cleaned;
    }

    private String generateDriverCode(String methodName, String returnType, String parameterDef) {
        StringBuilder sb = new StringBuilder();
        sb.append("public class Main {\n");
        sb.append("    public static void main(String[] args) throws Exception {\n");
        sb.append("        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));\n");
        sb.append("        StringBuilder allInput = new StringBuilder();\n");
        sb.append("        String line;\n");
        sb.append("        while ((line = reader.readLine()) != null) {\n");
        sb.append("            allInput.append(line).append(\"\\n\");\n");
        sb.append("        }\n");
        sb.append("        String raw = allInput.toString().trim();\n");
        sb.append("        if (raw.isEmpty()) return;\n\n");
        sb.append("        Solution solution = new Solution();\n");

        sb.append(generateInvocation("solution." + methodName, returnType, parameterDef));

        sb.append("    }\n\n");
        sb.append(generateHelperMethods());
        sb.append("}\n");
        return sb.toString();
    }

    private String generateInvocation(String methodCallPrefix, String returnType, String parameterDef) {
        String cleanParams = parameterDef != null ? parameterDef.trim() : "";
        boolean isVoid = "void".equalsIgnoreCase(returnType != null ? returnType.trim() : "");
        StringBuilder sb = new StringBuilder();

        // 1. Single int[] parameter: e.g. "int[] arr" or "int[] nums"
        if (cleanParams.matches("int\\[\\]\\s+\\w+")) {
            sb.append("        int[] p0 = parseIntArray(raw);\n");
            if (isVoid) {
                sb.append("        ").append(methodCallPrefix).append("(p0);\n");
                sb.append("        printResult(p0);\n");
            } else {
                sb.append("        Object result = ").append(methodCallPrefix).append("(p0);\n");
                sb.append("        printResult(result);\n");
            }
            return sb.toString();
        }

        // 2. Single char[] parameter: e.g. "char[] s"
        if (cleanParams.matches("char\\[\\]\\s+\\w+")) {
            sb.append("        char[] p0 = parseCharArray(raw);\n");
            if (isVoid) {
                sb.append("        ").append(methodCallPrefix).append("(p0);\n");
                sb.append("        printResult(p0);\n");
            } else {
                sb.append("        Object result = ").append(methodCallPrefix).append("(p0);\n");
                sb.append("        printResult(result);\n");
            }
            return sb.toString();
        }

        // 3. Single String[] parameter: e.g. "String[] words"
        if (cleanParams.matches("String\\[\\]\\s+\\w+")) {
            sb.append("        String[] p0 = parseStringArray(raw);\n");
            if (isVoid) {
                sb.append("        ").append(methodCallPrefix).append("(p0);\n");
                sb.append("        printResult(p0);\n");
            } else {
                sb.append("        Object result = ").append(methodCallPrefix).append("(p0);\n");
                sb.append("        printResult(result);\n");
            }
            return sb.toString();
        }

        // 4. Single String parameter: e.g. "String s"
        if (cleanParams.matches("String\\s+\\w+")) {
            sb.append("        String p0 = parseString(raw);\n");
            sb.append("        Object result = ").append(methodCallPrefix).append("(p0);\n");
            sb.append("        printResult(result);\n");
            return sb.toString();
        }

        // 5. Single int parameter: e.g. "int n" or "int x"
        if (cleanParams.matches("int\\s+\\w+")) {
            sb.append("        int p0 = Integer.parseInt(raw.trim().split(\"\\\\s+\")[0]);\n");
            sb.append("        Object result = ").append(methodCallPrefix).append("(p0);\n");
            sb.append("        printResult(result);\n");
            return sb.toString();
        }

        // 6. Single long parameter: e.g. "long n"
        if (cleanParams.matches("long\\s+\\w+")) {
            sb.append("        long p0 = Long.parseLong(raw.trim().split(\"\\\\s+\")[0]);\n");
            sb.append("        Object result = ").append(methodCallPrefix).append("(p0);\n");
            sb.append("        printResult(result);\n");
            return sb.toString();
        }

        // 7. Single double parameter: e.g. "double x"
        if (cleanParams.matches("double\\s+\\w+")) {
            sb.append("        double p0 = Double.parseDouble(raw.trim().split(\"\\\\s+\")[0]);\n");
            sb.append("        Object result = ").append(methodCallPrefix).append("(p0);\n");
            sb.append("        printResult(result);\n");
            return sb.toString();
        }

        // 8. Single boolean parameter: e.g. "boolean b"
        if (cleanParams.matches("boolean\\s+\\w+")) {
            sb.append("        boolean p0 = Boolean.parseBoolean(raw.trim().split(\"\\\\s+\")[0]);\n");
            sb.append("        Object result = ").append(methodCallPrefix).append("(p0);\n");
            sb.append("        printResult(result);\n");
            return sb.toString();
        }

        // 9. Single char parameter: e.g. "char c"
        if (cleanParams.matches("char\\s+\\w+")) {
            sb.append("        char p0 = parseString(raw).charAt(0);\n");
            sb.append("        Object result = ").append(methodCallPrefix).append("(p0);\n");
            sb.append("        printResult(result);\n");
            return sb.toString();
        }

        // 10. Array + int: "int[] nums, int target" or "int[] arr, int k"
        if (cleanParams.matches("int\\[\\]\\s+\\w+\\s*,\\s*int\\s+\\w+")) {
            sb.append("        String[] lines = raw.split(\"\\r?\\n\");\n");
            sb.append("        int[] p0;\n");
            sb.append("        int p1;\n");
            sb.append("        if (lines.length >= 2) {\n");
            sb.append("            p0 = parseIntArray(lines[0]);\n");
            sb.append("            p1 = Integer.parseInt(lines[lines.length - 1].trim());\n");
            sb.append("        } else if (raw.contains(\"]\")) {\n");
            sb.append("            int splitIdx = raw.indexOf(\"]\");\n");
            sb.append("            p0 = parseIntArray(raw.substring(0, splitIdx + 1));\n");
            sb.append("            String rest = raw.substring(splitIdx + 1).replace(\",\", \"\").trim();\n");
            sb.append("            p1 = Integer.parseInt(rest);\n");
            sb.append("        } else {\n");
            sb.append("            String[] tokens = raw.trim().split(\"[,\\\\s]+\");\n");
            sb.append("            p1 = Integer.parseInt(tokens[tokens.length - 1]);\n");
            sb.append("            p0 = new int[tokens.length - 1];\n");
            sb.append("            for (int i = 0; i < tokens.length - 1; i++) p0[i] = Integer.parseInt(tokens[i]);\n");
            sb.append("        }\n");
            if (isVoid) {
                sb.append("        ").append(methodCallPrefix).append("(p0, p1);\n");
                sb.append("        printResult(p0);\n");
            } else {
                sb.append("        Object result = ").append(methodCallPrefix).append("(p0, p1);\n");
                sb.append("        printResult(result);\n");
            }
            return sb.toString();
        }

        // 11. Two ints: "int a, int b"
        if (cleanParams.matches("int\\s+\\w+\\s*,\\s*int\\s+\\w+")) {
            sb.append("        String[] tokens = raw.trim().split(\"[,\\\\s]+\");\n");
            sb.append("        int p0 = Integer.parseInt(tokens[0]);\n");
            sb.append("        int p1 = Integer.parseInt(tokens[1]);\n");
            sb.append("        Object result = ").append(methodCallPrefix).append("(p0, p1);\n");
            sb.append("        printResult(result);\n");
            return sb.toString();
        }

        // 12. String + int: "String s, int k"
        if (cleanParams.matches("String\\s+\\w+\\s*,\\s*int\\s+\\w+")) {
            sb.append("        String[] lines = raw.split(\"\\r?\\n\");\n");
            sb.append("        String p0 = lines.length >= 2 ? parseString(lines[0]) : parseString(raw);\n");
            sb.append("        int p1 = lines.length >= 2 ? Integer.parseInt(lines[1].trim()) : 0;\n");
            sb.append("        Object result = ").append(methodCallPrefix).append("(p0, p1);\n");
            sb.append("        printResult(result);\n");
            return sb.toString();
        }

        // 13. Two Strings: "String s, String t"
        if (cleanParams.matches("String\\s+\\w+\\s*,\\s*String\\s+\\w+")) {
            sb.append("        String[] lines = raw.split(\"\\r?\\n\");\n");
            sb.append("        String p0 = lines.length >= 1 ? parseString(lines[0]) : \"\";\n");
            sb.append("        String p1 = lines.length >= 2 ? parseString(lines[1]) : \"\";\n");
            sb.append("        Object result = ").append(methodCallPrefix).append("(p0, p1);\n");
            sb.append("        printResult(result);\n");
            return sb.toString();
        }

        // 14. Two int arrays: "int[] nums1, int[] nums2"
        if (cleanParams.matches("int\\[\\]\\s+\\w+\\s*,\\s*int\\[\\]\\s+\\w+")) {
            sb.append("        String[] lines = raw.split(\"\\r?\\n\");\n");
            sb.append("        int[] p0 = lines.length >= 1 ? parseIntArray(lines[0]) : new int[0];\n");
            sb.append("        int[] p1 = lines.length >= 2 ? parseIntArray(lines[1]) : new int[0];\n");
            sb.append("        Object result = ").append(methodCallPrefix).append("(p0, p1);\n");
            sb.append("        printResult(result);\n");
            return sb.toString();
        }

        // 15. Generic fallback: try int[] first, else pass raw string
        sb.append("        try {\n");
        sb.append("            int[] arr = parseIntArray(raw);\n");
        sb.append("            Object result = ").append(methodCallPrefix).append("(arr);\n");
        sb.append("            printResult(result);\n");
        sb.append("        } catch (Throwable t) {\n");
        sb.append("            Object result = ").append(methodCallPrefix).append("(parseString(raw));\n");
        sb.append("            printResult(result);\n");
        sb.append("        }\n");
        return sb.toString();
    }

    private String generateHelperMethods() {
        return "    private static int[] parseIntArray(String s) {\n"
                + "        if (s == null) return new int[0];\n"
                + "        s = s.trim();\n"
                + "        if (s.isEmpty()) return new int[0];\n"
                + "        if (s.startsWith(\"[\") && s.endsWith(\"]\")) {\n"
                + "            s = s.substring(1, s.length() - 1).trim();\n"
                + "        }\n"
                + "        if (s.isEmpty()) return new int[0];\n"
                + "        String[] parts = s.split(\"[,\\\\s]+\");\n"
                + "        List<Integer> list = new ArrayList<>();\n"
                + "        for (String p : parts) {\n"
                + "            p = p.trim();\n"
                + "            if (!p.isEmpty()) {\n"
                + "                try { list.add(Integer.parseInt(p)); } catch (Exception ignored) {}\n"
                + "            }\n"
                + "        }\n"
                + "        int[] res = new int[list.size()];\n"
                + "        for (int i = 0; i < list.size(); i++) res[i] = list.get(i);\n"
                + "        return res;\n"
                + "    }\n\n"
                + "    private static String[] parseStringArray(String s) {\n"
                + "        if (s == null) return new String[0];\n"
                + "        s = s.trim();\n"
                + "        if (s.isEmpty()) return new String[0];\n"
                + "        if (s.startsWith(\"[\") && s.endsWith(\"]\")) {\n"
                + "            s = s.substring(1, s.length() - 1).trim();\n"
                + "        }\n"
                + "        if (s.isEmpty()) return new String[0];\n"
                + "        String[] parts = s.split(\"[,\\\\s]+\");\n"
                + "        List<String> list = new ArrayList<>();\n"
                + "        for (String p : parts) {\n"
                + "            p = p.trim();\n"
                + "            if (!p.isEmpty()) {\n"
                + "                if (p.startsWith(\"\\\"\") && p.endsWith(\"\\\"\") && p.length() >= 2) {\n"
                + "                    p = p.substring(1, p.length() - 1);\n"
                + "                }\n"
                + "                list.add(p);\n"
                + "            }\n"
                + "        }\n"
                + "        return list.toArray(new String[0]);\n"
                + "    }\n\n"
                + "    private static char[] parseCharArray(String s) {\n"
                + "        if (s == null) return new char[0];\n"
                + "        s = s.trim();\n"
                + "        if (s.startsWith(\"[\") && s.endsWith(\"]\")) {\n"
                + "            s = s.substring(1, s.length() - 1).trim();\n"
                + "            String[] parts = s.split(\"[,\\\\s]+\");\n"
                + "            StringBuilder sb = new StringBuilder();\n"
                + "            for (String p : parts) {\n"
                + "                p = p.trim().replace(\"'\", \"\").replace(\"\\\"\", \"\");\n"
                + "                if (!p.isEmpty()) sb.append(p);\n"
                + "            }\n"
                + "            return sb.toString().toCharArray();\n"
                + "        }\n"
                + "        if (s.startsWith(\"\\\"\") && s.endsWith(\"\\\"\") && s.length() >= 2) {\n"
                + "            return s.substring(1, s.length() - 1).toCharArray();\n"
                + "        }\n"
                + "        return s.toCharArray();\n"
                + "    }\n\n"
                + "    private static String parseString(String s) {\n"
                + "        if (s == null) return \"\";\n"
                + "        s = s.trim();\n"
                + "        if (s.startsWith(\"\\\"\") && s.endsWith(\"\\\"\") && s.length() >= 2) {\n"
                + "            return s.substring(1, s.length() - 1);\n"
                + "        }\n"
                + "        return s;\n"
                + "    }\n\n"
                + "    private static void printResult(Object res) {\n"
                + "        if (res == null) return;\n"
                + "        if (res instanceof int[]) {\n"
                + "            System.out.println(Arrays.toString((int[]) res));\n"
                + "        } else if (res instanceof long[]) {\n"
                + "            System.out.println(Arrays.toString((long[]) res));\n"
                + "        } else if (res instanceof double[]) {\n"
                + "            System.out.println(Arrays.toString((double[]) res));\n"
                + "        } else if (res instanceof boolean[]) {\n"
                + "            System.out.println(Arrays.toString((boolean[]) res));\n"
                + "        } else if (res instanceof char[]) {\n"
                + "            System.out.println(Arrays.toString((char[]) res));\n"
                + "        } else if (res instanceof Object[]) {\n"
                + "            System.out.println(Arrays.deepToString((Object[]) res));\n"
                + "        } else if (res instanceof Boolean) {\n"
                + "            System.out.println(((Boolean) res) ? \"true\" : \"false\");\n"
                + "        } else {\n"
                + "            System.out.println(res.toString().trim());\n"
                + "        }\n"
                + "    }\n";
    }
}
