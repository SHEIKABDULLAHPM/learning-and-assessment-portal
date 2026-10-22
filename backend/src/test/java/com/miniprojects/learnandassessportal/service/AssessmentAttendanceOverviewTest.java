package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.InstructorAttendanceOverviewResponse;
import com.miniprojects.learnandassessportal.dto.InstructorAttendanceResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttendance;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The cross-course roll-call.
 *
 * <p>This view exists because an instructor running several papers could not answer "who
 * still needs marking?" without opening each assessment in turn. The regressions it must
 * not fall back into:</p>
 * <ul>
 *   <li><b>Leaking another instructor's students.</b> The whole point of an aggregate view
 *       is that it touches many assessments at once, which makes it the one place where an
 *       ownership bug becomes a cross-instructor data leak instead of a single 403.</li>
 *     <li><b>Ambiguous rows.</b> Rows from several courses now sit side by side; a row that
 *       does not name its own course and assessment would render as a bare student name
 *       with no way to tell which paper they belong to.</li>
 *   <li><b>Ignoring the slot order.</b> "Who is waiting" is ordered by when each class was
 *       booked in, so the next cohort to walk in appears first.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentAttendanceOverviewTest {

    private static final Long CODING_ID = 6098L;
    private static final Long MCQ_ID = 6197L;
    private static final Long SOMEONE_ELSES_ID = 7000L;
    private static final String INSTRUCTOR_EMAIL = "owner@example.com";
    private static final String OTHER_INSTRUCTOR_EMAIL = "rival@example.com";

    @Mock private AssessmentAttendanceRepository attendanceRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private ProctoringSessionRepository proctoringSessionRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;

    @InjectMocks private AssessmentAttendanceService service;

    private User instructor;
    private Assessment coding;
    private Assessment mcq;

    @BeforeEach
    void setUp() {
        instructor = User.builder().userId(2).email(INSTRUCTOR_EMAIL).fullName("Owner Instructor")
                .role(User.Role.INSTRUCTOR).build();

        Course javaCourse = new Course();
        javaCourse.setCourseId(1);
        javaCourse.setTitle("Java OOP");
        Course algoCourse = new Course();
        algoCourse.setCourseId(2);
        algoCourse.setTitle("Algorithms");

        coding = Assessment.builder().assessmentId(CODING_ID).title("Coding Final")
                .course(javaCourse).instructor(instructor).build();
        mcq = Assessment.builder().assessmentId(MCQ_ID).title("MCQ Quiz")
                .course(algoCourse).instructor(instructor).build();

        User studentA = User.builder().userId(46).email("a@x.test").fullName("Sita Rama")
                .rollNumber("22CS0142").department("CSE").year("3").semester("6").build();
        User studentB = User.builder().userId(47).email("b@x.test").fullName("Ravi Kumar")
                .rollNumber("22CS0143").department("CSE").year("3").semester("6").build();

        // The MCQ cohort booked in for a LATER slot than the coding one, which is the whole
        // point: unsorted output would put the class that walks in last at the top.
        // Both cohorts are inside a LIVE window (the roll call only shows seats
        // whose slot has not ended), and the MCQ cohort still books in later than
        // the coding one — that ordering is the whole point of the test.
        StudentBooking later = booking(602L, mcq, studentB,
                AssessmentSlotTimeUtil.nowDateTime().plusMinutes(10), "Hall-C");
        StudentBooking earlier = booking(601L, coding, studentA,
                AssessmentSlotTimeUtil.nowDateTime().minusMinutes(10), "Lab Block-2");

        when(userRepository.findByEmail(INSTRUCTOR_EMAIL)).thenReturn(java.util.Optional.of(instructor));
        when(assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(INSTRUCTOR_EMAIL))
                .thenReturn(List.of(coding, mcq));
        when(assessmentRepository.findAll()).thenReturn(List.of(coding, mcq));
        when(studentBookingRepository.findActiveBookingsForAssessments(anyCollection(), anyCollection()))
                .thenReturn(List.of(later, earlier));
        lenient().when(attendanceRepository.save(any(AssessmentAttendance.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        lenient().when(attendanceRepository.findByBooking_BookingId(any())).thenReturn(java.util.Optional.empty());
        // Default materialisation locks the booking row first, then re-reads the attendance
        // row under a CURRENT read. Both must resolve for an unmarked seat.
        lenient().when(studentBookingRepository.findByIdForUpdate(any()))
                .thenAnswer(inv -> java.util.Optional.of(
                        later.getBookingId().equals(inv.getArgument(0)) ? later : earlier));
        lenient().when(attendanceRepository.findByBookingIdForUpdate(any()))
                .thenReturn(java.util.Optional.empty());
    }

    private StudentBooking booking(Long id, Assessment a, User student, LocalDateTime start, String venue) {
        BookingSlot slot = BookingSlot.builder().slotId(30L + id)
                .startDateTime(start).endDateTime(start.plusHours(1)).build();
        return StudentBooking.builder().bookingId(id).assessment(a).student(student).slot(slot)
                .status(StudentBooking.BookingStatus.BOOKED).allocatedVenueName(venue).build();
    }

    // ─── scope ────────────────────────────────────────────────────────────────

    /**
     * The aggregate queries many assessments at once, so ownership must be applied to the
     * SET of ids handed to the repository — not filtered afterwards. This captures the ids
     * to prove the rival's assessment is never even asked about.
     */
    @Test
    void instructorOnlyEverSeesTheirOwnAssessments() {
        service.getAttendanceOverview(INSTRUCTOR_EMAIL);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<Long>> ids = ArgumentCaptor.forClass(Collection.class);
        verify(studentBookingRepository).findActiveBookingsForAssessments(ids.capture(), anyCollection());

        assertEquals(List.of(CODING_ID, MCQ_ID), ids.getValue(),
                "only the caller's own assessments may be queried");
    }

    @Test
    void aRivalInstructorIsNeverReachableThroughTheOverview() {
        Assessment rivalPaper = Assessment.builder().assessmentId(SOMEONE_ELSES_ID).title("Their Final")
                .instructor(User.builder().userId(9).email(OTHER_INSTRUCTOR_EMAIL).build()).build();
        when(assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(INSTRUCTOR_EMAIL))
                .thenReturn(List.of(coding, mcq));
        when(assessmentRepository.findAll()).thenReturn(List.of(coding, mcq, rivalPaper));

        InstructorAttendanceOverviewResponse out = service.getAttendanceOverview(INSTRUCTOR_EMAIL);

        assertTrue(out.getRows().stream().noneMatch(r -> SOMEONE_ELSES_ID.equals(r.getAssessmentId())),
                "an instructor's overview must not include another instructor's paper");
    }

    /** An admin is not restricted to their own papers — they legitimately oversee all. */
    @Test
    void adminSeesEveryAssessment() {
        User admin = User.builder().userId(1).email("admin@example.com")
                .role(User.Role.ADMIN).build();
        when(userRepository.findByEmail("admin@example.com")).thenReturn(java.util.Optional.of(admin));

        InstructorAttendanceOverviewResponse out = service.getAttendanceOverview("admin@example.com");

        assertEquals(2, out.getRows().size());
        verify(studentBookingRepository).findActiveBookingsForAssessments(eq(List.of(CODING_ID, MCQ_ID)),
                anyCollection());
    }

    // ─── shape: mixed courses need self-describing rows ────────────────────────

    @Test
    void everyRowNamesItsOwnCourseAndAssessment() {
        InstructorAttendanceOverviewResponse out = service.getAttendanceOverview(INSTRUCTOR_EMAIL);

        for (InstructorAttendanceResponse.Row r : out.getRows()) {
            assertNotNull(r.getCourseId(), "row must carry its course id");
            assertNotNull(r.getCourseTitle(), "row must carry its course title");
            assertNotNull(r.getAssessmentId(), "row must carry its assessment id");
            assertNotNull(r.getAssessmentTitle(), "row must carry its assessment title");
        }
        assertTrue(out.getRows().stream().anyMatch(r -> "Java OOP".equals(r.getCourseTitle())));
        assertTrue(out.getRows().stream().anyMatch(r -> "Algorithms".equals(r.getCourseTitle())));
    }

    /** The summary must describe exactly the rows shipped, or the progress bar lies. */
    @Test
    void summaryCountsTheRowsActuallyReturned() {
        InstructorAttendanceOverviewResponse out = service.getAttendanceOverview(INSTRUCTOR_EMAIL);

        assertEquals(out.getRows().size(), out.getSummary().getTotal());
        assertEquals(0, out.getSummary().getPresent());
        assertEquals(out.getRows().size(), out.getSummary().getAbsent());
    }

    // ─── order: the next cohort to walk in goes first ──────────────────────────

    @Test
    void rowsAreOrderedByBookedSlotStart() {
        InstructorAttendanceOverviewResponse out = service.getAttendanceOverview(INSTRUCTOR_EMAIL);

        assertEquals("Coding Final", out.getRows().get(0).getAssessmentTitle(),
                "the 09:00 cohort must precede the 14:00 cohort");
        assertEquals("MCQ Quiz", out.getRows().get(1).getAssessmentTitle());
    }

    // ─── empty is a legitimate answer, not a 500 ────────────────────────────────

    @Test
    void noBookingsYieldsAnEmptyWellFormedOverview() {
        when(studentBookingRepository.findActiveBookingsForAssessments(anyCollection(), anyCollection()))
                .thenReturn(List.of());

        InstructorAttendanceOverviewResponse out = service.getAttendanceOverview(INSTRUCTOR_EMAIL);

        assertTrue(out.getRows().isEmpty());
        assertNotNull(out.getSummary());
        assertEquals(0, out.getSummary().getTotal());
    }

    /** An instructor with no assessments must not trigger an `IN ()` SQL error. */
    @Test
    void anInstructorWithNoAssessmentsGetsAnEmptyOverview() {
        when(assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(INSTRUCTOR_EMAIL))
                .thenReturn(List.of());

        InstructorAttendanceOverviewResponse out = service.getAttendanceOverview(INSTRUCTOR_EMAIL);

        assertTrue(out.getRows().isEmpty());
        verify(studentBookingRepository, org.mockito.Mockito.never())
                .findActiveBookingsForAssessments(anyCollection(), anyCollection());
    }
}