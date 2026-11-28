package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * Guards the per-question answer format of the student answer endpoints.
 *
 * <p>An assessment may legitimately mix MCQ and coding sections, so the format check has
 * to be per-question: an assessment-level kind check would either reject a valid MCQ
 * answer inside a mixed assessment or allow an MCQ answer against a coding question.
 * Without the guard, a student could attach a scored "mcq" submission to a coding
 * question, polluting the question-wise result.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentAnswerFormatGuardTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Long QUESTION_ID = 245L;
    private static final Integer STUDENT_ID = 7220;

    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentSectionRepository assessmentSectionRepository;
    @Mock private UserRepository userRepository;
    @Mock private CourseEnrollmentRepository courseEnrollmentRepository;

    @InjectMocks private AssessmentService assessmentService;

    private Assessment assessmentWithCourse() {
        Course course = new Course();
        course.setCourseId(1);
        return Assessment.builder().assessmentId(ASSESSMENT_ID).course(course).build();
    }

    private void stubQuestion(AssessmentQuestion question) {
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessmentWithCourse()));
        when(questionRepository.findById(QUESTION_ID)).thenReturn(Optional.of(question));
    }

    @Test
    void mcqAnswerIsRejectedForCodingQuestion() {
        AssessmentQuestion coding = AssessmentQuestion.builder()
                .questionId(QUESTION_ID)
                .assessment(assessmentWithCourse())
                .title("Add two numbers")
                .build();
        stubQuestion(coding);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> assessmentService.saveMcqAnswer(ASSESSMENT_ID, QUESTION_ID, STUDENT_ID, "8"));

        assertEquals(400, ex.getStatusCode().value());
        assertTrue(ex.getMessage().contains("not a multiple-choice question"));
    }

    @Test
    void scriptAnswerIsRejectedForMultipleChoiceQuestion() {
        AssessmentQuestion mcq = AssessmentQuestion.builder()
                .questionId(QUESTION_ID)
                .assessment(assessmentWithCourse())
                .title("Pick one")
                .questionType(AssessmentQuestion.QuestionType.SINGLE_ANSWER)
                .optionsJson("[\"alpha\",\"beta\"]")
                .build();
        stubQuestion(mcq);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> assessmentService.saveScriptAnswer(ASSESSMENT_ID, QUESTION_ID, STUDENT_ID, "alpha"));

        assertEquals(400, ex.getStatusCode().value());
        assertTrue(ex.getMessage().contains("multiple-choice question"));
    }

    @Test
    void fillBlankQuestionIsStillAnswerableAsMcqWithoutOptions() {
        // FILL_BLANK has no options by design, so the format guard must let it through and
        // leave the decision to the existing validation/enrollment/slot checks.
        AssessmentQuestion fillBlank = AssessmentQuestion.builder()
                .questionId(QUESTION_ID)
                .assessment(assessmentWithCourse())
                .title("Complete the command")
                .questionType(AssessmentQuestion.QuestionType.FILL_BLANK)
                .build();
        stubQuestion(fillBlank);
        // No student/enrolment configured: the guard must pass through to those checks.
        assertThrows(ResponseStatusException.class,
                () -> assessmentService.saveMcqAnswer(ASSESSMENT_ID, QUESTION_ID, STUDENT_ID, "bash"));
    }
}
