package com.firstclub.membership.exception;

/** Thrown when a referenced user does not exist. Maps to HTTP 404. */
public class UserNotFoundException extends RuntimeException {
    public UserNotFoundException(Long userId) {
        super("User not found: " + userId);
    }
}
