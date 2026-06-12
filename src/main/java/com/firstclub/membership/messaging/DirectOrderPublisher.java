package com.firstclub.membership.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Default {@link OrderPublisher}: processes the order in-process, with no Kafka broker.
 *
 * <p>Active whenever the {@code kafka} profile is NOT enabled, so {@code mvn spring-boot:run}
 * works on a machine with only a JDK (no Docker). It runs the exact same
 * {@link OrderProcessingService#process(OrderEvent)} the Kafka consumer would — dedup,
 * aggregate upsert, tier re-evaluation — just synchronously on the request thread.
 *
 * <p>Trade-off vs the Kafka path: no partition-by-userId serialization. That guarantee is a
 * property of the production-like {@code docker} profile; for a single-process local demo,
 * synchronous processing is race-free by construction.
 */
@Component
@Profile("!kafka")
@RequiredArgsConstructor
@Slf4j
public class DirectOrderPublisher implements OrderPublisher {

    private final OrderProcessingService processingService;

    @Override
    public void publish(OrderEvent event) {
        log.info("Processing order {} for user {} in-process (no Kafka).",
                event.orderId(), event.userId());
        processingService.process(event);
    }
}
