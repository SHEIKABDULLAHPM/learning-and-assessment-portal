package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Integer> {
    Optional<User> findByEmail(String email);
    Optional<User> findByAuthId(String authId);
    Boolean existsByEmail(String email);
    Boolean existsByAuthId(String authId);
    java.util.List<User> findByRole(User.Role role);

    /**
     * Users holding any of the given roles — lets a caller filter in the database
     * instead of loading every user and filtering in Java.
     */
    java.util.List<User> findByRoleIn(java.util.List<User.Role> roles);

    /**
     * Paginated STUDENT search for the Admin Student Management API. Searches are
     * case-insensitive over name/email; filtering is done server-side (never fetch
     * the full user list into React).
     */
    @Query("SELECT u FROM User u WHERE u.role = com.miniprojects.learnandassessportal.model.User.Role.STUDENT "
            + "AND (:search IS NULL OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :search, '%')) "
            + "OR LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%')))")
    Page<User> findStudents(@Param("search") String search, Pageable pageable);

    /**
     * Paginated STUDENT search with server-side enrollment/progression filters.
     * All filters are optional (null = no filter):
     * <ul>
     *   <li>{@code courseId} — restrict to students enrolled in the course</li>
     *   <li>{@code levelId}  — restrict to students with a progress row for the level</li>
     *   <li>{@code status}   — restrict to students whose level progress (in the given
     *       course/level when provided, else any) is at the canonical status</li>
     * </ul>
     */
    @Query("SELECT DISTINCT u FROM User u WHERE u.role = com.miniprojects.learnandassessportal.model.User.Role.STUDENT "
            + "AND (:search IS NULL OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :search, '%')) "
            + "OR LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%'))) "
            + "AND (:courseId IS NULL OR EXISTS (SELECT 1 FROM CourseEnrollment ce WHERE ce.student = u AND ce.course.courseId = :courseId)) "
            + "AND (:levelId IS NULL OR EXISTS (SELECT 1 FROM LevelProgress lp WHERE lp.student = u AND lp.level.levelId = :levelId)) "
            + "AND (:status IS NULL OR EXISTS (SELECT 1 FROM LevelProgress lp2 WHERE lp2.student = u "
            + "AND (:courseId IS NULL OR lp2.course.courseId = :courseId) "
            + "AND (:levelId IS NULL OR lp2.level.levelId = :levelId) "
            + "AND lp2.progressStatus = :status))")
    Page<User> findStudentsFiltered(@Param("search") String search,
                                    @Param("courseId") Integer courseId,
                                    @Param("levelId") Long levelId,
                                    @Param("status") com.miniprojects.learnandassessportal.model.LevelProgress.ProgressStatus status,
                                    Pageable pageable);
}

