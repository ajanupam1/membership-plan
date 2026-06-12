package com.firstclub.membership.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** Demo-only payload for publishing a fake order event to Kafka. */
public record CreateOrderRequest(
        @NotNull Long userId,
        @NotNull @Positive BigDecimal amount
) {
}
