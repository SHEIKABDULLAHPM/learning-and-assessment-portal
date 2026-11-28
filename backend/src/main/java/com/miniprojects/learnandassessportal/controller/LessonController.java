package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.Lesson;
import com.miniprojects.learnandassessportal.service.LessonService;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/modules/{moduleId}/lessons")
public class LessonController {

    private final LessonService lessonService;
    private final AuthorizationPolicyService authorizationPolicyService;

    @PostMapping
    public ResponseEntity<Lesson> addLesson(
            @PathVariable Long moduleId,
            @RequestParam("title") String title,
            @RequestParam("type") String type,
            @RequestParam(value = "videoUrl", required = false) String videoUrl,
            @RequestParam(value = "pdfUrl", required = false) String pdfUrl,
            @RequestParam(value = "textContent", required = false) String textContent,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Lesson newLesson = lessonService.addLesson(moduleId, title, type, videoUrl, pdfUrl, textContent,
                userDetails.getUsername());
        return ResponseEntity.ok(newLesson);
    }

    @GetMapping
    public ResponseEntity<List<Lesson>> getLessons(@PathVariable Integer moduleId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        // ONE gate for both module shapes. This used to branch on whether the module had
        // a level AND at least one lesson: a legacy (level-less) module fell back to a
        // plain course-access check, which skipped the sequential unlock
        // (assertModuleUnlocked) the module listing and every other content read enforce —
        // so a direct moduleId GET returned the lessons of a module the student had not
        // reached yet. assertModuleAccess applies course enrolment, level publication +
        // progression, and the legacy sequential unlock; staff keep full access.
        authorizationPolicyService.assertModuleAccess(moduleId, userDetails.getUsername());
        return ResponseEntity.ok(lessonService.getLessonsByModule(moduleId));
    }

    @PutMapping("/{lessonId}")
    public ResponseEntity<Lesson> updateLesson(
            @PathVariable Long moduleId,
            @PathVariable Long lessonId,
            @RequestParam("title") String title,
            @RequestParam("type") String type,
            @RequestParam(value = "videoUrl", required = false) String videoUrl,
            @RequestParam(value = "pdfUrl", required = false) String pdfUrl,
            @RequestParam(value = "textContent", required = false) String textContent,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Lesson updated = lessonService.updateLesson(lessonId, title, type, videoUrl, pdfUrl, textContent,
                userDetails.getUsername());
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{lessonId}")
    public ResponseEntity<String> deleteLesson(
            @PathVariable Long moduleId,
            @PathVariable Long lessonId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        lessonService.deleteLesson(lessonId, userDetails.getUsername());
        return ResponseEntity.ok("Lesson deleted successfully");
    }
}
