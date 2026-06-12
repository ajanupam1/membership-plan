package com.firstclub.membership.model;

import jakarta.persistence.*;
import lombok.*;

/**
 * An earned status: what a user gets. Separate from {@code MembershipPlan} (how they pay).
 * {@code rank} orders tiers — higher rank is better and is used to pick the winning tier
 * when a user qualifies for several.
 */
@Entity
@Table(name = "membership_tier")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MembershipTier {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** SILVER / GOLD / PLATINUM. */
    @Column(nullable = false, unique = true)
    private String name;

    /** Higher = better. Used to pick the winning tier. */
    @Column(nullable = false)
    private int rank;

    @Column(nullable = false)
    private boolean active;
}
