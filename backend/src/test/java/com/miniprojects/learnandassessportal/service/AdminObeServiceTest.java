package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.obe.ProgramOutcomeRequest;
import com.miniprojects.learnandassessportal.dto.obe.ProgramOutcomeResponse;
import com.miniprojects.learnandassessportal.model.BloomLevel;
import com.miniprojects.learnandassessportal.model.ProgramOutcome;
import com.miniprojects.learnandassessportal.repository.BloomLevelRepository;
import com.miniprojects.learnandassessportal.repository.CloPoMappingRepository;
import com.miniprojects.learnandassessportal.repository.ProgramOutcomeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminObeServiceTest {

    @Mock
    private ProgramOutcomeRepository programOutcomeRepository;
    @Mock
    private BloomLevelRepository bloomLevelRepository;
    @Mock
    private CloPoMappingRepository cloPoMappingRepository;
    @Mock
    private AdminAuditRecorder adminAuditRecorder;

    private AdminObeService service;

    @BeforeEach
    void setUp() {
        service = new AdminObeService(
                programOutcomeRepository, bloomLevelRepository, cloPoMappingRepository, adminAuditRecorder);
    }

    @Test
    @DisplayName("create trims input, defaults active, persists and audits")
    void createTrimsDefaultsActiveAndAudits() {
        when(programOutcomeRepository.existsByCodeIgnoreCase("PO1")).thenReturn(false);
        when(programOutcomeRepository.save(any(ProgramOutcome.class)))
                .thenAnswer(invocation -> {
                    ProgramOutcome entity = invocation.getArgument(0);
                    entity.setPoId(11L);
                    return entity;
                });

        ProgramOutcomeResponse response = service.createProgramOutcome(
                new ProgramOutcomeRequest("  PO1  ", "  Engineering  ", "  desc  ", null));

        ArgumentCaptor<ProgramOutcome> captor = ArgumentCaptor.forClass(ProgramOutcome.class);
        verify(programOutcomeRepository).save(captor.capture());
        ProgramOutcome saved = captor.getValue();
        assertThat(saved.getCode()).isEqualTo("PO1");
        assertThat(saved.getTitle()).isEqualTo("Engineering");
        assertThat(saved.getDescription()).isEqualTo("desc");
        assertThat(saved.getActive()).isTrue();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(response.poId()).isEqualTo(11L);
        assertThat(response.code()).isEqualTo("PO1");
        verify(adminAuditRecorder).record("PROGRAM_OUTCOME", 11L, "PROGRAM_OUTCOME_CREATED", null,
                java.util.Map.of("poId", 11L, "code", "PO1", "title", "Engineering", "active", true), null);
    }

    @Test
    @DisplayName("create rejects a duplicate code with 409 and writes nothing")
    void createRejectsDuplicateCode() {
        when(programOutcomeRepository.existsByCodeIgnoreCase("PO1")).thenReturn(true);

        assertThatThrownBy(() -> service.createProgramOutcome(
                new ProgramOutcomeRequest("PO1", "Engineering", null, true)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(programOutcomeRepository, never()).save(any());
        verifyNoInteractions(adminAuditRecorder);
    }

    @Test
    @DisplayName("create rejects a blank code or title with 400")
    void createRejectsBlankFields() {
        assertThatThrownBy(() -> service.createProgramOutcome(
                new ProgramOutcomeRequest("   ", "Engineering", null, true)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        assertThatThrownBy(() -> service.createProgramOutcome(
                new ProgramOutcomeRequest("PO1", "   ", null, true)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(programOutcomeRepository, never()).save(any());
        verifyNoInteractions(adminAuditRecorder);
    }

    @Test
    @DisplayName("update returns 404 for an unknown outcome")
    void updateUnknownReturns404() {
        when(programOutcomeRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateProgramOutcome(99L,
                new ProgramOutcomeRequest("PO1", "Engineering", null, true)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("update keeps the current active flag when the request omits it")
    void updateKeepsActiveWhenOmitted() {
        ProgramOutcome existing = programOutcome(11L, "PO1", "Engineering", false);
        when(programOutcomeRepository.findById(11L)).thenReturn(Optional.of(existing));
        when(programOutcomeRepository.existsByCodeIgnoreCaseAndPoIdNot("PO2", 11L)).thenReturn(false);
        when(programOutcomeRepository.save(any(ProgramOutcome.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ProgramOutcomeResponse response = service.updateProgramOutcome(11L,
                new ProgramOutcomeRequest("PO2", "New title", null, null));

        assertThat(response.code()).isEqualTo("PO2");
        assertThat(response.title()).isEqualTo("New title");
        assertThat(response.active()).isFalse();
        verify(adminAuditRecorder).record(anyString(), any(), anyString(), any(), any(), any());
    }

    @Test
    @DisplayName("update rejects a code already used by another outcome")
    void updateRejectsDuplicateCode() {
        when(programOutcomeRepository.findById(11L))
                .thenReturn(Optional.of(programOutcome(11L, "PO1", "Engineering", true)));
        when(programOutcomeRepository.existsByCodeIgnoreCaseAndPoIdNot("PO9", 11L)).thenReturn(true);

        assertThatThrownBy(() -> service.updateProgramOutcome(11L,
                new ProgramOutcomeRequest("PO9", "Engineering", null, true)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(programOutcomeRepository, never()).save(any());
        verifyNoInteractions(adminAuditRecorder);
    }

    @Test
    @DisplayName("delete is refused while a CLO still maps to the outcome")
    void deleteRefusedWhenMapped() {
        when(programOutcomeRepository.findById(11L))
                .thenReturn(Optional.of(programOutcome(11L, "PO1", "Engineering", true)));
        when(cloPoMappingRepository.countByPoId(11L)).thenReturn(3L);

        assertThatThrownBy(() -> service.deleteProgramOutcome(11L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("3 course learning outcome")
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(programOutcomeRepository, never()).delete(any());
        verifyNoInteractions(adminAuditRecorder);
    }

    @Test
    @DisplayName("delete succeeds and audits when no mapping references the outcome")
    void deleteSucceedsWhenUnmapped() {
        ProgramOutcome existing = programOutcome(11L, "PO1", "Engineering", true);
        when(programOutcomeRepository.findById(11L)).thenReturn(Optional.of(existing));
        when(cloPoMappingRepository.countByPoId(11L)).thenReturn(0L);

        service.deleteProgramOutcome(11L);

        verify(programOutcomeRepository).delete(existing);
        verify(adminAuditRecorder).record("PROGRAM_OUTCOME", 11L, "PROGRAM_OUTCOME_DELETED",
                java.util.Map.of("poId", 11L, "code", "PO1", "title", "Engineering", "active", true),
                null, null);
    }

    @Test
    @DisplayName("list returns every row including inactive ones for management")
    void listIncludesInactiveRows() {
        when(programOutcomeRepository.findAllByOrderByPoIdAsc()).thenReturn(List.of(
                programOutcome(11L, "PO1", "Active", true),
                programOutcome(12L, "PO2", "Retired", false)));
        when(bloomLevelRepository.findAllByOrderByLevelOrderAsc()).thenReturn(List.of(
                bloom(21L, 1, "REMEMBER", "Remember", true)));

        assertThat(service.listProgramOutcomes()).extracting("poId", "active")
                .containsExactly(org.assertj.core.groups.Tuple.tuple(11L, true),
                        org.assertj.core.groups.Tuple.tuple(12L, false));
        assertThat(service.listBloomLevels()).extracting("bloomId").containsExactly(21L);
    }

    private static ProgramOutcome programOutcome(Long id, String code, String title, boolean active) {
        ProgramOutcome entity = new ProgramOutcome();
        entity.setPoId(id);
        entity.setCode(code);
        entity.setTitle(title);
        entity.setDescription(title + " description");
        entity.setActive(active);
        return entity;
    }

    private static BloomLevel bloom(Long id, int order, String code, String name, boolean active) {
        BloomLevel entity = new BloomLevel();
        entity.setBloomId(id);
        entity.setLevelOrder(order);
        entity.setCode(code);
        entity.setName(name);
        entity.setActive(active);
        return entity;
    }
}
