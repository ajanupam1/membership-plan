package com.firstclub.membership.integration;

import com.firstclub.membership.model.MembershipTier;
import com.firstclub.membership.model.User;
import com.firstclub.membership.enums.CohortType;
import com.firstclub.membership.repository.MembershipPlanRepository;
import com.firstclub.membership.repository.MembershipTierRepository;
import com.firstclub.membership.repository.UserRepository;
import com.firstclub.membership.service.subscription.SubscriptionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Option B: subscribing grants a tier immediately (tier is still written only by
 * TierEvaluationService — subscribe just triggers it).
 *
 * <ul>
 *   <li>A MEDIUM-cohort user with no orders lands on the SILVER floor.</li>
 *   <li>A GOOD-cohort user qualifies for GOLD by cohort alone, so they get GOLD at subscribe.</li>
 * </ul>
 */
@SpringBootTest
@ActiveProfiles("test")
class SubscribeGrantsTierIT {

    @Autowired SubscriptionService subscriptionService;
    @Autowired UserRepository userRepo;
    @Autowired MembershipPlanRepository planRepo;
    @Autowired MembershipTierRepository tierRepo;

    private Long anyPlanId() {
        return planRepo.findByActiveTrue().get(0).getId();
    }

    private Long tierId(String name) {
        return tierRepo.findByName(name).map(MembershipTier::getId).orElseThrow();
    }

    private Long currentTier(Long userId) {
        return userRepo.findById(userId).orElseThrow().getCurrentTierId();
    }

    @Test
    void subscribingGrantsSilverToANewMediumCohortUser() {
        Long userId = userRepo.save(
                User.builder().phone("5550000001").cohort(CohortType.MEDIUM).build()).getId();
        assertThat(currentTier(userId)).isNull(); // no tier before subscribing

        subscriptionService.subscribe(userId, anyPlanId(), null);

        assertThat(currentTier(userId)).isEqualTo(tierId("SILVER"));
    }

    @Test
    void subscribingGrantsGoldToAGoodCohortUser() {
        Long userId = userRepo.save(
                User.builder().phone("5550000002").cohort(CohortType.GOOD).build()).getId();

        subscriptionService.subscribe(userId, anyPlanId(), null);

        // GOOD cohort satisfies the Gold criterion on its own — no orders needed.
        assertThat(currentTier(userId)).isEqualTo(tierId("GOLD"));
    }
}
