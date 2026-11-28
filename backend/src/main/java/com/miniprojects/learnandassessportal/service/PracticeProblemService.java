package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import com.miniprojects.learnandassessportal.repository.PracticeProblemRepository;
import com.miniprojects.learnandassessportal.repository.PracticeSubmissionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class PracticeProblemService {
    private final PracticeProblemRepository practiceProblemRepository;
    private final PracticeSubmissionRepository practiceSubmissionRepository;
    private final com.miniprojects.learnandassessportal.repository.TestCaseRepository testCaseRepository;

    public PracticeProblemService(PracticeProblemRepository practiceProblemRepository,
                                  PracticeSubmissionRepository practiceSubmissionRepository,
                                  com.miniprojects.learnandassessportal.repository.TestCaseRepository testCaseRepository) {
        this.practiceProblemRepository = practiceProblemRepository;
        this.practiceSubmissionRepository = practiceSubmissionRepository;
        this.testCaseRepository = testCaseRepository;
    }

    // ── Standalone (global) endpoints ────────────────────────────────────────

    public List<PracticeProblem> getAllProblems() {
        return practiceProblemRepository.findAllByArchivedFalseOrderByProblemOrderAsc();
    }

    public List<PracticeProblem> getPublishedProblems() {
        return practiceProblemRepository.findByIsPublishedTrueAndArchivedFalseOrderByProblemOrderAsc();
    }

    public PracticeProblem getProblemById(Long problemId) {
        PracticeProblem problem = practiceProblemRepository.findById(problemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found"));
        if (Boolean.TRUE.equals(problem.getArchived())) {
            // Archived = removed from the product. Serving it (even to an instructor)
            // would resurrect a problem the catalogue no longer contains.
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found");
        }
        return problem;
    }

    @Transactional
    public PracticeProblem togglePublishStatus(Long problemId) {
        PracticeProblem problem = getProblemById(problemId);
        boolean current = Boolean.TRUE.equals(problem.getIsPublished());
        problem.setIsPublished(!current);
        return practiceProblemRepository.save(problem);
    }

    @Transactional
    public PracticeProblem createProblem(PracticeProblem problem) {
        ensureNotDuplicate(problem, null);
        if (problem.getProblemOrder() == null) {
            long count = practiceProblemRepository.count();
            problem.setProblemOrder((int) count + 1);
        }
        if (problem.getTimeLimit() == null) {
            problem.setTimeLimit(2.0);
        }
        if (problem.getMemoryLimit() == null) {
            problem.setMemoryLimit(262144);
        }
        if (problem.getIsPublished() == null) {
            problem.setIsPublished(true);
        }
        PracticeProblem saved = practiceProblemRepository.save(problem);

        // Auto-seed default test case from sampleInput and expectedOutput if available
        if (saved.getSampleInput() != null && !saved.getSampleInput().isBlank()
                && saved.getExpectedOutput() != null && !saved.getExpectedOutput().isBlank()) {
            List<com.miniprojects.learnandassessportal.model.TestCase> existingCases =
                    testCaseRepository.findByProblem_ProblemIdOrderByTestCaseOrderAsc(saved.getProblemId());
            if (existingCases.isEmpty()) {
                com.miniprojects.learnandassessportal.model.TestCase tc =
                        com.miniprojects.learnandassessportal.model.TestCase.builder()
                                .problem(saved)
                                .input(saved.getSampleInput())
                                .expectedOutput(saved.getExpectedOutput())
                                .isHidden(false)
                                .testCaseOrder(1)
                                .build();
                testCaseRepository.save(tc);
            }
        }
        return saved;
    }

    @Transactional
    public PracticeProblem updateProblem(Long problemId, PracticeProblem updatedData) {
        PracticeProblem existing = practiceProblemRepository.findById(problemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found"));
        if (Boolean.TRUE.equals(existing.getArchived())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found");
        }

        ensureNotDuplicate(updatedData, problemId);

        existing.setTitle(updatedData.getTitle());
        existing.setDescription(updatedData.getDescription());
        existing.setDifficulty(updatedData.getDifficulty());
        existing.setPlatform(updatedData.getPlatform());
        existing.setPlatformUrl(updatedData.getPlatformUrl());
        existing.setStarterCode(updatedData.getStarterCode());
        existing.setExamples(updatedData.getExamples());
        existing.setConstraints(updatedData.getConstraints());
        existing.setSampleInput(updatedData.getSampleInput());
        existing.setExpectedOutput(updatedData.getExpectedOutput());
        existing.setTags(updatedData.getTags());
        existing.setCategory(updatedData.getCategory());
        existing.setMethodName(updatedData.getMethodName());
        existing.setReturnType(updatedData.getReturnType());
        existing.setParameterDef(updatedData.getParameterDef());
        if (updatedData.getTimeLimit() != null) {
            existing.setTimeLimit(updatedData.getTimeLimit());
        }
        if (updatedData.getIsPublished() != null) {
            existing.setIsPublished(updatedData.getIsPublished());
        }
        if (updatedData.getProblemOrder() != null) {
            existing.setProblemOrder(updatedData.getProblemOrder());
        }

        PracticeProblem saved = practiceProblemRepository.save(existing);

        // Keep default test case in sync if one exists
        if (saved.getSampleInput() != null && !saved.getSampleInput().isBlank()
                && saved.getExpectedOutput() != null && !saved.getExpectedOutput().isBlank()) {
            List<com.miniprojects.learnandassessportal.model.TestCase> existingCases =
                    testCaseRepository.findByProblem_ProblemIdOrderByTestCaseOrderAsc(saved.getProblemId());
            if (existingCases.isEmpty()) {
                com.miniprojects.learnandassessportal.model.TestCase tc =
                        com.miniprojects.learnandassessportal.model.TestCase.builder()
                                .problem(saved)
                                .input(saved.getSampleInput())
                                .expectedOutput(saved.getExpectedOutput())
                                .isHidden(false)
                                .testCaseOrder(1)
                                .build();
                testCaseRepository.save(tc);
            }
        }

        return saved;
    }

    /**
     * Result of a soft delete. The counts exist so the caller can tell the instructor
     * exactly what was preserved — the old code destroyed this information along with
     * the rows.
     */
    public record ArchiveResult(List<Long> problemIds, int archivedCount, long preservedSubmissionCount) {
    }

    /**
     * Soft-deletes one problem.
     *
     * <p>The practice library is platform-global (there is no owner column), and
     * {@code practice_submissions} stores student-owned work: their source code, score,
     * passed/total test cases and timing. Deleting the problem used to cascade those
     * rows away for every cohort at once. Archiving keeps the problem row, its test
     * cases and every submission intact while removing the problem from the catalogue,
     * and the response reports how many submissions were preserved.</p>
     */
    @Transactional
    public ArchiveResult archiveProblem(Long problemId) {
        PracticeProblem problem = practiceProblemRepository.findById(problemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found"));
        if (Boolean.TRUE.equals(problem.getArchived())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found");
        }
        long submissions = practiceSubmissionRepository.countByProblem_ProblemId(problemId);
        problem.setArchived(true);
        problem.setIsPublished(false);
        practiceProblemRepository.save(problem);
        return new ArchiveResult(List.of(problemId), 1, submissions);
    }

    /**
     * Soft-deletes a set of problems, with the same guarantees as {@link #archiveProblem}.
     * Problems that are already archived, or that do not exist, are skipped rather than
     * failing the whole batch; the result reports what actually changed.
     */
    @Transactional
    public ArchiveResult archiveProblems(List<Long> problemIds) {
        if (problemIds == null || problemIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No problem IDs provided");
        }

        Set<Long> uniqueIds = new HashSet<>(problemIds);
        List<PracticeProblem> problems = practiceProblemRepository.findByProblemIdIn(uniqueIds);
        if (problems.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No matching problems found");
        }

        List<Long> archivedIds = new java.util.ArrayList<>();
        List<PracticeProblem> toSave = new java.util.ArrayList<>();
        for (PracticeProblem problem : problems) {
            if (Boolean.TRUE.equals(problem.getArchived())) {
                continue;
            }
            problem.setArchived(true);
            problem.setIsPublished(false);
            archivedIds.add(problem.getProblemId());
            toSave.add(problem);
        }
        if (archivedIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No matching problems found");
        }
        practiceProblemRepository.saveAll(toSave);
        long submissions = practiceSubmissionRepository.countByProblem_ProblemIdIn(new HashSet<>(archivedIds));
        return new ArchiveResult(List.copyOf(archivedIds), archivedIds.size(), submissions);
    }

    private void ensureNotDuplicate(PracticeProblem candidate, Long excludeProblemId) {
        String candidateSignature = buildDuplicateSignature(candidate);
        // Compare against the ACTIVE catalogue only: an archived problem must not block
        // re-creating an equivalent problem (that is the documented remedy for archive).
        List<PracticeProblem> allProblems = practiceProblemRepository.findAllByArchivedFalseOrderByProblemOrderAsc();

        for (PracticeProblem existing : allProblems) {
            if (excludeProblemId != null && excludeProblemId.equals(existing.getProblemId())) {
                continue;
            }

            String existingSignature = buildDuplicateSignature(existing);
            if (candidateSignature.equals(existingSignature)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Duplicate practice problem detected. A similar question already exists.");
            }
        }
    }

    public static String buildDuplicateSignature(PracticeProblem problem) {
        String normalizedTitle = normalize(problem.getTitle());
        String normalizedDescription = normalize(problem.getDescription());
        String normalizedSampleInput = normalize(problem.getSampleInput());
        String normalizedExpectedOutput = normalize(problem.getExpectedOutput());
        return String.join("||", normalizedTitle, normalizedDescription, normalizedSampleInput, normalizedExpectedOutput);
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(Locale.ROOT);
    }
}
