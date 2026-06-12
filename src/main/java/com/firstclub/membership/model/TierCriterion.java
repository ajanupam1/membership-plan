package com.firstclub.membership.model;

import com.firstclub.membership.enums.CriterionType;
import com.firstclub.membership.enums.Operator;
import com.firstclub.membership.enums.Period;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.Map;

/**
 * A configurable rule for earning a tier.
 *
 * <p>This is extension point #2: adding a new <em>criterion type</em> is one new evaluator
 * @Component; adding a new <em>rule</em> of an existing type is just inserting one of these
 * rows. The matching {@code TierCriterionEvaluator} interprets {@code threshold},
 * {@code operator}, {@code period}, and {@code additionalParams}.
 */
@Entity
@Table(name = "tier_criterion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TierCriterion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tier_id", nullable = false)
    private Long tierId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CriterionType type;

    /** Numeric threshold (e.g. order count or spend). Nullable for non-threshold types. */
    @Column(precision = 14, scale = 2)
    private BigDecimal threshold;

    @Enumerated(EnumType.STRING)
    private Operator operator;

    @Enumerated(EnumType.STRING)
    private Period period;

    /** Extra params for criterion types that need them (e.g. a cohort value). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "additional_params", columnDefinition = "json")
    private Map<String, Object> additionalParams;
}
