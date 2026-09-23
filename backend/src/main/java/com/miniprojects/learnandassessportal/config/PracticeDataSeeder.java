package com.miniprojects.learnandassessportal.config;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import com.miniprojects.learnandassessportal.model.TestCase;
import com.miniprojects.learnandassessportal.repository.PracticeProblemRepository;
import com.miniprojects.learnandassessportal.repository.TestCaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import java.time.LocalDateTime;
import java.util.List;

@Configuration
@RequiredArgsConstructor
@Slf4j
public class PracticeDataSeeder {

    private final PracticeProblemRepository problemRepository;
    private final TestCaseRepository testCaseRepository;

    @Bean
    @Order(10)
    public CommandLineRunner seedPracticeProblems() {
        return args -> {
            // Remove any hidden test cases so neither students nor instructors see hidden test cases
            try {
                testCaseRepository.deleteByIsHidden(true);
            } catch (Exception e) {
                log.warn("Failed to delete hidden test cases on startup: {}", e.getMessage());
            }

            if (problemRepository.count() > 0) {
                log.info("Practice problems already exist. Cleaned up hidden test cases.");
                ensureProblemExamples();
                return;
            }

            log.info("Seeding production practice problems with sample test cases...");

            // 1. Find Maximum in Array
            PracticeProblem p1 = PracticeProblem.builder()
                    .title("Find Maximum in Array")
                    .slug("find-maximum-in-array")
                    .description("Given an array of integers `arr`, write a method that finds and returns the maximum element in the array.")
                    .difficulty(PracticeProblem.Difficulty.EASY)
                    .platform(PracticeProblem.Platform.CUSTOM)
                    .category("Arrays")
                    .tags("Array, Math")
                    .methodName("findMaximum")
                    .returnType("int")
                    .parameterDef("int[] arr")
                    .starterCode("int findMaximum(int[] arr) {\n    // Write your logic here\n    \n}")
                    .constraints("1 <= arr.length <= 10^5\n-10^9 <= arr[i] <= 10^9")
                    .sampleInput("[1, 4, 3, 9, 2]")
                    .expectedOutput("9")
                    .problemOrder(1)
                    .isPublished(true)
                    .createdAt(LocalDateTime.now())
                    .updatedAt(LocalDateTime.now())
                    .build();
            p1 = problemRepository.save(p1);

            createTestCases(p1, List.of(
                    TestCase.builder().input("[1, 4, 3, 9, 2]").expectedOutput("9").isHidden(false).testCaseOrder(1).problem(p1).build(),
                    TestCase.builder().input("[-5, -2, -9, -1]").expectedOutput("-1").isHidden(false).testCaseOrder(2).problem(p1).build()
            ));

            // 2. Reverse String
            PracticeProblem p2 = PracticeProblem.builder()
                    .title("Reverse String")
                    .slug("reverse-string")
                    .description("Write a method that takes a string `s` and returns the reversed string.")
                    .difficulty(PracticeProblem.Difficulty.EASY)
                    .platform(PracticeProblem.Platform.LEETCODE)
                    .category("Strings")
                    .tags("String, Two Pointers")
                    .methodName("reverseString")
                    .returnType("String")
                    .parameterDef("String s")
                    .starterCode("String reverseString(String s) {\n    // Write your logic here\n    \n}")
                    .constraints("1 <= s.length <= 10^5")
                    .sampleInput("\"hello\"")
                    .expectedOutput("olleh")
                    .problemOrder(2)
                    .isPublished(true)
                    .createdAt(LocalDateTime.now())
                    .updatedAt(LocalDateTime.now())
                    .build();
            p2 = problemRepository.save(p2);

            createTestCases(p2, List.of(
                    TestCase.builder().input("\"hello\"").expectedOutput("olleh").isHidden(false).testCaseOrder(1).problem(p2).build(),
                    TestCase.builder().input("\"SkillStreak\"").expectedOutput("kaertSllikS").isHidden(false).testCaseOrder(2).problem(p2).build()
            ));

            // 3. Two Sum
            PracticeProblem p3 = PracticeProblem.builder()
                    .title("Two Sum")
                    .slug("two-sum")
                    .description("Given an array of integers `nums` and an integer `target`, return the two indices of the elements that add up to `target` in ascending order.")
                    .difficulty(PracticeProblem.Difficulty.EASY)
                    .platform(PracticeProblem.Platform.LEETCODE)
                    .category("Arrays")
                    .tags("Array, Hash Table")
                    .methodName("twoSum")
                    .returnType("int[]")
                    .parameterDef("int[] nums, int target")
                    .starterCode("int[] twoSum(int[] nums, int target) {\n    // Write your logic here\n    \n}")
                    .constraints("2 <= nums.length <= 10^4\n-10^9 <= nums[i] <= 10^9\nExactly one valid solution exists.")
                    .sampleInput("[2, 7, 11, 15]\n9")
                    .expectedOutput("[0, 1]")
                    .problemOrder(3)
                    .isPublished(true)
                    .createdAt(LocalDateTime.now())
                    .updatedAt(LocalDateTime.now())
                    .build();
            p3 = problemRepository.save(p3);

            createTestCases(p3, List.of(
                    TestCase.builder().input("[2, 7, 11, 15]\n9").expectedOutput("[0, 1]").isHidden(false).testCaseOrder(1).problem(p3).build(),
                    TestCase.builder().input("[3, 2, 4]\n6").expectedOutput("[1, 2]").isHidden(false).testCaseOrder(2).problem(p3).build()
            ));

            // 4. Palindrome Number
            PracticeProblem p4 = PracticeProblem.builder()
                    .title("Palindrome Number")
                    .slug("palindrome-number")
                    .description("Given an integer `x`, return `true` if `x` is a palindrome, and `false` otherwise.")
                    .difficulty(PracticeProblem.Difficulty.EASY)
                    .platform(PracticeProblem.Platform.LEETCODE)
                    .category("Math")
                    .tags("Math")
                    .methodName("isPalindrome")
                    .returnType("boolean")
                    .parameterDef("int x")
                    .starterCode("boolean isPalindrome(int x) {\n    // Write your logic here\n    \n}")
                    .constraints("-2^31 <= x <= 2^31 - 1")
                    .sampleInput("121")
                    .expectedOutput("true")
                    .problemOrder(4)
                    .isPublished(true)
                    .createdAt(LocalDateTime.now())
                    .updatedAt(LocalDateTime.now())
                    .build();
            p4 = problemRepository.save(p4);

            createTestCases(p4, List.of(
                    TestCase.builder().input("121").expectedOutput("true").isHidden(false).testCaseOrder(1).problem(p4).build(),
                    TestCase.builder().input("-121").expectedOutput("false").isHidden(false).testCaseOrder(2).problem(p4).build()
            ));

            // 5. Valid Parentheses
            PracticeProblem p5 = PracticeProblem.builder()
                    .title("Valid Parentheses")
                    .slug("valid-parentheses")
                    .description("Given a string `s` containing just the characters '(', ')', '{', '}', '[' and ']', determine if the input string is valid.")
                    .difficulty(PracticeProblem.Difficulty.EASY)
                    .platform(PracticeProblem.Platform.LEETCODE)
                    .category("Stack")
                    .tags("Stack, String")
                    .methodName("isValid")
                    .returnType("boolean")
                    .parameterDef("String s")
                    .starterCode("boolean isValid(String s) {\n    // Write your logic here\n    \n}")
                    .constraints("1 <= s.length <= 10^4")
                    .sampleInput("\"()[]{}\"")
                    .expectedOutput("true")
                    .problemOrder(5)
                    .isPublished(true)
                    .createdAt(LocalDateTime.now())
                    .updatedAt(LocalDateTime.now())
                    .build();
            p5 = problemRepository.save(p5);

            createTestCases(p5, List.of(
                    TestCase.builder().input("\"()[]{}\"").expectedOutput("true").isHidden(false).testCaseOrder(1).problem(p5).build(),
                    TestCase.builder().input("\"(]\"").expectedOutput("false").isHidden(false).testCaseOrder(2).problem(p5).build()
            ));

            // 6. Factorial
            PracticeProblem p6 = PracticeProblem.builder()
                    .title("Factorial of a Number")
                    .slug("factorial")
                    .description("Given a non-negative integer `n`, calculate and return `n!` (n factorial).")
                    .difficulty(PracticeProblem.Difficulty.EASY)
                    .platform(PracticeProblem.Platform.CUSTOM)
                    .category("Math")
                    .tags("Math, Recursion")
                    .methodName("factorial")
                    .returnType("long")
                    .parameterDef("int n")
                    .starterCode("long factorial(int n) {\n    // Write your logic here\n    \n}")
                    .constraints("0 <= n <= 20")
                    .sampleInput("5")
                    .expectedOutput("120")
                    .problemOrder(6)
                    .isPublished(true)
                    .createdAt(LocalDateTime.now())
                    .updatedAt(LocalDateTime.now())
                    .build();
            p6 = problemRepository.save(p6);

            createTestCases(p6, List.of(
                    TestCase.builder().input("5").expectedOutput("120").isHidden(false).testCaseOrder(1).problem(p6).build(),
                    TestCase.builder().input("0").expectedOutput("1").isHidden(false).testCaseOrder(2).problem(p6).build()
            ));

            // 7. Count Vowels
            PracticeProblem p7 = PracticeProblem.builder()
                    .title("Count Vowels in String")
                    .slug("count-vowels")
                    .description("Given a string `s`, return the count of vowels (a, e, i, o, u - case insensitive) present in the string.")
                    .difficulty(PracticeProblem.Difficulty.EASY)
                    .platform(PracticeProblem.Platform.CUSTOM)
                    .category("Strings")
                    .tags("String, Basics")
                    .methodName("countVowels")
                    .returnType("int")
                    .parameterDef("String s")
                    .starterCode("int countVowels(String s) {\n    // Write your logic here\n    \n}")
                    .constraints("1 <= s.length <= 10^4")
                    .sampleInput("\"education\"")
                    .expectedOutput("5")
                    .problemOrder(7)
                    .isPublished(true)
                    .createdAt(LocalDateTime.now())
                    .updatedAt(LocalDateTime.now())
                    .build();
            p7 = problemRepository.save(p7);

            createTestCases(p7, List.of(
                    TestCase.builder().input("\"education\"").expectedOutput("5").isHidden(false).testCaseOrder(1).problem(p7).build(),
                    TestCase.builder().input("\"rhythm\"").expectedOutput("0").isHidden(false).testCaseOrder(2).problem(p7).build()
            ));

            // 8. Fibonacci Number
            PracticeProblem p8 = PracticeProblem.builder()
                    .title("Fibonacci Number")
                    .slug("fibonacci-number")
                    .description("The Fibonacci numbers form a sequence such that each number is the sum of the two preceding ones, starting from 0 and 1. Given `n`, calculate `F(n)`.")
                    .difficulty(PracticeProblem.Difficulty.EASY)
                    .platform(PracticeProblem.Platform.LEETCODE)
                    .category("Dynamic Programming")
                    .tags("Dynamic Programming, Math")
                    .methodName("fib")
                    .returnType("int")
                    .parameterDef("int n")
                    .starterCode("int fib(int n) {\n    // Write your logic here\n    \n}")
                    .constraints("0 <= n <= 30")
                    .sampleInput("2")
                    .expectedOutput("1")
                    .problemOrder(8)
                    .isPublished(true)
                    .createdAt(LocalDateTime.now())
                    .updatedAt(LocalDateTime.now())
                    .build();
            p8 = problemRepository.save(p8);

            createTestCases(p8, List.of(
                    TestCase.builder().input("2").expectedOutput("1").isHidden(false).testCaseOrder(1).problem(p8).build(),
                    TestCase.builder().input("4").expectedOutput("3").isHidden(false).testCaseOrder(2).problem(p8).build()
            ));

            log.info("Successfully seeded 8 practice problems with sample test cases.");
            ensureFindMaximumNumberProblem();
            ensureProblemExamples();
        };
    }

    @Bean
    @Order(11)
    public CommandLineRunner ensureFindMaximumNumberRunner() {
        return args -> {
            ensureFindMaximumNumberProblem();
            ensureProblemExamples();
        };
    }

    private void ensureFindMaximumNumberProblem() {
        if (!problemRepository.existsBySlug("find-maximum-number")) {
            log.info("Seeding 'Find the Maximum Number' problem...");
            PracticeProblem p = PracticeProblem.builder()
                    .title("Find the Maximum Number")
                    .slug("find-maximum-number")
                    .description("Given an integer array `nums`, return the largest number in the array.")
                    .difficulty(PracticeProblem.Difficulty.EASY)
                    .platform(PracticeProblem.Platform.CUSTOM)
                    .category("Arrays")
                    .tags("Array, Math")
                    .methodName("findMaximum")
                    .returnType("int")
                    .parameterDef("int[] nums")
                    .starterCode("public int findMaximum(int[] nums) {\n    \n}")
                    .constraints("1 <= nums.length <= 1000\n-10^4 <= nums[i] <= 10^4")
                    .sampleInput("[1, 5, 3, 9, 2]")
                    .expectedOutput("9")
                    .problemOrder(10)
                    .isPublished(true)
                    .createdAt(LocalDateTime.now())
                    .updatedAt(LocalDateTime.now())
                    .build();
            p = problemRepository.save(p);

            createTestCases(p, List.of(
                    TestCase.builder().input("[1, 5, 3, 9, 2]").expectedOutput("9").isHidden(false).testCaseOrder(1).problem(p).build(),
                    TestCase.builder().input("[10, 2, 7]").expectedOutput("10").isHidden(false).testCaseOrder(2).problem(p).build(),
                    TestCase.builder().input("[-5, -2, -10]").expectedOutput("-2").isHidden(false).testCaseOrder(3).problem(p).build()
            ));
            log.info("Successfully seeded 'Find the Maximum Number' problem with sample test cases.");
        }
    }

    private void ensureProblemExamples() {
        try {
            List<PracticeProblem> problems = problemRepository.findAll();
            for (PracticeProblem p : problems) {
                String slug = p.getSlug() != null ? p.getSlug() : "";
                String examplesJson = null;

                if ("find-maximum-in-array".equals(slug)) {
                    examplesJson = "[{\"input\":\"[1, 4, 3, 9, 2]\",\"output\":\"9\",\"explanation\":\"The maximum element in the array is 9.\"},{\"input\":\"[-5, -2, -9, -1]\",\"output\":\"-1\",\"explanation\":\"The maximum element among negative numbers is -1.\"}]";
                } else if ("reverse-string".equals(slug)) {
                    examplesJson = "[{\"input\":\"\\\"hello\\\"\",\"output\":\"olleh\",\"explanation\":\"Reversing \\\"hello\\\" produces \\\"olleh\\\".\"},{\"input\":\"\\\"SkillStreak\\\"\",\"output\":\"kaertSllikS\",\"explanation\":\"Reversing \\\"SkillStreak\\\" produces \\\"kaertSllikS\\\".\"}]";
                } else if ("two-sum".equals(slug)) {
                    examplesJson = "[{\"input\":\"[2, 7, 11, 15]\\n9\",\"output\":\"[0, 1]\",\"explanation\":\"Because nums[0] + nums[1] == 9, we return [0, 1].\"},{\"input\":\"[3, 2, 4]\\n6\",\"output\":\"[1, 2]\",\"explanation\":\"Because nums[1] + nums[2] == 6, we return [1, 2].\"}]";
                } else if ("palindrome-number".equals(slug)) {
                    examplesJson = "[{\"input\":\"121\",\"output\":\"true\",\"explanation\":\"121 reads as 121 from left to right and from right to left.\"},{\"input\":\"-121\",\"output\":\"false\",\"explanation\":\"From left to right, it reads -121. From right to left, it becomes 121-. Therefore it is not a palindrome.\"}]";
                } else if ("valid-parentheses".equals(slug)) {
                    examplesJson = "[{\"input\":\"\\\"()[]{}\\\"\",\"output\":\"true\",\"explanation\":\"All open brackets are closed in the correct order.\"},{\"input\":\"\\\"(]\\\"\",\"output\":\"false\",\"explanation\":\"Open bracket '(' is closed with a mismatched bracket ']'.\"}]";
                } else if ("factorial".equals(slug)) {
                    examplesJson = "[{\"input\":\"5\",\"output\":\"120\",\"explanation\":\"5! = 5 * 4 * 3 * 2 * 1 = 120.\"},{\"input\":\"0\",\"output\":\"1\",\"explanation\":\"0! is defined as 1.\"}]";
                } else if ("count-vowels".equals(slug)) {
                    examplesJson = "[{\"input\":\"\\\"education\\\"\",\"output\":\"5\",\"explanation\":\"The vowels are 'e', 'u', 'a', 'i', 'o' (total 5).\"},{\"input\":\"\\\"rhythm\\\"\",\"output\":\"0\",\"explanation\":\"There are no vowels in \\\"rhythm\\\".\"}]";
                } else if ("fibonacci-number".equals(slug)) {
                    examplesJson = "[{\"input\":\"2\",\"output\":\"1\",\"explanation\":\"F(2) = F(1) + F(0) = 1 + 0 = 1.\"},{\"input\":\"4\",\"output\":\"3\",\"explanation\":\"F(4) = F(3) + F(2) = 2 + 1 = 3.\"}]";
                } else if ("find-maximum-number".equals(slug)) {
                    examplesJson = "[{\"input\":\"[1, 5, 3, 9, 2]\",\"output\":\"9\",\"explanation\":\"The maximum value in the array is 9.\"},{\"input\":\"[10, 2, 7]\",\"output\":\"10\",\"explanation\":\"The maximum value in the array is 10.\"}]";
                } else if ("Reverse Array In Place".equalsIgnoreCase(p.getTitle())) {
                    examplesJson = "[{\"input\":\"3\\n1 2 3\",\"output\":\"3 2 1\",\"explanation\":\"Array is reversed in-place.\"},{\"input\":\"4\\n10 20 30 40\",\"output\":\"40 30 20 10\",\"explanation\":\"Array is reversed in-place.\"}]";
                } else if (p.getExamples() == null || p.getExamples().isBlank() || p.getExamples().equals("[]")) {
                    List<TestCase> tcs = testCaseRepository.findByProblem_ProblemIdOrderByTestCaseOrderAsc(p.getProblemId());
                    if (!tcs.isEmpty()) {
                        StringBuilder sb = new StringBuilder("[");
                        for (int i = 0; i < Math.min(2, tcs.size()); i++) {
                            if (i > 0) sb.append(",");
                            TestCase tc = tcs.get(i);
                            String inEsc = tc.getInput() != null ? tc.getInput().replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") : "";
                            String outEsc = tc.getExpectedOutput() != null ? tc.getExpectedOutput().replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") : "";
                            sb.append("{\"input\":\"").append(inEsc).append("\",\"output\":\"").append(outEsc).append("\"}");
                        }
                        sb.append("]");
                        examplesJson = sb.toString();
                    } else if (p.getSampleInput() != null || p.getExpectedOutput() != null) {
                        String inEsc = p.getSampleInput() != null ? p.getSampleInput().replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") : "";
                        String outEsc = p.getExpectedOutput() != null ? p.getExpectedOutput().replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") : "";
                        examplesJson = "[{\"input\":\"" + inEsc + "\",\"output\":\"" + outEsc + "\"}]";
                    }
                }

                if (examplesJson != null && (p.getExamples() == null || !p.getExamples().equals(examplesJson))) {
                    p.setExamples(examplesJson);
                    problemRepository.save(p);
                }
            }
            log.info("Ensured all practice problems have two instructor examples below constraints.");
        } catch (Exception e) {
            log.warn("Failed to ensure problem examples: {}", e.getMessage());
        }
    }

    private void createTestCases(PracticeProblem problem, List<TestCase> testCases) {
        testCaseRepository.saveAll(testCases);
    }
}
