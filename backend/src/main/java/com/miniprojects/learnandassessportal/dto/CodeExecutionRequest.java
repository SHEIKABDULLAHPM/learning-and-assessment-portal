package com.miniprojects.learnandassessportal.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;

@JsonIgnoreProperties(ignoreUnknown = true)
public class CodeExecutionRequest {
    @NotBlank(message = "sourceCode is required")
    @JsonAlias({"sourceCode", "source_code"})
    private String sourceCode;

    @NotBlank(message = "language is required")
    @JsonAlias({"language", "languageId", "language_id"})
    private String language;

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
