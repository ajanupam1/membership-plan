package com.firstclub.membership.service.subscription;

import com.firstclub.membership.enums.SubscriptionStatus;
import com.firstclub.membership.exception.IllegalStateTransitionException;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

import static com.firstclub.membership.enums.SubscriptionStatus.*;

/**
 * The single, explicit declaration of which subscription transitions are legal.
 *
 * <pre>
 *   ACTIVE    -> CANCELLED   ✓
 *   ACTIVE    -> EXPIRED     ✓
 *   CANCELLED -> anything    ✗ (terminal)
 *   EXPIRED   -> anything    ✗ (terminal)
 * </pre>
 *
 * Any transition not listed here is rejected with {@link IllegalStateTransitionException}.
 * Change-plan is modelled as an ACTIVE -> ACTIVE transition (allowed only from ACTIVE).
 */
@Component
public class SubscriptionStateMachine {

    private static final Map<SubscriptionStatus, Set<SubscriptionStatus>> ALLOWED =
            new EnumMap<>(SubscriptionStatus.class);

    static {
        // ACTIVE may stay ACTIVE (change-plan), or move to CANCELLED / EXPIRED.
        ALLOWED.put(ACTIVE, Set.of(ACTIVE, CANCELLED, EXPIRED));
        ALLOWED.put(CANCELLED, Set.of());
        ALLOWED.put(EXPIRED, Set.of());
    }

    public boolean canTransition(SubscriptionStatus from, SubscriptionStatus to) {
        return ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    /** Throws {@link IllegalStateTransitionException} if the transition is not allowed. */
    public void assertCanTransition(SubscriptionStatus from, SubscriptionStatus to) {
        if (!canTransition(from, to)) {
            throw new IllegalStateTransitionException(from, to);
        }
    }
}
