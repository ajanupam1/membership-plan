package com.firstclub.membership.messaging;

import com.firstclub.membership.model.OrderAggregate;
import com.firstclub.membership.model.ProcessedOrder;
import com.firstclub.membership.repository.OrderAggregateRepository;
import com.firstclub.membership.repository.ProcessedOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;

/**
 * Processes a single order: dedup, aggregate upsert, then fire tier re-evaluation.
 *
 * <p>Extracted from the Kafka listener so it can be unit/integration tested without a
 * broker (call {@link #process(OrderEvent)} directly).
 *
 * <p>Concurrency:
 * <ul>
 *   <li><b>Dedup (orderId)</b> — insert {@code ProcessedOrder} BEFORE doing the work; a
 *       duplicate-key violation means we've seen this order, so we skip the whole message.
 *       This makes at-least-once delivery safe because incrementing an aggregate is not
 *       naturally idempotent.</li>
 *   <li><b>Partition-by-userId</b> — the producer keys by userId, so a user's orders are
 *       processed serially; the UPDATE-then-INSERT aggregate write is therefore race-free.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OrderProcessingService {

    private final ProcessedOrderRepository processedOrderRepo;
    private final OrderAggregateRepository orderAggregateRepo;
    private final ApplicationEventPublisher eventPublisher;

    /** @return true if the order was processed, false if it was a duplicate and skipped. */
    @Transactional
    public boolean process(OrderEvent event) {
        // 1) Dedup gate. Because the producer keys by userId, all of a user's orders (and
        //    therefore any redelivery of the SAME orderId) land on one partition and are
        //    processed serially — so this check-then-insert is race-free. The orderId
        //    primary key is the hard backstop against the pathological cross-instance case.
        //
        //    Note: a "blind insert + catch duplicate-key" approach does NOT work cleanly
        //    here — an assigned-id entity is merged (not inserted) by Spring Data, and a
        //    failed flush would mark the transaction rollback-only, turning a benign skip
        //    into an UnexpectedRollbackException. The explicit existsById gate avoids both.
        if (processedOrderRepo.existsById(event.orderId())) {
            log.info("Duplicate order {} — skipping.", event.orderId());
            return false;
        }
        processedOrderRepo.save(ProcessedOrder.builder()
                .orderId(event.orderId())
                .processedAt(Instant.now())
                .build());

        // 2) Aggregate UPSERT for the current month, scoped by userId.
        String period = YearMonth.now().toString(); // "YYYY-MM"
        upsertAggregate(event.userId(), period, event.amount());

        // 3) Trigger tier re-evaluation in-process.
        // PROD: note: in a real system this would be its own Kafka topic written via a transactional outbox, so tier evaluation is
        // decoupled and independently scalable. For the demo, an in-process event keeps it simple and atomic.
        eventPublisher.publishEvent(new OrderProcessedEvent(event.userId()));
        return true;
    }

    private void upsertAggregate(Long userId, String period, BigDecimal amount) {
        int updated = orderAggregateRepo.incrementExisting(userId, period, amount);
        if (updated == 0) {
            // First order for this (userId, period): create the rollup row. No concurrent-
            // insert guard is needed — the producer keys by userId, so one user's orders land
            // on a single partition and are processed serially; there is never a competing
            // insert for the same (userId, period). If the partitioning ever changes, revisit
            // this (a native upsert / INSERT ... ON CONFLICT would be the fix).
            orderAggregateRepo.save(OrderAggregate.builder()
                    .userId(userId)
                    .period(period)
                    .orderCount(1)
                    .totalSpend(amount)
                    .build());
        }
    }
}
