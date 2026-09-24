package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "assessment_types")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class AssessmentType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long typeId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    @JsonIgnoreProperties({"types"})
    private AssessmentCategory category;

    @Column(nullable = false)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    @Builder.Default
    private Boolean enabled = true;

    @Column(nullable = false)
    @Builder.Default
    private Integer displayOrder = 0;

    @Column(columnDefinition = "TEXT")
    private String configJson;

    // Comma-separated compiler ids permitted for this type (e.g. "java,python3").
    // Blank/null means the Admin permits all compilers under this type.
    @Column(columnDefinition = "TEXT")
    private String allowedCompilers;

    /** Returns the lowercase trimmed list of permitted compilers; empty list = all permitted. */
    public List<String> getAllowedCompilerList() {
        if (allowedCompilers == null || allowedCompilers.isBlank()) {
            return java.util.Collections.emptyList();
        }
        return java.util.Arrays.stream(allowedCompilers.split(","))
                .map(s -> s.trim())
                .filter(s -> !s.isEmpty())
                .map(s -> s.toLowerCase())
                .distinct()
                .collect(java.util.stream.Collectors.toList());
    }

    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}