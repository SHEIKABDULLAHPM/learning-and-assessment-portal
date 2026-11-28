package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.obe.BlueprintComplianceResponse;
import com.miniprojects.learnandassessportal.dto.obe.ObeAttainmentPayload;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentBlueprint;
import com.miniprojects.learnandassessportal.model.AssessmentBlueprintRow;
import com.miniprojects.learnandassessportal.model.AssessmentObeSnapshot;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.BloomLevel;
import com.miniprojects.learnandassessportal.model.CloPoMapping;
import com.miniprojects.learnandassessportal.model.CourseLearningOutcome;
import com.miniprojects.learnandassessportal.model.CourseTopic;
import com.miniprojects.learnandassessportal.model.LearningObjective;
import com.miniprojects.learnandassessportal.model.LearningObjectiveCloMapping;
import com.miniprojects.learnandassessportal.model.ProgramOutcome;
import com.miniprojects.learnandassessportal.model.QuestionLearningObjective;
import com.miniprojects.learnandassessportal.repository.AssessmentBlueprintRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentBlueprintRowRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentObeSnapshotRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.BloomLevelRepository;
import com.miniprojects.learnandassessportal.repository.CloPoMappingRepository;
import com.miniprojects.learnandassessportal.repository.CourseLearningOutcomeRepository;
import com.miniprojects.learnandassessportal.repository.CourseTopicRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveCloMappingRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveRepository;
import com.miniprojects.learnandassessportal.repository.ProgramOutcomeRepository;
import com.miniprojects.learnandassessportal.repository.QuestionLearningObjectiveRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Phase 7/8 OBE attainment: freezes the outcome picture at grading time and reads it
 * back verbatim.
 *
 * <h2>Why a snapshot</h2>
 * <p>The V090 grading snapshot already froze the marks, thresholds and category
 * statuses a result was graded against. Outcome attainment needs the same treatment:
 * it depends on the question&nbsp;→&nbsp;objective&nbsp;→&nbsp;CLO&nbsp;→&nbsp;PO
 * mapping, and an instructor re-tagging a question next semester must never rewrite
 * last semester's attainment. The payload is therefore serialized once, inside the
 * same finish transaction that writes the result, into
 * {@code assessment_obe_snapshots.obe_json}, and every report reads that row
 * verbatim. No historical row is ever recomputed.</p>
 *
 * <h2>Opt-in</h2>
 * <p>A paper is OBE-configured when it has an {@code ACTIVE} blueprint or at least one
 * question carrying an objective tag. A paper that is not configured writes
 * <em>no</em> snapshot row, so legacy papers keep byte-identical payloads and add no
 * rows. A configured paper graded from an attempt with no frozen question set is
 * recorded as {@code LEGACY} — attainment is unknown by design, never guessed.</p>
 *
 * <h2>Calculation policy (explicit, never invented)</h2>
 * <ul>
 *   <li>{@code obtained} = sum of the <em>net</em> marks the scoring engine awarded for
 *       the questions measuring the outcome (negative marking already applied).</li>
 *   <li>{@code max} = sum of the maximum marks of those same questions, but only for
 *       questions the engine counted in the denominator. A question the engine excluded
 *       (an untouched Linux task, an ungraded script awaiting manual review) contributes
 *       neither marks nor maximum, so an outcome can never be unfairly diluted.</li>
 *   <li>{@code percentage} = {@code obtained / max * 100}, clamped to 0–100 and
 *       {@code null} when {@code max} is 0. It is an aggregate ratio, never an average
 *       of per-question percentages.</li>
 *   <li>{@code thresholdPercentage} is the assessment's own configured pass percentage
 *       (the same value the result was graded against) and {@code thresholdSource} names
 *       where it came from. No attainment threshold is derived at read time.</li>
 *   <li>CLO-to-PO weights are recorded for review only and are never applied to marks:
 *       V095 defines no normalisation policy, so {@code weightsApplied} is always
 *       {@code false}.</li>
 * </ul>
 *
 * <p>Attainment is instructor-facing only. Nothing here feeds pass/fail, marks, the
 * verdict or level progression.</p>
 */
@Service
@RequiredArgsConstructor
public class AssessmentObeAttainmentService {

    /** FORMAT version of {@link ObeAttainmentPayload} — not a blueprint/taxonomy version. */
    public static final int OBE_SNAPSHOT_VERSION = 1;

    /**
     * Where {@code thresholdPercentage} came from. Recorded explicitly so a reader can
     * tell a configured pass mark from the platform default without guessing.
     */
    public static final String THRESHOLD_SOURCE_CONFIGURED = "ASSESSMENT_PASS_PERCENTAGE";
    public static final String THRESHOLD_SOURCE_DEFAULT = "DEFAULT_PASS_PERCENTAGE";

    public static final String ROW_STATUS_ATTAINED = "ATTAINED";
    public static final String ROW_STATUS_NOT_ATTAINED = "NOT_ATTAINED";
    public static final String ROW_STATUS_PENDING = "PENDING";
    public static final String ROW_STATUS_NO_DATA = "NO_DATA";

    /** The exact sentence recorded in every payload so a reader never has to infer it. */
    public static final String ATTAINMENT_POLICY =
            "Aggregate net marks of the questions measuring each outcome: obtained = SUM(net marks), "
            + "max = SUM(max marks) of the questions the scoring engine counted in the denominator "
            + "(excluded/unanswered-as-excluded questions contribute neither), percentage = obtained/max*100 "
            + "clamped to 0-100, status = ATTAINED when percentage >= thresholdPercentage, PENDING when any "
            + "measuring question is still ungraded, NO_DATA when nothing was measured. Threshold is the "
            + "assessment's own configured pass percentage. CLO-to-PO weights are recorded but never applied.";

    private final AssessmentRepository assessmentRepository;
    private final AssessmentQuestionRepository questionRepository;
    private final AssessmentBlueprintRepository blueprintRepository;
    private final AssessmentBlueprintRowRepository blueprintRowRepository;
    private final AssessmentObeSnapshotRepository snapshotRepository;
    private final QuestionLearningObjectiveRepository questionLearningObjectiveRepository;
    private final LearningObjectiveRepository learningObjectiveRepository;
    private final LearningObjectiveCloMappingRepository objectiveCloMappingRepository;
    private final CloPoMappingRepository cloPoMappingRepository;
    private final CourseLearningOutcomeRepository cloRepository;
    private final ProgramOutcomeRepository poRepository;
    private final BloomLevelRepository bloomRepository;
    private final CourseTopicRepository topicRepository;
    private final BlueprintQuestionMatcher blueprintQuestionMatcher;
    private final AuthorizationPolicyService authorizationPolicyService;
    private final ObjectMapper objectMapper;

    // ------------------------------------------------------------------
    // Write path — called from AssessmentService.finishAssessment
    // ------------------------------------------------------------------

    /**
     * One question as the scoring engine graded it. Deliberately a plain record rather
     * than an entity: the snapshot must record the marks the engine produced, not a
     * re-derivation of them.
     */
    public record GradedQuestion(
            Long questionId,
            Double obtainedMarks,
            Double maxMarks,
            boolean countedInDenominator,
            String outcome
    ) {
    }

    /**
     * True when the paper has opted into OBE: an {@code ACTIVE} blueprint or at least
     * one tagged question. Used by the finish path to decide whether to write a row at
     * all, so a legacy paper adds nothing.
     */
    @Transactional(readOnly = true)
    public boolean isObeConfigured(Long assessmentId) {
        if (assessmentId == null) {
            return false;
        }
        if (blueprintRepository
                .findFirstByAssessmentIdAndStatusOrderByVersionDesc(
                        assessmentId, AssessmentBlueprint.Status.ACTIVE)
                .isPresent()) {
            return true;
        }
        return questionLearningObjectiveRepository.countByAssessmentId(assessmentId) > 0;
    }

    /**
     * Freezes the attainment picture for one graded attempt.
     *
     * <p>Called inside the finish transaction, after the result row exists so
     * {@code result_id} can be linked. Idempotent: an attempt that already owns a
     * snapshot keeps its original frozen row rather than being rewritten.</p>
     *
     * @param frozenQuestionSet whether the attempt carried a frozen question set. When
     *                          false the row records {@code LEGACY} attainment — unknown
     *                          by design, never guessed from today's bank.
     * @return the persisted snapshot, or {@code null} when the paper is not OBE-configured
     */
    @Transactional
    public AssessmentObeSnapshot snapshotOnGrade(Assessment assessment,
                                                  Long attemptId,
                                                  Long resultId,
                                                  List<GradedQuestion> graded,
                                                  boolean frozenQuestionSet,
                                                  Integer thresholdPercentage,
                                                  String thresholdSource) {
        if (assessment == null || assessment.getAssessmentId() == null) {
            return null;
        }
        Long assessmentId = assessment.getAssessmentId();
        if (!isObeConfigured(assessmentId)) {
            return null;
        }
        if (attemptId != null && snapshotRepository.findByAttemptId(attemptId).isPresent()) {
            return null;
        }
        AssessmentBlueprint blueprint = blueprintRepository
                .findFirstByAssessmentIdAndStatusOrderByVersionDesc(
                        assessmentId, AssessmentBlueprint.Status.ACTIVE)
                .orElse(null);
        LocalDateTime capturedAt = LocalDateTime.now();
        ObeAttainmentPayload payload = frozenQuestionSet
                ? buildAvailablePayload(assessment, graded, thresholdPercentage, thresholdSource,
                        blueprint, capturedAt)
                : buildLegacyPayload(assessment, thresholdPercentage, thresholdSource, blueprint, capturedAt);
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            // Attainment is derived reporting data: a serialization failure must never
            // roll back a legitimate grading. The result still stands; only the frozen
            // attainment row is skipped.
            return null;
        }
        AssessmentObeSnapshot snapshot = AssessmentObeSnapshot.builder()
                .assessmentId(assessmentId)
                .attemptId(attemptId)
                .resultId(resultId)
                .blueprintId(blueprint != null ? blueprint.getBlueprintId() : null)
                .snapshotVersion(OBE_SNAPSHOT_VERSION)
                .obeJson(json)
                .capturedAt(capturedAt)
                .build();
        return snapshotRepository.saveAndFlush(snapshot);
    }

    // ------------------------------------------------------------------
    // Read paths
    // ------------------------------------------------------------------

    /**
     * The frozen attainment of one attempt (or one result when the attempt link is
     * unavailable). Owner-gated: only the assessment's instructor or an ADMIN may read
     * it. A paper that never wrote a snapshot answers {@code NOT_CONFIGURED} with empty
     * lists rather than a 404, so a caller can render "no outcome data" without special
     * casing a legacy paper.
     */
    @Transactional(readOnly = true)
    public ObeAttainmentPayload getAttemptAttainment(Long assessmentId, Long attemptId, Long resultId,
                                                     String email) {
        Assessment assessment = requireOwnedAssessment(assessmentId, email);
        AssessmentObeSnapshot snapshot = null;
        if (attemptId != null) {
            snapshot = snapshotRepository.findByAttemptId(attemptId).orElse(null);
        }
        if (snapshot == null && resultId != null) {
            snapshot = snapshotRepository.findByResultId(resultId).orElse(null);
        }
        if (snapshot == null) {
            return notConfiguredPayload(assessment);
        }
        return readPayload(snapshot, assessment);
    }

    /**
     * Cohort attainment for one assessment: every frozen attempt snapshot summed per
     * outcome. Because each row is already frozen, this is an aggregation of historical
     * facts — a later re-tag cannot move it. Only {@code AVAILABLE} snapshots contribute
     * marks; {@code LEGACY} ones are counted in {@code legacyAttempts} but never guessed.
     */
    @Transactional(readOnly = true)
    public ObeAttainmentPayload getAssessmentAttainment(Long assessmentId, String email) {
        Assessment assessment = requireOwnedAssessment(assessmentId, email);
        List<AssessmentObeSnapshot> snapshots =
                snapshotRepository.findByAssessmentIdOrderBySnapshotIdAsc(assessmentId);
        if (snapshots.isEmpty()) {
            return notConfiguredPayload(assessment);
        }
        List<ObeAttainmentPayload> payloads = new ArrayList<>();
        AssessmentObeSnapshot latest = null;
        for (AssessmentObeSnapshot snapshot : snapshots) {
            ObeAttainmentPayload payload = readPayload(snapshot, assessment);
            if (ObeAttainmentPayload.STATUS_AVAILABLE.equals(payload.getStatus())) {
                payloads.add(payload);
                latest = snapshot;
            }
        }
        if (payloads.isEmpty()) {
            // Configured paper, but every graded attempt predates the frozen set: report
            // the most recent LEGACY payload truthfully instead of inventing attainment.
            ObeAttainmentPayload last = readPayload(snapshots.get(snapshots.size() - 1), assessment);
            return last;
        }
        ObeAttainmentPayload reference = payloads.get(payloads.size() - 1);
        AssessmentBlueprint blueprint = latest != null && latest.getBlueprintId() != null
                ? blueprintRepository.findById(latest.getBlueprintId()).orElse(null)
                : null;
        return ObeAttainmentPayload.builder()
                .version(OBE_SNAPSHOT_VERSION)
                .capturedAt(LocalDateTime.now())
                .assessmentId(assessmentId)
                .blueprintId(latest != null ? latest.getBlueprintId() : reference.getBlueprintId())
                .blueprintVersion(blueprint != null ? blueprint.getVersion() : reference.getBlueprintVersion())
                .frozenQuestionSet(true)
                .status(ObeAttainmentPayload.STATUS_AVAILABLE)
                .thresholdPercentage(reference.getThresholdPercentage())
                .thresholdSource(reference.getThresholdSource())
                .weightsApplied(false)
                .policy(ATTAINMENT_POLICY)
                .questions(List.of())
                .objectives(mergeRows(payloads, ObeAttainmentPayload::getObjectives))
                .clos(mergeRows(payloads, ObeAttainmentPayload::getClos))
                .pos(mergeRows(payloads, ObeAttainmentPayload::getPos))
                .blooms(mergeRows(payloads, ObeAttainmentPayload::getBlooms))
                .topics(mergeRows(payloads, ObeAttainmentPayload::getTopics))
                .build();
    }

    /**
     * Blueprint coverage of the current question bank. Reads live configuration on
     * purpose — it answers "would this paper be assembled as designed today?".
     */
    @Transactional(readOnly = true)
    public BlueprintComplianceResponse getCompliance(Long assessmentId, String email) {
        requireOwnedAssessment(assessmentId, email);
        List<AssessmentQuestion> bank = questionRepository
                .findByAssessment_AssessmentIdOrderByDifficultyAsc(assessmentId);
        int bankSize = bank == null ? 0 : bank.size();
        AssessmentBlueprint blueprint = blueprintRepository
                .findFirstByAssessmentIdAndStatusOrderByVersionDesc(
                        assessmentId, AssessmentBlueprint.Status.ACTIVE)
                .orElseGet(() -> blueprintRepository.findByAssessmentIdOrderByVersionDesc(assessmentId)
                        .stream().findFirst().orElse(null));
        if (blueprint == null) {
            return new BlueprintComplianceResponse(assessmentId, null, null, "NONE",
                    bankSize, 0, 0, false, List.of());
        }
        List<AssessmentBlueprintRow> rows = blueprintRowRepository
                .findByBlueprintIdOrderByDisplayOrderAscRowIdAsc(blueprint.getBlueprintId());
        BlueprintQuestionMatcher.BankContext context = blueprintQuestionMatcher.buildContext(
                courseIdOf(assessmentId), bank == null ? List.of() : bank);
        int tagged = 0;
        if (bank != null) {
            for (AssessmentQuestion question : bank) {
                if (question == null || question.getQuestionId() == null) {
                    continue;
                }
                if (context.objectiveIdsByQuestion().get(question.getQuestionId()) != null) {
                    tagged++;
                }
            }
        }
        int targetTotal = 0;
        boolean complete = true;
        List<BlueprintComplianceResponse.Row> reportRows = new ArrayList<>();
        for (AssessmentBlueprintRow row : rows) {
            List<AssessmentQuestion> matches = blueprintQuestionMatcher.candidates(
                    row.getDimension(), row.getRefId(), row.getRefKey(),
                    bank == null ? List.of() : bank, context);
            int matching = matches.size();
            int target = row.getTargetCount() == null ? 0 : Math.max(0, row.getTargetCount());
            int gap = Math.max(0, target - matching);
            boolean satisfied = gap == 0;
            if (!satisfied) {
                complete = false;
            }
            targetTotal += target;
            reportRows.add(new BlueprintComplianceResponse.Row(
                    row.getRowId(), row.getDimension(), row.getRefId(), row.getRefKey(), row.getLabel(),
                    target, row.getMinCount(), row.getMaxCount(), matching, gap, satisfied));
        }
        return new BlueprintComplianceResponse(assessmentId, blueprint.getBlueprintId(),
                blueprint.getVersion(), blueprint.getStatus().name(), bankSize, tagged,
                targetTotal, complete, reportRows);
    }

    // ------------------------------------------------------------------
    // Payload construction
    // ------------------------------------------------------------------

    private ObeAttainmentPayload buildAvailablePayload(Assessment assessment,
                                                       List<GradedQuestion> graded,
                                                       Integer thresholdPercentage,
                                                       String thresholdSource,
                                                       AssessmentBlueprint blueprint,
                                                       LocalDateTime capturedAt) {
        Map<Long, GradedQuestion> byQuestionId = new LinkedHashMap<>();
        if (graded != null) {
            for (GradedQuestion question : graded) {
                if (question != null && question.questionId() != null) {
                    byQuestionId.putIfAbsent(question.questionId(), question);
                }
            }
        }
        Integer courseId = courseIdOf(assessment);
        Taxonomy taxonomy = loadTaxonomy(courseId, byQuestionId.keySet());

        List<ObeAttainmentPayload.QuestionTagRow> questionRows = new ArrayList<>();
        for (GradedQuestion question : byQuestionId.values()) {
            questionRows.add(ObeAttainmentPayload.QuestionTagRow.builder()
                    .questionId(question.questionId())
                    .objectiveIds(List.copyOf(taxonomy.objectivesByQuestion()
                            .getOrDefault(question.questionId(), List.of())))
                    .obtainedMarks(round(question.obtainedMarks()))
                    .maxMarks(round(question.maxMarks()))
                    .countedInDenominator(question.countedInDenominator())
                    .outcome(question.outcome())
                    .build());
        }

        int threshold = thresholdPercentage == null ? 0 : thresholdPercentage;
        return ObeAttainmentPayload.builder()
                .version(OBE_SNAPSHOT_VERSION)
                .capturedAt(capturedAt)
                .assessmentId(assessment.getAssessmentId())
                .blueprintId(blueprint != null ? blueprint.getBlueprintId() : null)
                .blueprintVersion(blueprint != null ? blueprint.getVersion() : null)
                .frozenQuestionSet(true)
                .status(ObeAttainmentPayload.STATUS_AVAILABLE)
                .thresholdPercentage(threshold)
                .thresholdSource(thresholdSource)
                .weightsApplied(false)
                .policy(ATTAINMENT_POLICY)
                .questions(questionRows)
                .objectives(buildObjectives(taxonomy, byQuestionId, threshold))
                .clos(buildClos(taxonomy, byQuestionId, threshold))
                .pos(buildPos(taxonomy, byQuestionId, threshold))
                .blooms(buildBlooms(taxonomy, byQuestionId, threshold))
                .topics(buildTopics(taxonomy, byQuestionId, threshold))
                .build();
    }

    private ObeAttainmentPayload buildLegacyPayload(Assessment assessment,
                                                    Integer thresholdPercentage,
                                                    String thresholdSource,
                                                    AssessmentBlueprint blueprint,
                                                    LocalDateTime capturedAt) {
        return ObeAttainmentPayload.builder()
                .version(OBE_SNAPSHOT_VERSION)
                .capturedAt(capturedAt)
                .assessmentId(assessment.getAssessmentId())
                .blueprintId(blueprint != null ? blueprint.getBlueprintId() : null)
                .blueprintVersion(blueprint != null ? blueprint.getVersion() : null)
                .frozenQuestionSet(false)
                .status(ObeAttainmentPayload.STATUS_LEGACY)
                .thresholdPercentage(thresholdPercentage == null ? 0 : thresholdPercentage)
                .thresholdSource(thresholdSource)
                .weightsApplied(false)
                .policy(ATTAINMENT_POLICY)
                .questions(List.of())
                .objectives(List.of())
                .clos(List.of())
                .pos(List.of())
                .blooms(List.of())
                .topics(List.of())
                .build();
    }

    private ObeAttainmentPayload notConfiguredPayload(Assessment assessment) {
        return ObeAttainmentPayload.builder()
                .version(OBE_SNAPSHOT_VERSION)
                .capturedAt(null)
                .assessmentId(assessment.getAssessmentId())
                .frozenQuestionSet(false)
                .status(ObeAttainmentPayload.STATUS_NOT_CONFIGURED)
                .thresholdPercentage(null)
                .thresholdSource(null)
                .weightsApplied(false)
                .policy(ATTAINMENT_POLICY)
                .questions(List.of())
                .objectives(List.of())
                .clos(List.of())
                .pos(List.of())
                .blooms(List.of())
                .topics(List.of())
                .build();
    }

    private ObeAttainmentPayload readPayload(AssessmentObeSnapshot snapshot, Assessment assessment) {
        if (snapshot == null || snapshot.getObeJson() == null) {
            return notConfiguredPayload(assessment);
        }
        try {
            return objectMapper.readValue(snapshot.getObeJson(), ObeAttainmentPayload.class);
        } catch (Exception ex) {
            // A snapshot written by a newer format is reported as legacy rather than
            // crashing the report; the frozen marks are never reinterpreted.
            return ObeAttainmentPayload.builder()
                    .version(snapshot.getSnapshotVersion())
                    .capturedAt(snapshot.getCapturedAt())
                    .assessmentId(assessment.getAssessmentId())
                    .blueprintId(snapshot.getBlueprintId())
                    .frozenQuestionSet(false)
                    .status(ObeAttainmentPayload.STATUS_LEGACY)
                    .weightsApplied(false)
                    .policy(ATTAINMENT_POLICY)
                    .questions(List.of())
                    .objectives(List.of())
                    .clos(List.of())
                    .pos(List.of())
                    .blooms(List.of())
                    .topics(List.of())
                    .build();
        }
    }

    // ------------------------------------------------------------------
    // Taxonomy + aggregation
    // ------------------------------------------------------------------

    /**
     * Every lookup the aggregation needs, loaded in a fixed number of queries and
     * filtered the same way the read/management services filter: inactive rows and
     * out-of-course rows are ignored, because V095 does not enforce that consistency.
     */
    private record Taxonomy(
            Map<Long, List<Long>> objectivesByQuestion,
            Map<Long, LearningObjective> objectiveById,
            Map<Long, List<Long>> closByObjective,
            Map<Long, CourseLearningOutcome> cloById,
            Map<Long, List<Long>> posByClo,
            Map<Long, ProgramOutcome> poById,
            Map<Long, BloomLevel> bloomById,
            Map<Long, CourseTopic> topicById
    ) {
    }

    private Taxonomy loadTaxonomy(Integer courseId, Collection<Long> questionIds) {
        Map<Long, List<Long>> objectivesByQuestion = new LinkedHashMap<>();
        Map<Long, LearningObjective> objectiveById = new HashMap<>();
        Map<Long, List<Long>> closByObjective = new LinkedHashMap<>();
        Map<Long, CourseLearningOutcome> cloById = new HashMap<>();
        Map<Long, List<Long>> posByClo = new LinkedHashMap<>();
        Map<Long, ProgramOutcome> poById = new HashMap<>();
        Map<Long, BloomLevel> bloomById = new HashMap<>();
        Map<Long, CourseTopic> topicById = new HashMap<>();

        // Active Bloom levels (reference table).
        for (BloomLevel bloom : bloomRepository.findAllByOrderByLevelOrderAsc()) {
            if (bloom != null && bloom.getBloomId() != null && Boolean.TRUE.equals(bloom.getActive())) {
                bloomById.put(bloom.getBloomId(), bloom);
            }
        }
        // Active POs (platform-wide reference).
        for (ProgramOutcome po : poRepository.findAllByOrderByPoIdAsc()) {
            if (po != null && po.getPoId() != null && Boolean.TRUE.equals(po.getActive())) {
                poById.put(po.getPoId(), po);
            }
        }
        if (courseId == null) {
            return new Taxonomy(objectivesByQuestion, objectiveById, closByObjective, cloById,
                    posByClo, poById, bloomById, topicById);
        }
        // Active topics of THIS course.
        for (CourseTopic topic : topicRepository.findByCourseIdOrderByTopicIdAsc(courseId)) {
            if (topic != null && topic.getTopicId() != null && Boolean.TRUE.equals(topic.getActive())
                    && Objects.equals(courseId, topic.getCourseId())) {
                topicById.put(topic.getTopicId(), topic);
            }
        }
        // Active CLOs of THIS course.
        for (CourseLearningOutcome clo : cloRepository.findByCourseIdOrderByCloIdAsc(courseId)) {
            if (clo != null && clo.getCloId() != null && Boolean.TRUE.equals(clo.getActive())
                    && Objects.equals(courseId, clo.getCourseId())) {
                cloById.put(clo.getCloId(), clo);
            }
        }
        // Active objectives of THIS course, only when their topic is active and in-course.
        for (LearningObjective objective : learningObjectiveRepository.findByCourseIdOrderByObjectiveIdAsc(courseId)) {
            if (objective == null || objective.getObjectiveId() == null
                    || !Boolean.TRUE.equals(objective.getActive())
                    || !Objects.equals(courseId, objective.getCourseId())) {
                continue;
            }
            if (objective.getTopicId() == null || !topicById.containsKey(objective.getTopicId())) {
                continue;
            }
            objectiveById.put(objective.getObjectiveId(), objective);
        }
        if (objectiveById.isEmpty()) {
            return new Taxonomy(objectivesByQuestion, objectiveById, closByObjective, cloById,
                    posByClo, poById, bloomById, topicById);
        }
        // Question tags, keeping only objectives this course can still use.
        if (questionIds != null && !questionIds.isEmpty()) {
            for (QuestionLearningObjective tag
                    : questionLearningObjectiveRepository.findByQuestionIdInOrderByMappingIdAsc(questionIds)) {
                if (tag == null || tag.getQuestionId() == null || tag.getObjectiveId() == null) {
                    continue;
                }
                if (!objectiveById.containsKey(tag.getObjectiveId())) {
                    continue;
                }
                objectivesByQuestion.computeIfAbsent(tag.getQuestionId(), k -> new ArrayList<>())
                        .add(tag.getObjectiveId());
            }
        }
        Set<Long> usedObjectiveIds = new LinkedHashSet<>();
        objectivesByQuestion.values().forEach(usedObjectiveIds::addAll);
        if (usedObjectiveIds.isEmpty()) {
            return new Taxonomy(objectivesByQuestion, objectiveById, closByObjective, cloById,
                    posByClo, poById, bloomById, topicById);
        }
        // Objective → CLO, filtered to active in-course CLOs.
        for (LearningObjectiveCloMapping mapping
                : objectiveCloMappingRepository.findByObjectiveIdInOrderByMappingIdAsc(usedObjectiveIds)) {
            if (mapping == null || mapping.getObjectiveId() == null || mapping.getCloId() == null) {
                continue;
            }
            if (!cloById.containsKey(mapping.getCloId())) {
                continue;
            }
            closByObjective.computeIfAbsent(mapping.getObjectiveId(), k -> new ArrayList<>())
                    .add(mapping.getCloId());
        }
        Set<Long> usedCloIds = new LinkedHashSet<>();
        closByObjective.values().forEach(usedCloIds::addAll);
        if (usedCloIds.isEmpty()) {
            return new Taxonomy(objectivesByQuestion, objectiveById, closByObjective, cloById,
                    posByClo, poById, bloomById, topicById);
        }
        // CLO → PO, filtered to active POs.
        for (CloPoMapping mapping : cloPoMappingRepository.findByCloIdInOrderByMappingIdAsc(usedCloIds)) {
            if (mapping == null || mapping.getCloId() == null || mapping.getPoId() == null) {
                continue;
            }
            if (!poById.containsKey(mapping.getPoId())) {
                continue;
            }
            posByClo.computeIfAbsent(mapping.getCloId(), k -> new ArrayList<>())
                    .add(mapping.getPoId());
        }
        return new Taxonomy(objectivesByQuestion, objectiveById, closByObjective, cloById,
                posByClo, poById, bloomById, topicById);
    }

    private List<ObeAttainmentPayload.AttainmentRow> buildObjectives(Taxonomy taxonomy,
                                                                    Map<Long, GradedQuestion> byQuestionId,
                                                                    int threshold) {
        Map<Long, List<Long>> questionsByObjective = invert(taxonomy.objectivesByQuestion());
        List<ObeAttainmentPayload.AttainmentRow> rows = new ArrayList<>();
        for (Map.Entry<Long, List<Long>> entry : questionsByObjective.entrySet()) {
            LearningObjective objective = taxonomy.objectiveById().get(entry.getKey());
            if (objective == null) {
                continue;
            }
            BloomLevel bloom = objective.getBloomId() == null ? null
                    : taxonomy.bloomById().get(objective.getBloomId());
            CourseTopic topic = objective.getTopicId() == null ? null
                    : taxonomy.topicById().get(objective.getTopicId());
            List<Long> cloIds = taxonomy.closByObjective().getOrDefault(objective.getObjectiveId(), List.of());
            List<Long> poIds = new ArrayList<>();
            for (Long cloId : cloIds) {
                for (Long poId : taxonomy.posByClo().getOrDefault(cloId, List.of())) {
                    if (!poIds.contains(poId)) {
                        poIds.add(poId);
                    }
                }
            }
            rows.add(aggregate(entry.getKey(), objective.getCode(), objective.getTitle(),
                    cloIds, poIds,
                    bloom != null ? bloom.getBloomId() : null,
                    bloom != null ? bloom.getCode() : null,
                    bloom != null ? bloom.getLevelOrder() : null,
                    topic != null ? topic.getTopicId() : null,
                    topic != null ? topic.getName() : null,
                    entry.getValue(), byQuestionId, threshold));
        }
        rows.sort(Comparator.comparing(ObeAttainmentPayload.AttainmentRow::getCode,
                Comparator.nullsLast(String::compareToIgnoreCase)));
        return rows;
    }

    private List<ObeAttainmentPayload.AttainmentRow> buildClos(Taxonomy taxonomy,
                                                               Map<Long, GradedQuestion> byQuestionId,
                                                               int threshold) {
        Map<Long, List<Long>> questionsByObjective = invert(taxonomy.objectivesByQuestion());
        Map<Long, List<Long>> questionsByClo = new LinkedHashMap<>();
        Map<Long, List<Long>> objectivesByClo = new LinkedHashMap<>();
        for (Map.Entry<Long, List<Long>> entry : taxonomy.closByObjective().entrySet()) {
            Long objectiveId = entry.getKey();
            List<Long> questionIds = questionsByObjective.get(objectiveId);
            if (questionIds == null) {
                continue;
            }
            for (Long cloId : entry.getValue()) {
                objectivesByClo.computeIfAbsent(cloId, k -> new ArrayList<>()).add(objectiveId);
                List<Long> target = questionsByClo.computeIfAbsent(cloId, k -> new ArrayList<>());
                for (Long questionId : questionIds) {
                    if (!target.contains(questionId)) {
                        target.add(questionId);
                    }
                }
            }
        }
        List<ObeAttainmentPayload.AttainmentRow> rows = new ArrayList<>();
        for (Map.Entry<Long, List<Long>> entry : questionsByClo.entrySet()) {
            CourseLearningOutcome clo = taxonomy.cloById().get(entry.getKey());
            if (clo == null) {
                continue;
            }
            List<Long> poIds = taxonomy.posByClo().getOrDefault(clo.getCloId(), List.of());
            rows.add(aggregate(clo.getCloId(), clo.getCode(), clo.getTitle(),
                    List.of(clo.getCloId()), poIds, null, null, null, null, null,
                    entry.getValue(), byQuestionId, threshold));
        }
        rows.sort(Comparator.comparing(ObeAttainmentPayload.AttainmentRow::getCode,
                Comparator.nullsLast(String::compareToIgnoreCase)));
        return rows;
    }

    private List<ObeAttainmentPayload.AttainmentRow> buildPos(Taxonomy taxonomy,
                                                              Map<Long, GradedQuestion> byQuestionId,
                                                              int threshold) {
        Map<Long, List<Long>> questionsByObjective = invert(taxonomy.objectivesByQuestion());
        Map<Long, List<Long>> questionsByClo = new LinkedHashMap<>();
        for (Map.Entry<Long, List<Long>> entry : taxonomy.closByObjective().entrySet()) {
            List<Long> questionIds = questionsByObjective.get(entry.getKey());
            if (questionIds == null) {
                continue;
            }
            for (Long cloId : entry.getValue()) {
                List<Long> target = questionsByClo.computeIfAbsent(cloId, k -> new ArrayList<>());
                for (Long questionId : questionIds) {
                    if (!target.contains(questionId)) {
                        target.add(questionId);
                    }
                }
            }
        }
        Map<Long, List<Long>> questionsByPo = new LinkedHashMap<>();
        Map<Long, List<Long>> closByPo = new LinkedHashMap<>();
        for (Map.Entry<Long, List<Long>> entry : taxonomy.posByClo().entrySet()) {
            Long cloId = entry.getKey();
            List<Long> questionIds = questionsByClo.get(cloId);
            if (questionIds == null) {
                continue;
            }
            for (Long poId : entry.getValue()) {
                closByPo.computeIfAbsent(poId, k -> new ArrayList<>()).add(cloId);
                List<Long> target = questionsByPo.computeIfAbsent(poId, k -> new ArrayList<>());
                for (Long questionId : questionIds) {
                    if (!target.contains(questionId)) {
                        target.add(questionId);
                    }
                }
            }
        }
        List<ObeAttainmentPayload.AttainmentRow> rows = new ArrayList<>();
        for (Map.Entry<Long, List<Long>> entry : questionsByPo.entrySet()) {
            ProgramOutcome po = taxonomy.poById().get(entry.getKey());
            if (po == null) {
                continue;
            }
            rows.add(aggregate(po.getPoId(), po.getCode(), po.getTitle(),
                    closByPo.getOrDefault(po.getPoId(), List.of()), List.of(po.getPoId()),
                    null, null, null, null, null,
                    entry.getValue(), byQuestionId, threshold));
        }
        rows.sort(Comparator.comparing(ObeAttainmentPayload.AttainmentRow::getCode,
                Comparator.nullsLast(String::compareToIgnoreCase)));
        return rows;
    }

    private List<ObeAttainmentPayload.AttainmentRow> buildBlooms(Taxonomy taxonomy,
                                                                 Map<Long, GradedQuestion> byQuestionId,
                                                                 int threshold) {
        Map<Long, List<Long>> questionsByObjective = invert(taxonomy.objectivesByQuestion());
        Map<Long, List<Long>> questionsByBloom = new LinkedHashMap<>();
        for (Map.Entry<Long, List<Long>> entry : questionsByObjective.entrySet()) {
            LearningObjective objective = taxonomy.objectiveById().get(entry.getKey());
            if (objective == null || objective.getBloomId() == null
                    || !taxonomy.bloomById().containsKey(objective.getBloomId())) {
                continue;
            }
            List<Long> target = questionsByBloom.computeIfAbsent(objective.getBloomId(), k -> new ArrayList<>());
            for (Long questionId : entry.getValue()) {
                if (!target.contains(questionId)) {
                    target.add(questionId);
                }
            }
        }
        List<ObeAttainmentPayload.AttainmentRow> rows = new ArrayList<>();
        for (Map.Entry<Long, List<Long>> entry : questionsByBloom.entrySet()) {
            BloomLevel bloom = taxonomy.bloomById().get(entry.getKey());
            if (bloom == null) {
                continue;
            }
            rows.add(aggregate(bloom.getBloomId(), bloom.getCode(), bloom.getName(),
                    List.of(), List.of(), bloom.getBloomId(), bloom.getCode(), bloom.getLevelOrder(),
                    null, null, entry.getValue(), byQuestionId, threshold));
        }
        rows.sort(Comparator.comparing(ObeAttainmentPayload.AttainmentRow::getBloomLevelOrder,
                Comparator.nullsLast(Integer::compareTo)));
        return rows;
    }

    private List<ObeAttainmentPayload.AttainmentRow> buildTopics(Taxonomy taxonomy,
                                                                 Map<Long, GradedQuestion> byQuestionId,
                                                                 int threshold) {
        Map<Long, List<Long>> questionsByObjective = invert(taxonomy.objectivesByQuestion());
        Map<Long, List<Long>> questionsByTopic = new LinkedHashMap<>();
        for (Map.Entry<Long, List<Long>> entry : questionsByObjective.entrySet()) {
            LearningObjective objective = taxonomy.objectiveById().get(entry.getKey());
            if (objective == null || objective.getTopicId() == null
                    || !taxonomy.topicById().containsKey(objective.getTopicId())) {
                continue;
            }
            List<Long> target = questionsByTopic.computeIfAbsent(objective.getTopicId(), k -> new ArrayList<>());
            for (Long questionId : entry.getValue()) {
                if (!target.contains(questionId)) {
                    target.add(questionId);
                }
            }
        }
        List<ObeAttainmentPayload.AttainmentRow> rows = new ArrayList<>();
        for (Map.Entry<Long, List<Long>> entry : questionsByTopic.entrySet()) {
            CourseTopic topic = taxonomy.topicById().get(entry.getKey());
            if (topic == null) {
                continue;
            }
            rows.add(aggregate(topic.getTopicId(), null, topic.getName(),
                    List.of(), List.of(), null, null, null,
                    topic.getTopicId(), topic.getName(), entry.getValue(), byQuestionId, threshold));
        }
        rows.sort(Comparator.comparing(ObeAttainmentPayload.AttainmentRow::getTitle,
                Comparator.nullsLast(String::compareToIgnoreCase)));
        return rows;
    }

    /**
     * One aggregate row. {@code obtained} and {@code max} are sums over the DISTINCT
     * questions measuring the outcome, so a question tagged with two objectives of the
     * same CLO is never counted twice.
     */
    private ObeAttainmentPayload.AttainmentRow aggregate(Long id,
                                                         String code,
                                                         String title,
                                                         List<Long> cloIds,
                                                         List<Long> poIds,
                                                         Long bloomId,
                                                         String bloomCode,
                                                         Integer bloomLevelOrder,
                                                         Long topicId,
                                                         String topicName,
                                                         List<Long> questionIds,
                                                         Map<Long, GradedQuestion> byQuestionId,
                                                         int threshold) {
        double obtained = 0.0d;
        double max = 0.0d;
        int graded = 0;
        int ungraded = 0;
        int unanswered = 0;
        int questionCount = 0;
        for (Long questionId : new LinkedHashSet<>(questionIds)) {
            GradedQuestion question = byQuestionId.get(questionId);
            if (question == null) {
                continue;
            }
            questionCount++;
            if (question.countedInDenominator()) {
                obtained += question.obtainedMarks() == null ? 0.0d : question.obtainedMarks();
                max += question.maxMarks() == null ? 0.0d : question.maxMarks();
            }
            String outcome = question.outcome();
            if ("UNGRADED".equalsIgnoreCase(outcome)) {
                ungraded++;
            } else if ("UNANSWERED".equalsIgnoreCase(outcome)) {
                unanswered++;
            } else {
                graded++;
            }
        }
        boolean hasData = questionCount > 0 && max > 0.0d;
        double safeObtained = hasData ? Math.max(0.0d, Math.min(obtained, max)) : 0.0d;
        Double percentage = hasData ? round(safeObtained / max * 100.0d) : null;
        String status;
        if (!hasData) {
            status = ROW_STATUS_NO_DATA;
        } else if (ungraded > 0) {
            status = ROW_STATUS_PENDING;
        } else {
            status = percentage != null && percentage >= threshold
                    ? ROW_STATUS_ATTAINED : ROW_STATUS_NOT_ATTAINED;
        }
        return ObeAttainmentPayload.AttainmentRow.builder()
                .id(id)
                .code(code)
                .title(title)
                .cloIds(cloIds == null ? List.of() : List.copyOf(cloIds))
                .poIds(poIds == null ? List.of() : List.copyOf(poIds))
                .bloomId(bloomId)
                .bloomCode(bloomCode)
                .bloomLevelOrder(bloomLevelOrder)
                .topicId(topicId)
                .topicName(topicName)
                .obtainedMarks(round(safeObtained))
                .maxMarks(round(max))
                .percentage(percentage)
                .questionCount(questionCount)
                .gradedCount(graded)
                .ungradedCount(ungraded)
                .unansweredCount(unanswered)
                .status(status)
                .build();
    }

    /** Inverts {@code question → objectives} into {@code objective → distinct questions}. */
    private static Map<Long, List<Long>> invert(Map<Long, List<Long>> byQuestion) {
        Map<Long, List<Long>> inverted = new LinkedHashMap<>();
        for (Map.Entry<Long, List<Long>> entry : byQuestion.entrySet()) {
            for (Long objectiveId : entry.getValue()) {
                List<Long> questions = inverted.computeIfAbsent(objectiveId, k -> new ArrayList<>());
                if (!questions.contains(entry.getKey())) {
                    questions.add(entry.getKey());
                }
            }
        }
        return inverted;
    }

    /**
     * Sums the per-attempt rows of one dimension. Marks add, percentages are
     * re-derived from the summed marks (never averaged), so a cohort figure stays a
     * true aggregate ratio.
     */
    private static List<ObeAttainmentPayload.AttainmentRow> mergeRows(
            List<ObeAttainmentPayload> payloads,
            java.util.function.Function<ObeAttainmentPayload, List<ObeAttainmentPayload.AttainmentRow>> extractor) {
        Map<Long, ObeAttainmentPayload.AttainmentRow> merged = new LinkedHashMap<>();
        Map<Long, double[]> totals = new LinkedHashMap<>();
        Map<Long, int[]> counts = new LinkedHashMap<>();
        for (ObeAttainmentPayload payload : payloads) {
            List<ObeAttainmentPayload.AttainmentRow> rows = extractor.apply(payload);
            if (rows == null) {
                continue;
            }
            for (ObeAttainmentPayload.AttainmentRow row : rows) {
                if (row == null || row.getId() == null) {
                    continue;
                }
                merged.putIfAbsent(row.getId(), row);
                double[] sum = totals.computeIfAbsent(row.getId(), k -> new double[2]);
                sum[0] += row.getObtainedMarks() == null ? 0.0d : row.getObtainedMarks();
                sum[1] += row.getMaxMarks() == null ? 0.0d : row.getMaxMarks();
                int[] count = counts.computeIfAbsent(row.getId(), k -> new int[4]);
                count[0] += row.getQuestionCount() == null ? 0 : row.getQuestionCount();
                count[1] += row.getGradedCount() == null ? 0 : row.getGradedCount();
                count[2] += row.getUngradedCount() == null ? 0 : row.getUngradedCount();
                count[3] += row.getUnansweredCount() == null ? 0 : row.getUnansweredCount();
            }
        }
        List<ObeAttainmentPayload.AttainmentRow> rows = new ArrayList<>();
        for (Map.Entry<Long, ObeAttainmentPayload.AttainmentRow> entry : merged.entrySet()) {
            ObeAttainmentPayload.AttainmentRow source = entry.getValue();
            double[] sum = totals.get(entry.getKey());
            int[] count = counts.get(entry.getKey());
            boolean hasData = count[0] > 0 && sum[1] > 0.0d;
            double safeObtained = hasData ? Math.max(0.0d, Math.min(sum[0], sum[1])) : 0.0d;
            Double percentage = hasData ? round(safeObtained / sum[1] * 100.0d) : null;
            String status;
            if (!hasData) {
                status = ROW_STATUS_NO_DATA;
            } else if (count[2] > 0) {
                status = ROW_STATUS_PENDING;
            } else if (source.getStatus() != null
                    && !ROW_STATUS_NO_DATA.equals(source.getStatus())
                    && !ROW_STATUS_PENDING.equals(source.getStatus())) {
                status = source.getStatus();
            } else {
                status = ROW_STATUS_NO_DATA;
            }
            rows.add(ObeAttainmentPayload.AttainmentRow.builder()
                    .id(source.getId())
                    .code(source.getCode())
                    .title(source.getTitle())
                    .cloIds(source.getCloIds())
                    .poIds(source.getPoIds())
                    .bloomId(source.getBloomId())
                    .bloomCode(source.getBloomCode())
                    .bloomLevelOrder(source.getBloomLevelOrder())
                    .topicId(source.getTopicId())
                    .topicName(source.getTopicName())
                    .obtainedMarks(round(safeObtained))
                    .maxMarks(round(sum[1]))
                    .percentage(percentage)
                    .questionCount(count[0])
                    .gradedCount(count[1])
                    .ungradedCount(count[2])
                    .unansweredCount(count[3])
                    .status(status)
                    .build());
        }
        return rows;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private Assessment requireOwnedAssessment(Long assessmentId, String email) {
        authorizationPolicyService.requireUser(email);
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Assessment not found"));
        authorizationPolicyService.assertAssessmentOwner(assessmentId, email);
        return assessment;
    }

    private Integer courseIdOf(Assessment assessment) {
        return assessment == null || assessment.getCourse() == null
                ? null : assessment.getCourse().getCourseId();
    }

    private Integer courseIdOf(Long assessmentId) {
        return assessmentRepository.findById(assessmentId)
                .map(this::courseIdOf)
                .orElse(null);
    }

    private static double round(double value) {
        return Math.round(value * 100.0d) / 100.0d;
    }

    private static Double round(Double value) {
        return value == null ? null : round(value.doubleValue());
    }

    /** Normalises a dimension name the same way the matcher does. */
    static String normalizeDimension(String dimension) {
        return dimension == null ? null : dimension.trim().toUpperCase(Locale.ROOT);
    }
}
