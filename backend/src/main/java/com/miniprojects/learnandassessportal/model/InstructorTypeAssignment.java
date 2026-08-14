package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "instructor_type_assignments", uniqueConstraints = {
    @UniqueConstraint(name = "uk_user_type", columnNames = {"user_id", "type_id"})
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InstructorTypeAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(optional = false)
    @JoinColumn(name = "type_id", nullable = false)
    private AssessmentType type;

    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();
}
