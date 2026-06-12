package com.firstclub.membership.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Dedup table for at-least-once Kafka delivery. The consumer inserts a row BEFORE
 * processing an order; a duplicate-key violation means the order was already handled and
 * the whole message is skipped. This makes a non-idempotent operation (incrementing an
 * aggregate) safe under redelivery.
 */
@Entity
@Table(name = "processed_order")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProcessedOrder {

    /** The order's natural id (from the producer). */
    @Id
    @Column(name = "order_id")
    private String orderId;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;
}
