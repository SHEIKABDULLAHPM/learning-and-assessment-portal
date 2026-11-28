package com.miniprojects.learnandassessportal.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.miniprojects.learnandassessportal.security.UrlEncryptionService;
import lombok.*;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseWithLevelsResponse {

    private Integer courseId;

    @JsonProperty("encryptedId")
    public String getEncryptedId() {
        return UrlEncryptionService.encryptCourseStatic(this.courseId);
    }
    private String title;
    private String description;
    private String category;
    private String thumbnail;
    private String instructorName;
    private boolean enrolled;
    private LocalDateTime enrolledAt;
    private Integer totalLevels;
    private Integer completedLevels;
    private Integer progressPercent;
    private Integer currentLevelNumber;
    private String currentLevelTitle;
    private String enrollmentStatus; // NOT_REGISTERED, REGISTERED, IN_PROGRESS, COMPLETED
    private List<LevelSummary> levels;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LevelSummary {
        private Long levelId;
        private Integer levelNumber;
        private String title;
        private String description;
        private String levelStatus;    // LOCKED, AVAILABLE, IN_PROGRESS, COMPLETED, FAILED
        private String learningStatus;
        private String quizStatus;
        private String assessmentStatus;
        private String nextAction;
        private LocalDateTime completedAt;
        private Long quizId;
        private String encryptedQuizId;
        private Boolean hasQuiz;
        private Integer totalAttemptCount;
        private Integer currentCycleAttemptCount;
        private Integer attemptCount;
    }
}
