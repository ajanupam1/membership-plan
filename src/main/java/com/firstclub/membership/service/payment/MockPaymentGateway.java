package com.firstclub.membership.service.payment;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Always-succeeds payment adapter for the demo.
 *
 * <p>PROD: a real adapter would call the provider, handle declines/3DS, persist a payment
 * record, and support refund-on-cancel. Refund-on-cancel is intentionally NOT built here.
 */
@Component
@Slf4j
public class MockPaymentGateway implements PaymentGateway {

    @Override
    public PaymentResult charge(Long userId, BigDecimal amount, String idempotencyKey) {
        log.info("MOCK charge: user={} amount={} idempotencyKey={}", userId, amount, idempotencyKey);
        return PaymentResult.ok("mock-" + UUID.randomUUID());
    }
}
