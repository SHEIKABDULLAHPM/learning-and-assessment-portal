package com.miniprojects.learnandassessportal.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.miniprojects.learnandassessportal.security.UrlEncryptionService;
import java.time.LocalDateTime;
import java.util.List;

/**
 * A student's own attempt history for one assessment.
 *
 * <p>Until now the product exposed only the LATEST result for a student — the
 * result endpoints read "the highest attempt_number result row". A student who
 * had sat the exam three times could not see the earlier attempts, and (worse)
 * the result page could present attempt 1's score as the outcome of attempt 3.
 *
 * <p>Every entry is the student's own data: the attempt's lifecycle status, its
 * cycle, the score that was recorded for it and the verdict. No other student's
 * attempts are reachable through it.
 */
public class StudentAttemptHistoryResponse {

    private Long assessmentId;

    @JsonProperty("encryptedId")
    public String getEncryptedId() {
        return UrlEncryptionService.encryptAssessmentStatic(this.assessmentId);
    }
    private String assessmentTitle;
    private Integer attemptLimit;
    private Integer totalAttempts;
    private List<Attempt> attempts;

    public StudentAttemptHistoryResponse() {
    }

    public StudentAttemptHistoryResponse(Long assessmentId, String assessmentTitle,
                                         Integer attemptLimit, Integer totalAttempts,
                                         List<Attempt> attempts) {
        this.assessmentId = assessmentId;
        this.assessmentTitle = assessmentTitle;
        this.attemptLimit = attemptLimit;
        this.totalAttempts = totalAttempts;
        this.attempts = attempts;
    }

    public Long getAssessmentId() {
        return assessmentId;
    }

    public void setAssessmentId(Long assessmentId) {
        this.assessmentId = assessmentId;
    }

    public String getAssessmentTitle() {
        return assessmentTitle;
    }

    public void setAssessmentTitle(String assessmentTitle) {
        this.assessmentTitle = assessmentTitle;
    }

    public Integer getAttemptLimit() {
        return attemptLimit;
    }

    public void setAttemptLimit(Integer attemptLimit) {
        this.attemptLimit = attemptLimit;
    }

    public Integer getTotalAttempts() {
        return totalAttempts;
    }

    public void setTotalAttempts(Integer totalAttempts) {
        this.totalAttempts = totalAttempts;
    }

    public List<Attempt> getAttempts() {
        return attempts;
    }

    public void setAttempts(List<Attempt> attempts) {
        this.attempts = attempts;
    }

    /** One of the student's own attempts. */
    public static class Attempt {
        private Long attemptId;
        private Integer attemptNumber;
        private Integer attemptCycle;
        private String status;
        private Double percentage;
        private Double totalScore;
        private Double maxScore;
        private String finalStatus;
        private Boolean published;
        private LocalDateTime startedAt;
        private LocalDateTime submittedAt;
        private LocalDateTime completedAt;

        public Attempt() {
        }

        public Long getAttemptId() {
            return attemptId;
        }

        public void setAttemptId(Long attemptId) {
            this.attemptId = attemptId;
        }

        public Integer getAttemptNumber() {
            return attemptNumber;
        }

        public void setAttemptNumber(Integer attemptNumber) {
            this.attemptNumber = attemptNumber;
        }

        public Integer getAttemptCycle() {
            return attemptCycle;
        }

        public void setAttemptCycle(Integer attemptCycle) {
            this.attemptCycle = attemptCycle;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public Double getPercentage() {
            return percentage;
        }

        public void setPercentage(Double percentage) {
            this.percentage = percentage;
        }

        public Double getTotalScore() {
            return totalScore;
        }

        public void setTotalScore(Double totalScore) {
            this.totalScore = totalScore;
        }

        public Double getMaxScore() {
            return maxScore;
        }

        public void setMaxScore(Double maxScore) {
            this.maxScore = maxScore;
        }

        public String getFinalStatus() {
            return finalStatus;
        }

        public void setFinalStatus(String finalStatus) {
            this.finalStatus = finalStatus;
        }

        public Boolean getPublished() {
            return published;
        }

        public void setPublished(Boolean published) {
            this.published = published;
        }

        public LocalDateTime getStartedAt() {
            return startedAt;
        }

        public void setStartedAt(LocalDateTime startedAt) {
            this.startedAt = startedAt;
        }

        public LocalDateTime getSubmittedAt() {
            return submittedAt;
        }

        public void setSubmittedAt(LocalDateTime submittedAt) {
            this.submittedAt = submittedAt;
        }

        public LocalDateTime getCompletedAt() {
            return completedAt;
        }

        public void setCompletedAt(LocalDateTime completedAt) {
            this.completedAt = completedAt;
        }
    }
}
