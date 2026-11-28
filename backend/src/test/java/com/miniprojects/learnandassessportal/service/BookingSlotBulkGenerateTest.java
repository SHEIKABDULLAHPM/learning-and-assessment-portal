package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.AllocationSchedule;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.Venue;
import com.miniprojects.learnandassessportal.model.VenueAllocation;
import com.miniprojects.learnandassessportal.repository.AllocationEligibilityRepository;
import com.miniprojects.learnandassessportal.repository.AllocationScheduleRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotAllocationRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotEligibilityRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingSlotBulkGenerateTest {

    @Mock
    private AllocationScheduleRepository scheduleRepository;

    @Mock
    private BookingSlotRepository slotRepository;

    @Mock
    private BookingSlotAllocationRepository slotAllocationRepository;

    @Mock
    private BookingSlotEligibilityRepository slotEligibilityRepository;

    @Mock
    private AllocationEligibilityRepository allocationEligibilityRepository;

    @InjectMocks
    private BookingSlotGenerator slotGenerator;

    private VenueAllocation allocation;
    private AllocationSchedule schedule;
    private LocalDate futureDate;

    @BeforeEach
    void setUp() {
        futureDate = LocalDate.now().plusDays(5);

        Venue venue = Venue.builder()
                .venueId(1L)
                .name("Lab 1")
                .physicalCapacity(50)
                .build();

        allocation = VenueAllocation.builder()
                .allocationId(10L)
                .venue(venue)
                .capacity(30)
                .priority(1)
                .enabled(true)
                .build();

        schedule = AllocationSchedule.builder()
                .scheduleId(100L)
                .allocation(allocation)
                .slotDurationMinutes(60)
                .slotIntervalMinutes(0)
                .dailyStartTime(LocalTime.of(10, 0))
                .dailyEndTime(LocalTime.of(12, 0))
                .startDate(futureDate)
                .endDate(futureDate)
                .bookingOpensAt(futureDate.atTime(8, 0))
                .enabled(true)
                .build();
    }

    @Test
    void bulkGenerateWithCustomBookingAvailabilityAppliesCustomOpensAtAndClosesAt() {
        when(scheduleRepository.findByEnabledTrue()).thenReturn(List.of(schedule));
        when(slotRepository.findByStartDateTimeAndEndDateTimeAndDurationMinutes(any(), any(), anyInt()))
                .thenReturn(Optional.empty());
        when(slotRepository.save(any(BookingSlot.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(allocationEligibilityRepository.findByAllocation_AllocationId(10L)).thenReturn(Collections.emptyList());

        LocalDateTime customOpensAt = futureDate.atTime(7, 30);
        LocalDateTime customClosesAt = futureDate.atTime(9, 30);

        BookingSlotGenerator.GenerationResult result = slotGenerator.generateAllSlotsDetailed(
                List.of(futureDate), customOpensAt, customClosesAt);

        assertTrue(result.getTotalGenerated() > 0, "Slots should have been generated");

        ArgumentCaptor<BookingSlot> slotCaptor = ArgumentCaptor.forClass(BookingSlot.class);
        verify(slotRepository, atLeastOnce()).save(slotCaptor.capture());

        for (BookingSlot saved : slotCaptor.getAllValues()) {
            assertEquals(customOpensAt, saved.getOpensAt(), "Saved slot should use custom opensAt");
            assertEquals(customClosesAt, saved.getClosesAt(), "Saved slot should use custom closesAt");
        }
    }

    @Test
    void bulkGenerateWithScheduleDefaultAvailabilityWhenCustomNull() {
        when(scheduleRepository.findByEnabledTrue()).thenReturn(List.of(schedule));
        when(slotRepository.findByStartDateTimeAndEndDateTimeAndDurationMinutes(any(), any(), anyInt()))
                .thenReturn(Optional.empty());
        when(slotRepository.save(any(BookingSlot.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(allocationEligibilityRepository.findByAllocation_AllocationId(10L)).thenReturn(Collections.emptyList());

        BookingSlotGenerator.GenerationResult result = slotGenerator.generateAllSlotsDetailed(
                List.of(futureDate), null, null);

        assertTrue(result.getTotalGenerated() > 0, "Slots should have been generated");

        ArgumentCaptor<BookingSlot> slotCaptor = ArgumentCaptor.forClass(BookingSlot.class);
        verify(slotRepository, atLeastOnce()).save(slotCaptor.capture());

        for (BookingSlot saved : slotCaptor.getAllValues()) {
            assertEquals(schedule.getBookingOpensAt(), saved.getOpensAt(), "Saved slot should use schedule opensAt");
            assertEquals(null, saved.getClosesAt(), "Saved slot should have null closesAt by default");
        }
    }

    @Test
    void bulkGenerateSkipsSlotIfOpensAtNotBeforeStartDateTime() {
        when(scheduleRepository.findByEnabledTrue()).thenReturn(List.of(schedule));

        // Setting customOpensAt to 11:30 will be after 10:00 (first slot) and at/after 11:00 (second slot)
        LocalDateTime customOpensAt = futureDate.atTime(11, 30);

        BookingSlotGenerator.GenerationResult result = slotGenerator.generateAllSlotsDetailed(
                List.of(futureDate), customOpensAt, null);

        assertEquals(0, result.getTotalGenerated(), "No slots should be generated if opensAt >= slot start");
        assertTrue(result.getTotalSkipped() > 0, "Slots should be marked skipped");
        assertTrue(result.getWarnings().stream().anyMatch(w -> w.contains("Open At")), "Warning should mention Open At");
    }
}

