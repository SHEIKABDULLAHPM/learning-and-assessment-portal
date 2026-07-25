package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "coding_profiles")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class CodingProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    @JsonIgnoreProperties({"hibernateLazyInitializer", "handler", "passwordHash", "accountStatus", "createdAt"})
    private User user;

    @Column
    private String leetcodeUsername;

    @Column
    private String leetcodeRating;

    @Column
    private String leetcodeGlobalRank;

    @Column
    private Integer leetcodeProblemsSolved;

    @Column
    private Integer leetcodeEasySolved;

    @Column
    private Integer leetcodeMediumSolved;

    @Column
    private Integer leetcodeHardSolved;

    @Column
    private String leetcodeContestRating;

    @Column(columnDefinition = "TEXT")
    private String leetcodeRawJson;

    @Column
    private Integer leetcodeTotalSubmissions;

    @Column
    private Integer leetcodeAcceptedSubmissions;

    @Column(columnDefinition = "TEXT")
    private String leetcodeContestHistory;

    @Column(columnDefinition = "TEXT")
    private String leetcodeSubmissionCalendar;

    @Column
    private LocalDateTime leetcodeLastFetched;

    @Column(columnDefinition = "TEXT")
    private String githubLanguages;

    @Column(columnDefinition = "TEXT")
    private String githubRecentActivity;

    @Column
    private String githubUsername;

    @Column
    private Integer githubPublicRepos;

    @Column
    private Integer githubFollowers;

    @Column
    private Integer githubFollowing;

    @Column
    private Integer githubContributions;

    @Column
    private Integer githubTotalStars;

    @Column
    private Integer githubTotalForks;

    @Column(columnDefinition = "TEXT")
    private String githubPinnedRepos;

    @Column(columnDefinition = "TEXT")
    private String githubRawJson;

    @Column
    private LocalDateTime githubLastFetched;

    @Column
    private String linkedinUrl;

    @Column
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column
    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
