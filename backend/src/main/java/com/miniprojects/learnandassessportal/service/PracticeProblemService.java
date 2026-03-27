package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import com.miniprojects.learnandassessportal.repository.PracticeProblemRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class PracticeProblemService {

    @Autowired
    private PracticeProblemRepository practiceProblemRepository;

    // ── Standalone (global) endpoints ────────────────────────────────────────

    public List<PracticeProblem> getAllProblems() {
        return practiceProblemRepository.findAllByOrderByProblemOrderAsc();
    }

    public PracticeProblem getProblemById(Long problemId) {
        return practiceProblemRepository.findById(problemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found"));
    }

    public PracticeProblem createProblem(PracticeProblem problem) {
        if (problem.getProblemOrder() == null) {
            long count = practiceProblemRepository.count();
            problem.setProblemOrder((int) count + 1);
        }
        return practiceProblemRepository.save(problem);
    }

    public PracticeProblem updateProblem(Long problemId, PracticeProblem updatedData) {
        PracticeProblem existing = practiceProblemRepository.findById(problemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found"));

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

    public void deleteProblem(Long problemId) {
        if (!practiceProblemRepository.existsById(problemId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found");
        }
        practiceProblemRepository.deleteById(problemId);
    }
}
