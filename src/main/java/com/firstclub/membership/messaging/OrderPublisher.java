package com.firstclub.membership.messaging;

/**
 * Abstraction over how an order event is handed off for processing.
 *
 * <p>Two implementations select by Spring profile so the same controller works in both run
 * modes:
 * <ul>
 *   <li>{@link OrderProducer} ({@code kafka} profile) — publishes to Kafka keyed by userId;
 *       a consumer processes it asynchronously. This is the production-like path.</li>
 *   <li>{@code DirectOrderPublisher} (default, no broker) — calls
 *       {@link OrderProcessingService#process(OrderEvent)} in-process so the app runs with
 *       zero external infrastructure (no Docker/Kafka). Same business logic, synchronous.</li>
 * </ul>
 */
public interface OrderPublisher {
    void publish(OrderEvent event);
}
