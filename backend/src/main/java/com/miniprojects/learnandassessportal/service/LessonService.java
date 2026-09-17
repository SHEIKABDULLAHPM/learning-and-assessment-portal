package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Lesson;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.repository.LessonRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class LessonService {
    private static final String LESSON_NOT_FOUND = "Lesson not found with ID: ";
    private static final String MODULE_NOT_FOUND = "Module not found with ID: ";
    private static final String PDF_REQUIRED = "Google Drive link is required";
    private static final String VIDEO_REQUIRED = "Video URL is required for video lessons";

    private final LessonRepository lessonRepository;
    private final ModuleRepository moduleRepository;
    private final AuthorizationPolicyService authorizationPolicyService;

    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public Lesson addLesson(Long moduleId, String title, String type, String videoUrl, String pdfUrl,
            String textContent, String instructorEmail) {
        authorizationPolicyService.assertModuleOwner(Math.toIntExact(moduleId), instructorEmail);
        Module module = moduleRepository.findById(Math.toIntExact(moduleId))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                MODULE_NOT_FOUND + moduleId));

        Lesson lesson = new Lesson();
        lesson.setTitle(title);
        lesson.setModule(module);

        Lesson.ContentType contentType = Lesson.ContentType.valueOf(type.toUpperCase());
        lesson.setContentType(contentType);

        if (contentType == Lesson.ContentType.VIDEO) {
            if (videoUrl == null || videoUrl.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, VIDEO_REQUIRED);
            }
            lesson.setVideoPath(videoUrl);
        } else if (contentType == Lesson.ContentType.PDF) {
            if (pdfUrl == null || pdfUrl.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, PDF_REQUIRED);
            }
            lesson.setPdfPath(pdfUrl);
        } else if (contentType == Lesson.ContentType.TEXT) {
            lesson.setTextContent(textContent);
        } else if (contentType == Lesson.ContentType.SLIDE) {
            if (pdfUrl != null && !pdfUrl.isBlank()) {
                lesson.setPdfPath(pdfUrl);
            } else if (videoUrl != null && !videoUrl.isBlank()) {
                lesson.setVideoPath(videoUrl);
            }
            if (textContent != null) {
                lesson.setTextContent(textContent);
            }
        }

        List<Lesson> existing = lessonRepository.findByModule_ModuleIdOrderByLessonOrderAsc(Math.toIntExact(moduleId));
        lesson.setLessonOrder(existing.size() + 1);

        return lessonRepository.save(lesson);
    }

    public Lesson getLessonById(Long lessonId) {
        return lessonRepository.findById(lessonId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                    LESSON_NOT_FOUND + lessonId));
    }

    @Transactional(readOnly = true)
    public List<Lesson> getLessonsByModule(Integer moduleId) {
        return lessonRepository.findByModule_ModuleIdOrderByLessonOrderAsc(moduleId);
    }

    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public Lesson updateLesson(Long lessonId, String title, String type, String videoUrl, String pdfUrl,
            String textContent, String instructorEmail) {
        authorizationPolicyService.assertLessonOwner(lessonId, instructorEmail);
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                    LESSON_NOT_FOUND + lessonId));

        if (title != null && !title.isBlank()) {
            lesson.setTitle(title);
        }

        if (type != null) {
            Lesson.ContentType contentType = Lesson.ContentType.valueOf(type.toUpperCase());
            lesson.setContentType(contentType);

            if (contentType == Lesson.ContentType.VIDEO && videoUrl != null) {
                lesson.setVideoPath(videoUrl);
            } else if (contentType == Lesson.ContentType.PDF && pdfUrl != null && !pdfUrl.isBlank()) {
                lesson.setPdfPath(pdfUrl);
            } else if (contentType == Lesson.ContentType.TEXT && textContent != null) {
                lesson.setTextContent(textContent);
            }
        }

        return lessonRepository.save(lesson);
    }

    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public void deleteLesson(Long lessonId, String instructorEmail) {
        authorizationPolicyService.assertLessonOwner(lessonId, instructorEmail);
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                    LESSON_NOT_FOUND + lessonId));
        lessonRepository.delete(lesson);
    }
}