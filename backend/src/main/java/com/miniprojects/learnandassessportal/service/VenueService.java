package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.VenueRequest;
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
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class VenueService {

    private final VenueRepository venueRepository;
    private final VenueAllocationRepository venueAllocationRepository;
    private final StudentBookingRepository studentBookingRepository;

    @Transactional(readOnly = true)
    public List<Venue> listAll() {
        return venueRepository.findAllByOrderByPriorityAsc();
    }

    @Transactional(readOnly = true)
    public List<Venue> listEnabled() {
        return venueRepository.findByEnabledTrueOrderByPriorityAsc();
    }

    @Transactional(readOnly = true)
    public Venue getById(Long venueId) {
        return venueRepository.findById(venueId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venue not found"));
    }

    @Transactional
    public Venue create(VenueRequest request) {
        validateRequest(request);
        if (venueRepository.existsByNameIgnoreCase(request.getName().trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A venue with this name already exists");
        }
        Venue venue = Venue.builder()
                .name(request.getName().trim())
                .physicalCapacity(request.getPhysicalCapacity())
                .priority(request.getPriority() != null ? request.getPriority() : 0)
                .enabled(request.getEnabled() != null ? request.getEnabled() : true)
                .build();
        return venueRepository.save(venue);
    }

    @Transactional
    public Venue update(Long venueId, VenueRequest request) {
        Venue venue = getById(venueId);
        if (request.getName() != null) {
            venue.setName(request.getName().trim());
        }
        if (request.getPhysicalCapacity() != null) {
            if (request.getPhysicalCapacity() < 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Physical capacity must be at least 1");
            }
            // Prevent reducing physical capacity below the sum of existing allocation capacities.
            // Without this guard, reducing venue capacity while allocations remain creates a
            // configuration where the venue can hold more students than its physical capacity.
            long existingAllocationCapacity = venueAllocationRepository
                    .findByVenue_VenueId(venueId).stream()
                    .filter(a -> Boolean.TRUE.equals(a.getEnabled()))
                    .mapToLong(a -> a.getCapacity() != null ? a.getCapacity() : 0)
                    .sum();
            if (request.getPhysicalCapacity() < existingAllocationCapacity) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        String.format("Physical capacity (%d) cannot be less than the sum of active allocation capacities (%d). "
                                + "Reduce or remove allocations first.",
                                request.getPhysicalCapacity(), existingAllocationCapacity));
            }
            venue.setPhysicalCapacity(request.getPhysicalCapacity());
        }
        if (request.getPriority() != null) {
            venue.setPriority(request.getPriority());
        }
        if (request.getEnabled() != null) {
            venue.setEnabled(request.getEnabled());
        }
        return venueRepository.save(venue);
    }

    @Transactional
    public void delete(Long venueId) {
        Venue venue = getById(venueId);

        // Prevent deleting a venue whose allocations have active bookings.
        List<VenueAllocation> allocations = venueAllocationRepository.findByVenue_VenueId(venueId);
        if (!allocations.isEmpty()) {
            Set<Long> allocationIds = allocations.stream()
                    .map(VenueAllocation::getAllocationId)
                    .collect(Collectors.toSet());
            long activeBookings = studentBookingRepository.countByAllocatedAllocationIdsAndStatusIn(
                    allocationIds, Set.of(
                            StudentBooking.BookingStatus.BOOKED,
                            StudentBooking.BookingStatus.CONFIRMED,
                            StudentBooking.BookingStatus.CHECKED_IN,
                            StudentBooking.BookingStatus.IN_PROGRESS));
            if (activeBookings > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Cannot delete venue: " + activeBookings
                        + " active booking(s) reference allocations in this venue. "
                        + "Cancel or expire the bookings first.");
            }
        }

        venueRepository.delete(venue);
    }

    private void validateRequest(VenueRequest request) {
        if (request.getName() == null || request.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Venue name is required");
        }
        if (request.getPhysicalCapacity() == null || request.getPhysicalCapacity() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Physical capacity must be at least 1");
        }
    }
}
