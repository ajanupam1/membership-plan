package com.firstclub.membership.dto;

import com.firstclub.membership.model.User;
import com.firstclub.membership.enums.CohortType;

public record UserResponse(Long id, String phone, CohortType cohort, Long currentTierId) {

    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getPhone(), u.getCohort(), u.getCurrentTierId());
    }
}
