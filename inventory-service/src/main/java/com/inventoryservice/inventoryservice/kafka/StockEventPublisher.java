package com.inventoryservice.inventoryservice.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.inventoryservice.inventoryservice.entity.Product;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;

/**
 * Publishes LOW_STOCK events to the "stock-events" topic (producer side, like OrderProducer in InventoryMicroservice).
 *
 * An event is sent only when the available quantity CROSSES the product's low_stock_threshold
 * (was above it, now at/below it) or drops to 0 - so a manager is not spammed on every single order.
 * The message is sent AFTER the stock transaction commits (nothing is published if it rolls back) and a Kafka
 * problem can never make the stock operation fail.
 *
 * Message: key = productId, value = JSON
 *   {"eventId":"stock-7-1764412345678","eventType":"LOW_STOCK","productId":7,"sku":"...","name":"...",
 *    "quantityAvailable":4,"lowStockThreshold":10,"occurredAt":"..."}
 */
@Service
public class StockEventPublisher {

    private static final Logger logger = LoggerFactory.getLogger(StockEventPublisher.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Value("${app.kafka.topic.stock-events}")
    private String topic;

    public void publishLowStockIfCrossed(Product product, int oldQuantity, int newQuantity) {
        Integer threshold = product.getLowStockThreshold();
        if (threshold == null) return;

        boolean crossedThreshold = oldQuantity > threshold && newQuantity <= threshold;
        boolean runOut = oldQuantity > 0 && newQuantity <= 0;
        if (!crossedThreshold && !runOut) return;

        Runnable send = () -> send(product, Math.max(newQuantity, 0), threshold);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    private void send(Product product, int quantity, int threshold) {
        try {
            long now = System.currentTimeMillis();
            ObjectNode message = JSON.createObjectNode();
            message.put("eventId", "stock-" + product.getId() + "-" + now);
            message.put("eventType", "LOW_STOCK");
            message.put("productId", product.getId());
            message.put("sku", product.getSku());
            message.put("name", product.getName());
            message.put("quantityAvailable", quantity);
            message.put("lowStockThreshold", threshold);
            message.put("occurredAt", Instant.ofEpochMilli(now).toString());

            kafkaTemplate.send(topic, String.valueOf(product.getId()), JSON.writeValueAsString(message));
            logger.info("LOW_STOCK event sent to topic {} for product {} (quantity {})", topic, product.getId(), quantity);
        } catch (Exception e) {
            // never break the stock operation because of Kafka
            logger.warn("Could not publish LOW_STOCK event for product {}: {}", product.getId(), e.getMessage());
        }
    }
}
