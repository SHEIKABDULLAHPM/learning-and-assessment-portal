package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "practice_problems")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class PracticeProblem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long problemId;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Difficulty difficulty;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Platform platform;

    private String platformUrl;

    @Column(columnDefinition = "TEXT")
    private String starterCode;

    @Column(columnDefinition = "TEXT")
    private String examples;

    @Column(columnDefinition = "TEXT")
    private String constraints;

    @Column(columnDefinition = "TEXT")
    private String sampleInput;

    @Column(columnDefinition = "TEXT")
    private String expectedOutput;

    private String tags;

    private Integer problemOrder;

    private String category;

    private String slug;

    private String methodName;

    private String returnType;

    @Column(columnDefinition = "TEXT")
    private String parameterDef;

    @Column(columnDefinition = "TEXT")
    private String inputFormat;

    @Column(columnDefinition = "TEXT")
    private String outputFormat;

    @Column(columnDefinition = "TEXT")
    private String explanation;

    @Builder.Default
    private Double timeLimit = 2.0;

    @Builder.Default
    private Integer memoryLimit = 262144;

    @Builder.Default
    private Boolean isPublished = true;

    /**
     * Soft-delete flag. The practice library is platform-global, so removing a problem
     * must never destroy another cohort's student work: an "archived" problem disappears
     * from every listing and is no longer runnable, while its row, its test cases and
     * every {@code practice_submissions} record are preserved.
     */
    @Builder.Default
    @Column(name = "archived", nullable = false)
    private Boolean archived = false;

    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();

    public enum Difficulty {
        EASY, MEDIUM, HARD
    }

    public enum Platform {
        LEETCODE, HACKERRANK, NEETCODE, CUSTOM
    }
}
