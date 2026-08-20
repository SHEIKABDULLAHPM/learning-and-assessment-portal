package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

@Entity
@Table(name = "assessment_results")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long resultId;

    @ManyToOne
    @JoinColumn(name = "assessment_id", nullable = false)
    @JsonIgnoreProperties({"questions"})
    private Assessment assessment;

    @ManyToOne
    @JoinColumn(name = "student_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt"})
    private User student;

    /**
     * The finished attempt this result belongs to (set at finish time after V035).
     * The attempt itself also points back via {@link AssessmentAttempt#getResult()}.
     */
    @ManyToOne
    @JoinColumn(name = "attempt_id")
    @JsonIgnoreProperties({"assessment", "student", "slot", "parentAttempt", "result", "questionSetJson"})
    private AssessmentAttempt attempt;

    @Column(nullable = false)
    @Builder.Default
    private Double totalScore = 0.0;

    @Column(nullable = false)
    @Builder.Default
    private Double maxScore = 100.0;

    @Column(nullable = false)
    @Builder.Default
    private Double percentage = 0.0;

    @Column(nullable = false)
    @Builder.Default
    private Boolean codeReviewEligible = false;

    @Column(nullable = false)
    @Builder.Default
    private Integer attemptNumber = 1;

    @Column(columnDefinition = "TEXT")
    private String studentComment;

    @Column(columnDefinition = "TEXT")
    private String instructorFeedback;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private ReviewStatus reviewStatus = ReviewStatus.PENDING;

    @Column(nullable = false)
    @Builder.Default
    private Boolean published = true;

    @Builder.Default
    private LocalDateTime completedAt = LocalDateTime.now();

    @Builder.Default
    private Integer bookmarkedCount = 0;

    public enum ReviewStatus {
        PENDING, REVIEW_REQUESTED, REVIEWED
    }
}
