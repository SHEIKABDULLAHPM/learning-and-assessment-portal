package com.miniprojects.learnandassessportal.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class CodeExecutionResponse {
    private String output;
    private String error;
    private int statusCode;
    private String statusDescription;
    private String memory;
    private String cpuTime;
    private String language;

    public CodeExecutionResponse() {}

    public String getOutput() { return output; }
    public void setOutput(String output) { this.output = output; }

    public String getError() { return error; }
    public void setError(String error) { this.error = error; }

    public int getStatusCode() { return statusCode; }
    public void setStatusCode(int statusCode) { this.statusCode = statusCode; }

    public String getStatusDescription() { return statusDescription; }
    public void setStatusDescription(String statusDescription) { this.statusDescription = statusDescription; }

    public String getMemory() { return memory; }
    public void setMemory(String memory) { this.memory = memory; }

    public String getCpuTime() { return cpuTime; }
    public void setCpuTime(String cpuTime) { this.cpuTime = cpuTime; }

    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
}
