package com.orderservice.orderservice.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.orderservice.orderservice.entity.OutboxEvent;
import com.orderservice.orderservice.repository.OutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * OUTBOX -> KAFKA.
 * OrderService already writes an outbox_events row (status PENDING) in the SAME transaction as the order.
 * This class (the "producer", like OrderProducer in InventoryMicroservice) polls the PENDING rows every few
 * seconds and publishes them to the "order-events" topic:
 *    PENDING -> PUBLISHED  (published_at set)   when Kafka acknowledged the message
 *    retry_count + 1                            when Kafka is down; after MAX_RETRIES the row becomes FAILED
 * Because of the outbox, an order is never lost if Kafka is down at the moment the order is placed.
 *
 * Message sent to Kafka:  key = orderId,  value = JSON like
 *   {"eventId":"order-outbox-12","eventType":"ORDER_PLACED","orderId":5,"orderNumber":"ORD-...",
 *    "buyerId":3,"status":"CONFIRMED","buyerEmail":"a@b.com","occurredAt":"..."}
 */
@Component
public class OutboxPublisher {

    private static final Logger logger = LoggerFactory.getLogger(OutboxPublisher.class);
    private static final int MAX_RETRIES = 5;
    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private OutboxRepository outboxRepository;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Value("${app.kafka.topic.order-events}")
    private String topic;

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:5000}")
    public void publishPending() {
        List<OutboxEvent> pending = outboxRepository.findByStatusOrderByIdAsc(OutboxEvent.OutboxStatus.PENDING);
        for (OutboxEvent event : pending) {
            publish(event);
        }
    }

    private void publish(OutboxEvent event) {
        try {
            ObjectNode message = (ObjectNode) JSON.readTree(event.getPayload());
            message.put("eventId", "order-outbox-" + event.getId());   // consumer uses it to ignore duplicates
            message.put("eventType", event.getEventType());
            message.put("occurredAt", String.valueOf(event.getCreatedAt()));

            String key = String.valueOf(event.getAggregateId());
            kafkaTemplate.send(topic, key, JSON.writeValueAsString(message)).get(10, TimeUnit.SECONDS);

            event.setStatus(OutboxEvent.OutboxStatus.PUBLISHED);
            event.setPublishedAt(LocalDateTime.now());
            outboxRepository.save(event);
            logger.info("Outbox event {} ({}) published to topic {}", event.getId(), event.getEventType(), topic);

        } catch (Exception e) {
            int retries = event.getRetryCount() == null ? 1 : event.getRetryCount() + 1;
            event.setRetryCount(retries);
            if (retries >= MAX_RETRIES) {
                event.setStatus(OutboxEvent.OutboxStatus.FAILED);
            }
            outboxRepository.save(event);
            logger.warn("Could not publish outbox event {} (attempt {}): {}", event.getId(), retries, e.getMessage());
        }
    }
}
