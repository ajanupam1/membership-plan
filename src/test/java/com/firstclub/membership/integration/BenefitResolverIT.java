package com.firstclub.membership.integration;

import com.firstclub.membership.service.benefit.BenefitResolver;
import com.firstclub.membership.model.Benefit;
import com.firstclub.membership.model.MembershipTier;
import com.firstclub.membership.model.TierBenefit;
import com.firstclub.membership.enums.BenefitType;
import com.firstclub.membership.repository.BenefitRepository;
import com.firstclub.membership.repository.MembershipTierRepository;
import com.firstclub.membership.repository.TierBenefitRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Benefit resolution against seeded data, plus the "adding a perk = one row" guarantee.
 */
@SpringBootTest
@ActiveProfiles("test")
class BenefitResolverIT {

    @Autowired BenefitResolver benefitResolver;
    @Autowired MembershipTierRepository tierRepo;
    @Autowired TierBenefitRepository tierBenefitRepo;
    @Autowired BenefitRepository benefitRepo;

    private Long tierId(String name) {
        return tierRepo.findByName(name).map(MembershipTier::getId).orElseThrow();
    }

    @Test
    void platinumResolvesAllExpectedBenefits() {
        List<BenefitType> types = benefitResolver.resolveForTier(tierId("PLATINUM")).stream()
                .map(Benefit::getType).toList();
        assertThat(types).contains(
                BenefitType.FREE_DELIVERY,
                BenefitType.PERCENT_DISCOUNT,
                BenefitType.EARLY_ACCESS,
                BenefitType.PRIORITY_SUPPORT);
    }

    @Test
    void addingABenefitToATierIsOneRow() {
        Long silverId = tierId("SILVER");
        int before = benefitResolver.resolveForTier(silverId).size();

        // The whole "add a perk" operation: insert one Benefit (config is data) + one mapping row.
        Benefit prioritySupport = benefitRepo.save(Benefit.builder()
                .type(BenefitType.PRIORITY_SUPPORT)
                .config(new java.util.HashMap<>(Map.of("channel", "chat")))
                .build());
        tierBenefitRepo.save(TierBenefit.builder()
                .tierId(silverId).benefitId(prioritySupport.getId()).build());

        List<BenefitType> after = benefitResolver.resolveForTier(silverId).stream()
                .map(Benefit::getType).toList();
        assertThat(after).hasSize(before + 1);
        assertThat(after).contains(BenefitType.PRIORITY_SUPPORT);
    }
}
