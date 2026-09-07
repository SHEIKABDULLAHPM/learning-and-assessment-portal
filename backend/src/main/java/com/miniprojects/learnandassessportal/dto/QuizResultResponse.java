package com.miniprojects.learnandassessportal.dto;

import java.util.List;

public class QuizResultResponse {

    private int score;
    private int totalQuestions;
    private int totalAttempted;
    private double percentage;
    private boolean passed;
    private Long attemptId;
    private boolean timeExpired;
    private List<QuestionResult> questionResults;

    public QuizResultResponse() {}

    public QuizResultResponse(int score, int totalQuestions, int totalAttempted, double percentage, boolean passed, List<QuestionResult> questionResults) {
        this.score = score;
        this.totalQuestions = totalQuestions;
        this.totalAttempted = totalAttempted;
        this.percentage = percentage;
        this.passed = passed;
        this.questionResults = questionResults;
    }

    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }

    public int getTotalQuestions() { return totalQuestions; }
    public void setTotalQuestions(int totalQuestions) { this.totalQuestions = totalQuestions; }

    public int getTotalAttempted() { return totalAttempted; }
    public void setTotalAttempted(int totalAttempted) { this.totalAttempted = totalAttempted; }

    public double getPercentage() { return percentage; }
    public void setPercentage(double percentage) { this.percentage = percentage; }

    public boolean isPassed() { return passed; }
    public void setPassed(boolean passed) { this.passed = passed; }

    public Long getAttemptId() { return attemptId; }
    public void setAttemptId(Long attemptId) { this.attemptId = attemptId; }

    public boolean isTimeExpired() { return timeExpired; }
    public void setTimeExpired(boolean timeExpired) { this.timeExpired = timeExpired; }

    public List<QuestionResult> getQuestionResults() { return questionResults; }
    public void setQuestionResults(List<QuestionResult> questionResults) { this.questionResults = questionResults; }

    public static class QuestionResult {
        private Long questionId;
        private String questionText;
        private String selectedOption;
        private String correctOption;
        private String selectedText;
        private String correctText;
        private boolean correct;
        private boolean attempted;

        public QuestionResult() {}

        public QuestionResult(Long questionId, String questionText,
                              String selectedOption, String correctOption,
                              String selectedText, String correctText,
                              boolean correct, boolean attempted) {
            this.questionId = questionId;
            this.questionText = questionText;
            this.selectedOption = selectedOption;
            this.correctOption = correctOption;
            this.selectedText = selectedText;
            this.correctText = correctText;
            this.correct = correct;
            this.attempted = attempted;
        }

        public Long getQuestionId() { return questionId; }
        public void setQuestionId(Long questionId) { this.questionId = questionId; }

        public String getQuestionText() { return questionText; }
        public void setQuestionText(String questionText) { this.questionText = questionText; }

        public String getSelectedOption() { return selectedOption; }
        public void setSelectedOption(String selectedOption) { this.selectedOption = selectedOption; }

        public String getCorrectOption() { return correctOption; }
        public void setCorrectOption(String correctOption) { this.correctOption = correctOption; }

        public String getSelectedText() { return selectedText; }
        public void setSelectedText(String selectedText) { this.selectedText = selectedText; }

        public String getCorrectText() { return correctText; }
        public void setCorrectText(String correctText) { this.correctText = correctText; }

        public boolean isCorrect() { return correct; }
        public void setCorrect(boolean correct) { this.correct = correct; }

        public boolean isAttempted() { return attempted; }
        public void setAttempted(boolean attempted) { this.attempted = attempted; }
    }
}
