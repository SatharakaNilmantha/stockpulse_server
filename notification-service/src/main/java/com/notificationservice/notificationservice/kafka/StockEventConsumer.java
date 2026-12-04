package com.notificationservice.notificationservice.kafka;

import com.notificationservice.notificationservice.services.serviceIMP.NotificationEventProcessor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

/** @KafkaListener("stock-events") - LOW_STOCK alerts for managers. */
@Service
public class StockEventConsumer {

    private static final Logger logger = LoggerFactory.getLogger(StockEventConsumer.class);

    private final NotificationEventProcessor processor;

    public StockEventConsumer(NotificationEventProcessor processor) {
        this.processor = processor;
    }

    @KafkaListener(
            topics = "${app.kafka.topic.stock-events}",
            groupId = "${spring.kafka.consumer.group-id}"
    )
    public void onStockEvent(ConsumerRecord<String, String> record) {
        logger.info("Received stock event: topic={} key={} value={}", record.topic(), record.key(), record.value());
        processor.handleStockEvent(record.topic(), record.value());
    }
}
