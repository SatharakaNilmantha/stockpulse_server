package com.notificationservice.notificationservice.repository;

import com.notificationservice.notificationservice.entity.NotificationLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface NotificationLogRepository extends JpaRepository<NotificationLog, Long> {

    List<NotificationLog> findByNotificationIdOrderByAttemptAsc(Long notificationId);

    // highest attempt number so far (0 when nothing has been sent yet)
    @Query("SELECT COALESCE(MAX(l.attempt), 0) FROM NotificationLog l WHERE l.notification.id = :notificationId")
    Integer findMaxAttempt(@Param("notificationId") Long notificationId);

    // Only used when an ADMIN deletes the parent notification (cascade)
    @Modifying
    @Transactional
    @Query("DELETE FROM NotificationLog l WHERE l.notification.id = :notificationId")
    void deleteByNotificationId(@Param("notificationId") Long notificationId);
}
