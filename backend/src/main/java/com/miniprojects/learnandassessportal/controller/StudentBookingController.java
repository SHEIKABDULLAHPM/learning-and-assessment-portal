package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.BookingSlotResponse;
import com.miniprojects.learnandassessportal.dto.StudentBookingRequest;
import com.miniprojects.learnandassessportal.dto.StudentBookingResponse;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.BookingEngine;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import jakarta.validation.Valid;

import java.util.List;
import java.util.Map;

/**
 * Student-facing booking API for the BookingSlot-based booking system.
 *
 * Students can:
 * 1. View available booking times for their assessment
 * 2. Book a slot (backend revalidates everything)
 *
 * Architecture:
 * - Students select Course → Level → Assessment → Eligible Time Window
 * - Students do NOT select venues
 * - Backend allocates venue internally at booking time
 * - Each time window is shown only once (unique across venues)
 */
@RestController
@RequestMapping("/api/student/bookings")
@RequiredArgsConstructor
public class StudentBookingController {

    private final BookingEngine bookingEngine;
    private final UserRepository userRepository;

    /**
     * GET /api/student/bookings/available?assessmentId=1 OR ?courseId=2&levelId=2
     * Returns available booking times for the student's specific assessment or enrolled course.
     * Only returns currently valid and bookable times.
     * Each time window is shown only once, regardless of how many venues support it.
     */
    @GetMapping("/available")
    public ResponseEntity<List<BookingSlotResponse>> getAvailableSlots(
            @RequestParam(required = false) Long assessmentId,
            @RequestParam(required = false) Integer courseId,
            @RequestParam(required = false) Long levelId,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = requireStudent(userDetails);
        List<BookingSlotResponse> slots;
        if (assessmentId != null) {
            slots = bookingEngine.findAvailableSlots(student.getUserId(), assessmentId);
        } else if (courseId != null) {
            slots = bookingEngine.findAvailableSlotsForCourse(student.getUserId(), courseId, levelId);
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "assessmentId or courseId is required");
        }
        return ResponseEntity.ok(slots);
    }

    /**
     * POST /api/student/bookings
     * Book a slot for an assessment. Backend revalidates everything atomically.
     * The student provides:
     * - slotId: The time window to book
     * - assessmentId: The assessment to book
     *
     * The backend:
     * 1. Revalidates eligibility
     * 2. Checks FCFS
     * 3. Allocates venue internally
     * 4. Creates booking atomically
     * 5. Returns confirmation with allocated venue
     */
    @PostMapping
    public ResponseEntity<StudentBookingResponse> bookSlot(
            @Valid @RequestBody StudentBookingRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = requireStudent(userDetails);

        StudentBookingResponse response = bookingEngine.bookSlot(
                student.getUserId(), request.getSlotId(), request.getAssessmentId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    private User requireStudent(UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        // Defence in depth: the URL layer already restricts /api/student/** to STUDENT,
        // but these handlers key booking on "the caller's own account". An instructor or
        // admin principal reaching one would book on a non-student account and inherit
        // student privileges, so the role is re-checked here as well (F-7).
        if (user.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only students can manage their own bookings");
        }
        return user;
    }
}
