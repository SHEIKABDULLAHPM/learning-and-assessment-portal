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

    public PracticeProblemService(PracticeProblemRepository practiceProblemRepository,
                                  PracticeSubmissionRepository practiceSubmissionRepository) {
        this.practiceProblemRepository = practiceProblemRepository;
        this.practiceSubmissionRepository = practiceSubmissionRepository;
    }

    // ── Standalone (global) endpoints ────────────────────────────────────────

    public List<PracticeProblem> getAllProblems() {
        return practiceProblemRepository.findAllByOrderByProblemOrderAsc();
    }

    public PracticeProblem getProblemById(Long problemId) {
        return practiceProblemRepository.findById(problemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found"));
    }

    public PracticeProblem createProblem(PracticeProblem problem) {
        ensureNotDuplicate(problem, null);
        if (problem.getProblemOrder() == null) {
            long count = practiceProblemRepository.count();
            problem.setProblemOrder((int) count + 1);
        }
        return practiceProblemRepository.save(problem);
    }

    public PracticeProblem updateProblem(Long problemId, PracticeProblem updatedData) {
        PracticeProblem existing = practiceProblemRepository.findById(problemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found"));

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
        if (updatedData.getProblemOrder() != null) {
            existing.setProblemOrder(updatedData.getProblemOrder());
        }

        return practiceProblemRepository.save(existing);
    }

    @Transactional
    public void deleteProblem(Long problemId) {
        if (!practiceProblemRepository.existsById(problemId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found");
        }
        practiceSubmissionRepository.deleteByProblem_ProblemId(problemId);
        practiceProblemRepository.deleteById(problemId);
    }

    @Transactional
    public int bulkDeleteProblems(List<Long> problemIds) {
        if (problemIds == null || problemIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No problem IDs provided");
        }

        Set<Long> uniqueIds = new HashSet<>(problemIds);
        long foundCount = practiceProblemRepository.countByProblemIdIn(uniqueIds);
        if (foundCount == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No matching problems found");
        }

        practiceSubmissionRepository.deleteByProblem_ProblemIdIn(uniqueIds);
        practiceProblemRepository.deleteAllByProblemIdIn(uniqueIds);
        return (int) foundCount;
    }

    private void ensureNotDuplicate(PracticeProblem candidate, Long excludeProblemId) {
        String candidateSignature = buildDuplicateSignature(candidate);
        List<PracticeProblem> allProblems = practiceProblemRepository.findAll();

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
