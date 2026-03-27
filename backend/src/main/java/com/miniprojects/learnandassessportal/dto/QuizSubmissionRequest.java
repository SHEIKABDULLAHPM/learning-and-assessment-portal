package com.miniprojects.learnandassessportal.dto;

import java.util.Map;

public class QuizSubmissionRequest {

    private Map<Long, String> answers;

    private Integer userId;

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
}
