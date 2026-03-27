package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.ModuleRequest;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.service.ModuleService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ModuleController {

    @Autowired
    private ModuleService moduleService;

    @PostMapping("/courses/{courseId}/modules")
    public ResponseEntity<Module> createModule(
            @PathVariable Integer courseId,
            @RequestBody ModuleRequest request) {
        Module module = moduleService.createModule(courseId, request);
        return ResponseEntity.ok(module);
    }

    @GetMapping("/courses/{courseId}/modules")
    public ResponseEntity<List<Module>> getModulesByCourse(@PathVariable Integer courseId) {
        List<Module> modules = moduleService.getModulesByCourseId(courseId);
        return ResponseEntity.ok(modules);
    }

    @GetMapping("/modules/{moduleId}")
    public ResponseEntity<Module> getModuleById(@PathVariable Integer moduleId) {
        Module module = moduleService.getModuleById(moduleId);
        return ResponseEntity.ok(module);
    }

    @PutMapping("/modules/{moduleId}")
    public ResponseEntity<Module> updateModule(
            @PathVariable Integer moduleId,
            @RequestBody ModuleRequest request) {
        Module updated = moduleService.updateModule(moduleId, request);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/modules/{moduleId}")
    public ResponseEntity<String> deleteModule(@PathVariable Integer moduleId) {
        moduleService.deleteModule(moduleId);
        return ResponseEntity.ok("Module deleted successfully");
    }
}
