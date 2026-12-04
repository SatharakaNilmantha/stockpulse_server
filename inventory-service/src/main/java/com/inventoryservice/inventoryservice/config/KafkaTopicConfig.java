package com.inventoryservice.inventoryservice.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/** Creates the "stock-events" topic on startup (same idea as kafkaTopicConfig in InventoryMicroservice/order). */
@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic stockEventsTopic(@Value("${app.kafka.topic.stock-events}") String topicName) {
        return TopicBuilder.name(topicName).partitions(1).replicas(1).build();
    }
}
