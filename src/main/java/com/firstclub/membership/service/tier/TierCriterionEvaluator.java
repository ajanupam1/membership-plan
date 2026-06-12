package com.firstclub.membership.service.tier;

import com.firstclub.membership.model.TierCriterion;
import com.firstclub.membership.model.User;
import com.firstclub.membership.enums.CriterionType;

/**
 * Strategy for evaluating one kind of tier criterion.
 *
 * <p><b>Extensibility guarantee:</b> adding a new criterion type means writing ONE new
 * {@code @Component} that implements this interface. {@link TierEvaluatorFactory}
 * auto-discovers it by injecting {@code List<TierCriterionEvaluator>}. There is NO switch
 * statement, no registration call, and no factory edit anywhere in the codebase.
 */
public interface TierCriterionEvaluator {

    /** The criterion type this evaluator handles. */
    CriterionType getType();

    /**
     * Whether {@code user} satisfies {@code criterion}.
     *
     * <p>Implementations MUST scope every order-activity lookup by {@code user.getId()}.
     * Querying by period alone is a known bug that leaks another user's data.
     */
    boolean isSatisfied(User user, TierCriterion criterion);
}
