package com.firstclub.membership.enums;

/** The kinds of event recorded in the append-only {@code AuditLog}. */
public enum AuditEventType {
    SUBSCRIBE,
    CHANGE_PLAN,
    CANCEL,
    TIER_CHANGE
}
