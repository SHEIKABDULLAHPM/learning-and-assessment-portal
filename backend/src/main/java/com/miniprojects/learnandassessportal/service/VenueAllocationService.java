package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.VenueAllocationRequest;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.Venue;
import com.miniprojects.learnandassessportal.model.VenueAllocation;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.VenueAllocationRepository;
import com.miniprojects.learnandassessportal.repository.VenueRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class VenueAllocationService {

    private final VenueAllocationRepository allocationRepository;
    private final VenueRepository venueRepository;
    private final StudentBookingRepository studentBookingRepository;

    @Transactional(readOnly = true)
    public List<VenueAllocation> listByVenue(Long venueId) {
        return allocationRepository.findByVenue_VenueIdOrderByPriorityAsc(venueId);
    }

    @Transactional(readOnly = true)
    public List<VenueAllocation> listAll() {
        return allocationRepository.findByEnabledTrueOrderByPriorityAsc();
    }

    @Transactional(readOnly = true)
    public VenueAllocation getById(Long allocationId) {
        return allocationRepository.findById(allocationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venue allocation not found"));
    }

    @Transactional
    public VenueAllocation create(VenueAllocationRequest request) {
        validateRequest(request);
        Venue venue = venueRepository.findById(request.getVenueId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venue not found"));

        // Validate allocation capacity doesn't exceed venue physical capacity
        long existingCapacity = allocationRepository.findByVenue_VenueId(request.getVenueId()).stream()
                .mapToLong(VenueAllocation::getCapacity)
                .sum();
        if (existingCapacity + request.getCapacity() > venue.getPhysicalCapacity()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    String.format("Allocation capacity (%d) would exceed venue physical capacity (%d). Current allocations use %d.",
                            request.getCapacity(), venue.getPhysicalCapacity(), existingCapacity));
        }

        VenueAllocation allocation = VenueAllocation.builder()
                .venue(venue)
                .name(request.getName().trim())
                .capacity(request.getCapacity())
                .priority(request.getPriority() != null ? request.getPriority() : 0)
                .enabled(request.getEnabled() != null ? request.getEnabled() : true)
                .build();
        return allocationRepository.save(allocation);
    }

    @Transactional
    public VenueAllocation update(Long allocationId, VenueAllocationRequest request) {
        VenueAllocation allocation = getById(allocationId);

        if (request.getName() != null) {
            allocation.setName(request.getName().trim());
        }
        if (request.getCapacity() != null) {
            if (request.getCapacity() < 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Allocation capacity must be at least 1");
            }
            // Validate capacity doesn't exceed venue physical capacity
            Venue venue = allocation.getVenue();
            long otherAllocationsCapacity = allocationRepository.findByVenue_VenueId(venue.getVenueId()).stream()
                    .filter(a -> !a.getAllocationId().equals(allocationId))
                    .mapToLong(VenueAllocation::getCapacity)
                    .sum();
            if (otherAllocationsCapacity + request.getCapacity() > venue.getPhysicalCapacity()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        String.format("Allocation capacity would exceed venue physical capacity (%d).", venue.getPhysicalCapacity()));
            }
            allocation.setCapacity(request.getCapacity());
        }
        if (request.getPriority() != null) {
            allocation.setPriority(request.getPriority());
        }
        if (request.getEnabled() != null) {
            allocation.setEnabled(request.getEnabled());
        }
        return allocationRepository.save(allocation);
    }

    @Transactional
    public void delete(Long allocationId) {
        VenueAllocation allocation = getById(allocationId);

        // Prevent deleting an allocation that has active bookings.
        // Without this guard, deleting the allocation orphans allocated_allocation_id
        // references in student_bookings and removes capacity the system may still need.
        long activeBookings = studentBookingRepository.countByAllocatedAllocationIdsAndStatusIn(
                Set.of(allocationId),
                Set.of(
                        StudentBooking.BookingStatus.BOOKED,
                        StudentBooking.BookingStatus.CONFIRMED,
                        StudentBooking.BookingStatus.CHECKED_IN,
                        StudentBooking.BookingStatus.IN_PROGRESS));
        if (activeBookings > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot delete allocation: " + activeBookings
                    + " active booking(s) reference this allocation. "
                    + "Cancel or expire the bookings first.");
        }

        allocationRepository.delete(allocation);
    }

    private void validateRequest(VenueAllocationRequest request) {
        if (request.getVenueId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Venue ID is required");
        }
        if (request.getName() == null || request.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Allocation name is required");
        }
        if (request.getCapacity() == null || request.getCapacity() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Capacity must be at least 1");
        }
    }
}
