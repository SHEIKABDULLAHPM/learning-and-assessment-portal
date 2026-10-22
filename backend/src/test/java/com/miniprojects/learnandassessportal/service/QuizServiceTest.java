package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Question;
import com.miniprojects.learnandassessportal.model.Quiz;
import com.miniprojects.learnandassessportal.model.QuizAttempt;
import com.miniprojects.learnandassessportal.model.QuizAttemptQuestion;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptQuestionRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@ExtendWith(MockitoExtension.class)
class QuizServiceTest {

    @Mock private QuizRepository quizRepository;
    @Mock private ModuleRepository moduleRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private QuizAttemptQuestionRepository quizAttemptQuestionRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;

    @InjectMocks private QuizService quizService;

    @Test
    void beginLevelQuizAttemptFreezesConfiguredQuestionsPerAttempt() {
        Quiz quiz = new Quiz();
        quiz.setQuizId(7L);
        // Quizzes are drafts until explicitly published, so a takeable quiz must say so.
        quiz.setPublished(true);
        quiz.setQuestionsPerAttempt(3);
        List<Question> pool = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Question question = new Question();
            question.setQuestionId((long) i + 1);
            question.setQuestionText("Question " + (i + 1));
            pool.add(question);
        }
        quiz.setQuestions(pool);

        User student = new User();
        student.setUserId(42);
        QuizAttempt savedAttempt = new QuizAttempt();
        savedAttempt.setAttemptId(99L);

        when(quizRepository.findById(7L)).thenReturn(Optional.of(quiz));
        when(userRepository.findById(42)).thenReturn(Optional.of(student));
        when(quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(42, 7L))
                .thenReturn(List.of());
        when(quizAttemptRepository.save(any(QuizAttempt.class))).thenReturn(savedAttempt);
        when(quizAttemptQuestionRepository.save(any(QuizAttemptQuestion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        QuizAttempt attempt = quizService.beginLevelQuizAttempt(7L, 42);

        assertEquals(99L, attempt.getAttemptId());
        ArgumentCaptor<QuizAttempt> attemptCaptor = ArgumentCaptor.forClass(QuizAttempt.class);
        verify(quizAttemptRepository).save(attemptCaptor.capture());
        assertEquals(3, attemptCaptor.getValue().getTotalMarks());
        verify(quizAttemptQuestionRepository, org.mockito.Mockito.times(3))
                .save(any(QuizAttemptQuestion.class));
    }

    @Test
    void deleteQuizRemovesFrozenQuestionsBeforeAttempts() {
        Quiz quiz = new Quiz();
        quiz.setQuizId(7L);
        quiz.setModule(new com.miniprojects.learnandassessportal.model.Module());
        quiz.getModule().setModuleId(3);

        when(quizRepository.findById(7L)).thenReturn(Optional.of(quiz));

        quizService.deleteQuiz(3, 7L, "instructor@example.com");

        InOrder order = inOrder(quizAttemptQuestionRepository, quizAttemptRepository, quizRepository);
        order.verify(quizAttemptQuestionRepository).deleteByAttempt_Quiz_QuizId(7L);
        order.verify(quizAttemptRepository).deleteByQuiz_QuizId(7L);
        order.verify(quizRepository).delete(quiz);
    }

    /**
     * A newly created quiz must be a DRAFT.
     *
     * <p>Regression guard: {@code published} used to default to {@code true} while both
     * student quiz paths select the highest-quizId <em>published</em> quiz for a level.
     * That let an instructor create a new, still-empty quiz which instantly became the
     * level's active quiz for every student, withdrawing the one they were actually
     * using. Publishing is now an explicit act.
     */
    @Test
    void newQuizIsDraftUntilExplicitlyPublished() {
        Quiz draft = new Quiz();
        assertEquals(Boolean.FALSE, draft.getPublished(),
                "a new quiz must default to unpublished");

        // A null assignment must not silently publish either.
        draft.setPublished(null);
        assertEquals(Boolean.FALSE, draft.getPublished(),
                "a null published value must not default to published");

        // ...and an explicit publish still works.
        draft.setPublished(true);
        assertEquals(Boolean.TRUE, draft.getPublished());
    }

    /** Shared fixture: a published, timed level quiz with a pool of questions. */
    private Quiz timedPublishedQuiz(long quizId, int durationMinutes, int poolSize, Integer moduleLinkId) {
        Quiz quiz = new Quiz();
        quiz.setQuizId(quizId);
        quiz.setPublished(true);
        quiz.setDurationMinutes(durationMinutes);
        if (moduleLinkId != null) {
            com.miniprojects.learnandassessportal.model.Module module = new com.miniprojects.learnandassessportal.model.Module();
            module.setModuleId(moduleLinkId);
            quiz.setModule(module);
        }
        List<Question> pool = new ArrayList<>();
        for (int i = 0; i < poolSize; i++) {
            Question question = new Question();
            question.setQuestionId((long) i + 1);
            question.setQuestionText("Question " + (i + 1));
            pool.add(question);
        }
        quiz.setQuestions(pool);
        return quiz;
    }

    private User student42() {
        User student = new User();
        student.setUserId(42);
        return student;
    }

    @Test
    void beginLevelQuizAttemptDefersTimerUntilExplicitStart() {
        Quiz quiz = timedPublishedQuiz(7L, 10, 10, null);

        when(quizRepository.findById(7L)).thenReturn(Optional.of(quiz));
        when(userRepository.findById(42)).thenReturn(Optional.of(student42()));
        when(quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(42, 7L))
                .thenReturn(List.of());
        when(quizAttemptRepository.save(any(QuizAttempt.class))).thenAnswer(invocation -> {
            QuizAttempt a = invocation.getArgument(0);
            if (a.getAttemptId() == null) {
                a.setAttemptId(99L);
            }
            return a;
        });

        quizService.beginLevelQuizAttempt(7L, 42);

        ArgumentCaptor<QuizAttempt> captor = ArgumentCaptor.forClass(QuizAttempt.class);
        verify(quizAttemptRepository).save(captor.capture());
        QuizAttempt created = captor.getValue();
        // STU-017: page open must NOT start the countdown — no deadline until Start.
        assertNull(created.getStartedAt());
        assertNull(created.getDeadlineAt());
    }

    @Test
    void startLevelQuizAttemptMintsDeadlineAtStartClick() {
        Quiz quiz = timedPublishedQuiz(7L, 10, 10, null);

        when(quizRepository.findById(7L)).thenReturn(Optional.of(quiz));
        when(userRepository.findById(42)).thenReturn(Optional.of(student42()));
        when(quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(42, 7L))
                .thenReturn(List.of());
        when(quizAttemptRepository.save(any(QuizAttempt.class))).thenAnswer(invocation -> {
            QuizAttempt a = invocation.getArgument(0);
            if (a.getAttemptId() == null) {
                a.setAttemptId(99L);
            }
            return a;
        });

        QuizAttempt started = quizService.startLevelQuizAttempt(7L, 42);

        assertNotNull(started.getStartedAt());
        assertNotNull(started.getDeadlineAt());
        assertEquals(started.getStartedAt().plusMinutes(10), started.getDeadlineAt());
    }

    @Test
    void beginModuleQuizAttemptMintsTimerImmediately() {
        // The module route is GET /quizzes/start — its timer contract stays unchanged.
        Quiz quiz = timedPublishedQuiz(7L, 10, 4, 3);

        when(quizRepository.findById(7L)).thenReturn(Optional.of(quiz));
        when(userRepository.findById(42)).thenReturn(Optional.of(student42()));
        when(quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(42, 7L))
                .thenReturn(List.of());
        when(quizAttemptRepository.save(any(QuizAttempt.class))).thenAnswer(invocation -> {
            QuizAttempt a = invocation.getArgument(0);
            if (a.getAttemptId() == null) {
                a.setAttemptId(99L);
            }
            return a;
        });
        when(quizAttemptQuestionRepository.save(any(QuizAttemptQuestion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        QuizAttempt attempt = quizService.beginModuleQuizAttempt(3, 42, 7L, false);

        assertNotNull(attempt.getStartedAt());
        assertEquals(attempt.getStartedAt().plusMinutes(10), attempt.getDeadlineAt());
    }

    @Test
    void submitLevelQuizAttemptRejectsAConcurrentSecondSubmit() {
        // The attempt was already finalised by a concurrent submit: the atomic
        // UPDATE (finaliseIfPending) matches no row, so the second submit must
        // be rejected with 409 instead of silently re-scoring the attempt.
        Quiz quiz = timedPublishedQuiz(7L, 10, 2, null);
        QuizAttempt attempt = new QuizAttempt();
        attempt.setAttemptId(99L);
        attempt.setQuiz(quiz);
        attempt.setStudent(student42());
        attempt.setStartedAt(java.time.LocalDateTime.now().minusMinutes(1));
        attempt.setSubmittedAt(null);

        Question q1 = new Question();
        q1.setQuestionId(1L);
        q1.setQuestionText("Q1");
        q1.setCorrectOption("A");
        Question q2 = new Question();
        q2.setQuestionId(2L);
        q2.setQuestionText("Q2");
        q2.setCorrectOption("A");

        QuizAttemptQuestion qaq1 = new QuizAttemptQuestion();
        qaq1.setQuestion(q1);
        QuizAttemptQuestion qaq2 = new QuizAttemptQuestion();
        qaq2.setQuestion(q2);

        when(quizAttemptRepository.findById(99L)).thenReturn(Optional.of(attempt));
        when(quizAttemptQuestionRepository.findByAttempt_AttemptIdOrderByPositionAsc(99L))
                .thenReturn(List.of(qaq1, qaq2));
        // 0 rows updated => somebody else already submitted it.
        when(quizAttemptRepository.finaliseIfPending(any(), any(), anyInt(), anyInt(), anyDouble()))
                .thenReturn(0);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> quizService.submitLevelQuizAttempt(99L, 7L, 42, Map.of(1L, "A")));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(ex.getMessage().contains("already been submitted"));
    }

    @Test
    void submitLevelQuizAttemptRejectsUnstartedAttempt() {
        Quiz quiz = timedPublishedQuiz(7L, 10, 4, null);
        QuizAttempt attempt = new QuizAttempt();
        attempt.setAttemptId(99L);
        attempt.setQuiz(quiz);
        attempt.setStudent(student42());
        attempt.setStartedAt(null);
        attempt.setSubmittedAt(null);

        when(quizAttemptRepository.findById(99L)).thenReturn(Optional.of(attempt));

        // An unstarted attempt has no deadline — submitting it would bypass the timer.
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> quizService.submitLevelQuizAttempt(99L, 7L, 42, Map.of()));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }
}
