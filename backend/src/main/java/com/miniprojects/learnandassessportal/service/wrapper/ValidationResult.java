package com.miniprojects.learnandassessportal.service.wrapper;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ValidationResult {
    private boolean valid;
    private String errorMessage;
    private String errorType; // e.g. "INVALID_SUBMISSION", "COMPILATION_ERROR"
    private Integer errorLine;
    private Integer errorColumn;

    public static ValidationResult ok() {
        return ValidationResult.builder()
                .valid(true)
                .build();
    }

    public static ValidationResult fail(String message, String errorType) {
        return ValidationResult.builder()
                .valid(false)
                .errorMessage(message)
                .errorType(errorType != null ? errorType : "INVALID_SUBMISSION")
                .build();
    }

    public static ValidationResult fail(String message, String errorType, Integer line, Integer column) {
        return ValidationResult.builder()
                .valid(false)
                .errorMessage(message)
                .errorType(errorType != null ? errorType : "INVALID_SUBMISSION")
                .errorLine(line)
                .errorColumn(column)
                .build();
    }
}
