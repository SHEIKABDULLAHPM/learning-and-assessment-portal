package com.miniprojects.learnandassessportal.dto;

public class CodeExecutionRequest {
    private String sourceCode;
    private int languageId;
    private String stdin;

    public CodeExecutionRequest() {}

    public CodeExecutionRequest(String sourceCode, int languageId, String stdin) {
        this.sourceCode = sourceCode;
        this.languageId = languageId;
        this.stdin = stdin;
    }

    public String getSourceCode() { return sourceCode; }
    public void setSourceCode(String sourceCode) { this.sourceCode = sourceCode; }

    public int getLanguageId() { return languageId; }
    public void setLanguageId(int languageId) { this.languageId = languageId; }

    public String getStdin() { return stdin; }
    public void setStdin(String stdin) { this.stdin = stdin; }
}
