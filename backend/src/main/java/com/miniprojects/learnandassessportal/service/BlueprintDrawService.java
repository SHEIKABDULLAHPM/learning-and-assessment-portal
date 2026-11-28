package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentBlueprint;
import com.miniprojects.learnandassessportal.model.AssessmentBlueprintRow;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.repository.AssessmentBlueprintRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentBlueprintRowRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * Blueprint-aware question draw (Phase 6).
 *
 * <p>Returns a draw only when the assessment has an {@code ACTIVE} blueprint that
 * actually resolves to questions in the bank. Every other case returns
 * {@link Optional#empty()} so the caller keeps the exact legacy draw: a paper with
 * no blueprint, a paper whose blueprint was archived, and a paper whose blueprint
 * references retired taxonomy all behave byte-for-byte as before.</p>
 *
 * <p>The draw is deterministic per supplied {@link Random}, so the frozen question
 * set written by {@code AssessmentService} stays reproducible for the same attempt.
 * This service only SELECTS questions; it never mutates a question, a score or a
 * historical result.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BlueprintDrawService {

    private final AssessmentBlueprintRepository blueprintRepository;
    private final AssessmentBlueprintRowRepository blueprintRowRepository;
    private final BlueprintQuestionMatcher blueprintQuestionMatcher;

    /**
     * True when the assessment has an {@code ACTIVE} blueprint, i.e. its draw is a
     * deliberate subset of the bank rather than the legacy whole-bank behaviour.
     */
    @Transactional(readOnly = true)
    public boolean hasActiveBlueprint(Long assessmentId) {
        if (assessmentId == null) {
            return false;
        }
        return blueprintRepository
                .findFirstByAssessmentIdAndStatusOrderByVersionDesc(
                        assessmentId, AssessmentBlueprint.Status.ACTIVE)
                .isPresent();
    }

    @Transactional(readOnly = true)
    public Optional<List<AssessmentQuestion>> resolveDraw(Assessment assessment,
                                                          List<AssessmentQuestion> bank,
                                                          Random random) {
        if (assessment == null || assessment.getAssessmentId() == null || bank == null || bank.isEmpty()) {
            return Optional.empty();
        }
        AssessmentBlueprint blueprint = blueprintRepository
                .findFirstByAssessmentIdAndStatusOrderByVersionDesc(
                        assessment.getAssessmentId(), AssessmentBlueprint.Status.ACTIVE)
                .orElse(null);
        if (blueprint == null || blueprint.getBlueprintId() == null) {
            return Optional.empty();
        }
        List<AssessmentBlueprintRow> rows = blueprintRowRepository
                .findByBlueprintIdOrderByDisplayOrderAscRowIdAsc(blueprint.getBlueprintId());
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Integer courseId = assessment.getCourse() == null ? null : assessment.getCourse().getCourseId();
        BlueprintQuestionMatcher.BankContext context = blueprintQuestionMatcher.buildContext(courseId, bank);

        int totalTarget = resolveTotalTarget(assessment, rows, bank.size());
        Set<Long> selectedIds = new LinkedHashSet<>();
        for (AssessmentBlueprintRow row : rows) {
            List<AssessmentQuestion> candidates = new ArrayList<>(blueprintQuestionMatcher.candidates(
                    row.getDimension(), row.getRefId(), row.getRefKey(), bank, context));
            if (candidates.isEmpty()) {
                // A row that cannot be satisfied is skipped here; validation is what
                // refuses activation. At draw time a partially-resolvable blueprint
                // must still produce a usable paper rather than an empty one.
                continue;
            }
            candidates.removeIf(question -> question == null || question.getQuestionId() == null
                    || selectedIds.contains(question.getQuestionId()));
            int wanted = resolveRowTarget(row, totalTarget);
            if (wanted <= 0 || candidates.isEmpty()) {
                continue;
            }
            Collections.shuffle(candidates, random);
            int take = Math.min(wanted, candidates.size());
            for (int i = 0; i < take; i++) {
                selectedIds.add(candidates.get(i).getQuestionId());
            }
        }
        if (selectedIds.isEmpty()) {
            return Optional.empty();
        }
        // Fill any shortfall from the untouched bank so a blueprint never produces a
        // paper shorter than the assessment's configured question count.
        int desired = assessment.getQuestionCount() != null && assessment.getQuestionCount() > 0
                ? Math.min(assessment.getQuestionCount(), bank.size())
                : Math.min(totalTarget, bank.size());
        if (selectedIds.size() < desired) {
            List<AssessmentQuestion> remainder = new ArrayList<>();
            for (AssessmentQuestion question : bank) {
                if (question != null && question.getQuestionId() != null
                        && !selectedIds.contains(question.getQuestionId())) {
                    remainder.add(question);
                }
            }
            Collections.shuffle(remainder, random);
            int need = desired - selectedIds.size();
            for (int i = 0; i < Math.min(need, remainder.size()); i++) {
                selectedIds.add(remainder.get(i).getQuestionId());
            }
        }
        List<AssessmentQuestion> ordered = new ArrayList<>();
        for (AssessmentQuestion question : bank) {
            if (question != null && question.getQuestionId() != null
                    && selectedIds.contains(question.getQuestionId())) {
                ordered.add(question);
            }
        }
        return ordered.isEmpty() ? Optional.empty() : Optional.of(ordered);
    }

    private static int resolveTotalTarget(Assessment assessment, List<AssessmentBlueprintRow> rows, int bankSize) {
        if (assessment.getQuestionCount() != null && assessment.getQuestionCount() > 0) {
            return Math.min(assessment.getQuestionCount(), bankSize);
        }
        int explicit = 0;
        boolean anyExplicit = false;
        for (AssessmentBlueprintRow row : rows) {
            if (row.getTargetCount() != null) {
                explicit += Math.max(row.getTargetCount(), 0);
                anyExplicit = true;
            }
        }
        if (anyExplicit) {
            return Math.min(explicit, bankSize);
        }
        return bankSize;
    }

    private static int resolveRowTarget(AssessmentBlueprintRow row, int totalTarget) {
        if (row.getTargetCount() != null) {
            return Math.max(row.getTargetCount(), 0);
        }
        BigDecimal percentage = row.getTargetPercentage();
        if (percentage == null) {
            return 0;
        }
        return percentage.multiply(BigDecimal.valueOf(totalTarget))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
                .intValue();
    }
}
