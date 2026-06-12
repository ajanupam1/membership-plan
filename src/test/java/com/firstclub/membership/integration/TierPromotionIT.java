package com.firstclub.membership.integration;

import com.firstclub.membership.model.MembershipTier;
import com.firstclub.membership.model.User;
import com.firstclub.membership.enums.CohortType;
import com.firstclub.membership.enums.CriterionType;
import com.firstclub.membership.messaging.OrderEvent;
import com.firstclub.membership.messaging.OrderProcessingService;
import com.firstclub.membership.repository.MembershipTierRepository;
import com.firstclub.membership.repository.UserRepository;
import com.firstclub.membership.service.tier.TierEvaluatorFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end tier evaluation: placing orders moves a user SILVER -> GOLD -> PLATINUM
 * (via the in-process OrderProcessedEvent → TierEvaluationService). Also asserts the
 * Strategy+Factory wires an evaluator for every CriterionType (no gaps, no switch).
 */
@SpringBootTest
@ActiveProfiles("test")
class TierPromotionIT {

    @Autowired OrderProcessingService processingService;
    @Autowired UserRepository userRepo;
    @Autowired MembershipTierRepository tierRepo;
    @Autowired TierEvaluatorFactory evaluatorFactory;

    private Long tierId(String name) {
        return tierRepo.findByName(name).map(MembershipTier::getId).orElseThrow();
    }

    private void placeOrders(Long userId, int count, String amount) {
        for (int i = 0; i < count; i++) {
            processingService.process(new OrderEvent(UUID.randomUUID().toString(), userId, new BigDecimal(amount)));
        }
    }

    private Long currentTier(Long userId) {
        return userRepo.findById(userId).orElseThrow().getCurrentTierId();
    }

    @Test
    void ordersPromoteUserSilverToGoldToPlatinum() {
        // cohort MEDIUM so the GOOD-cohort criterion does not short-circuit to Gold.
        Long userId = userRepo.save(User.builder().phone("7770000000").cohort(CohortType.MEDIUM).build()).getId();

        // 9 orders — below the Gold ORDER_COUNT>=10 threshold → still Silver.
        placeOrders(userId, 9, "100");
        assertThat(currentTier(userId)).isEqualTo(tierId("SILVER"));

        // 10th order crosses the Gold threshold (ALL_TIME count = 10).
        placeOrders(userId, 1, "100");
        assertThat(currentTier(userId)).isEqualTo(tierId("GOLD"));

        // Reach 30 total → Platinum (ORDER_COUNT>=30 ALL_TIME). Amounts kept small so the
        // MONTHLY value criteria do not fire early.
        placeOrders(userId, 20, "100");
        assertThat(currentTier(userId)).isEqualTo(tierId("PLATINUM"));
    }

    @Test
    void factoryWiresAnEvaluatorForEveryCriterionType() {
        for (CriterionType type : CriterionType.values()) {
            assertThat(evaluatorFactory.forType(type)).isNotNull();
        }
    }
}
