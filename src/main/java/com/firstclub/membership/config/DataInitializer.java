package com.firstclub.membership.config;

import com.firstclub.membership.model.*;
import com.firstclub.membership.enums.*;
import com.firstclub.membership.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Seeds plans, tiers, benefits, tier→benefit mappings, and tier criteria on startup —
 * but ONLY when the corresponding tables are empty. Restarting the app therefore never
 * duplicates seed data (idempotent by construction).
 *
 * <p>Tier model is <strong>any-of</strong>: a tier is earned if ANY of its criteria is
 * satisfied; the user gets the highest-rank tier they qualify for.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements ApplicationRunner {

    private final MembershipPlanRepository planRepo;
    private final MembershipTierRepository tierRepo;
    private final BenefitRepository benefitRepo;
    private final TierBenefitRepository tierBenefitRepo;
    private final TierCriterionRepository criterionRepo;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seedPlans();
        seedTiersBenefitsAndCriteria();
    }

    private void seedPlans() {
        if (planRepo.count() > 0) {
            log.info("Plans already present — skipping plan seed.");
            return;
        }
        planRepo.saveAll(List.of(
                plan("MONTHLY", "199", 30),
                plan("QUARTERLY", "499", 90),
                plan("YEARLY", "1499", 365)
        ));
        log.info("Seeded {} plans.", planRepo.count());
    }

    private void seedTiersBenefitsAndCriteria() {
        if (tierRepo.count() > 0) {
            log.info("Tiers already present — skipping tier/benefit/criteria seed.");
            return;
        }

        // --- Tiers (rank: higher = better) ---
        MembershipTier silver = tierRepo.save(tier("SILVER", 1));
        MembershipTier gold = tierRepo.save(tier("GOLD", 2));
        MembershipTier platinum = tierRepo.save(tier("PLATINUM", 3));

        // --- Benefits (config is data, not columns) ---
        Benefit freeDelivery = benefitRepo.save(benefit(BenefitType.FREE_DELIVERY,
                Map.of("eligibleOrders", true)));
        Benefit discount10 = benefitRepo.save(benefit(BenefitType.PERCENT_DISCOUNT,
                Map.of("percent", 10)));
        Benefit discount15 = benefitRepo.save(benefit(BenefitType.PERCENT_DISCOUNT,
                Map.of("percent", 15)));
        Benefit earlyAccess = benefitRepo.save(benefit(BenefitType.EARLY_ACCESS,
                Map.of("hours", 24)));
        Benefit prioritySupport = benefitRepo.save(benefit(BenefitType.PRIORITY_SUPPORT,
                Map.of("channel", "phone")));

        // --- Tier → benefit mappings (adding a perk = one row) ---
        // Silver: free delivery
        mapBenefit(silver, freeDelivery);
        // Gold: free delivery + 10% discount + early access
        mapBenefit(gold, freeDelivery);
        mapBenefit(gold, discount10);
        mapBenefit(gold, earlyAccess);
        // Platinum: all of Gold + 15% discount + priority support
        mapBenefit(platinum, freeDelivery);
        mapBenefit(platinum, discount15);
        mapBenefit(platinum, earlyAccess);
        mapBenefit(platinum, prioritySupport);

        // --- Tier criteria (any-of within a tier) ---
        // Gold: ORDER_COUNT >= 10 (ALL_TIME) OR ORDER_VALUE >= 10000 (MONTHLY) OR cohort GOOD
        criterionRepo.save(threshold(gold, CriterionType.ORDER_COUNT, "10", Period.ALL_TIME));
        criterionRepo.save(threshold(gold, CriterionType.ORDER_VALUE, "10000", Period.MONTHLY));
        criterionRepo.save(cohort(gold, CohortType.GOOD));
        // Platinum: ORDER_COUNT >= 30 (ALL_TIME) OR ORDER_VALUE >= 50000 (MONTHLY)
        criterionRepo.save(threshold(platinum, CriterionType.ORDER_COUNT, "30", Period.ALL_TIME));
        criterionRepo.save(threshold(platinum, CriterionType.ORDER_VALUE, "50000", Period.MONTHLY));

        log.info("Seeded tiers, benefits, mappings, and criteria.");
    }

    // ---- builders ----

    private MembershipPlan plan(String name, String price, int durationDays) {
        return MembershipPlan.builder()
                .name(name).price(new BigDecimal(price)).durationDays(durationDays).active(true)
                .build();
    }

    private MembershipTier tier(String name, int rank) {
        return MembershipTier.builder().name(name).rank(rank).active(true).build();
    }

    private Benefit benefit(BenefitType type, Map<String, Object> config) {
        return Benefit.builder().type(type).config(new java.util.HashMap<>(config)).build();
    }

    private void mapBenefit(MembershipTier tier, Benefit benefit) {
        tierBenefitRepo.save(TierBenefit.builder()
                .tierId(tier.getId()).benefitId(benefit.getId()).build());
    }

    private TierCriterion threshold(MembershipTier tier, CriterionType type, String threshold, Period period) {
        return TierCriterion.builder()
                .tierId(tier.getId())
                .type(type)
                .threshold(new BigDecimal(threshold))
                .operator(Operator.GTE)
                .period(period)
                .build();
    }

    private TierCriterion cohort(MembershipTier tier, CohortType cohort) {
        return TierCriterion.builder()
                .tierId(tier.getId())
                .type(CriterionType.USER_COHORT)
                .additionalParams(Map.of("cohort", cohort.name()))
                .build();
    }
}
