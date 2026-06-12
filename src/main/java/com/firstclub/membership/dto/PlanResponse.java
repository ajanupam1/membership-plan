package com.firstclub.membership.dto;

import com.firstclub.membership.model.MembershipPlan;

import java.math.BigDecimal;

public record PlanResponse(Long id, String name, BigDecimal price, int durationDays) {

    public static PlanResponse from(MembershipPlan p) {
        return new PlanResponse(p.getId(), p.getName(), p.getPrice(), p.getDurationDays());
    }
}
