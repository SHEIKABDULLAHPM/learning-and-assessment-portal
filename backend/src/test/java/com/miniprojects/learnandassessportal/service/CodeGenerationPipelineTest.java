package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import com.miniprojects.learnandassessportal.service.wrapper.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class CodeGenerationPipelineTest {

    private CodeGenerationPipeline pipeline;
    private PracticeProblem findMaxProblem;
    private PracticeProblem twoSumProblem;
    private PracticeProblem reverseStringProblem;

    @BeforeEach
    public void setup() {
        JavaWrapperGenerator javaGen = new JavaWrapperGenerator();
        PythonWrapperGenerator pyGen = new PythonWrapperGenerator();
        CWrapperGenerator cGen = new CWrapperGenerator();
        CppWrapperGenerator cppGen = new CppWrapperGenerator();
        JavaScriptWrapperGenerator jsGen = new JavaScriptWrapperGenerator();

        pipeline = new CodeGenerationPipeline(
                List.of(javaGen, pyGen, cGen, cppGen, jsGen),
                javaGen
        );

        findMaxProblem = PracticeProblem.builder()
                .problemId(1L)
                .title("Find Maximum in Array")
                .methodName("findMaximum")
                .returnType("int")
                .parameterDef("int[] arr")
                .build();

        twoSumProblem = PracticeProblem.builder()
                .problemId(2L)
                .title("Two Sum")
                .methodName("twoSum")
                .returnType("int[]")
                .parameterDef("int[] nums, int target")
                .build();

        reverseStringProblem = PracticeProblem.builder()
                .problemId(3L)
                .title("Reverse String")
                .methodName("reverseString")
                .returnType("String")
                .parameterDef("String s")
                .build();
    }

    // ─── Requirement 27: IMPORTANT REGRESSION TEST ───

    @Test
    @DisplayName("Req 27: findMaximum method body regression test compiles and wraps properly")
    public void testRegressionFindMaximum() {
        String code = "int max = arr[0];\n"
                + "\n"
                + "for (int i = 1; i < arr.length; i++) {\n"
                + "    if (arr[i] > max) {\n"
                + "        max = arr[i];\n"
                + "    }\n"
                + "}\n"
                + "\n"
                + "return max;";

        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertTrue(val.isValid(), "Validation should pass: " + val.getErrorMessage());

        WrappedSource wrapped = pipeline.wrap(findMaxProblem, code, "java");
        assertNotNull(wrapped);
        String src = wrapped.getSourceCode();

        // Verify method signature is present
        assertTrue(src.contains("public int findMaximum(int[] arr) {"));
        // Verify class Solution is present
        assertTrue(src.contains("class Solution {"));
        // Verify driver class Main is present
        assertTrue(src.contains("public class Main {"));
        // Verify invocation is present
        assertTrue(src.contains("solution.findMaximum("));
        // Verify delimiters in generated source are 100% balanced
        assertTrue(CodeDelimiterValidator.validate(src).isValid());
    }

    // ─── A. Simple variable ───

    @Test
    @DisplayName("A. Simple variable assignment")
    public void testSimpleVariable() {
        String code = "int x = 42;\nreturn x;";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertTrue(val.isValid());

        WrappedSource wrapped = pipeline.wrap(findMaxProblem, code, "java");
        assertTrue(wrapped.getSourceCode().contains("int x = 42;"));
    }

    // ─── B. If/else ───

    @Test
    @DisplayName("B. if/else statement")
    public void testIfElse() {
        String code = "if (arr.length == 0) {\n    return 0;\n} else {\n    return arr[0];\n}";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertTrue(val.isValid());

        WrappedSource wrapped = pipeline.wrap(findMaxProblem, code, "java");
        assertTrue(CodeDelimiterValidator.validate(wrapped.getSourceCode()).isValid());
    }

    // ─── C. For loop ───

    @Test
    @DisplayName("C. For loop")
    public void testForLoop() {
        String code = "int sum = 0;\nfor (int i = 0; i < arr.length; i++) {\n    sum += arr[i];\n}\nreturn sum;";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertTrue(val.isValid());
    }

    // ─── D. While loop ───

    @Test
    @DisplayName("D. While loop")
    public void testWhileLoop() {
        String code = "int i = 0;\nwhile (i < arr.length) {\n    i++;\n}\nreturn i;";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertTrue(val.isValid());
    }

    // ─── E. Nested loops ───

    @Test
    @DisplayName("E. Nested loops (e.g. Two Sum)")
    public void testNestedLoops() {
        String code = "for (int i = 0; i < nums.length; i++) {\n"
                + "    for (int j = i + 1; j < nums.length; j++) {\n"
                + "        if (nums[i] + nums[j] == target) {\n"
                + "            return new int[]{i, j};\n"
                + "        }\n"
                + "    }\n"
                + "}\n"
                + "return new int[0];";

        ValidationResult val = pipeline.validate(twoSumProblem, code, "java");
        assertTrue(val.isValid());

        WrappedSource wrapped = pipeline.wrap(twoSumProblem, code, "java");
        assertTrue(CodeDelimiterValidator.validate(wrapped.getSourceCode()).isValid());
    }

    // ─── F. Nested if conditions ───

    @Test
    @DisplayName("F. Nested if conditions")
    public void testNestedIf() {
        String code = "if (arr.length > 0) {\n    if (arr[0] > 0) {\n        return 1;\n    }\n}\nreturn 0;";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertTrue(val.isValid());
    }

    // ─── G. Arrays ───

    @Test
    @DisplayName("G. Array operations")
    public void testArrays() {
        String code = "int[] copy = new int[arr.length];\nSystem.arraycopy(arr, 0, copy, 0, arr.length);\nreturn copy[0];";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertTrue(val.isValid());
    }

    // ─── H. Strings ───

    @Test
    @DisplayName("H. Strings")
    public void testStrings() {
        String code = "StringBuilder sb = new StringBuilder(s);\nreturn sb.reverse().toString();";
        ValidationResult val = pipeline.validate(reverseStringProblem, code, "java");
        assertTrue(val.isValid());

        WrappedSource wrapped = pipeline.wrap(reverseStringProblem, code, "java");
        assertTrue(wrapped.getSourceCode().contains("public String reverseString(String s) {"));
    }

    // ─── I. Multiple return statements ───

    @Test
    @DisplayName("I. Multiple return statements")
    public void testMultipleReturns() {
        String code = "if (arr.length == 0) return -1;\nif (arr.length == 1) return arr[0];\nreturn arr[1];";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertTrue(val.isValid());
    }

    // ─── J. Negative values ───

    @Test
    @DisplayName("J. Negative values")
    public void testNegativeValues() {
        String code = "int min = -999999;\nreturn Math.max(min, arr[0]);";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertTrue(val.isValid());
    }

    // ─── K. Empty method body ───

    @Test
    @DisplayName("K. Empty / whitespace submission is rejected")
    public void testEmptyBody() {
        ValidationResult val = pipeline.validate(findMaxProblem, "   ", "java");
        assertFalse(val.isValid());
        assertEquals("INVALID_SUBMISSION", val.getErrorType());
    }

    // ─── L. Comments with braces ───

    @Test
    @DisplayName("L. Comments containing braces do not corrupt delimiter parser")
    public void testCommentsWithBraces() {
        String code = "// This comment has an opening brace: {\n"
                + "/* This block comment has closing brace: }\n"
                + "   and nested { } braces */\n"
                + "return arr[0];";

        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertTrue(val.isValid(), "Comments with braces must be safely ignored: " + val.getErrorMessage());

        WrappedSource wrapped = pipeline.wrap(findMaxProblem, code, "java");
        assertTrue(CodeDelimiterValidator.validate(wrapped.getSourceCode()).isValid());
    }

    // ─── M. Strings containing braces ───

    @Test
    @DisplayName("M. Strings containing braces do not corrupt delimiter parser")
    public void testStringsWithBraces() {
        String code = "String test = \"{ hello world } [\";\nreturn arr.length;";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertTrue(val.isValid(), "Strings with braces must be safely ignored: " + val.getErrorMessage());
    }

    // ─── N. Character literals containing braces ───

    @Test
    @DisplayName("N. Character literals containing braces do not corrupt delimiter parser")
    public void testCharLiteralsWithBraces() {
        String code = "char open = '{';\nchar close = '}';\nreturn arr[0];";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertTrue(val.isValid(), "Character literals '{' and '}' must be safely ignored: " + val.getErrorMessage());
    }

    // ─── O. Nested blocks ───

    @Test
    @DisplayName("O. Nested block scopes")
    public void testNestedBlocks() {
        String code = "{\n    int a = 1;\n    {\n        int b = 2;\n    }\n}\nreturn arr[0];";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertTrue(val.isValid());
    }

    // ─── P. Accidental duplicate method submission rejection ───

    @Test
    @DisplayName("P. Accidental full method submission is cleanly detected and rejected")
    public void testAccidentalMethodDeclaration() {
        String code = "public int findMaximum(int[] arr) {\n    return arr[0];\n}";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertFalse(val.isValid());
        assertTrue(val.getErrorMessage().contains("Only the method body is required"));
    }

    // ─── Q. Accidental duplicate class submission rejection ───

    @Test
    @DisplayName("Q. Accidental full class Solution submission is cleanly detected and rejected")
    public void testAccidentalClassDeclaration() {
        String code = "class Solution {\n    public int findMaximum(int[] arr) {\n        return 0;\n    }\n}";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertFalse(val.isValid());
        assertTrue(val.getErrorMessage().contains("class Solution"));
    }

    // ─── R. Syntax error / delimiter unbalance ───

    @Test
    @DisplayName("R. Delimiter unbalance is detected before compilation")
    public void testUnbalancedDelimiters() {
        String code = "int max = arr[0];\nfor (int i = 1; i < arr.length; i++) {\n    if (arr[i] > max) {\n        max = arr[i];\n    // missing closing brace\n}\nreturn max;";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertFalse(val.isValid());
        assertTrue(val.getErrorMessage().contains("Syntax error"));
    }

    // ─── S. Line number mapping ───

    @Test
    @DisplayName("S. Line number error mapping maps compiler line back to student code line")
    public void testLineNumberMapping() {
        String code = "int max = arr[0];\n"
                + "max = max + 10;\n"
                + "max = max * 2;";

        WrappedSource wrapped = pipeline.wrap(findMaxProblem, code, "java");
        int offset = wrapped.getStudentLineOffset();

        // Simulate compiler error at line (offset + 2) which is student line 2
        String rawCompilerErr = "Main.java:" + (offset + 2) + ": error: ';' expected\nmax = max + 10\n            ^";
        String mapped = wrapped.mapCompilerError(rawCompilerErr);

        assertTrue(mapped.contains("Line 2:"), "Should map to Line 2: " + mapped);
        assertFalse(mapped.contains("Main.java"), "Should not contain Main.java: " + mapped);
    }

    // ─── T. Accidental class Main injection rejection ───

    @Test
    @DisplayName("T. Accidental class Main injection is cleanly rejected")
    public void testClassMainRejection() {
        String code = "public class Main {\n    public static void main(String[] args) {\n    }\n}";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "java");
        assertFalse(val.isValid());
        assertTrue(val.getErrorMessage().contains("class Main"));
    }

    // ─── U. Palindrome Number problem validation and wrapping ───

    @Test
    @DisplayName("U. Palindrome Number (boolean isPalindrome(int x)) wraps and balances correctly")
    public void testPalindromeNumber() {
        PracticeProblem palindromeProblem = PracticeProblem.builder()
                .problemId(4L)
                .title("Palindrome Number")
                .methodName("isPalindrome")
                .returnType("boolean")
                .parameterDef("int x")
                .build();

        String code = "if (x < 0) return false;\n"
                + "int rev = 0, temp = x;\n"
                + "while (temp != 0) {\n"
                + "    rev = rev * 10 + temp % 10;\n"
                + "    temp /= 10;\n"
                + "}\n"
                + "return rev == x;";

        ValidationResult val = pipeline.validate(palindromeProblem, code, "java");
        assertTrue(val.isValid(), "Validation should pass: " + val.getErrorMessage());

        WrappedSource wrapped = pipeline.wrap(palindromeProblem, code, "java");
        assertNotNull(wrapped);
        String src = wrapped.getSourceCode();

        assertTrue(src.contains("public boolean isPalindrome(int x) {"));
        assertTrue(src.contains("int p0 = Integer.parseInt(raw.trim().split(\"\\\\s+\")[0]);"));
        assertTrue(src.contains("solution.isPalindrome(p0)"));
        assertTrue(CodeDelimiterValidator.validate(src).isValid());
    }

    // ─── V. Recursive calls are allowed and not flagged as duplicate method declarations ───

    @Test
    @DisplayName("V. Recursive call to methodName is allowed and not rejected")
    public void testRecursiveCallAllowed() {
        PracticeProblem palindromeProblem = PracticeProblem.builder()
                .problemId(4L)
                .title("Palindrome Number")
                .methodName("isPalindrome")
                .returnType("boolean")
                .parameterDef("int x")
                .build();

        String code = "if (x < 0) return false;\n"
                + "if (x < 10) return true;\n"
                + "return isPalindrome(x / 10);";

        ValidationResult val = pipeline.validate(palindromeProblem, code, "java");
        assertTrue(val.isValid(), "Recursive call must not be flagged as duplicate declaration: " + val.getErrorMessage());
    }

    // ─── W. Void return type wrapping ───

    @Test
    @DisplayName("W. Void return type does not assign to Object result and prints modified argument")
    public void testVoidReturnType() {
        PracticeProblem moveZeroesProblem = PracticeProblem.builder()
                .problemId(10L)
                .title("Move Zeroes")
                .methodName("moveZeroes")
                .returnType("void")
                .parameterDef("int[] nums")
                .build();

        String code = "int pos = 0;\n"
                + "for (int n : nums) {\n"
                + "    if (n != 0) nums[pos++] = n;\n"
                + "}\n"
                + "while (pos < nums.length) nums[pos++] = 0;";

        ValidationResult val = pipeline.validate(moveZeroesProblem, code, "java");
        assertTrue(val.isValid());

        WrappedSource wrapped = pipeline.wrap(moveZeroesProblem, code, "java");
        String src = wrapped.getSourceCode();
        assertTrue(src.contains("public void moveZeroes(int[] nums) {"));
        assertFalse(src.contains("Object result = solution.moveZeroes(p0);"), "void method must not be assigned to Object result");
        assertTrue(src.contains("solution.moveZeroes(p0);"));
        assertTrue(src.contains("printResult(p0);"));
    }

    // ─── X. PracticeExecutionService.isOutputMatching regression (StackOverflowError fix) ───

    @Test
    @DisplayName("X1. Single-line mismatch terminates without StackOverflowError (recursion guard)")
    public void testSingleLineMismatchDoesNotRecurseInfinitely() {
        boolean matched = PracticeExecutionService.isOutputMatching("42", "24");
        assertFalse(matched, "A plain single-line mismatch must return false, not recurse forever");
    }

    @Test
    @DisplayName("X2. Single-line exact match still matches")
    public void testSingleLineExactMatch() {
        assertTrue(PracticeExecutionService.isOutputMatching("hello", "hello"));
    }

    @Test
    @DisplayName("X3. Multi-line comparison still works line-by-line")
    public void testMultiLineComparison() {
        assertTrue(PracticeExecutionService.isOutputMatching("line1\nline2\n", "line1\nline2"));
        assertFalse(PracticeExecutionService.isOutputMatching("line1\nline3", "line1\nline2"));
    }

    @Test
    @DisplayName("X4. Single-line whitespace / quotes / array variations still match")
    public void testSingleLineNormalizationsStillMatch() {
        assertTrue(PracticeExecutionService.isOutputMatching("a   b", "a b"), "consecutive spaces should collapse");
        assertTrue(PracticeExecutionService.isOutputMatching("true", "True"), "boolean case-insensitive");
        assertTrue(PracticeExecutionService.isOutputMatching("\"hello\"", "hello"), "outer quotes stripped");
        assertTrue(PracticeExecutionService.isOutputMatching("[1, 2]", "1 2"), "array representation normalized");
    }

    // ─── C++ Wrapper Generator Tests ───

    @Test
    @DisplayName("C++ full runnable program with main() returns intact source")
    public void testCppFullRunnableProgram() {
        String code = "#include <iostream>\nusing namespace std;\n\nint main() {\n    cout << \"Hello C++\" << endl;\n    return 0;\n}";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "cpp");
        assertTrue(val.isValid());

        WrappedSource wrapped = pipeline.wrap(findMaxProblem, code, "cpp");
        assertEquals("cpp", wrapped.getLanguage());
        assertEquals("solution.cpp", wrapped.getFileName());
        assertEquals(0, wrapped.getStudentLineOffset());
        assertEquals(code.trim(), wrapped.getSourceCode().trim());
    }

    @Test
    @DisplayName("C++ function snippet wraps in Solution class and includes headers")
    public void testCppFunctionSnippetWrapping() {
        String code = "int maxVal = arr[0];\nreturn maxVal;";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "cpp");
        assertTrue(val.isValid());

        WrappedSource wrapped = pipeline.wrap(findMaxProblem, code, "cpp");
        assertEquals("cpp", wrapped.getLanguage());
        assertEquals("solution.cpp", wrapped.getFileName());
        assertTrue(wrapped.getSourceCode().contains("class Solution {"));
        assertTrue(wrapped.getSourceCode().contains("int findMaximum("));
        assertTrue(wrapped.getSourceCode().contains("int maxVal = arr[0];"));
    }

    // ─── JavaScript Wrapper Generator Tests ───

    @Test
    @DisplayName("JavaScript full runnable script with console.log returns intact source")
    public void testJavaScriptFullRunnableScript() {
        String code = "const fs = require('fs');\nconst input = fs.readFileSync(0, 'utf-8').trim();\nconsole.log(input);";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "javascript");
        assertTrue(val.isValid());

        WrappedSource wrapped = pipeline.wrap(findMaxProblem, code, "javascript");
        assertEquals("javascript", wrapped.getLanguage());
        assertEquals("solution.js", wrapped.getFileName());
        assertEquals(0, wrapped.getStudentLineOffset());
        assertEquals(code.trim(), wrapped.getSourceCode().trim());
    }

    @Test
    @DisplayName("JavaScript function snippet wraps in solve/methodName function")
    public void testJavaScriptFunctionSnippetWrapping() {
        String code = "return input.length;";
        ValidationResult val = pipeline.validate(findMaxProblem, code, "javascript");
        assertTrue(val.isValid());

        WrappedSource wrapped = pipeline.wrap(findMaxProblem, code, "javascript");
        assertEquals("javascript", wrapped.getLanguage());
        assertEquals("solution.js", wrapped.getFileName());
        assertTrue(wrapped.getSourceCode().contains("function findMaximum(input) {"));
        assertTrue(wrapped.getSourceCode().contains("return input.length;"));
        assertTrue(wrapped.getSourceCode().contains("console.log(findMaximum("));
    }
}
