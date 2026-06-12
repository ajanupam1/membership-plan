package com.firstclub.membership.messaging;

import java.math.BigDecimal;

/**
 * An order placed by a user, carried over Kafka.
 *
 * <p>Produced with {@code key = userId} so all of one user's orders land on the same
 * partition and are therefore processed serially — the per-user aggregate is
 * single-threaded by construction. {@code orderId} is the natural dedup key.
 */
public record OrderEvent(String orderId, Long userId, BigDecimal amount) {
}
