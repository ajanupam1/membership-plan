package com.firstclub.membership.service.tier;

import com.firstclub.membership.model.TierCriterion;
import com.firstclub.membership.model.User;
import com.firstclub.membership.enums.CriterionType;
import com.firstclub.membership.enums.Period;
import com.firstclub.membership.repository.OrderAggregateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.YearMonth;

/** Satisfied when the user's order count (ALL_TIME or MONTHLY) meets the threshold. */
@Component
@RequiredArgsConstructor
public class OrderCountEvaluator implements TierCriterionEvaluator {

    private final OrderAggregateRepository orderAggregateRepo;

    @Override
    public CriterionType getType() {
        return CriterionType.ORDER_COUNT;
    }

    @Override
    public boolean isSatisfied(User user, TierCriterion criterion) {
        if (criterion.getThreshold() == null || criterion.getOperator() == null) {
            return false;
        }
        long count;
        if (criterion.getPeriod() == Period.MONTHLY) {
            // Scoped by userId — never query by period alone.
            count = orderAggregateRepo
                    .findByUserIdAndPeriod(user.getId(), YearMonth.now().toString())
                    .map(a -> (long) a.getOrderCount())
                    .orElse(0L);
        } else { // ALL_TIME
            count = orderAggregateRepo.sumOrderCountByUserId(user.getId());
        }
        return criterion.getOperator().test(BigDecimal.valueOf(count), criterion.getThreshold());
    }
}
