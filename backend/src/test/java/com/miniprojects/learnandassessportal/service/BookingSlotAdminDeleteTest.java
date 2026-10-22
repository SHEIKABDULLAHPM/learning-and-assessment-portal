package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.repository.BookingSlotAllocationRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotEligibilityRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Admin booking-slot deletion (issue 4 of the six-issue pass).
 *
 * <p>Pins the four behaviours the live fixture proved broken:</p>
 * <ul>
 *   <li>the 409 guard reads the REAL booking rows, never the possibly-stale
 *       {@code bookedCount} — a stale counter used to let the DELETE reach the
 *       NO ACTION FK and fail as a raw 500;</li>
 *   <li>the whole subtree is deleted with bulk JPQL (no entity hydration), because a
 *       managed {@code BookingSlot} orphaned by a bulk delete throws
 *       {@code TransientObjectException} at the final flush;</li>
 *   <li>an expired slot's stale bookings go with it, and</li>
 *   <li>each affected student's level is reconciled POST-COMMIT, so a progression
 *       hiccup can never turn a successful delete into a 500 — and a failed delete
 *       can never leave {@code ELIGIBLE} behind for a seat that still exists.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BookingSlotAdminDeleteTest {

    @Mock private BookingSlotRepository slotRepository;
    @Mock private BookingSlotEligibilityRepository eligibilityRepository;
    @Mock private BookingSlotAllocationRepository allocationRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private LevelProgressionService levelProgressionService;
    @Mock private org.springframework.beans.factory.ObjectProvider<TransactionTemplate> transactionTemplateProvider;
    @Mock private PlatformTransactionManager transactionManager;

    @InjectMocks private BookingSlotAdminService service;

    @BeforeEach
    void wireTransactionTemplate() {
        TransactionTemplate template = mock(TransactionTemplate.class);
        lenient().when(template.getTransactionManager()).thenReturn(transactionManager);
        lenient().when(transactionTemplateProvider.getObject()).thenReturn(template);
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        lenient().doAnswer(inv -> null).when(transactionManager).commit(any(TransactionStatus.class));
    }

    /** Scalar shape of {@code BookingSlotRepository.findSlotFacts}. */
    private List<Object[]> slotFacts(BookingSlot.SlotStatus status, LocalDateTime end) {
        return java.util.Arrays.<Object[]>asList(new Object[]{status, end});
    }

    /** Scalar shape of {@code StudentBookingRepository.findSlotBookingFacts}. */
    private List<Object[]> bookingFacts(StudentBooking.BookingStatus status,
                                        Integer studentId, Long levelId) {
        return java.util.Arrays.<Object[]>asList(new Object[]{status, studentId, levelId});
    }

    @Test
    void deleteExpiredSlotRemovesItsBookingsAndReconcilesEachStudentsLevel() {
        when(slotRepository.findSlotFacts(9117L))
                .thenReturn(slotFacts(BookingSlot.SlotStatus.EXPIRED, LocalDateTime.now().minusHours(4)));
        when(studentBookingRepository.findSlotBookingFacts(9117L)).thenReturn(List.of(
                new Object[]{StudentBooking.BookingStatus.EXPIRED, 7211, 11090L},
                new Object[]{StudentBooking.BookingStatus.CANCELLED, 7212, null}));

        service.deleteSlot(9117L);

        verify(studentBookingRepository).deleteBySlot_SlotId(9117L);
        verify(eligibilityRepository).deleteBySlotIdBulk(9117L);
        verify(allocationRepository).deleteBySlotIdBulk(9117L);
        verify(slotRepository).deleteSlotByIdBulk(9117L);
        // Both seats are reconciled — including the level-less one, which must be
        // skipped rather than NPE.
        verify(levelProgressionService).reconcileBookedAssessmentStatus(7211, 11090L);
        verify(levelProgressionService, never()).reconcileBookedAssessmentStatus(eq(7212), anyLong());
    }

    @Test
    void deleteNonExpiredSlotWithActiveBookingIsRefusedAndTouchesNothing() {
        when(slotRepository.findSlotFacts(55L))
                .thenReturn(slotFacts(BookingSlot.SlotStatus.ACTIVE, LocalDateTime.now().plusHours(3)));
        when(studentBookingRepository.findSlotBookingFacts(55L))
                .thenReturn(bookingFacts(StudentBooking.BookingStatus.BOOKED, 7211, 11090L));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.deleteSlot(55L));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(slotRepository, never()).deleteSlotByIdBulk(anyLong());
        verify(studentBookingRepository, never()).deleteBySlot_SlotId(anyLong());
        verify(levelProgressionService, never()).reconcileBookedAssessmentStatus(any(), any());
    }

    /**
     * The stale-counter edge: {@code bookedCount} says 0 while a stale booking row
     * still references the slot. Deciding on the counter alone let the DELETE reach
     * the FK and fail as a 500 — the real rows must drive both the guard and the
     * cleanup.
     */
    @Test
    void deleteDecidesOnRealBookingRowsNotThePossiblyStaleCounter() {
        when(slotRepository.findSlotFacts(77L))
                .thenReturn(slotFacts(BookingSlot.SlotStatus.ACTIVE, LocalDateTime.now().plusHours(3)));
        when(studentBookingRepository.findSlotBookingFacts(77L))
                .thenReturn(bookingFacts(StudentBooking.BookingStatus.EXPIRED, 7211, 11090L));

        service.deleteSlot(77L);

        verify(studentBookingRepository).deleteBySlot_SlotId(77L);
        verify(slotRepository).deleteSlotByIdBulk(77L);
        verify(levelProgressionService).reconcileBookedAssessmentStatus(7211, 11090L);
    }

    @Test
    void deleteOfAnEmptySlotIsAStraightDeleteWithNoReconcile() {
        when(slotRepository.findSlotFacts(88L))
                .thenReturn(slotFacts(BookingSlot.SlotStatus.EXPIRED, LocalDateTime.now().minusHours(6)));
        when(studentBookingRepository.findSlotBookingFacts(88L)).thenReturn(java.util.Collections.emptyList());

        service.deleteSlot(88L);

        verify(slotRepository).deleteSlotByIdBulk(88L);
        verify(studentBookingRepository, never()).deleteBySlot_SlotId(anyLong());
        verify(levelProgressionService, never()).reconcileBookedAssessmentStatus(any(), any());
    }

    @Test
    void deleteOfAMissingSlotIsA404() {
        when(slotRepository.findSlotFacts(404L)).thenReturn(java.util.Collections.emptyList());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.deleteSlot(404L));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(slotRepository, never()).deleteSlotByIdBulk(anyLong());
    }

    @Test
    void reconcileRunsInItsOwnTransaction() {
        when(slotRepository.findSlotFacts(99L))
                .thenReturn(slotFacts(BookingSlot.SlotStatus.EXPIRED, LocalDateTime.now().minusHours(2)));
        when(studentBookingRepository.findSlotBookingFacts(99L))
                .thenReturn(bookingFacts(StudentBooking.BookingStatus.EXPIRED, 7211, 11090L));

        service.deleteSlot(99L);

        verify(slotRepository).deleteSlotByIdBulk(99L);
        verify(levelProgressionService).reconcileBookedAssessmentStatus(7211, 11090L);
        // The reconcile opened (and committed) a transaction of its own —
        // PROPAGATION_REQUIRES_NEW — so a progression failure can never mark the
        // deleting transaction rollback-only. (One transaction only: the service's
        // own @Transactional is not proxied in this unit test, and without an active
        // synchronization the after-commit hook runs the reconcile immediately.)
        verify(transactionManager).getTransaction(any());
        verify(transactionManager).commit(any(TransactionStatus.class));
    }

    @Test
    void aFailingReconcileNeverRollsBackASuccessfulDelete() {
        when(slotRepository.findSlotFacts(100L))
                .thenReturn(slotFacts(BookingSlot.SlotStatus.EXPIRED, LocalDateTime.now().minusHours(2)));
        when(studentBookingRepository.findSlotBookingFacts(100L))
                .thenReturn(bookingFacts(StudentBooking.BookingStatus.EXPIRED, 7211, 11090L));
        when(levelProgressionService.reconcileBookedAssessmentStatus(7211, 11090L))
                .thenThrow(new IllegalStateException("progression store unavailable"));

        // The delete is the operation the admin asked for; a best-effort reconcile
        // failure is logged, never propagated.
        service.deleteSlot(100L);

        verify(slotRepository).deleteSlotByIdBulk(100L);
        verify(studentBookingRepository).deleteBySlot_SlotId(100L);
    }
}
