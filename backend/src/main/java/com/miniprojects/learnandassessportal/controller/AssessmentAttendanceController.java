package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.InstructorAttendanceResponse;
import com.miniprojects.learnandassessportal.dto.MarkAttendanceRequest;
import com.miniprojects.learnandassessportal.dto.StudentAttendanceResponse;
import com.miniprojects.learnandassessportal.service.AssessmentAttendanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

/**
 * Attendance endpoints for the instructor-marked roll-call in front of an exam.
 *
 * <p>Role split is deliberate and enforced here AND in the service:</p>
 * <ul>
 *   <li>{@code GET /attendance} — INSTRUCTOR/ADMIN, owner-checked in the service. This is
 *       the roll-call sheet.</li>
 *   <li>{@code PUT /attendance} — INSTRUCTOR/ADMIN, owner-checked. The student has NO
 *       write path anywhere in this class; attendance is not self-declared.</li>
 *   <li>{@code GET /attendance/my-status} — STUDENT, and the service resolves the student
 *       from the authenticated principal only, so a student cannot ask about someone
 *       else's attendance.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/assessments/{assessmentId}/attendance")
@RequiredArgsConstructor
public class AssessmentAttendanceController {

    private final AssessmentAttendanceService attendanceService;

    /** Instructor roll-call: every booked student for this assessment, ABSENT by default. */
    @GetMapping
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    public InstructorAttendanceResponse getAttendance(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return attendanceService.getAttendanceForAssessment(assessmentId, userDetails.getUsername());
    }

    /** Mark one or many seats PRESENT/ABSENT. Owner-checked; bookings are assessment-scoped. */
    @PutMapping
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    public InstructorAttendanceResponse markAttendance(
            @PathVariable Long assessmentId,
            @Valid @RequestBody MarkAttendanceRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return attendanceService.markAttendance(assessmentId, request, userDetails.getUsername());
    }

    /**
     * The signed-in student's own attendance state for their booked slot.
     *
     * <p>Creates the ABSENT row on first read, so "no record" and "absent" can never
     * diverge, and the instructor's roll-call picks the student up either way.</p>
     */
    @GetMapping("/my-status")
    @PreAuthorize("hasRole('STUDENT')")
    public StudentAttendanceResponse getMyAttendance(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return attendanceService.getMyAttendance(assessmentId, userDetails.getUsername());
    }
}