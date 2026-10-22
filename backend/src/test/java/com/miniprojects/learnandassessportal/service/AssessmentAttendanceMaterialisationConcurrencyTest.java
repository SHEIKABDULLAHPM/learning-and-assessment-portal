package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttendance;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Proves the default-attendance materialisation is safe under concurrent callers.
 *
 * <p>Background: both the instructor's roll-call sheet and the student's own status view
 * resolve a booking's attendance on a timer (the student's waiting room polls every 15s),
 * so two callers routinely race to materialise the same seat's default {@code ABSENT} row.
 * The original implementation was a bare {@code findByBooking_BookingId(...).orElseGet(save(fresh))}
 * — a check-then-act pair that both racers can pass, leaving the loser to violate the
 * {@code uq_attendance_booking} unique index and surface as an HTTP 500 on a plain read.</p>
 *
 * <p>These tests run against a real schema (H2 in {@code MODE=MySQL}, {@code ddl-auto=create-drop})
 * rather than mocks, because the whole point is the behaviour of the <em>unique index</em> —
 * a mocked repository cannot reproduce a duplicate-key error. Note this also rules out a
 * dialect-specific {@code INSERT … ON DUPLICATE KEY UPDATE} fix: H2's MySQL mode rejects that
 * syntax, so the fix is expressed with portable JPA pessimistic locks, matching
 * {@code BookingSlotRepository.findByIdForUpdate}.</p>
 *
 * <p>Both tests use {@code Propagation.NOT_SUPPORTED} and give every thread its own
 * transaction via {@link TransactionTemplate}. Under {@code @DataJpaTest}'s default rollback
 * transaction nothing would ever be committed, so no thread could ever see another's row and
 * a duplicate could never arise.</p>
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("Attendance default-materialisation is atomic under concurrency")
class AssessmentAttendanceMaterialisationConcurrencyTest {

    private static final int CONCURRENT_CALLERS = 8;

    @Autowired private AssessmentAttendanceRepository attendanceRepository;
    @Autowired private StudentBookingRepository studentBookingRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AssessmentRepository assessmentRepository;
    @Autowired private BookingSlotRepository bookingSlotRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    /** Unique per test: these tests COMMIT, so the in-memory DB outlives a single method. */
    private String token;
    private Long bookingId;

    @BeforeEach
    void setUp() {
        token = UUID.randomUUID().toString().substring(0, 8);
        inTransaction(() -> {
            User owner = userRepository.save(User.builder()
                    .email("race.owner." + token + "@example.com").fullName("Race Owner")
                    .passwordHash("x").role(User.Role.INSTRUCTOR).build());
            User student = userRepository.save(User.builder()
                    .email("race.student." + token + "@example.com").fullName("Race Student")
                    .passwordHash("x").role(User.Role.STUDENT).build());

            // Course has no builder and requires an instructor (instructor_id NOT NULL).
            Course course = new Course();
            course.setTitle("Concurrency Course " + token);
            course.setInstructor(owner);
            courseRepository.save(course);

            Assessment assessment = assessmentRepository.save(Assessment.builder()
                    .title("Race Assessment " + token)
                    .course(course)
                    .instructor(owner)
                    .scheduledAt(LocalDateTime.of(2026, 10, 4, 9, 0))
                    .durationMinutes(60)
                    .negativeMarking(0.0)
                    .build());

            BookingSlot slot = bookingSlotRepository.save(BookingSlot.builder()
                    .startDateTime(LocalDateTime.of(2026, 10, 4, 9, 0))
                    .endDateTime(LocalDateTime.of(2026, 10, 4, 10, 0))
                    .durationMinutes(60)
                    .maxCapacity(100)
                    .opensAt(LocalDateTime.of(2026, 10, 4, 8, 30))
                    .build());

            // active_booking_key is a STORED GENERATED column derived from student_id +
            // assessment_id, so it must never be supplied here.
            StudentBooking booking = studentBookingRepository.save(StudentBooking.builder()
                    .assessment(assessment)
                    .course(course)
                    .student(student)
                    .slot(slot)
                    .status(StudentBooking.BookingStatus.BOOKED)
                    .bookedAt(LocalDateTime.now())
                    .createdAt(LocalDateTime.now())
                    .build());

            bookingId = booking.getBookingId();
            return null;
        });
        assertEquals(0, rowsForBooking().size(), "fixture must start with no attendance row for this booking");
    }

    /**
     * Pins the hazard the fix exists for: the OLD bare find-then-save is genuinely unsafe, so a
     * future "simplification" back to it fails here instead of in production.
     *
     * <p>This is the one test whose outcome depends on thread interleaving — that is the nature
     * of a race. A start barrier plus 8 callers makes a duplicate overwhelmingly likely; the
     * assertion only requires that the unsafe path is not safe.</p>
     */
    @Test
    @DisplayName("bare find-then-save (the pre-fix sequence) can duplicate and throw")
    void bareFindThenSaveIsUnsafeUnderConcurrency() throws Exception {
        List<Throwable> failures = runConcurrently(() -> {
            Optional<AssessmentAttendance> existing =
                    attendanceRepository.findByBooking_BookingId(bookingId);
            if (existing.isPresent()) return existing.get().getAttendanceId();
            return attendanceRepository.save(AssessmentAttendance.builder()
                    .booking(studentBookingRepository.findById(bookingId).orElseThrow())
                    .assessment(studentBookingRepository.findById(bookingId).orElseThrow().getAssessment())
                    .student(studentBookingRepository.findById(bookingId).orElseThrow().getStudent())
                    .status(AssessmentAttendance.Status.ABSENT)
                    .createdAt(LocalDateTime.now())
                    .updatedAt(LocalDateTime.now())
                    .build()).getAttendanceId();
        });

        assertTrue(failures.stream().anyMatch(f -> findCause(f, DataIntegrityViolationException.class) != null),
                "the bare find-then-save should have produced a duplicate-key failure, got: " + failures);
        // The damage is the thrown exception, not a persisted duplicate: the losing
        // transaction is rolled back by the constraint violation, so a single row remains.
        // That exception reaches the client as an HTTP 500 on what is only a read.
        assertEquals(1, rowsForBooking().size(),
                "the constraint violation rolls the loser back, so exactly one row remains — "
                        + "the user-visible fault is the 500, found " + rowsForBooking().size());
    }

    /**
     * The invariant that actually ships: however many callers race, exactly one ABSENT row
     * exists afterwards, every caller gets an answer, and nothing throws.
     */
    @Test
    @DisplayName("concurrent callers produce exactly one row and no errors")
    void materialisationIsSafeUnderConcurrency() throws Exception {
        List<Long> resolved = new ArrayList<>();
        List<Throwable> failures = new ArrayList<>();

        ExecutorService pool = Executors.newFixedThreadPool(CONCURRENT_CALLERS);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(CONCURRENT_CALLERS);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < CONCURRENT_CALLERS; i++) {
                futures.add(pool.submit(() -> {
                    try {
                        start.await();
                        resolved.add(inTransaction(() -> materialiseLikeService()));
                    } catch (Throwable t) {
                        synchronized (failures) { failures.add(t); }
                    } finally {
                        done.countDown();
                    }
                }));
            }
            start.countDown();
            assertTrue(done.await(60, TimeUnit.SECONDS), "workers did not finish in time");
            for (Future<?> f : futures) f.get();
        } finally {
            pool.shutdownNow();
        }

        assertTrue(failures.isEmpty(), "no caller may fail, got: " + failures);
        assertEquals(1, rowsForBooking().size(),
                "exactly one authoritative attendance row per booking, found " + rowsForBooking().size());
        assertEquals(CONCURRENT_CALLERS, resolved.size(),
                "every caller must be able to resolve the row, resolved " + resolved.size());
        assertEquals(1, resolved.stream().distinct().count(),
                "every caller must resolve the SAME row, saw " + resolved);
        assertEquals(AssessmentAttendance.Status.ABSENT, rowsForBooking().get(0).getStatus(),
                "an unmarked seat must stay ABSENT — the system fails closed");
    }

    /**
     * A re-run (polling, refresh, an instructor re-opening the sheet) must not create a
     * second row and must not disturb a decision already recorded.
     */
    @Test
    @DisplayName("re-materialising never duplicates and never overwrites a PRESENT mark")
    void repeatedMaterialisationIsIdempotentAndPreservesDecision() {
        for (int i = 0; i < 5; i++) {
            inTransaction(() -> materialiseLikeService());
        }
        assertEquals(1, rowsForBooking().size(),
                "repeated materialisation must stay at one row, found " + rowsForBooking().size());

        // Now record an explicit PRESENT decision and re-materialise again.
        Long markedId = inTransaction(() -> {
            AssessmentAttendance row = attendanceRepository.findByBooking_BookingId(bookingId).orElseThrow();
            row.setStatus(AssessmentAttendance.Status.PRESENT);
            row.setMarkedAt(LocalDateTime.now());
            return attendanceRepository.saveAndFlush(row).getAttendanceId();
        });
        for (int i = 0; i < 3; i++) {
            inTransaction(() -> materialiseLikeService());
        }
        AssessmentAttendance after =
                inTransaction(() -> attendanceRepository.findByBookingIdForUpdate(bookingId)).orElseThrow();

        assertEquals(1, rowsForBooking().size(), "still exactly one row after re-materialising a marked seat");
        assertEquals(AssessmentAttendance.Status.PRESENT, after.getStatus(),
                "materialising a default must never silently revert an instructor's PRESENT mark");
        assertEquals(markedId, after.getAttendanceId(), "the same row must be reused");
        assertTrue(after.getMarkedAt() != null, "the recorded mark timestamp must survive re-materialisation");
    }

    /**
     * Mirrors {@code AssessmentAttendanceService.resolveOrCreateForBooking} step for step:
     * plain read fast path → exclusive lock on the booking row → current read → save.
     * Kept in lockstep with the service by hand so the concurrency guarantee is testable
     * without booting the service layer.
     */
    private Long materialiseLikeService() {
        Optional<AssessmentAttendance> existing =
                attendanceRepository.findByBooking_BookingId(bookingId);
        if (existing.isPresent()) {
            return existing.get().getAttendanceId();
        }
        StudentBooking locked = studentBookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalStateException("booking vanished: " + bookingId));
        Optional<AssessmentAttendance> afterLock =
                attendanceRepository.findByBookingIdForUpdate(bookingId);
        if (afterLock.isPresent()) {
            return afterLock.get().getAttendanceId();
        }
        return attendanceRepository.save(AssessmentAttendance.builder()
                .booking(locked)
                .assessment(locked.getAssessment())
                .student(locked.getStudent())
                .slot(locked.getSlot())
                .status(AssessmentAttendance.Status.ABSENT)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build()).getAttendanceId();
    }

    private List<AssessmentAttendance> rowsForBooking() {
        return attendanceRepository.findAll().stream()
                .filter(a -> a.getBooking() != null && bookingId.equals(a.getBooking().getBookingId()))
                .toList();
    }

    private <T> T inTransaction(Supplier<T> body) {
        return new TransactionTemplate(transactionManager).execute(status -> body.get());
    }

    private List<Throwable> runConcurrently(Supplier<Long> body) throws Exception {
        List<Throwable> failures = java.util.Collections.synchronizedList(new ArrayList<>());
        AtomicInteger done = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(CONCURRENT_CALLERS);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(CONCURRENT_CALLERS);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < CONCURRENT_CALLERS; i++) {
                futures.add(pool.submit(() -> {
                    try {
                        start.await();
                        inTransaction(body);
                    } catch (Throwable t) {
                        failures.add(t);
                    } finally {
                        done.incrementAndGet();
                        finished.countDown();
                    }
                }));
            }
            start.countDown();
            assertTrue(finished.await(60, TimeUnit.SECONDS), "workers did not finish in time");
            for (Future<?> f : futures) f.get();
        } finally {
            pool.shutdownNow();
        }
        return failures;
    }

    private static <E extends Throwable> E findCause(Throwable t, Class<E> type) {
        for (Throwable cur = t; cur != null; cur = cur.getCause()) {
            if (type.isInstance(cur)) return type.cast(cur);
        }
        return null;
    }
}