package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseEnrollment;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.BulkUploadService;
import com.miniprojects.learnandassessportal.service.CourseService;
import com.miniprojects.learnandassessportal.service.LevelProgressionService;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/courses")
public class CourseController {

    @Autowired
    private CourseService courseService;
    @Autowired
    private BulkUploadService bulkUploadService;
    @Autowired
    private AuthorizationPolicyService authorizationPolicyService;
    @Autowired
    private CourseEnrollmentRepository courseEnrollmentRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private CourseLevelRepository courseLevelRepository;
    @Autowired
    private LevelProgressionService levelProgressionService;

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
