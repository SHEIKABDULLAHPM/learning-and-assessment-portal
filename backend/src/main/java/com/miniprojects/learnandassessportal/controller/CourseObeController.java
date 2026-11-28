package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.obe.BloomLevelResponse;
import com.miniprojects.learnandassessportal.dto.obe.CloPoMappingResponse;
import com.miniprojects.learnandassessportal.dto.obe.CloPoMappingSetRequest;
import com.miniprojects.learnandassessportal.dto.obe.CourseLearningOutcomeRequest;
import com.miniprojects.learnandassessportal.dto.obe.CourseLearningOutcomeResponse;
import com.miniprojects.learnandassessportal.dto.obe.CourseObeSnapshotResponse;
import com.miniprojects.learnandassessportal.dto.obe.CourseTopicRequest;
import com.miniprojects.learnandassessportal.dto.obe.CourseTopicResponse;
import com.miniprojects.learnandassessportal.dto.obe.LearningObjectiveCloMappingResponse;
import com.miniprojects.learnandassessportal.dto.obe.LearningObjectiveRequest;
import com.miniprojects.learnandassessportal.dto.obe.LearningObjectiveResponse;
import com.miniprojects.learnandassessportal.dto.obe.ObjectiveCloMappingSetRequest;
import com.miniprojects.learnandassessportal.dto.obe.ProgramOutcomeResponse;
import com.miniprojects.learnandassessportal.service.CourseObeManagementService;
import com.miniprojects.learnandassessportal.service.CourseObeReadService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Phase 3 instructor OBE administration for a single owned course.
 *
 * <p>Every endpoint is course-scoped. The URL layer already restricts
 * {@code /api/instructor/**} to INSTRUCTOR/ADMIN; ownership of the specific course
 * is enforced inside the service via {@code assertCourseOwner}, so an instructor
 * cannot read or write another instructor's outcome taxonomy by guessing a course
 * id.</p>
 *
 * <p>All responses are scalar DTOs — the OBE entities hold no JPA relations, so
 * nothing here can trigger lazy-proxy serialization.</p>
 */
@RestController
@RequestMapping("/api/instructor/courses/{courseId}/obe")
@RequiredArgsConstructor
public class CourseObeController {

    private final CourseObeManagementService courseObeManagementService;
    private final CourseObeReadService courseObeReadService;

    // ── Snapshot and reference reads ─────────────────────────────────────────

    @GetMapping
    public CourseObeSnapshotResponse getSnapshot(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return courseObeManagementService.getSnapshot(courseId, email(userDetails));
    }

    @GetMapping("/program-outcomes")
    public List<ProgramOutcomeResponse> getProgramOutcomes(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return courseObeReadService.getProgramOutcomes(courseId, email(userDetails));
    }

    @GetMapping("/bloom-levels")
    public List<BloomLevelResponse> getBloomLevels(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return courseObeReadService.getBloomLevels(courseId, email(userDetails));
    }

    // ── Topics ───────────────────────────────────────────────────────────────

    @GetMapping("/topics")
    public List<CourseTopicResponse> listTopics(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return courseObeManagementService.listTopics(courseId, email(userDetails));
    }

    @PostMapping("/topics")
    public ResponseEntity<CourseTopicResponse> createTopic(
            @PathVariable Integer courseId,
            @Valid @RequestBody CourseTopicRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(courseObeManagementService.createTopic(courseId, request, email(userDetails)));
    }

    @PutMapping("/topics/{topicId}")
    public CourseTopicResponse updateTopic(
            @PathVariable Integer courseId,
            @PathVariable Long topicId,
            @Valid @RequestBody CourseTopicRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return courseObeManagementService.updateTopic(courseId, topicId, request, email(userDetails));
    }

    @DeleteMapping("/topics/{topicId}")
    public ResponseEntity<Map<String, Object>> deleteTopic(
            @PathVariable Integer courseId,
            @PathVariable Long topicId,
            @AuthenticationPrincipal UserDetails userDetails) {
        courseObeManagementService.deleteTopic(courseId, topicId, email(userDetails));
        return ResponseEntity.ok(Map.of("message", "Course topic deleted successfully"));
    }

    // ── Course learning outcomes ─────────────────────────────────────────────

    @GetMapping("/clos")
    public List<CourseLearningOutcomeResponse> listClos(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return courseObeManagementService.listClos(courseId, email(userDetails));
    }

    @PostMapping("/clos")
    public ResponseEntity<CourseLearningOutcomeResponse> createClo(
            @PathVariable Integer courseId,
            @Valid @RequestBody CourseLearningOutcomeRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(courseObeManagementService.createClo(courseId, request, email(userDetails)));
    }

    @PutMapping("/clos/{cloId}")
    public CourseLearningOutcomeResponse updateClo(
            @PathVariable Integer courseId,
            @PathVariable Long cloId,
            @Valid @RequestBody CourseLearningOutcomeRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return courseObeManagementService.updateClo(courseId, cloId, request, email(userDetails));
    }

    @DeleteMapping("/clos/{cloId}")
    public ResponseEntity<Map<String, Object>> deleteClo(
            @PathVariable Integer courseId,
            @PathVariable Long cloId,
            @AuthenticationPrincipal UserDetails userDetails) {
        courseObeManagementService.deleteClo(courseId, cloId, email(userDetails));
        return ResponseEntity.ok(Map.of("message", "Course learning outcome deleted successfully"));
    }

    /** Complete-set replacement: the submitted list becomes the CLO's full PO mapping set. */
    @PutMapping("/clos/{cloId}/po-mappings")
    public List<CloPoMappingResponse> replaceCloPoMappings(
            @PathVariable Integer courseId,
            @PathVariable Long cloId,
            @Valid @RequestBody CloPoMappingSetRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return courseObeManagementService.replaceCloPoMappings(courseId, cloId, request, email(userDetails));
    }

    // ── Learning objectives ──────────────────────────────────────────────────

    @GetMapping("/objectives")
    public List<LearningObjectiveResponse> listObjectives(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return courseObeManagementService.listObjectives(courseId, email(userDetails));
    }

    @PostMapping("/objectives")
    public ResponseEntity<LearningObjectiveResponse> createObjective(
            @PathVariable Integer courseId,
            @Valid @RequestBody LearningObjectiveRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(courseObeManagementService.createObjective(courseId, request, email(userDetails)));
    }

    @PutMapping("/objectives/{objectiveId}")
    public LearningObjectiveResponse updateObjective(
            @PathVariable Integer courseId,
            @PathVariable Long objectiveId,
            @Valid @RequestBody LearningObjectiveRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return courseObeManagementService.updateObjective(courseId, objectiveId, request, email(userDetails));
    }

    @DeleteMapping("/objectives/{objectiveId}")
    public ResponseEntity<Map<String, Object>> deleteObjective(
            @PathVariable Integer courseId,
            @PathVariable Long objectiveId,
            @AuthenticationPrincipal UserDetails userDetails) {
        courseObeManagementService.deleteObjective(courseId, objectiveId, email(userDetails));
        return ResponseEntity.ok(Map.of("message", "Learning objective deleted successfully"));
    }

    /** Complete-set replacement: the submitted list becomes the objective's full CLO set. */
    @PutMapping("/objectives/{objectiveId}/clo-mappings")
    public List<LearningObjectiveCloMappingResponse> replaceObjectiveCloMappings(
            @PathVariable Integer courseId,
            @PathVariable Long objectiveId,
            @Valid @RequestBody ObjectiveCloMappingSetRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return courseObeManagementService.replaceObjectiveCloMappings(
                courseId, objectiveId, request, email(userDetails));
    }

    private static String email(UserDetails userDetails) {
        return userDetails == null ? null : userDetails.getUsername();
    }
}
