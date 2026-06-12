package com.firstclub.membership.dto;

import com.firstclub.membership.model.Subscription;
import com.firstclub.membership.enums.SubscriptionStatus;

import java.time.LocalDate;

public record SubscriptionResponse(
        Long id,
        Long userId,
        Long planId,
        SubscriptionStatus status,
        LocalDate startDate,
        LocalDate expiryDate,
        // The user's current tier id (a User attribute, surfaced here for convenience and
        // kept id-style to match userId/planId). Null if the user has no tier yet.
        // Unchanged by change-plan/cancel.
        Long tierId
) {
    public static SubscriptionResponse from(Subscription s, Long tierId) {
        return new SubscriptionResponse(
                s.getId(), s.getUserId(), s.getPlanId(), s.getStatus(),
                s.getStartDate(), s.getExpiryDate(), tierId);
    }
}
