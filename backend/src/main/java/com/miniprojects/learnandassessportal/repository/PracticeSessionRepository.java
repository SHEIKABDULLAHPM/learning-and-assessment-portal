package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.PracticeSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PracticeSessionRepository extends JpaRepository<PracticeSession, Long> {

    /** The student's most recent session in any state — used to reuse/close it. */
    Optional<PracticeSession> findFirstByUser_UserIdOrderByStartedAtDescSessionIdDesc(Integer userId);

    List<PracticeSession> findByUser_UserIdAndStatus(Integer userId, PracticeSession.Status status);

    List<PracticeSession> findByUser_UserId(Integer userId);
}
