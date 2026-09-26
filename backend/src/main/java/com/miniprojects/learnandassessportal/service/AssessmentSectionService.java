package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest;
import com.miniprojects.learnandassessportal.dto.SectionResponse;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AssessmentSectionService {

    private final AssessmentSectionRepository sectionRepository;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentCategoryRepository categoryRepository;
    private final AssessmentTypeRepository typeRepository;
    private final AssessmentQuestionRepository questionRepository;
    private final UserRepository userRepository;

    /** Get all sections for an assessment, ordered by display_order. */
    @Transactional
    public List<SectionResponse> getSections(Long assessmentId, String callerEmail) {
        getOwnedAssessment(assessmentId, callerEmail);
        // Multi-section invariant: every assessment has at least one (default) section.
        // Existing assessments created before default sections were introduced may have
        // none — lazily backfill the default so the UI never shows a phantom "no sections"
        // state and the documented "a default section will be created automatically" holds.
        if (sectionRepository.countByAssessment_AssessmentId(assessmentId) == 0) {
            ensureDefaultSection(assessmentId);
        }
        return sectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(assessmentId).stream()
                .map(s -> SectionResponse.from(s, questionRepository.countBySection_SectionId(s.getSectionId())))
                .collect(Collectors.toList());
    }

    /** Get only enabled sections for an assessment. */
    @Transactional
    public List<SectionResponse> getEnabledSections(Long assessmentId, String callerEmail) {
        getOwnedAssessment(assessmentId, callerEmail);
        if (sectionRepository.countByAssessment_AssessmentId(assessmentId) == 0) {
            ensureDefaultSection(assessmentId);
        }
        return sectionRepository.findByAssessment_AssessmentIdAndEnabledTrueOrderByDisplayOrderAsc(assessmentId).stream()
                .map(s -> SectionResponse.from(s, questionRepository.countBySection_SectionId(s.getSectionId())))
                .collect(Collectors.toList());
    }

    /** Get a single section by ID. */
    @Transactional(readOnly = true)
    public SectionResponse getSection(Long sectionId, String callerEmail) {
        AssessmentSection section = sectionRepository.findById(sectionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Section not found"));
        getOwnedAssessment(section.getAssessment().getAssessmentId(), callerEmail);
        return SectionResponse.from(section);
    }

    /** Create a new section within an assessment. */
    @Transactional
    public SectionResponse createSection(Long assessmentId, AssessmentSectionRequest request, String callerEmail) {
        Assessment assessment = getOwnedAssessment(assessmentId, callerEmail);

        if (request.getTitle() == null || request.getTitle().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Section title is required");
        }

        // Determine display order
        int displayOrder = request.getDisplayOrder() != null
                ? request.getDisplayOrder()
                : sectionRepository.findMaxDisplayOrder(assessmentId) + 1;

        // Check for duplicate order
        sectionRepository.findByAssessment_AssessmentIdAndDisplayOrder(assessmentId, displayOrder)
                .ifPresent(existing -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "A section with display order " + displayOrder + " already exists. Reorder sections first.");
                });

        AssessmentCategory category = resolveCategory(request.getCategoryId());
        AssessmentType type = resolveType(request.getTypeId());

        AssessmentSection section = AssessmentSection.builder()
                .assessment(assessment)
                .title(request.getTitle().trim())
                .description(request.getDescription())
                .category(category)
                .type(type)
                .displayOrder(displayOrder)
                .navigationMode(parseNavigationMode(request.getNavigationMode()))
                .enabled(request.getEnabled() != null ? request.getEnabled() : true)
                .build();

        return SectionResponse.from(sectionRepository.save(section));
    }

    /** Update an existing section. */
    @Transactional
    public SectionResponse updateSection(Long sectionId, AssessmentSectionRequest request, String callerEmail) {
        AssessmentSection section = sectionRepository.findById(sectionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Section not found"));
        getOwnedAssessment(section.getAssessment().getAssessmentId(), callerEmail);

        if (request.getTitle() != null) {
            if (request.getTitle().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Section title cannot be blank");
            }
            section.setTitle(request.getTitle().trim());
        }

        if (request.getDescription() != null) {
            section.setDescription(request.getDescription());
        }

        if (request.getCategoryId() != null || (request.getCategoryId() == null && request.getTypeId() != null)) {
            section.setCategory(resolveCategory(request.getCategoryId()));
        }

        if (request.getTypeId() != null || (request.getTypeId() == null && request.getCategoryId() != null)) {
            section.setType(resolveType(request.getTypeId()));
        }

        if (request.getDisplayOrder() != null && !request.getDisplayOrder().equals(section.getDisplayOrder())) {
            // Check for duplicate at new order
            sectionRepository.findByAssessment_AssessmentIdAndDisplayOrder(
                    section.getAssessment().getAssessmentId(), request.getDisplayOrder())
                    .ifPresent(existing -> {
                        if (!existing.getSectionId().equals(sectionId)) {
                            throw new ResponseStatusException(HttpStatus.CONFLICT,
                                    "A section with display order " + request.getDisplayOrder() + " already exists");
                        }
                    });
            section.setDisplayOrder(request.getDisplayOrder());
        }

        if (request.getNavigationMode() != null) {
            section.setNavigationMode(parseNavigationMode(request.getNavigationMode()));
        }

        if (request.getEnabled() != null) {
            section.setEnabled(request.getEnabled());
        }

        return SectionResponse.from(sectionRepository.save(section));
    }

    /** Delete a section and reassign its questions to null (they stay on the assessment). */
    @Transactional
    public void deleteSection(Long sectionId, String callerEmail) {
        AssessmentSection section = sectionRepository.findById(sectionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Section not found"));
        getOwnedAssessment(section.getAssessment().getAssessmentId(), callerEmail);

        // Detach questions from this section (set section_id = null) rather than cascade-delete
        questionRepository.findBySection_SectionId(sectionId)
                .forEach(q -> {
                    q.setSection(null);
                    questionRepository.save(q);
                });

        sectionRepository.delete(section);

        // Reorder remaining sections to fill gaps
        reorderSections(section.getAssessment().getAssessmentId(), callerEmail);
    }

    /**
     * Reorder sections: compact display_order to 1,2,3...
     * Ownership-gated (any authenticated user could previously reorder another
     * assessment's sections through POST /sections/reorder).
     */
    @Transactional
    public void reorderSections(Long assessmentId, String callerEmail) {
        getOwnedAssessment(assessmentId, callerEmail);
        List<AssessmentSection> sections = sectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(assessmentId);
        for (int i = 0; i < sections.size(); i++) {
            AssessmentSection s = sections.get(i);
            int expectedOrder = i + 1;
            if (!s.getDisplayOrder().equals(expectedOrder)) {
                s.setDisplayOrder(expectedOrder);
                sectionRepository.save(s);
            }
        }
    }

    /** Ensure at least one section exists for an assessment. Called during assessment creation. */
    @Transactional
    public AssessmentSection ensureDefaultSection(Long assessmentId) {
        return sectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(assessmentId)
                .stream()
                .findFirst()
                .orElseGet(() -> {
                    Assessment assessment = assessmentRepository.findById(assessmentId)
                            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
                    AssessmentSection defaultSection = AssessmentSection.builder()
                            .assessment(assessment)
                            .title(assessment.getTitle())
                            .displayOrder(1)
                            .navigationMode(AssessmentSection.NavigationMode.FREE)
                            .enabled(true)
                            .build();
                    return sectionRepository.save(defaultSection);
                });
    }

    /** Check if an assessment has multiple sections. */
    public boolean hasMultipleSections(Long assessmentId) {
        return sectionRepository.countByAssessment_AssessmentId(assessmentId) > 1;
    }

    /** Get the section count for an assessment. */
    public long getSectionCount(Long assessmentId) {
        return sectionRepository.countByAssessment_AssessmentId(assessmentId);
    }

    /** Calculate section availability for a student's attempt. */
    @Transactional(readOnly = true)
    public SectionAvailability calculateSectionAvailability(
            Long assessmentId, Long sectionId, Long attemptId, Integer studentId) {
        AssessmentSection section = sectionRepository.findById(sectionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Section not found"));

        if (!section.getAssessment().getAssessmentId().equals(assessmentId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Section does not belong to this assessment");
        }

        if (!section.getEnabled()) {
            return SectionAvailability.LOCKED;
        }

        // If FREE navigation, section is available if enabled
        if (section.getNavigationMode() == AssessmentSection.NavigationMode.FREE) {
            return SectionAvailability.AVAILABLE;
        }

        // SEQUENTIAL navigation: check if all prior sections are completed
        List<AssessmentSection> allSections = sectionRepository
                .findByAssessment_AssessmentIdAndEnabledTrueOrderByDisplayOrderAsc(assessmentId);

        for (AssessmentSection prior : allSections) {
            if (prior.getDisplayOrder() >= section.getDisplayOrder()) {
                break;
            }
            if (!isSectionCompleted(assessmentId, prior.getSectionId(), attemptId, studentId)) {
                return SectionAvailability.LOCKED;
            }
        }

        return SectionAvailability.AVAILABLE;
    }

    /** Check if a specific section is completed for a student's attempt. */
    private boolean isSectionCompleted(Long assessmentId, Long sectionId, Long attemptId, Integer studentId) {
        // A section is completed if all questions belonging to it have submissions
        List<AssessmentQuestion> sectionQuestions = questionRepository.findBySection_SectionId(sectionId);
        if (sectionQuestions.isEmpty()) {
            return true; // No questions = considered complete
        }

        // Count questions that have submissions for this attempt
        long submittedCount = questionRepository.countBySection_SectionIdAndSubmissionExists(
                sectionId, attemptId, studentId);

        return submittedCount >= sectionQuestions.size();
    }

    // ─── Helper methods ──────────────────────────────────────────

    private Assessment getOwnedAssessment(Long assessmentId, String callerEmail) {
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        // Verify caller has access to this assessment's course
        if (assessment.getCourse() != null) {
            User caller = userRepository.findByEmail(callerEmail)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
            if (caller.getRole() != User.Role.ADMIN) {
                // Instructors can only manage assessments on their assigned courses
                if (!assessment.getInstructor().getUserId().equals(caller.getUserId())) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this assessment");
                }
            }
        }
        return assessment;
    }

    private AssessmentCategory resolveCategory(Long categoryId) {
        if (categoryId == null) return null;
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));
    }

    private AssessmentType resolveType(Long typeId) {
        if (typeId == null) return null;
        return typeRepository.findById(typeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Type not found"));
    }

    private AssessmentSection.NavigationMode parseNavigationMode(String mode) {
        if (mode == null || mode.isBlank()) return AssessmentSection.NavigationMode.FREE;
        try {
            return AssessmentSection.NavigationMode.valueOf(mode.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid navigation mode: " + mode + ". Must be FREE or SEQUENTIAL");
        }
    }

    public enum SectionAvailability {
        LOCKED,
        AVAILABLE,
        IN_PROGRESS,
        COMPLETED
    }
}
