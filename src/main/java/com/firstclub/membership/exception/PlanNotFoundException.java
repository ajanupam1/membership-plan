package com.firstclub.membership.exception;

/** Thrown when a referenced plan does not exist. Maps to HTTP 404. */
public class PlanNotFoundException extends RuntimeException {
    public PlanNotFoundException(Long id) {
        super("Plan not found: " + id);
    }
}
