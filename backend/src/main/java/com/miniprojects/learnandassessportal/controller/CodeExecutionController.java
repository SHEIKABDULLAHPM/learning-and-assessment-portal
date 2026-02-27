package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.CodeExecutionRequest;
import com.miniprojects.learnandassessportal.dto.CodeExecutionResponse;
import com.miniprojects.learnandassessportal.service.Judge0Service;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/code")
public class CodeExecutionController {

    private final Judge0Service judge0Service;

    public CodeExecutionController(Judge0Service judge0Service) {
        this.judge0Service = judge0Service;
    }

    /**
     * Execute code via Judge0.
     * POST /api/code/execute
     * Body: { "sourceCode": "...", "languageId": 62, "stdin": "..." }
     */
    @PostMapping("/execute")
    public ResponseEntity<CodeExecutionResponse> executeCode(@RequestBody CodeExecutionRequest request) {
        CodeExecutionResponse result = judge0Service.executeCode(request);
        return ResponseEntity.ok(result);
    }

    /**
     * Get the list of supported programming languages.
     * GET /api/code/languages
     */
    @GetMapping("/languages")
    public ResponseEntity<Object> getLanguages() {
        return ResponseEntity.ok(judge0Service.getLanguages());
    }
}
