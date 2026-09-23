package com.miniprojects.learnandassessportal.service.wrapper;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Language-aware lexical delimiter scanner that tracks balanced braces {}, parentheses (), and brackets [].
 * Properly ignores comments (// and /* *\/), string literals ("..."), and character literals ('...').
 */
public class CodeDelimiterValidator {

    private static class DelimiterToken {
        final char delimiter;
        final int line;
        final int column;

        DelimiterToken(char delimiter, int line, int column) {
            this.delimiter = delimiter;
            this.line = line;
            this.column = column;
        }
    }

    public static ValidationResult validate(String code) {
        if (code == null || code.isBlank()) {
            return ValidationResult.fail("Submitted code cannot be empty.", "INVALID_SUBMISSION");
        }

        Deque<DelimiterToken> stack = new ArrayDeque<>();
        int line = 1;
        int col = 0;
        int len = code.length();

        boolean inLineComment = false;
        boolean inBlockComment = false;
        boolean inString = false;
        boolean inChar = false;
        boolean escapeNext = false;

        int commentStartLine = 1;
        int stringStartLine = 1;

        for (int i = 0; i < len; i++) {
            char c = code.charAt(i);
            char next = (i + 1 < len) ? code.charAt(i + 1) : '\0';

            col++;
            if (c == '\n') {
                line++;
                col = 0;
                if (inLineComment) {
                    inLineComment = false;
                }
                continue;
            }

            // Handle string and char literal escapes
            if (escapeNext) {
                escapeNext = false;
                continue;
            }

            // In line comment: ignore everything until newline
            if (inLineComment) {
                continue;
            }

            // In block comment: ignore everything until */
            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false;
                    i++; // skip /
                    col++;
                }
                continue;
            }

            // In string literal: "..."
            if (inString) {
                if (c == '\\') {
                    escapeNext = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }

            // In character literal: '...'
            if (inChar) {
                if (c == '\\') {
                    escapeNext = true;
                } else if (c == '\'') {
                    inChar = false;
                }
                continue;
            }

            // Comment start transitions
            if (c == '/' && next == '/') {
                inLineComment = true;
                i++;
                col++;
                continue;
            }

            if (c == '/' && next == '*') {
                inBlockComment = true;
                commentStartLine = line;
                i++;
                col++;
                continue;
            }

            // Literal start transitions
            if (c == '"') {
                inString = true;
                stringStartLine = line;
                continue;
            }

            if (c == '\'') {
                inChar = true;
                continue;
            }

            // Delimiter opening
            if (c == '{' || c == '(' || c == '[') {
                stack.push(new DelimiterToken(c, line, col));
                continue;
            }

            // Delimiter closing
            if (c == '}' || c == ')' || c == ']') {
                if (stack.isEmpty()) {
                    return ValidationResult.fail(
                            "Syntax error: Unexpected closing '" + c + "' at line " + line + ", column " + col,
                            "COMPILATION_ERROR", line, col);
                }

                DelimiterToken top = stack.pop();
                if (!matches(top.delimiter, c)) {
                    return ValidationResult.fail(
                            "Syntax error: Mismatched delimiter. Expected '" + getExpectedClosing(top.delimiter)
                                    + "' to close '" + top.delimiter + "' from line " + top.line + ", but found '" + c + "' at line " + line,
                            "COMPILATION_ERROR", line, col);
                }
            }
        }

        if (inBlockComment) {
            return ValidationResult.fail(
                    "Syntax error: Unclosed comment block starting at line " + commentStartLine,
                    "COMPILATION_ERROR", commentStartLine, 1);
        }

        if (inString) {
            return ValidationResult.fail(
                    "Syntax error: Unclosed string literal starting at line " + stringStartLine,
                    "COMPILATION_ERROR", stringStartLine, 1);
        }

        if (!stack.isEmpty()) {
            DelimiterToken unclosed = stack.pop();
            return ValidationResult.fail(
                    "Syntax error: Missing '" + getExpectedClosing(unclosed.delimiter)
                            + "' to close '" + unclosed.delimiter + "' opened at line " + unclosed.line,
                    "COMPILATION_ERROR", unclosed.line, unclosed.column);
        }

        return ValidationResult.ok();
    }

    private static boolean matches(char open, char close) {
        return (open == '{' && close == '}') ||
               (open == '(' && close == ')') ||
               (open == '[' && close == ']');
    }

    private static char getExpectedClosing(char open) {
        switch (open) {
            case '{': return '}';
            case '(': return ')';
            case '[': return ']';
            default: return ' ';
        }
    }
}
