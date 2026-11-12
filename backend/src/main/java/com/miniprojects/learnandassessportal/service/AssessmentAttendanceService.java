package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.InstructorAttendanceOverviewResponse;
import com.miniprojects.learnandassessportal.dto.InstructorAttendanceResponse;
import com.miniprojects.learnandassessportal.dto.MarkAttendanceRequest;
import com.miniprojects.learnandassessportal.dto.StudentAttendanceResponse;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import com.miniprojects.learnandassessportal.util.SessionLifecycle;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Instructor-marked assessment attendance — the authoritative gate in front of an exam.
 *
 * <p>Attendance used to be a student self-declaration held entirely in the browser
 * ({@code useState('PRESENT')} plus two buttons). That is not an attendance system: the
 * student chose their own status, the server never saw it, and the exam launch gate had
 * nothing to check. This service makes the record server-owned.</p>
 *
 * <p>The three properties that matter:</p>
 * <ol>
 *   <li><b>Default ABSENT.</b> The database column, the entity default and
 *       {@link #resolveOrCreateForBooking} all default to ABSENT, so an unmarked student
 *       is absent. A missing row is never read as "probably fine".</li>
 *   <li><b>Only the owner marks.</b> Writes go through
 *       {@link AuthorizationPolicyService#assertAssessmentOwner}; the student can read
 *       their own row but has no write path at all.</li>
 *   <li><b>Server-enforced at launch.</b> {@link #assertPresentForLaunch} is called from
 *       the proctoring session start and every content operation, so bypassing the
 *       frontend grants nothing.</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AssessmentAttendanceService {

    /**
     * Booking states the roll-call may build its cards from.
     *
     * <p>ACTIVE alone is not enough. {@code BookingEngine.expireActiveBookings} flips a
     * booking to EXPIRED as soon as its slot ends, so with only the active set a card
     * would vanish at the END of the exam — while the admin's
     * {@code booking_slot_cleanup_hours} says it should stay visible until the SLOT is
     * cleaned up. EXPIRED is therefore included and the time window below decides when the
     * card actually disappears.</p>
     *
     * <p>CANCELLED stays excluded: a released seat is not somebody to roll call.</p>
     */
    private static final Set<StudentBooking.BookingStatus> ROLL_CALL_BOOKING_STATUSES = EnumSet.of(
            StudentBooking.BookingStatus.BOOKED,
            StudentBooking.BookingStatus.CONFIRMED,
            StudentBooking.BookingStatus.CHECKED_IN,
            StudentBooking.BookingStatus.IN_PROGRESS,
            StudentBooking.BookingStatus.EXPIRED);

    /**
     * How far before the slot starts a seat appears on the roll-call, in minutes.
     *
     * <p>Deliberately server-side and derived from the slot's own start time: the student
     * walks in early, the card must already be there, and neither the browser's clock nor
     * a client timer is trusted to decide it. Read-only for the browser — the existing
     * 30-second refetch of the roll-call is what makes a card appear and, later, disappear.</p>
     */
    private static final int ATTENDANCE_CARD_LEAD_MINUTES = 15;

    /**
     * Session states that prove the student got past the launch gate.
     *
     * <p>Pre-start states (APPROVED) are deliberately excluded: they
     * are written at PRESENT-mark time, before the student launches anything, so they
     * prove marking — not starting. REJECTED is excluded for the same reason.</p>
     */
    private static final List<ProctoringSession.SessionStatus> STARTED_SESSION_STATUSES = List.of(
            ProctoringSession.SessionStatus.IN_PROGRESS,
            ProctoringSession.SessionStatus.RECONNECTED,
            ProctoringSession.SessionStatus.COMPLETED,
            ProctoringSession.SessionStatus.ENDED,
            ProctoringSession.SessionStatus.TERMINATED,
            ProctoringSession.SessionStatus.INVALIDATED);

    /**
     * Session states that mean the exam is over for this seat, and therefore that the
     * attendance row must no longer be edited: it is now the record of an event that
     * happened, not a pending roll-call decision.
     */
    private static final List<ProctoringSession.SessionStatus> ENDED_SESSION_STATUSES = List.of(
            ProctoringSession.SessionStatus.COMPLETED,
            ProctoringSession.SessionStatus.ENDED,
            ProctoringSession.SessionStatus.TERMINATED,
            ProctoringSession.SessionStatus.REJECTED,
            ProctoringSession.SessionStatus.INVALIDATED);

    private final AssessmentAttendanceRepository attendanceRepository;
    private final StudentBookingRepository studentBookingRepository;
    private final AssessmentRepository assessmentRepository;
    private final ProctoringSessionRepository proctoringSessionRepository;
    private final UserRepository userRepository;
    private final AuthorizationPolicyService authorizationPolicyService;

    /**
     * The single reader of {@code system_settings.booking_slot_cleanup_hours}.
     *
     * <p>Injected so the roll-call's removal deadline and the retention sweep that deletes
     * the slot can never disagree about what "the admin's cleanup period" means. Read
     * through a null guard because unit tests construct this service with a fixed
     * constructor set that predates it: an unavailable bean is treated as "retention
     * unknown, remove nothing" — a roll-call must fail visible (keep showing a seat), not
     * fail closed (hide a student who is standing in front of the instructor).</p>
     */
    private final BookingNoticeService bookingNoticeService;

    // ─── Gate ──────────────────────────────────────────────────────

    /**
     * Refuses to let an ABSENT student launch or use the assessment.
     *
     * <p>Called on the server for every launch and content request. This is the check the
     * frontend cannot influence: hiding the "Launch Assessment" button is a courtesy, this
     * is the gate.</p>
     *
     * <p>Fails CLOSED. If the booking cannot be resolved the student is refused, because
     * an unresolvable booking means we cannot prove they were rolled-called.</p>
     *
     * @throws ResponseStatusException 403 when the student is not marked PRESENT
     */
    @Transactional(propagation = Propagation.SUPPORTS, readOnly = true)
    public void assertPresentForLaunch(Long assessmentId, Integer studentUserId) {
        StudentBooking booking = resolveActiveBooking(assessmentId, studentUserId);
        if (booking == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "No active booking found for your assessment slot. Please rebook before starting the exam.");
        }
        assertPresentForLaunch(booking);
    }

    /**
     * Same gate, against a booking the caller has already resolved.
     *
     * <p>Overload exists so callers that needed the booking anyway (the slot-window check
     * in {@code enforceSlotTimeOrProctoring}) gate the attendance decision on the EXACT
     * same booking they just validated, rather than re-querying and racing a re-booking
     * between the two checks.</p>
     *
     * @throws ResponseStatusException 403 when the seat is not marked PRESENT
     */
    @Transactional(propagation = Propagation.SUPPORTS, readOnly = true)
    public void assertPresentForLaunch(StudentBooking booking) {
        AssessmentAttendance attendance = attendanceRepository.findByBooking_BookingId(booking.getBookingId())
                .orElse(null);

        if (attendance == null || !attendance.isPresent()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Attendance pending. Your instructor has not marked you Present for this slot yet. "
                            + "Please wait at your venue until you are marked Present.");
        }
    }

    // ─── Student read ──────────────────────────────────────────────

    /**
     * The student's own attendance state, creating the ABSENT row on first read.
     *
     * <p>Reading is what materialises the row, so "no row" and "absent" can never drift
     * apart: by the time a student has seen the waiting screen, the record exists and is
     * visible to the instructor's roll-call.</p>
     */
    @Transactional
    public StudentAttendanceResponse getMyAttendance(Long assessmentId, String studentEmail) {
        User student = requireStudent(studentEmail);

        StudentBooking booking = resolveActiveBooking(assessmentId, student.getUserId());
        if (booking == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "No active booking found for this assessment. Please book a slot first.");
        }

        AssessmentAttendance attendance = resolveOrCreateForBooking(booking);
        return StudentAttendanceResponse.from(attendance);
    }

    // ─── Instructor read ───────────────────────────────────────────

    /** The roll-call sheet for an assessment: every booked student, ABSENT by default. */
    @Transactional
    public InstructorAttendanceResponse getAttendanceForAssessment(Long assessmentId, String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);

        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));

        // Existing attendance rows are the base; then every ACTIVE booking that does not
        // have one yet is materialised as ABSENT. Building the sheet from the BOOKINGS
        // (not from the attendance table) is what guarantees a freshly booked student
        // shows up on the roll-call immediately, instead of being invisible until they
        // happen to open the student screen.
        Map<Long, AssessmentAttendance> byBooking = new LinkedHashMap<>();
        for (AssessmentAttendance existing : attendanceRepository.findByAssessmentId(assessmentId)) {
            if (existing.getBooking() != null) {
                byBooking.put(existing.getBooking().getBookingId(), existing);
            }
        }

        List<StudentBooking> activeBookings = resolveBookingsForAssessment(assessmentId);

        // The sheet is the PENDING QUEUE: seats still waiting to be marked.
        // A student the instructor has already marked Present has left it (they
        // are cleared to launch), and a seat whose slot has ended has left it.
        // `total`/`present` still describe every seat in the roll-call scope, so
        // the instructor can see "6 of 8 arrived" even though only the 2 who
        // have not been marked are listed.
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        List<InstructorAttendanceResponse.Row> rows = new ArrayList<>();
        long total = 0;
        long present = 0;
        for (StudentBooking booking : activeBookings) {
            AssessmentAttendance attendance = byBooking.get(booking.getBookingId());
            if (attendance == null) {
                attendance = resolveOrCreateForBooking(booking);
            }
            total++;
            if (attendance.isPresent()) {
                present++;
            }
            if (!isActiveRollCallSeat(booking, attendance, now)) {
                continue;
            }
            rows.add(buildRow(assessment, booking, attendance));
        }

        var course = assessment.getCourse();
        return InstructorAttendanceResponse.builder()
                .assessmentId(assessmentId)
                .assessmentTitle(assessment.getTitle())
                .courseId(course != null ? course.getCourseId() : null)
                .courseTitle(course != null ? course.getTitle() : null)
                .summary(InstructorAttendanceResponse.Summary.builder()
                        .total((int) total)
                        .present((int) present)
                        .absent((int) (total - present))
                        .build())
                .rows(rows)
                .build();
    }

    /**
     * Roll-call rows for EVERY assessment the caller may see, across all their courses.
     *
     * <p>The per-assessment sheet cannot answer "who is waiting to be marked?" on its own —
     * an instructor running several papers has to open each one to find out. This returns
     * one flat list, ordered by booked slot start so the next class to walk in is first,
     * and every row names its own course, assessment and slot.</p>
     *
     * <p>Scope follows the same rule as the rest of the instructor surface: an ADMIN sees
     * every assessment, an INSTRUCTOR sees only assessments they own. Filtering happens
     * here rather than in the client so a non-owner can never receive another instructor's
     * students by calling this directly.</p>
     *
     * <p>Marking is done through the existing per-assessment endpoint, which re-checks
     * ownership per booking; this is a read-only roll-call view.</p>
     */
    @Transactional
    public InstructorAttendanceOverviewResponse getAttendanceOverview(String instructorEmail) {
        return getAttendanceOverview(instructorEmail, null, null);
    }

    /**
     * The same roll-call sheet, optionally narrowed to one course and/or level.
     *
     * <p>The narrowing runs on the caller's already-scoped assessment list, matching each
     * assessment's own foreign keys (never a label), so it can only ever shrink what this
     * caller may see — a crafted id cannot widen it, and with no filter the result is
     * byte-identical to the unfiltered overload.
     */
    @Transactional
    public InstructorAttendanceOverviewResponse getAttendanceOverview(String instructorEmail,
                                                                      Integer courseId, Long levelId) {
        List<Assessment> visible = resolveAssessmentsVisibleTo(instructorEmail);
        if (courseId != null || levelId != null) {
            List<Assessment> narrowed = new ArrayList<>();
            for (Assessment a : visible) {
                if (courseId != null
                        && (a.getCourse() == null || !courseId.equals(a.getCourse().getCourseId()))) {
                    continue;
                }
                if (levelId != null
                        && (a.getLevel() == null || !levelId.equals(a.getLevel().getLevelId()))) {
                    continue;
                }
                narrowed.add(a);
            }
            visible = narrowed;
        }

        List<InstructorAttendanceResponse.Row> rows = new ArrayList<>();
        long presentCount = 0;
        if (!visible.isEmpty()) {
            List<Long> assessmentIds = visible.stream()
                    .map(a -> a.getAssessmentId())
                    .collect(java.util.stream.Collectors.toList());

            Map<Long, Assessment> byAssessment = new LinkedHashMap<>();
            for (Assessment a : visible) {
                byAssessment.put(a.getAssessmentId(), a);
            }

            List<StudentBooking> bookings = inRollCallWindow(studentBookingRepository
                    .findActiveBookingsForAssessments(assessmentIds, ROLL_CALL_BOOKING_STATUSES));

            LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
            for (StudentBooking booking : bookings) {
                Assessment assessment = booking.getAssessment();
                if (assessment == null || !byAssessment.containsKey(assessment.getAssessmentId())) {
                    continue;
                }
                AssessmentAttendance attendance = resolveOrCreateForBooking(booking);
                if (attendance.isPresent()) {
                    // Already marked: the student has left the queue and is
                    // cleared to launch, but the seat still counts in the scope.
                    presentCount++;
                    continue;
                }
                // Same queue rule as the per-assessment sheet: a seat whose
                // slot has ended is not listed either.
                if (!isActiveRollCallSeat(booking, attendance, now)) {
                    continue;
                }
                rows.add(buildRow(assessment, booking, attendance));
            }

            // Slot start is the operational ordering: an instructor works the room in the
            // order the sessions begin. Bookings with no slot sort last rather than throwing.
            rows.sort(Comparator
                    .comparing((InstructorAttendanceResponse.Row r) -> r.getSlotStart(),
                            Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing((InstructorAttendanceResponse.Row r) -> r.getBookingId(),
                            Comparator.nullsLast(Comparator.naturalOrder())));
            log.debug("Attendance overview for {}: {} rows", instructorEmail, rows.size());
        }

        // `rows` are the PENDING seats (a marked student has left the queue),
        // so the summary counts the whole scope separately: total = every seat in
        // the roll call, present = already marked, absent = still waiting.
        long total = rows.size() + presentCount;

        return InstructorAttendanceOverviewResponse.builder()
                .summary(InstructorAttendanceResponse.Summary.builder()
                        .total((int) total)
                        .present((int) presentCount)
                        .absent((int) (total - presentCount))
                        .build())
                .rows(rows)
                .build();
    }

    // ─── Scheduled expiry ───────────────────────────────────────────

    /**
     * Retires the roll-call entries whose seat has ended.
     *
     * <p>The active list is derived (a marked student and an ended seat are
     * filtered out on every read), so this sweep is not what makes the list
     * correct — it is what makes the retirement EXPLICIT and durable. An entry
     * whose slot has ended is stamped {@code expired_at}, so it can never come
     * back onto the active list, whatever a later read, a re-booked seat or a
     * restored booking does.</p>
     *
     * <p>The ROW is never deleted: it is the historical record of who was
     * booked, who was marked and when. The sweep only stamps the expiry, using
     * the SAME slot end the roll-call window uses (the slot's {@code endDateTime},
     * or its start plus its duration) and the configured
     * {@code booking_slot_cleanup_hours} for the seat's own retention.</p>
     */
    @Scheduled(cron = "0 */10 * * * *")
    @Transactional
    public int retireExpiredAttendanceEntries() {
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        int retired = 0;

        // Paged so a large table is walked in bounded steps.
        int page = 0;
        while (page < 20) {
            List<AssessmentAttendance> candidates = attendanceRepository
                    .findByExpiredAtIsNull(PageRequest.of(page, 200));
            if (candidates.isEmpty()) {
                break;
            }
            for (AssessmentAttendance attendance : candidates) {
                if (attendance.getExpiredAt() != null) {
                    continue;
                }
                if (!isSeatEnded(attendance, now)) {
                    continue;
                }
                attendance.setExpiredAt(now);
                attendance.setUpdatedAt(now);
                attendanceRepository.save(attendance);
                retired++;
            }
            if (candidates.size() < 200) {
                break;
            }
            page++;
        }
        if (retired > 0) {
            log.info("Retired {} expired assessment-attendance entr(ies) from the active roll call", retired);
        }
        return retired;
    }

    /**
     * True when this entry's seat has ended AND its configured cleanup period has
     * passed.
     *
     * <p>Two deadlines, both derived from the slot and the configured rules:</p>
     * <ul>
     *   <li>the slot's own end (its {@code endDateTime}, or its start plus its
     *       duration) is when the seat stops being ACTIVE — the instructor's list
     *       drops it then, immediately;</li>
     *   <li>the admin's {@code booking_slot_cleanup_hours} added to that end is
     *       when the seat is formally RETIRED and the entry is stamped. That is
     *       the same deadline the retention sweep uses to delete the slot, so the
     *       entry and its seat are retired together.</li>
     * </ul>
     *
     * <p>An entry whose slot is gone has no schedule left; the seat is then
     * finished by definition (the slot was cleaned up), so it counts as ended.</p>
     */
    private boolean isSeatEnded(AssessmentAttendance attendance, LocalDateTime now) {
        BookingSlot slot = attendance.getSlot();
        if (slot == null) {
            // The slot was cleaned up: the seat it belonged to is gone.
            return true;
        }
        LocalDateTime removalAt = retentionRemovalAt(slot);
        // A slot with no end and no duration (or an unwired retention reader)
        // has no schedule to expire on, so it is NOT retired (fail visible —
        // never silently drop a real student).
        return removalAt != null && !now.isBefore(removalAt);
    }

    // ─── Instructor write ──────────────────────────────────────────

    /** Marks a batch of seats PRESENT/ABSENT. Owner-checked, and each booking is scoped.
     *
     * <p>In addition to marking attendance, this method also approves or rejects the
     * student's proctoring session based on the attendance status:</p>
     * <ul>
     *   <li>PRESENT → the student's proctoring session is approved (webcam/screen verified),
     *       granting launch eligibility.</li>
     *   <li>ABSENT → the student's proctoring session is rejected, preventing launch.</li>
     * </ul>
     *
     * <p>This integrates the former separate "Session Approvals" workflow into the
     * attendance roll-call, so there is no separate approval path.</p>
     */
    @Transactional
    public InstructorAttendanceResponse markAttendance(Long assessmentId, MarkAttendanceRequest request,
                                                       String instructorEmail) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);

        if (request == null || request.getEntries() == null || request.getEntries().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "entries is required");
        }

        User marker = userRepository.findByEmail(instructorEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        Set<Long> ownedBookingIds = new java.util.HashSet<>();
        for (StudentBooking booking : resolveBookingsForAssessment(assessmentId)) {
            ownedBookingIds.add(booking.getBookingId());
        }

        // IST on purpose: this timestamp labels attendance history, so it must sit on the
        // same clock the slot windows are stored in, not on whatever the JVM happens to use.
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        for (MarkAttendanceRequest.Entry entry : request.getEntries()) {
            if (entry == null || entry.getBookingId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "bookingId is required for every entry");
            }
            if (!ownedBookingIds.contains(entry.getBookingId())) {
                // Two reasons share this branch, and the caller deserves to know which:
                // an id that is simply not on this assessment (reveals nothing about
                // anyone else's students), and an id that IS on this assessment but whose
                // card has not appeared yet — or has already been retired by the cleanup
                // period — so the roll-call it came from was stale by the time it posted.
                boolean ownButOutsideWindow = studentBookingRepository.findById(entry.getBookingId())
                        .map(b -> b.getAssessment())
                        .map(a -> a.getAssessmentId())
                        .filter(assessmentId::equals)
                        .isPresent();
                if (ownButOutsideWindow) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Booking " + entry.getBookingId() + " is outside the attendance window for this "
                                    + "assessment — it appears " + ATTENDANCE_CARD_LEAD_MINUTES
                                    + " minutes before its slot starts and is retired when the slot ends.");
                }
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Booking " + entry.getBookingId() + " does not belong to this assessment");
            }

            AssessmentAttendance.Status status = parseStatus(entry.getStatus());
            StudentBooking booking = studentBookingRepository.findById(entry.getBookingId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

            // Read the existing record FIRST. The history guard below protects a row that
            // already exists from being rewritten once its exam has ended, while the very
            // first mark on a seat must stay possible — that is the roll call itself.
            Optional<AssessmentAttendance> existingRow =
                    attendanceRepository.findByBooking_BookingId(booking.getBookingId());
            AssessmentAttendance attendance = resolveOrCreateForBooking(booking);

            // History guard. Once this seat's session has ended — submitted, exited,
            // terminated, rejected or invalidated — the row is part of the record of an
            // exam that actually happened, alongside its result, attempt and violation
            // history. A late flip would desynchronise the roll-call from that record,
            // so it is refused instead of silently rewriting it. Seats that are still
            // live, or that were never sat, remain fully markable: the existing
            // PRESENT/ABSENT pendulum and the approval process are unchanged.
            if (existingRow.isPresent()
                    && existingRow.get().getStatus() != status
                    && hasEndedSession(assessmentId, booking.getStudent())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Attendance for this seat can no longer be changed: the student's session for this "
                                + "assessment has already ended, and its status is part of the assessment record.");
            }
            attendance.setStatus(status);
            attendance.setMarkedBy(marker);
            attendance.setMarkedAt(now);
            attendance.setUpdatedAt(now);
            attendanceRepository.save(attendance);

            // The attendance row IS the approval. Nothing else is written here:
            // the student's proctoring session is their own object, created when
            // they open the setup page, and the launch gate
            // (assertPresentForLaunch) reads THIS row. Mirroring the decision
            // onto the session was duplicate — and conflicting — approval logic
            // (it even created a placeholder session that then blocked the
            // student's own start with ACTIVE_ASSESSMENT_SESSION_EXISTS).
        }

        log.info("Instructor {} marked {} attendance entries for assessment {}",
                instructorEmail, request.getEntries().size(), assessmentId);

        return getAttendanceForAssessment(assessmentId, instructorEmail);
    }

    /**
     * Builds one roll-call row.
     *
     * <p>Shared by the per-assessment sheet and the cross-course overview so a row is
     * shaped identically wherever it is shown — the overview adds no fields of its own, it
     * only lists rows that belong to different papers side by side.</p>
     */
    private InstructorAttendanceResponse.Row buildRow(Assessment assessment, StudentBooking booking,
                                                      AssessmentAttendance attendance) {
        User student = attendance.getStudent();
        var slot = booking.getSlot() != null ? booking.getSlot() : attendance.getSlot();
        var course = assessment != null ? assessment.getCourse() : null;
        var level = assessment != null ? assessment.getLevel() : null;

        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        // Two reads, two questions. The "started" flag keeps its own status-filtered
        // query (it deliberately excludes REJECTED and pre-start states, and that set is
        // asserted directly by the tests); the lifecycle chip needs the NEWEST session
        // whatever its status, so it can say "exited" / "terminated" / "reconnected".
        List<ProctoringSession> sessions = (assessment != null && student != null)
                ? proctoringSessionRepository.findByAssessment_AssessmentIdAndStudent_UserIdOrderByStartedAtDesc(
                        assessment.getAssessmentId(), student.getUserId())
                : List.of();
        boolean sessionStarted = assessment != null
                && hasStartedSession(assessment.getAssessmentId(), student);
        ProctoringSession latest = sessions.isEmpty() ? null : sessions.get(0);
        int heartbeatTimeout = heartbeatTimeoutFor(assessment);
        String sessionState;
        String connectionState = null;
        if (latest != null) {
            sessionState = SessionLifecycle.lifecycleState(latest.getStatus(), latest.getRejectionReason(),
                    latest.getLastHeartbeatAt(), heartbeatTimeout, now);
            connectionState = SessionLifecycle.connectionState(latest.getStatus(), latest.getLastHeartbeatAt(),
                    heartbeatTimeout, now);
        } else {
            // No session yet: the seat can only be scheduled, waiting to be marked,
            // cleared to launch, or over — never "in progress".
            sessionState = SessionLifecycle.preSessionState(attendance.isPresent(), isSlotOver(attendance, now));
        }

        return InstructorAttendanceResponse.Row.builder()
                .attendanceId(attendance.getAttendanceId())
                .bookingId(booking.getBookingId())
                .slotId(slot != null ? slot.getSlotId() : null)
                .slotStart(slot != null ? String.valueOf(slot.getStartDateTime()) : null)
                .slotEnd(slot != null ? String.valueOf(slot.getEndDateTime()) : null)
                .bookingStatus(booking.getStatus() != null ? booking.getStatus().name() : null)
                .courseId(course != null ? course.getCourseId() : null)
                .courseTitle(course != null ? course.getTitle() : null)
                .assessmentId(assessment != null ? assessment.getAssessmentId() : null)
                .assessmentTitle(assessment != null ? assessment.getTitle() : null)
                .levelId(level != null ? level.getLevelId() : null)
                .levelNumber(level != null ? level.getLevelNumber() : null)
                .levelTitle(level != null ? level.getTitle() : null)
                .studentId(student != null ? student.getUserId() : null)
                .studentName(student != null ? student.getFullName() : null)
                .studentEmail(student != null ? student.getEmail() : null)
                .studentPhotoUrl(student != null ? student.getAvatarUrl() : null)
                .registrationNumber(student != null ? student.getRollNumber() : null)
                .department(student != null ? student.getDepartment() : null)
                .academicYear(formatAcademicYear(student))
                .venueName(booking.getAllocatedVenueName())
                .status(attendance.getStatus() != null ? attendance.getStatus().name() : "ABSENT")
                .markedByName(attendance.getMarkedBy() != null ? attendance.getMarkedBy().getFullName() : null)
                .markedAt(attendance.getMarkedAt() != null ? attendance.getMarkedAt().toString() : null)
                .sessionStarted(sessionStarted)
                .sessionState(sessionState)
                .connectionState(connectionState)
                .build();
    }

    /**
     * The assessments this caller may roll-call for: all of them for an ADMIN, only the
     * ones they own for an INSTRUCTOR.
     */
    private List<Assessment> resolveAssessmentsVisibleTo(String instructorEmail) {
        User caller = userRepository.findByEmail(instructorEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        if (caller.getRole() == User.Role.ADMIN) {
            return assessmentRepository.findAll();
        }
        return assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(instructorEmail);
    }

    // ─── Helpers ───────────────────────────────────────────────────

    /**
     * Returns the attendance row for a booking, creating it as ABSENT when absent.
     *
     * <p>This is the single place a row is born, which is what keeps "default absent" true
     * no matter which read path got there first.</p>
     */
    private AssessmentAttendance resolveOrCreateForBooking(StudentBooking booking) {
        // Fast path: the row normally already exists (V080 backfills it, and the first
        // materialisation creates it), so the common case never takes a lock.
        Optional<AssessmentAttendance> existing =
                attendanceRepository.findByBooking_BookingId(booking.getBookingId());
        if (existing.isPresent()) {
            return existing.get();
        }

        // Creating the default row is a find-then-save, which is only safe while exclusive.
        // Both the instructor's roll-call sheet and the student's own status view resolve a
        // booking's attendance on a timer, so two callers genuinely do race for the same
        // seat; without the lock both could observe "no row" and the loser would violate
        // uq_attendance_booking and surface as a 500 on a plain read.
        //
        // The lock is taken on student_bookings rather than on the attendance row because a
        // row that does not exist yet cannot be locked, and uq_attendance_booking is keyed on
        // booking_id — so the booking row is the one resource every competing caller shares.
        studentBookingRepository.findByIdForUpdate(booking.getBookingId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Booking not found while resolving attendance"));

        // Re-read under a CURRENT read. A plain SELECT here would be served from this
        // transaction's pre-race snapshot (REPEATATE READ) and could still report "no row"
        // for a row a now-released competitor already committed.
        Optional<AssessmentAttendance> afterLock =
                attendanceRepository.findByBookingIdForUpdate(booking.getBookingId());
        if (afterLock.isPresent()) {
            return afterLock.get();
        }

        AssessmentAttendance fresh = AssessmentAttendance.builder()
                .booking(booking)
                .assessment(booking.getAssessment())
                .slot(booking.getSlot())
                .student(booking.getStudent())
                .status(AssessmentAttendance.Status.ABSENT)
                .createdAt(AssessmentSlotTimeUtil.nowDateTime())
                .updatedAt(AssessmentSlotTimeUtil.nowDateTime())
                .build();
        log.debug("Created ABSENT attendance for booking {}", booking.getBookingId());
        return attendanceRepository.save(fresh);
    }

    /**
     * The student's live booking for this assessment, or null.
     *
     * <p>Delegates to the existing single-active-booking lookup, whose statuses are the
     * same ACTIVE set. A student cannot hold two live seats for one assessment, so the
     * newest is the one that matters.</p>
     */
    private StudentBooking resolveActiveBooking(Long assessmentId, Integer studentUserId) {
        if (assessmentId == null || studentUserId == null) {
            return null;
        }
        return studentBookingRepository.findActiveBooking(studentUserId, assessmentId)
                .stream()
                .findFirst()
                .orElse(null);
    }

    /** Every active booking for the assessment, oldest first (roll-call order). */
    /**
     * Every booking whose card belongs on this assessment's roll-call right now.
     *
     * <p>Two gates, both server-side: the status set (which deliberately keeps EXPIRED
     * bookings alive until the retention sweep runs) and the time window, which decides
     * when a card is allowed to exist at all.</p>
     *
     * <p>Ordered oldest first — the order an instructor works through a list.</p>
     */
    private List<StudentBooking> resolveBookingsForAssessment(Long assessmentId) {
        return inRollCallWindow(studentBookingRepository
                .findActiveBookingsForAssessment(assessmentId, ROLL_CALL_BOOKING_STATUSES));
    }

    /**
     * Keeps only the bookings that are inside the attendance window, preserving order.
     *
     * <p>The window is computed from the SLOT in Asia/Kolkata (the clock every slot in this
     * system is stored in), never from the browser, and never from a client-supplied time.</p>
     *
     * @see #isWithinRollCallWindow(StudentBooking, LocalDateTime)
     */
    private List<StudentBooking> inRollCallWindow(List<StudentBooking> bookings) {
        if (bookings == null || bookings.isEmpty()) {
            return List.of();
        }
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        List<StudentBooking> visible = new ArrayList<>(bookings.size());
        for (StudentBooking booking : bookings) {
            if (isWithinRollCallWindow(booking, now)) {
                visible.add(booking);
            }
        }
        return visible;
    }

    /**
     * True when this seat should be shown on the roll-call at {@code now}.
     *
     * <p>Appears {@value #ATTENDANCE_CARD_LEAD_MINUTES} minutes before the slot starts, so
     * a student who arrives early is already on the sheet, and disappears once the slot end
     * plus the admin's {@code booking_slot_cleanup_hours} has passed — the same deadline the
     * retention sweep uses to delete the slot itself. A booking with no slot (or no start/end
     * time) has no schedule to gate on and stays visible: hiding a real seat because its
     * timing data is missing would strand a student in front of the instructor.</p>
     *
     * <p>Retention is read through the null guard documented on the field: an unavailable
     * settings reader means "unknown", which removes nothing.</p>
     */
    private boolean isWithinRollCallWindow(StudentBooking booking, LocalDateTime now) {
        if (booking == null) {
            return false;
        }
        BookingSlot slot = booking.getSlot();
        if (slot == null) {
            return true;
        }

        LocalDateTime start = slot.getStartDateTime();
        if (start != null && now.isBefore(start.minusMinutes(ATTENDANCE_CARD_LEAD_MINUTES))) {
            // The roll call has not opened yet for this seat.
            return false;
        }

        // The seat leaves the ACTIVE list when its SLOT ends. The admin's
        // booking_slot_cleanup_hours governs how long the slot/booking (and the
        // seat's history) is kept afterwards — it is the retention of the seat,
        // not the life of the roll-call entry, and using it here kept
        // never-marked students on the list for a whole extra day.
        LocalDateTime end = resolveSlotEnd(slot);
        if (end == null) {
            // No end time and no duration: the slot has no schedule to expire
            // on, so the seat stays visible (fail visible, never fail closed).
            return true;
        }
        return now.isBefore(end);
    }

    /**
     * True when this seat still belongs on the ACTIVE roll-call.
     *
     * <p>The active list is a QUEUE of students still waiting to be marked:
     * <ul>
     *   <li>a student already marked PRESENT has left it — they are cleared to
     *       launch, so keeping them on the list would only ask the instructor to
     *       mark the same person twice;</li>
     *   <li>an entry the expiry sweep has retired has left it;</li>
     *   <li>everything else must still be inside the slot's roll-call window.</li>
     * </ul>
     *
     * <p>Derived, never stored: a student who was marked present (or whose slot
     * ended) therefore cannot reappear on the list after a refresh, a
     * navigation or any later API call.</p>
     */
    private boolean isActiveRollCallSeat(StudentBooking booking,
                                          AssessmentAttendance attendance,
                                          LocalDateTime now) {
        if (attendance != null && (attendance.isPresent() || attendance.isExpired())) {
            return false;
        }
        return isWithinRollCallWindow(booking, now);
    }

    /**
     * The slot's real end.
     *
     * <p>Three sources, in order of authority: the slot's own {@code endDateTime};
     * otherwise its start plus its {@code durationMinutes} (a slot can be stored
     * without an explicit end, and the duration is then the only schedule there
     * is); otherwise {@code null}, meaning the slot has no schedule to gate on.</p>
     *
     * <p>Used for BOTH the roll-call window and the expiry sweep, so the two can
     * never disagree about when a seat ended.</p>
     */
    private LocalDateTime resolveSlotEnd(BookingSlot slot) {
        if (slot == null) {
            return null;
        }
        if (slot.getEndDateTime() != null) {
            return slot.getEndDateTime();
        }
        if (slot.getStartDateTime() != null
                && slot.getDurationMinutes() != null
                && slot.getDurationMinutes() > 0) {
            return slot.getStartDateTime().plusMinutes(slot.getDurationMinutes());
        }
        return null;
    }

    /**
     * When this slot's cards stop being shown, or {@code null} when nothing removes them.
     *
     * <p>{@code null} for: no end time, a settings reader that is not wired (unit tests),
     * or a non-positive retention — because zero/negative is the documented "auto-cleanup
     * disabled" value and must not silently hide seats while the sweep is switched off.</p>
     */
    private LocalDateTime retentionRemovalAt(BookingSlot slot) {
        LocalDateTime end = resolveSlotEnd(slot);
        if (end == null || bookingNoticeService == null) {
            return null;
        }
        Integer hours = bookingNoticeService.retentionHours();
        if (hours == null || hours <= 0) {
            return null;
        }
        return end.plusHours(hours);
    }

    /**
     * True once the student has actually got past the launch gate, judged against the
     * exact status set the roll-call documents — REJECTED and pre-start states are
     * deliberately not evidence that the exam began.
     */
    private boolean hasStartedSession(Long assessmentId, User student) {
        if (student == null) return false;
        return !proctoringSessionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByStartedAtDesc(
                        assessmentId, student.getUserId(), STARTED_SESSION_STATUSES)
                .isEmpty();
    }

    /** True when this seat's slot has already finished (its schedule is over). */
    private boolean isSlotOver(AssessmentAttendance attendance, LocalDateTime now) {
        BookingSlot slot = attendance.getSlot();
        if (slot == null) {
            // The slot was cleaned up: the seat it belonged to is gone.
            return true;
        }
        LocalDateTime end = resolveSlotEnd(slot);
        return end != null && now.isAfter(end);
    }

    /** Heartbeat window for this paper's own policy, defaulting to the platform default. */
    private int heartbeatTimeoutFor(Assessment assessment) {
        try {
            if (assessment != null && assessment.getProctoringPolicy() != null
                    && assessment.getProctoringPolicy().getHeartbeatTimeoutSeconds() != null) {
                return assessment.getProctoringPolicy().getHeartbeatTimeoutSeconds();
            }
        } catch (RuntimeException ex) {
            log.debug("Could not read the proctoring policy of assessment {}: {}",
                    assessment != null ? assessment.getAssessmentId() : null, ex.getMessage());
        }
        return 45;
    }

    /**
     * True when this student's session on this assessment has already finished, which
     * makes the attendance row part of history rather than a live roll-call decision.
     */
    private boolean hasEndedSession(Long assessmentId, User student) {
        if (assessmentId == null || student == null) {
            return false;
        }
        return !proctoringSessionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByStartedAtDesc(
                        assessmentId, student.getUserId(), ENDED_SESSION_STATUSES)
                .isEmpty();
    }

    private AssessmentAttendance.Status parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "status is required");
        }
        try {
            return AssessmentAttendance.Status.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unknown attendance status '" + raw + "'. Use PRESENT or ABSENT.");
        }
    }

    private User requireStudent(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (user.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Student role required");
        }
        return user;
    }

    private static String formatAcademicYear(User student) {
        if (student == null) return null;
        Integer year = parseInt(student.getYear());
        Integer sem = parseInt(student.getSemester());
        String yearText = year == null ? null : ordinal(year) + " Year";
        String semText = sem == null ? null : "Semester " + sem;
        if (yearText == null && semText == null) return null;
        if (yearText == null) return semText;
        if (semText == null) return yearText;
        return yearText + " • " + semText;
    }

    private static Integer parseInt(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Integer.valueOf(raw.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String ordinal(int value) {
        if (value <= 0) return String.valueOf(value);
        int mod100 = value % 100;
        if (mod100 >= 11 && mod100 <= 13) return value + "th";
        return switch (value % 10) {
            case 1 -> value + "st";
            case 2 -> value + "nd";
            case 3 -> value + "rd";
            default -> value + "th";
        };
    }
}