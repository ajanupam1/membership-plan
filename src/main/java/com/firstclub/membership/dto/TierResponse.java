package com.firstclub.membership.dto;

import com.firstclub.membership.model.MembershipTier;

import java.util.List;

public record TierResponse(Long id, String name, int rank, List<BenefitView> benefits) {

    public static TierResponse of(MembershipTier tier, List<BenefitView> benefits) {
        return new TierResponse(tier.getId(), tier.getName(), tier.getRank(), benefits);
    }
}
