package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.obe.CourseObeSnapshotResponse;
import com.miniprojects.learnandassessportal.model.BloomLevel;
import com.miniprojects.learnandassessportal.model.CloPoMapping;
import com.miniprojects.learnandassessportal.model.CourseLearningOutcome;
import com.miniprojects.learnandassessportal.model.CourseTopic;
import com.miniprojects.learnandassessportal.model.LearningObjective;
import com.miniprojects.learnandassessportal.model.LearningObjectiveCloMapping;
import com.miniprojects.learnandassessportal.model.ProgramOutcome;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.BloomLevelRepository;
import com.miniprojects.learnandassessportal.repository.CloPoMappingRepository;
import com.miniprojects.learnandassessportal.repository.CourseLearningOutcomeRepository;
import com.miniprojects.learnandassessportal.repository.CourseTopicRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveCloMappingRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveRepository;
import com.miniprojects.learnandassessportal.repository.ProgramOutcomeRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CourseObeReadServiceTest {

    private static final Integer COURSE_ID = 31;
    private static final String EMAIL = "instructor@test.com";

    @Mock
    private AuthorizationPolicyService authorizationPolicyService;
    @Mock
    private ProgramOutcomeRepository programOutcomeRepository;
    @Mock
    private BloomLevelRepository bloomLevelRepository;
    @Mock
    private CourseTopicRepository courseTopicRepository;
    @Mock
    private CourseLearningOutcomeRepository courseLearningOutcomeRepository;
    @Mock
    private CloPoMappingRepository cloPoMappingRepository;
    @Mock
    private LearningObjectiveRepository learningObjectiveRepository;
    @Mock
    private LearningObjectiveCloMappingRepository learningObjectiveCloMappingRepository;

    private CourseObeReadService service;

    @BeforeEach
    void setUp() {
        service = new CourseObeReadService(
                authorizationPolicyService,
                programOutcomeRepository,
                bloomLevelRepository,
                courseTopicRepository,
                courseLearningOutcomeRepository,
                cloPoMappingRepository,
                learningObjectiveRepository,
                learningObjectiveCloMappingRepository
        );
        when(authorizationPolicyService.requireUser(EMAIL)).thenReturn(new User());
    }

    @Test
    @DisplayName("owner snapshot calls only the owner assertion and returns scalar DTOs")
    void ownerSnapshotUsesOwnerGuardAndReturnsScalarDtos() {
        ProgramOutcome po = programOutcome(11L, "PO1", "Engineering", true);
        BloomLevel bloom = bloomLevel(21L, 2, "APPLY", "Apply", "Use knowledge", true);
        CourseTopic topic = courseTopic(31L, "Arrays", 1, true);
        CourseLearningOutcome clo = clo(41L, "CLO1", "Explain arrays", true);
        LearningObjective objective = objective(51L, "LO1", "Solve array problems", true);

        when(programOutcomeRepository.findAllByOrderByPoIdAsc()).thenReturn(List.of(po));
        when(bloomLevelRepository.findAllByOrderByLevelOrderAsc()).thenReturn(List.of(bloom));
        when(courseTopicRepository.findByCourseIdOrderByTopicIdAsc(COURSE_ID)).thenReturn(List.of(topic));
        when(courseLearningOutcomeRepository.findByCourseIdOrderByCloIdAsc(COURSE_ID)).thenReturn(List.of(clo));
        when(learningObjectiveRepository.findByCourseIdOrderByObjectiveIdAsc(COURSE_ID)).thenReturn(List.of(objective));
        when(cloPoMappingRepository.findByCloIdInOrderByMappingIdAsc(Set.of(41L)))
                .thenReturn(List.of(cloPoMapping(61L, 41L, 11L, new BigDecimal("0.75"))));
        when(learningObjectiveCloMappingRepository.findByObjectiveIdInOrderByMappingIdAsc(Set.of(51L)))
                .thenReturn(List.of(objectiveCloMapping(71L, 51L, 41L)));

        CourseObeSnapshotResponse snapshot = service.getCourseObeSnapshotForOwner(COURSE_ID, EMAIL);

        verify(authorizationPolicyService).requireUser(EMAIL);
        verify(authorizationPolicyService).assertCourseOwner(COURSE_ID, EMAIL);
        verify(authorizationPolicyService, never()).assertCourseAccess(COURSE_ID, EMAIL);
        assertThat(snapshot.courseId()).isEqualTo(COURSE_ID);
        assertThat(snapshot.programOutcomes()).extracting("poId", "code", "title", "description", "active")
                .containsExactly(tuple(11L, "PO1", "Engineering", "Engineering description", true));
        assertThat(snapshot.bloomLevels()).extracting("bloomId", "levelOrder", "code", "name", "description", "active")
                .containsExactly(tuple(21L, 2, "APPLY", "Apply", "Use knowledge", true));
        assertThat(snapshot.topics()).extracting("topicId", "courseId", "levelId", "name", "description", "displayOrder", "active")
                .containsExactly(tuple(31L, COURSE_ID, 7L, "Arrays", "Arrays description", 1, true));
        assertThat(snapshot.learningOutcomes()).extracting("cloId", "courseId", "code", "title", "description", "active")
                .containsExactly(tuple(41L, COURSE_ID, "CLO1", "Explain arrays", "Explain arrays description", true));
        assertThat(snapshot.learningObjectives())
                .extracting("objectiveId", "courseId", "topicId", "bloomId", "code", "title", "description", "active")
                .containsExactly(tuple(51L, COURSE_ID, 31L, 21L, "LO1", "Solve array problems", "Solve array problems description", true));
        assertThat(snapshot.cloPoMappings()).extracting("mappingId", "cloId", "poId", "weight")
                .containsExactly(tuple(61L, 41L, 11L, new BigDecimal("0.75")));
        assertThat(snapshot.learningObjectiveCloMappings()).extracting("mappingId", "objectiveId", "cloId")
                .containsExactly(tuple(71L, 51L, 41L));
    }

    @Test
    @DisplayName("general snapshot uses course access and never serializes entities")
    void generalSnapshotUsesAccessGuardAndReturnsScalars() {
        when(programOutcomeRepository.findAllByOrderByPoIdAsc()).thenReturn(List.of());
        when(bloomLevelRepository.findAllByOrderByLevelOrderAsc()).thenReturn(List.of());
        when(courseTopicRepository.findByCourseIdOrderByTopicIdAsc(COURSE_ID)).thenReturn(List.of());
        when(courseLearningOutcomeRepository.findByCourseIdOrderByCloIdAsc(COURSE_ID)).thenReturn(List.of());
        when(learningObjectiveRepository.findByCourseIdOrderByObjectiveIdAsc(COURSE_ID)).thenReturn(List.of());

        CourseObeSnapshotResponse snapshot = service.getCourseObeSnapshot(COURSE_ID, EMAIL);

        verify(authorizationPolicyService).requireUser(EMAIL);
        verify(authorizationPolicyService).assertCourseAccess(COURSE_ID, EMAIL);
        verify(authorizationPolicyService, never()).assertCourseOwner(COURSE_ID, EMAIL);
        verify(cloPoMappingRepository, never()).findByCloIdInOrderByMappingIdAsc(anyCollection());
        verify(learningObjectiveCloMappingRepository, never()).findByObjectiveIdInOrderByMappingIdAsc(anyCollection());
        assertThat(snapshot.courseId()).isEqualTo(COURSE_ID);
        assertThat(snapshot.programOutcomes()).isEmpty();
        assertThat(snapshot.bloomLevels()).isEmpty();
        assertThat(snapshot.topics()).isEmpty();
        assertThat(snapshot.learningOutcomes()).isEmpty();
        assertThat(snapshot.learningObjectives()).isEmpty();
        assertThat(snapshot.cloPoMappings()).isEmpty();
        assertThat(snapshot.learningObjectiveCloMappings()).isEmpty();

        JsonNode json = new ObjectMapper().valueToTree(snapshot);
        assertThat(json.get("programOutcomes").isArray()).isTrue();
        assertThat(json.get("cloPoMappings").isArray()).isTrue();
        assertThat(json.toString()).doesNotContain("hibernateLazyInitializer", "persistentSet", "persistentBag");
    }

    @Test
    @DisplayName("mapping reads filter foreign IDs and keep only rows owned by this course")
    void mappingReadsFilterForeignRows() {
        CourseLearningOutcome ownedClo = clo(41L, "CLO1", "Owned outcome", true);
        LearningObjective ownedObjective = objective(51L, "LO1", "Owned objective", true);
        when(programOutcomeRepository.findAllByOrderByPoIdAsc())
                .thenReturn(List.of(programOutcome(11L, "PO1", "Engineering", true),
                        programOutcome(12L, "PO2", "Engineering", true)));
        when(courseTopicRepository.findByCourseIdOrderByTopicIdAsc(COURSE_ID))
                .thenReturn(List.of(courseTopic(31L, "Arrays", 1, true)));
        when(courseLearningOutcomeRepository.findByCourseIdOrderByCloIdAsc(COURSE_ID))
                .thenReturn(List.of(ownedClo));
        when(learningObjectiveRepository.findByCourseIdOrderByObjectiveIdAsc(COURSE_ID))
                .thenReturn(List.of(ownedObjective));
        when(cloPoMappingRepository.findByCloIdInOrderByMappingIdAsc(Set.of(41L)))
                .thenReturn(List.of(
                        cloPoMapping(61L, 41L, 11L, BigDecimal.ONE),
                        cloPoMapping(62L, 99L, 12L, BigDecimal.ONE)
                ));
        when(learningObjectiveCloMappingRepository.findByObjectiveIdInOrderByMappingIdAsc(Set.of(51L)))
                .thenReturn(List.of(
                        objectiveCloMapping(71L, 51L, 41L),
                        objectiveCloMapping(72L, 99L, 41L)
                ));

        assertThat(service.getCloPoMappings(COURSE_ID, EMAIL))
                .extracting("mappingId", "cloId", "poId")
                .containsExactly(tuple(61L, 41L, 11L));
        assertThat(service.getLearningObjectiveCloMappings(COURSE_ID, EMAIL))
                .extracting("mappingId", "objectiveId", "cloId")
                .containsExactly(tuple(71L, 51L, 41L));

        verify(authorizationPolicyService, org.mockito.Mockito.times(2)).assertCourseAccess(COURSE_ID, EMAIL);
        verify(authorizationPolicyService, never()).assertCourseOwner(COURSE_ID, EMAIL);
    }

    @Test
    @DisplayName("inactive taxonomy rows and mappings with inactive or foreign endpoints are excluded")
    void inactiveRowsAndUnsafeMappingsAreExcluded() {
        when(programOutcomeRepository.findAllByOrderByPoIdAsc()).thenReturn(List.of(
                programOutcome(11L, "PO1", "Active outcome", true),
                programOutcome(12L, "PO2", "Inactive outcome", false)));
        when(bloomLevelRepository.findAllByOrderByLevelOrderAsc()).thenReturn(List.of(
                bloomLevel(21L, 1, "REMEMBER", "Remember", "Recall", true),
                bloomLevel(22L, 2, "CREATE", "Create", "Invent", false)));
        when(courseTopicRepository.findByCourseIdOrderByTopicIdAsc(COURSE_ID)).thenReturn(List.of(
                courseTopic(31L, "Active topic", 1, true),
                courseTopic(32L, "Inactive topic", 2, false)));
        when(courseLearningOutcomeRepository.findByCourseIdOrderByCloIdAsc(COURSE_ID)).thenReturn(List.of(
                clo(41L, "CLO1", "Active outcome", true),
                clo(42L, "CLO2", "Inactive outcome", false)));
        when(learningObjectiveRepository.findByCourseIdOrderByObjectiveIdAsc(COURSE_ID)).thenReturn(List.of(
                objective(51L, COURSE_ID, 31L, "LO1", "Active objective", true),
                objective(52L, COURSE_ID, 31L, "LO2", "Inactive objective", false),
                objective(53L, COURSE_ID, 32L, "LO3", "Inactive topic objective", true),
                objective(54L, COURSE_ID, 999L, "LO4", "Missing topic objective", true),
                objective(55L, 99, 31L, "LO5", "Foreign course objective", true)));
        when(cloPoMappingRepository.findByCloIdInOrderByMappingIdAsc(anyCollection())).thenReturn(List.of(
                cloPoMapping(61L, 41L, 11L, BigDecimal.ONE),
                cloPoMapping(62L, 41L, 12L, BigDecimal.ONE),
                cloPoMapping(63L, 42L, 11L, BigDecimal.ONE),
                cloPoMapping(64L, 99L, 11L, BigDecimal.ONE)));
        when(learningObjectiveCloMappingRepository.findByObjectiveIdInOrderByMappingIdAsc(anyCollection()))
                .thenReturn(List.of(
                        objectiveCloMapping(71L, 51L, 41L),
                        objectiveCloMapping(72L, 52L, 41L),
                        objectiveCloMapping(73L, 51L, 42L),
                        objectiveCloMapping(74L, 53L, 41L),
                        objectiveCloMapping(75L, 54L, 41L),
                        objectiveCloMapping(76L, 55L, 41L),
                        objectiveCloMapping(77L, 51L, 99L)));

        assertThat(service.getProgramOutcomes(COURSE_ID, EMAIL))
                .extracting("poId")
                .containsExactly(11L);
        assertThat(service.getBloomLevels(COURSE_ID, EMAIL))
                .extracting("bloomId")
                .containsExactly(21L);
        assertThat(service.getCourseTopics(COURSE_ID, EMAIL))
                .extracting("topicId")
                .containsExactly(31L);
        assertThat(service.getCourseLearningOutcomes(COURSE_ID, EMAIL))
                .extracting("cloId")
                .containsExactly(41L);
        assertThat(service.getLearningObjectives(COURSE_ID, EMAIL))
                .extracting("objectiveId")
                .containsExactly(51L);
        assertThat(service.getCloPoMappings(COURSE_ID, EMAIL))
                .extracting("mappingId")
                .containsExactly(61L);
        assertThat(service.getLearningObjectiveCloMappings(COURSE_ID, EMAIL))
                .extracting("mappingId")
                .containsExactly(71L);

        CourseObeSnapshotResponse snapshot = service.getCourseObeSnapshotForOwner(COURSE_ID, EMAIL);
        assertThat(snapshot.programOutcomes()).extracting("poId").containsExactly(11L);
        assertThat(snapshot.bloomLevels()).extracting("bloomId").containsExactly(21L);
        assertThat(snapshot.topics()).extracting("topicId").containsExactly(31L);
        assertThat(snapshot.learningOutcomes()).extracting("cloId").containsExactly(41L);
        assertThat(snapshot.learningObjectives()).extracting("objectiveId").containsExactly(51L);
        assertThat(snapshot.cloPoMappings()).extracting("mappingId").containsExactly(61L);
        assertThat(snapshot.learningObjectiveCloMappings()).extracting("mappingId").containsExactly(71L);
    }

    @Test
    @DisplayName("all public reads require a user before any course assertion or repository work")
    void allPublicReadsRequireUserFirst() {
        String email = "nobody@test.com";
        ResponseStatusException denied = new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found");
        when(authorizationPolicyService.requireUser(email)).thenThrow(denied);

        assertThatThrownBy(() -> service.getProgramOutcomes(COURSE_ID, email)).isSameAs(denied);
        assertThatThrownBy(() -> service.getBloomLevels(COURSE_ID, email)).isSameAs(denied);
        assertThatThrownBy(() -> service.getCourseTopics(COURSE_ID, email)).isSameAs(denied);
        assertThatThrownBy(() -> service.getCourseLearningOutcomes(COURSE_ID, email)).isSameAs(denied);
        assertThatThrownBy(() -> service.getCloPoMappings(COURSE_ID, email)).isSameAs(denied);
        assertThatThrownBy(() -> service.getLearningObjectives(COURSE_ID, email)).isSameAs(denied);
        assertThatThrownBy(() -> service.getLearningObjectiveCloMappings(COURSE_ID, email)).isSameAs(denied);
        assertThatThrownBy(() -> service.getCourseObeSnapshot(COURSE_ID, email)).isSameAs(denied);
        assertThatThrownBy(() -> service.getCourseObeSnapshotForOwner(COURSE_ID, email)).isSameAs(denied);

        verify(authorizationPolicyService, org.mockito.Mockito.times(9)).requireUser(email);
        verify(authorizationPolicyService, never()).assertCourseAccess(any(), any());
        verify(authorizationPolicyService, never()).assertCourseOwner(any(), any());
        verifyNoInteractions(programOutcomeRepository, bloomLevelRepository, courseTopicRepository,
                courseLearningOutcomeRepository, cloPoMappingRepository, learningObjectiveRepository,
                learningObjectiveCloMappingRepository);
    }

    @Test
    @DisplayName("a denied course assertion blocks the read before repository access")
    void deniedCourseAccessBlocksRepositoryAccess() {
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not enrolled in this course"))
                .when(authorizationPolicyService).assertCourseAccess(COURSE_ID, EMAIL);

        assertThatThrownBy(() -> service.getCourseTopics(COURSE_ID, EMAIL))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("not enrolled");

        verify(authorizationPolicyService).requireUser(EMAIL);
        verify(authorizationPolicyService).assertCourseAccess(COURSE_ID, EMAIL);
        verifyNoInteractions(courseTopicRepository);
    }

    @Test
    @DisplayName("an owner denial blocks the snapshot before repository access")
    void deniedOwnerAssertionBlocksSnapshot() {
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not own this course"))
                .when(authorizationPolicyService).assertCourseOwner(COURSE_ID, EMAIL);

        assertThatThrownBy(() -> service.getCourseObeSnapshotForOwner(COURSE_ID, EMAIL))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("do not own");

        verify(authorizationPolicyService).requireUser(EMAIL);
        verify(authorizationPolicyService).assertCourseOwner(COURSE_ID, EMAIL);
        verifyNoInteractions(programOutcomeRepository, bloomLevelRepository, courseTopicRepository,
                courseLearningOutcomeRepository, cloPoMappingRepository, learningObjectiveRepository,
                learningObjectiveCloMappingRepository);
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

    private static BloomLevel bloomLevel(Long id, int order, String code, String name, String description, boolean active) {
        BloomLevel entity = new BloomLevel();
        entity.setBloomId(id);
        entity.setLevelOrder(order);
        entity.setCode(code);
        entity.setName(name);
        entity.setDescription(description);
        entity.setActive(active);
        return entity;
    }

    private static CourseTopic courseTopic(Long id, String name, int order, boolean active) {
        CourseTopic entity = new CourseTopic();
        entity.setTopicId(id);
        entity.setCourseId(COURSE_ID);
        entity.setLevelId(7L);
        entity.setName(name);
        entity.setDescription(name + " description");
        entity.setDisplayOrder(order);
        entity.setActive(active);
        return entity;
    }

    private static CourseLearningOutcome clo(Long id, String code, String title, boolean active) {
        CourseLearningOutcome entity = new CourseLearningOutcome();
        entity.setCloId(id);
        entity.setCourseId(COURSE_ID);
        entity.setCode(code);
        entity.setTitle(title);
        entity.setDescription(title + " description");
        entity.setActive(active);
        return entity;
    }

    private static LearningObjective objective(Long id, String code, String title, boolean active) {
        return objective(id, COURSE_ID, 31L, code, title, active);
    }

    private static LearningObjective objective(Long id, Integer courseId, Long topicId, String code,
                                               String title, boolean active) {
        LearningObjective entity = new LearningObjective();
        entity.setObjectiveId(id);
        entity.setCourseId(courseId);
        entity.setTopicId(topicId);
        entity.setBloomId(21L);
        entity.setCode(code);
        entity.setTitle(title);
        entity.setDescription(title + " description");
        entity.setActive(active);
        return entity;
    }

    private static CloPoMapping cloPoMapping(Long id, Long cloId, Long poId, BigDecimal weight) {
        CloPoMapping entity = new CloPoMapping();
        entity.setMappingId(id);
        entity.setCloId(cloId);
        entity.setPoId(poId);
        entity.setWeight(weight);
        return entity;
    }

    private static LearningObjectiveCloMapping objectiveCloMapping(Long id, Long objectiveId, Long cloId) {
        LearningObjectiveCloMapping entity = new LearningObjectiveCloMapping();
        entity.setMappingId(id);
        entity.setObjectiveId(objectiveId);
        entity.setCloId(cloId);
        return entity;
    }

}
