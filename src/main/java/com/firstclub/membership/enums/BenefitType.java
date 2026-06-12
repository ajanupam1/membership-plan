package com.firstclub.membership.enums;

/**
 * The kinds of perk a {@code Benefit} can represent. The perk's parameters live in the
 * benefit's JSON {@code config} column, NOT in hardcoded entity columns — adding a new
 * perk type is a data change plus (at most) a new enum constant, never a schema redesign.
 */
public enum BenefitType {
    FREE_DELIVERY,
    PERCENT_DISCOUNT,
    EARLY_ACCESS,
    PRIORITY_SUPPORT
}
