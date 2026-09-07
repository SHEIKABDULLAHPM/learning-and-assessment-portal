package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.VenueRequest;
import com.miniprojects.learnandassessportal.model.Venue;
import com.miniprojects.learnandassessportal.repository.VenueRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class VenueService {

    private final VenueRepository venueRepository;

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
