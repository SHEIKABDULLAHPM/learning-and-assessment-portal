package com.miniprojects.learnandassessportal.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@JsonIgnoreProperties(ignoreUnknown = true)
public class CodeExecutionRequest {
    /**
     * Upper bound on a playground submission. The endpoint is a general-purpose code
     * runner reachable by any authenticated account, so an unbounded body is both a
     * storage and a Judge0-queue abuse vector (each call persists the source). Real
     * solutions to these problems are a few KB; 64 KiB is generous.
     */
    public static final int MAX_SOURCE_LENGTH = 64 * 1024;
    public static final int MAX_STDIN_LENGTH = 16 * 1024;

    @NotBlank(message = "sourceCode is required")
    @Size(max = MAX_SOURCE_LENGTH, message = "sourceCode is too large (max 65536 characters)")
    @JsonAlias({"sourceCode", "source_code"})
    private String sourceCode;

    @NotBlank(message = "language is required")
    @JsonAlias({"language", "languageId", "language_id"})
    private String language;

    @Size(max = MAX_STDIN_LENGTH, message = "stdin is too large (max 16384 characters)")
    private String stdin;

    public CodeExecutionRequest() {}

    public CodeExecutionRequest(String sourceCode, String language, String stdin) {
        this.sourceCode = sourceCode;
        this.language = language;
        this.stdin = stdin;
    }

    public String getSourceCode() { return sourceCode; }
    public void setSourceCode(String sourceCode) { this.sourceCode = sourceCode; }

    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }

    public String getStdin() { return stdin; }
    public void setStdin(String stdin) { this.stdin = stdin; }
}
