package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.BloomLevel;
import com.miniprojects.learnandassessportal.model.CourseLearningOutcome;
import com.miniprojects.learnandassessportal.model.CourseTopic;
import com.miniprojects.learnandassessportal.model.LearningObjective;
import com.miniprojects.learnandassessportal.model.LearningObjectiveCloMapping;
import com.miniprojects.learnandassessportal.model.QuestionLearningObjective;
import com.miniprojects.learnandassessportal.repository.BloomLevelRepository;
import com.miniprojects.learnandassessportal.repository.CourseLearningOutcomeRepository;
import com.miniprojects.learnandassessportal.repository.CourseTopicRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveCloMappingRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveRepository;
import com.miniprojects.learnandassessportal.repository.QuestionLearningObjectiveRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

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
import java.util.function.Predicate;

/**
 * Resolves blueprint target rows to the questions in one assessment's bank.
 *
 * <p>Tagging is opt-in. A row whose dimension is {@code BLOOM}, {@code TOPIC} or
 * {@code OBJECTIVE} matches a question only when that question is tagged with an
 * objective of the right kind. Inactive taxonomy rows are ignored, so a blueprint
 * can never draw a question through a retired objective or Bloom level.</p>
 *
 * <p>The matcher is shared by blueprint validation and by the draw resolver, so
 * "the blueprint is valid" and "the blueprint actually draws those questions" are
 * decided by exactly the same code.</p>
 */
@Component
@RequiredArgsConstructor
public class BlueprintQuestionMatcher {

    public static final String DIMENSION_DIFFICULTY = "DIFFICULTY";
    public static final String DIMENSION_BLOOM = "BLOOM";
    public static final String DIMENSION_TOPIC = "TOPIC";
    public static final String DIMENSION_OBJECTIVE = "OBJECTIVE";
    public static final String DIMENSION_CLO = "CLO";
    public static final String DIMENSION_QUESTION_TYPE = "QUESTION_TYPE";
    public static final String DIMENSION_SECTION = "SECTION";

    private static final Set<String> DIMENSIONS = Set.of(
            DIMENSION_DIFFICULTY, DIMENSION_BLOOM, DIMENSION_TOPIC, DIMENSION_OBJECTIVE,
            DIMENSION_CLO, DIMENSION_QUESTION_TYPE, DIMENSION_SECTION);
    private static final Set<String> DIFFICULTIES = Set.of("EASY", "MEDIUM", "HARD");
    private static final Set<String> QUESTION_TYPES = Set.of(
            "SINGLE_ANSWER", "MULTIPLE_ANSWER", "FILL_BLANK",
            "TRUE_FALSE", "SHORT_ANSWER", "DESCRIPTIVE", "SCENARIO_BASED",
            "CODING", "LINUX");

    private final QuestionLearningObjectiveRepository questionLearningObjectiveRepository;
    private final LearningObjectiveRepository learningObjectiveRepository;
    private final LearningObjectiveCloMappingRepository objectiveCloMappingRepository;
    private final CourseLearningOutcomeRepository cloRepository;
    private final BloomLevelRepository bloomLevelRepository;
    private final CourseTopicRepository courseTopicRepository;

    /** True when the dimension name is one this matcher understands. */
    public static boolean isSupportedDimension(String dimension) {
        return dimension != null && DIMENSIONS.contains(dimension.trim().toUpperCase(Locale.ROOT));
    }

    public static String normalizeDimension(String dimension) {
        return dimension == null ? null : dimension.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * Pre-loads every tag/objective touched by the bank in a fixed number of queries,
     * so a blueprint with many rows never turns into an N+1 read.
     *
     * <p>{@code objectives} deliberately contains <em>every active objective of the
     * course</em>, not only the ones already tagged to a bank question: validation
     * must be able to accept a blueprint row that references an objective before any
     * question is tagged with it. Tags that point at an inactive, missing or
     * other-course objective are simply not resolvable and are skipped.</p>
     */
    public BankContext buildContext(Integer courseId, List<AssessmentQuestion> bank) {
        List<Long> questionIds = new ArrayList<>();
        if (bank != null) {
            for (AssessmentQuestion question : bank) {
                if (question != null && question.getQuestionId() != null) {
                    questionIds.add(question.getQuestionId());
                }
            }
        }
        Map<Long, List<Long>> objectiveIdsByQuestion = new LinkedHashMap<>();
        if (!questionIds.isEmpty()) {
            for (QuestionLearningObjective tag
                    : questionLearningObjectiveRepository.findByQuestionIdInOrderByMappingIdAsc(questionIds)) {
                if (tag == null || tag.getQuestionId() == null || tag.getObjectiveId() == null) {
                    continue;
                }
                objectiveIdsByQuestion.computeIfAbsent(tag.getQuestionId(), k -> new ArrayList<>())
                        .add(tag.getObjectiveId());
            }
        }
        Map<Long, BloomLevel> bloomsById = new HashMap<>();
        Map<String, Long> bloomIdByKey = new HashMap<>();
        for (BloomLevel bloom : bloomLevelRepository.findAllByOrderByLevelOrderAsc()) {
            if (bloom == null || bloom.getBloomId() == null || !Boolean.TRUE.equals(bloom.getActive())) {
                continue;
            }
            bloomsById.put(bloom.getBloomId(), bloom);
            if (bloom.getCode() != null) {
                bloomIdByKey.putIfAbsent(bloom.getCode().trim().toUpperCase(Locale.ROOT), bloom.getBloomId());
            }
            if (bloom.getName() != null) {
                bloomIdByKey.putIfAbsent(bloom.getName().trim().toUpperCase(Locale.ROOT), bloom.getBloomId());
            }
        }
        Map<Long, CourseTopic> topicsById = new HashMap<>();
        Map<String, Long> topicIdByKey = new HashMap<>();
        Map<Long, LearningObjective> objectives = new HashMap<>();
        Map<String, Long> objectiveIdByKey = new HashMap<>();
        Map<Long, CourseLearningOutcome> closById = new HashMap<>();
        Map<String, Long> cloIdByKey = new HashMap<>();
        Map<Long, Set<Long>> cloIdsByObjective = new HashMap<>();
        Set<Long> sectionIds = new LinkedHashSet<>();
        Set<String> sectionNames = new LinkedHashSet<>();
        if (bank != null) {
            for (AssessmentQuestion q : bank) {
                if (q != null) {
                    if (q.getSectionId() != null) sectionIds.add(q.getSectionId());
                    if (q.getEffectiveSectionName() != null) {
                        sectionNames.add(q.getEffectiveSectionName().trim().toUpperCase(Locale.ROOT));
                    }
                }
            }
        }
        if (courseId != null) {
            for (CourseTopic topic : courseTopicRepository.findByCourseIdOrderByTopicIdAsc(courseId)) {
                if (topic == null || topic.getTopicId() == null || !Boolean.TRUE.equals(topic.getActive())
                        || !Objects.equals(courseId, topic.getCourseId())) {
                    continue;
                }
                topicsById.put(topic.getTopicId(), topic);
                if (topic.getName() != null) {
                    topicIdByKey.putIfAbsent(topic.getName().trim().toUpperCase(Locale.ROOT), topic.getTopicId());
                }
            }
            for (CourseLearningOutcome clo : cloRepository.findByCourseIdOrderByCloIdAsc(courseId)) {
                if (clo == null || clo.getCloId() == null || !Boolean.TRUE.equals(clo.getActive())
                        || !Objects.equals(courseId, clo.getCourseId())) {
                    continue;
                }
                closById.put(clo.getCloId(), clo);
                if (clo.getCode() != null) {
                    cloIdByKey.putIfAbsent(clo.getCode().trim().toUpperCase(Locale.ROOT), clo.getCloId());
                }
                if (clo.getTitle() != null) {
                    cloIdByKey.putIfAbsent(clo.getTitle().trim().toUpperCase(Locale.ROOT), clo.getCloId());
                }
            }
            for (LearningObjective objective
                    : learningObjectiveRepository.findByCourseIdOrderByObjectiveIdAsc(courseId)) {
                if (objective == null || objective.getObjectiveId() == null
                        || !Boolean.TRUE.equals(objective.getActive())
                        || !Objects.equals(courseId, objective.getCourseId())) {
                    continue;
                }
                objectives.put(objective.getObjectiveId(), objective);
                if (objective.getCode() != null) {
                    objectiveIdByKey.putIfAbsent(
                            objective.getCode().trim().toUpperCase(Locale.ROOT), objective.getObjectiveId());
                }
                if (objective.getTitle() != null) {
                    objectiveIdByKey.putIfAbsent(
                            objective.getTitle().trim().toUpperCase(Locale.ROOT), objective.getObjectiveId());
                }
            }
            if (!objectives.isEmpty()) {
                for (LearningObjectiveCloMapping mapping
                        : objectiveCloMappingRepository.findByObjectiveIdInOrderByMappingIdAsc(objectives.keySet())) {
                    if (mapping != null && mapping.getObjectiveId() != null && mapping.getCloId() != null) {
                        cloIdsByObjective.computeIfAbsent(mapping.getObjectiveId(), k -> new LinkedHashSet<>())
                                .add(mapping.getCloId());
                    }
                }
            }
        }
        return new BankContext(questionIds, objectiveIdsByQuestion, objectives, bloomsById,
                bloomIdByKey, topicsById, topicIdByKey, objectiveIdByKey,
                closById, cloIdByKey, cloIdsByObjective, sectionIds, sectionNames);
    }

    /**
     * True when the row's reference names a taxonomy value this course can use, even
     * if no question is tagged with it yet. Validation uses this to tell "unknown
     * Bloom level" (an error) apart from "valid level, nothing tagged yet" (a
     * coverage warning).
     */
    public boolean isResolvable(String dimension, Long refId, String refKey, BankContext context) {
        String normalized = normalizeDimension(dimension);
        if (normalized == null || context == null) {
            return false;
        }
        switch (normalized) {
            case DIMENSION_DIFFICULTY:
                return refKey != null && DIFFICULTIES.contains(refKey.trim().toUpperCase(Locale.ROOT));
            case DIMENSION_BLOOM:
                return resolveBloomId(refId, refKey, context) != null;
            case DIMENSION_TOPIC:
                return resolveTopicId(refId, refKey, context) != null;
            case DIMENSION_OBJECTIVE:
                return resolveObjectiveId(refId, refKey, context) != null;
            case DIMENSION_CLO:
                return resolveCloId(refId, refKey, context) != null;
            case DIMENSION_QUESTION_TYPE:
                return refKey != null && QUESTION_TYPES.contains(refKey.trim().toUpperCase(Locale.ROOT));
            case DIMENSION_SECTION:
                return (refId != null && context.sectionIds().contains(refId))
                        || (refKey != null && context.sectionNames().contains(refKey.trim().toUpperCase(Locale.ROOT)));
            default:
                return false;
        }
    }

    /**
     * Returns the questions in the bank matching one row, or an empty list when the
     * row's reference cannot be resolved (the caller turns that into a validation
     * error instead of a silent empty draw).
     */
    public List<AssessmentQuestion> candidates(String dimension, Long refId, String refKey,
                                               List<AssessmentQuestion> bank, BankContext context) {
        String normalized = normalizeDimension(dimension);
        if (normalized == null || context == null || bank == null) {
            return List.of();
        }
        switch (normalized) {
            case DIMENSION_DIFFICULTY: {
                String key = refKey == null ? null : refKey.trim().toUpperCase(Locale.ROOT);
                if (key == null || !DIFFICULTIES.contains(key)) {
                    return List.of();
                }
                List<AssessmentQuestion> matches = new ArrayList<>();
                for (AssessmentQuestion question : bank) {
                    if (question != null && question.getDifficulty() != null
                            && question.getDifficulty().name().equalsIgnoreCase(key)) {
                        matches.add(question);
                    }
                }
                return matches;
            }
            case DIMENSION_BLOOM: {
                Long bloomId = resolveBloomId(refId, refKey, context);
                if (bloomId == null) {
                    return List.of();
                }
                return questionsTaggedWith(bank, context,
                        objective -> Objects.equals(bloomId, objective.getBloomId()));
            }
            case DIMENSION_TOPIC: {
                Long topicId = resolveTopicId(refId, refKey, context);
                if (topicId == null) {
                    return List.of();
                }
                return questionsTaggedWith(bank, context,
                        objective -> Objects.equals(topicId, objective.getTopicId()));
            }
            case DIMENSION_OBJECTIVE: {
                Long objectiveId = resolveObjectiveId(refId, refKey, context);
                if (objectiveId == null) {
                    return List.of();
                }
                return questionsTaggedWith(bank, context,
                        objective -> Objects.equals(objectiveId, objective.getObjectiveId()));
            }
            case DIMENSION_CLO: {
                Long cloId = resolveCloId(refId, refKey, context);
                if (cloId == null) {
                    return List.of();
                }
                return questionsTaggedWith(bank, context, objective -> {
                    Set<Long> mapped = context.cloIdsByObjective().get(objective.getObjectiveId());
                    return mapped != null && mapped.contains(cloId);
                });
            }
            case DIMENSION_QUESTION_TYPE: {
                String key = refKey == null ? null : refKey.trim().toUpperCase(Locale.ROOT);
                if (key == null || !QUESTION_TYPES.contains(key)) {
                    return List.of();
                }
                List<AssessmentQuestion> matches = new ArrayList<>();
                for (AssessmentQuestion question : bank) {
                    if (question == null) continue;
                    String qType = resolveEffectiveTypeKey(question);
                    if (key.equals(qType)) {
                        matches.add(question);
                    }
                }
                return matches;
            }
            case DIMENSION_SECTION: {
                String key = refKey == null ? null : refKey.trim().toUpperCase(Locale.ROOT);
                List<AssessmentQuestion> matches = new ArrayList<>();
                for (AssessmentQuestion question : bank) {
                    if (question == null) continue;
                    if (refId != null && Objects.equals(refId, question.getSectionId())) {
                        matches.add(question);
                    } else if (key != null && question.getEffectiveSectionName() != null
                            && key.equals(question.getEffectiveSectionName().trim().toUpperCase(Locale.ROOT))) {
                        matches.add(question);
                    }
                }
                return matches;
            }
            default:
                return List.of();
        }
    }

    private Long resolveBloomId(Long refId, String refKey, BankContext context) {
        if (refId != null) {
            return context.bloomsById().containsKey(refId) ? refId : null;
        }
        if (refKey == null) {
            return null;
        }
        return context.bloomIdByKey().get(refKey.trim().toUpperCase(Locale.ROOT));
    }

    private Long resolveTopicId(Long refId, String refKey, BankContext context) {
        if (refId != null) {
            return context.topicsById().containsKey(refId) ? refId : null;
        }
        if (refKey == null) {
            return null;
        }
        return context.topicIdByKey().get(refKey.trim().toUpperCase(Locale.ROOT));
    }

    private Long resolveObjectiveId(Long refId, String refKey, BankContext context) {
        if (refId != null) {
            return context.objectives().containsKey(refId) ? refId : null;
        }
        if (refKey == null) {
            return null;
        }
        return context.objectiveIdByKey().get(refKey.trim().toUpperCase(Locale.ROOT));
    }

    private Long resolveCloId(Long refId, String refKey, BankContext context) {
        if (refId != null) {
            return context.closById().containsKey(refId) ? refId : null;
        }
        if (refKey == null) {
            return null;
        }
        return context.cloIdByKey().get(refKey.trim().toUpperCase(Locale.ROOT));
    }

    private static String resolveEffectiveTypeKey(AssessmentQuestion question) {
        if (question.getQuestionType() != null) {
            return question.getQuestionType().name();
        }
        if (question.getSection() != null && question.getSection().getCategory() != null
                && question.getSection().getCategory().getName() != null) {
            String cat = question.getSection().getCategory().getName().trim().toUpperCase(Locale.ROOT);
            if (cat.contains("LINUX")) return "LINUX";
            if (cat.contains("PROGRAM") || cat.contains("COD")) return "CODING";
        }
        return question.getStarterCode() != null && !question.getStarterCode().isBlank() ? "CODING" : "SINGLE_ANSWER";
    }

    private List<AssessmentQuestion> questionsTaggedWith(
            List<AssessmentQuestion> bank, BankContext context, Predicate<LearningObjective> predicate) {
        List<AssessmentQuestion> matches = new ArrayList<>();
        for (AssessmentQuestion question : bank) {
            if (question == null || question.getQuestionId() == null) {
                continue;
            }
            List<Long> objectiveIds = context.objectiveIdsByQuestion().get(question.getQuestionId());
            if (objectiveIds == null) {
                continue;
            }
            boolean matched = false;
            for (Long objectiveId : objectiveIds) {
                LearningObjective objective = context.objectives().get(objectiveId);
                if (objective != null && predicate.test(objective)) {
                    matched = true;
                    break;
                }
            }
            if (matched) {
                matches.add(question);
            }
        }
        return matches;
    }

    /** Distinct question ids in the bank, in bank order. */
    public static Collection<Long> distinctQuestionIds(List<AssessmentQuestion> bank) {
        Set<Long> ids = new LinkedHashSet<>();
        if (bank != null) {
            for (AssessmentQuestion question : bank) {
                if (question != null && question.getQuestionId() != null) {
                    ids.add(question.getQuestionId());
                }
            }
        }
        return ids;
    }

    /**
     * Immutable per-bank lookup tables. Building once per request keeps blueprint
     * validation and draw resolution to a fixed number of queries.
     */
    public record BankContext(
            List<Long> questionIds,
            Map<Long, List<Long>> objectiveIdsByQuestion,
            Map<Long, LearningObjective> objectives,
            Map<Long, BloomLevel> bloomsById,
            Map<String, Long> bloomIdByKey,
            Map<Long, CourseTopic> topicsById,
            Map<String, Long> topicIdByKey,
            Map<String, Long> objectiveIdByKey,
            Map<Long, CourseLearningOutcome> closById,
            Map<String, Long> cloIdByKey,
            Map<Long, Set<Long>> cloIdsByObjective,
            Set<Long> sectionIds,
            Set<String> sectionNames
    ) {
    }
}
