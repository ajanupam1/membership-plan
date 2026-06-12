package com.firstclub.membership.integration;

import com.firstclub.membership.model.Subscription;
import com.firstclub.membership.model.User;
import com.firstclub.membership.enums.CohortType;
import com.firstclub.membership.enums.SubscriptionStatus;
import com.firstclub.membership.exception.DuplicateActiveSubscriptionException;
import com.firstclub.membership.repository.MembershipPlanRepository;
import com.firstclub.membership.repository.SubscriptionRepository;
import com.firstclub.membership.repository.UserRepository;
import com.firstclub.membership.service.subscription.SubscriptionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Concurrency mechanism #1 (no double-subscribe) and the Idempotency-Key behaviour.
 *
 * <p>On H2 the per-user pessimistic lock + application check is the enforcement path; on
 * Postgres the partial unique index is the hard backstop. Either way: exactly one ACTIVE
 * subscription survives concurrent subscribes.
 */
@SpringBootTest
@ActiveProfiles("test")
class SubscriptionConcurrencyIT {

    @Autowired SubscriptionService subscriptionService;
    @Autowired UserRepository userRepo;
    @Autowired MembershipPlanRepository planRepo;
    @Autowired SubscriptionRepository subscriptionRepo;

    private Long newUser() {
        return userRepo.save(User.builder().phone("9990000000").cohort(CohortType.MEDIUM).build()).getId();
    }

    private Long anyPlanId() {
        return planRepo.findByActiveTrue().get(0).getId();
    }

    private long activeCount(Long userId) {
        return subscriptionRepo.findByUserId(userId).stream()
                .filter(s -> s.getStatus() == SubscriptionStatus.ACTIVE)
                .count();
    }

    @Test
    void twoConcurrentSubscribes_resultInExactlyOneActive() throws Exception {
        Long userId = newUser();
        Long planId = anyPlanId();

        int threads = 2;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger duplicates = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    subscriptionService.subscribe(userId, planId, null);
                    successes.incrementAndGet();
                } catch (DuplicateActiveSubscriptionException expected) {
                    duplicates.incrementAndGet();
                } catch (Exception ignored) {
                    // any DB-level conflict also counts as "not a second success"
                } finally {
                    done.countDown();
                }
            });
        }

        start.countDown();
        assertThat(done.await(15, TimeUnit.SECONDS)).isTrue();
        pool.shutdownNow();

        assertThat(successes.get()).isEqualTo(1);
        assertThat(activeCount(userId)).isEqualTo(1);
    }

    @Test
    void sameIdempotencyKey_isANoOp() {
        Long userId = newUser();
        Long planId = anyPlanId();

        Subscription first = subscriptionService.subscribe(userId, planId, "dup-click-key");
        Subscription second = subscriptionService.subscribe(userId, planId, "dup-click-key");

        assertThat(second.getId()).isEqualTo(first.getId());
        assertThat(activeCount(userId)).isEqualTo(1);
    }
}
