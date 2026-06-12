package com.firstclub.membership.enums;

import java.math.BigDecimal;

/** Comparison operator used by threshold-based criteria. */
public enum Operator {
    GTE {
        @Override
        public boolean test(BigDecimal actual, BigDecimal threshold) {
            return actual.compareTo(threshold) >= 0;
        }
    },
    EQ {
        @Override
        public boolean test(BigDecimal actual, BigDecimal threshold) {
            return actual.compareTo(threshold) == 0;
        }
    };

    /** Evaluate {@code actual <op> threshold}. */
    public abstract boolean test(BigDecimal actual, BigDecimal threshold);
}
