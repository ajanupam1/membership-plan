package com.firstclub.membership.model;

import com.firstclub.membership.enums.CohortType;
import jakarta.persistence.*;
import lombok.*;

/**
 * Minimal user record.
 *
 * <p>The user's earned tier lives here ({@code currentTierId}), NOT on the subscription.
 * Tier changes independently of the billing relationship — it is driven by order activity
 * — so coupling it to the subscription row would force spurious subscription writes and
 * version bumps on every tier recompute.
 */
@Entity
@Table(name = "app_user")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CohortType cohort;

    /** FK to {@code MembershipTier}. Nullable — a brand-new user has no tier yet. */
    @Column(name = "current_tier_id")
    private Long currentTierId;
}
