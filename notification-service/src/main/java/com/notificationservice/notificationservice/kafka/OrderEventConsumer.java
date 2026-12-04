package com.notificationservice.notificationservice.kafka;

import com.notificationservice.notificationservice.services.serviceIMP.NotificationEventProcessor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

/** @KafkaListener("order-events") - same style as InventoryMicroservice's OrderConsumer. */
@Service
public class OrderEventConsumer {

    private static final Logger logger = LoggerFactory.getLogger(OrderEventConsumer.class);

    private final NotificationEventProcessor processor;

    public OrderEventConsumer(NotificationEventProcessor processor) {
        this.processor = processor;
    }

    @KafkaListener(
            topics = "${app.kafka.topic.order-events}",
            groupId = "${spring.kafka.consumer.group-id}"
    )
    public void onOrderEvent(ConsumerRecord<String, String> record) {
        logger.info("Received order event: topic={} key={} value={}", record.topic(), record.key(), record.value());
        processor.handleOrderEvent(record.topic(), record.value());
    }
}
