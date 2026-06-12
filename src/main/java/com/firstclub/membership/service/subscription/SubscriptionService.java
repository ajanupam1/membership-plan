package com.firstclub.membership.service.subscription;

import com.firstclub.membership.service.audit.AuditService;
import com.firstclub.membership.model.MembershipPlan;
import com.firstclub.membership.model.Subscription;
import com.firstclub.membership.enums.AuditEventType;
import com.firstclub.membership.enums.SubscriptionStatus;
import com.firstclub.membership.exception.*;
import com.firstclub.membership.service.payment.PaymentGateway;
import com.firstclub.membership.service.tier.TierEvaluationService;
import com.firstclub.membership.repository.MembershipPlanRepository;
import com.firstclub.membership.repository.SubscriptionRepository;
import com.firstclub.membership.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Subscription lifecycle: subscribe / change-plan / cancel.
 *
 * <p>Concurrency mechanisms exercised here:
 * <ul>
 *   <li><b>No double-subscribe</b> — a pessimistic lock on the user row serializes
 *       concurrent subscribes per user (portable, makes the app check race-free); the
 *       Postgres partial unique index {@code ux_active_sub} is the hard backstop. An
 *       {@code Idempotency-Key} makes a double-click a no-op. {@code @Version} does NOT
 *       solve this — concurrent subscribes insert different rows, not one updated row.</li>
 *   <li><b>Optimistic locking</b> — {@code @Version} on Subscription guards in-place
 *       mutations (change-plan/cancel); we retry once on conflict. Rationale: per-user
 *       contention is low and transactions are short, so optimistic beats pessimistic.</li>
 * </ul>
 */
@Service
@Slf4j
public class SubscriptionService {

    private final SubscriptionRepository subscriptionRepo;
    private final UserRepository userRepo;
    private final MembershipPlanRepository planRepo;
    private final SubscriptionStateMachine stateMachine;
    private final PaymentGateway paymentGateway;
    private final AuditService auditService;
    private final TierEvaluationService tierEvaluationService;
    private final TransactionTemplate txTemplate;

    /**
     * Idempotency-Key -> subscription id. In-memory for the demo.
     * PROD: a persistent store (Redis/DB) with a TTL so keys survive restarts and are
     * scoped/expired correctly.
     */
    private final Map<String, Long> idempotencyStore = new ConcurrentHashMap<>();

    public SubscriptionService(SubscriptionRepository subscriptionRepo,
                               UserRepository userRepo,
                               MembershipPlanRepository planRepo,
                               SubscriptionStateMachine stateMachine,
                               PaymentGateway paymentGateway,
                               AuditService auditService,
                               TierEvaluationService tierEvaluationService,
                               PlatformTransactionManager txManager) {
        this.subscriptionRepo = subscriptionRepo;
        this.userRepo = userRepo;
        this.planRepo = planRepo;
        this.stateMachine = stateMachine;
        this.paymentGateway = paymentGateway;
        this.auditService = auditService;
        this.tierEvaluationService = tierEvaluationService;
        this.txTemplate = new TransactionTemplate(txManager);
    }

    // ---------------------------------------------------------------- subscribe

    public Subscription subscribe(Long userId, Long planId, String idempotencyKey) {
        // Idempotency replay: a retry with a key we've already seen returns the same
        // subscription instead of creating a new one. This handles the common case — a
        // client retrying after a timeout (sequential). Note: two requests with the SAME
        // key arriving *simultaneously* may both miss here; in that case the one-active-
        // subscription invariant still holds (see the existsByUserIdAndStatus check and the
        // partial unique index below) and the loser simply gets a 409 rather than a replay.
        if (idempotencyKey != null) {
            Long existingId = idempotencyStore.get(idempotencyKey);
            if (existingId != null) {
                return subscriptionRepo.findById(existingId).orElseThrow();
            }
        }

        return txTemplate.execute(status -> {
            // Lock the user row → serializes concurrent subscribes for this user, which makes
            // the "already has an active subscription?" check below race-free. We don't need
            // the User object itself — just the lock and the existence check (404 if missing).
            userRepo.findByIdForUpdate(userId)
                    .orElseThrow(() -> new UserNotFoundException(userId));
            MembershipPlan plan = planRepo.findById(planId)
                    .orElseThrow(() -> new PlanNotFoundException(planId));

            if (subscriptionRepo.existsByUserIdAndStatus(userId, SubscriptionStatus.ACTIVE)) {
                throw new DuplicateActiveSubscriptionException(userId);
            }

            // Charge before activating. Mock always succeeds.
            paymentGateway.charge(userId, plan.getPrice(), idempotencyKey);

            LocalDate start = LocalDate.now();
            Subscription sub = Subscription.builder()
                    .userId(userId)
                    .planId(planId)
                    .status(SubscriptionStatus.ACTIVE)
                    .startDate(start)
                    .expiryDate(start.plusDays(plan.getDurationDays()))
                    .build();
            try {
                sub = subscriptionRepo.saveAndFlush(sub);
            } catch (DataIntegrityViolationException e) {
                // Postgres partial unique index fired — a concurrent subscribe slipped through.
                throw new DuplicateActiveSubscriptionException(userId);
            }

            auditService.record(userId, AuditEventType.SUBSCRIBE, null, "plan:" + plan.getName());

            // Grant the baseline tier on subscribe: a paying member should have a tier
            // immediately, not null until their first order. Tier writes still happen ONLY
            // inside TierEvaluationService (single writer) — subscribe just asks it to run.
            // With no orders yet this lands the user on the Silver floor (or higher if their
            // cohort already qualifies them). Runs in this same transaction, so the
            // subscription and the tier assignment commit together.
            tierEvaluationService.evaluate(userId);

            if (idempotencyKey != null) {
                idempotencyStore.put(idempotencyKey, sub.getId());
            }
            return sub;
        });
    }

    // -------------------------------------------------------------- change-plan

    /**
     * Upgrade/downgrade: a controlled ACTIVE -> ACTIVE transition. Retries once on an
     * optimistic-lock conflict.
     */
    public Subscription changePlan(Long subscriptionId, Long newPlanId) {
        try {
            return doChangePlan(subscriptionId, newPlanId);
        } catch (OptimisticLockingFailureException firstFailure) {
            log.warn("Optimistic lock conflict on change-plan for {} — retrying once.", subscriptionId);
            return doChangePlan(subscriptionId, newPlanId);
        }
    }

    private Subscription doChangePlan(Long subscriptionId, Long newPlanId) {
        return txTemplate.execute(status -> {
            Subscription sub = subscriptionRepo.findById(subscriptionId)
                    .orElseThrow(() -> new SubscriptionNotFoundException(subscriptionId));
            // change-plan is only valid on an ACTIVE subscription (ACTIVE -> ACTIVE).
            stateMachine.assertCanTransition(sub.getStatus(), SubscriptionStatus.ACTIVE);

            MembershipPlan newPlan = planRepo.findById(newPlanId)
                    .orElseThrow(() -> new PlanNotFoundException(newPlanId));

            Long oldPlanId = sub.getPlanId();
            sub.setPlanId(newPlanId);
            // Recompute expiry from today using the new plan's duration.
            sub.setExpiryDate(LocalDate.now().plusDays(newPlan.getDurationDays()));
            sub = subscriptionRepo.save(sub);

            auditService.record(sub.getUserId(), AuditEventType.CHANGE_PLAN,
                    "plan:" + oldPlanId, "plan:" + newPlanId);
            return sub;
        });
    }

    // ------------------------------------------------------------------- cancel

    public Subscription cancel(Long subscriptionId) {
        return txTemplate.execute(status -> {
            Subscription sub = subscriptionRepo.findById(subscriptionId)
                    .orElseThrow(() -> new SubscriptionNotFoundException(subscriptionId));
            stateMachine.assertCanTransition(sub.getStatus(), SubscriptionStatus.CANCELLED);

            sub.setStatus(SubscriptionStatus.CANCELLED);
            sub = subscriptionRepo.save(sub);

            auditService.record(sub.getUserId(), AuditEventType.CANCEL,
                    "ACTIVE", "CANCELLED");
            // PROD: refund-on-cancel would be issued here via PaymentGateway. Not built.
            return sub;
        });
    }

    public Subscription findActive(Long userId) {
        return subscriptionRepo.findByUserIdAndStatus(userId, SubscriptionStatus.ACTIVE)
                .orElse(null);
    }

    /**
     * The user's current tier id (null if they have no tier yet). Tier is a User attribute;
     * this read just lets us surface it on subscription responses, consistent with the
     * userId/planId style (ids, not names).
     */
    public Long currentTierId(Long userId) {
        return userRepo.findById(userId).map(u -> u.getCurrentTierId()).orElse(null);
    }
}
