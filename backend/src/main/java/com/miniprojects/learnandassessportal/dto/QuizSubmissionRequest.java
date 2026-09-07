package com.miniprojects.learnandassessportal.dto;

import java.util.Map;

public class QuizSubmissionRequest {

    private Map<Long, String> answers;

    private Integer userId;

    private Long attemptId;

    public QuizSubmissionRequest() {}

    public QuizSubmissionRequest(Map<Long, String> answers, Integer userId) {
        this.answers = answers;
        this.userId = userId;
    }

    public Map<Long, String> getAnswers() {
        return answers;
    }

    public void setAnswers(Map<Long, String> answers) {
        this.answers = answers;
    }

    public Integer getUserId() {
        return userId;
    }

    public void setUserId(Integer userId) {
        this.userId = userId;
    }

    public Long getAttemptId() {
        return attemptId;
    }

    public void setAttemptId(Long attemptId) {
        this.attemptId = attemptId;
    }
}
