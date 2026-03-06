package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import com.miniprojects.learnandassessportal.service.PracticeProblemService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Standalone practice-problems endpoints (not tied to a course).
 * Kept at /api/practice-problems for the global problem bank.
 */
@RestController
@RequestMapping("/api/practice-problems")
public class PracticeProblemController {

    @Autowired
    private PracticeProblemService practiceProblemService;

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
}
