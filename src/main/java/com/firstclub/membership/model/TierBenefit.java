package com.firstclub.membership.model;

import jakarta.persistence.*;
import lombok.*;

/**
 * Maps a tier to one of its benefits (many-to-many, modelled explicitly as a join row).
 *
 * <p>Adding a perk to a tier = inserting one {@code TierBenefit} row. No code change.
 */
@Entity
@Table(
        name = "tier_benefit",
        uniqueConstraints = @UniqueConstraint(columnNames = {"tier_id", "benefit_id"})
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TierBenefit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tier_id", nullable = false)
    private Long tierId;

    @Column(name = "benefit_id", nullable = false)
    private Long benefitId;
}
