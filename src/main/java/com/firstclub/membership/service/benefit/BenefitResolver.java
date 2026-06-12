package com.firstclub.membership.service.benefit;

import com.firstclub.membership.model.Benefit;
import com.firstclub.membership.model.User;
import com.firstclub.membership.enums.SubscriptionStatus;
import com.firstclub.membership.repository.BenefitRepository;
import com.firstclub.membership.repository.SubscriptionRepository;
import com.firstclub.membership.repository.TierBenefitRepository;
import com.firstclub.membership.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;

/**
 * Resolves the effective benefits for a tier or a user's current tier.
 *
 * <p>Kept as a single service with one point-in-time read per call so there is exactly one
 * place where "what perks does this tier/user have right now" is answered.
 *
 * <p>Entitlement rule: a user's <em>effective</em> benefits require an ACTIVE subscription.
 * Tier is persisted on the user (kept across cancel for history/loyalty), but perks are a
 * privilege of current paid membership — a cancelled or expired member resolves to no`
 * benefits until they hold an ACTIVE subscription again. Tier-level resolution
 * ({@link #resolveForTier}) is the catalog ("what does this tier offer") and is NOT gated.
 *
 * <p>PROD: this is the method that would be {@code @Cacheable} keyed by userId (or tierId),
 * invalidated on subscription/tier change.
 */
@Service
@RequiredArgsConstructor
public class BenefitResolver {

    private final TierBenefitRepository tierBenefitRepo;
    private final BenefitRepository benefitRepo;
    private final UserRepository userRepo;
    private final SubscriptionRepository subscriptionRepo;

    /** Effective benefits for a single tier. */
    @Transactional(readOnly = true)
    public List<Benefit> resolveForTier(Long tierId) {
        List<Long> benefitIds = tierBenefitRepo.findByTierId(tierId).stream()
                .map(tb -> tb.getBenefitId())
                .toList();
        if (benefitIds.isEmpty()) {
            return Collections.emptyList();
        }
        return benefitRepo.findByIdIn(benefitIds);
    }

    /**
     * Effective benefits for a user; empty if the user has no tier yet, or if the user has no
     * ACTIVE subscription. Benefits are an entitlement of current paid membership — a tier
     * earned then cancelled is kept on the user but grants no benefits while inactive.
     */
    @Transactional(readOnly = true)
    public List<Benefit> resolveForUser(Long userId) {
        User user = userRepo.findById(userId).orElse(null);
        if (user == null || user.getCurrentTierId() == null) {
            return Collections.emptyList();
        }
        if (!subscriptionRepo.existsByUserIdAndStatus(userId, SubscriptionStatus.ACTIVE)) {
            return Collections.emptyList();
        }
        return resolveForTier(user.getCurrentTierId());
    }
}
