package com.firstclub.membership.model;

import com.firstclub.membership.enums.SubscriptionStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

/**
 * Aggregate root for the user↔plan relationship. Carries an explicit lifecycle
 * ({@code status}) and an optimistic-lock {@code version}.
 *
 * <p>Note: there is deliberately NO tier field here. Tier lives on {@link User} because it
 * changes independently of billing.
 *
 * <p>Concurrency: the partial unique index {@code ux_active_sub} on {@code (user_id)
 * WHERE status = 'ACTIVE'} is the hard guarantee that a user can hold at most one ACTIVE
 * subscription. {@code @Version} guards in-place mutations (change-plan/cancel), NOT
 * double-subscribe — concurrent subscribes insert different rows, so there is no shared
 * row to version-conflict on.
 */
@Entity
@Table(name = "subscription")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Subscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "plan_id", nullable = false)
    private Long planId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SubscriptionStatus status;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    /** Optimistic lock. See class javadoc for why this does not prevent double-subscribe. */
    @Version
    private Long version;
}
