package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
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
            if (assessmentResult != null) {
                assessment = assessmentResult.getAssessment();
            }
        } else if (request.getAssessmentId() != null) {
            assessment = assessmentRepository.findById(request.getAssessmentId()).orElse(null);
            if (assessment != null) {
                Optional<AssessmentResult> optResult = assessmentResultRepository
                        .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                                assessment.getAssessmentId(), student.getUserId());
                assessmentResult = optResult.orElse(null);
            }
        }

        Course course = null;
        if (request.getCourseId() != null) {
            course = courseRepository.findById(request.getCourseId()).orElse(null);
        } else if (assessment != null && assessment.getCourse() != null) {
            course = assessment.getCourse();
        }

        User instructor = null;
        if (request.getInstructorId() != null) {
            instructor = userRepository.findById(request.getInstructorId()).orElse(null);
        } else if (assessment != null && assessment.getInstructor() != null) {
            instructor = assessment.getInstructor();
        } else if (course != null && course.getInstructor() != null) {
            instructor = course.getInstructor();
        }

        // Title resolution
        String title = request.getTitle();
        if (title == null || title.trim().isEmpty()) {
            if (assessment != null) {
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

        CodeReviewQuery saved = reviewQueryRepository.save(query);
        log.info("Created Code Review query #{} for student {} from test {}", saved.getId(), studentEmail, assessment != null ? assessment.getTitle() : "N/A");
        return toDetailResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<CodeReviewResponse> getStudentReviews(String studentEmail) {
        List<CodeReviewQuery> queries = reviewQueryRepository.findByStudent_EmailOrderByCreatedAtDesc(studentEmail);
        return queries.stream().map(this::toSummaryResponse).collect(Collectors.toList());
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

        return queries.stream().map(this::toSummaryResponse).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public CodeReviewResponse getReviewDetail(Long reviewId, String userEmail) {
        CodeReviewQuery query = reviewQueryRepository.findById(reviewId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Code review query not found"));

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        // Auth check: Author student or any instructor/admin can view
        if (user.getRole() == User.Role.STUDENT && !query.getStudent().getEmail().equalsIgnoreCase(userEmail)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not authorized to view this review query");
        }

        return toDetailResponse(query);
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

        // Auth check
        boolean isStudent = query.getStudent().getEmail().equalsIgnoreCase(senderEmail);
        boolean isInstructorOrAdmin = sender.getRole() == User.Role.INSTRUCTOR || sender.getRole() == User.Role.ADMIN;

        if (!isStudent && !isInstructorOrAdmin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized to reply to this code review");
        }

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
        if (isInstructorOrAdmin) {
            if (query.getInstructor() == null) {
                query.setInstructor(sender);
            }
            if (query.getStatus() == CodeReviewStatus.OPEN) {
                query.setStatus(CodeReviewStatus.IN_REVIEW);
            }
            // If linked to an assessment result, sync feedback
            if (query.getAssessmentResult() != null) {
                AssessmentResult ar = query.getAssessmentResult();
                ar.setReviewStatus(AssessmentResult.ReviewStatus.REVIEWED);
                ar.setInstructorFeedback(request.getMessage().trim());
                assessmentResultRepository.save(ar);
            }
        }
        reviewQueryRepository.save(query);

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

        boolean isStudent = query.getStudent().getEmail().equalsIgnoreCase(userEmail);
        boolean isInstructorOrAdmin = user.getRole() == User.Role.INSTRUCTOR || user.getRole() == User.Role.ADMIN;

        if (!isStudent && !isInstructorOrAdmin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized to update status");
        }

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

        return CodeReviewResponse.builder()
                .id(query.getId())
                .title(query.getTitle())
                .codeSnippet(query.getCodeSnippet())
                .language(query.getLanguage())
                .reason(query.getReason())
                .status(query.getStatus())
                .studentId(query.getStudent() != null ? query.getStudent().getUserId() : null)
                .studentName(query.getStudent() != null ? query.getStudent().getFullName() : null)
                .studentEmail(query.getStudent() != null ? query.getStudent().getEmail() : null)
                .studentAvatarUrl(query.getStudent() != null ? query.getStudent().getAvatarUrl() : null)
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
                .createdAt(query.getCreatedAt())
                .updatedAt(query.getUpdatedAt())
                .messageCount(count)
                .latestMessageSnippet(latestSnippet)
                .latestMessageSenderName(latestSender)
                .latestMessageAt(latestAt)
                .build();
    }

    private CodeReviewResponse toDetailResponse(CodeReviewQuery query) {
        CodeReviewResponse response = toSummaryResponse(query);
        List<CodeReviewMessage> msgs = query.getMessages();
        if (msgs != null) {
            response.setMessages(msgs.stream().map(this::toMessageDTO).collect(Collectors.toList()));
        }

        // Fetch submissions for test history detail
        if (query.getAssessment() != null && query.getStudent() != null) {
            List<AssessmentSubmission> subs = assessmentSubmissionRepository
                    .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(
                            query.getAssessment().getAssessmentId(), query.getStudent().getUserId());

            List<CodeReviewResponse.TestSubmissionSummary> subSummaries = new ArrayList<>();
            for (AssessmentSubmission sub : subs) {
                String qTitle = sub.getQuestion() != null ? sub.getQuestion().getTitle() : "Problem #" + sub.getSubmissionId();
                subSummaries.add(CodeReviewResponse.TestSubmissionSummary.builder()
                        .submissionId(sub.getSubmissionId())
                        .questionId(sub.getQuestion() != null ? sub.getQuestion().getQuestionId() : null)
                        .questionTitle(qTitle)
                        .language(sub.getLanguage())
                        .sourceCode(sub.getSourceCode())
                        .totalTestCases(sub.getTotalTestCases())
                        .totalPassed(sub.getTotalPassed())
                        .score(sub.getScore())
                        .status(sub.getStatus() != null ? sub.getStatus().name() : "PENDING")
                        .build());
            }
            response.setTestSubmissions(subSummaries);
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
