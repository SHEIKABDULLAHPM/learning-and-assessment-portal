package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import com.miniprojects.learnandassessportal.model.PracticeSubmission;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.PracticeProblemRepository;
import com.miniprojects.learnandassessportal.repository.PracticeSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class PracticeSubmissionService {

    private final PracticeSubmissionRepository submissionRepository;
    private final PracticeProblemRepository problemRepository;
    private final UserRepository userRepository;

    @Transactional
    public PracticeSubmission submitSolution(Long problemId, Integer userId, String sourceCode, String language) {
        PracticeProblem problem = problemRepository.findById(problemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Practice problem not found"));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        PracticeSubmission submission = PracticeSubmission.builder()
                .problem(problem)
                .user(user)
                .sourceCode(sourceCode)
                .language(language)
                .status(PracticeSubmission.SubmissionStatus.PENDING)
                .passedTestCases(0)
                .totalTestCases(0)
                .score(0.0)
                .build();

        return submissionRepository.save(submission);
    }

    @Transactional(readOnly = true)
    public List<PracticeSubmission> getUserSubmissions(Integer userId) {
        return submissionRepository.findByUser_UserIdOrderBySubmittedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public List<PracticeSubmission> getProblemSubmissions(Long problemId) {
        return submissionRepository.findByProblem_ProblemIdOrderBySubmittedAtDesc(problemId);
    }
}
