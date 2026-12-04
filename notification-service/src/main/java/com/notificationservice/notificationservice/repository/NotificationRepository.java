package com.notificationservice.notificationservice.repository;

import com.notificationservice.notificationservice.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    // GET /api/notifications/my  ->  SELECT WHERE recipient_id = ? (paginated)
    Page<Notification> findByRecipientId(Long recipientId, Pageable pageable);

    boolean existsBySourceEventIdAndRecipientId(String sourceEventId, Long recipientId);

    // PATCH /api/notifications/read-all  ->  UPDATE read_at = NOW() WHERE recipient_id = ? AND read_at IS NULL
    @Modifying(clearAutomatically = true)
    @Transactional
    @Query("UPDATE Notification n SET n.readAt = :now WHERE n.recipientId = :userId AND n.readAt IS NULL")
    int markAllRead(@Param("userId") Long userId, @Param("now") LocalDateTime now);
}
