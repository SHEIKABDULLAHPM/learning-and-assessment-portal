package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatcher;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The Linux assessment terminal is exam infrastructure, so it must obey the same launch
 * gate as the rest of the exam: enrolment, an active booking inside the slot window, and
 * the instructor's PRESENT mark. The attendance check is what stops a booked-but-not-
 * approved student from getting a root shell in the exam environment.
 *
 * <p>The attendance gate is stubbed to throw in every test, which also keeps the test
 * hermetic: the call fails before {@code LinuxEnvironmentService} would shell out to the
 * Docker CLI, so no container is ever created by a unit test.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LinuxEnvironmentLaunchGateTest {

    private static final Long ASSESSMENT_ID = 42L;
    private static final Integer STUDENT_ID = 7;

    @Mock private AssessmentRepository assessmentRepository;
    @Mock private CourseEnrollmentRepository courseEnrollmentRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private AssessmentSectionRepository sectionRepository;
    @Mock private AssessmentAttendanceService attendanceService;

    private LinuxEnvironmentService service;

    @BeforeEach
    void setUp() {
        service = new LinuxEnvironmentService(assessmentRepository, courseEnrollmentRepository,
                studentBookingRepository, userRepository, sectionRepository, attendanceService);

        Course course = new Course();
        course.setCourseId(1);

        // A Linux-typed assessment makes `usesLinuxEnvironment` true without section fixtures.
        AssessmentCategory category = new AssessmentCategory();
        category.setName("Linux");
        Assessment assessment = Assessment.builder()
                .assessmentId(ASSESSMENT_ID)
                .status(Assessment.AssessmentStatus.SCHEDULED)
                .course(course)
                .category(category)
                .build();

        User student = new User();
        student.setUserId(STUDENT_ID);
        student.setRole(User.Role.STUDENT);

        BookingSlot slot = new BookingSlot();
        slot.setSlotId(9L);
        slot.setStartDateTime(LocalDateTime.now().minusMinutes(10));
        slot.setEndDateTime(LocalDateTime.now().plusMinutes(50));

        StudentBooking booking = new StudentBooking();
        booking.setBookingId(500L);
        booking.setStatus(StudentBooking.BookingStatus.BOOKED);
        booking.setSlot(slot);

        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(sectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(ASSESSMENT_ID))
                .thenReturn(List.of());
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(student));
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(1, STUDENT_ID))
                .thenReturn(true);
        when(studentBookingRepository.findActiveBooking(STUDENT_ID, ASSESSMENT_ID))
                .thenReturn(List.of(booking));

        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Attendance pending."))
                .when(attendanceService).assertPresentForLaunch(any(StudentBooking.class));
    }

    @Test
    void theTerminalIsGatedOnTheExactBookingTheSlotCheckValidated() {
        assertThrows(ResponseStatusException.class,
                () -> service.ensureEnvironment(ASSESSMENT_ID, STUDENT_ID));

        ArgumentMatcher<StudentBooking> sameBooking = b -> b != null && b.getBookingId() == 500L;
        verify(attendanceService).assertPresentForLaunch(argThat(sameBooking));
    }

    @Test
    void anAbsentStudentCannotStartTheContainer() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.ensureEnvironment(ASSESSMENT_ID, STUDENT_ID));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void anAbsentStudentCannotExecuteACommandEither() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.executeCommand(ASSESSMENT_ID, STUDENT_ID, "id"));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void statusReadsAreGatedToo() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.getStatus(ASSESSMENT_ID, STUDENT_ID));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void aSlotThatHasNotOpenedIsRefusedBeforeAttendanceIsEvenConsulted() {
        BookingSlot future = new BookingSlot();
        future.setSlotId(10L);
        future.setStartDateTime(LocalDateTime.now().plusHours(1));
        future.setEndDateTime(LocalDateTime.now().plusHours(2));
        StudentBooking later = new StudentBooking();
        later.setBookingId(501L);
        later.setStatus(StudentBooking.BookingStatus.BOOKED);
        later.setSlot(future);
        when(studentBookingRepository.findActiveBooking(STUDENT_ID, ASSESSMENT_ID))
                .thenReturn(List.of(later));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.ensureEnvironment(ASSESSMENT_ID, STUDENT_ID));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(attendanceService, never()).assertPresentForLaunch(any(StudentBooking.class));
    }

    @Test
    void anUnenrolledStudentNeverReachesAttendance() {
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(1, STUDENT_ID))
                .thenReturn(false);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.ensureEnvironment(ASSESSMENT_ID, STUDENT_ID));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(attendanceService, never()).assertPresentForLaunch(any(StudentBooking.class));
    }
}
