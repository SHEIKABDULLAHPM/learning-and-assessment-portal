package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.obe.CloPoMappingEntry;
import com.miniprojects.learnandassessportal.dto.obe.CloPoMappingResponse;
import com.miniprojects.learnandassessportal.dto.obe.CloPoMappingSetRequest;
import com.miniprojects.learnandassessportal.dto.obe.CourseLearningOutcomeRequest;
import com.miniprojects.learnandassessportal.dto.obe.CourseLearningOutcomeResponse;
import com.miniprojects.learnandassessportal.dto.obe.CourseTopicRequest;
import com.miniprojects.learnandassessportal.dto.obe.CourseTopicResponse;
import com.miniprojects.learnandassessportal.dto.obe.LearningObjectiveCloMappingResponse;
import com.miniprojects.learnandassessportal.dto.obe.LearningObjectiveRequest;
import com.miniprojects.learnandassessportal.dto.obe.LearningObjectiveResponse;
import com.miniprojects.learnandassessportal.dto.obe.ObjectiveCloMappingSetRequest;
import com.miniprojects.learnandassessportal.model.BloomLevel;
import com.miniprojects.learnandassessportal.model.CloPoMapping;
import com.miniprojects.learnandassessportal.model.CourseLearningOutcome;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.CourseTopic;
import com.miniprojects.learnandassessportal.model.LearningObjective;
import com.miniprojects.learnandassessportal.model.LearningObjectiveCloMapping;
import com.miniprojects.learnandassessportal.model.ProgramOutcome;
import com.miniprojects.learnandassessportal.repository.BloomLevelRepository;
import com.miniprojects.learnandassessportal.repository.CloPoMappingRepository;
import com.miniprojects.learnandassessportal.repository.CourseLearningOutcomeRepository;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.CourseTopicRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveCloMappingRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveRepository;
import com.miniprojects.learnandassessportal.repository.ProgramOutcomeRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CourseObeManagementServiceTest {

    private static final Integer COURSE_ID = 20;
    private static final String OWNER = "owner@example.com";

    @Mock
    private AuthorizationPolicyService authorizationPolicyService;
    @Mock
    private CourseObeReadService courseObeReadService;
    @Mock
    private CourseLevelRepository courseLevelRepository;
    @Mock
    private CourseTopicRepository courseTopicRepository;
    @Mock
    private CourseLearningOutcomeRepository courseLearningOutcomeRepository;
    @Mock
    private LearningObjectiveRepository learningObjectiveRepository;
    @Mock
    private ProgramOutcomeRepository programOutcomeRepository;
    @Mock
    private BloomLevelRepository bloomLevelRepository;
    @Mock
    private CloPoMappingRepository cloPoMappingRepository;
    @Mock
    private LearningObjectiveCloMappingRepository learningObjectiveCloMappingRepository;
    @Mock
    private AdminAuditRecorder adminAuditRecorder;

    private CourseObeManagementService service;

    @BeforeEach
    void setUp() {
        service = new CourseObeManagementService(
                authorizationPolicyService, courseObeReadService, courseLevelRepository,
                courseTopicRepository, courseLearningOutcomeRepository, learningObjectiveRepository,
                programOutcomeRepository, bloomLevelRepository, cloPoMappingRepository,
                learningObjectiveCloMappingRepository, adminAuditRecorder);
    }

    // ── Ownership ────────────────────────────────────────────────────────────

    @Test
    @DisplayName("a non-owner is refused before anything is read or written")
    void nonOwnerIsRefusedBeforeAnyWrite() {
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not own this course"))
                .when(authorizationPolicyService).assertCourseOwner(COURSE_ID, "other@example.com");

        assertThatThrownBy(() -> service.createTopic(COURSE_ID,
                new CourseTopicRequest("Topic", null, null, null, null), "other@example.com"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        verifyNoInteractions(courseTopicRepository, adminAuditRecorder);
    }

    // ── Topics ───────────────────────────────────────────────────────────────

    @Test
    @DisplayName("createTopic trims input, defaults active and orders after the last topic")
    void createTopicTrimsDefaultsActiveAndOrders() {
        CourseTopic existing = topic(101L, COURSE_ID, "Existing", 4, true);
        when(courseTopicRepository.findByCourseIdOrderByTopicIdAsc(COURSE_ID)).thenReturn(List.of(existing));
        when(courseTopicRepository.save(any(CourseTopic.class))).thenAnswer(invocation -> {
            CourseTopic entity = invocation.getArgument(0);
            entity.setTopicId(102L);
            return entity;
        });

        CourseTopicResponse response = service.createTopic(COURSE_ID,
                new CourseTopicRequest("  New topic  ", "  desc  ", null, null, null), OWNER);

        ArgumentCaptor<CourseTopic> captor = ArgumentCaptor.forClass(CourseTopic.class);
        verify(courseTopicRepository).save(captor.capture());
        CourseTopic saved = captor.getValue();
        assertThat(saved.getCourseId()).isEqualTo(COURSE_ID);
        assertThat(saved.getName()).isEqualTo("New topic");
        assertThat(saved.getDescription()).isEqualTo("desc");
        assertThat(saved.getDisplayOrder()).isEqualTo(5);
        assertThat(saved.getActive()).isTrue();
        assertThat(response.topicId()).isEqualTo(102L);
        verify(adminAuditRecorder).record(eq("COURSE_TOPIC"), eq(102L), eq("COURSE_TOPIC_CREATED"),
                eq(null), any(), eq("Course " + COURSE_ID));
    }

    @Test
    @DisplayName("createTopic rejects a level that belongs to another course")
    void createTopicRejectsForeignLevel() {
        when(courseLevelRepository.findByLevelIdAndCourse_CourseId(77L, COURSE_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createTopic(COURSE_ID,
                new CourseTopicRequest("Topic", null, 77L, null, null), OWNER))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("does not belong to this course")
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(courseTopicRepository, never()).save(any());
        verifyNoInteractions(adminAuditRecorder);
    }

    @Test
    @DisplayName("createTopic accepts a level from the same course")
    void createTopicAcceptsOwnLevel() {
        when(courseLevelRepository.findByLevelIdAndCourse_CourseId(77L, COURSE_ID))
                .thenReturn(Optional.of(new CourseLevel()));
        when(courseTopicRepository.findByCourseIdOrderByTopicIdAsc(COURSE_ID)).thenReturn(List.of());
        when(courseTopicRepository.save(any(CourseTopic.class))).thenAnswer(invocation -> {
            CourseTopic entity = invocation.getArgument(0);
            entity.setTopicId(103L);
            return entity;
        });

        CourseTopicResponse response = service.createTopic(COURSE_ID,
                new CourseTopicRequest("Topic", null, 77L, 2, true), OWNER);

        assertThat(response.levelId()).isEqualTo(77L);
        assertThat(response.displayOrder()).isEqualTo(2);
    }

    @Test
    @DisplayName("deleteTopic is refused while an objective still references it")
    void deleteTopicRefusedWhenReferenced() {
        when(courseTopicRepository.findByTopicIdAndCourseId(101L, COURSE_ID))
                .thenReturn(Optional.of(topic(101L, COURSE_ID, "Topic", 1, true)));
        when(learningObjectiveRepository.countByTopicId(101L)).thenReturn(2L);

        assertThatThrownBy(() -> service.deleteTopic(COURSE_ID, 101L, OWNER))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("2 learning objective")
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(courseTopicRepository, never()).delete(any());
        verifyNoInteractions(adminAuditRecorder);
    }

    @Test
    @DisplayName("a topic id from another course reads as 404")
    void topicFromAnotherCourseIsNotFound() {
        when(courseTopicRepository.findByTopicIdAndCourseId(101L, COURSE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteTopic(COURSE_ID, 101L, OWNER))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ── Course learning outcomes ─────────────────────────────────────────────

    @Test
    @DisplayName("createClo rejects a duplicate code inside the course with 409 and writes nothing")
    void createCloRejectsDuplicateCode() {
        when(courseLearningOutcomeRepository.existsByCourseIdAndCodeIgnoreCase(COURSE_ID, "CLO1"))
                .thenReturn(true);

        assertThatThrownBy(() -> service.createClo(COURSE_ID,
                new CourseLearningOutcomeRequest("CLO1", "Outcome", null, true), OWNER))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(courseLearningOutcomeRepository, never()).save(any());
        verifyNoInteractions(adminAuditRecorder);
    }

    @Test
    @DisplayName("createClo persists a trimmed, active outcome and audits it")
    void createCloPersistsAndAudits() {
        when(courseLearningOutcomeRepository.existsByCourseIdAndCodeIgnoreCase(COURSE_ID, "CLO1"))
                .thenReturn(false);
        when(courseLearningOutcomeRepository.save(any(CourseLearningOutcome.class)))
                .thenAnswer(invocation -> {
                    CourseLearningOutcome entity = invocation.getArgument(0);
                    entity.setCloId(501L);
                    return entity;
                });

        CourseLearningOutcomeResponse response = service.createClo(COURSE_ID,
                new CourseLearningOutcomeRequest("  CLO1 ", "  Outcome ", "  d ", null), OWNER);

        assertThat(response.cloId()).isEqualTo(501L);
        assertThat(response.code()).isEqualTo("CLO1");
        assertThat(response.title()).isEqualTo("Outcome");
        assertThat(response.active()).isTrue();
        verify(adminAuditRecorder).record(eq("COURSE_CLO"), eq(501L), eq("COURSE_CLO_CREATED"),
                eq(null), any(), eq("Course " + COURSE_ID));
    }

    // ── Learning objectives ──────────────────────────────────────────────────

    @Test
    @DisplayName("createObjective rejects an inactive Bloom level with 400 and writes nothing")
    void createObjectiveRejectsInactiveBloom() {
        when(bloomLevelRepository.findById(31L)).thenReturn(Optional.of(bloom(31L, false)));

        assertThatThrownBy(() -> service.createObjective(COURSE_ID,
                new LearningObjectiveRequest(null, "Objective", null, null, 31L, true), OWNER))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("inactive")
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(learningObjectiveRepository, never()).save(any());
        verifyNoInteractions(adminAuditRecorder);
    }

    @Test
    @DisplayName("createObjective rejects a topic from another course")
    void createObjectiveRejectsForeignTopic() {
        when(courseTopicRepository.findByTopicIdAndCourseId(999L, COURSE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createObjective(COURSE_ID,
                new LearningObjectiveRequest(null, "Objective", null, 999L, null, true), OWNER))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("does not belong to this course")
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(learningObjectiveRepository, never()).save(any());
    }

    @Test
    @DisplayName("createObjective rejects an inactive topic")
    void createObjectiveRejectsInactiveTopic() {
        when(courseTopicRepository.findByTopicIdAndCourseId(101L, COURSE_ID))
                .thenReturn(Optional.of(topic(101L, COURSE_ID, "Topic", 1, false)));

        assertThatThrownBy(() -> service.createObjective(COURSE_ID,
                new LearningObjectiveRequest(null, "Objective", null, 101L, null, true), OWNER))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("inactive")
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("createObjective persists an active objective with valid topic and Bloom")
    void createObjectivePersistsValidInput() {
        when(courseTopicRepository.findByTopicIdAndCourseId(101L, COURSE_ID))
                .thenReturn(Optional.of(topic(101L, COURSE_ID, "Topic", 1, true)));
        when(bloomLevelRepository.findById(31L)).thenReturn(Optional.of(bloom(31L, true)));
        when(learningObjectiveRepository.save(any(LearningObjective.class))).thenAnswer(invocation -> {
            LearningObjective entity = invocation.getArgument(0);
            entity.setObjectiveId(701L);
            return entity;
        });

        LearningObjectiveResponse response = service.createObjective(COURSE_ID,
                new LearningObjectiveRequest(" LO1 ", " Objective ", null, 101L, 31L, null), OWNER);

        assertThat(response.objectiveId()).isEqualTo(701L);
        assertThat(response.code()).isEqualTo("LO1");
        assertThat(response.topicId()).isEqualTo(101L);
        assertThat(response.bloomId()).isEqualTo(31L);
        assertThat(response.active()).isTrue();
        verify(adminAuditRecorder).record(eq("LEARNING_OBJECTIVE"), eq(701L),
                eq("LEARNING_OBJECTIVE_CREATED"), eq(null), any(), eq("Course " + COURSE_ID));
    }

    // ── CLO → PO complete-set replacement ────────────────────────────────────

    @Test
    @DisplayName("replaceCloPoMappings rejects a duplicate PO before deleting anything")
    void replaceCloPoMappingsRejectsDuplicateBeforeDelete() {
        when(courseLearningOutcomeRepository.findByCloIdAndCourseId(501L, COURSE_ID))
                .thenReturn(Optional.of(clo(501L, COURSE_ID, "CLO1", true)));
        when(programOutcomeRepository.findById(11L))
                .thenReturn(Optional.of(po(11L, "PO1", true)));

        assertThatThrownBy(() -> service.replaceCloPoMappings(COURSE_ID, 501L,
                new CloPoMappingSetRequest(List.of(
                        new CloPoMappingEntry(11L, BigDecimal.TEN),
                        new CloPoMappingEntry(11L, BigDecimal.ONE))), OWNER))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Duplicate")
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(cloPoMappingRepository, never()).deleteByCloIdBulk(any());
        verify(cloPoMappingRepository, never()).saveAll(any());
        verifyNoInteractions(adminAuditRecorder);
    }

    @Test
    @DisplayName("replaceCloPoMappings rejects an inactive program outcome before deleting anything")
    void replaceCloPoMappingsRejectsInactivePoBeforeDelete() {
        when(courseLearningOutcomeRepository.findByCloIdAndCourseId(501L, COURSE_ID))
                .thenReturn(Optional.of(clo(501L, COURSE_ID, "CLO1", true)));
        when(programOutcomeRepository.findById(11L))
                .thenReturn(Optional.of(po(11L, "PO1", false)));

        assertThatThrownBy(() -> service.replaceCloPoMappings(COURSE_ID, 501L,
                new CloPoMappingSetRequest(List.of(new CloPoMappingEntry(11L, null))), OWNER))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("inactive")
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(cloPoMappingRepository, never()).deleteByCloIdBulk(any());
        verify(cloPoMappingRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("replaceCloPoMappings rejects an unknown program outcome before deleting anything")
    void replaceCloPoMappingsRejectsUnknownPo() {
        when(courseLearningOutcomeRepository.findByCloIdAndCourseId(501L, COURSE_ID))
                .thenReturn(Optional.of(clo(501L, COURSE_ID, "CLO1", true)));
        when(programOutcomeRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.replaceCloPoMappings(COURSE_ID, 501L,
                new CloPoMappingSetRequest(List.of(new CloPoMappingEntry(99L, null))), OWNER))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("does not exist")
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(cloPoMappingRepository, never()).deleteByCloIdBulk(any());
    }

    @Test
    @DisplayName("replaceCloPoMappings deletes then inserts the submitted set")
    void replaceCloPoMappingsReplacesTheWholeSet() {
        when(courseLearningOutcomeRepository.findByCloIdAndCourseId(501L, COURSE_ID))
                .thenReturn(Optional.of(clo(501L, COURSE_ID, "CLO1", true)));
        when(programOutcomeRepository.findById(11L))
                .thenReturn(Optional.of(po(11L, "PO1", true)));
        when(programOutcomeRepository.findById(12L))
                .thenReturn(Optional.of(po(12L, "PO2", true)));
        when(cloPoMappingRepository.findByCloIdOrderByMappingIdAsc(501L))
                .thenReturn(List.of())
                .thenReturn(List.of(
                        mapping(9001L, 501L, 11L, new BigDecimal("25.00")),
                        mapping(9002L, 501L, 12L, new BigDecimal("50.00"))));

        List<CloPoMappingResponse> response = service.replaceCloPoMappings(COURSE_ID, 501L,
                new CloPoMappingSetRequest(List.of(
                        new CloPoMappingEntry(11L, new BigDecimal("25.00")),
                        new CloPoMappingEntry(12L, new BigDecimal("50.00")))), OWNER);

        ArgumentCaptor<List<CloPoMapping>> captor = ArgumentCaptor.forClass(List.class);
        verify(cloPoMappingRepository).deleteByCloIdBulk(501L);
        verify(cloPoMappingRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(CloPoMapping::getPoId)
                .containsExactly(11L, 12L);
        assertThat(captor.getValue()).allSatisfy(m -> assertThat(m.getCloId()).isEqualTo(501L));
        assertThat(response).extracting(CloPoMappingResponse::poId).containsExactly(11L, 12L);
        verify(adminAuditRecorder).record(eq("CLO_PO_MAPPING"), eq(501L),
                eq("CLO_PO_MAPPINGS_REPLACED"), any(), any(), eq("Course " + COURSE_ID));
    }

    @Test
    @DisplayName("replaceCloPoMappings with an empty list clears the mappings")
    void replaceCloPoMappingsWithEmptyListClears() {
        when(courseLearningOutcomeRepository.findByCloIdAndCourseId(501L, COURSE_ID))
                .thenReturn(Optional.of(clo(501L, COURSE_ID, "CLO1", true)));
        when(cloPoMappingRepository.findByCloIdOrderByMappingIdAsc(501L)).thenReturn(List.of());

        List<CloPoMappingResponse> response = service.replaceCloPoMappings(COURSE_ID, 501L,
                new CloPoMappingSetRequest(List.of()), OWNER);

        verify(cloPoMappingRepository).deleteByCloIdBulk(501L);
        verify(cloPoMappingRepository, never()).saveAll(any());
        assertThat(response).isEmpty();
    }

    @Test
    @DisplayName("replaceCloPoMappings rejects a weight outside 0..100 before deleting anything")
    void replaceCloPoMappingsRejectsInvalidWeight() {
        when(courseLearningOutcomeRepository.findByCloIdAndCourseId(501L, COURSE_ID))
                .thenReturn(Optional.of(clo(501L, COURSE_ID, "CLO1", true)));
        when(programOutcomeRepository.findById(11L))
                .thenReturn(Optional.of(po(11L, "PO1", true)));

        assertThatThrownBy(() -> service.replaceCloPoMappings(COURSE_ID, 501L,
                new CloPoMappingSetRequest(List.of(new CloPoMappingEntry(11L, new BigDecimal("150")))), OWNER))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("weight")
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(cloPoMappingRepository, never()).deleteByCloIdBulk(any());
    }

    // ── Objective → CLO complete-set replacement ─────────────────────────────

    @Test
    @DisplayName("replaceObjectiveCloMappings rejects a CLO from another course before deleting anything")
    void replaceObjectiveCloMappingsRejectsForeignClo() {
        when(learningObjectiveRepository.findById(701L))
                .thenReturn(Optional.of(objective(701L, COURSE_ID, 101L, 31L, true)));
        when(courseLearningOutcomeRepository.findByCloIdAndCourseId(888L, COURSE_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.replaceObjectiveCloMappings(COURSE_ID, 701L,
                new ObjectiveCloMappingSetRequest(List.of(888L)), OWNER))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("does not belong to this course")
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(learningObjectiveCloMappingRepository, never()).deleteByObjectiveIdBulk(any());
        verify(learningObjectiveCloMappingRepository, never()).saveAll(any());
        verifyNoInteractions(adminAuditRecorder);
    }

    @Test
    @DisplayName("replaceObjectiveCloMappings rejects an inactive CLO before deleting anything")
    void replaceObjectiveCloMappingsRejectsInactiveClo() {
        when(learningObjectiveRepository.findById(701L))
                .thenReturn(Optional.of(objective(701L, COURSE_ID, 101L, 31L, true)));
        when(courseLearningOutcomeRepository.findByCloIdAndCourseId(501L, COURSE_ID))
                .thenReturn(Optional.of(clo(501L, COURSE_ID, "CLO1", false)));

        assertThatThrownBy(() -> service.replaceObjectiveCloMappings(COURSE_ID, 701L,
                new ObjectiveCloMappingSetRequest(List.of(501L)), OWNER))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("inactive")
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(learningObjectiveCloMappingRepository, never()).deleteByObjectiveIdBulk(any());
    }

    @Test
    @DisplayName("replaceObjectiveCloMappings replaces the whole set and audits it")
    void replaceObjectiveCloMappingsReplacesTheWholeSet() {
        when(learningObjectiveRepository.findById(701L))
                .thenReturn(Optional.of(objective(701L, COURSE_ID, 101L, 31L, true)));
        when(courseLearningOutcomeRepository.findByCloIdAndCourseId(501L, COURSE_ID))
                .thenReturn(Optional.of(clo(501L, COURSE_ID, "CLO1", true)));
        when(courseLearningOutcomeRepository.findByCloIdAndCourseId(502L, COURSE_ID))
                .thenReturn(Optional.of(clo(502L, COURSE_ID, "CLO2", true)));
        when(learningObjectiveCloMappingRepository.findByObjectiveIdOrderByMappingIdAsc(701L))
                .thenReturn(List.of())
                .thenReturn(List.of(
                        objectiveMapping(8001L, 701L, 501L),
                        objectiveMapping(8002L, 701L, 502L)));

        List<LearningObjectiveCloMappingResponse> response = service.replaceObjectiveCloMappings(
                COURSE_ID, 701L, new ObjectiveCloMappingSetRequest(List.of(501L, 502L)), OWNER);

        ArgumentCaptor<List<LearningObjectiveCloMapping>> captor =
                ArgumentCaptor.forClass(List.class);
        verify(learningObjectiveCloMappingRepository).deleteByObjectiveIdBulk(701L);
        verify(learningObjectiveCloMappingRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(LearningObjectiveCloMapping::getCloId)
                .containsExactly(501L, 502L);
        assertThat(response).extracting(LearningObjectiveCloMappingResponse::cloId)
                .containsExactly(501L, 502L);
        verify(adminAuditRecorder).record(eq("OBJECTIVE_CLO_MAPPING"), eq(701L),
                eq("OBJECTIVE_CLO_MAPPINGS_REPLACED"), any(), any(), eq("Course " + COURSE_ID));
    }

    @Test
    @DisplayName("an objective id from another course reads as 404")
    void objectiveFromAnotherCourseIsNotFound() {
        when(learningObjectiveRepository.findById(701L))
                .thenReturn(Optional.of(objective(701L, 999, 101L, 31L, true)));

        assertThatThrownBy(() -> service.replaceObjectiveCloMappings(COURSE_ID, 701L,
                new ObjectiveCloMappingSetRequest(List.of()), OWNER))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ── Fixtures ─────────────────────────────────────────────────────────────

    private static CourseTopic topic(Long id, Integer courseId, String name, int order, boolean active) {
        return CourseTopic.builder()
                .topicId(id).courseId(courseId).name(name)
                .displayOrder(order).active(active).build();
    }

    private static CourseLearningOutcome clo(Long id, Integer courseId, String code, boolean active) {
        return CourseLearningOutcome.builder()
                .cloId(id).courseId(courseId).code(code).title(code + " title")
                .active(active).build();
    }

    private static LearningObjective objective(Long id, Integer courseId, Long topicId,
                                               Long bloomId, boolean active) {
        return LearningObjective.builder()
                .objectiveId(id).courseId(courseId).topicId(topicId).bloomId(bloomId)
                .title("Objective " + id).active(active).build();
    }

    private static ProgramOutcome po(Long id, String code, boolean active) {
        return ProgramOutcome.builder()
                .poId(id).code(code).title(code + " title").active(active).build();
    }

    private static BloomLevel bloom(Long id, boolean active) {
        return BloomLevel.builder()
                .bloomId(id).levelOrder(1).code("REMEMBER").name("Remember").active(active).build();
    }

    private static CloPoMapping mapping(Long id, Long cloId, Long poId, BigDecimal weight) {
        return CloPoMapping.builder()
                .mappingId(id).cloId(cloId).poId(poId).weight(weight).build();
    }

    private static LearningObjectiveCloMapping objectiveMapping(Long id, Long objectiveId, Long cloId) {
        return LearningObjectiveCloMapping.builder()
                .mappingId(id).objectiveId(objectiveId).cloId(cloId).build();
    }
}
