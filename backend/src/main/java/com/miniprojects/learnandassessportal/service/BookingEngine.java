package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.BookingSlotResponse;
import com.miniprojects.learnandassessportal.dto.StudentBookingResponse;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final VenueAllocationRepository allocationRepository;
    private final LevelProgressionService levelProgressionService;
    private final UserRepository userRepository;
    private final AuthorizationPolicyService authorizationPolicyService;

    /** System settings (reads the admin-configured expired-slot cleanup period). */
    private final SystemSettingRepository systemSettingRepository;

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

        Integer courseId = assessment.getCourse().getCourseId();
        Long levelId = assessment.getLevel() != null ? assessment.getLevel().getLevelId() : null;
        if (!courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(courseId, studentId)) {
            return List.of();
        }

        // Find bookable slots for this assessment
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        List<BookingSlot> bookableSlots = slotRepository
            .findBookableSlotsForAssessment(assessmentId, courseId, levelId, now);

        // Group by time window (already unique due to BookingSlot design)
        // But we need to aggregate capacity across eligible venues
        List<BookingSlotResponse> availableSlots = new ArrayList<>();

        for (BookingSlot slot : bookableSlots) {
            boolean isOverlapping = studentBookingRepository.existsOverlappingBooking(
                    studentId, slot.getStartDateTime(), slot.getEndDateTime());
            boolean isFull = slot.getRemainingCapacity() <= 0;

            // Build response
            BookingSlotResponse response = new BookingSlotResponse();
            response.setSlotId(slot.getSlotId());
            response.setStartDateTime(slot.getStartDateTime());
            response.setEndDateTime(slot.getEndDateTime());
            response.setDurationMinutes(slot.getDurationMinutes());
            response.setDate(slot.getStartDateTime().toLocalDate().toString());
            response.setStartTime(slot.getStartDateTime().toLocalTime().withSecond(0).withNano(0).toString());
            response.setEndTime(slot.getEndDateTime().toLocalTime().withSecond(0).withNano(0).toString());
            response.setStatus(isFull ? "FULL" : (isOverlapping ? "OVERLAPPING" : "AVAILABLE"));
            response.setLabel(formatSlotLabel(slot.getStartDateTime(), slot.getEndDateTime()));
            response.setMaxCapacity(slot.getMaxCapacity());
            response.setBookedCount(slot.getBookedCount());
            response.setRemainingCapacity(slot.getRemainingCapacity());
            response.setOpensAt(slot.getOpensAt());
            response.setClosesAt(slot.getClosesAt());
            availableSlots.add(response);
        }

        // Sort by start time
        availableSlots.sort(Comparator.comparing(b -> b.getStartDateTime()));
        return availableSlots;
    }

    /**
     * Find all available booking slots for a course and optional level.
     * Accessible by any student enrolled in that course.
     */
    @Transactional(readOnly = true)
    public List<BookingSlotResponse> findAvailableSlotsForCourse(Integer studentId, Integer courseId, Long levelId) {
        if (!courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(courseId, studentId)) {
            return List.of();
        }

        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        List<BookingSlot> bookableSlots;
        if (levelId != null) {
            bookableSlots = slotRepository.findBookableSlotsForCourseLevel(courseId, levelId, now);
        } else {
            bookableSlots = slotRepository.findBookableSlotsForCourse(courseId, now);
        }

        List<BookingSlotResponse> availableSlots = new ArrayList<>();
        for (BookingSlot slot : bookableSlots) {
            boolean isOverlapping = studentBookingRepository.existsOverlappingBooking(
                    studentId, slot.getStartDateTime(), slot.getEndDateTime());
            boolean isFull = slot.getRemainingCapacity() <= 0;

            BookingSlotResponse response = new BookingSlotResponse();
            response.setSlotId(slot.getSlotId());
            response.setStartDateTime(slot.getStartDateTime());
            response.setEndDateTime(slot.getEndDateTime());
            response.setDurationMinutes(slot.getDurationMinutes());
            response.setDate(slot.getStartDateTime().toLocalDate().toString());
            response.setStartTime(slot.getStartDateTime().toLocalTime().withSecond(0).withNano(0).toString());
            response.setEndTime(slot.getEndDateTime().toLocalTime().withSecond(0).withNano(0).toString());
            response.setStatus(isFull ? "FULL" : (isOverlapping ? "OVERLAPPING" : "AVAILABLE"));
            response.setLabel(formatSlotLabel(slot.getStartDateTime(), slot.getEndDateTime()));
            response.setMaxCapacity(slot.getMaxCapacity());
            response.setBookedCount(slot.getBookedCount());
            response.setRemainingCapacity(slot.getRemainingCapacity());
            response.setOpensAt(slot.getOpensAt());
            response.setClosesAt(slot.getClosesAt());
            availableSlots.add(response);
        }

        availableSlots.sort(Comparator.comparing(b -> b.getStartDateTime()));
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

        // ── Step 4b: Per-cycle attempt gate (V062, reattempt redesign) ──
        // course_levels.attemptLimit is the per-cycle cap (separate from the legacy
        // assessment.attemptLimit total cap above). Once the current cycle is spent,
        // the student must wait for resetLevelForRedo (learning+quiz reset) to reopen
        // the assessment within the same course level.
        boolean cycleOk = levelProgressionService.canBookAssessmentAttempt(
                studentId,
                assessment.getLevel() != null ? assessment.getLevel().getLevelId() : null);
        if (!cycleOk) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Per-cycle attempt limit reached for this level. Reattempts reopen after the cycle resets.");
        }
        BookingSlot slot;
        try {
            // Load the slot ONCE through the pessimistic locking query. Loading it here (rather
            // than via a plain findById) is what keeps booked_count exact: the FOR UPDATE read
            // returns the latest committed row, and having a single managed instance means no
            // stale snapshot of the slot can later be incremented or compared (see Step 9/13).
            slot = slotRepository.findByIdForUpdate(slotId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Booking slot not found"));
        } catch (PessimisticLockingFailureException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This slot is temporarily busy. Please try again.");
        }

        // ── Step 6: Validate slot eligibility for this assessment ──
        // Uses the same scope resolution as the availability query
        // (BookingSlotRepository.findBookableSlotsForAssessment), so a slot the student was
        // offered is never rejected here. Eligibility rows are hierarchical wildcards: a
        // course-wide admin allocation (course set, level/assessment null) is bookable by
        // every assessment of that course. Matching on an exact assessment_id here made
        // those admin-configured slots unbookable ("This slot is not eligible...") even
        // though the read path had listed them.
        List<BookingSlotEligibility> authorizingEligibilities = slotEligibilityRepository
                .findAuthorizingEligibilities(
                        slotId,
                        assessmentId,
                        assessment.getCourse().getCourseId(),
                        assessment.getLevel() != null ? assessment.getLevel().getLevelId() : null);
        List<BookingSlotEligibility> allSlotEligibilities = slotEligibilityRepository.findBySlot_SlotId(slotId);
        if (!allSlotEligibilities.isEmpty() && authorizingEligibilities.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This slot is not eligible for the selected assessment");
        }

        // ── Step 7: Validate slot timing and duration ──
        int assessmentDuration = assessment.getDurationMinutes() != null ? assessment.getDurationMinutes() : 60;
        validateSlotForBooking(slot, assessmentDuration, now);

        // The pessimistic lock on the slot is already held (acquired during the single lock-aware
        // load above), so the capacity checks and the booked_count increment below are serialized
        // against every other booking attempt for this slot. Revalidation is unnecessary: the slot
        // cannot change state while we hold the lock.

        // ── Step 9: Check slot-level capacity ──
        int slotMax = slot.getMaxCapacity() != null ? slot.getMaxCapacity() : 0;
        int slotBooked = slot.getBookedCount() != null ? slot.getBookedCount() : 0;
        if (slotBooked >= slotMax) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This time slot is now fully booked");
        }

        // ── Step 10: Check for overlapping bookings across assessments ──
        if (studentBookingRepository.existsOverlappingBooking(
                studentId, slot.getStartDateTime(), slot.getEndDateTime())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You have an existing booking that overlaps with this time slot");
        }

        // ── Step 11: Find eligible venue allocations with real capacity ──
        // Deadlock-safe serialization per allocation lane:
        // The per-slot pessimistic lock (Step 5) serializes bookings for ONE slot, but slots
        // that share the same allocation (e.g. all 60-min lanes on Venue 1 / allocation 2) run
        // their FOR UPDATE lane-counts concurrently over the SAME student_bookings index range
        // → cross-lane gap/next-key-lock deadlocks (CannotAcquireLockException → 500). Fix:
        // acquire a pessimistic lock on the venue_allocation ROW before the lane count, so all
        // lanes of an allocation serialize on that single row; the count+insert region is then
        // atomic per allocation and no two lanes scan/insert that index range concurrently.
        // Lock order within a transaction stays: slot row (Step 5) → allocation row (here).
        List<BookingSlotAllocation> slotAllocations = slotAllocationRepository
                .findBySlot_SlotIdOrderByPriorityAsc(slotId);

        VenueAllocation chosenAllocation = null;
        for (BookingSlotAllocation slotAllocation : slotAllocations) {
            VenueAllocation allocation = slotAllocation.getAllocation();
            if (allocation.getEnabled()) {
                VenueAllocation lockedAllocation;
                try {
                    lockedAllocation = allocationRepository.findByIdForUpdate(allocation.getAllocationId())
                            .orElse(null);
                } catch (PessimisticLockingFailureException ex) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "This slot is temporarily busy. Please try again.");
                }
                if (lockedAllocation != null
                        && hasVenueCapacity(lockedAllocation, slot, studentId)) {
                    chosenAllocation = lockedAllocation;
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
                .slot(slot)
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

        try {
            booking = studentBookingRepository.save(booking);
        } catch (DataIntegrityViolationException ex) {
            // DB-layer backstop (V049 uq_student_bookings_active on the generated
            // active_booking_key): two fully-concurrent requests for the same
            // (student, assessment) can both pass the pre-lock Step 3 exists-check.
            // The unique index rejects the loser's INSERT — surface it as a clean
            // 409 instead of an unguarded 500.
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You already have an active booking for this assessment");
        }

        // ── Step 13: Increment the slot's booked count (atomic) ──
        slot.setBookedCount(slot.getBookedCount() + 1);
        slot.setUpdatedAt(now);
        slotRepository.save(slot);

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
        response.setSlotId(slot.getSlotId());
        response.setAssessmentId(assessment.getAssessmentId());
        response.setAssessmentTitle(assessment.getTitle());
        response.setCourseTitle(assessment.getCourse().getTitle());
        response.setLevelTitle(assessment.getLevel() != null ? assessment.getLevel().getTitle() : null);
        response.setSlotStartDateTime(slot.getStartDateTime());
        response.setSlotEndDateTime(slot.getEndDateTime());
        response.setSlotDurationMinutes(slot.getDurationMinutes());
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

    // ─── Instructor / Admin booking cancellation ───────────────────────

    /** Attempt states that mean the exam is under way, so the booking cannot be cancelled. */
    private static final Set<AssessmentAttempt.AttemptStatus> IN_FLIGHT_ATTEMPT_STATUSES = Set.of(
            AssessmentAttempt.AttemptStatus.STARTED,
            AssessmentAttempt.AttemptStatus.IN_PROGRESS,
            AssessmentAttempt.AttemptStatus.SUBMITTED,
            AssessmentAttempt.AttemptStatus.EVALUATING);

    /**
     * Instructor/admin cancellation of one student's booking.
     *
     * <p>Soft-delete only: the row is kept with status CANCELLED so the booking history and
     * the slot window stay auditable. The seat is released and the student's level status is
     * reconciled so they can re-book, exactly as the expiry path does. Attempts, submissions,
     * results and proctoring records are never touched.
     */
    @Transactional
    public Map<String, Object> cancelBookingByStaff(Long assessmentId, Long bookingId, String staffEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, staffEmail);
        StudentBooking booking = this.requireBookingForAssessment(assessmentId, bookingId);

        if (!ACTIVE_BOOKING_STATUSES.contains(booking.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only an active booking can be cancelled (current status: " + booking.getStatus() + ")");
        }
        Integer studentId = booking.getStudent().getUserId();
        if (this.attemptRepository
                .existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
                        assessmentId, studentId, IN_FLIGHT_ATTEMPT_STATUSES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This student is currently sitting the exam; the booking cannot be cancelled");
        }

        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        BookingSlot slot = booking.getSlot();
        booking.setStatus(StudentBooking.BookingStatus.CANCELLED);
        booking.setUpdatedAt(now);
        this.studentBookingRepository.save(booking);

        // Same level roll-back the expiry path performs, so a cancelled slot becomes
        // re-bookable for the student instead of leaving them blocked on BOOKED.
        //
        // It runs AFTER commit, in its own transaction: the reconcile is genuinely
        // best-effort, and calling it inside this transaction would let any failure
        // mark it rollback-only, turning a successful cancellation into a 500.
        Long levelId = booking.getLevel() != null ? booking.getLevel().getLevelId() : null;
        if (levelId != null) {
            this.afterCommit(() -> {
                try {
                    this.levelProgressionService.reconcileBookedAssessmentStatus(studentId, levelId);
                } catch (Exception ex) {
                    log.debug("Could not reconcile level progress after cancellation for student {} level {}: {}",
                            studentId, levelId, ex.getMessage());
                }
            });
        }
        this.recomputeSlotSeat(slot);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("bookingId", booking.getBookingId());
        response.put("status", booking.getStatus());
        response.put("action", "CANCELLED");
        response.put("studentId", studentId);
        return response;
    }

    /**
     * Runs the given follow-up after the current transaction commits, so its failure
     * can never roll back or fail the work that has already been durably saved.
     * Falls back to running inline when there is no active transaction.
     */
    private void afterCommit(Runnable followUp) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            followUp.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                followUp.run();
            }
        });
    }

    /**
     * Instructor/admin removal of one student's booking.
     *
     * <p>Hard-deletes the transient booking row so it stops occupying the slot, but ONLY
     * while no assessment history exists for that student. Once an attempt exists the
     * booking is part of the audit trail of a real exam, so the caller must cancel instead —
     * this is what keeps {@code assessment_attempts}/{@code assessment_results} intact.
     */
    @Transactional
    public Map<String, Object> removeBookingByStaff(Long assessmentId, Long bookingId, String staffEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, staffEmail);
        StudentBooking booking = this.requireBookingForAssessment(assessmentId, bookingId);

        Integer studentId = booking.getStudent().getUserId();
        long attempts = this.attemptRepository
                .countByAssessment_AssessmentIdAndStudent_UserId(assessmentId, studentId);
        if (attempts > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This booking has assessment history (" + attempts + " attempt"
                            + (attempts == 1 ? "" : "s") + "); cancel it instead of removing it");
        }

        BookingSlot slot = booking.getSlot();
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        this.studentBookingRepository.delete(booking);
        this.studentBookingRepository.flush();

        this.recomputeSlotSeat(slot);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("bookingId", bookingId);
        response.put("action", "REMOVED");
        response.put("studentId", studentId);
        return response;
    }

    private StudentBooking requireBookingForAssessment(Long assessmentId, Long bookingId) {
        StudentBooking booking = (StudentBooking) this.studentBookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        Long bookingAssessmentId = booking.getAssessment() != null
                ? booking.getAssessment().getAssessmentId() : null;
        if (!assessmentId.equals(bookingAssessmentId)) {
            // Do not leak the existence of a booking belonging to another assessment.
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
        }
        return booking;
    }

    /** Recomputes a slot's booked_count from the remaining ACTIVE bookings (counter-drift guard). */
    private void recomputeSlotSeat(BookingSlot slotRef) {
        if (slotRef == null || slotRef.getSlotId() == null
                || slotRef.getStatus() != BookingSlot.SlotStatus.ACTIVE) {
            return;
        }
        Long slotId = slotRef.getSlotId();
        this.slotRepository.findById(slotId).ifPresent(slot -> {
            long active = this.studentBookingRepository
                    .countBySlot_SlotIdAndStatusIn(slotId, ACTIVE_BOOKING_STATUSES);
            int recomputed = (int) Math.max(0, active);
            if (slot.getBookedCount() == null || slot.getBookedCount() != recomputed) {
                slot.setBookedCount(recomputed);
                slot.setUpdatedAt(AssessmentSlotTimeUtil.nowDateTime());
                this.slotRepository.save(slot);
            }
        });
    }

    /**
     * Hourly: remove EXPIRED booking slots (and their student bookings) once the
     * admin-configured retention period has elapsed after the slot's end time.
     *
     * <p>Lifecycle shaping is purely TIME-based (slot dates/times + booking status
     * + the configured retention) — course/level/assessment progress statuses play
     * no role, matching the "expired slot is just an old time window" model. The
     * retention (hours after end_datetime) is read from
     * system_settings.booking_slot_cleanup_hours (Admin-editable via
     * GET/PUT /api/admin/settings); 0 disables auto-cleanup.
     *
     * <p>Delete order is FK-safe: every child table references booking_slots with
     * NO ACTION delete rules, so student_bookings → booking_slot_allocations →
     * booking_slot_eligibilities must be removed before the slot row itself.
     */
    @Scheduled(cron = "0 10 * * * *")
    @Transactional
    public void cleanupExpiredSlots() {
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();

        Integer cleanupHours = systemSettingRepository.findById(1)
                .map(SystemSetting::getBookingSlotCleanupHours)
                .orElse(24);
        if (cleanupHours == null || cleanupHours <= 0) {
            return;
        }

        LocalDateTime cutoff = now.minusHours(cleanupHours);
        List<Long> staleIds = slotRepository
                .findIdsByStatusAndEndDateTimeBefore(BookingSlot.SlotStatus.EXPIRED, cutoff);

        if (staleIds.isEmpty()) {
            return;
        }

        // Detach the PERMANENT attempt history from the TRANSIENT booking rows FIRST.
        // assessment_attempts.booking_id -> student_bookings.booking_id is NO ACTION, so
        // deleting a booking that an attempt still references raises an FK violation and
        // rolls this whole transaction back — which is exactly why expired bookings used
        // to survive cleanup and keep showing up in the Instructor "Slot Booked Students"
        // view. Clearing the pointer keeps every attempt, result, submission and
        // proctoring record (each attempt carries its own started/submitted/completed
        // timestamps and slot-window snapshot), so no assessment history is lost.
        int attemptsDetached = attemptRepository.detachFromSlots(staleIds);

        // Delete everything with bulk JPQL and work ONLY on slot IDs. Hibernate's
        // persistence context must never see a materialized BookingSlot (or its children)
        // while a bulk @Modifying delete orphans them mid-loop — the next auto-flush would
        // throw TransientObjectException ("persistent instance references an unsaved
        // transient instance of BookingSlot"). Count via COUNT query, delete via JPQL.
        int bookingsDeleted = 0;
        for (Long slotId : staleIds) {
            bookingsDeleted += studentBookingRepository.countBySlot_SlotIdAndStatusIn(
                    slotId, List.of(StudentBooking.BookingStatus.values()));
            studentBookingRepository.deleteBySlot_SlotId(slotId);
            slotAllocationRepository.deleteBySlotIdBulk(slotId);
            slotEligibilityRepository.deleteBySlotIdBulk(slotId);
            slotRepository.deleteSlotByIdBulk(slotId);
        }

        log.info("Auto-removed {} expired booking slots (+{} student bookings, {} attempts "
                        + "detached and preserved) older than {}h",
                staleIds.size(), bookingsDeleted, attemptsDetached, cleanupHours);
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
     *
     * <p>Deadlock note: the overlapping slot IDs are resolved with a plain (non-locking) read,
     * and the counting read locks ONLY student_bookings rows (slot_id IN ... FOR UPDATE). It
     * never locks booking_slots rows — the previous form (INNER JOIN booking_slots ... FOR
     * UPDATE) made transactions that already held the allocation row lock (Step 11) additionally
     * want booking_slots row locks held by other transactions still waiting on Step 11 → AB-BA
     * deadlock across lanes of one allocation.
     */
    private boolean hasVenueCapacity(VenueAllocation allocation, BookingSlot slot, Integer requestingStudentId) {
        Long allocationId = allocation.getAllocationId();
        if (allocationId == null) {
            return true;
        }

        // Plain read: never touches booking_slots with a lock.
        List<Long> overlappingSlotIds = slotRepository
                .findSlotIdsOverlappingWindow(slot.getStartDateTime(), slot.getEndDateTime());
        if (overlappingSlotIds.isEmpty()) {
            return true;
        }

        // ── Per-allocation capacity gate ──
        long bookedOnAllocation = studentBookingRepository.countAllocationOverlappingBookingsForUpdate(
                allocationId, overlappingSlotIds);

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

        if (bookedOnAllocation >= allocationCapacity) {
            return false;
        }

        // ── Venue-level capacity gate ──
        // All allocations on the same venue share the physical space. Even if this
        // allocation has free lanes, the venue's total concurrent occupancy must not
        // exceed its physical capacity. This prevents: 60-min allocation full but
        // 30-min allocation on the same venue accepting students that together
        // overflow the venue.
        Venue venue = allocation.getVenue();
        if (venue != null && venue.getPhysicalCapacity() != null) {
            List<Long> allVenueAllocationIds = allocationRepository
                    .findAllocationIdsByVenueId(venue.getVenueId());
            if (allVenueAllocationIds != null && !allVenueAllocationIds.isEmpty()) {
                long totalOnVenue;
                if (requestingStudentId != null) {
                    totalOnVenue = studentBookingRepository
                            .countVenueOverlappingBookingsExcludingStudent(
                                    allVenueAllocationIds,
                                    slot.getStartDateTime(), slot.getEndDateTime(),
                                    requestingStudentId);
                } else {
                    totalOnVenue = studentBookingRepository
                            .countVenueOverlappingBookings(
                                    allVenueAllocationIds,
                                    slot.getStartDateTime(), slot.getEndDateTime());
                }
                if (totalOnVenue >= venue.getPhysicalCapacity()) {
                    log.debug("Venue {} capacity exceeded: {} bookings >= {} capacity",
                            venue.getName(), totalOnVenue, venue.getPhysicalCapacity());
                    return false;
                }
            }
        }

        return true;
    }



    // ─── Attempt Creation ────────────────────────────────────────────

    private AssessmentAttempt createAttemptForBooking(Assessment assessment, User student, StudentBooking booking) {
        long used = attemptRepository.countByAssessment_AssessmentIdAndStudent_UserId(
                assessment.getAssessmentId(), student.getUserId());

        AssessmentAttempt previous = attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        assessment.getAssessmentId(), student.getUserId())
                .orElse(null);

        // Register this attempt against the (student, level) cycle counters (V062).
        // For level-less assessments this returns 1 and touches nothing.
        int attemptCycle = levelProgressionService.registerAssessmentAttempt(
                student.getUserId(),
                assessment.getLevel() != null ? assessment.getLevel().getLevelId() : null);

        // Calculate deadline from slot end time
        LocalDateTime deadline = booking.getSlot() != null
                ? booking.getSlot().getEndDateTime()
                : AssessmentSlotTimeUtil.nowDateTime().plusMinutes(assessment.getDurationMinutes());

        // V066: snapshot the slot window on the attempt. The booking row is deleted by the
        // retention sweep / delete cascades, but the attempt is the permanent audit record
        // the report timeline and the booked-students view read.
        LocalDateTime slotStart = booking.getSlot() != null
                ? booking.getSlot().getStartDateTime()
                : null;

        AssessmentAttempt attempt = AssessmentAttempt.builder()
                .assessment(assessment)
                .student(student)
                .parentAttempt(previous)
                .attemptNumber((int) used + 1)
                .attemptCycle(attemptCycle)
                .status(AssessmentAttempt.AttemptStatus.CREATED)
                .bookedAt(AssessmentSlotTimeUtil.nowDateTime())
                .slotStartAt(slotStart)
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
