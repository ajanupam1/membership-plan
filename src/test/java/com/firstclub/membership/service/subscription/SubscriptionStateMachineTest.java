package com.firstclub.membership.service.subscription;

import com.firstclub.membership.exception.IllegalStateTransitionException;
import org.junit.jupiter.api.Test;

import static com.firstclub.membership.enums.SubscriptionStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SubscriptionStateMachineTest {

    private final SubscriptionStateMachine stateMachine = new SubscriptionStateMachine();

    @Test
    void allowsLegalTransitionsFromActive() {
        assertThat(stateMachine.canTransition(ACTIVE, CANCELLED)).isTrue();
        assertThat(stateMachine.canTransition(ACTIVE, EXPIRED)).isTrue();
        // change-plan is an ACTIVE -> ACTIVE transition
        assertThat(stateMachine.canTransition(ACTIVE, ACTIVE)).isTrue();
    }

    @Test
    void rejectsAllTransitionsFromTerminalStates() {
        assertThat(stateMachine.canTransition(CANCELLED, ACTIVE)).isFalse();
        assertThat(stateMachine.canTransition(CANCELLED, EXPIRED)).isFalse();
        assertThat(stateMachine.canTransition(CANCELLED, CANCELLED)).isFalse();
        assertThat(stateMachine.canTransition(EXPIRED, ACTIVE)).isFalse();
        assertThat(stateMachine.canTransition(EXPIRED, CANCELLED)).isFalse();
    }

    @Test
    void assertCanTransitionThrowsOnIllegalTransition() {
        assertThatThrownBy(() -> stateMachine.assertCanTransition(CANCELLED, CANCELLED))
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("CANCELLED -> CANCELLED");
    }

    @Test
    void assertCanTransitionPassesOnLegalTransition() {
        // should not throw
        stateMachine.assertCanTransition(ACTIVE, CANCELLED);
    }
}
