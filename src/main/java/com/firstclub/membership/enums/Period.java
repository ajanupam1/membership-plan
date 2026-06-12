package com.firstclub.membership.enums;

/** The time window a criterion measures over. */
public enum Period {
    /** Across the user's entire history (sum of all monthly aggregates). */
    ALL_TIME,
    /** Within the current calendar month (YYYY-MM aggregate row). */
    MONTHLY
}
