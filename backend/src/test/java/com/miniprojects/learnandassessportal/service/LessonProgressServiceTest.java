package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.Lesson;
import com.miniprojects.learnandassessportal.model.LessonProgress;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.LessonProgressRepository;
import com.miniprojects.learnandassessportal.repository.LessonRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LessonProgressServiceTest {

    @Mock
    private LessonProgressRepository lessonProgressRepository;
    @Mock
    private LessonRepository lessonRepository;
    @Mock
    private AuthorizationPolicyService authorizationPolicyService;
    @Mock
    private LevelProgressionService levelProgressionService;

    @InjectMocks
    private LessonProgressService lessonProgressService;

    private static final Integer USER_ID = 7;
    private static final String EMAIL = "student@example.com";
    private static final Integer COURSE_ID = 3;

    @Test
    void getCompletedLessonIdsShouldDelegateToTheCourseScopedRepositoryQuery() {
        User user = user();
        Lesson lessonA = lesson(11L);
        Lesson lessonB = lesson(12L);
        LessonProgress pa = new LessonProgress(user, lessonA);
        LessonProgress pb = new LessonProgress(user, lessonB);
        LessonProgress pc = new LessonProgress(user, lesson(13L)); // another course

        when(authorizationPolicyService.requireUser(EMAIL)).thenReturn(user);
        when(lessonProgressRepository.findByStudent_UserIdAndLesson_Module_Course_CourseId(
                USER_ID, COURSE_ID)).thenReturn(List.of(pa, pb, pc));

        List<Long> ids = lessonProgressService.getCompletedLessonIds(COURSE_ID, EMAIL);

        assertEquals(List.of(11L, 12L, 13L), ids);
        verify(authorizationPolicyService).assertCourseAccess(COURSE_ID, EMAIL);
    }

    @Test
    void setCompletedTrueShouldPersistWhenNoRowExists() {
        User user = user();
        Lesson lesson = lesson(11L);

        when(authorizationPolicyService.requireUser(EMAIL)).thenReturn(user);
        when(lessonRepository.findById(11L)).thenReturn(Optional.of(lesson));
        when(lessonProgressRepository.findByStudent_UserIdAndLesson_LessonId(USER_ID, 11L))
                .thenReturn(Optional.empty());
        when(lessonProgressRepository.findByStudent_UserIdAndLesson_Module_Course_CourseId(USER_ID, COURSE_ID))
                .thenReturn(List.of(new LessonProgress(user, lesson)));

        List<Long> ids = lessonProgressService.setCompleted(11L, true, EMAIL);

        assertTrue(ids.contains(11L));
        verify(lessonProgressRepository).save(any(LessonProgress.class));
        verify(lessonProgressRepository, never()).delete(any());
    }

    @Test
    void setCompletedFalseShouldDeleteWhenRowExists() {
        User user = user();
        Lesson lesson = lesson(11L);
        LessonProgress existing = new LessonProgress(user, lesson);

        when(authorizationPolicyService.requireUser(EMAIL)).thenReturn(user);
        when(lessonRepository.findById(11L)).thenReturn(Optional.of(lesson));
        when(lessonProgressRepository.findByStudent_UserIdAndLesson_LessonId(USER_ID, 11L))
                .thenReturn(Optional.of(existing));
        when(lessonProgressRepository.findByStudent_UserIdAndLesson_Module_Course_CourseId(USER_ID, COURSE_ID))
                .thenReturn(List.of());

        List<Long> ids = lessonProgressService.setCompleted(11L, false, EMAIL);

        assertTrue(ids.isEmpty());
        verify(lessonProgressRepository).delete(existing);
        verify(lessonProgressRepository, never()).save(any());
    }

    @Test
    void setCompletedShouldRejectLessonWithoutCourse() {
        User user = user();
        Lesson orphan = new Lesson();
        orphan.setLessonId(99L);

        when(authorizationPolicyService.requireUser(EMAIL)).thenReturn(user);
        when(lessonRepository.findById(99L)).thenReturn(Optional.of(orphan));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> lessonProgressService.setCompleted(99L, true, EMAIL)
        );

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(authorizationPolicyService, never()).assertCourseAccess(any(), any());
    }

    /**
     * A LOCKED level's lessons must not be markable as complete.
     *
     * <p>Regression guard: only course enrolment was checked, so a student could POST
     * {@code completed=true} for every lesson of a level whose content the app refuses to
     * open; reconcileLevelLearningProgress then published a COMPLETED learning phase for a
     * level the student had never unlocked.</p>
     */
    @Test
    void setCompletedShouldRefuseALockedLevelsLesson() {
        User user = user();
        Lesson locked = levelLesson(21L, 40L);

        when(authorizationPolicyService.requireUser(EMAIL)).thenReturn(user);
        when(lessonRepository.findById(21L)).thenReturn(Optional.of(locked));
        org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "This level is currently locked. Complete the previous level first."))
                .when(levelProgressionService)
                .assertLevelContentAccessible(USER_ID, 40L);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> lessonProgressService.setCompleted(21L, true, EMAIL));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(lessonProgressRepository, never()).save(any(LessonProgress.class));
        verify(levelProgressionService, never()).reconcileLevelLearningProgress(any(), any());
    }

    /** A legacy module the student has not reached yet stays closed for the same reason. */
    @Test
    void setCompletedShouldRefuseALockedLegacyModulesLesson() {
        User user = user();
        Lesson lesson = lesson(22L);
        lesson.getModule().setModuleId(5);

        when(authorizationPolicyService.requireUser(EMAIL)).thenReturn(user);
        when(lessonRepository.findById(22L)).thenReturn(Optional.of(lesson));
        org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Pass the previous module's quiz to unlock this module"))
                .when(authorizationPolicyService).assertModuleUnlocked(5, EMAIL);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> lessonProgressService.setCompleted(22L, true, EMAIL));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(lessonProgressRepository, never()).save(any(LessonProgress.class));
    }

    private static Lesson levelLesson(Long lessonId, Long levelId) {
        Lesson lesson = lesson(lessonId);
        com.miniprojects.learnandassessportal.model.CourseLevel level =
                new com.miniprojects.learnandassessportal.model.CourseLevel();
        level.setLevelId(levelId);
        lesson.getModule().setLevel(level);
        return lesson;
    }

    private static User user() {
        User user = new User();
        user.setUserId(USER_ID);
        user.setEmail(EMAIL);
        user.setRole(User.Role.STUDENT);
        return user;
    }

    private static Lesson lesson(Long lessonId) {
        Course course = new Course();
        course.setCourseId(COURSE_ID);
        Module module = new Module();
        module.setCourse(course);
        Lesson lesson = new Lesson();
        lesson.setLessonId(lessonId);
        lesson.setModule(module);
        return lesson;
    }
}
