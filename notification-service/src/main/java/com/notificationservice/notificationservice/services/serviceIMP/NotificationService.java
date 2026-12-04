package com.notificationservice.notificationservice.services.serviceIMP;

import com.notificationservice.notificationservice.dto.NotificationDto;
import com.notificationservice.notificationservice.dto.NotificationLogDto;
import com.notificationservice.notificationservice.entity.Notification;
import com.notificationservice.notificationservice.entity.NotificationLog;
import com.notificationservice.notificationservice.exception.NotFoundException;
import com.notificationservice.notificationservice.repository.NotificationLogRepository;
import com.notificationservice.notificationservice.repository.NotificationRepository;
import com.notificationservice.notificationservice.services.NotificationServices;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class NotificationService implements NotificationServices {

    private static final Logger logger = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;
    private final NotificationLogRepository logRepository;
    private final EmailDeliveryService emailDeliveryService;
    private final UserClient userClient;

    public NotificationService(NotificationRepository notificationRepository,
                               NotificationLogRepository logRepository,
                               EmailDeliveryService emailDeliveryService,
                               UserClient userClient) {
        this.notificationRepository = notificationRepository;
        this.logRepository = logRepository;
        this.emailDeliveryService = emailDeliveryService;
        this.userClient = userClient;
    }

    // ---------------------------------------------------------------- READ
    @Override
    public Page<NotificationDto> getMyNotifications(Long userId, Pageable pageable) {
        return notificationRepository.findByRecipientId(userId, pageable).map(this::toDto);
    }

    @Override
    public Page<NotificationDto> getAllNotifications(Pageable pageable) {
        return notificationRepository.findAll(pageable).map(this::toDto);
    }

    @Override
    public List<NotificationLogDto> getLogs(Long notificationId) {
        if (!notificationRepository.existsById(notificationId)) {
            throw new NotFoundException("Notification not found with id : " + notificationId);
        }
        return logRepository.findByNotificationIdOrderByAttemptAsc(notificationId).stream()
                .map(l -> toLogDto(l, notificationId))
                .collect(Collectors.toList());
    }

    // ---------------------------------------------------------------- UPDATE
    /** PATCH /{id}/read - only the owner. UPDATE read_at = NOW() */
    @Override
    @Transactional
    public String markAsRead(Long notificationId, Long userId) {
        Notification notification = find(notificationId);
        if (userId == null || !notification.getRecipientId().equals(userId)) {
            throw new AccessDeniedException("Not your notification");
        }
        if (notification.getReadAt() == null) {
            notification.setReadAt(LocalDateTime.now());
            notificationRepository.save(notification);
        }
        return "Notification marked as read";
    }

    /** PATCH /read-all - UPDATE read_at = NOW() WHERE recipient_id = ? AND read_at IS NULL */
    @Override
    public String markAllAsRead(Long userId) {
        if (userId == null) {
            throw new AccessDeniedException("Unknown user");
        }
        int updated = notificationRepository.markAllRead(userId, LocalDateTime.now());
        return updated + " notification(s) marked as read";
    }

    /** POST /{id}/retry (ADMIN) - send the e-mail again; adds a NEW notification_logs row (attempt + 1). */
    @Override
    public NotificationDto retry(Long notificationId) {
        Notification notification = find(notificationId);

        // e-mail address missing (e.g. user-service was down earlier)? try to fetch it now
        if (notification.getRecipientEmail() == null || notification.getRecipientEmail().isBlank()) {
            try {
                userClient.findById(notification.getRecipientId()).ifPresent(u -> notification.setRecipientEmail(u.getEmail()));
            } catch (Exception e) {
                logger.warn("Could not look up e-mail for retry of notification {}: {}", notificationId, e.getMessage());
            }
        }

        emailDeliveryService.deliver(notification);        // INSERT log + UPDATE status SENT/FAILED
        return toDto(notification);
    }

    // ---------------------------------------------------------------- DELETE
    /** DELETE /{id} (ADMIN) - physical delete; its notification_logs rows are removed with it (cascade). */
    @Override
    @Transactional
    public String delete(Long notificationId) {
        Notification notification = find(notificationId);
        logRepository.deleteByNotificationId(notificationId);
        notificationRepository.delete(notification);
        return "Notification deleted successfully with id : " + notificationId;
    }

    // ---------------------------------------------------------------- helpers
    private Notification find(Long id) {
        return notificationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Notification not found with id : " + id));
    }

    private NotificationDto toDto(Notification n) {
        return NotificationDto.builder()
                .id(n.getId())
                .type(n.getType().name())
                .channel(n.getChannel().name())
                .title(n.getTitle())
                .message(n.getMessage())
                .recipientId(n.getRecipientId())
                .recipientEmail(n.getRecipientEmail())
                .referenceId(n.getReferenceId())
                .status(n.getStatus().name())
                .createdAt(n.getCreatedAt())
                .sentAt(n.getSentAt())
                .readAt(n.getReadAt())
                .build();
    }

    private NotificationLogDto toLogDto(NotificationLog l, Long notificationId) {
        return NotificationLogDto.builder()
                .id(l.getId())
                .notificationId(notificationId)
                .kafkaTopic(l.getKafkaTopic())
                .attempt(l.getAttempt())
                .response(l.getResponse())
                .success(l.getSuccess())
                .createdAt(l.getCreatedAt())
                .build();
    }
}
