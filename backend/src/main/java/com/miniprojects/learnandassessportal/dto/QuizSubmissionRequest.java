package com.miniprojects.learnandassessportal.dto;

import java.util.Map;

public class QuizSubmissionRequest {

    // Map of questionId -> selected option (e.g., "A", "B", "C", "D")
    private Map<Long, String> answers;

    // The ID of the student submitting the quiz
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
