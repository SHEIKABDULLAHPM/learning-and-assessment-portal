<<<<<<< Updated upstream
package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.ProctoringViolation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProctoringViolationRepository extends JpaRepository<ProctoringViolation, Long> {

    List<ProctoringViolation> findBySession_SessionIdOrderByDetectedAtDesc(String sessionId);

    List<ProctoringViolation> findBySession_Assessment_AssessmentIdOrderByDetectedAtDesc(Long assessmentId);

    List<ProctoringViolation> findBySession_SessionIdInOrderByDetectedAtDesc(List<String> sessionIds);

    void deleteBySession_Assessment_Course_CourseId(Integer courseId);
}
=======
package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.ProctoringViolation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProctoringViolationRepository extends JpaRepository<ProctoringViolation, Long> {

    List<ProctoringViolation> findBySession_SessionIdOrderByDetectedAtDesc(String sessionId);

    List<ProctoringViolation> findBySession_Assessment_AssessmentIdOrderByDetectedAtDesc(Long assessmentId);

    List<ProctoringViolation> findBySession_SessionIdInOrderByDetectedAtDesc(List<String> sessionIds);

    void deleteBySession_Assessment_Course_CourseId(Integer courseId);
}
>>>>>>> Stashed changes
