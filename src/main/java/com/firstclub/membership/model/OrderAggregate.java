package com.firstclub.membership.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/**
 * Per-user, per-month rollup of order activity — the input to tier evaluation.
 *
 * <p>The unique constraint on {@code (user_id, period)} backs the UPSERT
 * ({@code INSERT ... ON CONFLICT ... DO UPDATE}) the Kafka consumer uses to increment
 * counts idempotently at the row level.
 */
@Entity
@Table(
        name = "order_aggregate",
        uniqueConstraints = @UniqueConstraint(
                name = "ux_order_aggregate_user_period",
                columnNames = {"user_id", "period"})
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderAggregate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** Calendar month in YYYY-MM form, e.g. "2026-06". */
    @Column(nullable = false)
    private String period;

    @Column(name = "order_count", nullable = false)
    private int orderCount;

    @Column(name = "total_spend", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalSpend;
}
