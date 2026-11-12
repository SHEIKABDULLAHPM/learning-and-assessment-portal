package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseEnrollment;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.BulkUploadService;
import com.miniprojects.learnandassessportal.service.CourseService;
import com.miniprojects.learnandassessportal.service.LevelProgressionService;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/courses")
public class CourseController {

    private final CourseService courseService;
    private final BulkUploadService bulkUploadService;
    private final AuthorizationPolicyService authorizationPolicyService;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final UserRepository userRepository;
    private final CourseLevelRepository courseLevelRepository;
    private final LevelProgressionService levelProgressionService;
    private final CourseRepository courseRepository;

    @Value("${app.upload-dir:uploads}")
    private String uploadDir;

    private static final long MAX_COURSE_IMAGE_BYTES = 5L * 1024 * 1024; // 5 MB

    /**
     * Detect image extension from magic bytes.
     * Supports PNG, JPEG, GIF, and WebP.
     *
     * <p>SVG is deliberately NOT accepted: an SVG is a script-capable document
     * type, so an uploaded one served from {@code /uploads/courses/} would
     * execute inline script in the application's origin (stored XSS). The bytes
     * are written to disk verbatim, so no sanitisation happens downstream
     * either. Use a raster image instead — the same rule already applies to
     * avatar uploads in {@code ProfileController}.
     */
    private String detectCourseImageExtension(byte[] magic) {
        if (magic.length >= 3 && (magic[0] & 0xff) == 0xFF && (magic[1] & 0xff) == 0xD8 && (magic[2] & 0xff) == 0xFF) {
            return ".jpg";
        }
        if (magic.length >= 8 && (magic[0] & 0xff) == 0x89 && magic[1] == 'P' && magic[2] == 'N' && magic[3] == 'G'
                && (magic[4] & 0xff) == 0x0D && (magic[5] & 0xff) == 0x0A && (magic[6] & 0xff) == 0x1A && (magic[7] & 0xff) == 0x0A) {
            return ".png";
        }
        if (magic.length >= 6 && magic[0] == 'G' && magic[1] == 'I' && magic[2] == 'F'
                && (magic[3] & 0xff) >= '0' && (magic[3] & 0xff) <= '9') {
            return ".gif";
        }
        if (magic.length >= 12 && magic[0] == 'R' && magic[1] == 'I' && magic[2] == 'F' && magic[3] == 'F'
                && magic[8] == 'W' && magic[9] == 'E' && magic[10] == 'B' && magic[11] == 'P') {
            return ".webp";
        }
        // SVG detection is intentionally absent — see detectCourseImageExtension.
        return null;
    }

    /**
     * Upload a course image (thumbnail). Stores under /uploads/courses/ and
     * persists the URL on the Course entity.
     */
    @PostMapping("/{courseId}/image")
    public ResponseEntity<?> uploadCourseImage(
            @PathVariable Integer courseId,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        authorizationPolicyService.assertCourseOwner(courseId, userDetails.getUsername());

        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "File is required"));
        }
        if (file.getSize() > MAX_COURSE_IMAGE_BYTES) {
            return ResponseEntity.badRequest().body(Map.of("message", "Image must be 5 MB or smaller"));
        }

        // Detect extension from actual bytes (not trusting the client)
        byte[] magic;
        try (InputStream in = file.getInputStream()) {
            magic = in.readNBytes(256);
        } catch (IOException e) {
            return ResponseEntity.badRequest().body(Map.of("message", "Could not read the file"));
        }
        String extension = detectCourseImageExtension(magic);
        if (extension == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Unsupported image type. Allowed: PNG, JPEG, GIF, WebP."));
        }

        try {
            Path uploadPath = Paths.get(uploadDir, "courses");
            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
            }

            String filename = "course_" + courseId + "_" + UUID.randomUUID() + extension;
            Path filePath = uploadPath.resolve(filename);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, filePath, StandardCopyOption.REPLACE_EXISTING);
            }

            // Delete old image if one exists
            Course course = courseService.getCourseById(courseId);
            String oldThumbnail = course.getThumbnail();
            if (oldThumbnail != null && oldThumbnail.startsWith("/uploads/courses/")) {
                try {
                    String oldFilename = oldThumbnail.substring(oldThumbnail.lastIndexOf("/") + 1);
                    Files.deleteIfExists(Paths.get(uploadDir, "courses", oldFilename));
                } catch (IOException ignored) {}
            }

            String imageUrl = "/uploads/courses/" + filename;
            course.setThumbnail(imageUrl);
            courseRepository.save(course);

            return ResponseEntity.ok(Map.of("imageUrl", imageUrl));
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Failed to upload image"));
        }
    }

    /**
     * Remove the course image (thumbnail).
     */
    @DeleteMapping("/{courseId}/image")
    public ResponseEntity<?> removeCourseImage(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        authorizationPolicyService.assertCourseOwner(courseId, userDetails.getUsername());

        Course course = courseService.getCourseById(courseId);
        String currentUrl = course.getThumbnail();
        if (currentUrl == null || currentUrl.isBlank()) {
            return ResponseEntity.ok(Map.of("message", "No image to remove"));
        }
        if (currentUrl.startsWith("/uploads/courses/")) {
            try {
                String filename = currentUrl.substring(currentUrl.lastIndexOf("/") + 1);
                Files.deleteIfExists(Paths.get(uploadDir, "courses", filename));
            } catch (IOException ignored) {}
        }
        course.setThumbnail(null);
        courseRepository.save(course);
        return ResponseEntity.ok(Map.of("message", "Image removed"));
    }

    @PostMapping("/{courseId}/bulk-upload")
    public ResponseEntity<?> bulkUploadContent(
            @PathVariable Integer courseId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "levelId", required = false) Long levelId,
            @AuthenticationPrincipal UserDetails userDetails) {

        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        authorizationPolicyService.assertCourseOwner(courseId, userDetails.getUsername());

        bulkUploadService.processCsvBulkUpload(courseId, file, levelId);
        return ResponseEntity.ok("Bulk upload successful");
    }

    @PostMapping
    public ResponseEntity<Course> createCourse(@RequestBody Course course,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }

        Course savedCourse = courseService.createCourse(course, userDetails.getUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(savedCourse);
    }

    @GetMapping
    public List<Course> getAllCourses() {
        return courseService.getAllCourses();
    }

    @GetMapping("/mine")
    public List<Course> getMyCourses(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }

        return courseService.getCoursesByInstructor(userDetails.getUsername());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Course> getCourseById(@PathVariable Integer id,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        authorizationPolicyService.assertCourseAccess(id, userDetails.getUsername());
        return ResponseEntity.ok(courseService.getCourseById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Course> updateCourse(@PathVariable Integer id,
            @RequestBody Course course,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(courseService.updateCourse(id, course, userDetails.getUsername()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteCourse(@PathVariable Integer id,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        courseService.deleteCourse(id, userDetails.getUsername());
        return ResponseEntity.ok("Course deleted successfully");
    }

    // ─── Student Self-Enrollment ─────────────────────────────────

    @PostMapping("/{courseId}/enroll")
    public ResponseEntity<?> enrollMe(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (student.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only students can enroll");
        }
        if (courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(courseId, student.getUserId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Already enrolled");
        }
        Course course = courseService.getCourseById(courseId);

        // Only offer a course that has at least one PUBLISHED level. Draft levels are
        // instructor workflow states and their modules/lessons are not visible to
        // students, so enrolling into a course with none published only produced an
        // empty curriculum with no way to progress.
        boolean hasPublishedLevel = courseLevelRepository
                .findByCourse_CourseIdOrderByLevelNumberAsc(courseId).stream()
                .anyMatch(level -> level.getStatus() == com.miniprojects.learnandassessportal.model.CourseLevel.LevelStatus.PUBLISHED);
        if (!hasPublishedLevel) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This course does not have any published content yet. Please check back later.");
        }
        CourseEnrollment enrollment = CourseEnrollment.builder()
                .course(course)
                .student(student)
                .build();
        CourseEnrollment saved = courseEnrollmentRepository.save(enrollment);

        // Initialize level progression if course has levels defined
        if (courseLevelRepository.countByCourse_CourseId(courseId) > 0) {
            levelProgressionService.initializeCourseProgress(courseId, student.getUserId());
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @DeleteMapping("/{courseId}/enroll")
    public ResponseEntity<?> unenrollMe(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        CourseEnrollment enrollment = courseEnrollmentRepository
                .findByCourse_CourseIdAndStudent_UserId(courseId, student.getUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Not enrolled"));
        courseEnrollmentRepository.delete(enrollment);
        return ResponseEntity.ok("Unenrolled successfully");
    }

    @GetMapping("/my-enrollments")
    public List<CourseEnrollment> getMyEnrollments(
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        return courseEnrollmentRepository.findByStudent_UserId(student.getUserId());
    }
}
