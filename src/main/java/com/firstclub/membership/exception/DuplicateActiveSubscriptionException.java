package com.firstclub.membership.exception;

/**
 * Thrown when a subscribe attempt would create a second ACTIVE subscription for a user.
 * Surfaced either by the application-level pre-check or by the partial unique index
 * ({@code ux_active_sub}) under true concurrency. Maps to HTTP 409 Conflict.
 */
public class DuplicateActiveSubscriptionException extends RuntimeException {
    public DuplicateActiveSubscriptionException(Long userId) {
        super("User already has an active subscription: " + userId);
    }
}
