package com.firstclub.membership.model;

import com.firstclub.membership.enums.BenefitType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.HashMap;
import java.util.Map;

/**
 * A configurable perk. The perk's parameters live in the JSON {@code config} column —
 * e.g. {@code {"percent": 10, "categories": ["electronics"]}} — NOT in hardcoded columns.
 *
 * <p>This is extension point #1: adding a perk is a config/data change, not a code change.
 */
@Entity
@Table(name = "benefit")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Benefit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BenefitType type;

    /** Free-form perk parameters, stored as JSON (JSONB on Postgres). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    @Builder.Default
    private Map<String, Object> config = new HashMap<>();
}
