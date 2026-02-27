package com.miniprojects.learnandassessportal.dto;

public class CodeExecutionResponse {
    private String stdout;
    private String stderr;
    private String compileOutput;
    private String message;
    private int statusId;
    private String statusDescription;
    private String time;
    private int memory;

    public CodeExecutionResponse() {}

    public String getStdout() { return stdout; }
    public void setStdout(String stdout) { this.stdout = stdout; }

    public String getStderr() { return stderr; }
    public void setStderr(String stderr) { this.stderr = stderr; }

    public String getCompileOutput() { return compileOutput; }
    public void setCompileOutput(String compileOutput) { this.compileOutput = compileOutput; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public int getStatusId() { return statusId; }
    public void setStatusId(int statusId) { this.statusId = statusId; }

    public String getStatusDescription() { return statusDescription; }
    public void setStatusDescription(String statusDescription) { this.statusDescription = statusDescription; }

    public String getTime() { return time; }
    public void setTime(String time) { this.time = time; }

    public int getMemory() { return memory; }
    public void setMemory(int memory) { this.memory = memory; }
}
