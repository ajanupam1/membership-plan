package com.firstclub.membership.dto;

import com.firstclub.membership.model.Benefit;
import com.firstclub.membership.enums.BenefitType;

import java.util.Map;

public record BenefitView(BenefitType type, Map<String, Object> config) {

    public static BenefitView from(Benefit b) {
        return new BenefitView(b.getType(), b.getConfig());
    }
}
