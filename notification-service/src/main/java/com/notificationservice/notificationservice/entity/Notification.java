package com.notificationservice.notificationservice.entity;

import lombok.*;

import javax.persistence.*;
import java.time.LocalDateTime;

/**
 * Table: notifications (stockpulse_notification_db)
 * One row = one message for ONE recipient (shown IN_APP and also e-mailed).
 * (source_event_id + recipient_id) is unique, so a Kafka message that is delivered twice
 * never creates a duplicate notification.
 */
@Entity
@Table(name = "notifications",
        uniqueConstraints = @UniqueConstraint(name = "uk_notification_event_recipient",
                columnNames = {"source_event_id", "recipient_id"}),
        indexes = @Index(name = "idx_notification_recipient", columnList = "recipient_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Notification {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private NotificationChannel channel = NotificationChannel.EMAIL_IN_APP;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 500)
    private String message;

    // user id from user-service (cross-microservice reference, no FK)
    @Column(name = "recipient_id", nullable = false)
    private Long recipientId;

    @Column(name = "recipient_email", length = 100)
    private String recipientEmail;

    // order number (ORD-...) or product id the notification is about
    @Column(name = "reference_id", length = 100)
    private String referenceId;

    // id of the Kafka event that produced this notification (used for de-duplication)
    @Column(name = "source_event_id", nullable = false, length = 100)
    private String sourceEventId;

    // topic the event came from (copied to notification_logs.kafka_topic on every send attempt)
    @Column(name = "source_topic", length = 100)
    private String sourceTopic;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private NotificationStatus status = NotificationStatus.PENDING;

    @Column(name = "created_at", updatable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    public enum NotificationType { ORDER_CONFIRMED, ORDER_CANCELLED, LOW_STOCK }

    public enum NotificationChannel { EMAIL_IN_APP }

    public enum NotificationStatus { PENDING, SENT, FAILED }
}
