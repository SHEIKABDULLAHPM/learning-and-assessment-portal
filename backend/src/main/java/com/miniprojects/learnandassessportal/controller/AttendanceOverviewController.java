package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.InstructorAttendanceOverviewResponse;
import com.miniprojects.learnandassessportal.service.AssessmentAttendanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cross-course attendance roll-call.
 *
 * <p>Deliberately mounted at {@code /api/attendance} rather than under
 * {@code /api/assessments/{assessmentId}}: this endpoint has no assessment in its path,
 * because it answers across all of the caller's assessments at once. Hanging it off the
 * assessment-scoped controller would have meant either a nullable path variable or a
 * segment that could be mistaken for an id.</p>
 *
 * <p>Read-only. Marking stays on {@code PUT /api/assessments/{id}/attendance}, which
 * re-checks ownership per booking — a single endpoint that could mark across courses would
 * be a much larger blast radius for one mistake.</p>
 *
 * <p>INSTRUCTOR and ADMIN only. Scope is applied in the service (owner-only for an
 * instructor, everything for an admin), so the filter is not something the client can widen.</p>
 */
@RestController
@RequestMapping("/api/attendance")
@RequiredArgsConstructor
public class AttendanceOverviewController {

    private final AssessmentAttendanceService attendanceService;

    /**
     * Every live seat across every assessment the caller may roll-call, ordered by slot start.
     *
     * <p>Optional {@code courseId}/{@code levelId} narrow the sheet to one course or level.
     * The ids are matched server-side against the caller's own assessment list, so they can
     * only shrink the result — never widen it.
     */
    @GetMapping("/overview")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    public InstructorAttendanceOverviewResponse getOverview(
            @RequestParam(required = false) Integer courseId,
            @RequestParam(required = false) Long levelId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return attendanceService.getAttendanceOverview(userDetails.getUsername(), courseId, levelId);
    }
}