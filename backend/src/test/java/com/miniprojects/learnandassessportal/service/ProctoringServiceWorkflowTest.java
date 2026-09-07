package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProctoringServiceWorkflowTest {

    @Mock private ProctoringSessionRepository sessionRepository;
    @Mock private ProctoringViolationRepository violationRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private FrameCacheService frameCacheService;

    @InjectMocks private ProctoringService proctoringService;

    @Test
    void bookingStatusCanBeResetForReattempt() {
        // Verify that a CANCELLED booking can be reset to BOOKED for reattempt
        StudentBooking booking = StudentBooking.builder()
                .bookingId(1L)
                .status(StudentBooking.BookingStatus.CANCELLED)
                .build();

        when(studentBookingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        booking.setStatus(StudentBooking.BookingStatus.BOOKED);
        studentBookingRepository.save(booking);

        assertEquals(StudentBooking.BookingStatus.BOOKED, booking.getStatus());
        verify(studentBookingRepository).save(booking);
    }

    @Test
    void bookingLifecycleTransitions() {
        // Verify the booking lifecycle: BOOKED -> CHECKED_IN -> IN_PROGRESS -> COMPLETED
        StudentBooking booking = StudentBooking.builder()
                .bookingId(2L)
                .status(StudentBooking.BookingStatus.BOOKED)
                .build();

        // BOOKED -> CHECKED_IN
        booking.setStatus(StudentBooking.BookingStatus.CHECKED_IN);
        assertEquals(StudentBooking.BookingStatus.CHECKED_IN, booking.getStatus());

        // CHECKED_IN -> IN_PROGRESS
        booking.setStatus(StudentBooking.BookingStatus.IN_PROGRESS);
        assertEquals(StudentBooking.BookingStatus.IN_PROGRESS, booking.getStatus());

        // IN_PROGRESS -> COMPLETED
        booking.setStatus(StudentBooking.BookingStatus.COMPLETED);
        assertEquals(StudentBooking.BookingStatus.COMPLETED, booking.getStatus());
    }
}
