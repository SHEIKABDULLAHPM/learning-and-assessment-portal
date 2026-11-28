package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.obe.BloomLevelResponse;
import com.miniprojects.learnandassessportal.dto.obe.ProgramOutcomeRequest;
import com.miniprojects.learnandassessportal.dto.obe.ProgramOutcomeResponse;
import com.miniprojects.learnandassessportal.model.BloomLevel;
import com.miniprojects.learnandassessportal.model.ProgramOutcome;
import com.miniprojects.learnandassessportal.repository.BloomLevelRepository;
import com.miniprojects.learnandassessportal.repository.CloPoMappingRepository;
import com.miniprojects.learnandassessportal.repository.ProgramOutcomeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Phase 3 Admin OBE administration: program-outcome CRUD and the read-only Bloom
 * reference list.
 *
 * <p>Reads intentionally include inactive rows because this is the management
 * surface — an admin must be able to see and re-activate a retired PO. The
 * course-facing reads in {@link CourseObeReadService} filter to active rows
 * only.</p>
 *
 * <p>Deleting a PO is refused while any CLO still maps to it. The V095 foreign
 * key is {@code ON DELETE CASCADE}, so an unguarded delete would silently drop
 * those mappings; the counted 409 keeps the outcome taxonomy intact.</p>
 */
@Service
@RequiredArgsConstructor
public class AdminObeService {

    private final ProgramOutcomeRepository programOutcomeRepository;
    private final BloomLevelRepository bloomLevelRepository;
    private final CloPoMappingRepository cloPoMappingRepository;
    private final AdminAuditRecorder adminAuditRecorder;

    @Transactional(readOnly = true)
    public List<ProgramOutcomeResponse> listProgramOutcomes() {
        return programOutcomeRepository.findAllByOrderByPoIdAsc().stream()
                .map(AdminObeService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BloomLevelResponse> listBloomLevels() {
        return bloomLevelRepository.findAllByOrderByLevelOrderAsc().stream()
                .map(AdminObeService::toResponse)
                .toList();
    }

    @Transactional
    public ProgramOutcomeResponse createProgramOutcome(ProgramOutcomeRequest request) {
        String code = requireCode(request == null ? null : request.code());
        String title = requireTitle(request.title());
        if (programOutcomeRepository.existsByCodeIgnoreCase(code)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A program outcome with code " + code + " already exists");
        }
        LocalDateTime now = LocalDateTime.now();
        ProgramOutcome saved = programOutcomeRepository.save(ProgramOutcome.builder()
                .code(code)
                .title(title)
                .description(trimToNull(request.description()))
                .active(request.active() == null ? Boolean.TRUE : request.active())
                .createdAt(now)
                .updatedAt(now)
                .build());
        adminAuditRecorder.record("PROGRAM_OUTCOME", saved.getPoId(), "PROGRAM_OUTCOME_CREATED",
                null, snapshot(saved), null);
        return toResponse(saved);
    }

    @Transactional
    public ProgramOutcomeResponse updateProgramOutcome(Long poId, ProgramOutcomeRequest request) {
        ProgramOutcome outcome = programOutcomeRepository.findById(poId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Program outcome not found"));
        String code = requireCode(request == null ? null : request.code());
        String title = requireTitle(request.title());
        if (programOutcomeRepository.existsByCodeIgnoreCaseAndPoIdNot(code, poId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A program outcome with code " + code + " already exists");
        }
        Map<String, Object> before = snapshot(outcome);
        outcome.setCode(code);
        outcome.setTitle(title);
        outcome.setDescription(trimToNull(request.description()));
        if (request.active() != null) {
            outcome.setActive(request.active());
        }
        outcome.setUpdatedAt(LocalDateTime.now());
        ProgramOutcome saved = programOutcomeRepository.save(outcome);
        adminAuditRecorder.record("PROGRAM_OUTCOME", poId, "PROGRAM_OUTCOME_UPDATED",
                before, snapshot(saved), null);
        return toResponse(saved);
    }

    @Transactional
    public void deleteProgramOutcome(Long poId) {
        ProgramOutcome outcome = programOutcomeRepository.findById(poId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Program outcome not found"));
        long mappings = cloPoMappingRepository.countByPoId(poId);
        if (mappings > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This program outcome is still mapped to " + mappings
                            + " course learning outcome(s). Remove those mappings first.");
        }
        Map<String, Object> before = snapshot(outcome);
        programOutcomeRepository.delete(outcome);
        adminAuditRecorder.record("PROGRAM_OUTCOME", poId, "PROGRAM_OUTCOME_DELETED", before, null, null);
    }

    private static String requireCode(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "code is required");
        }
        if (value.length() > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "code must be at most 50 characters");
        }
        return value;
    }

    private static String requireTitle(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "title is required");
        }
        if (value.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "title must be at most 255 characters");
        }
        return value;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static Map<String, Object> snapshot(ProgramOutcome outcome) {
        return Map.of(
                "poId", outcome.getPoId(),
                "code", outcome.getCode(),
                "title", outcome.getTitle(),
                "active", Boolean.TRUE.equals(outcome.getActive())
        );
    }

    private static ProgramOutcomeResponse toResponse(ProgramOutcome entity) {
        return new ProgramOutcomeResponse(
                entity.getPoId(), entity.getCode(), entity.getTitle(),
                entity.getDescription(), entity.getActive());
    }

    private static BloomLevelResponse toResponse(BloomLevel entity) {
        return new BloomLevelResponse(
                entity.getBloomId(), entity.getLevelOrder(), entity.getCode(),
                entity.getName(), entity.getDescription(), entity.getActive());
    }
}
