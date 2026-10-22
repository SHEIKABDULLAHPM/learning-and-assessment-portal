package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.Lesson;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.LessonRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class BulkUploadService {

    private final CourseRepository courseRepository;
    private final ModuleRepository moduleRepository;
    private final LessonRepository lessonRepository;
    private final CourseLevelRepository courseLevelRepository;

    @Transactional
    public void processCsvBulkUpload(Integer courseId, MultipartFile file, Long levelId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new RuntimeException("Course not found with ID: " + courseId));

        boolean courseHasLevels = courseLevelRepository.countByCourse_CourseId(courseId) > 0;

        // Strictly level-wise: once a course uses levels, every bulk upload must be
        // scoped to a level so content can never leak into another level or the
        // (now retired) course-level bucket.
        if (courseHasLevels && levelId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This course uses levels — select a level before bulk uploading content.");
        }

        // Resolve level association
        CourseLevel level = null;
        if (levelId != null) {
            level = courseLevelRepository.findById(levelId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Level not found with ID: " + levelId));
            if (!level.getCourse().getCourseId().equals(courseId)) {
                throw new RuntimeException("Level does not belong to this course");
            }
        }

        // When a level is specified, only fetch modules already linked to that level
        // to avoid order collisions with modules from other levels.
        List<Module> existingModules = level != null
                ? moduleRepository.findByCourse_CourseIdOrderByModuleOrderAsc(courseId).stream()
                    .filter(m -> m.getLevel() != null && m.getLevel().getLevelId().equals(levelId))
                    .toList()
                : moduleRepository.findByCourse_CourseIdOrderByModuleOrderAsc(courseId);
        int moduleOrderCounter = existingModules.stream()
                .mapToInt(m -> m.getModuleOrder()).max().orElse(0) + 1;

        Map<String, Module> moduleCache = new HashMap<>();

        for (Module existing : existingModules) {
            moduleCache.put(existing.getTitle(), existing);
        }

        try (BufferedReader fileReader = new BufferedReader(new InputStreamReader(file.getInputStream(), "UTF-8"))) {

            final CSVParser parser = CSVFormat.DEFAULT.builder()
                    .setHeader()
                    .setSkipHeaderRecord(true)
                    .setIgnoreEmptyLines(true)
                    .setTrim(true)
                    .build()
                    .parse(fileReader);

            java.util.Set<String> headers = parser.getHeaderMap() != null ? parser.getHeaderMap().keySet() : java.util.Collections.emptySet();
            java.util.Set<String> required = java.util.Set.of("ModuleTitle", "LessonTitle", "LessonType", "LessonContent");
            if (!headers.containsAll(required)) {
                throw new IllegalArgumentException(
                    "CSV must contain the headers: ModuleTitle, LessonTitle, LessonType, LessonContent");
            }

            Iterable<CSVRecord> records = parser;

            for (CSVRecord record : records) {
                String moduleTitle = record.get("ModuleTitle").trim();

                Module module = moduleCache.get(moduleTitle);
                if (module == null) {
                    module = new Module();
                    module.setCourse(course);
                    module.setTitle(moduleTitle);
                    module.setModuleOrder(moduleOrderCounter++);
                    if (level != null) {
                        module.setLevel(level);
                    }

                    module = moduleRepository.save(module);
                    moduleCache.put(moduleTitle, module);
                }

                String lessonTitle = record.get("LessonTitle");
                if (lessonTitle != null && !lessonTitle.trim().isEmpty()) {
                    Lesson lesson = new Lesson();
                    lesson.setModule(module);
                    lesson.setTitle(lessonTitle.trim());

                    // Both fields used to be dereferenced without a null check, so a CSV row
                    // with a blank LessonType / LessonContent threw a NullPointerException
                    // that surfaced as 500 "Failed to process CSV file: null". A malformed
                    // row is a client error, so report it as such.
                    String rawType = record.get("LessonType");
                    if (rawType == null || rawType.isBlank()) {
                        throw new IllegalArgumentException(
                                "LessonType is required (one of " + java.util.Arrays.stream(Lesson.ContentType.values())
                                        .map(e -> e.name()).collect(java.util.stream.Collectors.joining(", ")) + ")");
                    }
                    String typeStr = rawType.trim().toUpperCase();
                    Lesson.ContentType type;
                    try {
                        type = Lesson.ContentType.valueOf(typeStr);
                    } catch (IllegalArgumentException e) {
                        throw new IllegalArgumentException("Invalid LessonType '" + rawType + "'");
                    }
                    lesson.setContentType(type);

                    String rawContent = record.get("LessonContent");
                    String content = rawContent == null ? "" : rawContent.trim();
                    if (type == Lesson.ContentType.VIDEO) lesson.setVideoPath(content);
                    else if (type == Lesson.ContentType.PDF) lesson.setPdfPath(content);
                    else if (type == Lesson.ContentType.TEXT) lesson.setTextContent(content);

                    List<Lesson> existingLessons = lessonRepository.findByModule_ModuleIdOrderByLessonOrderAsc(module.getModuleId());
                    lesson.setLessonOrder(existingLessons.size() + 1);
                    lessonRepository.save(lesson);
                }
            }
        } catch (IllegalArgumentException e) {
            throw new RuntimeException("Invalid data in CSV: " + e.getMessage());
        } catch (Exception e) {
            throw new RuntimeException("Failed to process CSV file: " + e.getMessage());
        }
    }
}