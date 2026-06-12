package com.firstclub.membership.exception;

/** Thrown when a referenced subscription does not exist. Maps to HTTP 404. */
public class SubscriptionNotFoundException extends RuntimeException {
    public SubscriptionNotFoundException(Long id) {
        super("Subscription not found: " + id);
    }
}
