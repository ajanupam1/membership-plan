package com.firstclub.membership.enums;

/**
 * Subscription lifecycle states. Allowed transitions are declared in one place
 * ({@code SubscriptionStateMachine}); illegal transitions are rejected with a typed
 * exception rather than silently performed.
 */
public enum SubscriptionStatus {
    ACTIVE,
    CANCELLED,
    EXPIRED
}
