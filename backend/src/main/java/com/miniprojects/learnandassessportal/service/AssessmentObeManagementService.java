package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.obe.BlueprintResponse;
import com.miniprojects.learnandassessportal.dto.obe.BlueprintRowRequest;
import com.miniprojects.learnandassessportal.dto.obe.BlueprintRowResponse;
import com.miniprojects.learnandassessportal.dto.obe.BlueprintSaveRequest;
import com.miniprojects.learnandassessportal.dto.obe.BlueprintValidationResponse;
import com.miniprojects.learnandassessportal.dto.obe.QuestionObjectiveResponse;
import com.miniprojects.learnandassessportal.dto.obe.QuestionObjectiveSetRequest;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentBlueprint;
import com.miniprojects.learnandassessportal.model.AssessmentBlueprintRow;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.BloomLevel;
import com.miniprojects.learnandassessportal.model.LearningObjective;
import com.miniprojects.learnandassessportal.model.QuestionLearningObjective;
import com.miniprojects.learnandassessportal.repository.AssessmentBlueprintRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentBlueprintRowRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.BloomLevelRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveRepository;
import com.miniprojects.learnandassessportal.repository.QuestionLearningObjectiveRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Phase 5 and Phase 6 instructor OBE administration for one owned assessment:
 * question&nbsp;→&nbsp;learning-objective tagging and the versioned blueprint.
 *
 * <p>Every public method starts with {@code assertAssessmentOwner}, so only the
 * owning instructor (or an ADMIN) reaches a read or write. Questions are then
 * re-checked against the assessment in the path, and objectives against that
 * assessment's course, which closes the gap where a caller supplies an id that
 * belongs to a different assessment or course.</p>
 *
 * <p>Both tag writes and blueprint row writes use complete-set replacement. All
 * inputs are validated <em>before</em> anything is deleted, so a rejected request
 * writes nothing; the delete and insert then run in one transaction.</p>
 *
 * <p>Nothing here touches an existing question draw, score, verdict or historical
 * result. A blueprint only influences question <em>selection</em> while it is
 * {@code ACTIVE}; a paper without one keeps the exact legacy behaviour.</p>
 */
@Service
@RequiredArgsConstructor
public class AssessmentObeManagementService {

    private final AuthorizationPolicyService authorizationPolicyService;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentQuestionRepository questionRepository;
    private final LearningObjectiveRepository learningObjectiveRepository;
    private final BloomLevelRepository bloomLevelRepository;
    private final QuestionLearningObjectiveRepository questionLearningObjectiveRepository;
    private final AssessmentBlueprintRepository blueprintRepository;
    private final AssessmentBlueprintRowRepository blueprintRowRepository;
    private final BlueprintQuestionMatcher blueprintQuestionMatcher;
    private final AdminAuditRecorder adminAuditRecorder;

    // ── Phase 5: question → learning objective tagging ────────────────────────

    @Transactional(readOnly = true)
    public List<QuestionObjectiveResponse> listQuestionObjectives(Long assessmentId, Long questionId, String email) {
        Assessment assessment = requireOwnedAssessment(assessmentId, email);
        AssessmentQuestion question = requireQuestion(assessment.getAssessmentId(), questionId);
        return mapTags(List.of(question.getQuestionId()));
    }

    /**
     * Returns every tag of every question in the assessment in one pass, so the
     * tagging screen never issues a request per question.
     */
    @Transactional(readOnly = true)
    public List<QuestionObjectiveResponse> listAssessmentQuestionObjectives(Long assessmentId, String email) {
        Assessment assessment = requireOwnedAssessment(assessmentId, email);
        List<Long> questionIds = new ArrayList<>();
        for (AssessmentQuestion question
                : questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(assessment.getAssessmentId())) {
            if (question != null && question.getQuestionId() != null) {
                questionIds.add(question.getQuestionId());
            }
        }
        return mapTags(questionIds);
    }

    @Transactional
    public List<QuestionObjectiveResponse> replaceQuestionObjectives(Long assessmentId, Long questionId,
                                                                     QuestionObjectiveSetRequest request, String email) {
        Assessment assessment = requireOwnedAssessment(assessmentId, email);
        AssessmentQuestion question = requireQuestion(assessment.getAssessmentId(), questionId);
        Integer courseId = courseIdOf(assessment);
        if (courseId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This assessment is not attached to a course, so learning objectives cannot be tagged.");
        }
        List<Long> objectiveIds = request == null ? null : request.objectiveIds();
        if (objectiveIds == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "objectiveIds is required");
        }

        // Validate the complete set before any delete: a rejected request writes nothing.
        Set<Long> seen = new LinkedHashSet<>();
        List<QuestionLearningObjective> replacement = new ArrayList<>(objectiveIds.size());
        LocalDateTime now = LocalDateTime.now();
        for (Long objectiveId : objectiveIds) {
            if (objectiveId == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Each objective tag needs an objectiveId");
            }
            if (!seen.add(objectiveId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Duplicate objective tag for learning objective " + objectiveId);
            }
            LearningObjective objective = learningObjectiveRepository.findById(objectiveId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Learning objective " + objectiveId + " does not exist"));
            if (!Objects.equals(courseId, objective.getCourseId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Learning objective " + objectiveId + " does not belong to this assessment's course");
            }
            if (!Boolean.TRUE.equals(objective.getActive())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Learning objective " + objectiveId + " is inactive and cannot be tagged");
            }
            replacement.add(QuestionLearningObjective.builder()
                    .questionId(question.getQuestionId())
                    .objectiveId(objectiveId)
                    .createdAt(now)
                    .build());
        }

        List<Map<String, Object>> before = questionLearningObjectiveRepository
                .findByQuestionIdOrderByMappingIdAsc(question.getQuestionId()).stream()
                .map(AssessmentObeManagementService::tagSnapshot).toList();
        questionLearningObjectiveRepository.deleteByQuestionIdBulk(question.getQuestionId());
        if (!replacement.isEmpty()) {
            questionLearningObjectiveRepository.saveAll(replacement);
        }
        List<QuestionObjectiveResponse> after = mapTags(List.of(question.getQuestionId()));
        adminAuditRecorder.record("QUESTION_LEARNING_OBJECTIVE", question.getQuestionId(),
                "QUESTION_OBJECTIVES_REPLACED", before,
                after.stream().map(tag -> Map.of(
                        "objectiveId", tag.objectiveId(),
                        "objectiveCode", tag.objectiveCode() == null ? "" : tag.objectiveCode())).toList(),
                "Assessment " + assessmentId);
        return after;
    }

    // ── Phase 6: blueprint ───────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<BlueprintResponse> listBlueprints(Long assessmentId, String email) {
        requireOwnedAssessment(assessmentId, email);
        List<AssessmentBlueprint> blueprints = blueprintRepository.findByAssessmentIdOrderByVersionDesc(assessmentId);
        if (blueprints.isEmpty()) {
            return List.of();
        }
        List<Long> blueprintIds = new ArrayList<>();
        for (AssessmentBlueprint blueprint : blueprints) {
            if (blueprint != null && blueprint.getBlueprintId() != null) {
                blueprintIds.add(blueprint.getBlueprintId());
            }
        }
        Map<Long, List<AssessmentBlueprintRow>> rowsByBlueprint = new HashMap<>();
        if (!blueprintIds.isEmpty()) {
            for (AssessmentBlueprintRow row : blueprintRowRepository
                    .findByBlueprintIdInOrderByBlueprintIdAscDisplayOrderAscRowIdAsc(blueprintIds)) {
                if (row != null && row.getBlueprintId() != null) {
                    rowsByBlueprint.computeIfAbsent(row.getBlueprintId(), k -> new ArrayList<>()).add(row);
                }
            }
        }
        List<BlueprintResponse> responses = new ArrayList<>(blueprints.size());
        for (AssessmentBlueprint blueprint : blueprints) {
            responses.add(toResponse(blueprint, rowsByBlueprint.getOrDefault(blueprint.getBlueprintId(), List.of())));
        }
        return responses;
    }

    @Transactional(readOnly = true)
    public BlueprintResponse getBlueprint(Long assessmentId, Long blueprintId, String email) {
        requireOwnedAssessment(assessmentId, email);
        AssessmentBlueprint blueprint = requireBlueprint(assessmentId, blueprintId);
        return toResponse(blueprint,
                blueprintRowRepository.findByBlueprintIdOrderByDisplayOrderAscRowIdAsc(blueprintId));
    }

    /**
     * The blueprint currently driving the draw, or {@code null} when the paper has
     * none. A read-only endpoint returns 204 for {@code null}.
     */
    @Transactional(readOnly = true)
    public BlueprintResponse getActiveBlueprint(Long assessmentId, String email) {
        requireOwnedAssessment(assessmentId, email);
        AssessmentBlueprint active = blueprintRepository
                .findFirstByAssessmentIdAndStatusOrderByVersionDesc(assessmentId, AssessmentBlueprint.Status.ACTIVE)
                .orElse(null);
        if (active == null) {
            return null;
        }
        return toResponse(active,
                blueprintRowRepository.findByBlueprintIdOrderByDisplayOrderAscRowIdAsc(active.getBlueprintId()));
    }

    @Transactional
    public BlueprintResponse createBlueprint(Long assessmentId, BlueprintSaveRequest request, String email) {
        Assessment assessment = requireOwnedAssessment(assessmentId, email);
        List<NormalizedRow> normalized = normalizeRows(request == null ? null : request.rows());
        ValidationOutcome outcome = validateRows(assessment, normalized);
        if (!outcome.errors().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, joinErrors(outcome.errors()));
        }
        LocalDateTime now = LocalDateTime.now();
        int version = nextVersion(assessmentId);
        AssessmentBlueprint blueprint = blueprintRepository.save(AssessmentBlueprint.builder()
                .assessmentId(assessmentId)
                .version(version)
                .status(AssessmentBlueprint.Status.DRAFT)
                .notes(trimToNull(request == null ? null : request.notes()))
                .createdBy(currentUserId(email))
                .createdAt(now)
                .updatedAt(now)
                .build());
        List<AssessmentBlueprintRow> rows = persistRows(blueprint.getBlueprintId(), normalized);
        adminAuditRecorder.record("ASSESSMENT_BLUEPRINT", blueprint.getBlueprintId(), "BLUEPRINT_CREATED",
                null, blueprintSnapshot(blueprint, rows), "Assessment " + assessmentId);
        return toResponse(blueprint, rows);
    }

    @Transactional
    public BlueprintResponse updateBlueprint(Long assessmentId, Long blueprintId,
                                             BlueprintSaveRequest request, String email) {
        Assessment assessment = requireOwnedAssessment(assessmentId, email);
        AssessmentBlueprint blueprint = requireBlueprint(assessmentId, blueprintId);
        if (blueprint.getStatus() != AssessmentBlueprint.Status.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only a draft blueprint can be edited. Archive it and create a new draft instead.");
        }
        List<NormalizedRow> normalized = normalizeRows(request == null ? null : request.rows());
        ValidationOutcome outcome = validateRows(assessment, normalized);
        if (!outcome.errors().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, joinErrors(outcome.errors()));
        }
        Map<String, Object> before = blueprintSnapshot(blueprint,
                blueprintRowRepository.findByBlueprintIdOrderByDisplayOrderAscRowIdAsc(blueprintId));
        blueprint.setNotes(trimToNull(request == null ? null : request.notes()));
        blueprint.setUpdatedAt(LocalDateTime.now());
        blueprintRepository.save(blueprint);
        blueprintRowRepository.deleteByBlueprintIdBulk(blueprintId);
        List<AssessmentBlueprintRow> rows = persistRows(blueprintId, normalized);
        adminAuditRecorder.record("ASSESSMENT_BLUEPRINT", blueprintId, "BLUEPRINT_UPDATED",
                before, blueprintSnapshot(blueprint, rows), "Assessment " + assessmentId);
        return toResponse(blueprint, rows);
    }

    /**
     * Validates a payload without writing anything, so the editor can show problems
     * before a save.
     */
    @Transactional(readOnly = true)
    public BlueprintValidationResponse validatePayload(Long assessmentId, BlueprintSaveRequest request, String email) {
        Assessment assessment = requireOwnedAssessment(assessmentId, email);
        List<NormalizedRow> normalized;
        try {
            normalized = normalizeRows(request == null ? null : request.rows());
        } catch (ResponseStatusException ex) {
            return new BlueprintValidationResponse(false, List.of(String.valueOf(ex.getReason())), List.of());
        }
        ValidationOutcome outcome = validateRows(assessment, normalized);
        return new BlueprintValidationResponse(outcome.errors().isEmpty(), outcome.errors(), outcome.warnings());
    }

    @Transactional(readOnly = true)
    public BlueprintValidationResponse validateBlueprint(Long assessmentId, Long blueprintId, String email) {
        Assessment assessment = requireOwnedAssessment(assessmentId, email);
        AssessmentBlueprint blueprint = requireBlueprint(assessmentId, blueprintId);
        List<NormalizedRow> normalized = normalizeRowsFromEntities(
                blueprintRowRepository.findByBlueprintIdOrderByDisplayOrderAscRowIdAsc(blueprintId));
        ValidationOutcome outcome = validateRows(assessment, normalized);
        return new BlueprintValidationResponse(outcome.errors().isEmpty(), outcome.errors(), outcome.warnings());
    }

    /**
     * Makes this blueprint the single {@code ACTIVE} one for the assessment. The
     * previously active blueprint is archived in the same transaction, so the draw
     * can never see two active specifications.
     */
    @Transactional
    public BlueprintResponse activateBlueprint(Long assessmentId, Long blueprintId, String email) {
        Assessment assessment = requireOwnedAssessment(assessmentId, email);
        AssessmentBlueprint blueprint = requireBlueprint(assessmentId, blueprintId);
        if (blueprint.getStatus() == AssessmentBlueprint.Status.ARCHIVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An archived blueprint cannot be activated. Create a new draft instead.");
        }
        List<AssessmentBlueprintRow> rows = blueprintRowRepository
                .findByBlueprintIdOrderByDisplayOrderAscRowIdAsc(blueprintId);
        ValidationOutcome outcome = validateRows(assessment, normalizeRowsFromEntities(rows));
        if (!outcome.errors().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, joinErrors(outcome.errors()));
        }
        LocalDateTime now = LocalDateTime.now();
        List<Map<String, Object>> archived = new ArrayList<>();
        for (AssessmentBlueprint other : blueprintRepository.findByAssessmentIdOrderByVersionDesc(assessmentId)) {
            if (other != null && !Objects.equals(other.getBlueprintId(), blueprintId)
                    && other.getStatus() == AssessmentBlueprint.Status.ACTIVE) {
                other.setStatus(AssessmentBlueprint.Status.ARCHIVED);
                other.setUpdatedAt(now);
                blueprintRepository.save(other);
                archived.add(Map.of("blueprintId", other.getBlueprintId(), "version", other.getVersion()));
            }
        }
        Map<String, Object> before = blueprintSnapshot(blueprint, rows);
        blueprint.setStatus(AssessmentBlueprint.Status.ACTIVE);
        blueprint.setActivatedAt(now);
        blueprint.setUpdatedAt(now);
        blueprintRepository.save(blueprint);
        adminAuditRecorder.record("ASSESSMENT_BLUEPRINT", blueprintId, "BLUEPRINT_ACTIVATED",
                before, Map.of("blueprintId", blueprintId, "status", "ACTIVE",
                        "archivedBlueprints", archived),
                "Assessment " + assessmentId);
        return toResponse(blueprint, rows);
    }

    @Transactional
    public BlueprintResponse archiveBlueprint(Long assessmentId, Long blueprintId, String email) {
        requireOwnedAssessment(assessmentId, email);
        AssessmentBlueprint blueprint = requireBlueprint(assessmentId, blueprintId);
        List<AssessmentBlueprintRow> rows = blueprintRowRepository
                .findByBlueprintIdOrderByDisplayOrderAscRowIdAsc(blueprintId);
        if (blueprint.getStatus() == AssessmentBlueprint.Status.ARCHIVED) {
            return toResponse(blueprint, rows);
        }
        Map<String, Object> before = blueprintSnapshot(blueprint, rows);
        blueprint.setStatus(AssessmentBlueprint.Status.ARCHIVED);
        blueprint.setUpdatedAt(LocalDateTime.now());
        blueprintRepository.save(blueprint);
        adminAuditRecorder.record("ASSESSMENT_BLUEPRINT", blueprintId, "BLUEPRINT_ARCHIVED",
                before, Map.of("blueprintId", blueprintId, "status", "ARCHIVED"), "Assessment " + assessmentId);
        return toResponse(blueprint, rows);
    }

    @Transactional
    public void deleteBlueprint(Long assessmentId, Long blueprintId, String email) {
        requireOwnedAssessment(assessmentId, email);
        AssessmentBlueprint blueprint = requireBlueprint(assessmentId, blueprintId);
        if (blueprint.getStatus() != AssessmentBlueprint.Status.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only a draft blueprint can be deleted. Archive an active blueprint instead.");
        }
        List<AssessmentBlueprintRow> rows = blueprintRowRepository
                .findByBlueprintIdOrderByDisplayOrderAscRowIdAsc(blueprintId);
        Map<String, Object> before = blueprintSnapshot(blueprint, rows);
        blueprintRowRepository.deleteByBlueprintIdBulk(blueprintId);
        blueprintRepository.delete(blueprint);
        adminAuditRecorder.record("ASSESSMENT_BLUEPRINT", blueprintId, "BLUEPRINT_DELETED",
                before, null, "Assessment " + assessmentId);
    }

    // ── Validation ───────────────────────────────────────────────────────────

    private ValidationOutcome validateRows(Assessment assessment, List<NormalizedRow> rows) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        if (rows.isEmpty()) {
            errors.add("A blueprint needs at least one target row.");
            return new ValidationOutcome(errors, warnings);
        }
        Long assessmentId = assessment.getAssessmentId();
        List<AssessmentQuestion> bank = questionRepository
                .findByAssessment_AssessmentIdOrderByDifficultyAsc(assessmentId);
        Integer courseId = courseIdOf(assessment);
        BlueprintQuestionMatcher.BankContext context = blueprintQuestionMatcher.buildContext(courseId, bank);

        Set<String> seenKeys = new LinkedHashSet<>();
        BigDecimal totalPercentage = BigDecimal.ZERO;
        boolean anyPercentage = false;
        int totalCount = 0;
        boolean anyCount = false;
        for (NormalizedRow row : rows) {
            String label = row.displayOrder() + "";
            String key = row.dimension() + "|" + row.refKey().toUpperCase(Locale.ROOT);
            if (!seenKeys.add(key)) {
                errors.add("Row " + label + " duplicates " + row.dimension() + " '" + row.refKey() + "'.");
                continue;
            }
            if (!blueprintQuestionMatcher.isResolvable(row.dimension(), row.refId(), row.refKey(), context)) {
                errors.add("Row " + label + ": " + row.dimension() + " '" + row.refKey()
                        + "' does not exist, is inactive, or belongs to another course.");
                continue;
            }
            List<AssessmentQuestion> candidates = blueprintQuestionMatcher.candidates(
                    row.dimension(), row.refId(), row.refKey(), bank, context);
            if (candidates.isEmpty()) {
                errors.add("Row " + label + ": no question is tagged for " + row.dimension()
                        + " '" + row.refKey() + "'. Tag at least one question first.");
            } else if (row.targetCount() != null && row.targetCount() > candidates.size()) {
                errors.add("Row " + label + " targets " + row.targetCount()
                        + " question(s) but only " + candidates.size() + " match.");
            }
            if (row.targetCount() != null) {
                totalCount += row.targetCount();
                anyCount = true;
            }
            if (row.targetPercentage() != null) {
                anyPercentage = true;
                totalPercentage = totalPercentage.add(row.targetPercentage());
            }
        }
        if (anyPercentage && totalPercentage.compareTo(new BigDecimal("100")) > 0) {
            errors.add("Target percentages add up to " + totalPercentage.toPlainString()
                    + "%, which is more than 100%.");
        } else if (anyPercentage && totalPercentage.compareTo(new BigDecimal("100")) < 0) {
            warnings.add("Target percentages add up to " + totalPercentage.toPlainString()
                    + "%, so the draw will fill the remaining places from the rest of the bank.");
        }
        if (bank.isEmpty()) {
            warnings.add("This assessment has no questions yet, so blueprint coverage cannot be evaluated.");
        } else {
            int desired = resolveDesiredTotal(assessment, rows, bank.size());
            if (anyCount && !anyPercentage && totalCount > bank.size()) {
                warnings.add("Targets add up to " + totalCount + " question(s) but the bank holds "
                        + bank.size() + "; the draw will use the whole bank.");
            }
            if (desired < bank.size()) {
                warnings.add("The blueprint covers " + desired + " of " + bank.size()
                        + " bank question(s); the remaining questions stay available as fallback.");
            }
        }
        return new ValidationOutcome(errors, warnings);
    }

    private List<NormalizedRow> normalizeRows(List<BlueprintRowRequest> requests) {
        if (requests == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "rows is required");
        }
        List<NormalizedRow> normalized = new ArrayList<>(requests.size());
        Set<String> seenKeys = new LinkedHashSet<>();
        for (int index = 0; index < requests.size(); index++) {
            BlueprintRowRequest request = requests.get(index);
            int position = index + 1;
            if (request == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Row " + position + " is empty");
            }
            String dimension = BlueprintQuestionMatcher.normalizeDimension(request.dimension());
            if (dimension == null || !BlueprintQuestionMatcher.isSupportedDimension(dimension)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Row " + position + " has an unsupported dimension '" + request.dimension()
                                + "'. Use DIFFICULTY, BLOOM, TOPIC, OBJECTIVE, CLO, QUESTION_TYPE or SECTION.");
            }
            String refKey = trimToNull(request.refKey());
            if (refKey == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Row " + position + " needs a refKey");
            }
            if (refKey.length() > 120) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Row " + position + " refKey must be at most 120 characters");
            }
            String label = trimToNull(request.label());
            if (label != null && label.length() > 255) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Row " + position + " label must be at most 255 characters");
            }
            Integer targetCount = request.targetCount();
            if (targetCount != null && targetCount < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Row " + position + " targetCount cannot be negative");
            }
            BigDecimal targetPercentage = request.targetPercentage();
            if (targetPercentage != null && (targetPercentage.compareTo(BigDecimal.ZERO) < 0
                    || targetPercentage.compareTo(new BigDecimal("100")) > 0)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Row " + position + " targetPercentage must be between 0 and 100");
            }
            Integer minCount = request.minCount();
            Integer maxCount = request.maxCount();
            if ((minCount != null && minCount < 0) || (maxCount != null && maxCount < 0)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Row " + position + " minCount and maxCount cannot be negative");
            }
            if (minCount != null && maxCount != null && minCount > maxCount) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Row " + position + " minCount cannot be greater than maxCount");
            }
            if (targetCount != null && minCount != null && targetCount < minCount) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Row " + position + " targetCount cannot be below minCount");
            }
            if (targetCount != null && maxCount != null && targetCount > maxCount) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Row " + position + " targetCount cannot be above maxCount");
            }
            if (targetCount == null && targetPercentage == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Row " + position + " needs a targetCount or a targetPercentage");
            }
            Integer displayOrder = request.displayOrder();
            if (displayOrder == null) {
                displayOrder = position;
            } else if (displayOrder < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Row " + position + " displayOrder cannot be negative");
            }
            String uniqueKey = dimension + "|" + refKey.toUpperCase(Locale.ROOT);
            if (!seenKeys.add(uniqueKey)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Row " + position + " duplicates " + dimension + " '" + refKey + "'");
            }
            normalized.add(new NormalizedRow(dimension, request.refId(), refKey, label,
                    targetCount, targetPercentage, minCount, maxCount, displayOrder));
        }
        return normalized;
    }

    private List<NormalizedRow> normalizeRowsFromEntities(List<AssessmentBlueprintRow> rows) {
        List<BlueprintRowRequest> requests = new ArrayList<>(rows.size());
        for (AssessmentBlueprintRow row : rows) {
            requests.add(new BlueprintRowRequest(row.getDimension(), row.getRefId(), row.getRefKey(),
                    row.getLabel(), row.getTargetCount(), row.getTargetPercentage(),
                    row.getMinCount(), row.getMaxCount(), row.getDisplayOrder()));
        }
        return normalizeRows(requests);
    }

    /**
     * Mirrors {@link BlueprintDrawService}'s total-target rule so the validation
     * warnings describe the draw the student will actually receive: an explicit
     * {@code questionCount} wins, then the sum of explicit row counts, then the bank.
     */
    private static int resolveDesiredTotal(Assessment assessment, List<NormalizedRow> rows, int bankSize) {
        if (assessment.getQuestionCount() != null && assessment.getQuestionCount() > 0) {
            return Math.min(assessment.getQuestionCount(), bankSize);
        }
        int explicit = 0;
        boolean anyExplicit = false;
        for (NormalizedRow row : rows) {
            if (row.targetCount() != null) {
                explicit += Math.max(row.targetCount(), 0);
                anyExplicit = true;
            }
        }
        if (anyExplicit) {
            return Math.min(explicit, bankSize);
        }
        return bankSize;
    }

    private List<AssessmentBlueprintRow> persistRows(Long blueprintId, List<NormalizedRow> rows) {
        List<AssessmentBlueprintRow> entities = new ArrayList<>(rows.size());
        LocalDateTime now = LocalDateTime.now();
        for (NormalizedRow row : rows) {
            entities.add(AssessmentBlueprintRow.builder()
                    .blueprintId(blueprintId)
                    .dimension(row.dimension())
                    .refId(row.refId())
                    .refKey(row.refKey())
                    .label(row.label())
                    .targetCount(row.targetCount())
                    .targetPercentage(row.targetPercentage())
                    .minCount(row.minCount())
                    .maxCount(row.maxCount())
                    .displayOrder(row.displayOrder())
                    .createdAt(now)
                    .build());
        }
        if (entities.isEmpty()) {
            return List.of();
        }
        return blueprintRowRepository.saveAll(entities);
    }

    // ── Lookups ──────────────────────────────────────────────────────────────

    private Assessment requireOwnedAssessment(Long assessmentId, String email) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, email);
        return assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
    }

    private AssessmentQuestion requireQuestion(Long assessmentId, Long questionId) {
        if (questionId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "questionId is required");
        }
        return questionRepository.findByQuestionIdAndAssessment_AssessmentId(questionId, assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Question not found in this assessment"));
    }

    private AssessmentBlueprint requireBlueprint(Long assessmentId, Long blueprintId) {
        if (blueprintId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "blueprintId is required");
        }
        return blueprintRepository.findById(blueprintId)
                .filter(blueprint -> Objects.equals(assessmentId, blueprint.getAssessmentId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Blueprint not found in this assessment"));
    }

    private int nextVersion(Long assessmentId) {
        List<AssessmentBlueprint> existing = blueprintRepository.findByAssessmentIdOrderByVersionDesc(assessmentId);
        if (existing.isEmpty() || existing.get(0) == null || existing.get(0).getVersion() == null) {
            return 1;
        }
        return existing.get(0).getVersion() + 1;
    }

    private Integer currentUserId(String email) {
        if (email == null) {
            return null;
        }
        return authorizationPolicyService.requireUser(email).getUserId();
    }

    private static Integer courseIdOf(Assessment assessment) {
        return assessment == null || assessment.getCourse() == null
                ? null : assessment.getCourse().getCourseId();
    }

    // ── DTO mapping ──────────────────────────────────────────────────────────

    private List<QuestionObjectiveResponse> mapTags(Collection<Long> questionIds) {
        if (questionIds == null || questionIds.isEmpty()) {
            return List.of();
        }
        List<QuestionLearningObjective> tags = questionLearningObjectiveRepository
                .findByQuestionIdInOrderByMappingIdAsc(questionIds);
        if (tags.isEmpty()) {
            return List.of();
        }
        Set<Long> objectiveIds = new LinkedHashSet<>();
        for (QuestionLearningObjective tag : tags) {
            if (tag != null && tag.getObjectiveId() != null) {
                objectiveIds.add(tag.getObjectiveId());
            }
        }
        Map<Long, LearningObjective> objectives = new HashMap<>();
        Set<Long> bloomIds = new LinkedHashSet<>();
        if (!objectiveIds.isEmpty()) {
            for (LearningObjective objective : learningObjectiveRepository.findByObjectiveIdIn(objectiveIds)) {
                if (objective != null && objective.getObjectiveId() != null) {
                    objectives.put(objective.getObjectiveId(), objective);
                    if (objective.getBloomId() != null) {
                        bloomIds.add(objective.getBloomId());
                    }
                }
            }
        }
        Map<Long, BloomLevel> blooms = new HashMap<>();
        if (!bloomIds.isEmpty()) {
            for (BloomLevel bloom : bloomLevelRepository.findAllById(bloomIds)) {
                if (bloom != null && bloom.getBloomId() != null) {
                    blooms.put(bloom.getBloomId(), bloom);
                }
            }
        }
        List<QuestionObjectiveResponse> responses = new ArrayList<>(tags.size());
        for (QuestionLearningObjective tag : tags) {
            if (tag == null || tag.getQuestionId() == null || tag.getObjectiveId() == null) {
                continue;
            }
            LearningObjective objective = objectives.get(tag.getObjectiveId());
            if (objective == null || !Boolean.TRUE.equals(objective.getActive())) {
                // A tag whose objective was deactivated is not part of the live
                // taxonomy; the next complete-set write clears it.
                continue;
            }
            BloomLevel bloom = objective.getBloomId() == null ? null : blooms.get(objective.getBloomId());
            responses.add(new QuestionObjectiveResponse(
                    tag.getMappingId(),
                    tag.getQuestionId(),
                    tag.getObjectiveId(),
                    objective.getCode(),
                    objective.getTitle(),
                    objective.getBloomId(),
                    bloom == null ? null : bloom.getCode()));
        }
        return responses;
    }

    private static BlueprintResponse toResponse(AssessmentBlueprint blueprint, List<AssessmentBlueprintRow> rows) {
        List<BlueprintRowResponse> rowResponses = new ArrayList<>(rows.size());
        for (AssessmentBlueprintRow row : rows) {
            rowResponses.add(new BlueprintRowResponse(
                    row.getRowId(), row.getDimension(), row.getRefId(), row.getRefKey(), row.getLabel(),
                    row.getTargetCount(), row.getTargetPercentage(), row.getMinCount(), row.getMaxCount(),
                    row.getDisplayOrder()));
        }
        return new BlueprintResponse(
                blueprint.getBlueprintId(),
                blueprint.getAssessmentId(),
                blueprint.getVersion(),
                blueprint.getStatus() == null ? null : blueprint.getStatus().name(),
                blueprint.getNotes(),
                blueprint.getCreatedBy(),
                blueprint.getCreatedAt(),
                blueprint.getUpdatedAt(),
                blueprint.getActivatedAt(),
                rowResponses);
    }

    private static Map<String, Object> blueprintSnapshot(AssessmentBlueprint blueprint,
                                                         List<AssessmentBlueprintRow> rows) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("blueprintId", blueprint.getBlueprintId());
        snapshot.put("assessmentId", blueprint.getAssessmentId());
        snapshot.put("version", blueprint.getVersion());
        snapshot.put("status", blueprint.getStatus() == null ? null : blueprint.getStatus().name());
        List<Map<String, Object>> rowSnapshots = new ArrayList<>();
        if (rows != null) {
            for (AssessmentBlueprintRow row : rows) {
                Map<String, Object> rowSnapshot = new LinkedHashMap<>();
                rowSnapshot.put("dimension", row.getDimension());
                rowSnapshot.put("refKey", row.getRefKey());
                rowSnapshot.put("targetCount", row.getTargetCount());
                rowSnapshot.put("targetPercentage",
                        row.getTargetPercentage() == null ? null : row.getTargetPercentage().toPlainString());
                rowSnapshots.add(rowSnapshot);
            }
        }
        snapshot.put("rows", rowSnapshots);
        return snapshot;
    }

    private static Map<String, Object> tagSnapshot(QuestionLearningObjective tag) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("questionId", tag.getQuestionId());
        snapshot.put("objectiveId", tag.getObjectiveId());
        return snapshot;
    }

    // ── Small helpers ────────────────────────────────────────────────────────

    private static String joinErrors(List<String> errors) {
        if (errors == null || errors.isEmpty()) {
            return "The blueprint is not valid";
        }
        if (errors.size() == 1) {
            return errors.get(0);
        }
        return String.join(" ", errors);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record NormalizedRow(
            String dimension,
            Long refId,
            String refKey,
            String label,
            Integer targetCount,
            BigDecimal targetPercentage,
            Integer minCount,
            Integer maxCount,
            int displayOrder
    ) {
    }

    private record ValidationOutcome(List<String> errors, List<String> warnings) {
    }
}
