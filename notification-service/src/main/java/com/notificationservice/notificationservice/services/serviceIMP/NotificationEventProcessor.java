package com.notificationservice.notificationservice.services.serviceIMP;

import com.notificationservice.notificationservice.dto.UserContact;
import com.notificationservice.notificationservice.entity.Notification;
import com.notificationservice.notificationservice.entity.Notification.NotificationType;
import com.notificationservice.notificationservice.repository.NotificationRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns Kafka events into notifications (the "CREATE (auto)" rows of the CRUD matrix):
 *   order-events -> ORDER_CONFIRMED / ORDER_CANCELLED  for the buyer           (EMAIL + IN_APP, PENDING)
 *   stock-events -> LOW_STOCK                          for every manager       (EMAIL + IN_APP, PENDING)
 * Afterwards the e-mail is sent right away (status -> SENT / FAILED, one notification_logs row per attempt).
 */
@Service
public class NotificationEventProcessor {

    private static final Logger logger = LoggerFactory.getLogger(NotificationEventProcessor.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final NotificationRepository notificationRepository;
    private final EmailDeliveryService emailDeliveryService;
    private final UserClient userClient;

    @Value("${notification.low-stock.recipient-roles:MANAGER}")
    private String lowStockRoles;

    public NotificationEventProcessor(NotificationRepository notificationRepository,
                                      EmailDeliveryService emailDeliveryService,
                                      UserClient userClient) {
        this.notificationRepository = notificationRepository;
        this.emailDeliveryService = emailDeliveryService;
        this.userClient = userClient;
    }

    // ------------------------------------------------------------------ order-events
    public void handleOrderEvent(String topic, String rawJson) {
        JsonNode event = parse(rawJson);
        if (event == null) return;

        String eventType = text(event, "eventType");
        // order-service event names -> notification types
        NotificationType type;
        if ("ORDER_PLACED".equals(eventType)) {
            type = NotificationType.ORDER_CONFIRMED;       // order placed + stock reserved = CONFIRMED
        } else if ("ORDER_CANCELLED".equals(eventType)) {
            type = NotificationType.ORDER_CANCELLED;
        } else {
            logger.info("Ignoring order event '{}' (no notification for it)", eventType);
            return;
        }

        long buyerId = event.path("buyerId").asLong(0);
        String orderNumber = text(event, "orderNumber");
        if (buyerId == 0 || orderNumber == null) {
            logger.warn("Order event without buyerId/orderNumber ignored: {}", rawJson);
            return;
        }

        String title = type == NotificationType.ORDER_CONFIRMED ? "Order confirmed" : "Order cancelled";
        String message = type == NotificationType.ORDER_CONFIRMED
                ? "Your order " + orderNumber + " has been confirmed."
                : "Your order " + orderNumber + " has been cancelled.";

        // The producer puts the buyer's e-mail in the event when it knows it; otherwise ask user-service.
        String email = text(event, "buyerEmail");
        if (email == null) {
            try {
                email = userClient.findById(buyerId).map(UserContact::getEmail).orElse(null);
            } catch (Exception e) {
                logger.warn("Could not look up e-mail of user {}: {} (in-app notification is still created)", buyerId, e.getMessage());
            }
        }

        createAndDeliver(type, title, message, buyerId, email, orderNumber,
                sourceEventId(event, topic, rawJson), topic);
    }

    // ------------------------------------------------------------------ stock-events
    public void handleStockEvent(String topic, String rawJson) {
        JsonNode event = parse(rawJson);
        if (event == null) return;

        String eventType = text(event, "eventType");
        if (!"LOW_STOCK".equals(eventType)) {
            logger.info("Ignoring stock event '{}'", eventType);
            return;
        }

        String name = text(event, "name");
        String sku = text(event, "sku");
        int quantity = event.path("quantityAvailable").asInt(0);
        int threshold = event.path("lowStockThreshold").asInt(0);
        String productId = text(event, "productId");

        String title = "Low stock: " + (name == null ? "product " + productId : name);
        String message = "Product " + (name == null ? productId : name)
                + (sku == null ? "" : " (SKU " + sku + ")")
                + " is running low: " + quantity + " left (threshold " + threshold + ").";

        // recipients = all active users with a manager role; errors are thrown so Kafka retries the message
        Map<Long, UserContact> managers = new LinkedHashMap<>();
        for (String role : lowStockRoles.split(",")) {
            if (role.isBlank()) continue;
            for (UserContact user : userClient.findByRole(role.trim())) {
                managers.putIfAbsent(user.getId(), user);
            }
        }
        if (managers.isEmpty()) {
            logger.warn("LOW_STOCK for product {} but no active user with role(s) {} was found", productId, lowStockRoles);
            return;
        }

        String eventId = sourceEventId(event, topic, rawJson);
        for (UserContact manager : managers.values()) {
            createAndDeliver(NotificationType.LOW_STOCK, title, message, manager.getId(), manager.getEmail(),
                    productId, eventId, topic);
        }
    }

    // ------------------------------------------------------------------ helpers
    private void createAndDeliver(NotificationType type, String title, String message, Long recipientId,
                                  String recipientEmail, String referenceId, String sourceEventId, String topic) {

        // Kafka delivers at-least-once: the same event twice must not create two notifications
        if (notificationRepository.existsBySourceEventIdAndRecipientId(sourceEventId, recipientId)) {
            logger.info("Event {} already processed for user {} - skipped", sourceEventId, recipientId);
            return;
        }

        Notification saved;
        try {
            saved = notificationRepository.save(Notification.builder()
                    .type(type)
                    .title(truncate(title, 150))
                    .message(truncate(message, 500))
                    .recipientId(recipientId)
                    .recipientEmail(recipientEmail)
                    .referenceId(referenceId)
                    .sourceEventId(sourceEventId)
                    .sourceTopic(topic)
                    .build());                             // channel = EMAIL_IN_APP, status = PENDING
        } catch (DataIntegrityViolationException duplicate) {
            logger.info("Event {} was saved by another consumer - skipped", sourceEventId);
            return;
        }

        logger.info("Notification {} ({}) created for user {}", saved.getId(), type, recipientId);
        emailDeliveryService.deliver(saved);               // PENDING -> SENT / FAILED
    }

    private static JsonNode parse(String rawJson) {
        if (rawJson == null) {
            logger.warn("Empty Kafka message ignored (deserialization failed?)");
            return null;
        }
        try {
            return JSON.readTree(rawJson);
        } catch (Exception e) {
            logger.warn("Invalid JSON in Kafka message ignored: {}", rawJson);
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return (value == null || value.isNull() || value.asText().isBlank()) ? null : value.asText();
    }

    private static String sourceEventId(JsonNode event, String topic, String rawJson) {
        String id = text(event, "eventId");
        return id != null ? id : topic + ":" + Integer.toHexString(rawJson.hashCode());
    }

    private static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}
