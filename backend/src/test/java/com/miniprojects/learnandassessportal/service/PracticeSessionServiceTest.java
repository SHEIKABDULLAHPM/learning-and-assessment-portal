package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.practice.PracticeSessionResponse;
import com.miniprojects.learnandassessportal.model.PracticeSession;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.PracticeSessionRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Practice sessions are server-owned state (STU-A10).
 *
 * <p>The arena used to be gated by {@code sessionStorage.practice_started}; the server could
 * not see it, so any authenticated student could run and submit code without ever starting
 * practice, and the "session" disappeared with a cleared tab. These tests pin the row-based
 * contract: idempotent start, a bounded lifetime, an enforceable {@code requireActiveSession},
 * and a read path that never writes.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PracticeSessionServiceTest {

    private static final Integer USER_ID = 42;

    @Mock private PracticeSessionRepository sessionRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private PracticeSessionService service;

    @Test
    void startingTwiceReusesTheOpenSessionWithoutTouchingIt() {
        User user = new User();
        user.setUserId(USER_ID);
        PracticeSession live = session(11L, PracticeSession.Status.ACTIVE, LocalDateTime.now().minusMinutes(5));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(sessionRepository.findFirstByUser_UserIdOrderByStartedAtDescSessionIdDesc(USER_ID))
                .thenReturn(Optional.of(live));

        PracticeSessionResponse response = service.startSession(USER_ID);

        assertEquals(11L, response.sessionId());
        assertEquals("ACTIVE", response.status());
        // A reload / second tab must not reset the clock or open a second row.
        verify(sessionRepository, never()).save(any(PracticeSession.class));
    }

    @Test
    void anExpiredOpenSessionIsClosedAndReplaced() {
        User user = new User();
        user.setUserId(USER_ID);
        PracticeSession expired = session(11L, PracticeSession.Status.ACTIVE, LocalDateTime.now().minusHours(9));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(sessionRepository.findFirstByUser_UserIdOrderByStartedAtDescSessionIdDesc(USER_ID))
                .thenReturn(Optional.of(expired));
        when(sessionRepository.save(any(PracticeSession.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PracticeSessionResponse response = service.startSession(USER_ID);

        assertEquals("ACTIVE", response.status());
        assertEquals(PracticeSession.Status.ENDED, expired.getStatus());
        assertEquals("EXPIRED", expired.getEndReason());
        ArgumentCaptor<PracticeSession> captor = ArgumentCaptor.forClass(PracticeSession.class);
        verify(sessionRepository, times(2)).save(captor.capture());
        // First the close, then the new session.
        assertEquals("EXPIRED", captor.getAllValues().get(0).getEndReason());
        assertEquals(PracticeSession.Status.ACTIVE, captor.getAllValues().get(1).getStatus());
    }

    @Test
    void requireActiveSessionRejectsAStudentWhoNeverStarted() {
        when(sessionRepository.findFirstByUser_UserIdOrderByStartedAtDescSessionIdDesc(USER_ID))
                .thenReturn(Optional.empty());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.requireActiveSession(USER_ID));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        assertTrue(error.getReason().contains("Start a practice session"));
    }

    @Test
    void requireActiveSessionRejectsAnEndedSession() {
        PracticeSession ended = session(11L, PracticeSession.Status.ENDED, LocalDateTime.now().minusMinutes(5));
        when(sessionRepository.findFirstByUser_UserIdOrderByStartedAtDescSessionIdDesc(USER_ID))
                .thenReturn(Optional.of(ended));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.requireActiveSession(USER_ID));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        assertTrue(error.getReason().contains("has ended"));
        verify(sessionRepository, never()).save(any(PracticeSession.class));
    }

    @Test
    void requireActiveSessionClosesAndRejectsAnExpiredSession() {
        PracticeSession expired = session(11L, PracticeSession.Status.ACTIVE, LocalDateTime.now().minusHours(9));
        when(sessionRepository.findFirstByUser_UserIdOrderByStartedAtDescSessionIdDesc(USER_ID))
                .thenReturn(Optional.of(expired));
        when(sessionRepository.save(any(PracticeSession.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.requireActiveSession(USER_ID));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        assertTrue(error.getReason().contains("has expired"));
        // The stale ACTIVE row must not linger as if it were still granting execution.
        assertEquals(PracticeSession.Status.ENDED, expired.getStatus());
        assertEquals("EXPIRED", expired.getEndReason());
    }

    @Test
    void requireActiveSessionRecordsActivityOnAValidSession() {
        PracticeSession live = session(11L, PracticeSession.Status.ACTIVE, LocalDateTime.now().minusMinutes(5));
        live.setLastActivityAt(LocalDateTime.now().minusMinutes(30));
        LocalDateTime before = live.getLastActivityAt();
        when(sessionRepository.findFirstByUser_UserIdOrderByStartedAtDescSessionIdDesc(USER_ID))
                .thenReturn(Optional.of(live));
        when(sessionRepository.save(any(PracticeSession.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.requireActiveSession(USER_ID);

        assertTrue(live.getLastActivityAt().isAfter(before));
        verify(sessionRepository).save(live);
    }

    @Test
    void endingClosesEveryOpenSessionAndReportsHowMany() {
        PracticeSession first = session(11L, PracticeSession.Status.ACTIVE, LocalDateTime.now().minusMinutes(5));
        PracticeSession second = session(12L, PracticeSession.Status.ACTIVE, LocalDateTime.now().minusMinutes(1));
        when(sessionRepository.findByUser_UserIdAndStatus(USER_ID, PracticeSession.Status.ACTIVE))
                .thenReturn(List.of(first, second));
        when(sessionRepository.save(any(PracticeSession.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        int closed = service.endSession(USER_ID);

        assertEquals(2, closed);
        assertEquals(PracticeSession.Status.ENDED, first.getStatus());
        assertEquals("STUDENT_EXIT", first.getEndReason());
        assertNotNull(first.getEndedAt());
        assertEquals(PracticeSession.Status.ENDED, second.getStatus());
    }

    @Test
    void endingWithNoOpenSessionIsIdempotent() {
        when(sessionRepository.findByUser_UserIdAndStatus(USER_ID, PracticeSession.Status.ACTIVE))
                .thenReturn(List.of());

        assertEquals(0, service.endSession(USER_ID));
        verify(sessionRepository, never()).save(any(PracticeSession.class));
    }

    @Test
    void theCurrentSessionReadNeverWrites() {
        PracticeSession expired = session(11L, PracticeSession.Status.ACTIVE, LocalDateTime.now().minusHours(9));
        when(sessionRepository.findFirstByUser_UserIdOrderByStartedAtDescSessionIdDesc(USER_ID))
                .thenReturn(Optional.of(expired));

        Optional<PracticeSessionResponse> current = service.currentSession(USER_ID);

        assertTrue(current.isEmpty(), "an expired session is not the current session");
        verify(sessionRepository, never()).save(any(PracticeSession.class));
    }

    private static PracticeSession session(Long id, PracticeSession.Status status, LocalDateTime startedAt) {
        return PracticeSession.builder()
                .sessionId(id)
                .status(status)
                .startedAt(startedAt)
                .lastActivityAt(startedAt)
                .build();
    }
}
