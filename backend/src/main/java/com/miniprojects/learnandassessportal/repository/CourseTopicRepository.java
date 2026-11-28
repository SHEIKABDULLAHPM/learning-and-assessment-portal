package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.CourseTopic;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CourseTopicRepository extends JpaRepository<CourseTopic, Long> {

    List<CourseTopic> findByCourseIdOrderByTopicIdAsc(Integer courseId);

    Optional<CourseTopic> findByTopicIdAndCourseId(Long topicId, Integer courseId);
}
