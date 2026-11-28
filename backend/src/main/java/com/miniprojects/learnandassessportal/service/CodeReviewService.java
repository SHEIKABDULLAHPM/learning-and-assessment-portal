package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CodeReviewService {

    private final CodeReviewQueryRepository reviewQueryRepository;
    private final CodeReviewMessageRepository messageRepository;
    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final CourseEnrollmentRepository enrollmentRepository;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentResultRepository assessmentResultRepository;
    private final AssessmentSubmissionRepository assessmentSubmissionRepository;
    private final StudentBookingRepository studentBookingRepository;
    private final AuthorizationPolicyService authorizationPolicyService;
    /**
     * In-app inbox (STU-A09). A reply from the instructor is exactly the event a
     * student had no way of learning about before; the emit is best-effort so a
     * failed notification can never fail the reply itself.
     */
    private final NotificationService notificationService;

    @Transactional
    public CodeReviewResponse createReviewQuery(CreateCodeReviewRequest request, String studentEmail) {
        if (request.getReason() == null || request.getReason().trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Feedback or question is required");
        }

        User student = userRepository.findByEmail(studentEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));

        Assessment assessment = null;
        AssessmentResult assessmentResult = null;
        List<AssessmentSubmission> submissions = new ArrayList<>();

        if (request.getResultId() != null) {
            assessmentResult = assessmentResultRepository.findById(request.getResultId()).orElse(null);
            // The client supplies this id, so it must be proved to be the caller's OWN
            // result. Without the check a student could name any result in the system: the
            // request then copied that student's score into this review (disclosing another
            // student's marks) and — worse — stamped REVIEW_REQUESTED plus the requester's
            // comment onto the VICTIM's result row before saving it, i.e. a cross-student
            // write to an evaluation record. The sibling path
            // AssessmentService#submitCodeReviewRequest already refuses a foreign result;
            // this one now uses the same ownership predicate.
            if (assessmentResult == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Result not found");
            }
            if (assessmentResult.getStudent() == null
                    || !student.getUserId().equals(assessmentResult.getStudent().getUserId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "You can only request a review of your own result");
            }
            assessment = assessmentResult.getAssessment();
        } else if (request.getAssessmentId() != null) {
            assessment = assessmentRepository.findById(request.getAssessmentId()).orElse(null);
            if (assessment != null) {
                Optional<AssessmentResult> optResult = assessmentResultRepository
                        .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                                assessment.getAssessmentId(), student.getUserId());
                assessmentResult = optResult.orElse(null);
            }
        }

        // A review names an assessment, and an assessment belongs to a course. Require the
        // same course access every other student read requires, so an arbitrary assessment
        // id cannot be used to pull a foreign paper's metadata into the review.
        if (assessment != null && assessment.getCourse() != null) {
            authorizationPolicyService.assertCourseAccess(assessment.getCourse().getCourseId(), studentEmail);
        }

        // Criteria validation: If instructor has configured criteria for this assessment, ensure student satisfies it
        if (assessment != null && assessmentResult != null) {
            double studentScorePct = assessmentResult.getPercentage() != null ? assessmentResult.getPercentage() : 0.0;
            boolean criteriaEnabled = Boolean.TRUE.equals(assessment.getCodeReviewCriteriaEnabled());
            boolean manual = assessment.getResultVisibility() == Assessment.ResultVisibility.MANUAL;
            if (!manual) {
                if (criteriaEnabled) {
                    double minScore = assessment.getCodeReviewMinPercentage() != null
                            ? assessment.getCodeReviewMinPercentage()
                            : (assessment.getPassMarks() != null ? assessment.getPassMarks() : 50.0);
                    double maxScore = assessment.getCodeReviewMaxPercentage() != null
                            ? assessment.getCodeReviewMaxPercentage()
                            : 100.0;
                    if (studentScorePct < minScore || studentScorePct > maxScore) {
                        throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                                "Submitted score (" + Math.round(studentScorePct) + "%) does not satisfy the instructor-defined code review criteria (" + (int) minScore + "% - " + (int) maxScore + "%).");
                    }
                } else {
                    double passMarks = assessment.getPassMarks() != null ? assessment.getPassMarks() : 50.0;
                    if (studentScorePct < passMarks) {
                        throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                                "Code review is available for this assessment once you meet its pass mark (" + (int) passMarks + "%).");
                    }
                }
            }
        }

        Course course = null;
        if (assessment != null && assessment.getCourse() != null) {
            course = assessment.getCourse();
        } else if (request.getCourseId() != null) {
            course = courseRepository.findById(request.getCourseId()).orElse(null);
            // Same boundary for the course leg (used when no assessment is named).
            if (course != null) {
                authorizationPolicyService.assertCourseAccess(course.getCourseId(), studentEmail);
            }
        }

        // Query must be received by the instructor assigned to that specific course
        User instructor = null;
        if (course != null && course.getInstructor() != null && course.getInstructor().getRole() == User.Role.INSTRUCTOR) {
            instructor = course.getInstructor();
        } else if (assessment != null && assessment.getInstructor() != null && assessment.getInstructor().getRole() == User.Role.INSTRUCTOR) {
            instructor = assessment.getInstructor();
        } else if (course != null && course.getInstructor() != null) {
            instructor = course.getInstructor();
        } else if (assessment != null && assessment.getInstructor() != null) {
            instructor = assessment.getInstructor();
        } else if (request.getInstructorId() != null) {
            instructor = userRepository.findById(request.getInstructorId()).orElse(null);
        }

        if (instructor == null || instructor.getRole() == User.Role.ADMIN) {
            List<User> activeInstructors = userRepository.findByRole(User.Role.INSTRUCTOR);
            if (!activeInstructors.isEmpty()) {
                instructor = activeInstructors.get(0);
            }
        }

        // Title & Question resolution
        Long questionId = request.getQuestionId();
        Integer questionNumber = request.getQuestionNumber();
        String questionTitle = request.getQuestionTitle();

        if (assessment != null && (questionNumber == null || questionTitle == null)) {
            List<AssessmentQuestion> aQuestions = assessment.getQuestions();
            if (aQuestions != null) {
                int qNum = 1;
                for (AssessmentQuestion aq : aQuestions) {
                    if (aq != null && aq.getQuestionId() != null && aq.getQuestionId().equals(questionId)) {
                        if (questionNumber == null) questionNumber = qNum;
                        if (questionTitle == null) questionTitle = aq.getTitle();
                        break;
                    }
                    qNum++;
                }
            }
        }

        String title = request.getTitle();
        if (title == null || title.trim().isEmpty()) {
            if (questionNumber != null && questionTitle != null) {
                title = "Question " + questionNumber + ": " + questionTitle;
            } else if (assessment != null) {
                title = "Test Review: " + assessment.getTitle();
            } else {
                title = "Code Review Request";
            }
        }

        // Language & Code snippet resolution
        String language = request.getLanguage();
        String codeSnippet = request.getCodeSnippet();

        if (assessment != null) {
            submissions = assessmentSubmissionRepository
                    .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(
                            assessment.getAssessmentId(), student.getUserId());

            if (questionId != null) {
                AssessmentSubmission selectedSub = submissions.stream()
                        .filter(s -> (s.getQuestion() != null && s.getQuestion().getQuestionId().equals(questionId)) || s.getSubmissionId().equals(questionId))
                        .findFirst()
                        .orElse(null);

                if (selectedSub != null) {
                    if (codeSnippet == null || codeSnippet.trim().isEmpty()) {
                        codeSnippet = selectedSub.getSourceCode() != null ? selectedSub.getSourceCode() : "// No code recorded";
                    }
                    if (language == null || language.trim().isEmpty()) {
                        language = selectedSub.getLanguage();
                    }
                    if (questionTitle == null && selectedSub.getQuestion() != null) {
                        questionTitle = selectedSub.getQuestion().getTitle();
                    }
                }
            }

            if ((codeSnippet == null || codeSnippet.trim().isEmpty()) && !submissions.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (AssessmentSubmission sub : submissions) {
                    String qTitle = sub.getQuestion() != null ? sub.getQuestion().getTitle() : "Problem #" + sub.getSubmissionId();
                    sb.append("// ────────────────────────────────────────\n");
                    sb.append("// Question: ").append(qTitle).append("\n");
                    sb.append("// Language: ").append(sub.getLanguage()).append(" | Tests Passed: ")
                            .append(sub.getTotalPassed() != null ? sub.getTotalPassed() : 0)
                            .append("/").append(sub.getTotalTestCases() != null ? sub.getTotalTestCases() : 0).append("\n");
                    sb.append("// ────────────────────────────────────────\n\n");
                    sb.append(sub.getSourceCode() != null ? sub.getSourceCode() : "// No code recorded").append("\n\n");
                }
                codeSnippet = sb.toString();
                if (language == null || language.trim().isEmpty()) {
                    language = submissions.get(0).getLanguage();
                }
            }
        }

        if (language == null || language.trim().isEmpty()) {
            language = "java";
        }
        if (codeSnippet == null || codeSnippet.trim().isEmpty()) {
            codeSnippet = "// Code submission attached from test history";
        }

        Double testScore = assessmentResult != null ? assessmentResult.getTotalScore() : null;
        Double testMaxScore = assessmentResult != null ? assessmentResult.getMaxScore() : null;
        Double testPercentage = assessmentResult != null ? assessmentResult.getPercentage() : null;
        Boolean testPassed = null;
        if (assessmentResult != null) {
            testPassed = assessmentResult.getFinalStatus() == AssessmentResult.FinalStatus.CLEARED
                    || (assessmentResult.getPercentage() != null && assessmentResult.getPercentage() >= 50.0);

            // Mark result state
            assessmentResult.setReviewStatus(AssessmentResult.ReviewStatus.REVIEW_REQUESTED);
            assessmentResult.setStudentComment(request.getReason().trim());
            assessmentResultRepository.save(assessmentResult);
        }

        CodeReviewQuery query = CodeReviewQuery.builder()
                .student(student)
                .instructor(instructor)
                .course(course)
                .assessment(assessment)
                .assessmentResult(assessmentResult)
                .questionId(questionId)
                .questionNumber(questionNumber)
                .questionTitle(questionTitle)
                .title(title.trim())
                .codeSnippet(codeSnippet)
                .language(language.trim().toLowerCase())
                .reason(request.getReason().trim())
                .status(CodeReviewStatus.OPEN)
                .testScore(testScore)
                .testMaxScore(testMaxScore)
                .testPercentage(testPercentage)
                .testPassed(testPassed)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        query.setCourseNameWithLevel(resolveCourseName(query));
        query.setSlotTiming(resolveSlotTiming(query));

        CodeReviewQuery saved = reviewQueryRepository.save(query);
        log.info("Created Code Review query #{} for student {} on question {} from test {}", saved.getId(), studentEmail, questionNumber != null ? questionNumber : "All", assessment != null ? assessment.getTitle() : "N/A");
        return toDetailResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<CodeReviewResponse> getStudentReviews(String studentEmail) {
        List<CodeReviewQuery> queries = reviewQueryRepository.findByStudent_EmailOrderByCreatedAtDesc(studentEmail);
        List<CodeReviewResponse> responses = new ArrayList<>();
        int sNo = 1;
        for (CodeReviewQuery q : queries) {
            CodeReviewResponse res = toSummaryResponse(q);
            res.setSNo(sNo++);
            responses.add(res);
        }
        return responses;
    }

    @Transactional(readOnly = true)
    public List<CodeReviewResponse> getInstructorReviews(String instructorEmail) {
        User user = userRepository.findByEmail(instructorEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        List<CodeReviewQuery> queries;
        if (user.getRole() == User.Role.ADMIN) {
            queries = reviewQueryRepository.findAllByOrderByCreatedAtDesc();
        } else {
            queries = reviewQueryRepository.findRelevantForInstructor(user.getUserId());
        }

        List<CodeReviewResponse> responses = new ArrayList<>();
        int sNo = 1;
        for (CodeReviewQuery q : queries) {
            CodeReviewResponse res = toSummaryResponse(q);
            res.setSNo(sNo++);
            responses.add(res);
        }
        return responses;
    }

    @Transactional(readOnly = true)
    public CodeReviewResponse getReviewDetail(Long reviewId, String userEmail) {
        CodeReviewQuery query = reviewQueryRepository.findById(reviewId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Code review query not found"));

        // Authorise the resource, not just the role: the querying student or a
        // participant instructor (the same predicate the queue uses). ADMIN bypasses.
        authorizationPolicyService.assertReviewParticipant(query, userEmail, true);

        return toDetailResponse(query);
    }

    @Transactional
    public CodeReviewResponse submitInstructorSolution(Long reviewId, SendInstructorSolutionRequest request, String instructorEmail) {
        User instructor = userRepository.findByEmail(instructorEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instructor not found"));

        if (instructor.getRole() != User.Role.INSTRUCTOR && instructor.getRole() != User.Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only instructors can submit solutions");
        }

        CodeReviewQuery query = null;
        if (reviewId != null) {
            query = reviewQueryRepository.findById(reviewId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Code review query not found"));
        } else if (request.getReviewId() != null) {
            query = reviewQueryRepository.findById(request.getReviewId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Code review query not found"));
        } else if (request.getResultId() != null) {
            List<CodeReviewQuery> all = reviewQueryRepository.findAll();
            for (CodeReviewQuery q : all) {
                if (q.getAssessmentResult() != null && q.getAssessmentResult().getResultId().equals(request.getResultId())) {
                    query = q;
                    break;
                }
            }
        }

        if (query == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Code review query not found");
        }

        // Only a participant instructor may answer this review (ADMIN bypasses). Without
        // this, any instructor could overwrite a peer's solution and become its author.
        authorizationPolicyService.assertReviewParticipant(query, instructorEmail, false);

        String comments = request.getComments() != null ? request.getComments().trim() : "";
        String solution = request.getSolution() != null ? request.getSolution().trim() : "";

        // Attribution is the audit trail: never reassign it unless the caller is ADMIN
        // (or the review is still unassigned).
        if (instructor.getRole() == User.Role.ADMIN || query.getInstructor() == null) {
            query.setInstructor(instructor);
        }
        query.setInstructorComments(comments);
        query.setInstructorSolution(solution);
        query.setStatus(CodeReviewStatus.RESOLVED);
        query.setUpdatedAt(LocalDateTime.now());

        if (!comments.isEmpty() || !solution.isEmpty()) {
            CodeReviewMessage msg = CodeReviewMessage.builder()
                    .reviewQuery(query)
                    .sender(instructor)
                    .message(!comments.isEmpty() ? comments : "Instructor submitted solution.")
                    .codeSnippet(!solution.isEmpty() ? solution : null)
                    .createdAt(LocalDateTime.now())
                    .build();
            messageRepository.save(msg);
        }

        if (query.getAssessmentResult() != null) {
            AssessmentResult ar = query.getAssessmentResult();
            ar.setReviewStatus(AssessmentResult.ReviewStatus.REVIEWED);
            ar.setInstructorFeedback(comments);
            assessmentResultRepository.save(ar);
        }

        CodeReviewQuery saved = reviewQueryRepository.save(query);
        log.info("Instructor {} submitted solution for code review #{}", instructorEmail, saved.getId());
        return toDetailResponse(saved);
    }

    @Transactional
    public CodeReviewMessageDTO addMessage(Long reviewId, AddCodeReviewMessageRequest request, String senderEmail) {
        if (request.getMessage() == null || request.getMessage().trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message text cannot be empty");
        }

        CodeReviewQuery query = reviewQueryRepository.findById(reviewId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Code review query not found"));

        User sender = userRepository.findByEmail(senderEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sender not found"));

        // Auth check: Students cannot reply per requirement (only instructor or admin)
        boolean isInstructorOrAdmin = sender.getRole() == User.Role.INSTRUCTOR || sender.getRole() == User.Role.ADMIN;
        if (!isInstructorOrAdmin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Student reply is not permitted. Only instructors can provide code review solutions and feedback.");
        }
        // ...and the sender must be a participant on THIS review (ADMIN bypasses).
        authorizationPolicyService.assertReviewParticipant(query, senderEmail, false);

        CodeReviewMessage message = CodeReviewMessage.builder()
                .reviewQuery(query)
                .sender(sender)
                .message(request.getMessage().trim())
                .codeSnippet(request.getCodeSnippet() != null && !request.getCodeSnippet().trim().isEmpty() ? request.getCodeSnippet() : null)
                .createdAt(LocalDateTime.now())
                .build();

        CodeReviewMessage savedMessage = messageRepository.save(message);

        // Update query state
        query.setUpdatedAt(LocalDateTime.now());
        if (query.getInstructor() == null) {
            query.setInstructor(sender);
        }
        if (request.getCodeSnippet() != null && !request.getCodeSnippet().trim().isEmpty()) {
            query.setInstructorSolution(request.getCodeSnippet().trim());
        }
        if (request.getMessage() != null && !request.getMessage().trim().isEmpty()) {
            query.setInstructorComments(request.getMessage().trim());
        }
        // A message no longer resolves the review implicitly — resolution is an explicit
        // decision through PATCH /api/code-reviews/{id}/status. Forcing RESOLVED here made
        // a comment indistinguishable from a completed review.

        // If linked to an assessment result, sync feedback
        if (query.getAssessmentResult() != null) {
            AssessmentResult ar = query.getAssessmentResult();
            if (query.getStatus() == CodeReviewStatus.RESOLVED) {
                ar.setReviewStatus(AssessmentResult.ReviewStatus.REVIEWED);
            }
            ar.setInstructorFeedback(request.getMessage().trim());
            assessmentResultRepository.save(ar);
        }
        reviewQueryRepository.save(query);

        // STU-A09: tell the student the instructor replied. Only instructor/admin can
        // reach this path (checked above), so the recipient is always the review's own
        // student — never the sender.
        try {
            Integer recipient = query.getStudent() != null ? query.getStudent().getUserId() : null;
            this.notificationService.notifyUser(recipient, "CODE_REVIEW_REPLY",
                    "New reply on your code review",
                    "An instructor replied to your code review query.",
                    "/student/code-reviews/" + reviewId);
        } catch (RuntimeException ex) {
            log.warn("Code-review reply notification could not be emitted for review {}: {}", reviewId, ex.toString());
        }

        return toMessageDTO(savedMessage);
    }

    @Transactional
    public CodeReviewResponse updateStatus(Long reviewId, CodeReviewStatus status, String userEmail) {
        if (status == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status cannot be null");
        }

        CodeReviewQuery query = reviewQueryRepository.findById(reviewId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Code review query not found"));

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        boolean isInstructorOrAdmin = user.getRole() == User.Role.INSTRUCTOR || user.getRole() == User.Role.ADMIN;

        if (!isInstructorOrAdmin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized to update status");
        }
        // ...and only a participant instructor (or ADMIN) may change this review's status.
        authorizationPolicyService.assertReviewParticipant(query, userEmail, false);

        query.setStatus(status);
        query.setUpdatedAt(LocalDateTime.now());
        CodeReviewQuery saved = reviewQueryRepository.save(query);

        return toDetailResponse(saved);
    }

    @Transactional(readOnly = true)
    public CodeReviewOptionsResponse getOptions(String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        List<CodeReviewOptionsResponse.CourseOption> courseOptions = new ArrayList<>();
        List<CodeReviewOptionsResponse.InstructorOption> instructorOptions = new ArrayList<>();

        List<Course> courses;
        if (user.getRole() == User.Role.STUDENT) {
            var enrollments = enrollmentRepository.findByStudent_UserId(user.getUserId());
            courses = enrollments.stream().map(e -> e.getCourse()).filter(c -> c != null).toList();
            if (courses.isEmpty()) {
                courses = courseRepository.findAll();
            }
        } else {
            courses = courseRepository.findAll();
        }

        for (Course c : courses) {
            courseOptions.add(CodeReviewOptionsResponse.CourseOption.builder()
                    .courseId(c.getCourseId())
                    .title(c.getTitle())
                    .instructorId(c.getInstructor() != null ? c.getInstructor().getUserId() : null)
                    .instructorName(c.getInstructor() != null ? c.getInstructor().getFullName() : null)
                    .build());
        }

        List<User> instructors = userRepository.findByRole(User.Role.INSTRUCTOR);
        for (User ins : instructors) {
            instructorOptions.add(CodeReviewOptionsResponse.InstructorOption.builder()
                    .instructorId(ins.getUserId())
                    .name(ins.getFullName())
                    .email(ins.getEmail())
                    .department(ins.getDepartment())
                    .build());
        }

        return CodeReviewOptionsResponse.builder()
                .courses(courseOptions)
                .instructors(instructorOptions)
                .build();
    }

    public String resolveCourseName(CodeReviewQuery query) {
        if (query.getCourseNameWithLevel() != null && !query.getCourseNameWithLevel().trim().isEmpty()) {
            return query.getCourseNameWithLevel();
        }
        if (query.getAssessment() != null) {
            Assessment a = query.getAssessment();
            Course c = a.getCourse();
            CourseLevel lvl = a.getLevel();
            if (c != null && lvl != null && lvl.getLevelNumber() != null) {
                return c.getTitle() + " - Level " + lvl.getLevelNumber();
            } else if (c != null) {
                return c.getTitle() + " - Level 1";
            } else if (lvl != null && lvl.getLevelNumber() != null) {
                return a.getTitle() + " - Level " + lvl.getLevelNumber();
            } else {
                return a.getTitle();
            }
        }
        if (query.getCourse() != null) {
            return query.getCourse().getTitle() + " - Level 1";
        }
        return query.getTitle() != null ? query.getTitle() : "Course";
    }

    public String resolveSlotTiming(CodeReviewQuery query) {
        if (query.getSlotTiming() != null && !query.getSlotTiming().trim().isEmpty()) {
            return query.getSlotTiming();
        }

        LocalDateTime start = null;
        LocalDateTime end = null;

        // Try from assessment result attempt
        if (query.getAssessmentResult() != null && query.getAssessmentResult().getAttempt() != null) {
            AssessmentAttempt att = query.getAssessmentResult().getAttempt();
            start = att.getSlotStartAt() != null ? att.getSlotStartAt() : att.getStartedAt();
            end = att.getDeadlineAt() != null ? att.getDeadlineAt() : att.getCompletedAt();
        }

        // Try from StudentBooking
        if (start == null && query.getStudent() != null && query.getAssessment() != null) {
            try {
                var optBooking = studentBookingRepository.findTopByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(
                        query.getStudent().getUserId(), query.getAssessment().getAssessmentId());
                if (optBooking.isPresent() && optBooking.get().getSlot() != null) {
                    var slot = optBooking.get().getSlot();
                    start = slot.getStartDateTime();
                    end = slot.getEndDateTime();
                }
            } catch (Exception ignored) {}
        }

        if (start == null) {
            start = query.getCreatedAt() != null ? query.getCreatedAt() : LocalDateTime.now();
            end = start.plusMinutes(90);
        }

        return formatSlotWindow(start, end);
    }

    public String formatSlotWindow(LocalDateTime start, LocalDateTime end) {
        if (start == null) return "";
        try {
            DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
            DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);
            String dateStr = start.format(dateFormatter);
            String startTimeStr = start.format(timeFormatter);
            String endTimeStr = (end != null ? end : start.plusMinutes(90)).format(timeFormatter);
            return String.format("%s (%s - %s)", dateStr, startTimeStr, endTimeStr);
        } catch (Exception e) {
            return start.toString();
        }
    }

    public String resolveComments(CodeReviewQuery query) {
        if (query.getInstructorComments() != null && !query.getInstructorComments().trim().isEmpty()) {
            return query.getInstructorComments().trim();
        }
        if (query.getMessages() != null && !query.getMessages().isEmpty()) {
            for (int i = query.getMessages().size() - 1; i >= 0; i--) {
                CodeReviewMessage msg = query.getMessages().get(i);
                if (msg.getSender() != null && (msg.getSender().getRole() == User.Role.INSTRUCTOR || msg.getSender().getRole() == User.Role.ADMIN)) {
                    if (msg.getMessage() != null && !msg.getMessage().trim().isEmpty()) {
                        return msg.getMessage().trim();
                    }
                }
            }
        }
        if (query.getAssessmentResult() != null && query.getAssessmentResult().getInstructorFeedback() != null) {
            return query.getAssessmentResult().getInstructorFeedback().trim();
        }
        return "";
    }

    public String resolveSolution(CodeReviewQuery query) {
        if (query.getInstructorSolution() != null && !query.getInstructorSolution().trim().isEmpty()) {
            return query.getInstructorSolution().trim();
        }
        if (query.getMessages() != null && !query.getMessages().isEmpty()) {
            for (int i = query.getMessages().size() - 1; i >= 0; i--) {
                CodeReviewMessage msg = query.getMessages().get(i);
                if (msg.getCodeSnippet() != null && !msg.getCodeSnippet().trim().isEmpty()) {
                    return msg.getCodeSnippet().trim();
                }
            }
        }
        return null;
    }

    public String resolveStatusLabel(CodeReviewQuery query) {
        if (query.getStatus() == CodeReviewStatus.RESOLVED || query.getStatus() == CodeReviewStatus.CLOSED) {
            return "Review Completed";
        }
        if (query.getInstructorComments() != null && !query.getInstructorComments().trim().isEmpty()) {
            return "Review Completed";
        }
        if (query.getAssessmentResult() != null && query.getAssessmentResult().getInstructorFeedback() != null && !query.getAssessmentResult().getInstructorFeedback().trim().isEmpty()) {
            return "Review Completed";
        }
        return "Pending Review";
    }

    private CodeReviewResponse toSummaryResponse(CodeReviewQuery query) {
        List<CodeReviewMessage> msgs = query.getMessages();
        int count = msgs != null ? msgs.size() : 0;
        String latestSnippet = null;
        String latestSender = null;
        LocalDateTime latestAt = null;

        if (msgs != null && !msgs.isEmpty()) {
            CodeReviewMessage last = msgs.get(msgs.size() - 1);
            latestSnippet = last.getMessage().length() > 80 ? last.getMessage().substring(0, 80) + "..." : last.getMessage();
            latestSender = last.getSender() != null ? last.getSender().getFullName() : null;
            latestAt = last.getCreatedAt();
        }

        String courseName = resolveCourseName(query);
        String slot = resolveSlotTiming(query);
        String comments = resolveComments(query);
        String solution = resolveSolution(query);
        String statusLabel = resolveStatusLabel(query);

        User student = query.getStudent();
        String studentName = student != null ? student.getFullName() : null;
        String studentEmail = student != null ? student.getEmail() : null;
        String studentAvatarUrl = student != null ? student.getAvatarUrl() : null;
        String studentRollNumber = student != null ? student.getRollNumber() : null;
        String studentDepartment = student != null ? student.getDepartment() : null;
        String studentProgram = student != null ? student.getProgram() : null;
        String studentYear = student != null ? student.getYear() : null;
        String studentSemester = student != null ? student.getSemester() : null;
        String studentPhone = student != null ? student.getPhone() : null;

        boolean isEligible = true;
        String eligibilityFeedback = "Eligible for code review";
        if (query.getAssessment() != null && query.getTestPercentage() != null) {
            Assessment ass = query.getAssessment();
            double pct = query.getTestPercentage();
            boolean manual = ass.getResultVisibility() == Assessment.ResultVisibility.MANUAL;
            if (!manual) {
                if (Boolean.TRUE.equals(ass.getCodeReviewCriteriaEnabled())) {
                    double min = ass.getCodeReviewMinPercentage() != null ? ass.getCodeReviewMinPercentage() : (ass.getPassMarks() != null ? ass.getPassMarks() : 50.0);
                    double max = ass.getCodeReviewMaxPercentage() != null ? ass.getCodeReviewMaxPercentage() : 100.0;
                    isEligible = pct >= min && pct <= max;
                    eligibilityFeedback = isEligible
                            ? "Satisfies criteria range (" + (int) min + "% - " + (int) max + "%)"
                            : "Score (" + Math.round(pct) + "%) does not satisfy criteria range (" + (int) min + "% - " + (int) max + "%)";
                } else {
                    double pass = ass.getPassMarks() != null ? ass.getPassMarks() : 50.0;
                    isEligible = pct >= pass;
                    eligibilityFeedback = isEligible ? "Passed minimum score requirement" : "Below passing threshold (" + (int) pass + "%)";
                }
            }
        }

        return CodeReviewResponse.builder()
                .id(query.getId())
                .courseName(courseName)
                .slot(slot)
                .comments(comments)
                .solution(solution)
                .statusLabel(statusLabel)
                .title(query.getTitle())
                .questionId(query.getQuestionId())
                .questionNumber(query.getQuestionNumber())
                .questionTitle(query.getQuestionTitle())
                .codeSnippet(query.getCodeSnippet())
                .language(query.getLanguage())
                .reason(query.getReason())
                .status(query.getStatus())
                .studentId(student != null ? student.getUserId() : null)
                .studentName(studentName)
                .studentEmail(studentEmail)
                .studentAvatarUrl(studentAvatarUrl)
                .studentRollNumber(studentRollNumber)
                .studentDepartment(studentDepartment)
                .studentProgram(studentProgram)
                .studentYear(studentYear)
                .studentSemester(studentSemester)
                .studentPhone(studentPhone)
                .instructorId(query.getInstructor() != null ? query.getInstructor().getUserId() : null)
                .instructorName(query.getInstructor() != null ? query.getInstructor().getFullName() : null)
                .instructorEmail(query.getInstructor() != null ? query.getInstructor().getEmail() : null)
                .courseId(query.getCourse() != null ? query.getCourse().getCourseId() : null)
                .courseTitle(query.getCourse() != null ? query.getCourse().getTitle() : null)
                .assessmentId(query.getAssessment() != null ? query.getAssessment().getAssessmentId() : null)
                .assessmentTitle(query.getAssessment() != null ? query.getAssessment().getTitle() : null)
                .resultId(query.getAssessmentResult() != null ? query.getAssessmentResult().getResultId() : null)
                .testScore(query.getTestScore())
                .testMaxScore(query.getTestMaxScore())
                .testPercentage(query.getTestPercentage())
                .testPassed(query.getTestPassed())
                .isEligible(isEligible)
                .eligibilityFeedback(eligibilityFeedback)
                .createdAt(query.getCreatedAt())
                .updatedAt(query.getUpdatedAt())
                .messageCount(count)
                .latestMessageSnippet(latestSnippet)
                .latestMessageSenderName(latestSender)
                .latestMessageAt(latestAt)
                .testSubmissions(loadTestSubmissions(query))
                .build();
    }

    private List<CodeReviewResponse.TestSubmissionSummary> loadTestSubmissions(CodeReviewQuery query) {
        if (query.getAssessment() == null || query.getStudent() == null) {
            return new ArrayList<>();
        }
        try {
            List<AssessmentSubmission> subs = assessmentSubmissionRepository
                    .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(
                            query.getAssessment().getAssessmentId(), query.getStudent().getUserId());

            Map<Long, Integer> qNumMap = new HashMap<>();
            List<AssessmentQuestion> aQuestions = query.getAssessment().getQuestions();
            if (aQuestions != null) {
                int qNum = 1;
                for (AssessmentQuestion aq : aQuestions) {
                    if (aq != null && aq.getQuestionId() != null) {
                        qNumMap.put(aq.getQuestionId(), qNum++);
                    }
                }
            }

            List<CodeReviewResponse.TestSubmissionSummary> subSummaries = new ArrayList<>();
            for (AssessmentSubmission sub : subs) {
                Long qId = sub.getQuestion() != null ? sub.getQuestion().getQuestionId() : null;
                Integer qNum = qId != null ? qNumMap.get(qId) : null;
                String qTitle = sub.getQuestion() != null ? sub.getQuestion().getTitle() : "Problem #" + sub.getSubmissionId();
                subSummaries.add(CodeReviewResponse.TestSubmissionSummary.builder()
                        .submissionId(sub.getSubmissionId())
                        .questionId(qId)
                        .questionNumber(qNum)
                        .questionTitle(qTitle)
                        .language(sub.getLanguage())
                        .sourceCode(sub.getSourceCode())
                        .totalTestCases(sub.getTotalTestCases())
                        .totalPassed(sub.getTotalPassed())
                        .score(sub.getScore())
                        .status(sub.getStatus() != null ? sub.getStatus().name() : "PENDING")
                        .submittedAt(sub.getSubmittedAt())
                        .output(sub.getOutput())
                        .error(sub.getError())
                        .build());
            }
            return subSummaries;
        } catch (Exception e) {
            log.warn("Error loading test submissions for code review #{}: {}", query.getId(), e.getMessage());
            return new ArrayList<>();
        }
    }

    private CodeReviewResponse toDetailResponse(CodeReviewQuery query) {
        CodeReviewResponse response = toSummaryResponse(query);
        List<CodeReviewMessage> msgs = query.getMessages();
        if (msgs != null) {
            response.setMessages(msgs.stream().map(this::toMessageDTO).collect(Collectors.toList()));
        }
        return response;
    }

    private CodeReviewMessageDTO toMessageDTO(CodeReviewMessage msg) {
        return CodeReviewMessageDTO.builder()
                .id(msg.getId())
                .senderId(msg.getSender() != null ? msg.getSender().getUserId() : null)
                .senderName(msg.getSender() != null ? msg.getSender().getFullName() : "Unknown")
                .senderEmail(msg.getSender() != null ? msg.getSender().getEmail() : "")
                .senderRole(msg.getSender() != null && msg.getSender().getRole() != null ? msg.getSender().getRole().name() : "USER")
                .senderAvatarUrl(msg.getSender() != null ? msg.getSender().getAvatarUrl() : null)
                .message(msg.getMessage())
                .codeSnippet(msg.getCodeSnippet())
                .createdAt(msg.getCreatedAt())
                .build();
    }
}
