package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.obe.CloPoMappingEntry;
import com.miniprojects.learnandassessportal.dto.obe.CloPoMappingResponse;
import com.miniprojects.learnandassessportal.dto.obe.CloPoMappingSetRequest;
import com.miniprojects.learnandassessportal.dto.obe.CourseLearningOutcomeRequest;
import com.miniprojects.learnandassessportal.dto.obe.CourseLearningOutcomeResponse;
import com.miniprojects.learnandassessportal.dto.obe.CourseObeSnapshotResponse;
import com.miniprojects.learnandassessportal.dto.obe.CourseTopicRequest;
import com.miniprojects.learnandassessportal.dto.obe.CourseTopicResponse;
import com.miniprojects.learnandassessportal.dto.obe.LearningObjectiveCloMappingResponse;
import com.miniprojects.learnandassessportal.dto.obe.LearningObjectiveRequest;
import com.miniprojects.learnandassessportal.dto.obe.LearningObjectiveResponse;
import com.miniprojects.learnandassessportal.dto.obe.ObjectiveCloMappingSetRequest;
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
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.CourseTopicRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveCloMappingRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveRepository;
import com.miniprojects.learnandassessportal.repository.ProgramOutcomeRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Phase 3 instructor OBE administration for one owned course: topics, course
 * learning outcomes, learning objectives, and the two mapping sets.
 *
 * <p>Every public method starts with {@code assertCourseOwner}, so the owning
 * instructor (or an ADMIN) is the only caller that reaches a write. Entities are
 * then re-checked against the course in the path, which closes the gap where a
 * caller supplies an id belonging to a different course.</p>
 *
 * <p>Both mapping endpoints use complete-set replacement. All entries are
 * validated before anything is deleted, so a rejected request writes nothing;
 * the delete and insert then run in one transaction.</p>
 */
@Service
@RequiredArgsConstructor
public class CourseObeManagementService {

    private final AuthorizationPolicyService authorizationPolicyService;
    private final CourseObeReadService courseObeReadService;
    private final CourseLevelRepository courseLevelRepository;
    private final CourseTopicRepository courseTopicRepository;
    private final CourseLearningOutcomeRepository courseLearningOutcomeRepository;
    private final LearningObjectiveRepository learningObjectiveRepository;
    private final ProgramOutcomeRepository programOutcomeRepository;
    private final BloomLevelRepository bloomLevelRepository;
    private final CloPoMappingRepository cloPoMappingRepository;
    private final LearningObjectiveCloMappingRepository learningObjectiveCloMappingRepository;
    private final AdminAuditRecorder adminAuditRecorder;

    @Transactional(readOnly = true)
    public CourseObeSnapshotResponse getSnapshot(Integer courseId, String email) {
        return courseObeReadService.getCourseObeSnapshotForOwner(courseId, email);
    }

    // ── Topics ───────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<CourseTopicResponse> listTopics(Integer courseId, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        return courseTopicRepository.findByCourseIdOrderByTopicIdAsc(courseId).stream()
                .filter(topic -> Objects.equals(courseId, topic.getCourseId()))
                .map(CourseObeManagementService::toResponse)
                .toList();
    }

    @Transactional
    public CourseTopicResponse createTopic(Integer courseId, CourseTopicRequest request, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        String name = requireName(request == null ? null : request.name(), "name");
        Long levelId = validateLevel(courseId, request.levelId());
        List<CourseTopic> existing = courseTopicRepository.findByCourseIdOrderByTopicIdAsc(courseId);
        int displayOrder = request.displayOrder() == null
                ? existing.stream().map(CourseTopic::getDisplayOrder)
                        .filter(Objects::nonNull).max(Integer::compareTo).orElse(0) + 1
                : requireDisplayOrder(request.displayOrder());
        LocalDateTime now = LocalDateTime.now();
        CourseTopic saved = courseTopicRepository.save(CourseTopic.builder()
                .courseId(courseId)
                .levelId(levelId)
                .name(name)
                .description(trimToNull(request.description()))
                .displayOrder(displayOrder)
                .active(request.active() == null ? Boolean.TRUE : request.active())
                .createdAt(now)
                .updatedAt(now)
                .build());
        adminAuditRecorder.record("COURSE_TOPIC", saved.getTopicId(), "COURSE_TOPIC_CREATED",
                null, topicSnapshot(saved), "Course " + courseId);
        return toResponse(saved);
    }

    @Transactional
    public CourseTopicResponse updateTopic(Integer courseId, Long topicId, CourseTopicRequest request, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        CourseTopic topic = requireTopic(courseId, topicId);
        String name = requireName(request == null ? null : request.name(), "name");
        Long levelId = validateLevel(courseId, request.levelId());
        int displayOrder = request.displayOrder() == null
                ? (topic.getDisplayOrder() == null ? 1 : topic.getDisplayOrder())
                : requireDisplayOrder(request.displayOrder());
        Map<String, Object> before = topicSnapshot(topic);
        topic.setName(name);
        topic.setDescription(trimToNull(request.description()));
        topic.setLevelId(levelId);
        topic.setDisplayOrder(displayOrder);
        if (request.active() != null) {
            topic.setActive(request.active());
        }
        topic.setUpdatedAt(LocalDateTime.now());
        CourseTopic saved = courseTopicRepository.save(topic);
        adminAuditRecorder.record("COURSE_TOPIC", topicId, "COURSE_TOPIC_UPDATED",
                before, topicSnapshot(saved), "Course " + courseId);
        return toResponse(saved);
    }

    @Transactional
    public void deleteTopic(Integer courseId, Long topicId, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        CourseTopic topic = requireTopic(courseId, topicId);
        long objectives = learningObjectiveRepository.countByTopicId(topicId);
        if (objectives > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This topic is referenced by " + objectives
                            + " learning objective(s). Move or delete those objectives first.");
        }
        Map<String, Object> before = topicSnapshot(topic);
        courseTopicRepository.delete(topic);
        adminAuditRecorder.record("COURSE_TOPIC", topicId, "COURSE_TOPIC_DELETED",
                before, null, "Course " + courseId);
    }

    // ── Course learning outcomes ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<CourseLearningOutcomeResponse> listClos(Integer courseId, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        return courseLearningOutcomeRepository.findByCourseIdOrderByCloIdAsc(courseId).stream()
                .filter(clo -> Objects.equals(courseId, clo.getCourseId()))
                .map(CourseObeManagementService::toResponse)
                .toList();
    }

    @Transactional
    public CourseLearningOutcomeResponse createClo(Integer courseId, CourseLearningOutcomeRequest request, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        String code = requireName(request == null ? null : request.code(), "code");
        String title = requireName(request.title(), "title");
        if (courseLearningOutcomeRepository.existsByCourseIdAndCodeIgnoreCase(courseId, code)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A course learning outcome with code " + code + " already exists in this course");
        }
        LocalDateTime now = LocalDateTime.now();
        CourseLearningOutcome saved = courseLearningOutcomeRepository.save(CourseLearningOutcome.builder()
                .courseId(courseId)
                .code(code)
                .title(title)
                .description(trimToNull(request.description()))
                .active(request.active() == null ? Boolean.TRUE : request.active())
                .createdAt(now)
                .updatedAt(now)
                .build());
        adminAuditRecorder.record("COURSE_CLO", saved.getCloId(), "COURSE_CLO_CREATED",
                null, cloSnapshot(saved), "Course " + courseId);
        return toResponse(saved);
    }

    @Transactional
    public CourseLearningOutcomeResponse updateClo(Integer courseId, Long cloId,
                                                   CourseLearningOutcomeRequest request, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        CourseLearningOutcome clo = requireClo(courseId, cloId);
        String code = requireName(request == null ? null : request.code(), "code");
        String title = requireName(request.title(), "title");
        if (courseLearningOutcomeRepository.existsByCourseIdAndCodeIgnoreCaseAndCloIdNot(courseId, code, cloId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A course learning outcome with code " + code + " already exists in this course");
        }
        Map<String, Object> before = cloSnapshot(clo);
        clo.setCode(code);
        clo.setTitle(title);
        clo.setDescription(trimToNull(request.description()));
        if (request.active() != null) {
            clo.setActive(request.active());
        }
        clo.setUpdatedAt(LocalDateTime.now());
        CourseLearningOutcome saved = courseLearningOutcomeRepository.save(clo);
        adminAuditRecorder.record("COURSE_CLO", cloId, "COURSE_CLO_UPDATED",
                before, cloSnapshot(saved), "Course " + courseId);
        return toResponse(saved);
    }

    /**
     * Deleting a CLO cascades its PO and objective mappings at the database
     * level (V095 uses {@code ON DELETE CASCADE}). That is the intended
     * semantics: the mappings are associations of this outcome, not content.
     */
    @Transactional
    public void deleteClo(Integer courseId, Long cloId, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        CourseLearningOutcome clo = requireClo(courseId, cloId);
        Map<String, Object> before = cloSnapshot(clo);
        courseLearningOutcomeRepository.delete(clo);
        adminAuditRecorder.record("COURSE_CLO", cloId, "COURSE_CLO_DELETED",
                before, null, "Course " + courseId + "; dependent mappings cascaded");
    }

    @Transactional
    public List<CloPoMappingResponse> replaceCloPoMappings(Integer courseId, Long cloId,
                                                           CloPoMappingSetRequest request, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        CourseLearningOutcome clo = requireClo(courseId, cloId);
        Long resolvedCloId = clo.getCloId();
        List<CloPoMappingEntry> entries = request == null ? null : request.mappings();
        if (entries == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "mappings is required");
        }
        Set<Long> seenPoIds = new LinkedHashSet<>();
        List<CloPoMapping> replacement = new ArrayList<>(entries.size());
        LocalDateTime now = LocalDateTime.now();
        for (CloPoMappingEntry entry : entries) {
            if (entry == null || entry.poId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Each mapping needs a poId");
            }
            Long poId = entry.poId();
            if (!seenPoIds.add(poId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Duplicate mapping for program outcome " + poId);
            }
            ProgramOutcome po = programOutcomeRepository.findById(poId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Program outcome " + poId + " does not exist"));
            if (!Boolean.TRUE.equals(po.getActive())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Program outcome " + poId + " is inactive and cannot be mapped");
            }
            BigDecimal weight = validateWeight(entry.weight());
            replacement.add(CloPoMapping.builder()
                    .cloId(resolvedCloId)
                    .poId(poId)
                    .weight(weight)
                    .createdAt(now)
                    .build());
        }

        List<Map<String, Object>> before = cloPoMappingRepository.findByCloIdOrderByMappingIdAsc(resolvedCloId)
                .stream().map(CourseObeManagementService::mappingSnapshot).toList();
        cloPoMappingRepository.deleteByCloIdBulk(resolvedCloId);
        if (!replacement.isEmpty()) {
            cloPoMappingRepository.saveAll(replacement);
        }
        List<CloPoMappingResponse> after = cloPoMappingRepository.findByCloIdOrderByMappingIdAsc(resolvedCloId)
                .stream().map(CourseObeManagementService::toResponse).toList();
        adminAuditRecorder.record("CLO_PO_MAPPING", resolvedCloId, "CLO_PO_MAPPINGS_REPLACED",
                before, after.stream().map(m -> Map.of("poId", m.poId(),
                        "weight", m.weight() == null ? "" : m.weight().toPlainString())).toList(),
                "Course " + courseId);
        return after;
    }

    // ── Learning objectives ──────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<LearningObjectiveResponse> listObjectives(Integer courseId, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        return learningObjectiveRepository.findByCourseIdOrderByObjectiveIdAsc(courseId).stream()
                .filter(objective -> Objects.equals(courseId, objective.getCourseId()))
                .map(CourseObeManagementService::toResponse)
                .toList();
    }

    @Transactional
    public LearningObjectiveResponse createObjective(Integer courseId, LearningObjectiveRequest request, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        String title = requireName(request == null ? null : request.title(), "title");
        Long topicId = validateTopic(courseId, request.topicId());
        Long bloomId = validateBloom(request.bloomId());
        LocalDateTime now = LocalDateTime.now();
        LearningObjective saved = learningObjectiveRepository.save(LearningObjective.builder()
                .courseId(courseId)
                .topicId(topicId)
                .bloomId(bloomId)
                .code(optionalCode(request.code()))
                .title(title)
                .description(trimToNull(request.description()))
                .active(request.active() == null ? Boolean.TRUE : request.active())
                .createdAt(now)
                .updatedAt(now)
                .build());
        adminAuditRecorder.record("LEARNING_OBJECTIVE", saved.getObjectiveId(), "LEARNING_OBJECTIVE_CREATED",
                null, objectiveSnapshot(saved), "Course " + courseId);
        return toResponse(saved);
    }

    @Transactional
    public LearningObjectiveResponse updateObjective(Integer courseId, Long objectiveId,
                                                     LearningObjectiveRequest request, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        LearningObjective objective = requireObjective(courseId, objectiveId);
        String title = requireName(request == null ? null : request.title(), "title");
        Long topicId = validateTopic(courseId, request.topicId());
        Long bloomId = validateBloom(request.bloomId());
        Map<String, Object> before = objectiveSnapshot(objective);
        objective.setTitle(title);
        objective.setDescription(trimToNull(request.description()));
        objective.setCode(optionalCode(request.code()));
        objective.setTopicId(topicId);
        objective.setBloomId(bloomId);
        if (request.active() != null) {
            objective.setActive(request.active());
        }
        objective.setUpdatedAt(LocalDateTime.now());
        LearningObjective saved = learningObjectiveRepository.save(objective);
        adminAuditRecorder.record("LEARNING_OBJECTIVE", objectiveId, "LEARNING_OBJECTIVE_UPDATED",
                before, objectiveSnapshot(saved), "Course " + courseId);
        return toResponse(saved);
    }

    @Transactional
    public void deleteObjective(Integer courseId, Long objectiveId, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        LearningObjective objective = requireObjective(courseId, objectiveId);
        Map<String, Object> before = objectiveSnapshot(objective);
        learningObjectiveRepository.delete(objective);
        adminAuditRecorder.record("LEARNING_OBJECTIVE", objectiveId, "LEARNING_OBJECTIVE_DELETED",
                before, null, "Course " + courseId + "; dependent CLO mappings cascaded");
    }

    @Transactional
    public List<LearningObjectiveCloMappingResponse> replaceObjectiveCloMappings(
            Integer courseId, Long objectiveId, ObjectiveCloMappingSetRequest request, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        LearningObjective objective = requireObjective(courseId, objectiveId);
        Long resolvedObjectiveId = objective.getObjectiveId();
        List<Long> cloIds = request == null ? null : request.cloIds();
        if (cloIds == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "cloIds is required");
        }
        Set<Long> seen = new LinkedHashSet<>();
        List<LearningObjectiveCloMapping> replacement = new ArrayList<>(cloIds.size());
        LocalDateTime now = LocalDateTime.now();
        for (Long cloId : cloIds) {
            if (cloId == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Each mapping needs a cloId");
            }
            if (!seen.add(cloId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Duplicate mapping for course learning outcome " + cloId);
            }
            CourseLearningOutcome clo = courseLearningOutcomeRepository
                    .findByCloIdAndCourseId(cloId, courseId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Course learning outcome " + cloId + " does not belong to this course"));
            if (!Boolean.TRUE.equals(clo.getActive())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Course learning outcome " + cloId + " is inactive and cannot be mapped");
            }
            replacement.add(LearningObjectiveCloMapping.builder()
                    .objectiveId(resolvedObjectiveId)
                    .cloId(cloId)
                    .createdAt(now)
                    .build());
        }

        List<Map<String, Object>> before = learningObjectiveCloMappingRepository
                .findByObjectiveIdOrderByMappingIdAsc(resolvedObjectiveId)
                .stream().map(CourseObeManagementService::objectiveMappingSnapshot).toList();
        learningObjectiveCloMappingRepository.deleteByObjectiveIdBulk(resolvedObjectiveId);
        if (!replacement.isEmpty()) {
            learningObjectiveCloMappingRepository.saveAll(replacement);
        }
        List<LearningObjectiveCloMappingResponse> after = learningObjectiveCloMappingRepository
                .findByObjectiveIdOrderByMappingIdAsc(resolvedObjectiveId)
                .stream().map(CourseObeManagementService::toResponse).toList();
        adminAuditRecorder.record("OBJECTIVE_CLO_MAPPING", resolvedObjectiveId, "OBJECTIVE_CLO_MAPPINGS_REPLACED",
                before, after.stream().map(m -> Map.of("cloId", m.cloId())).toList(),
                "Course " + courseId);
        return after;
    }

    // ── Validation helpers ───────────────────────────────────────────────────

    private CourseTopic requireTopic(Integer courseId, Long topicId) {
        return courseTopicRepository.findByTopicIdAndCourseId(topicId, courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Course topic not found in this course"));
    }

    private CourseLearningOutcome requireClo(Integer courseId, Long cloId) {
        return courseLearningOutcomeRepository.findByCloIdAndCourseId(cloId, courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Course learning outcome not found in this course"));
    }

    private LearningObjective requireObjective(Integer courseId, Long objectiveId) {
        return learningObjectiveRepository.findById(objectiveId)
                .filter(objective -> Objects.equals(courseId, objective.getCourseId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Learning objective not found in this course"));
    }

    private Long validateLevel(Integer courseId, Long levelId) {
        if (levelId == null) {
            return null;
        }
        courseLevelRepository.findByLevelIdAndCourse_CourseId(levelId, courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Level " + levelId + " does not belong to this course"));
        return levelId;
    }

    private Long validateTopic(Integer courseId, Long topicId) {
        if (topicId == null) {
            return null;
        }
        CourseTopic topic = courseTopicRepository.findByTopicIdAndCourseId(topicId, courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Course topic " + topicId + " does not belong to this course"));
        if (!Boolean.TRUE.equals(topic.getActive())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Course topic " + topicId + " is inactive and cannot be referenced");
        }
        return topicId;
    }

    private Long validateBloom(Long bloomId) {
        if (bloomId == null) {
            return null;
        }
        BloomLevel bloom = bloomLevelRepository.findById(bloomId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Bloom level " + bloomId + " does not exist"));
        if (!Boolean.TRUE.equals(bloom.getActive())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Bloom level " + bloomId + " is inactive and cannot be referenced");
        }
        return bloomId;
    }

    private static BigDecimal validateWeight(BigDecimal weight) {
        if (weight == null) {
            return null;
        }
        if (weight.compareTo(BigDecimal.ZERO) < 0 || weight.compareTo(new BigDecimal("100")) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Mapping weight must be between 0 and 100");
        }
        return weight;
    }

    private static int requireDisplayOrder(Integer displayOrder) {
        if (displayOrder == null || displayOrder < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "displayOrder must be at least 1");
        }
        return displayOrder;
    }

    private static String requireName(String raw, String field) {
        String value = trimToNull(raw);
        if (value == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required");
        }
        if (value.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " must be at most 255 characters");
        }
        return value;
    }

    private static String optionalCode(String raw) {
        String value = trimToNull(raw);
        if (value != null && value.length() > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "code must be at most 50 characters");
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

    // ── Snapshots and DTO mapping ────────────────────────────────────────────

    private static Map<String, Object> topicSnapshot(CourseTopic topic) {
        Map<String, Object> snapshot = new java.util.LinkedHashMap<>();
        snapshot.put("topicId", topic.getTopicId());
        snapshot.put("courseId", topic.getCourseId());
        snapshot.put("levelId", topic.getLevelId());
        snapshot.put("name", topic.getName());
        snapshot.put("displayOrder", topic.getDisplayOrder());
        snapshot.put("active", Boolean.TRUE.equals(topic.getActive()));
        return snapshot;
    }

    private static Map<String, Object> cloSnapshot(CourseLearningOutcome clo) {
        Map<String, Object> snapshot = new java.util.LinkedHashMap<>();
        snapshot.put("cloId", clo.getCloId());
        snapshot.put("courseId", clo.getCourseId());
        snapshot.put("code", clo.getCode());
        snapshot.put("title", clo.getTitle());
        snapshot.put("active", Boolean.TRUE.equals(clo.getActive()));
        return snapshot;
    }

    private static Map<String, Object> objectiveSnapshot(LearningObjective objective) {
        Map<String, Object> snapshot = new java.util.LinkedHashMap<>();
        snapshot.put("objectiveId", objective.getObjectiveId());
        snapshot.put("courseId", objective.getCourseId());
        snapshot.put("topicId", objective.getTopicId());
        snapshot.put("bloomId", objective.getBloomId());
        snapshot.put("code", objective.getCode());
        snapshot.put("title", objective.getTitle());
        snapshot.put("active", Boolean.TRUE.equals(objective.getActive()));
        return snapshot;
    }

    private static Map<String, Object> mappingSnapshot(CloPoMapping mapping) {
        Map<String, Object> snapshot = new java.util.LinkedHashMap<>();
        snapshot.put("poId", mapping.getPoId());
        snapshot.put("weight", mapping.getWeight() == null ? null : mapping.getWeight().toPlainString());
        return snapshot;
    }

    private static Map<String, Object> objectiveMappingSnapshot(LearningObjectiveCloMapping mapping) {
        Map<String, Object> snapshot = new java.util.LinkedHashMap<>();
        snapshot.put("cloId", mapping.getCloId());
        return snapshot;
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

    private static LearningObjectiveResponse toResponse(LearningObjective entity) {
        return new LearningObjectiveResponse(
                entity.getObjectiveId(), entity.getCourseId(), entity.getTopicId(),
                entity.getBloomId(), entity.getCode(), entity.getTitle(),
                entity.getDescription(), entity.getActive());
    }

    private static CloPoMappingResponse toResponse(CloPoMapping entity) {
        return new CloPoMappingResponse(
                entity.getMappingId(), entity.getCloId(), entity.getPoId(), entity.getWeight());
    }

    private static LearningObjectiveCloMappingResponse toResponse(LearningObjectiveCloMapping entity) {
        return new LearningObjectiveCloMappingResponse(
                entity.getMappingId(), entity.getObjectiveId(), entity.getCloId());
    }
}
