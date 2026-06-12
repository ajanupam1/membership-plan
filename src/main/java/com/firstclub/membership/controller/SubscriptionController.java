package com.firstclub.membership.controller;

import com.firstclub.membership.service.subscription.SubscriptionService;
import com.firstclub.membership.dto.ChangePlanRequest;
import com.firstclub.membership.dto.SubscribeRequest;
import com.firstclub.membership.dto.SubscriptionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/subscriptions")
@RequiredArgsConstructor
@Tag(name = "Subscriptions", description = "Subscribe, change plan, cancel")
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    @PostMapping
    @Operation(summary = "Subscribe to a plan",
            description = "Body: {userId, planId}. Optional Idempotency-Key header makes a "
                    + "double-click a no-op. At most one ACTIVE subscription per user.")
    public ResponseEntity<SubscriptionResponse> subscribe(
            @Valid @RequestBody SubscribeRequest request,
            @Parameter(description = "Optional idempotency key; repeat calls are a no-op")
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        var sub = subscriptionService.subscribe(request.userId(), request.planId(), idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SubscriptionResponse.from(sub, subscriptionService.currentTierId(sub.getUserId())));
    }

    @PostMapping("/{id}/change-plan")
    @Operation(summary = "Upgrade/downgrade plan (ACTIVE only)",
            description = "Body: {newPlanId}. Recomputes expiry. Optimistic-locked with retry.")
    public SubscriptionResponse changePlan(@PathVariable Long id,
                                           @Valid @RequestBody ChangePlanRequest request) {
        var sub = subscriptionService.changePlan(id, request.newPlanId());
        return SubscriptionResponse.from(sub, subscriptionService.currentTierId(sub.getUserId()));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel an active subscription")
    public SubscriptionResponse cancel(@PathVariable Long id) {
        var sub = subscriptionService.cancel(id);
        return SubscriptionResponse.from(sub, subscriptionService.currentTierId(sub.getUserId()));
    }
}
