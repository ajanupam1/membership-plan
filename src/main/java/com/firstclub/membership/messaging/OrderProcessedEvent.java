package com.firstclub.membership.messaging;

/**
 * In-process Spring application event published after an order aggregate is updated.
 * A listener re-evaluates the user's tier.
 *
 * <p>PROD: this would be its own Kafka topic written via a transactional outbox, so tier
 * evaluation is decoupled and independently scalable/retryable rather than running inline.
 */
public record OrderProcessedEvent(Long userId) {
}
