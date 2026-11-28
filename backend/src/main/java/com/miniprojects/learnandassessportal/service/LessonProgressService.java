package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Lesson;
import com.miniprojects.learnandassessportal.model.LessonProgress;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.LessonProgressRepository;
import com.miniprojects.learnandassessportal.repository.LessonRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Server-persisted lesson completion. The course player used to track completion
 * in localStorage only; these endpoints make the server the source of truth
 * (localStorage remains an offline fallback in the UI).
 *
 * The acting user is always derived from the JWT, never from a client-supplied
 * userId, so a student can only read/write their own progress.
 */
@Service
@RequiredArgsConstructor
public class LessonProgressService {

    private final LessonProgressRepository lessonProgressRepository;
    private final LessonRepository lessonRepository;
    private final AuthorizationPolicyService authorizationPolicyService;
    private final LevelProgressionService levelProgressionService;

    @Transactional(readOnly = true)
    public List<Long> getCompletedLessonIds(Integer courseId, String email) {
        User user = authorizationPolicyService.requireUser(email);
        authorizationPolicyService.assertCourseAccess(courseId, email);
        return lessonProgressRepository
                .findByStudent_UserIdAndLesson_Module_Course_CourseId(user.getUserId(), courseId)
                .stream()
                .map(p -> p.getLesson().getLessonId())
                .toList();
    }

    /**
     * Marks a lesson complete or incomplete for the authenticated student and
     * returns the resulting set of completed lesson IDs for the lesson's course,
     * so the client can converge exactly without a second round-trip.
     */
    @Transactional
    public List<Long> setCompleted(Long lessonId, boolean completed, String email) {
        User user = authorizationPolicyService.requireUser(email);
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Lesson not found with ID: " + lessonId));
        Integer courseId = lesson.getModule() != null && lesson.getModule().getCourse() != null
                ? lesson.getModule().getCourse().getCourseId()
                : null;
        if (courseId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lesson has no course");
        }
        // Enrollment / ownership gate: students may only touch lessons of enrolled
        // courses; instructors/admins may manage content they can access.
        authorizationPolicyService.assertCourseAccess(courseId, email);

        // CONTENT gate — the same one that governs READING the lesson. Enrolment alone
        // was not enough: a student could mark every lesson of a LOCKED level (whose
        // content the app refuses to open) complete by calling this endpoint directly,
        // and reconcileLevelLearningProgress below would then publish a COMPLETED learning
        // phase for a level they had never unlocked. Legacy (level-less) modules keep their
        // own sequential unlock rule.
        if (user.getRole() == User.Role.STUDENT) {
            if (lesson.getModule().getLevel() != null) {
                levelProgressionService.assertLevelContentAccessible(
                        user.getUserId(), lesson.getModule().getLevel().getLevelId());
            } else {
                authorizationPolicyService.assertModuleUnlocked(lesson.getModule().getModuleId(), email);
            }
        }

        lessonProgressRepository.findByStudent_UserIdAndLesson_LessonId(user.getUserId(), lessonId)
                .ifPresentOrElse(
                        progress -> {
                            if (!completed) {
                                lessonProgressRepository.delete(progress);
                            }
                        },
                        () -> {
                            if (completed) {
                                lessonProgressRepository.save(new LessonProgress(user, lesson));
                            }
                        });

        // Reconcile the level's LEARNING phase: when the last lesson of the level's
        // linked module(s) is marked complete, learning becomes COMPLETED and the
        // level quiz unlocks (AVAILABLE). Unmarking before the quiz is passed
        // reverts learning; a PASSED quiz is never downgraded.
        if (lesson.getModule() != null && lesson.getModule().getLevel() != null) {
            levelProgressionService.reconcileLevelLearningProgress(
                    user.getUserId(), lesson.getModule().getLevel().getLevelId());
        }

        return lessonProgressRepository
                .findByStudent_UserIdAndLesson_Module_Course_CourseId(user.getUserId(), courseId)
                .stream()
                .map(p -> p.getLesson().getLessonId())
                .toList();
    }
}
