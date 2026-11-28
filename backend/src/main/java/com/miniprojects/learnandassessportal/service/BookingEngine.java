package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.BookingSlotResponse;
import com.miniprojects.learnandassessportal.dto.StudentBookingResponse;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionTemplate;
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

    /**
     * Reads the Admin-configured expired-slot retention
     * (system_settings.booking_slot_cleanup_hours) — the one place that setting is
     * interpreted, so the retention sweep and the student's notice window can never
     * drift apart.
     */
    private final BookingNoticeService bookingNoticeService;

    /**
     * Resolves the Spring-managed {@code TransactionTemplate} so a post-commit
     * follow-up can run in a genuinely NEW transaction. This is required, not an
     * optimization: {@code afterCommit()} callbacks still run while the just-committed
     * transaction is marked active on the thread, so a plain {@code @Transactional}
     * call made there PARTICIPATES in that finished transaction — it never flushes
     * and never commits, and the write is dropped on session close (observed live:
     * the reconcile logged success while {@code level_progress} stayed {@code BOOKED},
     * leaving a cancelled student unable to re-book).
     */
    private final ObjectProvider<TransactionTemplate> transactionTemplateProvider;

    /**
     * Writes the staff booking-management audit events (BOOKING_CREATED /
     * BOOKING_CANCELLED / BOOKING_REMOVED / BOOKING_RESCHEDULED) with explicit
     * before/after state pairs. Its own REQUIRES_NEW transaction, so an audit
     * failure can never roll a completed booking write back.
     */
    private final AuditLogService auditLogService;

    /**
     * Work checks for the cancel/remove pristine-placeholder decision: an attempt
     * that already carries a submission or a result sat (or was graded) and must
     * never be deleted or refunded.
     */
    private final AssessmentSubmissionRepository submissionRepository;
    private final AssessmentResultRepository resultRepository;
    private final com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository attendanceRepository;

    /**
     * In-app inbox (STU-A09). A confirmed seat is the classic "I had no idea" moment —
     * the student previously had to re-open the level page to find out. Emitted after
     * commit so a notification can never describe a booking that rolled back.
     */
    private final NotificationService notificationService;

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
        if (levelId != null && levelProgressionService.isAssessmentCooldownActive(studentId, levelId)) {
            return List.of();
        }

        // Find bookable slots for this assessment
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        List<BookingSlot> bookableSlots = slotRepository
            .findBookableSlotsForAssessment(assessmentId, courseId, levelId, now);

        // Filter by duration compatibility (slot duration must be >= assessment duration)
        List<BookingSlot> compatibleSlots = bookableSlots.stream()
                .filter(slot -> slot.getDurationMinutes() >= assessmentDuration)
                .collect(Collectors.toList());

        // Group by time window (already unique due to BookingSlot design)
        // But we need to aggregate capacity across eligible venues
        List<BookingSlotResponse> availableSlots = new ArrayList<>();

        for (BookingSlot slot : compatibleSlots) {
            boolean isOverlapping = studentBookingRepository.existsOverlappingBooking(
                    studentId, slot.getStartDateTime(), slot.getEndDateTime());
            boolean isFull = slot.getRemainingCapacity() <= 0;
            boolean isPast = (slot.getEndDateTime() != null && !slot.getEndDateTime().isAfter(now))
                    || (slot.getStartDateTime() != null && !slot.getStartDateTime().isAfter(now));

            // Build response
            BookingSlotResponse response = new BookingSlotResponse();
            response.setSlotId(slot.getSlotId());
            response.setStartDateTime(slot.getStartDateTime());
            response.setEndDateTime(slot.getEndDateTime());
            response.setDurationMinutes(slot.getDurationMinutes());
            response.setDate(slot.getStartDateTime().toLocalDate().toString());
            response.setStartTime(slot.getStartDateTime().format(TIME_FORMAT));
            response.setEndTime(slot.getEndDateTime().format(TIME_FORMAT));
            response.setStatus(isPast ? "UNAVAILABLE" : (isFull ? "FULL" : (isOverlapping ? "OVERLAPPING" : "AVAILABLE")));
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
        if (levelId != null && levelProgressionService.isAssessmentCooldownActive(studentId, levelId)) {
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
            boolean isPast = (slot.getEndDateTime() != null && !slot.getEndDateTime().isAfter(now))
                    || (slot.getStartDateTime() != null && !slot.getStartDateTime().isAfter(now));

            BookingSlotResponse response = new BookingSlotResponse();
            response.setSlotId(slot.getSlotId());
            response.setStartDateTime(slot.getStartDateTime());
            response.setEndDateTime(slot.getEndDateTime());
            response.setDurationMinutes(slot.getDurationMinutes());
            response.setDate(slot.getStartDateTime().toLocalDate().toString());
            response.setStartTime(slot.getStartDateTime().format(TIME_FORMAT));
            response.setEndTime(slot.getEndDateTime().format(TIME_FORMAT));
            response.setStatus(isPast ? "UNAVAILABLE" : (isFull ? "FULL" : (isOverlapping ? "OVERLAPPING" : "AVAILABLE")));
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

        // ── Step 2: Check no existing active booking for this assessment ──
        // Runs BEFORE the eligibility/attempt gates: booking flips the student's level
        // status to BOOKED, so a re-book evaluated eligibility first and wrongly reported
        // 403 "Complete the required prerequisites first" instead of the truthful 409.
        if (studentBookingRepository.existsByStudent_UserIdAndAssessment_AssessmentIdAndStatusIn(
                studentId, assessmentId, ACTIVE_BOOKING_STATUSES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You already have an active booking for this assessment");
        }

        // ── Step 2b: No new booking while an exam for this assessment is under way ──
        // Guards the mid-exam expiry race: the hourly sweep must never mark a booking
        // EXPIRED while its attempt is still in flight (see expireActiveBookings), and
        // even if it somehow did, the active-booking check above would then pass — this
        // backstop refuses a second seat until the in-flight attempt reaches a terminal
        // state, so one student can never sit two concurrent attempts.
        if (attemptRepository.existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
                assessmentId, studentId, IN_FLIGHT_ATTEMPT_STATUSES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You have an exam in progress for this assessment");
        }

        // ── Step 3: Validate student eligibility ──
        validateStudentEligibility(studentId, assessment);

        // ── Step 4: Check attempt limit ──
        // Counted EXACTLY the way the finish gate counts (AssessmentService.attemptsUsedForLimit):
        // finished attempts (COMPLETED) plus unattended EXPIRED no-show bookings. The old shape
        // counted EVERY attempt row here while the finish gate used this narrower rule, so the two
        // gates drifted: a staff cancel/move that disposed of a never-started placeholder attempt
        // still had its seat counted here forever and the student was refused with
        // "Attempt limit reached" even though the finish gate would have counted zero.
        // Keep this computation identical to attemptsUsedForLimit or the gates diverge again.
        Integer attemptLimit = assessment.getAttemptLimit();
        long attemptsUsed = this.attemptRepository
                .countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(
                        assessmentId, studentId, AssessmentAttempt.AttemptStatus.COMPLETED)
                + this.studentBookingRepository
                .countByStudent_UserIdAndAssessment_AssessmentIdAndStatus(
                        studentId, assessmentId, StudentBooking.BookingStatus.EXPIRED);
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
        //
        // The cap can also be spent WITHOUT any graded fail ever running — bookings
        // swept to EXPIRED by a no-show, a staff-cancelled seat, or a TERMINATED
        // attempt that never produced a result. In that case nothing else would ever
        // fire resetLevelForRedo and the student would be refused forever. When the
        // gate refuses we self-heal the stranded cycle in an ISOLATED transaction
        // (REQUIRES_NEW, so the 409 thrown below cannot roll the reset back) and
        // answer with the truthful "redo learning and quiz" message instead of the
        // dead-end "reattempts reopen after the cycle resets".
        boolean cycleOk = levelProgressionService.canBookAssessmentAttempt(
                studentId,
                assessment.getLevel() != null ? assessment.getLevel().getLevelId() : null);
        if (!cycleOk) {
            Long levelIdForReopen = assessment.getLevel() != null ? assessment.getLevel().getLevelId() : null;
            boolean reopened = reopenExhaustedCycleIsolated(studentId, levelIdForReopen);
            throw new ResponseStatusException(HttpStatus.CONFLICT, reopened
                    ? "Your attempt cycle has been reset for this level. Complete the level's lessons and quiz to unlock a new attempt."
                    : "Per-cycle attempt limit reached for this level. Reattempts reopen after the cycle resets.");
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
        // See chooseAllocationForSlot for the lock order and why it is per-allocation.
        VenueAllocation chosenAllocation = chooseAllocationForSlot(slot, studentId);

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
                // STU-029: this catch used to swallow everything at DEBUG, so a booking
                // committed BOOKED with no matching level_progress write was invisible.
                // A business refusal (level not eligible) is expected and non-fatal —
                // the reconcile path heals it. Anything else is a real failure that
                // strands the student at BOOKED, so log it loudly with context.
                if (ex instanceof ResponseStatusException) {
                    log.info("Level progression left as-is for student {} level {} after booking assessment {} ({}): {}",
                            studentId, assessment.getLevel().getLevelId(), assessmentId,
                            ex.getClass().getSimpleName(), ex.getMessage());
                } else {
                    log.warn("Booking row created but bookAssessment failed for student {} level {} assessment {} "
                                    + "- level_progress may be stranded at BOOKED and needs reconcile: {}",
                            studentId, assessment.getLevel().getLevelId(), assessmentId, ex.toString(), ex);
                }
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

        // STU-A09: the seat is durably saved, so announce it AFTER commit. The student
        // had no in-app signal that a booking went through; the level page was the only
        // place it appeared. Best-effort and post-commit, so this can never fail or
        // roll back a booking that has already been written.
        final Long bookedSlotId = slot.getSlotId();
        final java.time.LocalDateTime bookedStart = slot.getStartDateTime();
        final String bookedVenue = booking.getAllocatedVenueName();
        final Long bookedAssessmentId = assessment.getAssessmentId();
        final String bookedAssessmentTitle = assessment.getTitle();
        final String bookedLink = assessment.getLevel() != null && assessment.getCourse() != null
                ? "/student/courses/" + assessment.getCourse().getCourseId()
                        + "/levels/" + assessment.getLevel().getLevelId() + "/assessment"
                : "/student/my-courses";
        this.afterCommit(() -> {
            try {
                String when = bookedStart != null ? " on " + bookedStart : "";
                this.notificationService.notifyUser(studentId, "BOOKING_CONFIRMED",
                        "Assessment slot booked",
                        "Your seat for " + bookedAssessmentTitle + " is confirmed" + when + "."
                                + (bookedVenue != null ? " Venue: " + bookedVenue + "." : ""),
                        bookedLink);
            } catch (RuntimeException ex) {
                log.warn("Booking notification could not be emitted for student {} assessment {} slot {}: {}",
                        studentId, bookedAssessmentId, bookedSlotId, ex.toString());
            }
        });
        return response;
    }

    // ─── Lifecycle Sweep ─────────────────────────────────────────────

    /**
     * Every minute: mark ACTIVE slots whose end datetime has passed as EXPIRED.
     *
     * <p>Runs on a one-minute tick rather than hourly so the stored status keeps up
     * with reality. Reads derive the status anyway (see
     * {@code BookingSlotAdminService#effectiveStatus}), but persisting quickly keeps
     * the column, the admin filters and the counters truthful without depending on
     * a read having happened. The query is a status+end-time scan over a small table.
     */
    @Scheduled(cron = "0 * * * * *")
    @Transactional
    public void expireClosedSlots() {
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        List<BookingSlot> byEndTime = slotRepository
                .findByStatusAndEndDateTimeBefore(BookingSlot.SlotStatus.ACTIVE, now);
        List<BookingSlot> expired = new ArrayList<>(byEndTime != null ? byEndTime : List.of());

        List<BookingSlot> activeSlots = slotRepository.findByStatus(BookingSlot.SlotStatus.ACTIVE);
        if (activeSlots != null) {
            for (BookingSlot slot : activeSlots) {
                if (expired.contains(slot)) continue;
                boolean isExpired = false;
                if (slot.getStartDateTime() != null) {
                    if (slot.getStartDateTime().toLocalDate().isBefore(now.toLocalDate())) {
                        isExpired = true;
                    } else if (slot.getDurationMinutes() != null && slot.getDurationMinutes() > 0) {
                        LocalDateTime calcEnd = slot.getStartDateTime().plusMinutes(slot.getDurationMinutes());
                        if (!calcEnd.isAfter(now)) {
                            isExpired = true;
                        }
                    }
                }
                if (isExpired) {
                    expired.add(slot);
                }
            }
        }

        for (BookingSlot slot : expired) {
            slot.setStatus(BookingSlot.SlotStatus.EXPIRED);
            slot.setUpdatedAt(now);
        }
        if (!expired.isEmpty()) {
            slotRepository.saveAll(expired);
            log.info("Expired {} booking slots", expired.size());
        }
    }

    /** Expire student bookings whose slot has ended without attendance. */
    @Scheduled(fixedDelay = 60000)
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
        List<StudentBooking> expiredNow = new ArrayList<>();

        for (StudentBooking booking : allExpired) {
            // Never expire a booking whose attempt is still in flight (a time extension
            // or a slow finish can run past the slot end). Expiring mid-exam would free
            // the seat, reconcile the level back to ELIGIBLE and let the student book a
            // SECOND attempt while attempt #1 is still running (resolveCurrentAttempt
            // would then prefer the newer row and orphan the in-flight work).
            Integer studentId = booking.getStudent() != null ? booking.getStudent().getUserId() : null;
            Long assessmentId = booking.getAssessment() != null ? booking.getAssessment().getAssessmentId() : null;
            if (studentId != null && assessmentId != null && attemptRepository
                    .existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
                            assessmentId, studentId, IN_FLIGHT_ATTEMPT_STATUSES)) {
                log.info("Skipped expiry of booking {}: exam attempt still in flight", booking.getBookingId());
                continue;
            }
            booking.setStatus(StudentBooking.BookingStatus.EXPIRED);
            booking.setUpdatedAt(now);
            expiredNow.add(booking);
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

        if (!expiredNow.isEmpty()) {
            studentBookingRepository.saveAll(expiredNow);
        }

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
                expiredNow.size(), slotsToRecompute.size());
    }

    // ─── Instructor / Admin booking cancellation ───────────────────────

    /** Attempt states that mean the exam is under way, so the booking cannot be cancelled. */
    private static final Set<AssessmentAttempt.AttemptStatus> IN_FLIGHT_ATTEMPT_STATUSES = Set.of(
            AssessmentAttempt.AttemptStatus.STARTED,
            AssessmentAttempt.AttemptStatus.IN_PROGRESS,
            AssessmentAttempt.AttemptStatus.SUBMITTED,
            AssessmentAttempt.AttemptStatus.EVALUATING);

    /** Null-safe audit actor role, mirroring {@code AssessmentService.actorRoleFor}. */
    private String actorRoleFor(String email) {
        return this.userRepository.findByEmail(email).map(u -> u.getRole().name()).orElse(null);
    }

    /** Every attempt row bound to this booking (usually one; the start-time lazy claim can add one). */
    private List<AssessmentAttempt> seatAttempts(StudentBooking booking) {
        if (booking.getBookingId() == null) {
            return List.of();
        }
        return this.attemptRepository.findByBooking_BookingId(booking.getBookingId());
    }

    /**
     * True for a placeholder attempt that has never sat: a pre-start state
     * (CREATED/ELIGIBLE), no recorded work, no result, and not the parent of any
     * reattempt chain. Only such an attempt may be deleted (staff remove) or
     * refunded (staff cancel/remove) — anything else is exam history and is
     * preserved byte-for-byte.
     */
    private boolean isPristinePlaceholder(AssessmentAttempt attempt) {
        if (attempt == null || attempt.getAttemptId() == null) {
            return false;
        }
        AssessmentAttempt.AttemptStatus status = attempt.getStatus();
        if (status != AssessmentAttempt.AttemptStatus.CREATED
                && status != AssessmentAttempt.AttemptStatus.ELIGIBLE) {
            return false;
        }
        if (this.submissionRepository.existsByAttempt_AttemptId(attempt.getAttemptId())) {
            return false;
        }
        if (this.resultRepository.existsByAttempt_AttemptId(attempt.getAttemptId())) {
            return false;
        }
        return !this.attemptRepository.existsByParentAttempt_AttemptId(attempt.getAttemptId());
    }

    /**
     * Refunds the per-cycle seat (V062 counters, mirror of
     * {@code LevelProgressionService.registerAssessmentAttempt}) for a booking whose
     * attempts are ALL still pristine placeholders — the seat was consumed at book
     * time but no exam ever sat, so without this the student's cycle would stay spent
     * on a seat that no longer exists. One attempt carrying any history (started,
     * terminated, submitted, graded, or a parent of a reattempt chain) means the seat
     * produced a real exam, and nothing is refunded. Returns true when a refund was
     * applied (at most one per booking; the cycle-match guard inside the service makes
     * a repeat call a no-op anyway).
     */
    private boolean refundSeatForBooking(StudentBooking booking) {
        Long levelId = booking.getLevel() != null ? booking.getLevel().getLevelId() : null;
        if (levelId == null || booking.getStudent() == null) {
            return false;
        }
        List<AssessmentAttempt> linked = this.seatAttempts(booking);
        if (linked.isEmpty()) {
            return false;
        }
        for (AssessmentAttempt attempt : linked) {
            if (!this.isPristinePlaceholder(attempt)) {
                return false;
            }
        }
        return this.levelProgressionService.refundAssessmentAttempt(
                booking.getStudent().getUserId(), levelId, linked.get(0).getAttemptCycle());
    }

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

        // Snapshot BEFORE the write for the audit trail: status, seat, and the linked
        // attempt (the record whose fate the refund decision below depends on).
        Map<String, Object> beforeState = new LinkedHashMap<>();
        beforeState.put("bookingId", booking.getBookingId());
        beforeState.put("assessmentId", assessmentId);
        beforeState.put("studentId", studentId);
        beforeState.put("slotId", booking.getSlot() != null ? booking.getSlot().getSlotId() : null);
        beforeState.put("status", booking.getStatus() != null ? booking.getStatus().name() : null);

        List<AssessmentAttempt> linkedAttempts = this.seatAttempts(booking);
        List<Long> linkedAttemptIds = linkedAttempts.stream()
                .map(AssessmentAttempt::getAttemptId).filter(Objects::nonNull).toList();
        beforeState.put("attemptIds", linkedAttemptIds);

        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        BookingSlot slot = booking.getSlot();
        booking.setStatus(StudentBooking.BookingStatus.CANCELLED);
        booking.setUpdatedAt(now);
        this.studentBookingRepository.save(booking);

        // Refund the per-cycle seat ONLY when the linked attempt is still a pristine
        // placeholder (never started, no work, no result). A cancelled booking whose
        // attempt already sat keeps its counters and its rows untouched — the soft
        // cancel preserves exam history; only an unrealized seat is given back.
        boolean cycleRefunded = this.refundSeatForBooking(booking);

        // Same level roll-back the expiry path performs, so a cancelled slot becomes
        // re-bookable for the student instead of leaving them blocked on BOOKED.
        //
        // It runs AFTER commit, in its own transaction: the reconcile is genuinely
        // best-effort, and calling it inside this transaction would let any failure
        // mark it rollback-only, turning a successful cancellation into a 500.
        this.reconcileLevelAfterCommit("cancellation", studentId,
                booking.getLevel() != null ? booking.getLevel().getLevelId() : null);
        this.recomputeSlotSeat(slot);

        this.afterCommit(() -> {
            try {
                String title = booking.getAssessment() != null ? booking.getAssessment().getTitle() : "Assessment";
                String link = booking.getLevel() != null && booking.getAssessment() != null && booking.getAssessment().getCourse() != null
                        ? "/student/my-courses/" + booking.getAssessment().getCourse().getCourseId() + "/learn"
                        : "/student/my-courses";
                this.notificationService.notifyUser(
                        studentId,
                        "BOOKING_CANCELLED",
                        "Booking Cancelled",
                        "Your booking for " + title + " has been cancelled by staff. You are now free to book another slot.",
                        link);
            } catch (Exception ex) {
                log.warn("Booking cancelled notification could not be emitted for student {} booking {}: {}",
                        studentId, bookingId, ex.toString());
            }
        });

        Map<String, Object> afterState = new LinkedHashMap<>();
        afterState.put("bookingId", booking.getBookingId());
        afterState.put("assessmentId", assessmentId);
        afterState.put("studentId", studentId);
        afterState.put("slotId", slot != null ? slot.getSlotId() : null);
        afterState.put("status", booking.getStatus().name());
        afterState.put("attemptIds", linkedAttemptIds);
        afterState.put("cycleRefunded", cycleRefunded);
        this.auditLogService.logEvent(
                staffEmail, this.actorRoleFor(staffEmail),
                "STUDENT_BOOKING", String.valueOf(bookingId), "BOOKING_CANCELLED",
                beforeState, afterState, null, null,
                "Instructor/admin cancelled a student booking (soft: row kept as CANCELLED)");

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("bookingId", booking.getBookingId());
        response.put("status", booking.getStatus());
        response.put("action", "CANCELLED");
        response.put("studentId", studentId);
        response.put("attemptIds", linkedAttemptIds);
        response.put("cycleRefunded", cycleRefunded);
        response.put("message", "Booking cancelled"
                + (cycleRefunded ? "; the attempt seat was returned to the student" : ""));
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
     * Runs the level roll-back after the booking write has committed, in its OWN
     * transaction.
     *
     * <p>The isolation is deliberate on both axes. Post-commit: a failure inside the
     * cancellation transaction would mark it rollback-only and turn a successful
     * cancellation into a 500. {@code REQUIRES_NEW}: the callback executes while the
     * finished transaction is still flagged active on the thread, so a bare
     * {@code @Transactional} call would join it and its {@code save} would never be
     * flushed — the reconcile would appear to succeed while the database kept
     * {@code BOOKED}, permanently blocking a re-book (see
     * {@code TransactionTemplate} use in {@code AssessmentService} for the same
     * reason on the finish path).
     *
     * <p>Best-effort: any failure is logged and swallowed, leaving the stale
     * {@code BOOKED} in place for the next reconcile caller rather than failing the
     * caller's own write.
     */
    private void reconcileLevelAfterCommit(String action, Integer studentId, Long levelId) {
        if (levelId == null) {
            return;
        }
        this.afterCommit(() -> {
            try {
                TransactionTemplate isolated = new TransactionTemplate(
                        this.transactionTemplateProvider.getObject().getTransactionManager());
                isolated.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                isolated.executeWithoutResult(status ->
                        this.levelProgressionService.reconcileBookedAssessmentStatus(studentId, levelId));
            } catch (Exception ex) {
                log.warn("Could not reconcile level progress after {} for student {} level {}: {}",
                        action, studentId, levelId, ex.toString());
            }
        });
    }

    /**
     * Applies the stranded-cycle self-heal in its OWN transaction so it survives the
     * 409 this booking call is about to throw.
     *
     * <p>{@code REQUIRES_NEW} is the whole point: the reset runs while the booking
     * transaction is still open, and the {@code ResponseStatusException} thrown
     * immediately after marks that outer transaction rollback-only — a bare
     * {@code @Transactional} reset would be discarded with it, leaving the student
     * still stranded. Best-effort: any failure is logged and swallowed, falling back
     * to the original dead-end message rather than failing the booking call.
     *
     * @return true when a reset was actually applied
     */
    private boolean reopenExhaustedCycleIsolated(Integer studentId, Long levelId) {
        if (levelId == null) {
            return false;
        }
        try {
            TransactionTemplate isolated = new TransactionTemplate(
                    this.transactionTemplateProvider.getObject().getTransactionManager());
            isolated.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            Boolean reopened = isolated.execute(status ->
                    this.levelProgressionService.reopenExhaustedCycleIfStuck(studentId, levelId));
            return Boolean.TRUE.equals(reopened);
        } catch (Exception ex) {
            log.warn("Could not self-heal exhausted cycle for student {} level {}: {}",
                    studentId, levelId, ex.toString());
            return false;
        }
    }

    /**
     * Instructor/admin removal of one student's booking.
     *
     * <p>Hard-deletes the transient booking row so it stops occupying the slot, but ONLY
     * while it is still active AND every attempt bound to this booking is a pristine
     * placeholder (never started, no work, no result). A seat that was booked and then
     * never sat is a creation artifact: the rows are deleted together with the booking
     * and the per-cycle seat is refunded, so nothing from the removed booking lingers
     * as permanent damage (the old count-based refusal made Remove unreachable in
     * practice, because booking always creates an attempt row). Once an attempt carries
     * any real history the booking is part of the audit trail of a real exam, so the
     * caller must cancel instead — that keeps attempt/result/submission history intact.
     * </p>
     */
    @Transactional
    public Map<String, Object> removeBookingByStaff(Long assessmentId, Long bookingId, String staffEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, staffEmail);
        StudentBooking booking = this.requireBookingForAssessment(assessmentId, bookingId);

        if (!ACTIVE_BOOKING_STATUSES.contains(booking.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only an active booking can be removed (current status: " + booking.getStatus() + ")");
        }

        Integer studentId = booking.getStudent().getUserId();
        if (this.attemptRepository
                .existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
                        assessmentId, studentId, IN_FLIGHT_ATTEMPT_STATUSES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This student is currently sitting the exam; the booking cannot be removed");
        }

        List<AssessmentAttempt> linkedAttempts = this.seatAttempts(booking);
        List<AssessmentAttempt> pristine = linkedAttempts.stream()
                .filter(this::isPristinePlaceholder).toList();
        boolean hasHistory = pristine.size() != linkedAttempts.size();
        if (hasHistory) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This booking has assessment history (" + linkedAttempts.size() + " attempt"
                            + (linkedAttempts.size() == 1 ? "" : "s") + "); cancel it instead of removing it");
        }

        Map<String, Object> beforeState = new LinkedHashMap<>();
        beforeState.put("bookingId", booking.getBookingId());
        beforeState.put("assessmentId", assessmentId);
        beforeState.put("studentId", studentId);
        beforeState.put("slotId", booking.getSlot() != null ? booking.getSlot().getSlotId() : null);
        beforeState.put("status", booking.getStatus() != null ? booking.getStatus().name() : null);
        beforeState.put("attemptIds", pristine.stream()
                .map(AssessmentAttempt::getAttemptId).filter(Objects::nonNull).toList());

        BookingSlot slot = booking.getSlot();
        Long levelId = booking.getLevel() != null ? booking.getLevel().getLevelId() : null;

        // Return the per-cycle seat the removed booking had consumed — computed BEFORE
        // the attempt rows are deleted (refundSeatForBooking reads the booking's live
        // attempts, which would find nothing after the delete below). The hasHistory
        // gate above already guaranteed every linked attempt is a placeholder, so this
        // refunds exactly once.
        boolean cycleRefunded = this.refundSeatForBooking(booking);

        // Clean up transient attendance record for this booking if one was created
        if (this.attendanceRepository != null) {
            this.attendanceRepository.deleteByBooking_BookingId(bookingId);
        }

        // Delete the placeholder attempt rows BEFORE the booking: they are children of
        // this seat and, being pristine, carry no submissions/results/children of their
        // own (isPristinePlaceholder checked exactly that), so no history can go with them.
        for (AssessmentAttempt attempt : pristine) {
            this.attemptRepository.delete(attempt);
        }
        if (!pristine.isEmpty()) {
            this.attemptRepository.flush();
        }
        this.studentBookingRepository.delete(booking);
        this.studentBookingRepository.flush();

        this.reconcileLevelAfterCommit("removal", studentId, levelId);
        this.recomputeSlotSeat(slot);

        this.afterCommit(() -> {
            try {
                String title = booking.getAssessment() != null ? booking.getAssessment().getTitle() : "Assessment";
                String link = booking.getLevel() != null && booking.getAssessment() != null && booking.getAssessment().getCourse() != null
                        ? "/student/my-courses/" + booking.getAssessment().getCourse().getCourseId() + "/learn"
                        : "/student/my-courses";
                this.notificationService.notifyUser(
                        studentId,
                        "BOOKING_REMOVED",
                        "Booking Removed",
                        "Your booking for " + title + " has been removed by staff. You are now free to book another slot.",
                        link);
            } catch (Exception ex) {
                log.warn("Booking removed notification could not be emitted for student {} booking {}: {}",
                        studentId, bookingId, ex.toString());
            }
        });

        List<Long> deletedAttemptIds = pristine.stream()
                .map(AssessmentAttempt::getAttemptId).filter(Objects::nonNull).toList();
        Map<String, Object> afterState = new LinkedHashMap<>();
        afterState.put("bookingId", bookingId);
        afterState.put("assessmentId", assessmentId);
        afterState.put("studentId", studentId);
        afterState.put("slotId", slot != null ? slot.getSlotId() : null);
        afterState.put("status", "REMOVED");
        afterState.put("deletedAttemptIds", deletedAttemptIds);
        afterState.put("cycleRefunded", cycleRefunded);
        this.auditLogService.logEvent(
                staffEmail, this.actorRoleFor(staffEmail),
                "STUDENT_BOOKING", String.valueOf(bookingId), "BOOKING_REMOVED",
                beforeState, afterState, null, null,
                "Instructor/admin hard-removed an active booking with only never-started placeholder attempts");

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("bookingId", bookingId);
        response.put("action", "REMOVED");
        response.put("studentId", studentId);
        response.put("deletedAttemptIds", deletedAttemptIds);
        response.put("cycleRefunded", cycleRefunded);
        response.put("message", "Booking removed"
                + (cycleRefunded ? "; the attempt seat was returned to the student" : ""));
        return response;
    }

    /**
     * Picks the venue allocation this student sits in for {@code slot}, or {@code null}
     * when every lane of every eligible allocation is full.
     *
     * <p>Shared by the student's own booking and by the instructor's staff-side create and
     * reschedule, so a seat handed out by either path obeys exactly the same per-lane
     * capacity rules — there is no staff back door around a full venue.</p>
     *
     * <p>Deadlock-safe serialization per allocation lane: the caller already holds the slot
     * row lock (Step 5, or the reschedule's own lock), but slots sharing an allocation (e.g.
     * all 60-min lanes on Venue 1 / allocation 2) run their FOR UPDATE lane-counts
     * concurrently over the SAME student_bookings index range → cross-lane gap/next-key-lock
     * deadlocks (CannotAcquireLockException → 500). Acquiring a pessimistic lock on the
     * venue_allocation ROW before the lane count serializes all lanes of an allocation on
     * that single row, so the count+insert region is atomic per allocation and no two lanes
     * scan/insert that index range concurrently. Lock order within a transaction stays:
     * slot row → allocation row.</p>
     */
    private VenueAllocation chooseAllocationForSlot(BookingSlot slot, Integer studentId) {
        List<BookingSlotAllocation> slotAllocations = slotAllocationRepository
                .findBySlot_SlotIdOrderByPriorityAsc(slot.getSlotId());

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
                    return lockedAllocation;
                }
            }
        }
        return null;
    }

    // ─── Staff-side booking management ─────────────────────────────────────────

    /**
     * Instructor/admin: places a booking on a student's behalf (owner-gated).
     *
     * <p>Deliberately calls the very same {@link #bookSlot} the student's own booking button
     * uses, rather than building a second creation path: enrollment, level prerequisites,
     * the per-cycle attempt gate, the assessment attempt limit, the duplicate-active-booking
     * rule, slot eligibility, the time window, slot capacity, cross-assessment overlap and
     * venue-lane capacity are all re-validated here exactly once, with the same messages.
     * Staff convenience removes a click, never a rule.</p>
     *
     * <p>The booking, its {@code assessment_attempts} row and its level progression side
     * effects are therefore identical to a self-service booking — an attempt booked by the
     * instructor is indistinguishable downstream.</p>
     */
    @Transactional
    public Map<String, Object> createBookingForStudentByStaff(Long assessmentId, Integer studentId,
                                                              Long slotId, String staffEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, staffEmail);
        if (studentId == null || slotId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "studentId and slotId are required");
        }
        User student = this.userRepository.findById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        if (student.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Bookings can only be created for a student account");
        }

        StudentBookingResponse created = bookSlot(studentId, slotId, assessmentId);

        List<Long> attemptIds = this.attemptRepository
                .findByBooking_BookingId(created.getBookingId()).stream()
                .map(AssessmentAttempt::getAttemptId).filter(Objects::nonNull).toList();
        Map<String, Object> afterState = new LinkedHashMap<>();
        afterState.put("bookingId", created.getBookingId());
        afterState.put("assessmentId", assessmentId);
        afterState.put("studentId", studentId);
        afterState.put("slotId", created.getSlotId());
        afterState.put("status", created.getStatus());
        afterState.put("attemptIds", attemptIds);
        this.auditLogService.logEvent(
                staffEmail, this.actorRoleFor(staffEmail),
                "STUDENT_BOOKING", String.valueOf(created.getBookingId()), "BOOKING_CREATED",
                null, afterState, null, null,
                "Instructor/admin created a booking on a student's behalf (same gates as self-service booking)");

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("action", "CREATED");
        response.put("bookingId", created.getBookingId());
        response.put("slotId", created.getSlotId());
        response.put("status", created.getStatus());
        response.put("venueName", created.getVenueName());
        response.put("studentId", studentId);
        response.put("slotStartDateTime", created.getSlotStartDateTime());
        response.put("slotEndDateTime", created.getSlotEndDateTime());
        response.put("attemptIds", attemptIds);
        response.put("message", "Booking created for the student");
        return response;
    }

    /**
     * Instructor/admin: moves an existing booking onto another slot (owner-gated).
     *
     * <p>Reschedule, not cancel-and-recreate: the row keeps its identity and — critically —
     * its {@code assessment_attempts} row, so an attempt is never duplicated and the audit
     * trail still shows one seat changing time rather than a booking vanishing and a second
     * appearing. Both slots' seat counters are recomputed from the remaining active
     * bookings, so the released seat is genuinely freed.</p>
     *
     * <p>The target slot is held under the same pessimistic lock the student booking path
     * uses and passes the same gates: ACTIVE status, open/close window, non-past end,
     * duration ≥ assessment duration, remaining capacity, hierarchical slot eligibility for
     * this assessment, per-student overlap (excluding the booking being moved — the one
     * seat allowed to overlap its own target), and a venue lane with room.</p>
     *
     * <p>Moving an EXPIRED booking is allowed and re-arms it as BOOKED: the sweep that
     * expired it already released the seat and rolled the student's level status back, so
     * the same reconcile (after commit) pushes it forward again. No new attempt is created
     * — the student's attempt was counted when the original booking was placed.</p>
     */
    @Transactional
    public Map<String, Object> rescheduleBookingByStaff(Long assessmentId, Long bookingId,
                                                        Long newSlotId, String staffEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, staffEmail);
        if (newSlotId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "slotId is required");
        }
        StudentBooking booking = requireBookingForAssessment(assessmentId, bookingId);

        StudentBooking.BookingStatus status = booking.getStatus();
        if (status == StudentBooking.BookingStatus.CANCELLED
                || status == StudentBooking.BookingStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This booking is already " + status.name().toLowerCase()
                            + " and cannot be moved; book a new slot instead");
        }
        if (status == StudentBooking.BookingStatus.IN_PROGRESS
                || status == StudentBooking.BookingStatus.CHECKED_IN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The student is currently sitting this exam; the booking cannot be moved");
        }

        Integer studentId = booking.getStudent() != null ? booking.getStudent().getUserId() : null;
        if (studentId == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This booking has no student attached and cannot be moved");
        }
        // Same in-flight gate the cancel path uses: a booking whose attempt is under way
        // must not be moved out from under the student mid-exam (the booking-status checks
        // above cover most cases, but an attempt can be in flight while the booking row
        // still reads BOOKED — e.g. the CHECKED_IN flip was rolled back by a reconnect path).
        if (this.attemptRepository
                .existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
                        assessmentId, studentId, IN_FLIGHT_ATTEMPT_STATUSES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This student is currently sitting the exam; the booking cannot be moved");
        }

        List<AssessmentAttempt> linkedAttempts = this.seatAttempts(booking);

        // Snapshot BEFORE any write for the audit trail: seat, booking status and the
        // per-attempt windows the shift below is about to rewrite.
        Map<String, Object> beforeState = new LinkedHashMap<>();
        beforeState.put("bookingId", booking.getBookingId());
        beforeState.put("assessmentId", assessmentId);
        beforeState.put("studentId", studentId);
        beforeState.put("slotId", booking.getSlot() != null ? booking.getSlot().getSlotId() : null);
        beforeState.put("status", booking.getStatus() != null ? booking.getStatus().name() : null);
        beforeState.put("slotStartDateTime", booking.getSlot() != null ? booking.getSlot().getStartDateTime() : null);
        beforeState.put("slotEndDateTime", booking.getSlot() != null ? booking.getSlot().getEndDateTime() : null);
        List<Map<String, Object>> attemptWindowsBefore = new ArrayList<>();
        for (AssessmentAttempt attempt : linkedAttempts) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("attemptId", attempt.getAttemptId());
            row.put("status", attempt.getStatus() != null ? attempt.getStatus().name() : null);
            row.put("slotStartAt", attempt.getSlotStartAt());
            row.put("deadlineAt", attempt.getDeadlineAt());
            row.put("effectiveDeadlineAt", attempt.getEffectiveDeadlineAt());
            attemptWindowsBefore.add(row);
        }
        beforeState.put("attemptWindows", attemptWindowsBefore);

        BookingSlot currentSlot = booking.getSlot();
        if (currentSlot != null && newSlotId.equals(currentSlot.getSlotId())) {
            Map<String, Object> unchanged = new LinkedHashMap<>();
            unchanged.put("action", "RESCHEDULED");
            unchanged.put("changed", false);
            unchanged.put("bookingId", booking.getBookingId());
            unchanged.put("slotId", newSlotId);
            unchanged.put("oldSlotId", newSlotId);
            unchanged.put("status", status.name());
            unchanged.put("studentId", studentId);
            unchanged.put("venueName", booking.getAllocatedVenueName());
            unchanged.put("message", "Booking is already on that slot");
            return unchanged;
        }

        Assessment assessment = booking.getAssessment();
        if (assessment == null || assessment.getCourse() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Assessment must be associated with a course");
        }

        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        BookingSlot target;
        try {
            // Single lock-aware load of the target — same rationale as Step 5: the capacity
            // counter read below must be the committed value, not a stale snapshot.
            target = this.slotRepository.findByIdForUpdate(newSlotId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Booking slot not found"));
        } catch (PessimisticLockingFailureException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This slot is temporarily busy. Please try again.");
        }

        int assessmentDuration = assessment.getDurationMinutes() != null ? assessment.getDurationMinutes() : 60;
        validateSlotForBooking(target, assessmentDuration, now);

        List<BookingSlotEligibility> authorizingEligibilities = this.slotEligibilityRepository
                .findAuthorizingEligibilities(
                        newSlotId,
                        assessmentId,
                        assessment.getCourse().getCourseId(),
                        assessment.getLevel() != null ? assessment.getLevel().getLevelId() : null);
        if (authorizingEligibilities.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This slot is not eligible for the selected assessment");
        }

        if (this.studentBookingRepository.existsOverlappingBookingExcluding(
                studentId, target.getStartDateTime(), target.getEndDateTime(), booking.getBookingId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The student has an existing booking that overlaps with this time slot");
        }

        VenueAllocation chosenAllocation = chooseAllocationForSlot(target, studentId);
        if (chosenAllocation == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No venue with available capacity for this time slot");
        }

        booking.setSlot(target);
        booking.setStatus(StudentBooking.BookingStatus.BOOKED);
        booking.setAllocatedVenueName(chosenAllocation.getVenue() != null
                ? chosenAllocation.getVenue().getName() : null);
        booking.setAllocatedAllocationId(chosenAllocation.getAllocationId());
        booking.setUpdatedAt(now);
        this.studentBookingRepository.save(booking);

        // Move the pre-start attempt's window with the booking (V066 snapshots): the
        // attempt row carries its own slotStartAt/deadlineAt/effectiveDeadlineAt, and
        // start/submit read THOSE — not the booking row. Without this a move to a later
        // slot left the deadline at the old slot's end, so the student was refused with
        // "Submission is closed" the moment they started. Only CREATED/ELIGIBLE (never
        // started) attempts are rewritten; anything that already sat keeps its historic
        // window. Any granted extension is preserved as a delta (effective - deadline),
        // so a +10 min grant stays exactly +10 min on the new window; the immutable
        // time_extensions audit rows keep their original reference time by design.
        boolean attemptWindowUpdated = false;
        List<AssessmentAttempt> shiftedAttempts = new ArrayList<>();
        for (AssessmentAttempt attempt : linkedAttempts) {
            if (attempt.getStatus() != AssessmentAttempt.AttemptStatus.CREATED
                    && attempt.getStatus() != AssessmentAttempt.AttemptStatus.ELIGIBLE) {
                continue;
            }
            LocalDateTime oldDeadline = attempt.getDeadlineAt();
            LocalDateTime oldEffective = attempt.getEffectiveDeadlineAt();
            LocalDateTime newDeadline = target.getEndDateTime();
            attempt.setSlotStartAt(target.getStartDateTime());
            attempt.setDeadlineAt(newDeadline);
            if (oldDeadline != null && oldEffective != null) {
                java.time.Duration extension = java.time.Duration.between(oldDeadline, oldEffective);
                if (extension.isNegative()) {
                    extension = java.time.Duration.ZERO;
                }
                attempt.setEffectiveDeadlineAt(newDeadline.plus(extension));
            } else {
                attempt.setEffectiveDeadlineAt(newDeadline);
            }
            shiftedAttempts.add(attempt);
            attemptWindowUpdated = true;
        }
        if (!shiftedAttempts.isEmpty()) {
            this.attemptRepository.saveAll(shiftedAttempts);
        }

        // Recompute BOTH windows from the remaining active bookings: the source seat must be
        // genuinely released and the target seat genuinely taken, with no drift if either
        // counter had already drifted.
        recomputeSlotSeat(currentSlot);
        recomputeSlotSeat(target);

        // Re-apply the student's level status after the move — direction depends on where the
        // booking came from (an EXPIRED booking was rolled back to ELIGIBLE by the sweep, a
        // BOOKED one stays BOOKED). Best-effort and post-commit, exactly like cancellation, so
        // a progression hiccup cannot roll back a completed reschedule.
        this.reconcileLevelAfterCommit("reschedule", studentId,
                booking.getLevel() != null ? booking.getLevel().getLevelId() : null);

        List<Long> shiftedAttemptIds = shiftedAttempts.stream()
                .map(AssessmentAttempt::getAttemptId).filter(Objects::nonNull).toList();
        Map<String, Object> afterState = new LinkedHashMap<>();
        afterState.put("bookingId", booking.getBookingId());
        afterState.put("assessmentId", assessmentId);
        afterState.put("studentId", studentId);
        afterState.put("slotId", target.getSlotId());
        afterState.put("oldSlotId", currentSlot != null ? currentSlot.getSlotId() : null);
        afterState.put("status", booking.getStatus().name());
        afterState.put("slotStartDateTime", target.getStartDateTime());
        afterState.put("slotEndDateTime", target.getEndDateTime());
        afterState.put("attemptWindowUpdated", attemptWindowUpdated);
        afterState.put("shiftedAttemptIds", shiftedAttemptIds);
        this.auditLogService.logEvent(
                staffEmail, this.actorRoleFor(staffEmail),
                "STUDENT_BOOKING", String.valueOf(bookingId), "BOOKING_RESCHEDULED",
                beforeState, afterState, null, null,
                "Instructor/admin moved a booking to another slot (rescheduled, not cancelled and re-created)");

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("action", "RESCHEDULED");
        response.put("changed", true);
        response.put("bookingId", booking.getBookingId());
        response.put("slotId", target.getSlotId());
        response.put("oldSlotId", currentSlot != null ? currentSlot.getSlotId() : null);
        response.put("status", booking.getStatus().name());
        response.put("studentId", studentId);
        response.put("venueName", booking.getAllocatedVenueName());
        response.put("slotStartDateTime", target.getStartDateTime());
        response.put("slotEndDateTime", target.getEndDateTime());
        response.put("attemptWindowUpdated", attemptWindowUpdated);
        response.put("shiftedAttemptIds", shiftedAttemptIds);
        response.put("message", attemptWindowUpdated
                ? "Booking moved to the new slot; the attempt window was updated to match"
                : "Booking moved to the new slot");
        return response;
    }

    /**
     * Instructor/admin: the slots this student could be booked into for this assessment
     * (owner-gated).
     *
     * <p>The same availability query the student's own picker runs — enrollment, level
     * eligibility, hierarchical slot eligibility, remaining capacity and overlap are all
     * evaluated for that student — so an instructor is never offered a slot the student
     * themselves could not take. Venue selection stays internal, as it does for the
     * student: staff pick a time window, not a seat.</p>
     */
    @Transactional(readOnly = true)
    public List<BookingSlotResponse> findAvailableSlotsForStaff(Long assessmentId, Integer studentId,
                                                                String staffEmail) {
        this.authorizationPolicyService.assertAssessmentOwner(assessmentId, staffEmail);
        if (studentId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "studentId is required");
        }
        if (!this.userRepository.existsById(studentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
        }
        return findAvailableSlots(studentId, assessmentId);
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

        // retentionHours() is the configured value with the default applied only when the
        // settings row is missing. 0/negative reach here untouched and switch the sweep off
        // entirely — deleting rows is opt-out, showing a notice is not.
        Integer cleanupHours = bookingNoticeService.retentionHours();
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
            Long levelId = assessment.getLevel().getLevelId();
            if (levelProgressionService.isAssessmentCooldownActive(studentId, levelId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Booking cooldown active. You must wait 12 hours after your assessment slot starts before booking again.");
            }
            if (!levelProgressionService.isAssessmentEligible(studentId, levelId)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "You are not eligible to book this assessment. Complete the required prerequisites first.");
            }
        } else {
            // Assessment without level: check 12-hour cooldown from slot start time
            Optional<AssessmentResult> latestResultOpt = resultRepository
                    .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessment.getAssessmentId(), studentId);
            if (latestResultOpt.isPresent()) {
                AssessmentResult res = latestResultOpt.get();
                double passThreshold = assessment.getPassMarks() != null ? assessment.getPassMarks() : 50.0;
                boolean isFailed = res.getFinalStatus() == AssessmentResult.FinalStatus.NOT_CLEARED
                        || res.getFinalStatus() == AssessmentResult.FinalStatus.BLOCKED
                        || (res.getPercentage() != null && res.getPercentage() < passThreshold);
                if (isFailed) {
                    LocalDateTime ref = levelProgressionService.resolveSlotStartReference(res);
                    if (ref != null && AssessmentSlotTimeUtil.nowDateTime()
                            .isBefore(ref.plusHours(LevelProgressionService.REBOOKING_COOLDOWN_HOURS))) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT,
                                "Booking cooldown active. You must wait 12 hours after your assessment slot starts before booking again.");
                    }
                }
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

        // Associate this attempt with the student's current cycle without incrementing
        // counters at booking time. The attempt count is incremented only when the student
        // actually starts the assessment.
        int attemptCycle = 1;
        if (assessment.getLevel() != null && assessment.getLevel().getLevelId() != null) {
            attemptCycle = this.levelProgressionService.getCurrentAttemptCycle(
                    student.getUserId(), assessment.getLevel().getLevelId());
        }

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
                // Provenance: this attempt exists because of THIS booking (V045 booking_id).
                // Without it the column stays NULL for every row and the retention sweep's
                // detach step has nothing to detach, forcing readers into the booked_at
                // proximity guess in AssessmentService.findBookingForAttempt.
                .booking(booking)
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
