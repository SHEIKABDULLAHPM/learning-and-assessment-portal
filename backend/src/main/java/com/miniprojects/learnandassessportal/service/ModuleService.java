package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.ModuleRequest;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
    import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class ModuleService {
    @Autowired private CourseRepository courseRepository;
    @Autowired private ModuleRepository moduleRepository;
    @Autowired private QuizAttemptRepository quizAttemptRepository;
    @Autowired private QuizRepository quizRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    public Module createModule(Integer courseId, ModuleRequest request) {
        // 1. Find the parent Course
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found with ID: " + courseId));

        // 2. Create the Module and Map it
        Module module = new Module();
        module.setTitle(request.getTitle());
        module.setCourse(course);

        // Auto-generate order (put it at the end)
        List<Module> existing = moduleRepository.findByCourse_CourseIdOrderByModuleOrderAsc(courseId);
        module.setModuleOrder(existing.size() + 1);

        // 3. Save to Database
        return moduleRepository.save(module);
    }

    public List<Module> getModulesByCourseId(Integer courseId) {
        return moduleRepository.findByCourse_CourseIdOrderByModuleOrderAsc(courseId);
    }

    public Module getModuleById(Integer moduleId) {
        return moduleRepository.findById(moduleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Module not found with ID: " + moduleId));
    }

    public Module updateModule(Integer moduleId, ModuleRequest request) {
        Module module = moduleRepository.findById(moduleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Module not found with ID: " + moduleId));

        // Update fields
        if (request.getTitle() != null) {
            module.setTitle(request.getTitle());
        }
        if (request.getModuleOrder() != null) {
            module.setModuleOrder(request.getModuleOrder());
        }

        return moduleRepository.save(module);
    }

    @Transactional
    public void deleteModule(Integer moduleId) {
        Module module = moduleRepository.findById(moduleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Module not found with ID: " + moduleId));
        // Remove dependent rows in legacy/non-JPA table if present.
        cleanupUploadedFiles(moduleId);

        // Remove quiz attempts first, then quizzes, to satisfy FK constraints.
        quizAttemptRepository.deleteByQuiz_Module_ModuleId(moduleId);
        quizRepository.deleteByModule_ModuleId(moduleId);
        moduleRepository.delete(module);
    }

    private void cleanupUploadedFiles(Integer moduleId) {
        Integer tableExists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'uploaded_files'",
                Integer.class
        );
        if (tableExists != null && tableExists > 0) {
            jdbcTemplate.update("DELETE FROM uploaded_files WHERE module_id = ?", moduleId);
        }
    }
}
