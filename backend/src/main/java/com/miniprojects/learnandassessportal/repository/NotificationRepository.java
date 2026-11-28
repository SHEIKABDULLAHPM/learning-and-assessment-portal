package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findTop50ByUser_UserIdOrderByCreatedAtDescNotificationIdDesc(Integer userId);

    long countByUser_UserIdAndReadAtIsNull(Integer userId);

    Optional<Notification> findByNotificationIdAndUser_UserId(Long notificationId, Integer userId);

    /**
     * Marks every unread row for this user read in one statement. Scoped by user id so a
     * caller can never mark somebody else's inbox.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Notification n SET n.readAt = :now WHERE n.user.userId = :userId AND n.readAt IS NULL")
    int markAllRead(@Param("userId") Integer userId, @Param("now") LocalDateTime now);
}
