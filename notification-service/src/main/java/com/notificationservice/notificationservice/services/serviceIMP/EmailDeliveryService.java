package com.notificationservice.notificationservice.services.serviceIMP;

import com.notificationservice.notificationservice.entity.Notification;
import com.notificationservice.notificationservice.entity.NotificationLog;
import com.notificationservice.notificationservice.repository.NotificationLogRepository;
import com.notificationservice.notificationservice.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * Sends the e-mail part of a notification and keeps the audit trail:
 *   - every attempt INSERTs a new notification_logs row (attempt = previous max + 1) - never updated
 *   - notifications.status is updated to SENT or FAILED
 * Used for the first send (after a Kafka event) and for ADMIN retries.
 * NOT @Transactional on purpose: the (slow) SMTP call must not hold a DB transaction open.
 */
@Service
public class EmailDeliveryService {

    private static final Logger logger = LoggerFactory.getLogger(EmailDeliveryService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final NotificationRepository notificationRepository;
    private final NotificationLogRepository logRepository;

    @Value("${notification.email.from}")
    private String from;

    public EmailDeliveryService(ObjectProvider<JavaMailSender> mailSenderProvider,
                                NotificationRepository notificationRepository,
                                NotificationLogRepository logRepository) {
        this.mailSenderProvider = mailSenderProvider;
        this.notificationRepository = notificationRepository;
        this.logRepository = logRepository;
    }

    /** @return true when the e-mail was handed to the SMTP server. The notification entity is updated and saved. */
    public boolean deliver(Notification notification) {
        Integer max = logRepository.findMaxAttempt(notification.getId());
        int attempt = (max == null ? 0 : max) + 1;

        boolean success;
        String response;
        try {
            JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
            if (mailSender == null) {
                throw new IllegalStateException("Mail sender is not configured (spring.mail.host missing)");
            }
            String to = notification.getRecipientEmail();
            if (to == null || to.isBlank()) {
                throw new IllegalStateException("Recipient has no e-mail address");
            }

            SimpleMailMessage mail = new SimpleMailMessage();
            mail.setFrom(from);
            mail.setTo(to);
            mail.setSubject("[StockPulse] " + notification.getTitle());
            mail.setText(notification.getMessage() + "\n\n- StockPulse");
            mailSender.send(mail);

            success = true;
            response = "Email sent to " + to;
        } catch (Exception e) {
            success = false;
            response = truncate(e.getClass().getSimpleName() + ": " + e.getMessage(), 1000);
            logger.warn("Email attempt {} for notification {} failed: {}", attempt, notification.getId(), response);
        }

        // 1) audit row (always INSERT)
        logRepository.save(NotificationLog.builder()
                .notification(notification)
                .kafkaTopic(notification.getSourceTopic())
                .attempt(attempt)
                .response(response)
                .success(success)
                .build());

        // 2) status on the notification itself
        notification.setStatus(success ? Notification.NotificationStatus.SENT : Notification.NotificationStatus.FAILED);
        notification.setSentAt(success ? LocalDateTime.now() : null);
        notificationRepository.save(notification);
        return success;
    }

    private static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}
