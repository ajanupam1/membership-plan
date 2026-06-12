package com.firstclub.membership.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes order events and delegates to {@link OrderProcessingService}. Concurrency
 * (dedup, partition-serial aggregate write) lives in the service so it is testable
 * without a broker.
 *
 * <p>Active only under the {@code kafka} profile; the default (no-Docker) run processes
 * orders in-process via {@code DirectOrderPublisher} instead.
 */
@Component
@Profile("kafka")
@RequiredArgsConstructor
@Slf4j
public class OrderConsumer {

    private final OrderProcessingService processingService;

    @KafkaListener(
            topics = "${app.kafka.orders-topic}",
            groupId = "${spring.kafka.consumer.group-id}")
    public void onOrder(OrderEvent event) {
        log.info("Received order {} for user {}", event.orderId(), event.userId());
        processingService.process(event);
    }
}
