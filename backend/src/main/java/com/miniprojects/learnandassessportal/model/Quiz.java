package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.miniprojects.learnandassessportal.security.UrlEncryptionService;
import jakarta.persistence.*;
import java.util.List;

@Entity
@Table(name = "Quizzes")
@JsonIgnoreProperties(ignoreUnknown = true)
public class Quiz {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long quizId;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @ManyToOne
    @JoinColumn(name = "module_id")
    @JsonIgnore
    private Module module;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "level_id")
    @JsonIgnoreProperties({"course"})
    private CourseLevel level;

    @Column(name = "questions_per_attempt")
    private Integer questionsPerAttempt;

    /** Quiz time limit in minutes. NULL/0 = no time limit. */
    @Column(name = "duration_minutes")
    private Integer durationMinutes;

    /**
     * Publication state. A newly created quiz is a DRAFT by default and must be
     * published explicitly before students can take it.
     *
     * <p>This previously defaulted to {@code true}. Because both student quiz paths
     * select the highest-quizId <em>published</em> quiz for a level, creating a new
     * (still empty) quiz instantly made it the level's active quiz for every
     * student, withdrawing the quiz they were actually using mid-build.
     */
    @Column(nullable = false)
    private Boolean published = false;

    @Column(name = "marks_per_question", nullable = false)
    private Integer marksPerQuestion = 1;

    @Column(name = "passing_percentage", nullable = false)
    private Double passingPercentage = 50.0;

    @Transient
    private Integer poolSize;

    @OneToMany(mappedBy = "quiz", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Question> questions;

    public Quiz() {}

    public Long getQuizId() { return quizId; }
    public void setQuizId(Long quizId) { this.quizId = quizId; }

    @JsonProperty("encryptedId")
    public String getEncryptedId() {
        return UrlEncryptionService.encryptQuizStatic(this.quizId);
    }

    @JsonProperty("encryptedQuizId")
    public String getEncryptedQuizId() {
        return UrlEncryptionService.encryptQuizStatic(this.quizId);
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public Module getModule() { return module; }
    public void setModule(Module module) { this.module = module; }

    public CourseLevel getLevel() { return level; }
    public void setLevel(CourseLevel level) { this.level = level; }

    public Integer getQuestionsPerAttempt() { return questionsPerAttempt; }
    public void setQuestionsPerAttempt(Integer questionsPerAttempt) { this.questionsPerAttempt = questionsPerAttempt; }

    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }

    public Integer getPoolSize() { return poolSize; }
    public void setPoolSize(Integer poolSize) { this.poolSize = poolSize; }

    public Boolean getPublished() { return published != null ? published : false; }
    public void setPublished(Boolean published) { this.published = published != null ? published : false; }

    public Integer getMarksPerQuestion() { return marksPerQuestion != null && marksPerQuestion > 0 ? marksPerQuestion : 1; }
    public void setMarksPerQuestion(Integer marksPerQuestion) { this.marksPerQuestion = marksPerQuestion; }

    public Double getPassingPercentage() { return passingPercentage != null ? passingPercentage : 50.0; }
    public void setPassingPercentage(Double passingPercentage) { this.passingPercentage = passingPercentage; }

    @Transient
    public Integer getTotalMarks() {
        int count = questionsPerAttempt != null && questionsPerAttempt > 0
                ? questionsPerAttempt
                : (questions != null ? questions.size() : 0);
        return count * getMarksPerQuestion();
    }

    public List<Question> getQuestions() { return questions; }
    public void setQuestions(List<Question> questions) {
        this.questions = questions;
        if (questions != null) {
            for(Question q : questions) {
                q.setQuiz(this);
            }
        }
    }
}