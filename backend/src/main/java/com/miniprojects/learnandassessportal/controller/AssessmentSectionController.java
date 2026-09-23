package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest;
import com.miniprojects.learnandassessportal.dto.SectionResponse;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.AssessmentSectionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/assessments/{assessmentId}/sections")
@RequiredArgsConstructor
public class AssessmentSectionController {

    private final AssessmentSectionService sectionService;
    private final UserRepository userRepository;

    /** List all sections for an assessment (admin/instructor). */
    @GetMapping
    public ResponseEntity<List<SectionResponse>> listSections(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        String email = resolveEmail(userDetails);
        return ResponseEntity.ok(sectionService.getSections(assessmentId, email));
    }

    /** List only enabled sections (used by student-facing endpoints). */
    @GetMapping("/enabled")
    public ResponseEntity<List<SectionResponse>> listEnabledSections(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        String email = resolveEmail(userDetails);
        return ResponseEntity.ok(sectionService.getEnabledSections(assessmentId, email));
    }

    /** Get a single section by ID. */
    @GetMapping("/{sectionId}")
    public ResponseEntity<SectionResponse> getSection(
            @PathVariable Long assessmentId,
            @PathVariable Long sectionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        String email = resolveEmail(userDetails);
        return ResponseEntity.ok(sectionService.getSection(sectionId, email));
    }

    /** Create a new section within an assessment. */
    @PostMapping
    public ResponseEntity<SectionResponse> createSection(
            @PathVariable Long assessmentId,
            @RequestBody AssessmentSectionRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        String email = resolveEmail(userDetails);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(sectionService.createSection(assessmentId, request, email));
    }

    /** Update an existing section. */
    @PutMapping("/{sectionId}")
    public ResponseEntity<SectionResponse> updateSection(
            @PathVariable Long assessmentId,
            @PathVariable Long sectionId,
            @RequestBody AssessmentSectionRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        String email = resolveEmail(userDetails);
        return ResponseEntity.ok(sectionService.updateSection(sectionId, request, email));
    }

    /** Delete a section. Questions are detached, not deleted. */
    @DeleteMapping("/{sectionId}")
    public ResponseEntity<Map<String, String>> deleteSection(
            @PathVariable Long assessmentId,
            @PathVariable Long sectionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        String email = resolveEmail(userDetails);
        sectionService.deleteSection(sectionId, email);
        return ResponseEntity.ok(Map.of("message", "Section deleted successfully"));
    }

    /** Reorder sections to compact display_order values. */
    @PostMapping("/reorder")
    public ResponseEntity<Map<String, String>> reorderSections(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        String email = resolveEmail(userDetails);
        sectionService.reorderSections(assessmentId, email);
        return ResponseEntity.ok(Map.of("message", "Sections reordered successfully"));
    }

    /** Calculate section availability for the caller's attempt. */
    @GetMapping("/{sectionId}/availability")
    public ResponseEntity<Map<String, Object>> getSectionAvailability(
            @PathVariable Long assessmentId,
            @PathVariable Long sectionId,
            @RequestParam(required = false) Long attemptId,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        var availability = sectionService.calculateSectionAvailability(
                assessmentId, sectionId, attemptId, student.getUserId());
        return ResponseEntity.ok(Map.of(
                "sectionId", sectionId,
                "assessmentId", assessmentId,
                "availability", availability.name()
        ));
    }

    // ─── Helpers ─────────────────────────────────────────────────

    private String resolveEmail(UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return userDetails.getUsername();
    }

    private User resolveStudent(UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
    }
}
