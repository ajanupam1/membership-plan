package com.firstclub.membership.service.tier;

import com.firstclub.membership.model.OrderAggregate;
import com.firstclub.membership.model.TierCriterion;
import com.firstclub.membership.model.User;
import com.firstclub.membership.enums.*;
import com.firstclub.membership.repository.OrderAggregateRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EvaluatorUnitTest {

    @Mock
    OrderAggregateRepository aggregateRepo;

    @InjectMocks
    OrderCountEvaluator orderCountEvaluator;

    @InjectMocks
    OrderValueEvaluator orderValueEvaluator;

    UserCohortEvaluator cohortEvaluator = new UserCohortEvaluator();

    private User user(Long id, CohortType cohort) {
        return User.builder().id(id).phone("p").cohort(cohort).build();
    }

    private TierCriterion countCriterion(String threshold, Period period) {
        return TierCriterion.builder()
                .type(CriterionType.ORDER_COUNT).operator(Operator.GTE)
                .threshold(new BigDecimal(threshold)).period(period).build();
    }

    // ---- ORDER_COUNT (ALL_TIME) boundary ----

    @Test
    void orderCount_belowThreshold_notSatisfied() {
        when(aggregateRepo.sumOrderCountByUserId(1L)).thenReturn(9L);
        assertThat(orderCountEvaluator.isSatisfied(user(1L, CohortType.MEDIUM),
                countCriterion("10", Period.ALL_TIME))).isFalse();
    }

    @Test
    void orderCount_atThreshold_satisfied() {
        when(aggregateRepo.sumOrderCountByUserId(1L)).thenReturn(10L);
        assertThat(orderCountEvaluator.isSatisfied(user(1L, CohortType.MEDIUM),
                countCriterion("10", Period.ALL_TIME))).isTrue();
    }

    @Test
    void orderCount_isScopedByUserId() {
        // The known bug is querying by period only; assert the userId is passed through.
        when(aggregateRepo.sumOrderCountByUserId(42L)).thenReturn(0L);
        orderCountEvaluator.isSatisfied(user(42L, CohortType.MEDIUM),
                countCriterion("10", Period.ALL_TIME));
        verify(aggregateRepo).sumOrderCountByUserId(eq(42L));
    }

    @Test
    void orderCount_monthly_readsCurrentPeriodForUser() {
        String period = YearMonth.now().toString();
        when(aggregateRepo.findByUserIdAndPeriod(7L, period))
                .thenReturn(Optional.of(OrderAggregate.builder()
                        .userId(7L).period(period).orderCount(3).totalSpend(BigDecimal.ZERO).build()));
        assertThat(orderCountEvaluator.isSatisfied(user(7L, CohortType.MEDIUM),
                countCriterion("3", Period.MONTHLY))).isTrue();
        verify(aggregateRepo).findByUserIdAndPeriod(eq(7L), eq(period));
    }

    // ---- ORDER_VALUE (MONTHLY) ----

    @Test
    void orderValue_monthly_meetsThreshold() {
        String period = YearMonth.now().toString();
        when(aggregateRepo.findByUserIdAndPeriod(1L, period))
                .thenReturn(Optional.of(OrderAggregate.builder()
                        .userId(1L).period(period).orderCount(1)
                        .totalSpend(new BigDecimal("10000")).build()));
        TierCriterion c = TierCriterion.builder()
                .type(CriterionType.ORDER_VALUE).operator(Operator.GTE)
                .threshold(new BigDecimal("10000")).period(Period.MONTHLY).build();
        assertThat(orderValueEvaluator.isSatisfied(user(1L, CohortType.MEDIUM), c)).isTrue();
    }

    // ---- USER_COHORT ----

    @Test
    void cohort_matches() {
        TierCriterion c = TierCriterion.builder()
                .type(CriterionType.USER_COHORT)
                .additionalParams(java.util.Map.of("cohort", "GOOD")).build();
        assertThat(cohortEvaluator.isSatisfied(user(1L, CohortType.GOOD), c)).isTrue();
        assertThat(cohortEvaluator.isSatisfied(user(1L, CohortType.BAD), c)).isFalse();
    }
}
