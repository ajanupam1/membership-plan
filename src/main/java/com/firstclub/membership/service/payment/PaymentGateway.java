package com.firstclub.membership.service.payment;

import java.math.BigDecimal;

/**
 * Port for charging a user. Subscribe / change-plan call this; they never touch a real
 * provider. Swapping in a real gateway (Stripe, Razorpay, …) is a new adapter, not a
 * change to the subscription logic.
 */
public interface PaymentGateway {

    PaymentResult charge(Long userId, BigDecimal amount, String idempotencyKey);

    /** Outcome of a charge attempt. */
    record PaymentResult(boolean success, String reference) {
        public static PaymentResult ok(String reference) {
            return new PaymentResult(true, reference);
        }
    }
}
