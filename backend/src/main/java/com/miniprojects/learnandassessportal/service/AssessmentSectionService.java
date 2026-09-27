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
import java.time.LocalDateTime;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;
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
    private final AssessmentSectionProgressService sectionProgressService;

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

        applySectionSettings(section, request);

        return SectionResponse.from(sectionRepository.save(section));
    }

    /**
     * Writes this section's OWN settings onto this section ONLY.
     *
     * Every field is assigned unconditionally from the request, so a null in the
     * payload means "inherit the assessment-level value" (a cleared override).
     * Because this only ever touches the single {@code section} instance it is
     * given, it is structurally impossible for one section's settings to be
     * applied to — or overwrite — another section's settings.
     */
    private void applySectionSettings(AssessmentSection section, AssessmentSectionRequest request) {
        // Validate BEFORE persisting, for whatever the client actually sent. A provided
        // value must be in range; an absent key is simply not applied (see the per-field
        // guards at the bottom), and an explicit null clears the override so the field
        // falls back to the assessment-level default.
        if (request.getNegativeMarking() != null
                && (request.getNegativeMarking() < 0d || request.getNegativeMarking() > 100d)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Negative marking must be between 0 and 100 (a percentage of the question's marks)");
        }
        if (request.getMarksPerQuestion() != null && request.getMarksPerQuestion() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Marks per question must be at least 1");
        }
        if (request.getQuestionsPerAttempt() != null && request.getQuestionsPerAttempt() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Questions per attempt must be at least 1");
        }
        if (request.getTimeLimitMinutes() != null && request.getTimeLimitMinutes() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Time limit must be at least 1 minute");
        }
        if (request.getPassMarks() != null
                && (request.getPassMarks() < 0d || request.getPassMarks() > 100d)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Passing percentage must be between 0 and 100");
        }
        if (request.getMaxMarks() != null && request.getMaxMarks() < 0d) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Max marks cannot be negative");
        }
        // Apply each setting ONLY when the client actually sent that key. Validation above
        // still runs for whatever was sent (a provided value must be in range), but an
        // ABSENT key must not null out the stored value — that was the destructive bug.
        Set<String> provided = request.getProvidedSettings();
        if (provided.contains("maxMarks")) section.setMaxMarks(request.getMaxMarks());
        if (provided.contains("negativeMarking")) section.setNegativeMarking(request.getNegativeMarking());
        if (provided.contains("marksPerQuestion")) section.setMarksPerQuestion(request.getMarksPerQuestion());
        if (provided.contains("questionsPerAttempt")) section.setQuestionsPerAttempt(request.getQuestionsPerAttempt());
        if (provided.contains("timeLimitMinutes")) section.setTimeLimitMinutes(request.getTimeLimitMinutes());
        if (provided.contains("passMarks")) section.setPassMarks(request.getPassMarks());
        if (provided.contains("questionRandomizationEnabled")) section.setQuestionRandomizationEnabled(request.getQuestionRandomizationEnabled());
        if (provided.contains("availableFrom")) section.setAvailableFrom(request.getAvailableFrom());
        if (provided.contains("availableTo")) section.setAvailableTo(request.getAvailableTo());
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

        // categoryId / typeId are partial updates like every other structural field above
        // (null = leave unchanged). They used to be re-resolved whenever EITHER was
        // present, so a PUT carrying only a typeId silently wiped the section's category;
        // the section then fell back to the ASSESSMENT's category via
        // QuestionFormatResolver.fromSection, quietly changing which question format the
        // section accepted. Settings below remain full-replace (null = inherit).
        if (request.getCategoryId() != null) {
            section.setCategory(resolveCategory(request.getCategoryId()));
        }

        if (request.getTypeId() != null) {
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

        // Per-section settings are applied FIELD BY FIELD, using the request's record of
        // which keys the client actually sent:
        //   absent        -> leave the stored value untouched
        //   explicit null -> clear the override (how the UI resets a field to "Inherit")
        //
        // This used to be applied unconditionally, so a body carrying only some keys — or
        // an empty {} — silently nulled EVERY setting and destroyed the section's scoring
        // configuration. Each Instructor UI deliberately sends a partial payload (the
        // scoring editor omits maxMarks, the section modal omits marksPerQuestion), so
        // per-field application is also the only contract both of them can satisfy.
        applySectionSettings(section, request);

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
        if (sections.isEmpty()) return;
        // uq_section_assessment_order is UNIQUE (assessment_id, display_order), so
        // compacting to 1..n in a single pass collides with the orders still stored on
        // the later rows (3,1,2 -> the first row wants 1 while another row still holds 1)
        // and failed with a constraint violation — which is why every reorder, and every
        // deleteSection (it ends by calling this), could 500. Park every row on a
        // disjoint negative range, flush, then write the final compacted order.
        for (int i = 0; i < sections.size(); i++) {
            sections.get(i).setDisplayOrder(-(i + 1));
        }
        sectionRepository.saveAll(sections);
        sectionRepository.flush();
        for (int i = 0; i < sections.size(); i++) {
            sections.get(i).setDisplayOrder(i + 1);
        }
        sectionRepository.saveAll(sections);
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
            Long assessmentId, Long sectionId, Integer studentId) {
        AssessmentSection section = sectionRepository.findById(sectionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Section not found"));

        if (!section.getAssessment().getAssessmentId().equals(assessmentId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Section does not belong to this assessment");
        }

        if (!section.getEnabled()) {
            return SectionAvailability.LOCKED;
        }

        // A section is independently configured, so it can carry its own availability
        // window. Outside that window the section is not open for the student regardless
        // of the navigation mode. A null bound means "no bound on that side", which is how
        // a section that never overrides inherits the assessment's behaviour.
        LocalDateTime now = LocalDateTime.now();
        if (section.getAvailableFrom() != null && now.isBefore(section.getAvailableFrom())) {
            return SectionAvailability.LOCKED;
        }
        if (section.getAvailableTo() != null && now.isAfter(section.getAvailableTo())) {
            return SectionAvailability.LOCKED;
        }

        // A section with its own time limit closes once the student has spent the whole
        // budget on this attempt, whatever the navigation mode: the budget is a property
        // of the section, not of how the student is allowed to move around. This must be
        // evaluated BEFORE the FREE shortcut below, otherwise a FREE section would stay
        // AVAILABLE forever and the student would only discover the exhausted budget as a
        // 409 on their next write.
        //
        // Checked after the configured window and the enabled flag so an out-of-window or
        // disabled section reports LOCKED for that reason instead.
        if (studentId != null && sectionProgressService.isSectionTimeExhausted(assessmentId, sectionId, studentId)) {
            return SectionAvailability.LOCKED;
        }

        // If FREE navigation, section is available if enabled
        if (section.getNavigationMode() == AssessmentSection.NavigationMode.FREE) {
            return SectionAvailability.AVAILABLE;
        }

        // SEQUENTIAL navigation: check if all prior sections are completed.
        //
        // The attempt is resolved from the session, never from the request. Taking it from
        // the client made this read report every prior section as unanswered whenever the
        // attempt was omitted (the submission query matches on attempt id, so a null one
        // can never match) — locking a SEQUENTIAL section for a student who had in fact
        // finished the earlier one.
        Long attemptId = sectionProgressService.resolveActiveAttemptId(assessmentId, studentId);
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
        // Ownership is checked UNCONDITIONALLY. This block used to be wrapped in
        // `if (assessment.getCourse() != null)`, so on a course-less assessment every
        // caller reaching createSection / updateSection / deleteSection / reorderSections
        // skipped authorization entirely. It also dereferenced getInstructor() unguarded,
        // which NPE'd (500) on an assessment with no instructor.
        User caller = userRepository.findByEmail(callerEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (caller.getRole() == User.Role.ADMIN) return assessment;
        User owner = assessment.getInstructor();
        if (owner == null || !owner.getUserId().equals(caller.getUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this assessment");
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
