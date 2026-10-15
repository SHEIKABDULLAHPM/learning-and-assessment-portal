package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "code_reviews")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class CodeReviewQuery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "sessionEpoch", "authId"})
    private User student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "instructor_id")
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "sessionEpoch", "authId"})
    private User instructor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id")
    @JsonIgnoreProperties({"instructor"})
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assessment_id")
    @JsonIgnoreProperties({"questions"})
    private Assessment assessment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "result_id")
    @JsonIgnoreProperties({"assessment", "student", "attempt"})
    private AssessmentResult assessmentResult;

    @Column(nullable = false)
    private String title;

    @Column(name = "code_snippet", columnDefinition = "LONGTEXT", nullable = false)
    private String codeSnippet;

    @Column(nullable = false, length = 50)
    @Builder.Default
    private String language = "java";

    @Column(columnDefinition = "LONGTEXT", nullable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private CodeReviewStatus status = CodeReviewStatus.OPEN;

    @Column(name = "test_score")
    private Double testScore;

    @Column(name = "test_max_score")
    private Double testMaxScore;

    @Column(name = "test_percentage")
    private Double testPercentage;

    @Column(name = "test_passed")
    private Boolean testPassed;

    @Column(name = "instructor_comments", columnDefinition = "LONGTEXT")
    private String instructorComments;

    @Column(name = "instructor_solution", columnDefinition = "LONGTEXT")
    private String instructorSolution;

    @Column(name = "slot_timing", length = 100)
    private String slotTiming;

    @Column(name = "course_name_with_level", length = 255)
    private String courseNameWithLevel;

    @Column(name = "question_id")
    private Long questionId;

    @Column(name = "question_number")
    private Integer questionNumber;

    @Column(name = "question_title")
    private String questionTitle;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();

    @OneToMany(mappedBy = "reviewQuery", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("createdAt ASC")
    @Builder.Default
    private List<CodeReviewMessage> messages = new ArrayList<>();
}
