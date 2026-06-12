package com.firstclub.membership.service.tier;

import com.firstclub.membership.enums.CriterionType;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves a {@link TierCriterionEvaluator} for a given {@link CriterionType}.
 *
 * <p>Spring injects ALL evaluator beans as a {@code List}; this factory indexes them by
 * {@code getType()} in {@code @PostConstruct}. That is what makes "adding a criterion type
 * = adding one @Component" literally true:
 * <ul>
 *   <li>No switch statement — anywhere.</li>
 *   <li>No registration call — the new bean is discovered automatically.</li>
 *   <li>No edit to this factory.</li>
 * </ul>
 * A duplicate registration for the same type fails fast at startup rather than silently
 * shadowing one evaluator.
 */
@Component
public class TierEvaluatorFactory {

    private final List<TierCriterionEvaluator> evaluators;
    private final Map<CriterionType, TierCriterionEvaluator> byType =
            new EnumMap<>(CriterionType.class);

    public TierEvaluatorFactory(List<TierCriterionEvaluator> evaluators) {
        this.evaluators = evaluators;
    }

    @PostConstruct
    void index() {
        for (TierCriterionEvaluator evaluator : evaluators) {
            TierCriterionEvaluator previous = byType.put(evaluator.getType(), evaluator);
            if (previous != null) {
                throw new IllegalStateException(
                        "Two evaluators registered for criterion type " + evaluator.getType()
                                + ": " + previous.getClass() + " and " + evaluator.getClass());
            }
        }
    }

    /** @throws IllegalStateException if no evaluator is registered for the type. */
    public TierCriterionEvaluator forType(CriterionType type) {
        TierCriterionEvaluator evaluator = byType.get(type);
        if (evaluator == null) {
            throw new IllegalStateException("No evaluator registered for criterion type " + type);
        }
        return evaluator;
    }
}
