package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.obe.BloomLevelResponse;
import com.miniprojects.learnandassessportal.dto.obe.CloPoMappingResponse;
import com.miniprojects.learnandassessportal.dto.obe.CourseLearningOutcomeResponse;
import com.miniprojects.learnandassessportal.dto.obe.CourseObeSnapshotResponse;
import com.miniprojects.learnandassessportal.dto.obe.CourseTopicResponse;
import com.miniprojects.learnandassessportal.dto.obe.LearningObjectiveCloMappingResponse;
import com.miniprojects.learnandassessportal.dto.obe.LearningObjectiveResponse;
import com.miniprojects.learnandassessportal.dto.obe.ProgramOutcomeResponse;
import com.miniprojects.learnandassessportal.model.BloomLevel;
import com.miniprojects.learnandassessportal.model.CloPoMapping;
import com.miniprojects.learnandassessportal.model.CourseLearningOutcome;
import com.miniprojects.learnandassessportal.model.CourseTopic;
import com.miniprojects.learnandassessportal.model.LearningObjective;
import com.miniprojects.learnandassessportal.model.LearningObjectiveCloMapping;
import com.miniprojects.learnandassessportal.model.ProgramOutcome;
import com.miniprojects.learnandassessportal.repository.BloomLevelRepository;
import com.miniprojects.learnandassessportal.repository.CloPoMappingRepository;
import com.miniprojects.learnandassessportal.repository.CourseLearningOutcomeRepository;
import com.miniprojects.learnandassessportal.repository.CourseTopicRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveCloMappingRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveRepository;
import com.miniprojects.learnandassessportal.repository.ProgramOutcomeRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Phase 2 read-only OBE service. Every public read is course-scoped and returns
 * scalar DTOs only, so JPA relations/proxies are never serialized.
 *
 * <p>Reads are deliberately defensive: inactive taxonomy rows and mappings whose
 * endpoints are inactive or outside the course are excluded. An objective is
 * only visible when its topic exists, is active, and belongs to the same course,
 * because the V095 schema does not enforce that consistency itself.</p>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CourseObeReadService {

    private final AuthorizationPolicyService authorizationPolicyService;
    private final ProgramOutcomeRepository programOutcomeRepository;
    private final BloomLevelRepository bloomLevelRepository;
    private final CourseTopicRepository courseTopicRepository;
    private final CourseLearningOutcomeRepository courseLearningOutcomeRepository;
    private final CloPoMappingRepository cloPoMappingRepository;
    private final LearningObjectiveRepository learningObjectiveRepository;
    private final LearningObjectiveCloMappingRepository learningObjectiveCloMappingRepository;

    /** General read: owner instructor, enrolled student, or ADMIN. */
    public CourseObeSnapshotResponse getCourseObeSnapshot(Integer courseId, String email) {
        authorizationPolicyService.requireUser(email);
        authorizationPolicyService.assertCourseAccess(courseId, email);
        return buildSnapshot(courseId);
    }

    /** Owner-gated read: owning instructor or ADMIN only. */
    public CourseObeSnapshotResponse getCourseObeSnapshotForOwner(Integer courseId, String email) {
        authorizationPolicyService.requireUser(email);
        authorizationPolicyService.assertCourseOwner(courseId, email);
        return buildSnapshot(courseId);
    }

    public List<ProgramOutcomeResponse> getProgramOutcomes(Integer courseId, String email) {
        authorizationPolicyService.requireUser(email);
        authorizationPolicyService.assertCourseAccess(courseId, email);
        return activeProgramOutcomes().stream()
                .map(CourseObeReadService::toResponse)
                .toList();
    }

    public List<BloomLevelResponse> getBloomLevels(Integer courseId, String email) {
        authorizationPolicyService.requireUser(email);
        authorizationPolicyService.assertCourseAccess(courseId, email);
        return activeBloomLevels().stream()
                .map(CourseObeReadService::toResponse)
                .toList();
    }

    public List<CourseTopicResponse> getCourseTopics(Integer courseId, String email) {
        authorizationPolicyService.requireUser(email);
        authorizationPolicyService.assertCourseAccess(courseId, email);
        return activeCourseTopics(courseId).stream()
                .map(CourseObeReadService::toResponse)
                .toList();
    }

    public List<CourseLearningOutcomeResponse> getCourseLearningOutcomes(Integer courseId, String email) {
        authorizationPolicyService.requireUser(email);
        authorizationPolicyService.assertCourseAccess(courseId, email);
        return activeCourseLearningOutcomes(courseId).stream()
                .map(CourseObeReadService::toResponse)
                .toList();
    }

    /** CLO-PO mappings are filtered on both sides to active rows in this course. */
    public List<CloPoMappingResponse> getCloPoMappings(Integer courseId, String email) {
        authorizationPolicyService.requireUser(email);
        authorizationPolicyService.assertCourseAccess(courseId, email);
        Set<Long> cloIds = ids(activeCourseLearningOutcomes(courseId), CourseLearningOutcome::getCloId);
        Set<Long> poIds = ids(activeProgramOutcomes(), ProgramOutcome::getPoId);
        return activeCloPoMappings(cloIds, poIds).stream()
                .map(CourseObeReadService::toResponse)
                .toList();
    }

    public List<LearningObjectiveResponse> getLearningObjectives(Integer courseId, String email) {
        authorizationPolicyService.requireUser(email);
        authorizationPolicyService.assertCourseAccess(courseId, email);
        List<CourseTopic> topics = activeCourseTopics(courseId);
        return activeLearningObjectives(courseId, topics).stream()
                .map(CourseObeReadService::toResponse)
                .toList();
    }

    /** Objective-CLO mappings are filtered on both sides to active, in-course rows. */
    public List<LearningObjectiveCloMappingResponse> getLearningObjectiveCloMappings(Integer courseId, String email) {
        authorizationPolicyService.requireUser(email);
        authorizationPolicyService.assertCourseAccess(courseId, email);
        List<CourseTopic> topics = activeCourseTopics(courseId);
        Set<Long> objectiveIds = ids(activeLearningObjectives(courseId, topics), LearningObjective::getObjectiveId);
        Set<Long> cloIds = ids(activeCourseLearningOutcomes(courseId), CourseLearningOutcome::getCloId);
        return activeObjectiveCloMappings(objectiveIds, cloIds).stream()
                .map(CourseObeReadService::toResponse)
                .toList();
    }

    private CourseObeSnapshotResponse buildSnapshot(Integer courseId) {
        List<ProgramOutcome> programOutcomes = activeProgramOutcomes();
        List<BloomLevel> bloomLevels = activeBloomLevels();
        List<CourseTopic> topics = activeCourseTopics(courseId);
        List<CourseLearningOutcome> learningOutcomes = activeCourseLearningOutcomes(courseId);
        List<LearningObjective> learningObjectives = activeLearningObjectives(courseId, topics);

        Set<Long> cloIds = ids(learningOutcomes, CourseLearningOutcome::getCloId);
        Set<Long> poIds = ids(programOutcomes, ProgramOutcome::getPoId);
        Set<Long> objectiveIds = ids(learningObjectives, LearningObjective::getObjectiveId);

        return new CourseObeSnapshotResponse(
                courseId,
                programOutcomes.stream().map(CourseObeReadService::toResponse).toList(),
                bloomLevels.stream().map(CourseObeReadService::toResponse).toList(),
                topics.stream().map(CourseObeReadService::toResponse).toList(),
                learningOutcomes.stream().map(CourseObeReadService::toResponse).toList(),
                learningObjectives.stream().map(CourseObeReadService::toResponse).toList(),
                activeCloPoMappings(cloIds, poIds).stream().map(CourseObeReadService::toResponse).toList(),
                activeObjectiveCloMappings(objectiveIds, cloIds).stream()
                        .map(CourseObeReadService::toResponse)
                        .toList()
        );
    }

    private List<ProgramOutcome> activeProgramOutcomes() {
        return active(programOutcomeRepository.findAllByOrderByPoIdAsc(), ProgramOutcome::getActive);
    }

    private List<BloomLevel> activeBloomLevels() {
        return active(bloomLevelRepository.findAllByOrderByLevelOrderAsc(), BloomLevel::getActive);
    }

    private List<CourseTopic> activeCourseTopics(Integer courseId) {
        return active(courseTopicRepository.findByCourseIdOrderByTopicIdAsc(courseId), CourseTopic::getActive)
                .stream()
                .filter(topic -> Objects.equals(courseId, topic.getCourseId()))
                .toList();
    }

    private List<CourseLearningOutcome> activeCourseLearningOutcomes(Integer courseId) {
        return active(courseLearningOutcomeRepository.findByCourseIdOrderByCloIdAsc(courseId),
                CourseLearningOutcome::getActive)
                .stream()
                .filter(clo -> Objects.equals(courseId, clo.getCourseId()))
                .toList();
    }

    private List<LearningObjective> activeLearningObjectives(Integer courseId, List<CourseTopic> activeTopics) {
        Set<Long> topicIds = ids(activeTopics, CourseTopic::getTopicId);
        return active(learningObjectiveRepository.findByCourseIdOrderByObjectiveIdAsc(courseId),
                LearningObjective::getActive)
                .stream()
                .filter(objective -> Objects.equals(courseId, objective.getCourseId()))
                .filter(objective -> objective.getTopicId() != null && topicIds.contains(objective.getTopicId()))
                .toList();
    }

    private List<CloPoMapping> activeCloPoMappings(Set<Long> cloIds, Set<Long> poIds) {
        if (cloIds.isEmpty() || poIds.isEmpty()) {
            return List.of();
        }
        return cloPoMappingRepository.findByCloIdInOrderByMappingIdAsc(cloIds).stream()
                .filter(mapping -> cloIds.contains(mapping.getCloId()))
                .filter(mapping -> poIds.contains(mapping.getPoId()))
                .toList();
    }

    private List<LearningObjectiveCloMapping> activeObjectiveCloMappings(Set<Long> objectiveIds, Set<Long> cloIds) {
        if (objectiveIds.isEmpty() || cloIds.isEmpty()) {
            return List.of();
        }
        return learningObjectiveCloMappingRepository.findByObjectiveIdInOrderByMappingIdAsc(objectiveIds).stream()
                .filter(mapping -> objectiveIds.contains(mapping.getObjectiveId()))
                .filter(mapping -> cloIds.contains(mapping.getCloId()))
                .toList();
    }

    private static <T> Set<Long> ids(Collection<T> values, Function<T, Long> id) {
        return values.stream().map(id).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    private static <T> List<T> active(Collection<T> values, Function<T, Boolean> activeFlag) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        return values.stream()
                .filter(Objects::nonNull)
                .filter(value -> Boolean.TRUE.equals(activeFlag.apply(value)))
                .toList();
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

    private static CourseTopicResponse toResponse(CourseTopic entity) {
        return new CourseTopicResponse(
                entity.getTopicId(), entity.getCourseId(), entity.getLevelId(),
                entity.getName(), entity.getDescription(), entity.getDisplayOrder(), entity.getActive());
    }

    private static CourseLearningOutcomeResponse toResponse(CourseLearningOutcome entity) {
        return new CourseLearningOutcomeResponse(
                entity.getCloId(), entity.getCourseId(), entity.getCode(),
                entity.getTitle(), entity.getDescription(), entity.getActive());
    }

    private static CloPoMappingResponse toResponse(CloPoMapping entity) {
        return new CloPoMappingResponse(
                entity.getMappingId(), entity.getCloId(), entity.getPoId(), entity.getWeight());
    }

    private static LearningObjectiveResponse toResponse(LearningObjective entity) {
        return new LearningObjectiveResponse(
                entity.getObjectiveId(), entity.getCourseId(), entity.getTopicId(),
                entity.getBloomId(), entity.getCode(), entity.getTitle(),
                entity.getDescription(), entity.getActive());
    }

    private static LearningObjectiveCloMappingResponse toResponse(LearningObjectiveCloMapping entity) {
        return new LearningObjectiveCloMappingResponse(
                entity.getMappingId(), entity.getObjectiveId(), entity.getCloId());
    }
}
