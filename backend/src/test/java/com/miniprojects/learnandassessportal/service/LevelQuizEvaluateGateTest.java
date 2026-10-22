package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.LevelProgress;
import com.miniprojects.learnandassessportal.model.Quiz;
import com.miniprojects.learnandassessportal.model.QuizAttempt;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.LevelProgressRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * STU-001 (audit §G#1): the level-quiz evaluate endpoint must be SERVER-AUTHORITATIVE.
 *
 * <p>Bug: {@code evaluateLevelQuiz} trusted the client-reported percentage, so a student
 * could POST {@code reportedPercentage: 99.9} and unlock assessment booking without ever
 * answering a question — with a client-supplied {@code quizId} and no attempt at all.</p>
 *
 * <p>The fix resolves the published quiz server-side when the client omits it, grades off
 * the latest SUBMITTED attempt's stored score (never the client number), and refuses with
 * 409 when there is no configured quiz or no submitted attempt — the exact negative cases
 * the audit's §G checklist demanded as regression tests.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LevelQuizEvaluateGateTest {

    private static final Integer STUDENT_ID = 5210;
    private static final Long LEVEL_ID = 11090L;
    private static final Long QUIZ_ID = 10L;
    private static final double PASS_PERCENT = 60.0;

    @Mock private LevelProgressRepository levelProgressRepository;
    @Mock private CourseEnrollmentRepository courseEnrollmentRepository;
    @Mock private QuizRepository quizRepository;
    @Mock private ModuleRepository moduleRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;

    @InjectMocks private LevelProgressionService levelProgressionService;

    private LevelProgress progress;

    @BeforeEach
    void setUp() {
        Course course = new Course();
        course.setCourseId(1);
        CourseLevel level = CourseLevel.builder()
                .levelId(LEVEL_ID).quizPassPercent(PASS_PERCENT).build();

        progress = LevelProgress.builder()
                .level(level).course(course)
                .progressStatus(LevelProgress.ProgressStatus.NOT_CLEARED)
                .levelStatus(LevelProgress.LevelOverallStatus.IN_PROGRESS)
                .quizStatus(LevelProgress.QuizStatus.FAILED)
                .assessmentStatus(LevelProgress.AssessmentStatus.LOCKED)
                .build();

        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(1, STUDENT_ID))
                .thenReturn(true);
        when(quizRepository.findByLevel_LevelId(LEVEL_ID)).thenReturn(List.of(publishedQuiz()));
        when(moduleRepository.findByLevel_LevelId(LEVEL_ID)).thenReturn(List.of());
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private Quiz publishedQuiz() {
        Quiz quiz = new Quiz();
        quiz.setQuizId(QUIZ_ID);
        quiz.setPublished(true);
        return quiz;
    }

    private QuizAttempt submittedAttemptWith(Double percentage) {
        QuizAttempt attempt = new QuizAttempt();
        attempt.setPercentage(percentage);
        attempt.setSubmittedAt(LocalDateTime.now());
        return attempt;
    }

    /** No submitted attempt + no quizId: resolve the quiz, then refuse — never trust 99.9. */
    @Test
    void evaluateWithoutASubmittedAttemptConflictsEvenWhenTheClientClaimsAPassingScore() {
        when(quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNotNullOrderByAttemptDateDesc(STUDENT_ID, QUIZ_ID))
                .thenReturn(List.of());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> levelProgressionService.evaluateLevelQuiz(STUDENT_ID, LEVEL_ID, null, 99.9d));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertEquals("Take the quiz first", ex.getReason());
        verify(levelProgressRepository, never()).save(any(LevelProgress.class));
    }

    /** A level with no published quiz is a CONFLICT, not a silent pass on the client number. */
    @Test
    void evaluateOnALevelWithoutAnyPublishedQuizConflicts() {
        when(quizRepository.findByLevel_LevelId(LEVEL_ID)).thenReturn(List.of());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> levelProgressionService.evaluateLevelQuiz(STUDENT_ID, LEVEL_ID, null, 99.9d));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertEquals("No quiz is configured for this level", ex.getReason());
        verify(levelProgressRepository, never()).save(any(LevelProgress.class));
    }

    /** A stored attempt without a determinable score must 400, never fall back to the client. */
    @Test
    void evaluateWithAnUnscorableAttemptDoesNotFallBackToTheClientPercentage() {
        when(quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNotNullOrderByAttemptDateDesc(STUDENT_ID, QUIZ_ID))
                .thenReturn(List.of(submittedAttemptWith(null)));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> levelProgressionService.evaluateLevelQuiz(STUDENT_ID, LEVEL_ID, QUIZ_ID, 99.9d));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(levelProgressRepository, never()).save(any(LevelProgress.class));
    }

    /** Client says 99.9, the real attempt scored 40 → the level must read FAILED. */
    @Test
    void reportedPercentageIsIgnoredAndALowServerScoreFailsTheQuiz() {
        when(quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNotNullOrderByAttemptDateDesc(STUDENT_ID, QUIZ_ID))
                .thenReturn(List.of(submittedAttemptWith(40.0d)));

        LevelProgress result = levelProgressionService
                .evaluateLevelQuiz(STUDENT_ID, LEVEL_ID, QUIZ_ID, 99.9d);

        assertEquals(LevelProgress.QuizStatus.FAILED, result.getQuizStatus(),
                "the client-reported score must never decide the outcome");
        assertFalse(result.getAssessmentStatus() == LevelProgress.AssessmentStatus.ELIGIBLE,
                "a failed quiz must not unlock assessment booking");
        verify(levelProgressRepository).save(progress);
    }

    /** Client says 0.0, the real attempt scored 80 → PASSED and assessment booking unlocked. */
    @Test
    void reportedPercentageIsIgnoredAndAHighServerScorePassesAndUnlocks() {
        when(quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNotNullOrderByAttemptDateDesc(STUDENT_ID, QUIZ_ID))
                .thenReturn(List.of(submittedAttemptWith(80.0d)));

        LevelProgress result = levelProgressionService
                .evaluateLevelQuiz(STUDENT_ID, LEVEL_ID, null, 0.0d);

        assertEquals(LevelProgress.QuizStatus.PASSED, result.getQuizStatus());
        assertEquals(LevelProgress.AssessmentStatus.ELIGIBLE, result.getAssessmentStatus());
    }

    /** A quiz already PASSED is never downgraded or re-gated by a late evaluate. */
    @Test
    void alreadyPassedQuizIsReturnedUntouchedWithoutTouchingTheAttemptHistory() {
        progress.setQuizStatus(LevelProgress.QuizStatus.PASSED);

        LevelProgress result = levelProgressionService
                .evaluateLevelQuiz(STUDENT_ID, LEVEL_ID, QUIZ_ID, 0.0d);

        assertEquals(LevelProgress.QuizStatus.PASSED, result.getQuizStatus(),
                "an already-passed quiz must never be downgraded");
        assertEquals(LevelProgress.AssessmentStatus.LOCKED, result.getAssessmentStatus(),
                "the early return must not write anything");
        verify(quizAttemptRepository, never())
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNotNullOrderByAttemptDateDesc(any(), any());
        verify(levelProgressRepository, never()).save(any(LevelProgress.class));
    }
}
