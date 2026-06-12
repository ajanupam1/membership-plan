package com.firstclub.membership;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point for the tiered membership program backend.
 *
 * <p>Users subscribe to a {@code MembershipPlan} (how they pay) and hold a
 * {@code MembershipTier} (what they get). Tiers change automatically as order
 * activity flows in via Kafka events and is re-evaluated by a Strategy+Factory
 * engine.
 *
 * <p>PROD: authentication/authorization is intentionally absent — this service
 * would sit behind an API gateway that handles identity and rate limiting.
 */
@SpringBootApplication
public class MembershipApplication {

    public static void main(String[] args) {
        SpringApplication.run(MembershipApplication.class, args);
    }
}
