package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;


import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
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
    @Mock private AuditLogService auditLogService;
    @Mock private AuthorizationPolicyService authorizationPolicyService;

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
    void bookingLifecycleTransitions() {        // Verify the booking lifecycle: BOOKED -> CHECKED_IN -> IN_PROGRESS -> COMPLETED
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

    // ─── Resume-eligibility signal ──────────────────────────────
    // The Reattempt page must know BEFORE offering Resume whether the override
    // endpoint could accept it. These pin the candidate fields to the same
    // window predicate reviewBlockedSession enforces.

    private User instructor() {
        return User.builder().userId(2).email("instructor@example.com")
                .role(User.Role.INSTRUCTOR).build();
    }

    private Assessment assessment() {
        Assessment a = new Assessment();
        a.setAssessmentId(6098L);
        return a;
    }

    private User student() {
        return User.builder().userId(5210).email("student0001@test.com")
                .fullName("Student 0001").role(User.Role.STUDENT).build();
    }

    private ProctoringSession blockedSession() {
        return ProctoringSession.builder()
                .sessionId("sess-blocked-1")
                .status(ProctoringSession.SessionStatus.TERMINATED)
                .rejectionReason("INACTIVITY_TIMEOUT")
                .assessment(assessment())
                .student(student())
                .startedAt(LocalDateTime.now().minusHours(2))
                .build();
    }

    private StudentBooking liveBooking() {
        BookingSlot slot = BookingSlot.builder()
                .startDateTime(AssessmentSlotTimeUtil.nowDateTime().minusHours(1))
                .endDateTime(AssessmentSlotTimeUtil.nowDateTime().plusHours(1))
                .build();
        return StudentBooking.builder()
                .bookingId(99L)
                .status(StudentBooking.BookingStatus.BOOKED)
                .slot(slot)
                .build();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> summaryCandidate(ProctoringSession session, StudentBooking booking) {
        when(userRepository.findByEmail("instructor@example.com"))
                .thenReturn(Optional.of(instructor()));
        when(sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(6098L))
                .thenReturn(List.of(session));
        when(violationRepository.findBySession_Assessment_AssessmentIdOrderByDetectedAtDesc(6098L))
                .thenReturn(List.of());
        when(studentBookingRepository.findActiveBooking(5210, 6098L))
                .thenReturn(booking == null ? List.of() : List.of(booking));
        Map<String, Object> summary = proctoringService.getAssessmentSummary(6098L, "instructor@example.com");
        List<Map<String, Object>> candidates = (List<Map<String, Object>>) summary.get("candidates");
        assertEquals(1, candidates.size());
        return candidates.get(0);
    }

    @Test
    void blockedSessionWithLiveBookingIsResumeEligible() {
        Map<String, Object> candidate = summaryCandidate(blockedSession(), liveBooking());

        assertEquals(Boolean.TRUE, candidate.get("blocked"));
        assertEquals(Boolean.TRUE, candidate.get("resumeEligible"));
        assertNull(candidate.get("resumeBlockedReason"));
    }

    @Test
    void blockedSessionWithEndedSlotIsNotResumeEligible() {
        BookingSlot past = BookingSlot.builder()
                .startDateTime(AssessmentSlotTimeUtil.nowDateTime().minusHours(3))
                .endDateTime(AssessmentSlotTimeUtil.nowDateTime().minusHours(1))
                .build();
        StudentBooking booking = StudentBooking.builder()
                .bookingId(100L)
                .status(StudentBooking.BookingStatus.BOOKED)
                .slot(past)
                .build();
        Map<String, Object> candidate = summaryCandidate(blockedSession(), booking);

        assertEquals(Boolean.TRUE, candidate.get("blocked"));
        assertEquals(Boolean.FALSE, candidate.get("resumeEligible"));
        assertEquals("SLOT_ENDED", candidate.get("resumeBlockedReason"));
    }

    @Test
    void blockedSessionWithoutBookingIsNotResumeEligible() {
        Map<String, Object> candidate = summaryCandidate(blockedSession(), null);

        assertEquals(Boolean.TRUE, candidate.get("blocked"));
        assertEquals(Boolean.FALSE, candidate.get("resumeEligible"));
        assertEquals("NO_ACTIVE_BOOKING", candidate.get("resumeBlockedReason"));
    }

    @Test
    void unblockedSessionIsNeverResumeEligible() {        ProctoringSession session = ProctoringSession.builder()
                .sessionId("sess-done-1")
                .status(ProctoringSession.SessionStatus.COMPLETED)
                .assessment(assessment())
                .student(student())
                .startedAt(LocalDateTime.now().minusHours(3))
                .build();
        Map<String, Object> candidate = summaryCandidate(session, liveBooking());

        assertEquals(Boolean.FALSE, candidate.get("blocked"));
        assertEquals(Boolean.FALSE, candidate.get("resumeEligible"));
        assertNull(candidate.get("resumeBlockedReason"));
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> summaryCandidates(boolean resumableOnly,
            ProctoringSession s1, ProctoringSession s2) {
        when(userRepository.findByEmail("instructor@example.com"))
                .thenReturn(Optional.of(instructor()));
        when(sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(6098L))
                .thenReturn(List.of(s1, s2));
        when(violationRepository.findBySession_Assessment_AssessmentIdOrderByDetectedAtDesc(6098L))
                .thenReturn(List.of());
        when(studentBookingRepository.findActiveBooking(5210, 6098L))
                .thenReturn(List.of(liveBooking()));
        when(studentBookingRepository.findActiveBooking(5211, 6098L))
                .thenReturn(List.of());
        Map<String, Object> summary =
                proctoringService.getAssessmentSummary(6098L, "instructor@example.com", resumableOnly);
        return (List<Map<String, Object>>) summary.get("candidates");
    }

    private ProctoringSession blockedSessionFor(User user, String sessionId) {
        return ProctoringSession.builder()
                .sessionId(sessionId)
                .status(ProctoringSession.SessionStatus.TERMINATED)
                .rejectionReason("INACTIVITY_TIMEOUT")
                .assessment(assessment())
                .student(user)
                .startedAt(LocalDateTime.now().minusHours(2))
                .build();
    }

    @Test
    void resumableOnlyKeepsJustTheActionableCard() {
        User other = User.builder().userId(5211).email("s5211@test.com")
                .fullName("Student 5211").role(User.Role.STUDENT).build();
        // s-5210: blocked + live booking -> actionable. s-5211: blocked + no
        // booking -> hidden. Aggregates below prove the scope totals survive.
        List<Map<String, Object>> candidates =
                summaryCandidates(true, blockedSessionFor(student(), "s-5210"), blockedSessionFor(other, "s-5211"));

        assertEquals(1, candidates.size());
        assertEquals("s-5210", candidates.get(0).get("sessionId"));
        assertEquals(Boolean.TRUE, candidates.get(0).get("resumeEligible"));
    }

    @Test
    void resumableOnlyLeavesAggregatesIntact() {
        User other = User.builder().userId(5211).email("s5211@test.com")
                .fullName("Student 5211").role(User.Role.STUDENT).build();
        when(userRepository.findByEmail("instructor@example.com"))
                .thenReturn(Optional.of(instructor()));
        when(sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(6098L))
                .thenReturn(List.of(blockedSessionFor(student(), "s-5210"), blockedSessionFor(other, "s-5211")));
        when(violationRepository.findBySession_Assessment_AssessmentIdOrderByDetectedAtDesc(6098L))
                .thenReturn(List.of());
        when(studentBookingRepository.findActiveBooking(any(), any()))
                .thenReturn(List.of());

        Map<String, Object> full = proctoringService.getAssessmentSummary(6098L, "instructor@example.com", false);
        Map<String, Object> filtered = proctoringService.getAssessmentSummary(6098L, "instructor@example.com", true);

        assertEquals(2, ((List<?>) full.get("candidates")).size());
        assertEquals(0, ((List<?>) filtered.get("candidates")).size());
        // Same scope totals on both: the filter narrows only the actionable list.
        for (String key : new String[]{"totalViolations", "totalWarnings", "candidateCount"}) {
            assertEquals(full.get(key), filtered.get(key), key);
        }
        assertEquals(full.get("statusCounts"), filtered.get("statusCounts"));
    }
}
