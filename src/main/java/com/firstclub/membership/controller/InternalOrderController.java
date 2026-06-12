package com.firstclub.membership.controller;

import com.firstclub.membership.messaging.OrderEvent;
import com.firstclub.membership.messaging.OrderPublisher;
import com.firstclub.membership.dto.CreateOrderRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/**
 * Demo-only: submits a fake order event so the tier-evaluation pipeline can be exercised
 * end-to-end from Swagger. PROD: orders would arrive from the real order service.
 *
 * <p>The hand-off goes through {@link OrderPublisher}: under the {@code kafka} profile it is
 * produced to Kafka (async); in the default no-Docker run it is processed in-process (sync).
 */
@RestController
@RequestMapping("/api/internal/orders")
@RequiredArgsConstructor
@Tag(name = "Internal (demo)", description = "Submit fake order events to drive tier evaluation")
public class InternalOrderController {

    private final OrderPublisher orderPublisher;

    @PostMapping
    @Operation(summary = "Submit a fake order event",
            description = "Body: {userId, amount}. Generates an orderId and submits it for "
                    + "processing (Kafka under the 'kafka' profile, in-process otherwise).")
    public ResponseEntity<Map<String, Object>> publish(@Valid @RequestBody CreateOrderRequest request) {
        String orderId = UUID.randomUUID().toString();
        orderPublisher.publish(new OrderEvent(orderId, request.userId(), request.amount()));
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(Map.of("orderId", orderId, "userId", request.userId(), "status", "ACCEPTED"));
    }
}
