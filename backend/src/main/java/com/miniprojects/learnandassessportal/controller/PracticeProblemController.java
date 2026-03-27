package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import com.miniprojects.learnandassessportal.service.PracticeProblemService;
import com.miniprojects.learnandassessportal.service.PracticeProblemUploadService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * Standalone practice-problems endpoints (not tied to a course).
 * Kept at /api/practice-problems for the global problem bank.
 */
@RestController
@RequestMapping("/api/practice-problems")
public class PracticeProblemController {

    @Autowired
    private PracticeProblemService practiceProblemService;

    @Autowired
    private PracticeProblemUploadService practiceProblemUploadService;

    @GetMapping
    public List<PracticeProblem> getAllProblems() {
        return practiceProblemService.getAllProblems();
    }

    @GetMapping("/{problemId}")
    public ResponseEntity<PracticeProblem> getProblem(@PathVariable Long problemId) {
        return ResponseEntity.ok(practiceProblemService.getProblemById(problemId));
    }

    @PostMapping
    public ResponseEntity<PracticeProblem> createProblem(@RequestBody PracticeProblem problem) {
        PracticeProblem created = practiceProblemService.createProblem(problem);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{problemId}")
    public ResponseEntity<PracticeProblem> updateProblem(@PathVariable Long problemId,
                                                          @RequestBody PracticeProblem problem) {
        return ResponseEntity.ok(practiceProblemService.updateProblem(problemId, problem));
    }

    @DeleteMapping("/{problemId}")
    public ResponseEntity<?> deleteProblem(@PathVariable Long problemId) {
        practiceProblemService.deleteProblem(problemId);
        return ResponseEntity.ok("Problem deleted successfully");
    }

    @PostMapping("/upload-csv")
    public ResponseEntity<?> uploadPracticeProblemsCsv(@RequestParam("file") MultipartFile file) {
        try {
            Map<String, Object> result = practiceProblemUploadService.uploadProblems(file);
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to process CSV: " + e.getMessage()));
        }
    }

    @GetMapping(value = "/template-csv", produces = "text/csv")
    public ResponseEntity<String> downloadPracticeTemplateCsv() {
        String csv = practiceProblemUploadService.getTemplateCsv();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=practice_questions_template.csv")
                .contentType(new MediaType("text", "csv"))
                .body(csv);
    }
}
