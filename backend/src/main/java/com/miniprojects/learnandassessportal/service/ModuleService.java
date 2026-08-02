package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.ModuleRequest;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ModuleService {
    private static final String MODULE_NOT_FOUND = "Module not found with ID: ";

    private final CourseRepository courseRepository;
    private final ModuleRepository moduleRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final QuizRepository quizRepository;
    private final JdbcTemplate jdbcTemplate;
    private final AuthorizationPolicyService authorizationPolicyService;

    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public Module createModule(Integer courseId, ModuleRequest request, String instructorEmail) {
        authorizationPolicyService.assertCourseOwner(courseId, instructorEmail);
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Course not found with ID: " + courseId));

        Module module = new Module();
        module.setTitle(request.getTitle());
        module.setCourse(course);

        List<Module> existing = moduleRepository.findByCourse_CourseIdOrderByModuleOrderAsc(courseId);
        module.setModuleOrder(existing.size() + 1);

        return moduleRepository.save(module);
    }

    @Transactional(readOnly = true)
    public List<Module> getModulesByCourseId(Integer courseId) {
        return moduleRepository.findByCourse_CourseIdOrderByModuleOrderAsc(courseId);
    }

    @Transactional(readOnly = true)
    public Module getModuleById(Integer moduleId) {
        return moduleRepository.findById(moduleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                    MODULE_NOT_FOUND + moduleId));
    }

    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public Module updateModule(Integer moduleId, ModuleRequest request, String instructorEmail) {
        authorizationPolicyService.assertModuleOwner(moduleId, instructorEmail);
        Module module = moduleRepository.findById(moduleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                    MODULE_NOT_FOUND + moduleId));

        if (request.getTitle() != null) {
            module.setTitle(request.getTitle());
        }
        if (request.getModuleOrder() != null) {
            module.setModuleOrder(request.getModuleOrder());
        }

        return moduleRepository.save(module);
    }

    @Transactional
    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public void deleteModule(Integer moduleId, String instructorEmail) {
        authorizationPolicyService.assertModuleOwner(moduleId, instructorEmail);
        Module module = moduleRepository.findById(moduleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                    MODULE_NOT_FOUND + moduleId));
        cleanupUploadedFiles(moduleId);
        quizAttemptRepository.deleteByQuiz_Module_ModuleId(moduleId);
        quizRepository.deleteByModule_ModuleId(moduleId);
        moduleRepository.delete(module);
    }

    private void cleanupUploadedFiles(Integer moduleId) {
        Integer tableExists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'uploaded_files'",
                Integer.class);
        if (tableExists != null && tableExists > 0) {
            jdbcTemplate.update("DELETE FROM uploaded_files WHERE module_id = ?", moduleId);
        }
    }
}
