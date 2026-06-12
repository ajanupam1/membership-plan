package com.firstclub.membership.controller;

import com.firstclub.membership.service.benefit.BenefitResolver;
import com.firstclub.membership.repository.MembershipTierRepository;
import com.firstclub.membership.dto.BenefitView;
import com.firstclub.membership.dto.TierResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/tiers")
@RequiredArgsConstructor
@Tag(name = "Tiers", description = "Status tiers and their resolved benefits")
public class TierController {

    private final MembershipTierRepository tierRepo;
    private final BenefitResolver benefitResolver;

    @GetMapping
    @Operation(summary = "List tiers with their resolved benefits")
    public List<TierResponse> listTiers() {
        return tierRepo.findByActiveTrueOrderByRankAsc().stream()
                .map(tier -> TierResponse.of(
                        tier,
                        benefitResolver.resolveForTier(tier.getId()).stream()
                                .map(BenefitView::from)
                                .toList()))
                .toList();
    }
}
