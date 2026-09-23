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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;
import org.mockito.InOrder;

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
}
