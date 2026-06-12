package com.firstclub.membership.service.tier;

import com.firstclub.membership.model.TierCriterion;
import com.firstclub.membership.model.User;
import com.firstclub.membership.enums.CriterionType;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Objects;

/**
 * Satisfied when the user's cohort equals the cohort named in the criterion's
 * {@code additionalParams} (e.g. {@code {"cohort": "GOOD"}}).
 */
@Component
public class UserCohortEvaluator implements TierCriterionEvaluator {

    @Override
    public CriterionType getType() {
        return CriterionType.USER_COHORT;
    }

    @Override
    public boolean isSatisfied(User user, TierCriterion criterion) {
        Map<String, Object> params = criterion.getAdditionalParams();
        if (params == null || user.getCohort() == null) {
            return false;
        }
        Object expected = params.get("cohort");
        return expected != null && Objects.equals(user.getCohort().name(), expected.toString());
    }
}
