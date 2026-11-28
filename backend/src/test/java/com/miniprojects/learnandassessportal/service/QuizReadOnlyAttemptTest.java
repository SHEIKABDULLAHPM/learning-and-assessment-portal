package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Question;
import com.miniprojects.learnandassessportal.model.Quiz;
import com.miniprojects.learnandassessportal.model.QuizAttempt;
import com.miniprojects.learnandassessportal.model.QuizAttemptQuestion;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.QuestionRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptQuestionRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Opening the level-quiz page must be a READ (STU-A08).
 *
 * <p>It used to call {@code beginLevelQuizAttempt}: a page fetch created an attempt on
 * first view, stamped expired attempts as submitted, and closed attempts whose question
 * count no longer matched the configured draw. That made a harmless action — a reload, a
 * prefetch, a restored background tab — capable of destroying an attempt. These tests pin
 * the read-only contract: the resume lookup never writes, and it still answers honestly.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class QuizReadOnlyAttemptTest {

    private static final Long QUIZ_ID = 7L;
    private static final Integer STUDENT_ID = 42;

    @Mock private QuizRepository quizRepository;
    @Mock private QuestionRepository questionRepository;
    @Mock private ModuleRepository moduleRepository;
    @Mock private CourseLevelRepository courseLevelRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private QuizAttemptQuestionRepository quizAttemptQuestionRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;

    @InjectMocks private QuizService quizService;

    @Test
    void openingThePageWithNoAttemptWritesNothing() {
        Quiz quiz = quiz(5, 10);
        when(quizRepository.findById(QUIZ_ID)).thenReturn(Optional.of(quiz));
        when(quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(STUDENT_ID, QUIZ_ID))
                .thenReturn(List.of());

        QuizAttempt result = quizService.findLevelQuizAttempt(QUIZ_ID, STUDENT_ID);

        assertNull(result, "no attempt exists, so nothing is resumable");
        verify(quizAttemptRepository, never()).save(any(QuizAttempt.class));
        verify(quizAttemptQuestionRepository, never()).save(any(QuizAttemptQuestion.class));
        verify(quizAttemptQuestionRepository, never()).deleteByAttempt_AttemptId(any());
    }

    @Test
    void anExpiredAttemptIsNotReturnedAndIsNotClosedByTheRead() {
        Quiz quiz = quiz(5, 10);
        QuizAttempt expired = new QuizAttempt();
        expired.setAttemptId(99L);
        expired.setDeadlineAt(LocalDateTime.now().minusMinutes(1));

        when(quizRepository.findById(QUIZ_ID)).thenReturn(Optional.of(quiz));
        when(quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(STUDENT_ID, QUIZ_ID))
                .thenReturn(List.of(expired));

        QuizAttempt result = quizService.findLevelQuizAttempt(QUIZ_ID, STUDENT_ID);

        assertNull(result, "an expired attempt must not be resumed");
        // The READ must not close it either — Start/Retake own that write.
        verify(quizAttemptRepository, never()).save(any(QuizAttempt.class));
    }

    @Test
    void anAttemptWhoseFrozenDrawMatchesThePlannedDrawIsReturned() {
        Quiz quiz = quiz(3, 10);
        QuizAttempt live = new QuizAttempt();
        live.setAttemptId(99L);

        when(quizRepository.findById(QUIZ_ID)).thenReturn(Optional.of(quiz));
        when(quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(STUDENT_ID, QUIZ_ID))
                .thenReturn(List.of(live));
        when(quizAttemptQuestionRepository.findByAttempt_AttemptIdOrderByPositionAsc(99L))
                .thenReturn(drawn(3));

        QuizAttempt result = quizService.findLevelQuizAttempt(QUIZ_ID, STUDENT_ID);

        assertSame(live, result);
        verify(quizAttemptRepository, never()).save(any(QuizAttempt.class));
    }

    @Test
    void anAttemptWhoseFrozenDrawNoLongerMatchesIsNotReturned() {
        Quiz quiz = quiz(3, 10);
        QuizAttempt stale = new QuizAttempt();
        stale.setAttemptId(99L);

        when(quizRepository.findById(QUIZ_ID)).thenReturn(Optional.of(quiz));
        when(quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(STUDENT_ID, QUIZ_ID))
                .thenReturn(List.of(stale));
        // The configured QPA changed after this attempt froze its draw (3 expected, 2 held).
        when(quizAttemptQuestionRepository.findByAttempt_AttemptIdOrderByPositionAsc(99L))
                .thenReturn(drawn(2));

        QuizAttempt result = quizService.findLevelQuizAttempt(QUIZ_ID, STUDENT_ID);

        assertNull(result, "a stale draw is not silently handed back as the live attempt");
        verify(quizAttemptRepository, never()).save(any(QuizAttempt.class));
    }

    @Test
    void thePlannedDrawCountIsHonestBeforeAnyAttemptExists() {
        // Configured above the pool: the draw is the whole pool.
        assertEquals(7, quizService.resolvePlannedDrawCount(quiz(40, 7)));
        // Configured inside the pool: the configured count.
        assertEquals(3, quizService.resolvePlannedDrawCount(quiz(3, 10)));
        // No configured QPA: the whole pool.
        assertEquals(10, quizService.resolvePlannedDrawCount(quiz(null, 10)));
        // No quiz: zero, not an exception.
        assertEquals(0, quizService.resolvePlannedDrawCount(null));
    }

    private static Quiz quiz(Integer questionsPerAttempt, int poolSize) {
        Quiz quiz = new Quiz();
        quiz.setQuizId(QUIZ_ID);
        quiz.setPublished(true);
        quiz.setQuestionsPerAttempt(questionsPerAttempt);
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

    private static List<QuizAttemptQuestion> drawn(int count) {
        List<QuizAttemptQuestion> rows = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            rows.add(new QuizAttemptQuestion());
        }
        return rows;
    }
}
