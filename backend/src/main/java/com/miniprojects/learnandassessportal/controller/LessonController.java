package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.Lesson;
import com.miniprojects.learnandassessportal.service.LessonService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/modules/{moduleId}/lessons")
public class LessonController {

    @Autowired
    private LessonService lessonService;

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
    public ResponseEntity<List<Lesson>> getLessons(@PathVariable Integer moduleId) {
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
