package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.Question;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    List<Question> findByQuiz_QuizId(Long quizId);

    /** FK-safe cleanup: questions must be removed before their quiz (questions.quiz_id NO ACTION). */
    void deleteByQuiz_QuizId(Long quizId);

    /** Remove all questions held by quizzes of a module (before deleting the module). */
    void deleteByQuiz_Module_ModuleId(Integer moduleId);

    /** Remove all questions held by quizzes of a course (before deleting the course). */
    void deleteByQuiz_Module_Course_CourseId(Integer courseId);
}
