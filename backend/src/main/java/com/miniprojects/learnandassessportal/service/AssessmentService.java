package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class AssessmentService {

    @Autowired private AssessmentRepository assessmentRepository;
    @Autowired private AssessmentQuestionRepository questionRepository;
    @Autowired private AssessmentTestCaseRepository testCaseRepository;
    @Autowired private AssessmentSlotRepository slotRepository;
    @Autowired private AssessmentSubmissionRepository submissionRepository;
    @Autowired private AssessmentResultRepository resultRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private JDoodleService jdoodleService;

    // ─── Assessment CRUD ──────────────────────────────────────────

    @Transactional
    public Assessment createAssessment(CreateAssessmentRequest request, String instructorEmail) {
        User instructor = userRepository.findByEmail(instructorEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instructor not found"));
        if (instructor.getRole() != User.Role.INSTRUCTOR) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only instructors can create assessments");
        }

        Course course = courseRepository.findById(request.getCourseId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));

        Assessment assessment = Assessment.builder()
                .title(request.getTitle())
                .description(request.getDescription())
                .course(course)
                .instructor(instructor)
                .scheduledAt(request.getScheduledAt())
                .durationMinutes(request.getDurationMinutes())
                .venue(request.getVenue())
                .totalSlots(request.getTotalSlots())
                .status(Assessment.AssessmentStatus.SCHEDULED)
                .build();

        assessment = assessmentRepository.save(assessment);

        if (request.getQuestions() != null) {
            for (AssessmentQuestionRequest qReq : request.getQuestions()) {
                addQuestionToAssessment(assessment, qReq);
            }
        }

        return assessmentRepository.findById(assessment.getAssessmentId()).orElse(assessment);
    }

    public List<Assessment> getAllAssessments() {
        return assessmentRepository.findAllByOrderByScheduledAtDesc();
    }

    public List<Assessment> getAssessmentsByInstructor(String instructorEmail) {
        return assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(instructorEmail);
    }

    public Assessment getAssessmentById(Long assessmentId) {
        return assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
    }

    public List<Assessment> getAvailableAssessments() {
        return assessmentRepository.findByStatusOrderByScheduledAtAsc(Assessment.AssessmentStatus.SCHEDULED);
    }

    public Assessment getAssessmentByCourse(Integer courseId) {
        return assessmentRepository.findFirstByCourse_CourseIdOrderByCreatedAtDesc(courseId)
                .orElse(null);
    }

    @Transactional
    public Assessment ensureAssessmentForCourse(Integer courseId, String instructorEmail) {
        // Return existing assessment if one exists for this course
        Assessment existing = getAssessmentByCourse(courseId);
        if (existing != null) return existing;

        // Otherwise create a DRAFT assessment with sensible defaults
        User instructor = userRepository.findByEmail(instructorEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instructor not found"));
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));

        Assessment assessment = Assessment.builder()
                .title(course.getTitle() + " Assessment")
                .description("Assessment for " + course.getTitle())
                .course(course)
                .instructor(instructor)
                .scheduledAt(java.time.LocalDateTime.now().plusDays(7))
                .durationMinutes(60)
                .venue("")
                .totalSlots(30)
                .status(Assessment.AssessmentStatus.DRAFT)
                .build();

        return assessmentRepository.save(assessment);
    }

    @Transactional
    public void deleteAssessment(Long assessmentId, String instructorEmail) {
        Assessment assessment = getAssessmentById(assessmentId);
        if (!assessment.getInstructor().getEmail().equals(instructorEmail)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not own this assessment");
        }
        assessmentRepository.delete(assessment);
    }

    @Transactional
    public Assessment updateAssessmentSettings(Long assessmentId, CreateAssessmentRequest request, String instructorEmail) {
        Assessment assessment = getAssessmentById(assessmentId);
        if (!assessment.getInstructor().getEmail().equals(instructorEmail)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not own this assessment");
        }

        if (request.getTitle() != null) assessment.setTitle(request.getTitle());
        if (request.getDescription() != null) assessment.setDescription(request.getDescription());
        if (request.getScheduledAt() != null) assessment.setScheduledAt(request.getScheduledAt());
        if (request.getDurationMinutes() != null) assessment.setDurationMinutes(request.getDurationMinutes());
        if (request.getVenue() != null) assessment.setVenue(request.getVenue());
        if (request.getTotalSlots() != null) assessment.setTotalSlots(request.getTotalSlots());

        // If all scheduling fields are set, promote from DRAFT to SCHEDULED
        if (assessment.getStatus() == Assessment.AssessmentStatus.DRAFT
                && assessment.getScheduledAt() != null
                && assessment.getDurationMinutes() != null
                && assessment.getTotalSlots() != null) {
            assessment.setStatus(Assessment.AssessmentStatus.SCHEDULED);
        }

        return assessmentRepository.save(assessment);
    }

    // ─── Question Management ──────────────────────────────────────

    @Transactional
    public AssessmentQuestion addQuestionToAssessment(Assessment assessment, AssessmentQuestionRequest qReq) {
        AssessmentQuestion question = AssessmentQuestion.builder()
                .title(qReq.getTitle())
                .description(qReq.getDescription())
                .difficulty(AssessmentQuestion.Difficulty.valueOf(qReq.getDifficulty().toUpperCase()))
                .inputFormat(qReq.getInputFormat())
                .outputFormat(qReq.getOutputFormat())
                .constraints(qReq.getConstraints())
                .sampleInput(qReq.getSampleInput())
                .sampleOutput(qReq.getSampleOutput())
                .starterCode(qReq.getStarterCode())
                .assessment(assessment)
                .build();

        question = questionRepository.save(question);

        if (qReq.getTestCases() != null) {
            int order = 1;
            for (TestCaseRequest tcReq : qReq.getTestCases()) {
                AssessmentTestCase tc = AssessmentTestCase.builder()
                        .input(tcReq.getInput())
                        .expectedOutput(tcReq.getExpectedOutput())
                        .isHidden(tcReq.getIsHidden() != null ? tcReq.getIsHidden() : false)
                        .testCaseOrder(order++)
                        .question(question)
                        .build();
                testCaseRepository.save(tc);
            }
        }

        return question;
    }

    @Transactional
    public AssessmentQuestion addQuestion(Long assessmentId, AssessmentQuestionRequest qReq) {
        Assessment assessment = getAssessmentById(assessmentId);
        return addQuestionToAssessment(assessment, qReq);
    }

    public List<AssessmentQuestion> getQuestions(Long assessmentId) {
        return questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(assessmentId);
    }

    @Transactional
    public void deleteQuestion(Long questionId) {
        if (!questionRepository.existsById(questionId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found");
        }
        questionRepository.deleteById(questionId);
    }

    // ─── Student Question Assignment (1 Easy + 1 Medium) ─────────

    public List<AssessmentQuestion> getStudentQuestions(Long assessmentId, Integer userId) {
        List<AssessmentQuestion> easyQuestions = questionRepository
                .findByAssessment_AssessmentIdAndDifficulty(assessmentId, AssessmentQuestion.Difficulty.EASY);
        List<AssessmentQuestion> mediumQuestions = questionRepository
                .findByAssessment_AssessmentIdAndDifficulty(assessmentId, AssessmentQuestion.Difficulty.MEDIUM);

        // Use userId as seed for deterministic but varied assignment
        Random random = new Random(userId.hashCode() + assessmentId.hashCode());
        List<AssessmentQuestion> assigned = new ArrayList<>();

        if (!easyQuestions.isEmpty()) {
            assigned.add(easyQuestions.get(random.nextInt(easyQuestions.size())));
        }
        if (!mediumQuestions.isEmpty()) {
            assigned.add(mediumQuestions.get(random.nextInt(mediumQuestions.size())));
        }

        return assigned;
    }

    // ─── Slot Booking ─────────────────────────────────────────────

    @Transactional
    public AssessmentSlot bookSlot(Long assessmentId, Integer userId) {
        Assessment assessment = getAssessmentById(assessmentId);

        if (assessment.getBookedSlots() >= assessment.getTotalSlots()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No slots available");
        }

        if (slotRepository.existsByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You have already booked this assessment");
        }

        User student = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));

        AssessmentSlot slot = AssessmentSlot.builder()
                .assessment(assessment)
                .student(student)
                .status(AssessmentSlot.SlotStatus.BOOKED)
                .build();

        assessment.setBookedSlots(assessment.getBookedSlots() + 1);
        assessmentRepository.save(assessment);

        return slotRepository.save(slot);
    }

    public List<AssessmentSlot> getStudentSlots(Integer userId) {
        return slotRepository.findByStudent_UserIdOrderByBookedAtDesc(userId);
    }

    public List<AssessmentSlot> getAssessmentSlots(Long assessmentId) {
        return slotRepository.findByAssessment_AssessmentIdOrderByBookedAtDesc(assessmentId);
    }

    // ─── Code Run (visible test cases only) ──────────────────────

    public AssessmentCodeRunResponse runCode(AssessmentCodeSubmitRequest request) {
        AssessmentQuestion question = questionRepository.findById(request.getQuestionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));

        List<AssessmentTestCase> visibleTests = testCaseRepository
                .findByQuestion_QuestionIdAndIsHiddenOrderByTestCaseOrderAsc(question.getQuestionId(), false);

        return executeAgainstTestCases(request.getSourceCode(), request.getLanguage(), visibleTests, false);
    }

    // ─── Code Submit (all test cases) ────────────────────────────

    @Transactional
    public AssessmentCodeRunResponse submitCode(AssessmentCodeSubmitRequest request) {
        Assessment assessment = getAssessmentById(request.getAssessmentId());
        AssessmentQuestion question = questionRepository.findById(request.getQuestionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));
        User student = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));

        List<AssessmentTestCase> allTests = testCaseRepository
                .findByQuestion_QuestionIdOrderByTestCaseOrderAsc(question.getQuestionId());

        AssessmentCodeRunResponse result = executeAgainstTestCases(
                request.getSourceCode(), request.getLanguage(), allTests, true);

        int visiblePassed = 0, hiddenPassed = 0;
        for (AssessmentCodeRunResponse.TestCaseResult tcr : result.getTestResults()) {
            if (tcr.getPassed()) {
                if (tcr.getIsHidden()) hiddenPassed++;
                else visiblePassed++;
            }
        }

        // Save or update submission
        AssessmentSubmission submission = submissionRepository
                .findByAssessment_AssessmentIdAndQuestion_QuestionIdAndStudent_UserId(
                        assessment.getAssessmentId(), question.getQuestionId(), student.getUserId())
                .orElse(AssessmentSubmission.builder()
                        .assessment(assessment)
                        .question(question)
                        .student(student)
                        .build());

        submission.setSourceCode(request.getSourceCode());
        submission.setLanguage(request.getLanguage());
        submission.setVisibleTestsPassed(visiblePassed);
        submission.setHiddenTestsPassed(hiddenPassed);
        submission.setTotalTestCases(allTests.size());
        submission.setTotalPassed(visiblePassed + hiddenPassed);
        submission.setScore(allTests.isEmpty() ? 0.0 :
                (double) (visiblePassed + hiddenPassed) / allTests.size() * 100);
        submission.setStatus(determineStatus(submission));
        submission.setOutput(result.getOutput());
        submission.setError(result.getError());

        submissionRepository.save(submission);

        return result;
    }

    // ─── Finish Assessment ───────────────────────────────────────

    @Transactional
    public AssessmentResultResponse finishAssessment(Long assessmentId, Integer userId) {
        Assessment assessment = getAssessmentById(assessmentId);
        User student = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));

        List<AssessmentSubmission> submissions = submissionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(assessmentId, userId);

        double totalScore = 0;
        double maxScore = submissions.size() * 100.0;
        List<AssessmentResultResponse.QuestionSubmissionDetail> details = new ArrayList<>();

        for (AssessmentSubmission sub : submissions) {
            totalScore += sub.getScore();
            details.add(AssessmentResultResponse.QuestionSubmissionDetail.builder()
                    .questionId(sub.getQuestion().getQuestionId())
                    .questionTitle(sub.getQuestion().getTitle())
                    .difficulty(sub.getQuestion().getDifficulty().name())
                    .sourceCode(sub.getSourceCode())
                    .language(sub.getLanguage())
                    .totalTestCases(sub.getTotalTestCases())
                    .totalPassed(sub.getTotalPassed())
                    .score(sub.getScore())
                    .status(sub.getStatus().name())
                    .build());
        }

        double percentage = maxScore > 0 ? (totalScore / maxScore) * 100 : 0;
        boolean codeReviewEligible = percentage >= 90;

        // Update slot status
        slotRepository.findByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId)
                .ifPresent(slot -> {
                    slot.setStatus(AssessmentSlot.SlotStatus.COMPLETED);
                    slotRepository.save(slot);
                });

        // Save/update result
        AssessmentResult result = resultRepository
                .findByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId)
                .orElse(AssessmentResult.builder()
                        .assessment(assessment)
                        .student(student)
                        .build());

        result.setTotalScore(totalScore);
        result.setMaxScore(maxScore);
        result.setPercentage(percentage);
        result.setCodeReviewEligible(codeReviewEligible);
        resultRepository.save(result);

        return AssessmentResultResponse.builder()
                .resultId(result.getResultId())
                .assessmentId(assessmentId)
                .assessmentTitle(assessment.getTitle())
                .totalScore(totalScore)
                .maxScore(maxScore)
                .percentage(percentage)
                .codeReviewEligible(codeReviewEligible)
                .reviewStatus(result.getReviewStatus().name())
                .instructorFeedback(result.getInstructorFeedback())
                .completedAt(result.getCompletedAt())
                .questionDetails(details)
                .build();
    }

    // ─── Results ─────────────────────────────────────────────────

    public AssessmentResultResponse getResult(Long assessmentId, Integer userId) {
        AssessmentResult result = resultRepository
                .findByAssessment_AssessmentIdAndStudent_UserId(assessmentId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Result not found"));

        List<AssessmentSubmission> submissions = submissionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(assessmentId, userId);

        List<AssessmentResultResponse.QuestionSubmissionDetail> details = submissions.stream()
                .map(sub -> AssessmentResultResponse.QuestionSubmissionDetail.builder()
                        .questionId(sub.getQuestion().getQuestionId())
                        .questionTitle(sub.getQuestion().getTitle())
                        .difficulty(sub.getQuestion().getDifficulty().name())
                        .sourceCode(sub.getSourceCode())
                        .language(sub.getLanguage())
                        .totalTestCases(sub.getTotalTestCases())
                        .totalPassed(sub.getTotalPassed())
                        .score(sub.getScore())
                        .status(sub.getStatus().name())
                        .build())
                .collect(Collectors.toList());

        return AssessmentResultResponse.builder()
                .resultId(result.getResultId())
                .assessmentId(assessmentId)
                .assessmentTitle(result.getAssessment().getTitle())
                .totalScore(result.getTotalScore())
                .maxScore(result.getMaxScore())
                .percentage(result.getPercentage())
                .codeReviewEligible(result.getCodeReviewEligible())
                .reviewStatus(result.getReviewStatus().name())
                .instructorFeedback(result.getInstructorFeedback())
                .completedAt(result.getCompletedAt())
                .questionDetails(details)
                .build();
    }

    public List<AssessmentResult> getStudentResults(Integer userId) {
        return resultRepository.findByStudent_UserIdOrderByCompletedAtDesc(userId);
    }

    public List<AssessmentResult> getAssessmentResults(Long assessmentId) {
        return resultRepository.findByAssessment_AssessmentIdOrderByPercentageDesc(assessmentId);
    }

    // ─── Code Review ─────────────────────────────────────────────

    @Transactional
    public AssessmentResult submitCodeReviewRequest(Long resultId, String studentComment) {
        AssessmentResult result = resultRepository.findById(resultId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Result not found"));

        if (!result.getCodeReviewEligible()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Score must be >= 90% for code review");
        }

        result.setStudentComment(studentComment);
        result.setReviewStatus(AssessmentResult.ReviewStatus.REVIEW_REQUESTED);
        return resultRepository.save(result);
    }

    @Transactional
    public AssessmentResult submitInstructorFeedback(Long resultId, String feedback) {
        AssessmentResult result = resultRepository.findById(resultId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Result not found"));

        result.setInstructorFeedback(feedback);
        result.setReviewStatus(AssessmentResult.ReviewStatus.REVIEWED);
        return resultRepository.save(result);
    }

    public List<AssessmentResult> getReviewableSubmissions(String instructorEmail) {
        return resultRepository.findByAssessment_Instructor_EmailOrderByCompletedAtDesc(instructorEmail)
                .stream()
                .filter(r -> r.getCodeReviewEligible() &&
                        r.getReviewStatus() != AssessmentResult.ReviewStatus.PENDING)
                .collect(Collectors.toList());
    }

    // ─── Private Helpers ─────────────────────────────────────────

    private AssessmentCodeRunResponse executeAgainstTestCases(
            String sourceCode, String language, List<AssessmentTestCase> testCases, boolean includeHidden) {

        List<AssessmentCodeRunResponse.TestCaseResult> results = new ArrayList<>();
        int passed = 0;
        String lastOutput = "";
        String lastError = "";

        for (AssessmentTestCase tc : testCases) {
            CodeExecutionRequest execReq = new CodeExecutionRequest();
            execReq.setSourceCode(sourceCode);
            execReq.setLanguage(language);
            execReq.setStdin(tc.getInput());

            CodeExecutionResponse execResp = jdoodleService.executeCode(execReq, null);

            String actualOutput = execResp.getOutput() != null ? execResp.getOutput().trim() : "";
            String expectedOutput = tc.getExpectedOutput() != null ? tc.getExpectedOutput().trim() : "";
            boolean testPassed = actualOutput.equals(expectedOutput);

            if (testPassed) passed++;
            lastOutput = actualOutput;
            if (execResp.getError() != null) lastError = execResp.getError();

            AssessmentCodeRunResponse.TestCaseResult tcResult = AssessmentCodeRunResponse.TestCaseResult.builder()
                    .testCaseId(tc.getTestCaseId())
                    .testCaseOrder(tc.getTestCaseOrder())
                    .isHidden(tc.getIsHidden())
                    .passed(testPassed)
                    .expectedOutput(tc.getIsHidden() && !includeHidden ? "Hidden" : expectedOutput)
                    .actualOutput(actualOutput)
                    .build();

            results.add(tcResult);
        }

        String status;
        if (passed == testCases.size()) status = "PASSED";
        else if (passed > 0) status = "PARTIAL";
        else if (!lastError.isEmpty()) status = "ERROR";
        else status = "FAILED";

        return AssessmentCodeRunResponse.builder()
                .totalTests(testCases.size())
                .passedTests(passed)
                .score(testCases.isEmpty() ? 0.0 : (double) passed / testCases.size() * 100)
                .status(status)
                .testResults(results)
                .output(lastOutput)
                .error(lastError.isEmpty() ? null : lastError)
                .build();
    }

    private AssessmentSubmission.SubmissionStatus determineStatus(AssessmentSubmission submission) {
        if (submission.getTotalPassed().equals(submission.getTotalTestCases())) {
            return AssessmentSubmission.SubmissionStatus.PASSED;
        } else if (submission.getTotalPassed() > 0) {
            return AssessmentSubmission.SubmissionStatus.PARTIAL;
        } else {
            return AssessmentSubmission.SubmissionStatus.FAILED;
        }
    }
}
