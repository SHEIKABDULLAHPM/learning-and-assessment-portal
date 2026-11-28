package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.QuizResultResponse;
import com.miniprojects.learnandassessportal.model.CourseLevel;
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

    /**
     * A reattempt request must never discard a RUNNING attempt.
     *
     * <p>Regression guard: {@code ?reattempt=true} used to stamp every unsubmitted attempt
     * as submitted and draw a fresh question set with a brand-new countdown, so repeating
     * that one request made the quiz time limit (and the frozen draw) optional.</p>
     */
    @Test
    void reattemptDoesNotDiscardALiveAttempt() {
        Quiz quiz = timedPublishedQuiz(7L, 10, 10, null);
        QuizAttempt live = new QuizAttempt();
        live.setAttemptId(55L);
        live.setQuiz(quiz);
        live.setStudent(student42());
        live.setStartedAt(java.time.LocalDateTime.now().minusMinutes(2));
        live.setDeadlineAt(java.time.LocalDateTime.now().plusMinutes(8));

        when(quizRepository.findById(7L)).thenReturn(Optional.of(quiz));
        when(userRepository.findById(42)).thenReturn(Optional.of(student42()));
        when(quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(42, 7L))
                .thenReturn(List.of(live));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> quizService.beginLevelQuizAttempt(7L, 42, true));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertNull(live.getSubmittedAt(), "a live attempt must not be marked submitted");
        verify(quizAttemptRepository, org.mockito.Mockito.never()).save(any(QuizAttempt.class));
    }

    /** An attempt whose deadline has passed is stale bookkeeping and is still replaced. */
    @Test
    void reattemptClosesAnExpiredAttemptAndStartsFresh() {
        Quiz quiz = timedPublishedQuiz(7L, 10, 10, null);
        QuizAttempt expired = new QuizAttempt();
        expired.setAttemptId(56L);
        expired.setQuiz(quiz);
        expired.setStudent(student42());
        expired.setStartedAt(java.time.LocalDateTime.now().minusMinutes(30));
        expired.setDeadlineAt(java.time.LocalDateTime.now().minusMinutes(20));

        when(quizRepository.findById(7L)).thenReturn(Optional.of(quiz));
        when(userRepository.findById(42)).thenReturn(Optional.of(student42()));
        when(quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(42, 7L))
                .thenReturn(List.of(expired));
        when(quizAttemptRepository.save(any(QuizAttempt.class))).thenAnswer(invocation -> {
            QuizAttempt a = invocation.getArgument(0);
            if (a.getAttemptId() == null) {
                a.setAttemptId(99L);
            }
            return a;
        });
        when(quizAttemptQuestionRepository.save(any(QuizAttemptQuestion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        QuizAttempt created = quizService.beginLevelQuizAttempt(7L, 42, true);

        assertNotNull(expired.getSubmittedAt(), "the expired attempt is closed");
        assertEquals(99L, created.getAttemptId());
        assertNull(created.getStartedAt(), "the retake still waits for the Start click");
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

    // ── STU-A07: server-side autosave + bounded late submission ──────────────

    /** Frsh MCQ question with all four option texts so answer keys resolve. */
    private Question mcq(long questionId, String correctOption) {
        Question q = new Question();
        q.setQuestionId(questionId);
        q.setQuestionText("Q" + questionId);
        q.setOptionA("A");
        q.setOptionB("B");
        q.setOptionC("C");
        q.setOptionD("D");
        q.setCorrectOption(correctOption);
        return q;
    }

    private QuizAttemptQuestion attemptQuestion(Question question, String persistedAnswer) {
        QuizAttemptQuestion qaq = new QuizAttemptQuestion();
        qaq.setQuestion(question);
        qaq.setStudentAnswer(persistedAnswer);
        return qaq;
    }

    private QuizAttempt startedAttempt(Quiz quiz, Integer studentId, java.time.LocalDateTime deadline) {
        QuizAttempt attempt = new QuizAttempt();
        attempt.setAttemptId(99L);
        attempt.setQuiz(quiz);
        User student = new User();
        student.setUserId(studentId);
        attempt.setStudent(student);
        attempt.setStartedAt(java.time.LocalDateTime.now().minusMinutes(5));
        attempt.setDeadlineAt(deadline);
        return attempt;
    }

    @Test
    void autosaveStoresTheAnswerOnTheAttemptsOwnRow() {
        Quiz quiz = timedPublishedQuiz(7L, 10, 2, null);
        QuizAttempt attempt = startedAttempt(quiz, 42, java.time.LocalDateTime.now().plusMinutes(5));
        QuizAttemptQuestion qaq = attemptQuestion(mcq(1L, "A"), null);

        when(quizAttemptRepository.findById(99L)).thenReturn(Optional.of(attempt));
        when(quizAttemptQuestionRepository.findByAttempt_AttemptIdOrderByPositionAsc(99L))
                .thenReturn(List.of(qaq));

        quizService.saveAttemptAnswer(99L, 7L, 42, 1L, "B");

        assertEquals("B", qaq.getStudentAnswer());
        verify(quizAttemptQuestionRepository).save(qaq);
    }

    @Test
    void autosaveRejectsAnotherStudentsAttempt() {
        Quiz quiz = timedPublishedQuiz(7L, 10, 2, null);
        QuizAttempt attempt = startedAttempt(quiz, 43, java.time.LocalDateTime.now().plusMinutes(5));
        when(quizAttemptRepository.findById(99L)).thenReturn(Optional.of(attempt));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> quizService.saveAttemptAnswer(99L, 7L, 42, 1L, "B"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(quizAttemptQuestionRepository, org.mockito.Mockito.never()).save(any(QuizAttemptQuestion.class));
    }

    @Test
    void autosaveIsRefusedOnceTheGraceWindowHasPassed() {
        Quiz quiz = timedPublishedQuiz(7L, 10, 2, null);
        QuizAttempt attempt = startedAttempt(quiz, 42,
                java.time.LocalDateTime.now().minusMinutes(5));
        when(quizAttemptRepository.findById(99L)).thenReturn(Optional.of(attempt));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> quizService.saveAttemptAnswer(99L, 7L, 42, 1L, "B"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(ex.getReason().contains("expired"), ex.getReason());
    }

    @Test
    void autosaveRejectsAQuestionOutsideTheFrozenDraw() {
        Quiz quiz = timedPublishedQuiz(7L, 10, 2, null);
        QuizAttempt attempt = startedAttempt(quiz, 42, java.time.LocalDateTime.now().plusMinutes(5));
        when(quizAttemptRepository.findById(99L)).thenReturn(Optional.of(attempt));
        when(quizAttemptQuestionRepository.findByAttempt_AttemptIdOrderByPositionAsc(99L))
                .thenReturn(List.of(attemptQuestion(mcq(1L, "A"), null)));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> quizService.saveAttemptAnswer(99L, 7L, 42, 2L, "B"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    /**
     * Past deadline + grace the submission is graded from what the SERVER holds, not the
     * payload — the exact hole STU-A07 described. Persisted answer is correct (A), the late
     * payload is wrong (D), so a 100% result can only come from the persisted answer.
     */
    @Test
    void lateSubmissionIsGradedFromServerPersistedAnswers() {
        Quiz quiz = timedPublishedQuiz(7L, 10, 2, null);
        QuizAttempt attempt = startedAttempt(quiz, 42, java.time.LocalDateTime.now().minusMinutes(10));
        QuizAttemptQuestion qaq = attemptQuestion(mcq(1L, "A"), "A");

        when(quizAttemptRepository.findById(99L)).thenReturn(Optional.of(attempt));
        when(quizAttemptQuestionRepository.findByAttempt_AttemptIdOrderByPositionAsc(99L))
                .thenReturn(List.of(qaq));
        when(quizAttemptRepository.finaliseIfPending(any(), any(), anyInt(), anyInt(), anyDouble()))
                .thenReturn(1);

        QuizResultResponse result = quizService.submitLevelQuizAttempt(99L, 7L, 42, Map.of(1L, "D"));

        assertEquals(100.0, result.getPercentage(), 0.001,
                "the late payload must be ignored in favour of the autosaved answer");
        assertTrue(result.isTimeExpired());
    }

    /** Within the grace window the client payload still wins, so no late answer is penalised. */
    @Test
    void onTimeSubmissionStillUsesTheClientPayload() {
        Quiz quiz = timedPublishedQuiz(7L, 10, 2, null);
        QuizAttempt attempt = startedAttempt(quiz, 42, java.time.LocalDateTime.now().plusMinutes(5));
        QuizAttemptQuestion qaq = attemptQuestion(mcq(1L, "A"), "D");

        when(quizAttemptRepository.findById(99L)).thenReturn(Optional.of(attempt));
        when(quizAttemptQuestionRepository.findByAttempt_AttemptIdOrderByPositionAsc(99L))
                .thenReturn(List.of(qaq));
        when(quizAttemptRepository.finaliseIfPending(any(), any(), anyInt(), anyInt(), anyDouble()))
                .thenReturn(1);

        QuizResultResponse result = quizService.submitLevelQuizAttempt(99L, 7L, 42, Map.of(1L, "A"));

        assertEquals(100.0, result.getPercentage(), 0.001);
        assertEquals("A", qaq.getStudentAnswer());
    }

    @Test
    void updateLevelQuizSettingsRejectsABodyThatCarriesNoSetting() {
        Quiz quiz = new Quiz();
        quiz.setQuizId(8L);
        quiz.setLevel(level(5L));
        when(quizRepository.findById(8L)).thenReturn(Optional.of(quiz));

        // An empty (or wrongly-shaped) settings body used to answer 200 and change
        // nothing, which made a broken client look like a successful save.
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> quizService.updateLevelQuizSettings(5L, 8L, null, null, null, null,
                        null, null, null, "owner@example.com"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals("No quiz settings were supplied", ex.getReason());
    }

    @Test
    void updateLevelQuizSettingsStillAcceptsAPartialBody() {
        Quiz quiz = new Quiz();
        quiz.setQuizId(8L);
        quiz.setLevel(level(5L));
        quiz.setDurationMinutes(30);
        when(quizRepository.findById(8L)).thenReturn(Optional.of(quiz));
        when(quizRepository.save(any(Quiz.class))).thenReturn(quiz);

        Quiz updated = quizService.updateLevelQuizSettings(5L, 8L, null, null, null, 45,
                null, null, null, "owner@example.com");

        assertEquals(45, updated.getDurationMinutes());
    }

    private static CourseLevel level(Long levelId) {
        CourseLevel level = new CourseLevel();
        level.setLevelId(levelId);
        return level;
    }
}
