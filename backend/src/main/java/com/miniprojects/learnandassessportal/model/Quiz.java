package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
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
    @JoinColumn(name = "module_id", nullable = false)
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

    @Column(nullable = false)
    private Boolean published = true;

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

    public Boolean getPublished() { return published != null ? published : true; }
    public void setPublished(Boolean published) { this.published = published != null ? published : true; }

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