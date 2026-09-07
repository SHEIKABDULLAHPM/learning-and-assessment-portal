package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.BookingSlotResponse;
import com.miniprojects.learnandassessportal.dto.StudentBookingResponse;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Core booking engine for the BookingSlot-based architecture.
 *
 * Centralizes all booking logic:
 * - Finding available time windows for students
 * - Validating student eligibility
 * - Handling FCFS (First-Come-First-Served) with concurrency safety
 * - Allocating venues at booking time
 * - Creating bookings and assessment attempts
 * - Lifecycle management (expiration)
 *
 * Architecture:
 * 1. Student queries available slots for an assessment
 * 2. Backend evaluates eligibility, timing, and capacity
 * 3. Returns unique time windows (one per window, regardless of venues)
 * 4. Student selects a time window
 * 5. Backend revalidates everything, acquires locks, allocates venue
 * 6. Booking is confirmed atomically
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookingEngine {

    private static final Set<StudentBooking.BookingStatus> ACTIVE_BOOKING_STATUSES = Set.of(
            StudentBooking.BookingStatus.BOOKED,
            StudentBooking.BookingStatus.CONFIRMED,
            StudentBooking.BookingStatus.CHECKED_IN,
            StudentBooking.BookingStatus.IN_PROGRESS);

    private final BookingSlotRepository slotRepository;
    private final BookingSlotAllocationRepository slotAllocationRepository;
    private final BookingSlotEligibilityRepository slotEligibilityRepository;
    private final StudentBookingRepository studentBookingRepository;
    private final AssessmentRepository assessmentRepository;
    private final CourseRepository courseRepository;
    private final CourseLevelRepository levelRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final VenueAllocationRepository allocationRepository;
    private final LevelProgressionService levelProgressionService;
    private final UserRepository userRepository;

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("hh:mm a");

    // ─── Available Booking Times ─────────────────────────────────────

    /**
     * Find all available booking times for a student's specific assessment.
     *
     * Resolves Course → Level → Assessment → Assessment Duration, then surfaces
     * one consolidated booking option per time window by AGGREGATING capacity
     * across every eligible venue for that exact window.
     *
     * Only windows with:
     * - Correct duration (slot duration == assessment duration)
     * - Positive combined remaining capacity
     * - No overlap with student's existing bookings
     * are returned.
     *
     * The student only ever sees a time window. Venue allocation is internal.
     */
    @Transactional(readOnly = true)
    public List<BookingSlotResponse> findAvailableSlots(Integer studentId, Long assessmentId) {
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));

        if (assessment.getCourse() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assessment must be associated with a course");
        }

        // Get assessment duration
        int assessmentDuration = assessment.getDurationMinutes() != null
                ? assessment.getDurationMinutes() : 60;

        // Find bookable slots for this assessment
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        List<BookingSlot> bookableSlots = slotRepository
                .findBookableSlotsForAssessment(assessmentId, now);

        // Filter by duration compatibility (slot duration must be >= assessment duration)
        List<BookingSlot> compatibleSlots = bookableSlots.stream()
                .filter(slot -> slot.getDurationMinutes() >= assessmentDuration)
                .collect(Collectors.toList());

        // Group by time window (already unique due to BookingSlot design)
        // But we need to aggregate capacity across eligible venues
        List<BookingSlotResponse> availableSlots = new ArrayList<>();

        for (BookingSlot slot : compatibleSlots) {
            // Check if this window overlaps any of the student's existing active bookings
            if (studentBookingRepository.existsOverlappingBooking(
                    studentId, slot.getStartDateTime(), slot.getEndDateTime())) {
                continue;
            }

            // Check remaining capacity
            if (slot.getRemainingCapacity() <= 0) {
                continue;
            }

            // Build response
            BookingSlotResponse response = new BookingSlotResponse();
            response.setSlotId(slot.getSlotId());
            response.setStartDateTime(slot.getStartDateTime());
            response.setEndDateTime(slot.getEndDateTime());
            response.setDurationMinutes(slot.getDurationMinutes());
            response.setDate(slot.getStartDateTime().toLocalDate().toString());
            response.setStartTime(slot.getStartDateTime().toLocalTime().withSecond(0).withNano(0).toString());
            response.setEndTime(slot.getEndDateTime().toLocalTime().withSecond(0).withNano(0).toString());
            response.setStatus("AVAILABLE");
            response.setLabel(formatSlotLabel(slot.getStartDateTime(), slot.getEndDateTime()));
            response.setRemainingCapacity(slot.getRemainingCapacity());
            availableSlots.add(response);
        }

        // Sort by start time
        availableSlots.sort(Comparator.comparing(BookingSlotResponse::getStartDateTime));
        return availableSlots;
    }

    // ─── Book a Slot ────────────────────────────────────────────────

    /**
     * Atomically reserve capacity and create a student booking.
     *
     * The student provides a slotId for a time window.
     * Here we revalidate EVERYTHING, find all eligible venue allocations
     * for that slot, acquire pessimistic locks, and internally allocate
     * the student to the first eligible venue with free capacity.
     *
     * Another student may have consumed capacity since the availability
     * snapshot — we never trust the previous response.
     */
    @Transactional
    public StudentBookingResponse bookSlot(Integer studentId, Long slotId, Long assessmentId) {
        // ── Step 1: Validate student and assessment exist ──
        User student = userRepository.findById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));

        if (assessment.getCourse() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assessment must be associated with a course");
        }

        // ── Step 2: Validate student eligibility ──
        validateStudentEligibility(studentId, assessment);

        // ── Step 3: Check no existing active booking for this assessment ──
        if (studentBookingRepository.existsByStudent_UserIdAndAssessment_AssessmentIdAndStatusIn(
                studentId, assessmentId, ACTIVE_BOOKING_STATUSES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You already have an active booking for this assessment");
        }

        // ── Step 4: Check attempt limit ──
        Integer attemptLimit = assessment.getAttemptLimit();
        long attemptsUsed = attemptRepository.countByAssessment_AssessmentIdAndStudent_UserId(assessmentId, studentId);
        if (attemptLimit != null && attemptLimit >= 1 && attemptsUsed >= attemptLimit) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Attempt limit reached. You have used all " + attemptLimit + " allowed attempt(s).");
        }

        // ── Step 5: Validate the booking slot ──
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        BookingSlot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking slot not found"));

        // ── Step 6: Validate slot eligibility for this assessment ──
        BookingSlotEligibility eligibility = slotEligibilityRepository
                .findBySlot_SlotIdAndAssessment_AssessmentId(slotId, assessmentId);
        if (eligibility == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This slot is not eligible for the selected assessment");
        }

        // ── Step 7: Validate slot timing and duration ──
        int assessmentDuration = assessment.getDurationMinutes() != null ? assessment.getDurationMinutes() : 60;
        validateSlotForBooking(slot, assessmentDuration, now);

        // ── Step 8: Acquire pessimistic lock on the slot ──
        BookingSlot lockedSlot;
        try {
            lockedSlot = slotRepository.findByIdForUpdate(slotId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Booking slot not found"));
        } catch (CannotAcquireLockException | DeadlockLoserDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This slot is temporarily busy. Please try again.");
        }

        // Revalidate after acquiring lock
        validateSlotForBooking(lockedSlot, assessmentDuration, now);

        // ── Step 9: Check slot-level capacity ──
        int slotMax = lockedSlot.getMaxCapacity() != null ? lockedSlot.getMaxCapacity() : 0;
        int slotBooked = lockedSlot.getBookedCount() != null ? lockedSlot.getBookedCount() : 0;
        if (slotBooked >= slotMax) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This time slot is now fully booked");
        }

        // ── Step 10: Check for overlapping bookings across assessments ──
        if (studentBookingRepository.existsOverlappingBooking(
                studentId, lockedSlot.getStartDateTime(), lockedSlot.getEndDateTime())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You have an existing booking that overlaps with this time slot");
        }

        // ── Step 11: Find eligible venue allocations with real capacity ──
        List<BookingSlotAllocation> slotAllocations = slotAllocationRepository
                .findBySlot_SlotIdOrderByPriorityAsc(slotId);

        VenueAllocation chosenAllocation = null;
        for (BookingSlotAllocation slotAllocation : slotAllocations) {
            VenueAllocation allocation = slotAllocation.getAllocation();
            if (allocation.getEnabled()) {
                // Check if this allocation has capacity for the time window
                if (hasVenueCapacity(allocation, lockedSlot, studentId)) {
                    chosenAllocation = allocation;
                    break;
                }
            }
        }

        if (chosenAllocation == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No venue with available capacity for this time slot");
        }

        // ── Step 12: Create student booking bound to the allocated venue ──
        StudentBooking booking = StudentBooking.builder()
                .slot(lockedSlot)
                .student(student)
                .assessment(assessment)
                .course(assessment.getCourse())
                .level(assessment.getLevel())
                .status(StudentBooking.BookingStatus.BOOKED)
                .bookedAt(now)
                .allocatedVenueName(chosenAllocation.getVenue() != null
                        ? chosenAllocation.getVenue().getName() : null)
                .allocatedAllocationId(chosenAllocation.getAllocationId())
                .build();

        // Every booking must reference a booking slot. Without this, the insert fails
        // or creates a detached booking.
        if (booking.getSlot() == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Booking could not reference a valid slot");
        }

        booking = studentBookingRepository.save(booking);

        // ── Step 13: Increment the slot's booked count (atomic) ──
        lockedSlot.setBookedCount(lockedSlot.getBookedCount() + 1);
        lockedSlot.setUpdatedAt(now);
        slotRepository.save(lockedSlot);

        // ── Step 13b: Update student booking with slot reference (for backward compatibility) ──
        // Note: slot is already set in step 12, no need to create legacy reference

        // ── Step 14: Create assessment attempt ──
        createAttemptForBooking(assessment, student, booking);

        // ── Step 15: Update LevelProgress ──
        if (assessment.getLevel() != null) {
            try {
                levelProgressionService.bookAssessment(studentId, assessment.getLevel().getLevelId());
            } catch (Exception ex) {
                log.debug("LevelProgress already in terminal state for student {} level {}: {}",
                        studentId, assessment.getLevel().getLevelId(), ex.getMessage());
            }
        }

        // ── Step 16: Build response ──
        StudentBookingResponse response = new StudentBookingResponse();
        response.setBookingId(booking.getBookingId());
        response.setSlotId(lockedSlot.getSlotId());
        response.setAssessmentId(assessment.getAssessmentId());
        response.setAssessmentTitle(assessment.getTitle());
        response.setCourseTitle(assessment.getCourse().getTitle());
        response.setLevelTitle(assessment.getLevel() != null ? assessment.getLevel().getTitle() : null);
        response.setSlotStartDateTime(lockedSlot.getStartDateTime());
        response.setSlotEndDateTime(lockedSlot.getEndDateTime());
        response.setSlotDurationMinutes(lockedSlot.getDurationMinutes());
        response.setVenueName(booking.getAllocatedVenueName());
        response.setStatus(booking.getStatus().name());
        response.setBookedAt(booking.getBookedAt());
        response.setMessage("Booking confirmed successfully");
        return response;
    }

    // ─── Lifecycle Sweep ─────────────────────────────────────────────

    /** Hourly: mark ACTIVE slots whose end datetime has passed as EXPIRED. */
    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void expireClosedSlots() {
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        List<BookingSlot> expired = slotRepository
                .findByStatusAndEndDateTimeBefore(BookingSlot.SlotStatus.ACTIVE, now);
        for (BookingSlot slot : expired) {
            slot.setStatus(BookingSlot.SlotStatus.EXPIRED);
            slot.setUpdatedAt(now);
        }
        if (!expired.isEmpty()) {
            slotRepository.saveAll(expired);
            log.info("Expired {} booking slots", expired.size());
        }
    }

    /** Hourly: expire student bookings whose slot has ended without attendance. */
    @Scheduled(cron = "5 0 * * * *")
    @Transactional
    public void expireActiveBookings() {
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        
        // Expire bookings whose slot has ended without attendance.
        List<StudentBooking> allExpired = studentBookingRepository.findExpiredBookings(now);

        if (allExpired.isEmpty()) {
            return;
        }

        // Track slots whose active-seat count must be recomputed so expired bookings do
        // not permanently consume capacity (counter-drift protection).
        Set<BookingSlot> slotsToRecompute = new HashSet<>();

        for (StudentBooking booking : allExpired) {
            booking.setStatus(StudentBooking.BookingStatus.EXPIRED);
            booking.setUpdatedAt(now);
            // Roll back level status so student can re-book
            if (booking.getLevel() != null) {
                try {
                    levelProgressionService.reconcileBookedAssessmentStatus(
                            booking.getStudent().getUserId(), booking.getLevel().getLevelId());
                } catch (Exception ex) {
                    log.debug("Could not reconcile level progress after expiry for student {} level {}: {}",
                            booking.getStudent().getUserId(), booking.getLevel().getLevelId(), ex.getMessage());
                }
            }
            // Bookings occupy seats on their slot; on expiry return the seat so capacity
            // frees up for other students.
            if (booking.getSlot() != null
                    && booking.getSlot().getSlotId() != null
                    && booking.getSlot().getStatus() == BookingSlot.SlotStatus.ACTIVE) {
                slotsToRecompute.add(booking.getSlot());
            }
        }

        studentBookingRepository.saveAll(allExpired);

        // Recompute each affected slot's booked_count from the remaining ACTIVE bookings,
        // clamped to a non-negative value. This is safer than blindly decrementing per booking
        // because multiple expiring bookings may share one slot and raw counts can drift.
        for (BookingSlot slotRef : slotsToRecompute) {
            Long slotId = slotRef.getSlotId();
            slotRepository.findById(slotId).ifPresent(slot -> {
                long active = studentBookingRepository
                        .countBySlot_SlotIdAndStatusIn(slotId, ACTIVE_BOOKING_STATUSES);
                int recomputed = (int) Math.max(0, active);
                if (slot.getBookedCount() == null || slot.getBookedCount() != recomputed) {
                    slot.setBookedCount(recomputed);
                    slot.setUpdatedAt(now);
                    slotRepository.save(slot);
                }
            });
        }

        log.info("Expired {} student bookings, recomputed seats for {} slot(s)",
                allExpired.size(), slotsToRecompute.size());
    }

    // ─── Validation Helpers ──────────────────────────────────────────

    private void validateStudentEligibility(Integer studentId, Assessment assessment) {
        // Validate course enrollment
        if (assessment.getCourse() != null) {
            boolean enrolled = courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(
                    assessment.getCourse().getCourseId(), studentId);
            if (!enrolled) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "You are not enrolled in this course");
            }
        }

        // Validate level eligibility if assessment has a level
        if (assessment.getLevel() != null) {
            if (!levelProgressionService.isAssessmentEligible(studentId, assessment.getLevel().getLevelId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "You are not eligible to book this assessment. Complete the required prerequisites first.");
            }
        }
    }

    private void validateSlotForBooking(BookingSlot slot, int assessmentDuration, LocalDateTime now) {
        if (slot.getStatus() != BookingSlot.SlotStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This booking slot is not open for booking");
        }
        if (slot.getOpensAt() != null && slot.getOpensAt().isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This booking slot is not yet open for booking");
        }
        if (slot.getClosesAt() != null && slot.getClosesAt().isBefore(now)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This booking slot has closed");
        }
        if (slot.getEndDateTime().isBefore(now)) {
            slot.setStatus(BookingSlot.SlotStatus.EXPIRED);
            slotRepository.save(slot);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This booking slot has expired");
        }
        // Slot duration must be >= assessment duration
        if (slot.getDurationMinutes() < assessmentDuration) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This booking slot duration (" + slot.getDurationMinutes()
                    + " min) is shorter than the required assessment duration (" + assessmentDuration + " min)");
        }
        // Check remaining capacity
        if (slot.getRemainingCapacity() <= 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This time slot is now fully booked");
        }
    }

    /**
     * Check if a venue allocation has capacity for a given time window.
     * Counts existing active bookings that overlap the window
     * and belong to allocations on the same venue.
     */
    /**
     * Enforces capacity for the specific venue allocation ("lane") this booking is being
     * assigned to. Counts active bookings that overlap the window and are
     * assigned to the SAME allocation, and compares against that allocation's own
     * capacity (not the venue's total physical capacity). This is the exact per-lane gate.
     */
    private boolean hasVenueCapacity(VenueAllocation allocation, BookingSlot slot, Integer requestingStudentId) {
        Long allocationId = allocation.getAllocationId();
        if (allocationId == null) {
            return true;
        }

        long bookedOnAllocation = studentBookingRepository.countAllocationOverlappingBookings(
                allocationId,
                slot.getStartDateTime(),
                slot.getEndDateTime(),
                ACTIVE_BOOKING_STATUSES);

        // The requesting student may already hold an active booking for this window on this
        // allocation (e.g. a re-book attempt); do not count their own booking against capacity.
        if (requestingStudentId != null && bookedOnAllocation > 0) {
            long ownOnAllocation = studentBookingRepository.countAllocationOverlappingBookingsForStudent(
                    allocationId, requestingStudentId, slot.getStartDateTime(), slot.getEndDateTime(),
                    ACTIVE_BOOKING_STATUSES);
            bookedOnAllocation -= ownOnAllocation;
        }

        int allocationCapacity = allocation.getCapacity() > 0
                ? allocation.getCapacity()
                : allocation.getVenue().getPhysicalCapacity();

        return bookedOnAllocation < allocationCapacity;
    }



    // ─── Attempt Creation ────────────────────────────────────────────

    private AssessmentAttempt createAttemptForBooking(Assessment assessment, User student, StudentBooking booking) {
        long used = attemptRepository.countByAssessment_AssessmentIdAndStudent_UserId(
                assessment.getAssessmentId(), student.getUserId());

        AssessmentAttempt previous = attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        assessment.getAssessmentId(), student.getUserId())
                .orElse(null);

        // Calculate deadline from slot end time
        LocalDateTime deadline = booking.getSlot() != null
                ? booking.getSlot().getEndDateTime()
                : AssessmentSlotTimeUtil.nowDateTime().plusMinutes(assessment.getDurationMinutes());

        AssessmentAttempt attempt = AssessmentAttempt.builder()
                .assessment(assessment)
                .student(student)
                .parentAttempt(previous)
                .attemptNumber((int) used + 1)
                .status(AssessmentAttempt.AttemptStatus.CREATED)
                .bookedAt(AssessmentSlotTimeUtil.nowDateTime())
                .deadlineAt(deadline)
                .effectiveDeadlineAt(deadline)
                .totalExtensionMinutes(0)
                .build();
        return attemptRepository.save(attempt);
    }

    // ─── Formatting ──────────────────────────────────────────────────

    private String formatSlotLabel(LocalDateTime start, LocalDateTime end) {
        String startLabel = start.format(TIME_FORMAT);
        String endLabel = end.format(TIME_FORMAT);
        return startLabel + " – " + endLabel;
    }
}
