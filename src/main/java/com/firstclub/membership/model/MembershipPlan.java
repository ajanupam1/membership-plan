package com.firstclub.membership.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/**
 * A billing artifact: how a user pays. Deliberately separate from {@code MembershipTier}
 * (what a user gets) and {@code Subscription} (the user↔plan relationship).
 */
@Entity
@Table(name = "membership_plan")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MembershipPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** MONTHLY / QUARTERLY / YEARLY. */
    @Column(nullable = false, unique = true)
    private String name;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "duration_days", nullable = false)
    private int durationDays;

    @Column(nullable = false)
    private boolean active;
}
