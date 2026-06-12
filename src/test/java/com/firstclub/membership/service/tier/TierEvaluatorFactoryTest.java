package com.firstclub.membership.service.tier;

import com.firstclub.membership.model.TierCriterion;
import com.firstclub.membership.model.User;
import com.firstclub.membership.enums.CriterionType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TierEvaluatorFactoryTest {

    /** A stub evaluator standing in for "a newly added @Component". */
    private static TierCriterionEvaluator stub(CriterionType type) {
        return new TierCriterionEvaluator() {
            @Override
            public CriterionType getType() {
                return type;
            }

            @Override
            public boolean isSatisfied(User user, TierCriterion criterion) {
                return false;
            }
        };
    }

    @Test
    void resolvesEvaluatorByType() {
        TierCriterionEvaluator count = stub(CriterionType.ORDER_COUNT);
        TierCriterionEvaluator value = stub(CriterionType.ORDER_VALUE);
        TierEvaluatorFactory factory = new TierEvaluatorFactory(List.of(count, value));
        factory.index();

        assertThat(factory.forType(CriterionType.ORDER_COUNT)).isSameAs(count);
        assertThat(factory.forType(CriterionType.ORDER_VALUE)).isSameAs(value);
    }

    @Test
    void autoDiscoversAnyEvaluatorInTheList_noSwitchNoRegistration() {
        // Proof of the extensibility guarantee: the factory wires whatever evaluators are
        // injected, resolving purely by getType(). Adding a new @Component requires zero
        // changes here — no switch, no registration call.
        TierCriterionEvaluator newlyAdded = stub(CriterionType.USER_COHORT);
        TierEvaluatorFactory factory = new TierEvaluatorFactory(List.of(newlyAdded));
        factory.index();

        assertThat(factory.forType(CriterionType.USER_COHORT)).isSameAs(newlyAdded);
    }

    @Test
    void failsFastOnDuplicateRegistration() {
        TierEvaluatorFactory factory = new TierEvaluatorFactory(
                List.of(stub(CriterionType.ORDER_COUNT), stub(CriterionType.ORDER_COUNT)));
        assertThatThrownBy(factory::index)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Two evaluators");
    }

    @Test
    void throwsWhenNoEvaluatorRegisteredForType() {
        TierEvaluatorFactory factory = new TierEvaluatorFactory(List.of(stub(CriterionType.ORDER_COUNT)));
        factory.index();
        assertThatThrownBy(() -> factory.forType(CriterionType.USER_COHORT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No evaluator registered");
    }
}
