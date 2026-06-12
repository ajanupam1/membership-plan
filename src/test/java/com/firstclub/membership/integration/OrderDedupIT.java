package com.firstclub.membership.integration;

import com.firstclub.membership.model.OrderAggregate;
import com.firstclub.membership.model.User;
import com.firstclub.membership.enums.CohortType;
import com.firstclub.membership.messaging.OrderEvent;
import com.firstclub.membership.messaging.OrderProcessingService;
import com.firstclub.membership.repository.OrderAggregateRepository;
import com.firstclub.membership.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Concurrency mechanism #4 (dedup on orderId) and the aggregate UPSERT.
 */
@SpringBootTest
@ActiveProfiles("test")
class OrderDedupIT {

    @Autowired OrderProcessingService processingService;
    @Autowired UserRepository userRepo;
    @Autowired OrderAggregateRepository aggregateRepo;

    private Long newUser() {
        return userRepo.save(User.builder().phone("8880000000").cohort(CohortType.MEDIUM).build()).getId();
    }

    private OrderAggregate currentAggregate(Long userId) {
        return aggregateRepo.findByUserIdAndPeriod(userId, YearMonth.now().toString()).orElseThrow();
    }

    @Test
    void redeliveredOrderId_incrementsOnlyOnce() {
        Long userId = newUser();
        OrderEvent event = new OrderEvent("order-redelivered-1", userId, new BigDecimal("100"));

        boolean firstProcessed = processingService.process(event);
        boolean secondProcessed = processingService.process(event); // same orderId redelivered

        assertThat(firstProcessed).isTrue();
        assertThat(secondProcessed).isFalse();

        OrderAggregate agg = currentAggregate(userId);
        assertThat(agg.getOrderCount()).isEqualTo(1);
        assertThat(agg.getTotalSpend()).isEqualByComparingTo("100");
    }

    @Test
    void distinctOrders_upsertAndSum() {
        Long userId = newUser();
        processingService.process(new OrderEvent(UUID.randomUUID().toString(), userId, new BigDecimal("100")));
        processingService.process(new OrderEvent(UUID.randomUUID().toString(), userId, new BigDecimal("250")));

        OrderAggregate agg = currentAggregate(userId);
        assertThat(agg.getOrderCount()).isEqualTo(2);
        assertThat(agg.getTotalSpend()).isEqualByComparingTo("350");
    }
}
