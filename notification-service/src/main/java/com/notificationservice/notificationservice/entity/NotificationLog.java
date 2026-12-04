package com.notificationservice.notificationservice.entity;

import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import javax.persistence.*;
import java.time.LocalDateTime;

/**
 * Table: notification_logs - delivery AUDIT TRAIL (append only).
 * Every e-mail send attempt (first send and every ADMIN retry) inserts a NEW row.
 * Rows are never updated (all columns are updatable=false). They are only removed
 * when the parent notification is deleted by an ADMIN (cascade).
 */
@Entity
@Table(name = "notification_logs",
        indexes = @Index(name = "idx_log_notification", columnList = "notification_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class NotificationLog {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notification_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Notification notification;

    @Column(name = "kafka_topic", length = 100, updatable = false)
    private String kafkaTopic;

    @Column(nullable = false, updatable = false)
    private Integer attempt;

    @Column(columnDefinition = "TEXT", updatable = false)
    private String response;

    @Column(nullable = false, updatable = false)
    private Boolean success;

    @Column(name = "created_at", updatable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();
}
