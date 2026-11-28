package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Notification;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.NotificationRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * A notification is a courtesy on top of a business change (STU-A09).
 *
 * <p>These tests pin the one property that matters most: emitting a notification can never
 * break the thing it describes. A result publication, a verdict, a code-review reply and a
 * booking confirmation all call into here from inside their own transaction, so a thrown
 * exception or a poisoned (rollback-only) transaction would turn a valid business action
 * into a 500. Everything below is best-effort by contract.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationServiceTest {

    @Mock private NotificationRepository notificationRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private NotificationService notificationService;

    @Test
    void storesANotificationForAKnownRecipient() {
        User student = new User();
        student.setUserId(42);
        when(userRepository.findById(42)).thenReturn(Optional.of(student));
        when(notificationRepository.save(any(Notification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        notificationService.notifyUser(42, "RESULT_PUBLISHED", "Result published",
                "Your result for Assessment 1 is available.", "/student/results/1");

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        Notification saved = captor.getValue();
        assertEquals(student, saved.getUser());
        assertEquals("RESULT_PUBLISHED", saved.getType());
        assertEquals("Result published", saved.getTitle());
        assertNotNull(saved.getCreatedAt());
    }

    @Test
    void aBlankTypeFallsBackToGeneral() {
        User student = new User();
        student.setUserId(42);
        when(userRepository.findById(42)).thenReturn(Optional.of(student));
        when(notificationRepository.save(any(Notification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        notificationService.notifyUser(42, "   ", "Title", "Message", null);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        assertEquals("GENERAL", captor.getValue().getType());
    }

    @Test
    void anUnknownRecipientIsASilentNoOp() {
        when(userRepository.findById(404)).thenReturn(Optional.empty());

        notificationService.notifyUser(404, "RESULT_PUBLISHED", "Title", "Message", null);

        verify(notificationRepository, never()).save(any(Notification.class));
    }

    @Test
    void aMissingRecipientIdNeverTouchesTheDatabase() {
        notificationService.notifyUser(null, "RESULT_PUBLISHED", "Title", "Message", null);

        verifyNoInteractions(userRepository, notificationRepository);
    }

    @Test
    void aBlankMessageIsIgnored() {
        notificationService.notifyUser(42, "RESULT_PUBLISHED", "Title", "   ", null);

        verifyNoInteractions(userRepository, notificationRepository);
    }

    @Test
    void aPersistenceFailureIsSwallowedSoTheBusinessChangeSurvives() {
        User student = new User();
        student.setUserId(42);
        when(userRepository.findById(42)).thenReturn(Optional.of(student));
        when(notificationRepository.save(any(Notification.class)))
                .thenThrow(new IllegalStateException("inbox table is gone"));

        // The caller (publish / verdict / booking) must not see this.
        assertDoesNotThrow(() -> notificationService.notifyUser(
                42, "BOOKING_CONFIRMED", "Booked", "Your seat is confirmed.", "/student"));
    }

    @Test
    void anOversizedTitleIsTruncatedToFitTheColumn() {
        User student = new User();
        student.setUserId(42);
        when(userRepository.findById(42)).thenReturn(Optional.of(student));
        when(notificationRepository.save(any(Notification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        notificationService.notifyUser(42, "RESULT_VERDICT", "T".repeat(500), "Message", null);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        assertEquals(200, captor.getValue().getTitle().length());
    }
}
