package com.firstclub.membership.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * The full membership picture for a user: current plan + dates + status (from the active
 * subscription, if any), earned tier, and effective benefits.
 */
public record MembershipView(
        Long userId,
        String tierName,
        boolean hasActiveSubscription,
        String planName,
        LocalDate startDate,
        LocalDate expiryDate,
        String subscriptionStatus,
        List<BenefitView> effectiveBenefits
) {
}
