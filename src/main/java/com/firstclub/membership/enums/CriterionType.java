package com.firstclub.membership.enums;

/**
 * The kinds of rule by which a tier can be earned.
 *
 * <p>Each value has exactly one {@code TierCriterionEvaluator} @Component. Adding a new
 * criterion type means: add a constant here + add one evaluator class. The
 * {@code TierEvaluatorFactory} auto-discovers it — there is NO switch statement or
 * registration step anywhere in the codebase.
 */
public enum CriterionType {
    ORDER_COUNT,
    ORDER_VALUE,
    USER_COHORT
}
