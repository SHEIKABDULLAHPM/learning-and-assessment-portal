package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.VenueRequest;
import com.miniprojects.learnandassessportal.model.Venue;
import com.miniprojects.learnandassessportal.service.AdminAuditRecorder;
import com.miniprojects.learnandassessportal.service.VenueService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/venues")
@RequiredArgsConstructor
public class VenueController {

    private final VenueService venueService;
    private final AdminAuditRecorder adminAuditRecorder;

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public ResponseEntity<List<Venue>> listAll() {
        return ResponseEntity.ok(venueService.listAll());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{id}")
    public ResponseEntity<Venue> getById(@PathVariable Long id) {
        return ResponseEntity.ok(venueService.getById(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public ResponseEntity<Venue> create(@RequestBody VenueRequest request) {
        Venue created = venueService.create(request);
        adminAuditRecorder.record("VENUE", created.getVenueId(), "VENUE_CREATED", null,
                venueSnapshot(created));
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public ResponseEntity<Venue> update(@PathVariable Long id, @RequestBody VenueRequest request) {
        Map<String, Object> before = venueSnapshot(venueService.getById(id));
        Venue updated = venueService.update(id, request);
        adminAuditRecorder.record("VENUE", id, "VENUE_UPDATED", before, venueSnapshot(updated));
        return ResponseEntity.ok(updated);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> delete(@PathVariable Long id) {
        Map<String, Object> before = venueSnapshot(venueService.getById(id));
        venueService.delete(id);
        adminAuditRecorder.record("VENUE", id, "VENUE_DELETED", before, null,
                "Venue removed from the booking system");
        return ResponseEntity.ok(Map.of("message", "Venue deleted successfully"));
    }

    private static Map<String, Object> venueSnapshot(Venue venue) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("venueId", venue.getVenueId());
        snapshot.put("name", venue.getName());
        snapshot.put("physicalCapacity", venue.getPhysicalCapacity());
        snapshot.put("enabled", venue.getEnabled());
        return snapshot;
    }
}
