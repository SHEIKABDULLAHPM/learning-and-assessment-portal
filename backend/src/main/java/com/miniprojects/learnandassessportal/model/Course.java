package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.miniprojects.learnandassessportal.security.UrlEncryptionService;
import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Entity
@Table(name = "Courses")
@Data
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class Course {
    @Id
    // IDENTITY matches every other entity and the AUTO_INCREMENT primary key in
    // MySQL. The previous bare @GeneratedValue (AUTO) made Hibernate emulate a
    // sequence through the courses_seq table, which handed out negative IDs.
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer courseId;

    @JsonProperty("encryptedId")
    public String getEncryptedId() {
        return UrlEncryptionService.encryptCourseStatic(this.courseId);
    }

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    private String category;
    private String thumbnail;

    @ManyToOne
    @JoinColumn(name = "instructor_id", nullable = false)
    private User instructor;

    private LocalDateTime createdAt = LocalDateTime.now();
}
