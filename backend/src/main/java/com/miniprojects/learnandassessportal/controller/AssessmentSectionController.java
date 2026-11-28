package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest;
import com.miniprojects.learnandassessportal.dto.SectionResponse;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.AssessmentSectionProgressService;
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
    private final AssessmentSectionProgressService sectionProgressService;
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

    /** Calculate section availability for the caller's own current attempt. */
    @GetMapping("/{sectionId}/availability")
    public ResponseEntity<Map<String, Object>> getSectionAvailability(
            @PathVariable Long assessmentId,
            @PathVariable Long sectionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        var availability = sectionService.calculateSectionAvailability(
                assessmentId, sectionId, student.getUserId());
        return ResponseEntity.ok(Map.of(
                "sectionId", sectionId,
                "assessmentId", assessmentId,
                "availability", availability.name()
        ));
    }

    // ─── Per-section clock (V070) ───────────────────────────────
    // Time is measured by the server: each call accrues the interval since the stored
    // last-entered timestamp. The client sends only which attempt and section it is in.

    /** Mark the student as being inside a section; starts or continues its clock. */
    @PostMapping("/{sectionId}/time/enter")
    public ResponseEntity<AssessmentSectionProgressService.SectionTimeState> enterSection(
            @PathVariable Long assessmentId,
            @PathVariable Long sectionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(sectionProgressService.enterSection(
                assessmentId, sectionId, resolveStudent(userDetails).getUserId()));
    }

    /** Charge elapsed time without changing whether the student is inside the section. */
    @PostMapping("/{sectionId}/time/heartbeat")
    public ResponseEntity<AssessmentSectionProgressService.SectionTimeState> heartbeatSection(
            @PathVariable Long assessmentId,
            @PathVariable Long sectionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(sectionProgressService.heartbeat(
                assessmentId, sectionId, resolveStudent(userDetails).getUserId()));
    }

    /** Stop the clock. Time already spent stays spent. */
    @PostMapping("/{sectionId}/time/leave")
    public ResponseEntity<AssessmentSectionProgressService.SectionTimeState> leaveSection(
            @PathVariable Long assessmentId,
            @PathVariable Long sectionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(sectionProgressService.leaveSection(
                assessmentId, sectionId, resolveStudent(userDetails).getUserId()));
    }

    /** Read-only clock status. Never accrues time. */
    @GetMapping("/{sectionId}/time")
    public ResponseEntity<AssessmentSectionProgressService.SectionTimeState> getSectionTime(
            @PathVariable Long assessmentId,
            @PathVariable Long sectionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(sectionProgressService.getSectionTimeState(
                assessmentId, sectionId, resolveStudent(userDetails).getUserId()));
    }

    /** Every section's clock for one attempt, for the exam shell's section list. */
    @GetMapping("/time")
    public ResponseEntity<List<AssessmentSectionProgressService.SectionTimeState>> listSectionTimes(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(sectionProgressService.listSectionTimeStates(
                assessmentId, resolveStudent(userDetails).getUserId()));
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
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        // Defence in depth: every caller of this helper is a student-facing section
        // endpoint (availability + per-section clock). The URL layer restricts those to
        // STUDENT, but an instructor/admin principal must never be treated as the
        // student whose clock is being charged, so the role is re-checked (F-7).
        if (user.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only students can access section timing");
        }
        return user;
    }
}
