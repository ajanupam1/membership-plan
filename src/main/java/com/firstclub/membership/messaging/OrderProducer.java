package com.firstclub.membership.messaging;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Kafka {@link OrderPublisher} (active only under the {@code kafka} profile). The Kafka
 * message key is the userId, so every order for a given user is routed to the same partition
 * (per-user serial processing downstream).
 */
@Component
@Profile("kafka")
@Slf4j
public class OrderProducer implements OrderPublisher {

    private final KafkaTemplate<String, OrderEvent> kafkaTemplate;
    private final String topic;

    public OrderProducer(KafkaTemplate<String, OrderEvent> kafkaTemplate,
                         @Value("${app.kafka.orders-topic}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    @Override
    public void publish(OrderEvent event) {
        // key = userId → same partition for a user → serial processing.
        kafkaTemplate.send(topic, String.valueOf(event.userId()), event);
        log.info("Published order {} for user {}", event.orderId(), event.userId());
    }
}
