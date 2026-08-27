package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.ReattemptRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReattemptRequestRepository extends JpaRepository<ReattemptRequest, Long> {

    List<ReattemptRequest> findByStudent_UserIdAndLevel_LevelIdOrderByCreatedAtDesc(Integer userId, Long levelId);

    List<ReattemptRequest> findByStudent_UserIdAndCourse_CourseIdOrderByCreatedAtDesc(Integer userId, Integer courseId);

    Optional<ReattemptRequest> findByStudent_UserIdAndLevel_LevelIdAndStatus(Integer userId, Long levelId, ReattemptRequest.RequestStatus status);

    List<ReattemptRequest> findByLevel_LevelIdAndStatus(Long levelId, ReattemptRequest.RequestStatus status);

    List<ReattemptRequest> findByCourse_CourseIdAndStatus(Integer courseId, ReattemptRequest.RequestStatus status);

    boolean existsByStudent_UserIdAndLevel_LevelIdAndStatus(Integer userId, Long levelId, ReattemptRequest.RequestStatus status);

    void deleteByCourse_CourseId(Integer courseId);

    void deleteByStudent_UserId(Integer userId);

    void deleteByLevel_LevelId(Long levelId);
}
