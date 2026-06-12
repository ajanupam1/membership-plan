package com.firstclub.membership.service.tier;

import com.firstclub.membership.service.audit.AuditService;
import com.firstclub.membership.model.MembershipTier;
import com.firstclub.membership.model.TierCriterion;
import com.firstclub.membership.model.User;
import com.firstclub.membership.enums.AuditEventType;
import com.firstclub.membership.messaging.OrderProcessedEvent;
import com.firstclub.membership.repository.MembershipTierRepository;
import com.firstclub.membership.repository.TierCriterionRepository;
import com.firstclub.membership.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Recomputes a user's tier from their order activity.
 *
 * <p>Algorithm (any-of within a tier; highest-rank wins):
 * <pre>
 *   best = lowest-rank tier (default floor, e.g. SILVER)
 *   for each tier ordered by rank ASCENDING:
 *       if ANY of the tier's criteria is satisfied (resolved via its evaluator):
 *           best = tier          // ascending walk → ends on the highest earned tier
 *   user.currentTier = best      // write + audit ONLY if it changed
 * </pre>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TierEvaluationService {

    private final MembershipTierRepository tierRepo;
    private final TierCriterionRepository criterionRepo;
    private final UserRepository userRepo;
    private final TierEvaluatorFactory evaluatorFactory;
    private final AuditService auditService;

    /** In-process trigger fired after an order aggregate is updated. */
    @EventListener
    public void onOrderProcessed(OrderProcessedEvent event) {
        evaluate(event.userId());
    }

    @Transactional
    public void evaluate(Long userId) {
        User user = userRepo.findById(userId).orElse(null);
        if (user == null) {
            return;
        }

        List<MembershipTier> tiers = tierRepo.findByActiveTrueOrderByRankAsc();
        if (tiers.isEmpty()) {
            return;
        }

        // Default floor = lowest-rank tier.
        MembershipTier best = tiers.get(0);
        for (MembershipTier tier : tiers) {
            List<TierCriterion> criteria = criterionRepo.findByTierId(tier.getId());
            boolean earned = criteria.stream().anyMatch(c ->
                    evaluatorFactory.forType(c.getType()).isSatisfied(user, c));
            if (earned) {
                best = tier; // ascending walk → highest earned tier wins
            }
        }

        Long previousTierId = user.getCurrentTierId();
        if (!best.getId().equals(previousTierId)) {
            String fromName = previousTierId == null ? null
                    : tierRepo.findById(previousTierId).map(MembershipTier::getName).orElse(null);
            user.setCurrentTierId(best.getId());
            userRepo.save(user);
            auditService.record(userId, AuditEventType.TIER_CHANGE, fromName, best.getName());
            log.info("User {} tier changed: {} -> {}", userId, fromName, best.getName());
        }
    }
}
