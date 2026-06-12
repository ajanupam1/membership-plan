package com.firstclub.membership.exception;

import com.firstclub.membership.enums.SubscriptionStatus;

/**
 * Thrown when a subscription is asked to make a transition its state machine forbids
 * (e.g. cancelling an already-CANCELLED subscription, or changing a plan on a non-ACTIVE
 * one). Maps to HTTP 409 Conflict.
 */
public class IllegalStateTransitionException extends RuntimeException {
    public IllegalStateTransitionException(SubscriptionStatus from, SubscriptionStatus to) {
        super("Illegal subscription transition: " + from + " -> " + to);
    }

    public IllegalStateTransitionException(String message) {
        super(message);
    }
}
