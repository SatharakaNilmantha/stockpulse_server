package com.notificationservice.notificationservice.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Topic beans work like kafkaTopicConfig in InventoryMicroservice/order.
 * The producers (order-service, inventory-service) create the topics too; creating an existing
 * topic is harmless, so it does not matter which service starts first.
 */
@Configuration
public class KafkaConfig {

    @Bean
    public NewTopic orderEventsTopic(@Value("${app.kafka.topic.order-events}") String name) {
        return TopicBuilder.name(name).partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic stockEventsTopic(@Value("${app.kafka.topic.stock-events}") String name) {
        return TopicBuilder.name(name).partitions(1).replicas(1).build();
    }

    /**
     * If a listener throws (e.g. user-service is down while resolving managers), retry 3 more times
     * (2 seconds apart) before the message is skipped. Spring Boot applies this bean to every @KafkaListener.
     */
    @Bean
    public DefaultErrorHandler kafkaErrorHandler() {
        return new DefaultErrorHandler(new FixedBackOff(2000L, 3L));
    }
}
